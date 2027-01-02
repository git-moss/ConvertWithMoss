// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.sfz;

/**
 * The SFZ format consists of a number of headers. Below a header there are opcodes (key/value
 * pairs). See https://sfzformat.com
 *
 * @author Jürgen Moßgraber
 */
public class SfzOpcode
{
    // -----------------------------------------------------------
    // Control opcodes

    /** SFZ v2. Default path under which the samples should be found. */
    public static final String DEFAULT_PATH          = "default_path";

    // -----------------------------------------------------------
    // Global opcodes

    /** ARIA. Sets what is displayed in the default info tab of Sforzando. */
    public static final String GLOBAL_LABEL          = "global_label";

    // -----------------------------------------------------------
    // Voice life-cycle opcodes

    /** SFZ v2. The maximum number of voices which can be played at the same time. */
    public static final String POLYPHONY             = "polyphony";
    /** SFZ v1. The number of the exclusive group of a region. */
    public static final String GROUP                 = "group";
    /** SFZ v1. A region is switched off when a region of this group starts to play. */
    public static final String OFF_BY                = "off_by";

    // -----------------------------------------------------------
    // Group opcodes

    /** ARIA. Sets what is displayed in the default info tab of Sforzando. */
    public static final String GROUP_LABEL           = "group_label";
    /** SFZ v1. Sequence length, used together with seq_position to use samples as round robins. */
    public static final String SEQ_LENGTH            = "seq_length";

    // -----------------------------------------------------------
    // Key-switch opcodes

    /** SFZ v1. The lowest key of the key-switch range. */
    public static final String SW_LO_KEY             = "sw_lokey";
    /** SFZ v1. The highest key of the key-switch range. */
    public static final String SW_HI_KEY             = "sw_hikey";
    /** SFZ v1. The region plays if this was the last key-switch played in the range. */
    public static final String SW_LAST               = "sw_last";
    /**
     * SFZ v2. The region plays if the last key-switch is in the range of sw_lolast and sw_hilast.
     */
    public static final String SW_LO_LAST            = "sw_lolast";
    /** SFZ v2. The upper end of the key-switch range of sw_lolast. */
    public static final String SW_HI_LAST            = "sw_hilast";
    /** SFZ v1. The key-switch which is active before any key-switch is played. */
    public static final String SW_DEFAULT            = "sw_default";
    /** ARIA. The name of the key-switch which is displayed in Sforzando. */
    public static final String SW_LABEL              = "sw_label";

    // -----------------------------------------------------------
    // Region opcodes

    /** ARIA. Sets what is displayed in the default info tab of Sforzando. */
    public static final String REGION_LABEL          = "region_label";

    /** SFZ v1. Sets the trigger which will be used for the sample to play. */
    public static final String TRIGGER               = "trigger";

    /** SFZ v1. Defines which sample file the region will play. */
    public static final String SAMPLE                = "sample";
    /** SFZ v2. The direction in which the sample is to be played. */
    public static final String DIRECTION             = "direction";
    /** SFZ v1. The region will play if the internal sequence counter is equal to seq_position. */
    public static final String SEQ_POSITION          = "seq_position";

    /** SFZ v1. Sets low-key, high-key and pitch-key-center to the same note value. */
    public static final String KEY                   = "key";
    /** SFZ v1. Root key for the sample. */
    public static final String PITCH_KEY_CENTER      = "pitch_keycenter";
    /** SFZ v1. Determine the low boundary of a certain region. */
    public static final String LO_KEY                = "lokey";
    /** SFZ v1. Determine the high boundary of a certain region. */
    public static final String HI_KEY                = "hikey";
    /** SFZ v1. Fade in control based on MIDI note (keyboard position). Low boundary. */
    public static final String XF_IN_LO_KEY          = "xfin_lokey";
    /** SFZ v1. Fade in control based on MIDI note (keyboard position). High boundary. */
    public static final String XF_IN_HI_KEY          = "xfin_hikey";
    /** SFZ v1. Fade out control based on MIDI note (keyboard position). Low boundary. */
    public static final String XF_OUT_LO_KEY         = "xfout_lokey";
    /** SFZ v1. Fade out control based on MIDI note (keyboard position). High boundary. */
    public static final String XF_OUT_HI_KEY         = "xfout_hikey";

