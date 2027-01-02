// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Reads the samples and settings of Sampler and Drum Machine devices. Used by presets and projects.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigSamplerReader
{
    /** The fields of the mixer of a pad. */
    private static final int    PAD_MIXER      = 0x825;
    private static final int    MIXER_VOLUME   = 0x821;
    private static final int    MIXER_PANORAMA = 0x822;
    private static final int    MIXER_MUTE     = 0x823;
    private static final double TOLERANCE      = 0.0001;

    private final INotifier     notifier;
    private final ISampleLoader sampleLoader;


    /**
     * Loads the audio of a sample.
     */
    public interface ISampleLoader
    {
        /**
         * Load the audio.
         *
         * @param audioFile The description of the audio file
         * @return The sample data
         * @throws IOException Could not load the audio
         */
        ISampleData load (BitwigObject audioFile) throws IOException;
    }


    /**
     * The modulations of a Sampler.
     *
     * @param amount The amount in semitones
     * @param parameters The parameters of the envelope
     */
    private record Modulation (double amount, BitwigParameters parameters)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param sampleLoader Loads the samples
     */
    public BitwigSamplerReader (final INotifier notifier, final ISampleLoader sampleLoader)
    {
        this.notifier = notifier;
        this.sampleLoader = sampleLoader;
    }


    /**
     * Check if an object is a Sampler.
     *
     * @param object The object to check
     * @return True if it is a Sampler
     */
    public static boolean isSampler (final BitwigObject object)
    {
        return object.getClassID () == BitwigTag.CLASS_DEVICE && BitwigTag.DEVICE_SAMPLER.equals (object.getString (BitwigTag.DEVICE_ID));
    }


    /**
     * Check if an object is a Drum Machine.
     *
     * @param object The object to check
     * @return True if it is a Drum Machine
     */
    public static boolean isDrumMachine (final BitwigObject object)
    {
        return object.getClassID () == BitwigTag.CLASS_DEVICE && BitwigTag.DEVICE_DRUM_MACHINE.equals (object.getString (BitwigTag.DEVICE_ID));
    }


    /**
     * Read a Drum Machine. Each pad which contains a Sampler becomes a group.
     *
     * @param drumMachine The device
     * @return The groups, empty if there are no samples
     */
    public List<IGroup> readDrumMachine (final BitwigObject drumMachine)
    {
        final List<IGroup> groups = new ArrayList<> ();
        final BitwigObject pads = new BitwigParameters (drumMachine, BitwigTag.DEVICE_CONTENTS).get (BitwigTag.PARAM_DRUM_PADS);
        if (pads == null)
            return groups;

        for (final BitwigObject pad: pads.getObjects (BitwigTag.DRUM_PAD_LIST))
        {
            final int note = pad.getInteger (BitwigTag.DRUM_PAD_NOTE, -1);
            final BitwigObject chain = pad.getObject (BitwigTag.DRUM_PAD_CHAIN);
            if (note < 0 || note > 127 || chain == null)
                continue;
            if (isMuted (pad))
            {
                this.notifier.logError ("IDS_BITWIG_MUTED_PAD", Integer.toString (note));
                continue;
            }
            for (final BitwigObject device: chain.getObjects (BitwigTag.CHAIN_DEVICES))
                if (device != null && isSampler (device))
                {
                    final IGroup group = this.readPad (pad, device, note);
                    if (!group.getSampleZones ().isEmpty ())
                        groups.add (group);
                }
        }
        this.readChokes (pads, groups);
        return groups;
    }


    /**
     * Set the exclusive groups of all pads which stop each other.
     *
     * @param pads The object with the pads
     * @param groups The groups, each one contains the zones of a pad
     */
    private void readChokes (final BitwigObject pads, final List<IGroup> groups)
    {
        // The exclusive group by the note of the pad
        final Map<Integer, Integer> exclusiveGroups = new HashMap<> ();
        final Set<List<Integer>> chokes = new HashSet<> ();
        int nextGroup = 1;
        for (final BitwigObject choke: pads.getObjects (BitwigTag.DRUM_CHOKE_LIST))
        {
            final Integer source = Integer.valueOf (choke.getInteger (BitwigTag.CHOKE_SOURCE, -1));
            final Integer target = Integer.valueOf (choke.getInteger (BitwigTag.CHOKE_TARGET, -1));
            // Ignore pads without a sound
            if (source.equals (target) || !hasPad (groups, source) || !hasPad (groups, target))
                continue;
            chokes.add (List.of (source, target));
            final Integer sourceGroup = exclusiveGroups.get (source);
            final Integer targetGroup = exclusiveGroups.get (target);
            if (sourceGroup == null && targetGroup == null)
            {
                exclusiveGroups.put (source, Integer.valueOf (nextGroup));
                exclusiveGroups.put (target, Integer.valueOf (nextGroup));
                nextGroup++;
            }
            else if (sourceGroup == null)
                exclusiveGroups.put (source, targetGroup);
            else
            {
                exclusiveGroups.put (target, sourceGroup);
                if (targetGroup != null)
                    exclusiveGroups.replaceAll ((_, group) -> group.equals (targetGroup) ? sourceGroup : group);
            }
        }
        if (chokes.isEmpty ())
            return;

        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                zone.setExclusiveGroup (exclusiveGroups.getOrDefault (Integer.valueOf (zone.getKeyLow ()), Integer.valueOf (0)).intValue ());

        // All members of an exclusive group stop each other
        for (final Map.Entry<Integer, Integer> source: exclusiveGroups.entrySet ())
            for (final Map.Entry<Integer, Integer> target: exclusiveGroups.entrySet ())
                if (!source.getKey ().equals (target.getKey ()) && source.getValue ().equals (target.getValue ()) && !chokes.contains (List.of (source.getKey (), target.getKey ())))
                {
                    this.notifier.logError ("IDS_BITWIG_CHOKES_IN_BOTH_DIRECTIONS");
                    return;
                }
    }


    private static boolean hasPad (final List<IGroup> groups, final Integer note)
    {
        return groups.stream ().anyMatch (group -> group.getSampleZones ().getFirst ().getKeyLow () == note.intValue ());
    }


    private IGroup readPad (final BitwigObject pad, final BitwigObject sampler, final int note)
    {
        final IGroup padGroup = new DefaultGroup ();
        final double gain = BitwigUnits.levelToGain (getMixerValue (pad, MIXER_VOLUME, 1));
        final double panorama = getMixerValue (pad, MIXER_PANORAMA, 0);
        for (final IGroup group: this.readSampler (sampler))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                // The Sampler receives the note of the pad
                if (zone.getKeyLow () > note || zone.getKeyHigh () < note)
                    continue;
                // Keep the pitch of the pad but with full key tracking, since many formats do not
                // support anything else
                final double transposition = (note - zone.getKeyRoot ()) * zone.getKeyTracking ();
                final int semitones = Math.clamp (Math.round (transposition), note - 127, note);
                zone.setKeyRoot (note - semitones);
                zone.setTuning (zone.getTuning () + transposition - semitones);
                zone.setKeyTracking (1);
                zone.setKeyLow (note);
                zone.setKeyHigh (note);
                zone.setNoteCrossfadeLow (0);
                zone.setNoteCrossfadeHigh (0);
                zone.setGain (zone.getGain () + gain);
                zone.setPanning (Math.clamp (zone.getPanning () + panorama, -1, 1));
                padGroup.addSampleZone (zone);
            }
        final String name = sampler.getString (BitwigTag.DEVICE_PRESET_NAME);
        if (!name.isBlank ())
            padGroup.setName (name);
        else if (!padGroup.getSampleZones ().isEmpty ())
            padGroup.setName (padGroup.getSampleZones ().getFirst ().getName ());
        return padGroup;
    }


    private static boolean isMuted (final BitwigObject pad)
    {
        final BitwigObject mixer = pad.getObject (PAD_MIXER);
        final BitwigObject parameter = mixer == null ? null : mixer.getObject (MIXER_MUTE);
        return parameter != null && parameter.getBoolean (BitwigTag.VALUE_BOOLEAN, false);
    }


    private static double getMixerValue (final BitwigObject pad, final int fieldID, final double defaultValue)
    {
        final BitwigObject mixer = pad.getObject (PAD_MIXER);
        final BitwigObject parameter = mixer == null ? null : mixer.getObject (fieldID);
        return parameter == null ? defaultValue : parameter.getDouble (BitwigTag.VALUE_DOUBLE, defaultValue);
    }


    /**
     * Read a Sampler.
     *
     * @param sampler The device
     * @return The groups, empty if there are no samples
     */
    public List<IGroup> readSampler (final BitwigObject sampler)
    {
        final BitwigParameters parameters = new BitwigParameters (sampler, BitwigTag.DEVICE_CONTENTS);
        final BitwigObject sampleParameter = parameters.get (BitwigTag.PARAM_SAMPLE);
        final BitwigObject content = sampleParameter == null ? null : sampleParameter.getObject (BitwigTag.SAMPLER_CONTENT);
        final List<IGroup> groups = new ArrayList<> ();
        if (content == null)
            return groups;

        final String name = sampler.getString (BitwigTag.DEVICE_PRESET_NAME);
        final TreeSet<String> lostSettings = new TreeSet<> ();
        switch (content.getClassID ())
        {
            case BitwigTag.CLASS_SAMPLE:
                final IGroup group = new DefaultGroup ();
                this.readSample (content).ifPresent (group::addSampleZone);
                groups.add (group);
                break;

            case BitwigTag.CLASS_MULTI_SAMPLE:
                this.readMultiSample (content, groups, lostSettings);
                break;

            default:
                this.notifier.logError ("IDS_BITWIG_SAMPLER_CONTENT_NOT_SUPPORTED", name);
                return groups;
        }

        groups.removeIf (group -> group.getSampleZones ().isEmpty ());
        applyParameters (sampler, parameters, groups, lostSettings);
        if (!lostSettings.isEmpty ())
            this.notifier.logError ("IDS_BITWIG_SAMPLER_SETTINGS_NOT_READ", name, String.join (", ", lostSettings));
        return groups;
    }


    /**
     * Get the number of voices of a Sampler.
     *
     * @param sampler The device
     * @return The number of voices, 0 if it is not available
     */
    public static int getPolyphony (final BitwigObject sampler)
    {
        final BitwigParameters parameters = new BitwigParameters (sampler, BitwigTag.DEVICE_CONTENTS);
        final BitwigObject poly = parameters.get (BitwigTag.PARAM_POLY);
        if (poly != null)
            return Math.max (0, poly.getInteger (BitwigTag.POLY_VOICES, 0));

        // Before Bitwig 3
        final BitwigObject mono = parameters.get (BitwigTag.PARAM_MONO);
        if (mono != null && mono.getBoolean (BitwigTag.VALUE_BOOLEAN, false))
            return 1;
        final BitwigObject voiceLimit = parameters.get (BitwigTag.PARAM_VOICE_LIMIT);
        return voiceLimit == null ? 0 : Math.max (0, voiceLimit.getInteger (BitwigTag.VALUE_INTEGER, 0));
    }


    /**
     * Read all zones of a multi-sample.
     *
     * @param multiSample The multi-sample
     * @param groups Where to add the groups
     * @param lostSettings Where to add the names of settings which are not supported
     */
    private void readMultiSample (final BitwigObject multiSample, final List<IGroup> groups, final TreeSet<String> lostSettings)
    {
        for (final BitwigObject groupObject: multiSample.getObjects (BitwigTag.MULTI_SAMPLE_GROUPS))
        {
            final String groupName = groupObject.getString (BitwigTag.GROUP_NAME);
            groups.add (new DefaultGroup (groupName.isBlank () ? "Group " + (groups.size () + 1) : groupName));
        }
        // Additional group for samples which do not belong to a group
        final IGroup defaultGroup = new DefaultGroup ();

        for (final BitwigObject zoneObject: multiSample.getObjects (BitwigTag.MULTI_SAMPLE_ZONES))
        {
            final BitwigObject sample = zoneObject.getObject (BitwigTag.ZONE_SAMPLE);
            final Optional<ISampleZone> optZone = sample == null ? Optional.empty () : this.readSample (sample);
            if (optZone.isEmpty ())
                continue;

            final ISampleZone zone = optZone.get ();
            zone.setKeyLow (zoneObject.getInteger (BitwigTag.ZONE_KEY_LOW, 0));
            zone.setKeyHigh (zoneObject.getInteger (BitwigTag.ZONE_KEY_HIGH, 127));
            zone.setNoteCrossfadeLow (zoneObject.getInteger (BitwigTag.ZONE_KEY_LOW_FADE, 0));
            zone.setNoteCrossfadeHigh (zoneObject.getInteger (BitwigTag.ZONE_KEY_HIGH_FADE, 0));
            zone.setVelocityLow (zoneObject.getInteger (BitwigTag.ZONE_VELOCITY_LOW, 1));
            zone.setVelocityHigh (zoneObject.getInteger (BitwigTag.ZONE_VELOCITY_HIGH, 127));
            zone.setVelocityCrossfadeLow (zoneObject.getInteger (BitwigTag.ZONE_VELOCITY_LOW_FADE, 0));
            zone.setVelocityCrossfadeHigh (zoneObject.getInteger (BitwigTag.ZONE_VELOCITY_HIGH_FADE, 0));
            zone.setPlayLogic (zoneObject.getInteger (BitwigTag.ZONE_LOGIC, 0) == 1 ? PlayLogic.ROUND_ROBIN : PlayLogic.ALWAYS);
            if (zoneObject.getInteger (BitwigTag.ZONE_SELECT_LOW, 0) > 0 || zoneObject.getInteger (BitwigTag.ZONE_SELECT_HIGH, 127) < 127)
                lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_SELECT_RANGES"));

            final int groupIndex = zoneObject.getInteger (BitwigTag.ZONE_GROUP, -1);
            (groupIndex >= 0 && groupIndex < groups.size () ? groups.get (groupIndex) : defaultGroup).addSampleZone (zone);
        }
        groups.add (defaultGroup);
    }


    /**
     * Read a sample with its playback settings.
     *
     * @param sample The sample
     * @return The zone or empty if the audio is not available
     */
    private Optional<ISampleZone> readSample (final BitwigObject sample)
    {
        // Before Bitwig 6.1 the sample contained the file directly
        final BitwigObject source = sample.getObject (BitwigTag.SAMPLE_SOURCE);
        final BitwigObject audioFile = (source == null ? sample : source).getObject (BitwigTag.SAMPLE_AUDIO_FILE);
        if (audioFile == null)
            return Optional.empty ();

        final ISampleData sampleData;
        final double sampleRate;
        try
        {
            sampleData = this.sampleLoader.load (audioFile);
            sampleRate = sampleData.getAudioMetadata ().getSampleRate ();
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_BITWIG_SAMPLE_NOT_FOUND", audioFile.getString (BitwigTag.AUDIO_NAME), ex.getMessage () == null ? ex.getClass ().getSimpleName () : ex.getMessage ().trim ());
            return Optional.empty ();
        }

        final ISampleZone zone = new DefaultSampleZone (FileUtils.getNameWithoutType (audioFile.getString (BitwigTag.AUDIO_NAME)), sampleData);
        zone.setStart (toFrames (sample, BitwigTag.SAMPLE_START, sampleRate));
        zone.setStop (toFrames (sample, BitwigTag.SAMPLE_END, sampleRate));
        zone.setGain (sample.getDouble (BitwigTag.SAMPLE_GAIN, 0));
        zone.setReversed (sample.getBoolean (BitwigTag.SAMPLE_REVERSED, false));
        zone.setKeyRoot (sample.getInteger (BitwigTag.SAMPLE_ROOT_KEY, 60));
        zone.setTuning (sample.getDouble (BitwigTag.SAMPLE_TUNING, 0));
        zone.setKeyTracking (sample.getDouble (BitwigTag.SAMPLE_KEY_TRACKING, 1));

        final int loopMode = sample.getInteger (BitwigTag.SAMPLE_LOOP_MODE, 0);
        if (loopMode > 0)
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setType (loopMode == 2 ? LoopType.ALTERNATING : LoopType.FORWARDS);
            loop.setStart (toFrames (sample, BitwigTag.SAMPLE_LOOP_START, sampleRate));
            loop.setEnd (toFrames (sample, BitwigTag.SAMPLE_LOOP_END, sampleRate));
            loop.setCrossfade (sample.getDouble (BitwigTag.SAMPLE_LOOP_FADE, 0));
            loop.setLoopUntilRelease (sample.getInteger (BitwigTag.SAMPLE_LOOP_RELEASE, 0) > 0);
            zone.addLoop (loop);
        }

        try
        {
            sampleData.addZoneData (zone, false, false);
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ex);
        }
        return Optional.of (zone);
    }


    private static int toFrames (final BitwigObject sample, final int fieldID, final double sampleRate)
    {
        final double seconds = sample.getDouble (fieldID, -1);
        return seconds < 0 ? -1 : (int) Math.round (seconds * sampleRate);
    }


    /**
     * Apply the settings of the device, which are identical for all zones.
     *
     * @param sampler The device
     * @param parameters The parameters of the device
     * @param groups The groups with the zones
     * @param lostSettings Where to add the names of settings which are not supported
     */
    private static void applyParameters (final BitwigObject sampler, final BitwigParameters parameters, final List<IGroup> groups, final TreeSet<String> lostSettings)
    {
        final double gain = BitwigUnits.levelToGain (parameters.getDouble (BitwigTag.PARAM_GAIN, 1)) + BitwigUnits.levelToGain (parameters.getDouble (BitwigTag.PARAM_OUTPUT, 1));
        final double panorama = parameters.getDouble (BitwigTag.PARAM_PANORAMA, 0);
        final double transpose = parameters.getDouble (BitwigTag.PARAM_TRANSPOSE, 0);
        final double velocitySensitivity = parameters.getDouble (BitwigTag.PARAM_VELOCITY_SENSITIVITY, BitwigUnits.FULL_SENSITIVITY);
        if (Math.abs (velocitySensitivity) > BitwigUnits.FULL_SENSITIVITY + TOLERANCE)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_VELOCITY_SENSITIVITY"));
        final double velocityDepth = BitwigUnits.sensitivityToDepth (velocitySensitivity);

        final BitwigObject player = parameters.get (BitwigTag.PARAM_SAMPLE_PLAYER);
        final boolean isOneShot = player != null && player.getInteger (BitwigTag.PLAYER_ONE_SHOT, 0) == 1;
        if (player != null && player.getInteger (BitwigTag.PLAYER_MODE, 0) > 0)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_PLAY_MODE"));

        final BitwigObject filterParameter = parameters.get (BitwigTag.PARAM_FILTER_TYPE);
        final int filterType = filterParameter == null ? BitwigUnits.FILTER_OFF : filterParameter.getInteger (BitwigTag.VALUE_ENUM, BitwigUnits.FILTER_OFF);
        if (filterType == BitwigUnits.FILTER_BELL)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_BELL_FILTER"));

        final Map<String, Modulation> modulations = readModulations (sampler, lostSettings);
        final Modulation pitchModulation = modulations.get (BitwigTag.PARAM_TRANSPOSE);
        final Modulation filterModulation = modulations.get (BitwigTag.PARAM_FILTER_CUTOFF);

        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                zone.setGain (zone.getGain () + gain);
                zone.setPanning (panorama);
                zone.setTuning (zone.getTuning () + transpose);
                zone.setOneShot (isOneShot);
                zone.getAmplitudeVelocityModulator ().setDepth (velocityDepth);
                zone.getAmplitudeEnvelopeModulator ().setSource (BitwigEnvelope.readSampler (parameters));
                applyModulation (zone.getPitchEnvelopeModulator (), pitchModulation);

                final Optional<IFilter> optFilter = BitwigUnits.createFilter (filterType, parameters.getDouble (BitwigTag.PARAM_FILTER_CUTOFF, 0), parameters.getDouble (BitwigTag.PARAM_FILTER_RESONANCE, -1));
                if (optFilter.isEmpty ())
                    continue;
                final IFilter filter = optFilter.get ();
                filter.setCutoffKeyTracking (parameters.getDouble (BitwigTag.PARAM_FILTER_KEY_TRACKING, 0));
                applyModulation (filter.getCutoffEnvelopeModulator (), filterModulation);
                zone.setFilter (filter);
            }
    }


    private static void applyModulation (final IEnvelopeModulator envelopeModulator, final Modulation modulation)
    {
        if (modulation == null)
            return;
        envelopeModulator.setDepth (BitwigUnits.amountToDepth (modulation.amount));
        envelopeModulator.setSource (BitwigEnvelope.readModulator (modulation.parameters));
    }


    /**
     * Read the envelopes which modulate the pitch or the filter cutoff.
     *
     * @param sampler The device
     * @param lostSettings Where to add the names of settings which are not supported
     * @return The modulations by the name of the modulated parameter
     */
    private static Map<String, Modulation> readModulations (final BitwigObject sampler, final TreeSet<String> lostSettings)
    {
        final Map<String, Modulation> modulations = new HashMap<> ();
        final BitwigObject container = sampler.getObject (BitwigTag.DEVICE_MODULATORS);
        if (container == null)
            return modulations;
        for (final BitwigObject modulator: container.getObjects (BitwigTag.MODULATOR_LIST))
        {
            if (modulator == null || !modulator.getBoolean (BitwigTag.IS_ACTIVE, true))
                continue;
            if (!BitwigTag.MODULATOR_ADSR.equals (modulator.getString (BitwigTag.MODULATOR_ID)))
            {
                lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_MODULATORS"));
                continue;
            }

            final BitwigParameters parameters = new BitwigParameters (modulator, BitwigTag.MODULATOR_CONTENTS);
            final BitwigObject targets = parameters.get (BitwigTag.PARAM_ENVELOPE_TARGETS);
            if (targets == null)
                continue;
            for (final BitwigObject target: targets.getObjects (BitwigTag.MODULATION_TARGETS))
            {
                final String path = target.getString (BitwigTag.MODULATION_PATH);
                final String name = path.startsWith (BitwigTag.MODULATION_PATH_PREFIX) ? path.substring (BitwigTag.MODULATION_PATH_PREFIX.length ()) : path;
                final boolean isSupported = BitwigTag.PARAM_TRANSPOSE.equals (name) || BitwigTag.PARAM_FILTER_CUTOFF.equals (name);
                final double amount = target.getDouble (BitwigTag.MODULATION_AMOUNT, 0) * parameters.getDouble ("DEPTH", 1);
                if (Math.abs (amount) < TOLERANCE)
                    continue;
                if (!isSupported || modulations.putIfAbsent (name, new Modulation (amount, parameters)) != null)
                    lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_MODULATORS"));
            }
        }
        return modulations;
    }
}
