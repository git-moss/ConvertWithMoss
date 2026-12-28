// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bento;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.Timeline;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.ClipsSourceSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectDestination;
import de.mossgrabers.convertwithmoss.project.core.MixerTrack;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.media.LoopRenderer;
import de.mossgrabers.convertwithmoss.project.timeline.ClipFlattener;
import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.NoteEvent;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Converts a dawproject structure into a 1010music Bento project. Notes are converted to sequences
 * and audio to loops, which are played by the scenes of the Bento. Needs to be state-less. All
 * positions and lengths are in beats (quarter notes).
 *
 * @author Jürgen Moßgraber
 */
public class BentoProjectDestination extends AbstractProjectTask<ClipsSourceSettingsUI> implements IProjectDestination<ClipsSourceSettingsUI>
{
    private static final double BEATS_PER_BAR     = 4;
    private static final int    STEPS_PER_BEAT    = 4;
    /** The maximum length of a sequence with steps of 1/16. */
    private static final double MAXIMUM_LENGTH    = BentoFormat.MAXIMUM_STEPS / (double) STEPS_PER_BEAT;

    /** The sidechain is off (duckbypass=1). */
    private static final String DUCKER_PARAMS     = "duckattack=1 duckhold=10 duckrelease=100 duckdepth=500 ducktrig=1 duckclkdiv=1 ducktrkin=0 duckthresh=500 duckmidinote=36 duckmidich=1 duckextin=0 duckbypass=1 duckpadtrk=0 duckpad=8";
    private static final String TRACK_PARAMS      = "selcellpos=0 selseqpos=0 seqplayenable=0 trkfx1send=0 trkfx2send=0 midiinport=0 cc1inport=0 cc1inchan=0 cc2inport=0 cc2ininchan=0 midioutport=0 midioutchan=0 padrowoffset=0 outputbus=0 " + DUCKER_PARAMS;
    private static final String RECORD_PARAMS     = "padrec=0 recactive=0 recinput=0 recgain=0 recautoplay=0 recpresetlen=0 recquant=3 recmonmode=1 recusethres=0 recthresh=-30000";
    private static final String INSTRUMENT_PARAMS = "gaindb=0 pitch=0 panpos=0 cellmode=0 samtrigtype=1 loopmodes=0 reverse=0 envattack=0 envdecay=0 envsus=1000 envrel=200 velamount=0 outputbus=0 polymode=5 chokegrp=0 dualfilcutoff=0 res=500 fx1send=0 fx2send=0 overdrive=0 multisammode=1 interpqual=0 loopfadeamt=0 lfowave=0 lforate=100 lfoamount=1000 lfokeytrig=0 lfobeatsync=0 lforatebeatsync=0 legatomode=0 celldisppos=0 padmute=0";
    /** Synchronized to 1 bar (synctype=5) and started at the next bar (quantsize=3). */
    private static final String LOOP_PARAMS       = "gaindb=0 pitch=0 panpos=0 cellmode=1 samtrigtype=2 loopmode=1 reverse=0 envattack=0 envdecay=0 envsus=1000 envrel=200 velamount=0 outputbus=0 polymode=0 chokegrp=0 dualfilcutoff=0 res=500 fx1send=0 fx2send=0 overdrive=0 lfowave=0 lforate=100 lfoamount=1000 lfokeytrig=0 lfobeatsync=0 lforatebeatsync=0 padmute=0 quantsize=3 synctype=5";
    private static final String SAMPLE_PARAMS     = "rootnote=0 keyrangebottom=0 keyrangetop=0 velroot=0 velrangebottom=0 velrangetop=0 samstart=0 loopstart=0";
    private static final String SEQUENCE_PARAMS   = "notesteplen=10 seqstepmode=1 quantsizeseq=1 bp_uiSeqKnobMode=1 uiPadFrameOffset=0 seqslide=0";
    private static final String MASTER_PARAMS     = "swing=50 keymode=3 keyroot=3 metroopts=1 metoutbus=0 selscenepos=0 projmidiinport=0 projmidiinchan=0 songmode=1 quantsizesong=1 songSceneHold=0 songloop=0 fxliveatype=1 fxlivebtype=4 fxliveaplugin= fxlivebplugin= fxholda=0 fxholdb=0";
    private static final String DELAY_PARAMS      = "feedback=400 filtenable=0 cutoffFx=1000 filtquality=1000 delaypingpong=1 dealybeatsync=1 delay=400 delaymustime=7";
    private static final String REVERB_PARAMS     = "r2style=7 r2metatime=454 r2metalevel=811 r2highcut=1000 r2lowcut=0 r2predelay=300 r2freeze=0 rvbalgo=0 shimshift=5 shimfeedbk=400";
    private static final String MOD_FX_PARAMS     = "flangeamount=0 flangelforate=500 flangefeedback=600 distamount=0 phaseamount=0 phaselforate=500 phasefeedback=500 chorusamount=0 chorusrate=500 fx1send=0 fx2send=0 fx3type=0";
    /** Same settings as in a new project. */
    private static final String COMPRESSOR_PARAMS = "globcomp=1 cattack=100 crelease=2500 cthreshdb=-10000 cratio=4 cgaindb=0 cautomakeup=1 peaklimit=1";


    /**
     * A sequence or loop.
     *
     * @param name The name
     * @param key Identifies the content, slots with the same key are identical
     * @param content The notes or the audio
     * @param length The length in beats
     */
    private record Slot (String name, String key, TrackContent content, double length)
    {
        // Intentionally empty
    }


    /** A track of the Bento, contains either notes or audio. */
    private static class BentoTrack
    {
        MixerTrack               mixerTrack;
        boolean                  isAudio;
        /** The multi-sample or drum kit, null if there is none. */
        ProjectInstrument        instrument;
        /** The content of each section, null if there is none. */
        final List<TrackContent> sections = new ArrayList<> ();
        final List<Slot>         slots    = new ArrayList<> ();


