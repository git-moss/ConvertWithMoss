// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.su700;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;


/**
 * A sample of the Yamaha SU700 (*.SSP). The file has the structure of an AIFF file but the audio is
 * stored in one APPL chunk for each channel instead of a SSND chunk.
 *
 * @author Jürgen Moßgraber
 */
class Su700Sample
{
    private static final int  HEADER_SIZE          = 12;
    private static final int  CHUNK_HEADER_SIZE    = 8;
    private static final int  COMMON_SIZE          = 18;
    /** The size of the APPL chunk in front of the padding. */
    private static final int  AUDIO_HEADER_SIZE    = 10;
    private static final int  EXPONENT_BIAS        = 0x400E;
    /** The device moves an invalid end by this number of frames in front of the end. */
    private static final int  DEFAULT_END_DISTANCE = 5;

    private String            name                 = "";
    private int               numChannels          = 0;
    private int               numFrames            = 0;
    private int               bitDepth             = 0;
    private int               sampleRate           = 0;
    private int               start                = 0;
    private int               end                  = -1;
    private final byte [] []  channels             = new byte [2] [];
    private final ISampleData sampleData;


    /**
     * Constructor.
     *
     * @param content The content of a SSP file
     * @throws IOException The content is not valid
     */
    Su700Sample (final byte [] content) throws IOException
    {
        if (content.length < HEADER_SIZE || !"FORM".equals (readText (content, 0, 4)) || !"AIFF".equals (readText (content, 8, 4)))
            throw new IOException ("Not a SSP file.");

        final ByteBuffer data = ByteBuffer.wrap (content);
        int offset = HEADER_SIZE;
        while (offset + CHUNK_HEADER_SIZE <= content.length)
        {
            final String id = readText (content, offset, 4);
            final long chunkSize = data.getInt (offset + 4) & 0xFFFFFFFFL;
            final int position = offset + CHUNK_HEADER_SIZE;
            final int size = (int) Math.min (chunkSize, (long) content.length - position);
            switch (id)
            {
                case "COMM" -> this.readCommon (data, position, size);
                case "MARK" -> this.readMarkers (data, position, size);
                case "NAME" -> this.name = readText (content, position, size).trim ();
                case "APPL" -> this.readAudio (data, position, size);
                default -> {
                    // INST is not used by the device
                }
            }
            final long next = position + chunkSize + (chunkSize & 1);
            if (next > content.length)
                break;
            offset = (int) next;
        }

        if (this.numFrames <= 0)
            throw new IOException ("The COMM chunk is missing.");
        // The right channel is optional to rescue the left one of an incomplete file
        if (this.channels[0] == null)
            throw new IOException ("The audio is missing.");
        if (this.numChannels == 2 && this.channels[1] == null)
            this.numChannels = 1;
        this.sampleData = this.createSampleData ();
        this.checkRange ();
    }


    /**
     * Get the name.
     *
     * @return The name, may be empty
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the start of the played range.
     *
     * @return The first played frame
     */
    public int getStart ()
    {
        return this.start;
    }


    /**
     * Get the end of the played range.
     *
     * @return The frame after the last played one
     */
    public int getEnd ()
    {
        return this.end + 1;
    }


    /**
     * Get the audio.
     *
     * @return The audio with 16 bit
     */
    public ISampleData getSampleData ()
    {
        return this.sampleData;
    }


    /**
     * Read the format of the audio.
     *
     * @param data The content of the file
     * @param position The start of the content of the chunk
     * @param size The size of the chunk
     * @throws IOException The format is not supported
     */
    private void readCommon (final ByteBuffer data, final int position, final int size) throws IOException
    {
        if (size < COMMON_SIZE)
            throw new IOException ("The COMM chunk is too short.");
        this.numChannels = data.getShort (position);
        this.numFrames = data.getInt (position + 2);
        this.bitDepth = data.getShort (position + 6);
        if (this.numChannels < 1 || this.numChannels > 2 || this.bitDepth != 8 && this.bitDepth != 16)
            throw new IOException ("Unsupported audio format: " + this.numChannels + " channels, " + this.bitDepth + " bit.");
        // The device as well only uses the first 16 bits of the mantissa
        final int shift = EXPONENT_BIAS - data.getShort (position + 8);
        this.sampleRate = shift < 0 || shift > 15 ? 0 : (data.getShort (position + 10) & 0xFFFF) >> shift;
        if (this.sampleRate == 0)
            throw new IOException ("Invalid sample rate.");
    }


