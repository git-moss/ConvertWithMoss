// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.blackbox;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
import org.w3c.dom.Node;

import com.bitwig.dawproject.Channel;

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
import de.mossgrabers.convertwithmoss.project.core.SongTrack;
import de.mossgrabers.convertwithmoss.project.core.ZoneTools;
import de.mossgrabers.convertwithmoss.project.format.bento.BentoFormat;
import de.mossgrabers.convertwithmoss.project.media.LoopRenderer;
import de.mossgrabers.convertwithmoss.project.timeline.SongSplitter;
import de.mossgrabers.convertwithmoss.project.timeline.SongSplitter.Section;
import de.mossgrabers.convertwithmoss.project.timeline.SongSplitter.Song;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.NoteEvent;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Converts a dawproject structure to a preset of the 1010music blackbox. The blackbox has no
 * tracks: each multi-sample, each sound of a drum kit and each loop uses one of the 16 pads. The
 * arrangement or the scenes become the scenes of the song, which start sequences and loops.
 * Requires firmware 3. Needs to be state-less.
 *
 * @author Jürgen Moßgraber
 */
public class BlackboxProjectDestination extends AbstractProjectTask<ClipsSourceSettingsUI> implements IProjectDestination<ClipsSourceSettingsUI>
{
    private static final int     BEATS_PER_BAR      = SongSplitter.BEATS_PER_BAR;
    /** The indices of the step lengths of a sequence: 1/16, 1/8, 1/4 and 1/2. */
    private static final int []  STEP_LENGTHS       =
    {
        BentoFormat.STEP_LENGTH_16TH,
        8,
        6,
        4
    };
    /** The maximum distance of a note to a step (half a tick) which is ignored. */
    private static final double  STEP_TOLERANCE     = 0.5 / BentoFormat.TICKS_PER_STEP;
    /** The maximum length of a scene in beats if the sequences have steps of 1/16. */
    private static final double  NORMAL_LENGTH      = 64;
    /** The maximum length of a scene in beats, which is the maximum length of a loop. */
    private static final double  MAXIMUM_LENGTH     = 512;

    /** Same as saved by firmware 3, but the oscillator is prepared for the modulation wheel. */
    private static final String  PAD_PARAMS         = "gaindb=0 pitch=0 panpos=0 samtrigtype=0 loopmode=0 loopmodes=0 midimode=0 reverse=0 cellmode=0 envattack=0 envdecay=0 envsus=1000 envrel=200 samstart=0 samlen=0 loopstart=0 loopend=0 quantsize=3 synctype=5 actslice=1 outputbus=0 polymode=0 polymodeslice=0 slicestepmode=0 chokegrp=0 dualfilcutoff=0 res=500 rootnote=0 beatcount=0 fx1send=0 fx2send=0 overdrive=0 multisammode=0 interpqual=0 playthru=0 slicerquantsize=13 slicersync=0 padnote=0 loopfadeamt=0 lfowave=4 lforate=845 lfoamount=0 lfokeytrig=0 lfobeatsync=0 lforatebeatsync=0 grainsizeperc=300 grainscat=0 grainpanrnd=0 graindensity=600 slicemode=0 legatomode=0 gainssrcwin=0 grainreadspeed=1000 recpresetlen=0 recquant=3 recinput=0 recusethres=0 recthresh=-20000 recmonoutbus=0";
    private static final String  EMPTY_PAD_PARAMS   = "gaindb=0 pitch=0 panpos=0 samtrigtype=0 loopmode=0 loopmodes=0 midimode=0 reverse=0 cellmode=0 envattack=0 envdecay=0 envsus=1000 envrel=200 quantsize=3 synctype=5 outputbus=0 polymode=0 polymodeslice=0 slicestepmode=0 chokegrp=0 dualfilcutoff=0 res=500 rootnote=0 beatcount=0 fx1send=0 fx2send=0 overdrive=0 interpqual=0 playthru=0 padnote=0 deftemplate=1 recpresetlen=0 recquant=3 recinput=0 recusethres=0 recthresh=-20000 recmonoutbus=0";
    private static final String  SEQUENCE_PARAMS    = "notesteplen=10 notestepcount=16 dutycyc=1000 quantsizeseq=1 dispmode=0 seqpadmapdest=0 seqplayenable=0 activeseqlayer=0 midioutchan=0 seqstepmode=1 midiseqcellchan=0";
    private static final String  DELAY_PARAMS       = "delay=400 delaymustime=6 feedback=400 cutoff=120 filtquality=1000 dealybeatsync=1 filtenable=1 delaypingpong=1";
    private static final String  REVERB_PARAMS      = "decay=600 predelay=40 damping=500";
    private static final String  EQ_PARAMS          = "eqactband=0 eqgain=0 eqcutoff=200 eqres=400 eqenable=1 eqtype=0 eqgain2=0 eqcutoff2=400 eqres2=400 eqenable2=1 eqtype2=0 eqgain3=0 eqcutoff3=600 eqres3=400 eqenable3=1 eqtype3=0 eqgain4=0 eqcutoff4=800 eqres4=400 eqenable4=1 eqtype4=0 eqbypass=0";
    private static final String  SONG_PARAMS        = "songmode=1 sectloop=0 swing=50 keymode=1 keyroot=3";

    /** The key of the pad which is played by all notes of a track. */
    private static final Integer ALL_NOTES          = Integer.valueOf (-1);

    /** The values of the attribute 'layer' for the different types of cells. */
    private static final int     CELL_LAYER_PAD     = 0;
    private static final int     CELL_LAYER_NOTES   = 1;
    private static final int     CELL_LAYER_SECTION = 2;
    private static final int     CELL_LAYER_EFFECT  = 3;


