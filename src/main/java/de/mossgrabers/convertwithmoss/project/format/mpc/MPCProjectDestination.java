// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.mpc;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import javax.sound.sampled.UnsupportedAudioFileException;

import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.file.AudioFileReaders;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPC3ProjectFile;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPCKeygroupCreator;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectDestination;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.MixerTrack;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.core.ZoneTools;
import de.mossgrabers.convertwithmoss.project.media.LoopRenderer;
import de.mossgrabers.convertwithmoss.project.timeline.ClipFlattener;
import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.AudioPart;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.NoteEvent;
import de.mossgrabers.tools.FileUtils;


/**
 * Converts a dawproject structure to an Akai MPC 3 project. The arrangement becomes one sequence
 * and each scene a row of the clip matrix.
 *
 * @author Jürgen Moßgraber
 */
public class MPCProjectDestination extends AbstractProjectTask<InfoSettingsUI> implements IProjectDestination<InfoSettingsUI>
{
    /** The number of bars of a sequence without any content, same as for a new one. */
    private static final int    DEFAULT_BARS   = 8;
    /** The maximum relative difference of the length of audio which is not stretched. */
    private static final double RATE_TOLERANCE = 0.0005;
    /** Used for tracks which are turned down. */
    private static final double MINIMUM_GAIN   = -120;


    /**
     * A clip of the clip matrix. All positions are in beats and relative to the first event which
     * can be played.
     *
     * @param name The name
     * @param content The notes and audio
     * @param start The position at which the playback starts
     * @param end The end of the clip
     * @param loopStart The start of the loop
     * @param isLooped True if the clip is looped, the end of the loop is the end of the clip
     */
    private record MatrixClip (String name, TrackContent content, double start, double end, double loopStart, boolean isLooped)
    {
        // Intentionally empty
    }


    /** A track of the MPC, contains either notes or audio. */
    private static class MPCTrack
    {
        MixerTrack                     mixerTrack;
        boolean                        isAudio;
        /** The name in the MPC project. */
        String                         name;
        /** The multi-sample or drum kit, null if there is none. */
        ProjectInstrument              instrument;
        TrackContent                   arrangement = new TrackContent ();
        /** The clips by the index of their row. */
        final Map<Integer, MatrixClip> matrixClips = new TreeMap<> ();


        boolean isDrumTrack ()
        {
            if (this.instrument != null)
                return this.instrument.isDrumKit ();
            final List<NoteEvent> notes = new ArrayList<> (this.arrangement.notes);
            for (final MatrixClip clip: this.matrixClips.values ())
                notes.addAll (clip.content.notes);
            return notes.stream ().allMatch (note -> note.channel () == MPCFormat.DRUM_CHANNEL);
        }
    }


    /** The state of one conversion. */
    private static class Conversion
    {
        DawProjectContainer           dawProject;
        TempoMap                      tempoMap;
        double                        tempo;
        BarMap                        barMap;
        final List<MPCTrack>          tracks      = new ArrayList<> ();
        final List<String>            rowNames    = new ArrayList<> ();
        MPC3ProjectFile               projectFile;
        File                          projectDataFolder;
        LoopRenderer                  renderer;
        /** The already created audio events by their content. */
        final Map<String, ObjectNode> audioEvents = new HashMap<> ();
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public MPCProjectDestination (final INotifier notifier)
    {
        super ("Akai MPC 3", "MPC", notifier, new InfoSettingsUI ("Akai MPC 3", "IDS_MPC_PROJECT_NOTE"));
    }


    /** {@inheritDoc} */
    @Override
    public File getOutputLocation (final String projectName, final File outputPath)
    {
        return new File (outputPath, FileUtils.createSafeFilename (projectName) + MPCFormat.PROJECT_ENDING);
    }


