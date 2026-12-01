// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.emu.emulator2;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.hfe.EmuFmDisk;
import de.mossgrabers.convertwithmoss.format.emu.EmuCompanding;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Detects and reads the sound banks of the E-mu Emulator II. A bank is stored in the second part of
 * a floppy disk, which is read either from a raw sector image (IMG, EMUIIFD) or from a HxC floppy
 * emulator image (HFE) - the Emulator II writes a FM track format which no PC floppy controller can
 * read, so an image is the only way to get such a disk onto a computer. A bank file (EII) holds the
 * bank memory alone, as the Sound Designer software of the eighties received it from the sampler
 * and as EMXP writes it and Arturia's Emulator II V reads it.
 * <p>
 * A bank holds up to 100 voices - a sample with its loop and its settings - and up to 100 presets,
 * each of which assigns a voice, a transposition and optionally a second voice to ranges of the 61
 * keys. Every preset becomes one multi-sample: the key ranges give the zones with their root keys,
 * each voice contributes its name, its loop and its audio, which is expanded from the companded
 * bytes the sampler feeds to its AM6072 DAC, and the second voices of the ranges become a second
 * group. See documentation/design/EMULATOR2_FORMAT.md.
 *
 * @author Jürgen Moßgraber
 */
public class Emulator2Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String ENDING_HFE             = ".hfe";
    private static final String ENDING_BANK            = ".eii";
    /** A bank file holds at least the key maps and one voice record. */
    private static final int    MINIMUM_BANK_SIZE      = Emulator2Constants.VOICE_TABLE + Emulator2Constants.VOICE_SIZE;
    /** How far into a bank file the first voice records are searched for. */
    private static final int    BANK_SEARCH_LIMIT      = 0x2000;
    /**
     * The bytes in front of the last byte of the header of a preset record are small values: the
     * factory and community libraries hold 0 to 6 there, e.g. 01 04 00 00 00 00 02 03.
     */
    private static final int    PRESET_HEADER_MAX_BYTE = 0x0F;
    /** The memory page of the first voice record. */
    private static final int    FIRST_VOICE_PAGE       = Emulator2Constants.BANK_ADDRESS + Emulator2Constants.VOICE_TABLE >> 8;
    /**
     * The characters 0x80 to 0xFF of the names: the Sound Designer software of the Macintosh wrote
     * them in its Mac Roman encoding, e.g. the copyright sign of the presets which sign a library.
     */
    private static final String MAC_ROMAN_UPPER_HALF   = "\u00C4\u00C5\u00C7\u00C9\u00D1\u00D6\u00DC\u00E1\u00E0\u00E2\u00E4\u00E3\u00E5\u00E7\u00E9\u00E8\u00EA\u00EB\u00ED\u00EC\u00EE\u00EF\u00F1\u00F3\u00F2\u00F4\u00F6\u00F5\u00FA\u00F9\u00FB\u00FC\u2020\u00B0\u00A2\u00A3\u00A7\u2022\u00B6\u00DF\u00AE\u00A9\u2122\u00B4\u00A8\u2260\u00C6\u00D8\u221E\u00B1\u2264\u2265\u00A5\u00B5\u2202\u2211\u220F\u03C0\u222B\u00AA\u00BA\u03A9\u00E6\u00F8\u00BF\u00A1\u00AC\u221A\u0192\u2248\u2206\u00AB\u00BB\u2026 \u00C0\u00C3\u00D5\u0152\u0153\u2013\u2014\u201C\u201D\u2018\u2019\u00F7\u25CA\u00FF\u0178\u2044\u20AC\u2039\u203A\uFB01\uFB02\u2021\u00B7\u201A\u201E\u2030\u00C2\u00CA\u00C1\u00CB\u00C8\u00CD\u00CE\u00CF\u00CC\u00D3\u00D4 \u00D2\u00DA\u00DB\u00D9\u0131\u02C6\u02DC\u00AF\u02D8\u02D9\u02DA\u00B8\u02DD\u02DB\u02C7";


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Emulator2Detector (final INotifier notifier)
    {
        super ("E-mu Emulator II", "EII", notifier, new MetadataSettingsUI ("EII"), ".img", ".emuiifd", ".eii", ENDING_HFE);
    }


    /** {@inheritDoc} */
    @Override
    public List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final Optional<BankImage> image = this.readImage (sourceFile);
            // Images of other formats are silently ignored, they belong to other detectors
            if (image.isEmpty ())
                return Collections.emptyList ();
            return this.parseBank (sourceFile, image.get ());
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Get the bank of a file: the raw sector image of a disk, decoded from a HFE container if
     * necessary, or a bank file, which holds the bank memory alone.
     *
     * @param sourceFile The file to read
     * @return The image and the position of the bank in it, or empty if the file is not an Emulator
     *         II disk
     * @throws IOException Could not read the file
     */
    private Optional<BankImage> readImage (final File sourceFile) throws IOException
    {
        final String name = sourceFile.getName ().toLowerCase (Locale.US);
        if (name.endsWith (ENDING_HFE))
        {
            final Optional<byte []> image = EmuFmDisk.readImage (this.notifier, sourceFile, Emulator2Constants.CYLINDERS, Emulator2Constants.HEADS);
            return image.isEmpty () ? Optional.empty () : Optional.of (new BankImage (image.get (), Emulator2Constants.BANK_OFFSET));
        }

        final long length = sourceFile.length ();
        if (length == Emulator2Constants.IMAGE_SIZE)
            return Optional.of (new BankImage (Files.readAllBytes (sourceFile.toPath ()), Emulator2Constants.BANK_OFFSET));

        // A bank file holds the bank memory without the operating system; the ones which the
        // Sound Designer software wrote are one byte short of the memory size
        if (name.endsWith (ENDING_BANK))
        {
            if (length < MINIMUM_BANK_SIZE || length > Emulator2Constants.IMAGE_SIZE)
                throw new IOException (Functions.getMessage ("IDS_EMU_UNEXPECTED_IMAGE_SIZE", Integer.toString (Emulator2Constants.BANK_MEMORY_SIZE), Long.toString (length)));
            final byte [] image = Files.readAllBytes (sourceFile.toPath ());
            return Optional.of (new BankImage (image, findBankOffset (image)));
        }

        // An IMG file of another size belongs to another format
        if (name.endsWith (".img"))
            return Optional.empty ();
        throw new IOException (Functions.getMessage ("IDS_EMU_UNEXPECTED_IMAGE_SIZE", Integer.toString (Emulator2Constants.IMAGE_SIZE), Long.toString (length)));
    }


    /**
     * Find where the bank starts in a bank file. The voice records point into themselves with their
     * memory address, whose high byte is the page of the record - 0x9B for the first record, one
     * more for each further one - so every record which is found tells where the bank begins, and a
     * file with a header in front of the bank is read all the same.
     *
     * @param image The bank file
     * @return The position of the bank in the file, 0 if no voice record is found
     */
    private static int findBankOffset (final byte [] image)
    {
        final Map<Integer, Integer> votes = new HashMap<> ();
        for (int position = 0; position < BANK_SEARCH_LIMIT && position + Emulator2Constants.VOICE_SIZE <= image.length; position++)
        {
            if ((image[position] & 0xFF) != Emulator2Constants.VOICE_TAG_1 || (image[position + 1] & 0xFF) != Emulator2Constants.VOICE_TAG_2)
                continue;
            final int page = image[position + Emulator2Constants.VOICE_POINTER_PAGE] & 0xFF;
            if (page < FIRST_VOICE_PAGE || page != (image[position + Emulator2Constants.VOICE_POINTER_PAGE_2] & 0xFF))
                continue;
            final int offset = position - (Emulator2Constants.VOICE_TABLE + (page - FIRST_VOICE_PAGE) * Emulator2Constants.VOICE_SIZE);
            if (offset >= 0)
                votes.merge (Integer.valueOf (offset), Integer.valueOf (1), Integer::sum);
        }
        return votes.entrySet ().stream ().max (Map.Entry.comparingByValue ()).map (Map.Entry::getKey).orElse (Integer.valueOf (0)).intValue ();
    }


    /**
     * Parse a bank into one multi-sample per preset.
     *
     * @param sourceFile The file the image came from
     * @param image The image and the position of the bank in it
     * @return The multi-samples
     */
    private List<IMultisampleSource> parseBank (final File sourceFile, final BankImage image)
    {
        final Bank bank = new Bank (image.image, image.bankOffset);
        if (bank.voices.isEmpty ())
        {
            this.notifier.logError ("IDS_EII_NO_VOICES", sourceFile.getName ());
            return Collections.emptyList ();
        }

        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        for (final Preset preset: bank.presets)
        {
            final Optional<IMultisampleSource> multisampleSource = this.createMultisample (sourceFile, bank, preset);
            if (multisampleSource.isPresent ())
                multisampleSources.add (multisampleSource.get ());
        }

        // A bank whose preset list cannot be read still has the key map of the selected preset
        if (multisampleSources.isEmpty ())
        {
            final Preset selected = bank.readSelectedPreset ();
            if (selected != null)
            {
                final Optional<IMultisampleSource> multisampleSource = this.createMultisample (sourceFile, bank, selected);
                if (multisampleSource.isPresent ())
                    multisampleSources.add (multisampleSource.get ());
            }
        }

        // The sampler saves its bank memory and not the whole of its address space, so a voice
        // which was sampled into the memory behind it lost that part - which matters for the
        // voices the presets play, not for records which no preset refers to any more
        final long truncatedVoices = bank.voices.stream ().filter (voice -> voice.used && voice.truncated).count ();
        if (truncatedVoices > 0)
            this.notifier.log ("IDS_EII_INCOMPLETE_BANK", sourceFile.getName (), Long.toString (truncatedVoices), Integer.toString (Emulator2Constants.BANK_MEMORY_SIZE));
        if (multisampleSources.isEmpty ())
            this.notifier.logError ("IDS_EII_NO_PRESETS", sourceFile.getName ());
        return multisampleSources;
    }


    /**
     * Create the multi-sample of a preset.
     *
     * @param sourceFile The file the image came from
     * @param bank The bank
     * @param preset The preset
     * @return The multi-sample or empty if the preset plays no voice
     */
    private Optional<IMultisampleSource> createMultisample (final File sourceFile, final Bank bank, final Preset preset)
    {
        final List<IGroup> groups = new ArrayList<> ();
        for (int layer = 0; layer < 2; layer++)
        {
            final IGroup group = new DefaultGroup ("Layer " + (layer + 1));
            for (final KeyRange range: preset.ranges)
            {
                final int voiceNumber = layer == 0 ? range.voice : range.secondVoice;
                final int transpose = layer == 0 ? range.transpose : range.secondTranspose;
                final Voice voice = bank.getVoice (voiceNumber);
                if (voice == null)
                    continue;
                voice.used = true;
                final ISampleData sampleData = bank.getSampleData (voice);
                if (sampleData == null)
                    continue;

                final ISampleZone zone = new DefaultSampleZone (voice.name, Emulator2Constants.LOWEST_KEY + range.firstKey, Emulator2Constants.LOWEST_KEY + range.firstKey + range.numKeys - 1);
                // The transposition tells how far the first key of the range is from the pitch the
                // voice was recorded at
                zone.setKeyRoot (Emulator2Constants.LOWEST_KEY + range.firstKey + Emulator2Constants.TRANSPOSE_UNITY - transpose);
                zone.setSampleData (sampleData);
                Emulator2VoiceSettings.apply (zone, voice.voiceRecord, preset.modWheelDestination);
                zone.setGain (zone.getGain () + voice.gainCorrection);
                // In the non-transpose mode every key of the range plays the recorded pitch
                if (layer == 0 ? range.nonTranspose : range.secondNonTranspose)
                    zone.setKeyTracking (0);
                zone.setReversed (voice.backwards);
                if (voice.hasLoop)
                {
                    final ISampleLoop loop = new DefaultSampleLoop ();
                    loop.setType (voice.alternating ? LoopType.ALTERNATING : LoopType.FORWARDS);
                    loop.setStart (voice.loopStart);
                    // The length counts the frames of the loop, the end of the model is its last
                    // one
                    loop.setEnd (voice.loopStart + voice.loopLength - 1);
                    loop.setLoopUntilRelease (!voice.loopInRelease);
                    zone.addLoop (loop);
                }
                group.addSampleZone (zone);
            }
            if (!group.getSampleZones ().isEmpty ())
                groups.add (group);
        }
        if (groups.isEmpty ())
            return Optional.empty ();

        final String name = preset.name.isBlank () ? FileUtils.getNameWithoutType (sourceFile) : preset.name;
        return Optional.of (this.createMultisampleSource (sourceFile, name, groups));
    }


    /**
     * Expand the companded bytes of a voice into 16 bit audio and de-emphasize it like the sampler
     * does. The de-emphasis raises the low frequencies, so the audio of a few voices (e.g. drums
     * with a strong low thump) gets too loud for 16 bit; it is attenuated to fit and the voice
     * keeps the attenuation, which the gain of its zones compensates.
     *
     * @param image The raw sector image
     * @param offset The position of the audio in the image
     * @param voice The voice
     * @return The sample data
     */
    private static InMemorySampleData createSampleData (final byte [] image, final int offset, final Voice voice)
    {
        final int numFrames = voice.numFrames;
        final double [] audio = new double [numFrames];
        for (int i = 0; i < numFrames; i++)
            audio[i] = EmuCompanding.expand (image[offset + i]);
        final double peak = deemphasize (audio, voice.backwards);
        final double attenuation = peak > Short.MAX_VALUE ? Short.MAX_VALUE / peak : 1;
        voice.gainCorrection = -20 * Math.log10 (attenuation);

        final byte [] pcm = new byte [numFrames * 2];
        for (int i = 0; i < numFrames; i++)
        {
            final int value = (int) Math.round (audio[i] * attenuation);
            pcm[i * 2] = (byte) (value & 0xFF);
            pcm[i * 2 + 1] = (byte) (value >> 8 & 0xFF);
        }
        return new InMemorySampleData (new DefaultAudioMetadata (1, Emulator2Constants.SAMPLE_RATE, 16, numFrames), pcm);
    }


    /**
     * De-emphasize audio in the order in which the sampler plays it: from the end for a voice which
     * plays backwards.
     *
     * @param audio The expanded audio, which is replaced by the de-emphasized one
     * @param backwards True if the voice plays backwards
     * @return The largest magnitude of the de-emphasized audio
     */
    private static double deemphasize (final double [] audio, final boolean backwards)
    {
        double value = 0;
        double peak = 0;
        for (int i = 0; i < audio.length; i++)
        {
            final int index = backwards ? audio.length - 1 - i : i;
            value = Emulator2Constants.DEEMPHASIS_POLE * value + Emulator2Constants.DEEMPHASIS_GAIN * audio[index];
            audio[index] = value;
            peak = Math.max (peak, Math.abs (value));
        }
        return peak;
    }


    /**
     * Read a 24 bit little-endian value, e.g. an address.
     *
     * @param image The raw sector image
     * @param offset The position of the address
     * @return The address
     */
    private static int readAddress (final byte [] image, final int offset)
    {
        if (offset < 0 || offset + 2 >= image.length)
            return -1;
        return (image[offset] & 0xFF) | (image[offset + 1] & 0xFF) << 8 | (image[offset + 2] & 0xFF) << 16;
    }


    /**
     * Read a 16 bit little-endian value.
     *
     * @param image The raw sector image
     * @param offset The position of the value
     * @return The value or -1 if the position is outside of the image
     */
    private static int readWord (final byte [] image, final int offset)
    {
        if (offset < 0 || offset + 1 >= image.length)
            return -1;
        return (image[offset] & 0xFF) | (image[offset + 1] & 0xFF) << 8;
    }


    /**
     * Read one of the fixed length names of the bank. A name is ASCII, but some names of the
     * libraries hold the characters of the Macintosh software which wrote them - a copyright sign -
     * or end with a stray control character, which is dropped.
     *
     * @param image The raw sector image
     * @param offset The position of the name
     * @param length The length of the name
     * @return The name, empty if the field holds no text
     */
    private static String readName (final byte [] image, final int offset, final int length)
    {
        if (offset < 0 || offset + length > image.length)
            return "";
        final StringBuilder name = new StringBuilder ();
        for (int i = 0; i < length; i++)
        {
            final int c = image[offset + i] & 0xFF;
            if (c >= 0x80)
                name.append (MAC_ROMAN_UPPER_HALF.charAt (c - 0x80));
            else
                name.append (c < 0x20 || c == 0x7F ? ' ' : (char) c);
        }
        return name.toString ().trim ();
    }


    /** A voice of the bank: a sample with its loop. */
    private static class Voice
    {
        String  name;
        /** The position of the start of the playback in the bank. */
        int     start;
        /** The number of frames the voice plays, up to the end of its loop. */
        int     numFrames;
        boolean hasLoop;
        /** The start of the loop relative to the playback start. */
        int     loopStart;
        int     loopLength;
        /** The loop plays forwards and backwards. */
        boolean alternating;
        /** The loop keeps repeating in the release. */
        boolean loopInRelease;
        /** The voice plays backwards. */
        boolean backwards;
        /** The audio reaches beyond the bank memory which the sampler saves. */
        boolean truncated;
        /** A preset plays the voice. */
        boolean used;
        /** The voice record, for its settings. */
        byte [] voiceRecord;
        /** The gain in dB which compensates the attenuation of the audio after its de-emphasis. */
        double  gainCorrection;
    }


    /** An image and the position of the bank in it. */
    private static class BankImage
    {
        final byte [] image;
        final int     bankOffset;


        /**
         * Constructor.
         *
         * @param image The image
         * @param bankOffset The position of the bank in the image
         */
        BankImage (final byte [] image, final int bankOffset)
        {
            this.image = image;
            this.bankOffset = bankOffset;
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


    /** A preset of the bank. */
    private static class Preset
    {
        String               name                = "";
        @SuppressWarnings("unused")
        int                  recordLength        = 0;
        /** The real-time destination which the right wheel (the modulation wheel) controls. */
        int                  modWheelDestination = 0;
        final List<KeyRange> ranges              = new ArrayList<> ();
    }


    /** The parsed structures of a bank. */
    private class Bank
    {
        private final byte []                 image;
        private final int                     bankOffset;
        private final int                     bankEnd;
        final List<Voice>                     voices     = new ArrayList<> ();
        final List<Preset>                    presets    = new ArrayList<> ();
        private final Map<Voice, ISampleData> sampleData = new HashMap<> ();


        /**
         * Parse the voices and presets of a bank.
         *
         * @param image The image
         * @param bankOffset The position of the bank in the image
         */
        Bank (final byte [] image, final int bankOffset)
        {
            this.image = image;
            this.bankOffset = bankOffset;
            this.bankEnd = Math.min (image.length, bankOffset + Emulator2Constants.BANK_MEMORY_SIZE);
            this.readHeap ();
            this.makeVoiceNamesUnique ();
        }


        /**
         * Give voices which share a name but play different audio different names. The name of a
         * voice becomes the name of its sample file, so such voices would end up in one file, e.g.
         * the two different voices 'Vox 1 C3' of the disk '60's Organ' (154 voices on 28 of the 90
         * factory disks). Voices which play the same audio keep their common name.
         */
        private void makeVoiceNamesUnique ()
        {
            final Map<String, List<String>> audioByName = new HashMap<> ();
            for (final Voice voice: this.voices)
            {
                final String audio = voice.start + "/" + voice.numFrames + "/" + voice.backwards;
                final List<String> audios = audioByName.computeIfAbsent (voice.name, _ -> new ArrayList<> ());
                int index = audios.indexOf (audio);
                if (index < 0)
                {
                    audios.add (audio);
                    index = audios.size () - 1;
                }
                if (index > 0)
                    voice.name = voice.name + " " + (index + 1);
            }
        }


        /**
         * Read the voice records and the preset records, which share the memory behind the key
         * maps: voice records are allocated in slots of 256 bytes and a chain of preset records
         * starts with the length of its first record. Usually all voices come first and the presets
         * follow, but a disk which was saved with an empty preset selected starts with that preset,
         * and its voices follow in the next slot.
         */
        private void readHeap ()
        {
            final int table = this.bankOffset + Emulator2Constants.VOICE_TABLE;
            int position = table;
            while (position + Emulator2Constants.VOICE_SIZE <= this.bankEnd)
            {
                if (this.isVoiceRecord (position))
                {
                    if (this.voices.size () >= Emulator2Constants.MAX_VOICES)
                        break;
                    this.readVoice (position);
                    position += Emulator2Constants.VOICE_SIZE;
                    continue;
                }

                final int length = readWord (this.image, position);
                if (length <= Emulator2Constants.PRESET_ENTRIES_OFFSET || !this.isPresetRecord (position + 2, length))
                    break;
                position = this.readPresets (position + 2, length);
                // The next voice records start at the next slot
                final int slot = (position - table + Emulator2Constants.VOICE_SIZE - 1) / Emulator2Constants.VOICE_SIZE;
                position = table + slot * Emulator2Constants.VOICE_SIZE;
            }
        }


        /**
         * Test whether a voice record starts at a position: every record starts with the same two
         * tag bytes and its name is text.
         *
         * @param position The position
         * @return True if there is a voice record
         */
        private boolean isVoiceRecord (final int position)
        {
            return position + Emulator2Constants.VOICE_SIZE <= this.image.length && (this.image[position] & 0xFF) == Emulator2Constants.VOICE_TAG_1 && (this.image[position + 1] & 0xFF) == Emulator2Constants.VOICE_TAG_2;
        }


        /**
         * Test whether a preset record starts at a position: the last byte of its header has the
         * top bit set, the bytes in front of it are small values, and its key ranges have counts
         * and cover at most the 61 keys - which the leftover records behind a chain never do. The
         * name is no criterion: the presets with which some libraries sign their banks carry
         * characters outside ASCII, and the presets behind them would be lost.
         *
         * @param position The position
         * @param length The length of the record
         * @return True if there is a preset record
         */
        private boolean isPresetRecord (final int position, final int length)
        {
            if (position + Emulator2Constants.PRESET_ENTRIES_OFFSET > this.image.length || (this.image[position + Emulator2Constants.PRESET_HEADER_SIZE - 1] & 0x80) == 0)
                return false;
            for (int i = 0; i < Emulator2Constants.PRESET_HEADER_SIZE - 1; i++)
                if ((this.image[position + i] & 0xFF) > PRESET_HEADER_MAX_BYTE)
                    return false;

            int entry = position + Emulator2Constants.PRESET_ENTRIES_OFFSET;
            final int end = Math.min (position + length, this.image.length);
            int keys = 0;
            while (entry + Emulator2Constants.ENTRY_SIZE <= end)
            {
                final int first = this.image[entry] & 0xFF;
                final int mode = first >> Emulator2Constants.ENTRY_MODE_SHIFT;
                if (mode == Emulator2Constants.ENTRY_MODE_END)
                    break;
                final int count = first & Emulator2Constants.ENTRY_COUNT_MASK;
                keys += count;
                if (count == 0 || keys > Emulator2Constants.NUM_KEYS)
                    return false;
                entry += Emulator2Constants.ENTRY_SIZE + (mode == Emulator2Constants.ENTRY_MODE_DUAL ? Emulator2Constants.ENTRY_SECONDARY_SIZE : 0);
            }
            return true;
        }


        /**
         * Read one voice record.
         *
         * @param voiceRecord The position of the record
         */
        private void readVoice (final int voiceRecord)
        {
            final Voice voice = new Voice ();
            voice.voiceRecord = Arrays.copyOfRange (this.image, voiceRecord, voiceRecord + Emulator2Constants.VOICE_SIZE);
            voice.name = readName (this.image, voiceRecord + Emulator2Constants.VOICE_NAME, Emulator2Constants.VOICE_NAME_LENGTH);
            if (voice.name.isEmpty ())
                voice.name = "Voice " + (this.voices.size () + 1);
            // The memory region of a voice holds the audio in front of the loop, which plays once,
            // the loop, which repeats when it is switched on and plays once when it is not, and a
            // few padding bytes. Playback starts at the region start unless the voice was set to
            // start later, e.g. a copy of a voice which plays only its sustained part. The
            // addresses are the positions in the bank plus the bank address
            final int regionStart = readAddress (this.image, voiceRecord + Emulator2Constants.VOICE_REGION_START) - Emulator2Constants.BANK_ADDRESS;
            final int slot = readAddress (this.image, voiceRecord + Emulator2Constants.VOICE_SLOT_SIZE);
            int playStart = readAddress (this.image, voiceRecord + Emulator2Constants.VOICE_PLAY_START) - Emulator2Constants.BANK_ADDRESS;
            if (playStart < regionStart || playStart >= regionStart + slot)
                playStart = regionStart;
            int loopStart = readAddress (this.image, voiceRecord + Emulator2Constants.VOICE_LOOP_START) - Emulator2Constants.BANK_ADDRESS - playStart;
            final int loopLength = readAddress (this.image, voiceRecord + Emulator2Constants.VOICE_LOOP_LENGTH);
            final int playLength = readAddress (this.image, voiceRecord + Emulator2Constants.VOICE_PLAY_LENGTH);
            final int flags = this.image[voiceRecord + Emulator2Constants.VOICE_FLAGS] & 0xFF;
            final boolean loopOn = (flags & Emulator2Constants.VOICE_FLAG_LOOP) != 0 && loopLength > Emulator2Constants.VOICE_NO_LOOP_LENGTH + 1;

            // The audio ends at the end of the loop, which the length field of the voice and the
            // region confirm - or limit, since the loop fields of a voice which was cut out of a
            // shared recording are stale, and the loop start of some others lies behind the region.
            // Most looped voices keep 4 padding bytes, but some only 2 (e.g. the 20 voices of
            // 'Grand Piano & Strings'), so the length fields are only checked for the smaller
            // padding; the loop end limits the others
            int numFrames = Integer.MAX_VALUE;
            if (slot > Emulator2Constants.VOICE_UNLOOPED_PADDING)
                numFrames = regionStart + slot - Emulator2Constants.VOICE_UNLOOPED_PADDING - playStart;
            if (playLength > Emulator2Constants.VOICE_UNLOOPED_PADDING)
                numFrames = Math.min (numFrames, playLength - Emulator2Constants.VOICE_UNLOOPED_PADDING);
            if (loopOn)
                numFrames = Math.min (numFrames, loopStart + loopLength);
            if (numFrames == Integer.MAX_VALUE)
                numFrames = 0;

            // The sampler saves its bank memory and not the whole of its address space, so the
            // audio of a voice which was sampled into the memory behind it ends there
            final int available = this.bankEnd - this.bankOffset - playStart;
            if (numFrames > available)
            {
                numFrames = Math.max (0, available);
                voice.truncated = true;
            }

            // Like EMXP, leave out the blank frames with which most voices start, so that a voice
            // which was written with them reads back unchanged; the loop moves with the start
            if (numFrames > Emulator2Constants.VOICE_BLANK_FRAMES && this.startsWithBlankFrames (playStart) && (!loopOn || loopStart >= Emulator2Constants.VOICE_BLANK_FRAMES))
            {
                playStart += Emulator2Constants.VOICE_BLANK_FRAMES;
                loopStart -= Emulator2Constants.VOICE_BLANK_FRAMES;
                numFrames -= Emulator2Constants.VOICE_BLANK_FRAMES;
            }

            voice.start = playStart;
            voice.numFrames = numFrames;
            voice.hasLoop = loopOn && loopStart >= 0 && loopStart + Emulator2Constants.VOICE_NO_LOOP_LENGTH + 1 < numFrames;
            voice.loopStart = loopStart;
            voice.loopLength = Math.min (loopLength, numFrames - loopStart);
            voice.alternating = (flags & Emulator2Constants.VOICE_FLAG_ALTERNATING) != 0;
            voice.loopInRelease = (flags & Emulator2Constants.VOICE_FLAG_LOOP_IN_REL) != 0;
            voice.backwards = (flags & Emulator2Constants.VOICE_FLAG_BACKWARDS) != 0;
            this.voices.add (voice);
        }


        /**
         * Check if the audio at a position starts with blank frames: bytes which expand to 0.
         *
         * @param position The position in the bank
         * @return True if all the blank frames are silent
         */
        private boolean startsWithBlankFrames (final int position)
        {
            for (int i = 0; i < Emulator2Constants.VOICE_BLANK_FRAMES; i++)
            {
                final int index = this.bankOffset + position + i;
                if (index < 0 || index >= this.image.length || EmuCompanding.expand (this.image[index]) != 0)
                    return false;
            }
            return true;
        }


        /**
         * Read a chain of preset records. Each record ends with the length of the next one, zero
         * ends the chain.
         *
         * @param start The position of the first record
         * @param firstLength The length of the first record
         * @return The position behind the last record
         */
        private int readPresets (final int start, final int firstLength)
        {
            int position = start;
            int length = firstLength;
            while (length > Emulator2Constants.PRESET_ENTRIES_OFFSET && position + length <= this.bankEnd && this.presets.size () < 100 && this.isPresetRecord (position, length))
            {
                this.presets.add (this.readPreset (position, length));
                // The last two bytes of a record hold the length of the next one, zero ends the
                // list
                final int nextLength = readWord (this.image, position + length - 2);
                position += length;
                length = nextLength;
            }
            return position;
        }


        /**
         * Read one preset record.
         *
         * @param position The position of the record
         * @param length The length of the record
         * @return The preset
         */
        private Preset readPreset (final int position, final int length)
        {
            final Preset preset = new Preset ();
            preset.name = readName (this.image, position + Emulator2Constants.PRESET_NAME_OFFSET, Emulator2Constants.PRESET_NAME_LENGTH);
            preset.recordLength = length;
            preset.modWheelDestination = this.image[position + Emulator2Constants.PRESET_REALTIME + Emulator2Constants.REALTIME_RIGHT_WHEEL - 1] & 0xFF;

            // An entry sets the first voice (mode 2), the second voice (mode 1) or both (mode 3).
            // A voice which an entry does not set continues from the previous entry with its
            // transposition rising by one semitone per key, which is how the sampler expands the
            // entries into its key maps (checked with all selected presets of the factory disks)
            int voice = 0;
            int transpose = 0;
            int secondVoice = 0;
            int secondTranspose = 0;
            int entry = position + Emulator2Constants.PRESET_ENTRIES_OFFSET;
            int key = 0;
            while (entry + Emulator2Constants.ENTRY_SIZE <= position + length && key < Emulator2Constants.NUM_KEYS)
            {
                final int first = this.image[entry] & 0xFF;
                final int mode = first >> Emulator2Constants.ENTRY_MODE_SHIFT;
                final int count = first & Emulator2Constants.ENTRY_COUNT_MASK;
                if (mode == Emulator2Constants.ENTRY_MODE_END || count == 0)
                    break;

                final int flags = this.image[entry + Emulator2Constants.ENTRY_FLAGS] & 0xFF;
                if (mode == Emulator2Constants.ENTRY_MODE_SECOND)
                {
                    secondVoice = this.image[entry + Emulator2Constants.ENTRY_VOICE] & 0xFF;
                    secondTranspose = this.image[entry + Emulator2Constants.ENTRY_TRANSPOSE] & 0xFF;
                }
                else
                {
                    voice = this.image[entry + Emulator2Constants.ENTRY_VOICE] & 0xFF;
                    transpose = this.image[entry + Emulator2Constants.ENTRY_TRANSPOSE] & 0xFF;
                }
                entry += Emulator2Constants.ENTRY_SIZE;
                if (mode == Emulator2Constants.ENTRY_MODE_DUAL)
                {
                    if (entry + Emulator2Constants.ENTRY_SECONDARY_SIZE <= position + length)
                    {
                        secondVoice = this.image[entry] & 0xFF;
                        secondTranspose = this.image[entry + 1] & 0xFF;
                    }
                    entry += Emulator2Constants.ENTRY_SECONDARY_SIZE;
                }

                final KeyRange range = new KeyRange ();
                range.firstKey = key;
                range.numKeys = Math.min (count, Emulator2Constants.NUM_KEYS - key);
                range.voice = voice;
                range.transpose = transpose;
                range.nonTranspose = (flags & Emulator2Constants.ENTRY_NON_TRANSPOSE) != 0;
                range.secondVoice = secondVoice;
                range.secondTranspose = secondTranspose;
                range.secondNonTranspose = (flags & Emulator2Constants.ENTRY_NON_TRANSPOSE_2) != 0;
                if (range.voice > 0 || range.secondVoice > 0)
                {
                    final KeyRange previous = preset.ranges.isEmpty () ? null : preset.ranges.get (preset.ranges.size () - 1);
                    if (previous != null && isContinuation (previous, range))
                        previous.numKeys += range.numKeys;
                    else
                        preset.ranges.add (range);
                }
                key += count;
                transpose += count;
                secondTranspose += count;
            }
            return preset;
        }


        /**
         * Check if a key range continues the previous one: it follows directly and plays the same
         * voices with the same settings and the transpositions which the previous range would
         * reach, e.g. a range which only sets another second voice and leaves it empty.
         *
         * @param previous The previous key range
         * @param range The key range
         * @return True if the previous range can be extended by the keys of the range
         */
        private static boolean isContinuation (final KeyRange previous, final KeyRange range)
        {
            if (previous.firstKey + previous.numKeys != range.firstKey || previous.voice != range.voice || previous.secondVoice != range.secondVoice)
                return false;
            if (range.voice > 0 && (previous.transpose + previous.numKeys != range.transpose || previous.nonTranspose != range.nonTranspose))
                return false;
            return range.secondVoice == 0 || previous.secondTranspose + previous.numKeys == range.secondTranspose && previous.secondNonTranspose == range.secondNonTranspose;
        }


        /**
         * Read the selected preset from its expanded key maps, for a bank whose preset records
         * cannot be read.
         *
         * @return The preset or null if the key map is empty
         */
        Preset readSelectedPreset ()
        {
            final Preset preset = new Preset ();
            preset.name = readName (this.image, this.bankOffset + Emulator2Constants.SELECTED_PRESET + Emulator2Constants.PRESET_NAME_OFFSET, Emulator2Constants.PRESET_NAME_LENGTH);
            preset.modWheelDestination = this.image[this.bankOffset + Emulator2Constants.SELECTED_PRESET + Emulator2Constants.PRESET_REALTIME + Emulator2Constants.REALTIME_RIGHT_WHEEL - 1] & 0xFF;
            int key = 0;
            while (key < Emulator2Constants.NUM_KEYS)
            {
                final int voiceID = this.image[this.bankOffset + Emulator2Constants.KEY_MAP_VOICE_ID + key] & 0xFF;
                if (voiceID < Emulator2Constants.VOICE_ID_BASE)
                {
                    key++;
                    continue;
                }
                // A range runs while the voice and the flags stay the same and the transposition
                // keeps rising by one semitone per key; where it restarts, the voice is mapped
                // again
                // at another root
                final int flags = this.image[this.bankOffset + Emulator2Constants.KEY_MAP_FLAGS + key];
                int last = key;
                while (last + 1 < Emulator2Constants.NUM_KEYS && (this.image[this.bankOffset + Emulator2Constants.KEY_MAP_VOICE_ID + last + 1] & 0xFF) == voiceID && this.transpose (last + 1) == this.transpose (last) + 1 && this.image[this.bankOffset + Emulator2Constants.KEY_MAP_FLAGS + last + 1] == flags)
                    last++;
                final KeyRange range = new KeyRange ();
                range.firstKey = key;
                range.numKeys = last - key + 1;
                // The key map holds identifiers, the ranges of the records hold voice numbers
                range.voice = -(voiceID - Emulator2Constants.VOICE_ID_BASE + 1);
                range.transpose = this.transpose (key);
                range.nonTranspose = (flags & Emulator2Constants.ENTRY_NON_TRANSPOSE) != 0;
                preset.ranges.add (range);
                key = last + 1;
            }
            return preset.ranges.isEmpty () ? null : preset;
        }


        /**
         * Get the transposition which the selected preset stores for a key.
         *
         * @param key The key
         * @return The transposition
         */
        private int transpose (final int key)
        {
            return this.image[this.bankOffset + Emulator2Constants.KEY_MAP_TRANSPOSE + key] & 0xFF;
        }


        /**
         * Get a voice by its number. The number is the position of the voice in the voice list of
         * the bank, which holds the identifier of the record; a negative number addresses the
         * record directly.
         *
         * @param number The 1-based voice number or the negated 1-based record index
         * @return The voice or null if there is none
         */
        Voice getVoice (final int number)
        {
            if (number == 0)
                return null;
            int index;
            if (number < 0)
                index = -number - 1;
            else
            {
                final int listEntry = this.bankOffset + Emulator2Constants.VOICE_LIST + number - 1;
                final int id = number <= Emulator2Constants.VOICE_LIST_SIZE && listEntry < this.image.length ? this.image[listEntry] & 0xFF : 0;
                // A bank without a voice list numbers its records in their order
                index = id >= Emulator2Constants.VOICE_ID_BASE ? id - Emulator2Constants.VOICE_ID_BASE : number - 1;
            }
            return index >= 0 && index < this.voices.size () ? this.voices.get (index) : null;
        }


        /**
         * Get the audio of a voice, which is expanded once and shared by all presets that play the
         * voice.
         *
         * @param voice The voice
         * @return The audio or null if the voice points at no usable audio
         */
        ISampleData getSampleData (final Voice voice)
        {
            if (this.sampleData.containsKey (voice))
                return this.sampleData.get (voice);
            ISampleData data = null;
            if (voice.start > 0 && voice.numFrames > 0 && this.bankOffset + voice.start + voice.numFrames <= this.image.length)
                data = createSampleData (this.image, this.bankOffset + voice.start, voice);
            this.sampleData.put (voice, data);
            return data;
        }
    }
}
