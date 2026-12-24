// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.StreamUtils;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Detects recursively MPC Keygroup (in XML and JSON format) files in folders. Files must end with
 * <i>.xpm</i>. Also detects recursively MPC Key-group and Drum tracks v3. Files must end with
 * <i>.xty</i> (Key-group) or <i>.xtd</i> (Drum). A track file is an MPC3-specific file that saves
 * all settings, samples, macros, FX and MIDI data associated with a track. A track consists of two
 * elements; the track file itself and a trackData folder containing the samples used within the
 * track. It's a complete snapshot of an entire sequencer track, and reloading this to a track will
 * exactly recreate the original track. As performances the key-group and drum tracks of a MPC 3
 * project (<i>.xpj</i>) or of a track file are read as instruments with the MIDI input channel, the
 * mixer volume and panorama and the transposition of their track.
 *
 * @author Jürgen Moßgraber
 */
public class MPCModernDetector extends AbstractDetector<MPCKeygroupDetectorUI>
{
    private static final String    IDS_NOTIFY_ERR_LOAD_FILE            = "IDS_NOTIFY_ERR_LOAD_FILE";
    private static final String    IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE = "IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE";
    private static final String    IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY   = "IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY";
    private static final String    BAD_METADATA_FILE                   = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";

    private static final String    TAG_PROGRAM                         = "program";
    private static final String    TAG_TRANSPOSE                       = "transpose";
    private static final String    VALUE0                              = "value0";
    /** Distinguishes the paths from the names of samples in the sample information map. */
    private static final String    PATH_PREFIX                         = "path:";
    /** The program type of a key-group program. */
    private static final int       PROGRAM_TYPE_KEYGROUP               = 1;
    /** The program type of a drum program. */
    private static final int       PROGRAM_TYPE_DRUM                   = 0;
    /** The removed program type of MPC 2 which is loaded as a drum program. */
    private static final String    TYPE_CLIP                           = "Clip";
    /** The zone play type of an instrument which cross-fades its layers. */
    private static final int       ZONE_PLAY_CROSSFADE                 = 3;

    private static final String [] ENDINGS_PRESET                      =
    {
        ".xpm",
        ".xpj",
        ".xty",
        ".xtd"
    };

    private static final String [] ENDINGS_PERFORMANCES                =
    {
        ".xpj",
        ".xty",
        ".xtd"
    };

