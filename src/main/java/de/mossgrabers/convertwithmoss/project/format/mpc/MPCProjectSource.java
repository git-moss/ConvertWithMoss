// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.mpc;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.UnsupportedAudioFileException;

import com.bitwig.dawproject.Arrangement;
import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.ContentType;
import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.Interpolation;
import com.bitwig.dawproject.MetaData;
import com.bitwig.dawproject.MixerRole;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Referenceable;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Transport;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;
import com.bitwig.dawproject.timeline.TimeSignaturePoint;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Warps;
import com.fasterxml.jackson.databind.JsonNode;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.file.AudioFileReaders;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPC3FileReader;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPC3FileReader.JSONFormat;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPC3FileReader.JsonDocument;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPC3ProjectFile;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.reaper.ReaperMediaFiles;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Converts an Akai MPC 3 project file into a dawproject structure. Needs to be state-less. All
 * positions and lengths are in beats (quarter notes).
 *
 * @author Jürgen Moßgraber
 */
public class MPCProjectSource extends AbstractProjectTask<InfoSettingsUI> implements IProjectSource<InfoSettingsUI>
{
    private static final String MSG_AUTOMATION     = "IDS_MPC_AUTOMATION_NOT_CONVERTED";
    private static final String MSG_NOTE_SETTINGS  = "IDS_MPC_NOTE_SETTINGS_NOT_CONVERTED";
    private static final String MSG_AUDIO_SETTINGS = "IDS_MPC_AUDIO_SETTINGS_NOT_CONVERTED";
    private static final String MSG_EFFECTS        = "IDS_MPC_EFFECTS_NOT_CONVERTED";
    private static final String MSG_SENDS          = "IDS_MPC_SENDS_NOT_CONVERTED";
    private static final String MSG_SUBMIX         = "IDS_MPC_SUBMIX_CONVERTED";
    private static final String MSG_PLUGINS        = "IDS_MPC_PLUGINS_NOT_CONVERTED";
    private static final String TAG_LENGTH         = "length";
    private static final String TAG_PROGRAM        = "program";
    private static final String TAG_TRANSPOSITION  = "transposition";
    private static final String TAG_VALUE          = "value";
    private static final String TAG_VOLUME         = "volume";


    /** The state of one conversion. */
    private static class Conversion
    {
        File                           sourceFile;
        DawProjectContainer            dawProject;
        IMediaFiles                    mediaFiles;
        double                         tempo;
        /** The tracks by their name, which are used as references in the clips. */
        final Map<String, TrackInfo>   tracks      = new LinkedHashMap<> ();
        /** The paths of the audio files in the project by their file. */
        final Map<File, String>        samplePaths = new HashMap<> ();
        /** The names of the tracks for each message. */
        final Map<String, Set<String>> messages    = new TreeMap<> ();


        void addMessage (final String messageID, final TrackInfo track)
        {
            this.messages.computeIfAbsent (messageID, _ -> new LinkedHashSet<> ()).add (track.track.name);
        }
    }


    /** A track with its settings which are applied to the notes. */
    private static class TrackInfo
    {
        Track   track;
        boolean isDrum;
        int     transposition;
        double  velocityScale;
        /** The length after which the track is repeated, 0 to use the one of the sequence. */
        double  length;
    }


    /**
     * A sequence at its position in the arrangement.
     *
     * @param node The sequence
     * @param position The position
     * @param length The length
     */
    private record PlacedSequence (JsonNode node, double position, double length)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public MPCProjectSource (final INotifier notifier)
    {
        super ("Akai MPC 3", "MPC", notifier, new InfoSettingsUI ("Akai MPC 3", "IDS_SELECT_MPC_PROJECT_FILE"), MPCFormat.PROJECT_ENDING);
    }


