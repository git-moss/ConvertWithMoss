// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.dawproject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.bitwig.dawproject.Arrangement;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.Timeline;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectDestination;
import de.mossgrabers.convertwithmoss.project.core.MixerTrack;
import de.mossgrabers.convertwithmoss.project.format.reaper.BuiltinDeviceCreator;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;


/**
 * The dawproject project destination.
 *
 * @author Jürgen Moßgraber
 */
public class DawProjectDestination extends AbstractProjectTask<DawProjectDestinationUI> implements IProjectDestination<DawProjectDestinationUI>
{
    private static final String PROJECT_FILE  = "project.xml";
    private static final String METADATA_FILE = "metadata.xml";


    /**
     * Constructor.
     *
     * @param notifier The notifier for error messages
     */
    public DawProjectDestination (final INotifier notifier)
    {
        super ("DAWproject", "DawProject", notifier, new DawProjectDestinationUI ("DawProject"));
    }


    /** {@inheritDoc} */
    @Override
    public File getOutputLocation (final String projectName, final File outputPath)
    {
        return new File (outputPath, projectName + ".dawproject");
    }


    /** {@inheritDoc} */
    @Override
    public boolean write (final DawProjectContainer dawProject, final File outputPath) throws IOException
    {
        this.logInstruments (dawProject);

        if (this.settingsConfiguration.replaceArrangement ())
            this.replaceArrangementClips (dawProject.getProject ());

        final File outputFile = this.getOutputLocation (dawProject.getName (), outputPath);
        // Do not touch an already existing file before the new one is complete
        final File temporaryFile = new File (outputPath, outputFile.getName () + ".tmp");
        try
        {
            if (!this.writeFile (dawProject, temporaryFile))
                return false;
            Files.move (temporaryFile.toPath (), outputFile.toPath (), StandardCopyOption.REPLACE_EXISTING);
            return true;
        }
        finally
        {
            Files.deleteIfExists (temporaryFile.toPath ());
        }
    }


    private boolean writeFile (final DawProjectContainer dawProject, final File outputFile) throws IOException
    {
        try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
        {
            final Set<String> obsoleteFiles = this.settingsConfiguration.useBuiltinDevices () ? new BuiltinDeviceCreator (this.notifier, mediaFiles).replacePlugins (dawProject.getProject ()) : Collections.emptySet ();

            final List<MixerTrack> mixerTracks = new ArrayList<> ();
            MixerTrack.collect (dawProject.getProject ().structure, 1, false, mixerTracks);
            final List<String> hardwareTracks = mixerTracks.stream ().filter (mixerTrack -> mixerTrack.track ().channel != null && mixerTrack.track ().channel.devices != null && mixerTrack.track ().channel.devices.stream ().anyMatch (device -> dawProject.getHardwareDevice (device).isPresent ())).map (MixerTrack::name).toList ();
            if (!hardwareTracks.isEmpty ())
                this.notifier.logError ("IDS_NOTIFY_HARDWARE_SETTINGS_NOT_STORED", String.join (", ", hardwareTracks));

            final String metadataXML = toXML (dawProject.getMetadata ());
            final String projectXML = toXML (dawProject.getProject ());

            if (this.isCancelled ())
                return false;

            try (final ZipOutputStream zos = new ZipOutputStream (new FileOutputStream (outputFile)))
            {
                addToZip (zos, METADATA_FILE, metadataXML.getBytes (StandardCharsets.UTF_8));
                addToZip (zos, PROJECT_FILE, projectXML.getBytes (StandardCharsets.UTF_8));

                for (final String id: mediaFiles.getAll ())
                {
                    if (this.isCancelled ())
                        return false;
                    if (obsoleteFiles.contains (id))
                        continue;

                    this.notifier.log (id.startsWith ("plugins/") ? "IDS_NOTIFY_COMPRESSING_PRESET_FILE" : "IDS_NOTIFY_COMPRESSING_AUDIO_FILE", id);
                    zos.putNextEntry (new ZipEntry (id));
                    try (final InputStream in = mediaFiles.stream (id))
                    {
                        if (!this.copyMediaFile (in, zos))
                            return false;
                    }
                    zos.closeEntry ();
                }
            }
        }
        return true;
    }


