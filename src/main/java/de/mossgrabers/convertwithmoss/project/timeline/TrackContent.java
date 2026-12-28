// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.timeline;

import java.util.ArrayList;
import java.util.List;


/**
 * The notes and audio of a track without any clips. All positions are in beats (quarter notes).
 *
 * @author Jürgen Moßgraber
 */
public class TrackContent
{
    /** Ignore differences which are caused by rounding errors. */
    public static final double   TOLERANCE  = 0.0001;

    /** The notes. */
    public final List<NoteEvent> notes      = new ArrayList<> ();
    /** The parts of audio files. */
    public final List<AudioPart> audioParts = new ArrayList<> ();


    /**
     * A note.
     *
     * @param start The start
     * @param end The end
     * @param channel The MIDI channel
     * @param key The MIDI note
     * @param velocity The velocity in the range of [1..127]
     * @param isCut True if the note was shortened since it is longer than the slice which contains
     *            it
     */
    public record NoteEvent (double start, double end, int channel, int key, int velocity, boolean isCut)
    {
        // Intentionally empty
    }


    /**
     * The fades of a clip.
     *
     * @param start The start of the clip
     * @param fadeIn The length of the fade in
     * @param end The end of the clip
     * @param fadeOut The length of the fade out
     */
    public record Fade (double start, double fadeIn, double end, double fadeOut)
    {
        /**
         * Get the volume at the given position.
         *
         * @param position The position
         * @return The factor in the range of [0..1]
         */
        public double getVolume (final double position)
        {
            double volume = 1;
            if (this.fadeIn > 0)
                volume = Math.clamp ((position - this.start) / this.fadeIn, 0, 1);
            if (this.fadeOut > 0)
                volume *= Math.clamp ((this.end - position) / this.fadeOut, 0, 1);
            return volume;
        }


        /**
         * Check if the fade has an effect in the given range.
         *
         * @param rangeStart The start of the range
         * @param rangeEnd The end of the range
         * @return True if it changes the volume
         */
        public boolean isActive (final double rangeStart, final double rangeEnd)
        {
            return this.fadeIn > 0 && this.start + this.fadeIn > rangeStart + TOLERANCE || this.fadeOut > 0 && this.end - this.fadeOut < rangeEnd - TOLERANCE;
        }
    }


    /**
     * A part of an audio file.
     *
     * @param start The start
     * @param end The end
     * @param path The path of the audio file
     * @param sourceStart The start in the audio file in seconds
     * @param sourceEnd The end in the audio file in seconds
     * @param volume The volume factor
     * @param fades The fades of the clip and all clips which contain it
     */
    public record AudioPart (double start, double end, String path, double sourceStart, double sourceEnd, double volume, List<Fade> fades)
    {
        // Intentionally empty
    }


    /**
     * Get the end of the last note or audio part.
     *
     * @return The end
     */
    public double getEnd ()
    {
        double end = 0;
        for (final NoteEvent note: this.notes)
            end = Math.max (end, note.end);
        for (final AudioPart part: this.audioParts)
            end = Math.max (end, part.end);
        return end;
    }


    /**
     * Check if there are no notes and no audio.
     *
     * @return True if empty
     */
    public boolean isEmpty ()
    {
        return this.notes.isEmpty () && this.audioParts.isEmpty ();
    }


    /**
     * Get the content of a range. All positions of the result are relative to the start of the
     * range.
     *
     * @param start The start of the range
     * @param end The end of the range
     * @return The content of the range
     */
    public TrackContent slice (final double start, final double end)
    {
        final TrackContent result = new TrackContent ();
        for (final NoteEvent note: this.notes)
            if (note.start >= start - TOLERANCE && note.start < end - TOLERANCE)
            {
                final boolean isCut = note.end > end + TOLERANCE;
                result.notes.add (new NoteEvent (Math.max (0, note.start - start), Math.min (note.end, end) - start, note.channel, note.key, note.velocity, isCut || note.isCut));
            }

        for (final AudioPart part: this.audioParts)
        {
            final double partStart = Math.max (part.start, start);
            final double partEnd = Math.min (part.end, end);
            if (partEnd - partStart <= TOLERANCE)
                continue;
            final double rate = (part.sourceEnd - part.sourceStart) / (part.end - part.start);
            final List<Fade> fades = new ArrayList<> ();
            for (final Fade fade: part.fades)
                if (fade.isActive (partStart, partEnd))
                    fades.add (new Fade (fade.start - start, fade.fadeIn, fade.end - start, fade.fadeOut));
            result.audioParts.add (new AudioPart (partStart - start, partEnd - start, part.path, part.sourceStart + (partStart - part.start) * rate, part.sourceStart + (partEnd - part.start) * rate, part.volume, fades));
        }
        return result;
    }


    /**
     * Get the shortest length after which the content is repeated.
     *
     * @param length The full length
     * @param unit The result is a multiple of this length
     * @return The length, identical to the given length if there is no repetition
     */
    public double findPeriod (final double length, final double unit)
    {
        for (double period = unit; period <= length / 2 + TOLERANCE; period += unit)
            if (Math.abs (length / period - Math.round (length / period)) < TOLERANCE && this.isRepeated (period, length))
                return period;
        return length;
    }


    /**
     * Check if the content is repeated.
     *
     * @param period The length of the repeated part
     * @param length The full length
     * @return True if it is repeated
     */
    public boolean isRepeated (final double period, final double length)
    {
        final TrackContent first = this.slice (0, period);
        // A note which is longer than the repeated part needs to be kept
        if (first.notes.stream ().anyMatch (NoteEvent::isCut))
            return false;
        final String key = first.createKey ();
        for (double position = period; position < length - TOLERANCE; position += period)
        {
            final TrackContent slice = this.slice (position, position + period);
            if (slice.notes.stream ().anyMatch (NoteEvent::isCut) || !key.equals (slice.createKey ()))
                return false;
        }
        return true;
    }


    /**
     * Create a text which is identical for identical content.
     *
     * @return The text
     */
    public String createKey ()
    {
        final List<String> parts = new ArrayList<> ();
        for (final NoteEvent note: this.notes)
            parts.add ("N " + round (note.start) + " " + round (note.end) + " " + note.channel + " " + note.key + " " + note.velocity);
        for (final AudioPart part: this.audioParts)
        {
            final StringBuilder sb = new StringBuilder ("A ").append (round (part.start)).append (' ').append (round (part.end)).append (' ').append (round (part.sourceStart)).append (' ').append (round (part.sourceEnd));
            sb.append (' ').append (round (part.volume)).append (' ').append (part.path);
            for (final Fade fade: part.fades)
                sb.append (" F ").append (round (fade.start)).append (' ').append (round (fade.fadeIn)).append (' ').append (round (fade.end)).append (' ').append (round (fade.fadeOut));
            parts.add (sb.toString ());
        }
        parts.sort (null);
        return String.join ("\n", parts);
    }


    private static long round (final double value)
    {
        return Math.round (value * 10000.0);
    }
}
