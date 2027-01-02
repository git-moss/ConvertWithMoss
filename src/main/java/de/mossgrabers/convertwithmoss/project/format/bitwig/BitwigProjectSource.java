// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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
import java.util.function.DoubleUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.Send;
import com.bitwig.dawproject.SendType;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Transport;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.device.BuiltinDevice;
import com.bitwig.dawproject.device.ClapPlugin;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.DeviceRole;
import com.bitwig.dawproject.device.Equalizer;
import com.bitwig.dawproject.device.Vst2Plugin;
import com.bitwig.dawproject.device.Vst3Plugin;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.BoolPoint;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Points;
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
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigFile;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigSampleLoader;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigSamplerReader;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigEffectConverter.Setting;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;


/**
 * Converts a Bitwig Studio project file into a dawproject structure. Needs to be state-less. All
 * positions and lengths are in beats (quarter notes). The clips and the automation are stored in
 * different objects before and since Bitwig 6, both are supported.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigProjectSource extends AbstractProjectTask<InfoSettingsUI> implements IProjectSource<InfoSettingsUI>
{
    private static final String  FORMAT_NAME        = "Bitwig Studio";
    /** The folder in which Bitwig Studio stores the previous versions of a project. */
    private static final String  BACKUP_FOLDER      = "auto-backups";

    private static final String  MSG_AUTOMATION     = "IDS_BITWIG_AUTOMATION_NOT_CONVERTED";
    private static final String  MSG_CLIPS          = "IDS_BITWIG_CLIPS_NOT_CONVERTED";
    private static final String  MSG_DEVICES        = "IDS_BITWIG_DEVICES_NOT_CONVERTED";
    private static final String  MSG_NESTED_DEVICES = "IDS_BITWIG_NESTED_DEVICES_NOT_CONVERTED";
    private static final String  MSG_NOTES          = "IDS_BITWIG_NOTE_SETTINGS_NOT_CONVERTED";
    private static final String  MSG_MUTED          = "IDS_BITWIG_MUTED_NOTES_NOT_CONVERTED";
    private static final String  MSG_OUTPUT         = "IDS_BITWIG_OUTPUT_NOT_CONVERTED";
    private static final String  MSG_REVERSED       = "IDS_BITWIG_REVERSED_NOT_CONVERTED";
    /** The path of a parameter with the index (VST 2) or the hexadecimal ID (VST 3, CLAP). */
    private static final Pattern PLUGIN_PARAMETER   = Pattern.compile ("CONTENTS/(?:ROOT_GENERIC_MODULE/)?(PARAM|PID)([0-9a-f]+)");
    private static final double  MINIMUM_TEMPO      = 20;
    private static final double  MAXIMUM_TEMPO      = 666;
    /** The maximum level of a channel, which is +6 dB. */
    private static final double  MAXIMUM_VOLUME     = 2;


    /** The state of one conversion. */
    private static class Conversion
    {
        File                                         projectFolder;
        DawProjectContainer                          dawProject;
        BitwigMediaFiles                             mediaFiles;
        BitwigSamplerReader                          samplerReader;
        /** The transport. */
        BitwigObject                                 transport;
        /** The converted tracks by the original ones in the order of the project. */
        final Map<BitwigObject, Track>               tracks         = new LinkedHashMap<> ();
        /** The converted parameters by the original ones, the targets of the automation. */
        final Map<BitwigObject, AutomationParameter> parameters     = new IdentityHashMap<> ();
        /** The converted devices by their entry in the list of the devices. */
        final Map<BitwigObject, Device>              devices        = new IdentityHashMap<> ();
        /** The parameters of the converted Bitwig devices by the path for their automation. */
        final Map<Device, Map<String, Setting>>      deviceSettings = new IdentityHashMap<> ();
        /** The paths of the audio files in the project by their file. */
        final Map<File, String>                      samplePaths    = new HashMap<> ();
        /** The names of the tracks for each message. */
        final Map<String, Set<String>>               messages       = new TreeMap<> ();


        void addMessage (final String messageID, final String name)
        {
            this.messages.computeIfAbsent (messageID, _ -> new LinkedHashSet<> ()).add (name);
        }
    }


    /**
     * A parameter which can be automated.
     *
     * @param parameter The converted parameter
     * @param converter Converts the values of the points
     */
    private record AutomationParameter (Parameter parameter, DoubleUnaryOperator converter)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BitwigProjectSource (final INotifier notifier)
    {
        super (FORMAT_NAME, "Bitwig", notifier, new InfoSettingsUI (FORMAT_NAME, "IDS_SELECT_BITWIG_PROJECT_FILE"), ".bwproject");
    }


    /** {@inheritDoc} Note: Resource is closed in DawProjectContainer. */
    @SuppressWarnings("resource")
    @Override
    public DawProjectContainer read (final File sourceFile) throws IOException, ParseException
    {
        Referenceable.setAutoID (true);

        final BitwigFile bitwigFile = new BitwigFile (sourceFile, this.notifier, "IDS_BITWIG_PROJECT_VERSION");
        final BitwigObject rootObject = bitwigFile.getRootObject ();
        final BitwigObject rootGroup = rootObject.getObject (BitwigProjectTag.PROJECT_GROUP);
        final BitwigObject currentTransport = rootObject.getObject (BitwigProjectTag.PROJECT_TRANSPORT);
        final BitwigObject transport = currentTransport == null ? rootObject.getObject (BitwigProjectTag.PROJECT_TRANSPORT_OLD) : currentTransport;
        if (rootObject.getClassID () != BitwigProjectTag.CLASS_PROJECT || rootGroup == null || transport == null)
        {
            this.notifier.logError ("IDS_BITWIG_NOT_A_PROJECT", sourceFile.getAbsolutePath ());
            return null;
        }

        final BitwigMediaFiles mediaFiles = new BitwigMediaFiles (sourceFile);
        final DawProjectContainer dawProject = new DawProjectContainer (this.getProjectName (sourceFile), mediaFiles);
        boolean isFinished = false;
        try
        {
            final Conversion conversion = new Conversion ();
            conversion.projectFolder = sourceFile.getAbsoluteFile ().getParentFile ();
            conversion.dawProject = dawProject;
            conversion.mediaFiles = mediaFiles;
            conversion.transport = transport;
            conversion.samplerReader = new BitwigSamplerReader (this.notifier, new BitwigSampleLoader (this.notifier, sourceFile));

            final Project project = dawProject.getProject ();
            project.application.name = FORMAT_NAME;
            project.application.version = getText (bitwigFile.getMetadata (), BitwigFile.APPLICATION_VERSION);
            convertMetadata (bitwigFile.getMetadata (), dawProject.getMetadata ());
            convertTransport (conversion);

            this.convertGroupTracks (rootGroup, project.structure, conversion);
            final BitwigObject master = rootGroup.getObject (BitwigProjectTag.GROUP_MASTER);
            if (master != null)
                project.structure.add (this.convertTrack (master, MixerRole.MASTER, conversion));
            if (this.isCancelled ())
                return null;
            convertRouting (conversion);

            this.convertArrangement (rootGroup, conversion);
            this.convertScenes (rootGroup, conversion);
            if (this.isCancelled ())
                return null;

            for (final Map.Entry<String, Set<String>> message: conversion.messages.entrySet ())
                this.notifier.logError (message.getKey (), String.join (", ", message.getValue ()));
            isFinished = true;
            return dawProject;
        }
        finally
        {
            // Otherwise, closed after the project was written
            if (!isFinished)
                dawProject.close ();
        }
    }


    /** {@inheritDoc} */
    @Override
    public boolean isIgnoredFolder (final File folder)
    {
        return BACKUP_FOLDER.equalsIgnoreCase (folder.getName ());
    }


    private static String getText (final Map<String, Object> metadata, final String name)
    {
        return metadata.get (name) instanceof final String text && !text.isBlank () ? text : null;
    }


    private static void convertMetadata (final Map<String, Object> bitwigMetadata, final MetaData metadata)
    {
        metadata.title = getText (bitwigMetadata, "title");
        metadata.artist = getText (bitwigMetadata, "artist");
        metadata.album = getText (bitwigMetadata, "album");
        metadata.originalArtist = getText (bitwigMetadata, "orig_artist");
        metadata.songwriter = getText (bitwigMetadata, "writer");
        metadata.producer = getText (bitwigMetadata, "producer");
        metadata.year = getText (bitwigMetadata, "year");
        metadata.genre = getText (bitwigMetadata, "genre");
        metadata.copyright = getText (bitwigMetadata, "copyright");
        metadata.comment = getText (bitwigMetadata, "comment");
    }


    private static void convertTransport (final Conversion conversion)
    {
        final Transport transport = new Transport ();
        conversion.dawProject.getProject ().transport = transport;

        final BitwigObject tempo = conversion.transport.getObject (BitwigProjectTag.TEMPO);
        transport.tempo = Utility.createRealParameter (Unit.BPM, MINIMUM_TEMPO, MAXIMUM_TEMPO, tempo == null ? 120 : tempo.getDouble (BitwigProjectTag.PARAMETER_VALUE, 120));
        transport.tempo.name = "Tempo";

        final BitwigObject timeSignature = conversion.transport.getObject (BitwigProjectTag.TIME_SIGNATURE);
        final BitwigTimeSignature signature = BitwigTimeSignature.decode (timeSignature == null ? 0 : timeSignature.getInteger (BitwigProjectTag.TIME_SIGNATURE_VALUE, 0));
        transport.timeSignature = new TimeSignatureParameter ();
        transport.timeSignature.numerator = Integer.valueOf (signature.numerator ());
        transport.timeSignature.denominator = Integer.valueOf (signature.denominator ());

        conversion.parameters.put (tempo, new AutomationParameter (transport.tempo, DoubleUnaryOperator.identity ()));
        conversion.parameters.put (timeSignature, new AutomationParameter (transport.timeSignature, DoubleUnaryOperator.identity ()));
    }

    // -----------------------------------------------------------
    // Tracks


    /**
     * Convert all tracks and groups which are contained in a group except its master track.
     *
     * @param group The group
     * @param tracks Where to add the converted tracks
     * @param conversion The conversion
     */
    private void convertGroupTracks (final BitwigObject group, final List<? super Track> tracks, final Conversion conversion)
    {
        for (final BitwigObject child: group.getObjects (BitwigProjectTag.GROUP_TRACKS))
        {
            if (this.isCancelled ())
                return;
            if (child.getClassID () == BitwigProjectTag.CLASS_TRACK)
                tracks.add (this.convertTrack (child, MixerRole.REGULAR, conversion));
            else if (child.getClassID () == BitwigProjectTag.CLASS_GROUP)
                this.convertGroup (child, tracks, conversion);
        }
        for (final BitwigObject effectTrack: group.getObjects (BitwigProjectTag.GROUP_EFFECTS))
            tracks.add (this.convertTrack (effectTrack, MixerRole.EFFECT_TRACK, conversion));
    }


    private void convertGroup (final BitwigObject group, final List<? super Track> tracks, final Conversion conversion)
    {
        // The mixer settings of the group are the ones of its master track
        final BitwigObject master = group.getObject (BitwigProjectTag.GROUP_MASTER);
        final Track track = master == null ? new Track () : this.convertTrack (master, MixerRole.MASTER, conversion);
        track.contentType = new ContentType []
        {
            ContentType.TRACKS
        };
        track.name = group.getString (BitwigProjectTag.TRACK_NAME);
        track.color = toColor (group.getColor (BitwigProjectTag.TRACK_COLOR));
        track.loaded = Boolean.valueOf (group.getBoolean (BitwigProjectTag.TRACK_IS_ACTIVE, true));
        tracks.add (track);
        this.convertGroupTracks (group, track.tracks, conversion);
    }


    /**
     * Convert a track, its mixer settings and devices.
     *
     * @param bitwigTrack The track
     * @param role The role of the track
     * @param conversion The conversion
     * @return The track
     */
    private Track convertTrack (final BitwigObject bitwigTrack, final MixerRole role, final Conversion conversion)
    {
        final Track track = new Track ();
        conversion.tracks.put (bitwigTrack, track);
        track.name = bitwigTrack.getString (BitwigProjectTag.TRACK_NAME);
        if (track.name.isBlank ())
            track.name = createTrackName (bitwigTrack, role, conversion);
        track.color = toColor (bitwigTrack.getColor (BitwigProjectTag.TRACK_COLOR));
        track.loaded = Boolean.valueOf (bitwigTrack.getBoolean (BitwigProjectTag.TRACK_IS_ACTIVE, true));
        track.contentType = getContentTypes (bitwigTrack, role);

        final Channel channel = new Channel ();
        track.channel = channel;
        channel.role = role;
        channel.audioChannels = Integer.valueOf (2);
        final BitwigObject mixer = bitwigTrack.getObject (BitwigProjectTag.TRACK_MIXER);
        if (mixer != null)
        {
            final BitwigObject volume = mixer.getObject (BitwigProjectTag.MIXER_VOLUME);
            channel.volume = createParameter (volume, "Volume", Unit.LINEAR, MAXIMUM_VOLUME, 1, BitwigProjectSource::toVolume, conversion);
            final BitwigObject panorama = mixer.getObject (BitwigProjectTag.MIXER_PANORAMA);
            channel.pan = createParameter (panorama, "Pan", Unit.NORMALIZED, 1, 0, BitwigProjectSource::toNormalized, conversion);
            final BitwigObject mute = mixer.getObject (BitwigProjectTag.MIXER_MUTE);
            channel.mute = new BoolParameter ();
            channel.mute.name = "Mute";
            channel.mute.value = Boolean.valueOf (mute != null && mute.getBoolean (BitwigProjectTag.PARAMETER_SWITCH, false));
            conversion.parameters.put (mute, new AutomationParameter (channel.mute, DoubleUnaryOperator.identity ()));
            channel.solo = Boolean.valueOf (mixer.getBoolean (BitwigProjectTag.MIXER_SOLO, false));
        }

        this.convertDevices (bitwigTrack, track, conversion);
        return track;
    }


    /**
     * Tracks without a name show the name of the first device or clip in Bitwig.
     *
     * @param bitwigTrack The track
     * @param role The role of the track
     * @param conversion The conversion
     * @return The name
     */
    private static String createTrackName (final BitwigObject bitwigTrack, final MixerRole role, final Conversion conversion)
    {
        if (role == MixerRole.MASTER)
            return "Master";
        final BitwigObject devices = bitwigTrack.getObject (BitwigProjectTag.TRACK_DEVICES);
        if (devices != null)
            for (final BitwigObject entry: devices.getObjects (BitwigProjectTag.DEVICE_LIST))
            {
                final BitwigObject device = entry == null ? null : entry.getObject (BitwigProjectTag.DEVICE);
                if (device != null)
                    return getDeviceName (device);
            }
        if (role == MixerRole.EFFECT_TRACK)
            return (bitwigTrack.getBoolean (BitwigProjectTag.TRACK_IS_PRE_FADER, false) ? "Cue " : "FX ") + (1 + conversion.tracks.values ().stream ().filter (track -> track.channel != null && track.channel.role == MixerRole.EFFECT_TRACK).count ());
        return "Track " + conversion.tracks.size ();
    }


    private static ContentType [] getContentTypes (final BitwigObject bitwigTrack, final MixerRole role)
    {
        if (role == MixerRole.MASTER)
            return new ContentType []
            {
                ContentType.AUDIO,
                ContentType.NOTES
            };
        final List<BitwigObject> clips = new ArrayList<> (getArrangerClips (bitwigTrack));
        for (final BitwigObject slot: getLauncherSlots (bitwigTrack))
            if (slot != null && slot.getObject (BitwigProjectTag.SLOT_CLIP) != null)
                clips.add (slot.getObject (BitwigProjectTag.SLOT_CLIP));
        final int kind = bitwigTrack.getInteger (BitwigProjectTag.TRACK_KIND, BitwigProjectTag.KIND_INSTRUMENT);
        final boolean hasNotes = clips.stream ().anyMatch (BitwigProjectSource::isNoteClip);
        final boolean hasAudio = clips.stream ().anyMatch (BitwigProjectSource::isAudioClip);
        if (kind == BitwigProjectTag.KIND_HYBRID || hasNotes && hasAudio)
            return new ContentType []
            {
                ContentType.NOTES,
                ContentType.AUDIO
            };
        return new ContentType []
        {
            kind == BitwigProjectTag.KIND_AUDIO ? ContentType.AUDIO : ContentType.NOTES
        };
    }


    private static RealParameter createParameter (final BitwigObject bitwigParameter, final String name, final Unit unit, final double maximum, final double defaultValue, final DoubleUnaryOperator converter, final Conversion conversion)
    {
        final double value = bitwigParameter == null ? defaultValue : bitwigParameter.getDouble (BitwigProjectTag.PARAMETER_VALUE, defaultValue);
        final RealParameter parameter = Utility.createRealParameter (unit, 0.0, maximum, converter.applyAsDouble (value));
        parameter.name = name;
        conversion.parameters.put (bitwigParameter, new AutomationParameter (parameter, converter));
        return parameter;
    }


    /**
     * Convert the outputs and sends. Needs to be called after all tracks were converted.
     *
     * @param conversion The conversion
     */
    private static void convertRouting (final Conversion conversion)
    {
        for (final Map.Entry<BitwigObject, Track> entry: conversion.tracks.entrySet ())
        {
            final BitwigObject bitwigTrack = entry.getKey ();
            final Track track = entry.getValue ();

            final BitwigObject output = bitwigTrack.getObject (BitwigProjectTag.TRACK_OUTPUT);
            final BitwigObject target = output == null ? null : output.getTarget (BitwigProjectTag.OUTPUT_TARGET);
            final Track targetTrack = conversion.tracks.get (target);
            if (targetTrack != null)
                track.channel.destination = targetTrack.channel;
            else if (!isProjectMaster (bitwigTrack, conversion))
                conversion.addMessage (MSG_OUTPUT, track.name);

            final BitwigObject mixer = bitwigTrack.getObject (BitwigProjectTag.TRACK_MIXER);
            if (mixer == null)
                continue;
            track.channel.sends = new ArrayList<> ();
            for (final BitwigObject bitwigSend: mixer.getObjects (BitwigProjectTag.MIXER_SENDS))
            {
                final BitwigObject bitwigEffectTrack = bitwigSend.getObject (BitwigProjectTag.SEND_TARGET);
                final Track effectTrack = conversion.tracks.get (bitwigEffectTrack);
                if (effectTrack == null)
                    continue;
                final Send send = new Send ();
                final boolean isEnabled = bitwigSend.getBoolean (BitwigProjectTag.SEND_IS_ENABLED, true);
                send.destination = effectTrack.channel;
                final int mode = bitwigSend.getInteger (BitwigProjectTag.SEND_MODE, BitwigProjectTag.SEND_MODE_AUTO);
                final boolean isPreFader = mode == BitwigProjectTag.SEND_MODE_AUTO ? bitwigEffectTrack.getBoolean (BitwigProjectTag.TRACK_IS_PRE_FADER, false) : mode == BitwigProjectTag.SEND_MODE_PRE;
                send.type = isPreFader ? SendType.PRE : SendType.POST;
                send.enable = new BoolParameter ();
                send.enable.value = Boolean.valueOf (isEnabled);
                send.volume = createParameter (bitwigSend.getObject (BitwigProjectTag.SEND_LEVEL), "Send", Unit.LINEAR, 1, 0, BitwigProjectSource::toVolume, conversion);
                track.channel.sends.add (send);
            }
        }
    }


    private static boolean isProjectMaster (final BitwigObject bitwigTrack, final Conversion conversion)
    {
        final List<?> structure = conversion.dawProject.getProject ().structure;
        return !structure.isEmpty () && conversion.tracks.get (bitwigTrack) == structure.getLast ();
    }

    // -----------------------------------------------------------
    // Devices


    /**
     * Convert the devices of a track. The sound of the first Sampler or Drum Machine is used as the
     * instrument of the track.
     *
     * @param bitwigTrack The track
     * @param track The converted track
     * @param conversion The conversion
     */
    private void convertDevices (final BitwigObject bitwigTrack, final Track track, final Conversion conversion)
    {
        final BitwigObject devices = bitwigTrack.getObject (BitwigProjectTag.TRACK_DEVICES);
        if (devices == null)
            return;

        track.channel.devices = new ArrayList<> ();
        for (final BitwigObject entry: devices.getObjects (BitwigProjectTag.DEVICE_LIST))
        {
            final BitwigObject bitwigDevice = entry == null ? null : entry.getObject (BitwigProjectTag.DEVICE);
            if (bitwigDevice == null || this.readInstrument (bitwigDevice, track, conversion))
                continue;

            final String deviceName = getDeviceName (bitwigDevice);
            final Device device;
            switch (bitwigDevice.getClassID ())
            {
                case BitwigProjectTag.CLASS_VST2:
                    device = new Vst2Plugin ();
                    device.deviceID = Integer.toString (bitwigDevice.getInteger (BitwigProjectTag.PLUGIN_ID, 0));
                    break;
                case BitwigProjectTag.CLASS_VST3:
                    final Vst3Plugin vst3Plugin = new Vst3Plugin ();
                    vst3Plugin.pluginVersion = bitwigDevice.getString (BitwigProjectTag.PLUGIN_VERSION);
                    device = vst3Plugin;
                    device.deviceID = bitwigDevice.getString (BitwigProjectTag.PLUGIN_ID);
                    break;
                case BitwigProjectTag.CLASS_CLAP:
                    final ClapPlugin clapPlugin = new ClapPlugin ();
                    clapPlugin.pluginVersion = bitwigDevice.getString (BitwigProjectTag.PLUGIN_VERSION_CLAP);
                    device = clapPlugin;
                    device.deviceID = bitwigDevice.getString (BitwigProjectTag.PLUGIN_ID_CLAP);
                    break;
                default:
                    final Map<String, Setting> settings = new HashMap<> ();
                    final BuiltinDevice effect = BitwigEffectConverter.createDevice (bitwigDevice, settings);
                    final Optional<HardwareDevice> hardwareDevice = BitwigHardwareConverter.read (bitwigDevice);
                    if (hardwareDevice.isPresent ())
                    {
                        device = hardwareDevice.get ().createDevice ();
                        conversion.dawProject.setHardwareDevice (device, hardwareDevice.get ());
                        if (BitwigHardwareConverter.hasNestedDevices (bitwigDevice))
                            conversion.addMessage (MSG_NESTED_DEVICES, track.name + " - " + deviceName);
                    }
                    else if (effect == null)
                    {
                        device = new BuiltinDevice ();
                        conversion.addMessage (MSG_DEVICES, track.name + " - " + deviceName);
                    }
                    else
                    {
                        device = effect;
                        conversion.deviceSettings.put (device, settings);
                    }
                    device.deviceID = bitwigDevice.getString (BitwigTag.DEVICE_ID);
                    break;
            }
            device.name = deviceName;
            device.deviceName = bitwigDevice.getString (BitwigProjectTag.DEVICE_NAME);
            device.deviceVendor = bitwigDevice.getString (BitwigProjectTag.DEVICE_VENDOR);
            device.deviceRole = switch (bitwigDevice.getInteger (BitwigProjectTag.DEVICE_KIND, BitwigProjectTag.DEVICE_AUDIO_EFFECT))
            {
                case BitwigProjectTag.DEVICE_INSTRUMENT -> DeviceRole.INSTRUMENT;
                case BitwigProjectTag.DEVICE_NOTE_EFFECT -> DeviceRole.NOTE_FX;
                default -> DeviceRole.AUDIO_FX;
            };
            device.enabled = new BoolParameter ();
            device.enabled.name = "On/Off";
            device.enabled.value = Boolean.valueOf (bitwigDevice.getBoolean (BitwigTag.IS_ACTIVE, true));
            if (!(device instanceof BuiltinDevice))
                this.convertPluginState (bitwigDevice, device, conversion);
            track.channel.devices.add (device);
            conversion.devices.put (entry, device);
        }
    }


    private static String getDeviceName (final BitwigObject bitwigDevice)
    {
        final String presetName = bitwigDevice.getString (BitwigTag.DEVICE_PRESET_NAME);
        return presetName.isBlank () ? bitwigDevice.getString (BitwigProjectTag.DEVICE_NAME) : presetName;
    }


    /**
     * Convert the state of a plug-in. The files have the same format as in a DAWproject.
     *
     * @param bitwigDevice The plug-in
     * @param device The converted plug-in
     * @param conversion The conversion
     */
    private void convertPluginState (final BitwigObject bitwigDevice, final Device device, final Conversion conversion)
    {
        final String stateName = bitwigDevice.getString (BitwigProjectTag.PLUGIN_STATE);
        final String id = "plugins/" + stateName;
        if (stateName.isBlank () || !conversion.mediaFiles.addPluginState (id, "plugin-states/" + stateName))
        {
            this.notifier.logError ("IDS_NOTIFY_DEVICE_STATE_FILE_NOT_FOUND", device.name);
            return;
        }
        device.state = new FileReference ();
        device.state.path = id;
    }


    /**
     * Read the samples of a Sampler or Drum Machine.
     *
     * @param bitwigDevice The device
     * @param track The converted track
     * @param conversion The conversion
     * @return True if the device was converted
     */
    private boolean readInstrument (final BitwigObject bitwigDevice, final Track track, final Conversion conversion)
    {
        final boolean isDrumMachine = BitwigSamplerReader.isDrumMachine (bitwigDevice);
        if (!isDrumMachine && !BitwigSamplerReader.isSampler (bitwigDevice) || conversion.dawProject.getInstrument (track).isPresent ())
            return false;
        final List<IGroup> groups = isDrumMachine ? conversion.samplerReader.readDrumMachine (bitwigDevice) : conversion.samplerReader.readSampler (bitwigDevice);
        if (groups.isEmpty () || this.isCancelled ())
            return false;

        final String name = getDeviceName (bitwigDevice);
        final IMultisampleSource multisampleSource = new DefaultMultisampleSource (conversion.projectFolder, new String []
        {
            name
        }, name);
        multisampleSource.setGroups (groups);
        if (!isDrumMachine)
            multisampleSource.setPolyphony (BitwigSamplerReader.getPolyphony (bitwigDevice));
        final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, 0);
        instrumentSource.setName (track.name);
        conversion.dawProject.setInstrument (track, new ProjectInstrument (instrumentSource, isDrumMachine));
        return true;
    }

    // -----------------------------------------------------------
    // Arranger and launcher


    private void convertArrangement (final BitwigObject rootGroup, final Conversion conversion)
    {
        final Arrangement arrangement = new Arrangement ();
        conversion.dawProject.getProject ().arrangement = arrangement;
        arrangement.lanes = new Lanes ();
        TimeUtils.setTimeUnit (arrangement.lanes, true);

        for (final Map.Entry<BitwigObject, Track> entry: conversion.tracks.entrySet ())
        {
            if (this.isCancelled ())
                return;
            final BitwigObject bitwigTrack = entry.getKey ();
            final Track track = entry.getValue ();
            final Lanes trackLanes = new Lanes ();
            trackLanes.track = track;
            final Clips clips = new Clips ();
            for (final BitwigObject bitwigClip: getArrangerClips (bitwigTrack))
                this.convertClip (bitwigClip, track, conversion).ifPresent (clips.clips::add);
            clips.clips.sort (Comparator.comparingDouble (clip -> clip.time));
            trackLanes.lanes.add (clips);
            convertAutomation (bitwigTrack, track.name, trackLanes, conversion);
            if (!clips.clips.isEmpty () || trackLanes.lanes.size () > 1)
                arrangement.lanes.lanes.add (trackLanes);
        }

        // Since Bitwig 6 the tempo is not part of the master track
        convertAutomation (conversion.transport, "Transport", new Lanes (), conversion);
        convertMarkers (rootGroup, conversion);
    }


    private static List<BitwigObject> getArrangerClips (final BitwigObject bitwigTrack)
    {
        final BitwigObject content = bitwigTrack.getObject (BitwigProjectTag.TRACK_CONTENT);
        if (content != null)
            return getChildren (content, BitwigProjectTag.CONTENT_ARRANGER, BitwigProjectTag.EVENTS);
        final BitwigObject arranger = bitwigTrack.getObject (BitwigProjectTag.TRACK_ARRANGER_OLD);
        return arranger == null ? Collections.emptyList () : getChildren (arranger, BitwigProjectTag.ARRANGER_CLIPS_OLD, BitwigProjectTag.EVENTS);
    }


    private static List<BitwigObject> getLauncherSlots (final BitwigObject bitwigTrack)
    {
        final BitwigObject content = bitwigTrack.getObject (BitwigProjectTag.TRACK_CONTENT);
        if (content != null)
            return getChildren (content, BitwigProjectTag.CONTENT_LAUNCHER, BitwigProjectTag.SLOTS);
        return getChildren (bitwigTrack, BitwigProjectTag.TRACK_LAUNCHER_OLD, BitwigProjectTag.SLOTS);
    }


    /**
     * Get the list of a child object.
     *
     * @param object The object
     * @param childID The ID of the field which contains the child
     * @param listID The ID of the field of the child which contains the list
     * @return The list, empty if there is no child
     */
    static List<BitwigObject> getChildren (final BitwigObject object, final int childID, final int listID)
    {
        final BitwigObject child = object.getObject (childID);
        return child == null ? Collections.emptyList () : child.getObjects (listID);
    }


    private static void convertMarkers (final BitwigObject rootGroup, final Conversion conversion)
    {
        final List<BitwigObject> bitwigMarkers = new ArrayList<> (getChildren (conversion.transport, BitwigProjectTag.TRANSPORT_MARKERS, BitwigProjectTag.EVENTS));
        final BitwigObject oldMarkers = rootGroup.getObject (BitwigProjectTag.GROUP_MARKERS_OLD);
        if (oldMarkers != null)
            bitwigMarkers.addAll (getChildren (oldMarkers, BitwigProjectTag.MARKERS_OLD, BitwigProjectTag.EVENTS));
        if (bitwigMarkers.isEmpty ())
            return;

        final Markers markers = new Markers ();
        // The markers are not part of the lanes and therefore do not inherit their time unit
        TimeUtils.setTimeUnit (markers, true);
        for (final BitwigObject bitwigMarker: bitwigMarkers)
        {
            final Marker marker = Utility.createMarker (bitwigMarker.getDouble (BitwigProjectTag.POSITION, 0), bitwigMarker.getString (BitwigProjectTag.MARKER_NAME));
            marker.color = toColor (bitwigMarker.getColor (BitwigProjectTag.MARKER_COLOR));
            markers.markers.add (marker);
        }
        markers.markers.sort (Comparator.comparingDouble (marker -> marker.time));
        conversion.dawProject.getProject ().arrangement.markers = markers;
    }


    private void convertScenes (final BitwigObject rootGroup, final Conversion conversion)
    {
        final BitwigObject launcher = rootGroup.getObject (BitwigProjectTag.GROUP_LAUNCHER);
        final List<BitwigObject> bitwigScenes = launcher == null ? getChildren (rootGroup, BitwigProjectTag.GROUP_SCENES_OLD, BitwigProjectTag.SCENES) : getChildren (launcher, BitwigProjectTag.LAUNCHER_SCENES, BitwigProjectTag.SCENES);
        for (int i = 0; i < bitwigScenes.size (); i++)
        {
            if (this.isCancelled ())
                return;
            final BitwigObject bitwigScene = bitwigScenes.get (i);
            final Lanes lanes = new Lanes ();
            TimeUtils.setTimeUnit (lanes, true);
            boolean hasClips = false;
            for (final Map.Entry<BitwigObject, Track> entry: conversion.tracks.entrySet ())
            {
                final List<BitwigObject> slots = getLauncherSlots (entry.getKey ());
                final BitwigObject slot = i < slots.size () ? slots.get (i) : null;
                final BitwigObject bitwigClip = slot == null ? null : slot.getObject (BitwigProjectTag.SLOT_CLIP);
                final ClipSlot clipSlot = new ClipSlot ();
                clipSlot.track = entry.getValue ();
                clipSlot.hasStop = Boolean.TRUE;
                if (bitwigClip != null)
                {
                    clipSlot.clip = this.convertClip (bitwigClip, entry.getValue (), conversion).orElse (null);
                    // Clips which were copied from the arranger still contain their old position
                    if (clipSlot.clip != null)
                        clipSlot.clip.time = 0;
                }
                addLauncherAutomation (entry.getKey (), i, bitwigClip, clipSlot.clip, entry.getValue (), conversion);
                hasClips |= clipSlot.clip != null;
                lanes.lanes.add (clipSlot);
            }

            // There are always some scenes even if they are not used
            final String name = bitwigScene.getString (BitwigProjectTag.SCENE_NAME);
            if (!hasClips && name.isBlank ())
                continue;
            final Scene scene = new Scene ();
            scene.name = name.isBlank () ? "Scene " + (i + 1) : name;
            scene.color = toColor (bitwigScene.getColor (BitwigProjectTag.SCENE_COLOR));
            scene.content = lanes;
            conversion.dawProject.getProject ().scenes.add (scene);
        }
    }


    /**
     * Since Bitwig 6 the automation of a launcher clip is stored in the lanes of the track. Add it
     * to the clip, which is only possible if both have the same play range.
     *
     * @param bitwigTrack The track
     * @param sceneIndex The index of the scene
     * @param bitwigClip The clip with the notes or audio, might be null
     * @param clip The converted clip, might be null
     * @param track The converted track
     * @param conversion The conversion
     */
    private static void addLauncherAutomation (final BitwigObject bitwigTrack, final int sceneIndex, final BitwigObject bitwigClip, final Clip clip, final Track track, final Conversion conversion)
    {
        for (final BitwigObject lane: getChildren (bitwigTrack, BitwigProjectTag.TRACK_AUTOMATION, BitwigProjectTag.AUTOMATION_LANES))
        {
            final List<BitwigObject> slots = getChildren (lane, BitwigProjectTag.LANE_LAUNCHER, BitwigProjectTag.SLOTS);
            final BitwigObject slot = sceneIndex < slots.size () ? slots.get (sceneIndex) : null;
            final BitwigObject automationClip = slot == null ? null : slot.getObject (BitwigProjectTag.SLOT_CLIP);
            if (automationClip == null)
                continue;
            if (clip == null || !BitwigAutomationClips.hasSameRange (bitwigClip, automationClip))
            {
                conversion.addMessage (MSG_CLIPS, track.name);
                continue;
            }
            final Lanes clipLanes;
            if (clip.content instanceof final Lanes existingLanes)
                clipLanes = existingLanes;
            else
            {
                clipLanes = new Lanes ();
                clipLanes.lanes.add (clip.content);
            }
            convertAutomationLane (lane.getObject (BitwigProjectTag.LANE_TARGET), BitwigAutomationClips.getPoints (automationClip), track.name, clipLanes, conversion);
            if (clipLanes.lanes.size () > 1)
                clip.content = clipLanes;
        }
    }

    // -----------------------------------------------------------
    // Clips


    private static boolean isNoteClip (final BitwigObject clip)
    {
        return clip.getClassID () == BitwigProjectTag.CLASS_NOTE_CLIP || clip.getClassID () == BitwigProjectTag.CLASS_LAUNCHER_NOTE_CLIP;
    }


    private static boolean isAudioClip (final BitwigObject clip)
    {
        return clip.getClassID () == BitwigProjectTag.CLASS_AUDIO_CLIP || clip.getClassID () == BitwigProjectTag.CLASS_LAUNCHER_AUDIO_CLIP;
    }


    /**
     * Convert a clip of the arranger or launcher.
     *
     * @param bitwigClip The clip
     * @param track The track which contains the clip
     * @param conversion The conversion
     * @return The clip, empty if its type is not supported
     */
    private Optional<Clip> convertClip (final BitwigObject bitwigClip, final Track track, final Conversion conversion)
    {
        final BitwigObject currentContent = bitwigClip.getObject (BitwigProjectTag.CLIP_CONTENT);
        final boolean isCurrent = currentContent != null;
        final BitwigObject content = currentContent == null ? bitwigClip.getObject (BitwigProjectTag.CLIP_CONTENT_OLD) : currentContent.getObject (BitwigProjectTag.CONTENT);
        final boolean isAudio = isAudioClip (bitwigClip);
        if (content == null || !isAudio && !isNoteClip (bitwigClip))
        {
            conversion.addMessage (MSG_CLIPS, track.name);
            return Optional.empty ();
        }

        final Clip clip = new Clip ();
        clip.time = bitwigClip.getDouble (BitwigProjectTag.POSITION, 0);
        clip.duration = Double.valueOf (bitwigClip.getDouble (BitwigProjectTag.DURATION, 0));
        clip.contentTimeUnit = TimeUnit.BEATS;
        clip.enable = Boolean.valueOf (!bitwigClip.getBoolean (BitwigProjectTag.IS_MUTED, false));
        final String name = isCurrent ? content.getString (BitwigProjectTag.CLIP_NAME) : bitwigClip.getString (BitwigProjectTag.CLIP_NAME_OLD);
        if (!name.isBlank ())
            clip.name = name;
        clip.color = toColor (isCurrent ? content.getColor (BitwigProjectTag.CLIP_COLOR) : bitwigClip.getColor (BitwigProjectTag.CLIP_COLOR_OLD));

        final BitwigObject range = isCurrent ? bitwigClip.getObject (BitwigProjectTag.CLIP_RANGE) : content.getObject (BitwigProjectTag.CLIP_RANGE_OLD);
        clip.playStart = Double.valueOf (0);
        if (range != null)
        {
            final BitwigObject start = range.getObject (BitwigProjectTag.RANGE_START);
            if (start != null)
                clip.playStart = Double.valueOf (start.getDouble (BitwigProjectTag.POSITION, 0));
            final BitwigObject loop = range.getObject (BitwigProjectTag.RANGE_LOOP);
            final double loopLength = loop == null ? 0 : loop.getDouble (BitwigProjectTag.DURATION, 0);
            if (loop != null && loopLength > 0 && range.getBoolean (BitwigProjectTag.RANGE_IS_LOOPED, false))
            {
                final double loopStart = loop.getDouble (BitwigProjectTag.POSITION, 0);
                clip.loopStart = Double.valueOf (loopStart);
                clip.loopEnd = Double.valueOf (loopStart + loopLength);
            }
        }

        if (isAudio)
        {
            clip.fadeTimeUnit = TimeUnit.BEATS;
            clip.fadeInTime = Double.valueOf (bitwigClip.getDouble (BitwigProjectTag.CLIP_FADE_IN, 0));
            clip.fadeOutTime = Double.valueOf (bitwigClip.getDouble (BitwigProjectTag.CLIP_FADE_OUT, 0));
        }

        final List<BitwigObject> lanes = getChildren (content, BitwigProjectTag.CONTENT_LANES, BitwigProjectTag.LANES);
        final Timeline events = isAudio ? this.convertAudioLanes (lanes, track, conversion) : convertNoteLanes (lanes, track, conversion);
        clip.content = isCurrent ? events : addClipAutomation (content, events, track, conversion);
        return Optional.of (clip);
    }


    /**
     * Before Bitwig 6 the automation was also part of the clips.
     *
     * @param content The content of the clip
     * @param events The converted notes or audio
     * @param track The track which contains the clip
     * @param conversion The conversion
     * @return The notes or audio together with the automation if there is any
     */
    private static Timeline addClipAutomation (final BitwigObject content, final Timeline events, final Track track, final Conversion conversion)
    {
        final Lanes clipLanes = new Lanes ();
        clipLanes.lanes.add (events);
        for (final int listID: BitwigProjectTag.CLIP_AUTOMATION_OLD)
            for (final BitwigObject lane: content.getObjects (listID))
            {
                final BitwigObject target = lane == null ? null : lane.getObject (BitwigProjectTag.LANE_TARGET_OLD);
                if (target == null)
                    conversion.addMessage (MSG_CLIPS, track.name);
                else
                    convertAutomationLane (target, getChildren (lane, BitwigProjectTag.LANE_POINTS_OLD, BitwigProjectTag.EVENTS), track.name, clipLanes, conversion);
            }
        return clipLanes.lanes.size () == 1 ? events : clipLanes;
    }


    private static Notes convertNoteLanes (final List<BitwigObject> lanes, final Track track, final Conversion conversion)
    {
        final Notes notes = new Notes ();
        for (final BitwigObject lane: lanes)
            for (final BitwigObject bitwigNote: lane.getObjects (BitwigProjectTag.EVENTS))
            {
                if (bitwigNote.getBoolean (BitwigProjectTag.IS_MUTED, false))
                {
                    conversion.addMessage (MSG_MUTED, track.name);
                    continue;
                }
                final Note note = new Note ();
                note.time = Double.valueOf (bitwigNote.getDouble (BitwigProjectTag.POSITION, 0));
                note.duration = Double.valueOf (bitwigNote.getDouble (BitwigProjectTag.DURATION, 0));
                note.key = lane.getInteger (BitwigProjectTag.LANE_KEY, 0);
                note.channel = lane.getInteger (BitwigProjectTag.LANE_CHANNEL, 0);
                note.velocity = Double.valueOf (bitwigNote.getDouble (BitwigProjectTag.NOTE_VELOCITY, 1));
                note.releaseVelocity = Double.valueOf (bitwigNote.getDouble (BitwigProjectTag.NOTE_RELEASE, 0));
                if (hasOperators (bitwigNote))
                    conversion.addMessage (MSG_NOTES, track.name);

                final List<Points> expressions = convertExpressions (bitwigNote.getObject (BitwigProjectTag.EXPRESSIONS));
                if (expressions.size () == 1)
                    note.content = expressions.getFirst ();
                else if (expressions.size () > 1)
                {
                    final Lanes expressionLanes = new Lanes ();
                    expressionLanes.lanes.addAll (expressions);
                    note.content = expressionLanes;
                }
                notes.notes.add (note);
            }
        notes.notes.sort (Comparator.comparing ((final Note note) -> note.time).thenComparingInt (note -> note.key));
        return notes;
    }


    private static boolean hasOperators (final BitwigObject bitwigNote)
    {
        if (bitwigNote.getDouble (BitwigProjectTag.NOTE_CHANCE, 1) < 1)
            return true;
        for (final int fieldID: BitwigProjectTag.NOTE_OPERATORS)
            if (bitwigNote.getDouble (fieldID, 0) != 0)
                return true;
        return false;
    }


    /**
     * Convert the expressions of a note or audio event.
     *
     * @param expressions The expressions, might be null
     * @return The expressions, their points are in beats
     */
    private static List<Points> convertExpressions (final BitwigObject expressions)
    {
        final List<Points> result = new ArrayList<> ();
        if (expressions == null)
            return result;
        addExpression (expressions.getObject (BitwigProjectTag.EXPRESSION_GAIN), ExpressionType.GAIN, Unit.LINEAR, BitwigProjectSource::toVolume, result);
        addExpression (expressions.getObject (BitwigProjectTag.EXPRESSION_PANORAMA), ExpressionType.PAN, Unit.LINEAR, DoubleUnaryOperator.identity (), result);
        addExpression (expressions.getObject (BitwigProjectTag.EXPRESSION_TRANSPOSE), ExpressionType.TRANSPOSE, Unit.SEMITONES, DoubleUnaryOperator.identity (), result);
        addExpression (expressions.getObject (BitwigProjectTag.EXPRESSION_TIMBRE), ExpressionType.TIMBRE, Unit.LINEAR, DoubleUnaryOperator.identity (), result);
        addExpression (expressions.getObject (BitwigProjectTag.EXPRESSION_PRESSURE), ExpressionType.PRESSURE, Unit.LINEAR, DoubleUnaryOperator.identity (), result);
        return result;
    }


    private static void addExpression (final BitwigObject expression, final ExpressionType type, final Unit unit, final DoubleUnaryOperator converter, final List<Points> expressions)
    {
        if (expression == null || expression.getObjects (BitwigProjectTag.EVENTS).isEmpty ())
            return;
        final Points points = new Points ();
        points.unit = unit;
        points.target.expression = type;
        convertPoints (expression.getObjects (BitwigProjectTag.EVENTS), points, converter);
        expressions.add (points);
    }


    private Clips convertAudioLanes (final List<BitwigObject> lanes, final Track track, final Conversion conversion)
    {
        final Clips clips = new Clips ();
        for (final BitwigObject lane: lanes)
            for (final BitwigObject event: lane.getObjects (BitwigProjectTag.EVENTS))
                this.convertAudioEvent (event, track, conversion).ifPresent (clips.clips::add);
        clips.clips.sort (Comparator.comparingDouble (clip -> clip.time));
        return clips;
    }


    /**
     * Convert one part of an audio file. An audio clip can contain several of them.
     *
     * @param event The audio event
     * @param track The track which contains the clip
     * @param conversion The conversion
     * @return The clip, empty if the audio could not be converted
     */
    private Optional<Clip> convertAudioEvent (final BitwigObject event, final Track track, final Conversion conversion)
    {
        final BitwigObject properties = event.getObject (BitwigProjectTag.EXPRESSIONS);
        if (properties == null)
            return Optional.empty ();
        final BitwigObject source = properties.getObject (BitwigProjectTag.AUDIO_SOURCE);
        final BitwigObject audioFile = source == null ? null : source.getObject (BitwigProjectTag.AUDIO_FILE);
        if (audioFile == null)
            return Optional.empty ();
        if (properties.getBoolean (BitwigProjectTag.AUDIO_IS_REVERSED, false))
        {
            conversion.addMessage (MSG_REVERSED, track.name + " - " + audioFile.getString (BitwigTag.AUDIO_NAME));
            return Optional.empty ();
        }
        final Optional<Audio> optAudio = this.convertAudioFile (audioFile, conversion);
        if (optAudio.isEmpty ())
            return Optional.empty ();

        final Audio audio = optAudio.get ();
        final int mode = properties.getInteger (BitwigProjectTag.AUDIO_MODE, BitwigProjectTag.MODE_RAW);
        audio.algorithm = switch (mode)
        {
            case BitwigProjectTag.MODE_RAW -> "raw";
            case BitwigProjectTag.MODE_REPITCH -> "repitch";
            case BitwigProjectTag.MODE_ELASTIQUE_PRO -> "elastique_pro";
            // The names of the other ones are not known, all of them keep the pitch
            default -> "stretch";
        };

        final List<Warp> warps = new ArrayList<> ();
        for (final BitwigObject warp: getChildren (properties, BitwigProjectTag.AUDIO_WARPS, BitwigProjectTag.EVENTS))
            warps.add (Utility.createWarp (warp.getDouble (BitwigProjectTag.POSITION, 0), warp.getDouble (BitwigProjectTag.WARP_SECONDS, 0)));
        warps.sort (Comparator.comparingDouble (warp -> warp.time));
        final boolean isStretched = mode != BitwigProjectTag.MODE_RAW && warps.size () > 1;

        final Clip clip = Utility.createClip (null, event.getDouble (BitwigProjectTag.POSITION, 0), event.getDouble (BitwigProjectTag.DURATION, 0));
        clip.enable = Boolean.valueOf (!event.getBoolean (BitwigProjectTag.IS_MUTED, false));
        clip.contentTimeUnit = isStretched ? TimeUnit.BEATS : TimeUnit.SECONDS;
        clip.playStart = Double.valueOf (event.getDouble (BitwigProjectTag.EVENT_OFFSET, 0));
        clip.fadeTimeUnit = TimeUnit.BEATS;
        clip.fadeInTime = Double.valueOf (event.getDouble (BitwigProjectTag.EVENT_FADE_IN, 0));
        clip.fadeOutTime = Double.valueOf (event.getDouble (BitwigProjectTag.EVENT_FADE_OUT, 0));

        final Timeline content;
        if (isStretched)
        {
            final Warps warpsContent = new Warps ();
            warpsContent.timeUnit = TimeUnit.BEATS;
            warpsContent.contentTimeUnit = TimeUnit.SECONDS;
            warpsContent.content = audio;
            warpsContent.events.addAll (warps);
            content = warpsContent;
        }
        else
            content = audio;

        final List<Points> expressions = convertExpressions (properties);
        if (expressions.isEmpty ())
            clip.content = content;
        else
        {
            if (!isStretched)
                for (final Points points: expressions)
                    points.points.forEach (point -> point.time = Double.valueOf (toSeconds (warps, point.time.doubleValue ())));
            final Lanes contentLanes = new Lanes ();
            contentLanes.lanes.add (content);
            contentLanes.lanes.addAll (expressions);
            clip.content = contentLanes;
        }
        return Optional.of (clip);
    }


    /**
     * Get the position in an audio file.
     *
     * @param warps The warp markers, sorted by their position
     * @param position The position in beats
     * @return The position in seconds
     */
    private static double toSeconds (final List<Warp> warps, final double position)
    {
        if (warps.size () < 2)
            return position;
        int index = 1;
        while (index < warps.size () - 1 && warps.get (index).time <= position)
            index++;
        final Warp from = warps.get (index - 1);
        final Warp to = warps.get (index);
        return to.time <= from.time ? from.contentTime : from.contentTime + (position - from.time) * (to.contentTime - from.contentTime) / (to.time - from.time);
    }


    private Optional<Audio> convertAudioFile (final BitwigObject audioFile, final Conversion conversion)
    {
        final BitwigObject fileObject = audioFile.getObject (BitwigTag.AUDIO_FILE);
        final Optional<File> file = fileObject == null ? Optional.empty () : BitwigSampleLoader.findFile (conversion.projectFolder, fileObject);
        if (file.isEmpty ())
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", fileObject == null ? audioFile.getString (BitwigTag.AUDIO_NAME) : fileObject.getString (BitwigTag.FILE_NAME));
            return Optional.empty ();
        }

        final String path = conversion.samplePaths.computeIfAbsent (file.get (), newFile -> {

            final String uniquePath = UniqueName.create ("audio/" + newFile.getName (), conversion.samplePaths::containsValue);
            conversion.mediaFiles.add (uniquePath, newFile);
            return uniquePath;

        });
        return Optional.of (Utility.createAudio (path, audioFile.getInteger (BitwigTag.AUDIO_SAMPLE_RATE, 44100), audioFile.getInteger (BitwigTag.AUDIO_CHANNELS, 2), audioFile.getDouble (BitwigTag.AUDIO_LENGTH, 0)));
    }

    // -----------------------------------------------------------
    // Automation


    /**
     * Convert all automation lanes of a track or the transport.
     *
     * @param object The track or transport
     * @param name The name to use in messages
     * @param trackLanes Where to add the automation, not used for the transport
     * @param conversion The conversion
     */
    private static void convertAutomation (final BitwigObject object, final String name, final Lanes trackLanes, final Conversion conversion)
    {
        for (final BitwigObject lane: getChildren (object, BitwigProjectTag.TRACK_AUTOMATION, BitwigProjectTag.AUTOMATION_LANES))
        {
            final BitwigObject content = lane.getObject (BitwigProjectTag.LANE_CONTENT);
            if (content != null)
                convertAutomationLane (lane.getObject (BitwigProjectTag.LANE_TARGET), BitwigAutomationClips.flatten (content), name, trackLanes, conversion);
        }

        for (final BitwigObject lane: getChildren (object, BitwigProjectTag.TRACK_ARRANGER_OLD, BitwigProjectTag.LANES_OLD))
            convertAutomationLane (lane.getObject (BitwigProjectTag.LANE_TARGET_OLD), getChildren (lane, BitwigProjectTag.LANE_POINTS_OLD, BitwigProjectTag.EVENTS), name, trackLanes, conversion);
    }


    private static void convertAutomationLane (final BitwigObject target, final List<BitwigObject> events, final String trackName, final Lanes trackLanes, final Conversion conversion)
    {
        if (target == null || events.isEmpty ())
            return;

        final Points points = new Points ();
        final BitwigObject bitwigParameter = target.getObject (BitwigProjectTag.TARGET_PARAMETER);
        final AutomationParameter parameter = conversion.parameters.get (bitwigParameter);
        if (parameter != null)
        {
            points.target.parameter = parameter.parameter;
            convertPoints (events, points, parameter.converter);
            final Project project = conversion.dawProject.getProject ();
            if (parameter.parameter == project.transport.tempo || parameter.parameter == project.transport.timeSignature)
            {
                TimeUtils.setTimeUnit (points, true);
                if (parameter.parameter == project.transport.tempo)
                {
                    points.unit = Unit.BPM;
                    project.arrangement.tempoAutomation = points;
                }
                else
                    project.arrangement.timeSignatureAutomation = points;
                return;
            }
            if (parameter.parameter instanceof final RealParameter realParameter)
                points.unit = realParameter.unit;
            trackLanes.lanes.add (points);
            return;
        }

        if (target.getClassID () == BitwigProjectTag.CLASS_DEVICE_TARGET && convertDeviceAutomation (target, events, points, conversion))
        {
            trackLanes.lanes.add (points);
            return;
        }

        if (bitwigParameter == null || bitwigParameter.getClassID () != BitwigProjectTag.CLASS_MIDI_TARGET)
        {
            conversion.addMessage (MSG_AUTOMATION, trackName + " - " + target.getString (BitwigProjectTag.TARGET_DEVICE_NAME) + ": " + target.getString (BitwigProjectTag.TARGET_PARAMETER_NAME));
            return;
        }

        points.unit = Unit.NORMALIZED;
        points.target.channel = Integer.valueOf (bitwigParameter.getInteger (BitwigProjectTag.MIDI_CHANNEL, 0));
        // Some old projects contain negative values
        DoubleUnaryOperator converter = value -> Math.clamp (value, 0, 1);
        switch (bitwigParameter.getInteger (BitwigProjectTag.MIDI_TYPE, -1))
        {
            case BitwigProjectTag.MIDI_PITCH_BEND:
                points.target.expression = ExpressionType.PITCH_BEND;
                converter = BitwigProjectSource::toNormalized;
                break;
            case BitwigProjectTag.MIDI_PRESSURE:
                points.target.expression = ExpressionType.CHANNEL_PRESSURE;
                break;
            case BitwigProjectTag.MIDI_CC:
                points.target.expression = ExpressionType.CHANNEL_CONTROLLER;
                points.target.controller = Integer.valueOf (bitwigParameter.getInteger (BitwigProjectTag.MIDI_CONTROLLER, 0));
                break;
            default:
                conversion.addMessage (MSG_AUTOMATION, trackName + " - " + target.getString (BitwigProjectTag.TARGET_PARAMETER_NAME));
                return;
        }
        convertPoints (events, points, converter);
        trackLanes.lanes.add (points);
    }


    /**
     * Convert the automation of the on/off state of a device or a parameter of a plug-in.
     *
     * @param target The target of the automation
     * @param events The points to convert
     * @param points Where to add the converted points
     * @param conversion The conversion
     * @return False if the parameter is not supported
     */
    private static boolean convertDeviceAutomation (final BitwigObject target, final List<BitwigObject> events, final Points points, final Conversion conversion)
    {
        // Devices inside of other devices are not converted
        final Device device = conversion.devices.get (target.getObject (BitwigProjectTag.TARGET_DEVICE));
        if (device == null)
            return false;

        final String path = target.getString (BitwigProjectTag.TARGET_PATH);
        if (BitwigProjectTag.PATH_ENABLED.equals (path))
        {
            points.target.parameter = device.enabled;
            convertPoints (events, points, DoubleUnaryOperator.identity ());
            return true;
        }

        final Setting setting = conversion.deviceSettings.getOrDefault (device, Collections.emptyMap ()).get (path);
        if (setting != null)
        {
            points.target.parameter = setting.parameter ();
            if (setting.parameter () instanceof final RealParameter realParameter)
            {
                points.unit = realParameter.unit;
                if (device instanceof final Equalizer equalizer && setting.isOutputGain ())
                    equalizer.outputGain = realParameter;
            }
            convertPoints (events, points, setting::toModel);
            return true;
        }

        // Before Bitwig 4.3 the path of the parameters was shorter
        final Matcher matcher = PLUGIN_PARAMETER.matcher (path);
        if (device instanceof BuiltinDevice || !matcher.matches ())
            return false;
        final Integer parameterID;
        try
        {
            final boolean isVst2 = device instanceof Vst2Plugin;
            if (isVst2 != "PARAM".equals (matcher.group (1)))
                return false;
            parameterID = Integer.valueOf (Integer.parseUnsignedInt (matcher.group (2), isVst2 ? 10 : 16));
        }
        catch (final NumberFormatException _)
        {
            return false;
        }

        Parameter parameter = null;
        for (final Parameter automatedParameter: device.automatedParameters)
            if (parameterID.equals (automatedParameter.parameterID))
                parameter = automatedParameter;
        if (parameter == null)
        {
            // The static value is only part of the state of the plug-in
            parameter = Utility.createRealParameter (Unit.NORMALIZED, 0, 1, events.getFirst ().getDouble (BitwigProjectTag.POINT_VALUE, 0));
            parameter.parameterID = parameterID;
            parameter.name = target.getString (BitwigProjectTag.TARGET_PARAMETER_NAME);
            device.automatedParameters.add (parameter);
        }
        points.target.parameter = parameter;
        points.unit = Unit.NORMALIZED;
        convertPoints (events, points, DoubleUnaryOperator.identity ());
        return true;
    }


    private static void convertPoints (final Collection<BitwigObject> events, final Points points, final DoubleUnaryOperator converter)
    {
        boolean isHeld = false;
        double heldValue = 0;
        for (final BitwigObject event: BitwigCurve.toLines (events))
        {
            final double position = event.getDouble (BitwigProjectTag.POSITION, 0);
            if (points.target.parameter instanceof BoolParameter)
            {
                final BoolPoint point = new BoolPoint ();
                point.time = Double.valueOf (position);
                point.value = Boolean.valueOf (event.getBoolean (BitwigProjectTag.POINT_SWITCH, false));
                points.points.add (point);
            }
            else if (points.target.parameter instanceof TimeSignatureParameter)
            {
                final BitwigTimeSignature signature = BitwigTimeSignature.decode (event.getInteger (BitwigProjectTag.POINT_SIGNATURE, 0));
                final TimeSignaturePoint point = new TimeSignaturePoint ();
                point.time = Double.valueOf (position);
                point.numerator = Integer.valueOf (signature.numerator ());
                point.denominator = Integer.valueOf (signature.denominator ());
                points.points.add (point);
            }
            else
            {
                // Use 2 points at the same position for a jump, since the interpretation of held
                // points is different in several applications
                final double value = converter.applyAsDouble (event.getDouble (BitwigProjectTag.POINT_VALUE, 0));
                if (isHeld && value != heldValue)
                    points.points.add (Utility.createPoint (position, heldValue, Interpolation.LINEAR));
                points.points.add (Utility.createPoint (position, value, Interpolation.LINEAR));
                isHeld = event.getInteger (BitwigProjectTag.POINT_INTERPOLATION, BitwigProjectTag.INTERPOLATION_LINEAR) == BitwigProjectTag.INTERPOLATION_HOLD;
                heldValue = value;
            }
        }
    }

    // -----------------------------------------------------------
    // Units


    private static double toVolume (final double level)
    {
        return level * level * level;
    }


    private static double toNormalized (final double value)
    {
        return (value + 1.0) / 2.0;
    }


    /**
     * Convert a color.
     *
     * @param color Red, green, blue and alpha, might be null
     * @return The formatted color, null if there is no color
     */
    private static String toColor (final float [] color)
    {
        if (color == null || color[3] == 0)
            return null;
        return String.format (Locale.US, "#%02x%02x%02x", Integer.valueOf (Math.round (color[0] * 255)), Integer.valueOf (Math.round (color[1] * 255)), Integer.valueOf (Math.round (color[2] * 255)));
    }
}
