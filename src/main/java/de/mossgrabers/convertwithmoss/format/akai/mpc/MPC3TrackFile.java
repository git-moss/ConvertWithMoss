// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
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
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultLfo;
import de.mossgrabers.tools.ui.Functions;


/**
 * Builds the JSON document of a MPC 3 track file (*.xty) from a template which carries the full
 * 'SerialisableTrackData' structure of a real key-group track written by MPC firmware 3.7. The
 * firmware serializes its complete C++ object tree - the track, the program with its mixer and
 * macro assignments, the key-group performance controls and all 128 instrument slots with their
 * eight layers - and its reader is strict about the shape, so the writer keeps every field of the
 * template and only patches the ones which carry the multi-sample: the names, the key-group count
 * and pitch bend ranges, the used instrument slots (key range, envelopes, filter, layers) and the
 * sample list. Unused slots are clones of the template's neutral instrument.
 * <p>
 * The encodings mirror the real files: envelope parameters are wrapped in 'value0' objects with
 * times normalized logarithmically between 1 millisecond and 100 seconds, curves and the panorama
 * are stored in the range of [0..1], layer volumes are objects holding the gain coefficient, the
 * key-group pitch bend range is stored both as a fraction of an octave and as semitone integers,
 * the root note of a layer is stored one higher than the MIDI note (0 uses the root note of the
 * sample) while the sample list entry stores the MIDI note, and the played region of a layer is the
 * one of its slice information.
 *
 * @author Jürgen Moßgraber
 */
public class MPC3TrackFile
{
    /** The format identifier in the first line of the file header. */
    public static final String  HEADER_MAGIC          = "ACVS";
    /** The data type identifier in the third line of the file header. */
    public static final String  HEADER_DATA_TYPE      = "SerialisableTrackData";
    /** The encoding identifier in the fourth line of the file header. */
    public static final String  HEADER_ENCODING       = "json";
    /** The suffix of the folder which holds the samples of a track. */
    public static final String  TRACK_DATA_SUFFIX     = "_[TrackData]";

    private static final String TEMPLATE              = "de/mossgrabers/convertwithmoss/templates/mpc/keygroup-track-template.json";
    private static final String VALUE0                = "value0";
    /** A track file always carries 128 instrument slots. */
    private static final int    NUM_INSTRUMENTS       = 128;

    private static final int    TRIGGER_MODE_ONE_SHOT = 0;
    private static final int    TRIGGER_MODE_NOTE_OFF = 1;
    private static final int    TRIGGER_MODE_NOTE_ON  = 2;

    private final ObjectMapper  mapper                = new ObjectMapper ();
    private final INotifier     notifier;
    private final int           layerLimit;


    /**
     * Constructor.
     *
     * @param notifier Where to report errors
     * @param layerLimit The maximum number of layers of one key-group (4, or 8 from firmware 3.4)
     */
    public MPC3TrackFile (final INotifier notifier, final int layerLimit)
    {
        this.notifier = notifier;
        this.layerLimit = layerLimit;
    }


    /**
     * Create the JSON document of the track.
     *
     * @param multisampleSource The multi-sample to store
     * @param sampleName The name of the multi-sample, which prefixes the sample files
     * @return The JSON document and the number of created key-groups
     * @throws IOException Could not load or parse the template
     */
    public TrackDocument create (final IMultisampleSource multisampleSource, final String sampleName) throws IOException
    {
        final ObjectNode root = this.loadTemplate ();
        final ObjectNode dataNode = (ObjectNode) root.get ("data");
        final ArrayNode samplesNode = (ArrayNode) dataNode.get ("samples");
        final ObjectNode samplePrototype = samplesNode.get (0).deepCopy ();
        samplesNode.removeAll ();
        final int numKeygroups = this.fillTrack (dataNode, samplesNode, samplePrototype, multisampleSource, sampleName);
        return new TrackDocument (root.toPrettyString (), numKeygroups);
    }


    /**
     * Create a copy of the entry of the sample list of the track template. The template of a
     * project contains no samples, therefore it uses this one.
     *
     * @return The sample list entry
     * @throws IOException Could not load or parse the template
     */
    public ObjectNode createSamplePrototype () throws IOException
    {
        return this.loadTemplate ().get ("data").get ("samples").get (0).deepCopy ();
    }


