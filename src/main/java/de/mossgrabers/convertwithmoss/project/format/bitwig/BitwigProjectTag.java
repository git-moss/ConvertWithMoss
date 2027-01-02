// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

/**
 * The classes and fields of a Bitwig Studio project. The ones of the Sampler and the files are in
 * BitwigTag.
 *
 * @author Jürgen Moßgraber
 */
class BitwigProjectTag
{
    // -----------------------------------------------------------
    // Classes

    /** The project. */
    static final int    CLASS_PROJECT             = 0x2E;
    /** A track. */
    static final int    CLASS_TRACK               = 0x90;
    /** A group of tracks. */
    static final int    CLASS_GROUP               = 0x1DD;
    /** A clip with notes. */
    static final int    CLASS_NOTE_CLIP           = 0x47;
    /** A clip with audio. */
    static final int    CLASS_AUDIO_CLIP          = 0xEE;
    /** A launcher clip with notes in Bitwig 6.0 Beta. */
    static final int    CLASS_LAUNCHER_NOTE_CLIP  = 0x1569;
    /** A launcher clip with audio in Bitwig 6.0 Beta. */
    static final int    CLASS_LAUNCHER_AUDIO_CLIP = 0x156C;
    /** The target of MIDI automation. */
    static final int    CLASS_MIDI_TARGET         = 0x2A4;
    /** The target of the automation of a device. */
    static final int    CLASS_DEVICE_TARGET       = 0x65;
    /** The entry of a VST 2 plug-in in the list of the devices. */
    static final int    CLASS_ENTRY_VST2          = 0x1A6;
    /** The entry of a VST 3 plug-in in the list of the devices. */
    static final int    CLASS_ENTRY_VST3          = 0x729;
    /** The entry of a CLAP plug-in in the list of the devices. */
    static final int    CLASS_ENTRY_CLAP          = 0x1014;
    /** A VST 2 plug-in. */
    static final int    CLASS_VST2                = 0x1A5;
    /** A VST 3 plug-in. */
    static final int    CLASS_VST3                = 0x728;
    /** A CLAP plug-in. */
    static final int    CLASS_CLAP                = 0x1012;
    /** A hybrid track in the track list of the metadata. */
    static final int    CLASS_INFO_HYBRID         = 0x289;

    // -----------------------------------------------------------
    // Project

    /** The name of the project. */
    static final int    PROJECT_NAME              = 0x44;
    /** The title of the song. */
    static final int    PROJECT_TITLE             = 0x11B3;
    /** The artist. */
    static final int    PROJECT_ARTIST            = 0x11BB;
    /** The original artist. */
    static final int    PROJECT_ORIGINAL_ARTIST   = 0x11B4;
    /** The album. */
    static final int    PROJECT_ALBUM             = 0x11B5;
    /** The songwriter. */
    static final int    PROJECT_WRITER            = 0x11B6;
    /** The producer. */
    static final int    PROJECT_PRODUCER          = 0x11B7;
    /** The year. */
    static final int    PROJECT_YEAR              = 0x11B8;
    /** The genre. */
    static final int    PROJECT_GENRE             = 0x11B9;
    /** The copyright. */
    static final int    PROJECT_COPYRIGHT         = 0x11BA;
    /** The comment. */
    static final int    PROJECT_COMMENT           = 0x46;
    /** The transport since Bitwig 6. */
    static final int    PROJECT_TRANSPORT         = 0x190;
    /** The transport before Bitwig 6. */
    static final int    PROJECT_TRANSPORT_OLD     = 0xBD9;
    /** The group which contains all tracks. */
    static final int    PROJECT_GROUP             = 0x4DD;
    /** The unique ID of a project, track, group or device. */
    static final int    UNIQUE_ID                 = 0xF;
    /** The second unique ID of a track or group. */
    static final int    TRACK_UNIQUE_ID           = 0xA51;

    // -----------------------------------------------------------
    // Transport

