// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;


/**
 * Creates the parameters of an element of a voice of the Yamaha EX5/EX5R/EX7 from the settings of a
 * zone. The ranges, the pitch and the level of a zone are not a part of them, since a wave can set
 * them for each of its layers.
 *
 * @author Jürgen Moßgraber
 */
final class Ex5ElementBuilder
{
    /** Low-pass filters which are never lower are written without a filter. */
    private static final double OPEN_LOW_PASS      = 12000.0;
    /** High-pass filters which are never higher are written without a filter. */
    private static final double OPEN_HIGH_PASS     = 40.0;
    /**
     * The velocity at which the rounding of the velocity sensitivity of the cutoff is compensated.
     */
    private static final double CENTER_VELOCITY    = 64.0;
    /** The velocity sensitivity of the times which matches the velocity tracking 1 of the model. */
    private static final double VELOCITY_TRACKING  = 16.0 / IEnvelope.VELOCITIES_PER_HALF_TIME * Math.log (2) / Math.log (Ex5Laws.TIME_FACTOR);
    /** The release time to use if there is none in seconds. */
    private static final double DEFAULT_RELEASE    = 0.01;
    /** The longest time of release 2 in seconds. */
    private static final double MAX_RELEASE        = Ex5Laws.releaseToTime (127);

    private static final int    TYPE_WAVE          = 0x40;
    private static final int    TYPE_DRUM          = 0x23;
    private static final int    MAX_LEVEL          = 127;
    private static final int    NEUTRAL_SCALINGS   = Ex5Laws.CENTER_SENSITIVITY << 4 | Ex5Laws.CENTER_SENSITIVITY;
    private static final int    FLAG_RELEASE_1     = 0x80;
    private static final int    FLAG_KEY_SYNC      = 0x80;
    private static final int    FLAG_INVERT        = 0x80;
    private static final int    FLAG_PARALLEL      = 0x40;

    private static final int    FILTER_1           = 89;
    private static final int    FILTER_2           = 104;
    private static final int    FILTER_LOW_PASS_12 = 0;
    private static final int    FILTER_BAND_PASS   = 1;
    private static final int    FILTER_HIGH_PASS   = 2;
    private static final int    FILTER_BAND_REJECT = 3;
    private static final int    FILTER_LOW_PASS_6  = 4;
    private static final int    FILTER_LOW_PASS_24 = 8;
    private static final int    FILTER_LOW_PASS_18 = 12;
    private static final int    FLAG_ENVELOPE      = 0x10;
    private static final int    FLAG_LFO           = 0x20;
    private static final int    FLAG_RESONANCE     = 0x40;

    private final ISampleZone   zone;
    private final boolean       isDrum;
    private final int           keyLow;
    private final int           keyHigh;
    private final byte []       data               = new byte [Ex5Element.SIZE];


    /**
     * Constructor.
     *
     * @param zone The zone
     * @param isDrum True to create an element of a drum voice, which plays the lowest key of the
     *            zone
     */
    private Ex5ElementBuilder (final ISampleZone zone, final boolean isDrum)
    {
        this.zone = zone;
        this.isDrum = isDrum;
        this.keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        this.keyHigh = isDrum ? this.keyLow : Math.clamp (zone.getKeyHigh (), this.keyLow, 127);
    }


    /**
     * Create the parameters of an element.
     *
     * @param zone The zone
     * @param isDrum True to create an element of a drum voice, which plays the lowest key of the
     *            zone
     * @param oneShotTime The time for which a one-shot continues to play after the release of the
     *            key in seconds, not used for a drum voice
     * @param lowestKey The lowest key of all zones with the same key trackings
     * @param highestKey The highest key of all zones with the same key trackings
     * @return The parameters
     */
    static byte [] create (final ISampleZone zone, final boolean isDrum, final double oneShotTime, final int lowestKey, final int highestKey)
    {
        final Ex5ElementBuilder builder = new Ex5ElementBuilder (zone, isDrum);
        builder.writeDefaults ();
        if (!isDrum)
            builder.writeLevelScaling (lowestKey, highestKey);
        builder.set (69, Ex5Laws.depthToVelocitySensitivity (zone.getAmplitudeVelocityModulator ().getDepth ()));
        builder.writeAmplitudeEnvelope (oneShotTime);
        builder.writePitchEnvelope ();
        final Optional<IFilter> filter = zone.getFilter ().filter (f -> !builder.isOpen (f));
        builder.writeLfo (filter);
        if (filter.isPresent ())
            builder.writeFilter (filter.get (), (lowestKey + highestKey) / 2.0);
        return builder.data;
    }


