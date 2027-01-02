// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import de.mossgrabers.tools.ui.Functions;


/**
 * Reads the information about MP3 data (MPEG audio layer 3) from the headers of its frames, nothing
 * needs to be decoded for this. Additionally, ensures that it is really MP3 data since the MP3
 * library accepts nearly everything which contains the bit pattern of a frame header.
 *
 * @author Jürgen Moßgraber
 */
public class Mp3Info
{
    /** MPEG 1 audio layer 3 stored in a WAV file. */
    private static final int    WAVE_FORMAT_MPEG_LAYER_3 = 0x55;
    /** The decoder delays the audio by this number of samples. */
    private static final int    DECODER_DELAY            = 529;

    private static final int [] BIT_RATES_MPEG_1         =
    {
        0,
        32,
        40,
        48,
        56,
        64,
        80,
        96,
        112,
        128,
        160,
        192,
        224,
        256,
        320
    };

    private static final int [] BIT_RATES_MPEG_2         =
    {
        0,
        8,
        16,
        24,
        32,
        40,
        48,
        56,
        64,
        80,
        96,
        112,
        128,
        144,
        160
    };

    /** The sample rates of MPEG 1, the ones of MPEG 2 are the half and of MPEG 2.5 the quarter. */
    private static final int [] SAMPLE_RATES             =
    {
        44100,
        48000,
        32000
    };

    private final int           dataOffset;
    private final int           dataEnd;
    private final int           channels;
    private final int           sampleRate;
    private int                 numberOfSamples;
    private int                 samplesToSkip;


    /**
     * The header of a frame.
     *
     * @param length The length of the frame in bytes
     * @param samples The number of samples (for each channel) in the frame
     * @param sampleRate The sample rate
     * @param channels The number of channels
     * @param sideInfoSize The number of bytes of the side information, which follows the header
     */
    private record FrameHeader (int length, int samples, int sampleRate, int channels, int sideInfoSize)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param data The content of the file, either plain MP3 data or a WAV file which contains it
     * @throws IOException It is not MP3 data
     */
    public Mp3Info (final byte [] data) throws IOException
    {
        int start = 0;
        int end = data.length;
        if (isText (data, 0, "RIFF") && isText (data, 8, "WAVE"))
        {
            start = findWaveData (data);
            end = (int) Math.min (end, start + readUnsigned32 (data, start - 4));
        }
        else
            // There can be several tags
            while (isText (data, start, "ID3") && start + 10 <= end)
                start += 10 + ((data[start + 6] & 0x7F) << 21 | (data[start + 7] & 0x7F) << 14 | (data[start + 8] & 0x7F) << 7 | data[start + 9] & 0x7F);

        // The tags can be followed by a padding
        while (start < end && data[start] == 0)
            start++;

        final FrameHeader firstFrame = readFrameHeader (data, start, end);
        if (firstFrame == null)
            throw createException ();
        // The pattern of a header is short, therefore ensure that the next frame follows
        final int secondPosition = start + firstFrame.length;
        if (secondPosition + 4 <= end && !isMatching (firstFrame, readFrameHeader (data, secondPosition, end)) && !isEndTag (data, secondPosition))
            throw createException ();

        this.dataOffset = start;
        this.dataEnd = end;
        this.channels = firstFrame.channels;
        this.sampleRate = firstFrame.sampleRate;

        this.readLength (data, firstFrame);
    }


    /**
     * Get the position of the first frame.
     *
     * @return The position in bytes
     */
    public int getDataOffset ()
    {
        return this.dataOffset;
    }


    /**
     * Get the length of the MP3 data.
     *
     * @return The length in bytes
     */
    public int getDataLength ()
    {
        return this.dataEnd - this.dataOffset;
    }


    /**
     * Get the number of channels.
     *
     * @return The number of channels
     */
    public int getChannels ()
    {
        return this.channels;
    }


    /**
     * Get the sample rate.
     *
     * @return The sample rate in Hertz
     */
    public int getSampleRate ()
    {
        return this.sampleRate;
    }


    /**
     * Get the length of the audio without the silence, which was added by the encoder.
     *
     * @return The number of samples (of 1 channel)
     */
    public int getNumberOfSamples ()
    {
        return this.numberOfSamples;
    }


    /**
     * Get the number of decoded samples at the start, which do not belong to the audio.
     *
     * @return The number of samples (of 1 channel)
     */
    public int getSamplesToSkip ()
    {
        return this.samplesToSkip;
    }


