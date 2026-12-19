// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s700;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.tools.ui.Functions;


/**
 * Reads the data blocks from the image of a 2.8" QuickDisk, the drive of the Akai S612 (MD280),
 * S700 and X7000, as the HxC floppy emulator and FlashFloppy store it. A QuickDisk side is one
 * spiral track, which the image holds as raw MFM cells: a 512 byte header with "QD" at byte 3, a
 * track table at 0x200 (offset and length of the track) and the cells, 8 per byte, the first cell
 * in the lowest bit.
 * <p>
 * On the track a block starts with 7 sync bytes 0x16 and the marker 0xA5. Each data bit is a clock
 * and a data cell, the bytes are written least significant bit first. A CRC-16/ARC over the bytes
 * from the marker on, including the CRC itself, gives 0. Saving a sample again may leave older
 * copies of a block on the track. See documentation/design/AKAI_S700_X7000_FORMAT.md.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiQuickDisk
{
    /** The number of sync bytes at the start of a block. */
    public static final int      NUM_SYNC_BYTES   = 7;

    private static final int     SYNC_BYTE        = 0x16;
    private static final int     MARKER_BYTE      = 0xA5;
    private static final int     HEADER_SIZE      = 0x200;
    private static final int     TRACK_TABLE_SIZE = 16;
    private static final int     CELLS_PER_BYTE   = 16;
    private static final int     CRC_POLYNOMIAL   = 0xA001;

    /** The cells of the sync bytes and the marker, without the first clock cell. */
    private static final byte [] SYNC_CELLS       = createSyncCells ();


    /**
     * Private constructor for utility class.
     */
    private AkaiQuickDisk ()
    {
        // Intentionally empty
    }


    /**
     * Test if the given data is a QuickDisk image.
     *
     * @param image The content of the file
     * @return True if it is a QuickDisk image
     */
    public static boolean isQuickDiskImage (final byte [] image)
    {
        return image.length > HEADER_SIZE + TRACK_TABLE_SIZE && image[3] == 'Q' && image[4] == 'D';
    }


    /**
     * Read all blocks on the track of a QuickDisk image. Each block starts with its sync bytes and
     * is cut to the given length or shorter, if the track ends before.
     *
     * @param image The content of the image file
     * @param maxBlockLength The number of bytes to read from each block
     * @return The blocks in the order in which they are on the track
     * @throws IOException The data is not a QuickDisk image or it contains no track
     */
    public static List<byte []> readBlocks (final byte [] image, final int maxBlockLength) throws IOException
    {
        final byte [] cells = readCells (image);
        final List<byte []> blocks = new ArrayList<> ();
        for (final Integer position: findBlocks (cells))
            blocks.add (readBytes (cells, position.intValue (), maxBlockLength));
        return blocks;
    }


    /**
     * Test the CRC of a block. The CRC covers the marker byte up to the end of the block including
     * the CRC, which then results in 0.
     *
     * @param block The block starting with its sync bytes
     * @return True if the CRC is correct
     */
    public static boolean isCrcValid (final byte [] block)
    {
        int crc = 0;
        for (int i = NUM_SYNC_BYTES; i < block.length; i++)
        {
            crc ^= block[i] & 0xFF;
            for (int bit = 0; bit < 8; bit++)
                crc = (crc & 1) == 0 ? crc >>> 1 : crc >>> 1 ^ CRC_POLYNOMIAL;
        }
        return crc == 0;
    }


    /**
     * Read the cells of the track, one cell (0 or 1) per byte in the order in which they pass the
     * head.
     *
     * @param image The content of the image file
     * @return The cells
     * @throws IOException The data is not a QuickDisk image or it contains no track
     */
    private static byte [] readCells (final byte [] image) throws IOException
    {
        if (!isQuickDiskImage (image))
            throw new IOException (Functions.getMessage ("IDS_AKAI_S700_NOT_A_QUICKDISK"));

        final int offset = readInt (image, HEADER_SIZE);
        final int length = Math.min (readInt (image, HEADER_SIZE + 4), image.length - offset);
        if (offset < HEADER_SIZE + TRACK_TABLE_SIZE || offset >= image.length || length <= 0)
            throw new IOException (Functions.getMessage ("IDS_AKAI_S700_NO_TRACK"));

        final byte [] cells = new byte [length * 8];
        for (int i = 0; i < length; i++)
        {
            final int value = image[offset + i] & 0xFF;
            for (int bit = 0; bit < 8; bit++)
                cells[i * 8 + bit] = (byte) (value >> bit & 1);
        }
        return cells;
    }


    /**
     * Find the start of all blocks on the track.
     *
     * @param cells The cells of the track
     * @return The positions of the first cell of the first sync byte of each block
     */
    private static List<Integer> findBlocks (final byte [] cells)
    {
        final List<Integer> positions = new ArrayList<> ();
        final int last = cells.length - SYNC_CELLS.length;
        int position = 1;
        while (position <= last)
            if (matchesSyncCells (cells, position))
            {
                // The pattern starts with the data cell of the first bit, the block with its clock
                // cell
                positions.add (Integer.valueOf (position - 1));
                position += SYNC_CELLS.length;
            }
            else
                position++;
        return positions;
    }


    /**
     * Test if the sync and marker cells start at the given position.
     *
     * @param cells The cells of the track
     * @param position The position to test
     * @return True if they match
     */
    private static boolean matchesSyncCells (final byte [] cells, final int position)
    {
        for (int i = 0; i < SYNC_CELLS.length; i++)
            if (cells[position + i] != SYNC_CELLS[i])
                return false;
        return true;
    }


    /**
     * Decode the bytes starting at the given cell.
     *
     * @param cells The cells of the track
     * @param position The position of the clock cell of the first bit
     * @param maxLength The number of bytes to read at most
     * @return The bytes up to the given length or the end of the track
     */
    private static byte [] readBytes (final byte [] cells, final int position, final int maxLength)
    {
        final int length = Math.clamp ((cells.length - position) / CELLS_PER_BYTE, 0, maxLength);
        final byte [] data = new byte [length];
        for (int i = 0; i < length; i++)
        {
            int value = 0;
            final int start = position + i * CELLS_PER_BYTE;
            for (int bit = 0; bit < 8; bit++)
                value |= cells[start + 2 * bit + 1] << bit;
            data[i] = (byte) value;
        }
        return data;
    }


    /**
     * Create the MFM cells of the sync bytes and the marker. A clock cell is set between two 0
     * bits. Since the first clock cell depends on the bit before the block, it is left out.
     *
     * @return The cells
     */
    private static byte [] createSyncCells ()
    {
        final int [] bytes = new int [NUM_SYNC_BYTES + 1];
        for (int i = 0; i < NUM_SYNC_BYTES; i++)
            bytes[i] = SYNC_BYTE;
        bytes[NUM_SYNC_BYTES] = MARKER_BYTE;

        final byte [] cells = new byte [bytes.length * CELLS_PER_BYTE];
        int previous = 0;
        for (int i = 0; i < bytes.length; i++)
            for (int bit = 0; bit < 8; bit++)
            {
                final int value = bytes[i] >> bit & 1;
                cells[i * CELLS_PER_BYTE + 2 * bit] = (byte) (value == 0 && previous == 0 ? 1 : 0);
                cells[i * CELLS_PER_BYTE + 2 * bit + 1] = (byte) value;
                previous = value;
            }

        final byte [] result = new byte [cells.length - 1];
        System.arraycopy (cells, 1, result, 0, result.length);
        return result;
    }


    /**
     * Read a 32 bit little-endian value.
     *
     * @param data The data
     * @param offset The position of the value
     * @return The value
     */
    private static int readInt (final byte [] data, final int offset)
    {
        return data[offset] & 0xFF | (data[offset + 1] & 0xFF) << 8 | (data[offset + 2] & 0xFF) << 16 | (data[offset + 3] & 0xFF) << 24;
    }
}