    /** SFZ v1. Determine the low velocity boundary of a certain region. */
    public static final String LO_VEL                = "lovel";
    /** SFZ v1. Determine the high velocity boundary of a certain region. */
    public static final String HI_VEL                = "hivel";
    /** SFZ v1. Fade in velocity control. Low boundary. */
    public static final String XF_IN_LO_VEL          = "xfin_lovel";
    /** SFZ v1. Fade in velocity control. High boundary. */
    public static final String XF_IN_HI_VEL          = "xfin_hivel";
    /** SFZ v1. Fade out velocity control. Low boundary. */
    public static final String XF_OUT_LO_VEL         = "xfout_lovel";
    /** SFZ v1. Fade out velocity control. High boundary. */
    public static final String XF_OUT_HI_VEL         = "xfout_hivel";

    /** SFZ v1. The offset used to play the sample (play start). */
    public static final String OFFSET                = "offset";
    /** SFZ v1. The endpoint of the sample. */
    public static final String END                   = "end";

    /** SFZ v1. The fine tuning for the sample, in cents. */
    public static final String TUNE                  = "tune";
    /** ARIA. Alias for tune. */
    public static final String PITCH                 = "pitch";
    /** SFZ v1. Defines how much the pitch changes with every note. */
    public static final String PITCH_KEYTRACK        = "pitch_keytrack";
    /** SFZ v1. The transposition of the sample in semitones. */
    public static final String TRANSPOSE             = "transpose";

    /** SFZ v1. The pitch bend up in cents (-9600 to 9600). */
    public static final String BEND_UP               = "bend_up";
    /** SFZ v1. The pitch bend down in cents (-9600 to 9600). */
    public static final String BEND_DOWN             = "bend_down";

    /** SFZ v1. The volume for the region, in decibels. */
    public static final String VOLUME                = "volume";
    /** SFZ v1. The panning for the region, in decibels. */
    public static final String PANNING               = "pan";

    /** SFZ v1. Allows playing samples with loops defined in the not looped mode. */
    public static final String LOOP_MODE             = "loop_mode";
    /** SFZ v2. Defines the looping mode. */
    public static final String LOOP_TYPE             = "loop_type";
    /** SFZ v1. The loop start point, in samples. */
    public static final String LOOP_START            = "loop_start";
    /** SFZ v2. Alternative to loop_start. */
    public static final String LOOPSTART             = "loopstart";
    /** SFZ v1. The loop end point, in samples. */
    public static final String LOOP_END              = "loop_end";
    /** SFZ v2. Alternative to loop_end. */
    public static final String LOOPEND               = "loopend";
    /** SFZ v2. Loop cross fade. */
    public static final String LOOP_CROSSFADE        = "loop_crossfade";
    /** SFZ v2. Loop tuning. */
    public static final String LOOP_TUNE             = "loop_tune";

