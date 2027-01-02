// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.tools.ui.Functions;


/**
 * The DS1 file of an upgraded DSS-1. It contains the programs of all 4 systems and a list of the
 * multi-sounds, which are stored in DMS files in the same folder.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1SystemFile
{
    private static final int        NUM_PROGRAMS      = 128;
    private static final int        NUM_MULTI_SOUNDS  = 64;
    private static final int        LIST_ENTRY_SIZE   = 11;
    private static final int        OFFSET_LIST       = NUM_PROGRAMS * DSS1Program.NAME_LENGTH + 1;
    private static final int        OFFSET_PARAMETERS = OFFSET_LIST + NUM_MULTI_SOUNDS * LIST_ENTRY_SIZE;
    private static final int        MINIMUM_SIZE      = OFFSET_PARAMETERS + NUM_PROGRAMS * DSS1Program.PROGRAM_SIZE;

    private final List<String>      multiSoundNames   = new ArrayList<> ();
    private final List<DSS1Program> programs          = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param sourceFile The file
     * @throws IOException Could not read the file
     */
    public DSS1SystemFile (final File sourceFile) throws IOException
    {
        final byte [] data = Files.readAllBytes (sourceFile.toPath ());
        if (data.length < MINIMUM_SIZE)
            throw new IOException (Functions.getMessage ("IDS_DSS1_BROKEN_SYSTEM", sourceFile.getName ()));

        for (int i = 0; i < NUM_MULTI_SOUNDS; i++)
        {
            // Not used ones are filled with 0
            final int offset = OFFSET_LIST + i * LIST_ENTRY_SIZE;
            this.multiSoundNames.add (data[offset] == 0 ? "" : new String (data, offset, DSS1Program.NAME_LENGTH, StandardCharsets.US_ASCII).trim ());
        }
        for (int i = 0; i < NUM_PROGRAMS; i++)
            this.programs.add (new DSS1Program (data, i * DSS1Program.NAME_LENGTH, OFFSET_PARAMETERS + i * DSS1Program.PROGRAM_SIZE));
    }


    /**
     * Get the names of the multi-sounds.
     *
     * @return The names, empty if not used
     */
    public List<String> getMultiSoundNames ()
    {
        return this.multiSoundNames;
    }


    /**
     * Get the programs of all systems.
     *
     * @return The programs
     */
    public List<DSS1Program> getPrograms ()
    {
        return this.programs;
    }
}
