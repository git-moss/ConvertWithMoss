// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file;

import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;

import de.mossgrabers.convertwithmoss.exception.FormatException;
import de.mossgrabers.tools.ui.Functions;


/**
 * Helper class for dealing reading from streams and data inputs.
 *
 * @author Jürgen Moßgraber
 */
public class StreamUtils
{
    /**
     * Helper class.
     */
    private StreamUtils ()
    {
        // Intentionally empty
    }


    /**
     * Reads and converts 1 byte to a signed integer. Throws an IOException on EOF.
     *
     * @param in The input stream
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readSigned8 (final InputStream in) throws IOException
    {
        final int value = in.read ();
        if (value == -1)
            throw new IOException ("Unexpected end of stream");
        // Converts to signed byte, then widens to int
        return (byte) value;
    }


    /**
     * Reads and converts 1 byte to an integer. Throws an IOException on EOF.
     *
     * @param in The input stream
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readUnsigned8 (final InputStream in) throws IOException
    {
        final int value = in.read ();
        if (value == -1)
            throw new IOException ("Unexpected end of stream");
        // Converts to signed byte, then widens to int
        return (byte) value & 0XFF;
    }


    /**
     * Reads and converts 1 byte to a signed integer. Drops the following byte. Throws an
     * IOException on EOF.
     *
     * @param in The input stream
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readSigned8FromWord (final InputStream in) throws IOException
    {
        final int result = readSigned8 (in);
        in.skipNBytes (1);
        return result;
    }


    /**
     * Reads and converts 1 byte to an unsigned integer. Drops the following byte. Throws an
     * IOException on EOF.
     *
     * @param in The input stream
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readUnsigned8FromWord (final InputStream in) throws IOException
    {
        final int result = readSigned8 (in) & 0XFF;
        in.skipNBytes (1);
        return result;
    }


    /**
     * Reads and converts 2 bytes to a signed integer.
     *
     * @param in The input stream
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readSigned16 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.wrap (in.readNBytes (2));
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getShort ();
    }


    /**
     * Reads and converts 2 bytes to a signed integer from the given array.
     *
     * @param array The input array
     * @param offset The offset into the array
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The converted integer
     */
    public static int readSigned16 (final byte [] array, final int offset, final boolean isBigEndian)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (array, offset, 2);
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getShort ();
    }


    /**
     * Reads and converts 2 bytes to an unsigned integer.
     *
     * @param in The input stream
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readUnsigned16 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final byte [] bytes = in.readNBytes (2);
        if (isBigEndian)
            return bytes[1] & 0xFF | (bytes[0] & 0xFF) << 8;
        return bytes[0] & 0xFF | (bytes[1] & 0xFF) << 8;
    }


    /**
     * Reads and converts 2 bytes to a signed integer.
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readSigned16 (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.wrap (readNBytes (fileAccess, 2));
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getShort ();
    }


    /**
     * Reads and converts 2 bytes to an unsigned integer.
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readUnsigned16 (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        final byte [] bytes = readNBytes (fileAccess, 2);
        if (isBigEndian)
            return bytes[1] & 0xFF | (bytes[0] & 0xFF) << 8;
        return bytes[0] & 0xFF | (bytes[1] & 0xFF) << 8;
    }


    /**
     * Writes an integer as 2 bytes.
     *
     * @param out The output stream
     * @param value The value to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeUnsigned16 (final OutputStream out, final int value, final boolean isBigEndian) throws IOException
    {
        writeUnsigned (out, value, 16, isBigEndian);
    }


    /**
     * Writes an integer as 2 bytes. Same method as writing unsigned but for clarity.
     *
     * @param out The output stream
     * @param value The value to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeSigned16 (final OutputStream out, final int value, final boolean isBigEndian) throws IOException
    {
        writeUnsigned16 (out, value, isBigEndian);
    }


    /**
     * Reads and converts 3 bytes to an unsigned integer.
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readUnsigned24 (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        return readUnsigned24 (readNBytes (fileAccess, 3), isBigEndian);
    }


    /**
     * Reads and converts 3 bytes to an unsigned integer.
     *
     * @param in The input stream
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readUnsigned24 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        return readUnsigned24 (in.readNBytes (3), isBigEndian);
    }


    /**
     * Converts 3 bytes to an unsigned integer.
     *
     * @param bytes The 3 bytes to convert
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     */
    public static int readUnsigned24 (final byte [] bytes, final boolean isBigEndian)
    {
        if (isBigEndian)
            return bytes[2] & 0xFF | (bytes[1] & 0xFF) << 8 | (bytes[0] & 0xFF) << 16;
        return bytes[0] & 0xFF | (bytes[1] & 0xFF) << 8 | (bytes[2] & 0xFF) << 16;
    }


    /**
     * Writes an integer as 3 bytes.
     *
     * @param out The output stream
     * @param value The value to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeUnsigned24 (final OutputStream out, final int value, final boolean isBigEndian) throws IOException
    {
        writeUnsigned (out, value, 24, isBigEndian);
    }


    /**
     * Reads and converts 4 bytes to a signed integer.
     *
     * @param in The input stream
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readSigned32 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.wrap (in.readNBytes (4));
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getInt ();
    }


    /**
     * Reads and converts 4 bytes to an unsigned integer.
     *
     * @param in The input stream
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static long readUnsigned32 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final byte [] bytes = in.readNBytes (4);
        if (isBigEndian)
            return bytes[3] & 0xFF | (bytes[2] & 0xFF) << 8 | (bytes[1] & 0xFF) << 16 | (long) (bytes[0] & 0xFF) << 24;
        return bytes[0] & 0xFF | (bytes[1] & 0xFF) << 8 | (bytes[2] & 0xFF) << 16 | (long) (bytes[3] & 0xFF) << 24;
    }


    /**
     * Writes an integer as 4 bytes. Same method as writing unsigned but for clarity.
     *
     * @param out The output stream
     * @param value The value to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeSigned32 (final OutputStream out, final int value, final boolean isBigEndian) throws IOException
    {
        writeUnsigned32 (out, value, isBigEndian);
    }


    /**
     * Writes an integer as 4 bytes.
     *
     * @param out The output stream
     * @param value The value to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeUnsigned32 (final OutputStream out, final long value, final boolean isBigEndian) throws IOException
    {
        writeUnsigned (out, value, 32, isBigEndian);
    }


    /**
     * Writes an integer as N bits, where N can be 8, 16, 24 or 32.
     *
     * @param out The output stream
     * @param value The value to write
     * @param numBits The number of bits to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeUnsigned (final OutputStream out, final long value, final int numBits, final boolean isBigEndian) throws IOException
    {
        if (isBigEndian)
            for (int offset = numBits - 8; offset >= 0; offset -= 8)
                out.write ((int) (value >> offset & 0xFF));
        else
            for (int offset = 0; offset < numBits; offset += 8)
                out.write ((int) (value >> offset & 0xFF));
    }


    /**
     * Reads and converts 4 bytes to a signed integer.
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static int readSigned32 (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.wrap (readNBytes (fileAccess, 4));
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getInt ();
    }


    /**
     * Reads and converts 4 bytes to an unsigned integer with least significant bytes first.
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static long readUnsigned32 (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        final byte [] bytes = readNBytes (fileAccess, 4);
        if (isBigEndian)
            return bytes[3] & 0xFF | (bytes[2] & 0xFF) << 8 | (bytes[1] & 0xFF) << 16 | (long) (bytes[0] & 0xFF) << 24;
        return bytes[0] & 0xFF | (bytes[1] & 0xFF) << 8 | (bytes[2] & 0xFF) << 16 | (long) (bytes[3] & 0xFF) << 24;
    }


    /**
     * Reads and converts 8 bytes to an unsigned integer.
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static long readUnsigned64 (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.wrap (StreamUtils.readNBytes (fileAccess, 8));
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getLong () & 0xFFFFFFFFFFFFFFFFL;
    }


    /**
     * Reads and converts 8 bytes to an unsigned integer.
     *
     * @param in The input stream
     * @param isBigEndian True if bytes are stored big-endian
     * @return The converted integer
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static long readUnsigned64 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.wrap (in.readNBytes (8));
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getLong () & 0xFFFFFFFFFFFFFFFFL;
    }


    /**
     * Writes an integer as 4 bytes.
     *
     * @param out The output stream
     * @param value The value to write
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian (least
     *            significant bytes first)
     * @throws IOException The stream has been closed and the contained input stream does not
     *             support reading after close, or another I/O error occurs.
     */
    public static void writeUnsigned64 (final OutputStream out, final long value, final boolean isBigEndian) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.allocate (8);
        buffer.order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        buffer.putLong (value);
        out.write (buffer.array ());
    }


    /**
     * First reads an 8 byte unsigned number which indicates the length of the block. The number can
     * be either in big- or little-endian but actually only 4 bytes (up to 4GB) are supported
     * (otherwise an exception is thrown). After that the number of bytes (minus the already read 8
     * byte) are read and returned.
     *
     * @param in The input stream to read from
     * @param isBigEndian True if bytes of the size number are stored big-endian otherwise
     *            little-endian (least significant bytes first)
     * @return The read bytes of the data block
     * @throws IOException Data could not be read
     */
    public static byte [] readBlock64 (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final long blockSize = readUnsigned64 (in, isBigEndian);
        if (blockSize < 8 || blockSize > Integer.MAX_VALUE)
            throw new IOException (Functions.getMessage ("IDS_ERR_DATA_TOO_LARGE"));
        return in.readNBytes ((int) blockSize - 8);
    }


    /**
     * Writes the size of the block as an 8 byte unsigned number either in big- or little-endian but
     * actually only 4 bytes (up to 4GB) are supported which is the maximum length of an array in
     * Java. After that the given bytes are written.
     *
     * @param out The input stream to read from
     * @param data The data of the block to write
     * @param isBigEndian True if bytes of the size number are stored big-endian otherwise
     *            little-endian (least significant bytes first)
     * @throws IOException Data could not be written
     */
    public static void writeBlock64 (final OutputStream out, final byte [] data, final boolean isBigEndian) throws IOException
    {
        writeUnsigned64 (out, data.length + 8L, isBigEndian);
        out.write (data);
    }


    /**
     * Write an LSB 7 bit of a flexible number of bytes.
     *
     * @param out The output stream to write to
     * @param value The value to write
     * @throws IOException Data could not be written
     */
    public static void write7bitNumberLSB (final OutputStream out, final int value) throws IOException
    {
        int number = value;

        while (number > 0)
        {
            int val = number & 0x7F;
            number = number >> 7;

            if (number != 0)
                val |= 0x80;

            out.write (val);
        }
    }


    /**
     * Converts a number of bytes to an unsigned integer with least significant bytes first.
     *
     * @param data The data to convert
     * @return The converted integer
     */
    public static int fromBytesLE (final byte [] data)
    {
        int number = 0;
        for (int i = 0; i < data.length; i++)
            number |= (data[i] & 0xFF) << 8 * i;
        return number;
    }


    /**
     * Converts a number of bytes to an unsigned integer with most significant bytes first.
     *
     * @param data The data to convert
     * @return The converted integer
     */
    public static int fromBytesBE (final byte [] data)
    {
        int number = 0;
        for (int i = data.length - 1; i >= 0; i--)
            number |= (data[i] & 0xFF) << 8 * i;
        return number;
    }


    /**
     * Reads and converts a 4 byte float value.
     *
     * @param in The input stream to read from
     * @return The float value
     * @throws IOException Data could not be read
     */
    public static float readFloatLE (final InputStream in) throws IOException
    {
        return readFloatLE (in.readNBytes (4));
    }


    /**
     * Reads and converts a 4 byte float value.
     *
     * @param in The input stream to read from
     * @param isBigEndian True if bytes of the size number are stored big-endian otherwise
     *            little-endian (least significant bytes first)
     * @return The float value
     * @throws IOException Data could not be read
     */
    public static float readFloat (final InputStream in, final boolean isBigEndian) throws IOException
    {
        return readFloat (in.readNBytes (4), isBigEndian);
    }


    /**
     * Converts and writes a 4 byte float value.
     *
     * @param out The output stream to write to
     * @param value The float value
     * @throws IOException Data could not be written
     */
    public static void writeFloatLE (final OutputStream out, final float value) throws IOException
    {
        out.write (ByteBuffer.allocate (4).order (ByteOrder.LITTLE_ENDIAN).putFloat (value).array ());
    }


    /**
     * Converts a N byte float value.
     *
     * @param data The N byte array
     * @return The float value
     */
    public static float readFloatLE (final byte [] data)
    {
        return ByteBuffer.wrap (data).order (ByteOrder.LITTLE_ENDIAN).getFloat ();
    }


    /**
     * Converts a N byte float value.
     *
     * @param data The N byte array
     * @param isBigEndian True if bytes of the size number are stored big-endian otherwise
     *            little-endian (least significant bytes first)
     * @return The float value
     */
    public static float readFloat (final byte [] data, final boolean isBigEndian)
    {
        return ByteBuffer.wrap (data).order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN).getFloat ();
    }


    /**
     * Converts and writes a 4 byte float value.
     *
     * @param out The output stream to write to
     * @param value The float value
     * @param isBigEndian True if bytes of the size number are stored big-endian otherwise
     *            little-endian (least significant bytes first)
     * @throws IOException Data could not be written
     */
    public static void writeDouble (final OutputStream out, final double value, final boolean isBigEndian) throws IOException
    {
        out.write (ByteBuffer.allocate (8).order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN).putDouble (value).array ());
    }


    /**
     * Converts a 8 byte double value.
     *
     * @param in The input stream to read from
     * @return The double value
     * @param isBigEndian True if bytes of the size number are stored big-endian otherwise
     *            little-endian (least significant bytes first)
     * @throws IOException Data could not be read
     */
    public static double readDouble (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final byte [] data = in.readNBytes (8);
        return ByteBuffer.wrap (data).order (isBigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN).getDouble ();
    }


    /**
     * Read an LSB 7 bit of a flexible number of bytes.
     *
     * @param in The input stream to read from
     * @return Could not read next byte
     * @throws IOException Could not read the number
     */
    public static int [] read7bitNumberLE (final InputStream in) throws IOException
    {
        int number = 0;
        int count = 0;

        byte [] value;

        while ((value = in.readNBytes (1)).length > 0)
        {
            final int val = value[0] & 0x7F;
            final int shift = 7 * count;
            number = val << shift | number;

            if ((value[0] & 0x80) == 0)
                break;

            count++;
        }

        return new int []
        {
            number,
            count + 1
        };
    }


    /**
     * Parses a variable-length little-endian integer from an InputStream.
     *
     * @param in The input stream to read from
     * @return The parsed integer
     * @throws IOException If an I/O error occurs or the stream ends prematurely
     */
    public static int readVariableLengthNumberLE (final InputStream in) throws IOException
    {
        final int length = in.read ();
        if (length < 0 || length > 4)
            throw new IOException ("Invalid byte length: " + length);

        int result = 0;
        for (int i = 0; i < length; i++)
        {
            final int b = in.read ();
            if (b == -1)
                throw new IOException ("Unexpected end of stream");
            // Little-endian
            result |= (b & 0xFF) << 8 * i;
        }

        return result;
    }


    /**
     * Writes a variable-length little-endian integer to an OutputStream. The first byte indicates
     * the number of following bytes (0..4).
     *
     * @param out The output stream to write to
     * @param value The integer to write
     * @throws IOException If an I/O error occurs
     */
    public static void writeVariableLengthNumberLE (final OutputStream out, final int value) throws IOException
    {
        int length = 0;
        for (int v = value; v != 0; v >>>= 8)
            length++;
        out.write (length);
        for (int i = 0; i < length; i++)
            out.write (value >>> 8 * i & 0xFF);
    }


    /**
     * Reads all bytes from an input stream and interprets it as UTF-8 text.
     *
     * @param in The stream to read from
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readUtf8 (final InputStream in) throws IOException
    {
        return readUtf8 (in.readAllBytes ());
    }


    /**
     * Reads all bytes from a buffer and interprets it as UTF-8 text.
     *
     * @param buffer The buffer to read from
     * @return The read text
     */
    public static String readUtf8 (final ByteBuffer buffer)
    {
        final byte [] data = new byte [buffer.remaining ()];
        buffer.get (data);
        return readUtf8 (data);
    }


    /**
     * Reads all bytes from a buffer and interprets it as UTF-8 text.
     *
     * @param data The bytes to interpret as UTF-8
     * @return The UTF-8 text
     */
    private static String readUtf8 (final byte [] data)
    {
        final String content = new String (data, StandardCharsets.UTF_8);
        // Remove UTF-8 BOM
        return content.startsWith ("\uFEFF") ? content.substring (1) : content;
    }


    /**
     * Reads an UTF-16 string.
     *
     * @param in The input stream to read from
     * @param length The number of 2-byte characters to read
     * @return The read string
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @throws IOException Could not read
     */
    public static String readUtf16 (final InputStream in, final int length, final boolean isBigEndian) throws IOException
    {
        return readUtf16 (in.readNBytes (2 * length), isBigEndian);
    }


    /**
     * Reads an UTF-16 string.
     *
     * @param data An array containing the 2-byte characters
     * @return The read string
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     */
    public static String readUtf16 (final byte [] data, final boolean isBigEndian)
    {
        final StringBuilder sb = new StringBuilder (data.length / 2);

        for (int i = 0; i < data.length; i += 2)
        {
            final byte first = data[isBigEndian ? i + 1 : i];
            final byte second = data[isBigEndian ? i : i + 1];
            if (first == 0)
                break;
            sb.append (new String (new byte []
            {
                first,
                second
            }, StandardCharsets.UTF_16LE));
        }
        return sb.toString ();
    }


    /**
     * Reads an UTF-16 string. The length of the string is stored in the first 4 bytes
     * (little-endian). There are no null termination bytes.
     *
     * @param in The input stream to read from
     * @return The read string
     * @throws IOException Could not read the string
     */
    public static String readUtf16WithLength (final InputStream in) throws IOException
    {
        return readUtf16WithLength (in, false);
    }


    /**
     * Reads an UTF-16 string. The length of the string is stored in the first 4 bytes. There are no
     * null termination bytes.
     *
     * @param in The input stream to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The read string
     * @throws IOException Could not read the string
     */
    public static String readUtf16WithLength (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final int size = (int) readUnsigned32 (in, isBigEndian);
        final byte [] content = in.readNBytes (size * 2);
        if (isBigEndian)
            for (int i = 0; i < size; i++)
            {
                final int pos = i * 2;
                final byte store = content[pos];
                content[pos] = content[pos + 1];
                content[pos + 1] = store;
            }
        return new String (content, StandardCharsets.UTF_16LE);
    }


    /**
     * Writes an UTF-16 string. The length of the string is stored in the first 4 bytes
     * (little-endian). There are no null termination bytes.
     *
     * @param out The output stream to write to
     * @param text The read string
     * @throws IOException Could not read the string
     */
    public static void writeUtf16WithLength (final OutputStream out, final String text) throws IOException
    {
        writeUnsigned32 (out, text.length (), false);
        out.write (text.getBytes (StandardCharsets.UTF_16LE));
    }


    /**
     * Reads a number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final InputStream in, final int length) throws IOException
    {
        return readAscii (in, length, StandardCharsets.US_ASCII, false);
    }


    /**
     * Reads a fixed number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @param reverse Reverses the text if true
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final InputStream in, final int length, final boolean reverse) throws IOException
    {
        return readAscii (in, length, StandardCharsets.US_ASCII, reverse);
    }


    /**
     * Reads a fixed number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @param charset The character set to use
     * @param reverse Reverses the text if true
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final InputStream in, final int length, final Charset charset, final boolean reverse) throws IOException
    {
        final byte [] buffer = in.readNBytes (length);
        if (buffer.length != length)
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_ASCII_LENGTH_TOO_SHORT", Integer.toBinaryString (length), Integer.toBinaryString (buffer.length)));
        if (reverse)
            reverseArray (buffer);
        return new String (buffer, charset);
    }


    /**
     * Reads a fixed number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final DataInput in, final int length) throws IOException
    {
        return readAscii (in, length, StandardCharsets.US_ASCII);
    }


    /**
     * Reads a fixed number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @param reverse Reverses the text if true
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final DataInput in, final int length, final boolean reverse) throws IOException
    {
        return readAscii (in, length, StandardCharsets.US_ASCII, reverse);
    }


    /**
     * Reads a fixed number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @param charset The character set to use
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final DataInput in, final int length, final Charset charset) throws IOException
    {
        return readAscii (in, length, charset, false);
    }


    /**
     * Reads a fixed number of bytes from an input stream and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param length The length of the text
     * @param charset The character set to use
     * @param reverse Reverses the text if true
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAscii (final DataInput in, final int length, final Charset charset, final boolean reverse) throws IOException
    {
        final byte [] buffer = new byte [length];
        in.readFully (buffer);
        if (reverse)
            reverseArray (buffer);
        return new String (buffer, charset);
    }


    /**
     * Reads all ASCII characters up to the given stop byte.
     *
     * @param buffer The buffer to read from
     * @param stopByte The byte to stop at
     * @return The read ASCII text
     */
    public static String readAscii (final ByteBuffer buffer, final byte stopByte)
    {
        final StringBuilder sb = new StringBuilder ();
        while (buffer.hasRemaining ())
        {
            final byte b = buffer.get ();
            if (b == stopByte)
                break;
            sb.append ((char) b);
        }
        return sb.toString ();
    }


    /**
     * Writes an ASCII text to an output stream. If it is shorter than the given length it is
     * appended with zeroes.
     *
     * @param out The stream to write to
     * @param text The text to write
     * @param length The length of the text
     * @param reverse Reverses the text if true
     * @throws IOException Could not write
     */
    public static void writeAscii (final OutputStream out, final String text, final int length, final boolean reverse) throws IOException
    {
        final byte [] textData = text.getBytes (StandardCharsets.US_ASCII);
        final byte [] buffer = new byte [length];
        Arrays.fill (buffer, (byte) 0);
        System.arraycopy (textData, 0, buffer, 0, Math.min (textData.length, length));
        if (reverse)
            reverseArray (buffer);
        out.write (buffer);
    }


    /**
     * Reads bytes from an input stream until a zero appears and interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAsciiNullTerminated (final InputStream in) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        int b;
        while ((b = in.read ()) > 0)
            out.write (b);
        return new String (out.toByteArray (), StandardCharsets.US_ASCII);
    }


    /**
     * Reads bytes from an input stream until a zero appears and interprets it as text with the
     * given character set.
     *
     * @param in The stream to read from
     * @param charset The character set to use, must not encode characters with zero bytes
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readNullTerminated (final InputStream in, final Charset charset) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        int b;
        while ((b = in.read ()) > 0)
            out.write (b);
        return new String (out.toByteArray (), charset);
    }


    /**
     * Reads bytes from an input stream until a zero appears or the maximum length is reached and
     * interprets it as ASCII text.
     *
     * @param in The stream to read from
     * @param maxLength The maximum number of ASCII characters to read
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAsciiNullTerminatedMax (final InputStream in, final int maxLength) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        int b;
        while ((b = in.read ()) != 0)
        {
            out.write (b);
            if (out.size () == maxLength)
                break;
        }
        return new String (out.toByteArray (), StandardCharsets.US_ASCII);
    }


    /**
     * Reads a fixed number of ASCII characters from an input stream. Only the odd indices contain
     * an ASCII character, each 2nd byte is null. Which means that twice the number of bytes for
     * each character are read.
     *
     * @param in The stream to read from
     * @param length The length of the text (reads double the number bytes!)
     * @return The read text
     * @throws IOException Could not read
     */
    public static String readAsciiLoByte (final InputStream in, final int length) throws IOException
    {
        final int len = 2 * length;
        final byte [] buffer = in.readNBytes (len);
        if (buffer.length != len)
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_ASCII_LENGTH_TOO_SHORT", Integer.toBinaryString (length), Integer.toBinaryString (buffer.length)));
        final byte [] characters = new byte [length];
        for (int i = 0; i < length; i++)
            characters[i] = buffer[2 * i];
        return new String (characters, StandardCharsets.US_ASCII);
    }


    /**
     * Reads an ASCII string. The first read byte indicates the length of the string.
     *
     * @param in The input stream to read from
     * @return The read ASCII string
     * @throws IOException Could not read
     */
    public static String readAsciiWith1ByteLength (final InputStream in) throws IOException
    {
        final int blocklength = in.read ();
        if (blocklength < 0)
            throw new IOException ("Negative string length.");
        final byte [] blockData = in.readNBytes (blocklength);
        return new String (blockData);
    }


    /**
     * Writes an ASCII text to an output stream. If it is shorter than the given length it is
     * appended with zeroes.
     *
     * @param out The stream to write to
     * @param text The text to write
     * @param length The length of the text
     * @throws IOException Could not write
     */
    public static void writeAscii (final OutputStream out, final String text, final int length) throws IOException
    {
        writeAscii (out, text, length, false);
    }


    /**
     * Writes the bytes of an ASCII text and appends them with a null byte.
     *
     * @param out The stream to write to
     * @param text The text to write
     * @throws IOException Could not write
     */
    public static void writeAsciiNullTerminated (final OutputStream out, final String text) throws IOException
    {
        out.write (text.getBytes (StandardCharsets.US_ASCII));
        out.write (0);
    }


    /**
     * Writes the bytes of a text with the given character set and appends them with a null byte.
     *
     * @param out The stream to write to
     * @param text The text to write
     * @param charset The character set to use, must not encode characters with zero bytes
     * @throws IOException Could not write
     */
    public static void writeNullTerminated (final OutputStream out, final String text, final Charset charset) throws IOException
    {
        out.write (text.getBytes (charset));
        out.write (0);
    }


    /**
     * Writes an ASCII string. The first byte indicates the length of the string.
     *
     * @param out The output stream to write to
     * @param text The ASCII string to write
     * @throws IOException Could not write
     */
    public static void writeAsciiWith1ByteLength (final OutputStream out, final String text) throws IOException
    {
        out.write (text.length ());
        out.write (text.getBytes ());
    }


    /**
     * Reads an ASCII string. The first four read bytes (LE) indicate the length of the string.
     *
     * @param in The input stream to read from
     * @return The read ASCII string
     * @throws IOException Could not read
     */
    public static String readAsciiWith4ByteLength (final InputStream in) throws IOException
    {
        final int blockLength = (int) StreamUtils.readUnsigned32 (in, false);
        try
        {
            final byte [] blockData = in.readNBytes (blockLength);
            if (blockData.length != blockLength)
                throw new IOException (Functions.getMessage ("IDS_NOTIFY_COULD_NOT_READ_STRING", Integer.toString (blockLength), Integer.toString (blockData.length)));
            return new String (blockData);
        }
        catch (final IllegalArgumentException ex)
        {
            throw new IOException (ex);
        }
    }


    /**
     * Reverses the content of the given array.
     *
     * @param buffer The array
     */
    public static void reverseArray (final byte [] buffer)
    {
        for (int i = 0; i < buffer.length / 2; i++)
        {
            final byte temp = buffer[i];
            buffer[i] = buffer[buffer.length - i - 1];
            buffer[buffer.length - i - 1] = temp;
        }
    }


    /**
     * Interprets the byte array as ASCII characters and compares them with the given tag.
     *
     * @param tag The tag
     * @param bytes The byte array
     * @throws FormatException One or more characters do not match
     */
    public static void checkTag (final String tag, final byte [] bytes) throws FormatException
    {
        for (int i = 0; i < bytes.length; i++)
            if ((char) bytes[i] != tag.charAt (i))
                throw new FormatException (tag);
    }


    /**
     * Compares the tag with the string.
     *
     * @param tag The tag
     * @param text The text for comparison
     * @throws FormatException One or more characters do not match
     */
    public static void checkTag (final String tag, final String text) throws FormatException
    {
        if (!text.equals (tag))
            throw new FormatException (tag);
    }


    /**
     * Reads a 4 byte (LSB) Unix timestamp UTC+1, e.g. "0B 0B 64 4D" is 1298402059 is "22.02.2011
     * 20:14:19".
     *
     * @param in The stream to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The timestamp as a date
     * @throws IOException Could not read
     */
    public static Date readTimestamp (final InputStream in, final boolean isBigEndian) throws IOException
    {
        return new Date (readUnsigned32 (in, isBigEndian) * 1000L);
    }


    /**
     * Reads a 4 byte (LSB) Unix timestamp UTC+1, e.g. "0B 0B 64 4D" is 1298402059 (seconds) is
     * "22.02.2011 20:14:19".
     *
     * @param fileAccess The random access file to read from
     * @param isBigEndian True if bytes are stored big-endian
     * @return The timestamp as a date
     * @throws IOException Could not read the timestamp
     */
    public static Date readTimestamp (final RandomAccessFile fileAccess, final boolean isBigEndian) throws IOException
    {
        return new Date (readUnsigned32 (fileAccess, isBigEndian) * 1000L);
    }


    /**
     * Writes a 4 byte (LSB) Unix timestamp UTC+1, e.g. "0B 0B 64 4D" is 1298402059 is "22.02.2011
     * 20:14:19".
     *
     * @param out The stream to write to
     * @param timestamp The timestamp as a date
     * @param isBigEndian True if bytes are stored big-endian
     * @throws IOException Could not read
     */
    public static void writeTimestamp (final OutputStream out, final Date timestamp, final boolean isBigEndian) throws IOException
    {
        writeUnsigned32 (out, (int) (timestamp.getTime () / 1000L), isBigEndian);
    }


    /**
     * Writes a number of zero bytes to the given output stream.
     *
     * @param out The stream to write to
     * @param numBytes The number of bytes to write
     * @throws IOException Could not read
     */
    public static void padBytes (final OutputStream out, final int numBytes) throws IOException
    {
        padBytes (out, numBytes, 0);
    }


    /**
     * Writes a number of identical bytes to the given output stream.
     *
     * @param out The stream to write to
     * @param numBytes The number of bytes to write
     * @param value The value of all bytes
     * @throws IOException Could not read
     */
    public static void padBytes (final OutputStream out, final int numBytes, final int value) throws IOException
    {
        for (int i = 0; i < numBytes; i++)
            out.write (value);
    }


    /**
     * Reads a certain number of bytes from the input stream. The number of bytes is determined from
     * the first 4 bytes (32-bit value).
     *
     * @param in The input stream to read from
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @return The data block without the size bytes
     * @throws IOException Could not read
     */
    public static byte [] readDataBlock (final InputStream in, final boolean isBigEndian) throws IOException
    {
        final int size = (int) StreamUtils.readUnsigned32 (in, isBigEndian);
        return in.readNBytes (size);
    }


    /**
     * Reads a certain number of bytes from the input stream. The number of bytes is determined from
     * the first 4 bytes (32-bit value).
     *
     * @param out The output stream to write to
     * @param data The data block without the size bytes
     * @param isBigEndian True if bytes are stored big-endian otherwise little-endian
     * @throws IOException Could not read
     */
    public static void writeDataBlock (final OutputStream out, final byte [] data, final boolean isBigEndian) throws IOException
    {
        StreamUtils.writeUnsigned32 (out, data.length, isBigEndian);
        out.write (data);
    }


    /**
     * Skip exactly N bytes.
     *
     * @param fileAccess The random access file to read from
     * @param numBytes The number of bytes to skip
     * @throws IOException Could not skip the bytes
     */
    public static void skipNBytes (final RandomAccessFile fileAccess, final int numBytes) throws IOException
    {
        if (fileAccess.skipBytes (numBytes) != numBytes)
            throw new IOException (Functions.getMessage ("IDS_ERR_FILE_CORRUPTED"));
    }


    /**
     * Read exactly N bytes.
     *
     * @param fileAccess The random access file to read from
     * @param numBytes The number of bytes to read
     * @return The read bytes
     * @throws IOException Could not read the bytes
     */
    public static byte [] readNBytes (final RandomAccessFile fileAccess, final int numBytes) throws IOException
    {
        final byte [] buffer = new byte [numBytes];
        if (fileAccess.read (buffer) != numBytes)
            throw new IOException (Functions.getMessage ("IDS_ERR_FILE_CORRUPTED"));
        return buffer;
    }


    /**
     * Read exactly N bytes.
     *
     * @param buffer The buffer to read from
     * @param offset The offset from which to start reading
     * @param numBytes The number of bytes to read
     * @return The read bytes
     */
    public static byte [] readNBytes (final ByteBuffer buffer, final int offset, final int numBytes)
    {
        buffer.position (offset);
        final byte [] data = new byte [numBytes];
        buffer.get (data);
        return data;
    }


    /**
     * Reads one byte and then moves the file pointer back to the beginning of the read.
     *
     * @param fileAccess The random access file to read from
     * @return The read byte
     * @throws IOException Could not read
     */
    public static int peek (final RandomAccessFile fileAccess) throws IOException
    {
        final int value = fileAccess.read ();
        fileAccess.seek (fileAccess.getFilePointer () - 1);
        return value;
    }


    /**
     * Reads a number of bytes and then moves the file pointer back to the beginning of the read.
     *
     * @param fileAccess The random access file to read from
     * @param numBytes The number of bytes to read
     * @param error An error text to include into the exception text in case of an error
     * @return The read bytes
     * @throws IOException Could not read
     */
    public static byte [] peek (final RandomAccessFile fileAccess, final int numBytes, final String error) throws IOException
    {
        final byte [] buffer = new byte [numBytes];
        if (fileAccess.read (buffer) != numBytes)
            throw new IOException (error);
        fileAccess.seek (fileAccess.getFilePointer () - numBytes);
        return buffer;
    }


    /**
     * Write N null bytes into the output stream.
     *
     * @param out The output stream
     * @param count The number of empty bytes to write
     * @throws IOException Could not write
     */
    public static void writeEmpty (final OutputStream out, final int count) throws IOException
    {
        for (int i = 0; i < count; i++)
            out.write (0);
    }


    /**
     * Checks if the given data array only contains zeros.
     *
     * @param data The data to check
     * @return True if empty
     */
    public static boolean onlyZeros (final byte [] data)
    {
        for (final byte element: data)
            if (element != 0)
                return false;
        return true;
    }
}
