// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.InfoRiffChunkId;
import de.mossgrabers.convertwithmoss.file.wav.InfoChunk;


/**
 * Reads a GigaSampler/GigaStudio file (*.gig). The format is an extension of the DLS format. Larger
 * libraries store their samples in additional extension files (*.gx01, *.gx02, ...) which need to
 * be located in the same folder.
 *
 * @author Jürgen Moßgraber
 */
public class GigFile
{
    /** The size of an entry in the extension file list. */
    private static final int           EXTENSION_FILE_ENTRY_SIZE = 144;

    private final InfoChunk            infoChunk                 = new InfoChunk ();
    private int                        versionMajor              = 0;
    private String                     version                   = "";
    private final List<GigInstrument>  instruments               = new ArrayList<> ();
    private final List<Long>           waveTable                 = new ArrayList<> ();
    private final Map<Long, GigSample> samples                   = new HashMap<> ();
    private final List<String>         missingExtensionFiles     = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param gigFile The GIG file to read
     * @throws IOException Could not read the file
     * @throws ParseException Could not parse the file
     */
    public GigFile (final File gigFile) throws IOException, ParseException
    {
        final GigChunk topChunk;
        try (final RandomAccessFile access = new RandomAccessFile (gigFile, "r"))
        {
            topChunk = GigChunk.readTopChunk (access);
        }
        if (topChunk.getType () != DlsRiffChunkId.DLS_ID.getFourCC ())
            throw new ParseException ("Not a GigaStudio file.");

        final Optional<GigChunk> versionChunk = topChunk.getSubChunk (DlsRiffChunkId.VERS_ID);
        if (versionChunk.isPresent () && versionChunk.get ().hasData (8))
        {
            // The DLS version consists of 2 32-bit values (major/minor and release/build), each
            // with the lower part stored first
            final GigChunk vers = versionChunk.get ();
            this.versionMajor = vers.getUnsigned16 (2);
            this.version = String.format ("%d.%d.%d.%d", Integer.valueOf (this.versionMajor), Integer.valueOf (vers.getUnsigned16 (0)), Integer.valueOf (vers.getUnsigned16 (6)), Integer.valueOf (vers.getUnsigned16 (4)));
        }

        this.readInfo (topChunk);
        this.readWaveTable (topChunk);
        this.readSamples (gigFile, 0, topChunk);
        this.readExtensionFiles (gigFile, topChunk);

        final Optional<GigChunk> instrumentList = topChunk.getSubList (DlsRiffChunkId.LINS_ID);
        if (instrumentList.isEmpty ())
            throw new ParseException ("No instruments found.");
        for (final GigChunk instrumentChunk: instrumentList.get ().getSubLists (DlsRiffChunkId.INS_ID))
            this.instruments.add (new GigInstrument (instrumentChunk, this.isVersion3 ()));
    }


    /**
     * Read the global info fields.
     *
     * @param topChunk The top chunk
     */
    private void readInfo (final GigChunk topChunk)
    {
        final Optional<GigChunk> infoList = topChunk.getSubList (InfoRiffChunkId.INFO_ID);
        if (infoList.isEmpty ())
            return;

        for (final GigChunk chunk: infoList.get ().getSubChunks ())
        {
            // The fields have a fixed size and are padded with zeros, ignore empty ones
            final String value = chunk.getAsciiString (0, (int) chunk.getSize ());
            if (value.isBlank ())
                continue;
            for (final InfoRiffChunkId infoID: InfoRiffChunkId.values ())
                if (infoID.getFourCC () == chunk.getId ())
                {
                    this.infoChunk.addInfoField (infoID, value.getBytes (StandardCharsets.ISO_8859_1));
                    break;
                }
        }
    }


    /**
     * Read the wave pool table which maps the sample indices to the positions of the samples.
     *
     * @param topChunk The top chunk
     * @throws ParseException Could not parse the table
     */
    private void readWaveTable (final GigChunk topChunk) throws ParseException
    {
        final Optional<GigChunk> poolTableChunk = topChunk.getSubChunk (DlsRiffChunkId.PTBL_ID);
        if (poolTableChunk.isEmpty ())
            return;

        final GigChunk poolTable = poolTableChunk.get ();
        if (!poolTable.hasData (8))
            throw new ParseException ("Unsound pool table.");
        final int headerSize = (int) poolTable.getUnsigned32 (0);
        final int numCues = (int) poolTable.getUnsigned32 (4);

        // Version 3 files use 64-bit entries: the upper 32 bits contain the index of the
        // extension file (or the upper bits of the offset in files larger than 2GB)
        final boolean is64Bit = poolTable.getSize () - headerSize == numCues * 8L;
        final int entrySize = is64Bit ? 8 : 4;
        if (!poolTable.hasData (headerSize + numCues * entrySize))
            throw new ParseException ("Unsound pool table.");

        for (int i = 0; i < numCues; i++)
        {
            final int offset = headerSize + i * entrySize;
            // The key matches the one of the samples, see readSamples
            if (is64Bit)
                this.waveTable.add (Long.valueOf (poolTable.getUnsigned32 (offset) << 32 | poolTable.getUnsigned32 (offset + 4)));
            else
                this.waveTable.add (Long.valueOf (poolTable.getUnsigned32 (offset)));
        }
    }


