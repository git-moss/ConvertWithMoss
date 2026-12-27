// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.tools.ui.Functions;


/**
 * Reads Akai MPC2000/MPC60 IMG disks. This is a variant of FAT16. Differences are Cluster
 * calculation uses a lookup table (first 24) + formula, Cluster size is 8 KB fixed, Non-bootable
 * (EB FE loop), Root entries fixed at 512.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiMPC2000DiskImage
{
    private static final String                   IDS_MPC2000_NOT_A_DISK_IMAGE = "IDS_MPC2000_NOT_A_DISK_IMAGE";

    private final byte []                         diskImage;
    private AkaiMPC2000BootSector                 bootSector;
    private int []                                fat;
    private final int                             rootDirectoryOffset;
    private final int                             dataAreaOffset;
    private final List<AkaiMPC2000DirectoryEntry> entries;


    /**
     * Constructor.
     *
     * @param file The file to read
     * @throws IOException Could not read the file
     */
    public AkaiMPC2000DiskImage (final File file) throws IOException
    {
        this (Files.readAllBytes (file.toPath ()));
    }


    /**
     * Constructor.
     *
     * @param diskImage The bytes of the file to read
     * @throws IOException Could not read the file
     */
    public AkaiMPC2000DiskImage (final byte [] diskImage) throws IOException
    {
        this.diskImage = diskImage;
        this.parseDisk ();

        this.rootDirectoryOffset = (this.bootSector.reservedSectors + this.bootSector.numberOfFATs * this.bootSector.sectorsPerFAT) * this.bootSector.bytesPerSector;
        final int rootDirSectors = (this.bootSector.rootEntries * 32 + this.bootSector.bytesPerSector - 1) / this.bootSector.bytesPerSector;
        this.dataAreaOffset = this.rootDirectoryOffset + rootDirSectors * this.bootSector.bytesPerSector;

        this.entries = this.readRootDirectory ();
    }


    /**
     * Read the root directory.
     *
     * @return The root directory
     */
    private List<AkaiMPC2000DirectoryEntry> readRootDirectory ()
    {
        final List<AkaiMPC2000DirectoryEntry> dirEntries = new ArrayList<> ();

        for (int i = 0; i < this.bootSector.rootEntries; i++)
        {
            final int entryOffset = this.rootDirectoryOffset + i * 32;
            if (entryOffset + 32 > this.diskImage.length)
                break;

            final byte firstByte = this.diskImage[entryOffset];
            // End of directory
            if (firstByte == 0x00)
                break;

            // Skip deleted entries (but we could read them if needed)
            if (firstByte == (byte) 0xE5)
                continue;

            dirEntries.add (this.parseDirectoryEntry (entryOffset));
        }

        return dirEntries;
    }


    /**
     * Parse the disk.
     *
     * @throws IOException The disk image does not contain a valid boot sector
     */
    private void parseDisk () throws IOException
    {
        if (this.diskImage.length < 512)
            throw new IOException (Functions.getMessage (IDS_MPC2000_NOT_A_DISK_IMAGE));
        final ByteBuffer buffer = ByteBuffer.wrap (this.diskImage);
        this.bootSector = AkaiMPC2000BootSector.parse (buffer);
        this.validateBootSector ();
        this.parseFAT ();
    }


    /**
     * Check that the values of the boot sector describe a FAT file system which fits into the disk
     * image. Disk images of other samplers (e.g. a Casio FZ disk in an HFE file, which has no
     * sectors of 512 bytes) result in random values, which would otherwise lead to negative or huge
     * sizes.
     *
     * @throws IOException The boot sector is not valid
     */
    private void validateBootSector () throws IOException
    {
        final AkaiMPC2000BootSector bs = this.bootSector;
        final boolean isValid = isPowerOfTwo (bs.bytesPerSector) && bs.bytesPerSector >= 128 && bs.bytesPerSector <= 4096 && isPowerOfTwo (bs.sectorsPerCluster) && bs.reservedSectors >= 1 && bs.numberOfFATs >= 1 && bs.numberOfFATs <= 4 && bs.rootEntries > 0 && bs.sectorsPerFAT > 0 && bs.totalSectors > 0;
        if (!isValid)
            throw new IOException (Functions.getMessage (IDS_MPC2000_NOT_A_DISK_IMAGE));

        final long rootDirSectors = ((long) bs.rootEntries * 32 + bs.bytesPerSector - 1) / bs.bytesPerSector;
        final long dataSectors = (long) bs.totalSectors - bs.reservedSectors - (long) bs.numberOfFATs * bs.sectorsPerFAT - rootDirSectors;
        final long fatEnd = ((long) bs.reservedSectors + bs.sectorsPerFAT) * bs.bytesPerSector;
        if (dataSectors <= 0 || fatEnd > this.diskImage.length)
            throw new IOException (Functions.getMessage (IDS_MPC2000_NOT_A_DISK_IMAGE));
    }


    /**
     * Test if the given value is a power of 2.
     *
     * @param value The value to test
     * @return True if it is a power of 2 (and larger than 0)
     */
    private static boolean isPowerOfTwo (final int value)
    {
        return value > 0 && (value & value - 1) == 0;
    }


    /**
     * Parse the File Allocation Table (FAT). Supports FAT12 and FAT16.
     *
     */
    private void parseFAT ()
    {
        // Detect FAT-Type via number of clusters (official Microsoft-Method)
        final int rootDirSectors = (this.bootSector.rootEntries * 32 + this.bootSector.bytesPerSector - 1) / this.bootSector.bytesPerSector;

        final int dataSectors = this.bootSector.totalSectors - this.bootSector.reservedSectors - this.bootSector.numberOfFATs * this.bootSector.sectorsPerFAT - rootDirSectors;

        final int countOfClusters = dataSectors / this.bootSector.sectorsPerCluster;

        final int fatOffset = this.bootSector.reservedSectors * this.bootSector.bytesPerSector;

        final boolean isFAT12 = countOfClusters < 4085;
        if (isFAT12)
        {
            // Do not read beyond the end of the FAT, each entry uses 1.5 bytes
            final int fatSizeBytes = this.bootSector.sectorsPerFAT * this.bootSector.bytesPerSector;
            final int totalEntries = Math.min (countOfClusters + 2, (fatSizeBytes - 1) * 2 / 3);
            this.fat = new int [totalEntries];
            for (int i = 0; i < totalEntries; i++)
            {
                final int byteOffset = fatOffset + i * 3 / 2;
                final int word = this.diskImage[byteOffset] & 0xFF | (this.diskImage[byteOffset + 1] & 0xFF) << 8;
                final int value = i % 2 == 0 ? word & 0x0FFF : word >> 4 & 0x0FFF;
                // End-of-Chain (>=0xFF8) normalize to 0xFFFF
                this.fat[i] = value >= 0xFF8 ? 0xFFFF : value;
            }
        }
        else
        {
            // FAT16
            final int fatSizeBytes = this.bootSector.sectorsPerFAT * this.bootSector.bytesPerSector;
            final int totalClusters = fatSizeBytes / 2;
            this.fat = new int [totalClusters];
            final ByteBuffer buffer = ByteBuffer.wrap (this.diskImage, fatOffset, fatSizeBytes);
            buffer.order (ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < totalClusters; i++)
                this.fat[i] = buffer.getShort () & 0xFFFF;
        }
    }


    private AkaiMPC2000DirectoryEntry parseDirectoryEntry (final int offset)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (this.diskImage, offset, 32);
        buffer.order (ByteOrder.LITTLE_ENDIAN);

        final AkaiMPC2000DirectoryEntry entry = new AkaiMPC2000DirectoryEntry ();

        final byte [] nameBytes = new byte [8];
        buffer.get (nameBytes);
        entry.name = new String (nameBytes).trim ();

        final byte [] extBytes = new byte [3];
        buffer.get (extBytes);
        entry.extension = new String (extBytes).trim ();

        entry.attributes = buffer.get () & 0xFF;
        entry.isDirectory = (entry.attributes & 0x10) != 0;
        entry.isVolumeLabel = (entry.attributes & 0x08) != 0;

        // Skip reserved bytes (10 bytes)
        buffer.position (buffer.position () + 10);

        buffer.getShort (); // Time
        buffer.getShort (); // Date
        entry.firstCluster = buffer.getShort () & 0xFFFF;
        entry.fileSize = buffer.getInt ();

        return entry;
    }


    /**
     * Read the content of a file.
     *
     * @param entry The entry which points to the file
     * @param notifier Where to report errors
     * @return The raw data of the file
     * @throws IOException Could not read the file
     */
    public byte [] readFile (final AkaiMPC2000DirectoryEntry entry, final INotifier notifier) throws IOException
    {
        if (entry.fileSize == 0)
            return new byte [0];

        final ByteArrayOutputStream output = new ByteArrayOutputStream ();
        int cluster = entry.firstCluster;
        int bytesRemaining = entry.fileSize;
        final int maxIterations = 10000; // Safety limit
        int iterations = 0;

        while (cluster >= 2 && cluster < 0xFFF0 && bytesRemaining > 0 && iterations < maxIterations)
        {
            final int clusterOffset = this.dataAreaOffset + (cluster - 2) * this.bootSector.sectorsPerCluster * this.bootSector.bytesPerSector;

            if (clusterOffset < 0 || clusterOffset >= this.diskImage.length)
            {
                notifier.logError ("IDS_MPC2000_INVALID_CLUSTER_OFFSET", Integer.toString (clusterOffset), entry.getFullName ());
                return output.toByteArray ();
            }

            // The last cluster might be cut off if the disk image is incomplete
            final int clusterSize = Math.min (this.bootSector.sectorsPerCluster * this.bootSector.bytesPerSector, this.diskImage.length - clusterOffset);
            final int bytesToRead = Math.min (bytesRemaining, clusterSize);

            output.write (this.diskImage, clusterOffset, bytesToRead);
            bytesRemaining -= bytesToRead;

            // Get next cluster from FAT
            if (cluster >= this.fat.length)
                break;
            cluster = this.fat[cluster];
            iterations++;
        }

        return output.toByteArray ();
    }


    /**
     * Get the directory entries.
     *
     * @return The entries
     */
    public List<AkaiMPC2000DirectoryEntry> getEntries ()
    {
        return this.entries;
    }


    /** {@inheritDoc} */
    @Override
    public String toString ()
    {
        final StringBuilder sb = new StringBuilder ();
        sb.append (this.bootSector.toString ());

        // Debug: show first few FAT entries
        sb.append ("First 10 FAT entries:\n");
        for (int i = 0; i < Math.min (10, this.fat.length); i++)
            sb.append (String.format ("FAT[%d] = 0x%04X\n", Integer.valueOf (i), Integer.valueOf (this.fat[i])));
        sb.append ("\n");

        sb.append ("=== Root Directory ===\n");
        sb.append (String.format ("Root directory at offset: 0x%X (%d)\n", Integer.valueOf (this.rootDirectoryOffset), Integer.valueOf (this.rootDirectoryOffset)));
        sb.append (String.format ("Data area at offset: 0x%X (%d)\n", Integer.valueOf (this.dataAreaOffset), Integer.valueOf (this.dataAreaOffset)));

        return sb.append ("\n").toString ();

    }
}