    /** {@inheritDoc} */
    @Override
    public DawProjectContainer read (final File sourceFile) throws IOException, ParseException
    {
        Referenceable.setAutoID (true);

        final MPC3FileReader reader = new MPC3FileReader (this.notifier, this::isCancelled, (name, groups) -> {
            final IMultisampleSource multisampleSource = new DefaultMultisampleSource (sourceFile, new String []
            {
                name
            }, name);
            multisampleSource.setGroups (groups);
            return multisampleSource;
        });
        final Optional<JsonDocument> document = reader.loadJsonDocument (sourceFile);
        if (document.isEmpty ())
            return null;
        final JsonNode dataNode = document.get ().root ().get ("data");
        if (dataNode == null || document.get ().jsonFormat () != JSONFormat.PROJECT)
        {
            this.notifier.logError ("IDS_MPC_DATA_MISSING");
            return null;
        }

        try (final IMediaFiles mediaFiles = new ReaperMediaFiles (); final DawProjectContainer dawProject = new DawProjectContainer (this.getProjectName (sourceFile), mediaFiles))
        {
            final Project project = dawProject.getProject ();
            project.application.name = "Akai MPC (converted with " + Functions.getMessage ("TITLE") + ")";
            project.application.version = dataNode.path ("version").asText ();
            convertMetadata (dataNode.path ("info"), dawProject);

            final Conversion conversion = new Conversion ();
            conversion.sourceFile = sourceFile.getAbsoluteFile ();
            conversion.dawProject = dawProject;
            conversion.mediaFiles = mediaFiles;

            final List<PlacedSequence> sequences = placeSequences (dataNode);
            convertTransport (dataNode, sequences, conversion);

            final Track masterTrack = this.convertMaster (dataNode.path ("mixer"));
            for (final JsonNode trackNode: dataNode.path ("tracks"))
            {
                if (this.isCancelled ())
                    return null;
                final int programType = trackNode.path (TAG_PROGRAM).path ("type").asInt (-1);
                if (programType < 0 || programType > MPCFormat.PROGRAM_AUDIO)
                    continue;
                final TrackInfo trackInfo = convertTrack (dataNode, trackNode, programType, masterTrack.channel, conversion);
                conversion.tracks.put (trackInfo.track.name, trackInfo);
                project.structure.add (trackInfo.track);
                readInstrument (reader, dataNode, trackNode, trackInfo, conversion);
            }
            project.structure.add (masterTrack);

            this.convertArrangement (sequences, conversion);
            this.convertScenes (dataNode, conversion);
            if (this.isCancelled ())
                return null;

            for (final Map.Entry<String, Set<String>> message: conversion.messages.entrySet ())
                this.notifier.logError (message.getKey (), String.join (", ", message.getValue ()));
            return dawProject;
        }
    }


    private static void convertMetadata (final JsonNode infoNode, final DawProjectContainer dawProject)
    {
        final MetaData metadata = dawProject.getMetadata ();
        final String title = infoNode.path ("title").asText ("");
        metadata.title = title.isBlank () ? dawProject.getName () : title;
        metadata.artist = getText (infoNode, "artist");
        metadata.originalArtist = getText (infoNode, "originalArtist");
        metadata.album = getText (infoNode, "album");
        metadata.year = getText (infoNode, "year");
        metadata.genre = getText (infoNode, "genre");
        metadata.copyright = getText (infoNode, "copyright");
        metadata.comment = getText (infoNode, "notes");
    }


    private static String getText (final JsonNode node, final String name)
    {
        final String text = node.path (name).asText ("");
        return text.isBlank () ? null : text;
    }


    /**
     * Get the sequences in the order in which they are played: if there is a song, the first one is
     * used. Otherwise, all sequences are played one after the other.
     *
     * @param dataNode The data of the project
     * @return The sequences, there might be none
     */
    private static List<PlacedSequence> placeSequences (final JsonNode dataNode)
    {
        final Map<Integer, JsonNode> sequences = new TreeMap<> ();
        for (final JsonNode sequenceNode: dataNode.path ("sequences"))
            sequences.put (Integer.valueOf (sequenceNode.path ("key").asInt ()), sequenceNode.path (TAG_VALUE));

        final List<JsonNode> order = new ArrayList<> ();
        for (final JsonNode songNode: dataNode.path ("songs"))
        {
            for (final JsonNode itemNode: songNode.path ("items"))
            {
                // The dots are part of the names
                final JsonNode sequenceNode = sequences.get (Integer.valueOf (itemNode.path ("item.sequenceIndex").asInt (-1)));
                if (sequenceNode != null)
                    for (int i = 0; i < Math.max (1, itemNode.path ("item.repeats").asInt (1)); i++)
                        order.add (sequenceNode);
            }
            if (!order.isEmpty ())
                break;
        }
        if (order.isEmpty ())
            order.addAll (sequences.values ());

        final List<PlacedSequence> result = new ArrayList<> ();
        double position = 0;
        for (final JsonNode sequenceNode: order)
        {
            final double length = toBeats (sequenceNode, "lengthPulses");
            if (length <= 0)
                continue;
            result.add (new PlacedSequence (sequenceNode, position, length));
            position += length;
        }
        return result;
    }


