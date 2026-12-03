// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.IOException;


/**
 * Decompresses the audio data of compressed GigaStudio samples. The compression is a lossless
 * delta-encoding which is applied to frames of 2048 (16-bit) or 256 (24-bit) samples. Each frame
 * starts with a mode byte for each channel which defines the encoding of the frame.
 *
 * @author Jürgen Moßgraber
 */
public final class GigDecompressor
{
    private static final int [] BYTES_PER_FRAME        =
    {
        4096,
        2052,
        768,
        524,
        396,
        268
    };
    private static final int [] BYTES_PER_FRAME_NO_HDR =
    {
        4096,
        2048,
        768,
        512,
        384,
        256
    };
    private static final int [] HEADER_SIZE            =
    {
        0,
        4,
        0,
        12,
        12,
        12
    };
    private static final int [] BITS_PER_SAMPLE        =
    {
        16,
        8,
        24,
        16,
        12,
        8
    };


    /**
     * Private due to utility class.
     */
    private GigDecompressor ()
    {
        // Intentionally empty
    }


    /**
     * Calculates the number of sample frames of the compressed audio data.
     *
     * @param data The compressed audio data
     * @param channels The number of channels (1 or 2)
     * @param bitsPerSample The resolution, 16 or 24 bit
     * @return The number of sample frames
     * @throws IOException The data contains an unknown compression mode
     */
    public static int countFrames (final byte [] data, final int channels, final int bitsPerSample) throws IOException
    {
        final int samplesPerFrame = bitsPerSample == 24 ? 256 : 2048;
        int numFrames = 0;
        int pos = 0;
        while (pos + channels <= data.length)
        {
            final int lastFrameSamples = getLastFrameSamples (data, pos, channels);
            if (lastFrameSamples >= 0)
                return numFrames + lastFrameSamples;
            numFrames += samplesPerFrame;
            pos += getFrameSize (data, pos, channels);
        }
        return numFrames;
    }


    /**
     * Decompresses the audio data.
     *
     * @param data The compressed audio data
     * @param channels The number of channels (1 or 2)
     * @param bitsPerSample The resolution, 16 or 24 bit
     * @param truncatedBits The number of bits which were removed from 24-bit samples before
     *            compression
     * @return The uncompressed audio data, interleaved little-endian PCM in the given resolution
     * @throws IOException The data contains an unknown compression mode
     */
    public static byte [] decompress (final byte [] data, final int channels, final int bitsPerSample, final int truncatedBits) throws IOException
    {
        final int samplesPerFrame = bitsPerSample == 24 ? 256 : 2048;
        final int bytesPerSample = bitsPerSample / 8;
        final int numFrames = countFrames (data, channels, bitsPerSample);
        final byte [] result = new byte [numFrames * channels * bytesPerSample];

        int pos = 0;
        int frameOffset = 0;
        while (frameOffset < numFrames && pos + channels <= data.length)
        {
            final int lastFrameSamples = getLastFrameSamples (data, pos, channels);
            final int numSamples = lastFrameSamples >= 0 ? lastFrameSamples : samplesPerFrame;

            final int modeLeft = data[pos] & 0xFF;
            final int modeRight = channels == 2 ? data[pos + 1] & 0xFF : 0;
            final int paramsLeft = pos + channels;
            final int paramsRight = paramsLeft + HEADER_SIZE[modeLeft];
            final int audioStart = paramsRight + (channels == 2 ? HEADER_SIZE[modeRight] : 0);

            if (bitsPerSample == 24)
            {
                decompress24 (modeLeft, data, paramsLeft, audioStart, numSamples, truncatedBits, result, frameOffset * channels, channels);
                if (channels == 2)
                {
                    // The channels are not interleaved, the right channel follows the left one
                    int rightChannelOffset = BYTES_PER_FRAME_NO_HDR[modeLeft];
                    if (lastFrameSamples >= 0)
                    {
                        final int samples = modeLeft == 4 && (numSamples & 1) != 0 ? numSamples + 1 : numSamples;
                        rightChannelOffset = samples * BITS_PER_SAMPLE[modeLeft] >> 3;
                    }
                    decompress24 (modeRight, data, paramsRight, audioStart + rightChannelOffset, numSamples, truncatedBits, result, frameOffset * channels + 1, channels);
                }
            }
            else if (channels == 2)
            {
                // The channels are interleaved
                final int step = 2 - modeLeft + 2 - modeRight;
                decompress16 (modeLeft, data, paramsLeft, audioStart, step, numSamples, result, frameOffset * channels, channels);
                decompress16 (modeRight, data, paramsRight, audioStart + 2 - modeLeft, step, numSamples, result, frameOffset * channels + 1, channels);
            }
            else
                decompress16 (modeLeft, data, paramsLeft, audioStart, 2 - modeLeft, numSamples, result, frameOffset, 1);

            frameOffset += numSamples;
            pos += getFrameSize (data, pos, channels);
        }
        return result;
    }


    /**
     * Decompress the samples of one channel of a 16-bit frame.
     *
     * @param mode The compression mode, 0 = uncompressed, 1 = 8-bit deltas
     * @param data The compressed data
     * @param paramsOffset The offset of the compression parameters of the channel
     * @param srcOffset The offset of the first sample of the channel
     * @param srcStep The number of bytes between the samples of the channel
     * @param numSamples The number of samples to decompress
     * @param result Where to store the decompressed samples
     * @param dstIndex The index of the first sample in the result
     * @param dstStep The number of samples between the samples of the channel in the result
     */
    private static void decompress16 (final int mode, final byte [] data, final int paramsOffset, final int srcOffset, final int srcStep, final int numSamples, final byte [] result, final int dstIndex, final int dstStep)
    {
        int src = srcOffset;
        int dst = dstIndex * 2;
        if (mode == 0)
        {
            for (int i = 0; i < numSamples; i++)
            {
                result[dst] = data[src];
                result[dst + 1] = data[src + 1];
                src += srcStep;
                dst += dstStep * 2;
            }
            return;
        }

        int y = getSigned16 (data, paramsOffset);
        int dy = getSigned16 (data, paramsOffset + 2);
        for (int i = 0; i < numSamples; i++)
        {
            dy -= data[src];
            y -= dy;
            result[dst] = (byte) y;
            result[dst + 1] = (byte) (y >> 8);
            src += srcStep;
            dst += dstStep * 2;
        }
    }


