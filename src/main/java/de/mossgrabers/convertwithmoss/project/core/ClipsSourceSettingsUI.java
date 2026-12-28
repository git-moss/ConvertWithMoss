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
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Pane;


/**
 * Settings for destinations which can only store one of the arrangement and the scenes.
 *
 * @author Jürgen Moßgraber
 */
public class ClipsSourceSettingsUI implements ICoreTaskSettings
{
    private static final String CLIPS_SOURCE             = "ClipsSource";
    private static final String CLIPS_SOURCE_ARRANGEMENT = "arrangement";
    private static final String CLIPS_SOURCE_SCENES      = "scenes";

    private final String        prefix;
    private final String        titleID;
    private final String        noteID;

    private ToggleGroup         arrangementOrScenesGroup;
    private boolean             isArrangement            = true;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     * @param titleID The ID of the title above the options
     * @param noteID The ID of an additional text below the options, might be null
     */
    public ClipsSourceSettingsUI (final String prefix, final String titleID, final String noteID)
    {
        this.prefix = prefix;
        this.titleID = titleID;
        this.noteID = noteID;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@" + this.titleID);
        this.arrangementOrScenesGroup = new ToggleGroup ();
        final RadioButton order1 = panel.createRadioButton ("@IDS_SOURCE_ARRANGEMENT");
        order1.setAccessibleHelp (Functions.getMessage (this.titleID));
        order1.setToggleGroup (this.arrangementOrScenesGroup);
        final RadioButton order2 = panel.createRadioButton ("@IDS_SOURCE_SCENES");
        order2.setAccessibleHelp (Functions.getMessage (this.titleID));
        order2.setToggleGroup (this.arrangementOrScenesGroup);

        if (this.noteID != null)
        {
            final Label label = panel.createLabel ("@" + this.noteID);
            label.setStyle ("-fx-font-style: italic;");
            label.setWrapText (true);
            panel.addComponent (label);
        }

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig configuration)
    {
        final int sourceIndex = configuration.getInteger (ProjectBackend.CONFIG_PREFIX + this.prefix + CLIPS_SOURCE, 0);
        final ObservableList<Toggle> toggles = this.arrangementOrScenesGroup.getToggles ();
        this.arrangementOrScenesGroup.selectToggle (toggles.get (sourceIndex == 1 ? 1 : 0));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig configuration)
    {
        configuration.setInteger (ProjectBackend.CONFIG_PREFIX + this.prefix + CLIPS_SOURCE, this.arrangementOrScenesGroup.getToggles ().get (1).isSelected () ? 1 : 0);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.isArrangement = !this.arrangementOrScenesGroup.getToggles ().get (1).isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        final String value = parameters.remove (this.prefix + CLIPS_SOURCE);
        this.isArrangement = value == null || CLIPS_SOURCE_ARRANGEMENT.equalsIgnoreCase (value);
        if (this.isArrangement || CLIPS_SOURCE_SCENES.equalsIgnoreCase (value))
            return true;
        notifier.logError ("IDS_PROJECT_CLI_WRONG_CLIPS_SOURCE", this.prefix + CLIPS_SOURCE, value);
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String []
        {
            this.prefix + CLIPS_SOURCE
        };
    }


    /**
     * Should the arrangement or the scenes be converted?
     *
     * @return True if the arrangement should be converted otherwise the scenes
     */
    public boolean isArrangement ()
    {
        return this.isArrangement;
    }
}
