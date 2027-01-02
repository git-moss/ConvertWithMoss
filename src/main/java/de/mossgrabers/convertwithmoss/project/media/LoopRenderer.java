// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.media;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioFormat.Encoding;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.file.AudioFileReaders;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.AudioPart;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.Fade;


/**
 * Renders the audio of a track to a WAV file, which can be used as a loop on the Bento.
 *
 * @author Jürgen Moßgraber
 */
public class LoopRenderer
{
    private static final int    DEFAULT_SAMPLE_RATE    = 48000;
    /** The maximum relative difference of play rates to be considered identical. */
    private static final double RATE_TOLERANCE         = 0.0005;
    /** Additional frames which are read for the interpolation. */
    private static final int    PADDING                = 2;
    private static final int    BUFFER_SIZE            = 1 << 16;
    private static final int    FRAMES_PER_BLOCK       = 4096;
    private static final int    MAXIMUM_EMPTY_READS    = 100;

    private static final int    MP3_INFO_SIZE          = 200;
    private static final int    MP3_DECODER_DELAY      = 529;

    private static final int    WAVE_FORMAT_PCM        = 0x0001;
    private static final int    WAVE_FORMAT_FLOAT      = 0x0003;
    private static final int    WAVE_FORMAT_EXTENSIBLE = 0xFFFE;

    private final INotifier     notifier;
    private final IMediaFiles   mediaFiles;
    private final Set<String>   brokenFiles            = new HashSet<> ();


    /** The decoded part of an audio file. */
    private static class Samples
    {
        /** The left and right channel, both are identical if mono. */
        float [] [] channels;
        /** The position of the first frame in the file. */
        long        firstFrame;
        int         sampleRate;
        boolean     isMono;
    }


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param mediaFiles Access to the audio files
     */
    public LoopRenderer (final INotifier notifier, final IMediaFiles mediaFiles)
    {
        this.notifier = notifier;
        this.mediaFiles = mediaFiles;
    }


    /**
     * Render the audio parts into 1 file. The Bento stretches a loop to the tempo of the project.
     * Therefore, the audio is not stretched if all parts have the same play rate.
     *
     * @param parts The parts, might be empty which creates a silent file
     * @param length The length of the result in beats
     * @param tempo The tempo of the source project
     * @param trackName The name of the track for logging
     * @param outputFile The file to write
     * @return The number of frames
     * @throws IOException Could not write the file
     */
    public int render (final List<AudioPart> parts, final double length, final double tempo, final String trackName, final File outputFile) throws IOException
    {
        // Use the play rate of the longest part
        double playRate = 1;
        double maximumLength = 0;
        for (final AudioPart part: parts)
            if (part.end () - part.start () > maximumLength)
            {
                maximumLength = part.end () - part.start ();
                playRate = getPlayRate (part, tempo);
            }

        final double secondsPerBeat = playRate * 60.0 / tempo;
        int sampleRate = 0;
        int numberOfFrames = 0;
        boolean isMono = true;
        float [] [] output = null;
        boolean hasPitchChange = false;
        for (final AudioPart part: parts)
        {
            final Samples samples = this.read (part, trackName);
            if (samples == null)
                continue;
            if (output == null)
            {
                sampleRate = samples.sampleRate;
                numberOfFrames = (int) Math.round (length * secondsPerBeat * sampleRate);
                output = new float [2] [numberOfFrames];
            }
            isMono &= samples.isMono;

            double rate = getPlayRate (part, tempo) / playRate;
            if (Math.abs (rate - 1) < RATE_TOLERANCE)
                rate = 1;
            else
                hasPitchChange = true;
            mix (samples, part, output, sampleRate, secondsPerBeat, rate);
        }
        if (hasPitchChange)
            this.notifier.logError ("IDS_BENTO_DIFFERENT_PLAY_RATES", trackName, outputFile.getName ());

        if (output == null)
        {
            sampleRate = DEFAULT_SAMPLE_RATE;
            numberOfFrames = (int) Math.round (length * 60.0 / tempo * sampleRate);
            output = new float [2] [numberOfFrames];
        }
        write (output, isMono ? 1 : 2, sampleRate, outputFile);
        return numberOfFrames;
    }


    private static double getPlayRate (final AudioPart part, final double tempo)
    {
        return (part.sourceEnd () - part.sourceStart ()) / ((part.end () - part.start ()) * 60.0 / tempo);
    }


