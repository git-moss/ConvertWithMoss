// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.emu.emulatorx;

/**
 * Converts the times of the envelope stages of the E-mu Emulator X. A stage does not store its time
 * in seconds but a position in the range of 0..1 on a table of 256 times. The time found there is
 * the time which the stage needs to run across the full range of 0 to 100%. Therefore, the time of
 * a stage depends on its level change, e.g. a decay from 100% to a sustain of 75% takes only a
 * quarter of the time of the table. The first 128 times are the E-mu envelope times up to 163.6
 * seconds, each of the following ones is a semitone ratio longer than the previous one. Taken from
 * the code of Emulator X which displays and sets the times in seconds.
 *
 * Envelopes in the tempo based mode store a rate of 0..127 instead (divided by 127), whose duration
 * is a number of beats, independent of the level change. It doubles every 12 rates: rate 7 is a
 * 1/16 beat, rate 19 a 1/8 beat and rate 127 64 beats.
 *
 * @author Jürgen Moßgraber
 */
public class EmulatorXEnvelopeTime
{
    /** The highest index of the time table. */
    private static final int       MAX_INDEX     = 255;
    /** The index of the last time which is stored in the table, the following are calculated. */
    private static final int       LAST_STORED   = 127;
    /** The ratio between two times above the stored ones: a semitone. */
    private static final double    SEMITONE      = Math.pow (2.0, 1.0 / 12.0);
    /** The stage which always uses the full level change: release 1. */
    private static final int       RELEASE_STAGE = 4;
    /** The highest rate of a tempo based envelope stage. */
    private static final int       MAX_RATE      = 127;
    /** The first rate which follows the octave ratios of a tempo based envelope stage. */
    private static final int       FIRST_RATE    = 7;
    /**
     * The tempo in beats per minute at which tempo based envelopes are converted, which is the
     * default tempo of Emulator X.
     */
    private static final double    TEMPO         = 120.0;

    /** The durations of the tempo based rates 1 to 6 in 1/16 beats. */
    private static final double [] LOW_RATES     =
    {
        2.0 / 3.0,
        0.7,
        0.75,
        0.8,
        5.0 / 6.0,
        0.9
    };

    /**
     * The durations in 1/16 beats of the 12 tempo based rates of one octave, starting with rate 7.
     */
    private static final double [] RATE_RATIOS   =
    {
        1.0,
        25.0 / 24.0,
        1.125,
        1.2,
        1.25,
        4.0 / 3.0,
        1.4,
        1.5,
        1.6,
        5.0 / 3.0,
        1.8,
        1.875
    };

    /** The times in seconds of the first 128 positions of the table. */
    private static final double [] TIMES         =
    {
        0.000,
        0.012,
        0.024,
        0.036,
        0.048,
        0.054,
        0.060,
        0.066,
        0.072,
        0.078,
        0.084,
        0.090,
        0.108,
        0.114,
        0.126,
        0.132,
        0.138,
        0.150,
        0.168,
        0.174,
        0.192,
        0.198,
        0.216,
        0.228,
        0.246,
        0.258,
        0.282,
        0.294,
        0.318,
        0.336,
        0.360,
        0.384,
        0.408,
        0.432,
        0.456,
        0.486,
        0.516,
        0.552,
        0.582,
        0.618,
        0.654,
        0.696,
        0.738,
        0.786,
        0.834,
        0.876,
        0.930,
        0.984,
        1.044,
        1.104,
        1.170,
        1.236,
        1.314,
        1.392,
        1.470,
        1.560,
        1.650,
        1.740,
        1.842,
        1.950,
        2.064,
        2.184,
        2.310,
        2.442,
        2.586,
        2.730,
        2.892,
        3.060,
        3.234,
        3.420,
        3.618,
        3.822,
        4.044,
        4.278,
        4.518,
        4.776,
        5.052,
        5.340,
        5.646,
        5.970,
        6.318,
        6.672,
        7.056,
        7.464,
        7.896,
        8.346,
        8.826,
        9.336,
        9.870,
        10.446,
        11.058,
        11.700,
        12.384,
        13.110,
        13.878,
        14.694,
        15.564,
        16.494,
        17.484,
        18.534,
        19.656,
        20.856,
        22.134,
        23.508,
        24.972,
        26.544,
        28.242,
        30.060,
        32.022,
        34.146,
        36.438,
        38.934,
        41.646,
        44.604,
        47.844,
        51.408,
        55.344,
        59.700,
        64.566,
        70.032,
        76.224,
        83.280,
        91.404,
        100.872,
        112.092,
        125.652,
        142.362,
        163.600
    };


