// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;


/**
 * A program of the Korg DSM-1, which plays 1 multi-sound. The parameters are stored in the order of
 * the MIDI system exclusive documentation.
 *
 * @author Jürgen Moßgraber
 */
public class DSM1Program extends AbstractDSSProgram
{
    /** The size of the parameters of a program. */
    public static final int          PROGRAM_SIZE          = 48;

    private static final int         NAME_LENGTH           = 8;

    private static final int         MULTI_SOUND           = 0;
    private static final int         TUNE                  = 1;
    private static final int         OSC_MG_FREQUENCY      = 2;
    private static final int         OSC_MG_DELAY          = 3;
    private static final int         OSC_MG_INTENSITY      = 4;
    private static final int         AUTO_BEND_POLARITY    = 6;
    private static final int         AUTO_BEND_TIME        = 7;
    private static final int         AUTO_BEND_INTENSITY   = 8;
    private static final int         AUTO_BEND_VELOCITY    = 9;
    private static final int         VCF_CUTOFF            = 10;
    private static final int         VCF_KEYBOARD_TRACKING = 11;
    private static final int         VCF_EG_POLARITY       = 12;
    private static final int         VCF_EG_INTENSITY      = 13;
    private static final int         VCF_EG                = 14;
    private static final int         VCF_MG_FREQUENCY      = 20;
    private static final int         VELOCITY_CUTOFF       = 23;
    private static final int         TOTAL_LEVEL           = 30;
    private static final int         VCA_EG                = 31;
    private static final int         VELOCITY_LEVEL        = 41;
    private static final int         VCF_MG_WAVEFORM       = 43;
    private static final int         PITCH_BEND            = 46;
    private static final int         OSC_MG_WAVEFORM       = 47;

    /** The update interval of the envelopes and the filter LFO in seconds. */
    private static final double      UPDATE_INTERVAL       = 0.0099;
    /** The update interval of the pitch in seconds, 20 x 200 x 20 cycles of (presumably) 4 MHz. */
    private static final double      VOICE_INTERVAL        = 0.02;
    /** The steps of the pitch for each step of the vibrato intensity. */
    private static final double      VIBRATO_STEPS         = 2;
    /** The influence of the velocity on the auto bend is calculated for this velocity. */
    private static final int         BEND_VELOCITY         = 100;

    /** There is only one oscillator. */
    private static final List<Layer> LAYERS                = Collections.singletonList (new Layer (0, 0, 1, 127));


    /**
     * Constructor.
     *
     * @param data The data which contains the program
     * @param nameOffset The offset of the name
     * @param parameterOffset The offset of the parameters
     */
    public DSM1Program (final byte [] data, final int nameOffset, final int parameterOffset)
    {
        super (new String (data, nameOffset, NAME_LENGTH, StandardCharsets.US_ASCII), data, parameterOffset, PROGRAM_SIZE, UPDATE_INTERVAL);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isAudible ()
    {
        return this.get (TOTAL_LEVEL) > 0;
    }


    /** {@inheritDoc} */
    @Override
    public List<Layer> getLayers ()
    {
        return LAYERS;
    }


    /** {@inheritDoc} */
    @Override
    public boolean isSynchronized ()
    {
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public int getOscillatorLevel (final int oscillator)
    {
        return 100;
    }


    /**
     * Get the index of the multi-sound.
     *
     * @param oscillator Not used
     * @return Bits 4-5 are the bank, bits 0-3 the index of the multi-sound in the bank
     */
    @Override
    public int getMultiSoundIndex (final int oscillator)
    {
        return this.get (MULTI_SOUND);
    }


    /** {@inheritDoc} */
    @Override
    public String createKey (final String [] multiSounds)
    {
        return this.getName () + Arrays.toString (this.parameters);
    }


    /** {@inheritDoc} */
    @Override
    public boolean apply (final DSS1MultiSound.Sound sound, final Layer layer)
    {
        final ISampleZone zone = sound.zone ();

        // The values 0..64 are -32..32, which is 1 semitone
        zone.setTuning (zone.getTuning () + (this.get (TUNE) - 32) / 32.0);
        zone.setGain (zone.getGain () + DSS1MultiSound.levelToGain (this.get (TOTAL_LEVEL), 63));
        setBendRange (zone, this.get (PITCH_BEND));

        this.applyVelocity (zone, VELOCITY_LEVEL);
        zone.getAmplitudeEnvelopeModulator ().setDepth (1);
        this.fillEnvelope (zone.getAmplitudeEnvelopeModulator ().getSource (), VCA_EG);

        // The filter has no resonance, the number of poles is not documented
        this.applyFilter (zone, this.get (VCF_CUTOFF) + sound.cutoffOffset (), 0, 4, VCF_KEYBOARD_TRACKING, VELOCITY_CUTOFF, VCF_EG_POLARITY, VCF_EG_INTENSITY, VCF_EG);
        this.applyCutoffLfo (zone, this.getWaveform (VCF_MG_WAVEFORM), VCF_MG_FREQUENCY);
        this.applyVibrato (zone, this.getWaveform (OSC_MG_WAVEFORM), OSC_MG_FREQUENCY, OSC_MG_DELAY, Math.min (VIBRATO_STEPS * this.get (OSC_MG_INTENSITY), 127), VOICE_INTERVAL);

        // 16 steps are 1 semitone. In contrast to the DSS-1, the time does not depend on the
        // distance
        final double steps = Math.min (2.0 * this.get (AUTO_BEND_INTENSITY) + 4.0 * this.get (AUTO_BEND_VELOCITY) * BEND_VELOCITY / 256.0, 255);
        applyAutoBend (zone, this.get (AUTO_BEND_POLARITY), steps / 16.0, 4096.0 / this.getAutoBendRate (AUTO_BEND_TIME) * VOICE_INTERVAL);
        return true;
    }


    /**
     * Get the waveform of an LFO.
     *
     * @param index The index of the parameter
     * @return The waveform
     */
    private LfoWaveform getWaveform (final int index)
    {
        return switch (this.get (index))
        {
            case 1 -> LfoWaveform.TRIANGLE;
            case 2 -> LfoWaveform.SQUARE;
            default -> LfoWaveform.SINE;
        };
    }
}
