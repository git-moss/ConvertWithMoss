// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.battery;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.format.ni.kontakt.KontaktCreator;
import de.mossgrabers.convertwithmoss.format.ni.kontakt.type.kontakt5.Kontakt5Format;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Creator for Native Instruments Battery kits. Either a Battery 4 kit (*.nbkt) or a Battery 1 kit
 * (*.kit) is written, which Battery 2 and 3 can open as well. A Battery 4 kit contains a Kontakt
 * program, a Battery 1 kit is an XML document. The samples are stored in a folder next to the kit
 * which is named after the kit followed by ' samples'.
 *
 * @author Jürgen Moßgraber
 */
public class BatteryCreator extends AbstractWavCreator<BatteryCreatorUI>
{
    private static final String  SAMPLE_FOLDER_POSTFIX = " samples";
    private static final String  INDENT_SLOT           = "    ";
    private static final String  INDENT_SLOT_ATTRIBUTE = "                ";
    private static final String  INDENT_SAMPLE         = "        ";
    private static final String  TAG_BATTERY           = "Battery";
    private static final byte [] BATTERY4_TEMPLATE;

    static
    {
        try
        {
            BATTERY4_TEMPLATE = Functions.rawFileFor ("de/mossgrabers/convertwithmoss/templates/nki/Battery4Template.nbkt");
        }
        catch (final IOException ex)
        {
            throw new RuntimeException (ex);
        }
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BatteryCreator (final INotifier notifier)
    {
        super ("NI Battery", TAG_BATTERY, notifier, new BatteryCreatorUI (TAG_BATTERY));
    }


    /** {@inheritDoc} */
    @Override
    protected boolean requiresRewrite (final DestinationAudioFormat destinationFormat)
    {
        // Battery 4 uses the Kontakt engine, which plays the content of a chunk which is stored in
        // front of the audio data (e.g. a broadcast audio chunk) as audio. Since a source sample
        // might contain such a chunk, the samples are always rewritten, which stores all
        // additional chunks behind the audio data.
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        if (multisampleSource.getNonEmptyGroups (true).isEmpty ())
        {
            this.notifier.logError ("IDS_ERR_NO_GROUPS_IN_SOURCE");
            return;
        }

        if (this.settingsConfiguration.getOutputFormat () == BatteryCreatorUI.OutputFormat.BATTERY_4)
            this.createBattery4Kit (destinationFolder, multisampleSource);
        else
            this.createBattery1Kit (destinationFolder, multisampleSource);

        this.progress.notifyDone ();
    }


    /**
     * Create a Battery 4 kit (*.nbkt). The kit contains a Kontakt program in which each group is
     * one cell. It is created from an empty kit saved by Battery 4.
     *
     * @param destinationFolder Where to create the kit
     * @param multisampleSource The multi-sample
     * @throws IOException Could not store the kit
     */
    private void createBattery4Kit (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final String kitName = SafeFileNames.create (multisampleSource.getName ());
        final File kitFile = this.createUniqueFilename (destinationFolder, kitName, "nbkt");
        this.notifier.log ("IDS_NOTIFY_STORING", kitFile.getAbsolutePath ());

        // Each cell becomes a group of the program
        final List<IGroup> cellGroups = new ArrayList<> ();
        for (final Cell cell: this.createCells (multisampleSource, BatteryKitConstants.MAX_CELLS_BATTERY4))
        {
            final IGroup cellGroup = new DefaultGroup (cell.label ());
            cellGroup.setTrigger (cell.group ().getTrigger ());
            cellGroup.setKeySwitch (cell.group ().getKeySwitch ());
            for (final ISampleZone zone: cell.zones ())
                cellGroup.addSampleZone (zone);
            cellGroups.add (cellGroup);
        }
        multisampleSource.setGroups (cellGroups);

        final String kitFileName = kitFile.getName ();
        final String safeSampleFolderName = kitFileName.substring (0, kitFileName.length () - 5) + SAMPLE_FOLDER_POSTFIX;
        final File sampleFolder = new File (destinationFolder, safeSampleFolderName);
        safeCreateDirectory (sampleFolder);
        final int sizeOfSamples = KontaktCreator.calculateSampleSize (this.writeSamples (sampleFolder, multisampleSource));

        try (final FileOutputStream out = new FileOutputStream (kitFile))
        {
            new Kontakt5Format (this.notifier).writeInstrument (out, safeSampleFolderName, multisampleSource, sizeOfSamples, BATTERY4_TEMPLATE, ".nbkt", TAG_BATTERY);
        }
    }


    /**
     * Create a Battery 1 kit (*.kit).
     *
     * @param destinationFolder Where to create the kit
     * @param multisampleSource The multi-sample
     * @throws IOException Could not store the kit
     */
    private void createBattery1Kit (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final String kitName = SafeFileNames.create (multisampleSource.getName ());
        final File kitFile = this.createUniqueFilename (destinationFolder, kitName, "kit");
        this.notifier.log ("IDS_NOTIFY_STORING", kitFile.getAbsolutePath ());

        final List<Cell> cells = this.createCells (multisampleSource, BatteryKitConstants.MAX_CELLS);

        try (final FileWriter writer = new FileWriter (kitFile, StandardCharsets.UTF_8))
        {
            writer.write (this.createKit (multisampleSource, cells));
        }

        // Battery looks up the samples in the folder which is named after the kit file
        final String kitFileName = kitFile.getName ();
        final File sampleFolder = new File (destinationFolder, kitFileName.substring (0, kitFileName.length () - 4) + SAMPLE_FOLDER_POSTFIX);
        safeCreateDirectory (sampleFolder);
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final Cell cell: cells)
            zones.addAll (cell.zones ());
        this.writeSamples (sampleFolder, multisampleSource, zones, DESTINATION_FORMAT);
    }


