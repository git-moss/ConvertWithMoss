// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.util.Arrays;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;


/**
 * Base class for the programs of the Korg DSS-1 and DSM-1.
 *
 * @author Jürgen Moßgraber
 */
public abstract class AbstractDSSProgram
{
    private static final double MAX_ENVELOPE_TIME = 15.0;

    private final String        name;
    protected final byte []     parameters;


    /**
     * Constructor.
     *
     * @param name The name of the program
     * @param data The data which contains the parameters
     * @param offset The offset of the first parameter
     * @param size The number of parameters
     */
    protected AbstractDSSProgram (final String name, final byte [] data, final int offset, final int size)
    {
        this.name = name.trim ();
        this.parameters = Arrays.copyOfRange (data, offset, offset + size);
    }


    /**
     * Get the name.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Test if the program can be heard. The level of unused programs is 0.
     *
     * @return True if it can be heard
     */
    public abstract boolean isAudible ();


    /**
     * Get the number of oscillators.
     *
     * @return The number, 1 or 2
     */
    public abstract int getNumberOfOscillators ();


    /**
     * Get the level of an oscillator.
     *
     * @param oscillator The index of the oscillator
     * @return The level in the range of 0..100
     */
    public abstract int getOscillatorLevel (int oscillator);


    /**
     * Get the index of the multi-sound of an oscillator.
     *
     * @param oscillator The index of the oscillator
     * @return The index
     */
    public abstract int getMultiSoundIndex (int oscillator);


    /**
     * Get a text which is identical for programs which sound the same.
     *
     * @param multiSounds The names of the multi-sounds of the oscillators
     * @return The text
     */
    public abstract String createKey (String [] multiSounds);


    /**
     * Apply all parameters to a zone.
     *
     * @param sound The sound with the zone
     * @param oscillator The index of the oscillator which plays the zone
     */
    public abstract void apply (DSS1MultiSound.Sound sound, int oscillator);


    /**
     * Set a low-pass filter.
     *
     * @param zone The zone
     * @param cutoff The cutoff in the range of 0..127
     * @param resonance The resonance in the range of 0..1
     * @param poles The number of poles
     * @param keyTracking The index of the key tracking parameter
     * @param velocity The index of the parameter with the influence of the velocity on the cutoff
     * @param envelopePolarity The index of the parameter with the polarity of the envelope
     * @param envelopeIntensity The index of the parameter with the intensity of the envelope
     * @param envelopeOffset The index of the first of the 6 envelope parameters
     */
    protected void applyFilter (final ISampleZone zone, final double cutoff, final double resonance, final int poles, final int keyTracking, final int velocity, final int envelopePolarity, final int envelopeIntensity, final int envelopeOffset)
    {
        final double envelopeDepth = this.get (envelopeIntensity) / 63.0 * (this.get (envelopePolarity) == 0 ? -1 : 1);
        if (cutoff >= 127 && envelopeDepth >= 0)
            return;

        // The frequencies are not documented, assume an exponential curve
        final double frequency = 20 * Math.pow (IFilter.MAX_FREQUENCY / 20, cutoff / 127.0);
        final IFilter filter = new DefaultFilter (FilterType.LOW_PASS, poles, frequency, resonance);
        filter.setCutoffKeyTracking (Math.min (this.get (keyTracking) / 63.0, 1));
        filter.getCutoffVelocityModulator ().setDepth (Math.min (this.get (velocity) / 63.0, 1));
        if (envelopeDepth != 0)
        {
            filter.getCutoffEnvelopeModulator ().setDepth (Math.clamp (envelopeDepth, -1, 1));
            this.fillEnvelope (filter.getCutoffEnvelopeModulator ().getSource (), envelopeOffset);
        }
        zone.setFilter (filter);
    }


    /**
     * Fill an envelope. The envelopes have 6 stages: after the attack the level moves in the decay
     * time to the break point, in the slope time to the sustain level and after the note was released
     * to 0.
     *
     * @param envelope The envelope to fill
     * @param offset The offset of the first of the 6 parameters
     */
    protected void fillEnvelope (final IEnvelope envelope, final int offset)
    {
        final double decayTime = toSeconds (this.get (offset + 1));
        final int breakPoint = this.get (offset + 2);
        final double slopeTime = toSeconds (this.get (offset + 3));
        final int sustain = Math.min (this.get (offset + 4), 63);

        envelope.setAttackTime (toSeconds (this.get (offset)));
        if (breakPoint == 63)
        {
            // The level does not change during the decay
            envelope.setHoldTime (sustain == 63 ? 0 : decayTime);
            envelope.setDecayTime (sustain == 63 ? 0 : slopeTime);
        }
        else
            envelope.setDecayTime (breakPoint == sustain ? decayTime : decayTime + slopeTime);
        envelope.setSustainLevel (sustain / 63.0);
        envelope.setReleaseTime (toSeconds (this.get (offset + 5)));
    }


    /**
     * Set the pitch bend range.
     *
     * @param zone The zone
     * @param semitones The range
     */
    protected static void setBendRange (final ISampleZone zone, final int semitones)
    {
        final int cents = Math.min (semitones, 12) * 100;
        zone.setBendUp (cents);
        zone.setBendDown (-cents);
    }


    /**
     * Get the value of a parameter.
     *
     * @param index The index of the parameter
     * @return The value
     */
    protected int get (final int index)
    {
        return this.parameters[index] & 0xFF;
    }


    /**
     * Convert a time parameter to seconds. The real times are not documented, this is only an
     * estimation.
     *
     * @param value The value in the range of 0..63
     * @return The time in seconds
     */
    private static double toSeconds (final int value)
    {
        return MAX_ENVELOPE_TIME * Math.pow (Math.min (value, 63) / 63.0, 3);
    }
}
