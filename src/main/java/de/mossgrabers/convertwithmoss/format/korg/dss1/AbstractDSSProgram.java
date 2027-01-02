// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;


/**
 * Base class for the programs of the Korg DSS-1 and DSM-1.
 *
 * @author Jürgen Moßgraber
 */
public abstract class AbstractDSSProgram
{
    /** The factor between 2 steps of the linear times. */
    private static final double   LINEAR_TIME_FACTOR     = 65535.0 / 61154.0;
    /** The factor between 2 steps of the time constants of the exponential changes. */
    private static final double   EXPONENTIAL_FACTOR     = 65535.0 / 62080.0;
    /** The levels of the envelopes have 8 bits, the last step ends an exponential change. */
    private static final double   MAX_LEVEL              = 255.0;
    /**
     * The curve of an exponential change which ends after 255 steps, see IEnvelope for the slope.
     */
    private static final double   RELEASE_TIME_CONSTANTS = Math.log (MAX_LEVEL);

    /** The pitch is calculated in steps of 1/64 semitone. */
    protected static final double PITCH_STEPS            = 64.0;
    private static final double   CENT_PER_PITCH_STEP    = 100.0 / PITCH_STEPS;
    /** The update interval of the pitch in seconds. */
    protected static final double PITCH_INTERVAL         = 0.01;
    /** The sum of 4 x 16 bit is one cycle of an LFO, which is a triangle with both polarities. */
    private static final double   LFO_CYCLE              = 4 * 65536.0;
    private static final double   MIN_VIBRATO_INCREMENT  = 1024.0;
    private static final double   MAX_VIBRATO_INCREMENT  = 65535.0;
    private static final double   MIN_CUTOFF_INCREMENT   = 128.0;
    private static final double   MAX_CUTOFF_INCREMENT   = 65534.0;
    /** The delay of the vibrato in update intervals of the pitch. */
    private static final int []   VIBRATO_DELAYS         =
    {
        0,
        25,
        31,
        38,
        47,
        59,
        73,
        90,
        112,
        138,
        171,
        212,
        263,
        326,
        403,
        500
    };
    /** The depth of the vibrato with the fully moved joystick in steps of the pitch. */
    private static final int      JOYSTICK_VIBRATO       = 124;

    /** The changes of the auto bend for each update interval of the pitch. */
    private static final int []   AUTO_BEND_RATES        =
    {
        2048,
        1639,
        1312,
        1050,
        840,
        672,
        538,
        431,
        345,
        276,
        221,
        177,
        141,
        113,
        91,
        72,
        58,
        46,
        37,
        30,
        24,
        19,
        15,
        12,
        10,
        8,
        6,
        5,
        4,
        3,
        2,
        1
    };

    /** The cutoff parameter has 128 steps, which is assumed to be the range of 20 Hz to 20 kHz. */
    private static final double   CUTOFF_STEPS           = 127.0;
    /** The depth of the modulation of the cutoff by the LFO with the maximum intensity in steps. */
    private static final double   MAX_CUTOFF_LFO_DEPTH   = 62.7;
    /** The level with the lowest velocity compared to the highest one is -11 dB at the maximum. */
    private static final double   MAX_VELOCITY_EXPONENT  = -0.55;


    /**
     * A multi-sound which is played by an oscillator.
     *
     * @param oscillator The index of the oscillator
     * @param multiSound The index of the multi-sound, 0 or 1
     * @param velocityLow The lowest velocity
     * @param velocityHigh The highest velocity
     */
    public record Layer (int oscillator, int multiSound, int velocityLow, int velocityHigh)
    {
        // Intentionally empty
    }


    private final double    envelopeInterval;
    private final String    name;
    protected final byte [] parameters;


