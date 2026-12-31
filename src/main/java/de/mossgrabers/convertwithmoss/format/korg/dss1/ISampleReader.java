// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import de.mossgrabers.convertwithmoss.core.model.ISampleData;


/**
 * Reads the samples of a multi-sound.
 *
 * @author Jürgen Moßgraber
 */
@FunctionalInterface
public interface ISampleReader
{
    /**
     * Read samples and convert them to signed 16-bit.
     *
     * @param start The first sample
     * @param numFrames The number of samples
     * @param rateIndex The index of the sample rate
     * @return The converted samples
     */
    ISampleData read (int start, int numFrames, int rateIndex);
}
