// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.blackbox;

/**
 * Converts the modulation of the level of a blackbox pad by the velocity. Measured on a blackbox:
 * the level changes linearly in dB, by 0.645dB for each velocity step with an amount of 1000. It is
 * not changed at the velocity 100, higher velocities raise it. The factory presets use an amount of
 * 400.
 *
 * @author Jürgen Moßgraber
 */
final class BlackboxVelocity
{
    /** The change of the level in dB for each velocity step with an amount of 1000. */
    private static final double DB_PER_STEP      = 0.645;
    /** The velocity which does not change the level. */
    private static final int    NEUTRAL_VELOCITY = 100;
    private static final int    MAXIMUM_VELOCITY = 127;
    /** The velocity at which the level is the same as the one of the model. */
    private static final int    MATCHED_VELOCITY = 64;
    /** The amplitude at the matched velocity with the full depth: the square of the velocity. */
    private static final double MATCHED_LEVEL    = Math.pow (MATCHED_VELOCITY / (double) MAXIMUM_VELOCITY, 2);


    /**
     * Private constructor since this is a utility class.
     */
    private BlackboxVelocity ()
    {
        // Intentionally empty
    }


    /**
     * Get the modulation amount for a depth.
     *
     * @param depth The depth of the velocity modulation in the range of [-1..1]
     * @return The amount, 0 if the velocity has no influence, the full depth is 293
     */
    static int depthToAmount (final double depth)
    {
        final double level = 1.0 - Math.min (1.0, Math.abs (depth)) * (1.0 - MATCHED_LEVEL);
        final double attenuation = -20.0 * Math.log10 (level);
        return (int) Math.round (Math.signum (depth) * attenuation * 1000.0 / (DB_PER_STEP * (MAXIMUM_VELOCITY - MATCHED_VELOCITY)));
    }


    /**
     * Get the depth for a modulation amount.
     *
     * @param amount The amount in the range of [-1000..1000]
     * @return The depth in the range of [-1..1]
     */
    static double amountToDepth (final int amount)
    {
        final double attenuation = Math.abs (amount) / 1000.0 * DB_PER_STEP * (MAXIMUM_VELOCITY - MATCHED_VELOCITY);
        final double level = Math.pow (10, -attenuation / 20.0);
        return Math.signum (amount) * Math.min (1.0, (1.0 - level) / (1.0 - MATCHED_LEVEL));
    }


    /**
     * Get how much the level is raised at the highest velocity, which plays at the normal level in
     * the model.
     *
     * @param depth The depth of the velocity modulation in the range of [-1..1]
     * @return The change of the level in dB
     */
    static double getLevelOffset (final double depth)
    {
        return depthToAmount (depth) / 1000.0 * DB_PER_STEP * (MAXIMUM_VELOCITY - NEUTRAL_VELOCITY);
    }
}