    /**
     * A note which plays a pad.
     *
     * @param start The start in beats
     * @param length The length in beats
     * @param pad The index of the pad
     * @param pitch The MIDI note, 0 if the pad plays a single sample
     * @param velocity The velocity
     */
    private record PadNote (double start, double length, int pad, int pitch, int velocity)
    {
        // Intentionally empty
    }


    /** The notes of a track in a scene, becomes a layer of a sequence. */
    private static class Pattern
    {
        PadTrack      track;
        String        name;
        String        key;
        TrackContent  content;
        double        length;
        /** The position of the sequence * 4 + the layer. */
        int           index;
        List<PadNote> notes = new ArrayList<> ();
    }


    /** The audio of a track in a scene, needs its own pad. */
    private static class Loop
    {
        PadTrack     track;
        String       name;
        String       key;
        TrackContent content;
        double       length;
        /** The index of the pad, -1 if there is none. */
        int          pad = -1;
    }


    /** A track of the project. */
    private static class PadTrack extends SongTrack
    {
        /** The different sequences, the ones of a track are never played at the same time. */
        final List<Pattern>         patterns = new ArrayList<> ();
        final List<Loop>            loops    = new ArrayList<> ();
        /** The pads by the note which plays them. Contains only the note -1 for a multi-sample. */
        final Map<Integer, Integer> pads     = new TreeMap<> ();


        Integer getPad (final int note)
        {
            return this.pads.get (Integer.valueOf (this.pads.containsKey (ALL_NOTES) ? ALL_NOTES.intValue () : note));
        }
    }


    /** A scene. */
    private static class SceneInfo
    {
        String              name;
        int                 playCount;
        double              length;
        final List<Pattern> patterns = new ArrayList<> ();
        final List<Loop>    loops    = new ArrayList<> ();


        boolean isSame (final SceneInfo scene)
        {
            return this.length == scene.length && this.patterns.equals (scene.patterns) && this.loops.equals (scene.loops);
        }
    }


    /** The result of the conversion of one possible split of the project. */
    private static class SongPlan
    {
        List<PadTrack>        tracks;
        final List<SceneInfo> scenes = new ArrayList<> ();
        /** The first section which could not be converted, null if all could be converted. */
        Section               firstDroppedSection;
        /** The length of the converted sections. */
        double                length;
        /** The number of audible sounds for which there is no pad. */
        int                   numberOfLostSounds;
    }


    /**
     * A sound which needs a pad.
     *
     * @param isPlayed False if it is not played in the song or its track is muted
     * @param rank The importance of the sound for the track, 0 is the most important one
     * @param track The track
     * @param note The note which plays the pad, null for a loop
     * @param loop The loop, null for a note
     */
    private record PadRequest (boolean isPlayed, int rank, PadTrack track, Integer note, Loop loop)
    {
        String getName ()
        {
            final String trackName = this.track.mixerTrack.name ();
            if (this.loop != null)
                return trackName + " (" + this.loop.name + ")";
            return ALL_NOTES.equals (this.note) ? trackName : trackName + " (" + this.note + ")";
        }


        /**
         * Notes from 36 on are played by the pads in ascending order.
         *
         * @return The index of the pad, -1 if there is no preferred one
         */
        int getPreferredPad ()
        {
            final int pad = this.note == null || ALL_NOTES.equals (this.note) ? -1 : this.note.intValue () - BentoFormat.FIRST_PAD_NOTE;
            return pad >= 0 && pad < BlackboxFormat.NUMBER_OF_PADS ? pad : -1;
        }
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BlackboxProjectDestination (final INotifier notifier)
    {
        super ("1010music blackbox", "Blackbox", notifier, new ClipsSourceSettingsUI ("Blackbox", "IDS_BLACKBOX_ARRANGEMENT_OR_SCENES", "IDS_BLACKBOX_FIRMWARE_NOTE"));
    }


    /** {@inheritDoc} */
    @Override
    public File getOutputLocation (final String projectName, final File outputPath)
    {
        return new File (new File (outputPath, BlackboxFormat.PRESETS_FOLDER), FileUtils.createSafeFilename (projectName));
    }


    /** {@inheritDoc} */
    @Override
    public boolean write (final DawProjectContainer dawProject, final File outputPath) throws IOException
    {
        final File presetFolder = this.getOutputLocation (dawProject.getName (), outputPath);

        try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
        {
            final SongSplitter splitter = new SongSplitter (this.notifier, dawProject.getProject ());
            final List<MixerTrack> mixerTracks = new ArrayList<> ();
            final Channel master = MixerTrack.collect (dawProject.getProject ().structure, 1, false, mixerTracks);

            // Split the project into sections, each one becomes a scene
            SongPlan songPlan = this.settingsConfiguration.isArrangement () ? convertArrangement (dawProject, splitter, mixerTracks) : null;
            final boolean isArrangement = songPlan != null;
            if (!isArrangement)
            {
                final Song song = splitter.splitScenes (MAXIMUM_LENGTH);
                songPlan = song == null ? null : createSongPlan (dawProject, song, mixerTracks);
                if (songPlan != null && this.settingsConfiguration.isArrangement ())
                    this.notifier.log ("IDS_BENTO_NO_ARRANGEMENT");
            }
            splitter.logMessages (mixerTracks, ProjectInstrument::isReaperSampler);
            // The project might only contain the instruments
            if (songPlan == null && mixerTracks.stream ().anyMatch (mixerTrack -> dawProject.getInstrument (mixerTrack.track ()).isPresent ()))
                songPlan = createSongPlan (dawProject, new Song (List.of (new Section (null, 0, BEATS_PER_BAR)), Collections.emptyMap ()), mixerTracks);
            if (songPlan == null)
            {
                this.notifier.logError ("IDS_BENTO_NO_CONTENT");
                return false;
            }

            if (songPlan.firstDroppedSection != null)
                if (isArrangement)
                    this.notifier.logError ("IDS_BLACKBOX_TOO_MANY_SCENES", Integer.toString ((int) (songPlan.firstDroppedSection.start () / BEATS_PER_BAR) + 1));
                else
                    this.notifier.logError ("IDS_BLACKBOX_TOO_MANY_PROJECT_SCENES", String.valueOf (songPlan.firstDroppedSection.name ()));
            this.assignPads (songPlan);
            this.createNotes (songPlan);
            this.assignSequences (songPlan);
            if (this.isCancelled ())
                return false;

            final boolean isNewFolder = !presetFolder.exists ();
            if (isNewFolder && !presetFolder.mkdirs ())
            {
                this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_OUTPUT_DIR");
                return false;
            }
            if (this.writePreset (presetFolder, songPlan, MixerTrack.getVolume (master), splitter.getTempo (), mediaFiles))
                return true;
            if (isNewFolder)
                this.deleteProjectFolder (presetFolder);
            return false;
        }
    }


