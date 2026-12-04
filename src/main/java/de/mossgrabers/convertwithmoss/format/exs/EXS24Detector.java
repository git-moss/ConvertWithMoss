// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.exs;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.settings.MetadataWithSearchHeightSettingsUI;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.Pair;


/**
 * Detects recursively Logic EXS24 files in folders. Files must end with <i>.exs</i>.
 *
 * @author Jürgen Moßgraber
 */
public class EXS24Detector extends AbstractDetector<MetadataWithSearchHeightSettingsUI>
{
    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public EXS24Detector (final INotifier notifier)
    {
        super ("Logic EXS24", "EXS24", notifier, new MetadataWithSearchHeightSettingsUI ("EXS24"), ".exs");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try (final InputStream in = new BufferedInputStream (new FileInputStream (file)))
        {
            return this.readEXSFile (file, in);
        }
        catch (final Exception ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
        }
        return Collections.emptyList ();
    }


    /**
     * Load the EXS file.
     *
     * @param file The EXS24 file
     * @param in The input stream to read from
     * @return The parsed multi-sample source
     * @throws IOException Could not read from the file
     */
    private List<IMultisampleSource> readEXSFile (final File file, final InputStream in) throws IOException
    {
        final EXS24File exs24File = new EXS24File (this.notifier);
        exs24File.read (in);

        if (exs24File.getInstrument () == null)
            return Collections.emptyList ();

        // Fix IDs if not set...
        final List<EXS24Zone> zones = exs24File.getZones ();
        for (int i = 0; i < zones.size (); i++)
        {
            final EXS24Zone zone = zones.get (i);
            if (zone.id <= 0)
                zone.id = i;
        }

        final List<EXS24Sample> samples = exs24File.getSamples ();
        if (samples.isEmpty () && !zones.isEmpty ())
        {
            this.notifier.logError ("IDS_EXS_NO_SAMPLES", Integer.toString (zones.size ()));
            return Collections.emptyList ();
        }

        // A zone references its sample by the index of the sample. A zone without a sample is
        // stored with an index of -1 and plays nothing in Logic, e.g. the zones on the keys without
        // a sound in 'Applause and Laugher' of the Logic library. Only if not a single zone
        // references a sample, the zones are expected to play the samples in their order
        if (zones.stream ().noneMatch (zone -> zone.sampleIndex >= 0))
            for (final EXS24Zone zone: zones)
                zone.sampleIndex = zone.id;
        final long emptyZones = zones.stream ().filter (zone -> zone.sampleIndex < 0).count ();
        if (emptyZones > 0)
            this.notifier.log ("IDS_EXS_EMPTY_ZONES", Long.toString (emptyZones));

        final Optional<IMultisampleSource> multisample = this.createMultisample (file, exs24File);
        if (multisample.isEmpty ())
            return Collections.emptyList ();
        return Collections.singletonList (multisample.get ());
    }


