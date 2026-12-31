// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;


/**
 * Access to the content of a Korg DSM-1 floppy disk. The disk is double sided with 80 tracks, 10
 * sectors per track and 1,024 bytes per sector. There is no directory, everything has a fixed
 * position: 32 combinations, 32 programs, a table with 4 banks of 8 multi-sounds, their headers and the samples of
 * each bank.
 *
 * @author Jürgen Moßgraber
 */
public class DSM1Disk
{
    /** The size of a disk image in bytes. */
    public static final int       DISK_SIZE         = 1638400;
    /** The number of banks. */
    public static final int       NUM_BANKS         = 4;
    /** The number of multi-sounds in a bank. */
    public static final int       MULTI_SOUNDS      = 8;

    private static final int      SECTOR_SIZE       = 1024;
    private static final int      SAMPLES_SECTOR    = 682;

    private static final int      OFFSET_PROGRAMS   = 5 * SECTOR_SIZE;
    private static final int      NUM_PROGRAMS      = 32;
    private static final int      NAME_LENGTH       = 8;

    /** The sectors with 16 combinations each. */
    private static final int []   COMBINATIONS      =
    {
        3,
        7
    };
    private static final int      COMBIS_PER_BLOCK  = 16;

    private static final int      OFFSET_TABLE      = 9 * SECTOR_SIZE;
    private static final int      TABLE_ENTRY_SIZE  = 14;
    /** The number of used multi-sounds followed by the 8 entries. */
    private static final int      TABLE_BANK_SIZE   = 1 + MULTI_SOUNDS * TABLE_ENTRY_SIZE;

    /** The sectors with the headers of the multi-sounds 1-4 and 5-8 of each bank. */
    private static final int [] [] HEADER_SECTORS   =
    {
        {
            12,
            16
        },
        {
            10,
            14
        },
        {
            18,
            22
        },
        {
            26,
            20
        }
    };

    private static final int      FIRST_SAMPLES     = 60;
    private static final int      SECTORS_PER_BANK  = 385;

    private final byte []         image;


    /**
     * Constructor.
     *
     * @param image The raw image
     */
    public DSM1Disk (final byte [] image)
    {
        this.image = image;
    }


    /**
     * Test if this is the image of a DSM-1 disk with at least one multi-sound. Images which are not
     * complete are accepted as well.
     *
     * @param image The raw image
     * @return True if it is one
     */
    public static boolean isDSM1Disk (final byte [] image)
    {
        return image.length > FIRST_SAMPLES * SECTOR_SIZE && image.length <= DISK_SIZE && !new DSM1Disk (image).getMultiSounds ().isEmpty ();
    }


    /**
     * Get all programs.
     *
     * @return The programs
     */
    public List<DSM1Program> getPrograms ()
    {
        final List<DSM1Program> programs = new ArrayList<> ();
        for (int i = 0; i < NUM_PROGRAMS; i++)
            programs.add (new DSM1Program (this.image, OFFSET_PROGRAMS + i * NAME_LENGTH, OFFSET_PROGRAMS + NUM_PROGRAMS * NAME_LENGTH + i * DSM1Program.PROGRAM_SIZE));
        return programs;
    }


    /**
     * Get all combinations.
     *
     * @return The combinations
     */
    public List<DSM1Combination> getCombinations ()
    {
        final List<DSM1Combination> combinations = new ArrayList<> ();
        for (final int sector: COMBINATIONS)
            for (int i = 0; i < COMBIS_PER_BLOCK; i++)
                combinations.add (new DSM1Combination (this.image, sector * SECTOR_SIZE + i * DSM1Combination.SIZE));
        return combinations;
    }


    /**
     * Get all multi-sounds.
     *
     * @return The multi-sounds, the key is the index as it is used by the programs: bits 4-5 are the
     *         bank, bits 0-3 the index in the bank
     */
    public Map<Integer, DSS1MultiSound> getMultiSounds ()
    {
        final Map<Integer, DSS1MultiSound> multiSounds = new TreeMap<> ();
        for (int bank = 0; bank < NUM_BANKS; bank++)
            for (int i = 0; i < MULTI_SOUNDS; i++)
            {
                final int tableOffset = OFFSET_TABLE + 1 + bank * TABLE_BANK_SIZE + 1 + i * TABLE_ENTRY_SIZE;
                final int headerOffset = HEADER_SECTORS[bank][i / 4] * SECTOR_SIZE + i % 4 * DSS1MultiSound.DSM1_HEADER_SIZE;
                // The table contains 'NOASSIGN' if it is not used but there might still be a header
                final int length = DSS1MultiSound.readUnsigned24 (this.image, tableOffset + NAME_LENGTH);
                if (length == 0 || length != DSS1MultiSound.readUnsigned24 (this.image, headerOffset + NAME_LENGTH) || !this.isSameName (tableOffset, headerOffset))
                    continue;

                final int start = DSS1MultiSound.readUnsigned24 (this.image, tableOffset + NAME_LENGTH + 3);
                final int bankOffset = (FIRST_SAMPLES + bank * SECTORS_PER_BANK) * SECTOR_SIZE;
                final int availableSectors = Math.clamp ((this.image.length - (long) bankOffset) / SECTOR_SIZE, 0, SECTORS_PER_BANK);
                final int availableWords = Math.max (0, availableSectors * SAMPLES_SECTOR - start);
                final byte [] header = Arrays.copyOfRange (this.image, headerOffset, headerOffset + DSS1MultiSound.DSM1_HEADER_SIZE);
                multiSounds.put (Integer.valueOf (bank << 4 | i), new DSS1MultiSound (header, DSS1MultiSound.DSM1_HEADER_SIZE, availableWords, (first, numFrames, rateIndex) -> DSS1Samples.readPacked (this.image, bankOffset, 0, start + first, numFrames, rateIndex)));
            }
        return multiSounds;
    }


    private boolean isSameName (final int tableOffset, final int headerOffset)
    {
        final String name = new String (this.image, tableOffset, NAME_LENGTH, StandardCharsets.US_ASCII);
        return !name.isBlank () && name.equals (new String (this.image, headerOffset, NAME_LENGTH, StandardCharsets.US_ASCII));
    }
}
