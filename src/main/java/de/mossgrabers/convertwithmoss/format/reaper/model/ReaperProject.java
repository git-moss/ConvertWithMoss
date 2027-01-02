// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper.model;

import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;


/**
 * Support for parsing and formatting Reaper project files.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperProject
{
    /** The chunk of a track. */
    public static final String  CHUNK_TRACK    = "TRACK";
    /** The chunk with the plug-ins of a track. */
    public static final String  CHUNK_FXCHAIN  = "FXCHAIN";
    /** The chunk of a VST plug-in. */
    public static final String  CHUNK_VST      = "VST";
    /** The state of the next plug-in: 1 if it is bypassed and 1 if it is offline. */
    public static final String  FXCHAIN_BYPASS = "BYPASS";

    private static final String PROJECT_CHUNK  = "REAPER_PROJECT";
    private static final char   START_OF_CHUNK = '<';
    private static final char   END_OF_CHUNK   = '>';
    private static final String CRLF           = "\r\n";
    /** The characters which can be used to quote a text. */
    private static final String QUOTES         = "\"'`";


    /**
     * Constructor.
     */
    private ReaperProject ()
    {
        // Intentionally empty
    }


    /**
     * Parses the lines of a Reaper project files into its' parts the so-called chunks.
     *
     * @param lines The lines to parse
     * @return The parsed chunks
     * @throws ParseException Error during parsing
     */
    public static Chunk parse (final List<String> lines) throws ParseException
    {
        final boolean isEmpty = lines.isEmpty ();
        if (isEmpty || !lines.get (0).startsWith (START_OF_CHUNK + PROJECT_CHUNK))
            throw new ParseException ("No Reaper file. Project chunk not found.", 0);

        final Chunk rootChunk = new Chunk ();
        parseChunk (rootChunk, lines, 0);
        return rootChunk;
    }


    /**
     * Parses a chunk.
     *
     * @param chunk The chunk to fill
     * @param lines The lines to parse from
     * @param lineIndex The current index of the line to parse
     * @return The index of the last parsed chunk
     * @throws ParseException Error during parsing
     */
    private static int parseChunk (final Chunk chunk, final List<String> lines, final int lineIndex) throws ParseException
    {
        // Parse chunk name and attributes
        String line = lines.get (lineIndex).trim ();
        parseNode (chunk, line.substring (1));

        // Parse all parameters of the chunk with their attributes and all sub-chunks
        int index = lineIndex + 1;
        while (index < lines.size ())
        {
            line = lines.get (index).trim ();

            // Are we finished with the chunk?
            final int length = line.length ();
            if (length == 1 && line.charAt (0) == END_OF_CHUNK)
                return index;

            // Sub-chunk?
            final Node node;
            if (length > 0 && line.charAt (0) == START_OF_CHUNK)
            {
                final Chunk subChunk = new Chunk ();
                index = parseChunk (subChunk, lines, index);
                node = subChunk;
            }
            else
                node = parseNode (new Node (), line);

            chunk.addChildNode (node);
            index++;
        }

        throw new ParseException ("Unsound file. Chunk not closed.", 0);
    }


    /**
     * Parses a node (name/values pair) of a chunk.
     *
     * @param node The node to fill
     * @param line The line to parse from
     * @return The node for convenience
     */
    private static Node parseNode (final Node node, final String line)
    {
        final List<String> paramParts = parseLine (line);
        node.setLine (line);
        if (!paramParts.isEmpty ())
        {
            node.setName (paramParts.get (0));
            node.addParameters (paramParts.subList (1, paramParts.size ()));
        }
        return node;
    }


    /**
     * Splits the line of a node into its' parts. A part can be quoted with ", ' or `. A quote is
     * only recognized at the start of a part, therefore Joe's is not quoted.
     *
     * @param line The line to split
     * @return The parts
     */
    private static List<String> parseLine (final String line)
    {
        final List<String> parts = new ArrayList<> ();
        final int length = line.length ();
        int pos = 0;
        while (pos < length)
        {
            final char c = line.charAt (pos);
            if (Character.isWhitespace (c))
            {
                pos++;
                continue;
            }

            final boolean isQuoted = QUOTES.indexOf (c) >= 0;
            final int start = isQuoted ? pos + 1 : pos;
            int end = start;
            while (end < length && (isQuoted ? line.charAt (end) != c : !Character.isWhitespace (line.charAt (end))))
                end++;
            parts.add (line.substring (start, end));
            pos = end + 1;
        }
        return parts;
    }


    /**
     * Formats the root chunk as a Reaper project file.
     *
     * @param rootChunk The root chunk
     * @return The formatted file content
     */
    public static String format (final Chunk rootChunk)
    {
        final StringBuilder result = new StringBuilder ();
        formatChunk (result, rootChunk);
        return result.toString ();
    }


    /**
     * Format recursively the chunk and all sub-chunks.
     *
     * @param result Where to append the formatted sub-chunks
     * @param chunk The chunk to format
     */
    private static void formatChunk (final StringBuilder result, final Chunk chunk)
    {
        final StringBuilder line = new StringBuilder ().append (START_OF_CHUNK);
        formatNode (line, chunk);

        final StringBuilder subResult = new StringBuilder ();

        for (final Node node: chunk.getChildNodes ())
            if (node instanceof final Chunk subChunk)
                formatChunk (subResult, subChunk);
            else
                formatNode (subResult, node);

        result.append (line).append (subResult.toString ().indent (2)).append (END_OF_CHUNK).append (CRLF);
    }


    /**
     * Format one node (one name/values line).
     *
     * @param result Where to add the formatted line
     * @param node The node to format
     */
    private static void formatNode (final StringBuilder result, final Node node)
    {
        result.append (node.getName ());

        for (final String param: node.getParameters ())
        {
            if (param == null)
                continue;
            result.append (' ').append (quote (param));
        }

        result.append (CRLF);
    }


    /**
     * Quote a text if necessary. There is no escape character, instead a quote which is not
     * contained in the text needs to be used.
     *
     * @param text The text to quote
     * @return The text, quoted if necessary
     */
    private static String quote (final String text)
    {
        // Line breaks would destroy the structure of the file
        final String line = text.replaceAll ("\\R", " ");
        // # and ; might be recognized as the start of a comment
        if (!line.isBlank () && (QUOTES + "#;").indexOf (line.charAt (0)) < 0 && line.chars ().noneMatch (c -> c == '/' || Character.isWhitespace (c)))
            return line;

        for (final char quote: QUOTES.toCharArray ())
            if (line.indexOf (quote) < 0)
                return quote + line + quote;

        // All quotes are used, Reaper replaces ` in this case as well
        return '`' + line.replace ('`', '\'') + '`';
    }
}
