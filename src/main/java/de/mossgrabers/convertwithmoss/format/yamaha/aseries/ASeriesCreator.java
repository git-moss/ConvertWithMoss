// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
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
            final int first = v * ASeriesProgram.MAX_PROGRAMS;
            final int last = Math.min (first + ASeriesProgram.MAX_PROGRAMS, multisampleSources.size ());
            for (int i = first; i < last; i++)
            {
                if (this.isCancelled ())
                    return;
                final IMultisampleSource multisampleSource = multisampleSources.get (i);
                this.notifier.log ("IDS_ASERIES_WRITING_PROGRAM", multisampleSource.getName ());
                this.addProgram (volume, i - first + 1, multisampleSource, usedSampleNames, usedWaveNames);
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
     * @throws IOException Could not convert the audio
     */
    private void addProgram (final ASeriesVolume volume, final int number, final IMultisampleSource multisampleSource, final Set<String> usedSampleNames, final Set<String> usedWaveNames) throws IOException
    {
        // Samples above the maximum sample rate are reduced, the positions of their zones need to
        // follow
        this.recalculateSamplePositions (multisampleSource, 1, MAX_SAMPLE_RATE);

        final ASeriesProgram program = new ASeriesProgram (ASeriesFile.toDeviceName (multisampleSource.getName (), ASeriesProgram.PROGRAM_NAME_LENGTH));
        final Map<ISampleData, String []> writtenWaves = new IdentityHashMap<> ();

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
                final String sampleName = createUniqueName (zone.getName (), ASeriesFile.NAME_LENGTH, usedSampleNames);
                sample.setName (sampleName);

                // Waves which play the same audio are shared
                String [] waveNames = writtenWaves.get (sampleData.get ());
                if (waveNames == null)
                {
                    final boolean isLooped = sample.getLoopMode () == ASeriesSample.LOOP_MODE_LOOP || sample.getLoopMode () == ASeriesSample.LOOP_MODE_LOOP_THEN_END;
                    final int loopStart = isLooped ? sample.getLoopStart () : -1;
                    final int loopEnd = sample.getLoopStart () + sample.getLoopLength ();
                    final String base = createUniqueName (zone.getName (), WAVE_BASE_LENGTH, usedWaveNames);
                    waveNames = new String [numChannels];
                    for (int channel = 0; channel < numChannels; channel++)
                    {
                        waveNames[channel] = padRight (base, WAVE_BASE_LENGTH) + (channel == 0 ? "-L" : "-R");
                        final byte [] audio = extractChannel (pcm, numChannels, channel, numFrames, loopStart, loopEnd);
                        final ASeriesWave wave = new ASeriesWave (waveNames[channel], sampleRate, audio);
                        volume.addFile (ASeriesFile.KIND_WAVE, waveNames[channel], wave.write (sample, channel == 1));
                    }
                    writtenWaves.put (sampleData.get (), waveNames);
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
        {
            final IFilter filter = optFilter.get ();
            final int type = switch (filter.getType ())
            {
                case LOW_PASS -> 1;
                case HIGH_PASS -> 4;
                case BAND_PASS -> 6;
                case BAND_REJECTION -> 7;
            };
            final int cutoff = (int) Math.clamp (Math.round (MathUtils.normalizeCutoff (filter.getCutoff ()) * 127.0), 0, 127);
            final int resonance = (int) Math.clamp (Math.round (filter.getResonance () * 31.0), 0, 31);
            sample.setFilter (type, cutoff, resonance);
        }
        return sample;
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
