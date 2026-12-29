// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper.model;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.convertwithmoss.file.StreamUtils;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.VstChunk;
import de.mossgrabers.convertwithmoss.project.plugin.Vst3Preset;
import de.mossgrabers.convertwithmoss.project.plugin.Vst3Preset.Vst3ChunkInfo;
import de.mossgrabers.tools.ui.Functions;


/**
 * The data of a VST chunk in the Reaper project file.
 *
 * @author Jürgen Moßgraber
 */
public class VstChunkHandler extends DeviceChunkHandler
{
    // @formatter:off
    private static final byte [] VST2_CHUNK         = { 'C', 'c', 'n', 'K' };
    private static final byte [] VST2_CHUNK_OPAQUE  = { 'F', 'P', 'C', 'h' };
    private static final byte [] VST2_CHUNK_REGULAR = { 'F', 'x', 'C', 'k' };
    // @formatter:on

    private final boolean        isVST2;
    private final String         deviceID;
    private final VstChunk       vstChunk           = new VstChunk ();


    /**
     * Constructor.
     *
     * @param isVST2 True if VST2 otherwise VST3
     * @param deviceID The device ID, if VST3
     */
    public VstChunkHandler (final boolean isVST2, final String deviceID)
    {
        this.isVST2 = isVST2;
        this.deviceID = deviceID;
    }


    /** {@inheritDoc} */
    @Override
    public void chunkToFile (final Chunk chunk, final OutputStream out) throws IOException
    {
        final byte [] data = this.vstChunk.chunkToState (chunk);
        if (this.isVST2)
            this.writeVST2Preset (out, data);
        else
            this.writeVST3Preset (out, data);
    }


    /** {@inheritDoc} */
    @Override
    public void fileToChunk (final InputStream in, final Chunk chunk) throws IOException
    {
        this.vstChunk.writeChunk (this.isVST2 ? this.readVST2Preset (in) : this.readVST3Preset (in), VstChunk.NUM_CHANNELS, chunk);
    }


    /**
     * Read the state of a VST 2 plug-in from a preset file.
     *
     * @param in Where to read the preset from
     * @return The state in the same format as it is used by Reaper
     * @throws IOException If an error occurs
     */
    public byte [] readState (final InputStream in) throws IOException
    {
        return this.readVST2Preset (in);
    }


    /**
     * Write a VST 2 preset file.
     *
     * @param out The output stream to write to
     * @param data The data to store
     * @throws IOException If an error occurs
     */
    private void writeVST2Preset (final OutputStream out, final byte [] data) throws IOException
    {
        // VST Chunk ID
        out.write (VST2_CHUNK);

        // Size of this chunk
        StreamUtils.writeSigned32 (out, 48 + data.length, true);

        // 'FPCh' (opaque chunk)
        final boolean isOpaque = this.vstChunk.dataType == VstChunk.CHUNK_OPAQUE;
        if (isOpaque)
            out.write (VST2_CHUNK_OPAQUE);
        else
            out.write (VST2_CHUNK_REGULAR);

        // Format version (currently 1)
        StreamUtils.writeSigned32 (out, 1, true);

        // FX unique ID
        StreamUtils.writeSigned32 (out, this.vstChunk.vstID, true);

        // FX version - the info is not available, so set it always to 1
        StreamUtils.writeSigned32 (out, 1, true);

        // Number of parameters
        StreamUtils.writeSigned32 (out, isOpaque ? 0 : data.length / 4, true);

        // Program name (null-terminated ASCII string)
        final String name = this.getPresetName ();
        final byte [] bytes = name.getBytes (StandardCharsets.US_ASCII);
        out.write (bytes);
        for (int i = 0; i < 28 - bytes.length; i++)
            out.write (0);

        // Write size
        if (isOpaque)
        {
            StreamUtils.writeSigned32 (out, data.length, true);
            out.write (data);
        }
        else
            out.write (swapByteOrder (data));
    }


