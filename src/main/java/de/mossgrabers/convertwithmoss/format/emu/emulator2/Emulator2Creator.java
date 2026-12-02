// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.emu.emulator2;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.DetectSettings;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.hfe.EmuFmDisk;
import de.mossgrabers.convertwithmoss.file.hfe.EmuFmEncoder;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.emu.EmuCompanding;
import de.mossgrabers.convertwithmoss.format.emu.EmuDiskCreatorUI;
import de.mossgrabers.tools.ui.Functions;


/**
 * Creates a sound bank disk of the E-mu Emulator II. A bank holds up to 100 voices - a sample with
 * its loop and its settings - and up to 100 presets which assign a voice, a transposition and
 * optionally a second voice to ranges of the 61 keys; all of it shares the 494,592 bytes of a
 * floppy disk with the audio, which is companded into the bytes the AM6072 DAC of the sampler
 * expands, at the fixed 27,777 Hz of the machine. Each multi-sample becomes one preset, the first
 * group of its zones the voices of the key ranges and the second group their second voices, so a
 * library of multi-samples becomes one disk. See documentation/design/EMULATOR2_FORMAT.md.
 * <p>
 * The fine tuning, the level, the velocity to level amount and the LFO of a zone are written into
 * its voice; the other settings of a voice - filter, envelopes - are taken from a voice of the
 * factory library, an unfiltered piano, so that a written voice plays with sensible defaults. An
 * LFO routing which only the modulation wheel dials in is assigned to the right wheel of the
 * preset, which the sampler only applies to voices without an amount of their own. The disk is
 * written as an image for the HxC floppy emulators (HFE) or as a raw sector image (EMUIIFD). The
 * operating system, which lives on the first 22 tracks, is not part of this program: it is copied
 * from a system file or a disk image which the user names; without one the disk holds the bank
 * alone, which the sampler loads once it has booted from another disk.
 *
 * @author Jürgen Moßgraber
 */
public class Emulator2Creator extends AbstractCreator<EmuDiskCreatorUI>
{
    private static final String  ENDING_HFE           = "hfe";
    private static final String  ENDING_RAW           = "emuiifd";
    private static final int []  ALLOWED_BIT_DEPTHS   =
    {
        16
    };
    /** The Emulator II plays one channel per voice, so the audio has to be mixed down to mono. */
    private static final int     MINIMUM_FRAMES       = 8;
    /** A loop shorter than this does not survive the companding of the audio. */
    private static final int     MINIMUM_LOOP_LENGTH  = 8;
    /** The largest transposition a key range entry can hold. */
    private static final int     MAX_TRANSPOSE        = 0x3F;
    /** The level of a key range, which is what the factory library uses throughout. */
    private static final int     RANGE_LEVEL          = 0x70;
    /** The flag which the sampler sets in most key range entries; its meaning is not decoded. */
    private static final int     ENTRY_FLAGS_DEFAULT  = 0x08;
    /** The size of the operating system of the disk: tracks 0 to 21. */
    private static final int     OS_SIZE              = Emulator2Constants.BANK_OFFSET;
    /**
     * The size of the system file (E2O) which the EMXP project publishes: the OS without the empty
     * rest of its tracks.
     */
    private static final int     OS_FILE_SIZE         = 72704;

    /**
     * The header which starts every preset record. The first 8 bytes are the real-time controls:
     * the left wheel bends the pitch, the footswitches control the sustain and the release; the
     * right wheel is set for each preset.
     */
    private static final byte [] PRESET_HEADER        =
    {
        0x01,
        0x04,
        0x00,
        0x00,
        0x00,
        0x00,
        0x02,
        0x03,
        (byte) 0x89
    };
    /** The parameters of a preset, the most frequent setting of the factory library. */
    private static final byte [] PRESET_PARAMETERS    =
    {
        0x00,
        0x0B,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x50,
        0x04
    };

    /**
     * A voice record of the factory library - the voice 'piano A2' of the disk 'Grand Piano' -
     * which is the base of every written voice. The fields which are decoded - the name, the
     * addresses, the loop, the pointers into the record and the settings of the zone - are
     * overwritten.
     */
    private static final int []  VOICE_TEMPLATE       =
    {
        0x04,
        0x03,
        0xE7,
        0xF9,
        0x00,
        0x02,
        0xF8,
        0x37,
        0x4F,
        0x01,
        0xEF,
        0xC1,
        0x01,
        0x00,
        0xC4,
        0xD9,
        0x4F,
        0x01,
        0x00,
        0xC4,
        0xD9,
        0x4F,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x01,
        0x61,
        0x00,
        0x80,
        0x00,
        0xFF,
        0xA5,
        0x9B,
        0x00,
        0x04,
        0x90,
        0x9B,
        0x00,
        0x1C,
        0x00,
        0x1C,
        0x00,
        0x1C,
        0x00,
        0x7F,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xFF,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0xE9,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0xFF,
        0xFF,
        0x00,
        0x04,
        0x00,
        0x97,
        0x9B,
        0xFF,
        0xFF,
        0x00,
        0x00,
        0x00,
        0x97,
        0x00,
        0x01,
        0x01,
        0xFD,
        0x00,
        0x00,
        0xF3,
        0x0F,
        0x06,
        0x06,
        0xFF,
        0xFF,
        0x07,
        0xAC,
        0x9B,
        0xFF,
        0xFF,
        0x00,
        0x07,
        0x00,
        0xAC,
        0x00,
        0x01,
        0x01,
        0xFD,
        0x07,
        0x00,
        0xF3,
        0x0F,
        0x70,
        0x69,
        0x61,
        0x6E,
        0x6F,
        0x20,
        0x41,
        0x32,
        0x20,
        0x20,
        0x20,
        0x20,
        0x24,
        0xE8,
        0xF9,
        0x00,
        0x48,
        0xEE,
        0x00,
        0xF0,
        0xC1,
        0x01,
        0x3C,
        0x26,
        0x00,
        0xE8,
        0xF9,
        0x00,
        0x48,
        0xEE,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F,
        0x0F
    };
    /** The high bytes of the pointers of a voice record into itself, which name the record. */
    private static final int []  VOICE_POINTER_BYTES  =
    {
        0x23,
        0x27,
        0x96,
        0xAA
    };
    /** The memory address of the first voice record, to which the pointers refer. */
    private static final int     VOICE_RECORD_ADDRESS = Emulator2Constants.BANK_ADDRESS + Emulator2Constants.VOICE_TABLE;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Emulator2Creator (final INotifier notifier)
    {
        super ("E-mu Emulator II", "EII", notifier, new EmuDiskCreatorUI ("EII", "E2O", ENDING_RAW));
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkProcessingCompatibility (final DetectSettings detectSettings)
    {
        if (detectSettings.reduceBitDepth <= 0 || detectSettings.reduceBitDepth == 16)
            return true;
        this.notifier.log ("IDS_PROCESSING_REDUCE_BIT_DEPTH_NOT_SUPPORTED", Integer.toString (detectSettings.reduceBitDepth), "16");
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.writeDisk (destinationFolder, List.of (multisampleSource), multisampleSource.getName ());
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
            this.writeDisk (destinationFolder, multisampleSources, libraryName);
    }


    /**
     * Write all given sources into one disk.
     *
     * @param destinationFolder Where to create the file
     * @param multisampleSources The sources to convert
     * @param name The name of the disk
     * @throws IOException Could not write the disk
     */
    private void writeDisk (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String name) throws IOException
    {
        final boolean writeRaw = this.settingsConfiguration.isWriteRawImage ();
        final File outputFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (name), writeRaw ? ENDING_RAW : ENDING_HFE);
        this.notifier.log ("IDS_NOTIFY_STORING", outputFile.getAbsolutePath ());

        final BankBuilder builder = new BankBuilder ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            if (builder.presets.size () >= Emulator2Constants.PRESET_DIRECTORY_SIZE)
            {
                this.notifier.logError ("IDS_EII_TOO_MANY_PRESETS", multisampleSource.getName ());
                break;
            }
            final Preset preset = this.createPresetData (multisampleSource, builder);
            if (preset != null)
                builder.presets.add (preset);
        }
        if (builder.presets.isEmpty ())
        {
            this.notifier.logError ("IDS_EII_NO_AUDIO", name);
            return;
        }

