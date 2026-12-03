// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.zip.CRC32;

import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.CommonRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.InfoRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.RiffChunkId;
import de.mossgrabers.convertwithmoss.file.wav.FormatChunk;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.tools.ui.Functions;


/**
 * Writes a GigaSampler/GigaStudio file (*.gig). The structure (sizes of the chunks, values of
 * unknown fields) follows files created by GigaSampler 1, GigaStudio 2 and GigaStudio 3. The
 * samples are written one after the other directly into the file, therefore, only one sample needs
 * to be in memory at a time.
 *
 * @author Jürgen Moßgraber
 */
public class GigFileWriter
{
    /** The version numbers (major, minor, release, build) as written by GigaSampler/GigaStudio. */
    private static final int [] [] VERSIONS               =
    {
        {
            1,
            0,
            304,
            57684
        },
        {
            2,
            0,
            304,
            57684
        },
        {
            3,
            0,
            305,
            41851
        }
    };

    private static final int       SAMPLE_GROUP_NAME_SIZE = 64;
    private static final String    SAMPLE_GROUP_NAME      = "Default Sample Group";
    /** Version 3 has always 128 sample groups. */
    private static final int       NUM_SAMPLE_GROUPS_V3   = 128;
    private static final long      MAX_SIZE               = 0xFFFFFFFFL;
    /** Before version 3 the wave pool offsets have 32-bit and are signed. */
    private static final long      MAX_SIZE_V2            = 0x7FFFFFFFL;

    private final int              version;


    /**
     * Constructor.
     *
     * @param version The version of the format to write: 1 = GigaSampler, 2 = GigaStudio 2, 3 =
     *            GigaStudio 3
     */
    public GigFileWriter (final int version)
    {
        this.version = Math.clamp (version, 1, 3);
    }