    /**
     * Private constructor because this is a utility class.
     */
    private EmulatorXEnvelopeTime ()
    {
        // Intentionally empty
    }


    /**
     * Convert the stored time of an envelope stage to seconds.
     *
     * @param value The stored time in the range of 0..1
     * @param levelChange The level change of the stage, see {@link #getLevelChange}
     * @return The time of the stage in seconds
     */
    public static double toSeconds (final double value, final double levelChange)
    {
        final double position = Math.clamp (value, 0, 1) * MAX_INDEX;
        final int index = Math.min ((int) position, MAX_INDEX - 1);
        final double low = getTime (index);
        return (low + (position - index) * (getTime (index + 1) - low)) * levelChange;
    }


    /**
     * Convert a time in seconds to the stored time of an envelope stage. The inverse of
     * {@link #toSeconds}.
     *
     * @param seconds The time of the stage in seconds
     * @param levelChange The level change of the stage, see {@link #getLevelChange}
     * @return The stored time in the range of 0..1
     */
    public static double toValue (final double seconds, final double levelChange)
    {
        final double time = seconds / levelChange;
        if (time <= 0)
            return 0;
        for (int index = 0; index < MAX_INDEX; index++)
        {
            final double low = getTime (index);
            final double high = getTime (index + 1);
            if (time <= high)
                return (index + (time - low) / (high - low)) / MAX_INDEX;
        }
        return 1;
    }


    /**
     * Convert the stored time of a stage of a tempo based envelope to seconds at the default tempo
     * of Emulator X. Like Emulator X, the speed is interpolated between two rates.
     *
     * @param value The stored rate in the range of 0..1
     * @return The time of the stage in seconds
     */
    public static double tempoToSeconds (final double value)
    {
        final double position = Math.clamp (value, 0, 1) * MAX_RATE;
        final int rate = Math.min ((int) position, MAX_RATE - 1);
        final double fraction = position - rate;
        final double beats;
        // Rate 0 is instant, so the speed cannot be interpolated towards it
        if (rate == 0)
            beats = fraction * getBeats (1);
        else
            beats = 1.0 / (1.0 / getBeats (rate) + fraction * (1.0 / getBeats (rate + 1) - 1.0 / getBeats (rate)));
        return beats * 60.0 / TEMPO;
    }


    /**
     * Get the level change of an envelope stage, by which the time of the table is scaled. Each
     * stage runs from the level of the previous stage (0 in front of the first one) to its own
     * level. Release 1 and stages without a level change use the full change.
     *
     * @param levels The levels of the 6 stages in the range of -1..1
     * @param stage The index of the stage, 0..5
     * @return The level change in the range of 0..2
     */
    public static double getLevelChange (final double [] levels, final int stage)
    {
        if (stage == RELEASE_STAGE)
            return 1;
        final double change = Math.abs (levels[stage] - (stage == 0 ? 0 : levels[stage - 1]));
        return change == 0 ? 1 : change;
    }


    /**
     * Get the duration of a rate of a tempo based envelope stage.
     *
     * @param rate The rate, 1..127
     * @return The duration in beats
     */
    private static double getBeats (final int rate)
    {
        if (rate < FIRST_RATE)
            return LOW_RATES[rate - 1] / 16.0;
        final int steps = rate - FIRST_RATE;
        return RATE_RATIOS[steps % RATE_RATIOS.length] * Math.pow (2, steps / (double) RATE_RATIOS.length) / 16.0;
    }


    /**
     * Get the time of one position of the table.
     *
     * @param index The index of the position, 0..255
     * @return The time in seconds
     */
    private static double getTime (final int index)
    {
        if (index <= LAST_STORED)
            return TIMES[index];
        return TIMES[LAST_STORED] * Math.pow (SEMITONE, index - (double) LAST_STORED);
    }
}
