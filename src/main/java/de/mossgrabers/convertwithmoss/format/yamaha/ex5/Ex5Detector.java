// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntToDoubleFunction;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultLfo;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5SampleBank.Layer;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5SampleBank.Sample;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5SampleBank.Wave;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5VoiceBank.Voice;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects the voices and waves of the Yamaha synthesizers EX5, EX5R and EX7. S1V (voices) and S1Y
 * (all synthesizer data) files need the matching S1M file (waves and samples) in the same folder, a
 * S1A file contains everything. Each voice which plays samples becomes a multi-sample as well as
 * each wave which is not played by any voice.
 *
 * @author Jürgen Moßgraber
 */
public class Ex5Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String ENDING_SAMPLES      = ".s1m";
    private static final String ENDING_ALL          = ".s1a";
    private static final String ENDING_VOICES       = ".s1v";
    private static final String ENDING_SYNTH_ALL    = ".s1y";

    /** Above this coefficient of a filter in series the other one is the audible one. */
    private static final double OPEN_COEFFICIENT    = 1900.0;
    /** Smaller tunings of a loop in semi-tones are ignored. */
    private static final double MINIMUM_LOOP_TUNING = 0.01;


    /**
     * The zones which a file with samples does not need to create since the voices already use
     * them.
     *
     * @param waves The numbers of the played waves
     * @param samples The numbers of the samples which are played by drum voices
     */
    private record Usage (Set<Integer> waves, Set<Integer> samples)
    {
        /**
         * Constructor.
         */
        Usage ()
        {
            this (new HashSet<> (), new HashSet<> ());
        }
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Ex5Detector (final INotifier notifier)
    {
        super ("Yamaha EX5/EX5R/EX7", "EX5", notifier, new MetadataSettingsUI ("EX5"), ENDING_SAMPLES, ENDING_VOICES, ENDING_SYNTH_ALL, ENDING_ALL);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final byte [] content = Files.readAllBytes (sourceFile.toPath ());
            final Optional<Ex5SampleBank> sampleBank = Ex5SampleBank.read (content);
            final Optional<List<Voice>> voices = Ex5VoiceBank.read (content);
            if (sampleBank.isEmpty () && voices.isEmpty ())
            {
                this.notifier.logError (hasEnding (sourceFile, ENDING_ALL) ? "IDS_EX5_NO_CONTENT" : "IDS_EX5_UNKNOWN_FILE", sourceFile.getName ());
                return Collections.emptyList ();
            }

            final List<IMultisampleSource> results = new ArrayList<> ();
            if (voices.isPresent ())
                if (!isUsingSamples (voices.get ()))
                    this.notifier.log ("IDS_EX5_ONLY_PRESETS", sourceFile.getName ());
                else
                {
                    final List<Ex5SampleBank> banks = sampleBank.isPresent () ? List.of (sampleBank.get ()) : this.findSampleBanks (sourceFile, voices.get ());
                    if (banks.isEmpty ())
                        this.notifier.logError ("IDS_EX5_NO_SAMPLES", sourceFile.getName ());
                    else
                        this.readVoices (sourceFile, voices.get (), banks, results);
                }

            if (sampleBank.isPresent ())
            {
                final Usage usage = new Usage ();
                if (voices.isPresent ())
                    addUsage (usage, voices.get (), List.of (sampleBank.get ()), sampleBank.get ());
                else
                    addUsageOfVoiceFiles (usage, sourceFile, sampleBank.get ());
                this.readWaves (sourceFile, sampleBank.get (), usage, results);
            }
            return results;
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Read all voices which play samples.
     *
     * @param sourceFile The source file
     * @param voices The voices
     * @param banks The files with the samples, the one which matches best first
     * @param results Where to add the multi-samples
     */
    private void readVoices (final File sourceFile, final List<Voice> voices, final List<Ex5SampleBank> banks, final List<IMultisampleSource> results)
    {
        int numIgnored = 0;
        for (final Voice voice: voices)
        {
            if (this.isCancelled ())
                return;

            final List<IGroup> groups = new ArrayList<> ();
            int numMissing = 0;
            int numInternal = 0;
            for (final Ex5Element element: voice.elements ())
            {
                if (!isUsingSamples (element))
                {
                    numInternal++;
                    continue;
                }
                final Optional<Ex5SampleBank> bank = findBank (banks, element);
                if (bank.isEmpty ())
                {
                    numMissing++;
                    continue;
                }
                addElement (groups, voice, element, bank.get ());
            }

            if (groups.isEmpty ())
            {
                // Files with voices often contain preset voices or remains of other ones
                numIgnored++;
                continue;
            }
            if (numInternal > 0)
                this.notifier.log ("IDS_EX5_INTERNAL_ELEMENTS", voice.name (), Integer.toString (numInternal));
            if (numMissing > 0)
                this.notifier.log ("IDS_EX5_MISSING_ELEMENTS", voice.name (), Integer.toString (numMissing));

            final IMultisampleSource multisampleSource = this.createSource (sourceFile, voice.name (), groups);
            if (voice.isMonophonic ())
                multisampleSource.setPolyphony (1);
            final IMetadata metadata = multisampleSource.getMetadata ();
            if (voice.isDrum () && TagDetector.CATEGORY_UNKNOWN.equals (metadata.getCategory ()))
                metadata.setCategory (TagDetector.CATEGORY_DRUM);
            results.add (multisampleSource);
        }
        if (numIgnored > 0)
            this.notifier.log ("IDS_EX5_IGNORED_VOICES", sourceFile.getName (), Integer.toString (numIgnored));
    }


    /**
     * Create the zones of an element.
     *
     * @param groups Where to add the zones. Each element which plays a wave gets its own group, all
     *            elements of a drum voice share one
     * @param voice The voice
     * @param element The element
     * @param bank The bank with the samples
     */
    private static void addElement (final List<IGroup> groups, final Voice voice, final Ex5Element element, final Ex5SampleBank bank)
    {
        final Integer sourceIndex = Integer.valueOf (element.getSourceIndex ());
        if (element.isDrum ())
        {
            final Optional<ISampleZone> zone = createDrumZone (voice, element, bank, bank.getSamples ().get (sourceIndex));
            if (zone.isPresent ())
            {
                if (groups.isEmpty ())
                    groups.add (new DefaultGroup (voice.name ()));
                groups.get (0).addSampleZone (zone.get ());
            }
            return;
        }

        final Wave wave = bank.getWaves ().get (sourceIndex);
        final IGroup group = new DefaultGroup (wave.name ());
        for (final Layer layer: wave.layers ())
        {
            final Optional<ISampleZone> zone = createLayerZone (bank, layer, element);
            if (zone.isEmpty ())
                continue;
            applyVoice (zone.get (), voice, element);
            group.addSampleZone (zone.get ());
        }
        if (!group.getSampleZones ().isEmpty ())
            groups.add (group);
    }


    /**
     * Read all waves which are not played by a voice and create one multi-sample with all samples
     * which are neither used by a wave nor by a voice.
     *
     * @param sourceFile The source file
     * @param bank The waves and samples
     * @param usage The already used waves and samples
     * @param results Where to add the multi-samples
     */
    private void readWaves (final File sourceFile, final Ex5SampleBank bank, final Usage usage, final List<IMultisampleSource> results)
    {
        final Set<Integer> usedSamples = new HashSet<> (usage.samples ());
        int numIgnored = 0;
        int numUsed = 0;
        for (final Map.Entry<Integer, Wave> entry: bank.getWaves ().entrySet ())
        {
            if (this.isCancelled ())
                return;
            final Wave wave = entry.getValue ();
            for (final Layer layer: wave.layers ())
                if (!layer.isRom ())
                    usedSamples.add (Integer.valueOf (layer.sampleIndex ()));
            if (usage.waves ().contains (entry.getKey ()))
            {
                numUsed++;
                continue;
            }

            final IGroup group = new DefaultGroup (wave.name ());
            for (final Layer layer: wave.layers ())
            {
                final Optional<ISampleZone> zone = createLayerZone (bank, layer, null);
                if (zone.isPresent ())
                    group.addSampleZone (zone.get ());
            }
            if (group.getSampleZones ().isEmpty ())
                numIgnored++;
            else
                results.add (this.createSource (sourceFile, wave.name (), List.of (group)));
        }
        if (numUsed > 0)
            this.notifier.log ("IDS_EX5_USED_WAVES", sourceFile.getName (), Integer.toString (numUsed));
        if (numIgnored > 0)
            this.notifier.log ("IDS_EX5_IGNORED_WAVES", sourceFile.getName (), Integer.toString (numIgnored));

        final List<Sample> samples = new ArrayList<> ();
        for (final Map.Entry<Integer, Sample> entry: bank.getSamples ().entrySet ())
            if (!usedSamples.contains (entry.getKey ()))
                samples.add (entry.getValue ());
        if (samples.isEmpty ())
            return;

        // These samples have no key range. They get one key each, starting with C1 like a drum kit
        // if
        // there is enough space
        final String name = FileUtils.getNameWithoutType (sourceFile);
        for (int start = 0; start < samples.size (); start += 128)
        {
            final int numSamples = Math.min (128, samples.size () - start);
            final int firstKey = Math.min (36, 128 - numSamples);
            final IGroup group = new DefaultGroup (name);
            for (int i = 0; i < numSamples; i++)
            {
                final Sample sample = samples.get (start + i);
                final ISampleZone zone = new DefaultSampleZone (sample.name (), firstKey + i, firstKey + i);
                zone.setKeyRoot (firstKey + i);
                applySample (zone, bank, sample, 0, 0, 0, 0);
                group.addSampleZone (zone);
            }
            results.add (this.createSource (sourceFile, name + " Samples" + (start == 0 ? "" : " " + (start / 128 + 1)), List.of (group)));
        }
    }


    /**
     * Create the zone of a layer of a wave.
     *
     * @param bank The bank with the samples
     * @param layer The layer
     * @param element The element which plays the wave, null if the wave is converted on its own
     * @return The zone, empty if it cannot be played
     */
    private static Optional<ISampleZone> createLayerZone (final Ex5SampleBank bank, final Layer layer, final Ex5Element element)
    {
        final Sample sample = layer.isRom () ? null : bank.getSamples ().get (Integer.valueOf (layer.sampleIndex ()));
        if (sample == null)
            return Optional.empty ();

        int keyLow = 0;
        int keyHigh = 127;
        int velocityLow = Math.max (1, layer.velocityLow ());
        int velocityHigh = layer.velocityHigh ();
        final int [] keyFades = new int [2];
        final int [] velocityFades = new int [2];
        double tuning = layer.tuning ();
        int coarseTuning = 0;
        int playMode = layer.playMode ();
        int panning = layer.panning ();
        if (element == null)
        {
            keyLow = layer.keyLow ();
            keyHigh = layer.keyHigh ();
        }
        else
        {
            // The layers are selected with the transposed key
            while (keyLow < 128 && Math.floor (element.getPlayedKey (keyLow)) < layer.keyLow ())
                keyLow++;
            while (keyHigh >= 0 && Math.floor (element.getPlayedKey (keyHigh)) > layer.keyHigh ())
                keyHigh--;

            // The device fades out next to the ranges of the element. The cross-fades of the model
            // are a part of the ranges
            final int elementKeyLow = Math.max (keyLow, element.get (9) - element.get (11));
            final int elementKeyHigh = Math.min (keyHigh, element.get (10) + element.get (11));
            keyFades[0] = Math.max (0, element.get (9) - elementKeyLow);
            keyFades[1] = Math.max (0, elementKeyHigh - element.get (10));
            keyLow = elementKeyLow;
            keyHigh = elementKeyHigh;
            final int elementVelocityLow = Math.max (velocityLow, element.get (12) - element.get (14));
            final int elementVelocityHigh = Math.min (velocityHigh, element.get (13) + element.get (14));
            velocityFades[0] = Math.max (0, element.get (12) - elementVelocityLow);
            velocityFades[1] = Math.max (0, elementVelocityHigh - element.get (13));
            velocityLow = elementVelocityLow;
            velocityHigh = elementVelocityHigh;

            coarseTuning = element.getCoarseTuning ();
            tuning += element.getFineTuning ();
            panning = Math.clamp ((long) panning + element.getPanning (), -Ex5Laws.CENTER, Ex5Laws.CENTER - 1);
            // The element can replace the play mode of the layer but not its release flag
            if ((element.getPlayMode () & Ex5Element.PLAY_MODE_ACTIVE) != 0)
                playMode = element.getPlayMode () | playMode & Ex5Element.PLAY_MODE_RELEASE;
        }
        if (keyLow > keyHigh || velocityLow > velocityHigh)
            return Optional.empty ();

        final ISampleZone zone = new DefaultSampleZone (sample.name (), keyLow, keyHigh);
        zone.setNoteCrossfadeLow (keyFades[0]);
        zone.setNoteCrossfadeHigh (keyFades[1]);
        zone.setVelocityLow (velocityLow);
        zone.setVelocityHigh (velocityHigh);
        zone.setVelocityCrossfadeLow (velocityFades[0]);
        zone.setVelocityCrossfadeHigh (velocityFades[1]);

        if (element != null)
            tuning += Ex5Laws.detuneToCents (element.getDetune (), getCenterKey (zone)) / 100.0;
        if (layer.isFixedPitch ())
        {
            zone.setKeyTracking (0);
            zone.setKeyRoot (Math.clamp (sample.keyRoot (), 0, 127));
            zone.setTuning (tuning);
        }
        else if (element == null || element.getPitchScaling () == 100)
        {
            // Zones without a tuning in semi-tones are easier to edit
            final int wholeTuning = (int) Math.round (tuning);
            final int originalKey = sample.keyRoot () - coarseTuning - wholeTuning;
            final int keyRoot = Math.clamp (originalKey, 0, 127);
            zone.setKeyRoot (keyRoot);
            zone.setTuning (tuning - wholeTuning + keyRoot - originalKey);
        }
        else
        {
            // The center key of the scaling is the one which keeps its pitch
            final int centerKey = element.get (31) & 0x7F;
            zone.setKeyTracking (element.getPitchScaling () / 100.0);
            zone.setKeyRoot (centerKey);
            zone.setTuning (tuning + coarseTuning + centerKey - sample.keyRoot ());
        }

        zone.setGain (-layer.attenuation () * Ex5Laws.DB_PER_STEP);
        zone.setPanning (Math.clamp (panning / 63.0, -1.0, 1.0));
        zone.setExclusiveGroup (layer.alternateGroup ());
        applySample (zone, bank, sample, playMode, layer.startOffset (), layer.attackOffset (), layer.loopOffset ());
        return Optional.of (zone);
    }


    /**
     * Create the zone of an element of a drum voice, which plays a sample on one key.
     *
     * @param voice The voice
     * @param element The element
     * @param bank The bank with the samples
     * @param sample The sample
     * @return The zone, empty if its key is not valid
     */
    private static Optional<ISampleZone> createDrumZone (final Voice voice, final Ex5Element element, final Ex5SampleBank bank, final Sample sample)
    {
        final int key = element.get (9);
        final int velocityLow = Math.max (1, element.get (12));
        final int velocityHigh = element.get (13);
        if (key > 127 || velocityLow > velocityHigh || velocityHigh > 127)
            return Optional.empty ();

        final ISampleZone zone = new DefaultSampleZone (sample.name (), key, key);
        zone.setKeyRoot (key);
        zone.setTuning (element.getCoarseTuning () + element.getFineTuning ());
        zone.setVelocityLow (velocityLow);
        zone.setVelocityHigh (velocityHigh);
        zone.setPanning (Math.clamp (element.getPanning () / 63.0, -1.0, 1.0));
        zone.setExclusiveGroup (element.get (67));
        applySample (zone, bank, sample, element.getPlayMode (), element.getFrameOffset (62), 0, element.getFrameOffset (64));
        applyVoice (zone, voice, element);

        // The element ignores the release of the key
        if (element.get (10) == 0)
            if (zone.getLoops ().isEmpty ())
                zone.setOneShot (true);
            else
            {
                // It fades out with the decay
                final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
                if (envelope.getSustainLevel () <= 0)
                    envelope.setReleaseTime (Math.max (envelope.getDecayTime (), envelope.getReleaseTime ()));
            }
        return Optional.of (zone);
    }


    /**
     * Set the audio and the loop of a zone.
     *
     * @param zone The zone
     * @param bank The bank with the samples
     * @param sample The sample
     * @param playMode The flags of the play mode
     * @param startOffset The change of the start
     * @param attackOffset The change of the number of frames before the loop
     * @param loopOffset The change of the length of the loop
     */
    private static void applySample (final ISampleZone zone, final Ex5SampleBank bank, final Sample sample, final int playMode, final int startOffset, final int attackOffset, final int loopOffset)
    {
        zone.setSampleData (bank.getAudio (sample));
        final int numFrames = bank.getNumberOfFrames (sample);
        zone.setStart (Math.clamp (startOffset, 0, Math.max (0, numFrames - 1)));
        zone.setStop (numFrames);

        final boolean isActive = (playMode & Ex5Element.PLAY_MODE_ACTIVE) != 0;
        zone.setReversed (isActive ? (playMode & Ex5Element.PLAY_MODE_REVERSE) != 0 : sample.isReversed ());
        final boolean isLooped = isActive ? (playMode & Ex5Element.PLAY_MODE_NO_LOOP) == 0 : sample.isLooped ();
        if (!isLooped || zone.isReversed ())
            return;
        final int loopStart = Math.max (0, sample.loopStart () + attackOffset);
        final int loopEnd = Math.min (numFrames, loopStart + sample.loopLength () + loopOffset);
        if (sample.loopLength () == 0 || loopEnd - loopStart < 2)
            return;
        final ISampleLoop loop = new DefaultSampleLoop ();
        loop.setStart (loopStart);
        loop.setEnd (loopEnd - 1);
        if (Math.abs (sample.loopTuning ()) >= MINIMUM_LOOP_TUNING)
            loop.setTuning (sample.loopTuning ());
        loop.setLoopUntilRelease ((playMode & Ex5Element.PLAY_MODE_RELEASE) != 0 && loopEnd < numFrames);
        zone.addLoop (loop);
    }


    /**
     * Apply the parameters of an element to a zone.
     *
     * @param zone The zone, its key and velocity range must already be set
     * @param voice The voice
     * @param element The element
     */
    private static void applyVoice (final ISampleZone zone, final Voice voice, final Ex5Element element)
    {
        zone.setBendUp (voice.bendUp () * 100);
        zone.setBendDown (voice.bendDown () * 100);

        final int outputAttenuation = createFilter (zone, element);
        createVolume (zone, element);
        zone.setGain (zone.getGain () + Ex5Laws.volumeToDb (voice.volume ()) - outputAttenuation * Ex5Laws.DB_PER_STEP);

        // The curve of the device is steeper than the one of the model, they match at the center
        final int velocitySensitivity = element.get (69);
        final double attenuation = Ex5Laws.velocityToAttenuation (velocitySensitivity, Ex5Laws.CENTER);
        final double velocityDepth = Math.min (1.0, (1.0 - Ex5Laws.attenuationToAmplitude (attenuation)) / (1.0 - Ex5Laws.VELOCITY_CURVE));
        zone.getAmplitudeVelocityModulator ().setDepth (velocitySensitivity < Ex5Laws.CENTER ? -velocityDepth : velocityDepth);

        createAmplitudeEnvelope (zone, element);
        createPitchEnvelope (zone, element);
        createLfo (zone, element);
    }


    /**
     * Set the gain and the amplitude key tracking of a zone. The model only supports a linear
     * change across the whole keyboard, therefore the levels at both ends of the key range are
     * used.
     *
     * @param zone The zone
     * @param element The element
     */
    private static void createVolume (final ISampleZone zone, final Ex5Element element)
    {
        final int keyLow = zone.getKeyLow ();
        final int keyHigh = zone.getKeyHigh ();
        final double gainLow = Ex5Laws.volumeToDb (element.getVolume (keyLow));
        final double gainHigh = Ex5Laws.volumeToDb (element.getVolume (keyHigh));
        final double tracking = keyHigh == keyLow ? 0 : Math.clamp ((gainHigh - gainLow) / (keyHigh - keyLow), -1.0, 1.0);
        zone.setAmplitudeKeyTracking (tracking);
        // The key tracking is relative to the root key. If it was limited, the louder end matches
        final double gainAtRoot = gainLow > gainHigh ? gainLow + tracking * (zone.getKeyRoot () - keyLow) : gainHigh + tracking * (zone.getKeyRoot () - keyHigh);
        zone.setGain (zone.getGain () + gainAtRoot);
    }


    /**
     * Create the amplitude envelope of a zone. The device has 3 decays, which fall linearly in dB.
     * They become one, which matches the time in which the level falls by 24dB (or to the sustain
     * level if it is higher).
     *
     * @param zone The zone
     * @param element The element
     */
    private static void createAmplitudeEnvelope (final ISampleZone zone, final Ex5Element element)
    {
        final double key = getCenterKey (zone);
        final double velocity = getCenterVelocity (zone);
        final int keyScaling = element.getAmplitudeKeyScaling ();
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();

        // Start and attack
        final double attackValue = Ex5Laws.scaleTime (element.get (50) & 0x7F, keyScaling, key, element.getLow (71), velocity);
        double holdTime = 0;
        if ((element.get (50) & 0x80) != 0)
        {
            envelope.setAttackTime (0);
            holdTime = Ex5Laws.valueToTime (attackValue);
        }
        else
        {
            final double startLevel = Ex5Laws.attenuationToAmplitude (element.get (49) * Ex5Laws.DB_PER_STEP);
            envelope.setStartLevel (startLevel);
            envelope.setAttackTime (startLevel >= 1 ? 0 : Ex5Laws.attackToTime (attackValue));
        }

        // Decays
        final double [] times = new double [3];
        final double [] attenuations = new double [3];
        for (int i = 0; i < 3; i++)
        {
            times[i] = Ex5Laws.valueToTime (Ex5Laws.scaleTime (element.get (51 + 2 * i), keyScaling, key, i == 0 ? element.getHigh (72) : element.getLow (72), velocity));
            attenuations[i] = element.get (52 + 2 * i) * Ex5Laws.DB_PER_STEP;
        }
        int first = 0;
        while (first < 3 && attenuations[first] == 0)
        {
            holdTime += times[first];
            first++;
        }
        final double sustain = Math.min (attenuations[2], Ex5Laws.DB_RANGE);
        if (first == 3)
        {
            // It stays at the full level
            holdTime = 0;
            envelope.setDecayTime (0);
        }
        else
        {
            final double target = sustain > 0 ? Math.min (sustain, 24.0) : 24.0;
            double time = 0;
            double level = 0;
            for (int i = first; i < 3; i++)
            {
                if (attenuations[i] >= target)
                {
                    time += times[i] * (target - level) / (attenuations[i] - level);
                    break;
                }
                time += times[i];
                level = attenuations[i];
            }
            envelope.setDecayTime (sustain > 0 ? time * sustain / target : time);
        }
        if (holdTime > 0)
            envelope.setHoldTime (holdTime);
        envelope.setSustainLevel (Ex5Laws.attenuationToAmplitude (sustain));

        // Release 1 is only played if it is active
        final double releaseTime = Ex5Laws.releaseToTime (Ex5Laws.scaleTime (element.get (59), keyScaling, key, element.getLow (72), velocity));
        if ((element.get (57) & 0x80) == 0)
            envelope.setReleaseTime (releaseTime);
        else
        {
            final double time = Ex5Laws.valueToTime (Ex5Laws.scaleTime (element.get (57) & 0x7F, keyScaling, key, element.getLow (72), velocity));
            final double drop = element.get (58) * Ex5Laws.DB_PER_STEP - sustain;
            if (drop >= Ex5Laws.DB_RANGE)
                envelope.setReleaseTime (time * Ex5Laws.DB_RANGE / drop);
            else
                envelope.setReleaseTime (time + releaseTime * (1.0 - Math.max (0, drop) / Ex5Laws.DB_RANGE));
        }
    }


    /**
     * Create the pitch envelope of a zone.
     *
     * @param zone The zone
     * @param element The element
     */
    private static void createPitchEnvelope (final ISampleZone zone, final Ex5Element element)
    {
        final double cents = Ex5Laws.PITCH_LEVEL_CENTS * element.get (38) / 64.0;
        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        final double depth = createEnvelope (element.getPitchEnvelope (getCenterKey (zone), getCenterVelocity (zone)), level -> (level - 128) * cents, pitchModulator.getSource ());
        pitchModulator.setDepth (Math.clamp (depth / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));
    }


    /**
     * Create the filter of a zone with its modulations. The model has only one filter, therefore
     * the one of the 2 filters which is more audible is used.
     *
     * @param zone The zone
     * @param element The element
     * @return The attenuation of the output of the filters in steps
     */
    private static int createFilter (final ISampleZone zone, final Ex5Element element)
    {
        final Ex5Element.Filter filter1 = element.getFilter (true);
        final Ex5Element.Filter filter2 = element.getFilter (false);

        // The types from 8 on are fixed combinations which use the values of filter 1 for both
        final boolean isCombination = filter1.type () >= 8;
        final Ex5Element.Filter filter;
        int poles;
        final int attenuation;
        if (element.areFiltersParallel ())
        {
            final boolean useFirst = filter1.attenuation () <= filter2.attenuation ();
            filter = useFirst ? filter1 : filter2;
            poles = getPoles (filter);
            attenuation = filter.attenuation ();
        }
        else
        {
            // Filter 1 contains the level of the unfiltered signal
            if (filter1.attenuation () < filter2.attenuation ())
                return filter1.attenuation ();
            attenuation = filter2.attenuation ();
            if (isCombination)
            {
                filter = filter1;
                poles = (filter1.type () & 4) == 0 ? 4 : 3;
            }
            else
            {
                filter = isMoreAudible (filter1, filter2) ? filter1 : filter2;
                poles = getPoles (filter);
                if (getType (filter1) == getType (filter2) && filter1.cutoff () == filter2.cutoff () && (getType (filter) == FilterType.LOW_PASS || getType (filter) == FilterType.HIGH_PASS))
                    poles = getPoles (filter1) + getPoles (filter2);
            }
        }

        // The key scaling: the model only supports a linear change across the whole keyboard,
        // therefore the cutoffs at both ends of the key range of the zone are used
        final FilterType filterType = getType (filter);
        final int resonance = filter.type () == 4 ? -1 : filter.resonance ();
        final int keyLow = zone.getKeyLow ();
        final int keyHigh = zone.getKeyHigh ();
        final double coefficientLow = getCoefficient (filter, keyLow);
        final double coefficientHigh = getCoefficient (filter, keyHigh);
        // The velocity sensitivity only raises the cutoff from the one at the velocity 0, exactly
        // like the model
        final double velocityChange = filter.velocitySensitivity () * 7.0 / 5.0;
        final double velocityDepth = velocityChange * 127.0;

        // The highest cutoff is reached together with the velocity
        final double limitedLow = Ex5Laws.limitCoefficient (coefficientLow, resonance);
        final double limitedHigh = Ex5Laws.limitCoefficient (coefficientHigh, resonance);
        final double tracking = keyHigh == keyLow ? 0 : Math.clamp (Ex5Laws.coefficientsToCents (limitedHigh - limitedLow) / 100.0 / (keyHigh - keyLow), -1.0, 1.0);

        // The levels of the envelope which are below the cutoff
        final Ex5Element.Envelope envelope = element.getFilterEnvelope (getCenterKey (zone), getCenterVelocity (zone));
        final int [] levels = envelope.levels ();
        int lowest = 128;
        int highest = 128;
        // The release levels are not considered since they are hardly heard
        for (int i = 0; i < 4; i++)
        {
            lowest = Math.min (lowest, levels[i]);
            highest = Math.max (highest, levels[i]);
        }
        final double velocityFactor = getEnvelopeVelocityFactor (filter, getCenterVelocity (zone));
        final double envelopeScale = filter.hasEnvelope () ? 16.0 * filter.envelopeDepth () / 64.0 * velocityFactor : 0;
        // The model only supports one direction. The same cutoffs are reached with a cutoff which
        // is
        // reduced by the lowest level and levels which are raised by it
        final int baseLevel = lowest < 128 && highest > 128 ? envelopeScale > 0 ? lowest : highest : 128;

        final double center = (coefficientLow + coefficientHigh) / 2.0;
        final double maximum = Ex5Laws.getMaximumCoefficient (resonance);
        final double base = center + (baseLevel - 128) * envelopeScale;
        final double coefficient = Ex5Laws.limitCoefficient (base, resonance);
        final double frequency = filterType == FilterType.LOW_PASS ? Ex5Laws.getLowPassFrequency (coefficient, poles, Ex5Laws.getQuality (resonance)) : Ex5Laws.coefficientToFrequency (coefficient);
        // The key tracking of the model is relative to a fixed key
        final double keyFactor = Math.pow (2, tracking * (Ex5Laws.CENTER_KEY - getCenterKey (zone)) / 12.0);
        final IFilter result = new DefaultFilter (filterType, poles, Math.clamp (frequency * keyFactor, 20.0, IFilter.MAX_FREQUENCY), Ex5Laws.resonanceToLevel (resonance));
        result.setCutoffKeyTracking (tracking);
        // Do not open a filter further which is already open
        final double highestChange = Math.max (0, maximum - base);
        final double limitedVelocity = Math.min (velocityDepth, highestChange);
        result.getCutoffVelocityModulator ().setDepth (Math.clamp (Ex5Laws.coefficientsToCents (limitedVelocity) / IFilter.MAX_VELOCITY_CUTOFF_DEPTH, -1.0, 1.0));

        final IEnvelopeModulator cutoffModulator = result.getCutoffEnvelopeModulator ();
        final IntToDoubleFunction toCents = level -> {
            final double change = (level - baseLevel) * envelopeScale;
            return Ex5Laws.coefficientsToCents (Math.min (change, highestChange));
        };
        final double depth = createEnvelope (envelope, toCents, cutoffModulator.getSource ());
        cutoffModulator.setDepth (Math.clamp (depth / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));

        final int lfoDepth = element.get (20) & 0x7F;
        if (filter.hasLfo () && lfoDepth > 0 && Ex5Laws.lfoSpeedToRate (element.get (17) & 0x3F) > 0)
        {
            final ILfoModulator lfoModulator = result.getCutoffLfoModulator ();
            lfoModulator.setSource (createLfo (element));
            final double cents = lfoDepth * Ex5Laws.LFO_CUTOFF_CENTS / 2.0;
            lfoModulator.setDepth (Math.clamp (((element.get (20) & 0x80) == 0 ? cents : -cents) / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));
        }

        zone.setFilter (result);
        return attenuation;
    }


    /**
     * Get the filter coefficient for a key without the envelope and the velocity.
     *
     * @param filter The filter
     * @param key The key
     * @return The coefficient, not limited
     */
    private static double getCoefficient (final Ex5Element.Filter filter, final int key)
    {
        double coefficient = Ex5Laws.cutoffToCoefficient (filter.cutoff ()) + filter.keyScaling () * (key - Ex5Laws.CENTER_KEY) / 3.0;
        if (filter.breakPoints () != null)
            coefficient += (Ex5Laws.interpolateBreakPoints (filter.breakPoints (), filter.offsets (), key) - 128.0) * 5.0;
        return coefficient;
    }


    /**
     * Get the factor with which the velocity lowers the levels of the filter envelope.
     *
     * @param filter The filter
     * @param velocity The velocity
     * @return The factor 0..1
     */
    private static double getEnvelopeVelocityFactor (final Ex5Element.Filter filter, final double velocity)
    {
        final int sensitivity = filter.velocityToEnvelope ();
        final double change = sensitivity >= 0 ? sensitivity * (128.0 - velocity) : -sensitivity * velocity;
        return Math.max (0, 1.0 - change * 36.0 / 32768.0);
    }


    /**
     * Test which one of 2 filters in series changes the sound more.
     *
     * @param filter1 The first filter
     * @param filter2 The second filter
     * @return True if it is the first one
     */
    private static boolean isMoreAudible (final Ex5Element.Filter filter1, final Ex5Element.Filter filter2)
    {
        final boolean isOpen1 = isOpen (filter1);
        final boolean isOpen2 = isOpen (filter2);
        if (isOpen1 != isOpen2)
            return isOpen2;
        // Both are not neutral: the lower one of 2 low-pass filters. A low-pass is preferred to
        // other
        // types
        final boolean isLowPass1 = getType (filter1) == FilterType.LOW_PASS;
        final boolean isLowPass2 = getType (filter2) == FilterType.LOW_PASS;
        if (isLowPass1 && isLowPass2)
            return filter1.cutoff () <= filter2.cutoff ();
        return isLowPass1 || !isLowPass2;
    }


    /**
     * Test if a filter is a low-pass which is always open.
     *
     * @param filter The filter
     * @return True if it is open
     */
    private static boolean isOpen (final Ex5Element.Filter filter)
    {
        return getType (filter) == FilterType.LOW_PASS && Ex5Laws.cutoffToCoefficient (filter.cutoff ()) >= OPEN_COEFFICIENT;
    }


    /**
     * Get the type of a filter.
     *
     * @param filter The filter
     * @return The type
     */
    private static FilterType getType (final Ex5Element.Filter filter)
    {
        return switch (filter.type () & 3)
        {
            case 1 -> FilterType.BAND_PASS;
            case 2 -> FilterType.HIGH_PASS;
            case 3 -> FilterType.BAND_REJECTION;
            default -> FilterType.LOW_PASS;
        };
    }


    /**
     * Get the number of poles of one filter.
     *
     * @param filter The filter
     * @return The number of poles
     */
    private static int getPoles (final Ex5Element.Filter filter)
    {
        return filter.type () == 4 ? 1 : 2;
    }


    /**
     * Fill an envelope from the pitch or filter envelope of the device. It has bipolar levels, the
     * envelope of the model is unipolar. The levels are therefore scaled by the largest one, levels
     * with the other sign become 0. The 2 decays and the 2 releases are combined.
     *
     * @param source The envelope of the device
     * @param toCents Converts a level to the change of the pitch or cutoff in cents
     * @param envelope The envelope to fill
     * @return The largest change in cents with its sign, 0 if the envelope has no effect
     */
    private static double createEnvelope (final Ex5Element.Envelope source, final IntToDoubleFunction toCents, final IEnvelope envelope)
    {
        final int [] values = source.levels ();
        final double [] times = source.times ();
        final double [] levels = new double [values.length];
        double largest = 0;
        for (int i = 0; i < levels.length; i++)
        {
            levels[i] = toCents.applyAsDouble (values[i]);
            // The levels of the release do not define the depth, many voices contain extreme ones
            if (i < 4 && Math.abs (levels[i]) > Math.abs (largest))
                largest = levels[i];
        }
        if (Math.abs (largest) < 1)
            return 0;
        for (int i = 0; i < levels.length; i++)
            levels[i] = Math.clamp (levels[i] / largest, 0.0, 1.0);

        envelope.setStartLevel (levels[0]);
        envelope.setSustainLevel (levels[3]);
        final boolean isDecayStep2 = values[2] != values[3];
        if (levels[0] > levels[1] && (values[1] == values[2] || levels[1] >= levels[2]))
        {
            // It only falls: this is a decay from the initial level, which more formats can express
            // than an attack which falls
            envelope.setAttackTime (0);
            envelope.setHoldTime (times[0]);
            envelope.setHoldLevel (levels[0]);
            envelope.setDecayTime (times[1] + (values[1] == values[2] ? 0 : times[2]) + (isDecayStep2 ? times[3] : 0));
        }
        else
        {
            // The initial level is kept before the attack starts
            if (levels[0] != levels[1])
                envelope.setDelayTime (times[0]);
            envelope.setAttackTime (levels[0] == levels[1] ? 0 : times[1]);
            envelope.setHoldLevel (levels[1]);
            double decayTime = 0;
            if (values[1] == values[2])
            {
                final double holdTime = (levels[0] == levels[1] ? times[0] + times[1] : 0) + times[2];
                if (isDecayStep2)
                    envelope.setHoldTime (holdTime);
            }
            else
            {
                if (levels[0] == levels[1])
                    envelope.setHoldTime (times[0] + times[1]);
                decayTime = times[2];
            }
            envelope.setDecayTime (decayTime + (isDecayStep2 ? times[3] : 0));
        }
        envelope.setReleaseTime ((values[3] == values[4] ? 0 : times[4]) + (values[4] == values[5] ? 0 : times[5]));
        envelope.setEndLevel (levels[5]);
        return largest;
    }


    /**
     * Create the pitch and amplitude modulation of a zone by LFO 1.
     *
     * @param zone The zone
     * @param element The element
     */
    private static void createLfo (final ISampleZone zone, final Ex5Element element)
    {
        final ILfo lfo = createLfo (element);
        final int pitchDepth = element.get (18);
        final int amplitudeDepth = element.get (19) & 0x7F;
        if (lfo.getRate () <= 0)
            return;
        if (pitchDepth > 0)
        {
            final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
            pitchModulator.setSource (lfo);
            final double cents = Ex5Laws.lfoDepthToCents (pitchDepth);
            pitchModulator.setDepth (((element.get (19) & 0x80) == 0 ? cents : -cents) / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
        if (amplitudeDepth > 0)
        {
            // It only lowers the level, the model modulates up and down
            final ILfoModulator amplitudeModulator = zone.getAmplitudeLfoModulator ();
            amplitudeModulator.setSource (lfo);
            amplitudeModulator.setDepth (Math.min (1.0, amplitudeDepth * Ex5Laws.LFO_AMPLITUDE_DB / 2.0 / ILfoModulator.MAX_VOLUME_DEPTH));
        }
    }


    /**
     * Create LFO 1 of an element. The units of its delay and fade-in are not known.
     *
     * @param element The element
     * @return The LFO
     */
    private static ILfo createLfo (final Ex5Element element)
    {
        final int settings = element.get (17);
        final ILfo lfo = new DefaultLfo ();
        lfo.setWaveform (switch (settings >> 6)
        {
            case 0 -> LfoWaveform.SAWTOOTH_UP;
            case 1 -> LfoWaveform.TRIANGLE;
            case 2 -> LfoWaveform.SQUARE;
            default -> LfoWaveform.RANDOM;
        });
        lfo.setRate (Ex5Laws.lfoSpeedToRate (settings & 0x3F));
        lfo.setKeySync ((element.get (21) & 0x80) != 0);
        return lfo;
    }


    /**
     * Create a multi-sample. All multi-samples of a file are in a folder with the name of the file.
     *
     * @param sourceFile The source file
     * @param name The name of the multi-sample
     * @param groups The groups
     * @return The multi-sample
     */
    private IMultisampleSource createSource (final File sourceFile, final String name, final List<IGroup> groups)
    {
        final List<String> parts = new ArrayList<> (Arrays.asList (AudioFileUtils.createPathParts (sourceFile.getParentFile (), this.sourceFolder, name)));
        parts.add (1, SafeFileNames.create (FileUtils.getNameWithoutType (sourceFile)));
        return this.createMultisampleSource (sourceFile, parts.toArray (new String [parts.size ()]), name, new ArrayList<> (groups));
    }


    /**
     * Find the files with the samples which are played by the voices of a file. The file with the
     * same name is used if there is one. Otherwise, these are all files in the folder which are not
     * named like another file with voices, the one which contains the most waves of the voices
     * first.
     *
     * @param voiceFile The file with the voices
     * @param voices The voices
     * @return The waves and samples
     */
    private List<Ex5SampleBank> findSampleBanks (final File voiceFile, final List<Voice> voices)
    {
        final List<Ex5SampleBank> banks = new ArrayList<> ();
        for (final File file: findSampleFiles (voiceFile))
            try
            {
                Ex5SampleBank.read (Files.readAllBytes (file.toPath ())).ifPresent (banks::add);
            }
            catch (final IOException ex)
            {
                this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            }
        if (banks.size () > 1)
            banks.sort (Comparator.comparingInt ((final Ex5SampleBank bank) -> countMatches (voices, bank)).reversed ());
        return banks;
    }


    /**
     * Find the files with the samples for a file with voices.
     *
     * @param voiceFile The file with the voices
     * @return The files
     */
    private static List<File> findSampleFiles (final File voiceFile)
    {
        final List<File> sampleFiles = listSiblings (voiceFile, ENDING_SAMPLES);
        for (final File sampleFile: sampleFiles)
            if (hasSameName (sampleFile, voiceFile))
                return Collections.singletonList (sampleFile);

        final List<File> voiceFiles = listSiblings (voiceFile, ENDING_VOICES, ENDING_SYNTH_ALL);
        sampleFiles.removeIf (sampleFile -> voiceFiles.stream ().anyMatch (file -> hasSameName (sampleFile, file)));
        return sampleFiles;
    }


    /**
     * Collect the waves and samples which are played by the voices of the other files in the
     * folder.
     *
     * @param usage Where to add the waves and samples
     * @param sampleFile The file with the samples
     * @param sampleBank The content of the file
     */
    private static void addUsageOfVoiceFiles (final Usage usage, final File sampleFile, final Ex5SampleBank sampleBank)
    {
        for (final File voiceFile: listSiblings (sampleFile, ENDING_VOICES, ENDING_SYNTH_ALL))
        {
            if (!findSampleFiles (voiceFile).contains (sampleFile))
                continue;
            try
            {
                final Optional<List<Voice>> voices = Ex5VoiceBank.read (Files.readAllBytes (voiceFile.toPath ()));
                if (voices.isPresent ())
                    addUsage (usage, voices.get (), List.of (sampleBank), sampleBank);
            }
            catch (final IOException _)
            {
                // The error is logged when the file itself is converted
            }
        }
    }


    /**
     * Collect the waves and samples which are played by voices.
     *
     * @param usage Where to add the waves and samples
     * @param voices The voices
     * @param banks The banks from which the voices play
     * @param sampleBank The bank for which to collect them
     */
    private static void addUsage (final Usage usage, final List<Voice> voices, final List<Ex5SampleBank> banks, final Ex5SampleBank sampleBank)
    {
        for (final Voice voice: voices)
            for (final Ex5Element element: voice.elements ())
                if (isUsingSamples (element) && findBank (banks, element).orElse (null) == sampleBank)
                    (element.isDrum () ? usage.samples () : usage.waves ()).add (Integer.valueOf (element.getSourceIndex ()));
    }


    /**
     * Count the elements whose wave or sample is available.
     *
     * @param voices The voices
     * @param bank The waves and samples
     * @return The number of elements
     */
    private static int countMatches (final List<Voice> voices, final Ex5SampleBank bank)
    {
        int count = 0;
        for (final Voice voice: voices)
            for (final Ex5Element element: voice.elements ())
                if (isUsingSamples (element) && findBank (List.of (bank), element).isPresent ())
                    count++;
        return count;
    }


    /**
     * Find the bank which contains the wave or sample of an element.
     *
     * @param banks The banks
     * @param element The element
     * @return The bank, empty if there is none
     */
    private static Optional<Ex5SampleBank> findBank (final List<Ex5SampleBank> banks, final Ex5Element element)
    {
        final Integer sourceIndex = Integer.valueOf (element.getSourceIndex ());
        for (final Ex5SampleBank bank: banks)
            if ((element.isDrum () ? bank.getSamples () : bank.getWaves ()).containsKey (sourceIndex))
                return Optional.of (bank);
        return Optional.empty ();
    }


    /**
     * Test if at least one of the voices plays a wave or sample which is not a preset.
     *
     * @param voices The voices
     * @return True if there is one
     */
    private static boolean isUsingSamples (final List<Voice> voices)
    {
        for (final Voice voice: voices)
            for (final Ex5Element element: voice.elements ())
                if (isUsingSamples (element))
                    return true;
        return false;
    }


    /**
     * Test if an element plays a wave or sample which is not a preset.
     *
     * @param element The element
     * @return True if it does, false for presets and the synthesized elements
     */
    private static boolean isUsingSamples (final Ex5Element element)
    {
        return (element.isWave () || element.isDrum ()) && !element.isPreset ();
    }


    /**
     * Get all files with specific endings which are in the same folder as a file.
     *
     * @param file The file
     * @param endings The endings in lower case
     * @return The files sorted by their names
     */
    private static List<File> listSiblings (final File file, final String... endings)
    {
        final File [] files = file.getAbsoluteFile ().getParentFile ().listFiles (child -> {
            for (final String ending: endings)
                if (hasEnding (child, ending))
                    return child.isFile ();
            return false;
        });
        if (files == null)
            return new ArrayList<> ();
        Arrays.sort (files, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));
        return new ArrayList<> (Arrays.asList (files));
    }


    /**
     * Test the ending of a file ignoring the case.
     *
     * @param file The file
     * @param ending The ending in lower case
     * @return True if it matches
     */
    private static boolean hasEnding (final File file, final String ending)
    {
        return file.getName ().toLowerCase (Locale.US).endsWith (ending);
    }


    /**
     * Test if 2 files have the same name except of their ending.
     *
     * @param file1 The first file
     * @param file2 The second file
     * @return True if the names are identical ignoring the case
     */
    private static boolean hasSameName (final File file1, final File file2)
    {
        return FileUtils.getNameWithoutType (file1).equalsIgnoreCase (FileUtils.getNameWithoutType (file2));
    }


    /**
     * Get the middle of the key range of a zone. The key scaling of the envelope times is applied
     * for this key.
     *
     * @param zone The zone
     * @return The key
     */
    private static double getCenterKey (final ISampleZone zone)
    {
        return (zone.getKeyLow () + zone.getKeyHigh ()) / 2.0;
    }


    /**
     * Get the middle of the velocity range of a zone.
     *
     * @param zone The zone
     * @return The velocity
     */
    private static double getCenterVelocity (final ISampleZone zone)
    {
        return (zone.getVelocityLow () + zone.getVelocityHigh ()) / 2.0;
    }
}