    private final ObjectMapper     mapper                              = new ObjectMapper ();


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public MPCModernDetector (final INotifier notifier)
    {
        super ("Akai MPC Modern", "MPC", notifier, new MPCKeygroupDetectorUI ("MPC"), ENDINGS_PRESET);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    protected void configureFileEndings (final boolean detectPerformances)
    {
        this.fileEndings = detectPerformances ? ENDINGS_PERFORMANCES : ENDINGS_PRESET;
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        // Old Key-group XML format?
        if (sourceFile.getName ().toLowerCase ().endsWith (".xpm"))
            try
            {
                // The MPC tells the 2 formats apart by the content: XML starts with '<', the JSON
                // format is a GZIP stream (or plain text starting with the header)
                boolean isXML = false;
                try (final FileInputStream input = new FileInputStream (sourceFile))
                {
                    isXML = "<".equals (StreamUtils.readAscii (input, 1));
                }
                if (isXML)
                {
                    final String content = this.loadTextFile (sourceFile).trim ();
                    return this.readXmlFile (sourceFile, content);
                }
            }
            catch (final IOException ex)
            {
                this.notifier.logError (IDS_NOTIFY_ERR_LOAD_FILE, ex);
                return Collections.emptyList ();
            }

        return this.readJsonPresetFile (sourceFile);
    }


    /**
     * Load and parse the metadata description file.
     *
     * @param file The file
     * @param content The XML content to parse
     * @return The result
     */
    private List<IMultisampleSource> readXmlFile (final File file, final String content)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final Document document = XMLUtils.parseDocument (new InputSource (new StringReader (content)));
            return this.parseXml (file, document);
        }
        catch (final SAXException ex)
        {
            this.notifier.logError (BAD_METADATA_FILE, ex);
        }
        return Collections.emptyList ();
    }


    /**
     * Process the multi-sample metadata file and the related wave files.
     *
     * @param sourceFile The file which contained the XML document
     * @param document The metadata XML document
     * @return The parsed multi-sample source
     */
    private List<IMultisampleSource> parseXml (final File sourceFile, final Document document)
    {
        final Optional<Element> programElementOpt = this.getProgramElement (document);
        if (programElementOpt.isEmpty ())
            return Collections.emptyList ();

        final Element programElement = programElementOpt.get ();
        String type = programElement.getAttribute (MPCKeygroupTag.PROGRAM_TYPE);
        if (type == null || type.isBlank ())
            type = MPCKeygroupTag.TYPE_KEYGROUP;
        // The type is matched case-insensitively, the removed 'Clip' type is loaded as a drum
        // program
        final boolean isKeygroup = type.equalsIgnoreCase (MPCKeygroupTag.TYPE_KEYGROUP);
        final boolean isDrum = type.equalsIgnoreCase (MPCKeygroupTag.TYPE_DRUM) || type.equalsIgnoreCase (TYPE_CLIP);
        if (!isKeygroup && !isDrum)
        {
            this.notifier.logError ("IDS_MPC_UNSUPPORTED_TYPE", type);
            return Collections.emptyList ();
        }

        final Element programNameElement = XMLUtils.getChildElementByName (programElement, MPCKeygroupTag.PROGRAM_NAME);
        final String name = programNameElement == null ? FileUtils.getNameWithoutType (sourceFile) : programNameElement.getTextContent ();

        final Element instrumentsElement = XMLUtils.getChildElementByName (programElement, MPCKeygroupTag.PROGRAM_INSTRUMENTS);
        if (instrumentsElement == null)
            return Collections.emptyList ();
        final List<Element> instrumentElements = XMLUtils.getChildElementsByName (instrumentsElement, MPCKeygroupTag.INSTRUMENTS_INSTRUMENT);
        final int numKeygroups = XMLUtils.getChildElementIntegerContent (programElement, MPCKeygroupTag.PROGRAM_NUM_KEYGROUPS, 128);
        final double wheelShare = XMLUtils.getChildElementDoubleContent (programElement, MPCKeygroupTag.PROGRAM_WHEEL_TO_LFO, 0);
        final List<IGroup> groups = this.parseGroups (sourceFile.getParentFile (), numKeygroups, instrumentElements, isDrum, wheelShare);

        if (isDrum)
            this.applyDrumPadNoteMap (programElement, groups);

        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, name, groups);
        if (isDrum)
            multisampleSource.getMetadata ().setCategory ("Drums");

        applyPitchbend (programElement, groups);

        return Collections.singletonList (multisampleSource);
    }


    /**
     * Get the top program element and issues some checks.
     *
     * @param document The XML document from which to get the program element
     * @return The program element if present
     */
    private Optional<Element> getProgramElement (final Document document)
    {
        final Element top = document.getDocumentElement ();
        if (MPCKeygroupTag.ROOT.equals (top.getNodeName ()))
        {
            final Element versionElement = XMLUtils.getChildElementByName (top, MPCKeygroupTag.ROOT_VERSION);
            if (versionElement != null)
            {
                final String fileVersion = XMLUtils.getChildElementContent (versionElement, MPCKeygroupTag.VERSION_FILE_VERSION);
                final String platform = XMLUtils.getChildElementContent (versionElement, MPCKeygroupTag.VERSION_PLATFORM);
                this.notifier.log ("IDS_MPC_VERSION", fileVersion, platform);

                final Element programElement = XMLUtils.getChildElementByName (top, MPCKeygroupTag.ROOT_PROGRAM);
                if (programElement != null)
                    return Optional.of (programElement);
            }
        }

        this.notifier.logError (BAD_METADATA_FILE, "Unknown Root");
        return Optional.empty ();
    }


    /**
     * Parses all groups (= regions in SFZ).
     *
     * @param basePath The path where the XPM file is located, this is the base path for samples
     * @param numKeygroups The number of valid key-groups
     * @param instrumentElements The instrument elements
     * @param isDrum True, if it is a drum type (not a key-group)
     * @param wheelShare The share of the LFO amounts which is controlled by the modulation wheel
     * @return The parsed groups
     */
    private List<IGroup> parseGroups (final File basePath, final int numKeygroups, final List<Element> instrumentElements, final boolean isDrum, final double wheelShare)
    {
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final Element instrumentElement: instrumentElements)
        {
            final int instrumentNumber = XMLUtils.getIntegerAttribute (instrumentElement, MPCKeygroupTag.INSTRUMENT_NUMBER, 0);
            if (instrumentNumber > numKeygroups)
                continue;

            int keyLow = instrumentNumber;
            int keyHigh = instrumentNumber;
            if (!isDrum)
            {
                keyLow = XMLUtils.getChildElementIntegerContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_LOW_NOTE, 0);
                keyHigh = XMLUtils.getChildElementIntegerContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_HIGH_NOTE, 0);
            }

            PlayLogic zonePlay;
            try
            {
                final String zonePlayStr = XMLUtils.getChildElementContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_ZONE_PLAY);
                zonePlay = zonePlayStr == null || zonePlayStr.isBlank () ? PlayLogic.ALWAYS : ZonePlay.values ()[Integer.parseInt (zonePlayStr)].to ();
            }
            catch (final RuntimeException _)
            {
                zonePlay = PlayLogic.ALWAYS;
                this.notifier.logError (IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY);
            }

            boolean isOneShot = false;
            final int triggerMode = XMLUtils.getChildElementIntegerContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_TRIGGER_MODE, -1);
            TriggerType triggerType = TriggerType.ATTACK;
            if (triggerMode < 0)
            {
                final String oneShotStr = XMLUtils.getChildElementContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_ONE_SHOT);
                isOneShot = oneShotStr != null && MPCKeygroupTag.TRUE.equalsIgnoreCase (oneShotStr);
            }
            else
                switch (triggerMode)
                {
                    // One-Shot
                    case 0:
                        isOneShot = true;
                        break;
                    case 1:
                        triggerType = TriggerType.RELEASE;
                        break;
                    default:
                    case 2:
                        // Attack
                        break;
                }

            this.readZones (basePath, isDrum, zones, instrumentElement, keyLow, keyHigh, zonePlay, isOneShot, triggerType, wheelShare);
        }

        return groupIntoLayers (zones);
    }


    private void readZones (final File basePath, final boolean isDrum, final List<ISampleZone> zones, final Element instrumentElement, final int keyLow, final int keyHigh, final PlayLogic zonePlay, final boolean isOneShot, final TriggerType triggerType, final double wheelShare)
    {
        final String ignoreBaseNoteStr = XMLUtils.getChildElementContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_IGNORE_BASE_NOTE);
        final boolean ignoreBaseNote = ignoreBaseNoteStr != null && MPCKeygroupTag.TRUE.equals (ignoreBaseNoteStr);
        final Optional<IFilter> filter = parseFilter (instrumentElement);
        final IEnvelope volumeEnvelope = parseEnvelope (instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_ATTACK, MPCKeygroupTag.INSTRUMENT_VOLUME_HOLD, MPCKeygroupTag.INSTRUMENT_VOLUME_DECAY, MPCKeygroupTag.INSTRUMENT_VOLUME_SUSTAIN, MPCKeygroupTag.INSTRUMENT_VOLUME_RELEASE, MPCKeygroupTag.INSTRUMENT_VOLUME_ATTACK_CURVE, MPCKeygroupTag.INSTRUMENT_VOLUME_DECAY_CURVE, MPCKeygroupTag.INSTRUMENT_VOLUME_RELEASE_CURVE);
        final IEnvelope pitchEnvelope = parseEnvelope (instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_ATTACK, MPCKeygroupTag.INSTRUMENT_PITCH_HOLD, MPCKeygroupTag.INSTRUMENT_PITCH_DECAY, MPCKeygroupTag.INSTRUMENT_PITCH_SUSTAIN, MPCKeygroupTag.INSTRUMENT_PITCH_RELEASE, MPCKeygroupTag.INSTRUMENT_PITCH_ATTACK_CURVE, MPCKeygroupTag.INSTRUMENT_PITCH_DECAY_CURVE, MPCKeygroupTag.INSTRUMENT_PITCH_RELEASE_CURVE);

        final Element layersElement = XMLUtils.getChildElementByName (instrumentElement, MPCKeygroupTag.INSTRUMENT_LAYERS);
        if (layersElement == null)
            return;

        final int muteGroup = XMLUtils.getChildElementIntegerContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_MUTE_GROUP, 0);

        int sequencePosition = 0;
        for (final Element layerElement: XMLUtils.getChildElementsByName (layersElement, MPCKeygroupTag.LAYERS_LAYER))
        {
            final int velStart = XMLUtils.getChildElementIntegerContent (layerElement, MPCKeygroupTag.LAYER_VEL_START, 0);
            final int velEnd = XMLUtils.getChildElementIntegerContent (layerElement, MPCKeygroupTag.LAYER_VEL_END, 0);

            final Optional<ISampleZone> zoneOpt = this.parseSampleZone (layerElement, basePath, keyLow, keyHigh, velStart, velEnd, zonePlay, ignoreBaseNote, triggerType);
            if (zoneOpt.isEmpty ())
                continue;
            final ISampleZone zone = zoneOpt.get ();
            zones.add (zone);
            zone.setExclusiveGroup (Math.clamp (muteGroup, 0, MPCMuteGroups.MAX_MUTE_GROUPS));

            // The layers are cycled in their order
            if (zonePlay != PlayLogic.ALWAYS)
            {
                sequencePosition++;
                zone.setSequencePosition (sequencePosition);
            }

            // -----------------------------------------------------------
            // Amplitude

            final IEnvelopeModulator amplitudeModulator = zone.getAmplitudeEnvelopeModulator ();
            amplitudeModulator.setDepth (1.0);
            amplitudeModulator.getSource ().set (volumeEnvelope);

            final double ampVelocityAmount = XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_VELOCITY_TO_AMP_AMOUNT, 0);
            if (ampVelocityAmount > 0)
                zone.getAmplitudeVelocityModulator ().setDepth (ampVelocityAmount);

            // -----------------------------------------------------------
            // Pitch

            final double pitchEnvAmount = XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_ENV_AMOUNT, 0.5);
            if (pitchEnvAmount != 0.5)
            {
                final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
                pitchModulator.setDepth ((pitchEnvAmount - 0.5) * 2.0);
                pitchModulator.getSource ().set (pitchEnvelope);
            }

            zone.setOneShot (isOneShot);
            // No loop if it is a one-shot
            if (!isOneShot)
                this.parseLoop (layerElement, zone);

            if (filter.isPresent ())
                zone.setFilter (filter.get ());

            parseLfo (instrumentElement, zone, wheelShare);

            this.readMissingData (isDrum, zone);
        }
    }


    private static void applyPitchbend (final Element programElement, final List<IGroup> groups)
    {
        final double pitchBendRange = XMLUtils.getChildElementDoubleContent (programElement, MPCKeygroupTag.PROGRAM_PITCHBEND_RANGE, 0);
        if (pitchBendRange == 0)
            return;

        final int pitchBend = (int) Math.round (pitchBendRange * 1200.0);
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                zone.setBendUp (pitchBend);
                zone.setBendDown (-pitchBend);
            }
    }


    /**
     * Parse the filter settings from the instrument element.
     *
     * @param instrumentElement The instrument element
     * @return The filter or null
     */
    private static Optional<IFilter> parseFilter (final Element instrumentElement)
    {
        final int filterID = XMLUtils.getChildElementIntegerContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_TYPE, -1);
        if (filterID <= 0)
            return Optional.empty ();
        final double cutoff = XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_CUTOFF, 1);
        final double resonance = XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_RESONANCE, 0);
        final MPCFilter filter = new MPCFilter (filterID, cutoff, resonance);
        if (filter.getType () == null)
            return Optional.empty ();

        final double filterAmount = XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_ENV_AMOUNT, 0);
        if (filterAmount > 0)
        {
            final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
            cutoffModulator.setDepth (filterAmount);
            cutoffModulator.getSource ().set (parseEnvelope (instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_ATTACK, MPCKeygroupTag.INSTRUMENT_FILTER_HOLD, MPCKeygroupTag.INSTRUMENT_FILTER_DECAY, MPCKeygroupTag.INSTRUMENT_FILTER_SUSTAIN, MPCKeygroupTag.INSTRUMENT_FILTER_RELEASE, MPCKeygroupTag.INSTRUMENT_FILTER_ATTACK_CURVE, MPCKeygroupTag.INSTRUMENT_FILTER_DECAY_CURVE, MPCKeygroupTag.INSTRUMENT_FILTER_RELEASE_CURVE));
        }

        final double filterCutoffVelocityAmount = XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_VELOCITY_TO_FILTER_AMOUNT, 0);
        if (filterCutoffVelocityAmount > 0)
            filter.getCutoffVelocityModulator ().setDepth (filterCutoffVelocityAmount);

        filter.setCutoffKeyTracking (XMLUtils.getChildElementDoubleContent (instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_KEYTRACK, 0));

        return Optional.of (filter);
    }


    /**
     * Parse the LFO settings of an instrument element and apply them to a sample zone. Newer files
     * store the amounts in the LFO element, older ones (e.g. version 2.7) directly in the
     * instrument element.
     *
     * @param instrumentElement The instrument element
     * @param zone The sample zone to which to apply the LFO
     * @param wheelShare The share of the LFO amounts which is controlled by the modulation wheel
     */
    private static void parseLfo (final Element instrumentElement, final ISampleZone zone, final double wheelShare)
    {
        final Element lfoElement = XMLUtils.getChildElementByName (instrumentElement, MPCKeygroupTag.INSTRUMENT_LFO);
        if (lfoElement == null)
            return;

        final Element amountsElement = XMLUtils.getChildElementByName (lfoElement, MPCKeygroupTag.LFO_PITCH) == null ? instrumentElement : lfoElement;
        final double pitchAmount = XMLUtils.getChildElementDoubleContent (amountsElement, MPCKeygroupTag.LFO_PITCH, 0);
        final double volumeAmount = XMLUtils.getChildElementDoubleContent (amountsElement, MPCKeygroupTag.LFO_VOLUME, 0);
        final double cutoffAmount = XMLUtils.getChildElementDoubleContent (amountsElement, MPCKeygroupTag.LFO_CUTOFF, 0);
        if (pitchAmount <= 0 && volumeAmount <= 0 && cutoffAmount <= 0)
            return;

        // Tempo synchronized rates (Sync element) are not supported since the values are unknown
        final String resetStr = XMLUtils.getChildElementContent (lfoElement, MPCKeygroupTag.LFO_RESET);
        final boolean isKeySync = resetStr == null || MPCKeygroupTag.TRUE.equalsIgnoreCase (resetStr.trim ());
        final ILfo lfo = MPCLfo.createLfo (MPCLfo.parseWaveformName (XMLUtils.getChildElementContent (lfoElement, MPCKeygroupTag.LFO_TYPE)), XMLUtils.getChildElementDoubleContent (lfoElement, MPCKeygroupTag.LFO_RATE, 0.5), isKeySync);

        MPCLfo.setLfoModulator (zone.getAmplitudeLfoModulator (), lfo, volumeAmount, MPCLfo.VOLUME_SCALE, wheelShare);
        MPCLfo.setLfoModulator (zone.getPitchLfoModulator (), lfo, pitchAmount, MPCLfo.PITCH_SCALE, wheelShare);
        final Optional<IFilter> filter = zone.getFilter ();
        if (filter.isPresent ())
            MPCLfo.setLfoModulator (filter.get ().getCutoffLfoModulator (), lfo, cutoffAmount, MPCLfo.CUTOFF_SCALE, wheelShare);
    }


    /**
     * Parse the parameters of a sample zone from the layer element.
     *
     * @param layerElement The layer element
     * @param basePath The path where the XPM file is located, this is the base path for samples
     * @param keyLow The lower key of the sample
     * @param keyHigh The upper key of the sample
     * @param velStart The lower velocity of the sample
     * @param velEnd The upper velocity of the sample
     * @param zonePlay The zone play
     * @param ignoreBaseNote The ignore base note setting
     * @param triggerType The trigger type
     * @return The sample metadata or null
     */
    private Optional<ISampleZone> parseSampleZone (final Element layerElement, final File basePath, final int keyLow, final int keyHigh, final int velStart, final int velEnd, final PlayLogic zonePlay, final boolean ignoreBaseNote, final TriggerType triggerType)
    {
        final Element sampleNameElement = XMLUtils.getChildElementByName (layerElement, MPCKeygroupTag.LAYER_SAMPLE_NAME);
        if (sampleNameElement == null)
            return Optional.empty ();

        // Use this method to preserve whitespace since some filenames end with a space!
        final String sampleName = sampleNameElement.getTextContent ();
        if (sampleName.isBlank ())
            return Optional.empty ();

        final ISampleData sampleData;
        try
        {
            sampleData = new WavFileSampleData (findFileIgnoreCase (basePath, sampleName + ".WAV"));
        }
        catch (final IOException _)
        {
            this.notifier.logError (IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY);
            return Optional.empty ();
        }
        final ISampleZone zone = new DefaultSampleZone (sampleName, sampleData);

        zone.setKeyLow (keyLow);
        zone.setKeyHigh (keyHigh);
        try
        {
            zone.setPlayLogic (zonePlay);
        }
        catch (final RuntimeException _)
        {
            this.notifier.logError (IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY);
        }
        if (triggerType != TriggerType.ATTACK)
            zone.setTrigger (triggerType);

        zone.setVelocityLow (velStart);
        zone.setVelocityHigh (velEnd);

        final String activeStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_ACTIVE);
        if (activeStr != null && !activeStr.equalsIgnoreCase (MPCKeygroupTag.TRUE))
            return Optional.of (zone);

        final String volumeStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_VOLUME);
        if (volumeStr != null && !volumeStr.isBlank ())
            zone.setGain (convertGain (Double.parseDouble (volumeStr)));

        final String panStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_PAN);
        if (panStr != null && !panStr.isBlank ())
            zone.setPanning (Math.clamp (Double.parseDouble (panStr) * 2.0d - 1.0d, -1.0d, 1.0d));

        final String pitchStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_PITCH);
        if (pitchStr != null && !pitchStr.isBlank ())
            zone.setTuning (Double.parseDouble (pitchStr));
        else
        {
            double pitch = XMLUtils.getChildElementDoubleContent (layerElement, MPCKeygroupTag.LAYER_COARSE_TUNE, 0);
            pitch += XMLUtils.getChildElementDoubleContent (layerElement, MPCKeygroupTag.LAYER_FINE_TUNE, 0);
            zone.setTuning (pitch);
        }

        // The root note is strangely one more then the lower upper keys!
        final String rootNoteStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_ROOT_NOTE);
        if (rootNoteStr != null && !rootNoteStr.isBlank ())
            zone.setKeyRoot (Integer.parseInt (rootNoteStr) - 1);

        final String keyTrackStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_KEY_TRACK);
        if (keyTrackStr != null && !keyTrackStr.isBlank () && ignoreBaseNote)
            zone.setKeyTracking (MPCKeygroupTag.TRUE.equals (keyTrackStr) ? 1.0 : 0.0);

        // Play-back start/end
        final String sliceStartStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_SLICE_START);
        if (sliceStartStr != null && !sliceStartStr.isBlank ())
            zone.setStart (Integer.parseInt (sliceStartStr));
        final String sliceEndStr = XMLUtils.getChildElementContent (layerElement, MPCKeygroupTag.LAYER_SLICE_END);
        if (sliceEndStr != null && !sliceEndStr.isBlank ())
            zone.setStop (Integer.parseInt (sliceEndStr));

        return Optional.of (zone);
    }


    /**
     * Parse the loop settings from the layer element.
     *
     * @param layerElement THe layer element
     * @param zone Where to store the data
     */
    private void parseLoop (final Element layerElement, final ISampleZone zone)
    {
        if (this.settingsConfiguration.ignoreLoops ())
            return;

        // There might be no loop, forward or reverse
        final int sliceLoop = XMLUtils.getChildElementIntegerContent (layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP, -1);
        if (sliceLoop <= 0)
            return;

        // There is a loop, is it reversed?
        if (sliceLoop == 3)
            zone.setReversed (true);

        final ISampleLoop sampleLoop = new DefaultSampleLoop ();
        final int sliceLoopStart = XMLUtils.getChildElementIntegerContent (layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP_START, -1);
        if (sliceLoopStart >= 0)
            sampleLoop.setStart (sliceLoopStart);
        final int stop = zone.getStop ();
        if (stop <= 0)
            return;
        sampleLoop.setEnd (stop);
        final int loopCrossfade = XMLUtils.getChildElementIntegerContent (layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP_CROSSFADE, 0);
        sampleLoop.setCrossfade (loopCrossfade / (double) sampleLoop.getLength ());

        zone.getLoops ().add (sampleLoop);
    }


    /**
     * Read missing metadata from the WAV file if necessary.
     *
     * @param isDrum True if it is a Drum patch
     * @param zone Where to store the data
     */
    private void readMissingData (final boolean isDrum, final ISampleZone zone)
    {
        final boolean needsUpdate = zone.getStop () > 0;
        final boolean needsRootKey = !isDrum && zone.getKeyRoot () < 0;

        try
        {
            if (needsUpdate || needsRootKey)
            {
                final Optional<ISampleData> sampleData = zone.getSampleData ();
                if (sampleData.isPresent ())
                    sampleData.get ().addZoneData (zone, needsRootKey, false);
            }
        }
        catch (final FileNotFoundException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_FILE_NOT_FOUND", ex);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_BROKEN_WAV", ex);
        }
    }


    /**
     * Create groups from the velocity values of the individual samples.
     *
     * @param zones The sample zones to group into groups
     * @return The layers
     */
    private static List<IGroup> groupIntoLayers (final List<ISampleZone> zones)
    {
        final Map<String, IGroup> layerMap = new HashMap<> ();

        int count = 1;

        for (final ISampleZone zone: zones)
        {
            final String id = zone.getVelocityLow () + "-" + zone.getVelocityHigh ();
            final IGroup group = layerMap.computeIfAbsent (id, _ -> new DefaultGroup ());

            if (group.getName () == null)
            {
                group.setName ("Layer " + count);
                count++;
            }

            group.addSampleZone (zone);
        }

        return new ArrayList<> (layerMap.values ());
    }


    /**
     * Update the low/high key and root note if not set with the note found in the pad note mapping.
     *
     * @param programElement The program element which contains the pad note map
     * @param groups The groups which contain the samples to be updated
     */
    private void applyDrumPadNoteMap (final Element programElement, final List<IGroup> groups)
    {
        final Element padNoteMapElement = XMLUtils.getChildElementByName (programElement, MPCKeygroupTag.PROGRAM_PAD_NOTE_MAP);
        if (padNoteMapElement == null)
            return;

        final Map<Integer, Integer> padNoteMap = HashMap.newHashMap (128);
        for (final Element padNoteElement: XMLUtils.getChildElementsByName (padNoteMapElement, MPCKeygroupTag.PAD_NOTE_MAP_PAD_NOTE, false))
        {
            final int padNumber = XMLUtils.getIntegerAttribute (padNoteElement, MPCKeygroupTag.PAD_NOTE_NUMBER, 0);
            if (padNumber < 1 || padNumber > 128)
            {
                this.notifier.logError ("IDS_MPC_PAD_OUT_OF_RANGE", Integer.toString (padNumber));
                return;
            }

            final int note = XMLUtils.getChildElementIntegerContent (padNoteElement, MPCKeygroupTag.PAD_NOTE_NOTE, -1);
            if (note >= 0)
                padNoteMap.put (Integer.valueOf (padNumber), Integer.valueOf (note));
        }

        for (final IGroup layer: groups)
            for (final ISampleZone zone: layer.getSampleZones ())
            {
                final Integer noteNumber = padNoteMap.get (Integer.valueOf (zone.getKeyLow ()));
                if (noteNumber == null)
                {
                    this.notifier.logError ("IDS_MPC_PAD_OUT_OF_RANGE", "null");
                    return;
                }

                final int nn = noteNumber.intValue ();
                zone.setKeyLow (nn);
                zone.setKeyHigh (nn);
                if (zone.getKeyRoot () < 0)
                    zone.setKeyRoot (nn);
            }
    }


    /**
     * Convert a volume in the range of [0..1] which represent [-Inf..6dB] to a range of
     * [-12dB..12dB].
     *
     * @param volume The volume to convert
     * @return The converted volume DB
     */
    private static double convertGain (final double volume)
    {
        final double result = volume - MPCKeygroupConstants.MINUS_12_DB;
        return result * 18.0 / MPCKeygroupConstants.VALUE_RANGE - 12;
    }


    private static IEnvelope parseEnvelope (final Element element, final String attackTag, final String holdTag, final String decayTag, final String sustainTag, final String releaseTag, final String attackCurveTag, final String decayCurveTag, final String releaseCurveTag)
    {
        final IEnvelope envelope = new DefaultEnvelope ();
        envelope.setAttackTime (getEnvelopeAttribute (element, attackTag, MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, 0, true));
        envelope.setHoldTime (getEnvelopeAttribute (element, holdTag, MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, 0, true));
        envelope.setDecayTime (getEnvelopeAttribute (element, decayTag, MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, 0, true));
        envelope.setReleaseTime (getEnvelopeAttribute (element, releaseTag, MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, 0.63, true));

        envelope.setSustainLevel (getEnvelopeAttribute (element, sustainTag, 0, 1, 1, false));

        envelope.setAttackSlope (Math.clamp (XMLUtils.getChildElementDoubleContent (element, attackCurveTag, 0.5) * 2.0 - 1.0, -1.0, 1.0));
        envelope.setDecaySlope (Math.clamp (XMLUtils.getChildElementDoubleContent (element, decayCurveTag, 0.5) * 2.0 - 1.0, -1.0, 1.0));
        envelope.setReleaseSlope (Math.clamp (XMLUtils.getChildElementDoubleContent (element, releaseCurveTag, 0.5) * 2.0 - 1.0, -1.0, 1.0));

        return envelope;
    }


    private static double getEnvelopeAttribute (final Element element, final String attribute, final double minimum, final double maximum, final double defaultValue, final boolean logarithmic)
    {
        final double value = XMLUtils.getChildElementDoubleContent (element, attribute, defaultValue);
        if (value < 0)
            return defaultValue;
        return logarithmic ? denormalizeLogarithmicEnvTimeValue (value, minimum, maximum) : MathUtils.denormalizeValue (value, minimum, maximum);
    }


    private static double denormalizeLogarithmicEnvTimeValue (final double value, final double minimum, final double maximum)
    {
        return minimum * Math.exp (Math.clamp (value, 0, 1) * Math.log (maximum / minimum));
    }


    private List<IMultisampleSource> readJsonPresetFile (final File sourceFile)
    {
        try
        {
            final Optional<JsonDocument> document = this.loadJsonDocument (sourceFile);
            if (document.isEmpty ())
                return Collections.emptyList ();
            return this.readJsonData (sourceFile, document.get ().root (), document.get ().jsonFormat ());
        }
        catch (final IOException ex)
        {
            this.notifier.logError (IDS_NOTIFY_ERR_LOAD_FILE, ex);
            return Collections.emptyList ();
        }
    }


    /** {@inheritDoc} */
    @Override
    protected List<IPerformanceSource> readPerformanceFile (final File sourceFile)
    {
        try
        {
            final Optional<JsonDocument> document = this.loadJsonDocument (sourceFile);
            if (document.isEmpty ())
                return Collections.emptyList ();

            final JsonNode dataNode = document.get ().root ().get ("data");
            if (dataNode == null)
            {
                this.notifier.logError ("IDS_MPC_DATA_MISSING");
                return Collections.emptyList ();
            }

            final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
            performanceSource.setName (FileUtils.getNameWithoutType (sourceFile));
            for (final JsonNode trackNode: collectSampleTrackNodes (dataNode, document.get ().jsonFormat ()))
            {
                if (this.waitForDelivery ())
                    return Collections.emptyList ();

                // The transposition is a setting of the instrument instead of the zones
                final JsonNode programNode = trackNode.get (TAG_PROGRAM);
                final IMultisampleSource multisampleSource = this.readJsonProgram (sourceFile, dataNode, programNode, document.get ().jsonFormat (), false);
                final int midiChannel = MPC3ProjectFile.toMidiChannel (trackNode.path ("midiInputRoute").path ("inputChannel").asInt (0));
                final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, midiChannel);
                instrumentSource.setName (trackNode.path ("name").asText (multisampleSource.getName ()));

                // The volume, panorama, mute and solo of the track are the ones of the mixer of the
                // program, the ones of the track itself are not used
                final JsonNode mixableNode = programNode.path ("mixable");
                instrumentSource.setGain (MPC3ProjectFile.volumeToDb (mixableNode.path ("volume").asDouble (MPC3ProjectFile.VOLUME_0_DB)));
                instrumentSource.setPanning (Math.clamp (mixableNode.path ("pan").asDouble (0.5) * 2.0 - 1.0, -1.0, 1.0));
                instrumentSource.setMute (mixableNode.path ("mute").asBoolean (false));
                instrumentSource.setSolo (mixableNode.path ("solo").asBoolean (false));
                // The notes of a drum program select the pads, a transposition would move the pads
                if (programNode.path ("type").asInt (-1) != PROGRAM_TYPE_DRUM)
                    instrumentSource.setTranspose (programNode.path (TAG_TRANSPOSE).asInt (0) + programNode.path ("keygroup").path (TAG_TRANSPOSE).asInt (0));
                performanceSource.addInstrument (instrumentSource);
            }

            return performanceSource.getInstruments ().isEmpty () ? Collections.emptyList () : Collections.singletonList (performanceSource);
        }
        catch (final IOException ex)
        {
            this.notifier.logError (IDS_NOTIFY_ERR_LOAD_FILE, ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Load a MPC 3 JSON file (project, track or program): a GZIP compressed text with 5 header
     * lines followed by the JSON document.
     *
     * @param sourceFile The file to load
     * @return The parsed document or empty if it is not a supported file or the detection was
     *         cancelled
     * @throws IOException Could not read the file
     */
    private Optional<JsonDocument> loadJsonDocument (final File sourceFile) throws IOException
    {
        try (final BufferedReader reader = new BufferedReader (new InputStreamReader (openJsonStream (sourceFile), StandardCharsets.UTF_8)))
        {
            // The header consists of 5 lines which contain no white-spaces
            final String [] header = new String [5];
            for (int i = 0; i < 5; i++)
            {
                final String line = reader.readLine ();
                header[i] = line == null ? "" : line.trim ();
            }

            if (!"ACVS".equals (header[0]))
            {
                this.notifier.logError (IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE, header[0]);
                return Optional.empty ();
            }

            if (!"json".equals (header[3]))
            {
                this.notifier.logError (IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE, "Encoding is '" + header[3] + "'");
                return Optional.empty ();
            }

            JSONFormat jsonFormat;
            switch (header[2])
            {
                case "SerialisableProjectData" -> jsonFormat = JSONFormat.PROJECT;
                case "SerialisableTrackData" -> jsonFormat = JSONFormat.TRACK;
                case "SerialisableProgramData" -> jsonFormat = JSONFormat.PROGRAM;
                default -> {
                    this.notifier.logError (IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE, header[2]);
                    return Optional.empty ();
                }
            }

            final String version = header[1];
            final String operatingSystem = header[4];
            this.notifier.log ("IDS_MPC_TRACK_OR_PROJECT_VERSION", jsonFormat.getName (), version, operatingSystem);

            if (this.waitForDelivery ())
                return Optional.empty ();

            final String jsonCode = reader.readAllAsString ();

            if (this.waitForDelivery ())
                return Optional.empty ();

            return Optional.of (new JsonDocument (this.getContent (jsonCode), jsonFormat));
        }
    }


    /**
     * Open the stream of a MPC 3 JSON file. The MPC always writes a GZIP stream but also reads
     * uncompressed files.
     *
     * @param sourceFile The file to open
     * @return The stream which provides the uncompressed content
     * @throws IOException Could not open the file
     */
    private static InputStream openJsonStream (final File sourceFile) throws IOException
    {
        final BufferedInputStream input = new BufferedInputStream (new FileInputStream (sourceFile));
        try
        {
            input.mark (2);
            final boolean isGZIP = input.read () == 0x1F && input.read () == 0x8B;
            input.reset ();
            return isGZIP ? new GZIPInputStream (input) : input;
        }
        catch (final IOException ex)
        {
            input.close ();
            throw ex;
        }
    }


    /**
     * Parse the JSON description file.
     *
     * @param multiSampleFile The file
     * @param root The root node of the JSON structure
     * @param jsonFormat The JSON format
     * @return The result
     * @throws IOException Error reading the file
     */
    private List<IMultisampleSource> readJsonData (final File multiSampleFile, final JsonNode root, final JSONFormat jsonFormat) throws IOException
    {
        final JsonNode dataNode = root.get ("data");
        if (dataNode == null)
        {
            this.notifier.logError ("IDS_MPC_DATA_MISSING");
            return Collections.emptyList ();
        }

        final List<IMultisampleSource> results = new ArrayList<> ();
        for (final JsonNode programNode: collectProgramNodes (dataNode, jsonFormat))
        {
            final int programType = programNode.path ("type").asInt (-1);
            if (programType != PROGRAM_TYPE_KEYGROUP && programType != PROGRAM_TYPE_DRUM)
            {
                this.notifier.logError ("IDS_MPC_UNSUPPORTED_TYPE", Integer.toString (programType));
                continue;
            }
            results.add (this.readJsonProgram (multiSampleFile, dataNode, programNode, jsonFormat, true));
        }
        return results;
    }


    /**
     * Read a key-group or drum program of the JSON description file.
     *
     * @param multiSampleFile The file
     * @param dataNode The data node of the JSON structure which contains the sample list
     * @param programNode The program node
     * @param jsonFormat The JSON format
     * @param includeTranspose If true, the transposition of the program is added to the tuning of
     *            the zones, otherwise it is not read
     * @return The multi-sample source
     * @throws IOException Error reading the file
     */
    private IMultisampleSource readJsonProgram (final File multiSampleFile, final JsonNode dataNode, final JsonNode programNode, final JSONFormat jsonFormat, final boolean includeTranspose) throws IOException
    {
        final String programName = programNode.get ("name").asText ();
        final String n = this.settingsConfiguration.isPreferFolderName () ? this.sourceFolder.getName () : programName;
        final String [] parts = AudioFileUtils.createPathParts (multiSampleFile.getParentFile (), this.sourceFolder, n);
        final IGroup group = new DefaultGroup ();
        final IMultisampleSource multisampleSource = AbstractDetector.createMultisampleSource (this.settingsConfiguration, multiSampleFile, parts, programName, Collections.singletonList (group));

        final double programTranspose = includeTranspose ? programNode.get (TAG_TRANSPOSE).asDouble () : 0;

        // -------------------------------------------------------------------------------
        // Read all sample info
        // The samples are listed in the file (projects and track files before track version 6)
        // and in the program (since program version 6). The layers reference their sample by
        // the file path, older files are also matched by the sample name.
        final Map<String, SampleInfo> sampleInfos = new HashMap<> ();
        readSampleInfos (programNode.path ("samples"), sampleInfos);
        if (dataNode != programNode)
            readSampleInfos (dataNode.path ("samples"), sampleInfos);

        // -------------------------------------------------------------------------------
        // Read key-group parameters
        final JsonNode keygroupNode = programNode.get ("keygroup");
        double keygroupTranspose = 0;
        int pitchBendUp = 0;
        int pitchBendDown = 0;
        MPCEnvelopesAndFilter globalEnvelopesAndFilter = null;
        double wheelShare = 0;
        if (keygroupNode != null)
        {
            wheelShare = keygroupNode.path ("wheelToLfo").path (VALUE0).asDouble (0);
            keygroupTranspose = programTranspose + (includeTranspose ? keygroupNode.get (TAG_TRANSPOSE).asDouble () : 0);
            // The ranges are semi-tones, e.g. the default of 2 (the fraction of an octave
            // in 'pitchBendRange' confirms it)
            pitchBendUp = keygroupNode.get ("pitchBendPositiveRange").asInt () * 100;
            pitchBendDown = keygroupNode.get ("pitchBendNegativeRange").asInt () * 100;
            final JsonNode synthSectionNode = keygroupNode.get ("synthSection");
            globalEnvelopesAndFilter = new MPCEnvelopesAndFilter (synthSectionNode, true);
        }

        // -------------------------------------------------------------------------------
        // Read all layers - strangely all key-group settings seem to be under drum
        // A key-group program has one instrument for each key-group (the number is given by
        // 'numKeygroups'), a drum program has one instrument for each of the 128 pads which are
        // mapped to the MIDI notes by the pad note map of the program
        final boolean isDrum = programNode.path ("type").asInt (PROGRAM_TYPE_KEYGROUP) == PROGRAM_TYPE_DRUM;
        final JsonNode noteForPadNode = programNode.path ("padNoteMap").path ("noteForPad");
        final int numInstruments = isDrum || keygroupNode == null ? 128 : Math.clamp (keygroupNode.path ("numKeygroups").asInt (128), 1, 128);
        final JsonNode drumNode = programNode.get ("drum");
        final Iterator<JsonNode> instrumentsNodes = drumNode.get ("instruments").elements ();
        for (int instrumentIndex = 0; instrumentIndex < numInstruments && instrumentsNodes.hasNext (); instrumentIndex++)
        {
            final JsonNode instrumentNode = instrumentsNodes.next ();
            final int coarseTune = instrumentNode.get ("coarseTune").asInt ();
            final int fineTune = instrumentNode.get ("fineTune").asInt ();
            final double tuning = keygroupTranspose + coarseTune + fineTune / 100.0;

            int lowNote = instrumentNode.get ("lowNote").asInt ();
            int highNote = instrumentNode.get ("highNote").asInt ();
            if (isDrum)
            {
                lowNote = Math.clamp (noteForPadNode.path ("value" + instrumentIndex).asInt (36 + instrumentIndex), 0, 127);
                highNote = lowNote;
            }

            final PlayLogic zonePlay = this.readJsonZonePlay (instrumentNode);
            int sequencePosition = 0;

            final Iterator<JsonNode> layersNodes = instrumentNode.get ("layersv").elements ();
            while (layersNodes.hasNext ())
            {
                final Optional<ISampleZone> sampleZone = this.readJsonSampleZone (multiSampleFile, instrumentNode, layersNodes.next (), lowNote, highNote, pitchBendUp, pitchBendDown, tuning, sampleInfos, globalEnvelopesAndFilter, wheelShare, jsonFormat);
                if (sampleZone.isPresent ())
                {
                    final ISampleZone zone = sampleZone.get ();
                    // The note only selects the pad, the sample always plays at its own pitch.
                    // Some factory kits have the key tracking of the layers enabled nevertheless
                    if (isDrum)
                    {
                        zone.setKeyTracking (0);
                        zone.setKeyRoot (lowNote);
                    }
                    if (zonePlay != PlayLogic.ALWAYS)
                    {
                        zone.setPlayLogic (zonePlay);
                        sequencePosition++;
                        zone.setSequencePosition (sequencePosition);
                    }
                    readJsonTriggerMode (instrumentNode, zone);
                    zone.setExclusiveGroup (Math.clamp (instrumentNode.path ("whichMuteGroup").asInt (0), 0, MPCMuteGroups.MAX_MUTE_GROUPS));
                    group.addSampleZone (zone);
                }
            }
        }

        if (isDrum)
            multisampleSource.getMetadata ().setCategory ("Drums");

        return multisampleSource;
    }


    /**
     * Read how the layers of an instrument are chosen: 0 = cycle, 1 = velocity, 2 = random and 3 =
     * cross-fade.
     *
     * @param instrumentNode The instrument node
     * @return The play logic
     */
    private PlayLogic readJsonZonePlay (final JsonNode instrumentNode)
    {
        // The name 'zonePlayTime' is a typo in the format, it is the zone play type
        final int zonePlayType = instrumentNode.path ("zonePlayTime").asInt (ZonePlay.VELOCITY.ordinal ());
        // There is no play logic for cross-fading the layers
        if (zonePlayType == ZONE_PLAY_CROSSFADE)
            return PlayLogic.ALWAYS;

        final ZonePlay [] zonePlays = ZonePlay.values ();
        if (zonePlayType >= 0 && zonePlayType < zonePlays.length)
            return zonePlays[zonePlayType].to ();

        this.notifier.logError (IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY);
        return PlayLogic.ALWAYS;
    }


    /**
     * Read the trigger mode of an instrument: 0 = one-shot, 1 = note-off, 2 = note-on and 3 =
     * toggle. Instruments before version 3 only have a one-shot flag.
     *
     * @param instrumentNode The instrument node
     * @param zone Where to store the data
     */
    private static void readJsonTriggerMode (final JsonNode instrumentNode, final ISampleZone zone)
    {
        final JsonNode triggerModeNode = instrumentNode.get ("triggerMode");
        final int triggerMode = triggerModeNode == null ? -1 : triggerModeNode.asInt ();
        if (triggerMode == 0 || triggerModeNode == null && instrumentNode.path ("oneShot").asBoolean (false))
        {
            zone.setOneShot (true);
            // No loop if it is a one-shot
            zone.getLoops ().clear ();
        }
        else if (triggerMode == 1)
            zone.setTrigger (TriggerType.RELEASE);
    }


    /**
     * Read the entries of a sample list.
     *
     * @param samplesNode The sample list node
     * @param sampleInfos Where to add the sample information, added by the path and the name of the
     *            sample
     */
    private static void readSampleInfos (final JsonNode samplesNode, final Map<String, SampleInfo> sampleInfos)
    {
        for (final JsonNode sampleNode: samplesNode)
        {
            final JsonNode metadata = sampleNode.get ("metadata");
            if (metadata == null)
                continue;
            final SampleInfo sampleInfo = new SampleInfo ();
            // The root note of the sample is the MIDI note (unlike the one of a layer)
            sampleInfo.rootNote = metadata.path ("rootNote").asInt (-1);
            sampleInfo.tuning = metadata.path ("tune").asDouble (0);
            final String path = sampleNode.path ("path").asText ("");
            if (!path.isBlank ())
                sampleInfos.putIfAbsent (PATH_PREFIX + path.toLowerCase (Locale.ROOT), sampleInfo);
            sampleInfos.putIfAbsent (sampleNode.path ("name").asText (""), sampleInfo);
        }
    }


    private static List<JsonNode> collectProgramNodes (final JsonNode dataNode, final JSONFormat jsonFormat)
    {
        if (jsonFormat == JSONFormat.PROGRAM)
            return Collections.singletonList (dataNode);

        final List<JsonNode> programNodes = new ArrayList<> ();
        for (final JsonNode trackNode: collectSampleTrackNodes (dataNode, jsonFormat))
            programNodes.add (trackNode.get (TAG_PROGRAM));
        return programNodes;
    }


    /**
     * Collect the tracks which contain a key-group or a drum program. A track file contains one
     * track, which is the data node itself, a project contains a list of tracks.
     *
     * @param dataNode The data node of the JSON structure
     * @param jsonFormat The JSON format
     * @return The track nodes, empty for a program file
     */
    private static List<JsonNode> collectSampleTrackNodes (final JsonNode dataNode, final JSONFormat jsonFormat)
    {
        if (jsonFormat == JSONFormat.PROGRAM)
            return Collections.emptyList ();

        if (jsonFormat == JSONFormat.TRACK)
            return isSampleTrack (dataNode) ? Collections.singletonList (dataNode) : Collections.emptyList ();

        // jsonFormat == JSONFormat.PROJECT
        final JsonNode tracksNode = dataNode.get ("tracks");
        if (tracksNode == null)
            return Collections.emptyList ();

        final List<JsonNode> trackNodes = new ArrayList<> ();
        final Iterator<JsonNode> trackNodesIterator = tracksNode.elements ();
        while (trackNodesIterator.hasNext ())
        {
            final JsonNode trackNode = trackNodesIterator.next ();
            if (isSampleTrack (trackNode))
                trackNodes.add (trackNode);
        }
        return trackNodes;
    }


    /**
     * Check if a track plays samples which can be converted: all key-group tracks and the drum
     * tracks which contain at least 1 sample. Unused drum tracks are common in projects.
     *
     * @param trackNode The track node
     * @return True if it is a key-group or a used drum track
     */
    private static boolean isSampleTrack (final JsonNode trackNode)
    {
        final JsonNode programNode = trackNode.path (TAG_PROGRAM);
        final int programType = programNode.path ("type").asInt (-1);
        if (programType == PROGRAM_TYPE_KEYGROUP)
            return true;
        if (programType != PROGRAM_TYPE_DRUM)
            return false;

        for (final JsonNode instrumentNode: programNode.path ("drum").path ("instruments"))
            for (final JsonNode layerNode: instrumentNode.path ("layersv"))
                if (layerNode.path ("active").asBoolean (false) && !layerNode.path ("sampleFile").asText ("").isBlank ())
                    return true;
        return false;
    }


    private Optional<ISampleZone> readJsonSampleZone (final File multiSampleFile, final JsonNode instrumentNode, final JsonNode layerNode, final int lowNote, final int highNote, final int pitchBendUp, final int pitchBendDown, final double tuning, final Map<String, SampleInfo> sampleInfos, final MPCEnvelopesAndFilter globalEnvelopesAndFilter, final double wheelShare, final JSONFormat jsonFormat) throws IOException
    {
        if (!layerNode.get ("active").asBoolean ())
            return Optional.empty ();

        final String sampleName = layerNode.get ("sampleName").asText ();
        final String sampleFileName = layerNode.get ("sampleFile").asText ();
        if (sampleName.isBlank () || sampleFileName.isBlank ())
            return Optional.empty ();

        final String sampleFolderName = FileUtils.getNameWithoutType (multiSampleFile);
        final File path = new File (multiSampleFile.getParentFile (), sampleFolderName + "_[" + jsonFormat.getName () + "Data]");
        final File file = findFileIgnoreCase (path, sampleFileName);
        if (!file.exists ())
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_SAMPLE_DOES_NOT_EXIST", file.getAbsolutePath ());
            return Optional.empty ();
        }

        final ISampleData sampleData = new WavFileSampleData (file);
        final ISampleZone sampleZone = new DefaultSampleZone (sampleName, sampleData);
        sampleZone.setBendUp (pitchBendUp);
        sampleZone.setBendDown (-pitchBendDown);

        // The layers reference their sample by the file path, the name is only a fallback
        SampleInfo sampleInfo = sampleInfos.get (PATH_PREFIX + sampleFileName.toLowerCase (Locale.ROOT));
        if (sampleInfo == null)
            sampleInfo = sampleInfos.get (sampleName);
        // The root note of a layer is stored one higher than the MIDI note, 0 means that the root
        // note of the sample is used, which is stored as the MIDI note in the sample list
        final int rootNote = layerNode.get ("rootNote").asInt ();
        if (rootNote > 0)
            sampleZone.setKeyRoot (rootNote - 1);
        else if (sampleInfo != null && sampleInfo.rootNote >= 0)
            sampleZone.setKeyRoot (sampleInfo.rootNote);

        // The instrument tuning is already part of the tuning parameter, the layer adds its own
        final int layerCoarseTune = layerNode.path ("coarseTune").asInt ();
        final int layerFineTune = layerNode.path ("fineTune").asInt ();
        final double layerTuning = layerCoarseTune + layerFineTune / 100.0;
        sampleZone.setTuning (layerTuning + tuning + (sampleInfo != null ? sampleInfo.tuning : 0));

        // The volume of a layer is an object; the gain coefficient is the linear amplitude
        final JsonNode volumeNode = layerNode.get ("volume");
        if (volumeNode != null)
        {
            final double gainCoefficient = volumeNode.path ("gainCoefficient").asDouble (1);
            if (gainCoefficient > 0)
                sampleZone.setGain (20.0 * Math.log10 (gainCoefficient));
        }

        sampleZone.setPanning (layerNode.get ("pan").asDouble () * 2.0 - 1.0);
        sampleZone.setKeyLow (lowNote);
        sampleZone.setKeyHigh (highNote);
        sampleZone.setVelocityLow (layerNode.get ("velocityStart").asInt ());
        sampleZone.setVelocityHigh (layerNode.get ("velocityEnd").asInt ());
        // The played part of the sample is the region in the slice information, 'sampleStart' and
        // 'sampleEnd' are not used for playback by the MPC and are only a fallback
        final JsonNode sliceRegionNode = layerNode.path ("sliceInfo");
        final boolean hasSliceRegion = sliceRegionNode.path ("End").asInt (0) > 0;
        // -9999..+9999 -> negative values currently not supported
        final int offset = Math.max (0, layerNode.get ("offset").asInt ());
        final int start = offset + (hasSliceRegion ? sliceRegionNode.path ("Start").asInt (0) : layerNode.get ("sampleStart").asInt ());
        if (start > 0)
            sampleZone.setStart (start);
        final int playbackEnd = hasSliceRegion ? sliceRegionNode.path ("End").asInt (0) : layerNode.get ("sampleEnd").asInt ();
        if (playbackEnd > 0)
            sampleZone.setStop (playbackEnd);

        sampleZone.setReversed (layerNode.get ("direction").asInt () > 0);

        // If the base note is ignored, the sample always plays at its own pitch
        final boolean ignoreBaseNote = instrumentNode.path ("ignoreBaseNote").asBoolean (false);
        sampleZone.setKeyTracking (!ignoreBaseNote && layerNode.get ("keyTrackEnable").asBoolean () ? 1.0 : 0);

        final JsonNode overrideSliceLoopModeNode = layerNode.get ("layerLoopModeOverridesSliceLoopMode");
        if (overrideSliceLoopModeNode != null && overrideSliceLoopModeNode.asBoolean ())
        {
            final int loopMode = layerNode.get ("loopMode").asInt ();
            final int stop = layerNode.get ("loopEnd").asInt ();
            if (loopMode > 0 && stop > 0)
            {
                final ISampleLoop sampleLoop = new DefaultSampleLoop ();
                sampleLoop.setStart (layerNode.get ("loopStart").asInt ());
                sampleLoop.setEnd (stop);
                final int loopCrossfade = layerNode.get ("loopCrossfadeLength").asInt ();
                sampleLoop.setCrossfade (loopCrossfade / (double) sampleLoop.getLength ());
                sampleZone.getLoops ().add (sampleLoop);
            }
        }
        else
        {
            final JsonNode sliceInfoNode = layerNode.get ("sliceInfo");
            final int loopMode = sliceInfoNode.get ("LoopMode").asInt ();
            final int stop = sliceInfoNode.get ("End").asInt ();
            if (loopMode > 0 && stop > 0)
            {
                final ISampleLoop sampleLoop = new DefaultSampleLoop ();
                sampleLoop.setStart (sliceInfoNode.get ("LoopStart").asInt ());
                sampleLoop.setEnd (stop);
                final int loopCrossfade = sliceInfoNode.get ("LoopCrossfadeLength").asInt ();
                sampleLoop.setCrossfade (loopCrossfade / (double) sampleLoop.getLength ());
                sampleZone.getLoops ().add (sampleLoop);
            }
        }

        final JsonNode synthSectionNode = instrumentNode.get ("synthSection");
        final MPCEnvelopesAndFilter envelopesAndFilter = new MPCEnvelopesAndFilter (synthSectionNode, false);

        // Set global filter and envelopes, if present or sample zone settings
        if (globalEnvelopesAndFilter != null && globalEnvelopesAndFilter.getFilter () != null)
            sampleZone.setFilter (globalEnvelopesAndFilter.getFilter ());
        else if (envelopesAndFilter.getFilter () != null)
            sampleZone.setFilter (envelopesAndFilter.getFilter ());
        setModulator (sampleZone.getAmplitudeEnvelopeModulator (), globalEnvelopesAndFilter != null ? globalEnvelopesAndFilter.getAmpEnvelopeModulator () : null, envelopesAndFilter.getAmpEnvelopeModulator ());
        setModulator (sampleZone.getPitchEnvelopeModulator (), globalEnvelopesAndFilter != null ? globalEnvelopesAndFilter.getPitchEnvelopeModulator () : null, envelopesAndFilter.getPitchEnvelopeModulator ());

        readJsonLfo (synthSectionNode, sampleZone, wheelShare);

        return Optional.of (sampleZone);
    }


    /**
     * Read the LFO settings of the synthesizer section of an instrument and apply them to a sample
     * zone. Only the first of the 2 LFO data blocks is used, the second one is not used by the key-
     * group.
     *
     * @param synthSectionNode The synthesizer section node of the instrument
     * @param zone The sample zone to which to apply the LFO
     * @param wheelShare The share of the LFO amounts which is controlled by the modulation wheel
     */
    private static void readJsonLfo (final JsonNode synthSectionNode, final ISampleZone zone, final double wheelShare)
    {
        if (synthSectionNode == null)
            return;
        final JsonNode lfoNode = synthSectionNode.path ("lfoData").path (VALUE0);
        if (lfoNode.isMissingNode ())
            return;

        final double pitchAmount = lfoNode.path ("lfoPitch").asDouble (0);
        final double volumeAmount = lfoNode.path ("lfoAmpLevel").asDouble (0);
        // value0 is the amount for filter 1, value1 for filter 2
        final double cutoffAmount = lfoNode.path ("lfoFilterCutOff").path (VALUE0).asDouble (0);
        if (pitchAmount <= 0 && volumeAmount <= 0 && cutoffAmount <= 0)
            return;

        // Tempo synchronized rates (lfoSync) are not supported since the values are unknown
        final ILfo lfo = MPCLfo.createLfo (MPCLfo.toWaveform (lfoNode.path ("lfoWaveformType").asInt (0)), lfoNode.path ("lfoRate").asDouble (0.5), lfoNode.path ("lfoReset").asBoolean (true));

        MPCLfo.setLfoModulator (zone.getAmplitudeLfoModulator (), lfo, volumeAmount, MPCLfo.VOLUME_SCALE, wheelShare);
        MPCLfo.setLfoModulator (zone.getPitchLfoModulator (), lfo, pitchAmount, MPCLfo.PITCH_SCALE, wheelShare);
        final Optional<IFilter> filter = zone.getFilter ();
        if (filter.isPresent ())
            MPCLfo.setLfoModulator (filter.get ().getCutoffLfoModulator (), lfo, cutoffAmount, MPCLfo.CUTOFF_SCALE, wheelShare);
    }


    private static void setModulator (final IEnvelopeModulator destinationEnvelopeModulator, final IEnvelopeModulator sourceGlobalEnvelopeModulator, final IEnvelopeModulator sourceEnvelopeModulator)
    {
        if (sourceGlobalEnvelopeModulator != null)
        {
            destinationEnvelopeModulator.setDepth (sourceGlobalEnvelopeModulator.getDepth ());
            destinationEnvelopeModulator.setSource (sourceGlobalEnvelopeModulator.getSource ());
        }
        else if (sourceEnvelopeModulator != null)
        {
            destinationEnvelopeModulator.setDepth (sourceEnvelopeModulator.getDepth ());
            destinationEnvelopeModulator.setSource (sourceEnvelopeModulator.getSource ());
        }
    }


    /**
     * Get and parse the JSON content of an information message
     *
     * @param content The JSON code
     * @return The root node of the JSON structure
     * @throws IOException Could not parse the JSON code
     */
    private JsonNode getContent (final String content) throws IOException
    {
        try
        {
            return this.mapper.readValue (content, JsonNode.class);
        }
        catch (final JsonProcessingException ex)
        {
            throw new IOException ("Could not parse JSON information.", ex);
        }
    }


    /**
     * A parsed MPC 3 JSON file.
     *
     * @param root The root node of the JSON structure
     * @param jsonFormat The JSON format
     */
    private record JsonDocument (JsonNode root, JSONFormat jsonFormat)
    {
        // Intentionally empty
    }


    private static class SampleInfo
    {
        int    rootNote = -1;
        double tuning;
    }


    private enum JSONFormat
    {
        PROJECT("Project"),
        TRACK("Track"),
        PROGRAM("Program");


        private final String name;


        JSONFormat (final String name)
        {
            this.name = name;
        }


        /**
         * Get the name of the format.
         *
         * @return The name
         */
        public String getName ()
        {
            return this.name;
        }
    }
}