    /** The tempo. */
    static final int    TEMPO                     = 0x211;
    /** The lowest displayed tempo of the automation. */
    static final int    TEMPO_MINIMUM             = 0x3F73;
    /** The highest displayed tempo of the automation. */
    static final int    TEMPO_MAXIMUM             = 0x3F74;
    /** The time signature. */
    static final int    TIME_SIGNATURE            = 0x212;
    /** The encoded value of a time signature. */
    static final int    TIME_SIGNATURE_VALUE      = 0x1CBE;
    /** The object with the markers since Bitwig 6. */
    static final int    TRANSPORT_MARKERS         = 0x2ADC;
    /** The object with the scenes of the transport. */
    static final int    TRANSPORT_LAUNCHER        = 0x352F;

    // -----------------------------------------------------------
    // Groups and tracks

    /** The tracks and groups in a group. */
    static final int    GROUP_TRACKS              = 0x4DE;
    /** The effect tracks in a group. */
    static final int    GROUP_EFFECTS             = 0x4DF;
    /** The master track of a group. */
    static final int    GROUP_MASTER              = 0x4E0;
    /** The object with the scenes of a group since Bitwig 6. */
    static final int    GROUP_LAUNCHER            = 0x2BFB;
    /** The list of the scenes in the launcher since Bitwig 6. */
    static final int    LAUNCHER_SCENES           = 0x2DDB;
    /** The list of the scenes before Bitwig 6. */
    static final int    GROUP_SCENES_OLD          = 0x4E2;
    /** The object with the markers before Bitwig 6. */
    static final int    GROUP_MARKERS_OLD         = 0x58;
    /** The list of the markers before Bitwig 6. */
    static final int    MARKERS_OLD               = 0x98F;
    /** The scenes. */
    static final int    SCENES                    = 0x293;
    /** The name of a scene. */
    static final int    SCENE_NAME                = 0x109;
    /** The color of a scene. */
    static final int    SCENE_COLOR               = 0x25EC;
    /** The name of a track, group or marker lane. */
    static final int    TRACK_NAME                = 0x15B;
    /** The color of a track or group. */
    static final int    TRACK_COLOR               = 0x54C;
    /** False if the track is deactivated. */
    static final int    TRACK_IS_ACTIVE           = 0x1380;
    /** The kind of the track. */
    static final int    TRACK_KIND                = 0x927;
    /** True if sends with the default mode are pre-fader, only used for effect tracks. */
    static final int    TRACK_IS_PRE_FADER        = 0xACC;
    /** The view settings of each user. */
    static final int    TRACK_USERS               = 0x168;
    /** The displayed automation lane. */
    static final int    USER_LANE                 = 0x4E6;
    /** The automation lane which is displayed if there is no automation. */
    static final int    USER_DEFAULT_LANE         = 0x41F0;
    /** The object with the list of automated MIDI controllers. */
    static final int    TRACK_MIDI_TARGETS        = 0xBFD;
    /** The automated MIDI controllers. */
    static final int    MIDI_TARGET_LIST          = 0xBFC;
    /** The remote controls of the track. */
    static final int    TRACK_CONTROLS            = 0x35CB;
    /** The audio input. */
    static final int    TRACK_INPUT               = 0x896;
    /** The source of the audio input. */
    static final int    INPUT_SOURCE              = 0x89A;
    /** The audio output. */
    static final int    TRACK_OUTPUT              = 0x897;
    /** The target of the audio output. */
    static final int    OUTPUT_TARGET             = 0x89B;

    // -----------------------------------------------------------
    // Mixer

