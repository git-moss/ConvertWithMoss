// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.model;

import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;


/**
 * Interface to a filters' settings.
 *
 * @author Jürgen Moßgraber
 */
public interface IFilter
{
    /** The maximum filter cutoff frequency. */
    double MAX_FREQUENCY             = 20000;
    /** The maximum resonance volume in dB. */
    double MAX_RESONANCE             = 40;
    /**
     * The change of the cutoff in cent between the velocities 0 and 127 for a depth of 1 of the
     * cutoff velocity modulator (8 octaves, the range of the SFZ opcode 'fil_veltrack').
     */
    int    MAX_VELOCITY_CUTOFF_DEPTH = 9600;


    /**
     * Get the type of filter.
     *
     * @return The type
     */
    FilterType getType ();


    /**
     * Get the number of poles, if any. A simple filter (1-pole) has a slope of 6 dB per octave. A
     * two-pole has a slope of 12 dB/octave, and 4-pole 24 dB/octave.
     *
     * @return The number of poles
     */
    int getPoles ();


    /**
     * Get the cutoff frequency.
     *
     * @return The cutoff in Hertz
     */
    double getCutoff ();


    /**
     * Set the cutoff frequency.
     *
     * @param cutoff The cutoff in Hertz
     */
    void setCutoff (double cutoff);


    /**
     * The resonance in the range of [0..1] where 1 represents 40dB.
     *
     * @return The resonance
     */
    double getResonance ();


    /**
     * Get the velocity modulator for filter cutoff. The cutoff of the filter is the one at the
     * velocity 0. The modulator adds its depth times MAX_VELOCITY_CUTOFF_DEPTH cent at the velocity
     * 127, a negative depth closes the filter.
     *
     * @return The modulator
     */
    IModulator getCutoffVelocityModulator ();


    /**
     * Get the envelope modulator for filter cutoff.
     *
     * @return The modulator
     */
    IEnvelopeModulator getCutoffEnvelopeModulator ();


    /**
     * Get the low frequency oscillator modulator for the cutoff. A depth of zero means that there
     * is no modulation.
     *
     * @return The modulator, never null
     */
    ILfoModulator getCutoffLfoModulator ();


    /**
     * Get the modulation wheel modulator for the cutoff. The wheel opens or closes the filter while
     * a note plays: the depth is the share of the range of the filter which the wheel at its top
     * adds to the cutoff, like the depth of the cutoff envelope modulator, and a negative depth
     * closes the filter. A depth of zero means that there is no modulation.
     *
     * @return The modulator, never null
     */
    IModulator getCutoffModWheelModulator ();


    /**
     * Get the keyboard tracking amount applied to the filter cutoff. A value of 0 means no
     * tracking, 1 means the cutoff follows the played note one-to-one (one semi-tone per semi-tone,
     * +100%) and -1 means inverse tracking (-100%).
     *
     * @return The key-tracking amount in the range of [-1..1]
     */
    double getCutoffKeyTracking ();


    /**
     * Set the keyboard tracking amount applied to the filter cutoff.
     *
     * @param keyTracking The key-tracking amount in the range of [-1..1] (0 = no tracking)
     */
    void setCutoffKeyTracking (double keyTracking);
}
