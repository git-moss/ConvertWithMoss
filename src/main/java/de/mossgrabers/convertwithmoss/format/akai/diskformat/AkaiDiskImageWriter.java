// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.diskformat;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import de.mossgrabers.tools.ui.Functions;


/**
 * Writes an image of an Akai S1000 or S3000 hard disk resp. CD-ROM. The image consists of
 * partitions which follow each other. Each partition starts with a header which contains its size,
 * a table of its volumes and its file allocation table (FAT), followed by the directories of the
 * volumes and the data of the files. All files are stored in contiguous blocks.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiDiskImageWriter
{
    /** The type of a program file. */
    public static final int      FILE_TYPE_PROGRAM         = 'p';
    /** The type of a sample file. */
    public static final int      FILE_TYPE_SAMPLE          = 's';

    /**
     * The maximum number of partitions which are written. Since the partitions are up to 60MB in
     * size only 9 fit into the maximum size of a disk.
     */
    public static final int      MAX_PARTITIONS            = 9;
    /** The maximum number of volumes in a partition. */
    public static final int      MAX_VOLUMES_PER_PARTITION = 100;
    /**
     * The maximum size of a partition in blocks (60MB). The FAT of the partition header has room
     * for about 7900 blocks, the S1000 and S3000 create partitions of at most 60MB.
     */
    public static final int      MAX_PARTITION_BLOCKS      = 7680;
    /**
     * The maximum size of a disk in blocks (512MB). The samplers cannot access larger disks. All
     * commercial CD-ROMs keep the sum of their partitions at or below this size, which results in
     * e.g. 8 partitions of 60MB and a last one of 4095 blocks or 12 partitions of 40MB and a last
     * one of 4095 blocks.
     */
    public static final int      MAX_DISK_BLOCKS           = 65535;

    /** The sizes of the partitions are rounded up to multiples of 10MB. */
    private static final int     PARTITION_SIZE_STEP       = 1280;
    /** The length of the names of volumes and files. */
    private static final int     NAME_LENGTH               = 12;
    /** The size of an entry in the volume table of a partition. */
    private static final int     VOLUME_ENTRY_SIZE         = 16;
    /** The size of an entry in the directory of a volume. */
    private static final int     FILE_ENTRY_SIZE           = 24;
    /** The offset of the volume table in the partition header. */
    private static final int     VOLUME_TABLE_OFFSET       = 0xCA;
    /** The offset of the checksum in the partition header. */
    private static final int     CHECKSUM_OFFSET           = 0xC6;
    /** The offset of the FAT in the partition header. */
    private static final int     FAT_OFFSET                = 0x70A;
    /** The offset of the S3000 table of all partitions in the header of the first partition. */
    private static final int     PARTITION_TABLE_OFFSET    = 0x4500;
    /** The offset of the S3000 tag names in the partition header. */
    private static final int     TAGS_OFFSET               = 0x4600;
    /** The number of S3000 tags. */
    private static final int     NUMBER_OF_TAGS            = 26;
    /** The offset of the S3000 volume parameters in the last block of a volume directory. */
    private static final int     VOLUME_PARAMETERS_OFFSET  = 0xFD0;

    /** FAT marker of a block which is reserved for the partition header. */
    private static final int     FAT_SYSTEM                = 0x4000;
    /** FAT marker of the last block of a file. */
    private static final int     FAT_END_OF_FILE           = 0xC000;
    /** FAT marker of the last block of an S3000 volume directory. */
    private static final int     FAT_END_OF_DIRECTORY      = 0x8000;

    /** The volume type of an S1000 volume. */
    private static final int     VOLUME_TYPE_S1000         = 1;
    /** The volume type of an S3000 volume. */
    private static final int     VOLUME_TYPE_S3000         = 3;

    /**
     * The parameters of an S3000 volume as stored by the CD3000 on all volumes of its library CD
     * (the meaning of the values is not documented).
     */
    private static final byte [] S3000_VOLUME_PARAMETERS   =
    {
        0x0F,
        0x01,
        0x01,
        0x00,
        0x00,
        0x00,
        0x32,
        0x09,
        0x0C,
        (byte) 0xFF
    };

    /** Bytes 12-15 of a file entry of an S1000 volume. */
    private static final byte [] S1000_FILE_ENTRY_PADDING  =
    {
        0x20,
        0x20,
        0x20,
        0x20
    };

    /** Bytes 12-15 of a file entry of an S3000 volume. */
    private static final byte [] S3000_FILE_ENTRY_PADDING  =
    {
        0x00,
        0x00,
        0x00,
        0x03
    };

    /** The last 2 bytes of a file entry of an S1000 volume (probably the OS version 3.00). */
    private static final byte [] S1000_FILE_ENTRY_END      =
    {
        0x00,
        0x03
    };

    /** The last 2 bytes of a file entry of an S3000 volume. */
    private static final byte [] S3000_FILE_ENTRY_END      =
    {
        0x30,
        0x0A
    };

    private final boolean        isS3000;


    /**
     * A file in a volume.
     *
     * @param name The name of the file, will be converted to the Akai character set and limited to
     *            12 characters
     * @param type The type of the file, see the FILE_TYPE constants
     * @param data The content of the file
     */
    public record AkaiFile (String name, int type, byte [] data)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final AkaiFile other = (AkaiFile) obj;
            return this.type == other.type && Objects.equals (this.name, other.name) && Arrays.equals (this.data, other.data);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            final int result = Objects.hash (this.name, Integer.valueOf (this.type));
            return 31 * result + Arrays.hashCode (this.data);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "AkaiFile [name=" + this.name + ", type=" + this.type + ", data=" + Arrays.toString (this.data) + "]";
        }
    }


    /**
     * A volume which contains programs and samples.
     *
     * @param name The name of the volume, will be converted to the Akai character set and limited
     *            to 12 characters
     * @param files The files of the volume
     */
    public record AkaiVolume (String name, List<AkaiFile> files)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param isS3000 True to write S3000 volumes otherwise S1000 volumes
     */
    public AkaiDiskImageWriter (final boolean isS3000)
    {
        this.isS3000 = isS3000;
    }


    /**
     * Get the maximum number of files (programs and samples) in a volume.
     *
     * @return The maximum number of files
     */
    public int getMaxFilesPerVolume ()
    {
        return this.isS3000 ? 509 : 125;
    }


    /**
     * Get the maximum number of blocks which the files of a volume may occupy, which is the size of
     * a partition without its header and the directory of the volume.
     *
     * @return The number of blocks
     */
    public int getMaxVolumeDataBlocks ()
    {
        return MAX_PARTITION_BLOCKS - this.getNumberOfHeaderBlocks () - this.getNumberOfDirectoryBlocks ();
    }


    /**
     * Calculate the number of blocks which a file occupies.
     *
     * @param numberOfBytes The size of the file in bytes
     * @return The number of blocks
     */
    public static int calculateBlocks (final int numberOfBytes)
    {
        return Math.max (1, (numberOfBytes + AkaiDiskImage.AKAI_BLOCK_SIZE - 1) / AkaiDiskImage.AKAI_BLOCK_SIZE);
    }


    /**
     * Convert a text to the Akai character set. The Akai character set contains only the digits,
     * the upper case letters, the space and the characters '#', '+', '-' and '.'. Lower case
     * letters are converted to upper case, all other characters are replaced by a space.
     *
     * @param text The text to convert
     * @param length The length of the result, the text is padded with spaces resp. truncated
     * @return The text in the Akai character set
     */
    public static byte [] toAkaiText (final String text, final int length)
    {
        final byte [] result = new byte [length];
        for (int i = 0; i < length; i++)
        {
            final char c = i < text.length () ? Character.toUpperCase (text.charAt (i)) : ' ';
            if (c >= '0' && c <= '9')
                result[i] = (byte) (c - '0');
            else if (c >= 'A' && c <= 'Z')
                result[i] = (byte) (c - 'A' + 11);
            else
                result[i] = switch (c)
                {
                    case '#' -> 37;
                    case '+' -> 38;
                    case '-' -> 39;
                    case '.' -> 40;
                    default -> 10;
                };
        }
        return result;
    }


    /**
     * Convert a text to the characters which can be displayed by the sampler, see
     * {@link #toAkaiText(String, int)}.
     *
     * @param text The text to convert
     * @param length The maximum length of the result
     * @return The converted text, trimmed
     */
    public static String toAkaiString (final String text, final int length)
    {
        final byte [] akaiText = toAkaiText (text, length);
        IAkaiImage.akaiToAscii (akaiText, length);
        return new String (akaiText).trim ();
    }


    /**
     * Check if the given volumes fit into one image, which has at most 9 partitions and 512MB.
     *
     * @param volumes The volumes to check
     * @return True if they fit
     * @throws IOException A volume is too large for a partition
     */
    public boolean fitsIntoImage (final List<AkaiVolume> volumes) throws IOException
    {
        return this.calculatePartitionSizes (this.distributeVolumes (volumes)).isPresent ();
    }


    /**
     * Write the image. The volumes are distributed over as many partitions as required. If the
     * writing is cancelled, the incomplete image is deleted.
     *
     * @param outputFile The file to write
     * @param volumes The volumes to write
     * @param isCancelled Is checked regularly while writing to cancel it
     * @return True if the image was written completely, false if it was cancelled
     * @throws IOException Could not write the image or the volumes do not fit into the maximum
     *             number of partitions or the maximum size of a disk
     */
    public boolean write (final File outputFile, final List<AkaiVolume> volumes, final BooleanSupplier isCancelled) throws IOException
    {
        final List<List<AkaiVolume>> partitions = this.distributeVolumes (volumes);
        final Optional<int []> partitionSizesOpt = this.calculatePartitionSizes (partitions);
        if (partitionSizesOpt.isEmpty ())
            throw new IOException (Functions.getMessage ("IDS_S1000_TOO_MANY_PARTITIONS", Integer.toString (MAX_PARTITIONS)));
        final int [] partitionSizes = partitionSizesOpt.get ();

        boolean isComplete = true;
        try (final OutputStream out = new BufferedOutputStream (Files.newOutputStream (outputFile.toPath ())))
        {
            for (int i = 0; i < partitionSizes.length && isComplete; i++)
                isComplete = this.writePartition (out, partitions.get (i), partitionSizes[i], i == 0 ? partitionSizes : null, isCancelled);
        }
        if (!isComplete)
            Files.deleteIfExists (outputFile.toPath ());
        return isComplete;
    }


    /**
     * Distribute the volumes over partitions. A volume is never split between partitions.
     *
     * @param volumes The volumes to distribute
     * @return The volumes of each partition
     * @throws IOException A volume is too large for a partition
     */
    private List<List<AkaiVolume>> distributeVolumes (final List<AkaiVolume> volumes) throws IOException
    {
        final List<List<AkaiVolume>> partitions = new ArrayList<> ();
        List<AkaiVolume> currentPartition = null;
        int usedBlocks = 0;
        for (final AkaiVolume volume: volumes)
        {
            final int volumeBlocks = this.getNumberOfDirectoryBlocks () + calculateDataBlocks (volume);
            if (volumeBlocks > MAX_PARTITION_BLOCKS - this.getNumberOfHeaderBlocks ())
                throw new IOException (Functions.getMessage ("IDS_S1000_VOLUME_TOO_LARGE", volume.name ()));

            if (currentPartition == null || currentPartition.size () >= MAX_VOLUMES_PER_PARTITION || usedBlocks + volumeBlocks > MAX_PARTITION_BLOCKS)
            {
                currentPartition = new ArrayList<> ();
                partitions.add (currentPartition);
                usedBlocks = this.getNumberOfHeaderBlocks ();
            }
            currentPartition.add (volume);
            usedBlocks += volumeBlocks;
        }
        return partitions;
    }


    /**
     * Calculate the sizes of all partitions. Like on the commercial CD-ROMs the last partition only
     * takes the rest up to the maximum size of a disk, e.g. 4095 blocks after 8 partitions of 60MB.
     *
     * @param partitions The volumes of each partition
     * @return The sizes in blocks, empty if there are too many partitions or they do not fit into
     *         the maximum size of a disk
     */
    private Optional<int []> calculatePartitionSizes (final List<List<AkaiVolume>> partitions)
    {
        if (partitions.size () > MAX_PARTITIONS)
            return Optional.empty ();

        final int [] partitionSizes = new int [partitions.size ()];
        int remainingBlocks = MAX_DISK_BLOCKS;
        for (int i = 0; i < partitionSizes.length; i++)
        {
            final List<AkaiVolume> volumes = partitions.get (i);
            partitionSizes[i] = Math.min (this.calculatePartitionSize (volumes), remainingBlocks);
            if (this.calculateUsedBlocks (volumes) > partitionSizes[i])
                return Optional.empty ();
            remainingBlocks -= partitionSizes[i];
        }
        return Optional.of (partitionSizes);
    }


    /**
     * Calculate the size of a partition. It is rounded up to the next multiple of 10MB since the
     * samplers create partitions in such sizes.
     *
     * @param volumes The volumes of the partition
     * @return The size in blocks
     */
    private int calculatePartitionSize (final List<AkaiVolume> volumes)
    {
        final int blocks = this.calculateUsedBlocks (volumes);
        final int size = (blocks + PARTITION_SIZE_STEP - 1) / PARTITION_SIZE_STEP * PARTITION_SIZE_STEP;
        return Math.min (size, MAX_PARTITION_BLOCKS);
    }


    /**
     * Calculate the number of blocks which are used by the header and the volumes of a partition.
     *
     * @param volumes The volumes of the partition
     * @return The number of blocks
     */
    private int calculateUsedBlocks (final List<AkaiVolume> volumes)
    {
        int blocks = this.getNumberOfHeaderBlocks ();
        for (final AkaiVolume volume: volumes)
            blocks += this.getNumberOfDirectoryBlocks () + calculateDataBlocks (volume);
        return blocks;
    }


    /**
     * Write one partition.
     *
     * @param out Where to write the partition
     * @param volumes The volumes of the partition
     * @param partitionSize The size of the partition in blocks
     * @param allPartitionSizes The sizes of all partitions, which are stored in the header of the
     *            first partition of an S3000 disk, null for all other partitions
     * @param isCancelled Is checked before each file is written
     * @return True if the partition was written completely, false if it was cancelled
     * @throws IOException Could not write the partition
     */
    private boolean writePartition (final OutputStream out, final List<AkaiVolume> volumes, final int partitionSize, final int [] allPartitionSizes, final BooleanSupplier isCancelled) throws IOException
    {
        final int numHeaderBlocks = this.getNumberOfHeaderBlocks ();
        final int numDirectoryBlocks = this.getNumberOfDirectoryBlocks ();
        final byte [] header = new byte [numHeaderBlocks * AkaiDiskImage.AKAI_BLOCK_SIZE];

        // Size and the fixed table of the partition header, followed by its checksum which is the
        // sum of all 16-bit values from the size to the end of the table
        putInt16 (header, 0, partitionSize);
        long checksum = partitionSize;
        for (int i = 0; i < 98; i++)
        {
            final int value = 3333 * i & 0xFFFF;
            putInt16 (header, 2 + i * 2, value);
            checksum += value;
        }
        putInt32 (header, CHECKSUM_OFFSET, (int) checksum);

        // The header blocks are marked as reserved in the FAT
        for (int block = 0; block < numHeaderBlocks; block++)
            putInt16 (header, FAT_OFFSET + block * 2, FAT_SYSTEM);

        if (this.isS3000)
        {
            if (allPartitionSizes != null)
                writePartitionTable (header, allPartitionSizes);
            writeTags (header);
        }

        // Assign the blocks of the volume directories and the files
        int nextBlock = numHeaderBlocks;
        final List<int []> fileStartBlocks = new ArrayList<> ();
        for (int volumeIndex = 0; volumeIndex < volumes.size (); volumeIndex++)
        {
            final AkaiVolume volume = volumes.get (volumeIndex);
            final int volumeEntryOffset = VOLUME_TABLE_OFFSET + volumeIndex * VOLUME_ENTRY_SIZE;
            System.arraycopy (toAkaiText (volume.name (), NAME_LENGTH), 0, header, volumeEntryOffset, NAME_LENGTH);
            putInt16 (header, volumeEntryOffset + NAME_LENGTH, this.isS3000 ? VOLUME_TYPE_S3000 : VOLUME_TYPE_S1000);
            putInt16 (header, volumeEntryOffset + NAME_LENGTH + 2, nextBlock);

            // The directory of an S1000 volume has only one block which is marked as reserved. The
            // directory of an S3000 volume has 2 blocks which are chained like a file but end with
            // a different marker
            if (this.isS3000)
            {
                putInt16 (header, FAT_OFFSET + nextBlock * 2, nextBlock + 1);
                putInt16 (header, FAT_OFFSET + (nextBlock + 1) * 2, FAT_END_OF_DIRECTORY);
            }
            else
                putInt16 (header, FAT_OFFSET + nextBlock * 2, FAT_SYSTEM);
            nextBlock += numDirectoryBlocks;

            final List<AkaiFile> files = volume.files ();
            final int [] startBlocks = new int [files.size ()];
            for (int fileIndex = 0; fileIndex < files.size (); fileIndex++)
            {
                startBlocks[fileIndex] = nextBlock;
                final int numBlocks = calculateBlocks (files.get (fileIndex).data ().length);
                for (int i = 0; i < numBlocks; i++)
                    putInt16 (header, FAT_OFFSET + (nextBlock + i) * 2, i == numBlocks - 1 ? FAT_END_OF_FILE : nextBlock + i + 1);
                nextBlock += numBlocks;
            }
            fileStartBlocks.add (startBlocks);
        }

        out.write (header);

        // Write the volume directories and the files
        for (int volumeIndex = 0; volumeIndex < volumes.size (); volumeIndex++)
        {
            final List<AkaiFile> files = volumes.get (volumeIndex).files ();
            final int [] startBlocks = fileStartBlocks.get (volumeIndex);
            out.write (this.createDirectory (files, startBlocks));
            for (final AkaiFile file: files)
            {
                if (isCancelled.getAsBoolean ())
                    return false;

                final byte [] data = file.data ();
                out.write (data);
                final int padding = calculateBlocks (data.length) * AkaiDiskImage.AKAI_BLOCK_SIZE - data.length;
                out.write (new byte [padding]);
            }
        }

        // Fill the unused part of the partition
        final byte [] emptyBlock = new byte [AkaiDiskImage.AKAI_BLOCK_SIZE];
        for (int block = nextBlock; block < partitionSize; block++)
            out.write (emptyBlock);
        return true;
    }


    /**
     * Create the directory of a volume.
     *
     * @param files The files of the volume
     * @param startBlocks The start blocks of the files
     * @return The data of the directory
     */
    private byte [] createDirectory (final List<AkaiFile> files, final int [] startBlocks)
    {
        final byte [] directory = new byte [this.getNumberOfDirectoryBlocks () * AkaiDiskImage.AKAI_BLOCK_SIZE];
        for (int i = 0; i < files.size (); i++)
        {
            final AkaiFile file = files.get (i);
            // The entries are stored one after the other across both blocks of the directory, entry
            // 341 starts in the last 8 bytes of the first block and continues in the second one
            final int offset = i * FILE_ENTRY_SIZE;
            System.arraycopy (toAkaiText (file.name (), NAME_LENGTH), 0, directory, offset, NAME_LENGTH);
            System.arraycopy (this.isS3000 ? S3000_FILE_ENTRY_PADDING : S1000_FILE_ENTRY_PADDING, 0, directory, offset + 12, 4);
            // S3000 files are marked with the upper bit of the type
            directory[offset + 16] = (byte) (this.isS3000 ? file.type () | 0x80 : file.type ());
            final int size = file.data ().length;
            directory[offset + 17] = (byte) (size & 0xFF);
            directory[offset + 18] = (byte) (size >> 8 & 0xFF);
            directory[offset + 19] = (byte) (size >> 16 & 0xFF);
            putInt16 (directory, offset + 20, startBlocks[i]);
            System.arraycopy (this.isS3000 ? S3000_FILE_ENTRY_END : S1000_FILE_ENTRY_END, 0, directory, offset + 22, 2);
        }

        if (this.isS3000)
            System.arraycopy (S3000_VOLUME_PARAMETERS, 0, directory, AkaiDiskImage.AKAI_BLOCK_SIZE + VOLUME_PARAMETERS_OFFSET, S3000_VOLUME_PARAMETERS.length);
        return directory;
    }


    /**
     * Write the table of all partitions which the S3000 stores in the header of the first
     * partition: the number of partitions, the size of each partition and the size of the whole
     * disk in blocks.
     *
     * @param header The header of the first partition
     * @param partitionSizes The sizes of all partitions
     */
    private static void writePartitionTable (final byte [] header, final int [] partitionSizes)
    {
        putInt16 (header, PARTITION_TABLE_OFFSET, partitionSizes.length);
        int totalSize = 0;
        for (int i = 0; i < partitionSizes.length; i++)
        {
            putInt16 (header, PARTITION_TABLE_OFFSET + 2 + i * 2, partitionSizes[i]);
            totalSize += partitionSizes[i];
        }
        putInt32 (header, PARTITION_TABLE_OFFSET + 2 + partitionSizes.length * 2, totalSize);
    }


    /**
     * Write the S3000 tag names ('TAG A' to 'TAG Z'). The detector uses them to identify the S3000
     * format.
     *
     * @param header The header of the partition
     */
    private static void writeTags (final byte [] header)
    {
        header[TAGS_OFFSET] = 'T';
        header[TAGS_OFFSET + 1] = 'A';
        header[TAGS_OFFSET + 2] = 'G';
        header[TAGS_OFFSET + 3] = 'S';
        for (int i = 0; i < NUMBER_OF_TAGS; i++)
            System.arraycopy (toAkaiText ("TAG " + (char) ('A' + i), NAME_LENGTH), 0, header, TAGS_OFFSET + 4 + i * NAME_LENGTH, NAME_LENGTH);
    }


    /**
     * Calculate the number of blocks which the files of a volume occupy.
     *
     * @param volume The volume
     * @return The number of blocks
     */
    private static int calculateDataBlocks (final AkaiVolume volume)
    {
        int blocks = 0;
        for (final AkaiFile file: volume.files ())
            blocks += calculateBlocks (file.data ().length);
        return blocks;
    }


    /**
     * Get the number of blocks of the partition header.
     *
     * @return The number of blocks
     */
    private int getNumberOfHeaderBlocks ()
    {
        return this.isS3000 ? 5 : 3;
    }


    /**
     * Get the number of blocks of a volume directory.
     *
     * @return The number of blocks
     */
    private int getNumberOfDirectoryBlocks ()
    {
        return this.isS3000 ? 2 : 1;
    }


    /**
     * Store a 16-bit value (little-endian).
     *
     * @param data Where to store the value
     * @param offset The offset in the data
     * @param value The value
     */
    private static void putInt16 (final byte [] data, final int offset, final int value)
    {
        data[offset] = (byte) (value & 0xFF);
        data[offset + 1] = (byte) (value >> 8 & 0xFF);
    }


    /**
     * Store a 32-bit value (little-endian).
     *
     * @param data Where to store the value
     * @param offset The offset in the data
     * @param value The value
     */
    private static void putInt32 (final byte [] data, final int offset, final int value)
    {
        putInt16 (data, offset, value & 0xFFFF);
        putInt16 (data, offset + 2, value >>> 16);
    }
}
