// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.timeline;

import java.util.ArrayList;
import java.util.List;


/**
 * Helper class to convert between seconds and beats on a tempo timeline.
 *
 * @author Jürgen Moßgraber
 */
public class TempoConverter
{
    /** The number of parts into which a linear tempo change is split. */
    private static final int    TEMPO_RAMP_STEPS = 8;
    /** Positions which are closer are considered to be identical. */
    private static final double SAME_POSITION    = 0.0001;


    /**
     * Constructor. Private due to helper class.
     */
    private TempoConverter ()
    {
        // Intentionally empty
    }


    /**
     * Convert a time value in seconds to beats.
     *
     * @param seconds The time value in seconds
     * @param tempo The tempo in BPM
     * @return The time in beats
     */
    public static double secondsToBeats (final double seconds, final double tempo)
    {
        final double beatsPerSecond = tempo / 60.0;
        return seconds * beatsPerSecond;
    }


    /**
     * Calculates the number of beats at a certain position which is given in seconds based on a
     * tempo map. If the tempo change is linear (isLinear is true), it will calculate the average
     * tempo between the current tempo and the next tempo, and use this average tempo to calculate
     * the beats. If seconds is within a linear tempo change, it will calculate the proportion of
     * the elapsed time within this tempo change and adjust the current tempo accordingly.
     *
     * @param seconds The seconds value
     * @param tempoMap The tempo map
     * @return The value in beats
     */
    public static double secondsToBeats (final double seconds, final List<TempoChange> tempoMap)
    {
        // There must be at least one tempo change in the list which is at the beginning!
        final int size = tempoMap.size ();
        TempoChange previous = tempoMap.get (0);
        if (size == 1)
            return secondsToBeats (seconds, previous.getTempo ());

        double beats = 0;
        for (int i = 1; i < size; i++)
        {
            // One loop iteration calculates the range from the previous tempo change to the current

            final TempoChange current = tempoMap.get (i);
            final double currentTime = current.getTime ();
            final double currentTempo = current.getTempo ();
            final double previousTime = previous.getTime ();
            final double previousTempo = previous.getTempo ();

            if (previous.isLinear ())
            {
                // Calculate a linear change

                if (seconds <= currentTime)
                {
                    // The position is inside of the ramp, calculate the exact value

                    // First, calculate the tempo at the position
                    final double rangeTime = seconds - previousTime;
                    final double fullRangeTime = currentTime - previousTime;
                    // 2 tempo changes might be at the same position
                    if (fullRangeTime <= 0)
                        return beats;
                    final double tempoPos = previousTempo + rangeTime / fullRangeTime * (currentTempo - previousTempo);

                    // Then integrate the space below the linear change from the previous tempo
                    // change to the position. This can be done by using the formula for the area of
                    // a trapezoid, which is (a+b)/2*h
                    return beats + (previousTempo + tempoPos) / 60.0 / 2.0 * rangeTime;
                }

                // The position is after the tempo ramp, we can simply use the average tempo to
                // calculate the full range of the linear change
                final double avgTempo = (previousTempo + currentTempo) / 2.0;
                beats += diffToBeats (previousTime, currentTime, avgTempo);
            }
            else
            {
                // Calculate the immediate tempo change

                if (seconds <= currentTime)
                    return beats + diffToBeats (previousTime, seconds, previousTempo);

                beats += diffToBeats (previousTime, currentTime, previousTempo);
            }

            previous = current;
        }

        // Calculate the range after the last tempo change event, if necessary
        beats += diffToBeats (previous.getTime (), seconds, previous.getTempo ());
        return beats;
    }


    /**
     * Calculates the number of beats of a time range. This depends on the position of the range if
     * there are tempo changes.
     *
     * @param start The start of the range in seconds
     * @param duration The duration of the range in seconds
     * @param tempoMap The tempo map
     * @return The duration in beats
     */
    public static double durationToBeats (final double start, final double duration, final List<TempoChange> tempoMap)
    {
        // Prevent rounding errors if there are no tempo changes
        if (tempoMap.size () == 1)
            return secondsToBeats (duration, tempoMap);
        return secondsToBeats (start + duration, tempoMap) - secondsToBeats (start, tempoMap);
    }


    /**
     * Convert a time value in beats to seconds.
     *
     * @param beats The time value in beats
     * @param tempo The tempo in BPM
     * @return The time in seconds
     */
    public static double beatsToSeconds (final double beats, final double tempo)
    {
        final double beatsPerSecond = tempo / 60.0;
        return beats / beatsPerSecond;
    }


