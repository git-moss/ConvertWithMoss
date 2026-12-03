// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import de.mossgrabers.convertwithmoss.file.riff.CommonRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.RiffChunkId;


/**
 * Helper functions to create the bytes of RIFF chunks and lists in memory.
 *
 * @author Jürgen Moßgraber
 */
public final class GigChunkBuilder
{
    /**
     * Private due to utility class.
     */
    private GigChunkBuilder ()
    {
        // Intentionally empty
    }


    /**
     * Create a chunk.
     *
     * @param id The ID of the chunk
     * @param data The content of the chunk
     * @return The chunk including its header and the padding byte, if required
     */
    public static byte [] createChunk (final RiffChunkId id, final byte [] data)
    {
        final ByteBuffer buffer = ByteBuffer.allocate (8 + data.length + (data.length & 1)).order (ByteOrder.LITTLE_ENDIAN);
        putFourCC (buffer, id.getFourCC ());
        buffer.putInt (data.length);
        buffer.put (data);
        return buffer.array ();
    }


    /**
     * Create a list.
     *
     * @param type The type of the list
     * @param subChunks The already created sub-chunks of the list
     * @return The list including its header
     */
    public static byte [] createList (final RiffChunkId type, final byte []... subChunks)
    {
        final ByteArrayOutputStream content = new ByteArrayOutputStream ();
        for (final byte [] subChunk: subChunks)
            content.writeBytes (subChunk);
        return createList (type, content.toByteArray ());
    }


    /**
     * Create a list.
     *
     * @param type The type of the list
     * @param content The content of the list (all sub-chunks)
     * @return The list including its header
     */
    public static byte [] createList (final RiffChunkId type, final byte [] content)
    {
        final ByteBuffer buffer = ByteBuffer.allocate (12 + content.length).order (ByteOrder.LITTLE_ENDIAN);
        putFourCC (buffer, CommonRiffChunkId.LIST_ID.getFourCC ());
        buffer.putInt (4 + content.length);
        putFourCC (buffer, type.getFourCC ());
        buffer.put (content);
        return buffer.array ();
    }


    /**
     * Create a chunk which contains a zero terminated ASCII text.
     *
     * @param id The ID of the chunk
     * @param text The text
     * @param fixedLength The fixed length of the chunk, 0 to use the length of the text
     * @return The chunk
     */
    public static byte [] createTextChunk (final RiffChunkId id, final String text, final int fixedLength)
    {
        final byte [] textBytes = text.getBytes (StandardCharsets.ISO_8859_1);
        final int length = fixedLength > 0 ? fixedLength : textBytes.length + 1;
        final byte [] data = new byte [length];
        System.arraycopy (textBytes, 0, data, 0, Math.min (textBytes.length, length - 1));
        return createChunk (id, data);
    }


    /**
     * Create the content of a DLS ID chunk (dlid) with a new random ID.
     *
     * @return The content
     */
    public static byte [] createDlsId ()
    {
        final UUID uuid = UUID.randomUUID ();
        return ByteBuffer.allocate (16).putLong (uuid.getMostSignificantBits ()).putLong (uuid.getLeastSignificantBits ()).array ();
    }


    /**
     * Write a four character code to the buffer. The code is always stored in big-endian order.
     *
     * @param buffer The buffer
     * @param fourCC The code
     */
    public static void putFourCC (final ByteBuffer buffer, final int fourCC)
    {
        buffer.put ((byte) (fourCC >> 24));
        buffer.put ((byte) (fourCC >> 16));
        buffer.put ((byte) (fourCC >> 8));
        buffer.put ((byte) fourCC);
    }
}