    /**
     * Decompress the samples of one channel of a 24-bit frame.
     *
     * @param mode The compression mode, 2 = uncompressed, 3 = 16-bit deltas, 4 = 12-bit deltas, 5 =
     *            8-bit deltas
     * @param data The compressed data
     * @param paramsOffset The offset of the compression parameters of the channel
     * @param srcOffset The offset of the first sample of the channel
     * @param numSamples The number of samples to decompress
     * @param truncatedBits The number of bits which were removed before compression
     * @param result Where to store the decompressed samples
     * @param dstIndex The index of the first sample in the result
     * @param dstStep The number of samples between the samples of the channel in the result
     * @throws IOException Unknown compression mode
     */
    private static void decompress24 (final int mode, final byte [] data, final int paramsOffset, final int srcOffset, final int numSamples, final int truncatedBits, final byte [] result, final int dstIndex, final int dstStep) throws IOException
    {
        int dst = dstIndex * 3;
        if (mode == 2)
        {
            for (int i = 0; i < numSamples; i++)
            {
                store24 (result, dst, getSigned24 (data, srcOffset + i * 3) << truncatedBits);
                dst += dstStep * 3;
            }
            return;
        }

        int y = getSigned24 (data, paramsOffset);
        int dy = y - getSigned24 (data, paramsOffset + 3);
        int ddy = getSigned24 (data, paramsOffset + 6);
        int dddy = getSigned24 (data, paramsOffset + 9);
        for (int i = 0; i < numSamples; i++)
        {
            final int delta = switch (mode)
            {
                case 3 -> getSigned16 (data, srcOffset + 2 * i);
                case 4 -> (i & 1) == 0 ? getSigned12Low (data, srcOffset + 3 * (i / 2)) : getSigned12High (data, srcOffset + 3 * (i / 2));
                case 5 -> data[srcOffset + i];
                default -> throw new IOException ("Unknown compression mode: " + mode);
            };
            dddy -= delta;
            ddy -= dddy;
            dy = -dy - ddy;
            y += dy;
            store24 (result, dst, y << truncatedBits);
            dst += dstStep * 3;
        }
    }


    /**
     * Get the size of the frame at the given position including the mode bytes.
     *
     * @param data The compressed data
     * @param pos The position of the frame
     * @param channels The number of channels
     * @return The size of the frame in bytes
     * @throws IOException Unknown compression mode
     */
    private static int getFrameSize (final byte [] data, final int pos, final int channels) throws IOException
    {
        int size = channels;
        for (int i = 0; i < channels; i++)
            size += BYTES_PER_FRAME[getMode (data, pos + i)];
        return size;
    }


    /**
     * Check if the frame at the given position is the last frame and calculate the number of
     * samples it contains.
     *
     * @param data The compressed data
     * @param pos The position of the frame
     * @param channels The number of channels
     * @return The number of samples in the last frame or -1 if it is not the last frame
     * @throws IOException Unknown compression mode
     */
    private static int getLastFrameSamples (final byte [] data, final int pos, final int channels) throws IOException
    {
        int frameSize = 0;
        int headerSize = 0;
        int bits = 0;
        for (int i = 0; i < channels; i++)
        {
            final int mode = getMode (data, pos + i);
            frameSize += BYTES_PER_FRAME[mode];
            headerSize += HEADER_SIZE[mode];
            bits += BITS_PER_SAMPLE[mode];
        }
        final int remainingBytes = data.length - pos - channels;
        if (remainingBytes > frameSize)
            return -1;
        return Math.max (0, (remainingBytes - headerSize) * 8 / bits);
    }


    /**
     * Get the compression mode at the given position.
     *
     * @param data The compressed data
     * @param pos The position of the mode byte
     * @return The mode
     * @throws IOException Unknown compression mode
     */
    private static int getMode (final byte [] data, final int pos) throws IOException
    {
        final int mode = data[pos] & 0xFF;
        if (mode > 5)
            throw new IOException ("Unknown compression mode: " + mode);
        return mode;
    }


    private static int getSigned16 (final byte [] data, final int offset)
    {
        return (short) ((data[offset] & 0xFF) | (data[offset + 1] & 0xFF) << 8);
    }


    private static int getSigned24 (final byte [] data, final int offset)
    {
        final int value = (data[offset] & 0xFF) | (data[offset + 1] & 0xFF) << 8 | (data[offset + 2] & 0xFF) << 16;
        return value << 8 >> 8;
    }


    private static int getSigned12Low (final byte [] data, final int offset)
    {
        final int value = (data[offset] & 0xFF) | (data[offset + 1] & 0x0F) << 8;
        return value << 20 >> 20;
    }


    private static int getSigned12High (final byte [] data, final int offset)
    {
        final int value = (data[offset + 1] & 0xFF) >> 4 | (data[offset + 2] & 0xFF) << 4;
        return value << 20 >> 20;
    }


    private static void store24 (final byte [] result, final int offset, final int value)
    {
        result[offset] = (byte) value;
        result[offset + 1] = (byte) (value >> 8);
        result[offset + 2] = (byte) (value >> 16);
    }
}