    /** SFZ v1. The EG delay time. */
    public static final String AMPEG_DELAY           = "ampeg_delay";
    /** SFZ v1. The EG envelope start level. */
    public static final String AMPEG_START           = "ampeg_start";
    /** SFZ v1. The EG attack time. */
    public static final String AMPEG_ATTACK          = "ampeg_attack";
    /** SFZ v1. The change of the EG attack time at the maximum velocity. */
    public static final String AMPEG_VEL2ATTACK      = "ampeg_vel2attack";
    /** SFZ v1. The EG hold time. */
    public static final String AMPEG_HOLD            = "ampeg_hold";
    /** SFZ v1. The EG decay time. */
    public static final String AMPEG_DECAY           = "ampeg_decay";
    /** SFZ v1. The EG envelope sustain level. */
    public static final String AMPEG_SUSTAIN         = "ampeg_sustain";
    /** SFZ v1. The EG release time. */
    public static final String AMPEG_RELEASE         = "ampeg_release";
    /** ARIA. The amplitude EG attack slope time. */
    public static final String AMPEG_ATTACK_SHAPE    = "ampeg_attack_shape";
    /** ARIA. The amplitude EG decay slope time. */
    public static final String AMPEG_DECAY_SHAPE     = "ampeg_decay_shape";
    /** ARIA. The amplitude EG release slope time. */
    public static final String AMPEG_RELEASE_SHAPE   = "ampeg_release_shape";
    /** Cakewalk alias. The EG delay time. */
    public static final String AMP_DELAY             = "amp_delay";
    /** Cakewalk alias. The EG envelope start level. */
    public static final String AMP_START             = "amp_start";
    /** Cakewalk alias. The EG attack time. */
    public static final String AMP_ATTACK            = "amp_attack";
    /** Cakewalk alias. The EG hold time. */
    public static final String AMP_HOLD              = "amp_hold";
    /** Cakewalk alias. The EG decay time. */
    public static final String AMP_DECAY             = "amp_decay";
    /** Cakewalk alias. The EG envelope sustain level. */
    public static final String AMP_SUSTAIN           = "amp_sustain";
    /** Cakewalk alias. The EG release time. */
    public static final String AMP_RELEASE           = "amp_release";
    /** Amplifier velocity tracking. */
    public static final String AMP_VELOCITY_TRACK    = "amp_veltrack";
    /**
     * SFZ v1. The prefix of the amplifier velocity curve opcodes. The full opcode is amp_velcurve_N
     * with N being a velocity from 1 to 127 and the value the amplitude (0..1) at that velocity.
     * Players interpolate linearly between the given points.
     */
    public static final String AMP_VELOCITY_CURVE    = "amp_velcurve_";
    /** SFZ v1. Amplitude key tracking in decibels per key, relative to the amplitude center key. */
    public static final String AMP_KEY_TRACK         = "amp_keytrack";
    /** SFZ v1. The key at which the amplitude key tracking has no effect. */
    public static final String AMP_KEY_CENTER        = "amp_keycenter";

    /** SFZ v1. The amplitude LFO (tremolo) frequency in Hertz. */
    public static final String AMPLFO_FREQ           = "amplfo_freq";
    /** SFZ v1. The amplitude LFO (tremolo) depth in decibels. */
    public static final String AMPLFO_DEPTH          = "amplfo_depth";
    /** SFZ v1. The amplitude LFO (tremolo) delay time in seconds. */
    public static final String AMPLFO_DELAY          = "amplfo_delay";
    /** SFZ v1. The amplitude LFO (tremolo) fade-in time in seconds. */
    public static final String AMPLFO_FADE           = "amplfo_fade";
    /** SFZ v1. The amplitude LFO (tremolo) depth added by the modulation wheel in decibels. */
    public static final String AMPLFO_DEPTH_CC1      = "amplfo_depthcc1";
    /**
     * SFZ v2 alias. The amplitude LFO (tremolo) depth added by the modulation wheel in decibels.
     */
    public static final String AMPLFO_DEPTH_ONCC1    = "amplfo_depth_oncc1";

    // -----------------------------------------------------------
    // Filter opcodes

    /** SFZ v1. The cutoff frequency (Hz) of the 1st filter specified in Hertz. */
    public static final String CUTOFF                = "cutoff";
    /** SFZ v1. The filter cutoff resonance value, in decibel. */
    public static final String RESONANCE             = "resonance";
    /** SFZ v1. The type of filter. */
    public static final String FILTER_TYPE           = "fil_type";

