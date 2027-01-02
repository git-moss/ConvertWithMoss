// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;


/**
 * Resolves the automation clips which are available since Bitwig 6. A lane contains clips as well
 * as points, which are only used in front of, between and after the clips.
 *
 * @author Jürgen Moßgraber
 */
class BitwigAutomationClips
{
    private static final double TOLERANCE = 0.0001;


    /**
     * Private constructor since this is a utility class.
     */
    private BitwigAutomationClips ()
    {
        // Intentionally empty
    }


    /**
     * Get all points of a lane including the ones of its clips.
     *
     * @param laneContent The content of the lane
     * @return The points
     */
    static List<BitwigObject> flatten (final BitwigObject laneContent)
    {
        final List<BitwigObject> points = BitwigProjectSource.getChildren (laneContent, BitwigProjectTag.LANE_POINTS, BitwigProjectTag.EVENTS);
        final List<BitwigObject> clips = new ArrayList<> (laneContent.getObjects (BitwigProjectTag.EVENTS));
        if (clips.isEmpty ())
            return points;

        clips.sort (Comparator.comparingDouble (BitwigAutomationClips::getPosition));
        final List<BitwigObject> result = new ArrayList<> ();
        int index = 0;
        for (final BitwigObject clip: clips)
        {
            final double start = getPosition (clip);
            while (index < points.size () && getPosition (points.get (index)) <= start + TOLERANCE)
            {
                result.add (points.get (index));
                index++;
            }
            if (!clip.getBoolean (BitwigProjectTag.IS_MUTED, false))
                result.addAll (getPlayedPoints (clip));
        }
        result.addAll (points.subList (index, points.size ()));
        return result;
    }


    /**
     * Get the points of a clip. Curves are replaced with lines.
     *
     * @param clip The clip
     * @return The points, their positions are relative to the start of the content
     */
    static List<BitwigObject> getPoints (final BitwigObject clip)
    {
        final BitwigObject clipContent = clip.getObject (BitwigProjectTag.CLIP_CONTENT);
        final BitwigObject content = clipContent == null ? null : clipContent.getObject (BitwigProjectTag.CONTENT);
        return content == null ? new ArrayList<> () : BitwigCurve.toLines (BitwigProjectSource.getChildren (content, BitwigProjectTag.LANE_POINTS_OLD, BitwigProjectTag.EVENTS));
    }


    /**
     * Check if 2 clips play the same range.
     *
     * @param clip1 The first clip
     * @param clip2 The second clip
     * @return True if the start and loop are identical
     */
    static boolean hasSameRange (final BitwigObject clip1, final BitwigObject clip2)
    {
        final PlayRange range1 = getRange (clip1);
        final PlayRange range2 = getRange (clip2);
        return range1.isLooped == range2.isLooped && isSame (range1.start, range2.start) && (!range1.isLooped || isSame (range1.loopStart, range2.loopStart) && isSame (range1.loopLength, range2.loopLength));
    }


    private static boolean isSame (final double value1, final double value2)
    {
        return Math.abs (value1 - value2) < TOLERANCE;
    }


    /**
     * The play range of a clip.
     *
     * @param start The start of the playback
     * @param isLooped True if the clip is looped
     * @param loopStart The start of the loop
     * @param loopLength The length of the loop
     */
    private record PlayRange (double start, boolean isLooped, double loopStart, double loopLength)
    {
        // Intentionally empty
    }


    private static PlayRange getRange (final BitwigObject clip)
    {
        final BitwigObject range = clip.getObject (BitwigProjectTag.CLIP_RANGE);
        if (range == null)
            return new PlayRange (0, false, 0, 0);
        final BitwigObject start = range.getObject (BitwigProjectTag.RANGE_START);
        final BitwigObject loop = range.getObject (BitwigProjectTag.RANGE_LOOP);
        final double playStart = start == null ? 0 : getPosition (start);
        final double loopStart = loop == null ? 0 : getPosition (loop);
        final double loopLength = loop == null ? 0 : loop.getDouble (BitwigProjectTag.DURATION, 0);
        final boolean isLooped = range.getBoolean (BitwigProjectTag.RANGE_IS_LOOPED, false) && loopLength > TOLERANCE && playStart < loopStart + loopLength;
        return new PlayRange (playStart, isLooped, loopStart, loopLength);
    }


    /**
     * Get the points which are played by a clip, loops are repeated.
     *
     * @param clip The clip
     * @return The points with their absolute position
     */
    private static List<BitwigObject> getPlayedPoints (final BitwigObject clip)
    {
        final List<BitwigObject> result = new ArrayList<> ();
        final List<BitwigObject> points = getPoints (clip);
        if (points.isEmpty ())
            return result;

        final PlayRange range = getRange (clip);
        double passStart = getPosition (clip);
        final double end = passStart + clip.getDouble (BitwigProjectTag.DURATION, 0);
        double contentStart = range.start;
        while (passStart < end - TOLERANCE)
        {
            final double length = range.isLooped ? Math.min (end - passStart, range.loopStart + range.loopLength - contentStart) : end - passStart;
            final double contentEnd = contentStart + length;
            final List<BitwigObject> pass = new ArrayList<> ();
            for (final BitwigObject point: points)
                if (getPosition (point) >= contentStart - TOLERANCE && getPosition (point) <= contentEnd + TOLERANCE)
                    pass.add (moveTo (point, passStart + getPosition (point) - contentStart));
            // The start and end can be between 2 points
            if (pass.isEmpty () || getPosition (pass.getFirst ()) > passStart + TOLERANCE)
                pass.addFirst (createPoint (points, contentStart, passStart));
            if (getPosition (pass.getLast ()) < passStart + length - TOLERANCE)
                pass.addLast (createPoint (points, contentEnd, passStart + length));
            result.addAll (pass);
            passStart += length;
            contentStart = range.loopStart;
        }
        return result;
    }


    /**
     * Create a point with the value at a position.
     *
     * @param points The points
     * @param position The position
     * @param newPosition The position of the created point
     * @return The point
     */
    private static BitwigObject createPoint (final List<BitwigObject> points, final double position, final double newPosition)
    {
        int index = 0;
        while (index < points.size () && getPosition (points.get (index)) <= position)
            index++;
        final BitwigObject previous = points.get (Math.max (0, index - 1));
        final BitwigObject result = moveTo (previous, newPosition);
        final boolean isLine = index > 0 && index < points.size () && previous.getInteger (BitwigProjectTag.POINT_INTERPOLATION, BitwigProjectTag.INTERPOLATION_LINEAR) != BitwigProjectTag.INTERPOLATION_HOLD;
        // Parameters which can only be on or off have a different field
        if (isLine && !Double.isNaN (result.getDouble (BitwigProjectTag.POINT_VALUE, Double.NaN)))
        {
            final BitwigObject next = points.get (index);
            final double length = getPosition (next) - getPosition (previous);
            final double value = previous.getDouble (BitwigProjectTag.POINT_VALUE, 0);
            result.set (BitwigProjectTag.POINT_VALUE, Double.valueOf (value + (next.getDouble (BitwigProjectTag.POINT_VALUE, 0) - value) * (position - getPosition (previous)) / length));
        }
        return result;
    }


    private static BitwigObject moveTo (final BitwigObject point, final double position)
    {
        final BitwigObject result = point.copy ();
        result.set (BitwigProjectTag.POSITION, Double.valueOf (position));
        return result;
    }


    private static double getPosition (final BitwigObject object)
    {
        return object.getDouble (BitwigProjectTag.POSITION, 0);
    }
}