    /**
     * Fill a track node with a multi-sample. The node contains the 'SerialisableTrackData'
     * structure of a key-group track, either the data node of a track file or a track of a project.
     * Its instrument slots are replaced, the first instrument slot is the prototype for all slots.
     * The samples are added to the given sample list: a track file contains its own sample list,
     * while the tracks of a project (since MPC 3.10) have none and the project lists all samples.
     *
     * @param trackNode The track node to fill
     * @param samplesNode The sample list to which to add the samples of the track
     * @param samplePrototype The prototype for the entries of the sample list
     * @param multisampleSource The multi-sample to store
     * @param sampleName The name which prefixes the sample files
     * @return The number of key-groups which are necessary to store the multi-sample, only the
     *         first 128 are stored
     */
    public int fillTrack (final ObjectNode trackNode, final ArrayNode samplesNode, final ObjectNode samplePrototype, final IMultisampleSource multisampleSource, final String sampleName)
    {
        final String name = multisampleSource.getName ();
        trackNode.put ("name", name);
        final ObjectNode programNode = (ObjectNode) trackNode.get ("program");
        programNode.put ("name", name);

        // The prototype for the instrument slots
        final ObjectNode drumNode = (ObjectNode) programNode.get ("drum");
        final ArrayNode instrumentsNode = (ArrayNode) drumNode.get ("instruments");
        final ObjectNode instrumentPrototype = instrumentsNode.get (0).deepCopy ();
        instrumentsNode.removeAll ();

        // Stack the zones of all groups into key-groups by their key range and the settings which
        // can
        // only be set for the whole key-group
        final Map<String, List<List<ISampleZone>>> keygroupsMap = new LinkedHashMap<> ();
        final List<List<ISampleZone>> keygroups = new ArrayList<> ();
        final List<ISampleZone> allZones = new ArrayList<> ();
        final Map<List<ISampleZone>, Integer> triggerModes = new IdentityHashMap<> ();
        final MPCMuteGroups muteGroups = new MPCMuteGroups (multisampleSource);
        for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                // Add the name of the multi-sample to the wave file to make it 'more unique' if
                // necessary
                String zoneName = zone.getName ();
                if (!zoneName.startsWith (sampleName))
                {
                    zoneName = sampleName + "_" + zoneName;
                    zone.setName (zoneName);
                }

                final int triggerMode = getTriggerMode (group, zone);
                String stackKey = limitToDefault (zone.getKeyLow (), 0) + "-" + limitToDefault (zone.getKeyHigh (), 127) + "-" + triggerMode + "-" + muteGroups.getMuteGroup (zone);
                // Round robin and random zones are stacked into 1 key-group for each velocity
                // range:
                // the MPC picks one of the layers of a key-group
                final boolean isSequence = zone.getPlayLogic () != PlayLogic.ALWAYS;
                if (isSequence)
                    stackKey += "-" + zone.getPlayLogic () + "-" + limitToDefault (zone.getVelocityLow (), 1) + "-" + limitToDefault (zone.getVelocityHigh (), 127);

                final List<List<ISampleZone>> stacks = keygroupsMap.computeIfAbsent (stackKey, _ -> new ArrayList<> ());
                List<ISampleZone> stack = stacks.isEmpty () ? null : stacks.get (stacks.size () - 1);
                if (stack != null && isSequence && stack.size () >= this.layerLimit)
                {
                    // A 2nd key-group would play at the same time instead of continuing the
                    // sequence
                    this.notifier.logError ("IDS_MPC_MORE_THAN_N_LAYERS", Integer.toString (this.layerLimit), Integer.toString (zone.getKeyLow ()), Integer.toString (zone.getKeyHigh ()), Integer.toString (zone.getVelocityLow ()), Integer.toString (zone.getVelocityHigh ()));
                    continue;
                }
                if (stack == null || stack.size () >= this.layerLimit)
                {
                    stack = new ArrayList<> ();
                    stacks.add (stack);
                    keygroups.add (stack);
                    triggerModes.put (stack, Integer.valueOf (triggerMode));
                }
                stack.add (zone);
                allZones.add (zone);
            }
        final int numKeygroups = Math.min (keygroups.size (), NUM_INSTRUMENTS);

        // The key-group node holds the zone count and the pitch bend range; the range is stored
        // both as a fraction of an octave and as semitone integers
        final ObjectNode keygroupNode = (ObjectNode) programNode.get ("keygroup");
        keygroupNode.put ("numKeygroups", Math.max (1, numKeygroups));

