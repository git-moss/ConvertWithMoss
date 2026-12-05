// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.CommonRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.RiffChunkId;


/**
 * A chunk of a GigaSampler/GigaStudio file. Since these files can be several gigabytes large, the
 * structure is read with random access and only the content of the (small) parameter chunks is
 * loaded into memory. The audio data is read later on demand from the stored file position.
 *
 * @author Jürgen Moßgraber
 */
public class GigChunk
{
    /** Chunks larger than this are never loaded into memory. */
    private static final long    MAX_LOADED_SIZE = 1024 * 1024L;

    private final int            id;
    private final int            type;
    private final long           position;
    private final long           size;
    private final byte []        data;
    private final List<GigChunk> subChunks       = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param id The ID of the chunk
     * @param type The type of a RIFF or LIST chunk, 0 for all other chunks
     * @param position The position of the chunk data in the file (for lists the position after the
     *            type)
     * @param size The size of the chunk data (for lists without the type)
     * @param data The loaded data of the chunk, null if it was not loaded
     */
    private GigChunk (final int id, final int type, final long position, final long size, final byte [] data)
    {
        this.id = id;
        this.type = type;
        this.position = position;
        this.size = size;
        this.data = data;
    }


    /**
     * Reads the top RIFF chunk and all of its sub-chunks from the given file.
     *
     * @param file The file to read from
     * @return The top chunk
     * @throws IOException Could not read the file or it is not a RIFF file
     */
    public static GigChunk readTopChunk (final RandomAccessFile file) throws IOException
    {
        final List<GigChunk> chunks = readChunks (file, 0, file.length ());
        if (chunks.isEmpty () || chunks.get (0).getId () != CommonRiffChunkId.RIFF_ID.getFourCC ())
            throw new IOException ("Not a RIFF file.");
        return chunks.get (0);
    }


    /**
     * Read all chunks in the given range of the file.
     *
     * @param file The file to read from
     * @param start The position where to start reading
     * @param end The position where the range ends (exclusive)
     * @return The read chunks
     * @throws IOException Could not read the file
     */
    private static List<GigChunk> readChunks (final RandomAccessFile file, final long start, final long end) throws IOException
    {
        final List<GigChunk> chunks = new ArrayList<> ();
        final byte [] header = new byte [12];
        long pos = start;
        while (pos + 8 <= end)
        {
            file.seek (pos);
            file.readFully (header, 0, 8);
            final ByteBuffer buffer = ByteBuffer.wrap (header);
            final int chunkID = buffer.getInt (0);
            buffer.order (ByteOrder.LITTLE_ENDIAN);
            // Some files have a wrong size in the last chunk, therefore, limit it to the range
            final long chunkSize = Math.min (Integer.toUnsignedLong (buffer.getInt (4)), end - pos - 8);

            final GigChunk chunk;
            if (chunkID == CommonRiffChunkId.RIFF_ID.getFourCC () || chunkID == CommonRiffChunkId.LIST_ID.getFourCC ())
            {
                if (chunkSize < 4)
                    break;
                file.readFully (header, 8, 4);
                final int listType = ByteBuffer.wrap (header).getInt (8);
                chunk = new GigChunk (chunkID, listType, pos + 12, chunkSize - 4, null);
                chunk.subChunks.addAll (readChunks (file, pos + 12, pos + 8 + chunkSize));
            }
            else
            {
                // The audio data is only read on demand
                byte [] chunkData = null;
                if (chunkID != DlsRiffChunkId.DATA_ID.getFourCC () && chunkSize <= MAX_LOADED_SIZE)
                {
                    chunkData = new byte [(int) chunkSize];
                    file.readFully (chunkData);
                }
                chunk = new GigChunk (chunkID, 0, pos + 8, chunkSize, chunkData);
            }
            chunks.add (chunk);

            // Chunks are aligned to 2 bytes
            pos += 8 + chunkSize + (chunkSize & 1);
        }
        return chunks;
    }


    /**
     * Get the ID of the chunk.
     *
     * @return The ID
     */
    public int getId ()
    {
        return this.id;
    }


    /**
     * Get the type of a RIFF or LIST chunk.
     *
     * @return The type, 0 for all other chunks
     */
    public int getType ()
    {
        return this.type;
    }


