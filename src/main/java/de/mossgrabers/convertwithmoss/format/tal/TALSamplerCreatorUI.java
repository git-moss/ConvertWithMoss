// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.tal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.creator.SampleFileFormat;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.control.TitledSeparator;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Pane;


/**
 * Settings for the TAL Sampler creator.
 *
 * @author Jürgen Moßgraber
 */
public class TALSamplerCreatorUI extends WavChunkSettingsUI
{
    private static final String FILE_VERSION = "FileVersion";

    private final String        fileVersionProperty;
    private ToggleGroup         fileVersionGroup;
    private RadioButton         version4Button;
    private RadioButton         version5Button;
    private int                 fileVersion  = TALSamplerConstants.VERSION_5;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public TALSamplerCreatorUI (final String prefix)
    {
        super (prefix, true, false, false, false, SampleFileFormat.WAV, SampleFileFormat.AIFF, SampleFileFormat.FLAC);

        this.fileVersionProperty = prefix + FILE_VERSION;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@IDS_TAL_FILE_VERSION");
        this.fileVersionGroup = new ToggleGroup ();
        this.version4Button = panel.createRadioButton ("@IDS_TAL_FILE_VERSION_4");
        this.version5Button = panel.createRadioButton ("@IDS_TAL_FILE_VERSION_5");
        for (final RadioButton button: new RadioButton []
        {
            this.version4Button,
            this.version5Button
        })
        {
            button.setAccessibleHelp (Functions.getMessage ("IDS_TAL_FILE_VERSION"));
            button.setToggleGroup (this.fileVersionGroup);
        }

        final TitledSeparator separator = this.addWavChunkOptions (panel);
        separator.getStyleClass ().add ("titled-separator-pane");

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        final int version = config.getInteger (this.fileVersionProperty, TALSamplerConstants.VERSION_5);
        this.fileVersionGroup.selectToggle (version == TALSamplerConstants.VERSION_4 ? this.version4Button : this.version5Button);

        super.loadSettings (config);
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        config.setInteger (this.fileVersionProperty, this.getSelectedFileVersion ());

        super.saveSettings (config);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        if (!super.checkSettingsUI (notifier))
            return false;

        this.fileVersion = this.getSelectedFileVersion ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        if (!super.checkSettingsCLI (notifier, parameters))
            return false;

        final String value = parameters.remove (this.fileVersionProperty);
        if (value == null || value.isBlank ())
        {
            this.fileVersion = TALSamplerConstants.VERSION_5;
            return true;
        }

        for (final int version: new int []
        {
            TALSamplerConstants.VERSION_4,
            TALSamplerConstants.VERSION_5
        })
            if (Integer.toString (version).equals (value.trim ()))
            {
                this.fileVersion = version;
                return true;
            }
        notifier.logError ("IDS_TAL_CLI_FILE_VERSION", this.fileVersionProperty);
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        final List<String> parameterNames = new ArrayList<> (Arrays.asList (super.getCLIParameterNames ()));
        parameterNames.add (this.fileVersionProperty);
        return parameterNames.toArray (new String [parameterNames.size ()]);
    }


    /**
     * Get the version of the file format to write.
     *
     * @return The version, either 12 or 14
     */
    public int getFileVersion ()
    {
        return this.fileVersion;
    }


    /**
     * Get the version which is selected in the user interface.
     *
     * @return The version
     */
    private int getSelectedFileVersion ()
    {
        return this.version4Button.isSelected () ? TALSamplerConstants.VERSION_4 : TALSamplerConstants.VERSION_5;
    }
}
