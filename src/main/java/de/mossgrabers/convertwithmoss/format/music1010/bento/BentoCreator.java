// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.bento;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.format.music1010.AbstractMusic1010Creator;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010PolyMode;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.tools.Pair;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Creator for patch files of the 1010music Bento. A patch has a description file encoded in XML
 * located in the Presets folder. The related samples are in a separate folder.
 *
 * @author Jürgen Moßgraber
 */
public class BentoCreator extends AbstractMusic1010Creator
{
    private static final String              IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED = "IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED";
    private static final String              PATCHES_FOLDER                         = "UserPatches\\SampInst\\";
    private static final int                 MAX_INSTRUMENTS                        = 8;

    /** The name of the sample which is used outside of the key range of a multi-sample. */
    protected static final String            SILENT_SAMPLE                          = "Silence24bit48kHz";
    /** The resource file of the silent sample. */
    protected static final String            SILENT_SAMPLE_FILE                     = "de/mossgrabers/convertwithmoss/templates/" + SILENT_SAMPLE + ".wav";

    private static final Map<String, String> TRACK_PARAM_ATTRIBUTES                 = new HashMap<> ();
    private static final Map<String, String> MULTISAMPLE_PARAM_ATTRIBUTES           = new HashMap<> ();
    static
    {
        TRACK_PARAM_ATTRIBUTES.put ("selcellpos", "0");
        TRACK_PARAM_ATTRIBUTES.put ("celldisppos", "0");
        TRACK_PARAM_ATTRIBUTES.put ("cellname", "Track 1");
        TRACK_PARAM_ATTRIBUTES.put ("selseqpos", "0");
        TRACK_PARAM_ATTRIBUTES.put ("out3gain", "6000");
        TRACK_PARAM_ATTRIBUTES.put ("fx1send", "0");
        TRACK_PARAM_ATTRIBUTES.put ("fx2send", "0");
        TRACK_PARAM_ATTRIBUTES.put ("outputbus", "0");
        TRACK_PARAM_ATTRIBUTES.put ("midiinport", "0");
        TRACK_PARAM_ATTRIBUTES.put ("midiinchan", "0");
        TRACK_PARAM_ATTRIBUTES.put ("cc1inport", "0");
        TRACK_PARAM_ATTRIBUTES.put ("cc1inchan", "0");
        TRACK_PARAM_ATTRIBUTES.put ("cc2inport", "0");
        TRACK_PARAM_ATTRIBUTES.put ("midioutport", "0");
        TRACK_PARAM_ATTRIBUTES.put ("midioutchan", "0");
        TRACK_PARAM_ATTRIBUTES.put ("padrowoffset", "1");

        MULTISAMPLE_PARAM_ATTRIBUTES.put ("gaindb", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("pitch", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("panpos", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("cellmode", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("samtrigtype", "1");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopmodes", "1");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("loopfadeamt", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("reverse", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("velamount", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("outputbus", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("polymode", "5");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("chokegrp", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("dualfilcutoff", "-226");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("res", "302");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("fx1send", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("fx2send", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("overdrive", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("multisammode", "1");

        // Setup for modulation wheel!
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lfowave", "4");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lforate", "845");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lfoamount", "0");

        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lfokeytrig", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lfobeatsync", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("lforatebeatsync", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("legatomode", "0");
        MULTISAMPLE_PARAM_ATTRIBUTES.put ("celldisppos", "0");
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BentoCreator (final INotifier notifier)
    {
        super ("1010music bento", "Bento", notifier);
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        final String performanceFolderName = SafeFileNames.create (performanceSource.getName ());
        final File performanceFolder = this.createUniqueFilename (new File (destinationFolder, "Projects"), performanceFolderName, "");
        if (!performanceFolder.exists () && !performanceFolder.mkdirs ())
        {
            this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, performanceFolder.getAbsolutePath ());
            return;
        }

        final boolean resample = this.settingsConfiguration.resampleTo2448 ();
        final boolean trim = this.settingsConfiguration.trimStartToEnd ();

        // Create 1 preset which contains up to 8 multi-samples (a project has a maximum of 8
        // tracks) as well as individual presets for each multi-sample in sub-folders
        List<IInstrumentSource> instrumentSources = performanceSource.getInstruments ();
        final int numInstruments = instrumentSources.size ();
        if (numInstruments > MAX_INSTRUMENTS)
        {
            instrumentSources = instrumentSources.subList (0, MAX_INSTRUMENTS);
            this.notifier.logError ("IDS_ERR_LIMITED_INSTRUMENTS", Integer.toString (MAX_INSTRUMENTS), Integer.toString (numInstruments));
        }

        for (final IInstrumentSource instrumentSource: instrumentSources)
            instrumentSource.clipKeyRange ();

        // The constant uses the backslash form of the device paths - the folder on the host file
        // system needs forward slashes, otherwise macOS/Linux create one folder which literally
        // contains the backslashes in its name
        final File patchesFolder = new File (destinationFolder, PATCHES_FOLDER.replace ('\\', '/'));
        if (!patchesFolder.exists () && !patchesFolder.mkdirs ())
        {
            this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, patchesFolder.getAbsolutePath ());
            return;
        }

        // Create the folders of the individual presets upfront, so that the project references
        // their actual names, which may differ from the multi-sample names due to removed illegal
        // file name characters and unique-name numbering. The patches folder uses the same
        // (unique) name as the project folder.
        final File presetFolder = new File (patchesFolder, performanceFolder.getName ());
        final List<File> fullPresetFolders = new ArrayList<> ();
        final List<String> presetFolderNames = new ArrayList<> ();
        for (final IInstrumentSource instrumentSource: instrumentSources)
        {
            final String multisampleName = SafeFileNames.create (instrumentSource.getMultisampleSource ().getName ());
            final File fullPresetFolder = this.createUniqueFilename (presetFolder, multisampleName, "");
            if (!fullPresetFolder.mkdirs ())
                this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, fullPresetFolder.getAbsolutePath ());
            fullPresetFolders.add (fullPresetFolder);
            presetFolderNames.add (fullPresetFolder.getName ());
        }

        // Create the overall performance preset
        final Optional<String> xmlCode = this.createPreset (instrumentSources, presetFolderNames, trim, PATCHES_FOLDER + performanceFolder.getName () + "\\", true);
        if (xmlCode.isPresent ())
        {
            final File performanceFile = new File (performanceFolder, "project.xml");
            this.notifier.log ("IDS_NOTIFY_STORING", performanceFile.getAbsolutePath ());
            storePreset (performanceFile, xmlCode.get ());

            // Add the workaround silent sample...
            final byte [] silentSample = Functions.rawFileFor (SILENT_SAMPLE_FILE);
            final File silentSampleFile = new File (patchesFolder, SILENT_SAMPLE + ".wav");
            Files.write (silentSampleFile.toPath (), silentSample);
        }

        // Create all samples in their sub-folders
        for (int i = 0; i < instrumentSources.size (); i++)
        {
            final File fullPresetFolder = fullPresetFolders.get (i);
            if (!fullPresetFolder.exists ())
                continue;

            final IMultisampleSource multisampleSource = instrumentSources.get (i).getMultisampleSource ();

            // Store all samples
            if (resample)
                this.recalculateSamplePositions (multisampleSource, 48000);
            this.writeSamples (fullPresetFolder, multisampleSource, resample ? OPTIMIZED_AUDIO_FORMAT : DEFAULT_AUDIO_FORMAT, trim);
        }

        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final boolean resample = this.settingsConfiguration.resampleTo2448 ();
        final boolean trim = this.settingsConfiguration.trimStartToEnd ();

        final String multisampleName = SafeFileNames.create (multisampleSource.getName ());
        final File presetFolder = this.createUniqueFilename (destinationFolder, multisampleName, "");
        if (!presetFolder.mkdir ())
        {
            this.notifier.logError (IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED, presetFolder.getAbsolutePath ());
            return;
        }

        final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, 0);
        final Optional<String> metadata = this.createPreset (Collections.singletonList (instrumentSource), Collections.singletonList (presetFolder.getName ()), trim, "", false);
        if (metadata.isEmpty ())
            return;

        final File presetFile = new File (presetFolder, "patch.xml");
        this.notifier.log ("IDS_NOTIFY_STORING", presetFile.getAbsolutePath ());
        storePreset (presetFile, metadata.get ());

        // Store all samples
        if (resample)
            this.recalculateSamplePositions (multisampleSource, 48000);
        final List<File> samplesFiles = this.writeSamples (presetFolder, multisampleSource, resample ? OPTIMIZED_AUDIO_FORMAT : DEFAULT_AUDIO_FORMAT, trim);
        // Store one of the samples as the preview sample
        if (!samplesFiles.isEmpty ())
        {
            final File source = samplesFiles.get (samplesFiles.size () / 2);
            Files.copy (source.toPath (), new File (source.getParentFile (), "preview.wav").toPath ());
        }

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
        final Optional<Pair<Document, Element>> sessionDocumentOpt = this.createSessionDocument (2);
        if (sessionDocumentOpt.isEmpty ())
            return Optional.empty ();
        final Pair<Document, Element> sessionDocument = sessionDocumentOpt.get ();
        final Document document = sessionDocument.getKey ();
        final Element sessionElement = sessionDocument.getValue ();

        // No metadata at all -> can optionally be written to BEXT chunk

        final int numInstruments = instrumentSources.size ();
        for (int i = 0; i < numInstruments; i++)
        {
            final IInstrumentSource instrumentSource = instrumentSources.get (i);
            final IMultisampleSource multisampleSource = instrumentSource.getMultisampleSource ();
            this.notifier.log ("IDS_1010_MUSIC_ADDING_INSTRUMENT", multisampleSource.getName ());

            final List<IGroup> groups = this.cleanGroups (multisampleSource);
            if (groups.isEmpty ())
                continue;

            final Element trackElement = XMLUtils.addElement (document, sessionElement, Music1010Tag.TRACK);
            trackElement.setAttribute (Music1010Tag.ATTR_TYPE, "multisamtrack");
            final Element trackParamsElement = XMLUtils.addElement (document, trackElement, Music1010Tag.PARAMS);
            for (final Map.Entry<String, String> entry: TRACK_PARAM_ATTRIBUTES.entrySet ())
                trackParamsElement.setAttribute (entry.getKey (), entry.getValue ());
            // MIDI input channel: 0 = Off, 1..16 - OMNI becomes channel 1 as well
            int midiChannel = instrumentSource.getMidiChannel ();
            if (midiChannel == IInstrumentSource.MIDI_CHANNEL_OFF)
                midiChannel = 0;
            else
                midiChannel++;
            trackParamsElement.setAttribute (Music1010Tag.ATTR_MIDI_INPUT_CHANNEL, Integer.toString (midiChannel));

            trackParamsElement.setAttribute (Music1010Tag.ATTR_CELLNAME, multisampleSource.getName ());

            // The level of the instrument is set as the track level in dB * 1000 in the range of
            // -96dB to +12dB, the panning in the range of -1000 (left) to 1000 (right)
            final double gain = Math.clamp (instrumentSource.getGain (), -96.0, 12.0);
            trackParamsElement.setAttribute (Music1010Tag.ATTR_TRACK_GAIN, Long.toString (Math.round (gain * 1000.0)));
            final double panning = Math.clamp (instrumentSource.getPanning (), -1.0, 1.0);
            trackParamsElement.setAttribute (Music1010Tag.ATTR_TRACK_PANNING, Long.toString (Math.round (panning * 1000.0)));
            trackParamsElement.setAttribute (Music1010Tag.ATTR_TRACK_MUTE, instrumentSource.isMute () ? "1" : "0");
            trackParamsElement.setAttribute (Music1010Tag.ATTR_TRACK_SOLO, instrumentSource.isSolo () ? "1" : "0");

            this.addMultisample (document, trackElement, multisampleSource, groups, isPerformance ? subFolder + presetFolderNames.get (i) + "\\" : "", isPerformance ? PATCHES_FOLDER : null, trim);
        }

        return this.createXMLString (document);
    }


    /**
     * Add the cells of a multi-sample to a track: one with the settings of the instrument and one
     * for each sample.
     *
     * @param document The XML document
     * @param trackElement The track
     * @param multisampleSource The multi-sample
     * @param groups The groups with the samples to add
     * @param samplePath The path of the folder which contains the samples, incl. a backslash at the
     *            end
     * @param silencePath The path of the folder which contains the silent sample, which is used
     *            outside of the key range of the multi-sample. Not added if null
     * @param trim Trim to start/end if true
     * @return The parameters of the instrument
     */
    protected Element addMultisample (final Document document, final Element trackElement, final IMultisampleSource multisampleSource, final List<IGroup> groups, final String samplePath, final String silencePath, final boolean trim)
    {
        final Element instElement = XMLUtils.addElement (document, trackElement, Music1010Tag.CELL);
        instElement.setAttribute (Music1010Tag.ATTR_TYPE, "saminst");

        createCutoffVelocityModulator (document, instElement, multisampleSource);

        // Create sample entries for all sample zones of all groups, adds workaround for silence
        // outside of range
        if (silencePath != null)
        {
            final int lowestKey = multisampleSource.getLowestKey ();
            if (lowestKey > 0)
            {
                final ISampleZone silentZone = new DefaultSampleZone (SILENT_SAMPLE, 0, lowestKey - 1);
                this.createSample (document, silencePath, trackElement, silentZone, false);
            }
        }
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                this.createSample (document, samplePath, trackElement, zone, trim);
        if (silencePath != null)
        {
            final int highestKey = multisampleSource.getHighestKey ();
            if (highestKey < 127)
            {
                final ISampleZone silentZone = new DefaultSampleZone (SILENT_SAMPLE, highestKey + 1, 127);
                this.createSample (document, silencePath, trackElement, silentZone, false);
            }
        }

        final Element paramsElement = XMLUtils.addElement (document, instElement, Music1010Tag.PARAMS);
        for (final Map.Entry<String, String> entry: MULTISAMPLE_PARAM_ATTRIBUTES.entrySet ())
            paramsElement.setAttribute (entry.getKey (), entry.getValue ());
        paramsElement.setAttribute (Music1010Tag.ATTR_INTERPOLATION_QUALITY, this.settingsConfiguration.isInterpolationQualityHigh () ? "1" : "0");
        Music1010PolyMode.writePolyphony (paramsElement, multisampleSource);

        // Do not use the modulation matrix for the velocity: it is added to the level, which raises
        // it by 11dB (the same with the velocities 64 and 127)
        final Optional<Double> amplitudeVelocity = multisampleSource.getGlobalAmplitudeVelocity ();
        if (amplitudeVelocity.isPresent ())
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_VELOCITY_AMOUNT, (int) Math.round (Math.clamp (amplitudeVelocity.get ().doubleValue (), 0, 1) * 1000.0));

        // Add amplitude envelope
        if (!groups.isEmpty ())
        {
            final ISampleZone zone = groups.get (0).getSampleZones ().get (0);
            final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();

            final double sustainVal = amplitudeEnvelope.getSustainLevel ();
            final int sustain = sustainVal < 0 ? 1000 : (int) Math.round (sustainVal * 1000.0);

            paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_ATTACK, MathUtils.normalizeTimeFormattedAsInt (Math.max (0, amplitudeEnvelope.getAttackTime ()), 9.0));
            paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_DECAY, MathUtils.normalizeTimeFormattedAsInt (Math.max (0, amplitudeEnvelope.getHoldTime ()) + Math.max (0, amplitudeEnvelope.getDecayTime ()), 38.0));
            paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_RELEASE, MathUtils.normalizeTimeFormattedAsInt (Math.max (0, amplitudeEnvelope.getReleaseTime ()), 38.0));
            paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_SUSTAIN, Integer.toString (sustain));
        }

        // Loop settings seem to be only available globally...
        final Set<String> loopModes = new HashSet<> ();
        final Set<String> loopFadeAmounts = new HashSet<> ();
        final Set<String> loopReverses = new HashSet<> ();
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                loopReverses.add (zone.isReversed () ? "1" : "0");
                final List<ISampleLoop> loops = zone.getLoops ();
                if (loops.isEmpty ())
                {
                    loopModes.add ("0");
                    loopFadeAmounts.add ("0");
                }
                else
                {
                    final ISampleLoop loop = loops.get (0);
                    loopModes.add (loop.getType () == LoopType.ALTERNATING ? "2" : "1");
                    loopFadeAmounts.add (Integer.toString ((int) Math.round (loop.getCrossfade () * 1000.0)));
                }
            }
        if (loopModes.size () == 1)
            paramsElement.setAttribute (Music1010Tag.ATTR_LOOP_MODE, loopModes.iterator ().next ());
        if (loopFadeAmounts.size () == 1)
            paramsElement.setAttribute (Music1010Tag.ATTR_LOOP_FADE_AMOUNT, loopFadeAmounts.iterator ().next ());
        if (loopReverses.size () == 1)
            paramsElement.setAttribute (Music1010Tag.ATTR_REVERSE, loopReverses.iterator ().next ());

        // The trigger type is only available for the full instrument. 'Trigger' (0) plays the
        // full sample and ignores a note-off.
        if (isOneShot (groups))
            paramsElement.setAttribute (Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, "0");

        // The choke group is only available for the full instrument. It defaults to 0 (no choke
        // group), therefore it is only written if all sample zones share an exclusive group.
        final int exclusiveGroup = getCommonExclusiveGroup (groups);
        if (exclusiveGroup > 0)
            paramsElement.setAttribute (Music1010Tag.ATTR_CHOKE_GROUP, Integer.toString (exclusiveGroup));

        createFilter (paramsElement, multisampleSource);
        createLfoModulators (document, instElement, paramsElement, multisampleSource, false);
        return paramsElement;
    }


    /**
     * Creates the metadata for one sample.
     *
     * @param document The XML document
     * @param presetPath The offset path to use
     * @param groupElement The element where to add the sample information
     * @param zone Where to get the sample info from
     * @param trim Trim to start/end if true
     */
    private void createSample (final Document document, final String presetPath, final Element groupElement, final ISampleZone zone, final boolean trim)
    {
        // Stored in WAV file: zone.getGain (), zone.getTune ()

        // -----------------------------------------------------------
        // Sample element and attributes

        final Element cellElement = XMLUtils.addElement (document, groupElement, Music1010Tag.CELL);
        cellElement.setAttribute (Music1010Tag.ATTR_TYPE, "samasst");

        final Element paramsElement = XMLUtils.addElement (document, cellElement, Music1010Tag.PARAMS);

        final String filename = this.createSampleFilename (zone, 0, ".wav");
        paramsElement.setAttribute (Music1010Tag.ATTR_FILENAME, presetPath + filename);

        // IMPROVE Implement panning, gain and pitch if 1010music makes them available on
        // Sample-Level. Currently, they are only available on instrument level

        // -----------------------------------------------------------
        // Key & Velocity attributes

        final int keyLow = limitToDefault (zone.getKeyLow (), 0);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_ROOT_NOTE, limitToDefault (zone.getKeyRoot (), keyLow));
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_NOTE, keyLow);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_NOTE, limitToDefault (zone.getKeyHigh (), 127));
        // No fades info.getNoteCrossfadeLow ()
        // No fades info.getNoteCrossfadeHigh ()
        // No zone.getKeyTracking ()
        final int loVel = limitToDefault (zone.getVelocityLow (), 1);
        final int hiVel = limitToDefault (zone.getVelocityHigh (), 127);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_ROOT_VEL, (hiVel + loVel) / 2);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_VEL, loVel);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_VEL, hiVel);
        // No fades info.getVelocityCrossfadeLow ()
        // No fades info.getVelocityCrossfadeHigh ()

        // Music1010Tag.ATTR_SAMPLE_START was not supported for previous format but might work now
        // (did not test). However it is more efficient to truncate it anyway
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_START, 0);
        int stop = zone.getStop ();
        if (stop > 0)
        {
            if (trim)
                stop -= zone.getStart ();
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_LENGTH, stop);
        }

        // -----------------------------------------------------------
        // Loops

        // Set to one-shot if there are no loops
        final List<ISampleLoop> loops = zone.getLoops ();
        if (loops.isEmpty ())
        {
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_START, 0);
            if (stop > 0)
                XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_END, stop);
        }
        else
        {
            final ISampleLoop loop = loops.get (0);
            // The samples are trimmed to the zone start/end after this description is created,
            // therefore the loop positions need to be shifted by the zone start as well - the same
            // way the sample length above is corrected
            final int offset = trim ? Math.max (0, zone.getStart ()) : 0;
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_START, Math.max (0, loop.getStart () - offset));
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_END, Math.max (0, loop.getEnd () - offset));
        }
    }
}
