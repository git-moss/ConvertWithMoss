// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.iso;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

import de.mossgrabers.convertwithmoss.file.hfe.DiskImageBuilder;
import de.mossgrabers.convertwithmoss.file.hfe.EmuFmDisk;
import de.mossgrabers.convertwithmoss.file.hfe.HfeFile;
import de.mossgrabers.convertwithmoss.file.hfe.HfeFile.HfeVersion;
import de.mossgrabers.convertwithmoss.file.hfe.Sector;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiDiskImage;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiVolumeType;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat.AkaiMPC2000DirectoryEntry;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat.AkaiMPC2000DiskImage;
import de.mossgrabers.convertwithmoss.format.casio.CasioFZDisk;
import de.mossgrabers.convertwithmoss.format.emu.emax.EmaxDetector;
import de.mossgrabers.convertwithmoss.format.emu.emulator1.Emulator1Constants;
import de.mossgrabers.convertwithmoss.format.emu.emulator2.Emulator2Constants;
import de.mossgrabers.convertwithmoss.format.ensoniq.mirage.MirageFile;
import de.mossgrabers.convertwithmoss.format.korg.dss1.DSM1Disk;
import de.mossgrabers.convertwithmoss.format.korg.dss1.DSS1Disk;
import de.mossgrabers.convertwithmoss.format.roland.s5xx.S5xxSamplerType;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesDiskImage;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesFloppy;


/**
 * Identifies the sampler which wrote a disk image. The endings of the images (e.g. IMG, ISO or HFE)
 * are shared by many samplers, therefore only the content is used. In contrast to
 * {@link IsoFormatIdentifier}, there is no format which is used as a fallback: each format is only
 * returned if there is a positive evidence for it.
 *
 * @author Jürgen Moßgraber
 */
public class DiskImageIdentifier
{
    private static final String ENDING_HFE           = ".hfe";

    /** The largest floppy disk image, a 3.5" ED disk. */
    private static final int    MAX_FLOPPY_SIZE      = 2949120;
    /** The largest content of a HFE file. Some contain many more tracks than the disk has. */
    private static final int    MAX_HFE_SIZE         = 16 * 1024 * 1024;
    /** The largest image which is searched for the banks of an Emax. */
    private static final int    MAX_EMAX_SIZE        = 320 * 1024 * 1024;

    private static final int    S900_NUM_ENTRIES     = 64;
    private static final int    S900_ENTRY_SIZE      = 24;
    private static final int    S900_BLOCK_SIZE      = 1024;

    private static final int    S1000_DIRECTORY      = 0xCA;
    private static final int    S1000_NUM_ENTRIES    = 100;
    private static final int    S1000_ENTRY_SIZE     = 16;
    private static final int    S1000_NAME_LENGTH    = 12;
    /** The largest number of blocks of a partition. */
    private static final int    S1000_MAX_BLOCKS     = 0x7800;
    /** The largest value of a character in the character set of the Akai samplers. */
    private static final int    S1000_MAX_CHARACTER  = 40;

    private static final int    FZ_NUM_ENTRIES       = 64;
    private static final int    FZ_ENTRY_SIZE        = 16;

    private static final int    FAIRLIGHT_DIRECTORY  = 0x180;
    private static final int    FAIRLIGHT_ENTRIES    = 0x90;
    private static final int    FAIRLIGHT_ENTRY_SIZE = 16;
    private static final int    FAIRLIGHT_BLOCK_SIZE = 128;


    /**
     * Private constructor since this is a utility class.
     */
    private DiskImageIdentifier ()
    {
        // Intentionally empty
    }


    /**
     * Identify the format of a disk image.
     *
     * @param sourceFile The disk image
     * @return The detected format, UNKNOWN if it is not a known one or if the file could not be
     *         read
     */
    public static IsoFormat identify (final File sourceFile)
    {
        try
        {
            if (sourceFile.getName ().toLowerCase (Locale.US).endsWith (ENDING_HFE))
                return identifyHfe (sourceFile);

            final long length = sourceFile.length ();
            if (length <= MAX_FLOPPY_SIZE)
                return identifyImage (Files.readAllBytes (sourceFile.toPath ()));

            // Do not load CD-ROMs and hard disks completely
            final byte [] start;
            try (final FileInputStream in = new FileInputStream (sourceFile))
            {
                start = in.readNBytes (IsoFormatIdentifier.MINIMUM_NUMBER_OF_REQUIRED_BYTES);
            }
            final IsoFormat isoFormat = identifyStart (start);
            if (isoFormat != IsoFormat.UNKNOWN)
                return isoFormat;
            if (isAkaiS1000 (start, length))
                return IsoFormat.AKAI_S1000_S1100;
            // The banks can be anywhere on a hard disk of an Emax
            if (length <= MAX_EMAX_SIZE && EmaxDetector.containsBank (Files.readAllBytes (sourceFile.toPath ())))
                return IsoFormat.EMAX;
        }
        catch (final IOException | RuntimeException _)
        {
            // Not a (valid) disk image
        }
        return IsoFormat.UNKNOWN;
    }