        boolean isDrumTrack ()
        {
            if (this.isAudio)
                return false;
            if (this.instrument != null)
                return this.instrument.isDrumKit ();
            for (final TrackContent content: this.sections)
                for (final NoteEvent note: content.notes)
                    if (note.channel () != BentoFormat.DRUM_CHANNEL || note.key () < BentoFormat.FIRST_PAD_NOTE || note.key () >= BentoFormat.FIRST_PAD_NOTE + BentoFormat.NUMBER_OF_PADS)
                        return false;
            return true;
        }


        boolean hasContent ()
        {
            return this.sections.stream ().anyMatch (content -> !content.isEmpty ());
        }
    }


    /**
     * A part of the project which becomes a scene.
     *
     * @param name The name
     * @param start The start in beats
     * @param length The length in beats
     */
    private record Section (String name, double start, double length)
    {
        // Intentionally empty
    }


    /** A scene. */
    private static class SceneInfo
    {
        String name;
        int    playCount;
        double length;
        /** The number of the slot for each track, 0 if there is none. */
        int [] slots;


        boolean isSame (final SceneInfo scene)
        {
            return this.length == scene.length && Arrays.equals (this.slots, scene.slots);
        }
    }


    /** The result of the conversion of one possible split of the project. */
    private static class SongPlan
    {
        final List<BentoTrack> tracks        = new ArrayList<> ();
        final List<String>     droppedTracks = new ArrayList<> ();
        final List<SceneInfo>  scenes        = new ArrayList<> ();
        /** The first section which could not be converted, null if all could be converted. */
        Section                firstDroppedSection;
        /** The length of the converted sections. */
        double                 length;
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BentoProjectDestination (final INotifier notifier)
    {
        super ("1010music bento", "Bento", notifier, new ClipsSourceSettingsUI ("Bento", "IDS_BENTO_ARRANGEMENT_OR_SCENES", "IDS_BENTO_FIRMWARE_NOTE"));
    }


    /** {@inheritDoc} */
    @Override
    public File getOutputLocation (final String projectName, final File outputPath)
    {
        return new File (new File (outputPath, BentoFormat.PROJECTS_FOLDER), FileUtils.createSafeFilename (projectName));
    }


    /** {@inheritDoc} */
    @Override
    public boolean write (final DawProjectContainer dawProject, final File outputPath) throws IOException
    {
        final Project project = dawProject.getProject ();
        final File projectFolder = this.getOutputLocation (dawProject.getName (), outputPath);

        try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
        {
            final TempoMap tempoMap = this.createTempoMap (project);
            final double tempo = tempoMap.getTempoAt (0).getTempo ();
            final List<MixerTrack> mixerTracks = new ArrayList<> ();
            final Channel master = MixerTrack.collect (project.structure, 1, false, mixerTracks);

            // Split the project into sections, each one becomes a scene
            final Map<String, Set<String>> messages = new TreeMap<> ();
            SongPlan songPlan = this.settingsConfiguration.isArrangement () ? this.convertArrangement (dawProject, tempoMap, mixerTracks, messages) : null;
            final boolean isArrangement = songPlan != null;
            if (!isArrangement)
            {
                songPlan = this.convertScenes (dawProject, tempoMap.getStartTempo (), mixerTracks, messages);
                if (songPlan != null && this.settingsConfiguration.isArrangement ())
                    this.notifier.log ("IDS_BENTO_NO_ARRANGEMENT");
            }
            collectChannelMessages (mixerTracks, messages);
            for (final Map.Entry<String, Set<String>> message: messages.entrySet ())
                this.notifier.logError (message.getKey (), String.join (", ", message.getValue ()));
            // The project might only contain the instruments
            if (songPlan == null && mixerTracks.stream ().anyMatch (mixerTrack -> dawProject.getInstrument (mixerTrack.track ()).isPresent ()))
                songPlan = createSongPlan (dawProject, List.of (new Section (null, 0, BEATS_PER_BAR)), Collections.emptyMap (), mixerTracks);
            if (songPlan == null)
            {
                this.notifier.logError ("IDS_BENTO_NO_CONTENT");
                return false;
            }

            if (!songPlan.droppedTracks.isEmpty ())
                this.notifier.logError ("IDS_BENTO_TOO_MANY_TRACKS", String.join (", ", songPlan.droppedTracks));
            if (songPlan.firstDroppedSection != null)
                if (isArrangement)
                    this.notifier.logError ("IDS_BENTO_TOO_MANY_SCENES", formatBar (songPlan.firstDroppedSection.start));
                else
                    this.notifier.logError ("IDS_BENTO_TOO_MANY_PROJECT_SCENES", String.valueOf (songPlan.firstDroppedSection.name));
            if (this.isCancelled ())
                return false;

            final boolean isNewFolder = !projectFolder.exists ();
            if (!projectFolder.exists () && !projectFolder.mkdirs ())
            {
                this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_OUTPUT_DIR");
                return false;
            }
            if (this.writeProject (projectFolder, songPlan.tracks, songPlan.scenes, master, tempo, mediaFiles))
                return true;
            if (isNewFolder)
                this.deleteProjectFolder (projectFolder);
            return false;
        }
    }


