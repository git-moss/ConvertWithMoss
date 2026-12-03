// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;


/**
 * A region of a GigaStudio instrument. A region covers a key range and is split into up to 256
 * dimension regions by up to 8 dimensions (5 dimensions and 32 dimension regions before version 3).
 *
 * @author Jürgen Moßgraber
 */
public class GigRegion
{
    /** The value of a sample index which does not reference any sample. */
    public static final int                    NO_SAMPLE                = -1;
    /** The maximum number of dimension regions before version 3. */
    public static final int                    MAX_DIMENSION_REGIONS    = 32;
    /** The maximum number of dimension regions since version 3. */
    public static final int                    MAX_DIMENSION_REGIONS_V3 = 256;

    private int                                keyLow                   = 0;
    private int                                keyHigh                  = 127;
    private int                                keyGroup                 = 0;
    private final List<GigDimensionDefinition> dimensionDefinitions     = new ArrayList<> ();
    private final List<GigDimensionRegion>     dimensionRegions         = new ArrayList<> ();
    private final List<Integer>                sampleIndices            = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param regionList The region list chunk
     * @param isVersion3 True if the file has version 3 or later
     * @throws ParseException Could not parse the region
     */
    public GigRegion (final GigChunk regionList, final boolean isVersion3) throws ParseException
    {
        final Optional<GigChunk> regionHeader = regionList.getSubChunk (DlsRiffChunkId.RGNH_ID);
        if (regionHeader.isPresent () && regionHeader.get ().hasData (12))
        {
            final GigChunk header = regionHeader.get ();
            this.keyLow = header.getUnsigned16 (0);
            this.keyHigh = header.getUnsigned16 (2);
            this.keyGroup = header.getUnsigned16 (10);
        }

        final Optional<GigChunk> dimensionRegionList = regionList.getSubList (GigRiffChunkId.LIST_3PRG);
        if (dimensionRegionList.isPresent ())
            for (final GigChunk dimensionRegionChunk: dimensionRegionList.get ().getSubLists (GigRiffChunkId.LIST_3EWL))
                this.dimensionRegions.add (new GigDimensionRegion (dimensionRegionChunk));

        // There is always at least 1 dimension region
        if (this.dimensionRegions.isEmpty ())
            this.dimensionRegions.add (new GigDimensionRegion ());

        final Optional<GigChunk> dimensionChunk = regionList.getSubChunk (GigRiffChunkId.CHUNK_3LNK);
        if (dimensionChunk.isEmpty ())
        {
            // A region without dimensions uses the sample of the DLS wave link
            final Optional<GigChunk> waveLink = regionList.getSubChunk (DlsRiffChunkId.WLNK_ID);
            if (waveLink.isPresent () && waveLink.get ().hasData (12))
                this.sampleIndices.add (Integer.valueOf (waveLink.get ().getSigned32 (8)));
            return;
        }
        this.readDimensions (dimensionChunk.get (), isVersion3);
    }


    /**
     * Constructor for writing a region.
     *
     * @param keyLow The lower end of the key range
     * @param keyHigh The upper end of the key range
     * @param keyGroup The key group (exclusive group), 0 for none
     * @param dimensionDefinitions The definitions of the active dimensions, the bit positions must
     *            be in ascending order without gaps
     * @param dimensionRegions The dimension regions, the number must be 2 to the power of the sum
     *            of the bits of all dimensions
     * @param sampleIndices The index of the sample in the wave pool for each dimension region,
     *            NO_SAMPLE if none
     */
    public GigRegion (final int keyLow, final int keyHigh, final int keyGroup, final List<GigDimensionDefinition> dimensionDefinitions, final List<GigDimensionRegion> dimensionRegions, final List<Integer> sampleIndices)
    {
        this.keyLow = keyLow;
        this.keyHigh = keyHigh;
        this.keyGroup = keyGroup;
        this.dimensionDefinitions.addAll (dimensionDefinitions);
        this.dimensionRegions.addAll (dimensionRegions);
        this.sampleIndices.addAll (sampleIndices);
    }


