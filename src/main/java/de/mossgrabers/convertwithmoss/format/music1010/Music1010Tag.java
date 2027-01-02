// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010;

/**
 * The 1010music preset format consists of several XML tags.
 *
 * @author Jürgen Moßgraber
 */
public class Music1010Tag
{
    /** The root tag. */
    public static final String ROOT                       = "document";
    /** The session tag. */
    public static final String SESSION                    = "session";
    /** The cell tag. */
    public static final String CELL                       = "cell";
    /** The parameters tag. */
    public static final String PARAMS                     = "params";

    /** The version attribute. */
    public static final String ATTR_VERSION               = "version";

    /** The row attribute. */
    public static final String ATTR_ROW                   = "row";
    /** The column attribute. */
    public static final String ATTR_COLUMN                = "column";
    /** The layer attribute. */
    public static final String ATTR_LAYER                 = "layer";
    /** The filename attribute. */
    public static final String ATTR_FILENAME              = "filename";
    /** The type attribute. */
    public static final String ATTR_TYPE                  = "type";

    /** The interpolation quality attribute. */
    public static final String ATTR_INTERPOLATION_QUALITY = "interpqual";

    /** The root note attribute. */
    public static final String ATTR_ROOT_NOTE             = "rootnote";
    /** The low note attribute. */
    public static final String ATTR_LO_NOTE               = "keyrangebottom";
    /** The top note attribute. */
    public static final String ATTR_HI_NOTE               = "keyrangetop";
    /** The velocity range bottom attribute. */
    public static final String ATTR_LO_VEL                = "velrangebottom";
    /** The velocity range top attribute. */
    public static final String ATTR_HI_VEL                = "velrangetop";
    /** The MIDI input channel attribute. */
    public static final String ATTR_MIDI_MODE             = "midimode";

    /** The asset source row attribute. */
    public static final String ATTR_ASSET_SOURCE_ROW      = "asssrcrow";
    /** The asset source column attribute. */
    public static final String ATTR_ASSET_SOURCE_COLUMN   = "asssrccol";

    /** The amplitude envelope attack. */
    public static final String ATTR_AMPEG_ATTACK          = "envattack";
    /** The amplitude envelope decay. */
    public static final String ATTR_AMPEG_DECAY           = "envdecay";
    /** The amplitude envelope sustain. */
    public static final String ATTR_AMPEG_SUSTAIN         = "envsus";
    /** The amplitude envelope release. */
    public static final String ATTR_AMPEG_RELEASE         = "envrel";

    /** The filter cutoff frequency. Also indicates low-pass or high-pass. */
    public static final String ATTR_FILTER_CUTOFF         = "dualfilcutoff";
    /** The filter resonance. */
    public static final String ATTR_FILTER_RESONANCE      = "res";

    /** The modulation source tag. */
    public static final String MOD_SOURCE                 = "modsource";

    /** The modulation destination. */
    public static final String ATTR_MOD_DESTINATION       = "dest";
    /** The modulation source. */
    public static final String ATTR_MOD_SOURCE            = "src";
    /** The modulation slot index. */
    public static final String ATTR_MOD_SLOT              = "slot";
    /** The modulation amount. */
    public static final String ATTR_MOD_AMOUNT            = "amount";

    /** The attribute for multi-sample mode. */
    public static final String ATTR_MULTISAMPLE_MODE      = "multisammode";
    /** The attribute for cell mode. */
    public static final String ATTR_CELL_MODE             = "cellmode";