    /**
     * Read all samples of the wave pool of the given file.
     *
     * @param file The file (the GIG file or one of its extension files)
     * @param fileIndex The index of the file, 0 for the GIG file
     * @param topChunk The top chunk of the file
     */
    private void readSamples (final File file, final int fileIndex, final GigChunk topChunk)
    {
        Optional<GigChunk> wavePoolList = topChunk.getSubList (DlsRiffChunkId.WVPL_ID);
        // Seen on some files instead of a 'wvpl' list
        if (wavePoolList.isEmpty ())
            wavePoolList = topChunk.getSubList (GigRiffChunkId.LIST_DWPL);
        if (wavePoolList.isEmpty ())
            return;

        // The offsets in the pool table are relative to the start of the wave pool list data. The
        // samples are stored with the index of the file in the upper 32 bits of the key, which
        // matches the 64-bit entries of the pool table. Files larger than 4GB contain the upper
        // bits
        // of the offset instead and have no extension files
        final long wavePoolStart = wavePoolList.get ().getPosition ();
        for (final GigChunk waveList: wavePoolList.get ().getSubLists (DlsRiffChunkId.WAVE_ID))
        {
            // The position of a list points behind its type, the offset is the start of the list
            final long offset = waveList.getPosition () - 12 - wavePoolStart;
            try
            {
                this.samples.put (Long.valueOf ((long) fileIndex << 32 | offset), new GigSample (file, waveList));
            }
            catch (final IOException _)
            {
                // Ignore broken samples, the zones referencing them are reported as missing
            }
        }
    }


    /**
     * Read the samples of all extension files.
     *
     * @param gigFile The GIG file
     * @param topChunk The top chunk of the GIG file
     */
    private void readExtensionFiles (final File gigFile, final GigChunk topChunk)
    {
        final Optional<GigChunk> extensionFilesChunk = topChunk.getSubChunk (GigRiffChunkId.CHUNK_XFIL);
        if (extensionFilesChunk.isEmpty () || !extensionFilesChunk.get ().hasData (4))
            return;

        final GigChunk extensionFiles = extensionFilesChunk.get ();
        final int numFiles = (int) extensionFiles.getUnsigned32 (0);
        for (int i = 0; i < numFiles; i++)
        {
            final int offset = 4 + i * EXTENSION_FILE_ENTRY_SIZE;
            if (!extensionFiles.hasData (offset + EXTENSION_FILE_ENTRY_SIZE))
                break;
            final String filename = extensionFiles.getAsciiString (offset, 128);
            final File extensionFile = new File (gigFile.getParentFile (), filename);
            if (!extensionFile.exists ())
            {
                this.missingExtensionFiles.add (filename);
                continue;
            }

            try (final RandomAccessFile access = new RandomAccessFile (extensionFile, "r"))
            {
                this.readSamples (extensionFile, i + 1, GigChunk.readTopChunk (access));
            }
            catch (final IOException _)
            {
                this.missingExtensionFiles.add (filename);
            }
        }
    }


    /**
     * Check if the file has version 3 or later.
     *
     * @return True if version 3 or later
     */
    public boolean isVersion3 ()
    {
        return this.versionMajor > 2;
    }


    /**
     * Get the name of the format variant which created the file, derived from the major version.
     *
     * @return The name, e.g. 'GigaStudio 3'
     */
    public String getFormatName ()
    {
        if (this.versionMajor > 2)
            return "GigaStudio " + this.versionMajor;
        if (this.versionMajor == 2)
            return "GigaStudio 2";
        return "GigaSampler";
    }


    /**
     * Get the version of the file.
     *
     * @return The version (major.minor.release.build), empty if the file contains no version
     */
    public String getVersion ()
    {
        return this.version;
    }


    /**
     * Get the global info fields.
     *
     * @return The info chunk
     */
    public InfoChunk getInfoChunk ()
    {
        return this.infoChunk;
    }


    /**
     * Get the instruments.
     *
     * @return The instruments
     */
    public List<GigInstrument> getInstruments ()
    {
        return this.instruments;
    }


    /**
     * Get the names of the extension files which could not be found or read.
     *
     * @return The names
     */
    public List<String> getMissingExtensionFiles ()
    {
        return this.missingExtensionFiles;
    }


    /**
     * Get a sample by its index in the wave pool.
     *
     * @param index The index in the wave pool
     * @return The sample, if present
     */
    public Optional<GigSample> getSample (final int index)
    {
        if (index < 0 || index >= this.waveTable.size ())
            return Optional.empty ();
        return Optional.ofNullable (this.samples.get (this.waveTable.get (index)));
    }
}
