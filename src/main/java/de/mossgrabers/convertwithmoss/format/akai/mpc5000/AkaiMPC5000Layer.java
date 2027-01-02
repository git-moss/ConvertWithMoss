// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;


/**
 * A sample layer of an Akai MPC5000 pad or keygroup.
 *
 * @param sampleName The name of the sample without the file ending, empty if the layer is not used
 * @param velocityLow The lowest velocity
 * @param velocityHigh The highest velocity
 * @param isOneShot True if the sample is always played up to its end, otherwise as long as the note
 *            is held
 * @param tuning The tuning in semitones incl. the cents as the fraction
 * @param level The level in the range of [0..1]
 * @param panning The panning in the range of [0..1], 0.5 is the center
 * @param isKeyTracking True if the pitch follows the key, only used in keygroups
 * @param rootKey The root key or -1 if it is the one which is stored in the sample, only used in
 *            keygroups
 *
 * @author Jürgen Moßgraber
 */
public record AkaiMPC5000Layer (String sampleName, int velocityLow, int velocityHigh, boolean isOneShot, double tuning, double level, double panning, boolean isKeyTracking, int rootKey)
{
    private static final int NAME_LENGTH = 32;


    /**
     * Read a layer.
     *
     * @param data The data of the program
     * @param offset The offset of the layer
     * @return The layer
     */
    static AkaiMPC5000Layer read (final ByteBuffer data, final int offset)
    {
        final int velocityHigh = Byte.toUnsignedInt (data.get (offset + 0x01));
        final boolean isOneShot = data.get (offset + 0x02) == 0;
        final int velocityLow = Byte.toUnsignedInt (data.get (offset + 0x03));

        final byte [] nameData = new byte [NAME_LENGTH];
        data.get (offset + 0x24, nameData);
        int length = 0;
        while (length < NAME_LENGTH && nameData[length] != 0)
            length++;
        final String sampleName = new String (nameData, 0, length, StandardCharsets.ISO_8859_1).trim ();

        final double tuning = data.get (offset + 0x44) + data.get (offset + 0x45) / 100.0;
        final double level = data.getFloat (offset + 0x48);
        final double panning = data.getFloat (offset + 0x4C);

        final boolean isKeyTracking = data.get (offset + 0x56) != 0;
        // 0xFF is 'AS SAMPLE'
        final int rootKey = data.get (offset + 0x57);

        return new AkaiMPC5000Layer (sampleName, velocityLow, velocityHigh, isOneShot, tuning, level, panning, isKeyTracking, rootKey);
    }


    /**
     * Create a layer without a sample which has the settings of an unused layer.
     *
     * @param isKeygroup True if it is the layer of a keygroup otherwise of a pad
     * @return The layer
     */
    static AkaiMPC5000Layer createUnused (final boolean isKeygroup)
    {
        return new AkaiMPC5000Layer ("", 0, 127, !isKeygroup, 0, 1, 0.5, isKeygroup, -1);
    }


    /**
     * Write the layer.
     *
     * @param data The data of the program
     * @param offset The offset of the layer
     * @param isKeygroup True if it is the layer of a keygroup otherwise of a pad
     */
    void write (final ByteBuffer data, final int offset, final boolean isKeygroup)
    {
        data.put (offset, (byte) 1);
        data.put (offset + 0x01, (byte) this.velocityHigh);
        data.put (offset + 0x02, (byte) (this.isOneShot ? 0 : 1));
        data.put (offset + 0x03, (byte) this.velocityLow);

        final byte [] nameData = this.sampleName.getBytes (StandardCharsets.ISO_8859_1);
        data.put (offset + 0x24, nameData, 0, Math.min (nameData.length, NAME_LENGTH));

        final int semitones = (int) Math.round (this.tuning);
        data.put (offset + 0x44, (byte) semitones);
        data.put (offset + 0x45, (byte) Math.round ((this.tuning - semitones) * 100.0));
        data.putFloat (offset + 0x48, (float) this.level);
        data.putFloat (offset + 0x4C, (float) this.panning);

        if (isKeygroup)
        {
            data.put (offset + 0x56, (byte) (this.isKeyTracking ? 1 : 0));
            data.put (offset + 0x57, (byte) this.rootKey);
        }
    }


    /**
     * Check if a sample is assigned to the layer.
     *
     * @return True if a sample is assigned
     */
    public boolean isUsed ()
    {
        return !this.sampleName.isEmpty ();
    }
}
