// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;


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

    /** The number of frames which the device does not play at the end of a wave. */
    public static final int     END_GUARD                  = 4;

    /**
     * The size of the first part of the parameter block, which contains all parameters but the
     * controllers and outputs.
     */
    static final int            MAIN_PARAMETERS_SIZE       = 188;

    /** The offset of the parameter block. */
    private static final int    BLOCK                      = 0xA8;
    private static final int    OFFSET_SHORT_NAME          = 0x6C;
    private static final int    OFFSET_WAVE_LEFT           = 0x78;
    private static final int    OFFSET_WAVE_RIGHT          = 0x88;

    // Offsets in the parameter block
    private static final int    P_LINKS                    = 27;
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
    private static final int    P_END                      = 72;
    private static final int    P_LOOP_START               = 80;
    private static final int    P_LOOP_LENGTH              = 88;
    private static final int    P_FILTER_TYPE              = 97;
    private static final int    P_CUTOFF                   = 98;
    private static final int    P_RESONANCE                = 99;
    private static final int    P_LEVEL                    = 110;
    private static final int    P_PAN                      = 111;
    private static final int    P_VELOCITY_HIGH            = 114;
    private static final int    P_VELOCITY_LOW             = 115;
    private static final int    P_VELOCITY_SENSITIVITY     = 120;
    private static final int    P_ALTERNATE_GROUP          = 121;
    private static final int    P_FEG                      = 126;
    private static final int    P_PEG                      = 137;
    private static final int    P_PEG_RANGE                = 147;
    private static final int    P_AEG_ATTACK               = 148;
    private static final int    P_AEG_DECAY                = 149;
    private static final int    P_AEG_RELEASE              = 150;
    private static final int    P_AEG_SUSTAIN              = 153;
    private static final int    P_LFO_WAVE                 = 158;
    private static final int    P_LFO_SPEED                = 159;
    private static final int    P_LFO_DELAY                = 160;
    private static final int    P_LFO_FLAGS                = 161;
    private static final int    P_LFO_CUTOFF_DEPTH         = 162;
    private static final int    P_LFO_PITCH_DEPTH          = 163;
    private static final int    P_LFO_AMPLITUDE_DEPTH      = 164;
    private static final int    P_FILTER_GAIN              = 169;
    private static final int    P_END_2                    = 180;
    private static final int    P_OUTPUT_1                 = 214;
    private static final int    P_LOOP_END                 = 184;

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
            throw new IOException ("Not an A-series sample file.");
        return new ASeriesSample (data);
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
     */
    public void setUsed ()
    {
        this.set (P_LINKS, 1);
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
     * Get the end of the playback.
     *
     * @return The end frame (exclusive)
     */
    public int getEnd ()
    {
        return ASeriesFile.readInt32 (this.data, BLOCK + P_END);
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
        this.set (P_LOOP_MODE, loopMode);
        for (int i = 0; i < 2; i++)
        {
            ASeriesFile.writeInt32 (this.data, BLOCK + P_START + 4 * i, start);
            ASeriesFile.writeInt32 (this.data, BLOCK + P_END + 4 * i, end);
            ASeriesFile.writeInt32 (this.data, BLOCK + P_LOOP_START + 4 * i, loopStart);
            ASeriesFile.writeInt32 (this.data, BLOCK + P_LOOP_LENGTH + 4 * i, loopEnd - loopStart);
        }
        ASeriesFile.writeInt32 (this.data, BLOCK + P_END_2, end);
        ASeriesFile.writeInt32 (this.data, BLOCK + P_LOOP_END, loopEnd);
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