    /**
     * Convert the arrangement.
     *
     * @param dawProject The project
     * @param splitter Splits the arrangement
     * @param mixerTracks All tracks of the project
     * @return The result, null if the arrangement does not contain any notes or audio
     */
    private static SongPlan convertArrangement (final DawProjectContainer dawProject, final SongSplitter splitter, final List<MixerTrack> mixerTracks)
    {
        final List<Song> shortSongs = splitter.splitArrangement (NORMAL_LENGTH);
        if (shortSongs.isEmpty ())
            return null;
        // Longer scenes need less pads for loops. Ignore the markers only if more of the
        // arrangement
        // can be converted without them
        final List<Song> longSongs = splitter.splitArrangement (MAXIMUM_LENGTH);
        SongPlan result = null;
        for (final Song song: List.of (shortSongs.getFirst (), longSongs.getFirst (), shortSongs.getLast (), longSongs.getLast ()))
        {
            final SongPlan songPlan = createSongPlan (dawProject, song, mixerTracks);
            if (result == null || songPlan.length > result.length || songPlan.length == result.length && songPlan.numberOfLostSounds < result.numberOfLostSounds)
                result = songPlan;
            if (result.firstDroppedSection == null && result.numberOfLostSounds == 0)
                break;
        }
        return result;
    }


    /**
     * Create the tracks and scenes with their sequences and loops.
     *
     * @param dawProject The project
     * @param song The song, each section becomes a scene
     * @param mixerTracks All tracks of the project
     * @return The result
     */
    private static SongPlan createSongPlan (final DawProjectContainer dawProject, final Song song, final List<MixerTrack> mixerTracks)
    {
        final SongPlan songPlan = new SongPlan ();
        songPlan.tracks = SongTrack.create (PadTrack::new, dawProject, false, song.sections ().size (), mixerTracks, song.contents ());
        for (int i = 0; i < song.sections ().size (); i++)
        {
            final Section section = song.sections ().get (i);
            final SceneInfo scene = createScene (songPlan, section, i);

            final SceneInfo previous = songPlan.scenes.isEmpty () ? null : songPlan.scenes.getLast ();
            if (previous != null && previous.isSame (scene) && previous.playCount + scene.playCount <= BlackboxFormat.MAXIMUM_REPEATS)
                previous.playCount += scene.playCount;
            else
            {
                if (songPlan.scenes.size () == BlackboxFormat.MAXIMUM_SECTIONS)
                {
                    songPlan.firstDroppedSection = section;
                    break;
                }
                songPlan.scenes.add (scene);
                for (final Pattern pattern: scene.patterns)
                    if (!pattern.track.patterns.contains (pattern))
                        pattern.track.patterns.add (pattern);
                for (final Loop loop: scene.loops)
                    if (!loop.track.loops.contains (loop))
                        loop.track.loops.add (loop);
            }
            songPlan.length += section.length ();
        }
        final long numberOfSounds = createPadRequests (songPlan).stream ().filter (PadRequest::isPlayed).count ();
        songPlan.numberOfLostSounds = (int) Math.max (0, numberOfSounds - BlackboxFormat.NUMBER_OF_PADS);
        return songPlan;
    }


    /**
     * Create a scene. Its length is the one of the longest sequence, shorter sequences and loops
     * are repeated.
     *
     * @param songPlan The tracks and the previous scenes
     * @param section The section
     * @param index The index of the section
     * @return The scene
     */
    private static SceneInfo createScene (final SongPlan songPlan, final Section section, final int index)
    {
        final SceneInfo scene = new SceneInfo ();
        scene.name = section.name () == null || section.name ().isBlank () ? "Scene " + (songPlan.scenes.size () + 1) : section.name ();
        scene.length = SongSplitter.findRepeatedLength (songPlan.tracks.stream ().map (track -> track.sections.get (index)).toList (), BlackboxFormat.MAXIMUM_REPEATS, section.length ());
        scene.playCount = (int) Math.round (section.length () / scene.length);

        final Map<PadTrack, Double> lengths = new LinkedHashMap<> ();
        for (final PadTrack track: songPlan.tracks)
            if (!track.sections.get (index).isEmpty ())
                lengths.put (track, Double.valueOf (track.sections.get (index).findPeriod (scene.length, BEATS_PER_BAR)));
        // At least 1 sequence needs to have the full length
        final List<PadTrack> noteTracks = lengths.keySet ().stream ().filter (track -> !track.isAudio).toList ();
        if (!noteTracks.isEmpty () && noteTracks.stream ().noneMatch (track -> lengths.get (track).doubleValue () == scene.length))
            lengths.put (noteTracks.getFirst (), Double.valueOf (scene.length));

        for (final Map.Entry<PadTrack, Double> entry: lengths.entrySet ())
        {
            final PadTrack track = entry.getKey ();
            final double length = entry.getValue ().doubleValue ();
            final TrackContent content = track.sections.get (index).slice (0, length);
            final String key = length + "\n" + content.createKey ();
            if (track.isAudio)
                scene.loops.add (track.loops.stream ().filter (loop -> loop.key.equals (key)).findFirst ().orElseGet (() -> {
                    final Loop loop = new Loop ();
                    loop.track = track;
                    loop.name = scene.name;
                    loop.key = key;
                    loop.content = content;
                    loop.length = length;
                    return loop;
                }));
            else
                scene.patterns.add (track.patterns.stream ().filter (pattern -> pattern.key.equals (key)).findFirst ().orElseGet (() -> {
                    final Pattern pattern = new Pattern ();
                    pattern.track = track;
                    pattern.name = scene.name;
                    pattern.key = key;
                    pattern.content = content;
                    pattern.length = length;
                    return pattern;
                }));
        }
        return scene;
    }


