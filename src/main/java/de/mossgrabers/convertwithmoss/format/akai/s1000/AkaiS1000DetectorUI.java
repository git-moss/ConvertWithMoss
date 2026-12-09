// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s1000;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.Pane;


/**
 * Settings for reading Akai S1000/S3000 disk images. Used by the Akai S1000/S3000 detector and the
 * ISO/IMG detector.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS1000DetectorUI extends MetadataSettingsUI
{
    private static final String COMBINE_LAYERED_PROGRAMS = "CombineLayeredPrograms";

    private CheckBox            combineLayeredProgramsCheckBox;
    private boolean             combineLayeredPrograms   = true;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the properties tags
     */
    public AkaiS1000DetectorUI (final String prefix)
    {
        super (prefix);
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        // -----------------------------------------------------------
        // Options

        panel.createSeparator ("@IDS_S1000_SOURCE_OPTIONS");

        this.combineLayeredProgramsCheckBox = panel.createCheckBox ("@IDS_S1000_COMBINE_LAYERED_PROGRAMS");

        // -----------------------------------------------------------
        // Metadata

        this.addTo (panel);
        this.getSeparator ().getStyleClass ().add ("titled-separator-pane");
        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        super.saveSettings (config);

        config.setBoolean (this.prefix + COMBINE_LAYERED_PROGRAMS, this.combineLayeredProgramsCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        super.loadSettings (config);

        this.combineLayeredProgramsCheckBox.setSelected (config.getBoolean (this.prefix + COMBINE_LAYERED_PROGRAMS, true));
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        if (!super.checkSettingsUI (notifier))
            return false;

        this.combineLayeredPrograms = this.combineLayeredProgramsCheckBox.isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        if (!super.checkSettingsCLI (notifier, parameters))
            return false;

        final String value = parameters.remove (this.prefix + COMBINE_LAYERED_PROGRAMS);
        this.combineLayeredPrograms = value == null || ICoreTaskSettings.parseBoolean (value, true);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        final List<String> parameterNames = new ArrayList<> (Arrays.asList (super.getCLIParameterNames ()));
        parameterNames.add (this.prefix + COMBINE_LAYERED_PROGRAMS);
        return parameterNames.toArray (new String [parameterNames.size ()]);
    }


    /**
     * Should the programs which the sampler plays layered (same MIDI program number and channel) be
     * combined into one multi-sample, each program becoming a group?
     *
     * @return True to combine them, false to create a multi-sample for each program
     */
    public boolean isCombineLayeredPrograms ()
    {
        return this.combineLayeredPrograms;
    }
}
