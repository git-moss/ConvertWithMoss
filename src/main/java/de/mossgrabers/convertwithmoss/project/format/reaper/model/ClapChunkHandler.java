// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper.model;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;


/**
 * The data of a CLAP chunk in the Reaper project file. Reaper stores only the state of the plug-in.
 * In a preset file the state follows a header: the text 'clap', the length of the plug-in ID (4
 * bytes, big-endian) and the plug-in ID.
 *
 * @author Jürgen Moßgraber
 */
public class ClapChunkHandler extends DeviceChunkHandler
{
    private static final byte [] MAGIC         = "clap".getBytes (StandardCharsets.US_ASCII);
    private static final int     HEADER_LENGTH = MAGIC.length + Integer.BYTES;

    private final String         pluginID;


    /**
     * Constructor.
     *
     * @param pluginID The ID of the plug-in
     */
    public ClapChunkHandler (final String pluginID)
    {
        this.pluginID = pluginID;
    }


    /** {@inheritDoc} */
    @Override
    public void chunkToFile (final Chunk chunk, final OutputStream out) throws IOException
    {
        final Optional<Node> stateNode = chunk.getChildNode ("STATE");
        if (stateNode.isEmpty () || !(stateNode.get () instanceof final Chunk stateChunk))
            throw new IOException ("IDS_NOTIFY_NO_CLAP_STATE");

        final ByteArrayOutputStream state = new ByteArrayOutputStream ();
        for (final Node childNode: stateChunk.getChildNodes ())
            state.write (this.decoder.decode (childNode.getName ().trim ()));

        final byte [] idData = this.pluginID.getBytes (StandardCharsets.UTF_8);
        out.write (MAGIC);
        out.write (ByteBuffer.allocate (Integer.BYTES).putInt (idData.length).array ());
        out.write (idData);
        out.write (removeHeader (state.toByteArray ()));
    }


    /** {@inheritDoc} */
    @Override
    public void fileToChunk (final InputStream in, final Chunk chunk) throws IOException
    {
        final byte [] data = removeHeader (in.readAllBytes ());
        final Chunk stateChunk = new Chunk ();
        stateChunk.setName ("STATE");
        chunk.addChildNode (stateChunk);
        stateChunk.addLines (this.encoder.encode (data));
    }


    /**
     * Remove the header of a preset file if there is one. Previous versions of the converter
     * created preset files without the header and Reaper projects which contain it.
     *
     * @param data The content of the preset file or of the state in the Reaper project
     * @return The state of the plug-in
     */
    private static byte [] removeHeader (final byte [] data)
    {
        if (data.length < HEADER_LENGTH || !Arrays.equals (data, 0, MAGIC.length, MAGIC, 0, MAGIC.length))
            return data;
        final int idLength = ByteBuffer.wrap (data, MAGIC.length, Integer.BYTES).getInt ();
        if (idLength < 0 || idLength > data.length - HEADER_LENGTH)
            return data;
        return Arrays.copyOfRange (data, HEADER_LENGTH + idLength, data.length);
    }
}
