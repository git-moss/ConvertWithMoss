// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.io.File;
import java.io.IOException;

import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;


/**
 * The interface to a project destination.
 *
 * @param <T> The type of the settings
 *
 * @author Jürgen Moßgraber
 */
public interface IProjectDestination<T extends ICoreTaskSettings> extends ICoreTask<T>
{
    /**
     * Write the destination project file(s).
     *
     * @param dawProject The dawproject to store
     * @param outputPath The path in which to store the output file(s)
     * @return True if the project was written, false if it was cancelled or could not be written,
     *         the reason was already logged
     * @throws IOException Could not write the file(s)
     */
    boolean write (DawProjectContainer dawProject, File outputPath) throws IOException;


    /**
     * Get the file or folder which is created for a project.
     *
     * @param projectName The name of the project
     * @param outputPath The path in which to store the output file(s)
     * @return The file or folder
     */
    File getOutputLocation (String projectName, File outputPath);


    /**
     * Clears the cancelled state.
     */
    void clearCancelled ();
}
