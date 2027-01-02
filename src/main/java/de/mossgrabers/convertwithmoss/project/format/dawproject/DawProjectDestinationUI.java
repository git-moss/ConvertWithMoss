// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.dawproject;

import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.convertwithmoss.project.core.ProjectBackend;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.Pane;


/**
 * Settings for the DAWproject destination.
 *
 * @author Jürgen Moßgraber
 */
public class DawProjectDestinationUI implements ICoreTaskSettings
{
    private static final String REPLACE_ARRANGEMENT = "ReplaceArrangement";
    private static final String USE_BUILTIN_DEVICES = "UseBuiltinDevices";

    private final String        prefix;

    private CheckBox            replaceArrangementCheckBox;
    private CheckBox            useBuiltinDevicesCheckBox;
    private boolean             replaceArrangement;
    private boolean             useBuiltinDevices;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public DawProjectDestinationUI (final String prefix)
    {
        this.prefix = prefix;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        this.replaceArrangementCheckBox = panel.createCheckBox ("@IDS_REPLACE_ARRANGEMENT");
        this.useBuiltinDevicesCheckBox = panel.createCheckBox ("@IDS_USE_BUILTIN_DEVICES");
        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig configuration)
    {
        this.replaceArrangementCheckBox.setSelected (configuration.getBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + REPLACE_ARRANGEMENT, false));
        this.useBuiltinDevicesCheckBox.setSelected (configuration.getBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + USE_BUILTIN_DEVICES, false));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig configuration)
    {
        configuration.setBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + REPLACE_ARRANGEMENT, this.replaceArrangementCheckBox.isSelected ());
        configuration.setBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + USE_BUILTIN_DEVICES, this.useBuiltinDevicesCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.replaceArrangement = this.replaceArrangementCheckBox.isSelected ();
        this.useBuiltinDevices = this.useBuiltinDevicesCheckBox.isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        this.replaceArrangement = ICoreTaskSettings.parseBoolean (parameters.remove (this.prefix + REPLACE_ARRANGEMENT), false);
        this.useBuiltinDevices = ICoreTaskSettings.parseBoolean (parameters.remove (this.prefix + USE_BUILTIN_DEVICES), false);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String []
        {
            this.prefix + REPLACE_ARRANGEMENT,
            this.prefix + USE_BUILTIN_DEVICES
        };
    }


    /**
     * Should the arrangement be replaced with the clips of the clip launcher?
     *
     * @return True if enabled
     */
    public boolean replaceArrangement ()
    {
        return this.replaceArrangement;
    }


    /**
     * Should the plug-ins of Reaper be converted to built-in devices?
     *
     * @return True if enabled
     */
    public boolean useBuiltinDevices ()
    {
        return this.useBuiltinDevices;
    }
}