    /** The mixer of a track. */
    static final int    TRACK_MIXER               = 0x165;
    /** The volume. */
    static final int    MIXER_VOLUME              = 0x1A4;
    /** The panorama. */
    static final int    MIXER_PANORAMA            = 0x1A5;
    /** The mute state. */
    static final int    MIXER_MUTE                = 0x1A6;
    /** The solo state. */
    static final int    MIXER_SOLO                = 0x1A8;
    /** The sends. */
    static final int    MIXER_SENDS               = 0xA5;
    /** The level of a send. */
    static final int    SEND_LEVEL                = 0xAB3;
    /** The displayed name of a parameter, only set for the level of a send. */
    static final int    PARAMETER_NAME            = 0x335;
    /** The effect track of a send. */
    static final int    SEND_TARGET               = 0xBD0;
    /** The enabled state of a send. */
    static final int    SEND_IS_ENABLED           = 0x3558;
    /** The mode of a send: the setting of the effect track, pre- or post-fader. */
    static final int    SEND_MODE                 = 0xACD;
    /** The value of a parameter. */
    static final int    PARAMETER_VALUE           = 0x2C8;
    /** The value of a parameter which can be on or off. */
    static final int    PARAMETER_SWITCH          = 0xD2;

    // -----------------------------------------------------------
    // Devices

    /** The object with the devices of a track. */
    static final int    TRACK_DEVICES             = 0x164;
    /** The list of the devices. */
    static final int    DEVICE_LIST               = 0x144;
    /** The device in an entry of the list. */
    static final int    DEVICE                    = 0x197;
    /** The name of the preset in an entry of the list. */
    static final int    DEVICE_ENTRY_NAME         = 0x199;
    /** The name of a device. */
    static final int    DEVICE_NAME               = 0x9A;
    /** The vendor of a device. */
    static final int    DEVICE_VENDOR             = 0x9B;
    /** The category of the device. */
    static final int    DEVICE_CATEGORY           = 0x9C;
    /** The kind of a device. */
    static final int    DEVICE_KIND               = 0x9D;
    /** The ID of a VST 2 (number) or VST 3 plug-in (text). */
    static final int    PLUGIN_ID                 = 0xCE4;
    /** The ID of a CLAP plug-in. */
    static final int    PLUGIN_ID_CLAP            = 0x2EC9;
    /** The version of a VST 3 plug-in. */
    static final int    PLUGIN_VERSION            = 0xC5E;
    /** The version of a CLAP plug-in. */
    static final int    PLUGIN_VERSION_CLAP       = 0x2ECA;
    /** The name of the file with the state of a plug-in. */
    static final int    PLUGIN_STATE              = 0xBE5;

    // -----------------------------------------------------------
    // Clips

