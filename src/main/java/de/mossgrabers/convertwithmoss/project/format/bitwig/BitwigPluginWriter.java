// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.io.BufferedOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.bitwig.dawproject.device.ClapPlugin;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.DeviceRole;
import com.bitwig.dawproject.device.Vst2Plugin;
import com.bitwig.dawproject.device.Vst3Plugin;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;


/**
 * Creates the plug-ins of a Bitwig project. Their states are stored in a ZIP archive at the end of
 * the project file.
 *
 * @author Jürgen Moßgraber
 */
class BitwigPluginWriter
{
    private final INotifier             notifier;
    private final BitwigProjectTemplate template;
    private final IMediaFiles           mediaFiles;
    /** The paths of the states in the source project by their path in the ZIP archive. */
    private final Map<String, String>   states = new LinkedHashMap<> ();


    /**
     * Constructor.
     *
     * @param notifier The notifier
     * @param template The template which creates the objects
     * @param mediaFiles The files of the source project
     */
    BitwigPluginWriter (final INotifier notifier, final BitwigProjectTemplate template, final IMediaFiles mediaFiles)
    {
        this.notifier = notifier;
        this.template = template;
        this.mediaFiles = mediaFiles;
    }


    /**
     * Create a plug-in.
     *
     * @param device The device
     * @return The entry for the list of the devices, empty if the device is not a supported plug-in
     */
    Optional<BitwigObject> createPlugin (final Device device)
    {
        final String id = device.deviceID == null ? "" : device.deviceID.trim ();
        final BitwigObject entry;
        final BitwigObject plugin;
        switch (device)
        {
            case final Vst2Plugin _:
                entry = this.template.createPluginEntry (BitwigProjectTag.CLASS_ENTRY_VST2);
                plugin = entry.getObject (BitwigProjectTag.DEVICE);
                try
                {
                    // Depending on the application the ID might be unsigned
                    plugin.set (BitwigProjectTag.PLUGIN_ID, Integer.valueOf ((int) Long.parseLong (id)));
                }
                catch (final NumberFormatException _)
                {
                    return Optional.empty ();
                }
                break;
            case final Vst3Plugin vst3Plugin:
                // Some applications add braces and dashes
                final String vst3ID = id.replaceAll ("[{}-]", "").toUpperCase (Locale.US);
                if (!vst3ID.matches ("[0-9A-F]{32}"))
                    return Optional.empty ();
                entry = this.template.createPluginEntry (BitwigProjectTag.CLASS_ENTRY_VST3);
                plugin = entry.getObject (BitwigProjectTag.DEVICE);
                plugin.set (BitwigProjectTag.PLUGIN_ID, vst3ID);
                plugin.set (BitwigProjectTag.PLUGIN_VERSION, getText (vst3Plugin.pluginVersion));
                break;
            case final ClapPlugin clapPlugin:
                if (id.isEmpty ())
                    return Optional.empty ();
                entry = this.template.createPluginEntry (BitwigProjectTag.CLASS_ENTRY_CLAP);
                plugin = entry.getObject (BitwigProjectTag.DEVICE);
                plugin.set (BitwigProjectTag.PLUGIN_ID_CLAP, id);
                plugin.set (BitwigProjectTag.PLUGIN_VERSION_CLAP, getText (clapPlugin.pluginVersion));
                break;
            default:
                return Optional.empty ();
        }

        plugin.set (BitwigProjectTag.DEVICE_NAME, getText (device.deviceName == null ? device.name : device.deviceName));
        // The name is only different if it was changed by the user or if it is a preset
        if (device.name != null && device.deviceName != null && !device.name.equals (device.deviceName))
            plugin.set (BitwigTag.DEVICE_PRESET_NAME, device.name);
        plugin.set (BitwigProjectTag.DEVICE_VENDOR, getText (device.deviceVendor));
        final DeviceRole role = device.deviceRole == null ? DeviceRole.AUDIO_FX : device.deviceRole;
        final int kind;
        final String category;
        switch (role)
        {
            case INSTRUMENT:
                kind = BitwigProjectTag.DEVICE_INSTRUMENT;
                category = "Synth";
                break;
            case NOTE_FX:
                kind = BitwigProjectTag.DEVICE_NOTE_EFFECT;
                category = "Note FX";
                break;
            default:
                kind = BitwigProjectTag.DEVICE_AUDIO_EFFECT;
                category = "Audio FX";
                break;
        }
        plugin.set (BitwigProjectTag.DEVICE_KIND, Integer.valueOf (kind));
        plugin.set (BitwigProjectTag.DEVICE_CATEGORY, category);
        plugin.set (BitwigTag.IS_ACTIVE, Boolean.valueOf (device.enabled == null || !Boolean.FALSE.equals (device.enabled.value)));
        plugin.set (BitwigProjectTag.PLUGIN_STATE, this.addState (device));
        return Optional.of (entry);
    }


    /**
     * Get the path to a parameter of a plug-in.
     *
     * @param device The plug-in
     * @param parameterID The ID of the parameter
     * @return The path
     */
    static String getParameterPath (final Device device, final int parameterID)
    {
        return device instanceof Vst2Plugin ? BitwigProjectTag.PATH_VST2 + parameterID : BitwigProjectTag.PATH_PLUGIN + Integer.toHexString (parameterID);
    }


    private String addState (final Device device)
    {
        final String path = device.state == null ? null : device.state.path;
        if (path == null)
        {
            this.notifier.logError ("IDS_NOTIFY_DEVICE_STATE_FILE_NOT_FOUND", device.name);
            return "";
        }

        // The ending depends on the type of the plug-in
        final int pos = path.lastIndexOf ('.');
        final String name = UUID.randomUUID () + (pos < 0 ? "" : path.substring (pos).toLowerCase (Locale.US));
        try
        {
            // Only check if the state exists
            this.mediaFiles.stream (path).close ();
            this.states.put (BitwigProjectTag.PLUGIN_STATES + name, path);
            return name;
        }
        catch (final IOException _)
        {
            this.notifier.logError ("IDS_NOTIFY_DEVICE_STATE_FILE_NOT_FOUND", device.name);
            return "";
        }
    }


    /**
     * Check if a ZIP archive is necessary.
     *
     * @return True if there is at least 1 state
     */
    boolean hasStates ()
    {
        return !this.states.isEmpty ();
    }


    /**
     * Write the ZIP archive with the states.
     *
     * @param out Where to write to
     * @throws IOException Could not write or read a state
     */
    void writeStates (final OutputStream out) throws IOException
    {
        final ZipOutputStream zipOutputStream = new ZipOutputStream (new BufferedOutputStream (out));
        for (final Map.Entry<String, String> state: this.states.entrySet ())
        {
            zipOutputStream.putNextEntry (new ZipEntry (state.getKey ()));
            try (final InputStream in = this.mediaFiles.stream (state.getValue ()))
            {
                if (in == null)
                    throw new FileNotFoundException (state.getValue ());
                in.transferTo (zipOutputStream);
            }
            zipOutputStream.closeEntry ();
        }
        zipOutputStream.finish ();
        zipOutputStream.flush ();
    }


    private static String getText (final String text)
    {
        return text == null ? "" : text;
    }
}
