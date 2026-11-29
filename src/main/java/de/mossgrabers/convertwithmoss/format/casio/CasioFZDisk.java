// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.casio;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import de.mossgrabers.convertwithmoss.file.hfe.DiskImageBuilder;
import de.mossgrabers.convertwithmoss.file.hfe.HfeFile;
import de.mossgrabers.convertwithmoss.file.hfe.HfeFile.HfeVersion;
import de.mossgrabers.convertwithmoss.file.hfe.Sector;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Access to the files on a Casio FZ-1/FZ-10M/FZ-20M floppy disk. The disk is double sided with 80
 * tracks, 8 sectors per track and 1,024 bytes per sector. Sector 0 contains the disk name and the
 * cluster allocation table, sector 1 the directory with up to 64 entries. A file consists of a file
 * head sector, which contains up to 64 start/end sector ranges and the object counts, and the
 * content sectors. The first range starts with the file head itself. Additionally, bare dump files
 * (fzf = full dump, fzv = voice, fzb = bank) are supported, which contain the file head followed by
 * the content blocks in sequential order. Full dumps without a file head, as written by the
 * 'fzdump' MIDI utility (e.g. the factory library), are recognized and read as well.
 *
 * @author Jürgen Moßgraber
 */
public class CasioFZDisk
{
    /** The size of a sector in bytes. */
    public static final int         SECTOR_SIZE        = 1024;
    /** The number of sectors of a disk. */
    public static final int         NUM_SECTORS        = 1280;
    /** The size of a disk image in bytes. */
    public static final int         DISK_SIZE          = NUM_SECTORS * SECTOR_SIZE;

    /** File type: full dump data. */
    public static final int         TYPE_FULL_DUMP     = 0;
    /** File type: voice data. */
    public static final int         TYPE_VOICE         = 1;
    /** File type: bank data. */
    public static final int         TYPE_BANK          = 2;
    /** File type: effect data. */
    public static final int         TYPE_EFFECT        = 3;
    /** File type: sequence data. */
    public static final int         TYPE_SEQUENCE      = 4;
    /** File type: expanded program data. */
    public static final int         TYPE_PROGRAM       = 5;

    private static final int        MAX_DIR_ENTRIES    = 64;
    private static final int        MAX_BLOCK_POINTERS = 64;

    private String                  diskName           = "";
    private boolean                 isDiskImage        = false;
    private final List<CasioFZFile> files              = new ArrayList<> ();
    private final List<CasioFZFile> continuationFiles  = new ArrayList<> ();


    /**
     * A file on a FZ disk: the name, the type and its content.
     *
     * @param name The name of the file
     * @param type The type of the file, one of the TYPE_* constants
     * @param diskNumber The number of the disk of a file which spans several disks, 0 for the
     *            first part (and for all files which fit onto one disk)
     * @param head The file head sector (1,024 bytes)
     * @param content The content sectors
     */
    public record CasioFZFile (String name, int type, int diskNumber, byte [] head, byte [] content)
    {
        /**
         * Get one of the three object counters at the end of the file head. These contain the
         * number of banks, voices and wave blocks (in this order, which is confirmed by the files
         * which the sampler wrote to disk).
         *
         * @param index The index of the counter (0-2)
         * @return The value of the counter
         */
        public int getCounter (final int index)
        {
            return CasioFZVoice.readUnsigned16 (this.head, 1018 + index * 2);
        }


        /**
         * Get the number of banks of the file.
         *
         * @return The number of banks, 0 if the file contains no samples
         */
        public int getNumberOfBanks ()
        {
            return switch (this.type)
            {
                case TYPE_FULL_DUMP -> this.getCounter (0);
                case TYPE_BANK -> 1;
                default -> 0;
            };
        }


        /**
         * Get the number of voices of the file.
         *
         * @return The number of voices, 0 if the file contains no samples
         */
        public int getNumberOfVoices ()
        {
            return switch (this.type)
            {
                case TYPE_FULL_DUMP, TYPE_BANK -> this.getCounter (1);
                case TYPE_VOICE -> 1;
                default -> 0;
            };
        }