    /** The object with the clips since Bitwig 6. */
    static final int    TRACK_CONTENT             = 0x2BF8;
    /** The arranger clips since Bitwig 6. */
    static final int    CONTENT_ARRANGER          = 0x2D8E;
    /** The launcher clips since Bitwig 6. */
    static final int    CONTENT_LAUNCHER          = 0x2D8F;
    /** The arranger of a track before Bitwig 6. */
    static final int    TRACK_ARRANGER_OLD        = 0x15D;
    /** The arranger clips before Bitwig 6. */
    static final int    ARRANGER_CLIPS_OLD        = 0x238;
    /** The launcher of a track before Bitwig 6. */
    static final int    TRACK_LAUNCHER_OLD        = 0x15E;
    /** The object with references to the content of all clips. */
    static final int    TRACK_CLIP_CONTENTS       = 0x2AED;
    /** The references to the content of all clips. */
    static final int    CLIP_CONTENTS             = 0x10E6;
    /** The slots of the launcher, one for each scene. */
    static final int    SLOTS                     = 0x231;
    /** The clip in a slot. */
    static final int    SLOT_CLIP                 = 0x240;
    /** The list of clips, notes, audio events, markers or points. */
    static final int    EVENTS                    = 0x21F;
    /** The position in beats. */
    static final int    POSITION                  = 0x2AF;
    /** The length in beats. */
    static final int    DURATION                  = 0x26;
    /** True if a clip, note or audio event is muted. */
    static final int    IS_MUTED                  = 0x10F8;
    /** The content of a clip since Bitwig 6. */
    static final int    CLIP_CONTENT              = 0x2AE9;
    /** The object in the content. */
    static final int    CONTENT                   = 0x10E9;
    /** The content of a clip before Bitwig 6. */
    static final int    CLIP_CONTENT_OLD          = 0x288;
    /** The play range since Bitwig 6. */
    static final int    CLIP_RANGE                = 0x2ADB;
    /** The play range before Bitwig 6, part of the content. */
    static final int    CLIP_RANGE_OLD            = 0x98F;
    /** The name since Bitwig 6, part of the content. */
    static final int    CLIP_NAME                 = 0x2D24;
    /** The color since Bitwig 6, part of the content. */
    static final int    CLIP_COLOR                = 0x2D27;
    /** The name before Bitwig 6. */
    static final int    CLIP_NAME_OLD             = 0x286;
    /** The color before Bitwig 6. */
    static final int    CLIP_COLOR_OLD            = 0x280;
    /** The fade in of an audio clip in beats. */
    static final int    CLIP_FADE_IN              = 0x1947;
    /** The fade out of an audio clip in beats. */
    static final int    CLIP_FADE_OUT             = 0x1948;
    /** True if the clip is looped. */
    static final int    RANGE_IS_LOOPED           = 0x991;
    /** The position and length of the loop. */
    static final int    RANGE_LOOP                = 0x992;
    /** The start of the playback. */
    static final int    RANGE_START               = 0x98C;
    /** The end of the playback. */
    static final int    RANGE_STOP                = 0x98D;
    /** The object with the lanes of the content. */
    static final int    CONTENT_LANES             = 0x49C;
    /** The lanes, one for each key or only one for audio. */
    static final int    LANES                     = 0x18CB;

    // -----------------------------------------------------------
    // Notes

    /** The key of all notes in a lane. */
    static final int    LANE_KEY                  = 0xEE;
    /** The MIDI channel of all notes in a lane. */
    static final int    LANE_CHANNEL              = 0x2681;
    /** The velocity. */
    static final int    NOTE_VELOCITY             = 0xEF;
    /** The release velocity. */
    static final int    NOTE_RELEASE              = 0xF0;
    /** The probability. */
    static final int    NOTE_CHANCE               = 0x2DFC;
    /**
     * The other operators of a note, e.g. for repeats. Their value is 0 if they are not used.
     */
    static final int [] NOTE_OPERATORS            =
    {
        0x2DFE,
        0x2E5E,
        0x2E6D,
        0x2E62,
        0x2E6A,
        0x2E6E
    };
    /** The expressions of a note or the source of an audio event. */
    static final int    EXPRESSIONS               = 0x288;
    /** The timbre expression [-1..1]. */
    static final int    EXPRESSION_TIMBRE         = 0xC32;
    /** The transposition in semitones. */
    static final int    EXPRESSION_TRANSPOSE      = 0xC33;
    /** The gain. */
    static final int    EXPRESSION_GAIN           = 0xC34;
    /** The panorama [-1..1]. */
    static final int    EXPRESSION_PANORAMA       = 0xC35;
    /** The pressure expression [0..1]. */
    static final int    EXPRESSION_PRESSURE       = 0x16AA;

    // -----------------------------------------------------------
    // Audio

    /** The start in the audio: in beats if it is stretched, otherwise in seconds. */
    static final int    EVENT_OFFSET              = 0xC04;
    /** The length of the audio file in seconds. */
    static final int    EVENT_END                 = 0xC05;
    /** The fade in of an audio event in beats, negative for a crossfade. */
    static final int    EVENT_FADE_IN             = 0x1259;
    /** The fade out of an audio event in beats. */
    static final int    EVENT_FADE_OUT            = 0x125A;
    /** The object with the audio file. */
    static final int    AUDIO_SOURCE              = 0x20D;
    /** The audio file. */
    static final int    AUDIO_FILE                = 0x4B4;
    /** The stretch mode. */
    static final int    AUDIO_MODE                = 0x4B0;
    /** True if the audio is played backwards. */
    static final int    AUDIO_IS_REVERSED         = 0x10AD;
    /** The object with the warp markers. */
    static final int    AUDIO_WARPS               = 0x192;
    /** The position of a warp marker in the audio file. */
    static final int    WARP_SECONDS              = 0xA6;