    /**
     * Assign the pads to the multi-samples, the sounds of the drum kits and the loops. If there are
     * not enough pads, the sounds which are not audible are dropped first. The others are
     * distributed evenly: each track gets a pad for its most important sound, then for the second
     * one, ...
     *
     * @param songPlan The song
     */
    private void assignPads (final SongPlan songPlan)
    {
        final List<PadRequest> requests = createPadRequests (songPlan);
        requests.sort (Comparator.comparing (PadRequest::isPlayed, Comparator.reverseOrder ()).thenComparingInt (PadRequest::rank));
        final int count = Math.min (requests.size (), BlackboxFormat.NUMBER_OF_PADS);
        if (count < requests.size ())
            this.notifier.logError ("IDS_BLACKBOX_TOO_MANY_PADS", String.join (", ", requests.subList (count, requests.size ()).stream ().map (PadRequest::getName).toList ()));

        final Set<Integer> freePads = new TreeSet<> ();
        for (int i = 0; i < BlackboxFormat.NUMBER_OF_PADS; i++)
            freePads.add (Integer.valueOf (i));
        final List<PadRequest> otherRequests = new ArrayList<> ();
        for (final PadRequest request: requests.subList (0, count))
        {
            final Integer pad = Integer.valueOf (request.getPreferredPad ());
            if (freePads.remove (pad))
                request.track.pads.put (request.note, pad);
            else
                otherRequests.add (request);
        }
        for (final PadRequest request: otherRequests)
        {
            final Integer pad = freePads.iterator ().next ();
            freePads.remove (pad);
            if (request.loop == null)
                request.track.pads.put (request.note, pad);
            else
                request.loop.pad = pad.intValue ();
        }
    }


    /**
     * Collect all multi-samples, sounds of drum kits and loops which need a pad.
     *
     * @param songPlan The song
     * @return The requests
     */
    private static List<PadRequest> createPadRequests (final SongPlan songPlan)
    {
        final List<PadRequest> requests = new ArrayList<> ();
        for (final PadTrack track: songPlan.tracks)
        {
            final boolean isAudible = !track.mixerTrack.isMuted ();
            if (track.isAudio)
            {
                for (int i = 0; i < track.loops.size (); i++)
                    requests.add (new PadRequest (isAudible, i, track, null, track.loops.get (i)));
                continue;
            }

            final Map<Integer, Integer> noteCounts = new TreeMap<> ();
            for (final Pattern pattern: track.patterns)
                for (final NoteEvent note: pattern.content.notes)
                    noteCounts.merge (Integer.valueOf (note.key ()), Integer.valueOf (1), Integer::sum);
            final Set<Integer> playedNotes = noteCounts.keySet ();
            if (!track.isDrumTrack ())
            {
                requests.add (new PadRequest (isAudible && !playedNotes.isEmpty (), 0, track, ALL_NOTES, null));
                continue;
            }

            final Set<Integer> kitNotes = new TreeSet<> ();
            if (track.instrument != null)
            {
                for (final ISampleZone zone: track.instrument.source ().getMultisampleSource ().getAllSampleZones (false))
                    for (int note = Math.max (0, zone.getKeyLow ()); note <= Math.min (127, zone.getKeyHigh ()); note++)
                        kitNotes.add (Integer.valueOf (note));
                // Notes which do not play a sample are silent, no need to keep them
                playedNotes.retainAll (kitNotes);
            }
            // The sounds which are played most often are the most important ones
            final List<Integer> sortedNotes = new ArrayList<> (playedNotes);
            sortedNotes.sort (Comparator.comparing (noteCounts::get, Comparator.reverseOrder ()));
            for (int i = 0; i < sortedNotes.size (); i++)
                requests.add (new PadRequest (isAudible, i, track, sortedNotes.get (i), null));
            kitNotes.removeAll (playedNotes);
            for (final Integer note: kitNotes)
                requests.add (new PadRequest (false, requests.size (), track, note, null));
        }
        return requests;
    }


    /**
     * Convert the notes of the tracks to notes of the pads.
     *
     * @param songPlan The song
     */
    private void createNotes (final SongPlan songPlan)
    {
        for (final PadTrack track: songPlan.tracks)
        {
            final boolean isDrumTrack = track.isDrumTrack ();
            for (final Pattern pattern: track.patterns)
            {
                int cutNotes = 0;
                for (final NoteEvent note: pattern.content.notes)
                {
                    // The sounds without a pad are already logged
                    final Integer pad = track.getPad (note.key ());
                    if (pad == null)
                        continue;
                    if (note.isCut ())
                        cutNotes++;
                    pattern.notes.add (new PadNote (note.start (), note.end () - note.start (), pad.intValue (), isDrumTrack ? 0 : note.key (), note.velocity ()));
                }
                if (cutNotes > 0)
                    this.notifier.logError ("IDS_BENTO_NOTES_SHORTENED", track.mixerTrack.name (), pattern.name, Integer.toString (cutNotes));
            }
        }
    }


