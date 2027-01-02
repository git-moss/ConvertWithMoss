// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

/**
 * The laws of the parameters of the Yamaha A-series, measured on the output of the A4000 firmware:
 * <ul>
 * <li>Envelope rates (0..127): every 8 steps halve the time. The attack rises (nearly linearly) to
 * the full level in 19.5 x 2^(-rate / 8) seconds. Decay and release fall linearly in dB, by 60dB in
 * 122.4 x 2^(-rate / 8) seconds.</li>
 * <li>Level and sustain level (0..127): the amplitude is (value / 127)^2.</li>
 * <li>Filter gain (-31..31): changes the amplitude by the factors 1/4 to 4, also if the filter is
 * bypassed.</li>
 * <li>Velocity sensitivity (-127..127): the level falls by sensitivity / 127 x 40 x log10(velocity
 * / 127) dB, i.e. the full sensitivity applies the square of the velocity.</li>
 * <li>Pitch and filter envelope: the pitch or cutoff moves linearly between the levels, a move over
 * 127 levels takes 47.5 x 2^(-rate / 8) seconds for a pitch envelope with a range of 12 semi-tones
 * (the pitch moves with a constant speed, the time scales with the range) and 47.2 x 2^(-rate / 8)
 * seconds for the filter envelope. A pitch level of 127 is the range of the envelope in semi-tones,
 * a filter level is one step of the cutoff. After the attack the device moves on to the decay once
 * it has reached the attack level (it looks every 10ms).</li>
 * <li>Filter cutoff (0..127): 16 steps are about one octave, fewer at the upper end. The device
 * limits the cutoff (including the envelope), with a low resonance the filter does not open
 * completely.</li>
 * <li>Filter resonance (0..31): 8 steps raise the peak by 6dB for each 2 poles of the filter. The
 * setting is the width of the band pass and the band rejection filter: a band pass gets wider, a
 * band rejection narrower with higher values.</li>
 * <li>LFO: the speeds 0-63 run at 0.0844 Hz per step, 64-127 at 0.675 Hz per step above 64. The
 * delay is about 5.15 x 2^((delay - 127) / 18) seconds, followed by a fade-in of the same length
 * (at most 2.4 seconds). A pitch depth step is 4.72 cent (up and down), an amplitude depth step
 * lowers the level by up to 0.734dB, a cutoff depth step lowers the cutoff by up to 0.57
 * steps.</li>
 * <li>Key cross-fade: the sample fades out over the 5 keys next to its key range, velocity
 * cross-fade: over as many velocities as set. The amplitude is (1 - distance / width)^2.</li>
 * <li>The velocity changes the cutoff by sensitivity x (velocity - 64) / 32 steps, a controller by
 * range x value / 32 steps (bipolar: value - 64).</li>
 * <li>The key scaling of the envelope rates adds scaling x (key - 50) / 11.3 to all rates of the
 * amplitude and filter envelope and scaling x (key - 24) / 6 to the ones of the pitch envelope. The
 * velocity adds sensitivity x (velocity - 64) / 32 to the attack rate of the amplitude envelope, /
 * 96 to all rates of the filter and / 80 to the ones of the pitch envelope.</li>
 * <li>Portamento: a rate glides with 2434 x 2^(-rate / 16) semi-tones per second, a time takes 0.06
 * x time seconds for each interval.</li>
 * </ul>
 *
 * @author Jürgen Moßgraber
 */
public final class ASeriesLaws
{
    private static final double    ATTACK_TIME_AT_0      = 19.5;
    private static final double    T60_AT_0              = 122.4;
    private static final double    DB_RANGE              = 60.0;

    /** The time of a move over 127 levels of a pitch envelope with a range of 12 at rate 0. */
    public static final double     PITCH_ENVELOPE_TIME   = 47.5;
    /** The time of a move over 127 levels of the filter envelope at rate 0. */
    public static final double     FILTER_ENVELOPE_TIME  = 47.2;
    /** Cents per step of the fine tuning. */
    public static final double     CENTS_PER_FINE_STEP   = 1.2;
    /** Cents per step of the cutoff (the average of the range). */
    public static final double     CENTS_PER_CUTOFF_STEP = 75.0;
    /** From this corner frequency on, bypassing a low pass is closer to it than any setting. */
    public static final double     OPEN_LOW_PASS         = 16000.0;
    /** Up to this corner frequency, bypassing a high pass is closer to it than any setting. */
    public static final double     OPEN_HIGH_PASS        = 40.0;
    /** Cents per step of the pitch depth of the LFO. */
    public static final double     LFO_PITCH_CENTS       = 4.72;
    /** dB per step of the amplitude depth of the LFO (peak to peak). */
    public static final double     LFO_AMPLITUDE_DB      = 0.734;
    /** Cutoff steps per step of the cutoff depth of the LFO (peak to peak). */
    public static final double     LFO_CUTOFF_STEPS      = 0.57;

