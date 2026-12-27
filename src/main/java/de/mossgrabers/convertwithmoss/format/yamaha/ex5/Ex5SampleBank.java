// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;


/**
 * The waves and samples of a Yamaha EX5/EX5R/EX7 (the content of a S1M file, which is also a part
 * of a S1A file).
 *
 * @author Jürgen Moßgraber
 */
class Ex5SampleBank
{
    /** The identifier of the block. */
    static final String                     MAGIC              = "SY1200SPA";

    private static final int                NUM_ENTRIES        = 1024;
    private static final int                OFFSET_WAVES       = 0x86;
    private static final int                OFFSET_WAVE_DATA   = 0x1086;
    private static final int                OFFSET_HEADERS     = 0x8886;
    private static final int                OFFSET_SIZES       = 0x10086;
    private static final int                OFFSET_AUDIO       = 0x11086;
    private static final int                WAVE_HEADER_SIZE   = 12;
    private static final int                LAYER_SIZE         = 18;
    private static final int                SAMPLE_HEADER_SIZE = 30;
    private static final int                NAME_SIZE          = 8;
    private static final int                UNUSED             = 0xFFFF;
    /** The number of layers of a wave which are played at once. */
    private static final int                MAX_PLAYED_LAYERS  = 2;

    private static final int                FORMAT_16_BIT      = 0;
    private static final int                FORMAT_12_BIT      = 1;
    private static final int                FORMAT_8_BIT       = 2;

    /** The start values of the 4 segments of the compressed format. */
    private static final int []             SEGMENTS           =
    {
        0,
        0x20,
        0x60,
        0xE0
    };

    private final ByteBuffer                data;
    private final int []                    audioOffsets       = new int [NUM_ENTRIES + 1];
    private final Map<Integer, Wave>        waves              = new TreeMap<> ();
    private final Map<Integer, Sample>      samples            = new TreeMap<> ();
    /** The already decoded audio. */
    private final Map<Integer, ISampleData> sampleData         = new TreeMap<> ();


    /**
     * A wave, which maps samples to the keyboard.
     *
     * @param name The name
     * @param layers The layers which can be played
     */
    record Wave (String name, List<Layer> layers)
    {
        // Intentionally empty
    }


    /**
     * A layer of a wave.
     *
     * @param sampleIndex The index of the sample
     * @param isRom True if it plays a sample of the preset memory
     * @param attenuation The attenuation in steps of 0.376dB
     * @param alternateGroup The alternate group, 0 if off
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param velocityLow The lowest velocity
     * @param velocityHigh The highest velocity
     * @param panning The panning -64..63
     * @param isFixedPitch True if the key does not change the pitch
     * @param tuning The tuning in semi-tones
     * @param playMode The flags of the play mode
     * @param startOffset The change of the start
     * @param attackOffset The change of the number of frames before the loop
     * @param loopOffset The change of the length of the loop
     */
    record Layer (int sampleIndex, boolean isRom, int attenuation, int alternateGroup, int keyLow, int keyHigh, int velocityLow, int velocityHigh, int panning, boolean isFixedPitch, double tuning, int playMode, int startOffset, int attackOffset, int loopOffset)
    {
        // Intentionally empty
    }


    /**
     * A sample.
     *
     * @param index The index of the sample
     * @param name The name
     * @param format The format of the audio
     * @param audioIndex The index of the audio
     * @param loopStart The number of frames in front of the loop
     * @param loopLength The length of the loop, 0 if there is none
     * @param loopTuning The tuning of the loop in semi-tones
     * @param isLooped True if the loop is played
     * @param isReversed True if it is played backwards
     * @param keyRoot The original key
     */
    record Sample (int index, String name, int format, int audioIndex, int loopStart, int loopLength, double loopTuning, boolean isLooped, boolean isReversed, int keyRoot)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param content The content of a file
     * @param start The start of the block
     * @throws IOException The content is damaged
     */
    private Ex5SampleBank (final byte [] content, final int start) throws IOException
    {
        if (content.length - start < OFFSET_AUDIO)
            throw new IOException ("Unexpected end of file.");
        this.data = ByteBuffer.wrap (content, start, content.length - start).slice ();
        this.readSizes ();
        for (int i = 0; i < NUM_ENTRIES; i++)
        {
            this.readSample (i);
            this.readWave (i);
        }
    }


