// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

/**
 * The IDs of the classes, fields, devices and parameters which are used in Bitwig presets and
 * projects. The files contain no names for the classes and fields.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigTag
{
    // -----------------------------------------------------------
    // Devices and modulators

    /** The ID of the Sampler device. */
    public static final String DEVICE_SAMPLER             = "468bc14b-b2e7-45a1-9666-e83117fe404e";
    /** The ID of the Drum Machine device. */
    public static final String DEVICE_DRUM_MACHINE        = "8ea97e45-0255-40fd-bc7e-94419741e9d1";
    /** The ID of the ADSR modulator. */
    public static final String MODULATOR_ADSR             = "fad02a39-b88e-48da-9c54-8413ae396264";

    // -----------------------------------------------------------
    // Classes

    /** A device. */
    public static final int    CLASS_DEVICE               = 0x40;
    /** A multi-sample. */
    public static final int    CLASS_MULTI_SAMPLE         = 0x219;
    /** A sample with its playback settings. */
    public static final int    CLASS_SAMPLE               = 0x210;

    // -----------------------------------------------------------
    // Fields of a preset

    /** The device of the preset. */
    public static final int    PRESET_DEVICE              = 0x1421;
    /** All files which are stored in the preset. */
    public static final int    PRESET_FILES               = 0x1422;

    // -----------------------------------------------------------
    // Fields of devices and modulators

    /** The name of a parameter, the identifier of other objects. */
    public static final int    NAME                       = 0x2B9;
    /** The ID of a device. */
    public static final int    DEVICE_ID                  = 0x99;
    /** The parameters of a device. */
    public static final int    DEVICE_CONTENTS            = 0xA4;
    /** The name of the preset or the name which was given by the user. */
    public static final int    DEVICE_PRESET_NAME         = 0x12DE;
    /** The creator of the preset. */
    public static final int    DEVICE_CREATOR             = 0x9E;
    /** The description of the preset. */
    public static final int    DEVICE_DESCRIPTION         = 0x9F;
    /** The category of the preset. */
    public static final int    DEVICE_CATEGORY            = 0xA1;
    /** The tags of the preset, separated by spaces. */
    public static final int    DEVICE_TAGS                = 0xA2;
    /** The container of the modulators. */
    public static final int    DEVICE_MODULATORS          = 0x18F5;
    /** The list of the modulators in the container. */
    public static final int    MODULATOR_LIST             = 0x1A46;
    /** The ID of a modulator. */
    public static final int    MODULATOR_ID               = 0x18C6;
    /** The parameters of a modulator. */
    public static final int    MODULATOR_CONTENTS         = 0x18C7;
    /** False if the device or modulator is switched off. */
    public static final int    IS_ACTIVE                  = 0xA3;
    /** The list of parameters. */
    public static final int    PARAMETERS                 = 0x20C;

    // -----------------------------------------------------------
    // Fields of parameters

    /** A floating point value. */
    public static final int    VALUE_DOUBLE               = 0x136;
    /** The value of an enumeration. */
    public static final int    VALUE_ENUM                 = 0x273;
    /** An integer value. */
    public static final int    VALUE_INTEGER              = 0x330;
    /** A switch. */
    public static final int    VALUE_BOOLEAN              = 0x12F;
    /** The number of voices. */
    public static final int    POLY_VOICES                = 0x28FF;
    /** The targets of a modulation. */
    public static final int    MODULATION_TARGETS         = 0xE20;
    /** The path of the modulated parameter. */
    public static final int    MODULATION_PATH            = 0xE3D;
    /** The range of the modulated parameter. */
    public static final int    MODULATION_RANGE           = 0x1334;
    /** The amount of the modulation in the unit of the parameter. */
    public static final int    MODULATION_AMOUNT          = 0xE32;
    /** The minimum of the range. */
    public static final int    RANGE_MINIMUM              = 0x124;
    /** The maximum of the range. */
    public static final int    RANGE_MAXIMUM              = 0x125;
    /** The pads of a Drum Machine. */
    public static final int    DRUM_PAD_LIST              = 0x8E0;
    /** The MIDI note of a pad. */
    public static final int    DRUM_PAD_NOTE              = 0x8E5;
    /** The pad which is at the bottom left. */
    public static final int    DRUM_FIRST_NOTE            = 0x8EE;
    /** The chokes, which stop a pad if another one is played. */
    public static final int    DRUM_CHOKE_LIST            = 0x1812;
    /** The MIDI note of the pad which stops the other one. */
    public static final int    CHOKE_SOURCE               = 0x1814;
    /** The MIDI note of the pad which is stopped. */
    public static final int    CHOKE_TARGET               = 0x1815;
    /** The device chain of a pad. */
    public static final int    DRUM_PAD_CHAIN             = 0x349;
    /** The devices of a chain. */
    public static final int    CHAIN_DEVICES              = 0x87;

    // -----------------------------------------------------------
    // Fields of the Sampler

    /** The sample or multi-sample. */
    public static final int    SAMPLER_CONTENT            = 0x74C;
    /** Repitch and the other play modes. */
    public static final int    PLAYER_MODE                = 0x4194;
    /** 1 to play the full sample independent of the length of the note. */
    public static final int    PLAYER_ONE_SHOT            = 0x42E0;
    /** The zones of a multi-sample. */
    public static final int    MULTI_SAMPLE_ZONES         = 0x76D;
    /** The groups of a multi-sample. */
    public static final int    MULTI_SAMPLE_GROUPS        = 0xFAC;
    /** The category of a multi-sample. */
    public static final int    MULTI_SAMPLE_CATEGORY      = 0xFB4;
    /** The creator of a multi-sample. */
    public static final int    MULTI_SAMPLE_CREATOR       = 0xFB5;
    /** The keywords of a multi-sample. */
    public static final int    MULTI_SAMPLE_KEYWORDS      = 0xFB6;
    /** The description of a multi-sample. */
    public static final int    MULTI_SAMPLE_DESCRIPTION   = 0xFB7;
    /** The name of a group. */
    public static final int    GROUP_NAME                 = 0xFAE;

    /** The sample of a zone. */
    public static final int    ZONE_SAMPLE                = 0x76E;
    /** The index of the group or -1. */
    public static final int    ZONE_GROUP                 = 0x2693;
    /** The lowest key. */
    public static final int    ZONE_KEY_LOW               = 0x76F;
    /** The highest key. */
    public static final int    ZONE_KEY_HIGH              = 0x770;
    /** The crossfade of the lowest keys. */
    public static final int    ZONE_KEY_LOW_FADE          = 0xFA6;
    /** The crossfade of the highest keys. */
    public static final int    ZONE_KEY_HIGH_FADE         = 0xFA7;
    /** The lowest velocity. */
    public static final int    ZONE_VELOCITY_LOW          = 0x771;
    /** The highest velocity. */
    public static final int    ZONE_VELOCITY_HIGH         = 0x772;
    /** The crossfade of the lowest velocities. */
    public static final int    ZONE_VELOCITY_LOW_FADE     = 0xFA8;
    /** The crossfade of the highest velocities. */
    public static final int    ZONE_VELOCITY_HIGH_FADE    = 0xFA9;
    /** The lowest value of the select parameter. */
    public static final int    ZONE_SELECT_LOW            = 0x2696;
    /** The highest value of the select parameter. */
    public static final int    ZONE_SELECT_HIGH           = 0x2697;
    /** The crossfade of the lowest select values. */
    public static final int    ZONE_SELECT_LOW_FADE       = 0x2698;
    /** The crossfade of the highest select values. */
    public static final int    ZONE_SELECT_HIGH_FADE      = 0x2699;
    /** 0 = always play, 1 = round robin. */
    public static final int    ZONE_LOGIC                 = 0x269A;

    /** The object which contains the audio file, since Bitwig 6.1. */
    public static final int    SAMPLE_SOURCE              = 0x4112;
    /** The audio file. */
    public static final int    SAMPLE_AUDIO_FILE          = 0x748;
    /** The key tracking in the range of [0..1]. */
    public static final int    SAMPLE_KEY_TRACKING        = 0x75B;
    /** The root key. */
    public static final int    SAMPLE_ROOT_KEY            = 0x75C;
    /** The fine tuning in semitones. */
    public static final int    SAMPLE_TUNING              = 0x75D;
    /** The gain in dB. */
    public static final int    SAMPLE_GAIN                = 0x9E6;
    /** The start in seconds. */
    public static final int    SAMPLE_START               = 0x75E;
    /** The end in seconds. */
    public static final int    SAMPLE_END                 = 0x75F;
    /** 0 = off, 1 = forwards, 2 = ping-pong. */
    public static final int    SAMPLE_LOOP_MODE           = 0x763;
    /** The start of the loop in seconds. */
    public static final int    SAMPLE_LOOP_START          = 0x760;
    /** The end of the loop in seconds. */
    public static final int    SAMPLE_LOOP_END            = 0x761;
    /** The crossfade of the loop in the range of [0..1]. */
    public static final int    SAMPLE_LOOP_FADE           = 0x762;
    /** 0 = remain in loop, 1 = exit loop immediately, 2 = continue freely. */
    public static final int    SAMPLE_LOOP_RELEASE        = 0x4358;
    /** True if the sample is played backwards. */
    public static final int    SAMPLE_REVERSED            = 0x764;

    // -----------------------------------------------------------
    // Fields of an audio file

    /** The name of the audio file. */
    public static final int    AUDIO_NAME                 = 0x129F;
    /** The file which contains the audio, which can be a multi-sample file. */
    public static final int    AUDIO_FILE                 = 0x129E;
    /** The path of the audio file in the file which contains it, might be empty. */
    public static final int    AUDIO_PATH                 = 0xFB8;
    /** The sample rate. */
    public static final int    AUDIO_SAMPLE_RATE          = 0x94;
    /** The length in seconds. */
    public static final int    AUDIO_LENGTH               = 0x95;
    /** The number of channels. */
    public static final int    AUDIO_CHANNELS             = 0x96;
    /** The name of a file. */
    public static final int    FILE_NAME                  = 0x512;
    /** The path of a file in the ZIP archive or the project folder. */
    public static final int    FILE_PATH                  = 0xD3A;
    /** The location from which the file was loaded. */
    public static final int    FILE_LOCATION              = 0xD3B;
    /** The object which contains more locations of a file. */
    public static final int    FILE_OTHER_LOCATIONS       = 0x15;
    /** The locations of a file. */
    public static final int    LOCATION_LIST              = 0xC5B;
    /** The object which contains the checksum of a file. */
    public static final int    FILE_CHECKSUM              = 0x513;
    /** The size of a file in bytes. */
    public static final int    FILE_SIZE                  = 0x17;
    /** All audio files which are contained in a file. */
    public static final int    FILE_CONTENT               = 0x129C;
    /** The absolute path of a location. */
    public static final int    LOCATION_PATH              = 0x3B;
    /** The MD5 checksum. */
    public static final int    CHECKSUM_MD5               = 0x16;

    // -----------------------------------------------------------
    // Names of parameters

    /** The sample or multi-sample of the Sampler. */
    public static final String PARAM_SAMPLE               = "SAMPLE";
    /** The settings for playing samples. */
    public static final String PARAM_SAMPLE_PLAYER        = "SAMPLE_PLAYER";
    /** The voices. */
    public static final String PARAM_POLY                 = "POLY";
    /** The number of voices before Bitwig 3. */
    public static final String PARAM_VOICE_LIMIT          = "VOICE_LIMIT";
    /** Monophonic playback before Bitwig 3. */
    public static final String PARAM_MONO                 = "MONO";
    /** The gain in front of the filter. */
    public static final String PARAM_GAIN                 = "GAIN";
    /** The output level. */
    public static final String PARAM_OUTPUT               = "OUTPUT";
    /** The panorama. */
    public static final String PARAM_PANORAMA             = "PAN";
    /** The pitch in semitones. */
    public static final String PARAM_TRANSPOSE            = "TRANSPOSE";
    /** The velocity sensitivity in dB, the typing error is part of the format. */
    public static final String PARAM_VELOCITY_SENSITIVITY = "VELOCITY_SENSITIVETY";
    /** The type of the filter. */
    public static final String PARAM_FILTER_TYPE          = "FILTER_TYPE";
    /** The cutoff frequency as a MIDI note. */
    public static final String PARAM_FILTER_CUTOFF        = "FILT_FREQ";
    /** The resonance. */
    public static final String PARAM_FILTER_RESONANCE     = "FILT_RESO";
    /** The key tracking of the filter. */
    public static final String PARAM_FILTER_KEY_TRACKING  = "FILTER_KEYTRACK";
    /** The targets of the ADSR modulator. */
    public static final String PARAM_ENVELOPE_TARGETS     = "EG";
    /** The pads of the Drum Machine. */
    public static final String PARAM_DRUM_PADS            = "DRUM_PADS";
    /** The prefix of the path of a modulated parameter. */
    public static final String MODULATION_PATH_PREFIX     = "CONTENTS/";


    /**
     * Private constructor for utility class.
     */
    private BitwigTag ()
    {
        // Intentionally empty
    }
}
