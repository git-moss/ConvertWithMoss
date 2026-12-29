// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper.model;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Base64.Decoder;
import java.util.Base64.Encoder;
import java.util.List;

import de.mossgrabers.convertwithmoss.file.StreamUtils;


/**
 * Reads and writes the state of a VST plug-in in the VST chunk of a Reaper file.
 *
 * @author Jürgen Moßgraber
 */
public class VstChunk
{
    /** The state has an unknown format. */
    public static final int  CHUNK_OPAQUE  = 0xFEED5EEE;
    /** The state contains only the values of the parameters. */
    public static final int  CHUNK_REGULAR = 0xFEED5EEF;

    /** Only can support stereo - other info not available in preset files. */
    public static final int  NUM_CHANNELS  = 2;

    private static final int MAGIC1        = 0xDEADBEEF;
    private static final int MAGIC2        = 0xDEADF00D;

    private final Decoder    decoder       = Base64.getDecoder ();
    private final Encoder    encoder       = Base64.getEncoder ();

    /** The VST ID. */
    public int               vstID;
    /** The data type (at least I guess so). */
    public int               dataType;
    /** Null terminated preset name. */
    public String            presetName;
    /** The name of the program. */
    public String            programName;


    /**
     * Get the state of the plug-in from a device chunk.
     *
     * @param chunk The chunk
     * @return The state
     * @throws IOException Could not read the chunk
     */
    public byte [] chunkToState (final Chunk chunk) throws IOException
    {
        final List<Node> childNodes = new ArrayList<> (chunk.getChildNodes ());
        final String lastLine = childNodes.remove (childNodes.size () - 1).getName ();
        this.readLastLine (this.decoder.decode (lastLine.trim ()));

        final ByteArrayOutputStream baos = new ByteArrayOutputStream ();
        for (final Node childNode: childNodes)
            baos.write (this.decoder.decode (childNode.getName ().trim ()));
        final InputStream in = new ByteArrayInputStream (baos.toByteArray ());

        this.vstID = StreamUtils.readSigned32 (in, false);

        // 0xFEED5EEE or 0xFEED5EEF for the ones with magic numbers set
        this.dataType = StreamUtils.readSigned32 (in, false);
        if (this.dataType != CHUNK_OPAQUE && this.dataType != CHUNK_REGULAR)
            throw new IOException (String.format ("Unsupported data format: %X", Integer.valueOf (this.dataType)));

        // Number of input channels for routing
        final int numInputs = StreamUtils.readSigned32 (in, false);

        // A bit mask array of 8 bytes each, for the input routings
        // bit 0 = input channel 1 is set; bit 63 = input channel 64 is set; etc.
        // The length of the above array is defined by the number of inputs
        // Total size is 8*NumInputs bytes
        in.skipNBytes (8L * numInputs);

        // Number of output channels for routing
        final int numOutputs = StreamUtils.readSigned32 (in, false);

        // Again bit mask array 8 bytes each for outputs this time...
        in.skipNBytes (8L * numOutputs);

        // Size of the VST Data and the 2 magic numbers
        int dataSize = StreamUtils.readSigned32 (in, false);

        // Seems to indicate the magic numbers (0 = magic / regular, 1 = no magic / opaque)
        StreamUtils.readSigned32 (in, false);
        // Found: 100000, 100002, 10000C, 10FFFF
        StreamUtils.readSigned32 (in, false);

        // Magic numbers or already VST data?
        in.mark (2);
        final int magicNumber1 = StreamUtils.readSigned32 (in, false);
        final int magicNumber2 = StreamUtils.readSigned32 (in, false);
        if (magicNumber1 == MAGIC1 && magicNumber2 == MAGIC2)
            dataSize -= 8;
        else
            in.reset ();

        // Read the VST data
        return in.readNBytes (dataSize);
    }


