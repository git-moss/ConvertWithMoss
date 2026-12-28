// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import javafx.stage.FileChooser;
import javafx.stage.FileChooser.ExtensionFilter;
import javafx.stage.Window;


/**
 * Lets the user select one single source file to convert.
 *
 * @author Jürgen Moßgraber
 */
public final class SourceFileSelector
{
    /** The prefix of the format which reads all disk images, whatever sampler wrote them. */
    private static final String GENERIC_IMAGE_FORMAT = "ISO";


    /**
     * Private due to helper class.
     */
    private SourceFileSelector ()
    {
        // Intentionally empty
    }


    /**
     * Select one single source file to convert. The dialog offers the file endings of every source
     * format so that the format can be switched right in it; the format list follows both that
     * choice and the ending of the picked file.
     *
     * @param owner The owner of the dialog
     * @param config The configuration which contains the folder to open the dialog in
     * @param taskPane The source formats
     * @return The file or empty if the dialog was cancelled
     */
    public static Optional<File> selectFile (final Window owner, final BasicConfig config, final TaskPane taskPane)
    {
        final FileChooser chooser = new FileChooser ();
        chooser.setTitle (Functions.getText ("@IDS_MAIN_SELECT_SOURCE_FILE_HEADER"));
        final String activePath = config.getActivePath ();
        if (activePath != null)
        {
            final File activeFolder = new File (activePath);
            if (activeFolder.isDirectory ())
                chooser.setInitialDirectory (activeFolder);
        }

        final Map<ExtensionFilter, Integer> formatOfFilter = new HashMap<> ();
        final ExtensionFilter preSelected = fillSourceFileFilters (chooser, taskPane, formatOfFilter);
        if (preSelected != null)
            chooser.setSelectedExtensionFilter (preSelected);

        final File file = chooser.showOpenDialog (owner);
        if (file == null)
            return Optional.empty ();
        config.setActivePath (file.getParentFile ());

        // A format which was picked in the dialog wins, otherwise the file ending decides
        final ExtensionFilter selectedFilter = chooser.getSelectedExtensionFilter ();
        final Integer pickedFormat = selectedFilter == preSelected ? null : formatOfFilter.get (selectedFilter);
        final int format = pickedFormat == null ? findSourceFormat (taskPane.getTasks (), file) : pickedFormat.intValue ();
        if (format >= 0)
            taskPane.setSelectedFormat (format);
        return Optional.of (file);
    }


    /**
     * Add one file filter per source format to the given file chooser plus a filter for all files.
     *
     * @param chooser The file chooser to fill
     * @param taskPane The source formats
     * @param formatOfFilter Where to collect the source format index of each added filter
     * @return The filter of the currently selected source format or null if it has none
     */
    private static ExtensionFilter fillSourceFileFilters (final FileChooser chooser, final TaskPane taskPane, final Map<ExtensionFilter, Integer> formatOfFilter)
    {
        final List<? extends ICoreTask<?>> tasks = taskPane.getTasks ();
        final int selectedFormat = taskPane.getSelectedFormatIndex ();
        ExtensionFilter preSelected = null;
        for (int index = 0; index < tasks.size (); index++)
        {
            final ICoreTask<?> task = tasks.get (index);
            final List<String> extensions = collectExtensions (task);
            if (extensions.isEmpty ())
                continue;
            final ExtensionFilter filter = new ExtensionFilter (task.getName (), extensions);
            chooser.getExtensionFilters ().add (filter);
            formatOfFilter.put (filter, Integer.valueOf (index));
            if (index == selectedFormat)
                preSelected = filter;
        }
        chooser.getExtensionFilters ().add (new ExtensionFilter (Functions.getText ("@IDS_MAIN_SELECT_SOURCE_FILES_ALL"), "*.*"));
        return preSelected;
    }


    /**
     * Get the file endings of a source format as file dialog extensions. A file ending might be a
     * full file name (e.g. 'PADCONF.BIN'), which needs to be reduced to its extension.
     *
     * @param task The source format
     * @return The extensions, empty if the format accepts any file
     */
    private static List<String> collectExtensions (final ICoreTask<?> task)
    {
        final Set<String> extensions = new TreeSet<> ();
        for (final String fileEnding: task.getFileEndings ())
        {
            final int dotPosition = fileEnding.lastIndexOf ('.');
            extensions.add (dotPosition < 0 ? "*." + fileEnding : "*" + fileEnding.substring (dotPosition));
        }
        return new ArrayList<> (extensions);
    }


    /**
     * Find the source format which reads the given file, judged by its file ending. Disk images are
     * claimed by several formats - the E-mu ones read their own images - so the generic ISO/IMG
     * format wins there, since it hands the image to whichever of them can read it.
     *
     * @param tasks The available source formats
     * @param file The file to find the format for
     * @return The index of the format or -1 if no format claims the ending
     */
    public static int findSourceFormat (final List<? extends ICoreTask<?>> tasks, final File file)
    {
        final String name = file.getName ().toLowerCase (Locale.US);
        int match = -1;
        for (int index = 0; index < tasks.size (); index++)
        {
            final ICoreTask<?> task = tasks.get (index);
            final Set<String> fileEndings = task.getFileEndings ();
            if (fileEndings.isEmpty ())
                continue;
            for (final String fileEnding: fileEndings)
                if (name.endsWith (fileEnding.toLowerCase (Locale.US)))
                {
                    if (GENERIC_IMAGE_FORMAT.equals (task.getPrefix ()))
                        return index;
                    if (match < 0)
                        match = index;
                    break;
                }
        }
        return match;
    }
}