    /** The attribute for reverse sample play-back. */
    public static final String ATTR_REVERSE               = "reverse";
    /** The attribute for the sample start. */
    public static final String ATTR_SAMPLE_START          = "samstart";
    /** The attribute for the sample length. */
    public static final String ATTR_SAMPLE_LENGTH         = "samlen";
    /** The attribute for the sample trigger type: 0 (Trigger), 1 (Normal), 2 (Toggle). */
    public static final String ATTR_SAMPLE_TRIGGER_TYPE   = "samtrigtype";
    /** The attribute for the choke group: 0 (no choke group), 1 and above (choke group). */
    public static final String ATTR_CHOKE_GROUP           = "chokegrp";
    /** The attribute for muting a cell: 0 (not muted), 1 (muted). */
    public static final String ATTR_MUTE                  = "mute";
    /**
     * The attribute for the poly mode: 0 (Mono), 1 (Poly 2), 2 (Poly 4), 3 (Poly 6), 4 (Poly 8), 5
     * (Poly X).
     */
    public static final String ATTR_POLY_MODE             = "polymode";

    /** The attribute for the level of a cell in dB * 1000, -96dB to +12dB. */
    public static final String ATTR_GAIN                  = "gaindb";
    /**
     * The attribute for the influence of the velocity on the level, 0..1000. The level is
     * multiplied with 1 - amount * (1 - velocity / 127), so the highest velocity always plays at
     * the full level (measured on a bento).
     */
    public static final String ATTR_VELOCITY_AMOUNT       = "velamount";
    /** The attribute for the sample pitch. */
    public static final String ATTR_PITCH                 = "pitch";
    /** The attribute for the sample panning. */
    public static final String ATTR_PANNING               = "panpos";

    /** The attribute for the loop mode. */
    public static final String ATTR_LOOP_MODE             = "loopmodes";
    /** The attribute for the loop start. */
    public static final String ATTR_LOOP_START            = "loopstart";
    /** The attribute for the loop end. */
    public static final String ATTR_LOOP_END              = "loopend";
    /** The attribute for the loop fade amount. */
    public static final String ATTR_LOOP_FADE_AMOUNT      = "loopfadeamt";

    /** The waveform of the low frequency oscillator. */
    public static final String ATTR_LFO_WAVE              = "lfowave";
    /** The rate of the low frequency oscillator. */
    public static final String ATTR_LFO_RATE              = "lforate";
    /** The depth of the low frequency oscillator. */
    public static final String ATTR_LFO_AMOUNT            = "lfoamount";
    /** Restart the low frequency oscillator on each note. */
    public static final String ATTR_LFO_KEY_TRIGGER       = "lfokeytrig";
    /** Synchronize the low frequency oscillator to the tempo. */
    public static final String ATTR_LFO_BEAT_SYNC         = "lfobeatsync";
    /** The tempo synchronized rate of the low frequency oscillator. */
    public static final String ATTR_LFO_RATE_BEAT_SYNC    = "lforatebeatsync";

    // -----------------------------------------------------------
    // Bento specific

    /** The track tag. */
    public static final String TRACK                      = "track";
    /** The name of a track. */
    public static final String ATTR_CELLNAME              = "cellname";
    /** The velocity range bottom attribute. */
    public static final String ATTR_ROOT_VEL              = "velroot";
    /** The MIDI input channel attribute. */
    public static final String ATTR_MIDI_INPUT_CHANNEL    = "midiinchan";
    /** The MIDI output port of an external track: 0 (all), 1 (TRS 1), 2 (TRS 2), 3 (USB). */
    public static final String ATTR_MIDI_OUTPUT_PORT      = "midioutport";
    /** The MIDI output channel of an external track: 0 (none), 1 to 16. */
    public static final String ATTR_MIDI_OUTPUT_CHANNEL   = "midioutchan";
    /** The index of the audio input of an external track. */
    public static final String ATTR_TRACK_INPUT           = "trkinput";
    /** The level of the audio input of an external track in dB * 1000. */
    public static final String ATTR_TRACK_INPUT_GAIN      = "in1gain";
    /** The level of a track in dB * 1000. */
    public static final String ATTR_TRACK_GAIN            = "trkgain";
    /** The panning of a track in the range of -1000 (left) to 1000 (right). */
    public static final String ATTR_TRACK_PANNING         = "trkpan";
    /** Mutes a track: 0 (not muted), 1 (muted). */
    public static final String ATTR_TRACK_MUTE            = "trkmute";
    /** Solos a track: 0 (not soloed), 1 (soloed). */
    public static final String ATTR_TRACK_SOLO            = "trksolo";
    /** Mutes the pad of an instrument: 0 (not muted), 1 (muted). */
    public static final String ATTR_PAD_MUTE              = "padmute";

