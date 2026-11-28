// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.directwave;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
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
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.DataChunk;
import de.mossgrabers.convertwithmoss.file.wav.FormatChunk;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Creator for DirectWave programs. By default a program is written as a monolithic DWP file, which
 * carries all of its samples as FLAC compressed audio and is therefore self-contained.
 * Alternatively, the samples are written as WAV files into a folder named like the program next to
 * the DWP file, which is the layout DirectWave uses when the 'Monolithic file' option is disabled.
 * The file is created from the block structure of a real monolithic DirectWave export, see
 * DIRECTWAVE_DWP_FORMAT.md in the design documentation.
 *
 * A performance is written as a DWB bank. Each instrument becomes the program in the slot of its
 * MIDI channel (slot = channel, as DirectWave assigns them) and the channel plays it with the
 * volume and panning of the instrument. A bank can only play one program per channel, therefore an
 * instrument which has no channel (Omni) or whose channel is already used is moved to the next free
 * channel; instruments for which no channel is left are dropped. Mute, solo and the pitch-bend
 * range (of the first zone) are set on the channel. The samples of a bank are always embedded.
 *
 * @author Jürgen Moßgraber
 */
public class DirectWaveCreator extends AbstractCreator<DirectWaveCreatorUI>
{
    /** FLAC supports at maximum a resolution of 24 bit. */
    private static final DestinationAudioFormat    EMBEDDED_AUDIO_FORMAT = new DestinationAudioFormat (new int []
    {
        8,
        16,
        24
    }, -1, false);

