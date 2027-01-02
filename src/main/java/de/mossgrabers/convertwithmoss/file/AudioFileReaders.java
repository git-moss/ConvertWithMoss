// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.ServiceLoader;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.UnsupportedAudioFileException;
import javax.sound.sampled.spi.AudioFileReader;


/**
 * Replaces the methods of AudioSystem to open audio files. AudioSystem asks all installed readers
 * but their order depends on how the application is started (class path or modules). This is a
 * problem since the MP3 reader also accepts WAV files which contain another chunk (e.g. JUNK or
 * bext) before the format chunk. Therefore, the readers of Java (WAV, AIFF, AU) are always asked
 * first and the MP3 reader is only asked if no other one supports the file.
 *
 * @author Jürgen Moßgraber
 */
public final class AudioFileReaders
{
    private static final String                MP3_READER_PACKAGE = "javazoom.";
    private static final List<AudioFileReader> READERS            = loadReaders ();


    /**
     * Private due to helper class.
     */
    private AudioFileReaders ()
    {
        // Intentionally empty
    }


    /**
     * Get the format of an audio file but do not check if it is a MP3 file. The MP3 reader searches
     * the whole file for a frame, which is slow for all files with an unknown format and might also
     * find one by accident. Use Mp3FileSampleData for MP3 files instead.
     *
     * @param file The audio file
     * @return The format
     * @throws UnsupportedAudioFileException No reader supports the file
     * @throws IOException Could not read the file
     */
    public static AudioFileFormat getSampleFileFormat (final File file) throws UnsupportedAudioFileException, IOException
    {
        for (final AudioFileReader reader: READERS)
            if (!isMp3Reader (reader))
                try
                {
                    return reader.getAudioFileFormat (file);
                }
                catch (final UnsupportedAudioFileException _)
                {
                    // Try the next one
                }
        throw new UnsupportedAudioFileException ("File of unsupported format");
    }


    /**
     * Get the format of an audio file.
     *
     * @param file The audio file
     * @return The format
     * @throws UnsupportedAudioFileException No reader supports the file
     * @throws IOException Could not read the file
     */
    public static AudioFileFormat getAudioFileFormat (final File file) throws UnsupportedAudioFileException, IOException
    {
        for (final AudioFileReader reader: READERS)
            try
            {
                return reader.getAudioFileFormat (file);
            }
            catch (final UnsupportedAudioFileException _)
            {
                // Try the next one
            }
        throw new UnsupportedAudioFileException ("File of unsupported format");
    }


    /**
     * Get the format of an audio file.
     *
     * @param in The stream to read the audio file from, must support mark and reset
     * @return The format
     * @throws UnsupportedAudioFileException No reader supports the file
     * @throws IOException Could not read from the stream
     */
    public static AudioFileFormat getAudioFileFormat (final InputStream in) throws UnsupportedAudioFileException, IOException
    {
        for (final AudioFileReader reader: READERS)
            try
            {
                return reader.getAudioFileFormat (in);
            }
            catch (final UnsupportedAudioFileException _)
            {
                // Try the next one
            }
        throw new UnsupportedAudioFileException ("Stream of unsupported format");
    }


    /**
     * Open an audio file.
     *
     * @param in The stream to read the audio file from, must support mark and reset
     * @return The stream with the audio data
     * @throws UnsupportedAudioFileException No reader supports the file
     * @throws IOException Could not read from the stream
     */
    public static AudioInputStream getAudioInputStream (final InputStream in) throws UnsupportedAudioFileException, IOException
    {
        for (final AudioFileReader reader: READERS)
            try
            {
                return reader.getAudioInputStream (in);
            }
            catch (final UnsupportedAudioFileException _)
            {
                // Try the next one
            }
        throw new UnsupportedAudioFileException ("Stream of unsupported format");
    }


    private static List<AudioFileReader> loadReaders ()
    {
        final List<AudioFileReader> readers = new ArrayList<> ();
        for (final AudioFileReader reader: ServiceLoader.load (AudioFileReader.class, AudioFileReaders.class.getClassLoader ()))
            readers.add (reader);
        readers.sort (Comparator.comparingInt (AudioFileReaders::getOrder));
        return readers;
    }


    private static int getOrder (final AudioFileReader reader)
    {
        if (AudioFileReader.class.getModule ().equals (reader.getClass ().getModule ()))
            return 0;
        return isMp3Reader (reader) ? 2 : 1;
    }


    private static boolean isMp3Reader (final AudioFileReader reader)
    {
        return reader.getClass ().getName ().startsWith (MP3_READER_PACKAGE);
    }
}
