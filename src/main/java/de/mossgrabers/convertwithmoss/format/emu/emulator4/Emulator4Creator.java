// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.emu.emulator4;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.emu.EmuLfoModulation;


/**
 * Creator for E-mu Emulator IV bank files (*.e4b). Every multi-sample source becomes one preset in
 * the bank; a library collects all sources into a single bank. Every zone is written as one voice
 * with a single zone entry, which keeps the per-zone tuning, volume, filter and envelope settings.
 * Samples are stored as 16-bit mono PCM (stereo sources are mixed down) and are de-duplicated by
 * their content. The format was reverse-engineered by the mpc2emu project, see
 * documentation/design/E4B_FORMAT.md. Written banks have not been verified on hardware yet but
 * validate against the mpc2emu reference parser. Files round-trip through
 * {@link Emulator4Detector}.
 *
 * @author Jürgen Moßgraber
 */
public class Emulator4Creator extends AbstractCreator<Emulator4CreatorUI>
{
    /** The maximum sample playback rate of the EOS samplers. */
    private static final int                    MAX_SAMPLE_RATE               = 48000;

    private static final DestinationAudioFormat EMULATOR_4_DESTINATION_FORMAT = new DestinationAudioFormat (new int []
    {
        16
    }, MAX_SAMPLE_RATE, false);


    /** Holds one de-duplicated sample to be written as an E3S1 chunk. */
    private static class Sample
    {
        String  name;
        byte [] pcm;
        int     sampleRate;
        boolean hasLoop;
        boolean loopInRelease;
        int     loopStart;
        int     loopEnd;
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Emulator4Creator (final INotifier notifier)
    {
        super ("E-mu Emulator IV", "E4B", notifier, new Emulator4CreatorUI ("E4B"));
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.writeBank (destinationFolder, List.of (multisampleSource), multisampleSource.getName (), null);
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
            this.writeBank (destinationFolder, multisampleSources, libraryName, null);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        final List<IInstrumentSource> instrumentSources = performanceSource.getInstruments ();
        if (instrumentSources.isEmpty ())
            return;

        // Every instrument becomes one preset of the bank, the multimap assigns the presets to
        // the MIDI channels
        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        for (final IInstrumentSource instrumentSource: instrumentSources)
            multisampleSources.add (instrumentSource.getMultisampleSource ());
        this.writeBank (destinationFolder, multisampleSources, performanceSource.getName (), instrumentSources);
    }


    /**
     * Write one bank file for the given sources.
     *
     * @param destinationFolder Where to create the bank file
     * @param multisampleSources The sources to convert, each becomes one preset
     * @param name The bank name, for a performance also the name of the multisetup
     * @param instrumentSources The instruments of the sources if the bank is created from a
     *            performance, null to assign the first preset to all channels
     * @throws IOException Could not write the bank
     */
    private void writeBank (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String name, final List<IInstrumentSource> instrumentSources) throws IOException
    {
        final boolean writeCdImage = this.settingsConfiguration.writeCdImage ();
        final String safeName = SafeFileNames.create (name);
        final File outputFile = this.createUniqueFilename (destinationFolder, safeName, writeCdImage ? "iso" : "e4b");
        this.notifier.log ("IDS_NOTIFY_STORING", outputFile.getAbsolutePath ());

        final List<Sample> samples = new ArrayList<> ();
        final Map<Object, Integer> sampleIndicesByContent = new HashMap<> ();
        final Set<String> usedSampleNames = new HashSet<> ();
        final List<byte []> presetBodies = new ArrayList<> ();
        final List<String> presetNames = new ArrayList<> ();
        final List<IInstrumentSource> presetInstruments = new ArrayList<> ();

        for (int sourceIndex = 0; sourceIndex < multisampleSources.size (); sourceIndex++)
        {
            final IMultisampleSource multisampleSource = multisampleSources.get (sourceIndex);
            if (presetBodies.size () >= Emulator4Constants.MAX_PRESETS)
            {
                this.notifier.logError ("IDS_E4B_TOO_MANY_PRESETS", multisampleSource.getName ());
                break;
            }

            // Samples above the maximum EOS rate are down-sampled - move the positions with them
            this.recalculateAllSamplePositions (multisampleSource, MAX_SAMPLE_RATE, true);

            final List<ISampleZone> zones = new ArrayList<> ();
            for (final IGroup group: multisampleSource.getNonEmptyGroups (true))
                zones.addAll (group.getSampleZones ());

            final List<byte []> voices = new ArrayList<> ();
            int numMixedDown = 0;
            for (final ISampleZone zone: zones)
            {
                final int sampleIndex = this.addSample (zone, samples, sampleIndicesByContent, usedSampleNames);
                if (sampleIndex == 0)
                    continue;
                if (sampleIndex < 0)
                    numMixedDown++;
                voices.add (createVoice (zone, Math.abs (sampleIndex)));
            }
            if (numMixedDown > 0)
                this.notifier.log ("IDS_E4B_MIXED_TO_MONO", Integer.toString (numMixedDown), multisampleSource.getName ());
            if (voices.isEmpty ())
            {
                this.notifier.logError ("IDS_E4B_NO_ZONES", multisampleSource.getName ());
                continue;
            }

            // The written file is the bank, so its 16 character preset names do not need to repeat
            // the bank a source came from - which would only leave room for the bank itself
            final String presetName = createPresetName (multisampleSource);
            presetBodies.add (createPresetBody (presetBodies.size (), presetName, voices));
            presetNames.add (presetName);
            if (instrumentSources != null)
                presetInstruments.add (instrumentSources.get (sourceIndex));
        }

        if (presetBodies.isEmpty ())
            return;

        // The bank is written anyway since it might be used with a sampler which has less memory
        // than the maximum and the user might want to remove some presets on the sampler
        long sampleMemory = 0;
        for (final Sample sample: samples)
            sampleMemory += sample.pcm.length;
        if (sampleMemory > Emulator4Constants.MAX_SAMPLE_MEMORY)
            this.notifier.logError ("IDS_E4B_EXCEEDS_SAMPLE_MEMORY", name, Long.toString (Math.ceilDiv (sampleMemory, 1024L * 1024L)));

        // A performance assigns its presets to the MIDI channels with the volume and panning of
        // the instruments and names the multisetup. Otherwise, all channels play the first preset
        final int [] channelPresets = instrumentSources == null ? new int [Emulator4Constants.MULTIMAP_CHANNELS] : this.assignChannels (presetNames, presetInstruments);
        final int [] channelVolumes = new int [Emulator4Constants.MULTIMAP_CHANNELS];
        final int [] channelPannings = new int [Emulator4Constants.MULTIMAP_CHANNELS];
        for (int channel = 0; channel < Emulator4Constants.MULTIMAP_CHANNELS; channel++)
        {
            final int preset = channelPresets[channel];
            if (instrumentSources != null && preset >= 0)
            {
                final IInstrumentSource instrumentSource = presetInstruments.get (preset);
                channelVolumes[channel] = toChannelVolume (instrumentSource.getGain ());
                channelPannings[channel] = toChannelPanning (instrumentSource.getPanning ());
            }
            else
                channelVolumes[channel] = 127;
        }
        final byte [] multimap = createMultimap (channelPresets, channelVolumes, channelPannings);
        final byte [] masterSetup = createMasterSetup (instrumentSources == null ? null : name, channelPresets, channelVolumes, channelPannings);

        if (writeCdImage)
        {
            final ByteArrayOutputStream bankData = new ByteArrayOutputStream ();
            writeFile (bankData, presetBodies, presetNames, samples, multimap, masterSetup);
            Emu3DiskImage.writeImage (outputFile, List.of (new Emu3DiskImage.ImageFile (safeName, bankData.toByteArray ())), Emu3DiskImage.ImageLayout.EOS, Emu3DiskImage.DEFAULT_FOLDER_NAME);
        }
        else
            try (final OutputStream out = new BufferedOutputStream (Files.newOutputStream (outputFile.toPath ())))
            {
                writeFile (out, presetBodies, presetNames, samples, multimap, masterSetup);
            }
        this.notifier.log ("IDS_NOTIFY_PROGRESS_DONE");
    }


