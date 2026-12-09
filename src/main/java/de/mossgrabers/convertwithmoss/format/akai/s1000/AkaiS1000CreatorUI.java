// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s1000;

import java.util.Locale;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.geometry.Orientation;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.Pane;


/**
 * Settings for the Akai S1000/S3000 creator. The S1000 format can be loaded by all samplers of the
 * S1000 and S3000 series, the S3000 format adds the parameters of the S3000 (e.g. the waveform of
 * the LFOs and the filter resonance). Optionally, each group is written as a separate program
 * instead of combining all groups of a multi-sample in one program.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS1000CreatorUI implements ICoreTaskSettings
{
    private static final String TARGET_FORMAT            = "TargetFormat";
    private static final String WRITE_GROUPS_AS_PROGRAMS = "WriteGroupsAsPrograms";

    private final String        prefix;
    private ComboBox<String>    targetFormatBox;
    private CheckBox            writeGroupsAsProgramsCheckBox;
    private boolean             isS3000                  = false;
    private boolean             writeGroupsAsPrograms    = false;


    /**
     * Constructor.
     *
     * @param prefix The prefix to use for the identifier
     */
    public AkaiS1000CreatorUI (final String prefix)
    {
        this.prefix = prefix;
    }


    /** {@inheritDoc} */
    @Override
    public Pane getEditPane ()
    {
        final BoxPanel panel = new BoxPanel (Orientation.VERTICAL);

        panel.createSeparator ("@IDS_S1000_TARGET_FORMAT");
        this.targetFormatBox = new ComboBox<> ();
        this.targetFormatBox.getItems ().addAll (Functions.getText ("@IDS_S1000_FORMAT_S1000"), Functions.getText ("@IDS_S1000_FORMAT_S3000"));
        this.targetFormatBox.setMaxWidth (Double.MAX_VALUE);
        panel.addComponent (this.targetFormatBox);

        panel.createSeparator ("@IDS_S1000_DESTINATION_OPTIONS");
        this.writeGroupsAsProgramsCheckBox = panel.createCheckBox ("@IDS_S1000_WRITE_GROUPS_AS_PROGRAMS");

        return panel.getPane ();
    }


    /** {@inheritDoc} */
    @Override
    public void loadSettings (final BasicConfig config)
    {
        this.targetFormatBox.getSelectionModel ().select (Math.clamp (config.getInteger (this.prefix + TARGET_FORMAT, 0), 0, 1));
        this.writeGroupsAsProgramsCheckBox.setSelected (config.getBoolean (this.prefix + WRITE_GROUPS_AS_PROGRAMS, false));
    }


    /** {@inheritDoc} */
    @Override
    public void saveSettings (final BasicConfig config)
    {
        config.setInteger (this.prefix + TARGET_FORMAT, this.targetFormatBox.getSelectionModel ().getSelectedIndex ());
        config.setBoolean (this.prefix + WRITE_GROUPS_AS_PROGRAMS, this.writeGroupsAsProgramsCheckBox.isSelected ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsUI (final INotifier notifier)
    {
        this.isS3000 = this.targetFormatBox.getSelectionModel ().getSelectedIndex () == 1;
        this.writeGroupsAsPrograms = this.writeGroupsAsProgramsCheckBox.isSelected ();
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkSettingsCLI (final INotifier notifier, final Map<String, String> parameters)
    {
        final String groupsValue = parameters.remove (this.prefix + WRITE_GROUPS_AS_PROGRAMS);
        this.writeGroupsAsPrograms = ICoreTaskSettings.parseBoolean (groupsValue, false);

        final String value = parameters.remove (this.prefix + TARGET_FORMAT);
        if (value == null)
        {
            this.isS3000 = false;
            return true;
        }

        switch (value.trim ().toLowerCase (Locale.US))
        {
            case "s1000":
                this.isS3000 = false;
                break;
            case "s3000":
                this.isS3000 = true;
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
            this.prefix + TARGET_FORMAT,
            this.prefix + WRITE_GROUPS_AS_PROGRAMS
        };
    }


    /**
     * Should S3000 programs and samples be written?
     *
     * @return True to write the S3000 format, false to write the S1000 format
     */
    public boolean isS3000 ()
    {
        return this.isS3000;
    }


    /**
     * Should each group be written as a separate program? Otherwise all groups of a multi-sample
     * are combined in one program.
     *
     * @return True to write a program for each group
     */
    public boolean isWriteGroupsAsPrograms ()
    {
        return this.writeGroupsAsPrograms;
    }
}