    /**
     * Read a VST 2 preset file.
     *
     * @param in The output stream to write to
     * @return The read preset data
     * @throws IOException If an error occurs
     */
    private byte [] readVST2Preset (final InputStream in) throws IOException
    {
        // VST Chunk ID
        in.skipNBytes (4);

        // Size of this chunk (the following data, header is 48 bytes)
        StreamUtils.readSigned32 (in, true);

        final boolean isOpaque = "FPCh".equals (StreamUtils.readAscii (in, 4));
        this.vstChunk.dataType = isOpaque ? VstChunk.CHUNK_OPAQUE : VstChunk.CHUNK_REGULAR;

        // Format version (currently 1)
        StreamUtils.readSigned32 (in, true);

        // FX unique ID
        this.vstChunk.vstID = StreamUtils.readSigned32 (in, true);

        // FX version - the info is not available, so set it always to 1
        StreamUtils.readSigned32 (in, true);

        // Number of parameters
        StreamUtils.readSigned32 (in, true);

        // Program name (null-terminated ASCII string)
        // The name is filled up with zeros
        final String name = new String (in.readNBytes (28), StandardCharsets.US_ASCII);
        final int end = name.indexOf (0);
        this.vstChunk.presetName = end < 0 ? name : name.substring (0, end);

        // Data size
        if (isOpaque)
            StreamUtils.readSigned32 (in, true);

        this.vstChunk.programName = "";

        final byte [] data = in.readAllBytes ();
        return isOpaque || !isBigEndian (data) ? data : swapByteOrder (data);
    }


    /**
     * The values of the parameters are big-endian in preset files but files which were created by
     * the converter up to version 1.2.14 contain them little-endian.
     *
     * @param data The values of the parameters (float)
     * @return True if all values are plausible as big-endian numbers
     */
    private static boolean isBigEndian (final byte [] data)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (data);
        while (buffer.remaining () >= 4)
        {
            final double value = Math.abs (buffer.getFloat ());
            if (value != 0 && !(value > 1e-12 && value < 1e6))
                return false;
        }
        return true;
    }


    private static byte [] swapByteOrder (final byte [] data)
    {
        final byte [] result = data.clone ();
        for (int i = 0; i + 3 < data.length; i += 4)
            for (int j = 0; j < 4; j++)
                result[i + j] = data[i + 3 - j];
        return result;
    }


    /**
     * Write a VST 3 preset file.
     *
     * @param out The output stream to write to
     * @param data The data to write
     * @throws IOException If an error occurs
     */
    private void writeVST3Preset (final OutputStream out, final byte [] data) throws IOException
    {
        // The Reaper data block has the following structure:
        // 4 bytes: Length of the first chunk
        // 4 bytes: Reserved for future use (always 01 00 00 00)
        // n bytes: The first chunk
        // 4 bytes: Length of the second chunk
        // 4 bytes: Reserved for future use (always 00 00 00 00)
        // n bytes: The second chunk (may be empty)

        final List<byte []> chunks = new ArrayList<> ();

        final ByteArrayInputStream bais = new ByteArrayInputStream (data);
        while (bais.available () > 8)
        {
            final int length = StreamUtils.readSigned32 (bais, false);
            bais.skipNBytes (4);
            chunks.add (bais.readNBytes (length));
        }

        if (chunks.size () > 2)
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_MORE_THAN_2_VST3_CHUNKS"));

        new Vst3Preset ().write (out, this.deviceID, chunks);
    }


    /**
     * Read a VST 3 preset file.
     *
     * @param in The output stream to write to
     * @return The read preset data
     * @throws IOException If an error occurs
     */
    private byte [] readVST3Preset (final InputStream in) throws IOException
    {
        final Vst3Preset preset = new Vst3Preset ();
        preset.read (in);

        // Still no idea what is used here by Reaper, could be retrieved from Reaper VST cache
        // file if necessary but is now (since around 6.4x) loaded anyway
        this.vstChunk.vstID = 0;

        this.vstChunk.dataType = VstChunk.CHUNK_OPAQUE;

        final byte [] data = preset.getData ();
        final Vst3ChunkInfo [] chunkInfos = preset.getChunkInfos ();
        // Note: dataSize is: data.length + 8 * chunkInfos.length

        final ByteArrayOutputStream out = new ByteArrayOutputStream ();

        for (int i = 0; i < chunkInfos.length; i++)
        {
            StreamUtils.writeSigned32 (out, (int) chunkInfos[i].size, false);
            StreamUtils.writeSigned32 (out, i == 0 ? 0x01000000 : 0, false);

            final int offset = (int) (chunkInfos[i].offset - Vst3Preset.HEADER_SIZE);
            out.write (data, offset, (int) chunkInfos[i].size);
        }

        this.vstChunk.programName = "";
        this.vstChunk.presetName = "";

        return out.toByteArray ();
    }


    /**
     * Get the preset name limited to a maximum of 28 character. If the preset name is not available
     * try the program name.
     *
     * @return The name
     */
    private String getPresetName ()
    {
        final String name = this.vstChunk.presetName.isBlank () ? this.vstChunk.programName : this.vstChunk.presetName;
        return name.length () < 28 ? name : name.substring (0, 27);
    }
}
