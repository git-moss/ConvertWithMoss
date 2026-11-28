// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.directwave;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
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
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.DataChunk;
import de.mossgrabers.convertwithmoss.file.wav.FormatChunk;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.directwave.DirectWaveFileNameParser.ParsedZone;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects recursively DirectWave program files in folders. Files must end with <i>.dwp</i> or
 * <i>.dwb</i>. Programs are read from their binary block structure. A bank (DWB) contains up to 128
 * programs in the same structure: when reading presets, every program of the bank which has samples
 * becomes a multi-sample; when reading performances, the bank becomes a performance with one
 * instrument per MIDI channel which plays a program. For files which do not follow that structure
 * the mapping is reconstructed from the names of the WAV files which DirectWave writes when
 * sampling a plugin (see DIRECTWAVE_DWP_FORMAT.md in the design documentation).
 *
 * @author Jürgen Moßgraber
 */
public class DirectWaveDetector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String []                 ENDINGS_PRESET       =
    {
        ".dwp",
        ".dwb"
    };

    private static final String []                 ENDINGS_PERFORMANCES =
    {
        ".dwb"
    };

    private static final Map<Integer, LfoWaveform> LFO_WAVEFORMS        = new HashMap<> ();
    static
    {
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_SINE), LfoWaveform.SINE);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_ABS_SINE), LfoWaveform.SINE);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_TRIANGLE), LfoWaveform.TRIANGLE);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_SQUARE), LfoWaveform.SQUARE);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_SAW), LfoWaveform.SAWTOOTH_UP);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_INV_SAW), LfoWaveform.SAWTOOTH_DOWN);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_RANDOM), LfoWaveform.RANDOM);
        LFO_WAVEFORMS.put (Integer.valueOf (DirectWaveTag.LFO_WAVEFORM_LP_RANDOM), LfoWaveform.RANDOM);
    }

    private static final Map<Integer, FilterType> FILTER_TYPES = new HashMap<> ();
    static
    {
        FILTER_TYPES.put (Integer.valueOf (DirectWaveTag.FILTER_TYPE_LOW_PASS), FilterType.LOW_PASS);
        FILTER_TYPES.put (Integer.valueOf (DirectWaveTag.FILTER_TYPE_HIGH_PASS), FilterType.HIGH_PASS);
        FILTER_TYPES.put (Integer.valueOf (DirectWaveTag.FILTER_TYPE_BAND_PASS), FilterType.BAND_PASS);
        FILTER_TYPES.put (Integer.valueOf (DirectWaveTag.FILTER_TYPE_NOTCH), FilterType.BAND_REJECTION);
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public DirectWaveDetector (final INotifier notifier)
    {
        super ("FL Studio DirectWave", "DirectWave", notifier, new MetadataSettingsUI ("DirectWave"), ENDINGS_PRESET);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    protected void configureFileEndings (final boolean detectPerformances)
    {
        this.fileEndings = detectPerformances ? ENDINGS_PERFORMANCES : ENDINGS_PRESET;
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final byte [] content = Files.readAllBytes (file.toPath ());
            if (hasMagic (content, DirectWaveTag.MAGIC))
            {
                final Optional<List<DirectWaveChunk>> chunks = parseBlockStream (content);
                if (chunks.isPresent ())
                    return this.parseChunks (file, chunks.get (), content[DirectWaveTag.PREAMBLE_VERSION_OFFSET] & 0xFF);
            }

            if (hasMagic (content, DirectWaveTag.BANK_MAGIC))
            {
                final Optional<DirectWaveBank> bank = DirectWaveBank.parse (content);
                if (bank.isPresent ())
                    return this.readBankPrograms (file, bank.get ());
            }

            // No parseable DWP structure: reconstruct the mapping from the names of the sample
            // files
            return this.parseFromFileNames (file);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /** {@inheritDoc} */
    @Override
    protected List<IPerformanceSource> readPerformanceFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final byte [] content = Files.readAllBytes (file.toPath ());
            final Optional<DirectWaveBank> bankOpt = hasMagic (content, DirectWaveTag.BANK_MAGIC) ? DirectWaveBank.parse (content) : Optional.empty ();
            if (bankOpt.isEmpty ())
            {
                this.notifier.logError ("IDS_DWB_NOT_A_BANK", file.getAbsolutePath ());
                return Collections.emptyList ();
            }

            final DirectWaveBank bank = bankOpt.get ();
            final List<String> programNames = createProgramNames (file, bank);
            this.notifier.log ("IDS_DWB_PROGRAMS", Integer.toString (countPrograms (programNames)));

            final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
            performanceSource.setName (FileUtils.getNameWithoutType (file));

            for (final DirectWaveBank.Channel channel: bank.getChannels ())
            {
                if (this.waitForDelivery ())
                    break;

                final int slot = channel.program ();
                if (slot < 0 || slot >= programNames.size () || programNames.get (slot) == null)
                    continue;

                // Every instrument gets its own multi-sample, since several channels can play the
                // same program
                final Optional<IMultisampleSource> multisampleSource = this.readBankProgram (file, bank, slot, programNames.get (slot), Optional.of (Integer.valueOf (channel.pitchBendRange ())));
                if (multisampleSource.isEmpty ())
                    continue;

                final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource.get (), channel.midiChannel ());
                instrumentSource.setName (programNames.get (slot));
                instrumentSource.setMute (channel.isMuted ());
                instrumentSource.setSolo (channel.isSoloed ());
                // The expression scales the volume like the MIDI expression controller does
                final double volume = channel.volume () * channel.expression ();
                if (volume <= 0)
                    instrumentSource.setMute (true);
                else
                {
                    final double gain = volumeToDb (volume);
                    if (gain != 0)
                        instrumentSource.setGain (gain);
                }
                final double panning = Math.clamp ((channel.panning () - 0.5) * 2.0, -1.0, 1.0);
                if (panning != 0)
                    instrumentSource.setPanning (panning);
                performanceSource.addInstrument (instrumentSource);
            }

            if (performanceSource.getInstruments ().isEmpty ())
            {
                this.notifier.logError ("IDS_DWB_NO_PROGRAMS");
                return Collections.emptyList ();
            }
            return Collections.singletonList (performanceSource);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Read all programs of a bank which contain samples.
     *
     * @param file The DWB file
     * @param bank The parsed bank
     * @return The multi-sample sources, one per program which contains samples
     * @throws IOException Could not read the sample files
     */
    private List<IMultisampleSource> readBankPrograms (final File file, final DirectWaveBank bank) throws IOException
    {
        final List<String> programNames = createProgramNames (file, bank);
        this.notifier.log ("IDS_DWB_PROGRAMS", Integer.toString (countPrograms (programNames)));

        final List<IMultisampleSource> result = new ArrayList<> ();
        for (int slot = 0; slot < programNames.size (); slot++)
        {
            if (this.waitForDelivery ())
                break;
            if (programNames.get (slot) != null)
                this.readBankProgram (file, bank, slot, programNames.get (slot), bank.getPitchBendRange (slot)).ifPresent (result::add);
        }

        if (result.isEmpty ())
            this.notifier.logError ("IDS_DWB_NO_PROGRAMS");
        return result;
    }


    /**
     * Read one program of a bank.
     *
     * @param file The DWB file
     * @param bank The parsed bank
     * @param slot The index of the program slot
     * @param name The name to use for the program
     * @param pitchBendRange The pitch-bend range in cents of the channel which plays the program,
     *            empty if no channel plays it
     * @return The multi-sample source if the program could be read
     * @throws IOException Could not read the sample files
     */
    private Optional<IMultisampleSource> readBankProgram (final File file, final DirectWaveBank bank, final int slot, final String name, final Optional<Integer> pitchBendRange) throws IOException
    {
        final Optional<List<DirectWaveChunk>> chunks = bank.getProgramChunks (slot);
        if (chunks.isEmpty ())
            return Optional.empty ();

        final List<IMultisampleSource> multisampleSources = this.parseChunks (file, chunks.get (), bank.getVersion ());
        if (multisampleSources.isEmpty ())
            return Optional.empty ();

        final IMultisampleSource multisampleSource = multisampleSources.get (0);
        multisampleSource.setName (name);

        // A program has no pitch-bend range of its own, it is a setting of the channel
        if (pitchBendRange.isPresent ())
        {
            final int cents = pitchBendRange.get ().intValue ();
            for (final IGroup group: multisampleSource.getGroups ())
                for (final ISampleZone zone: group.getSampleZones ())
                {
                    zone.setBendUp (cents);
                    zone.setBendDown (-cents);
                }
        }
        return Optional.of (multisampleSource);
    }


    /**
     * Create the names of the programs of a bank. Since DirectWave stores the name of the DWP file
     * from which a program was loaded, all programs of a bank built from the same file have the
     * same name. Such names get the number of their program slot appended to keep them apart.
     *
     * @param file The DWB file
     * @param bank The parsed bank
     * @return The names indexed by the program slot, null for slots without samples
     */
    private static List<String> createProgramNames (final File file, final DirectWaveBank bank)
    {
        final String bankName = FileUtils.getNameWithoutType (file);
        final List<String> names = new ArrayList<> ();
        final Map<String, Integer> nameCounts = new HashMap<> ();
        for (int slot = 0; slot < DirectWaveBank.NUMBER_OF_PROGRAMS; slot++)
        {
            final Optional<List<DirectWaveChunk>> chunks = bank.getProgramChunks (slot);
            if (chunks.isEmpty () || !hasSampleContainers (chunks.get ()))
            {
                names.add (null);
                continue;
            }

            String name = bankName;
            for (final DirectWaveChunk chunk: chunks.get ())
                if (chunk.getTag () == DirectWaveTag.TAG_INSTRUMENT_NAME)
                {
                    final String instrumentName = chunk.getPayloadAsText ().trim ();
                    if (!instrumentName.isEmpty ())
                        name = instrumentName;
                    break;
                }
            names.add (name);
            nameCounts.merge (name, Integer.valueOf (1), (a, b) -> Integer.valueOf (a.intValue () + b.intValue ()));
        }

        for (int slot = 0; slot < names.size (); slot++)
        {
            final String name = names.get (slot);
            if (name != null && nameCounts.get (name).intValue () > 1)
                names.set (slot, String.format ("%s %03d", name, Integer.valueOf (slot + 1)));
        }
        return names;
    }


    /**
     * Count the program slots which contain samples.
     *
     * @param programNames The program names indexed by slot, null for slots without samples
     * @return The number of programs
     */
    private static int countPrograms (final List<String> programNames)
    {
        int count = 0;
        for (final String name: programNames)
            if (name != null)
                count++;
        return count;
    }


    /**
     * Check if the block stream of a program contains at least one sample container.
     *
     * @param chunks The top level chunks of the program
     * @return True if there is a sample container
     */
    private static boolean hasSampleContainers (final List<DirectWaveChunk> chunks)
    {
        for (final DirectWaveChunk chunk: chunks)
            if (chunk.getTag () == DirectWaveTag.TAG_SAMPLE_CONTAINER)
                return true;
        return false;
    }


    /**
     * Convert the volume of a bank channel to a gain relative to the default channel volume. The
     * channel volume mirrors the MIDI channel volume (the default is 100 of 127), therefore the
     * curve of the General MIDI recommendation (40 * log10) is applied.
     *
     * @param volume The volume in the range of (0..1]
     * @return The gain in dB, 0 for the default volume
     */
    private static double volumeToDb (final double volume)
    {
        final double gain = 40.0 * Math.log10 (volume / DirectWaveTag.CHANNEL_DEFAULT_VOLUME);
        // Values within a hundredth dB are the default
        return Math.abs (gain) < 0.01 ? 0 : gain;
    }


    /**
     * Check if the content starts with the given magic bytes and is long enough to contain a
     * preamble.
     *
     * @param content The content of the file
     * @param magic The magic bytes
     * @return True if the content starts with the magic bytes
     */
    private static boolean hasMagic (final byte [] content, final byte [] magic)
    {
        return content.length >= DirectWaveTag.PREAMBLE_MAX_SIZE + 12 && Arrays.equals (content, 0, magic.length, magic, 0, magic.length);
    }


    /**
     * Parse the block stream which follows the preamble. The length of the preamble depends on the
     * format version (0x5A for the versions 0x25 and 0x26, 0x5E for the version 0x24 of the legacy
     * FL Studio packs), therefore the start of the stream is located by looking for the instrument
     * name block and requiring that the stream then accounts for all bytes of the file.
     *
     * @param content The content of the DWP file
     * @return The parsed top level chunks or null if the file has no valid block stream
     */
    static Optional<List<DirectWaveChunk>> parseBlockStream (final byte [] content)
    {
        for (int offset = DirectWaveTag.PREAMBLE_MIN_SIZE; offset <= DirectWaveTag.PREAMBLE_MAX_SIZE; offset++)
            if (DirectWaveChunk.readIntLE (content, offset) == DirectWaveTag.TAG_INSTRUMENT_NAME)
            {
                final Optional<List<DirectWaveChunk>> chunks = DirectWaveChunk.parseAll (content, offset);
                if (chunks.isPresent ())
                    return Optional.of (chunks.get ());
            }
        return Optional.empty ();
    }


    /**
     * Create the multi-sample from the parsed block structure of a DWP file.
     *
     * @param file The DWP file
     * @param chunks The parsed top level chunks
     * @param version The format version (the byte at offset 4)
     * @return The multi-sample source
     * @throws IOException Could not read the sample files
     */
    private List<IMultisampleSource> parseChunks (final File file, final List<DirectWaveChunk> chunks, final int version) throws IOException
    {
        String name = FileUtils.getNameWithoutType (file);
        final IGroup group = new DefaultGroup ("Group #1");
        int containerCount = 0;

        for (final DirectWaveChunk chunk: chunks)
            switch (chunk.getTag ())
            {
                case DirectWaveTag.TAG_INSTRUMENT_NAME:
                    final String instrumentName = chunk.getPayloadAsText ().trim ();
                    if (!instrumentName.isEmpty ())
                        name = instrumentName;
                    break;

                case DirectWaveTag.TAG_SAMPLE_CONTAINER:
                    containerCount++;
                    final ISampleZone zone = this.parseSampleContainer (file, chunk, version);
                    if (zone != null)
                        group.addSampleZone (zone);
                    break;

                default:
                    // Not used
                    break;
            }

        if (group.getSampleZones ().isEmpty ())
        {
            this.notifier.logError ("IDS_DWP_NO_SAMPLES_FOUND", Integer.toString (containerCount));
            return Collections.emptyList ();
        }

        final IMultisampleSource multisampleSource = this.createMultisampleSource (file, name);
        multisampleSource.setGroups (Collections.singletonList (group));
        return Collections.singletonList (multisampleSource);
    }


    /**
     * Parse one sample container chunk into a sample zone.
     *
     * @param file The DWP file
     * @param containerChunk The sample container chunk
     * @param version The format version (the byte at offset 4)
     * @return The zone or null if the sample file could not be found
     * @throws IOException Could not read the sample file
     */
    private ISampleZone parseSampleContainer (final File file, final DirectWaveChunk containerChunk, final int version) throws IOException
    {
        final Optional<List<DirectWaveChunk>> chunks = DirectWaveChunk.parseAll (containerChunk.getPayload (), 0);
        if (chunks.isEmpty ())
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_BAD_METADATA_FILE", file.getAbsolutePath ());
            return null;
        }

        byte [] mapping = null;
        byte [] parameters = null;
        byte [] audioFormat = null;
        byte [] ampEnvelope = null;
        byte [] filter = null;
        byte [] embeddedAudio = null;
        byte [] embeddedPcm = null;
        String sampleName = null;
        String samplePath = null;
        final List<byte []> lfoBlocks = new ArrayList<> ();
        final List<byte []> zoneEnvelopes = new ArrayList<> ();
        final List<byte []> modulations = new ArrayList<> ();
        for (final DirectWaveChunk chunk: chunks.get ())
            switch (chunk.getTag ())
            {
                case DirectWaveTag.TAG_ZONE_MAPPING:
                    mapping = chunk.getPayload ();
                    break;
                case DirectWaveTag.TAG_SAMPLE_NAME:
                    sampleName = chunk.getPayloadAsText ().trim ();
                    break;
                case DirectWaveTag.TAG_SAMPLE_PATH:
                    samplePath = chunk.getPayloadAsText ().trim ();
                    break;
                case DirectWaveTag.TAG_AUDIO_FORMAT:
                    audioFormat = chunk.getPayload ();
                    break;
                case DirectWaveTag.TAG_AMP_ENVELOPE:
                    ampEnvelope = chunk.getPayload ();
                    break;
                case DirectWaveTag.TAG_FILTER:
                    // Only the first of the two filter blocks is converted
                    if (filter == null)
                        filter = chunk.getPayload ();
                    break;

                case DirectWaveTag.TAG_EMBEDDED_AUDIO:
                    embeddedAudio = chunk.getPayload ();
                    break;

                case DirectWaveTag.TAG_EMBEDDED_PCM:
                    embeddedPcm = chunk.getPayload ();
                    break;

                case DirectWaveTag.TAG_LFO:
                    lfoBlocks.add (chunk.getPayload ());
                    break;

                case DirectWaveTag.TAG_MODULATION:
                    modulations.add (chunk.getPayload ());
                    break;

                case DirectWaveTag.TAG_BLOCK_01F8:
                    parameters = chunk.getPayload ();
                    break;

                case DirectWaveTag.TAG_ZONE_ENVELOPE:
                    zoneEnvelopes.add (chunk.getPayload ());
                    break;

                case DirectWaveTag.TAG_BLOCK_01F9, DirectWaveTag.TAG_BLOCK_01FA, DirectWaveTag.TAG_BLOCK_01FC, DirectWaveTag.TAG_BLOCK_01FE, DirectWaveTag.TAG_BLOCK_01FF, DirectWaveTag.TAG_BLOCK_0200, DirectWaveTag.TAG_BLOCK_0201, DirectWaveTag.TAG_SAMPLE_TERMINATOR:
                    // Known parameter blocks which contain no information required for the
                    // conversion
                    break;
                default:
                    // Unknown block
                    break;
            }

        final File sampleFile = findSampleFile (file, sampleName, samplePath);
        final ISampleData sampleData;
        final String zoneName;
        if (sampleFile != null)
        {
            sampleData = AbstractDetector.createSampleData (sampleFile, this.notifier);
            zoneName = FileUtils.getNameWithoutType (sampleFile);
        }
        else
        {
            // Monolithic file: the audio is embedded in the container, FLAC compressed or as
            // uncompressed PCM
            sampleData = embeddedAudio == null ? createEmbeddedPcmSampleData (embeddedPcm, audioFormat) : createEmbeddedSampleData (embeddedAudio, audioFormat);
            if (sampleData == null)
            {
                this.notifier.logError ("IDS_NOTIFY_ERR_SAMPLE_DOES_NOT_EXIST", sampleName == null ? file.getAbsolutePath () : sampleName);
                return null;
            }
            zoneName = sampleName == null || sampleName.isEmpty () ? FileUtils.getNameWithoutType (file) : sampleName;
        }

        final ISampleZone zone = new DefaultSampleZone (zoneName, sampleData);

        if (mapping != null && mapping.length > DirectWaveTag.MAPPING_HIGH_VELOCITY)
        {
            zone.setKeyRoot (Math.min (127, mapping[DirectWaveTag.MAPPING_ROOT_KEY] & 0xFF));
            zone.setKeyLow (Math.min (127, mapping[DirectWaveTag.MAPPING_LOW_KEY] & 0xFF));
            zone.setKeyHigh (Math.min (127, mapping[DirectWaveTag.MAPPING_HIGH_KEY] & 0xFF));
            zone.setVelocityLow (Math.clamp (mapping[DirectWaveTag.MAPPING_LOW_VELOCITY] & 0xFF, 1, 127));
            zone.setVelocityHigh (Math.clamp (mapping[DirectWaveTag.MAPPING_HIGH_VELOCITY] & 0xFF, 1, 127));

            if (mapping.length > DirectWaveTag.MAPPING_PANNING + 3)
            {
                // The gain float is a linear amplitude (1.0 = 0 dB)
                final float gain = DirectWaveChunk.readFloatLE (mapping, DirectWaveTag.MAPPING_GAIN);
                if (gain >= 0 && Math.abs (gain - 1f) > 0.001)
                    zone.setGain (Math.max (-96.0, 20.0 * Math.log10 (Math.max (0.0000158, gain))));
                final float panning = DirectWaveChunk.readFloatLE (mapping, DirectWaveTag.MAPPING_PANNING);
                if (Math.abs (panning - 0.5f) > 0.001)
                    zone.setPanning (Math.clamp ((panning - 0.5) * 2.0, -1, 1));
            }
        }

        // The tuning of the zone: the semi-tones and the cents (the columns 'Semi' and 'Fine' of
        // the
        // zone list), both signed bytes
        if (parameters != null && parameters.length > DirectWaveTag.PARAMETERS_FINE_TUNE)
            zone.setTuning (parameters[DirectWaveTag.PARAMETERS_SEMI_TONES] + parameters[DirectWaveTag.PARAMETERS_FINE_TUNE] / 100.0);
        if (parameters != null && parameters.length > DirectWaveTag.PARAMETERS_KEY_TRACKING)
            zone.setKeyTracking (Math.clamp ((parameters[DirectWaveTag.PARAMETERS_KEY_TRACKING] & 0xFF) / 100.0, 0, 1));

        // The loop and the one-shot play-back are stored in the audio format block
        if (audioFormat != null && audioFormat.length > DirectWaveTag.FORMAT_LOOP_END + 3)
            switch (DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_MODE))
            {
                case DirectWaveTag.LOOP_MODE_ONE_SHOT:
                    zone.setOneShot (true);
                    break;

                case DirectWaveTag.LOOP_MODE_FORWARD, DirectWaveTag.LOOP_MODE_SUSTAINED, DirectWaveTag.LOOP_MODE_BOUNCE:
                    final int loopMode = DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_MODE);
                    final ISampleLoop loop = new DefaultSampleLoop ();
                    loop.setType (loopMode == DirectWaveTag.LOOP_MODE_BOUNCE ? LoopType.ALTERNATING : LoopType.FORWARDS);
                    loop.setLoopUntilRelease (loopMode == DirectWaveTag.LOOP_MODE_SUSTAINED);
                    loop.setStart (DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_START));
                    loop.setEnd (DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_LOOP_END));
                    zone.getLoops ().add (loop);
                    break;

                default:
                    // No loop
                    break;
            }

        applyAmplitudeEnvelope (zone, ampEnvelope, version);
        applyFilter (zone, filter);
        applyLfos (zone, lfoBlocks, modulations);
        applyPitchEnvelope (zone, zoneEnvelopes, modulations);

        // The root key is taken from the mapping above; look for loops in the sample chunks only
        // when the program has none
        sampleData.addZoneData (zone, false, zone.getLoops ().isEmpty ());
        return zone;
    }


    /**
     * Apply the pitch, volume and filter cutoff modulations of the zone. An LFO only has an effect
     * when the modulation matrix routes it to a target, therefore the matrix slots are the starting
     * point: a slot which routes one of the two zone LFOs to the pitch or to the gain of the voice
     * or to the cutoff of the first filter is converted with the LFO block it names. The filter is
     * applied before, a cutoff modulation without a filter is ignored. The amount is bipolar around
     * {@link DirectWaveTag#MODULATION_NEUTRAL} and the strength is the cube of the distance from
     * it, see the design document. A slot which routes the modulation wheel to the amount of an LFO
     * slot adds the modulation wheel depth.
     *
     * @param zone The zone
     * @param lfoBlocks The payloads of the two LFO blocks
     * @param modulations The payloads of the modulation matrix slots
     */
    private static void applyLfos (final ISampleZone zone, final List<byte []> lfoBlocks, final List<byte []> modulations)
    {
        for (int slot = 0; slot < modulations.size (); slot++)
        {
            final byte [] modulation = modulations.get (slot);
            if (modulation.length < 8)
                continue;
            final int source = DirectWaveChunk.readShortLE (modulation, DirectWaveTag.MODULATION_SOURCE);
            final int target = DirectWaveChunk.readShortLE (modulation, DirectWaveTag.MODULATION_TARGET);
            final int lfoIndex = switch (source)
            {
                case DirectWaveTag.MODULATION_SOURCE_LFO1 -> 0;
                case DirectWaveTag.MODULATION_SOURCE_LFO2 -> 1;
                default -> -1;
            };
            if (lfoIndex < 0 || lfoIndex >= lfoBlocks.size ())
                continue;

            final float amount = DirectWaveChunk.readFloatLE (modulation, DirectWaveTag.MODULATION_AMOUNT);
            final double strength = modulationStrength (amount);
            final double wheelStrength = modulationStrength ((float) (amount + modulationStrength ((float) getModWheelAmount (modulations, slot)) * DirectWaveTag.MODULATION_AMOUNT_RANGE));
            if (Math.abs (strength) < 0.0001 && Math.abs (wheelStrength) < 0.0001)
                continue;

            final ILfoModulator modulator;
            final double depth;
            final double wheelDepth;
            switch (target)
            {
                case DirectWaveTag.MODULATION_TARGET_PITCH:
                    modulator = zone.getPitchLfoModulator ();
                    depth = pitchDepth (strength);
                    wheelDepth = pitchDepth (wheelStrength);
                    break;

                case DirectWaveTag.MODULATION_TARGET_GAIN:
                    modulator = zone.getAmplitudeLfoModulator ();
                    depth = volumeDepth (strength);
                    wheelDepth = volumeDepth (wheelStrength);
                    break;

                case DirectWaveTag.MODULATION_TARGET_FL1:
                    if (zone.getFilter ().isEmpty ())
                        continue;
                    modulator = zone.getFilter ().get ().getCutoffLfoModulator ();
                    depth = cutoffDepth (strength);
                    wheelDepth = cutoffDepth (wheelStrength);
                    break;

                default:
                    continue;
            }
            modulator.setDepth (depth);
            modulator.getDepthModWheelModulator ().setDepth (wheelDepth - depth);

            applyLfo (modulator.getSource (), lfoBlocks.get (lfoIndex));
        }
    }


    /**
     * Apply the pitch envelope of the zone: a matrix slot which routes one of the two zone
     * envelopes to the pitch. The amount follows the same law as for the LFOs. The output of a zone
     * envelope is the square of its level, which is why the sustain level is the square of the
     * sustain knob; e.g. a sustain knob of 0.5 holds a quarter of the depth. Measured by rendering
     * probe programs, see the design document. DirectWave raises the pitch by at most one octave, a
     * deeper envelope is cut off there.
     *
     * @param zone The zone
     * @param zoneEnvelopes The payloads of the two zone envelope blocks
     * @param modulations The payloads of the modulation matrix slots
     */
    private static void applyPitchEnvelope (final ISampleZone zone, final List<byte []> zoneEnvelopes, final List<byte []> modulations)
    {
        for (final byte [] modulation: modulations)
        {
            if (modulation.length < 8 || DirectWaveChunk.readShortLE (modulation, DirectWaveTag.MODULATION_TARGET) != DirectWaveTag.MODULATION_TARGET_PITCH)
                continue;
            final int index = DirectWaveChunk.readShortLE (modulation, DirectWaveTag.MODULATION_SOURCE) - DirectWaveTag.MODULATION_SOURCE_ENV1;
            if (index < 0 || index > 1 || index >= zoneEnvelopes.size () || zoneEnvelopes.get (index).length < 16)
                continue;
            final double strength = modulationStrength (DirectWaveChunk.readFloatLE (modulation, DirectWaveTag.MODULATION_AMOUNT));
            if (Math.abs (strength) < 0.0001)
                continue;

            final byte [] block = zoneEnvelopes.get (index);
            final IEnvelope envelope = new DefaultEnvelope ();
            envelope.setAttackTime (knobToTime (Math.clamp (DirectWaveChunk.readFloatLE (block, 0), 0, 1)));
            envelope.setDecayTime (knobToTime (Math.clamp (DirectWaveChunk.readFloatLE (block, 4), 0, 1)));
            final float sustain = Math.clamp (DirectWaveChunk.readFloatLE (block, 8), 0, 1);
            envelope.setSustainLevel (sustain * sustain);
            envelope.setReleaseTime (knobToTime (Math.clamp (DirectWaveChunk.readFloatLE (block, 12), 0, 1)));

            final IEnvelopeModulator modulator = zone.getPitchEnvelopeModulator ();
            modulator.setDepth (pitchDepth (strength));
            modulator.setSource (envelope);
            return;
        }
    }


    /**
     * Get the amount of the matrix slot which routes the modulation wheel to the amount of another
     * slot. With the wheel fully up the strength of this slot times
     * {@link DirectWaveTag#MODULATION_AMOUNT_RANGE} is added to the amount of the modulated slot.
     *
     * @param modulations The payloads of the modulation matrix slots
     * @param slot The index of the slot whose amount the wheel modulates
     * @return The amount, MODULATION_NEUTRAL if there is no such slot
     */
    private static double getModWheelAmount (final List<byte []> modulations, final int slot)
    {
        for (final byte [] modulation: modulations)
            if (modulation.length >= 8 && DirectWaveChunk.readShortLE (modulation, DirectWaveTag.MODULATION_SOURCE) == DirectWaveTag.MODULATION_SOURCE_WHEEL && DirectWaveChunk.readShortLE (modulation, DirectWaveTag.MODULATION_TARGET) == DirectWaveTag.MODULATION_TARGET_SLOT + slot)
                return DirectWaveChunk.readFloatLE (modulation, DirectWaveTag.MODULATION_AMOUNT);
        return DirectWaveTag.MODULATION_NEUTRAL;
    }


    /**
     * Convert the modulation strength of a pitch modulation into the depth of the model. DirectWave
     * reaches PITCH_MODULATION_RANGE cent at its full strength, the depth of the model is relative
     * to MAX_ENVELOPE_DEPTH cent.
     *
     * @param strength The strength in the range of [-1..1]
     * @return The depth in the range of [-1..1]
     */
    private static double pitchDepth (final double strength)
    {
        return Math.clamp (strength * DirectWaveTag.PITCH_MODULATION_RANGE / IEnvelope.MAX_ENVELOPE_DEPTH, -1, 1);
    }


    /**
     * Convert the modulation strength of a filter cutoff modulation into the depth of the model.
     * DirectWave reaches CUTOFF_MODULATION_RANGE cent at its full strength, the depth of the model
     * is relative to MAX_ENVELOPE_DEPTH cent.
     *
     * @param strength The strength in the range of [-1..1]
     * @return The depth in the range of [-1..1]
     */
    private static double cutoffDepth (final double strength)
    {
        return Math.clamp (strength * DirectWaveTag.CUTOFF_MODULATION_RANGE / IEnvelope.MAX_ENVELOPE_DEPTH, -1, 1);
    }


    /**
     * Fill an LFO from its block: the waveform and the rate, which follows
     * <code>Hertz = 20 * position^2</code>.
     *
     * @param lfo The LFO to fill
     * @param lfoBlock The payload of the LFO block
     */
    private static void applyLfo (final ILfo lfo, final byte [] lfoBlock)
    {
        if (lfoBlock.length < 8)
            return;
        final LfoWaveform waveform = LFO_WAVEFORMS.get (Integer.valueOf (DirectWaveChunk.readIntLE (lfoBlock, DirectWaveTag.LFO_WAVEFORM)));
        if (waveform != null)
            lfo.setWaveform (waveform);
        final double position = Math.clamp (DirectWaveChunk.readFloatLE (lfoBlock, DirectWaveTag.LFO_RATE), 0, 1);
        lfo.setRate (position * position * DirectWaveTag.LFO_MAX_RATE);
    }


    /**
     * Convert a modulation amount into the signed modulation strength.
     *
     * @param amount The amount of a modulation matrix slot
     * @return The strength in the range of [-1..1]
     */
    private static double modulationStrength (final float amount)
    {
        final double distance = Math.clamp (amount, 0, 1) - DirectWaveTag.MODULATION_NEUTRAL;
        final double normalized = Math.clamp (Math.abs (distance) * 2.0, 0, 1);
        return Math.signum (distance) * normalized * normalized * normalized;
    }


    /**
     * Convert the modulation strength of a gain modulation into the volume depth of the model.
     * DirectWave modulates the linear gain, a strength of 1 lets it reach zero.
     *
     * @param strength The strength in the range of [-1..1]
     * @return The depth in the range of [-1..1]
     */
    private static double volumeDepth (final double strength)
    {
        final double index = Math.min (Math.abs (strength), 0.9999);
        final double decibels = -20.0 * Math.log10 (1.0 - index);
        return Math.clamp (Math.signum (strength) * decibels / ILfoModulator.MAX_VOLUME_DEPTH, -1, 1);
    }


    /**
     * Apply the amplitude envelope of the zone. The four floats of the envelope block are the
     * attack, decay, sustain and release knob positions. When they are exactly the defaults of the
     * format version nothing is set, so that the default envelope handling of the conversion
     * applies. The time knobs are mapped with the provisional cubic law described in the design
     * document; the sustain is a level and therefore exact.
     *
     * @param zone The zone
     * @param ampEnvelope The payload of the amplitude envelope block
     * @param version The format version (the byte at offset 4)
     */
    private static void applyAmplitudeEnvelope (final ISampleZone zone, final byte [] ampEnvelope, final int version)
    {
        if (ampEnvelope == null || ampEnvelope.length < 16)
            return;

        final float [] positions = new float [4];
        final float [] defaults = version == DirectWaveTag.VERSION_26 ? DirectWaveTag.ENVELOPE_DEFAULTS_V26 : DirectWaveTag.ENVELOPE_DEFAULTS_V25;
        boolean isDefault = true;
        for (int i = 0; i < 4; i++)
        {
            positions[i] = Math.clamp (DirectWaveChunk.readFloatLE (ampEnvelope, i * 4), 0, 1);
            if (Math.abs (positions[i] - defaults[i]) > 0.005)
                isDefault = false;
        }
        if (isDefault)
            return;

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        envelope.setAttackTime (knobToTime (positions[0]));
        envelope.setDecayTime (knobToTime (positions[1]));
        envelope.setSustainLevel (positions[2]);
        envelope.setReleaseTime (knobToTime (positions[3]));
    }


    private static double knobToTime (final float position)
    {
        return DirectWaveTag.ENVELOPE_MAX_TIME * Math.pow (position, DirectWaveTag.ENVELOPE_TIME_EXPONENT);
    }


    /**
     * Apply the filter of the zone. The filter block starts with the type as a 32-bit integer
     * followed by the cutoff and the resonance as knob positions.
     *
     * @param zone The zone
     * @param filter The payload of the first filter block
     */
    private static void applyFilter (final ISampleZone zone, final byte [] filter)
    {
        if (filter == null || filter.length < 12)
            return;

        final FilterType type = FILTER_TYPES.get (Integer.valueOf (DirectWaveChunk.readIntLE (filter, DirectWaveTag.FILTER_TYPE)));
        if (type == null)
            return;

        final double cutoff = knobToFrequency (DirectWaveChunk.readFloatLE (filter, DirectWaveTag.FILTER_CUTOFF));
        final double resonance = Math.clamp (DirectWaveChunk.readFloatLE (filter, DirectWaveTag.FILTER_RESONANCE), 0, 1) * IFilter.MAX_RESONANCE;
        zone.setFilter (new DefaultFilter (type, 4, cutoff, resonance));
    }


    /**
     * Convert a cutoff knob position into a frequency. The knob is mapped exponentially from
     * {@link DirectWaveTag#FILTER_MIN_FREQUENCY} up to {@link IFilter#MAX_FREQUENCY}.
     *
     * @param position The knob position (0-1)
     * @return The frequency in Hertz
     */
    private static double knobToFrequency (final float position)
    {
        final double range = IFilter.MAX_FREQUENCY / DirectWaveTag.FILTER_MIN_FREQUENCY;
        return Math.clamp (DirectWaveTag.FILTER_MIN_FREQUENCY * Math.pow (range, Math.clamp (position, 0, 1)), DirectWaveTag.FILTER_MIN_FREQUENCY, IFilter.MAX_FREQUENCY);
    }


    /**
     * Create the sample data from the FLAC compressed audio block of a monolithic program. The
     * block starts with the length of the audio data as a 32-bit integer and 4 unused bytes,
     * followed by the audio as a FLAC stream. The decoded audio carries the guard frames of
     * DirectWave, which are cut off, see {@link #removeGuard}.
     *
     * @param embeddedAudio The payload of the embedded audio block
     * @param audioFormat The payload of the audio format block, may be null
     * @return The sample data or null if the block does not contain a FLAC stream
     * @throws IOException Could not decode the audio
     */
    private static ISampleData createEmbeddedSampleData (final byte [] embeddedAudio, final byte [] audioFormat) throws IOException
    {
        final int offset = DirectWaveTag.EMBEDDED_AUDIO_OFFSET;
        if ((embeddedAudio.length <= offset + DirectWaveTag.FLAC_MAGIC.length) || !Arrays.equals (embeddedAudio, offset, offset + DirectWaveTag.FLAC_MAGIC.length, DirectWaveTag.FLAC_MAGIC, 0, DirectWaveTag.FLAC_MAGIC.length))
            return null;

        // The stored length must not be trusted blindly, clip it to what is present
        final int storedLength = DirectWaveChunk.readIntLE (embeddedAudio, 0);
        final int length = storedLength > 0 && storedLength <= embeddedAudio.length - offset ? storedLength : embeddedAudio.length - offset;

        final ByteArrayOutputStream wavStream = new ByteArrayOutputStream ();
        AudioFileUtils.decompressToWav (new ByteArrayInputStream (embeddedAudio, offset, length), wavStream);
        final WaveFile waveFile = new WavFileSampleData (new ByteArrayInputStream (wavStream.toByteArray ())).getWaveFile ();
        final FormatChunk formatChunk = waveFile.getFormatChunk ();
        final int frameSize = formatChunk.getNumberOfChannels () * (formatChunk.getSignificantBitsPerSample () / 8);
        final byte [] data = waveFile.getDataChunk ().getData ();
        final byte [] audio = removeGuard (data, frameSize, readFrameCount (audioFormat));
        return new WavFileSampleData (audio == data ? waveFile : new WaveFile (formatChunk, new DataChunk (formatChunk, audio)));
    }


    /**
     * Create the sample data from the uncompressed audio block of a monolithic program. The block
     * holds the channels one after the other (planar): each channel plane has the frame count plus
     * the guard block of samples, see {@link DirectWaveTag#TAG_EMBEDDED_PCM}. The planes are
     * interleaved into the usual frame order and the guard frames are cut off, see
     * {@link #removeGuard}. 16 and 24 bit integer data is taken over as-is, 4 bytes per sample are
     * the 32-bit float format of DirectWave and are converted to 24 bit.
     *
     * @param payload The payload of the uncompressed audio block, may be null
     * @param audioFormat The payload of the audio format block, may be null
     * @return The sample data or null if the block does not match the audio format
     */
    private static ISampleData createEmbeddedPcmSampleData (final byte [] payload, final byte [] audioFormat)
    {
        if (payload == null || audioFormat == null || audioFormat.length < DirectWaveTag.FORMAT_RESOLUTION + 4)
            return null;

        final int frames = readFrameCount (audioFormat);
        final int channels = DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_CHANNELS);
        final float sampleRate = DirectWaveChunk.readFloatLE (audioFormat, DirectWaveTag.FORMAT_SAMPLE_RATE);
        final int resolution = DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_RESOLUTION);
        if (frames <= 0 || channels < 1 || channels > 8 || sampleRate <= 0)
            return null;
        final int bytesPerSample = switch (resolution)
        {
            case 16 -> 2;
            case 24 -> 3;
            case 32 -> 4;
            default -> 0;
        };
        if (bytesPerSample == 0)
            return null;

        // Every channel plane holds the frames plus the guard block - accept any plane length
        // which covers the frame count
        final int planeBytes = payload.length / channels;
        final int planeSamples = planeBytes / bytesPerSample;
        if (planeBytes * channels != payload.length || planeSamples * bytesPerSample != planeBytes || planeSamples < frames)
            return null;

        final byte [] interleaved = new byte [payload.length];
        for (int channel = 0; channel < channels; channel++)
        {
            final int planeOffset = channel * planeBytes;
            for (int sample = 0; sample < planeSamples; sample++)
                System.arraycopy (payload, planeOffset + sample * bytesPerSample, interleaved, (sample * channels + channel) * bytesPerSample, bytesPerSample);
        }

        final int frameSize = channels * bytesPerSample;
        final byte [] audio = removeGuard (interleaved, frameSize, frames);
        final int numberOfFrames = audio.length / frameSize;
        if (bytesPerSample == 4)
            return new InMemorySampleData (new DefaultAudioMetadata (channels, Math.round (sampleRate), 24, numberOfFrames), convertFloat32ToInt24 (audio));
        return new InMemorySampleData (new DefaultAudioMetadata (channels, Math.round (sampleRate), resolution, numberOfFrames), audio);
    }


    /**
     * Read the frame count from the audio format block.
     *
     * @param audioFormat The payload of the audio format block, may be null
     * @return The frame count or 0 if the block is missing
     */
    private static int readFrameCount (final byte [] audioFormat)
    {
        return audioFormat == null || audioFormat.length < DirectWaveTag.FORMAT_FRAME_COUNT + 4 ? 0 : DirectWaveChunk.readIntLE (audioFormat, DirectWaveTag.FORMAT_FRAME_COUNT);
    }


    /**
     * Cut the guard frames off the embedded audio. DirectWave stores a sample with a block of
     * {@link DirectWaveTag#EMBEDDED_AUDIO_BLOCK} silent guard frames, half of it before the sample
     * and half after it, and its playback and loop points do not count the guard - the sample
     * starts behind the leading half (see the design document). The audio is therefore trimmed to
     * the frame count of the audio format block starting after the leading half of the guard. Audio
     * which does not exceed the frame count is returned unchanged.
     *
     * @param audio The interleaved audio data
     * @param frameSize The size of one frame in bytes
     * @param frames The frame count of the audio format block
     * @return The trimmed audio (the same array if nothing was cut)
     */
    private static byte [] removeGuard (final byte [] audio, final int frameSize, final int frames)
    {
        final int totalFrames = audio.length / frameSize;
        if (frames <= 0 || totalFrames <= frames)
            return audio;
        final int guard = (totalFrames - frames) / 2;
        return Arrays.copyOfRange (audio, guard * frameSize, (guard + frames) * frameSize);
    }


    /**
     * Convert 32-bit float samples to 24-bit integer samples.
     *
     * @param data The float samples as bytes (little-endian)
     * @return The 24-bit samples as bytes (little-endian)
     */
    private static byte [] convertFloat32ToInt24 (final byte [] data)
    {
        final int numSamples = data.length / 4;
        final byte [] result = new byte [numSamples * 3];
        for (int i = 0; i < numSamples; i++)
        {
            final float value = Float.intBitsToFloat (DirectWaveChunk.readIntLE (data, i * 4));
            final int intValue = Math.clamp (Math.round (value * 8388607.0), -8388608, 8388607);
            result[i * 3] = (byte) (intValue & 0xFF);
            result[i * 3 + 1] = (byte) (intValue >> 8 & 0xFF);
            result[i * 3 + 2] = (byte) (intValue >> 16 & 0xFF);
        }
        return result;
    }


    /**
     * Find the sample file. The absolute path stored in the DWP file belongs to the machine which
     * saved it and is therefore only used for its file and folder name: the file is searched next
     * to the DWP file (the FL Studio Mobile layout), in a sub-folder named like the DWP file (the
     * FL Studio Desktop layout) and finally in a sub-folder named like the folder of the stored
     * path.
     *
     * @param file The DWP file
     * @param sampleName The name of the sample without extension
     * @param samplePath The path stored in the DWP file
     * @return The sample file or null if none of the candidates exists
     */
    private static File findSampleFile (final File file, final String sampleName, final String samplePath)
    {
        final File parent = file.getParentFile ();

        String fileName = null;
        String folderName = null;
        if (samplePath != null && !samplePath.isEmpty ())
        {
            final String [] parts = samplePath.replace ('\\', '/').split ("/");
            fileName = parts[parts.length - 1];
            if (parts.length > 1)
                folderName = parts[parts.length - 2];
        }
        if ((fileName == null || fileName.isEmpty ()) && sampleName != null && !sampleName.isEmpty ())
            fileName = sampleName + ".wav";
        if (fileName == null)
            return null;

        final List<File> candidates = new ArrayList<> ();
        candidates.add (new File (parent, fileName));
        candidates.add (new File (new File (parent, FileUtils.getNameWithoutType (file)), fileName));
        if (folderName != null && !folderName.isEmpty ())
            candidates.add (new File (new File (parent, folderName), fileName));

        for (final File candidate: candidates)
        {
            final File found = findFileIgnoreCase (candidate);
            if (found.exists ())
                return found;
        }
        return null;
    }


    /**
     * Create the multi-sample by parsing the names of the WAV files which belong to the preset
     * file. The files are looked up in a sub-folder named like the preset file or, if there is no
     * such folder, next to it.
     *
     * @param file The preset file (e.g. a DWB bank)
     * @return The multi-sample sources
     * @throws IOException Could not read the sample files
     */
    private List<IMultisampleSource> parseFromFileNames (final File file) throws IOException
    {
        final String name = FileUtils.getNameWithoutType (file);
        final File parent = file.getParentFile ();
        File sampleFolder = new File (parent, name);
        if (!sampleFolder.isDirectory ())
            sampleFolder = parent;

        final File [] wavFiles = sampleFolder.listFiles ((_, fileName) -> fileName.toLowerCase (Locale.US).endsWith (".wav"));
        final List<ParsedZone> parsedZones = new ArrayList<> ();
        int skipped = 0;
        if (wavFiles != null)
        {
            Arrays.sort (wavFiles);
            for (final File wavFile: wavFiles)
            {
                final ParsedZone parsedZone = DirectWaveFileNameParser.parseFileName (wavFile);
                if (parsedZone == null)
                    skipped++;
                else
                    parsedZones.add (parsedZone);
            }
        }

        if (parsedZones.isEmpty ())
        {
            this.notifier.logError ("IDS_DWP_NO_ZONES", sampleFolder.getAbsolutePath ());
            return Collections.emptyList ();
        }
        if (skipped > 0)
            this.notifier.log ("IDS_DWP_SKIPPED_FILES", Integer.toString (skipped), sampleFolder.getAbsolutePath ());

        DirectWaveFileNameParser.calculateMissingRanges (parsedZones);

        final Map<Integer, IGroup> groups = new LinkedHashMap<> ();
        for (final ParsedZone parsedZone: parsedZones)
        {
            final ISampleData sampleData = AbstractDetector.createSampleData (parsedZone.file, this.notifier);
            final ISampleZone zone = new DefaultSampleZone (parsedZone.name, sampleData);
            zone.setKeyRoot (parsedZone.rootKey);
            zone.setKeyLow (parsedZone.keyLow);
            zone.setKeyHigh (parsedZone.keyHigh);
            zone.setVelocityLow (Math.clamp (parsedZone.velocityLow, 1, 127));
            zone.setVelocityHigh (Math.clamp (parsedZone.velocityHigh, 1, 127));

            final int groupIndex;
            if (parsedZone.cycle >= 1)
            {
                groupIndex = parsedZone.cycle;
                zone.setPlayLogic (PlayLogic.ROUND_ROBIN);
                zone.setSequencePosition (parsedZone.cycle);
            }
            else if (parsedZone.triggerGroup >= 0)
            {
                groupIndex = 1000 + parsedZone.triggerGroup;
                if (parsedZone.triggerType == 1)
                    zone.setPlayLogic (PlayLogic.ROUND_ROBIN);
                else if (parsedZone.triggerType == 2 || parsedZone.triggerType == 3)
                    zone.setPlayLogic (PlayLogic.RANDOM);
            }
            else
                groupIndex = 0;

            sampleData.addZoneData (zone, false, true);
            groups.computeIfAbsent (Integer.valueOf (groupIndex), _ -> new DefaultGroup ("Group #" + (groups.size () + 1))).addSampleZone (zone);
        }

        final IMultisampleSource multisampleSource = this.createMultisampleSource (file, name);
        multisampleSource.setGroups (new ArrayList<> (groups.values ()));
        return Collections.singletonList (multisampleSource);
    }
}