    /** SFZ v1. The filter EG depth. */
    public static final String FILEG_DEPTH           = "fileg_depth";
    /** Cakewalk alias. The filter EG depth. */
    public static final String FIL_DEPTH             = "fil_depth";

    /** SFZ v1. The EG delay time. */
    public static final String FILEG_DELAY           = "fileg_delay";
    /** SFZ v1. The EG envelope start level. */
    public static final String FILEG_START           = "fileg_start";
    /** SFZ v1. The EG attack time. */
    public static final String FILEG_ATTACK          = "fileg_attack";
    /** SFZ v1. The EG hold time. */
    public static final String FILEG_HOLD            = "fileg_hold";
    /** SFZ v1. The EG decay time. */
    public static final String FILEG_DECAY           = "fileg_decay";
    /** SFZ v1. The EG envelope sustain level. */
    public static final String FILEG_SUSTAIN         = "fileg_sustain";
    /** SFZ v1. The EG release time. */
    public static final String FILEG_RELEASE         = "fileg_release";
    /** ARIA. The filter EG attack slope time. */
    public static final String FILEG_ATTACK_SHAPE    = "fileg_attack_shape";
    /** ARIA. The filter EG decay slope time. */
    public static final String FILEG_DECAY_SHAPE     = "fileg_decay_shape";
    /** ARIA. The filter EG release slope time. */
    public static final String FILEG_RELEASE_SHAPE   = "fileg_release_shape";
    /** Cakewalk alias. The EG delay time. */
    public static final String FIL_DELAY             = "fil_delay";
    /** Cakewalk alias. The EG envelope start level. */
    public static final String FIL_START             = "fil_start";
    /** Cakewalk alias. The EG attack time. */
    public static final String FIL_ATTACK            = "fil_attack";
    /** Cakewalk alias. The EG hold time. */
    public static final String FIL_HOLD              = "fil_hold";
    /** Cakewalk alias. The EG decay time. */
    public static final String FIL_DECAY             = "fil_decay";
    /** Cakewalk alias. The EG envelope sustain level. */
    public static final String FIL_SUSTAIN           = "fil_sustain";
    /** Cakewalk alias. The EG release time. */
    public static final String FIL_RELEASE           = "fil_release";

    /** SFZ v1. The filter cutoff LFO frequency in Hertz. */
    public static final String FILLFO_FREQ           = "fillfo_freq";
    /** SFZ v1. The filter cutoff LFO depth in cent. */
    public static final String FILLFO_DEPTH          = "fillfo_depth";
    /** SFZ v1. The filter cutoff LFO delay time in seconds. */
    public static final String FILLFO_DELAY          = "fillfo_delay";
    /** SFZ v1. The filter cutoff LFO fade-in time in seconds. */
    public static final String FILLFO_FADE           = "fillfo_fade";
    /** SFZ v1. The filter cutoff LFO depth added by the modulation wheel in cent. */
    public static final String FILLFO_DEPTH_CC1      = "fillfo_depthcc1";
    /** SFZ v2 alias. The filter cutoff LFO depth added by the modulation wheel in cent. */
    public static final String FILLFO_DEPTH_ONCC1    = "fillfo_depth_oncc1";

    /** Filter cutoff velocity tracking. */
    public static final String FIL_VELOCITY_TRACK    = "fil_veltrack";
    /** Filter cutoff key tracking. */
    public static final String FIL_KEY_TRACK         = "fil_keytrack";
    /** SFZ v1. The key at which the filter cutoff key tracking has no effect. */
    public static final String FIL_KEY_CENTER        = "fil_keycenter";
    /** SFZ v2. The modulation of the filter cutoff by the modulation wheel (MIDI CC 1) in cent. */
    public static final String CUTOFF_ONCC1          = "cutoff_oncc1";
    /**
     * SFZ v2 alias. The modulation of the filter cutoff by the modulation wheel (MIDI CC 1) in
     * cent.
     */
    public static final String CUTOFF_CC1            = "cutoff_cc1";

