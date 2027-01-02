// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;

import com.bitwig.dawproject.Arrangement;
import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.ContentType;
import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.Interpolation;
import com.bitwig.dawproject.Lane;
import com.bitwig.dawproject.MetaData;
import com.bitwig.dawproject.MixerRole;
import com.bitwig.dawproject.Parameter;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.Send;
import com.bitwig.dawproject.SendType;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Transport;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.device.BuiltinDevice;
import com.bitwig.dawproject.device.ClapPlugin;
import com.bitwig.dawproject.device.Compressor;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.DeviceRole;
import com.bitwig.dawproject.device.Equalizer;
import com.bitwig.dawproject.device.Limiter;
import com.bitwig.dawproject.device.NoiseGate;
import com.bitwig.dawproject.device.Plugin;
import com.bitwig.dawproject.device.Vst2Plugin;
import com.bitwig.dawproject.device.Vst3Plugin;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.AutomationTarget;
import com.bitwig.dawproject.timeline.BoolPoint;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.IntegerPoint;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.MediaFile;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Point;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;
import com.bitwig.dawproject.timeline.TimeSignaturePoint;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Video;
import com.bitwig.dawproject.timeline.Warp;
import com.bitwig.dawproject.timeline.Warps;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.format.reaper.ReaperInstrumentWriter;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;
import de.mossgrabers.convertwithmoss.format.reaper.model.ReaperProject;
import de.mossgrabers.convertwithmoss.format.reaper.model.VstChunk;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.ClipsSourceSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectDestination;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.ClapChunkHandler;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.ReaperMidiEvent;
import de.mossgrabers.convertwithmoss.project.format.reaper.model.VstChunkHandler;
import de.mossgrabers.convertwithmoss.project.timeline.Conversions;
import de.mossgrabers.convertwithmoss.project.timeline.TempoChange;
import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.tools.ExecutionTimer;


