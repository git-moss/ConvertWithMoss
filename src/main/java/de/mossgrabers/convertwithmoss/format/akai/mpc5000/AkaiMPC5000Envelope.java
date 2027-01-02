// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.nio.ByteBuffer;


/**
 * An envelope of an Akai MPC5000 pad or keygroup. All values are in the range of [0..1], which the
 * device displays as [0..100].
 *
 * @param delay The time before the envelope starts
 * @param attack The attack time
 * @param decay The decay time
 * @param sustainLevel The sustain level
 * @param sustainDecay The time in which the sustain level drops to 0, 1 holds the sustain level
 * @param release The release time
 *
 * @author Jürgen Moßgraber
 */
public record AkaiMPC5000Envelope (double delay, double attack, double decay, double sustainLevel, double sustainDecay, double release)
{
    /** The envelope of an unused pad or keygroup. */
    static final AkaiMPC5000Envelope DEFAULT = new AkaiMPC5000Envelope (0, 0, 0, 1, 1, 0.5);


    /**
     * Read an envelope.
     *
     * @param data The data of the program
     * @param offset The offset of the envelope
     * @return The envelope
     */
    static AkaiMPC5000Envelope read (final ByteBuffer data, final int offset)
    {
        // The first integer is always 1, the 4 values which follow the release seem to be the
        // curves but are identical in all files
        return new AkaiMPC5000Envelope (data.getFloat (offset + 0x04), data.getFloat (offset + 0x08), data.getFloat (offset + 0x0C), data.getFloat (offset + 0x10), data.getFloat (offset + 0x14), data.getFloat (offset + 0x18));
    }


    /**
     * Write the envelope.
     *
     * @param data The data of the program
     * @param offset The offset of the envelope
     */
    void write (final ByteBuffer data, final int offset)
    {
        data.putInt (offset, 1);
        data.putFloat (offset + 0x04, (float) this.delay);
        data.putFloat (offset + 0x08, (float) this.attack);
        data.putFloat (offset + 0x0C, (float) this.decay);
        data.putFloat (offset + 0x10, (float) this.sustainLevel);
        data.putFloat (offset + 0x14, (float) this.sustainDecay);
        data.putFloat (offset + 0x18, (float) this.release);
        // These values are identical in all known files
        data.putFloat (offset + 0x20, 0.5f);
        data.putFloat (offset + 0x24, -0.05f);
        data.putFloat (offset + 0x28, 0.5f);
        data.putFloat (offset + 0x2C, -0.05f);
    }
}