    /** {@inheritDoc} */
    @Override
    public boolean write (final DawProjectContainer dawProject, final File outputPath) throws IOException
    {
        final Project project = dawProject.getProject ();
        final File outputFile = this.getOutputLocation (dawProject.getName (), outputPath);

        try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
        {
            final Conversion conversion = new Conversion ();
            conversion.dawProject = dawProject;
            this.convertTempo (project, conversion);

            // Collect the content of all tracks
            final Map<String, Set<String>> messages = new TreeMap<> ();
            final List<MixerTrack> mixerTracks = new ArrayList<> ();
            final Channel master = MixerTrack.collect (project.structure, 1, false, mixerTracks);
            final Map<Track, TrackContent> arrangement = this.convertArrangement (project, conversion, messages);
            final Map<Track, Map<Integer, MatrixClip>> matrix = this.convertScenes (project, conversion, messages);
            createTracks (mixerTracks, arrangement, matrix, conversion);
            collectChannelMessages (mixerTracks, messages);
            for (final Map.Entry<String, Set<String>> message: messages.entrySet ())
                this.notifier.logError (message.getKey (), String.join (", ", message.getValue ()));
            if (conversion.tracks.isEmpty ())
            {
                this.notifier.logError ("IDS_BENTO_NO_CONTENT");
                return false;
            }
            if (this.isCancelled ())
                return false;

            conversion.projectDataFolder = new File (outputPath, FileUtils.getNameWithoutType (outputFile) + MPC3ProjectFile.PROJECT_DATA_SUFFIX);
            final boolean isNewFolder = !conversion.projectDataFolder.exists ();
            if (isNewFolder && !conversion.projectDataFolder.mkdirs ())
            {
                this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_OUTPUT_DIR");
                return false;
            }

            boolean isWritten = false;
            try
            {
                conversion.projectFile = new MPC3ProjectFile (this.notifier);
                conversion.renderer = new LoopRenderer (this.notifier, mediaFiles);
                isWritten = this.writeProject (outputFile, master, conversion);
            }
            finally
            {
                if (!isWritten && isNewFolder)
                    this.deleteProjectFolder (conversion.projectDataFolder);
            }
            return isWritten;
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
            if (channel.devices != null && !channel.devices.stream ().allMatch (ProjectInstrument::isReaperSampler))
                messages.computeIfAbsent ("IDS_BENTO_DEVICES_NOT_CONVERTED", _ -> new LinkedHashSet<> ()).add (mixerTrack.name ());
            // Bitwig creates a send to each effect track, which is turned down if not used
            if (channel.sends != null && channel.sends.stream ().anyMatch (send -> send.volume == null || send.volume.value == null || send.volume.value.doubleValue () > 0))
                messages.computeIfAbsent ("IDS_BENTO_TRACK_SENDS_NOT_CONVERTED", _ -> new LinkedHashSet<> ()).add (mixerTrack.name ());
        }
    }


    private void convertTempo (final Project project, final Conversion conversion)
    {
        double tempo = 120;
        if (project.transport != null && project.transport.tempo != null && project.transport.tempo.value != null)
            tempo = project.transport.tempo.value.doubleValue ();
        final Points tempoAutomation = project.arrangement == null ? null : project.arrangement.tempoAutomation;
        conversion.tempoMap = TempoMap.create (tempoAutomation, tempoAutomation == null || TimeUtils.updateIsBeats (tempoAutomation, TimeUtils.getArrangementTimeUnit (project.arrangement)), tempo);
        if (conversion.tempoMap.getTempoChanges ().size () > 1)
            this.notifier.logError ("IDS_MPC_TEMPO_CHANGES_NOT_CONVERTED");
        tempo = conversion.tempoMap.getTempoAt (0).getTempo ();
        conversion.tempo = Math.clamp (tempo, MPCFormat.MINIMUM_TEMPO, MPCFormat.MAXIMUM_TEMPO);
        if (conversion.tempo != tempo)
            this.notifier.logError ("IDS_MPC_TEMPO_LIMITED", String.format (Locale.US, "%.3f", Double.valueOf (tempo)), Integer.toString ((int) conversion.tempo));

        conversion.barMap = new BarMap (project, conversion.tempoMap);
        if (conversion.barMap.hasLostSignature ())
            this.notifier.logError ("IDS_MPC_TIME_SIGNATURE_NOT_CONVERTED");
    }


    private Map<Track, TrackContent> convertArrangement (final Project project, final Conversion conversion, final Map<String, Set<String>> messages)
    {
        if (project.arrangement == null || project.arrangement.lanes == null)
            return Collections.emptyMap ();
        final ClipFlattener flattener = new ClipFlattener (this.notifier, conversion.tempoMap, messages);
        flattener.addTimeline (project.arrangement.lanes, null, true);

        // Limit the length to the one of a sequence
        final double maximum = conversion.barMap.getPosition (MPCFormat.MAXIMUM_BARS);
        final Map<Track, TrackContent> contents = flattener.getContents ();
        if (contents.values ().stream ().anyMatch (content -> content.getEnd () > maximum + TrackContent.TOLERANCE))
        {
            this.notifier.logError ("IDS_MPC_ARRANGEMENT_TOO_LONG", Integer.toString (MPCFormat.MAXIMUM_BARS));
            contents.replaceAll ( (_, content) -> content.slice (0, maximum));
        }
        return contents;
    }


