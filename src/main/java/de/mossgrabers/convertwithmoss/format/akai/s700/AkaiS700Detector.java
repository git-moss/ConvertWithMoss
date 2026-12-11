// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s700;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects and reads the QuickDisk images of the Akai S612, S700 and X7000 samplers (not to be
 * confused with the Roland S-7xx series). The S700 is the rack version of the X7000, both write the
 * same disks and load the disks of the S612 as well. A disk side holds a single sample.
 * <p>
 * A S700 disk holds the sample with its points, scan mode, rate, its sound (loudness, filter,
 * release, LFO and their velocity amounts) and its key range in each of the 32 programs of the
 * sampler. It becomes one multi-sample with one zone, which plays on the keys of the first program
 * in which the sample is used. A S612 disk holds the sample memory with its start, loop, end,
 * replay mode, fine tuning, transposition, filter, decay and LFO; it becomes one zone on the keys
 * which the X7000 uses for it. Its filter, decay and LFO are converted into the settings of the
 * S700 in the same way as the X7000 does when it loads a disk of the S612.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS700Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final int    S612_LOW_KEY            = 36;
    private static final int    S612_HIGH_KEY           = 96;
    /**
     * The S612 plays the sample at 31,250 Hz on key 72, the highest key on which it records (the
     * X7000 uses root key 60 with half the rate).
     */
    private static final int    S612_ROOT_KEY           = 72;
    /** The S612 calculates the pitch in steps of 1/8 semi-tone. */
    private static final double S612_FINE_TUNE_STEP     = 0.125;

    /** LEVEL 0 is 34.2 dB below LEVEL 99. */
    private static final double LOUDNESS_RANGE_DB       = 34.2;
    /** The cutoff of the filter at FILTER 0. */
    private static final double FILTER_CUTOFF_MIN       = 306.0;
    /** The FILTER steps for an octave of the cutoff. */
    private static final double FILTER_STEPS_PER_OCTAVE = 17.29;
    /** The filter is a 6-pole Butterworth low-pass without resonance. */
    private static final int    FILTER_POLES            = 6;
    /** FILTER 99 is fully open. */
    private static final int    FILTER_OPEN             = 99;
    /** The vibrato depth in cents of each of the 8 steps of the LFO depth. */
    private static final int [] LFO_DEPTH_CENTS         =
    {
        0,
        9,
        15,
        22,
        28,
        34,
        41,
        47
    };
    /** The modulation wheel adds the full vibrato depth on top. */
    private static final int    MOD_WHEEL_DEPTH_CENTS   = 47;
    /** A loop whose peak is 50 times (34dB) below the peak of the sample loops silence. */
    private static final int    SILENCE_RATIO           = 50;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public AkaiS700Detector (final INotifier notifier)
    {
        super ("Akai S612/S700/X7000", "AkaiS700", notifier, new MetadataSettingsUI ("AkaiS700"), ".qd");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        final List<byte []> blocks;
        try
        {
            blocks = AkaiQuickDisk.readBlocks (Files.readAllBytes (sourceFile.toPath ()), Math.max (AkaiS700Block.BLOCK_LENGTH, AkaiS612Block.BLOCK_LENGTH));
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }

        final String name = FileUtils.getNameWithoutType (sourceFile);
        final Optional<ISampleZone> zone;
        final Optional<byte []> s700Block = this.selectBlock (blocks, true, AkaiS700Block.BLOCK_LENGTH, sourceFile);
        if (s700Block.isPresent ())
            zone = this.createS700Zone (new AkaiS700Block (s700Block.get ()), name);
        else
        {
            final Optional<byte []> s612Block = this.selectBlock (blocks, false, AkaiS612Block.BLOCK_LENGTH, sourceFile);
            if (s612Block.isEmpty ())
            {
                this.notifier.logError ("IDS_AKAI_S700_NO_SAMPLE", sourceFile.getName ());
                return Collections.emptyList ();
            }
            this.notifier.log ("IDS_AKAI_S700_S612_DISK");
            zone = createS612Zone (new AkaiS612Block (s612Block.get ()), name);
        }

        if (zone.isEmpty ())
        {
            this.notifier.logError ("IDS_AKAI_S700_NO_SAMPLE", sourceFile.getName ());
            return Collections.emptyList ();
        }

        final IGroup group = new DefaultGroup ("Layer 1");
        group.addSampleZone (zone.get ());
        return Collections.singletonList (this.createMultisampleSource (sourceFile, name, Collections.singletonList (group)));
    }


    /**
     * Select the block of a sampler. Saving a sample again may leave older or damaged copies on the
     * track, therefore the first block with a correct CRC is used, or the first block if none has
     * one.
     *
     * @param blocks All blocks of the disk
     * @param isS700 True to select a block of the S700, false for a block of the S612
     * @param blockLength The length of a block of the sampler
     * @param sourceFile The file the blocks come from
     * @return The block or empty if there is none of the sampler
     */
    private Optional<byte []> selectBlock (final List<byte []> blocks, final boolean isS700, final int blockLength, final File sourceFile)
    {
        byte [] first = null;
        for (final byte [] block: blocks)
        {
            if (block.length < blockLength || (isS700 ? !AkaiS700Block.isS700Block (block) : AkaiS700Block.hasS700Text (block)))
                continue;
            final byte [] sized = block.length == blockLength ? block : Arrays.copyOf (block, blockLength);
            if (AkaiQuickDisk.isCrcValid (sized))
                return Optional.of (sized);
            if (first == null)
                first = sized;
        }
        if (first != null)
            this.notifier.logError ("IDS_AKAI_S700_CRC_ERROR", sourceFile.getName ());
        return Optional.ofNullable (first);
    }


    /**
     * Create the zone of a sample of the S700 or X7000.
     *
     * @param block The block of the sample
     * @param name The name of the zone
     * @return The zone or empty if the block holds no audio
     */
    private Optional<ISampleZone> createS700Zone (final AkaiS700Block block, final String name)
    {
        final short [] samples = block.getSamples ();
        final int end = Math.min (block.getEnd (), AkaiS700Block.MAX_SAMPLES);
        if (end < 2)
            return Optional.empty ();

        // The audio is stored as it plays, also if the sample is reversed. END is the position
        // after the last sample which is played, the stop of a zone is inclusive
        final ISampleZone zone = new DefaultSampleZone (name, 0, 127);
        zone.setSampleData (createSampleData (samples, end, block.getSampleRate ()));
        zone.setStart (Math.clamp (block.getStart (), 0, end - 2));
        zone.setStop (end - 1);

        // Key range of the first program in which the sample is used
        int program = 0;
        while (program < AkaiS700Block.NUM_PROGRAMS && !block.isInProgram (program))
            program++;
        double tuning = block.getFineTune () / 16.0;
        if (program < AkaiS700Block.NUM_PROGRAMS)
        {
            zone.setKeyLow (block.getLowKey (program));
            zone.setKeyHigh (block.getHighKey (program));
            tuning += block.getTranspose (program);
            if (block.isConstantPitch (program))
                zone.setKeyTracking (0);
        }
        else
            this.notifier.log ("IDS_AKAI_S700_NOT_IN_PROGRAM");
        zone.setKeyRoot (block.getRecordPitch ());
        zone.setTuning (tuning);

        final int scanMode = block.getScanMode ();
        switch (scanMode)
        {
            case AkaiS700Block.SCAN_ONE_SHOT:
                // Intentionally empty: plays once but stops on note-off like all other modes
                break;
            case AkaiS700Block.SCAN_LOOPING, AkaiS700Block.SCAN_ALTERNATING:
                final int loopStart = Math.clamp (block.getLoop (), 0, end - 1);
                // A sound which decays within the memory keeps the loop the sampler sets by
                // default, the last 17 samples, which loops the silence after the sound
                if (isSilent (samples, loopStart, end))
                    break;
                final ISampleLoop loop = new DefaultSampleLoop ();
                loop.setType (scanMode == AkaiS700Block.SCAN_ALTERNATING ? LoopType.ALTERNATING : LoopType.FORWARDS);
                loop.setStart (loopStart);
                // END is the position after the last sample, the end of a loop is inclusive
                loop.setEnd (end - 1);
                zone.addLoop (loop);
                break;
            case AkaiS700Block.SCAN_DRUM:
                // A drum trigger plays to its end regardless of the key
                zone.setOneShot (true);
                break;
            default:
                this.notifier.log ("IDS_AKAI_S700_UNKNOWN_SCAN_MODE", Integer.toString (scanMode));
                break;
        }

        applySound (zone, block);
        return Optional.of (zone);
    }


    /**
     * Test if a range of the audio is silent compared to the whole sample, which means that its
     * peak is more than 34dB below the peak of the sample.
     *
     * @param samples The 12 bit samples
     * @param start The start of the range
     * @param end The position after the end of the range
     * @return True if the range is silent
     */
    private static boolean isSilent (final short [] samples, final int start, final int end)
    {
        int rangePeak = 0;
        for (int i = start; i < end; i++)
            rangePeak = Math.max (rangePeak, Math.abs (samples[i]));
        int samplePeak = 0;
        for (int i = 0; i < end; i++)
            samplePeak = Math.max (samplePeak, Math.abs (samples[i]));
        return rangePeak * SILENCE_RATIO <= samplePeak;
    }


    /**
     * Set the loudness, the filter, the release and the vibrato of a zone.
     *
     * @param zone The zone
     * @param block The block of the sample
     */
    private static void applySound (final ISampleZone zone, final AkaiS700Block block)
    {
        // The loudness is linear in dB, 0 dB at 99
        zone.setGain (-LOUDNESS_RANGE_DB * (1.0 - Math.clamp (block.getLoudness (), 0, 99) / 99.0));
        // VEL>LEVEL 99 spans 40 dB from the softest to the hardest note
        zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (block.getVelocityToLoudness (), 0, 99) / 99.0);

        applyRelease (zone, block.getRelease ());
        applyFilter (zone, block.getFilter (), block.getVelocityToFilter ());
        applyVibrato (zone, block.getLfoSpeed (), block.getLfoDepth (), block.getLfoDelay ());
    }


    /**
     * Set the release of a zone. There is no envelope except for the release; notes start at full
     * level.
     *
     * @param zone The zone
     * @param release The release, 0-99
     */
    private static void applyRelease (final ISampleZone zone, final int release)
    {
        final IEnvelope envelope = new DefaultEnvelope ();
        envelope.setAttackTime (0);
        envelope.setSustainLevel (1);
        envelope.setReleaseTime (getReleaseTime (release));
        zone.getAmplitudeEnvelopeModulator ().setSource (envelope);
    }


    /**
     * Set the low-pass filter of a zone, if it is not fully open.
     *
     * @param zone The zone
     * @param filterValue The filter value, 0-99
     * @param velocityToFilterValue The velocity amount on the filter, 0-99
     */
    private static void applyFilter (final ISampleZone zone, final int filterValue, final int velocityToFilterValue)
    {
        final int filter = Math.clamp (filterValue, 0, 99);
        final int velocityToFilter = Math.clamp (velocityToFilterValue, 0, 99);
        if (filter == FILTER_OPEN && velocityToFilter == 0)
            return;
        final double cutoff = Math.min (FILTER_CUTOFF_MIN * Math.pow (2, filter / FILTER_STEPS_PER_OCTAVE), IFilter.MAX_FREQUENCY);
        final IFilter lowPass = new DefaultFilter (FilterType.LOW_PASS, FILTER_POLES, cutoff, 0);
        lowPass.getCutoffVelocityModulator ().setDepth (velocityToFilter / 99.0);
        zone.setFilter (lowPass);
    }


    /**
     * Set the vibrato of a zone. The vibrato is a sine, a speed of 0 stops it.
     *
     * @param zone The zone
     * @param speed The LFO speed, 0-99
     * @param depth The LFO depth, 0-99
     * @param delay The LFO delay, 0-99
     */
    private static void applyVibrato (final ISampleZone zone, final int speed, final int depth, final int delay)
    {
        final int lfoSpeed = Math.clamp (speed, 0, 99);
        if (lfoSpeed == 0)
            return;
        final int depthStep = Math.clamp (depth, 0, 99) * 8 / 101;
        final ILfoModulator pitchLfoModulator = zone.getPitchLfoModulator ();
        pitchLfoModulator.setDepth (LFO_DEPTH_CENTS[depthStep] / (double) IEnvelope.MAX_ENVELOPE_DEPTH);
        pitchLfoModulator.getDepthModWheelModulator ().setDepth (MOD_WHEEL_DEPTH_CENTS / (double) IEnvelope.MAX_ENVELOPE_DEPTH);
        final ILfo lfo = pitchLfoModulator.getSource ();
        lfo.setWaveform (LfoWaveform.SINE);
        lfo.setRate (1.65 + 0.0634 * lfoSpeed);
        // The delay brings in the vibrato one depth step at a time
        lfo.setDelay (depthStep * 2.35 / (100 - Math.clamp (delay, 0, 99)));
    }


    /**
     * Convert the release value into the time in which the level falls by 60 dB. As measured, it
     * doubles every 10 steps: 17 milliseconds at 0, 0.57 seconds at 50, 4.6 seconds at 80 and 11.4
     * seconds from 90 on.
     *
     * @param value The release, 0-99
     * @return The time in seconds
     */
    private static double getReleaseTime (final int value)
    {
        final int release = Math.clamp (value, 0, 99);
        final double tenth = 40 * Math.pow (2, (50 - 10 * (release / 10.0)) / 10.0);
        return 22.8 / Math.max (2, Math.floor (tenth * (1 - release % 10 / 20.0)));
    }


    /**
     * Create the zone of a sample of the S612 on the keys on which the X7000 places it.
     *
     * @param block The block of the sample
     * @param name The name of the zone
     * @return The zone or empty if the block holds no audio
     */
    private static Optional<ISampleZone> createS612Zone (final AkaiS612Block block, final String name)
    {
        // The end is the position after the last sample which is played. An invalid end (e.g. on
        // a blank disk) falls back to the recorded part of the memory
        int end = block.getEnd ();
        int start = block.getStart ();
        if (end < 2 || end > block.getSamples ().length || start < 0 || start >= end - 1)
        {
            end = block.getRecordingLength ();
            start = 0;
        }
        // A blank disk has valid points but only silence
        if (end < 2 || block.getRecordingLength () < 2)
            return Optional.empty ();

        final ISampleZone zone = new DefaultSampleZone (name, S612_LOW_KEY, S612_HIGH_KEY);
        zone.setSampleData (createSampleData (block.getSamples (), end, AkaiS612Block.SAMPLE_RATE));
        zone.setStart (start);
        zone.setStop (end - 1);
        // Transposing up plays the recorded pitch on a lower key
        zone.setKeyRoot (Math.clamp (S612_ROOT_KEY - (long) block.getTranspose (), 0, 127));
        zone.setTuning (block.getFineTune () * S612_FINE_TUNE_STEP);

        // Convert the sound settings into the ones of the S700 as the X7000 does when it loads a
        // disk of the S612
        applyRelease (zone, block.getDecay () / 4);
        applyFilter (zone, FILTER_OPEN - block.getFilter (), 0);
        final int lfoDepth = block.getLfoDepth () / 2 - block.getLfoDepth () / 8;
        if (lfoDepth > 0)
            applyVibrato (zone, Math.clamp ((block.getLfoRate () * 8 - 13) * 2L, 0, 99), lfoDepth, Math.max (0, 99 - block.getLfoDelay () / 2));

        // A loop point behind the end plays the sample once
        final int mode = block.getReplayMode ();
        final int loopStart = block.getLoop ();
        if ((mode == AkaiS612Block.MODE_LOOPING || mode == AkaiS612Block.MODE_ALTERNATE) && loopStart >= 0 && loopStart < end - 1)
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setType (mode == AkaiS612Block.MODE_ALTERNATE ? LoopType.ALTERNATING : LoopType.FORWARDS);
            loop.setStart (loopStart);
            loop.setEnd (end - 1);
            zone.addLoop (loop);
        }
        return Optional.of (zone);
    }


    /**
     * Convert 12 bit samples into 16 bit audio.
     *
     * @param samples The 12 bit samples, -2048 to 2047
     * @param numFrames The number of samples to use
     * @param sampleRate The sample rate
     * @return The sample data
     */
    private static InMemorySampleData createSampleData (final short [] samples, final int numFrames, final int sampleRate)
    {
        final byte [] pcm = new byte [numFrames * 2];
        for (int i = 0; i < numFrames; i++)
        {
            final int value = samples[i] << 4;
            pcm[i * 2] = (byte) (value & 0xFF);
            pcm[i * 2 + 1] = (byte) (value >> 8 & 0xFF);
        }
        return new InMemorySampleData (new DefaultAudioMetadata (1, sampleRate, 16, numFrames), pcm);
    }
}
