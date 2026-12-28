// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.media;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;


/**
 * Reads the duration, sample rate and number of channels of the first audio track of a MP4 or
 * QuickTime (MOV) file. Only the 'moov' box is read, the media data itself is skipped.
 *
 * @author Jürgen Moßgraber
 */
public class Mp4AudioInfo
{
    /** The largest 'moov' box which is read into memory. */
    private static final long MAX_MOVIE_BOX_SIZE = 64L * 1024 * 1024;

    private final double      duration;
    private final int         sampleRate;
    private final int         channels;


    /**
     * Constructor.
     *
     * @param duration The duration in seconds, -1 if unknown
     * @param sampleRate The sample rate
     * @param channels The number of channels
     */
    private Mp4AudioInfo (final double duration, final int sampleRate, final int channels)
    {
        this.duration = duration;
        this.sampleRate = sampleRate;
        this.channels = channels;
    }


    /**
     * Get the duration of the audio track.
     *
     * @return The duration in seconds, -1 if unknown
     */
    public double getDuration ()
    {
        return this.duration;
    }


    /**
     * Get the sample rate of the audio track.
     *
     * @return The sample rate
     */
    public int getSampleRate ()
    {
        return this.sampleRate;
    }


    /**
     * Get the number of channels of the audio track.
     *
     * @return The number of channels
     */
    public int getChannels ()
    {
        return this.channels;
    }


    /**
     * Read the information about the first audio track of a MP4 or QuickTime file.
     *
     * @param file The file to read
     * @return The information or null if the file does not contain an audio track
     * @throws IOException The file could not be read or is not a MP4 or QuickTime file
     */
    public static Mp4AudioInfo read (final File file) throws IOException
    {
        final ByteBuffer movie = readMovieBox (file);
        try
        {
            return parseMovie (movie);
        }
        catch (final BufferUnderflowException | IllegalArgumentException | IndexOutOfBoundsException ex)
        {
            throw new IOException ("Corrupted MP4 file: " + file.getName (), ex);
        }
    }


    /**
     * Find the 'moov' box among the top level boxes and read its content.
     *
     * @param file The file
     * @return The content of the box
     * @throws IOException The file could not be read or has no 'moov' box
     */
    private static ByteBuffer readMovieBox (final File file) throws IOException
    {
        try (final RandomAccessFile in = new RandomAccessFile (file, "r"))
        {
            final long fileLength = in.length ();
            long position = 0;
            while (position + 8 <= fileLength)
            {
                in.seek (position);
                long size = in.readInt () & 0xFFFFFFFFL;
                final String type = readType (in);
                int headerSize = 8;
                if (size == 1)
                {
                    size = in.readLong ();
                    headerSize = 16;
                }
                else if (size == 0)
                    size = fileLength - position;
                if (size < headerSize || position + size > fileLength)
                    throw new IOException ("Not a MP4 file or corrupted: " + file.getName ());

                if ("moov".equals (type))
                {
                    final long contentSize = size - headerSize;
                    if (contentSize > MAX_MOVIE_BOX_SIZE)
                        throw new IOException ("MP4 movie header is too large: " + file.getName ());
                    final byte [] content = new byte [(int) contentSize];
                    in.readFully (content);
                    return ByteBuffer.wrap (content);
                }
                position += size;
            }
        }
        throw new IOException ("Not a MP4 file or no movie header found: " + file.getName ());
    }


    private static String readType (final RandomAccessFile in) throws IOException
    {
        final byte [] type = new byte [4];
        in.readFully (type);
        return new String (type, StandardCharsets.ISO_8859_1);
    }


    /**
     * Parse the content of the 'moov' box.
     *
     * @param movie The content of the 'moov' box
     * @return The information about the first audio track or null if there is none
     */
    private static Mp4AudioInfo parseMovie (final ByteBuffer movie)
    {
        long movieTimescale = 0;
        long fragmentDuration = 0;
        Mp4AudioInfo audioTrack = null;

        while (movie.remaining () >= 8)
        {
            final Box box = nextBox (movie);
            switch (box.type ())
            {
                case "mvhd":
                    movieTimescale = readTimescaleAndDuration (box.content ())[0];
                    break;

                case "mvex":
                    final ByteBuffer movieExtends = findBox (box.content (), "mehd");
                    if (movieExtends != null)
                    {
                        final int version = movieExtends.get () & 0xFF;
                        skip (movieExtends, 3);
                        fragmentDuration = version == 1 ? movieExtends.getLong () : movieExtends.getInt () & 0xFFFFFFFFL;
                    }
                    break;

                case "trak":
                    if (audioTrack == null)
                        audioTrack = parseTrack (box.content (), movieTimescale);
                    break;

                default:
                    // Not needed
                    break;
            }
        }

        if (audioTrack == null)
            return null;

        // Fragmented files may have no duration in the track header
        if (audioTrack.duration <= 0 && fragmentDuration > 0 && movieTimescale > 0)
            return new Mp4AudioInfo ((double) fragmentDuration / movieTimescale, audioTrack.sampleRate, audioTrack.channels);
        return audioTrack;
    }


