// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.battery;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Pane;


/**
 * Settings for the Battery creator.
 *
 * @author Jürgen Moßgraber
 */
public class BatteryCreatorUI extends WavChunkSettingsUI
{
    private static final String IDS_OUTPUT_FORMAT = "IDS_OUTPUT_FORMAT";


    /** The supported output formats in the order of the radio buttons. */
    public enum OutputFormat
    {
        /** Battery 1 kit (*.kit), which can be opened by Battery 1 to 3. */
        BATTERY_1,
        /** Battery 4 kit (*.nbkt). */
        BATTERY_4
    }


    private static final String BATTERY_OUTPUT_FORMAT = "BatteryOutputFormat";

    private ToggleGroup         outputFormatGroup;
    private OutputFormat        outputFormat          = OutputFormat.BATTERY_4;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public BatteryCreatorUI (final String prefix)
    {
        super (prefix);
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@IDS_OUTPUT_FORMAT");

        this.outputFormatGroup = new ToggleGroup ();
        final RadioButton order1 = panel.createRadioButton ("@IDS_BATTERY_1");
        order1.setAccessibleHelp (Functions.getMessage (IDS_OUTPUT_FORMAT));
        order1.setToggleGroup (this.outputFormatGroup);
        final RadioButton order2 = panel.createRadioButton ("@IDS_BATTERY_4");
        order2.setAccessibleHelp (Functions.getMessage (IDS_OUTPUT_FORMAT));
        order2.setToggleGroup (this.outputFormatGroup);

        this.addWavChunkOptions (panel).getStyleClass ().add ("titled-separator-pane");

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        final int formatIndex = config.getInteger (BATTERY_OUTPUT_FORMAT, OutputFormat.BATTERY_4.ordinal ());
        final ObservableList<Toggle> toggles = this.outputFormatGroup.getToggles ();
        this.outputFormatGroup.selectToggle (toggles.get (formatIndex >= 0 && formatIndex < toggles.size () ? formatIndex : OutputFormat.BATTERY_4.ordinal ()));

        super.loadSettings (config);
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        final ObservableList<Toggle> toggles = this.outputFormatGroup.getToggles ();
        for (int i = 0; i < toggles.size (); i++)
            if (toggles.get (i).isSelected ())
            {
                config.setInteger (BATTERY_OUTPUT_FORMAT, i);
                break;
            }

        super.saveSettings (config);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        if (!super.checkSettingsUI (notifier))
            return false;

        final int selected = Functions.getSelectedToggleIndex (this.outputFormatGroup);
        final OutputFormat [] formats = OutputFormat.values ();
        this.outputFormat = selected < 0 || selected >= formats.length ? OutputFormat.BATTERY_4 : formats[selected];
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        if (!super.checkSettingsCLI (notifier, parameters))
            return false;

        // The output format is the Battery version: 1 or 4, Battery 4 is the default
        final String value = parameters.remove (BATTERY_OUTPUT_FORMAT);
        if (value == null || value.isBlank () || "4".equals (value.trim ()))
            this.outputFormat = OutputFormat.BATTERY_4;
        else if ("1".equals (value.trim ()))
            this.outputFormat = OutputFormat.BATTERY_1;
        else
        {
            notifier.logError ("IDS_CLI_UNKNOWN_OUTPUT_FORMAT", value);
            return false;
        }

        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        final List<String> parameterNames = new ArrayList<> (Arrays.asList (super.getCLIParameterNames ()));
        parameterNames.add (BATTERY_OUTPUT_FORMAT);
        return parameterNames.toArray (new String [parameterNames.size ()]);
    }


    /**
     * Get the format to create.
     *
     * @return The output format
     */
    public OutputFormat getOutputFormat ()
    {
        return this.outputFormat;
    }
}
