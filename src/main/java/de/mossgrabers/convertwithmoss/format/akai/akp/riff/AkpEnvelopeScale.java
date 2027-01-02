// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.akp.riff;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;


/**
 * Converts the envelope and level settings of the Akai samplers. The values were measured with a Z4
 * which played a S5000/S6000 program. The attack of the amplitude is linear. Its decay and release
 * fall with a constant number of dB per second, the sustain is a level in dB. The filter envelope
 * moves the cutoff with a constant speed.
 *
 * @author Jürgen Moßgraber
 */
final class AkpEnvelopeScale
{
    /**
     * The number of steps of a level for 1 dB. This is valid for the zone level, the sustain, the
     * velocity sensitivity and the modulation amounts of the amplitude. It is also the factor with
     * which the Z8 converts its own zone levels, which are stored in dB.
     */
    static final double            LEVEL_STEPS_PER_DB   = 2.42;

    private static final int       MAX_VALUE            = 100;
    /** The drop in dB which is regarded as silence. The decay and release times are for it. */
    private static final double    SILENCE_DB           = 60;
    /** The slope of a curve in the model which falls by 1 dB with a constant speed in dB. */
    private static final double    SLOPE_PER_DB         = -Math.log (10) / 200.0;
    /** The drop in dB at which a curve of the model is compared to the constant decay. */
    private static final double    COMPARE_DB           = 20;
    /** The part of the full level which the velocity 64 loses with a velocity depth of 1. */
    private static final double    MIDDLE_VELOCITY_DROP = 1.0 - 64.0 * 64.0 / (127.0 * 127.0);

    /** The times in seconds of the settings 0, 20, 30, ... 100 of the amplitude attack. */
    private static final double [] ATTACK_TIMES         =
    {
        0.003,
        0.0115,
        0.0225,
        0.188,
        0.276,
        0.581,
        1.658,
        5.46,
        15.48,
        43.7
    };

    /**
     * The times in seconds of the settings 0, 20, 30, ... 100 in which the amplitude decay and
     * release fall by 60 dB. The Z4 uses the same time for all values from 80 on.
     */
    private static final double [] DECAY_TIMES          =
    {
        0.003,
        0.039,
        0.208,
        0.452,
        1.362,
        4.63,
        12.8,
        38.4,
        38.4,
        38.4
    };

    /**
     * The times in seconds of the settings 0, 20, 30, ... 100 in which the filter envelope moves
     * over its full range. Measured are 40, 60, 70 and 80, the others are estimated.
     */
    private static final double [] FILTER_TIMES         =
    {
        0.003,
        0.17,
        0.31,
        0.56,
        0.99,
        1.75,
        3.1,
        5.3,
        9.1,
        15.5
    };

    private static final double [] TABLE_VALUES         =
    {
        0,
        20,
        30,
        40,
        50,
        60,
        70,
        80,
        90,
        100
    };


    /**
     * Constructor.
     */
    private AkpEnvelopeScale ()
    {
        // Intentionally empty
    }


    /**
     * Fill the times, the sustain and the slopes of an amplitude envelope.
     *
     * @param envelope The envelope to fill
     * @param attack The attack setting
     * @param decay The decay setting
     * @param sustain The sustain setting
     * @param release The release setting
     */
    static void fillAmpEnvelope (final IEnvelope envelope, final int attack, final int decay, final int sustain, final int release)
    {
        envelope.setAttackTime (toTime (ATTACK_TIMES, attack));
        // The decay ends when the sustain is reached
        final double decayRange = sustain <= 0 ? SILENCE_DB : getSustainDrop (sustain);
        envelope.setDecayTime (toTime (DECAY_TIMES, decay) * decayRange / SILENCE_DB);
        envelope.setDecaySlope (SLOPE_PER_DB * decayRange);
        envelope.setSustainLevel (sustain <= 0 ? 0 : Math.pow (10, -getSustainDrop (sustain) / 20.0));
        envelope.setReleaseTime (toTime (DECAY_TIMES, release));
        envelope.setReleaseSlope (SLOPE_PER_DB * SILENCE_DB);
    }


    /**
     * Get the attack setting of an amplitude envelope.
     *
     * @param seconds The attack time in seconds
     * @return The setting in the range of [0..100]
     */
    static int getAmpAttack (final double seconds)
    {
        return fromTime (ATTACK_TIMES, seconds);
    }


    /**
     * Get the sustain setting of an amplitude envelope.
     *
     * @param level The sustain level in the range of [0..1]
     * @return The setting in the range of [0..100]
     */
    static int getAmpSustain (final double level)
    {
        if (level <= 0)
            return 0;
        return Math.clamp (Math.round (MAX_VALUE + 20.0 * Math.log10 (level) * LEVEL_STEPS_PER_DB), 0, MAX_VALUE);
    }


