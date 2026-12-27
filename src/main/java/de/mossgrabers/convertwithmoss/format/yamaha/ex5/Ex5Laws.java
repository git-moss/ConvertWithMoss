// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.util.function.IntToDoubleFunction;


/**
 * The laws of the parameters of the Yamaha EX5, EX5R and EX7. They were read from the firmware of
 * the EX5R, see the design document YAMAHA_EX5_FORMAT.md:
 * <ul>
 * <li>All attenuations have steps of 6.02 / 16 dB.</li>
 * <li>Envelope times (0..127): the times of the decays and of all stages of the filter and pitch
 * envelope grow by 9.53% with each step, 64 are 0.617 seconds. They do not depend on the distance
 * of the levels. The attack and the release of the amplitude envelope have their own tables.</li>
 * <li>Volume (0..127): the amplitude is (value / 127)^2.</li>
 * <li>Cutoff (0..255): about 51 steps are one octave. The maximum depends on the resonance.</li>
 * </ul>
 *
 * @author Jürgen Moßgraber
 */
public final class Ex5Laws
{
    /** The sample rate of all samples. */
    public static final int        SAMPLE_RATE             = 44100;
    /** One step of an attenuation in dB. */
    public static final double     DB_PER_STEP             = 20.0 * Math.log10 (2) / 16.0;
    /** The attenuation of silence. */
    public static final int        MAX_ATTENUATION         = 255;
    /** The range of an envelope in dB, a release falls by this value in its time. */
    public static final double     DB_RANGE                = 60.0;
    /** The key to which all key scalings are relative. */
    public static final int        CENTER_KEY              = 60;
    /** The value of the bipolar settings which has no effect. */
    public static final int        CENTER                  = 64;
    /** The value of the velocity sensitivities and time scalings which has no effect. */
    public static final int        CENTER_SENSITIVITY      = 7;
    /** The factor of the envelope times for one step of the value. */
    public static final double     TIME_FACTOR             = 1.0953;
    /** The change of the cutoff (peak to peak) by one step of the depth of the LFO in cents. */
    public static final double     LFO_CUTOFF_CENTS        = 43.0;
    /** The change of the level (peak to peak) by one step of the depth of the LFO in dB. */
    public static final double     LFO_AMPLITUDE_DB        = 0.752;
    /** The number of cents of one level of the pitch envelope with a depth of 64. */
    public static final double     PITCH_LEVEL_CENTS       = 18.75;
    /** The attenuation of the square of the velocity at the velocity 64. */
    public static final double     VELOCITY_CURVE          = Math.pow (64.0 / 127.0, 2);

    /** The times of the attack for each 8th value in seconds (from silence to the full level). */
    private static final double [] ATTACK_TIMES            =
    {
        0.0029,
        0.0030,
        0.0031,
        0.0036,
        0.0048,
        0.0075,
        0.014,
        0.033,
        0.074,
        0.157,
        0.324,
        0.656,
        1.32,
        2.65,
        5.32,
        10.6,
        21.2
    };

    /** The times in which release 2 falls by 60dB for each 8th value in seconds. */
    private static final double [] RELEASE_TIMES           =
    {
        0.0018,
        0.0045,
        0.011,
        0.029,
        0.069,
        0.206,
        0.371,
        0.617,
        1.06,
        1.65,
        2.47,
        3.70,
        4.94,
        6.58,
        8.46,
        10.8,
        13.5
    };

    /** The highest filter coefficient (cutoff incl. all modulations) for each resonance. */
    private static final int []    MAX_COEFFICIENTS        =
    {
        1840,
        1855,
        1872,
        1896,
        1920,
        1929,
        1935,
        1941,
        1946,
        1952,
        1959,
        1966,
        1972,
        1976,
        1980,
        1984,
        1985,
        1991,
        1993,
        1999,
        2000,
        2002,
        2004,
        2005,
        2008,
        2010,
        2011,
        2014,
        2016,
        2017,
        2017,
        2017
    };