    /**
     * Convert all scenes to rows of the clip matrix.
     *
     * @param project The project
     * @param conversion The conversion
     * @param messages Where to add the names of the tracks which are not fully converted
     * @return The clips of the tracks by the index of their row
     */
    private Map<Track, Map<Integer, MatrixClip>> convertScenes (final Project project, final Conversion conversion, final Map<String, Set<String>> messages)
    {
        final Map<Track, Map<Integer, MatrixClip>> clips = new HashMap<> ();
        if (project.scenes == null)
            return clips;
        final boolean isBeats = TimeUtils.getArrangementTimeUnit (project.arrangement);
        // The tempo changes belong to the arrangement
        final TempoMap tempoMap = conversion.tempoMap.getStartTempo ();
        for (final Scene scene: project.scenes)
        {
            final List<ClipSlot> clipSlots = new ArrayList<> ();
            if (scene.content != null)
                collectClipSlots (scene.content, null, clipSlots);
            if (clipSlots.isEmpty ())
                continue;

            final Integer row = Integer.valueOf (conversion.rowNames.size ());
            conversion.rowNames.add (scene.name == null || scene.name.isBlank () ? "Scene " + (row.intValue () + 1) : scene.name);
            final boolean sceneIsBeats = TimeUtils.updateIsBeats (scene.content, isBeats);
            TimeUtils.setMissingDurations (clipSlots, sceneIsBeats, tempoMap);
            for (final ClipSlot clipSlot: clipSlots)
            {
                final MatrixClip clip = this.convertClip (clipSlot.clip, clipSlot.track, TimeUtils.updateIsBeats (clipSlot, sceneIsBeats), tempoMap, messages);
                if (clip != null)
                    clips.computeIfAbsent (clipSlot.track, _ -> new TreeMap<> ()).put (row, clip);
            }
        }
        return clips;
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
     * Convert a clip of a scene. Its loop is kept: only the content is flattened, from the first to
     * the last position which is played.
     *
     * @param clip The clip
     * @param track The track
     * @param isBeats True if the time unit of the slot is beats
     * @param tempoMap The tempo
     * @param messages Where to add the names of the tracks which are not fully converted
     * @return The clip, null if it has no content
     */
    private MatrixClip convertClip (final Clip clip, final Track track, final boolean isBeats, final TempoMap tempoMap, final Map<String, Set<String>> messages)
    {
        final boolean contentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, isBeats);
        final double contentScale = tempoMap.convertLength (0, 1, contentIsBeats, true);
        final double playStart = clip.playStart == null ? 0 : clip.playStart.doubleValue () * contentScale;
        final double loopStart = clip.loopStart == null ? 0 : clip.loopStart.doubleValue () * contentScale;
        final double loopEnd = clip.loopEnd == null ? -1 : clip.loopEnd.doubleValue () * contentScale;
        final boolean isLooped = loopEnd - loopStart > TrackContent.TOLERANCE && playStart < loopEnd;

        final double first = isLooped ? Math.min (playStart, loopStart) : playStart;
        final double length = isLooped ? loopEnd - first : tempoMap.convertLength (0, Math.max (0, TimeUtils.getDuration (clip)), isBeats, true);
        if (length <= 0)
        {
            messages.computeIfAbsent ("IDS_BENTO_CLIP_WITHOUT_LENGTH", _ -> new LinkedHashSet<> ()).add (String.valueOf (track.name));
            return null;
        }

        final Clip contentClip = new Clip ();
        contentClip.content = clip.content;
        contentClip.reference = clip.reference;
        contentClip.enable = clip.enable;
        contentClip.contentTimeUnit = contentIsBeats ? TimeUnit.BEATS : TimeUnit.SECONDS;
        contentClip.playStart = Double.valueOf (first / contentScale);
        contentClip.duration = Double.valueOf (length);
        // The fades are only applied once and not to each pass of a loop
        if (!isLooped)
        {
            contentClip.fadeInTime = clip.fadeInTime;
            contentClip.fadeOutTime = clip.fadeOutTime;
            contentClip.fadeTimeUnit = clip.fadeTimeUnit == null ? isBeats ? TimeUnit.BEATS : TimeUnit.SECONDS : clip.fadeTimeUnit;
        }
        final ClipFlattener flattener = new ClipFlattener (this.notifier, tempoMap, messages);
        flattener.addClip (contentClip, track, true, 0);
        final TrackContent content = flattener.getContents ().get (track);
        if (content == null || content.isEmpty ())
            return null;
        return new MatrixClip (clip.name, content.slice (0, length), playStart - first, length, isLooped ? loopStart - first : 0, isLooped);
    }


