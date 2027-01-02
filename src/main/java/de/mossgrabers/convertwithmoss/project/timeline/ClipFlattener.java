// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.timeline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Video;
import com.bitwig.dawproject.timeline.Warp;
import com.bitwig.dawproject.timeline.Warps;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.AudioPart;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.Fade;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.NoteEvent;


/**
 * Resolves nested, linked and looped clips to the notes and parts of audio files which are played.
 *
 * @author Jürgen Moßgraber
 */
public class ClipFlattener
{
    /** The maximum number of clips in clips. */
    private static final int               MAXIMUM_CLIP_LEVEL = 10;
    /** The velocity for notes which have none. */
    private static final int               DEFAULT_VELOCITY   = 100;
    /** The maximum relative difference of play rates to be considered identical. */
    private static final double            RATE_TOLERANCE     = 0.01;

    private final INotifier                notifier;
    private final TempoMap                 tempoMap;
    private final Map<Track, TrackContent> contents           = new HashMap<> ();
    /** The names of the tracks by the ID of the message about what could not be converted. */
    private final Map<String, Set<String>> messages;


    /**
     * Converts positions in a timeline to beats on the arrangement.
     *
     * @param offset The position of the start of the timeline in beats
     * @param scale The number of beats of 1 unit of the timeline
     * @param isBeats True if the unit of the timeline is beats otherwise seconds
     * @param secondsScale The number of beats of 1 second
     */
    private record Position (double offset, double scale, boolean isBeats, double secondsScale)
    {
        public double toBeats (final double position)
        {
            return this.offset + position * this.scale;
        }


        public Position withUnit (final boolean unitIsBeats)
        {
            if (unitIsBeats == this.isBeats)
                return this;
            return new Position (this.offset, unitIsBeats ? this.scale / this.secondsScale : this.scale * this.secondsScale, unitIsBeats, this.secondsScale);
        }
    }


    /**
     * The visible part of the clips which contain the current content.
     *
     * @param track The track
     * @param start The start in beats
     * @param end The end in beats
     * @param level The number of clips which contain the content
     * @param fades The fades of these clips
     */
    private record Range (Track track, double start, double end, int level, List<Fade> fades)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param tempoMap The tempo changes
     * @param messages Where to add the names of the tracks which contain parts which could not be
     *            converted by the ID of the message
     */
    public ClipFlattener (final INotifier notifier, final TempoMap tempoMap, final Map<String, Set<String>> messages)
    {
        this.messages = messages;
        this.notifier = notifier;
        this.tempoMap = tempoMap;
    }


    /**
     * Get the content of all tracks which have any.
     *
     * @return The content
     */
    public Map<Track, TrackContent> getContents ()
    {
        return this.contents;
    }


    /**
     * Add the content of the arrangement or of a track in the arrangement.
     *
     * @param timeline The timeline
     * @param ownerTrack The track, null if not known yet
     * @param isBeats True if the time unit of the parent timeline is beats
     */
    public void addTimeline (final Timeline timeline, final Track ownerTrack, final boolean isBeats)
    {
        final Track track = timeline.track == null ? ownerTrack : timeline.track;
        final boolean timelineIsBeats = TimeUtils.updateIsBeats (timeline, isBeats);
        switch (timeline)
        {
            case final Lanes lanes:
                for (final Timeline lane: lanes.lanes)
                    this.addTimeline (lane, track, timelineIsBeats);
                break;

            case final Clips clips:
                for (final Clip clip: clips.clips)
                    this.addClip (clip, track, timelineIsBeats, clip.time);
                break;

            case final Points points:
                if (!points.points.isEmpty ())
                    this.addMessage ("IDS_BENTO_AUTOMATION_NOT_CONVERTED", track);
                break;

            // Notes and audio which are not in a clip
            case final Notes _,final Audio _,final Warps _:
                final Clip clip = new Clip ();
                clip.content = timeline;
                clip.duration = Double.valueOf (Double.MAX_VALUE);
                this.addClip (clip, track, timelineIsBeats, 0);
                break;

            default:
                break;
        }
    }