    /**
     * Assign the 16 sequences with their 4 layers. All layers of a sequence belong to the same
     * track since only one of them can be played. If this is not possible, the notes of all tracks
     * are combined to 1 sequence for each scene.
     *
     * @param songPlan The song
     */
    private void assignSequences (final SongPlan songPlan)
    {
        // The length of a scene is the one of its longest sequence. Therefore, scenes which contain
        // only loops or a rest need an empty sequence
        final Map<Double, Pattern> silentPatterns = new TreeMap<> ();
        for (final SceneInfo scene: songPlan.scenes)
            if (scene.patterns.isEmpty ())
                scene.patterns.add (silentPatterns.computeIfAbsent (Double.valueOf (scene.length), _ -> createPattern (scene)));

        final List<List<Pattern>> trackPatterns = new ArrayList<> ();
        for (final PadTrack track: songPlan.tracks)
            trackPatterns.add (track.patterns);
        trackPatterns.add (new ArrayList<> (silentPatterns.values ()));
        int position = 0;
        for (final List<Pattern> patterns: trackPatterns)
        {
            for (int i = 0; i < patterns.size (); i++)
                patterns.get (i).index = position * BlackboxFormat.SEQUENCE_LAYERS + i;
            position += (patterns.size () + BlackboxFormat.SEQUENCE_LAYERS - 1) / BlackboxFormat.SEQUENCE_LAYERS;
        }
        if (position <= BlackboxFormat.NUMBER_OF_SEQUENCES)
            return;

        this.notifier.log ("IDS_BLACKBOX_SEQUENCES_COMBINED");
        // There are more sequences than scenes
        final Map<List<Pattern>, Pattern> combinedPatterns = new LinkedHashMap<> ();
        for (final SceneInfo scene: songPlan.scenes)
        {
            final List<Pattern> patterns = new ArrayList<> (scene.patterns);
            final Pattern combined = combinedPatterns.computeIfAbsent (patterns, _ -> {
                final Pattern result = createPattern (scene);
                result.index = combinedPatterns.size ();
                for (final Pattern pattern: patterns)
                    for (double offset = 0; offset < scene.length - TrackContent.TOLERANCE; offset += pattern.length)
                        for (final PadNote note: pattern.notes)
                            result.notes.add (new PadNote (offset + note.start, note.length, note.pad, note.pitch, note.velocity));
                return result;
            });
            scene.patterns.clear ();
            scene.patterns.add (combined);
        }
    }


    private static Pattern createPattern (final SceneInfo scene)
    {
        final Pattern pattern = new Pattern ();
        pattern.name = scene.name;
        pattern.length = scene.length;
        return pattern;
    }


    private boolean writePreset (final File presetFolder, final SongPlan songPlan, final double masterVolume, final double tempo, final IMediaFiles mediaFiles) throws IOException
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
        XMLUtils.setIntegerAttribute (sessionElement, Music1010Tag.ATTR_VERSION, BlackboxFormat.VERSION);

        // The samples of the multi-samples are stored after the sequences
        final Element assetsElement = document.createElement (Music1010Tag.SESSION);
        final Map<Integer, Element> padElements = this.writePads (document, assetsElement, presetFolder, songPlan, masterVolume, tempo, mediaFiles);
        if (this.isCancelled ())
            return false;
        for (int column = 0; column <= BlackboxFormat.COLUMNS; column++)
            for (int row = 0; row < BlackboxFormat.ROWS; row++)
            {
                final Element padElement = column < BlackboxFormat.COLUMNS ? padElements.get (Integer.valueOf (row * BlackboxFormat.COLUMNS + column)) : null;
                sessionElement.appendChild (padElement == null ? createPad (document, row, column, true) : padElement);
            }

        writeSequences (document, sessionElement, songPlan);
        writeSections (document, sessionElement, songPlan);
        addCell (document, sessionElement, "delay", 0, -1, CELL_LAYER_EFFECT, DELAY_PARAMS);
        addCell (document, sessionElement, "reverb", 1, -1, CELL_LAYER_EFFECT, REVERB_PARAMS);
        addCell (document, sessionElement, "eq", 2, -1, CELL_LAYER_EFFECT, EQ_PARAMS);
        addCell (document, sessionElement, "null", 3, -1, CELL_LAYER_EFFECT, "");
        addCell (document, sessionElement, "null", 4, -1, CELL_LAYER_EFFECT, "");
        while (assetsElement.hasChildNodes ())
        {
            final Node assetNode = assetsElement.getFirstChild ();
            sessionElement.appendChild (assetNode);
        }
        this.writeSong (document, sessionElement, songPlan.scenes.size (), tempo);

        try
        {
            Files.write (new File (presetFolder, BlackboxFormat.PRESET_FILE).toPath (), XMLUtils.toString (document).getBytes (StandardCharsets.UTF_8));
            return true;
        }
        catch (final TransformerException ex)
        {
            throw new IOException (ex);
        }
    }