    /**
     * Creates a device chunk from the state of a VST 2 plug-in without a preset file.
     *
     * @param pluginID The ID of the plug-in
     * @param data The state of the plug-in
     * @param isOpaque False if the state contains only the values of the parameters
     * @param numInputs The number of input channels of the plug-in
     * @param chunk The chunk to fill
     * @throws IOException If an error occurs
     */
    public void stateToChunk (final int pluginID, final byte [] data, final boolean isOpaque, final int numInputs, final Chunk chunk) throws IOException
    {
        this.vstID = pluginID;
        this.dataType = isOpaque ? CHUNK_OPAQUE : CHUNK_REGULAR;
        this.programName = "";
        this.presetName = "";
        this.writeChunk (data, numInputs, chunk);
    }


    /**
     * Write the state with the current ID, type and names.
     *
     * @param data The state of the plug-in
     * @param numInputs The number of input channels of the plug-in
     * @param chunk The chunk to fill
     * @throws IOException If an error occurs
     */
    public void writeChunk (final byte [] data, final int numInputs, final Chunk chunk) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();

        StreamUtils.writeSigned32 (out, this.vstID, false);

        /** 0xFEED5EEE or 0xFEED5EEF for the ones with magic numbers set. */
        StreamUtils.writeSigned32 (out, this.dataType, false);

        writeConnections (out, numInputs);
        writeConnections (out, NUM_CHANNELS);

        // Size of the VST Data and the 2 magic numbers
        final boolean isOpaque = this.dataType == CHUNK_OPAQUE;
        StreamUtils.writeSigned32 (out, isOpaque ? data.length : data.length + 8, false);

        // Seems to indicate the magic numbers (0 = magic, 1 = no magic)
        StreamUtils.writeSigned32 (out, isOpaque ? 1 : 0, false);
        // Found: 100000, 100002, 10000C, 10FFFF
        StreamUtils.writeSigned32 (out, 0x100000, false);

        chunk.addLines (this.encoder.encode (out.toByteArray ()));

        out.reset ();

        // Magic numbers or already VST data?
        if (!isOpaque)
        {
            StreamUtils.writeSigned32 (out, MAGIC1, false);
            StreamUtils.writeSigned32 (out, MAGIC2, false);
        }

        // Write the VST data
        out.write (data);

        chunk.addLines (this.encoder.encode (out.toByteArray ()));

        // Last line
        out.reset ();

        StreamUtils.writeNullTerminated (out, this.programName, StandardCharsets.ISO_8859_1);
        StreamUtils.writeNullTerminated (out, this.presetName, StandardCharsets.ISO_8859_1);
        out.write (0x10);
        out.write (0);
        out.write (0);
        out.write (0);
        chunk.addLines (this.encoder.encode (out.toByteArray ()));
    }


    /**
     * Write the number of channels for routing and connect them one by one.
     *
     * @param out The output stream to write to
     * @param numChannels The number of channels
     * @throws IOException Could not write
     */
    private static void writeConnections (final OutputStream out, final int numChannels) throws IOException
    {
        StreamUtils.writeSigned32 (out, numChannels, false);
        for (int i = 0; i < numChannels; i++)
        {
            // A bit mask with 8 bytes
            StreamUtils.writeSigned32 (out, 1 << i, false);
            StreamUtils.writeSigned32 (out, 0, false);
        }
    }


    /**
     * Footer - contains the preset name and some unknown stuff.
     *
     * @param bs The bytes to read
     * @throws IOException Could not read the bytes
     */
    private void readLastLine (final byte [] bs) throws IOException
    {
        if (bs.length <= 1)
        {
            this.programName = "";
            this.presetName = "";
            return;
        }

        final ByteArrayInputStream in = new ByteArrayInputStream (bs);
        this.programName = StreamUtils.readNullTerminated (in, StandardCharsets.ISO_8859_1);
        this.presetName = StreamUtils.readNullTerminated (in, StandardCharsets.ISO_8859_1);

        // Always: 0x10 00 00 00
        in.readNBytes (4);
    }
}