    /**
     * Create an arrangement from the Clip Launcher Data. This puts all clips from the Scenes in the
     * DAWproject's Arranger. Each scene section has the length of the longest clip in the scene.
     * Additionally, range markers are created for each scene using the name and color of the scene.
     *
     * @param project The DAWproject to modify
     */
    private void replaceArrangementClips (final Project project)
    {
        if (project.scenes == null)
        {
            this.notifier.log ("IDS_NOTIFY_NO_SCENES");
            return;
        }

        // Create and setup new arrangement
        final boolean sourceIsBeats = TimeUtils.getArrangementTimeUnit (project.arrangement);
        final Arrangement arrangement = new Arrangement ();
        project.arrangement = arrangement;
        final Lanes arrangerLanes = new Lanes ();
        arrangement.lanes = arrangerLanes;
        TimeUtils.setTimeUnit (arrangerLanes, sourceIsBeats);
        final Markers markers = new Markers ();
        // The markers are not part of the lanes and therefore do not inherit their time unit
        TimeUtils.setTimeUnit (markers, sourceIsBeats);
        arrangement.markers = markers;

        // The tempo automation belongs to the replaced arrangement
        final boolean hasTempo = project.transport != null && project.transport.tempo != null && project.transport.tempo.value != null;
        final TempoMap tempoMap = new TempoMap (hasTempo ? project.transport.tempo.value.doubleValue () : 120);

        // Collect clips from the scenes and assign them to a track
        final Map<Track, Clips> trackClipsMap = new HashMap<> ();
        int sceneCounter = 1;
        double sceneOffset = 0;
        for (final Scene scene: project.scenes)
        {
            // The content can also be only one clip slot
            if (scene.content instanceof Lanes || scene.content instanceof ClipSlot)
            {
                final List<ClipSlot> clipSlots = getClipSlots (scene.content instanceof final Lanes sceneLanes ? sceneLanes.lanes : Collections.singletonList (scene.content));
                TimeUtils.setMissingDurations (clipSlots, sourceIsBeats, tempoMap);
                final double maxDuration = TimeUtils.getMaxDuration (clipSlots);
                if (maxDuration <= 0 && !clipSlots.isEmpty ())
                    this.notifier.logError ("IDS_NOTIFY_SCENE_WITHOUT_LENGTH", scene.name == null ? Integer.toString (sceneCounter) : scene.name);
                for (final ClipSlot clipSlot: clipSlots)
                {
                    // Null checks of track and clip were already done in getClipSlots
                    final Track track = clipSlot.track;
                    final Clip clip = clipSlot.clip;

                    // Create a new arranger lanes/clips object for the track if none exists yet
                    final Clips trackClips = trackClipsMap.computeIfAbsent (track, t -> {

                        final Lanes trackLanes = new Lanes ();
                        arrangerLanes.lanes.add (trackLanes);
                        trackLanes.track = t;
                        final Clips clips = new Clips ();
                        trackLanes.lanes.add (clips);
                        return clips;

                    });

                    // Note: no time unit check here, let's hope no DAW uses different time units
                    // for arranger and scenes...
                    clip.time += sceneOffset;
                    clip.duration = Double.valueOf (maxDuration);
                    trackClips.clips.add (clip);
                }

                // Create a marker for the scene
                final Marker marker = new Marker ();
                marker.time = sceneOffset;
                marker.name = scene.name == null ? "Scene" + sceneCounter : scene.name;
                marker.color = scene.color;
                markers.markers.add (marker);

                sceneOffset += maxDuration;
            }

            sceneCounter++;
        }
    }


    /**
     * Get all timeline objects which are clip slots.
     *
     * @param timelineObjects The timeline objects to filter
     * @return The clip slots
     */
    private static List<ClipSlot> getClipSlots (final List<Timeline> timelineObjects)
    {
        final List<ClipSlot> clipSlots = new ArrayList<> ();
        for (final Timeline timeline: timelineObjects)
            if (timeline instanceof final ClipSlot clipSlot && clipSlot.track != null && clipSlot.clip != null)
                clipSlots.add (clipSlot);
        return clipSlots;
    }


    private static void addToZip (final ZipOutputStream zos, final String path, final byte [] data) throws IOException
    {
        final ZipEntry entry = new ZipEntry (path);
        zos.putNextEntry (entry);
        zos.write (data);
        zos.closeEntry ();
    }


    private static JAXBContext createContext (final Class<? extends Object> cls) throws JAXBException
    {
        return JAXBContext.newInstance (cls);
    }


    private static String toXML (final Object object) throws IOException
    {
        try
        {
            final JAXBContext context = createContext (object.getClass ());
            final Marshaller marshaller = context.createMarshaller ();
            marshaller.setProperty (Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);

            final StringWriter sw = new StringWriter ();
            marshaller.marshal (object, sw);

            return sw.toString ();
        }
        catch (final Exception ex)
        {
            throw new IOException (ex);
        }
    }
}
