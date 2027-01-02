// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

import com.bitwig.dawproject.DawProject;
import com.bitwig.dawproject.MetaData;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.device.Device;

import de.mossgrabers.tools.FileUtils;


/**
 * A container for all DAWproject components: metadata, project and embedded files. Additionally, it
 * contains the multi-samples and drum kits of the tracks and the settings of the devices for
 * external hardware, which cannot be stored in a DAWproject.
 *
 * @author Jürgen Moßgraber
 */
public class DawProjectContainer implements Closeable
{
    private String                              name;
    private final MetaData                      metadata;
    private final Project                       project;
    private final IMediaFiles                   mediaFiles;
    private final Map<Track, ProjectInstrument> instruments     = new IdentityHashMap<> ();
    private final Map<Device, HardwareDevice>   hardwareDevices = new IdentityHashMap<> ();


    /**
     * Constructor.
     *
     * @param name The name of the project
     * @param mediaFiles Access to additional media files
     */
    public DawProjectContainer (final String name, final IMediaFiles mediaFiles)
    {
        this.name = name;
        this.mediaFiles = mediaFiles;

        this.metadata = new MetaData ();
        this.project = new Project ();
    }


    /**
     * Constructor.
     *
     * @param dawProjectSourceFile A dawproject to load
     * @param mediaFiles Access to additional media files
     * @throws IOException Could not load the file
     */
    public DawProjectContainer (final File dawProjectSourceFile, final IMediaFiles mediaFiles) throws IOException
    {
        this.name = FileUtils.getNameWithoutType (dawProjectSourceFile);
        this.mediaFiles = mediaFiles;
        this.metadata = DawProject.loadMetadata (dawProjectSourceFile);
        this.project = DawProject.loadProject (dawProjectSourceFile);
    }


    /**
     * Get the name of the project.
     *
     * @return The projects' name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Set the name of the project, which is used for the created files.
     *
     * @param name The name
     */
    public void setName (final String name)
    {
        this.name = name;
    }


    /**
     * Get the metadata.
     *
     * @return The metadata
     */
    public MetaData getMetadata ()
    {
        return this.metadata;
    }


    /**
     * Get the project.
     *
     * @return The project
     */
    public Project getProject ()
    {
        return this.project;
    }


    /**
     * Get the accessor to the media files.
     *
     * @return The media files
     */
    public IMediaFiles getMediaFiles ()
    {
        return this.mediaFiles;
    }


    /**
     * Set the multi-sample or drum kit of a track.
     *
     * @param track The track
     * @param instrument The instrument
     */
    public void setInstrument (final Track track, final ProjectInstrument instrument)
    {
        this.instruments.put (track, instrument);
    }


    /**
     * Get the multi-sample or drum kit of a track.
     *
     * @param track The track
     * @return The instrument, empty if the track has none
     */
    public Optional<ProjectInstrument> getInstrument (final Track track)
    {
        return Optional.ofNullable (this.instruments.get (track));
    }


    /**
     * Set the settings of a device for external hardware.
     *
     * @param device The device
     * @param hardwareDevice The settings
     */
    public void setHardwareDevice (final Device device, final HardwareDevice hardwareDevice)
    {
        this.hardwareDevices.put (device, hardwareDevice);
    }


    /**
     * Get the settings of a device for external hardware.
     *
     * @param device The device
     * @return The settings, the default ones if only the type of the device is known. Empty if it
     *         is another device
     */
    public Optional<HardwareDevice> getHardwareDevice (final Device device)
    {
        final HardwareDevice hardwareDevice = this.hardwareDevices.get (device);
        return hardwareDevice == null ? HardwareDevice.createDefault (device) : Optional.of (hardwareDevice);
    }


    /**
     * Get the external instrument which is played by a track.
     *
     * @param track The track
     * @return The settings, empty if the track has none
     */
    public Optional<HardwareDevice> getHardwareInstrument (final Track track)
    {
        if (track.channel == null || track.channel.devices == null)
            return Optional.empty ();
        for (final Device device: track.channel.devices)
        {
            final Optional<HardwareDevice> hardwareDevice = this.getHardwareDevice (device);
            if (hardwareDevice.isPresent () && hardwareDevice.get ().isInstrument ())
                return hardwareDevice;
        }
        return Optional.empty ();
    }


    /**
     * Get the beats per second of the timeline. Currently, static but should calculated from the
     * timeline position in the future.
     *
     * @return The beats per second
     */
    public double getTempo ()
    {
        return this.project.transport.tempo.value.doubleValue ();
    }


    /** {@inheritDoc} */
    @Override
    public void close () throws IOException
    {
        if (this.mediaFiles != null)
            this.mediaFiles.close ();
    }
}