    // -----------------------------------------------------------
    // Bento projects

    /** The sequence tag. */
    public static final String SEQUENCE                   = "sequence";
    /** The tag for one event of a sequence. */
    public static final String SEQUENCE_EVENT             = "seqevent";

    /** The position of a track, pad, sequence or scene on the device. */
    public static final String ATTR_POSITION              = "celldisppos";
    /** The tempo in BPM. */
    public static final String ATTR_TEMPO                 = "globtempo";
    /** The swing in percent, 50 is off. */
    public static final String ATTR_SWING                 = "swing";
    /** Song mode is active if set to 1. */
    public static final String ATTR_SONG_MODE             = "songmode";
    /** The master volume in dB * 1000. */
    public static final String ATTR_MASTER_GAIN           = "maingain";
    /** The level of the send to the delay in the range of [0..1000]. */
    public static final String ATTR_TRACK_FX1_SEND        = "trkfx1send";
    /** The level of the send to the reverb in the range of [0..1000]. */
    public static final String ATTR_TRACK_FX2_SEND        = "trkfx2send";

    /** The index of the length of a step. */
    public static final String ATTR_STEP_LENGTH           = "notesteplen";
    /** 1 if the notes of a sequence are aligned to the steps. */
    public static final String ATTR_STEP_MODE             = "seqstepmode";
    /** The number of steps of a sequence. */
    public static final String ATTR_STEP_COUNT            = "notestepcount";
    /** The step of an event. */
    public static final String ATTR_EVENT_STEP            = "step";
    /** The start of an event in ticks. */
    public static final String ATTR_EVENT_START           = "strtks";
    /** The length of an event in steps. */
    public static final String ATTR_EVENT_STEP_COUNT      = "lencount";
    /** The length of an event in ticks. */
    public static final String ATTR_EVENT_LENGTH          = "lentks";
    /** The velocity of an event. */
    public static final String ATTR_EVENT_VELOCITY        = "velocity";
    /** The pad of an event, not present for the first pad. */
    public static final String ATTR_EVENT_PAD             = "chan";

    /** The loop mode of a loop track, 0 (off) or 1 (on). */
    public static final String ATTR_LOOP_TRACK_LOOP_MODE  = "loopmode";
    /** The number of beats of a loop, 0 is automatic. */
    public static final String ATTR_BEAT_COUNT            = "beatcount";
    /** The interval to synchronize a loop with the tempo, 0 is off. */
    public static final String ATTR_SYNC_TYPE             = "synctype";
    /** The length of a loop in ticks which was detected by the device. */
    public static final String ATTR_CLIP_LENGTH           = "cliplength";
    /** The index of a loop group. */
    public static final String ATTR_LOOP_GROUP_INDEX      = "lgindex";
    /** The loops of a loop group, 1 bit for each position. */
    public static final String ATTR_LOOP_GROUP_MASK       = "lgmask";

    /** The number of repetitions of a scene. */
    public static final String ATTR_SCENE_PLAY_COUNT      = "sceneplaycount";
    /** The position of the track of a scene entry. */
    public static final String ATTR_SCENE_TRACK_INDEX     = "scenetrackindex";
    /** The position of the sequence of a scene entry plus 1, 0 if there is none. */
    public static final String ATTR_SCENE_SEQUENCE_INDEX  = "sceneseqindex";


    /**
     * Private constructor for utility class.
     */
    private Music1010Tag ()
    {
        // Intentionally empty
    }
}
