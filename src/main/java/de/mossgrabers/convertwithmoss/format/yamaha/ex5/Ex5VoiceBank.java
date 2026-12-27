// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;


/**
 * The voices of a Yamaha EX5/EX5R/EX7 (the content of a S1V file, which is also a part of the S1Y
 * and S1A files).
 *
 * @author Jürgen Moßgraber
 */
class Ex5VoiceBank
{
    private static final String MAGIC_VOICES    = "SY1200VCA";
    private static final String MAGIC_SYNTH_ALL = "SY1200SYT";
    private static final String MAGIC_ALL       = "SY1200ALL";

    private static final int    HEADER_SIZE     = 0x80;
    /** The offset of the voices in a S1Y file. */
    private static final int    OFFSET_IN_SYNTH = 0x4332C;

    private static final int    NUM_VOICES      = 256;
    private static final int    NUM_ELEMENTS    = 1024;
    private static final int    MAP_ENTRY_SIZE  = 2;
    private static final int    OFFSET_COMMONS  = NUM_ELEMENTS * MAP_ENTRY_SIZE;
    private static final int    COMMON_SIZE     = 236;
    private static final int    OFFSET_ELEMENTS = OFFSET_COMMONS + NUM_VOICES * COMMON_SIZE;
    private static final int    SIZE            = OFFSET_ELEMENTS + NUM_ELEMENTS * Ex5Element.SIZE;
    private static final int    MAP_UNUSED      = 0x80;

    private static final int    VOICE_NAME_SIZE = 12;
    private static final int    VOICE_TYPE_DRUM = 6;


    /**
     * A voice.
     *
     * @param name The name
     * @param isDrum True if each element is a key of a drum kit
     * @param isMonophonic True if only one note is played at once
     * @param volume The volume 0..127
     * @param bendUp The pitch bend range upwards in semi-tones
     * @param bendDown The pitch bend range downwards in semi-tones (normally negative)
     * @param elements The active elements
     */
    record Voice (String name, boolean isDrum, boolean isMonophonic, int volume, int bendUp, int bendDown, List<Ex5Element> elements)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     */
    private Ex5VoiceBank ()
    {
        // Intentionally empty
    }


    /**
     * Read the voices of a file.
     *
     * @param content The content of a S1V, S1Y or S1A file
     * @return The voices, empty if the file does not contain any
     * @throws IOException The content is damaged
     */
    public static Optional<List<Voice>> read (final byte [] content) throws IOException
    {
        final int start;
        if (startsWith (content, 0, MAGIC_VOICES))
            start = HEADER_SIZE;
        else if (startsWith (content, 0, MAGIC_SYNTH_ALL))
            start = OFFSET_IN_SYNTH;
        else if (startsWith (content, 0, MAGIC_ALL))
        {
            // The content of a S1Y file follows the header if it was saved
            if (!startsWith (content, HEADER_SIZE, MAGIC_SYNTH_ALL))
                return Optional.empty ();
            start = HEADER_SIZE + OFFSET_IN_SYNTH;
        }
        else
            return Optional.empty ();
        if (content.length < start + SIZE)
            throw new IOException ("Unexpected end of file.");

        final List<List<Ex5Element>> elements = readElements (content, start);
        final List<Voice> voices = new ArrayList<> ();
        for (int i = 0; i < NUM_VOICES; i++)
            if (!elements.get (i).isEmpty ())
                voices.add (readVoice (content, start + OFFSET_COMMONS + i * COMMON_SIZE, i, elements.get (i)));
        return Optional.of (voices);
    }


    /**
     * Find the start of a block.
     *
     * @param content The content of a file
     * @param magic The identifier of the block
     * @return The offset, -1 if there is none
     */
    static int find (final byte [] content, final String magic)
    {
        final byte [] characters = magic.getBytes (StandardCharsets.US_ASCII);
        for (int i = 0; i <= content.length - characters.length; i++)
            if (content[i] == characters[0] && Arrays.equals (content, i, i + characters.length, characters, 0, characters.length))
                return i;
        return -1;
    }


    /**
     * Test if a block starts at an offset.
     *
     * @param content The content of a file
     * @param offset The offset
     * @param magic The identifier of the block
     * @return True if the identifier matches
     */
    private static boolean startsWith (final byte [] content, final int offset, final String magic)
    {
        final byte [] characters = magic.getBytes (StandardCharsets.US_ASCII);
        final int end = offset + characters.length;
        return content.length >= end && Arrays.equals (content, offset, end, characters, 0, characters.length);
    }


    /**
     * Read the elements. A table contains the number of the voice and the number inside of it for
     * each of them.
     *
     * @param content The content of a file
     * @param start The start of the voices
     * @return The elements of each voice
     */
    private static List<List<Ex5Element>> readElements (final byte [] content, final int start)
    {
        final List<List<Ex5Element>> elements = new ArrayList<> (NUM_VOICES);
        for (int i = 0; i < NUM_VOICES; i++)
            elements.add (new ArrayList<> ());
        for (int i = 0; i < NUM_ELEMENTS; i++)
        {
            final int voice = content[start + i * MAP_ENTRY_SIZE] & 0xFF;
            final int number = content[start + i * MAP_ENTRY_SIZE + 1] & 0xFF;
            if (number >= MAP_UNUSED)
                continue;
            final int offset = start + OFFSET_ELEMENTS + i * Ex5Element.SIZE;
            elements.get (voice).add (new Ex5Element (number, Arrays.copyOfRange (content, offset, offset + Ex5Element.SIZE)));
        }
        return elements;
    }


    /**
     * Read a voice.
     *
     * @param content The content of a file
     * @param offset The offset of the voice
     * @param index The index of the voice
     * @param elements The elements which are assigned to the voice
     * @return The voice
     */
    private static Voice readVoice (final byte [] content, final int offset, final int index, final List<Ex5Element> elements)
    {
        final String name = Ex5SampleBank.cleanName (Arrays.copyOfRange (content, offset, offset + VOICE_NAME_SIZE), "Voice " + (index + 1));
        final boolean isDrum = (content[offset + 59] & 7) == VOICE_TYPE_DRUM;
        final int active = content[offset + 14] & 0xFF;
        final List<Ex5Element> activeElements = new ArrayList<> ();
        for (final Ex5Element element: elements)
        {
            // The number of elements for a drum voice, otherwise one bit for each of the 4 elements
            final int number = element.getNumber ();
            if (isDrum ? number < active : number < 4 && (active & 1 << number) != 0)
                activeElements.add (element);
        }
        activeElements.sort ((element1, element2) -> Integer.compare (element1.getNumber (), element2.getNumber ()));
        final boolean isMonophonic = (content[offset + 136] & 0x10) == 0;
        return new Voice (name, isDrum, isMonophonic, content[offset + 13] & 0x7F, (content[offset + 212] & 0x7F) - Ex5Laws.CENTER, (content[offset + 213] & 0x7F) - Ex5Laws.CENTER, activeElements);
    }
}
