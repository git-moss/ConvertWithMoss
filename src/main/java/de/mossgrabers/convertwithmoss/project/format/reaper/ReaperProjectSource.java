// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFileFormat.Type;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import com.bitwig.dawproject.Arrangement;
import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.ContentType;
import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.FileReference;
import com.bitwig.dawproject.Interpolation;
import com.bitwig.dawproject.MetaData;
import com.bitwig.dawproject.MixerRole;
import com.bitwig.dawproject.Parameter;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Referenceable;
import com.bitwig.dawproject.Send;
import com.bitwig.dawproject.SendType;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Transport;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.device.ClapPlugin;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.DeviceRole;
import com.bitwig.dawproject.device.Vst2Plugin;
import com.bitwig.dawproject.device.Vst3Plugin;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.BoolPoint;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Point;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;
import com.bitwig.dawproject.timeline.TimeSignaturePoint;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Warp;
import com.bitwig.dawproject.timeline.Warps;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.file.AudioFileReaders;
import de.mossgrabers.convertwithmoss.format.reaper.ReaperInstrumentReader;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;
import de.mossgrabers.convertwithmoss.format.reaper.model.ReaperProject;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.ClapChunkHandler;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.DeviceChunkHandler;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.ReaperMidiEvent;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.VstChunkHandler;
import de.mossgrabers.convertwithmoss.project.media.Mp4AudioInfo;
import de.mossgrabers.convertwithmoss.project.media.OggAudioInfo;
import de.mossgrabers.convertwithmoss.project.timeline.Conversions;
import de.mossgrabers.convertwithmoss.project.timeline.TempoChange;
import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Converts a Reaper project file (the already loaded chunks to be more specific) into a dawproject
 * structure. Needs to be state-less.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperProjectSource extends AbstractProjectTask<ReaperProjectSourceUI> implements IProjectSource<ReaperProjectSourceUI>
{
    private static final String              FORMAT_NAME                = "Cockos Reaper";
    private static final String              PREFIX                     = "Reaper";

    private static final String              ERR_COULD_NOT_MATCH_DEVICE = "IDS_NOTIFY_COULD_NOT_MATCH_DEVICE";

    private static final Pattern             PATTERN_DEVICE_DESCRIPTION = Pattern.compile ("(VST|VSTi|VST3|VST3i|CLAP|CLAPi)?:\\s(.*)(\\s\\((.*)\\))?");
    private static final Pattern             PATTERN_VST2_ID            = Pattern.compile ("([^<]+)(<.*)?");
    private static final Pattern             PATTERN_VST3_ID            = Pattern.compile (".*\\{(.*)\\}");
    private static final int                 CUSTOM_COLOR_FLAG          = 0x01000000;
    private static final double              PLAY_RATE_TOLERANCE        = 0.000001;
    private static final String              ALGORITHM_STRETCH          = "stretch";
    private static final int                 ALL_NOTES_OFF              = 0x7B;
    /** Ignore levels which are only slightly higher because of rounding. */
    private static final double              LEVEL_TOLERANCE            = 0.0001;
    /** Sends with a lower level (-60dB) are not used as the output of a track. */
    private static final double              MINIMUM_OUTPUT_LEVEL       = 0.001;
    /** Envelope points which are closer are considered to be at the same position. */
    private static final double              SAME_POSITION              = 0.00001;
    /** The fader position of +6dB, which is the maximum of volume envelopes. */
    private static final double              MAXIMUM_ENVELOPE_FADER     = Conversions.volumeToFader (2);
    /** The maximum number of linear segments which replace a curve of an envelope. */
    private static final int                 MAXIMUM_CURVE_SEGMENTS     = 16;
    /** The minimum length of a linear segment which replaces a part of a curve in seconds. */
    private static final double              MINIMUM_CURVE_SEGMENT      = 0.005;
    /** The length of an item can be slightly longer than its audio file. */
    private static final double              LOOP_TOLERANCE             = 0.001;
    /** Ignore rounding errors of stretch markers. */
    private static final double              STRETCH_TOLERANCE          = 0.0001;
    /** The envelopes of a track which are applied before the effects. */
    private static final Map<String, String> PRE_FX_ENVELOPES           = Map.of ("VOLENV", "Volume (Pre-FX)", "PANENV", "Panorama (Pre-FX)");
    /** The envelopes of a take. */
    private static final Set<String>         TAKE_ENVELOPES             = Set.of (ReaperTags.ITEM_VOLUME_ENVELOPE, ReaperTags.ITEM_PANORAMA_ENVELOPE, ReaperTags.ITEM_PITCH_ENVELOPE, ReaperTags.ITEM_MUTE_ENVELOPE);
    /** Plug-ins which can only be used in Reaper or are not supported by DAWproject. */
    private static final Set<String>         UNSUPPORTED_PLUGINS        = Set.of ("AU", "CONTAINER", "DX", "JS", "LV2", "VIDEO_EFFECT");
    /** The names of the envelopes for the log messages. */
    private static final Map<String, String> ENVELOPE_NAMES             = Map.of (ReaperTags.MASTER_VOLUME_ENVELOPE, "Volume", ReaperTags.MASTER_PANORAMA_ENVELOPE, "Panorama", ReaperTags.TRACK_VOLUME_ENVELOPE, "Volume", ReaperTags.TRACK_PANORAMA_ENVELOPE, "Panorama", ReaperTags.TRACK_MUTE_ENVELOPE, "Mute", ReaperTags.TRACK_AUX_ENVELOPE, "Send Volume", ReaperTags.TRACK_AUX_PAN_ENVELOPE, "Send Panorama", ReaperTags.TRACK_AUX_MUTE_ENVELOPE, "Send Mute");


    private enum MidiBytes
    {
        ONE,
        TWO,
        BOTH
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ReaperProjectSource (final INotifier notifier)
    {
        super (FORMAT_NAME, PREFIX, notifier, new ReaperProjectSourceUI (PREFIX), ".rpp");
    }


    /** {@inheritDoc} */
    @Override
    public DawProjectContainer read (final File sourceFile) throws IOException, ParseException
    {
        final BeatsAndTime beatsAndTime = new BeatsAndTime ();

        final List<String> lines = Files.readAllLines (sourceFile.toPath (), StandardCharsets.UTF_8);
        final Chunk rootChunk = ReaperProject.parse (lines);
        final List<String> parameters = rootChunk.getParameters ();
        final String version = parameters.size () > 1 ? parameters.get (1) : "Unknown";
        this.notifier.log ("IDS_NOTIFY_PROJECT_VERSION", FORMAT_NAME, version);

        Referenceable.setAutoID (true);

        try (final ReaperMediaFiles reaperMediaFiles = new ReaperMediaFiles (); final DawProjectContainer dawProject = new DawProjectContainer (FileUtils.getNameWithoutType (sourceFile), reaperMediaFiles))
        {
            final Project project = dawProject.getProject ();

            project.application.name = "Cockos Reaper (converted with " + Functions.getMessage ("TITLE") + ")";
            project.application.version = version;

            convertMetadata (dawProject.getMetadata (), rootChunk);

            convertArrangement (project, rootChunk, beatsAndTime);
            beatsAndTime.destinationIsBeats = false;
            TimeUtils.setTimeUnit (project.arrangement.lanes, beatsAndTime.destinationIsBeats);

            final FolderStructure structure = new FolderStructure ();
            structure.folderTracks = new ArrayList<> ();

            convertTransport (project, rootChunk);

            final Map<String, File> mediaFilesMap = new HashMap<> ();
            final Points tempoEnvelope = convertTempoAutomation (dawProject, rootChunk);
            beatsAndTime.tempoEnvelope = toTempoChangeList (tempoEnvelope, dawProject.getTempo ());
            // The tempo map needs the positions in seconds, therefore convert them afterwards
            if (tempoEnvelope != null)
                convertToBeats (tempoEnvelope, beatsAndTime.tempoEnvelope);
            if (project.arrangement.timeSignatureAutomation != null)
                convertToBeats (project.arrangement.timeSignatureAutomation, beatsAndTime.tempoEnvelope);
            for (final Node node: rootChunk.getChildNodes (ReaperTags.CHUNK_POOLED_ENVELOPE))
                if (node instanceof final Chunk pooledEnvelope)
                    structure.pooledEnvelopes.put (getParam (pooledEnvelope.getChildNode (ReaperTags.POOLED_ENVELOPE_ID), ""), pooledEnvelope);
            this.convertMaster (dawProject, mediaFilesMap, rootChunk, structure, beatsAndTime);

            this.convertTracks (dawProject, mediaFilesMap, rootChunk, sourceFile.getParentFile (), structure, beatsAndTime);
            convertMarkers (dawProject, rootChunk, beatsAndTime);
            this.logLimitations (rootChunk);

            try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
            {
                // Files which do not exist were already logged
                for (final Map.Entry<String, File> entry: mediaFilesMap.entrySet ())
                    if (entry.getValue ().exists ())
                        mediaFiles.add (entry.getKey (), entry.getValue ());
            }

            project.structure.addAll (structure.folderTracks);

            return dawProject;
        }
    }


    /**
     * Fills the metadata description file.
     *
     * @param metadata The metadata to fill
     * @param rootChunk The project root chunk
     */
    private static void convertMetadata (final MetaData metadata, final Chunk rootChunk)
    {
        // Get the author and comment settings from the project (File -> Project settings...)
        final Optional<Node> authorParameter = rootChunk.getChildNode (ReaperTags.PROJECT_AUTHOR);
        if (authorParameter.isPresent ())
        {
            final List<String> parameters = authorParameter.get ().getParameters ();
            if (!parameters.isEmpty ())
            {
                final String author = parameters.get (0);
                if (!author.isBlank ())
                {
                    metadata.artist = author;
                    metadata.producer = author;
                    metadata.composer = author;
                    metadata.songwriter = author;
                }
            }
        }
        final Optional<Node> notesParameter = rootChunk.getChildNode (ReaperTags.PROJECT_NOTES);
        if (notesParameter.isPresent () && notesParameter.get () instanceof final Chunk notesChunk)
        {
            final String notes = readNotes (notesChunk);
            if (!notes.isBlank ())
                metadata.comment = notes;
        }

        // Use metadata from the render metadata setting (File -> Project Render Metadata)
        final Optional<Node> renderMetadataParameter = rootChunk.getChildNode (ReaperTags.PROJECT_RENDER_METADATA);
        if (renderMetadataParameter.isEmpty ())
            return;

        final Node node = renderMetadataParameter.get ();
        if (node instanceof final Chunk renderMetadataChunk)
            for (final Node tagNode: renderMetadataChunk.getChildNodes ())
                handleMetadataTag (metadata, tagNode);
    }


    private static String readNotes (final Chunk notesChunk)
    {
        final StringBuilder comment = new StringBuilder ();
        for (final Node commentLine: notesChunk.getChildNodes ())
        {
            final String line = commentLine.getLine ();
            final int pos = line.indexOf ('|');
            if (pos != -1)
            {
                if (!comment.isEmpty ())
                    comment.append ("\r\n");
                comment.append (line.substring (pos + 1));
            }
        }
        return comment.toString ();
    }


    /**
     * Check if some useful metadata can be extracted from a render chunk.
     *
     * @param metadata The metadata to fill
     * @param tagNode A sub node of a render chunk
     */
    private static void handleMetadataTag (final MetaData metadata, final Node tagNode)
    {
        if (!"TAG".equals (tagNode.getName ()))
            return;

        final List<String> parameters = tagNode.getParameters ();
        if (parameters.size () < 2)
            return;

        final String value = parameters.get (1);

        // metadata.arranger - no matching tag in Reaper
        // metadata.website - no matching tag in Reaper

        switch (parameters.get (0))
        {
            case "ID3:COMM":
                // The tag has only 1 line, prefer the project notes. If both are different, keep
                // both
                if (metadata.comment == null)
                    metadata.comment = value;
                else if (!metadata.comment.replace ("\r", "").replace ("\n", " ").contains (value))
                    metadata.comment += "\r\n" + value;
                break;
            case "ID3:TCOM":
                metadata.composer = value;
                metadata.songwriter = value;
                break;
            case "ID3:TCON":
                metadata.genre = value;
                break;
            case "ID3:TCOP":
                metadata.copyright = value;
                break;
            case "ID3:TIPL":
                metadata.producer = value;
                break;
            case "ID3:TIT2":
                metadata.title = value;
                break;
            case "ID3:TPE1":
                metadata.artist = value;
                break;
            case "ID3:TPE2":
                metadata.originalArtist = value;
                break;
            case "ID3:TYER":
                metadata.year = value;
                break;
            case "ID3:TALB":
                metadata.album = value;
                break;
            default:
                // No more supported
                break;
        }
    }


    /**
     * Fill the arrangement structure.
     *
     * @param project The project to fill
     * @param rootChunk The root chunk
     * @param beatsAndTime The beats and/or time conversion information
     */
    private static void convertArrangement (final Project project, final Chunk rootChunk, final BeatsAndTime beatsAndTime)
    {
        final Arrangement arrangement = new Arrangement ();
        project.arrangement = arrangement;
        arrangement.lanes = new Lanes ();

        final Optional<Node> timelockModeNode = rootChunk.getChildNode (ReaperTags.PROJECT_TIME_LOCKMODE);
        beatsAndTime.sourceIsBeats = getIntParam (timelockModeNode, 1) == 1;

        final Optional<Node> timelockEnvelopeModeNode = rootChunk.getChildNode (ReaperTags.PROJECT_TIME_ENV_LOCKMODE);
        beatsAndTime.sourceIsEnvelopeBeats = getIntParam (timelockEnvelopeModeNode, 1) == 1;

        // Time values are always in seconds, indicators above seem to be only for visual
        // information
        beatsAndTime.sourceIsBeats = false;
        beatsAndTime.sourceIsEnvelopeBeats = false;
    }


    /**
     * Create all markers.
     *
     * @param dawProject The DAWproject container
     * @param rootChunk The root chunk
     * @param beatsAndTime The beats and/or time conversion information
     */
    private static void convertMarkers (final DawProjectContainer dawProject, final Chunk rootChunk, final BeatsAndTime beatsAndTime)
    {
        final Markers cueMarkers = new Markers ();
        // Use beats since Bitwig ignores tempo changes if the positions are in seconds
        TimeUtils.setTimeUnit (cueMarkers, true);

        for (final Node node: rootChunk.getChildNodes ())
        {
            // Is it a simple marker? Regions have bit 0 set, the other bits can be set for markers
            // as well
            if (!ReaperTags.PROJECT_MARKER.equals (node.getName ()) || (getIntParam (node, 3, 0) & 1) > 0)
                continue;

            // If the marker has no name use the index
            String name = getParam (node, 2, "");
            if (name.isBlank ())
                name = getParam (node, 0, "0");

            final Marker marker = new Marker ();
            marker.time = TempoConverter.secondsToBeats (getDoubleParam (node, 1, 0), beatsAndTime.tempoEnvelope);
            marker.name = name;
            final int c = getIntParam (node, 4, 0);
            if (c > 0)
                marker.color = toHexColor (c);
            cueMarkers.markers.add (marker);
        }

        if (!cueMarkers.markers.isEmpty ())
            dawProject.getProject ().arrangement.markers = cueMarkers;
    }


    /**
     * Fill the transport structure.
     *
     * @param project The project
     * @param rootChunk The root chunk
     */
    private static void convertTransport (final Project project, final Chunk rootChunk)
    {
        project.transport = new Transport ();
        final TimeSignatureParameter timeSignatureParameter = new TimeSignatureParameter ();
        project.transport.timeSignature = timeSignatureParameter;

        // Use the default values of Reaper if there is no tempo
        double tempo = 120;
        timeSignatureParameter.numerator = Integer.valueOf (4);
        timeSignatureParameter.denominator = Integer.valueOf (4);

        final Optional<Node> parameter = rootChunk.getChildNode (ReaperTags.PROJECT_TEMPO);
        if (parameter.isPresent ())
        {
            final double [] transParams = getDoubleParams (parameter, -1);
            if (transParams.length > 0 && transParams[0] > 0)
                tempo = transParams[0];

            if (transParams.length >= 3)
            {
                timeSignatureParameter.numerator = Integer.valueOf ((int) transParams[1]);
                timeSignatureParameter.denominator = Integer.valueOf ((int) transParams[2]);
            }
        }

        project.transport.tempo = Utility.createRealParameter (Unit.BPM, 1.0, 960.0, tempo);
    }


    /**
     * Fill the master track structure.
     *
     * @param dawProject The DAWproject container
     * @param mediaFilesMap Map to collect media files
     * @param rootChunk The root chunk
     * @param folderStructure The folder structure
     * @param beatsAndTime The beats and/or time conversion information
     */
    private void convertMaster (final DawProjectContainer dawProject, final Map<String, File> mediaFilesMap, final Chunk rootChunk, final FolderStructure folderStructure, final BeatsAndTime beatsAndTime)
    {
        final Project project = dawProject.getProject ();

        final Track masterTrack = new Track ();
        folderStructure.folderTracks.add (masterTrack);

        masterTrack.name = "Master";
        folderStructure.trackLabels.put (masterTrack, masterTrack.name);
        masterTrack.contentType = new ContentType []
        {
            ContentType.AUDIO
        };

        masterTrack.channel = new Channel ();
        final Channel channel = masterTrack.channel;
        channel.role = MixerRole.MASTER;

        final int numberOfChannels = getIntParam (rootChunk.getChildNode (ReaperTags.MASTER_NUMBER_OF_CHANNELS), -1);
        channel.audioChannels = Integer.valueOf (numberOfChannels > 0 ? numberOfChannels : 2);

        // Volume & Panorama
        final double [] volPan = getDoubleParams (rootChunk.getChildNode (ReaperTags.MASTER_VOLUME_PAN), -1);
        if (volPan.length >= 1)
        {
            if (volPan[0] > 1 + LEVEL_TOLERANCE)
                this.notifier.logError ("IDS_NOTIFY_MASTER_VOLUME_TOO_HIGH");
            channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, Math.min (1, Conversions.valueToDb (volPan[0], 0)));
            channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, (volPan[1] + 1.0) / 2.0);
        }

        // Mute & Solo
        final int muteSolo = getIntParam (rootChunk.getChildNode (ReaperTags.MASTER_MUTE_SOLO), -1);
        if (muteSolo > 0)
        {
            channel.mute = createBoolParameter ((muteSolo & 1) > 0);
            channel.solo = Boolean.valueOf ((muteSolo & 2) > 0);
        }

        // Set track color
        final int color = getIntParam (rootChunk.getChildNode (ReaperTags.MASTER_COLOR), -1);
        if (hasCustomColor (color))
            masterTrack.color = toHexColor (color);

        createTrackLanes (project, masterTrack, folderStructure);
        // Convert all FX devices
        channel.devices = this.convertDevices (mediaFilesMap, masterTrack, rootChunk, ReaperTags.MASTER_CHUNK_FXCHAIN, folderStructure, beatsAndTime.tempoEnvelope);

        final Optional<Node> volumePanNode = rootChunk.getChildNode (ReaperTags.MASTER_VOLUME_PAN);
        this.convertAutomation (masterTrack, rootChunk, ReaperTags.MASTER_VOLUME_ENVELOPE, channel.volume, createVolumeConverter (volumePanNode), folderStructure, beatsAndTime);
        this.convertAutomation (masterTrack, rootChunk, ReaperTags.MASTER_PANORAMA_ENVELOPE, channel.pan, createPanoramaConverter (volumePanNode), folderStructure, beatsAndTime);
    }


    private static List<TempoChange> toTempoChangeList (final Points envelope, final double globalTempo)
    {
        final List<TempoChange> tempoChanges = new ArrayList<> ();

        if (envelope != null)
            for (final Point point: envelope.points)
                if (point instanceof final RealPoint realPoint && realPoint.time != null && realPoint.value != null)
                    tempoChanges.add (new TempoChange (realPoint.time.doubleValue (), realPoint.value.doubleValue (), realPoint.interpolation == Interpolation.LINEAR));

        if (tempoChanges.isEmpty () || tempoChanges.get (0).getTime () > 0)
            tempoChanges.add (0, new TempoChange (0, globalTempo, false));

        return tempoChanges;
    }


    /**
     * Fill the track structure.
     *
     * @param dawProject The DAWproject container
     * @param mediaFilesMap Map to collect media files
     * @param rootChunk The root chunk
     * @param sourcePath The path of the source project file
     * @param folderStructure The folder structure
     * @param beatsAndTime The beats and/or time conversion information
     * @throws ParseException Could not parse the tracks
     */
    private void convertTracks (final DawProjectContainer dawProject, final Map<String, File> mediaFilesMap, final Chunk rootChunk, final File sourcePath, final FolderStructure folderStructure, final BeatsAndTime beatsAndTime) throws ParseException
    {
        final List<Track> tracks = new ArrayList<> ();
        for (final Node node: rootChunk.getChildNodes ())
            if (node instanceof final Chunk subChunk && ReaperTags.CHUNK_TRACK.equals (subChunk.getName ()))
                tracks.add (this.convertTrack (dawProject, mediaFilesMap, subChunk, sourcePath, folderStructure, beatsAndTime));

        // In the second run assign the collected sends
        final List<String> doubledTracks = new ArrayList<> ();
        final List<String> adjustedTracks = new ArrayList<> ();
        for (int i = 0; i < tracks.size (); i++)
        {
            final Track track = tracks.get (i);
            track.channel.sends = folderStructure.sendMapping.get (Integer.valueOf (i));
            if (folderStructure.disabledParentSends.containsKey (track) && !convertDisabledParentSend (track, folderStructure, adjustedTracks))
                doubledTracks.add (folderStructure.trackLabels.get (track));

            if (track.channel.sends != null)
                for (final Send send: track.channel.sends)
                {
                    final Chunk sendEnvelope = folderStructure.sendEnvelopeMapping.get (send);
                    if (isAboveMaximum (send, sendEnvelope))
                        this.notifier.logError ("IDS_NOTIFY_SEND_LEVEL_TOO_HIGH", folderStructure.trackLabels.get (track));
                    // The level of the send is the trim of its envelope
                    final double sendLevel = send.volume.value.doubleValue ();
                    this.convertAutomation (track, sendEnvelope, send.volume, value -> value * sendLevel, folderStructure, beatsAndTime);
                    this.convertAutomation (track, folderStructure.sendPanoramaMapping.get (send), send.pan, createPanoramaConverter (2 * send.pan.value.doubleValue () - 1), folderStructure, beatsAndTime);
                    // A muted send stays muted, independent of the envelope
                    if (send.enable.value.booleanValue ())
                        this.convertAutomation (track, folderStructure.sendMuteMapping.get (send), send.enable, null, folderStructure, beatsAndTime);
                }
        }

        if (!doubledTracks.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_PARENT_SEND_NOT_CONVERTED", String.join (", ", doubledTracks));
        if (!adjustedTracks.isEmpty ())
            this.notifier.log ("IDS_NOTIFY_TRACK_LEVELS_ADJUSTED", String.join (", ", adjustedTracks));
    }


    /**
     * Fill the track structure.
     *
     * @param dawProject The DAWproject container
     * @param mediaFilesMap Map to collect media files
     * @param trackChunk The track chunk
     * @param sourcePath The path of the source project file
     * @param folderStructure The folder structure
     * @param beatsAndTime The beats and/or time conversion information
     * @return The created track
     * @throws ParseException Could not parse the track info
     */
    private Track convertTrack (final DawProjectContainer dawProject, final Map<String, File> mediaFilesMap, final Chunk trackChunk, final File sourcePath, final FolderStructure folderStructure, final BeatsAndTime beatsAndTime) throws ParseException
    {
        final Track track = new Track ();
        final Channel channel = new Channel ();
        track.channel = channel;

        // Set track name
        final Optional<Node> nameNode = trackChunk.getChildNode (ReaperTags.TRACK_NAME);
        track.name = nameNode.isPresent () ? nameNode.get ().getParameters ().get (0) : "Track";
        // The master track is already included
        folderStructure.trackLabels.put (track, getTrackLabel (track.name, folderStructure.trackLabels.size ()));

        // Set track color
        final int color = getIntParam (trackChunk.getChildNode (ReaperTags.TRACK_COLOR), -1);
        if (hasCustomColor (color))
            track.color = toHexColor (color);

        // track.comment - track comment not in Reaper

        // track.loaded - no loaded state in Reaper

        final int numberOfChannels = getIntParam (trackChunk.getChildNode (ReaperTags.TRACK_NUMBER_OF_CHANNELS), -1);
        track.channel.audioChannels = Integer.valueOf (numberOfChannels > 0 ? numberOfChannels : 2);

        // Create and store Sends for assignment in second phase
        final List<Node> auxReceive = trackChunk.getChildNodes (ReaperTags.TRACK_AUX_RECEIVE);
        if (!auxReceive.isEmpty ())
        {
            for (final Node sendNode: auxReceive)
            {
                final int trackIndex = getIntParam (sendNode, 0, 0);
                final int mode = getIntParam (sendNode, 1, 0);
                final double sendVolume = getDoubleParam (sendNode, 2, 1);
                final double sendPanorama = getDoubleParam (sendNode, 3, 0);
                final boolean isEnabled = getIntParam (sendNode, 4, 0) == 0;

                final Send send = new Send ();
                send.name = "Send";
                send.enable = createBoolParameter (isEnabled);
                send.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, Conversions.valueToDb (sendVolume, 0));
                send.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, (sendPanorama + 1.0) / 2.0);
                send.type = mode == 0 ? SendType.POST : SendType.PRE;
                send.destination = track.channel;
                folderStructure.sendMapping.computeIfAbsent (Integer.valueOf (trackIndex), _ -> new ArrayList<> ()).add (send);
                final Chunk sendEnvelope = findSendEnvelope (trackChunk, sendNode, ReaperTags.TRACK_AUX_ENVELOPE);
                final Chunk panoramaEnvelope = findSendEnvelope (trackChunk, sendNode, ReaperTags.TRACK_AUX_PAN_ENVELOPE);
                final Chunk muteEnvelope = findSendEnvelope (trackChunk, sendNode, ReaperTags.TRACK_AUX_MUTE_ENVELOPE);
                if (sendEnvelope != null)
                    folderStructure.sendEnvelopeMapping.put (send, sendEnvelope);
                if (panoramaEnvelope != null)
                    folderStructure.sendPanoramaMapping.put (send, panoramaEnvelope);
                if (muteEnvelope != null)
                    folderStructure.sendMuteMapping.put (send, muteEnvelope);
                if (isOutputSend (sendNode, sendEnvelope, panoramaEnvelope, muteEnvelope))
                    folderStructure.outputSends.add (send);
            }

            track.channel.role = MixerRole.EFFECT_TRACK;
            track.contentType = new ContentType []
            {
                ContentType.AUDIO
            };
        }

        // track.destination -> too much options in Reaper to support this with a single destination

        // Volume & Panorama
        final double [] volPan = getDoubleParams (trackChunk.getChildNode (ReaperTags.TRACK_VOLUME_PAN), -1);
        if (volPan.length >= 1)
        {
            channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, Conversions.valueToDb (volPan[0], 0));
            channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, (volPan[1] + 1.0) / 2.0);
        }

        // Mute & Solo
        final int [] muteSolo = getIntParams (trackChunk.getChildNode (ReaperTags.TRACK_MUTE_SOLO), -1);
        if (muteSolo.length > 0)
            channel.mute = createBoolParameter (muteSolo[0] > 0);
        if (muteSolo.length > 1)
            channel.solo = Boolean.valueOf (muteSolo[1] > 0);

        // The 1st track in a folder is the one which represents the folder. This needs to be done
        // before
        // the track is added to the structure
        if (getIntParam (trackChunk.getChildNode (ReaperTags.TRACK_MAIN_SEND), 1) == 0)
            folderStructure.disabledParentSends.put (track, folderStructure.folderStack.isEmpty () ? null : folderStructure.folderTracks.get (0).channel);

        // Folder handling
        final Optional<Node> structureNode = trackChunk.getChildNode (ReaperTags.TRACK_STRUCTURE);
        if (structureNode.isPresent ())
            convertFolderStructure (folderStructure, track, channel, getIntParams (structureNode, -1));
        else
            folderStructure.folderTracks.add (track);

        final Lanes trackLanes = createTrackLanes (dawProject.getProject (), track, folderStructure);

        // Convert all FX devices
        channel.devices = this.convertDevices (mediaFilesMap, track, trackChunk, ReaperTags.CHUNK_FXCHAIN, folderStructure, beatsAndTime.tempoEnvelope);

        final ReaperInstrumentReader instrumentReader = new ReaperInstrumentReader (this.notifier, sourcePath, (name, groups) -> {
            final IMultisampleSource multisampleSource = new DefaultMultisampleSource (null, new String []
            {
                name
            }, name);
            multisampleSource.setGroups (groups);
            return multisampleSource;
        });
        final Optional<IInstrumentSource> multisample = instrumentReader.read (folderStructure.trackLabels.get (track), trackChunk);
        if (multisample.isPresent ())
        {
            final IMultisampleSource multisampleSource = multisample.get ().getMultisampleSource ();
            final IInstrumentSource instrument = new DefaultInstrumentSource (multisampleSource, 0);
            instrument.setName (track.name);
            dawProject.setInstrument (track, new ProjectInstrument (instrument, ReaperInstrumentReader.isDrumKit (multisampleSource)));
        }

        final Set<ContentType> trackTypes = this.convertClips (mediaFilesMap, trackLanes, trackChunk, sourcePath, beatsAndTime);

        if (auxReceive.isEmpty ())
            // Reaper tracks are always hybrid but try to set only the necessary type
            if (trackTypes.isEmpty ())
                track.contentType = new ContentType []
                {
                    ContentType.NOTES,
                    ContentType.AUDIO
                };
            else
                track.contentType = trackTypes.toArray (new ContentType [trackTypes.size ()]);

        this.convertAutomation (track, trackChunk, folderStructure, beatsAndTime);

        return track;
    }


    /**
     * Handle a track which is not routed to its parent folder (or the master if it is on the top
     * level). In a DAWproject each track has exactly one output, therefore use one of the sends for
     * it. Since the level of an output is always 0dB, the level of the send is moved to the volume
     * of the track and removed from all other post-fader sends.
     *
     * @param track The track
     * @param folderStructure The folder structure
     * @param adjustedTracks Where to add the name of the track if its volume was modified
     * @return True if the track is routed correctly, false if it is additionally audible on its
     *         parent
     */
    private static boolean convertDisabledParentSend (final Track track, final FolderStructure folderStructure, final List<String> adjustedTracks)
    {
        final Channel channel = track.channel;
        final Channel parentChannel = folderStructure.disabledParentSends.get (track);
        final Send output = findOutputSend (channel.sends, parentChannel, folderStructure);
        if (output == null)
            return false;

        // The parent folder is the default if there is no destination
        if (output.destination != parentChannel)
            channel.destination = output.destination;

        final double level = output.volume.value.doubleValue ();
        channel.sends.remove (output);
        if (!isUnityLevel (output))
        {
            if (channel.volume == null)
                channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, 1.0);
            channel.volume.value = Double.valueOf (channel.volume.value.doubleValue () * level);
            for (final Timeline timeline: folderStructure.trackLanesMap.get (track).lanes)
                if (timeline instanceof final Points points && points.target.parameter == channel.volume)
                    for (final Point point: points.points)
                        if (point instanceof final RealPoint realPoint)
                            realPoint.value = Double.valueOf (realPoint.value.doubleValue () * level);

            // The automation of the sends is created later and uses these levels
            for (final Send send: channel.sends)
                if (send.type == SendType.POST)
                    send.volume.value = Double.valueOf (send.volume.value.doubleValue () / level);
            adjustedTracks.add (folderStructure.trackLabels.get (track));
        }

        if (channel.sends.isEmpty ())
            channel.sends = null;
        return true;
    }


    /**
     * Find the send which is used as the output of a track. A send with 0dB is preferred since
     * nothing needs to be modified, otherwise the loudest one is used to prevent that another send
     * gets louder than 0dB.
     *
     * @param sends The sends, might be null
     * @param parentChannel The channel of the parent folder, null if the track is on the top level
     * @param folderStructure The folder structure
     * @return The send or null if there is no matching one
     */
    private static Send findOutputSend (final List<Send> sends, final Channel parentChannel, final FolderStructure folderStructure)
    {
        if (sends == null)
            return null;

        Send output = null;
        for (final Send send: sends)
        {
            if (!folderStructure.outputSends.contains (send))
                continue;
            if (isUnityLevel (send))
            {
                if (send.destination == parentChannel)
                    return send;
                if (output == null || !isUnityLevel (output))
                    output = send;
            }
            else if (output == null || !isUnityLevel (output) && send.volume.value.doubleValue () > output.volume.value.doubleValue () + LEVEL_TOLERANCE)
                output = send;
        }
        return output;
    }


    private static boolean isUnityLevel (final Send send)
    {
        return Math.abs (send.volume.value.doubleValue () - 1) < LEVEL_TOLERANCE;
    }


    /**
     * Check if a send can be used as the output of a track.
     *
     * @param sendNode The node of the receive
     * @param sendEnvelope The volume envelope of the send, might be null
     * @param panoramaEnvelope The panorama envelope of the send, might be null
     * @param muteEnvelope The mute envelope of the send, might be null
     * @return True if it is an enabled post-fader send which only changes the volume
     */
    private static boolean isOutputSend (final Node sendNode, final Chunk sendEnvelope, final Chunk panoramaEnvelope, final Chunk muteEnvelope)
    {
        // AUXRECV 1 0 1 0 0 0 0 0 0 - track, mode, volume, panorama, mute, mono, phase, source
        // channel,
        // destination channel
        if (sendEnvelope != null && isActive (sendEnvelope) || panoramaEnvelope != null && isActive (panoramaEnvelope) || muteEnvelope != null && isActive (muteEnvelope) || getDoubleParam (sendNode, 2, 1) < MINIMUM_OUTPUT_LEVEL)
            return false;
        for (final int position: new int []
        {
            1,
            3,
            4,
            5,
            6,
            7,
            8
        })
            if (!isNeutral (sendNode, position, 0))
                return false;
        return true;
    }


    /**
     * Find an envelope of a send. The envelopes are stored after the receive to which they belong.
     *
     * @param trackChunk The chunk of the track which contains the receive
     * @param sendNode The node of the receive
     * @param envelopeName The name of the envelope
     * @return The envelope chunk or null if there is none
     */
    private static Chunk findSendEnvelope (final Chunk trackChunk, final Node sendNode, final String envelopeName)
    {
        final List<Node> nodes = trackChunk.getChildNodes ();
        for (int i = nodes.indexOf (sendNode) + 1; i < nodes.size (); i++)
        {
            final Node node = nodes.get (i);
            if (ReaperTags.TRACK_AUX_RECEIVE.equals (node.getName ()))
                return null;
            if (envelopeName.equals (node.getName ()) && node instanceof final Chunk envelopeChunk)
                return envelopeChunk;
        }
        return null;
    }


    private static void convertFolderStructure (final FolderStructure folderStructure, final Track track, final Channel channel, final int [] structure)
    {
        if (structure.length != 2)
            return;

        switch (structure[0])
        {
            // A top level track or track in a folder
            default:
            case 0:
                folderStructure.folderTracks.add (track);
                break;

            // Folder track
            case 1:
                // Folder tracks are stored as a folder and a master track, which is inside of
                // the folder
                channel.role = MixerRole.MASTER;

                final Track folderTrack = new Track ();
                folderTrack.contentType = new ContentType []
                {
                    ContentType.TRACKS
                };
                folderTrack.name = track.name;
                track.name = track.name + " Master";
                folderTrack.comment = track.comment;
                folderTrack.color = track.color;
                folderStructure.folderTracks.add (folderTrack);
                folderStructure.folderStack.add (folderStructure.folderTracks);
                folderStructure.folderTracks = folderTrack.tracks;
                folderStructure.folderTracks.add (track);
                break;

            // Last track in the folder
            case 2:
                folderStructure.folderTracks.add (track);
                // There might be more levels to close than there are open folders
                for (int i = 0; i < Math.abs (structure[1]) && !folderStructure.folderStack.isEmpty (); i++)
                    folderStructure.folderTracks = folderStructure.folderStack.removeLast ();
                break;
        }
    }


    /**
     * Fill the envelope structure.
     *
     * @param track The track to add the media item clips
     * @param trackChunk The track chunk
     * @param folderStructure The folder structure
     * @param beatsAndTime The beats and/or time conversion information
     */
    private void convertAutomation (final Track track, final Chunk trackChunk, final FolderStructure folderStructure, final BeatsAndTime beatsAndTime)
    {
        final Optional<Node> volumePanNode = trackChunk.getChildNode (ReaperTags.TRACK_VOLUME_PAN);
        this.convertAutomation (track, trackChunk, ReaperTags.TRACK_VOLUME_ENVELOPE, track.channel.volume, createVolumeConverter (volumePanNode), folderStructure, beatsAndTime);
        this.convertAutomation (track, trackChunk, ReaperTags.TRACK_PANORAMA_ENVELOPE, track.channel.pan, createPanoramaConverter (volumePanNode), folderStructure, beatsAndTime);
        // A muted track stays muted, independent of the envelope
        if (track.channel.mute == null || !track.channel.mute.value.booleanValue ())
            this.convertAutomation (track, trackChunk, ReaperTags.TRACK_MUTE_ENVELOPE, track.channel.mute, null, folderStructure, beatsAndTime);
    }


    /**
     * Create the converter for the points of a volume envelope. Reaper combines the static value
     * (e.g. the position of the fader) with the values of the envelope in all automation modes.
     *
     * @param volumePanNode The node which contains the static volume and panorama
     * @return The converter
     */
    private static DoubleUnaryOperator createVolumeConverter (final Optional<Node> volumePanNode)
    {
        final double [] volumePan = getDoubleParams (volumePanNode, 0);
        if (volumePan.length < 1)
            return DoubleUnaryOperator.identity ();
        return value -> value * volumePan[0];
    }


    /**
     * Create the converter for the points of a panorama envelope. The static panorama is added.
     *
     * @param volumePanNode The node which contains the static volume and panorama
     * @return The converter
     */
    private static DoubleUnaryOperator createPanoramaConverter (final Optional<Node> volumePanNode)
    {
        final double [] volumePan = getDoubleParams (volumePanNode, 0);
        if (volumePan.length < 2)
            return Conversions::panEnvelopeToNormalized;
        return createPanoramaConverter (volumePan[1]);
    }


    private static DoubleUnaryOperator createPanoramaConverter (final double panorama)
    {
        // The envelope is inverted
        return value -> Conversions.panEnvelopeToNormalized (Math.clamp (value - panorama, -1, 1));
    }


    /**
     * Convert an envelope of a mixer parameter into an automation lane of the track.
     *
     * @param track The track to which to add the automation
     * @param trackChunk The chunk which contains the envelope
     * @param envelopeName The name of the envelope chunk
     * @param parameter The automated parameter
     * @param valueConverter Converts the values of the envelope to the range of the parameter, null
     *            if it is a boolean parameter
     * @param folderStructure The folder structure
     * @param beatsAndTime The beats and/or time conversion information
     */
    private void convertAutomation (final Track track, final Chunk trackChunk, final String envelopeName, final Parameter parameter, final DoubleUnaryOperator valueConverter, final FolderStructure folderStructure, final BeatsAndTime beatsAndTime)
    {
        final Optional<Node> envelopeNode = trackChunk.getChildNode (envelopeName);
        if (envelopeNode.isPresent () && envelopeNode.get () instanceof final Chunk envelopeChunk)
            this.convertAutomation (track, envelopeChunk, parameter, valueConverter, folderStructure, beatsAndTime);
    }


    private void convertAutomation (final Track track, final Chunk envelopeChunk, final Parameter parameter, final DoubleUnaryOperator valueConverter, final FolderStructure folderStructure, final BeatsAndTime beatsAndTime)
    {
        final Lanes lanes = folderStructure.trackLanesMap.get (track);
        if (envelopeChunk == null || lanes == null)
            return;

        final String envelopeName = ENVELOPE_NAMES.getOrDefault (envelopeChunk.getName (), envelopeChunk.getName ());
        if (!isActive (envelopeChunk))
        {
            // Reaper also stores envelopes which were never edited, these have only 1 point
            if (envelopeChunk.getChildNodes (ReaperTags.ENVELOPE_POINT).size () > 1)
                this.notifier.logError ("IDS_NOTIFY_INACTIVE_TRACK_ENVELOPE", folderStructure.trackLabels.get (track), envelopeName);
            return;
        }

        final Points envelope = new Points ();
        lanes.lanes.add (envelope);

        if (valueConverter != null)
            envelope.unit = parameter instanceof final RealParameter realParameter ? realParameter.unit : Unit.LINEAR;

        envelope.target.parameter = parameter;

        final List<EnvelopePoint> envelopePoints = readEnvelopePoints (envelopeChunk, valueConverter != null, 0, 1, beatsAndTime.tempoEnvelope);
        for (final EnvelopePoint envelopePoint: this.insertAutomationItems (envelopePoints, envelopeChunk, valueConverter != null, getItemValueConverter (envelopeChunk), folderStructure.trackLabels.get (track), folderStructure, beatsAndTime.tempoEnvelope))
        {
            final Point point;
            if (valueConverter == null)
            {
                final BoolPoint boolPoint = new BoolPoint ();
                // Mute envelopes are inverted: 1 = not muted (send is enabled), 0 = muted
                final boolean isMuted = envelopePoint.value < 0.5;
                boolPoint.value = Boolean.valueOf (ReaperTags.TRACK_AUX_MUTE_ENVELOPE.equals (envelopeChunk.getName ()) ? !isMuted : isMuted);
                point = boolPoint;
            }
            else
            {
                final RealPoint realPoint = new RealPoint ();
                realPoint.value = Double.valueOf (valueConverter.applyAsDouble (envelopePoint.value));
                realPoint.interpolation = envelopePoint.isLinear ? Interpolation.LINEAR : Interpolation.HOLD;
                point = realPoint;
            }

            point.time = Double.valueOf (handleTime (beatsAndTime, envelopePoint.time, true));
            envelope.points.add (point);
        }

        removeHiddenPoints (envelope.points);
        harmonizeInterpolation (envelope.points);
        convertToBeats (envelope, beatsAndTime.tempoEnvelope);
    }


    /**
     * Convert the positions of all points from seconds to beats, since Bitwig ignores tempo changes
     * if the positions are in seconds.
     *
     * @param envelope The envelope to convert
     * @param tempoEnvelope The project tempo map
     */
    private static void convertToBeats (final Points envelope, final List<TempoChange> tempoEnvelope)
    {
        envelope.timeUnit = TimeUnit.BEATS;
        for (final Point point: envelope.points)
            point.time = Double.valueOf (TempoConverter.secondsToBeats (point.time.doubleValue (), tempoEnvelope));
    }


    /**
     * Get the name of a track for log messages.
     *
     * @param name The name of the track
     * @param trackNumber The number of the track, starting with 1
     * @return The name or the number if the track has no name
     */
    private static String getTrackLabel (final String name, final int trackNumber)
    {
        return name == null || name.isBlank () ? Integer.toString (trackNumber) : name;
    }


    /**
     * Check if the level of a send is higher than 0dB, which is the maximum in some DAWs.
     *
     * @param send The send
     * @param sendEnvelope The volume envelope of the send, might be null
     * @return True if the level or one of the active envelope points is higher
     */
    private static boolean isAboveMaximum (final Send send, final Chunk sendEnvelope)
    {
        final double sendLevel = send.volume.value.doubleValue ();
        if (sendLevel > 1 + LEVEL_TOLERANCE)
            return true;
        if (sendEnvelope != null && isActive (sendEnvelope))
            for (final Node pointNode: sendEnvelope.getChildNodes (ReaperTags.ENVELOPE_POINT))
                if (getDoubleParam (pointNode, 1, 0) * sendLevel > 1 + LEVEL_TOLERANCE)
                    return true;
        return false;
    }


    /**
     * Log the parts of the project which cannot be converted and which are not already logged
     * during the conversion.
     *
     * @param rootChunk The root chunk
     */
    private void logLimitations (final Chunk rootChunk)
    {
        // The start and the end of a region have the same index
        final Set<String> regions = new HashSet<> ();
        for (final Node node: rootChunk.getChildNodes (ReaperTags.PROJECT_MARKER))
            if ((getIntParam (node, 3, 0) & 1) > 0)
                regions.add (getParam (node, 0, ""));
        if (!regions.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_REGIONS_NOT_CONVERTED", Integer.toString (regions.size ()));

        int trackNumber = 0;
        int pitchChanges = 0;
        for (final Node trackNode: rootChunk.getChildNodes (ReaperTags.CHUNK_TRACK))
        {
            if (!(trackNode instanceof final Chunk trackChunk))
                continue;

            trackNumber++;
            final String trackName = getTrackLabel (getParam (trackChunk.getChildNode (ReaperTags.TRACK_NAME), "Track"), trackNumber);

            int itemsWithTakes = 0;
            int itemsWithoutSource = 0;
            int itemsWithMidiFile = 0;
            final Map<String, Integer> itemSettings = new TreeMap<> ();
            for (final Node itemNode: trackChunk.getChildNodes (ReaperTags.CHUNK_ITEM))
                if (itemNode instanceof final Chunk itemChunk)
                {
                    if (itemChunk.getChildNode (ReaperTags.ITEM_TAKE).isPresent ())
                        itemsWithTakes++;
                    final Chunk takeChunk = getActiveTake (itemChunk);
                    if (isPitchChanged (takeChunk))
                        pitchChanges++;

                    final Optional<Node> sourceNode = takeChunk.getChildNode (ReaperTags.CHUNK_ITEM_SOURCE);
                    if (sourceNode.isEmpty ())
                        itemsWithoutSource++;
                    else if ("MIDI".equals (getParam (sourceNode, "")) && sourceNode.get () instanceof final Chunk sourceChunk && readTicksPerQuarterNote (sourceChunk) == -1)
                        itemsWithMidiFile++;
                    for (final String setting: getUnsupportedSettings (itemChunk, takeChunk))
                        itemSettings.merge (setting, Integer.valueOf (1), Integer::sum);
                }
            if (itemsWithTakes > 0)
                this.notifier.logError ("IDS_NOTIFY_TAKES_NOT_CONVERTED", trackName, Integer.toString (itemsWithTakes));
            if (itemsWithoutSource > 0)
                this.notifier.logError ("IDS_NOTIFY_EMPTY_ITEMS_NOT_CONVERTED", trackName, Integer.toString (itemsWithoutSource));
            if (itemsWithMidiFile > 0)
                this.notifier.logError ("IDS_NOTIFY_MIDI_FILES_NOT_CONVERTED", trackName, Integer.toString (itemsWithMidiFile));
            for (final Map.Entry<String, Integer> entry: itemSettings.entrySet ())
                this.notifier.logError ("IDS_NOTIFY_ITEM_SETTING_NOT_CONVERTED", trackName, entry.getKey (), entry.getValue ().toString ());

            for (final Map.Entry<String, String> entry: PRE_FX_ENVELOPES.entrySet ())
                if (trackChunk.getChildNode (entry.getKey ()).orElse (null) instanceof final Chunk envelopeChunk && isActive (envelopeChunk) && envelopeChunk.getChildNode (ReaperTags.ENVELOPE_POINT).isPresent ())
                    this.notifier.logError ("IDS_NOTIFY_AUTOMATION_NOT_CONVERTED", trackName, entry.getValue ());
        }

        if (pitchChanges > 0)
            this.notifier.logError ("IDS_NOTIFY_PITCH_CHANGES_WITH_PLAY_RATE", Integer.toString (pitchChanges));
    }


    /**
     * Get the settings of an item which change its sound but cannot be converted.
     *
     * @param itemChunk The item chunk
     * @param takeChunk The chunk of the active take, identical to the item chunk if it is the first
     *            one
     * @return The names of the settings for the log message
     */
    private static Set<String> getUnsupportedSettings (final Chunk itemChunk, final Chunk takeChunk)
    {
        final Set<String> settings = new HashSet<> ();

        // The panorama and phase have no effect on MIDI items
        final boolean isMidi = "MIDI".equals (getParam (takeChunk.getChildNode (ReaperTags.CHUNK_ITEM_SOURCE), ""));
        if (!isMidi && getItemLevel (itemChunk, takeChunk).isPhaseInverted ())
            settings.add ("Phase");

        for (final Node node: takeChunk.getChildNodes ())
            switch (node.getName ())
            {
                // The settings of the other takes follow
                case ReaperTags.ITEM_TAKE:
                    return settings;

                // PLAYRATE 1 1 2 -1 - 3rd parameter is the pitch in semitones
                case ReaperTags.ITEM_PLAYRATE:
                    final double pitch = getDoubleParam (node, 2, 0);
                    if (isMidi && Math.abs (pitch - Math.round (pitch)) >= LEVEL_TOLERANCE)
                        settings.add ("Pitch (cents)");
                    break;

                case ReaperTags.ITEM_STRETCH_MARKERS:
                    if (hasStretching (node.getParameters ()))
                        if (isMidi)
                            settings.add ("Stretch markers");
                        else if (parseStretchMarkers (node.getParameters ()).stream ().anyMatch (marker -> marker.slope != 0))
                            settings.add ("Slope of stretch markers");
                    break;

                case ReaperTags.ITEM_TAKE_FX:
                    if (node instanceof final Chunk fxChunk && fxChunk.getChildNode (ReaperTags.FXCHAIN_BYPASS).isPresent ())
                        settings.add ("Take FX");
                    break;

                default:
                    if (isMidi && TAKE_ENVELOPES.contains (node.getName ()) && node instanceof final Chunk envelopeChunk && isActive (envelopeChunk))
                        settings.add ("Take envelopes");
                    break;
            }

        return settings;
    }


    /**
     * Get the volume and panorama of the active take of an item.
     *
     * @param itemChunk The item chunk
     * @param takeChunk The chunk of the active take, identical to the item chunk if it is the first
     *            one
     * @return The volume and panorama
     */
    private static ItemLevel getItemLevel (final Chunk itemChunk, final Chunk takeChunk)
    {
        // VOLPAN 1 0 1 -1 - item volume, panorama and volume of the first take, pan law. The item
        // volume is used for all takes
        final Optional<Node> volumePanNode = itemChunk.getChildNode (ReaperTags.ITEM_VOLUME_PAN);
        final double itemVolume = volumePanNode.isPresent () ? getDoubleParam (volumePanNode.get (), 0, 1) : 1;
        if (takeChunk == itemChunk)
        {
            if (volumePanNode.isEmpty ())
                return new ItemLevel (1, 0, false);
            final double takeVolume = getDoubleParam (volumePanNode.get (), 2, 1);
            return new ItemLevel (itemVolume * Math.abs (takeVolume), getDoubleParam (volumePanNode.get (), 1, 0), takeVolume < 0);
        }

        // TAKEVOLPAN 0 1 -1 - panorama, volume, pan law
        final Optional<Node> takeVolumePanNode = takeChunk.getChildNode (ReaperTags.ITEM_TAKE_VOLUME_PAN);
        if (takeVolumePanNode.isEmpty ())
            return new ItemLevel (itemVolume, 0, false);
        final double takeVolume = getDoubleParam (takeVolumePanNode.get (), 1, 1);
        return new ItemLevel (itemVolume * Math.abs (takeVolume), getDoubleParam (takeVolumePanNode.get (), 0, 0), takeVolume < 0);
    }


    /**
     * Add the volume, panorama and pitch of an item to its content.
     *
     * @param content The audio content
     * @param itemLevel The volume and panorama
     * @param pitch The pitch in semitones
     * @return The content, wrapped into lanes if there are values to set
     */
    private static Timeline addItemExpressions (final Timeline content, final ItemLevel itemLevel, final double pitch)
    {
        if (itemLevel.isNeutral () && pitch == 0)
            return content;

        final Lanes lanes = new Lanes ();
        lanes.lanes.add (content);
        if (Math.abs (itemLevel.volume - 1) >= LEVEL_TOLERANCE)
            lanes.lanes.add (createExpression (ExpressionType.GAIN, Unit.LINEAR, itemLevel.volume));
        if (Math.abs (itemLevel.panorama) >= LEVEL_TOLERANCE)
            lanes.lanes.add (createExpression (ExpressionType.PAN, Unit.LINEAR, itemLevel.panorama));
        if (pitch != 0)
            lanes.lanes.add (createExpression (ExpressionType.TRANSPOSE, Unit.SEMITONES, pitch));
        return lanes;
    }


    private static Points createExpression (final ExpressionType type, final Unit unit, final double value)
    {
        final Points points = new Points ();
        points.unit = unit;
        points.target.expression = type;
        final RealPoint point = new RealPoint ();
        point.time = Double.valueOf (0);
        point.value = Double.valueOf (value);
        point.interpolation = Interpolation.LINEAR;
        points.points.add (point);
        return points;
    }


    private static boolean isNeutral (final Node node, final int position, final double neutralValue)
    {
        return Math.abs (getDoubleParam (node, position, neutralValue) - neutralValue) < LEVEL_TOLERANCE;
    }


    /**
     * Convert the stretch markers of a take to warps.
     *
     * @param takeChunk The take chunk
     * @param audio The audio file
     * @param itemPosition The position of the item in seconds
     * @param itemLength The length of the item in seconds
     * @param playRate The play rate
     * @param beatsAndTime The beats and/or time conversion information
     * @return The stretched audio, null if there are no stretch markers which have an effect or if
     *         they cannot be converted
     */
    private StretchedAudio convertStretchMarkers (final Chunk takeChunk, final Audio audio, final double itemPosition, final double itemLength, final double playRate, final BeatsAndTime beatsAndTime)
    {
        final List<String> parameters = getStretchMarkerParameters (takeChunk);
        if (itemLength <= 0 || !hasStretching (parameters))
            return null;

        // The positions of the markers are affected by the play rate. The speed does not change
        // before the first and after the last marker
        final NavigableMap<Double, Double> positions = new TreeMap<> ();
        final List<StretchMarker> markers = parseStretchMarkers (parameters);
        for (final StretchMarker marker: markers)
            positions.put (Double.valueOf (marker.position / playRate), Double.valueOf (marker.sourcePosition));
        final List<double []> warpPositions = new ArrayList<> ();
        if (!positions.isEmpty ())
        {
            warpPositions.add (getStretchedPosition (positions, 0, playRate));
            for (final Double time: positions.keySet ())
                if (time.doubleValue () > STRETCH_TOLERANCE && time.doubleValue () < itemLength - STRETCH_TOLERANCE)
                    warpPositions.add (getStretchedPosition (positions, time.doubleValue (), playRate));
            // The speed also changes with the tempo since the warps are in beats
            for (final TempoChange tempoChange: beatsAndTime.tempoEnvelope)
            {
                final double time = tempoChange.getTime () - itemPosition;
                if (time > STRETCH_TOLERANCE && time < itemLength - STRETCH_TOLERANCE)
                    warpPositions.add (getStretchedPosition (positions, time, playRate));
            }
            warpPositions.add (getStretchedPosition (positions, itemLength, playRate));
            warpPositions.sort (Comparator.comparingDouble (warpPosition -> warpPosition[0]));
        }

        // Reversed parts and loops cannot be converted
        final double sourceStart = warpPositions.isEmpty () ? -1 : warpPositions.get (0)[1];
        final double sourceEnd = warpPositions.isEmpty () ? -1 : warpPositions.get (warpPositions.size () - 1)[1];
        boolean isValid = sourceStart > -STRETCH_TOLERANCE && (audio.duration <= 0 || sourceEnd < audio.duration + LOOP_TOLERANCE);
        for (int i = 1; i < warpPositions.size (); i++)
            isValid &= warpPositions.get (i)[1] > warpPositions.get (i - 1)[1];
        if (!isValid)
        {
            this.notifier.logError ("IDS_NOTIFY_STRETCH_MARKERS_NOT_CONVERTED", Double.toString (Math.round (itemPosition * 1000.0) / 1000.0));
            return null;
        }

        // Add the not visible part of the audio before and after the item
        final double factor = handleDuration (beatsAndTime, itemPosition, itemLength) / itemLength / playRate;
        final double offset = Math.max (0, sourceStart) * factor;
        final Warps warps = new Warps ();
        warps.timeUnit = TimeUnit.BEATS;
        warps.contentTimeUnit = TimeUnit.SECONDS;
        warps.content = audio;
        addWarp (warps, 0, 0);
        double lastTime = 0;
        for (final double [] warpPosition: warpPositions)
        {
            lastTime = offset + handleDuration (beatsAndTime, itemPosition, warpPosition[0]);
            addWarp (warps, lastTime, warpPosition[1]);
        }
        if (audio.duration > 0)
            addWarp (warps, lastTime + (audio.duration - sourceEnd) * factor, audio.duration);
        return new StretchedAudio (warps, offset);
    }


    private static void addWarp (final Warps warps, final double time, final double contentTime)
    {
        // Ignore identical positions
        final Warp previous = warps.events.isEmpty () ? null : warps.events.get (warps.events.size () - 1);
        if (previous != null && (time - previous.time < STRETCH_TOLERANCE || contentTime - previous.contentTime < STRETCH_TOLERANCE))
            return;
        final Warp warp = new Warp ();
        warp.time = time;
        warp.contentTime = contentTime;
        warps.events.add (warp);
    }


    /**
     * Get the position in the audio file for a position in the item.
     *
     * @param positions The positions of the stretch markers in the item and in the audio file, must
     *            not be empty
     * @param time The position in the item in seconds
     * @param playRate The play rate, used before the first and after the last marker
     * @return The position in the item and the position in the audio file in seconds
     */
    private static double [] getStretchedPosition (final NavigableMap<Double, Double> positions, final double time, final double playRate)
    {
        final Map.Entry<Double, Double> previous = positions.floorEntry (Double.valueOf (time));
        final Map.Entry<Double, Double> next = positions.ceilingEntry (Double.valueOf (time));
        final Map.Entry<Double, Double> reference = previous == null ? next : previous;
        final double start = reference.getKey ().doubleValue ();
        final double sourceStart = reference.getValue ().doubleValue ();
        double speed = playRate;
        if (previous != null && next != null && next.getKey ().doubleValue () > start)
            speed = (next.getValue ().doubleValue () - sourceStart) / (next.getKey ().doubleValue () - start);
        return new double []
        {
            time,
            sourceStart + (time - start) * speed
        };
    }


    private static List<String> getStretchMarkerParameters (final Chunk takeChunk)
    {
        final List<String> parameters = new ArrayList<> ();
        for (final Node node: takeChunk.getChildNodes ())
        {
            // The stretch markers of the other takes follow
            if (ReaperTags.ITEM_TAKE.equals (node.getName ()))
                break;
            if (!ReaperTags.ITEM_STRETCH_MARKERS.equals (node.getName ()))
                continue;
            if (!parameters.isEmpty ())
                parameters.add ("+");
            parameters.addAll (node.getParameters ());
        }
        return parameters;
    }


    /**
     * Parse stretch markers.
     *
     * @param parameters The parameters, the markers are separated by a plus sign
     * @return The markers, empty if they are not valid
     */
    private static List<StretchMarker> parseStretchMarkers (final List<String> parameters)
    {
        final List<StretchMarker> markers = new ArrayList<> ();
        try
        {
            int start = 0;
            while (start < parameters.size ())
            {
                int end = start;
                while (end < parameters.size () && !"+".equals (parameters.get (end)))
                    end++;
                if (end - start < 2)
                    return Collections.emptyList ();
                markers.add (new StretchMarker (parseFiniteDouble (parameters.get (start)), parseFiniteDouble (parameters.get (start + 1)), end - start > 2 ? parseFiniteDouble (parameters.get (start + 2)) : 0));
                start = end + 1;
            }
        }
        catch (final NumberFormatException _)
        {
            return Collections.emptyList ();
        }
        return markers;
    }


    /**
     * Check if stretch markers have an effect. E.g. 'SM 0 1.5 + 2 3.5' has none since the distance
     * of the markers in the item and the source is identical.
     *
     * @param parameters The parameters of the stretch markers: the position in the item, the
     *            position in the source, an optional slope and more. The markers are separated by a
     *            plus sign
     * @return True if a part of the item is stretched
     */
    private static boolean hasStretching (final List<String> parameters)
    {
        double previousOffset = Double.NaN;
        int start = 0;
        try
        {
            while (start + 1 < parameters.size ())
            {
                int end = start;
                while (end < parameters.size () && !"+".equals (parameters.get (end)))
                    end++;
                if (end - start < 2)
                    return true;

                final double offset = Double.parseDouble (parameters.get (start + 1)) - Double.parseDouble (parameters.get (start));
                final boolean hasSlope = end - start > 2 && Double.parseDouble (parameters.get (start + 2)) != 0;
                if (hasSlope || Math.abs (offset - previousOffset) > STRETCH_TOLERANCE)
                    return true;
                previousOffset = offset;
                start = end + 1;
            }
        }
        catch (final NumberFormatException _)
        {
            return true;
        }
        return false;
    }


    private static boolean isPitchChanged (final Chunk takeChunk)
    {
        final double [] playRateParams = getDoubleParams (takeChunk.getChildNode (ReaperTags.ITEM_PLAYRATE), 0);
        if (playRateParams.length < 2 || playRateParams[0] <= 0 || Math.abs (playRateParams[0] - 1) < PLAY_RATE_TOLERANCE || playRateParams[1] != 0)
            return false;
        return !"MIDI".equals (getParam (takeChunk.getChildNode (ReaperTags.CHUNK_ITEM_SOURCE), ""));
    }


    /**
     * Check if an envelope is switched on.
     *
     * @param envelopeChunk The envelope chunk
     * @return True if it is active, which is the default if not set
     */
    private static boolean isActive (final Chunk envelopeChunk)
    {
        return getIntParam (envelopeChunk.getChildNode (ReaperTags.ENVELOPE_ACTIVE), 1) != 0;
    }


    /**
     * In DAWproject the interpolation of a point is used for the segment which starts at the point
     * but Bitwig uses it for the segment which ends at the point. Therefore, modify the points in a
     * way that both lead to the same result: both ends of a ramp are linear. If a value is held and
     * one of the ends is linear, a 2nd point with the held value is added directly before the next
     * point.
     *
     * @param points The points of an envelope
     */
    private static void harmonizeInterpolation (final List<Point> points)
    {
        final List<RealPoint> realPoints = new ArrayList<> ();
        for (final Point point: points)
            if (point instanceof final RealPoint realPoint)
                realPoints.add (realPoint);

        // Find all held values which end with a jump. This needs to be done before the
        // interpolation is modified
        final Set<RealPoint> heldPoints = new HashSet<> ();
        final Set<RealPoint> rampEnds = new HashSet<> ();
        for (int i = 0; i < realPoints.size () - 1; i++)
        {
            final RealPoint point = realPoints.get (i);
            final RealPoint nextPoint = realPoints.get (i + 1);
            final boolean isSamePosition = nextPoint.time.doubleValue () - point.time.doubleValue () < SAME_POSITION;
            if (isSamePosition || point.value.equals (nextPoint.value))
                continue;
            if (point.interpolation == Interpolation.LINEAR)
                rampEnds.add (nextPoint);
            else
                heldPoints.add (point);
        }

        for (final RealPoint rampEnd: rampEnds)
            rampEnd.interpolation = Interpolation.LINEAR;

        for (int i = realPoints.size () - 2; i >= 0; i--)
        {
            final RealPoint point = realPoints.get (i);
            final RealPoint nextPoint = realPoints.get (i + 1);
            if (heldPoints.contains (point) && (point.interpolation == Interpolation.LINEAR || nextPoint.interpolation == Interpolation.LINEAR))
            {
                final RealPoint holdEnd = new RealPoint ();
                holdEnd.time = nextPoint.time;
                holdEnd.value = point.value;
                holdEnd.interpolation = Interpolation.LINEAR;
                points.add (points.indexOf (nextPoint), holdEnd);
            }
        }
    }


    /**
     * Reaper stores a jump as 2 points which are nearly at the same position. If the value is held
     * before the jump, the first one has no effect. It needs to be removed since both end up at the
     * same position in the DAWproject and e.g. Bitwig might use the wrong one.
     *
     * @param points The points of an envelope
     */
    private static void removeHiddenPoints (final List<? extends Point> points)
    {
        for (int i = points.size () - 2; i >= 0; i--)
        {
            final double time = points.get (i).time.doubleValue ();
            if (points.get (i + 1).time.doubleValue () - time >= SAME_POSITION)
                continue;

            if (i == 0 && time >= SAME_POSITION)
            {
                // The value of the first point is also valid before it
                if (points.get (0) instanceof final BoolPoint firstPoint)
                    firstPoint.time = Double.valueOf (0);
                continue;
            }

            if (i == 0 || !(points.get (i - 1) instanceof final RealPoint previous) || previous.interpolation != Interpolation.LINEAR)
                points.remove (i);
        }
    }


    private static Points convertTempoAutomation (final DawProjectContainer dawProject, final Chunk rootChunk)
    {
        final Optional<Node> envelopeNode = rootChunk.getChildNode (ReaperTags.PROJECT_TEMPO_ENVELOPE);
        if (!envelopeNode.isPresent () || !(envelopeNode.get () instanceof final Chunk envelopeChunk))
            return null;

        final Points tempoEnvelope = new Points ();

        // Note: Reaper does also apply the envelope if it is not active!

        // Time envelope must be kept in seconds here, it is converted after the tempo map was
        // created
        tempoEnvelope.timeUnit = TimeUnit.SECONDS;

        final Project project = dawProject.getProject ();
        project.arrangement.tempoAutomation = tempoEnvelope;

        tempoEnvelope.unit = Unit.BPM;
        tempoEnvelope.target.parameter = project.transport.tempo;

        final Points signatureEnvelope = new Points ();
        signatureEnvelope.timeUnit = TimeUnit.SECONDS;
        signatureEnvelope.target.parameter = project.transport.timeSignature;

        for (final Node pointNode: envelopeChunk.getChildNodes (ReaperTags.ENVELOPE_POINT))
        {
            final RealPoint point = new RealPoint ();
            final double timeValue = getDoubleParam (pointNode, 0, 0);
            // Time envelope must be kept in seconds!
            point.time = Double.valueOf (timeValue);
            point.value = Double.valueOf (getDoubleParam (pointNode, 1, 0));
            point.interpolation = getIntParam (pointNode, 2, 1) == 0 ? Interpolation.LINEAR : Interpolation.HOLD;
            tempoEnvelope.points.add (point);

            final int signature = getIntParam (pointNode, 3, 0);
            if (signature > 0)
            {
                final TimeSignaturePoint timeSigPoint = new TimeSignaturePoint ();
                timeSigPoint.time = point.time;
                timeSigPoint.numerator = Integer.valueOf (signature & 0xFFFF);
                timeSigPoint.denominator = Integer.valueOf (signature >> 16 & 0xFFFF);
                signatureEnvelope.points.add (timeSigPoint);
            }
        }

        harmonizeInterpolation (tempoEnvelope.points);

        if (!signatureEnvelope.points.isEmpty ())
        {
            // Make sure there is a signature marker at position 0
            if (signatureEnvelope.points.get (0).time.doubleValue () > 0)
            {
                final TimeSignaturePoint timeSigPoint = new TimeSignaturePoint ();
                timeSigPoint.time = Double.valueOf (0);
                timeSigPoint.numerator = project.transport.timeSignature.numerator;
                timeSigPoint.denominator = project.transport.timeSignature.denominator;
                signatureEnvelope.points.add (0, timeSigPoint);
            }
            project.arrangement.timeSignatureAutomation = signatureEnvelope;
        }

        return tempoEnvelope;
    }


    /**
     * Fill the devices structure.
     *
     * @param mediaFilesMap Map to collect media files
     * @param track The track
     * @param trackChunk The track chunk
     * @param chunkName The name of the FX list chunk
     * @param folderStructure The folder structure
     * @param tempoEnvelope The project tempo map
     * @return The list with the parsed devices
     */
    private List<Device> convertDevices (final Map<String, File> mediaFilesMap, final Track track, final Chunk trackChunk, final String chunkName, final FolderStructure folderStructure, final List<TempoChange> tempoEnvelope)
    {
        final List<Device> devices = new ArrayList<> ();

        final Optional<Node> fxChainNode = trackChunk.getChildNode (chunkName);
        if (fxChainNode.isEmpty ())
            return Collections.emptyList ();

        final Node fxNode = fxChainNode.get ();
        if (fxNode instanceof final Chunk fxChainChunk)
        {
            boolean bypass = false;
            boolean offline = false;
            Device device = null;

            for (final Node node: fxChainChunk.getChildNodes ())
            {
                final String nodeName = node.getName ();

                if (ReaperTags.FXCHAIN_BYPASS.equals (nodeName))
                {
                    device = null;
                    final int [] params = getIntParams (node, 0);
                    bypass = params.length > 0 && params[0] > 0;
                    offline = params.length > 1 && params[1] > 0;
                }
                else if ((ReaperTags.CHUNK_CLAP.equals (nodeName) || ReaperTags.CHUNK_VST.equals (nodeName)) && node instanceof final Chunk chunk)
                {
                    device = this.convertDevice (mediaFilesMap, chunk, bypass, offline);
                    if (device != null)
                        devices.add (device);
                }
                else if (UNSUPPORTED_PLUGINS.contains (nodeName))
                    this.notifier.logError ("IDS_NOTIFY_PLUGIN_NOT_CONVERTED", folderStructure.trackLabels.get (track), getParam (node, 0, nodeName));
                else if (ReaperTags.FXCHAIN_PARAMETER_ENVELOPE.equals (nodeName) && node instanceof final Chunk paramEnvChunk && device != null)
                    this.createAutomationParameters (track, device, paramEnvChunk, folderStructure, tempoEnvelope);
            }
        }

        return devices;
    }


    /**
     * Convert a plug-in parameter envelope (PARMENV) into an automation lane of the track. Disabled
     * envelopes are not supported.
     *
     * @param track The track which contains the plug-in
     * @param device The plug-in
     * @param paramEnvChunk The envelope chunk
     * @param folderStructure The folder structure
     * @param tempoEnvelope The project tempo map, to convert the point positions to beats
     */
    private void createAutomationParameters (final Track track, final Device device, final Chunk paramEnvChunk, final FolderStructure folderStructure, final List<TempoChange> tempoEnvelope)
    {
        final String identifier = getParam (paramEnvChunk, 0, "");
        if (!isActive (paramEnvChunk))
        {
            this.notifier.logError ("IDS_NOTIFY_UNSUPPORTED_PLUGIN_AUTOMATION", device.deviceName, identifier);
            return;
        }

        final int paramID;
        final double minimum;
        final double maximum;
        final double defaultValue;
        final List<RealPoint> points = new ArrayList<> ();
        try
        {
            paramID = parseParameterID (device, identifier);
            final List<String> envelopeParameters = paramEnvChunk.getParameters ();
            minimum = parseFiniteDouble (envelopeParameters.get (1));
            maximum = parseFiniteDouble (envelopeParameters.get (2));
            defaultValue = parseFiniteDouble (envelopeParameters.get (3));
            if (maximum <= minimum)
                throw new NumberFormatException ();

            // Refuse the whole envelope if there is an invalid point
            for (final Node pointNode: paramEnvChunk.getChildNodes (ReaperTags.ENVELOPE_POINT))
            {
                parseFiniteDouble (pointNode.getParameters ().get (0));
                parseFiniteDouble (pointNode.getParameters ().get (1));
            }
            final List<EnvelopePoint> envelopePoints = readEnvelopePoints (paramEnvChunk, true, 0, 1, tempoEnvelope);
            for (final EnvelopePoint envelopePoint: this.insertAutomationItems (envelopePoints, paramEnvChunk, true, value -> minimum + value * (maximum - minimum), folderStructure.trackLabels.get (track), folderStructure, tempoEnvelope))
                points.add (createRealPoint (TempoConverter.secondsToBeats (envelopePoint.time, tempoEnvelope), normalize (envelopePoint.value, minimum, maximum), envelopePoint.isLinear));
        }
        catch (final NumberFormatException | IndexOutOfBoundsException _)
        {
            this.notifier.logError ("IDS_NOTIFY_UNSUPPORTED_PLUGIN_AUTOMATION", device.deviceName, identifier);
            return;
        }

        removeHiddenPoints (points);

        // Reaper uses the value range of the plug-in, which can be anything for CLAP, but Bitwig
        // uses
        // normalized values
        final RealParameter param = Utility.createRealParameter (Unit.NORMALIZED, 0, 1, normalize (defaultValue, minimum, maximum));
        param.parameterID = Integer.valueOf (paramID);
        device.automatedParameters.add (param);

        final Points envelope = new Points ();
        envelope.timeUnit = TimeUnit.BEATS;
        envelope.unit = Unit.NORMALIZED;
        envelope.target.parameter = param;
        envelope.points.addAll (points);
        harmonizeInterpolation (envelope.points);
        folderStructure.trackLanesMap.get (track).lanes.add (envelope);
    }


    /**
     * Get the parameter ID from the identifier of a parameter envelope. VST 3 and CLAP use
     * 'index:ID', VST 2 uses the index which might be followed by ':_' and more text.
     *
     * @param device The plug-in
     * @param identifier The identifier
     * @return The parameter ID
     * @throws NumberFormatException The identifier is not valid for the type of plug-in
     */
    private static int parseParameterID (final Device device, final String identifier)
    {
        final String [] idParts = identifier.split (":", 2);
        if (device instanceof Vst3Plugin || device instanceof ClapPlugin)
        {
            if (idParts.length < 2)
                throw new NumberFormatException ();
            // Reaper writes the 32-bit IDs unsigned
            return idParts[1].startsWith ("-") ? Integer.parseInt (idParts[1]) : Integer.parseUnsignedInt (idParts[1]);
        }

        final int paramID = Integer.parseInt (idParts[0]);
        if (paramID < 0 || idParts.length > 1 && !idParts[1].startsWith ("_"))
            throw new NumberFormatException ();
        return paramID;
    }


    private static double normalize (final double value, final double minimum, final double maximum)
    {
        return Math.clamp ((value - minimum) / (maximum - minimum), 0, 1);
    }


    private static double parseFiniteDouble (final String value)
    {
        final double result = Double.parseDouble (value);
        if (!Double.isFinite (result))
            throw new NumberFormatException ();
        return result;
    }


    /**
     * Analyze one FX device chunk.
     *
     * @param mediaFilesMap Map to collect media files
     * @param chunk The device chunk
     * @param offline True if the FX device is offline
     * @param bypass True if the FX device is bypassed
     * @return The created device
     */
    private Device convertDevice (final Map<String, File> mediaFilesMap, final Chunk chunk, final boolean bypass, final boolean offline)
    {
        final List<String> parameters = chunk.getParameters ();
        if (parameters.size () < 3)
        {
            this.notifier.logError (ERR_COULD_NOT_MATCH_DEVICE, parameters.isEmpty () ? "?" : parameters.get (0));
            return null;
        }

        final String deviceDesc = parameters.get (0);
        final Matcher descMatcher = PATTERN_DEVICE_DESCRIPTION.matcher (deviceDesc);
        if (!descMatcher.matches ())
        {
            this.notifier.logError (ERR_COULD_NOT_MATCH_DEVICE, deviceDesc);
            return null;
        }

        final Device device;
        final String fileEnding;
        boolean isVST2 = false;
        final String pluginType = descMatcher.group (1);
        if (pluginType == null)
        {
            this.notifier.logError ("IDS_NOTIFY_NO_PLUGIN_TYPE");
            return null;
        }

        // The ID is missing in projects of very old Reaper versions
        final boolean isCLAP = ReaperTags.PLUGIN_CLAP.equals (pluginType) || ReaperTags.PLUGIN_CLAP_INSTRUMENT.equals (pluginType);
        if (!isCLAP && parameters.size () < 5)
        {
            this.notifier.logError (ERR_COULD_NOT_MATCH_DEVICE, deviceDesc);
            return null;
        }

        final String deviceID;
        switch (pluginType)
        {
            case ReaperTags.PLUGIN_VST_2, ReaperTags.PLUGIN_VST_2_INSTRUMENT:
                device = new Vst2Plugin ();
                fileEnding = ".fxp";
                isVST2 = true;

                final Matcher idMatcher2 = PATTERN_VST2_ID.matcher (parameters.get (4));
                if (!idMatcher2.matches ())
                {
                    this.notifier.logError (ERR_COULD_NOT_MATCH_DEVICE, deviceDesc);
                    return null;
                }
                deviceID = idMatcher2.group (1);
                break;

            case ReaperTags.PLUGIN_VST_3, ReaperTags.PLUGIN_VST_3_INSTRUMENT:
                device = new Vst3Plugin ();
                fileEnding = ".vstpreset";

                final Matcher idMatcher3 = PATTERN_VST3_ID.matcher (parameters.get (4));
                if (!idMatcher3.matches ())
                {
                    this.notifier.logError (ERR_COULD_NOT_MATCH_DEVICE, deviceDesc);
                    return null;
                }
                deviceID = idMatcher3.group (1);
                break;

            case ReaperTags.PLUGIN_CLAP, ReaperTags.PLUGIN_CLAP_INSTRUMENT:
                device = new ClapPlugin ();
                fileEnding = ".clap-preset";
                deviceID = parameters.get (1);
                break;

            default:
                // AU and build-in devices not supported
                this.notifier.logError ("IDS_NOTIFY_PLUGINTYPE_NOT_SUPPORTED", pluginType);
                return null;
        }

        device.name = descMatcher.group (2);
        // device.pluginVersion -> information not available

        if (ReaperTags.isInstrumentPlugin (pluginType))
            device.deviceRole = DeviceRole.INSTRUMENT;
        else
            // Other type info not available, therefore always assume an audio FX
            device.deviceRole = DeviceRole.AUDIO_FX;

        device.deviceName = device.name;
        device.deviceVendor = descMatcher.group (3);
        device.deviceID = deviceID;
        device.enabled = createBoolParameter (!bypass);
        device.enabled.name = "On/Off";
        device.loaded = Boolean.valueOf (!offline);

        device.state = new FileReference ();
        final String filename = UUID.randomUUID ().toString () + fileEnding;
        device.state.external = Boolean.FALSE;
        device.state.path = "plugins/" + filename;

        try
        {
            final File tempFile = File.createTempFile ("dawproject-", "-converter");
            tempFile.deleteOnExit ();

            try (final FileOutputStream out = new FileOutputStream (tempFile))
            {
                final DeviceChunkHandler handler = device instanceof ClapPlugin ? new ClapChunkHandler (device.deviceID) : new VstChunkHandler (isVST2, device.deviceID);
                handler.chunkToFile (chunk, out);
                mediaFilesMap.put (device.state.path, tempFile);
            }
        }
        catch (final IOException | RuntimeException _)
        {
            // Corrupted states can cause all kinds of exceptions
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CONVERT_PLUGIN_STATE", device.deviceName);
        }

        return device;
    }


    /**
     * Add the media item clips to the track structure.
     *
     * @param mediaFilesMap Map to collect media files
     * @param trackLanes The lanes of the track to add the media item clips
     * @param trackChunk The track chunk
     * @param sourcePath The path of the source project file
     * @param beatsAndTime The beats and/or time conversion information
     * @return The type of converted clips
     * @throws ParseException Could not parse the track info
     */
    private Set<ContentType> convertClips (final Map<String, File> mediaFilesMap, final Lanes trackLanes, final Chunk trackChunk, final File sourcePath, final BeatsAndTime beatsAndTime) throws ParseException
    {
        final Set<ContentType> contentTypes = new HashSet<> ();

        final Clips clips = new Clips ();
        trackLanes.lanes.add (clips);
        TimeUtils.setTimeUnit (clips, true);

        for (final Node node: trackChunk.getChildNodes ())
        {
            final String chunkName = node.getName ();
            if (!ReaperTags.CHUNK_ITEM.equals (chunkName))
                continue;

            if (node instanceof final Chunk itemChunk)
            {
                final Clip clip = this.convertClip (mediaFilesMap, itemChunk, sourcePath, beatsAndTime, contentTypes, () -> this.settingsConfiguration.doNotCompressAudioFiles ());
                if (clip != null)
                    clips.clips.add (clip);
            }
        }

        return contentTypes;
    }


    private static Lanes createTrackLanes (final Project project, final Track track, final FolderStructure folderStructure)
    {
        final Lanes trackLanes = new Lanes ();
        trackLanes.track = track;
        project.arrangement.lanes.lanes.add (trackLanes);
        folderStructure.trackLanesMap.put (track, trackLanes);
        return trackLanes;
    }


    /**
     * Parse one item clip.
     *
     * @param mediaFilesMap Map to collect media files
     * @param itemChunk The item chunk to parse
     * @param sourcePath The path of the source project file
     * @param beatsAndTime The beats and/or time conversion information
     * @param contentTypes The content types of the clips
     * @param noCompression Whether to leave media files external
     * @return The clip
     * @throws ParseException Could not parse a clip
     */
    private Clip convertClip (final Map<String, File> mediaFilesMap, final Chunk itemChunk, final File sourcePath, final BeatsAndTime beatsAndTime, final Set<ContentType> contentTypes, final BooleanSupplier noCompression) throws ParseException
    {
        final Clip clip = new Clip ();

        final boolean destinationIsBeatsBackup = beatsAndTime.destinationIsBeats;
        beatsAndTime.destinationIsBeats = true;

        try
        {
            final double clipPosition = getDoubleParam (itemChunk.getChildNode (ReaperTags.ITEM_POSITION), 0);
            final double clipDuration = getDoubleParam (itemChunk.getChildNode (ReaperTags.ITEM_LENGTH), 1);

            final boolean clipMute = getDoubleParam (itemChunk.getChildNode (ReaperTags.ITEM_MUTE), 0) > 0;
            if (clipMute)
                clip.enable = Boolean.FALSE;

            final Chunk takeChunk = getActiveTake (itemChunk);
            clip.name = getParam (takeChunk.getChildNode (ReaperTags.ITEM_NAME), null);
            // COLOR 16777471 R - the color of the item, only set if the custom color flag is
            // present
            final int color = getIntParam (itemChunk.getChildNode (ReaperTags.ITEM_COLOR), -1);
            if (hasCustomColor (color))
                clip.color = toHexColor (color);
            clip.time = handleTime (beatsAndTime, clipPosition, false);
            clip.contentTimeUnit = beatsAndTime.destinationIsBeats ? TimeUnit.BEATS : TimeUnit.SECONDS;
            clip.duration = Double.valueOf (handleDuration (beatsAndTime, clipPosition, clipDuration));

            final Optional<Node> notesParameter = itemChunk.getChildNode (ReaperTags.ITEM_NOTES);
            if (notesParameter.isPresent () && notesParameter.get () instanceof final Chunk notesChunk)
                clip.comment = readNotes (notesChunk);

            // FADEIN 1 0 0 1 0 0 0 - 2nd parameter is fade-in time in seconds
            final double [] fadeInParams = getDoubleParams (itemChunk.getChildNode (ReaperTags.ITEM_FADEIN), 0);
            if (fadeInParams.length > 1 && fadeInParams[1] > 0)
                clip.fadeInTime = Double.valueOf (handleDuration (beatsAndTime, clipPosition, fadeInParams[1]));

            // FADEOUT 1 0 0 1 0 0 0 - 2nd parameter is fade-out time in seconds
            final double [] fadeOutParams = getDoubleParams (itemChunk.getChildNode (ReaperTags.ITEM_FADEOUT), 0);
            if (fadeOutParams.length > 1 && fadeOutParams[1] > 0)
                clip.fadeOutTime = Double.valueOf (handleDuration (beatsAndTime, clipPosition + clipDuration - fadeOutParams[1], fadeOutParams[1]));

            final Optional<Node> source = takeChunk.getChildNode (ReaperTags.CHUNK_ITEM_SOURCE);
            if (source.isPresent ())
            {
                final Node sourceNode = source.get ();
                if (sourceNode instanceof final Chunk sourceChunk)
                {
                    final List<String> parameters = sourceChunk.getParameters ();
                    if (parameters.isEmpty ())
                        return null;

                    // PLAYRATE 1.5 1 0 -1 - 2nd parameter is 1 if the pitch is preserved
                    final double [] playRateParams = getDoubleParams (takeChunk.getChildNode (ReaperTags.ITEM_PLAYRATE), 0);
                    double playRate = playRateParams.length > 0 && playRateParams[0] > 0 ? playRateParams[0] : 1;
                    if (Math.abs (playRate - 1) < PLAY_RATE_TOLERANCE)
                        playRate = 1;
                    final boolean preservePitch = playRateParams.length < 2 || playRateParams[1] != 0;

                    // The offset is in the time of the source, which is not affected by the play
                    // rate
                    final double sourceOffset = getDoubleParam (takeChunk.getChildNode (ReaperTags.ITEM_SAMPLE_OFFSET), 0);

                    final Clip internalClip = new Clip ();
                    double offset = handleDuration (beatsAndTime, clipPosition, sourceOffset / playRate);
                    internalClip.time = 0;
                    internalClip.playStart = Double.valueOf (offset);
                    internalClip.contentTimeUnit = clip.contentTimeUnit;
                    internalClip.duration = clip.duration;

                    final String clipType = parameters.get (0);
                    double loopLength = 0;
                    final Map<ExpressionType, List<RealPoint>> envelopes = new EnumMap<> (ExpressionType.class);
                    switch (clipType)
                    {
                        case "MIDI":
                            final Lanes lanes = new Lanes ();
                            internalClip.content = lanes;
                            final int transpose = playRateParams.length > 2 ? (int) Math.round (playRateParams[2]) : 0;
                            loopLength = this.convertMIDI (sourceChunk, lanes, beatsAndTime, playRate, getItemLevel (itemChunk, takeChunk).volume, transpose);
                            contentTypes.add (ContentType.NOTES);
                            break;

                        case "WAVE", "FLAC", "MP3", "VORBIS", ReaperTags.SOURCE_TYPE_VIDEO:
                            final Audio audio = this.convertAudio (mediaFilesMap, sourceChunk, sourcePath, ReaperTags.SOURCE_TYPE_VIDEO.equals (clipType), noCompression.getAsBoolean ());
                            if (audio == null)
                                return null;
                            // Unstretched audio cannot be transposed
                            final double pitch = playRateParams.length > 2 ? playRateParams[2] : 0;
                            final boolean isTransposed = Math.abs (pitch) >= LEVEL_TOLERANCE || getTakeEnvelope (takeChunk, ReaperTags.ITEM_PITCH_ENVELOPE).isPresent ();
                            final StretchedAudio stretchedAudio = this.convertStretchMarkers (takeChunk, audio, clipPosition, clipDuration, playRate, beatsAndTime);
                            if (stretchedAudio != null)
                            {
                                // The loop is ignored since the item does not exceed the audio file
                                audio.algorithm = preservePitch || playRate == 1 ? ALGORITHM_STRETCH : ReaperTags.ALGORITHM_REPITCH;
                                internalClip.content = stretchedAudio.warps;
                                offset = stretchedAudio.offset;
                                internalClip.playStart = Double.valueOf (offset);
                            }
                            else if (playRate == 1 && !isTransposed || clipDuration <= 0)
                            {
                                internalClip.content = audio;
                                loopLength = handleDuration (beatsAndTime, clipPosition, audio.duration);
                            }
                            else
                            {
                                // Since the audio is stretched to a number of beats, use the
                                // average tempo of the item for all values
                                final double factor = clip.duration.doubleValue () / clipDuration / playRate;
                                offset = sourceOffset * factor;
                                internalClip.playStart = Double.valueOf (offset);
                                loopLength = audio.duration * factor;

                                audio.algorithm = preservePitch || playRate == 1 ? ALGORITHM_STRETCH : ReaperTags.ALGORITHM_REPITCH;
                                // The length is not known if e.g. the audio file is missing
                                final double sourceLength = audio.duration > 0 ? audio.duration : sourceOffset + clipDuration * playRate;
                                internalClip.content = createWarps (audio, sourceLength, sourceLength * factor);
                            }

                            // The envelopes contain the static values as well
                            final ItemLevel itemLevel = getItemLevel (itemChunk, takeChunk);
                            final List<RealPoint> muteEnvelope = convertTakeEnvelope (takeChunk, ReaperTags.ITEM_MUTE_ENVELOPE, value -> value, playRate, clipPosition, beatsAndTime);
                            final List<RealPoint> volumeEnvelope = combineVolumeAndMute (convertTakeEnvelope (takeChunk, ReaperTags.ITEM_VOLUME_ENVELOPE, value -> value * itemLevel.volume, playRate, clipPosition, beatsAndTime), muteEnvelope, itemLevel.volume);
                            if (!volumeEnvelope.isEmpty ())
                                envelopes.put (ExpressionType.GAIN, volumeEnvelope);
                            // The panorama envelope is inverted: 1 is left
                            final List<RealPoint> panoramaEnvelope = convertTakeEnvelope (takeChunk, ReaperTags.ITEM_PANORAMA_ENVELOPE, value -> Math.clamp (itemLevel.panorama - value, -1, 1), playRate, clipPosition, beatsAndTime);
                            if (!panoramaEnvelope.isEmpty ())
                                envelopes.put (ExpressionType.PAN, panoramaEnvelope);
                            final List<RealPoint> pitchEnvelope = convertTakeEnvelope (takeChunk, ReaperTags.ITEM_PITCH_ENVELOPE, value -> pitch + value, playRate, clipPosition, beatsAndTime);
                            if (!pitchEnvelope.isEmpty ())
                                envelopes.put (ExpressionType.TRANSPOSE, pitchEnvelope);
                            final ItemLevel staticLevel = new ItemLevel (volumeEnvelope.isEmpty () ? itemLevel.volume : 1, panoramaEnvelope.isEmpty () ? itemLevel.panorama : 0, itemLevel.isPhaseInverted);
                            internalClip.content = addItemExpressions (internalClip.content, staticLevel, isTransposed && pitchEnvelope.isEmpty () ? pitch : 0);
                            contentTypes.add (ContentType.AUDIO);
                            break;

                        default:
                            // Not supported
                            this.notifier.logError ("IDS_NOTIFY_CLIPTYPE_NOT_SUPPORTED", clipType);
                            return null;
                    }

                    final boolean isLooped = getIntParam (itemChunk.getChildNode (ReaperTags.ITEM_LOOP), 0) > 0;
                    if (!envelopes.isEmpty ())
                    {
                        final Clips passes = new Clips ();
                        clip.content = passes;
                        passes.clips.addAll (createEnvelopePasses (internalClip, envelopes, offset, isLooped ? loopLength : 0));
                        return clip;
                    }

                    // The length is not known if e.g. the audio file is missing
                    if (isLooped && loopLength > 0)
                    {
                        clip.loopStart = Double.valueOf (0);
                        clip.loopEnd = Double.valueOf (loopLength);
                        internalClip.duration = clip.loopEnd;

                        // The offset is the start position in the loop, the looped content must
                        // always be complete
                        clip.playStart = Double.valueOf ((offset % loopLength + loopLength) % loopLength);
                        internalClip.playStart = Double.valueOf (0);
                    }

                    final Clips clips = new Clips ();
                    clip.content = clips;
                    clips.clips.add (internalClip);
                    return clip;
                }
            }

            return null;
        }
        finally
        {
            beatsAndTime.destinationIsBeats = destinationIsBeatsBackup;
        }
    }


    /**
     * Convert an envelope of a take. The positions are in the time of the audio file, which means
     * that they are affected by the play rate.
     *
     * @param takeChunk The take chunk
     * @param envelopeName The name of the envelope
     * @param valueConverter Combines the value of a point with the static value of the item
     * @param playRate The play rate
     * @param itemPosition The position of the item in seconds
     * @param beatsAndTime The beats and/or time conversion information
     * @return The points with their position in beats relative to the start of the item, empty if
     *         there is no active envelope
     */
    private static List<RealPoint> convertTakeEnvelope (final Chunk takeChunk, final String envelopeName, final DoubleUnaryOperator valueConverter, final double playRate, final double itemPosition, final BeatsAndTime beatsAndTime)
    {
        final Optional<Chunk> envelopeChunk = getTakeEnvelope (takeChunk, envelopeName);
        if (envelopeChunk.isEmpty ())
            return Collections.emptyList ();

        final List<RealPoint> points = new ArrayList<> ();
        for (final EnvelopePoint envelopePoint: readEnvelopePoints (envelopeChunk.get (), !ReaperTags.ITEM_MUTE_ENVELOPE.equals (envelopeName), itemPosition, playRate, beatsAndTime.tempoEnvelope))
            points.add (createRealPoint (handleDuration (beatsAndTime, itemPosition, envelopePoint.time / playRate), valueConverter.applyAsDouble (envelopePoint.value), envelopePoint.isLinear));
        removeHiddenPoints (points);
        return points;
    }


    /**
     * There is no mute expression in a DAWproject. Therefore, set the volume to 0 where the take is
     * muted.
     *
     * @param volumeEnvelope The points of the volume envelope, might be empty
     * @param muteEnvelope The points of the mute envelope, 1 is not muted, might be empty
     * @param volume The volume to use if there is no volume envelope
     * @return The combined envelope
     */
    private static List<RealPoint> combineVolumeAndMute (final List<RealPoint> volumeEnvelope, final List<RealPoint> muteEnvelope, final double volume)
    {
        if (muteEnvelope.isEmpty ())
            return volumeEnvelope;

        final List<RealPoint> volumePoints = volumeEnvelope.isEmpty () ? Collections.singletonList (createRealPoint (0, volume, false)) : volumeEnvelope;
        final List<Point> points = new ArrayList<> ();
        for (int i = 0; i < muteEnvelope.size (); i++)
        {
            // The value of the first point is also valid before it
            final double start = i == 0 ? 0 : Math.max (0, muteEnvelope.get (i).time.doubleValue ());
            final double end = i + 1 < muteEnvelope.size () ? muteEnvelope.get (i + 1).time.doubleValue () : Double.POSITIVE_INFINITY;
            if (end <= start)
                continue;
            if (muteEnvelope.get (i).value.doubleValue () < 0.5)
                points.add (createRealPoint (start, 0, false));
            else
            {
                addEnvelopeRange (points, volumePoints, start, end, 0, true);
                // The volume is constant after the last point, there must be no ramp to the next
                // one
                final RealPoint lastPoint = (RealPoint) points.get (points.size () - 1);
                if (lastPoint.time.doubleValue () < end)
                    lastPoint.interpolation = Interpolation.HOLD;
            }
        }

        final List<RealPoint> result = new ArrayList<> ();
        for (final Point point: points)
            result.add ((RealPoint) point);
        return result;
    }


    /**
     * Get an active envelope of a take.
     *
     * @param takeChunk The take chunk
     * @param envelopeName The name of the envelope
     * @return The envelope, empty if there is none or if it is not active
     */
    private static Optional<Chunk> getTakeEnvelope (final Chunk takeChunk, final String envelopeName)
    {
        for (final Node node: takeChunk.getChildNodes ())
        {
            // The envelopes of the other takes follow
            if (ReaperTags.ITEM_TAKE.equals (node.getName ()))
                break;
            if (envelopeName.equals (node.getName ()) && node instanceof final Chunk envelopeChunk && isActive (envelopeChunk))
                return Optional.of (envelopeChunk);
        }
        return Optional.empty ();
    }


    /**
     * Read the points of an envelope. DAWproject supports only linear and hold, therefore each
     * curve is replaced with several linear segments. Since the positions are converted to beats,
     * points are added where the tempo changes, otherwise the values between 2 points would differ.
     *
     * @param envelopeChunk The envelope chunk
     * @param isContinuous True if there are values between 2 points, false if the values are only
     *            on or off
     * @param startPosition The position of the envelope in seconds
     * @param playRate The play rate which affects the times of the points
     * @param tempoMap The tempo map
     * @return The points with their time and value as they are stored in the envelope
     */
    private static List<EnvelopePoint> readEnvelopePoints (final Chunk envelopeChunk, final boolean isContinuous, final double startPosition, final double playRate, final List<TempoChange> tempoMap)
    {
        final int defaultShape = getIntParam (envelopeChunk.getChildNode (ReaperTags.ENVELOPE_DEFAULT_SHAPE), 0);
        // The curves of volume envelopes follow the scaling of the fader
        final boolean isFader = getIntParam (envelopeChunk.getChildNode (ReaperTags.ENVELOPE_VOLUME_TYPE), 0) == 1;

        final List<EnvelopePoint> points = new ArrayList<> ();
        final List<Node> pointNodes = envelopeChunk.getChildNodes (ReaperTags.ENVELOPE_POINT);
        for (int i = 0; i < pointNodes.size (); i++)
        {
            // PT 3 0.5 5 0 0 0 -0.7 - time, value, shape, signature, selected, unknown, tension
            final Node pointNode = pointNodes.get (i);
            final double time = getDoubleParam (pointNode, 0, 0);
            final double value = getDoubleParam (pointNode, 1, 0);
            int shape = getIntParam (pointNode, 2, defaultShape);
            if (shape == -1)
                shape = defaultShape;
            points.add (new EnvelopePoint (time, value, shape != EnvelopeShape.SQUARE));

            if (!isContinuous || !EnvelopeShape.isCurve (shape) || i + 1 == pointNodes.size ())
                continue;

            final double length = getDoubleParam (pointNodes.get (i + 1), 0, 0) - time;
            final double nextValue = getDoubleParam (pointNodes.get (i + 1), 1, 0);
            final int segments = (int) Math.min (MAXIMUM_CURVE_SEGMENTS, length / MINIMUM_CURVE_SEGMENT);
            if (value == nextValue)
                continue;

            final double tension = getDoubleParam (pointNode, 6, 0);
            final double start = isFader ? Conversions.volumeToFader (value) : value;
            final double end = isFader ? Conversions.volumeToFader (nextValue) : nextValue;
            for (int step = 1; step < segments; step++)
            {
                final double [] position = EnvelopeShape.calculate (shape, tension, step / (double) segments);
                final double curveValue = start + position[1] * (end - start);
                points.add (new EnvelopePoint (time + position[0] * length, isFader ? Conversions.faderToVolume (curveValue) : curveValue, true));
            }
        }
        return isContinuous ? addTempoChangePoints (points, isFader, startPosition, playRate, tempoMap) : points;
    }


    /**
     * Get the converter for the values of automation items, which are always in the range of
     * [0..1].
     *
     * @param envelopeChunk The envelope of a track or send
     * @return The converter to the values of the envelope, null if it is not known
     */
    private static DoubleUnaryOperator getItemValueConverter (final Chunk envelopeChunk)
    {
        switch (envelopeChunk.getName ())
        {
            case ReaperTags.TRACK_MUTE_ENVELOPE, ReaperTags.TRACK_AUX_MUTE_ENVELOPE:
                return value -> value;

            case ReaperTags.TRACK_PANORAMA_ENVELOPE, ReaperTags.MASTER_PANORAMA_ENVELOPE, ReaperTags.TRACK_AUX_PAN_ENVELOPE:
                return value -> 2 * value - 1;

            default:
                // The position of the fader, the maximum of the envelope is +6dB
                if (getIntParam (envelopeChunk.getChildNode (ReaperTags.ENVELOPE_VOLUME_TYPE), 0) == 1)
                    return value -> Conversions.faderToVolume (value * MAXIMUM_ENVELOPE_FADER);
                return null;
        }
    }


    /**
     * Replace the parts of an envelope which are covered by automation items with the content of
     * the items.
     *
     * @param points The points of the envelope, the positions are in seconds
     * @param envelopeChunk The envelope chunk
     * @param isContinuous True if there are values between 2 points, false if the values are only
     *            on or off
     * @param valueConverter Converts the values of the items from [0..1] to the values of the
     *            envelope, might be null if this is not possible
     * @param trackLabel The name of the track for the log messages
     * @param folderStructure The folder structure
     * @param tempoMap The tempo map
     * @return The points including the ones of the automation items
     */
    private List<EnvelopePoint> insertAutomationItems (final List<EnvelopePoint> points, final Chunk envelopeChunk, final boolean isContinuous, final DoubleUnaryOperator valueConverter, final String trackLabel, final FolderStructure folderStructure, final List<TempoChange> tempoMap)
    {
        final List<Node> itemNodes = new ArrayList<> (envelopeChunk.getChildNodes (ReaperTags.ENVELOPE_POOLED_INSTANCE));
        if (itemNodes.isEmpty ())
            return points;
        itemNodes.sort (Comparator.comparingDouble (node -> getDoubleParam (node, 1, 0)));

        final boolean isFader = getIntParam (envelopeChunk.getChildNode (ReaperTags.ENVELOPE_VOLUME_TYPE), 0) == 1;
        final List<RealPoint> envelope = new ArrayList<> ();
        for (final EnvelopePoint point: points)
            envelope.add (createRealPoint (point.time, point.value, point.isLinear));
        // The value is constant after the last point, there must be no ramp to the next item
        if (!envelope.isEmpty ())
            envelope.get (envelope.size () - 1).interpolation = Interpolation.HOLD;

        final List<Point> result = new ArrayList<> ();
        double position = 0;
        int lostItems = 0;
        for (int i = 0; i < itemNodes.size (); i++)
        {
            // POOLEDENVINST 1 16 2 0 2 0 0.5 1 1 - ID, position, length, offset, play rate,
            // selected,
            // baseline, amplitude, loop
            final Node itemNode = itemNodes.get (i);
            final double start = Math.max (position, getDoubleParam (itemNode, 1, 0));
            double end = getDoubleParam (itemNode, 1, 0) + getDoubleParam (itemNode, 2, 0);
            if (i + 1 < itemNodes.size ())
                end = Math.min (end, getDoubleParam (itemNodes.get (i + 1), 1, 0));
            if (end - start < SAME_POSITION)
                continue;

            final Chunk pooledEnvelope = folderStructure.pooledEnvelopes.get (getParam (itemNode, 0, ""));
            final List<RealPoint> itemPoints = valueConverter == null || pooledEnvelope == null ? Collections.emptyList () : readAutomationItem (itemNode, pooledEnvelope, start, end, tempoMap);
            if (valueConverter == null || itemPoints.isEmpty ())
            {
                lostItems++;
                continue;
            }

            if (!envelope.isEmpty () && start > position)
                addEnvelopeRange (result, envelope, position, start, 0, isFader);
            for (final RealPoint itemPoint: itemPoints)
                itemPoint.value = Double.valueOf (valueConverter.applyAsDouble (itemPoint.value.doubleValue ()));
            result.addAll (itemPoints);
            position = end;
        }
        if (!envelope.isEmpty ())
            addEnvelopeRange (result, envelope, position, Double.POSITIVE_INFINITY, 0, isFader);

        if (lostItems > 0)
            this.notifier.logError ("IDS_NOTIFY_AUTOMATION_ITEMS_NOT_CONVERTED", trackLabel, ENVELOPE_NAMES.getOrDefault (envelopeChunk.getName (), getParam (envelopeChunk, 4, envelopeChunk.getName ())), Integer.toString (lostItems));

        final List<EnvelopePoint> envelopePoints = new ArrayList<> ();
        for (final Point point: result)
        {
            final RealPoint realPoint = (RealPoint) point;
            envelopePoints.add (new EnvelopePoint (realPoint.time.doubleValue (), realPoint.value.doubleValue (), realPoint.interpolation == Interpolation.LINEAR));
        }
        return isContinuous ? addTempoChangePoints (envelopePoints, isFader, 0, 1, tempoMap) : envelopePoints;
    }


    /**
     * Read the points of an automation item including all repetitions.
     *
     * @param itemNode The node of the automation item
     * @param pooledEnvelope The content of the item, several items can share it
     * @param start The start of the visible part of the item in seconds
     * @param end The end of the visible part of the item in seconds
     * @param tempoMap The tempo map
     * @return The points, the positions are in seconds and the values in the range of [0..1]. Empty
     *         if the item cannot be converted
     */
    private static List<RealPoint> readAutomationItem (final Node itemNode, final Chunk pooledEnvelope, final double start, final double end, final List<TempoChange> tempoMap)
    {
        final double itemStart = getDoubleParam (itemNode, 1, 0);
        final double offset = getDoubleParam (itemNode, 3, 0);
        final double playRate = getDoubleParam (itemNode, 4, 1);
        final double baseline = getDoubleParam (itemNode, 6, 0.5);
        final double amplitude = getDoubleParam (itemNode, 7, 1);
        final boolean isLooped = getIntParam (itemNode, 8, 1) > 0;
        final double sourceLength = getDoubleParam (pooledEnvelope.getChildNode (ReaperTags.POOLED_ENVELOPE_LENGTH), 0);
        // The built-in oscillator is not supported
        final boolean isLFO = getIntParam (pooledEnvelope.getChildNode (ReaperTags.POOLED_ENVELOPE_LFO), 0) != 0;
        final List<Node> pointNodes = pooledEnvelope.getChildNodes (ReaperTags.POOLED_ENVELOPE_POINT);
        if (isLFO || playRate <= 0 || sourceLength <= SAME_POSITION || pointNodes.isEmpty ())
            return Collections.emptyList ();

        // The positions in the content are in quarter notes
        final double itemStartInBeats = TempoConverter.secondsToBeats (itemStart, tempoMap);
        final double sourceOffset = TempoConverter.secondsToBeats (itemStart + offset, tempoMap) - itemStartInBeats;
        final double sourceStart = sourceOffset + (TempoConverter.secondsToBeats (start, tempoMap) - itemStartInBeats) * playRate;
        final double sourceEnd = sourceOffset + (TempoConverter.secondsToBeats (end, tempoMap) - itemStartInBeats) * playRate;

        final List<Point> points = new ArrayList<> ();
        double position = sourceStart;
        double passStart = start;
        while (position < sourceEnd - SAME_POSITION)
        {
            final double contentStart = isLooped ? Math.floor ((position + SAME_POSITION) / sourceLength) * sourceLength : 0;
            position = isLooped ? Math.min (contentStart + sourceLength, sourceEnd) : sourceEnd;
            final double passEnd = position < sourceEnd ? TempoConverter.beatsToSeconds (itemStartInBeats + (position - sourceOffset) / playRate, tempoMap) : end;
            final List<RealPoint> passPoints = readPooledPoints (pointNodes, baseline, amplitude, itemStartInBeats + (contentStart - sourceOffset) / playRate, playRate, tempoMap);
            addEnvelopeRange (points, passPoints, passStart, passEnd, 0, false);
            passStart = passEnd;
        }

        final List<RealPoint> result = new ArrayList<> ();
        for (final Point point: points)
            result.add ((RealPoint) point);
        return result;
    }


    /**
     * Read the points of the content of an automation item. The curves between the points are
     * relative to the time and not to the beats.
     *
     * @param pointNodes The nodes of the points
     * @param baseline The baseline of the item, 0.5 is neutral
     * @param amplitude The amplitude of the item
     * @param startInBeats The position of the start of the content in beats
     * @param playRate The play rate of the item
     * @param tempoMap The tempo map
     * @return The points, the positions are in seconds and the values in the range of [0..1]
     */
    private static List<RealPoint> readPooledPoints (final List<Node> pointNodes, final double baseline, final double amplitude, final double startInBeats, final double playRate, final List<TempoChange> tempoMap)
    {
        final List<RealPoint> points = new ArrayList<> ();
        for (int i = 0; i < pointNodes.size (); i++)
        {
            // PPT 5 0 5 -0.4 0 - position, value, shape, tension
            final Node pointNode = pointNodes.get (i);
            final double time = getPooledPointTime (pointNode, startInBeats, playRate, tempoMap);
            final double value = getPooledPointValue (pointNode, baseline, amplitude);
            final int shape = getIntParam (pointNode, 2, EnvelopeShape.LINEAR);
            final boolean isLast = i + 1 == pointNodes.size ();
            points.add (createRealPoint (time, value, shape != EnvelopeShape.SQUARE && !isLast));
            if (isLast || !EnvelopeShape.isCurve (shape))
                continue;

            final double length = getPooledPointTime (pointNodes.get (i + 1), startInBeats, playRate, tempoMap) - time;
            final double nextValue = getPooledPointValue (pointNodes.get (i + 1), baseline, amplitude);
            if (value == nextValue)
                continue;

            final int segments = (int) Math.min (MAXIMUM_CURVE_SEGMENTS, length / MINIMUM_CURVE_SEGMENT);
            final double tension = getDoubleParam (pointNode, 3, 0);
            for (int step = 1; step < segments; step++)
            {
                final double [] position = EnvelopeShape.calculate (shape, tension, step / (double) segments);
                points.add (createRealPoint (time + position[0] * length, value + position[1] * (nextValue - value), true));
            }
        }
        return points;
    }


    private static double getPooledPointTime (final Node pointNode, final double startInBeats, final double playRate, final List<TempoChange> tempoMap)
    {
        final double beats = startInBeats + getDoubleParam (pointNode, 0, 0) / playRate;
        // The content can start before the start of the project
        return beats < 0 ? TempoConverter.beatsToSeconds (beats, tempoMap.get (0).getTempo ()) : TempoConverter.beatsToSeconds (beats, tempoMap);
    }


    private static double getPooledPointValue (final Node pointNode, final double baseline, final double amplitude)
    {
        return Math.clamp (baseline + amplitude * (getDoubleParam (pointNode, 1, 0) - 0.5), 0, 1);
    }


    private static List<EnvelopePoint> addTempoChangePoints (final List<EnvelopePoint> points, final boolean isFader, final double startPosition, final double playRate, final List<TempoChange> tempoMap)
    {
        if (tempoMap.size () < 2)
            return points;

        final List<EnvelopePoint> result = new ArrayList<> ();
        for (int i = 0; i < points.size (); i++)
        {
            final EnvelopePoint point = points.get (i);
            result.add (point);
            if (!point.isLinear || i + 1 == points.size () || points.get (i + 1).value == point.value)
                continue;

            final EnvelopePoint next = points.get (i + 1);
            for (final Double position: TempoConverter.getTempoChangePositions (startPosition + point.time / playRate, startPosition + next.time / playRate, tempoMap))
            {
                final double time = (position.doubleValue () - startPosition) * playRate;
                result.add (new EnvelopePoint (time, Conversions.interpolate (point.value, next.value, (time - point.time) / (next.time - point.time), isFader), true));
            }
        }
        return result;
    }


    private static RealPoint createRealPoint (final double time, final double value, final boolean isLinear)
    {
        final RealPoint point = new RealPoint ();
        point.time = Double.valueOf (time);
        point.value = Double.valueOf (value);
        point.interpolation = isLinear ? Interpolation.LINEAR : Interpolation.HOLD;
        return point;
    }


    /**
     * The envelopes of a take are not looped but an expression belongs to the content of a clip and
     * is therefore repeated with it. Because of that create a clip for each pass of the loop.
     *
     * @param sourceClip The clip which contains the audio
     * @param envelopes The points of the envelopes, relative to the start of the item
     * @param offset The position in the content at which the item starts
     * @param loopLength The length of the loop, 0 if it is not looped
     * @return The clips
     */
    private static List<Clip> createEnvelopePasses (final Clip sourceClip, final Map<ExpressionType, List<RealPoint>> envelopes, final double offset, final double loopLength)
    {
        final List<Clip> passes = new ArrayList<> ();
        final boolean isLooped = loopLength > SAME_POSITION;
        final double itemLength = sourceClip.duration.doubleValue ();
        double contentStart = isLooped ? (offset % loopLength + loopLength) % loopLength : offset;
        double position = 0;
        while (position < itemLength - SAME_POSITION)
        {
            final double remaining = itemLength - position;
            final double length = isLooped ? Math.min (loopLength - contentStart, remaining) : remaining;

            final Lanes lanes = new Lanes ();
            for (final Timeline timeline: sourceClip.content instanceof final Lanes sourceLanes ? sourceLanes.lanes : Collections.singletonList (sourceClip.content))
                lanes.lanes.add (passes.isEmpty () ? timeline : copyTimeline (timeline));
            for (final Map.Entry<ExpressionType, List<RealPoint>> envelope: envelopes.entrySet ())
            {
                final Points points = new Points ();
                points.unit = envelope.getKey () == ExpressionType.TRANSPOSE ? Unit.SEMITONES : Unit.LINEAR;
                points.target.expression = envelope.getKey ();
                addEnvelopeRange (points.points, envelope.getValue (), position, position + length, contentStart - position, envelope.getKey () == ExpressionType.GAIN);
                harmonizeInterpolation (points.points);
                lanes.lanes.add (points);
            }

            final Clip pass = new Clip ();
            pass.time = position;
            pass.duration = Double.valueOf (length);
            pass.contentTimeUnit = sourceClip.contentTimeUnit;
            pass.playStart = Double.valueOf (contentStart);
            pass.content = lanes;
            passes.add (pass);

            position += length;
            contentStart = 0;
        }
        return passes;
    }


    /**
     * Add the part of an envelope which is in the given range.
     *
     * @param result Where to add the points
     * @param envelope The envelope
     * @param start The start of the range
     * @param end The end of the range
     * @param shift The value to add to the positions
     * @param isVolume True if the values are volumes
     */
    private static void addEnvelopeRange (final List<Point> result, final List<RealPoint> envelope, final double start, final double end, final double shift, final boolean isVolume)
    {
        // The value of the first point is also valid before it
        final RealPoint previous = envelope.get (0);
        if (previous.time.doubleValue () > start)
            result.add (createRealPoint (start + shift, previous.value.doubleValue (), false));

        for (int i = 0; i < envelope.size (); i++)
        {
            final RealPoint point = envelope.get (i);
            final double time = point.time.doubleValue ();
            final double nextTime = i + 1 < envelope.size () ? envelope.get (i + 1).time.doubleValue () : Double.POSITIVE_INFINITY;
            if (nextTime <= start || time >= end)
                continue;

            final boolean isLinear = point.interpolation == Interpolation.LINEAR;
            final RealPoint next = i + 1 < envelope.size () ? envelope.get (i + 1) : point;
            result.add (createRealPoint (Math.max (time, start) + shift, interpolate (point, next, start, isVolume), isLinear));
            if (isLinear && nextTime >= end && next != point)
                result.add (createRealPoint (end + shift, interpolate (point, next, end, isVolume), true));
        }
    }


    private static double interpolate (final RealPoint point, final RealPoint next, final double position, final boolean isVolume)
    {
        final double time = point.time.doubleValue ();
        final double length = next.time.doubleValue () - time;
        final double value = point.value.doubleValue ();
        if (point.interpolation != Interpolation.LINEAR || position <= time || length <= 0)
            return value;
        return Conversions.interpolate (value, next.value.doubleValue (), Math.min (1, (position - time) / length), isVolume);
    }


    /**
     * Create a copy of a part of the content of an audio clip. The same object must not be used
     * several times in a project since the IDs need to be unique.
     *
     * @param timeline The audio, warps or expression to copy
     * @return The copy
     */
    private static Timeline copyTimeline (final Timeline timeline)
    {
        switch (timeline)
        {
            case final Audio audio:
                final Audio audioCopy = new Audio ();
                audioCopy.timeUnit = audio.timeUnit;
                audioCopy.file = new FileReference ();
                audioCopy.file.path = audio.file.path;
                audioCopy.file.external = audio.file.external;
                audioCopy.algorithm = audio.algorithm;
                audioCopy.channels = audio.channels;
                audioCopy.sampleRate = audio.sampleRate;
                audioCopy.duration = audio.duration;
                return audioCopy;

            case final Warps warps:
                final Warp end = warps.events.get (1);
                return createWarps ((Audio) copyTimeline (warps.content), end.contentTime, end.time);

            case final Points points:
                final Points pointsCopy = new Points ();
                pointsCopy.unit = points.unit;
                pointsCopy.target.expression = points.target.expression;
                pointsCopy.points.addAll (points.points);
                return pointsCopy;

            default:
                return timeline;
        }
    }


    /**
     * Get the active take of an item. The data of the first take is stored directly in the item.
     * All others follow a TAKE node, the active one is marked with SEL.
     *
     * @param itemChunk The item chunk
     * @return The chunk with the data of the active take, the item itself if it is the first one
     */
    private static Chunk getActiveTake (final Chunk itemChunk)
    {
        Chunk activeTake = null;
        for (final Node node: itemChunk.getChildNodes ())
        {
            final boolean isTakeStart = ReaperTags.ITEM_TAKE.equals (node.getName ());
            if (activeTake != null)
            {
                if (isTakeStart)
                    break;
                activeTake.addChildNode (node);
            }
            else if (isTakeStart && node.getParameters ().contains ("SEL"))
                activeTake = new Chunk ();
        }
        return activeTake == null ? itemChunk : activeTake;
    }


    /**
     * Create a warp to stretch an audio file.
     *
     * @param audio The audio file
     * @param sourceLength The length of the audio file in seconds
     * @param stretchedLength The length of the stretched audio in beats
     * @return The warps which contain the audio file
     */
    private static Warps createWarps (final Audio audio, final double sourceLength, final double stretchedLength)
    {
        final Warps warps = new Warps ();
        warps.timeUnit = TimeUnit.BEATS;
        warps.contentTimeUnit = TimeUnit.SECONDS;
        warps.content = audio;
        warps.events.add (new Warp ());
        final Warp warpEnd = new Warp ();
        warpEnd.time = stretchedLength;
        warpEnd.contentTime = sourceLength;
        warps.events.add (warpEnd);
        return warps;
    }


    /**
     * Fill a MIDI clip.
     *
     * @param sourceChunk The source chunk which contains the clip data
     * @param lanes The lanes where to add the MIDI events
     * @param beatsAndTime The beats and/or time conversion information
     * @param playRate The play rate of the item
     * @param volume The volume of the item, which changes the velocity of the notes
     * @param transpose The pitch of the item in semitones
     * @return The end of the MIDI events
     * @throws ParseException Could not parse the notes
     */
    private double convertMIDI (final Chunk sourceChunk, final Lanes lanes, final BeatsAndTime beatsAndTime, final double playRate, final double volume, final int transpose) throws ParseException
    {
        final Notes notes = new Notes ();
        lanes.lanes.add (notes);

        final Map<ExpressionType, Map<Integer, Map<Integer, Points>>> envelopes = new EnumMap<> (ExpressionType.class);

        final int resolution = readTicksPerQuarterNote (sourceChunk);
        if (resolution == -1)
            return 0;
        // If the item is played faster there are more ticks in a quarter note
        final double ticksPerQuarterNote = resolution * playRate;

        // Handle all MIDI events
        final List<ReaperMidiEvent> noteStarts = new ArrayList<> ();
        int notesOutOfRange = 0;
        long currentPosition = 0;
        for (final Node childNode: sourceChunk.getChildNodes ())
        {
            final ReaperMidiEvent midiEvent = new ReaperMidiEvent (childNode);
            // Events which are not converted (e.g. muted ones) have an offset as well
            currentPosition += midiEvent.getOffset ();
            if (!midiEvent.isMidiEvent ())
                continue;

            midiEvent.setPosition (currentPosition);

            final int channel = midiEvent.getChannel ();
            final int code = midiEvent.getCode ();
            switch (code)
            {
                // Note start
                case 0x90:
                    noteStarts.add (midiEvent);
                    break;

                // Note end
                case 0x80:
                    final ReaperMidiEvent noteStart = findNoteStart (noteStarts, midiEvent);
                    if (noteStart == null)
                    {
                        this.notifier.logError ("IDS_NOTIFY_ERR_NO_END_NOTE", Integer.toString (midiEvent.getData1 ()), Integer.toString (midiEvent.getData2 ()));
                        continue;
                    }
                    noteStarts.remove (noteStart);

                    final int key = noteStart.getData1 () + transpose;
                    if (key < 0 || key > 127)
                    {
                        notesOutOfRange++;
                        break;
                    }

                    final Note note = new Note ();
                    note.channel = channel;

                    final double position = noteStart.getPosition () / ticksPerQuarterNote;
                    final double length = (midiEvent.getPosition () - noteStart.getPosition ()) / ticksPerQuarterNote;
                    note.time = Double.valueOf (handleMIDITime (beatsAndTime, position));
                    note.duration = Double.valueOf (handleMIDITime (beatsAndTime, length));
                    note.key = key;
                    // The volume of the item changes the velocity
                    note.velocity = Double.valueOf (Math.clamp (noteStart.getData2 () * volume, 1, 127) / 127.0);
                    note.releaseVelocity = Double.valueOf (midiEvent.getData2 () / 127.0);

                    notes.notes.add (note);
                    break;

                // Polyphonic Aftertouch
                case 0xA0:
                    final int pressureKey = midiEvent.getData1 () + transpose;
                    if (pressureKey < 0 || pressureKey > 127)
                        break;
                    final Points paPoints = getEnvelopes (envelopes, ExpressionType.POLY_PRESSURE, channel, pressureKey);
                    addPoint (paPoints, midiEvent, ticksPerQuarterNote, MidiBytes.TWO);
                    break;

                // CC
                case 0xB0:
                    // 'All notes off' is only used by Reaper to mark the end of the MIDI item
                    if (midiEvent.getData1 () == ALL_NOTES_OFF)
                        break;
                    final Points ccPoints = getEnvelopes (envelopes, ExpressionType.CHANNEL_CONTROLLER, channel, midiEvent.getData1 ());
                    addPoint (ccPoints, midiEvent, ticksPerQuarterNote, MidiBytes.TWO);
                    break;

                // Program Change
                case 0xC0:
                    final Points pcPoints = getEnvelopes (envelopes, ExpressionType.PROGRAM_CHANGE, channel, 0);
                    addPoint (pcPoints, midiEvent, ticksPerQuarterNote, MidiBytes.ONE);
                    break;

                // Channel Aftertouch
                case 0xD0:
                    final Points atPoints = getEnvelopes (envelopes, ExpressionType.CHANNEL_PRESSURE, channel, 0);
                    addPoint (atPoints, midiEvent, ticksPerQuarterNote, MidiBytes.ONE);
                    break;

                // Pitch Bend
                case 0xE0:
                    final Points pbPoints = getEnvelopes (envelopes, ExpressionType.PITCH_BEND, channel, 0);
                    addPoint (pbPoints, midiEvent, ticksPerQuarterNote, MidiBytes.BOTH);
                    break;

                default:
                    // Not used
                    break;
            }
        }

        if (!noteStarts.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_ERR_NOTES_WITHOUT_END", Integer.toString (noteStarts.size ()));
        if (notesOutOfRange > 0)
            this.notifier.logError ("IDS_NOTIFY_TRANSPOSED_NOTES_OUT_OF_RANGE", Integer.toString (notesOutOfRange));

        // Add all MIDI envelopes
        for (final Map<Integer, Map<Integer, Points>> expEnvelopes: envelopes.values ())
            for (final Map<Integer, Points> envelope: expEnvelopes.values ())
                lanes.lanes.addAll (envelope.values ());

        return handleMIDITime (beatsAndTime, currentPosition / ticksPerQuarterNote);
    }


    /**
     * Fill an audio clip.
     *
     * @param mediaFilesMap Map to collect media files
     * @param sourceChunk The audio source chunk
     * @param sourcePath The path of the source project file
     * @param isVideo True if the source is a video file, from which only the audio is used
     * @param noCompression Whether to leave the media file external
     * @return The created Audio clip object, null if the clip cannot be used
     */
    private Audio convertAudio (final Map<String, File> mediaFilesMap, final Chunk sourceChunk, final File sourcePath, final boolean isVideo, final boolean noCompression)
    {
        final Optional<Node> waveFileOptional = sourceChunk.getChildNode (ReaperTags.SOURCE_FILE);
        if (waveFileOptional.isEmpty ())
            return null;

        final Node waveFileNode = waveFileOptional.get ();
        final List<String> waveFileNodeParameters = waveFileNode.getParameters ();
        if (waveFileNodeParameters.isEmpty ())
            return null;

        final String filePathName = waveFileNodeParameters.get (0).replace ('\\', '/');
        final File filePath = new File (filePathName);
        final boolean isAbsolute = filePath.isAbsolute ();
        final String filename = isAbsolute ? filePath.getName () : filePathName;

        final File sourceFile = isAbsolute ? filePath : new File (sourcePath, filePathName);

        final Audio audio = new Audio ();
        audio.file = new FileReference ();
        // Different files can have the same name if they are in different folders
        audio.file.path = noCompression ? filePathName : UniqueName.create ("samples/" + filename, path -> mediaFilesMap.containsKey (path) && !mediaFilesMap.get (path).equals (sourceFile));
        if (noCompression)
            audio.file.external = Boolean.valueOf (noCompression);
        audio.algorithm = "raw";

        if (!sourceFile.exists ())
        {
            // Do not crash since the rest of the project file might still be useful
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", sourceFile.getAbsolutePath ());
            // Prevent that another file with the same name is used instead
            if (!noCompression)
                mediaFilesMap.put (audio.file.path, sourceFile);
        }
        else
        {
            if (isVideo)
            {
                if (!this.setVideoAttributes (filename, audio, sourceFile))
                    return null;
            }
            else
                this.setAudioAttributes (filename, audio, sourceFile);
            if (!noCompression)
                mediaFilesMap.put (audio.file.path, sourceFile);
        }

        return audio;
    }


    /**
     * Set the attributes of the audio track of a video file. Only MP4 and QuickTime files are
     * supported.
     *
     * @param filename The name of the file for logging
     * @param audio The audio element to fill
     * @param sourceFile The video file
     * @return True if the attributes were read, false if the video cannot be used
     */
    private boolean setVideoAttributes (final String filename, final Audio audio, final File sourceFile)
    {
        final Mp4AudioInfo info;
        try
        {
            info = Mp4AudioInfo.read (sourceFile);
        }
        catch (final IOException _)
        {
            this.notifier.logError ("IDS_NOTIFY_UNKNOWN_VIDEO_FORMAT", filename);
            return false;
        }

        if (info == null)
        {
            this.notifier.logError ("IDS_NOTIFY_VIDEO_WITHOUT_AUDIO", filename);
            return false;
        }

        audio.channels = info.getChannels ();
        audio.sampleRate = info.getSampleRate ();
        audio.duration = info.getDuration ();
        if (audio.duration == -1)
            this.notifier.logError ("IDS_NOTIFY_NO_AUDIO_FILE_LENGTH", filename);
        return true;
    }


    private void setAudioAttributes (final String filename, final Audio audio, final File sourceFile)
    {
        try
        {
            final AudioFileFormat audioFileFormat = AudioFileReaders.getAudioFileFormat (sourceFile);
            final AudioFormat format = audioFileFormat.getFormat ();
            audio.channels = format.getChannels ();
            audio.sampleRate = (int) format.getSampleRate ();
            audio.duration = getDuration (audioFileFormat);
            // The OGG library does not provide the length
            if (audio.duration == -1 && "ogg".equals (audioFileFormat.getType ().getExtension ()) && audio.sampleRate > 0)
            {
                final long samples = OggAudioInfo.readNumberOfSamples (sourceFile);
                if (samples >= 0)
                    audio.duration = samples / (double) audio.sampleRate;
            }
            if (audio.duration == -1)
                this.notifier.logError ("IDS_NOTIFY_NO_AUDIO_FILE_LENGTH", filename);
        }
        catch (final UnsupportedAudioFileException | IOException _)
        {
            // Do not crash since the rest of the project file might still be useful
            this.notifier.logError ("IDS_NOTIFY_UNKNOWN_AUDIO_FORMAT", sourceFile.getAbsolutePath ());
        }
    }


    /**
     * Get the resolution of the note times (ticks per quarter note)
     *
     * @param sourceChunk The source chunk from which to read the information
     * @return The resolution or -1 if it could not be read
     */
    private static int readTicksPerQuarterNote (final Chunk sourceChunk)
    {
        final Optional<Node> hasData = sourceChunk.getChildNode (ReaperTags.SOURCE_HASDATA);
        if (hasData.isEmpty ())
            return -1;

        final Node hasDataNode = hasData.get ();
        final List<String> hasDataParameters = hasDataNode.getParameters ();
        if (hasDataParameters.size () != 3 || !"1".equals (hasDataParameters.get (0)))
            return -1;

        final int ticksPerQuarterNote;
        try
        {
            ticksPerQuarterNote = Integer.parseInt (hasDataParameters.get (1));
        }
        catch (final NumberFormatException _)
        {
            return -1;
        }
        return ticksPerQuarterNote;
    }


    /**
     * Find the matching note start event for a note end event.
     *
     * @param noteStarts All note start events
     * @param midiEvent The note end event for which to find the start
     * @return The event or null if not found
     */
    private static ReaperMidiEvent findNoteStart (final List<ReaperMidiEvent> noteStarts, final ReaperMidiEvent midiEvent)
    {
        for (final ReaperMidiEvent event: noteStarts)
            if (event.getChannel () == midiEvent.getChannel () && event.getData1 () == midiEvent.getData1 ())
                return event;
        return null;
    }


    /**
     * Get the first parameter value of a node as a string.
     *
     * @param optionalNode The node from which to get the parameter value
     * @param defaultValue The value to return if there is no value present
     * @return The read value of the default value
     */
    private static String getParam (final Optional<Node> optionalNode, final String defaultValue)
    {
        return optionalNode.isEmpty () ? defaultValue : getParam (optionalNode.get (), 0, defaultValue);
    }


    /**
     * Get the first parameter value of a node as a string.
     *
     * @param node The node from which to get the parameter value
     * @param position The index of the parameter
     * @param defaultValue The value to return if there is no value present
     * @return The read value of the default value
     */
    private static String getParam (final Node node, final int position, final String defaultValue)
    {
        final List<String> parameters = node.getParameters ();
        return position < parameters.size () ? parameters.get (position) : defaultValue;
    }


    /**
     * Get the first parameter value of a node as an integer.
     *
     * @param optionalNode The node from which to get the parameter value
     * @param defaultValue The value to return if there is no value present
     * @return The read value of the default value
     */
    private static int getIntParam (final Optional<Node> optionalNode, final int defaultValue)
    {
        return optionalNode.isEmpty () ? defaultValue : getIntParam (optionalNode.get (), 0, defaultValue);
    }


    /**
     * Get all parameter values of a node as integers.
     *
     * @param optionalNode The node from which to get the parameter values
     * @param defaultValue The value to return if there is no value present
     * @return The read values of the default value
     */
    private static int [] getIntParams (final Optional<Node> optionalNode, final int defaultValue)
    {
        return optionalNode.isEmpty () ? new int [0] : getIntParams (optionalNode.get (), defaultValue);
    }


    /**
     * Get all parameter values of a node as integers.
     *
     * @param node The node from which to get the parameter values
     * @param defaultValue The value to return if there is no value present
     * @return The read values of the default value
     */
    private static int [] getIntParams (final Node node, final int defaultValue)
    {
        final List<String> parameters = node.getParameters ();
        final int size = parameters.size ();
        final int [] result = new int [size];
        for (int i = 0; i < size; i++)
            try
            {
                result[i] = Integer.parseInt (parameters.get (i));
            }
            catch (final NumberFormatException _)
            {
                result[i] = defaultValue;
            }
        return result;
    }


    /**
     * Get the parameter value at the given position of a node as an integer.
     *
     * @param node The node from which to get the parameter value
     * @param position The index of the parameter
     * @param defaultValue The value to return if there is no value present
     * @return The read value of the default value
     */
    private static int getIntParam (final Node node, final int position, final int defaultValue)
    {
        final List<String> parameters = node.getParameters ();
        if (position >= parameters.size ())
            return defaultValue;
        try
        {
            return Integer.parseInt (parameters.get (position));
        }
        catch (final NumberFormatException _)
        {
            return defaultValue;
        }
    }


    /**
     * Get the first parameter value of a node as a double.
     *
     * @param optionalNode The node from which to get the parameter value
     * @param defaultValue The value to return if there is no value present
     * @return The read value of the default value
     */
    private static double getDoubleParam (final Optional<Node> optionalNode, final double defaultValue)
    {
        return optionalNode.isEmpty () ? defaultValue : getDoubleParam (optionalNode.get (), 0, defaultValue);
    }


    /**
     * Get all parameter values of a node as doubles.
     *
     * @param optionalNode The node from which to get the parameter values
     * @param defaultValue The value to return if there is no value present
     * @return The read values of the default value
     */
    private static double [] getDoubleParams (final Optional<Node> optionalNode, final double defaultValue)
    {
        if (optionalNode.isEmpty ())
            return new double [0];

        final List<String> parameters = optionalNode.get ().getParameters ();
        final int size = parameters.size ();
        final double [] result = new double [size];
        for (int i = 0; i < size; i++)
            try
            {
                result[i] = Double.parseDouble (parameters.get (i));
            }
            catch (final NumberFormatException _)
            {
                result[i] = defaultValue;
            }
        return result;
    }


    /**
     * Get the parameter value at the given position of a node as a double.
     *
     * @param node The node from which to get the parameter value
     * @param position The index of the parameter
     * @param defaultValue The value to return if there is no value present
     * @return The read value of the default value
     */
    private static double getDoubleParam (final Node node, final int position, final double defaultValue)
    {
        final List<String> parameters = node.getParameters ();
        if (position >= parameters.size ())
            return defaultValue;
        try
        {
            return Double.parseDouble (parameters.get (position));
        }
        catch (final NumberFormatException _)
        {
            return defaultValue;
        }
    }


    /**
     * Reaper always stores a color value for tracks but it is only used if the custom color flag is
     * set.
     *
     * @param color The color value, negative if not present
     * @return True if a custom color is set
     */
    private static boolean hasCustomColor (final int color)
    {
        return color >= 0 && (color & CUSTOM_COLOR_FLAG) != 0;
    }


    /**
     * Format the ARGB color as a hex string.
     *
     * @param color The color to format
     * @return The formatted color
     */
    private static String toHexColor (final int color)
    {
        // Remove alpha
        final int c = 0xFFFFFF & color;
        return String.format ("#%02x%02x%02x", Integer.valueOf (c & 0xFF), Integer.valueOf (c >> 8 & 0xFF), Integer.valueOf (c >> 16 & 0xFF));
    }


    private static Points getEnvelopes (final Map<ExpressionType, Map<Integer, Map<Integer, Points>>> midiEnvelopes, final ExpressionType expType, final int channel, final int keyOrCC)
    {
        final Map<Integer, Map<Integer, Points>> envelopesMap = midiEnvelopes.computeIfAbsent (expType, _ -> new HashMap<> ());
        final Integer channelKey = Integer.valueOf (channel);
        final Map<Integer, Points> envelopes = envelopesMap.computeIfAbsent (channelKey, _ -> new HashMap<> ());
        return envelopes.computeIfAbsent (Integer.valueOf (keyOrCC), kcc -> createPoints (channelKey, expType, kcc));
    }


    private static Points createPoints (final Integer channel, final ExpressionType type, final Integer keyOrCC)
    {
        final Points points = new Points ();
        points.unit = Unit.NORMALIZED;
        points.target.channel = channel;
        points.target.expression = type;
        if (type == ExpressionType.CHANNEL_CONTROLLER)
            points.target.controller = keyOrCC;
        else if (type == ExpressionType.POLY_PRESSURE)
            points.target.key = keyOrCC;
        return points;
    }


    private static void addPoint (final Points points, final ReaperMidiEvent midiEvent, final double ticksPerQuarterNote, final MidiBytes midiBytes)
    {
        final RealPoint point = new RealPoint ();
        point.time = Double.valueOf (midiEvent.getPosition () / ticksPerQuarterNote);
        point.interpolation = Interpolation.HOLD;

        final double value;
        switch (midiBytes)
        {
            case ONE:
                value = midiEvent.getData1 () / 127.0;
                break;
            default:
            case TWO:
                value = midiEvent.getData2 () / 127.0;
                break;
            case BOTH:
                value = Conversions.pitchBendToNormalized (midiEvent.getData1 () + midiEvent.getData2 () * 128);
        }

        point.value = Double.valueOf (value);
        points.points.add (point);
    }


    /**
     * Get the duration of the audio file from the format object.
     *
     * @param audioFileFormat The audio format
     * @return The duration in seconds, -1 if not available
     */
    private static double getDuration (final AudioFileFormat audioFileFormat)
    {
        // Playback duration of the file in microseconds
        final Long duration = (Long) audioFileFormat.properties ().get ("duration");
        if (duration != null)
            return duration.longValue () / 1000000.0;

        // ... and because the duration property is mandatory, use a fallback
        // for uncompressed formats like AIFF and WAVE
        final AudioFormat format = audioFileFormat.getFormat ();
        // Make sure we have a frame length and a frame rate
        if (audioFileFormat.getFrameLength () != AudioSystem.NOT_SPECIFIED && format.getFrameRate () != AudioSystem.NOT_SPECIFIED)
        {
            // Check if this is WAVE or AIFF, other uncompressed formats may work as well
            final Type type = audioFileFormat.getType ();
            if (type == Type.WAVE || type == Type.AIFF || "flac".equals (type.getExtension ()))
                return audioFileFormat.getFrameLength () / (double) format.getFrameRate ();
        }

        return -1;
    }


    /**
     * Converts time to beats, vice versa or not at all depending on the source and destination time
     * base.
     *
     * @param beatsAndTime The beats and/or time conversion information
     * @param time The value to convert
     * @param isEnvelope True if the data is read from an envelope, which might have a different
     *            time base in Reaper
     * @return The value matching the destination time base
     */
    private static double handleTime (final BeatsAndTime beatsAndTime, final double time, final boolean isEnvelope)
    {
        final boolean sourceIsBeats = isEnvelope ? beatsAndTime.sourceIsEnvelopeBeats : beatsAndTime.sourceIsBeats;
        if (sourceIsBeats == beatsAndTime.destinationIsBeats)
            return time;
        return sourceIsBeats ? TempoConverter.beatsToSeconds (time, beatsAndTime.tempoEnvelope) : TempoConverter.secondsToBeats (time, beatsAndTime.tempoEnvelope);
    }


    /**
     * Converts a duration to beats, if necessary. The number of beats depends on the position if
     * there are tempo changes.
     *
     * @param beatsAndTime The beats and/or time conversion information
     * @param start The position in seconds at which the duration starts
     * @param duration The duration in seconds
     * @return The value matching the destination time base
     */
    private static double handleDuration (final BeatsAndTime beatsAndTime, final double start, final double duration)
    {
        return beatsAndTime.destinationIsBeats ? TempoConverter.durationToBeats (start, duration, beatsAndTime.tempoEnvelope) : duration;
    }


    /**
     * Converts beats (MIDI timing is always in beats) to time if necessary depending on the
     * destination time base.
     *
     * @param beatsAndTime The beats and/or time conversion information
     * @param time The value to convert
     * @return The value matching the destination time base
     */
    private static double handleMIDITime (final BeatsAndTime beatsAndTime, final double time)
    {
        return beatsAndTime.destinationIsBeats ? time : TempoConverter.beatsToSeconds (time, beatsAndTime.tempoEnvelope);
    }


    /**
     * A point of an envelope.
     *
     * @param time The time as it is stored in the envelope
     * @param value The value as it is stored in the envelope
     * @param isLinear True if the value changes linearly till the next point, otherwise it is
     *            constant
     */
    private record EnvelopePoint (double time, double value, boolean isLinear)
    {
        // Intentionally empty
    }


    /**
     * A stretch marker.
     *
     * @param position The position in the item in seconds, multiplied with the play rate
     * @param sourcePosition The position in the audio file in seconds
     * @param slope The change of the speed after the marker, 0 if it is constant
     */
    private record StretchMarker (double position, double sourcePosition, double slope)
    {
        // Intentionally empty
    }


    /**
     * Audio with several warps.
     *
     * @param warps The warps which contain the audio
     * @param offset The position in the warps at which the item starts
     */
    private record StretchedAudio (Warps warps, double offset)
    {
        // Intentionally empty
    }


    /**
     * The volume and panorama of an item.
     *
     * @param volume The volume, 1 = 0dB
     * @param panorama The panorama in the range of [-1..1], -1 is left
     * @param isPhaseInverted True if the phase is inverted
     */
    private record ItemLevel (double volume, double panorama, boolean isPhaseInverted)
    {
        private boolean isNeutral ()
        {
            return Math.abs (this.volume - 1) < LEVEL_TOLERANCE && Math.abs (this.panorama) < LEVEL_TOLERANCE;
        }
    }


    /**
     * Helper class for creating the folder structure.
     */
    private static class FolderStructure
    {
        final Deque<List<Track>>       folderStack         = new LinkedList<> ();
        List<Track>                    folderTracks;

        final Map<Integer, List<Send>> sendMapping         = new HashMap<> ();
        final Map<Track, Lanes>        trackLanesMap       = new HashMap<> ();
        /** The names of the tracks for the log messages. */
        final Map<Track, String>       trackLabels         = new HashMap<> ();
        /** The volume envelopes of the sends, if present. */
        final Map<Send, Chunk>         sendEnvelopeMapping = new HashMap<> ();
        /** The panorama envelopes of the sends, if present. */
        final Map<Send, Chunk>         sendPanoramaMapping = new HashMap<> ();
        /** The mute envelopes of the sends, if present. */
        final Map<Send, Chunk>         sendMuteMapping     = new HashMap<> ();
        /** The sends which can be used as the output of a track. */
        final Set<Send>                outputSends         = new HashSet<> ();
        /**
         * The tracks which are not routed to their parent and the channel of the parent folder,
         * null if the track is on the top level.
         */
        final Map<Track, Channel>      disabledParentSends = new HashMap<> ();
        /** The content of the automation items by their ID. */
        final Map<String, Chunk>       pooledEnvelopes     = new HashMap<> ();
    }


    private static BoolParameter createBoolParameter (final boolean value)
    {
        final BoolParameter parameter = new BoolParameter ();
        parameter.value = Boolean.valueOf (value);
        return parameter;
    }
}
