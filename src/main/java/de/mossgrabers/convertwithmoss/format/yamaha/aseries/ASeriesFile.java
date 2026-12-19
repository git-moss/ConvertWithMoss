// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;


/**
 * Common structure of the files of the Yamaha A3000/A4000/A5000 samplers. Every file starts with
 * the 12 character tag 'FSFSDEV3SPLX' followed by the 4 character kind of the file: SMPL (the audio
 * of a wave), SBNK (a sample: the parameters which play one or two waves), SBAC (a sample bank) and
 * PROG (a program). The object name follows at 0x32. All numbers are stored big-endian.
 *
 * @author Jürgen Moßgraber
 */
public final class ASeriesFile
{
    /** The kind of a wave file. */
    public static final String KIND_WAVE        = "SMPL";
    /** The kind of a sample file. */
    public static final String KIND_SAMPLE      = "SBNK";
    /** The kind of a sample bank file. */
    public static final String KIND_SAMPLE_BANK = "SBAC";
    /** The kind of a program file. */
    public static final String KIND_PROGRAM     = "PROG";

    /** The tag at the start of every file. */
    public static final String TAG              = "FSFSDEV3SPLX";
    /** The offset of the object name. */
    public static final int    OFFSET_NAME      = 0x32;
    /** The length of an object name. */
    public static final int    NAME_LENGTH      = 16;


    /**
     * Private constructor for utility class.
     */
    private ASeriesFile ()
    {
        // Intentionally empty
    }


    /**
     * Get the kind of a file.
     *
     * @param data The content of the file
     * @return The kind, e.g. SMPL, or null if the data is not an A-series file
     */
    public static String getKind (final byte [] data)
    {
        if (data == null || data.length < 0x42)
            return null;
        if (!TAG.equals (new String (data, 0, 12, StandardCharsets.US_ASCII)))
            return null;
        return new String (data, 12, 4, StandardCharsets.US_ASCII);
    }


    /**
     * Read a name which is padded with spaces or zeros.
     *
     * @param data The data
     * @param offset The offset of the name
     * @param length The length of the name field
     * @return The name without the padding
     */
    public static String readName (final byte [] data, final int offset, final int length)
    {
        final StringBuilder sb = new StringBuilder ();
        for (int i = 0; i < length && offset + i < data.length; i++)
        {
            final int c = data[offset + i] & 0xFF;
            sb.append (c < 0x20 || c > 0x7E ? ' ' : (char) c);
        }
        return sb.toString ().stripTrailing ();
    }


    /**
     * Write a name padded with spaces.
     *
     * @param data The data
     * @param offset The offset of the name
     * @param length The length of the name field
     * @param name The name
     */
    public static void writeName (final byte [] data, final int offset, final int length, final String name)
    {
        final String n = toDeviceName (name, length);
        for (int i = 0; i < length; i++)
            data[offset + i] = (byte) (i < n.length () ? n.charAt (i) : ' ');
    }


    /**
     * Convert a name to the characters which the device can display and shorten it to the given
     * length.
     *
     * @param name The name
     * @param length The maximum length
     * @return The converted name
     */
    public static String toDeviceName (final String name, final int length)
    {
        final StringBuilder sb = new StringBuilder ();
        for (int i = 0; i < name.length () && sb.length () < length; i++)
        {
            final char c = name.charAt (i);
            // A '/' would end up as a folder separator in an exported volume
            sb.append (c < 0x20 || c > 0x7E || c == '/' || c == '\\' ? '_' : c);
        }
        return sb.toString ().stripTrailing ();
    }


    /**
     * Read an unsigned 16-bit big-endian value.
     *
     * @param data The data
     * @param offset The offset
     * @return The value
     */
    public static int readUnsigned16 (final byte [] data, final int offset)
    {
        return (data[offset] & 0xFF) << 8 | data[offset + 1] & 0xFF;
    }


    /**
     * Read a 32-bit big-endian value.
     *
     * @param data The data
     * @param offset The offset
     * @return The value
     */
    public static int readInt32 (final byte [] data, final int offset)
    {
        return (data[offset] & 0xFF) << 24 | (data[offset + 1] & 0xFF) << 16 | (data[offset + 2] & 0xFF) << 8 | data[offset + 3] & 0xFF;
    }


    /**
     * Write a 16-bit big-endian value.
     *
     * @param data The data
     * @param offset The offset
     * @param value The value
     */
    public static void writeUnsigned16 (final byte [] data, final int offset, final int value)
    {
        data[offset] = (byte) (value >> 8);
        data[offset + 1] = (byte) value;
    }


    /**
     * Write a 32-bit big-endian value.
     *
     * @param data The data
     * @param offset The offset
     * @param value The value
     */
    public static void writeInt32 (final byte [] data, final int offset, final int value)
    {
        data[offset] = (byte) (value >> 24);
        data[offset + 1] = (byte) (value >> 16);
        data[offset + 2] = (byte) (value >> 8);
        data[offset + 3] = (byte) value;
    }


    /**
     * Convert a hex string (spaces allowed) into bytes.
     *
     * @param hex The hex string
     * @return The bytes
     */
    static byte [] fromHex (final String hex)
    {
        return HexFormat.of ().parseHex (hex.replace (" ", ""));
    }
}
