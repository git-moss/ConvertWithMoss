// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;


/**
 * Converts the units of the parameters of the Sampler.
 *
 * @author Jürgen Moßgraber
 */
final class BitwigUnits
{
    /** The value of the filter type if there is no filter. */
    static final int                           FILTER_OFF       = 13;
    /** The value of the bell filter. */
    static final int                           FILTER_BELL      = 3;

    private static final Map<Integer, IFilter> FILTERS          = Map.of (Integer.valueOf (0), createType (FilterType.LOW_PASS, 2), Integer.valueOf (8), createType (FilterType.LOW_PASS, 4), Integer.valueOf (1), createType (FilterType.HIGH_PASS, 2), Integer.valueOf (11), createType (FilterType.HIGH_PASS, 4), Integer.valueOf (2), createType (FilterType.BAND_PASS, 2), Integer.valueOf (12), createType (FilterType.BAND_PASS, 4), Integer.valueOf (4), createType (FilterType.BAND_REJECTION, 2));

    /** 20 Hz as a MIDI note. */
    private static final double                MINIMUM_CUTOFF   = 15.486820576352436;
    /** 30 kHz as a MIDI note. */
    private static final double                MAXIMUM_CUTOFF   = 142.1;

    private static final double                MAXIMUM_VELOCITY = 127;
    /** The default of Bitwig in dB, which is the full depth of the model. */
    static final double                        FULL_SENSITIVITY = 30;
    /**
     * The velocity at which the full sensitivity has the same level as the full depth of the model,
     * which is the square of the velocity.
     */
    private static final double                MATCHED_VELOCITY = 37.71785;
    private static final double                MATCHED_LEVEL    = Math.pow (10, -FULL_SENSITIVITY * (1.0 - MATCHED_VELOCITY / MAXIMUM_VELOCITY) / 20.0);
    private static final double                MINIMUM_GAIN     = -96;


    /**
     * Private constructor since this is a utility class.
     */
    private BitwigUnits ()
    {
        // Intentionally empty
    }


    /**
     * Convert a level to a gain.
     *
     * @param level The level, which is the cube root of the amplitude
     * @return The gain in dB
     */
    static double levelToGain (final double level)
    {
        return level <= 0 ? MINIMUM_GAIN : Math.max (MINIMUM_GAIN, 60.0 * Math.log10 (level));
    }


    /**
     * Convert the velocity sensitivity to the depth of the velocity modulation. The level changes
     * linearly in dB with the velocity.
     *
     * @param sensitivity The sensitivity in dB, which is the attenuation at the velocity 0
     * @return The depth in the range of [-1..1]
     */
    static double sensitivityToDepth (final double sensitivity)
    {
        final double attenuation = Math.abs (sensitivity) * (1.0 - MATCHED_VELOCITY / MAXIMUM_VELOCITY);
        final double level = Math.pow (10, -attenuation / 20.0);
        return Math.signum (sensitivity) * Math.min (1.0, (1.0 - level) / (1.0 - MATCHED_LEVEL));
    }


    /**
     * Convert the depth of the velocity modulation to the velocity sensitivity.
     *
     * @param depth The depth in the range of [-1..1]. Negative values are not supported
     * @return The sensitivity in dB
     */
    static double depthToSensitivity (final double depth)
    {
        final double level = 1.0 - Math.clamp (depth, 0, 1) * (1.0 - MATCHED_LEVEL);
        return 20.0 * Math.log10 (1.0 / level) / (1.0 - MATCHED_VELOCITY / MAXIMUM_VELOCITY);
    }


    /**
     * Create a filter.
     *
     * @param filterType The value of the filter type
     * @param cutoff The cutoff as a MIDI note
     * @param resonance The resonance in the range of [-1..1], which is displayed as 0 to 100%
     * @return The filter, empty if the filter is off or not supported
     */
    static Optional<IFilter> createFilter (final int filterType, final double cutoff, final double resonance)
    {
        final IFilter type = FILTERS.get (Integer.valueOf (filterType));
        if (type == null)
            return Optional.empty ();
        final double frequency = Math.min (IFilter.MAX_FREQUENCY, 440.0 * Math.pow (2, (cutoff - 69.0) / 12.0));
        return Optional.of (new DefaultFilter (type.getType (), type.getPoles (), frequency, Math.clamp ((resonance + 1.0) / 2.0, 0, 1)));
    }


    /**
     * Convert the resonance of a filter to the value of the Sampler.
     *
     * @param resonance The resonance in the range of [0..1]
     * @return The value in the range of [-1..1]
     */
    static double resonanceToValue (final double resonance)
    {
        return 2.0 * Math.clamp (resonance, 0, 1) - 1.0;
    }


    /**
     * Get the value of the type for a filter. There are only filters with 2 and 4 poles.
     *
     * @param filter The filter
     * @return The value
     */
    static int getFilterType (final IFilter filter)
    {
        final boolean isSteep = filter.getPoles () > 2;
        return switch (filter.getType ())
        {
            case LOW_PASS -> isSteep ? 8 : 0;
            case HIGH_PASS -> isSteep ? 11 : 1;
            case BAND_PASS -> isSteep ? 12 : 2;
            case BAND_REJECTION -> 4;
        };
    }


    /**
     * Convert a frequency to a MIDI note.
     *
     * @param frequency The cutoff frequency in Hertz
     * @return The note with decimals, limited to the range of the Sampler
     */
    static double frequencyToNote (final double frequency)
    {
        return frequency <= 0 ? MINIMUM_CUTOFF : Math.clamp (69.0 + 12.0 * Math.log (frequency / 440.0) / Math.log (2), MINIMUM_CUTOFF, MAXIMUM_CUTOFF);
    }


    /**
     * Convert the amount of a pitch or filter modulation to its depth.
     *
     * @param amount The amount in semitones
     * @return The depth in the range of [-1..1]
     */
    static double amountToDepth (final double amount)
    {
        return Math.clamp (amount * 100.0 / IEnvelope.MAX_ENVELOPE_DEPTH, -1, 1);
    }


    /**
     * Convert the depth of a pitch or filter modulation to its amount.
     *
     * @param depth The depth in the range of [-1..1]
     * @return The amount in semitones
     */
    static double depthToAmount (final double depth)
    {
        return depth * IEnvelope.MAX_ENVELOPE_DEPTH / 100.0;
    }


    private static IFilter createType (final FilterType type, final int poles)
    {
        return new DefaultFilter (type, poles, IFilter.MAX_FREQUENCY, 0);
    }
}
