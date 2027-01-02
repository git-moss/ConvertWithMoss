// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.tools.ui.Functions;


/**
 * An Akai MPC5000 program. There are drum programs (50s) with 64 pads and keygroup programs (50k)
 * with up to 128 keygroups. The format is described in documentation/design/AKAI_MPC5000_FORMAT.md.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiMPC5000Program
{
    /** The magic bytes '8Sp0'. */
    private static final int           MAGIC                      = 0x30705338;
    /** The characters are stored in reverse order. */
    private static final int           TYPE_DRUM                  = 0x6472756D;
    private static final int           TYPE_KEYGROUP              = 0x6B677270;

    /** The number of pads of a drum program. */
    static final int                   NUMBER_OF_PADS             = 64;
    /** The maximum number of keygroups of a keygroup program. */
    static final int                   MAX_KEYGROUPS              = 128;

    private static final int           OFFSET_PADS                = 0x50;
    private static final int           OFFSET_NUMBER_OF_KEYGROUPS = 0x52;
    private static final int           OFFSET_KEYGROUPS           = 0x114;

    private static final int           NUMBER_OF_CONTROLLERS      = 12;

    private final boolean              isKeygroupProgram;
    private final double               transpose;
    private final double               level;
    private final double               panning;
    private final List<AkaiMPC5000Pad> pads                       = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param content The content of a program file
     * @throws IOException The content is not a MPC5000 program or it is incomplete
     */
    public AkaiMPC5000Program (final byte [] content) throws IOException
    {
        if (content.length < OFFSET_KEYGROUPS)
            throw new IOException (Functions.getMessage ("IDS_MPC5000_UNKNOWN_FILE"));

        // The bytes of all 16-bit words are swapped, this includes texts and single bytes
        final ByteBuffer data = ByteBuffer.wrap (swapBytes (content)).order (ByteOrder.LITTLE_ENDIAN);

        final int type = data.getInt (0x0C);
        if (data.getInt (0) != MAGIC || type != TYPE_DRUM && type != TYPE_KEYGROUP)
            throw new IOException (Functions.getMessage ("IDS_MPC5000_UNKNOWN_FILE"));
        this.isKeygroupProgram = type == TYPE_KEYGROUP;

        // Semitones and cents, a drum program cannot be transposed
        this.transpose = this.isKeygroupProgram ? data.getShort (0x3E) + data.getShort (0x40) / 100.0 : 0;
        this.level = data.getFloat (0x48);
        this.panning = data.getFloat (0x4C);

        // All 128 keygroups are always present, the unused ones can contain the remains of deleted
        // keygroups
        final int numberOfPads = this.isKeygroupProgram ? Short.toUnsignedInt (data.getShort (OFFSET_NUMBER_OF_KEYGROUPS)) : NUMBER_OF_PADS;
        final int offset = this.isKeygroupProgram ? OFFSET_KEYGROUPS : OFFSET_PADS;
        final int size = this.isKeygroupProgram ? AkaiMPC5000Pad.KEYGROUP_SIZE : AkaiMPC5000Pad.PAD_SIZE;
        if (numberOfPads > MAX_KEYGROUPS || offset + numberOfPads * size > content.length)
            throw new IOException (Functions.getMessage ("IDS_MPC5000_BROKEN_FILE"));

        for (int i = 0; i < numberOfPads; i++)
            this.pads.add (new AkaiMPC5000Pad (data, offset + i * size, this.isKeygroupProgram));
    }


    /**
     * Constructor.
     *
     * @param isKeygroupProgram True for a keygroup program otherwise a drum program
     * @param pads The keygroups or pads, maximum 128 or 64
     */
    public AkaiMPC5000Program (final boolean isKeygroupProgram, final List<AkaiMPC5000Pad> pads)
    {
        this.isKeygroupProgram = isKeygroupProgram;
        this.transpose = 0;
        this.level = 1;
        this.panning = 0.5;
        this.pads.addAll (pads);
    }


    /**
     * Create the content of a program file. All values which are unknown are set to the ones which
     * are identical in the files which were stored on a device.
     *
     * @return The content
     */
    public byte [] createContent ()
    {
        final int numberOfPads = this.isKeygroupProgram ? MAX_KEYGROUPS : NUMBER_OF_PADS;
        final int offset = this.isKeygroupProgram ? OFFSET_KEYGROUPS : OFFSET_PADS;
        final int padSize = this.isKeygroupProgram ? AkaiMPC5000Pad.KEYGROUP_SIZE : AkaiMPC5000Pad.PAD_SIZE;
        // The controllers are in front of the keygroups but behind the pads
        final int endOfPads = offset + numberOfPads * padSize;
        final int fileSize = this.isKeygroupProgram ? endOfPads : endOfPads + OFFSET_KEYGROUPS - OFFSET_NUMBER_OF_KEYGROUPS + 2;
        final int controllersOffset = this.isKeygroupProgram ? OFFSET_PADS + 4 : endOfPads + 4;

        final ByteBuffer data = ByteBuffer.allocate (fileSize).order (ByteOrder.LITTLE_ENDIAN);
        data.putInt (0x00, MAGIC);
        final int chunkSize = fileSize - 8;
        data.putShort (0x04, (short) (chunkSize >> 16));
        data.putShort (0x06, (short) chunkSize);
        data.putShort (0x08, (short) 4);
        data.putShort (0x0A, (short) 18);
        data.putInt (0x0C, this.isKeygroupProgram ? TYPE_KEYGROUP : TYPE_DRUM);
        data.putShort (0x10, (short) 29);
        data.putShort (0x12, (short) 14);
        data.putShort (0x14, (short) 11);
        data.putShort (0x16, (short) 4);
        data.putShort (0x20, (short) (this.isKeygroupProgram ? 0x241 : 0x210));
        data.putShort (0x36, (short) 0x23);
        data.putShort (0x3C, (short) 0x23C);
        data.putShort (0x42, (short) 0x100);
        final int cents = (int) Math.round (this.transpose * 100.0);
        data.putShort (0x3E, (short) (cents / 100));
        data.putShort (0x40, (short) (cents % 100));
        data.putFloat (0x48, (float) this.level);
        data.putFloat (0x4C, (float) this.panning);
        if (this.isKeygroupProgram)
            data.putShort (OFFSET_NUMBER_OF_KEYGROUPS, (short) this.pads.size ());

        for (int i = 0; i < NUMBER_OF_CONTROLLERS; i++)
        {
            final int controllerOffset = controllersOffset + i * 16;
            data.putInt (controllerOffset + 0x04, 1);
            data.putInt (controllerOffset + 0x08, 1);
            data.putInt (controllerOffset + 0x0C, 0x7888);
        }

        // All 128 keygroups are always present
        for (int i = 0; i < numberOfPads; i++)
        {
            final AkaiMPC5000Pad pad = i < this.pads.size () ? this.pads.get (i) : AkaiMPC5000Pad.createUnused (0, 127);
            pad.write (data, offset + i * padSize, i, this.isKeygroupProgram);
        }

        return swapBytes (data.array ());
    }


    /**
     * Swap the bytes of all 16-bit words.
     *
     * @param content The content to swap
     * @return The swapped content
     */
    private static byte [] swapBytes (final byte [] content)
    {
        final byte [] swapped = new byte [content.length];
        for (int i = 0; i + 1 < content.length; i += 2)
        {
            swapped[i] = content[i + 1];
            swapped[i + 1] = content[i];
        }
        return swapped;
    }


    /**
     * Check for the type of the program.
     *
     * @return True if it is a keygroup program otherwise it is a drum program
     */
    public boolean isKeygroupProgram ()
    {
        return this.isKeygroupProgram;
    }


    /**
     * Get the transposition of a keygroup program incl. its tuning.
     *
     * @return The transposition in semitones, always 0 for a drum program
     */
    public double getTranspose ()
    {
        return this.transpose;
    }


    /**
     * Get the level.
     *
     * @return The level in the range of [0..1]
     */
    public double getLevel ()
    {
        return this.level;
    }


    /**
     * Get the panning.
     *
     * @return The panning in the range of [0..1], 0.5 is the center
     */
    public double getPanning ()
    {
        return this.panning;
    }


    /**
     * Get all pads or keygroups.
     *
     * @return The 64 pads of a drum program or the used keygroups of a keygroup program
     */
    public List<AkaiMPC5000Pad> getPads ()
    {
        return this.pads;
    }
}
