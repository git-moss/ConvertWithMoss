// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.InfoRiffChunkId;
import de.mossgrabers.convertwithmoss.file.wav.FormatChunk;


/**
 * A sample in the wave pool of a GigaSampler/GigaStudio file. The audio data is stored either in
 * the GIG file itself or in one of its extension files (*.gx01, *.gx02, ...) and is only read on
 * demand.
 *
 * @author Jürgen Moßgraber
 */
public class GigSample
{
    private final File     file;
    private final String   name;
    private final int      formatTag;
    private final int      channels;
    private final int      sampleRate;
    private final int      bitsPerSample;
    private final long     dataPosition;
    private final long     dataSize;
    private final boolean  isCompressed;
    private final int      truncatedBits;
    private final LoopType loopType;
    private int            numberOfFrames = -1;


    /**
     * Constructor.
     *
     * @param file The file which contains the sample
     * @param waveList The wave list chunk of the sample
     * @throws IOException The wave list does not contain the required chunks
     */
    public GigSample (final File file, final GigChunk waveList) throws IOException
    {
        this.file = file;

        final Optional<GigChunk> formatChunk = waveList.getSubChunk (DlsRiffChunkId.FMT_ID);
        final Optional<GigChunk> dataChunk = waveList.getSubChunk (DlsRiffChunkId.DATA_ID);
        if (formatChunk.isEmpty () || !formatChunk.get ().hasData (16) || dataChunk.isEmpty ())
            throw new IOException ("Sample without format or data chunk.");

        final GigChunk format = formatChunk.get ();
        this.formatTag = format.getUnsigned16 (0);
        this.channels = format.getUnsigned16 (2);
        this.sampleRate = (int) format.getUnsigned32 (4);
        this.bitsPerSample = format.getUnsigned16 (14);
        this.dataPosition = dataChunk.get ().getPosition ();
        this.dataSize = dataChunk.get ().getSize ();

        String sampleName = "";
        final Optional<GigChunk> infoList = waveList.getSubList (InfoRiffChunkId.INFO_ID);
        if (infoList.isPresent ())
        {
            final Optional<GigChunk> nameChunk = infoList.get ().getSubChunk (InfoRiffChunkId.INFO_INAM);
            if (nameChunk.isPresent ())
                sampleName = nameChunk.get ().getAsciiString (0, (int) nameChunk.get ().getSize ());
        }
        this.name = sampleName;

        // The compression chunk only exists for compressed samples, 24-bit samples might have been
        // truncated before the compression
        final Optional<GigChunk> compressionChunk = waveList.getSubChunk (GigRiffChunkId.CHUNK_EWAV);
        this.isCompressed = compressionChunk.isPresent ();
        int truncated = 0;
        if (this.isCompressed && this.bitsPerSample == 24)
        {
            final GigChunk compression = compressionChunk.get ();
            final int truncatedBitsOffset = this.channels == 2 ? 84 : 64;
            if (compression.hasData (truncatedBitsOffset + 4) && compression.getUnsigned32 (0) > 2)
                truncated = compression.getSigned32 (truncatedBitsOffset);
        }
        this.truncatedBits = truncated;

        // The direction of the loop is only stored in the sampler chunk of the sample
        LoopType type = LoopType.FORWARDS;
        final Optional<GigChunk> samplerChunk = waveList.getSubChunk (GigRiffChunkId.CHUNK_SMPL);
        if (samplerChunk.isPresent () && samplerChunk.get ().hasData (44))
            type = switch (samplerChunk.get ().getSigned32 (40))
            {
                case 1 -> LoopType.ALTERNATING;
                case 2 -> LoopType.BACKWARDS;
                default -> LoopType.FORWARDS;
            };
        this.loopType = type;
    }


    /**
     * Get the name of the sample.
     *
     * @return The name, might be empty
     */
    public String getName ()
    {
        return this.name;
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
     * Get the resolution of the sample.
     *
     * @return The number of bits per sample
     */
    public int getBitsPerSample ()
    {
        return this.bitsPerSample;
    }


    /**
     * Check if the audio data is compressed.
     *
     * @return True if compressed
     */
    public boolean isCompressed ()
    {
        return this.isCompressed;
    }


    /**
     * Get the type of the sample loops.
     *
     * @return The loop type
     */
    public LoopType getLoopType ()
    {
        return this.loopType;
    }


    /**
     * Get the file which contains the audio data of the sample.
     *
     * @return The file
     */
    public File getFile ()
    {
        return this.file;
    }


    /**
     * Get the number of sample frames.
     *
     * @return The number of sample frames
     * @throws IOException Could not read the audio data
     */
    public synchronized int getNumberOfFrames () throws IOException
    {
        if (this.numberOfFrames < 0)
        {
            final int bytesPerFrame = this.channels * this.bitsPerSample / 8;
            if (this.isCompressed)
                this.numberOfFrames = GigDecompressor.countFrames (this.readData (), this.channels, this.bitsPerSample);
            else
                this.numberOfFrames = bytesPerFrame == 0 ? 0 : (int) (this.dataSize / bytesPerFrame);
        }
        return this.numberOfFrames;
    }


    /**
     * Read the audio data and decompress it, if necessary.
     *
     * @return The audio data as interleaved little-endian PCM
     * @throws IOException Could not read the audio data or the format is not supported
     */
    public byte [] readAudio () throws IOException
    {
        if (this.formatTag != FormatChunk.WAVE_FORMAT_PCM || this.channels < 1 || this.channels > 2 || this.bitsPerSample != 16 && this.bitsPerSample != 24)
            throw new IOException ("Unsupported sample format: " + this.formatTag + ", " + this.channels + " channels, " + this.bitsPerSample + " bit");

        final byte [] data = this.readData ();
        if (!this.isCompressed)
        {
            // Ensure that there is no partial frame at the end
            final int bytesPerFrame = this.channels * this.bitsPerSample / 8;
            final int length = data.length - data.length % bytesPerFrame;
            if (length == data.length)
                return data;
            final byte [] result = new byte [length];
            System.arraycopy (data, 0, result, 0, length);
            return result;
        }
        return GigDecompressor.decompress (data, this.channels, this.bitsPerSample, this.truncatedBits);
    }


    /**
     * Read the raw data of the data chunk from the file.
     *
     * @return The data
     * @throws IOException Could not read the data
     */
    private byte [] readData () throws IOException
    {
        if (this.dataSize > Integer.MAX_VALUE - 8)
            throw new IOException ("Sample is too large: " + this.dataSize + " bytes");

        try (final RandomAccessFile access = new RandomAccessFile (this.file, "r"))
        {
            final byte [] data = new byte [(int) this.dataSize];
            access.seek (this.dataPosition);
            access.readFully (data);
            return data;
        }
    }
}
