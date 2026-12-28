// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;


/**
 * No settings, only shows an information text.
 *
 * @author Jürgen Moßgraber
 */
public class InfoSettingsUI implements ICoreTaskSettings
{
    private final String formatName;
    private final String textID;
    private Label        label;


    /**
     * Constructor.
     *
     * @param formatName The name of the format
     * @param textID The ID of the text to display if a single file is converted
     */
    public InfoSettingsUI (final String formatName, final String textID)
    {
        this.formatName = formatName;
        this.textID = textID;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        this.label = panel.createLabel ("@" + this.textID);
        this.label.setStyle ("-fx-font-style: italic;");
        this.label.setWrapText (true);
        panel.addComponent (this.label);
        return panel.getPane ();
    }


    /**
     * Update the text. Must only be called after the edit pane was created.
     *
     * @param isBatchMode True if all projects of a folder are converted, false for a single file
     */
    public void setBatchMode (final boolean isBatchMode)
    {
        this.label.setText (isBatchMode ? Functions.getMessage ("IDS_CONVERT_ALL_PROJECTS", this.formatName) : Functions.getMessage (this.textID));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig configuration)
    {
        // Intentionally empty
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig configuration)
    {
        // Intentionally empty
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String [0];
    }
}
