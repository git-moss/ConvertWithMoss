// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPInputStream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;


/**
 * Reads the JSON files of the MPC 3 (projects, tracks and programs) and creates multi-samples from
 * their key-group and drum programs. Used for the conversion of multi-samples as well as projects.
 *
 * @author Jürgen Moßgraber
 */
public class MPC3FileReader
{
    /** The program type of a drum program. */
    public static final int                                            PROGRAM_TYPE_DRUM                   = 0;
    /** The program type of a key-group program. */
    public static final int                                            PROGRAM_TYPE_KEYGROUP               = 1;

    /** The influence of the velocity on the level in the range of 0..1. */
    static final String                                                TAG_VELOCITY_SENSITIVITY            = "velocitySensitivity";
    /** The note at which a sample is played with its original pitch. */
    static final String                                                TAG_ROOT_NOTE                       = "rootNote";
    /** The envelopes, filter and LFO of an instrument. */
    static final String                                                TAG_SYNTH_SECTION                   = "synthSection";

    private static final String                                        IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE = "IDS_MPC_NOT_A_PROJECT_OR_TRACK_FILE";
    private static final String                                        IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY   = "IDS_MPC_COULD_NOT_PARSE_ZONE_PLAY";
    private static final String                                        TAG_PROGRAM                         = "program";
    private static final String                                        TAG_TRANSPOSE                       = "transpose";
    private static final String                                        VALUE0                              = "value0";
    /** Distinguishes the paths from the names of samples in the sample information map. */
    private static final String                                        PATH_PREFIX                         = "path:";
    /** The zone play type of an instrument which cross-fades its layers. */
    private static final int                                           ZONE_PLAY_CROSSFADE                 = 3;

    private final ObjectMapper                                         mapper                              = new ObjectMapper ();
    private final INotifier                                            notifier;
    private final BooleanSupplier                                      isCancelled;
    private final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory;


    /** The content of a MPC 3 JSON file. */
    public enum JSONFormat
    {
        /** A project with several tracks. */
        PROJECT("Project"),
        /** One track. */
        TRACK("Track"),
        /** One program. */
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


    /**
     * A parsed MPC 3 JSON file.
     *
     * @param root The root node of the JSON structure
     * @param jsonFormat The JSON format
     */
    public record JsonDocument (JsonNode root, JSONFormat jsonFormat)
    {
        // Intentionally empty
    }


    private static class SampleInfo
    {
        int    rootNote = -1;
        double tuning;
    }


    /**
     * Constructor.
     *
     * @param notifier Where to report errors
     * @param isCancelled Returns true if the reading should be stopped
     * @param multisampleFactory Creates a multi-sample source from a name and its groups
     */
    public MPC3FileReader (final INotifier notifier, final BooleanSupplier isCancelled, final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory)
    {
        this.notifier = notifier;
        this.isCancelled = isCancelled;
        this.multisampleFactory = multisampleFactory;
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
    public Optional<JsonDocument> loadJsonDocument (final File sourceFile) throws IOException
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

            if (this.isCancelled.getAsBoolean ())
                return Optional.empty ();

            final String jsonCode = reader.readAllAsString ();

            if (this.isCancelled.getAsBoolean ())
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
     * Collect the tracks which contain a key-group or a drum program. A track file contains one
     * track, which is the data node itself, a project contains a list of tracks.
     *
     * @param dataNode The data node of the JSON structure
     * @param jsonFormat The JSON format
     * @return The track nodes, empty for a program file
     */
    public static List<JsonNode> collectSampleTrackNodes (final JsonNode dataNode, final JSONFormat jsonFormat)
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
    public static boolean isSampleTrack (final JsonNode trackNode)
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
    public IMultisampleSource readJsonProgram (final File multiSampleFile, final JsonNode dataNode, final JsonNode programNode, final JSONFormat jsonFormat, final boolean includeTranspose) throws IOException
    {
        final String programName = programNode.get ("name").asText ();
        final IGroup group = new DefaultGroup ();
        final IMultisampleSource multisampleSource = this.multisampleFactory.apply (programName, Collections.singletonList (group));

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
            final JsonNode synthSectionNode = keygroupNode.get (TAG_SYNTH_SECTION);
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

            // The synthesizer section of a key-group is only used in legacy mode, otherwise the one
            // of the program is used for all key-groups
            final boolean isGlobalSection = !isDrum && keygroupNode != null && !keygroupNode.path ("legacyMode").asBoolean (true);
            final double velocitySensitivity = (isGlobalSection ? keygroupNode : instrumentNode).path (TAG_SYNTH_SECTION).path (TAG_VELOCITY_SENSITIVITY).asDouble (1);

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
                    zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (velocitySensitivity, 0, 1));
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
            sampleInfo.rootNote = metadata.path (TAG_ROOT_NOTE).asInt (-1);
            sampleInfo.tuning = metadata.path ("tune").asDouble (0);
            final String path = sampleNode.path ("path").asText ("");
            if (!path.isBlank ())
                sampleInfos.putIfAbsent (PATH_PREFIX + path.toLowerCase (Locale.ROOT), sampleInfo);
            sampleInfos.putIfAbsent (sampleNode.path ("name").asText (""), sampleInfo);
        }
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
        final File file = AbstractDetector.findFileIgnoreCase (path, sampleFileName);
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
        final int rootNote = layerNode.get (TAG_ROOT_NOTE).asInt ();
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

        final JsonNode synthSectionNode = instrumentNode.get (TAG_SYNTH_SECTION);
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
}