    /**
     * Collect the names of the tracks which have devices and sends.
     *
     * @param mixerTracks The tracks
     * @param messages Where to add the names
     */
    private static void collectChannelMessages (final List<MixerTrack> mixerTracks, final Map<String, Set<String>> messages)
    {
        for (final MixerTrack mixerTrack: mixerTracks)
        {
            final Channel channel = mixerTrack.channel ();
            if (channel == null)
                continue;
            if (channel.devices != null && !channel.devices.isEmpty ())
                messages.computeIfAbsent ("IDS_BENTO_DEVICES_NOT_CONVERTED", _ -> new LinkedHashSet<> ()).add (mixerTrack.name ());
            // Bitwig creates a send to each effect track, which is turned down if not used
            if (channel.sends != null && channel.sends.stream ().anyMatch (send -> send.volume == null || send.volume.value == null || send.volume.value.doubleValue () > 0))
                messages.computeIfAbsent ("IDS_BENTO_TRACK_SENDS_NOT_CONVERTED", _ -> new LinkedHashSet<> ()).add (mixerTrack.name ());
        }
    }


    private TempoMap createTempoMap (final Project project)
    {
        double tempo = 120;
        if (project.transport != null)
        {
            if (project.transport.tempo != null && project.transport.tempo.value != null)
                tempo = project.transport.tempo.value.doubleValue ();
            final TimeSignatureParameter signature = project.transport.timeSignature;
            if (signature != null && signature.numerator != null && signature.denominator != null && (signature.numerator.intValue () != 4 || signature.denominator.intValue () != 4))
                this.notifier.logError ("IDS_BENTO_TIME_SIGNATURE_NOT_CONVERTED", signature.numerator + "/" + signature.denominator);
        }

        final Points tempoAutomation = project.arrangement == null ? null : project.arrangement.tempoAutomation;
        final TempoMap tempoMap = TempoMap.create (tempoAutomation, tempoAutomation == null || TimeUtils.updateIsBeats (tempoAutomation, TimeUtils.getArrangementTimeUnit (project.arrangement)), tempo);
        if (tempoMap.getTempoChanges ().size () > 1)
            this.notifier.logError ("IDS_BENTO_TEMPO_CHANGES_NOT_CONVERTED");
        return tempoMap;
    }


    /**
     * Convert the arrangement.
     *
     * @param dawProject The project
     * @param tempoMap The tempo changes
     * @param mixerTracks All tracks of the project
     * @param messages Where to add the names of the tracks which are not fully converted
     * @return The result, null if the arrangement does not contain any notes or audio
     */
    private SongPlan convertArrangement (final DawProjectContainer dawProject, final TempoMap tempoMap, final List<MixerTrack> mixerTracks, final Map<String, Set<String>> messages)
    {
        final Project project = dawProject.getProject ();
        if (project.arrangement == null || project.arrangement.lanes == null)
            return null;

        final ClipFlattener flattener = new ClipFlattener (this.notifier, tempoMap, messages);
        flattener.addTimeline (project.arrangement.lanes, null, true);
        final Map<Track, TrackContent> trackContents = flattener.getContents ();
        double end = 0;
        for (final TrackContent content: trackContents.values ())
            end = Math.max (end, content.getEnd ());
        if (end <= 0)
            return null;

        end = Math.ceil (end / BEATS_PER_BAR - TrackContent.TOLERANCE) * BEATS_PER_BAR;
        final SongPlan songPlan = convertSections (dawProject, splitSections (getMarkers (project, tempoMap, end)), trackContents, mixerTracks);
        if (songPlan.firstDroppedSection == null)
            return songPlan;
        // Ignore the markers if more of the arrangement can be converted without them
        final SongPlan regularPlan = convertSections (dawProject, splitSections (List.of (new Section (null, 0, end))), trackContents, mixerTracks);
        return regularPlan.length > songPlan.length ? regularPlan : songPlan;
    }


    private static SongPlan convertSections (final DawProjectContainer dawProject, final List<Section> sections, final Map<Track, TrackContent> trackContents, final List<MixerTrack> mixerTracks)
    {
        final Map<Track, List<TrackContent>> contents = new IdentityHashMap<> ();
        for (final Map.Entry<Track, TrackContent> entry: trackContents.entrySet ())
        {
            final List<TrackContent> slices = new ArrayList<> ();
            for (final Section section: sections)
                slices.add (entry.getValue ().slice (section.start, section.start + section.length));
            contents.put (entry.getKey (), slices);
        }
        return createSongPlan (dawProject, sections, contents, mixerTracks);
    }


    /**
     * Get all markers which are at the start of a bar, since the Bento only changes the scenes
     * there.
     *
     * @param project The project
     * @param tempoMap The tempo changes
     * @param end The end of the arrangement
     * @return The sections from one marker to the next one, there is always at least one
     */
    private static List<Section> getMarkers (final Project project, final TempoMap tempoMap, final double end)
    {
        final List<Section> result = new ArrayList<> ();
        final List<Section> markers = new ArrayList<> ();
        markers.add (new Section (null, 0, 0));
        if (project.arrangement.markers != null)
        {
            final boolean isBeats = TimeUtils.updateIsBeats (project.arrangement.markers, TimeUtils.getArrangementTimeUnit (project.arrangement));
            for (final Marker marker: project.arrangement.markers.markers)
            {
                final double position = isBeats ? marker.time : TempoConverter.secondsToBeats (marker.time, tempoMap.getTempoChanges ());
                final double barPosition = Math.round (position / BEATS_PER_BAR) * BEATS_PER_BAR;
                if (Math.abs (barPosition - position) > 0.01 || barPosition >= end)
                    continue;
                if (barPosition == 0)
                    markers.set (0, new Section (marker.name, 0, 0));
                else
                    markers.add (new Section (marker.name, barPosition, 0));
            }
        }
        markers.sort (Comparator.comparingDouble (Section::start));
        for (int i = 0; i < markers.size (); i++)
        {
            final double start = markers.get (i).start;
            final double length = (i + 1 < markers.size () ? markers.get (i + 1).start : end) - start;
            if (length > 0)
                result.add (new Section (markers.get (i).name, start, length));
        }
        return result;
    }