    /**
     * Distribute the zones across the cells of the kit. All zones of a group which play on the same
     * key range are combined in one cell as its velocity layers. Therefore, a group of a drum kit
     * becomes one cell, while a group which spreads its zones across the keyboard is split into
     * several cells.
     *
     * @param multisampleSource The multi-sample
     * @param maxCells The maximum number of cells of the kit
     * @return The cells, each contains its zones sorted by velocity
     */
    private List<Cell> createCells (final IMultisampleSource multisampleSource, final int maxCells)
    {
        final Map<String, Cell> cellMap = new LinkedHashMap<> ();
        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (true);
        for (int groupIndex = 0; groupIndex < groups.size (); groupIndex++)
        {
            final IGroup group = groups.get (groupIndex);
            for (final ISampleZone zone: group.getSampleZones ())
                cellMap.computeIfAbsent (groupIndex + ":" + getKeyLow (zone) + "-" + getKeyHigh (zone), _ -> new Cell (group, null, new ArrayList<> ())).zones ().add (zone);
        }

        // Label the cells, the cells of a group which was split into several cells are labelled
        // with the name of their first zone
        final Map<IGroup, Integer> cellsPerGroup = new HashMap<> ();
        for (final Cell cell: cellMap.values ())
            cellsPerGroup.merge (cell.group (), Integer.valueOf (1), Integer::sum);
        final Map<IGroup, List<String>> labelsPerGroup = new HashMap<> ();
        for (final Cell cell: cellMap.values ())
            labelsPerGroup.computeIfAbsent (cell.group (), _ -> new ArrayList<> ()).add (createLabel (cell.group (), cellsPerGroup.get (cell.group ()).intValue () > 1, cell.zones ()));
        for (final List<String> labels: labelsPerGroup.values ())
            removeCommonPrefix (labels);

        final List<Cell> cells = new ArrayList<> (cellMap.size ());
        final Map<IGroup, Integer> labelIndices = new HashMap<> ();
        for (final Cell cell: cellMap.values ())
        {
            final int labelIndex = labelIndices.merge (cell.group (), Integer.valueOf (1), Integer::sum).intValue () - 1;
            cells.add (new Cell (cell.group (), labelsPerGroup.get (cell.group ()).get (labelIndex), cell.zones ()));
        }

        if (cells.size () > maxCells)
        {
            this.notifier.logError ("IDS_BATTERY_TOO_MANY_CELLS", multisampleSource.getName (), Integer.toString (cells.size ()), Integer.toString (maxCells));
            cells.subList (maxCells, cells.size ()).clear ();
        }

        for (final Cell cell: cells)
            cell.zones ().sort (Comparator.comparingInt (ISampleZone::getVelocityLow));
        return cells;
    }


