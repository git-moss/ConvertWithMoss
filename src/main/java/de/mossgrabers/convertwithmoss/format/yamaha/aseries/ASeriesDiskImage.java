// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import de.mossgrabers.convertwithmoss.core.INotifier;


/**
 * The file system of the hard disks of the Yamaha A4000/A5000 ('SFS'), which the DISK-Format
 * command writes and which is the only kind of disk the sampler saves to. All numbers are
 * big-endian.
 * <ul>
 * <li>Sector 0 and 1: the disk header ('YAMAHA_dev3', the number of sectors of the disk at 0xA0 and
 * 8 partitions at 0xA8: the first sector and the number of sectors, 0 if not used).</li>
 * <li>Sector 2: the ID of the disk (8 hex digits). The sampler mounts only one of several disks
 * which have the same ID, therefore each disk needs its own.</li>
 * <li>A partition starts with 2 copies of its header (partition sector +0 and +2: 'YAMAHA_dev3',
 * the name of the partition at 0x40, its size in 1KB blocks at 0x90, the block of the 2nd bitmap at
 * 0x9C, the block of the inode table at 0xA4 and its number of sectors at 0x11C). Blocks are 1KB
 * and counted from the start of the partition.</li>
 * <li>2 copies of the block bitmap (blocks 2 and 2 + B, B = blocks / 8192 rounded up): bit b, MSB
 * first, is set if block b is in use.</li>
 * <li>The inode table: 358 blocks, each with 14 inodes of 72 bytes: the number of extents (2
 * bytes), the number of blocks, the size, 4 extents (first block, number of blocks, number of
 * bytes), 8 bytes 0xFF, the mode (0x94 directory, 0x9E file, 0xBE large file), 'dir' or 0 and the
 * link count. If a file has more than 4 extents, all of them are listed in the block which the
 * first extent points to. Inode 0 is 'sfserram', inode 1 the root directory and inode 2
 * 'sfserrlog'.</li>
 * <li>Directories: 32 byte entries (32, the length of the name + 1, the inode, the name).</li>
 * </ul>
 * The root directory contains the volumes, each volume the folders SMPL, SBNK, SBAC, SEQU and PROG
 * with one file for each object.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesDiskImage
{
    /** The tag at the start of a disk and of each partition. */
    public static final String        DISK_TAG           = "YAMAHA_dev3";

    private static final int          SECTOR             = 512;
    private static final int          BLOCK              = 1024;
    private static final int          INODE_TABLE_BLOCKS = 358;
    private static final int          INODES_PER_BLOCK   = 14;
    private static final int          INODE_SIZE         = 72;
    private static final int          MAX_INODES         = INODE_TABLE_BLOCKS * INODES_PER_BLOCK;
    /** The inode of the root directory, the inodes 0 to 2 are used by the file system. */
    private static final int          INODE_ROOT         = 1;
    private static final int          FIRST_FREE_INODE   = 3;
    private static final int          MODE_DIRECTORY     = 0x94;
    private static final int          MODE_FILE          = 0x9E;
    private static final int          MODE_LARGE_FILE    = 0xBE;
    /** The number of extents which are stored in an inode. */
    private static final int          INODE_EXTENTS      = 4;
    /** The number of extents which fit into a block with a list of extents. */
    private static final int          BLOCK_EXTENTS      = (BLOCK - 12) / 12;
    private static final int          FIRST_PARTITION    = 3;
    private static final int          MAX_PARTITIONS     = 8;

    /**
     * The largest disk which is written, in MB. A partition has at most 1GB, the disks are written
     * with one partition.
     */
    private static final int          MAX_DISK_MB        = 1024;
    private static final int          BLOCKS_PER_MB      = 1024;

    // The non-zero bytes of the disk and partition headers which the DISK-Format command of the
    // A4000 wrote onto a 64MB disk (offset, bytes), the size fields are set for the disk to write
    private static final Object [] [] DISK_HEADER        =
    {
        {
            Integer.valueOf (0),
            "59414d4148415f64657633"
        },
        {
            Integer.valueOf (129),
            "01000000320000000001551d8400000000000000010000001d0000000002000002"
        },
        {
            Integer.valueOf (171),
            "030001fffd"
        }
    };
    private static final Object [] [] PARTITION_HEADER   =
    {
        {
            Integer.valueOf (0),
            "59414d4148415f64657633"
        },
        {
            Integer.valueOf (131),
            "02000000c8ffffffffffffffff0000fffe00000002000000020000000a000013940000001200000166"
        },
        {
            Integer.valueOf (263),
            "0300001388000002000000000200000000000000030001fffd00000400000320000017ab4a01529f34001aa5400152a3fc00000002000000c800001388016f5bf0000000000002000001529fa0000000000152a3fc"
        },
        {
            Integer.valueOf (356),
            "0152a3fc0000000800000400000aa30e01529f78000000030001fffd001aa5400152a3fc00001388000004"
        },
        {
            Integer.valueOf (419),
            "02"
        },
        {
            Integer.valueOf (437),
            "0a9f760152a22400170910000001010154d6b3000000240154d6b30019222001529fec01190001000000000018000001529fb400000002000000c8000004"
        }
    };

    private static final String []    VOLUME_FOLDERS     = ASeriesVolume.FOLDERS;


    /**
     * Private constructor for utility class.
     */
    private ASeriesDiskImage ()
    {
        // Intentionally empty
    }


    /**
     * Test if a file is a disk image of the A4000/A5000.
     *
     * @param file The file
     * @return True if it starts with the tag of the disk header
     */
    public static boolean isDiskImage (final File file)
    {
        try (final RandomAccessFile raf = new RandomAccessFile (file, "r"))
        {
            if (raf.length () < 16 * SECTOR)
                return false;
            final byte [] tag = new byte [DISK_TAG.length ()];
            raf.readFully (tag);
            return DISK_TAG.equals (new String (tag, StandardCharsets.US_ASCII));
        }
        catch (final IOException _)
        {
            return false;
        }
    }


    /**
     * Read the volumes of all partitions of a disk image. The content of the files is read when it
     * is needed, therefore a damaged file has no effect on the others. A damaged directory or
     * partition is logged and skipped.
     *
     * @param file The disk image
     * @param notifier Where to report errors
     * @return The volumes
     * @throws IOException Could not read the image
     */
    public static List<ASeriesVolume> readVolumes (final File file, final INotifier notifier) throws IOException
    {
        final List<ASeriesVolume> volumes = new ArrayList<> ();
        try (final RandomAccessFile raf = new RandomAccessFile (file, "r"))
        {
            final long numSectors = raf.length () / SECTOR;
            // There can be a gap between the partitions, their positions are only known from the
            // table
            for (int i = 0; i < MAX_PARTITIONS; i++)
            {
                final long partition = readInt (raf, SECTOR + 0xA8L + 8L * i);
                if (partition == 0)
                    continue;
                if (partition + 8 >= numSectors)
                {
                    notifier.logError ("IDS_ASERIES_PARTITION_OUTSIDE", Integer.toString (i + 1));
                    continue;
                }
                final byte [] header = read (raf, (partition + 2) * SECTOR, SECTOR);
                if (!DISK_TAG.equals (new String (header, 0, DISK_TAG.length (), StandardCharsets.US_ASCII)))
                {
                    notifier.logError ("IDS_ASERIES_PARTITION_BROKEN", Integer.toString (i + 1));
                    continue;
                }
                final Partition p = new Partition (file, partition, ASeriesFile.readInt32 (header, 0x90), ASeriesFile.readInt32 (header, 0xA4));
                final String partitionName = ASeriesFile.readName (header, 0x40, 16);
                for (final DirEntry entry: p.list (raf, new DirEntry (partitionName, INODE_ROOT), notifier))
                    volumes.add (p.readVolume (raf, entry, partitionName, notifier));
            }
        }
        return volumes;
    }


    /**
     * Test if volumes fit on one disk, which is limited by the number of files and by the size.
     *
     * @param volumes The volumes
     * @return True if they fit
     * @throws IOException Could not read the content of a file
     */
    public static boolean fitsOnDisk (final List<ASeriesVolume> volumes) throws IOException
    {
        int numInodes = FIRST_FREE_INODE;
        for (final ASeriesVolume volume: volumes)
        {
            numInodes += 1 + VOLUME_FOLDERS.length;
            for (final String folder: VOLUME_FOLDERS)
                numInodes += volume.getFiles (folder).size ();
        }
        return numInodes <= MAX_INODES && calculateSize (volumes) <= MAX_DISK_MB;
    }


    /**
     * Calculate the size of the disk which the volumes need.
     *
     * @param volumes The volumes
     * @return The size in MB
     * @throws IOException Could not read the content of a file
     */
    private static long calculateSize (final List<ASeriesVolume> volumes) throws IOException
    {
        long numBlocks = roundToBlocks (volumes.size () * 32L + 128);
        for (final ASeriesVolume volume: volumes)
        {
            numBlocks += roundToBlocks (VOLUME_FOLDERS.length * 32L + 64);
            for (final String folder: VOLUME_FOLDERS)
            {
                final Map<String, ASeriesVolume.FileReader> files = volume.getFiles (folder);
                numBlocks += roundToBlocks (files.size () * 32L + 64);
                for (final ASeriesVolume.FileReader content: files.values ())
                    numBlocks += roundToBlocks (content.read ().length);
            }
        }
        // The inode table, the bitmaps and the headers need less than 1MB
        return 1 + Math.ceilDiv (numBlocks, BLOCKS_PER_MB);
    }


    /**
     * Write volumes into a new disk image with one partition. The disk is as small as possible with
     * some free space (1MB and 1/16 of the size) for changes on the device.
     *
     * @param file The file to write
     * @param partitionName The name of the partition
     * @param volumes The volumes to write, which must fit on a disk
     * @throws IOException Could not write the image
     */
    public static void writeVolumes (final File file, final String partitionName, final List<ASeriesVolume> volumes) throws IOException
    {
        final long size = calculateSize (volumes);
        final int diskMB = (int) Math.min (size + 1 + size / 16, MAX_DISK_MB);
        try (final Builder builder = new Builder (file, diskMB, partitionName))
        {
            final int [] volumeInodes = new int [volumes.size ()];
            final List<String> volumeNames = new ArrayList<> ();
            for (int i = 0; i < volumes.size (); i++)
            {
                final ASeriesVolume volume = volumes.get (i);
                final List<String> folderNames = new ArrayList<> ();
                final int [] folderInodes = new int [VOLUME_FOLDERS.length];
                for (int f = 0; f < VOLUME_FOLDERS.length; f++)
                {
                    final Map<String, ASeriesVolume.FileReader> files = volume.getFiles (VOLUME_FOLDERS[f]);
                    final List<String> names = new ArrayList<> ();
                    final int [] inodes = new int [files.size ()];
                    int index = 0;
                    for (final Map.Entry<String, ASeriesVolume.FileReader> e: files.entrySet ())
                    {
                        names.add (padName (e.getKey ()));
                        inodes[index++] = builder.writeFile (e.getValue ().read ());
                    }
                    folderNames.add (VOLUME_FOLDERS[f]);
                    folderInodes[f] = builder.writeDirectory (names, inodes, 2, false);
                }
                volumeNames.add (padName (volume.getName ()));
                volumeInodes[i] = builder.writeDirectory (folderNames, folderInodes, 2 + VOLUME_FOLDERS.length, false);
            }
            builder.writeDirectory (volumeNames, volumeInodes, 2 + volumeNames.size (), true);
        }
    }


    /**
     * Pad a name with spaces to the length of an object name, like the device stores it in a
     * directory.
     *
     * @param name The name
     * @return The padded name
     */
    private static String padName (final String name)
    {
        final StringBuilder sb = new StringBuilder (ASeriesFile.toDeviceName (name, ASeriesFile.NAME_LENGTH));
        while (sb.length () < ASeriesFile.NAME_LENGTH)
            sb.append (' ');
        return sb.toString ();
    }


    /**
     * Get the number of blocks which are allocated for a file or directory. Space is allocated in
     * units of 2 blocks, at least one unit is used.
     *
     * @param size The size in bytes
     * @return The number of blocks
     */
    private static long roundToBlocks (final long size)
    {
        return Math.max (2, (size + 2047) / 2048 * 2);
    }


    /**
     * Read an unsigned 32-bit integer (big-endian).
     *
     * @param raf The disk image
     * @param position The position in bytes from the start of the image
     * @return The value
     * @throws IOException Could not read or the image is too short
     */
    private static long readInt (final RandomAccessFile raf, final long position) throws IOException
    {
        return ASeriesFile.readInt32 (read (raf, position, 4), 0) & 0xFFFFFFFFL;
    }


    /**
     * Read a number of bytes.
     *
     * @param raf The disk image
     * @param position The position in bytes from the start of the image
     * @param length The number of bytes to read
     * @return The bytes
     * @throws IOException Could not read or the image is too short
     */
    private static byte [] read (final RandomAccessFile raf, final long position, final int length) throws IOException
    {
        final byte [] data = new byte [length];
        read (raf, position, data, 0, length);
        return data;
    }


    /**
     * Read a number of bytes into an array.
     *
     * @param raf The disk image
     * @param position The position in bytes from the start of the image
     * @param data The array to fill
     * @param offset The offset in the array at which to store the first byte
     * @param length The number of bytes to read
     * @throws IOException Could not read or the image is too short
     */
    private static void read (final RandomAccessFile raf, final long position, final byte [] data, final int offset, final int length) throws IOException
    {
        if (position + length > raf.length ())
            throw new IOException ("The disk image is too short.");
        raf.seek (position);
        raf.readFully (data, offset, length);
    }


    /**
     * An entry of a directory.
     *
     * @param name The name of the file or directory
     * @param inode The number of its inode
     */
    private record DirEntry (String name, int inode)
    {
    }


    /**
     * An inode, which describes a file or directory.
     *
     * @param size The size in bytes
     * @param extents The 4 extents: the first block, the number of blocks and the number of bytes
     *            of each
     * @param numExtents The number of extents of the file. If there are more than 4, the first
     *            extent points to a list with all of them
     * @param mode The mode, e.g. MODE_DIRECTORY or MODE_FILE
     */
    private record Inode (long size, long [] [] extents, int numExtents, int mode)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final Inode other = (Inode) obj;
            return this.size == other.size && this.numExtents == other.numExtents && this.mode == other.mode && Arrays.deepEquals (this.extents, other.extents);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            final int result = Objects.hash (Long.valueOf (this.size), Integer.valueOf (this.numExtents), Integer.valueOf (this.mode));
            return 31 * result + Arrays.deepHashCode (this.extents);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Inode [size=" + this.size + ", extents=" + Arrays.deepToString (this.extents) + ", numExtents=" + this.numExtents + ", mode=" + this.mode + "]";
        }
    }


    /**
     * A partition of a disk image which is read.
     */
    private static class Partition
    {
        private final File file;
        private final long firstSector;
        private final long numBlocks;
        private final long inodeTable;


        /**
         * Constructor.
         *
         * @param file The disk image
         * @param firstSector The first sector of the partition
         * @param numBlocks The size of the partition in blocks
         * @param inodeTable The first block of the inode table
         */
        Partition (final File file, final long firstSector, final long numBlocks, final long inodeTable)
        {
            this.file = file;
            this.firstSector = firstSector;
            this.numBlocks = numBlocks & 0xFFFFFFFFL;
            this.inodeTable = inodeTable & 0xFFFFFFFFL;
        }


        /**
         * Get the position of a block of the partition.
         *
         * @param block The number of the block, counted from the start of the partition
         * @return The position in bytes from the start of the image
         */
        private long blockPosition (final long block)
        {
            return (this.firstSector + 2 * block) * SECTOR;
        }


        /**
         * Read an inode from the inode table.
         *
         * @param raf The disk image
         * @param number The number of the inode
         * @return The inode
         * @throws IOException Could not read or the number is out of range
         */
        Inode readInode (final RandomAccessFile raf, final int number) throws IOException
        {
            if (number < 0 || number >= MAX_INODES)
                throw new IOException ("Inode out of range: " + number);
            final long position = this.blockPosition (this.inodeTable + number / INODES_PER_BLOCK) + (long) INODE_SIZE * (number % INODES_PER_BLOCK);
            final byte [] data = read (raf, position, INODE_SIZE);
            final long [] [] extents = new long [INODE_EXTENTS] [3];
            for (int k = 0; k < INODE_EXTENTS; k++)
                readExtent (data, 10 + 12 * k, extents[k]);
            return new Inode (ASeriesFile.readInt32 (data, 6) & 0xFFFFFFFFL, extents, ASeriesFile.readUnsigned16 (data, 0), data[0x42] & 0xFF);
        }


        /**
         * Read an extent.
         *
         * @param data The data which contains the extent
         * @param offset The offset of the extent
         * @param extent Where to store the first block, the number of blocks and the number of
         *            bytes
         */
        private static void readExtent (final byte [] data, final int offset, final long [] extent)
        {
            for (int j = 0; j < extent.length; j++)
                extent[j] = ASeriesFile.readInt32 (data, offset + 4 * j) & 0xFFFFFFFFL;
        }


        /**
         * Read the content of a file or directory.
         *
         * @param raf The disk image
         * @param number The number of its inode
         * @return The content
         * @throws IOException Could not read or the inode is damaged
         */
        byte [] readFile (final RandomAccessFile raf, final int number) throws IOException
        {
            final Inode inode = this.readInode (raf, number);

            // Check the extents first, the size of a damaged inode might be anything
            final long [] [] extents = this.getExtents (raf, inode);
            long missing = inode.size;
            for (int i = 0; i < extents.length && missing > 0; i++)
            {
                if (extents[i][0] + extents[i][1] > this.numBlocks || extents[i][2] > extents[i][1] * BLOCK)
                    throw new IOException ("Extent out of range in inode " + number + ".");
                missing -= extents[i][2];
            }
            if (missing > 0 || inode.size > Math.min (raf.length (), Integer.MAX_VALUE - 16L))
                throw new IOException ("The extents of inode " + number + " do not match the size of the file.");

            final byte [] data = new byte [(int) inode.size];
            int pos = 0;
            for (int i = 0; i < extents.length && pos < data.length; i++)
            {
                final int length = (int) Math.min (extents[i][2], (long) data.length - pos);
                read (raf, this.blockPosition (extents[i][0]), data, pos, length);
                pos += length;
            }
            return data;
        }


        /**
         * Get the extents of a file. Up to 4 extents are stored in the inode. More are stored in a
         * list, which the first extent of the inode points to. The list consists of one or more
         * blocks: the number of extents in this block, 4 bytes, the next block of the list (0 if it
         * is the last one), then the extents (first block, number of blocks, number of bytes).
         *
         * @param raf The disk image
         * @param inode The inode of the file
         * @return The extents
         * @throws IOException Could not read the list or it is damaged
         */
        private long [] [] getExtents (final RandomAccessFile raf, final Inode inode) throws IOException
        {
            if (inode.numExtents <= INODE_EXTENTS)
                return Arrays.copyOf (inode.extents, inode.numExtents);

            final long [] [] extents = new long [inode.numExtents] [3];
            long block = inode.extents[0][0];
            int pos = 0;
            while (pos < extents.length)
            {
                if (block <= 0 || block >= this.numBlocks)
                    throw new IOException ("The block with the extents is out of range.");
                final byte [] data = read (raf, this.blockPosition (block), BLOCK);
                // Each block adds at least 1 extent, therefore a loop in the list always ends
                final int count = ASeriesFile.readInt32 (data, 0);
                if (count <= 0 || count > Math.min (BLOCK_EXTENTS, extents.length - pos))
                    throw new IOException ("Invalid number of extents: " + count);
                for (int k = 0; k < count; k++)
                    readExtent (data, 12 + 12 * k, extents[pos + k]);
                pos += count;
                block = ASeriesFile.readInt32 (data, 8) & 0xFFFFFFFFL;
            }
            return extents;
        }


        /**
         * List the entries of a directory.
         *
         * @param raf The disk image
         * @param directory The entry of the directory
         * @param notifier Where to report a damaged directory
         * @return The entries, empty if the directory is damaged
         */
        List<DirEntry> list (final RandomAccessFile raf, final DirEntry directory, final INotifier notifier)
        {
            final List<DirEntry> entries = new ArrayList<> ();
            try
            {
                if (this.readInode (raf, directory.inode).mode != MODE_DIRECTORY)
                    throw new IOException ("Not a directory.");
                final byte [] data = this.readFile (raf, directory.inode);
                for (int offset = 0; offset + 32 <= data.length; offset += 32)
                {
                    final int nameLength = ASeriesFile.readUnsigned16 (data, offset + 2);
                    if (nameLength < 2 || nameLength > 25)
                        continue;
                    final String name = ASeriesFile.readName (data, offset + 8, nameLength - 1);
                    if (".".equals (name) || "..".equals (name) || name.startsWith ("sfserr"))
                        continue;
                    entries.add (new DirEntry (name, ASeriesFile.readInt32 (data, offset + 4)));
                }
            }
            catch (final IOException ex)
            {
                notifier.logError ("IDS_ASERIES_BROKEN_FILE", directory.name, ex.getMessage ());
            }
            return entries;
        }


        /**
         * Read the directories of a volume. The content of its files is only read when it is
         * needed.
         *
         * @param raf The disk image
         * @param volumeEntry The directory entry of the volume
         * @param partitionName The name of the partition
         * @param notifier Where to report damaged directories
         * @return The volume
         */
        ASeriesVolume readVolume (final RandomAccessFile raf, final DirEntry volumeEntry, final String partitionName, final INotifier notifier)
        {
            final ASeriesVolume volume = new ASeriesVolume (volumeEntry.name, partitionName);
            for (final DirEntry folder: this.list (raf, volumeEntry, notifier))
                // The SU700 stores the list of its songs next to the folders
                if (this.isFile (raf, folder))
                    volume.addFile (ASeriesVolume.NO_FOLDER, folder.name, this.createReader (folder));
                else
                    for (final DirEntry entry: this.list (raf, folder, notifier))
                        volume.addFile (folder.name, entry.name, this.createReader (entry));
            return volume;
        }


        /**
         * Test if a directory entry is a file.
         *
         * @param raf The disk image
         * @param entry The directory entry
         * @return True if it is a file, false if it is a directory or damaged
         */
        private boolean isFile (final RandomAccessFile raf, final DirEntry entry)
        {
            try
            {
                final int mode = this.readInode (raf, entry.inode).mode;
                return mode == MODE_FILE || mode == MODE_LARGE_FILE;
            }
            catch (final IOException _)
            {
                return false;
            }
        }


        /**
         * Create a reader for the content of a file.
         *
         * @param entry The directory entry of the file
         * @return The reader
         */
        private ASeriesVolume.FileReader createReader (final DirEntry entry)
        {
            return () -> {
                try (final RandomAccessFile in = new RandomAccessFile (this.file, "r"))
                {
                    return this.readFile (in, entry.inode);
                }
            };
        }
    }


    /**
     * Builds a disk image with one partition. The audio is written directly into the file, the
     * bitmaps and the inode table are kept in memory and written at the end.
     */
    private static class Builder implements AutoCloseable
    {
        private final RandomAccessFile   raf;
        private final int                numBlocks;
        private final int                bitmapBlocks;
        private final int                bitmap2;
        private final int                inodeTable;
        private final byte []            bitmap;
        private final byte []            inodes;
        private final Map<Integer, Long> directoryOffsets = new HashMap<> ();
        private int                      nextBlock;
        private int                      nextInode        = FIRST_FREE_INODE;


        /**
         * Constructor. Creates the image and writes the headers of the disk and the partition.
         *
         * @param file The file to write, an existing one is overwritten
         * @param diskMB The size of the disk in MB
         * @param partitionName The name of the partition
         * @throws IOException Could not write
         */
        Builder (final File file, final int diskMB, final String partitionName) throws IOException
        {
            final int numSectors = diskMB * 2048;
            this.raf = new RandomAccessFile (file, "rw");
            this.raf.setLength (0);
            this.raf.setLength ((long) numSectors * SECTOR);

            final int partitionSectors = numSectors - FIRST_PARTITION;
            this.numBlocks = partitionSectors / 2;
            this.bitmapBlocks = (this.numBlocks + 8191) / 8192;
            this.bitmap2 = 2 + this.bitmapBlocks;
            this.inodeTable = this.bitmap2 + this.bitmapBlocks;
            this.bitmap = new byte [this.bitmapBlocks * BLOCK];
            this.inodes = new byte [INODE_TABLE_BLOCKS * BLOCK];

            final byte [] diskHeader = new byte [SECTOR];
            writeRuns (diskHeader, DISK_HEADER);
            ASeriesFile.writeInt32 (diskHeader, 0xA0, numSectors);
            ASeriesFile.writeInt32 (diskHeader, 0xA8, FIRST_PARTITION);
            ASeriesFile.writeInt32 (diskHeader, 0xAC, partitionSectors);
            this.writeAt (0, diskHeader);
            this.writeAt (SECTOR, diskHeader);
            this.writeAt (2L * SECTOR, String.format ("%08x", Integer.valueOf (new SecureRandom ().nextInt ())).getBytes (StandardCharsets.US_ASCII));

            final byte [] partitionHeader = new byte [SECTOR];
            writeRuns (partitionHeader, PARTITION_HEADER);
            ASeriesFile.writeName (partitionHeader, 0x40, 16, partitionName.isBlank () ? "New Partition" : partitionName);
            ASeriesFile.writeInt32 (partitionHeader, 0x90, this.numBlocks);
            ASeriesFile.writeInt32 (partitionHeader, 0x9C, this.bitmap2);
            ASeriesFile.writeInt32 (partitionHeader, 0xA4, this.inodeTable);
            ASeriesFile.writeInt32 (partitionHeader, 0x11C, partitionSectors);
            ASeriesFile.writeInt32 (partitionHeader, 0x14C, numSectors);
            ASeriesFile.writeInt32 (partitionHeader, 0x17C, partitionSectors);
            this.writeAt ((long) FIRST_PARTITION * SECTOR, partitionHeader);
            this.writeAt ((long) (FIRST_PARTITION + 2) * SECTOR, partitionHeader);

            // Inode 0 'sfserram' with one bit per block; inode 2 'sfserrlog' is empty, its
            // flag is set to 1 since the disk contains files (otherwise the A4000 hangs when it
            // lists the disk); the root (inode 1) is written last when its size is known
            this.nextBlock = this.inodeTable + INODE_TABLE_BLOCKS;
            final int ramStart = this.allocate (this.bitmapBlocks);
            this.writeInode (0, this.bitmapBlocks, Math.ceilDiv (this.numBlocks, 8), ramStart, MODE_DIRECTORY, 1);
            this.writeInode (2, 0, 0, 0, MODE_DIRECTORY, 1);
        }


        /**
         * Set the non-zero bytes of a header.
         *
         * @param data The header to fill
         * @param runs The runs of bytes: the offset (Integer) and the bytes as a hex string of each
         */
        private static void writeRuns (final byte [] data, final Object [] [] runs)
        {
            for (final Object [] run: runs)
            {
                final byte [] bytes = ASeriesFile.fromHex ((String) run[1]);
                System.arraycopy (bytes, 0, data, ((Integer) run[0]).intValue (), bytes.length);
            }
        }


        /**
         * Write data at a position of the image.
         *
         * @param position The position in bytes from the start of the image
         * @param data The data to write
         * @throws IOException Could not write
         */
        private void writeAt (final long position, final byte [] data) throws IOException
        {
            this.raf.seek (position);
            this.raf.write (data);
        }


        /**
         * Get the position of a block of the partition.
         *
         * @param block The number of the block, counted from the start of the partition
         * @return The position in bytes from the start of the image
         */
        private static long blockPosition (final int block)
        {
            return (FIRST_PARTITION + 2L * block) * SECTOR;
        }


        /**
         * Allocate the next free blocks and mark them as used in the bitmap.
         *
         * @param blocks The number of blocks
         * @return The first of the blocks
         * @throws IOException There are not enough free blocks
         */
        private int allocate (final int blocks) throws IOException
        {
            final int start = this.nextBlock;
            if (start + blocks > this.numBlocks)
                throw new IOException ("Disk full.");
            for (int b = start; b < start + blocks; b++)
                this.bitmap[b / 8] |= (byte) (0x80 >> b % 8);
            this.nextBlock += blocks;
            return start;
        }


        /**
         * Set an inode with one extent in the inode table.
         *
         * @param number The number of the inode
         * @param blocks The number of allocated blocks, 0 if there is no content
         * @param size The size of the content in bytes
         * @param start The first block of the content
         * @param mode The mode, MODE_DIRECTORY or MODE_FILE
         * @param links The link count
         */
        private void writeInode (final int number, final int blocks, final int size, final int start, final int mode, final int links)
        {
            final int tableOffset = number / INODES_PER_BLOCK * BLOCK;
            ASeriesFile.writeUnsigned16 (this.inodes, tableOffset, 1);
            final int offset = tableOffset + 2 + INODE_SIZE * (number % INODES_PER_BLOCK);
            ASeriesFile.writeInt32 (this.inodes, offset, blocks);
            ASeriesFile.writeInt32 (this.inodes, offset + 4, size);
            if (blocks > 0)
            {
                ASeriesFile.writeInt32 (this.inodes, offset + 8, start);
                ASeriesFile.writeInt32 (this.inodes, offset + 12, blocks);
                ASeriesFile.writeInt32 (this.inodes, offset + 16, size);
            }
            for (int i = 0; i < 8; i++)
                this.inodes[offset + 0x38 + i] = (byte) 0xFF;
            this.inodes[offset + 0x40] = (byte) mode;
            if (mode == MODE_DIRECTORY && number != 0 && number != 2)
            {
                this.inodes[offset + 0x41] = 'd';
                this.inodes[offset + 0x42] = 'i';
                this.inodes[offset + 0x43] = 'r';
            }
            this.inodes[offset + 0x45] = (byte) links;
            this.inodes[offset + 0x47] = 1;
        }


        /**
         * Write a file. It is not part of a directory yet.
         *
         * @param content The content of the file
         * @return The inode of the file
         * @throws IOException Could not write or the disk is full
         */
        int writeFile (final byte [] content) throws IOException
        {
            final int inode = this.nextInode++;
            if (inode >= MAX_INODES)
                throw new IOException ("Too many files for one disk.");
            final int blocks = (int) roundToBlocks (content.length);
            final int start = this.allocate (blocks);
            this.writeAt (blockPosition (start), content);
            this.writeInode (inode, blocks, content.length, start, MODE_FILE, 1);
            return inode;
        }


        /**
         * Write a directory. The inode of the parent is not known yet when the children are
         * written, therefore the '..' entry of the children is set when the parent is written.
         *
         * @param names The names of the entries
         * @param childInodes The inodes of the entries
         * @param links The link count
         * @param isRoot True for the root directory
         * @return The inode of the directory
         * @throws IOException Could not write
         */
        int writeDirectory (final List<String> names, final int [] childInodes, final int links, final boolean isRoot) throws IOException
        {
            final int inode = isRoot ? INODE_ROOT : this.nextInode++;
            if (inode >= MAX_INODES)
                throw new IOException ("Too many files for one disk.");
            final int numEntries = 2 + names.size () + (isRoot ? 2 : 0);
            final int size = numEntries * 32;
            final int blocks = (int) roundToBlocks (size);
            final int start = this.allocate (blocks);
            final byte [] data = new byte [size];
            int index = 0;
            writeEntry (data, 32 * index++, ".", inode);
            writeEntry (data, 32 * index++, "..", 1);
            if (isRoot)
            {
                writeEntry (data, 32 * index++, "sfserrlog", 2);
                writeEntry (data, 32 * index++, "sfserram", 0);
            }
            for (int i = 0; i < names.size (); i++)
            {
                writeEntry (data, 32 * index++, names.get (i), childInodes[i]);
                // Set the parent of a sub-directory
                final Long childOffset = this.directoryOffsets.get (Integer.valueOf (childInodes[i]));
                if (childOffset != null)
                {
                    final byte [] parent = new byte [4];
                    ASeriesFile.writeInt32 (parent, 0, inode);
                    this.writeAt (childOffset.longValue () + 32 + 4, parent);
                }
            }
            final long position = blockPosition (start);
            this.writeAt (position, data);
            this.directoryOffsets.put (Integer.valueOf (inode), Long.valueOf (position));
            this.writeInode (inode, blocks, size, start, MODE_DIRECTORY, links);
            return inode;
        }


        /**
         * Set an entry of a directory.
         *
         * @param data The content of the directory
         * @param offset The offset of the entry
         * @param name The name of the file or directory
         * @param inode The number of its inode
         */
        private static void writeEntry (final byte [] data, final int offset, final String name, final int inode)
        {
            final byte [] bytes = name.getBytes (StandardCharsets.ISO_8859_1);
            final int length = Math.min (bytes.length, 23);
            ASeriesFile.writeUnsigned16 (data, offset, 32);
            ASeriesFile.writeUnsigned16 (data, offset + 2, length + 1);
            ASeriesFile.writeInt32 (data, offset + 4, inode);
            System.arraycopy (bytes, 0, data, offset + 8, length);
        }


        /** {@inheritDoc} */
        @Override
        public void close () throws IOException
        {
            this.writeAt (blockPosition (2), this.bitmap);
            this.writeAt (blockPosition (this.bitmap2), this.bitmap);
            this.writeAt (blockPosition (this.inodeTable), this.inodes);
            this.raf.close ();
        }
    }
}
