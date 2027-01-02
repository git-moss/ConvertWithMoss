// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.nio.ByteBuffer;

import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;


/**
 * The LFO of a pad or keygroup of an Akai MPC5000 program.
 *
 * @param waveform The index of the waveform, see getLfoWaveform
 * @param shape Changes a triangle into a saw if it is not 0
 * @param rate The speed in the range of [0..1]
 * @param sync 0 if the LFO is not synchronized to the tempo
 * @param pitch The amount of the pitch modulation in the range of [0..1]
 * @param cutoff The amount of the filter cutoff modulation in the range of [0..1]
 * @param level The amount of the level modulation in the range of [0..1]
 * @param panning The amount of the panorama modulation in the range of [0..1]
 * @param wheelShare The share of the amounts which is controlled by the modulation wheel in the
 *            range of [0..1], always 0 for pads
 *
 * @author Jürgen Moßgraber
 */
public record AkaiMPC5000Lfo (int waveform, double shape, double rate, int sync, double pitch, double cutoff, double level, double panning, double wheelShare)
{
    /** The LFO of an unused pad or keygroup. */
    static final AkaiMPC5000Lfo DEFAULT = new AkaiMPC5000Lfo (0, 0, 0, 0, 0, 0, 0, 0, 0);

    private static final int WAVEFORM_TRIANGLE = 0;
    private static final int WAVEFORM_SQUARE = 1;
    private static final int WAVEFORM_SINE = 2;
    private static final int WAVEFORM_NOISE = 3;
    private static final int WAVEFORM_RANDOM = 4;


    /**
     * Write the parameters of the oscillator. The amounts are stored in the modulations of the pad.
     *
     * @param data The data of the program
     * @param offset The offset of the LFO
     */
    void write (final ByteBuffer data, final int offset)
    {
        data.put (offset, (byte) this.waveform);
        data.putFloat (offset + 0x10, (float) this.rate);
        data.putFloat (offset + 0x14, (float) this.shape);
        data.putInt (offset + 0x18, this.sync);
    }


    /**
     * Check if the LFO modulates a destination which can be converted.
     *
     * @return True if the pitch, the cutoff or the level is modulated
     */
    public boolean isActive ()
    {
        return this.pitch > 0 || this.cutoff > 0 || this.level > 0;
    }


    /**
     * Get the waveform.
     *
     * @return The waveform
     */
    public LfoWaveform getLfoWaveform ()
    {
        return switch (this.waveform)
        {
            case WAVEFORM_SQUARE -> LfoWaveform.SQUARE;
            case WAVEFORM_SINE -> LfoWaveform.SINE;
            case WAVEFORM_NOISE, WAVEFORM_RANDOM -> LfoWaveform.RANDOM;
            // Only positive values of the shape are confirmed
            default -> this.shape > 0 ? LfoWaveform.SAWTOOTH_UP : LfoWaveform.TRIANGLE;
        };
    }


    /**
     * Get the index of a waveform. Both saw waveforms are based on the triangle.
     *
     * @param waveform The waveform
     * @return The index
     */
    static int getWaveformIndex (final LfoWaveform waveform)
    {
        return switch (waveform)
        {
            case SQUARE -> WAVEFORM_SQUARE;
            case SINE -> WAVEFORM_SINE;
            case RANDOM -> WAVEFORM_RANDOM;
            default -> WAVEFORM_TRIANGLE;
        };
    }
}
