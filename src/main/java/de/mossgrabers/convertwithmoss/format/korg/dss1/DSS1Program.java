// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;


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
    public static final int     PROGRAM_SIZE          = 80;
    /** The length of the name of a program. */
    public static final int     NAME_LENGTH           = 8;
    /** The number of programs in a system. */
    public static final int     NUM_PROGRAMS          = 32;

    /**
     * On a disk, the parameters of the programs start in the 2nd sector of the system. It contains
     * 10 programs, the next 2 sectors 11 each.
     */
    private static final int    PROGRAMS_IN_1ST_BLOCK = 10;
    private static final int    PROGRAMS_PER_BLOCK    = 11;
    private static final int    SECTOR_SIZE           = 1024;

    private static final int    MIX_OSC1              = 0;
    private static final int    AUTO_BEND_INTENSITY   = 2;
    private static final int    VCF_MODE              = 4;
    private static final int    VCF_EG_POLARITY       = 5;
    private static final int    VCF_CUTOFF            = 6;
    private static final int    VCF_EG_INTENSITY      = 7;
    private static final int    VCF_RESONANCE         = 8;
    private static final int    VCF_KEYBOARD_TRACKING = 9;
    private static final int    VCF_MG_FREQUENCY      = 10;
    private static final int    VCF_EG                = 13;
    private static final int    VCA_LEVEL             = 20;
    private static final int    VCA_EG                = 21;
    private static final int    VELOCITY_CUTOFF       = 28;
    private static final int    VELOCITY_LEVEL        = 32;
    private static final int    PITCH_BEND            = 40;
    private static final int    OSC1_MULTI_SOUND      = 60;
    private static final int    OSC_SYNC              = 63;
    private static final int    OSC1_OCTAVE           = 65;
    private static final int    OSC2_DETUNE           = 67;
    private static final int    OSC2_INTERVAL         = 68;
    private static final int    OSC_MG_SELECT         = 69;
    private static final int    OSC_MG_FREQUENCY      = 70;
    private static final int    OSC_MG_INTENSITY      = 71;
    private static final int    OSC_MG_DELAY          = 72;
    private static final int    AUTO_BEND_SELECT      = 73;
    private static final int    AUTO_BEND_POLARITY    = 74;
    private static final int    AUTO_BEND_TIME        = 75;
    private static final int    VELOCITY_SWITCH       = 77;

    /** The update interval of the envelopes and the filter LFO in seconds. */
    private static final double UPDATE_INTERVAL       = 0.008004;
    /** The depths of the vibrato in steps of the pitch. */
    private static final int [] VIBRATO_DEPTHS        =
    {
        0,
        4,
        6,
        8,
        10,
        13,
        16,
        20,
        25,
        32,
        40,
        50,
        64,
        80,
        100,
        127
    };


    /**
     * Constructor.
     *
     * @param data The data which contains the program
     * @param nameOffset The offset of the name
     * @param parameterOffset The offset of the parameters
     */
    public DSS1Program (final byte [] data, final int nameOffset, final int parameterOffset)
    {
        super (new String (data, nameOffset, NAME_LENGTH, StandardCharsets.US_ASCII), data, parameterOffset, PROGRAM_SIZE, UPDATE_INTERVAL);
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
    public List<Layer> getLayers ()
    {
        if (this.get (VELOCITY_SWITCH) == 0)
            return List.of (new Layer (0, 0, 1, 127), new Layer (1, 1, 1, 127));

        // The oscillators swap their multi-sounds if a note is played hard
        final int threshold = Math.clamp (this.get (VELOCITY_SWITCH) * 4L, 2, 127);
        return List.of (new Layer (0, 0, 1, threshold - 1), new Layer (1, 1, 1, threshold - 1), new Layer (0, 1, threshold, 127), new Layer (1, 0, threshold, 127));
    }


    /** {@inheritDoc} */
    @Override
    public int getOscillatorLevel (final int oscillator)
    {
        return this.get (MIX_OSC1 + oscillator);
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
    public boolean apply (final DSS1MultiSound.Sound sound, final Layer layer)
    {
        final ISampleZone zone = sound.zone ();
        final int oscillator = layer.oscillator ();

        zone.setVelocityLow (layer.velocityLow ());
        zone.setVelocityHigh (layer.velocityHigh ());

        // 0 = 16', 1 = 8', 2 = 4'
        int transpose = 12 * (this.get (OSC1_OCTAVE + oscillator) - 1);
        if (oscillator == 1)
        {
            transpose += this.get (OSC2_INTERVAL);
            zone.setTuning (zone.getTuning () + this.get (OSC2_DETUNE) / PITCH_STEPS);
        }
        if (!transpose (zone, transpose))
            return false;
        zone.setGain (zone.getGain () + DSS1MultiSound.levelToGain (this.getOscillatorLevel (oscillator), 100) + DSS1MultiSound.levelToGain (this.get (VCA_LEVEL), 63));
        setBendRange (zone, this.get (PITCH_BEND));

        this.applyVelocity (zone, VELOCITY_LEVEL);
        zone.getAmplitudeEnvelopeModulator ().setDepth (1);
        this.fillEnvelope (zone.getAmplitudeEnvelopeModulator ().getSource (), VCA_EG);

        this.applyFilter (zone, this.get (VCF_CUTOFF) + sound.cutoffOffset (), this.get (VCF_RESONANCE) / 63.0, this.get (VCF_MODE) == 0 ? 2 : 4, VCF_KEYBOARD_TRACKING, VELOCITY_CUTOFF, VCF_EG_POLARITY, VCF_EG_INTENSITY, VCF_EG);
        this.applyCutoffLfo (zone, LfoWaveform.TRIANGLE, VCF_MG_FREQUENCY);

        // A synchronized oscillator always has the pitch of the 1st one. For both parameters: 0 =
        // off, 1
        // = oscillator 1, 2 = oscillator 2, 3 = both
        final int oscillatorBit = 1 << (this.isSynchronized () ? 0 : oscillator);
        if ((this.get (OSC_MG_SELECT) & oscillatorBit) != 0)
            this.applyVibrato (zone, LfoWaveform.TRIANGLE, OSC_MG_FREQUENCY, OSC_MG_DELAY, VIBRATO_DEPTHS[Math.min (this.get (OSC_MG_INTENSITY), VIBRATO_DEPTHS.length - 1)], PITCH_INTERVAL);
        if ((this.get (AUTO_BEND_SELECT) & oscillatorBit) != 0)
        {
            // 4 steps are 1 semitone, the time depends on the distance
            final int intensity = this.get (AUTO_BEND_INTENSITY);
            applyAutoBend (zone, this.get (AUTO_BEND_POLARITY), intensity / 4.0, 64.0 * intensity / this.getAutoBendRate (AUTO_BEND_TIME) * PITCH_INTERVAL);
        }
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean isSynchronized ()
    {
        return this.get (OSC_SYNC) > 0;
    }


    /**
     * Transpose a zone. The transposition happens in front of the key map, therefore it also
     * selects which sample is played by a key.
     *
     * @param zone The zone
     * @param semitones The number of semitones
     * @return False if the zone is not reached by any key
     */
    private static boolean transpose (final ISampleZone zone, final int semitones)
    {
        // The lowest and highest sounds are also played by the keys outside of the range
        final int keyLow = zone.getKeyLow () == 0 ? 0 : Math.max (0, zone.getKeyLow () - semitones);
        final int keyHigh = zone.getKeyHigh () == 127 ? 127 : Math.min (127, zone.getKeyHigh () - semitones);
        if (keyLow > 127 || keyHigh < 0)
            return false;
        zone.setKeyLow (keyLow);
        zone.setKeyHigh (keyHigh);

        // Sounds which are not transposed always have the same pitch
        if (zone.getKeyTracking () > 0)
        {
            final int root = zone.getKeyRoot () - semitones;
            final int limitedRoot = Math.clamp (root, 0, 127);
            zone.setKeyRoot (limitedRoot);
            zone.setTuning (zone.getTuning () + limitedRoot - root);
        }
        return true;
    }
}