    /**
     * Get the position of the data of the chunk in the file.
     *
     * @return The position
     */
    public long getPosition ()
    {
        return this.position;
    }


    /**
     * Get the size of the chunk data.
     *
     * @return The size in bytes
     */
    public long getSize ()
    {
        return this.size;
    }


    /**
     * Get the loaded data of the chunk.
     *
     * @return The data, empty array if the data was not loaded
     */
    public byte [] getData ()
    {
        return this.data == null ? new byte [0] : this.data;
    }


    /**
     * Get the first sub-chunk with the given ID.
     *
     * @param chunkID The ID of the chunk
     * @return The chunk if found
     */
    public Optional<GigChunk> getSubChunk (final RiffChunkId chunkID)
    {
        final int fourCC = chunkID.getFourCC ();
        for (final GigChunk chunk: this.subChunks)
            if (chunk.id == fourCC)
                return Optional.of (chunk);
        return Optional.empty ();
    }


    /**
     * Get the first sub-list with the given type.
     *
     * @param listType The type of the list
     * @return The list if found
     */
    public Optional<GigChunk> getSubList (final RiffChunkId listType)
    {
        final List<GigChunk> lists = this.getSubLists (listType);
        return lists.isEmpty () ? Optional.empty () : Optional.of (lists.get (0));
    }


    /**
     * Get all sub-lists with the given type.
     *
     * @param listType The type of the list
     * @return The lists
     */
    public List<GigChunk> getSubLists (final RiffChunkId listType)
    {
        final int fourCC = listType.getFourCC ();
        final List<GigChunk> lists = new ArrayList<> ();
        for (final GigChunk chunk: this.subChunks)
            if (chunk.id == CommonRiffChunkId.LIST_ID.getFourCC () && chunk.type == fourCC)
                lists.add (chunk);
        return lists;
    }


    /**
     * Get all sub-chunks.
     *
     * @return The sub-chunks
     */
    public List<GigChunk> getSubChunks ()
    {
        return this.subChunks;
    }


    /**
     * Check if the loaded data contains at least the given number of bytes.
     *
     * @param numBytes The number of bytes
     * @return True if available
     */
    public boolean hasData (final int numBytes)
    {
        return this.data != null && this.data.length >= numBytes;
    }


    /**
     * Read an unsigned byte from the data.
     *
     * @param offset The offset into the data
     * @return The value
     */
    public int getUnsigned8 (final int offset)
    {
        return this.data[offset] & 0xFF;
    }


    /**
     * Read a signed byte from the data.
     *
     * @param offset The offset into the data
     * @return The value
     */
    public int getSigned8 (final int offset)
    {
        return this.data[offset];
    }


    /**
     * Read an unsigned 16-bit little-endian value from the data.
     *
     * @param offset The offset into the data
     * @return The value
     */
    public int getUnsigned16 (final int offset)
    {
        return (this.data[offset] & 0xFF) | (this.data[offset + 1] & 0xFF) << 8;
    }


    /**
     * Read a signed 16-bit little-endian value from the data.
     *
     * @param offset The offset into the data
     * @return The value
     */
    public int getSigned16 (final int offset)
    {
        return (short) this.getUnsigned16 (offset);
    }


    /**
     * Read a signed 32-bit little-endian value from the data.
     *
     * @param offset The offset into the data
     * @return The value
     */
    public int getSigned32 (final int offset)
    {
        return ByteBuffer.wrap (this.data, offset, 4).order (ByteOrder.LITTLE_ENDIAN).getInt ();
    }


    /**
     * Read an unsigned 32-bit little-endian value from the data.
     *
     * @param offset The offset into the data
     * @return The value
     */
    public long getUnsigned32 (final int offset)
    {
        return Integer.toUnsignedLong (this.getSigned32 (offset));
    }


    /**
     * Read a zero terminated ASCII text from the data.
     *
     * @param offset The offset into the data
     * @param maxLength The maximum length of the text
     * @return The text without the trailing zero bytes and white spaces
     */
    public String getAsciiString (final int offset, final int maxLength)
    {
        final int end = Math.min (this.getData ().length, offset + maxLength);
        int length = 0;
        while (offset + length < end && this.data[offset + length] != 0)
            length++;
        return new String (this.data, offset, length, StandardCharsets.ISO_8859_1).trim ();
    }
}
