// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.control.TitledSeparator;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Pane;


/**
 * Settings for the MPC5000 creator.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiMPC5000CreatorUI extends WavChunkSettingsUI
{
    /**
     * The type of the program to create.
     */
    public enum ProgramType
    {
        /** A drum program if each zone covers only 1 key, otherwise a keygroup program. */
        AUTOMATIC,
        /** Always create a keygroup program. */
        KEYGROUP,
        /** Always create a drum program. */
        DRUM
    }


    private static final String PROGRAM_TYPE = "ProgramType";

    private final String        programTypeProperty;
    private ToggleGroup         programTypeGroup;
    private ProgramType         programType  = ProgramType.AUTOMATIC;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public AkaiMPC5000CreatorUI (final String prefix)
    {
        super (prefix, false, false, true, false);

        this.programTypeProperty = prefix + PROGRAM_TYPE;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@IDS_MPC5000_PROGRAM_TYPE");
        this.programTypeGroup = new ToggleGroup ();
        for (final String label: new String []
        {
            "@IDS_MPC5000_PROGRAM_TYPE_AUTOMATIC",
            "@IDS_MPC5000_PROGRAM_TYPE_KEYGROUP",
            "@IDS_MPC5000_PROGRAM_TYPE_DRUM"
        })
        {
            final RadioButton button = panel.createRadioButton (label);
            button.setAccessibleHelp (Functions.getMessage ("IDS_MPC5000_PROGRAM_TYPE"));
            button.setToggleGroup (this.programTypeGroup);
        }

        final TitledSeparator separator = this.addWavChunkOptions (panel);
        separator.getStyleClass ().add ("titled-separator-pane");

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        final int index = Math.clamp (config.getInteger (this.programTypeProperty, ProgramType.AUTOMATIC.ordinal ()), 0, ProgramType.values ().length - 1);
        this.programTypeGroup.selectToggle (this.programTypeGroup.getToggles ().get (index));

        super.loadSettings (config);
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        config.setInteger (this.programTypeProperty, this.getSelectedProgramType ().ordinal ());

        super.saveSettings (config);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        if (!super.checkSettingsUI (notifier))
            return false;

        this.programType = this.getSelectedProgramType ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        if (!super.checkSettingsCLI (notifier, parameters))
            return false;

        final String value = parameters.remove (this.programTypeProperty);
        if (value == null || value.isBlank ())
        {
            this.programType = ProgramType.AUTOMATIC;
            return true;
        }

        final ProgramType [] programTypes = ProgramType.values ();
        try
        {
            final int index = Integer.parseInt (value.trim ());
            if (index >= 0 && index < programTypes.length)
            {
                this.programType = programTypes[index];
                return true;
            }
        }
        catch (final NumberFormatException _)
        {
            // Reported below
        }
        notifier.logError ("IDS_MPC5000_CLI_PROGRAM_TYPE", this.programTypeProperty);
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        final List<String> parameterNames = new ArrayList<> (Arrays.asList (super.getCLIParameterNames ()));
        parameterNames.add (this.programTypeProperty);
        return parameterNames.toArray (new String [parameterNames.size ()]);
    }


    /**
     * Get the type of the program to create.
     *
     * @return The type
     */
    public ProgramType getProgramType ()
    {
        return this.programType;
    }


    /**
     * Get the type of the program which is selected in the user interface.
     *
     * @return The type
     */
    private ProgramType getSelectedProgramType ()
    {
        final List<Toggle> toggles = this.programTypeGroup.getToggles ();
        for (int i = 0; i < toggles.size (); i++)
            if (toggles.get (i).isSelected ())
                return ProgramType.values ()[i];
        return ProgramType.AUTOMATIC;
    }
}
