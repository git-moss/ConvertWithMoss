// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;


/**
 * A program of the Korg DSS-1: 2 oscillators, which play a multi-sound each, a filter and an
 * amplifier. The parameters are stored in the order of the MIDI system exclusive documentation but
 * the 2 delay times need 2 bytes, therefore all following ones are shifted.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1Program extends AbstractDSSProgram
{
    /** The size of the parameters of a program. */
    public static final int  PROGRAM_SIZE          = 80;
    /** The length of the name of a program. */
    public static final int  NAME_LENGTH           = 8;
    /** The number of programs in a system. */
    public static final int  NUM_PROGRAMS          = 32;

    /**
     * On a disk, the parameters of the programs start in the 2nd sector of the system. It contains 10
     * programs, the next 2 sectors 11 each.
     */
    private static final int PROGRAMS_IN_1ST_BLOCK = 10;
    private static final int PROGRAMS_PER_BLOCK    = 11;
    private static final int SECTOR_SIZE           = 1024;

    private static final int MIX_OSC1              = 0;
    private static final int VCF_MODE              = 4;
    private static final int VCF_EG_POLARITY       = 5;
    private static final int VCF_CUTOFF            = 6;
    private static final int VCF_EG_INTENSITY      = 7;
    private static final int VCF_RESONANCE         = 8;
    private static final int VCF_KEYBOARD_TRACKING = 9;
    private static final int VCF_EG                = 13;
    private static final int VCA_LEVEL             = 20;
    private static final int VCA_EG                = 21;
    private static final int VELOCITY_CUTOFF       = 28;
    private static final int VELOCITY_LEVEL        = 32;
    private static final int PITCH_BEND            = 40;
    private static final int OSC1_MULTI_SOUND      = 60;
    private static final int OSC1_OCTAVE           = 65;
    private static final int OSC2_DETUNE           = 67;
    private static final int OSC2_INTERVAL         = 68;
    private static final int VELOCITY_SWITCH       = 77;


    /**
     * Constructor.
     *
     * @param data The data which contains the program
     * @param nameOffset The offset of the name
     * @param parameterOffset The offset of the parameters
     */
    public DSS1Program (final byte [] data, final int nameOffset, final int parameterOffset)
    {
        super (new String (data, nameOffset, NAME_LENGTH, StandardCharsets.US_ASCII), data, parameterOffset, PROGRAM_SIZE);
    }


    /**
     * Get the offset of the parameters of a program in the file of a system on a disk.
     *
     * @param index The index of the program
     * @return The offset
     */
    public static int getDiskOffset (final int index)
    {
        if (index < PROGRAMS_IN_1ST_BLOCK)
            return SECTOR_SIZE + index * PROGRAM_SIZE;
        final int position = index - PROGRAMS_IN_1ST_BLOCK;
        return SECTOR_SIZE * (2 + position / PROGRAMS_PER_BLOCK) + position % PROGRAMS_PER_BLOCK * PROGRAM_SIZE;
    }


    /** {@inheritDoc} */
    @Override
    public boolean isAudible ()
    {
        return this.get (VCA_LEVEL) > 0;
    }


    /** {@inheritDoc} */
    @Override
    public int getNumberOfOscillators ()
    {
        return 2;
    }


    /** {@inheritDoc} */
    @Override
    public int getOscillatorLevel (final int oscillator)
    {
        return this.isVelocitySwitched () ? 100 : this.get (MIX_OSC1 + oscillator);
    }


    /** {@inheritDoc} */
    @Override
    public int getMultiSoundIndex (final int oscillator)
    {
        return this.get (OSC1_MULTI_SOUND + oscillator);
    }


    /** {@inheritDoc} */
    @Override
    public String createKey (final String [] multiSounds)
    {
        // The index depends on the system
        final byte [] copy = this.parameters.clone ();
        copy[OSC1_MULTI_SOUND] = 0;
        copy[OSC1_MULTI_SOUND + 1] = 0;
        return this.getName () + String.join ("/", multiSounds) + Arrays.toString (copy);
    }


    /** {@inheritDoc} */
    @Override
    public void apply (final DSS1MultiSound.Sound sound, final int oscillator)
    {
        final ISampleZone zone = sound.zone ();

        // 0 = 16', 1 = 8', 2 = 4'
        double tuning = zone.getTuning () + 12 * (this.get (OSC1_OCTAVE + oscillator) - 1);
        // The range of the detune parameter is not documented, assume 1 semitone as for the sounds
        if (oscillator == 1)
            tuning += this.get (OSC2_INTERVAL) + this.get (OSC2_DETUNE) / 63.0;
        zone.setTuning (tuning);
        zone.setGain (zone.getGain () + DSS1MultiSound.levelToGain (this.getOscillatorLevel (oscillator), 100) + DSS1MultiSound.levelToGain (this.get (VCA_LEVEL), 63));
        setBendRange (zone, this.get (PITCH_BEND));

        // The 1st oscillator plays the soft notes and the 2nd one the hard ones
        if (this.isVelocitySwitched ())
        {
            final int threshold = Math.clamp (this.get (VELOCITY_SWITCH) * 4L, 2, 127);
            zone.setVelocityLow (oscillator == 0 ? 1 : threshold);
            zone.setVelocityHigh (oscillator == 0 ? threshold - 1 : 127);
        }

        zone.getAmplitudeVelocityModulator ().setDepth (Math.min (this.get (VELOCITY_LEVEL) / 63.0, 1));
        zone.getAmplitudeEnvelopeModulator ().setDepth (1);
        this.fillEnvelope (zone.getAmplitudeEnvelopeModulator ().getSource (), VCA_EG);

        this.applyFilter (zone, this.get (VCF_CUTOFF) * sound.relativeCutoff (), this.get (VCF_RESONANCE) / 63.0, this.get (VCF_MODE) == 0 ? 2 : 4, VCF_KEYBOARD_TRACKING, VELOCITY_CUTOFF, VCF_EG_POLARITY, VCF_EG_INTENSITY, VCF_EG);
    }


    private boolean isVelocitySwitched ()
    {
        return this.get (VELOCITY_SWITCH) > 0;
    }
}