    /**
     * Assign the presets to the 32 MIDI channels of the multimap (A1-A16 and B1-B16). Since only
     * one preset can be assigned to a channel, a preset whose channel is already in use, which is
     * set to Omni or Off or which uses a channel above B16 is assigned to the next free channel.
     *
     * @param presetNames The names of the presets
     * @param presetInstruments The instruments of the presets
     * @return The index of the preset for each channel, -1 if no preset is assigned
     */
    private int [] assignChannels (final List<String> presetNames, final List<IInstrumentSource> presetInstruments)
    {
        final int [] channelPresets = new int [Emulator4Constants.MULTIMAP_CHANNELS];
        Arrays.fill (channelPresets, -1);

        final List<Integer> unassignedPresets = new ArrayList<> ();
        for (int preset = 0; preset < presetInstruments.size (); preset++)
        {
            final int midiChannel = presetInstruments.get (preset).getMidiChannel ();
            if (midiChannel >= 0 && midiChannel < Emulator4Constants.MULTIMAP_CHANNELS && channelPresets[midiChannel] < 0)
                channelPresets[midiChannel] = preset;
            else
                unassignedPresets.add (Integer.valueOf (preset));
        }

        int freeChannel = 0;
        for (final Integer preset: unassignedPresets)
        {
            while (freeChannel < Emulator4Constants.MULTIMAP_CHANNELS && channelPresets[freeChannel] >= 0)
                freeChannel++;
            final String presetName = presetNames.get (preset.intValue ());
            if (freeChannel >= Emulator4Constants.MULTIMAP_CHANNELS)
            {
                this.notifier.logError ("IDS_E4B_NO_FREE_CHANNEL", presetName);
                continue;
            }
            channelPresets[freeChannel] = preset.intValue ();
            this.notifier.log ("IDS_E4B_CHANNEL_MOVED", presetName, getChannelName (freeChannel));
        }
        return channelPresets;
    }


    /**
     * Get the name of a MIDI channel of the multimap.
     *
     * @param channel The channel index 0-31
     * @return The name, e.g. 'A1' or 'B16'
     */
    private static String getChannelName (final int channel)
    {
        return (channel < 16 ? "A" : "B") + (channel % 16 + 1);
    }


    /**
     * Convert the gain of an instrument to the volume of a multimap channel. The volume curve of
     * the channel is not known, the MIDI volume curve of 40 * log10 (volume / 127) dB is assumed.
     *
     * @param gain The gain in dB
     * @return The volume in the range of 0 to 127
     */
    private static int toChannelVolume (final double gain)
    {
        return Math.clamp (Math.round (127.0 * Math.pow (10.0, gain / 40.0)), 0, 127);
    }


    /**
     * Convert the panning of an instrument to the panning of a multimap channel.
     *
     * @param panning The panning in the range of -1 (left) to 1 (right)
     * @return The panning in the range of -64 to 63
     */
    private static int toChannelPanning (final double panning)
    {
        return Math.clamp (Math.round (panning * 64.0), -64, 63);
    }