    // -----------------------------------------------------------
    // Automation

    /** The object with the automation since Bitwig 6. */
    static final int    TRACK_AUTOMATION          = 0x2DC9;
    /** The automation lanes. */
    static final int    AUTOMATION_LANES          = 0x4BA;
    /** The lanes which are displayed if there is no automation. */
    static final int    DEFAULT_LANES             = 0x3F83;
    /** The content of a lane. */
    static final int    LANE_CONTENT              = 0x2D8C;
    /** The launcher slots of a lane. */
    static final int    LANE_LAUNCHER             = 0x2D8D;
    /** The list with the contents of all clips of the lane. */
    static final int    LANE_CLIP_CONTENTS        = 0x2AEC;
    /** The points of the arranger in the content of a lane. */
    static final int    LANE_POINTS               = 0x35AC;
    /** The target of a lane. */
    static final int    LANE_TARGET               = 0x2A3;
    /** The automation lanes before Bitwig 6, part of the arranger. */
    static final int    LANES_OLD                 = 0x239;
    /** The target of a lane before Bitwig 6. */
    static final int    LANE_TARGET_OLD           = 0x4CC;
    /** The points of an automation clip or of a lane before Bitwig 6. */
    static final int    LANE_POINTS_OLD           = 0x48E;
    /**
     * The lists with the automation of a clip before Bitwig 6. They have the same type but their
     * difference is not known.
     */
    static final int [] CLIP_AUTOMATION_OLD       =
    {
        0x49D,
        0xBAC,
        0xBAD
    };
    /** The parameter. */
    static final int    TARGET_PARAMETER          = 0x41;
    /** The displayed name of the parameter. */
    static final int    TARGET_PARAMETER_NAME     = 0x133A;
    /** The displayed name of the device. */
    static final int    TARGET_DEVICE_NAME        = 0x133B;
    /** The entry of the device in the list of the devices. */
    static final int    TARGET_DEVICE             = 0xEC;
    /** The path of the parameter in the device. */
    static final int    TARGET_PATH               = 0xED;
    /** The range of the parameter. */
    static final int    TARGET_RANGE              = 0xE92;
    /** How the values are converted for the display. */
    static final int    RANGE_SCALE               = 0x126;
    /** Is 2 for gains. */
    static final int    RANGE_DIGITS              = 0xBC6;
    /** The displayed unit. */
    static final int    RANGE_UNIT                = 0x128;
    /** The chain in a slot of a device. */
    static final int    SLOT_CHAIN                = 0x8E1;
    /** The port of an audio input. */
    static final int    INPUT_ROUTING             = 0x10FF;
    /** The description of the input for each audio interface. */
    static final int    INPUT_PORTS               = 0x1190;
    /** The port of an audio or MIDI output. */
    static final int    OUTPUT_ROUTING            = 0x10FE;
    /** The description of the audio output for each audio interface. */
    static final int    OUTPUT_AUDIO_PORTS        = 0x118D;
    /** The description of the MIDI output for each computer. */
    static final int    OUTPUT_MIDI_PORTS         = 0x11A8;
    /** The name of an audio port. */
    static final int    AUDIO_PORT_NAME           = 0x1D18;
    /** The name of a MIDI port. */
    static final int    MIDI_PORT_NAME            = 0x11A7;
    /** The selected entry of a parameter with a list. */
    static final int    VALUE_ENUM                = 0x273;
    /** The type of a MIDI target. */
    static final int    MIDI_TYPE                 = 0xBF8;
    /** The MIDI channel of a MIDI target. */
    static final int    MIDI_CHANNEL              = 0x2705;
    /** The controller of a MIDI target. */
    static final int    MIDI_CONTROLLER           = 0xBF9;
    /** The value of a point. */
    static final int    POINT_VALUE               = 0x28F;
    /** The value of a point which can be on or off. */
    static final int    POINT_SWITCH              = 0x12E;
    /** The time signature of a point. */
    static final int    POINT_SIGNATURE           = 0xE3;
    /** The interpolation between a point and the next one. */
    static final int    POINT_INTERPOLATION       = 0x359E;
    /** The curvature of a point. */
    static final int    POINT_CURVE               = 0xBA6;
    /** The name of a marker. */
    static final int    MARKER_NAME               = 0x98B;
    /** The color of a marker. */
    static final int    MARKER_COLOR              = 0xE52;

