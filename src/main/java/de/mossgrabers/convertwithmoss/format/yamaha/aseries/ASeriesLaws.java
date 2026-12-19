// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

/**
 * The laws of the parameters of the Yamaha A-series, measured on the output of the A4000 firmware:
 * <ul>
 * <li>Envelope rates (0..127): every 8 steps halve the time. The attack rises (nearly linearly) to
 * the full level in 19.5 x 2^(-rate / 8) seconds. Decay and release fall linearly in dB, by 60dB in
 * 122.4 x 2^(-rate / 8) seconds.</li>
 * <li>Level and sustain level (0..127): the amplitude is (value / 127)^2.</li>
 * <li>Velocity sensitivity (-127..127): the level falls by sensitivity / 127 x 40 x log10(velocity
 * / 127) dB, i.e. the full sensitivity applies the square of the velocity.</li>
 * </ul>
 *
 * @author Jürgen Moßgraber
 */
public final class ASeriesLaws
{
    private static final double ATTACK_TIME_AT_0 = 19.5;
    private static final double T60_AT_0         = 122.4;
    private static final double DB_RANGE         = 60.0;


    /**
     * Private constructor for utility class.
     */
    private ASeriesLaws ()
    {
        // Intentionally empty
    }


    /**
     * Convert an attack rate to the attack time.
     *
     * @param rate The rate 0..127
     * @return The time in seconds
     */
    public static double attackRateToTime (final int rate)
    {
        return ATTACK_TIME_AT_0 * Math.pow (2, -rate / 8.0);
    }


    /**
     * Convert an attack time to the attack rate.
     *
     * @param seconds The time in seconds
     * @return The rate 0..127
     */
    public static int attackTimeToRate (final double seconds)
    {
        return timeToRate (seconds, ATTACK_TIME_AT_0);
    }


    /**
     * Convert a decay or release rate to the time in which the level falls by 60dB.
     *
     * @param rate The rate 0..127
     * @return The time in seconds
     */
    public static double decayRateToTime (final int rate)
    {
        return T60_AT_0 * Math.pow (2, -rate / 8.0);
    }


    /**
     * Convert the time in which the level falls by 60dB to a decay or release rate.
     *
     * @param seconds The time in seconds
     * @return The rate 0..127
     */
    public static int decayTimeToRate (final double seconds)
    {
        return timeToRate (seconds, T60_AT_0);
    }


    /**
     * Get the time which the decay needs to fall from the full level to the sustain level.
     *
     * @param rate The decay rate 0..127
     * @param sustainLevel The sustain level (amplitude 0..1)
     * @return The time in seconds
     */
    public static double decayRateToDecayTime (final int rate, final double sustainLevel)
    {
        return decayRateToTime (rate) * getDrop (sustainLevel) / DB_RANGE;
    }


    /**
     * Get the decay rate which falls from the full level to the sustain level in the given time.
     *
     * @param seconds The time in seconds
     * @param sustainLevel The sustain level (amplitude 0..1)
     * @return The rate 0..127
     */
    public static int decayTimeToDecayRate (final double seconds, final double sustainLevel)
    {
        final double drop = getDrop (sustainLevel);
        if (drop <= 0)
            return 127;
        return decayTimeToRate (seconds * DB_RANGE / drop);
    }


    /**
     * Convert a level or sustain level to an amplitude.
     *
     * @param level The level 0..127
     * @return The amplitude 0..1
     */
    public static double levelToAmplitude (final int level)
    {
        final double value = Math.clamp (level, 0, 127) / 127.0;
        return value * value;
    }


    /**
     * Convert an amplitude to a level or sustain level.
     *
     * @param amplitude The amplitude 0..1
     * @return The level 0..127
     */
    public static int amplitudeToLevel (final double amplitude)
    {
        return (int) Math.clamp (Math.round (Math.sqrt (Math.clamp (amplitude, 0, 1)) * 127.0), 0, 127);
    }


    /**
     * Convert a level to a gain.
     *
     * @param level The level 0..127
     * @return The gain in dB
     */
    public static double levelToDb (final int level)
    {
        if (level <= 0)
            return -96;
        return 40.0 * Math.log10 (Math.min (level, 127) / 127.0);
    }


    /**
     * Convert a gain to a level.
     *
     * @param dB The gain in dB, 0dB is the maximum
     * @return The level 0..127
     */
    public static int dbToLevel (final double dB)
    {
        return (int) Math.clamp (Math.round (127.0 * Math.pow (10, Math.min (dB, 0) / 40.0)), 0, 127);
    }


    private static int timeToRate (final double seconds, final double timeAt0)
    {
        if (seconds <= 0)
            return 127;
        return (int) Math.clamp (Math.round (-8.0 * Math.log (seconds / timeAt0) / Math.log (2)), 0, 127);
    }


    private static double getDrop (final double sustainLevel)
    {
        if (sustainLevel <= 0.001)
            return DB_RANGE;
        return Math.min (DB_RANGE, -20.0 * Math.log10 (Math.min (sustainLevel, 1)));
    }
}