    /**
     * Split the sections if they are longer than a sequence can be.
     *
     * @param sections The sections to split
     * @return The sections
     */
    private static List<Section> splitSections (final List<Section> sections)
    {
        final List<Section> result = new ArrayList<> ();
        for (final Section section: sections)
            for (double offset = 0; offset < section.length; offset += MAXIMUM_LENGTH)
                result.add (new Section (section.name, section.start + offset, Math.min (MAXIMUM_LENGTH, section.length - offset)));
        return result;
    }


    /**
     * Use the scenes of the project as sections.
     *
     * @param dawProject The project
     * @param tempoMap The tempo
     * @param mixerTracks All tracks of the project
     * @param messages Where to add the names of the tracks which are not fully converted
     * @return The result, null if the scenes do not contain any notes or audio
     */
    private SongPlan convertScenes (final DawProjectContainer dawProject, final TempoMap tempoMap, final List<MixerTrack> mixerTracks, final Map<String, Set<String>> messages)
    {
        final Project project = dawProject.getProject ();
        if (project.scenes == null)
            return null;

        final List<Section> sections = new ArrayList<> ();
        final Map<Track, List<TrackContent>> contents = new IdentityHashMap<> ();
        final boolean isBeats = TimeUtils.getArrangementTimeUnit (project.arrangement);
        for (final Scene scene: project.scenes)
        {
            final List<ClipSlot> clipSlots = new ArrayList<> ();
            if (scene.content != null)
                collectClipSlots (scene.content, null, clipSlots);
            if (clipSlots.isEmpty ())
                continue;

            final boolean sceneIsBeats = TimeUtils.updateIsBeats (scene.content, isBeats);
            TimeUtils.setMissingDurations (clipSlots, sceneIsBeats, tempoMap);
            final double duration = TimeUtils.getMaxDuration (clipSlots);
            if (duration <= 0)
            {
                this.notifier.logError ("IDS_NOTIFY_SCENE_WITHOUT_LENGTH", String.valueOf (scene.name));
                continue;
            }

            final ClipFlattener flattener = new ClipFlattener (this.notifier, tempoMap, messages);
            for (final ClipSlot clipSlot: clipSlots)
            {
                final Clip clip = clipSlot.clip;
                final Double originalDuration = clip.duration;
                // Shorter loops are repeated
                if (clip.loopEnd != null)
                    clip.duration = Double.valueOf (duration);
                flattener.addClip (clip, clipSlot.track, TimeUtils.updateIsBeats (clipSlot, sceneIsBeats), 0);
                clip.duration = originalDuration;
            }

            final double beats = tempoMap.convertLength (0, duration, sceneIsBeats, true);
            double length = Math.max (1, Math.ceil (beats / BEATS_PER_BAR - TrackContent.TOLERANCE)) * BEATS_PER_BAR;
            if (length > MAXIMUM_LENGTH)
            {
                this.notifier.logError ("IDS_BENTO_SCENE_TOO_LONG", String.valueOf (scene.name));
                length = MAXIMUM_LENGTH;
            }
            for (final Map.Entry<Track, TrackContent> entry: flattener.getContents ().entrySet ())
            {
                final List<TrackContent> slices = contents.computeIfAbsent (entry.getKey (), _ -> new ArrayList<> ());
                while (slices.size () < sections.size ())
                    slices.add (new TrackContent ());
                slices.add (entry.getValue ().slice (0, length));
            }
            sections.add (new Section (scene.name, 0, length));
        }
        for (final List<TrackContent> slices: contents.values ())
            while (slices.size () < sections.size ())
                slices.add (new TrackContent ());
        final boolean hasContent = contents.values ().stream ().flatMap (List::stream).anyMatch (content -> !content.isEmpty ());
        return hasContent ? createSongPlan (dawProject, sections, contents, mixerTracks) : null;
    }


    private static void collectClipSlots (final Timeline timeline, final Track ownerTrack, final List<ClipSlot> clipSlots)
    {
        final Track track = timeline.track == null ? ownerTrack : timeline.track;
        if (timeline instanceof final Lanes lanes)
            for (final Timeline lane: lanes.lanes)
                collectClipSlots (lane, track, clipSlots);
        else if (timeline instanceof final ClipSlot clipSlot && clipSlot.clip != null && track != null)
        {
            clipSlot.track = track;
            clipSlots.add (clipSlot);
        }
    }


    /**
     * Create the tracks and scenes.
     *
     * @param dawProject The project
     * @param sections The sections, each one becomes a scene
     * @param contents The content of the tracks for each section
     * @param mixerTracks All tracks of the project
     * @return The result
     */
    private static SongPlan createSongPlan (final DawProjectContainer dawProject, final List<Section> sections, final Map<Track, List<TrackContent>> contents, final List<MixerTrack> mixerTracks)
    {
        final SongPlan songPlan = new SongPlan ();
        songPlan.tracks.addAll (createTracks (dawProject, sections.size (), mixerTracks, contents));
        // Remove the last tracks but first the ones which only contain an instrument
        for (final boolean onlyUnused: new boolean []
        {
            true,
            false
        })
            for (int i = songPlan.tracks.size () - 1; i >= 0 && songPlan.tracks.size () > BentoFormat.MAXIMUM_TRACKS; i--)
                if (!onlyUnused || !songPlan.tracks.get (i).hasContent ())
                    songPlan.droppedTracks.add (0, songPlan.tracks.remove (i).mixerTrack.name ());
        createScenes (sections, songPlan);
        return songPlan;
    }