    /**
     * Add a clip which is not contained in another clip.
     *
     * @param clip The clip
     * @param track The track
     * @param isBeats True if the time unit of the parent timeline is beats
     * @param time The position to use for the clip
     */
    public void addClip (final Clip clip, final Track track, final boolean isBeats, final double time)
    {
        if (track == null)
        {
            this.addMessage ("IDS_BENTO_CLIP_WITHOUT_TRACK", null);
            return;
        }

        // The tempo cannot change in a project of the Bento. Use the tempo at the start of the clip
        // for all lengths in seconds
        final double seconds = this.tempoMap.toSeconds (time, isBeats);
        final double start = isBeats ? time : TempoConverter.secondsToBeats (seconds, this.tempoMap.getTempoChanges ());
        final double secondsScale = this.tempoMap.getTempoAt (seconds).getTempo () / 60.0;
        final Position position = new Position (start, isBeats ? 1 : secondsScale, isBeats, secondsScale);
        this.convertClip (clip, position, new Range (track, 0, Double.MAX_VALUE, 0, List.of ()));
    }


    /**
     * Convert a clip.
     *
     * @param clip The clip
     * @param position The position of the clip
     * @param range The visible range of the parent clip
     */
    private void convertClip (final Clip clip, final Position position, final Range range)
    {
        if (clip.enable != null && !clip.enable.booleanValue ())
        {
            this.addMessage ("IDS_BENTO_MUTED_CLIP_NOT_CONVERTED", range.track);
            return;
        }
        final Timeline content = clip.content == null ? clip.reference : clip.content;
        if (content == null)
            return;
        // Clips can be linked, prevent an endless recursion if a clip contains itself
        if (range.level > MAXIMUM_CLIP_LEVEL)
        {
            this.notifier.logError ("IDS_NOTIFY_TOO_MANY_NESTED_CLIPS", Double.toString (position.offset));
            return;
        }

        // The number of beats of 1 unit of the content
        final double contentScale = position.withUnit (TimeUtils.updateClipContentTimeIsBeats (clip, position.isBeats)).scale;
        final double playRange = TimeUtils.getPlayRange (clip);
        final double duration = clip.duration == null ? playRange * contentScale : clip.duration.doubleValue () * position.scale;
        if (duration <= 0)
        {
            this.addMessage ("IDS_BENTO_CLIP_WITHOUT_LENGTH", range.track);
            return;
        }

        // A negative value is a crossfade: the clip starts earlier
        final double fadeScale = clip.fadeTimeUnit == null ? position.scale : position.withUnit (clip.fadeTimeUnit == TimeUnit.BEATS).scale;
        final double fadeIn = clip.fadeInTime == null ? 0 : clip.fadeInTime.doubleValue () * fadeScale;
        final double fadeOut = clip.fadeOutTime == null ? 0 : Math.max (0, clip.fadeOutTime.doubleValue () * fadeScale);
        final double crossfade = Math.max (0, -fadeIn);
        final double start = position.offset - crossfade;
        final double end = position.offset + duration;
        final double playStart = (clip.playStart == null ? 0 : clip.playStart.doubleValue ()) - crossfade / contentScale;

        final List<Fade> fades = new ArrayList<> (range.fades);
        if (fadeIn != 0 || fadeOut > 0)
            fades.add (new Fade (start, Math.abs (fadeIn), end, fadeOut));
        final Range clipRange = new Range (range.track, Math.max (range.start, start), Math.min (range.end, end), range.level + 1, fades);

        final boolean contentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, position.isBeats);
        final double loopStart = clip.loopStart == null ? 0 : clip.loopStart.doubleValue ();
        final double loopEnd = clip.loopEnd == null ? -1 : clip.loopEnd.doubleValue ();
        final double loopLength = (loopEnd - loopStart) * contentScale;
        if (loopLength <= TrackContent.TOLERANCE || playStart >= loopEnd)
        {
            this.convertContent (content, new Position (start - playStart * contentScale, contentScale, contentIsBeats, position.secondsScale), clipRange);
            return;
        }