    /**
     * Convert the tempo and time signatures. Each sequence can have a different tempo.
     *
     * @param dataNode The data of the project
     * @param sequences The sequences
     * @param conversion The conversion
     */
    private static void convertTransport (final JsonNode dataNode, final List<PlacedSequence> sequences, final Conversion conversion)
    {
        final Project project = conversion.dawProject.getProject ();
        project.arrangement = new Arrangement ();
        final double masterTempo = dataNode.path ("masterTempo").asDouble (120);
        final boolean isMasterTempo = dataNode.path ("masterTempoEnabled").asBoolean (false);

        final Points tempoEnvelope = new Points ();
        tempoEnvelope.unit = Unit.BPM;
        TimeUtils.setTimeUnit (tempoEnvelope, true);
        final Points signatureEnvelope = new Points ();
        TimeUtils.setTimeUnit (signatureEnvelope, true);
        double previousTempo = 0;
        for (final PlacedSequence sequence: sequences)
        {
            final double tempo = isMasterTempo || !sequence.node.path ("tempoEnable").asBoolean (true) ? masterTempo : sequence.node.path ("bpm").asDouble (masterTempo);
            if (tempo != previousTempo)
            {
                // A jump are 2 points at the same position
                if (previousTempo > 0)
                    tempoEnvelope.points.add (Utility.createPoint (sequence.position, previousTempo, Interpolation.LINEAR));
                tempoEnvelope.points.add (Utility.createPoint (sequence.position, tempo, Interpolation.LINEAR));
                previousTempo = tempo;
            }

            for (final JsonNode signatureNode: sequence.node.path ("timeSignatureTrack").path ("timeSignatures"))
            {
                final TimeSignaturePoint point = new TimeSignaturePoint ();
                point.time = Double.valueOf (sequence.position + barToBeats (sequence.node, signatureNode.path ("barStart").asInt (0)));
                point.numerator = Integer.valueOf (Math.max (1, signatureNode.path ("beatsPerBar").asInt (4)));
                point.denominator = Integer.valueOf (Math.max (1, 4 * MPCFormat.PULSES_PER_BEAT / Math.max (1, signatureNode.path ("beatLength").asInt (MPCFormat.PULSES_PER_BEAT))));
                final TimeSignaturePoint previous = signatureEnvelope.points.isEmpty () ? null : (TimeSignaturePoint) signatureEnvelope.points.get (signatureEnvelope.points.size () - 1);
                if (previous == null || !previous.numerator.equals (point.numerator) || !previous.denominator.equals (point.denominator))
                    signatureEnvelope.points.add (point);
            }
        }

        conversion.tempo = tempoEnvelope.points.isEmpty () ? masterTempo : ((RealPoint) tempoEnvelope.points.get (0)).value.doubleValue ();
        project.transport = new Transport ();
        project.transport.tempo = Utility.createRealParameter (Unit.BPM, MPCFormat.MINIMUM_TEMPO, MPCFormat.MAXIMUM_TEMPO, conversion.tempo);
        project.transport.timeSignature = new TimeSignatureParameter ();
        final TimeSignaturePoint signature = signatureEnvelope.points.isEmpty () ? null : (TimeSignaturePoint) signatureEnvelope.points.get (0);
        project.transport.timeSignature.numerator = signature == null ? Integer.valueOf (4) : signature.numerator;
        project.transport.timeSignature.denominator = signature == null ? Integer.valueOf (4) : signature.denominator;
        if (tempoEnvelope.points.size () > 1)
        {
            tempoEnvelope.target.parameter = project.transport.tempo;
            project.arrangement.tempoAutomation = tempoEnvelope;
        }
        if (signatureEnvelope.points.size () > 1)
        {
            signatureEnvelope.target.parameter = project.transport.timeSignature;
            project.arrangement.timeSignatureAutomation = signatureEnvelope;
        }
    }


    /**
     * Get the position of a bar in a sequence.
     *
     * @param sequenceNode The sequence
     * @param bar The index of the bar, the first one is 0
     * @return The position in beats
     */
    private static double barToBeats (final JsonNode sequenceNode, final int bar)
    {
        double position = 0;
        double barLength = 4;
        int previousBar = 0;
        for (final JsonNode signatureNode: sequenceNode.path ("timeSignatureTrack").path ("timeSignatures"))
        {
            final int start = signatureNode.path ("barStart").asInt (0);
            if (start > bar)
                break;
            position += (start - previousBar) * barLength;
            previousBar = start;
            barLength = signatureNode.path ("beatsPerBar").asInt (4) * toBeats (signatureNode, "beatLength");
        }
        return position + (bar - previousBar) * barLength;
    }