    /**
     * Write the sounds and loops of all pads.
     *
     * @param document The XML document
     * @param assetsElement Where to add the samples of the multi-samples
     * @param presetFolder The folder of the preset
     * @param songPlan The song
     * @param masterVolume The volume of the master track, there is no setting for it
     * @param tempo The tempo of the project
     * @param mediaFiles The audio files of the project
     * @return The cells of the used pads by their index, empty if cancelled
     * @throws IOException Could not write the samples
     */
    private Map<Integer, Element> writePads (final Document document, final Element assetsElement, final File presetFolder, final SongPlan songPlan, final double masterVolume, final double tempo, final IMediaFiles mediaFiles) throws IOException
    {
        // The path is relative to the root of the memory card
        final String presetPath = "\\" + BlackboxFormat.PRESETS_FOLDER + "\\" + presetFolder.getName ();
        final BlackboxInstrumentWriter instrumentWriter = new BlackboxInstrumentWriter (this.notifier, this::isCancelled, document, assetsElement, presetFolder, presetPath);
        final LoopRenderer renderer = new LoopRenderer (this.notifier, mediaFiles);
        final Map<Integer, Element> padElements = new TreeMap<> ();
        final Set<String> mutedTracks = new LinkedHashSet<> ();
        final Set<String> soloedTracks = new LinkedHashSet<> ();
        final List<String> tracksWithoutSound = new ArrayList<> ();
        for (final PadTrack track: songPlan.tracks)
        {
            if (this.isCancelled ())
                return Collections.emptyMap ();
            final MixerTrack mixerTrack = track.mixerTrack;
            if (mixerTrack.isMuted ())
                mutedTracks.add (mixerTrack.name ());
            if (mixerTrack.isSoloed ())
                soloedTracks.add (mixerTrack.name ());
            // The mute state of a pad is not stored in a preset
            final double volume = mixerTrack.isMuted () ? 0 : mixerTrack.volume () * masterVolume;
            final double gain = volume <= 0 ? BentoFormat.MINIMUM_GAIN * 2 : 20.0 * Math.log10 (volume);

            if (track.isAudio)
                for (final Loop loop: track.loops)
                {
                    if (this.isCancelled ())
                        return Collections.emptyMap ();
                    if (loop.pad >= 0)
                        padElements.put (Integer.valueOf (loop.pad), this.writeLoop (document, loop, presetFolder, presetPath, renderer, tempo, gain));
                }
            else if (track.instrument == null)
            {
                if (!track.pads.isEmpty ())
                    tracksWithoutSound.add (mixerTrack.name () + " (" + String.join (", ", track.pads.values ().stream ().map (pad -> Integer.toString (pad.intValue () + 1)).toList ()) + ")");
            }
            else if (!track.pads.isEmpty ())
            {
                this.notifier.log ("IDS_NOTIFY_WRITING_INSTRUMENT", mixerTrack.name ());
                if (track.isDrumTrack ())
                    this.writeDrumKit (document, padElements, track, instrumentWriter, gain);
                else
                {
                    final Integer pad = track.pads.get (ALL_NOTES);
                    final Element padElement = createPad (document, pad.intValue () / BlackboxFormat.COLUMNS, pad.intValue () % BlackboxFormat.COLUMNS, false);
                    if (instrumentWriter.writeMultisample (padElement, pad.intValue (), mixerTrack.name (), track.instrument.source (), gain, mixerTrack.panorama ()))
                        padElements.put (pad, padElement);
                }
                // The progress of the samples does not end the line
                this.notifier.logText ("\n");
            }
        }

        if (!mutedTracks.isEmpty ())
            this.notifier.logError ("IDS_BLACKBOX_MUTED_TRACKS", String.join (", ", mutedTracks));
        if (!soloedTracks.isEmpty ())
            this.notifier.logError ("IDS_BLACKBOX_SOLOED_TRACKS", String.join (", ", soloedTracks));
        if (!tracksWithoutSound.isEmpty ())
            this.notifier.logError ("IDS_BLACKBOX_LOAD_SOUND", String.join (", ", tracksWithoutSound));
        if (instrumentWriter.getNumberOfAssets () > BlackboxFormat.MAXIMUM_SAMPLES)
            this.notifier.logError ("IDS_BLACKBOX_TOO_MANY_SAMPLES", Integer.toString (instrumentWriter.getNumberOfAssets ()), Integer.toString (BlackboxFormat.MAXIMUM_SAMPLES));
        return padElements;
    }


    private void writeDrumKit (final Document document, final Map<Integer, Element> padElements, final PadTrack track, final BlackboxInstrumentWriter instrumentWriter, final double gain) throws IOException
    {
        final Map<Integer, List<ISampleZone>> padZones = ZoneTools.getPadZones (instrumentWriter.getGroups (track.instrument.source ().getMultisampleSource ()), track.pads);
        final int numberOfLostLayers = padZones.values ().stream ().mapToInt (zones -> zones.size () - 1).sum ();
        if (numberOfLostLayers > 0)
            this.notifier.logError ("IDS_BENTO_PAD_LAYERS_NOT_CONVERTED", track.mixerTrack.name (), Integer.toString (numberOfLostLayers));
        for (final Map.Entry<Integer, List<ISampleZone>> entry: padZones.entrySet ())
        {
            final int pad = entry.getKey ().intValue ();
            final Element padElement = createPad (document, pad / BlackboxFormat.COLUMNS, pad % BlackboxFormat.COLUMNS, false);
            instrumentWriter.writeDrumPad (padElement, entry.getValue (), track.instrument.source (), gain, track.mixerTrack.panorama ());
            padElements.put (entry.getKey (), padElement);
        }
    }


