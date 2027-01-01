// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;
import java.util.Arrays;


/**
 * A sample file (kind SBNK) of the Yamaha A-series: the parameters which play one wave (mono) or 2
 * waves (stereo). The file consists of a 56 byte file header, the 56 byte object header (name, the
 * names of the waves) and the 224 byte sample parameter block at 0xA8, which is the same block as
 * in the sample bulk dump of the MIDI data format. Parameters of the left and right wave are stored
 * twice.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesSample
{
    /** No loop: play to the end. */
    public static final int     LOOP_MODE_NONE             = 0;
    /** Loop forever. */
    public static final int     LOOP_MODE_LOOP             = 1;
    /** Loop while the key is pressed, then play to the end. */
    public static final int     LOOP_MODE_LOOP_THEN_END    = 2;
    /** Play backwards. */
    public static final int     LOOP_MODE_REVERSE          = 3;
    /** One-shot. */
    public static final int     LOOP_MODE_ONE_SHOT         = 4;
    /** Reverse one-shot. */
    public static final int     LOOP_MODE_REVERSE_ONE_SHOT = 5;

    /** The output 1 value which sends the sample to the stereo output. */
    public static final int     OUTPUT_STEREO              = 1;
    /** The output 1 value which sends the sample to effect 1. */
    public static final int     OUTPUT_EFFECT_1            = 2;

    /** No filter. */
    public static final int     FILTER_BYPASS              = 0;
    /** Low pass with 12dB per octave ('LowPass1'). */
    public static final int     FILTER_LOW_PASS_12         = 1;
    /** Low pass with 24dB per octave ('LowPass2'). */
    public static final int     FILTER_LOW_PASS_24         = 2;
    /** High pass with 12dB per octave ('HiPass1'). */
    public static final int     FILTER_HIGH_PASS_12        = 3;
    /** High pass with 24dB per octave ('HiPass2'). */
    public static final int     FILTER_HIGH_PASS_24        = 4;
    /** Band pass. */
    public static final int     FILTER_BAND_PASS           = 5;
    /** Band rejection ('BandElim'). */
    public static final int     FILTER_BAND_REJECTION      = 6;
    /** Low pass with 18dB per octave ('LowPass3'). */
    public static final int     FILTER_LOW_PASS_18         = 7;

    /** The panning which plays each note at a random position. */
    public static final int     PAN_RANDOM                 = -64;

    /** The function of a controller which changes the pitch depth of the LFO. */
    public static final int     FUNCTION_LFO_PITCH         = 1;
    /** The function of a controller which changes the amplitude depth of the LFO. */
    public static final int     FUNCTION_LFO_AMPLITUDE     = 2;
    /** The function of a controller which changes the cutoff depth of the LFO. */
    public static final int     FUNCTION_LFO_CUTOFF        = 3;
    /** The function of a controller which changes the cutoff. */
    public static final int     FUNCTION_CUTOFF            = 4;

    /** The portamento is switched off. */
    public static final int     PORTAMENTO_OFF             = 0;
    /** The portamento uses the settings of the program. */
    public static final int     PORTAMENTO_PROGRAM         = 1;
    /** Legato notes glide with a constant speed. */
    public static final int     PORTAMENTO_RATE_FINGERED   = 2;
    /** Legato notes glide with a constant time. */
    public static final int     PORTAMENTO_TIME_FINGERED   = 4;

    /** The amplitude rises with the attack rate. */
    public static final int     ATTACK_MODE_RATE           = 0;
    /** The full level is played immediately and held for the time of the attack. */
    public static final int     ATTACK_MODE_HOLD           = 1;
    /** There is no attack, the decay starts immediately. */
    public static final int     ATTACK_MODE_NONE           = 2;

    /** The number of frames which the device does not play at the end of a wave. */
    public static final int     END_GUARD                  = 4;

    /**
     * The size of the first part of the parameter block, which contains all parameters but the
     * controllers and outputs.
     */
    static final int            MAIN_PARAMETERS_SIZE       = 188;

    /** The offset of the parameter block. */
    private static final int    BLOCK                      = 0xA8;
    /** The size of the parameter block, the one of the A3000 only has the main parameters. */
    static final int            BLOCK_SIZE                 = 224;
    private static final int    OFFSET_SHORT_NAME          = 0x6C;
    private static final int    OFFSET_WAVE_LEFT           = 0x78;
    private static final int    OFFSET_WAVE_RIGHT          = 0x88;

    // Offsets in the parameter block
    private static final int    P_LINKS                    = 24;
    private static final int    P_MONO                     = 40;
    private static final int    P_FLAGS                    = 41;
    private static final int    P_BEND_RANGE               = 44;
    private static final int    P_COARSE                   = 45;
    private static final int    P_KEY                      = 46;
    private static final int    P_RATE                     = 48;
    private static final int    P_FINE                     = 52;
    private static final int    P_PITCH                    = 54;
    private static final int    P_KEY_HIGH                 = 58;
    private static final int    P_KEY_LOW                  = 59;
    private static final int    P_LOOP_MODE                = 61;
    private static final int    P_START                    = 64;
    private static final int    P_LENGTH                   = 72;
    private static final int    P_LOOP_START               = 80;
    private static final int    P_LOOP_LENGTH              = 88;
    private static final int    P_FILTER_TYPE              = 97;
    private static final int    P_CUTOFF                   = 98;
    private static final int    P_RESONANCE                = 99;
    private static final int    P_FILTER_SCALING           = 100;
    private static final int    P_VELOCITY_TO_CUTOFF       = 104;
    private static final int    P_LEVEL                    = 110;
    private static final int    P_PAN                      = 111;
    private static final int    P_VELOCITY_HIGH            = 114;
    private static final int    P_VELOCITY_LOW             = 115;
    private static final int    P_LEVEL_SCALING            = 116;
    private static final int    P_VELOCITY_SENSITIVITY     = 120;
    private static final int    P_ALTERNATE_GROUP          = 121;
    private static final int    P_FEG                      = 126;
    private static final int    P_FEG_SCALING              = 133;
    private static final int    P_PEG                      = 137;
    private static final int    P_PEG_SCALING              = 144;
    private static final int    P_PEG_RANGE                = 147;
    private static final int    P_AEG_ATTACK               = 148;
    private static final int    P_AEG_DECAY                = 149;
    private static final int    P_AEG_RELEASE              = 150;
    private static final int    P_AEG_SUSTAIN              = 153;
    private static final int    P_AEG_MODE                 = 155;
    private static final int    P_AEG_SCALING              = 156;
    private static final int    P_LFO_WAVE                 = 158;
    private static final int    P_LFO_SPEED                = 159;
    private static final int    P_LFO_DELAY                = 160;
    private static final int    P_LFO_FLAGS                = 161;
    private static final int    P_LFO_CUTOFF_DEPTH         = 162;
    private static final int    P_LFO_PITCH_DEPTH          = 163;
    private static final int    P_LFO_AMPLITUDE_DEPTH      = 164;
    private static final int    P_FILTER_GAIN              = 169;
    private static final int    P_END                      = 180;
    private static final int    P_CONTROLLERS              = 188;
    private static final int    P_VELOCITY_FADE_HIGH       = 212;
    private static final int    P_VELOCITY_FADE_LOW        = 213;
    private static final int    P_OUTPUT_1                 = 214;
    private static final int    P_LOOP_END                 = 184;
    private static final int    P_PORTAMENTO               = 218;

    private static final int    NUM_CONTROLLERS            = 6;
    private static final int    CONTROLLER_SIZE            = 4;
    /** The number of the modulation wheel as the device of a controller. */
    private static final int    DEVICE_MOD_WHEEL           = 1;
    /** The type of a controller which changes the value up and down from the center. */
    private static final int    TYPE_BIPOLAR               = 1;
    /** The controllers which are used for writing, the first 4 have a default function. */
    private static final int [] FREE_CONTROLLERS           =
    {
        4,
        5,
        3,
        2
    };

    /** The value of the key high field which means 'the original key'. */
    private static final int    KEY_HIGH_ORIGINAL          = 128;

    /** The parameters of a sample which the device saved after importing a stereo WAV file. */
    private static final String TEMPLATE                   = "465346534445563353504c5853424e4b0000000000000004000001340000015800000000000000000000000000000000" + "100c53544552454f2020202020202020202000b8000af67a015400000000000000000000000000000000000000000000" + "000000000000000000000000534d50580000000000000000534d5020303532383730202020202d4c534d502030353238" + "3730202020202d52000000000000000000000000000000004a04012047050120490b01e0480c01e00000000000000000" + "000000000000000000000000000000000000000002003c3c7d007d000000158415847f00300023280000000000000000" + "00003e7c00003e7c000000000000000000003e7c00003e7c00007f04007f0000000000003f00640000007f00007f7f7f" + "00001a400a007f7f7f00000000000000007f7f7f000000000000000c7f7f7e087f7f0000000001270001000000017f00" + "7f00c1e01e3a20003e20e1c600003e7c00003e7c4a04012047050120490b01e0480c01e000000000000000000000017f" + "007f005a5a000000";

    private final byte []       data;


    /**
     * Constructor for a new sample with the default parameters.
     */
    public ASeriesSample ()
    {
        this (ASeriesFile.fromHex (TEMPLATE));
    }


    /**
     * Constructor.
     *
     * @param data The content of a sample file
     */
    private ASeriesSample (final byte [] data)
    {
        this.data = data;
    }


    /**
     * Read a sample file.
     *
     * @param data The content of the file
     * @return The sample
     * @throws IOException The file is not a sample file
     */
    public static ASeriesSample read (final byte [] data) throws IOException
    {
        if (!ASeriesFile.KIND_SAMPLE.equals (ASeriesFile.getKind (data)) || data.length < BLOCK + MAIN_PARAMETERS_SIZE)
            throw new IOException ("The data is damaged (not a valid A-series sample).");
        return new ASeriesSample (data.length < BLOCK + BLOCK_SIZE ? addExtension (data, BLOCK) : data);
    }


    /**
     * Add the parameters which the parameter block of the A3000 does not contain: its controllers
     * are stored at the start of the block and its velocity cross-fade can only be switched on,
     * which has a width of 5.
     *
     * @param data The data which ends with the main parameters
     * @param blockOffset The offset of the parameter block
     * @return The data with the complete parameter block
     */
    static byte [] addExtension (final byte [] data, final int blockOffset)
    {
        final byte [] result = Arrays.copyOf (data, blockOffset + BLOCK_SIZE);
        Arrays.fill (result, blockOffset + MAIN_PARAMETERS_SIZE, result.length, (byte) 0);
        System.arraycopy (data, blockOffset, result, blockOffset + P_CONTROLLERS, NUM_CONTROLLERS * CONTROLLER_SIZE);
        final byte width = (byte) ((data[blockOffset + P_FLAGS] & 8) == 0 ? 0 : 5);
        result[blockOffset + P_VELOCITY_FADE_HIGH] = width;
        result[blockOffset + P_VELOCITY_FADE_LOW] = width;
        return result;
    }


    /**
     * Get the content of the file.
     *
     * @return The content
     */
    public byte [] getData ()
    {
        return this.data;
    }


    /**
     * Replace a parameter by the one of another parameter block.
     *
     * @param source The data which contains the other parameter block
     * @param sourceBlock The offset of the other parameter block
     * @param offset The offset of the parameter in the block
     * @param length The number of bytes of the parameter
     * @param mask The bits which belong to the parameter
     */
    void replaceParameter (final byte [] source, final int sourceBlock, final int offset, final int length, final int mask)
    {
        for (int i = offset; i < offset + length; i++)
            this.set (i, this.get (i) & ~mask | source[sourceBlock + i] & mask);
    }


    /**
     * Get the name of the sample.
     *
     * @return The name
     */
    public String getName ()
    {
        return ASeriesFile.readName (this.data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH);
    }


    /**
     * Set the name of the sample.
     *
     * @param name The name
     */
    public void setName (final String name)
    {
        ASeriesFile.writeName (this.data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH, name);
    }


    /**
     * Get the name of the left (or mono) wave.
     *
     * @return The name
     */
    public String getLeftWaveName ()
    {
        return ASeriesFile.readName (this.data, OFFSET_WAVE_LEFT, ASeriesFile.NAME_LENGTH);
    }


    /**
     * Get the name of the right wave.
     *
     * @return The name, empty for a mono sample
     */
    public String getRightWaveName ()
    {
        return this.isMono () ? "" : ASeriesFile.readName (this.data, OFFSET_WAVE_RIGHT, ASeriesFile.NAME_LENGTH);
    }


    /**
     * Set the names of the waves.
     *
     * @param left The name of the left (or mono) wave
     * @param right The name of the right wave or null for a mono sample
     */
    public void setWaveNames (final String left, final String right)
    {
        ASeriesFile.writeName (this.data, OFFSET_WAVE_LEFT, ASeriesFile.NAME_LENGTH, left);
        if (right == null)
            for (int i = 0; i < ASeriesFile.NAME_LENGTH; i++)
                this.data[OFFSET_WAVE_RIGHT + i] = 0;
        else
            ASeriesFile.writeName (this.data, OFFSET_WAVE_RIGHT, ASeriesFile.NAME_LENGTH, right);

        // The device stores the first 3 characters of the wave name followed by 'X'
        for (int i = 0; i < 3; i++)
            this.data[OFFSET_SHORT_NAME + i] = this.data[OFFSET_WAVE_LEFT + i];
        this.data[OFFSET_SHORT_NAME + 3] = 'X';

        final int value = this.get (P_MONO);
        this.set (P_MONO, right == null ? value | 2 : value & ~2);
    }


    /**
     * Is this a mono sample?
     *
     * @return True if mono
     */
    public boolean isMono ()
    {
        return (this.get (P_MONO) & 2) != 0 || this.data[OFFSET_WAVE_RIGHT] == 0;
    }


    /**
     * Mark the sample as used by a program.
     *
     * @param programNumber The number of the program (1..128)
     */
    public void setProgramLink (final int programNumber)
    {
        Arrays.fill (this.data, BLOCK + P_LINKS, BLOCK + P_LINKS + 16, (byte) 0);
        if (programNumber < 1 || programNumber > ASeriesProgram.MAX_PROGRAMS)
            return;
        final int bit = programNumber - 1;
        ASeriesFile.writeInt32 (this.data, BLOCK + P_LINKS + bit / 32 * 4, 1 << bit % 32);
    }


    /**
     * Get the original key.
     *
     * @return The MIDI note
     */
    public int getOriginalKey ()
    {
        return this.get (P_KEY);
    }


    /**
     * Get the sample rate of the left (or mono) wave.
     *
     * @return The sample rate
     */
    public int getSampleRate ()
    {
        return ASeriesFile.readUnsigned16 (this.data, BLOCK + P_RATE);
    }


    /**
     * Get the coarse tuning.
     *
     * @return The coarse tuning in semi-tones
     */
    public int getCoarseTune ()
    {
        return this.getSigned (P_COARSE);
    }


    /**
     * Get the fine tuning.
     *
     * @return The fine tuning (-63..63)
     */
    public int getFineTune ()
    {
        return this.getSigned (P_FINE);
    }


    /**
     * Get the pitch word which the sound engine plays from.
     *
     * @param isRight True for the right wave
     * @return The pitch word, 1/1024 octaves; negative for low original keys
     */
    public int getPitchWord (final boolean isRight)
    {
        return (short) ASeriesFile.readUnsigned16 (this.data, BLOCK + P_PITCH + (isRight ? 2 : 0));
    }


    /**
     * Calculate the pitch word which the firmware stores for an original key, a sample rate and a
     * fine tuning: 1024 per octave, 1024 x (key - 1) / 12 for a sample of 44.1kHz, raised by an
     * octave for each halving of the sample rate (without the decimal places). A step of the fine
     * tuning lowers it by 1.024. The pitch word is signed, e.g. -210 for the key 0 and a sample
     * rate of 48kHz.
     *
     * @param key The original key
     * @param sampleRate The sample rate
     * @param fine The fine tuning
     * @return The pitch word
     */
    public static int calculatePitchWord (final int key, final int sampleRate, final int fine)
    {
        final long keyPart = Math.round (1024.0 * (key - 1) / 12.0);
        final long ratePart = (long) (1024.0 * Math.log (44100.0 / sampleRate) / Math.log (2));
        return Math.clamp (keyPart + ratePart - Math.round (fine * 1.024), Short.MIN_VALUE, Short.MAX_VALUE);
    }


    /**
     * Get the tuning which the fine tuning and the pitch word add to the original key. The device
     * plays the pitch word, therefore it is compared to the one of the original key without tuning.
     *
     * @return The tuning in semi-tones
     */
    public double getFineTuning ()
    {
        final int rate = this.getSampleRate ();
        final double fineTuning = this.getFineTune () * ASeriesLaws.CENTS_PER_FINE_STEP / 100.0;
        if (rate <= 0)
            return fineTuning;
        final int expected = calculatePitchWord (this.getOriginalKey (), rate, 0);
        final double tuning = (expected - this.getPitchWord (false)) * 12.0 / 1024.0;
        // Files which do not carry a matching pitch word (e.g. written by other tools) fall back
        // to the fine tuning
        return Math.abs (tuning) > 1.0 ? fineTuning : tuning;
    }


    /**
     * Set the pitch parameters: original key, sample rate and tuning.
     *
     * @param key The original key
     * @param sampleRate The sample rate
     * @param coarse The coarse tuning in semi-tones
     * @param fine The fine tuning (-63..63), one step is 1.2 cent
     */
    public void setPitch (final int key, final int sampleRate, final int coarse, final int fine)
    {
        this.set (P_KEY, key);
        this.set (P_KEY + 1, key);
        ASeriesFile.writeUnsigned16 (this.data, BLOCK + P_RATE, sampleRate);
        ASeriesFile.writeUnsigned16 (this.data, BLOCK + P_RATE + 2, sampleRate);
        this.set (P_COARSE, coarse);
        this.set (P_FINE, fine);
        this.set (P_FINE + 1, fine);
        final int pitchWord = calculatePitchWord (key, sampleRate, fine);
        ASeriesFile.writeUnsigned16 (this.data, BLOCK + P_PITCH, pitchWord);
        ASeriesFile.writeUnsigned16 (this.data, BLOCK + P_PITCH + 2, pitchWord);
    }


    /**
     * Does the sample play with a fixed pitch on all keys?
     *
     * @return True if fixed
     */
    public boolean isFixedPitch ()
    {
        return (this.get (P_FLAGS) & 0x10) != 0;
    }


    /**
     * Set whether the sample plays with a fixed pitch on all keys.
     *
     * @param isFixedPitch True if fixed
     */
    public void setFixedPitch (final boolean isFixedPitch)
    {
        final int value = this.get (P_FLAGS);
        this.set (P_FLAGS, isFixedPitch ? value | 0x10 : value & ~0x10);
    }


    /**
     * Get the lower end of the key range.
     *
     * @return The MIDI note
     */
    public int getKeyLow ()
    {
        final int value = this.getSigned (P_KEY_LOW);
        return value < 0 ? this.getOriginalKey () : value;
    }


    /**
     * Get the upper end of the key range.
     *
     * @return The MIDI note
     */
    public int getKeyHigh ()
    {
        final int value = this.get (P_KEY_HIGH);
        return value >= KEY_HIGH_ORIGINAL ? this.getOriginalKey () : value;
    }


    /**
     * Set the key range.
     *
     * @param low The lowest key
     * @param high The highest key
     */
    public void setKeyRange (final int low, final int high)
    {
        this.set (P_KEY_LOW, low);
        this.set (P_KEY_HIGH, high);
    }


    /**
     * Test if the sample fades out over the keys next to its key range.
     *
     * @return True if the key cross-fade is enabled
     */
    public boolean isKeyCrossfade ()
    {
        return (this.get (P_FLAGS) & 4) != 0;
    }


    /**
     * Enable the key cross-fade.
     */
    public void setKeyCrossfade ()
    {
        this.set (P_FLAGS, this.get (P_FLAGS) | 4);
    }


    /**
     * Get the width of the velocity cross-fade below the velocity range.
     *
     * @return The number of velocities over which the sample fades out
     */
    public int getVelocityCrossfadeLow ()
    {
        return this.get (P_VELOCITY_FADE_LOW);
    }


    /**
     * Get the width of the velocity cross-fade above the velocity range.
     *
     * @return The number of velocities over which the sample fades out
     */
    public int getVelocityCrossfadeHigh ()
    {
        return this.get (P_VELOCITY_FADE_HIGH);
    }


    /**
     * Set the widths of the velocity cross-fades.
     *
     * @param low The number of velocities below the velocity range
     * @param high The number of velocities above the velocity range
     */
    public void setVelocityCrossfade (final int low, final int high)
    {
        this.set (P_VELOCITY_FADE_LOW, low);
        this.set (P_VELOCITY_FADE_HIGH, high);
    }


    /**
     * Get the change of the cutoff by the velocity.
     *
     * @return The sensitivity -63..63, 0 for the random modes
     */
    public int getVelocityToCutoff ()
    {
        final int value = this.getSigned (P_VELOCITY_TO_CUTOFF);
        return value > 63 ? 0 : value;
    }


    /**
     * Set the change of the cutoff by the velocity.
     *
     * @param sensitivity The sensitivity -63..63
     */
    public void setVelocityToCutoff (final int sensitivity)
    {
        this.set (P_VELOCITY_TO_CUTOFF, sensitivity);
    }


    /**
     * Get the number of steps which the modulation wheel at its top adds to a parameter.
     *
     * @param function The function of the controller, one of the FUNCTION_* constants
     * @return The number of steps, 0 if the wheel does not control the parameter
     */
    public double getModWheelSteps (final int function)
    {
        double steps = 0;
        for (int i = 0; i < NUM_CONTROLLERS; i++)
        {
            final int offset = P_CONTROLLERS + i * CONTROLLER_SIZE;
            if (this.get (offset) == DEVICE_MOD_WHEEL && this.get (offset + 1) == function)
                // A bipolar controller does not change anything in the middle of the wheel
                steps += this.getSigned (offset + 3) * (this.get (offset + 2) == TYPE_BIPOLAR ? 63 : 127) / ASeriesLaws.CONTROL_PER_STEP;
        }
        return steps;
    }


    /**
     * Assign a parameter to the modulation wheel.
     *
     * @param function The function of the controller, one of the FUNCTION_* constants
     * @param steps The number of steps which the wheel adds at its top, nothing is assigned if this
     *            is less than the smallest range
     */
    public void setModWheelSteps (final int function, final double steps)
    {
        final int range = Math.clamp (Math.round (steps * ASeriesLaws.CONTROL_PER_STEP / 127.0), -63, 63);
        if (range == 0)
            return;
        for (final int controller: FREE_CONTROLLERS)
        {
            if (this.get (P_CONTROLLERS + controller * CONTROLLER_SIZE) == DEVICE_MOD_WHEEL)
                continue;
            // The device stores the controllers at the start of the block as well
            for (final int block: new int []
            {
                0,
                P_CONTROLLERS
            })
            {
                final int offset = block + controller * CONTROLLER_SIZE;
                this.set (offset, DEVICE_MOD_WHEEL);
                this.set (offset + 1, function);
                this.set (offset + 2, 0);
                this.set (offset + 3, range);
            }
            return;
        }
    }


    /**
     * Is the sample played monophonic? All monophonic samples of a program share one voice (each
     * layer has its own). It is always played legato, the envelopes do not start again as long as
     * another key is held.
     *
     * @return True if monophonic
     */
    public boolean isMonophonic ()
    {
        return (this.get (P_FLAGS) & 2) != 0;
    }


    /**
     * Set the sample to be played monophonic.
     */
    public void setMonophonic ()
    {
        this.set (P_FLAGS, this.get (P_FLAGS) | 2);
    }


    /**
     * Get the portamento.
     *
     * @return The type (one of the PORTAMENTO_* constants, 3 and 5 are the same as 2 and 4 but also
     *         glide if no other key is held), the rate and the time
     */
    public int [] getPortamento ()
    {
        return new int []
        {
            this.get (P_PORTAMENTO),
            this.get (P_PORTAMENTO + 1),
            this.get (P_PORTAMENTO + 2)
        };
    }


    /**
     * Set the portamento.
     *
     * @param time The time in seconds to glide by one octave
     */
    public void setPortamento (final double time)
    {
        final long rate = ASeriesLaws.timeToPortamentoRate (time);
        final boolean isRate = rate <= 127;
        this.set (P_PORTAMENTO, isRate ? PORTAMENTO_RATE_FINGERED : PORTAMENTO_TIME_FINGERED);
        if (isRate)
            this.set (P_PORTAMENTO + 1, (int) rate);
        else
            this.set (P_PORTAMENTO + 2, ASeriesLaws.timeToPortamentoValue (time));
    }


    /**
     * Get the attack mode of the amplitude envelope.
     *
     * @return The attack mode, one of the ATTACK_MODE_* constants
     */
    public int getAttackMode ()
    {
        return this.get (P_AEG_MODE);
    }


    /**
     * Set the attack mode of the amplitude envelope.
     *
     * @param attackMode The attack mode, one of the ATTACK_MODE_* constants
     */
    public void setAttackMode (final int attackMode)
    {
        this.set (P_AEG_MODE, attackMode);
    }


    /**
     * Get the scaling of the rates of the amplitude envelope.
     *
     * @return The key scaling (-7..7) and the velocity sensitivity (-63..63)
     */
    public int [] getAmplitudeEnvelopeScaling ()
    {
        return this.getEnvelopeScaling (P_AEG_SCALING);
    }


    /**
     * Set the velocity sensitivity of the attack rate of the amplitude envelope.
     *
     * @param sensitivity The velocity sensitivity (-63..63)
     */
    public void setAttackVelocitySensitivity (final int sensitivity)
    {
        this.set (P_AEG_SCALING + 1, sensitivity);
    }


    /**
     * Get the scaling of the rates of the filter envelope.
     *
     * @return The key scaling (-7..7) and the velocity sensitivity (-63..63)
     */
    public int [] getFilterEnvelopeScaling ()
    {
        return this.getEnvelopeScaling (P_FEG_SCALING);
    }


    /**
     * Get the scaling of the rates of the pitch envelope.
     *
     * @return The key scaling (-7..7) and the velocity sensitivity (-63..63)
     */
    public int [] getPitchEnvelopeScaling ()
    {
        return this.getEnvelopeScaling (P_PEG_SCALING);
    }


    private int [] getEnvelopeScaling (final int offset)
    {
        return new int []
        {
            this.getSigned (offset),
            this.getSigned (offset + 1)
        };
    }


    /**
     * Test if both waves of a stereo sample can be played as one stereo wave. This is not the case
     * if they have different pitches (e.g. for a chorus effect), ranges or loops.
     *
     * @return True if they are played in the same way, also true for a mono sample
     */
    public boolean areWavesInParallel ()
    {
        if (this.getRightWaveName ().isBlank ())
            return true;
        if (this.getPitchWord (false) != this.getPitchWord (true) || this.getStart () != this.getInt32 (P_START + 4) || this.getLength () != this.getInt32 (P_LENGTH + 4))
            return false;
        final int loopMode = this.getLoopMode ();
        final boolean isLooped = loopMode == LOOP_MODE_LOOP || loopMode == LOOP_MODE_LOOP_THEN_END;
        return !isLooped || this.getLoopStart () == this.getInt32 (P_LOOP_START + 4) && this.getLoopLength () == this.getInt32 (P_LOOP_LENGTH + 4);
    }


    /**
     * Create a mono sample which only plays one of the waves of a stereo sample.
     *
     * @param isRight True for the right wave, false for the left one
     * @return The mono sample with a copy of all parameters
     */
    public ASeriesSample createMono (final boolean isRight)
    {
        final ASeriesSample mono = new ASeriesSample (this.data.clone ());
        final String waveName = isRight ? this.getRightWaveName () : this.getLeftWaveName ();
        mono.setWaveNames (waveName, null);
        if (isRight)
        {
            for (final int offset: new int []
            {
                P_KEY,
                P_FINE
            })
                mono.set (offset, this.get (offset + 1));
            for (final int offset: new int []
            {
                P_RATE,
                P_PITCH
            })
                System.arraycopy (this.data, BLOCK + offset + 2, mono.data, BLOCK + offset, 2);
            for (final int offset: new int []
            {
                P_START,
                P_LENGTH,
                P_LOOP_START,
                P_LOOP_LENGTH
            })
                System.arraycopy (this.data, BLOCK + offset + 4, mono.data, BLOCK + offset, 4);
            ASeriesFile.writeInt32 (mono.data, BLOCK + P_END, mono.getStart () + mono.getLength ());
            ASeriesFile.writeInt32 (mono.data, BLOCK + P_LOOP_END, mono.getLoopStart () + mono.getLoopLength ());
        }
        return mono;
    }


    /**
     * Get the lower end of the velocity range.
     *
     * @return The velocity
     */
    public int getVelocityLow ()
    {
        return this.get (P_VELOCITY_LOW);
    }


    /**
     * Get the upper end of the velocity range.
     *
     * @return The velocity
     */
    public int getVelocityHigh ()
    {
        return this.get (P_VELOCITY_HIGH);
    }


    /**
     * Set the velocity range.
     *
     * @param low The lowest velocity
     * @param high The highest velocity
     */
    public void setVelocityRange (final int low, final int high)
    {
        this.set (P_VELOCITY_LOW, low);
        this.set (P_VELOCITY_HIGH, high);
    }


    /**
     * Get the loop mode.
     *
     * @return The loop mode, one of the LOOP_MODE_* constants
     */
    public int getLoopMode ()
    {
        return this.get (P_LOOP_MODE);
    }


    /**
     * Get the start of the playback.
     *
     * @return The start frame
     */
    public int getStart ()
    {
        return ASeriesFile.readInt32 (this.data, BLOCK + P_START);
    }


    /**
     * Get the length of the playback.
     *
     * @return The number of frames
     */
    public int getLength ()
    {
        return ASeriesFile.readInt32 (this.data, BLOCK + P_LENGTH);
    }


    /**
     * Get the end of the playback.
     *
     * @return The end frame (exclusive)
     */
    public int getEnd ()
    {
        return this.getStart () + this.getLength ();
    }


    /**
     * Get the start of the loop.
     *
     * @return The start frame
     */
    public int getLoopStart ()
    {
        return ASeriesFile.readInt32 (this.data, BLOCK + P_LOOP_START);
    }


    /**
     * Get the length of the loop.
     *
     * @return The number of frames
     */
    public int getLoopLength ()
    {
        return ASeriesFile.readInt32 (this.data, BLOCK + P_LOOP_LENGTH);
    }


    /**
     * Set the wave positions and the loop.
     *
     * @param loopMode The loop mode, one of the LOOP_MODE_* constants
     * @param start The start of the playback
     * @param end The end of the playback (exclusive)
     * @param loopStart The start of the loop
     * @param loopEnd The end of the loop (exclusive)
     */
    public void setPositions (final int loopMode, final int start, final int end, final int loopStart, final int loopEnd)
    {
        final int length = Math.max (0, end - start);
        final int loopLength = Math.max (0, loopEnd - loopStart);
        this.set (P_LOOP_MODE, loopMode);
        for (int i = 0; i < 2; i++)
        {
            ASeriesFile.writeInt32 (this.data, BLOCK + P_START + 4 * i, start);
            ASeriesFile.writeInt32 (this.data, BLOCK + P_LENGTH + 4 * i, length);
            ASeriesFile.writeInt32 (this.data, BLOCK + P_LOOP_START + 4 * i, loopStart);
            ASeriesFile.writeInt32 (this.data, BLOCK + P_LOOP_LENGTH + 4 * i, loopLength);
        }
        ASeriesFile.writeInt32 (this.data, BLOCK + P_END, start + length);
        ASeriesFile.writeInt32 (this.data, BLOCK + P_LOOP_END, loopStart + loopLength);
    }


    /**
     * Get the level.
     *
     * @return The level 0..127, the amplitude is (level / 127)^2
     */
    public int getLevel ()
    {
        return this.get (P_LEVEL);
    }


    /**
     * Set the level.
     *
     * @param level The level 0..127
     */
    public void setLevel (final int level)
    {
        this.set (P_LEVEL, level);
    }


    /**
     * Get the level scaling, which changes the level across the keyboard. The first level is played
     * up to the first breakpoint, the second level from the second breakpoint on and the level
     * moves from the first to the second one in between.
     *
     * @return The 2 breakpoints (MIDI notes) and the 2 levels (0..127, 127 does not change the
     *         level)
     */
    public int [] getLevelScaling ()
    {
        return new int []
        {
            this.get (P_LEVEL_SCALING),
            this.get (P_LEVEL_SCALING + 1),
            this.get (P_LEVEL_SCALING + 2),
            this.get (P_LEVEL_SCALING + 3)
        };
    }


    /**
     * Set the level scaling, see getLevelScaling.
     *
     * @param values The 2 breakpoints (MIDI notes) and the 2 levels (0..127)
     */
    public void setLevelScaling (final int... values)
    {
        for (int i = 0; i < 4; i++)
            this.set (P_LEVEL_SCALING + i, values[i]);
    }


    /**
     * Get the filter scaling, which changes the cutoff across the keyboard in the same way as the
     * level scaling changes the level.
     *
     * @return The 2 breakpoints (MIDI notes) and the 2 changes of the cutoff (-127..127)
     */
    public int [] getFilterScaling ()
    {
        return new int []
        {
            this.get (P_FILTER_SCALING),
            this.get (P_FILTER_SCALING + 1),
            this.getSigned (P_FILTER_SCALING + 2),
            this.getSigned (P_FILTER_SCALING + 3)
        };
    }


    /**
     * Set the filter scaling, see getFilterScaling.
     *
     * @param values The 2 breakpoints (MIDI notes) and the 2 changes of the cutoff (-127..127)
     */
    public void setFilterScaling (final int... values)
    {
        for (int i = 0; i < 4; i++)
            this.set (P_FILTER_SCALING + i, values[i]);
    }


    /**
     * Get the gain of the filter, which also works with FILTER_BYPASS.
     *
     * @return The gain -31..31
     */
    public int getFilterGain ()
    {
        return this.getSigned (P_FILTER_GAIN);
    }


    /**
     * Set the gain of the filter, which also works with FILTER_BYPASS.
     *
     * @param gain The gain -31..31
     */
    public void setFilterGain (final int gain)
    {
        this.set (P_FILTER_GAIN, gain);
    }


    /**
     * Get the panning.
     *
     * @return The panning -63..63 or PAN_RANDOM
     */
    public int getPan ()
    {
        return this.getSigned (P_PAN);
    }


    /**
     * Set the panning.
     *
     * @param pan The panning -63..63 or PAN_RANDOM
     */
    public void setPan (final int pan)
    {
        this.set (P_PAN, pan);
    }


    /**
     * Get the velocity sensitivity.
     *
     * @return The sensitivity -127..127
     */
    public int getVelocitySensitivity ()
    {
        return this.getSigned (P_VELOCITY_SENSITIVITY);
    }


    /**
     * Set the velocity sensitivity.
     *
     * @param sensitivity The sensitivity -127..127
     */
    public void setVelocitySensitivity (final int sensitivity)
    {
        this.set (P_VELOCITY_SENSITIVITY, sensitivity);
    }


    /**
     * Get the alternate group.
     *
     * @return The group 0 (off) .. 16
     */
    public int getAlternateGroup ()
    {
        return this.get (P_ALTERNATE_GROUP);
    }


    /**
     * Set the alternate group.
     *
     * @param group The group 0 (off) .. 16
     */
    public void setAlternateGroup (final int group)
    {
        this.set (P_ALTERNATE_GROUP, group);
    }


    /**
     * Get the pitch bend range.
     *
     * @return The range in semi-tones
     */
    public int getBendRange ()
    {
        return this.get (P_BEND_RANGE);
    }


    /**
     * Set the pitch bend range.
     *
     * @param range The range in semi-tones
     */
    public void setBendRange (final int range)
    {
        this.set (P_BEND_RANGE, range);
    }


    /**
     * Get the rates and the sustain level of the amplitude envelope.
     *
     * @return The attack, decay and release rate and the sustain level (0..127)
     */
    public int [] getAmplitudeEnvelope ()
    {
        return new int []
        {
            this.get (P_AEG_ATTACK),
            this.get (P_AEG_DECAY),
            this.get (P_AEG_RELEASE),
            this.get (P_AEG_SUSTAIN)
        };
    }


    /**
     * Set the rates and the sustain level of the amplitude envelope.
     *
     * @param attack The attack rate 0..127
     * @param decay The decay rate 0..127
     * @param sustain The sustain level 0..127
     * @param release The release rate 0..127
     */
    public void setAmplitudeEnvelope (final int attack, final int decay, final int sustain, final int release)
    {
        this.set (P_AEG_ATTACK, attack);
        this.set (P_AEG_DECAY, decay);
        this.set (P_AEG_SUSTAIN, sustain);
        this.set (P_AEG_RELEASE, release);
    }


    /**
     * Get the filter type.
     *
     * @return The filter type, one of the FILTER_* constants; 8 and above are peak and dip filters
     *         and combinations of 2 filters
     */
    public int getFilterType ()
    {
        return this.get (P_FILTER_TYPE);
    }


    /**
     * Get the filter cutoff.
     *
     * @return The cutoff 0..127
     */
    public int getCutoff ()
    {
        return this.get (P_CUTOFF);
    }


    /**
     * Get the filter resonance.
     *
     * @return The resonance 0..31, the width of a band pass or band rejection
     */
    public int getResonance ()
    {
        return this.get (P_RESONANCE);
    }


    /**
     * Set the filter.
     *
     * @param type The filter type, one of the FILTER_* constants
     * @param cutoff The cutoff 0..127
     * @param resonance The resonance 0..31, the width of a band pass or band rejection
     */
    public void setFilter (final int type, final int cutoff, final int resonance)
    {
        this.set (P_FILTER_TYPE, type);
        this.set (P_CUTOFF, cutoff);
        this.set (P_RESONANCE, resonance);
    }


    /**
     * Get the pitch envelope.
     *
     * @return The attack, decay and release rate (0..127), the initial, attack, sustain and release
     *         level (-127..127)
     */
    public int [] getPitchEnvelope ()
    {
        return this.getEnvelope (P_PEG);
    }


    /**
     * Set the pitch envelope.
     *
     * @param values The attack, decay and release rate (0..127), the initial, attack, sustain and
     *            release level (-127..127)
     */
    public void setPitchEnvelope (final int [] values)
    {
        this.setEnvelope (P_PEG, values);
    }


    /**
     * Get the range of the pitch envelope.
     *
     * @return The pitch in semi-tones at the level 127 (-63..63)
     */
    public int getPitchEnvelopeRange ()
    {
        return this.getSigned (P_PEG_RANGE);
    }


    /**
     * Set the range of the pitch envelope.
     *
     * @param range The pitch in semi-tones at the level 127 (-63..63)
     */
    public void setPitchEnvelopeRange (final int range)
    {
        this.set (P_PEG_RANGE, range);
    }


    /**
     * Get the filter envelope.
     *
     * @return The attack, decay and release rate (0..127), the initial, attack, sustain and release
     *         level (-127..127, in steps of the cutoff)
     */
    public int [] getFilterEnvelope ()
    {
        return this.getEnvelope (P_FEG);
    }


    /**
     * Set the filter envelope.
     *
     * @param values The attack, decay and release rate (0..127), the initial, attack, sustain and
     *            release level (-127..127, in steps of the cutoff)
     */
    public void setFilterEnvelope (final int [] values)
    {
        this.setEnvelope (P_FEG, values);
    }


    /**
     * Get the values of the pitch or filter envelope.
     *
     * @param offset The offset of the envelope in the parameter block
     * @return The attack, decay and release rate (0..127), the initial, attack, sustain and release
     *         level (-127..127)
     */
    private int [] getEnvelope (final int offset)
    {
        final int [] values = new int [7];
        for (int i = 0; i < 7; i++)
            values[i] = i < 3 ? this.get (offset + i) : this.getSigned (offset + i);
        return values;
    }


    /**
     * Set the values of the pitch or filter envelope.
     *
     * @param offset The offset of the envelope in the parameter block
     * @param values The attack, decay and release rate (0..127), the initial, attack, sustain and
     *            release level (-127..127)
     */
    private void setEnvelope (final int offset, final int [] values)
    {
        for (int i = 0; i < 7; i++)
            this.set (offset + i, values[i]);
    }


    /**
     * Get the settings of the LFO.
     *
     * @return The wave (0 = saw up, 1 = triangle, 2 = square, 3 = sample and hold), speed, delay,
     *         flags (bit 0: key sync, bit 1: invert the cutoff, bit 2: invert the pitch), the depth
     *         of the cutoff, pitch and amplitude modulation
     */
    public int [] getLfo ()
    {
        final int [] values = new int [7];
        for (int i = 0; i < 7; i++)
            values[i] = this.get (P_LFO_WAVE + i);
        return values;
    }


    /**
     * Set the settings of the LFO.
     *
     * @param values The wave (0 = saw up, 1 = triangle, 2 = square, 3 = sample and hold), speed,
     *            delay, flags (bit 0: key sync, bit 1: invert the cutoff, bit 2: invert the pitch),
     *            the depth of the cutoff, pitch and amplitude modulation
     */
    public void setLfo (final int [] values)
    {
        this.set (P_LFO_WAVE, values[0]);
        this.set (P_LFO_SPEED, values[1]);
        this.set (P_LFO_DELAY, values[2]);
        this.set (P_LFO_FLAGS, this.get (P_LFO_FLAGS) & ~7 | values[3] & 7);
        this.set (P_LFO_CUTOFF_DEPTH, values[4]);
        this.set (P_LFO_PITCH_DEPTH, values[5]);
        this.set (P_LFO_AMPLITUDE_DEPTH, values[6]);
    }


    /**
     * Set the destination of output 1.
     *
     * @param output 0 = off, 1 = stereo output, 2-4 = effect 1-3, 5-9 = assignable and digital
     *            outputs, 10-12 = effect 4-6
     */
    public void setOutput (final int output)
    {
        this.set (P_OUTPUT_1, output);
    }


    /**
     * Get a 32-bit integer of the parameter block.
     *
     * @param offset The offset in the parameter block
     * @return The value
     */
    private int getInt32 (final int offset)
    {
        return ASeriesFile.readInt32 (this.data, BLOCK + offset);
    }


    /**
     * Get an unsigned byte of the parameter block.
     *
     * @param offset The offset in the parameter block
     * @return The value 0..255
     */
    private int get (final int offset)
    {
        return this.data[BLOCK + offset] & 0xFF;
    }


    /**
     * Get a signed byte of the parameter block.
     *
     * @param offset The offset in the parameter block
     * @return The value -128..127
     */
    private int getSigned (final int offset)
    {
        return this.data[BLOCK + offset];
    }


    /**
     * Set a byte of the parameter block.
     *
     * @param offset The offset in the parameter block
     * @param value The value, only the lowest 8 bits are stored
     */
    private void set (final int offset, final int value)
    {
        this.data[BLOCK + offset] = (byte) value;
    }
}
