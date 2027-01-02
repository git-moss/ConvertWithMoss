// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;


/**
 * Reads the samples of the Korg DSS-1. 2 unsigned 12-bit samples are stored in 3 bytes. This starts
 * again with each sector of the disk: 341 of these groups fit into a sector and the last byte of it
 * is not used.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1Samples
{
    private static final int    SECTOR_SIZE        = 1024;
    private static final int    SAMPLES_PER_SECTOR = 682;

    private static final int    SOUND_HEADER_SIZE  = 3;
    /** The key to which the DSS-1 assigns a new sound. */
    private static final int    DEFAULT_KEY        = 48;

    /**
     * The real sample rates for the settings 32, 24, 16 and 48 kHz. They were measured with the
     * tuned sounds of the sound library and are 1 MHz divided by 32, 42, 64 and 21. With the
     * nominal ones all sounds are up to 43 cents too high.
     */
    private static final int [] SAMPLE_RATES       =
    {
        31250,
        23810,
        15625,
        47619
    };


    /**
     * Constructor.
     */
    private DSS1Samples ()
    {
        // Intentionally empty
    }


    /**
     * Get the number of samples which fit into a file.
     *
     * @param fileSize The size of the file, a multiple of the sector size
     * @param headerSize The size of the header at the start of the file
     * @return The number of samples
     */
    public static int getMaximumSize (final int fileSize, final int headerSize)
    {
        return getSamplesInFirstSector (headerSize) + (fileSize / SECTOR_SIZE - 1) * SAMPLES_PER_SECTOR;
    }


    /**
     * Read packed 12-bit samples and convert them to signed 16-bit.
     *
     * @param data The data which contains the samples
     * @param dataOffset The offset of the first sector
     * @param headerSize The size of the header at the start of the first sector
     * @param start The first sample
     * @param numFrames The number of samples
     * @return The converted samples
     */
    public static short [] readPacked (final byte [] data, final int dataOffset, final int headerSize, final int start, final int numFrames)
    {
        final int samplesInFirstSector = getSamplesInFirstSector (headerSize);
        final short [] samples = new short [numFrames];
        for (int i = 0; i < numFrames; i++)
        {
            int index = start + i;
            int offset = dataOffset + headerSize;
            if (index >= samplesInFirstSector)
            {
                index -= samplesInFirstSector;
                offset = dataOffset + SECTOR_SIZE * (1 + index / SAMPLES_PER_SECTOR);
                index %= SAMPLES_PER_SECTOR;
            }
            offset += index / 2 * 3;

            final int middle = data[offset + 1] & 0xFF;
            final int value = index % 2 == 0 ? (data[offset] & 0xFF) << 4 | middle >> 4 : (data[offset + 2] & 0xFF) << 4 | middle & 0x0F;
            samples[i] = (short) (value - 2048 << 4);
        }
        return samples;
    }


    /**
     * Read unsigned 16-bit samples and convert them to signed 16-bit.
     *
     * @param data The data which contains the samples
     * @param offset The offset of the first sample
     * @param numFrames The number of samples
     * @return The converted samples
     */
    public static short [] readUnpacked (final byte [] data, final int offset, final int numFrames)
    {
        final short [] samples = new short [numFrames];
        for (int i = 0; i < numFrames; i++)
            samples[i] = (short) ((data[offset + 2 * i] & 0xFF | (data[offset + 2 * i + 1] & 0xFF) << 8) - 32768);
        return samples;
    }


    /**
     * Create the sample data from samples.
     *
     * @param samples The samples
     * @param rateIndex The index of the sample rate
     * @return The sample data
     */
    public static ISampleData createSampleData (final short [] samples, final int rateIndex)
    {
        return new InMemorySampleData (new DefaultAudioMetadata (1, getSampleRate (rateIndex), 16, samples.length), samples);
    }


    /**
     * Get the real sample rate.
     *
     * @param rateIndex The index of the sample rate
     * @return The sample rate in Hertz
     */
    public static int getSampleRate (final int rateIndex)
    {
        return SAMPLE_RATES[rateIndex];
    }


    /**
     * Read a single sound, which is not part of a multi-sound. It has no key range, no tuning and
     * no loop.
     *
     * @param data The content of the file
     * @param name The name of the sound
     * @return The zone with the sound, empty if the file is damaged
     */
    public static Optional<ISampleZone> readSound (final byte [] data, final String name)
    {
        if (data.length < SECTOR_SIZE)
            return Optional.empty ();

        // The lower 18 bits are the length. The only known file which uses the bits above has set
        // both bits 3 and 4 of the last byte, which is assumed to be the index of the sample rate
        final int numFrames = data[0] & 0xFF | (data[1] & 0xFF) << 8 | (data[2] & 0x03) << 16;
        if (numFrames == 0 || numFrames > getMaximumSize (data.length, SOUND_HEADER_SIZE))
            return Optional.empty ();

        final ISampleZone zone = new DefaultSampleZone (name, createSampleData (readPacked (data, 0, SOUND_HEADER_SIZE, 0, numFrames), data[2] >> 3 & 3));
        zone.setStart (0);
        zone.setStop (numFrames);
        zone.setKeyRoot (DEFAULT_KEY);
        zone.setKeyLow (0);
        zone.setKeyHigh (127);
        return Optional.of (zone);
    }


    private static int getSamplesInFirstSector (final int headerSize)
    {
        return (SECTOR_SIZE - headerSize) / 3 * 2;
    }
}