    /**
     * Create the E4Ma multimap chunk. It starts with the 2 byte chunk index (always 0), followed by
     * one 8 byte entry per MIDI channel: the preset index (-1 if the channel is disabled), volume
     * (0-127), panning (-64 to 63), submix (0xFF = voice, 0 = main, 1-3 = sub 1-3) and 3 zero
     * bytes.
     *
     * @param channelPresets The index of the preset for each channel, -1 if no preset is assigned
     * @param channelVolumes The volume for each channel
     * @param channelPannings The panning for each channel
     * @return The data of the chunk
     */
    private static byte [] createMultimap (final int [] channelPresets, final int [] channelVolumes, final int [] channelPannings)
    {
        final byte [] multimap = new byte [2 + Emulator4Constants.E4MA_SIZE];
        for (int channel = 0; channel < Emulator4Constants.MULTIMAP_CHANNELS; channel++)
        {
            final int offset = 2 + channel * Emulator4Constants.MULTIMAP_ENTRY_SIZE;
            Emulator4Constants.putU16BE (multimap, offset, channelPresets[channel]);
            multimap[offset + 2] = (byte) channelVolumes[channel];
            multimap[offset + 3] = (byte) channelPannings[channel];
            multimap[offset + 4] = (byte) 0xFF;
        }
        return multimap;
    }


    /**
     * Create the EMSt master setup chunk from the default one. It contains the name of the
     * multisetup and one 32 byte record per MIDI channel which repeats the preset, volume and
     * panning of the multimap, followed by the pitch (signed 16 bit), the modulation (0-127) and
     * the submix. Pitch, modulation and submix keep their defaults (0, 0 and voice).
     *
     * @param name The name of the multisetup, null to keep the default name
     * @param channelPresets The index of the preset for each channel, -1 if no preset is assigned
     * @param channelVolumes The volume for each channel
     * @param channelPannings The panning for each channel
     * @return The data of the chunk
     */
    private static byte [] createMasterSetup (final String name, final int [] channelPresets, final int [] channelVolumes, final int [] channelPannings)
    {
        final byte [] masterSetup = Emulator4Constants.getDefaultMasterSetup ();
        if (name != null)
            Emulator4Constants.encodeName (masterSetup, Emulator4Constants.MSETUP_NAME_OFFSET, name);
        for (int channel = 0; channel < Emulator4Constants.MULTIMAP_CHANNELS; channel++)
        {
            final int offset = Emulator4Constants.MSETUP_CHANNELS_OFFSET + channel * Emulator4Constants.MSETUP_CHANNEL_SIZE;
            Emulator4Constants.putU16BE (masterSetup, offset, channelPresets[channel]);
            masterSetup[offset + 2] = (byte) channelVolumes[channel];
            masterSetup[offset + 3] = (byte) channelPannings[channel];
        }
        return masterSetup;
    }


    /**
     * Get the name to write for a preset. The detector puts the bank of a source in front of its
     * name, so that a preset which is only named after its articulation ('Dark Tremolo') stays
     * identifiable and unique. The written file is that bank, so its preset names do not need to
     * repeat it - and could not: they hold 16 characters, which the bank alone would fill.
     *
     * @param multisampleSource The multi-sample source
     * @return The name of the preset
     */
    private static String createPresetName (final IMultisampleSource multisampleSource)
    {
        final String name = multisampleSource.getName ();
        final String bank = multisampleSource.getMetadata ().getDescription ();
        if (name == null || bank == null || bank.isBlank ())
            return name;
        final String prefix = bank + " - ";
        return name.startsWith (prefix) && name.length () > prefix.length () ? name.substring (prefix.length ()) : name;
    }


    /**
     * Convert the sample of a zone to 16-bit mono PCM and add it to the bank samples, re-using an
     * already added sample with identical content.
     *
     * @param zone The zone
     * @param samples The samples collected so far
     * @param sampleIndicesByContent The 1-based indices of the collected samples by their content
     * @param usedSampleNames All sample names used so far
     * @return The 1-based index of the sample, negated if the sample was newly mixed down from
     *         stereo; 0 if the zone must be skipped
     * @throws IOException Could not convert the sample data
     */
    private int addSample (final ISampleZone zone, final List<Sample> samples, final Map<Object, Integer> sampleIndicesByContent, final Set<String> usedSampleNames) throws IOException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
        {
            this.notifier.logError (IDS_NOTIFY_ERR_MISSING_SAMPLE_DATA, zone.getName ());
            return 0;
        }