    private Element writeLoop (final Document document, final Loop loop, final File presetFolder, final String presetPath, final LoopRenderer renderer, final double tempo, final double gain) throws IOException
    {
        final MixerTrack mixerTrack = loop.track.mixerTrack;
        final String fileName = UniqueName.create (FileUtils.createSafeFilename (mixerTrack.name () + " " + loop.name) + ".wav", name -> new File (presetFolder, name).exists ());
        final File sampleFile = new File (presetFolder, fileName);
        this.notifier.log ("IDS_NOTIFY_WRITING_AUDIO_FILE", sampleFile.getAbsolutePath ());
        final int numberOfFrames = renderer.render (loop.content.audioParts, loop.length, tempo, mixerTrack.name (), sampleFile);

        final Element padElement = createPad (document, loop.pad / BlackboxFormat.COLUMNS, loop.pad % BlackboxFormat.COLUMNS, false);
        padElement.setAttribute (Music1010Tag.ATTR_FILENAME, presetPath + "\\" + fileName);
        final Element params = XMLUtils.getChildElementByName (padElement, Music1010Tag.PARAMS);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_CELL_MODE, BlackboxFormat.CELL_MODE_CLIP);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, BlackboxFormat.TRIGGER_TYPE_TOGGLE);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_LOOP_TRACK_LOOP_MODE, 1);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_BEAT_COUNT, (int) Math.round (loop.length));
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_SAMPLE_LENGTH, numberOfFrames);
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_LOOP_END, numberOfFrames);
        BlackboxInstrumentWriter.setMixer (params, gain, mixerTrack.panorama ());
        return padElement;
    }


    private static Element createPad (final Document document, final int row, final int column, final boolean isEmpty)
    {
        final Element padElement = createCell (document, isEmpty ? BlackboxFormat.CELL_EMPTY_PAD : BlackboxFormat.CELL_PAD, row, column, CELL_LAYER_PAD, isEmpty ? EMPTY_PAD_PARAMS : PAD_PARAMS);
        padElement.setAttribute (Music1010Tag.ATTR_FILENAME, "");
        return padElement;
    }


    private static void writeSequences (final Document document, final Element sessionElement, final SongPlan songPlan)
    {
        final Map<Integer, Pattern> patterns = new TreeMap<> ();
        for (final SceneInfo scene: songPlan.scenes)
            for (final Pattern pattern: scene.patterns)
                patterns.put (Integer.valueOf (pattern.index), pattern);

        // There is a hidden 5th column
        for (int column = 0; column <= BlackboxFormat.COLUMNS; column++)
            for (int row = 0; row < BlackboxFormat.ROWS; row++)
            {
                // The step mode is a setting of the sequence and not of its layers
                boolean isStepMode = true;
                if (column < BlackboxFormat.COLUMNS)
                    for (int layer = 0; layer < BlackboxFormat.SEQUENCE_LAYERS; layer++)
                    {
                        final Pattern pattern = patterns.get (Integer.valueOf ((row * BlackboxFormat.COLUMNS + column) * BlackboxFormat.SEQUENCE_LAYERS + layer));
                        isStepMode &= pattern == null || isOnGrid (pattern);
                    }

                for (int layer = 0; layer < BlackboxFormat.SEQUENCE_LAYERS; layer++)
                {
                    final Element cellElement = addCell (document, sessionElement, BlackboxFormat.CELL_SEQUENCE, row, column, CELL_LAYER_NOTES, SEQUENCE_PARAMS);
                    XMLUtils.setIntegerAttribute (cellElement, BlackboxFormat.ATTR_LAYER, layer);
                    final Element sequenceElement = XMLUtils.addElement (document, cellElement, Music1010Tag.SEQUENCE);
                    final Pattern pattern = column < BlackboxFormat.COLUMNS ? patterns.get (Integer.valueOf ((row * BlackboxFormat.COLUMNS + column) * BlackboxFormat.SEQUENCE_LAYERS + layer)) : null;
                    final Element params = XMLUtils.getChildElementByName (cellElement, Music1010Tag.PARAMS);
                    XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_STEP_MODE, isStepMode ? 1 : 0);
                    if (pattern == null)
                        continue;
                    final int stepLengthIndex = getStepLengthIndex (pattern);
                    final double stepLength = BentoFormat.getStepLength (stepLengthIndex);
                    XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_STEP_LENGTH, stepLengthIndex);
                    XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_STEP_COUNT, (int) Math.round (pattern.length / stepLength));
                    pattern.notes.sort (Comparator.comparingDouble (PadNote::start).thenComparingInt (PadNote::pad).thenComparingInt (PadNote::pitch));
                    for (final PadNote note: pattern.notes)
                        writeNote (document, sequenceElement, note, stepLength, BentoFormat.getTicksPerBeat (params, stepLength));
                }
            }
    }


    /**
     * Get the length of the steps of a sequence. Longer steps than 1/16 are only used if there
     * would be too many of them.
     *
     * @param pattern The notes
     * @return The index of the step length
     */
    private static int getStepLengthIndex (final Pattern pattern)
    {
        int index = 0;
        while (index < STEP_LENGTHS.length - 1 && pattern.length / BentoFormat.getStepLength (STEP_LENGTHS[index]) > BlackboxFormat.MAXIMUM_STEPS)
            index++;
        return STEP_LENGTHS[index];
    }


    /**
     * Check if all notes start and end on a step. Otherwise, the step mode needs to be off since
     * the blackbox moves the notes to the steps.
     *
     * @param pattern The notes
     * @return True if all notes are on the grid
     */
    private static boolean isOnGrid (final Pattern pattern)
    {
        final double stepLength = BentoFormat.getStepLength (getStepLengthIndex (pattern));
        for (final PadNote note: pattern.notes)
        {
            final double start = note.start / stepLength;
            final double end = (note.start + note.length) / stepLength;
            if (Math.abs (start - Math.round (start)) > STEP_TOLERANCE || Math.abs (end - Math.round (end)) > STEP_TOLERANCE)
                return false;
        }
        return true;
    }


    private static void writeNote (final Document document, final Element sequenceElement, final PadNote note, final double stepLength, final double ticksPerBeat)
    {
        final int start = (int) Math.round (note.start * ticksPerBeat);
        final int length = Math.max (1, (int) Math.round ((note.start + note.length) * ticksPerBeat) - start);
        final Element eventElement = XMLUtils.addElement (document, sequenceElement, Music1010Tag.SEQUENCE_EVENT);
        eventElement.setAttribute (Music1010Tag.ATTR_TYPE, "note");
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_STEP, (int) (note.start / stepLength + STEP_TOLERANCE));
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_PAD, BlackboxFormat.FIRST_PAD_CHANNEL + note.pad);
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_START, start);
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_PITCH, note.pitch);
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_STEP_COUNT, Math.max (1, (int) Math.round (note.length / stepLength)));
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_LENGTH, length);
        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_VELOCITY, note.velocity);
    }


    private static void writeSections (final Document document, final Element sessionElement, final SongPlan songPlan)
    {
        for (int i = 0; i < BlackboxFormat.MAXIMUM_SECTIONS; i++)
        {
            final SceneInfo scene = i < songPlan.scenes.size () ? songPlan.scenes.get (i) : null;
            final Element cellElement = addCell (document, sessionElement, BlackboxFormat.CELL_SECTION, i, 0, CELL_LAYER_SECTION, "");
            XMLUtils.setIntegerAttribute (cellElement, BlackboxFormat.ATTR_LAYER, 0);
            cellElement.setAttribute (BlackboxFormat.ATTR_NAME, scene == null ? "" : scene.name);
            XMLUtils.setIntegerAttribute (XMLUtils.getChildElementByName (cellElement, Music1010Tag.PARAMS), BlackboxFormat.ATTR_REPEATS, scene == null ? 1 : scene.playCount);

            // The layer of each active sequence, all pads use the layer 0
            final Map<Integer, Integer> activeItems = new TreeMap<> ();
            if (scene != null)
            {
                for (final Pattern pattern: scene.patterns)
                    activeItems.put (Integer.valueOf (pattern.index / BlackboxFormat.SEQUENCE_LAYERS), Integer.valueOf (pattern.index % BlackboxFormat.SEQUENCE_LAYERS));
                for (final Loop loop: scene.loops)
                    if (loop.pad >= 0)
                        activeItems.put (Integer.valueOf (BlackboxFormat.FIRST_PAD_CHANNEL + loop.pad), Integer.valueOf (0));
            }

            final Element sequenceElement = XMLUtils.addElement (document, cellElement, Music1010Tag.SEQUENCE);
            for (int item = 0; item < BlackboxFormat.NUMBER_OF_SEQUENCES; item++)
                for (final int channel: new int []
                {
                    item,
                    BlackboxFormat.FIRST_PAD_CHANNEL + item
                })
                {
                    final Integer layer = activeItems.get (Integer.valueOf (channel));
                    final Element eventElement = XMLUtils.addElement (document, sequenceElement, Music1010Tag.SEQUENCE_EVENT);
                    XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_STEP, 0);
                    // The first sequence has no attribute
                    if (channel > 0)
                        XMLUtils.setIntegerAttribute (eventElement, Music1010Tag.ATTR_EVENT_PAD, channel);
                    eventElement.setAttribute (Music1010Tag.ATTR_TYPE, BlackboxFormat.EVENT_SCENE_ITEM);
                    XMLUtils.setIntegerAttribute (eventElement, BlackboxFormat.ATTR_ITEM_LAYER, layer == null ? 0 : layer.intValue ());
                    XMLUtils.setIntegerAttribute (eventElement, BlackboxFormat.ATTR_ITEM_ACTIVE, layer == null ? 0 : 1);
                }
        }
    }


    private void writeSong (final Document document, final Element sessionElement, final int numberOfScenes, final double tempo)
    {
        final Element params = addParams (document, XMLUtils.addElement (document, sessionElement, Music1010Tag.CELL), SONG_PARAMS);
        ((Element) params.getParentNode ()).setAttribute (Music1010Tag.ATTR_TYPE, BlackboxFormat.CELL_SONG);
        final int blackboxTempo = Math.clamp (Math.round (tempo), BentoFormat.MINIMUM_TEMPO, BentoFormat.MAXIMUM_TEMPO);
        if (Math.abs (blackboxTempo - tempo) > 0.001)
            this.notifier.logError ("IDS_BLACKBOX_TEMPO_CHANGED", String.format (Locale.US, "%.3f", Double.valueOf (tempo)), Integer.toString (blackboxTempo));
        XMLUtils.setIntegerAttribute (params, Music1010Tag.ATTR_TEMPO, blackboxTempo);
        XMLUtils.setIntegerAttribute (params, BlackboxFormat.ATTR_SECTION_COUNT, numberOfScenes);
    }


    private static Element addCell (final Document document, final Element sessionElement, final String type, final int row, final int column, final int layer, final String params)
    {
        final Element cellElement = createCell (document, type, row, column, layer, params);
        sessionElement.appendChild (cellElement);
        return cellElement;
    }


    /**
     * Create a cell with parameters.
     *
     * @param document The document
     * @param type The type of the cell
     * @param row The row
     * @param column The column, not added if negative
     * @param layer The layer
     * @param params The parameters, separated by a space
     * @return The cell
     */
    private static Element createCell (final Document document, final String type, final int row, final int column, final int layer, final String params)
    {
        final Element cellElement = document.createElement (Music1010Tag.CELL);
        XMLUtils.setIntegerAttribute (cellElement, Music1010Tag.ATTR_ROW, row);
        if (column >= 0)
            XMLUtils.setIntegerAttribute (cellElement, Music1010Tag.ATTR_COLUMN, column);
        XMLUtils.setIntegerAttribute (cellElement, Music1010Tag.ATTR_LAYER, layer);
        cellElement.setAttribute (Music1010Tag.ATTR_TYPE, type);
        addParams (document, cellElement, params);
        return cellElement;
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
}
