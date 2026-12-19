// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;


/**
 * A wave file (kind SMPL) of the Yamaha A-series: one channel of 16-bit audio. The 512 byte header
 * holds the name, the sample rate and a copy of the main parameters of the sample which was saved
 * with it; the audio follows as big-endian 16-bit values. A stereo sample plays 2 waves, which are
 * named like the sample with the endings '-L' and '-R' at the last 2 characters.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesWave
{
    /** The size of the header in front of the audio. */
    public static final int HEADER_SIZE        = 0x200;

    private static final int OFFSET_DATA_SIZE   = 0x1C;
    private static final int OFFSET_DATA_SIZE_2 = 0x20;
    private static final int OFFSET_RATE        = 0x28;
    private static final int OFFSET_RATE_2      = 0x7C;
    private static final int OFFSET_KEY         = 0x7E;
    private static final int OFFSET_FINE        = 0x7F;
    private static final int OFFSET_PITCH       = 0x80;
    private static final int OFFSET_LOOP_MODE   = 0x85;
    private static final int OFFSET_END         = 0x94;
    private static final int OFFSET_LOOP_START  = 0x98;
    private static final int OFFSET_LOOP_LENGTH = 0x9C;

    private String           name;
    private int              sampleRate;
    private byte []          audio;


    /**
     * Constructor.
     *
     * @param name The name of the wave (up to 16 characters)
     * @param sampleRate The sample rate
     * @param audio The audio as big-endian 16-bit values
     */
    public ASeriesWave (final String name, final int sampleRate, final byte [] audio)
    {
        this.name = name;
        this.sampleRate = sampleRate;
        this.audio = audio;
    }


    /**
     * Read a wave file.
     *
     * @param data The content of the file
     * @return The wave
     * @throws IOException The file is not a wave file
     */
    public static ASeriesWave read (final byte [] data) throws IOException
    {
        if (!ASeriesFile.KIND_WAVE.equals (ASeriesFile.getKind (data)) || data.length < HEADER_SIZE)
            throw new IOException ("Not an A-series wave file.");

        final int headerSize = ASeriesFile.readInt32 (data, 0x10);
        final int start = headerSize > 0 && headerSize <= data.length ? headerSize : HEADER_SIZE;
        int size = ASeriesFile.readInt32 (data, OFFSET_DATA_SIZE);
        if (size <= 0 || start + size > data.length)
            size = data.length - start;
        size &= ~1;
        final byte [] audio = new byte [size];
        System.arraycopy (data, start, audio, 0, size);
        return new ASeriesWave (ASeriesFile.readName (data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH), ASeriesFile.readUnsigned16 (data, OFFSET_RATE), audio);
    }


    /**
     * Create the content of the wave file. The copy of the sample parameters in the header is set
     * from the given sample.
     *
     * @param sample The sample which plays the wave
     * @param isRight True if this is the right channel of a stereo sample
     * @return The content of the file
     */
    public byte [] write (final ASeriesSample sample, final boolean isRight)
    {
        final byte [] data = new byte [HEADER_SIZE + this.audio.length];
        final byte [] tag = (ASeriesFile.TAG + ASeriesFile.KIND_WAVE).getBytes ();
        System.arraycopy (tag, 0, data, 0, tag.length);
        ASeriesFile.writeInt32 (data, 0x10, HEADER_SIZE);
        ASeriesFile.writeInt32 (data, 0x14, 3);
        ASeriesFile.writeInt32 (data, 0x18, 0x7C);
        ASeriesFile.writeInt32 (data, OFFSET_DATA_SIZE, this.audio.length);
        ASeriesFile.writeInt32 (data, OFFSET_DATA_SIZE_2, this.audio.length);
        ASeriesFile.writeUnsigned16 (data, OFFSET_RATE, this.sampleRate);
        ASeriesFile.writeUnsigned16 (data, 0x2A, 2);
        // The object type (2 = wave) and flags
        data[0x30] = 0x02;
        data[0x31] = 0x41;
        ASeriesFile.writeName (data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH, this.name);
        System.arraycopy (ASeriesFile.fromHex ("000a877c0154"), 0, data, 0x44, 6);

        ASeriesFile.writeUnsigned16 (data, OFFSET_RATE_2, this.sampleRate);
        data[OFFSET_KEY] = (byte) sample.getOriginalKey ();
        data[OFFSET_FINE] = (byte) sample.getFineTune ();
        ASeriesFile.writeUnsigned16 (data, OFFSET_PITCH, sample.getPitchWord (isRight));
        data[0x84] = 0x30;
        data[OFFSET_LOOP_MODE] = (byte) sample.getLoopMode ();
        ASeriesFile.writeInt32 (data, OFFSET_END, sample.getEnd ());
        ASeriesFile.writeInt32 (data, OFFSET_LOOP_START, sample.getLoopStart ());
        ASeriesFile.writeInt32 (data, OFFSET_LOOP_LENGTH, sample.getLoopLength ());

        System.arraycopy (this.audio, 0, data, HEADER_SIZE, this.audio.length);
        return data;
    }


    /**
     * Get the name.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Set the name.
     *
     * @param name The name
     */
    public void setName (final String name)
    {
        this.name = name;
    }


    /**
     * Get the sample rate.
     *
     * @return The sample rate
     */
    public int getSampleRate ()
    {
        return this.sampleRate;
    }


    /**
     * Get the audio.
     *
     * @return The audio as big-endian 16-bit values
     */
    public byte [] getAudio ()
    {
        return this.audio;
    }


    /**
     * Get the number of sample frames.
     *
     * @return The number of frames
     */
    public int getNumberOfFrames ()
    {
        return this.audio.length / 2;
    }
}
