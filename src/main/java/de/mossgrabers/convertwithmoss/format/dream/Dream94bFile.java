// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.dream;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.tools.ui.Functions;


/**
 * A sound bank of the Dream SAM9407 synthesizer chip (*.94b), used by sound cards like the
 * Guillemot Maxi Studio ISIS, Terratec EWS64 and Hoontech SoundTrack. The file is an image of the
 * memory structures of the chip: a map of the programs and drum sets, the parameters (PARA) as
 * 16-bit words, a relocation table which marks the pointers and sample addresses in the parameters,
 * and the sample memory (16-bit mono, 44.1kHz).
 * <p>
 * The format is not documented, see documentation/design/DREAM_SAM9407_94B_FORMAT.md.
 *
 * @author Jürgen Moßgraber
 */
public class Dream94bFile
{
    /** The sample rate of all samples. */
    public static final int     SAMPLE_RATE        = 44100;

    private static final String CHUNK_COPYRIGHT    = "DRCP";
    private static final String CHUNK_PRIORITY     = "PRIO";
    private static final String CHUNK_MAP          = "IMAP";
    private static final String CHUNK_RELOCATION   = "RLOC";
    private static final String CHUNK_PARAMETERS   = "PARA";
    private static final String CHUNK_SAMPLES      = "SAMP";

    /** The length of the bank name in the PRIO chunk. */
    private static final int    NAME_LENGTH        = 8;
    /** The length of a record in the RLOC chunk. */
    private static final int    RELOCATION_LENGTH  = 6;
    /** The relocation type of the first word of the sample reference in a sample block. */
    private static final int    RELOCATION_SAMPLE  = 1;
    /** The sample memory is addressed in pages of 256K words. */
    private static final int    SAMPLE_PAGE_LENGTH = 0x40000;
    /** Ends the lists in the IMAP chunk. */
    private static final int    END_OF_LIST        = 0xFFFF;
    /** Marks the last entry of the zone list of an instrument. */
    private static final int    LAST_ZONE_FLAG     = 0x80;
    /** Limits the zone list of an instrument in case of broken data. */
    private static final int    MAX_ZONES          = 256;
    /** The maximum distance of the sample reference from the start of a sample block. */
    private static final int    MAX_BLOCK_HEADER   = 64;


    /**
     * A program or drum set of the bank.
     *
     * @param number The program or drum set number, 0-127
     * @param bank The bank (variation)
     * @param offset The offset of the instrument or drum set in the parameters (in words)
     */
    public record Program (int number, int bank, int offset)
    {
    }


    /**
     * The sample of a zone.
     *
     * @param start The index of the first sample in the sample memory (in sample frames)
     * @param loopStart The index of the start of the loop in the sample memory
     * @param end The index of the last sample in the sample memory (inclusive), the loop ends here
     * @param pitch The pitch in 1/256 semi-tones
     */
    public record SampleBlock (int start, int loopStart, int end, int pitch)
    {
    }


    /**
     * A zone of an instrument. Key and velocity ranges are inclusive.
     *
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param velocityLow The lowest velocity
     * @param velocityHigh The highest velocity
     * @param sample The sample, empty if it could not be found or is not in the file
     */
    public record Zone (int keyLow, int keyHigh, int velocityLow, int velocityHigh, Optional<SampleBlock> sample)
    {
    }


    private String                      name;
    private final List<Program>         instruments = new ArrayList<> ();
    private final List<Program>         drumSets    = new ArrayList<> ();
    private int []                      parameters;
    private final Map<Integer, Integer> relocations = new HashMap<> ();
    private final byte []               sampleMemory;
    private boolean                     isTruncated = false;


