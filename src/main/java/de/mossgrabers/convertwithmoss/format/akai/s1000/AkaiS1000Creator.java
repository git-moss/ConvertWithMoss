// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s1000;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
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
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.akai.AkaiEnvelopeTime;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiDiskImageWriter;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiDiskImageWriter.AkaiFile;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiDiskImageWriter.AkaiVolume;


/**
 * Creator for disk images (*.iso) of the Akai S1000 and S3000 series. Each multi-sample source is
 * stored in its own volume, which contains its programs and samples. The volumes are distributed
 * over as many partitions of up to 60MB as required.
 *
 * All groups of a source are combined in one program, optionally each group becomes a separate
 * program. All programs of a volume have the same MIDI program number and therefore play layered. A
 * key-group has at most 4 velocity layers and each stereo layer occupies 2 of them (the left and
 * the right channel are separate mono samples). If a program requires more layers for a key range
 * or more than 99 key-groups, additional programs are created which are layered as well.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS1000Creator extends AbstractCreator<AkaiS1000CreatorUI>
{
    private static final int                    NAME_LENGTH          = 12;
    private static final int                    MAX_KEYGROUPS        = 99;
    private static final int                    SAMPLES_PER_KEYGROUP = 4;
    private static final int                    LOWEST_KEY           = 24;
    private static final int                    HIGHEST_KEY          = 127;
    private static final int                    MAX_POLYPHONY_S1000  = 16;
    private static final int                    MAX_POLYPHONY_S3000  = 32;
    private static final int                    MAX_PITCH_BEND       = 12;
    private static final int                    MAX_OCTAVE_SHIFT     = 2;
    private static final int                    MAX_MEMORY           = 32 * 1024 * 1024;

    /** The size of the program, key-group and sample headers of the S1000. */
    private static final int                    HEADER_SIZE_S1000    = 150;
    /** The size of the program, key-group and sample headers of the S3000. */
    private static final int                    HEADER_SIZE_S3000    = 192;

    private static final int                    PROGRAM_ID           = 1;
    private static final int                    KEYGROUP_ID          = 2;
    private static final int                    SAMPLE_ID            = 3;

    /** The loop is played on in the release phase. */
    private static final int                    LOOP_IN_RELEASE      = 0;
    /** The loop is played until the key is released. */
    private static final int                    LOOP_UNTIL_RELEASE   = 1;
    /** The sample is played without a loop. */
    private static final int                    LOOP_NONE            = 2;
    /** The sample is played up to its end, a note-off is ignored. */
    private static final int                    LOOP_PLAY_TO_END     = 3;
    /** The loop time which holds the loop until the release (instead of a number of repeats). */
    private static final int                    LOOP_HOLD            = 9999;

    /** The level of the program and of the program in the stereo mix. */
    private static final int                    PROGRAM_LEVEL        = 99;
    /** The intensity of LFO 1 to pitch, which is fixed to 50 on the S1000. */
    private static final int                    LFO1_TO_PITCH        = 50;

    /** The lowest sample rate of the samplers. */
    private static final int                    LOW_SAMPLE_RATE      = 22050;
    /** The highest sample rate of the samplers. */
    private static final int                    HIGH_SAMPLE_RATE     = 44100;

    private static final DestinationAudioFormat HIGH_RATE_FORMAT     = new DestinationAudioFormat (new int []
    {
        16
    }, HIGH_SAMPLE_RATE, false);
    private static final DestinationAudioFormat LOW_RATE_FORMAT      = new DestinationAudioFormat (new int []
    {
        16
    }, LOW_SAMPLE_RATE, true);

    /** The default settings of an envelope: attack, decay, sustain and release. */
    private static final int []                 DEFAULT_ENVELOPE     =
    {
        0,
        50,
        99,
        30
    };


    /** A sample which is stored as a sample file of a volume. */
    private static class Sample
    {
        String  name;
        byte [] data;
        int     sampleRate;
        int     rootKey;
        int     start;
        int     end;
        boolean hasLoop;
        int     loopStart;
        int     loopEnd;
        int     loopMode;


        int getNumFrames ()
        {
            return this.data.length / 2;
        }
    }


    /**
     * A sample in a key-group: one velocity layer resp. one channel of a stereo velocity layer.
     *
     * @param zone The zone from which the sample was created
     * @param sample The sample to play
     * @param pan The panning in the range of [-50..50]
     * @param tuning The tuning in semi-tones
     * @param loopMode The loop mode
     */
    private record KeygroupSample (ISampleZone zone, Sample sample, int pan, double tuning, int loopMode)
    {
        // Intentionally empty
    }


    /** All samples of one key range. */
    private static class KeyRange
    {
        final int                  lowKey;
        final int                  highKey;
        final List<KeygroupSample> samples = new ArrayList<> ();


        KeyRange (final int lowKey, final int highKey)
        {
            this.lowKey = lowKey;
            this.highKey = highKey;
        }
    }


    /**
     * One key-group of a program.
     *
     * @param keyRange The key-ranges covered by the key-group
     * @param samples The samples of the key-group
     */
    private record Keygroup (KeyRange keyRange, List<KeygroupSample> samples)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public AkaiS1000Creator (final INotifier notifier)
    {
        super ("Akai S1000/S3000", "S1000", notifier, new AkaiS1000CreatorUI ("S1000"));
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.writeImage (destinationFolder, List.of (multisampleSource), multisampleSource.getName ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        if (!multisampleSources.isEmpty ())
            this.writeImage (destinationFolder, multisampleSources, libraryName);
    }


    /**
     * Write a disk image which contains one volume for each of the given sources.
     *
     * @param destinationFolder Where to create the image
     * @param multisampleSources The sources to convert
     * @param name The name of the image
     * @throws IOException Could not write the image
     */
    private void writeImage (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String name) throws IOException
    {
        final boolean isS3000 = this.settingsConfiguration.isS3000 ();
        final AkaiDiskImageWriter writer = new AkaiDiskImageWriter (isS3000);

        final List<AkaiVolume> volumes = new ArrayList<> ();
        final Set<String> usedVolumeNames = new HashSet<> ();
        for (int i = 0; i < multisampleSources.size (); i++)
        {
            if (this.isCancelled ())
                return;

            final Optional<AkaiVolume> volume = this.createVolume (multisampleSources.get (i), writer, isS3000, usedVolumeNames);
            if (volume.isEmpty ())
                continue;
            volumes.add (volume.get ());

            // Stop if the image is full, the remaining sources are not converted
            if (!writer.fitsIntoImage (volumes))
            {
                volumes.removeLast ();
                final List<String> remainingNames = new ArrayList<> ();
                for (int j = i; j < multisampleSources.size (); j++)
                    remainingNames.add (multisampleSources.get (j).getName ());
                this.notifier.logError ("IDS_S1000_IMAGE_FULL", Integer.toString (AkaiDiskImageWriter.MAX_PARTITIONS), Integer.toString (remainingNames.size ()), String.join (", ", remainingNames));
                break;
            }
        }
        if (volumes.isEmpty () || this.isCancelled ())
            return;

        final File outputFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (name), "iso");
        this.notifier.log ("IDS_NOTIFY_STORING", outputFile.getAbsolutePath ());
        if (writer.write (outputFile, volumes, this::isCancelled))
            this.progress.notifyDone ();
    }


    /**
     * Create the volume of one source.
     *
     * @param multisampleSource The source
     * @param writer The writer of the image
     * @param isS3000 True to create S3000 programs and samples otherwise S1000
     * @param usedVolumeNames The names of all volumes created so far
     * @return The volume or empty if no zone could be stored
     * @throws IOException Could not convert the sample data
     */
    private Optional<AkaiVolume> createVolume (final IMultisampleSource multisampleSource, final AkaiDiskImageWriter writer, final boolean isS3000, final Set<String> usedVolumeNames) throws IOException
    {
        // The samplers play samples at 22.05kHz and 44.1kHz. Samples at higher rates are
        // down-sampled and samples at lower rates are up-sampled - move the positions with them
        this.recalculateSamplePositions (multisampleSource, LOW_SAMPLE_RATE, HIGH_SAMPLE_RATE);

        // By default all groups are combined in one program, optionally each group becomes a
        // separate program. Both play layered since they share the MIDI program number
        final String sourceName = multisampleSource.getName ();
        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (true);
        final List<String> programBaseNames = new ArrayList<> ();
        final List<List<ISampleZone>> programZones = new ArrayList<> ();
        if (this.settingsConfiguration.isWriteGroupsAsPrograms () && groups.size () > 1)
            for (int groupIndex = 0; groupIndex < groups.size (); groupIndex++)
            {
                final IGroup group = groups.get (groupIndex);
                programBaseNames.add (createGroupName (sourceName, group, groupIndex));
                programZones.add (new ArrayList<> (group.getSampleZones ()));
            }
        else
        {
            final List<ISampleZone> allZones = new ArrayList<> ();
            for (final IGroup group: groups)
                allZones.addAll (group.getSampleZones ());
            programBaseNames.add (sourceName);
            programZones.add (allZones);
        }

        final int maxSamples = writer.getMaxFilesPerVolume () - programZones.size ();
        final Set<String> usedFileNames = new HashSet<> ();
        final List<Sample> samples = new ArrayList<> ();
        final Map<Object, Sample> samplesByContent = new HashMap<> ();
        final int [] numDroppedZones = new int [1];
        final int maxPolyphony = isS3000 ? MAX_POLYPHONY_S3000 : MAX_POLYPHONY_S1000;
        final int polyphony = multisampleSource.getPolyphony () <= 0 ? maxPolyphony : Math.clamp (multisampleSource.getPolyphony (), 1, maxPolyphony);

        final List<AkaiFile> programFiles = new ArrayList<> ();
        for (int programIndex = 0; programIndex < programZones.size (); programIndex++)
        {
            final List<ISampleZone> zones = programZones.get (programIndex);
            if (zones.isEmpty ())
                continue;
            zones.sort (Comparator.comparingInt (ISampleZone::getKeyLow).thenComparingInt (ISampleZone::getVelocityLow));

            // Reserve the name of the program before the samples are named
            final String groupName = programBaseNames.get (programIndex);
            final String firstProgramName = createUniqueName (groupName, usedFileNames);
            final int octaveShift = this.calculateOctaveShift (groupName, zones);
            final List<KeyRange> keyRanges = new ArrayList<> ();
            for (final ISampleZone zone: zones)
            {
                if (this.isCancelled ())
                    return Optional.empty ();
                this.addZone (zone, octaveShift, keyRanges, samples, samplesByContent, usedFileNames, maxSamples, numDroppedZones);
            }

            final List<List<Keygroup>> programs = distributeKeygroups (keyRanges);
            if (programs.size () > 1)
                this.notifier.log ("IDS_S1000_PROGRAM_SPLIT", groupName, Integer.toString (programs.size ()));
            for (int i = 0; i < programs.size (); i++)
            {
                final String programName = i == 0 ? firstProgramName : createUniqueName (groupName + " " + (i + 1), usedFileNames);
                final byte [] programData = createProgram (programName, programs.get (i), zones.get (0), octaveShift, polyphony, isS3000);
                programFiles.add (new AkaiFile (programName, AkaiDiskImageWriter.FILE_TYPE_PROGRAM, programData));
            }
        }

        // Additional layered programs might exceed the files of the volume as well
        final int maxPrograms = writer.getMaxFilesPerVolume () - samples.size ();
        while (programFiles.size () > maxPrograms)
        {
            programFiles.removeLast ();
            numDroppedZones[0]++;
        }
        if (numDroppedZones[0] > 0)
            this.notifier.logError ("IDS_S1000_TOO_MANY_FILES", sourceName, Integer.toString (writer.getMaxFilesPerVolume ()));
        if (programFiles.isEmpty ())
        {
            this.notifier.logError ("IDS_S1000_NO_ZONES", sourceName);
            return Optional.empty ();
        }

        // Programs first, the samplers list the files in the order of the directory
        final List<AkaiFile> files = new ArrayList<> (programFiles);
        int memory = 0;
        int numBlocks = 0;
        for (final Sample sample: samples)
        {
            final byte [] sampleData = createSampleFile (sample, isS3000);
            files.add (new AkaiFile (sample.name, AkaiDiskImageWriter.FILE_TYPE_SAMPLE, sampleData));
            memory += sampleData.length;
            numBlocks += AkaiDiskImageWriter.calculateBlocks (sampleData.length);
        }
        for (final AkaiFile programFile: programFiles)
            numBlocks += AkaiDiskImageWriter.calculateBlocks (programFile.data ().length);

        final String volumeName = createUniqueName (sourceName, usedVolumeNames);
        if (numBlocks > writer.getMaxVolumeDataBlocks ())
        {
            this.notifier.logError ("IDS_S1000_VOLUME_TOO_LARGE", volumeName);
            return Optional.empty ();
        }
        if (memory > MAX_MEMORY)
            this.notifier.log ("IDS_S1000_MEMORY_EXCEEDED", volumeName, Integer.toString ((memory + 1024 * 1024 - 1) / (1024 * 1024)));

        return Optional.of (new AkaiVolume (volumeName, files));
    }


    /**
     * Calculate the octave shift of a program which moves zones below the lowest key of a key-group
     * (C0 = 24) into the key range of the sampler.
     *
     * @param programName The name of the program for logging
     * @param zones The zones of the program
     * @return The octave shift in the range of [0..2]
     */
    private int calculateOctaveShift (final String programName, final List<ISampleZone> zones)
    {
        int lowestKey = HIGHEST_KEY;
        int highestKey = 0;
        for (final ISampleZone zone: zones)
        {
            lowestKey = Math.min (lowestKey, Math.max (0, zone.getKeyLow ()));
            highestKey = Math.max (highestKey, Math.min (HIGHEST_KEY, zone.getKeyHigh ()));
        }

        int octaveShift = 0;
        while (lowestKey + 12 * octaveShift < LOWEST_KEY && octaveShift < MAX_OCTAVE_SHIFT && highestKey + 12 * (octaveShift + 1) <= HIGHEST_KEY)
            octaveShift++;
        if (lowestKey + 12 * octaveShift < LOWEST_KEY)
        {
            int numRemovedZones = 0;
            for (final ISampleZone zone: zones)
                if (isBelowLowestKey (zone, octaveShift))
                    numRemovedZones++;
            this.notifier.logError ("IDS_S1000_LOW_KEY_LIMITED", programName, Integer.toString (LOWEST_KEY - 12 * octaveShift), Integer.toString (numRemovedZones));
        }
        return octaveShift;
    }


    /**
     * Check if a zone lies completely below the lowest key of a key-group.
     *
     * @param zone The zone
     * @param octaveShift The octave shift of the program
     * @return True if the zone cannot be played
     */
    private static boolean isBelowLowestKey (final ISampleZone zone, final int octaveShift)
    {
        return zone.getKeyHigh () + 12 * octaveShift < LOWEST_KEY;
    }


    /**
     * Add the samples of a zone to the key range of the zone.
     *
     * @param zone The zone to add
     * @param octaveShift The octave shift of the program
     * @param keyRanges The key ranges of the program
     * @param samples All samples of the volume
     * @param samplesByContent The samples of the volume by their content, to re-use identical
     *            samples
     * @param usedFileNames The names of all files of the volume
     * @param maxSamples The maximum number of samples in the volume
     * @param numDroppedZones Counts the zones which could not be added since the volume is full
     * @throws IOException Could not convert the sample data
     */
    private void addZone (final ISampleZone zone, final int octaveShift, final List<KeyRange> keyRanges, final List<Sample> samples, final Map<Object, Sample> samplesByContent, final Set<String> usedFileNames, final int maxSamples, final int [] numDroppedZones) throws IOException
    {
        // A zone below the lowest key is removed. Clipping its key range would stack all of these
        // zones on the lowest key
        if (isBelowLowestKey (zone, octaveShift))
            return;

        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
        {
            this.notifier.logError (IDS_NOTIFY_ERR_MISSING_SAMPLE_DATA, zone.getName ());
            return;
        }

        // Zones below 22.05kHz have been re-calculated to 22.05kHz, which requires up-sampling
        final DestinationAudioFormat destinationFormat = sampleData.get ().getAudioMetadata ().getSampleRate () < LOW_SAMPLE_RATE ? LOW_RATE_FORMAT : HIGH_RATE_FORMAT;
        this.logResampling (zone, destinationFormat);
        final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData.get (), destinationFormat);
        final int numChannels = waveFile.getFormatChunk ().getNumberOfChannels ();
        if (numChannels > 2)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_MONO", Integer.toString (numChannels), zone.getName ());
            return;
        }
        final byte [] wavData = waveFile.getDataChunk ().getData ();
        final int numFrames = wavData.length / (2 * numChannels);
        if (numFrames <= 0)
            return;

        // The left and right channel of a stereo zone become 2 mono samples. An already stored
        // sample with identical content and parameters is re-used, e.g. when the same sample is
        // mapped to several key ranges or velocity layers
        final List<Sample> zoneSamples = new ArrayList<> ();
        final List<Object> newContentKeys = new ArrayList<> ();
        final List<Sample> newSamples = new ArrayList<> ();
        for (int channel = 0; channel < numChannels; channel++)
        {
            final Sample sample = createChannelSample (zone, wavData, numChannels, channel, numFrames, waveFile.getFormatChunk ().getSampleRate ());
            final Object contentKey = List.of (ByteBuffer.wrap (sample.data), Integer.valueOf (sample.sampleRate), Integer.valueOf (sample.start), Integer.valueOf (sample.end), Boolean.valueOf (sample.hasLoop), Integer.valueOf (sample.loopStart), Integer.valueOf (sample.loopEnd));
            final Sample existingSample = samplesByContent.get (contentKey);
            if (existingSample == null)
            {
                newContentKeys.add (contentKey);
                newSamples.add (sample);
                zoneSamples.add (sample);
            }
            else
                zoneSamples.add (existingSample);
        }

        if (samples.size () + newSamples.size () > maxSamples)
        {
            numDroppedZones[0]++;
            return;
        }

        // Name the new samples, the channels of a stereo sample get the suffixes -L and -R
        if (newSamples.size () == 2)
        {
            final String baseName = createUniqueStereoName (zone.getName (), usedFileNames);
            newSamples.get (0).name = baseName + "-L";
            newSamples.get (1).name = baseName + "-R";
        }
        else
            for (final Sample sample: newSamples)
                sample.name = createUniqueName (zone.getName (), usedFileNames);
        for (int i = 0; i < newSamples.size (); i++)
            samplesByContent.put (newContentKeys.get (i), newSamples.get (i));
        samples.addAll (newSamples);

        final int lowKey = Math.clamp (zone.getKeyLow () + 12L * octaveShift, LOWEST_KEY, HIGHEST_KEY);
        final int highKey = Math.clamp (zone.getKeyHigh () + 12L * octaveShift, lowKey, HIGHEST_KEY);
        KeyRange keyRange = null;
        for (final KeyRange range: keyRanges)
            if (range.lowKey == lowKey && range.highKey == highKey)
            {
                keyRange = range;
                break;
            }
        if (keyRange == null)
        {
            keyRange = new KeyRange (lowKey, highKey);
            keyRanges.add (keyRange);
        }

        final int loopMode = zoneSamples.get (0).loopMode;
        final int zonePan = (int) Math.round (Math.clamp (zone.getPanning (), -1, 1) * 50);
        for (int channel = 0; channel < zoneSamples.size (); channel++)
        {
            final Sample sample = zoneSamples.get (channel);
            // A re-used sample might have a different root key, which is compensated by the tuning.
            // The octave shift transposes the whole program which is compensated as well
            final double tuning = zone.getTuning () + sample.rootKey - Math.clamp (zone.getKeyRoot (), 0, 127) - 12 * octaveShift;
            int pan = zonePan;
            if (zoneSamples.size () == 2)
                pan = Math.clamp (zonePan + (channel == 0 ? -50L : 50L), -50, 50);
            keyRange.samples.add (new KeygroupSample (zone, sample, pan, tuning, loopMode));
        }
    }


    /**
     * Create a mono sample from one channel of a zone.
     *
     * @param zone The zone
     * @param wavData The 16-bit audio data of the zone
     * @param numChannels The number of channels of the audio data
     * @param channel The index of the channel to extract
     * @param numFrames The number of frames of the audio data
     * @param sampleRate The sample rate of the audio data
     * @return The sample
     */
    private static Sample createChannelSample (final ISampleZone zone, final byte [] wavData, final int numChannels, final int channel, final int numFrames, final int sampleRate)
    {
        final Sample sample = new Sample ();
        sample.sampleRate = sampleRate;
        sample.rootKey = Math.clamp (zone.getKeyRoot (), 0, 127);
        sample.data = new byte [numFrames * 2];
        for (int i = 0; i < numFrames; i++)
        {
            final int offset = (i * numChannels + channel) * 2;
            sample.data[i * 2] = wavData[offset];
            sample.data[i * 2 + 1] = wavData[offset + 1];
        }

        final int stop = zone.getStop ();
        sample.end = stop <= 0 || stop > numFrames ? numFrames : stop;
        sample.start = Math.clamp (zone.getStart (), 0, sample.end - 1);

        // The samplers only loop forwards, an alternating loop is played forwards as well
        sample.loopMode = LOOP_NONE;
        final List<ISampleLoop> loops = zone.getLoops ();
        if (!loops.isEmpty ())
        {
            final ISampleLoop loop = loops.get (0);
            final int loopEnd = Math.clamp (loop.getEnd (), 1, numFrames);
            final int loopStart = Math.clamp (loop.getStart (), 0, loopEnd - 1);
            if (loopEnd > loopStart)
            {
                sample.hasLoop = true;
                sample.loopStart = loopStart;
                sample.loopEnd = loopEnd;
                sample.loopMode = loop.isLoopUntilRelease () ? LOOP_UNTIL_RELEASE : LOOP_IN_RELEASE;
            }
        }
        if (zone.isOneShot ())
            sample.loopMode = LOOP_PLAY_TO_END;
        return sample;
    }


    /**
     * Distribute the samples of the key ranges over key-groups and the key-groups over programs. A
     * key-group holds up to 4 samples (velocity layers resp. channels), the samples which do not
     * fit are moved to a key-group of the same key range in the next program. A program holds up to
     * 99 key-groups.
     *
     * @param keyRanges The key ranges
     * @return The key-groups of each program
     */
    private static List<List<Keygroup>> distributeKeygroups (final List<KeyRange> keyRanges)
    {
        // Split the samples of each key range into key-groups of up to 4 samples. The 2 channels of
        // a stereo zone stay in the same key-group. The n-th key-group of each key range goes to
        // the n-th layer
        final List<List<Keygroup>> layers = new ArrayList<> ();
        for (final KeyRange keyRange: keyRanges)
        {
            final List<KeygroupSample> samples = keyRange.samples;
            List<KeygroupSample> current = new ArrayList<> ();
            int layer = 0;
            for (int i = 0; i < samples.size (); i++)
            {
                final KeygroupSample keygroupSample = samples.get (i);
                final boolean isStereo = i + 1 < samples.size () && samples.get (i + 1).zone () == keygroupSample.zone ();
                if (current.size () + (isStereo ? 2 : 1) > SAMPLES_PER_KEYGROUP)
                {
                    addToLayer (layers, layer++, new Keygroup (keyRange, current));
                    current = new ArrayList<> ();
                }
                current.add (keygroupSample);
                if (isStereo)
                {
                    i++;
                    current.add (samples.get (i));
                }
            }
            if (!current.isEmpty ())
                addToLayer (layers, layer, new Keygroup (keyRange, current));
        }

        final List<List<Keygroup>> programs = new ArrayList<> ();
        for (final List<Keygroup> layerKeygroups: layers)
            for (int i = 0; i < layerKeygroups.size (); i += MAX_KEYGROUPS)
                programs.add (new ArrayList<> (layerKeygroups.subList (i, Math.min (i + MAX_KEYGROUPS, layerKeygroups.size ()))));
        return programs;
    }


    /**
     * Add a key-group to a layer.
     *
     * @param layers The layers
     * @param layer The index of the layer
     * @param keygroup The key-group to add
     */
    private static void addToLayer (final List<List<Keygroup>> layers, final int layer, final Keygroup keygroup)
    {
        while (layers.size () <= layer)
            layers.add (new ArrayList<> ());
        layers.get (layer).add (keygroup);
    }

    // -----------------------------------------------------------
    // Programs


    /**
     * Create the data of a program file: the program header followed by the key-groups.
     *
     * @param name The name of the program
     * @param keygroups The key-groups of the program
     * @param firstZone The first zone of the group, which provides the settings of the program
     * @param octaveShift The octave shift of the program
     * @param polyphony The polyphony
     * @param isS3000 True to create an S3000 program otherwise S1000
     * @return The data of the file
     */
    private static byte [] createProgram (final String name, final List<Keygroup> keygroups, final ISampleZone firstZone, final int octaveShift, final int polyphony, final boolean isS3000)
    {
        final int headerSize = isS3000 ? HEADER_SIZE_S3000 : HEADER_SIZE_S1000;
        final byte [] data = new byte [headerSize * (keygroups.size () + 1)];

        data[0] = PROGRAM_ID;
        putText (data, 3, name);
        // MIDI program number 1 on MIDI channel 1: all programs of the volume play layered
        data[15] = 0;
        data[16] = 0;
        // The polyphony is stored 0-based
        data[17] = (byte) (polyphony - 1);
        // Priority NORM
        data[18] = 1;
        data[19] = LOWEST_KEY;
        data[20] = (byte) HIGHEST_KEY;
        data[21] = (byte) octaveShift;
        // Auxiliary output OFF
        data[22] = (byte) 0xFF;
        data[23] = PROGRAM_LEVEL;
        data[24] = 0;
        data[25] = PROGRAM_LEVEL;
        data[26] = (byte) toIntensity (firstZone.getAmplitudeVelocityModulator ().getDepth ());
        data[27] = (byte) toIntensity (firstZone.getAmplitudeKeyTracking ());
        // The rate of LFO 2 (the pan LFO of the S1000)
        data[29] = 50;
        // The LFOs of the notes are de-synchronized by default
        data[59] = 1;

        writeLfo1 (data, firstZone, isS3000);

        int pitchBendUp = 0;
        int pitchBendDown = 0;
        for (final Keygroup keygroup: keygroups)
            for (final KeygroupSample keygroupSample: keygroup.samples ())
            {
                pitchBendUp = Math.max (pitchBendUp, keygroupSample.zone ().getBendUp ());
                pitchBendDown = Math.max (pitchBendDown, Math.abs (keygroupSample.zone ().getBendDown ()));
            }
        data[39] = (byte) Math.clamp (Math.round (pitchBendUp / 100.0), 0, MAX_PITCH_BEND);
        data[42] = (byte) keygroups.size ();
        // Soft pedal to loudness, attack and filter
        data[62] = 10;
        data[63] = 10;
        data[64] = 10;

        if (isS3000)
        {
            data[73] = (byte) Math.clamp (Math.round (pitchBendDown / 100.0), 0, MAX_PITCH_BEND);
            // The default sources of the assignable modulations of the S3000. All of their amounts
            // are 0 except the ones which use one of the LFOs
            data[76] = 6;
            data[77] = 8;
            data[78] = 1;
            data[79] = 6;
            data[80] = 3;
            data[81] = 6;
            data[82] = 6;
            data[83] = 6;
            data[84] = 5;
            data[85] = 3;
            data[86] = 10;
            data[87] = 10;
            data[88] = 5;
        }

        for (int i = 0; i < keygroups.size (); i++)
            writeKeygroup (data, headerSize * (i + 1), keygroups.get (i), isS3000);
        return data;
    }


    /**
     * Write the settings of LFO 1 which modulates the pitch (vibrato).
     *
     * @param data The data of the program
     * @param zone The zone which provides the pitch modulation
     * @param isS3000 True to create an S3000 program otherwise S1000
     */
    private static void writeLfo1 (final byte [] data, final ISampleZone zone, final boolean isS3000)
    {
        // Default rate of 50 (about 5Hz)
        data[33] = 50;

        final ILfoModulator modulator = zone.getPitchLfoModulator ();
        final ILfo lfo = modulator.getSource ();
        if (lfo == null)
            return;

        // The full output of LFO 1 modulates the pitch by the amount of LFO 1 to pitch
        final double fullDepth = AkaiS1000ProgramConverter.pitchAmountToSemitones (LFO1_TO_PITCH) * 100.0 / IEnvelope.MAX_ENVELOPE_DEPTH;
        data[34] = (byte) Math.clamp (Math.round (Math.abs (modulator.getDepth ()) / fullDepth * 99), 0, 99);
        data[36] = (byte) Math.clamp (Math.round (Math.abs (modulator.getDepthModWheelModulator ().getDepth ()) / fullDepth * 99), 0, 99);
        if (data[34] == 0 && data[36] == 0)
            return;

        final double rate = lfo.getRate ();
        if (rate > 0)
            data[33] = (byte) Math.clamp (Math.round (50 + 49 * Math.log (rate / AkaiS1000ProgramConverter.LFO_RATE_CENTER_HZ) / Math.log (AkaiS1000ProgramConverter.LFO_RATE_FACTOR)), 0, 99);
        data[35] = (byte) (lfo.getDelay () > 0 ? AkaiEnvelopeTime.fromSeconds (lfo.getDelay ()) : 0);
        // De-synchronized means that each note has its own LFO which starts with the note
        data[59] = (byte) (lfo.isKeySync () ? 1 : 0);

        if (isS3000)
            data[97] = (byte) switch (lfo.getWaveform ())
            {
                case SAWTOOTH_UP, SAWTOOTH_DOWN -> 1;
                case SQUARE -> 2;
                case RANDOM -> 3;
                default -> 0;
            };
    }


    /**
     * Write a key-group.
     *
     * @param data The data of the program
     * @param offset The offset of the key-group in the data
     * @param keygroup The key-group
     * @param isS3000 True to create an S3000 key-group otherwise S1000
     */
    private static void writeKeygroup (final byte [] data, final int offset, final Keygroup keygroup, final boolean isS3000)
    {
        // The settings which only exist once for a key-group are taken from its first zone
        final List<KeygroupSample> samples = keygroup.samples ();
        final ISampleZone zone = samples.get (0).zone ();

        data[offset] = KEYGROUP_ID;
        data[offset + 3] = (byte) keygroup.keyRange ().lowKey;
        data[offset + 4] = (byte) keygroup.keyRange ().highKey;

        // Filter, the envelope 2 modulates either the filter or the pitch
        int filter = 99;
        IEnvelope envelope2 = null;
        final Optional<IFilter> optFilter = zone.getFilter ();
        if (optFilter.isPresent () && optFilter.get ().getType () == FilterType.LOW_PASS)
        {
            final IFilter lowPass = optFilter.get ();
            filter = findCutoff (lowPass.getCutoff ());
            data[offset + 8] = (byte) Math.clamp (Math.round (lowPass.getCutoffKeyTracking () * 12), 0, 24);
            data[offset + 9] = (byte) toIntensity (lowPass.getCutoffVelocityModulator ().getDepth ());
            final IEnvelopeModulator cutoffModulator = lowPass.getCutoffEnvelopeModulator ();
            data[offset + 11] = (byte) toIntensity (cutoffModulator.getDepth ());
            if (data[offset + 11] != 0)
                envelope2 = cutoffModulator.getSource ();
            if (isS3000)
                data[offset + 149] = (byte) Math.clamp (Math.round (lowPass.getResonance () * 15), 0, 15);
        }
        data[offset + 7] = (byte) filter;

        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        final int pitchIntensity = toIntensity (pitchModulator.getDepth ());
        if (pitchIntensity != 0 && (envelope2 == null || envelope2 == pitchModulator.getSource ()))
        {
            data[offset + 29] = (byte) pitchIntensity;
            envelope2 = pitchModulator.getSource ();
        }

        writeEnvelope (data, offset + 12, zone.getAmplitudeEnvelopeModulator ().getSource ());
        writeEnvelope (data, offset + 20, envelope2);

        // Not documented, the value of all key-groups of the library CD-ROMs
        data[offset + 31] = 4;
        data[offset + 32] = (byte) 0xFF;
        data[offset + 33] = (byte) 0xFF;

        for (int i = 0; i < SAMPLES_PER_KEYGROUP; i++)
        {
            final int sampleOffset = offset + 34 + i * 24;
            final KeygroupSample keygroupSample = i < samples.size () ? samples.get (i) : null;
            writeKeygroupSample (data, sampleOffset, keygroupSample);
            // Key tracking: 0=TRACK 1=FIXED
            if (keygroupSample != null && keygroupSample.zone ().getKeyTracking () < 0.5)
                data[offset + 132 + i] = 1;
        }

        if (isS3000)
        {
            data[offset + 150] = LFO1_TO_PITCH;
            data[offset + 156] = 99;
            data[offset + 158] = 85;
        }
    }


    /**
     * Write a sample of a key-group.
     *
     * @param data The data of the program
     * @param offset The offset of the key-group sample in the data
     * @param keygroupSample The sample, null if not used
     */
    private static void writeKeygroupSample (final byte [] data, final int offset, final KeygroupSample keygroupSample)
    {
        // The address of the sample in memory is not known, the sampler resolves the sample by its
        // name when loading the program
        data[offset + 20] = (byte) 0xFF;
        data[offset + 21] = (byte) 0xFF;
        data[offset + 22] = (byte) 0xFF;
        data[offset + 23] = (byte) 0xFF;

        if (keygroupSample == null)
        {
            putText (data, offset, "");
            return;
        }

        final ISampleZone zone = keygroupSample.zone ();
        putText (data, offset, keygroupSample.sample ().name);
        data[offset + 12] = (byte) Math.clamp (zone.getVelocityLow (), 0, 127);
        data[offset + 13] = (byte) Math.clamp (zone.getVelocityHigh (), 1, 127);

        // The tuning is a 16-bit fixed point value: semi-tones and 1/256 fractions of a semi-tone
        final double tuning = Math.clamp (keygroupSample.tuning (), -50, 50);
        int semitones = (int) Math.floor (tuning);
        int fraction = (int) Math.round ((tuning - semitones) * 256);
        if (fraction >= 256)
        {
            semitones++;
            fraction = 0;
        }
        data[offset + 14] = (byte) fraction;
        data[offset + 15] = (byte) Math.clamp (semitones, -50, 50);

        data[offset + 16] = (byte) findLoudness (zone.getGain () - getProgramGain ());
        data[offset + 18] = (byte) keygroupSample.pan ();
        // The loop mode of the key-group sample is the one of the sample plus 1 (0 = AS SAMPLE)
        data[offset + 19] = (byte) (keygroupSample.loopMode () + 1);
    }


    /**
     * Write an envelope.
     *
     * @param data Where to write the envelope
     * @param offset The offset of the envelope in the data
     * @param envelope The envelope, null to write the default settings
     */
    private static void writeEnvelope (final byte [] data, final int offset, final IEnvelope envelope)
    {
        int attack = DEFAULT_ENVELOPE[0];
        int decay = DEFAULT_ENVELOPE[1];
        int sustain = DEFAULT_ENVELOPE[2];
        int release = DEFAULT_ENVELOPE[3];
        if (envelope != null)
        {
            if (envelope.getAttackTime () >= 0)
                attack = AkaiEnvelopeTime.fromSeconds (envelope.getAttackTime ());
            if (envelope.getDecayTime () >= 0)
                decay = AkaiEnvelopeTime.fromSeconds (envelope.getDecayTime ());
            if (envelope.getSustainLevel () >= 0)
                sustain = findSustain (envelope.getSustainLevel ());
            if (envelope.getReleaseTime () >= 0)
                release = AkaiEnvelopeTime.fromSeconds (envelope.getReleaseTime ());

            // The polarity of the time modulations is inverted, see AkaiS1000ProgramConverter
            data[offset + 4] = (byte) toIntensity (-envelope.getTimeVelocityTracking ());
            data[offset + 7] = (byte) toIntensity (-envelope.getTimeKeyTracking ());
        }
        data[offset] = (byte) attack;
        data[offset + 1] = (byte) decay;
        data[offset + 2] = (byte) sustain;
        data[offset + 3] = (byte) release;
    }

    // -----------------------------------------------------------
    // Samples


    /**
     * Create the data of a sample file: the sample header followed by the 16-bit audio data.
     *
     * @param sample The sample
     * @param isS3000 True to create an S3000 sample otherwise S1000
     * @return The data of the file
     */
    private static byte [] createSampleFile (final Sample sample, final boolean isS3000)
    {
        final int headerSize = isS3000 ? HEADER_SIZE_S3000 : HEADER_SIZE_S1000;
        final byte [] data = new byte [headerSize + sample.data.length];

        data[0] = SAMPLE_ID;
        // Band-width: 0 = 10kHz, 1 = 20kHz
        data[1] = (byte) (sample.sampleRate > LOW_SAMPLE_RATE ? 1 : 0);
        data[2] = (byte) sample.rootKey;
        putText (data, 3, sample.name);
        // Valid sample
        data[15] = (byte) 0x80;
        data[16] = (byte) (sample.hasLoop ? 1 : 0);
        data[19] = (byte) sample.loopMode;

        // The address of the sample in memory (22-25) is set by the sampler when loading. The
        // CD3000 stores the same place-holder in all of its samples
        if (isS3000)
            putInt32 (data, 22, 0x00010100);
        putInt32 (data, 26, sample.getNumFrames ());
        putInt32 (data, 30, sample.start);
        putInt32 (data, 34, sample.end);

        // The 1st of the 8 loops: the end of the loop, the fine and coarse length and the time
        if (sample.hasLoop)
        {
            putInt32 (data, 38, sample.loopEnd);
            putInt32 (data, 44, sample.loopEnd - sample.loopStart);
            putInt16 (data, 48, LOOP_HOLD);
        }

        if (isS3000)
            data[134] = 1;
        // The address of the stereo partner in memory is not known
        data[136] = (byte) 0xFF;
        data[137] = (byte) 0xFF;
        putInt16 (data, 138, sample.sampleRate);

        System.arraycopy (sample.data, 0, data, headerSize, sample.data.length);
        return data;
    }

    // -----------------------------------------------------------
    // Value conversions


    /**
     * Get the gain of the program level and the level of the program in the stereo mix. Both are
     * set to the maximum.
     *
     * @return The gain in dB
     */
    private static double getProgramGain ()
    {
        final double fullLevel = AkaiS1000ProgramConverter.FULL_LEVEL * AkaiS1000ProgramConverter.DECIBEL_PER_STEP;
        return 2 * (AkaiS1000ProgramConverter.scaledLoudnessToDecibel (PROGRAM_LEVEL) - fullLevel);
    }


    /**
     * Find the loudness offset of a key-group sample which comes closest to the given gain.
     *
     * @param gain The gain in dB
     * @return The loudness in the range of [-50..50]
     */
    private static int findLoudness (final double gain)
    {
        int bestValue = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int value = -50; value <= 50; value++)
        {
            final double distance = Math.abs (AkaiS1000ProgramConverter.scaledLoudnessToDecibel (value) - gain);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                bestValue = value;
            }
        }
        return bestValue;
    }


    /**
     * Find the sustain setting of an envelope which comes closest to the given level.
     *
     * @param level The sustain level in the range of [0..1]
     * @return The sustain in the range of [0..99]
     */
    private static int findSustain (final double level)
    {
        if (level <= 0)
            return 0;

        // The sustain is an attenuation on the loudness scale, compare in decibel
        final double decibel = 20 * Math.log10 (Math.min (level, 1));
        int bestValue = 99;
        double bestDistance = Double.MAX_VALUE;
        for (int value = 1; value <= 99; value++)
        {
            final double sustainLevel = AkaiS1000ProgramConverter.scaledSustainToLevel (value);
            if (sustainLevel <= 0)
                continue;
            final double distance = Math.abs (20 * Math.log10 (sustainLevel) - decibel);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                bestValue = value;
            }
        }
        return bestValue;
    }


    /**
     * Find the filter setting which comes closest to the given cutoff frequency.
     *
     * @param cutoff The cutoff frequency in Hertz
     * @return The filter setting in the range of [0..99]
     */
    private static int findCutoff (final double cutoff)
    {
        if (cutoff <= 0)
            return 0;

        // The cutoff frequencies grow exponentially, therefore compare on a logarithmic scale
        final double logCutoff = Math.log (cutoff);
        int bestValue = 99;
        double bestDistance = Double.MAX_VALUE;
        for (int value = 0; value <= 99; value++)
        {
            final double distance = Math.abs (Math.log (AkaiS1000ProgramConverter.FILTER_CUTOFF[value]) - logCutoff);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                bestValue = value;
            }
        }
        return bestValue;
    }


    /**
     * Convert a modulation depth of the model into an intensity of the sampler.
     *
     * @param depth The depth in the range of [-1..1]
     * @return The intensity in the range of [-50..50]
     */
    private static int toIntensity (final double depth)
    {
        return Math.clamp (Math.round (depth * 50), -50, 50);
    }

    // -----------------------------------------------------------
    // Names


    /**
     * Create the name of a program for a group of a source with several groups.
     *
     * @param sourceName The name of the source
     * @param group The group
     * @param groupIndex The index of the group
     * @return The name
     */
    private static String createGroupName (final String sourceName, final IGroup group, final int groupIndex)
    {
        final String groupName = group.getName ();
        if (groupName != null && !AkaiDiskImageWriter.toAkaiString (groupName, NAME_LENGTH).isBlank ())
            return groupName;
        return sourceName + " " + (groupIndex + 1);
    }


    /**
     * Create a name in the Akai character set which is not yet used.
     *
     * @param name The name from which to create the name
     * @param usedNames The names already in use, the new name is added
     * @return The unique name
     */
    private static String createUniqueName (final String name, final Set<String> usedNames)
    {
        final String baseName = createBaseName (name, NAME_LENGTH);
        String result = baseName;
        int counter = 2;
        while (usedNames.contains (result))
            result = addCounter (baseName, counter++, NAME_LENGTH);
        usedNames.add (result);
        return result;
    }


    /**
     * Create the name of a stereo sample in the Akai character set, which gets the suffixes -L and
     * -R for its channels. Both resulting names are not yet used.
     *
     * @param name The name from which to create the name
     * @param usedNames The names already in use, the names of both channels are added
     * @return The name without the suffix of the channel
     */
    private static String createUniqueStereoName (final String name, final Set<String> usedNames)
    {
        final int maxLength = NAME_LENGTH - 2;
        final String baseName = createBaseName (name, maxLength);
        String result = baseName;
        int counter = 2;
        while (usedNames.contains (result + "-L") || usedNames.contains (result + "-R"))
            result = addCounter (baseName, counter++, maxLength);
        usedNames.add (result + "-L");
        usedNames.add (result + "-R");
        return result;
    }


    /**
     * Convert a name to the Akai character set.
     *
     * @param name The name to convert
     * @param maxLength The maximum length of the name
     * @return The converted name, never empty
     */
    private static String createBaseName (final String name, final int maxLength)
    {
        // Characters which are not in the Akai character set become spaces, collapse them
        final String baseName = name == null ? "" : AkaiDiskImageWriter.toAkaiString (name.replace ('_', ' ').replaceAll ("[^A-Za-z0-9#+\\-.]+", " ").trim (), maxLength);
        return baseName.isBlank () ? "NO NAME" : baseName;
    }


    /**
     * Add a number to the end of a name.
     *
     * @param baseName The name
     * @param counter The number to add
     * @param maxLength The maximum length of the result
     * @return The name with the number
     */
    private static String addCounter (final String baseName, final int counter, final int maxLength)
    {
        final String suffix = " " + counter;
        return baseName.substring (0, Math.min (baseName.length (), maxLength - suffix.length ())).trim () + suffix;
    }

    // -----------------------------------------------------------
    // Data helpers


    /**
     * Store a text in the Akai character set (12 characters).
     *
     * @param data Where to store the text
     * @param offset The offset in the data
     * @param text The text
     */
    private static void putText (final byte [] data, final int offset, final String text)
    {
        System.arraycopy (AkaiDiskImageWriter.toAkaiText (text, NAME_LENGTH), 0, data, offset, NAME_LENGTH);
    }


    /**
     * Store a 16-bit value (little-endian).
     *
     * @param data Where to store the value
     * @param offset The offset in the data
     * @param value The value
     */
    private static void putInt16 (final byte [] data, final int offset, final int value)
    {
        data[offset] = (byte) (value & 0xFF);
        data[offset + 1] = (byte) (value >> 8 & 0xFF);
    }


    /**
     * Store a 32-bit value (little-endian).
     *
     * @param data Where to store the value
     * @param offset The offset in the data
     * @param value The value
     */
    private static void putInt32 (final byte [] data, final int offset, final int value)
    {
        putInt16 (data, offset, value & 0xFFFF);
        putInt16 (data, offset + 2, value >>> 16);
    }
}