/**
 * Converts a Reaper project file (the already loaded chunks to be more specific) into a dawproject
 * structure. Needs to be state-less.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperProjectDestination extends AbstractProjectTask<ClipsSourceSettingsUI> implements IProjectDestination<ClipsSourceSettingsUI>
{
    private static final String                FORMAT_NAME                       = "Cockos Reaper";
    private static final String                PREFIX                            = "Reaper";

    private static final String                ERR_AUTOMATION_NOT_CONVERTED      = "IDS_NOTIFY_AUTOMATION_NOT_CONVERTED";
    private static final String                IDS_NOTIFY_UNSUPPORTED_ENVELOPE   = "IDS_NOTIFY_UNSUPPORTED_ENVELOPE";
    private static final String                ERR_UNSUPPORTED_PLUGIN_AUTOMATION = "IDS_NOTIFY_UNSUPPORTED_PLUGIN_AUTOMATION";

    private static final int                   TICKS_PER_QUARTER_NOTE            = 960;
    /**
     * The distance of the events which are created for a linear change of a MIDI value in ticks.
     */
    private static final int                   RAMP_RESOLUTION                   = 15;
    private static final int                   MAXIMUM_MIDI_VALUE                = 127;
    private static final int                   MAXIMUM_PITCH_BEND                = 16383;
    /** The velocity for notes which have none. */
    private static final int                   DEFAULT_VELOCITY                  = 100;
    /** The envelopes which contain volume values. */
    private static final Set<String>           VOLUME_ENVELOPES                  = Set.of (ReaperTags.MASTER_VOLUME_ENVELOPE, ReaperTags.TRACK_VOLUME_ENVELOPE, ReaperTags.TRACK_AUX_ENVELOPE);
    /** Ignore rests of a loop which are caused by rounding errors. */
    private static final double                MINIMUM_ITEM_LENGTH               = 0.0001;
    /**
     * The length of an item which only contains MIDI envelopes after the last change in seconds.
     */
    private static final double                MIDI_ENVELOPE_ITEM_TAIL           = 0.1;
    /** Ignore rounding errors of mixer settings. */
    private static final double                NEUTRAL_TOLERANCE                 = 0.0001;
    /** The maximum distance of a tempo and a signature change to be at the same position. */
    private static final double                SAME_TIME_TOLERANCE               = 0.000001;
    /** Ignore notes at the borders of a range which are only visible due to rounding errors. */
    private static final double                NOTE_TOLERANCE                    = 0.000001;
    /** The maximum number of clips in clips. */
    private static final int                   MAXIMUM_CLIP_LEVEL                = 10;
    /** The maximum distance to the start/end of the parent clip to use its fades. */
    private static final double                FADE_TOLERANCE                    = 0.001;

    private static final Map<Class<?>, String> PLUGIN_TYPES                      = new HashMap<> ();
    private static final Map<String, String>   MEDIA_FILE_TYPES                  = new HashMap<> ();
    static
    {
        PLUGIN_TYPES.put (Vst2Plugin.class, ReaperTags.PLUGIN_VST_2);
        PLUGIN_TYPES.put (Vst3Plugin.class, ReaperTags.PLUGIN_VST_3);
        PLUGIN_TYPES.put (ClapPlugin.class, ReaperTags.PLUGIN_CLAP);

        MEDIA_FILE_TYPES.put ("wav", "WAVE");
        MEDIA_FILE_TYPES.put ("flac", "FLAC");
        MEDIA_FILE_TYPES.put ("mp3", "MP3");
        MEDIA_FILE_TYPES.put ("ogg", "VORBIS");
        MEDIA_FILE_TYPES.put ("mp4", ReaperTags.SOURCE_TYPE_VIDEO);
    }


    /** Helper structure to create a flat track list. */
    private static class TrackInfo
    {
        TrackInfo parent    = null;
        Track     folder    = null;
        Track     track     = null;
        int       type      = 0;
        int       direction = 0;
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ReaperProjectDestination (final INotifier notifier)
    {
        super (FORMAT_NAME, PREFIX, notifier, new ClipsSourceSettingsUI (PREFIX, "IDS_ARRANGEMENT_OR_SCENES", null));
    }


    /** {@inheritDoc} */
    @Override
    public File getOutputLocation (final String projectName, final File outputPath)
    {
        return new File (outputPath, projectName);
    }


    /** {@inheritDoc} */
    @Override
    public boolean write (final DawProjectContainer dawProject, final File outputPath) throws IOException
    {
        final Parameters parameters = new Parameters ();
        parameters.dawProject = dawProject;
        parameters.instrumentWriter = new ReaperInstrumentWriter (this.notifier, this::isCancelled, new WavChunkSettingsUI ("ReaperSampler"), "", false);

        final Chunk rootChunk = new Chunk ();
        final Project project = dawProject.getProject ();

        setNode (rootChunk, ReaperTags.PROJECT_ROOT, "0.1", "6.33/win64");
        // Show only 1 row of tracks in the mixer and the master track on the right
        addNode (rootChunk, ReaperTags.PROJECT_MIXERUI_FLAGS, "11", "53");

        convertMetadata (dawProject.getMetadata (), rootChunk);
        final boolean arrangementIsBeats = TimeUtils.getArrangementTimeUnit (project.arrangement);
        convertTransport (project, rootChunk, parameters);

        // The tempo changes belong to the arrangement
        final boolean isArrangement = this.settingsConfiguration.isArrangement ();
        createTempoMap (project, parameters);
        if (!isArrangement)
            parameters.tempoMap = parameters.tempoMap.getStartTempo ();

        final List<Lane> lanes = project.structure;
        if (lanes == null)
        {
            this.notifier.logError ("IDS_NOTIFY_NO_TRACKS");
            return false;
        }

        try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
        {
            // Find the master track and handle it separately - this is not stable since it requires
            // the name to be Master
            final Track masterTrack = this.findMastertrack (mediaFiles, rootChunk, lanes, parameters);
            if (masterTrack == null)
                this.notifier.logError ("IDS_NOTIFY_NO_MASTERTRACK_FOUND");

            this.convertTracks (mediaFiles, lanes, masterTrack, rootChunk, parameters);

            // Time values are always in seconds, these indicators seem to be only for visual
            // information
            addNode (rootChunk, ReaperTags.PROJECT_TIME_LOCKMODE, "1");
            addNode (rootChunk, ReaperTags.PROJECT_TIME_ENV_LOCKMODE, "1");

            if (isArrangement)
                this.convertArrangementLanes (rootChunk, project, masterTrack, parameters, arrangementIsBeats);
            else
                this.convertScenes (rootChunk, project, masterTrack, parameters, arrangementIsBeats);
            this.logLostContent (parameters);

            return this.saveProject (rootChunk, dawProject, mediaFiles, parameters, this.getOutputLocation (dawProject.getName (), outputPath));
        }
    }


    /**
     * Log all parts which were collected during the conversion and which could not be converted.
     *
     * @param parameters The parameters
     */
    private void logLostContent (final Parameters parameters)
    {
        for (final Track group: parameters.lostGroups)
            this.notifier.logError ("IDS_NOTIFY_GROUP_NOT_CONVERTED", getTrackLabel (group, parameters));
        if (parameters.hasMasterClips)
            this.notifier.logError ("IDS_NOTIFY_MASTER_CLIPS_NOT_CONVERTED");

        if (!parameters.hardwarePorts.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_HARDWARE_PORTS", String.join (", ", parameters.hardwarePorts));

        // Clips without content and length, e.g. Cubase exports such clips
        for (final Map.Entry<Track, Set<Clip>> entry: parameters.emptyClips.entrySet ())
            this.notifier.logError ("IDS_NOTIFY_EMPTY_CLIPS_NOT_CONVERTED", getTrackLabel (entry.getKey (), parameters), Integer.toString (entry.getValue ().size ()));
    }


    private Track findMastertrack (final IMediaFiles mediaFiles, final Chunk rootChunk, final List<Lane> lanes, final Parameters parameters) throws IOException
    {
        Track mastertrack = null;

        for (final Lane lane: lanes)
            if (lane instanceof final Track track && "Master".equals (track.name) && track.channel != null && track.channel.role == MixerRole.MASTER)
            {
                lanes.remove (track);
                mastertrack = track;
                break;
            }
            else if (lane instanceof final Channel channel && channel.role == MixerRole.MASTER)
            {
                lanes.remove (channel);
                mastertrack = wrapChannelIntoTrack (channel);
                break;
            }

        if (mastertrack != null)
            this.convertMaster (mediaFiles, mastertrack, rootChunk, parameters);

        // Wrap all other top level channels into a track
        for (int i = 0; i < lanes.size (); i++)
        {
            final Lane lane = lanes.get (i);
            if (lane instanceof final Channel channel)
                lanes.set (i, wrapChannelIntoTrack (channel));
        }

        return mastertrack;
    }


    private static Track wrapChannelIntoTrack (final Channel channel)
    {
        final Track track = new Track ();
        track.channel = channel;
        track.name = channel.name;
        track.contentType = new ContentType []
        {
            ContentType.AUDIO
        };
        return track;
    }


    /**
     * Stores the filled Reaper structure into the given file.
     *
     * @param rootChunk The root chunk of the Reaper project to store
     * @param dawProject The name of the project file to store to
     * @param mediaFiles The media files
     * @param parameters The parameters
     * @param destinationPath The path to store the project and media files to
     * @return False if it was cancelled or the folder could not be created
     * @throws IOException Could not write the file
     */
    private boolean saveProject (final Chunk rootChunk, final DawProjectContainer dawProject, final IMediaFiles mediaFiles, final Parameters parameters, final File destinationPath) throws IOException
    {
        final boolean isNewFolder = !destinationPath.exists ();
        if (isNewFolder && !destinationPath.mkdir ())
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_OUTPUT_DIR");
            return false;
        }

        final String projectName = dawProject.getName () + ".rpp";
        final File outputFile = new File (destinationPath, projectName);

        // Store the project file
        final String formattedChunk = ReaperProject.format (rootChunk);
        try (final FileWriter writer = new FileWriter (outputFile, StandardCharsets.UTF_8))
        {
            writer.append (formattedChunk);
        }

        final ExecutionTimer timer = new ExecutionTimer ();
        timer.start ();

        // Store all referenced media files
        for (final Map.Entry<String, String> entry: parameters.mediaFileNames.entrySet ())
        {
            final String mediaFile = entry.getKey ();
            final File sampleOutputFile = new File (destinationPath, entry.getValue ());
            // The file might be used by the source project as well, therefore do not write to it
            // directly
            final File temporaryFile = new File (destinationPath, entry.getValue () + ".tmp");
            try
            {
                final boolean isComplete;
                try (final InputStream in = mediaFiles.stream (mediaFile))
                {
                    this.notifier.log ("IDS_NOTIFY_WRITING_AUDIO_FILE", sampleOutputFile.getPath ());
                    try (final OutputStream out = Files.newOutputStream (temporaryFile.toPath ()))
                    {
                        isComplete = this.copyMediaFile (in, out);
                    }
                }
                if (!isComplete)
                {
                    Files.deleteIfExists (temporaryFile.toPath ());
                    if (isNewFolder)
                        this.deleteProjectFolder (destinationPath);
                    return false;
                }
                Files.move (temporaryFile.toPath (), sampleOutputFile.toPath (), StandardCopyOption.REPLACE_EXISTING);
            }
            catch (final FileNotFoundException _)
            {
                this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", mediaFile);
            }
            catch (final IOException _)
            {
                this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_AUDIO_CHUNK", mediaFile);
            }
            Files.deleteIfExists (temporaryFile.toPath ());
        }

        parameters.instrumentWriter.writeSamples (destinationPath);
        if (this.isCancelled ())
        {
            if (isNewFolder)
                this.deleteProjectFolder (destinationPath);
            return false;
        }

        timer.stop ();
        timer.print (System.out);
        return true;
    }


    /**
     * Assigns the metadata to different Reaper settings.
     *
     * @param metadata The metadata to read from
     * @param rootChunk The root chunk to add the information
     */
    private static void convertMetadata (final MetaData metadata, final Chunk rootChunk)
    {
        // Only one Authors field in Reaper
        final String author = joinNames (metadata.artist, metadata.producer, metadata.composer, metadata.songwriter);
        if (!author.isBlank ())
            addNode (rootChunk, ReaperTags.PROJECT_AUTHOR, author);

        // Comment goes into the Notes
        if (metadata.comment != null)
            createNotesChunk (rootChunk, metadata.comment, ReaperTags.PROJECT_NOTES);

        // Fill render metadata
        final Chunk renderChunk = addChunk (rootChunk, ReaperTags.PROJECT_RENDER_METADATA);
        if (metadata.comment != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:COMM", metadata.comment.replace ("\r", "").replace ("\n", " "));
        final String composer = joinNames (metadata.composer, metadata.songwriter);
        if (!composer.isBlank ())
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TCOM", composer);
        if (metadata.genre != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TCON", metadata.genre);
        if (metadata.copyright != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TCOP", metadata.copyright);
        if (metadata.producer != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TIPL", metadata.producer);
        if (metadata.title != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TIT2", metadata.title);
        if (metadata.artist != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TPE1", metadata.artist);
        if (metadata.originalArtist != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TPE2", metadata.originalArtist);
        if (metadata.year != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TYER", metadata.year);
        if (metadata.album != null)
            addNode (renderChunk, ReaperTags.METADATA_TAG, "ID3:TALB", metadata.album);
    }


    /**
     * Combine several names into one text. Each name is only added once.
     *
     * @param names The names, might be null
     * @return The names separated by commas
     */
    private static String joinNames (final String... names)
    {
        final Set<String> result = new LinkedHashSet<> ();
        for (final String name: names)
            if (name != null && !name.isBlank ())
                result.add (name);
        return String.join (", ", result);
    }


    private static void createNotesChunk (final Chunk rootChunk, final String comment, final String tag)
    {
        final Chunk notesChunk = addChunk (rootChunk, tag, "0");
        final String [] commentLines = comment.split ("\\R");
        for (final String line: commentLines)
            addNode (notesChunk, "|" + line);
    }


    /**
     * Assigns the Transport data to different Reaper settings.
     *
     * @param project The project to read from
     * @param rootChunk The root chunk to add the information
     * @param parameters The parameters
     */
    private static void convertTransport (final Project project, final Chunk rootChunk, final Parameters parameters)
    {
        // The transport and all of its values are optional
        final Transport transport = project.transport;
        final RealParameter tempo = transport == null ? null : transport.tempo;
        final TimeSignatureParameter timeSignature = transport == null ? null : transport.timeSignature;

        parameters.tempo = tempo == null || tempo.value == null ? Double.valueOf (120) : tempo.value;
        parameters.numerator = timeSignature == null || timeSignature.numerator == null ? 4 : timeSignature.numerator.intValue ();
        parameters.denominator = timeSignature == null || timeSignature.denominator == null ? 4 : timeSignature.denominator.intValue ();
        addNode (rootChunk, ReaperTags.PROJECT_TEMPO, parameters.tempo.toString (), Integer.toString (parameters.numerator), Integer.toString (parameters.denominator));
    }


    /**
     * Find the tempo and time signature automation and create the tempo map from it.
     *
     * @param project The project to read from
     * @param parameters The parameters
     */
    private static void createTempoMap (final Project project, final Parameters parameters)
    {
        final Arrangement arrangement = project.arrangement;
        final Transport transport = project.transport;
        // Beats is the default if there is no time unit set
        boolean tempoIsBeats = true;
        if (arrangement != null)
        {
            final boolean arrangementIsBeats = TimeUtils.getArrangementTimeUnit (arrangement);

            Automation tempoAutomation = null;
            if (arrangement.tempoAutomation != null)
                tempoAutomation = new Automation (arrangement.tempoAutomation, TimeUtils.updateIsBeats (arrangement.tempoAutomation, true));
            else if (transport != null && transport.tempo != null)
                tempoAutomation = findAutomation (arrangement.lanes, transport.tempo, arrangementIsBeats);
            if (tempoAutomation != null)
            {
                parameters.tempoEnvelope = tempoAutomation.points;
                tempoIsBeats = tempoAutomation.isBeats;
            }

            // ProjectConverter up to version 1.2.14 did set the time unit (seconds) only for the
            // tempo automation
            if (arrangement.timeSignatureAutomation != null)
                parameters.signatureAutomation = new Automation (arrangement.timeSignatureAutomation, TimeUtils.updateIsBeats (arrangement.timeSignatureAutomation, tempoIsBeats));
            else if (transport != null && transport.timeSignature != null)
                parameters.signatureAutomation = findAutomation (arrangement.lanes, transport.timeSignature, arrangementIsBeats);
        }

        parameters.tempoMap = TempoMap.create (parameters.tempoEnvelope, tempoIsBeats, parameters.tempo.doubleValue ());
    }


    /**
     * Find the automation of a parameter in the lanes.
     *
     * @param lanes The lanes to search, might be null
     * @param parameter The parameter
     * @param isBeats True if the time base of the parent is in beats
     * @return The automation or null if there is none
     */
    private static Automation findAutomation (final Lanes lanes, final Parameter parameter, final boolean isBeats)
    {
        if (lanes == null || lanes.lanes == null)
            return null;

        final boolean lanesIsBeats = TimeUtils.updateIsBeats (lanes, isBeats);
        for (final Timeline timeline: lanes.lanes)
        {
            if (timeline instanceof final Points points && points.target != null && points.target.parameter == parameter)
                return new Automation (points, TimeUtils.updateIsBeats (points, lanesIsBeats));
            if (timeline instanceof final Lanes childLanes)
            {
                final Automation automation = findAutomation (childLanes, parameter, lanesIsBeats);
                if (automation != null)
                    return automation;
            }
        }
        return null;
    }


    /**
     * Assigns the Master track data to different Reaper settings.
     *
     * @param mediaFiles Access to additional media files
     * @param masterTrack The master track
     * @param rootChunk The root chunk to add the information
     * @param parameters The parameters
     * @throws IOException Units must be linear
     */
    private void convertMaster (final IMediaFiles mediaFiles, final Track masterTrack, final Chunk rootChunk, final Parameters parameters) throws IOException
    {
        if (masterTrack.channel == null)
            return;

        final Channel channel = masterTrack.channel;

        addNode (rootChunk, ReaperTags.MASTER_NUMBER_OF_CHANNELS, channel.audioChannels == null ? "2" : channel.audioChannels.toString ());

        if (channel.volume != null || channel.pan != null)
            addNode (rootChunk, ReaperTags.MASTER_VOLUME_PAN, this.convertVolume (channel.volume, 0), this.convertPanorama (channel.pan));

        int state = channel.solo != null && channel.solo.booleanValue () ? 2 : 0;

        if (getBoolValue (channel.mute, false))
            state |= 1;
        addNode (rootChunk, ReaperTags.MASTER_MUTE_SOLO, Integer.toString (state));

        if (masterTrack.color != null)
            addNode (rootChunk, ReaperTags.MASTER_COLOR, Integer.toString (this.fromHexColor (masterTrack.color)));

        // There are no sends from the master to a track in Reaper
        if (channel.sends != null && !channel.sends.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_MASTER_SENDS_NOT_CONVERTED");

        this.convertDevices (mediaFiles, masterTrack.name, channel.devices, masterTrack.loaded == null || masterTrack.loaded.booleanValue (), rootChunk, ReaperTags.MASTER_CHUNK_FXCHAIN, parameters);
    }


    /**
     * Assigns the data of all Tracks to different Reaper settings.
     *
     * @param mediaFiles Access to additional media files
     * @param lanes The lanes which contain the tracks to convert
     * @param masterTrack The master track, might be null
     * @param rootChunk The root chunk to add the information
     * @param parameters The parameters
     * @throws IOException Units must be linear
     */
    private void convertTracks (final IMediaFiles mediaFiles, final List<Lane> lanes, final Track masterTrack, final Chunk rootChunk, final Parameters parameters) throws IOException
    {
        final List<TrackInfo> flatTracks = new ArrayList<> ();
        this.createTrackStructure (getTracks (lanes), flatTracks, null, parameters);

        for (int i = 0; i < flatTracks.size (); i++)
            this.convertTrack (mediaFiles, flatTracks, i, rootChunk, parameters);

        // Set sends and create automation
        for (final TrackInfo trackInfo: flatTracks)
        {
            final Track track = trackInfo.track;
            if (track != null)
            {
                this.convertOutput (trackInfo, masterTrack, parameters);
                this.convertSends (track, parameters);
            }
        }
    }


    /**
     * Convert the output of a track. In Reaper a track can only be routed to its parent folder (or
     * the master if it is on the top level). All other destinations are converted to a send and the
     * routing to the parent is switched off.
     *
     * @param trackInfo The track
     * @param masterTrack The master track, might be null
     * @param parameters The parameters
     */
    private void convertOutput (final TrackInfo trackInfo, final Track masterTrack, final Parameters parameters)
    {
        final Track track = trackInfo.track;
        final Channel destination = track.channel == null ? null : track.channel.destination;
        if (destination == null || destination == track.channel)
            return;

        final TrackInfo parent = trackInfo.parent;
        if (parent != null && (isChannelOf (parent.track, destination) || isChannelOf (parent.folder, destination)))
            return;

        if (isChannelOf (masterTrack, destination))
        {
            // There are no sends to the master in Reaper. This is only a problem if one of the
            // folders has mixer settings
            for (TrackInfo folder = parent; folder != null; folder = folder.parent)
                if (folder.track.channel != null)
                {
                    this.notifier.logError ("IDS_NOTIFY_OUTPUT_NOT_CONVERTED", getTrackLabel (track, parameters));
                    return;
                }
            return;
        }

        final Track destinationTrack = parameters.channelMapping.get (destination);
        final Chunk trackChunk = parameters.chunkMapping.get (track);
        final Chunk destinationChunk = destinationTrack == null ? null : parameters.chunkMapping.get (destinationTrack);
        if (trackChunk == null || destinationChunk == null || destinationChunk == trackChunk)
        {
            this.notifier.logError ("IDS_NOTIFY_OUTPUT_NOT_CONVERTED", getTrackLabel (track, parameters));
            return;
        }

        addNode (trackChunk, ReaperTags.TRACK_MAIN_SEND, "0", "0");
        // A post-fader send with 0dB
        addNode (destinationChunk, ReaperTags.TRACK_AUX_RECEIVE, parameters.trackMapping.get (track).toString (), "0", "1.0", "0", "0");
    }


    /**
     * Check if a channel does not change the signal.
     *
     * @param channel The channel, might be null
     * @return True if all mixer settings are neutral and there are no devices and sends
     */
    private static boolean isNeutral (final Channel channel)
    {
        if (channel == null)
            return true;
        if (getBoolValue (channel.mute, false) || channel.devices != null && !channel.devices.isEmpty () || channel.sends != null && !channel.sends.isEmpty ())
            return false;
        final RealParameter volume = channel.volume;
        if (volume != null && volume.value != null && Math.abs (volume.value.doubleValue () - (volume.unit == Unit.DECIBEL ? 0 : 1)) > NEUTRAL_TOLERANCE)
            return false;
        final RealParameter pan = channel.pan;
        return pan == null || pan.value == null || Math.abs (pan.value.doubleValue () - (isLinearPanorama (pan) ? 0 : 0.5)) <= NEUTRAL_TOLERANCE;
    }


    private static boolean isChannelOf (final Track track, final Channel channel)
    {
        return track != null && track.channel == channel;
    }


    /**
     * Convert all sends of the track.
     *
     * @param track The track
     * @param parameters The parameters
     */
    private void convertSends (final Track track, final Parameters parameters)
    {
        if (track.channel == null || track.channel.sends == null)
            return;

        for (final Send send: track.channel.sends)
        {
            if (send.destination == null || send.volume == null)
                continue;

            final Track destinationTrack = parameters.channelMapping.get (send.destination);
            if (destinationTrack == null)
                this.notifier.logError ("IDS_NOTIFY_SEND_NOT_CONVERTED", getTrackLabel (track, parameters));
            else
            {
                final Chunk auxChunk = parameters.chunkMapping.get (destinationTrack);
                final Integer index = parameters.trackMapping.get (track);
                if (auxChunk != null && index != null)
                {
                    // Don't create feedback effects since Reaper mutes the FX track(s) completely
                    final boolean isMuted = !getBoolValue (send.enable, true);
                    if (isMuted && track.channel.role == MixerRole.EFFECT_TRACK)
                        continue;

                    // 0 = post-fader, 1 = pre-FX, 3 = pre-fader (post-FX)
                    final String mode = send.type == null || send.type == SendType.POST ? "0" : "3";
                    final String volume = this.convertVolume (send.volume, 0);
                    final String pan = this.convertSendPanorama (send.pan);
                    final Node receiveNode = addNode (auxChunk, ReaperTags.TRACK_AUX_RECEIVE, index.toString (), mode, volume, pan, isMuted ? "1" : "0");
                    parameters.sendMapping.put (send, new SendReceive (auxChunk, receiveNode));
                }
            }
        }
    }


    /**
     * Assigns the data of all Devices of a track to different Reaper settings.
     *
     * @param mediaFiles Access to additional media files
     * @param trackName The name of the track
     * @param devices The devices to convert
     * @param isTrackActive Is the track active?
     * @param parentChunk The chunk where to add the data
     * @param fxChainName The name of the FX chain chunk
     * @param parameters The parameters, the automated VST parameters are registered there
     * @throws IOException Could not create the VST chunks
     */
    private void convertDevices (final IMediaFiles mediaFiles, final String trackName, final List<Device> devices, final boolean isTrackActive, final Chunk parentChunk, final String fxChainName, final Parameters parameters) throws IOException
    {
        if (devices == null || devices.isEmpty ())
            return;

        // The chain might already contain samplers
        final Chunk fxChunk = parentChunk.getChildNode (fxChainName).orElse (null) instanceof final Chunk chunk ? chunk : addChunk (parentChunk, fxChainName);

        for (final Device device: devices)
            if (device instanceof BuiltinDevice)
                this.convertBuiltinDevice (device, trackName, fxChunk, isTrackActive, parameters);
            else if (device.state == null)
                this.notifier.logError ("IDS_NOTIFY_PLUGIN_WITHOUT_STATE", trackName, String.valueOf (device.deviceName));
            else if (this.convertDevice (device, trackName, fxChunk, mediaFiles, isTrackActive) && (device instanceof Vst2Plugin || device instanceof Vst3Plugin))
            {
                final List<Node> nodes = fxChunk.getChildNodes ();
                final Node pluginNode = nodes.get (nodes.size () - 1);
                for (final Parameter parameter: device.automatedParameters)
                    parameters.deviceParameters.put (parameter, new DeviceParameter (device, fxChunk, pluginNode));
            }
    }


    /**
     * Get the name of a track for log messages.
     *
     * @param track The track
     * @param parameters The parameters
     * @return The name or the number of the track in Reaper if the track has no name
     */
    private static String getTrackLabel (final Track track, final Parameters parameters)
    {
        final Integer index = parameters.trackMapping.get (track);
        return track.name == null || track.name.isBlank () ? index == null ? "" : Integer.toString (index.intValue () + 1) : track.name;
    }


    /**
     * Converts a built-in device to the matching plug-in of Reaper. Only the equalizer, compressor,
     * noise gate, limiter and the devices for external hardware are supported, all others are
     * logged.
     *
     * @param device The device to convert
     * @param trackName The name of the track
     * @param fxChunk The FX chunk where to add the device information
     * @param isTrackActive Is the track active?
     * @param parameters The parameters
     * @throws IOException Could not create the VST chunk
     */
    private void convertBuiltinDevice (final Device device, final String trackName, final Chunk fxChunk, final boolean isTrackActive, final Parameters parameters) throws IOException
    {
        if (device instanceof final Equalizer equalizer)
        {
            final ReaEqConverter converter = new ReaEqConverter (equalizer);
            if (!converter.isUsed ())
                return;
            if (converter.getNumUnsupportedBands () > 0)
                this.notifier.logError ("IDS_NOTIFY_EQ_BANDS_NOT_CONVERTED", trackName, Integer.toString (converter.getNumUnsupportedBands ()));
            addBypassNode (device, fxChunk, isTrackActive);
            addCockosPlugin (device, fxChunk, "ReaEQ", ReaEqConverter.VST_ID, converter.createState (), true, 2);
            return;
        }

        final Optional<HardwareDevice> hardwareDevice = parameters.dawProject.getHardwareDevice (device);
        if (hardwareDevice.isPresent ())
        {
            addBypassNode (device, fxChunk, isTrackActive);
            addCockosPlugin (device, fxChunk, ReaInsertConverter.PLUGIN_NAME, ReaInsertConverter.VST_ID, ReaInsertConverter.createState (hardwareDevice.get ()), true, 2);
            parameters.hardwarePorts.add (hardwareDevice.get ().describePorts (trackName));
            if (hardwareDevice.get ().mix () < 1)
                this.notifier.logError ("IDS_NOTIFY_DEVICE_SETTINGS_NOT_CONVERTED", trackName, String.valueOf (device.deviceName), "Mix");
            return;
        }

        final ReaDynamicsConverter converter = new ReaDynamicsConverter ();
        switch (device)
        {
            case final Compressor compressor:
                addBypassNode (device, fxChunk, isTrackActive);
                addCockosPlugin (device, fxChunk, "ReaComp", ReaDynamicsConverter.REACOMP_ID, converter.convertCompressor (compressor), false, 4);
                break;

            case final NoiseGate gate:
                addBypassNode (device, fxChunk, isTrackActive);
                addCockosPlugin (device, fxChunk, "ReaGate", ReaDynamicsConverter.REAGATE_ID, converter.convertGate (gate), false, 4);
                break;

            case final Limiter limiter:
                addBypassNode (device, fxChunk, isTrackActive);
                addCockosPlugin (device, fxChunk, "ReaLimit", ReaDynamicsConverter.REALIMIT_ID, converter.convertLimiter (limiter), true, 2);
                break;

            default:
                this.notifier.logError ("IDS_NOTIFY_BUILT_IN_DEVICE_NOT_CONVERTED", trackName, device.deviceName);
                return;
        }

        if (!converter.getUnsupportedSettings ().isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_DEVICE_SETTINGS_NOT_CONVERTED", trackName, String.valueOf (device.deviceName), String.join (", ", converter.getUnsupportedSettings ()));
    }


    /**
     * Adds one of the VST 2 plug-ins which are part of Reaper.
     *
     * @param device The device from which the plug-in is created
     * @param fxChunk The FX chunk where to add the plug-in
     * @param pluginName The name of the plug-in
     * @param vstID The ID of the plug-in
     * @param state The state of the plug-in
     * @param isOpaque False if the state contains only the values of the parameters
     * @param numInputs The number of input channels of the plug-in
     * @throws IOException Could not create the VST chunk
     */
    private static void addCockosPlugin (final Device device, final Chunk fxChunk, final String pluginName, final int vstID, final byte [] state, final boolean isOpaque, final int numInputs) throws IOException
    {
        final String name = device.deviceName == null ? "" : device.deviceName;
        final Chunk vstChunk = addChunk (fxChunk, ReaperTags.CHUNK_VST, "VST: " + pluginName + " (Cockos)", pluginName.toLowerCase (Locale.US) + ".dll", "0", name, createVst2ID (Integer.toString (vstID), pluginName));
        new VstChunk ().stateToChunk (vstID, state, isOpaque, numInputs, vstChunk);
    }


    private static void addBypassNode (final Device device, final Chunk fxChunk, final boolean isTrackActive)
    {
        final boolean bypass = !getBoolValue (device.enabled, true);
        final boolean offline = !isTrackActive || device.loaded != null && !device.loaded.booleanValue ();
        addNode (fxChunk, ReaperTags.FXCHAIN_BYPASS, bypass ? "1" : "0", offline ? "1" : "0");
    }


    /**
     * Assigns the data of one Device of a track to different Reaper settings.
     *
     * @param device The device to convert
     * @param trackName The name of the track
     * @param fxChunk The FX chunk where to add the device information
     * @param mediaFiles Access to additional media files
     * @param isTrackActive Is the track active?
     * @return True if the device was added to the FX chunk
     * @throws IOException Could not create the VST chunks
     */
    private boolean convertDevice (final Device device, final String trackName, final Chunk fxChunk, final IMediaFiles mediaFiles, final boolean isTrackActive) throws IOException
    {
        if (!(device instanceof Vst2Plugin || device instanceof Vst3Plugin || device instanceof ClapPlugin))
        {
            // Note: AU plug-ins can be supported here but only necessary if there is another
            // project source format besides Reaper which supports AU (Bitwig does not).
            this.notifier.logError ("IDS_NOTIFY_PLUGIN_TYPE_NOT_SUPPORTED", device.getClass ().getName ());
            return false;
        }

        if (device.deviceName == null || !hasValidID (device))
        {
            this.notifier.logError ("IDS_NOTIFY_INVALID_PLUGIN_ID", trackName, String.valueOf (device.deviceName), String.valueOf (device.deviceID));
            return false;
        }

        addBypassNode (device, fxChunk, isTrackActive);

        if (device instanceof final ClapPlugin clapPlugin)
            this.convertClapDevice (clapPlugin, fxChunk, mediaFiles);
        else
            this.convertVstDevice (device, fxChunk, mediaFiles);
        return true;
    }


    /**
     * Check if the ID of a plug-in has the correct format.
     *
     * @param device The plug-in to check
     * @return True if the ID can be converted
     */
    private static boolean hasValidID (final Device device)
    {
        if (device.deviceID == null)
            return false;
        if (device instanceof Vst3Plugin)
            return device.deviceID.replace ("-", "").matches ("[0-9a-fA-F]{32}");
        if (!(device instanceof Vst2Plugin))
            return !device.deviceID.isBlank ();
        try
        {
            parseVst2ID (device.deviceID);
            return true;
        }
        catch (final NumberFormatException _)
        {
            return false;
        }
    }


    /**
     * Parse the ID of a VST 2 plug-in. It is an unsigned number but some applications might write
     * it signed.
     *
     * @param deviceID The ID to parse
     * @return The parsed ID
     */
    private static int parseVst2ID (final String deviceID)
    {
        return deviceID.startsWith ("-") ? Integer.parseInt (deviceID) : Integer.parseUnsignedInt (deviceID);
    }


    /**
     * Convert a VST device to Reaper.
     *
     * @param device The device to convert
     * @param fxChunk The FX chunk where to add the device information
     * @param mediaFiles Access to additional media files
     * @throws IOException Could not create the VST chunks
     */
    private void convertVstDevice (final Device device, final Chunk fxChunk, final IMediaFiles mediaFiles) throws IOException
    {
        // Create the Reaper device ID for the VST chunk
        final StringBuilder id = new StringBuilder ();
        if (device instanceof Vst2Plugin)
            id.append (createVst2ID (device.deviceID, device.deviceName));
        else if (device instanceof Vst3Plugin)
        {
            // The ID might be formatted as a UUID with dashes
            final String deviceID = device.deviceID.replace ("-", "");
            // Quick and dirty endian change
            final String [] uuidParts = new String [5];
            uuidParts[0] = deviceID.substring (0, 8);
            uuidParts[1] = deviceID.substring (8, 12);
            uuidParts[2] = deviceID.substring (12, 16);
            uuidParts[3] = deviceID.substring (16, 20);
            uuidParts[4] = deviceID.substring (20, 32);
            final UUID uuid = UUID.fromString (flipBytes (uuidParts[0]) + "-" + flipBytes (uuidParts[1]) + "-" + flipBytes (uuidParts[2]) + "-" + uuidParts[3] + "-" + uuidParts[4]);
            id.append (calculateFNV1AHash (uuid)).append ("{").append (deviceID).append ("}");
        }

        final Chunk vstChunk = addChunk (fxChunk, ReaperTags.CHUNK_VST, createDeviceName (device), "", "0", "", id.toString ());
        try (final InputStream in = mediaFiles.stream (device.state.path))
        {
            new VstChunkHandler (device instanceof Vst2Plugin, null).fileToChunk (in, vstChunk);
        }
        catch (final FileNotFoundException _)
        {
            this.notifier.logError ("IDS_NOTIFY_DEVICE_STATE_FILE_NOT_FOUND", device.state.path);
        }
        catch (final IOException | RuntimeException _)
        {
            // Corrupted states can cause all kinds of exceptions
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_VST_CHUNK", device.state.path);
        }
    }


    /**
     * Create the ID of a VST 2 plug-in as it is used by Reaper.
     *
     * @param deviceID The VST 2 ID
     * @param deviceName The name of the plug-in
     * @return The ID
     */
    private static String createVst2ID (final String deviceID, final String deviceName)
    {
        // VST2 ID transformed to ASCII text and the first 9 lower case characters of the device
        // name
        String fakeID = "VST" + intToText (parseVst2ID (deviceID)) + deviceName.toLowerCase (Locale.US);
        fakeID = fakeID.substring (0, Math.min (16, fakeID.length ()));

        final StringBuilder id = new StringBuilder (deviceID).append ("<");
        for (int i = 0; i < 16; i++)
            id.append (i < fakeID.length () ? Integer.toHexString (fakeID.charAt (i)) : "00");
        return id.append (">").toString ();
    }


    private static int calculateFNV1AHash (final UUID uuid)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (new byte [16]);
        buffer.putLong (uuid.getMostSignificantBits ());
        buffer.putLong (uuid.getLeastSignificantBits ());

        final int FNV_PRIME = 0x01000193;
        final int FNV_OFFSET_BASIS = 0x811c9dc5;

        int checksum = FNV_OFFSET_BASIS;
        for (int i = 0; i < buffer.capacity (); i++)
        {
            checksum ^= buffer.get (i) & 0xFF;
            checksum *= FNV_PRIME;
        }

        return checksum & 0x7fffffff;
    }


    private static String flipBytes (final String bytesAsText)
    {
        final StringBuilder flipped = new StringBuilder (bytesAsText.length ());
        for (int i = bytesAsText.length () - 2; i >= 0; i -= 2)
            flipped.append (bytesAsText.substring (i, i + 2));
        return flipped.toString ();
    }


    /**
     * Convert a CLAP device to Reaper.
     *
     * @param clapPlugin The CLAP plug-in to convert
     * @param fxChunk The FX chunk where to add the device information
     * @param mediaFiles Access to additional media files
     * @throws IOException Could not create the VST chunks
     */
    private void convertClapDevice (final ClapPlugin clapPlugin, final Chunk fxChunk, final IMediaFiles mediaFiles) throws IOException
    {
        final Chunk clapChunk = addChunk (fxChunk, ReaperTags.CHUNK_CLAP, createDeviceName (clapPlugin), clapPlugin.deviceID, "");
        try (final InputStream in = mediaFiles.stream (clapPlugin.state.path))
        {
            new ClapChunkHandler (clapPlugin.deviceID).fileToChunk (in, clapChunk);
        }
        catch (final FileNotFoundException _)
        {
            this.notifier.logError ("IDS_NOTIFY_DEVICE_STATE_FILE_NOT_FOUND", clapPlugin.state.path);
        }
        catch (final IOException | RuntimeException _)
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_CLAP_CHUNK", clapPlugin.state.path);
        }
    }


    /**
     * Convert a single track.
     *
     * @param mediaFiles All media files, needed for the device states
     * @param flatTracks All flattened
     * @param trackIndex The index of the track to convert
     * @param rootChunk The root chunk to add the information
     * @param parameters The parameters
     * @throws IOException Error converting the track
     */
    private void convertTrack (final IMediaFiles mediaFiles, final List<TrackInfo> flatTracks, final int trackIndex, final Chunk rootChunk, final Parameters parameters) throws IOException
    {
        final TrackInfo trackInfo = flatTracks.get (trackIndex);
        final Chunk trackChunk = addChunk (rootChunk, ReaperTags.CHUNK_TRACK);

        final Track track = trackInfo.track;
        this.createTrack (trackChunk, trackInfo.folder == null ? trackInfo.track : trackInfo.folder, trackInfo.type, trackInfo.direction);

        if (track == null)
            return;

        // The master track of a group replaces the group
        if (trackInfo.folder != null && trackInfo.folder != track && !isNeutral (trackInfo.folder.channel))
            parameters.lostGroups.add (trackInfo.folder);

        parameters.chunkMapping.put (track, trackChunk);
        parameters.trackMapping.put (track, Integer.valueOf (trackIndex));

        // The channel is optional but the track can still contain clips
        final Channel channel = track.channel;
        if (channel == null)
            return;

        if (channel.role == MixerRole.VCA)
            this.notifier.logError ("IDS_NOTIFY_VCA_NOT_CONVERTED", getTrackLabel (track, parameters));

        // Number of channels
        if (channel.audioChannels != null)
            addNode (trackChunk, ReaperTags.TRACK_NUMBER_OF_CHANNELS, channel.audioChannels.toString ());

        // Volume & Panorama
        if (channel.volume != null || channel.pan != null)
            addNode (trackChunk, ReaperTags.TRACK_VOLUME_PAN, this.convertVolume (channel.volume, 0), this.convertPanorama (channel.pan));

        // Mute & Solo
        final String mute = getBoolValue (channel.mute, false) ? "1" : "0";
        final String solo = channel.solo != null && channel.solo.booleanValue () ? "1" : "0";
        addNode (trackChunk, ReaperTags.TRACK_MUTE_SOLO, mute, solo, "0");

        // The samplers must be the first devices. They replace the ones of a Reaper project
        List<Device> devices = channel.devices;
        final Optional<ProjectInstrument> instrument = parameters.dawProject.getInstrument (track);
        if (instrument.isPresent ())
        {
            final double samplerVolume = parameters.instrumentWriter.addSamplers (trackChunk, getTrackLabel (track, parameters), instrument.get ().source ());
            if (samplerVolume > 1)
            {
                parameters.samplerVolumes.put (track, Double.valueOf (samplerVolume));
                final Optional<Node> volumeNode = trackChunk.getChildNode (ReaperTags.TRACK_VOLUME_PAN);
                if (volumeNode.isEmpty ())
                    addNode (trackChunk, ReaperTags.TRACK_VOLUME_PAN, Double.toString (samplerVolume), "0.0");
                else
                {
                    final List<String> volumeParameters = volumeNode.get ().getParameters ();
                    volumeParameters.set (0, Double.toString (Double.parseDouble (volumeParameters.get (0)) * samplerVolume));
                }
            }
            if (devices != null)
                devices = devices.stream ().filter (device -> !ProjectInstrument.isReaperSampler (device)).toList ();
        }

        // Convert all FX devices
        this.convertDevices (mediaFiles, getTrackLabel (track, parameters), devices, track.loaded == null || track.loaded.booleanValue (), trackChunk, ReaperTags.CHUNK_FXCHAIN, parameters);
    }


    /**
     * Recursively convert grouped clips into top level media items, since Reaper does not support
     * to wrap clips into a parent clip.
     *
     * @param trackChunk The Reaper track chunk
     * @param track The track which contains the items
     * @param clips The clips to convert
     * @param parentClip Some aggregated info about the parent clip(s)
     * @param parameters The parameters
     */
    private void convertClips (final Chunk trackChunk, final Track track, final Clips clips, final ParentClip parentClip, final Parameters parameters)
    {
        if (clips.clips == null)
            return;

        final boolean clipsIsBeats = TimeUtils.updateIsBeats (clips, parentClip.contentIsBeats);
        for (final Clip clip: clips.clips)
            this.convertClip (trackChunk, track, clip, parentClip, parameters, clipsIsBeats);
    }


    private void convertClip (final Chunk trackChunk, final Track track, final Clip sourceClip, final ParentClip parentClip, final Parameters parameters, final boolean clipsIsBeats)
    {
        final TempoMap tempoMap = parameters.tempoMap;
        final Clip clip = convertCrossfade (sourceClip, parentClip, tempoMap, clipsIsBeats);
        final boolean clipContentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, clipsIsBeats);

        // All values of a clip are kept in the time unit of the parent (clipsIsBeats), only the
        // start and end of the created item are converted to seconds. This is necessary since the
        // length in seconds depends on the position if there are tempo changes
        final double clipPosition = clip.time;
        final double clipStart = tempoMap.move (parentClip.position, clipPosition, clipsIsBeats);

        final double duration = TimeUtils.getDuration (clip);
        double clipDuration;
        if (duration >= 0)
            clipDuration = duration;
        else
            clipDuration = tempoMap.convertLength (clipStart, TimeUtils.getPlayRange (clip), clipContentIsBeats, clipsIsBeats);

        // The content ends at the play stop even if the clip is longer. It has no effect on loops
        final double playRange = TimeUtils.getPlayRange (clip);
        if (duration >= 0 && playRange > 0 && !isLooped (clip))
        {
            final double playDuration = tempoMap.convertLength (clipStart, playRange, clipContentIsBeats, clipsIsBeats);
            // Ignore differences which are caused by rounding errors
            if (clipDuration - playDuration > MINIMUM_ITEM_LENGTH)
                clipDuration = playDuration;
        }

        // There is nothing to convert if the clip has neither content nor a length. Count each clip
        // only once even if it is repeated
        if (getContent (clip) == null && clipDuration >= 0 && clipDuration <= MINIMUM_ITEM_LENGTH)
        {
            parameters.emptyClips.computeIfAbsent (track, _ -> new HashSet<> ()).add (sourceClip);
            return;
        }

        if (parentClip.duration < 0)
        {
            this.convertClipPart (trackChunk, track, clip, parentClip, parameters, clipsIsBeats, clipPosition, clipDuration, 0, true);
            return;
        }

        final double parentClipDuration = tempoMap.convertLength (parentClip.position, parentClip.duration, false, clipsIsBeats);
        final double parentClipOffset = tempoMap.convertLength (parentClip.position, parentClip.offset, parentClip.contentIsBeats, clipsIsBeats);
        final double loopStart = tempoMap.convertLength (parentClip.position, parentClip.loopStart, parentClip.contentIsBeats, clipsIsBeats);
        final double loopEnd = tempoMap.convertLength (parentClip.position, parentClip.loopEnd, parentClip.contentIsBeats, clipsIsBeats);

        final double parentClipEnd = parentClipOffset + parentClipDuration;
        // If the length is not known, the clip ends with the parent clip
        if (clipDuration < 0)
            clipDuration = Math.max (0, Math.max (parentClipEnd, loopEnd) - clipPosition);

        // Ignore the clip if only the start of its crossfade is visible
        final double visiblePosition = sourceClip.time;
        final double visibleDuration = clipDuration - (visiblePosition - clipPosition);

        final double loopDuration = loopEnd - loopStart;
        if (loopEnd < 0 || loopDuration <= MINIMUM_ITEM_LENGTH)
        {
            // Ignore clips which are fully outside of the view of the parent clip
            if (hasVisibleRange (visiblePosition, visibleDuration, parentClipOffset, parentClipEnd))
                this.convertClipRange (trackChunk, track, clip, parentClip, parameters, clipsIsBeats, clipPosition, clipDuration, parentClipOffset, parentClipEnd, 0, true);
            return;
        }

        // The parent clip is looped, convert each pass into an individual item. A play start behind
        // the loop end starts inside of a later loop pass
        double playStart = parentClipOffset;
        if (playStart >= loopEnd)
            playStart = loopStart + (playStart - loopEnd) % loopDuration;

        // First pass: from the play start (which might be before the loop) to the loop end
        final double firstDuration = Math.min (parentClipDuration, loopEnd - playStart);
        boolean isFirst = true;
        if (hasVisibleRange (visiblePosition, visibleDuration, playStart, playStart + firstDuration))
        {
            this.convertClipRange (trackChunk, track, clip, parentClip, parameters, clipsIsBeats, clipPosition, clipDuration, playStart, playStart + firstDuration, 0, isFirst);
            isFirst = false;
        }

        // All following passes repeat the loop until the end of the parent clip. Multiply instead
        // of adding up to prevent an additional item caused by rounding errors
        double passPosition = firstDuration;
        for (int i = 1; parentClipDuration - passPosition > MINIMUM_ITEM_LENGTH; i++)
        {
            final double rangeEnd = loopStart + Math.min (loopDuration, parentClipDuration - passPosition);
            if (hasVisibleRange (visiblePosition, visibleDuration, loopStart, rangeEnd))
            {
                this.convertClipRange (trackChunk, track, clip, parentClip, parameters, clipsIsBeats, clipPosition, clipDuration, loopStart, rangeEnd, passPosition, isFirst);
                isFirst = false;
            }
            passPosition = firstDuration + i * loopDuration;
        }
    }


    /**
     * A negative fade-in is a crossfade: the clip already starts earlier by the length of the fade.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @param tempoMap The tempo map
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @return A copy of the clip with the earlier start and a normal fade-in, the clip itself if it
     *         has no crossfade
     */
    private static Clip convertCrossfade (final Clip clip, final ParentClip parentClip, final TempoMap tempoMap, final boolean clipsIsBeats)
    {
        if (clip.fadeInTime == null || clip.fadeInTime.doubleValue () >= 0)
            return clip;

        final double start = tempoMap.move (parentClip.position, clip.time, clipsIsBeats);
        final boolean contentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, clipsIsBeats);
        // Do not start before the project. Both values are negative
        final double fade = Math.max (-start, tempoMap.convertLength (start, clip.fadeInTime.doubleValue (), isFadeInBeats (clip, clipsIsBeats), false));

        final Clip result = new Clip ();
        result.name = clip.name;
        result.color = clip.color;
        result.comment = clip.comment;
        result.enable = clip.enable;
        result.content = clip.content;
        result.reference = clip.reference;
        result.contentTimeUnit = clip.contentTimeUnit;
        result.playStop = clip.playStop;
        result.loopStart = clip.loopStart;
        result.loopEnd = clip.loopEnd;

        final double fadeInClipTime = tempoMap.convertLength (start, fade, false, clipsIsBeats);
        result.time = clip.time + fadeInClipTime;
        if (clip.duration != null)
            result.duration = Double.valueOf (clip.duration.doubleValue () - fadeInClipTime);
        result.playStart = Double.valueOf ((clip.playStart == null ? 0 : clip.playStart.doubleValue ()) + tempoMap.convertLength (start, fade, false, contentIsBeats));

        result.fadeTimeUnit = TimeUnit.SECONDS;
        result.fadeInTime = Double.valueOf (-fade);
        if (clip.fadeOutTime != null)
        {
            final double end = start + tempoMap.convertLength (start, Math.max (0, TimeUtils.getDuration (clip)), clipsIsBeats, false);
            result.fadeOutTime = Double.valueOf (-tempoMap.convertLength (end, -clip.fadeOutTime.doubleValue (), isFadeInBeats (clip, clipsIsBeats), false));
        }
        return result;
    }


    private static boolean isLooped (final Clip clip)
    {
        return clip.loopEnd != null && clip.loopEnd.doubleValue () - (clip.loopStart == null ? 0 : clip.loopStart.doubleValue ()) > MINIMUM_ITEM_LENGTH;
    }


    private static boolean hasVisibleRange (final double clipPosition, final double clipDuration, final double rangeStart, final double rangeEnd)
    {
        return Math.min (clipPosition + clipDuration, rangeEnd) - Math.max (clipPosition, rangeStart) > MINIMUM_ITEM_LENGTH;
    }


    /**
     * Convert the part of a clip which is visible in the given range of its parent clip. All times
     * are in the time unit of the clip (clipsIsBeats).
     *
     * @param trackChunk The track chunk to which to add the item
     * @param track The track which contains the clip
     * @param clip The clip
     * @param parentClip The parent clip
     * @param parameters The parameters
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @param clipPosition The position of the clip in the content of the parent clip
     * @param clipDuration The duration of the clip
     * @param rangeStart The start of the visible range in the content of the parent clip
     * @param rangeEnd The end of the visible range in the content of the parent clip
     * @param rangePosition The position at which the range starts, relative to the start of the
     *            parent clip
     * @param isFirst True if this is the first item which is created for the clip
     */
    private void convertClipRange (final Chunk trackChunk, final Track track, final Clip clip, final ParentClip parentClip, final Parameters parameters, final boolean clipsIsBeats, final double clipPosition, final double clipDuration, final double rangeStart, final double rangeEnd, final double rangePosition, final boolean isFirst)
    {
        double visibleStart = clipPosition;
        double visibleDuration = clipDuration;
        double cutOffset = 0;

        // Only touch the values if the clip needs to be cut. Otherwise, rounding errors could add
        // notes at the end of looped MIDI clips
        if (clipPosition < rangeStart)
        {
            cutOffset = rangeStart - clipPosition;
            visibleStart = rangeStart;
            visibleDuration -= cutOffset;
        }
        if (clipPosition + clipDuration > rangeEnd)
            visibleDuration = rangeEnd - visibleStart;

        this.convertClipPart (trackChunk, track, clip, parentClip, parameters, clipsIsBeats, rangePosition - rangeStart + visibleStart, visibleDuration, cutOffset, isFirst);
    }


    /**
     * Convert a part of a clip. Since Reaper does not support clips in clips, only the most inner
     * clips are converted to items. All times are in the time unit of the clip (clipsIsBeats).
     *
     * @param trackChunk The track chunk to which to add the items
     * @param track The track which contains the clip
     * @param clip The clip
     * @param parentClip The parent clip
     * @param parameters The parameters
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @param partPosition The position of the part, relative to the start of the parent clip
     * @param partDuration The duration of the part, negative if not known
     * @param cutOffset The length which is cut off from the start of the clip
     * @param isFirst True if this is the first part of the clip which is converted
     */
    private void convertClipPart (final Chunk trackChunk, final Track track, final Clip clip, final ParentClip parentClip, final Parameters parameters, final boolean clipsIsBeats, final double partPosition, final double partDuration, final double cutOffset, final boolean isFirst)
    {
        final boolean isFirstPart = isFirst && parentClip.isFirst;
        final Timeline content = getContent (clip);
        final ParentClip innerParentClip = createParentClip (clip, parentClip, parameters, clipsIsBeats, partPosition, partDuration, cutOffset, isFirstPart);

        if (content instanceof final Clips groupedClips)
        {
            // Clips can be linked, prevent an endless recursion if a clip contains itself
            if (innerParentClip.level > MAXIMUM_CLIP_LEVEL)
                this.notifier.logError ("IDS_NOTIFY_TOO_MANY_NESTED_CLIPS", formatPosition (innerParentClip.position));
            else
                this.convertClips (trackChunk, track, groupedClips, innerParentClip, parameters);
            return;
        }

        if (isLoopedMedia (content, innerParentClip, parameters.tempoMap))
        {
            // Reaper can only loop the whole media file. Therefore, handle the looped content like
            // a
            // clip in a looped parent clip, which creates an item for each pass
            final Clip loopedClip = new Clip ();
            loopedClip.time = 0;
            loopedClip.duration = Double.valueOf (innerParentClip.loopEnd);
            loopedClip.content = content;
            this.convertClip (trackChunk, track, loopedClip, innerParentClip, parameters, innerParentClip.contentIsBeats);
            return;
        }

        this.createItem (trackChunk, clip, parentClip, parameters, clipsIsBeats, partPosition, partDuration, cutOffset, isFirstPart);
    }


    /**
     * Aggregate the info about a clip which contains other clips.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @param parameters The parameters
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @param partPosition The position of the part of the clip, relative to the start of the parent
     *            clip
     * @param partDuration The duration of the part, negative if not known
     * @param cutOffset The length which is cut off from the start of the clip
     * @param isFirst True if this is the first part of the clip which is converted
     * @return The info
     */
    private static ParentClip createParentClip (final Clip clip, final ParentClip parentClip, final Parameters parameters, final boolean clipsIsBeats, final double partPosition, final double partDuration, final double cutOffset, final boolean isFirst)
    {
        final TempoMap tempoMap = parameters.tempoMap;
        final ParentClip result = new ParentClip ();
        result.level = parentClip.level + 1;
        result.isFirst = isFirst;
        result.comment = getClipComment (clip, parentClip);
        result.name = getClipName (clip, parentClip);
        result.color = getClipColor (clip, parentClip);
        result.mute = parentClip.mute || clip.enable != null && !clip.enable.booleanValue ();

        // The absolute position and duration in seconds
        result.position = tempoMap.move (parentClip.position, partPosition, clipsIsBeats);
        if (partDuration >= 0)
            result.duration = tempoMap.convertLength (result.position, partDuration, clipsIsBeats, false);

        result.fadeIn = getFadeIn (clip, parentClip, clipsIsBeats, result.position, parameters);
        result.fadeOut = getFadeOut (clip, parentClip, clipsIsBeats, result.position + result.duration, parameters);

        // Content/reference, playStart, playStop, loopStart, loopEnd use the time unit of the clip
        // content
        result.contentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, clipsIsBeats);
        result.offset = tempoMap.convertLength (result.position, cutOffset, clipsIsBeats, result.contentIsBeats) + (clip.playStart == null ? 0 : clip.playStart.doubleValue ());
        result.loopStart = clip.loopStart == null ? 0 : clip.loopStart.doubleValue ();
        result.loopEnd = clip.loopEnd == null ? -1 : clip.loopEnd.doubleValue ();
        return result;
    }


    /**
     * Get the content of a clip. Linked clips refer to the content of another clip.
     *
     * @param clip The clip
     * @return The content, might be null
     */
    private static Timeline getContent (final Clip clip)
    {
        return clip.content == null ? clip.reference : clip.content;
    }


    /**
     * Check if the content of a clip is audio or video which needs to be looped. The loop has no
     * effect if its end is not reached. Loops of notes are handled when the notes are created.
     *
     * @param content The content of the clip, might be null
     * @param clipInfo The info about the clip
     * @param tempoMap The tempo map
     * @return True if it is looped
     */
    private static boolean isLoopedMedia (final Timeline content, final ParentClip clipInfo, final TempoMap tempoMap)
    {
        if (content == null || isMidiContent (content) || clipInfo.duration <= 0 || clipInfo.loopEnd - clipInfo.loopStart <= MINIMUM_ITEM_LENGTH)
            return false;
        final double contentDuration = tempoMap.convertLength (clipInfo.position, clipInfo.duration, false, clipInfo.contentIsBeats);
        return clipInfo.offset + contentDuration > clipInfo.loopEnd + MINIMUM_ITEM_LENGTH;
    }


    private static String formatPosition (final double seconds)
    {
        return Double.toString (Math.round (seconds * 1000.0) / 1000.0);
    }


    /**
     * Create one item from a clip. All times are in the time unit of the clip (clipsIsBeats).
     *
     * @param trackChunk The track chunk to which to add the item
     * @param clip The clip
     * @param parentClip The parent clip
     * @param parameters The parameters
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @param itemPosition The position of the item, relative to the start of the parent clip
     * @param itemDuration The duration of the item
     * @param cutOffset The length which is cut off from the start of the clip
     * @param isFirst True if this is the first item which is created for the clip
     */
    private void createItem (final Chunk trackChunk, final Clip clip, final ParentClip parentClip, final Parameters parameters, final boolean clipsIsBeats, final double itemPosition, final double itemDuration, final double cutOffset, final boolean isFirst)
    {
        final TempoMap tempoMap = parameters.tempoMap;
        final boolean clipContentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, clipsIsBeats);

        // The absolute position and length of the item in seconds
        final double start = tempoMap.move (parentClip.position, itemPosition, clipsIsBeats);
        final double length = tempoMap.convertLength (start, itemDuration, clipsIsBeats, false);

        // The visible part of the content in the time unit of the content
        final double contentDuration = tempoMap.convertLength (start, itemDuration, clipsIsBeats, clipContentIsBeats);
        final double contentOffset = tempoMap.convertLength (start, cutOffset, clipsIsBeats, clipContentIsBeats) + (clip.playStart == null ? 0 : clip.playStart.doubleValue ());
        final ItemRange itemRange = new ItemRange (start, length, contentOffset, contentDuration, clipContentIsBeats);

        // Notes are written relative to the play start
        final Timeline content = getContent (clip);
        final double itemOffset = isMidiContent (content) ? 0 : getSourceOffset (content, itemRange, tempoMap);
        final double fadeIn = getFadeIn (clip, parentClip, clipsIsBeats, start, parameters);
        final double fadeOut = getFadeOut (clip, parentClip, clipsIsBeats, start + length, parameters);
        final Chunk itemChunk = createClipChunk (trackChunk, getClipName (clip, parentClip), start, length, itemOffset, fadeIn, fadeOut, parentClip.mute || clip.enable != null && !clip.enable.booleanValue ());

        final String color = getClipColor (clip, parentClip);
        if (color != null)
            addNode (itemChunk, ReaperTags.ITEM_COLOR, Integer.toString (this.fromHexColor (color)), "R");

        final String comment = getClipComment (clip, parentClip);
        if (isFirst && comment != null && !comment.isBlank ())
            createNotesChunk (itemChunk, comment, ReaperTags.PROJECT_NOTES);

        final List<Timeline> timelines = new ArrayList<> ();
        if (content instanceof final Lanes lanes)
            timelines.addAll (lanes.lanes);
        else if (content != null)
            timelines.add (content);

        // Notes and MIDI envelopes need to be combined into 1 source
        if (isMidiContent (content))
        {
            this.convertMIDI (trackChunk, itemChunk, parameters, clip, timelines, itemRange, isFirst);
            timelines.removeIf (timeline -> timeline instanceof Notes || isMidiEnvelope (timeline));
        }
        final List<Points> envelopes = isMidiContent (content) ? Collections.emptyList () : removeEnvelopes (timelines, tempoMap, itemRange);
        final double pitch = isMidiContent (content) ? 0 : convertItemExpressions (itemChunk, tempoMap, timelines, itemRange);

        for (final Timeline timeline: timelines)
            this.convertClipContent (itemChunk, timeline, parameters, itemRange, isFirst);

        // The play rate was created with the media file
        final Optional<Node> playRateNode = itemChunk.getChildNode (ReaperTags.ITEM_PLAYRATE);
        if (pitch != 0 && playRateNode.isPresent ())
            playRateNode.get ().getParameters ().set (2, Double.toString (pitch));
        final double playRate = playRateNode.isPresent () ? Double.parseDouble (playRateNode.get ().getParameters ().get (0)) : 1;
        for (final Points envelope: envelopes)
            createTakeEnvelope (itemChunk, tempoMap, envelope, itemRange, playRate);
    }


    /**
     * Find the expressions which change during the item and remove them from the content.
     *
     * @param timelines The content of the clip
     * @param tempoMap The tempo map
     * @param itemRange The range of the item
     * @return The expressions, not more than one of each type
     */
    private static List<Points> removeEnvelopes (final List<Timeline> timelines, final TempoMap tempoMap, final ItemRange itemRange)
    {
        final Map<ExpressionType, Points> envelopes = new EnumMap<> (ExpressionType.class);
        for (final Timeline timeline: timelines)
            if (timeline instanceof final Points points && isItemExpression (points) && !points.points.isEmpty () && getConstantValue (points, tempoMap, itemRange).isEmpty () && points.points.stream ().allMatch (point -> point instanceof final RealPoint realPoint && realPoint.time != null && realPoint.value != null))
                envelopes.putIfAbsent (points.target.expression, points);
        timelines.removeAll (envelopes.values ());
        return new ArrayList<> (envelopes.values ());
    }


    /**
     * Create the volume, panorama or pitch envelope of a take. The positions are in the time of the
     * media file, which means that they are affected by the play rate.
     *
     * @param itemChunk The item chunk
     * @param tempoMap The tempo map
     * @param points The gain, panorama or transpose expression
     * @param itemRange The range of the item
     * @param playRate The play rate of the item
     */
    private static void createTakeEnvelope (final Chunk itemChunk, final TempoMap tempoMap, final Points points, final ItemRange itemRange, final double playRate)
    {
        final String envelopeName;
        final DoubleUnaryOperator valueConverter;
        switch (points.target.expression)
        {
            case GAIN:
                envelopeName = ReaperTags.ITEM_VOLUME_ENVELOPE;
                valueConverter = value -> Math.max (0, value);
                break;

            case PAN:
                envelopeName = ReaperTags.ITEM_PANORAMA_ENVELOPE;
                // The panorama envelope is inverted: 1 is left
                valueConverter = value -> 0 - Math.clamp (value, -1, 1);
                break;

            default:
                envelopeName = ReaperTags.ITEM_PITCH_ENVELOPE;
                valueConverter = value -> value;
                break;
        }

        final Chunk envelopeChunk = addChunk (itemChunk, envelopeName);
        addNode (envelopeChunk, ReaperTags.ENVELOPE_ACTIVE, "1", "-1");
        addNode (envelopeChunk, ReaperTags.ENVELOPE_VISIBLE, "1", "1", "1");
        // 1 = fader scaling, like in all other volume envelopes
        final boolean isVolume = points.target.expression == ExpressionType.GAIN;
        if (isVolume)
            addNode (envelopeChunk, ReaperTags.ENVELOPE_VOLUME_TYPE, "1");

        final boolean isBeats = TimeUtils.updateIsBeats (points, itemRange.contentIsBeats);
        double previousTime = 0;
        RealPoint previous = null;
        // The position of the start of the content
        final double startInBeats = TempoConverter.secondsToBeats (itemRange.start, tempoMap.getTempoChanges ()) - itemRange.contentOffset;
        for (final Point point: addTempoChangePoints (points.points, isBeats && itemRange.contentIsBeats, startInBeats, isVolume, tempoMap))
        {
            final RealPoint realPoint = (RealPoint) point;
            final double position = tempoMap.convertLength (itemRange.start, realPoint.time.doubleValue (), isBeats, itemRange.contentIsBeats) - itemRange.contentOffset;
            final double time = tempoMap.convertLength (itemRange.start, position, itemRange.contentIsBeats, false);

            // Cut the envelope at the start and the end of the item
            if (previous != null && previousTime < 0 && time > 0)
                addTakeEnvelopePoint (envelopeChunk, 0, valueConverter.applyAsDouble (interpolate (previous, realPoint, previousTime, time, 0, isVolume)), previous.interpolation);
            if (previous != null && previousTime < itemRange.length && time > itemRange.length)
                addTakeEnvelopePoint (envelopeChunk, itemRange.length * playRate, valueConverter.applyAsDouble (interpolate (previous, realPoint, previousTime, time, itemRange.length, isVolume)), realPoint.interpolation);
            if (time >= 0 && time <= itemRange.length)
                addTakeEnvelopePoint (envelopeChunk, time * playRate, valueConverter.applyAsDouble (realPoint.value.doubleValue ()), realPoint.interpolation);

            previous = realPoint;
            previousTime = time;
        }
    }


    /**
     * The positions of envelopes are converted from beats to seconds. Add points where the tempo
     * changes, otherwise the values between 2 points would differ.
     *
     * @param points The points of the envelope
     * @param isBeats True if the positions are in beats otherwise seconds
     * @param startInBeats The position of the envelope in beats
     * @param isVolume True if the values are volumes
     * @param tempoMap The tempo map
     * @return The points including the additional ones
     */
    private static List<Point> addTempoChangePoints (final List<Point> points, final boolean isBeats, final double startInBeats, final boolean isVolume, final TempoMap tempoMap)
    {
        final List<TempoChange> tempoChanges = tempoMap.getTempoChanges ();
        if (!isBeats || tempoChanges.size () < 2)
            return points;

        final List<Point> result = new ArrayList<> ();
        for (int i = 0; i < points.size (); i++)
        {
            result.add (points.get (i));
            if (i + 1 == points.size () || !(points.get (i) instanceof final RealPoint point) || !(points.get (i + 1) instanceof final RealPoint next) || point.interpolation != Interpolation.LINEAR || point.time == null || next.time == null || point.value == null || next.value == null || point.value.equals (next.value))
                continue;

            final double start = point.time.doubleValue ();
            final double length = next.time.doubleValue () - start;
            for (final Double position: TempoConverter.getTempoChangePositions (tempoMap.toSeconds (startInBeats + start, true), tempoMap.toSeconds (startInBeats + start + length, true), tempoChanges))
            {
                final double time = TempoConverter.secondsToBeats (position.doubleValue (), tempoChanges) - startInBeats;
                final RealPoint tempoChangePoint = new RealPoint ();
                tempoChangePoint.time = Double.valueOf (time);
                tempoChangePoint.value = Double.valueOf (Conversions.interpolate (point.value.doubleValue (), next.value.doubleValue (), (time - start) / length, isVolume));
                tempoChangePoint.interpolation = Interpolation.LINEAR;
                result.add (tempoChangePoint);
            }
        }
        return result;
    }


    private static void addTakeEnvelopePoint (final Chunk envelopeChunk, final double time, final double value, final Interpolation interpolation)
    {
        addNode (envelopeChunk, ReaperTags.ENVELOPE_POINT, Double.toString (time), Double.toString (value), interpolation == Interpolation.LINEAR ? "0" : "1");
    }


    private static double interpolate (final RealPoint point, final RealPoint next, final double time, final double nextTime, final double position, final boolean isVolume)
    {
        final double value = point.value.doubleValue ();
        if (point.interpolation != Interpolation.LINEAR)
            return value;
        return Conversions.interpolate (value, next.value.doubleValue (), (position - time) / (nextTime - time), isVolume);
    }


    /**
     * Convert the gain, panorama and transpose expressions of an audio clip to the settings of the
     * item. This is only possible if they do not change during the item.
     *
     * @param itemChunk The item chunk
     * @param tempoMap The tempo map
     * @param timelines The content of the clip, all converted expressions are removed
     * @param itemRange The range of the item
     * @return The pitch in semitones, which needs to be set at the play rate
     */
    private static double convertItemExpressions (final Chunk itemChunk, final TempoMap tempoMap, final List<Timeline> timelines, final ItemRange itemRange)
    {
        double volume = 1;
        double panorama = 0;
        double pitch = 0;
        final List<Timeline> converted = new ArrayList<> ();
        for (final Timeline timeline: timelines)
        {
            if (!(timeline instanceof final Points points) || !isItemExpression (points))
                continue;
            if (!points.points.isEmpty ())
            {
                final OptionalDouble value = getConstantValue (points, tempoMap, itemRange);
                if (value.isEmpty ())
                    continue;
                switch (points.target.expression)
                {
                    case GAIN -> volume *= Math.max (0, value.getAsDouble ());
                    case PAN -> panorama = Math.clamp (value.getAsDouble (), -1, 1);
                    default -> pitch += value.getAsDouble ();
                }
            }
            converted.add (points);
        }
        timelines.removeAll (converted);

        if (volume != 1 || panorama != 0)
            addNode (itemChunk, ReaperTags.ITEM_VOLUME_PAN, Double.toString (volume), Double.toString (panorama), "1", "-1");
        return pitch;
    }


    /**
     * Check if an envelope is an expression which is available as a setting of an item.
     *
     * @param points The envelope
     * @return True if it is gain, panorama or transpose in a supported unit
     */
    private static boolean isItemExpression (final Points points)
    {
        if (points.target == null || points.target.expression == null)
            return false;
        return switch (points.target.expression)
        {
            case GAIN, PAN -> points.unit == null || points.unit == Unit.LINEAR;
            case TRANSPOSE -> points.unit == null || points.unit == Unit.SEMITONES;
            default -> false;
        };
    }


    /**
     * Get the value of an expression if it does not change in the visible part of the clip content.
     *
     * @param points The expression, must have at least 1 point
     * @param tempoMap The tempo map
     * @param itemRange The range of the item
     * @return The value or empty if it changes
     */
    private static OptionalDouble getConstantValue (final Points points, final TempoMap tempoMap, final ItemRange itemRange)
    {
        final boolean isBeats = TimeUtils.updateIsBeats (points, itemRange.contentIsBeats);
        final double start = itemRange.contentOffset;
        final double end = start + itemRange.contentDuration;

        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;
        double previousPosition = 0;
        RealPoint previous = null;
        for (final Point point: points.points)
        {
            if (!(point instanceof final RealPoint realPoint) || realPoint.time == null || realPoint.value == null)
                return OptionalDouble.empty ();
            final double position = tempoMap.convertLength (itemRange.start, realPoint.time.doubleValue (), isBeats, itemRange.contentIsBeats);
            final double value = realPoint.value.doubleValue ();

            // The value of the first point is also valid before it
            if (previous == null && position > start)
            {
                minimum = Math.min (minimum, value);
                maximum = Math.max (maximum, value);
            }
            // Check the part between 2 points, points at the borders have no effect
            else if (previous != null && position > start + NOTE_TOLERANCE && previousPosition < end - NOTE_TOLERANCE && position - previousPosition > NOTE_TOLERANCE)
            {
                final double previousValue = previous.value.doubleValue ();
                final boolean isLinear = previous.interpolation == Interpolation.LINEAR;
                minimum = Math.min (minimum, isLinear ? Math.min (previousValue, value) : previousValue);
                maximum = Math.max (maximum, isLinear ? Math.max (previousValue, value) : previousValue);
            }
            previous = realPoint;
            previousPosition = position;
        }
        if (previous != null && previousPosition < end - NOTE_TOLERANCE)
        {
            minimum = Math.min (minimum, previous.value.doubleValue ());
            maximum = Math.max (maximum, previous.value.doubleValue ());
        }
        return maximum - minimum < NOTE_TOLERANCE ? OptionalDouble.of (minimum) : OptionalDouble.empty ();
    }


    private void convertClipContent (final Chunk itemChunk, final Timeline content, final Parameters parameters, final ItemRange itemRange, final boolean isFirst)
    {
        switch (content)
        {
            case final MediaFile media -> this.convertMedia (itemChunk, parameters, media, 1);
            case final Warps warps when warps.content instanceof final MediaFile media && isStretched (warps.events) -> {
                this.convertMedia (itemChunk, parameters, media, 1);
                addStretchMarkers (itemChunk, warps, itemRange, parameters.tempoMap);
            }
            case final Warps warps when warps.content instanceof MediaFile -> this.convertWarps (itemChunk, parameters, warps, itemRange.contentIsBeats, itemRange.start, itemRange.length);
            case final Warps warps when isFirst -> this.notifier.logError ("IDS_NOTIFY_WARPS_NOT_CONVERTED", warps.content == null ? "?" : warps.content.getClass ().getSimpleName ());
            case final Warps _ -> {
                // Report unsupported content only once and not for each pass of a loop
            }
            default -> {
                // Report unsupported content only once and not for each pass of a loop
                if (!isFirst)
                    return;
                if (content instanceof final Points points && points.target != null && points.target.expression != null)
                    this.notifier.logError (IDS_NOTIFY_UNSUPPORTED_ENVELOPE, points.target.expression.name ());
                else
                    this.notifier.logError ("IDS_NOTIFY_UNSUPPORTED_CLIP_TYPE", content.getClass ().getName ());
            }
        }
    }


    /**
     * Get the name of a clip. If it has none the name of the parent clip is used, since only the
     * most inner clips are created in Reaper.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @return The name, might be null
     */
    private static String getClipName (final Clip clip, final ParentClip parentClip)
    {
        return clip.name == null || clip.name.isBlank () ? parentClip.name : clip.name;
    }


    /**
     * Get the color of a clip. If it has none the color of the parent clip is used.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @return The color, might be null
     */
    private static String getClipColor (final Clip clip, final ParentClip parentClip)
    {
        return clip.color == null || clip.color.isBlank () ? parentClip.color : clip.color;
    }


    /**
     * Get the comment of a clip. If it has none the comment of the parent clip is used.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @return The comment, might be null
     */
    private static String getClipComment (final Clip clip, final ParentClip parentClip)
    {
        return clip.comment == null || clip.comment.isBlank () ? parentClip.comment : clip.comment;
    }


    /**
     * Get the fade-in of a clip. If the clip starts together with its parent clip, the fade-in of
     * the parent clip is considered as well.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @param start The absolute start of the clip
     * @param parameters The parameters
     * @return The length of the fade-in
     */
    private static double getFadeIn (final Clip clip, final ParentClip parentClip, final boolean clipsIsBeats, final double start, final Parameters parameters)
    {
        final double fadeIn = clip.fadeInTime == null ? 0 : parameters.tempoMap.convertLength (start, clip.fadeInTime.doubleValue (), isFadeInBeats (clip, clipsIsBeats), false);
        return parentClip.fadeIn > 0 && Math.abs (start - parentClip.position) < FADE_TOLERANCE ? Math.max (fadeIn, parentClip.fadeIn) : fadeIn;
    }


    /**
     * Get the fade-out of a clip. If the clip ends together with its parent clip, the fade-out of
     * the parent clip is considered as well.
     *
     * @param clip The clip
     * @param parentClip The parent clip
     * @param clipsIsBeats True if the time base of the clip is in beats
     * @param end The absolute end of the clip
     * @param parameters The parameters
     * @return The length of the fade-out
     */
    private static double getFadeOut (final Clip clip, final ParentClip parentClip, final boolean clipsIsBeats, final double end, final Parameters parameters)
    {
        // Go backwards from the end
        final double fadeOut = clip.fadeOutTime == null ? 0 : -parameters.tempoMap.convertLength (end, -clip.fadeOutTime.doubleValue (), isFadeInBeats (clip, clipsIsBeats), false);
        return parentClip.fadeOut > 0 && Math.abs (end - parentClip.position - parentClip.duration) < FADE_TOLERANCE ? Math.max (fadeOut, parentClip.fadeOut) : fadeOut;
    }


    private static boolean isFadeInBeats (final Clip clip, final boolean clipsIsBeats)
    {
        return clip.fadeTimeUnit == null ? clipsIsBeats : clip.fadeTimeUnit == TimeUnit.BEATS;
    }


    /**
     * Check if the content of a clip are notes or MIDI envelopes, which might be wrapped in lanes.
     *
     * @param content The content of the clip
     * @return True if it contains MIDI data
     */
    private static boolean isMidiContent (final Timeline content)
    {
        if (!(content instanceof final Lanes lanes))
            return content instanceof Notes || isMidiEnvelope (content);

        boolean hasEnvelope = false;
        for (final Timeline timeline: lanes.lanes)
        {
            if (timeline instanceof Notes)
                return true;
            if (timeline instanceof MediaFile || timeline instanceof Warps)
                return false;
            hasEnvelope |= isMidiEnvelope (timeline);
        }
        return hasEnvelope;
    }


    /**
     * Check if a timeline is an envelope which can be converted to MIDI events.
     *
     * @param timeline The timeline, might be null
     * @return True if it can be converted
     */
    private static boolean isMidiEnvelope (final Timeline timeline)
    {
        if (!(timeline instanceof final Points points) || points.target == null || points.target.expression == null)
            return false;
        return switch (points.target.expression)
        {
            case CHANNEL_CONTROLLER -> points.target.controller != null;
            case POLY_PRESSURE -> points.target.key != null;
            case CHANNEL_PRESSURE, PITCH_BEND, PROGRAM_CHANGE -> true;
            default -> false;
        };
    }


    private static Chunk createClipChunk (final Chunk trackChunk, final String clipName, final double start, final double duration, final double offset, final double fadeIn, final double fadeOut, final boolean mute)
    {
        final Chunk itemChunk = addChunk (trackChunk, ReaperTags.CHUNK_ITEM);
        if (clipName != null)
            addNode (itemChunk, ReaperTags.ITEM_NAME, clipName);
        if (mute)
            addNode (itemChunk, ReaperTags.ITEM_MUTE, "1");

        addNode (itemChunk, ReaperTags.ITEM_POSITION, Double.toString (start));
        addNode (itemChunk, ReaperTags.ITEM_LENGTH, Double.toString (duration));
        addNode (itemChunk, ReaperTags.ITEM_SAMPLE_OFFSET, Double.toString (offset));

        // FADEIN 1 0 0 1 0 0 0 - 2nd parameter is fade-in time in seconds
        addNode (itemChunk, ReaperTags.ITEM_FADEIN, "1", Double.toString (fadeIn), "0");

        // FADEOUT 1 0 0 1 0 0 0 - 2nd parameter is fade-in time in seconds
        addNode (itemChunk, ReaperTags.ITEM_FADEOUT, "1", Double.toString (fadeOut), "0");
        return itemChunk;
    }


    /**
     * Converts a warped audio clip. Can only handle simple Warps with one warp marker at the
     * beginning and one at the end of the audio clip.
     *
     * @param itemChunk The item chunk
     * @param parameters The parameters to add to the node
     * @param warps The warps information with an audio file and several warp events
     * @param sourceIsBeats True if the time is in beats otherwise in seconds
     * @param start The absolute start of the item in seconds
     * @param length The length of the item in seconds, 0 if not known
     */
    private void convertWarps (final Chunk itemChunk, final Parameters parameters, final Warps warps, final boolean sourceIsBeats, final double start, final double length)
    {
        final boolean warpsTimeIsBeats = TimeUtils.updateIsBeats (warps, sourceIsBeats);
        final boolean contentTimeIsBeats = TimeUtils.updateWarpsTimeIsBeats (warps, warpsTimeIsBeats);
        final double playrate = this.calcPlayrate (warps.events, warpsTimeIsBeats, contentTimeIsBeats, parameters, start, length);
        if (warps.content instanceof final Audio audio)
            this.convertMedia (itemChunk, parameters, audio, playrate);
        else if (warps.content instanceof final Video video)
            this.convertMedia (itemChunk, parameters, video, playrate);
    }


    /**
     * Check if there are only 2 warp events and the first one is at the beginning.
     *
     * @param events The warp events
     * @return True if it can be converted to a play rate
     */
    private static boolean isSimpleWarp (final List<Warp> events)
    {
        return events.size () == 2 && events.get (0).time == 0 && events.get (0).contentTime == 0;
    }


    /**
     * Get the position in the media file at which an item starts. It is in the time of the media
     * file, which means that it is not affected by the play rate.
     *
     * @param content The content of the clip
     * @param itemRange The range of the item
     * @param tempoMap The tempo map
     * @return The offset in seconds
     */
    private static double getSourceOffset (final Timeline content, final ItemRange itemRange, final TempoMap tempoMap)
    {
        Timeline media = content;
        if (content instanceof final Lanes lanes)
            for (final Timeline timeline: lanes.lanes)
                if (timeline instanceof Warps)
                    media = timeline;

        if (media instanceof final Warps warps && isSimpleWarp (warps.events) && warps.events.get (1).time > 0)
        {
            final Warp warpEnd = warps.events.get (1);
            final boolean warpsTimeIsBeats = TimeUtils.updateIsBeats (warps, itemRange.contentIsBeats);
            final boolean contentTimeIsBeats = TimeUtils.updateWarpsTimeIsBeats (warps, warpsTimeIsBeats);
            final double offset = tempoMap.convertLength (itemRange.start, itemRange.contentOffset, itemRange.contentIsBeats, warpsTimeIsBeats);
            final double contentLength = tempoMap.convertLength (itemRange.start, warpEnd.contentTime, contentTimeIsBeats, false);
            return offset * contentLength / warpEnd.time;
        }

        if (media instanceof final Warps warps && isStretched (warps.events))
            return getSourcePosition (warps, itemRange, tempoMap, itemRange.contentOffset);

        return tempoMap.convertLength (itemRange.start, itemRange.contentOffset, itemRange.contentIsBeats, false);
    }


    /**
     * Check if the speed of the media changes, which is converted to stretch markers. Simple warps
     * are converted to a play rate instead.
     *
     * @param events The warp events
     * @return True if there are several warps which can be converted
     */
    private static boolean isStretched (final List<Warp> events)
    {
        if (events.size () < 2 || isSimpleWarp (events))
            return false;
        for (int i = 1; i < events.size (); i++)
            if (events.get (i).time <= events.get (i - 1).time || events.get (i).contentTime <= events.get (i - 1).contentTime)
                return false;
        return true;
    }


    /**
     * Get the position in the media file which is played at a position of the clip content. The
     * first and last segment are extended if the position is outside of the warp events.
     *
     * @param warps The warps, must have at least 2 events
     * @param itemRange The range of the item
     * @param tempoMap The tempo map
     * @param position The position in the content in the time unit of the content
     * @return The position in the media file in seconds
     */
    private static double getSourcePosition (final Warps warps, final ItemRange itemRange, final TempoMap tempoMap, final double position)
    {
        final boolean warpsTimeIsBeats = TimeUtils.updateIsBeats (warps, itemRange.contentIsBeats);
        final boolean contentTimeIsBeats = TimeUtils.updateWarpsTimeIsBeats (warps, warpsTimeIsBeats);
        final double warpPosition = tempoMap.convertLength (itemRange.start, position, itemRange.contentIsBeats, warpsTimeIsBeats);

        int index = 1;
        while (index < warps.events.size () - 1 && warps.events.get (index).time < warpPosition)
            index++;
        final Warp segmentStart = warps.events.get (index - 1);
        final Warp segmentEnd = warps.events.get (index);
        final double factor = (warpPosition - segmentStart.time) / (segmentEnd.time - segmentStart.time);
        final double contentTime = segmentStart.contentTime + factor * (segmentEnd.contentTime - segmentStart.contentTime);
        return tempoMap.convertLength (itemRange.start, contentTime, contentTimeIsBeats, false);
    }


    /**
     * Convert the warps in the visible part of a clip to stretch markers. There is always one at
     * the start and one at the end of the item. The play rate of the item must be 1 since it
     * changes the positions of the markers.
     *
     * @param itemChunk The item chunk
     * @param warps The warps
     * @param itemRange The range of the item
     * @param tempoMap The tempo map
     */
    private static void addStretchMarkers (final Chunk itemChunk, final Warps warps, final ItemRange itemRange, final TempoMap tempoMap)
    {
        final boolean warpsTimeIsBeats = TimeUtils.updateIsBeats (warps, itemRange.contentIsBeats);

        // The positions of the markers in the item (seconds) and in the clip content
        final NavigableMap<Double, Double> positions = new TreeMap<> ();
        for (final Warp warp: warps.events)
        {
            final double position = tempoMap.convertLength (itemRange.start, warp.time, warpsTimeIsBeats, itemRange.contentIsBeats);
            final double time = tempoMap.convertLength (itemRange.start, position - itemRange.contentOffset, itemRange.contentIsBeats, false);
            positions.put (Double.valueOf (time), Double.valueOf (position));
        }
        // The speed of the media also changes with the tempo
        if (warpsTimeIsBeats)
            for (final TempoChange tempoChange: tempoMap.getTempoChanges ())
            {
                final double time = tempoChange.getTime () - itemRange.start;
                if (time > 0 && time < itemRange.length)
                    positions.put (Double.valueOf (time), Double.valueOf (itemRange.contentOffset + tempoMap.convertLength (itemRange.start, time, false, itemRange.contentIsBeats)));
            }

        final List<String> parameters = new ArrayList<> ();
        addStretchMarker (parameters, 0, getSourcePosition (warps, itemRange, tempoMap, itemRange.contentOffset));
        for (final Map.Entry<Double, Double> entry: positions.entrySet ())
        {
            final double time = entry.getKey ().doubleValue ();
            if (time > MINIMUM_ITEM_LENGTH && time < itemRange.length - MINIMUM_ITEM_LENGTH)
                addStretchMarker (parameters, time, getSourcePosition (warps, itemRange, tempoMap, entry.getValue ().doubleValue ()));
        }
        addStretchMarker (parameters, itemRange.length, getSourcePosition (warps, itemRange, tempoMap, itemRange.contentOffset + itemRange.contentDuration));
        addNode (itemChunk, ReaperTags.ITEM_STRETCH_MARKERS, parameters.toArray (new String [parameters.size ()]));
    }


    private static void addStretchMarker (final List<String> parameters, final double position, final double sourcePosition)
    {
        // The markers are separated by a plus sign
        if (!parameters.isEmpty ())
            parameters.add ("+");
        parameters.add (String.format (Locale.US, "%.9f", Double.valueOf (position)));
        parameters.add (String.format (Locale.US, "%.9f", Double.valueOf (sourcePosition)));
        // No slope
        parameters.add ("0");
        parameters.add ("1");
    }


    /**
     * Calculate the play rate of the media item in Reaper from the a list of warp events. Since
     * there is only one play rate the logic takes only the first 2 warp events into account.
     *
     * @param events The warp events
     * @param sourceIsBeats True if the time is in beats otherwise in seconds
     * @param contentTimeIsBeats True if the time of the warped content is in beats otherwise in
     *            seconds
     * @param parameters The parameters to add to the node
     * @param start The absolute start of the item in seconds
     * @param length The length of the item in seconds, 0 if not known
     * @return The play rate (1 = normal playback, < 1 slower, > 1 faster)
     */
    private double calcPlayrate (final List<Warp> events, final boolean sourceIsBeats, final boolean contentTimeIsBeats, final Parameters parameters, final double start, final double length)
    {
        // Can only map a simple warp to one play rate
        if (!isSimpleWarp (events))
        {
            this.notifier.logError ("IDS_NOTIFY_CAN_ONLY_MAP_SIMPLE_WARP");
            return 1;
        }

        // Calculate play rate from the 2nd, if there are more warps the result will also not be
        // correct
        final Warp warp2 = events.get (1);
        double duration = parameters.tempoMap.convertLength (start, warp2.time, sourceIsBeats, false);
        if (sourceIsBeats && length > 0)
        {
            // The item can only have one play rate, therefore use the average tempo of the item.
            // Tempo changes after the end of the item must have no effect
            duration = warp2.time * length / parameters.tempoMap.convertLength (start, length, false, true);
            if (!parameters.tempoMap.isConstant (start, start + length))
                this.notifier.logError ("IDS_NOTIFY_WARP_WITH_TEMPO_CHANGE", Double.toString (Math.round (start * 1000.0) / 1000.0));
        }
        final double contentTime = parameters.tempoMap.convertLength (start, warp2.contentTime, contentTimeIsBeats, false);
        return contentTime / duration;
    }


    /**
     * Convert an audio or video clip.
     *
     * @param itemChunk The item chunk
     * @param parameters The parameters to add to the node
     * @param media The media file
     * @param playRate The play rate of the media item
     */
    private void convertMedia (final Chunk itemChunk, final Parameters parameters, final MediaFile media, final double playRate)
    {
        if (media.file == null || media.file.path == null || media.file.path.isBlank ())
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", String.valueOf (media.file == null ? null : media.file.path));
            return;
        }

        final String filename = media.file.path;
        final String outputName = createMediaFileName (parameters, filename);

        final boolean preservePitch = !(media instanceof final Audio audio) || !ReaperTags.ALGORITHM_REPITCH.equals (audio.algorithm);

        // field 1, float, play rate
        // field 2, integer (boolean), preserve pitch while changing rate
        // field 3, float, pitch adjust, in semitones.cents
        // field 4, integer, pitch shifting/time stretch mode and preset: -1 is project default
        addNode (itemChunk, ReaperTags.ITEM_PLAYRATE, String.format (Locale.US, "%.6f", Double.valueOf (playRate)), preservePitch ? "1" : "0", "0.000", "-1");

        final String extension = filename.substring (filename.lastIndexOf (".") + 1).toLowerCase (Locale.ROOT);
        final String sourceType = media instanceof Video ? ReaperTags.SOURCE_TYPE_VIDEO : MEDIA_FILE_TYPES.getOrDefault (extension, "WAVE");
        final Chunk sourceChunk = addChunk (itemChunk, ReaperTags.CHUNK_ITEM_SOURCE, sourceType);
        addNode (sourceChunk, ReaperTags.SOURCE_FILE, outputName);
    }


    /**
     * Get the name for a media file in the output folder. Since all files are stored in 1 folder,
     * files with the same name from different folders need to be renamed.
     *
     * @param parameters The parameters
     * @param mediaFilePath The path of the source file
     * @return The name of the file
     */
    private static String createMediaFileName (final Parameters parameters, final String mediaFilePath)
    {
        // Upper and lower case is identical on Windows and macOS
        return parameters.mediaFileNames.computeIfAbsent (mediaFilePath, path -> UniqueName.create (new File (path).getName (), name -> parameters.instrumentWriter.isUsed (name) || parameters.mediaFileNames.values ().stream ().anyMatch (name::equalsIgnoreCase)));
    }


    /**
     * Convert a MIDI clip.
     *
     * @param trackChunk The track chunk which contains the item
     * @param itemChunk The Reaper item chunk
     * @param parameters The parameters
     * @param clip The clip
     * @param timelines The content of the clip, only notes and MIDI envelopes are converted
     * @param itemRange The range of the item
     * @param isFirst True if this is the first item which is created for the clip
     */
    private void convertMIDI (final Chunk trackChunk, final Chunk itemChunk, final Parameters parameters, final Clip clip, final List<Timeline> timelines, final ItemRange itemRange, final boolean isFirst)
    {
        final TempoMap tempoMap = parameters.tempoMap;
        final Chunk sourceChunk = addChunk (itemChunk, ReaperTags.CHUNK_ITEM_SOURCE, "MIDI");

        // Reaper can only loop the whole clip therefore notes are 'printed' below
        addNode (itemChunk, ReaperTags.ITEM_LOOP, "0");

        addNode (sourceChunk, ReaperTags.SOURCE_HASDATA, "1", "960", "QN");

        final List<ReaperMidiEvent> events = new ArrayList<> ();

        // The play start (offset) and the loop are in the time of the clip content, the notes are
        // written relative to the start of the item
        final double duration = itemRange.contentDuration;
        double playStart = itemRange.contentOffset;
        final double loopStart = clip.loopStart == null ? 0 : clip.loopStart.doubleValue ();
        final double loopEnd = clip.loopEnd == null ? 0 : clip.loopEnd.doubleValue ();
        final double loopDuration = loopEnd - loopStart;

        if (clip.loopStart == null || clip.loopEnd == null || loopDuration <= 0)
            // Not looped: the visible range of the content starts at the play start
            addMidiEvents (events, tempoMap, timelines, itemRange, playStart, playStart + duration, -playStart);
        else
        {
            // A play start behind the loop end starts inside of a later loop pass
            if (playStart >= loopEnd)
                playStart = loopStart + (playStart - loopEnd) % loopDuration;

            // First pass: from the play start (which might be before the loop) to the loop end
            addMidiEvents (events, tempoMap, timelines, itemRange, playStart, loopEnd, -playStart);

            // All following passes repeat the loop until the end of the clip
            for (double position = loopEnd - playStart; position < duration - NOTE_TOLERANCE; position += loopDuration)
                addMidiEvents (events, tempoMap, timelines, itemRange, loopStart, loopEnd, position - loopStart);
        }

        // Some DAWs store the MIDI envelopes on the track and not in the clips
        final double lengthInBeats = tempoMap.convertLength (itemRange.start, itemRange.length, false, true);
        for (final Automation automation: parameters.midiEnvelopes.getOrDefault (trackChunk, Collections.emptyList ()))
        {
            final List<MidiPoint> midiPoints = new ArrayList<> ();
            for (final Point point: automation.points.points)
                if (point.time != null)
                {
                    final double position = tempoMap.toSeconds (point.time.doubleValue (), automation.isBeats) - itemRange.start;
                    addMidiPoint (midiPoints, point, automation.points, tempoMap.convertLength (itemRange.start, position, false, true));
                }
            addEnvelopeEvents (events, automation.points.target, midiPoints, 0, lengthInBeats);
        }
        parameters.midiItems.computeIfAbsent (trackChunk, _ -> new ArrayList<> ()).add (itemRange);

        if (isFirst)
            this.logNoteExpressions (timelines);

        addNotesToChunk (itemRange.length, sourceChunk, events);
    }


    /**
     * Log all expressions of single notes which cannot be converted to MIDI events. Each one is
     * only logged once per clip.
     *
     * @param timelines The content of the clip
     */
    private void logNoteExpressions (final List<Timeline> timelines)
    {
        final Set<String> expressions = new TreeSet<> ();
        for (final Timeline timeline: timelines)
            if (timeline instanceof final Notes notes)
                for (final Note note: notes.notes)
                    for (final Points points: getNoteEnvelopes (note))
                        if (points.target.expression != ExpressionType.PRESSURE && points.target.expression != ExpressionType.POLY_PRESSURE)
                            expressions.add (points.target.expression.name ());
        for (final String expression: expressions)
            this.notifier.logError (IDS_NOTIFY_UNSUPPORTED_ENVELOPE, expression);
    }


    /**
     * Get all expression envelopes of a single note.
     *
     * @param note The note
     * @return The envelopes which contain points
     */
    private static List<Points> getNoteEnvelopes (final Note note)
    {
        final List<Points> result = new ArrayList<> ();
        final List<Timeline> timelines = note.content instanceof final Lanes lanes ? lanes.lanes : note.content == null ? Collections.emptyList () : Collections.singletonList (note.content);
        for (final Timeline timeline: timelines)
            if (timeline instanceof final Points points && points.target != null && points.target.expression != null && !points.points.isEmpty ())
                result.add (points);
        return result;
    }


    /**
     * Add the events of all notes and MIDI envelopes in the given range of the clip content.
     *
     * @param events Where to add the events
     * @param tempoMap The tempo map
     * @param timelines The content of the clip
     * @param itemRange The range of the item
     * @param rangeStart The start of the range in the clip content
     * @param rangeEnd The end of the range in the clip content
     * @param shift The value to add to a position in the clip content to get the position in the
     *            item
     */
    private static void addMidiEvents (final List<ReaperMidiEvent> events, final TempoMap tempoMap, final List<Timeline> timelines, final ItemRange itemRange, final double rangeStart, final double rangeEnd, final double shift)
    {
        for (final Timeline timeline: timelines)
            if (timeline instanceof final Notes notes)
                addNoteEvents (events, tempoMap, notes, itemRange, rangeStart, rangeEnd, shift);
            else if (isMidiEnvelope (timeline) && timeline instanceof final Points points)
            {
                final boolean isBeats = TimeUtils.updateIsBeats (points, itemRange.contentIsBeats);
                final List<MidiPoint> midiPoints = new ArrayList<> ();
                for (final Point point: points.points)
                    if (point.time != null)
                    {
                        final double position = tempoMap.convertLength (itemRange.start, point.time.doubleValue (), isBeats, itemRange.contentIsBeats) + shift;
                        addMidiPoint (midiPoints, point, points, tempoMap.convertLength (itemRange.start, position, itemRange.contentIsBeats, true));
                    }
                final double start = tempoMap.convertLength (itemRange.start, Math.max (0, rangeStart + shift), itemRange.contentIsBeats, true);
                final double end = tempoMap.convertLength (itemRange.start, Math.min (rangeEnd + shift, itemRange.contentDuration), itemRange.contentIsBeats, true);
                addEnvelopeEvents (events, points.target, midiPoints, start, end);
            }
    }


    /**
     * Convert the value of an envelope point to a MIDI value.
     *
     * @param midiPoints Where to add the converted point
     * @param point The point to convert
     * @param points The envelope which contains the point
     * @param position The position in the item in beats
     */
    private static void addMidiPoint (final List<MidiPoint> midiPoints, final Point point, final Points points, final double position)
    {
        final boolean isPitchBend = points.target.expression == ExpressionType.PITCH_BEND;
        final int maximum = isPitchBend ? MAXIMUM_PITCH_BEND : MAXIMUM_MIDI_VALUE;
        if (point instanceof final RealPoint realPoint && realPoint.value != null)
        {
            final double normalizedValue = realPoint.value.doubleValue () / (points.unit == Unit.PERCENT ? 100 : 1);
            final double value = isPitchBend ? Conversions.normalizedToPitchBend (normalizedValue) : normalizedValue * maximum;
            midiPoints.add (new MidiPoint (position, Math.clamp (value, 0, maximum), realPoint.interpolation == Interpolation.LINEAR));
        }
        // ProjectConverter up to version 1.2.14 did write the MIDI values
        else if (point instanceof final IntegerPoint integerPoint && integerPoint.value != null)
            midiPoints.add (new MidiPoint (position, Math.clamp (integerPoint.value.doubleValue (), 0, maximum), false));
    }


    /**
     * Add the MIDI events for an envelope in the given range. All positions are in beats relative
     * to the start of the item.
     *
     * @param events Where to add the events
     * @param target The target of the envelope
     * @param points The points of the envelope
     * @param start The start of the range
     * @param end The end of the range
     */
    private static void addEnvelopeEvents (final List<ReaperMidiEvent> events, final AutomationTarget target, final List<MidiPoint> points, final double start, final double end)
    {
        // Only keep the last value if there are several ones at the same position
        final NavigableMap<Long, Integer> values = new TreeMap<> ();
        final long startTick = Math.round (start * TICKS_PER_QUARTER_NOTE);
        final long endTick = Math.round (end * TICKS_PER_QUARTER_NOTE);

        for (int i = 0; i < points.size (); i++)
        {
            final MidiPoint point = points.get (i);
            final MidiPoint next = i + 1 < points.size () ? points.get (i + 1) : null;
            final long tick = Math.round (point.position * TICKS_PER_QUARTER_NOTE);
            final long nextTick = next == null ? Long.MAX_VALUE : Math.round (next.position * TICKS_PER_QUARTER_NOTE);
            if (nextTick <= startTick || tick >= endTick)
                continue;

            // There is always a value at the start of the range if the envelope starts before it
            final long firstTick = Math.max (tick, startTick);
            final boolean isRamp = point.isLinear && next != null && next.value != point.value;
            int previous = (int) Math.round (isRamp ? interpolate (point, next, firstTick) : point.value);
            values.put (Long.valueOf (firstTick), Integer.valueOf (previous));
            if (!isRamp)
                continue;

            for (long position = firstTick + RAMP_RESOLUTION; position < Math.min (nextTick, endTick); position += RAMP_RESOLUTION)
            {
                final int value = (int) Math.round (interpolate (point, next, position));
                if (value != previous)
                    values.put (Long.valueOf (position), Integer.valueOf (value));
                previous = value;
            }
        }

        final int channel = target.channel == null ? 0 : Math.clamp (target.channel.intValue (), 0, 15);
        for (final Map.Entry<Long, Integer> entry: values.entrySet ())
        {
            final long position = entry.getKey ().longValue ();
            final int value = entry.getValue ().intValue ();
            events.add (switch (target.expression)
            {
                case CHANNEL_CONTROLLER -> new ReaperMidiEvent (position, channel, 0xB0, target.controller.intValue () & 0x7F, value);
                case PROGRAM_CHANGE -> new ReaperMidiEvent (position, channel, 0xC0, value, 0);
                case CHANNEL_PRESSURE -> new ReaperMidiEvent (position, channel, 0xD0, value, 0);
                case PITCH_BEND -> new ReaperMidiEvent (position, channel, 0xE0, value & 0x7F, value >> 7);
                // Polyphonic aftertouch
                default -> new ReaperMidiEvent (position, channel, 0xA0, target.key.intValue () & 0x7F, value);
            });
        }
    }


    private static double interpolate (final MidiPoint point, final MidiPoint next, final long tick)
    {
        final double length = next.position - point.position;
        if (length <= 0)
            return next.value;
        final double position = Math.clamp ((tick / (double) TICKS_PER_QUARTER_NOTE - point.position) / length, 0, 1);
        return point.value + position * (next.value - point.value);
    }


    /**
     * Add the note on and off events for all notes which start in the given range of the clip
     * content. Notes are cut at the end of the range and at the end of the item. All times are in
     * the time unit of the clip content.
     *
     * @param events Where to add the events
     * @param tempoMap The tempo map
     * @param notes The notes of the clip
     * @param itemRange The range of the item
     * @param rangeStart The start of the range in the clip content
     * @param rangeEnd The end of the range in the clip content
     * @param shift The value to add to a position in the clip content to get the position in the
     *            item
     */
    private static void addNoteEvents (final List<ReaperMidiEvent> events, final TempoMap tempoMap, final Notes notes, final ItemRange itemRange, final double rangeStart, final double rangeEnd, final double shift)
    {
        final double itemDuration = itemRange.contentDuration;
        for (final Note note: notes.notes)
        {
            final double noteStart = note.time.doubleValue ();
            if (noteStart < rangeStart - NOTE_TOLERANCE || noteStart >= rangeEnd - NOTE_TOLERANCE)
                continue;
            final double itemPosition = Math.max (0, noteStart + shift);
            if (itemPosition >= itemDuration - NOTE_TOLERANCE)
                continue;
            final double noteEnd = Math.min (Math.min (noteStart + note.duration.doubleValue (), rangeEnd) + shift, itemDuration);

            // Notes need to be in beats in Reaper!
            final double startInBeats = tempoMap.convertLength (itemRange.start, itemPosition, itemRange.contentIsBeats, true);
            final double endInBeats = tempoMap.convertLength (itemRange.start, noteEnd, itemRange.contentIsBeats, true);
            createNoteEvent (events, note, startInBeats, endInBeats - startInBeats);

            // The positions of the expressions are relative to the start of the note
            for (final Points points: getNoteEnvelopes (note))
                if (points.target.expression == ExpressionType.PRESSURE || points.target.expression == ExpressionType.POLY_PRESSURE)
                {
                    final boolean isBeats = TimeUtils.updateIsBeats (points, itemRange.contentIsBeats);
                    final List<MidiPoint> midiPoints = new ArrayList<> ();
                    for (final Point point: points.points)
                        if (point.time != null)
                            addMidiPoint (midiPoints, point, points, startInBeats + tempoMap.convertLength (itemRange.start, point.time.doubleValue (), isBeats, true));
                    final AutomationTarget target = new AutomationTarget ();
                    target.expression = ExpressionType.POLY_PRESSURE;
                    target.channel = Integer.valueOf (note.channel);
                    target.key = Integer.valueOf (note.key);
                    addEnvelopeEvents (events, target, midiPoints, startInBeats, endInBeats);
                }
        }
    }


    /**
     * Get the order of events which are at the same position. If a note ends where the next one
     * starts, the end must be first. Controllers must be set before a note starts but the
     * polyphonic aftertouch belongs to a playing note.
     *
     * @param event The event
     * @return The order
     */
    private static int getEventOrder (final ReaperMidiEvent event)
    {
        return switch (event.getCode ())
        {
            case 0x80 -> 0;
            case 0x90 -> 2;
            case 0xA0 -> 3;
            default -> 1;
        };
    }


    private static void addNotesToChunk (final double clipDuration, final Chunk sourceChunk, final List<ReaperMidiEvent> events)
    {
        // Reaper stores MIDI events not by absolute positions but by relative offsets to the
        // previous event!

        // First, sort the events by their time position
        events.sort (Comparator.comparingLong (ReaperMidiEvent::getPosition).thenComparingInt (ReaperProjectDestination::getEventOrder));

        // Second, calculate the offsets between the events from their position
        long lastPosition = 0;
        for (final ReaperMidiEvent event: events)
        {
            final long currentPosition = event.getPosition ();
            event.setOffset (currentPosition - lastPosition);
            lastPosition = currentPosition;
            sourceChunk.addChildNode (event.toNode ());
        }

        // Add padding from the last note till the end of the clip with: "E 480 b0 7b 00"
        final long padding = (long) ((clipDuration - lastPosition) * TICKS_PER_QUARTER_NOTE);
        final ReaperMidiEvent event = new ReaperMidiEvent (padding, 0, 0xB0, 0x7B, 0);
        sourceChunk.addChildNode (event.toNode ());
    }


    /**
     * Convert all lanes. Assigns the Markers data to different Reaper settings.
     *
     * @param rootChunk The root chunk to add the information
     * @param project The project to read from
     * @param masterTrack The master track
     * @param parameters The parameters
     * @param arrangementIsBeats If true the arrangement time base is in beats otherwise seconds
     */
    private void convertArrangementLanes (final Chunk rootChunk, final Project project, final Track masterTrack, final Parameters parameters, final boolean arrangementIsBeats)
    {
        if (project.arrangement == null)
            return;

        if (project.arrangement.markers != null)
            this.convertMarkers (rootChunk, parameters, project.arrangement.markers, arrangementIsBeats);

        // The lanes are optional
        if (project.arrangement.lanes != null)
        {
            for (final Timeline timeline: project.arrangement.lanes.lanes)
                if (timeline instanceof final Lanes lanes)
                    collectMidiEnvelopes (lanes, null, parameters, arrangementIsBeats);

            for (final Timeline timeline: project.arrangement.lanes.lanes)
                this.convertTimeline (rootChunk, masterTrack, parameters, arrangementIsBeats, timeline);

            this.createMidiEnvelopeItems (parameters);
        }

        createTempoSignatureEnvelope (rootChunk, parameters);
    }


    /**
     * Collect all MIDI envelopes which are stored on a track and not in a clip. They need to be
     * added to the items.
     *
     * @param lanes The lanes to search
     * @param ownerTrack The track to which the lanes belong if they have none, might be null
     * @param parameters The parameters
     * @param isBeats True if the time base of the parent is in beats
     */
    private static void collectMidiEnvelopes (final Lanes lanes, final Track ownerTrack, final Parameters parameters, final boolean isBeats)
    {
        final Track track = lanes.track == null ? ownerTrack : lanes.track;
        final Chunk trackChunk = track == null ? null : parameters.chunkMapping.get (track);
        final boolean lanesIsBeats = TimeUtils.updateIsBeats (lanes, isBeats);
        for (final Timeline timeline: lanes.lanes)
            if (timeline instanceof final Lanes nestedLanes)
                collectMidiEnvelopes (nestedLanes, track, parameters, lanesIsBeats);
            else if (trackChunk != null && isMidiEnvelope (timeline) && timeline instanceof final Points points && !points.points.isEmpty ())
                parameters.midiEnvelopes.computeIfAbsent (trackChunk, _ -> new ArrayList<> ()).add (new Automation (points, TimeUtils.updateIsBeats (points, lanesIsBeats)));
    }


    /**
     * MIDI data can only be stored in items in Reaper. Create additional items where a MIDI
     * envelope of a track changes but where there is no MIDI item.
     *
     * @param parameters The parameters
     */
    private void createMidiEnvelopeItems (final Parameters parameters)
    {
        for (final Map.Entry<Chunk, List<Automation>> entry: parameters.midiEnvelopes.entrySet ())
        {
            final Chunk trackChunk = entry.getKey ();
            final List<ItemRange> items = new ArrayList<> (parameters.midiItems.getOrDefault (trackChunk, Collections.emptyList ()));
            items.sort (Comparator.comparingDouble (ItemRange::start));

            // Check all gaps between the items including the ones at the start and at the end
            double gapStart = 0;
            for (int i = 0; i <= items.size (); i++)
            {
                final double gapEnd = i == items.size () ? Double.POSITIVE_INFINITY : items.get (i).start;
                if (gapEnd - gapStart > MINIMUM_ITEM_LENGTH)
                    this.createMidiEnvelopeItem (trackChunk, entry.getValue (), gapStart, gapEnd, parameters);
                if (i < items.size ())
                    gapStart = Math.max (gapStart, items.get (i).start + items.get (i).length);
            }
        }
    }


    /**
     * Create an item in a gap between MIDI items if at least one MIDI envelope changes in it.
     *
     * @param trackChunk The track chunk
     * @param envelopes All MIDI envelopes of the track
     * @param gapStart The start of the gap in seconds
     * @param gapEnd The end of the gap in seconds, infinite if it is behind the last item
     * @param parameters The parameters
     */
    private void createMidiEnvelopeItem (final Chunk trackChunk, final List<Automation> envelopes, final double gapStart, final double gapEnd, final Parameters parameters)
    {
        double start = Double.POSITIVE_INFINITY;
        double end = Double.NEGATIVE_INFINITY;
        for (final Automation envelope: envelopes)
        {
            final List<MidiPoint> midiPoints = new ArrayList<> ();
            for (final Point point: envelope.points.points)
                if (point.time != null)
                    addMidiPoint (midiPoints, point, envelope.points, Math.max (0, parameters.tempoMap.toSeconds (point.time.doubleValue (), envelope.isBeats)));

            MidiPoint previous = null;
            for (final MidiPoint point: midiPoints)
            {
                final double time = point.position;
                // The first value is not a change, a following item sets it as well
                final boolean isChange = previous == null ? Double.isInfinite (gapEnd) : previous.value != point.value;
                if (isChange && time >= gapStart && time < gapEnd - MINIMUM_ITEM_LENGTH)
                {
                    start = Math.min (start, time);
                    end = Math.max (end, time);
                }

                // Is there a ramp in the gap which starts or ends outside of it?
                if (previous != null && previous.isLinear && isChange && previous.position < gapEnd && time > gapStart)
                {
                    start = Math.clamp (previous.position, gapStart, start);
                    end = Math.clamp (time, end, gapEnd);
                }
                previous = point;
            }
        }
        if (start > end)
            return;

        // The last change must be inside of the item
        final double length = Math.min (end + MIDI_ENVELOPE_ITEM_TAIL, gapEnd) - start;
        final Chunk itemChunk = createClipChunk (trackChunk, "MIDI Envelopes", start, length, 0, 0, 0, false);
        this.convertMIDI (trackChunk, itemChunk, parameters, new Clip (), Collections.emptyList (), new ItemRange (start, length, 0, length, false), false);
    }


    private void convertTimeline (final Chunk rootChunk, final Track masterTrack, final Parameters parameters, final boolean arrangementIsBeats, final Timeline timeline)
    {
        switch (timeline)
        {
            case final Markers markers when markers.markers != null -> this.convertMarkers (rootChunk, parameters, markers, arrangementIsBeats);
            case final Lanes lanes when lanes.track != null -> this.convertLanes (rootChunk, parameters, null, lanes, masterTrack, arrangementIsBeats);
            case final Lanes lanes when hasContent (lanes, parameters) -> this.notifier.logError ("IDS_NOTIFY_LANE_WITHOUT_TRACK");
            case final Lanes _ -> {
                // E.g. Cubase writes an empty lane for its marker track
            }
            default -> this.notifier.logError ("IDS_NOTIFY_UNSUPPORTED_TYPE_IN_LANE", timeline.getClass ().getName ());
        }
    }


    /**
     * Check if a timeline contains anything which can be converted.
     *
     * @param timeline The timeline to check
     * @param parameters The parameters
     * @return True if there is content which is not already converted
     */
    private static boolean hasContent (final Timeline timeline, final Parameters parameters)
    {
        return switch (timeline)
        {
            case final Lanes lanes -> lanes.lanes.stream ().anyMatch (lane -> hasContent (lane, parameters));
            case final Clips clips -> clips.clips.stream ().anyMatch (clip -> getContent (clip) != null);
            case final Points points -> !points.points.isEmpty () && !isTempoAutomation (points, parameters);
            default -> true;
        };
    }


    /**
     * Check if an envelope is the tempo or signature automation, which is handled in
     * createTempoMap.
     *
     * @param envelope The envelope to check
     * @param parameters The parameters
     * @return True if it is one of them
     */
    private static boolean isTempoAutomation (final Points envelope, final Parameters parameters)
    {
        return envelope == parameters.tempoEnvelope || parameters.signatureAutomation != null && envelope == parameters.signatureAutomation.points;
    }


    /**
     * Converts all scenes.
     *
     * @param rootChunk The root chunk to add the information
     * @param project The project to read from
     * @param masterTrack The master track
     * @param parameters The parameters
     * @param sourceIsBeats If true the source time base is in beats otherwise seconds
     */
    private void convertScenes (final Chunk rootChunk, final Project project, final Track masterTrack, final Parameters parameters, final boolean sourceIsBeats)
    {
        if (project.scenes == null)
        {
            this.notifier.log ("IDS_NOTIFY_NO_SCENES");
            return;
        }

        // Position all scenes after each other in the arranger
        double sceneOffset = 0;
        int sceneNum = 1;
        for (final Scene scene: project.scenes)
        {
            // The content can also be only one clip slot
            final List<Timeline> timelines = scene.content instanceof final Lanes lanes ? lanes.lanes : Collections.singletonList (scene.content);
            final List<ClipSlot> clipSlots = getClipSlots (timelines, masterTrack, parameters);
            if (!clipSlots.isEmpty ())
            {
                TimeUtils.setMissingDurations (clipSlots, sourceIsBeats, parameters.tempoMap);
                final double maxDuration = TimeUtils.getMaxDuration (clipSlots);
                if (maxDuration <= 0)
                    this.notifier.logError ("IDS_NOTIFY_SCENE_WITHOUT_LENGTH", scene.name == null ? Integer.toString (sceneNum) : scene.name);
                for (final ClipSlot clipSlot: clipSlots)
                {
                    // Null checks of track and clip were already done in getClipSlots
                    final Track track = clipSlot.track;
                    final Clip clip = clipSlot.clip;
                    final Chunk trackChunk = parameters.chunkMapping.get (track);
                    final boolean isBeats = TimeUtils.updateIsBeats (clipSlot, sourceIsBeats);

                    // 'Roll-out' the clip to the length of the longest clip in the scene
                    final ParentClip parentClip = new ParentClip ();
                    parentClip.contentIsBeats = sourceIsBeats;
                    parentClip.position = parameters.tempoMap.toSeconds (sceneOffset, isBeats);
                    parentClip.duration = parameters.tempoMap.toSeconds (maxDuration, isBeats);
                    double duration = TimeUtils.getDuration (clip);
                    if (duration <= 0)
                    {
                        // There is also no play range, use the length of the scene
                        duration = maxDuration;
                        clip.duration = Double.valueOf (duration);
                    }
                    for (double pos = 0; pos < maxDuration; pos += duration)
                    {
                        this.convertClip (trackChunk, track, clip, parentClip, parameters, isBeats);
                        clip.time += duration;
                    }
                }

                if (maxDuration > 0)
                {
                    // Create a range marker for the scene with the name and color of the scene
                    final boolean isBeats = TimeUtils.updateIsBeats (scene.content, sourceIsBeats);
                    final int color = scene.color == null ? 0 : this.fromHexColor (scene.color);
                    double pos = parameters.tempoMap.toSeconds (sceneOffset, isBeats);
                    addNode (rootChunk, ReaperTags.PROJECT_MARKER, Integer.toString (sceneNum), Double.toString (pos), scene.name == null ? "" : scene.name, "1", Integer.toString (color));
                    sceneOffset += maxDuration;
                    pos = parameters.tempoMap.toSeconds (sceneOffset, isBeats);
                    addNode (rootChunk, ReaperTags.PROJECT_MARKER, Integer.toString (sceneNum), Double.toString (pos), "", "1");
                }
            }

            sceneNum++;
        }
    }


    private static List<ClipSlot> getClipSlots (final List<Timeline> timelines, final Track masterTrack, final Parameters parameters)
    {
        final List<ClipSlot> clipSlots = new ArrayList<> ();
        for (final Timeline timeline: timelines)
            if (timeline instanceof final ClipSlot clipSlot && clipSlot.clip != null && clipSlot.track != null)
            {
                if (clipSlot.track == masterTrack)
                {
                    parameters.hasMasterClips = true;
                    continue;
                }

                // Note: this returns null if the track is a group which is replaced by its master
                // track
                final Chunk trackChunk = parameters.chunkMapping.get (clipSlot.track);
                if (trackChunk == null)
                    parameters.lostGroups.add (clipSlot.track);
                else
                    clipSlots.add (clipSlot);
            }
        return clipSlots;
    }


    private void convertLanes (final Chunk rootOrItemChunk, final Parameters parameters, final Track ownerTrack, final Lanes lanes, final Track masterTrack, final boolean arrangementIsBeats)
    {
        final Track track = lanes.track == null ? ownerTrack : lanes.track;
        final boolean lanesIsBeats = TimeUtils.updateIsBeats (lanes, arrangementIsBeats);
        final Chunk trackChunk = track == masterTrack ? rootOrItemChunk : parameters.chunkMapping.get (track);
        // Note: it is null for groups which are replaced by their master track
        if (trackChunk == null)
        {
            if (hasContent (lanes, parameters))
                parameters.lostGroups.add (track);
            return;
        }

        for (final Timeline trackTimeline: lanes.lanes)
        {
            final boolean timelineIsBeats = TimeUtils.updateIsBeats (trackTimeline, lanesIsBeats);

            switch (trackTimeline)
            {
                case final Points trackEnvelope -> this.handleEnvelopeParameter (masterTrack, track, trackChunk, trackEnvelope, timelineIsBeats, parameters);

                case final Lanes nestedLanes -> this.convertLanes (rootOrItemChunk, parameters, track, nestedLanes, masterTrack, timelineIsBeats);

                // There are no items on the master track in Reaper
                case final Clips clips when track == masterTrack -> parameters.hasMasterClips |= hasContent (clips, parameters);

                case final Clips clips -> {
                    final ParentClip parentClip = new ParentClip ();
                    parentClip.contentIsBeats = timelineIsBeats;
                    this.convertClips (trackChunk, track, clips, parentClip, parameters);
                }

                default -> this.notifier.logError ("IDS_NOTIFY_UNSUPPORTED_TYPE_IN_LANE", trackTimeline.getClass ().getName ());

            }
        }
    }


    private void convertMarkers (final Chunk rootChunk, final Parameters parameters, final Markers markers, final boolean sourceIsBeats)
    {
        final boolean isBeats = TimeUtils.updateIsBeats (markers, sourceIsBeats);
        for (int i = 0; i < markers.markers.size (); i++)
        {
            final Marker marker = markers.markers.get (i);
            final double position = parameters.tempoMap.toSeconds (marker.time, isBeats);
            final int color = marker.color == null ? 0 : this.fromHexColor (marker.color);

            // marker.comment - Marker comment not in Reaper

            // The name is optional but must not be left out, otherwise the following values are at
            // the
            // wrong position
            addNode (rootChunk, ReaperTags.PROJECT_MARKER, Integer.toString (i), Double.toString (position), marker.name == null ? "" : marker.name, "0", Integer.toString (color));
        }
    }


    /**
     * Combines the tempo and signature automation into the Reaper tempo envelope.
     *
     * @param rootChunk The root chunk to which to add the envelope
     * @param parameters The parameters
     */
    private static void createTempoSignatureEnvelope (final Chunk rootChunk, final Parameters parameters)
    {
        if (parameters.tempoEnvelope == null && parameters.signatureAutomation == null)
            return;

        final TempoMap tempoMap = parameters.tempoMap;
        final List<TempoChange> tempoChanges = new ArrayList<> (tempoMap.getTempoChanges ());
        final Map<TempoChange, TimeSignaturePoint> signatures = new HashMap<> ();

        if (parameters.signatureAutomation != null)
            for (final Point point: parameters.signatureAutomation.points.points)
                if (point instanceof final TimeSignaturePoint signature && signature.time != null && signature.numerator != null && signature.denominator != null)
                {
                    // A signature needs a tempo change at the same position, if there is none add
                    // one which does not modify the tempo
                    final double time = Math.max (0, tempoMap.toSeconds (signature.time.doubleValue (), parameters.signatureAutomation.isBeats));
                    TempoChange tempoChange = null;
                    for (final TempoChange change: tempoChanges)
                        if (Math.abs (change.getTime () - time) < SAME_TIME_TOLERANCE)
                            tempoChange = change;
                    if (tempoChange == null)
                    {
                        tempoChange = tempoMap.getTempoAt (time);
                        tempoChanges.add (tempoChange);
                    }
                    signatures.put (tempoChange, signature);
                }
        tempoChanges.sort (Comparator.comparingDouble (TempoChange::getTime));

        final Chunk tempoChunk = addChunk (rootChunk, ReaperTags.PROJECT_TEMPO_ENVELOPE);
        addNode (tempoChunk, ReaperTags.ENVELOPE_ACTIVE, "1", "-1");
        for (final TempoChange change: tempoChanges)
        {
            final String time = Double.toString (change.getTime ());
            final String tempo = Double.toString (change.getTempo ());
            // 0 = linear, 1 = hold
            final String shape = change.isLinear () ? "0" : "1";
            final TimeSignaturePoint signature = signatures.get (change);
            // Only add a signature where it is set since each one starts a new measure
            if (signature == null)
                addNode (tempoChunk, ReaperTags.ENVELOPE_POINT, time, tempo, shape);
            else
                addNode (tempoChunk, ReaperTags.ENVELOPE_POINT, time, tempo, shape, Integer.toString ((signature.denominator.intValue () << 16) + signature.numerator.intValue ()));
        }
    }


    private void handleEnvelopeParameter (final Track masterTrack, final Track track, final Chunk trackChunk, final Points envelope, final boolean sourceIsBeats, final Parameters parameters)
    {
        if (track.channel == null || envelope.target == null || envelope.points.isEmpty ())
            return;
        if (envelope.target.parameter == null)
        {
            // MIDI envelopes were already added to the items
            if (envelope.target.expression != null && !isMidiEnvelope (envelope))
                this.notifier.logError (IDS_NOTIFY_UNSUPPORTED_ENVELOPE, envelope.target.expression.name ());
            return;
        }
        final Channel channel = track.channel;

        final DeviceParameter deviceParameter = parameters.deviceParameters.get (envelope.target.parameter);
        if (deviceParameter != null)
        {
            this.createDeviceEnvelope (deviceParameter, envelope, sourceIsBeats, parameters);
            return;
        }
        if (channel.devices != null)
            for (final Device device: channel.devices)
                if (device.automatedParameters.contains (envelope.target.parameter))
                {
                    final Integer id = envelope.target.parameter.parameterID;
                    this.notifier.logError (ERR_UNSUPPORTED_PLUGIN_AUTOMATION, device.deviceName, id == null ? "?" : id.toString ());
                    return;
                }

        final String volumePanName = track == masterTrack ? ReaperTags.MASTER_VOLUME_PAN : ReaperTags.TRACK_VOLUME_PAN;

        // Track Volume Parameter
        if (channel.volume == envelope.target.parameter)
        {
            final String envelopeName = track == masterTrack ? ReaperTags.MASTER_VOLUME_ENVELOPE : ReaperTags.TRACK_VOLUME_ENVELOPE;
            final Chunk envelopeChunk = createEnvelope (trackChunk, envelopeName, envelope, DoubleUnaryOperator.identity (), sourceIsBeats, parameters);
            resetTrim (envelopeChunk, trackChunk.getChildNode (volumePanName), 0, parameters.samplerVolumes.getOrDefault (track, Double.valueOf (1)).toString ());
            return;
        }

        // Track Panorama Parameter
        if (channel.pan == envelope.target.parameter)
        {
            final String envelopeName = track == masterTrack ? ReaperTags.MASTER_PANORAMA_ENVELOPE : ReaperTags.TRACK_PANORAMA_ENVELOPE;
            final Chunk envelopeChunk = createEnvelope (trackChunk, envelopeName, envelope, createPanoramaConverter (envelope), sourceIsBeats, parameters);
            resetTrim (envelopeChunk, trackChunk.getChildNode (volumePanName), 1, "0.0");
            return;
        }

        // Track Mute Parameter
        if (channel.mute == envelope.target.parameter)
        {
            if (track == masterTrack)
            {
                this.notifier.logError (ERR_AUTOMATION_NOT_CONVERTED, getTrackLabel (track, parameters), "Mute");
                return;
            }

            final Chunk envelopeChunk = createEnvelope (trackChunk, ReaperTags.TRACK_MUTE_ENVELOPE, envelope, null, sourceIsBeats, parameters);
            resetTrim (envelopeChunk, trackChunk.getChildNode (ReaperTags.TRACK_MUTE_SOLO), 0, "0");
            return;
        }

        // Track Sends Parameter
        if (channel.sends != null)
            for (final Send send: channel.sends)
            {
                final boolean isVolume = send.volume == envelope.target.parameter;
                final boolean isEnable = send.enable == envelope.target.parameter;
                if (!isVolume && !isEnable && (send.pan == null || send.pan != envelope.target.parameter))
                    continue;

                final SendReceive sendReceive = parameters.sendMapping.get (send);
                if (sendReceive == null)
                {
                    // Muted sends of effect tracks are not created
                    if (isEnable)
                        this.notifier.logError (ERR_AUTOMATION_NOT_CONVERTED, getTrackLabel (track, parameters), "Send Enable");
                }
                else if (isEnable)
                {
                    // 1 = not muted, 0 = muted, which is identical to the enabled state
                    final Chunk envelopeChunk = createEnvelope (sendReceive.trackChunk, ReaperTags.TRACK_AUX_MUTE_ENVELOPE, envelope, value -> value < 0.5 ? 0 : 1, sourceIsBeats, parameters);
                    moveToReceive (envelopeChunk, sendReceive);
                    // A muted send stays muted, independent of the envelope
                    resetTrim (envelopeChunk, Optional.of (sendReceive.receiveNode), 4, "0");
                }
                else
                {
                    final String envelopeName = isVolume ? ReaperTags.TRACK_AUX_ENVELOPE : ReaperTags.TRACK_AUX_PAN_ENVELOPE;
                    final DoubleUnaryOperator valueConverter = isVolume ? DoubleUnaryOperator.identity () : createPanoramaConverter (envelope);
                    final Chunk envelopeChunk = createEnvelope (sendReceive.trackChunk, envelopeName, envelope, valueConverter, sourceIsBeats, parameters);

                    moveToReceive (envelopeChunk, sendReceive);

                    if (isVolume)
                        resetTrim (envelopeChunk, Optional.of (sendReceive.receiveNode), 2, "1.0");
                    else
                        resetTrim (envelopeChunk, Optional.of (sendReceive.receiveNode), 3, "0.0");
                }
                return;
            }

        // Note: The tempo and signature automation was already handled in createTempoMap
        if (isTempoAutomation (envelope, parameters))
            return;

        final String parameterName = envelope.target.parameter.name;
        this.notifier.logError (ERR_AUTOMATION_NOT_CONVERTED, getTrackLabel (track, parameters), parameterName == null || parameterName.isBlank () ? "?" : parameterName);
    }


    /**
     * The envelopes of a send must be directly after the receive to which they belong.
     *
     * @param envelopeChunk The envelope
     * @param sendReceive The receive
     */
    private static void moveToReceive (final Chunk envelopeChunk, final SendReceive sendReceive)
    {
        final List<Node> nodes = sendReceive.trackChunk.getChildNodes ();
        nodes.remove (envelopeChunk);
        nodes.add (nodes.indexOf (sendReceive.receiveNode) + 1, envelopeChunk);
    }


    /**
     * If there is an envelope, Reaper combines the static value (e.g. the position of the fader)
     * with the values of the envelope. In DAWproject the static value is replaced by the
     * automation.
     *
     * @param envelopeChunk The envelope
     * @param node The node which contains the static value
     * @param index The index of the static value
     * @param neutralValue The value which does not change the envelope
     */
    private static void resetTrim (final Chunk envelopeChunk, final Optional<Node> node, final int index, final String neutralValue)
    {
        // Keep the static value if there are no points
        if (envelopeChunk.getChildNode (ReaperTags.ENVELOPE_POINT).isPresent () && node.isPresent () && node.get ().getParameters ().size () > index)
            node.get ().getParameters ().set (index, neutralValue);
    }


    /**
     * Create a Reaper parameter envelope (PARMENV) for an automated VST 2 or VST 3 parameter. Only
     * normalized parameters in the range of [0..1] with linear or hold points are supported. The
     * envelope is added right after the plug-in in its FX chain.
     *
     * @param mapping The plug-in and FX chain to which the parameter belongs
     * @param envelope The automation envelope
     * @param sourceIsBeats True if the time of the points is in beats otherwise seconds
     * @param parameters The parameters
     */
    private void createDeviceEnvelope (final DeviceParameter mapping, final Points envelope, final boolean sourceIsBeats, final Parameters parameters)
    {
        final Parameter parameter = envelope.target.parameter;
        final String id = parameter.parameterID == null ? "?" : parameter.parameterID.toString ();
        if (!(parameter instanceof final RealParameter realParameter) || parameter.parameterID == null || mapping.device instanceof Vst2Plugin && parameter.parameterID.intValue () < 0 || realParameter.unit != Unit.NORMALIZED && realParameter.unit != Unit.LINEAR || envelope.unit != null && envelope.unit != Unit.NORMALIZED && envelope.unit != Unit.LINEAR || realParameter.unit == Unit.LINEAR && (realParameter.min == null || realParameter.max == null) || realParameter.min != null && realParameter.min.doubleValue () != 0 || realParameter.max != null && realParameter.max.doubleValue () != 1)
        {
            this.notifier.logError (ERR_UNSUPPORTED_PLUGIN_AUTOMATION, mapping.device.deviceName, id);
            return;
        }

        for (final Point point: envelope.points)
            if (!(point instanceof final RealPoint realPoint) || realPoint.time == null || realPoint.value == null || !Double.isFinite (realPoint.time.doubleValue ()) || !Double.isFinite (realPoint.value.doubleValue ()) || realPoint.value.doubleValue () < 0 || realPoint.value.doubleValue () > 1)
            {
                this.notifier.logError (ERR_UNSUPPORTED_PLUGIN_AUTOMATION, mapping.device.deviceName, id);
                return;
            }

        final Chunk chunk = new Chunk ();
        // Reaper resolves VST 3 IDs on load; an invalid index avoids targeting parameter 0 if
        // the plug-in does not contain the ID
        final String identifier = mapping.device instanceof Vst3Plugin ? Integer.MAX_VALUE + ":" + id : id;
        setNode (chunk, ReaperTags.FXCHAIN_PARAMETER_ENVELOPE, identifier, "0", "1", "0.5");
        addNode (chunk, ReaperTags.ENVELOPE_ACTIVE, "1", "-1");
        addNode (chunk, ReaperTags.ENVELOPE_VISIBLE, "1", "1", "1");
        for (final Point point: addTempoChangePoints (envelope.points, sourceIsBeats, 0, false, parameters.tempoMap))
        {
            final RealPoint realPoint = (RealPoint) point;
            final double position = parameters.tempoMap.toSeconds (realPoint.time.doubleValue (), sourceIsBeats);
            addNode (chunk, ReaperTags.ENVELOPE_POINT, Double.toString (position), realPoint.value.toString (), realPoint.interpolation == Interpolation.LINEAR ? "0" : "1");
        }
        final List<Node> nodes = mapping.fxChain.getChildNodes ();
        nodes.add (nodes.indexOf (mapping.pluginNode) + 1, chunk);
    }


    /**
     * Create a Reaper envelope for a mixer parameter.
     *
     * @param trackChunk The chunk to which to add the envelope
     * @param envelopeName The name of the envelope chunk
     * @param trackEnvelope The automation to convert
     * @param valueConverter Converts the values of the parameter to the range of the envelope, null
     *            if it is a boolean parameter (mute)
     * @param sourceIsBeats True if the time base is in beats
     * @param parameters The parameters
     * @return The created envelope
     */
    private static Chunk createEnvelope (final Chunk trackChunk, final String envelopeName, final Points trackEnvelope, final DoubleUnaryOperator valueConverter, final boolean sourceIsBeats, final Parameters parameters)
    {
        final Chunk envelopeChunk = addChunk (trackChunk, envelopeName);
        // 1 = fader scaling, otherwise the volume between 2 points differs a lot from e.g. Bitwig
        if (VOLUME_ENVELOPES.contains (envelopeName))
            addNode (envelopeChunk, ReaperTags.ENVELOPE_VOLUME_TYPE, "1");

        final boolean isBeats = TimeUtils.updateIsBeats (trackEnvelope, sourceIsBeats);

        final boolean isVolume = VOLUME_ENVELOPES.contains (envelopeName);
        final List<Point> points = isVolume ? getVolumePoints (trackEnvelope) : trackEnvelope.points;
        for (final Point point: addTempoChangePoints (points, isBeats, 0, isVolume, parameters.tempoMap))
        {
            if (point.time == null)
                continue;

            final double position = parameters.tempoMap.toSeconds (point.time.doubleValue (), isBeats);

            // Note: The unit of the value must already been matched at the parameter itself
            final Double pointValue = switch (point)
            {
                case final RealPoint realPoint -> realPoint.value;
                case final IntegerPoint integerPoint when integerPoint.value != null -> Double.valueOf (integerPoint.value.doubleValue ());
                case final BoolPoint boolPoint when boolPoint.value != null -> Double.valueOf (boolPoint.value.booleanValue () ? 1 : 0);
                default -> null;
            };

            String value = null;
            if (pointValue != null)
                // The only boolean parameter is mute and its envelope is inverted: 1 = not muted,
                // 0 = muted
                if (valueConverter == null)
                    value = pointValue.doubleValue () < 0.5 ? "1" : "0";
                else
                    value = Double.toString (valueConverter.applyAsDouble (pointValue.doubleValue ()));

            if (value != null)
            {
                // 0 = linear, 1 = hold, which is the default in DAWproject
                final boolean isLinear = valueConverter != null && point instanceof final RealPoint realPoint && realPoint.interpolation == Interpolation.LINEAR;
                addNode (envelopeChunk, ReaperTags.ENVELOPE_POINT, Double.toString (position), value, isLinear ? "0" : "1");
            }
        }
        return envelopeChunk;
    }


    /**
     * Create the converter for the points of a panorama automation, which are either normalized or
     * linear.
     *
     * @param envelope The automation, the unit of the parameter is used if it has none
     * @return The converter to the values of a panorama envelope
     */
    private static DoubleUnaryOperator createPanoramaConverter (final Points envelope)
    {
        final RealParameter pan = envelope.target.parameter instanceof final RealParameter realParameter ? realParameter : null;
        final boolean isLinear = envelope.unit == null ? pan != null && isLinearPanorama (pan) : envelope.unit == Unit.LINEAR && (pan == null || pan.min == null || pan.min.doubleValue () < 0);
        return isLinear ? value -> Conversions.normalizedToPanEnvelope (Conversions.linearPanToNormalized (value)) : Conversions::normalizedToPanEnvelope;
    }


    /**
     * Get the points of a volume automation with linear values, since they can also be in decibel.
     *
     * @param envelope The automation, the unit of the parameter is used if it has none
     * @return The points
     */
    private static List<Point> getVolumePoints (final Points envelope)
    {
        final Unit unit = envelope.unit == null && envelope.target.parameter instanceof final RealParameter realParameter ? realParameter.unit : envelope.unit;
        if (unit != Unit.DECIBEL)
            return envelope.points;

        final List<Point> result = new ArrayList<> ();
        for (final Point point: envelope.points)
            if (point instanceof final RealPoint realPoint && realPoint.value != null)
            {
                final RealPoint linearPoint = new RealPoint ();
                linearPoint.time = realPoint.time;
                linearPoint.value = Double.valueOf (Conversions.dbToLinear (realPoint.value.doubleValue ()));
                linearPoint.interpolation = realPoint.interpolation;
                result.add (linearPoint);
            }
        return result;
    }


    /**
     * Set the basic track information, like structure, name and color.
     *
     * @param trackChunk The track chunk to add the information
     * @param track The DAWproject object
     * @param type The folder type
     * @param direction The level direction
     */
    private void createTrack (final Chunk trackChunk, final Track track, final int type, final int direction)
    {
        addNode (trackChunk, ReaperTags.TRACK_NAME, track.name);
        if (track.loaded != null && !track.loaded.booleanValue ())
            addNode (trackChunk, ReaperTags.TRACK_LOCK, "1");
        addNode (trackChunk, ReaperTags.TRACK_STRUCTURE, Integer.toString (type), Integer.toString (direction));
        if (track.color != null)
            addNode (trackChunk, ReaperTags.TRACK_COLOR, Integer.toString (this.fromHexColor (track.color)));
    }


    /**
     * Convert the track hierarchy into a flat list in which two parameters indicate the track state
     * (1 = start track, 2 = end of track) and a direction the number of levels to move into our out
     * of folders (1 = move into a folder, -X = X number of levels to move up).
     *
     * @param tracks The current list of sub-folders and -tracks.
     * @param flatTracks The list with all flat tracks so far
     * @param parent The parent folder, null if this is the top level
     * @param parameters The parameters
     */
    private void createTrackStructure (final List<Track> tracks, final List<TrackInfo> flatTracks, final TrackInfo parent, final Parameters parameters)
    {
        for (final Track track: tracks)
        {
            final TrackInfo trackInfo = new TrackInfo ();
            trackInfo.parent = parent;
            flatTracks.add (trackInfo);

            if (track.channel != null)
                parameters.channelMapping.put (track.channel, track);

            trackInfo.track = track;

            // If it is not a folder/group, it is a 'plain' track
            if (!isFolder (track))
                continue;

            // Handle all child tracks of the group track
            trackInfo.folder = track;

            final List<Track> childTracks = track.tracks;
            if (childTracks == null)
                continue;

            // Find the track among the child tracks which acts as the mix master for
            // the folder, this will be combined with the parent folder
            final List<Track> children = new ArrayList<> (childTracks);
            for (final Track child: childTracks)
                if (!isFolder (child) && child.channel != null && child.channel.role == MixerRole.MASTER)
                {
                    trackInfo.track = child;
                    // The channel is still needed as the destination of sends
                    parameters.channelMapping.put (child.channel, child);
                    if (track.channel != null)
                        parameters.channelMapping.put (track.channel, child);
                    children.remove (child);
                    break;
                }

            // An empty folder must not close its parent folder
            if (children.isEmpty ())
                continue;

            trackInfo.type = 1;
            trackInfo.direction = 1;
            this.createTrackStructure (children, flatTracks, trackInfo, parameters);
        }

        // Increase the number of levels to move up, but do not move out of the top level
        if (!flatTracks.isEmpty () && parent != null)
        {
            final TrackInfo trackInfo = flatTracks.get (flatTracks.size () - 1);
            trackInfo.direction--;
            trackInfo.type = 2;
        }
    }


    /**
     * Creates the Reaper device name for the VST chunk.
     *
     * @param device The device for which to create a name
     * @return The name
     */
    private static String createDeviceName (final Device device)
    {
        final StringBuilder name = new StringBuilder ();

        if (device instanceof final Plugin plugin)
        {
            name.append (PLUGIN_TYPES.get (plugin.getClass ()));
            if (plugin.deviceRole == DeviceRole.INSTRUMENT)
                name.append ("i");
        }

        name.append (": ").append (device.deviceName);
        if (device.deviceVendor != null)
            name.append (" (").append (device.deviceVendor).append (")");
        return name.toString ();
    }


    private static void createNoteEvent (final List<ReaperMidiEvent> events, final Note note, final double noteStartInBeats, final double noteDurationInBeats)
    {
        // Round to the closest value since the values in the DAWproject have a limited precision
        final long startPosition = Math.round (noteStartInBeats * TICKS_PER_QUARTER_NOTE);
        // The note end must not be at the same position as the start
        final long endPosition = Math.max (startPosition + 1, Math.round ((noteStartInBeats + noteDurationInBeats) * TICKS_PER_QUARTER_NOTE));
        // The velocity is optional. A velocity of 0 would be a note-off
        final int velocity = note.velocity == null ? DEFAULT_VELOCITY : Math.clamp (Math.round (note.velocity.doubleValue () * 127.0), 1, 127);
        final int releaseVelocity = note.releaseVelocity == null ? 0 : Math.clamp (Math.round (note.releaseVelocity.doubleValue () * 127.0), 0, 127);
        events.add (new ReaperMidiEvent (startPosition, note.channel, 0x90, note.key, velocity));
        events.add (new ReaperMidiEvent (endPosition, note.channel, 0x80, note.key, releaseVelocity));
    }


    /**
     * Create and add a chunk to a parent chunk.
     *
     * @param parentChunk The parent chunk to which to add the new chunk
     * @param childName The name of the new chunk
     * @param parameters The parameters to add to the chunk
     * @return The newly created chunk
     */
    private static Chunk addChunk (final Chunk parentChunk, final String childName, final String... parameters)
    {
        return (Chunk) addNode (parentChunk, new Chunk (), childName, parameters);
    }


    /**
     * Create and add a node to a parent chunk.
     *
     * @param parentChunk The parent chunk to which to add the new node
     * @param childName The name of the new node
     * @param parameters The parameters to add to the node
     * @return The newly created node
     */
    private static Node addNode (final Chunk parentChunk, final String childName, final String... parameters)
    {
        return addNode (parentChunk, new Node (), childName, parameters);
    }


    /**
     * Add a node to a parent chunk.
     *
     * @param parentChunk The parent chunk to which to add the new node
     * @param child The child node to add to the parent chunk
     * @param childName The name to set for the child node
     * @param parameters The parameters to add to the node
     * @return The added node
     */
    private static Node addNode (final Chunk parentChunk, final Node child, final String childName, final String... parameters)
    {
        parentChunk.addChildNode (child);
        setNode (child, childName, parameters);
        return child;
    }


    /**
     * Set the name and parameters of a node.
     *
     * @param node The node
     * @param nodeName The name to set for the node
     * @param parameters The parameters to add to the node
     */
    private static void setNode (final Node node, final String nodeName, final String... parameters)
    {
        node.setName (nodeName);
        node.getParameters ().addAll (Arrays.asList (parameters));
    }


    /**
     * Parse a hex string to a ARGB color.
     *
     * @param hexColor The hex color to parse
     * @return The color
     */
    private int fromHexColor (final String hexColor)
    {
        if (hexColor == null)
            return 0xCCCCCC;

        try
        {
            String fixedHexColor = hexColor;
            if (fixedHexColor.startsWith ("#"))
                fixedHexColor = fixedHexColor.substring (1);
            if (!fixedHexColor.startsWith ("0x"))
                fixedHexColor = "0x" + fixedHexColor;
            if (fixedHexColor.length () > 8)
                fixedHexColor = fixedHexColor.substring (0, 8);

            final int c = Integer.decode (fixedHexColor).intValue ();
            final int r = c & 0xFF;
            final int g = c >> 8 & 0xFF;
            final int b = c >> 16 & 0xFF;
            return (r << 16) + (g << 8) + b + 0x01000000;
        }
        catch (final NumberFormatException _)
        {
            this.notifier.logError ("IDS_NOTIFY_INVALID_COLOR", hexColor);
            return 0xCCCCCC;
        }
    }


    private static String intToText (final int number)
    {
        final StringBuilder sb = new StringBuilder (4);
        for (int i = 3; i >= 0; i--)
            sb.append ((char) (number >> 8 * i & 0xFF));
        return sb.toString ();
    }


    /**
     * Check if the track is a folder. The content type is optional, if it is missing check for
     * child tracks.
     *
     * @param track The track to check
     * @return True if it is a folder
     */
    private static boolean isFolder (final Track track)
    {
        if (track.contentType == null)
            return track.tracks != null && !track.tracks.isEmpty ();
        for (final ContentType type: track.contentType)
            if (type == ContentType.TRACKS)
                return true;
        return false;
    }


    private static List<Track> getTracks (final List<Lane> lanes)
    {
        final List<Track> tracks = new ArrayList<> ();
        for (final Lane lane: lanes)
            if (lane instanceof final Track track)
                tracks.add (track);
        return tracks;
    }


    private String convertVolume (final RealParameter volume, final double maxLevelDB)
    {
        // The volume is optional, use 0dB if it is missing
        if (volume == null)
            return "1.0";
        if (volume.unit == Unit.DECIBEL)
            return Double.toString (Conversions.dbToLinear (volume.value == null ? 0 : volume.value.doubleValue ()));
        final double value = this.getDoubleValue (volume, Unit.LINEAR);
        return Double.toString (Conversions.dBToValue (value, maxLevelDB));
    }


    private String convertPanorama (final RealParameter pan)
    {
        if (pan == null)
            return "0";
        if (isLinearPanorama (pan))
            return Double.toString (pan.value == null ? 0 : Math.clamp (pan.value.doubleValue (), -1.0, 1.0));
        return Double.toString (this.getDoubleValue (pan, Unit.NORMALIZED) * 2.0 - 1);
    }


    /**
     * Check if a panorama is in the range of [-1..1] instead of the normalized range of [0..1].
     *
     * @param pan The panorama parameter
     * @return True if the unit is linear
     */
    private static boolean isLinearPanorama (final RealParameter pan)
    {
        return pan.unit == Unit.LINEAR && (pan.min == null || pan.min.doubleValue () < 0);
    }


    private String convertSendPanorama (final RealParameter pan)
    {
        if (pan == null || pan.value == null)
            return "0";
        // ProjectConverter up to version 1.2.14 did write the range of [-1..1]
        if (!isLinearPanorama (pan) && pan.min != null && pan.min.doubleValue () < 0)
            return this.getValueAsString (pan, Unit.NORMALIZED, "0");
        return this.convertPanorama (pan);
    }


    private String getValueAsString (final RealParameter parameter, final Unit supportedUnit, final String defaultValue)
    {
        if (parameter == null)
            return defaultValue;
        if (parameter.unit != supportedUnit)
            this.notifier.logError ("IDS_NOTIFY_UNIT_NOT_SUPPORTED", parameter.name, parameter.unit.toString ());
        if (parameter.value == null)
            return defaultValue;
        return parameter.value.toString ();
    }


    private double getDoubleValue (final RealParameter parameter, final Unit supportedUnit)
    {
        if (parameter.unit != supportedUnit)
            this.notifier.logError ("IDS_NOTIFY_UNIT_NOT_SUPPORTED", parameter.name, parameter.unit.toString ());
        return parameter.value == null ? 0 : parameter.value.doubleValue ();
    }


    private static boolean getBoolValue (final BoolParameter parameter, final boolean defaultValue)
    {
        if (parameter == null)
            return defaultValue;
        return parameter.value == null ? defaultValue : parameter.value.booleanValue ();
    }


    private static class Parameters
    {
        private Points                                tempoEnvelope;
        private Automation                            signatureAutomation;
        private TempoMap                              tempoMap;
        private Double                                tempo;
        private int                                   numerator;
        private int                                   denominator;
        private DawProjectContainer                   dawProject;
        private ReaperInstrumentWriter                instrumentWriter;
        /** The additional volume of the tracks whose samplers are not loud enough. */
        private final Map<Track, Double>              samplerVolumes   = new HashMap<> ();
        /** The names of the created media files by the path of the source file. */
        private final Map<String, String>             mediaFileNames   = new HashMap<> ();

        private final Map<Track, Chunk>               chunkMapping     = new HashMap<> ();
        private final Map<Channel, Track>             channelMapping   = new HashMap<> ();
        private final Map<Track, Integer>             trackMapping     = new HashMap<> ();
        private final Map<Parameter, DeviceParameter> deviceParameters = new HashMap<> ();
        private final Map<Send, SendReceive>          sendMapping      = new HashMap<> ();
        /** The MIDI envelopes which are stored on the tracks. */
        private final Map<Chunk, List<Automation>>    midiEnvelopes    = new HashMap<> ();
        /** The groups which have settings or content but are replaced by their master track. */
        private final Set<Track>                      lostGroups       = new LinkedHashSet<> ();
        private boolean                               hasMasterClips   = false;
        /** The clips without content and length in the order of the tracks. */
        private final Map<Track, Set<Clip>>           emptyClips       = new LinkedHashMap<> ();
        /** The original ports of the devices for external hardware. */
        private final List<String>                    hardwarePorts    = new ArrayList<> ();
        /** The created MIDI items of the tracks. */
        private final Map<Chunk, List<ItemRange>>     midiItems        = new HashMap<> ();
    }


    /**
     * Where an automated plug-in parameter needs to be written to.
     *
     * @param device The plug-in
     * @param fxChain The FX chain which contains the plug-in
     * @param pluginNode The node of the plug-in in the FX chain
     */
    private record DeviceParameter (Device device, Chunk fxChain, Node pluginNode)
    {
    }


    /**
     * Where a send was written to.
     *
     * @param trackChunk The chunk of the destination track
     * @param receiveNode The receive node in the destination track
     */
    private record SendReceive (Chunk trackChunk, Node receiveNode)
    {
    }


    /**
     * Automation points with their time unit.
     *
     * @param points The points
     * @param isBeats True if the positions of the points are in beats otherwise seconds
     */
    private record Automation (Points points, boolean isBeats)
    {
    }


    /**
     * The range of an item.
     *
     * @param start The absolute start in seconds
     * @param length The length in seconds
     * @param contentOffset The position in the clip content at which the item starts
     * @param contentDuration The length of the visible clip content
     * @param contentIsBeats True if the clip content is in beats otherwise seconds
     */
    private record ItemRange (double start, double length, double contentOffset, double contentDuration, boolean contentIsBeats)
    {
    }


    /**
     * A point of a MIDI envelope.
     *
     * @param position The position in the item in beats
     * @param value The MIDI value
     * @param isLinear True if the values up to the next point are interpolated
     */
    private record MidiPoint (double position, double value, boolean isLinear)
    {
    }


    private static class ParentClip
    {
        // The number of clips in which the content is wrapped
        int     level          = 0;
        // False if this is a repetition, e.g. a further pass of a loop
        boolean isFirst        = true;
        String  name;
        String  color;
        String  comment;
        boolean mute;
        // The fades of the parent clip in seconds
        double  fadeIn         = 0;
        double  fadeOut        = 0;
        // The absolute position at which the parent clip starts in seconds
        double  position       = 0;
        // The duration of the parent clip in seconds, -1 if not limited
        double  duration       = -1;

        // The time unit of the content of the parent clip, which is used by the following values
        boolean contentIsBeats = true;
        // An offset to the play start in the clip
        double  offset         = 0;
        // The start of the loop
        double  loopStart      = 0;
        // The end of the loop
        double  loopEnd        = -1;
    }
}