    /**
     * Constructor.
     *
     * @param data The content of the file
     * @throws IOException The file is not a sound bank or broken
     */
    public Dream94bFile (final byte [] data) throws IOException
    {
        // Read the chunks
        final Map<String, Integer> chunkOffsets = new HashMap<> ();
        final Map<String, byte []> chunks = new HashMap<> ();
        int offset = 0;
        while (offset + 8 <= data.length)
        {
            final String id = new String (data, offset, 4, StandardCharsets.US_ASCII);
            if (offset == 0 && !CHUNK_PRIORITY.equals (id) && !CHUNK_COPYRIGHT.equals (id))
                throw new IOException (Functions.getMessage ("IDS_DREAM94B_NOT_A_BANK"));
            final long size = readInt (data, offset + 4);
            final int dataOffset = offset + 8;
            long end = dataOffset + size;
            if (end > data.length)
            {
                // Some files in the wild are cut off
                this.isTruncated = true;
                end = data.length;
            }
            chunkOffsets.put (id, Integer.valueOf (dataOffset));
            chunks.put (id, Arrays.copyOfRange (data, dataOffset, (int) end));
            offset = (int) end;
        }
        for (final String id: new String []
        {
            CHUNK_PRIORITY,
            CHUNK_MAP,
            CHUNK_RELOCATION,
            CHUNK_PARAMETERS,
            CHUNK_SAMPLES
        })
            if (!chunks.containsKey (id))
                throw new IOException (Functions.getMessage ("IDS_DREAM94B_NOT_A_BANK"));

        this.readName (chunks.get (CHUNK_PRIORITY));
        this.readMap (chunks.get (CHUNK_MAP));
        this.readParameters (chunks.get (CHUNK_PARAMETERS));
        this.readRelocations (chunks.get (CHUNK_RELOCATION), chunkOffsets.get (CHUNK_PARAMETERS).intValue ());
        this.sampleMemory = chunks.get (CHUNK_SAMPLES);
    }


    /**
     * Get the name of the bank.
     *
     * @return The name, might be empty
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the programs of the bank.
     *
     * @return The programs
     */
    public List<Program> getInstruments ()
    {
        return this.instruments;
    }


    /**
     * Get the drum sets of the bank.
     *
     * @return The drum sets
     */
    public List<Program> getDrumSets ()
    {
        return this.drumSets;
    }


    /**
     * Is the file cut off?
     *
     * @return True if the file is shorter than its chunks
     */
    public boolean isTruncated ()
    {
        return this.isTruncated;
    }


    /**
     * Get the zones of an instrument.
     *
     * @param offset The offset of the instrument in the parameters
     * @return The zones
     */
    public List<Zone> getZones (final int offset)
    {
        final List<Zone> zones = new ArrayList<> ();
        int index = offset;
        for (int i = 0; i < MAX_ZONES && index + 2 < this.parameters.length; i++)
        {
            final int first = this.parameters[index];
            final int second = this.parameters[index + 1];
            final Optional<SampleBlock> sample = this.findSampleBlock (this.parameters[index + 2]);
            // The lower limits are exclusive, bit 7 of both lower limits are flags
            zones.add (new Zone (getLowerLimit (first >> 8 & 0x7F), second >> 8 & 0x7F, getLowerLimit (first & 0x7F), second & 0x7F, sample));
            if ((second >> 8 & LAST_ZONE_FLAG) != 0)
                break;
            index += 3;
        }
        return zones;
    }


    /**
     * Get the zones of a drum set. Each key of the drum set references an instrument whose zones
     * are limited to the key.
     *
     * @param offset The offset of the drum set in the parameters
     * @return The zones
     */
    public List<Zone> getDrumSetZones (final int offset)
    {
        final List<Zone> zones = new ArrayList<> ();
        if (offset + 1 >= this.parameters.length)
            return zones;
        final int firstKey = this.parameters[offset + 1] & 0x7F;
        final int lastKey = this.parameters[offset + 1] >> 8 & 0x7F;
        for (int key = firstKey; key <= lastKey; key++)
        {
            final int index = offset + 2 + key - firstKey;
            if (index >= this.parameters.length)
                break;
            for (final Zone zone: this.getZones (this.parameters[index]))
                zones.add (new Zone (key, key, zone.velocityLow (), zone.velocityHigh (), zone.sample ()));
        }
        return zones;
    }


    /**
     * Get the audio of a sample.
     *
     * @param sample The sample
     * @return The 16-bit little-endian PCM data
     */
    public byte [] getSampleData (final SampleBlock sample)
    {
        return Arrays.copyOfRange (this.sampleMemory, sample.start () * 2, (sample.end () + 1) * 2);
    }