    /** The number of keys next to a key range over which the key cross-fade fades out. */
    public static final int        KEY_CROSSFADE         = 5;
    /** The velocity at which the velocity does not change the cutoff. */
    public static final int        CENTER_VELOCITY       = 64;
    /**
     * A sensitivity or controller range of 1 changes the cutoff by one step for each 32 values of
     * the velocity or controller.
     */
    public static final double     CONTROL_PER_STEP      = 32.0;
    /** The key to which the model relates the key tracking of the cutoff. */
    public static final int        CUTOFF_CENTER_KEY     = 60;

    /** The key at which the key scaling does not change the rates of the envelopes. */
    private static final double    RATE_CENTER_KEY       = 50;
    /** The number of keys which change the rates by one step at a key scaling of 1. */
    private static final double    RATE_KEYS_PER_STEP    = 11.3;
    /** Like the ones above but for the pitch envelope. */
    private static final double    PEG_CENTER_KEY        = 24;
    private static final double    PEG_KEYS_PER_STEP     = 6;
    /** The number of velocities which change a rate by one step at a sensitivity of 1. */
    private static final double    AEG_VELOCITIES        = 32;
    /** The velocity sensitivity of the attack rate which is a time velocity tracking of 1. */
    public static final double     AEG_VELOCITY_RANGE    = 32;
    private static final double    FEG_VELOCITIES        = 96;
    private static final double    PEG_VELOCITIES        = 80;

    /** The speed of the portamento in semi-tones per second at the rate 0. */
    private static final double    PORTAMENTO_SPEED      = 2434;
    /** The number of steps of the portamento rate which halve the speed. */
    private static final double    PORTAMENTO_STEPS      = 16;
    /** The number of seconds of one step of the portamento time. */
    private static final double    PORTAMENTO_SECONDS    = 0.06;

    /** The lowest cutoff to convert (about 20Hz), see getMinimumCutoff. */
    private static final int       MINIMUM_CUTOFF        = -24;

    /** The maximum filter gain. */
    public static final int        MAX_FILTER_GAIN       = 31;
    private static final int       MAX_RESONANCE         = 31;

    private static final double    LFO_SLOW_STEP         = 0.0844;
    private static final double    LFO_FAST_STEP         = 0.675;
    private static final double    LFO_DELAY_AT_127      = 5.15;
    private static final double    LFO_MAX_FADE_IN       = 2.4;

    //@formatter:off
    /** The amplitudes of the filter gains -31 to 31 in 1/64. */
    private static final int []    FILTER_GAINS          =
    {
        16, 18, 19, 20, 22, 23, 24, 25, 27, 28, 29, 30, 31, 32, 34, 36, 38, 40, 42, 44, 46, 48, 50, 50, 52, 54, 56, 58, 58, 60, 62,
        64,
        72, 76, 84, 88, 92, 96, 104, 108, 112, 116, 120, 124, 128, 136, 144, 152, 160, 168, 176, 184, 192, 200, 200, 208, 216, 224, 232, 240, 240, 248, 256
    };

    /** The frequencies in Hertz of the low and band pass filters at every 8th cutoff (0-112). */
    private static final double [] LOW_PASS_FREQUENCIES  =
    {
        57, 84, 123, 170, 228, 347, 496, 690, 940, 1450, 2150, 3100, 4500, 8200, 16500
    };

    /** The frequencies in Hertz of the high pass and band rejection filters. */
    private static final double [] HIGH_PASS_FREQUENCIES =
    {
        57, 84, 120, 165, 225, 330, 480, 650, 880, 1330, 1900, 2700, 3600, 6000, 16500
    };

