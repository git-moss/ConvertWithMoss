// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntToDoubleFunction;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultLfo;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;


/**
 * Detects programs of the Yamaha A3000/A4000/A5000 samplers: in folders which contain volumes (a
 * folder with the sub-folders PROG, SBNK, SMPL, e.g. copied from a disk or exported by an emulator)
 * and in hard disk images of the A4000/A5000 (*.hds, *.img). Each program becomes a multi-sample. A
 * volume without programs becomes one multi-sample with all of its samples.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesDetector extends AbstractDetector<MetadataSettingsUI>
{
    /**
     * Creates an object from the content of its file.
     *
     * @param <T> The type of the object
     */
    @FunctionalInterface
    private interface ObjectParser<T>
    {
        /**
         * Create the object.
         *
         * @param data The content of the file
         * @return The object
         * @throws IOException The content is not valid
         */
        T parse (byte [] data) throws IOException;
    }


    /**
     * The audio of a wave (mono) or 2 waves (stereo).
     *
     * @param sampleData The sample data
     * @param numFrames The number of sample frames
     */
    private record Audio (ISampleData sampleData, int numFrames)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ASeriesDetector (final INotifier notifier)
    {
        super ("Yamaha A4000/A5000", "ASeries", notifier, new MetadataSettingsUI ("ASeries"), ".hds", ".img");
    }


    /** {@inheritDoc} */
    @Override
    protected Optional<List<File>> listFiles (final File folder, final String... endings)
    {
        // A volume is processed as a whole
        if (ASeriesVolume.isVolumeFolder (folder))
            return Optional.of (Collections.singletonList (folder));

        final File [] children = folder.listFiles ();
        if (children == null)
            return Optional.empty ();
        Arrays.sort (children, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));

        final List<File> matchingFiles = new ArrayList<> ();
        for (final File child: children)
        {
            if (this.isCancelled ())
                break;
            if (child.isDirectory ())
            {
                if (ASeriesVolume.isVolumeFolder (child))
                    matchingFiles.add (child);
                else
                    this.detect (child);
            }
            else if (this.matchesFileEnding (child))
                matchingFiles.add (child);
        }
        return Optional.of (matchingFiles);
    }


    /** {@inheritDoc} */
    @Override
    protected boolean matchesFileEnding (final File file)
    {
        if (ASeriesVolume.isVolumeFolder (file) || isProgramFile (file))
            return true;
        return super.matchesFileEnding (file);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        if (sourceFile.isDirectory ())
            return this.readVolume (sourceFile, ASeriesVolume.readFolder (sourceFile), null);

        if (isProgramFile (sourceFile))
        {
            final File volumeFolder = sourceFile.getParentFile ().getParentFile ();
            return this.readVolume (sourceFile, ASeriesVolume.readFolder (volumeFolder), ASeriesVolume.getObjectName (sourceFile));
        }

        return this.readDiskImage (sourceFile);
    }


    /**
     * Read all programs of all volumes of a hard disk image.
     *
     * @param sourceFile The disk image
     * @return The multi-samples
     */
    public List<IMultisampleSource> readDiskImage (final File sourceFile)
    {
        if (!ASeriesDiskImage.isDiskImage (sourceFile))
        {
            this.notifier.logError ("IDS_ASERIES_NOT_A_DISK_IMAGE", sourceFile.getName ());
            return Collections.emptyList ();
        }
        try
        {
            final List<IMultisampleSource> results = new ArrayList<> ();
            for (final ASeriesVolume volume: ASeriesDiskImage.readVolumes (sourceFile, this.notifier))
            {
                if (this.isCancelled ())
                    break;
                results.addAll (this.readVolume (sourceFile, volume, null));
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
     * Read the programs of a volume.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume
     * @param onlyProgram The object name of the only program to read, null to read all
     * @return The multi-samples
     */
    private List<IMultisampleSource> readVolume (final File sourceFile, final ASeriesVolume volume, final String onlyProgram)
    {
        this.notifier.log ("IDS_ASERIES_READING_VOLUME", volume.getName ());

        // The samples of all programs of the volume which play the same waves share their audio
        final Map<List<String>, Optional<Audio>> audioCache = new HashMap<> ();
        final List<IMultisampleSource> results = new ArrayList<> ();
        final Set<String> programNames = volume.getFiles (ASeriesFile.KIND_PROGRAM).keySet ();
        for (final String programName: programNames)
        {
            if (this.isCancelled ())
                break;
            if (onlyProgram != null && !onlyProgram.equals (programName))
                continue;

            final Optional<ASeriesProgram> program = this.readObject (volume, ASeriesFile.KIND_PROGRAM, programName, ASeriesProgram::read);
            if (program.isEmpty ())
                continue;

            String name = program.get ().getName ();
            if (name.isBlank ())
                name = volume.getName () + " " + programName;

            final IGroup group = new DefaultGroup (name);
            for (final ASeriesProgram.Entry entry: program.get ().getEntries ())
                this.addZones (group, volume, entry, audioCache);

            if (group.getSampleZones ().isEmpty ())
            {
                this.notifier.logError ("IDS_ASERIES_EMPTY_PROGRAM", name);
                continue;
            }
            results.add (this.createSource (sourceFile, volume, name, group));
        }

        // A volume of samples without any program
        if (programNames.isEmpty () && onlyProgram == null)
        {
            final IGroup group = new DefaultGroup (volume.getName ());
            for (final String sampleName: volume.getFiles (ASeriesFile.KIND_SAMPLE).keySet ())
                this.addZones (group, volume, new ASeriesProgram.Entry (sampleName), audioCache);
            if (!group.getSampleZones ().isEmpty ())
                results.add (this.createSource (sourceFile, volume, volume.getName (), group));
        }
        return results;
    }


    /**
     * Create the multi-sample of a program or of a volume without programs.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume which contains the samples
     * @param name The name of the multi-sample
     * @param group The group with all zones
     * @return The multi-sample
     */
    private IMultisampleSource createSource (final File sourceFile, final ASeriesVolume volume, final String name, final IGroup group)
    {
        final String [] parts = volume.getPartitionName ().isBlank () ? new String []
        {
            name,
            volume.getName ()
        } : new String []
        {
            name,
            volume.getName (),
            volume.getPartitionName ()
        };
        return this.createMultisampleSource (sourceFile, parts, name, new ArrayList<> (List.of (group)));
    }


    /**
     * Read an object of a volume. An error is logged if this is not possible, the other objects of
     * the volume are not affected by it.
     *
     * @param <T> The type of the object
     * @param volume The volume
     * @param kind The kind of the object
     * @param objectName The name of the object
     * @param parser Creates the object
     * @return The object, empty if it is missing or damaged
     */
    private <T> Optional<T> readObject (final ASeriesVolume volume, final String kind, final String objectName, final ObjectParser<T> parser)
    {
        try
        {
            final Optional<byte []> data = volume.readFile (kind, objectName);
            if (data.isPresent ())
                return Optional.of (parser.parse (data.get ()));
            this.notifier.logError ("IDS_ASERIES_MISSING_OBJECT", objectName);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_ASERIES_BROKEN_FILE", objectName, ex.getMessage ());
        }
        return Optional.empty ();
    }


    /**
     * Create the zones of a sample or of all samples of a sample bank which is assigned to a
     * program.
     *
     * @param group The group to which to add the zones
     * @param volume The volume
     * @param entry The assignment of the program
     * @param audioCache The audio of the volume which was already read
     */
    private void addZones (final IGroup group, final ASeriesVolume volume, final ASeriesProgram.Entry entry, final Map<List<String>, Optional<Audio>> audioCache)
    {
        if (!entry.isSampleBank ())
        {
            final Optional<ASeriesSample> sample = this.readObject (volume, ASeriesFile.KIND_SAMPLE, entry.getName (), ASeriesSample::read);
            if (sample.isPresent ())
                this.addZone (group, volume, sample.get (), entry, audioCache);
            return;
        }

        final Optional<ASeriesSampleBank> bank = this.readObject (volume, ASeriesFile.KIND_SAMPLE_BANK, entry.getName (), ASeriesSampleBank::read);
        if (bank.isEmpty ())
            return;
        for (final String sampleName: bank.get ().getSampleNames ())
        {
            final Optional<ASeriesSample> sample = this.readObject (volume, ASeriesFile.KIND_SAMPLE, sampleName, ASeriesSample::read);
            if (sample.isPresent ())
            {
                bank.get ().applyTo (sample.get ());
                this.addZone (group, volume, sample.get (), entry, audioCache);
            }
        }
    }


    /**
     * Create the zone of a sample.
     *
     * @param group The group to which to add the zone
     * @param volume The volume
     * @param sample The sample
     * @param entry The settings of the program for the sample
     * @param audioCache The audio of the volume which was already read
     */
    private void addZone (final IGroup group, final ASeriesVolume volume, final ASeriesSample sample, final ASeriesProgram.Entry entry, final Map<List<String>, Optional<Audio>> audioCache)
    {
        // The program moves the key range together with the original key and then limits it
        final int keyShift = entry.getKeyShift ();
        final int keyLow = Math.max (sample.getKeyLow () + keyShift, entry.getKeyLow ());
        final int keyHigh = Math.min (sample.getKeyHigh () + keyShift, entry.getKeyHigh ());
        final int velocityLow = Math.max (Math.max (sample.getVelocityLow (), entry.getVelocityLow ()), 1);
        final int velocityHigh = Math.min (sample.getVelocityHigh (), entry.getVelocityHigh ());
        if (keyLow > keyHigh || velocityLow > velocityHigh)
            return;

        final Optional<Audio> audio = this.readAudio (volume, sample, audioCache);
        if (audio.isEmpty ())
            return;
        final int numFrames = audio.get ().numFrames ();

        entry.applyTo (sample);

        final ISampleZone zone = new DefaultSampleZone (sample.getName (), keyLow, keyHigh);
        zone.setSampleData (audio.get ().sampleData ());
        if (sample.isFixedPitch ())
            zone.setKeyTracking (0);
        zone.setVelocityLow (velocityLow);
        zone.setVelocityHigh (velocityHigh);

        // An original key which was moved out of the MIDI range is replaced by the tuning
        final int originalKey = sample.getOriginalKey () + keyShift;
        final int keyRoot = Math.clamp (originalKey, 0, 127);
        zone.setKeyRoot (keyRoot);
        zone.setTuning (sample.getCoarseTune () + sample.getFineTuning () + entry.getTuning () + keyRoot - originalKey);

        zone.setGain (ASeriesLaws.levelToDb (sample.getLevel ()) + ASeriesLaws.filterGainToDb (sample.getFilterGain ()));
        final int pan = sample.getPan ();
        zone.setPanning (pan <= ASeriesSample.PAN_RANDOM ? 0 : Math.clamp (pan / 63.0, -1.0, 1.0));
        zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (sample.getVelocitySensitivity () / 127.0, -1.0, 1.0));
        zone.setExclusiveGroup (sample.getAlternateGroup ());
        final int bendRange = sample.getBendRange ();
        zone.setBendUp (bendRange * 100);
        zone.setBendDown (-bendRange * 100);

        // Play range and loop
        final int start = Math.clamp (sample.getStart (), 0, numFrames - 1);
        final int end = sample.getEnd () <= start ? numFrames : Math.min (sample.getEnd (), numFrames);
        zone.setStart (start);
        zone.setStop (end);
        final int loopMode = sample.getLoopMode ();
        switch (loopMode)
        {
            case ASeriesSample.LOOP_MODE_LOOP, ASeriesSample.LOOP_MODE_LOOP_THEN_END:
                int loopStart = sample.getLoopStart ();
                int loopEnd = loopStart + sample.getLoopLength ();
                // The device repeats the whole play range if the loop is not a part of it
                if (loopStart < start || loopEnd > end || loopEnd <= loopStart)
                {
                    loopStart = start;
                    loopEnd = end;
                }
                if (loopEnd - loopStart > 1)
                {
                    final ISampleLoop loop = new DefaultSampleLoop ();
                    loop.setStart (loopStart);
                    loop.setEnd (loopEnd - 1);
                    loop.setLoopUntilRelease (loopMode == ASeriesSample.LOOP_MODE_LOOP_THEN_END);
                    zone.addLoop (loop);
                }
                break;
            case ASeriesSample.LOOP_MODE_REVERSE:
                zone.setReversed (true);
                break;
            case ASeriesSample.LOOP_MODE_ONE_SHOT:
                zone.setOneShot (true);
                break;
            case ASeriesSample.LOOP_MODE_REVERSE_ONE_SHOT:
                zone.setReversed (true);
                zone.setOneShot (true);
                break;
            default:
                // No loop
                break;
        }

        // Amplitude envelope
        final int [] aeg = sample.getAmplitudeEnvelope ();
        final double sustain = ASeriesLaws.levelToAmplitude (aeg[3]);
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        envelope.setAttackTime (ASeriesLaws.attackRateToTime (aeg[0]));
        envelope.setDecayTime (ASeriesLaws.decayRateToDecayTime (aeg[1], sustain));
        envelope.setSustainLevel (sustain);
        envelope.setReleaseTime (ASeriesLaws.decayRateToTime (aeg[2]));

        final IFilter filter = createFilter (zone, sample);
        createPitchEnvelope (zone, sample);
        createLfo (zone, sample, filter);
        group.addSampleZone (zone);
    }


    /**
     * Create the filter of a zone with its envelope.
     *
     * @param zone The zone
     * @param sample The sample
     * @return The filter or null if the type is not supported
     */
    private static IFilter createFilter (final ISampleZone zone, final ASeriesSample sample)
    {
        final int type = sample.getFilterType ();
        final FilterType filterType;
        final int poles;
        switch (type)
        {
            case ASeriesSample.FILTER_LOW_PASS_12:
                filterType = FilterType.LOW_PASS;
                poles = 2;
                break;
            case ASeriesSample.FILTER_LOW_PASS_18:
                filterType = FilterType.LOW_PASS;
                poles = 3;
                break;
            case ASeriesSample.FILTER_LOW_PASS_24:
                filterType = FilterType.LOW_PASS;
                poles = 4;
                break;
            case ASeriesSample.FILTER_HIGH_PASS_12:
                filterType = FilterType.HIGH_PASS;
                poles = 2;
                break;
            case ASeriesSample.FILTER_HIGH_PASS_24:
                filterType = FilterType.HIGH_PASS;
                poles = 4;
                break;
            case ASeriesSample.FILTER_BAND_PASS:
                filterType = FilterType.BAND_PASS;
                poles = 2;
                break;
            case ASeriesSample.FILTER_BAND_REJECTION:
                filterType = FilterType.BAND_REJECTION;
                poles = 2;
                break;
            default:
                // Bypass or a peak/dip filter (equalizer)
                return null;
        }

        final int cutoff = sample.getCutoff ();
        final int maximum = ASeriesLaws.getMaximumCutoff (type, sample.getResonance ());
        final double frequency = ASeriesLaws.cutoffToFrequency (type, Math.min (cutoff, maximum));
        final IFilter filter = new DefaultFilter (filterType, poles, frequency, ASeriesLaws.settingToResonance (type, sample.getResonance ()));

        // The levels of the filter envelope are steps of the cutoff. Levels above the maximum are
        // only limited if the filter is already open, otherwise the times would not match anymore
        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
        final IntToDoubleFunction toCents = level -> {
            final int value = cutoff < maximum ? cutoff + level : Math.min (cutoff + level, maximum);
            return ASeriesLaws.factorToCents (ASeriesLaws.cutoffToFrequency (type, value) / frequency);
        };
        final double depth = createEnvelope (sample.getFilterEnvelope (), ASeriesLaws.FILTER_ENVELOPE_TIME, toCents, cutoffModulator.getSource ());
        cutoffModulator.setDepth (Math.clamp (depth / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));

        zone.setFilter (filter);
        return filter;
    }


    /**
     * Create the pitch envelope of a zone. A level of 127 is the range of the envelope.
     *
     * @param zone The zone
     * @param sample The sample
     */
    private static void createPitchEnvelope (final ISampleZone zone, final ASeriesSample sample)
    {
        final int range = sample.getPitchEnvelopeRange ();
        if (range == 0)
            return;
        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        // The pitch moves with a constant speed: the time of a move over 127 levels is that of a
        // range of 12 semi-tones scaled to the range
        final double timeAt0 = ASeriesLaws.PITCH_ENVELOPE_TIME * Math.abs (range) / 12.0;
        final double depth = createEnvelope (sample.getPitchEnvelope (), timeAt0, level -> level / 127.0 * range * 100.0, pitchModulator.getSource ());
        pitchModulator.setDepth (Math.clamp (depth / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));
    }


    /**
     * Fill an envelope from the rates and levels of a pitch or filter envelope. The device moves
     * from the initial level to the attack level, then to the sustain level and after the key is
     * released to the release level; the levels are bipolar. The envelope of the model is unipolar,
     * the levels are therefore scaled by the largest one, levels with the other sign become 0.
     *
     * @param values The attack, decay and release rate, the initial, attack, sustain and release
     *            level
     * @param timeAt0 The time of a move over 127 levels at rate 0
     * @param toCents Converts a level to the change of the pitch or cutoff in cents
     * @param envelope The envelope to fill
     * @return The largest change in cents with its sign, 0 if the envelope has no effect
     */
    private static double createEnvelope (final int [] values, final double timeAt0, final IntToDoubleFunction toCents, final IEnvelope envelope)
    {
        final double [] levels = new double [4];
        double largest = 0;
        for (int i = 0; i < levels.length; i++)
        {
            levels[i] = toCents.applyAsDouble (values[3 + i]);
            if (Math.abs (levels[i]) > Math.abs (largest))
                largest = levels[i];
        }
        if (Math.abs (largest) < 1)
            return 0;
        for (int i = 0; i < levels.length; i++)
            levels[i] = Math.max (0, levels[i] / largest);

        // An attack which ends at the sustain level is a decay from the initial level, which more
        // formats can express than an attack which falls
        if (values[4] == values[5] && Math.abs (values[3]) > Math.abs (values[4]))
        {
            envelope.setAttackTime (0);
            envelope.setHoldLevel (levels[0]);
            envelope.setDecayTime (ASeriesLaws.envelopeRateToTime (values[0], values[4] - values[3], timeAt0));
        }
        else
        {
            envelope.setAttackTime (ASeriesLaws.envelopeRateToTime (values[0], values[4] - values[3], timeAt0));
            envelope.setHoldLevel (levels[1]);
            envelope.setDecayTime (ASeriesLaws.envelopeRateToTime (values[1], values[5] - values[4], timeAt0));
        }
        envelope.setStartLevel (levels[0]);
        envelope.setSustainLevel (levels[2]);
        envelope.setReleaseTime (ASeriesLaws.envelopeRateToTime (values[2], values[6] - values[5], timeAt0));
        envelope.setEndLevel (levels[3]);
        return largest;
    }


    /**
     * Create the LFO of a zone. The one LFO of the sample modulates the pitch, the amplitude and
     * the cutoff with their own depths. The amplitude and cutoff modulation only lower the level
     * and the cutoff, the model modulates up and down, therefore half of the range is used as the
     * depth.
     *
     * @param zone The zone
     * @param sample The sample
     * @param filter The filter of the zone, null if none
     */
    private static void createLfo (final ISampleZone zone, final ASeriesSample sample, final IFilter filter)
    {
        final int [] values = sample.getLfo ();
        final int speed = values[1];
        if (speed == 0 || speed == 64 || values[4] == 0 && values[5] == 0 && values[6] == 0)
            return;

        final ILfo lfo = new DefaultLfo ();
        lfo.setWaveform (switch (values[0])
        {
            case 0 -> LfoWaveform.SAWTOOTH_UP;
            case 2 -> LfoWaveform.SQUARE;
            case 3 -> LfoWaveform.RANDOM;
            default -> LfoWaveform.TRIANGLE;
        });
        lfo.setRate (ASeriesLaws.lfoSpeedToRate (speed));
        lfo.setDelay (ASeriesLaws.lfoDelayToTime (values[2]));
        lfo.setFadeIn (ASeriesLaws.lfoDelayToFadeIn (values[2]));
        lfo.setKeySync ((values[3] & 1) != 0);

        if (values[5] > 0)
        {
            final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
            pitchModulator.setSource (lfo);
            final double cents = values[5] * ASeriesLaws.LFO_PITCH_CENTS * ((values[3] & 4) == 0 ? 1 : -1);
            pitchModulator.setDepth (cents / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
        if (values[6] > 0)
        {
            final ILfoModulator amplitudeModulator = zone.getAmplitudeLfoModulator ();
            amplitudeModulator.setSource (lfo);
            amplitudeModulator.setDepth (values[6] * ASeriesLaws.LFO_AMPLITUDE_DB / 2.0 / ILfoModulator.MAX_VOLUME_DEPTH);
        }
        if (values[4] > 0 && filter != null)
        {
            final ILfoModulator cutoffModulator = filter.getCutoffLfoModulator ();
            cutoffModulator.setSource (lfo);
            final double cents = values[4] * ASeriesLaws.LFO_CUTOFF_STEPS / 2.0 * ASeriesLaws.CENTS_PER_CUTOFF_STEP * ((values[3] & 2) == 0 ? 1 : -1);
            cutoffModulator.setDepth (cents / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
    }


    /**
     * Read the audio of a sample: one wave (mono) or 2 waves (stereo). If only one of the waves of
     * a stereo sample can be read, the sample becomes mono.
     *
     * @param volume The volume
     * @param sample The sample
     * @param audioCache The audio which was already read by the names of its waves, empty if it
     *            cannot be read
     * @return The audio, empty if it cannot be read
     */
    private Optional<Audio> readAudio (final ASeriesVolume volume, final ASeriesSample sample, final Map<List<String>, Optional<Audio>> audioCache)
    {
        final List<String> waveNames = new ArrayList<> ();
        waveNames.add (sample.getLeftWaveName ());
        if (!sample.getRightWaveName ().isBlank ())
            waveNames.add (sample.getRightWaveName ());

        return audioCache.computeIfAbsent (waveNames, _ -> {
            final List<ASeriesWave> waves = new ArrayList<> ();
            for (final String waveName: waveNames)
                this.readObject (volume, ASeriesFile.KIND_WAVE, waveName, ASeriesWave::read).ifPresent (waves::add);
            return waves.isEmpty () ? Optional.empty () : Optional.of (createAudio (waves, sample.getSampleRate ()));
        });
    }


    /**
     * Interleave the audio of the waves.
     *
     * @param waves The wave of each channel
     * @param defaultSampleRate The sample rate to use if the waves do not contain it
     * @return The audio
     */
    private static Audio createAudio (final List<ASeriesWave> waves, final int defaultSampleRate)
    {
        final int numChannels = waves.size ();
        int numFrames = Integer.MAX_VALUE;
        for (final ASeriesWave wave: waves)
            numFrames = Math.min (numFrames, wave.getAudio ().length / 2);

        // The device stores the audio big-endian
        final byte [] pcm = new byte [numFrames * numChannels * 2];
        for (int channel = 0; channel < numChannels; channel++)
        {
            final byte [] audio = waves.get (channel).getAudio ();
            for (int i = 0; i < numFrames; i++)
            {
                final int offset = (i * numChannels + channel) * 2;
                pcm[offset] = audio[2 * i + 1];
                pcm[offset + 1] = audio[2 * i];
            }
        }

        final int sampleRate = waves.get (0).getSampleRate ();
        final IAudioMetadata audioMetadata = new DefaultAudioMetadata (numChannels, sampleRate > 0 ? sampleRate : defaultSampleRate, 16, numFrames);
        return new Audio (new InMemorySampleData (audioMetadata, pcm), numFrames);
    }


    /**
     * Test if a file is a program in the PROG folder of a volume.
     *
     * @param file The file to test
     * @return True if it is a program file
     */
    private static boolean isProgramFile (final File file)
    {
        if (!ASeriesVolume.isObjectFile (file))
            return false;
        final File parent = file.getParentFile ();
        return parent != null && ASeriesFile.KIND_PROGRAM.equals (parent.getName ().toUpperCase (Locale.US)) && parent.getParentFile () != null && ASeriesVolume.isVolumeFolder (parent.getParentFile ());
    }
}