        // The envelopes and the filter are stored in the synthesizer section of each key-group,
        // which is only used in legacy mode. Otherwise the MPC uses the one of the program
        // (keygroup/synthSection) for all key-groups, as in the key-group track of the project
        // template and in programs of the MPC Autosampler.
        keygroupNode.put ("legacyMode", true);
        int bendUpCents = 200;
        int bendDownCents = 200;
        if (!allZones.isEmpty ())
        {
            final ISampleZone firstZone = allZones.get (0);
            if (firstZone.getBendUp () != 0)
                bendUpCents = Math.abs (firstZone.getBendUp ());
            if (firstZone.getBendDown () != 0)
                bendDownCents = Math.abs (firstZone.getBendDown ());
        }
        final int bendUpSemitones = Math.max (1, Math.round (bendUpCents / 100f));
        final int bendDownSemitones = Math.max (1, Math.round (bendDownCents / 100f));
        keygroupNode.put ("pitchBendRange", bendUpSemitones / 12.0);
        keygroupNode.put ("pitchBendPositiveRange", bendUpSemitones);
        keygroupNode.put ("pitchBendNegativeRange", bendDownSemitones);

        // The share of the LFO amounts which is controlled by the modulation wheel; without any LFO
        // modulation in the source the LFO settings of the template are kept
        final boolean hasLfo = MPCLfo.hasLfo (multisampleSource);
        if (hasLfo)
            setWrappedValue (keygroupNode, "wheelToLfo", MPCLfo.getWheelShare (multisampleSource));

        // The used instrument slots carry the key-groups, the rest stays at the neutral prototype
        for (int i = 0; i < NUM_INSTRUMENTS; i++)
        {
            final ObjectNode instrumentNode = instrumentPrototype.deepCopy ();
            if (i < numKeygroups)
            {
                final List<ISampleZone> zones = keygroups.get (i);
                this.patchInstrument (instrumentNode, zones, triggerModes.get (zones).intValue (), muteGroups.getMuteGroup (zones.get (0)), hasLfo);
            }
            instrumentsNode.add (instrumentNode);
        }

        addSamples (samplesNode, samplePrototype, allZones);