    /**
     * The resonance setting of the filter types 1-7: the value without resonance and the number of
     * steps for 40dB.
     */
    private static final int [] [] RESONANCE_STEPS       =
    {
        { 3, 56 }, { 3, 28 }, { 3, 56 }, { 3, 28 }, { 6, -40 }, { 5, 56 }, { 3, 28 }
    };
    //@formatter:on

    private static final int       CUTOFF_TABLE_STEP     = 8;
    private static final int       OPEN_CUTOFF           = (LOW_PASS_FREQUENCIES.length - 1) * CUTOFF_TABLE_STEP;


    /**
     * Private constructor for utility class.
     */
    private ASeriesLaws ()
    {
        // Intentionally empty
    }


    /**
     * Get the changes of the rates of the amplitude envelope. The velocity only changes the attack.
     *
     * @param scaling The key scaling and the velocity sensitivity
     * @param key The key
     * @param velocity The velocity
     * @return The change of the attack, the decay and the release rate
     */
    public static double [] getAmplitudeRateChanges (final int [] scaling, final double key, final double velocity)
    {
        final double keyChange = scaling[0] * (key - RATE_CENTER_KEY) / RATE_KEYS_PER_STEP;
        return new double []
        {
            keyChange + scaling[1] * (velocity - CENTER_VELOCITY) / AEG_VELOCITIES,
            keyChange,
            keyChange
        };
    }


    /**
     * Get the change of the rates of the filter envelope.
     *
     * @param scaling The key scaling and the velocity sensitivity
     * @param key The key
     * @param velocity The velocity
     * @return The change
     */
    public static double getFilterRateChange (final int [] scaling, final double key, final double velocity)
    {
        return scaling[0] * (key - RATE_CENTER_KEY) / RATE_KEYS_PER_STEP + scaling[1] * (velocity - CENTER_VELOCITY) / FEG_VELOCITIES;
    }


    /**
     * Get the change of the rates of the pitch envelope.
     *
     * @param scaling The key scaling and the velocity sensitivity
     * @param key The key
     * @param velocity The velocity
     * @return The change
     */
    public static double getPitchRateChange (final int [] scaling, final double key, final double velocity)
    {
        return scaling[0] * (key - PEG_CENTER_KEY) / PEG_KEYS_PER_STEP + scaling[1] * (velocity - CENTER_VELOCITY) / PEG_VELOCITIES;
    }


    /**
     * Change a rate.
     *
     * @param rate The rate 0..127
     * @param change The change
     * @return The rate limited to 0..127
     */
    public static int changeRate (final int rate, final double change)
    {
        return Math.clamp (Math.round (rate + change), 0, 127);
    }


    /**
     * Convert a portamento rate to the time which it takes to glide by one octave.
     *
     * @param rate The rate 1..127
     * @return The time in seconds
     */
    public static double portamentoRateToTime (final int rate)
    {
        return 12.0 / PORTAMENTO_SPEED * Math.pow (2, rate / PORTAMENTO_STEPS);
    }


    /**
     * Convert the time which it takes to glide by one octave to a portamento rate.
     *
     * @param time The time in seconds
     * @return The rate, larger than 127 if the glide is too slow to be written as a rate
     */
    public static long timeToPortamentoRate (final double time)
    {
        return Math.max (1, Math.round (PORTAMENTO_STEPS * Math.log (time * PORTAMENTO_SPEED / 12.0) / Math.log (2)));
    }


    /**
     * Convert a portamento time parameter to the time of a glide, which does not depend on the
     * interval.
     *
     * @param value The value 1..127
     * @return The time in seconds
     */
    public static double portamentoValueToTime (final int value)
    {
        return value * PORTAMENTO_SECONDS;
    }


    /**
     * Convert the time of a glide to the portamento time parameter.
     *
     * @param time The time in seconds
     * @return The value 1..127
     */
    public static int timeToPortamentoValue (final double time)
    {
        return Math.clamp (Math.round (time / PORTAMENTO_SECONDS), 1, 127);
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
        return Math.clamp (Math.round (Math.sqrt (Math.clamp (amplitude, 0, 1)) * 127.0), 0, 127);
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
        return Math.clamp (Math.round (127.0 * Math.pow (10, Math.min (dB, 0) / 40.0)), 0, 127);
    }


