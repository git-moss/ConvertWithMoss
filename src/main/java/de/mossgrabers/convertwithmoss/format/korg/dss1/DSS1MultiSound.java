// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;


/**
 * A multi-sound of the Korg DSS-1 and DSM-1: up to 16 sounds which are assigned to key ranges. The
 * header is identical for all variants of the format, except that the DSS-1 stores an additional
 * length for each sound. The samples are read with the given reader.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1MultiSound
{
    /** The size of the header of a multi-sound of the DSS-1. */
    public static final int  DSS1_HEADER_SIZE = 349;
    /** The size of the header of a multi-sound of the DSM-1. */
    public static final int  DSM1_HEADER_SIZE = 301;

    private static final int MAX_SOUNDS       = 16;
    private static final int OFFSET_SOUNDS    = 13;
    private static final int NAME_LENGTH      = 8;


    /**
     * A sound of the multi-sound.
     *
     * @param zone The zone with the sample, the key range and the tuning
     * @param relativeCutoff The relative cutoff in the range of 0..1, 1 is no change
     */
    public record Sound (ISampleZone zone, double relativeCutoff)
    {
        // Intentionally empty
    }


    private final String        name;
    private final byte []       header;
    private final int           soundSize;
    private final int           numWords;
    private final int           numSounds;
    private final boolean       isLoopEnabled;
    private final ISampleReader sampleReader;


    /**
     * Constructor.
     *
     * @param header The data which starts with the header
     * @param headerSize The size of the header
     * @param availableWords The number of samples which can be read
     * @param sampleReader Reads the samples
     */
    public DSS1MultiSound (final byte [] header, final int headerSize, final int availableWords, final ISampleReader sampleReader)
    {
        this.header = header;
        this.soundSize = (headerSize - OFFSET_SOUNDS) / MAX_SOUNDS;
        this.name = readName (header);
        this.numWords = Math.min (readUnsigned24 (header, 8), availableWords);
        this.numSounds = Math.min (header[11] & 0x1F, MAX_SOUNDS);
        this.isLoopEnabled = (header[11] & 0x40) != 0;
        this.sampleReader = sampleReader;
    }


    /**
     * Create a multi-sound from a file of a DSS-1 disk.
     *
     * @param data The content of the file
     * @return The multi-sound
     */
    public static DSS1MultiSound createFromDisk (final byte [] data)
    {
        return new DSS1MultiSound (data, DSS1_HEADER_SIZE, DSS1Samples.getMaximumSize (data.length, DSS1_HEADER_SIZE), (start, numFrames, rateIndex) -> DSS1Samples.readPacked (data, 0, DSS1_HEADER_SIZE, start, numFrames, rateIndex));
    }


    /**
     * Create a multi-sound from a DMS file of an upgraded DSS-1.
     *
     * @param data The content of the file
     * @return The multi-sound
     */
    public static DSS1MultiSound createFromFile (final byte [] data)
    {
        return new DSS1MultiSound (data, DSS1_HEADER_SIZE, (data.length - DSS1_HEADER_SIZE) / 2, (start, numFrames, rateIndex) -> DSS1Samples.readUnpacked (data, DSS1_HEADER_SIZE + 2 * start, numFrames, rateIndex));
    }


    /**
     * Test if the data is a multi-sound of a DSS-1 disk.
     *
     * @param data The content of the file
     * @param name The name in the directory of the disk
     * @return True if the header matches the name and the size of the file
     */
    public static boolean isValid (final byte [] data, final String name)
    {
        if (data.length < DSS1_HEADER_SIZE || !readName (data).equals (name.trim ()))
            return false;
        final int numWords = readUnsigned24 (data, 8);
        return numWords > 0 && numWords <= DSS1Samples.getMaximumSize (data.length, DSS1_HEADER_SIZE);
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
     * Test if some of the samples are missing, e.g. if the disk image is not complete.
     *
     * @return True if samples are missing
     */
    public boolean isTruncated ()
    {
        return this.numWords < readUnsigned24 (this.header, 8);
    }


    /**
     * Create the zones of all sounds.
     *
     * @return The sounds, new zones are created with each call
     */
    public List<Sound> createSounds ()
    {
        final List<Sound> sounds = new ArrayList<> ();
        int keyLow = 0;
        for (int i = 0; i < this.numSounds; i++)
        {
            final int offset = OFFSET_SOUNDS + i * this.soundSize;
            final int topKey = this.header[offset] & 0x7F;
            final Optional<ISampleZone> zone = this.createZone (offset, String.format ("%s %02d", this.name, Integer.valueOf (i + 1)));
            if (zone.isPresent () && topKey >= keyLow)
            {
                zone.get ().setKeyLow (keyLow);
                zone.get ().setKeyHigh (topKey);
                sounds.add (new Sound (zone.get (), Math.clamp (this.header[offset + 4] / 64.0, 0, 1)));
            }
            keyLow = Math.max (keyLow, topKey + 1);
        }
        return sounds;
    }


    private Optional<ISampleZone> createZone (final int offset, final String zoneName)
    {
        // Sounds with a single value are used to mute the keys above and below of the others
        if (readUnsigned24 (this.header, offset + 5) <= 1)
            return Optional.empty ();

        final int start = readUnsigned24 (this.header, offset + 8);
        // The last 3 values have fixed positions from the end
        final int endOffset = offset + this.soundSize;
        final int loopStart = readUnsigned24 (this.header, endOffset - 7);
        final int loopLength = readUnsigned24 (this.header, endOffset - 4);
        // There is no separate end, a sound always plays up to the end of the loop
        final int end = Math.min (loopStart + loopLength, this.numWords);
        if (end <= start)
            return Optional.empty ();

        final int rateAndTranspose = this.header[endOffset - 1] & 0xFF;
        final int numFrames = end - start;
        final ISampleZone zone = new DefaultSampleZone (zoneName, this.sampleReader.read (start, numFrames, rateAndTranspose & 3));
        zone.setStart (0);
        zone.setStop (numFrames);
        zone.setKeyRoot (this.header[offset + 1] & 0x7F);
        // The values 1..127 are -63..63, which is 1 semitone
        zone.setTuning ((this.header[offset + 2] - 64) / 63.0);
        zone.setGain (levelToGain (this.header[offset + 3], 64));
        // Without transposition all keys play the original pitch
        if (rateAndTranspose >> 6 != 0)
            zone.setKeyTracking (0);

        // A length of 1 holds the last value, which is how sounds are played without a loop
        if (this.isLoopEnabled && loopLength > 1 && loopStart >= start)
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setStart (loopStart - start);
            loop.setEnd (numFrames);
            zone.addLoop (loop);
        }
        return Optional.of (zone);
    }


    /**
     * Convert a linear level to a gain.
     *
     * @param level The level
     * @param maximum The level which is 0 dB
     * @return The gain in dB
     */
    static double levelToGain (final int level, final int maximum)
    {
        return 20 * Math.log10 (Math.max (1, level) / (double) maximum);
    }


    static String readName (final byte [] data)
    {
        return new String (data, 0, NAME_LENGTH, StandardCharsets.US_ASCII).trim ();
    }


    static int readUnsigned24 (final byte [] data, final int offset)
    {
        return data[offset] & 0xFF | (data[offset + 1] & 0xFF) << 8 | (data[offset + 2] & 0xFF) << 16;
    }
}
