// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s700;

/**
 * The block which the Akai S612 saves on a QuickDisk side with its MD280 drive: 32 bytes of
 * settings followed by the whole sample memory. The S700 and X7000 load these disks as well.
 * <p>
 * The settings are the 32 parameter bytes which the S612 also sends in its SysEx dump (there as 64
 * bytes of 7 bit pairs), as the S612 and X7000 editors for the Atari ST access them. Words are
 * little-endian. The start, loop and end are addresses of the sample memory, which starts at 0x8200
 * and ends at 0x10000; the editors limit the end to 0xFF00.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS612Block
{
    /** The length of the block including its sync bytes and its CRC. */
    public static final int  BLOCK_LENGTH       = 0xFC2A;
    /**
     * The sample rate. The S612 runs from 1 MHz / 32, its factory library plays in tune at this
     * rate (at the often quoted 32 kHz it plays 0.4 semi-tones sharp).
     */
    public static final int  SAMPLE_RATE        = 31250;

    /** Replay mode: loops alternating forwards and backwards between the loop and the end. */
    public static final int  MODE_ALTERNATE     = 1;
    /** Replay mode: plays the sample once. */
    public static final int  MODE_ONE_SHOT      = 2;
    /** Replay mode: loops from the loop point to the end. */
    public static final int  MODE_LOOPING       = 3;

    private static final int SETTINGS_OFFSET    = 0x08;
    private static final int AUDIO_OFFSET       = 0x28;
    private static final int NUM_SAMPLES        = 0x7E00;
    /** The address of the first sample of the memory. */
    private static final int MEMORY_START       = 0x8200;
    /** Below this level (12 bit) the end of the memory is considered to be silence. */
    private static final int SILENCE_LEVEL      = 16;

    private static final int PARAM_LOOP         = 0;
    private static final int PARAM_REPLAY_MODE  = 4;
    private static final int PARAM_START        = 10;
    private static final int PARAM_SAMPLE_LEVEL = 15;
    private static final int PARAM_LFO_RATE     = 16;
    private static final int PARAM_LFO_DEPTH    = 17;
    private static final int PARAM_LFO_DELAY    = 18;
    private static final int PARAM_FILTER       = 20;
    private static final int PARAM_DECAY        = 21;
    private static final int PARAM_FINE_TUNE    = 22;
    private static final int PARAM_TRANSPOSE    = 23;
    private static final int PARAM_END          = 24;

    private final byte []    settings           = new byte [32];
    private final short []   samples;


    /**
     * Constructor.
     *
     * @param block The block starting with its sync bytes, at least BLOCK_LENGTH long
     */
    public AkaiS612Block (final byte [] block)
    {
        System.arraycopy (block, SETTINGS_OFFSET, this.settings, 0, this.settings.length);

        // 16 bit little-endian words with the 12 bit offset binary value in the top 12 bits
        this.samples = new short [NUM_SAMPLES];
        for (int i = 0; i < NUM_SAMPLES; i++)
        {
            final int word = block[AUDIO_OFFSET + 2 * i] & 0xFF | (block[AUDIO_OFFSET + 2 * i + 1] & 0xFF) << 8;
            this.samples[i] = (short) ((word >> 4) - 0x800);
        }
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
     * Get the replay mode.
     *
     * @return One of the MODE_* constants
     */
    public int getReplayMode ()
    {
        return this.settings[PARAM_REPLAY_MODE] & 0xFF;
    }


    /**
     * Get the start of the sample.
     *
     * @return The start in samples from the start of the memory
     */
    public int getStart ()
    {
        return this.readAddress (PARAM_START);
    }


    /**
     * Get the loop point. The loop runs from here to the end. A loop point behind the end plays the
     * sample once.
     *
     * @return The loop point in samples from the start of the memory
     */
    public int getLoop ()
    {
        return this.readAddress (PARAM_LOOP);
    }


    /**
     * Get the end of the sample.
     *
     * @return The position after the last sample which is played
     */
    public int getEnd ()
    {
        return this.readAddress (PARAM_END);
    }


    /**
     * Get the fine tuning. The steps are not documented; measured on the factory library one step
     * is about 10 cents, sounds which were recorded sharp use negative values.
     *
     * @return The fine tuning, -16 to 16
     */
    public int getFineTune ()
    {
        return this.settings[PARAM_FINE_TUNE];
    }


    /**
     * Get the key transposition.
     *
     * @return The transposition in semi-tones, -24 to 36
     */
    public int getTranspose ()
    {
        return this.settings[PARAM_TRANSPOSE];
    }


    /**
     * Get the sample level (only used by later versions of the S612).
     *
     * @return The level, -8 to 7
     */
    public int getSampleLevel ()
    {
        return this.settings[PARAM_SAMPLE_LEVEL];
    }


    /**
     * Get the cutoff of the filter. Its frequencies are not known.
     *
     * @return The value, 0 (open) to 63 (closed)
     */
    public int getFilter ()
    {
        return this.settings[PARAM_FILTER] & 0xFF;
    }


    /**
     * Get the decay time after the key is released. Its times are not known.
     *
     * @return The value, 0 to 254
     */
    public int getDecay ()
    {
        return this.settings[PARAM_DECAY] & 0xFF;
    }


    /**
     * Get the rate of the LFO.
     *
     * @return The value, 4 (slowest) to 19 (the front panel knob plus 4)
     */
    public int getLfoRate ()
    {
        return this.settings[PARAM_LFO_RATE] & 0xFF;
    }


    /**
     * Get the depth of the LFO. Its depths are not known.
     *
     * @return The value, 0 to 254
     */
    public int getLfoDepth ()
    {
        return this.settings[PARAM_LFO_DEPTH] & 0xFF;
    }


    /**
     * Get the delay of the LFO. Its times are not known.
     *
     * @return The value, 1020 (no delay) to 4 (longest delay)
     */
    public int getLfoDelay ()
    {
        return this.settings[PARAM_LFO_DELAY] & 0xFF | (this.settings[PARAM_LFO_DELAY + 1] & 0xFF) << 8;
    }


    /**
     * Get the length of the recording up to the last sample which is not silent. Used if the end
     * point is not valid, since the memory behind the recording holds the idle level of the
     * recorder.
     *
     * @return The number of samples up to the last one which is not silent
     */
    public int getRecordingLength ()
    {
        int length = NUM_SAMPLES;
        while (length > 1 && Math.abs (this.samples[length - 1]) < SILENCE_LEVEL)
            length--;
        return length;
    }


    /**
     * Read an address and convert it into a position in the memory.
     *
     * @param param The index of the parameter which holds the address
     * @return The position in samples from the start of the memory, may be outside of the memory
     */
    private int readAddress (final int param)
    {
        final int address = this.settings[param] & 0xFF | (this.settings[param + 1] & 0xFF) << 8;
        return address - MEMORY_START;
    }
}
