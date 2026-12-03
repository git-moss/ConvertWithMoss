// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;
import de.mossgrabers.convertwithmoss.file.riff.InfoRiffChunkId;


/**
 * A GigaStudio instrument.
 *
 * @author Jürgen Moßgraber
 */
public class GigInstrument
{
    private String                name             = "";
    private boolean               isDrumInstrument = false;
    private int                   fineTune         = 0;
    private int                   pitchbendRange   = 2;
    private int                   keyswitchLow     = 0;
    private int                   keyswitchHigh    = 0;
    private final List<GigRegion> regions          = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param instrumentList The instrument list chunk
     * @param isVersion3 True if the file has version 3 or later
     * @throws ParseException Could not parse the instrument
     */
    public GigInstrument (final GigChunk instrumentList, final boolean isVersion3) throws ParseException
    {
        final Optional<GigChunk> infoList = instrumentList.getSubList (InfoRiffChunkId.INFO_ID);
        if (infoList.isPresent ())
        {
            final Optional<GigChunk> nameChunk = infoList.get ().getSubChunk (InfoRiffChunkId.INFO_INAM);
            if (nameChunk.isPresent ())
                this.name = nameChunk.get ().getAsciiString (0, (int) nameChunk.get ().getSize ());
        }

        // Bit 31 of the bank is the drum flag, see DLS
        final Optional<GigChunk> instrumentHeader = instrumentList.getSubChunk (DlsRiffChunkId.INSH_ID);
        if (instrumentHeader.isPresent () && instrumentHeader.get ().hasData (12))
            this.isDrumInstrument = (instrumentHeader.get ().getUnsigned32 (4) & 0x80000000L) != 0;

        final Optional<GigChunk> articulationList = instrumentList.getSubList (DlsRiffChunkId.LART_ID);
        if (articulationList.isPresent ())
        {
            final Optional<GigChunk> parameterChunk = articulationList.get ().getSubChunk (GigRiffChunkId.CHUNK_3EWG);
            if (parameterChunk.isPresent () && parameterChunk.get ().hasData (12))
            {
                final GigChunk parameters = parameterChunk.get ();
                this.fineTune = parameters.getSigned16 (6);
                this.pitchbendRange = parameters.getSigned16 (8);
                // Bit 0 is the piano release mode, bits 1-7 the start of the keyswitch range
                this.keyswitchLow = parameters.getUnsigned8 (10) >> 1;
                this.keyswitchHigh = parameters.getUnsigned8 (11);
            }
        }

        final Optional<GigChunk> regionList = instrumentList.getSubList (DlsRiffChunkId.LRGN_ID);
        if (regionList.isPresent ())
            for (final GigChunk regionChunk: regionList.get ().getSubLists (DlsRiffChunkId.RGN_ID))
                this.regions.add (new GigRegion (regionChunk, isVersion3));
    }


    /**
     * Constructor for writing an instrument.
     *
     * @param name The name of the instrument
     * @param isDrumInstrument True if it is a drum instrument
     * @param pitchbendRange The pitch-bend range in semi-tones
     * @param regions The regions, the key ranges must not overlap
     */
    public GigInstrument (final String name, final boolean isDrumInstrument, final int pitchbendRange, final List<GigRegion> regions)
    {
        this.name = name;
        this.isDrumInstrument = isDrumInstrument;
        this.pitchbendRange = pitchbendRange;
        this.regions.addAll (regions);
    }


    /**
     * Create the instrument list chunk.
     *
     * @param isVersion3 True to create the chunks for version 3 or later
     * @param programIndex The index of the instrument in the file, used as the MIDI program and
     *            bank
     * @return The list including its header
     */
    public byte [] createInstrumentList (final boolean isVersion3, final int programIndex)
    {
        final ByteBuffer header = ByteBuffer.allocate (12).order (ByteOrder.LITTLE_ENDIAN);
        header.putInt (this.regions.size ());
        // The bank (MIDI CC0) is stored in bits 8-14, bit 31 is the drum flag
        header.putInt ((programIndex / 128 & 0x7F) << 8 | (this.isDrumInstrument ? 0x80000000 : 0));
        header.putInt (programIndex % 128);

        final byte [] [] regionLists = new byte [this.regions.size ()] [];
        for (int i = 0; i < regionLists.length; i++)
            regionLists[i] = this.regions.get (i).createRegionList (isVersion3);

        // Version 3 contains space for MIDI rules
        final ByteBuffer parameters = ByteBuffer.allocate (isVersion3 ? 16416 : 12).order (ByteOrder.LITTLE_ENDIAN);
        parameters.putShort (6, (short) this.fineTune);
        parameters.putShort (8, (short) this.pitchbendRange);
        parameters.put (10, (byte) (this.keyswitchLow << 1));
        parameters.put (11, (byte) this.keyswitchHigh);

        final byte [] info = GigChunkBuilder.createList (InfoRiffChunkId.INFO_ID, GigChunkBuilder.createTextChunk (InfoRiffChunkId.INFO_INAM, this.name, 64), GigChunkBuilder.createTextChunk (InfoRiffChunkId.INFO_ISFT, "ConvertWithMoss", 12));
        return GigChunkBuilder.createList (DlsRiffChunkId.INS_ID, info, GigChunkBuilder.createChunk (DlsRiffChunkId.DLID_ID, GigChunkBuilder.createDlsId ()), GigChunkBuilder.createChunk (DlsRiffChunkId.INSH_ID, header.array ()), GigChunkBuilder.createList (DlsRiffChunkId.LRGN_ID, regionLists), GigChunkBuilder.createList (DlsRiffChunkId.LART_ID, GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3EWG, parameters.array ())));
    }


    /**
     * Get the name of the instrument.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Check if this is a drum instrument.
     *
     * @return True if it is a drum instrument
     */
    public boolean isDrumInstrument ()
    {
        return this.isDrumInstrument;
    }


    /**
     * Get the fine tuning of the instrument.
     *
     * @return The fine tuning in cents
     */
    public int getFineTune ()
    {
        return this.fineTune;
    }


    /**
     * Get the pitch-bend range.
     *
     * @return The range in semi-tones
     */
    public int getPitchbendRange ()
    {
        return this.pitchbendRange;
    }


    /**
     * Get the lowest key of the keyswitch range.
     *
     * @return The key
     */
    public int getKeyswitchLow ()
    {
        return this.keyswitchLow;
    }


    /**
     * Get the highest key of the keyswitch range.
     *
     * @return The key
     */
    public int getKeyswitchHigh ()
    {
        return this.keyswitchHigh;
    }


    /**
     * Set the keyswitch range.
     *
     * @param keyswitchLow The lowest key of the range
     * @param keyswitchHigh The highest key of the range
     */
    public void setKeyswitchRange (final int keyswitchLow, final int keyswitchHigh)
    {
        this.keyswitchLow = keyswitchLow;
        this.keyswitchHigh = keyswitchHigh;
    }


    /**
     * Get the regions.
     *
     * @return The regions
     */
    public List<GigRegion> getRegions ()
    {
        return this.regions;
    }
}
