// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.akp.riff;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.file.riff.RawRIFFChunk;
import de.mossgrabers.convertwithmoss.file.riff.RiffChunkId;


/**
 * Reads the program in the format of the Z4/Z8/MPC4000 from the 'z48 ' chunk. It contains settings
 * which are missing in the S5000/S6000 chunks of the same file: all 128 key-groups of a drum
 * program, the level of the key-groups, more filter types and the modulations of each key-group.
 * The format is described in documentation/design/AKAI_AKP_FORMAT.md.
 *
 * @author Jürgen Moßgraber
 */
public class AkpZ48Program
{
    /** The number of slots of the modulation matrix. */
    static final int                   NUMBER_OF_MODULATIONS = 64;

    /** The length of version 1 of the modulations chunk: version, 64 sources, 64 destinations. */
    private static final int           LENGTH_MODULATIONS_V1 = 129;
    /** The length of version 2, which has 64 additional values in front of the destinations. */
    private static final int           LENGTH_MODULATIONS_V2 = 193;

    private final List<AkpZ48Keygroup> keygroups             = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param chunk The 'z48 ' chunk
     * @throws ParseException Could not parse the chunk
     */
    public AkpZ48Program (final RawRIFFChunk chunk) throws ParseException
    {
        final Map<String, List<byte []>> subChunks = readSubChunks (chunk.getData ());

        final byte [] modulations = getSubChunk (subChunks, "mods", 0, LENGTH_MODULATIONS_V1);
        final int destinationOffset = modulations.length >= LENGTH_MODULATIONS_V2 ? LENGTH_MODULATIONS_V2 - NUMBER_OF_MODULATIONS : LENGTH_MODULATIONS_V1 - NUMBER_OF_MODULATIONS;
        final int [] sources = new int [NUMBER_OF_MODULATIONS];
        final int [] destinations = new int [NUMBER_OF_MODULATIONS];
        for (int i = 0; i < NUMBER_OF_MODULATIONS; i++)
        {
            sources[i] = Byte.toUnsignedInt (modulations[1 + i]);
            destinations[i] = Byte.toUnsignedInt (modulations[destinationOffset + i]);
        }

        for (final byte [] data: subChunks.getOrDefault ("kgrp", Collections.emptyList ()))
            this.keygroups.add (new AkpZ48Keygroup (data, sources, destinations));
        if (this.keygroups.isEmpty ())
            throw new ParseException ("The 'z48 ' chunk contains no key-groups.");
    }


    /**
     * Create the sample zones of all key-groups.
     *
     * @param tuningChunk The tuning chunk of the S5000/S6000 program, which contains the same
     *            tuning and pitch-bend range
     * @param s5000Keygroups The key-groups of the S5000/S6000 program, which are the same but only
     *            the first 99 ones are present
     * @return The sample zones
     */
    public List<ISampleZone> createSampleZones (final AkpTuning tuningChunk, final List<AkpKeygroup> s5000Keygroups)
    {
        final List<ISampleZone> sampleZones = new ArrayList<> ();
        for (int i = 0; i < this.keygroups.size (); i++)
            sampleZones.addAll (this.keygroups.get (i).createSampleZones (tuningChunk, i < s5000Keygroups.size () ? Optional.of (s5000Keygroups.get (i)) : Optional.empty ()));

        // The levels are valid for the middle velocity but the model uses the highest one. This
        // only matters if the key-groups have different velocity sensitivities: lower the ones
        // which gain less than the maximum towards the highest velocity to keep the balance
        double maximumDrop = 0;
        for (final ISampleZone sampleZone: sampleZones)
            maximumDrop = Math.max (maximumDrop, getMiddleVelocityDrop (sampleZone));
        for (final ISampleZone sampleZone: sampleZones)
            sampleZone.setGain (sampleZone.getGain () + getMiddleVelocityDrop (sampleZone) - maximumDrop);
        return sampleZones;
    }


    /**
     * Get the level by which the middle velocity of a zone is quieter than the highest one.
     *
     * @param sampleZone The sample zone
     * @return The level in dB
     */
    private static double getMiddleVelocityDrop (final ISampleZone sampleZone)
    {
        return AkpEnvelopeScale.getMiddleVelocityDrop (sampleZone.getAmplitudeVelocityModulator ().getDepth ());
    }


    /**
     * Check if a key-group which plays a sample uses the filter type TRIPLE, which combines 3
     * filters. Only one of them can be converted.
     *
     * @return True if the filter type is used
     */
    public boolean hasTripleFilter ()
    {
        for (final AkpZ48Keygroup keygroup: this.keygroups)
            if (keygroup.isUsed () && keygroup.isTripleFilter ())
                return true;
        return false;
    }


    /**
     * Split the data of a chunk into its sub-chunks.
     *
     * @param data The data of the chunk
     * @return The data of the sub-chunks in the order of the file mapped to their ID
     * @throws ParseException A sub-chunk is larger than the chunk
     */
    static Map<String, List<byte []>> readSubChunks (final byte [] data) throws ParseException
    {
        final Map<String, List<byte []>> subChunks = new HashMap<> ();
        int position = 0;
        while (position + 8 <= data.length)
        {
            final int fourCC = Byte.toUnsignedInt (data[position]) << 24 | Byte.toUnsignedInt (data[position + 1]) << 16 | Byte.toUnsignedInt (data[position + 2]) << 8 | Byte.toUnsignedInt (data[position + 3]);
            final int size = Byte.toUnsignedInt (data[position + 4]) | Byte.toUnsignedInt (data[position + 5]) << 8 | Byte.toUnsignedInt (data[position + 6]) << 16 | Byte.toUnsignedInt (data[position + 7]) << 24;
            final int start = position + 8;
            if (size < 0 || size > data.length - start)
                throw new ParseException ("Sub-chunk of 'z48 ' chunk is larger than the chunk.");
            subChunks.computeIfAbsent (RiffChunkId.toASCII (fourCC), _ -> new ArrayList<> ()).add (Arrays.copyOfRange (data, start, start + size));
            position = start + size + size % 2;
        }
        return subChunks;
    }


    /**
     * Get the data of a sub-chunk and check its size.
     *
     * @param subChunks The sub-chunks
     * @param id The ID of the sub-chunk
     * @param index The index of the sub-chunk if there are several ones with the same ID
     * @param minimumSize The required size
     * @return The data of the sub-chunk
     * @throws ParseException The sub-chunk is missing or too small
     */
    static byte [] getSubChunk (final Map<String, List<byte []>> subChunks, final String id, final int index, final int minimumSize) throws ParseException
    {
        final List<byte []> chunks = subChunks.getOrDefault (id, Collections.emptyList ());
        if (index >= chunks.size () || chunks.get (index).length < minimumSize)
            throw new ParseException ("The '" + id + "' sub-chunk of the 'z48 ' chunk is missing or too small.");
        return chunks.get (index);
    }
}
