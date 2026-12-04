// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.tx16wx;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

import javax.xml.XMLConstants;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.creator.SampleFileFormat;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.tools.XMLUtils;


/**
 * Creator for TX16Wx multi-sample files. The txprog, .txbank and txperf files have description
 * files encoded in XML. The related samples are in a separate folder.
 *
 * @author Jürgen Moßgraber
 */
public class TX16WxCreator extends AbstractWavCreator<WavChunkSettingsUI>
{
    private static final String                  XSI_SCHEMA_LOCATION   = "xsi:schemaLocation";
    private static final String                  XMLNS_XSI             = "xmlns:xsi";
    private static final String                  XMLNS_TX              = "xmlns:tx";

    private static final String                  CREATED_BY_VERSION    = "30601";
    private static final String                  FILTER_1_FREQ         = "Filter 1 Freq";
    private static final String                  TAG_PITCH             = "Pitch";
    private static final double                  DEFAULT_LFO_RATE      = 5.0;
    private static final String                  IDS_NOTIFY_STORING    = "IDS_NOTIFY_STORING";

    private static final String                  ICON_CLARINET         = "clarinet";
    private static final String                  ICON_ELECTRONIC_MUSIC = "electronic-music";
    private static final String                  ICON_FLUTE            = "flute";
    private static final String                  ICON_GUITAR           = "guitar";
    private static final String                  ICON_MICROPHONE       = "microphone";
    private static final String                  ICON_TRUMPET          = "trumpet";
    private static final String                  ICON_VIOLIN           = "violin";
    private static final String                  ICON_BALALAIKA        = "balalaika";
    private static final String                  ICON_PIANO            = "piano";
    private static final String                  ICON_MARACAS          = "maracas";
    private static final String                  ICON_ACCORDION        = "accordion";
    private static final String                  ICON_DRUM_SET         = "drum-set";
    private static final String                  ICON_CYMBALS          = "cymbals";
    private static final String                  ICON_BASS_DRUM        = "bass-drum";
    private static final String                  ICON_XYLOPHONE        = "xylophone";

