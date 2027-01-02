// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.akp.riff;

import de.mossgrabers.convertwithmoss.core.model.IFilter;


/**
 * Converts the settings of the filter of the Akai samplers. The values were measured with the
 * 2-pole low-pass of a Z4 which played a S5000/S6000 program. The modulations move the cutoff in
 * steps of its setting, therefore their range in cents depends on the cutoff.
 *
 * @author Jürgen Moßgraber
 */
final class AkpFilterScale
{
    /** The highest cutoff setting. */
    static final int               MAX_CUTOFF           = 100;
    /** The highest resonance setting of the S5000/S6000. */
    static final int               MAX_RESONANCE        = 12;
    /** The number of cutoff steps of a filter envelope depth of 1. */
    static final double            ENVELOPE_STEPS       = 0.5;
    /** The number of cutoff steps of a modulation amount of 1 of the S5000/S6000. */
    static final double            MODULATION_STEPS     = 1.0 / 1.5;

    /** The frequencies in Hertz of the cutoff settings 0, 10, ... 100, the last one is open. */
    private static final double [] CUTOFF_FREQUENCIES   =
    {
        21.7,
        38.8,
        68.8,
        118.6,
        211.5,
        393.4,
        726.7,
        1358.2,
        2627.9,
        5762.4,
        IFilter.MAX_FREQUENCY
    };
    private static final int       CUTOFF_TABLE_STEP    = 10;

    /** The height of the resonance peak in dB of the settings 0, 4, 8 and 12. */
    private static final double [] RESONANCE_LEVELS     =
    {
        0,
        0,
        7.3,
        17.9
    };
    private static final int       RESONANCE_TABLE_STEP = 4;


    /**
     * Constructor.
     */
    private AkpFilterScale ()
    {
        // Intentionally empty
    }


    /**
     * Convert a cutoff setting to a frequency.
     *
     * @param cutoff The cutoff, limited to the range of [0..100]
     * @return The frequency in Hertz
     */
    static double toFrequency (final double cutoff)
    {
        final double position = Math.clamp (cutoff, 0, MAX_CUTOFF) / CUTOFF_TABLE_STEP;
        final int index = Math.min ((int) position, CUTOFF_FREQUENCIES.length - 2);
        final double low = CUTOFF_FREQUENCIES[index];
        return low * Math.pow (CUTOFF_FREQUENCIES[index + 1] / low, position - index);
    }


    /**
     * Convert a frequency to a cutoff setting.
     *
     * @param frequency The frequency in Hertz
     * @return The cutoff in the range of [0..100], not rounded
     */
    static double fromFrequency (final double frequency)
    {
        if (frequency <= CUTOFF_FREQUENCIES[0])
            return 0;
        for (int i = 1; i < CUTOFF_FREQUENCIES.length; i++)
            if (frequency <= CUTOFF_FREQUENCIES[i])
            {
                final double low = CUTOFF_FREQUENCIES[i - 1];
                return (i - 1 + Math.log (frequency / low) / Math.log (CUTOFF_FREQUENCIES[i] / low)) * CUTOFF_TABLE_STEP;
            }
        return MAX_CUTOFF;
    }


    /**
     * Get the distance between two cutoff settings.
     *
     * @param fromCutoff The first cutoff, limited to the range of [0..100]
     * @param toCutoff The second cutoff, limited to the range of [0..100]
     * @return The distance in cents
     */
    static double getCents (final double fromCutoff, final double toCutoff)
    {
        return 1200.0 * Math.log (toFrequency (toCutoff) / toFrequency (fromCutoff)) / Math.log (2);
    }


    /**
     * Get the range of a modulation of the cutoff. If it exceeds the range of the cutoff, the same
     * number of steps next to the limit is used. This keeps the modulation if another one moves the
     * cutoff away from the limit.
     *
     * @param cutoff The cutoff in the range of [0..100]
     * @param steps The number of steps by which the cutoff is moved, can be negative
     * @return The range in cents
     */
    static double getModulationCents (final double cutoff, final double steps)
    {
        final double limitedSteps = Math.clamp (steps, -MAX_CUTOFF, MAX_CUTOFF);
        final double start = Math.clamp (cutoff, Math.max (0, -limitedSteps), Math.min (MAX_CUTOFF, MAX_CUTOFF - limitedSteps));
        return getCents (start, start + limitedSteps);
    }


    /**
     * Get the depth of the filter envelope for a range in cents. The inverse of getModulationCents.
     *
     * @param cutoff The cutoff in the range of [0..100]
     * @param cents The range in cents, can be negative
     * @return The depth in the range of [-100..100] which is the closest to the given range
     */
    static int getEnvelopeDepth (final double cutoff, final double cents)
    {
        int bestDepth = 0;
        double bestDistance = Math.abs (cents);
        for (int depth = -100; depth <= 100; depth++)
        {
            final double distance = Math.abs (getModulationCents (cutoff, depth * ENVELOPE_STEPS) - cents);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                bestDepth = depth;
            }
        }
        return bestDepth;
    }


    /**
     * Convert a resonance setting. The values above 12, which only exist on the Z4/Z8/MPC4000, were
     * not measured, therefore they are limited to the one of 12.
     *
     * @param resonance The resonance, 0 or larger
     * @return The resonance in the range of [0..1] where 1 is the maximum of the model
     */
    static double toResonance (final int resonance)
    {
        final double position = Math.clamp (resonance, 0, MAX_RESONANCE) / (double) RESONANCE_TABLE_STEP;
        final int index = Math.min ((int) position, RESONANCE_LEVELS.length - 2);
        final double level = RESONANCE_LEVELS[index] + (position - index) * (RESONANCE_LEVELS[index + 1] - RESONANCE_LEVELS[index]);
        return level / IFilter.MAX_RESONANCE;
    }


    /**
     * Convert a resonance to the setting of the S5000/S6000.
     *
     * @param resonance The resonance in the range of [0..1]
     * @return The closest setting in the range of [0..12]
     */
    static int fromResonance (final double resonance)
    {
        int bestResonance = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i <= MAX_RESONANCE; i++)
        {
            final double distance = Math.abs (toResonance (i) - resonance);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                bestResonance = i;
            }
        }
        return bestResonance;
    }
}