    /**
     * Identify the content of a HxC floppy emulator file.
     *
     * @param sourceFile The HFE file
     * @return The detected format
     * @throws IOException Could not read the file
     */
    private static IsoFormat identifyHfe (final File sourceFile) throws IOException
    {
        final HfeFile hfeFile = new HfeFile (sourceFile);

        // Only the first 2 Emulators use this encoding
        if (EmuFmDisk.isEmuDisk (hfeFile, Emulator1Constants.NUM_TRACKS, 1))
            return IsoFormat.EMULATOR_1;
        if (EmuFmDisk.isEmuDisk (hfeFile, Emulator2Constants.CYLINDERS, Emulator2Constants.HEADS))
            return IsoFormat.EMULATOR_2;

        if (hfeFile.getHfeVersion () != HfeVersion.VERSION_1)
            return IsoFormat.UNKNOWN;
        final List<Sector> sectors = hfeFile.decodeSectors ();
        if (sectors.isEmpty ())
            return IsoFormat.UNKNOWN;
        sectors.sort (null);

        // Get the geometry of the disk from its sectors
        final int sectorSize = sectors.get (0).getData ().length;
        boolean isUniform = true;
        long size = 0;
        int firstSector = Integer.MAX_VALUE;
        int lastSector = 0;
        int cylinders = 0;
        int heads = 0;
        for (final Sector sector: sectors)
        {
            isUniform &= sector.getData ().length == sectorSize;
            size += sector.getData ().length;
            firstSector = Math.min (firstSector, sector.getSectorNumber ());
            lastSector = Math.max (lastSector, sector.getSectorNumber ());
            cylinders = Math.max (cylinders, sector.getCylinder () + 1);
            heads = Math.max (heads, sector.getHead () + 1);
        }

        // The last sector of each track of a Mirage disk is shorter than the others
        if (!isUniform)
            return size == MirageFile.FILE_LENGTH && MirageFile.isMirageDisk (sectors.get (0).getData ()) ? IsoFormat.ENSONIQ_MIRAGE : IsoFormat.UNKNOWN;

        final boolean isZeroBased = firstSector == 0;
        final int sectorsPerTrack = isZeroBased ? lastSector + 1 : lastSector;
        if ((long) cylinders * heads * sectorsPerTrack * sectorSize > MAX_HFE_SIZE)
            return IsoFormat.UNKNOWN;
        return identifyImage (DiskImageBuilder.buildImage (sectors, cylinders, heads, sectorsPerTrack, sectorSize, isZeroBased));
    }


    /**
     * Identify the image of a floppy disk.
     *
     * @param image The full content of the disk
     * @return The detected format
     */
    private static IsoFormat identifyImage (final byte [] image)
    {

        // The disks of the Emulators have no signature but nothing else has this odd size
        switch (image.length)
        {
            case MirageFile.FILE_LENGTH -> {
                return MirageFile.isMirageDisk (image) ? IsoFormat.ENSONIQ_MIRAGE : IsoFormat.UNKNOWN;
            }
            case Emulator1Constants.IMAGE_SIZE -> {
                return IsoFormat.EMULATOR_1;
            }
            case Emulator2Constants.IMAGE_SIZE -> {
                return IsoFormat.EMULATOR_2;
            }
            default -> {
                // Intentionally empty
            }
        }

        final IsoFormat isoFormat = identifyStart (image);
        final boolean isMPC2000 = isoFormat == IsoFormat.AKAI_MPC2000 || isoFormat == IsoFormat.AKAI_MPC2000XL;
        if (isoFormat != IsoFormat.UNKNOWN && !isMPC2000)
            return isoFormat;

        // The boot sector does not tell which files are on the disk
        final IsoFormat fatFormat = identifyFat (image);
        if (fatFormat != IsoFormat.UNKNOWN)
            return fatFormat;
        if (isMPC2000)
            return isoFormat;

        if (isCasioFZ (image))
            return IsoFormat.CASIO_FZ;
        if (isFairlight (image))
            return IsoFormat.FAIRLIGHT_CMI;
        // Same size as the disks of the S900 but the names of the multi-sounds are checked
        if (DSS1Disk.isDSS1Disk (image) || DSM1Disk.isDSM1Disk (image))
            return IsoFormat.KORG_DSS1;
        if (isAkaiS900 (image))
            return IsoFormat.AKAI_S900;
        if (isAkaiS1000 (image, image.length))
            return IsoFormat.AKAI_S1000_S1100;
        return EmaxDetector.containsBank (image) ? IsoFormat.EMAX : IsoFormat.UNKNOWN;
    }


