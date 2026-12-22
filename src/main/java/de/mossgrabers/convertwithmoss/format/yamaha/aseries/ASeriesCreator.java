// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;


/**
 * Creates programs for the Yamaha A4000/A5000 samplers (the A3000 loads them as well, with the
 * restrictions of its firmware). Each multi-sample becomes a volume with one program and a sample
 * for each zone, a library becomes one volume with a program for each multi-sample (up to 128 per
 * volume). The volumes are written into a hard disk image (*.hds), which the A4000/A5000 mounts as a
 * SCSI disk, or as folders (PROG, SBNK, SMPL, ...) which a disk emulator or an emulator of the
 * sampler turns into a disk.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesCreator extends AbstractCreator<ASeriesCreatorUI>
{
    private static final int                    MAX_SAMPLE_RATE    = 48000;
    private static final DestinationAudioFormat DESTINATION_FORMAT = new DestinationAudioFormat (new int []
    {
        16
    }, MAX_SAMPLE_RATE, false);
    private static final String                 IMAGE_ENDING       = "hds";
    private static final int                    WAVE_BASE_LENGTH   = 14;
    private static final int                    LOOP_GUARD         = 8;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ASeriesCreator (final INotifier notifier)
    {
        super ("Yamaha A4000/A5000", "ASeries", notifier, new ASeriesCreatorUI ("ASeries"));
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.write (destinationFolder, multisampleSource.getName (), List.of (multisampleSource));
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        this.write (destinationFolder, libraryName, multisampleSources);
    }


    /**
     * Write the multi-samples into volumes of up to 128 programs.
     *
     * @param destinationFolder The destination folder
     * @param name The name of the volume(s) and of the disk image
     * @param multisampleSources The multi-samples
     * @throws IOException Could not write
     */
    private void write (final File destinationFolder, final String name, final List<IMultisampleSource> multisampleSources) throws IOException
    {
        final List<ASeriesVolume> volumes = new ArrayList<> ();
        final int numVolumes = (multisampleSources.size () + ASeriesProgram.MAX_PROGRAMS - 1) / ASeriesProgram.MAX_PROGRAMS;
        for (int v = 0; v < numVolumes; v++)
        {
            final String volumeName = numVolumes == 1 ? name : createVolumeName (name, v + 1);
            final ASeriesVolume volume = new ASeriesVolume (ASeriesFile.toDeviceName (volumeName, ASeriesFile.NAME_LENGTH), "");
            final Set<String> usedSampleNames = new HashSet<> ();
            final Set<String> usedWaveNames = new HashSet<> ();
            final Map<ISampleData, Map<Long, String []>> writtenWaves = new IdentityHashMap<> ();
            final int first = v * ASeriesProgram.MAX_PROGRAMS;
            final int last = Math.min (first + ASeriesProgram.MAX_PROGRAMS, multisampleSources.size ());
            for (int i = first; i < last; i++)
            {
                if (this.isCancelled ())
                    return;
                final IMultisampleSource multisampleSource = multisampleSources.get (i);
                this.notifier.log ("IDS_ASERIES_WRITING_PROGRAM", multisampleSource.getName ());
                this.addProgram (volume, i - first + 1, multisampleSource, usedSampleNames, usedWaveNames, writtenWaves);
            }
            volumes.add (volume);
        }

        if (this.settingsConfiguration.isWriteFolder ())
        {
            final File folder = this.createUniqueFilename (destinationFolder, name, "");
            if (!folder.mkdirs ())
                throw new IOException ("Could not create folder: " + folder.getAbsolutePath ());
            this.notifier.log ("IDS_NOTIFY_STORING", folder.getAbsolutePath ());
            for (final ASeriesVolume volume: volumes)
                volume.writeFolder (folder);
        }
        else
        {
            final File imageFile = this.createUniqueFilename (destinationFolder, name, IMAGE_ENDING);
            this.notifier.log ("IDS_NOTIFY_STORING", imageFile.getAbsolutePath ());
            ASeriesDiskImage.writeVolumes (imageFile, ASeriesFile.toDeviceName (name, ASeriesFile.NAME_LENGTH), volumes);
        }
        this.notifier.log ("IDS_NOTIFY_PROGRESS_DONE");
    }


    private static String createVolumeName (final String name, final int number)
    {
        final String suffix = " " + number;
        final String shortName = ASeriesFile.toDeviceName (name, ASeriesFile.NAME_LENGTH - suffix.length ());
        return shortName + suffix;
    }


    /**
     * Add a program with the samples and waves of a multi-sample to a volume.
     *
     * @param volume The volume
     * @param number The number of the program
     * @param multisampleSource The multi-sample
     * @param usedSampleNames The names of the samples which are already used in the volume
     * @param usedWaveNames The names of the waves which are already used in the volume
     * @param writtenWaves The names of the waves which were already written to the volume by their
     *            audio and loop
     * @throws IOException Could not convert the audio
     */
    private void addProgram (final ASeriesVolume volume, final int number, final IMultisampleSource multisampleSource, final Set<String> usedSampleNames, final Set<String> usedWaveNames, final Map<ISampleData, Map<Long, String []>> writtenWaves) throws IOException
    {
        // Samples above the maximum sample rate are reduced, the positions of their zones need to
        // follow
        this.recalculateSamplePositions (multisampleSource, 1, MAX_SAMPLE_RATE);

        final ASeriesProgram program = new ASeriesProgram (ASeriesFile.toDeviceName (multisampleSource.getName (), ASeriesProgram.PROGRAM_NAME_LENGTH));

        for (final IGroup group: multisampleSource.getNonEmptyGroups (true))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (this.isCancelled ())
                    return;
                final Optional<ISampleData> sampleData = zone.getSampleData ();
                if (sampleData.isEmpty ())
                {
                    this.notifier.logError (IDS_NOTIFY_ERR_MISSING_SAMPLE_DATA, zone.getName ());
                    continue;
                }

                this.logResampling (zone, DESTINATION_FORMAT);
                final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData.get (), DESTINATION_FORMAT);
                final int numChannels = waveFile.getFormatChunk ().getNumberOfChannels ();
                if (numChannels > 2)
                {
                    this.notifier.logError ("IDS_NOTIFY_ERR_MONO", Integer.toString (numChannels), zone.getName ());
                    continue;
                }
                final int sampleRate = waveFile.getFormatChunk ().getSampleRate ();
                final byte [] pcm = waveFile.getDataChunk ().getData ();
                final int numFrames = pcm.length / (2 * numChannels);
                if (numFrames == 0)
                    continue;

                final ASeriesSample sample = createSample (zone, numFrames, sampleRate);
                sample.setOutput (this.settingsConfiguration.isSendToEffect () ? ASeriesSample.OUTPUT_EFFECT_1 : ASeriesSample.OUTPUT_STEREO);
                final String sampleName = createUniqueName (zone.getName (), ASeriesFile.NAME_LENGTH, usedSampleNames);
                sample.setName (sampleName);

                // Zones of all programs of the volume which play the same audio share the waves. The
                // loop must be identical as well since its continuation is stored in the wave
                final boolean isLooped = sample.getLoopMode () == ASeriesSample.LOOP_MODE_LOOP || sample.getLoopMode () == ASeriesSample.LOOP_MODE_LOOP_THEN_END;
                final int loopStart = isLooped ? sample.getLoopStart () : -1;
                final int loopEnd = isLooped ? loopStart + sample.getLoopLength () : -1;
                final Map<Long, String []> wavesByLoop = writtenWaves.computeIfAbsent (sampleData.get (), _ -> new HashMap<> ());
                final Long loopKey = Long.valueOf ((long) loopStart << 32 | loopEnd & 0xFFFFFFFFL);
                String [] waveNames = wavesByLoop.get (loopKey);
                if (waveNames == null)
                {
                    final String base = createUniqueName (zone.getName (), WAVE_BASE_LENGTH, usedWaveNames);
                    waveNames = new String [numChannels];
                    for (int channel = 0; channel < numChannels; channel++)
                    {
                        waveNames[channel] = padRight (base, WAVE_BASE_LENGTH) + (channel == 0 ? "-L" : "-R");
                        final byte [] audio = extractChannel (pcm, numChannels, channel, numFrames, loopStart, loopEnd);
                        final ASeriesWave wave = new ASeriesWave (waveNames[channel], sampleRate, audio);
                        volume.addFile (ASeriesFile.KIND_WAVE, waveNames[channel], wave.write (sample, channel == 1));
                    }
                    wavesByLoop.put (loopKey, waveNames);
                }
                sample.setWaveNames (waveNames[0], waveNames.length > 1 ? waveNames[1] : null);
                sample.setUsed ();
                volume.addFile (ASeriesFile.KIND_SAMPLE, sampleName, sample.getData ());
                program.getEntries ().add (new ASeriesProgram.Entry (sampleName));
            }

        if (program.getEntries ().isEmpty ())
        {
            this.notifier.logError ("IDS_ASERIES_EMPTY_PROGRAM", multisampleSource.getName ());
            return;
        }
        volume.addFile (ASeriesFile.KIND_PROGRAM, ASeriesProgram.getFileName (number), program.write (number));
    }


    /**
     * Create the parameters of the sample of a zone.
     *
     * @param zone The zone
     * @param numFrames The number of frames of the audio
     * @param sampleRate The sample rate of the audio
     * @return The sample
     */
    private static ASeriesSample createSample (final ISampleZone zone, final int numFrames, final int sampleRate)
    {
        final ASeriesSample sample = new ASeriesSample ();

        final int keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        final int keyHigh = Math.clamp (zone.getKeyHigh (), keyLow, 127);
        sample.setKeyRange (keyLow, keyHigh);
        sample.setVelocityRange (Math.clamp (zone.getVelocityLow (), 1, 127), Math.clamp (zone.getVelocityHigh (), 1, 127));

        // Pitch: the tuning is split into the coarse tuning and the fine tuning, a step of which is
        // 1.2 cent
        final int rootKey = Math.clamp (zone.getKeyRoot () < 0 ? keyLow : zone.getKeyRoot (), 0, 127);
        final double tuning = zone.getTuning ();
        int coarse = (int) Math.round (tuning);
        int fine = (int) Math.round ((tuning - coarse) * 100.0 / 1.2);
        fine = Math.clamp (fine, -63, 63);
        coarse = Math.clamp (coarse, -64, 63);
        sample.setPitch (rootKey, sampleRate, coarse, fine);
        sample.setFixedPitch (zone.getKeyTracking () == 0);
        sample.setBendRange (Math.clamp (Math.max (Math.abs (zone.getBendUp ()), Math.abs (zone.getBendDown ())) / 100, 0, 24));

        // Play range and loop; the device does not play the last 4 frames of a wave, the wave is
        // therefore extended by 4 frames
        final int start = Math.clamp (zone.getStart (), 0, numFrames - 1);
        int end = zone.getStop () > start ? Math.min (zone.getStop (), numFrames) : numFrames;
        int loopMode = ASeriesSample.LOOP_MODE_NONE;
        int loopStart = 0;
        int loopEnd = end;
        final List<ISampleLoop> loops = zone.getLoops ();
        if (zone.isReversed ())
            loopMode = zone.isOneShot () ? ASeriesSample.LOOP_MODE_REVERSE_ONE_SHOT : ASeriesSample.LOOP_MODE_REVERSE;
        else if (!loops.isEmpty ())
        {
            final ISampleLoop loop = loops.get (0);
            loopStart = Math.clamp (loop.getStart (), 0, numFrames - 1);
            loopEnd = (int) Math.clamp (loop.getEnd () + 1L, loopStart + 1L, numFrames);
            loopMode = loop.isLoopUntilRelease () ? ASeriesSample.LOOP_MODE_LOOP_THEN_END : ASeriesSample.LOOP_MODE_LOOP;
            // A forward loop plays to its end and loops
            if (loopMode == ASeriesSample.LOOP_MODE_LOOP)
                end = Math.max (end, loopEnd);
        }
        else if (zone.isOneShot ())
            loopMode = ASeriesSample.LOOP_MODE_ONE_SHOT;
        if (loopMode != ASeriesSample.LOOP_MODE_LOOP && loopMode != ASeriesSample.LOOP_MODE_LOOP_THEN_END)
        {
            loopStart = start;
            loopEnd = end;
        }
        sample.setPositions (loopMode, start, end, loopStart, Math.min (loopEnd, end));

        // Amplitude
        sample.setLevel (ASeriesLaws.dbToLevel (zone.getGain ()));
        sample.setPan ((int) Math.clamp (Math.round (zone.getPanning () * 63.0), -64, 63));
        sample.setVelocitySensitivity ((int) Math.clamp (Math.round (zone.getAmplitudeVelocityModulator ().getDepth () * 127.0), -127, 127));
        sample.setAlternateGroup (Math.clamp (zone.getExclusiveGroup (), 0, 16));

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        if (envelope.isSet ())
        {
            final double sustain = envelope.getSustainLevel () < 0 ? 1.0 : envelope.getSustainLevel ();
            final double attack = Math.max (0, envelope.getAttackTime ()) + Math.max (0, envelope.getDelayTime ());
            final double decay = Math.max (0, envelope.getHoldTime ()) + Math.max (0, envelope.getDecayTime ());
            final int attackRate = ASeriesLaws.attackTimeToRate (attack);
            final int decayRate = decay <= 0 ? 127 : ASeriesLaws.decayTimeToDecayRate (decay, sustain);
            final int releaseRate = envelope.getReleaseTime () < 0 ? 126 : ASeriesLaws.decayTimeToRate (envelope.getReleaseTime ());
            sample.setAmplitudeEnvelope (attackRate, decayRate, ASeriesLaws.amplitudeToLevel (sustain), releaseRate);
        }

        final Optional<IFilter> optFilter = zone.getFilter ();
        if (optFilter.isPresent ())
            writeFilter (sample, optFilter.get ());
        writePitchEnvelope (sample, zone.getPitchEnvelopeModulator ());
        writeLfo (sample, zone, optFilter.orElse (null));
        return sample;
    }


    /**
     * Write the filter and its envelope.
     *
     * @param sample The sample
     * @param filter The filter
     */
    private static void writeFilter (final ASeriesSample sample, final IFilter filter)
    {
        final int type = switch (filter.getType ())
        {
            case LOW_PASS -> filter.getPoles () <= 1 ? 1 : 2;
            case HIGH_PASS -> filter.getPoles () <= 1 ? 3 : 4;
            case BAND_PASS -> 5;
            case BAND_REJECTION -> 6;
        };
        final int cutoff = ASeriesLaws.frequencyToCutoff (filter.getCutoff (), type);
        final int resonance = (int) Math.clamp (Math.round (filter.getResonance () * 31.0), 0, 31);
        sample.setFilter (type, cutoff, resonance);

        // The levels of the filter envelope are steps of the cutoff
        final IEnvelopeModulator modulator = filter.getCutoffEnvelopeModulator ();
        final double levels = modulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH / ASeriesLaws.CENTS_PER_CUTOFF_STEP;
        final int [] values = createEnvelope (modulator.getSource (), levels, ASeriesLaws.FILTER_ENVELOPE_TIME);
        if (values != null)
            sample.setFilterEnvelope (values);
    }


    /**
     * Write the pitch envelope. The range is the depth in semi-tones (rounded up), the levels are
     * scaled to it.
     *
     * @param sample The sample
     * @param modulator The pitch envelope modulator
     */
    private static void writePitchEnvelope (final ASeriesSample sample, final IEnvelopeModulator modulator)
    {
        final double cents = modulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        if (Math.abs (cents) < 1)
            return;
        final int range = (int) Math.clamp ((long) Math.ceil (Math.abs (cents) / 100.0), 1, 63);
        final double levels = Math.clamp (cents / (range * 100.0), -1, 1) * 127.0;
        // The pitch moves with a constant speed: the time of a move over 127 levels is that of a
        // range of 12 semi-tones scaled to the range
        final int [] values = createEnvelope (modulator.getSource (), levels, ASeriesLaws.PITCH_ENVELOPE_TIME * range / 12.0);
        if (values == null)
            return;
        sample.setPitchEnvelopeRange (range);
        sample.setPitchEnvelope (values);
    }


    /**
     * Create the rates and levels of a pitch or filter envelope.
     *
     * @param envelope The envelope
     * @param levels The number of levels (with sign) which the envelope level 1 reaches
     * @param timeAt0 The time of a move over 127 levels at rate 0
     * @return The attack, decay and release rate, the initial, attack, sustain and release level;
     *         null if the envelope has no effect
     */
    private static int [] createEnvelope (final IEnvelope envelope, final double levels, final double timeAt0)
    {
        if (!envelope.isSet () || Math.abs (levels) < 0.5)
            return null;
        final int initial = toLevel (envelope.getStartLevel () < 0 ? 0 : envelope.getStartLevel (), levels);
        final int attack = toLevel (envelope.getHoldLevel () < 0 ? 1 : envelope.getHoldLevel (), levels);
        final int sustain = toLevel (envelope.getSustainLevel () < 0 ? 1 : envelope.getSustainLevel (), levels);
        final int release = toLevel (envelope.getEndLevel () < 0 ? 0 : envelope.getEndLevel (), levels);
        final double attackTime = Math.max (0, envelope.getAttackTime ()) + Math.max (0, envelope.getDelayTime ());
        final double decayTime = Math.max (0, envelope.getHoldTime ()) + Math.max (0, envelope.getDecayTime ());
        final double releaseTime = Math.max (0, envelope.getReleaseTime ());

        // Without an attack the envelope starts at its attack level and decays: this is written
        // as an attack from the attack level to the sustain level, which plays the same without the
        // up to 10ms which the device holds the attack level before it starts a decay
        if (attackTime < 0.001)
            return new int []
            {
                ASeriesLaws.envelopeTimeToRate (decayTime, sustain - attack, timeAt0),
                127,
                ASeriesLaws.envelopeTimeToRate (releaseTime, release - sustain, timeAt0),
                attack,
                sustain,
                sustain,
                release
            };

        return new int []
        {
            ASeriesLaws.envelopeTimeToRate (attackTime, attack - initial, timeAt0),
            ASeriesLaws.envelopeTimeToRate (decayTime, sustain - attack, timeAt0),
            ASeriesLaws.envelopeTimeToRate (releaseTime, release - sustain, timeAt0),
            initial,
            attack,
            sustain,
            release
        };
    }


    private static int toLevel (final double level, final double levels)
    {
        return (int) Math.clamp (Math.round (Math.clamp (level, 0, 1) * levels), -127, 127);
    }


    /**
     * Write the LFO. The sample has one LFO which modulates the pitch, the amplitude and the cutoff
     * with their own depths; its settings are taken from the first of these modulations which is
     * used.
     *
     * @param sample The sample
     * @param zone The zone
     * @param filter The filter, null if none
     */
    private static void writeLfo (final ASeriesSample sample, final ISampleZone zone, final IFilter filter)
    {
        final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
        final ILfoModulator amplitudeModulator = zone.getAmplitudeLfoModulator ();
        final ILfoModulator cutoffModulator = filter == null ? null : filter.getCutoffLfoModulator ();

        final double pitchCents = pitchModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final double amplitudeDb = amplitudeModulator.getDepth () * ILfoModulator.MAX_VOLUME_DEPTH;
        final double cutoffCents = cutoffModulator == null ? 0 : cutoffModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final int pitchDepth = (int) Math.clamp (Math.round (Math.abs (pitchCents) / ASeriesLaws.LFO_PITCH_CENTS), 0, 127);
        final int amplitudeDepth = (int) Math.clamp (Math.round (Math.abs (amplitudeDb) * 2.0 / ASeriesLaws.LFO_AMPLITUDE_DB), 0, 127);
        final int cutoffDepth = (int) Math.clamp (Math.round (Math.abs (cutoffCents) * 2.0 / ASeriesLaws.CENTS_PER_CUTOFF_STEP / ASeriesLaws.LFO_CUTOFF_STEPS), 0, 127);

        final ILfo lfo;
        if (pitchDepth > 0 && pitchModulator.getSource ().isSet ())
            lfo = pitchModulator.getSource ();
        else if (amplitudeDepth > 0 && amplitudeModulator.getSource ().isSet ())
            lfo = amplitudeModulator.getSource ();
        else if (cutoffDepth > 0 && cutoffModulator.getSource ().isSet ())
            lfo = cutoffModulator.getSource ();
        else
            return;

        int flags = lfo.isKeySync () ? 1 : 0;
        if (pitchCents < 0)
            flags |= 4;
        if (cutoffCents < 0)
            flags |= 2;
        final int wave = switch (lfo.getWaveform ())
        {
            case SAWTOOTH_UP, SAWTOOTH_DOWN -> 0;
            case SQUARE -> 2;
            case RANDOM -> 3;
            default -> 1;
        };
        // A falling saw is a rising one with an inverted depth
        if (lfo.getWaveform () == LfoWaveform.SAWTOOTH_DOWN)
            flags ^= 6;
        // The device fades in after the delay, a fade-in without delay starts half-way
        final double delay = lfo.getDelay () > 0 ? lfo.getDelay () : Math.max (0, lfo.getFadeIn ()) / 2.0;
        sample.setLfo (new int []
        {
            wave,
            ASeriesLaws.lfoRateToSpeed (lfo.getRate ()),
            ASeriesLaws.lfoTimeToDelay (delay),
            flags,
            cutoffDepth,
            pitchDepth,
            amplitudeDepth
        });
    }


    /**
     * Extract one channel as big-endian 16-bit values. The wave is extended by the 4 frames which
     * the device does not play. Like the device does when it imports a looped WAV file, the 8
     * frames which follow the end of a loop are set to the continuation of the loop from its start,
     * which the sound engine reads when it interpolates at the end of the loop.
     *
     * @param pcm The interleaved little-endian 16-bit audio
     * @param numChannels The number of channels
     * @param channel The channel to extract
     * @param numFrames The number of frames
     * @param loopStart The start of the loop, -1 if there is no loop
     * @param loopEnd The end of the loop (exclusive)
     * @return The audio of the channel
     */
    private static byte [] extractChannel (final byte [] pcm, final int numChannels, final int channel, final int numFrames, final int loopStart, final int loopEnd)
    {
        final boolean hasLoop = loopStart >= 0 && loopEnd > loopStart;
        final int totalFrames = Math.max (numFrames + ASeriesSample.END_GUARD, hasLoop ? loopEnd + LOOP_GUARD : 0);
        final byte [] audio = new byte [totalFrames * 2];
        for (int i = 0; i < totalFrames; i++)
        {
            int source = i;
            if (hasLoop && i >= loopEnd && i < loopEnd + LOOP_GUARD)
                source = loopStart + (i - loopEnd) % (loopEnd - loopStart);
            if (source >= numFrames)
                continue;
            final int offset = (source * numChannels + channel) * 2;
            audio[2 * i] = pcm[offset + 1];
            audio[2 * i + 1] = pcm[offset];
        }
        return audio;
    }


    private static String createUniqueName (final String name, final int maxLength, final Set<String> usedNames)
    {
        String base = ASeriesFile.toDeviceName (name.isBlank () ? "Sample" : name, maxLength);
        if (base.isBlank ())
            base = "Sample";
        String result = base;
        int counter = 2;
        while (usedNames.contains (result.toUpperCase (Locale.US)))
        {
            final String suffix = " " + counter++;
            result = ASeriesFile.toDeviceName (base, maxLength - suffix.length ()) + suffix;
        }
        usedNames.add (result.toUpperCase (Locale.US));
        return result;
    }


    private static String padRight (final String text, final int length)
    {
        final StringBuilder sb = new StringBuilder (text);
        while (sb.length () < length)
            sb.append (' ');
        return sb.toString ();
    }
}