    /**
     * Write the values of an element which plays a wave or sample without any changes. They are the
     * ones of an initialized voice of the device except of the filters, which are open.
     */
    private void writeDefaults ()
    {
        this.set (0, this.isDrum ? TYPE_DRUM : TYPE_WAVE);
        this.set (1, MAX_LEVEL);
        this.set (4, Ex5Laws.CENTER);
        this.set (6, Ex5Laws.CENTER);
        this.set (7, Ex5Laws.CENTER);
        this.set (13, 127);

        // Drum elements do not have these parameters, all of the device contain 0
        if (!this.isDrum)
        {
            this.set (5, Ex5Element.PLAY_MODE_RELEASE);
            this.set (8, 128);
            this.set (10, 127);
            // LFO 1 & 2
            this.set (23, Ex5Laws.CENTER_SENSITIVITY);
            this.set (24, 30);
            this.set (25, 1);
            this.set (26, 127);
            this.set (28, 128);
            // Pitch key scaling
            this.set (31, Ex5Laws.CENTER_KEY);
        }

        // Pitch envelope
        this.setAll (32, 6, 128);
        this.set (38, 127);
        this.set (45, this.isDrum ? 0 : Ex5Laws.CENTER_SENSITIVITY);
        this.set (46, Ex5Laws.CENTER_SENSITIVITY);
        this.set (47, NEUTRAL_SCALINGS);
        this.set (48, Ex5Laws.CENTER_SENSITIVITY);

        // Amplitude envelope and level
        this.set (49, Ex5Laws.MAX_ATTENUATION);
        this.set (57, 30);
        this.set (58, Ex5Laws.MAX_ATTENUATION);
        if (!this.isDrum)
        {
            this.writeBreakPoints (60, 0, 127);
            this.setAll (64, 4, 128);
            this.set (68, Ex5Laws.CENTER);
        }
        this.set (69, Ex5Laws.CENTER);
        this.set (70, NEUTRAL_SCALINGS & 0xF0);

        // Filters
        this.setAll (74, 6, 128);
        this.set (86, this.isDrum ? 0 : Ex5Laws.CENTER_SENSITIVITY);
        this.set (87, NEUTRAL_SCALINGS);
        this.set (88, NEUTRAL_SCALINGS);
        for (final int offset: new int []
        {
            FILTER_1,
            FILTER_2
        })
        {
            this.set (offset + 1, 255);
            if (!this.isDrum)
            {
                this.writeBreakPoints (offset + 3, 0, 127);
                this.setAll (offset + 7, 4, 128);
            }
            this.set (offset + 11, Ex5Laws.CENTER);
            this.set (offset + 12, NEUTRAL_SCALINGS);
            this.set (offset + 13, Ex5Laws.CENTER_SENSITIVITY);
            this.set (offset + 14, Ex5Laws.CENTER);
        }
        // This is the setting Thru: only the unfiltered signal is audible
        this.set (FILTER_1, FILTER_LOW_PASS_24);
        this.set (FILTER_2 + 2, Ex5Laws.MAX_ATTENUATION);
        this.set (119, 8);
    }


