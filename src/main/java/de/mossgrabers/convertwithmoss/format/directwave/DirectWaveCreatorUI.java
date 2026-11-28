// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.directwave;

import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.Pane;


/**
 * Settings for the DirectWave creator.
 *
 * @author Jürgen Moßgraber
 */
public class DirectWaveCreatorUI implements ICoreTaskSettings
{
    private static final String    DIRECTWAVE_MONOLITHIC = "DirectWaveMonolithic";
    private static final String [] CLI_PARAMETER_NAMES   =
    {
        DIRECTWAVE_MONOLITHIC
    };

    private CheckBox               monolithicCheckBox;
    private boolean                monolithic            = true;


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        panel.createSeparator ("@IDS_OUTPUT_FORMAT");
        this.monolithicCheckBox = panel.createCheckBox ("@IDS_DWP_MONOLITHIC");
        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        this.monolithicCheckBox.setSelected (config.getBoolean (DIRECTWAVE_MONOLITHIC, true));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        config.setBoolean (DIRECTWAVE_MONOLITHIC, this.monolithicCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.monolithic = this.monolithicCheckBox.isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        this.monolithic = ICoreTaskSettings.parseBoolean (parameters.remove (DIRECTWAVE_MONOLITHIC), true);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return CLI_PARAMETER_NAMES;
    }


    /**
     * Should the samples be embedded into the DWP file?
     *
     * @return True to write a monolithic DWP file which carries all of its samples, false to write
     *         the samples as WAV files into a folder named like the program next to the DWP file
     */
    public boolean isMonolithic ()
    {
        return this.monolithic;
    }
}
