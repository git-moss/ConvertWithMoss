// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

import de.mossgrabers.tools.FileUtils;


/**
 * An archive (*.a3k) of the tool A3kDisky, which contains the (uncompressed) objects of one volume.
 * All numbers of the archive are little-endian.
 * <ul>
 * <li>The header: the version (1), the offset of the table of contents, the number of its entries
 * (4 bytes each) and the text 'A3kDiskyPC'.</li>
 * <li>The content of the files, the first one is a description of the volume as plain text.</li>
 * <li>The table of contents with 271 bytes for each file: the path (258 bytes, e.g. 'Volume
 * name\SBNK\Sample name'), the offset and the size of the content and 5 further bytes.</li>
 * </ul>
 * The paths might be blank, therefore the kind and the name of an object are read from the header
 * of the object.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesArchive
{
    private static final String TAG              = "A3kDisky";
    private static final int    VERSION          = 1;
    private static final int    HEADER_SIZE      = 12 + TAG.length ();
    private static final int    ENTRY_SIZE       = 271;
    private static final int    PATH_SIZE        = 258;
    /** The size of the header of an object which contains its kind and name. */
    private static final int    OBJECT_INFO_SIZE = 0x42;


    /**
     * Private constructor for utility class.
     */
    private ASeriesArchive ()
    {
        // Intentionally empty
    }


    /**
     * Test if a file is an A3kDisky archive.
     *
     * @param file The file
     * @return True if it starts with the header of an archive
     */
    public static boolean isArchive (final File file)
    {
        try (final RandomAccessFile raf = new RandomAccessFile (file, "r"))
        {
            if (raf.length () < HEADER_SIZE)
                return false;
            final byte [] header = read (raf, 0, HEADER_SIZE);
            return readInt32 (header, 0) == VERSION && TAG.equals (new String (header, 12, TAG.length (), StandardCharsets.US_ASCII));
        }
        catch (final IOException _)
        {
            return false;
        }
    }


    /**
     * Read the volume of an archive. The content of the objects is read when it is needed.
     *
     * @param file The archive
     * @return The volume
     * @throws IOException Could not read the archive
     */
    public static ASeriesVolume readVolume (final File file) throws IOException
    {
        try (final RandomAccessFile raf = new RandomAccessFile (file, "r"))
        {
            final byte [] header = read (raf, 0, HEADER_SIZE);
            final long tableOffset = readInt32 (header, 4);
            final long numEntries = readInt32 (header, 8);
            if (tableOffset + numEntries * ENTRY_SIZE > raf.length ())
                throw new IOException ("The archive is too short.");
            final byte [] table = read (raf, tableOffset, (int) (numEntries * ENTRY_SIZE));

            final ASeriesVolume volume = new ASeriesVolume (readVolumeName (table, FileUtils.getNameWithoutType (file)), "");
            for (int offset = 0; offset < table.length; offset += ENTRY_SIZE)
            {
                final long position = readInt32 (table, offset + PATH_SIZE);
                final long size = readInt32 (table, offset + PATH_SIZE + 4);
                // Skips the description of the volume as well
                if (size < OBJECT_INFO_SIZE || position + size > raf.length ())
                    continue;
                final byte [] info = read (raf, position, OBJECT_INFO_SIZE);
                final String kind = ASeriesFile.getKind (info);
                if (kind != null)
                    volume.addFile (kind, ASeriesFile.readName (info, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH), () -> {
                        try (final RandomAccessFile in = new RandomAccessFile (file, "r"))
                        {
                            return read (in, position, (int) size);
                        }
                    });
            }
            return volume;
        }
    }


    /**
     * Get the name of the volume from the paths of the objects.
     *
     * @param table The table of contents
     * @param defaultName The name to use if all paths are blank
     * @return The name
     */
    private static String readVolumeName (final byte [] table, final String defaultName)
    {
        for (int offset = 0; offset < table.length; offset += ENTRY_SIZE)
        {
            final String path = ASeriesFile.readName (table, offset, PATH_SIZE);
            final int end = path.indexOf ('\\');
            if (end > 0 && !path.substring (0, end).isBlank ())
                return path.substring (0, end).stripTrailing ();
        }
        return defaultName;
    }


    /**
     * Read a number of bytes.
     *
     * @param raf The archive
     * @param position The position of the first byte
     * @param length The number of bytes to read
     * @return The bytes
     * @throws IOException Could not read or the archive is too short
     */
    private static byte [] read (final RandomAccessFile raf, final long position, final int length) throws IOException
    {
        final byte [] data = new byte [length];
        raf.seek (position);
        raf.readFully (data);
        return data;
    }


    /**
     * Read an unsigned 32-bit little-endian value.
     *
     * @param data The data
     * @param offset The offset
     * @return The value
     */
    private static long readInt32 (final byte [] data, final int offset)
    {
        return Integer.reverseBytes (ASeriesFile.readInt32 (data, offset)) & 0xFFFFFFFFL;
    }
}