    /**
     * Get the value of a level or filter scaling at a key.
     *
     * @param scaling The 2 breakpoints (MIDI notes) and the 2 values
     * @param key The MIDI note
     * @return The value: the first one up to the first breakpoint, the second one from the second
     *         breakpoint on and a linear change in between
     */
    public static int scalingToValue (final int [] scaling, final int key)
    {
        if (key <= scaling[0])
            return scaling[2];
        if (key >= scaling[1])
            return scaling[3];
        return scaling[2] + (int) Math.round ((double) (scaling[3] - scaling[2]) * (key - scaling[0]) / (scaling[1] - scaling[0]));
    }


    /**
     * Convert a filter gain to a gain in dB.
     *
     * @param filterGain The filter gain -31..31
     * @return The gain in dB
     */
    public static double filterGainToDb (final int filterGain)
    {
        final int index = Math.clamp (filterGain, -MAX_FILTER_GAIN, MAX_FILTER_GAIN) + MAX_FILTER_GAIN;
        return 20.0 * Math.log10 (FILTER_GAINS[index] / 64.0);
    }


    /**
     * Get the smallest filter gain which raises the level by at least the given gain. The level,
     * which has the finer resolution, can then be lowered by the difference.
     *
     * @param dB The gain in dB
     * @return The filter gain 0..31
     */
    public static int dbToFilterGain (final double dB)
    {
        int filterGain = 0;
        while (filterGain < MAX_FILTER_GAIN && filterGainToDb (filterGain) < dB)
            filterGain++;
        return filterGain;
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
     * Get the lowest cutoff to convert. The sum of the cutoff and its modulations can be negative.
     * The high-pass and band rejection filters do not change the sound anymore if it is 0 or less,
     * which needs a lower frequency than the one of the cutoff 0. The other filters would get
     * silent, they are kept at the cutoff 0.
     *
     * @param filterType The filter type, one of the ASeriesSample.FILTER_* constants
     * @return The cutoff
     */
    public static int getMinimumCutoff (final int filterType)
    {
        return switch (filterType)
        {
            case ASeriesSample.FILTER_HIGH_PASS_12, ASeriesSample.FILTER_HIGH_PASS_24, ASeriesSample.FILTER_BAND_REJECTION -> MINIMUM_CUTOFF;
            default -> 0;
        };
    }


    /**
     * Convert a cutoff value to the corner or center frequency.
     *
     * @param filterType The filter type, one of the ASeriesSample.FILTER_* constants
     * @param cutoff The cutoff, may be outside of the range of the device, e.g. with an envelope
     * @return The frequency in Hertz
     */
    public static double cutoffToFrequency (final int filterType, final int cutoff)
    {
        final double [] frequencies = getFrequencies (filterType);
        if (cutoff < 0)
            return frequencies[0] * centsToFactor (cutoff * CENTS_PER_CUTOFF_STEP);
        if (cutoff >= OPEN_CUTOFF)
            return frequencies[frequencies.length - 1] * centsToFactor ((cutoff - OPEN_CUTOFF) * CENTS_PER_CUTOFF_STEP);
        final int index = cutoff / CUTOFF_TABLE_STEP;
        final double position = (double) (cutoff % CUTOFF_TABLE_STEP) / CUTOFF_TABLE_STEP;
        return frequencies[index] * Math.pow (frequencies[index + 1] / frequencies[index], position);
    }


    /**
     * Convert a corner or center frequency to the cutoff value.
     *
     * @param filterType The filter type, one of the ASeriesSample.FILTER_* constants
     * @param frequency The frequency in Hertz
     * @return The cutoff, not limited to the range of the device (0..127)
     */
    public static int frequencyToCutoff (final int filterType, final double frequency)
    {
        final double [] frequencies = getFrequencies (filterType);
        final int last = frequencies.length - 1;
        final double value;
        if (frequency <= frequencies[0])
            value = factorToCents (Math.max (frequency, 1) / frequencies[0]) / CENTS_PER_CUTOFF_STEP;
        else if (frequency >= frequencies[last])
            value = OPEN_CUTOFF + factorToCents (frequency / frequencies[last]) / CENTS_PER_CUTOFF_STEP;
        else
        {
            int index = 0;
            while (frequency >= frequencies[index + 1])
                index++;
            value = CUTOFF_TABLE_STEP * (index + factorToCents (frequency / frequencies[index]) / factorToCents (frequencies[index + 1] / frequencies[index]));
        }
        return (int) Math.round (value);
    }


    /**
     * Get the table with the frequencies of a filter type at every 8th cutoff.
     *
     * @param filterType The filter type, one of the ASeriesSample.FILTER_* constants
     * @return The frequencies in Hertz
     */
    private static double [] getFrequencies (final int filterType)
    {
        return switch (filterType)
        {
            case ASeriesSample.FILTER_HIGH_PASS_12, ASeriesSample.FILTER_HIGH_PASS_24, ASeriesSample.FILTER_BAND_REJECTION -> HIGH_PASS_FREQUENCIES;
            default -> LOW_PASS_FREQUENCIES;
        };
    }


    /**
     * Get the highest cutoff which the device plays. It depends on the filter type and on the
     * resonance.
     *
     * @param filterType The filter type, one of the ASeriesSample.FILTER_* constants
     * @param resonance The resonance 0..31
     * @return The cutoff, 112 stands for a filter which opens completely
     */
    public static int getMaximumCutoff (final int filterType, final int resonance)
    {
        final int limit = switch (filterType)
        {
            case ASeriesSample.FILTER_LOW_PASS_12, ASeriesSample.FILTER_HIGH_PASS_12 -> resonance < 2 ? 102 + resonance : 100 + 3 * resonance;
            case ASeriesSample.FILTER_BAND_PASS -> OPEN_CUTOFF;
            default -> 108 + 2 * resonance;
        };
        return Math.min (limit, OPEN_CUTOFF);
    }


    /**
     * Convert a resonance to the resonance (or width) setting of a filter type.
     *
     * @param filterType The filter type 1-7
     * @param resonance The resonance 0..1, 1 represents 40dB
     * @return The setting 0..31
     */
    public static int resonanceToSetting (final int filterType, final double resonance)
    {
        final int [] steps = RESONANCE_STEPS[filterType - 1];
        return Math.clamp (Math.round (steps[0] + steps[1] * resonance), 0, MAX_RESONANCE);
    }


    /**
     * Convert the resonance (or width) setting of a filter type to the resonance.
     *
     * @param filterType The filter type 1-7
     * @param setting The setting 0..31
     * @return The resonance 0..1, 1 represents 40dB
     */
    public static double settingToResonance (final int filterType, final int setting)
    {
        final int [] steps = RESONANCE_STEPS[filterType - 1];
        return Math.clamp ((setting - steps[0]) / (double) steps[1], 0, 1);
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
            return Math.clamp (Math.round (rate / LFO_SLOW_STEP), 1, 63);
        return Math.clamp (64 + Math.round (rate / LFO_FAST_STEP), 72, 127);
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
        return Math.clamp (Math.round (127 + 18 * Math.log (seconds / LFO_DELAY_AT_127) / Math.log (2)), 1, 127);
    }


    /**
     * Convert a frequency ratio to cents.
     *
     * @param factor The ratio
     * @return The cents
     */
    public static double factorToCents (final double factor)
    {
        return 1200.0 * Math.log (factor) / Math.log (2);
    }


    /**
     * Convert cents to a frequency ratio.
     *
     * @param cents The cents
     * @return The ratio
     */
    public static double centsToFactor (final double cents)
    {
        return Math.pow (2, cents / 1200.0);
    }


    /**
     * Convert a time to the rate of an envelope. Every 8 steps of the rate halve the time.
     *
     * @param seconds The time in seconds
     * @param timeAt0 The time in seconds at the rate 0
     * @return The rate 0..127
     */
    private static int timeToRate (final double seconds, final double timeAt0)
    {
        if (seconds <= 0)
            return 127;
        return Math.clamp (Math.round (-8.0 * Math.log (seconds / timeAt0) / Math.log (2)), 0, 127);
    }


    /**
     * Get the drop of the level from the maximum to the sustain level.
     *
     * @param sustainLevel The sustain level as an amplitude (0..1)
     * @return The drop in dB (positive), at most 60dB
     */
    private static double getDrop (final double sustainLevel)
    {
        if (sustainLevel <= 0.001)
            return DB_RANGE;
        return Math.min (DB_RANGE, -20.0 * Math.log10 (Math.min (sustainLevel, 1)));
    }
}
