// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import de.mossgrabers.tools.StringUtils;


/**
 * Collects voices with their waves and samples and writes them into a pair of a S1M (waves and
 * samples) and a S1V file (voices) of the Yamaha EX5/EX5R/EX7. Identical samples and waves are only
 * stored once.
 *
 * @author Jürgen Moßgraber
 */
class Ex5Library
{
    /** The highest number of elements of a normal voice. */
    static final int                          MAX_VOICE_ELEMENTS = 4;
    /** The highest number of layers of one wave. */
    static final int                          MAX_WAVE_LAYERS    = 255;
    /** The highest number of frames of a sample. */
    static final int                          MAX_FRAMES         = 0xFFFFFF;

    private static final int                  NUM_VOICES         = 256;
    private static final int                  NUM_ENTRIES        = 1024;
    private static final int                  HEADER_SIZE        = 0x80;
    /** The largest memory extension of the device has 64MB. */
    private static final long                 MAX_MEMORY         = 64L * 1024 * 1024;
    private static final long                 BASE_MEMORY        = 1024L * 1024;
    /** The address of the base memory in units of 4 bytes. */
    private static final int                  BASE_ADDRESS       = 0xFC0000;

    private static final int                  WAVE_BLOCK_SIZE    = 0x7800;
    private static final int                  WAVE_HEADER_SIZE   = 12;
    private static final int                  LAYER_SIZE         = 18;
    private static final int                  SAMPLE_HEADER_SIZE = 30;
    private static final int                  SHORT_NAME_SIZE    = 8;
    private static final int                  VOICE_NAME_SIZE    = 12;
    private static final int                  COMMON_SIZE        = 236;
    private static final int                  VOICE_TYPE_DRUM    = 6;
    private static final int                  FLAG_POLYPHONIC    = 0x10;
    private static final int                  FLAG_NO_LOOP       = 0x40;
    private static final int                  BANK_RAM           = 0x4000;
    private static final int                  MAP_UNUSED         = 0x80;

    /** The common parameters of an initialized voice of the device. */
    private static final byte []              INIT_VOICE         = HexFormat.of ().parseHex ("496e697420566f69636520200064014040140001120a0d310432084000000000007f00017f40000100060036004d006a001c402e400000007f400000002701303700000000007f7000000000400000200011001a00020000001c0040002e003c006000280040000a000400000000007f400000044350403d5800405540000a0039685868540000009000000000000000000000000000000000000000000000000000000040404040404040404040404040404040ffffffffffffffffffffffffffffffff00000000000000000000000000000000423e00000000000000000000000000000000000000007f5a");
    /** The element of an initialized voice of the device, which plays an internal wave. */
    private static final byte []              INIT_ELEMENT       = HexFormat.of ().parseHex ("006400014080404080007f00017f0000005b0000008000071e017f008000003c8080808080807f00000000000007077707ff000000000000001eff4024303c488080808040407777770480ffffff8080000000001e4007777778ffff24303c48808080804077075030ff2024303c48808080804077075008000000000000000000000000");
    /** The header of a sample which is not used. */
    private static final byte []              UNUSED_SAMPLE      = HexFormat.of ().parseHex ("4e657753616d706c000000000000000000800000003c000000000000ffff");

    private final Map<AudioKey, SampleEntry>  samples            = new LinkedHashMap<> ();
    private final Map<List<Layer>, WaveEntry> waves              = new LinkedHashMap<> ();
    private final List<Voice>                 voices             = new ArrayList<> ();
    private int                               numElements        = 0;
    private int                               numLayers          = 0;
    private long                              memorySize         = 0;


    /**
     * Identifies the audio of a sample.
     *
     * @param fingerprint The fingerprint of the audio
     * @param loopStart The start of the loop, -1 if there is none
     * @param loopLength The length of the loop
     */
    record AudioKey (String fingerprint, int loopStart, int loopLength)
    {
        // Intentionally empty
    }


