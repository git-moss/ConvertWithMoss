// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.iso;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;

import de.mossgrabers.convertwithmoss.format.roland.s5xx.S5xxDiskImageHeader;
import de.mossgrabers.convertwithmoss.format.roland.s5xx.S5xxSamplerType;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesDiskImage;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesFloppy;


/**
 * Constants for different CD/Disk formats.
 *
 * @author Jürgen Moßgraber
 */
public class IsoFormatIdentifier
{
    /** The minimum number of bytes the need to be handed to the identifyIso method. */
    public static int            MINIMUM_NUMBER_OF_REQUIRED_BYTES = 0x8010;

    private static final byte [] MPC2000_MAGIC                    =
    {
        (byte) 0xEB,
        (byte) 0xFE,
        (byte) 0x90,
        0x4D,                                                              // M
        0x50,                                                              // P
        0x43,                                                              // C
        0x32,                                                              // 2
        0x30,                                                              // 0
        0x30,                                                              // 0
        0x30,                                                              // 0
        0x20,
        0x00
    };

    private static final byte [] MPC2000XL_MAGIC                  =
    {
        (byte) 0xEB,
        (byte) 0xFE,
        (byte) 0x90,
        0x4D,                                                              // M
        0x50,                                                              // P
        0x43,                                                              // C
        0x32,                                                              // 2
        0x4B,                                                              // K
        0x58,                                                              // X
        0x4C,                                                              // L
        0x20,
        0x00
    };


    /**
     * Constructor.
     */
    protected IsoFormatIdentifier ()
    {
        // Intentionally empty
    }


    /**
     * Identify the format of an ISO file.
     *
     * @param sourceFile The file to identify
     * @return The detected format
     */
    public static IsoFormat identifyIso (final File sourceFile)
    {
        try (final FileInputStream in = new FileInputStream (sourceFile))
        {
            return IsoFormatIdentifier.identifyIso (in.readNBytes (IsoFormatIdentifier.MINIMUM_NUMBER_OF_REQUIRED_BYTES));
        }
        catch (final IOException _)
        {
            return IsoFormat.UNKNOWN;
        }
    }


    /**
     * Identify the format of an ISO file.
     *
     * @param data The data of the ISO file, needs to be at least the first 17924 bytes (use
     *            MINIMUM_NUMBER_OF_REQUIRED_BYTES)
     * @return The identified format or UNKNOWN
     */
    public static IsoFormat identifyIso (final byte [] data)
    {
        if (data == null || data.length < MINIMUM_NUMBER_OF_REQUIRED_BYTES)
            return IsoFormat.UNKNOWN;

        // Yamaha A4000/A5000 hard disk or A3000/A4000/A5000 floppy disk
        if (ASeriesDiskImage.DISK_TAG.equals (readString (data, 0, ASeriesDiskImage.DISK_TAG.length ())) || ASeriesFloppy.isFloppyImage (data))
            return IsoFormat.YAMAHA_A_SERIES;

        // E-mu EOS (Emulator IV series) - the proprietary EMU3 filesystem
        if ("EMU3".equals (readString (data, 0, 4)))
            return IsoFormat.EMU3;

        // Roland S-5xx / S-7xx
        try
        {
            final S5xxDiskImageHeader header = new S5xxDiskImageHeader (new ByteArrayInputStream (data));
            final S5xxSamplerType samplerType = header.getSamplerType ();
            if (samplerType != S5xxSamplerType.UNKNOWN)
            {
                if (samplerType == S5xxSamplerType.S770)
                    return IsoFormat.ROLAND_S7XX;
                return IsoFormat.ROLAND_S5XX;
            }
        }
        catch (final IOException _)
        {
            // Ignore
        }

        // ISO / AKAI family (first byte == 0x00)
        if (data[0] == 0x00)
        {
            // ISO 9660
            final String isoTag = readString (data, 0x8001, 5);
            if ("CD001".equals (isoTag))
                return IsoFormat.ISO_9660;

            // AKAI S3000
            final String tag = readString (data, 17920, 4);
            if ("TAGS".equals (tag))
                return IsoFormat.AKAI_S3000;

            // Roland S-7xx
            final String rolandVersion = readString (data, 5, 3);
            if ("770".equals (rolandVersion))
                return IsoFormat.ROLAND_S7XX;

            if (doesOnlyContain (data, 0x00, 200))
                return IsoFormat.ENSONIQ;

            // AKAI S1000/S1100
            return IsoFormat.AKAI_S1000_S1100;
        }

        // Akai MPC2000
        if (equalsArray (data, MPC2000_MAGIC))
            return IsoFormat.AKAI_MPC2000;

        // Akai MPC2000XL
        if (equalsArray (data, MPC2000XL_MAGIC))
            return IsoFormat.AKAI_MPC2000XL;

        if (doesOnlyContain (data, 0x5B, 200))
            return IsoFormat.ENSONIQ;

        return IsoFormat.UNKNOWN;
    }


    private static boolean doesOnlyContain (final byte [] data, final int value, final int length)
    {
        for (int i = 0; i < length; i++)
            if (data[i] != value)
                return false;
        return true;
    }


    private static String readString (final byte [] data, final int offset, final int length)
    {
        return offset + length > data.length ? "" : new String (data, offset, length);
    }


    private static boolean equalsArray (final byte [] data, final byte [] magic)
    {
        return Arrays.compare (data, 0, magic.length, magic, 0, magic.length) == 0;
    }
}
