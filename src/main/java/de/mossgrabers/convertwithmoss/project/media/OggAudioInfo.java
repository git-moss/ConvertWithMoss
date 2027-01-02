// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.media;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;


/**
 * Reads the length of an OGG/Vorbis file. The length is stored as the number of samples in the
 * header of the last OGG page.
 *
 * @author Jürgen Moßgraber
 */
public class OggAudioInfo
{
    /** The maximum size of an OGG page. */
    private static final int MAX_PAGE_SIZE     = 65307;
    /** The size of a page header without the segment table. */
    private static final int PAGE_HEADER_SIZE  = 27;
    /** The position of the number of samples in the page header. */
    private static final int POSITION_OF_COUNT = 6;
    /** The characters 'OggS'. */
    private static final int PAGE_ID           = 0x4F676753;


    /**
     * Private constructor since this is a utility class.
     */
    private OggAudioInfo ()
    {
        // Intentionally empty
    }


    /**
     * Read the number of samples (per channel).
     *
     * @param file The OGG file
     * @return The number of samples, -1 if unknown
     * @throws IOException Could not read the file
     */
    public static long readNumberOfSamples (final File file) throws IOException
    {
        try (final RandomAccessFile in = new RandomAccessFile (file, "r"))
        {
            // The last page might not contain the end of a packet, therefore read 2 pages
            final int size = (int) Math.min (in.length (), 2L * MAX_PAGE_SIZE);
            final byte [] data = new byte [size];
            in.seek (in.length () - size);
            in.readFully (data);

            final ByteBuffer buffer = ByteBuffer.wrap (data);
            for (int pos = size - PAGE_HEADER_SIZE; pos >= 0; pos--)
                if (buffer.order (ByteOrder.BIG_ENDIAN).getInt (pos) == PAGE_ID)
                {
                    final long count = buffer.order (ByteOrder.LITTLE_ENDIAN).getLong (pos + POSITION_OF_COUNT);
                    if (count >= 0)
                        return count;
                }
        }
        return -1;
    }
}