    /** The number of filter coefficients of one octave. */
    private static final double    COEFFICIENTS_PER_OCTAVE = 256.0;
    /** The highest filter coefficient if the resonance is off. */
    private static final int       MAX_COEFFICIENT_FLAT    = 1920;
    private static final int       MIN_COEFFICIENT         = 0;
    private static final int       COEFFICIENT_AT_0        = 0x305;
    private static final int       COEFFICIENTS_PER_STEP   = 5;

    /** The frequency of the LFO 1 is a multiple of this one. */
    private static final double    LFO_FREQUENCY           = 44100.0 / 0x3FC00;
    /** Detuning by one step changes the frequency by about this value in Hertz. */
    private static final double    DETUNE_FREQUENCY        = 0.2;


    /**
     * Constructor.
     */
    private Ex5Laws ()
    {
        // Intentionally empty
    }


    /**
     * Convert a time value of the decays of the amplitude envelope or of any stage of the filter
     * and pitch envelope.
     *
     * @param value The value 0..127
     * @return The time in seconds
     */
    public static double valueToTime (final double value)
    {
        return Math.max (0.0029, 0.6168 * Math.pow (TIME_FACTOR, value - 64.0));
    }


    /**
     * Convert the attack time of the amplitude envelope.
     *
     * @param value The value 0..127
     * @return The time in seconds
     */
    public static double attackToTime (final double value)
    {
        return interpolate (ATTACK_TIMES, value);
    }


    /**
     * Convert the time of release 2 of the amplitude envelope.
     *
     * @param value The value 0..127
     * @return The time in which the level falls by 60dB in seconds
     */
    public static double releaseToTime (final double value)
    {
        return interpolate (RELEASE_TIMES, value);
    }


    /**
     * Apply the key scaling and the velocity sensitivity to a time value of an envelope.
     *
     * @param value The value 0..127
     * @param keyScaling The key scaling 0..14
     * @param key The played key
     * @param velocitySensitivity The velocity sensitivity 0..14
     * @param velocity The velocity
     * @return The value 0..127
     */
    public static double scaleTime (final int value, final int keyScaling, final double key, final int velocitySensitivity, final double velocity)
    {
        final int sensitivity = velocitySensitivity - CENTER_SENSITIVITY;
        final double velocityChange = sensitivity >= 0 ? sensitivity * velocity / 16.0 : -sensitivity * (128.0 - velocity) / 16.0;
        return Math.clamp (value - (keyScaling - CENTER_SENSITIVITY) * (key - CENTER_KEY) / 8.0 - velocityChange, 0.0, 127.0);
    }


    /**
     * Convert a volume.
     *
     * @param volume The volume 0..127
     * @return The gain in dB
     */
    public static double volumeToDb (final double volume)
    {
        return volume < 1 ? -MAX_ATTENUATION * DB_PER_STEP : 40.0 * Math.log10 (Math.min (volume, 127.0) / 127.0);
    }


    /**
     * Convert an attenuation to an amplitude.
     *
     * @param dB The attenuation in dB (positive)
     * @return The amplitude 0..1, 0 if it is lower than -60dB
     */
    public static double attenuationToAmplitude (final double dB)
    {
        return dB >= DB_RANGE ? 0 : Math.pow (10, -dB / 20.0);
    }


    /**
     * Get the attenuation by the velocity.
     *
     * @param sensitivity The sensitivity 0..127, 64 has no effect
     * @param velocity The velocity
     * @return The attenuation in dB (positive)
     */
    public static double velocityToAttenuation (final int sensitivity, final double velocity)
    {
        final int value = sensitivity - CENTER;
        if (value == 0)
            return 0;
        final double steps = value > 0 ? (127.0 - velocity) * (value + 1) / 51.2 : velocity * -value / 51.2;
        return steps * DB_PER_STEP;
    }


    /**
     * Get the coefficient of the filter from the cutoff. 256 of them are one octave.
     *
     * @param cutoff The cutoff 0..255
     * @return The coefficient
     */
    public static double cutoffToCoefficient (final double cutoff)
    {
        return COEFFICIENT_AT_0 + COEFFICIENTS_PER_STEP * cutoff;
    }