    private static final Map<String, String>     CATEGORY_ICONS        = new HashMap<> ();
    private static final Map<LoopType, String>   LOOP_MODES            = new EnumMap<> (LoopType.class);
    private static final Map<FilterType, String> FILTER_TYPES          = new EnumMap<> (FilterType.class);
    private static final Map<Integer, String>    FILTER_SLOPES         = new HashMap<> ();
    static
    {
        CATEGORY_ICONS.put ("brass", ICON_TRUMPET);
        CATEGORY_ICONS.put ("bugle", "bugle");
        CATEGORY_ICONS.put ("cornet", "cornet");
        CATEGORY_ICONS.put ("horn", "french-horn");
        CATEGORY_ICONS.put ("trombone", "trombone");
        CATEGORY_ICONS.put (ICON_TRUMPET, ICON_TRUMPET);
        CATEGORY_ICONS.put ("tuba", "tuba");

        CATEGORY_ICONS.put ("chromatic percussion", ICON_XYLOPHONE);
        CATEGORY_ICONS.put ("marimba", ICON_XYLOPHONE);
        CATEGORY_ICONS.put (ICON_XYLOPHONE, ICON_XYLOPHONE);
        CATEGORY_ICONS.put ("vibraphone", ICON_XYLOPHONE);
        CATEGORY_ICONS.put ("glockenspiel", ICON_XYLOPHONE);
        CATEGORY_ICONS.put ("celesta", ICON_XYLOPHONE);
        CATEGORY_ICONS.put ("mallet", ICON_XYLOPHONE);
        CATEGORY_ICONS.put ("kalimba", ICON_XYLOPHONE);

        CATEGORY_ICONS.put ("kick", ICON_BASS_DRUM);
        CATEGORY_ICONS.put (ICON_BASS_DRUM, ICON_BASS_DRUM);
        CATEGORY_ICONS.put ("bassdrum", ICON_BASS_DRUM);
        CATEGORY_ICONS.put ("BD", ICON_BASS_DRUM);
        CATEGORY_ICONS.put ("cymbal", ICON_CYMBALS);
        CATEGORY_ICONS.put ("gong", ICON_CYMBALS);
        CATEGORY_ICONS.put ("ride", ICON_CYMBALS);
        CATEGORY_ICONS.put ("hi-hat", ICON_CYMBALS);
        CATEGORY_ICONS.put ("hihat", ICON_CYMBALS);
        CATEGORY_ICONS.put ("hh", ICON_CYMBALS);
        CATEGORY_ICONS.put ("hats", ICON_CYMBALS);

        CATEGORY_ICONS.put ("drum-Set", ICON_DRUM_SET);
        CATEGORY_ICONS.put ("drumset", ICON_DRUM_SET);
        CATEGORY_ICONS.put ("kit", ICON_DRUM_SET);
        CATEGORY_ICONS.put ("808", ICON_DRUM_SET);
        CATEGORY_ICONS.put ("909", ICON_DRUM_SET);
        CATEGORY_ICONS.put ("acoustic drum", ICON_DRUM_SET);
        CATEGORY_ICONS.put ("snare", "side-drum");
        CATEGORY_ICONS.put ("tom", "side-drum");
        CATEGORY_ICONS.put ("timpani", "timpani");

        CATEGORY_ICONS.put (ICON_GUITAR, ICON_GUITAR);
        CATEGORY_ICONS.put ("rajao", ICON_GUITAR);
        CATEGORY_ICONS.put ("banjo", ICON_GUITAR);

        CATEGORY_ICONS.put ("organ", ICON_ACCORDION);
        CATEGORY_ICONS.put ("tonewheel", ICON_ACCORDION);
        CATEGORY_ICONS.put (ICON_ACCORDION, ICON_ACCORDION);
        CATEGORY_ICONS.put ("hammond", ICON_ACCORDION);
        CATEGORY_ICONS.put ("farfisa", ICON_ACCORDION);
        CATEGORY_ICONS.put ("gospel", ICON_ACCORDION);
        CATEGORY_ICONS.put ("b3", ICON_ACCORDION);
        CATEGORY_ICONS.put ("c3", ICON_ACCORDION);

        CATEGORY_ICONS.put ("percussion", ICON_MARACAS);
        CATEGORY_ICONS.put ("tambourine", ICON_MARACAS);
        CATEGORY_ICONS.put ("woodblock", ICON_MARACAS);
        CATEGORY_ICONS.put ("triangle", ICON_MARACAS);
        CATEGORY_ICONS.put ("cowbell", ICON_MARACAS);
        CATEGORY_ICONS.put ("timbale", ICON_MARACAS);
        CATEGORY_ICONS.put (ICON_MARACAS, ICON_MARACAS);
        CATEGORY_ICONS.put ("djembe", ICON_MARACAS);
        CATEGORY_ICONS.put ("shaker", ICON_MARACAS);
        CATEGORY_ICONS.put ("agogo", ICON_MARACAS);
        CATEGORY_ICONS.put ("bongo", ICON_MARACAS);
        CATEGORY_ICONS.put ("chimes", ICON_MARACAS);
        CATEGORY_ICONS.put ("conga", ICON_MARACAS);
        CATEGORY_ICONS.put ("cuica", ICON_MARACAS);
        CATEGORY_ICONS.put ("tabla", ICON_MARACAS);

        CATEGORY_ICONS.put (ICON_PIANO, ICON_PIANO);
        CATEGORY_ICONS.put ("grand", ICON_PIANO);
        CATEGORY_ICONS.put ("electric piano", ICON_PIANO);
        CATEGORY_ICONS.put ("e-piano", ICON_PIANO);
        CATEGORY_ICONS.put ("upright", ICON_PIANO);
        CATEGORY_ICONS.put ("digital Piano", ICON_PIANO);
        CATEGORY_ICONS.put ("klavier", ICON_PIANO);
        CATEGORY_ICONS.put ("clav", ICON_PIANO);
        CATEGORY_ICONS.put ("suitcase", ICON_PIANO);
        CATEGORY_ICONS.put ("whirly", ICON_PIANO);
        CATEGORY_ICONS.put ("wurlitz", ICON_PIANO);
        CATEGORY_ICONS.put ("mark I", ICON_PIANO);
        CATEGORY_ICONS.put ("rhodes", ICON_PIANO);
        CATEGORY_ICONS.put ("ep", ICON_PIANO);

        CATEGORY_ICONS.put ("church", "pipe-organ");

        CATEGORY_ICONS.put ("pluck", ICON_BALALAIKA);
        CATEGORY_ICONS.put (ICON_BALALAIKA, ICON_BALALAIKA);
        CATEGORY_ICONS.put ("Dulcimer", ICON_BALALAIKA);
        CATEGORY_ICONS.put ("Mandolin", ICON_BALALAIKA);
        CATEGORY_ICONS.put ("Sitar", ICON_BALALAIKA);
        CATEGORY_ICONS.put ("Koto", ICON_BALALAIKA);
        CATEGORY_ICONS.put ("Oud", ICON_BALALAIKA);
        CATEGORY_ICONS.put ("harp", "harp");
        CATEGORY_ICONS.put ("lyre", "lyre");

        CATEGORY_ICONS.put ("strings", ICON_VIOLIN);
        CATEGORY_ICONS.put ("string", ICON_VIOLIN);
        CATEGORY_ICONS.put ("viola", ICON_VIOLIN);
        CATEGORY_ICONS.put (ICON_VIOLIN, ICON_VIOLIN);
        CATEGORY_ICONS.put ("cello", ICON_VIOLIN);
        CATEGORY_ICONS.put ("double Bass", ICON_VIOLIN);
        CATEGORY_ICONS.put ("pizzicato", ICON_VIOLIN);
        CATEGORY_ICONS.put ("arco", ICON_VIOLIN);
        CATEGORY_ICONS.put ("str.", ICON_VIOLIN);
        CATEGORY_ICONS.put ("fiddle", ICON_VIOLIN);
        CATEGORY_ICONS.put ("bowed", ICON_VIOLIN);
        CATEGORY_ICONS.put ("score", ICON_VIOLIN);

        CATEGORY_ICONS.put ("synth", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put (ICON_ELECTRONIC_MUSIC, ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("sequence", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("sweep", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("swell", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("mini", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("moog", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("syn", ICON_ELECTRONIC_MUSIC);
        CATEGORY_ICONS.put ("dj", ICON_ELECTRONIC_MUSIC);

        CATEGORY_ICONS.put ("vocal", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("choir", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("vox", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("voice", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("vocode", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("choral", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("gregorian", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("ahh", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("whisper", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("shout", ICON_MICROPHONE);
        CATEGORY_ICONS.put ("sing", ICON_MICROPHONE);
        CATEGORY_ICONS.put (ICON_MICROPHONE, ICON_MICROPHONE);

        CATEGORY_ICONS.put (ICON_CLARINET, ICON_CLARINET);
        CATEGORY_ICONS.put ("klarinette", ICON_CLARINET);
        CATEGORY_ICONS.put ("oboe", ICON_CLARINET);
        CATEGORY_ICONS.put ("bassoon", ICON_CLARINET);
        CATEGORY_ICONS.put ("Musette", ICON_CLARINET);
        CATEGORY_ICONS.put ("Woodwind", ICON_CLARINET);
        CATEGORY_ICONS.put (ICON_FLUTE, ICON_FLUTE);
        CATEGORY_ICONS.put ("didgeridoo", ICON_FLUTE);
        CATEGORY_ICONS.put ("Whistle", ICON_FLUTE);
        CATEGORY_ICONS.put ("Recorder", ICON_FLUTE);
        CATEGORY_ICONS.put ("bag pipe", ICON_FLUTE);
        CATEGORY_ICONS.put ("bagpipe", ICON_FLUTE);
        CATEGORY_ICONS.put ("harmonica", "harmonica");
        CATEGORY_ICONS.put ("piccolo", "piccolo");
        CATEGORY_ICONS.put ("sax", "saxophone");

        LOOP_MODES.put (LoopType.FORWARDS, "Forward");
        LOOP_MODES.put (LoopType.BACKWARDS, "Backward");
        LOOP_MODES.put (LoopType.ALTERNATING, "Bidirectional");

        FILTER_TYPES.put (FilterType.LOW_PASS, "LowPass");
        FILTER_TYPES.put (FilterType.HIGH_PASS, "HighPass");
        FILTER_TYPES.put (FilterType.BAND_PASS, "BandPass");
        FILTER_TYPES.put (FilterType.BAND_REJECTION, "Notch");

        FILTER_SLOPES.put (Integer.valueOf (4), "24dB");
        FILTER_SLOPES.put (Integer.valueOf (2), "12dB");
        FILTER_SLOPES.put (Integer.valueOf (1), "6dB");
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public TX16WxCreator (final INotifier notifier)
    {
        super ("CWITEC TX16Wx", "TX16Wx", notifier, new WavChunkSettingsUI ("TX16Wx", false, false, false, false, SampleFileFormat.WAV, SampleFileFormat.AIFF, SampleFileFormat.FLAC));
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsKeySwitches ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.createPreset (destinationFolder, new DefaultInstrumentSource (multisampleSource, -1));
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        if (multisampleSources.isEmpty ())
            return;

        final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
        performanceSource.setName (SafeFileNames.create (libraryName));
        for (final IMultisampleSource multisampleSource: multisampleSources)
            performanceSource.addInstrument (new DefaultInstrumentSource (multisampleSource, IInstrumentSource.MIDI_CHANNEL_OMNI));

        final PerformanceCreationResults performanceWithResults = this.createPerformanceWithResults (destinationFolder, performanceSource);
        if (performanceWithResults.performanceFile != null)
        {
            final File multiFile = this.createUniqueFilename (destinationFolder, performanceSource.getName (), "txbank");
            final Optional<String> xmlCode = this.createBankDocument (performanceWithResults.performanceFile.getName (), performanceWithResults.acceptedInstrumentSources, performanceWithResults.programFiles);
            if (xmlCode.isEmpty ())
                return;

            this.notifier.log (IDS_NOTIFY_STORING, multiFile.getAbsolutePath ());

            try (final FileWriter writer = new FileWriter (multiFile, StandardCharsets.UTF_8))
            {
                writer.write (xmlCode.get ());
            }
        }

        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        final List<IInstrumentSource> instruments = performanceSource.getInstruments ();
        if (instruments.isEmpty ())
            return;

        this.createPerformanceWithResults (destinationFolder, performanceSource);

        this.progress.notifyDone ();
    }


    private PerformanceCreationResults createPerformanceWithResults (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        final String libraryName = SafeFileNames.create (performanceSource.getName ());
        final File multiFile = this.createUniqueFilename (destinationFolder, libraryName, "txperf");
        this.notifier.log (IDS_NOTIFY_STORING, multiFile.getAbsolutePath ());

        final List<File> programFiles = new ArrayList<> ();
        final List<IInstrumentSource> acceptedInstrumentSources = new ArrayList<> ();
        for (final IInstrumentSource instrumentSource: performanceSource.getInstruments ())
        {
            final Optional<File> preset = this.createPreset (destinationFolder, instrumentSource);
            if (preset.isPresent ())
            {
                programFiles.add (preset.get ());
                acceptedInstrumentSources.add (instrumentSource);
            }
        }

        final Optional<String> xmlCode = this.createPerformanceDocument (performanceSource, acceptedInstrumentSources, programFiles);
        if (xmlCode.isEmpty ())
            return new PerformanceCreationResults (Collections.emptyList (), Collections.emptyList (), null);

        this.notifier.log (IDS_NOTIFY_STORING, multiFile.getAbsolutePath ());
        try (final FileWriter writer = new FileWriter (multiFile, StandardCharsets.UTF_8))
        {
            writer.write (xmlCode.get ());
        }

        return new PerformanceCreationResults (programFiles, acceptedInstrumentSources, multiFile);
    }


    record PerformanceCreationResults (List<File> programFiles, List<IInstrumentSource> acceptedInstrumentSources, File performanceFile)
    {
    }


    private Optional<File> createPreset (final File destinationFolder, final IInstrumentSource instrumentSource) throws IOException
    {
        final IMultisampleSource multisampleSource = instrumentSource.getMultisampleSource ();
        final String multisampleName = SafeFileNames.create (multisampleSource.getName ());
        final String relativeFolderName = multisampleName + FOLDER_POSTFIX;

        final Optional<String> metadata = this.createPresetDocument (relativeFolderName, instrumentSource);
        if (metadata.isEmpty ())
            return Optional.empty ();

        final File multiFile = this.createUniqueFilename (destinationFolder, multisampleName, "txprog");
        this.notifier.log (IDS_NOTIFY_STORING, multiFile.getAbsolutePath ());

        this.storePreset (relativeFolderName, destinationFolder, multisampleSource, multiFile, metadata.get ());

        this.progress.notifyDone ();

        return Optional.of (multiFile);
    }


    /**
     * Create a TX16Wx sampler file.
     *
     * @param relativeFolderName A relative path for the samples
     * @param destinationFolder Where to store the preset file
     * @param multisampleSource The multi-sample to store in the library
     * @param multiFile Where to write the file to
     * @param metadata The metadata description file
     * @throws IOException Could not store the file
     */
    private void storePreset (final String relativeFolderName, final File destinationFolder, final IMultisampleSource multisampleSource, final File multiFile, final String metadata) throws IOException
    {
        try (final FileWriter writer = new FileWriter (multiFile, StandardCharsets.UTF_8))
        {
            writer.write (metadata);
        }

        // Store all samples
        final File sampleFolder = new File (destinationFolder, relativeFolderName);
        safeCreateDirectory (sampleFolder);
        this.writeSamples (sampleFolder, multisampleSource);
    }


    /**
     * Create the text of the TX bank description file.
     *
     * @param performanceFileName The name of the performance file
     * @param instrumentSources The multi-samples to add to the bank
     * @param programFiles The already created TX16w program files
     * @return The XML structure
     */
    private Optional<String> createBankDocument (final String performanceFileName, final List<IInstrumentSource> instrumentSources, final List<File> programFiles)
    {
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return Optional.empty ();
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);

        final Element bankElement = document.createElement (TX16WxTag.BANK);
        document.appendChild (bankElement);
        bankElement.setAttribute (TX16WxTag.PROGRAM_CREATED_BY, CREATED_BY_VERSION);
        bankElement.setAttribute (TX16WxTag.PROGRAM_QUALITY, "Default");
        bankElement.setAttribute (XSI_SCHEMA_LOCATION, "http://www.tx16wx.com/3.0/ bank");
        bankElement.setAttribute (XMLNS_TX, "http://www.tx16wx.com/3.0/bank");
        bankElement.setAttribute (XMLNS_XSI, XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI);

        for (final IInstrumentSource element: instrumentSources)
        {
            final IMultisampleSource multisampleSource = element.getMultisampleSource ();
            final String multisampleName = SafeFileNames.create (multisampleSource.getName ());
            final String relativeFolderName = multisampleName + FOLDER_POSTFIX;
            for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
                for (final ISampleZone zone: group.getSampleZones ())
                {
                    final Element waveElement = XMLUtils.addElement (document, bankElement, TX16WxTag.SAMPLE);
                    waveElement.setAttribute (TX16WxTag.PATH, AbstractCreator.formatFileName (relativeFolderName, zone.getName () + this.getSampleFileEnding ()));
                }
        }
        for (int i = 0; i < instrumentSources.size (); i++)
        {
            final File programFile = programFiles.get (i);
            final Element programElement = XMLUtils.addElement (document, bankElement, TX16WxTag.PROGRAM);
            programElement.setAttribute (TX16WxTag.PATH, programFile.getName ());
        }

        final Element performanceElement = XMLUtils.addElement (document, bankElement, TX16WxTag.PERFORMANCE);
        performanceElement.setAttribute (TX16WxTag.PATH, performanceFileName);
        performanceElement.setAttribute ("tx:active", "true");

        return this.createXMLString (document);
    }


    /**
     * Create the text of the TX program description file.
     *
     * @param folderName The name to use for the sample folder
     * @param instrumentSource The instrument source
     * @return The XML structure
     */
    private Optional<String> createPresetDocument (final String folderName, final IInstrumentSource instrumentSource)
    {
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return Optional.empty ();
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);

        final IMultisampleSource multisampleSource = instrumentSource.getMultisampleSource ();

        final Element programElement = document.createElement (TX16WxTag.PROGRAM);
        document.appendChild (programElement);
        programElement.setAttribute (TX16WxTag.PROGRAM_CREATED_BY, CREATED_BY_VERSION);
        programElement.setAttribute (TX16WxTag.PROGRAM_QUALITY, "Default");

        // No metadata at all, except program name and icon
        programElement.setAttribute (TX16WxTag.NAME, multisampleSource.getName ());
        final String category = multisampleSource.getMetadata ().getCategory ();
        if (category != null)
        {
            final String icon = CATEGORY_ICONS.get (category.toLowerCase ());
            if (icon != null)
                programElement.setAttribute (TX16WxTag.PROGRAM_ICON, "#" + icon);
        }

        programElement.setAttribute (XSI_SCHEMA_LOCATION, "http://www.tx16wx.com/3.0/ program");
        programElement.setAttribute (XMLNS_TX, "http://www.tx16wx.com/3.0/program");
        programElement.setAttribute (XMLNS_XSI, XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI);

        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (true);
        final TreeSet<Integer> keySwitches = multisampleSource.getKeySwitches ();
        final int defaultKeySwitch = multisampleSource.findDefaultKeySwitch ();
        final List<Element> groupElements = new ArrayList<> ();
        final List<Element> soundshapeElements = new ArrayList<> ();
        // The wave IDs must be unique across the whole program and not only within one group
        int waveID = 0;
        for (final IGroup group: groups)
        {
            final Element groupElement = document.createElement (TX16WxTag.GROUP);
            groupElements.add (groupElement);
            final Element soundshapeElement = document.createElement (TX16WxTag.SOUND_SHAPE);
            soundshapeElements.add (soundshapeElement);
            soundshapeElement.setAttribute (TX16WxTag.NAME, "");

            // Link sound-shape to group
            final String uuid = UUID.randomUUID ().toString ();
            groupElement.setAttribute (TX16WxTag.SOUND_SHAPE, uuid);
            soundshapeElement.setAttribute (TX16WxTag.SOUND_SHAPE_ID, uuid);

            groupElement.setAttribute (TX16WxTag.NAME, group.getName ());

            final List<ISampleZone> zones = group.getSampleZones ();

            // The play mode is a group attribute, therefore a one-shot can only be applied if all
            // zones of the group are one-shots. A release trigger takes precedence since it is
            // stored in the same attribute
            if (group.getTrigger () == TriggerType.RELEASE)
                groupElement.setAttribute (TX16WxTag.GROUP_PLAYMODE, "Release");
            else if (!zones.isEmpty () && zones.stream ().allMatch (ISampleZone::isOneShot))
                groupElement.setAttribute (TX16WxTag.GROUP_PLAYMODE, "Oneshot");
            groupElement.setAttribute (TX16WxTag.OUTPUT, "--");

            for (final ISampleZone zone: zones)
            {
                createSample (document, folderName, programElement, groupElement, zone, waveID, this.getSampleFileEnding ());
                waveID++;
            }

            addGroupModulationAttributes (document, soundshapeElement, zones);

            final int keySwitch = group.getKeySwitch ();
            if (keySwitch >= 0)
                addKeySwitcher (document, groupElement, keySwitch, keySwitches, defaultKeySwitch);
        }

        final Element globalBoundsElement = XMLUtils.addElement (document, programElement, TX16WxTag.BOUNDS);
        XMLUtils.setIntegerAttribute (globalBoundsElement, TX16WxTag.LO_NOTE, instrumentSource.getClipKeyLow ());
        XMLUtils.setIntegerAttribute (globalBoundsElement, TX16WxTag.HI_NOTE, instrumentSource.getClipKeyHigh ());
        XMLUtils.setIntegerAttribute (globalBoundsElement, TX16WxTag.LO_VEL, 0);
        XMLUtils.setIntegerAttribute (globalBoundsElement, TX16WxTag.HI_VEL, 127);

        for (final Element soundshapeElement: soundshapeElements)
            programElement.appendChild (soundshapeElement);
        for (final Element groupElement: groupElements)
            programElement.appendChild (groupElement);

        return this.createXMLString (document);
    }


    /**
     * Add a switcher to a group which plays the group if the given key-switch was the last key
     * pressed in the key-switch range (a latched key-switch). The key-switch range covers all
     * key-switches. Group switching requires TX16Wx Professional.
     *
     * @param document The XML document
     * @param groupElement The XML group element to which to add the switcher
     * @param keySwitch The MIDI note of the key-switch of the group
     * @param keySwitches All key-switches of the multi-sample
     * @param defaultKeySwitch The key-switch which is active before any key-switch was pressed
     */
    private static void addKeySwitcher (final Document document, final Element groupElement, final int keySwitch, final TreeSet<Integer> keySwitches, final int defaultKeySwitch)
    {
        final Element switcherElement = XMLUtils.addElement (document, groupElement, TX16WxTag.SWITCHER);
        XMLUtils.setIntegerAttribute (switcherElement, TX16WxTag.SWITCHER_KEY_LO, keySwitches.first ().intValue ());
        XMLUtils.setIntegerAttribute (switcherElement, TX16WxTag.SWITCHER_KEY_HI, keySwitches.last ().intValue ());
        // Set both the single key and the range of 'last' keys since it is not documented which
        // one is used by TX16Wx
        XMLUtils.setIntegerAttribute (switcherElement, TX16WxTag.SWITCHER_KEY_LAST, keySwitch);
        XMLUtils.setIntegerAttribute (switcherElement, TX16WxTag.SWITCHER_KEY_LO_LAST, keySwitch);
        XMLUtils.setIntegerAttribute (switcherElement, TX16WxTag.SWITCHER_KEY_HI_LAST, keySwitch);
        XMLUtils.setIntegerAttribute (switcherElement, TX16WxTag.SWITCHER_KEY_DEFAULT, defaultKeySwitch);
    }


    /**
     * Create the text of the TX performance description file.
     *
     * @param performanceSource The performance source
     * @param acceptedInstrumentSources Instrument sources which were successfully stored as
     *            programs
     * @param programFiles The files of the programs
     * @return The XML structure
     */
    private Optional<String> createPerformanceDocument (final IPerformanceSource performanceSource, final List<IInstrumentSource> acceptedInstrumentSources, final List<File> programFiles)
    {
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return Optional.empty ();
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);

        final Element performanceElement = document.createElement (TX16WxTag.PERFORMANCE);
        document.appendChild (performanceElement);
        performanceElement.setAttribute (TX16WxTag.PROGRAM_CREATED_BY, CREATED_BY_VERSION);
        performanceElement.setAttribute (TX16WxTag.NAME, performanceSource.getName ());
        performanceElement.setAttribute (XSI_SCHEMA_LOCATION, "http://www.tx16wx.com/3.0/ performance");
        performanceElement.setAttribute (XMLNS_TX, "http://www.tx16wx.com/3.0/performance");
        performanceElement.setAttribute (XMLNS_XSI, XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI);

        final boolean hasSoloedInstrument = acceptedInstrumentSources.stream ().anyMatch (IInstrumentSource::isSolo);
        for (int i = 0; i < programFiles.size (); i++)
        {
            final Element slotElement = XMLUtils.addElement (document, performanceElement, TX16WxTag.SLOT);
            slotElement.setAttribute (TX16WxTag.NAME, "Ch" + (i + 1));
            slotElement.setAttribute (TX16WxTag.PROGRAM, programFiles.get (i).getName ());
            final IInstrumentSource instrumentSource = acceptedInstrumentSources.get (i);
            int midiChannel = instrumentSource.getMidiChannel ();
            // No real meaningful mapping for Off-state, set it to channel 16
            if (midiChannel == IInstrumentSource.MIDI_CHANNEL_OFF)
                midiChannel = 15;
            slotElement.setAttribute (TX16WxTag.MIDI_CHANNEL, midiChannel == IInstrumentSource.MIDI_CHANNEL_OMNI ? "Omni" : Integer.toString (midiChannel + 1));
            slotElement.setAttribute (TX16WxTag.OUTPUT, "Out 1");

            // If a slot is soloed, TX16Wx marks all other slots which are not muted with 'by-solo'
            if (instrumentSource.isMute ())
                slotElement.setAttribute (TX16WxTag.SLOT_MUTE, "true");
            else if (hasSoloedInstrument && !instrumentSource.isSolo ())
                slotElement.setAttribute (TX16WxTag.SLOT_MUTE, "by-solo");
            if (instrumentSource.isSolo ())
                slotElement.setAttribute (TX16WxTag.SLOT_SOLO, "true");

            final Element volumeElement = XMLUtils.addElement (document, slotElement, TX16WxTag.SLOT_VOLUME);
            volumeElement.setAttribute (TX16WxTag.VALUE, String.format (Locale.US, "%.2f dB", Double.valueOf (instrumentSource.getGain ())));
            final Element panElement = XMLUtils.addElement (document, slotElement, TX16WxTag.SLOT_PANNING);
            panElement.setAttribute (TX16WxTag.VALUE, Math.round (instrumentSource.getPanning () * 100) + "%");
            final Element transposeElement = XMLUtils.addElement (document, slotElement, TX16WxTag.SLOT_TRANSPOSE);
            XMLUtils.setIntegerAttribute (transposeElement, TX16WxTag.VALUE, instrumentSource.getTranspose ());
            final Element detuneElement = XMLUtils.addElement (document, slotElement, TX16WxTag.SLOT_DETUNE);
            XMLUtils.setIntegerAttribute (detuneElement, TX16WxTag.VALUE, instrumentSource.getTuning ());
        }

        return this.createXMLString (document);
    }


    /**
     * Creates the metadata for one sample.
     *
     * @param document The XML document
     * @param folderName The name to use for the sample folder
     * @param programElement The program element
     * @param groupElement The element where to add the sample information
     * @param zone Where to get the sample info from
     * @param zoneIndex The index of the zone
     * @param fileEnding The file ending of the sample files
     */
    private static void createSample (final Document document, final String folderName, final Element programElement, final Element groupElement, final ISampleZone zone, final int zoneIndex, final String fileEnding)
    {
        final int keyLow = zone.getKeyLow ();
        final int keyHigh = zone.getKeyHigh ();
        final int velocityLow = zone.getVelocityLow ();
        final int velocityHigh = zone.getVelocityHigh ();
        final int noteCrossfadeLow = zone.getNoteCrossfadeLow ();
        final int noteCrossfadeHigh = zone.getNoteCrossfadeHigh ();
        final int velocityCrossfadeLow = zone.getVelocityCrossfadeLow ();
        final int velocityCrossfadeHigh = zone.getVelocityCrossfadeHigh ();

        // The wave description
        final Element waveElement = XMLUtils.addElement (document, programElement, TX16WxTag.SAMPLE);
        waveElement.setAttribute (TX16WxTag.PATH, AbstractCreator.formatFileName (folderName, zone.getName () + fileEnding));
        XMLUtils.setIntegerAttribute (waveElement, TX16WxTag.SAMPLE_ID, zoneIndex);
        XMLUtils.setIntegerAttribute (waveElement, TX16WxTag.START, Math.max (0, zone.getStart ()));
        final int stop = zone.getStop ();
        if (stop >= 0)
            XMLUtils.setIntegerAttribute (waveElement, TX16WxTag.END, stop);
        XMLUtils.setIntegerAttribute (waveElement, TX16WxTag.ROOT, limitToDefault (zone.getKeyRoot (), keyLow));

        // The loop info of the wave description
        final Element loopElement = XMLUtils.addElement (document, waveElement, TX16WxTag.SAMPLE_LOOP);
        final List<ISampleLoop> loops = zone.getLoops ();
        if (loops.isEmpty ())
        {
            loopElement.setAttribute (TX16WxTag.LOOP_MODE, "None");
            loopElement.setAttribute (TX16WxTag.LOOP_START, "0");
            loopElement.setAttribute (TX16WxTag.LOOP_END, "0");
        }
        else
        {
            final ISampleLoop loop = loops.get (0);
            loopElement.setAttribute (TX16WxTag.LOOP_MODE, LOOP_MODES.get (loop.getType ()));
            loopElement.setAttribute (TX16WxTag.NAME, "1");
            XMLUtils.setIntegerAttribute (loopElement, TX16WxTag.LOOP_START, loop.getStart ());
            XMLUtils.setIntegerAttribute (loopElement, TX16WxTag.LOOP_END, loop.getEnd ());
            XMLUtils.setIntegerAttribute (loopElement, TX16WxTag.LOOP_CROSSFADE, loop.getCrossfadeInSamples ());
        }

        // The region containing all other info
        final Element regionElement = XMLUtils.addElement (document, groupElement, TX16WxTag.REGION);
        XMLUtils.setIntegerAttribute (regionElement, TX16WxTag.SAMPLE, zoneIndex);
        regionElement.setAttribute (TX16WxTag.ATTENUATION, String.format (Locale.US, "%.2f dB", Double.valueOf (zone.getGain ())));
        XMLUtils.setDoubleAttribute (regionElement, TX16WxTag.PANNING, zone.getPanning (), 2);
        regionElement.setAttribute (TX16WxTag.SAMPLE_LOOP, "0");
        XMLUtils.setBooleanAttribute (regionElement, TX16WxTag.REVERSE, zone.isReversed ());

        // No key tracking

        // -----------------------------------------------------------
        // Key & Velocity attributes

        final Element boundsElement = XMLUtils.addElement (document, regionElement, TX16WxTag.BOUNDS);
        final Element fadesElement = XMLUtils.addElement (document, regionElement, TX16WxTag.FADE_BOUNDS);

        XMLUtils.setIntegerAttribute (boundsElement, TX16WxTag.LO_NOTE, limitToDefault (keyLow, 0));
        XMLUtils.setIntegerAttribute (boundsElement, TX16WxTag.HI_NOTE, limitToDefault (keyHigh, 127));
        XMLUtils.setIntegerAttribute (boundsElement, TX16WxTag.LO_VEL, limitToDefault (velocityLow, 1));
        XMLUtils.setIntegerAttribute (boundsElement, TX16WxTag.HI_VEL, limitToDefault (velocityHigh, 127));

        if (noteCrossfadeLow > 0)
            XMLUtils.setIntegerAttribute (fadesElement, TX16WxTag.LO_NOTE, Math.max (0, keyLow - noteCrossfadeLow));
        if (noteCrossfadeHigh > 0)
            XMLUtils.setIntegerAttribute (fadesElement, TX16WxTag.HI_NOTE, Math.min (127, keyHigh + noteCrossfadeHigh));
        if (velocityCrossfadeLow > 0)
            XMLUtils.setIntegerAttribute (fadesElement, TX16WxTag.LO_VEL, Math.max (0, velocityLow - velocityCrossfadeLow));
        if (velocityCrossfadeHigh > 0)
            XMLUtils.setIntegerAttribute (fadesElement, TX16WxTag.HI_VEL, Math.min (127, velocityHigh + velocityCrossfadeHigh));

        final double tune = zone.getTuning ();
        if (tune != 0)
        {
            int transpose = (int) Math.round (tune);
            final double fine = tune - transpose;
            int fineCents = (int) Math.round (fine * 100.0);
            if (fineCents < -50)
            {
                transpose -= 1;
                fineCents = 100 + fineCents;
            }
            else if (fineCents > 50)
            {
                transpose += 1;
                fineCents = fineCents - 100;
            }

            final Element soundOffsetsElement = XMLUtils.addElement (document, regionElement, TX16WxTag.SOUND_OFFSETS);
            XMLUtils.setIntegerAttribute (soundOffsetsElement, TX16WxTag.TUNING_COARSE, transpose);
            XMLUtils.setIntegerAttribute (soundOffsetsElement, TX16WxTag.TUNING_FINE, fineCents);
        }
    }


    private static void addGroupModulationAttributes (final Document document, final Element soundshapeElement, final List<ISampleZone> zones)
    {
        final Element modulationElement = document.createElement (TX16WxTag.MODULATION);
        Element filterElement = null;

        final ISampleZone zone = zones.isEmpty () ? null : zones.get (0);
        if (zone != null)
        {
            // Add amplitude envelope
            final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
            final Element aegElement = XMLUtils.addElement (document, soundshapeElement, TX16WxTag.AMP_ENVELOPE);

            // The whole group can be delayed which is basically the same as the amplitude delay
            soundshapeElement.setAttribute (TX16WxTag.GROUP_DELAY, formatTime (amplitudeEnvelope.getDelayTime ()));

            // -----------------------------------------------------------
            // Amplitude

            final double sustain = amplitudeEnvelope.getSustainLevel ();
            final String sustainLevel = sustain < 0 ? "1" : Double.toString (Math.clamp (sustain, 0, 1));
            aegElement.setAttribute (TX16WxTag.AMP_ENV_ATTACK, formatTime (amplitudeEnvelope.getAttackTime ()));
            aegElement.setAttribute (TX16WxTag.AMP_ENV_LEVEL1, "0 dB");
            aegElement.setAttribute (TX16WxTag.AMP_ENV_DECAY1, formatTime (amplitudeEnvelope.getHoldTime ()));
            aegElement.setAttribute (TX16WxTag.AMP_ENV_LEVEL2, "0 dB");
            aegElement.setAttribute (TX16WxTag.AMP_ENV_DECAY2, formatTime (amplitudeEnvelope.getDecayTime ()));
            aegElement.setAttribute (TX16WxTag.AMP_ENV_SUSTAIN, sustainLevel);
            aegElement.setAttribute (TX16WxTag.AMP_ENV_RELEASE, formatTime (amplitudeEnvelope.getReleaseTime ()));
            XMLUtils.setDoubleAttribute (aegElement, TX16WxTag.AMP_ENV_ATTACK_SHAPE, amplitudeEnvelope.getAttackSlope (), 6);
            XMLUtils.setDoubleAttribute (aegElement, TX16WxTag.AMP_ENV_DECAY2_SHAPE, amplitudeEnvelope.getDecaySlope (), 6);
            XMLUtils.setDoubleAttribute (aegElement, TX16WxTag.AMP_ENV_RELEASE_SHAPE, amplitudeEnvelope.getReleaseSlope (), 6);

            final double ampVelocityDepth = zone.getAmplitudeVelocityModulator ().getDepth ();
            if (ampVelocityDepth != 0)
                XMLUtils.setDoubleAttribute (soundshapeElement, TX16WxTag.AMP_VELOCITY, ampVelocityDepth, 6);

            // Pitch-bend
            int pitchbend = Math.abs (zone.getBendUp ());
            pitchbend = pitchbend <= 0 ? 200 : pitchbend;
            addModulationEntry (document, modulationElement, "Pitchbend", TAG_PITCH, pitchbend + "Ct");

            // -----------------------------------------------------------
            // Filter

            final Optional<IFilter> optFilter = zone.getFilter ();
            if (optFilter.isPresent ())
            {
                final IFilter filter = optFilter.get ();
                filterElement = document.createElement (TX16WxTag.FILTER1);

                final String filterType = FILTER_TYPES.get (filter.getType ());
                if (filterType == null)
                    return;
                filterElement.setAttribute (TX16WxTag.FILTER_TYPE, filterType);
                filterElement.setAttribute (TX16WxTag.FILTER_CUTOFF, filter.getCutoff () + "Hz");
                filterElement.setAttribute (TX16WxTag.FILTER_RESONANCE, Math.round (filter.getResonance () * 100) + "%");

                final String slopeValue = FILTER_SLOPES.get (Integer.valueOf (filter.getPoles ()));
                if (slopeValue != null)
                    filterElement.setAttribute (TX16WxTag.FILTER_SLOPE, slopeValue);

                final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
                final double filterModDepth = cutoffModulator.getDepth ();
                if (filterModDepth != 0)
                {
                    final Element envElement = XMLUtils.addElement (document, soundshapeElement, TX16WxTag.ENVELOPE_1);
                    final IEnvelope filterEnvelope = cutoffModulator.getSource ();
                    // An envelope starts and ends at zero, and level 1 is the level which is
                    // reached
                    // at the end of the attack phase - the model has no explicit peak level,
                    // therefore fall back to the full level there
                    envElement.setAttribute (TX16WxTag.ENV_LEVEL0, formatLevel (filterEnvelope.getStartLevel (), 0));
                    envElement.setAttribute (TX16WxTag.ENV_TIME1, formatTime (filterEnvelope.getAttackTime ()));
                    envElement.setAttribute (TX16WxTag.ENV_LEVEL1, formatLevel (filterEnvelope.getHoldLevel (), 1.0));
                    envElement.setAttribute (TX16WxTag.ENV_TIME2, formatTime (filterEnvelope.getDecayTime ()));
                    envElement.setAttribute (TX16WxTag.ENV_LEVEL2, formatLevel (filterEnvelope.getSustainLevel (), 1.0));
                    envElement.setAttribute (TX16WxTag.ENV_TIME3, formatTime (filterEnvelope.getReleaseTime ()));
                    envElement.setAttribute (TX16WxTag.ENV_LEVEL3, formatLevel (filterEnvelope.getEndLevel (), 0));
                    XMLUtils.setDoubleAttribute (envElement, TX16WxTag.ENV_SHAPE1, filterEnvelope.getAttackSlope (), 6);
                    XMLUtils.setDoubleAttribute (envElement, TX16WxTag.ENV_SHAPE2, filterEnvelope.getDecaySlope (), 6);
                    XMLUtils.setDoubleAttribute (envElement, TX16WxTag.ENV_SHAPE3, filterEnvelope.getReleaseSlope (), 6);
                    addModulationEntry (document, modulationElement, "ENV1", FILTER_1_FREQ, (int) Math.round (filterModDepth * IEnvelope.MAX_ENVELOPE_DEPTH) + "Ct");
                }

                final double filterVelocityDepth = filter.getCutoffVelocityModulator ().getDepth ();
                if (filterVelocityDepth != 0)
                    addModulationEntry (document, modulationElement, "Vel", FILTER_1_FREQ, (int) Math.round (filterVelocityDepth * IEnvelope.MAX_ENVELOPE_DEPTH) + "Ct");
                final double cutoffKeyTracking = filter.getCutoffKeyTracking ();
                if (cutoffKeyTracking != 0)
                    addModulationEntry (document, modulationElement, "Key", FILTER_1_FREQ, (int) Math.round (cutoffKeyTracking * 24000) + "Ct");
            }

            // -----------------------------------------------------------
            // Pitch

            final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
            final double pitchModDepth = pitchModulator.getDepth ();
            if (pitchModDepth != 0)
            {
                final Element envElement = XMLUtils.addElement (document, soundshapeElement, TX16WxTag.ENVELOPE_2);
                final IEnvelope pitchEnvelope = pitchModulator.getSource ();
                envElement.setAttribute (TX16WxTag.ENV_LEVEL0, formatLevel (pitchEnvelope.getStartLevel (), 0));
                envElement.setAttribute (TX16WxTag.ENV_LEVEL1, formatLevel (pitchEnvelope.getSustainLevel (), 1.0));
                envElement.setAttribute (TX16WxTag.ENV_LEVEL2, formatLevel (pitchEnvelope.getSustainLevel (), 1.0));
                envElement.setAttribute (TX16WxTag.ENV_LEVEL3, formatLevel (pitchEnvelope.getEndLevel (), 0));

                envElement.setAttribute (TX16WxTag.ENV_TIME1, formatTime (pitchEnvelope.getDecayTime ()));
                envElement.setAttribute (TX16WxTag.ENV_TIME2, formatTime (0));
                envElement.setAttribute (TX16WxTag.ENV_TIME3, formatTime (pitchEnvelope.getReleaseTime ()));

                XMLUtils.setDoubleAttribute (envElement, TX16WxTag.ENV_SHAPE1, pitchEnvelope.getAttackSlope (), 6);
                XMLUtils.setDoubleAttribute (envElement, TX16WxTag.ENV_SHAPE2, pitchEnvelope.getDecaySlope (), 6);
                XMLUtils.setDoubleAttribute (envElement, TX16WxTag.ENV_SHAPE3, pitchEnvelope.getReleaseSlope (), 6);
                addModulationEntry (document, modulationElement, "ENV2", TAG_PITCH, (int) Math.round (pitchModDepth * IEnvelope.MAX_ENVELOPE_DEPTH) + "Ct");
            }

            // -----------------------------------------------------------
            // LFOs

            writeLfos (document, soundshapeElement, modulationElement, zone);
        }

        // Needs to be added here to fulfill the required order
        if (filterElement != null)
            soundshapeElement.appendChild (filterElement);
        soundshapeElement.appendChild (modulationElement);
    }


    /**
     * Write the LFO modulators of the pitch, the volume and the filter cutoff as modulation entries
     * from the two LFOs and add the LFO elements. Modulators with the same LFO settings share an
     * LFO; if more than two different LFOs are needed, the further modulators use LFO 1. The
     * modulation wheel is written as the via source of an entry, which scales the modulation
     * between the amount (wheel down) and the via amount (wheel up).
     *
     * @param document The XML document
     * @param soundshapeElement The sound shape element to which to add the LFO elements
     * @param modulationElement The modulation element to which to add the entries
     * @param zone The zone from which to take the LFO modulators
     */
    private static void writeLfos (final Document document, final Element soundshapeElement, final Element modulationElement, final ISampleZone zone)
    {
        final ILfo [] lfos = new ILfo [2];
        writeLfoEntry (document, modulationElement, lfos, zone.getPitchLfoModulator (), TAG_PITCH, false);
        writeLfoEntry (document, modulationElement, lfos, zone.getAmplitudeLfoModulator (), "Volume", true);
        final Optional<IFilter> filter = zone.getFilter ();
        if (filter.isPresent () && FILTER_TYPES.get (filter.get ().getType ()) != null)
            writeLfoEntry (document, modulationElement, lfos, filter.get ().getCutoffLfoModulator (), FILTER_1_FREQ, false);

        for (int i = 0; i < lfos.length; i++)
        {
            final ILfo lfo = lfos[i];
            if (lfo == null)
                continue;
            final Element lfoElement = XMLUtils.addElement (document, soundshapeElement, i == 0 ? TX16WxTag.LFO_1 : TX16WxTag.LFO_2);
            lfoElement.setAttribute (TX16WxTag.LFO_TYPE, getLfoType (lfo.getWaveform ()));
            lfoElement.setAttribute (TX16WxTag.LFO_RATE, String.format (Locale.US, "%.2f Hz", Double.valueOf (lfo.getRate () > 0 ? lfo.getRate () : DEFAULT_LFO_RATE)));
            lfoElement.setAttribute (TX16WxTag.LFO_FADE_IN, formatTime (lfo.getFadeIn ()));
            lfoElement.setAttribute (TX16WxTag.LFO_MODE, "Normal");
            lfoElement.setAttribute (TX16WxTag.LFO_SYNC, lfo.isKeySync () ? "Key" : "None");
            lfoElement.setAttribute (TX16WxTag.LFO_POSITION, Math.round (Math.clamp (lfo.getStartPhase (), 0.0, 1.0) * 100.0) + "%");
            lfoElement.setAttribute (TX16WxTag.LFO_AMPLITUDE, "100%");
        }
    }


    /**
     * Write the modulation entry of one LFO modulator if it is active.
     *
     * @param document The XML document
     * @param modulationElement The modulation element to which to add the entry
     * @param lfos The LFOs which are already used by other entries, index 0 is LFO 1
     * @param modulator The LFO modulator
     * @param destination The destination of the entry
     * @param isVolume True if the destination is the volume (amount in dB), otherwise the amount is
     *            in cents
     */
    private static void writeLfoEntry (final Document document, final Element modulationElement, final ILfo [] lfos, final ILfoModulator modulator, final String destination, final boolean isVolume)
    {
        if (!modulator.isActive ())
            return;

        final ILfo lfo = modulator.getSource ();
        final int index = getLfoIndex (lfos, lfo);
        if (lfos[index] == null)
            lfos[index] = lfo;

        // There is no falling saw-tooth, a rising one with an inverted depth is identical
        double scale = isVolume ? ILfoModulator.MAX_VOLUME_DEPTH : IEnvelope.MAX_ENVELOPE_DEPTH;
        if (lfos[index].getWaveform () == LfoWaveform.SAWTOOTH_DOWN)
            scale = -scale;

        final double depth = modulator.getDepth ();
        final Element entryElement = addModulationEntry (document, modulationElement, index == 0 ? "LFO1" : "LFO2", destination, formatAmount (depth * scale, isVolume));
        final double modWheelDepth = modulator.getDepthModWheelModulator ().getDepth ();
        if (modWheelDepth != 0)
        {
            entryElement.setAttribute (TX16WxTag.MODULATION_VIA, "Mod Wheel");
            entryElement.setAttribute (TX16WxTag.MODULATION_AMOUNT_VIA, formatAmount ((depth + modWheelDepth) * scale, isVolume));
        }
    }


    /**
     * Get the index of the LFO to use: an LFO with the same settings if one is already used,
     * otherwise a free one, otherwise LFO 1.
     *
     * @param lfos The LFOs which are already used, index 0 is LFO 1
     * @param lfo The LFO to place
     * @return The index of the LFO to use
     */
    private static int getLfoIndex (final ILfo [] lfos, final ILfo lfo)
    {
        for (int i = 0; i < lfos.length; i++)
            if (lfos[i] != null && lfos[i].getWaveform () == lfo.getWaveform () && Math.abs (lfos[i].getRate () - lfo.getRate ()) < 0.001 && lfos[i].isKeySync () == lfo.isKeySync ())
                return i;
        for (int i = 0; i < lfos.length; i++)
            if (lfos[i] == null)
                return i;
        return 0;
    }


    /**
     * Get the TX16Wx LFO type of a wave form. There is no random wave form, it is written as a
     * triangle.
     *
     * @param waveform The wave form
     * @return The LFO type
     */
    private static String getLfoType (final LfoWaveform waveform)
    {
        return switch (waveform)
        {
            case SINE -> "Sinus";
            case SQUARE -> "Square";
            case SAWTOOTH_UP, SAWTOOTH_DOWN -> "Sawtooth";
            default -> "Triangle";
        };
    }


    /**
     * Format a modulation amount.
     *
     * @param amount The amount in dB or cents
     * @param isVolume True if the amount is in dB, otherwise in cents
     * @return The formatted amount
     */
    private static String formatAmount (final double amount, final boolean isVolume)
    {
        if (isVolume)
            return String.format (Locale.US, "%.1f dB", Double.valueOf (amount));
        return Math.round (amount) + "Ct";
    }


    private static Element addModulationEntry (final Document document, final Element modulationElement, final String source, final String destination, final String amount)
    {
        final Element modulationEntryElement = XMLUtils.addElement (document, modulationElement, TX16WxTag.MODULATION_ENTRY);
        modulationEntryElement.setAttribute (TX16WxTag.MODULATION_SOURCE, source);
        modulationEntryElement.setAttribute (TX16WxTag.MODULATION_DESTINATION, destination);
        modulationEntryElement.setAttribute (TX16WxTag.MODULATION_AMOUNT, amount);
        final Element modulationSrcCurveElement = XMLUtils.addElement (document, modulationEntryElement, TX16WxTag.MODULATION_SRC_CURVE);
        modulationSrcCurveElement.setAttribute (TX16WxTag.MODULATION_SMOOTH, "true");
        modulationSrcCurveElement.setAttribute (TX16WxTag.MODULATION_SHAPE, "Linear");
        final Element modulationViaCurveElement = XMLUtils.addElement (document, modulationEntryElement, TX16WxTag.MODULATION_VIA_CURVE);
        modulationViaCurveElement.setAttribute (TX16WxTag.MODULATION_SMOOTH, "true");
        modulationViaCurveElement.setAttribute (TX16WxTag.MODULATION_SHAPE, "Linear");
        return modulationEntryElement;
    }


    private static String formatTime (final double valueInMilliSeconds)
    {
        final double v = valueInMilliSeconds <= 0 ? 0 : Math.round (valueInMilliSeconds * 1000.0);
        return v + " ms";
    }


    /**
     * Format an envelope level as a percentage. The levels of the model are in the range of [0..1]
     * and are -1 as long as they are not set. Writing that unset value would result in -100%, which
     * is a valid but completely different envelope, therefore fall back to the given default.
     *
     * @param level The level in the range of [0..1] or -1 if it is not set
     * @param defaultLevel The level to use if the level is not set
     * @return The formatted percentage
     */
    private static String formatLevel (final double level, final double defaultLevel)
    {
        return (int) Math.round ((level < 0 ? defaultLevel : level) * 100.0) + "%";
    }
}