    /**
     * Create the tracks. Tracks which contain notes and audio are split. The order of the project
     * is kept. Tracks which only have an instrument are added as well.
     *
     * @param mixerTracks All tracks of the project
     * @param arrangement The content of the arrangement
     * @param matrix The clips of the clip matrix
     * @param conversion The conversion
     */
    private static void createTracks (final List<MixerTrack> mixerTracks, final Map<Track, TrackContent> arrangement, final Map<Track, Map<Integer, MatrixClip>> matrix, final Conversion conversion)
    {
        for (final MixerTrack mixerTrack: mixerTracks)
            for (final boolean isAudio: new boolean []
            {
                false,
                true
            })
            {
                final MPCTrack track = new MPCTrack ();
                track.mixerTrack = mixerTrack;
                track.isAudio = isAudio;
                track.instrument = isAudio ? null : conversion.dawProject.getInstrument (mixerTrack.track ()).orElse (null);
                final TrackContent content = arrangement.get (mixerTrack.track ());
                if (content != null)
                    track.arrangement = filter (content, isAudio);
                for (final Map.Entry<Integer, MatrixClip> entry: matrix.getOrDefault (mixerTrack.track (), Collections.emptyMap ()).entrySet ())
                {
                    final MatrixClip clip = entry.getValue ();
                    final TrackContent clipContent = filter (clip.content, isAudio);
                    if (!clipContent.isEmpty ())
                        track.matrixClips.put (entry.getKey (), new MatrixClip (clip.name, clipContent, clip.start, clip.end, clip.loopStart, clip.isLooped));
                }
                if (track.instrument != null || !track.arrangement.isEmpty () || !track.matrixClips.isEmpty ())
                    conversion.tracks.add (track);
            }
    }


    private static TrackContent filter (final TrackContent content, final boolean isAudio)
    {
        final TrackContent result = new TrackContent ();
        if (isAudio)
            result.audioParts.addAll (content.audioParts);
        else
            result.notes.addAll (content.notes);
        return result;
    }


    private boolean writeProject (final File outputFile, final Channel master, final Conversion conversion) throws IOException
    {
        if (conversion.tracks.size () > MPC3ProjectFile.MAX_TRACKS)
        {
            final List<MPCTrack> lostTracks = conversion.tracks.subList (MPC3ProjectFile.MAX_TRACKS, conversion.tracks.size ());
            this.notifier.logError ("IDS_MPC_TOO_MANY_TRACKS", Integer.toString (MPC3ProjectFile.MAX_TRACKS), String.join (", ", lostTracks.stream ().map (track -> track.mixerTrack.name ()).toList ()));
            lostTracks.clear ();
        }

        final MPCKeygroupCreator sampleWriter = new MPCKeygroupCreator (this.notifier)
        {
            /** {@inheritDoc} */
            @Override
            public boolean isCancelled ()
            {
                return MPCProjectDestination.this.isCancelled ();
            }
        };
        final ZoneTools zoneTools = new ZoneTools ();
        for (final MPCTrack track: conversion.tracks)
        {
            if (this.isCancelled ())
                return false;
            this.writeTrack (track, sampleWriter, zoneTools, conversion);
        }
        final List<String> silentTracks = conversion.tracks.stream ().filter (track -> !track.isAudio && track.instrument == null).map (track -> track.name).toList ();
        if (!silentTracks.isEmpty ())
            this.notifier.logError ("IDS_MPC_LOAD_PROGRAM", String.join (", ", silentTracks));

        final ObjectNode dataNode = conversion.projectFile.getDataNode ();
        dataNode.put ("masterTempo", conversion.tempo);
        ((ObjectNode) dataNode.get ("mixer")).put ("volume", MPC3ProjectFile.dbToVolume (toGain (MixerTrack.getVolume (master))));
        this.writeSequence (dataNode, conversion);
        this.writeClipMatrix (dataNode, conversion);
        if (this.isCancelled ())
            return false;

        // Do not touch an already existing file before everything else is written
        MPCKeygroupCreator.writeProjectFile (outputFile, conversion.projectFile);
        return true;
    }


