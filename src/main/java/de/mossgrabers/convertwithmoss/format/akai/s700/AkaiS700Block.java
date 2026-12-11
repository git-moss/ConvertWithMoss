// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s700;

import java.nio.charset.StandardCharsets;


/**
 * The block which the Akai S700 and X7000 save on a QuickDisk side: one sample with its parameters
 * and its key range in each of the 32 programs, followed by the 12 bit audio. The parameters are
 * laid out as in the sample parameter message of the S700 (Akai's "MIDI system exclusive data
 * format for S700"), a byte for each value and a little-endian word for each address.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS700Block
{
    /** The length of the block including its sync bytes and its CRC. */
    public static final int     BLOCK_LENGTH         = 0xC0C4;
    /** The number of programs of the sampler. */
    public static final int     NUM_PROGRAMS         = 32;
    /** The number of samples the memory of the sampler holds. */
    public static final int     MAX_SAMPLES          = 32752;

    /** Scan mode: plays the sample once. */
    public static final int     SCAN_ONE_SHOT        = 1;
    /** Scan mode: loops from the loop point to the end. */
    public static final int     SCAN_LOOPING         = 2;
    /** Scan mode: loops alternating forwards and backwards. */
    public static final int     SCAN_ALTERNATING     = 4;
    /** Scan mode: plays to the end regardless of the key. */
    public static final int     SCAN_DRUM            = 9;

    private static final String FORMAT_TEXT          = "S700 FORMAT 0.00";
    private static final int    FORMAT_TEXT_OFFSET   = 0x08;
    private static final int    PROGRAMS_OFFSET      = 0x28;
    private static final int    PARAMS_OFFSET        = 0xA8;
    private static final int    AUDIO_OFFSET         = 0xC2;
    private static final int    HIGH_BYTES_OFFSET    = AUDIO_OFFSET + 0x4000;
    private static final int    NUM_DISK_SAMPLES     = 0x8000;

    private final int []        programLowKeys       = new int [NUM_PROGRAMS];
    private final int []        programHighKeys      = new int [NUM_PROGRAMS];
    private final int []        programTransposes    = new int [NUM_PROGRAMS];
    private final boolean []    programConstantPitch = new boolean [NUM_PROGRAMS];
    private final int           scanMode;
    private final int           start;
    private final int           end;
    private final int           loop;
    private final int           lfoSpeed;
    private final int           lfoDepth;
    private final int           lfoDelay;
    private final int           filter;
    private final int           release;
    private final int           loudness;
    private final int           fineTune;
    private final int           recordPitch;
    private final int           bandwidth;
    private final boolean       isReversed;
    private final int           velocityToFilter;
    private final int           velocityToLoudness;
    private final int           velocityToRelease;
    private final short []      samples;


    /**
     * Test if a block is a block of the S700.
     *
     * @param block The block starting with its sync bytes
     * @return True if it is one
     */
    public static boolean isS700Block (final byte [] block)
    {
        if (block.length < BLOCK_LENGTH)
            return false;
        final String text = new String (block, FORMAT_TEXT_OFFSET, FORMAT_TEXT.length (), StandardCharsets.US_ASCII);
        return FORMAT_TEXT.equals (text);
    }


    /**
     * Test if the block carries the text of the S700 at the position of its format text, even if it
     * is damaged or shorter.
     *
     * @param block The block starting with its sync bytes
     * @return True if it does
     */
    public static boolean hasS700Text (final byte [] block)
    {
        return block.length >= FORMAT_TEXT_OFFSET + 4 && block[FORMAT_TEXT_OFFSET] == 'S' && block[FORMAT_TEXT_OFFSET + 1] == '7' && block[FORMAT_TEXT_OFFSET + 2] == '0' && block[FORMAT_TEXT_OFFSET + 3] == '0';
    }


    /**
     * Constructor.
     *
     * @param block The block starting with its sync bytes, at least BLOCK_LENGTH long
     */
    public AkaiS700Block (final byte [] block)
    {
        for (int program = 0; program < NUM_PROGRAMS; program++)
        {
            final int offset = PROGRAMS_OFFSET + program * 4;
            this.programLowKeys[program] = block[offset] & 0xFF;
            this.programHighKeys[program] = block[offset + 1] & 0xFF;
            final int transpose = block[offset + 2] & 0xFF;
            // 7 bit signed value, the top bit plays the sample at a constant pitch
            this.programTransposes[program] = (transpose & 0x40) == 0 ? transpose & 0x7F : (transpose & 0x7F) - 0x80;
            this.programConstantPitch[program] = (transpose & 0x80) != 0;
        }

        this.scanMode = block[PARAMS_OFFSET] & 0xFF;
        this.start = readWord (block, PARAMS_OFFSET + 1);
        // The word at offset 3 is END - START - 1, which the sampler keeps for itself
        this.end = readWord (block, PARAMS_OFFSET + 5);
        this.loop = readWord (block, PARAMS_OFFSET + 7);
        // The word at offset 9 is END - LOOP - 1, which the sampler keeps for itself
        this.lfoSpeed = block[PARAMS_OFFSET + 11] & 0xFF;
        this.lfoDepth = block[PARAMS_OFFSET + 12] & 0xFF;
        this.lfoDelay = block[PARAMS_OFFSET + 13] & 0xFF;
        this.filter = block[PARAMS_OFFSET + 14] & 0xFF;
        this.release = block[PARAMS_OFFSET + 15] & 0xFF;
        this.loudness = block[PARAMS_OFFSET + 16] & 0xFF;
        this.fineTune = block[PARAMS_OFFSET + 17];
        this.recordPitch = block[PARAMS_OFFSET + 18] & 0xFF;
        this.bandwidth = block[PARAMS_OFFSET + 19] & 0xFF;
        this.isReversed = block[PARAMS_OFFSET + 20] != 0;
        this.velocityToFilter = block[PARAMS_OFFSET + 21] & 0xFF;
        this.velocityToLoudness = block[PARAMS_OFFSET + 22] & 0xFF;
        this.velocityToRelease = block[PARAMS_OFFSET + 23] & 0xFF;

        // The low nibbles of two samples share a byte (the even one in the low nibble), followed
        // by the high 8 bits of all samples. The values are 12 bit offset binary (0x800 is 0)
        this.samples = new short [NUM_DISK_SAMPLES];
        for (int i = 0; i < NUM_DISK_SAMPLES; i++)
        {
            final int nibbles = block[AUDIO_OFFSET + (i >> 1)] & 0xFF;
            final int low = (i & 1) == 0 ? nibbles & 0x0F : nibbles >> 4;
            final int value = ((block[HIGH_BYTES_OFFSET + i] & 0xFF) << 4 | low) - 0x800;
            this.samples[i] = (short) value;
        }
    }


    /**
     * Test if the sample plays in the given program.
     *
     * @param program The index of the program, 0-31
     * @return True if it does
     */
    public boolean isInProgram (final int program)
    {
        return this.programLowKeys[program] <= this.programHighKeys[program];
    }


    /**
     * Get the lowest key of the sample in a program.
     *
     * @param program The index of the program, 0-31
     * @return The MIDI note
     */
    public int getLowKey (final int program)
    {
        return this.programLowKeys[program];
    }


    /**
     * Get the highest key of the sample in a program.
     *
     * @param program The index of the program, 0-31
     * @return The MIDI note
     */
    public int getHighKey (final int program)
    {
        return this.programHighKeys[program];
    }


    /**
     * Get the transposition of the sample in a program.
     *
     * @param program The index of the program, 0-31
     * @return The transposition in semi-tones, -60 to 60
     */
    public int getTranspose (final int program)
    {
        return this.programTransposes[program];
    }


    /**
     * Test if the sample plays at a constant pitch in a program.
     *
     * @param program The index of the program, 0-31
     * @return True if the pitch does not follow the keys
     */
    public boolean isConstantPitch (final int program)
    {
        return this.programConstantPitch[program];
    }


    /**
     * Get the scan mode.
     *
     * @return One of the SCAN_* constants
     */
    public int getScanMode ()
    {
        return this.scanMode;
    }


    /**
     * Get the start of the sample.
     *
     * @return The start in samples
     */
    public int getStart ()
    {
        return this.start;
    }


    /**
     * Get the end of the sample, which is also the end of the loop.
     *
     * @return The position after the last sample which is played
     */
    public int getEnd ()
    {
        return this.end;
    }


    /**
     * Get the start of the loop, which runs to the end.
     *
     * @return The loop point in samples
     */
    public int getLoop ()
    {
        return this.loop;
    }


    /**
     * Get the speed of the LFO.
     *
     * @return The speed, 0-99, 0 is off
     */
    public int getLfoSpeed ()
    {
        return this.lfoSpeed;
    }


    /**
     * Get the depth of the LFO.
     *
     * @return The depth, 0-99
     */
    public int getLfoDepth ()
    {
        return this.lfoDepth;
    }


    /**
     * Get the delay of the LFO.
     *
     * @return The delay, 0-99
     */
    public int getLfoDelay ()
    {
        return this.lfoDelay;
    }


    /**
     * Get the cutoff of the filter.
     *
     * @return The cutoff, 0-99
     */
    public int getFilter ()
    {
        return this.filter;
    }


    /**
     * Get the release time.
     *
     * @return The release, 0-99
     */
    public int getRelease ()
    {
        return this.release;
    }


    /**
     * Get the loudness.
     *
     * @return The loudness, 0-99
     */
    public int getLoudness ()
    {
        return this.loudness;
    }


    /**
     * Get the fine tuning.
     *
     * @return The fine tuning in 1/16 semi-tones, -16 to 16
     */
    public int getFineTune ()
    {
        return this.fineTune;
    }


    /**
     * Get the nominal recording pitch, which is the key at which the sample plays at its own pitch.
     *
     * @return The MIDI note
     */
    public int getRecordPitch ()
    {
        return this.recordPitch;
    }


    /**
     * Get the sample rate from the recording bandwidth code. The rates are a semi-tone apart, code
     * 76 is the highest rate of 39555 Hz.
     *
     * @return The sample rate in Hz
     */
    public int getSampleRate ()
    {
        return (int) Math.round (26400.0 * Math.pow (2, (this.bandwidth - 69) / 12.0));
    }


    /**
     * Test if the sample is reversed. The audio is stored as it plays, so this is only shown by the
     * sampler.
     *
     * @return True if reversed
     */
    public boolean isReversed ()
    {
        return this.isReversed;
    }


    /**
     * Get the velocity modulation of the filter cutoff.
     *
     * @return The amount, 0-99
     */
    public int getVelocityToFilter ()
    {
        return this.velocityToFilter;
    }


    /**
     * Get the velocity modulation of the loudness.
     *
     * @return The amount, 0-99
     */
    public int getVelocityToLoudness ()
    {
        return this.velocityToLoudness;
    }


    /**
     * Get the modulation of the release time by the note-off velocity.
     *
     * @return The amount, 0-99
     */
    public int getVelocityToRelease ()
    {
        return this.velocityToRelease;
    }


    /**
     * Get the audio of the whole memory.
     *
     * @return The 12 bit samples, -2048 to 2047
     */
    public short [] getSamples ()
    {
        return this.samples;
    }


    /**
     * Read a 16 bit little-endian value.
     *
     * @param data The data
     * @param offset The position of the value
     * @return The value
     */
    private static int readWord (final byte [] data, final int offset)
    {
        return data[offset] & 0xFF | (data[offset + 1] & 0xFF) << 8;
    }
}