    /**
     * Read the waves and samples of a file.
     *
     * @param content The content of a S1M or S1A file
     * @return The bank, empty if the file does not contain samples
     * @throws IOException The content is damaged
     */
    public static Optional<Ex5SampleBank> read (final byte [] content) throws IOException
    {
        // It is the first block in a S1M but the last one in a S1A file. All blocks of a S1A file
        // have
        // a fixed size but do not need to be present
        final int start = Ex5VoiceBank.find (content, MAGIC);
        return start < 0 ? Optional.empty () : Optional.of (new Ex5SampleBank (content, start));
    }


    /**
     * Get all waves which contain at least one layer.
     *
     * @return The waves by their number
     */
    public Map<Integer, Wave> getWaves ()
    {
        return this.waves;
    }


    /**
     * Get all samples which have audio.
     *
     * @return The samples by their number
     */
    public Map<Integer, Sample> getSamples ()
    {
        return this.samples;
    }


    /**
     * Get the audio of a sample.
     *
     * @param sample The sample
     * @return The audio (mono, 16 bit)
     */
    public ISampleData getAudio (final Sample sample)
    {
        return this.sampleData.computeIfAbsent (Integer.valueOf (sample.index ()), _ -> {
            final int offset = this.audioOffsets[sample.audioIndex ()];
            final byte [] audio = new byte [this.audioOffsets[sample.audioIndex () + 1] - offset];
            this.data.get (offset, audio);
            final short [] pcm = decode (audio, sample.format ());
            return new InMemorySampleData (new DefaultAudioMetadata (1, Ex5Laws.SAMPLE_RATE, 16, pcm.length), pcm);
        });
    }


    /**
     * Get the number of frames of a sample.
     *
     * @param sample The sample
     * @return The number of frames
     */
    public int getNumberOfFrames (final Sample sample)
    {
        final int size = this.audioOffsets[sample.audioIndex () + 1] - this.audioOffsets[sample.audioIndex ()];
        return switch (sample.format () >> 6)
        {
            case FORMAT_16_BIT -> size / 2;
            case FORMAT_12_BIT -> size / 6 * 4;
            default -> size;
        };
    }


    /**
     * Read the sizes of the audio of all samples. The audio is stored in the order of this table.
     */
    private void readSizes ()
    {
        long offset = OFFSET_AUDIO;
        for (int i = 0; i < NUM_ENTRIES; i++)
        {
            this.audioOffsets[i] = (int) offset;
            // The audio at the end might be missing in a damaged file
            offset = Math.min (offset + (this.data.getInt (OFFSET_SIZES + 4 * i) & 0xFFFFFFFFL), this.data.capacity ());
        }
        this.audioOffsets[NUM_ENTRIES] = (int) offset;
    }


    /**
     * Read the header of a sample.
     *
     * @param index The index of the sample
     */
    private void readSample (final int index)
    {
        final int offset = OFFSET_HEADERS + SAMPLE_HEADER_SIZE * index;
        final int audioIndex = this.data.getShort (offset + 28) & 0xFFFF;
        if (audioIndex >= NUM_ENTRIES || this.audioOffsets[audioIndex + 1] <= this.audioOffsets[audioIndex])
            return;
        final int loopLength = this.readInt24 (offset + 18);
        final boolean isLooped = loopLength > 0 && (this.readByte (offset + 13) & 0x40) == 0;
        final boolean isReversed = (this.readByte (offset + 17) & 0x80) != 0;
        // The exact length of the loop is shorter by a fraction of a frame, which matters for loops
        // with
        // only one cycle. There is an additional fine tuning, a signed 7-bit value in 1/1024
        // octaves
        final int fineTuning = this.readByte (offset + 17) << 25 >> 25;
        final double fraction = (this.readByte (offset + 13) & 0x3F) / 64.0;
        final double loopTuning = loopLength > 1 ? 12.0 * (Math.log (loopLength / (loopLength - fraction)) / Math.log (2) + fineTuning / 1024.0) : 0;
        this.samples.put (Integer.valueOf (index), new Sample (index, this.readName (offset, "Sample " + (index + 1)), this.readByte (offset + 9), audioIndex, this.readInt24 (offset + 14), loopLength, loopTuning, isLooped, isReversed, this.readByte (offset + 21) & 0x7F));
    }