    /**
     * Add a track with its instrument and mixer settings to the project and write its samples.
     *
     * @param track The track
     * @param sampleWriter Writes the samples
     * @param zoneTools Creates unique names for the samples
     * @param conversion The conversion
     * @throws IOException Could not write the samples
     */
    private void writeTrack (final MPCTrack track, final MPCKeygroupCreator sampleWriter, final ZoneTools zoneTools, final Conversion conversion) throws IOException
    {
        final MixerTrack mixerTrack = track.mixerTrack;
        final IInstrumentSource instrument = track.instrument == null ? new DefaultInstrumentSource (new DefaultMultisampleSource (null, new String []
        {
            mixerTrack.name ()
        }, mixerTrack.name ()), IInstrumentSource.MIDI_CHANNEL_OMNI) : track.instrument.source ();

        double gain = toGain (mixerTrack.volume ());
        if (track.instrument != null)
        {
            instrument.clipKeyRange ();
            final List<ISampleZone> zones = instrument.getMultisampleSource ().getAllSampleZones (false);
            zoneTools.createUniqueNames (zones, false);
            gain += applyInstrumentSettings (instrument, zones);
        }
        if (gain > MPCFormat.MAXIMUM_GAIN)
            this.notifier.logError ("IDS_MPC_VOLUME_LIMITED", mixerTrack.name (), String.format (Locale.US, "%.1f", Double.valueOf (gain)));

        instrument.setName (mixerTrack.name ());
        instrument.setGain (gain);
        instrument.setPanning (mixerTrack.panorama ());
        instrument.setMute (mixerTrack.isMuted ());
        instrument.setSolo (mixerTrack.isSoloed ());
        if (track.isAudio)
            conversion.projectFile.addAudioTrack (instrument);
        else if (track.isDrumTrack ())
            conversion.projectFile.addDrumTrack (instrument);
        else
        {
            final int numberOfKeygroups = conversion.projectFile.addTrack (instrument);
            if (numberOfKeygroups > 128)
                this.notifier.logError ("IDS_MPC_MORE_THAN_128_KEYGROUPS", Integer.toString (numberOfKeygroups));
        }
        track.name = conversion.projectFile.getLastTrackName ();

        if (track.instrument != null)
        {
            this.notifier.log ("IDS_NOTIFY_WRITING_INSTRUMENT", track.name);
            sampleWriter.writeProjectSamples (conversion.projectDataFolder, instrument.getMultisampleSource ());
            // The progress of the samples does not end the line
            this.notifier.logText ("\n");
        }
    }


    /**
     * The volume and panorama of the instrument are independent of the mixer. Apply them to the
     * samples.
     *
     * @param instrument The instrument
     * @param zones The zones of the instrument
     * @return The part of the volume in dB which exceeds the maximum of a sample
     */
    private static double applyInstrumentSettings (final IInstrumentSource instrument, final List<ISampleZone> zones)
    {
        double maximumGain = Double.NEGATIVE_INFINITY;
        for (final ISampleZone zone: zones)
        {
            zone.setGain (zone.getGain () + instrument.getGain ());
            zone.setPanning (Math.clamp (zone.getPanning () + instrument.getPanning (), -1, 1));
            maximumGain = Math.max (maximumGain, zone.getGain ());
        }
        final double excess = Math.max (0, maximumGain - MPCFormat.MAXIMUM_GAIN);
        if (excess > 0)
            for (final ISampleZone zone: zones)
                zone.setGain (zone.getGain () - excess);
        return excess;
    }


    private static double toGain (final double volume)
    {
        return volume <= 0 ? MINIMUM_GAIN : Math.max (MINIMUM_GAIN, 20.0 * Math.log10 (volume));
    }