    /**
     * Calculates the seconds at a certain position which is given in number of beats based on a
     * tempo map. If the tempo change is linear (isLinear is true), it will calculate the proportion
     * of the elapsed beats within this tempo change and adjust the current time accordingly. If
     * beats is within a linear tempo change, it will calculate the average tempo using the
     * proportion of the elapsed beats and use this average tempo to calculate the seconds.
     *
     * @param beats The beats value
     * @param tempoMap The tempo-map
     * @return The value in seconds
     */
    public static double beatsToSeconds (final double beats, final List<TempoChange> tempoMap)
    {
        // There must be at least one tempo change in the list which is at the beginning!
        final int size = tempoMap.size ();
        TempoChange previous = tempoMap.get (0);
        if (size == 1)
            return beatsToSeconds (beats, previous.getTempo ());

        double seconds = 0;
        double previousBeats = 0;
        for (int i = 1; i < size; i++)
        {
            final TempoChange current = tempoMap.get (i);
            final double currentTime = current.getTime ();
            final double currentTempo = current.getTempo ();
            final double previousTime = previous.getTime ();
            final double previousTempo = previous.getTempo ();

            if (previous.isLinear ())
            {
                final double rangeTime = currentTime - previousTime;
                final double previousTempoInSeconds = previousTempo / 60.0;
                final double currentTempoInSeconds = currentTempo / 60.0;
                final double fullRangeBeats = (previousTempoInSeconds + currentTempoInSeconds) / 2.0 * rangeTime;
                final double currentBeats = previousBeats + fullRangeBeats;

                if (beats <= currentBeats)
                {
                    // 2 tempo changes might be at the same position
                    if (rangeTime <= 0)
                        return previousTime;

                    // The position is inside of the ramp. The beats since the start of the ramp are
                    // slope / 2 * time^2 + previousTempoInSeconds * time, which needs to be solved
                    // for the time. This variant of the quadratic formula does also work if there
                    // is no slope (both tempos are identical)
                    final double rangeBeats = beats - previousBeats;
                    final double slope = (currentTempoInSeconds - previousTempoInSeconds) / rangeTime;
                    final double discriminant = Math.max (0, previousTempoInSeconds * previousTempoInSeconds + 2 * slope * rangeBeats);
                    return previousTime + 2 * rangeBeats / (previousTempoInSeconds + Math.sqrt (discriminant));
                }

                previousBeats = currentBeats;
                seconds = current.getTime ();
            }
            else
            {
                final double bps = previousTempo / 60.0;
                final double currentBeats = previousBeats + (currentTime - previousTime) * bps;
                if (beats <= currentBeats)
                {
                    seconds += (beats - previousBeats) / bps;
                    return seconds;
                }

                seconds += (currentBeats - previousBeats) / bps;
                previousBeats = currentBeats;
            }

            previous = current;
        }

        // Calculate the range after the last tempo change event, if necessary
        seconds += (beats - previousBeats) / (previous.getTempo () / 60.0);
        return seconds;
    }


    /**
     * Get the positions at which the relation of seconds and beats changes. A line between 2 points
     * is only a line in the other time unit if there is no such position between them. Since the
     * relation changes permanently in a linear tempo change, there are several positions in it.
     *
     * @param start The start of the range in seconds
     * @param end The end of the range in seconds
     * @param tempoMap The tempo map
     * @return The positions in seconds which are inside of the range, sorted
     */
    public static List<Double> getTempoChangePositions (final double start, final double end, final List<TempoChange> tempoMap)
    {
        final List<Double> positions = new ArrayList<> ();
        for (int i = 0; i < tempoMap.size (); i++)
        {
            final TempoChange change = tempoMap.get (i);
            final TempoChange next = i + 1 < tempoMap.size () ? tempoMap.get (i + 1) : null;
            final boolean isRamp = change.isLinear () && next != null && next.getTempo () != change.getTempo () && next.getTime () - change.getTime () > SAME_POSITION;
            final int steps = isRamp ? TEMPO_RAMP_STEPS : 1;
            for (int step = 0; step < steps; step++)
            {
                final double position = change.getTime () + (next == null ? 0 : (next.getTime () - change.getTime ()) * step / steps);
                final boolean isNew = positions.isEmpty () || position > positions.get (positions.size () - 1).doubleValue () + SAME_POSITION;
                if (isNew && position > start + SAME_POSITION && position < end - SAME_POSITION)
                    positions.add (Double.valueOf (position));
            }
        }
        return positions;
    }


    private static double diffToBeats (final double prevTime, final double nextTime, final double tempo)
    {
        return (nextTime - prevTime) * tempo / 60.0;
    }
}
