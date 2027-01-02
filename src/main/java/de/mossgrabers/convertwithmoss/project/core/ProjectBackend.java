// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntPredicate;

import com.bitwig.dawproject.DawProject;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.MachineProgressReporter;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.project.core.ProjectSettings.ExistingProjects;
import de.mossgrabers.convertwithmoss.project.format.bento.BentoProjectDestination;
import de.mossgrabers.convertwithmoss.project.format.bento.BentoProjectSource;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigProjectDestination;
import de.mossgrabers.convertwithmoss.project.format.bitwig.BitwigProjectSource;
import de.mossgrabers.convertwithmoss.project.format.blackbox.BlackboxProjectDestination;
import de.mossgrabers.convertwithmoss.project.format.blackbox.BlackboxProjectSource;
import de.mossgrabers.convertwithmoss.project.format.dawproject.DawProjectDestination;
import de.mossgrabers.convertwithmoss.project.format.dawproject.DawProjectSource;
import de.mossgrabers.convertwithmoss.project.format.mpc.MPCProjectDestination;
import de.mossgrabers.convertwithmoss.project.format.mpc.MPCProjectSource;
import de.mossgrabers.convertwithmoss.project.format.reaper.ReaperProjectDestination;
import de.mossgrabers.convertwithmoss.project.format.reaper.ReaperProjectSource;


/**
 * Contains all sources and destinations of projects and runs the conversion.
 *
 * @author Jürgen Moßgraber
 */
public class ProjectBackend
{
    /** The prefix of all project related settings in the configuration file. */
    public static final String                 CONFIG_PREFIX = "Project";

    private static final String                MSG_CANCELED  = "IDS_NOTIFY_CANCELED";

    private final INotifier                    notifier;
    private final List<IProjectSource<?>>      sources;
    private final List<IProjectDestination<?>> destinations;


    /**
     * A project to convert.
     *
     * @param sourceFile The project file to read
     * @param originalName The name of the project
     * @param name The name with which to write the project, has a number if the name is already
     *            used
     * @param outputFolder The folder in which to write the project
     * @param exists True if there is already a project with this name in the output folder
     */
    private record ProjectFile (File sourceFile, String originalName, String name, File outputFolder, boolean exists)
    {
        // Intentionally empty
    }


    /** The result of the conversion of a project. */
    private enum Result
    {
        CONVERTED,
        FAILED,
        CANCELLED
    }


    /**
     * Constructor.
     *
     * @param notifier Where to log to
     */
    public ProjectBackend (final INotifier notifier)
    {
        this.notifier = notifier;
        this.sources = List.of (new BentoProjectSource (notifier), new BitwigProjectSource (notifier), new BlackboxProjectSource (notifier), new MPCProjectSource (notifier), new ReaperProjectSource (notifier), new DawProjectSource (notifier));
        this.destinations = List.of (new BentoProjectDestination (notifier), new BitwigProjectDestination (notifier), new BlackboxProjectDestination (notifier), new MPCProjectDestination (notifier), new ReaperProjectDestination (notifier), new DawProjectDestination (notifier));
    }


    /**
     * Get all sources.
     *
     * @return The sources
     */
    public List<IProjectSource<?>> getSources ()
    {
        return this.sources;
    }


    /**
     * Get all destinations.
     *
     * @return The destinations
     */
    public List<IProjectDestination<?>> getDestinations ()
    {
        return this.destinations;
    }


    /**
     * Convert or analyse one or more projects. If there is an error in a project, it is logged and
     * the next one is converted.
     *
     * @param settings The settings
     * @param overwriteConfirmation Asks if existing projects should be overwritten, gets the number
     *            of them. Only used for ExistingProjects.ASK
     * @return True if there was no error and the conversion was not cancelled
     */
    public boolean convert (final ProjectSettings settings, final IntPredicate overwriteConfirmation)
    {
        settings.source ().clearCancelled ();
        settings.destination ().clearCancelled ();

        this.notifier.log ("TITLE");
        this.notifier.logText ("\n");
        final List<ProjectFile> projects = this.collectProjects (settings);
        if (isCancelled (settings))
        {
            this.notifier.log (MSG_CANCELED);
            return false;
        }
        if (projects.isEmpty ())
        {
            this.notifier.logError ("IDS_NOTIFY_NO_PROJECTS_FOUND");
            return true;
        }

        if (!settings.onlyAnalyse () && settings.existingProjects () == ExistingProjects.ASK)
        {
            final int numberOfExisting = (int) projects.stream ().filter (ProjectFile::exists).count ();
            if (numberOfExisting > 0 && !overwriteConfirmation.test (numberOfExisting))
            {
                this.notifier.log (MSG_CANCELED);
                return false;
            }
        }

        MachineProgressReporter.start (settings.sourceFolder (), projects.size ());
        final boolean isSuccessful = this.convertProjects (settings, projects);
        MachineProgressReporter.finish (isCancelled (settings));
        return isSuccessful;
    }


