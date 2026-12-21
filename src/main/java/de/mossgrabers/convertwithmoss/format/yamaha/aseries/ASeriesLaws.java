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
 * <li>Pitch and filter envelope: the pitch or cutoff moves linearly between the levels, a move over
 * 127 levels takes 47.5 x 2^(-rate / 8) seconds for a pitch envelope with a range of 12 semi-tones
 * (the pitch moves with a constant speed, the time scales with the range) and 47.2 x 2^(-rate / 8)
 * seconds for the filter envelope. A pitch level of 127 is the range of the envelope in semi-tones,
 * a filter level is one step of the cutoff; the cutoff with the filter envelope goes no higher than
 * 102. After the attack the device moves on to the decay once it has reached the attack level (it
 * looks every 10ms).</li>
 * <li>Filter cutoff: 16 steps are one octave. The corner frequency at the cutoff 64 depends on the
 * filter type.</li>
 * <li>LFO: the speeds 0-63 run at 0.0844 Hz per step, 64-127 at 0.675 Hz per step above 64. The
 * delay is about 5.15 x 2^((delay - 127) / 18) seconds, followed by a fade-in of the same length (at
 * most 2.4 seconds). A pitch depth step is 4.72 cent (up and down), an amplitude depth step lowers
 * the level by up to 0.734dB, a cutoff depth step lowers the cutoff by up to 0.57 steps.</li>
 * </ul>
 *
 * @author Jürgen Moßgraber
 */
public final class ASeriesLaws
{
    private static final double ATTACK_TIME_AT_0 = 19.5;
    private static final double T60_AT_0         = 122.4;
    private static final double DB_RANGE         = 60.0;

    /** The time of a move over 127 levels of a pitch envelope with a range of 12 at rate 0. */
    public static final double PITCH_ENVELOPE_TIME  = 47.5;
    /** The time of a move over 127 levels of the filter envelope at rate 0. */
    public static final double FILTER_ENVELOPE_TIME = 47.2;
    /** Cents per step of the cutoff and of a filter envelope level. */
    public static final double CENTS_PER_CUTOFF_STEP = 75.0;
    /** Cents per step of the pitch depth of the LFO. */
    public static final double LFO_PITCH_CENTS      = 4.72;
    /** dB per step of the amplitude depth of the LFO (peak to peak). */
    public static final double LFO_AMPLITUDE_DB     = 0.734;
    /** Cutoff steps per step of the cutoff depth of the LFO (peak to peak). */
    public static final double LFO_CUTOFF_STEPS     = 0.57;

    private static final double LFO_SLOW_STEP       = 0.0844;
    private static final double LFO_FAST_STEP       = 0.675;
    private static final double LFO_DELAY_AT_127    = 5.15;
    private static final double LFO_MAX_FADE_IN     = 2.4;

    /** The corner frequency at the cutoff 64 for the filter types 0-7. */
    private static final double [] CUTOFF_AT_64     =
    {
        820,
        820,
        620,
        525,
        1050,
        950,
        620,
        620
    };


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



    /**
     * Get the time of an envelope stage which moves between 2 levels.
     *
     * @param rate The rate 0..127
     * @param distance The number of levels to move
     * @param timeAt0 The time for 127 levels at rate 0
     * @return The time in seconds
     */
    public static double envelopeRateToTime (final int rate, final int distance, final double timeAt0)
    {
        return timeAt0 * Math.pow (2, -rate / 8.0) * Math.abs (distance) / 127.0;
    }


    /**
     * Get the rate of an envelope stage which moves between 2 levels in the given time.
     *
     * @param seconds The time in seconds
     * @param distance The number of levels to move
     * @param timeAt0 The time for 127 levels at rate 0
     * @return The rate 0..127
     */
    public static int envelopeTimeToRate (final double seconds, final int distance, final double timeAt0)
    {
        if (distance == 0)
            return 127;
        return timeToRate (seconds * 127.0 / Math.abs (distance), timeAt0);
    }


    /**
     * Convert a cutoff value to the corner frequency.
     *
     * @param cutoff The cutoff 0..127
     * @param filterType The filter type
     * @return The frequency in Hertz
     */
    public static double cutoffToFrequency (final int cutoff, final int filterType)
    {
        return CUTOFF_AT_64[Math.clamp (filterType, 0, CUTOFF_AT_64.length - 1)] * Math.pow (2, (cutoff - 64) / 16.0);
    }


    /**
     * Convert a corner frequency to the cutoff value.
     *
     * @param frequency The frequency in Hertz
     * @param filterType The filter type
     * @return The cutoff 0..127
     */
    public static int frequencyToCutoff (final double frequency, final int filterType)
    {
        if (frequency <= 0)
            return 0;
        final double base = CUTOFF_AT_64[Math.clamp (filterType, 0, CUTOFF_AT_64.length - 1)];
        return (int) Math.clamp (Math.round (64 + 16 * Math.log (frequency / base) / Math.log (2)), 0, 127);
    }


    /**
     * Convert the LFO speed to the rate.
     *
     * @param speed The speed 0..127
     * @return The rate in Hertz
     */
    public static double lfoSpeedToRate (final int speed)
    {
        return speed < 64 ? speed * LFO_SLOW_STEP : (speed - 64) * LFO_FAST_STEP;
    }


    /**
     * Convert a rate to the LFO speed.
     *
     * @param rate The rate in Hertz
     * @return The speed 1..127
     */
    public static int lfoRateToSpeed (final double rate)
    {
        if (rate < 63.5 * LFO_SLOW_STEP)
            return (int) Math.clamp (Math.round (rate / LFO_SLOW_STEP), 1, 63);
        return (int) Math.clamp (64 + Math.round (rate / LFO_FAST_STEP), 72, 127);
    }


    /**
     * Convert the LFO delay to the time.
     *
     * @param delay The delay 0..127
     * @return The time in seconds
     */
    public static double lfoDelayToTime (final int delay)
    {
        return delay == 0 ? 0 : LFO_DELAY_AT_127 * Math.pow (2, (delay - 127) / 18.0);
    }


    /**
     * Get the fade-in which follows the LFO delay.
     *
     * @param delay The delay 0..127
     * @return The time in seconds
     */
    public static double lfoDelayToFadeIn (final int delay)
    {
        return Math.min (lfoDelayToTime (delay), LFO_MAX_FADE_IN);
    }


    /**
     * Convert a time to the LFO delay.
     *
     * @param seconds The time in seconds
     * @return The delay 0..127
     */
    public static int lfoTimeToDelay (final double seconds)
    {
        if (seconds <= 0.01)
            return 0;
        return (int) Math.clamp (Math.round (127 + 18 * Math.log (seconds / LFO_DELAY_AT_127) / Math.log (2)), 1, 127);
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