    /**
     * Create the tracks. Tracks which contain notes and audio are split. The order of the project
     * is kept. Tracks which only have an instrument are added as well.
     *
     * @param dawProject The project
     * @param numberOfSections The number of sections
     * @param mixerTracks All tracks of the project
     * @param contents The content of the tracks for each section
     * @return The tracks
     */
    private static List<BentoTrack> createTracks (final DawProjectContainer dawProject, final int numberOfSections, final List<MixerTrack> mixerTracks, final Map<Track, List<TrackContent>> contents)
    {
        final List<BentoTrack> tracks = new ArrayList<> ();
        for (final MixerTrack mixerTrack: mixerTracks)
        {
            final ProjectInstrument instrument = dawProject.getInstrument (mixerTrack.track ()).orElse (null);
            List<TrackContent> sections = contents.get (mixerTrack.track ());
            if (sections == null)
            {
                if (instrument == null)
                    continue;
                sections = Collections.nCopies (numberOfSections, new TrackContent ());
            }
            for (final boolean isAudio: new boolean []
            {
                false,
                true
            })
            {
                final BentoTrack track = new BentoTrack ();
                track.mixerTrack = mixerTrack;
                track.isAudio = isAudio;
                track.instrument = isAudio ? null : instrument;
                for (final TrackContent section: sections)
                {
                    final TrackContent content = new TrackContent ();
                    if (isAudio)
                        content.audioParts.addAll (section.audioParts);
                    else
                        content.notes.addAll (section.notes);
                    track.sections.add (content);
                }
                if (track.instrument != null || track.hasContent ())
                    tracks.add (track);
            }
        }

        return tracks;
    }


    /**
     * Create the scenes and the sequences and loops of the tracks. A scene is played until all of
     * its sequences and loops end at the same time.
     *
     * @param sections The sections
     * @param songPlan Where to add the scenes
     */
    private static void createScenes (final List<Section> sections, final SongPlan songPlan)
    {
        final List<BentoTrack> tracks = songPlan.tracks;
        final List<SceneInfo> scenes = songPlan.scenes;
        for (int i = 0; i < sections.size (); i++)
        {
            final Section section = sections.get (i);
            final SceneInfo scene = new SceneInfo ();
            scene.name = section.name == null || section.name.isBlank () ? "Scene " + (scenes.size () + 1) : section.name;
            scene.length = findSceneLength (tracks, i, section.length);
            scene.playCount = (int) Math.round (section.length / scene.length);
            scene.slots = new int [tracks.size ()];

            final List<Slot> slots = createSlots (tracks, i, scene);
            boolean hasFreeSlots = true;
            for (int t = 0; t < tracks.size (); t++)
                if (slots.get (t) != null)
                {
                    scene.slots[t] = findSlot (tracks.get (t), slots.get (t).key);
                    if (scene.slots[t] == 0)
                    {
                        scene.slots[t] = tracks.get (t).slots.size () + 1;
                        hasFreeSlots &= scene.slots[t] <= BentoFormat.MAXIMUM_SLOTS;
                    }
                }

            final SceneInfo previous = scenes.isEmpty () ? null : scenes.get (scenes.size () - 1);
            if (previous != null && previous.isSame (scene) && previous.playCount + scene.playCount <= BentoFormat.MAXIMUM_PLAY_COUNT)
                previous.playCount += scene.playCount;
            else
            {
                if (!hasFreeSlots || scenes.size () == BentoFormat.MAXIMUM_SCENES)
                {
                    songPlan.firstDroppedSection = section;
                    return;
                }
                for (int t = 0; t < tracks.size (); t++)
                    if (scene.slots[t] > tracks.get (t).slots.size ())
                        tracks.get (t).slots.add (slots.get (t));
                scenes.add (scene);
            }
            songPlan.length += section.length;
        }
    }


    /**
     * Create the sequence or loop of each track.
     *
     * @param tracks The tracks
     * @param section The index of the section
     * @param scene The scene
     * @return The sequence or loop for each track, null if the track is silent
     */
    private static List<Slot> createSlots (final List<BentoTrack> tracks, final int section, final SceneInfo scene)
    {
        final double [] lengths = new double [tracks.size ()];
        double maximumLength = 0;
        for (int t = 0; t < lengths.length; t++)
            if (!tracks.get (t).sections.get (section).isEmpty ())
            {
                lengths[t] = tracks.get (t).sections.get (section).findPeriod (scene.length, BEATS_PER_BAR);
                maximumLength = Math.max (maximumLength, lengths[t]);
            }
        // At least 1 track needs to have the full length. This is also necessary if there is a rest
        // on all tracks
        if (maximumLength < scene.length)
            lengths[0] = scene.length;

        final List<Slot> slots = new ArrayList<> ();
        for (int t = 0; t < lengths.length; t++)
        {
            if (lengths[t] <= 0)
            {
                slots.add (null);
                continue;
            }
            final TrackContent content = tracks.get (t).sections.get (section).slice (0, lengths[t]);
            slots.add (new Slot (scene.name, lengths[t] + "\n" + content.createKey (), content, lengths[t]));
        }
        return slots;
    }


    /**
     * Find the shortest length after which the content of all tracks is repeated.
     *
     * @param tracks The tracks
     * @param section The index of the section
     * @param length The length of the section in beats
     * @return The length of the repeated part in beats or the full length if nothing is repeated
     */
    private static double findSceneLength (final List<BentoTrack> tracks, final int section, final double length)
    {
        for (double period = BEATS_PER_BAR; period <= length / 2 + TrackContent.TOLERANCE; period += BEATS_PER_BAR)
        {
            final double count = length / period;
            if (count != Math.rint (count) || count > BentoFormat.MAXIMUM_PLAY_COUNT)
                continue;
            boolean isRepeated = true;
            for (final BentoTrack track: tracks)
                isRepeated &= track.sections.get (section).isRepeated (period, length);
            if (isRepeated)
                return period;
        }
        return length;
    }


    private static int findSlot (final BentoTrack track, final String key)
    {
        for (int i = 0; i < track.slots.size (); i++)
            if (track.slots.get (i).key.equals (key))
                return i + 1;
        return 0;
    }


