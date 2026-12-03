// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

/**
 * The dimensions by which a region of a GigaStudio instrument can be split into dimension regions.
 *
 * @author Jürgen Moßgraber
 */
public enum GigDimension
{
    /** The dimension is not in use. */
    NONE(0x00, "None"),
    /** Splits the 2 channels of a stereo sample. */
    SAMPLE_CHANNEL(0x80, "Sample Channel"),
    /** Layers which are played at the same time. */
    LAYER(0x81, "Layer"),
    /** The velocity of the played note. */
    VELOCITY(0x82, "Velocity"),
    /** Channel key pressure. */
    CHANNEL_AFTERTOUCH(0x83, "Channel Aftertouch"),
    /** Samples which are triggered when a key is released. */
    RELEASE_TRIGGER(0x84, "Release Trigger"),
    /** Key-switching. */
    KEYBOARD(0x85, "Keyswitch"),
    /** Different samples are triggered in sequence each time the same note is played. */
    ROUND_ROBIN(0x86, "Round Robin"),
    /** Different samples are triggered in random order. */
    RANDOM(0x87, "Random"),
    /** For legato and repetition modes. */
    SMART_MIDI(0x88, "Smart MIDI"),
    /** Different samples are triggered in sequence each time any key is played. */
    ROUND_ROBIN_KEYBOARD(0x89, "Round Robin Keyboard"),
    /** Modulation wheel (MIDI CC 1). */
    MOD_WHEEL(0x01, "Modulation Wheel"),
    /** Breath controller (MIDI CC 2). */
    BREATH(0x02, "Breath Controller"),
    /** Foot pedal (MIDI CC 4). */
    FOOT(0x04, "Foot Pedal"),
    /** Portamento time (MIDI CC 5). */
    PORTAMENTO_TIME(0x05, "Portamento Time"),
    /** Effect controller 1 (MIDI CC 12). */
    EFFECT_1(0x0C, "Effect Controller 1"),
    /** Effect controller 2 (MIDI CC 13). */
    EFFECT_2(0x0D, "Effect Controller 2"),
    /** General purpose controller 1 (MIDI CC 16). */
    GENERAL_PURPOSE_1(0x10, "General Purpose 1"),
    /** General purpose controller 2 (MIDI CC 17). */
    GENERAL_PURPOSE_2(0x11, "General Purpose 2"),
    /** General purpose controller 3 (MIDI CC 18). */
    GENERAL_PURPOSE_3(0x12, "General Purpose 3"),
    /** General purpose controller 4 (MIDI CC 19). */
    GENERAL_PURPOSE_4(0x13, "General Purpose 4"),
    /** General purpose controller 5 (MIDI CC 80). */
    GENERAL_PURPOSE_5(0x30, "General Purpose 5"),
    /** General purpose controller 6 (MIDI CC 81). */
    GENERAL_PURPOSE_6(0x31, "General Purpose 6"),
    /** General purpose controller 7 (MIDI CC 82). */
    GENERAL_PURPOSE_7(0x32, "General Purpose 7"),
    /** General purpose controller 8 (MIDI CC 83). */
    GENERAL_PURPOSE_8(0x33, "General Purpose 8"),
    /** Sustain pedal (MIDI CC 64). */
    SUSTAIN_PEDAL(0x40, "Sustain Pedal"),
    /** Portamento (MIDI CC 65). */
    PORTAMENTO(0x41, "Portamento"),
    /** Sostenuto pedal (MIDI CC 66). */
    SOSTENUTO_PEDAL(0x42, "Sostenuto Pedal"),
    /** Soft pedal (MIDI CC 67). */
    SOFT_PEDAL(0x43, "Soft Pedal"),
    /** Effect 1 depth (MIDI CC 91). */
    EFFECT_1_DEPTH(0x5B, "Effect 1 Depth"),
    /** Effect 2 depth (MIDI CC 92). */
    EFFECT_2_DEPTH(0x5C, "Effect 2 Depth"),
    /** Effect 3 depth (MIDI CC 93). */
    EFFECT_3_DEPTH(0x5D, "Effect 3 Depth"),
    /** Effect 4 depth (MIDI CC 94). */
    EFFECT_4_DEPTH(0x5E, "Effect 4 Depth"),
    /** Effect 5 depth (MIDI CC 95). */
    EFFECT_5_DEPTH(0x5F, "Effect 5 Depth"),
    /** A dimension which is not known. */
    UNKNOWN(-1, "Unknown");


    private final int    code;
    private final String name;


    /**
     * Constructor.
     *
     * @param code The code of the dimension in the file
     * @param name The name of the dimension
     */
    GigDimension (final int code, final String name)
    {
        this.code = code;
        this.name = name;
    }


    /**
     * Get the code of the dimension in the file.
     *
     * @return The code
     */
    public int getCode ()
    {
        return this.code;
    }


    /**
     * Get the name of the dimension.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the dimension for the given code.
     *
     * @param code The code of the dimension in the file
     * @return The dimension, UNKNOWN if the code is not known
     */
    public static GigDimension fromCode (final int code)
    {
        for (final GigDimension dimension: values ())
            if (dimension.code == code)
                return dimension;
        return UNKNOWN;
    }
}