    private void readLength (final byte [] data, final FrameHeader firstFrame)
    {
        int numberOfFrames = 0;
        int position = this.dataOffset;
        while (position < this.dataEnd)
        {
            final FrameHeader frame = readFrameHeader (data, position, this.dataEnd);
            if (isMatching (firstFrame, frame))
            {
                numberOfFrames++;
                position += frame.length;
            }
            else if (isEndTag (data, position))
                break;
            else
                // Damaged data, the decoder searches the next frame as well
                position++;
        }

        // The first frame might only contain information about the file but no audio
        final int infoPosition = this.dataOffset + 4 + firstFrame.sideInfoSize;
        final boolean hasInfo = isText (data, infoPosition, "Xing") || isText (data, infoPosition, "Info");
        final boolean hasFraunhoferInfo = isText (data, this.dataOffset + 36, "VBRI");
        if (hasInfo || hasFraunhoferInfo)
        {
            numberOfFrames--;
            this.samplesToSkip = firstFrame.samples;
        }
        this.numberOfSamples = numberOfFrames * firstFrame.samples;

        // The number of samples which were added by the encoder, 12 bit each
        final int delayPosition = infoPosition + 141;
        if (!hasInfo || delayPosition + 3 > this.dataOffset + firstFrame.length || delayPosition + 3 > this.dataEnd)
            return;
        final int encoderDelay = (data[delayPosition] & 0xFF) << 4 | (data[delayPosition + 1] & 0xFF) >> 4;
        final int encoderPadding = (data[delayPosition + 1] & 0x0F) << 8 | data[delayPosition + 2] & 0xFF;
        if (encoderDelay > 0 && encoderDelay + encoderPadding < this.numberOfSamples)
        {
            this.samplesToSkip += encoderDelay + DECODER_DELAY;
            this.numberOfSamples -= encoderDelay + encoderPadding;
        }
    }


    private static FrameHeader readFrameHeader (final byte [] data, final int position, final int end)
    {
        if (position < 0 || position + 4 > end || (data[position] & 0xFF) != 0xFF || (data[position + 1] & 0xE0) != 0xE0)
            return null;

        // 0 = MPEG 2.5, 2 = MPEG 2, 3 = MPEG 1
        final int version = data[position + 1] >> 3 & 3;
        final int layer = data[position + 1] >> 1 & 3;
        final int bitRateIndex = data[position + 2] >> 4 & 0x0F;
        final int sampleRateIndex = data[position + 2] >> 2 & 3;
        if (version == 1 || layer != 1 || bitRateIndex == 0 || bitRateIndex == 15 || sampleRateIndex == 3)
            return null;

        final boolean isMpeg1 = version == 3;
        final int bitRate = 1000 * (isMpeg1 ? BIT_RATES_MPEG_1 : BIT_RATES_MPEG_2)[bitRateIndex];
        final int sampleRate = SAMPLE_RATES[sampleRateIndex] / (isMpeg1 ? 1 : version == 2 ? 2 : 4);
        final int samples = isMpeg1 ? 1152 : 576;
        final int padding = data[position + 2] >> 1 & 1;
        final int channels = (data[position + 3] >> 6 & 3) == 3 ? 1 : 2;
        final int sideInfoSize;
        if (isMpeg1)
            sideInfoSize = channels == 1 ? 17 : 32;
        else
            sideInfoSize = channels == 1 ? 9 : 17;
        return new FrameHeader (samples / 8 * bitRate / sampleRate + padding, samples, sampleRate, channels, sideInfoSize);
    }


    private static boolean isMatching (final FrameHeader firstFrame, final FrameHeader frame)
    {
        return frame != null && frame.sampleRate == firstFrame.sampleRate && frame.samples == firstFrame.samples && frame.channels == firstFrame.channels;
    }


    private static boolean isEndTag (final byte [] data, final int position)
    {
        return isText (data, position, "TAG") || isText (data, position, "APETAGEX") || isText (data, position, "LYRICSBEGIN") || isText (data, position, "ID3");
    }


    /**
     * Find the audio data of a WAV file which contains MP3 data.
     *
     * @param data The content of the WAV file
     * @return The position of the audio data
     * @throws IOException The WAV file does not contain MP3 data
     */
    private static int findWaveData (final byte [] data) throws IOException
    {
        boolean isMp3 = false;
        long position = 12;
        while (position + 8 <= data.length)
        {
            final int chunkPosition = (int) position;
            final long size = readUnsigned32 (data, chunkPosition + 4);
            if (isText (data, chunkPosition, "fmt ") && chunkPosition + 10 <= data.length)
                isMp3 = ((data[chunkPosition + 8] & 0xFF) | (data[chunkPosition + 9] & 0xFF) << 8) == WAVE_FORMAT_MPEG_LAYER_3;
            else if (isText (data, chunkPosition, "data"))
            {
                if (isMp3)
                    return chunkPosition + 8;
                break;
            }
            // Chunks are padded to an even size
            position += 8 + size + (size & 1);
        }
        throw createException ();
    }


    private static long readUnsigned32 (final byte [] data, final int position)
    {
        return data[position] & 0xFFL | (data[position + 1] & 0xFFL) << 8 | (data[position + 2] & 0xFFL) << 16 | (data[position + 3] & 0xFFL) << 24;
    }


    private static boolean isText (final byte [] data, final int position, final String text)
    {
        return position >= 0 && position + text.length () <= data.length && text.equals (new String (data, position, text.length (), StandardCharsets.ISO_8859_1));
    }


    private static IOException createException ()
    {
        return new IOException (Functions.getMessage ("IDS_ERR_NO_MP3_DATA"));
    }
}