        return keygroups.size ();
    }


    /**
     * Fill a track node with a drum kit. The node contains the 'SerialisableTrackData' structure of
     * a drum track. Its instrument slots are the 128 pads, the first one is the prototype for all
     * of them. The pads are assigned to the notes by the pad note map of the program.
     *
     * @param trackNode The track node to fill
     * @param samplesNode The sample list to which to add the samples of the track
     * @param samplePrototype The prototype for the entries of the sample list
     * @param multisampleSource The multi-sample to store, each key is a pad
     * @param sampleName The name which prefixes the sample files
     */
    public void fillDrumTrack (final ObjectNode trackNode, final ArrayNode samplesNode, final ObjectNode samplePrototype, final IMultisampleSource multisampleSource, final String sampleName)
    {
        final ObjectNode programNode = (ObjectNode) trackNode.get ("program");
        final ArrayNode instrumentsNode = (ArrayNode) programNode.get ("drum").get ("instruments");
        final ObjectNode instrumentPrototype = instrumentsNode.get (0).deepCopy ();
        instrumentsNode.removeAll ();

        final Map<Integer, List<ISampleZone>> pads = new TreeMap<> ();
        final Map<Integer, Integer> triggerModes = new HashMap<> ();
        final List<ISampleZone> allZones = new ArrayList<> ();
        final MPCMuteGroups muteGroups = new MPCMuteGroups (multisampleSource);
        for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (!zone.getName ().startsWith (sampleName))
                    zone.setName (sampleName + "_" + zone.getName ());
                allZones.add (zone);
                for (int note = limitToDefault (zone.getKeyLow (), 0); note <= limitToDefault (zone.getKeyHigh (), 127); note++)
                {
                    final Integer key = Integer.valueOf (note);
                    final List<ISampleZone> layers = pads.computeIfAbsent (key, _ -> new ArrayList<> ());
                    if (layers.size () >= this.layerLimit)
                    {
                        this.notifier.logError ("IDS_MPC_MORE_THAN_N_LAYERS", Integer.toString (this.layerLimit), Integer.toString (note), Integer.toString (note), Integer.toString (zone.getVelocityLow ()), Integer.toString (zone.getVelocityHigh ()));
                        continue;
                    }
                    layers.add (zone);
                    triggerModes.putIfAbsent (key, Integer.valueOf (getTriggerMode (group, zone)));
                }
            }

        final boolean hasLfo = MPCLfo.hasLfo (multisampleSource);
        final JsonNode noteForPadNode = programNode.get ("padNoteMap").get ("noteForPad");
        for (int pad = 0; pad < NUM_INSTRUMENTS; pad++)
        {
            final ObjectNode instrumentNode = instrumentPrototype.deepCopy ();
            final Integer note = Integer.valueOf (noteForPadNode.get ("value" + pad).asInt ());
            final List<ISampleZone> layers = pads.get (note);
            if (layers != null)
            {
                this.patchInstrument (instrumentNode, layers, triggerModes.get (note).intValue (), muteGroups.getMuteGroup (layers.get (0)), hasLfo);
                // The note only selects the pad, the sample is always played at its own pitch. Same
                // settings as in the factory kits
                instrumentNode.put ("lowNote", 0);
                instrumentNode.put ("highNote", 127);
                instrumentNode.put ("ignoreBaseNote", false);
                for (final JsonNode layerNode: instrumentNode.get ("layersv"))
                {
                    ((ObjectNode) layerNode).put (MPC3FileReader.TAG_ROOT_NOTE, 0);
                    ((ObjectNode) layerNode).put ("keyTrackEnable", false);
                }
            }
            instrumentsNode.add (instrumentNode);
        }

        addSamples (samplesNode, samplePrototype, allZones);
    }


    /**
     * Add the metadata which the MPC keeps for each sample to a sample list. Zones of different
     * velocity layers may share one sample; the first zone provides the metadata.
     *
     * @param samplesNode The sample list to which to add the samples
     * @param samplePrototype The prototype for the entries of the sample list
     * @param zones The zones
     */
    private static void addSamples (final ArrayNode samplesNode, final ObjectNode samplePrototype, final List<ISampleZone> zones)
    {
        final Set<String> sampleNames = new HashSet<> ();
        for (final ISampleZone zone: zones)
        {
            final String zoneName = zone.getName ();
            if (!sampleNames.add (zoneName))
                continue;
            final ObjectNode sampleNode = samplePrototype.deepCopy ();
            sampleNode.put ("name", zoneName);
            sampleNode.put ("path", zoneName + ".WAV");
            final ObjectNode metadataNode = (ObjectNode) sampleNode.get ("metadata");
            // Unlike the root note of a layer, the one of a sample is the MIDI note
            metadataNode.put (MPC3FileReader.TAG_ROOT_NOTE, limitToDefault (zone.getKeyRoot (), limitToDefault (zone.getKeyLow (), 0)));
            metadataNode.put ("tune", 0.0);
            samplesNode.add (sampleNode);
        }
    }


    /**
     * Get the trigger mode of a zone.
     *
     * @param group The group which contains the zone
     * @param zone The zone
     * @return 0 is one-shot, 1 is note-off and 2 is note-on
     */
    private static int getTriggerMode (final IGroup group, final ISampleZone zone)
    {
        if (group.getTrigger () == TriggerType.RELEASE || zone.getTrigger () == TriggerType.RELEASE)
            return TRIGGER_MODE_NOTE_OFF;
        return zone.isOneShot () ? TRIGGER_MODE_ONE_SHOT : TRIGGER_MODE_NOTE_ON;
    }


    /**
     * Load the track template.
     *
     * @return The root node of the template
     * @throws IOException Could not load or parse the template
     */
    private ObjectNode loadTemplate () throws IOException
    {
        return (ObjectNode) this.mapper.readTree (Functions.textFileFor (TEMPLATE));
    }


    /**
     * Patch one instrument slot with the zones of one key-group.
     *
     * @param instrumentNode The instrument node to patch
     * @param zones The zones which are stacked as the layers of the key-group
     * @param triggerMode The trigger mode of the key-group
     * @param muteGroup The mute group of the key-group, 0 if it is not in a mute group
     * @param hasLfo True if the multi-sample source contains LFO modulations
     */
    private void patchInstrument (final ObjectNode instrumentNode, final List<ISampleZone> zones, final int triggerMode, final int muteGroup, final boolean hasLfo)
    {
        final ISampleZone firstZone = zones.get (0);
        instrumentNode.put ("lowNote", limitToDefault (firstZone.getKeyLow (), 0));
        instrumentNode.put ("highNote", limitToDefault (firstZone.getKeyHigh (), 127));
        instrumentNode.put ("ignoreBaseNote", firstZone.getKeyTracking () == 0);
        instrumentNode.put ("triggerMode", triggerMode);
        instrumentNode.put ("whichMuteGroup", muteGroup);
        // The name 'zonePlayTime' is a typo in the format, it is the zone play type
        instrumentNode.put ("zonePlayTime", ZonePlay.from (firstZone.getPlayLogic ()).ordinal ());
        // The layers are cycled in their order
        if (firstZone.getPlayLogic () == PlayLogic.ROUND_ROBIN)
            zones.sort (Comparator.comparingInt (ISampleZone::getSequencePosition));

        final ObjectNode synthNode = (ObjectNode) instrumentNode.get (MPC3FileReader.TAG_SYNTH_SECTION);
        patchSynthSection (synthNode, firstZone);
        if (hasLfo)
            patchLfo (synthNode, firstZone);

        final ArrayNode layersNode = (ArrayNode) instrumentNode.get ("layersv");
        for (int i = 0; i < zones.size () && i < layersNode.size (); i++)
            this.patchLayer ((ObjectNode) layersNode.get (i), zones.get (i));
    }


    /**
     * Patch one layer with the values of a sample zone.
     *
     * @param layerNode The layer node to patch
     * @param zone The sample zone
     */
    private void patchLayer (final ObjectNode layerNode, final ISampleZone zone)
    {
        layerNode.put ("active", true);
        layerNode.put ("sampleName", zone.getName ());
        layerNode.put ("sampleFile", zone.getName () + ".WAV");

        // The volume of a layer is an object; the gain coefficient is the linear amplitude
        final double gainCoefficient = Math.pow (10, Math.min (zone.getGain (), 6) / 20.0);
        final ObjectNode volumeNode = (ObjectNode) layerNode.get ("volume");
        volumeNode.put ("gainCoefficient", gainCoefficient);
        volumeNode.put ("controlValue", gainCoefficient);

        layerNode.put ("pan", (Math.clamp (zone.getPanning (), -1.0d, 1.0d) + 1.0d) / 2.0d);

        final MPCLayerTuning layerTuning = MPCLayerTuning.create (zone, this.notifier);

        // Ensure that a root note is set, if this is not the case it is read from the WAV file
        // which is not forced to contain a SMPL chunk! The root note of a layer is stored one
        // higher than the MIDI note since 0 means to use the root note of the sample.
        layerNode.put (MPC3FileReader.TAG_ROOT_NOTE, layerTuning.rootNote () + 1);

        // The pitch in semitones needs to be consistent with the coarse (-36..36 semitones) and
        // fine (-99..99 cents) tuning
        final double tuneSemitones = layerTuning.tuning ();
        final int coarseTune = (int) Math.round (tuneSemitones);
        final int fineTune = (int) Math.round ((tuneSemitones - coarseTune) * 100.0);
        layerNode.put ("coarseTune", coarseTune);
        layerNode.put ("fineTune", fineTune);
        layerNode.put ("pitch", coarseTune + fineTune / 100.0);

        layerNode.put ("velocityStart", limitToDefault (zone.getVelocityLow (), 1));
        layerNode.put ("velocityEnd", limitToDefault (zone.getVelocityHigh (), 127));
        layerNode.put ("sampleStart", zone.getStart ());
        layerNode.put ("sampleEnd", zone.getStop ());
        layerNode.put ("direction", zone.isReversed () ? 1 : 0);
        layerNode.put ("keyTrackEnable", zone.getKeyTracking () != 0);

        // The MPC only plays the region of the slice information if the slice is set to 'Pad'
        // (129).
        // 'All' (128) always plays the full sample. 'sampleStart' and 'sampleEnd' are not used for
        // playback
        layerNode.put ("sliceIndex", 129);
        final List<ISampleLoop> loops = zone.getLoops ();
        final ObjectNode sliceInfoNode = (ObjectNode) layerNode.get ("sliceInfo");
        sliceInfoNode.put ("Start", Math.max (0, zone.getStart ()));
        sliceInfoNode.put ("End", getStop (zone));
        if (loops.isEmpty ())
            return;

        // The format can store only 1 loop; the layer settings override the (unused) slice
        final ISampleLoop loop = loops.get (0);
        final int loopCrossfade = (int) Math.floor (loop.getCrossfade () * loop.getLength ());
        layerNode.put ("loop", true);
        layerNode.put ("layerLoopModeOverridesSliceLoopMode", true);
        layerNode.put ("loopMode", 1);
        layerNode.put ("loopStart", loop.getStart ());
        layerNode.put ("loopEnd", loop.getEnd ());
        layerNode.put ("loopCrossfadeLength", loopCrossfade);
        sliceInfoNode.put ("LoopMode", 1);
        sliceInfoNode.put ("LoopStart", loop.getStart ());
        sliceInfoNode.put ("LoopCrossfadeLength", loopCrossfade);
    }


    /**
     * Patch the synthesizer section of an instrument slot with the envelopes and the filter of a
     * zone.
     *
     * @param synthNode The synthesizer section node to patch
     * @param zone The sample zone
     */
    private static void patchSynthSection (final ObjectNode synthNode, final ISampleZone zone)
    {
        patchEnvelope ((ObjectNode) synthNode.get ("ampEnvelope"), zone.getAmplitudeEnvelopeModulator ().getSource ());
        synthNode.put (MPC3FileReader.TAG_VELOCITY_SENSITIVITY, Math.clamp (zone.getAmplitudeVelocityModulator ().getDepth (), 0, 1));

        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        final double pitchDepth = pitchModulator.getDepth ();
        if (pitchDepth != 0)
        {
            patchEnvelope ((ObjectNode) synthNode.get ("pitchEnvelope"), pitchModulator.getSource ());
            synthNode.put ("pitchEnvelopeAmount", Math.clamp (pitchDepth / 2.0 + 0.5, 0, 1));
        }

        final Optional<IFilter> optFilter = zone.getFilter ();
        if (optFilter.isEmpty ())
            return;
        final IFilter filter = optFilter.get ();
        final ObjectNode filterValueNode = (ObjectNode) synthNode.get ("filterData").get (VALUE0);
        filterValueNode.put ("filterType", MPCFilter.getFilterIndex (filter));
        filterValueNode.put ("filterCutoff", MathUtils.normalizeCutoff (filter.getCutoff ()));
        filterValueNode.put ("filterResonance", filter.getResonance ());
        filterValueNode.put ("filterKeytrack", filter.getCutoffKeyTracking ());
        final double filterCutoffVelocityAmount = filter.getCutoffVelocityModulator ().getDepth ();
        if (filterCutoffVelocityAmount > 0)
            filterValueNode.put ("filterVelocity", filterCutoffVelocityAmount);

        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
        final double envelopeDepth = cutoffModulator.getDepth ();
        // Only positive modulation values are supported with MPC
        if (envelopeDepth > 0)
        {
            filterValueNode.put ("filterEnvelopeAmount", envelopeDepth);
            patchEnvelope ((ObjectNode) synthNode.get ("filterEnvelope"), cutoffModulator.getSource ());
        }
    }


    /**
     * Patch the first LFO of the synthesizer section of an instrument slot with the LFO settings of
     * a zone. The second LFO is not used by the key-group.
     *
     * @param synthNode The synthesizer section node to patch
     * @param zone The sample zone
     */
    private static void patchLfo (final ObjectNode synthNode, final ISampleZone zone)
    {
        final JsonNode lfoDataNode = synthNode.get ("lfoData");
        if (lfoDataNode == null || !(lfoDataNode.get (VALUE0) instanceof final ObjectNode lfoNode))
            return;

        final Optional<ILfo> lfoOpt = MPCLfo.getLfo (zone);
        final ILfo lfo = lfoOpt.isPresent () ? lfoOpt.get () : new DefaultLfo ();
        lfoNode.put ("lfoPitch", MPCLfo.getAmount (zone.getPitchLfoModulator (), MPCLfo.PITCH_SCALE));
        lfoNode.put ("lfoAmpLevel", MPCLfo.getAmount (zone.getAmplitudeLfoModulator (), MPCLfo.VOLUME_SCALE));
        // value0 is the amount for filter 1, value1 for filter 2
        setWrappedValue (lfoNode, "lfoFilterCutOff", MPCLfo.getCutoffAmount (zone));
        lfoNode.put ("lfoWaveformType", MPCLfo.fromWaveform (lfo.getWaveform ()));
        lfoNode.put ("lfoRate", MPCLfo.hertzToRate (lfo.getRate ()));
        lfoNode.put ("lfoSync", 0);
        lfoNode.put ("lfoReset", lfo.isKeySync ());
    }


    /**
     * Patch an envelope node. Only the parameters which the model carries are overwritten, the rest
     * keeps the values of the template. All parameters are wrapped in 'value0' objects, the times
     * are normalized logarithmically.
     *
     * @param envelopeNode The envelope node to patch
     * @param envelope The envelope values to set
     */
    private static void patchEnvelope (final ObjectNode envelopeNode, final IEnvelope envelope)
    {
        setWrappedValue (envelopeNode, "AD", false);
        setWrappedValue (envelopeNode, "OneShot", false);
        setWrappedTime (envelopeNode, "Delay", envelope.getDelayTime (), 0);
        setWrappedTime (envelopeNode, "Attack", envelope.getAttackTime (), MPCKeygroupConstants.DEFAULT_ATTACK_TIME);
        setWrappedTime (envelopeNode, "Hold", envelope.getHoldTime (), MPCKeygroupConstants.DEFAULT_HOLD_TIME);
        setWrappedTime (envelopeNode, "Decay", envelope.getDecayTime (), MPCKeygroupConstants.DEFAULT_DECAY_TIME);
        setWrappedValue (envelopeNode, "Sustain", Math.clamp (envelope.getSustainLevel () < 0 ? 1 : envelope.getSustainLevel (), 0, 1));
        setWrappedTime (envelopeNode, "Release", envelope.getReleaseTime (), MPCKeygroupConstants.DEFAULT_RELEASE_TIME);
        setWrappedValue (envelopeNode, "AttackCurve", Math.clamp ((envelope.getAttackSlope () + 1.0) / 2.0, 0, 1));
        setWrappedValue (envelopeNode, "DecayCurve", Math.clamp ((envelope.getDecaySlope () + 1.0) / 2.0, 0, 1));
        setWrappedValue (envelopeNode, "ReleaseCurve", Math.clamp ((envelope.getReleaseSlope () + 1.0) / 2.0, 0, 1));
    }


    private static void setWrappedTime (final ObjectNode node, final String name, final double time, final double normalizedDefault)
    {
        setWrappedValue (node, name, time < 0 ? normalizedDefault : normalizeLogarithmicEnvTimeValue (time, MPCKeygroupConstants.MIN_ENV_TIME_SECONDS, MPCKeygroupConstants.MAX_ENV_TIME_SECONDS));
    }


    private static void setWrappedValue (final ObjectNode node, final String name, final double value)
    {
        final JsonNode wrapper = node.get (name);
        if (wrapper instanceof final ObjectNode wrapperObject)
            wrapperObject.put (VALUE0, value);
    }


    private static void setWrappedValue (final ObjectNode node, final String name, final boolean value)
    {
        final JsonNode wrapper = node.get (name);
        if (wrapper instanceof final ObjectNode wrapperObject)
            wrapperObject.put (VALUE0, value);
    }


    /**
     * Computes a normalized logarithmic value between 0 and 1 from a value and a given range.
     *
     * @param value The value (e.g. duration)
     * @param minimum The minimum value (must be greater than zero)
     * @param maximum The maximum value
     * @return The normalized logarithmic value
     */
    private static double normalizeLogarithmicEnvTimeValue (final double value, final double minimum, final double maximum)
    {
        return Math.log (Math.clamp (value, minimum, maximum) / minimum) / Math.log (maximum / minimum);
    }


    /**
     * Get the end of the played region of a zone. If it is not set, the length of the sample is
     * used.
     *
     * @param zone The sample zone
     * @return The end of the played region in sample frames
     */
    private static int getStop (final ISampleZone zone)
    {
        final int stop = zone.getStop ();
        if (stop > 0)
            return stop;
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isPresent ())
            try
            {
                return Math.max (0, sampleData.get ().getAudioMetadata ().getNumberOfSamples ());
            }
            catch (final IOException _)
            {
                // Fall through
            }
        return 0;
    }


    private static int limitToDefault (final int value, final int defaultValue)
    {
        return value < 0 ? defaultValue : value;
    }


    /**
     * The created JSON document and the number of key-groups it holds.
     *
     * @param json The JSON code
     * @param numKeygroups The number of key-groups
     */
    public record TrackDocument (String json, int numKeygroups)
    {
        // Intentionally empty
    }
}