    /**
     * Write the key tracking of the volume. The device can only lower the volume, therefore the
     * loudest key keeps it.
     *
     * @param lowestKey The lowest key of all zones with the same key trackings
     * @param highestKey The highest key of all zones with the same key trackings
     */
    private void writeLevelScaling (final int lowestKey, final int highestKey)
    {
        final double tracking = this.zone.getAmplitudeKeyTracking ();
        if (tracking == 0 || highestKey <= lowestKey)
            return;
        this.writeBreakPoints (60, lowestKey, highestKey);
        final int loudestKey = getLoudestKey (tracking, lowestKey, highestKey);
        for (int i = 0; i < 4; i++)
        {
            final double volume = Ex5Laws.dbToVolume (tracking * (this.get (60 + i) - loudestKey));
            this.set (64 + i, (int) Math.round (128.0 * volume / MAX_LEVEL));
        }
    }


    /**
     * Get the key which is not lowered by the key tracking of the volume.
     *
     * @param tracking The key tracking
     * @param lowestKey The lowest key of all zones with the same key trackings
     * @param highestKey The highest key of all zones with the same key trackings
     * @return The key
     */
    static int getLoudestKey (final double tracking, final int lowestKey, final int highestKey)
    {
        return tracking > 0 ? highestKey : lowestKey;
    }


    /**
     * Write the amplitude envelope. Decay 1 holds the full level if there is a hold time.
     *
     * @param oneShotTime The time for which a one-shot continues to play after the release of the
     *            key
     */
    private void writeAmplitudeEnvelope (final double oneShotTime)
    {
        final IEnvelope envelope = this.zone.getAmplitudeEnvelopeModulator ().getSource ();
        final double start = envelope.getStartLevel ();
        this.set (49, start <= 0 ? Ex5Laws.MAX_ATTENUATION : toAttenuation (start));

        // The device lowers the times with the velocity, the model only changes them relative to
        // the
        // center
        final int velocityTracking = Math.clamp (Math.round (envelope.getTimeVelocityTracking () * VELOCITY_TRACKING), -Ex5Laws.CENTER_SENSITIVITY, Ex5Laws.CENTER_SENSITIVITY);
        final int keyScaling = this.isDrum ? 0 : Ex5Laws.CENTER_SENSITIVITY + (int) Math.round (Math.clamp (envelope.getTimeKeyTracking (), -1.0, 1.0) * Ex5Laws.CENTER_SENSITIVITY);
        final int offset = 4 * Math.abs (velocityTracking);
        final int velocitySensitivity = Ex5Laws.CENTER_SENSITIVITY + velocityTracking;
        this.set (71, keyScaling << 4 | velocitySensitivity);
        this.set (72, velocitySensitivity << 4 | velocitySensitivity);

        this.set (50, limitTime (Ex5Laws.timeToAttack (Math.max (0, envelope.getAttackTime ()) + Math.max (0, envelope.getDelayTime ())) + offset));

        final double sustain = envelope.getSustainLevel () < 0 ? 1 : envelope.getSustainLevel ();
        final int sustainAttenuation = toAttenuation (sustain);
        if (sustainAttenuation > 0)
        {
            final double holdTime = Math.max (0, envelope.getHoldTime ());
            int position = 51;
            if (holdTime > 0)
            {
                this.set (position, limitTime (Ex5Laws.timeToValue (holdTime) + offset));
                position += 2;
            }
            // The decay time of the model falls by 60dB if it does not reach a sustain level before
            double decayTime = Math.max (0, envelope.getDecayTime ());
            if (sustainAttenuation == Ex5Laws.MAX_ATTENUATION)
                decayTime *= Ex5Laws.MAX_ATTENUATION * Ex5Laws.DB_PER_STEP / Ex5Laws.DB_RANGE;
            this.set (position, limitTime (Ex5Laws.timeToValue (decayTime) + offset));
            for (int i = position; i < 57; i += 2)
                this.set (i + 1, sustainAttenuation);
        }

        final double releaseTime = envelope.getReleaseTime () < 0 ? DEFAULT_RELEASE : envelope.getReleaseTime ();
        if (this.zone.isOneShot () && !this.isDrum)
        {
            // Release 1 keeps the level until the sample has ended
            this.set (57, FLAG_RELEASE_1 | limitTime (Ex5Laws.timeToValue (oneShotTime) + offset));
            this.set (58, sustainAttenuation);
            this.set (59, limitTime (Ex5Laws.timeToRelease (Math.min (releaseTime, MAX_RELEASE)) + offset));
        }
        else if (releaseTime > MAX_RELEASE)
        {
            // Only release 1 can be longer
            final double time = releaseTime * (Ex5Laws.MAX_ATTENUATION - sustainAttenuation) * Ex5Laws.DB_PER_STEP / Ex5Laws.DB_RANGE;
            this.set (57, FLAG_RELEASE_1 | limitTime (Ex5Laws.timeToValue (time) + offset));
        }
        else
            this.set (59, limitTime (Ex5Laws.timeToRelease (releaseTime) + offset));
    }


