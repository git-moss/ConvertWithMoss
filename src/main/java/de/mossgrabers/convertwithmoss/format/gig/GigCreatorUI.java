// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.gig;

import java.util.Locale;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.Pane;


/**
 * Settings for the GigaStudio creator.
 *
 * @author Jürgen Moßgraber
 */
public class GigCreatorUI implements ICoreTaskSettings
{
    private static final String GIG_VERSION     = "GigVersion";
    /** The newest version is the default. */
    private static final int    DEFAULT_VERSION = 3;

    private ComboBox<String>    versionBox;
    private int                 version         = DEFAULT_VERSION;


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@IDS_GIG_FORMAT_VERSION");
        this.versionBox = new ComboBox<> ();
        this.versionBox.getItems ().addAll (Functions.getText ("@IDS_GIG_VERSION_1"), Functions.getText ("@IDS_GIG_VERSION_2"), Functions.getText ("@IDS_GIG_VERSION_3"));
        this.versionBox.setMaxWidth (Double.MAX_VALUE);
        panel.addComponent (this.versionBox);

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        this.versionBox.getSelectionModel ().select (Math.clamp (config.getInteger (GIG_VERSION, DEFAULT_VERSION), 1, 3) - 1);
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        config.setInteger (GIG_VERSION, this.versionBox.getSelectionModel ().getSelectedIndex () + 1);
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.version = Math.clamp (this.versionBox.getSelectionModel ().getSelectedIndex () + 1L, 1, 3);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        final String value = parameters.remove (GIG_VERSION);
        if (value == null)
        {
            this.version = DEFAULT_VERSION;
            return true;
        }

        switch (value.trim ().toLowerCase (Locale.US))
        {
            case "1", "gigasampler":
                this.version = 1;
                break;
            case "2", "gigastudio2":
                this.version = 2;
                break;
            case "3", "gigastudio3":
                this.version = 3;
                break;
            default:
                notifier.logError ("IDS_CLI_UNKNOWN_OUTPUT_FORMAT", value);
                return false;
        }
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public String [] getCLIParameterNames ()
    {
        return new String []
        {
            GIG_VERSION
        };
    }


    /**
     * Get the version of the format to write.
     *
     * @return 1 = GigaSampler, 2 = GigaStudio 2, 3 = GigaStudio 3
     */
    public int getVersion ()
    {
        return this.version;
    }
}