    // -----------------------------------------------------------
    // Track list in the metadata

    /** The group of the project. */
    static final int    INFO_ROOT                 = 0xAD2;
    /** The name of a track or group. */
    static final int    INFO_NAME                 = 0xAD1;
    /** The tracks in a group. */
    static final int    INFO_TRACKS               = 0xACE;
    /** The effect tracks in a group. */
    static final int    INFO_EFFECTS              = 0xACF;
    /** The master track of a group. */
    static final int    INFO_MASTER               = 0xAD0;

    // -----------------------------------------------------------
    // Values

    /** Instrument track. */
    static final int    KIND_INSTRUMENT           = 0;
    /** Audio or effect track. */
    static final int    KIND_AUDIO                = 1;
    /** Hybrid track (notes and audio) or master track. */
    static final int    KIND_HYBRID               = 2;
    /** The send uses the setting of the effect track. */
    static final int    SEND_MODE_AUTO            = 0;
    /** Pre-fader send. */
    static final int    SEND_MODE_PRE             = 1;
    /** The path for the on/off state of a device. */
    static final String PATH_ENABLED              = "On";
    /** The path for a parameter of a Bitwig device, followed by its ID. */
    static final String PATH_CONTENTS             = "CONTENTS/";
    /** The path for a parameter of a VST 2 plug-in, followed by its index. */
    static final String PATH_VST2                 = "CONTENTS/PARAM";
    /** The path for a parameter of a VST 3 or CLAP plug-in, followed by its hexadecimal ID. */
    static final String PATH_PLUGIN               = "CONTENTS/ROOT_GENERIC_MODULE/PID";
    /** The folder with the states of the plug-ins in the ZIP archive. */
    static final String PLUGIN_STATES             = "plugin-states/";
    /** Audio effect. */
    static final int    DEVICE_AUDIO_EFFECT       = 0;
    /** Note effect. */
    static final int    DEVICE_NOTE_EFFECT        = 1;
    /** Instrument. */
    static final int    DEVICE_INSTRUMENT         = 2;
    /** Pitch bend [-1..1]. */
    static final int    MIDI_PITCH_BEND           = 0;
    /** Channel pressure [0..1]. */
    static final int    MIDI_PRESSURE             = 1;
    /** MIDI CC [0..1]. */
    static final int    MIDI_CC                   = 2;
    /** The audio is not stretched. */
    static final int    MODE_RAW                  = 0;
    /** Stretch. */
    static final int    MODE_STRETCH              = 1;
    /** Repitch. */
    static final int    MODE_REPITCH              = 2;
    /** Elastique Pro. */
    static final int    MODE_ELASTIQUE_PRO        = 10;
    /** The value is held up to the next point. */
    static final int    INTERPOLATION_HOLD        = 0;
    /** A line to the next point. */
    static final int    INTERPOLATION_LINEAR      = 1;


    /**
     * Private constructor since this is a class which only contains constants.
     */
    private BitwigProjectTag ()
    {
        // Intentionally empty
    }
}
