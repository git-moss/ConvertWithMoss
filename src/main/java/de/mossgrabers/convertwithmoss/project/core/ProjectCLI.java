// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.DetectSettings;
import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.core.ProjectSettings.ExistingProjects;
import de.mossgrabers.tools.ui.Functions;


/**
 * Converts projects from the Command Line Interface (CLI).
 *
 * @author Jürgen Moßgraber
 */
public class ProjectCLI
{
    private final INotifier        notifier;
    private final ProjectBackend   backend;
    private IProjectSource<?>      source;
    private IProjectDestination<?> destination;


    /**
     * Constructor.
     *
     * @param notifier Where to log to
     */
    public ProjectCLI (final INotifier notifier)
    {
        this.notifier = notifier;
        this.backend = new ProjectBackend (notifier);
    }


    /**
     * Select the source and the destination format and apply their parameters.
     *
     * @param sourceFormat The name of the source format
     * @param destinationFormat The name of the destination format
     * @param parameters The parameters of the formats
     * @return False if there is something wrong with the arguments, the error is already logged
     */
    public boolean configure (final String sourceFormat, final String destinationFormat, final Map<String, String> parameters)
    {
        this.source = find (this.backend.getSources (), sourceFormat);
        if (this.source == null)
        {
            System.err.println (Functions.getMessage ("IDS_CLI_UNKNOWN_SOURCE_FORMAT", sourceFormat, getFormatNames (this.backend.getSources ())));
            return false;
        }
        this.destination = find (this.backend.getDestinations (), destinationFormat);
        if (this.destination == null)
        {
            System.err.println (Functions.getMessage ("IDS_CLI_UNKNOWN_DESTINATION_FORMAT", destinationFormat, getFormatNames (this.backend.getDestinations ())));
            return false;
        }

        if (!this.source.getSettings ().checkSettingsCLI (this.notifier, parameters) || !this.destination.getSettings ().checkSettingsCLI (this.notifier, parameters))
            return false;
        if (parameters.isEmpty ())
            return true;

        final String [] sourceParameterNames = this.source.getSettings ().getCLIParameterNames ();
        final String [] destinationParameterNames = this.destination.getSettings ().getCLIParameterNames ();
        System.err.println (Functions.getMessage ("IDS_CLI_UNKNOWN_PARAMETER", parameters.keySet ().iterator ().next (), Arrays.toString (sourceParameterNames), Arrays.toString (destinationParameterNames)));
        return false;
    }


    /**
     * Convert the projects. Existing projects are never overwritten, since there is nobody who can
     * confirm it.
     *
     * @param settings Contains the source files or folder and the output folder
     * @param onlyAnalyse True to only read the projects but not to write them
     * @return True if all projects were converted
     */
    public boolean convert (final DetectSettings settings, final boolean onlyAnalyse)
    {
        return this.backend.convert (new ProjectSettings (this.source, this.destination, settings.sourceFolder, settings.sourceFiles, settings.outputFolder, settings.createFolderStructure, ExistingProjects.ADD_NUMBER, onlyAnalyse), _ -> false);
    }


    private static <T extends ICoreTask<?>> T find (final List<T> formats, final String name)
    {
        for (final T format: formats)
            if (format.getPrefix ().equalsIgnoreCase (name))
                return format;
        return null;
    }


    private static String getFormatNames (final List<? extends ICoreTask<?>> formats)
    {
        return formats.stream ().map (format -> format.getPrefix ().toLowerCase (Locale.US)).toList ().toString ();
    }
}
