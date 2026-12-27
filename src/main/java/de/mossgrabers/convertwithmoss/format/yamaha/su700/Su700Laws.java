// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.su700;

import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Laws;


/**
 * The laws of the parameters of the Yamaha SU700. They were read from its firmware, see the design
 * document YAMAHA_SU700_FORMAT.md. The SU700 has the same sound chip as the EX5, therefore the
 * behaviour of the envelope and of the filter is shared.
 *
 * @author Jürgen Moßgraber
 */
final class Su700Laws
{
    /** The time in which a release with the value 128 falls by 60dB in seconds. */
    private static final double RELEASE_TIME          = 118.5;
    /** The frequency of one step of the speed of the LFO in Hertz. */
    private static final double LFO_FREQUENCY         = 44100.0 / 0x3FC00;
    private static final double CENTS_PER_PITCH_STEP  = 20.0;

    /** The filter coefficient with the cutoff 0. */
    private static final int    COEFFICIENT_AT_0      = 0x3B8;
    private static final int    COEFFICIENTS_PER_STEP = 8;
    /** The highest filter coefficient of the high-pass. */
    private static final int    MAX_HIGH_PASS         = 0x758;
    /** The highest filter coefficients of the other types for each 4th value of the resonance. */
    private static final int [] MAX_COEFFICIENTS      =
    {
        1888,
        1904,
        1920,
        1920,
        1936,
        1936,
        1936,
        1936,
        1952,
        1952,
        1968,
        1968,
        1968,
        1968,
        1968,
        1968,
        1968,
        1968,
        1968,
        1968,
        1952,
        1952,
        1952,
        1952,
        1936,
        1936,
        1904,
        1904,
        1904,
        1904,
        1888,
        1888
    };


    /**
     * Constructor.
     */
    private Su700Laws ()
    {
        // Intentionally empty
    }


    /**
     * Convert the pitch.
     *
     * @param pitch The pitch -128..127
     * @return The tuning in semi-tones
     */
    public static double pitchToTuning (final int pitch)
    {
        return pitch * CENTS_PER_PITCH_STEP / 100.0;
    }


    /**
     * Convert the release.
     *
     * @param release The release 0..127
     * @return The time in which the level falls by 60dB in seconds
     */
    public static double releaseToTime (final int release)
    {
        return RELEASE_TIME * Math.pow (2, (release - 128) / 8.0);
    }


    /**
     * Convert the cutoff.
     *
     * @param cutoff The cutoff 0..127
     * @param resonance The resonance 0..127
     * @param isLowPass True if it is a low-pass
     * @param isHighPass True if it is a high-pass
     * @return The frequency in Hertz
     */
    public static double cutoffToFrequency (final int cutoff, final int resonance, final boolean isLowPass, final boolean isHighPass)
    {
        final double maximum = isHighPass ? MAX_HIGH_PASS : MAX_COEFFICIENTS[resonance / 4];
        final double coefficient = Math.min (COEFFICIENT_AT_0 + (double) COEFFICIENTS_PER_STEP * cutoff, maximum);
        return isLowPass ? Ex5Laws.getLowPassFrequency (coefficient, 4, getQuality (resonance)) : Ex5Laws.coefficientToFrequency (coefficient);
    }


    /**
     * Convert the resonance.
     *
     * @param resonance The resonance 0..127
     * @return The height of the peak of one filter in the range of [0..1] where 1 represents 40dB
     */
    public static double resonanceToLevel (final int resonance)
    {
        return Math.clamp (20.0 * Math.log10 (getQuality (resonance)) / 40.0, 0.0, 1.0);
    }


    /**
     * Convert the speed of the LFO.
     *
     * @param speed The speed 0..127
     * @return The rate in Hertz
     */
    public static double lfoSpeedToRate (final int speed)
    {
        if (speed <= 64)
            return LFO_FREQUENCY * Math.max (0, speed - 1);
        // The upper half has a 4 times larger step size
        final int step = speed <= 96 ? 16 + (speed - 65) / 2 : speed - 64;
        return LFO_FREQUENCY * 4.0 * step;
    }


    /**
     * Get the quality of the filter.
     *
     * @param resonance The resonance 0..127
     * @return The quality
     */
    private static double getQuality (final int resonance)
    {
        return Ex5Laws.registerToQuality (resonance / 4);
    }
}
