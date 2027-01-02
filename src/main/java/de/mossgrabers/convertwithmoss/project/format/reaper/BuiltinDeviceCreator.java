// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.Lane;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.device.BuiltinDevice;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.Vst2Plugin;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.VstChunkHandler;


/**
 * Replaces the plug-ins ReaEQ, ReaComp, ReaGate and ReaLimit in a DAWproject with the matching
 * built-in devices. ReaInsert is replaced with a device for external hardware.
 *
 * @author Jürgen Moßgraber
 */
public class BuiltinDeviceCreator
{
    private final INotifier     notifier;
    private final IMediaFiles   mediaFiles;
    private final Set<String>   obsoleteStates = new HashSet<> ();
    private int                 trackCounter   = 0;
    /** Only set if ReaInsert is replaced, otherwise all others. */
    private DawProjectContainer hardwareContainer;


    /**
     * Constructor.
     *
     * @param notifier The notifier for error messages
     * @param mediaFiles Access to the states of the plug-ins
     */
    public BuiltinDeviceCreator (final INotifier notifier, final IMediaFiles mediaFiles)
    {
        this.notifier = notifier;
        this.mediaFiles = mediaFiles;
    }


    /**
     * Replace the plug-ins of all tracks.
     *
     * @param project The project to modify
     * @return The IDs of the media files which contain the states of the replaced plug-ins
     */
    public Set<String> replacePlugins (final Project project)
    {
        this.replacePlugins (project.structure);
        return this.obsoleteStates;
    }


    /**
     * Replace only ReaInsert, which cannot be used outside of Reaper.
     *
     * @param dawProject The project to modify, gets the settings of the devices
     */
    public void replaceHardwareInserts (final DawProjectContainer dawProject)
    {
        this.hardwareContainer = dawProject;
        this.replacePlugins (dawProject.getProject ().structure);
        this.hardwareContainer = null;
    }


    private void replacePlugins (final List<? extends Lane> lanes)
    {
        if (lanes == null)
            return;
        for (final Lane lane: lanes)
            if (lane instanceof final Track track)
            {
                this.trackCounter++;
                this.replacePlugins (track.channel, track.name);
                this.replacePlugins (track.tracks);
            }
            else if (lane instanceof final Channel channel)
                this.replacePlugins (channel, channel.name);
    }


    private void replacePlugins (final Channel channel, final String trackName)
    {
        if (channel == null || channel.devices == null)
            return;
        for (int i = 0; i < channel.devices.size (); i++)
            if (channel.devices.get (i) instanceof final Vst2Plugin plugin)
            {
                final BuiltinDevice device = this.convertPlugin (plugin, trackName == null || trackName.isBlank () ? Integer.toString (this.trackCounter) : trackName);
                if (device != null)
                    channel.devices.set (i, device);
            }
    }


    private BuiltinDevice convertPlugin (final Vst2Plugin plugin, final String trackName)
    {
        final int vstID;
        try
        {
            vstID = plugin.deviceID == null ? 0 : (int) Long.parseLong (plugin.deviceID);
        }
        catch (final NumberFormatException _)
        {
            return null;
        }
        final boolean isHardwareInsert = this.hardwareContainer != null;
        if (isHardwareInsert)
        {
            if (vstID != ReaInsertConverter.VST_ID)
                return null;
        }
        else if (vstID != ReaEqConverter.VST_ID && vstID != ReaDynamicsConverter.REACOMP_ID && vstID != ReaDynamicsConverter.REAGATE_ID && vstID != ReaDynamicsConverter.REALIMIT_ID)
            return null;

        final String pluginName = String.valueOf (plugin.deviceName);
        // The automation uses the parameters of the plug-in
        if (!isHardwareInsert && plugin.automatedParameters != null && !plugin.automatedParameters.isEmpty ())
        {
            this.notifier.logError ("IDS_NOTIFY_AUTOMATED_PLUGIN_NOT_CONVERTED", trackName, pluginName);
            return null;
        }

        final List<String> unsupportedSettings = new ArrayList<> ();
        BuiltinDevice device = null;
        if (plugin.state != null && plugin.state.path != null)
            try (final InputStream in = this.mediaFiles.stream (plugin.state.path))
            {
                device = this.createDevice (vstID, new VstChunkHandler (true, null).readState (in), unsupportedSettings);
            }
            catch (final IOException | RuntimeException _)
            {
                // Missing or corrupted state, handled below
            }
        if (device == null)
        {
            this.notifier.logError ("IDS_NOTIFY_PLUGIN_STATE_NOT_READABLE", trackName, pluginName);
            return null;
        }
        if (!unsupportedSettings.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_PLUGIN_SETTINGS_NOT_CONVERTED", trackName, pluginName, String.join (", ", unsupportedSettings));

        copyAttributes (plugin, device, isHardwareInsert);
        this.obsoleteStates.add (plugin.state.path);
        return device;
    }


    private BuiltinDevice createDevice (final int vstID, final byte [] state, final List<String> unsupportedSettings)
    {
        return switch (vstID)
        {
            case ReaInsertConverter.VST_ID -> this.createHardwareDevice (state);
            case ReaEqConverter.VST_ID -> ReaEqConverter.createEqualizer (state, unsupportedSettings);
            case ReaDynamicsConverter.REACOMP_ID -> ReaDynamicsConverter.createCompressor (state, unsupportedSettings);
            case ReaDynamicsConverter.REAGATE_ID -> ReaDynamicsConverter.createGate (state, unsupportedSettings);
            default -> ReaDynamicsConverter.createLimiter (state);
        };
    }


    private BuiltinDevice createHardwareDevice (final byte [] state)
    {
        final HardwareDevice hardwareDevice = ReaInsertConverter.createDevice (state);
        if (hardwareDevice == null)
            return null;
        final BuiltinDevice device = hardwareDevice.createDevice ();
        this.hardwareContainer.setHardwareDevice (device, hardwareDevice);
        return device;
    }


    private static void copyAttributes (final Device source, final Device destination, final boolean isHardwareInsert)
    {
        destination.name = source.name;
        destination.color = source.color;
        destination.comment = source.comment;
        if (!isHardwareInsert)
        {
            destination.deviceName = source.deviceName;
            destination.deviceRole = source.deviceRole;
        }
        destination.loaded = source.loaded;
        // Must be the same object since it might be automated
        destination.enabled = source.enabled;
    }
}
