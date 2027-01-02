// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import de.mossgrabers.tools.ui.Functions;


/**
 * Access to the files on a Korg DSS-1 floppy disk. The disk is double sided with 80 tracks, 5
 * sectors per track and 1,024 bytes per sector. The first sector is reserved, the following 8
 * contain the directory with 64 bytes for each entry. An entry references up to 24 sectors, larger
 * files use several entries.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1Disk
{
    /** The file ending of a multi-sound. */
    public static final String         TYPE_MULTI_SOUND      = "WTB";
    /** The file ending of a single sound, which is not part of a multi-sound. */
    public static final String         TYPE_SOUND            = "PCM";
    /** The file ending of a system, which contains 32 programs. */
    public static final String         TYPE_SYSTEM           = "SPG";
    /** The file ending of the list with the multi-sounds of the 4 systems. */
    public static final String         TYPE_LIST             = "LST";

    private static final int           CYLINDERS             = 80;
    private static final int           HEADS                 = 2;
    private static final int           SECTORS               = 5;
    private static final int           SECTOR_SIZE           = 1024;
    /** The size of a disk image in bytes. */
    public static final int            DISK_SIZE             = CYLINDERS * HEADS * SECTORS * SECTOR_SIZE;

    private static final int           DIRECTORY_SECTORS     = 8;
    private static final int           ENTRY_SIZE            = 64;
    private static final int           MAX_SECTORS_PER_ENTRY = 24;
    private static final int           NAME_LENGTH           = 8;

    /**
     * The DSS-1 translates the numbers of the sectors, the 2nd one is stored in the 3rd sector and
     * so on.
     */
    private static final int []        INTERLEAVED           =
    {
        0,
        2,
        4,
        1,
        3
    };
    /** For images in which the sectors are already sorted. */
    private static final int []        SORTED                =
    {
        0,
        1,
        2,
        3,
        4
    };

    private final byte []              image;
    private int []                     sectorOrder;
    private final Map<String, byte []> files                 = new LinkedHashMap<> ();


    /**
     * Constructor.
     *
     * @param image The raw image
     * @throws IOException It is not a DSS-1 disk
     */
    public DSS1Disk (final byte [] image) throws IOException
    {
        this.image = image;
        if (image.length != DISK_SIZE)
            throw new IOException (Functions.getMessage ("IDS_DSS1_UNEXPECTED_IMAGE_SIZE", Integer.toString (image.length), Integer.toString (DISK_SIZE)));

        // The order of the sectors depends on the tool which created the image. Only the correct
        // one
        // leads to multi-sounds which start with the name in the directory
        this.sectorOrder = SORTED;
        this.readDirectory ();
        final int sortedScore = this.countValidMultiSounds ();
        this.sectorOrder = INTERLEAVED;
        this.readDirectory ();
        if (this.countValidMultiSounds () < sortedScore)
        {
            this.sectorOrder = SORTED;
            this.readDirectory ();
        }
    }


    /**
     * Test if this is the image of a DSS-1 disk with at least one multi-sound.
     *
     * @param image The raw image
     * @return True if it is one
     */
    public static boolean isDSS1Disk (final byte [] image)
    {
        if (image.length != DISK_SIZE)
            return false;
        try
        {
            return new DSS1Disk (image).countValidMultiSounds () > 0;
        }
        catch (final IOException _)
        {
            return false;
        }
    }


    /**
     * Get all files with the given ending.
     *
     * @param type The ending
     * @return The content of the files, the key is the name without the ending
     */
    public Map<String, byte []> getFiles (final String type)
    {
        final Map<String, byte []> result = new LinkedHashMap<> ();
        for (final Map.Entry<String, byte []> entry: this.files.entrySet ())
            if (entry.getKey ().endsWith (type))
                result.put (entry.getKey ().substring (0, NAME_LENGTH), entry.getValue ());
        return result;
    }


    private int countValidMultiSounds ()
    {
        int count = 0;
        for (final Map.Entry<String, byte []> entry: this.getFiles (TYPE_MULTI_SOUND).entrySet ())
            if (DSS1MultiSound.isValid (entry.getValue (), entry.getKey ()))
                count++;
        return count;
    }


    /**
     * Read all files of the directory.
     */
    private void readDirectory ()
    {
        this.files.clear ();

        final ByteArrayOutputStream directoryOut = new ByteArrayOutputStream ();
        for (int i = 1; i <= DIRECTORY_SECTORS; i++)
            directoryOut.write (this.image, this.getSectorOffset (0, i / SECTORS, i % SECTORS), SECTOR_SIZE);
        final byte [] directory = directoryOut.toByteArray ();

        // The parts of a file are not necessarily stored in the correct order
        final Map<String, Map<Integer, byte []>> parts = new LinkedHashMap<> ();
        for (int offset = 0; offset < directory.length; offset += ENTRY_SIZE)
        {
            // Deleted and unused entries start with 0xE5
            if (directory[offset] != 0)
                continue;
            final String name = new String (directory, offset + 3, NAME_LENGTH + 3, StandardCharsets.US_ASCII);
            if (!name.endsWith (TYPE_MULTI_SOUND) && !name.endsWith (TYPE_SOUND) && !name.endsWith (TYPE_SYSTEM) && !name.endsWith (TYPE_LIST))
                continue;
            final Optional<byte []> data = this.readSectors (directory, offset);
            if (data.isPresent ())
                parts.computeIfAbsent (name, _ -> new TreeMap<> ()).put (Integer.valueOf (directory[offset + 1] & 0xFF), data.get ());
        }

        for (final Map.Entry<String, Map<Integer, byte []>> entry: parts.entrySet ())
        {
            final ByteArrayOutputStream out = new ByteArrayOutputStream ();
            for (int i = 0; i < entry.getValue ().size (); i++)
            {
                final byte [] data = entry.getValue ().get (Integer.valueOf (i));
                // Do not shift the following data if a part is missing
                if (data == null)
                    break;
                out.writeBytes (data);
            }
            this.files.put (entry.getKey (), out.toByteArray ());
        }
    }


    private Optional<byte []> readSectors (final byte [] directory, final int offset)
    {
        // 25 means that all 24 are used and another entry follows
        final int numSectors = Math.min (directory[offset + 14] & 0xFF, MAX_SECTORS_PER_ENTRY);
        final byte [] data = new byte [numSectors * SECTOR_SIZE];
        for (int i = 0; i < numSectors; i++)
        {
            // Bit 7 is the side
            final int sectorAndHead = directory[offset + 16 + 2 * i] & 0xFF;
            final int cylinder = directory[offset + 17 + 2 * i] & 0xFF;
            final int sector = (sectorAndHead & 0x7F) - 1;
            if (sector < 0 || sector >= SECTORS || cylinder >= CYLINDERS)
                return Optional.empty ();
            System.arraycopy (this.image, this.getSectorOffset (cylinder, sectorAndHead >> 7, sector), data, i * SECTOR_SIZE, SECTOR_SIZE);
        }
        return Optional.of (data);
    }


    private int getSectorOffset (final int cylinder, final int head, final int sector)
    {
        return ((cylinder * HEADS + head) * SECTORS + this.sectorOrder[sector]) * SECTOR_SIZE;
    }
}
