// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.timeline;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.bitwig.dawproject.Interpolation;
import com.bitwig.dawproject.timeline.Point;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;


/**
 * The tempo changes of a project. Positions are absolute times. The length of a range depends on
 * where it starts, therefore the conversion of a length always needs the start position as well.
 *
 * @author Jürgen Moßgraber
 */
public class TempoMap
{
    /** Tempo changes which are closer are considered to be at the same position. */
    private static final double     SAME_POSITION = 0.000001;
    /** The length of a jump at the end of a tempo ramp in seconds. */
    private static final double     JUMP_LENGTH   = 0.001;

    private final List<TempoChange> tempoChanges;


    /**
     * Constructor for a constant tempo.
     *
     * @param tempo The tempo in BPM
     */
    public TempoMap (final double tempo)
    {
        this (Collections.singletonList (new TempoChange (0, tempo, false)));
    }


    private TempoMap (final List<TempoChange> tempoChanges)
    {
        this.tempoChanges = tempoChanges;
    }


    /**
     * Create a tempo map from a tempo automation. Linear changes are considered to be linear over
     * time (not beats), which is the way Reaper handles them.
     *
     * @param tempoAutomation The tempo automation, might be null
     * @param isBeats True if the positions of the automation are in beats otherwise seconds
     * @param defaultTempo The tempo to use if there are no automation points
     * @return The tempo map
     */
    public static TempoMap create (final Points tempoAutomation, final boolean isBeats, final double defaultTempo)
    {
        final List<RealPoint> points = getTempoPoints (tempoAutomation);
        if (points.isEmpty ())
            return new TempoMap (defaultTempo);

        final List<TempoChange> changes = new ArrayList<> ();
        double previousPosition = 0;
        double time = 0;
        for (final RealPoint point: points)
        {
            final double position = Math.max (0, point.time.doubleValue ());
            final double tempo = point.value.doubleValue ();
            final boolean isLinear = point.interpolation == Interpolation.LINEAR;

            // The value of the first point is also valid before it
            if (changes.isEmpty () && position > 0)
                changes.add (new TempoChange (0, tempo, false));

            if (!changes.isEmpty ())
            {
                final TempoChange previous = changes.get (changes.size () - 1);
                final double length = position - previousPosition;
                final double averageTempo = previous.isLinear () ? (previous.getTempo () + tempo) / 2.0 : previous.getTempo ();
                time += isBeats ? TempoConverter.beatsToSeconds (length, averageTempo) : length;
                if (time - previous.getTime () < SAME_POSITION)
                    removeJumpStart (changes);
            }

            changes.add (new TempoChange (time, tempo, isLinear));
            previousPosition = position;
        }
        return new TempoMap (changes);
    }


    /**
     * A jump might be stored as 2 points at the same position. Since there can be only one tempo
     * change at a position in Reaper, the first one needs to be removed or moved.
     *
     * @param changes The tempo changes, the last one is the start of the jump
     */
    private static void removeJumpStart (final List<TempoChange> changes)
    {
        final TempoChange jumpStart = changes.remove (changes.size () - 1);
        if (changes.isEmpty ())
            return;

        // If there is no ramp to the start of the jump, it has no effect
        final TempoChange previous = changes.get (changes.size () - 1);
        if (!previous.isLinear ())
            return;

        final double time = jumpStart.getTime () - JUMP_LENGTH;
        if (previous.getTempo () == jumpStart.getTempo () || time <= previous.getTime ())
            changes.set (changes.size () - 1, new TempoChange (previous.getTime (), previous.getTempo (), false));
        else
            changes.add (new TempoChange (time, jumpStart.getTempo (), false));
    }


    private static List<RealPoint> getTempoPoints (final Points tempoAutomation)
    {
        final List<RealPoint> points = new ArrayList<> ();
        if (tempoAutomation != null && tempoAutomation.points != null)
            for (final Point point: tempoAutomation.points)
                if (point instanceof final RealPoint realPoint && realPoint.time != null && realPoint.value != null && realPoint.value.doubleValue () > 0)
                    points.add (realPoint);
        points.sort (Comparator.comparing (point -> point.time));
        return points;
    }


