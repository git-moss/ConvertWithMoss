// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.iso9660;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;


/**
 * Reads the directories and files of a CD-ROM image in ISO 9660 format. Only the primary volume
 * descriptor is used, therefore the names are the short ones without the Joliet and Rock Ridge
 * extensions.
 *
 * @author Jürgen Moßgraber
 */
public class Iso9660Image
{
    private static final String TAG                = "CD001";
    private static final int    SECTOR             = 2048;
    private static final int    FIRST_DESCRIPTOR   = 16;
    private static final int    MAX_DESCRIPTORS    = 64;
    private static final int    TYPE_PRIMARY       = 1;
    private static final int    TYPE_TERMINATOR    = 255;
    private static final int    OFFSET_BLOCK_SIZE  = 128;
    private static final int    OFFSET_ROOT_RECORD = 156;
    private static final int    MIN_RECORD_SIZE    = 34;
    private static final int    FLAG_DIRECTORY     = 2;


    /**
     * A file or directory of the image.
     *
     * @param name The name without the version number
     * @param isDirectory True if it is a directory
     * @param position The position of the content in bytes from the start of the image
     * @param size The size of the content in bytes
     */
    public record Entry (String name, boolean isDirectory, long position, long size)
    {
        // Intentionally empty
    }


    private final File  file;
    private final int   blockSize;
    private final Entry root;


    /**
     * Constructor.
     *
     * @param file The image file
     * @throws IOException Could not read the file or it is not an ISO 9660 image
     */
    public Iso9660Image (final File file) throws IOException
    {
        this.file = file;

        final byte [] descriptor = this.readPrimaryDescriptor ();
        this.blockSize = descriptor[OFFSET_BLOCK_SIZE] & 0xFF | (descriptor[OFFSET_BLOCK_SIZE + 1] & 0xFF) << 8;
        if (this.blockSize == 0)
            throw new IOException ("The ISO 9660 image has no valid block size.");
        this.root = this.readEntry (descriptor, OFFSET_ROOT_RECORD);
    }


    /**
     * Test if a file is an ISO 9660 image.
     *
     * @param file The file
     * @return True if the file contains the tag of a volume descriptor
     */
    public static boolean isIso9660Image (final File file)
    {
        try (final RandomAccessFile raf = new RandomAccessFile (file, "r"))
        {
            final long position = (long) FIRST_DESCRIPTOR * SECTOR;
            if (raf.length () < position + SECTOR)
                return false;
            final byte [] data = new byte [1 + TAG.length ()];
            raf.seek (position);
            raf.readFully (data);
            return hasTag (data);
        }
        catch (final IOException _)
        {
            return false;
        }
    }


    /**
     * Get the root directory.
     *
     * @return The entry of the root directory
     */
    public Entry getRoot ()
    {
        return this.root;
    }


    /**
     * Get the content of a directory.
     *
     * @param directory The entry of the directory
     * @return The files and directories in the order in which they are stored
     * @throws IOException Could not read the directory
     */
    public List<Entry> list (final Entry directory) throws IOException
    {
        if (!directory.isDirectory ())
            throw new IOException ("Not a directory: " + directory.name ());

        final byte [] data = this.read (directory);
        final List<Entry> entries = new ArrayList<> ();
        int offset = 0;
        while (offset < data.length)
        {
            final int length = data[offset] & 0xFF;
            // A record does not cross a sector, the rest of the sector is filled with zeros
            if (length == 0)
            {
                offset = (offset / SECTOR + 1) * SECTOR;
                continue;
            }
            if (length < MIN_RECORD_SIZE || offset + length > data.length)
                throw new IOException ("Damaged directory: " + directory.name ());

            // The first 2 entries are the directory itself and its parent directory (0 and 1)
            final int nameLength = data[offset + 32] & 0xFF;
            if (nameLength != 1 || (data[offset + 33] & 0xFF) > 1)
                entries.add (this.readEntry (data, offset));
            offset += length;
        }
        return entries;
    }


    /**
     * Read the content of a file or directory.
     *
     * @param entry The entry of the file
     * @return The content
     * @throws IOException Could not read the content or the image is too short
     */
    public byte [] read (final Entry entry) throws IOException
    {
        try (final RandomAccessFile raf = new RandomAccessFile (this.file, "r"))
        {
            if (entry.size () > Integer.MAX_VALUE - 16L || entry.position () + entry.size () > raf.length ())
                throw new IOException ("The CD-ROM image is too short.");
            final byte [] data = new byte [(int) entry.size ()];
            raf.seek (entry.position ());
            raf.readFully (data);
            return data;
        }
    }


    /**
     * Read the primary volume descriptor.
     *
     * @return The content of the descriptor
     * @throws IOException Could not read or there is no primary volume descriptor
     */
    private byte [] readPrimaryDescriptor () throws IOException
    {
        try (final RandomAccessFile raf = new RandomAccessFile (this.file, "r"))
        {
            for (int i = 0; i < MAX_DESCRIPTORS; i++)
            {
                final long position = (long) (FIRST_DESCRIPTOR + i) * SECTOR;
                if (position + SECTOR > raf.length ())
                    break;
                final byte [] data = new byte [SECTOR];
                raf.seek (position);
                raf.readFully (data);
                final int type = data[0] & 0xFF;
                if (!hasTag (data) || type == TYPE_TERMINATOR)
                    break;
                if (type == TYPE_PRIMARY)
                    return data;
            }
        }
        throw new IOException ("Not an ISO 9660 image.");
    }


    /**
     * Read a directory record.
     *
     * @param data The data which contains the record
     * @param offset The offset of the record
     * @return The entry
     * @throws IOException The name is not a part of the data
     */
    private Entry readEntry (final byte [] data, final int offset) throws IOException
    {
        final int nameLength = data[offset + 32] & 0xFF;
        if (offset + 33 + nameLength > data.length)
            throw new IOException ("Damaged directory record.");

        String name = new String (data, offset + 33, nameLength, StandardCharsets.ISO_8859_1);
        final int version = name.indexOf (';');
        if (version >= 0)
            name = name.substring (0, version);
        if (name.endsWith ("."))
            name = name.substring (0, name.length () - 1);

        // The extended attributes are stored in front of the content
        final long block = readInt32 (data, offset + 2) + (data[offset + 1] & 0xFF);
        final boolean isDirectory = (data[offset + 25] & FLAG_DIRECTORY) != 0;
        return new Entry (name, isDirectory, block * this.blockSize, readInt32 (data, offset + 10));
    }


    /**
     * Test if a volume descriptor starts with the tag.
     *
     * @param descriptor The (start of the) descriptor
     * @return True if the tag is present
     */
    private static boolean hasTag (final byte [] descriptor)
    {
        return TAG.equals (new String (descriptor, 1, TAG.length (), StandardCharsets.US_ASCII));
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
        return data[offset] & 0xFFL | (data[offset + 1] & 0xFFL) << 8 | (data[offset + 2] & 0xFFL) << 16 | (data[offset + 3] & 0xFFL) << 24;
    }
}