    private static String formatBar (final double position)
    {
        return Integer.toString ((int) (position / BEATS_PER_BAR) + 1);
    }


    private boolean writeProject (final File projectFolder, final List<BentoTrack> tracks, final List<SceneInfo> scenes, final Channel master, final double tempo, final IMediaFiles mediaFiles) throws IOException
    {
        final Document document;
        try
        {
            document = XMLUtils.newDocument ();
        }
        catch (final ParserConfigurationException ex)
        {
            throw new IOException (ex);
        }
        document.setXmlStandalone (true);
        final Element rootElement = document.createElement (Music1010Tag.ROOT);
        document.appendChild (rootElement);
        final Element sessionElement = XMLUtils.addElement (document, rootElement, Music1010Tag.SESSION);
        XMLUtils.setIntegerAttribute (sessionElement, Music1010Tag.ATTR_VERSION, BentoFormat.VERSION);

        final LoopRenderer renderer = new LoopRenderer (this.notifier, mediaFiles);
        final BentoInstrumentWriter instrumentWriter = new BentoInstrumentWriter (this.notifier, this::isCancelled, projectFolder);
        final Set<String> fileNames = new TreeSet<> (String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < tracks.size (); i++)
        {
            final BentoTrack track = tracks.get (i);
            final Element trackElement = XMLUtils.addElement (document, sessionElement, Music1010Tag.TRACK);
            if (track.isAudio)
            {
                writeTrackParams (document, trackElement, BentoFormat.TRACK_LOOP, track, i);
                writeLoopGroups (document, trackElement, track);
                // Loop tracks always have an empty sequence
                this.writeSequence (document, trackElement, track, new Slot ("", "", new TrackContent (), BEATS_PER_BAR), 0, null);
                for (int slot = 0; slot < track.slots.size (); slot++)
                {
                    if (this.isCancelled ())
                        return false;
                    this.writeLoop (document, trackElement, track, slot, projectFolder, fileNames, renderer, tempo);
                }
                continue;
            }

            final boolean isDrumTrack = track.isDrumTrack ();
            writeTrackParams (document, trackElement, isDrumTrack ? BentoFormat.TRACK_ONE_SHOT : BentoFormat.TRACK_MULTI_SAMPLE, track, i);
            Map<Integer, Integer> pads = null;
            if (track.instrument != null)
            {
                if (this.isCancelled ())
                    return false;
                this.notifier.log ("IDS_NOTIFY_WRITING_INSTRUMENT", track.mixerTrack.name ());
                if (isDrumTrack)
                {
                    pads = this.assignPads (track);
                    instrumentWriter.writeDrumKit (document, trackElement, track.mixerTrack.name (), track.instrument.source (), pads);
                }
                else
                    instrumentWriter.writeMultisample (document, trackElement, track.mixerTrack.name (), track.instrument.source ());
                // The progress of the samples does not end the line
                this.notifier.logText ("\n");
            }
            else if (!isDrumTrack)
                addCell (document, trackElement, BentoFormat.CELL_INSTRUMENT, INSTRUMENT_PARAMS);
            for (int slot = 0; slot < track.slots.size (); slot++)
                this.writeSequence (document, trackElement, track, track.slots.get (slot), slot, isDrumTrack ? pads == null ? createDefaultPads () : pads : null);
        }
        final List<String> noteTracks = tracks.stream ().filter (track -> !track.isAudio && track.instrument == null).map (track -> track.mixerTrack.name ()).toList ();
        if (!noteTracks.isEmpty ())
            this.notifier.logError ("IDS_BENTO_LOAD_PATCH", String.join (", ", noteTracks));

        this.writeMaster (document, sessionElement, scenes, tracks.size (), master, tempo);

        try
        {
            Files.write (new File (projectFolder, BentoFormat.PROJECT_FILE).toPath (), XMLUtils.toString (document).getBytes (StandardCharsets.UTF_8));
            return true;
        }
        catch (final TransformerException ex)
        {
            throw new IOException (ex);
        }
    }


