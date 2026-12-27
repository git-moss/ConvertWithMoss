// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleToIntFunction;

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
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;


/**
 * Creates programs for the Yamaha A3000/A4000/A5000 samplers (the A3000 loads them with the
 * restrictions of its firmware). Each multi-sample becomes a volume with one program and a sample
 * for each zone, a library becomes one volume with a program for each multi-sample (up to 128 per
 * volume). The volumes are written into a hard disk image (*.hds), which the A4000/A5000 mounts as
 * a SCSI disk, or as folders (PROG, SBNK, SMPL, ...) which a disk emulator or an emulator of the
 * sampler turns into a disk. A library which does not fit on one disk is written to several images.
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


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ASeriesCreator (final INotifier notifier)
    {
        super ("Yamaha A3000/A4000/A5000", "ASeries", notifier, new ASeriesCreatorUI ("ASeries"));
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
     * Write the multi-samples into volumes of up to 128 programs. If they do not fit on one disk
     * several disk images are written.
     *
     * @param destinationFolder The destination folder
     * @param name The name of the volume(s) and of the disk image(s)
     * @param multisampleSources The multi-samples
     * @throws IOException Could not write
     */
    private void write (final File destinationFolder, final String name, final List<IMultisampleSource> multisampleSources) throws IOException
    {
        final ASeriesLibrary library = new ASeriesLibrary (name, !this.settingsConfiguration.isWriteFolder ());
        int numDisks = 0;
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            final String programName = multisampleSource.getName ();
            this.notifier.log ("IDS_ASERIES_WRITING_PROGRAM", programName);
            final List<ASeriesLibrary.Zone> zones = this.convertZones (multisampleSource);
            if (this.isCancelled ())
                return;
            if (zones.isEmpty ())
            {
                this.notifier.logError ("IDS_ASERIES_EMPTY_PROGRAM", programName);
                continue;
            }

            while (!library.addProgram (programName, zones))
            {
                final List<ASeriesVolume> volumes = library.removeVolumes ();
                if (volumes.isEmpty ())
                {
                    this.notifier.logError ("IDS_ASERIES_PROGRAM_TOO_LARGE", programName);
                    break;
                }
                this.notifier.log ("IDS_ASERIES_DISK_FULL", programName);
                numDisks++;
                this.writeVolumes (destinationFolder, name, numDisks, volumes);
            }
        }

        final List<ASeriesVolume> volumes = library.removeVolumes ();
        if (!volumes.isEmpty ())
            this.writeVolumes (destinationFolder, name, numDisks + 1, volumes);
    }


    /**
     * Write volumes to a disk image or as folders.
     *
     * @param destinationFolder The destination folder
     * @param name The name of the library or multi-sample
     * @param number The number of the disk, starting at 1
     * @param volumes The volumes
     * @throws IOException Could not write
     */
    private void writeVolumes (final File destinationFolder, final String name, final int number, final List<ASeriesVolume> volumes) throws IOException
    {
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
            final File imageFile = this.createUniqueFilename (destinationFolder, number == 1 ? name : name + " " + number, IMAGE_ENDING);
            this.notifier.log ("IDS_NOTIFY_STORING", imageFile.getAbsolutePath ());
            ASeriesDiskImage.writeVolumes (imageFile, ASeriesLibrary.createNumberedName (name, number), volumes);
        }
        this.notifier.log ("IDS_NOTIFY_PROGRESS_DONE");
    }


    /**
     * Convert the zones of a multi-sample.
     *
     * @param multisampleSource The multi-sample
     * @return The samples, empty if there is no zone which can be converted
     * @throws IOException Could not convert the audio
     */
    private List<ASeriesLibrary.Zone> convertZones (final IMultisampleSource multisampleSource) throws IOException
    {
        // Samples above the maximum sample rate are reduced, the positions of their zones need to
        // follow
        this.recalculateSamplePositions (multisampleSource, 1, MAX_SAMPLE_RATE);

        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (true);
        final boolean isMonophonic = multisampleSource.getPolyphony () == 1 || multisampleSource.isMonophonicLegato ();
        final double portamentoTime = multisampleSource.getPortamentoTime ();
        final double gainOffset = calculateGainOffset (groups);
        final List<ASeriesLibrary.Zone> result = new ArrayList<> ();
        final Map<ASeriesLibrary.AudioKey, byte []> audio = new HashMap<> ();
        int otherLoopTypes = 0;
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (this.isCancelled ())
                    return result;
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

                final ASeriesSample sample = createSample (zone, numFrames, sampleRate, gainOffset);
                sample.setOutput (this.settingsConfiguration.isSendToEffect () ? ASeriesSample.OUTPUT_EFFECT_1 : ASeriesSample.OUTPUT_STEREO);

                if (isMonophonic)
                    sample.setMonophonic ();
                if (portamentoTime > 0)
                    sample.setPortamento (portamentoTime);

                final boolean isLooped = sample.getLoopMode () == ASeriesSample.LOOP_MODE_LOOP || sample.getLoopMode () == ASeriesSample.LOOP_MODE_LOOP_THEN_END;
                if (isLooped && zone.getLoops ().get (0).getType () != LoopType.FORWARDS)
                    otherLoopTypes++;
                final int loopStart = isLooped ? sample.getLoopStart () : -1;
                final int loopEnd = isLooped ? loopStart + sample.getLoopLength () : -1;
                final ASeriesLibrary.AudioKey audioKey = new ASeriesLibrary.AudioKey (createFingerprint (pcm), numChannels, sampleRate, loopStart, loopEnd);
                result.add (new ASeriesLibrary.Zone (zone.getName (), sample, audioKey, audio.computeIfAbsent (audioKey, _ -> pcm)));
            }

        if (otherLoopTypes > 0)
            this.notifier.log ("IDS_ASERIES_LOOP_TYPE", Integer.toString (otherLoopTypes));
        return result;
    }


    /**
     * Create a fingerprint of audio data, which is used to find zones that play the same audio.
     *
     * @param data The audio data
     * @return The SHA-256 hash as a hex string
     * @throws IOException The hash algorithm is not available
     */
    private static String createFingerprint (final byte [] data) throws IOException
    {
        try
        {
            return HexFormat.of ().formatHex (MessageDigest.getInstance ("SHA-256").digest (data));
        }
        catch (final NoSuchAlgorithmException ex)
        {
            throw new IOException (ex);
        }
    }


    /**
     * The device can raise the level of a sample by up to 12dB. If a zone needs more, all zones of
     * the program are lowered to keep their balance.
     *
     * @param groups The groups of the program
     * @return The gain in dB to add to all zones, not larger than 0
     */
    private static double calculateGainOffset (final List<IGroup> groups)
    {
        double offset = 0;
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                offset = Math.min (offset, ASeriesLaws.filterGainToDb (ASeriesLaws.MAX_FILTER_GAIN) - getMaximumGain (zone));
        return offset;
    }


    /**
     * Get the root key of a zone.
     *
     * @param zone The zone
     * @return The root key, the lowest key of the zone if it is not set
     */
    private static int getRootKey (final ISampleZone zone)
    {
        return Math.clamp (zone.getKeyRoot () < 0 ? zone.getKeyLow () : zone.getKeyRoot (), 0, 127);
    }


    /**
     * Get the gain which the amplitude key tracking of a zone adds at a key.
     *
     * @param zone The zone
     * @param key The key
     * @return The gain in dB
     */
    private static double getKeyGain (final ISampleZone zone, final int key)
    {
        return zone.getAmplitudeKeyTracking () * (key - getRootKey (zone));
    }


    /**
     * Get the highest gain of a zone, which is at one of the ends of its key range if it has an
     * amplitude key tracking.
     *
     * @param zone The zone
     * @return The gain in dB
     */
    private static double getMaximumGain (final ISampleZone zone)
    {
        final int keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        final int keyHigh = Math.clamp (zone.getKeyHigh (), keyLow, 127);
        return zone.getGain () + Math.max (getKeyGain (zone, keyLow), getKeyGain (zone, keyHigh));
    }


    /**
     * Create the parameters of the sample of a zone.
     *
     * @param zone The zone
     * @param numFrames The number of frames of the audio
     * @param sampleRate The sample rate of the audio
     * @param gainOffset The gain in dB to add to the zone
     * @return The sample
     */
    private static ASeriesSample createSample (final ISampleZone zone, final int numFrames, final int sampleRate, final double gainOffset)
    {
        final ASeriesSample sample = new ASeriesSample ();

        final int keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        final int keyHigh = Math.clamp (zone.getKeyHigh (), keyLow, 127);
        writeRanges (sample, zone, keyLow, keyHigh);

        // Pitch: the tuning is split into the coarse tuning and the fine tuning, a step of which is
        // 1.2 cent
        final int rootKey = getRootKey (zone);
        final double tuning = zone.getTuning ();
        int coarse = (int) Math.round (tuning);
        int fine = (int) Math.round ((tuning - coarse) * 100.0 / ASeriesLaws.CENTS_PER_FINE_STEP);
        fine = Math.clamp (fine, -63, 63);
        coarse = Math.clamp (coarse, -64, 63);
        sample.setPitch (rootKey, sampleRate, coarse, fine);
        sample.setFixedPitch (zone.getKeyTracking () == 0);
        sample.setBendRange (Math.clamp (Math.max (Math.abs (zone.getBendUp ()), Math.abs (zone.getBendDown ())) / 100, 0, 24));

        // Play range and loop; the device does not play the last 4 frames of a wave, the wave is
        // therefore extended by 4 frames
        int start = Math.clamp (zone.getStart (), 0, numFrames - 1);
        int end = zone.getStop () > start ? Math.min (zone.getStop (), numFrames) : numFrames;
        int loopStart = start;
        int loopEnd = end;
        final int loopMode;
        final List<ISampleLoop> loops = zone.getLoops ();
        if (zone.isReversed ())
            loopMode = zone.isOneShot () ? ASeriesSample.LOOP_MODE_REVERSE_ONE_SHOT : ASeriesSample.LOOP_MODE_REVERSE;
        else if (!loops.isEmpty ())
        {
            final ISampleLoop loop = loops.get (0);
            loopMode = loop.isLoopUntilRelease () ? ASeriesSample.LOOP_MODE_LOOP_THEN_END : ASeriesSample.LOOP_MODE_LOOP;
            loopStart = Math.clamp (loop.getStart (), 0, numFrames - 1);
            loopEnd = loop.getEnd () > loopStart ? (int) Math.min (loop.getEnd () + 1L, numFrames) : numFrames;
            // The device repeats the whole play range if the loop is not a part of it
            start = Math.min (start, loopStart);
            end = Math.max (end, loopEnd);
        }
        else
            loopMode = zone.isOneShot () ? ASeriesSample.LOOP_MODE_ONE_SHOT : ASeriesSample.LOOP_MODE_NONE;
        sample.setPositions (loopMode, start, end, loopStart, loopEnd);

        // Amplitude: the level only lowers the amplitude, the filter gain (which works without a
        // filter as well) raises it. The level scaling only lowers the level as well
        final double maximumGain = getMaximumGain (zone);
        if (zone.getAmplitudeKeyTracking () != 0)
        {
            final int levelLow = ASeriesLaws.dbToLevel (zone.getGain () + getKeyGain (zone, keyLow) - maximumGain);
            final int levelHigh = ASeriesLaws.dbToLevel (zone.getGain () + getKeyGain (zone, keyHigh) - maximumGain);
            sample.setLevelScaling (keyLow, keyHigh, levelLow, levelHigh);
        }
        final double gain = maximumGain + gainOffset;
        final int filterGain = ASeriesLaws.dbToFilterGain (gain);
        sample.setFilterGain (filterGain);
        sample.setLevel (ASeriesLaws.dbToLevel (gain - ASeriesLaws.filterGainToDb (filterGain)));
        sample.setPan (Math.clamp (Math.round (zone.getPanning () * 63.0), -63, 63));
        sample.setVelocitySensitivity (Math.clamp (Math.round (zone.getAmplitudeVelocityModulator ().getDepth () * 127.0), -127, 127));
        sample.setAlternateGroup (Math.clamp (zone.getExclusiveGroup (), 0, 16));

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        if (envelope.isSet ())
        {
            final double sustain = envelope.getSustainLevel () < 0 ? 1.0 : envelope.getSustainLevel ();
            double attack = Math.max (0, envelope.getAttackTime ()) + Math.max (0, envelope.getDelayTime ());
            double decay = Math.max (0, envelope.getDecayTime ());
            final double hold = Math.max (0, envelope.getHoldTime ());
            // The device can hold the level for the time of the attack
            if (hold > 0 && attack < 0.001)
            {
                attack = hold;
                sample.setAttackMode (ASeriesSample.ATTACK_MODE_HOLD);
            }
            else
                decay += hold;
            if (attack > 0)
                sample.setAttackVelocitySensitivity (Math.clamp (Math.round (envelope.getTimeVelocityTracking () * ASeriesLaws.AEG_VELOCITY_RANGE), -63, 63));
            final int attackRate = ASeriesLaws.attackTimeToRate (attack);
            final int decayRate = decay <= 0 ? 127 : ASeriesLaws.decayTimeToDecayRate (decay, sustain);
            final int releaseRate = envelope.getReleaseTime () < 0 ? 126 : ASeriesLaws.decayTimeToRate (envelope.getReleaseTime ());
            sample.setAmplitudeEnvelope (attackRate, decayRate, ASeriesLaws.amplitudeToLevel (sustain), releaseRate);
        }

        // The range of the cutoff does not reach the ends of the audible range
        final Optional<IFilter> filter = zone.getFilter ().filter (f -> !isOpen (f, keyLow, keyHigh));
        if (filter.isPresent ())
            writeFilter (sample, filter.get (), keyLow, keyHigh);
        writePitchEnvelope (sample, zone.getPitchEnvelopeModulator ());
        writeLfo (sample, zone, filter.orElse (null));
        return sample;
    }


    /**
     * Get the change of the cutoff which the key tracking of a filter causes at a key.
     *
     * @param filter The filter
     * @param key The key
     * @return The change in cents
     */
    private static double getKeyCents (final IFilter filter, final int key)
    {
        return filter.getCutoffKeyTracking () * 100.0 * (key - ASeriesLaws.CUTOFF_CENTER_KEY);
    }


    /**
     * Write the key and velocity range. The cross-fades of the model are a part of the ranges, the
     * device fades out next to them.
     *
     * @param sample The sample
     * @param zone The zone
     * @param keyLow The lowest key of the zone
     * @param keyHigh The highest key of the zone
     */
    private static void writeRanges (final ASeriesSample sample, final ISampleZone zone, final int keyLow, final int keyHigh)
    {
        // The width of the key cross-fade is fixed, therefore its middle is matched. It can only be
        // enabled for both ends
        final int fadeLow = zone.getNoteCrossfadeLow ();
        final int fadeHigh = zone.getNoteCrossfadeHigh ();
        final int low = fadeLow > 0 ? keyLow + (fadeLow + ASeriesLaws.KEY_CROSSFADE) / 2 : keyLow;
        final int high = fadeHigh > 0 ? keyHigh - (fadeHigh + ASeriesLaws.KEY_CROSSFADE) / 2 : keyHigh;
        final boolean isFaded = (fadeLow > 0 || keyLow == 0) && (fadeHigh > 0 || keyHigh == 127) && (fadeLow > 0 || fadeHigh > 0) && low <= high;
        if (isFaded)
        {
            sample.setKeyRange (low, high);
            sample.setKeyCrossfade ();
        }
        else
            sample.setKeyRange (keyLow, keyHigh);

        final int velocityLow = Math.clamp (zone.getVelocityLow (), 1, 127);
        final int velocityHigh = Math.clamp (zone.getVelocityHigh (), velocityLow, 127);
        int velocityFadeLow = Math.clamp (zone.getVelocityCrossfadeLow (), 0, velocityHigh - velocityLow);
        int velocityFadeHigh = Math.clamp (zone.getVelocityCrossfadeHigh (), 0, velocityHigh - velocityLow);
        // Overlapping fades meet in the middle
        final int overlap = velocityLow + velocityFadeLow - (velocityHigh - velocityFadeHigh);
        if (overlap > 0)
        {
            velocityFadeLow -= overlap / 2;
            velocityFadeHigh -= overlap - overlap / 2;
        }
        sample.setVelocityRange (velocityLow + velocityFadeLow, velocityHigh - velocityFadeHigh);
        sample.setVelocityCrossfade (velocityFadeLow, velocityFadeHigh);
    }


    /**
     * Write the key tracking of the filter as the filter scaling between the ends of the key range
     * of the sample.
     *
     * @param sample The sample, its filter must already be set
     * @param filter The filter
     * @param frequency The cutoff in the middle of the key range
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     */
    private static void writeFilterScaling (final ASeriesSample sample, final IFilter filter, final double frequency, final int keyLow, final int keyHigh)
    {
        if (filter.getCutoffKeyTracking () == 0)
            return;
        final int type = sample.getFilterType ();
        final double cents = filter.getCutoffKeyTracking () * 100.0 * (keyHigh - keyLow) / 2.0;
        final int cutoffLow = ASeriesLaws.frequencyToCutoff (type, frequency * ASeriesLaws.centsToFactor (-cents)) - sample.getCutoff ();
        final int cutoffHigh = ASeriesLaws.frequencyToCutoff (type, frequency * ASeriesLaws.centsToFactor (cents)) - sample.getCutoff ();
        sample.setFilterScaling (keyLow, keyHigh, Math.clamp (cutoffLow, -127, 127), Math.clamp (cutoffHigh, -127, 127));
    }


    /**
     * Test if a filter is always open, also if its cutoff is modulated: a low pass or band
     * rejection above or a high pass below the range of the cutoff of the device.
     *
     * @param filter The filter
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @return True if the filter is open
     */
    private static boolean isOpen (final IFilter filter, final int keyLow, final int keyHigh)
    {
        final double centsLow = getKeyCents (filter, keyLow);
        final double centsHigh = getKeyCents (filter, keyHigh);
        final double velocityCents = filter.getCutoffVelocityModulator ().getDepth () * IFilter.MAX_VELOCITY_CUTOFF_DEPTH;
        final double wheelCents = filter.getCutoffModWheelModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final double envelopeCents = filter.getCutoffEnvelopeModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final double lfoCents = Math.abs (filter.getCutoffLfoModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH);
        return switch (filter.getType ())
        {
            case LOW_PASS, BAND_REJECTION -> filter.getCutoff () * ASeriesLaws.centsToFactor (Math.min (0, envelopeCents) - lfoCents + Math.min (centsLow, centsHigh) + Math.min (0, velocityCents) + Math.min (0, wheelCents)) >= ASeriesLaws.OPEN_LOW_PASS;
            case HIGH_PASS -> filter.getCutoff () * ASeriesLaws.centsToFactor (Math.max (0, envelopeCents) + lfoCents + Math.max (centsLow, centsHigh) + Math.max (0, velocityCents) + Math.max (0, wheelCents)) <= ASeriesLaws.OPEN_HIGH_PASS;
            case BAND_PASS -> false;
        };
    }


    /**
     * Write the filter with its envelope and modulations.
     *
     * @param sample The sample
     * @param filter The filter
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     */
    private static void writeFilter (final ASeriesSample sample, final IFilter filter, final int keyLow, final int keyHigh)
    {
        final int poles = filter.getPoles ();
        final int type = switch (filter.getType ())
        {
            case LOW_PASS -> poles <= 2 ? ASeriesSample.FILTER_LOW_PASS_12 : poles == 3 ? ASeriesSample.FILTER_LOW_PASS_18 : ASeriesSample.FILTER_LOW_PASS_24;
            case HIGH_PASS -> poles <= 2 ? ASeriesSample.FILTER_HIGH_PASS_12 : ASeriesSample.FILTER_HIGH_PASS_24;
            case BAND_PASS -> ASeriesSample.FILTER_BAND_PASS;
            case BAND_REJECTION -> ASeriesSample.FILTER_BAND_REJECTION;
        };
        // The cutoff in the middle of the key range at the velocity which does not change it
        final double velocityCents = filter.getCutoffVelocityModulator ().getDepth () * IFilter.MAX_VELOCITY_CUTOFF_DEPTH / 127.0;
        final double keyCents = (getKeyCents (filter, keyLow) + getKeyCents (filter, keyHigh)) / 2.0;
        final double frequency = filter.getCutoff () * ASeriesLaws.centsToFactor (keyCents + velocityCents * ASeriesLaws.CENTER_VELOCITY);
        final int cutoff = Math.clamp (ASeriesLaws.frequencyToCutoff (type, frequency), 0, 127);
        sample.setFilter (type, cutoff, ASeriesLaws.resonanceToSetting (type, filter.getResonance ()));

        // The levels of the filter envelope are steps of the cutoff
        final IEnvelopeModulator modulator = filter.getCutoffEnvelopeModulator ();
        final double cents = modulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        final int [] values = createEnvelope (modulator.getSource (), level -> ASeriesLaws.frequencyToCutoff (type, frequency * ASeriesLaws.centsToFactor (level * cents)) - cutoff, ASeriesLaws.FILTER_ENVELOPE_TIME);
        if (values.length > 0)
            sample.setFilterEnvelope (values);

        writeFilterScaling (sample, filter, frequency, keyLow, keyHigh);
        sample.setVelocityToCutoff (Math.clamp (Math.round (velocityCents / ASeriesLaws.CENTS_PER_CUTOFF_STEP * ASeriesLaws.CONTROL_PER_STEP), -63, 63));
        final double wheelCents = filter.getCutoffModWheelModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        if (wheelCents != 0)
            sample.setModWheelSteps (ASeriesSample.FUNCTION_CUTOFF, wheelCents / ASeriesLaws.CENTS_PER_CUTOFF_STEP);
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
        final int range = Math.clamp ((long) Math.ceil (Math.abs (cents) / 100.0), 1, 63);
        final double levels = Math.clamp (cents / (range * 100.0), -1, 1) * 127.0;
        // The pitch moves with a constant speed: the time of a move over 127 levels is that of a
        // range of 12 semi-tones scaled to the range
        final int [] values = createEnvelope (modulator.getSource (), level -> (int) Math.round (level * levels), ASeriesLaws.PITCH_ENVELOPE_TIME * range / 12.0);
        if (values.length == 0)
            return;
        sample.setPitchEnvelopeRange (range);
        sample.setPitchEnvelope (values);
    }


    /**
     * Create the rates and levels of a pitch or filter envelope.
     *
     * @param envelope The envelope
     * @param toDeviceLevel Converts a level (0..1) of the envelope to the level of the device
     * @param timeAt0 The time of a move over 127 levels at rate 0
     * @return The attack, decay and release rate, the initial, attack, sustain and release level;
     *         an empty array if the envelope has no effect
     */
    private static int [] createEnvelope (final IEnvelope envelope, final DoubleToIntFunction toDeviceLevel, final double timeAt0)
    {
        if (!envelope.isSet ())
            return new int [0];
        final int initial = toLevel (envelope.getStartLevel (), 0, toDeviceLevel);
        final int attack = toLevel (envelope.getHoldLevel (), 1, toDeviceLevel);
        final int sustain = toLevel (envelope.getSustainLevel (), 1, toDeviceLevel);
        final int release = toLevel (envelope.getEndLevel (), 0, toDeviceLevel);
        if (initial == 0 && attack == 0 && sustain == 0 && release == 0)
            return new int [0];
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


    /**
     * Convert a level of an envelope to the level of the device.
     *
     * @param level The level (0..1), negative if it is not set
     * @param defaultLevel The level to use if it is not set
     * @param toDeviceLevel Converts a level (0..1) of the envelope to the level of the device
     * @return The level of the device, limited to -127..127
     */
    private static int toLevel (final double level, final double defaultLevel, final DoubleToIntFunction toDeviceLevel)
    {
        return Math.clamp (toDeviceLevel.applyAsInt (level < 0 ? defaultLevel : Math.min (level, 1)), -127, 127);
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
        final int pitchDepth = Math.clamp (Math.round (Math.abs (pitchCents) / ASeriesLaws.LFO_PITCH_CENTS), 0, 127);
        final int amplitudeDepth = Math.clamp (Math.round (Math.abs (amplitudeDb) * 2.0 / ASeriesLaws.LFO_AMPLITUDE_DB), 0, 127);
        final int cutoffDepth = Math.clamp (Math.round (Math.abs (cutoffCents) * 2.0 / ASeriesLaws.CENTS_PER_CUTOFF_STEP / ASeriesLaws.LFO_CUTOFF_STEPS), 0, 127);

        final double pitchWheel = Math.abs (pitchModulator.getDepthModWheelModulator ().getDepth ()) * IEnvelope.MAX_ENVELOPE_DEPTH / ASeriesLaws.LFO_PITCH_CENTS;
        final double amplitudeWheel = Math.abs (amplitudeModulator.getDepthModWheelModulator ().getDepth ()) * ILfoModulator.MAX_VOLUME_DEPTH * 2.0 / ASeriesLaws.LFO_AMPLITUDE_DB;
        final double cutoffWheel = cutoffModulator == null ? 0 : Math.abs (cutoffModulator.getDepthModWheelModulator ().getDepth ()) * IEnvelope.MAX_ENVELOPE_DEPTH * 2.0 / ASeriesLaws.CENTS_PER_CUTOFF_STEP / ASeriesLaws.LFO_CUTOFF_STEPS;

        final ILfo lfo;
        if ((pitchDepth > 0 || pitchWheel > 0) && pitchModulator.getSource ().isSet ())
            lfo = pitchModulator.getSource ();
        else if ((amplitudeDepth > 0 || amplitudeWheel > 0) && amplitudeModulator.getSource ().isSet ())
            lfo = amplitudeModulator.getSource ();
        else if (cutoffModulator != null && (cutoffDepth > 0 || cutoffWheel > 0) && cutoffModulator.getSource ().isSet ())
            lfo = cutoffModulator.getSource ();
        else
            return;

        sample.setModWheelSteps (ASeriesSample.FUNCTION_LFO_PITCH, pitchWheel);
        sample.setModWheelSteps (ASeriesSample.FUNCTION_LFO_AMPLITUDE, amplitudeWheel);
        sample.setModWheelSteps (ASeriesSample.FUNCTION_LFO_CUTOFF, cutoffWheel);

        int flags = lfo.isKeySync () ? 1 : 0;
        if (pitchCents < 0 || pitchCents == 0 && pitchModulator.getDepthModWheelModulator ().getDepth () < 0)
            flags |= 4;
        if (cutoffCents < 0 || cutoffCents == 0 && cutoffModulator != null && cutoffModulator.getDepthModWheelModulator ().getDepth () < 0)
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
}