    /**
     * Limit a filter coefficient to the range which the device plays.
     *
     * @param coefficient The coefficient
     * @param resonance The resonance 0..31, -1 if it is off
     * @return The limited coefficient
     */
    public static double limitCoefficient (final double coefficient, final int resonance)
    {
        return Math.clamp (coefficient, MIN_COEFFICIENT, getMaximumCoefficient (resonance));
    }


    /**
     * Get the highest filter coefficient which the device plays.
     *
     * @param resonance The resonance 0..31, -1 if it is off
     * @return The coefficient
     */
    public static int getMaximumCoefficient (final int resonance)
    {
        return resonance < 0 ? MAX_COEFFICIENT_FLAT : MAX_COEFFICIENTS[resonance];
    }


    /**
     * Get the frequency of the resonance of a filter.
     *
     * @param coefficient The coefficient
     * @return The frequency in Hertz
     */
    public static double coefficientToFrequency (final double coefficient)
    {
        return SAMPLE_RATE / Math.PI * Math.asin (coefficientToFactor (coefficient) / 2.0);
    }


    /**
     * Convert a change of the filter coefficient to cents.
     *
     * @param change The change
     * @return The cents
     */
    public static double coefficientsToCents (final double change)
    {
        return change * 1200.0 / COEFFICIENTS_PER_OCTAVE;
    }


    /**
     * Get the cutoff frequency of a low-pass filter. The corner (-3dB) of a filter without a peak
     * is higher than the frequency of the coefficient. Since it does not reach silence at half of
     * the sample rate, the difference grows if the filter is nearly open. With a higher resonance
     * it is the frequency of the peak.
     *
     * @param coefficient The coefficient
     * @param poles The number of poles of the filter
     * @param quality The quality of the filter, see getQuality
     * @return The frequency in Hertz
     */
    public static double getLowPassFrequency (final double coefficient, final int poles, final double quality)
    {
        final double peakFrequency = coefficientToFrequency (coefficient);
        if (poles < 2 || quality >= 2)
            return peakFrequency;

        final double factor = coefficientToFactor (coefficient);
        double low = peakFrequency / 4.0;
        double high = SAMPLE_RATE / 2.0;
        for (int i = 0; i < 30; i++)
        {
            final double frequency = (low + high) / 2.0;
            // The state variable filter of the chip:
            // H = k^2 / (1 + (k^2 + k / Q - 2) / z + (1 - k / Q) / z^2) with z = e^(jw)
            final double angle = 2.0 * Math.PI * frequency / SAMPLE_RATE;
            final double square = factor * factor;
            final double damping = factor / Math.min (quality, 1.0);
            final double real = square + (damping - 2.0) * (1.0 - Math.cos (angle));
            final double imaginary = damping * Math.sin (angle);
            final double dB = 20.0 * Math.log10 (square / Math.hypot (real, imaginary));
            if (dB * poles / 2.0 > -3.0)
                low = frequency;
            else
                high = frequency;
        }
        return quality <= 1 ? low : low * Math.pow (peakFrequency / low, quality - 1.0);
    }


    /**
     * Convert the resonance.
     *
     * @param resonance The resonance 0..31, -1 if it is off
     * @return The height of the peak in the range of [0..1] where 1 represents 40dB
     */
    public static double resonanceToLevel (final int resonance)
    {
        return Math.clamp (20.0 * Math.log10 (getQuality (resonance)) / 40.0, 0.0, 1.0);
    }


    /**
     * Get the quality of the filter.
     *
     * @param resonance The resonance 0..31, -1 if it is off
     * @return The quality
     */
    public static double getQuality (final int resonance)
    {
        if (resonance < 0)
            return 1;
        return registerToQuality (resonance + 4);
    }


    /**
     * Get the quality of the filter from the value of the register of the chip.
     *
     * @param value The value 0..35
     * @return The quality
     */
    public static double registerToQuality (final int value)
    {
        return 128.0 / ((16 - (value & 7)) << (4 - (value >> 3)));
    }


