// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultLfo;
import de.mossgrabers.tools.XMLUtils;


/**
 * Creator for Akai MPC keygroup files. Keygroups have a description file and related samples in one
 * folder. A keygroup program offers up to 128 keygroups, and each keygroup can hold up to four
 * samples (Layers 1–4). This is a total of 512 samples. Performances and preset libraries are
 * stored as MPC 3 projects with one key-group track for each instrument or multi-sample.
 *
 * @author Jürgen Moßgraber
 */
public class MPCKeygroupCreator extends AbstractWavCreator<MPCKeygroupCreatorUI>
{
    private static final String IDS_NOTIFY_STORING              = "IDS_NOTIFY_STORING";
    private static final String IDS_MPC_MORE_THAN_128_KEYGROUPS = "IDS_MPC_MORE_THAN_128_KEYGROUPS";
    private static final String TAG_FALSE                       = "False";


    private enum SamplePlay
    {
        ONE_SHOT,
        NOTE_OFF,
        NOTE_ON
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public MPCKeygroupCreator (final INotifier notifier)
    {
        super ("Akai MPC Modern", "MPC", notifier, new MPCKeygroupCreatorUI ("MPC"));
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        if (this.settingsConfiguration.isWriteTrackFile ())
        {
            this.createTrackPreset (destinationFolder, multisampleSource);
            return;
        }

        final String sampleName = SafeFileNames.create (multisampleSource.getName ());

        // Store all samples and metadata file in one folder
        final File sampleFolder = this.createUniqueFilename (destinationFolder, sampleName, "");
        safeCreateDirectory (sampleFolder);

        // Create the metadata file
        final File multiFile = new File (sampleFolder, sampleName + ".xpm");
        final Optional<String> metadata = this.createXmlDocument (multisampleSource, sampleName);
        if (metadata.isEmpty ())
            return;

        this.notifier.log (IDS_NOTIFY_STORING, multiFile.getAbsolutePath ());
        try (final FileWriter writer = new FileWriter (multiFile, StandardCharsets.UTF_8))
        {
            writer.write (metadata.get ());
        }

        // Store all samples - WAV ending needs to be upper case!
        this.writeSamples (sampleFolder, multisampleSource, ".WAV");

        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        // Each multi-sample becomes one key-group track of a MPC 3 project, which receives on all
        // MIDI channels like a new track
        final List<IInstrumentSource> instruments = new ArrayList<> ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, IInstrumentSource.MIDI_CHANNEL_OMNI);
            instrumentSource.setName (multisampleSource.getName ());
            instruments.add (instrumentSource);
        }
        this.createProject (destinationFolder, libraryName, instruments);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        this.createProject (destinationFolder, performanceSource.getName (), performanceSource.getInstruments ());
    }


    /**
     * Create a MPC 3 project file (*.xpj) with its sample folder. Each instrument becomes one
     * key-group track.
     *
     * @param destinationFolder Where to store the project file
     * @param name The name of the project
     * @param instrumentSources The instruments to store, up to 128
     * @throws IOException Could not store the file
     */
    private void createProject (final File destinationFolder, final String name, final List<IInstrumentSource> instrumentSources) throws IOException
    {
        List<IInstrumentSource> instruments = instrumentSources;
        if (instruments.isEmpty ())
            return;
        final int numInstruments = instruments.size ();
        if (numInstruments > MPC3ProjectFile.MAX_TRACKS)
        {
            instruments = instruments.subList (0, MPC3ProjectFile.MAX_TRACKS);
            this.notifier.logError ("IDS_ERR_LIMITED_INSTRUMENTS", Integer.toString (MPC3ProjectFile.MAX_TRACKS), Integer.toString (numInstruments));
        }

        final String projectName = SafeFileNames.create (name);
        final File projectFile = this.createUniqueFilename (destinationFolder, projectName, "xpj");

        // The samples of all tracks live in one folder next to the project file - WAV ending needs
        // to be upper case!
        final String projectFileName = projectFile.getName ();
        final File projectDataFolder = new File (destinationFolder, projectFileName.substring (0, projectFileName.length () - ".xpj".length ()) + MPC3ProjectFile.PROJECT_DATA_SUFFIX);
        safeCreateDirectory (projectDataFolder);

        final MPC3ProjectFile project = new MPC3ProjectFile (this.notifier);
        for (final IInstrumentSource instrumentSource: instruments)
        {
            if (this.isCancelled ())
                return;

            instrumentSource.clipKeyRange ();
            final int numKeygroups = project.addTrack (instrumentSource);
            if (numKeygroups > 128)
                this.notifier.logError (IDS_MPC_MORE_THAN_128_KEYGROUPS, Integer.toString (numKeygroups));

            // The samples are written before the next track is added, since a multi-sample used
            // by several instruments gets other sample names for each track
            this.writeProjectSamples (projectDataFolder, instrumentSource.getMultisampleSource ());
        }

        this.notifier.log (IDS_NOTIFY_STORING, projectFile.getAbsolutePath ());
        writeProjectFile (projectFile, project);

        this.progress.notifyDone ();
    }


    /**
     * Write the samples of a track of a MPC 3 project.
     *
     * @param projectDataFolder The folder which contains the samples of the project
     * @param multisampleSource The multi-sample which was already added to the project
     * @throws IOException Could not store the samples
     */
    public void writeProjectSamples (final File projectDataFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        // The WAV ending needs to be upper case!
        this.writeSamples (projectDataFolder, multisampleSource, ".WAV");
    }


    /**
     * Write a MPC 3 project file.
     *
     * @param projectFile The file to write
     * @param project The project
     * @throws IOException Could not store the file
     */
    public static void writeProjectFile (final File projectFile, final MPC3ProjectFile project) throws IOException
    {
        writeJsonFile (projectFile, MPC3ProjectFile.HEADER_DATA_TYPE, MPCKeygroupConstants.PROJECT_FILE_VERSION, MPCKeygroupConstants.PROJECT_PLATFORM, project.createJson ());
    }


    /**
     * Create a MPC 3 track file (*.xty) with its sample folder.
     *
     * @param destinationFolder Where to store the track file
     * @param multisampleSource The multi-sample to store
     * @throws IOException Could not store the file
     */
    private void createTrackPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final String sampleName = SafeFileNames.create (multisampleSource.getName ());
        final File multiFile = this.createUniqueFilename (destinationFolder, sampleName, "xty");

        final MPC3TrackFile.TrackDocument document = new MPC3TrackFile (this.notifier, this.settingsConfiguration.getLayerLimit ()).create (multisampleSource, sampleName);
        if (document.numKeygroups () > 128)
            this.notifier.logError (IDS_MPC_MORE_THAN_128_KEYGROUPS, Integer.toString (document.numKeygroups ()));

        this.notifier.log (IDS_NOTIFY_STORING, multiFile.getAbsolutePath ());
        writeJsonFile (multiFile, MPC3TrackFile.HEADER_DATA_TYPE, MPCKeygroupConstants.TRACK_FILE_VERSION, MPCKeygroupConstants.TRACK_FILE_PLATFORM, document.json ());

        // The samples live in a folder next to the track file - WAV ending needs to be upper case!
        final String trackFileName = multiFile.getName ();
        final File trackDataFolder = new File (destinationFolder, trackFileName.substring (0, trackFileName.length () - ".xty".length ()) + MPC3TrackFile.TRACK_DATA_SUFFIX);
        safeCreateDirectory (trackDataFolder);
        this.writeSamples (trackDataFolder, multisampleSource, ".WAV");

        this.progress.notifyDone ();
    }


    /**
     * Write a MPC 3 JSON file (track or project): a GZIP compressed text with 5 header lines
     * followed by the JSON document. The compressed data is flushed after the header and at the
     * end, as in the files written by the MPC. Without it MPC 3.11 fails to open some of the files,
     * depending on how their data happens to be compressed.
     *
     * @param file The file to write
     * @param dataType The data type of the header
     * @param version The firmware version of the header
     * @param platform The platform of the header
     * @param json The JSON document
     * @throws IOException Could not store the file
     */
    private static void writeJsonFile (final File file, final String dataType, final String version, final String platform, final String json) throws IOException
    {
        try (final Writer writer = new OutputStreamWriter (new GZIPOutputStream (new FileOutputStream (file), 8192, true), StandardCharsets.UTF_8))
        {
            writer.write (MPC3TrackFile.HEADER_MAGIC);
            writer.write ('\n');
            writer.write (version);
            writer.write ('\n');
            writer.write (dataType);
            writer.write ('\n');
            writer.write (MPC3TrackFile.HEADER_ENCODING);
            writer.write ('\n');
            writer.write (platform);
            writer.write ('\n');
            writer.flush ();
            writer.write (json);
            writer.flush ();
        }
    }


    /**
     * Create the text of the description file.
     *
     * @param multisampleSource The multi-sample
     * @param sampleName The name of the multi-sample
     * @return The XML structure
     */
    private Optional<String> createXmlDocument (final IMultisampleSource multisampleSource, final String sampleName)
    {
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return Optional.empty ();
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);

        final Element multisampleElement = document.createElement (MPCKeygroupTag.ROOT);
        document.appendChild (multisampleElement);
        final Element versionElement = document.createElement (MPCKeygroupTag.ROOT_VERSION);
        multisampleElement.appendChild (versionElement);
        XMLUtils.addTextElement (document, versionElement, MPCKeygroupTag.VERSION_FILE_VERSION, MPCKeygroupConstants.FILE_VERSION);
        XMLUtils.addTextElement (document, versionElement, MPCKeygroupTag.VERSION_PLATFORM, MPCKeygroupConstants.PLATFORM);

        final boolean hasLfo = MPCLfo.hasLfo (multisampleSource);
        final Element programElement = createProgramElement (document, multisampleSource, hasLfo);
        multisampleElement.appendChild (programElement);
        final Element instrumentsElement = document.createElement (MPCKeygroupTag.PROGRAM_INSTRUMENTS);
        programElement.appendChild (instrumentsElement);

        final Map<String, List<MPCKeygroup>> keygroupsMap = new HashMap<> ();
        final MPCMuteGroups muteGroups = new MPCMuteGroups (multisampleSource);

        // Need to stack the parts of groups in key ranges
        for (final IGroup group: multisampleSource.getGroups ())
        {
            final TriggerType trigger = group.getTrigger ();

            for (final ISampleZone sampleMetadata: group.getSampleZones ())
            {
                final Optional<MPCKeygroup> keygroupOpt = this.getKeygroup (keygroupsMap, sampleMetadata, document, instrumentsElement, trigger, muteGroups.getMuteGroup (sampleMetadata), hasLfo);
                if (keygroupOpt.isEmpty ())
                {
                    this.notifier.logError ("IDS_MPC_MORE_THAN_N_LAYERS", Integer.toString (this.settingsConfiguration.getLayerLimit ()), Integer.toString (sampleMetadata.getKeyLow ()), Integer.toString (sampleMetadata.getKeyHigh ()), Integer.toString (sampleMetadata.getVelocityLow ()), Integer.toString (sampleMetadata.getVelocityHigh ()));
                    continue;
                }

                final MPCKeygroup keygroup = keygroupOpt.get ();
                keygroup.addLayer (this.createLayerElement (document, keygroup.getLayerCount (), sampleMetadata, sampleName));
            }
        }

        final int size = calcInstrumentNumber (keygroupsMap) - 1;
        if (size > 128)
            this.notifier.logError (IDS_MPC_MORE_THAN_128_KEYGROUPS, Integer.toString (size));
        XMLUtils.addTextElement (document, programElement, MPCKeygroupTag.PROGRAM_NUM_KEYGROUPS, Integer.toString (size));

        return this.createXMLString (document).map (MPCKeygroupCreator::indentByTwoSpaces);
    }


    /**
     * The MPC reads the program name without parsing the XML from a line which starts with exactly
     * 4 spaces followed by the program name tag. Therefore, the elements are indented by 2 instead
     * of 4 spaces for each level, like in the files written by the MPC.
     *
     * @param xml The XML text indented by 4 spaces for each level
     * @return The XML text indented by 2 spaces for each level
     */
    private static String indentByTwoSpaces (final String xml)
    {
        final StringBuilder result = new StringBuilder (xml.length ());
        boolean isFirst = true;
        for (final String line: xml.split ("\n", -1))
        {
            if (!isFirst)
                result.append ('\n');
            isFirst = false;
            int spaces = 0;
            while (spaces < line.length () && line.charAt (spaces) == ' ')
                spaces++;
            result.append (line, spaces - spaces / 2, line.length ());
        }
        return result.toString ();
    }


    /**
     * Creates a program element.
     *
     * @param document The XML document
     * @param multisampleSource The multi-sample source
     * @param hasLfo True if the multi-sample source contains LFO modulations
     * @return The created element
     */
    private static Element createProgramElement (final Document document, final IMultisampleSource multisampleSource, final boolean hasLfo)
    {
        final Element programElement = document.createElement (MPCKeygroupTag.ROOT_PROGRAM);
        programElement.setAttribute (MPCKeygroupTag.PROGRAM_TYPE, MPCKeygroupTag.TYPE_KEYGROUP);
        XMLUtils.addTextElement (document, programElement, MPCKeygroupTag.PROGRAM_NAME, multisampleSource.getName ());
        programElement.appendChild (document.createElement (MPCKeygroupTag.PROGRAM_PADS + MPCKeygroupConstants.APP_VERSION));

        // Pitchbend 2 semitones up/down
        final List<IGroup> layers = multisampleSource.getNonEmptyGroups (false);
        if (!layers.isEmpty ())
        {
            final int bendUp = Math.abs (layers.get (0).getSampleZones ().get (0).getBendUp ());
            final double bendUpValue = bendUp == 0 ? 0.16 : bendUp / 1200.0;
            XMLUtils.addTextElement (document, programElement, MPCKeygroupTag.PROGRAM_PITCHBEND_RANGE, formatDouble (bendUpValue, 3));
        }

        // The share of the LFO amounts which is controlled by the modulation wheel; without any LFO
        // modulation in the source a vibrato on the modulation wheel is added
        final double wheelShare = hasLfo ? MPCLfo.getWheelShare (multisampleSource) : 1.0;
        XMLUtils.addTextElement (document, programElement, MPCKeygroupTag.PROGRAM_WHEEL_TO_LFO, String.format (Locale.US, "%.6f", Double.valueOf (wheelShare)));
        return programElement;
    }


    /**
     * Creates a layer element.
     *
     * @param document The XML document
     * @param layerIndex The index of the layer
     * @param zone The sample metadata
     * @param sampleName The name of the sample
     * @return The created layer
     */
    private Element createLayerElement (final Document document, final int layerIndex, final ISampleZone zone, final String sampleName)
    {
        final Element layerElement = document.createElement ("Layer");
        layerElement.setAttribute ("number", Integer.toString (layerIndex + 1));

        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_ACTIVE, MPCKeygroupTag.TRUE);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_VOLUME, Double.toString (convertGain (zone.getGain ())));

        final double pan = (Math.clamp (zone.getPanning (), -1.0d, 1.0d) + 1.0d) / 2.0d;
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_PAN, String.format (Locale.US, "%.6f", Double.valueOf (pan)));

        final MPCLayerTuning layerTuning = MPCLayerTuning.create (zone, this.notifier);
        final double tuneCent = layerTuning.tuning ();
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_PITCH, Double.toString (tuneCent));
        // Values need to be identical to the pitch element!
        final int tuneCentInteger = (int) Math.round (tuneCent);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_COARSE_TUNE, Integer.toString (tuneCentInteger));
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_FINE_TUNE, Integer.toString ((int) Math.round ((tuneCent - tuneCentInteger) * 100.0)));

        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_VEL_START, Integer.toString (limitToDefault (zone.getVelocityLow (), 1)));
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_VEL_END, Integer.toString (limitToDefault (zone.getVelocityHigh (), 127)));

        // Add the name of the multi-sample to the wave file to make it 'more unique' if
        // necessary
        String zoneName = zone.getName ();
        if (!zoneName.startsWith (sampleName))
        {
            zoneName = sampleName + "_" + zoneName;
            zone.setName (zoneName);
        }

        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SAMPLE_START, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SAMPLE_END, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_LOOP_START, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_LOOP_END, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_LOOP_CROSSFADE, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_LOOP_TUNE, "0");
        // The root note is strangely one more than the lower upper keys!
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_ROOT_NOTE, Integer.toString (layerTuning.rootNote () + 1));
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_KEY_TRACK, zone.getKeyTracking () == 0 ? TAG_FALSE : "True");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SAMPLE_NAME, zoneName);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_PITCH_RANDOM, MPCKeygroupConstants.DOUBLE_ZERO);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_VOLUME_RANDOM, MPCKeygroupConstants.DOUBLE_ZERO);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_PAN_RANDOM, MPCKeygroupConstants.DOUBLE_ZERO);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_OFFSET_RANDOM, MPCKeygroupConstants.DOUBLE_ZERO);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SAMPLE_FILE, "");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_INDEX, "129");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_DIRECTION, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_OFFSET, "0");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_START, Integer.toString (zone.getStart ()));

        final List<ISampleLoop> loops = zone.getLoops ();
        if (loops.isEmpty ())
        {
            XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_END, Integer.toString (zone.getStop ()));
            XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP, "0");
            return layerElement;
        }

        // Format can store only 1 loop
        final ISampleLoop sampleLoop = loops.get (0);
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP_START, Integer.toString (sampleLoop.getStart ()));
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_END, Integer.toString (sampleLoop.getEnd ()));
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP, zone.isReversed () ? "3" : "1");

        final int loopCrossfade = (int) Math.floor (sampleLoop.getCrossfade () * sampleLoop.getLength ());
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_LOOP_CROSSFADE, Integer.toString (loopCrossfade));
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_TAIL_POSITION, "0.500000");
        XMLUtils.addTextElement (document, layerElement, MPCKeygroupTag.LAYER_SLICE_TAIL_LENGTH, MPCKeygroupConstants.DOUBLE_ZERO);

        return layerElement;
    }


    /**
     * Creates the LFO element of a key-group. If the multi-sample source does not contain any LFO
     * modulation, a vibrato is created which is controlled by the modulation wheel.
     *
     * @param document The XML document
     * @param zone The sample zone from which to take the LFO settings
     * @param hasLfo True if the multi-sample source contains LFO modulations
     * @return The created element
     */
    private static Element createLfoElement (final Document document, final ISampleZone zone, final boolean hasLfo)
    {
        final Element lfoElement = document.createElement (MPCKeygroupTag.INSTRUMENT_LFO);
        lfoElement.setAttribute (MPCKeygroupTag.LFO_NUMBER, "0");

        if (!hasLfo)
        {
            XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_TYPE, "Sine");
            XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_RATE, "0.700000");
            XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_PITCH, "0.044000");
            return lfoElement;
        }

        final Optional<ILfo> lfoOpt = MPCLfo.getLfo (zone);
        final ILfo lfo = lfoOpt.isPresent () ? lfoOpt.get () : new DefaultLfo ();
        XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_TYPE, MPCLfo.getWaveformName (lfo.getWaveform ()));
        setLfoAttribute (document, lfoElement, MPCKeygroupTag.LFO_RATE, MPCLfo.hertzToRate (lfo.getRate ()));
        XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_SYNC, "0");
        XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_RESET, lfo.isKeySync () ? MPCKeygroupTag.TRUE : TAG_FALSE);
        setLfoAttribute (document, lfoElement, MPCKeygroupTag.LFO_PITCH, MPCLfo.getAmount (zone.getPitchLfoModulator (), MPCLfo.PITCH_SCALE));
        setLfoAttribute (document, lfoElement, MPCKeygroupTag.LFO_CUTOFF, MPCLfo.getCutoffAmount (zone));
        setLfoAttribute (document, lfoElement, MPCKeygroupTag.LFO_VOLUME, MPCLfo.getAmount (zone.getAmplitudeLfoModulator (), MPCLfo.VOLUME_SCALE));
        XMLUtils.addTextElement (document, lfoElement, MPCKeygroupTag.LFO_PAN, MPCKeygroupConstants.DOUBLE_ZERO);
        return lfoElement;
    }


    private static void setLfoAttribute (final Document document, final Element element, final String attribute, final double value)
    {
        XMLUtils.addTextElement (document, element, attribute, String.format (Locale.US, "%.6f", Double.valueOf (value)));
    }


    private Optional<MPCKeygroup> getKeygroup (final Map<String, List<MPCKeygroup>> keygroupsMap, final ISampleZone zone, final Document document, final Element instrumentsElement, final TriggerType trigger, final int muteGroup, final boolean hasLfo)
    {
        final int keyLow = limitToDefault (zone.getKeyLow (), 0);
        final int keyHigh = limitToDefault (zone.getKeyHigh (), 127);
        // The mute group can only be set for the whole key-group
        final String rangeKey = keyLow + "-" + keyHigh + "-" + muteGroup;
        // Round robin and random zones are both stacked into 1 key-group: the MPC picks one of the
        // layers of a key-group, therefore they must not be spread across several key-groups
        final boolean isSequence = zone.getPlayLogic () != PlayLogic.ALWAYS;
        final List<MPCKeygroup> keygroups = keygroupsMap.computeIfAbsent (rangeKey, _ -> new ArrayList<> ());

        final int layerLimit = this.settingsConfiguration.getLayerLimit ();

        // Check if a key-group exists to which the layer can be added
        for (final MPCKeygroup keygroup: keygroups)
            // Look for velocity or sequence key-groups (type must match)
            if (keygroup.isSequence () == isSequence)
            {
                // Velocity range must match as well for sequences
                if (keygroup.isSequence () && isSequence && (limitToDefault (zone.getVelocityLow (), 1) != limitToDefault (keygroup.getVelocityLow (), 1) || limitToDefault (zone.getVelocityHigh (), 127) != limitToDefault (keygroup.getVelocityHigh (), 127)))
                    continue;

                // Matching key-group with free layer found
                if (keygroup.getLayerCount () < layerLimit)
                    return Optional.of (keygroup);

                // Can only have 1 sequence key-group since round robin is per key-group
                if (isSequence)
                    return Optional.empty ();
            }

        // No existing key-group found, create a new one (Instrument is a key-group)

        final Element instrumentElement = document.createElement ("Instrument");
        instrumentElement.setAttribute ("number", Integer.toString (calcInstrumentNumber (keygroupsMap)));
        instrumentsElement.appendChild (instrumentElement);

        // -----------------------------------------------------------
        // Filter

        final Optional<IFilter> optFilter = zone.getFilter ();
        if (optFilter.isPresent ())
        {
            final IFilter filter = optFilter.get ();
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_TYPE, Integer.toString (MPCFilter.getFilterIndex (filter)));
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_CUTOFF, formatDouble (MathUtils.normalizeCutoff (filter.getCutoff ()), 2));
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_RESONANCE, formatDouble (filter.getResonance (), 2));

            final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
            final double envelopeDepth = cutoffModulator.getDepth ();
            // Only positive modulation values are supported with MPC
            if (envelopeDepth > 0)
            {
                XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_ENV_AMOUNT, formatDouble (envelopeDepth, 2));

                final IEnvelope filterEnvelope = cutoffModulator.getSource ();
                setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_ATTACK, filterEnvelope.getAttackTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_ATTACK_TIME, true);
                setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_HOLD, filterEnvelope.getHoldTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_HOLD_TIME, true);
                setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_DECAY, filterEnvelope.getDecayTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_DECAY_TIME, true);
                setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_SUSTAIN, filterEnvelope.getSustainLevel (), 0, 1, 1);
                setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_RELEASE, filterEnvelope.getReleaseTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_RELEASE_TIME, true);
                setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_ATTACK_CURVE, filterEnvelope.getAttackSlope ());
                setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_DECAY_CURVE, filterEnvelope.getDecaySlope ());
                setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_RELEASE_CURVE, filterEnvelope.getReleaseSlope ());
            }

            final double filterCutoffVelocityAmount = filter.getCutoffVelocityModulator ().getDepth ();
            if (filterCutoffVelocityAmount > 0)
                XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VELOCITY_TO_FILTER_AMOUNT, formatDouble (filterCutoffVelocityAmount, 2));

            final double filterKeyTracking = filter.getCutoffKeyTracking ();
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_FILTER_KEYTRACK, formatDouble (filterKeyTracking, 2));
        }

        // -----------------------------------------------------------
        // Range

        XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_LOW_NOTE, Integer.toString (keyLow));
        XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_HIGH_NOTE, Integer.toString (keyHigh));
        XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_IGNORE_BASE_NOTE, zone.getKeyTracking () == 0 ? "True" : TAG_FALSE);

        // -----------------------------------------------------------
        // Amplitude

        final double ampVelocityAmount = zone.getAmplitudeVelocityModulator ().getDepth ();
        if (ampVelocityAmount > 0)
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VELOCITY_TO_AMP_AMOUNT, formatDouble (ampVelocityAmount, 2));

        final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_ATTACK, amplitudeEnvelope.getAttackTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_ATTACK_TIME, true);
        setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_HOLD, amplitudeEnvelope.getHoldTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_HOLD_TIME, true);
        setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_DECAY, amplitudeEnvelope.getDecayTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_DECAY_TIME, true);
        setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_SUSTAIN, amplitudeEnvelope.getSustainLevel (), 0, 1, 1);
        setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_RELEASE, amplitudeEnvelope.getReleaseTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_RELEASE_TIME, true);
        setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_ATTACK_CURVE, amplitudeEnvelope.getAttackSlope ());
        setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_DECAY_CURVE, amplitudeEnvelope.getDecaySlope ());
        setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_VOLUME_RELEASE_CURVE, amplitudeEnvelope.getReleaseSlope ());

        // -----------------------------------------------------------
        // Pitch

        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        final double pitchDepth = pitchModulator.getDepth ();
        // Only positive modulation values are supported with MPC
        if (pitchDepth > 0)
        {
            final double mpcPitchDepth = pitchDepth / 2.0 + 0.5;
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_ENV_AMOUNT, formatDouble (mpcPitchDepth, 2));

            final IEnvelope pitchEnvelope = pitchModulator.getSource ();
            setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_ATTACK, pitchEnvelope.getAttackTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_ATTACK_TIME, true);
            setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_HOLD, pitchEnvelope.getHoldTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_HOLD_TIME, true);
            setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_DECAY, pitchEnvelope.getDecayTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_DECAY_TIME, true);
            setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_SUSTAIN, pitchEnvelope.getSustainLevel (), 0, 1, 1);
            setEnvelopeAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_RELEASE, pitchEnvelope.getReleaseTime (), MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS, MPCKeygroupConstants.DEFAULT_RELEASE_TIME, true);
            setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_ATTACK_CURVE, pitchEnvelope.getAttackSlope ());
            setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_DECAY_CURVE, pitchEnvelope.getDecaySlope ());
            setEnvelopeCurveAttribute (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_PITCH_RELEASE_CURVE, pitchEnvelope.getReleaseSlope ());
        }

        if (muteGroup > 0)
            XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_MUTE_GROUP, Integer.toString (muteGroup));

        XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_ZONE_PLAY, ZonePlay.from (zone.getPlayLogic ()).getID ());

        SamplePlay triggerMode = SamplePlay.NOTE_ON;

        if (trigger == TriggerType.RELEASE)
            triggerMode = SamplePlay.NOTE_OFF;
        else if (zone.isOneShot () || amplitudeEnvelope.getSustainLevel () <= 0 && limitToDefault (zone.getKeyLow (), 0) == limitToDefault (zone.getKeyHigh (), 127))
            triggerMode = SamplePlay.ONE_SHOT;

        XMLUtils.addTextElement (document, instrumentElement, MPCKeygroupTag.INSTRUMENT_TRIGGER_MODE, Integer.toString (triggerMode.ordinal ()));

        instrumentElement.appendChild (createLfoElement (document, zone, hasLfo));
        final Element layersElement = document.createElement ("Layers");
        instrumentElement.appendChild (layersElement);

        final MPCKeygroup keygroup;
        if (isSequence)
            keygroup = new MPCKeygroup (layersElement, limitToDefault (zone.getVelocityLow (), 1), limitToDefault (zone.getVelocityHigh (), 127));
        else
            keygroup = new MPCKeygroup (layersElement);
        keygroups.add (keygroup);
        return Optional.of (keygroup);
    }


    private static int calcInstrumentNumber (final Map<String, List<MPCKeygroup>> keygroupsMap)
    {
        int count = 1;
        for (final List<MPCKeygroup> keygroups: keygroupsMap.values ())
            count += keygroups.size ();
        return count;
    }


    /**
     * Convert a volume in the range of [-12dB..12dB] to a range of [0..1] which represent
     * [-Inf..6dB].
     *
     * @param volumeDB The volume to convert
     * @return The converted volume
     */
    private static double convertGain (final double volumeDB)
    {
        final double v = 12 + (volumeDB > 6 ? 6 : volumeDB);
        final double result = MPCKeygroupConstants.VALUE_RANGE * v / 18.0;
        // Volumes below about -21.8 dB run the linear extrapolation past the bottom of the field,
        // which must stay in 0..1 (0 = -Inf dB)
        return Math.clamp (MPCKeygroupConstants.MINUS_12_DB + result, 0, MPCKeygroupConstants.PLUS_6_DB);
    }


    /**
     * Computes a normalized logarithmic value between 0 and 1 from a value and a given range.
     *
     * The envelope time function of the MPC is approached by an exponential function <pre>
     * duration = a * e^(b*control_value)
     * </pre> where the control value corresponds to the value needed by the MPC to produce the
     * duration.
     *
     * @param value The value (e.g. duration)
     * @param minimum The minimum value (must be greater than zero)
     * @param maximum The maximum value
     * @return the normalized logarithmic value
     */
    private static double normalizeLogarithmicEnvTimeValue (final double value, final double minimum, final double maximum)
    {
        return Math.log (Math.clamp (value, minimum, maximum) / minimum) / Math.log (maximum / minimum);
    }


    private static void setEnvelopeAttribute (final Document document, final Element element, final String attribute, final double value, final double minimum, final double maximum, final double defaultValue)
    {
        setEnvelopeAttribute (document, element, attribute, value, minimum, maximum, defaultValue, false);
    }


    private static void setEnvelopeAttribute (final Document document, final Element element, final String attribute, final double value, final double minimum, final double maximum, final double defaultValue, final boolean logarithmic)
    {
        final double v = value < 0 ? defaultValue : value;
        final double normalizedValue = logarithmic ? normalizeLogarithmicEnvTimeValue (v, minimum, maximum) : MathUtils.normalize (v, minimum, maximum);
        XMLUtils.addTextElement (document, element, attribute, String.format (Locale.US, "%.6f", Double.valueOf (normalizedValue)));
    }


    private static void setEnvelopeCurveAttribute (final Document document, final Element element, final String curveTag, final double slopeValue)
    {
        final double value = Math.clamp ((slopeValue + 1.0) / 2.0, 0, 1);
        XMLUtils.addTextElement (document, element, curveTag, String.format (Locale.US, "%.6f", Double.valueOf (value)));
    }
}