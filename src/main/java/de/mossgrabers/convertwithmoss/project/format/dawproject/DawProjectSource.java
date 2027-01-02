// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.dawproject;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;

import com.bitwig.dawproject.Application;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Referenceable;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;


/**
 * Loads a dawproject as the source.
 *
 * @author Jürgen Moßgraber
 */
public class DawProjectSource extends AbstractProjectTask<InfoSettingsUI> implements IProjectSource<InfoSettingsUI>
{
    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public DawProjectSource (final INotifier notifier)
    {
        super ("DAWproject", "DawProject", notifier, new InfoSettingsUI ("DAWproject", "IDS_SELECT_DAWPROJECT_FILE"), ".dawproject");
    }


    /** {@inheritDoc} Note: Resource is closed in DawProjectContainer. */
    @SuppressWarnings("resource")
    @Override
    public DawProjectContainer read (final File sourceFile) throws IOException, ParseException
    {
        // Automatic IDs might be active from a previous conversion of a Reaper project, they could
        // be
        // identical to the ones in the file
        Referenceable.setAutoID (false);
        final DawProjectContainer dawProject = new DawProjectContainer (sourceFile, new DawProjectMediaFiles (sourceFile));
        final Project project = dawProject.getProject ();
        final Application application = project.application;
        final String applicationName = application == null || application.name == null ? "?" : application.name;
        final String applicationVersion = application == null || application.version == null ? "?" : application.version;
        this.notifier.log ("IDS_NOTIFY_DAWPROJECT_VERSION", String.valueOf (project.version), applicationName, applicationVersion);
        return dawProject;
    }
}