    /**
     * Write the arrangement as a sequence.
     *
     * @param dataNode The data of the project
     * @param conversion The conversion
     * @throws IOException Could not write an audio file
     */
    private void writeSequence (final ObjectNode dataNode, final Conversion conversion) throws IOException
    {
        double end = 0;
        for (final MPCTrack track: conversion.tracks)
            end = Math.max (end, track.arrangement.getEnd ());
        int numberOfBars = end > 0 ? Math.max (1, conversion.barMap.getNextBar (end)) : DEFAULT_BARS;
        // There might be markers after the last clip
        final Map<Double, String> markers = getMarkers (conversion);
        for (final Double position: markers.keySet ())
            numberOfBars = Math.max (numberOfBars, conversion.barMap.getNextBar (position.doubleValue () + 2 * TrackContent.TOLERANCE));
        final double length = conversion.barMap.getPosition (numberOfBars);

        final ObjectNode sequenceNode = conversion.projectFile.createPart ("sequence");
        sequenceNode.put ("name", conversion.dawProject.getName ());
        sequenceNode.put ("bpm", conversion.tempo);
        sequenceNode.put ("lengthBars", numberOfBars);
        sequenceNode.put ("loopStartBar", 0);
        sequenceNode.put ("loopEndBar", numberOfBars);
        sequenceNode.put ("lengthPulses", toPulses (length));
        sequenceNode.put ("loopStartPulses", 0);
        sequenceNode.put ("loopEndPulses", toPulses (length));

        final List<BarMap.Signature> signatures = conversion.barMap.getSignatures ().stream ().filter (signature -> signature.bar () < sequenceNode.get ("lengthBars").asInt ()).toList ();
        writeSignatures ((ObjectNode) sequenceNode.get ("timeSignatureTrack"), signatures);
        this.writeLocators (sequenceNode, markers, conversion);

        // All tracks have a clip incl. the buses
        final Map<String, MPCTrack> tracks = new HashMap<> ();
        for (final MPCTrack track: conversion.tracks)
            tracks.put (track.name, track);
        final ArrayNode clipsNode = ((ArrayNode) sequenceNode.get ("trackClipMaps")).removeAll ().addArray ();
        for (final String trackName: conversion.projectFile.getSortedTrackNames ())
        {
            final MPCTrack track = tracks.get (trackName);
            final TrackContent content = track == null ? new TrackContent () : track.arrangement;
            this.addClip (clipsNode, trackName, trackName, new MatrixClip (null, content, 0, length, 0, true), signatures, conversion);
        }

        final ObjectNode entryNode = ((ArrayNode) dataNode.get ("sequences")).removeAll ().addObject ();
        entryNode.put ("key", 0);
        entryNode.set ("value", sequenceNode);
        dataNode.put ("currentSequence", 0);
    }


    /**
     * Get all markers of the arrangement which are in the range of a sequence.
     *
     * @param conversion The conversion
     * @return The names of the markers by their position in beats
     */
    private static Map<Double, String> getMarkers (final Conversion conversion)
    {
        final Map<Double, String> markers = new TreeMap<> ();
        final Project project = conversion.dawProject.getProject ();
        if (project.arrangement == null || project.arrangement.markers == null)
            return markers;
        final double maximum = conversion.barMap.getPosition (MPCFormat.MAXIMUM_BARS - 1);
        final boolean isBeats = TimeUtils.updateIsBeats (project.arrangement.markers, TimeUtils.getArrangementTimeUnit (project.arrangement));
        for (final Marker marker: project.arrangement.markers.markers)
        {
            final double position = isBeats ? marker.time : TempoConverter.secondsToBeats (marker.time, conversion.tempoMap.getTempoChanges ());
            if (position >= 0 && position < maximum)
                markers.put (Double.valueOf (position), marker.name == null ? "" : marker.name);
        }
        return markers;
    }


    /**
     * Convert the markers to locators.
     *
     * @param sequenceNode The sequence
     * @param markers The markers
     * @param conversion The conversion
     */
    private void writeLocators (final ObjectNode sequenceNode, final Map<Double, String> markers, final Conversion conversion)
    {
        final ArrayNode namesNode = (ArrayNode) sequenceNode.get ("locators").get ("names");
        final ArrayNode positionsNode = (ArrayNode) sequenceNode.get ("locators").get ("positions");
        final List<String> lostMarkers = new ArrayList<> ();
        int index = 0;
        for (final Map.Entry<Double, String> marker: markers.entrySet ())
        {
            if (index >= MPCFormat.NUMBER_OF_LOCATORS)
            {
                lostMarkers.add (marker.getValue ());
                continue;
            }
            if (!marker.getValue ().isBlank ())
                namesNode.set (index, marker.getValue ());
            final double position = marker.getKey ().doubleValue ();
            final BarMap.Signature signature = conversion.barMap.getSignature (position);
            final long pulses = toPulses (position - signature.position ());
            final long pulsesPerBeat = toPulses (signature.getBeatLength ());
            final long pulsesPerBar = signature.numerator () * pulsesPerBeat;
            final ObjectNode positionNode = (ObjectNode) positionsNode.get (index);
            positionNode.put ("bar", signature.bar () + pulses / pulsesPerBar);
            positionNode.put ("beat", pulses % pulsesPerBar / pulsesPerBeat);
            positionNode.put ("pulse", pulses % pulsesPerBar % pulsesPerBeat);
            index++;
        }
        if (!lostMarkers.isEmpty ())
            this.notifier.logError ("IDS_MPC_TOO_MANY_MARKERS", Integer.toString (MPCFormat.NUMBER_OF_LOCATORS), String.join (", ", lostMarkers));
    }


