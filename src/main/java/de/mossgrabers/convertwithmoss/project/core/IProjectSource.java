// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;
import java.util.Locale;

import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.FileUtils;


/**
 * The interface to a project source.
 *
 * @param <T> The type of the settings
 *
 * @author Jürgen Moßgraber
 */
public interface IProjectSource<T extends ICoreTaskSettings> extends ICoreTask<T>
{
    /**
     * Read and convert the source file project into a dawproject.
     *
     * @param sourceFile The source project to load
     * @return The read, parsed and converted dawproject, null if the file could not be converted,
     *         the reason was already logged
     * @throws IOException Could not read the file
     * @throws ParseException Could not parse the project file
     */
    DawProjectContainer read (File sourceFile) throws IOException, ParseException;


    /**
     * Get the name of the project, which is used for the created files.
     *
     * @param sourceFile The source project
     * @return The name, by default this is the name of the file without the ending
     */
    default String getProjectName (final File sourceFile)
    {
        return FileUtils.getNameWithoutType (sourceFile);
    }


    /**
     * Check if a file is a project of this format, judged by its name.
     *
     * @param file The file to check
     * @return True if it is a project file, by default this depends on the file ending
     */
    default boolean isProjectFile (final File file)
    {
        final String name = file.getName ().toLowerCase (Locale.US);
        return this.getFileEndings ().stream ().anyMatch (name::endsWith);
    }


    /**
     * Check if the projects in a folder are ignored if its parent folder is searched, e.g. because
     * they are backups.
     *
     * @param folder The folder to check
     * @return True to ignore the folder, by default no folder is ignored
     */
    default boolean isIgnoredFolder (final File folder)
    {
        return false;
    }


    /**
     * Get the location of the project.
     *
     * @param sourceFile The source project
     * @return The project file or the folder, if the format always stores a project in its own one
     */
    default File getProjectLocation (final File sourceFile)
    {
        return sourceFile;
    }


    /**
     * Clears the cancelled state.
     */
    void clearCancelled ();
}