    /**
     * Constructor.
     *
     * @param name The name of the program
     * @param data The data which contains the parameters
     * @param offset The offset of the first parameter
     * @param size The number of parameters
     * @param envelopeInterval The update interval of the envelopes and the filter LFO in seconds
     */
    protected AbstractDSSProgram (final String name, final byte [] data, final int offset, final int size, final double envelopeInterval)
    {
        this.envelopeInterval = envelopeInterval;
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
     * Get the layers, which are the combinations of an oscillator and a multi-sound. If there is a
     * synchronized oscillator, it follows the one which controls it.
     *
     * @return The layers
     */
    public abstract List<Layer> getLayers ();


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
     * @param layer The layer to which the zone belongs
     * @return False if the zone cannot be played
     */
    public abstract boolean apply (DSS1MultiSound.Sound sound, Layer layer);


    /**
     * Test if the 2nd oscillator is synchronized to the 1st one: it starts again each time the 1st
     * one starts again.
     *
     * @return True if it is synchronized
     */
    public abstract boolean isSynchronized ();


    /**
     * Set a low-pass filter.
     *
     * @param zone The zone
     * @param cutoffSteps The cutoff, limited to the range of 0..127
     * @param resonance The resonance in the range of 0..1
     * @param poles The number of poles
     * @param keyTracking The index of the key tracking parameter
     * @param velocity The index of the parameter with the influence of the velocity on the cutoff
     * @param envelopePolarity The index of the parameter with the polarity of the envelope
     * @param envelopeIntensity The index of the parameter with the intensity of the envelope
     * @param envelopeOffset The index of the first of the 6 envelope parameters
     */
    protected void applyFilter (final ISampleZone zone, final double cutoffSteps, final double resonance, final int poles, final int keyTracking, final int velocity, final int envelopePolarity, final int envelopeIntensity, final int envelopeOffset)
    {
        final double cutoff = Math.clamp (cutoffSteps, 0, CUTOFF_STEPS);
        final double envelopeDepth = this.get (envelopeIntensity) / 63.0 * (this.get (envelopePolarity) == 0 ? -1 : 1);
        if (cutoff >= CUTOFF_STEPS && envelopeDepth >= 0)
            return;

        // The frequencies are not documented, assume an exponential curve
        final double frequency = 20 * Math.pow (IFilter.MAX_FREQUENCY / 20, cutoff / CUTOFF_STEPS);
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
     * Set the influence of the velocity on the level.
     *
     * @param zone The zone
     * @param velocity The index of the parameter, 0..63
     */
    protected void applyVelocity (final ISampleZone zone, final int velocity)
    {
        zone.getAmplitudeVelocityModulator ().setDepth (1 - Math.pow (10, MAX_VELOCITY_EXPONENT * Math.min (this.get (velocity), 63) / 63.0));
    }


    /**
     * Set the vibrato. Moving the joystick of the DSS-1 up adds vibrato, which is mapped to the
     * modulation wheel.
     *
     * @param zone The zone
     * @param waveform The waveform
     * @param frequency The index of the frequency parameter, 0..31
     * @param delay The index of the delay parameter, 0..15
     * @param depth The depth in steps of the pitch
     * @param interval The update interval of the LFO in seconds
     */
    protected void applyVibrato (final ISampleZone zone, final LfoWaveform waveform, final int frequency, final int delay, final double depth, final double interval)
    {
        final ILfoModulator modulator = zone.getPitchLfoModulator ();
        modulator.setDepth (depth * CENT_PER_PITCH_STEP / IEnvelope.MAX_ENVELOPE_DEPTH);
        modulator.getDepthModWheelModulator ().setDepth (JOYSTICK_VIBRATO * CENT_PER_PITCH_STEP / IEnvelope.MAX_ENVELOPE_DEPTH);
        final ILfo lfo = modulator.getSource ();
        lfo.setWaveform (waveform);
        lfo.setRate (toFrequency (MIN_VIBRATO_INCREMENT, MAX_VIBRATO_INCREMENT, this.get (frequency) / 31.0, interval));
        lfo.setDelay (VIBRATO_DELAYS[Math.min (this.get (delay), VIBRATO_DELAYS.length - 1)] * PITCH_INTERVAL);
    }


    /**
     * Get the change of the auto bend for each update interval of the pitch.
     *
     * @param time The index of the time parameter, 0..31
     * @return The change
     */
    protected int getAutoBendRate (final int time)
    {
        return AUTO_BEND_RATES[Math.min (this.get (time), AUTO_BEND_RATES.length - 1)];
    }


    /**
     * Set the auto bend: the pitch starts above or below and moves linear to the normal pitch.
     *
     * @param zone The zone
     * @param polarity 0 = starts above, 1 = starts below the normal pitch
     * @param semitones The distance to the normal pitch in semitones
     * @param time The time in seconds
     */
    protected static void applyAutoBend (final ISampleZone zone, final int polarity, final double semitones, final double time)
    {
        if (semitones == 0)
            return;
        final IEnvelopeModulator modulator = zone.getPitchEnvelopeModulator ();
        final double depth = semitones * 100.0 / IEnvelope.MAX_ENVELOPE_DEPTH;
        modulator.setDepth (polarity == 0 ? depth : -depth);
        final IEnvelope envelope = modulator.getSource ();
        envelope.setAttackTime (0);
        envelope.setDecayTime (time);
        envelope.setSustainLevel (0);
        envelope.setReleaseTime (0);
    }


    /**
     * Set the modulation of the cutoff by the 2nd LFO.
     *
     * @param zone The zone
     * @param waveform The waveform
     * @param frequency The index of the frequency parameter, followed by the ones of the delay and
     *            the intensity, 0..63
     */
    protected void applyCutoffLfo (final ISampleZone zone, final LfoWaveform waveform, final int frequency)
    {
        final Optional<IFilter> filter = zone.getFilter ();
        final int intensity = Math.min (this.get (frequency + 2), 63);
        if (filter.isEmpty () || intensity == 0)
            return;
        final ILfoModulator modulator = filter.get ().getCutoffLfoModulator ();
        final double centPerStep = 1200 * Math.log (IFilter.MAX_FREQUENCY / 20) / Math.log (2) / CUTOFF_STEPS;
        modulator.setDepth (intensity / 63.0 * MAX_CUTOFF_LFO_DEPTH * centPerStep / IEnvelope.MAX_ENVELOPE_DEPTH);
        final ILfo lfo = modulator.getSource ();
        lfo.setWaveform (waveform);
        lfo.setRate (toFrequency (MIN_CUTOFF_INCREMENT, MAX_CUTOFF_INCREMENT, this.get (frequency) / 63.0, this.envelopeInterval));
        // 16 update intervals for each step
        lfo.setDelay (16 * Math.min (this.get (frequency + 1), 63) * this.envelopeInterval);
    }


    /**
     * Calculate the frequency of an LFO. In each interval an increment is added to its position,
     * the increments are an exponential curve.
     *
     * @param minimum The lowest increment
     * @param maximum The highest increment
     * @param position The position between both in the range of 0..1
     * @param interval The update interval in seconds
     * @return The frequency in Hertz
     */
    private static double toFrequency (final double minimum, final double maximum, final double position, final double interval)
    {
        return minimum * Math.pow (maximum / minimum, Math.min (position, 1)) / LFO_CYCLE / interval;
    }


    /**
     * Fill an envelope. The envelopes have 6 stages: after the attack the level moves in the decay
     * time to the break point, in the slope time to the sustain level and after the note was
     * released to 0. Attack and slope are linear, decay and release are exponential.
     *
     * @param envelope The envelope to fill
     * @param offset The offset of the first of the 6 parameters
     */
    protected void fillEnvelope (final IEnvelope envelope, final int offset)
    {
        final double breakPoint = Math.min (this.get (offset + 2), 63) * 4 / MAX_LEVEL;
        final double sustain = Math.min (this.get (offset + 4), 63) * 4 / MAX_LEVEL;
        final double decayConstants = Math.log (Math.max (1, MAX_LEVEL * (1 - breakPoint)));
        final double decayTime = decayConstants * this.toTimeConstant (this.get (offset + 1));
        final double slopeTime = Math.abs (sustain - breakPoint) * this.toLinearTime (this.get (offset + 3));

        envelope.setAttackTime (this.toLinearTime (this.get (offset)));
        if (this.get (offset + 2) >= 63)
        {
            // The level does not change during the decay
            if (sustain < breakPoint)
            {
                envelope.setHoldTime (decayTime);
                envelope.setDecayTime (slopeTime);
            }
        }
        else if (sustain < breakPoint)
        {
            envelope.setDecayTime (decayTime + slopeTime);
            envelope.setDecaySlope (calculateSlope (decayTime / (decayTime + slopeTime), (1 - breakPoint) / (1 - sustain)));
        }
        else
        {
            // The level cannot raise again after the decay
            envelope.setDecayTime (decayTime);
            envelope.setDecaySlope (-decayConstants / 10);
        }
        envelope.setSustainLevel (Math.min (this.get (offset + 4), 63) / 63.0);
        envelope.setReleaseTime (RELEASE_TIME_CONSTANTS * this.toTimeConstant (this.get (offset + 5)));
        envelope.setReleaseSlope (-RELEASE_TIME_CONSTANTS / 10);
    }


    /**
     * Find the slope of a curve which passes a given point.
     *
     * @param time The time of the point in the range of 0..1
     * @param change The change of the level up to this point in the range of 0..1
     * @return The slope in the range of -1..1
     */
    private static double calculateSlope (final double time, final double change)
    {
        double low = -1;
        double high = 1;
        for (int i = 0; i < 30; i++)
        {
            final double middle = (low + high) / 2;
            final double exponent = 10 * middle;
            final double value = Math.abs (exponent) < 0.0001 ? time : Math.expm1 (exponent * time) / Math.expm1 (exponent);
            // The change is faster with lower slopes
            if (value > change)
                low = middle;
            else
                high = middle;
        }
        return (low + high) / 2;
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
     * Convert a time parameter to the duration of a linear change over the full range.
     *
     * @param value The value in the range of 0..63
     * @return The time in seconds
     */
    private double toLinearTime (final int value)
    {
        return Math.pow (LINEAR_TIME_FACTOR, 2.0 * Math.min (value, 63)) * this.envelopeInterval;
    }


    /**
     * Convert a time parameter to the time constant of an exponential change.
     *
     * @param value The value in the range of 0..63
     * @return The time in seconds after which 63% of the change are done
     */
    private double toTimeConstant (final int value)
    {
        // The part of the remaining difference which is subtracted in each update interval
        final double part = Math.pow (EXPONENTIAL_FACTOR, -2.0 * Math.min (value, 63));
        return part > 0.99 ? 0 : -this.envelopeInterval / Math.log (1 - part);
    }
}
