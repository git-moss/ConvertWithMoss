// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.blackbox;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.format.music1010.AbstractMusic1010Creator;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Envelope;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010PolyMode;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.tools.Pair;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Creator for preset files of the 1010music blackbox and nanobox tangerine. A preset has a
 * description file encoded in XML located in the Presets folder. The related samples are in a
 * separate folder.
 *
 * @author Jürgen Moßgraber
 */
public class Music1010Creator extends AbstractMusic1010Creator
{
    private static final String              IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED = "IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED";

    private static final int                 MAX_INSTRUMENTS                        = 16;

    /** The name of the sample which is used outside of the key range of a multi-sample. */
    protected static final String            SILENT_SAMPLE                          = "Silence24bit48kHz";
    /** The resource file of the silent sample. */
    protected static final String            SILENT_SAMPLE_FILE                     = "de/mossgrabers/convertwithmoss/templates/" + SILENT_SAMPLE + ".wav";

    private static final Map<String, String> EMPTY_PARAM_ATTRIBUTES                 = new HashMap<> ();
    private static final Map<String, String> MULTISAMPLE_PARAM_ATTRIBUTES           = new HashMap<> ();
    static
    {
        EMPTY_PARAM_ATTRIBUTES.put ("gaindb", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("reverse", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("cellmode", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("envattack", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("envdecay", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("envsus", "1000");
        EMPTY_PARAM_ATTRIBUTES.put ("envrel", "200");
        EMPTY_PARAM_ATTRIBUTES.put ("velamount", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("samstart", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("samlen", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("quantsize", "3");
        EMPTY_PARAM_ATTRIBUTES.put ("synctype", "5");
        EMPTY_PARAM_ATTRIBUTES.put ("slicersync", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("slicestepmode", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("beatcount", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("fx1send", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("fx2send", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("playthru", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("slicerquantsize", "13");
        EMPTY_PARAM_ATTRIBUTES.put ("deftemplate", "1");
        EMPTY_PARAM_ATTRIBUTES.put ("recpresetlen", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("recquant", "3");
        EMPTY_PARAM_ATTRIBUTES.put ("recinput", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("recusethres", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("recthresh", "-20000");
        EMPTY_PARAM_ATTRIBUTES.put ("recmonoutbus", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("mute", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("pitch", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("dualfilcutoff", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("res", "500");
        EMPTY_PARAM_ATTRIBUTES.put ("panpos", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("samtrigtype", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("polymode", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("polymodeslice", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("chokegrp", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("midimode", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("midioutchan", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("padnote", "0");
        EMPTY_PARAM_ATTRIBUTES.put ("rootnote", "0");

        MULTISAMPLE_PARAM_ATTRIBUTES.put ("gaindb", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("pitch", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("panpos", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("samtrigtype", "1");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopmode", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopmodes", "0");
        // Setup for modulation wheel!
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lfowave", "4");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lforate", "845");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lfoamount", "0");

        MULTISAMPLE_PARAM_ATTRIBUTES.put ("reverse", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("cellmode", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("envattack", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("envdecay", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("envsus", "1000");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("envrel", "103");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("samstart", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("samlen", "1425505");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopstart", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopend", "1425505");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("quantsize", "3");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("synctype", "5");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("actslice", "1");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("outputbus", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("polymode", "5");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("slicestepmode", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("chokegrp", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("dualfilcutoff", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("rootnote", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("beatcount", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("fx1send", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("fx2send", "0");
        // Note: this must stay 1, otherwise the cell is not a multi-sample instrument anymore but a
        // simple sample cell which would lose the key mapping. One-shots are instead written via
        // the trigger type (see below).
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("multisammode", "1");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("playthru", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("slicerquantsize", "13");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("slicersync", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("padnote", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopfadeamt", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("grainsize", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("graincount", "3");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("gainspreadten", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("grainreadspeed", "1000");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("recpresetlen", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("recquant", "3");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("recinput", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("recusethres", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("recthresh", "-20000");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("recmonoutbus", "0");
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Music1010Creator (final INotifier notifier)
    {
        super ("1010music blackbox", "1010music", notifier);
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        final String performanceFolder = SafeFileNames.create (performanceSource.getName ());
        final File folder = this.createUniqueFilename (destinationFolder, performanceFolder, "");
        if (!folder.exists () && !folder.mkdir ())
        {
            this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, folder.getAbsolutePath ());
            return;
        }

        final boolean resample = this.settingsConfiguration.resampleTo2448 ();
        final boolean trim = this.settingsConfiguration.trimStartToEnd ();

        // Create 1 preset which contains up to 16 multi-samples (A preset has a maximum of 16
        // slots) as well as individual presets for each multi-sample in sub-folders
        List<IInstrumentSource> instrumentSources = performanceSource.getInstruments ();
        final int numInstruments = instrumentSources.size ();
        if (numInstruments > MAX_INSTRUMENTS)
        {
            instrumentSources = instrumentSources.subList (0, MAX_INSTRUMENTS);
            this.notifier.logError ("IDS_ERR_LIMITED_INSTRUMENTS", Integer.toString (MAX_INSTRUMENTS), Integer.toString (numInstruments));
        }

        for (final IInstrumentSource instrumentSource: instrumentSources)
            instrumentSource.clipKeyRange ();

        // Create the folders of the individual presets upfront, so that the performance preset
        // references their actual names, which may differ from the multi-sample names due to
        // removed illegal file name characters and unique-name numbering
        final List<File> presetFolders = new ArrayList<> ();
        final List<String> presetFolderNames = new ArrayList<> ();
        for (final IInstrumentSource instrumentSource: instrumentSources)
        {
            final String multisampleName = SafeFileNames.create (instrumentSource.getMultisampleSource ().getName ());
            final File presetFolder = this.createUniqueFilename (folder, multisampleName, "");
            if (!presetFolder.mkdir ())
                this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, presetFolder.getAbsolutePath ());
            presetFolders.add (presetFolder);
            presetFolderNames.add (presetFolder.getName ());
        }

        // Create the overall performance preset
        final Optional<String> xmlCode = this.createPreset (instrumentSources, presetFolderNames, trim, folder.getName () + "\\", true);
        if (xmlCode.isPresent ())
        {
            final File performanceFile = new File (folder, "preset.xml");
            this.notifier.log ("IDS_NOTIFY_STORING", performanceFile.getAbsolutePath ());
            storePreset (performanceFile, xmlCode.get ());

            // Add the workaround silent sample...
            final byte [] silentSample = Functions.rawFileFor (SILENT_SAMPLE_FILE);
            final File silentSampleFile = new File (folder, SILENT_SAMPLE + ".wav");
            Files.write (silentSampleFile.toPath (), silentSample);
        }

        // Create all samples in their sub-folders
        for (int i = 0; i < instrumentSources.size (); i++)
        {
            final File presetFolder = presetFolders.get (i);
            if (!presetFolder.exists ())
                continue;

            final IMultisampleSource multisampleSource = instrumentSources.get (i).getMultisampleSource ();

            // Store all samples
            if (resample)
                this.recalculateSamplePositions (multisampleSource, 48000);
            this.writeSamples (presetFolder, multisampleSource, resample ? OPTIMIZED_AUDIO_FORMAT : DEFAULT_AUDIO_FORMAT, trim);
        }

        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final boolean resample = this.settingsConfiguration.resampleTo2448 ();
        final boolean trim = this.settingsConfiguration.trimStartToEnd ();

        final String sampleName = SafeFileNames.create (multisampleSource.getName ());
        final File presetFolder = this.createUniqueFilename (destinationFolder, sampleName, "");
        if (!presetFolder.mkdir ())
        {
            this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, presetFolder.getAbsolutePath ());
            return;
        }

        final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, 0);
        final Optional<String> metadata = this.createPreset (Collections.singletonList (instrumentSource), Collections.singletonList (presetFolder.getName ()), trim, "", false);
        if (metadata.isEmpty ())
            return;

        final File presetFile = new File (presetFolder, "preset.xml");
        this.notifier.log ("IDS_NOTIFY_STORING", presetFile.getAbsolutePath ());
        storePreset (presetFile, metadata.get ());

        // Store all samples
        if (resample)
            this.recalculateSamplePositions (multisampleSource, 48000);
        this.writeSamples (presetFolder, multisampleSource, resample ? OPTIMIZED_AUDIO_FORMAT : DEFAULT_AUDIO_FORMAT, trim);

        this.progress.notifyDone ();
    }


    /**
     * Create the text of the description file with 1 preset.
     *
     * @param instrumentSources The up to 16 instrument sources to add to the preset
     * @param presetFolderNames The actual folder names of the individual presets, one for each
     *            instrument source
     * @param trim Trim to start/end if true
     * @param subFolder The sub-folder inside of the Presets folder to write to
     * @param isPerformance True if the preset is part of a performance
     * @return The XML structure
     * @throws IOException Could not combine split-stereo files
     */
    private Optional<String> createPreset (final List<IInstrumentSource> instrumentSources, final List<String> presetFolderNames, final boolean trim, final String subFolder, final boolean isPerformance) throws IOException
    {
        final Optional<Pair<Document, Element>> sessionDocumentOpt = this.createSessionDocument (1);
        if (sessionDocumentOpt.isEmpty ())
            return Optional.empty ();
        final Pair<Document, Element> sessionDocument = sessionDocumentOpt.get ();
        final Document document = sessionDocument.getKey ();
        final Element sessionElement = sessionDocument.getValue ();

        // No metadata at all -> can optionally be written to BEXT chunk

        // The silence workaround sample is written to the top of the performance folder
        final String silencePath = subFolder.isEmpty () ? "" : "\\Presets\\" + subFolder.substring (0, subFolder.length () - 1);

        final int numInstruments = instrumentSources.size ();
        final List<Element> activeSlots = this.createSlots (document, sessionElement, numInstruments);
        int sampleIndex = 0;

        // There is no solo state, therefore all instruments which are not soloed are muted if
        // there is at least one soloed instrument
        final boolean hasSoloedInstrument = instrumentSources.stream ().anyMatch (IInstrumentSource::isSolo);

        for (int i = 0; i < numInstruments; i++)
        {
            final IInstrumentSource instrumentSource = instrumentSources.get (i);
            final IMultisampleSource multisampleSource = instrumentSource.getMultisampleSource ();
            this.notifier.log ("IDS_1010_MUSIC_ADDING_INSTRUMENT", multisampleSource.getName ());

            final List<IGroup> groups = this.cleanGroups (multisampleSource);
            if (groups.isEmpty ())
                continue;

            final Element slotElement = activeSlots.get (i);
            final String presetPath = "\\Presets\\" + subFolder + presetFolderNames.get (i);
            slotElement.setAttribute (Music1010Tag.ATTR_FILENAME, presetPath);

            // 0 = Off, 1..16 are the MIDI channels 1..16 whereby MIDI-channel 1 acts as the OMNI
            // mode.
            int midiChannel = instrumentSource.getMidiChannel ();
            midiChannel = switch (midiChannel)
            {
                case IInstrumentSource.MIDI_CHANNEL_OFF -> 0;
                case IInstrumentSource.MIDI_CHANNEL_OMNI -> 1;
                default -> midiChannel + 1;
            };

            XMLUtils.getChildElementByName (slotElement, Music1010Tag.PARAMS).setAttribute (Music1010Tag.ATTR_MIDI_MODE, Integer.toString (midiChannel));
            final boolean isMuted = hasSoloedInstrument ? !instrumentSource.isSolo () : instrumentSource.isMute ();
            XMLUtils.getChildElementByName (slotElement, Music1010Tag.PARAMS).setAttribute (Music1010Tag.ATTR_MUTE, isMuted ? "1" : "0");

            // The level of the cell is stored in dB * 1000 in the range of -96dB to +12dB. High
            // velocities raise the level, therefore it needs to be lowered
            final double gain = Math.clamp (instrumentSource.getGain () - getVelocityOffset (multisampleSource), -96.0, 12.0);
            XMLUtils.getChildElementByName (slotElement, Music1010Tag.PARAMS).setAttribute (Music1010Tag.ATTR_GAIN, Long.toString (Math.round (gain * 1000.0)));
            // The panning of the cell is stored in the range of -1000 (left) to 1000 (right)
            final double panning = Math.clamp (instrumentSource.getPanning (), -1.0, 1.0);
            XMLUtils.getChildElementByName (slotElement, Music1010Tag.PARAMS).setAttribute (Music1010Tag.ATTR_PANNING, Long.toString (Math.round (panning * 1000.0)));

            sampleIndex = createSamples (document, sessionElement, multisampleSource, groups, presetPath, isPerformance ? silencePath : null, sampleIndex, i, trim);
            createSettings (document, slotElement, multisampleSource, groups);
        }

        return this.createXMLString (document);

    }


    /**
     * Get how much the level is raised at the highest velocity. The level of the slot needs to be
     * lowered by this value.
     *
     * @param multisampleSource The multi-sample
     * @return The change of the level in dB
     */
    protected static double getVelocityOffset (final IMultisampleSource multisampleSource)
    {
        return BlackboxVelocity.getLevelOffset (multisampleSource.getGlobalAmplitudeVelocity ().orElse (Double.valueOf (0)).doubleValue ());
    }


    /**
     * Create the sample entries for all sample zones of all groups.
     *
     * @param document The XML document
     * @param sessionElement Where to add the samples
     * @param multisampleSource The multi-sample
     * @param groups The groups with the samples to add
     * @param samplePath The path of the folder which contains the samples
     * @param silencePath The path of the folder which contains the silent sample, which is used
     *            outside of the key range of the multi-sample. Not added if null
     * @param firstIndex The index of the first sample
     * @param slot The slot to which the samples belong
     * @param trim Trim to start/end if true
     * @return The index of the next sample
     */
    protected static int createSamples (final Document document, final Element sessionElement, final IMultisampleSource multisampleSource, final List<IGroup> groups, final String samplePath, final String silencePath, final int firstIndex, final int slot, final boolean trim)
    {
        int sampleIndex = firstIndex;
        final int lowestKey = multisampleSource.getLowestKey ();
        if (silencePath != null && lowestKey > 0)
        {
            createSample (document, silencePath, sessionElement, new DefaultSampleZone (SILENT_SAMPLE, 0, lowestKey - 1), sampleIndex, slot, false);
            sampleIndex++;
        }
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                createSample (document, samplePath, sessionElement, zone, sampleIndex, slot, trim);
                sampleIndex++;
            }
        final int highestKey = multisampleSource.getHighestKey ();
        if (silencePath != null && highestKey < 127)
        {
            createSample (document, silencePath, sessionElement, new DefaultSampleZone (SILENT_SAMPLE, highestKey + 1, 127), sampleIndex, slot, false);
            sampleIndex++;
        }
        return sampleIndex;
    }


    /**
     * Create the settings of a slot: envelope, filter, modulation, trigger type, choke group and
     * polyphony.
     *
     * @param document The XML document
     * @param slotElement The slot
     * @param multisampleSource The multi-sample or a single sample
     * @param groups The groups with the samples
     */
    protected static void createSettings (final Document document, final Element slotElement, final IMultisampleSource multisampleSource, final List<IGroup> groups)
    {
        createVolumeVelocityModulator (document, slotElement, BlackboxVelocity.depthToAmount (multisampleSource.getGlobalAmplitudeVelocity ().orElse (Double.valueOf (0)).doubleValue ()));
        createCutoffVelocityModulator (document, slotElement, multisampleSource);

        final Element paramsElement = XMLUtils.getChildElementByName (slotElement, Music1010Tag.PARAMS);

        // Add amplitude envelope
        if (!groups.isEmpty ())
        {
            final ISampleZone zone = groups.get (0).getSampleZones ().get (0);
            Music1010Envelope.write (paramsElement, zone.getAmplitudeEnvelopeModulator ().getSource ());
        }

        // The trigger type is only available for the full instrument. 'Trigger' (0) plays the
        // full sample and ignores a note-off.
        if (isOneShot (groups))
            paramsElement.setAttribute (Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, "0");

        // The choke group is only available for the full instrument. It defaults to 0 (no choke
        // group), therefore it is only written if all sample zones share an exclusive group.
        final int exclusiveGroup = getCommonExclusiveGroup (groups);
        if (exclusiveGroup > 0)
            paramsElement.setAttribute (Music1010Tag.ATTR_CHOKE_GROUP, Integer.toString (exclusiveGroup));

        Music1010PolyMode.writePolyphony (paramsElement, multisampleSource);
        createFilter (paramsElement, multisampleSource);
        createLfoModulators (document, slotElement, paramsElement, multisampleSource, true);
    }


    /**
     * Create 16 slot cells, multi-sample goes into slot 1.
     *
     * @param document The document
     * @param sessionElement The session element to which to add the slots
     * @param numActiveSlots The number of active slots, maximum 16
     * @return The active slot elements
     */
    private List<Element> createSlots (final Document document, final Element sessionElement, final int numActiveSlots)
    {
        final List<Element> activeSlotElements = new ArrayList<> ();
        for (int slot = 0; slot < 16; slot++)
        {
            final boolean isActive = slot < numActiveSlots;
            final Element slotElement = this.createSlot (document, slot, isActive);
            sessionElement.appendChild (slotElement);
            if (isActive)
                activeSlotElements.add (slotElement);
        }
        return activeSlotElements;
    }


    private Element createSlot (final Document document, final int slot, final boolean isActive)
    {
        final Element cellElement = document.createElement (Music1010Tag.CELL);
        cellElement.setAttribute (Music1010Tag.ATTR_ROW, Integer.toString (slot / 4));
        cellElement.setAttribute (Music1010Tag.ATTR_COLUMN, Integer.toString (slot % 4));
        cellElement.setAttribute (Music1010Tag.ATTR_LAYER, Integer.toString (0));
        cellElement.setAttribute (Music1010Tag.ATTR_FILENAME, "");

        final Element paramsElement = XMLUtils.addElement (document, cellElement, Music1010Tag.PARAMS);
        cellElement.setAttribute (Music1010Tag.ATTR_TYPE, isActive ? "sample" : "samtempl");
        for (final Map.Entry<String, String> entry: isActive ? MULTISAMPLE_PARAM_ATTRIBUTES.entrySet () : EMPTY_PARAM_ATTRIBUTES.entrySet ())
            paramsElement.setAttribute (entry.getKey (), entry.getValue ());

        paramsElement.setAttribute (Music1010Tag.ATTR_INTERPOLATION_QUALITY, this.settingsConfiguration.isInterpolationQualityHigh () ? "1" : "0");

        return cellElement;
    }


    /**
     * Creates the metadata for one sample.
     *
     * @param document The XML document
     * @param presetPath The offset path to use
     * @param groupElement The element where to add the sample information
     * @param zone Where to get the sample info from
     * @param sampleIndex The index of the sample
     * @param slot The slot to which the sample belongs
     * @param trim Trim to start/end if true
     */
    private static void createSample (final Document document, final String presetPath, final Element groupElement, final ISampleZone zone, final int sampleIndex, final int slot, final boolean trim)
    {
        // -----------------------------------------------------------
        // Sample element and attributes

        final Element cellElement = XMLUtils.addElement (document, groupElement, Music1010Tag.CELL);
        final String filename = zone.getName () + ".wav";
        cellElement.setAttribute (Music1010Tag.ATTR_FILENAME, presetPath + "\\" + filename);
        cellElement.setAttribute (Music1010Tag.ATTR_ROW, Integer.toString (sampleIndex));
        cellElement.setAttribute (Music1010Tag.ATTR_TYPE, "asset");

        final Element paramsElement = XMLUtils.addElement (document, cellElement, Music1010Tag.PARAMS);
        paramsElement.setAttribute (Music1010Tag.ATTR_ASSET_SOURCE_ROW, Integer.toString (slot / 4));
        paramsElement.setAttribute (Music1010Tag.ATTR_ASSET_SOURCE_COLUMN, Integer.toString (slot % 4));

        // Stored in WAV file: zone.getGain (), zone.getTune ()

        // Music1010Tag.ATTR_SAMPLE_START is not supported for multi-samples! Therefore, the sample
        // needs to be truncated instead!
        int stop = zone.getStop ();
        if (stop > 0)
        {
            if (trim)
                stop -= zone.getStart ();
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_LENGTH, stop);
        }

        // No zone trigger

        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_REVERSE, zone.isReversed () ? 1 : 0);

        // -----------------------------------------------------------
        // Key & Velocity attributes

        final int keyLow = limitToDefault (zone.getKeyLow (), 0);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_ROOT_NOTE, limitToDefault (zone.getKeyRoot (), keyLow));
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_NOTE, keyLow);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_NOTE, limitToDefault (zone.getKeyHigh (), 127));
        // No fades info.getNoteCrossfadeLow ()
        // No fades info.getNoteCrossfadeHigh ()
        // No zone.getKeyTracking ()
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_VEL, limitToDefault (zone.getVelocityLow (), 1));
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_VEL, limitToDefault (zone.getVelocityHigh (), 127));
        // No fades info.getVelocityCrossfadeLow ()
        // No fades info.getVelocityCrossfadeHigh ()

        // -----------------------------------------------------------
        // Loops

        // ... are stored in the WAV files

        // Set to one-shot ('Trigger') if the zone is a one-shot or if there are no loops
        if (zone.isOneShot () || zone.getLoops ().isEmpty ())
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, 0);
    }
}