    // -----------------------------------------------------------
    // Pitch opcodes

    /** SFZ v1. The filter pitch EG depth. */
    public static final String PITCHEG_DEPTH         = "pitcheg_depth";
    /** Cakewalk alias. The filter pitch EG depth. */
    public static final String PITCH_DEPTH           = "pitch_depth";

    /** SFZ v1. The pitch EG delay time. */
    public static final String PITCHEG_DELAY         = "pitcheg_delay";
    /** SFZ v1. The pitch EG envelope start level. */
    public static final String PITCHEG_START         = "pitcheg_start";
    /** SFZ v1. The pitch EG attack time. */
    public static final String PITCHEG_ATTACK        = "pitcheg_attack";
    /** SFZ v1. The pitch EG hold time. */
    public static final String PITCHEG_HOLD          = "pitcheg_hold";
    /** SFZ v1. The pitch EG decay time. */
    public static final String PITCHEG_DECAY         = "pitcheg_decay";
    /** SFZ v1. The pitch EG envelope sustain level. */
    public static final String PITCHEG_SUSTAIN       = "pitcheg_sustain";
    /** SFZ v1. The pitch EG release time. */
    public static final String PITCHEG_RELEASE       = "pitcheg_release";
    /** Cakewalk alias. The pitch EG delay time. */
    public static final String PITCH_DELAY           = "pitch_delay";
    /** Cakewalk alias. The pitch EG envelope start level. */
    public static final String PITCH_START           = "pitch_start";
    /** Cakewalk alias. The pitch EG attack time. */
    public static final String PITCH_ATTACK          = "pitch_attack";
    /** Cakewalk alias. The pitch EG hold time. */
    public static final String PITCH_HOLD            = "pitch_hold";
    /** Cakewalk alias. The pitch EG decay time. */
    public static final String PITCH_DECAY           = "pitch_decay";
    /** Cakewalk alias. The pitch EG envelope sustain level. */
    public static final String PITCH_SUSTAIN         = "pitch_sustain";
    /** Cakewalk alias. The pitch EG release time. */
    public static final String PITCH_RELEASE         = "pitch_release";
    /** ARIA. The pitch EG attack slope time. */
    public static final String PITCHEG_ATTACK_SHAPE  = "pitcheg_attack_shape";
    /** ARIA. The pitch EG decay slope time. */
    public static final String PITCHEG_DECAY_SHAPE   = "pitcheg_decay_shape";
    /** ARIA. The pitch EG release slope time. */
    public static final String PITCHEG_RELEASE_SHAPE = "pitcheg_release_shape";

    /** SFZ v1. The pitch LFO (vibrato) frequency in Hertz. */
    public static final String PITCHLFO_FREQ         = "pitchlfo_freq";
    /** SFZ v1. The pitch LFO (vibrato) depth in cent. */
    public static final String PITCHLFO_DEPTH        = "pitchlfo_depth";
    /** SFZ v1. The pitch LFO (vibrato) delay time in seconds. */
    public static final String PITCHLFO_DELAY        = "pitchlfo_delay";
    /** SFZ v1. The pitch LFO (vibrato) fade-in time in seconds. */
    public static final String PITCHLFO_FADE         = "pitchlfo_fade";
    /** SFZ v1. The pitch LFO (vibrato) depth added by the modulation wheel in cent. */
    public static final String PITCHLFO_DEPTH_CC1    = "pitchlfo_depthcc1";
    /** SFZ v2 alias. The pitch LFO (vibrato) depth added by the modulation wheel in cent. */
    public static final String PITCHLFO_DEPTH_ONCC1  = "pitchlfo_depth_oncc1";


    /**
     * Private constructor for utility class.
     */
    private SfzOpcode ()
    {
        // Intentionally empty
    }
}