    /**
     * Identify the formats which have a signature at the start of the disk.
     *
     * @param data The start of the image
     * @return The detected format
     */
    private static IsoFormat identifyStart (final byte [] data)
    {
        if (ASeriesDiskImage.DISK_TAG.equals (readString (data, 0, ASeriesDiskImage.DISK_TAG.length ())) || ASeriesFloppy.isFloppyImage (data))
            return IsoFormat.YAMAHA_A_SERIES;

        if ("EMU3".equals (readString (data, 0, 4)))
            return IsoFormat.EMU3;

        final S5xxSamplerType samplerType = S5xxSamplerType.fromId (readString (data, 4, 4));
        if (samplerType == S5xxSamplerType.S770)
            return IsoFormat.ROLAND_S7XX;
        if (samplerType != S5xxSamplerType.UNKNOWN)
            return IsoFormat.ROLAND_S5XX;

        if ("CD001".equals (readString (data, 0x8001, 5)))
            return IsoFormat.ISO_9660;

        // The device ID and the operating system block
        if ("ID".equals (readString (data, 550, 2)) && "DR".equals (readString (data, 2558, 2)))
            return IsoFormat.ENSONIQ;

        if (data.length > 0 && data[0] == 0 && "TAGS".equals (readString (data, 17920, 4)))
            return IsoFormat.AKAI_S3000;

        final IsoFormat isoFormat = IsoFormatIdentifier.identifyIso (data);
        return isoFormat == IsoFormat.AKAI_MPC2000 || isoFormat == IsoFormat.AKAI_MPC2000XL ? isoFormat : IsoFormat.UNKNOWN;
    }


    /**
     * Identify the samplers which use a FAT file system by the files on the disk.
     *
     * @param image The full content of the disk
     * @return The detected format
     */
    private static IsoFormat identifyFat (final byte [] image)
    {
        final List<AkaiMPC2000DirectoryEntry> entries;
        try
        {
            entries = new AkaiMPC2000DiskImage (image).getEntries ();
        }
        catch (final IOException | RuntimeException _)
        {
            return IsoFormat.UNKNOWN;
        }

        boolean hasSet = false;
        for (final AkaiMPC2000DirectoryEntry entry: entries)
            switch (entry.getExtension ().toLowerCase (Locale.US))
            {
                case "pgm":
                    return IsoFormat.AKAI_MPC2000;
                case "ssq", "ssp":
                    return IsoFormat.YAMAHA_SU700;
                case "set":
                    hasSet = true;
                    break;
                default:
                    // Not specific for a sampler
                    break;
            }
        return hasSet ? IsoFormat.AKAI_MPC60 : IsoFormat.UNKNOWN;
    }


    /**
     * Test if this is a disk of a Casio FZ, which has a directory in the second sector.
     *
     * @param image The full content of the disk
     * @return True if the directory is not empty and all entries are valid
     */
    private static boolean isCasioFZ (final byte [] image)
    {
        if (image.length != CasioFZDisk.DISK_SIZE)
            return false;

        boolean hasFile = false;
        for (int i = 0; i < FZ_NUM_ENTRIES; i++)
        {
            final int offset = CasioFZDisk.SECTOR_SIZE + i * FZ_ENTRY_SIZE;
            if (image[offset] == 0)
                continue;
            final int startSector = readUnsigned16 (image, offset + 14);
            if (!isPrintable (image, offset, 12) || (image[offset + 12] & 0xFF) > CasioFZDisk.TYPE_PROGRAM || startSector < 2 || startSector >= CasioFZDisk.NUM_SECTORS)
                return false;
            hasFile = true;
        }
        return hasFile;
    }


