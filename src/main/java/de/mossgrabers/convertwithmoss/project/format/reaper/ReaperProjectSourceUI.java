// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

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
 * Settings for the Reaper project source.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperProjectSourceUI implements ICoreTaskSettings
{
    private static final String DO_NOT_COMPRESS_AUDIO_FILES = "DoNotCompressAudioFiles";

    private final String        prefix;

    private CheckBox            doNotCompressAudioFilesCheckBox;
    private boolean             doNotCompressAudioFiles;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public ReaperProjectSourceUI (final String prefix)
    {
        this.prefix = prefix;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        this.doNotCompressAudioFilesCheckBox = panel.createCheckBox ("@IDS_DO_NOT_COMPRESS_AUDIO_FILES");
        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig configuration)
    {
        this.doNotCompressAudioFilesCheckBox.setSelected (configuration.getBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + DO_NOT_COMPRESS_AUDIO_FILES, false));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig configuration)
    {
        configuration.setBoolean (ProjectBackend.CONFIG_PREFIX + this.prefix + DO_NOT_COMPRESS_AUDIO_FILES, this.doNotCompressAudioFilesCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.doNotCompressAudioFiles = this.doNotCompressAudioFilesCheckBox.isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        this.doNotCompressAudioFiles = ICoreTaskSettings.parseBoolean (parameters.remove (this.prefix + DO_NOT_COMPRESS_AUDIO_FILES), false);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String []
        {
            this.prefix + DO_NOT_COMPRESS_AUDIO_FILES
        };
    }


    /**
     * Should the audio files only be referenced instead of adding them to the project?
     *
     * @return True if enabled
     */
    public boolean doNotCompressAudioFiles ()
    {
        return this.doNotCompressAudioFiles;
    }
}