    /**
     * The audio of a sample.
     *
     * @param key The identifier
     * @param name The name
     * @param keyRoot The original key
     * @param data The audio: mono, 16-bit, big-endian
     */
    record Audio (AudioKey key, String name, int keyRoot, byte [] data)
    {
        /**
         * Get the size in the memory of the device, which is organized in units of 4 bytes.
         *
         * @return The number of bytes
         */
        long getMemorySize ()
        {
            return (this.data.length + 3L) / 4 * 4;
        }


        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object object)
        {
            // Only one of the samples with the same audio is stored
            return object instanceof final Audio other && this.key.equals (other.key);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            return this.key.hashCode ();
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Audio [key=" + this.key + ", name=" + this.name + ", keyRoot=" + this.keyRoot + ", data=" + Arrays.toString (this.data) + "]";
        }
    }


    /**
     * A layer of a wave.
     *
     * @param audio The audio
     * @param attenuation The attenuation in steps of 0.376dB
     * @param alternateGroup The alternate group, 0 if off
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param velocityLow The lowest velocity
     * @param velocityHigh The highest velocity
     * @param panning The panning 0..127
     * @param keyRoot The key which plays the audio at its original speed, -1 for a fixed pitch
     * @param tuning The tuning in semi-tones
     * @param playMode The flags of the play mode
     */
    record Layer (Audio audio, int attenuation, int alternateGroup, int keyLow, int keyHigh, int velocityLow, int velocityHigh, int panning, int keyRoot, double tuning, int playMode)
    {
        // Intentionally empty
    }


    /**
     * An element of a voice.
     *
     * @param data The parameters, the number of the wave or sample is filled in when they are
     *            written
     * @param layers The layers of the wave which the element plays; a drum element has only one, of
     *            which only the audio is used
     */
    record Element (byte [] data, List<Layer> layers)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final Element other = (Element) obj;
            return Arrays.equals (this.data, other.data) && Objects.equals (this.layers, other.layers);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            final int result = Objects.hash (this.layers);
            return 31 * result + Arrays.hashCode (this.data);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Element [data=" + Arrays.toString (this.data) + ", layers=" + this.layers + "]";
        }
    }


    /**
     * A voice.
     *
     * @param name The name
     * @param isDrum True if each element is a key of a drum kit
     * @param isMonophonic True if only one note is played at once
     * @param bendUp The pitch bend range upwards in semi-tones
     * @param bendDown The pitch bend range downwards in semi-tones (normally negative)
     * @param elements The elements
     */
    record Voice (String name, boolean isDrum, boolean isMonophonic, int bendUp, int bendDown, List<Element> elements)
    {
        // Intentionally empty
    }


    /**
     * A sample which is written.
     *
     * @param index The number of the sample
     * @param audio The audio
     */
    private record SampleEntry (int index, Audio audio)
    {
        // Intentionally empty
    }


    /**
     * A wave which is written.
     *
     * @param index The number of the wave
     * @param name The name of the first voice which plays it
     * @param suffix The text to append to the name
     */
    private record WaveEntry (int index, String name, String suffix)
    {
        // Intentionally empty
    }


    /**
     * Add a voice if there is enough space.
     *
     * @param voice The voice
     * @return False if it does not fit
     */
    public boolean addVoice (final Voice voice)
    {
        long newMemory = 0;
        final Set<List<Layer>> newWaves = new HashSet<> ();
        final Set<AudioKey> newSamples = new HashSet<> ();
        for (final Element element: voice.elements ())
        {
            if (!voice.isDrum () && !this.waves.containsKey (element.layers ()))
                newWaves.add (element.layers ());
            for (final Layer layer: element.layers ())
            {
                final AudioKey key = layer.audio ().key ();
                if (!this.samples.containsKey (key) && newSamples.add (key))
                    newMemory += layer.audio ().getMemorySize ();
            }
        }
        int newLayers = 0;
        for (final List<Layer> wave: newWaves)
            newLayers += wave.size ();

        if (this.voices.size () >= NUM_VOICES || this.numElements + voice.elements ().size () > NUM_ENTRIES || this.waves.size () + newWaves.size () > NUM_ENTRIES || this.numLayers + newLayers > NUM_ENTRIES || this.samples.size () + newSamples.size () > NUM_ENTRIES || this.memorySize + newMemory > MAX_MEMORY)
            return false;

        this.voices.add (voice);
        this.numElements += voice.elements ().size ();
        this.numLayers += newLayers;
        this.memorySize += newMemory;
        for (int i = 0; i < voice.elements ().size (); i++)
        {
            final List<Layer> layers = voice.elements ().get (i).layers ();
            for (final Layer layer: layers)
                this.samples.computeIfAbsent (layer.audio ().key (), _ -> new SampleEntry (this.samples.size (), layer.audio ()));
            if (!voice.isDrum ())
            {
                final String suffix = voice.elements ().size () > 1 ? Integer.toString (i + 1) : "";
                this.waves.computeIfAbsent (layers, _ -> new WaveEntry (this.waves.size (), voice.name (), suffix));
            }
        }
        return true;
    }


    /**
     * Test if there is any voice.
     *
     * @return True if there is none
     */
    public boolean isEmpty ()
    {
        return this.voices.isEmpty ();
    }


    /**
     * Write the file with the waves and samples (S1M).
     *
     * @param file The file
     * @throws IOException Could not write
     */
    public void writeSamples (final File file) throws IOException
    {
        final ByteBuffer header = createBlock (HEADER_SIZE - 1, "SY1200SPA  V1.00");
        header.put ((byte) this.getRequiredMemory ());

        final ByteBuffer offsets = ByteBuffer.allocate (4 * NUM_ENTRIES);
        Arrays.fill (offsets.array (), (byte) 0xFF);
        final ByteBuffer waveBlock = ByteBuffer.allocate (WAVE_BLOCK_SIZE);
        for (final Map.Entry<List<Layer>, WaveEntry> entry: this.waves.entrySet ())
        {
            offsets.putInt (waveBlock.position ());
            this.writeWave (waveBlock, entry.getValue (), entry.getKey ());
        }

        final ByteBuffer headers = ByteBuffer.allocate (SAMPLE_HEADER_SIZE * NUM_ENTRIES);
        final ByteBuffer sizes = ByteBuffer.allocate (4 * NUM_ENTRIES);
        int address = BASE_ADDRESS;
        long size = 0;
        for (final SampleEntry entry: this.samples.values ())
        {
            writeSampleHeader (headers, entry, address);
            sizes.putInt (entry.audio ().data ().length);
            address += (int) (entry.audio ().getMemorySize () / 4);
            size += entry.audio ().data ().length;
        }
        while (headers.hasRemaining ())
            headers.put (UNUSED_SAMPLE);

        final ByteBuffer counts = ByteBuffer.allocate (6);
        counts.putInt (waveBlock.position ());
        counts.putShort ((short) this.numLayers);

        try (final OutputStream out = Files.newOutputStream (file.toPath ()))
        {
            for (final ByteBuffer block: List.of (header, counts, offsets, waveBlock, headers, sizes))
            {
                out.write (block.array ());
                size += block.capacity ();
            }
            for (final SampleEntry entry: this.samples.values ())
                out.write (entry.audio ().data ());
            out.write (new byte [(int) ((HEADER_SIZE - size % HEADER_SIZE) % HEADER_SIZE)]);
        }
    }


    /**
     * Write the file with the voices (S1V). It always contains all voices of the device, the rest
     * of them are initialized voices.
     *
     * @param file The file
     * @throws IOException Could not write
     */
    public void writeVoices (final File file) throws IOException
    {
        final ByteBuffer header = createBlock (HEADER_SIZE, "SY1200VCA  V1.00");
        final ByteBuffer map = ByteBuffer.allocate (2 * NUM_ENTRIES);
        final ByteBuffer commons = ByteBuffer.allocate (NUM_VOICES * COMMON_SIZE);
        final ByteBuffer elements = ByteBuffer.allocate (NUM_ENTRIES * Ex5Element.SIZE);
        for (int i = 0; i < this.voices.size (); i++)
        {
            final Voice voice = this.voices.get (i);
            commons.put (createCommon (voice));
            for (int k = 0; k < voice.elements ().size (); k++)
            {
                map.put ((byte) i);
                map.put ((byte) k);
                final Element element = voice.elements ().get (k);
                final int index = voice.isDrum () ? this.samples.get (element.layers ().get (0).audio ().key ()).index () : this.waves.get (element.layers ()).index ();
                final byte [] data = element.data ().clone ();
                data[2] = (byte) (index >> 8);
                data[3] = (byte) index;
                elements.put (data);
            }
        }

        // Fill the rest like an initialized memory
        for (int i = this.voices.size (); i < NUM_VOICES; i++)
        {
            commons.put (INIT_VOICE);
            if (map.hasRemaining ())
            {
                map.put ((byte) i);
                map.put ((byte) 0);
            }
        }
        while (map.hasRemaining ())
        {
            map.put ((byte) 0);
            map.put ((byte) MAP_UNUSED);
        }
        while (elements.hasRemaining ())
            elements.put (INIT_ELEMENT);

        try (final OutputStream out = Files.newOutputStream (file.toPath ()))
        {
            for (final ByteBuffer block: List.of (header, map, commons, elements))
                out.write (block.array ());
        }
    }


    /**
     * Get the flags of the memory which is required to load the samples.
     *
     * @return The flags
     */
    private int getRequiredMemory ()
    {
        // All files which do not need an extension have this value
        int flags = 0x40;
        if (this.memorySize > BASE_MEMORY)
        {
            int flag = 0x04;
            long extension = 8L * 1024 * 1024;
            while (this.memorySize > BASE_MEMORY + extension && flag < 0x20)
            {
                flag <<= 1;
                extension *= 2;
            }
            flags |= flag;
        }
        return flags;
    }


    /**
     * Write a wave with its layers.
     *
     * @param out Where to write to
     * @param wave The wave
     * @param layers The layers of the wave
     */
    private void writeWave (final ByteBuffer out, final WaveEntry wave, final List<Layer> layers)
    {
        out.put (createName (wave.name (), wave.suffix (), SHORT_NAME_SIZE));
        out.put ((byte) 0);
        out.put ((byte) layers.size ());
        out.putShort ((short) 0);
        for (final Layer layer: layers)
        {
            final SampleEntry sample = this.samples.get (layer.audio ().key ());
            final boolean isFixedPitch = layer.keyRoot () < 0;
            // Several layers with different root keys can share a sample
            final double tuning = layer.tuning () + (isFixedPitch ? 0 : sample.audio ().keyRoot () - layer.keyRoot ());
            final int steps = Math.clamp (Math.round (tuning * 128.0), -Ex5Laws.CENTER * 128, (Ex5Laws.CENTER - 1) * 128 + 63);
            final int coarse = Math.floorDiv (steps + 64, 128);

            out.putShort ((short) (BANK_RAM | sample.index ()));
            out.put ((byte) layer.attenuation ());
            out.put ((byte) layer.alternateGroup ());
            out.put ((byte) layer.keyLow ());
            out.put ((byte) layer.keyHigh ());
            out.put ((byte) layer.velocityLow ());
            out.put ((byte) layer.velocityHigh ());
            out.put ((byte) (layer.panning () | (isFixedPitch ? 0x80 : 0)));
            out.put ((byte) (Ex5Laws.CENTER + coarse));
            out.put ((byte) (Ex5Laws.CENTER + steps - coarse * 128));
            out.put ((byte) layer.playMode ());
            out.put (new byte [LAYER_SIZE - WAVE_HEADER_SIZE]);
        }
    }


    /**
     * Write the header of a sample.
     *
     * @param out Where to write to
     * @param entry The sample
     * @param address The address in the memory of the device
     */
    private static void writeSampleHeader (final ByteBuffer out, final SampleEntry entry, final int address)
    {
        final Audio audio = entry.audio ();
        final int numFrames = audio.data ().length / 2;
        final boolean isLooped = audio.key ().loopStart () >= 0;
        final int loopStart = isLooped ? audio.key ().loopStart () : numFrames;
        final int loopLength = isLooped ? audio.key ().loopLength () : 0;
        out.put (createName (audio.name (), "", SHORT_NAME_SIZE));
        out.put ((byte) 0);
        out.putInt (address);
        // The next values have 24 bits, the highest byte is the loop fraction or tuning
        out.putInt ((isLooped ? 0 : FLAG_NO_LOOP) << 24 | loopStart);
        out.putInt (loopLength);
        out.put ((byte) audio.keyRoot ());
        out.put (new byte [3]);
        final int rest = numFrames - loopStart - loopLength;
        out.put ((byte) (rest >> 16));
        out.putShort ((short) rest);
        out.putShort ((short) entry.index ());
    }


    /**
     * Create the common parameters of a voice.
     *
     * @param voice The voice
     * @return The parameters
     */
    private static byte [] createCommon (final Voice voice)
    {
        final byte [] data = INIT_VOICE.clone ();
        final int numElements = voice.elements ().size ();
        System.arraycopy (createName (voice.name (), "", VOICE_NAME_SIZE), 0, data, 0, VOICE_NAME_SIZE);
        data[13] = 127;
        data[14] = (byte) (voice.isDrum () ? numElements : (1 << numElements) - 1);
        // No reverb
        data[17] = 0;
        if (voice.isDrum ())
            data[59] = (byte) (data[59] & 0xF8 | VOICE_TYPE_DRUM);
        if (voice.isMonophonic ())
            data[136] &= ~FLAG_POLYPHONIC;
        data[212] = (byte) Math.clamp ((long) Ex5Laws.CENTER + voice.bendUp (), 0, 127);
        data[213] = (byte) Math.clamp ((long) Ex5Laws.CENTER + voice.bendDown (), 0, 127);
        return data;
    }


    /**
     * Create the characters of a name.
     *
     * @param name The name
     * @param suffix The text to append, the name is shortened if necessary
     * @param size The number of characters
     * @return The characters, filled up with spaces
     */
    private static byte [] createName (final String name, final String suffix, final int size)
    {
        final byte [] result = new byte [size];
        Arrays.fill (result, (byte) ' ');
        String text = StringUtils.fixASCII (name).trim ();
        text = text.substring (0, Math.min (text.length (), size - suffix.length ())) + suffix;
        final byte [] characters = text.getBytes (StandardCharsets.US_ASCII);
        System.arraycopy (characters, 0, result, 0, Math.min (size, characters.length));
        return result;
    }


    /**
     * Create the header of a file.
     *
     * @param size The size
     * @param identifier The identifier of the file
     * @return The header
     */
    private static ByteBuffer createBlock (final int size, final String identifier)
    {
        final ByteBuffer block = ByteBuffer.allocate (HEADER_SIZE);
        block.put (identifier.getBytes (StandardCharsets.US_ASCII));
        block.position (size);
        return block;
    }
}