        /**
         * Get the length of the content of the complete file (bank, voice and wave blocks)
         * calculated from the counters of the file head.
         *
         * @return The length in bytes
         */
        public int getExpectedContentLength ()
        {
            final int voiceBlocks = (this.getNumberOfVoices () + 3) / 4;
            return (this.getNumberOfBanks () + voiceBlocks + this.getCounter (2)) * SECTOR_SIZE;
        }


        /**
         * Test if this file is the part of the given file which is stored on the given disk of a
         * set. The part has the same name and type as well as a copy of the counters of the file
         * head.
         *
         * @param firstPart The first part of the file
         * @param diskIndex The number of the disk (1 = 2nd disk)
         * @return True if it is the matching part
         */
        public boolean isContinuationOf (final CasioFZFile firstPart, final int diskIndex)
        {
            return this.diskNumber == diskIndex && this.type == firstPart.type && this.name.equals (firstPart.name) && Arrays.equals (this.head, 1018, SECTOR_SIZE, firstPart.head, 1018, SECTOR_SIZE);
        }


        /**
         * Create a copy of this file with the content of the given continuation part appended.
         *
         * @param continuation The continuation part
         * @return The new file
         */
        public CasioFZFile appendContinuation (final CasioFZFile continuation)
        {
            final byte [] newContent = Arrays.copyOf (this.content, this.content.length + continuation.content.length);
            System.arraycopy (continuation.content, 0, newContent, this.content.length, continuation.content.length);
            return new CasioFZFile (this.name, this.type, this.diskNumber, this.head, newContent);
        }


        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object o)
        {
            if (this == o)
                return true;
            if (o == null || this.getClass () != o.getClass ())
                return false;
            final CasioFZFile that = (CasioFZFile) o;
            return this.type == that.type && this.diskNumber == that.diskNumber && Objects.equals (this.name, that.name) && Arrays.equals (this.head, that.head) && Arrays.equals (this.content, that.content);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            int result = Objects.hash (this.name, Integer.valueOf (this.type), Integer.valueOf (this.diskNumber));
            result = 31 * result + Arrays.hashCode (this.head);
            return 31 * result + Arrays.hashCode (this.content);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "CasioFZFile{" + "name='" + this.name + '\'' + ", type=" + this.type + ", diskNumber=" + this.diskNumber + ", head=" + Arrays.toString (this.head) + ", content=" + Arrays.toString (this.content) + '}';
        }
    }


    /**
     * Constructor. Reads the given disk image (img, hfe) or bare dump file (fzf, fzv, fzb).
     *
     * @param sourceFile The file to read
     * @throws IOException Could not read the file
     */
    public CasioFZDisk (final File sourceFile) throws IOException
    {
        final String fileName = sourceFile.getName ().toLowerCase (Locale.US);

        if (fileName.endsWith (".hfe"))
        {
            this.isDiskImage = true;
            this.parseDiskImage (readHfeImage (sourceFile));
            return;
        }

        if (fileName.endsWith (".img") || fileName.endsWith (".ima"))
        {
            this.isDiskImage = true;
            final byte [] content = Files.readAllBytes (sourceFile.toPath ());
            if (content.length != DISK_SIZE)
                throw new IOException (Functions.getMessage ("IDS_FZ_UNEXPECTED_IMAGE_SIZE", Integer.toString (content.length), Integer.toString (DISK_SIZE)));
            this.parseDiskImage (content);
        }
        else
        {
            // A bare dump file: the file head followed by the content blocks
            final byte [] dump = Files.readAllBytes (sourceFile.toPath ());
            if (dump.length < SECTOR_SIZE)
                throw new IOException (Functions.getMessage ("IDS_FZ_MALFORMED_DUMP_FILE", sourceFile.getName ()));
            final int type;
            if (fileName.endsWith (".fzv"))
                type = TYPE_VOICE;
            else if (fileName.endsWith (".fzb"))
                type = TYPE_BANK;
            else
                type = TYPE_FULL_DUMP;
            this.diskName = FileUtils.getNameWithoutType (sourceFile);

            final byte [] head;
            final byte [] fileContent;
            if (isHeadlessDump (dump, type))
            {
                // Dumps written by the 'fzdump' MIDI utility (e.g. the factory, Soundwaves,
                // Shareware, Livewire and Swedish Users Club libraries) have no file head,
                // they start directly with the first content block. The layout is calculated
                // from the counters in the system area at the end of the first block and a
                // file head is synthesized from them.
                final int numberOfVoices = CasioFZVoice.readUnsigned16 (dump, 1008);
                final int contentSectors = CasioFZVoice.readUnsigned16 (dump, 1010);
                final int numberOfWaveBlocks = CasioFZVoice.readUnsigned16 (dump, 1012);
                head = new byte [SECTOR_SIZE];
                CasioFZVoice.writeUnsigned16 (head, 1018, contentSectors - numberOfWaveBlocks - (numberOfVoices + 3) / 4);
                CasioFZVoice.writeUnsigned16 (head, 1020, numberOfVoices);
                CasioFZVoice.writeUnsigned16 (head, 1022, numberOfWaveBlocks);
                fileContent = dump;
            }
            else
            {
                if (dump.length < 2 * SECTOR_SIZE)
                    throw new IOException (Functions.getMessage ("IDS_FZ_MALFORMED_DUMP_FILE", sourceFile.getName ()));
                head = new byte [SECTOR_SIZE];
                System.arraycopy (dump, 0, head, 0, SECTOR_SIZE);
                fileContent = new byte [dump.length - SECTOR_SIZE];
                System.arraycopy (dump, SECTOR_SIZE, fileContent, 0, fileContent.length);
            }
            this.files.add (new CasioFZFile (this.diskName, type, 0, head, fileContent));
        }
    }


    /**
     * Test if a bare dump file is stored without a file head. The counters in the system area at
     * the end of the first content block must be consistent with the file type: a voice dump
     * contains exactly 1 voice and no banks, a bank dump 1 bank and a full dump 0-8 banks. For full
     * dumps additionally the block pointer table decides: a file head holds sector ranges, while a
     * head-less dump starts with the area count and the ascending high keys of the first bank block
     * (or with the wave addresses of a voice block), which can never form a valid range.
     *
     * @param dump The bare dump file
     * @param type The type of the file, one of the TYPE_* constants
     * @return True if the dump has no file head
     */
    private static boolean isHeadlessDump (final byte [] dump, final int type)
    {
        final int numberOfVoices = CasioFZVoice.readUnsigned16 (dump, 1008);
        final int contentSectors = CasioFZVoice.readUnsigned16 (dump, 1010);
        final int numberOfWaveBlocks = CasioFZVoice.readUnsigned16 (dump, 1012);
        final int numberOfBanks = contentSectors - numberOfWaveBlocks - (numberOfVoices + 3) / 4;
        switch (type)
        {
            case TYPE_VOICE:
                return numberOfVoices == 1 && numberOfBanks == 0;
            case TYPE_BANK:
                return numberOfVoices >= 1 && numberOfVoices <= 64 && numberOfBanks == 1;
            case TYPE_FULL_DUMP:
                return numberOfVoices >= 1 && numberOfVoices <= 64 && numberOfBanks >= 0 && numberOfBanks <= 8 && !startsWithFileHead (dump);
            default:
                return false;
        }
    }


    /**
     * Test if a bare full dump file starts with a file head sector. The block pointer table of a
     * file head holds sector ranges, while a head-less dump starts with the area count and the
     * ascending high keys of the first bank block, which can never form a valid range.
     *
     * @param dump The bare dump file
     * @return True if the first sector is a file head
     */
    private static boolean startsWithFileHead (final byte [] dump)
    {
        final int rangeStart = CasioFZVoice.readUnsigned16 (dump, 0);
        final int rangeEnd = CasioFZVoice.readUnsigned16 (dump, 2);
        if (rangeStart >= 2 && rangeStart <= rangeEnd && rangeEnd < NUM_SECTORS)
            return true;
        // Tools might zero the pointers of a bare dump; accept the head if its counters are
        // plausible
        if (rangeStart != 0 || rangeEnd != 0)
            return false;
        final int banks = CasioFZVoice.readUnsigned16 (dump, 1018);
        final int voices = CasioFZVoice.readUnsigned16 (dump, 1020);
        return voices >= 1 && voices <= 64 && banks <= 8;
    }


    /**
     * Get the name of the disk.
     *
     * @return The name
     */
    public String getDiskName ()
    {
        return this.diskName;
    }


    /**
     * Is the source a disk image (img, hfe) or a bare dump file?
     *
     * @return True if it is a disk image
     */
    public boolean isDiskImage ()
    {
        return this.isDiskImage;
    }


    /**
     * Get the files of the disk.
     *
     * @return The files
     */
    public List<CasioFZFile> getFiles ()
    {
        return this.files;
    }


    /**
     * Get the files on the disk which are the continuation of a file which starts on a previous
     * disk. These contain only wave data and cannot be read on their own.
     *
     * @return The continuation parts
     */
    public List<CasioFZFile> getContinuationFiles ()
    {
        return this.continuationFiles;
    }


    /**
     * Parse the directory and files of a disk image.
     *
     * @param image The disk image
     * @throws IOException The image is malformed
     */
    private void parseDiskImage (final byte [] image) throws IOException
    {
        this.diskName = CasioFZVoice.readName (image, 0);

        for (int entry = 0; entry < MAX_DIR_ENTRIES; entry++)
        {
            final int entryOffset = SECTOR_SIZE + entry * 16;
            if (image[entryOffset] == 0)
                continue;
            final String fileName = CasioFZVoice.readName (image, entryOffset);
            final int ext = CasioFZVoice.readUnsigned16 (image, entryOffset + 12);
            final int startSector = CasioFZVoice.readUnsigned16 (image, entryOffset + 14);

            // A file which does not fit onto one disk is continued on the next disk. The part on
            // the next disk has the number of that disk in the upper byte and contains a copy of
            // the file head followed by the remaining wave data only, the bank and voice
            // parameters are stored on the 1st disk. Therefore, it cannot be read on its own
            final int diskNumber = ext >> 8;

            if (startSector < 2 || startSector >= NUM_SECTORS)
                throw new IOException (Functions.getMessage ("IDS_FZ_MALFORMED_DIRECTORY"));

            // Read the file head and the content sectors which it points to
            final byte [] head = new byte [SECTOR_SIZE];
            System.arraycopy (image, startSector * SECTOR_SIZE, head, 0, SECTOR_SIZE);

            final List<byte []> contentSectors = new ArrayList<> ();
            int contentLength = 0;
            for (int pointer = 0; pointer < MAX_BLOCK_POINTERS; pointer++)
            {
                final int rangeStart = CasioFZVoice.readUnsigned16 (head, pointer * 4);
                final int rangeEnd = CasioFZVoice.readUnsigned16 (head, pointer * 4 + 2);
                if (rangeStart == 0 && rangeEnd == 0)
                    break;
                if (rangeStart < 2 || rangeEnd < rangeStart || rangeEnd >= NUM_SECTORS)
                    throw new IOException (Functions.getMessage ("IDS_FZ_MALFORMED_DIRECTORY"));
                for (int sector = rangeStart; sector <= rangeEnd; sector++)
                {
                    // The first range starts with the file head itself, which is not part of
                    // the content
                    if (sector == startSector)
                        continue;
                    final byte [] sectorData = new byte [SECTOR_SIZE];
                    System.arraycopy (image, sector * SECTOR_SIZE, sectorData, 0, SECTOR_SIZE);
                    contentSectors.add (sectorData);
                    contentLength += SECTOR_SIZE;
                }
            }

            final byte [] content = new byte [contentLength];
            int offset = 0;
            for (final byte [] sectorData: contentSectors)
            {
                System.arraycopy (sectorData, 0, content, offset, SECTOR_SIZE);
                offset += SECTOR_SIZE;
            }

            final CasioFZFile file = new CasioFZFile (fileName, ext & 0xFF, diskNumber, head, content);
            if (diskNumber == 0)
                this.files.add (file);
            else
                this.continuationFiles.add (file);
        }
    }


    /**
     * Read an HFE floppy image file and decode it into a flat disk image.
     *
     * @param sourceFile The HFE file
     * @return The flat disk image
     * @throws IOException Could not read or decode the file
     */
    private static byte [] readHfeImage (final File sourceFile) throws IOException
    {
        final HfeFile hfeFile = new HfeFile (sourceFile);
        final HfeVersion hfeVersion = hfeFile.getHfeVersion ();
        if (hfeVersion != HfeVersion.VERSION_1)
            throw new IOException (Functions.getMessage ("IDS_HFE_VERSION_NOT_SUPPORTED", hfeVersion == HfeVersion.VERSION_2 ? "v2" : "v3"));

        final List<Sector> allSectors = hfeFile.decodeSectors ();
        final byte [] image = DiskImageBuilder.buildImage (allSectors, hfeFile.getNumTracks (), hfeFile.getNumSides (), 8, SECTOR_SIZE, false);
        if (image.length != DISK_SIZE)
            throw new IOException (Functions.getMessage ("IDS_FZ_UNEXPECTED_IMAGE_SIZE", Integer.toString (image.length), Integer.toString (DISK_SIZE)));
        return image;
    }


    /**
     * Create a disk image which contains one full dump file.
     *
     * @param diskName The name of the disk and of the dump file
     * @param head The file head sector (1,024 bytes), the block pointers are filled in
     * @param content The content sectors, must be a multiple of the sector size
     * @return The disk image
     * @throws IOException The content does not fit onto the disk
     */
    public static byte [] createDiskImage (final String diskName, final byte [] head, final byte [] content) throws IOException
    {
        final int contentSectors = content.length / SECTOR_SIZE;
        // Sectors 0 and 1 are the disk header and the directory, sector 2 the file head
        if (3 + contentSectors > NUM_SECTORS)
            throw new IOException (Functions.getMessage ("IDS_FZ_DISK_FULL"));

        final byte [] image = new byte [DISK_SIZE];

        // The disk identification
        CasioFZVoice.writeName (image, 0, diskName);
        image[14] = 2;
        // An empty password
        CasioFZVoice.writeName (image, 16, "");

        // The cluster allocation table: a bit for each used sector
        final int usedSectors = 3 + contentSectors;
        for (int sector = 0; sector < usedSectors; sector++)
            image[128 + sector / 8] |= (byte) (1 << (sector % 8));

        // The directory with one entry for the full dump file
        CasioFZVoice.writeName (image, SECTOR_SIZE, diskName);
        CasioFZVoice.writeUnsigned16 (image, SECTOR_SIZE + 12, TYPE_FULL_DUMP);
        CasioFZVoice.writeUnsigned16 (image, SECTOR_SIZE + 14, 2);

        // The file head with a single continuous sector range which starts with the head itself
        CasioFZVoice.writeUnsigned16 (head, 0, 2);
        CasioFZVoice.writeUnsigned16 (head, 2, 2 + contentSectors);
        System.arraycopy (head, 0, image, 2 * SECTOR_SIZE, SECTOR_SIZE);

        System.arraycopy (content, 0, image, 3 * SECTOR_SIZE, content.length);

        return image;
    }
}