    /**
     * Write the pitch envelope.
     */
    private void writePitchEnvelope ()
    {
        final IEnvelopeModulator modulator = this.zone.getPitchEnvelopeModulator ();
        final double cents = modulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        if (Math.abs (cents) < 1 || !modulator.getSource ().isSet ())
            return;
        // Use the smallest range since the levels have a higher resolution then
        final int depth = Math.clamp ((long) Math.ceil (Math.abs (cents) * 64.0 / (MAX_LEVEL * Ex5Laws.PITCH_LEVEL_CENTS)), 1, 127);
        this.set (38, depth);
        this.writeEnvelope (modulator.getSource (), 32, 39, Math.clamp (cents * 64.0 / (depth * Ex5Laws.PITCH_LEVEL_CENTS), -MAX_LEVEL, MAX_LEVEL));
    }


    /**
     * Write the levels and times of the pitch or filter envelope.
     *
     * @param envelope The envelope
     * @param levelOffset The offset of the levels
     * @param timeOffset The offset of the times
     * @param steps The number of steps of the highest level
     */
    private void writeEnvelope (final IEnvelope envelope, final int levelOffset, final int timeOffset, final double steps)
    {
        final double attackTime = Math.max (0, envelope.getAttackTime ());
        final double delayTime = Math.max (0, envelope.getDelayTime ());
        final double holdTime = Math.max (0, envelope.getHoldTime ());
        final double decayTime = Math.max (0, envelope.getDecayTime ());
        final int attack = toLevel (envelope.getHoldLevel (), 1, steps);
        final int start = attackTime < 0.001 && delayTime == 0 ? attack : toLevel (envelope.getStartLevel (), 0, steps);
        final int sustain = toLevel (envelope.getSustainLevel (), 1, steps);
        final int release = toLevel (envelope.getEndLevel (), 0, steps);

        // The start level is kept for the delay, decay 1 keeps the attack level for the hold time
        this.set (levelOffset, start);
        this.set (timeOffset, Ex5Laws.timeToValue (delayTime));
        this.set (levelOffset + 1, attack);
        this.set (timeOffset + 1, Ex5Laws.timeToValue (attackTime));
        this.set (levelOffset + 2, holdTime > 0 ? attack : sustain);
        this.set (timeOffset + 2, Ex5Laws.timeToValue (holdTime > 0 ? holdTime : decayTime));
        this.set (levelOffset + 3, sustain);
        this.set (timeOffset + 3, holdTime > 0 ? Ex5Laws.timeToValue (decayTime) : 0);
        this.set (levelOffset + 4, release);
        this.set (timeOffset + 4, Ex5Laws.timeToValue (Math.max (0, envelope.getReleaseTime ())));
        this.set (levelOffset + 5, release);
    }