    /**
     * Write the scenes as rows of the clip matrix.
     *
     * @param dataNode The data of the project
     * @param conversion The conversion
     * @throws IOException Could not write an audio file
     */
    private void writeClipMatrix (final ObjectNode dataNode, final Conversion conversion) throws IOException
    {
        final ArrayNode rowsNode = ((ArrayNode) dataNode.get ("sharedClipMatrixData")).removeAll ();
        final int numberOfRows = Math.max (MPCFormat.NUMBER_OF_CLIP_ROWS, conversion.rowNames.size ());
        final List<BarMap.Signature> signatures = conversion.barMap.getSignatures ().subList (0, 1);
        final List<MPCTrack> sortedTracks = new ArrayList<> (conversion.tracks);
        sortedTracks.sort (Comparator.comparing (track -> track.name));
        for (int i = 0; i < numberOfRows; i++)
        {
            final ObjectNode rowNode = conversion.projectFile.createPart ("clipRow");
            rowNode.put ("name", i < conversion.rowNames.size () ? conversion.rowNames.get (i) : Integer.toString (i + 1));
            rowNode.put ("optionalColour", MPC3ProjectFile.getClipRowColour (i));
            final ArrayNode clipsNode = (ArrayNode) rowNode.get ("clips");
            for (final MPCTrack track: sortedTracks)
            {
                final MatrixClip clip = track.matrixClips.get (Integer.valueOf (i));
                if (clip != null)
                    this.addClip (clipsNode, track.name, clip.name == null || clip.name.isBlank () ? track.name : clip.name, clip, signatures, conversion);
            }
            rowsNode.add (rowNode);
        }

        // There is one assignment for each row and one for the arrangement
        final ArrayNode groupsNode = (ArrayNode) dataNode.get ("rowLaunchSnapshotAssignments").get ("controlGroupData");
        while (groupsNode.size () < numberOfRows + 1)
            groupsNode.add (groupsNode.get (0).deepCopy ());
    }


    private static void writeSignatures (final ObjectNode parentNode, final List<BarMap.Signature> signatures)
    {
        final ArrayNode signaturesNode = parentNode.putArray ("timeSignatures");
        for (final BarMap.Signature signature: signatures)
        {
            final ObjectNode signatureNode = signaturesNode.addObject ();
            signatureNode.put ("beatsPerBar", signature.numerator ());
            signatureNode.put ("beatLength", toPulses (signature.getBeatLength ()));
            signatureNode.put ("barStart", signature.bar ());
        }
    }


    /**
     * Add a clip to the arrangement or a row of the clip matrix.
     *
     * @param clipsNode Where to add the clip
     * @param trackName The name of the track, which is used as the reference
     * @param clipName The name of the clip
     * @param clip The clip
     * @param signatures The time signatures
     * @param conversion The conversion
     * @throws IOException Could not write an audio file
     */
    private void addClip (final ArrayNode clipsNode, final String trackName, final String clipName, final MatrixClip clip, final List<BarMap.Signature> signatures, final Conversion conversion) throws IOException
    {
        final ObjectNode clipNode = conversion.projectFile.createPart ("clip");
        clipNode.put ("name", clipName);
        clipNode.put ("startPulses", toPulses (clip.start));
        clipNode.put ("endPulses", toPulses (clip.end));
        clipNode.put ("loopStartPulses", toPulses (clip.loopStart));
        clipNode.put ("loopEndPulses", toPulses (clip.end));
        clipNode.put ("loop", clip.isLooped);
        writeSignatures ((ObjectNode) clipNode.get ("timeSignatureList"), signatures);

        final ArrayNode eventsNode = (ArrayNode) clipNode.get ("eventList").get ("events");
        final List<NoteEvent> notes = new ArrayList<> (clip.content.notes);
        notes.sort (Comparator.comparingDouble (NoteEvent::start).thenComparingInt (NoteEvent::key));
        for (final NoteEvent note: notes)
        {
            final ObjectNode eventNode = conversion.projectFile.createPart ("noteEvent");
            final long start = toPulses (note.start ());
            eventNode.put ("time", start);
            final ObjectNode noteNode = (ObjectNode) eventNode.get ("note");
            noteNode.put ("note", note.key ());
            noteNode.put ("velocity", note.velocity () / 127.0);
            noteNode.put ("length", Math.max (1, toPulses (note.end ()) - start));
            eventsNode.add (eventNode);
        }
        this.addAudioEvents (eventsNode, trackName, clip.content, conversion);

        final ObjectNode entryNode = clipsNode.addObject ();
        entryNode.put ("key", trackName);
        entryNode.set ("value", clipNode);
    }


