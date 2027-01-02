// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

import de.mossgrabers.convertwithmoss.file.cqm.CopyQMFile;
import de.mossgrabers.convertwithmoss.file.hfe.DiskImageBuilder;
import de.mossgrabers.convertwithmoss.file.hfe.HfeFile;
import de.mossgrabers.convertwithmoss.file.hfe.Sector;


/**
 * Reads the raw content of the disk images of the Korg DSS-1 and DSM-1.
 *
 * @author Jürgen Moßgraber
 */
public class DSSImageReader
{
    private static final int CYLINDERS    = 80;
    private static final int HEADS        = 2;
    private static final int SECTOR_SIZE  = 1024;
    private static final int DSS1_SECTORS = 5;
    private static final int DSM1_SECTORS = 10;


    /**
     * Constructor.
     */
    private DSSImageReader ()
    {
        // Intentionally empty
    }


    /**
     * Read a disk image.
     *
     * @param sourceFile The disk image: raw, CopyQM or HFE
     * @return The raw image
     * @throws IOException Could not read the file
     */
    public static byte [] read (final File sourceFile) throws IOException
    {
        if (sourceFile.getName ().toLowerCase (Locale.US).endsWith (".hfe"))
        {
            // The DSM-1 uses high density disks
            final List<Sector> sectors = new HfeFile (sourceFile).decodeSectors ();
            final int sectorsPerTrack = sectors.stream ().anyMatch (sector -> sector.getSectorNumber () > DSS1_SECTORS) ? DSM1_SECTORS : DSS1_SECTORS;
            return DiskImageBuilder.buildImage (sectors, CYLINDERS, HEADS, sectorsPerTrack, SECTOR_SIZE);
        }

        final byte [] content = Files.readAllBytes (sourceFile.toPath ());
        return CopyQMFile.isCopyQM (content) ? CopyQMFile.decode (content) : content;
    }
}