    private static final Map<LfoWaveform, Integer> LFO_WAVEFORMS         = new EnumMap<> (LfoWaveform.class);
    static
    {
        LFO_WAVEFORMS.put (LfoWaveform.SINE, Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_SINE));
        LFO_WAVEFORMS.put (LfoWaveform.TRIANGLE, Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_TRIANGLE));
        LFO_WAVEFORMS.put (LfoWaveform.SQUARE, Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_SQUARE));
        LFO_WAVEFORMS.put (LfoWaveform.SAWTOOTH_UP, Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_SAW));
        LFO_WAVEFORMS.put (LfoWaveform.SAWTOOTH_DOWN, Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_INV_SAW));
        LFO_WAVEFORMS.put (LfoWaveform.RANDOM, Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_RANDOM));
    }

    private static final Map<FilterType, Integer> FILTER_TYPES = new EnumMap<> (FilterType.class);
    static
    {
        FILTER_TYPES.put (FilterType.LOW_PASS, Integer.valueOf (DirectWaveTag.FILTER_TYPE_LOW_PASS));
        FILTER_TYPES.put (FilterType.HIGH_PASS, Integer.valueOf (DirectWaveTag.FILTER_TYPE_HIGH_PASS));
        FILTER_TYPES.put (FilterType.BAND_PASS, Integer.valueOf (DirectWaveTag.FILTER_TYPE_BAND_PASS));
        FILTER_TYPES.put (FilterType.BAND_REJECTION, Integer.valueOf (DirectWaveTag.FILTER_TYPE_NOTCH));
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public DirectWaveCreator (final INotifier notifier)
    {
        super ("FL Studio DirectWave", "DirectWave", notifier, new DirectWaveCreatorUI ());
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final File multiFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (multisampleSource.getName ()), "dwp");
        this.notifier.log ("IDS_NOTIFY_STORING", multiFile.getAbsolutePath ());

        this.filterRoundRobinZones (multisampleSource);
        final String name = FileUtils.getNameWithoutType (multiFile);
        renameZonesToConvention (name, multisampleSource);

        // DirectWave resolves the sample path of a zone from its last two components - the folder
        // and the file name - next to the DWP file; the drive and the other folders are ignored.
        // The samples are therefore written into a folder named like the program.
        final boolean isMonolithic = this.settingsConfiguration.isMonolithic ();
        if (!isMonolithic)
        {
            final File sampleFolder = new File (destinationFolder, name);
            safeCreateDirectory (sampleFolder);
            this.writeSamples (sampleFolder, multisampleSource);
        }

        Files.write (multiFile.toPath (), createDwpContent (name, "D:\\" + name + ".dwp", multisampleSource, isMonolithic));

        this.progress.notifyDone ();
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
        final List<IInstrumentSource> instruments = performanceSource.getInstruments ();
        if (instruments.isEmpty ())
            return;

        final File bankFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (performanceSource.getName ()), "dwb");
        this.notifier.log ("IDS_NOTIFY_STORING", bankFile.getAbsolutePath ());

        final IInstrumentSource [] channelInstruments = this.assignChannels (instruments);

        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        out.write (DirectWaveTag.TEMPLATE_BANK_HEADER);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_BANK_SETTINGS, DirectWaveTag.TEMPLATE_BANK_SETTINGS);

        for (int channel = 0; channel < DirectWaveTag.NUMBER_OF_CHANNELS; channel++)
        {
            final byte [] channelBlock = DirectWaveTag.TEMPLATE_BANK_CHANNEL.clone ();
            DirectWaveChunk.writeIntLE (channelBlock, 0, channel);
            DirectWaveChunk.writeIntLE (channelBlock, DirectWaveTag.CHANNEL_PROGRAM_OFFSET, channel);
            final IInstrumentSource instrumentSource = channelInstruments[channel];
            if (instrumentSource != null)
            {
                channelBlock[DirectWaveTag.CHANNEL_MUTE_OFFSET] = (byte) (instrumentSource.isMute () ? 1 : 0);
                channelBlock[DirectWaveTag.CHANNEL_SOLO_OFFSET] = (byte) (instrumentSource.isSolo () ? 1 : 0);
                DirectWaveChunk.writeFloatLE (channelBlock, DirectWaveTag.CHANNEL_VOLUME_OFFSET, (float) dbToVolume (instrumentSource.getGain ()));
                DirectWaveChunk.writeFloatLE (channelBlock, DirectWaveTag.CHANNEL_PANNING_OFFSET, (float) Math.clamp (0.5 + instrumentSource.getPanning () / 2.0, 0.0, 1.0));
                DirectWaveChunk.writeIntLE (channelBlock, DirectWaveTag.CHANNEL_PB_RANGE_OFFSET, getPitchBendRange (instrumentSource.getMultisampleSource ()));
            }
            DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_BANK_CHANNEL, channelBlock);
        }

        for (int slot = 0; slot < DirectWaveBank.NUMBER_OF_PROGRAMS; slot++)
        {
            final byte [] dwpContent;
            final IInstrumentSource instrumentSource = slot < DirectWaveTag.NUMBER_OF_CHANNELS ? channelInstruments[slot] : null;
            if (instrumentSource == null)
                dwpContent = createDwpContent (DirectWaveTag.EMPTY_PROGRAM_NAME, "", null, true);
            else
            {
                final IMultisampleSource multisampleSource = instrumentSource.getMultisampleSource ();
                this.filterRoundRobinZones (multisampleSource);
                final String name = SafeFileNames.create (multisampleSource.getName ());
                renameZonesToConvention (name, multisampleSource);
                dwpContent = createDwpContent (name, "D:\\" + name + ".dwp", multisampleSource, true);
            }

            // The program block carries the content of the DWP file after its first 48 bytes
            final byte [] payload = new byte [dwpContent.length - DirectWaveTag.PREAMBLE_SIZE_DELTA];
            System.arraycopy (dwpContent, DirectWaveTag.PREAMBLE_SIZE_DELTA, payload, 0, payload.length);
            DirectWaveChunk.writeIntLE (payload, DirectWaveTag.PROGRAM_SLOT_OFFSET, slot);
            DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_PROGRAM, payload);
        }

        Files.write (bankFile.toPath (), out.toByteArray ());

        this.progress.notifyDone ();
    }


    /**
     * Assign the instruments to the MIDI channels of the bank.
     *
     * @param instruments The instruments of the performance
     * @return The instrument for each of the 16 channels, null if the channel is not used
     */
    private IInstrumentSource [] assignChannels (final List<IInstrumentSource> instruments)
    {
        final IInstrumentSource [] channelInstruments = new IInstrumentSource [DirectWaveTag.NUMBER_OF_CHANNELS];
        final List<IInstrumentSource> unassigned = new ArrayList<> ();
        for (final IInstrumentSource instrumentSource: instruments)
        {
            final int midiChannel = instrumentSource.getMidiChannel ();
            if (midiChannel >= 0 && midiChannel < DirectWaveTag.NUMBER_OF_CHANNELS && channelInstruments[midiChannel] == null)
                channelInstruments[midiChannel] = instrumentSource;
            else
                unassigned.add (instrumentSource);
        }

        int channel = 0;
        for (final IInstrumentSource instrumentSource: unassigned)
        {
            while (channel < DirectWaveTag.NUMBER_OF_CHANNELS && channelInstruments[channel] != null)
                channel++;
            final String name = instrumentSource.getMultisampleSource ().getName ();
            if (channel >= DirectWaveTag.NUMBER_OF_CHANNELS)
            {
                this.notifier.logError ("IDS_DWB_INSTRUMENT_DROPPED", name);
                continue;
            }
            channelInstruments[channel] = instrumentSource;
            final int midiChannel = instrumentSource.getMidiChannel ();
            if (midiChannel >= 0 && midiChannel < DirectWaveTag.NUMBER_OF_CHANNELS)
                this.notifier.log ("IDS_DWB_INSTRUMENT_MOVED", name, Integer.toString (midiChannel + 1), Integer.toString (channel + 1));
        }
        return channelInstruments;
    }


    /**
     * Get the pitch-bend range for the channel which plays a multi-sample. A program has no
     * pitch-bend range of its own, it is a setting of the channel, therefore the range of the first
     * zone is used.
     *
     * @param multisampleSource The multi-sample source
     * @return The pitch-bend range in cents
     */
    private static int getPitchBendRange (final IMultisampleSource multisampleSource)
    {
        // Non-empty groups contain at least one zone
        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (false);
        if (groups.isEmpty ())
            return DirectWaveTag.DEFAULT_PB_RANGE;
        final ISampleZone firstZone = groups.get (0).getSampleZones ().get (0);
        return Math.clamp (firstZone.getBendUp (), -DirectWaveTag.CHANNEL_PB_RANGE_MAX, DirectWaveTag.CHANNEL_PB_RANGE_MAX);
    }


    /**
     * Convert a gain to the volume of a bank channel, the inverse of the conversion of the
     * detector: the default channel volume of 100/127 is 0dB and the curve of the General MIDI
     * recommendation (40 * log10) is applied.
     *
     * @param gain The gain in dB
     * @return The volume in the range of [0..1]
     */
    private static double dbToVolume (final double gain)
    {
        return Math.clamp (DirectWaveTag.CHANNEL_DEFAULT_VOLUME * Math.pow (10, gain / 40.0), 0.0, 1.0);
    }


    /**
     * Create the content of the DWP file.
     *
     * @param name The name of the instrument
     * @param instrumentPath The path to store in the program
     * @param multisampleSource The multi-sample source, null to create an empty program
     * @param isMonolithic True to embed the samples into the DWP file
     * @return The bytes of the DWP file
     * @throws IOException Could not create the content
     */
    private static byte [] createDwpContent (final String name, final String instrumentPath, final IMultisampleSource multisampleSource, final boolean isMonolithic) throws IOException
    {
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();

        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_INSTRUMENT_NAME, name);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_INSTRUMENT_PATH, instrumentPath);
        DirectWaveChunk.writeZeroedChunk (out, DirectWaveTag.TAG_SHADOW_NAME, DirectWaveTag.SHADOW_NAME_LENGTH);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_SHADOW_PATH, DirectWaveTag.TEMPLATE_PROGRAM_1);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_METADATA_1, DirectWaveTag.TEMPLATE_PROGRAM_2);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_METADATA_2, DirectWaveTag.TEMPLATE_PROGRAM_3);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_METADATA_3, DirectWaveTag.TEMPLATE_PROGRAM_4);
        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_METADATA_3, DirectWaveTag.TEMPLATE_PROGRAM_4);
        for (int i = 0; i < 4; i++)
            DirectWaveChunk.writeZeroedChunk (out, DirectWaveTag.TAG_METADATA_4, 4);

        for (int i = 0; i < DirectWaveTag.NUM_PARAMETER_SLOTS; i++)
        {
            final byte [] slot = new byte [13];
            DirectWaveChunk.writeIntLE (slot, 0, i);
            DirectWaveChunk.writeFloatLE (slot, 5, 1.0f);
            DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_PARAMETER_SLOT, slot);
        }

        int sampleCount = 0;
        if (multisampleSource != null)
            for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
                for (final ISampleZone zone: group.getSampleZones ())
                {
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_SAMPLE_CONTAINER, createSampleContainer (name, zone, isMonolithic));
                    sampleCount++;
                }

        DirectWaveChunk.writeZeroedChunk (out, DirectWaveTag.TAG_TERMINATOR, 0);

        // Assemble the file and patch the size and sample count fields in the preamble
        final byte [] blockStream = out.toByteArray ();
        final byte [] content = new byte [DirectWaveTag.TEMPLATE_PREAMBLE.length + blockStream.length];
        System.arraycopy (DirectWaveTag.TEMPLATE_PREAMBLE, 0, content, 0, DirectWaveTag.TEMPLATE_PREAMBLE.length);
        System.arraycopy (blockStream, 0, content, DirectWaveTag.TEMPLATE_PREAMBLE.length, blockStream.length);
        DirectWaveChunk.writeIntLE (content, DirectWaveTag.PREAMBLE_SIZE_OFFSET, content.length - DirectWaveTag.PREAMBLE_SIZE_DELTA);
        DirectWaveChunk.writeIntLE (content, DirectWaveTag.PREAMBLE_COUNT_OFFSET, sampleCount);
        return content;
    }


    /**
     * Create the content of one sample container block. All blocks are copied from the container
     * template of a factory program; only the zone mapping, the name, the path and the audio format
     * (frame count, channels, sample rate and loop) are filled from the zone.
     *
     * @param instrumentName The name of the instrument
     * @param zone The sample zone
     * @param isMonolithic True to embed the sample into the container
     * @return The bytes of the container
     * @throws IOException Could not create the content
     */
    private static byte [] createSampleContainer (final String instrumentName, final ISampleZone zone, final boolean isMonolithic) throws IOException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
            throw new IOException ("Empty sample data in zone: " + zone.getName ());
        final IAudioMetadata audioMetadata = sampleData.get ().getAudioMetadata ();
        final String sampleName = SafeFileNames.create (zone.getName ());
        // Round the length of embedded audio up to a full audio block, see EMBEDDED_AUDIO_BLOCK;
        // WAV files are played with their actual length
        final int blockSize = DirectWaveTag.EMBEDDED_AUDIO_BLOCK;
        final int numberOfSamples = audioMetadata.getNumberOfSamples ();
        final int frames = isMonolithic ? (numberOfSamples + blockSize - 1) / blockSize * blockSize : numberOfSamples;

        final Optional<List<DirectWaveChunk>> chunksOpt = DirectWaveChunk.parseAll (DirectWaveTag.TEMPLATE_CONTAINER, 0);
        if (chunksOpt.isEmpty ())
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_ERR_BAD_METADATA_FILE", "DirectWaveTag.TEMPLATE_CONTAINER"));

        // The unused slots of the modulation matrix of the template, the used ones are program
        // defaults
        final List<Integer> freeSlots = new ArrayList<> ();
        int slotIndex = 0;
        for (final DirectWaveChunk chunk: chunksOpt.get ())
            if (chunk.getTag () == DirectWaveTag.TAG_MODULATION)
            {
                if (DirectWaveChunk.readIntLE (chunk.getPayload (), DirectWaveTag.MODULATION_SOURCE) == 0)
                    freeSlots.add (Integer.valueOf (slotIndex));
                slotIndex++;
            }

        // Zone LFO 1 modulates the pitch, Zone LFO 2 the volume; both are routed in the modulation
        // matrix, which is why an LFO block is only written together with its matrix slot. The
        // filter cutoff uses one of them, see getLfoIndex
        final ILfo [] lfoSources = new ILfo [2];
        final Map<Integer, byte []> modulations = new HashMap<> ();
        final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
        if (isModulating (pitchModulator))
        {
            lfoSources[0] = pitchModulator.getSource ();
            // The depth of the model is relative to MAX_ENVELOPE_DEPTH cent, DirectWave reaches
            // PITCH_MODULATION_RANGE cent at its full strength
            final double factor = IEnvelope.MAX_ENVELOPE_DEPTH / DirectWaveTag.PITCH_MODULATION_RANGE;
            addModulation (modulations, freeSlots, DirectWaveTag.MODULATION_SOURCE_LFO1, DirectWaveTag.MODULATION_TARGET_PITCH, pitchModulator.getDepth () * factor, getFullDepth (pitchModulator) * factor);
        }
        final ILfoModulator volumeModulator = zone.getAmplitudeLfoModulator ();
        if (isModulating (volumeModulator))
        {
            lfoSources[1] = volumeModulator.getSource ();
            addModulation (modulations, freeSlots, DirectWaveTag.MODULATION_SOURCE_LFO2, DirectWaveTag.MODULATION_TARGET_GAIN, volumeStrength (volumeModulator.getDepth ()), volumeStrength (getFullDepth (volumeModulator)));
        }
        final Optional<IFilter> filterOpt = zone.getFilter ();
        if (filterOpt.isPresent () && FILTER_TYPES.containsKey (filterOpt.get ().getType ()))
        {
            final ILfoModulator cutoffModulator = filterOpt.get ().getCutoffLfoModulator ();
            if (isModulating (cutoffModulator))
            {
                final int index = getLfoIndex (lfoSources, cutoffModulator.getSource ());
                if (index >= 0)
                {
                    lfoSources[index] = cutoffModulator.getSource ();
                    // The depth of the model is relative to MAX_ENVELOPE_DEPTH cent, DirectWave
                    // reaches CUTOFF_MODULATION_RANGE cent at its full strength
                    final double factor = IEnvelope.MAX_ENVELOPE_DEPTH / DirectWaveTag.CUTOFF_MODULATION_RANGE;
                    addModulation (modulations, freeSlots, index == 0 ? DirectWaveTag.MODULATION_SOURCE_LFO1 : DirectWaveTag.MODULATION_SOURCE_LFO2, DirectWaveTag.MODULATION_TARGET_FL1, cutoffModulator.getDepth () * factor, getFullDepth (cutoffModulator) * factor);
                }
            }
        }

        // The pitch envelope is Zone Env 1, routed to the pitch like the LFOs
        final IEnvelopeModulator pitchEnvelopeModulator = zone.getPitchEnvelopeModulator ();
        final double pitchEnvelopeStrength = Math.clamp (pitchEnvelopeModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH / DirectWaveTag.PITCH_MODULATION_RANGE, -1, 1);
        final boolean hasPitchEnvelope = Math.abs (pitchEnvelopeStrength) >= 0.0001 && pitchEnvelopeModulator.getSource () != null;
        if (hasPitchEnvelope)
            addModulation (modulations, freeSlots, DirectWaveTag.MODULATION_SOURCE_ENV1, DirectWaveTag.MODULATION_TARGET_PITCH, pitchEnvelopeStrength, pitchEnvelopeStrength);

        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        final AtomicBoolean isFirstFilter = new AtomicBoolean (true);
        final AtomicBoolean isFirstZoneEnvelope = new AtomicBoolean (true);
        final int [] lfoIndex = new int [1];
        final int [] modulationIndex = new int [1];
        for (final DirectWaveChunk chunk: chunksOpt.get ())
            switch (chunk.getTag ())
            {
                case DirectWaveTag.TAG_ZONE_MAPPING:
                    final byte [] mapping = chunk.getPayload ().clone ();
                    mapping[DirectWaveTag.MAPPING_ROOT_KEY] = (byte) getAdjustedRootKey (zone);
                    mapping[DirectWaveTag.MAPPING_LOW_KEY] = (byte) Math.clamp (limitToDefault (zone.getKeyLow (), 0), 0, 127);
                    mapping[DirectWaveTag.MAPPING_HIGH_KEY] = (byte) Math.clamp (limitToDefault (zone.getKeyHigh (), 127), 0, 127);
                    final int velocityLow = Math.clamp (limitToDefault (zone.getVelocityLow (), 1), 1, 127);
                    mapping[DirectWaveTag.MAPPING_LOW_VELOCITY] = (byte) (velocityLow <= 1 ? 0 : velocityLow);
                    mapping[DirectWaveTag.MAPPING_HIGH_VELOCITY] = (byte) Math.clamp (limitToDefault (zone.getVelocityHigh (), 127), 1, 127);
                    // The gain float is a linear amplitude; values above 0 dB are clamped since
                    // only values up to 1.0 were observed. This mutes the layers which E-mu
                    // presets park at -96 dB.
                    DirectWaveChunk.writeFloatLE (mapping, DirectWaveTag.MAPPING_GAIN, (float) Math.clamp (Math.pow (10, zone.getGain () / 20.0), 0, 1));
                    DirectWaveChunk.writeFloatLE (mapping, DirectWaveTag.MAPPING_PANNING, (float) Math.clamp (zone.getPanning () / 2.0 + 0.5, 0, 1));
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_ZONE_MAPPING, mapping);
                    break;

                case DirectWaveTag.TAG_SAMPLE_NAME:
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_SAMPLE_NAME, sampleName);
                    break;

                case DirectWaveTag.TAG_SAMPLE_PATH:
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_SAMPLE_PATH, "D:\\" + instrumentName + "\\" + sampleName + ".wav");
                    break;

                case DirectWaveTag.TAG_AUDIO_FORMAT:
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_AUDIO_FORMAT, createAudioFormat (chunk.getPayload (), zone, audioMetadata, frames, isMonolithic));
                    break;

                case DirectWaveTag.TAG_AMP_ENVELOPE:
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_AMP_ENVELOPE, createAmplitudeEnvelope (chunk.getPayload (), zone));
                    break;

                case DirectWaveTag.TAG_BLOCK_01F8:
                    // The semi-tones of the tuning are baked into the root key (see
                    // getAdjustedRootKey), the rest is written as the fine tuning in cents
                    final byte [] parameters = chunk.getPayload ().clone ();
                    final double tuning = zone.getTuning ();
                    parameters[DirectWaveTag.PARAMETERS_FINE_TUNE] = (byte) Math.clamp (Math.round ((tuning - Math.round (tuning)) * 100.0), -50, 50);
                    parameters[DirectWaveTag.PARAMETERS_KEY_TRACKING] = (byte) Math.clamp (Math.round (zone.getKeyTracking () * 100.0), 0, 100);
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_BLOCK_01F8, parameters);
                    break;

                case DirectWaveTag.TAG_FILTER:
                    // Only the first of the two filter blocks is filled
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_FILTER, isFirstFilter.getAndSet (false) ? createFilter (chunk.getPayload (), zone) : chunk.getPayload ());
                    break;

                case DirectWaveTag.TAG_ZONE_ENVELOPE:
                    // Only the first of the two zone envelopes is filled
                    final boolean isFirstEnvelope = isFirstZoneEnvelope.getAndSet (false);
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_ZONE_ENVELOPE, hasPitchEnvelope && isFirstEnvelope ? createZoneEnvelope (chunk.getPayload (), pitchEnvelopeModulator.getSource ()) : chunk.getPayload ());
                    break;

                case DirectWaveTag.TAG_LFO:
                    final ILfo lfo = lfoIndex[0] < lfoSources.length ? lfoSources[lfoIndex[0]] : null;
                    lfoIndex[0]++;
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_LFO, lfo == null ? chunk.getPayload () : createLfo (chunk.getPayload (), lfo));
                    break;

                case DirectWaveTag.TAG_MODULATION:
                    final byte [] slot = modulations.get (Integer.valueOf (modulationIndex[0]));
                    modulationIndex[0]++;
                    DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_MODULATION, slot == null ? chunk.getPayload () : slot);
                    break;

                case DirectWaveTag.TAG_SAMPLE_TERMINATOR:
                    // The embedded audio is the last block of the container
                    if (isMonolithic)
                        DirectWaveChunk.writeChunk (out, DirectWaveTag.TAG_EMBEDDED_AUDIO, createEmbeddedAudio (sampleData.get (), frames));
                    DirectWaveChunk.writeChunk (out, chunk.getTag (), chunk.getPayload ());
                    break;

                default:
                    DirectWaveChunk.writeChunk (out, chunk.getTag (), chunk.getPayload ());
                    break;
            }
        return out.toByteArray ();
    }


    /**
     * Create the payload of the embedded audio block: the length of the audio data as a 32-bit
     * integer, 4 unused bytes and the audio as a FLAC stream.
     *
     * @param sampleData The sample data to embed
     * @param frames The number of frames of the sample, a multiple of the audio block size; the
     *            audio is padded with silence to that length and put between the guard frames
     * @return The payload
     * @throws IOException Could not compress the audio
     */
    private static byte [] createEmbeddedAudio (final ISampleData sampleData, final int frames) throws IOException
    {
        final byte [] flac = AudioFileUtils.compressToFLAC (addGuard (sampleData, frames));
        final byte [] payload = new byte [DirectWaveTag.EMBEDDED_AUDIO_OFFSET + flac.length];
        DirectWaveChunk.writeIntLE (payload, 0, flac.length);
        System.arraycopy (flac, 0, payload, DirectWaveTag.EMBEDDED_AUDIO_OFFSET, flac.length);
        return payload;
    }


    /**
     * Put the audio into the buffer layout of DirectWave: half of a guard block of silence, the
     * audio extended with silence to the given number of frames, and the other half of the guard
     * block, which is what the plug-in itself writes. DirectWave reads the embedded audio in blocks
     * - a sample which does not fill its last block crashes the plug-in when the program is loaded
     * - and plays the sample and addresses its loop points behind the leading guard, see the design
     * document.
     *
     * @param sampleData The sample data to extend
     * @param frames The number of frames of the sample without the guard
     * @return The extended sample data
     * @throws IOException Could not read the sample data
     */
    private static ISampleData addGuard (final ISampleData sampleData, final int frames) throws IOException
    {
        final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData, EMBEDDED_AUDIO_FORMAT);
        final FormatChunk formatChunk = waveFile.getFormatChunk ();
        final int frameSize = formatChunk.getNumberOfChannels () * (formatChunk.getSignificantBitsPerSample () / 8);
        final byte [] data = waveFile.getDataChunk ().getData ();
        final int guard = DirectWaveTag.EMBEDDED_AUDIO_BLOCK / 2 * frameSize;
        final byte [] padded = new byte [guard + frames * frameSize + guard];
        System.arraycopy (data, 0, padded, guard, Math.min (data.length, frames * frameSize));
        return new WavFileSampleData (new WaveFile (formatChunk, new DataChunk (formatChunk, padded)));
    }


    /**
     * Fill the amplitude envelope block with the envelope of the zone. The four floats are the
     * attack, decay, sustain and release knob positions; the time knobs are mapped with the
     * provisional cubic law described in the design document. Fields which are not set in the
     * source keep the template default.
     *
     * @param template The template payload of the amplitude envelope block
     * @param zone The sample zone
     * @return The filled block payload
     */
    private static byte [] createAmplitudeEnvelope (final byte [] template, final ISampleZone zone)
    {
        final byte [] payload = template.clone ();
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        writeEnvelopeTime (payload, 0, envelope.getAttackTime ());
        writeEnvelopeTime (payload, 4, envelope.getDecayTime ());
        if (envelope.getSustainLevel () >= 0)
            DirectWaveChunk.writeFloatLE (payload, 8, (float) Math.clamp (envelope.getSustainLevel (), 0, 1));
        writeEnvelopeTime (payload, 12, envelope.getReleaseTime ());
        return payload;
    }


    /**
     * Fill a zone envelope block with an envelope. The four floats are the attack, decay, sustain
     * and release knob positions like for the amplitude envelope, but the output of a zone envelope
     * is the square of its level, therefore the sustain knob is the square root of the sustain
     * level. An envelope without a sustain level holds its full level.
     *
     * @param template The template payload of the zone envelope block
     * @param envelope The envelope
     * @return The filled block payload
     */
    private static byte [] createZoneEnvelope (final byte [] template, final IEnvelope envelope)
    {
        final byte [] payload = template.clone ();
        writeEnvelopeTime (payload, 0, Math.max (0, envelope.getAttackTime ()));
        writeEnvelopeTime (payload, 4, Math.max (0, envelope.getDecayTime ()));
        final double sustain = envelope.getSustainLevel () < 0 ? 1 : Math.clamp (envelope.getSustainLevel (), 0, 1);
        DirectWaveChunk.writeFloatLE (payload, 8, (float) Math.sqrt (sustain));
        writeEnvelopeTime (payload, 12, Math.max (0, envelope.getReleaseTime ()));
        return payload;
    }


    private static void writeEnvelopeTime (final byte [] payload, final int offset, final double time)
    {
        if (time >= 0)
            DirectWaveChunk.writeFloatLE (payload, offset, (float) Math.clamp (Math.pow (time / DirectWaveTag.ENVELOPE_MAX_TIME, 1.0 / DirectWaveTag.ENVELOPE_TIME_EXPONENT), 0, 1));
    }


    /**
     * Fill the filter block from the filter of the zone. The type is a 32-bit integer, the cutoff
     * and the resonance are knob positions.
     *
     * @param template The template payload of the filter block
     * @param zone The sample zone
     * @return The filled block payload
     */
    private static byte [] createFilter (final byte [] template, final ISampleZone zone)
    {
        final Optional<IFilter> filterOpt = zone.getFilter ();
        if (filterOpt.isEmpty ())
            return template;
        final IFilter filter = filterOpt.get ();
        final Integer type = FILTER_TYPES.get (filter.getType ());
        if (type == null)
            return template;

        final byte [] payload = template.clone ();
        DirectWaveChunk.writeIntLE (payload, DirectWaveTag.FILTER_TYPE, type.intValue ());
        DirectWaveChunk.writeFloatLE (payload, DirectWaveTag.FILTER_CUTOFF, frequencyToKnob (filter.getCutoff ()));
        DirectWaveChunk.writeFloatLE (payload, DirectWaveTag.FILTER_RESONANCE, (float) Math.clamp (filter.getResonance () / IFilter.MAX_RESONANCE, 0, 1));
        return payload;
    }


    /**
     * Convert a frequency into a cutoff knob position, see
     * {@link DirectWaveTag#FILTER_MIN_FREQUENCY}.
     *
     * @param frequency The frequency in Hertz
     * @return The knob position (0-1)
     */
    private static float frequencyToKnob (final double frequency)
    {
        final double range = IFilter.MAX_FREQUENCY / DirectWaveTag.FILTER_MIN_FREQUENCY;
        final double position = Math.log (Math.max (DirectWaveTag.FILTER_MIN_FREQUENCY, frequency) / DirectWaveTag.FILTER_MIN_FREQUENCY) / Math.log (range);
        return (float) Math.clamp (position, 0, 1);
    }


    /**
     * Check if a modulator has a depth (or a modulation wheel depth) and a source which is set.
     *
     * @param modulator The modulator to check
     * @return True if it modulates
     */
    private static boolean isModulating (final ILfoModulator modulator)
    {
        return modulator != null && (Math.abs (modulator.getDepth ()) > 0.0001 || Math.abs (modulator.getDepthModWheelModulator ().getDepth ()) > 0.0001) && modulator.getSource () != null && modulator.getSource ().isSet ();
    }


    /**
     * Get the depth of a modulator with the modulation wheel fully up.
     *
     * @param modulator The modulator
     * @return The depth in the range of [-1..1]
     */
    private static double getFullDepth (final ILfoModulator modulator)
    {
        final double depth = modulator.getDepth ();
        final double modWheelDepth = modulator.getDepthModWheelModulator ().getDepth ();
        final double sign = Math.signum (depth == 0 ? modWheelDepth : depth);
        return Math.clamp (sign * (Math.abs (depth) + Math.abs (modWheelDepth)), -1, 1);
    }


    /**
     * Get the zone LFO which the filter cutoff modulation can use. DirectWave has only two zone
     * LFOs which only store the waveform and the rate. The cutoff shares an LFO which is already
     * used with the same waveform and rate, otherwise it takes a free one.
     *
     * @param lfoSources The LFOs used for the pitch and the volume, null if unused
     * @param lfo The LFO of the cutoff modulation
     * @return The index of the LFO to use (0 or 1), -1 if both are used with different settings
     */
    private static int getLfoIndex (final ILfo [] lfoSources, final ILfo lfo)
    {
        for (int i = 0; i < lfoSources.length; i++)
            if (lfoSources[i] != null && lfoSources[i].getWaveform () == lfo.getWaveform () && Math.abs (lfoSources[i].getRate () - lfo.getRate ()) < 0.001)
                return i;
        for (int i = 0; i < lfoSources.length; i++)
            if (lfoSources[i] == null)
                return i;
        return -1;
    }


    /**
     * Put the slot which routes an LFO to its target into the next free slot of the modulation
     * matrix. If the modulation wheel changes the strength, a second slot routes the wheel to the
     * amount of the first one. With the wheel fully up the strength of the wheel slot times
     * {@link DirectWaveTag#MODULATION_AMOUNT_RANGE} is added to the amount of the first slot.
     *
     * @param modulations Where to put the slots by their index
     * @param freeSlots The indices of the free slots of the template, used ones are removed
     * @param source The modulation source, one of the zone LFOs
     * @param target The modulation target
     * @param strength The modulation strength without the wheel in the range of [-1..1]
     * @param fullStrength The modulation strength with the wheel fully up in the range of [-1..1]
     */
    private static void addModulation (final Map<Integer, byte []> modulations, final List<Integer> freeSlots, final int source, final int target, final double strength, final double fullStrength)
    {
        if (freeSlots.isEmpty ())
            return;
        final Integer slot = freeSlots.remove (0);
        modulations.put (slot, createModulation (source, target, toModulationAmount (strength)));

        final double amountDifference = toModulationAmount (fullStrength) - toModulationAmount (strength);
        if (Math.abs (amountDifference) < 0.0001 || freeSlots.isEmpty ())
            return;
        final double wheelAmount = toModulationAmount (amountDifference / DirectWaveTag.MODULATION_AMOUNT_RANGE);
        modulations.put (freeSlots.remove (0), createModulation (DirectWaveTag.MODULATION_SOURCE_WHEEL, DirectWaveTag.MODULATION_TARGET_SLOT + slot.intValue (), wheelAmount));
    }


    /**
     * Fill the LFO block with the waveform and the rate of the given LFO. The rate knob follows
     * <code>Hertz = 20 * position^2</code>, see the design document.
     *
     * @param template The template payload of the LFO block
     * @param lfo The LFO
     * @return The filled block payload
     */
    private static byte [] createLfo (final byte [] template, final ILfo lfo)
    {
        final byte [] payload = template.clone ();
        final Integer waveform = LFO_WAVEFORMS.get (lfo.getWaveform ());
        DirectWaveChunk.writeIntLE (payload, DirectWaveTag.LFO_WAVEFORM, waveform == null ? DirectWaveTag.LFO_WAVEFORM_SINE : waveform.intValue ());
        final double rate = lfo.getRate ();
        if (rate >= 0)
            DirectWaveChunk.writeFloatLE (payload, DirectWaveTag.LFO_RATE, (float) Math.clamp (Math.sqrt (rate / DirectWaveTag.LFO_MAX_RATE), 0, 1));
        return payload;
    }


    /**
     * Create the payload of one modulation matrix slot.
     *
     * @param source The modulation source
     * @param target The modulation target
     * @param amount The modulation amount in the range of [0..1]
     * @return The payload
     */
    private static byte [] createModulation (final int source, final int target, final double amount)
    {
        final byte [] payload = new byte [8];
        DirectWaveChunk.writeShortLE (payload, DirectWaveTag.MODULATION_SOURCE, source);
        DirectWaveChunk.writeShortLE (payload, DirectWaveTag.MODULATION_TARGET, target);
        DirectWaveChunk.writeFloatLE (payload, DirectWaveTag.MODULATION_AMOUNT, (float) Math.clamp (amount, 0, 1));
        return payload;
    }


    /**
     * Convert a modulation strength into the amount of a modulation matrix slot. The amount is
     * bipolar around {@link DirectWaveTag#MODULATION_NEUTRAL} and the strength is the cube of the
     * distance from it, see the design document.
     *
     * @param strength The modulation strength in the range of [-1..1]
     * @return The amount in the range of [0..1]
     */
    private static double toModulationAmount (final double strength)
    {
        final double clamped = Math.clamp (strength, -1, 1);
        final double distance = Math.cbrt (Math.abs (clamped)) / 2.0;
        return DirectWaveTag.MODULATION_NEUTRAL + Math.signum (clamped) * distance;
    }


    /**
     * Convert a volume modulation depth of the model into the modulation strength of DirectWave,
     * which modulates the linear gain: a strength of 1 lets the gain reach zero.
     *
     * @param depth The depth in the range of [-1..1], 1 is {@link ILfoModulator#MAX_VOLUME_DEPTH}
     * @return The strength in the range of [-1..1]
     */
    private static double volumeStrength (final double depth)
    {
        final double decibels = Math.abs (depth) * ILfoModulator.MAX_VOLUME_DEPTH;
        return Math.signum (depth) * (1.0 - Math.pow (10, -decibels / 20.0));
    }


    /**
     * Fill the audio format block with the frame count, channels, sample rate and the loop of the
     * zone.
     *
     * @param template The template payload of the audio format block
     * @param zone The sample zone
     * @param audioMetadata The metadata of the audio of the zone
     * @param frames The number of frames of the audio, rounded up to a full audio block if the
     *            audio is embedded
     * @param isMonolithic True if the audio is embedded into the DWP file
     * @return The filled block payload
     */
    private static byte [] createAudioFormat (final byte [] template, final ISampleZone zone, final IAudioMetadata audioMetadata, final int frames, final boolean isMonolithic)
    {
        final byte [] audioFormat = template.clone ();
        DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_FRAME_COUNT, frames);
        DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_CHANNELS, audioMetadata.getChannels ());
        // The field at offset 12 is not bytes-per-frame in the factory files but a power of two
        // which loosely follows the frame count (a waveform cache stride?); values below 4 were
        // never observed, therefore stay inside the observed value population
        final int blocks = (frames + 8191) / 8192;
        int stride = Integer.highestOneBit (blocks);
        if (stride < blocks)
            stride <<= 1;
        DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_BYTES_PER_FRAME, Math.max (4, stride));
        DirectWaveChunk.writeFloatLE (audioFormat, DirectWaveTag.FORMAT_SAMPLE_RATE, audioMetadata.getSampleRate ());
        // The WAV files are written with the resolution of the source (16 bit in the factory
        // programs, 32 bit for programs sampled as float); the embedded audio keeps the value of
        // the template, which DirectWave accepts for any resolution of the FLAC stream
        if (!isMonolithic)
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_RESOLUTION, audioMetadata.getBitResolution ());

        final List<ISampleLoop> loops = zone.getLoops ();
        if (loops.isEmpty ())
        {
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_MODE, zone.isOneShot () ? DirectWaveTag.LOOP_MODE_ONE_SHOT : DirectWaveTag.LOOP_MODE_DISABLED);
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_START, 0);
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_END, 0);
        }
        else
        {
            final ISampleLoop loop = loops.get (0);
            final int loopMode;
            if (loop.getType () == LoopType.ALTERNATING)
                loopMode = DirectWaveTag.LOOP_MODE_BOUNCE;
            else
                loopMode = loop.isLoopUntilRelease () ? DirectWaveTag.LOOP_MODE_SUSTAINED : DirectWaveTag.LOOP_MODE_FORWARD;
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_MODE, loopMode);
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_START, Math.clamp (loop.getStart (), 0, frames));
            DirectWaveChunk.writeIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_END, Math.clamp (loop.getEnd (), 0, frames));
        }
        return audioFormat;
    }


    /**
     * Rename all zones to the naming convention which DirectWave uses itself when saving a program:
     * <i>InstrumentName_Note_Velocity</i>. This makes sure that the file names, the names in the
     * DWP file and the names which DirectWave expects are identical.
     *
     * @param name The name of the instrument
     * @param multisampleSource The multi-sample source
     */
    private static void renameZonesToConvention (final String name, final IMultisampleSource multisampleSource)
    {
        final Set<String> usedNames = new HashSet<> ();
        for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final String baseName = name + "_" + DirectWaveFileNameParser.formatNote (getAdjustedRootKey (zone)) + "_" + Math.clamp (limitToDefault (zone.getVelocityHigh (), 127), 1, 127);
                String zoneName = baseName;
                int counter = 2;
                while (!usedNames.add (zoneName))
                {
                    zoneName = baseName + "_" + counter;
                    counter++;
                }
                zone.setName (zoneName);
            }
    }


    /**
     * Get the root key of the zone with the semitones of the zone tuning applied. The semi-tones
     * are baked into the root key, which keeps the files inside the byte patterns of the known
     * factory programs; the cents rest is written as the fine tuning of the zone.
     *
     * @param zone The zone
     * @return The adjusted root key
     */
    private static int getAdjustedRootKey (final ISampleZone zone)
    {
        final int rootKey = limitToDefault (zone.getKeyRoot (), Math.clamp (limitToDefault (zone.getKeyLow (), 60), 0, 127));
        return Math.clamp (rootKey - Math.round (zone.getTuning ()), 0, 127);
    }


    /**
     * Remove all zones which belong to alternating play-back (round-robin or random) except those
     * of the first cycle. DirectWave supports trigger groups but their location in the DWP
     * structure is not known; keeping the zones would make them all play at the same time.
     *
     * @param multisampleSource The multi-sample source to filter
     */
    private void filterRoundRobinZones (final IMultisampleSource multisampleSource)
    {
        final List<IGroup> keptGroups = new ArrayList<> ();
        int dropped = 0;
        boolean firstCycleGroupSeen = false;
        for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
        {
            final DefaultGroup keptGroup = new DefaultGroup (group.getName ());
            boolean groupHasUnsequencedZones = false;
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (zone.getPlayLogic () == PlayLogic.ALWAYS)
                {
                    keptGroup.addSampleZone (zone);
                    continue;
                }

                // Alternating zones with a sequence position keep only the first cycle; without
                // one, each group is one cycle and only the first such group is kept
                final int sequencePosition = zone.getSequencePosition ();
                if (sequencePosition == 1 || sequencePosition < 1 && (!firstCycleGroupSeen || groupHasUnsequencedZones))
                {
                    keptGroup.addSampleZone (zone);
                    if (sequencePosition < 1)
                        groupHasUnsequencedZones = true;
                }
                else
                    dropped++;
            }
            if (groupHasUnsequencedZones)
                firstCycleGroupSeen = true;
            if (!keptGroup.getSampleZones ().isEmpty ())
                keptGroups.add (keptGroup);
        }

        if (dropped == 0)
            return;
        multisampleSource.setGroups (keptGroups);
        this.notifier.log ("IDS_DWP_DROPPED_ROUND_ROBIN", Integer.toString (dropped));
    }
}