    /**
     * Get the decay or release setting of an amplitude envelope. The curve of the model is compared
     * at a drop of 20 dB or at its end if it does not fall that much.
     *
     * @param seconds The time in seconds
     * @param slope The slope of the model in the range of [-1..1]
     * @param endLevel The level at the end of the time relative to the start
     * @return The setting in the range of [0..100]
     */
    static int getAmpDecay (final double seconds, final double slope, final double endLevel)
    {
        final double range = endLevel <= 0 ? COMPARE_DB : Math.min (COMPARE_DB, -20.0 * Math.log10 (endLevel));
        if (range <= 0)
            return fromTime (DECAY_TIMES, seconds);
        // The curve of the model is (1 - e^(k*x)) / (1 - e^k) with k = 10 * slope
        final double part = Math.min (1, (1.0 - Math.pow (10, -range / 20.0)) / (1.0 - Math.max (0, endLevel)));
        final double k = 10.0 * slope;
        final double position = Math.abs (k) < 0.001 ? part : Math.log (1.0 - part * (1.0 - Math.exp (k))) / k;
        return fromTime (DECAY_TIMES, seconds * position * SILENCE_DB / range);
    }


    /**
     * Get the time in which the filter or auxiliary envelope moves from one level to another one.
     *
     * @param rate The setting of the rate
     * @param fromLevel The first level in the range of [0..1]
     * @param toLevel The second level in the range of [0..1]
     * @return The time in seconds
     */
    static double getFilterTime (final int rate, final double fromLevel, final double toLevel)
    {
        return toTime (FILTER_TIMES, rate) * Math.abs (toLevel - fromLevel);
    }


    /**
     * Get the setting of a rate of the filter or auxiliary envelope.
     *
     * @param seconds The time in seconds
     * @param fromLevel The first level in the range of [0..1]
     * @param toLevel The second level in the range of [0..1]
     * @return The setting in the range of [0..100], 0 if both levels are identical
     */
    static int getFilterRate (final double seconds, final double fromLevel, final double toLevel)
    {
        final double range = Math.abs (toLevel - fromLevel);
        return range < 0.005 ? 0 : fromTime (FILTER_TIMES, seconds / range);
    }


    /**
     * Convert the velocity sensitivity. The sampler changes the level by a constant number of dB
     * for each velocity, the model with the square of the velocity. Both are identical at the
     * middle and the highest velocity.
     *
     * @param sensitivity The sensitivity in the range of [-100..100]
     * @return The depth in the range of [-1..1], settings above 28 exceed the range
     */
    static double toVelocityDepth (final int sensitivity)
    {
        final double depth = (1.0 - Math.pow (10, -Math.abs (sensitivity) / LEVEL_STEPS_PER_DB / 20.0)) / MIDDLE_VELOCITY_DROP;
        return Math.signum (sensitivity) * Math.min (1, depth);
    }


    /**
     * Get the velocity sensitivity for a depth of the model.
     *
     * @param depth The depth in the range of [-1..1]
     * @return The sensitivity
     */
    static int fromVelocityDepth (final double depth)
    {
        final double limitedDepth = Math.min (1, Math.abs (depth));
        return (int) Math.round (Math.signum (depth) * getMiddleVelocityDrop (limitedDepth) * LEVEL_STEPS_PER_DB);
    }


    /**
     * Get the level by which the middle velocity is quieter than the highest one.
     *
     * @param depth The depth of the amplitude velocity modulation of the model
     * @return The level in dB, 0 if the depth is not positive
     */
    static double getMiddleVelocityDrop (final double depth)
    {
        return depth <= 0 ? 0 : -20.0 * Math.log10 (1.0 - Math.min (1, depth) * MIDDLE_VELOCITY_DROP);
    }


    /**
     * Get the distance of the sustain to the full level.
     *
     * @param sustain The sustain setting
     * @return The distance in dB
     */
    private static double getSustainDrop (final int sustain)
    {
        return (MAX_VALUE - Math.min (sustain, MAX_VALUE)) / LEVEL_STEPS_PER_DB;
    }


    /**
     * Convert a setting to a time.
     *
     * @param times The times of the table values
     * @param value The setting, limited to the range of [0..100]
     * @return The time in seconds
     */
    private static double toTime (final double [] times, final int value)
    {
        final int limitedValue = Math.clamp (value, 0, MAX_VALUE);
        int index = 0;
        while (index < TABLE_VALUES.length - 2 && limitedValue > TABLE_VALUES[index + 1])
            index++;
        final double position = (limitedValue - TABLE_VALUES[index]) / (TABLE_VALUES[index + 1] - TABLE_VALUES[index]);
        return times[index] * Math.pow (times[index + 1] / times[index], position);
    }


    /**
     * Convert a time to a setting.
     *
     * @param times The times of the table values
     * @param seconds The time in seconds
     * @return The lowest setting in the range of [0..100] whose time is the closest to the given
     *         one
     */
    private static int fromTime (final double [] times, final double seconds)
    {
        if (seconds <= 0)
            return 0;

        int bestValue = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int value = 0; value <= MAX_VALUE; value++)
        {
            // The times grow exponentially, therefore compare on a logarithmic scale
            final double distance = Math.abs (Math.log (toTime (times, value) / seconds));
            if (distance < bestDistance - 1e-9)
            {
                bestDistance = distance;
                bestValue = value;
            }
        }
        return bestValue;
    }
}
