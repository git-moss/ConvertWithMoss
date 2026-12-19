// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.Pane;


/**
 * Settings for the Yamaha A4000/A5000 creator: whether to write a hard disk image or the folder of
 * a volume.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesCreatorUI implements ICoreTaskSettings
{
    private static final String OUTPUT_FORMAT = "OutputFormat";
    private static final String FORMAT_IMAGE  = "image";
    private static final String FORMAT_FOLDER = "folder";

    private final String        prefix;
    private ComboBox<String>    outputFormatBox;
    private boolean             writeFolder   = false;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public ASeriesCreatorUI (final String prefix)
    {
        this.prefix = prefix;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        this.outputFormatBox = panel.createComboBox ("@IDS_ASERIES_OUTPUT_FORMAT", List.of (Functions.getMessage ("IDS_ASERIES_OUTPUT_IMAGE"), Functions.getMessage ("IDS_ASERIES_OUTPUT_FOLDER")));
        this.outputFormatBox.setMaxWidth (Double.MAX_VALUE);
        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        this.outputFormatBox.getSelectionModel ().select (config.getBoolean (this.prefix + OUTPUT_FORMAT, false) ? 1 : 0);
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        config.setBoolean (this.prefix + OUTPUT_FORMAT, this.outputFormatBox.getSelectionModel ().getSelectedIndex () == 1);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.writeFolder = this.outputFormatBox.getSelectionModel ().getSelectedIndex () == 1;
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        final String format = parameters.remove (this.prefix + OUTPUT_FORMAT);
        this.writeFolder = false;
        if (format != null)
            switch (format.trim ().toLowerCase (Locale.US))
            {
                case FORMAT_IMAGE:
                    break;
                case FORMAT_FOLDER:
                    this.writeFolder = true;
                    break;
                default:
                    notifier.logError ("IDS_ASERIES_UNKNOWN_OUTPUT_FORMAT", format);
                    return false;
            }
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String []
        {
            this.prefix + OUTPUT_FORMAT
        };
    }


    /**
     * Should the folder of a volume be written instead of a hard disk image?
     *
     * @return True to write a folder
     */
    public boolean isWriteFolder ()
    {
        return this.writeFolder;
    }
}