    /**
     * Add the audio events. Overlapping parts, e.g. cross-fades, are combined. Repeated parts use
     * the same audio file.
     *
     * @param eventsNode Where to add the events
     * @param trackName The name of the track
     * @param content The content of the clip
     * @param conversion The conversion
     * @throws IOException Could not write an audio file
     */
    private void addAudioEvents (final ArrayNode eventsNode, final String trackName, final TrackContent content, final Conversion conversion) throws IOException
    {
        final List<AudioPart> parts = new ArrayList<> (content.audioParts);
        parts.sort (Comparator.comparingDouble (AudioPart::start));
        int i = 0;
        while (i < parts.size ())
        {
            if (this.isCancelled ())
                return;
            final double start = parts.get (i).start ();
            double end = parts.get (i).end ();
            i++;
            while (i < parts.size () && parts.get (i).start () < end - TrackContent.TOLERANCE)
            {
                end = Math.max (end, parts.get (i).end ());
                i++;
            }

            final TrackContent slice = content.slice (start, end);
            final String key = toPulses (end - start) + "\n" + slice.createKey ();
            ObjectNode eventNode = conversion.audioEvents.get (key);
            if (eventNode == null)
            {
                eventNode = this.createAudioEvent (trackName, slice, end - start, conversion);
                conversion.audioEvents.put (key, eventNode);
            }
            eventNode = eventNode.deepCopy ();
            eventNode.put ("time", toPulses (start));
            eventsNode.add (eventNode);
        }
    }


    private ObjectNode createAudioEvent (final String trackName, final TrackContent content, final double length, final Conversion conversion) throws IOException
    {
        final File folder = conversion.projectDataFolder;
        final String fileName = UniqueName.create (FileUtils.createSafeFilename (trackName) + ".WAV", name -> conversion.audioEvents.values ().stream ().anyMatch (event -> name.equalsIgnoreCase (event.get ("audio").get ("sample").get ("path").asText ())) || new File (folder, name).exists ());
        final File audioFile = new File (folder, fileName);
        this.notifier.log ("IDS_NOTIFY_WRITING_AUDIO_FILE", audioFile.getAbsolutePath ());
        final int numberOfFrames = conversion.renderer.render (content.audioParts, length, conversion.tempo, trackName, audioFile);
        final double sampleRate;
        try
        {
            sampleRate = AudioFileReaders.getAudioFileFormat (audioFile).getFormat ().getSampleRate ();
        }
        catch (final UnsupportedAudioFileException ex)
        {
            throw new IOException (ex);
        }

        // The audio is stored with its original tempo, the MPC needs to stretch it if this is not
        // the one of the project
        final double audioTempo = length * 60.0 * sampleRate / Math.max (1, numberOfFrames);
        final boolean isStretched = Math.abs (audioTempo / conversion.tempo - 1) > RATE_TOLERANCE;

        final ObjectNode eventNode = conversion.projectFile.createPart ("audioEvent");
        final ObjectNode audioNode = (ObjectNode) eventNode.get ("audio");
        final String name = FileUtils.getNameWithoutType (audioFile);
        audioNode.put ("name", name);
        audioNode.put ("tempo", isStretched ? audioTempo : conversion.tempo);
        audioNode.put ("warpEnable", isStretched);
        audioNode.put ("sliceStart", 0);
        audioNode.put ("sliceEnd", numberOfFrames);
        audioNode.put ("length", toPulses (length));
        final ObjectNode sampleNode = (ObjectNode) audioNode.get ("sample");
        sampleNode.put ("name", name);
        sampleNode.put ("path", fileName);
        ((ObjectNode) sampleNode.get ("metadata")).put ("tempo", audioTempo);
        conversion.projectFile.addSample (sampleNode.deepCopy ());
        return eventNode;
    }


    private static long toPulses (final double beats)
    {
        return Math.round (beats * MPCFormat.PULSES_PER_BEAT);
    }
}