    private static void writeTrackParams (final Document document, final Element trackElement, final String type, final BentoTrack track, final int position)
    {
        trackElement.setAttribute (Music1010Tag.ATTR_TYPE, type);
        final Element params = addParams (document, trackElement, BentoFormat.TRACK_MULTI_SAMPLE.equals (type) ? TRACK_PARAMS : TRACK_PARAMS + " " + RECORD_PARAMS);
        final MixerTrack mixerTrack = track.mixerTrack;
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_POSITION, position);
        params.setAttribute (Music1010Tag.ATTR_CELLNAME, mixerTrack.name ());
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_MIDI_INPUT_CHANNEL, position + 1);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_TRACK_GAIN, volumeToGain (mixerTrack.volume ()));
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_TRACK_PANNING, (int) Math.round (mixerTrack.panorama () * 1000.0));
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_TRACK_MUTE, mixerTrack.isMuted () ? 1 : 0);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_TRACK_SOLO, mixerTrack.isSoloed () ? 1 : 0);
    }


    /**
     * Get the pads which are played by the notes from 36 to 51.
     *
     * @return The position of the pad for each note
     */
    private static Map<Integer, Integer> createDefaultPads ()
    {
        final Map<Integer, Integer> pads = new TreeMap<> ();
        for (int i = 0; i < BentoFormat.NUMBER_OF_PADS; i++)
            pads.put (Integer.valueOf (BentoFormat.FIRST_PAD_NOTE + i), Integer.valueOf (BentoFormat.swapPadRows (i)));
        return pads;
    }


    /**
     * Assign the notes of a drum kit to the 16 pads. All notes from 36 to 51 use their normal pad.
     * The others are moved to the free pads, first the ones which are played.
     *
     * @param track The track with the drum kit
     * @return The position of the pad for each note
     */
    private Map<Integer, Integer> assignPads (final BentoTrack track)
    {
        final Set<Integer> kitNotes = new TreeSet<> ();
        for (final ISampleZone zone: track.instrument.source ().getMultisampleSource ().getAllSampleZones (false))
            for (int note = Math.max (0, zone.getKeyLow ()); note <= Math.min (127, zone.getKeyHigh ()); note++)
                kitNotes.add (Integer.valueOf (note));
        final Set<Integer> playedNotes = new TreeSet<> ();
        for (final TrackContent content: track.sections)
            for (final NoteEvent note: content.notes)
                playedNotes.add (Integer.valueOf (note.key ()));

        final Map<Integer, Integer> pads = new TreeMap<> ();
        final List<Integer> freePads = new ArrayList<> ();
        for (final Map.Entry<Integer, Integer> pad: createDefaultPads ().entrySet ())
            if (kitNotes.contains (pad.getKey ()))
                pads.put (pad.getKey (), pad.getValue ());
            else
                freePads.add (pad.getValue ());

        // Notes which do not play a sample are silent, no need to keep them
        final Set<Integer> otherNotes = new LinkedHashSet<> (playedNotes);
        otherNotes.retainAll (kitNotes);
        otherNotes.addAll (kitNotes);
        otherNotes.removeAll (pads.keySet ());
        final List<String> movedNotes = new ArrayList<> ();
        final List<String> lostNotes = new ArrayList<> ();
        for (final Integer note: otherNotes)
            if (freePads.isEmpty ())
                lostNotes.add (note.toString ());
            else
            {
                pads.put (note, freePads.remove (0));
                movedNotes.add (note.toString ());
            }
        if (!movedNotes.isEmpty ())
            this.notifier.log ("IDS_BENTO_PADS_MOVED", track.mixerTrack.name (), String.join (", ", movedNotes));
        if (!lostNotes.isEmpty ())
            this.notifier.logError ("IDS_BENTO_TOO_MANY_PADS", track.mixerTrack.name (), String.join (", ", lostNotes));
        return pads;
    }


    private void writeSequence (final Document document, final Element trackElement, final BentoTrack track, final Slot slot, final int index, final Map<Integer, Integer> pads)
    {
        final Element cellElement = XMLUtils.addElement (document, trackElement, Music1010Tag.CELL);
        cellElement.setAttribute (Music1010Tag.ATTR_TYPE, BentoFormat.CELL_SEQUENCE);
        final Element params = addParams (document, cellElement, SEQUENCE_PARAMS);
        params.setAttribute (Music1010Tag.ATTR_CELLNAME, slot.name);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_POSITION, index);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_STEP_COUNT, (int) Math.round (slot.length * STEPS_PER_BEAT));

        final Element sequenceElement = XMLUtils.addElement (document, cellElement, Music1010Tag.SEQUENCE);
        final List<NoteEvent> notes = new ArrayList<> (slot.content.notes);
        notes.sort (Comparator.comparingDouble (NoteEvent::start).thenComparingInt (NoteEvent::key));
        // The notes without a pad are already logged
        if (pads != null)
            notes.removeIf (note -> !pads.containsKey (Integer.valueOf (note.key ())));
        final int cutNotes = (int) notes.stream ().filter (NoteEvent::isCut).count ();
        if (cutNotes > 0)
            this.notifier.logError ("IDS_BENTO_NOTES_SHORTENED", track.mixerTrack.name (), slot.name, Integer.toString (cutNotes));
        if (notes.size () > BentoFormat.MAXIMUM_EVENTS)
            this.notifier.logError ("IDS_BENTO_TOO_MANY_NOTES", track.mixerTrack.name (), slot.name, Integer.toString (notes.size () - BentoFormat.MAXIMUM_EVENTS));

        for (final NoteEvent note: notes.subList (0, Math.min (notes.size (), BentoFormat.MAXIMUM_EVENTS)))
        {
            final int start = (int) Math.round (note.start () * BentoFormat.TICKS_PER_BEAT);
            final int length = Math.max (1, (int) Math.round (note.end () * BentoFormat.TICKS_PER_BEAT) - start);
            final Element eventElement = XMLUtils.addElement (document, sequenceElement, Music1010Tag.SEQUENCE_EVENT);
            eventElement.setAttribute (Music1010Tag.ATTR_TYPE, "note");
            XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_STEP, start / BentoFormat.TICKS_PER_STEP);
            XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_START, start);
            XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_STEP_COUNT, Math.max (1, Math.round (length / (float) BentoFormat.TICKS_PER_STEP)));
            XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_LENGTH, length);
            XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_VELOCITY, note.velocity ());
            XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_PITCH, pads == null ? note.key () : 0);
            // The first pad has no attribute
            final int pad = pads == null ? 0 : pads.get (Integer.valueOf (note.key ())).intValue ();
            if (pad > 0)
                XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_PAD, pad);
        }
    }


    /**
     * The scenes start groups of loops. Create one group for each loop.
     *
     * @param document The document
     * @param trackElement Where to add the groups
     * @param track The track
     */
    private static void writeLoopGroups (final Document document, final Element trackElement, final BentoTrack track)
    {
        for (int i = 0; i < BentoFormat.MAXIMUM_SLOTS; i++)
        {
            final Element params = addCell (document, trackElement, BentoFormat.CELL_LOOP_GROUP, "lgcustom=0");
            params.setAttribute (Music1010Tag.ATTR_CELLNAME, i < track.slots.size () ? track.slots.get (i).name : "");
            XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_LOOP_GROUP_INDEX, i);
            XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_LOOP_GROUP_MASK, 1 << i);
        }
    }


    private void writeLoop (final Document document, final Element trackElement, final BentoTrack track, final int index, final File projectFolder, final Set<String> fileNames, final LoopRenderer renderer, final double tempo) throws IOException
    {
        final Slot slot = track.slots.get (index);
        final String fileName = UniqueName.create (FileUtils.createSafeFilename (track.mixerTrack.name () + " " + slot.name) + ".wav", fileNames::contains);
        fileNames.add (fileName);
        final File sampleFile = new File (projectFolder, fileName);
        this.notifier.log ("IDS_NOTIFY_WRITING_AUDIO_FILE", sampleFile.getAbsolutePath ());
        final int numberOfFrames = renderer.render (slot.content.audioParts, slot.length, tempo, track.mixerTrack.name (), sampleFile);

        final Element loopParams = addCell (document, trackElement, BentoFormat.CELL_LOOP, LOOP_PARAMS);
        XMLUtils.setIntegerAttribute (loopParams, Music1010Tag.ATTR_POSITION, index);
        XMLUtils.setIntegerAttribute (loopParams, Music1010Tag.ATTR_BEAT_COUNT, (int) Math.round (slot.length));
        XMLUtils.setIntegerAttribute (loopParams, Music1010Tag.ATTR_CLIP_LENGTH, (int) Math.round (slot.length * BentoFormat.LOOP_TICKS_PER_BEAT));
        final Element sampleParams = addCell (document, trackElement, BentoFormat.CELL_SAMPLE, SAMPLE_PARAMS);
        // The path is relative to the root of the memory card
        sampleParams.setAttribute (Music1010Tag.ATTR_FILENAME, BentoFormat.PROJECTS_FOLDER + "\\" + projectFolder.getName () + "\\" + fileName);
        XMLUtils.setIntegerAttribute (sampleParams, Music1010Tag.ATTR_SAMPLE_LENGTH, numberOfFrames);
        XMLUtils.setIntegerAttribute (sampleParams, Music1010Tag.ATTR_LOOP_END, numberOfFrames);
    }


    private void writeMaster (final Document document, final Element sessionElement, final List<SceneInfo> scenes, final int numberOfTracks, final Channel master, final double tempo)
    {
        final Element masterElement = XMLUtils.addElement (document, sessionElement, Music1010Tag.TRACK);
        masterElement.setAttribute (Music1010Tag.ATTR_TYPE, BentoFormat.TRACK_MASTER);
        final Element params = addParams (document, masterElement, MASTER_PARAMS);
        final int bentoTempo = Math.clamp (Math.round (tempo), BentoFormat.MINIMUM_TEMPO, BentoFormat.MAXIMUM_TEMPO);
        if (Math.abs (bentoTempo - tempo) > 0.001)
            this.notifier.logError ("IDS_BENTO_TEMPO_CHANGED", String.format (Locale.US, "%.3f", Double.valueOf (tempo)), Integer.toString (bentoTempo));
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_TEMPO, bentoTempo);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_MASTER_GAIN, volumeToGain (MixerTrack.getVolume (master)));

        addCell (document, masterElement, "fxdelay", DELAY_PARAMS);
        addCell (document, masterElement, "fxbluereverb", REVERB_PARAMS);
        addCell (document, masterElement, "fxlemon", MOD_FX_PARAMS);

        // There are always 16 scenes with 8 entries
        for (int i = 0; i < BentoFormat.MAXIMUM_SCENES; i++)
        {
            final SceneInfo scene = i < scenes.size () ? scenes.get (i) : null;
            final Element sceneParams = addCell (document, masterElement, BentoFormat.CELL_SCENE, "");
            sceneParams.setAttribute (Music1010Tag.ATTR_CELLNAME, scene == null ? "Scene " + (i + 1) : scene.name);
            XMLUtils.setIntegerAttribute (sceneParams, Music1010Tag.ATTR_POSITION, i);
            XMLUtils.setIntegerAttribute (sceneParams, Music1010Tag.ATTR_SCENE_PLAY_COUNT, scene == null ? 1 : scene.playCount);
            for (int t = 0; t < BentoFormat.MAXIMUM_TRACKS; t++)
            {
                final Element entryParams = addCell (document, masterElement, BentoFormat.CELL_SCENE_ENTRY, "");
                XMLUtils.setIntegerAttribute (entryParams, Music1010Tag.ATTR_SCENE_TRACK_INDEX, t);
                XMLUtils.setIntegerAttribute (entryParams, Music1010Tag.ATTR_SCENE_SEQUENCE_INDEX, scene == null || t >= numberOfTracks ? 0 : scene.slots[t]);
            }
        }
        addCell (document, masterElement, "compressor", COMPRESSOR_PARAMS);
        addCell (document, masterElement, "ducker", DUCKER_PARAMS);
    }


    /**
     * Add a cell with parameters.
     *
     * @param document The document
     * @param parentElement Where to add the cell
     * @param type The type of the cell
     * @param params The parameters, separated by a space
     * @return The parameters element
     */
    private static Element addCell (final Document document, final Element parentElement, final String type, final String params)
    {
        final Element cellElement = XMLUtils.addElement (document, parentElement, Music1010Tag.CELL);
        cellElement.setAttribute (Music1010Tag.ATTR_TYPE, type);
        return addParams (document, cellElement, params);
    }


    private static Element addParams (final Document document, final Element parentElement, final String params)
    {
        final Element paramsElement = XMLUtils.addElement (document, parentElement, Music1010Tag.PARAMS);
        if (!params.isEmpty ())
            for (final String param: params.split (" "))
            {
                final String [] parts = param.split ("=", 2);
                paramsElement.setAttribute (parts[0], parts[1]);
            }
        return paramsElement;
    }


    private static int volumeToGain (final double volume)
    {
        final double gain = volume <= 0 ? BentoFormat.MINIMUM_GAIN : 20.0 * Math.log10 (volume);
        return (int) Math.round (Math.clamp (gain, BentoFormat.MINIMUM_GAIN, BentoFormat.MAXIMUM_GAIN) * 1000.0);
    }
}