    /**
     * Read the start and end of the played range. They are identified by the ID of the marker, not
     * by its name.
     *
     * @param data The content of the file
     * @param position The start of the content of the chunk
     * @param size The size of the chunk
     */
    private void readMarkers (final ByteBuffer data, final int position, final int size)
    {
        if (size < 2)
            return;
        final int numMarkers = data.getShort (position) & 0xFFFF;
        final int chunkEnd = position + size;
        int offset = position + 2;
        for (int i = 0; i < numMarkers && offset + 7 <= chunkEnd; i++)
        {
            final int id = data.getShort (offset);
            if (id == 1)
                this.start = data.getInt (offset + 2);
            else if (id == 2)
                this.end = data.getInt (offset + 2);
            // The length byte and the name together have an even size
            final int nameSize = 1 + (data.get (offset + 6) & 0xFF);
            offset += 6 + nameSize + (nameSize & 1);
        }
    }


    /**
     * Read the audio of a channel.
     *
     * @param data The content of the file
     * @param position The start of the content of the chunk
     * @param size The size of the chunk
     */
    private void readAudio (final ByteBuffer data, final int position, final int size)
    {
        if (size < AUDIO_HEADER_SIZE)
            return;
        final int channel;
        switch (readText (data.array (), position, 4))
        {
            case "SU7M":
                channel = 0;
                break;
            case "SU7R":
                channel = 1;
                break;
            default:
                return;
        }
        final long audioSize = data.getInt (position + 4) & 0xFFFFFFFFL;
        final int audioOffset = position + AUDIO_HEADER_SIZE + (data.getShort (position + 8) & 0xFFFF);
        if (audioOffset >= position + size)
            return;
        final byte [] audio = new byte [Math.clamp (audioSize, 0, position + size - audioOffset)];
        data.get (audioOffset, audio);
        this.channels[channel] = audio;
    }


    /**
     * Create the interleaved 16-bit audio. The device stores its memory in words of 32 bit, whose
     * lower half contains the first frame.
     *
     * @return The audio
     * @throws IOException There is no audio
     */
    private ISampleData createSampleData () throws IOException
    {
        final int bytesPerFrame = this.bitDepth / 8;
        for (int channel = 0; channel < this.numChannels; channel++)
            // Only complete words can be converted
            this.numFrames = Math.min (this.numFrames, this.channels[channel].length / 4 * 4 / bytesPerFrame);
        if (this.numFrames == 0)
            throw new IOException ("The audio is empty.");

        final byte [] pcm = new byte [this.numFrames * this.numChannels * 2];
        for (int channel = 0; channel < this.numChannels; channel++)
        {
            final ByteBuffer audio = ByteBuffer.wrap (this.channels[channel]);
            for (int i = 0; i < this.numFrames; i++)
            {
                final int value = this.bitDepth == 16 ? audio.getShort ((i ^ 1) * 2) : audio.get (i ^ 3) << 8;
                final int offset = (i * this.numChannels + channel) * 2;
                pcm[offset] = (byte) value;
                pcm[offset + 1] = (byte) (value >> 8);
            }
        }
        return new InMemorySampleData (new DefaultAudioMetadata (this.numChannels, this.sampleRate, 16, this.numFrames), pcm);
    }


    /**
     * Correct the played range in the same way as the device.
     */
    private void checkRange ()
    {
        if (this.end < 0 || this.end >= this.numFrames)
            this.end = Math.max (0, this.numFrames - DEFAULT_END_DISTANCE);
        if (this.start < 0 || this.start >= this.end)
            this.start = 0;
    }


    /**
     * Read a text.
     *
     * @param content The content of the file
     * @param offset The offset of the text
     * @param length The maximum length of the text
     * @return The text up to the first zero
     */
    private static String readText (final byte [] content, final int offset, final int length)
    {
        int size = 0;
        while (size < length && content[offset + size] != 0)
            size++;
        return new String (content, offset, size, StandardCharsets.ISO_8859_1);
    }
}