        this.logResampling (zone, EMULATOR_4_DESTINATION_FORMAT);
        final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData.get (), EMULATOR_4_DESTINATION_FORMAT);
        final int numChannels = waveFile.getFormatChunk ().getNumberOfChannels ();
        if (numChannels > 2)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_MONO", Integer.toString (numChannels), zone.getName ());
            return 0;
        }
        final int sampleRate = waveFile.getFormatChunk ().getSampleRate ();

        final byte [] wavData = waveFile.getDataChunk ().getData ();
        final boolean isStereo = numChannels == 2;
        final byte [] pcm = isStereo ? mixToMono (wavData) : wavData;
        final int numFrames = pcm.length / 2;
        if (numFrames <= 0)
            return 0;

        // The loop is a property of the sample in this format. Backwards loops cannot be
        // expressed; an alternating loop is written as a forward loop
        boolean hasLoop = false;
        boolean loopInRelease = false;
        int loopStart = 0;
        int loopEnd = 0;
        for (final ISampleLoop loop: zone.getLoops ())
            if (loop.getType () == LoopType.FORWARDS || loop.getType () == LoopType.ALTERNATING)
            {
                loopStart = Math.clamp (loop.getStart (), 0, numFrames - 1);
                loopEnd = Math.clamp (loop.getEnd (), loopStart + 1, numFrames);
                hasLoop = true;
                loopInRelease = !loop.isLoopUntilRelease ();
                break;
            }

        final int rootKey = Math.clamp (zone.getKeyRoot () < 0 ? zone.getKeyLow () : zone.getKeyRoot (), 0, 127);

        // Re-use an already written sample with identical content and parameters, e.g. when the
        // same sample is mapped to several key ranges or velocity layers
        final Object contentKey = List.of (ByteBuffer.wrap (pcm), Integer.valueOf (sampleRate), Boolean.valueOf (hasLoop), Boolean.valueOf (loopInRelease), Integer.valueOf (loopStart), Integer.valueOf (loopEnd), Integer.valueOf (rootKey));
        final Integer existingIndex = sampleIndicesByContent.get (contentKey);
        if (existingIndex != null)
            return existingIndex.intValue ();

        if (samples.size () >= Emulator4Constants.MAX_SAMPLES)
        {
            this.notifier.logError ("IDS_E4B_TOO_MANY_SAMPLES", zone.getName ());
            return 0;
        }

        final Sample sample = new Sample ();
        // The root note suffix (e.g. '_C3') is appended to the name; shorten the base name so the
        // suffix always fits into the 16 characters
        final String suffix = Emulator4Constants.formatNoteSuffix (rootKey);
        sample.name = createUniqueSampleName (zone.getName (), usedSampleNames, Emulator4Constants.NAME_LENGTH - suffix.length ()) + suffix;
        sample.pcm = pcm;
        sample.sampleRate = sampleRate;
        sample.hasLoop = hasLoop;
        sample.loopInRelease = loopInRelease;
        sample.loopStart = loopStart;
        sample.loopEnd = loopEnd;
        samples.add (sample);

        final int index = samples.size ();
        sampleIndicesByContent.put (contentKey, Integer.valueOf (index));
        return isStereo ? -index : index;
    }


    /**
     * Mix interleaved 16-bit stereo PCM down to mono.
     *
     * @param stereo The interleaved little-endian stereo data
     * @return The mono data
     */
    private static byte [] mixToMono (final byte [] stereo)
    {
        final int numFrames = stereo.length / 4;
        final byte [] mono = new byte [numFrames * 2];
        for (int i = 0; i < numFrames; i++)
        {
            final int left = stereo[i * 4 + 1] << 8 | stereo[i * 4] & 0xFF;
            final int right = stereo[i * 4 + 3] << 8 | stereo[i * 4 + 2] & 0xFF;
            final int value = (left + right) / 2;
            mono[i * 2] = (byte) (value & 0xFF);
            mono[i * 2 + 1] = (byte) (value >> 8 & 0xFF);
        }
        return mono;
    }


    /**
     * Create one voice block with a single zone entry from a zone.
     *
     * @param zone The zone
     * @param sampleIndex The 1-based index of the sample of the zone
     * @return The voice block
     */
    private static byte [] createVoice (final ISampleZone zone, final int sampleIndex)
    {
        final byte [] voice = new byte [Emulator4Constants.VOICE_SIZE + Emulator4Constants.ZONE_ENTRY_SIZE];

        final int keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        final int keyHigh = Math.clamp (zone.getKeyHigh (), keyLow, 127);
        final int velocityLow = Math.clamp (zone.getVelocityLow (), 0, 127);
        final int velocityHigh = Math.clamp (zone.getVelocityHigh (), velocityLow, 127);

        // The voice parameters. The offset at [2] is how the hardware locates the next voice
        Emulator4Constants.putU16BE (voice, 2, Emulator4Constants.VOICE_SIZE + Emulator4Constants.ZONE_ENTRY_SIZE);
        voice[4] = 1;
        voice[7] = 0x64;
        // The voice level key window and velocity range must mirror the span of its zones,
        // otherwise velocity layers play stacked instead of switched
        voice[14] = (byte) keyLow;
        voice[17] = (byte) keyHigh;
        voice[18] = (byte) velocityLow;
        voice[21] = (byte) velocityHigh;
        voice[25] = 0x7F;

        // Tuning: the integer part goes to the coarse tune, the rest to the fine tune (in 1/64
        // semitone units); the key transpose at [34] stays 0
        final double tuning = zone.getTuning ();
        final int semitones = Math.clamp ((int) Math.round (tuning), -72, 24);
        voice[35] = (byte) semitones;
        voice[36] = (byte) Math.clamp (Math.round ((tuning - semitones) * 64.0), -64, 63);
        voice[38] = (byte) (zone.getKeyTracking () == 0 ? 1 : 0);
        voice[51] = (byte) 0x80;
        // The fine tuning above, the volume and the panning belong to the voice as long as it has
        // only a single zone, which is always the case here; the matching fields of the zone entry
        // are only used by a voice with several zones and must stay zero (E4XT hardware confirmed,
        // see git-moss/ConvertWithMoss#220)
        voice[54] = (byte) Math.clamp (Math.round (zone.getGain ()), -96, 24);
        voice[55] = (byte) Math.clamp (Math.round (zone.getPanning () * 64.0), -64, 63);

        // The filter setting; without a filter write the EOS bypass state (4-pole low-pass,
        // fully open, no resonance)
        final Optional<IFilter> optFilter = zone.getFilter ();
        final IFilter filter = optFilter.isPresent () ? optFilter.get () : null;
        if (filter == null)
        {
            voice[58] = 0x00;
            voice[60] = (byte) 0xFF;
            voice[61] = 0x00;
        }
        else
        {
            voice[58] = (byte) getFilterTypeCode (filter);
            voice[60] = (byte) Emulator4Constants.hertzToCutoff (filter.getCutoff ());
            voice[61] = (byte) Math.clamp (Math.round (filter.getResonance () * 127), 0, 127);
        }

        // The primary zone table with the amplitude envelope, the filter envelope and the
        // default LFO settings
        System.arraycopy (Emulator4Constants.PRIMARY_ZONE_TEMPLATE, 0, voice, Emulator4Constants.VOICE_PZT_OFFSET, Emulator4Constants.PRIMARY_ZONE_TEMPLATE.length);
        writeAmplitudeEnvelope (voice, zone);
        final double filterEnvelopeDepth = filter == null ? 0 : writeFilterEnvelope (voice, filter);

        // The modulation cord table: start from the EOS factory default cord set (required for
        // non-transpose voices to be recognized) and set the depths of the used routings
        System.arraycopy (Emulator4Constants.MOD_CORD_TEMPLATE, 0, voice, Emulator4Constants.VOICE_MOD_OFFSET, Emulator4Constants.MOD_CORD_TEMPLATE.length);
        writePitchModulation (voice, zone);
        writeLfos (voice, zone);
        final double velocityDepth = zone.getAmplitudeVelocityModulator ().getDepth ();
        voice[Emulator4Constants.VOICE_MOD_OFFSET + Emulator4Constants.MOD_VELOCITY_AMOUNT] = (byte) Math.clamp (Math.round (velocityDepth * 127), 0, 127);
        if (filterEnvelopeDepth != 0)
            voice[Emulator4Constants.VOICE_MOD_OFFSET + Emulator4Constants.MOD_FILTER_ENVELOPE_AMOUNT] = (byte) Math.clamp (Math.round (filterEnvelopeDepth * 127), -127, 127);
        if (filter != null && filter.getCutoffKeyTracking () != 0)
            voice[Emulator4Constants.VOICE_MOD_OFFSET + Emulator4Constants.MOD_KEY_TRACKING_AMOUNT] = (byte) Math.clamp (Math.round (filter.getCutoffKeyTracking () / Emulator4Constants.FULL_KEY_TRACKING * 127), -127, 127);
        if (filter != null && filter.getCutoffVelocityModulator ().getDepth () != 0)
            voice[Emulator4Constants.VOICE_MOD_OFFSET + Emulator4Constants.MOD_VELOCITY_CUTOFF_AMOUNT] = (byte) Math.clamp (Math.round (filter.getCutoffVelocityModulator ().getDepth () * 127), -127, 127);

        // The zone entry
        final int entryOffset = Emulator4Constants.VOICE_SIZE;
        voice[entryOffset + 2] = (byte) keyLow;
        voice[entryOffset + 5] = (byte) keyHigh;
        voice[entryOffset + 6] = (byte) velocityLow;
        voice[entryOffset + 9] = (byte) velocityHigh;
        Emulator4Constants.putU16BE (voice, entryOffset + 10, sampleIndex);
        voice[entryOffset + 14] = (byte) Math.clamp (zone.getKeyRoot () < 0 ? keyLow : zone.getKeyRoot (), 0, 127);

        return voice;
    }


    /**
     * Write the pitch bend range and the pitch envelope of a zone. The bend range is the amount of
     * the default cord from the pitch wheel to the pitch, which bends up and down by the same
     * range; the larger one of the two ranges of the zone is used. The pitch envelope is the
     * auxiliary envelope with a new cord into the pitch behind the default cord set.
     *
     * @param voice The voice block, which already contains the default cord set
     * @param zone The zone
     */
    private static void writePitchModulation (final byte [] voice, final ISampleZone zone)
    {
        final int modOffset = Emulator4Constants.VOICE_MOD_OFFSET;
        final int bendCents = Math.max (Math.abs (zone.getBendUp ()), Math.abs (zone.getBendDown ()));
        voice[modOffset + Emulator4Constants.MOD_PITCH_WHEEL_AMOUNT] = (byte) Math.clamp (Math.round (bendCents / Emulator4Constants.FULL_PITCH_CENTS * 127), 0, 127);

        final IEnvelopeModulator modulator = zone.getPitchEnvelopeModulator ();
        final int amount = Math.clamp (Math.round (modulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH / Emulator4Constants.FULL_PITCH_CENTS * 127), -127, 127);
        if (amount == 0)
            return;
        writeModulationEnvelope (voice, Emulator4Constants.VOICE_PZT_OFFSET + Emulator4Constants.PZT_AUX_ENVELOPE, modulator.getSource ());
        for (int slot = 0; slot < Emulator4Constants.NUM_MOD_CORDS; slot++)
        {
            final int cordOffset = modOffset + slot * Emulator4Constants.MOD_CORD_SIZE;
            if (voice[cordOffset + Emulator4Constants.MOD_CORD_SOURCE] == 0 && voice[cordOffset + Emulator4Constants.MOD_CORD_DESTINATION] == 0)
            {
                voice[cordOffset + Emulator4Constants.MOD_CORD_SOURCE] = (byte) Emulator4Constants.MOD_SOURCE_AUX_ENV_FIRST;
                voice[cordOffset + Emulator4Constants.MOD_CORD_DESTINATION] = (byte) Emulator4Constants.MOD_DEST_PITCH;
                voice[cordOffset + Emulator4Constants.MOD_CORD_AMOUNT] = (byte) amount;
                return;
            }
        }
    }


    /**
     * Write the LFOs of a zone: the default cord from LFO 1 to the pitch carries the vibrato, new
     * cords behind the default cord set route the tremolo and the cutoff LFO. The settings of the
     * used LFOs are written into the primary zone table.
     *
     * @param voice The voice block, which already contains the default cord set
     * @param zone The zone
     */
    private static void writeLfos (final byte [] voice, final ISampleZone zone)
    {
        final int modOffset = Emulator4Constants.VOICE_MOD_OFFSET;
        final List<EmuLfoModulation.Cord> cords = new ArrayList<> ();
        for (int slot = 0; slot < Emulator4Constants.NUM_MOD_CORDS; slot++)
        {
            final int cordOffset = modOffset + slot * Emulator4Constants.MOD_CORD_SIZE;
            final int source = voice[cordOffset + Emulator4Constants.MOD_CORD_SOURCE] & 0xFF;
            final int destination = voice[cordOffset + Emulator4Constants.MOD_CORD_DESTINATION] & 0xFF;
            if (source == 0 && destination == 0)
                break;
            cords.add (new EmuLfoModulation.Cord (source, destination, voice[cordOffset + Emulator4Constants.MOD_CORD_AMOUNT] / 127.0));
        }

        final ILfo [] lfos = EmuLfoModulation.createLfos (zone, cords, Emulator4Constants.NUM_MOD_CORDS);
        for (int slot = 0; slot < cords.size (); slot++)
        {
            final EmuLfoModulation.Cord cord = cords.get (slot);
            final int cordOffset = modOffset + slot * Emulator4Constants.MOD_CORD_SIZE;
            voice[cordOffset + Emulator4Constants.MOD_CORD_SOURCE] = (byte) cord.source ();
            voice[cordOffset + Emulator4Constants.MOD_CORD_DESTINATION] = (byte) cord.destination ();
            voice[cordOffset + Emulator4Constants.MOD_CORD_AMOUNT] = (byte) Math.clamp (Math.round (cord.amount () * 127), -127, 127);
        }

        final int [] lfoOffsets =
        {
            Emulator4Constants.VOICE_PZT_OFFSET + Emulator4Constants.PZT_LFO1,
            Emulator4Constants.VOICE_PZT_OFFSET + Emulator4Constants.PZT_LFO2
        };
        for (int i = 0; i < lfos.length; i++)
        {
            final ILfo lfo = lfos[i];
            if (lfo == null)
                continue;
            final int offset = lfoOffsets[i];
            voice[offset + Emulator4Constants.LFO_RATE] = (byte) EmuLfoModulation.rateToEosValue (EmuLfoModulation.getRate (lfo));
            voice[offset + Emulator4Constants.LFO_SHAPE] = (byte) EmuLfoModulation.fromWaveform (lfo.getWaveform ());
            voice[offset + Emulator4Constants.LFO_DELAY] = (byte) EmuLfoModulation.delayToEosValue (lfo.getDelay ());
            voice[offset + Emulator4Constants.LFO_VARIATION] = 0;
            voice[offset + Emulator4Constants.LFO_FREE_RUN] = (byte) (lfo.isKeySync () ? 0 : 1);
        }
    }


    /**
     * Write the amplitude envelope of a zone into the primary zone table of a voice. The 6-stage
     * EOS envelope uses the standard ADSR mapping: attack 1 rises to full level, decay 1 falls to
     * the sustain level which decay 2 holds, release 1 falls to silence.
     *
     * @param voice The voice block
     * @param zone The zone
     */
    private static void writeAmplitudeEnvelope (final byte [] voice, final ISampleZone zone)
    {
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        final int offset = Emulator4Constants.VOICE_PZT_OFFSET;

        final double sustainLevel = envelope.getSustainLevel ();
        final int sustain = sustainLevel < 0 ? 127 : (int) Math.clamp (Math.round (sustainLevel * 127), 0, 127);
        final double attackTime = envelope.getAttackTime ();
        final double holdTime = envelope.getHoldTime ();
        final double decayTime = envelope.getDecayTime ();
        final double releaseTime = envelope.getReleaseTime ();

        // A hold stage is expressed with the attack 2 stage: it moves to the same (full) level as
        // attack 1 and therefore plateaus for its rate time
        voice[offset] = (byte) (attackTime < 0 ? 0 : Emulator4Constants.envelopeTimeToRate (attackTime));
        voice[offset + 1] = 127;
        voice[offset + 2] = (byte) (holdTime < 0 ? 0 : Emulator4Constants.envelopeTimeToRate (holdTime));
        voice[offset + 3] = 127;
        voice[offset + 4] = (byte) (decayTime < 0 ? 0 : Emulator4Constants.envelopeTimeToRate (decayTime));
        voice[offset + 5] = (byte) sustain;
        voice[offset + 6] = 0;
        voice[offset + 7] = (byte) sustain;
        voice[offset + 8] = (byte) (releaseTime < 0 ? Emulator4Constants.DEFAULT_RELEASE_RATE : Emulator4Constants.envelopeTimeToRate (releaseTime));
        voice[offset + 9] = 0;
        voice[offset + 10] = 0;
        voice[offset + 11] = 0;
    }


    /**
     * Write the filter envelope of a zone into the primary zone table of a voice. The envelope
     * shape is always stored at full scale; its depth and direction is the amount of the filter
     * envelope to cutoff modulation cord, which the caller writes into the cord table.
     *
     * @param voice The voice block
     * @param filter The filter
     * @return The depth of the filter envelope modulation (-1..1), 0 if there is none
     */
    private static double writeFilterEnvelope (final byte [] voice, final IFilter filter)
    {
        final IEnvelopeModulator modulator = filter.getCutoffEnvelopeModulator ();
        final double depth = modulator.getDepth ();
        if (depth == 0)
            return 0;

        writeModulationEnvelope (voice, Emulator4Constants.VOICE_PZT_OFFSET + Emulator4Constants.PZT_FILTER_ENVELOPE, modulator.getSource ());
        return Math.clamp (depth, -1, 1);
    }


    /**
     * Write the shape of a filter or auxiliary envelope into the primary zone table of a voice. The
     * envelope is always stored at full scale; its depth and direction is the amount of the cord
     * which routes it.
     *
     * @param voice The voice block
     * @param offset The offset of the envelope in the voice block
     * @param envelope The envelope
     */
    private static void writeModulationEnvelope (final byte [] voice, final int offset, final IEnvelope envelope)
    {
        final double sustainLevel = envelope.getSustainLevel ();
        final int sustain = sustainLevel < 0 ? 127 : (int) Math.clamp (Math.round (sustainLevel * 127), 0, 127);
        final double attackTime = envelope.getAttackTime ();
        final double decayTime = envelope.getDecayTime ();
        final double releaseTime = envelope.getReleaseTime ();

        voice[offset] = (byte) (attackTime < 0 ? 0 : Emulator4Constants.envelopeTimeToRate (attackTime));
        voice[offset + 1] = 127;
        voice[offset + 2] = 0;
        voice[offset + 3] = 127;
        voice[offset + 4] = (byte) (decayTime < 0 ? 0 : Emulator4Constants.envelopeTimeToRate (decayTime));
        voice[offset + 5] = (byte) sustain;
        voice[offset + 6] = 0;
        voice[offset + 7] = (byte) sustain;
        voice[offset + 8] = (byte) (releaseTime < 0 ? Emulator4Constants.DEFAULT_RELEASE_RATE : Emulator4Constants.envelopeTimeToRate (releaseTime));
        voice[offset + 9] = 0;
        voice[offset + 10] = 0;
        voice[offset + 11] = 0;
    }


    /**
     * Map a model filter to the EOS filter type byte. The byte encodes the filter group in the
     * upper bits and the slope variant in the lower 3 bits.
     *
     * @param filter The filter
     * @return The filter type byte
     */
    private static int getFilterTypeCode (final IFilter filter)
    {
        final int poles = filter.getPoles ();
        return switch (filter.getType ())
        {
            case LOW_PASS -> getLowPassPolesID (poles);
            case HIGH_PASS -> poles >= 4 ? 0x09 : 0x08;
            case BAND_PASS -> poles >= 4 ? 0x11 : 0x10;
            case BAND_REJECTION -> 0x12;
        };
    }


    private static int getLowPassPolesID (final int poles)
    {
        if (poles <= 2)
            return 0x01;
        return poles >= 6 ? 0x02 : 0x00;
    }


    /**
     * Create the body of an E4P1 preset chunk from its voices.
     *
     * @param presetIndex The 0-based index of the preset in the bank
     * @param name The preset name
     * @param voices The voice blocks
     * @return The chunk body
     */
    private static byte [] createPresetBody (final int presetIndex, final String name, final List<byte []> voices)
    {
        int voicesSize = 0;
        for (final byte [] voice: voices)
            voicesSize += voice.length;

        // Only the last voice of a preset is followed by 2 trailing zero bytes
        final byte [] body = new byte [Emulator4Constants.PRESET_HEADER_SIZE + voicesSize + 2];
        Emulator4Constants.putU16BE (body, 0, presetIndex);
        Emulator4Constants.encodeName (body, 2, name);
        body[19] = 0x52;
        Emulator4Constants.putU16BE (body, 20, voices.size ());
        body[28] = 0x78;
        if (voices.size () > 1)
        {
            body[41] = 0x04;
            body[43] = 0x01;
        }
        body[52] = 0x52;
        body[53] = 0x23;
        body[54] = 0x00;
        body[55] = 0x7E;
        body[56] = (byte) 0xFF;
        body[57] = (byte) 0xFF;
        body[58] = (byte) 0xFF;
        body[59] = (byte) 0xFF;

        int offset = Emulator4Constants.PRESET_HEADER_SIZE;
        for (final byte [] voice: voices)
        {
            System.arraycopy (voice, 0, body, offset, voice.length);
            offset += voice.length;
        }
        return body;
    }


    /**
     * Create the header of an E3S1 sample chunk. All offsets are byte offsets relative to the start
     * of the 92 byte EOS sample struct, which begins after the 2 byte sample index.
     *
     * @param sample The sample
     * @param sampleIndex The 1-based index of the sample in the bank
     * @return The header
     */
    private static byte [] createSampleHeader (final Sample sample, final int sampleIndex)
    {
        final byte [] header = new byte [Emulator4Constants.SAMPLE_HEADER_SIZE];
        final int structSize = Emulator4Constants.SAMPLE_STRUCT_SIZE;
        final int endOffset = structSize + sample.pcm.length - 2;

        Emulator4Constants.putU16BE (header, 0, sampleIndex);
        Emulator4Constants.encodeName (header, 2, sample.name);
        Emulator4Constants.putU32LE (header, 22, structSize);
        Emulator4Constants.putU32LE (header, 30, endOffset);
        if (sample.hasLoop)
        {
            Emulator4Constants.putU32LE (header, 38, (long) sample.loopStart * 2 + structSize);
            Emulator4Constants.putU32LE (header, 46, Math.min ((long) sample.loopEnd * 2 + structSize, endOffset));
        }
        else
        {
            Emulator4Constants.putU32LE (header, 38, structSize);
            Emulator4Constants.putU32LE (header, 46, endOffset);
        }
        Emulator4Constants.putU32LE (header, 54, sample.sampleRate);
        // The playback pitch is not taken from the sample rate field above, which is
        // informational only - it is this signed offset in 1/64 semitones relative to the 44100 Hz
        // playback rate of the sampler
        Emulator4Constants.putU16LE (header, 58, Emulator4Constants.calculatePitchOffset (sample.sampleRate));
        int options = Emulator4Constants.OPTIONS_MONO;
        if (sample.hasLoop)
            options = Emulator4Constants.OPTIONS_MONO_LOOP | (sample.loopInRelease ? Emulator4Constants.OPTION_LOOP_IN_RELEASE : 0);
        Emulator4Constants.putU16LE (header, 60, options);
        Emulator4Constants.putU32LE (header, 62, structSize);
        return header;
    }


    /**
     * Assemble and write the bank.
     *
     * @param outputStream Where to write the bank to
     * @param presetBodies The bodies of the preset chunks
     * @param presetNames The names of the presets, for the table of contents
     * @param samples The samples
     * @param multimap The data of the E4Ma multimap chunk
     * @param masterSetup The data of the EMSt master setup chunk
     * @throws IOException Could not write the bank
     */
    private static void writeFile (final OutputStream outputStream, final List<byte []> presetBodies, final List<String> presetNames, final List<Sample> samples, final byte [] multimap, final byte [] masterSetup) throws IOException
    {
        final int sampleCount = samples.size ();
        final int presetBodiesSize = presetBodies.size ();

        // Calculate the chunk offsets. Chunks are word aligned; only sample chunks can have an
        // odd size since all other chunk sizes are even
        final int numTocEntries = 1 + presetBodiesSize + sampleCount;
        final int tocChunkSize = 8 + numTocEntries * Emulator4Constants.TOC_ENTRY_SIZE;

        int position = 12 + tocChunkSize;
        final int e4maOffset = position;
        position += 8 + multimap.length;

        final int [] presetOffsets = new int [presetBodiesSize];
        for (int i = 0; i < presetBodiesSize; i++)
        {
            presetOffsets[i] = position;
            position += 8 + presetBodies.get (i).length;
        }

        final int [] sampleOffsets = new int [sampleCount];
        final int [] sampleBodySizes = new int [sampleCount];
        for (int i = 0; i < sampleCount; i++)
        {
            sampleOffsets[i] = position;
            sampleBodySizes[i] = Emulator4Constants.SAMPLE_HEADER_SIZE + samples.get (i).pcm.length;
            position += 8 + sampleBodySizes[i] + sampleBodySizes[i] % 2;
        }

        position += 8 + masterSetup.length;

        // The FORM size uses the EOS convention which excludes the 4 byte form type, so it is 4
        // less than the standard IFF value and ends inside the trailing zeros of the EMSt chunk
        final long formSize = position - 12L;

        // The table of contents lists all chunks except the trailing EMSt. As in hardware-saved
        // banks, the listed size excludes the 2 byte index at the start of each chunk
        final byte [] toc = new byte [numTocEntries * Emulator4Constants.TOC_ENTRY_SIZE];
        createTocEntry (toc, 0, Emulator4Constants.E4MA_TAG, multimap.length - 2, e4maOffset, 0, "Multimap");
        for (int i = 0; i < presetBodiesSize; i++)
            createTocEntry (toc, 1 + i, Emulator4Constants.PRESET_TAG, presetBodies.get (i).length - 2, presetOffsets[i], i, presetNames.get (i));
        for (int i = 0; i < sampleCount; i++)
            createTocEntry (toc, 1 + presetBodiesSize + i, Emulator4Constants.SAMPLE_TAG, sampleBodySizes[i] - 2, sampleOffsets[i], i + 1, samples.get (i).name);

        final OutputStream out = outputStream;
        out.write (Emulator4Constants.FORM_MAGIC);
        writeU32BE (out, formSize);
        out.write (Emulator4Constants.FORM_TYPE);

        writeChunkHeader (out, Emulator4Constants.TOC_TAG, toc.length);
        out.write (toc);
        writeChunkHeader (out, Emulator4Constants.E4MA_TAG, multimap.length);
        out.write (multimap);
        for (final byte [] presetBody: presetBodies)
        {
            writeChunkHeader (out, Emulator4Constants.PRESET_TAG, presetBody.length);
            out.write (presetBody);
        }
        for (int i = 0; i < sampleCount; i++)
        {
            final Sample sample = samples.get (i);
            writeChunkHeader (out, Emulator4Constants.SAMPLE_TAG, sampleBodySizes[i]);
            out.write (createSampleHeader (sample, i + 1));
            out.write (sample.pcm);
            if (sampleBodySizes[i] % 2 == 1)
                out.write (0);
        }
        writeChunkHeader (out, Emulator4Constants.EMST_TAG, masterSetup.length);
        out.write (masterSetup);
    }


    /**
     * Fill one 32 byte entry of the table of contents.
     *
     * @param toc The table of contents
     * @param entryIndex The index of the entry
     * @param tag The chunk tag
     * @param dataSize The size of the chunk data
     * @param fileOffset The absolute offset of the chunk tag in the file
     * @param index The index of the chunk: 0 for the multimap, the 0-based preset index or the
     *            1-based sample index
     * @param name The name of the chunk
     */
    private static void createTocEntry (final byte [] toc, final int entryIndex, final byte [] tag, final int dataSize, final int fileOffset, final int index, final String name)
    {
        final int offset = entryIndex * Emulator4Constants.TOC_ENTRY_SIZE;
        System.arraycopy (tag, 0, toc, offset, 4);
        Emulator4Constants.putU32BE (toc, offset + 4, dataSize);
        Emulator4Constants.putU32BE (toc, offset + 8, fileOffset);
        Emulator4Constants.putU16BE (toc, offset + 12, index);
        Emulator4Constants.encodeName (toc, offset + 14, name);
        // The bytes at [30] (null) and [31] (MIDI program, 0 = any) stay 0
    }


    /**
     * Write an IFF chunk header (tag and big-endian size).
     *
     * @param out The output stream
     * @param tag The chunk tag
     * @param size The size of the chunk data
     * @throws IOException Could not write
     */
    private static void writeChunkHeader (final OutputStream out, final byte [] tag, final int size) throws IOException
    {
        out.write (tag);
        writeU32BE (out, size);
    }


    /**
     * Write a big-endian 32 bit value.
     *
     * @param out The output stream
     * @param value The value
     * @throws IOException Could not write
     */
    private static void writeU32BE (final OutputStream out, final long value) throws IOException
    {
        out.write ((int) (value >> 24 & 0xFF));
        out.write ((int) (value >> 16 & 0xFF));
        out.write ((int) (value >> 8 & 0xFF));
        out.write ((int) (value & 0xFF));
    }


    private static String createUniqueSampleName (final String zoneName, final Set<String> usedSampleNames, final int maxLength)
    {
        String name = zoneName.trim ();
        if (name.length () > maxLength)
            name = name.substring (0, maxLength);
        int counter = 1;
        while (!usedSampleNames.add (name))
        {
            counter++;
            final String suffix = Integer.toString (counter);
            final String base = name.substring (0, Math.min (name.length (), maxLength - suffix.length ()));
            name = base + suffix;
        }
        return name;
    }
}
