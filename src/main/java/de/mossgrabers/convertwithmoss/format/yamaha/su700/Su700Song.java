// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.su700;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;


/**
 * A song of the Yamaha SU700: 40 tracks, each of which plays one sample. The names of the samples
 * are in the list of the songs (SONGCONT.DAT), the settings of the tracks in the song file (*.SSQ).
 *
 * @author Jürgen Moßgraber
 */
class Su700Song
{
    /** The number of tracks which play samples. */
    static final int             NUM_TRACKS          = 40;
    /** The size of the list of the songs. */
    static final int             SONG_LIST_SIZE      = 7400;

    private static final int     NUM_SONGS           = 20;
    private static final int     SONG_ENTRY_SIZE     = 370;
    private static final int     NAME_ENTRY_SIZE     = 9;
    private static final int     NAME_SIZE           = 8;
    private static final int     OFFSET_STATE        = 369;

    /** The tracks 1 to 8 play their sample as a loop. */
    private static final int     NUM_LOOP_TRACKS     = 8;
    private static final int     TRACK_SIZE          = 64;
    private static final int     NO_SAMPLE           = 0xFF;
    private static final int     NUM_SCENES          = 8;
    private static final int     SCENE_SIZE          = 882;
    private static final int     UNUSED_SCENE        = 0xFFFF;
    private static final int     SCENE_TRACK_SIZE    = 22;

    /** The settings of a new track, which are used if there is no scene. */
    private static final byte [] DEFAULT_SETTINGS    =
    {
        100,
        0,
        64,
        0,
        45,
        0,
        0,
        0,
        0,
        25,
        0,
        0,
        0,
        64,
        54,
        64,
        12,
        127,
        16,
        0,
        0,
        0
    };
    /** The attack of a new track which plays a loop. */
    private static final byte    DEFAULT_LOOP_ATTACK = 24;

    private final String         name;
    private int                  tempo               = 0;
    private final Track []       tracks              = new Track [NUM_TRACKS];


    /**
     * A track.
     */
    static class Track
    {
        private final boolean isLoop;
        private String        sampleName     = "";
        private boolean       isPitchTracked = false;
        private int           filterType     = 0;
        private int           lfoWaveform    = 2;
        private int           sampleTempo    = 0;
        private byte []       settings;


        /**
         * Constructor.
         *
         * @param isLoop True if the sample is played as a loop
         */
        Track (final boolean isLoop)
        {
            this.isLoop = isLoop;
            this.settings = DEFAULT_SETTINGS.clone ();
            if (isLoop)
                this.settings[3] = DEFAULT_LOOP_ATTACK;
        }


        /**
         * Test if the sample is played as a loop.
         *
         * @return True if it is a LOOP track, false for COMPOSED LOOP and FREE tracks, which only
         *         repeat their notes
         */
        public boolean isLoop ()
        {
            return this.isLoop;
        }


        /**
         * Get the name of the sample.
         *
         * @return The name, empty if the track has no sample
         */
        public String getSampleName ()
        {
            return this.sampleName;
        }


        /**
         * Test if the pitch of the sample follows the tempo of the song.
         *
         * @return True if this is the case
         */
        public boolean isPitchTracked ()
        {
            return this.isPitchTracked;
        }


        /**
         * Get the type of the filter.
         *
         * @return The type: 0 low-pass, 1 band-pass, 2 high-pass, 3 band-elimination
         */
        public int getFilterType ()
        {
            return this.filterType;
        }


        /**
         * Get the wave of the LFO.
         *
         * @return The wave: 0 saw down, 1 saw up, 2 triangle, 3 square
         */
        public int getLfoWaveform ()
        {
            return this.lfoWaveform;
        }


        /**
         * Get the tempo of the sample.
         *
         * @return The tempo in 0.1 BPM, 0 if not known
         */
        public int getSampleTempo ()
        {
            return this.sampleTempo;
        }


        /**
         * Get a setting of the scene.
         *
         * @param offset The offset, see the format description
         * @return The value 0..127
         */
        public int getSetting (final int offset)
        {
            return this.settings[offset] & 0x7F;
        }


        /**
         * Get the pitch.
         *
         * @return The pitch -128..127
         */
        public int getPitch ()
        {
            return this.settings[1];
        }
    }


    /**
     * Constructor.
     *
     * @param name The name of the song, which is the one of its file as well
     */
    Su700Song (final String name)
    {
        this.name = name;
        for (int i = 0; i < NUM_TRACKS; i++)
            this.tracks[i] = new Track (i < NUM_LOOP_TRACKS);
    }


