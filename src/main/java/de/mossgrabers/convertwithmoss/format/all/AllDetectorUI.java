// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.all;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;


/**
 * Settings for the detector of all formats. It only has an option for the sample files. The
 * settings of the formats are the ones of their own source tabs.
 *
 * @author Jürgen Moßgraber
 */
public class AllDetectorUI implements ICoreTaskSettings
{
    private static final String           CONVERT_SAMPLE_FILES = "ConvertSampleFiles";

    private final String                  prefix;
    private final List<ICoreTaskSettings> formatSettings;
    private final ICoreTaskSettings       sampleFileSettings;

    private CheckBox                      convertSampleFilesCheckBox;
    private boolean                       convertSampleFiles   = false;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the properties tags
     * @param formatSettings The settings of all formats except the sample files
     * @param sampleFileSettings The settings of the sample files
     */
    public AllDetectorUI (final String prefix, final List<ICoreTaskSettings> formatSettings, final ICoreTaskSettings sampleFileSettings)
    {
        this.prefix = prefix;
        this.formatSettings = formatSettings;
        this.sampleFileSettings = sampleFileSettings;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@IDS_ALL_OPTIONS");
        this.convertSampleFilesCheckBox = panel.createCheckBox ("@IDS_ALL_CONVERT_SAMPLE_FILES", "@IDS_ALL_CONVERT_SAMPLE_FILES_TOOLTIP");
        final Label infoLabel = new Label (Functions.getText ("@IDS_ALL_SETTINGS_INFO"));
        infoLabel.setWrapText (true);
        panel.addComponent (infoLabel);

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig configuration)
    {
        configuration.setBoolean (this.prefix + CONVERT_SAMPLE_FILES, this.convertSampleFilesCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig configuration)
    {
        this.convertSampleFilesCheckBox.setSelected (configuration.getBoolean (this.prefix + CONVERT_SAMPLE_FILES, false));
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.convertSampleFiles = this.convertSampleFilesCheckBox.isSelected ();

        for (final ICoreTaskSettings settings: this.formatSettings)
            if (!settings.checkSettingsUI (notifier))
                return false;
        return !this.convertSampleFiles || this.sampleFileSettings.checkSettingsUI (notifier);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        this.convertSampleFiles = ICoreTaskSettings.parseBoolean (parameters.remove (this.prefix + CONVERT_SAMPLE_FILES), false);

        final List<ICoreTaskSettings> usedSettings = new ArrayList<> (this.formatSettings);
        if (this.convertSampleFiles)
            usedSettings.add (this.sampleFileSettings);

        // Each format removes the parameters it uses but some of them are used by several formats
        // (SoundFont 1 and 2)
        final Map<String, String> allParameters = new HashMap<> (parameters);
        for (final ICoreTaskSettings settings: usedSettings)
        {
            final Map<String, String> formatParameters = new HashMap<> (allParameters);
            if (!settings.checkSettingsCLI (notifier, formatParameters))
                return false;
            parameters.keySet ().retainAll (formatParameters.keySet ());
        }
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        final List<String> parameterNames = new ArrayList<> ();
        parameterNames.add (this.prefix + CONVERT_SAMPLE_FILES);
        for (final ICoreTaskSettings settings: this.formatSettings)
            Collections.addAll (parameterNames, settings.getCLIParameterNames ());
        Collections.addAll (parameterNames, this.sampleFileSettings.getCLIParameterNames ());
        return parameterNames.toArray (new String [parameterNames.size ()]);
    }


    /**
     * Should sample files be converted which are not related to a file of one of the formats?
     *
     * @return True to convert them
     */
    public boolean isConvertSampleFiles ()
    {
        return this.convertSampleFiles;
    }
}
