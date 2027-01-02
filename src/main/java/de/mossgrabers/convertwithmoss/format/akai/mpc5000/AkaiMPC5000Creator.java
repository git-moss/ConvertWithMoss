// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.utils.SampleNames;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.akai.AkaiEnvelopeTime;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPCLfo;
import de.mossgrabers.convertwithmoss.format.akai.mpc5000.AkaiMPC5000CreatorUI.ProgramType;


/**
 * Creator for Akai MPC5000 programs: keygroup programs (<i>.50k</i>) and drum programs
 * (<i>.50s</i>). Each program is stored in its own folder together with its samples since the
 * samples are referenced by their name only.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiMPC5000Creator extends AbstractWavCreator<AkaiMPC5000CreatorUI>
{
    private static final String                 ENDING_KEYGROUP_PROGRAM  = ".50k";
    private static final String                 ENDING_DRUM_PROGRAM      = ".50s";

    /** The maximum length of the program and sample names. */
    private static final int                    MAX_NAME_LENGTH          = 16;
    private static final int                    MAX_MUTE_GROUP           = 32;
    private static final int                    MAX_TUNING               = 36;

    /** The MIDI notes of the pads A01 to D16 of a new drum program. */
    private static final int []                 PAD_NOTES                =
    {
        37,
        36,
        42,
        82,
        40,
        38,
        46,
        44,
        48,
        47,
        45,
        43,
        49,
        55,
        51,
        53,
        54,
        69,
        81,
        80,
        65,
        66,
        76,
        77,
        56,
        62,
        63,
        64,
        73,
        74,
        71,
        39,
        52,
        57,
        58,
        59,
        60,
        61,
        67,
        68,
        70,
        72,
        75,
        78,
        79,
        35,
        41,
        50,
        83,
        84,
        85,
        86,
        87,
        88,
        89,
        90,
        91,
        92,
        93,
        94,
        95,
        96,
        97,
        98
    };

    private static final DestinationAudioFormat DESTINATION_AUDIO_FORMAT = new DestinationAudioFormat (new int []
    {
        16
    }, 44100, false);


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public AkaiMPC5000Creator (final INotifier notifier)
    {
        super ("Akai MPC5000", "MPC5000", notifier, new AkaiMPC5000CreatorUI ("MPC5000"));
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final List<ISampleZone> sampleZones = new ArrayList<> ();
        for (final IGroup group: multisampleSource.getNonEmptyGroups (true))
            sampleZones.addAll (group.getSampleZones ());
        if (sampleZones.isEmpty ())
            return;

        final String programName = createName (multisampleSource.getName (), "Program");
        createSampleNames (sampleZones);
        this.checkFilters (sampleZones, programName);

        // Store the program and all samples in one folder
        final File programFolder = this.createUniqueFilename (destinationFolder, programName, "");
        safeCreateDirectory (programFolder);

        final boolean isDrumProgram = this.isDrumProgram (sampleZones);
        final List<ISampleZone> writtenZones = new ArrayList<> ();
        final List<AkaiMPC5000Pad> pads = isDrumProgram ? this.createPads (sampleZones, programName, writtenZones) : this.createKeygroups (sampleZones, programName, writtenZones);

        final File programFile = new File (programFolder, programName + (isDrumProgram ? ENDING_DRUM_PROGRAM : ENDING_KEYGROUP_PROGRAM));
        this.notifier.log ("IDS_NOTIFY_STORING", programFile.getAbsolutePath ());
        Files.write (programFile.toPath (), new AkaiMPC5000Program (!isDrumProgram, pads).createContent ());

        // The samples are trimmed to the start and end of the zones since the program cannot store
        // them
        this.writeSamples (programFolder, multisampleSource, writtenZones, ".wav", DESTINATION_AUDIO_FORMAT, true);
        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    protected void additionalProcessing (final IMultisampleSource multisampleSource, final ISampleZone zone, final WaveFile wavFile)
    {
        super.additionalProcessing (multisampleSource, zone, wavFile);

        // The loops are always read from the sample chunk. The tuning is stored in the program,
        // therefore the pitch fraction is not set
        updateSampleChunk (zone, wavFile);
        wavFile.getSampleChunk ().setPitch (getRootKey (zone), 0);
    }


    /**
     * Check if a drum program should be created.
     *
     * @param sampleZones The zones to store
     * @return True to create a drum program otherwise a keygroup program
     */
    private boolean isDrumProgram (final List<ISampleZone> sampleZones)
    {
        final ProgramType programType = this.settingsConfiguration.getProgramType ();
        if (programType != ProgramType.AUTOMATIC)
            return programType == ProgramType.DRUM;

        final Set<Integer> keys = new HashSet<> ();
        for (final ISampleZone zone: sampleZones)
        {
            if (getKeyLow (zone) != getKeyHigh (zone))
                return false;
            keys.add (Integer.valueOf (getKeyLow (zone)));
        }
        return keys.size () <= AkaiMPC5000Program.NUMBER_OF_PADS;
    }


    /**
     * Create the keygroups of a keygroup program. Zones share a keygroup if they have the same key
     * range and the same parameters which are only available once for each keygroup. All others are
     * put into additional keygroups which overlap.
     *
     * @param sampleZones The zones to store
     * @param programName The name of the program for logging
     * @param writtenZones Where to add the zones which are used
     * @return The keygroups
     */
    private List<AkaiMPC5000Pad> createKeygroups (final List<ISampleZone> sampleZones, final String programName, final List<ISampleZone> writtenZones)
    {
        final Map<KeyRange, List<ISampleZone>> zonesByRange = new LinkedHashMap<> ();
        for (final ISampleZone zone: sampleZones)
            zonesByRange.computeIfAbsent (new KeyRange (getKeyLow (zone), getKeyHigh (zone)), _ -> new ArrayList<> ()).add (zone);
        final List<KeyRange> ranges = new ArrayList<> (zonesByRange.keySet ());
        ranges.sort (Comparator.comparingInt (KeyRange::low).thenComparingInt (KeyRange::high));

        final double gainOffset = getGainOffset (sampleZones);
        List<AkaiMPC5000Pad> keygroups = new ArrayList<> ();
        List<List<ISampleZone>> keygroupZones = new ArrayList<> ();
        int numberOfDroppedZones = 0;
        for (final KeyRange range: ranges)
        {
            final List<ISampleZone> zones = zonesByRange.get (range);
            final List<List<ISampleZone>> layerSets = createLayerSets (zones, true);
            numberOfDroppedZones += zones.size () - countZones (layerSets);
            for (final List<ISampleZone> layerSet: layerSets)
            {
                final List<AkaiMPC5000Layer> layers = new ArrayList<> ();
                for (final ISampleZone zone: layerSet)
                    layers.add (createLayer (zone, zone.getTuning (), true, gainOffset));
                keygroups.add (createPad (range, layerSet, layers, true));
                keygroupZones.add (layerSet);
            }
        }
        this.logDroppedZones (programName, numberOfDroppedZones);

        final int maxKeygroups = AkaiMPC5000Program.MAX_KEYGROUPS;
        if (keygroups.size () > maxKeygroups)
        {
            this.notifier.logError ("IDS_MPC5000_TOO_MANY_KEYGROUPS", programName, Integer.toString (keygroups.size ()), Integer.toString (maxKeygroups));
            keygroups = keygroups.subList (0, maxKeygroups);
            keygroupZones = keygroupZones.subList (0, maxKeygroups);
        }
        for (final List<ISampleZone> zones: keygroupZones)
            writtenZones.addAll (zones);
        return keygroups;
    }


    /**
     * Create the pads of a drum program. Each key is mapped to the pad which has this note in a new
     * program. If there is none, an unused pad is assigned to the key.
     *
     * @param sampleZones The zones to store
     * @param programName The name of the program for logging
     * @param writtenZones Where to add the zones which are used
     * @return The 64 pads
     */
    private List<AkaiMPC5000Pad> createPads (final List<ISampleZone> sampleZones, final String programName, final List<ISampleZone> writtenZones)
    {
        final Set<Integer> keys = new TreeSet<> ();
        for (final ISampleZone zone: sampleZones)
            for (int key = getKeyLow (zone); key <= getKeyHigh (zone); key++)
                keys.add (Integer.valueOf (key));
        List<Integer> padKeys = new ArrayList<> (keys);
        final int numberOfPads = AkaiMPC5000Program.NUMBER_OF_PADS;
        if (padKeys.size () > numberOfPads)
        {
            this.notifier.logError ("IDS_MPC5000_TOO_MANY_KEYS", programName, Integer.toString (padKeys.size ()), Integer.toString (numberOfPads));
            padKeys = padKeys.subList (0, numberOfPads);
        }

        final double gainOffset = getGainOffset (sampleZones);
        final int [] notes = assignNotes (padKeys);
        final Set<ISampleZone> usedZones = Collections.newSetFromMap (new IdentityHashMap<> ());
        final List<AkaiMPC5000Pad> pads = new ArrayList<> ();
        int numberOfDroppedZones = 0;
        for (final int note: notes)
        {
            final List<ISampleZone> zones = new ArrayList<> ();
            if (padKeys.contains (Integer.valueOf (note)))
                for (final ISampleZone zone: sampleZones)
                    if (note >= getKeyLow (zone) && note <= getKeyHigh (zone))
                        zones.add (zone);
            if (zones.isEmpty ())
            {
                pads.add (AkaiMPC5000Pad.createUnused (note, note));
                continue;
            }

            // The parameters of the pad are taken from the first zone
            final List<ISampleZone> layerSet = createLayerSets (zones, false).get (0);
            numberOfDroppedZones += zones.size () - layerSet.size ();
            final List<AkaiMPC5000Layer> layers = new ArrayList<> ();
            for (final ISampleZone zone: layerSet)
            {
                // A pad always plays the original pitch of the sample
                final double tuning = zone.getTuning () + zone.getKeyTracking () * (note - getRootKey (zone));
                layers.add (createLayer (zone, tuning, false, gainOffset));
                if (usedZones.add (zone))
                    writtenZones.add (zone);
            }
            pads.add (createPad (new KeyRange (note, note), layerSet, layers, false));
        }
        this.logDroppedZones (programName, numberOfDroppedZones);
        return pads;
    }


    /**
     * Assign the notes to the pads.
     *
     * @param keys The keys which need to be played by a pad, up to 64
     * @return The notes of the 64 pads, each one is used only once
     */
    private static int [] assignNotes (final List<Integer> keys)
    {
        final int [] notes = PAD_NOTES.clone ();
        final Set<Integer> missingKeys = new TreeSet<> (keys);
        for (final int note: notes)
            missingKeys.remove (Integer.valueOf (note));

        int padIndex = 0;
        for (final Integer key: missingKeys)
        {
            while (keys.contains (Integer.valueOf (notes[padIndex])))
                padIndex++;
            notes[padIndex] = key.intValue ();
            padIndex++;
        }
        return notes;
    }


    /**
     * Distribute zones with the same key range to sets of up to 4 layers. The layers of a set are
     * either selected by the velocity (overlapping ones play at the same time) or they are played
     * one after the other respectively randomly. Both cannot be combined: in this case only the
     * first sample of each velocity range is used.
     *
     * @param zones The zones
     * @param checkParameters True if zones with different parameters need to be put in different
     *            sets
     * @return The sets, not empty if there is at least one zone
     */
    private static List<List<ISampleZone>> createLayerSets (final List<ISampleZone> zones, final boolean checkParameters)
    {
        final List<ISampleZone> velocityZones = new ArrayList<> ();
        final List<ISampleZone> sequenceZones = new ArrayList<> ();
        for (final ISampleZone zone: zones)
            (zone.getPlayLogic () == PlayLogic.ALWAYS ? velocityZones : sequenceZones).add (zone);
        sequenceZones.sort (Comparator.comparingInt (ISampleZone::getSequencePosition));

        final List<List<ISampleZone>> layerSets = new ArrayList<> ();
        if (isPureSequence (sequenceZones))
            layerSets.add (new ArrayList<> (sequenceZones.subList (0, Math.min (sequenceZones.size (), AkaiMPC5000Pad.NUMBER_OF_LAYERS))));
        else
            for (final ISampleZone zone: sequenceZones)
                if (velocityZones.stream ().noneMatch (other -> other.getPlayLogic () != PlayLogic.ALWAYS && hasOverlappingVelocity (zone, other)))
                    velocityZones.add (zone);

        for (final ISampleZone zone: velocityZones)
        {
            List<ISampleZone> matchingSet = null;
            for (final List<ISampleZone> layerSet: layerSets)
                if (layerSet.size () < AkaiMPC5000Pad.NUMBER_OF_LAYERS && !isPureSequence (layerSet) && (!checkParameters || PadParameters.create (zone, true).equals (PadParameters.create (layerSet.get (0), true))))
                {
                    matchingSet = layerSet;
                    break;
                }
            if (matchingSet == null)
            {
                matchingSet = new ArrayList<> ();
                layerSets.add (matchingSet);
            }
            matchingSet.add (zone);
        }
        return layerSets;
    }


    /**
     * Check if all zones are played one after the other or randomly with each velocity.
     *
     * @param zones The zones
     * @return True if there is at least one zone and all match
     */
    private static boolean isPureSequence (final List<ISampleZone> zones)
    {
        if (zones.isEmpty ())
            return false;
        final PlayLogic playLogic = zones.get (0).getPlayLogic ();
        for (final ISampleZone zone: zones)
            if (zone.getPlayLogic () == PlayLogic.ALWAYS || zone.getPlayLogic () != playLogic || getVelocityLow (zone) > 0 || getVelocityHigh (zone) < 127)
                return false;
        return true;
    }


    private static boolean hasOverlappingVelocity (final ISampleZone zone1, final ISampleZone zone2)
    {
        return getVelocityLow (zone1) <= getVelocityHigh (zone2) && getVelocityLow (zone2) <= getVelocityHigh (zone1);
    }


    private static int countZones (final List<List<ISampleZone>> layerSets)
    {
        int count = 0;
        for (final List<ISampleZone> layerSet: layerSets)
            count += layerSet.size ();
        return count;
    }


    /**
     * Create a pad or keygroup.
     *
     * @param range The key range
     * @param zones The zones of the layers, the parameters are taken from the first one
     * @param layers The layers
     * @param isKeygroup True if it is a keygroup otherwise a pad
     * @return The pad
     */
    private static AkaiMPC5000Pad createPad (final KeyRange range, final List<ISampleZone> zones, final List<AkaiMPC5000Layer> layers, final boolean isKeygroup)
    {
        int zonePlay = AkaiMPC5000Pad.ZONE_PLAY_VELOCITY;
        if (zones.size () > 1 && isPureSequence (zones))
            zonePlay = zones.get (0).getPlayLogic () == PlayLogic.RANDOM ? AkaiMPC5000Pad.ZONE_PLAY_RANDOM : AkaiMPC5000Pad.ZONE_PLAY_CYCLE;

        final PadParameters parameters = PadParameters.create (zones.get (0), isKeygroup);
        return new AkaiMPC5000Pad (range.low (), range.high (), zonePlay, parameters.muteGroup (), layers, parameters.velocityToLevel (), parameters.amplitudeEnvelope (), parameters.filter (), parameters.lfo ());
    }


    /**
     * Create a layer from a zone.
     *
     * @param zone The zone
     * @param tuning The tuning in semitones
     * @param isKeygroup True if it is the layer of a keygroup otherwise of a pad
     * @param gainOffset The offset to add to the gain
     * @return The layer
     */
    private static AkaiMPC5000Layer createLayer (final ISampleZone zone, final double tuning, final boolean isKeygroup, final double gainOffset)
    {
        final double level = Math.clamp (MathUtils.dBToDouble (zone.getGain () + gainOffset), 0, 1);
        final double panning = Math.clamp ((zone.getPanning () + 1.0) / 2.0, 0, 1);
        return new AkaiMPC5000Layer (zone.getName (), getVelocityLow (zone), getVelocityHigh (zone), zone.isOneShot (), Math.clamp (tuning, -MAX_TUNING, MAX_TUNING), level, panning, isKeygroup && zone.getKeyTracking () > 0, isKeygroup ? getRootKey (zone) : -1);
    }


    /**
     * The maximum level of a layer is 0dB. If there are louder zones, all are lowered to keep the
     * balance.
     *
     * @param zones The zones
     * @return The offset in dB, 0 or negative
     */
    private static double getGainOffset (final List<ISampleZone> zones)
    {
        double maximumGain = 0;
        for (final ISampleZone zone: zones)
            maximumGain = Math.max (maximumGain, zone.getGain ());
        return -maximumGain;
    }


    /**
     * Log an error if there are filters which are not supported.
     *
     * @param zones The zones to check
     * @param programName The name of the program
     */
    private void checkFilters (final List<ISampleZone> zones, final String programName)
    {
        for (final ISampleZone zone: zones)
        {
            final Optional<IFilter> filter = zone.getFilter ();
            if (filter.isPresent () && filter.get ().getType () != FilterType.LOW_PASS)
            {
                this.notifier.logError ("IDS_MPC5000_FILTER_NOT_SUPPORTED", programName);
                return;
            }
        }
    }


    private void logDroppedZones (final String programName, final int numberOfDroppedZones)
    {
        if (numberOfDroppedZones > 0)
            this.notifier.logError ("IDS_MPC5000_DROPPED_LAYERS", programName, Integer.toString (numberOfDroppedZones));
    }


    private static int getKeyLow (final ISampleZone zone)
    {
        return Math.clamp (zone.getKeyLow (), 0, 127);
    }


    private static int getKeyHigh (final ISampleZone zone)
    {
        return Math.clamp (limitToDefault (zone.getKeyHigh (), 127), getKeyLow (zone), 127);
    }


    private static int getVelocityLow (final ISampleZone zone)
    {
        // 1 is the lowest velocity which can be played but the default of the MPC5000 is 0
        final int velocityLow = Math.clamp (zone.getVelocityLow (), 0, 127);
        return velocityLow == 1 ? 0 : velocityLow;
    }


    private static int getVelocityHigh (final ISampleZone zone)
    {
        return Math.clamp (limitToDefault (zone.getVelocityHigh (), 127), getVelocityLow (zone), 127);
    }


    private static int getRootKey (final ISampleZone zone)
    {
        return zone.getKeyRoot () < 0 ? getKeyLow (zone) : Math.min (zone.getKeyRoot (), 127);
    }


    /**
     * Set unique and short sample names to all zones. Zones which play the same part of a sample
     * share the name.
     *
     * @param sampleZones The sample zones
     */
    private static void createSampleNames (final List<ISampleZone> sampleZones)
    {
        new SampleNames ().createUniqueNames (sampleZones, true);

        final Map<String, String> names = new HashMap<> ();
        final Set<String> usedNames = new HashSet<> ();
        for (final ISampleZone zone: sampleZones)
            zone.setName (names.computeIfAbsent (zone.getName (), name -> createUniqueName (createName (name, "Sample"), usedNames)));
    }


    /**
     * Create a name which is not yet in use by adding a number to the given name. The file systems
     * are case-insensitive, therefore the names are compared in upper case.
     *
     * @param baseName The name, maximum 16 characters
     * @param usedNames The upper case names which are already in use, the new name is added
     * @return The unique name, maximum 16 characters
     */
    private static String createUniqueName (final String baseName, final Set<String> usedNames)
    {
        String name = baseName;
        for (int counter = 2; usedNames.contains (name.toUpperCase (Locale.US)); counter++)
        {
            final String suffix = "_" + counter;
            name = baseName.substring (0, Math.min (baseName.length (), MAX_NAME_LENGTH - suffix.length ())).trim () + suffix;
        }
        usedNames.add (name.toUpperCase (Locale.US));
        return name;
    }


    /**
     * Create a name which can be used as a file name and in the program: only ASCII characters and
     * limited to 16 characters.
     *
     * @param name The name
     * @param defaultName The name to use if the given name is empty
     * @return The name
     */
    private static String createName (final String name, final String defaultName)
    {
        final String asciiName = SafeFileNames.create (name).replaceAll ("[^\\x20-\\x7E]", "_");
        final String result = asciiName.substring (0, Math.min (asciiName.length (), MAX_NAME_LENGTH)).trim ();
        return result.isEmpty () ? defaultName : result;
    }


    /**
     * A range of keys.
     *
     * @param low The lowest key
     * @param high The highest key
     */
    private record KeyRange (int low, int high)
    {
        // Intentionally empty
    }


    /**
     * The parameters which exist only once for all layers of a pad or keygroup.
     *
     * @param muteGroup The mute group: 0 = Off, 1 to 32
     * @param velocityToLevel The modulation of the level by the velocity
     * @param amplitudeEnvelope The amplitude envelope
     * @param filter The filter
     * @param lfo The LFO
     */
    private record PadParameters (int muteGroup, double velocityToLevel, AkaiMPC5000Envelope amplitudeEnvelope, AkaiMPC5000Filter filter, AkaiMPC5000Lfo lfo)
    {
        /**
         * Get the parameters of a zone.
         *
         * @param zone The zone
         * @param isKeygroup True if it is a zone of a keygroup otherwise of a pad
         * @return The parameters
         */
        static PadParameters create (final ISampleZone zone, final boolean isKeygroup)
        {
            final double velocityToLevel = Math.clamp (zone.getAmplitudeVelocityModulator ().getDepth (), 0.0, 1.0);
            final AkaiMPC5000Envelope amplitudeEnvelope = createEnvelope (zone.getAmplitudeEnvelopeModulator ().getSource (), zone.isOneShot ());
            return new PadParameters (Math.clamp (zone.getExclusiveGroup (), 0, MAX_MUTE_GROUP), velocityToLevel, amplitudeEnvelope, createFilter (zone), createLfo (zone, isKeygroup));
        }


        private static boolean hasLowPass (final ISampleZone zone)
        {
            final Optional<IFilter> filter = zone.getFilter ();
            return filter.isPresent () && filter.get ().getType () == FilterType.LOW_PASS;
        }


        private static AkaiMPC5000Filter createFilter (final ISampleZone zone)
        {
            if (!hasLowPass (zone))
                return AkaiMPC5000Filter.DEFAULT;

            final IFilter filter = zone.getFilter ().get ();
            // The filter is always active, it has no effect if it is fully opened
            final double cutoff = filter.getCutoff () < IFilter.MAX_FREQUENCY ? MathUtils.normalizeCutoff (filter.getCutoff ()) : 1;
            final double resonance = Math.clamp (filter.getResonance (), 0.0, 1.0);
            final double velocityToCutoff = filter.getCutoffVelocityModulator ().getDepth ();
            final double envelopeAmount = filter.getCutoffEnvelopeModulator ().getDepth ();
            final AkaiMPC5000Envelope envelope = envelopeAmount == 0 ? AkaiMPC5000Envelope.DEFAULT : createEnvelope (filter.getCutoffEnvelopeModulator ().getSource (), false);
            return new AkaiMPC5000Filter (AkaiMPC5000Filter.TYPE_LOW_PASS, AkaiMPC5000Filter.getSlope (filter.getPoles ()), cutoff, resonance, velocityToCutoff, envelopeAmount, envelope);
        }


        /**
         * Create the LFO. There is only one for all destinations, the settings are taken from the
         * strongest modulation.
         *
         * @param zone The zone
         * @param isKeygroup True if it is a zone of a keygroup. Only these support the modulation
         *            wheel, a pad only gets the part which is always active
         * @return The LFO
         */
        private static AkaiMPC5000Lfo createLfo (final ISampleZone zone, final boolean isKeygroup)
        {
            final Optional<ILfo> lfoOpt = MPCLfo.getLfo (zone);
            if (lfoOpt.isEmpty ())
                return AkaiMPC5000Lfo.DEFAULT;

            final double pitch = MPCLfo.getAmount (zone.getPitchLfoModulator (), MPCLfo.PITCH_SCALE);
            final double level = MPCLfo.getAmount (zone.getAmplitudeLfoModulator (), MPCLfo.VOLUME_SCALE);
            final boolean hasLowPass = hasLowPass (zone);
            final double cutoff = hasLowPass ? MPCLfo.getCutoffAmount (zone) : 0;

            // The modulation wheel setting is used for all destinations as well
            final double wheelShare;
            if (pitch >= level && pitch >= cutoff)
                wheelShare = getWheelShare (zone.getPitchLfoModulator ());
            else if (level >= cutoff)
                wheelShare = getWheelShare (zone.getAmplitudeLfoModulator ());
            else
                wheelShare = getWheelShare (zone.getFilter ().get ().getCutoffLfoModulator ());
            final double scale = isKeygroup ? 1 : 1 - wheelShare;
            if (scale * Math.max (pitch, Math.max (level, cutoff)) <= 0)
                return AkaiMPC5000Lfo.DEFAULT;

            final ILfo lfo = lfoOpt.get ();
            final LfoWaveform waveform = lfo.getWaveform ();
            final double shape = waveform == LfoWaveform.SAWTOOTH_UP ? 1 : 0;
            return new AkaiMPC5000Lfo (AkaiMPC5000Lfo.getWaveformIndex (waveform), shape, MPCLfo.hertzToRate (lfo.getRate ()), 0, pitch * scale, cutoff * scale, level * scale, 0, isKeygroup ? wheelShare : 0);
        }


        private static double getWheelShare (final ILfoModulator modulator)
        {
            final double wheelDepth = modulator.getDepthModWheelModulator ().getDepth ();
            final double maximumDepth = modulator.getDepth () + wheelDepth;
            return maximumDepth == 0 ? 0 : Math.clamp (wheelDepth / maximumDepth, 0.0, 1.0);
        }


        private static AkaiMPC5000Envelope createEnvelope (final IEnvelope envelope, final boolean isOneShot)
        {
            final double delay = toNormalizedTime (envelope.getDelayTime ());
            final double attack = toNormalizedTime (envelope.getAttackTime ());
            // Only the start has an effect if the sample is always played up to its end
            if (isOneShot)
                return new AkaiMPC5000Envelope (delay, attack, 0, 1, 1, AkaiMPC5000Envelope.DEFAULT.release ());
            final double sustainLevel = envelope.getSustainLevel () < 0 ? 1 : Math.min (envelope.getSustainLevel (), 1);
            return new AkaiMPC5000Envelope (delay, attack, toNormalizedTime (envelope.getDecayTime ()), sustainLevel, 1, toNormalizedTime (envelope.getReleaseTime ()));
        }


        private static double toNormalizedTime (final double seconds)
        {
            // The curve of the MPC5000 is not known, therefore the one of the other Akai samplers
            // is used
            return seconds <= 0 ? 0 : AkaiEnvelopeTime.fromSecondsS5000 (seconds) / 100.0;
        }
    }
}