    /**
     * Write LFO 1. It modulates the pitch, the amplitude and the cutoff with their own depths; its
     * settings are taken from the first of these modulations which is used.
     *
     * @param filter The filter, if any
     */
    private void writeLfo (final Optional<IFilter> filter)
    {
        final ILfoModulator pitchModulator = this.zone.getPitchLfoModulator ();
        final ILfoModulator amplitudeModulator = this.zone.getAmplitudeLfoModulator ();
        final double pitchCents = pitchModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final double amplitudeDb = amplitudeModulator.getDepth () * ILfoModulator.MAX_VOLUME_DEPTH;
        final double cutoffCents = filter.isPresent () ? filter.get ().getCutoffLfoModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH : 0;
        final int pitchDepth = Ex5Laws.centsToLfoDepth (Math.abs (pitchCents));
        final int amplitudeDepth = Math.clamp (Math.round (Math.abs (amplitudeDb) * 2.0 / Ex5Laws.LFO_AMPLITUDE_DB), 0, 127);
        final int cutoffDepth = Math.clamp (Math.round (Math.abs (cutoffCents) * 2.0 / Ex5Laws.LFO_CUTOFF_CENTS), 0, 127);

        final ILfo lfo;
        if (pitchDepth > 0 && pitchModulator.getSource ().isSet ())
            lfo = pitchModulator.getSource ();
        else if (amplitudeDepth > 0 && amplitudeModulator.getSource ().isSet ())
            lfo = amplitudeModulator.getSource ();
        else if (cutoffDepth > 0 && filter.isPresent () && filter.get ().getCutoffLfoModulator ().getSource ().isSet ())
            lfo = filter.get ().getCutoffLfoModulator ().getSource ();
        else
            return;

        final int wave = switch (lfo.getWaveform ())
        {
            case SAWTOOTH_UP, SAWTOOTH_DOWN -> 0;
            case SQUARE -> 2;
            case RANDOM -> 3;
            default -> 1;
        };
        // A falling saw is a rising one with an inverted depth
        final boolean isInverted = lfo.getWaveform () == LfoWaveform.SAWTOOTH_DOWN;
        this.set (17, wave << 6 | Ex5Laws.lfoRateToSpeed (lfo.getRate ()));
        this.set (18, pitchDepth);
        this.set (19, amplitudeDepth | (pitchDepth > 0 && pitchCents < 0 != isInverted ? FLAG_INVERT : 0));
        this.set (20, cutoffDepth | (cutoffDepth > 0 && cutoffCents < 0 != isInverted ? FLAG_INVERT : 0));
        this.set (21, lfo.isKeySync () ? FLAG_KEY_SYNC : 0);
    }


    /**
     * Test if a filter is always open, also if its cutoff is modulated.
     *
     * @param filter The filter
     * @return True if the filter is open
     */
    private boolean isOpen (final IFilter filter)
    {
        final double centsLow = getKeyCents (filter, this.keyLow);
        final double centsHigh = getKeyCents (filter, this.keyHigh);
        final double velocityCents = filter.getCutoffVelocityModulator ().getDepth () * IFilter.MAX_VELOCITY_CUTOFF_DEPTH;
        final double envelopeCents = filter.getCutoffEnvelopeModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final double lfoCents = Math.abs (filter.getCutoffLfoModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH);
        return switch (filter.getType ())
        {
            case LOW_PASS, BAND_REJECTION -> addCents (filter.getCutoff (), Math.min (0, envelopeCents) - lfoCents + Math.min (centsLow, centsHigh) + Math.min (0, velocityCents)) >= OPEN_LOW_PASS;
            case HIGH_PASS -> addCents (filter.getCutoff (), Math.max (0, envelopeCents) + lfoCents + Math.max (centsLow, centsHigh) + Math.max (0, velocityCents)) <= OPEN_HIGH_PASS;
            case BAND_PASS -> false;
        };
    }


