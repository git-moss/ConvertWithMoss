// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import de.mossgrabers.convertwithmoss.file.riff.RiffChunkId;


/**
 * Enumeration for the RIFF IDs which the GigaSampler/GigaStudio format adds to the ones of the DLS
 * format.
 *
 * @author Jürgen Moßgraber
 */
public enum GigRiffChunkId implements RiffChunkId
{
    /** ID for the list of the dimension regions of a region. */
    LIST_3PRG("Dimension region list", "3prg"),
    /** ID for the list of a single dimension region. */
    LIST_3EWL("Dimension region", "3ewl"),
    /** ID for the list of the sample groups. */
    LIST_3GRI("Sample group list", "3gri"),
    /** ID for the list of the sample group names. */
    LIST_3GNL("Sample group names", "3gnl"),
    /** ID for the list of the dimension names. */
    LIST_3DNM("Dimension names", "3dnm"),
    /** ID for the list of the dimension names before version 3. */
    LIST_3DNL("Dimension names", "3dnl"),
    /** ID for the wave pool list, seen on some files instead of a 'wvpl' list. */
    LIST_DWPL("Samples list", "dwpl"),

    /** ID for the sample group index of a sample. */
    CHUNK_3GIX("Sample group index", "3gix"),
    /** ID for the parameters of a dimension region. */
    CHUNK_3EWA("Dimension region parameters", "3ewa"),
    /** ID for the dimension definitions and the sample references of a region. */
    CHUNK_3LNK("Dimension definitions", "3lnk"),
    /** ID for the global parameters of an instrument. */
    CHUNK_3EWG("Instrument parameters", "3ewg"),
    /** ID for the compression parameters of a sample. */
    CHUNK_EWAV("Compression parameters", "ewav"),
    /** ID for the name of a sample group. */
    CHUNK_3GNM("Sample group name", "3gnm"),
    /** ID for the extension file list. */
    CHUNK_XFIL("Extension files", "xfil"),
    /** ID for the description of the convolution (GigaPulse) extension file. */
    CHUNK_DOXF("Convolution file", "doxf"),
    /** ID for the unknown chunk which follows the dimension names. */
    CHUNK_3DDP("Unknown dimension data", "3ddp"),
    /** ID for the statistics chunk. */
    CHUNK_EINF("Statistics", "einf"),
    /** ID for the sample checksums chunk. */
    CHUNK_3CRC("Sample checksums", "3crc"),
    /** ID for the sampler chunk of a sample. */
    CHUNK_SMPL("Sampler", "smpl");


    private final int    fourCC;
    private final String description;


    /**
     * Constructor.
     *
     * @param description A descriptive text for the chunk
     * @param asciiID The ASCII representation of the ID
     */
    GigRiffChunkId (final String description, final String asciiID)
    {
        this.description = description;
        this.fourCC = RiffChunkId.toFourCC (asciiID);
    }


    /** {@inheritDoc} */
    @Override
    public int getFourCC ()
    {
        return this.fourCC;
    }


    /** {@inheritDoc} */
    @Override
    public String getDescription ()
    {
        return this.description;
    }
}
