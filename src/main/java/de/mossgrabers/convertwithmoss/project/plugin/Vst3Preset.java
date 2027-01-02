// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import de.mossgrabers.convertwithmoss.file.StreamUtils;


/**
 * Supports reading and writing of VST 3 preset files.
 *
 * @author Jürgen Moßgraber
 */
public class Vst3Preset
{
    /** The size of the VST 3 preset header. */
    public static final int     HEADER_SIZE = 48;

    private static final String HEADER_ID   = "VST3";
    private static final String LIST_ID     = "List";


    /** Information about one chunk. */
    public class Vst3ChunkInfo
    {
        /** The ID of the chunk. */
        public String id;
        /** Offset is from the beginning of the file. */
        public long   offset;
        /** The size of the chunk. */
        public long   size;
    }


    /** The IDs of the two default chunks. */
    private static final String [] CHUNK_IDS =
    {
        "Comp",
        "Cont"
    };

    private int                    version;
    private String                 classID;
    private byte []                data;
    private int                    numberOfChunks;
    private Vst3ChunkInfo []       chunkInfos;


    /**
     * Get the version.
     *
     * @return The version
     */
    public int getVersion ()
    {
        return this.version;
    }


    /**
     * Get the unique class ID of the plugin to which the preset belongs.
     *
     * @return The ID
     */
    public String getClassID ()
    {
        return this.classID;
    }


    /**
     * Get the data block.
     *
     * @return The data
     */
    public byte [] getData ()
    {
        return this.data;
    }


    /**
     * Get the chunk information which describes the structure of the data block.
     *
     * @return The chunk information
     */
    public Vst3ChunkInfo [] getChunkInfos ()
    {
        return this.chunkInfos;
    }


    /**
     * Read a preset from an input stream.
     *
     * @param input The input stream to read from
     * @throws IOException Error during read
     */
    public void read (final InputStream input) throws IOException
    {
        if (!HEADER_ID.equals (StreamUtils.readAscii (input, 4)))
            throw new IOException ("Not a VST3 preset file.");

        this.version = StreamUtils.readSigned32 (input, false);
        this.classID = StreamUtils.readAscii (input, 32);

        final long offsetToChunkList = StreamUtils.readUnsigned64 (input, false);

        // Should presets larger 4GB supported?
        final int dataSize = (int) offsetToChunkList - HEADER_SIZE;

        this.data = input.readNBytes (dataSize);

        if (!LIST_ID.equals (StreamUtils.readAscii (input, 4)))
            throw new IOException ("List chunk not found.");

        this.numberOfChunks = StreamUtils.readSigned32 (input, false);
        this.chunkInfos = new Vst3ChunkInfo [this.numberOfChunks];
        for (int i = 0; i < this.numberOfChunks; i++)
        {
            this.chunkInfos[i] = new Vst3ChunkInfo ();
            this.chunkInfos[i].id = StreamUtils.readAscii (input, 4);
            this.chunkInfos[i].offset = StreamUtils.readUnsigned64 (input, false);
            this.chunkInfos[i].size = StreamUtils.readUnsigned64 (input, false);
        }
    }


    /**
     * Writes a VST 3 preset with 1 or 2 default chunks.
     *
     * @param output Where to write the preset to
     * @param classID The unique class ID of the plugin to which the preset belongs
     * @param chunks The content of the chunks
     * @throws IOException Could not write
     */
    public void write (final OutputStream output, final String classID, final List<byte []> chunks) throws IOException
    {
        StreamUtils.writeAscii (output, HEADER_ID, HEADER_ID.length ());

        // Version
        StreamUtils.writeSigned32 (output, 1, false);

        // ASCII-encoded class id - 32 bytes
        StreamUtils.writeAscii (output, classID, classID.length ());

        this.numberOfChunks = chunks.size ();
        this.chunkInfos = new Vst3ChunkInfo [this.numberOfChunks];

        // Calculate the chunk list
        int dataSize = HEADER_SIZE;
        for (int i = 0; i < this.numberOfChunks; i++)
        {
            this.chunkInfos[i] = new Vst3ChunkInfo ();
            this.chunkInfos[i].id = CHUNK_IDS[i];
            this.chunkInfos[i].offset = dataSize;
            this.chunkInfos[i].size = chunks.get (i).length;
            dataSize += this.chunkInfos[i].size;
        }

        // THe offset to the chunk list
        StreamUtils.writeSigned32 (output, dataSize, false);
        StreamUtils.writeSigned32 (output, 0, false);

        // Write the data area
        for (int i = 0; i < this.numberOfChunks; i++)
            output.write (chunks.get (i));

        // Write the list chunk
        StreamUtils.writeAscii (output, LIST_ID, LIST_ID.length ());

        // Number of chunks
        StreamUtils.writeSigned32 (output, this.numberOfChunks, false);

        for (int i = 0; i < this.numberOfChunks; i++)
        {
            StreamUtils.writeAscii (output, this.chunkInfos[i].id, this.chunkInfos[i].id.length ());

            // Note: only chunks up to 4GB supported
            StreamUtils.writeSigned32 (output, (int) this.chunkInfos[i].offset, false);
            StreamUtils.writeSigned32 (output, 0, false);
            StreamUtils.writeSigned32 (output, (int) this.chunkInfos[i].size, false);
            StreamUtils.writeSigned32 (output, 0, false);
        }
    }
}
