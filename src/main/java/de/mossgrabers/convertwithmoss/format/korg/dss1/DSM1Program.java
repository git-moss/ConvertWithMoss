// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;


/**
 * A program of the Korg DSM-1, which plays 1 multi-sound. The parameters are stored in the order of
 * the MIDI system exclusive documentation.
 *
 * @author Jürgen Moßgraber
 */
public class DSM1Program extends AbstractDSSProgram
{
    /** The size of the parameters of a program. */
    public static final int  PROGRAM_SIZE          = 48;

    private static final int NAME_LENGTH           = 8;

    private static final int MULTI_SOUND           = 0;
    private static final int TUNE                  = 1;
    private static final int VCF_CUTOFF            = 10;
    private static final int VCF_KEYBOARD_TRACKING = 11;
    private static final int VCF_EG_POLARITY       = 12;
    private static final int VCF_EG_INTENSITY      = 13;
    private static final int VCF_EG                = 14;
    private static final int VELOCITY_CUTOFF       = 23;
    private static final int TOTAL_LEVEL           = 30;
    private static final int VCA_EG                = 31;
    private static final int VELOCITY_LEVEL        = 41;
    private static final int PITCH_BEND            = 46;


    /**
     * Constructor.
     *
     * @param data The data which contains the program
     * @param nameOffset The offset of the name
     * @param parameterOffset The offset of the parameters
     */
    public DSM1Program (final byte [] data, final int nameOffset, final int parameterOffset)
    {
        super (new String (data, nameOffset, NAME_LENGTH, StandardCharsets.US_ASCII), data, parameterOffset, PROGRAM_SIZE);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isAudible ()
    {
        return this.get (TOTAL_LEVEL) > 0;
    }


    /** {@inheritDoc} */
    @Override
    public int getNumberOfOscillators ()
    {
        return 1;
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
    public void apply (final DSS1MultiSound.Sound sound, final int oscillator)
    {
        final ISampleZone zone = sound.zone ();

        // The values 0..64 are -32..32, which is 1 semitone
        zone.setTuning (zone.getTuning () + (this.get (TUNE) - 32) / 32.0);
        zone.setGain (zone.getGain () + DSS1MultiSound.levelToGain (this.get (TOTAL_LEVEL), 63));
        setBendRange (zone, this.get (PITCH_BEND));

        zone.getAmplitudeVelocityModulator ().setDepth (Math.min (this.get (VELOCITY_LEVEL) / 63.0, 1));
        zone.getAmplitudeEnvelopeModulator ().setDepth (1);
        this.fillEnvelope (zone.getAmplitudeEnvelopeModulator ().getSource (), VCA_EG);

        // The filter has no resonance, the number of poles is not documented
        this.applyFilter (zone, this.get (VCF_CUTOFF) * sound.relativeCutoff (), 0, 4, VCF_KEYBOARD_TRACKING, VELOCITY_CUTOFF, VCF_EG_POLARITY, VCF_EG_INTENSITY, VCF_EG);
    }
}
