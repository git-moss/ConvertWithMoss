// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.iso9660;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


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
    private static final int    TYPE_SUPPLEMENTARY = 2;
    private static final int    TYPE_TERMINATOR    = 255;
    private static final int    OFFSET_ESCAPE      = 88;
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


    private final File    file;
    private final int     blockSize;
    private final boolean hasLongNames;
    private final Entry   root;


    /**
     * Constructor. Uses the short names of the files.
     *
     * @param file The image file
     * @throws IOException Could not read the file or it is not an ISO 9660 image
     */
    public Iso9660Image (final File file) throws IOException
    {
        this (file, false);
    }


    /**
     * Constructor.
     *
     * @param file The image file
     * @param preferLongNames If true, the long names of the files are used if the image contains
     *            them (Joliet extension)
     * @throws IOException Could not read the file or it is not an ISO 9660 image
     */
    public Iso9660Image (final File file, final boolean preferLongNames) throws IOException
    {
        this.file = file;

        final Optional<byte []> longNamesDescriptor = preferLongNames ? this.readDescriptor (TYPE_SUPPLEMENTARY) : Optional.empty ();
        this.hasLongNames = longNamesDescriptor.isPresent ();
        final byte [] descriptor = this.hasLongNames ? longNamesDescriptor.get () : this.readDescriptor (TYPE_PRIMARY).orElseThrow (() -> new IOException ("Not an ISO 9660 image."));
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
     * Write the content of a file of the image into a file. In contrast to {@link #read(Entry)} the
     * content is not loaded into memory.
     *
     * @param entry The entry of the file
     * @param destinationFile The file to write
     * @throws IOException Could not read or write the content or the image is too short
     */
    public void extract (final Entry entry, final File destinationFile) throws IOException
    {
        try (final FileInputStream in = new FileInputStream (this.file); final FileOutputStream out = new FileOutputStream (destinationFile); final FileChannel source = in.getChannel (); final FileChannel destination = out.getChannel ())
        {
            if (entry.position () + entry.size () > this.file.length ())
                throw new IOException ("The CD-ROM image is too short.");
            long position = entry.position ();
            long remaining = entry.size ();
            while (remaining > 0)
            {
                final long count = source.transferTo (position, remaining, destination);
                if (count <= 0)
                    throw new IOException ("Could not read the CD-ROM image.");
                position += count;
                remaining -= count;
            }
        }
    }


    /**
     * Read the first volume descriptor of the given type.
     *
     * @param descriptorType The type of the descriptor. A supplementary one is only returned if it
     *            contains long names
     * @return The content of the descriptor, empty if there is none
     * @throws IOException Could not read
     */
    private Optional<byte []> readDescriptor (final int descriptorType) throws IOException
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
                if (type == descriptorType && (type == TYPE_PRIMARY || isJoliet (data)))
                    return Optional.of (data);
            }
        }
        return Optional.empty ();
    }


    /**
     * Test if a supplementary volume descriptor contains long names, which is identified by the
     * escape sequences of UCS-2 (level 1 to 3).
     *
     * @param descriptor The descriptor
     * @return True if the names are stored in UCS-2
     */
    private static boolean isJoliet (final byte [] descriptor)
    {
        if (descriptor[OFFSET_ESCAPE] != '%' || descriptor[OFFSET_ESCAPE + 1] != '/')
            return false;
        final byte level = descriptor[OFFSET_ESCAPE + 2];
        return level == '@' || level == 'C' || level == 'E';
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

        String name = new String (data, offset + 33, nameLength, this.hasLongNames ? StandardCharsets.UTF_16BE : StandardCharsets.ISO_8859_1);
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