    private Track convertMaster (final JsonNode mixerNode)
    {
        final Track masterTrack = new Track ();
        masterTrack.name = "Master";
        masterTrack.contentType = new ContentType []
        {
            ContentType.AUDIO
        };
        masterTrack.channel = new Channel ();
        masterTrack.channel.role = MixerRole.MASTER;
        // Same limit as for Reaper projects
        final double gain = MPC3ProjectFile.volumeToDb (mixerNode.path (TAG_VOLUME).asDouble (MPC3ProjectFile.VOLUME_0_DB));
        if (gain > 0)
            this.notifier.logError ("IDS_NOTIFY_MASTER_VOLUME_TOO_HIGH");
        masterTrack.channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, toVolume (Math.min (0, gain)));
        masterTrack.channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, 0.5);
        return masterTrack;
    }


    private static double toVolume (final double gain)
    {
        return Math.pow (10, gain / 20.0);
    }


    /**
     * Convert a track and its mixer settings.
     *
     * @param dataNode The data of the project
     * @param trackNode The track
     * @param programType The type of the program
     * @param masterChannel The channel of the master
     * @param conversion The conversion
     * @return The track
     */
    private static TrackInfo convertTrack (final JsonNode dataNode, final JsonNode trackNode, final int programType, final Channel masterChannel, final Conversion conversion)
    {
        final TrackInfo trackInfo = new TrackInfo ();
        trackInfo.isDrum = programType == MPCFormat.PROGRAM_DRUM;
        // The transposition would select other pads
        trackInfo.transposition = trackInfo.isDrum ? 0 : trackNode.path (TAG_TRANSPOSITION).asInt (0);
        trackInfo.velocityScale = trackNode.path ("velocityScale").asDouble (1);
        trackInfo.length = trackNode.path ("lengthFollowsSequenceLength").asBoolean (true) ? 0 : toBeats (trackNode, TAG_LENGTH);

        final Track track = new Track ();
        trackInfo.track = track;
        track.name = trackNode.path ("name").asText ();
        final int colour = trackNode.path ("colour").asInt (0);
        if (colour > 0)
            track.color = String.format ("#%06X", Integer.valueOf (colour & 0xFFFFFF));
        track.contentType = new ContentType []
        {
            programType == MPCFormat.PROGRAM_AUDIO ? ContentType.AUDIO : ContentType.NOTES
        };

        // The volume, panorama, mute and solo of the track are the ones of the mixer of the program
        final JsonNode mixableNode = trackNode.path (TAG_PROGRAM).path ("mixable");
        double gain = getGain (mixableNode);
        boolean isMuted = mixableNode.path ("mute").asBoolean (false) || trackNode.path ("mute").asBoolean (false);

        // There are no sub-mixes, apply their level to the track
        final JsonNode routeNode = mixableNode.path ("audioRoute");
        if (routeNode.path ("destination").asInt (0) == MPCFormat.ROUTE_SUBMIX)
        {
            final JsonNode submixNode = findSubmix (dataNode, routeNode.path ("audioRouteSubIndex").asInt (0));
            gain += getGain (submixNode);
            isMuted |= submixNode.path ("mute").asBoolean (false);
            conversion.addMessage (MSG_SUBMIX, trackInfo);
        }

        track.channel = new Channel ();
        track.channel.role = MixerRole.REGULAR;
        track.channel.destination = masterChannel;
        track.channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, toVolume (2 * MPCFormat.MAXIMUM_GAIN), toVolume (gain));
        track.channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, Math.clamp (mixableNode.path ("pan").asDouble (0.5), 0, 1));
        track.channel.mute = new BoolParameter ();
        track.channel.mute.value = Boolean.valueOf (isMuted);
        track.channel.solo = Boolean.valueOf (mixableNode.path ("solo").asBoolean (false));

        if (!mixableNode.path ("inserts").path ("effects").isEmpty ())
            conversion.addMessage (MSG_EFFECTS, trackInfo);
        for (final JsonNode sendNode: mixableNode.path ("sends"))
            if (sendNode.asDouble () > 0)
                conversion.addMessage (MSG_SENDS, trackInfo);
        if (programType == MPCFormat.PROGRAM_PLUGIN)
            conversion.addMessage (MSG_PLUGINS, trackInfo);
        return trackInfo;
    }


    private static double getGain (final JsonNode mixableNode)
    {
        return MPC3ProjectFile.volumeToDb (mixableNode.path (TAG_VOLUME).asDouble (MPC3ProjectFile.VOLUME_0_DB));
    }


    /**
     * Find the mixer settings of a sub-mix.
     *
     * @param dataNode The data of the project
     * @param index The index of the sub-mix
     * @return The settings, a missing node if it does not exist
     */
    private static JsonNode findSubmix (final JsonNode dataNode, final int index)
    {
        int count = 0;
        for (final JsonNode trackNode: dataNode.path ("tracks"))
            if (trackNode.path (TAG_PROGRAM).path ("type").asInt (-1) == MPCFormat.PROGRAM_SUBMIX)
            {
                if (count == index)
                    return trackNode.path (TAG_PROGRAM).path ("mixable");
                count++;
            }
        return dataNode.path ("missing");
    }


    /**
     * Read the key-group or drum program of a track.
     *
     * @param reader The reader
     * @param dataNode The data of the project
     * @param trackNode The track
     * @param trackInfo The converted track
     * @param conversion The conversion
     * @throws IOException Could not read a sample
     */
    private static void readInstrument (final MPC3FileReader reader, final JsonNode dataNode, final JsonNode trackNode, final TrackInfo trackInfo, final Conversion conversion) throws IOException
    {
        if (!MPC3FileReader.isSampleTrack (trackNode))
            return;
        final JsonNode programNode = trackNode.path (TAG_PROGRAM);
        final IMultisampleSource multisampleSource = reader.readJsonProgram (conversion.sourceFile, dataNode, programNode, JSONFormat.PROJECT, false);
        if (multisampleSource.getNonEmptyGroups (false).isEmpty ())
            return;

        final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, MPC3ProjectFile.toMidiChannel (trackNode.path ("midiInputRoute").path ("inputChannel").asInt (0)));
        instrumentSource.setName (trackInfo.track.name);
        if (!trackInfo.isDrum)
            instrumentSource.setTranspose (programNode.path ("transpose").asInt (0) + programNode.path ("keygroup").path ("transpose").asInt (0));
        conversion.dawProject.setInstrument (trackInfo.track, new ProjectInstrument (instrumentSource, trackInfo.isDrum));
    }


    /**
     * Create the arrangement from the sequences.
     *
     * @param sequences The sequences
     * @param conversion The conversion
     */
    private void convertArrangement (final List<PlacedSequence> sequences, final Conversion conversion)
    {
        final Arrangement arrangement = conversion.dawProject.getProject ().arrangement;
        arrangement.lanes = new Lanes ();
        TimeUtils.setTimeUnit (arrangement.lanes, true);
        final Map<TrackInfo, Clips> trackClips = new HashMap<> ();
        for (final TrackInfo trackInfo: conversion.tracks.values ())
        {
            final Lanes trackLanes = new Lanes ();
            trackLanes.track = trackInfo.track;
            final Clips clips = new Clips ();
            trackLanes.lanes.add (clips);
            arrangement.lanes.lanes.add (trackLanes);
            trackClips.put (trackInfo, clips);
        }

        final Map<Double, String> markers = new TreeMap<> ();
        for (final PlacedSequence sequence: sequences)
        {
            if (this.isCancelled ())
                return;
            if (sequences.size () > 1)
                markers.put (Double.valueOf (sequence.position), sequence.node.path ("name").asText (""));
            readLocators (sequence, markers);

            final int transposition = sequence.node.path (TAG_TRANSPOSITION).asInt (0);
            // The arrangement is in the first row
            for (final JsonNode entryNode: sequence.node.path ("trackClipMaps").path (0))
            {
                final TrackInfo trackInfo = conversion.tracks.get (entryNode.path ("key").asText ());
                if (trackInfo == null)
                    continue;
                final JsonNode clipNode = entryNode.path (TAG_VALUE);
                final double start = toBeats (clipNode, "startPulses");
                // The loop is a copy of the one of the sequence. A track can be shorter than the
                // sequence, then it is repeated
                final boolean isRepeated = trackInfo.length > 0 && trackInfo.length < sequence.length;
                final double end = isRepeated ? trackInfo.length : Math.min (toBeats (clipNode, "endPulses"), sequence.length);
                final Clip clip = this.createClip (clipNode, trackInfo, transposition, start, end, conversion);
                if (clip == null)
                    continue;
                clip.time = sequence.position;
                if (isRepeated)
                {
                    clip.duration = Double.valueOf (sequence.length);
                    clip.loopStart = Double.valueOf (0);
                    clip.loopEnd = Double.valueOf (trackInfo.length);
                }
                trackClips.get (trackInfo).clips.add (clip);
            }
        }

        if (markers.isEmpty ())
            return;
        arrangement.markers = new Markers ();
        TimeUtils.setTimeUnit (arrangement.markers, true);
        for (final Map.Entry<Double, String> entry: markers.entrySet ())
        {
            final Marker marker = Utility.createMarker (entry.getKey ().doubleValue (), entry.getValue ());
            arrangement.markers.markers.add (marker);
        }
    }


    /**
     * Read the locators of a sequence. Unused ones have a negative position or, in older versions,
     * all are at the start.
     *
     * @param sequence The sequence
     * @param markers Where to add the locators
     */
    private static void readLocators (final PlacedSequence sequence, final Map<Double, String> markers)
    {
        final JsonNode locatorsNode = sequence.node.path ("locators");
        final Map<Double, String> locators = new TreeMap<> ();
        int index = 0;
        for (final JsonNode positionNode: locatorsNode.path ("positions"))
        {
            final int bar = positionNode.path ("bar").asInt (-1);
            if (bar >= 0)
            {
                final double position = barToBeats (sequence.node, bar) + positionNode.path ("beat").asInt (0) + toBeats (positionNode, "pulse");
                final String name = locatorsNode.path ("names").path (index).asText ("");
                if (position < sequence.length)
                    locators.putIfAbsent (Double.valueOf (sequence.position + position), name.isBlank () ? Integer.toString (index + 1) : name);
            }
            index++;
        }
        final Double start = Double.valueOf (sequence.position);
        if (locators.size () == 1 && "1".equals (locators.get (start)))
            return;
        markers.putAll (locators);
    }


    /**
     * Convert the rows of the clip matrix to scenes. The matrix is shared by all sequences.
     *
     * @param dataNode The data of the project
     * @param conversion The conversion
     */
    private void convertScenes (final JsonNode dataNode, final Conversion conversion)
    {
        // The transposition of the selected sequence is applied to the clips as well
        int transposition = 0;
        for (final JsonNode sequenceNode: dataNode.path ("sequences"))
            if (sequenceNode.path ("key").asInt () == dataNode.path ("currentSequence").asInt (0))
                transposition = sequenceNode.path (TAG_VALUE).path (TAG_TRANSPOSITION).asInt (0);

        int row = 0;
        for (final JsonNode rowNode: dataNode.path ("sharedClipMatrixData"))
        {
            row++;
            if (this.isCancelled ())
                return;
            final Map<TrackInfo, Clip> clips = new HashMap<> ();
            for (final JsonNode entryNode: rowNode.path ("clips"))
            {
                final TrackInfo trackInfo = conversion.tracks.get (entryNode.path ("key").asText ());
                final Clip clip = trackInfo == null ? null : this.createSceneClip (entryNode.path (TAG_VALUE), trackInfo, transposition, conversion);
                if (clip != null)
                    clips.put (trackInfo, clip);
            }
            if (clips.isEmpty ())
                continue;

            final Scene scene = new Scene ();
            final String name = rowNode.path ("name").asText ("");
            scene.name = name.isBlank () || Integer.toString (row).equals (name) ? "Scene " + row : name;
            final Lanes lanes = new Lanes ();
            TimeUtils.setTimeUnit (lanes, true);
            scene.content = lanes;
            for (final TrackInfo trackInfo: conversion.tracks.values ())
            {
                final ClipSlot clipSlot = new ClipSlot ();
                clipSlot.track = trackInfo.track;
                clipSlot.hasStop = Boolean.TRUE;
                clipSlot.clip = clips.get (trackInfo);
                lanes.lanes.add (clipSlot);
            }
            conversion.dawProject.getProject ().scenes.add (scene);
        }
    }


    /**
     * Convert a clip of the clip matrix. It is played from its start to the end of the loop, which
     * is then repeated.
     *
     * @param clipNode The clip
     * @param trackInfo The track
     * @param transposition The transposition of the sequence
     * @param conversion The conversion
     * @return The clip or null if there is nothing to play
     */
    private Clip createSceneClip (final JsonNode clipNode, final TrackInfo trackInfo, final int transposition, final Conversion conversion)
    {
        final double start = toBeats (clipNode, "startPulses");
        final double loopStart = toBeats (clipNode, "loopStartPulses");
        final double loopEnd = toBeats (clipNode, "loopEndPulses");
        final boolean isLooped = clipNode.path ("loop").asBoolean (true) && loopEnd > loopStart && loopEnd > start;
        if (!isLooped)
            return this.createClip (clipNode, trackInfo, transposition, start, toBeats (clipNode, "endPulses"), conversion);

        final Clip clip = this.createClip (clipNode, trackInfo, transposition, Math.min (start, loopStart), loopEnd, conversion);
        if (clip == null)
            return null;
        clip.duration = Double.valueOf (loopEnd - start);
        clip.playStart = Double.valueOf (start);
        clip.loopStart = Double.valueOf (loopStart);
        clip.loopEnd = Double.valueOf (loopEnd);
        return clip;
    }


    /**
     * Convert the events of a clip. The MPC keeps events which are outside of the clip, e.g. after
     * it was shortened. They are not played and therefore ignored.
     *
     * @param clipNode The clip
     * @param trackInfo The track
     * @param transposition An additional transposition of the notes
     * @param start The start of the played part
     * @param end The end of the played part
     * @param conversion The conversion
     * @return The clip or null if there are no events in the played part
     */
    private Clip createClip (final JsonNode clipNode, final TrackInfo trackInfo, final int transposition, final double start, final double end, final Conversion conversion)
    {
        final Notes notes = new Notes ();
        final Clips audioClips = new Clips ();
        final Map<Integer, Points> envelopes = new TreeMap<> ();
        final int keyOffset = trackInfo.isDrum ? 0 : trackInfo.transposition + transposition;
        for (final JsonNode eventNode: clipNode.path ("eventList").path ("events"))
        {
            final double time = toBeats (eventNode, "time");
            if (time < start || time >= end || eventNode.path ("muted").asBoolean (false))
                continue;
            switch (eventNode.path ("type").asInt ())
            {
                case MPCFormat.EVENT_NOTE:
                    this.addNote (eventNode, time, keyOffset, notes, trackInfo, conversion);
                    break;
                case MPCFormat.EVENT_AUDIO:
                    this.addAudio (eventNode.path ("audio"), time, audioClips, trackInfo, conversion);
                    break;
                case MPCFormat.EVENT_TRACK_AUTOMATION:
                    addAutomation (eventNode.path ("automation"), time, envelopes, trackInfo, conversion);
                    break;
                default:
                    conversion.addMessage (MSG_AUTOMATION, trackInfo);
                    break;
            }
        }
        if (notes.notes.isEmpty () && audioClips.clips.isEmpty () && envelopes.isEmpty ())
            return null;

        notes.notes.sort (Comparator.comparing ((final Note note) -> note.time).thenComparingInt (note -> note.key));
        final List<Timeline> contents = new ArrayList<> ();
        if (!notes.notes.isEmpty () || audioClips.clips.isEmpty ())
            contents.add (notes);
        if (!audioClips.clips.isEmpty ())
            contents.add (audioClips);
        contents.addAll (envelopes.values ());

        final Clip clip = Utility.createClip (null, 0, end - start);
        final String name = clipNode.path ("name").asText ("");
        clip.name = name.isBlank () ? trackInfo.track.name : name;
        clip.contentTimeUnit = TimeUnit.BEATS;
        clip.playStart = Double.valueOf (start);
        if (contents.size () == 1)
            clip.content = contents.get (0);
        else
        {
            final Lanes lanes = new Lanes ();
            lanes.lanes.addAll (contents);
            clip.content = lanes;
        }
        return clip;
    }


    private void addNote (final JsonNode eventNode, final double time, final int keyOffset, final Notes notes, final TrackInfo trackInfo, final Conversion conversion)
    {
        final JsonNode noteNode = eventNode.path ("note");
        final double velocity = Math.min (1, noteNode.path ("velocity").asDouble (1) * trackInfo.velocityScale);
        final int key = noteNode.path ("note").asInt (-1);
        // Notes without a velocity are not played
        if (velocity <= 0 || key < 0)
            return;
        if (key + keyOffset < 0 || key + keyOffset > 127)
        {
            this.notifier.logError ("IDS_NOTIFY_TRANSPOSED_NOTES_OUT_OF_RANGE", "1");
            return;
        }
        final Note note = new Note ();
        note.time = Double.valueOf (time);
        note.duration = Double.valueOf (Math.max (1, noteNode.path (TAG_LENGTH).asInt (1)) / (double) MPCFormat.PULSES_PER_BEAT);
        note.key = key + keyOffset;
        note.channel = trackInfo.isDrum ? MPCFormat.DRUM_CHANNEL : 0;
        note.velocity = Double.valueOf (Math.max (1.0 / 127.0, velocity));
        notes.notes.add (note);

        boolean hasSettings = noteNode.path ("probability").asInt (100) < 100 || noteNode.path ("ratchet").asInt (1) > 1;
        for (int i = 0; i < 16; i++)
            hasSettings |= noteNode.path ("modifierActiveState" + i).asBoolean (false);
        if (hasSettings)
            conversion.addMessage (MSG_NOTE_SETTINGS, trackInfo);
    }


    /**
     * Convert an automation event. Only the MIDI ones are supported, all others are parameters of
     * the MPC.
     *
     * @param automationNode The automation
     * @param time The position
     * @param envelopes The envelopes by the number of the parameter
     * @param trackInfo The track
     * @param conversion The conversion
     */
    private static void addAutomation (final JsonNode automationNode, final double time, final Map<Integer, Points> envelopes, final TrackInfo trackInfo, final Conversion conversion)
    {
        final int parameter = automationNode.path ("parameter").asInt (-1);
        if (parameter < 0 || parameter > MPCFormat.PARAMETER_PRESSURE)
        {
            conversion.addMessage (MSG_AUTOMATION, trackInfo);
            return;
        }
        final Points points = envelopes.computeIfAbsent (Integer.valueOf (parameter), _ -> {
            final Points envelope = new Points ();
            envelope.unit = Unit.NORMALIZED;
            envelope.target.channel = Integer.valueOf (trackInfo.isDrum ? MPCFormat.DRUM_CHANNEL : 0);
            if (parameter <= MPCFormat.PARAMETER_MAX_CC)
            {
                envelope.target.expression = ExpressionType.CHANNEL_CONTROLLER;
                envelope.target.controller = Integer.valueOf (parameter);
            }
            else
                envelope.target.expression = parameter == MPCFormat.PARAMETER_PITCH_BEND ? ExpressionType.PITCH_BEND : ExpressionType.CHANNEL_PRESSURE;
            return envelope;
        });
        points.points.add (Utility.createPoint (time, Math.clamp (automationNode.path (TAG_VALUE).asDouble (0), 0, 1), Interpolation.HOLD));
    }


    /**
     * Convert a part of an audio file.
     *
     * @param audioNode The audio event
     * @param time The position
     * @param audioClips Where to add the clip
     * @param trackInfo The track
     * @param conversion The conversion
     */
    private void addAudio (final JsonNode audioNode, final double time, final Clips audioClips, final TrackInfo trackInfo, final Conversion conversion)
    {
        if (audioNode.path ("mute").asBoolean (false))
            return;
        final String fileName = audioNode.path ("sample").path ("path").asText ("");
        final File projectDataFolder = new File (conversion.sourceFile.getParentFile (), FileUtils.getNameWithoutType (conversion.sourceFile) + MPC3ProjectFile.PROJECT_DATA_SUFFIX);
        final File audioFile = AbstractDetector.findFileIgnoreCase (projectDataFolder, fileName);
        if (fileName.isBlank () || !audioFile.isFile ())
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", audioFile.getAbsolutePath ());
            return;
        }

        final AudioFileFormat fileFormat;
        try
        {
            fileFormat = AudioFileReaders.getAudioFileFormat (audioFile);
        }
        catch (final UnsupportedAudioFileException | IOException _)
        {
            this.notifier.logError ("IDS_NOTIFY_UNKNOWN_AUDIO_FORMAT", audioFile.getAbsolutePath ());
            return;
        }
        final double sampleRate = fileFormat.getFormat ().getSampleRate ();
        final double fileDuration = fileFormat.getFrameLength () / sampleRate;
        final double sliceStart = audioNode.path ("sliceStart").asDouble (0) / sampleRate;
        final double sliceEnd = audioNode.path ("sliceEnd").asDouble (0) / sampleRate;

        // The tempo of the audio is only used if it is stretched
        final boolean isWarped = audioNode.path ("warpEnable").asBoolean (false);
        final double audioTempo = audioNode.path ("tempo").asDouble (0);
        final double beatsPerSecond = (isWarped && audioTempo > 0 ? audioTempo : conversion.tempo) / 60.0;
        double length = toBeats (audioNode, TAG_LENGTH);
        if (length <= 0)
            length = ((sliceEnd > sliceStart ? sliceEnd : fileDuration) - sliceStart) * beatsPerSecond;
        if (length <= 0 || fileDuration <= 0)
        {
            this.notifier.logError ("IDS_NOTIFY_NO_AUDIO_FILE_LENGTH", audioFile.getAbsolutePath ());
            return;
        }

        final String path = conversion.samplePaths.computeIfAbsent (audioFile, file -> {
            final String uniquePath = UniqueName.create ("samples/" + file.getName (), conversion.samplePaths::containsValue);
            conversion.mediaFiles.add (uniquePath, file);
            return uniquePath;
        });
        final Audio audio = Utility.createAudio (path, (int) sampleRate, fileFormat.getFormat ().getChannels (), fileDuration);
        audio.algorithm = "stretch";
        final Warps warps = new Warps ();
        warps.timeUnit = TimeUnit.BEATS;
        warps.contentTimeUnit = TimeUnit.SECONDS;
        warps.content = audio;
        warps.events.add (Utility.createWarp (0, 0));
        warps.events.add (Utility.createWarp (fileDuration * beatsPerSecond, fileDuration));

        final Clip clip = Utility.createClip (null, time, length);
        clip.name = audioNode.path ("name").asText (FileUtils.getNameWithoutType (audioFile));
        clip.contentTimeUnit = TimeUnit.BEATS;
        clip.playStart = Double.valueOf (sliceStart * beatsPerSecond);
        clip.content = addExpressions (warps, audioNode);
        audioClips.clips.add (clip);

        // The units of the fades and the format of the warp markers are not known
        if (audioNode.path ("reverse").asBoolean (false) || audioNode.path ("fadeIn").asInt (0) > 0 || audioNode.path ("fadeOut").asInt (0) > 0 || audioNode.path ("repeats").asInt (0) > 0 || isWarped && !audioNode.path ("warpMarkers").isEmpty ())
            conversion.addMessage (MSG_AUDIO_SETTINGS, trackInfo);
    }


    /**
     * Add the volume and the transposition of an audio event.
     *
     * @param warps The audio
     * @param audioNode The audio event
     * @return The content for the clip
     */
    private static Timeline addExpressions (final Warps warps, final JsonNode audioNode)
    {
        final double volume = audioNode.path (TAG_VOLUME).asDouble (MPCFormat.AUDIO_VOLUME_0_DB) / MPCFormat.AUDIO_VOLUME_0_DB;
        final double transpose = audioNode.path ("coarseTune").asInt (0) + audioNode.path ("fineTune").asInt (0) / 100.0;
        final boolean hasVolume = Math.abs (volume - 1) > 0.001;
        if (!hasVolume && transpose == 0)
            return warps;
        final Lanes lanes = new Lanes ();
        lanes.lanes.add (warps);
        if (hasVolume)
            lanes.lanes.add (createExpression (ExpressionType.GAIN, Unit.LINEAR, volume));
        if (transpose != 0)
            lanes.lanes.add (createExpression (ExpressionType.TRANSPOSE, Unit.SEMITONES, transpose));
        return lanes;
    }


    private static Points createExpression (final ExpressionType type, final Unit unit, final double value)
    {
        final Points points = new Points ();
        points.unit = unit;
        points.target.expression = type;
        points.points.add (Utility.createPoint (0, value, Interpolation.LINEAR));
        return points;
    }


    private static double toBeats (final JsonNode node, final String name)
    {
        return node.path (name).asLong (0) / (double) MPCFormat.PULSES_PER_BEAT;
    }
}