    /**
     * Write the filter with its envelope and modulations. The LFO must already be written.
     *
     * @param filter The filter
     * @param centerKey The key at which the cutoff matches exactly
     */
    private void writeFilter (final IFilter filter, final double centerKey)
    {
        final int poles = filter.getPoles ();
        final boolean isLowPass = filter.getType () == FilterType.LOW_PASS;
        final int type = switch (filter.getType ())
        {
            case LOW_PASS -> switch (poles)
            {
                case 0, 1 -> FILTER_LOW_PASS_6;
                case 2 -> FILTER_LOW_PASS_12;
                case 3 -> FILTER_LOW_PASS_18;
                default -> FILTER_LOW_PASS_24;
            };
            case HIGH_PASS -> FILTER_HIGH_PASS;
            case BAND_PASS -> FILTER_BAND_PASS;
            case BAND_REJECTION -> FILTER_BAND_REJECT;
        };
        final int resonance = type == FILTER_LOW_PASS_6 ? -1 : Ex5Laws.levelToResonance (filter.getResonance ());

        // One step of the velocity sensitivity are 1.4 coefficients for each velocity
        final double velocityDepth = Ex5Laws.centsToCoefficients (filter.getCutoffVelocityModulator ().getDepth () * IFilter.MAX_VELOCITY_CUTOFF_DEPTH) / 127.0;
        final int velocitySensitivity = Math.clamp (Math.round (velocityDepth / 1.4), -Ex5Laws.CENTER_SENSITIVITY, Ex5Laws.CENTER_SENSITIVITY);

        // The highest frequency is limited but an envelope might lower it
        final double frequency = addCents (filter.getCutoff (), getKeyCents (filter, centerKey));
        final int filterPoles = isLowPass ? Math.clamp (poles, 1, 4) : 2;
        final int maximum = Ex5Laws.getMaximumCoefficient (resonance);
        final double maximumFrequency = isLowPass ? Ex5Laws.getLowPassFrequency (maximum, filterPoles, Ex5Laws.getQuality (resonance)) : Ex5Laws.coefficientToFrequency (maximum);
        double coefficient = frequency > maximumFrequency ? maximum + Ex5Laws.centsToCoefficients (1200.0 * Math.log (frequency / maximumFrequency) / Math.log (2)) : Ex5Laws.frequencyToCoefficient (frequency, isLowPass, filterPoles, resonance);
        // 100% key tracking are 64 steps, the cutoff is the one of the center key of the device
        final int keyTracking = this.isDrum ? 0 : Math.clamp (Math.round (filter.getCutoffKeyTracking () * 64.0), -64, 63);
        coefficient += keyTracking * (Ex5Laws.CENTER_KEY - centerKey) / 3.0;
        coefficient += (velocityDepth - velocitySensitivity * 1.4) * CENTER_VELOCITY;
        final double lowest = Ex5Laws.cutoffToCoefficient (0);
        final double cutoffValue = (coefficient - lowest) / (Ex5Laws.cutoffToCoefficient (1) - lowest);
        // Do not close a filter which is as open as possible
        final int cutoff = (int) (frequency > maximumFrequency * 0.99 ? Math.ceil (cutoffValue) : Math.round (cutoffValue));

        // The levels of the filter envelope are 16 coefficients with a depth of 64
        final IEnvelopeModulator modulator = filter.getCutoffEnvelopeModulator ();
        final double envelopeDepth = Ex5Laws.centsToCoefficients (modulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH);
        final boolean hasEnvelope = Math.abs (envelopeDepth) >= 1 && modulator.getSource ().isSet ();
        int depth = 0;
        if (hasEnvelope)
        {
            depth = Math.clamp ((long) Math.ceil (Math.abs (envelopeDepth) * 4.0 / MAX_LEVEL), 1, 63);
            this.writeEnvelope (modulator.getSource (), 74, 80, Math.clamp (Math.abs (envelopeDepth) * 4.0 / depth, 0, MAX_LEVEL));
            if (envelopeDepth < 0)
                depth = -depth;
        }

        final int flags = (hasEnvelope ? FLAG_ENVELOPE : 0) | ((this.get (20) & 0x7F) > 0 ? FLAG_LFO : 0);
        for (final int offset: new int []
        {
            FILTER_1,
            FILTER_2
        })
        {
            this.set (offset + 1, Math.clamp (cutoff, 0, 255));
            // The cutoff ends at 224Hz, lower ones can only be reached with the cutoff scaling
            if (cutoff < 0 && !this.isDrum)
                this.setAll (offset + 7, 4, Math.max (0, 128 + cutoff));
            this.set (offset + 11, Ex5Laws.CENTER + keyTracking);
            this.set (offset + 12, Ex5Laws.CENTER_SENSITIVITY << 4 | Ex5Laws.CENTER_SENSITIVITY + velocitySensitivity);
            this.set (offset + 14, Ex5Laws.CENTER + depth);
        }

        final int resonanceFlag = resonance < 0 ? 0 : FLAG_RESONANCE;
        this.set (FILTER_1, type | flags | resonanceFlag);
        final boolean isHighPass24 = type == FILTER_HIGH_PASS && poles > 2;
        if (type >= FILTER_LOW_PASS_24 || isHighPass24)
        {
            // Both filters are in series, only the first one has a resonance. The first attenuation
            // is
            // the one of the unfiltered signal
            this.set (FILTER_2, (isHighPass24 ? FILTER_HIGH_PASS : 0) | flags);
            this.set (FILTER_1 + 2, Ex5Laws.MAX_ATTENUATION);
            this.set (FILTER_2 + 2, 0);
            this.set (73, Math.max (0, resonance));
        }
        else
        {
            // Both filters are parallel but the second one is not audible
            this.set (FILTER_2, flags);
            this.set (73, FLAG_PARALLEL | Math.max (0, resonance));
        }
    }


