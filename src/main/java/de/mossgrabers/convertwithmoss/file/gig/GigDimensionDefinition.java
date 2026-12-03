// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

/**
 * The definition of an active dimension of a region. The index of a dimension region is the sum of
 * the zone numbers of all dimensions, each shifted by the bit position of its dimension.
 *
 * @param slot The slot of the dimension in the region (0-7), this is also the index into the
 *            dimension upper limits of the dimension regions
 * @param dimension The dimension
 * @param bits The number of bits used for the zone number of the dimension
 * @param zones The number of zones of the dimension, might be less than 2 to the power of bits
 * @param bitPosition The position of the bits of this dimension in the dimension region index
 *
 * @author Jürgen Moßgraber
 */
public record GigDimensionDefinition (int slot, GigDimension dimension, int bits, int zones, int bitPosition)
{
    // Intentionally empty
}