    /**
     * Create the region list chunk.
     *
     * @param isVersion3 True to create the chunks for version 3 or later
     * @return The list including its header
     */
    public byte [] createRegionList (final boolean isVersion3)
    {
        final ByteBuffer header = ByteBuffer.allocate (12).order (ByteOrder.LITTLE_ENDIAN);
        header.putShort ((short) this.keyLow);
        header.putShort ((short) this.keyHigh);
        header.putShort ((short) 0);
        header.putShort ((short) 127);
        // Self non-exclusive
        header.putShort ((short) 1);
        header.putShort ((short) this.keyGroup);

        // The region references the sample of the first dimension region which has one
        int firstSampleIndex = 0;
        for (final Integer sampleIndex: this.sampleIndices)
            if (sampleIndex.intValue () != NO_SAMPLE)
            {
                firstSampleIndex = sampleIndex.intValue ();
                break;
            }
        final ByteBuffer waveLink = ByteBuffer.allocate (12).order (ByteOrder.LITTLE_ENDIAN);
        waveLink.putInt (8, firstSampleIndex);

        final byte [] [] dimensionRegionLists = new byte [this.dimensionRegions.size ()] [];
        for (int i = 0; i < dimensionRegionLists.length; i++)
        {
            final GigDimensionRegion dimensionRegion = this.dimensionRegions.get (i);
            dimensionRegionLists[i] = GigChunkBuilder.createList (GigRiffChunkId.LIST_3EWL, GigChunkBuilder.createChunk (DlsRiffChunkId.WSMP_ID, dimensionRegion.createWaveSampleData ()), GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3EWA, dimensionRegion.createParameterData (isVersion3)));
        }

        // The dimension definitions are followed by unknown data which is always 0xFF
        final byte [] unknown = new byte [isVersion3 ? 16 : 10];
        Arrays.fill (unknown, (byte) 0xFF);