    /**
     * Write a GIG file.
     *
     * @param file The file to write
     * @param infoFields The global info fields (e.g. name, comment)
     * @param instruments The instruments
     * @param samples The samples of the wave pool, the indices are referenced by the dimension
     *            regions of the instruments
     * @param sampleWritten Called after each written sample, e.g. to show the progress
     * @param isCancelled Returns true if the writing should be stopped
     * @throws IOException Could not write the file
     */
    public void write (final File file, final Map<InfoRiffChunkId, String> infoFields, final List<GigInstrument> instruments, final List<IGigSampleProvider> samples, final Runnable sampleWritten, final BooleanSupplier isCancelled) throws IOException
    {
        final boolean isVersion3 = this.version >= 3;

        try (final RandomAccessFile out = new RandomAccessFile (file, "rw"))
        {
            out.setLength (0);

            // The size of the top chunk is updated at the end
            writeHeader (out, CommonRiffChunkId.RIFF_ID, 0, DlsRiffChunkId.DLS_ID);

            out.write (createInfoList (infoFields));
            out.write (GigChunkBuilder.createChunk (DlsRiffChunkId.VERS_ID, this.createVersionData ()));
            out.write (GigChunkBuilder.createChunk (DlsRiffChunkId.COLH_ID, ByteBuffer.allocate (4).order (ByteOrder.LITTLE_ENDIAN).putInt (instruments.size ()).array ()));
            out.write (GigChunkBuilder.createChunk (DlsRiffChunkId.DLID_ID, GigChunkBuilder.createDlsId ()));

            final ByteArrayOutputStream instrumentLists = new ByteArrayOutputStream ();
            for (int i = 0; i < instruments.size (); i++)
                instrumentLists.writeBytes (instruments.get (i).createInstrumentList (isVersion3, i));
            out.write (GigChunkBuilder.createList (DlsRiffChunkId.LINS_ID, instrumentLists.toByteArray ()));

            out.write (this.createSampleGroups ());

            // The pool table is updated when the positions of the samples are known
            final int poolEntrySize = isVersion3 ? 8 : 4;
            final long poolTablePosition = out.getFilePointer () + 8;
            out.write (GigChunkBuilder.createChunk (DlsRiffChunkId.PTBL_ID, new byte [8 + samples.size () * poolEntrySize]));

            final long [] poolOffsets = new long [samples.size ()];
            final long [] checksums = new long [samples.size ()];
            final long wavePoolPosition = out.getFilePointer ();
            writeHeader (out, CommonRiffChunkId.LIST_ID, 0, DlsRiffChunkId.WVPL_ID);
            final long wavePoolStart = out.getFilePointer ();
            final long maxSize = isVersion3 ? MAX_SIZE : MAX_SIZE_V2;
            for (int i = 0; i < samples.size (); i++)
            {
                if (isCancelled.getAsBoolean ())
                    return;

                poolOffsets[i] = out.getFilePointer () - wavePoolStart;
                checksums[i] = writeSample (out, samples.get (i));
                if (out.getFilePointer () > maxSize)
                    throw new IOException (Functions.getMessage ("IDS_GIG_FILE_TOO_LARGE", Long.toString (maxSize / 1024 / 1024)));
                sampleWritten.run ();
            }
            final long wavePoolEnd = out.getFilePointer ();
            out.seek (wavePoolPosition + 4);
            writeInt (out, (int) (wavePoolEnd - wavePoolPosition - 8));
            out.seek (wavePoolEnd);

            // Version 1 has no statistics and checksums, the order differs in version 2 and 3
            if (this.version == 2)
            {
                out.write (GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_EINF, createStatistics (instruments, samples)));
                out.write (GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3CRC, createChecksums (checksums)));
            }
            else if (isVersion3)
            {
                out.write (GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3CRC, createChecksums (checksums)));
                out.write (GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_EINF, createStatistics (instruments, samples)));
            }

            final long fileSize = out.getFilePointer ();
            if (fileSize > maxSize)
                throw new IOException (Functions.getMessage ("IDS_GIG_FILE_TOO_LARGE", Long.toString (maxSize / 1024 / 1024)));
            out.seek (4);
            writeInt (out, (int) (fileSize - 8));

            // Update the pool table
            final ByteBuffer poolTable = ByteBuffer.allocate (8 + samples.size () * poolEntrySize).order (ByteOrder.LITTLE_ENDIAN);
            poolTable.putInt (8);
            poolTable.putInt (samples.size ());
            for (final long offset: poolOffsets)
            {
                // The upper 32-bit of the 64-bit entries are only used for files larger than 4GB
                if (isVersion3)
                    poolTable.putInt ((int) (offset >> 32));
                poolTable.putInt ((int) offset);
            }
            out.seek (poolTablePosition);
            out.write (poolTable.array ());
        }
    }


    /**
     * Write the wave list of a sample.
     *
     * @param out Where to write to
     * @param sample The sample
     * @return The CRC-32 checksum of the audio data
     * @throws IOException Could not read or write the sample
     */
    private static long writeSample (final RandomAccessFile out, final IGigSampleProvider sample) throws IOException
    {
        final WaveFile waveFile = sample.readWaveFile ();
        final FormatChunk formatChunk = waveFile.getFormatChunk ();
        final int channels = formatChunk.getNumberOfChannels ();
        final int sampleRate = formatChunk.getSampleRate ();
        final int bitsPerSample = formatChunk.getSignificantBitsPerSample ();
        final int blockAlign = channels * bitsPerSample / 8;
        final byte [] data = waveFile.getDataChunk ().getData ();
        // Only complete frames
        final int dataLength = data.length - data.length % blockAlign;

        final ByteBuffer format = ByteBuffer.allocate (16).order (ByteOrder.LITTLE_ENDIAN);
        format.putShort ((short) FormatChunk.WAVE_FORMAT_PCM);
        format.putShort ((short) channels);
        format.putInt (sampleRate);
        format.putInt (sampleRate * blockAlign);
        format.putShort ((short) blockAlign);
        format.putShort ((short) bitsPerSample);

        final byte [] formatChunkData = GigChunkBuilder.createChunk (DlsRiffChunkId.FMT_ID, format.array ());
        final byte [] infoList = GigChunkBuilder.createList (InfoRiffChunkId.INFO_ID, GigChunkBuilder.createTextChunk (InfoRiffChunkId.INFO_INAM, sample.getName (), 64));
        final byte [] samplerChunk = GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_SMPL, createSamplerData (sample, sampleRate));
        // All samples are in the default sample group
        final byte [] sampleGroupChunk = GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3GIX, new byte [4]);

        final int dataChunkSize = 8 + dataLength + (dataLength & 1);
        final int listSize = 4 + formatChunkData.length + infoList.length + dataChunkSize + samplerChunk.length + sampleGroupChunk.length;
        writeHeader (out, CommonRiffChunkId.LIST_ID, listSize, DlsRiffChunkId.WAVE_ID);
        out.write (formatChunkData);
        out.write (infoList);
        final ByteBuffer dataHeader = ByteBuffer.allocate (8).order (ByteOrder.LITTLE_ENDIAN);
        GigChunkBuilder.putFourCC (dataHeader, DlsRiffChunkId.DATA_ID.getFourCC ());
        dataHeader.putInt (dataLength);
        out.write (dataHeader.array ());
        out.write (data, 0, dataLength);
        if ((dataLength & 1) != 0)
            out.write (0);
        out.write (samplerChunk);
        out.write (sampleGroupChunk);

        final CRC32 crc = new CRC32 ();
        crc.update (data, 0, dataLength);
        return crc.getValue ();
    }


    /**
     * Create the content of the sampler chunk (smpl) of a sample.
     *
     * @param sample The sample
     * @param sampleRate The sample rate
     * @return The content
     */
    private static byte [] createSamplerData (final IGigSampleProvider sample, final int sampleRate)
    {
        final ByteBuffer buffer = ByteBuffer.allocate (60).order (ByteOrder.LITTLE_ENDIAN);
        // The sample period in nanoseconds
        buffer.putInt (8, (int) Math.round (1000000000.0 / sampleRate));
        buffer.putInt (12, sample.getUnityNote ());
        final Optional<ISampleLoop> loopOpt = sample.getLoop ();
        if (loopOpt.isPresent ())
        {
            final ISampleLoop loop = loopOpt.get ();
            buffer.putInt (28, 1);
            final int loopType = switch (loop.getType ())
            {
                case ALTERNATING -> 1;
                case BACKWARDS -> 2;
                default -> 0;
            };
            buffer.putInt (40, loopType);
            buffer.putInt (44, loop.getStart ());
            buffer.putInt (48, loop.getEnd ());
        }
        return buffer.array ();
    }


    /**
     * Create the global info list.
     *
     * @param infoFields The fields to store
     * @return The list
     */
    private static byte [] createInfoList (final Map<InfoRiffChunkId, String> infoFields)
    {
        final ByteArrayOutputStream content = new ByteArrayOutputStream ();
        for (final Map.Entry<InfoRiffChunkId, String> entry: infoFields.entrySet ())
            if (!entry.getValue ().isBlank ())
                content.writeBytes (GigChunkBuilder.createTextChunk (entry.getKey (), entry.getValue (), 0));
        return GigChunkBuilder.createList (InfoRiffChunkId.INFO_ID, content.toByteArray ());
    }


    /**
     * Create the content of the version chunk.
     *
     * @return The content
     */
    private byte [] createVersionData ()
    {
        final int [] versionNumbers = VERSIONS[this.version - 1];
        // The DLS version consists of 2 32-bit values (major/minor and release/build), each with
        // the lower part stored first
        return ByteBuffer.allocate (8).order (ByteOrder.LITTLE_ENDIAN).putShort ((short) versionNumbers[1]).putShort ((short) versionNumbers[0]).putShort ((short) versionNumbers[3]).putShort ((short) versionNumbers[2]).array ();
    }


    /**
     * Create the list with the names of the sample groups. All samples are in the default group.
     *
     * @return The list
     */
    private byte [] createSampleGroups ()
    {
        // Version 3 has always 128 group names, unused ones are empty
        final int numGroups = this.version >= 3 ? NUM_SAMPLE_GROUPS_V3 : 1;
        final byte [] [] names = new byte [numGroups] [];
        for (int i = 0; i < numGroups; i++)
            names[i] = GigChunkBuilder.createTextChunk (GigRiffChunkId.CHUNK_3GNM, i == 0 ? SAMPLE_GROUP_NAME : "", SAMPLE_GROUP_NAME_SIZE);
        return GigChunkBuilder.createList (GigRiffChunkId.LIST_3GRI, GigChunkBuilder.createList (GigRiffChunkId.LIST_3GNL, names));
    }


    /**
     * Create the content of the sample checksums chunk ('3crc').
     *
     * @param checksums The CRC-32 checksums of all samples
     * @return The content
     */
    private static byte [] createChecksums (final long [] checksums)
    {
        final ByteBuffer buffer = ByteBuffer.allocate (checksums.length * 8).order (ByteOrder.LITTLE_ENDIAN);
        for (final long checksum: checksums)
        {
            // Always 1
            buffer.putInt (1);
            buffer.putInt ((int) checksum);
        }
        return buffer.array ();
    }


    /**
     * Create the content of the statistics chunk (einf). It consists of a part for the whole file
     * followed by one part for each instrument. Each part ends with a bit map of the used samples.
     * Unknown fields are set to 0.
     *
     * @param instruments The instruments
     * @param samples The samples
     * @return The content
     */
    private static byte [] createStatistics (final List<GigInstrument> instruments, final List<IGigSampleProvider> samples)
    {
        final int partSize = samples.size () / 8 + 49;
        final ByteBuffer buffer = ByteBuffer.allocate ((instruments.size () + 1) * partSize).order (ByteOrder.LITTLE_ENDIAN);

        int totalUsedSamples = 0;
        int totalUsedChannels = 0;
        int totalRegions = 0;
        int totalDimensionRegions = 0;
        int totalLoops = 0;
        for (int instrumentIndex = 0; instrumentIndex < instruments.size (); instrumentIndex++)
        {
            final GigInstrument instrument = instruments.get (instrumentIndex);
            final int partOffset = (instrumentIndex + 1) * partSize;
            int usedSamples = 0;
            int usedChannels = 0;
            int dimensionRegions = 0;
            int loops = 0;
            for (final GigRegion region: instrument.getRegions ())
            {
                final int numDimensionRegions = region.getNumberOfDimensionRegions ();
                for (int i = 0; i < numDimensionRegions; i++)
                {
                    final int sampleIndex = region.getSampleIndex (i);
                    if (sampleIndex != GigRegion.NO_SAMPLE && sampleIndex < samples.size ())
                    {
                        final int bytePosition = 48 + sampleIndex / 8;
                        final int bit = 1 << (sampleIndex & 7);
                        if ((buffer.get (partOffset + bytePosition) & bit) == 0)
                        {
                            buffer.put (partOffset + bytePosition, (byte) (buffer.get (partOffset + bytePosition) | bit));
                            usedSamples++;
                            final int channels = samples.get (sampleIndex).getChannels ();
                            usedChannels += channels;
                            if ((buffer.get (bytePosition) & bit) == 0)
                            {
                                buffer.put (bytePosition, (byte) (buffer.get (bytePosition) | bit));
                                totalUsedSamples++;
                                totalUsedChannels += channels;
                            }
                        }
                    }
                    final Optional<GigDimensionRegion> dimensionRegion = region.getDimensionRegion (i);
                    if (dimensionRegion.isPresent () && !dimensionRegion.get ().getLoops ().isEmpty ())
                        loops++;
                }
                dimensionRegions += numDimensionRegions;
            }

            buffer.putInt (partOffset + 4, usedChannels);
            buffer.putInt (partOffset + 8, usedSamples);
            buffer.putInt (partOffset + 12, 1);
            buffer.putInt (partOffset + 16, instrument.getRegions ().size ());
            buffer.putInt (partOffset + 20, dimensionRegions);
            buffer.putInt (partOffset + 24, loops);
            buffer.putInt (partOffset + 36, instrumentIndex);
            buffer.putInt (partOffset + 40, samples.size ());

            totalRegions += instrument.getRegions ().size ();
            totalDimensionRegions += dimensionRegions;
            totalLoops += loops;
        }

        buffer.putInt (4, totalUsedChannels);
        buffer.putInt (8, totalUsedSamples);
        buffer.putInt (12, instruments.size ());
        buffer.putInt (16, totalRegions);
        buffer.putInt (20, totalDimensionRegions);
        buffer.putInt (24, totalLoops);
        buffer.putInt (40, samples.size ());
        return buffer.array ();
    }


    /**
     * Write the header of a RIFF or LIST chunk.
     *
     * @param out Where to write to
     * @param id The ID of the chunk
     * @param size The size of the chunk
     * @param type The type of the chunk
     * @throws IOException Could not write
     */
    private static void writeHeader (final RandomAccessFile out, final RiffChunkId id, final int size, final RiffChunkId type) throws IOException
    {
        final ByteBuffer buffer = ByteBuffer.allocate (12).order (ByteOrder.LITTLE_ENDIAN);
        GigChunkBuilder.putFourCC (buffer, id.getFourCC ());
        buffer.putInt (size);
        GigChunkBuilder.putFourCC (buffer, type.getFourCC ());
        out.write (buffer.array ());
    }


    /**
     * Write a little-endian 32-bit integer.
     *
     * @param out Where to write to
     * @param value The value to write
     * @throws IOException Could not write
     */
    private static void writeInt (final RandomAccessFile out, final int value) throws IOException
    {
        out.write (ByteBuffer.allocate (4).order (ByteOrder.LITTLE_ENDIAN).putInt (value).array ());
    }
}