    /**
     * Find the sample reference of a sample block. The block starts with a header of variable
     * length, the reference is marked in the relocation table.
     *
     * @param offset The offset of the sample block in the parameters
     * @return The sample or empty if there is none or it is not contained in the file
     */
    private Optional<SampleBlock> findSampleBlock (final int offset)
    {
        for (int index = offset; index < offset + MAX_BLOCK_HEADER && index + 8 < this.parameters.length; index++)
        {
            final Integer type = this.relocations.get (Integer.valueOf (index));
            if (type == null || (type.intValue () & 0xFF) != RELOCATION_SAMPLE)
                continue;

            // Addresses are stored in units of 4 words, the 2 lowest bits are the top bits of the
            // other word
            final int pageStart = (type.intValue () >> 8 & 0x7F) * SAMPLE_PAGE_LENGTH;
            final int loopStart = pageStart + this.parameters[index + 3] * 4 + (this.parameters[index + 4] >> 14);
            final int start = pageStart + this.parameters[index + 6] * 4 + (this.parameters[index + 5] >> 14);
            final int end = pageStart + this.parameters[index + 8] * 4 + (this.parameters[index + 7] >> 14);
            if (start > end || (end + 1) * 2 > this.sampleMemory.length)
                return Optional.empty ();
            return Optional.of (new SampleBlock (start, loopStart, end, (short) this.parameters[index + 1]));
        }
        return Optional.empty ();
    }


    /**
     * Read the name of the bank.
     *
     * @param data The content of the PRIO chunk
     */
    private void readName (final byte [] data)
    {
        int length = 0;
        while (length < Math.min (NAME_LENGTH, data.length) && data[length] != 0)
            length++;
        this.name = new String (data, 0, length, StandardCharsets.US_ASCII).trim ();
    }


    /**
     * Read the programs and drum sets.
     *
     * @param data The content of the IMAP chunk
     */
    private void readMap (final byte [] data)
    {
        final int numWords = data.length / 2;
        int index = 0;
        for (final List<Program> programs: List.of (this.instruments, this.drumSets))
        {
            while (index + 2 < numWords && readWord (data, index) != END_OF_LIST)
            {
                programs.add (new Program (readWord (data, index), readWord (data, index + 1), readWord (data, index + 2)));
                index += 3;
            }
            index++;
        }
    }


    /**
     * Read the parameter words.
     *
     * @param data The content of the PARA chunk
     */
    private void readParameters (final byte [] data)
    {
        this.parameters = new int [data.length / 2];
        for (int i = 0; i < this.parameters.length; i++)
            this.parameters[i] = readWord (data, i);
    }


    /**
     * Read the relocation table.
     *
     * @param data The content of the RLOC chunk
     * @param parametersOffset The offset of the content of the PARA chunk in the file
     */
    private void readRelocations (final byte [] data, final int parametersOffset)
    {
        for (int offset = 0; offset + RELOCATION_LENGTH <= data.length; offset += RELOCATION_LENGTH)
        {
            // The relocations contain the offset in the file
            final long fileOffset = readInt (data, offset);
            final int type = (data[offset + 4] & 0xFF) | (data[offset + 5] & 0xFF) << 8;
            this.relocations.put (Integer.valueOf ((int) ((fileOffset - parametersOffset) / 2)), Integer.valueOf (type));
        }
    }


    /**
     * Convert the stored lower limit of a key or velocity range. It is exclusive, 0 is used as the
     * start of the range.
     *
     * @param value The stored value
     * @return The inclusive lower limit
     */
    private static int getLowerLimit (final int value)
    {
        return value == 0 ? 0 : Math.min (value + 1, 127);
    }


    /**
     * Read an unsigned 16-bit little-endian word.
     *
     * @param data The data
     * @param index The index of the word
     * @return The value
     */
    private static int readWord (final byte [] data, final int index)
    {
        return (data[index * 2] & 0xFF) | (data[index * 2 + 1] & 0xFF) << 8;
    }


    /**
     * Read an unsigned 32-bit little-endian integer.
     *
     * @param data The data
     * @param offset The offset of the integer
     * @return The value
     */
    private static long readInt (final byte [] data, final int offset)
    {
        return (data[offset] & 0xFFL) | (data[offset + 1] & 0xFFL) << 8 | (data[offset + 2] & 0xFFL) << 16 | (data[offset + 3] & 0xFFL) << 24;
    }
}
