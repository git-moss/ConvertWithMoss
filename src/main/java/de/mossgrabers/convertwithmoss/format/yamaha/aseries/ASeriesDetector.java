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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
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

        try
        {
            if (sourceFile.isDirectory ())
                return this.readVolume (sourceFile, ASeriesVolume.readFolder (sourceFile), null);

            if (isProgramFile (sourceFile))
            {
                final File volumeFolder = sourceFile.getParentFile ().getParentFile ();
                return this.readVolume (sourceFile, ASeriesVolume.readFolder (volumeFolder), sourceFile.getName ());
            }

            return this.readDiskImage (sourceFile);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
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
            for (final ASeriesVolume volume: ASeriesDiskImage.readVolumes (sourceFile))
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
     * @param onlyProgram The name of the file of the only program to read, null to read all
     * @return The multi-samples
     * @throws IOException Could not read a file
     */
    List<IMultisampleSource> readVolume (final File sourceFile, final ASeriesVolume volume, final String onlyProgram) throws IOException
    {
        this.notifier.log ("IDS_ASERIES_READING_VOLUME", volume.getName ());

        final List<IMultisampleSource> results = new ArrayList<> ();
        final Map<String, ASeriesVolume.FileContent> programs = volume.getFiles (ASeriesFile.KIND_PROGRAM);
        for (final Map.Entry<String, ASeriesVolume.FileContent> programFile: programs.entrySet ())
        {
            if (this.isCancelled ())
                break;
            if (onlyProgram != null && !onlyProgram.equalsIgnoreCase (programFile.getKey ()))
                continue;

            final ASeriesProgram program;
            try
            {
                program = ASeriesProgram.read (programFile.getValue ().read ());
            }
            catch (final IOException ex)
            {
                this.notifier.logError ("IDS_ASERIES_BROKEN_FILE", programFile.getKey (), ex.getMessage ());
                continue;
            }

            String name = program.getName ();
            if (name.isBlank ())
                name = volume.getName () + " " + programFile.getKey ();

            final IGroup group = new DefaultGroup (name);
            for (final ASeriesProgram.Entry entry: program.getEntries ())
                if (entry.type () == ASeriesProgram.TYPE_SAMPLE_BANK)
                    for (final String member: this.readBankMembers (volume, entry.name ()))
                        this.addZone (group, volume, member, entry);
                else
                    this.addZone (group, volume, entry.name (), entry);

            if (group.getSampleZones ().isEmpty ())
            {
                this.notifier.logError ("IDS_ASERIES_EMPTY_PROGRAM", name);
                continue;
            }
            results.add (this.createSource (sourceFile, volume, name, group));
        }

        // A volume of samples without any program
        if (programs.isEmpty () && onlyProgram == null)
        {
            final IGroup group = new DefaultGroup (volume.getName ());
            for (final String sampleName: volume.getFiles (ASeriesFile.KIND_SAMPLE).keySet ())
                this.addZone (group, volume, sampleName, new ASeriesProgram.Entry (sampleName));
            if (!group.getSampleZones ().isEmpty ())
                results.add (this.createSource (sourceFile, volume, volume.getName (), group));
        }
        return results;
    }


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
     * Read the names of the samples of a sample bank.
     *
     * @param volume The volume
     * @param bankName The name of the sample bank
     * @return The names of the samples
     * @throws IOException Could not read the file
     */
    private List<String> readBankMembers (final ASeriesVolume volume, final String bankName) throws IOException
    {
        final byte [] data = volume.readFile (ASeriesFile.KIND_SAMPLE_BANK, bankName);
        final List<String> members = new ArrayList<> ();
        if (data == null || !ASeriesFile.KIND_SAMPLE_BANK.equals (ASeriesFile.getKind (data)) || data.length < 0x170)
        {
            this.notifier.logError ("IDS_ASERIES_MISSING_OBJECT", bankName);
            return members;
        }
        final int count = data[0x168] & 0xFF;
        for (int i = 0; i < count; i++)
        {
            final int offset = 0x170 + 20 * i;
            if (offset + 16 > data.length)
                break;
            members.add (ASeriesFile.readName (data, offset, ASeriesFile.NAME_LENGTH));
        }
        return members;
    }


    /**
     * Create the zone of a sample.
     *
     * @param group The group to which to add the zone
     * @param volume The volume
     * @param sampleName The name of the sample
     * @param entry The settings of the program for the sample
     * @throws IOException Could not read a file
     */
    private void addZone (final IGroup group, final ASeriesVolume volume, final String sampleName, final ASeriesProgram.Entry entry) throws IOException
    {
        final byte [] sampleData = volume.readFile (ASeriesFile.KIND_SAMPLE, sampleName);
        if (sampleData == null)
        {
            this.notifier.logError ("IDS_ASERIES_MISSING_OBJECT", sampleName);
            return;
        }
        final ASeriesSample sample;
        try
        {
            sample = ASeriesSample.read (sampleData);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_ASERIES_BROKEN_FILE", sampleName, ex.getMessage ());
            return;
        }

        final int keyLow = Math.max (sample.getKeyLow (), entry.keyLow ());
        final int keyHigh = Math.min (sample.getKeyHigh (), entry.keyHigh ());
        final int velocityLow = Math.max (Math.max (sample.getVelocityLow (), entry.velocityLow ()), 1);
        final int velocityHigh = Math.min (sample.getVelocityHigh (), entry.velocityHigh ());
        if (keyLow > keyHigh || velocityLow > velocityHigh)
            return;

        final Optional<InMemorySampleData> audio = this.readAudio (volume, sample);
        if (audio.isEmpty ())
            return;
        final int numFrames = audio.get ().getAudioMetadata ().getNumberOfSamples ();

        final ISampleZone zone = new DefaultSampleZone (sample.getName (), keyLow, keyHigh);
        zone.setSampleData (audio.get ());
        zone.setKeyRoot (sample.getOriginalKey ());
        if (sample.isFixedPitch ())
            zone.setKeyTracking (0);
        zone.setVelocityLow (velocityLow);
        zone.setVelocityHigh (velocityHigh);
        zone.setTuning (sample.getCoarseTune () + sample.getFineTuning () + entry.coarseOffset () + entry.keyShift () + entry.fineOffset () * 1.2 / 100.0);

        final int level = Math.clamp ((long) sample.getLevel () + entry.levelOffset (), 0, 127);
        zone.setGain (ASeriesLaws.levelToDb (level));
        zone.setPanning (Math.clamp ((sample.getPan () + entry.panOffset ()) / 64.0, -1.0, 1.0));
        zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (sample.getVelocitySensitivity () / 127.0, -1.0, 1.0));
        zone.setExclusiveGroup (sample.getAlternateGroup ());
        final int bendRange = sample.getBendRange ();
        zone.setBendUp (bendRange * 100);
        zone.setBendDown (-bendRange * 100);

        // Play range and loop
        final int start = Math.clamp (sample.getStart (), 0, numFrames);
        final int end = sample.getEnd () <= start ? numFrames : Math.min (sample.getEnd (), numFrames);
        zone.setStart (start);
        zone.setStop (end);
        final int loopMode = sample.getLoopMode ();
        switch (loopMode)
        {
            case ASeriesSample.LOOP_MODE_LOOP, ASeriesSample.LOOP_MODE_LOOP_THEN_END:
                final int loopStart = sample.getLoopStart ();
                final int loopEnd = loopStart + sample.getLoopLength () - 1;
                if (loopStart >= 0 && loopEnd > loopStart && loopEnd < numFrames)
                {
                    final ISampleLoop loop = new DefaultSampleLoop ();
                    loop.setStart (loopStart);
                    loop.setEnd (loopEnd);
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
            case 1:
                filterType = FilterType.LOW_PASS;
                poles = 1;
                break;
            case 2, 7:
                filterType = FilterType.LOW_PASS;
                poles = 2;
                break;
            case 3:
                filterType = FilterType.HIGH_PASS;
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
            case 6:
                filterType = FilterType.BAND_REJECTION;
                poles = 2;
                break;
            default:
                // Bypass or a peak/dip filter (equalizer)
                return null;
        }
        final double cutoff = ASeriesLaws.cutoffToFrequency (sample.getCutoff (), type);
        final IFilter filter = new DefaultFilter (filterType, poles, cutoff, Math.clamp (sample.getResonance () / 31.0, 0, 1));

        // The levels of the filter envelope are steps of the cutoff
        final int [] feg = sample.getFilterEnvelope ();
        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
        final double depth = createEnvelope (feg, ASeriesLaws.FILTER_ENVELOPE_TIME, cutoffModulator.getSource ());
        cutoffModulator.setDepth (depth * ASeriesLaws.CENTS_PER_CUTOFF_STEP / IEnvelope.MAX_ENVELOPE_DEPTH);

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
        final double depth = createEnvelope (sample.getPitchEnvelope (), ASeriesLaws.PITCH_ENVELOPE_TIME * Math.abs (range) / 12.0, pitchModulator.getSource ());
        pitchModulator.setDepth (Math.clamp (depth / 127.0 * range * 100.0 / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));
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
     * @param envelope The envelope to fill
     * @return The largest level with its sign, 0 if all levels are 0
     */
    private static double createEnvelope (final int [] values, final double timeAt0, final IEnvelope envelope)
    {
        int largest = 0;
        for (int i = 3; i < 7; i++)
            if (Math.abs (values[i]) > Math.abs (largest))
                largest = values[i];
        if (largest == 0)
            return 0;

        // An attack which ends at the sustain level is a decay from the initial level, which more
        // formats can express than an attack which falls
        if (values[4] == values[5] && Math.abs (values[3]) > Math.abs (values[4]))
        {
            envelope.setStartLevel (Math.max (0, values[3] / (double) largest));
            envelope.setAttackTime (0);
            envelope.setHoldLevel (Math.max (0, values[3] / (double) largest));
            envelope.setDecayTime (ASeriesLaws.envelopeRateToTime (values[0], values[4] - values[3], timeAt0));
        }
        else
        {
            envelope.setStartLevel (Math.max (0, values[3] / (double) largest));
            envelope.setAttackTime (ASeriesLaws.envelopeRateToTime (values[0], values[4] - values[3], timeAt0));
            envelope.setHoldLevel (Math.max (0, values[4] / (double) largest));
            envelope.setDecayTime (ASeriesLaws.envelopeRateToTime (values[1], values[5] - values[4], timeAt0));
        }
        envelope.setSustainLevel (Math.max (0, values[5] / (double) largest));
        envelope.setReleaseTime (ASeriesLaws.envelopeRateToTime (values[2], values[6] - values[5], timeAt0));
        envelope.setEndLevel (Math.max (0, values[6] / (double) largest));
        return largest;
    }


    /**
     * Create the LFO of a zone. The one LFO of the sample modulates the pitch, the amplitude and the
     * cutoff with their own depths. The amplitude and cutoff modulation only lower the level and the
     * cutoff, the model modulates up and down, therefore half of the range is used as the depth.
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
            final double cents = values[5] * ASeriesLaws.LFO_PITCH_CENTS * ((values[3] & 4) != 0 ? -1 : 1);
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
            final double cents = values[4] * ASeriesLaws.LFO_CUTOFF_STEPS / 2.0 * ASeriesLaws.CENTS_PER_CUTOFF_STEP * ((values[3] & 2) != 0 ? -1 : 1);
            cutoffModulator.setDepth (cents / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
    }


    /**
     * Read the audio of a sample: one wave (mono) or 2 waves (stereo).
     *
     * @param volume The volume
     * @param sample The sample
     * @return The audio, empty if a wave is missing
     * @throws IOException Could not read a file
     */
    private Optional<InMemorySampleData> readAudio (final ASeriesVolume volume, final ASeriesSample sample) throws IOException
    {
        final ASeriesWave left = this.readWave (volume, sample.getLeftWaveName ());
        if (left == null)
            return Optional.empty ();
        final String rightName = sample.getRightWaveName ();
        final ASeriesWave right = rightName.isBlank () ? null : this.readWave (volume, rightName);

        final int sampleRate = left.getSampleRate () > 0 ? left.getSampleRate () : sample.getSampleRate ();
        final byte [] leftAudio = left.getAudio ();
        if (right == null)
        {
            final int numFrames = leftAudio.length / 2;
            final byte [] pcm = new byte [numFrames * 2];
            for (int i = 0; i < numFrames; i++)
            {
                pcm[2 * i] = leftAudio[2 * i + 1];
                pcm[2 * i + 1] = leftAudio[2 * i];
            }
            return Optional.of (new InMemorySampleData (new DefaultAudioMetadata (1, sampleRate, 16, numFrames), pcm));
        }

        final byte [] rightAudio = right.getAudio ();
        final int numFrames = Math.min (leftAudio.length, rightAudio.length) / 2;
        final byte [] pcm = new byte [numFrames * 4];
        for (int i = 0; i < numFrames; i++)
        {
            pcm[4 * i] = leftAudio[2 * i + 1];
            pcm[4 * i + 1] = leftAudio[2 * i];
            pcm[4 * i + 2] = rightAudio[2 * i + 1];
            pcm[4 * i + 3] = rightAudio[2 * i];
        }
        return Optional.of (new InMemorySampleData (new DefaultAudioMetadata (2, sampleRate, 16, numFrames), pcm));
    }


    private ASeriesWave readWave (final ASeriesVolume volume, final String waveName) throws IOException
    {
        final byte [] data = volume.readFile (ASeriesFile.KIND_WAVE, waveName);
        if (data == null)
        {
            this.notifier.logError ("IDS_ASERIES_MISSING_OBJECT", waveName);
            return null;
        }
        try
        {
            return ASeriesWave.read (data);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_ASERIES_BROKEN_FILE", waveName, ex.getMessage ());
            return null;
        }
    }


    private static boolean isProgramFile (final File file)
    {
        if (!file.isFile ())
            return false;
        final File parent = file.getParentFile ();
        return parent != null && ASeriesFile.KIND_PROGRAM.equals (parent.getName ().toUpperCase (Locale.US)) && parent.getParentFile () != null && ASeriesVolume.isVolumeFolder (parent.getParentFile ());
    }
}