    /**
     * Get the change of the cutoff which the key tracking of a filter causes at a key.
     *
     * @param filter The filter
     * @param key The key
     * @return The change in cents
     */
    private static double getKeyCents (final IFilter filter, final double key)
    {
        return filter.getCutoffKeyTracking () * 100.0 * (key - Ex5Laws.CENTER_KEY);
    }


    /**
     * Change a frequency.
     *
     * @param frequency The frequency
     * @param cents The change in cents
     * @return The changed frequency
     */
    private static double addCents (final double frequency, final double cents)
    {
        return frequency * Math.pow (2, cents / 1200.0);
    }


    /**
     * Convert an amplitude to an attenuation.
     *
     * @param amplitude The amplitude 0..1
     * @return The attenuation, silence below -60dB
     */
    private static int toAttenuation (final double amplitude)
    {
        final double dB = amplitude <= 0 ? Ex5Laws.DB_RANGE : -20.0 * Math.log10 (Math.min (1, amplitude));
        return dB >= Ex5Laws.DB_RANGE ? Ex5Laws.MAX_ATTENUATION : Ex5Laws.dbToAttenuation (dB);
    }


    /**
     * Convert a level of the pitch or filter envelope.
     *
     * @param level The level (0..1), negative if it is not set
     * @param defaultLevel The level to use if it is not set
     * @param steps The number of steps of the level 1
     * @return The level of the device, 128 is the center
     */
    private static int toLevel (final double level, final double defaultLevel, final double steps)
    {
        return 128 + (int) Math.round ((level < 0 ? defaultLevel : Math.min (level, 1)) * steps);
    }


    /**
     * Limit a time value.
     *
     * @param value The value
     * @return The value 0..127
     */
    private static int limitTime (final int value)
    {
        return Math.clamp (value, 0, 127);
    }


    /**
     * Write 4 break points which divide a key range into equal parts.
     *
     * @param offset The offset of the first one
     * @param lowestKey The lowest key
     * @param highestKey The highest key
     */
    private void writeBreakPoints (final int offset, final int lowestKey, final int highestKey)
    {
        for (int i = 0; i < 4; i++)
            this.set (offset + i, lowestKey + Math.round ((highestKey - lowestKey) * i / 3.0f));
    }


    /**
     * Get a parameter.
     *
     * @param offset The offset, see the format description
     * @return The unsigned value
     */
    private int get (final int offset)
    {
        return this.data[offset] & 0xFF;
    }


    /**
     * Set a parameter.
     *
     * @param offset The offset, see the format description
     * @param value The value
     */
    private void set (final int offset, final int value)
    {
        this.data[offset] = (byte) value;
    }


    /**
     * Set several parameters to the same value.
     *
     * @param offset The offset of the first one
     * @param count The number of parameters
     * @param value The value
     */
    private void setAll (final int offset, final int count, final int value)
    {
        for (int i = 0; i < count; i++)
            this.set (offset + i, value);
    }
}