    /**
     * Test if this is a disk of a Fairlight CMI IIx with at least one voice.
     *
     * @param image The full content of the disk
     * @return True if there is a voice
     */
    private static boolean isFairlight (final byte [] image)
    {
        for (int i = 0; i < FAIRLIGHT_ENTRIES; i++)
        {
            final int offset = FAIRLIGHT_DIRECTORY + i * FAIRLIGHT_ENTRY_SIZE;
            if (offset + FAIRLIGHT_ENTRY_SIZE > image.length)
                return false;
            if (!"VC".equals (readString (image, offset + 8, 2)) || !isPrintable (image, offset, 8))
                continue;
            final int position = ((image[offset + 10] & 0xFF) << 8 | image[offset + 11] & 0xFF) * FAIRLIGHT_BLOCK_SIZE;
            if (position > offset && position < image.length)
                return true;
        }
        return false;
    }


    /**
     * Test if this is a disk of an Akai S900/S950, which starts with the directory.
     *
     * @param image The full content of the disk
     * @return True if there is at least one program or sample and all entries are valid
     */
    private static boolean isAkaiS900 (final byte [] image)
    {
        if (image.length < S900_NUM_ENTRIES * S900_ENTRY_SIZE)
            return false;

        boolean hasContent = false;
        for (int i = 0; i < S900_NUM_ENTRIES; i++)
        {
            final int offset = i * S900_ENTRY_SIZE;
            final int type = image[offset + 16];
            if (type == 0)
                continue;
            if (type < 'A' || type > 'Z' || !isPrintable (image, offset, 10))
                return false;
            final int length = image[offset + 17] & 0xFF | (image[offset + 18] & 0xFF) << 8 | (image[offset + 19] & 0xFF) << 16;
            final int startBlock = readUnsigned16 (image, offset + 20);
            if (length == 0 || startBlock == 0 || (long) startBlock * S900_BLOCK_SIZE >= image.length)
                return false;
            hasContent |= type == 'P' || type == 'S';
        }
        return hasContent;
    }


    /**
     * Test if this is a disk of an Akai S1000/S3000. The first partition starts with its size
     * followed by the directory of the volumes.
     *
     * @param data The start of the disk
     * @param length The length of the full disk image
     * @return True if there is at least one volume and the directory is valid
     */
    private static boolean isAkaiS1000 (final byte [] data, final long length)
    {
        if (data.length < S1000_DIRECTORY + S1000_NUM_ENTRIES * S1000_ENTRY_SIZE)
            return false;
        final int numBlocks = readUnsigned16 (data, 0);
        if (numBlocks == 0 || numBlocks > S1000_MAX_BLOCKS)
            return false;

        boolean hasVolume = false;
        for (int i = 0; i < S1000_NUM_ENTRIES; i++)
        {
            final int offset = S1000_DIRECTORY + i * S1000_ENTRY_SIZE;
            final int type = readUnsigned16 (data, offset + 12);
            // Not used or not formatted
            if (type == 0 || type == 0xE5E5)
                continue;
            if (type != AkaiVolumeType.S1000.getTypeId () && type != AkaiVolumeType.S3000_PRE.getTypeId () && type != AkaiVolumeType.S3000.getTypeId ())
                return false;
            for (int c = 0; c < S1000_NAME_LENGTH; c++)
                if ((data[offset + c] & 0xFF) > S1000_MAX_CHARACTER)
                    return false;
            final int startBlock = readUnsigned16 (data, offset + 14);
            hasVolume |= startBlock > 0 && startBlock < numBlocks && (long) startBlock * AkaiDiskImage.AKAI_BLOCK_SIZE < length;
        }
        return hasVolume;
    }


    private static boolean isPrintable (final byte [] data, final int offset, final int length)
    {
        for (int i = 0; i < length; i++)
        {
            final int character = data[offset + i] & 0xFF;
            if (character < 0x20 || character > 0x7E)
                return false;
        }
        return true;
    }


    private static int readUnsigned16 (final byte [] data, final int offset)
    {
        return data[offset] & 0xFF | (data[offset + 1] & 0xFF) << 8;
    }


    private static String readString (final byte [] data, final int offset, final int length)
    {
        return offset + length > data.length ? "" : new String (data, offset, length, StandardCharsets.ISO_8859_1);
    }
}