    /**
     * Get the value of a scaling with 4 break points for a key. The offsets are interpolated
     * between the break points.
     *
     * @param breakPoints The keys of the break points
     * @param offsets The offsets of the break points
     * @param key The key
     * @return The offset
     */
    public static double interpolateBreakPoints (final int [] breakPoints, final int [] offsets, final double key)
    {
        if (key <= breakPoints[0])
            return offsets[0];
        for (int i = 1; i < breakPoints.length; i++)
            if (key <= breakPoints[i])
            {
                final int distance = breakPoints[i] - breakPoints[i - 1];
                return distance <= 0 ? offsets[i] : offsets[i - 1] + (offsets[i] - offsets[i - 1]) * (key - breakPoints[i - 1]) / distance;
            }
        return offsets[offsets.length - 1];
    }


    /**
     * Convert the speed of LFO 1.
     *
     * @param speed The speed 0..63
     * @return The rate in Hertz
     */
    public static double lfoSpeedToRate (final int speed)
    {
        // From 32 on the speed has a larger step size
        return LFO_FREQUENCY * (speed < 32 ? speed : 8 * (Math.min (speed, 59) - 28));
    }


    /**
     * Convert the pitch depth of LFO 1.
     *
     * @param depth The depth 0..255
     * @return The maximum change of the pitch in cents (up and down)
     */
    public static double lfoDepthToCents (final int depth)
    {
        return depth < 128 ? 1.17 * depth : Math.min (9.375 * (depth - 112), 1191.0);
    }


    /**
     * Convert the detuning of an element. It is a constant beat frequency, therefore its interval
     * depends on the played key.
     *
     * @param detune The detuning, 0 is no detuning
     * @param key The key
     * @return The change of the pitch in cents
     */
    public static double detuneToCents (final int detune, final double key)
    {
        final double frequency = 440.0 * Math.pow (2, (key - 69.0) / 12.0);
        return 1200.0 * Math.log (Math.max (0.5, 1.0 + DETUNE_FREQUENCY * detune / frequency)) / Math.log (2);
    }


    /**
     * Get the time value of the decays of the amplitude envelope or of any stage of the filter and
     * pitch envelope for a time.
     *
     * @param time The time in seconds
     * @return The value 0..127
     */
    public static int timeToValue (final double time)
    {
        return findValue (Ex5Laws::valueToTime, time, 127);
    }


    /**
     * Get the value of the attack of the amplitude envelope for a time.
     *
     * @param time The time in seconds
     * @return The value 0..127
     */
    public static int timeToAttack (final double time)
    {
        return findValue (Ex5Laws::attackToTime, time, 127);
    }


    /**
     * Get the value of release 2 of the amplitude envelope for a time.
     *
     * @param time The time in which the level falls by 60dB in seconds
     * @return The value 0..127
     */
    public static int timeToRelease (final double time)
    {
        return findValue (Ex5Laws::releaseToTime, time, 127);
    }


    /**
     * Get the volume for a gain.
     *
     * @param dB The gain in dB, not larger than 0
     * @return The volume 0..127
     */
    public static double dbToVolume (final double dB)
    {
        return 127.0 * Math.pow (10, Math.min (dB, 0) / 40.0);
    }


    /**
     * Get the number of steps of an attenuation.
     *
     * @param dB The attenuation in dB (positive)
     * @return The number of steps 0..255
     */
    public static int dbToAttenuation (final double dB)
    {
        return Math.clamp (Math.round (dB / DB_PER_STEP), 0, MAX_ATTENUATION);
    }


    /**
     * Get the velocity sensitivity which lowers the level at the velocity 64 like the model does.
     *
     * @param depth The depth of the velocity modulation in the range of [-1..1]
     * @return The sensitivity 0..127, 64 has no effect
     */
    public static int depthToVelocitySensitivity (final double depth)
    {
        final double dB = -20.0 * Math.log10 (1.0 - Math.min (1.0, Math.abs (depth)) * (1.0 - VELOCITY_CURVE));
        int result = CENTER;
        double smallest = dB;
        for (int i = depth < 0 ? 0 : CENTER; i <= (depth < 0 ? CENTER : 127); i++)
        {
            final double distance = Math.abs (velocityToAttenuation (i, CENTER) - dB);
            if (distance < smallest)
            {
                smallest = distance;
                result = i;
            }
        }
        return result;
    }