    /**
     * Parse a 'trak' box.
     *
     * @param track The content of the 'trak' box
     * @param movieTimescale The time scale of the movie, 0 if unknown
     * @return The information or null if it is not an audio track
     */
    private static Mp4AudioInfo parseTrack (final ByteBuffer track, final long movieTimescale)
    {
        final ByteBuffer media = findBox (track.duplicate (), "mdia");
        if (media == null)
            return null;

        final ByteBuffer handler = findBox (media.duplicate (), "hdlr");
        if (handler == null)
            return null;
        // Version, flags and pre-defined
        skip (handler, 8);
        final byte [] handlerType = new byte [4];
        handler.get (handlerType);
        if (!"soun".equals (new String (handlerType, StandardCharsets.ISO_8859_1)))
            return null;

        final ByteBuffer mediaHeader = findBox (media.duplicate (), "mdhd");
        final ByteBuffer sampleDescription = findBox (findBox (findBox (media.duplicate (), "minf"), "stbl"), "stsd");
        if (mediaHeader == null || sampleDescription == null)
            return null;

        final long [] timescaleAndDuration = readTimescaleAndDuration (mediaHeader);
        final long timescale = timescaleAndDuration[0];
        double duration = timescale > 0 && timescaleAndDuration[1] > 0 ? (double) timescaleAndDuration[1] / timescale : -1;

        // An edit list removes e.g. the encoder delay of AAC from the played range
        final long editDuration = readEditDuration (findBox (findBox (track.duplicate (), "edts"), "elst"));
        if (editDuration > 0 && movieTimescale > 0)
            duration = (double) editDuration / movieTimescale;

        // Version, flags and entry count
        skip (sampleDescription, 8);
        final ByteBuffer entry = nextBox (sampleDescription).content ();
        // Reserved and data reference index
        skip (entry, 6 + 2);
        final int version = entry.getShort () & 0xFFFF;
        // Revision level and vendor
        skip (entry, 2 + 4);
        int channels = entry.getShort () & 0xFFFF;
        // Sample size, compression ID and packet size
        skip (entry, 2 + 2 + 2);
        int sampleRate = entry.getInt () >>> 16;

        // QuickTime sound description version 2 stores the values in additional fields
        if (version == 2)
        {
            // Size of the structure
            skip (entry, 4);
            sampleRate = (int) Math.round (entry.getDouble ());
            channels = entry.getInt ();
        }

        // The field is too small for sample rates above 65535 Hz, the media time scale usually
        // matches the sample rate
        if (sampleRate == 0 && timescale <= Integer.MAX_VALUE)
            sampleRate = (int) timescale;

        return new Mp4AudioInfo (duration, sampleRate, channels);
    }


    /**
     * Sum up the durations of all edits of an 'elst' box which play media (empty edits are
     * ignored).
     *
     * @param editList The content of the 'elst' box, might be null
     * @return The duration in the time scale of the movie, 0 if there is no edit list
     */
    private static long readEditDuration (final ByteBuffer editList)
    {
        if (editList == null)
            return 0;
        final int version = editList.get () & 0xFF;
        // Flags
        skip (editList, 3);
        final long entryCount = editList.getInt () & 0xFFFFFFFFL;
        long duration = 0;
        for (long i = 0; i < entryCount; i++)
        {
            final long segmentDuration = version == 1 ? editList.getLong () : editList.getInt () & 0xFFFFFFFFL;
            final long mediaTime = version == 1 ? editList.getLong () : editList.getInt ();
            // Media rate
            skip (editList, 4);
            if (mediaTime != -1)
                duration += segmentDuration;
        }
        return duration;
    }


    /**
     * Read the time scale and the duration of a 'mvhd' or 'mdhd' box.
     *
     * @param box The content of the box
     * @return The time scale and duration
     */
    private static long [] readTimescaleAndDuration (final ByteBuffer box)
    {
        final int version = box.get () & 0xFF;
        // Flags
        skip (box, 3);
        if (version == 1)
        {
            // Creation and modification time
            skip (box, 16);
            final long timescale = box.getInt () & 0xFFFFFFFFL;
            return new long []
            {
                timescale,
                box.getLong ()
            };
        }

        // Creation and modification time
        skip (box, 8);
        final long timescale = box.getInt () & 0xFFFFFFFFL;
        final long duration = box.getInt () & 0xFFFFFFFFL;
        return new long []
        {
            timescale,
            // All bits set means unknown
            duration == 0xFFFFFFFFL ? 0 : duration
        };
    }


    /**
     * Search for a child box.
     *
     * @param parent The content of the parent box, might be null
     * @param type The type of the box to find
     * @return The content of the found box or null
     */
    private static ByteBuffer findBox (final ByteBuffer parent, final String type)
    {
        if (parent == null)
            return null;
        while (parent.remaining () >= 8)
        {
            final Box box = nextBox (parent);
            if (type.equals (box.type ()))
                return box.content ();
        }
        return null;
    }


    /**
     * Read the next box.
     *
     * @param parent The parent content, its position is moved behind the box
     * @return The type and the content of the box
     */
    private static Box nextBox (final ByteBuffer parent)
    {
        final int start = parent.position ();
        long size = parent.getInt () & 0xFFFFFFFFL;
        final byte [] type = new byte [4];
        parent.get (type);
        if (size == 1)
            size = parent.getLong ();
        else if (size == 0)
            size = (long) parent.limit () - start;
        final int headerSize = parent.position () - start;
        if (size < headerSize || size > parent.limit () - start)
            throw new IllegalArgumentException ("Invalid box size");

        final ByteBuffer content = parent.slice (parent.position (), (int) size - headerSize);
        parent.position (start + (int) size);
        return new Box (new String (type, StandardCharsets.ISO_8859_1), content);
    }


    private static void skip (final ByteBuffer buffer, final int count)
    {
        if (count > buffer.remaining ())
            throw new BufferUnderflowException ();
        buffer.position (buffer.position () + count);
    }


    /**
     * A box of the MP4 file.
     *
     * @param type The four character type of the box
     * @param content The content of the box without the header
     */
    private record Box (String type, ByteBuffer content)
    {
    }
}
