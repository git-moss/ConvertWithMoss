// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;

import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.ContentType;
import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.Lane;
import com.bitwig.dawproject.MetaData;
import com.bitwig.dawproject.MixerRole;
import com.bitwig.dawproject.Parameter;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.Send;
import com.bitwig.dawproject.SendType;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.DeviceRole;
import com.bitwig.dawproject.device.Equalizer;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.BoolPoint;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Point;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;
import com.bitwig.dawproject.timeline.TimeSignaturePoint;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Video;
import com.bitwig.dawproject.timeline.Warps;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectDestination;
import de.mossgrabers.convertwithmoss.project.core.MixerTrack;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigClipWriter.ClipAutomation;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigClipWriter.ConvertedClip;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigClipWriter.MidiAutomation;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigClipWriter.ParameterAutomation;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigClipWriter.ValuePoint;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigEffectConverter.Setting;
import de.mossgrabers.convertwithmoss.project.format.reaper.BuiltinDeviceCreator;
import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.tools.FileUtils;


/**
 * Converts a dawproject structure to a Bitwig Studio project. Needs to be state-less. The project
 * is a folder which contains the project file and a sub-folder with the audio files and samples.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigProjectDestination extends AbstractProjectTask<BitwigProjectDestinationUI> implements IProjectDestination<BitwigProjectDestinationUI>
{
    private static final String SAMPLE_FOLDER       = "samples";
    /** Bitwig Studio only recognizes a folder as a project if it contains this empty file. */
    private static final String PROJECT_MARKER_FILE = ".bitwig-project";
    private static final String MSG_CLIP_AUTOMATION = "IDS_BITWIG_CLIP_AUTOMATION_NOT_WRITTEN";
    /** The maximum level of a channel, which is +6 dB. */
    private static final double MAXIMUM_VOLUME      = 2;
    /** Prevents messages about rounding errors. */
    private static final double TOLERANCE           = 0.001;
    private static final double POINT_TOLERANCE     = 0.01;
    /** The range which Bitwig displays for the automation of the tempo. */
    private static final double DEFAULT_MINIMUM_BPM = 100;
    private static final double DEFAULT_MAXIMUM_BPM = 150;


    /** A track, effect track or group. */
    private static class TrackInfo
    {
        String                            name;
        String                            color;
        /** Null if it is a channel without a track. */
        Track                             track;
        /** Null if there are no mixer settings. */
        Channel                           channel;
        boolean                           isGroup;
        boolean                           isEffect;
        final List<TrackInfo>             children          = new ArrayList<> ();
        /** The group which contains the track, null if it is on the top level. */
        TrackInfo                         parent;
        final List<BitwigObject>          noteClips         = new ArrayList<> ();
        final List<BitwigObject>          audioClips        = new ArrayList<> ();
        /** The launcher clips by the index of their scene. */
        final Map<Integer, BitwigObject>  noteSlots         = new TreeMap<> ();
        final Map<Integer, BitwigObject>  audioSlots        = new TreeMap<> ();
        /** The MIDI automation by its type, channel and controller. */
        final Map<String, MidiAutomation> automation        = new LinkedHashMap<> ();
        /** The number of mixer lanes in front of the MIDI automation, in the same order. */
        final List<Integer>               automationOffsets = new ArrayList<> ();
        /** The track or group in the written project. */
        BitwigObject                      bitwigObject;
        /** The track with the mixer settings. For a group it is its master track. */
        BitwigObject                      mixerTrack;
        /** The additional track, if there are notes and audio. */
        BitwigObject                      additionalTrack;


        boolean hasNotes ()
        {
            return !this.noteClips.isEmpty () || !this.noteSlots.isEmpty () || !this.automation.isEmpty ();
        }


        boolean hasAudio ()
        {
            return !this.audioClips.isEmpty () || !this.audioSlots.isEmpty ();
        }
    }


    /**
     * A parameter which can be automated.
     *
     * @param track The track which contains the parameter
     * @param parameter The parameter
     * @param name The name which Bitwig displays
     * @param converter Converts the values of the points, null if it can only be on or off
     */
    private record AutomationParameter (BitwigObject track, BitwigObject parameter, String name, DoubleUnaryOperator converter)
    {
        // Intentionally empty
    }


    /**
     * A parameter of a device which can be automated.
     *
     * @param track The track which contains the device
     * @param entry The entry in the list of the devices
     * @param deviceName The name of the device which Bitwig displays
     * @param parameterName The name of the parameter which Bitwig displays
     * @param path The path of the parameter
     * @param setting Converts the values of a Bitwig device, null for a plug-in and the on/off
     *            state
     */
    private record DeviceParameter (BitwigObject track, BitwigObject entry, String deviceName, String parameterName, String path, Setting setting)
    {
        // Intentionally empty
    }


    /**
     * The automation of a launcher clip.
     *
     * @param info The track
     * @param sceneIndex The index of the scene
     * @param clip The clip with the notes or audio, which has the same range
     * @param automation The automation
     */
    private record SceneAutomation (TrackInfo info, int sceneIndex, BitwigObject clip, ClipAutomation automation)
    {
        // Intentionally empty
    }


    /** The state of one conversion. */
    private static class Conversion
    {
        DawProjectContainer                             dawProject;
        IMediaFiles                                     mediaFiles;
        File                                            projectFolder;
        BitwigProjectTemplate                           template;
        TempoMap                                        tempoMap;
        BitwigClipWriter                                clipWriter;
        BitwigPluginWriter                              pluginWriter;
        /** All tracks in the order of the project. */
        final List<TrackInfo>                           allTracks        = new ArrayList<> ();
        final List<TrackInfo>                           topTracks        = new ArrayList<> ();
        final List<TrackInfo>                           effects          = new ArrayList<> ();
        TrackInfo                                       master;
        final Map<Track, TrackInfo>                     tracks           = new IdentityHashMap<> ();
        final Map<Channel, TrackInfo>                   channels         = new IdentityHashMap<> ();
        final Map<Parameter, List<AutomationParameter>> parameters       = new IdentityHashMap<> ();
        final Map<Parameter, List<DeviceParameter>>     deviceParameters = new IdentityHashMap<> ();
        /** The automation of parameters which is stored in the clips of the arranger. */
        final Map<TrackInfo, List<ParameterAutomation>> clipAutomation   = new LinkedHashMap<> ();
        final List<SceneAutomation>                     sceneAutomation  = new ArrayList<> ();
        /** The lanes of the parameters of the mixer and devices by the parameter of the track. */
        final Map<Record, BitwigObject>                 parameterLanes   = new IdentityHashMap<> ();
        /** The lanes of the MIDI automation by the track and the type. */
        final Map<TrackInfo, Map<String, BitwigObject>> midiLanes        = new IdentityHashMap<> ();
        /** The descriptions of the audio files by their path in the source project. */
        final Map<String, BitwigObject>                 audioFiles       = new HashMap<> ();
        /** The names of the tracks for each message. */
        final Map<String, Set<String>>                  messages         = new TreeMap<> ();


        void addMessage (final String messageID, final String trackName)
        {
            this.messages.computeIfAbsent (messageID, _ -> new LinkedHashSet<> ()).add (trackName);
        }


        void addParameter (final Parameter parameter, final AutomationParameter automationParameter)
        {
            if (parameter != null)
                this.parameters.computeIfAbsent (parameter, _ -> new ArrayList<> ()).add (automationParameter);
        }
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BitwigProjectDestination (final INotifier notifier)
    {
        super ("Bitwig Studio", "Bitwig", notifier, new BitwigProjectDestinationUI ("Bitwig"));
    }


    /** {@inheritDoc} */
    @Override
    public File getOutputLocation (final String projectName, final File outputPath)
    {
        return new File (outputPath, FileUtils.createSafeFilename (projectName));
    }


    /** {@inheritDoc} */
    @Override
    public boolean write (final DawProjectContainer dawProject, final File outputPath) throws IOException
    {
        try (final IMediaFiles mediaFiles = dawProject.getMediaFiles ())
        {
            final Conversion conversion = new Conversion ();
            conversion.dawProject = dawProject;
            conversion.mediaFiles = mediaFiles;
            conversion.projectFolder = this.getOutputLocation (dawProject.getName (), outputPath);

            final boolean isNewFolder = !conversion.projectFolder.exists ();
            final File sampleFolder = new File (conversion.projectFolder, SAMPLE_FOLDER);
            if (!sampleFolder.exists () && !sampleFolder.mkdirs ())
            {
                this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_OUTPUT_DIR");
                return false;
            }

            boolean isWritten = false;
            try
            {
                isWritten = this.writeProject (conversion);
            }
            finally
            {
                if (!isWritten && isNewFolder)
                {
                    this.deleteProjectFolder (sampleFolder);
                    this.deleteProjectFolder (conversion.projectFolder);
                }
            }
            return isWritten;
        }
    }


    private boolean writeProject (final Conversion conversion) throws IOException
    {
        final Project project = conversion.dawProject.getProject ();
        final BuiltinDeviceCreator deviceCreator = new BuiltinDeviceCreator (this.notifier, conversion.mediaFiles);
        deviceCreator.replaceHardwareInserts (conversion.dawProject);
        if (this.settingsConfiguration.useBuiltinDevices ())
            deviceCreator.replacePlugins (project);

        conversion.template = new BitwigProjectTemplate ();
        final List<BitwigObject> scenes = conversion.template.setNumberOfScenes (Math.max (1, project.scenes == null ? 0 : project.scenes.size ()));

        final double tempo = project.transport == null || project.transport.tempo == null || project.transport.tempo.value == null ? 120 : project.transport.tempo.value.doubleValue ();
        final Points tempoAutomation = project.arrangement == null ? null : project.arrangement.tempoAutomation;
        conversion.tempoMap = TempoMap.create (tempoAutomation, tempoAutomation == null || TimeUtils.updateIsBeats (tempoAutomation, true), tempo);
        conversion.clipWriter = new BitwigClipWriter (conversion.template, conversion.tempoMap, audio -> this.storeAudioFile (audio, conversion), conversion::addMessage);
        conversion.pluginWriter = new BitwigPluginWriter (this.notifier, conversion.template, conversion.mediaFiles);

        collectTracks (project.structure, null, conversion);
        if (project.arrangement != null && project.arrangement.lanes != null)
            this.convertArrangement (project.arrangement.lanes, null, true, conversion);
        this.convertScenes (project, scenes, conversion);
        if (this.isCancelled ())
            return false;

        createTracks (conversion);
        convertRouting (conversion);
        this.createDevices (conversion);
        if (this.isCancelled ())
            return false;
        convertTransport (project, tempo, conversion);
        if (project.arrangement != null)
        {
            if (project.arrangement.lanes != null)
                convertAutomation (project.arrangement.lanes, null, true, conversion);
            convertMarkers (project.arrangement.markers, conversion);
        }
        convertClipAutomation (conversion);
        addMissingMidiAutomation (conversion);
        addMidiAutomation (conversion);
        addSceneAutomation (conversion);
        finishTracks (conversion);

        fillMetadata (conversion);
        conversion.template.updateInfo ();
        for (final Map.Entry<String, Set<String>> message: conversion.messages.entrySet ())
            this.notifier.logError (message.getKey (), String.join (", ", message.getValue ()));
        if (this.isCancelled ())
            return false;

        final File projectFile = new File (conversion.projectFolder, conversion.projectFolder.getName () + ".bwproject");
        this.notifier.log ("IDS_NOTIFY_STORING", projectFile.getAbsolutePath ());
        try (final OutputStream out = new FileOutputStream (projectFile))
        {
            final boolean hasStates = conversion.pluginWriter.hasStates ();
            conversion.template.getFile ().write (out, hasStates);
            if (hasStates)
                conversion.pluginWriter.writeStates (out);
        }

        final Path markerFile = new File (conversion.projectFolder, PROJECT_MARKER_FILE).toPath ();
        if (!Files.exists (markerFile))
            Files.createFile (markerFile);
        return true;
    }

    // -----------------------------------------------------------
    // Collect the tracks and clips


    /**
     * Collect all tracks and channels.
     *
     * @param lanes The tracks and channels
     * @param parent The group which contains them, null if there is none
     * @param conversion The conversion
     */
    private static void collectTracks (final List<? extends Lane> lanes, final TrackInfo parent, final Conversion conversion)
    {
        if (lanes == null)
            return;
        for (final Lane lane: lanes)
        {
            final Track track = lane instanceof final Track laneTrack ? laneTrack : null;
            final TrackInfo info = new TrackInfo ();
            info.track = track;
            info.channel = track == null ? (Channel) lane : track.channel;
            info.name = lane.name == null ? "" : lane.name;
            info.color = lane.color;
            info.parent = parent;
            final MixerRole role = info.channel == null ? MixerRole.REGULAR : info.channel.role;
            info.isGroup = track != null && (!track.tracks.isEmpty () || hasContentType (track, ContentType.TRACKS)) || track == null && role == MixerRole.SUBMIX;

            if (role == MixerRole.MASTER && !info.isGroup)
            {
                // In projects which are created from Reaper projects the mixer settings of a group
                // are stored in a track inside of the group
                if (parent != null)
                {
                    parent.channel = info.channel;
                    register (info, parent, conversion);
                }
                else if (conversion.master == null)
                {
                    conversion.master = info;
                    register (info, info, conversion);
                }
                continue;
            }

            register (info, info, conversion);
            conversion.allTracks.add (info);
            info.isEffect = role == MixerRole.EFFECT_TRACK && !info.isGroup;
            if (info.isEffect)
                conversion.effects.add (info);
            else if (parent == null)
                conversion.topTracks.add (info);
            else
                parent.children.add (info);
            if (track != null)
                collectTracks (track.tracks, info, conversion);
        }
    }


    private static void register (final TrackInfo info, final TrackInfo target, final Conversion conversion)
    {
        if (info.track != null)
            conversion.tracks.put (info.track, target);
        if (info.channel != null)
            conversion.channels.put (info.channel, target);
    }


    private static boolean hasContentType (final Track track, final ContentType contentType)
    {
        if (track != null && track.contentType != null)
            for (final ContentType type: track.contentType)
                if (type == contentType)
                    return true;
        return false;
    }


    /**
     * Convert all clips of the arrangement.
     *
     * @param timeline The timeline
     * @param ownerTrack The track, null if not known yet
     * @param isBeats True if the time unit of the parent timeline is beats
     * @param conversion The conversion
     */
    private void convertArrangement (final Timeline timeline, final Track ownerTrack, final boolean isBeats, final Conversion conversion)
    {
        final Track track = timeline.track == null ? ownerTrack : timeline.track;
        final boolean timelineIsBeats = TimeUtils.updateIsBeats (timeline, isBeats);
        switch (timeline)
        {
            case final Lanes lanes:
                for (final Timeline lane: lanes.lanes)
                    this.convertArrangement (lane, track, timelineIsBeats, conversion);
                break;

            case final Clips clips:
                for (final Clip clip: clips.clips)
                {
                    if (this.isCancelled ())
                        return;
                    addArrangerClip (clip, track, timelineIsBeats, conversion);
                }
                break;

            // Notes and audio which are not in a clip
            case final Notes notes:
                final double end = notes.notes.stream ().mapToDouble (note -> note.time.doubleValue () + note.duration.doubleValue ()).max ().orElse (0);
                addArrangerClip (createClip (notes, end), track, timelineIsBeats, conversion);
                break;

            case final Warps warps:
                addArrangerClip (createClip (warps, warps.events.isEmpty () ? 0 : warps.events.getLast ().time), track, timelineIsBeats, conversion);
                break;

            case final Audio audio:
                addArrangerClip (createClip (audio, audio.duration), track, timelineIsBeats, conversion);
                break;

            case final Video _:
                conversion.addMessage ("IDS_BENTO_VIDEO_NOT_CONVERTED", track == null ? "?" : track.name);
                break;

            // Automation is converted after the tracks were created
            default:
                break;
        }
    }


    private static Clip createClip (final Timeline timeline, final double duration)
    {
        final Clip clip = new Clip ();
        clip.content = timeline;
        clip.contentTimeUnit = timeline.timeUnit;
        // The duration is in the unit of the content
        clip.playStart = Double.valueOf (0);
        clip.playStop = Double.valueOf (duration);
        return clip;
    }


    private static void addArrangerClip (final Clip clip, final Track track, final boolean isBeats, final Conversion conversion)
    {
        final TrackInfo info = conversion.tracks.get (track);
        if (info == null)
        {
            conversion.addMessage ("IDS_BITWIG_CLIPS_WITHOUT_TRACK", clip.name == null ? "?" : clip.name);
            return;
        }
        final Optional<ConvertedClip> convertedClip = conversion.clipWriter.convert (clip, info.name, isBeats, clip.time);
        if (convertedClip.isEmpty ())
            return;
        final BitwigObject noteClip = convertedClip.get ().noteClip ();
        final BitwigObject audioClip = convertedClip.get ().audioClip ();
        if (noteClip != null)
            info.noteClips.add (noteClip);
        if (audioClip != null)
            info.audioClips.add (audioClip);

        final BitwigObject bitwigClip = convertedClip.get ().getClip ();
        final double start = bitwigClip == null ? 0 : bitwigClip.getDouble (BitwigProjectTag.POSITION, 0);
        final List<ParameterAutomation> parameters = conversion.clipAutomation.computeIfAbsent (info, _ -> new ArrayList<> ());
        for (final ParameterAutomation automation: convertedClip.get ().playedAutomation ().parameters ())
            parameters.add (new ParameterAutomation (automation.parameter (), automation.unit (), automation.points ().stream ().map (point -> new ValuePoint (start + point.position (), point.value ())).toList ()));
        for (final MidiAutomation automation: convertedClip.get ().playedAutomation ().midi ())
            addMidiPoints (info, 0, automation.expression (), automation.channel (), automation.controller (), automation.points ().stream ().map (point -> new ValuePoint (start + point.position (), point.value ())).toList ());
    }


    /**
     * Add points of a MIDI controller, pitch bend or channel pressure.
     *
     * @param info The track
     * @param offset The number of mixer lanes in front of it, if it is a new lane
     * @param type The type
     * @param channel The MIDI channel
     * @param controller The controller
     * @param points The points
     */
    private static void addMidiPoints (final TrackInfo info, final int offset, final ExpressionType type, final int channel, final int controller, final List<ValuePoint> points)
    {
        final MidiAutomation automation = info.automation.computeIfAbsent (MidiAutomation.createKey (type, channel, controller), _ -> {

            info.automationOffsets.add (Integer.valueOf (offset));
            return new MidiAutomation (type, channel, controller, new ArrayList<> ());

        });
        BitwigClipWriter.appendPoints (automation.points (), points);
    }


    private void convertScenes (final Project project, final List<BitwigObject> bitwigScenes, final Conversion conversion)
    {
        if (project.scenes == null)
            return;
        for (int i = 0; i < project.scenes.size (); i++)
        {
            if (this.isCancelled ())
                return;
            final Scene scene = project.scenes.get (i);
            final BitwigObject bitwigScene = bitwigScenes.get (i);
            bitwigScene.set (BitwigProjectTag.SCENE_NAME, scene.name == null ? "" : scene.name);
            bitwigScene.set (BitwigProjectTag.SCENE_COLOR, toColor (scene.color));
            if (scene.content != null)
                addSceneClips (scene.content, i, null, true, conversion);
        }
    }


    private static void addSceneClips (final Timeline timeline, final int sceneIndex, final Track ownerTrack, final boolean isBeats, final Conversion conversion)
    {
        final Track track = timeline.track == null ? ownerTrack : timeline.track;
        final boolean timelineIsBeats = TimeUtils.updateIsBeats (timeline, isBeats);
        if (timeline instanceof final Lanes lanes)
        {
            for (final Timeline lane: lanes.lanes)
                addSceneClips (lane, sceneIndex, track, timelineIsBeats, conversion);
            return;
        }

        final TrackInfo info = conversion.tracks.get (track);
        if (!(timeline instanceof final ClipSlot clipSlot))
        {
            if (info != null)
                conversion.addMessage (MSG_CLIP_AUTOMATION, info.name);
            return;
        }
        if (clipSlot.clip == null)
            return;
        if (info == null)
        {
            conversion.addMessage ("IDS_BITWIG_CLIPS_WITHOUT_TRACK", clipSlot.clip.name == null ? "?" : clipSlot.clip.name);
            return;
        }
        final Optional<ConvertedClip> convertedClip = conversion.clipWriter.convert (clipSlot.clip, info.name, timelineIsBeats, 0);
        if (convertedClip.isEmpty ())
            return;
        if (convertedClip.get ().noteClip () != null)
            info.noteSlots.put (Integer.valueOf (sceneIndex), convertedClip.get ().noteClip ());
        if (convertedClip.get ().audioClip () != null)
            info.audioSlots.put (Integer.valueOf (sceneIndex), convertedClip.get ().audioClip ());

        final ClipAutomation automation = convertedClip.get ().automation ();
        final BitwigObject clip = convertedClip.get ().getClip ();
        if (clip == null || automation.midi ().isEmpty () && automation.parameters ().isEmpty ())
            return;
        // The clips of a group are on an additional track
        if (info.isGroup || info.isEffect || info == conversion.master)
        {
            conversion.addMessage (MSG_CLIP_AUTOMATION, info.name);
            return;
        }
        conversion.sceneAutomation.add (new SceneAutomation (info, sceneIndex, clip, automation));
    }

    // -----------------------------------------------------------
    // Create the tracks


    private static void createTracks (final Conversion conversion)
    {
        final BitwigObject projectGroup = conversion.template.getProjectGroup ();
        if (conversion.master == null)
        {
            conversion.master = new TrackInfo ();
            conversion.master.name = "Master";
        }
        final BitwigObject masterTrack = projectGroup.getObject (BitwigProjectTag.GROUP_MASTER);
        masterTrack.getObject (BitwigProjectTag.TRACK_OUTPUT).setTarget (BitwigProjectTag.OUTPUT_TARGET, conversion.template.getRootObject ());
        conversion.master.mixerTrack = masterTrack;
        setNameAndColor (masterTrack, conversion.master);
        if (conversion.master.hasNotes () || conversion.master.hasAudio ())
            conversion.addMessage ("IDS_BITWIG_CLIPS_NOT_WRITTEN", conversion.master.name);

        final List<BitwigObject> tracks = projectGroup.getObjects (BitwigProjectTag.GROUP_TRACKS);
        for (final TrackInfo info: conversion.topTracks)
            createTrack (info, tracks, conversion);
        for (final TrackInfo info: conversion.effects)
        {
            info.bitwigObject = conversion.template.createEffectTrack ();
            info.mixerTrack = info.bitwigObject;
            setNameAndColor (info.bitwigObject, info);
            projectGroup.getObjects (BitwigProjectTag.GROUP_EFFECTS).add (info.bitwigObject);
            if (info.hasNotes () || info.hasAudio ())
                conversion.addMessage ("IDS_BITWIG_CLIPS_NOT_WRITTEN", info.name);
        }

        // The sends need all effect tracks
        convertMixer (conversion.master, conversion);
        for (final TrackInfo info: conversion.allTracks)
            convertMixer (info, conversion);
    }


    private static void createTrack (final TrackInfo info, final List<BitwigObject> tracks, final Conversion conversion)
    {
        if (info.isGroup)
        {
            info.bitwigObject = conversion.template.createGroup ();
            info.mixerTrack = info.bitwigObject.getObject (BitwigProjectTag.GROUP_MASTER);
            setNameAndColor (info.mixerTrack, info);
            // A group of Bitwig cannot contain clips, put them on an additional track in the group
            final List<BitwigObject> children = info.bitwigObject.getObjects (BitwigProjectTag.GROUP_TRACKS);
            if (info.hasNotes () && info.hasAudio () && !isOverlapping (info))
                children.add (createContentTrack (info, BitwigProjectTag.KIND_HYBRID, conversion));
            else
            {
                if (info.hasNotes ())
                    children.add (createContentTrack (info, BitwigProjectTag.KIND_INSTRUMENT, conversion));
                if (info.hasAudio ())
                    children.add (createContentTrack (info, BitwigProjectTag.KIND_AUDIO, conversion));
            }
            for (final TrackInfo child: info.children)
                createTrack (child, children, conversion);
        }
        else
        {
            // Use the type of the clips and if there are none the one of the track
            final boolean hasInstrument = info.track != null && conversion.dawProject.getInstrument (info.track).isPresent ();
            final boolean isInstrument = info.hasNotes () || hasInstrument || hasContentType (info.track, ContentType.NOTES) || !info.hasAudio () && !hasContentType (info.track, ContentType.AUDIO);
            final boolean isAudio = info.hasAudio () || hasContentType (info.track, ContentType.AUDIO);
            // Notes and audio need different tracks if they are played at the same time
            final boolean isSplit = isInstrument && isAudio && isOverlapping (info);
            final int kind;
            if (isInstrument)
                kind = isAudio && !isSplit ? BitwigProjectTag.KIND_HYBRID : BitwigProjectTag.KIND_INSTRUMENT;
            else
                kind = BitwigProjectTag.KIND_AUDIO;
            info.bitwigObject = createContentTrack (info, kind, conversion);
            if (isSplit)
            {
                info.additionalTrack = createContentTrack (info, BitwigProjectTag.KIND_AUDIO, conversion);
                conversion.addMessage ("IDS_BITWIG_TRACK_SPLIT", info.name);
            }
            info.mixerTrack = info.bitwigObject;
        }
        setNameAndColor (info.bitwigObject, info);
        tracks.add (info.bitwigObject);

        if (info.additionalTrack != null)
            tracks.add (info.additionalTrack);
    }


    /**
     * Check if there are note and audio clips at the same position or in the same scene.
     *
     * @param info The track
     * @return True if they cannot be stored on one track
     */
    private static boolean isOverlapping (final TrackInfo info)
    {
        for (final Integer scene: info.noteSlots.keySet ())
            if (info.audioSlots.containsKey (scene))
                return true;
        for (final BitwigObject noteClip: info.noteClips)
        {
            final double start = noteClip.getDouble (BitwigProjectTag.POSITION, 0);
            final double end = start + noteClip.getDouble (BitwigProjectTag.DURATION, 0);
            for (final BitwigObject audioClip: info.audioClips)
            {
                final double audioStart = audioClip.getDouble (BitwigProjectTag.POSITION, 0);
                if (audioStart < end - TOLERANCE && audioStart + audioClip.getDouble (BitwigProjectTag.DURATION, 0) > start + TOLERANCE)
                    return true;
            }
        }
        return false;
    }


    /**
     * Create a track and add its clips.
     *
     * @param info The track
     * @param kind The kind of the track, only the matching clips are added
     * @param conversion The conversion
     * @return The track
     */
    private static BitwigObject createContentTrack (final TrackInfo info, final int kind, final Conversion conversion)
    {
        final boolean hasNotes = kind != BitwigProjectTag.KIND_AUDIO;
        final boolean hasAudio = kind != BitwigProjectTag.KIND_INSTRUMENT;
        final BitwigObject track = hasNotes ? conversion.template.createInstrumentTrack () : conversion.template.createAudioTrack ();
        track.set (BitwigProjectTag.TRACK_KIND, Integer.valueOf (kind));
        setNameAndColor (track, info);
        final BitwigObject content = track.getObject (BitwigProjectTag.TRACK_CONTENT);

        final List<BitwigObject> clips = new ArrayList<> ();
        final Map<Integer, BitwigObject> slotClips = new TreeMap<> ();
        if (hasNotes)
        {
            clips.addAll (info.noteClips);
            slotClips.putAll (info.noteSlots);
        }
        if (hasAudio)
        {
            clips.addAll (info.audioClips);
            slotClips.putAll (info.audioSlots);
        }
        clips.sort (Comparator.comparingDouble (clip -> clip.getDouble (BitwigProjectTag.POSITION, 0)));
        content.getObject (BitwigProjectTag.CONTENT_ARRANGER).set (BitwigProjectTag.EVENTS, clips);

        final List<BitwigObject> allClips = new ArrayList<> (clips);
        final List<BitwigObject> slots = content.getObject (BitwigProjectTag.CONTENT_LAUNCHER).getObjects (BitwigProjectTag.SLOTS);
        for (final Map.Entry<Integer, BitwigObject> slot: slotClips.entrySet ())
        {
            slots.get (slot.getKey ().intValue ()).set (BitwigProjectTag.SLOT_CLIP, slot.getValue ());
            allClips.add (slot.getValue ());
        }
        track.getObject (BitwigProjectTag.TRACK_CLIP_CONTENTS).set (BitwigProjectTag.CLIP_CONTENTS, new ArrayList<> (allClips.stream ().map (BitwigProjectTemplate::getContent).toList ()));
        return track;
    }


    private static void setNameAndColor (final BitwigObject bitwigObject, final TrackInfo info)
    {
        bitwigObject.set (BitwigProjectTag.TRACK_NAME, info.name);
        bitwigObject.set (BitwigProjectTag.TRACK_COLOR, toColor (info.color));
        if (info.track != null && info.track.loaded != null)
            bitwigObject.set (BitwigProjectTag.TRACK_IS_ACTIVE, info.track.loaded);
    }


    /**
     * Convert the settings of the mixer except the outputs.
     *
     * @param info The track
     * @param conversion The conversion
     */
    private static void convertMixer (final TrackInfo info, final Conversion conversion)
    {
        final List<BitwigObject> tracks = new ArrayList<> ();
        tracks.add (info.mixerTrack);
        if (info.additionalTrack != null)
            tracks.add (info.additionalTrack);
        for (final BitwigObject track: tracks)
        {
            final BitwigObject mixer = track.getObject (BitwigProjectTag.TRACK_MIXER);
            final Channel channel = info.channel;
            final double volume = MixerTrack.getVolume (channel);
            if (volume > MAXIMUM_VOLUME + TOLERANCE)
                conversion.addMessage ("IDS_BITWIG_VOLUME_LIMITED", info.name);
            final BitwigObject volumeParameter = mixer.getObject (BitwigProjectTag.MIXER_VOLUME);
            volumeParameter.set (BitwigProjectTag.PARAMETER_VALUE, Double.valueOf (toLevel (volume, MAXIMUM_VOLUME)));
            final BitwigObject panoramaParameter = mixer.getObject (BitwigProjectTag.MIXER_PANORAMA);
            panoramaParameter.set (BitwigProjectTag.PARAMETER_VALUE, Double.valueOf (channel == null || channel.pan == null || channel.pan.value == null ? 0 : getPanoramaConverter (channel.pan, channel.pan.unit).applyAsDouble (channel.pan.value.doubleValue ())));
            final BitwigObject muteParameter = mixer.getObject (BitwigProjectTag.MIXER_MUTE);
            muteParameter.set (BitwigProjectTag.PARAMETER_SWITCH, Boolean.valueOf (channel != null && channel.mute != null && Boolean.TRUE.equals (channel.mute.value)));
            mixer.set (BitwigProjectTag.MIXER_SOLO, Boolean.valueOf (channel != null && Boolean.TRUE.equals (channel.solo)));
            if (channel != null)
            {
                conversion.addParameter (channel.volume, new AutomationParameter (track, volumeParameter, "Volume", createVolumeConverter (channel.volume, MAXIMUM_VOLUME)));
                conversion.addParameter (channel.pan, new AutomationParameter (track, panoramaParameter, "Pan", channel.pan == null ? null : getPanoramaConverter (channel.pan, channel.pan.unit)));
                conversion.addParameter (channel.mute, new AutomationParameter (track, muteParameter, "Mute", null));
            }

            // All tracks except the master have a send to each effect track
            if (info != conversion.master)
                convertSends (info, track, mixer, conversion);
        }
    }


    private static void convertSends (final TrackInfo info, final BitwigObject track, final BitwigObject mixer, final Conversion conversion)
    {
        final List<Send> sends = info.channel == null || info.channel.sends == null ? new ArrayList<> () : new ArrayList<> (info.channel.sends);
        final List<BitwigObject> bitwigSends = new ArrayList<> ();
        for (final TrackInfo effect: conversion.effects)
        {
            final BitwigObject bitwigSend = conversion.template.createSend (effect.mixerTrack);
            bitwigSends.add (bitwigSend);
            final Optional<Send> optSend = sends.stream ().filter (send -> send.destination != null && conversion.channels.get (send.destination) == effect).findFirst ();
            if (optSend.isEmpty ())
                continue;

            final Send send = optSend.get ();
            sends.remove (send);
            final double volume = send.volume == null || send.volume.value == null ? 1 : createVolumeFactorConverter (send.volume.unit).applyAsDouble (send.volume.value.doubleValue ());
            if (volume > 1 + TOLERANCE)
                conversion.addMessage ("IDS_BITWIG_SEND_LIMITED", info.name);
            final BitwigObject level = bitwigSend.getObject (BitwigProjectTag.SEND_LEVEL);
            level.set (BitwigProjectTag.PARAMETER_VALUE, Double.valueOf (toLevel (volume, 1)));
            bitwigSend.set (BitwigProjectTag.SEND_IS_ENABLED, Boolean.valueOf (send.enable == null || !Boolean.FALSE.equals (send.enable.value)));
            conversion.addParameter (send.volume, new AutomationParameter (track, level, effect.name, createVolumeConverter (send.volume, 1)));
            if (send.type == SendType.PRE)
                bitwigSend.set (BitwigProjectTag.SEND_MODE, Integer.valueOf (BitwigProjectTag.SEND_MODE_PRE));
        }
        mixer.set (BitwigProjectTag.MIXER_SENDS, bitwigSends);
        // Bitwig has only sends to effect tracks
        if (!sends.isEmpty ())
            conversion.addMessage ("IDS_BITWIG_SEND_NOT_WRITTEN", info.name);
    }


    private static void convertRouting (final Conversion conversion)
    {
        for (final TrackInfo info: conversion.allTracks)
        {
            TrackInfo target = info.channel == null || info.channel.destination == null ? null : conversion.channels.get (info.channel.destination);
            if (target == null || target == info)
                target = info.parent == null ? conversion.master : info.parent;
            setOutput (info.mixerTrack, target.mixerTrack);
            if (info.additionalTrack != null)
                setOutput (info.additionalTrack, target.mixerTrack);
            if (!info.isGroup)
                continue;
            // The tracks with the clips of the group
            for (final BitwigObject child: info.bitwigObject.getObjects (BitwigProjectTag.GROUP_TRACKS))
                if (child.getObject (BitwigProjectTag.TRACK_OUTPUT) != null)
                    setOutput (child, info.mixerTrack);
        }

        setInput (conversion.master.mixerTrack, conversion);
        for (final TrackInfo info: conversion.allTracks)
        {
            setInput (info.mixerTrack, conversion);
            setInput (info.additionalTrack, conversion);
            if (info.isGroup)
                for (final BitwigObject child: info.bitwigObject.getObjects (BitwigProjectTag.GROUP_TRACKS))
                    setInput (child, conversion);
        }
    }


    private static void setOutput (final BitwigObject track, final BitwigObject target)
    {
        track.getObject (BitwigProjectTag.TRACK_OUTPUT).setTarget (BitwigProjectTag.OUTPUT_TARGET, target);
    }


    private static void setInput (final BitwigObject track, final Conversion conversion)
    {
        final BitwigObject input = track == null ? null : track.getObject (BitwigProjectTag.TRACK_INPUT);
        if (input != null)
            input.setTarget (BitwigProjectTag.INPUT_SOURCE, conversion.template.getRootObject ());
    }


    private void createDevices (final Conversion conversion) throws IOException
    {
        final BitwigInstrumentWriter instrumentWriter = new BitwigInstrumentWriter (this.notifier, this::isCancelled, conversion.projectFolder);
        for (final TrackInfo info: conversion.allTracks)
        {
            if (this.isCancelled ())
                return;
            final Optional<ProjectInstrument> instrument = info.track == null || info.isGroup ? Optional.empty () : conversion.dawProject.getInstrument (info.track);
            if (instrument.isPresent () && !instrument.get ().source ().getMultisampleSource ().getNonEmptyGroups (false).isEmpty ())
            {
                final IInstrumentSource source = instrument.get ().source ();
                final BitwigObject device = instrument.get ().isDrumKit () ? instrumentWriter.createDrumMachine (source, conversion.template.createDrumMachine ()) : instrumentWriter.createSampler (source);
                final BitwigObject entry = conversion.template.createDeviceEntry (device, device.getString (BitwigTag.DEVICE_PRESET_NAME));
                info.bitwigObject.getObject (BitwigProjectTag.TRACK_DEVICES).getObjects (BitwigProjectTag.DEVICE_LIST).add (entry);
            }

            createPlugins (info, instrument.isPresent (), conversion);
        }
        createPlugins (conversion.master, false, conversion);
    }


    /**
     * Create all plug-ins of a track.
     *
     * @param info The track
     * @param hasInstrument True if the sound of the track was converted to a Sampler
     * @param conversion The conversion
     */
    private static void createPlugins (final TrackInfo info, final boolean hasInstrument, final Conversion conversion)
    {
        if (info.channel == null || info.channel.devices == null)
            return;
        for (final Device device: info.channel.devices)
        {
            if (hasInstrument && ProjectInstrument.isReaperSampler (device))
                continue;
            createPlugin (device, info, info.mixerTrack, conversion);
            // The audio of the additional track needs the effects as well
            if (info.additionalTrack != null && device.deviceRole != DeviceRole.INSTRUMENT && device.deviceRole != DeviceRole.NOTE_FX)
                createPlugin (device, info, info.additionalTrack, conversion);
        }
    }


    private static void createPlugin (final Device device, final TrackInfo info, final BitwigObject track, final Conversion conversion)
    {
        final String deviceName = device.deviceName == null ? device.name : device.deviceName;
        final String effectID = BitwigEffectConverter.getDeviceID (device);
        if (effectID != null)
        {
            createEffects (device, effectID, info, track, conversion);
            return;
        }

        final Optional<HardwareDevice> hardwareDevice = conversion.dawProject.getHardwareDevice (device);
        final Optional<BitwigObject> optEntry;
        if (hardwareDevice.isPresent ())
        {
            final BitwigObject hardwareEntry = conversion.template.createEffectEntry (hardwareDevice.get ().isInstrument () ? HardwareDevice.INSTRUMENT_ID : HardwareDevice.EFFECT_ID);
            final BitwigObject bitwigDevice = hardwareEntry.getObject (BitwigProjectTag.DEVICE);
            BitwigHardwareConverter.write (hardwareDevice.get (), BitwigHardwareConverter.findNoteChannel (conversion.dawProject.getProject (), info.track), bitwigDevice);
            if (device.enabled != null)
                bitwigDevice.set (BitwigTag.IS_ACTIVE, Boolean.valueOf (!Boolean.FALSE.equals (device.enabled.value)));
            conversion.addMessage ("IDS_NOTIFY_HARDWARE_PORTS", hardwareDevice.get ().describePorts (info.name));
            optEntry = Optional.of (hardwareEntry);
        }
        else
            optEntry = conversion.pluginWriter.createPlugin (device);
        if (optEntry.isEmpty ())
        {
            conversion.addMessage ("IDS_BITWIG_DEVICES_NOT_WRITTEN", info.name + " - " + deviceName);
            return;
        }

        final BitwigObject entry = optEntry.get ();
        track.getObject (BitwigProjectTag.TRACK_DEVICES).getObjects (BitwigProjectTag.DEVICE_LIST).add (entry);
        if (device.enabled != null)
            conversion.deviceParameters.computeIfAbsent (device.enabled, _ -> new ArrayList<> ()).add (new DeviceParameter (track, entry, deviceName, "On/Off", BitwigProjectTag.PATH_ENABLED, null));
        if (device.automatedParameters == null)
            return;
        for (final Parameter parameter: device.automatedParameters)
            if (parameter instanceof RealParameter && parameter.parameterID != null)
            {
                final String path = BitwigPluginWriter.getParameterPath (device, parameter.parameterID.intValue ());
                final String name = parameter.name == null ? "" : parameter.name;
                conversion.deviceParameters.computeIfAbsent (parameter, _ -> new ArrayList<> ()).add (new DeviceParameter (track, entry, deviceName, name, path, null));
            }
    }


    /**
     * Create a Bitwig device. An equalizer with more than 8 bands needs several ones.
     *
     * @param device The device to convert
     * @param effectID The ID of the Bitwig device
     * @param info The track
     * @param track The track to which the device is added
     * @param conversion The conversion
     */
    private static void createEffects (final Device device, final String effectID, final TrackInfo info, final BitwigObject track, final Conversion conversion)
    {
        final Equalizer equalizer = device instanceof final Equalizer eq ? eq : null;
        if (equalizer != null && !BitwigEffectConverter.isUsed (equalizer))
            return;

        final List<String> unsupportedSettings = new ArrayList<> ();
        final int numberOfDevices = equalizer == null ? 1 : BitwigEffectConverter.getNumberOfDevices (equalizer);
        String deviceName = "";
        for (int i = 0; i < numberOfDevices; i++)
        {
            final BitwigObject entry = conversion.template.createEffectEntry (effectID);
            final BitwigObject effect = entry.getObject (BitwigProjectTag.DEVICE);
            deviceName = effect.getString (BitwigProjectTag.DEVICE_NAME);
            final List<Setting> settings = BitwigEffectConverter.fillDevice (device, i, effect, unsupportedSettings);
            if (device.name != null && !device.name.equals (deviceName))
                effect.set (BitwigTag.DEVICE_PRESET_NAME, device.name);
            track.getObject (BitwigProjectTag.TRACK_DEVICES).getObjects (BitwigProjectTag.DEVICE_LIST).add (entry);

            if (device.enabled != null)
            {
                effect.set (BitwigTag.IS_ACTIVE, Boolean.valueOf (!Boolean.FALSE.equals (device.enabled.value)));
                conversion.deviceParameters.computeIfAbsent (device.enabled, _ -> new ArrayList<> ()).add (new DeviceParameter (track, entry, deviceName, "On/Off", BitwigProjectTag.PATH_ENABLED, null));
            }
            for (final Setting setting: settings)
                conversion.deviceParameters.computeIfAbsent (setting.parameter (), _ -> new ArrayList<> ()).add (new DeviceParameter (track, entry, deviceName, BitwigEffectConverter.getName (setting.id ()), setting.getPath (), setting));
        }
        if (!unsupportedSettings.isEmpty ())
            conversion.addMessage ("IDS_BITWIG_DEVICE_SETTINGS_NOT_WRITTEN", info.name + " - " + deviceName + " (" + String.join (", ", unsupportedSettings) + ")");
    }

    // -----------------------------------------------------------
    // Transport and automation


    private static void convertTransport (final Project project, final double tempo, final Conversion conversion)
    {
        final BitwigObject transport = conversion.template.getTransport ();
        transport.getObject (BitwigProjectTag.TEMPO).set (BitwigProjectTag.PARAMETER_VALUE, Double.valueOf (tempo));
        transport.set (BitwigProjectTag.TEMPO_MINIMUM, Double.valueOf (Math.min (tempo, DEFAULT_MINIMUM_BPM)));
        transport.set (BitwigProjectTag.TEMPO_MAXIMUM, Double.valueOf (Math.max (tempo, DEFAULT_MAXIMUM_BPM)));
        final boolean hasSignature = project.transport != null && project.transport.timeSignature != null && project.transport.timeSignature.numerator != null && project.transport.timeSignature.denominator != null;
        final int signature = hasSignature ? new BitwigTimeSignature (project.transport.timeSignature.numerator.intValue (), project.transport.timeSignature.denominator.intValue ()).encode () : new BitwigTimeSignature (4, 4).encode ();
        transport.getObject (BitwigProjectTag.TIME_SIGNATURE).set (BitwigProjectTag.TIME_SIGNATURE_VALUE, Integer.valueOf (signature));
        if (project.arrangement == null)
            return;

        final List<BitwigObject> lanes = transport.getObject (BitwigProjectTag.TRACK_AUTOMATION).getObjects (BitwigProjectTag.AUTOMATION_LANES);
        final Points tempoAutomation = project.arrangement.tempoAutomation;
        if (tempoAutomation != null)
        {
            final List<ValuePoint> points = BitwigClipWriter.createValuePoints (tempoAutomation, createTimeConverter (TimeUtils.updateIsBeats (tempoAutomation, true), conversion), DoubleUnaryOperator.identity ());
            if (!points.isEmpty ())
            {
                final BitwigObject lane = conversion.template.getTempoLane ();
                setLanePoints (lane, points);
                lanes.add (lane);
                transport.set (BitwigProjectTag.TEMPO_MINIMUM, Double.valueOf (Math.min (DEFAULT_MINIMUM_BPM, points.stream ().mapToDouble (ValuePoint::value).min ().getAsDouble ())));
                transport.set (BitwigProjectTag.TEMPO_MAXIMUM, Double.valueOf (Math.max (DEFAULT_MAXIMUM_BPM, points.stream ().mapToDouble (ValuePoint::value).max ().getAsDouble ())));
            }
        }

        final Points signatureAutomation = project.arrangement.timeSignatureAutomation;
        if (signatureAutomation == null || signatureAutomation.points.isEmpty ())
            return;
        final BitwigObject lane = conversion.template.getSignatureLane ();
        final BitwigObject pointsObject = lane.getObject (BitwigProjectTag.LANE_CONTENT).getObject (BitwigProjectTag.LANE_POINTS);
        final BitwigObject pointTemplate = pointsObject.getObjects (BitwigProjectTag.EVENTS).getFirst ();
        final DoubleUnaryOperator timeConverter = createTimeConverter (TimeUtils.updateIsBeats (signatureAutomation, true), conversion);
        final List<BitwigObject> bitwigPoints = new ArrayList<> ();
        for (final Point point: signatureAutomation.points)
            if (point instanceof final TimeSignaturePoint signaturePoint)
            {
                final BitwigObject bitwigPoint = pointTemplate.copy ();
                bitwigPoint.set (BitwigProjectTag.POSITION, Double.valueOf (timeConverter.applyAsDouble (point.time.doubleValue ())));
                bitwigPoint.set (BitwigProjectTag.POINT_SIGNATURE, Integer.valueOf (new BitwigTimeSignature (signaturePoint.numerator.intValue (), signaturePoint.denominator.intValue ()).encode ()));
                bitwigPoints.add (bitwigPoint);
            }
        if (bitwigPoints.isEmpty ())
            return;
        pointsObject.set (BitwigProjectTag.EVENTS, bitwigPoints);
        lanes.add (lane);
    }


    private static DoubleUnaryOperator createTimeConverter (final boolean isBeats, final Conversion conversion)
    {
        return isBeats ? DoubleUnaryOperator.identity () : position -> TempoConverter.secondsToBeats (position, conversion.tempoMap.getTempoChanges ());
    }


    private static void convertMarkers (final Markers markers, final Conversion conversion)
    {
        if (markers == null)
            return;
        final DoubleUnaryOperator timeConverter = createTimeConverter (TimeUtils.updateIsBeats (markers, true), conversion);
        final List<BitwigObject> bitwigMarkers = conversion.template.getTransport ().getObject (BitwigProjectTag.TRANSPORT_MARKERS).getObjects (BitwigProjectTag.EVENTS);
        for (final Marker marker: markers.markers.stream ().sorted (Comparator.comparingDouble (marker -> marker.time)).toList ())
        {
            final BitwigObject bitwigMarker = conversion.template.createMarker ();
            bitwigMarker.set (BitwigProjectTag.POSITION, Double.valueOf (timeConverter.applyAsDouble (marker.time)));
            bitwigMarker.set (BitwigProjectTag.MARKER_NAME, marker.name == null ? "" : marker.name);
            bitwigMarker.set (BitwigProjectTag.MARKER_COLOR, toColor (marker.color));
            bitwigMarkers.add (bitwigMarker);
        }
    }


    /**
     * Convert the automation of the arrangement.
     *
     * @param timeline The timeline
     * @param ownerTrack The track, null if not known yet
     * @param isBeats True if the time unit of the parent timeline is beats
     * @param conversion The conversion
     */
    private static void convertAutomation (final Timeline timeline, final Track ownerTrack, final boolean isBeats, final Conversion conversion)
    {
        final Track track = timeline.track == null ? ownerTrack : timeline.track;
        final boolean timelineIsBeats = TimeUtils.updateIsBeats (timeline, isBeats);
        if (timeline instanceof final Lanes lanes)
        {
            for (final Timeline lane: lanes.lanes)
                convertAutomation (lane, track, timelineIsBeats, conversion);
            return;
        }
        if (!(timeline instanceof final Points points) || points.points.isEmpty ())
            return;

        final DoubleUnaryOperator timeConverter = createTimeConverter (timelineIsBeats, conversion);
        final TrackInfo info = conversion.tracks.get (track);
        final String trackName = info == null ? "?" : info.name;
        final ExpressionType type = points.target == null ? null : points.target.expression;
        if (type == ExpressionType.CHANNEL_CONTROLLER || type == ExpressionType.CHANNEL_PRESSURE || type == ExpressionType.PITCH_BEND)
        {
            if (info == null || info.isEffect || info == conversion.master)
                conversion.addMessage ("IDS_BITWIG_AUTOMATION_NOT_WRITTEN", trackName);
            else
                addMidiPoints (info, info.mixerTrack.getObject (BitwigProjectTag.TRACK_AUTOMATION).getObjects (BitwigProjectTag.AUTOMATION_LANES).size (), type, points.target.channel == null ? 0 : points.target.channel.intValue (), points.target.controller == null ? 0 : points.target.controller.intValue (), BitwigClipWriter.createValuePoints (points, timeConverter, BitwigClipWriter.getMidiConverter (type)));
            return;
        }

        final List<DeviceParameter> deviceParameters = points.target == null || points.target.parameter == null ? null : conversion.deviceParameters.get (points.target.parameter);
        if (deviceParameters != null)
        {
            for (final DeviceParameter deviceParameter: deviceParameters)
                addDeviceLane (points, deviceParameter, timeConverter, conversion);
            return;
        }

        final List<AutomationParameter> parameters = points.target == null || points.target.parameter == null ? null : conversion.parameters.get (points.target.parameter);
        if (parameters == null)
        {
            final String parameterName = points.target == null || points.target.parameter == null || points.target.parameter.name == null ? "" : ": " + points.target.parameter.name;
            conversion.addMessage ("IDS_BITWIG_AUTOMATION_NOT_WRITTEN", trackName + parameterName);
            return;
        }
        for (final AutomationParameter parameter: parameters)
            addMixerLane (points, parameter, timeConverter, conversion);
    }


    private static void addMixerLane (final Points points, final AutomationParameter parameter, final DoubleUnaryOperator timeConverter, final Conversion conversion)
    {
        final boolean isSwitch = parameter.converter == null;
        final BitwigObject lane = conversion.template.createMixerLane (isSwitch);
        if (isSwitch)
            setSwitchPoints (lane, points, timeConverter);
        else
        {
            final List<ValuePoint> valuePoints = createMixerPoints (points, parameter, timeConverter, conversion);
            if (valuePoints.isEmpty ())
                return;
            setLanePoints (lane, valuePoints);
        }
        final BitwigObject target = lane.getObject (BitwigProjectTag.LANE_TARGET);
        target.set (BitwigProjectTag.TARGET_PARAMETER, parameter.parameter);
        conversion.parameterLanes.put (parameter, lane);
        target.set (BitwigProjectTag.TARGET_DEVICE_NAME, "Mixer");
        target.set (BitwigProjectTag.TARGET_PARAMETER_NAME, parameter.name);
        parameter.track.getObject (BitwigProjectTag.TRACK_AUTOMATION).getObjects (BitwigProjectTag.AUTOMATION_LANES).add (lane);
    }


    private static List<ValuePoint> createMixerPoints (final Points points, final AutomationParameter parameter, final DoubleUnaryOperator timeConverter, final Conversion conversion)
    {
        // The points can have another unit than the parameter
        DoubleUnaryOperator converter = parameter.converter;
        if (points.unit != null && points.target.parameter instanceof final RealParameter realParameter && points.unit != realParameter.unit)
            converter = "Pan".equals (parameter.name) ? getPanoramaConverter (realParameter, points.unit) : createLevelConverter (points.unit, parameter.parameter.getClassID () == conversion.master.mixerTrack.getObject (BitwigProjectTag.TRACK_MIXER).getObject (BitwigProjectTag.MIXER_VOLUME).getClassID () ? MAXIMUM_VOLUME : 1);
        return BitwigClipWriter.createValuePoints (points, timeConverter, converter);
    }


    private static void addDeviceLane (final Points points, final DeviceParameter parameter, final DoubleUnaryOperator timeConverter, final Conversion conversion)
    {
        final boolean isSwitch = !(points.target.parameter instanceof RealParameter);
        final BitwigObject lane = conversion.template.createDeviceLane (isSwitch);
        if (isSwitch)
            setSwitchPoints (lane, points, timeConverter);
        else
        {
            final List<ValuePoint> valuePoints = BitwigClipWriter.createValuePoints (points, timeConverter, createDeviceConverter (points, parameter));
            if (valuePoints.isEmpty ())
                return;
            setLanePoints (lane, valuePoints);
        }
        final BitwigObject target = lane.getObject (BitwigProjectTag.LANE_TARGET);
        conversion.parameterLanes.put (parameter, lane);
        if (parameter.setting != null)
            parameter.setting.fillRange (target.getObject (BitwigProjectTag.TARGET_RANGE));
        target.set (BitwigProjectTag.TARGET_DEVICE, parameter.entry);
        target.set (BitwigProjectTag.TARGET_PATH, parameter.path);
        target.set (BitwigProjectTag.TARGET_DEVICE_NAME, parameter.deviceName);
        target.set (BitwigProjectTag.TARGET_PARAMETER_NAME, parameter.parameterName);
        parameter.track.getObject (BitwigProjectTag.TRACK_AUTOMATION).getObjects (BitwigProjectTag.AUTOMATION_LANES).add (lane);
    }


    private static DoubleUnaryOperator createDeviceConverter (final Points points, final DeviceParameter parameter)
    {
        return parameter.setting == null ? createNormalizer (points) : value -> parameter.setting.fromModel (value, points.unit);
    }


    /**
     * Create a converter for the values of a plug-in parameter, which are always in the range of
     * [0..1] in Bitwig.
     *
     * @param points The automation of the parameter
     * @return The converter
     */
    private static DoubleUnaryOperator createNormalizer (final Points points)
    {
        final RealParameter parameter = (RealParameter) points.target.parameter;
        final Unit unit = points.unit == null ? parameter.unit : points.unit;
        final double minimum = parameter.min == null ? 0 : parameter.min.doubleValue ();
        final double range = (parameter.max == null ? 1 : parameter.max.doubleValue ()) - minimum;
        if (unit == Unit.NORMALIZED || range <= 0)
            return value -> Math.clamp (value, 0, 1);
        return value -> Math.clamp ((value - minimum) / range, 0, 1);
    }


    private static void setSwitchPoints (final BitwigObject lane, final Points points, final DoubleUnaryOperator timeConverter)
    {
        final BitwigObject pointsObject = lane.getObject (BitwigProjectTag.LANE_CONTENT).getObject (BitwigProjectTag.LANE_POINTS);
        final BitwigObject pointTemplate = pointsObject.getObjects (BitwigProjectTag.EVENTS).getFirst ();
        final List<BitwigObject> bitwigPoints = new ArrayList<> ();
        for (final Point point: points.points)
        {
            final BitwigObject bitwigPoint = pointTemplate.copy ();
            bitwigPoint.set (BitwigProjectTag.POSITION, Double.valueOf (timeConverter.applyAsDouble (point.time.doubleValue ())));
            bitwigPoint.set (BitwigProjectTag.POINT_SWITCH, Boolean.valueOf (point instanceof final BoolPoint boolPoint && Boolean.TRUE.equals (boolPoint.value) || point instanceof final RealPoint realPoint && realPoint.value != null && realPoint.value.doubleValue () >= 0.5));
            bitwigPoints.add (bitwigPoint);
        }
        pointsObject.set (BitwigProjectTag.EVENTS, bitwigPoints);
    }


    private static void setLanePoints (final BitwigObject lane, final List<ValuePoint> points)
    {
        BitwigClipWriter.setPoints (lane.getObject (BitwigProjectTag.LANE_CONTENT).getObject (BitwigProjectTag.LANE_POINTS), points);
    }


    /**
     * Convert the automation of parameters which is stored in the clips of the arranger.
     *
     * @param conversion The conversion
     */
    private static void convertClipAutomation (final Conversion conversion)
    {
        for (final Map.Entry<TrackInfo, List<ParameterAutomation>> entry: conversion.clipAutomation.entrySet ())
        {
            final TrackInfo info = entry.getKey ();
            final Map<Parameter, ParameterAutomation> automations = new LinkedHashMap<> ();
            entry.getValue ().sort (Comparator.comparingDouble (automation -> automation.points ().getFirst ().position ()));
            for (final ParameterAutomation automation: entry.getValue ())
                BitwigClipWriter.appendPoints (automations.computeIfAbsent (automation.parameter (), _ -> new ParameterAutomation (automation.parameter (), automation.unit (), new ArrayList<> ())).points (), automation.points ());
            for (final ParameterAutomation automation: automations.values ())
                if (!hasLane (automation.parameter (), conversion))
                    convertAutomation (automation.toTimeline (), info.track, true, conversion);
                else if (!isInLane (automation, conversion))
                    conversion.addMessage (MSG_CLIP_AUTOMATION, info.name);
        }
    }


    private static List<Record> getTrackParameters (final Parameter parameter, final Conversion conversion)
    {
        final List<Record> result = new ArrayList<> (conversion.deviceParameters.getOrDefault (parameter, List.of ()));
        result.addAll (conversion.parameters.getOrDefault (parameter, List.of ()));
        return result;
    }


    /**
     * Projects of Bitwig 5 contain the automation of the clips also in the lanes of the track.
     *
     * @param automation The automation of the clips
     * @param conversion The conversion
     * @return True if the lane already contains most of the points
     */
    private static boolean isInLane (final ParameterAutomation automation, final Conversion conversion)
    {
        final Record trackParameter = getTrackParameters (automation.parameter (), conversion).getFirst ();
        final BitwigObject lane = conversion.parameterLanes.get (trackParameter);
        if (lane == null || !(automation.parameter () instanceof RealParameter))
            return false;
        final List<BitwigObject> lanePoints = lane.getObject (BitwigProjectTag.LANE_CONTENT).getObject (BitwigProjectTag.LANE_POINTS).getObjects (BitwigProjectTag.EVENTS);
        final List<ValuePoint> points = createLanePoints (automation, trackParameter, conversion);
        final long count = points.stream ().filter (point -> lanePoints.stream ().anyMatch (lanePoint -> Math.abs (lanePoint.getDouble (BitwigProjectTag.POSITION, 0) - point.position ()) < POINT_TOLERANCE && Math.abs (lanePoint.getDouble (BitwigProjectTag.POINT_VALUE, 0) - point.value ()) < POINT_TOLERANCE)).count ();
        return count * 2 > points.size ();
    }


    private static List<ValuePoint> createLanePoints (final ParameterAutomation automation, final Record trackParameter, final Conversion conversion)
    {
        final Points timeline = automation.toTimeline ();
        if (trackParameter instanceof final AutomationParameter mixerParameter)
            return createMixerPoints (timeline, mixerParameter, DoubleUnaryOperator.identity (), conversion);
        return BitwigClipWriter.createValuePoints (timeline, DoubleUnaryOperator.identity (), createDeviceConverter (timeline, (DeviceParameter) trackParameter));
    }


    private static boolean hasLane (final Parameter parameter, final Conversion conversion)
    {
        return getTrackParameters (parameter, conversion).stream ().anyMatch (conversion.parameterLanes::containsKey);
    }


    /**
     * Each lane needs at least 1 point in the arranger. Therefore, add one for all MIDI automation
     * which is only used by launcher clips.
     *
     * @param conversion The conversion
     */
    private static void addMissingMidiAutomation (final Conversion conversion)
    {
        for (final SceneAutomation scene: conversion.sceneAutomation)
            for (final MidiAutomation midi: scene.automation.midi ())
                if (!scene.info.automation.containsKey (midi.getKey ()))
                {
                    final int offset = scene.info.mixerTrack.getObject (BitwigProjectTag.TRACK_AUTOMATION).getObjects (BitwigProjectTag.AUTOMATION_LANES).size ();
                    addMidiPoints (scene.info, offset, midi.expression (), midi.channel (), midi.controller (), List.of (new ValuePoint (0, midi.points ().getFirst ().value ())));
                }
    }


    /**
     * Add the clips with the automation of the launcher to the lanes.
     *
     * @param conversion The conversion
     */
    private static void addSceneAutomation (final Conversion conversion)
    {
        for (final SceneAutomation scene: conversion.sceneAutomation)
        {
            for (final MidiAutomation midi: scene.automation.midi ())
                addAutomationClip (conversion.midiLanes.get (scene.info).get (midi.getKey ()), scene, midi.points (), conversion);

            for (final ParameterAutomation automation: scene.automation.parameters ())
            {
                final List<Record> trackParameters = getTrackParameters (automation.parameter (), conversion);
                // There is no example of a launcher clip for a switch
                if (trackParameters.isEmpty () || !(automation.parameter () instanceof final RealParameter realParameter))
                {
                    conversion.addMessage (MSG_CLIP_AUTOMATION, scene.info.name);
                    continue;
                }

                if (!hasLane (realParameter, conversion))
                {
                    // The arranger needs to contain the static value, it is not known for plug-ins
                    final boolean isMixer = trackParameters.getFirst () instanceof AutomationParameter && realParameter.value != null;
                    final ValuePoint point = new ValuePoint (0, isMixer ? realParameter.value.doubleValue () : automation.points ().getFirst ().value ());
                    convertAutomation (new ParameterAutomation (realParameter, isMixer ? realParameter.unit : automation.unit (), List.of (point)).toTimeline (), scene.info.track, true, conversion);
                }
                for (final Record trackParameter: trackParameters)
                    addAutomationClip (conversion.parameterLanes.get (trackParameter), scene, createLanePoints (automation, trackParameter, conversion), conversion);
            }
        }
    }


    /**
     * Add a launcher clip to an automation lane.
     *
     * @param lane The lane
     * @param scene The scene and the clip with the notes or audio
     * @param points The points, their positions are relative to the start of the content
     * @param conversion The conversion
     */
    private static void addAutomationClip (final BitwigObject lane, final SceneAutomation scene, final List<ValuePoint> points, final Conversion conversion)
    {
        final BitwigObject automationClip = conversion.template.createAutomationClip ();
        automationClip.set (BitwigProjectTag.POSITION, Double.valueOf (0));
        automationClip.set (BitwigProjectTag.DURATION, Double.valueOf (scene.clip.getDouble (BitwigProjectTag.DURATION, 0)));
        automationClip.set (BitwigProjectTag.IS_MUTED, Boolean.valueOf (scene.clip.getBoolean (BitwigProjectTag.IS_MUTED, false)));
        automationClip.set (BitwigProjectTag.CLIP_RANGE, scene.clip.getObject (BitwigProjectTag.CLIP_RANGE).copy ());
        final BitwigObject content = BitwigProjectTemplate.getContent (automationClip);
        BitwigClipWriter.setPoints (content.getObject (BitwigProjectTag.LANE_POINTS_OLD), points);

        lane.getObject (BitwigProjectTag.LANE_LAUNCHER).getObjects (BitwigProjectTag.SLOTS).get (scene.sceneIndex).set (BitwigProjectTag.SLOT_CLIP, automationClip);
        lane.getObject (BitwigProjectTag.LANE_CLIP_CONTENTS).getObjects (BitwigProjectTag.CLIP_CONTENTS).add (content);
    }


    /**
     * Add the lanes with the MIDI automation.
     *
     * @param conversion The conversion
     */
    private static void addMidiAutomation (final Conversion conversion)
    {
        for (final TrackInfo info: conversion.allTracks)
        {
            if (info.automation.isEmpty () || info.isEffect)
                continue;
            // The clips of a group are on its first track
            final BitwigObject track = info.isGroup && !info.noteClips.isEmpty () ? info.bitwigObject.getObjects (BitwigProjectTag.GROUP_TRACKS).getFirst () : info.mixerTrack;
            int index = 0;
            for (final MidiAutomation automation: info.automation.values ())
            {
                final BitwigObject lane = conversion.template.createMidiLane ();
                conversion.midiLanes.computeIfAbsent (info, _ -> new HashMap<> ()).put (automation.getKey (), lane);
                final List<ValuePoint> points = new ArrayList<> (automation.points ());
                points.sort (Comparator.comparingDouble (ValuePoint::position));
                setLanePoints (lane, points);

                final BitwigObject target = lane.getObject (BitwigProjectTag.LANE_TARGET);
                final BitwigObject parameter = target.getObject (BitwigProjectTag.TARGET_PARAMETER);
                parameter.set (BitwigProjectTag.MIDI_CHANNEL, Integer.valueOf (automation.channel ()));
                final int type;
                final String name;
                switch (automation.expression ())
                {
                    case PITCH_BEND:
                        type = BitwigProjectTag.MIDI_PITCH_BEND;
                        name = "Pitch Bend";
                        break;
                    case CHANNEL_PRESSURE:
                        type = BitwigProjectTag.MIDI_PRESSURE;
                        name = "Pressure";
                        break;
                    default:
                        type = BitwigProjectTag.MIDI_CC;
                        name = "CC #" + automation.controller ();
                        parameter.set (BitwigProjectTag.MIDI_CONTROLLER, Integer.valueOf (automation.controller ()));
                        break;
                }
                parameter.set (BitwigProjectTag.MIDI_TYPE, Integer.valueOf (type));
                target.set (BitwigProjectTag.TARGET_DEVICE_NAME, "MIDI");
                target.set (BitwigProjectTag.TARGET_PARAMETER_NAME, "Ch. " + (automation.channel () + 1) + " " + name);
                // Keep the order of the lanes
                final List<BitwigObject> lanes = track.getObject (BitwigProjectTag.TRACK_AUTOMATION).getObjects (BitwigProjectTag.AUTOMATION_LANES);
                lanes.add (Math.min (lanes.size (), info.automationOffsets.get (index).intValue () + index), lane);
                index++;
                track.getObject (BitwigProjectTag.TRACK_MIDI_TARGETS).getObjects (BitwigProjectTag.MIDI_TARGET_LIST).add (parameter);
            }
        }
    }


    /**
     * The default lane is only used for tracks without automation.
     *
     * @param conversion The conversion
     */
    private static void finishTracks (final Conversion conversion)
    {
        final List<BitwigObject> tracks = new ArrayList<> ();
        tracks.add (conversion.master.mixerTrack);
        for (final TrackInfo info: conversion.allTracks)
        {
            tracks.add (info.mixerTrack);
            if (info.additionalTrack != null)
                tracks.add (info.additionalTrack);
            if (info.isGroup)
                for (final BitwigObject child: info.bitwigObject.getObjects (BitwigProjectTag.GROUP_TRACKS))
                    if (child.getClassID () == BitwigProjectTag.CLASS_TRACK && !tracks.contains (child))
                        tracks.add (child);
        }

        for (final BitwigObject track: tracks)
        {
            final BitwigObject automation = track.getObject (BitwigProjectTag.TRACK_AUTOMATION);
            final List<BitwigObject> lanes = automation.getObjects (BitwigProjectTag.AUTOMATION_LANES);
            if (lanes.isEmpty ())
                continue;
            automation.set (BitwigProjectTag.DEFAULT_LANES, new ArrayList<> ());
            for (final BitwigObject user: track.getUserObjects (BitwigProjectTag.TRACK_USERS))
            {
                user.set (BitwigProjectTag.USER_DEFAULT_LANE, null);
                user.set (BitwigProjectTag.USER_LANE, lanes.getLast ());
            }
        }
    }

    // -----------------------------------------------------------
    // Files


    /**
     * Store an audio file in the project.
     *
     * @param audio The audio
     * @param conversion The conversion
     * @return The description of the file, empty if it does not exist
     */
    private Optional<BitwigObject> storeAudioFile (final Audio audio, final Conversion conversion)
    {
        if (audio.file == null || audio.file.path == null)
            return Optional.empty ();
        final BitwigObject existingFile = conversion.audioFiles.get (audio.file.path);
        // The value is null if the file could not be copied
        if (existingFile != null || conversion.audioFiles.containsKey (audio.file.path))
            return Optional.ofNullable (existingFile);

        final Optional<BitwigObject> audioFile = this.copyAudioFile (audio, conversion);
        conversion.audioFiles.put (audio.file.path, audioFile.orElse (null));
        return audioFile;
    }


    private Optional<BitwigObject> copyAudioFile (final Audio audio, final Conversion conversion)
    {
        final String sourceName = new File (audio.file.path.replace ('\\', '/')).getName ();
        final String ending = sourceName.contains (".") ? sourceName.substring (sourceName.lastIndexOf ('.')) : "";
        final String safeName = FileUtils.createSafeFilename (sourceName.substring (0, sourceName.length () - ending.length ()));
        final File sampleFolder = new File (conversion.projectFolder, SAMPLE_FOLDER);
        String fileName = safeName + ending;
        // Do not overwrite a file with the same name from a different folder
        final Set<String> usedNames = new LinkedHashSet<> ();
        for (final BitwigObject audioFile: conversion.audioFiles.values ())
            if (audioFile != null)
                usedNames.add (audioFile.getString (BitwigTag.AUDIO_NAME).toLowerCase (Locale.US));
        for (int i = 2; usedNames.contains (fileName.toLowerCase (Locale.US)); i++)
            fileName = safeName + " (" + i + ")" + ending;

        this.notifier.log ("IDS_NOTIFY_WRITING_AUDIO_FILE", fileName);
        final File file = new File (sampleFolder, fileName);
        final MessageDigest digest;
        try (final InputStream in = conversion.mediaFiles.stream (audio.file.path))
        {
            digest = createDigest ();
            try (final OutputStream out = new DigestOutputStream (new BufferedOutputStream (new FileOutputStream (file)), digest))
            {
                if (!this.copyMediaFile (in, out))
                    return Optional.empty ();
            }
        }
        catch (final IOException _)
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", audio.file.path);
            return Optional.empty ();
        }

        final BitwigObject audioFile = conversion.template.createAudioEvent ().getObject (BitwigProjectTag.EXPRESSIONS).getObject (BitwigProjectTag.AUDIO_SOURCE).getObject (BitwigProjectTag.AUDIO_FILE);
        audioFile.set (BitwigTag.AUDIO_NAME, fileName);
        audioFile.set (BitwigTag.AUDIO_SAMPLE_RATE, Integer.valueOf (audio.sampleRate));
        audioFile.set (BitwigTag.AUDIO_CHANNELS, Integer.valueOf (audio.channels));
        audioFile.set (BitwigTag.AUDIO_LENGTH, Double.valueOf (audio.duration));
        final BitwigObject fileObject = audioFile.getObject (BitwigTag.AUDIO_FILE);
        fileObject.set (BitwigTag.FILE_NAME, fileName);
        fileObject.set (BitwigTag.FILE_PATH, SAMPLE_FOLDER + "/" + fileName);
        fileObject.set (BitwigTag.FILE_SIZE, Long.valueOf (file.length ()));
        fileObject.getObject (BitwigTag.FILE_CHECKSUM).set (BitwigTag.CHECKSUM_MD5, digest.digest ());
        fileObject.getObject (BitwigTag.FILE_LOCATION).set (BitwigTag.LOCATION_PATH, fileName);
        for (final BitwigObject location: fileObject.getObject (BitwigTag.FILE_OTHER_LOCATIONS).getObjects (BitwigTag.LOCATION_LIST))
            location.set (BitwigTag.LOCATION_PATH, fileName);
        return Optional.of (audioFile);
    }


    /**
     * Create the digest for the checksum of a file.
     *
     * @return The digest
     * @throws IOException Should never happen
     */
    static MessageDigest createDigest () throws IOException
    {
        try
        {
            return MessageDigest.getInstance ("MD5");
        }
        catch (final NoSuchAlgorithmException ex)
        {
            // Every Java platform supports MD5
            throw new IOException (ex);
        }
    }


    private static void fillMetadata (final Conversion conversion)
    {
        final MetaData metadata = conversion.dawProject.getMetadata ();
        final Map<String, Object> bitwigMetadata = conversion.template.getFile ().getMetadata ();
        final BitwigObject rootObject = conversion.template.getRootObject ();
        rootObject.set (BitwigProjectTag.UNIQUE_ID, UUID.randomUUID ());
        rootObject.set (BitwigProjectTag.PROJECT_NAME, conversion.projectFolder.getName ());
        setMetadata (bitwigMetadata, "title", metadata.title, rootObject, BitwigProjectTag.PROJECT_TITLE);
        setMetadata (bitwigMetadata, "artist", metadata.artist, rootObject, BitwigProjectTag.PROJECT_ARTIST);
        setMetadata (bitwigMetadata, "orig_artist", metadata.originalArtist, rootObject, BitwigProjectTag.PROJECT_ORIGINAL_ARTIST);
        setMetadata (bitwigMetadata, "album", metadata.album, rootObject, BitwigProjectTag.PROJECT_ALBUM);
        setMetadata (bitwigMetadata, "writer", metadata.songwriter, rootObject, BitwigProjectTag.PROJECT_WRITER);
        setMetadata (bitwigMetadata, "producer", metadata.producer, rootObject, BitwigProjectTag.PROJECT_PRODUCER);
        setMetadata (bitwigMetadata, "year", metadata.year, rootObject, BitwigProjectTag.PROJECT_YEAR);
        setMetadata (bitwigMetadata, "genre", metadata.genre, rootObject, BitwigProjectTag.PROJECT_GENRE);
        setMetadata (bitwigMetadata, "copyright", metadata.copyright, rootObject, BitwigProjectTag.PROJECT_COPYRIGHT);
        setMetadata (bitwigMetadata, "comment", metadata.comment, rootObject, BitwigProjectTag.PROJECT_COMMENT);

        final String [] files = new File (conversion.projectFolder, SAMPLE_FOLDER).list ();
        final List<String> usedFiles = new ArrayList<> ();
        if (files != null)
            for (final String file: files)
                usedFiles.add (SAMPLE_FOLDER + "/" + file);
        usedFiles.sort (null);
        bitwigMetadata.put ("used_files", usedFiles.toArray (new String [usedFiles.size ()]));
    }


    private static void setMetadata (final Map<String, Object> bitwigMetadata, final String name, final String text, final BitwigObject rootObject, final int fieldID)
    {
        final String value = text == null ? "" : text;
        bitwigMetadata.put (name, value);
        rootObject.set (fieldID, value);
    }

    // -----------------------------------------------------------
    // Units


    private static double toLevel (final double volume, final double maximum)
    {
        return Math.cbrt (Math.clamp (volume, 0, maximum));
    }


    private static DoubleUnaryOperator createVolumeConverter (final RealParameter parameter, final double maximum)
    {
        return createLevelConverter (parameter == null ? Unit.LINEAR : parameter.unit, maximum);
    }


    private static DoubleUnaryOperator createLevelConverter (final Unit unit, final double maximum)
    {
        final DoubleUnaryOperator factorConverter = createVolumeFactorConverter (unit);
        return value -> toLevel (factorConverter.applyAsDouble (value), maximum);
    }


    private static DoubleUnaryOperator createVolumeFactorConverter (final Unit unit)
    {
        return unit == Unit.DECIBEL ? value -> Math.pow (10, value / 20.0) : DoubleUnaryOperator.identity ();
    }


    private static DoubleUnaryOperator getPanoramaConverter (final RealParameter parameter, final Unit unit)
    {
        // Linear is only used from -1 to 1 if there is no minimum or if it is negative
        final boolean isNormalized = unit == null || unit == Unit.NORMALIZED || parameter.min != null && parameter.min.doubleValue () >= 0;
        return value -> Math.clamp (isNormalized ? value * 2.0 - 1.0 : value, -1, 1);
    }


    /**
     * Convert a color.
     *
     * @param color The color formatted as #RRGGBB, might be null
     * @return Red, green, blue and alpha, all are 0 if there is no color
     */
    static float [] toColor (final String color)
    {
        final float [] result = new float [4];
        if (color == null || !color.matches ("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"))
            return result;
        for (int i = 0; i < 3; i++)
            result[i] = Integer.parseInt (color.substring (1 + 2 * i, 3 + 2 * i), 16) / 255.0f;
        result[3] = 1;
        return result;
    }
}