    /**
     * Read a wave.
     *
     * @param index The index of the wave
     */
    private void readWave (final int index)
    {
        final int waveOffset = this.data.getInt (OFFSET_WAVES + 4 * index);
        if (waveOffset < 0 || waveOffset > OFFSET_HEADERS - OFFSET_WAVE_DATA - WAVE_HEADER_SIZE)
            return;
        final int offset = OFFSET_WAVE_DATA + waveOffset;
        final int numLayers = this.readByte (offset + 9);
        if (numLayers == 0 || offset + WAVE_HEADER_SIZE + numLayers * LAYER_SIZE > OFFSET_HEADERS)
            return;
        final List<Layer> layers = new ArrayList<> (numLayers);
        for (int i = 0; i < numLayers; i++)
            layers.add (this.readLayer (offset + WAVE_HEADER_SIZE + i * LAYER_SIZE));
        this.waves.put (Integer.valueOf (index), new Wave (this.readName (offset, "Wave " + (index + 1)), getPlayedLayers (layers)));
    }


    /**
     * The device only plays the first 2 layers which match the key and the velocity. There are
     * waves which only collect the samples of a drum kit: all their layers have the full key range.
     * Remove the layers which are never played.
     *
     * @param layers All layers of a wave
     * @return The layers which are played by at least one key and velocity
     */
    private static List<Layer> getPlayedLayers (final List<Layer> layers)
    {
        final int [] [] numPlayed = new int [128] [128];
        final List<Layer> result = new ArrayList<> ();
        for (final Layer layer: layers)
        {
            boolean isPlayed = false;
            for (int key = layer.keyLow (); key <= Math.min (127, layer.keyHigh ()); key++)
                for (int velocity = Math.max (1, layer.velocityLow ()); velocity <= Math.min (127, layer.velocityHigh ()); velocity++)
                    if (numPlayed[key][velocity] < MAX_PLAYED_LAYERS)
                    {
                        numPlayed[key][velocity]++;
                        isPlayed = true;
                    }
            if (isPlayed)
                result.add (layer);
        }
        return result;
    }


    /**
     * Read a layer of a wave.
     *
     * @param offset The offset of the layer
     * @return The layer
     */
    private Layer readLayer (final int offset)
    {
        final int reference = this.data.getShort (offset) & 0xFFFF;
        final int panning = this.readByte (offset + 8);
        final double tuning = this.readByte (offset + 9) - Ex5Laws.CENTER + (this.readByte (offset + 10) - Ex5Laws.CENTER) / 128.0;
        return new Layer (reference & 0x3FFF, reference == UNUSED || reference >> 14 == 0, this.readByte (offset + 2), this.readByte (offset + 3), this.readByte (offset + 4), this.readByte (offset + 5), this.readByte (offset + 6), this.readByte (offset + 7), (panning & 0x7F) - Ex5Laws.CENTER, (panning & 0x80) != 0, tuning, this.readByte (offset + 11), this.data.getShort (offset + 12), this.data.getShort (offset + 14), this.data.getShort (offset + 16));
    }


    /**
     * Read an unsigned byte.
     *
     * @param offset The offset
     * @return The value
     */
    private int readByte (final int offset)
    {
        return this.data.get (offset) & 0xFF;
    }


    /**
     * Read an unsigned 24-bit value.
     *
     * @param offset The offset
     * @return The value
     */
    private int readInt24 (final int offset)
    {
        return this.readByte (offset) << 16 | this.data.getShort (offset + 1) & 0xFFFF;
    }


    /**
     * Read a name.
     *
     * @param offset The offset
     * @param defaultName The name to use if there is none
     * @return The name
     */
    private String readName (final int offset, final String defaultName)
    {
        final byte [] name = new byte [NAME_SIZE];
        this.data.get (offset, name);
        return cleanName (name, defaultName);
    }


    /**
     * Create a text from the characters of a name.
     *
     * @param name The characters
     * @param defaultName The name to use if there is none
     * @return The name
     */
    static String cleanName (final byte [] name, final String defaultName)
    {
        final StringBuilder sb = new StringBuilder ();
        for (final char c: new String (name, StandardCharsets.ISO_8859_1).toCharArray ())
            sb.append (c < ' ' || c > '~' ? ' ' : c);
        final String result = sb.toString ().trim ();
        return result.isEmpty () ? defaultName : result;
    }