    private static void mix (final Samples samples, final AudioPart part, final float [] [] output, final int sampleRate, final double secondsPerBeat, final double rate)
    {
        final double framesPerBeat = secondsPerBeat * sampleRate;
        final int startFrame = (int) Math.round (part.start () * framesPerBeat);
        final int endFrame = Math.min (output[0].length, (int) Math.round (part.end () * framesPerBeat));
        final double step = rate * samples.sampleRate / sampleRate;
        double sourceStart = part.sourceStart () * samples.sampleRate - samples.firstFrame;
        // No interpolation necessary, this creates an identical copy
        if (step == 1)
            sourceStart = Math.round (sourceStart);

        for (int frame = startFrame; frame < endFrame; frame++)
        {
            double volume = part.volume ();
            for (final Fade fade: part.fades ())
                volume *= fade.getVolume (frame / framesPerBeat);
            final double sourcePosition = sourceStart + (frame - startFrame) * step;
            output[0][frame] += (float) (volume * interpolate (samples.channels[0], sourcePosition));
            output[1][frame] += (float) (volume * interpolate (samples.channels[1], sourcePosition));
        }
    }


    /**
     * Cubic interpolation (Hermite).
     *
     * @param values The values
     * @param position The position
     * @return The interpolated value
     */
    private static double interpolate (final float [] values, final double position)
    {
        final int index = (int) Math.floor (position);
        final double fraction = position - index;
        final double value = get (values, index);
        if (fraction == 0)
            return value;
        final double previous = get (values, index - 1);
        final double next = get (values, index + 1);
        final double afterNext = get (values, index + 2);
        final double c1 = 0.5 * (next - previous);
        final double c2 = previous - 2.5 * value + 2.0 * next - 0.5 * afterNext;
        final double c3 = 0.5 * (afterNext - previous) + 1.5 * (value - next);
        return ((c3 * fraction + c2) * fraction + c1) * fraction + value;
    }


    private static double get (final float [] values, final int index)
    {
        return index < 0 || index >= values.length ? 0 : values[index];
    }