    /**
     * Cancel a running conversion.
     */
    public void cancel ()
    {
        this.sources.forEach (IProjectSource::cancel);
        this.destinations.forEach (IProjectDestination::cancel);
    }


    private static boolean isCancelled (final ProjectSettings settings)
    {
        return settings.source ().isCancelled () || settings.destination ().isCancelled ();
    }


    private boolean convertProjects (final ProjectSettings settings, final List<ProjectFile> projects)
    {
        final List<File> failedFiles = new ArrayList<> ();
        int numberOfConverted = 0;
        for (final ProjectFile project: projects)
        {
            final File sourceFile = project.sourceFile ();
            if (!settings.onlyAnalyse () && settings.existingProjects () == ExistingProjects.SKIP && project.exists ())
            {
                this.notifier.log ("IDS_NOTIFY_PROJECT_SKIPPED", sourceFile.getAbsolutePath ());
                MachineProgressReporter.finishFile (sourceFile);
                continue;
            }

            MachineProgressReporter.startFile (sourceFile);
            final Result result = this.convertProject (settings, project);
            if (result == Result.CANCELLED)
            {
                this.notifier.log (MSG_CANCELED);
                return false;
            }
            MachineProgressReporter.finishFile (sourceFile);

            if (result == Result.CONVERTED)
                numberOfConverted++;
            else
                failedFiles.add (sourceFile);
        }

        if (projects.size () > 1)
        {
            this.notifier.log (settings.onlyAnalyse () ? "IDS_NOTIFY_PROJECTS_ANALYSED" : "IDS_NOTIFY_PROJECTS_CONVERTED", Integer.toString (numberOfConverted), Integer.toString (projects.size ()));
            for (final File failedFile: failedFiles)
                this.notifier.logError ("IDS_NOTIFY_PROJECT_FAILED", failedFile.getAbsolutePath ());
        }
        return failedFiles.isEmpty ();
    }


    /**
     * Convert or analyse one project.
     *
     * @param settings The settings
     * @param projectFile The project
     * @return The result
     */
    private Result convertProject (final ProjectSettings settings, final ProjectFile projectFile)
    {
        this.notifier.log ("IDS_NOTIFY_PARSING_FILE", projectFile.sourceFile ().getAbsolutePath ());

        try (final DawProjectContainer dawProject = settings.source ().read (projectFile.sourceFile ()))
        {
            if (isCancelled (settings))
                return Result.CANCELLED;
            if (dawProject == null)
                return Result.FAILED;

            this.validateProject (dawProject);
            if (settings.onlyAnalyse ())
            {
                this.notifier.log ("IDS_NOTIFY_CONVERSION_FINISHED");
                return Result.CONVERTED;
            }

            if (!projectFile.name ().equals (projectFile.originalName ()))
            {
                this.notifier.log ("IDS_NOTIFY_PROJECT_RENAMED", projectFile.originalName (), projectFile.name ());
                dawProject.setName (projectFile.name ());
            }

            final boolean isWritten = this.writeProject (settings.destination (), dawProject, projectFile.outputFolder ());
            if (isCancelled (settings))
                return Result.CANCELLED;
            if (!isWritten)
                return Result.FAILED;
        }
        catch (final IOException | ParseException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_READ", ex);
            return Result.FAILED;
        }
        catch (final Exception | OutOfMemoryError ex)
        {
            this.notifier.logError (ex);
            this.notifier.logError ("IDS_NOTIFY_CONVERSION_FAILED");
            return Result.FAILED;
        }

        this.notifier.log ("IDS_NOTIFY_CONVERSION_FINISHED");
        return Result.CONVERTED;
    }