    /**
     * Create a multi-sample from the read EXS information.
     *
     * @param sourceFile The source file
     * @param exs24File The read EXS24 file
     * @return The multi-sample source
     * @throws IOException Could not create a multi-sample
     */
    private Optional<IMultisampleSource> createMultisample (final File sourceFile, final EXS24File exs24File) throws IOException
    {
        final Map<Integer, IGroup> groupsMap = new TreeMap<> ();
        final Map<IGroup, EXS24Group> groupMapping = new HashMap<> ();

        final File parentFile = sourceFile.getParentFile ();
        File previousFolder = null;
        final List<EXS24Sample> exs24Samples = exs24File.getSamples ();
        final Map<Integer, EXS24Group> exs24Groups = exs24File.getGroups ();
        final Map<Integer, Pair<ISampleData, File>> loadedSamples = new HashMap<> ();
        for (final EXS24Zone exs24Zone: exs24File.getZones ())
        {
            if (this.waitForDelivery ())
                return Optional.empty ();

            final Optional<Pair<ISampleZone, File>> zonePair = this.createAndCheckSampleZone (parentFile, previousFolder, exs24Zone, exs24Samples, loadedSamples);
            if (zonePair.isEmpty ())
                continue;
            previousFolder = zonePair.get ().getValue ();

            final ISampleZone zone = zonePair.get ().getKey ();
            zone.setKeyRoot (exs24Zone.key);
            zone.setKeyLow (exs24Zone.keyLow);
            zone.setKeyHigh (exs24Zone.keyHigh);
            zone.setVelocityLow (exs24Zone.velocityRangeOn ? exs24Zone.velocityLow : 0);
            zone.setVelocityHigh (exs24Zone.velocityRangeOn ? exs24Zone.velocityHigh : 127);
            zone.setStart (exs24Zone.sampleStart);
            zone.setStop (exs24Zone.sampleEnd);
            zone.setReversed (exs24Zone.reverse);
            zone.setOneShot (exs24Zone.oneshot);
            zone.setGain (exs24Zone.volumeAdjust);
            // A zone whose 'Pitch' switch is off plays its sample at the same pitch on every key
            zone.setKeyTracking (exs24Zone.pitch ? 1 : 0);

            if (exs24Zone.pitch && (exs24Zone.coarseTuning != 0 || exs24Zone.fineTuning != 0))
                zone.setTuning (exs24Zone.coarseTuning + exs24Zone.fineTuning / 100.0);

            zone.setPanning (Math.clamp (exs24Zone.pan, -50, 50) / 50.0);

            if (exs24Zone.loopOn)
            {
                final ISampleLoop loop = new DefaultSampleLoop ();
                if (exs24Zone.loopDirection > 0)
                    loop.setType (exs24Zone.loopDirection == 1 ? LoopType.BACKWARDS : LoopType.ALTERNATING);
                loop.setLoopUntilRelease (exs24Zone.loopPlayToEndOnRelease);
                loop.setStart (exs24Zone.loopStart);
                loop.setEnd (exs24Zone.loopEnd - 1);
                if (exs24Zone.loopCrossfade != 0)
                {
                    // Existence has been checked above...
                    final EXS24Sample exs24Sample = exs24Samples.get (exs24Zone.sampleIndex);
                    loop.setCrossfadeInSeconds (exs24Zone.loopCrossfade / 1000.0, exs24Sample.sampleRate);
                }
                loop.setTuning (exs24Zone.loopTune / 100.0);
                zone.getLoops ().add (loop);
            }
            // Add group data from exs24Groups
            final IGroup group = getOrCreateGroup (exs24Groups, groupsMap, groupMapping, exs24Zone);

            final EXS24Group exs24Group = groupMapping.get (group);
            if (exs24Group == null || limitByGroupAttributes (exs24Group, zone))
                group.addSampleZone (zone);
            if (exs24Group != null && exs24Group.enableByRoundRobin && exs24Group.roundRobinGroupPos >= -1)
            {
                zone.setPlayLogic (PlayLogic.ROUND_ROBIN);
                // roundRobinGroupPos seems to be -1, 0, 1, ...
                zone.setSequencePosition (exs24Group.roundRobinGroupPos + 2);
            }
        }

        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, FileUtils.getNameWithoutType (sourceFile), new ArrayList<> (groupsMap.values ()));
        applyGlobalParameters (multisampleSource, exs24File);
        return Optional.of (multisampleSource);
    }


    private static IGroup getOrCreateGroup (final Map<Integer, EXS24Group> exs24Groups, final Map<Integer, IGroup> groupsMap, final Map<IGroup, EXS24Group> groupMapping, final EXS24Zone exs24Zone)
    {
        return groupsMap.computeIfAbsent (Integer.valueOf (exs24Zone.groupIndex), key -> {

            final IGroup newGroup = new DefaultGroup ();
            final EXS24Group exs24Group = exs24Groups.get (key);
            if (exs24Group != null)
            {
                groupMapping.put (newGroup, exs24Group);
                newGroup.setName (exs24Group.name.replace ((char) 0, ' '));
                if (exs24Group.releaseTrigger)
                    newGroup.setTrigger (TriggerType.RELEASE);
                // 'Select Group by Note' is a latched key-switch
                if (exs24Group.enableByNote)
                    newGroup.setKeySwitch (exs24Group.enableByNoteValue);

                // Note: these values are additionally flattened into each zone of the group, see
                // limitByGroupAttributes. The group volume is already stored in dB (-96 to +24).
                newGroup.setGain (Math.clamp (exs24Group.volume, -96, 24));
                // The group panning is stored as a signed byte in the range of [-50..50], which is
                // the same encoding as the one of the panning of a zone
                newGroup.setPanning (Math.clamp (exs24Group.pan / 50.0, -1.0, 1.0));
            }
            return newGroup;

        });
    }


    /**
     * Create the zone for one EXS24 zone and look up the sample file it plays.
     *
     * @param parentFile The folder which contains the EXS24 file
     * @param previousFolder The folder in which the previous sample was found, might be null
     * @param exs24Zone The EXS24 zone to convert
     * @param exs24Samples All samples of the EXS24 file
     * @param loadedSamples The samples which were already looked up, indexed by their EXS24 sample
     *            index; a null value marks a sample which could not be found
     * @return The created zone and the folder in which its sample was found, empty if the zone has
     *         no sample or the sample is not available
     * @throws IOException Could not read the sample file
     */
    private Optional<Pair<ISampleZone, File>> createAndCheckSampleZone (final File parentFile, final File previousFolder, final EXS24Zone exs24Zone, final List<EXS24Sample> exs24Samples, final Map<Integer, Pair<ISampleData, File>> loadedSamples) throws IOException
    {
        // An empty zone, which has no sample, has already been reported
        final int sampleIndex = exs24Zone.sampleIndex;
        if (sampleIndex < 0)
            return Optional.empty ();

        if (sampleIndex >= exs24Samples.size ())
        {
            this.notifier.logError ("IDS_EXS_SAMPLE_INDEX_OUT_OF_BOUNDS", Integer.toString (sampleIndex));
            return Optional.empty ();
        }

        final EXS24Sample exs24Sample = exs24Samples.get (sampleIndex);
        if (exs24Sample == null)
        {
            this.notifier.logError ("IDS_EXS_SAMPLE_INDEX_OUT_OF_BOUNDS", Integer.toString (sampleIndex));
            return Optional.empty ();
        }

        // Several zones regularly play the same sample - an instrument with consolidated samples
        // maps all of its zones into one audio file - therefore search and open each sample only
        // once. Otherwise the file is searched for, parsed and, if it is compressed, decoded again
        // for every single zone, which never finishes for an instrument with thousands of zones.
        final Integer sampleKey = Integer.valueOf (sampleIndex);
        if (!loadedSamples.containsKey (sampleKey))
            loadedSamples.put (sampleKey, this.loadSample (parentFile, previousFolder, exs24Sample));
        final Pair<ISampleData, File> loadedSample = loadedSamples.get (sampleKey);
        if (loadedSample == null)
            return Optional.empty ();

        final File sampleFile = loadedSample.getValue ();
        final ISampleZone zone = new DefaultSampleZone (FileUtils.getNameWithoutType (sampleFile), loadedSample.getKey ());
        return Optional.of (new Pair<> (zone, sampleFile.getParentFile ()));
    }


    /**
     * Search for the sample file which belongs to an EXS24 sample and open it.
     *
     * @param parentFile The folder which contains the EXS24 file
     * @param previousFolder The folder in which the previous sample was found, might be null
     * @param exs24Sample The EXS24 sample to look up
     * @return The sample data and the file it was read from, null if the file does not exist
     * @throws IOException Could not read the sample file
     */
    private Pair<ISampleData, File> loadSample (final File parentFile, final File previousFolder, final EXS24Sample exs24Sample) throws IOException
    {
        final int height = this.settingsConfiguration.getDirectorySearchHeight ();
        final File sampleFile = findSampleFile (this.notifier, parentFile, previousFolder, exs24Sample.fileName, height);
        if (sampleFile.exists ())
            return new Pair<> (createSampleData (sampleFile, this.notifier), sampleFile);

        this.notifier.logError ("IDS_NOTIFY_ERR_SAMPLE_DOES_NOT_EXIST", sampleFile.getAbsolutePath ());
        return null;
    }


    private static void applyGlobalParameters (final IMultisampleSource multisampleSource, final EXS24File exs24File)
    {
        applyFilterParameters (multisampleSource, exs24File);
        applyPitchEnvelope (multisampleSource, exs24File);

        // Pitch bend up/down
        final EXS24Parameters parameters = exs24File.getParameters ();
        final Integer pitchBendUp = parameters.get (EXS24Parameters.PITCH_BEND_UP);
        final Integer pitchBendDown = parameters.get (EXS24Parameters.PITCH_BEND_DOWN);
        final int bendUp = pitchBendUp != null ? pitchBendUp.intValue () * 100 : 200;
        int bendDown = -200;
        if (pitchBendDown != null)
            bendDown = pitchBendDown.intValue () == -1 ? -bendUp : pitchBendDown.intValue () * -100;

        // The polyphony is stored as a plain number of voices, 'Mono Legato' is a simple switch.
        // Note: the GLIDE parameter is intentionally not converted, since the mapping of its value
        // to a time in seconds is unknown
        final Integer polyphonyVoices = parameters.get (EXS24Parameters.POLYPHONY_VOICES);
        if (polyphonyVoices != null)
            multisampleSource.setPolyphony (Math.clamp (polyphonyVoices.intValue (), 0, EXS24Parameters.MAX_POLYPHONY_VOICES));
        final Integer monoLegato = parameters.get (EXS24Parameters.MONO_LEGATO);
        if (monoLegato != null && monoLegato.intValue () > 0)
            multisampleSource.setMonophonicLegato (true);

        // The transposition of the instrument in semitones adds to its coarse and fine tuning
        final Integer globalTranspose = parameters.get (EXS24Parameters.TRANSPOSE);
        final int transpose = globalTranspose == null ? 0 : globalTranspose.intValue ();
        final Integer globalCoarseTune = parameters.get (EXS24Parameters.COARSE_TUNE);
        final int coarseTune = globalCoarseTune == null ? 0 : globalCoarseTune.intValue ();
        final Integer globalFineTune = parameters.get (EXS24Parameters.FINE_TUNE);
        final int fineTune = globalFineTune == null ? 0 : globalFineTune.intValue ();
        final double tuneOffset = transpose + coarseTune + fineTune / 100.0;

        final IEnvelope globalAmplitudeEnvelope = createEnvelope (parameters, 1);
        final Integer env1Velocity = parameters.get (EXS24Parameters.ENV1_VEL_SENS);
        final double velocityModulation = env1Velocity == null ? 1 : Math.clamp (env1Velocity.intValue () / -60.0, 0, 1);

        // The volume key-scaling is stored with the same scaling as the filter key-tracking above,
        // which means 1000 = 100%
        final Integer volumeKeyScale = parameters.get (EXS24Parameters.VOLUME_KEYSCALE);
        final double amplitudeKeyTracking = volumeKeyScale == null ? 0 : Math.clamp (volumeKeyScale.intValue () / 1000.0, -1, 1);

        // Random sample selection is a global parameter. If it is enabled one of the matching zones
        // is picked randomly instead of playing all of them
        final Integer randomSampleSelect = parameters.get (EXS24Parameters.RANDOM_SAMPLE_SEL);
        final boolean isRandomSampleSelect = randomSampleSelect != null && randomSampleSelect.intValue () > 0;

        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                zone.setBendUp (bendUp);
                zone.setBendDown (bendDown);
                zone.setTuning (zone.getTuning () + tuneOffset);
                zone.setAmplitudeKeyTracking (amplitudeKeyTracking);

                // An explicitly set round-robin sequence is more specific, do not overwrite it
                if (isRandomSampleSelect && zone.getPlayLogic () == PlayLogic.ALWAYS)
                    zone.setPlayLogic (PlayLogic.RANDOM);

                final IEnvelopeModulator amplitudeModulator = zone.getAmplitudeEnvelopeModulator ();
                amplitudeModulator.setDepth (1.0);
                amplitudeModulator.setSource (globalAmplitudeEnvelope);

                zone.getAmplitudeVelocityModulator ().setDepth (velocityModulation);
            }

        EXSLfo.applyLfos (multisampleSource, exs24File);
    }


    private static void applyPitchEnvelope (final IMultisampleSource multisampleSource, final EXS24File exs24File)
    {
        final Optional<EXSModulator> pitchModulator = exs24File.getModulator (EXSModulator.SOURCE_ENV2, EXSModulator.DESTINATION_PITCH);
        if (pitchModulator.isEmpty ())
            return;

        final int lowValue = pitchModulator.get ().lowValue;
        if (lowValue == 0)
            return;

        final double envelopeMod = Math.clamp (EXSPitchModulationCurve.map (lowValue) / 1200.0, -1.0, 1.0);
        final EXS24Parameters parameters = exs24File.getParameters ();
        final IEnvelope globalPitchEnvelope = createEnvelope (parameters, 2);
        multisampleSource.setGlobalPitchEnvelope (envelopeMod, globalPitchEnvelope);
    }


    private static IEnvelope createEnvelope (final EXS24Parameters parameters, final int envelopeIndex)
    {
        final Integer delay = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_DELAY_START : EXS24Parameters.ENV2_DELAY_START);
        final Integer attack = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_ATK_HI_VEL : EXS24Parameters.ENV2_ATK_HI_VEL);
        final Integer attackLowVelocity = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_ATK_LO_VEL : EXS24Parameters.ENV2_ATK_LO_VEL);
        final Integer hold = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_HOLD : EXS24Parameters.ENV2_HOLD);
        final Integer decay = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_DECAY : EXS24Parameters.ENV2_DECAY);
        final Integer sustain = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_SUSTAIN : EXS24Parameters.ENV2_SUSTAIN);
        final Integer release = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_RELEASE : EXS24Parameters.ENV2_RELEASE);
        final Integer attackCurve = parameters.get (envelopeIndex == 1 ? EXS24Parameters.ENV1_ATK_CURVE : EXS24Parameters.ENV2_ATK_CURVE);

        final IEnvelope envelope = new DefaultEnvelope ();
        envelope.setDelayTime (envelopeTimeToSeconds (delay));
        envelope.setAttackTime (envelopeTimeToSeconds (attack));
        envelope.setHoldTime (envelopeTimeToSeconds (hold));
        envelope.setDecayTime (envelopeTimeToSeconds (decay));
        envelope.setSustainLevel (sustain == null ? 1.0 : sustain.doubleValue () / 127.0);
        envelope.setReleaseTime (envelopeTimeToSeconds (release));
        envelope.setTimeVelocityTracking (convertVelocityToAttack (attack, attackLowVelocity));

        if (attackCurve != null)
        {
            int v = attackCurve.intValue ();
            if (v >= 0xFF00)
                v = v - 0xFF00 - 0x100;
            envelope.setAttackSlope (Math.clamp (v / 99.0, -1, 1));
        }

        return envelope;
    }


    /**
     * Convert the two attack times of an EXS24 envelope into the velocity tracking of the envelope
     * times. EXS24 stores one attack time which is applied at the highest velocity and a second one
     * which is applied at the lowest velocity. Both are raw parameters in the range of [0..127],
     * their difference is therefore normalized by 127. A longer attack at low velocities means that
     * the times are shortened towards higher velocities, which is a positive value in the model.
     * <p>
     * Note that the model scales all times of an envelope while EXS24 only applies this to the
     * attack phase.
     *
     * @param attackHighVelocity The attack time parameter applied at the highest velocity
     * @param attackLowVelocity The attack time parameter applied at the lowest velocity
     * @return The velocity tracking in the range of [-1..1], 0 if there is no tracking
     */
    private static double convertVelocityToAttack (final Integer attackHighVelocity, final Integer attackLowVelocity)
    {
        if (attackHighVelocity == null || attackLowVelocity == null)
            return 0;
        return Math.clamp ((attackLowVelocity.intValue () - attackHighVelocity.intValue ()) / 127.0, -1.0, 1.0);
    }


    /**
     * Convert an EXS24 envelope time parameter to seconds. The parameter ranges from 0 to 127 and
     * maps to a maximum of 10 seconds, but the device applies a fourth-power (not linear) curve, so
     * low values are far shorter than a linear reading suggests. Calibrated against Logic reference
     * instruments (parameter 19 = 5 ms, 27 = 20 ms, 53 = 303 ms, 71 = 977 ms, 94 = 3 s, 127 = 10
     * s), which fit seconds = 10 * (parameter / 127)^4 to within 1 percent. Reading these times
     * linearly made e.g. a 7.5 ms attack come out as 1.65 seconds, so the note faded in too slowly
     * to be heard.
     *
     * @param parameter The raw envelope time parameter (0..127), or null when not present
     * @return The time in seconds
     */
    private static double envelopeTimeToSeconds (final Integer parameter)
    {
        if (parameter == null)
            return 0;
        final double normalized = parameter.doubleValue () / 127.0;
        return 10.0 * normalized * normalized * normalized * normalized;
    }


    private static void applyFilterParameters (final IMultisampleSource multisampleSource, final EXS24File exs24File)
    {
        final EXS24Parameters parameters = exs24File.getParameters ();

        final Integer isFilterEnabled = parameters.get (EXS24Parameters.FILTER1_TOGGLE);
        if (isFilterEnabled == null || isFilterEnabled.intValue () <= 0)
            return;

        final Integer filterTypeIndex = parameters.get (EXS24Parameters.FILTER1_TYPE);
        if (filterTypeIndex == null)
            return;

        final IEnvelope globalFilterEnvelope = createEnvelope (parameters, 2);

        final FilterType filterType;
        final int poles;
        switch (filterTypeIndex.intValue ())
        {
            default:
            case 0:
                filterType = FilterType.LOW_PASS;
                poles = 4;
                break;
            case 1:
                filterType = FilterType.LOW_PASS;
                poles = 3;
                break;
            case 2:
                filterType = FilterType.LOW_PASS;
                poles = 2;
                break;
            case 3:
                filterType = FilterType.LOW_PASS;
                poles = 1;
                break;
            case 4:
                filterType = FilterType.HIGH_PASS;
                poles = 2;
                break;
            case 5:
                filterType = FilterType.BAND_PASS;
                poles = 2;
                break;
        }

        final Integer filterFrequency = parameters.get (EXS24Parameters.FILTER1_CUTOFF);
        final Integer filterResonance = parameters.get (EXS24Parameters.FILTER1_RESO);

        final int frequency = filterFrequency == null ? 1000 : filterFrequency.intValue ();
        final int resonance = filterResonance == null ? 0 : filterResonance.intValue ();

        final double cutoff = MathUtils.denormalize (frequency / 1000.0, 0, IFilter.MAX_FREQUENCY);
        final IFilter filter = new DefaultFilter (filterType, poles, cutoff, Math.clamp (resonance / 1000.0, 0, 1));
        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();

        final Optional<EXSModulator> env2Modulator = exs24File.getModulator (EXSModulator.SOURCE_ENV2, EXSModulator.DESTINATION_FILTER_1_CUTOFF);
        cutoffModulator.setDepth (env2Modulator.isPresent () ? env2Modulator.get ().lowValue / 1000.0 : 1.0);
        cutoffModulator.setSource (globalFilterEnvelope);

        // Only in old versions! New ones use the modulation matrix!
        final Integer keyTracking = parameters.get (EXS24Parameters.FILTER1_KEYTRACK);
        if (keyTracking != null)
            filter.setCutoffKeyTracking (keyTracking.intValue () / 1000.0);
        else
        {
            final Optional<EXSModulator> keyModulator = exs24File.getModulator (EXSModulator.SOURCE_KEY, EXSModulator.DESTINATION_FILTER_1_CUTOFF);
            if (keyModulator.isPresent ())
                filter.setCutoffKeyTracking (keyModulator.get ().lowValue / 1000.0);
        }

        final Optional<EXSModulator> velocityModulator = exs24File.getModulator (EXSModulator.SOURCE_VELOCITY, EXSModulator.DESTINATION_FILTER_1_CUTOFF);
        if (velocityModulator.isPresent ())
            filter.getCutoffVelocityModulator ().setDepth (velocityModulator.get ().lowValue / 1000.0);

        multisampleSource.setGlobalFilter (filter);
    }


    private static boolean limitByGroupAttributes (final EXS24Group exs24Group, final ISampleZone zone)
    {
        // Note: volume values can be added since the zone volume is relative!
        if (exs24Group.volume != 0)
            zone.setGain (exs24Group.volume + zone.getGain ());
        if (exs24Group.pan != 0)
            zone.setPanning (Math.clamp (zone.getPanning () + exs24Group.pan / 50.0, -1, 1));

        // The exclusive group is stored on the group level, apply it to all of its zones
        if (exs24Group.exclusive > 0)
            zone.setExclusiveGroup (exs24Group.exclusive);

        // A random sample select offset means that one of the zones of the group is picked randomly
        if (exs24Group.sampleSelectRandomOffset > 0)
            zone.setPlayLogic (PlayLogic.RANDOM);

        // Zone is completely outside of the groups' velocity range
        if (zone.getVelocityHigh () < exs24Group.minVelocity)
            return false;
        if (exs24Group.minVelocity != 0 && zone.getVelocityLow () < exs24Group.minVelocity)
            zone.setVelocityLow (exs24Group.minVelocity);
        // Zone is completely outside of the groups' velocity range
        if (zone.getVelocityLow () > exs24Group.maxVelocity)
            return false;
        if (exs24Group.maxVelocity != 0 && zone.getVelocityHigh () > exs24Group.maxVelocity)
            zone.setVelocityHigh (exs24Group.maxVelocity);

        // Zone is completely outside of the groups' note range
        if (zone.getKeyHigh () < exs24Group.startNote)
            return false;
        if (exs24Group.startNote != 0 && zone.getKeyLow () < exs24Group.startNote)
            zone.setKeyLow (exs24Group.startNote);
        // Zone is completely outside of the groups' note range
        if (zone.getKeyLow () > exs24Group.endNote)
            return false;
        if (exs24Group.endNote != 0 && zone.getKeyHigh () > exs24Group.endNote)
            zone.setKeyHigh (exs24Group.endNote);

        return true;
    }
}