    /**
     * Decode the audio of a sample.
     *
     * @param audio The stored audio
     * @param format The format of the audio
     * @return The 16-bit values
     */
    static short [] decode (final byte [] audio, final int format)
    {
        return switch (format >> 6)
        {
            case FORMAT_16_BIT -> decode16Bit (audio);
            case FORMAT_12_BIT -> decode12Bit (audio);
            case FORMAT_8_BIT -> decode8Bit (audio);
            default -> decodeCompressed (audio, format >> 3 & 7, format >> 1 & 3);
        };
    }


    /**
     * Decode big-endian 16-bit values.
     *
     * @param audio The stored audio
     * @return The 16-bit values
     */
    private static short [] decode16Bit (final byte [] audio)
    {
        final short [] result = new short [audio.length / 2];
        ByteBuffer.wrap (audio).asShortBuffer ().get (result);
        return result;
    }


    /**
     * Decode 12-bit values, 4 of them are packed into 6 bytes.
     *
     * @param audio The stored audio
     * @return The 16-bit values
     */
    private static short [] decode12Bit (final byte [] audio)
    {
        final short [] result = new short [audio.length / 6 * 4];
        for (int i = 0; i < result.length / 4; i++)
        {
            final int b0 = audio[6 * i] & 0xFF;
            final int b1 = audio[6 * i + 1] & 0xFF;
            final int b2 = audio[6 * i + 2] & 0xFF;
            final int b3 = audio[6 * i + 3] & 0xFF;
            final int b4 = audio[6 * i + 4] & 0xFF;
            final int b5 = audio[6 * i + 5] & 0xFF;
            result[4 * i] = (short) (((b0 & 0x0F) << 8 | b1) << 4);
            result[4 * i + 1] = (short) ((b3 << 4 | b0 >> 4) << 4);
            result[4 * i + 2] = (short) (((b5 & 0x0F) << 8 | b2) << 4);
            result[4 * i + 3] = (short) ((b4 << 4 | b5 >> 4) << 4);
        }
        return result;
    }


    /**
     * Decode 8-bit values.
     *
     * @param audio The stored audio
     * @return The 16-bit values
     */
    private static short [] decode8Bit (final byte [] audio)
    {
        final short [] result = new short [audio.length];
        for (int i = 0; i < audio.length; i++)
            result[i] = (short) (audio[i] << 8);
        return result;
    }


    /**
     * Decode the compressed format. Each byte contains the difference to the value which is
     * predicted from the previous 2 values.
     *
     * @param audio The stored audio
     * @param scaling The number of the lowest bits which are not stored
     * @param mode How much of the previous difference is predicted: 0 = 7/8, 1 = 3/4, 2 = 1/2, 3 =
     *            nothing
     * @return The 16-bit values
     */
    private static short [] decodeCompressed (final byte [] audio, final int scaling, final int mode)
    {
        final int shift = 3 - mode;
        final int factor = (1 << shift) - 1;
        final int maximum = 0x7FFF >> scaling << scaling;

        final short [] result = new short [audio.length];
        int value = 0;
        int prediction = 0;
        int remainder = 0;
        for (int i = 0; i < audio.length; i++)
        {
            final int previous = value >> scaling;
            value = Math.clamp ((long) (previous + prediction + expand (audio[i] & 0xFF)) << scaling, -0x8000, maximum);
            result[i] = (short) value;
            final int sum = ((value >> scaling) - previous) * factor + remainder;
            prediction = sum >> shift;
            remainder = sum & (1 << shift) - 1;
            if (remainder != 0)
                remainder -= 1 << shift;
        }
        return result;
    }


    /**
     * Expand a value of the compressed format.
     *
     * @param value The stored value
     * @return The difference
     */
    private static int expand (final int value)
    {
        // This would be the negative zero
        if (value == 0x80)
            return 0x88;
        final int segment = value >> 5 & 3;
        final int magnitude = ((value & 0x1F) << segment) + SEGMENTS[segment];
        return (value & 0x80) == 0 ? magnitude : -magnitude;
    }
}