        // The first pass starts at the play start, all others at the loop start
        double passStart = start;
        double contentStart = playStart;
        while (passStart < clipRange.end - TrackContent.TOLERANCE)
        {
            final double passEnd = passStart + (loopEnd - contentStart) * contentScale;
            if (passEnd > clipRange.start)
            {
                final Range passRange = new Range (clipRange.track, Math.max (clipRange.start, passStart), Math.min (clipRange.end, passEnd), clipRange.level, clipRange.fades);
                this.convertContent (content, new Position (passStart - contentStart * contentScale, contentScale, contentIsBeats, position.secondsScale), passRange);
            }
            passStart = passEnd;
            contentStart = loopStart;
        }
    }


    private void convertContent (final Timeline content, final Position parentPosition, final Range range)
    {
        final Position position = parentPosition.withUnit (TimeUtils.updateIsBeats (content, parentPosition.isBeats));
        switch (content)
        {
            case final Lanes lanes:
                final double volume = this.getVolume (lanes, range);
                for (final Timeline lane: lanes.lanes)
                    if (lane instanceof Audio || lane instanceof Warps)
                        this.convertAudio (lane, position, range, volume);
                    else if (!(lane instanceof Points))
                        this.convertContent (lane, position, range);
                break;

            case final Clips clips:
                for (final Clip clip: clips.clips)
                {
                    final Position clipPosition = new Position (position.toBeats (clip.time), position.scale, position.isBeats, position.secondsScale);
                    // Skip clips which are not visible
                    if (clipPosition.offset < range.end - TrackContent.TOLERANCE)
                        this.convertClip (clip, clipPosition, range);
                }
                break;

            case final Notes notes:
                this.convertNotes (notes, position, range);
                break;

            case final Audio _,final Warps _:
                this.convertAudio (content, parentPosition, range, 1);
                break;

            case final Video _:
                this.addMessage ("IDS_BENTO_VIDEO_NOT_CONVERTED", range.track);
                break;

            default:
                break;
        }
    }


    private void convertNotes (final Notes notes, final Position position, final Range range)
    {
        final TrackContent trackContent = this.getTrackContent (range.track);
        for (final Note note: notes.notes)
        {
            final double start = position.toBeats (note.time.doubleValue ());
            if (start < range.start - TrackContent.TOLERANCE || start >= range.end - TrackContent.TOLERANCE)
                continue;
            final double end = Math.min (range.end, start + note.duration.doubleValue () * position.scale);
            if (end <= start)
                continue;
            final int velocity = note.velocity == null ? DEFAULT_VELOCITY : Math.clamp (Math.round (note.velocity.doubleValue () * 127.0), 1, 127);
            trackContent.notes.add (new NoteEvent (start, end, note.channel, note.key, velocity, false));
        }
    }


    private void convertAudio (final Timeline content, final Position parentPosition, final Range range, final double volume)
    {
        final Position position = parentPosition.withUnit (TimeUtils.updateIsBeats (content, parentPosition.isBeats));
        // The visible range in the timeline of the content, there is nothing before its start
        final double start = Math.max (0, (range.start - position.offset) / position.scale);
        final double end = (range.end - position.offset) / position.scale;

        if (content instanceof final Audio audio)
        {
            final double secondsPerUnit = position.scale / position.secondsScale;
            this.addAudioPart (audio, position, range, start, end, start * secondsPerUnit, end * secondsPerUnit, volume);
            return;
        }

        if (!(content instanceof final Warps warps) || warps.events.size () < 2)
            return;
        if (!(warps.content instanceof final Audio audio))
        {
            this.addMessage ("IDS_BENTO_VIDEO_NOT_CONVERTED", range.track);
            return;
        }
        final double secondsPerContentUnit = TimeUtils.updateWarpsTimeIsBeats (warps, position.isBeats) ? 1 / position.secondsScale : 1;
        final double sourceStart = warpToContent (warps.events, start) * secondsPerContentUnit;
        final double sourceEnd = warpToContent (warps.events, end) * secondsPerContentUnit;
        if (!isLinear (warps.events, start, end))
            this.addMessage ("IDS_BENTO_WARPS_AVERAGED", range.track);
        this.addAudioPart (audio, position, range, start, end, sourceStart, sourceEnd, volume);
    }


    private void addAudioPart (final Audio audio, final Position position, final Range range, final double start, final double end, final double sourceStart, final double sourceEnd, final double volume)
    {
        if (audio.file == null || audio.file.path == null || end <= start || sourceEnd <= sourceStart)
            return;

        // The clip can be longer than the file
        double partEnd = end;
        double partSourceEnd = sourceEnd;
        if (audio.duration > 0 && sourceEnd > audio.duration)
        {
            if (sourceStart >= audio.duration)
                return;
            partSourceEnd = audio.duration;
            partEnd = start + (end - start) * (audio.duration - sourceStart) / (sourceEnd - sourceStart);
        }
        this.getTrackContent (range.track).audioParts.add (new AudioPart (position.toBeats (start), position.toBeats (partEnd), audio.file.path, sourceStart, partSourceEnd, volume, range.fades));
    }


    private static double warpToContent (final List<Warp> events, final double time)
    {
        // The first and last segment are also used outside of the warps
        int index = 1;
        while (index < events.size () - 1 && events.get (index).time <= time)
            index++;
        final Warp from = events.get (index - 1);
        return from.contentTime + (time - from.time) * getRate (events, index);
    }


    private static double getRate (final List<Warp> events, final int index)
    {
        final Warp from = events.get (index - 1);
        final Warp to = events.get (index);
        return to.time > from.time ? (to.contentTime - from.contentTime) / (to.time - from.time) : 1;
    }


    /**
     * Check if the play rate does not change in the given range.
     *
     * @param events The warp events
     * @param start The start of the range
     * @param end The end of the range
     * @return True if there is only 1 play rate
     */
    private static boolean isLinear (final List<Warp> events, final double start, final double end)
    {
        final double startContent = warpToContent (events, start);
        final double rate = (warpToContent (events, end) - startContent) / (end - start);
        for (final Warp event: events)
            if (event.time > start && event.time < end && Math.abs (startContent + (event.time - start) * rate - event.contentTime) > RATE_TOLERANCE)
                return false;
        return true;
    }


    /**
     * Get the volume from the expressions of an audio clip.
     *
     * @param lanes The content of the clip
     * @param range The range
     * @return The volume factor
     */
    private double getVolume (final Lanes lanes, final Range range)
    {
        double volume = 1;
        for (final Timeline lane: lanes.lanes)
        {
            if (!(lane instanceof final Points points) || points.points.isEmpty ())
                continue;
            final ExpressionType expression = points.target == null ? null : points.target.expression;
            final boolean isGain = expression == ExpressionType.GAIN && (points.unit == null || points.unit == Unit.LINEAR);
            if (isGain && points.points.get (0) instanceof final RealPoint point && point.value != null && isConstant (points, point.value.doubleValue ()))
                volume *= Math.max (0, point.value.doubleValue ());
            else if (expression == ExpressionType.GAIN || expression == ExpressionType.PAN || expression == ExpressionType.TRANSPOSE)
                this.addMessage ("IDS_BENTO_EXPRESSION_NOT_CONVERTED", range.track);
            else
                this.addMessage ("IDS_BENTO_AUTOMATION_NOT_CONVERTED", range.track);
        }
        return volume;
    }


    private static boolean isConstant (final Points points, final double value)
    {
        return points.points.stream ().allMatch (point -> point instanceof final RealPoint realPoint && realPoint.value != null && Math.abs (realPoint.value.doubleValue () - value) < TrackContent.TOLERANCE);
    }


    private TrackContent getTrackContent (final Track track)
    {
        return this.contents.computeIfAbsent (track, _ -> new TrackContent ());
    }


    private void addMessage (final String messageID, final Track track)
    {
        this.messages.computeIfAbsent (messageID, _ -> new LinkedHashSet<> ()).add (track == null || track.name == null || track.name.isBlank () ? "?" : track.name);
    }
}
