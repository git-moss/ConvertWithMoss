// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


/**
 * A program file (kind PROG) of the Yamaha A-series. The file name is the number of the program
 * (001-128), the program itself has a name of up to 8 characters. The program settings (level,
 * LFO, effects) are followed by one 56 byte entry for each assigned sample or sample bank, at least
 * 8 entries are stored. A 176 byte block with further settings ends the file. The A4000 and A5000
 * write the same file, the A5000 uses the settings of its 3 additional effects which the A4000
 * keeps as well.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesProgram
{
    /** The object type of a sample. */
    public static final int     TYPE_SAMPLE         = 16;
    /** The object type of a sample bank. */
    public static final int     TYPE_SAMPLE_BANK    = 17;
    /** The maximum number of programs in a volume. */
    public static final int     MAX_PROGRAMS        = 128;
    /** The length of a program name. */
    public static final int     PROGRAM_NAME_LENGTH = 8;

    private static final int    OFFSET_SHORT_NAME   = 0x6C;
    private static final int    OFFSET_NAME         = 0x78;
    private static final int    OFFSET_COUNT        = 0x96;
    private static final int    OFFSET_ENTRIES      = 0x120;
    private static final int    ENTRY_SIZE          = 56;
    private static final int    MIN_ENTRIES         = 8;
    private static final int    TAIL_SIZE           = 176;

    private static final String HEADER_TEMPLATE     = "465346534445563353504c5850524f470000000000000004000002b00000036000000000000000000000000000000000" + "140c3030312020202020202020202020202000f8000af67a015400000000000000000000000000000000000000000000" + "00000000000000000000000050676d60000000000000000050676d20303031200005ffff000000014000407f000000fe" + "005a5a2778ff0003017f7f00000000000000000000000000000000000000000000000000000000000000000000000000" + "017f7f00000000000000000000000000000000000000000000000000000000000000000000000000017f7f0000000000" + "00000000000000000000000000000000000000000000000000000000000000005b0801205d1a01205e2c012000000000";
    private static final String ENTRY_TEMPLATE      = "000000000000000000000000000000000000000000ff00000000000000ff7f00007f00ffff000000ff00000000ff0000ff00000100000000";
    private static final String TAIL_TEMPLATE       = "017f7f00000000000000000000000000000000000000000000000000000000000000000000000000017f7f0000000000" + "0000000000000000000000000000000000000000000000000000000000000000017f7f00000000000000000000000000" + "0000000000000000000000000000000000000000000000005b0801205d1a01205e2c012000000000ffff000000014000" + "4000014000404040404040404040404040404040404004000000000000000000";

    // Offsets in an entry
    private static final int    E_TYPE              = 20;
    private static final int    E_LEVEL             = 22;
    private static final int    E_PAN               = 24;
    private static final int    E_FINE              = 26;
    private static final int    E_COARSE            = 28;
    private static final int    E_KEY_HIGH          = 30;
    private static final int    E_KEY_LOW           = 31;
    private static final int    E_KEY_SHIFT         = 32;
    private static final int    E_VELOCITY_HIGH     = 33;
    private static final int    E_VELOCITY_LOW      = 34;


    /**
     * A sample or sample bank which is assigned to the program, with the settings which the program
     * applies to it.
     *
     * @param name The name of the sample or sample bank
     * @param type The type, TYPE_SAMPLE or TYPE_SAMPLE_BANK
     * @param keyLow The lowest key which plays it
     * @param keyHigh The highest key which plays it
     * @param velocityLow The lowest velocity which plays it
     * @param velocityHigh The highest velocity which plays it
     * @param levelOffset The offset to the level
     * @param panOffset The offset to the panning
     * @param coarseOffset The offset to the coarse tuning in semi-tones
     * @param fineOffset The offset to the fine tuning
     * @param keyShift The transposition in semi-tones
     */
    public record Entry (String name, int type, int keyLow, int keyHigh, int velocityLow, int velocityHigh, int levelOffset, int panOffset, int coarseOffset, int fineOffset, int keyShift)
    {
        /**
         * Constructor for an entry without any program settings.
         *
         * @param name The name of the sample
         */
        public Entry (final String name)
        {
            this (name, TYPE_SAMPLE, 0, 127, 0, 127, 0, 0, 0, 0, 0);
        }
    }


    private String            name;
    private final List<Entry> entries = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param name The name of the program
     */
    public ASeriesProgram (final String name)
    {
        this.name = name;
    }


    /**
     * Read a program file.
     *
     * @param data The content of the file
     * @return The program
     * @throws IOException The file is not a program file
     */
    public static ASeriesProgram read (final byte [] data) throws IOException
    {
        if (!ASeriesFile.KIND_PROGRAM.equals (ASeriesFile.getKind (data)) || data.length < OFFSET_ENTRIES)
            throw new IOException ("Not an A-series program file.");

        final ASeriesProgram program = new ASeriesProgram (ASeriesFile.readName (data, OFFSET_NAME, PROGRAM_NAME_LENGTH));
        final int count = ASeriesFile.readUnsigned16 (data, OFFSET_COUNT);
        for (int i = 0; i < count; i++)
        {
            final int offset = OFFSET_ENTRIES + i * ENTRY_SIZE;
            if (offset + ENTRY_SIZE > data.length)
                break;
            final int type = data[offset + E_TYPE] & 0xFF;
            if (type != TYPE_SAMPLE && type != TYPE_SAMPLE_BANK)
                continue;
            final String entryName = ASeriesFile.readName (data, offset, ASeriesFile.NAME_LENGTH);
            program.entries.add (new Entry (entryName, type, data[offset + E_KEY_LOW] & 0x7F, data[offset + E_KEY_HIGH] & 0x7F, data[offset + E_VELOCITY_LOW] & 0x7F, data[offset + E_VELOCITY_HIGH] & 0x7F, data[offset + E_LEVEL], data[offset + E_PAN], data[offset + E_COARSE], data[offset + E_FINE], data[offset + E_KEY_SHIFT]));
        }
        return program;
    }


    /**
     * Create the content of the program file.
     *
     * @param number The number of the program (1-128), which is the name of the file
     * @return The content of the file
     */
    public byte [] write (final int number)
    {
        final int numEntries = Math.max (MIN_ENTRIES, this.entries.size ());
        final int size = OFFSET_ENTRIES + numEntries * ENTRY_SIZE + TAIL_SIZE;
        final byte [] data = new byte [size];

        final byte [] header = ASeriesFile.fromHex (HEADER_TEMPLATE);
        System.arraycopy (header, 0, data, 0, header.length);
        ASeriesFile.writeInt32 (data, 0x18, size - 224);
        ASeriesFile.writeInt32 (data, 0x1C, size - 48);
        ASeriesFile.writeName (data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH, getFileName (number));
        ASeriesFile.writeName (data, OFFSET_NAME, PROGRAM_NAME_LENGTH, this.name);
        // The device stores the first 3 characters of the name followed by 0x60
        for (int i = 0; i < 3; i++)
            data[OFFSET_SHORT_NAME + i] = data[OFFSET_NAME + i];
        data[OFFSET_SHORT_NAME + 3] = 0x60;
        ASeriesFile.writeUnsigned16 (data, OFFSET_COUNT, this.entries.size ());

        final byte [] entryTemplate = ASeriesFile.fromHex (ENTRY_TEMPLATE);
        for (int i = 0; i < numEntries; i++)
        {
            final int offset = OFFSET_ENTRIES + i * ENTRY_SIZE;
            System.arraycopy (entryTemplate, 0, data, offset, ENTRY_SIZE);
            if (i >= this.entries.size ())
                continue;
            final Entry entry = this.entries.get (i);
            ASeriesFile.writeName (data, offset, ASeriesFile.NAME_LENGTH, entry.name ());
            data[offset + E_TYPE] = (byte) entry.type ();
            data[offset + E_LEVEL] = (byte) entry.levelOffset ();
            data[offset + E_PAN] = (byte) entry.panOffset ();
            data[offset + E_FINE] = (byte) entry.fineOffset ();
            data[offset + E_COARSE] = (byte) entry.coarseOffset ();
            data[offset + E_KEY_LOW] = (byte) entry.keyLow ();
            data[offset + E_KEY_HIGH] = (byte) entry.keyHigh ();
            data[offset + E_KEY_SHIFT] = (byte) entry.keyShift ();
            data[offset + E_VELOCITY_LOW] = (byte) entry.velocityLow ();
            data[offset + E_VELOCITY_HIGH] = (byte) entry.velocityHigh ();
        }

        final byte [] tail = ASeriesFile.fromHex (TAIL_TEMPLATE);
        System.arraycopy (tail, 0, data, size - TAIL_SIZE, TAIL_SIZE);
        return data;
    }


    /**
     * Get the name of the file of a program.
     *
     * @param number The number of the program (1-128)
     * @return The name, e.g. 001
     */
    public static String getFileName (final int number)
    {
        return String.format ("%03d", Integer.valueOf (number));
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
     * Get the assigned samples and sample banks.
     *
     * @return The entries
     */
    public List<Entry> getEntries ()
    {
        return this.entries;
    }
}