    /**
     * Read the list of the songs.
     *
     * @param content The content of the file SONGCONT.DAT
     * @return All used songs with the names of their samples
     * @throws IOException The content is not valid
     */
    public static List<Su700Song> readList (final byte [] content) throws IOException
    {
        if (content.length < SONG_LIST_SIZE)
            throw new IOException ("Unexpected end of file.");
        final List<Su700Song> songs = new ArrayList<> ();
        for (int i = 0; i < NUM_SONGS; i++)
        {
            final int offset = i * SONG_ENTRY_SIZE;
            if (content[offset + OFFSET_STATE] == 0)
                continue;
            final Su700Song song = new Su700Song (readName (content, offset));
            for (int track = 0; track < NUM_TRACKS; track++)
                song.tracks[track].sampleName = readName (content, offset + (track + 1) * NAME_ENTRY_SIZE);
            songs.add (song);
        }
        return songs;
    }


    /**
     * Read the settings of the tracks from the song file. The names of the samples are only read
     * from it if the song has none yet.
     *
     * @param content The content of a SSQ file
     * @throws IOException The content is not valid
     */
    public void readSettings (final byte [] content) throws IOException
    {
        final ByteBuffer data = ByteBuffer.wrap (content);
        // The device also loads files with a shorter or without a file header
        int offset = 0;
        if (hasTag (content, 0, "FLhd"))
            offset = hasTag (content, 14, "MThd") ? 14 : 8;
        checkTag (content, offset, "MThd");
        offset += 8;

        checkTag (content, offset, "Comn");
        this.tempo = data.getShort (offset + 8) & 0xFFFF;
        offset += 8 + data.getInt (offset + 4);

        final boolean readNames = !this.hasSamples ();
        for (int i = 0; i < NUM_TRACKS; i++)
        {
            checkTag (content, offset, "Trkp");
            final int size = data.getInt (offset + 4);
            final int position = offset + 8;
            if (size < TRACK_SIZE || size > content.length - position)
                throw new IOException ("Invalid size of track " + (i + 1) + ".");
            final Track track = this.tracks[i];
            track.isPitchTracked = content[position + 1] != 0;
            track.filterType = content[position + 2] & 3;
            track.lfoWaveform = content[position + 23] & 3;
            track.sampleTempo = data.getShort (position + 42) & 0xFFFF;
            if (readNames && (content[position + 22] & 0xFF) != NO_SAMPLE)
                track.sampleName = readName (content, position + 10);
            offset = position + size;
        }

        checkTag (content, offset, "Tgsn");
        offset += 4;
        for (int i = 0; i < NUM_SCENES && offset + 2 <= content.length; i++)
        {
            if ((data.getShort (offset) & 0xFFFF) == UNUSED_SCENE)
            {
                offset += 2;
                continue;
            }
            // Only the first used scene is converted
            if (offset + SCENE_SIZE > content.length)
                throw new IOException ("Unexpected end of file.");
            for (int track = 0; track < NUM_TRACKS; track++)
            {
                final int position = offset + track * SCENE_TRACK_SIZE;
                this.tracks[track].settings = Arrays.copyOfRange (content, position, position + SCENE_TRACK_SIZE);
            }
            return;
        }
    }


    /**
     * Get the name.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the tempo.
     *
     * @return The tempo in 0.1 BPM, 0 if not known
     */
    public int getTempo ()
    {
        return this.tempo;
    }


    /**
     * Get all tracks which play a sample.
     *
     * @return The tracks
     */
    public List<Track> getTracks ()
    {
        final List<Track> result = new ArrayList<> ();
        for (final Track track: this.tracks)
            if (!track.sampleName.isEmpty ())
                result.add (track);
        return result;
    }


    /**
     * Test if at least one track plays a sample.
     *
     * @return True if there is one
     */
    private boolean hasSamples ()
    {
        return !this.getTracks ().isEmpty ();
    }


    /**
     * Read a name of 8 characters.
     *
     * @param content The content of the file
     * @param offset The offset of the name
     * @return The name without the spaces at its end, empty if there is none
     */
    private static String readName (final byte [] content, final int offset)
    {
        int length = 0;
        while (length < NAME_SIZE && content[offset + length] != 0)
            length++;
        return new String (content, offset, length, StandardCharsets.ISO_8859_1).stripTrailing ();
    }


    /**
     * Check that a block starts at an offset.
     *
     * @param content The content of the file
     * @param offset The offset
     * @param tag The identifier of the block
     * @throws IOException There is a different block
     */
    private static void checkTag (final byte [] content, final int offset, final String tag) throws IOException
    {
        if (!hasTag (content, offset, tag))
            throw new IOException ("The block '" + tag + "' is missing.");
    }


    /**
     * Test if a block starts at an offset.
     *
     * @param content The content of the file
     * @param offset The offset
     * @param tag The identifier of the block
     * @return True if the identifier and the 4 following bytes exist
     */
    private static boolean hasTag (final byte [] content, final int offset, final String tag)
    {
        return offset >= 0 && offset <= content.length - 10 && tag.equals (new String (content, offset, 4, StandardCharsets.ISO_8859_1));
    }
}
