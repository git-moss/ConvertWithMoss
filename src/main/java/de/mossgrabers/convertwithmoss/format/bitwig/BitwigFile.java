// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject.Field;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject.ObjectString;
import de.mossgrabers.tools.ui.Functions;


/**
 * The container which is used by all files of Bitwig Studio, e.g. presets and projects. It consists
 * of a header, metadata, a tree of objects and an optional ZIP archive with the samples.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigFile
{
    /** The name of the metadata with the version of Bitwig Studio. */
    public static final String        APPLICATION_VERSION = "application_version_name";

    private static final String       MAGIC               = "BtWg";
    private static final String       METADATA_ID         = "meta";
    /** The magic text, the format and the offset of the body are identical in all versions. */
    private static final int          HEADER_START        = 24;
    private static final int          FORMAT_LENGTH       = 12;
    /** The first part of the format of written files. */
    private static final String       FORMAT_VERSION      = "0003";
    /** The second part of the format of files which contain no encryption. */
    private static final String       FORMAT_PLAIN        = "0002";
    /** The complete header of a file without metadata and ZIP archive. */
    private static final String       BLOCK_HEADER        = "BtWg0003000200000000002b000000000000000001\n";
    private static final int          METADATA_PADDING    = 5000;
    private static final int          METADATA_ENTRY      = 1;
    private static final int          METADATA_START      = 4;
    private static final String       ERROR_BROKEN_FILE   = "IDS_BITWIG_BROKEN_FILE";

    private static final int          CLASS_NULL          = 0;
    private static final int          CLASS_REFERENCE     = 1;
    private static final int          CLASS_END_OF_LIST   = 3;
    private static final int          UTF16_FLAG          = 0x80000000;

    private final String              format;
    private final Map<String, Object> metadata            = new LinkedHashMap<> ();
    private final BitwigObject        rootObject;


    /**
     * Constructor. Reads only the objects but not the samples.
     *
     * @param file The file to read
     * @param notifier Where to log the version
     * @param versionMessageID The ID of the message for the version
     * @throws IOException Could not read the file
     */
    public BitwigFile (final File file, final INotifier notifier, final String versionMessageID) throws IOException
    {
        try (final InputStream in = new FileInputStream (file))
        {
            final byte [] headerData = in.readNBytes (HEADER_START);
            final String header = new String (headerData, StandardCharsets.US_ASCII);
            if (headerData.length < HEADER_START || !header.startsWith (MAGIC))
                throw new IOException (Functions.getMessage ("IDS_BITWIG_NOT_A_BITWIG_FILE"));

            int position = MAGIC.length ();
            this.format = header.substring (position, position + FORMAT_LENGTH);
            if (!FORMAT_PLAIN.equals (this.format.substring (4, 8)))
                throw new IOException (Functions.getMessage ("IDS_BITWIG_ENCRYPTED"));
            position += FORMAT_LENGTH;
            final long bodyOffset = parseOffset (header.substring (position));
            final int headerLength = getHeaderLength (this.format);
            final String headerEnd = new String (in.readNBytes (headerLength - HEADER_START), StandardCharsets.US_ASCII);
            final long zipOffset = parseZipOffset (headerEnd);
            final long endOffset = zipOffset == 0 ? file.length () : zipOffset;
            if (bodyOffset < headerLength || bodyOffset > endOffset || endOffset > Integer.MAX_VALUE)
                throw new IOException (Functions.getMessage (ERROR_BROKEN_FILE));

            final byte [] metadataContent = in.readNBytes ((int) bodyOffset - headerLength);
            this.readMetadata (new ObjectReader (metadataContent));

            // The content of a file from a newer version might not be readable
            final String version = this.metadata.get (APPLICATION_VERSION) instanceof final String text && !text.isBlank () ? text : "?";
            notifier.log (versionMessageID, version, this.format.substring (FORMAT_LENGTH - 4));

            final byte [] body = in.readNBytes ((int) (endOffset - bodyOffset));
            final ObjectReader reader = new ObjectReader (body);
            this.rootObject = reader.readObject ();
            // There are no lengths in the format, this is the only way to detect unknown types
            if (this.rootObject == null || reader.available () != 0)
                throw new IOException (Functions.getMessage (ERROR_BROKEN_FILE));
        }
        catch (final EOFException ex)
        {
            throw new IOException (Functions.getMessage (ERROR_BROKEN_FILE), ex);
        }
    }


    /**
     * Constructor.
     *
     * @param content The content of a file without samples
     * @throws IOException Could not read the content
     */
    public BitwigFile (final byte [] content) throws IOException
    {
        final String header = new String (content, 0, HEADER_START, StandardCharsets.US_ASCII);
        this.format = header.substring (MAGIC.length (), MAGIC.length () + FORMAT_LENGTH);
        final int bodyOffset = (int) parseOffset (header.substring (MAGIC.length () + FORMAT_LENGTH));
        final int headerLength = getHeaderLength (this.format);
        // Files which are stored inside of the metadata contain no metadata
        if (bodyOffset - headerLength > 1)
            this.readMetadata (new ObjectReader (content, headerLength, bodyOffset - headerLength));
        this.rootObject = new ObjectReader (content, bodyOffset, content.length - bodyOffset).readObject ();
    }


    /**
     * Get the metadata, which can be modified.
     *
     * @return The metadata, the values are texts, numbers, booleans or arrays of texts
     */
    public Map<String, Object> getMetadata ()
    {
        return this.metadata;
    }


    /**
     * Get the object which contains all others.
     *
     * @return The object
     */
    public BitwigObject getRootObject ()
    {
        return this.rootObject;
    }


    /**
     * Write the file up to the ZIP archive.
     *
     * @param out Where to write to
     * @param hasArchive True if a ZIP archive is written directly after this
     * @throws IOException Could not write
     */
    public void write (final OutputStream out, final boolean hasArchive) throws IOException
    {
        final ObjectWriter metadataWriter = new ObjectWriter ();
        metadataWriter.writeMetadata (this.metadata);
        final byte [] metadataContent = metadataWriter.toByteArray ();

        final ObjectWriter bodyWriter = new ObjectWriter ();
        bodyWriter.writeObject (this.rootObject);
        final byte [] body = bodyWriter.toByteArray ();

        final String version = FORMAT_VERSION + this.format.substring (FORMAT_VERSION.length ());
        final int bodyOffset = getHeaderLength (version) + metadataContent.length;
        final long zipOffset = hasArchive ? bodyOffset + (long) body.length : 0;
        final String header = MAGIC + version + String.format (Locale.US, "%08x%016x00", Integer.valueOf (bodyOffset), Long.valueOf (zipOffset));

        final BufferedOutputStream bufferedOut = new BufferedOutputStream (out);
        bufferedOut.write (header.getBytes (StandardCharsets.US_ASCII));
        bufferedOut.write (metadataContent);
        bufferedOut.write (body);
        bufferedOut.flush ();
    }


    /**
     * Format an object as a file without any metadata. Such files are used inside of the metadata.
     *
     * @param object The object
     * @return The content of the file
     * @throws IOException Could not write the object
     */
    public static byte [] toBlock (final BitwigObject object) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        out.write (BLOCK_HEADER.getBytes (StandardCharsets.US_ASCII));
        final ObjectWriter writer = new ObjectWriter ();
        writer.writeObject (object);
        out.write (writer.toByteArray ());
        return out.toByteArray ();
    }


    private void readMetadata (final ObjectReader reader) throws IOException
    {
        final int start = reader.in.readInt ();
        if (start != METADATA_START || !METADATA_ID.equals (reader.readString ()))
            throw new IOException (Functions.getMessage (ERROR_BROKEN_FILE));
        while (reader.in.readInt () == METADATA_ENTRY)
        {
            final String key = reader.readString ();
            this.metadata.put (key, reader.readValue (reader.in.readUnsignedByte ()));
        }
    }


    /**
     * Get the length of the header, which depends on the version of the container.
     *
     * @param format The format
     * @return The length in bytes
     * @throws IOException The version is unknown
     */
    private static int getHeaderLength (final String format) throws IOException
    {
        final String version = format.substring (0, 4);
        return switch (version)
        {
            // Up to Bitwig 2.5
            case "0001" -> 40;
            // Only used by Bitwig 2.5 and the beta versions of 3.0
            case "0002" -> 60;
            case FORMAT_VERSION -> 42;
            default -> throw new IOException (Functions.getMessage ("IDS_BITWIG_UNKNOWN_VERSION", version));
        };
    }


    /**
     * Get the offset of the ZIP archive.
     *
     * @param headerEnd The part of the header after the offset of the body
     * @return The offset, 0 if there is no archive
     * @throws IOException The offset is not valid
     */
    private static long parseZipOffset (final String headerEnd) throws IOException
    {
        // The offset has 16 digits. The newest version has 2 more digits after it, the one before
        // has 20 digits in front of it
        final int start = headerEnd.length () > 18 ? headerEnd.length () - 16 : 0;
        return parseOffset (headerEnd.substring (start, start + 16));
    }


    private static long parseOffset (final String text) throws IOException
    {
        try
        {
            return Long.parseLong (text, 16);
        }
        catch (final NumberFormatException ex)
        {
            throw new IOException (Functions.getMessage (ERROR_BROKEN_FILE), ex);
        }
    }


    /**
     * Reads objects. References are resolved to the object itself.
     */
    private static class ObjectReader
    {
        private final DataInputStream    in;
        /** All objects in the order in which they start, which is their number. */
        private final List<BitwigObject> objects = new ArrayList<> ();


        /**
         * Constructor.
         *
         * @param content The data to read
         */
        ObjectReader (final byte [] content)
        {
            this (content, 0, content.length);
        }


        /**
         * Constructor.
         *
         * @param content The data to read
         * @param offset The first byte to read
         * @param length The number of bytes
         */
        ObjectReader (final byte [] content, final int offset, final int length)
        {
            this.in = new DataInputStream (new ByteArrayInputStream (content, offset, length));
        }


        /**
         * Get the number of bytes which were not read.
         *
         * @return The number
         * @throws IOException Could not read
         */
        int available () throws IOException
        {
            return this.in.available ();
        }


        /**
         * Read an object.
         *
         * @return The object, might be null
         * @throws IOException Could not read
         */
        BitwigObject readObject () throws IOException
        {
            return this.readObject (this.in.readInt ());
        }


        private BitwigObject readObject (final int classID) throws IOException
        {
            if (classID == CLASS_NULL)
                return null;
            if (classID == CLASS_REFERENCE)
                return this.readReference ();

            final BitwigObject object = new BitwigObject (classID);
            this.objects.add (object);
            int fieldID;
            while ((fieldID = this.in.readInt ()) != 0)
            {
                final int type = this.in.readUnsignedByte ();
                object.getFields ().add (new Field (fieldID, type, this.readValue (type)));
            }
            return object;
        }


        private BitwigObject readReference () throws IOException
        {
            final int number = this.in.readInt ();
            if (number < 1 || number > this.objects.size ())
                throw new IOException (Functions.getMessage (ERROR_BROKEN_FILE));
            return this.objects.get (number - 1);
        }


        /**
         * Read a text.
         *
         * @return The text
         * @throws IOException Could not read
         */
        String readString () throws IOException
        {
            final int length = this.in.readInt ();
            if ((length & UTF16_FLAG) == 0)
                return new String (this.readBytes (length), StandardCharsets.UTF_8);
            return new String (this.readBytes (2L * (length & ~UTF16_FLAG)), StandardCharsets.UTF_16BE);
        }


        private byte [] readBytes (final long length) throws IOException
        {
            this.checkLength (length);
            return this.in.readNBytes ((int) length);
        }


        private int readCount (final int size) throws IOException
        {
            final int count = this.in.readInt ();
            this.checkLength ((long) count * size);
            return count;
        }


        private void checkLength (final long length) throws IOException
        {
            if (length < 0 || length > this.in.available ())
                throw new EOFException ();
        }


        /**
         * Read the value of a field.
         *
         * @param type The type of the field
         * @return The value
         * @throws IOException Could not read or the type is unknown
         */
        Object readValue (final int type) throws IOException
        {
            switch (type)
            {
                case BitwigObject.TYPE_INT8:
                    return Long.valueOf (this.in.readByte ());
                case BitwigObject.TYPE_INT16:
                    return Long.valueOf (this.in.readShort ());
                case BitwigObject.TYPE_INT32:
                    return Long.valueOf (this.in.readInt ());
                case BitwigObject.TYPE_INT64:
                    return Long.valueOf (this.in.readLong ());
                case BitwigObject.TYPE_BOOLEAN:
                    return Boolean.valueOf (this.in.readBoolean ());
                case BitwigObject.TYPE_FLOAT:
                    return Float.valueOf (this.in.readFloat ());
                case BitwigObject.TYPE_DOUBLE:
                    return Double.valueOf (this.in.readDouble ());
                case BitwigObject.TYPE_STRING:
                    return this.readString ();
                case BitwigObject.TYPE_OBJECT:
                    return this.readObject ();
                case BitwigObject.TYPE_NULL:
                    return null;
                case BitwigObject.TYPE_REFERENCE:
                    return this.readReference ();
                case BitwigObject.TYPE_BYTES:
                    return this.readBytes (this.in.readInt ());
                case BitwigObject.TYPE_UUID:
                    return new UUID (this.in.readLong (), this.in.readLong ());
                case BitwigObject.TYPE_OBJECT_STRING:
                    final BitwigObject object = this.readObject ();
                    return new ObjectString (object, this.readString ());

                case BitwigObject.TYPE_OBJECT_LIST:
                    final List<BitwigObject> list = new ArrayList<> ();
                    int classID;
                    while ((classID = this.in.readInt ()) != CLASS_END_OF_LIST)
                        list.add (this.readObject (classID));
                    return list;

                case BitwigObject.TYPE_OBJECT_MAP:
                    final Map<String, BitwigObject> map = new LinkedHashMap<> ();
                    while (this.in.readUnsignedByte () != 0)
                    {
                        final String key = this.readString ();
                        map.put (key, this.readObject ());
                    }
                    return map;

                case BitwigObject.TYPE_INT_ARRAY:
                    final int [] integers = new int [this.readCount (4)];
                    for (int i = 0; i < integers.length; i++)
                        integers[i] = this.in.readInt ();
                    return integers;

                case BitwigObject.TYPE_COLOR, BitwigObject.TYPE_FLOAT_ARRAY:
                    final float [] floats = new float [type == BitwigObject.TYPE_COLOR ? 4 : this.readCount (4)];
                    for (int i = 0; i < floats.length; i++)
                        floats[i] = this.in.readFloat ();
                    return floats;

                case BitwigObject.TYPE_DOUBLE_ARRAY:
                    final double [] doubles = new double [this.readCount (8)];
                    for (int i = 0; i < doubles.length; i++)
                        doubles[i] = this.in.readDouble ();
                    return doubles;

                case BitwigObject.TYPE_STRING_ARRAY:
                    final String [] texts = new String [this.readCount (4)];
                    for (int i = 0; i < texts.length; i++)
                        texts[i] = this.readString ();
                    return texts;

                default:
                    throw new IOException (Functions.getMessage ("IDS_BITWIG_UNKNOWN_TYPE", Integer.toHexString (type)));
            }
        }
    }


    /**
     * Writes objects. If an object is written again only its number is stored.
     */
    private static class ObjectWriter
    {
        private final ByteArrayOutputStream      content = new ByteArrayOutputStream ();
        private final DataOutputStream           out     = new DataOutputStream (this.content);
        private final Map<BitwigObject, Integer> numbers = new IdentityHashMap<> ();


        /**
         * Get the written data.
         *
         * @return The data
         */
        byte [] toByteArray ()
        {
            return this.content.toByteArray ();
        }


        /**
         * Write the metadata and the padding.
         *
         * @param metadata The metadata
         * @throws IOException Could not write
         */
        void writeMetadata (final Map<String, Object> metadata) throws IOException
        {
            this.out.writeInt (METADATA_START);
            this.writeString (METADATA_ID);
            for (final Map.Entry<String, Object> entry: metadata.entrySet ())
            {
                this.out.writeInt (METADATA_ENTRY);
                this.writeString (entry.getKey ());
                final Object value = entry.getValue ();
                final int type = switch (value)
                {
                    case final Long _ -> BitwigObject.TYPE_INT64;
                    case final Boolean _ -> BitwigObject.TYPE_BOOLEAN;
                    case final Double _ -> BitwigObject.TYPE_DOUBLE;
                    case final Float _ -> BitwigObject.TYPE_FLOAT;
                    case final byte [] _ -> BitwigObject.TYPE_BYTES;
                    case final String [] _ -> BitwigObject.TYPE_STRING_ARRAY;
                    default -> BitwigObject.TYPE_STRING;
                };
                this.writeValue (type, value);
            }
            this.out.writeInt (0);
            this.out.write (" ".repeat (METADATA_PADDING).getBytes (StandardCharsets.US_ASCII));
            this.out.write ('\n');
        }


        /**
         * Write an object.
         *
         * @param object The object, might be null
         * @throws IOException Could not write
         */
        void writeObject (final BitwigObject object) throws IOException
        {
            if (object == null)
            {
                this.out.writeInt (CLASS_NULL);
                return;
            }

            final Integer number = this.numbers.get (object);
            if (number != null)
            {
                this.out.writeInt (CLASS_REFERENCE);
                this.out.writeInt (number.intValue ());
                return;
            }

            this.numbers.put (object, Integer.valueOf (this.numbers.size () + 1));
            this.out.writeInt (object.getClassID ());
            for (final Field field: object.getFields ())
            {
                this.out.writeInt (field.id);
                this.writeValue (field.type, field.value);
            }
            this.out.writeInt (0);
        }


        private void writeString (final String text) throws IOException
        {
            if (StandardCharsets.US_ASCII.newEncoder ().canEncode (text))
            {
                this.out.writeInt (text.length ());
                this.out.write (text.getBytes (StandardCharsets.US_ASCII));
                return;
            }
            this.out.writeInt (text.length () | UTF16_FLAG);
            this.out.write (text.getBytes (StandardCharsets.UTF_16BE));
        }


        /**
         * Write the type and the value of a field.
         *
         * @param type The type of the field. Only used as a hint for integers and objects, since
         *            their type depends on the value
         * @param value The value
         * @throws IOException Could not write
         */
        private void writeValue (final int type, final Object value) throws IOException
        {
            switch (type)
            {
                case BitwigObject.TYPE_INT8, BitwigObject.TYPE_INT16, BitwigObject.TYPE_INT32, BitwigObject.TYPE_INT64:
                    this.writeInteger (((Long) value).longValue ());
                    return;

                case BitwigObject.TYPE_OBJECT, BitwigObject.TYPE_NULL, BitwigObject.TYPE_REFERENCE:
                    final BitwigObject object = (BitwigObject) value;
                    final Integer number = object == null ? null : this.numbers.get (object);
                    if (object == null)
                        this.out.writeByte (BitwigObject.TYPE_NULL);
                    else if (number == null)
                    {
                        this.out.writeByte (BitwigObject.TYPE_OBJECT);
                        this.writeObject (object);
                    }
                    else
                    {
                        this.out.writeByte (BitwigObject.TYPE_REFERENCE);
                        this.out.writeInt (number.intValue ());
                    }
                    return;

                default:
                    this.out.writeByte (type);
                    this.writeContent (type, value);
                    return;
            }
        }


        private void writeInteger (final long value) throws IOException
        {
            if (value == (byte) value)
            {
                this.out.writeByte (BitwigObject.TYPE_INT8);
                this.out.writeByte ((int) value);
            }
            else if (value == (short) value)
            {
                this.out.writeByte (BitwigObject.TYPE_INT16);
                this.out.writeShort ((int) value);
            }
            else if (value == (int) value)
            {
                this.out.writeByte (BitwigObject.TYPE_INT32);
                this.out.writeInt ((int) value);
            }
            else
            {
                this.out.writeByte (BitwigObject.TYPE_INT64);
                this.out.writeLong (value);
            }
        }


        @SuppressWarnings("unchecked")
        private void writeContent (final int type, final Object value) throws IOException
        {
            switch (type)
            {
                case BitwigObject.TYPE_BOOLEAN:
                    this.out.writeBoolean (((Boolean) value).booleanValue ());
                    break;
                case BitwigObject.TYPE_FLOAT:
                    this.out.writeFloat (((Number) value).floatValue ());
                    break;
                case BitwigObject.TYPE_DOUBLE:
                    this.out.writeDouble (((Number) value).doubleValue ());
                    break;
                case BitwigObject.TYPE_STRING:
                    this.writeString ((String) value);
                    break;
                case BitwigObject.TYPE_BYTES:
                    this.out.writeInt (((byte []) value).length);
                    this.out.write ((byte []) value);
                    break;
                case BitwigObject.TYPE_UUID:
                    this.out.writeLong (((UUID) value).getMostSignificantBits ());
                    this.out.writeLong (((UUID) value).getLeastSignificantBits ());
                    break;
                case BitwigObject.TYPE_OBJECT_STRING:
                    this.writeObject (((ObjectString) value).object ());
                    this.writeString (((ObjectString) value).text ());
                    break;

                case BitwigObject.TYPE_OBJECT_LIST:
                    for (final BitwigObject element: (List<BitwigObject>) value)
                        this.writeObject (element);
                    this.out.writeInt (CLASS_END_OF_LIST);
                    break;

                case BitwigObject.TYPE_OBJECT_MAP:
                    for (final Map.Entry<String, BitwigObject> entry: ((Map<String, BitwigObject>) value).entrySet ())
                    {
                        this.out.writeByte (1);
                        this.writeString (entry.getKey ());
                        this.writeObject (entry.getValue ());
                    }
                    this.out.writeByte (0);
                    break;

                case BitwigObject.TYPE_INT_ARRAY:
                    this.out.writeInt (((int []) value).length);
                    for (final int element: (int []) value)
                        this.out.writeInt (element);
                    break;

                case BitwigObject.TYPE_COLOR, BitwigObject.TYPE_FLOAT_ARRAY:
                    if (type == BitwigObject.TYPE_FLOAT_ARRAY)
                        this.out.writeInt (((float []) value).length);
                    for (final float element: (float []) value)
                        this.out.writeFloat (element);
                    break;

                case BitwigObject.TYPE_DOUBLE_ARRAY:
                    this.out.writeInt (((double []) value).length);
                    for (final double element: (double []) value)
                        this.out.writeDouble (element);
                    break;

                case BitwigObject.TYPE_STRING_ARRAY:
                    this.out.writeInt (((String []) value).length);
                    for (final String element: (String []) value)
                        this.writeString (element);
                    break;

                default:
                    throw new IOException (Functions.getMessage ("IDS_BITWIG_UNKNOWN_TYPE", Integer.toHexString (type)));
            }
        }
    }
}