    /**
     * Create the text of the kit file. The layout is the same as the one of the kits written by
     * Battery 1.
     *
     * @param multisampleSource The multi-sample
     * @param cells The cells
     * @return The XML document as text
     */
    private String createKit (final IMultisampleSource multisampleSource, final List<Cell> cells)
    {
        final StringBuilder sb = new StringBuilder ();
        sb.append ("<?xml version=\"1.0\"?>\n");
        sb.append ('<').append (BatteryKitTag.ROOT);
        appendAttribute (sb, " ", BatteryKitTag.KIT_NAME, multisampleSource.getName ());
        appendAttribute (sb, " ", BatteryKitTag.KIT_VOLUME, formatDouble6 (1.0));
        appendAttribute (sb, " ", BatteryKitTag.KIT_VERSION, BatteryKitConstants.KIT_VERSION);
        sb.append (">\n");

        final String fileEnding = this.getSampleFileEnding ();
        for (int i = 0; i < cells.size (); i++)
            this.createCell (sb, i, cells.get (i), fileEnding);

        sb.append ("</").append (BatteryKitTag.ROOT).append (">\n");
        return sb.toString ();
    }


    /**
     * Create a cell (sample slot) element. The parameters of a cell apply to all of its velocity
     * layers, they are taken from its first zone.
     *
     * @param sb Where to append the element
     * @param index The index of the cell
     * @param cell The cell
     * @param fileEnding The file ending of the sample files
     */
    private void createCell (final StringBuilder sb, final int index, final Cell cell, final String fileEnding)
    {
        final List<ISampleZone> zones = cell.zones ();
        final ISampleZone firstZone = zones.get (0);
        final int keyLow = getKeyLow (firstZone);
        final int keyHigh = getKeyHigh (firstZone);

        int status = BatteryKitConstants.STATUS_DEFAULT;

        // Battery tracks the pitch only across a key range, a cell on a single key plays its
        // samples at the tuning of the cell
        final double keyTracking = firstZone.getKeyTracking ();
        final int zoneRoot = firstZone.getKeyRoot () < 0 ? keyLow : firstZone.getKeyRoot ();
        int rootKey = keyLow;
        double tuning = firstZone.getTuning ();
        if (keyTracking > 0 && keyLow != keyHigh)
        {
            status |= BatteryKitConstants.STATUS_KEY_TRACKING;
            rootKey = zoneRoot;
        }
        else
            tuning += (keyLow - zoneRoot) * keyTracking;

        int loopStart = 0;
        int loopLength = 4;
        final List<ISampleLoop> loops = firstZone.getLoops ();
        if (!loops.isEmpty ())
        {
            final ISampleLoop loop = loops.get (0);
            if (loop.getEnd () > loop.getStart ())
            {
                status |= BatteryKitConstants.STATUS_LOOP_ON;
                loopStart = Math.max (0, loop.getStart ());
                loopLength = loop.getEnd () - loopStart;
            }
        }

        final String label = cell.label ();
        final int velocityAmount = (int) Math.round (Math.clamp (firstZone.getAmplitudeVelocityModulator ().getDepth (), -1.0, 1.0) * 100.0);

        sb.append (INDENT_SLOT).append ('<').append (BatteryKitTag.SAMPLE_SLOT);
        appendAttribute (sb, " ", BatteryKitTag.SLOT_INDEX, Integer.toString (index));
        final String separator = "\n" + INDENT_SLOT_ATTRIBUTE;
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LABEL, label);
        appendAttribute (sb, separator, BatteryKitTag.SLOT_VOLUME, formatDouble6 (1.0));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_PAN, formatDouble6 ((Math.clamp (firstZone.getPanning (), -1.0, 1.0) + 1.0) / 2.0));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_OUTPUT, "0");
        appendAttribute (sb, separator, BatteryKitTag.SLOT_MUTE_GROUP, Integer.toString (Math.max (0, firstZone.getExclusiveGroup ())));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_MIDI_CHANNEL, Integer.toString (BatteryKitConstants.DEFAULT_MIDI_CHANNEL));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_ROOT_KEY, Integer.toString (rootKey));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_STATUS, Integer.toString (status));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LOW_KEY, Integer.toString (keyLow));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_HIGH_KEY, Integer.toString (keyHigh));

        // The envelope is not active, it only carries the default values
        appendAttribute (sb, separator, BatteryKitTag.SLOT_VOL_ATTACK, Integer.toString (BatteryKitConstants.DEFAULT_VOL_ATTACK));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_VOL_HOLD, Integer.toString (BatteryKitConstants.DEFAULT_VOL_HOLD));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_VOL_DECAY, Integer.toString (BatteryKitConstants.DEFAULT_VOL_DECAY));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_VOL_SUSTAIN, Integer.toString (BatteryKitConstants.DEFAULT_VOL_SUSTAIN));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_VOL_RELEASE, Integer.toString (BatteryKitConstants.DEFAULT_VOL_RELEASE));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_PITCH_DECAY1, Integer.toString (BatteryKitConstants.DEFAULT_PITCH_DECAY));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_PITCH_DECAY2, Integer.toString (BatteryKitConstants.DEFAULT_PITCH_DECAY));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_PITCH_BREAK, formatDouble6 (0.5));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_PITCH_AMOUNT, formatDouble6 (1.0));

        appendAttribute (sb, separator, BatteryKitTag.SLOT_PITCH, formatDouble6 (BatteryKitConstants.semitonesToPitch (tuning)));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LOOP_START, Integer.toString (loopStart));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LOOP_LENGTH, Integer.toString (loopLength));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LOOP_COUNT, Integer.toString (BatteryKitConstants.DEFAULT_LOOP_COUNT));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_SAMPLE_START, Integer.toString (Math.max (0, firstZone.getStart ())));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LOOP_START_UNIT, "0");
        appendAttribute (sb, separator, BatteryKitTag.SLOT_LOOP_LENGTH_UNIT, "0");
        appendAttribute (sb, separator, BatteryKitTag.SLOT_SAMPLE_START_UNIT, "0");
        appendAttribute (sb, separator, BatteryKitTag.SLOT_TUNING_UNIT, "0");
        appendAttribute (sb, separator, BatteryKitTag.SLOT_MASTER_AMOUNT, Integer.toString (BatteryKitConstants.DEFAULT_MASTER_AMOUNT));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_MOD_PRESET_NAME, "");

        // The first entry of the modulation matrix is the velocity to volume modulation
        for (int i = 0; i < BatteryKitConstants.NUM_MODULATION_ENTRIES; i++)
        {
            final boolean isVelocity = i == 0;
            appendAttribute (sb, separator, BatteryKitTag.SLOT_MOD_SOURCE + i, Integer.toString (isVelocity ? BatteryKitConstants.MOD_SOURCE_VELOCITY : 0));
            appendAttribute (sb, separator, BatteryKitTag.SLOT_MOD_DESTINATION + i, Integer.toString (isVelocity ? BatteryKitConstants.MOD_DESTINATION_VOLUME : 0));
            appendAttribute (sb, separator, BatteryKitTag.SLOT_MOD_AMOUNT + i, Integer.toString (isVelocity ? velocityAmount : 0));
        }

        appendAttribute (sb, separator, BatteryKitTag.SLOT_WAVESHAPER, formatDouble6 (BatteryKitConstants.DEFAULT_WAVESHAPER));
        appendAttribute (sb, separator, BatteryKitTag.SLOT_BIT_REDUCTION, formatDouble6 (0));
        sb.append (">\n");

        for (final ISampleZone zone: zones)
        {
            sb.append (INDENT_SAMPLE).append ('<').append (BatteryKitTag.SAMPLE);
            appendAttribute (sb, " ", BatteryKitTag.SAMPLE_FILE, this.createSampleFilename (zone, 0, fileEnding));
            appendAttribute (sb, " ", BatteryKitTag.SAMPLE_LOW_VELOCITY, Integer.toString (Math.clamp (zone.getVelocityLow (), 1, 127)));
            appendAttribute (sb, " ", BatteryKitTag.SAMPLE_HIGH_VELOCITY, Integer.toString (Math.clamp (zone.getVelocityHigh (), 1, 127)));
            appendAttribute (sb, " ", BatteryKitTag.SAMPLE_LAYER_VOLUME, formatDouble6 (BatteryKitConstants.dbToVolume (zone.getGain ())));
            sb.append ("/>\n");
        }

        sb.append (INDENT_SLOT).append ("</").append (BatteryKitTag.SAMPLE_SLOT).append (">\n\n");
    }


    /**
     * Create the label of a cell, which is the name of its group or the name of its first zone if
     * the group has no name or if the group was split into several cells (otherwise all cells would
     * get the same name, e.g. a drum kit which has all of its zones in one group).
     *
     * @param group The group from which the zones of the cell are taken
     * @param isGroupSplit True if the zones of the group are distributed across several cells
     * @param zones The zones of the cell
     * @return The label
     */
    private static String createLabel (final IGroup group, final boolean isGroupSplit, final List<ISampleZone> zones)
    {
        final String groupName = group.getName ();
        final String label = isGroupSplit || groupName == null || groupName.isBlank () ? zones.get (0).getName () : groupName;
        return label == null ? "" : label.trim ();
    }


    /**
     * Battery displays only the beginning of a label in a cell. Therefore, remove the part which
     * all labels of the cells of a split group have in common, e.g. the name of the instrument in
     * the names of its samples ('01W FreezeDrum_ms0_036_c1' becomes '036_c1'). Only a prefix which
     * ends with a space, an underscore or a dash is removed, so that e.g. 'Hyd1' and 'Hyd2' are
     * kept.
     *
     * @param labels The labels of the cells of one group to shorten
     */
    private static void removeCommonPrefix (final List<String> labels)
    {
        if (labels.size () < 2)
            return;

        String prefix = labels.get (0);
        for (final String label: labels)
        {
            int length = 0;
            while (length < prefix.length () && length < label.length () && prefix.charAt (length) == label.charAt (length))
                length++;
            prefix = prefix.substring (0, length);
        }

        int end = prefix.length ();
        while (end > 0 && " _-".indexOf (prefix.charAt (end - 1)) < 0)
            end--;
        if (end == 0)
            return;

        for (int i = 0; i < labels.size (); i++)
        {
            final String label = labels.get (i);
            // Keep a label which would become empty
            if (label.length () > end)
                labels.set (i, label.substring (end).trim ());
        }
    }


    /**
     * Append an attribute.
     *
     * @param sb Where to append the attribute
     * @param separator The text in front of the attribute
     * @param name The name of the attribute
     * @param value The value of the attribute, which gets escaped
     */
    private static void appendAttribute (final StringBuilder sb, final String separator, final String name, final String value)
    {
        sb.append (separator).append (name).append ("=\"").append (XMLUtils.escapeAttribute (value)).append ('"');
    }


    /**
     * Format a double value with 6 fractions as Battery does.
     *
     * @param value The value to format
     * @return The formatted value
     */
    private static String formatDouble6 (final double value)
    {
        return String.format (Locale.US, "%.6f", Double.valueOf (value));
    }


    /**
     * Get the lowest key of a zone.
     *
     * @param zone The zone
     * @return The lowest key in the range of [0..127]
     */
    private static int getKeyLow (final ISampleZone zone)
    {
        return Math.clamp (zone.getKeyLow (), 0, 127);
    }


    /**
     * Get the highest key of a zone.
     *
     * @param zone The zone
     * @return The highest key in the range of [0..127]
     */
    private static int getKeyHigh (final ISampleZone zone)
    {
        final int keyHigh = zone.getKeyHigh ();
        return keyHigh < 0 ? 127 : Math.clamp (keyHigh, getKeyLow (zone), 127);
    }


    /**
     * A cell of the kit.
     *
     * @param group The group from which the zones are taken
     * @param label The label of the cell
     * @param zones The zones of the cell, which are its velocity layers
     */
    private record Cell (IGroup group, String label, List<ISampleZone> zones)
    {
        // Intentionally empty
    }
}