    /**
     * Read the part of the audio file which is played.
     *
     * @param part The part
     * @param trackName The name of the track for logging
     * @return The samples, null if the file could not be read
     */
    private Samples read (final AudioPart part, final String trackName)
    {
        final String path = part.path ();
        if (this.brokenFiles.contains (path))
            return null;

        try (final InputStream in = new BufferedInputStream (this.mediaFiles.stream (path), BUFFER_SIZE); final AudioInputStream fileStream = open (in); final AudioInputStream audioStream = decode (fileStream))
        {
            final AudioFormat format = audioStream.getFormat ();
            final Samples samples = new Samples ();
            samples.sampleRate = (int) format.getSampleRate ();
            samples.isMono = format.getChannels () == 1;
            samples.firstFrame = Math.max (0, (long) Math.floor (part.sourceStart () * samples.sampleRate) - PADDING);
            final int numberOfFrames = (int) ((long) Math.ceil (part.sourceEnd () * samples.sampleRate) + PADDING - samples.firstFrame);
            if (format.getChannels () > 2)
                this.notifier.logError ("IDS_BENTO_MORE_THAN_2_CHANNELS", trackName, path);

            samples.channels = new float [2] [numberOfFrames];
            readFrames (audioStream, samples, path.toLowerCase (Locale.ROOT).endsWith (".mp3") ? this.readMp3Delay (path) : 0);
            return samples;
        }
        catch (final FileNotFoundException _)
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", path);
        }
        catch (final UnsupportedAudioFileException | IOException | IllegalArgumentException | IndexOutOfBoundsException _)
        {
            this.notifier.logError ("IDS_NOTIFY_UNKNOWN_AUDIO_FORMAT", path);
        }
        this.brokenFiles.add (path);
        return null;
    }


    /**
     * Read the frames. The streams of the decoders have some restrictions: Not all of them can skip
     * data and the one for FLAC returns no data if less than a block is requested. Therefore,
     * always request full blocks.
     *
     * @param audioStream The stream
     * @param samples The samples to fill. If the file is shorter the rest is silent
     * @param delay The number of frames to ignore at the start of the stream
     * @throws IOException Could not read the file
     */
    private static void readFrames (final AudioInputStream audioStream, final Samples samples, final int delay) throws IOException
    {
        final AudioFormat format = audioStream.getFormat ();
        final int frameSize = format.getFrameSize ();
        final int rightOffset = samples.isMono ? 0 : frameSize / format.getChannels ();
        final byte [] buffer = new byte [FRAMES_PER_BLOCK * frameSize];
        final ByteBuffer data = ByteBuffer.wrap (buffer).order (format.isBigEndian () ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);

        long position = -samples.firstFrame - delay;
        int available = 0;
        int emptyReads = 0;
        while (position < samples.channels[0].length)
        {
            final int size = audioStream.read (buffer, available, buffer.length - available);
            if (size < 0)
                return;
            emptyReads = size == 0 ? emptyReads + 1 : 0;
            if (emptyReads > MAXIMUM_EMPTY_READS)
                throw new IOException ();

            available += size;
            final int count = available / frameSize;
            for (int i = 0; i < count; i++)
            {
                if (position >= 0 && position < samples.channels[0].length)
                {
                    samples.channels[0][(int) position] = readSample (data, i * frameSize, format);
                    samples.channels[1][(int) position] = readSample (data, i * frameSize + rightOffset, format);
                }
                position++;
            }
            // Keep an incomplete frame
            available -= count * frameSize;
            System.arraycopy (buffer, count * frameSize, buffer, 0, available);
        }
    }


    /**
     * The decoder adds silence to the start of a MP3 file. Its length is only known if the file
     * starts with an info frame, which is written by most encoders.
     *
     * @param path The path of the MP3 file
     * @return The number of frames
     * @throws IOException Could not read the file
     */
    private int readMp3Delay (final String path) throws IOException
    {
        try (final InputStream in = new BufferedInputStream (this.mediaFiles.stream (path), BUFFER_SIZE))
        {
            byte [] header = in.readNBytes (10);
            if (header.length == 10 && header[0] == 'I' && header[1] == 'D' && header[2] == '3')
            {
                in.skipNBytes ((header[6] & 0x7F) << 21 | (header[7] & 0x7F) << 14 | (header[8] & 0x7F) << 7 | header[9] & 0x7F);
                header = in.readNBytes (10);
            }
            if (header.length < 10 || (header[0] & 0xFF) != 0xFF)
                return 0;

            final byte [] frame = in.readNBytes (MP3_INFO_SIZE);
            final String text = new String (frame, StandardCharsets.ISO_8859_1);
            final int infoPosition = Math.max (text.indexOf ("Info"), text.indexOf ("Xing"));
            // The tag is directly after the side information
            if (infoPosition < 0 || infoPosition > 32)
                return 0;
            // MPEG 1 has 1152 frames, MPEG 2 only the half
            final int infoFrames = (header[1] >> 3 & 3) == 3 ? 1152 : 576;
            final int delayPosition = infoPosition + 141;
            if (delayPosition + 1 >= frame.length)
                return infoFrames;
            final int encoderDelay = (frame[delayPosition] & 0xFF) << 4 | (frame[delayPosition + 1] & 0xFF) >> 4;
            return encoderDelay == 0 ? infoFrames : infoFrames + encoderDelay + MP3_DECODER_DELAY;
        }
        catch (final EOFException _)
        {
            return 0;
        }
    }


    /**
     * Open an audio file. WAV files are not opened with the AudioSystem since the providers for the
     * other formats interfere: Several WAV files (e.g. with 32 bit float) cannot be opened or are
     * detected as MP3.
     *
     * @param in The stream of the file, must support mark
     * @return The stream, might be compressed
     * @throws IOException Could not read the file
     * @throws UnsupportedAudioFileException The format is not supported
     */
    private static AudioInputStream open (final InputStream in) throws IOException, UnsupportedAudioFileException
    {
        in.mark (12);
        final byte [] header = in.readNBytes (12);
        final String type = header.length < 12 ? "" : new String (header, 0, 4, StandardCharsets.US_ASCII) + new String (header, 8, 4, StandardCharsets.US_ASCII);
        if ("RIFFWAVE".equals (type) || "RF64WAVE".equals (type))
            return openWave (in);
        in.reset ();
        return AudioFileReaders.getAudioInputStream (in);
    }


    private static AudioInputStream openWave (final InputStream in) throws IOException, UnsupportedAudioFileException
    {
        AudioFormat format = null;
        while (true)
        {
            final byte [] chunkHeader = in.readNBytes (8);
            if (chunkHeader.length < 8)
                throw new UnsupportedAudioFileException ();
            final String chunkID = new String (chunkHeader, 0, 4, StandardCharsets.US_ASCII);
            final long size = ByteBuffer.wrap (chunkHeader).order (ByteOrder.LITTLE_ENDIAN).getInt (4) & 0xFFFFFFFFL;
            if ("data".equals (chunkID))
            {
                if (format == null)
                    throw new UnsupportedAudioFileException ();
                // The size is not set if the file was not closed properly or if it is larger than
                // 4GB
                final boolean hasSize = size > 0 && size < 0xFFFFFFFFL;
                return new AudioInputStream (in, format, hasSize ? size / format.getFrameSize () : AudioSystem.NOT_SPECIFIED);
            }
            // Chunks are padded to an even size
            final long paddedSize = size + (size & 1);
            if ("fmt ".equals (chunkID))
                format = readWaveFormat (in.readNBytes ((int) Math.min (paddedSize, 1024)));
            else
                in.skipNBytes (paddedSize);
        }
    }


    private static AudioFormat readWaveFormat (final byte [] chunk) throws UnsupportedAudioFileException
    {
        if (chunk.length < 16)
            throw new UnsupportedAudioFileException ();
        final ByteBuffer data = ByteBuffer.wrap (chunk).order (ByteOrder.LITTLE_ENDIAN);
        int formatTag = data.getShort (0) & 0xFFFF;
        // The real format is stored in the extension
        if (formatTag == WAVE_FORMAT_EXTENSIBLE && chunk.length >= 26)
            formatTag = data.getShort (24) & 0xFFFF;
        final int channels = data.getShort (2);
        final int sampleRate = data.getInt (4);
        final int frameSize = data.getShort (12);
        if (formatTag != WAVE_FORMAT_PCM && formatTag != WAVE_FORMAT_FLOAT || channels <= 0 || sampleRate <= 0 || frameSize < channels)
            throw new UnsupportedAudioFileException ();
        final int sampleSize = frameSize / channels * 8;
        final Encoding integerEncoding = sampleSize == 8 ? Encoding.PCM_UNSIGNED : Encoding.PCM_SIGNED;
        return new AudioFormat (formatTag == WAVE_FORMAT_FLOAT ? Encoding.PCM_FLOAT : integerEncoding, sampleRate, sampleSize, channels, frameSize, sampleRate, false);
    }


    /**
     * Convert compressed audio (e.g. MP3) to uncompressed audio.
     *
     * @param audioStream The stream
     * @return The stream with uncompressed audio
     */
    private static AudioInputStream decode (final AudioInputStream audioStream)
    {
        final AudioFormat format = audioStream.getFormat ();
        final Encoding encoding = format.getEncoding ();
        if (Encoding.PCM_SIGNED.equals (encoding) || Encoding.PCM_UNSIGNED.equals (encoding) || Encoding.PCM_FLOAT.equals (encoding))
            return audioStream;
        final int channels = format.getChannels ();
        // FLAC can only be converted with the same resolution, it is not known for MP3 and OGG
        final int sampleSize = format.getSampleSizeInBits () > 0 ? format.getSampleSizeInBits () : 16;
        return AudioSystem.getAudioInputStream (new AudioFormat (Encoding.PCM_SIGNED, format.getSampleRate (), sampleSize, channels, channels * sampleSize / 8, format.getSampleRate (), false), audioStream);
    }


    private static float readSample (final ByteBuffer data, final int offset, final AudioFormat format)
    {
        final boolean isFloat = Encoding.PCM_FLOAT.equals (format.getEncoding ());
        switch (format.getFrameSize () / format.getChannels ())
        {
            case 1:
                return Encoding.PCM_UNSIGNED.equals (format.getEncoding ()) ? ((data.get (offset) & 0xFF) - 128) / 128f : data.get (offset) / 128f;
            case 2:
                return data.getShort (offset) / 32768f;
            case 3:
                final boolean isBigEndian = format.isBigEndian ();
                final int high = data.get (isBigEndian ? offset : offset + 2);
                final int low = data.get (isBigEndian ? offset + 2 : offset) & 0xFF;
                return (high << 16 | (data.get (offset + 1) & 0xFF) << 8 | low) / 8388608f;
            case 4:
                return isFloat ? data.getFloat (offset) : data.getInt (offset) / 2147483648f;
            case 8:
                if (isFloat)
                    return (float) data.getDouble (offset);
                break;
            default:
                break;
        }
        throw new IllegalArgumentException (format.toString ());
    }


    /**
     * Write a WAV file with 24 bit.
     *
     * @param samples The samples of the 2 channels
     * @param channels The number of channels to write
     * @param sampleRate The sample rate
     * @param outputFile The file to write
     * @throws IOException Could not write the file
     */
    private static void write (final float [] [] samples, final int channels, final int sampleRate, final File outputFile) throws IOException
    {
        final int numberOfFrames = samples[0].length;
        final int frameSize = channels * 3;
        final byte [] data = new byte [numberOfFrames * frameSize];
        int position = 0;
        for (int frame = 0; frame < numberOfFrames; frame++)
            for (int channel = 0; channel < channels; channel++)
            {
                final int value = (int) Math.clamp (Math.round (samples[channel][frame] * 8388608.0), -8388608L, 8388607L);
                data[position++] = (byte) value;
                data[position++] = (byte) (value >> 8);
                data[position++] = (byte) (value >> 16);
            }
        final AudioFormat format = new AudioFormat (Encoding.PCM_SIGNED, sampleRate, 24, channels, frameSize, sampleRate, false);
        try (final AudioInputStream audioStream = new AudioInputStream (new ByteArrayInputStream (data), format, numberOfFrames))
        {
            AudioSystem.write (audioStream, AudioFileFormat.Type.WAVE, outputFile);
        }
    }
}
