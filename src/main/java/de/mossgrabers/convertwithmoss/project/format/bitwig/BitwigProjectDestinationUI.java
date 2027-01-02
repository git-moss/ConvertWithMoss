// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.convertwithmoss.project.core.ProjectBackend;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;


/**
 * Settings for the Bitwig project destination.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigProjectDestinationUI implements ICoreTaskSettings
{
    private static final String USE_BUILTIN_DEVICES = "UseBuiltinDevices";

    private final String        prefix;

    private CheckBox            useBuiltinDevicesCheckBox;
    private boolean             useBuiltinDevices;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public BitwigProjectDestinationUI (final String prefix)
    {
        this.prefix = prefix;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        this.useBuiltinDevicesCheckBox = panel.createCheckBox ("@IDS_USE_BUILTIN_DEVICES");
        final Label label = panel.createLabel ("@IDS_BITWIG_PROJECT_NOTE");
        label.setStyle ("-fx-font-style: italic;");
        label.setWrapText (true);
        panel.addComponent (label);
        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig configuration)
    {
        this.useBuiltinDevicesCheckBox.setSelected (configuration.getBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + USE_BUILTIN_DEVICES, false));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig configuration)
    {
        configuration.setBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + USE_BUILTIN_DEVICES, this.useBuiltinDevicesCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.useBuiltinDevices = this.useBuiltinDevicesCheckBox.isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        this.useBuiltinDevices = ICoreTaskSettings.parseBoolean (parameters.remove (this.prefix + USE_BUILTIN_DEVICES), false);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String []
        {
            this.prefix + USE_BUILTIN_DEVICES
        };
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