    private boolean writeProject (final IProjectDestination<?> destination, final DawProjectContainer dawProject, final File outputFolder)
    {
        this.notifier.log ("IDS_NOTIFY_WRITING_FILE", outputFolder.getAbsolutePath ());
        if (!outputFolder.exists () && !outputFolder.mkdirs ())
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_CREATE_OUTPUT_DIR");
            return false;
        }

        try
        {
            return destination.write (dawProject, outputFolder);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_WRITE_FILE", ex);
            return false;
        }
    }


    private void validateProject (final DawProjectContainer dawProject)
    {
        this.notifier.log ("IDS_NOTIFY_VALIDATING_FILE");
        try
        {
            DawProject.validate (dawProject.getProject ());
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_VALIDATE_PROJECT", ex);
        }
    }


    /**
     * Collect all projects to convert and find out where to write them.
     *
     * @param settings The settings
     * @return The projects in alphabetical order
     */
    private List<ProjectFile> collectProjects (final ProjectSettings settings)
    {
        final List<File> files = new ArrayList<> (settings.sourceFiles ());
        if (files.isEmpty ())
        {
            this.notifier.log ("IDS_NOTIFY_SEARCHING_PROJECTS", settings.source ().getName (), settings.sourceFolder ().getAbsolutePath ());
            collectFiles (settings, settings.sourceFolder ().getAbsoluteFile (), files);
        }
        files.sort ((file1, file2) -> file1.getPath ().compareToIgnoreCase (file2.getPath ()));

        final List<ProjectFile> projects = new ArrayList<> ();
        final Set<String> usedLocations = new HashSet<> ();
        for (final File file: files)
        {
            final File sourceFile = file.getAbsoluteFile ();
            final File outputFolder = getOutputFolder (settings, sourceFile);
            final String originalName = settings.source ().getProjectName (sourceFile);
            final String name = UniqueName.createWithoutEnding (originalName, projectName -> {
                final File location = settings.destination ().getOutputLocation (projectName, outputFolder);
                // Never overwrite the project which is converted
                if (usedLocations.contains (getLocationKey (location)) || toPath (sourceFile).startsWith (toPath (location)))
                    return true;
                return settings.existingProjects () == ExistingProjects.ADD_NUMBER && location.exists ();
            });
            final File location = settings.destination ().getOutputLocation (name, outputFolder);
            usedLocations.add (getLocationKey (location));
            projects.add (new ProjectFile (sourceFile, originalName, name, outputFolder, location.exists ()));
        }
        return projects;
    }


    private static void collectFiles (final ProjectSettings settings, final File folder, final List<File> files)
    {
        final File [] children = folder.listFiles ();
        if (children == null)
            return;

        for (final File child: children)
        {
            if (isCancelled (settings))
                return;

            // Ignore MacOS crap
            if (child.getName ().startsWith ("._"))
                continue;

            if (child.isDirectory ())
            {
                // Do not convert the results of a previous conversion
                if (!settings.source ().isIgnoredFolder (child) && !toPath (child).equals (toPath (settings.outputFolder ())))
                    collectFiles (settings, child, files);
            }
            else if (settings.source ().isProjectFile (child))
                files.add (child);
        }
    }


    /**
     * Get the folder in which to write a project. If the folder structure should be created, this
     * is the same sub-folder in which the project is located in the source folder.
     *
     * @param settings The settings
     * @param sourceFile The project file
     * @return The folder
     */
    private static File getOutputFolder (final ProjectSettings settings, final File sourceFile)
    {
        if (!settings.createFolderStructure ())
            return settings.outputFolder ();
        final Path sourcePath = toPath (settings.sourceFolder ());
        final Path projectPath = toPath (settings.source ().getProjectLocation (sourceFile)).getParent ();
        if (projectPath == null || projectPath.equals (sourcePath) || !projectPath.startsWith (sourcePath))
            return settings.outputFolder ();
        return new File (settings.outputFolder (), sourcePath.relativize (projectPath).toString ());
    }


    private static Path toPath (final File file)
    {
        return file.toPath ().toAbsolutePath ().normalize ();
    }


    private static String getLocationKey (final File location)
    {
        return location.getAbsolutePath ().toLowerCase (Locale.US);
    }
}
