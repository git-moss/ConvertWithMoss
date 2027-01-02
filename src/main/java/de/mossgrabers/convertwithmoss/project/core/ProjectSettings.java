// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.io.File;
import java.util.List;


/**
 * The settings for the conversion of one or more projects.
 *
 * @param source The source which reads the projects
 * @param destination The destination which writes the projects
 * @param sourceFolder The folder to search for projects, the sub-folders are relative to it
 * @param sourceFiles If not empty, only these files are converted instead of searching the folder
 * @param outputFolder The folder in which to write the projects
 * @param createFolderStructure True to create the sub-folders of the source in the output folder
 * @param existingProjects What to do with projects which already exist in the output folder
 * @param onlyAnalyse True to only read the projects but not to write them
 *
 * @author Jürgen Moßgraber
 */
public record ProjectSettings (IProjectSource<?> source, IProjectDestination<?> destination, File sourceFolder, List<File> sourceFiles, File outputFolder, boolean createFolderStructure, ExistingProjects existingProjects, boolean onlyAnalyse)
{
    /** What to do with projects which already exist in the output folder. */
    public enum ExistingProjects
    {
        /** Ask once if all of them should be overwritten. */
        ASK,
        /** Do not convert these projects. */
        SKIP,
        /** Add a number to the name of the new project. */
        ADD_NUMBER
    }
}