    /**
     * Get the filter coefficient for a cutoff frequency. This is the reverse function of
     * getLowPassFrequency and coefficientToFrequency.
     *
     * @param frequency The frequency in Hertz
     * @param isLowPass True for a low-pass filter
     * @param poles The number of poles of the filter
     * @param resonance The resonance 0..31, -1 if it is off
     * @return The coefficient, limited to the range which the device plays
     */
    public static double frequencyToCoefficient (final double frequency, final boolean isLowPass, final int poles, final int resonance)
    {
        final double quality = getQuality (resonance);
        double low = MIN_COEFFICIENT;
        double high = getMaximumCoefficient (resonance);
        for (int i = 0; i < 20; i++)
        {
            final double coefficient = (low + high) / 2.0;
            if ((isLowPass ? getLowPassFrequency (coefficient, poles, quality) : coefficientToFrequency (coefficient)) < frequency)
                low = coefficient;
            else
                high = coefficient;
        }
        return (low + high) / 2.0;
    }


    /**
     * Get the resonance for the height of its peak.
     *
     * @param level The height of the peak in the range of [0..1] where 1 represents 40dB
     * @return The resonance 0..31, -1 to switch it off
     */
    public static int levelToResonance (final double level)
    {
        // The lower ones dampen the filter
        int result = -1;
        for (int i = 5; i < MAX_COEFFICIENTS.length; i++)
            if (Math.abs (resonanceToLevel (i) - level) < Math.abs (resonanceToLevel (result) - level))
                result = i;
        return result;
    }


    /**
     * Convert cents to a change of the filter coefficient.
     *
     * @param cents The cents
     * @return The change
     */
    public static double centsToCoefficients (final double cents)
    {
        return cents * COEFFICIENTS_PER_OCTAVE / 1200.0;
    }


    /**
     * Get the speed of LFO 1 for a rate.
     *
     * @param rate The rate in Hertz
     * @return The speed 1..59
     */
    public static int lfoRateToSpeed (final double rate)
    {
        return Math.max (1, findValue (Ex5Laws::lfoSpeedToRate, rate, 59));
    }


    /**
     * Get the pitch depth of LFO 1 for a change of the pitch.
     *
     * @param cents The maximum change of the pitch in cents (up and down)
     * @return The depth 0..239
     */
    public static int centsToLfoDepth (final double cents)
    {
        return cents < lfoDepthToCents (1) / 2.0 ? 0 : Math.max (1, findValue (Ex5Laws::lfoDepthToCents, cents, 239));
    }


    /**
     * Find the value which matches a result of a rising function best.
     *
     * @param function The function
     * @param result The result to find
     * @param maximum The highest value
     * @return The value from 0 to the highest one, the lowest one if several match
     */
    private static int findValue (final IntToDoubleFunction function, final double result, final int maximum)
    {
        if (result <= function.applyAsDouble (0))
            return 0;
        int best = 0;
        double smallest = Double.MAX_VALUE;
        for (int i = 0; i <= maximum; i++)
        {
            // Compare the ratio since all these functions grow exponentially
            final double distance = Math.abs (Math.log (Math.max (1e-6, function.applyAsDouble (i)) / result));
            if (distance < smallest)
            {
                smallest = distance;
                best = i;
            }
        }
        return best;
    }


    /**
     * Get the factor of a filter coefficient with which the chip calculates.
     *
     * @param coefficient The coefficient
     * @return The factor 0..2
     */
    private static double coefficientToFactor (final double coefficient)
    {
        final int octave = (int) Math.floor (coefficient / COEFFICIENTS_PER_OCTAVE);
        return (0x101 + (coefficient - octave * COEFFICIENTS_PER_OCTAVE)) * Math.pow (2, octave) / 65536.0;
    }


    /**
     * Interpolate a table of times which contains each 8th value. The times grow exponentially
     * between them.
     *
     * @param times The times
     * @param value The value 0..127
     * @return The time
     */
    private static double interpolate (final double [] times, final double value)
    {
        final double position = Math.clamp (value, 0.0, 127.0) / 8.0;
        final int index = (int) position;
        return times[index] * Math.pow (times[index + 1] / times[index], position - index);
    }
}