    /**
     * Get the tempo changes.
     *
     * @return The tempo changes sorted by their position, there is always one at the beginning
     */
    public List<TempoChange> getTempoChanges ()
    {
        return this.tempoChanges;
    }


    /**
     * Get a map which has only the tempo at the start of this map.
     *
     * @return The constant tempo map
     */
    public TempoMap getStartTempo ()
    {
        return new TempoMap (this.tempoChanges.get (0).getTempo ());
    }


    /**
     * Convert an absolute position to seconds.
     *
     * @param position The position
     * @param isBeats True if the position is in beats otherwise seconds
     * @return The position in seconds
     */
    public double toSeconds (final double position, final boolean isBeats)
    {
        return isBeats ? TempoConverter.beatsToSeconds (position, this.tempoChanges) : position;
    }


    /**
     * Move a position by the given length.
     *
     * @param start The position in seconds
     * @param length The length to add
     * @param isBeats True if the length is in beats otherwise seconds
     * @return The moved position in seconds
     */
    public double move (final double start, final double length, final boolean isBeats)
    {
        // Prevents rounding errors
        if (start == 0)
            return this.toSeconds (length, isBeats);
        return start + this.convertLength (start, length, isBeats, false);
    }


    /**
     * Convert the length of a range.
     *
     * @param start The position in seconds at which the range starts
     * @param length The length of the range
     * @param isBeats True if the length is in beats otherwise seconds
     * @param toBeats True to convert to beats otherwise to seconds
     * @return The converted length
     */
    public double convertLength (final double start, final double length, final boolean isBeats, final boolean toBeats)
    {
        if (isBeats == toBeats)
            return length;
        if (toBeats)
            return TempoConverter.durationToBeats (start, length, this.tempoChanges);
        // Prevent rounding errors if there are no tempo changes
        if (this.tempoChanges.size () == 1)
            return TempoConverter.beatsToSeconds (length, this.tempoChanges);
        final double startInBeats = TempoConverter.secondsToBeats (start, this.tempoChanges);
        return TempoConverter.beatsToSeconds (startInBeats + length, this.tempoChanges) - start;
    }


    /**
     * Check if the tempo does not change in a range.
     *
     * @param start The start of the range in seconds
     * @param end The end of the range in seconds
     * @return True if the tempo is constant
     */
    public boolean isConstant (final double start, final double end)
    {
        final double startTempo = this.getTempoAt (start).getTempo ();
        for (final TempoChange change: this.tempoChanges)
            if (change.getTime () > start + SAME_POSITION && change.getTime () < end - SAME_POSITION && change.getTempo () != startTempo)
                return false;

        // Is the end in a different part of a ramp?
        final TempoChange beforeEnd = this.getTempoAt (Math.max (start, end - 2 * SAME_POSITION));
        return Math.abs (beforeEnd.getTempo () - startTempo) < 0.001;
    }


    /**
     * Get the tempo at a position.
     *
     * @param time The position in seconds
     * @return The tempo in BPM and if it changes linear afterwards
     */
    public TempoChange getTempoAt (final double time)
    {
        int index = this.tempoChanges.size () - 1;
        while (index > 0 && this.tempoChanges.get (index).getTime () > time + SAME_POSITION)
            index--;

        final TempoChange change = this.tempoChanges.get (index);
        double tempo = change.getTempo ();
        if (change.isLinear () && index < this.tempoChanges.size () - 1)
        {
            final TempoChange next = this.tempoChanges.get (index + 1);
            final double position = Math.max (0, time - change.getTime ()) / (next.getTime () - change.getTime ());
            tempo += position * (next.getTempo () - tempo);
        }
        return new TempoChange (time, tempo, change.isLinear ());
    }
}