        final byte [] image = new byte [Emulator2Constants.IMAGE_SIZE];
        this.writeOperatingSystem (image);
        if (!this.writeBank (image, builder))
            return;

        if (writeRaw)
            Files.write (outputFile.toPath (), image);
        else
            EmuFmDisk.writeImage (outputFile, image, Emulator2Constants.CYLINDERS, Emulator2Constants.HEADS, EmuFmEncoder.LAYOUT_EMULATOR_II);
        this.notifier.log ("IDS_NOTIFY_PROGRESS_DONE");
    }


    /**
     * Copy the operating system onto the first 22 tracks of the image, if a system file or a disk
     * image is configured.
     *
     * @param image The disk image
     */
    private void writeOperatingSystem (final byte [] image)
    {
        final String path = this.settingsConfiguration.getOperatingSystemPath ();
        if (path.isBlank ())
        {
            this.notifier.log ("IDS_EMU_NO_OPERATING_SYSTEM");
            return;
        }

        final File file = new File (path);
        try
        {
            final Optional<byte []> system = this.readOperatingSystem (file);
            if (system.isPresent ())
                System.arraycopy (system.get (), 0, image, 0, system.get ().length);
            else
                this.notifier.logError ("IDS_EMU_OPERATING_SYSTEM_INVALID", file.getAbsolutePath (), Functions.getMessage ("IDS_EMU_OPERATING_SYSTEM_WRONG_SIZE"));
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_EMU_OPERATING_SYSTEM_INVALID", file.getAbsolutePath (), ex.getMessage ());
        }
    }


    /**
     * Read the operating system from a system file (E2O), which holds the first tracks of a disk,
     * or from a raw or HxC disk image.
     *
     * @param file The file
     * @return The system tracks or empty if the file is neither
     * @throws IOException Could not read the file
     */
    private Optional<byte []> readOperatingSystem (final File file) throws IOException
    {
        final byte [] data;
        if (file.getName ().toLowerCase (Locale.US).endsWith (".hfe"))
        {
            final Optional<byte []> disk = EmuFmDisk.readImage (this.notifier, file, Emulator2Constants.CYLINDERS, Emulator2Constants.HEADS);
            if (disk.isEmpty ())
                return Optional.empty ();
            data = disk.get ();
        }
        else
        {
            if (file.length () != OS_FILE_SIZE && file.length () != Emulator2Constants.IMAGE_SIZE)
                return Optional.empty ();
            data = Files.readAllBytes (file.toPath ());
        }
        return Optional.of (Arrays.copyOf (data, Math.min (OS_SIZE, data.length)));
    }


    /**
     * Convert one multi-sample source into a preset.
     *
     * @param multisampleSource The source
     * @param builder The bank which is being built
     * @return The preset or null if none of its zones could be converted
     * @throws IOException Could not convert the sample data
     */
    private Preset createPresetData (final IMultisampleSource multisampleSource, final BankBuilder builder) throws IOException
    {
        // The zone which each key plays in the first two groups, the second becomes the second
        // voice of a key range - the dual voice of the sampler
        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (true);
        final ISampleZone [] [] zonesByKey = new ISampleZone [2] [Emulator2Constants.NUM_KEYS];
        int dropped = 0;
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (zone.getSampleData ().isEmpty ())
                    continue;
                for (int key = Math.max (0, zone.getKeyLow () - Emulator2Constants.LOWEST_KEY); key <= Math.min (Emulator2Constants.NUM_KEYS - 1, zone.getKeyHigh () - Emulator2Constants.LOWEST_KEY); key++)
                    if (zonesByKey[0][key] == null)
                        zonesByKey[0][key] = zone;
                    else if (zonesByKey[1][key] == null)
                        zonesByKey[1][key] = zone;
                    else
                        dropped++;
            }
        if (dropped > 0)
            this.notifier.logError ("IDS_EII_TOO_MANY_LAYERS", multisampleSource.getName ());

        final Preset preset = new Preset ();
        preset.name = multisampleSource.getName ();
        final Map<ISampleZone, Integer> voiceNumbers = new HashMap<> ();
        int largestTransposition = 0;
        int key = 0;
        while (key < Emulator2Constants.NUM_KEYS)
        {
            final ISampleZone primary = zonesByKey[0][key];
            final ISampleZone secondary = zonesByKey[1][key];
            // A range runs as long as the same zones play and stays inside the transposition range
            int last = key;
            while (last + 1 < Emulator2Constants.NUM_KEYS && zonesByKey[0][last + 1] == primary && zonesByKey[1][last + 1] == secondary && last + 1 - key < Emulator2Constants.ENTRY_COUNT_MASK)
                last++;

            final KeyRange range = new KeyRange ();
            range.firstKey = key;
            range.numKeys = last - key + 1;
            if (primary != null)
            {
                range.voice = this.getVoiceNumber (primary, voiceNumbers, builder);
                range.transpose = getTransposition (primary, key);
                range.nonTranspose = isNonTranspose (primary);
                largestTransposition = Math.max (largestTransposition, Emulator2Constants.TRANSPOSE_UNITY + Emulator2Constants.LOWEST_KEY + last - getRootKey (primary) - MAX_TRANSPOSE);
            }
            if (secondary != null)
            {
                range.secondVoice = this.getVoiceNumber (secondary, voiceNumbers, builder);
                range.secondTranspose = getTransposition (secondary, key);
                range.secondNonTranspose = isNonTranspose (secondary);
            }
            preset.ranges.add (range);
            key = last + 1;
        }
        if (largestTransposition > 0)
            this.notifier.log ("IDS_EII_TRANSPOSITION_TOO_LARGE", multisampleSource.getName (), Integer.toString (largestTransposition));

        boolean playsVoice = false;
        for (final KeyRange range: preset.ranges)
            playsVoice |= range.voice > 0 || range.secondVoice > 0;
        preset.modWheelDestination = getModWheelDestination (preset, builder);
        return playsVoice ? preset : null;
    }


    /**
     * Check if a zone plays every key at the pitch of its root key, which is the non-transpose mode
     * of a key range.
     *
     * @param zone The zone
     * @return True if the zone does not follow the keys
     */
    private static boolean isNonTranspose (final ISampleZone zone)
    {
        return zone.getKeyTracking () < 0.5;
    }


    /**
     * Get the transposition of the first key of a range.
     *
     * @param zone The zone the range plays
     * @param firstKey The first key of the range
     * @return The transposition, limited to the range of an entry
     */
    private static int getTransposition (final ISampleZone zone, final int firstKey)
    {
        return Math.clamp (Emulator2Constants.TRANSPOSE_UNITY + Emulator2Constants.LOWEST_KEY + firstKey - (long) getRootKey (zone), 0, MAX_TRANSPOSE);
    }


    /**
     * Get the root key of a zone, which is the centre of its key range when the zone has none. The
     * fine tuning of a voice covers two semitones only, so the whole semitones of the tuning of the
     * zone move the root key instead: a zone which plays a semitone higher is a voice which was
     * recorded a semitone lower.
     *
     * @param zone The zone
     * @return The root key
     */
    private static int getRootKey (final ISampleZone zone)
    {
        final int root = zone.getKeyRoot ();
        return (root < 0 ? (zone.getKeyLow () + zone.getKeyHigh ()) / 2 : root) - (int) zone.getTuning ();
    }


    /**
     * Get the voice number of a zone, creating the voice when the zone is used for the first time.
     *
     * @param zone The zone
     * @param voiceNumbers The voices which were already created for this preset
     * @param builder The bank which is being built
     * @return The 1-based voice number or 0 if the zone holds no audio which still fits
     * @throws IOException Could not convert the sample data
     */
    private int getVoiceNumber (final ISampleZone zone, final Map<ISampleZone, Integer> voiceNumbers, final BankBuilder builder) throws IOException
    {
        final Integer existing = voiceNumbers.get (zone);
        if (existing != null)
            return existing.intValue ();
        if (builder.voices.size () >= Emulator2Constants.MAX_VOICES)
        {
            this.notifier.logError ("IDS_EII_TOO_MANY_VOICES", zone.getName ());
            voiceNumbers.put (zone, Integer.valueOf (0));
            return 0;
        }

        final Voice voice = this.convertSample (zone);
        if (voice == null)
        {
            voiceNumbers.put (zone, Integer.valueOf (0));
            return 0;
        }

        // Re-use a voice with identical audio, loop and settings, e.g. when the same sample is
        // mapped to several key ranges or is played by several presets of the library
        final Object contentKey = List.of (ByteBuffer.wrap (voice.audio), Arrays.asList (Boolean.valueOf (voice.hasLoop), Boolean.valueOf (voice.alternating), Boolean.valueOf (voice.loopInRelease)), Integer.valueOf (voice.loopStart), Integer.valueOf (voice.loopLength), Double.valueOf (voice.tuning), Double.valueOf (voice.gain), Double.valueOf (voice.velocityDepth), Arrays.asList (Integer.valueOf (voice.lfoRate), Integer.valueOf (voice.lfoDelay), Integer.valueOf (voice.lfoToPitch), Integer.valueOf (voice.lfoToFilter), Integer.valueOf (voice.lfoToLevel), Integer.valueOf (voice.realtimeEnable)), ByteBuffer.wrap (voice.settings));
        final Integer existingNumber = builder.voiceNumbersByContent.get (contentKey);
        if (existingNumber != null)
        {
            voiceNumbers.put (zone, existingNumber);
            return existingNumber.intValue ();
        }

        builder.voices.add (voice);
        final int number = builder.voices.size ();
        voiceNumbers.put (zone, Integer.valueOf (number));
        builder.voiceNumbersByContent.put (contentKey, Integer.valueOf (number));
        return number;
    }


    /**
     * Convert the audio of a zone into a voice: mixed down to mono, re-sampled to the rate of the
     * sampler and companded into its bytes.
     *
     * @param zone The zone
     * @return The voice or null if the zone holds no audio
     * @throws IOException Could not convert the sample data
     */
    private Voice convertSample (final ISampleZone zone) throws IOException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_MISSING_SAMPLE_DATA", zone.getName ());
            return null;
        }

        final int sourceRate = sampleData.get ().getAudioMetadata ().getSampleRate ();
        final DestinationAudioFormat destinationFormat = new DestinationAudioFormat (ALLOWED_BIT_DEPTHS, Emulator2Constants.SAMPLE_RATE, true);
        this.logResampling (zone, destinationFormat);
        final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData.get (), destinationFormat);
        final int numChannels = waveFile.getFormatChunk ().getNumberOfChannels ();
        final byte [] wavData = waveFile.getDataChunk ().getData ();
        final int numFrames = wavData.length / (2 * numChannels);
        if (numFrames < MINIMUM_FRAMES)
            return null;

        final Voice voice = new Voice ();
        voice.name = zone.getName ();
        // The whole semitones of the tuning move the root key of the zone (see getRootKey), the
        // fine tuning of the voice holds the rest
        voice.tuning = zone.getTuning () - (int) zone.getTuning ();
        voice.gain = zone.getGain ();
        voice.velocityDepth = zone.getAmplitudeVelocityModulator ().getDepth ();
        convertLfo (zone, voice);
        voice.settings = new byte [Emulator2Constants.VOICE_SIZE];
        for (int i = 0; i < Emulator2Constants.VOICE_SIZE; i++)
            voice.settings[i] = (byte) VOICE_TEMPLATE[i];
        Emulator2VoiceSettings.writeEnvelopesAndFilter (zone, voice.settings);
        // The backwards mode of the sampler needs counters which run from the end of the voice,
        // therefore a reversed zone is written with its audio reversed, which plays the same
        final boolean isReversed = zone.isReversed ();
        final double [] audio = new double [numFrames];
        for (int frame = 0; frame < numFrames; frame++)
        {
            int sum = 0;
            for (int channel = 0; channel < numChannels; channel++)
            {
                final int offset = (frame * numChannels + channel) * 2;
                sum += (short) (wavData[offset] & 0xFF | (wavData[offset + 1] & 0xFF) << 8);
            }
            audio[isReversed ? numFrames - 1 - frame : frame] = sum / (double) numChannels;
        }

        // The sampler de-emphasizes the audio when it plays it, so it is stored pre-emphasized;
        // very
        // bright audio is attenuated to stay inside the range of the converter
        final double peak = preemphasize (audio);
        final double maximum = EmuCompanding.expand (0x7F);
        final double attenuation = peak > maximum ? maximum / peak : 1;
        voice.audio = new byte [numFrames];
        for (int frame = 0; frame < numFrames; frame++)
            voice.audio[frame] = (byte) EmuCompanding.compand ((int) Math.round (audio[frame] * attenuation));

        // The audio was re-sampled to the rate of the sampler, so the loop moves with it. The
        // sampler plays the loop as the end of a voice, so the audio behind the loop is dropped
        final double rateRatio = Emulator2Constants.SAMPLE_RATE / (double) sourceRate;
        for (final ISampleLoop loop: zone.getLoops ())
            if (loop.getType () == LoopType.FORWARDS || loop.getType () == LoopType.ALTERNATING)
            {
                // The loop end is the last frame of the loop, the length counts its frames; the
                // loop of reversed audio is mirrored with it. The length is scaled as a length:
                // rounding start and end separately can make it a frame longer or shorter, which
                // detunes a short loop against the audio in front of it
                final int sourceStart = (int) Math.round (loop.getStart () * rateRatio);
                final int sourceEnd = sourceStart + (int) Math.round ((loop.getEnd () - loop.getStart () + 1) * rateRatio) - 1;
                final int loopEnd = Math.clamp (isReversed ? numFrames - 1 - sourceStart : sourceEnd, 0, numFrames - 1);
                final int loopStart = Math.clamp (isReversed ? numFrames - 1 - sourceEnd : sourceStart, 0, Math.max (0, loopEnd + 1 - MINIMUM_LOOP_LENGTH));
                if (loopEnd + 1 - loopStart >= MINIMUM_LOOP_LENGTH)
                {
                    voice.hasLoop = true;
                    voice.alternating = loop.getType () == LoopType.ALTERNATING;
                    voice.loopInRelease = !loop.isLoopUntilRelease ();
                    voice.loopStart = loopStart;
                    voice.loopLength = loopEnd + 1 - loopStart;
                    voice.audio = Arrays.copyOf (voice.audio, loopEnd + 1);
                }
                break;
            }

        // Like the voices of the factory disks the audio starts with 2 blank frames, which the
        // sampler plays as well but which EMXP takes for padding and leaves out when it reads a
        // voice
        final byte [] audioWithBlankFrames = new byte [Emulator2Constants.VOICE_BLANK_FRAMES + voice.audio.length];
        System.arraycopy (voice.audio, 0, audioWithBlankFrames, Emulator2Constants.VOICE_BLANK_FRAMES, voice.audio.length);
        voice.audio = audioWithBlankFrames;
        if (voice.hasLoop)
            voice.loopStart += Emulator2Constants.VOICE_BLANK_FRAMES;
        return voice;
    }


    /**
     * Convert the LFO modulators of a zone into the LFO of a voice. The voice has one LFO for its
     * three routings, therefore its rate and delay are taken from the first active routing. A
     * routing which only the modulation wheel dials in keeps the amount 0 and stays enabled for the
     * real-time control; the others are exempted from it, since the wheel would add a modulation to
     * them which the zone does not have.
     *
     * @param zone The zone
     * @param voice The voice to fill
     */
    private static void convertLfo (final ISampleZone zone, final Voice voice)
    {
        final ILfoModulator pitchLfo = zone.getPitchLfoModulator ();
        final ILfoModulator levelLfo = zone.getAmplitudeLfoModulator ();
        final ILfoModulator filterLfo = zone.getFilter ().map (IFilter::getCutoffLfoModulator).orElse (null);

        voice.realtimeEnable = Emulator2VoiceSettings.REALTIME_ENABLE_ALL;
        if (!isModWheelOnly (pitchLfo))
            voice.realtimeEnable &= ~Emulator2VoiceSettings.getRealtimeEnableFlag (Emulator2Constants.REALTIME_LFO_TO_PITCH);
        if (!isModWheelOnly (filterLfo))
            voice.realtimeEnable &= ~Emulator2VoiceSettings.getRealtimeEnableFlag (Emulator2Constants.REALTIME_LFO_TO_FILTER);
        if (!isModWheelOnly (levelLfo))
            voice.realtimeEnable &= ~Emulator2VoiceSettings.getRealtimeEnableFlag (Emulator2Constants.REALTIME_LFO_TO_LEVEL);

        final ILfoModulator source;
        if (pitchLfo.isActive ())
            source = pitchLfo;
        else if (levelLfo.isActive ())
            source = levelLfo;
        else if (filterLfo != null && filterLfo.isActive ())
            source = filterLfo;
        else
            return;

        final ILfo lfo = source.getSource ();
        if (lfo.getRate () > 0)
            voice.lfoRate = Emulator2VoiceSettings.lfoRateValue (lfo.getRate ());
        if (lfo.getDelay () > 0)
            voice.lfoDelay = Emulator2VoiceSettings.lfoDelayValue (lfo.getDelay ());
        // The sampler has no negative depths, a negative depth only shifts the phase
        voice.lfoToPitch = Emulator2VoiceSettings.lfoPitchIndex (Math.abs (pitchLfo.getDepth ()) * IEnvelope.MAX_ENVELOPE_DEPTH);
        voice.lfoToLevel = Emulator2VoiceSettings.lfoLevelIndex (Math.abs (levelLfo.getDepth ()) * ILfoModulator.MAX_VOLUME_DEPTH);
        if (filterLfo != null)
            voice.lfoToFilter = Emulator2VoiceSettings.lfoFilterIndex (Math.abs (filterLfo.getDepth ()) * IEnvelope.MAX_ENVELOPE_DEPTH);
    }


    /**
     * Check if only the modulation wheel dials in an LFO routing: it has a modulation wheel depth
     * but no depth of its own.
     *
     * @param modulator The LFO modulator, may be null
     * @return True if only the modulation wheel dials it in
     */
    private static boolean isModWheelOnly (final ILfoModulator modulator)
    {
        return modulator != null && modulator.getDepth () == 0 && modulator.getDepthModWheelModulator ().getDepth () != 0;
    }


    /**
     * Get the LFO routing which the right wheel of a preset controls: the first one in the order
     * pitch, filter and level which one of the voices of the preset leaves to the modulation wheel.
     * The wheel can only be assigned to one of them.
     *
     * @param preset The preset
     * @param builder The bank which is being built
     * @return The real-time destination, 0 if no voice leaves a routing to the modulation wheel
     */
    private static int getModWheelDestination (final Preset preset, final BankBuilder builder)
    {
        final int [] destinations =
        {
            Emulator2Constants.REALTIME_LFO_TO_PITCH,
            Emulator2Constants.REALTIME_LFO_TO_FILTER,
            Emulator2Constants.REALTIME_LFO_TO_LEVEL
        };
        for (final int destination: destinations)
            for (final KeyRange range: preset.ranges)
                if (isModWheelEnabled (builder, range.voice, destination) || isModWheelEnabled (builder, range.secondVoice, destination))
                    return destination;
        return 0;
    }


    /**
     * Check if a voice leaves an LFO routing to the modulation wheel.
     *
     * @param builder The bank which is being built
     * @param voiceNumber The 1-based voice number, 0 for none
     * @param destination The real-time destination of the routing
     * @return True if the voice enables the real-time control of the routing
     */
    private static boolean isModWheelEnabled (final BankBuilder builder, final int voiceNumber, final int destination)
    {
        return voiceNumber > 0 && (builder.voices.get (voiceNumber - 1).realtimeEnable & Emulator2VoiceSettings.getRealtimeEnableFlag (destination)) != 0;
    }


    /**
     * Write the bank into the image: the key maps of the first preset, the voice list, the voice
     * records, the preset records and the audio.
     *
     * @param image The disk image
     * @param builder The bank which was built
     * @return False if nothing fits onto the disk
     */
    private boolean writeBank (final byte [] image, final BankBuilder builder)
    {
        final int bank = Emulator2Constants.BANK_OFFSET;
        final List<Voice> voices = builder.voices;
        final List<Preset> presets = builder.presets;

        // The records: the voices, then the chain of presets with the length of the first one in
        // front of it
        final int recordsEnd = bank + Emulator2Constants.VOICE_TABLE + voices.size () * Emulator2Constants.VOICE_SIZE;
        int position = recordsEnd + 2;
        final int [] presetPositions = new int [presets.size ()];
        final byte [] [] presetRecords = new byte [presets.size ()] [];
        for (int index = 0; index < presets.size (); index++)
        {
            presetRecords[index] = createPresetRecord (presets.get (index));
            presetPositions[index] = position;
            position += presetRecords[index].length;
        }
        final int chainEnd = position;

        // The audio, one slot per voice which holds the audio up to the end of its loop and a
        // few padding bytes, directly behind the length word which ends the preset chain; the
        // memory which the sampler saves ends 0x9600 bytes before the end of its address space
        int samplePosition = chainEnd - bank;
        for (final Voice voice: voices)
        {
            final int slot = voice.getSlotSize ();
            final int available = Emulator2Constants.BANK_MEMORY_SIZE - samplePosition;
            if (slot > available)
            {
                final int frames = available - voice.getPadding ();
                if (frames < MINIMUM_FRAMES)
                {
                    this.notifier.logError ("IDS_EII_SAMPLE_MEMORY_FULL", voice.name);
                    voice.audio = new byte [0];
                    continue;
                }
                voice.truncate (frames);
                this.notifier.logError ("IDS_EII_SAMPLE_SHORTENED", voice.name, Integer.toString (frames), formatDouble (frames / (double) Emulator2Constants.SAMPLE_RATE, 2));
            }
            voice.start = samplePosition;
            System.arraycopy (voice.audio, 0, image, bank + samplePosition, voice.audio.length);
            samplePosition += voice.getSlotSize ();
        }

        for (int index = 0; index < voices.size (); index++)
            writeVoiceRecord (image, bank + Emulator2Constants.VOICE_TABLE + index * Emulator2Constants.VOICE_SIZE, index, voices.get (index));

        writeWord (image, recordsEnd, presetRecords[0].length);
        for (int index = 0; index < presets.size (); index++)
        {
            System.arraycopy (presetRecords[index], 0, image, presetPositions[index], presetRecords[index].length);
            // Each record ends with the length of the next one
            writeWord (image, presetPositions[index] + presetRecords[index].length - 2, index + 1 < presets.size () ? presetRecords[index + 1].length : 0);
        }

        // The first preset is the selected one: its record and the list of the voices of the bank
        Arrays.fill (image, bank, bank + Emulator2Constants.PRESET_NAME_LENGTH, (byte) ' ');
        System.arraycopy (presetRecords[0], 0, image, bank + Emulator2Constants.SELECTED_PRESET, Emulator2Constants.PRESET_ENTRIES_OFFSET);
        image[bank + Emulator2Constants.SELECTED_PRESET + Emulator2Constants.PRESET_ENTRIES_OFFSET] = 1;
        for (int index = 0; index < voices.size (); index++)
            image[bank + Emulator2Constants.VOICE_LIST + index] = (byte) (Emulator2Constants.VOICE_ID_BASE + index);

        // The directory of the presets holds the address of the length word in front of each
        // record: the one in front of the chain for the first preset, the end of the previous
        // record for the others
        for (int index = 0; index < presets.size (); index++)
            writeWord (image, bank + Emulator2Constants.PRESET_DIRECTORY + 2 * index, Emulator2Constants.BANK_ADDRESS + presetPositions[index] - 2 - bank);

        // The memory management of the sampler: the start and the end of the preset chain, the end
        // of the used sample memory and the end of the whole sample memory
        writeWord (image, bank + Emulator2Constants.CHAIN_START, Emulator2Constants.BANK_ADDRESS + recordsEnd - bank);
        writeWord (image, bank + Emulator2Constants.CHAIN_END, Emulator2Constants.BANK_ADDRESS + chainEnd - 2 - bank);
        writeAddress (image, bank + Emulator2Constants.SAMPLE_MEMORY_END, Emulator2Constants.BANK_ADDRESS + samplePosition);
        writeAddress (image, bank + Emulator2Constants.SAMPLE_MEMORY_TOP, Emulator2Constants.MEMORY_SIZE);

        writeKeyMaps (image, bank, presets.get (0));
        return true;
    }


    /**
     * Write the expanded key maps of the selected preset: for every key its voice number, the
     * identifier of the voice, the transposition, the level and the marker of the start of a range,
     * in the eleven tables which the sampler keeps for its playing state.
     *
     * @param image The disk image
     * @param bank The position of the bank in the image
     * @param preset The selected preset
     */
    private static void writeKeyMaps (final byte [] image, final int bank, final Preset preset)
    {
        final int tableSize = Emulator2Constants.NUM_KEYS;
        final int transposeCopy = bank + Emulator2Constants.KEY_MAP_TRANSPOSE + 3 * tableSize;
        final int level = bank + Emulator2Constants.KEY_MAP_TRANSPOSE + 4 * tableSize;
        final int secondLevel = bank + Emulator2Constants.KEY_MAP_TRANSPOSE + 5 * tableSize;
        final int rangeStart = bank + Emulator2Constants.KEY_MAP_TRANSPOSE + 7 * tableSize;
        Arrays.fill (image, rangeStart, rangeStart + tableSize, (byte) 0x0F);
        for (final KeyRange range: preset.ranges)
            for (int key = range.firstKey; key < range.firstKey + range.numKeys; key++)
            {
                final int offset = key - range.firstKey;
                image[bank + Emulator2Constants.KEY_MAP_VOICE_NUMBER + key] = (byte) range.voice;
                image[bank + Emulator2Constants.KEY_MAP_VOICE_ID + key] = (byte) (range.voice > 0 ? Emulator2Constants.VOICE_ID_BASE + range.voice - 1 : 0);
                final int transpose = Math.min (range.transpose + offset, 0xFF);
                image[bank + Emulator2Constants.KEY_MAP_TRANSPOSE + key] = (byte) transpose;
                image[transposeCopy + key] = (byte) transpose;
                image[level + key] = (byte) (range.voice > 0 ? RANGE_LEVEL : 0);
                image[secondLevel + key] = (byte) (range.secondVoice > 0 ? RANGE_LEVEL : 0);
                image[bank + Emulator2Constants.KEY_MAP_FLAGS + key] = (byte) getNonTransposeFlags (range);
                if (offset == 0)
                    image[rangeStart + key] = 0;
            }
    }


    /**
     * Create the record of a preset: the header, the name, the parameters, one entry per key range,
     * the end marker and the room for the length of the next record.
     *
     * @param preset The preset
     * @return The record
     */
    private static byte [] createPresetRecord (final Preset preset)
    {
        int size = Emulator2Constants.PRESET_ENTRIES_OFFSET + Emulator2Constants.ENTRY_END_SIZE + 2;
        KeyRange previous = null;
        for (final KeyRange range: preset.ranges)
        {
            size += Emulator2Constants.ENTRY_SIZE + (getEntryMode (range, previous) == Emulator2Constants.ENTRY_MODE_DUAL ? Emulator2Constants.ENTRY_SECONDARY_SIZE : 0);
            previous = range;
        }

        final byte [] presetRecord = new byte [size];
        System.arraycopy (PRESET_HEADER, 0, presetRecord, 0, PRESET_HEADER.length);
        presetRecord[Emulator2Constants.PRESET_REALTIME + Emulator2Constants.REALTIME_RIGHT_WHEEL - 1] = (byte) preset.modWheelDestination;
        final byte [] name = pad (preset.name, Emulator2Constants.PRESET_NAME_LENGTH);
        System.arraycopy (name, 0, presetRecord, Emulator2Constants.PRESET_NAME_OFFSET, Emulator2Constants.PRESET_NAME_LENGTH);
        System.arraycopy (PRESET_PARAMETERS, 0, presetRecord, Emulator2Constants.PRESET_NAME_OFFSET + Emulator2Constants.PRESET_NAME_LENGTH, PRESET_PARAMETERS.length);

        int position = Emulator2Constants.PRESET_ENTRIES_OFFSET;
        previous = null;
        for (final KeyRange range: preset.ranges)
        {
            final int mode = getEntryMode (range, previous);
            previous = range;
            presetRecord[position] = (byte) (mode << Emulator2Constants.ENTRY_MODE_SHIFT | range.numKeys);
            presetRecord[position + Emulator2Constants.ENTRY_FLAGS] = (byte) (ENTRY_FLAGS_DEFAULT | getNonTransposeFlags (range));
            presetRecord[position + Emulator2Constants.ENTRY_VOICE] = (byte) range.voice;
            presetRecord[position + Emulator2Constants.ENTRY_TRANSPOSE] = (byte) range.transpose;
            presetRecord[position + Emulator2Constants.ENTRY_LEVEL] = (byte) (range.voice > 0 ? RANGE_LEVEL : 0);
            position += Emulator2Constants.ENTRY_SIZE;
            if (mode == Emulator2Constants.ENTRY_MODE_DUAL)
            {
                presetRecord[position] = (byte) range.secondVoice;
                presetRecord[position + 1] = (byte) range.secondTranspose;
                presetRecord[position + 2] = (byte) (range.secondVoice > 0 ? RANGE_LEVEL : 0);
                position += Emulator2Constants.ENTRY_SECONDARY_SIZE;
            }
        }
        // The end marker: an entry of no keys at the key behind the keyboard
        presetRecord[position + 1] = (byte) Emulator2Constants.NUM_KEYS;
        return presetRecord;
    }


    /**
     * Pre-emphasize audio, the inverse of the de-emphasis of the sampler.
     *
     * @param audio The audio, which is replaced by the pre-emphasized one
     * @return The largest magnitude of the pre-emphasized audio
     */
    private static double preemphasize (final double [] audio)
    {
        double previous = 0;
        double peak = 0;
        for (int i = 0; i < audio.length; i++)
        {
            final double value = audio[i];
            audio[i] = (value - Emulator2Constants.DEEMPHASIS_POLE * previous) / Emulator2Constants.DEEMPHASIS_GAIN;
            previous = value;
            peak = Math.max (peak, Math.abs (audio[i]));
        }
        return peak;
    }


    /**
     * Get the mode of the entry of a key range. An entry sets the first voice (mode 2), the second
     * voice (mode 1) or both (mode 3); a voice which it does not set continues from the previous
     * entry. Every entry therefore sets the first voice - none for a range without one - and also
     * the second voice if the range or the previous one plays a second voice.
     *
     * @param range The key range
     * @param previous The previous key range, null for the first one
     * @return The mode
     */
    private static int getEntryMode (final KeyRange range, final KeyRange previous)
    {
        return range.secondVoice > 0 || previous != null && previous.secondVoice > 0 ? Emulator2Constants.ENTRY_MODE_DUAL : Emulator2Constants.ENTRY_MODE_FIRST;
    }


    /**
     * Get the flags of the non-transpose mode of a key range.
     *
     * @param range The key range
     * @return The flags
     */
    private static int getNonTransposeFlags (final KeyRange range)
    {
        int flags = 0;
        if (range.nonTranspose && range.voice > 0)
            flags |= Emulator2Constants.ENTRY_NON_TRANSPOSE;
        if (range.secondNonTranspose && range.secondVoice > 0)
            flags |= Emulator2Constants.ENTRY_NON_TRANSPOSE_2;
        return flags;
    }


    /**
     * Write a voice record: the template of the factory library with the envelopes and the filter
     * of the voice, the name, the addresses of the audio and the loop, the loop flag and the
     * pointers of the record.
     *
     * @param image The disk image
     * @param voiceRecord The position of the record
     * @param index The index of the record
     * @param voice The voice
     */
    private static void writeVoiceRecord (final byte [] image, final int voiceRecord, final int index, final Voice voice)
    {
        System.arraycopy (voice.settings, 0, image, voiceRecord, Emulator2Constants.VOICE_SIZE);
        for (final int pointer: VOICE_POINTER_BYTES)
            image[voiceRecord + pointer] = (byte) (VOICE_RECORD_ADDRESS + index * Emulator2Constants.VOICE_SIZE >> 8);

        final byte [] name = pad (voice.name, Emulator2Constants.VOICE_NAME_LENGTH);
        System.arraycopy (name, 0, image, voiceRecord + Emulator2Constants.VOICE_NAME, Emulator2Constants.VOICE_NAME_LENGTH);

        // The fine tuning and the level table: its 16 entries run from the level at the highest
        // velocity down to the level at the lowest one - linearly, which is how the sampler fills
        // them (2,935 of 2,935 factory voices with a velocity range). A gain above 0 dB cannot be
        // stored, nor a voice which gets louder the softer it is played
        image[voiceRecord + Emulator2VoiceSettings.FINE_TUNE] = (byte) Math.clamp (Math.round (voice.tuning * 64), -128, 127);
        final int level = Emulator2VoiceSettings.attenuationValue (Math.max (0, -voice.gain));
        final int lowestLevel = Math.clamp (level - (long) Emulator2VoiceSettings.velocityLevelRange (Math.max (0, voice.velocityDepth) * Emulator2VoiceSettings.MAX_LEVEL_DEPTH_DB), 0, 255);
        for (int i = 0; i < 16; i++)
            image[voiceRecord + Emulator2VoiceSettings.LEVEL_TABLE + i] = (byte) Math.round (level + (lowestLevel - level) * i / 15.0);

        // The LFO and the real-time control destinations which are enabled for the voice; the top
        // bit of the flags belongs to the filter envelope
        image[voiceRecord + Emulator2VoiceSettings.LFO_RATE] = (byte) voice.lfoRate;
        image[voiceRecord + Emulator2VoiceSettings.LFO_DELAY] = (byte) voice.lfoDelay;
        Emulator2VoiceSettings.writeLfoTableIndex (image, voiceRecord + Emulator2VoiceSettings.LFO_TO_PITCH, voice.lfoToPitch);
        Emulator2VoiceSettings.writeLfoTableIndex (image, voiceRecord + Emulator2VoiceSettings.LFO_TO_FILTER, voice.lfoToFilter);
        Emulator2VoiceSettings.writeLfoTableIndex (image, voiceRecord + Emulator2VoiceSettings.LFO_TO_LEVEL, voice.lfoToLevel);
        image[voiceRecord + Emulator2VoiceSettings.FLAGS] = (byte) (voice.settings[Emulator2VoiceSettings.FLAGS] & ~Emulator2VoiceSettings.REALTIME_ENABLE_ALL | voice.realtimeEnable);

        // The audio in front of the loop plays once, the loop repeats; a voice without a loop is
        // written as the factory library holds it: all of its audio in front of a loop of length 1.
        // The counters of an alternating loop count from a different base
        final int attack = voice.hasLoop ? voice.loopStart : voice.audio.length;
        final int loopLength = voice.hasLoop ? voice.loopLength : Emulator2Constants.VOICE_NO_LOOP_LENGTH;
        final int start = Emulator2Constants.BANK_ADDRESS + voice.start;
        final int loopStart = start + attack;
        final int slot = voice.getSlotSize ();
        final boolean alternating = voice.hasLoop && voice.alternating;
        final int loopCounterBase = alternating ? Emulator2Constants.VOICE_COUNTER_BASE_ALT : Emulator2Constants.VOICE_COUNTER_BASE;
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_START_MINUS_ONE, start - 1);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_COUNTER_LENGTH, Emulator2Constants.VOICE_COUNTER_BASE - attack);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_COUNTER_END, loopStart - 1);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_COUNTER_LOOP, loopCounterBase - loopLength);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_COUNTER_LOOP_2, loopCounterBase - loopLength);
        int flags = voice.loopInRelease ? Emulator2Constants.VOICE_FLAG_LOOP_IN_REL : 0;
        if (voice.hasLoop)
            flags |= Emulator2Constants.VOICE_FLAG_LOOP | (alternating ? Emulator2Constants.VOICE_FLAG_ALTERNATING : 0);
        image[voiceRecord + Emulator2Constants.VOICE_FLAGS] = (byte) flags;
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_REGION_START, start);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_SLOT_SIZE, slot);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_LOOP_START, loopStart);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_LOOP_LENGTH, loopLength);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_PLAY_START, start);
        writeAddress (image, voiceRecord + Emulator2Constants.VOICE_PLAY_LENGTH, slot);
    }


    /**
     * Pad a name to a fixed length with spaces, keeping only ASCII characters.
     *
     * @param text The name
     * @param length The length
     * @return The padded name
     */
    private static byte [] pad (final String text, final int length)
    {
        final byte [] result = new byte [length];
        Arrays.fill (result, (byte) ' ');
        final byte [] bytes = text.getBytes (StandardCharsets.US_ASCII);
        for (int i = 0; i < Math.min (length, bytes.length); i++)
            result[i] = bytes[i] >= 0x20 && bytes[i] < 0x7F ? bytes[i] : (byte) ' ';
        return result;
    }


    /**
     * Write a 24 bit little-endian value.
     *
     * @param image The disk image
     * @param offset The position of the value
     * @param value The value
     */
    private static void writeAddress (final byte [] image, final int offset, final int value)
    {
        image[offset] = (byte) (value & 0xFF);
        image[offset + 1] = (byte) (value >> 8 & 0xFF);
        image[offset + 2] = (byte) (value >> 16 & 0xFF);
    }


    /**
     * Write a 16 bit little-endian value.
     *
     * @param image The disk image
     * @param offset The position of the value
     * @param value The value
     */
    private static void writeWord (final byte [] image, final int offset, final int value)
    {
        image[offset] = (byte) (value & 0xFF);
        image[offset + 1] = (byte) (value >> 8 & 0xFF);
    }


    /** A voice of the bank which is being built. */
    private static class Voice
    {
        String  name;
        /** The audio up to the end of the loop. */
        byte [] audio;
        /** The position of the audio in the bank. */
        int     start;
        boolean hasLoop;
        int     loopStart;
        int     loopLength;
        /** The loop plays forwards and backwards. */
        boolean alternating;
        /**
         * The loop keeps repeating in the release, which is how the factory library sets its
         * voices.
         */
        boolean loopInRelease  = true;
        /** The fine tuning in semitones. */
        double  tuning;
        /** The level in decibels. */
        double  gain;
        /** The depth of the velocity to level modulation, 0 to 1. */
        double  velocityDepth;
        /** The LFO rate and delay values, the ones of the template by default. */
        int     lfoRate        = VOICE_TEMPLATE[Emulator2VoiceSettings.LFO_RATE];
        int     lfoDelay       = VOICE_TEMPLATE[Emulator2VoiceSettings.LFO_DELAY];
        /** The indices into the LFO depth tables. */
        int     lfoToPitch;
        int     lfoToFilter;
        int     lfoToLevel;
        /** The flags which enable the real-time control destinations for the voice. */
        int     realtimeEnable = Emulator2VoiceSettings.REALTIME_ENABLE_ALL;
        /** The voice record: the template with the envelopes and the filter of the zone. */
        byte [] settings;


        /**
         * Get the bytes which the slot of the voice holds behind its audio.
         *
         * @return The number of bytes
         */
        int getPadding ()
        {
            return this.hasLoop ? Emulator2Constants.VOICE_SLOT_PADDING : Emulator2Constants.VOICE_UNLOOPED_PADDING;
        }


        /**
         * Get the size of the memory slot of the voice: its audio and the padding.
         *
         * @return The size in bytes
         */
        int getSlotSize ()
        {
            return this.audio.length + this.getPadding ();
        }


        /**
         * Shorten the audio.
         *
         * @param numFrames The new number of frames
         */
        void truncate (final int numFrames)
        {
            this.audio = Arrays.copyOf (this.audio, numFrames);
            if (this.hasLoop && this.loopStart + this.loopLength > numFrames)
            {
                this.loopLength = numFrames - this.loopStart;
                if (this.loopLength < MINIMUM_LOOP_LENGTH)
                {
                    this.hasLoop = false;
                    this.loopStart = 0;
                    this.loopLength = 0;
                }
            }
        }
    }


    /** A range of keys of a preset which plays one or two voices. */
    private static class KeyRange
    {
        int     firstKey;
        int     numKeys;
        int     voice;
        int     transpose;
        boolean nonTranspose;
        int     secondVoice;
        int     secondTranspose;
        boolean secondNonTranspose;
    }


    /** A preset of the bank which is being built. */
    private static class Preset
    {
        String               name                = "";
        final List<KeyRange> ranges              = new ArrayList<> ();
        /** The real-time destination which the right wheel (the modulation wheel) controls. */
        int                  modWheelDestination = 0;
    }


    /** The bank which is being built. */
    private static class BankBuilder
    {
        final List<Voice>          voices                = new ArrayList<> ();
        final List<Preset>         presets               = new ArrayList<> ();
        final Map<Object, Integer> voiceNumbersByContent = new HashMap<> ();
    }
}