        return GigChunkBuilder.createList (DlsRiffChunkId.RGN_ID, GigChunkBuilder.createChunk (DlsRiffChunkId.RGNH_ID, header.array ()), GigChunkBuilder.createChunk (DlsRiffChunkId.WSMP_ID, this.dimensionRegions.get (0).createWaveSampleData ()), GigChunkBuilder.createChunk (DlsRiffChunkId.WLNK_ID, waveLink.array ()), GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3LNK, this.createDimensionData (isVersion3)), GigChunkBuilder.createList (GigRiffChunkId.LIST_3PRG, dimensionRegionLists), GigChunkBuilder.createList (isVersion3 ? GigRiffChunkId.LIST_3DNM : GigRiffChunkId.LIST_3DNL, new byte [0]), GigChunkBuilder.createChunk (GigRiffChunkId.CHUNK_3DDP, unknown));
    }


    /**
     * Create the content of the dimension definitions chunk ('3lnk').
     *
     * @param isVersion3 True to create the chunk for version 3 or later
     * @return The content
     */
    private byte [] createDimensionData (final boolean isVersion3)
    {
        final int maxDimensions = isVersion3 ? 8 : 5;
        final int maxDimensionRegions = isVersion3 ? MAX_DIMENSION_REGIONS_V3 : MAX_DIMENSION_REGIONS;
        final ByteBuffer buffer = ByteBuffer.allocate (4 + maxDimensions * 8 + maxDimensionRegions * 4).order (ByteOrder.LITTLE_ENDIAN);
        buffer.putInt (0, this.dimensionRegions.size ());
        for (final GigDimensionDefinition definition: this.dimensionDefinitions)
        {
            final int offset = 4 + definition.slot () * 8;
            final int shift = definition.bitPosition ();
            buffer.put (offset, (byte) definition.dimension ().getCode ());
            buffer.put (offset + 1, (byte) definition.bits ());
            buffer.put (offset + 2, (byte) shift);
            buffer.put (offset + 3, (byte) ((1 << shift + definition.bits ()) - (1 << shift)));
            // Before version 3 the number of zones is always 2 to the power of bits and not stored
            buffer.put (offset + 4, (byte) (isVersion3 ? definition.zones () : 0));
        }

        final int sampleIndicesOffset = 4 + maxDimensions * 8;
        for (int i = 0; i < maxDimensionRegions; i++)
            buffer.putInt (sampleIndicesOffset + i * 4, i < this.sampleIndices.size () ? this.sampleIndices.get (i).intValue () : NO_SAMPLE);
        return buffer.array ();
    }


    /**
     * Read the dimension definitions and the sample references from the '3lnk' chunk.
     *
     * @param chunk The chunk
     * @param isVersion3 True if the file has version 3 or later
     * @throws ParseException Could not parse the chunk
     */
    private void readDimensions (final GigChunk chunk, final boolean isVersion3) throws ParseException
    {
        // Version 3 supports 8 dimensions and 256 dimension regions, before only 5 and 32
        final int maxDimensions = isVersion3 ? 8 : 5;
        final int sampleIndicesOffset = isVersion3 ? 68 : 44;
        if (!chunk.hasData (sampleIndicesOffset))
            throw new ParseException ("Unsound 3lnk chunk.");

        final int numDimensionRegions = (int) chunk.getUnsigned32 (0);
        int bitPosition = 0;
        for (int i = 0; i < maxDimensions; i++)
        {
            final int offset = 4 + i * 8;
            final int code = chunk.getUnsigned8 (offset);
            final int bits = chunk.getUnsigned8 (offset + 1);
            if (code == 0)
                continue;
            // The number of zones does not need to be 2 to the power of bits since version 3
            final int zonesValue = chunk.getUnsigned8 (offset + 4);
            final int zones = zonesValue == 0 ? 1 << bits : zonesValue;
            this.dimensionDefinitions.add (new GigDimensionDefinition (i, GigDimension.fromCode (code), bits, zones, bitPosition));
            bitPosition += bits;
        }

        if (!chunk.hasData (sampleIndicesOffset + 4 * numDimensionRegions))
            throw new ParseException ("Unsound 3lnk chunk.");
        for (int i = 0; i < numDimensionRegions; i++)
            this.sampleIndices.add (Integer.valueOf (chunk.getSigned32 (sampleIndicesOffset + 4 * i)));
    }


    /**
     * Get the lower end of the key range.
     *
     * @return The key [0..127]
     */
    public int getKeyLow ()
    {
        return this.keyLow;
    }


    /**
     * Get the upper end of the key range.
     *
     * @return The key [0..127]
     */
    public int getKeyHigh ()
    {
        return this.keyHigh;
    }


    /**
     * Get the key group (exclusive group) of the region.
     *
     * @return The key group, 0 if the region is not assigned to a key group
     */
    public int getKeyGroup ()
    {
        return this.keyGroup;
    }


    /**
     * Get the definitions of the active dimensions.
     *
     * @return The definitions in the order of their bit positions
     */
    public List<GigDimensionDefinition> getDimensionDefinitions ()
    {
        return this.dimensionDefinitions;
    }


    /**
     * Get a dimension region.
     *
     * @param index The index of the dimension region
     * @return The dimension region, if present
     */
    public Optional<GigDimensionRegion> getDimensionRegion (final int index)
    {
        return index >= 0 && index < this.dimensionRegions.size () ? Optional.of (this.dimensionRegions.get (index)) : Optional.empty ();
    }


    /**
     * Get the number of dimension regions.
     *
     * @return The number
     */
    public int getNumberOfDimensionRegions ()
    {
        return this.dimensionRegions.size ();
    }


    /**
     * Get the index of the sample in the wave pool which is referenced by the dimension region.
     *
     * @param index The index of the dimension region
     * @return The index of the sample in the wave pool, NO_SAMPLE if there is none
     */
    public int getSampleIndex (final int index)
    {
        return index >= 0 && index < this.sampleIndices.size () ? this.sampleIndices.get (index).intValue () : NO_SAMPLE;
    }


    /**
     * Calculates the upper limit of a zone of a dimension which is split into ranges (e.g. the
     * velocity). Version 3 files store the upper limit in each dimension region, version 2 files
     * only for the velocity. If there are no limits, the 128 values are split into equal parts.
     *
     * @param definition The definition of the dimension
     * @param dimensionRegionIndex The index of the dimension region with the zone
     * @param zone The zone of the dimension
     * @return The upper limit of the zone [0..127]
     */
    public int getZoneUpperLimit (final GigDimensionDefinition definition, final int dimensionRegionIndex, final int zone)
    {
        // The first zone of the dimension decides which kind of limits are used
        final int firstZoneIndex = dimensionRegionIndex & ~(((1 << definition.bits ()) - 1) << definition.bitPosition ());
        final Optional<GigDimensionRegion> firstZone = this.getDimensionRegion (firstZoneIndex);
        final Optional<GigDimensionRegion> dimensionRegion = this.getDimensionRegion (dimensionRegionIndex);
        if (firstZone.isPresent () && dimensionRegion.isPresent ())
        {
            if (firstZone.get ().getDimensionUpperLimit (definition.slot ()) > 0)
                return dimensionRegion.get ().getDimensionUpperLimit (definition.slot ());
            if (definition.dimension () == GigDimension.VELOCITY && firstZone.get ().getVelocityUpperLimit () > 0)
                return dimensionRegion.get ().getVelocityUpperLimit ();
        }
        if (zone >= definition.zones () - 1)
            return 127;
        return (zone + 1) * 128 / definition.zones () - 1;
    }
}
