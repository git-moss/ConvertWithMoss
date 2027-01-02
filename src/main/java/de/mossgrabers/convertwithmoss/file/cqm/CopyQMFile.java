// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.cqm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;


/**
 * CopyQM is a disk image format for floppy disks, created by the DOS tool with the same name of
 * Sydex. The header with a fixed size is followed by an optional comment and the run length encoded
 * content of the disk.
 *
 * @author Jürgen Moßgraber
 */
public class CopyQMFile
{
    private static final int HEADER_SIZE           = 133;
    private static final int OFFSET_COMMENT_LENGTH = 0x6F;
    /** Protects against malformed files, no floppy disk is larger. */
    private static final int MAX_IMAGE_SIZE        = 2949120;


    /**
     * Constructor.
     */
    private CopyQMFile ()
    {
        // Intentionally empty
    }


    /**
     * Test if the data is a CopyQM image.
     *
     * @param data The content of the file
     * @return True if it starts with the signature of CopyQM
     */
    public static boolean isCopyQM (final byte [] data)
    {
        return data.length > HEADER_SIZE && data[0] == 'C' && data[1] == 'Q' && data[2] == 0x14;
    }


    /**
     * Extract the raw disk image.
     *
     * @param data The content of the CopyQM file
     * @return The raw image
     * @throws IOException The file is malformed
     */
    public static byte [] decode (final byte [] data) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        int position = HEADER_SIZE + readUnsigned16 (data, OFFSET_COMMENT_LENGTH);
        while (position + 2 < data.length)
        {
            // A negative length is the number of repetitions of the following byte, a positive one
            // the number of bytes to copy
            final int length = (short) readUnsigned16 (data, position);
            position += 2;
            if (length < 0)
            {
                final byte [] run = new byte [-length];
                Arrays.fill (run, data[position]);
                out.write (run);
                position++;
            }
            else
            {
                if (position + length > data.length)
                    throw new IOException ("Truncated CopyQM image.");
                out.write (data, position, length);
                position += length;
            }
            if (out.size () > MAX_IMAGE_SIZE)
                throw new IOException ("Malformed CopyQM image.");
        }
        return out.toByteArray ();
    }


    private static int readUnsigned16 (final byte [] data, final int offset)
    {
        return data[offset] & 0xFF | (data[offset + 1] & 0xFF) << 8;
    }
}
