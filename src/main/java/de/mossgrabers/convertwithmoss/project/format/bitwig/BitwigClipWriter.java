// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.Interpolation;
import com.bitwig.dawproject.Parameter;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.BoolPoint;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Point;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.RealPoint;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Video;
import com.bitwig.dawproject.timeline.Warp;
import com.bitwig.dawproject.timeline.Warps;

import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;


/**
 * Converts the clips of a DAWproject. A clip of Bitwig contains either notes or several parts of
 * audio files, but no other clips. Therefore, nested clips are resolved.
 *
 * @author Jürgen Moßgraber
 */
class BitwigClipWriter
{
    /** The maximum number of clips in clips. */
    private static final int                              MAXIMUM_CLIP_LEVEL = 10;
    private static final double                           DEFAULT_VELOCITY   = 100.0 / 127.0;
    private static final double                           TOLERANCE          = 0.0001;
    /** The maximum relative difference of the tempo of audio which is not stretched. */
    private static final double                           RATE_TOLERANCE     = 0.0005;

    private final BitwigProjectTemplate                   template;
    private final TempoMap                                tempoMap;
    /** Provides the description of an audio file. */
    private final Function<Audio, Optional<BitwigObject>> audioFiles;
    /** Logs the ID of a message for the name of a track. */
    private final BiConsumer<String, String>              messages;


    /**
     * The points of a MIDI controller, pitch bend or channel pressure.
     *
     * @param expression The type
     * @param channel The MIDI channel
     * @param controller The controller, only used for the type channel controller
     * @param points The points in beats
     */
    record MidiAutomation (ExpressionType expression, int channel, int controller, List<ValuePoint> points)
    {
        /**
         * Get a key which is identical for all automation of the same type, channel and controller.
         *
         * @return The key
         */
        String getKey ()
        {
            return createKey (this.expression, this.channel, this.controller);
        }


        static String createKey (final ExpressionType expression, final int channel, final int controller)
        {
            return expression + " " + channel + " " + controller;
        }
    }


    /**
     * The points of a parameter of the mixer or a device. The values are not converted.
     *
     * @param parameter The parameter
     * @param unit The unit of the values, null to use the one of the parameter
     * @param points The points in beats, switches have the values 0 and 1
     */
    record ParameterAutomation (Parameter parameter, Unit unit, List<ValuePoint> points)
    {
        /**
         * Create a timeline from the points.
         *
         * @return The timeline, the time unit is beats
         */
        Points toTimeline ()
        {
            final Points result = new Points ();
            result.timeUnit = TimeUnit.BEATS;
            result.unit = this.unit;
            result.target.parameter = this.parameter;
            for (final ValuePoint point: this.points)
                result.points.add (Utility.createPoint (point.position, point.value, Interpolation.LINEAR));
            return result;
        }
    }


    /**
     * The automation of a clip.
     *
     * @param midi The MIDI automation
     * @param parameters The automation of parameters
     */
    record ClipAutomation (List<MidiAutomation> midi, List<ParameterAutomation> parameters)
    {
        // Intentionally empty
    }


    /**
     * A point.
     *
     * @param position The position in beats
     * @param value The value
     */
    record ValuePoint (double position, double value)
    {
        // Intentionally empty
    }


    /**
     * A converted clip. A clip of a DAWproject can contain notes as well as audio.
     *
     * @param noteClip The clip with the notes, null if there are none
     * @param audioClip The clip with the audio, null if there is none
     * @param playedAutomation The automation which is played. Loops are repeated, the positions are
     *            relative to the start of the clip
     * @param automation The automation in the content of the clip
     */
    record ConvertedClip (BitwigObject noteClip, BitwigObject audioClip, ClipAutomation playedAutomation, ClipAutomation automation)
    {
        /**
         * Get the clip, if there are 2 the one with the notes.
         *
         * @return The clip
         */
        BitwigObject getClip ()
        {
            return this.noteClip == null ? this.audioClip : this.noteClip;
        }
    }


    /**
     * Converts the positions in a timeline to beats in the clip.
     *
     * @param offset The position of the start of the timeline in beats
     * @param scale The number of beats of 1 unit of the timeline
     * @param isBeats True if the unit of the timeline is beats otherwise seconds
     * @param secondsScale The number of beats of 1 second
     */
    private record Position (double offset, double scale, boolean isBeats, double secondsScale)
    {
        double toBeats (final double position)
        {
            return this.offset + position * this.scale;
        }


        Position withUnit (final boolean unitIsBeats)
        {
            if (unitIsBeats == this.isBeats)
                return this;
            return new Position (this.offset, unitIsBeats ? this.scale / this.secondsScale : this.scale * this.secondsScale, unitIsBeats, this.secondsScale);
        }
    }


    /**
     * The settings of the clips which contain the current content.
     *
     * @param start The start of the visible range in beats
     * @param end The end of the visible range in beats
     * @param level The number of clips
     * @param isMuted True if one of the clips is muted
     * @param fadeIn The fade in of the most inner clip in beats
     * @param fadeOut The fade out of the most inner clip in beats
     */
    private record Range (double start, double end, int level, boolean isMuted, double fadeIn, double fadeOut)
    {
        boolean contains (final double position)
        {
            return position >= this.start - TOLERANCE && position < this.end - TOLERANCE;
        }
    }


    /** The content of a clip. */
    private static class Content
    {
        String                                    trackName;
        /** The notes by their channel and key. */
        final Map<Integer, List<BitwigObject>>    notes      = new TreeMap<> ();
        final List<BitwigObject>                  audio      = new ArrayList<> ();
        final Map<String, MidiAutomation>         automation = new TreeMap<> ();
        final Map<Parameter, ParameterAutomation> parameters = new LinkedHashMap<> ();
    }


    /**
     * Constructor.
     *
     * @param template The template
     * @param tempoMap The tempo changes
     * @param audioFiles Provides the description of an audio file, empty if it does not exist
     * @param messages Gets the ID of a message and the name of the track
     */
    BitwigClipWriter (final BitwigProjectTemplate template, final TempoMap tempoMap, final Function<Audio, Optional<BitwigObject>> audioFiles, final BiConsumer<String, String> messages)
    {
        this.template = template;
        this.tempoMap = tempoMap;
        this.audioFiles = audioFiles;
        this.messages = messages;
    }


    /**
     * Convert a clip of the arrangement or a scene.
     *
     * @param clip The clip
     * @param trackName The name of the track for messages
     * @param isBeats True if the time unit of the parent timeline is beats
     * @param time The position to use for the clip
     * @return The converted clip, empty if it has no length
     */
    Optional<ConvertedClip> convert (final Clip clip, final String trackName, final boolean isBeats, final double time)
    {
        final Timeline timeline = clip.content == null ? clip.reference : clip.content;
        if (timeline == null)
            return Optional.empty ();

        // Use the tempo at the start of the clip for all lengths of the content in seconds
        final double seconds = this.tempoMap.toSeconds (time, isBeats);
        final double start = isBeats ? time : TempoConverter.secondsToBeats (seconds, this.tempoMap.getTempoChanges ());
        final double secondsScale = this.tempoMap.getTempoAt (seconds).getTempo () / 60.0;
        final boolean contentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, isBeats);
        final double contentScale = contentIsBeats ? 1 : secondsScale;

        double playStart = clip.playStart == null ? 0 : clip.playStart.doubleValue () * contentScale;
        double loopStart = clip.loopStart == null ? 0 : clip.loopStart.doubleValue () * contentScale;
        final double loopLength = clip.loopEnd == null ? 0 : clip.loopEnd.doubleValue () * contentScale - loopStart;
        final boolean isLooped = loopLength > TOLERANCE && playStart < loopStart + loopLength;
        final double playRange = TimeUtils.getPlayRange (clip) * contentScale;
        double duration = clip.duration == null ? playRange : this.tempoMap.convertLength (isBeats ? 0 : time, clip.duration.doubleValue (), isBeats, true);
        if (!isLooped && playRange > 0)
            duration = Math.min (duration, playRange);
        if (duration <= 0)
        {
            this.messages.accept ("IDS_BITWIG_CLIP_WITHOUT_LENGTH", trackName);
            return Optional.empty ();
        }

        // The content cannot start before 0. Therefore, move it
        final double offset = Math.max (0, -Math.min (playStart, loopStart));
        playStart += offset;
        loopStart += offset;

        final Content content = new Content ();
        content.trackName = trackName;
        final boolean isMuted = clip.enable != null && !clip.enable.booleanValue ();
        this.convertContent (timeline, new Position (offset, contentScale, contentIsBeats, secondsScale), new Range (0, Double.MAX_VALUE, 0, false, 0, 0), content);

        final boolean hasAudio = !content.audio.isEmpty ();
        // Keep empty clips
        final boolean hasNotes = !content.notes.isEmpty () || !hasAudio && (!content.automation.isEmpty () || !content.parameters.isEmpty () || containsNotes (timeline, 0));
        BitwigObject noteClip = null;
        BitwigObject audioClip = null;
        if (hasNotes)
        {
            noteClip = this.template.createNoteClip ();
            final List<BitwigObject> lanes = new ArrayList<> ();
            for (final Map.Entry<Integer, List<BitwigObject>> entry: content.notes.entrySet ())
            {
                final BitwigObject lane = this.template.createNoteLane ();
                lane.set (BitwigProjectTag.LANE_KEY, Integer.valueOf (entry.getKey ().intValue () & 0x7F));
                lane.set (BitwigProjectTag.LANE_CHANNEL, Integer.valueOf (entry.getKey ().intValue () >> 7));
                entry.getValue ().sort (Comparator.comparingDouble (note -> note.getDouble (BitwigProjectTag.POSITION, 0)));
                lane.set (BitwigProjectTag.EVENTS, entry.getValue ());
                lanes.add (lane);
            }
            BitwigProjectTemplate.getContent (noteClip).getObject (BitwigProjectTag.CONTENT_LANES).set (BitwigProjectTag.LANES, lanes);
        }
        if (hasAudio)
        {
            audioClip = this.template.createAudioClip ();
            content.audio.sort (Comparator.comparingDouble (event -> event.getDouble (BitwigProjectTag.POSITION, 0)));
            BitwigProjectTemplate.getContent (audioClip).getObject (BitwigProjectTag.CONTENT_LANES).getObjects (BitwigProjectTag.LANES).getFirst ().set (BitwigProjectTag.EVENTS, content.audio);
            final double fadeScale = clip.fadeTimeUnit == null ? isBeats ? 1 : secondsScale : clip.fadeTimeUnit == TimeUnit.BEATS ? 1 : secondsScale;
            audioClip.set (BitwigProjectTag.CLIP_FADE_IN, Double.valueOf (clip.fadeInTime == null ? 0 : clip.fadeInTime.doubleValue () * fadeScale));
            audioClip.set (BitwigProjectTag.CLIP_FADE_OUT, Double.valueOf (clip.fadeOutTime == null ? 0 : clip.fadeOutTime.doubleValue () * fadeScale));
        }

        for (final BitwigObject result: new BitwigObject []
        {
            noteClip,
            audioClip
        })
        {
            if (result == null)
                continue;
            result.set (BitwigProjectTag.POSITION, Double.valueOf (start));
            result.set (BitwigProjectTag.DURATION, Double.valueOf (duration));
            result.set (BitwigProjectTag.IS_MUTED, Boolean.valueOf (isMuted));
            final BitwigObject clipContent = BitwigProjectTemplate.getContent (result);
            clipContent.set (BitwigProjectTag.CLIP_NAME, clip.name == null ? "" : clip.name);
            clipContent.set (BitwigProjectTag.CLIP_COLOR, BitwigProjectDestination.toColor (clip.color));

            final BitwigObject range = result.getObject (BitwigProjectTag.CLIP_RANGE);
            // A loop is also stored if it is not reached, since the clip starts behind it
            final boolean hasLoop = loopLength > TOLERANCE;
            range.set (BitwigProjectTag.RANGE_IS_LOOPED, Boolean.valueOf (hasLoop));
            final BitwigObject loop = range.getObject (BitwigProjectTag.RANGE_LOOP);
            loop.set (BitwigProjectTag.POSITION, Double.valueOf (hasLoop ? loopStart : 0));
            loop.set (BitwigProjectTag.DURATION, Double.valueOf (hasLoop ? loopLength : duration));
            range.getObject (BitwigProjectTag.RANGE_START).set (BitwigProjectTag.POSITION, Double.valueOf (playStart));
            range.getObject (BitwigProjectTag.RANGE_STOP).set (BitwigProjectTag.POSITION, Double.valueOf (playStart + duration));
        }

        final ClipAutomation automation = new ClipAutomation (new ArrayList<> (content.automation.values ()), new ArrayList<> (content.parameters.values ()));
        final ClipAutomation playedAutomation = new ClipAutomation (new ArrayList<> (), new ArrayList<> ());
        if (!isMuted)
        {
            final double finalPlayStart = playStart;
            final double finalLoopStart = loopStart;
            final double finalDuration = duration;
            final UnaryOperator<List<ValuePoint>> player = points -> getPlayedPoints (points, finalPlayStart, finalDuration, isLooped, finalLoopStart, loopLength);
            for (final MidiAutomation midi: automation.midi)
                playedAutomation.midi.add (new MidiAutomation (midi.expression, midi.channel, midi.controller, player.apply (midi.points)));
            for (final ParameterAutomation parameter: automation.parameters)
                playedAutomation.parameters.add (new ParameterAutomation (parameter.parameter, parameter.unit, player.apply (parameter.points)));
            playedAutomation.midi.removeIf (midi -> midi.points.isEmpty ());
            playedAutomation.parameters.removeIf (parameter -> parameter.points.isEmpty ());
        }
        return Optional.of (new ConvertedClip (noteClip, audioClip, playedAutomation, automation));
    }


    private static boolean containsNotes (final Timeline timeline, final int level)
    {
        if (level > MAXIMUM_CLIP_LEVEL)
            return false;
        return switch (timeline)
        {
            case final Notes _ -> true;
            case final Lanes lanes -> lanes.lanes.stream ().anyMatch (lane -> containsNotes (lane, level + 1));
            case final Clips clips -> clips.clips.stream ().anyMatch (clip -> clip.content != null && containsNotes (clip.content, level + 1));
            case null, default -> false;
        };
    }


    /**
     * The automation of the arranger is not part of the clips but stored in the lanes of the track.
     * Therefore, repeat it if the clip is looped.
     *
     * @param contentPoints The points in the content of the clip
     * @param playStart The start of the playback
     * @param duration The length of the clip
     * @param isLooped True if the clip is looped
     * @param loopStart The start of the loop
     * @param loopLength The length of the loop
     * @return The points, the positions are relative to the start of the clip
     */
    private static List<ValuePoint> getPlayedPoints (final List<ValuePoint> contentPoints, final double playStart, final double duration, final boolean isLooped, final double loopStart, final double loopLength)
    {
        final List<ValuePoint> points = new ArrayList<> ();
        double passStart = 0;
        double contentStart = playStart;
        while (passStart < duration - TOLERANCE)
        {
            final double passLength = isLooped ? Math.min (duration - passStart, loopStart + loopLength - contentStart) : duration;
            final List<ValuePoint> pass = new ArrayList<> ();
            for (final ValuePoint point: contentPoints)
                if (point.position >= contentStart - TOLERANCE && point.position <= contentStart + passLength + TOLERANCE)
                    pass.add (new ValuePoint (passStart + point.position - contentStart, point.value));
            appendPoints (points, pass);
            passStart += passLength;
            contentStart = loopStart;
        }
        return points;
    }


    /**
     * Add points to other ones. The last value is held up to the first new one, since a value does
     * not change between clips.
     *
     * @param points Where to add the points
     * @param newPoints The points to add
     */
    static void appendPoints (final List<ValuePoint> points, final List<ValuePoint> newPoints)
    {
        if (!points.isEmpty () && !newPoints.isEmpty () && points.getLast ().value != newPoints.getFirst ().value)
            points.add (new ValuePoint (newPoints.getFirst ().position, points.getLast ().value));
        points.addAll (newPoints);
    }


    private void convertContent (final Timeline timeline, final Position parentPosition, final Range range, final Content content)
    {
        final Position position = parentPosition.withUnit (TimeUtils.updateIsBeats (timeline, parentPosition.isBeats));
        switch (timeline)
        {
            case final Notes notes:
                for (final Note note: notes.notes)
                    this.convertNote (note, position, range, content);
                break;

            case final Audio _,final Warps _:
                this.convertAudio (timeline, parentPosition, range, List.of (), content);
                break;

            case final Clips clips:
                for (final Clip clip: clips.clips)
                    this.convertNestedClip (clip, position, range, content);
                break;

            case final Lanes lanes:
                this.convertLanes (lanes, position, range, content);
                break;

            case final Points points:
                this.convertAutomation (points, position, range, content);
                break;

            case final Video _:
                this.messages.accept ("IDS_BENTO_VIDEO_NOT_CONVERTED", content.trackName);
                break;

            default:
                break;
        }
    }


    private void convertLanes (final Lanes lanes, final Position position, final Range range, final Content content)
    {
        final List<Points> expressions = new ArrayList<> ();
        for (final Timeline lane: lanes.lanes)
            if (lane instanceof final Points points && points.target != null && (points.target.expression == ExpressionType.GAIN || points.target.expression == ExpressionType.PAN || points.target.expression == ExpressionType.TRANSPOSE))
                expressions.add (points);

        boolean hasAudio = false;
        for (final Timeline lane: lanes.lanes)
            if (lane instanceof Audio || lane instanceof Warps)
            {
                hasAudio = true;
                this.convertAudio (lane, position, range, expressions, content);
            }
            else if (!(lane instanceof final Points points) || !expressions.contains (points))
                this.convertContent (lane, position, range, content);
        if (!hasAudio && !expressions.isEmpty ())
            this.messages.accept ("IDS_BITWIG_EXPRESSIONS_NOT_WRITTEN", content.trackName);
    }


    /**
     * Add the content of a clip which is contained in another clip.
     *
     * @param clip The clip
     * @param position The position of the parent
     * @param range The range of the parent
     * @param content Where to add the content
     */
    private void convertNestedClip (final Clip clip, final Position position, final Range range, final Content content)
    {
        final Timeline timeline = clip.content == null ? clip.reference : clip.content;
        // Clips can be linked, prevent an endless recursion if a clip contains itself
        if (timeline == null || range.level >= MAXIMUM_CLIP_LEVEL)
            return;

        final boolean contentIsBeats = TimeUtils.updateClipContentTimeIsBeats (clip, position.isBeats);
        final double contentScale = position.withUnit (contentIsBeats).scale;
        final double start = position.toBeats (clip.time);
        final double playRange = TimeUtils.getPlayRange (clip);
        final double loopStart = clip.loopStart == null ? 0 : clip.loopStart.doubleValue ();
        final double loopEnd = clip.loopEnd == null ? -1 : clip.loopEnd.doubleValue ();
        final double playStart = clip.playStart == null ? 0 : clip.playStart.doubleValue ();
        final boolean isLooped = (loopEnd - loopStart) * contentScale > TOLERANCE && playStart < loopEnd;
        double duration = clip.duration == null ? playRange * contentScale : clip.duration.doubleValue () * position.scale;
        if (!isLooped && playRange > 0)
            duration = Math.min (duration, playRange * contentScale);
        if (duration <= 0)
        {
            this.messages.accept ("IDS_BITWIG_CLIP_WITHOUT_LENGTH", content.trackName);
            return;
        }

        final double fadeScale = clip.fadeTimeUnit == null ? position.scale : position.withUnit (clip.fadeTimeUnit == TimeUnit.BEATS).scale;
        final double fadeIn = clip.fadeInTime == null ? 0 : clip.fadeInTime.doubleValue () * fadeScale;
        final double fadeOut = clip.fadeOutTime == null ? 0 : clip.fadeOutTime.doubleValue () * fadeScale;
        final boolean isMuted = range.isMuted || clip.enable != null && !clip.enable.booleanValue ();
        final double rangeStart = Math.max (range.start, start);
        final double rangeEnd = Math.min (range.end, start + duration);
        if (range.fadeIn != 0 || range.fadeOut != 0 || isLooped && (fadeIn != 0 || fadeOut != 0))
            this.messages.accept ("IDS_BITWIG_NESTED_FADES_NOT_WRITTEN", content.trackName);
        if (!isLooped)
        {
            final Position contentPosition = new Position (start - playStart * contentScale, contentScale, contentIsBeats, position.secondsScale);
            this.convertContent (timeline, contentPosition, new Range (rangeStart, rangeEnd, range.level + 1, isMuted, fadeIn, fadeOut), content);
            return;
        }

        // The first pass starts at the play start, all others at the loop start
        double passStart = start;
        double contentStart = playStart;
        while (passStart < rangeEnd - TOLERANCE)
        {
            final double passEnd = passStart + (loopEnd - contentStart) * contentScale;
            final Position contentPosition = new Position (passStart - contentStart * contentScale, contentScale, contentIsBeats, position.secondsScale);
            this.convertContent (timeline, contentPosition, new Range (Math.max (rangeStart, passStart), Math.min (rangeEnd, passEnd), range.level + 1, isMuted, 0, 0), content);
            passStart = passEnd;
            contentStart = loopStart;
        }
    }

    // -----------------------------------------------------------
    // Notes


    private void convertNote (final Note note, final Position position, final Range range, final Content content)
    {
        final double start = position.toBeats (note.time.doubleValue ());
        if (!range.contains (start) || note.key < 0 || note.key > 127)
            return;
        final double length = Math.min (range.end - start, note.duration.doubleValue () * position.scale);
        if (length <= 0)
            return;

        final BitwigObject result = this.template.createNote ();
        result.set (BitwigProjectTag.POSITION, Double.valueOf (start));
        result.set (BitwigProjectTag.DURATION, Double.valueOf (length));
        result.set (BitwigProjectTag.IS_MUTED, Boolean.valueOf (range.isMuted));
        result.set (BitwigProjectTag.NOTE_VELOCITY, Double.valueOf (note.velocity == null ? DEFAULT_VELOCITY : Math.clamp (note.velocity.doubleValue (), 0, 1)));
        result.set (BitwigProjectTag.NOTE_RELEASE, Double.valueOf (note.releaseVelocity == null ? 0 : Math.clamp (note.releaseVelocity.doubleValue (), 0, 1)));

        final List<Points> expressions = new ArrayList<> ();
        switch (note.content)
        {
            case null:
                break;
            case final Points points:
                expressions.add (points);
                break;
            case final Lanes lanes:
                for (final Timeline lane: lanes.lanes)
                    if (lane instanceof final Points points)
                        expressions.add (points);
                break;
            default:
                this.messages.accept ("IDS_BITWIG_EXPRESSIONS_NOT_WRITTEN", content.trackName);
                break;
        }
        final Position notePosition = new Position (0, position.scale, position.isBeats, position.secondsScale);
        this.convertExpressions (result.getObject (BitwigProjectTag.EXPRESSIONS), expressions, notePosition, content, true);
        content.notes.computeIfAbsent (Integer.valueOf (Math.clamp (note.channel, 0, 15) << 7 | note.key), _ -> new ArrayList<> ()).add (result);
    }


    /**
     * Fill the expressions of a note or audio event.
     *
     * @param bitwigExpressions The expressions to fill, all of them contain 1 point
     * @param expressions The expressions to convert
     * @param position Converts the positions of the points
     * @param content The content of the clip
     * @param isNote True if it is a note, otherwise it is an audio event
     */
    private void convertExpressions (final BitwigObject bitwigExpressions, final List<Points> expressions, final Position position, final Content content, final boolean isNote)
    {
        final List<Integer> usedFields = new ArrayList<> ();
        for (final Points points: expressions)
        {
            final ExpressionType type = points.target == null ? null : points.target.expression;
            final boolean isNormalized = points.unit == Unit.NORMALIZED;
            final DoubleUnaryOperator bipolar = value -> Math.clamp (isNormalized ? value * 2.0 - 1.0 : value, -1, 1);
            final DoubleUnaryOperator converter;
            final int fieldID;
            switch (type)
            {
                case GAIN:
                    fieldID = BitwigProjectTag.EXPRESSION_GAIN;
                    converter = points.unit == Unit.DECIBEL ? value -> Math.cbrt (Math.pow (10, value / 20.0)) : value -> Math.cbrt (Math.max (0, value));
                    break;
                case PAN:
                    fieldID = BitwigProjectTag.EXPRESSION_PANORAMA;
                    converter = bipolar;
                    break;
                case TRANSPOSE:
                    fieldID = BitwigProjectTag.EXPRESSION_TRANSPOSE;
                    converter = DoubleUnaryOperator.identity ();
                    break;
                case TIMBRE:
                    fieldID = isNote ? BitwigProjectTag.EXPRESSION_TIMBRE : -1;
                    converter = bipolar;
                    break;
                case PRESSURE, POLY_PRESSURE:
                    fieldID = isNote ? BitwigProjectTag.EXPRESSION_PRESSURE : -1;
                    converter = value -> Math.clamp (value, 0, 1);
                    break;
                case null, default:
                    fieldID = -1;
                    converter = DoubleUnaryOperator.identity ();
                    break;
            }
            if (fieldID < 0 || usedFields.contains (Integer.valueOf (fieldID)))
            {
                this.messages.accept ("IDS_BITWIG_EXPRESSIONS_NOT_WRITTEN", content.trackName);
                continue;
            }
            final List<ValuePoint> valuePoints = createValuePoints (points, position.withUnit (TimeUtils.updateIsBeats (points, position.isBeats))::toBeats, converter);
            if (valuePoints.isEmpty ())
                continue;
            usedFields.add (Integer.valueOf (fieldID));
            setPoints (bitwigExpressions.getObject (fieldID), valuePoints);
        }

        final List<Integer> fields = new ArrayList<> (List.of (Integer.valueOf (BitwigProjectTag.EXPRESSION_GAIN), Integer.valueOf (BitwigProjectTag.EXPRESSION_PANORAMA), Integer.valueOf (BitwigProjectTag.EXPRESSION_TRANSPOSE)));
        if (isNote)
            fields.addAll (List.of (Integer.valueOf (BitwigProjectTag.EXPRESSION_TIMBRE), Integer.valueOf (BitwigProjectTag.EXPRESSION_PRESSURE)));
        fields.removeAll (usedFields);
        for (final Integer fieldID: fields)
            bitwigExpressions.set (fieldID.intValue (), null);
    }


    /**
     * Convert the points of an envelope. Held values end with 2 points at the same position, same
     * as if Bitwig imports them.
     *
     * @param points The points
     * @param timeConverter Converts the position to beats
     * @param valueConverter Converts the values
     * @return The points, sorted by their position
     */
    static List<ValuePoint> createValuePoints (final Points points, final DoubleUnaryOperator timeConverter, final DoubleUnaryOperator valueConverter)
    {
        final List<RealPoint> realPoints = new ArrayList<> ();
        for (final Point point: points.points)
            if (point instanceof final RealPoint realPoint && realPoint.time != null && realPoint.value != null)
                realPoints.add (realPoint);
        realPoints.sort (Comparator.comparing (point -> point.time));

        final List<ValuePoint> result = new ArrayList<> ();
        boolean isHeld = false;
        for (final RealPoint point: realPoints)
        {
            final double position = timeConverter.applyAsDouble (point.time.doubleValue ());
            final double value = valueConverter.applyAsDouble (point.value.doubleValue ());
            if (isHeld && result.getLast ().value != value && result.getLast ().position < position)
                result.add (new ValuePoint (position, result.getLast ().value));
            result.add (new ValuePoint (position, value));
            isHeld = point.interpolation != Interpolation.LINEAR;
        }
        return result;
    }


    /**
     * Set the points of an expression or automation lane.
     *
     * @param object The object, needs to contain 1 point
     * @param points The points to set
     */
    static void setPoints (final BitwigObject object, final List<ValuePoint> points)
    {
        final BitwigObject pointTemplate = object.getObjects (BitwigProjectTag.EVENTS).getFirst ();
        final List<BitwigObject> bitwigPoints = new ArrayList<> ();
        for (final ValuePoint point: points)
        {
            final BitwigObject bitwigPoint = pointTemplate.copy ();
            bitwigPoint.set (BitwigProjectTag.POSITION, Double.valueOf (point.position));
            bitwigPoint.set (BitwigProjectTag.POINT_VALUE, Double.valueOf (point.value));
            bitwigPoints.add (bitwigPoint);
        }
        object.set (BitwigProjectTag.EVENTS, bitwigPoints);
    }


    private void convertAutomation (final Points points, final Position position, final Range range, final Content content)
    {
        if (points.target != null && points.target.parameter != null)
        {
            if (!range.isMuted)
                addParameterAutomation (points, position, range, content);
            return;
        }

        final ExpressionType type = points.target == null ? null : points.target.expression;
        if (type != ExpressionType.CHANNEL_CONTROLLER && type != ExpressionType.CHANNEL_PRESSURE && type != ExpressionType.PITCH_BEND)
        {
            if (!points.points.isEmpty ())
                this.messages.accept ("IDS_BITWIG_CLIP_AUTOMATION_NOT_WRITTEN", content.trackName);
            return;
        }
        if (range.isMuted)
            return;

        final List<ValuePoint> valuePoints = createValuePoints (points, position::toBeats, getMidiConverter (type));
        valuePoints.removeIf (point -> point.position < range.start - TOLERANCE || point.position > range.end + TOLERANCE);
        if (valuePoints.isEmpty ())
            return;
        final int channel = points.target.channel == null ? 0 : points.target.channel.intValue ();
        final int controller = points.target.controller == null ? 0 : points.target.controller.intValue ();
        appendPoints (content.automation.computeIfAbsent (MidiAutomation.createKey (type, channel, controller), _ -> new MidiAutomation (type, channel, controller, new ArrayList<> ())).points, valuePoints);
    }


    private static void addParameterAutomation (final Points points, final Position position, final Range range, final Content content)
    {
        final List<ValuePoint> valuePoints;
        if (points.target.parameter instanceof BoolParameter)
        {
            valuePoints = new ArrayList<> ();
            for (final Point point: points.points)
                if (point instanceof final BoolPoint boolPoint && boolPoint.value != null)
                    valuePoints.add (new ValuePoint (position.toBeats (point.time.doubleValue ()), boolPoint.value.booleanValue () ? 1 : 0));
        }
        else
            valuePoints = createValuePoints (points, position::toBeats, DoubleUnaryOperator.identity ());
        valuePoints.removeIf (point -> point.position < range.start - TOLERANCE || point.position > range.end + TOLERANCE);
        if (!valuePoints.isEmpty ())
            appendPoints (content.parameters.computeIfAbsent (points.target.parameter, _ -> new ParameterAutomation (points.target.parameter, points.unit, new ArrayList<> ())).points, valuePoints);
    }


    /**
     * Get the converter for the values of MIDI automation.
     *
     * @param type The type
     * @return The converter
     */
    static DoubleUnaryOperator getMidiConverter (final ExpressionType type)
    {
        return type == ExpressionType.PITCH_BEND ? value -> Math.clamp (value * 2.0 - 1.0, -1, 1) : value -> Math.clamp (value, 0, 1);
    }

    // -----------------------------------------------------------
    // Audio


    /**
     * Add a part of an audio file.
     *
     * @param timeline The audio file with or without warp markers
     * @param parentPosition The position of the start of the file
     * @param range The visible range
     * @param expressions The gain, panorama and transposition
     * @param content Where to add the audio
     */
    private void convertAudio (final Timeline timeline, final Position parentPosition, final Range range, final List<Points> expressions, final Content content)
    {
        final Position position = parentPosition.withUnit (TimeUtils.updateIsBeats (timeline, parentPosition.isBeats));
        final Audio audio;
        final List<Warp> warps = new ArrayList<> ();
        if (timeline instanceof final Warps warpsTimeline)
        {
            if (!(warpsTimeline.content instanceof final Audio warpedAudio))
            {
                this.messages.accept ("IDS_BENTO_VIDEO_NOT_CONVERTED", content.trackName);
                return;
            }
            audio = warpedAudio;
            final double secondsPerUnit = TimeUtils.updateWarpsTimeIsBeats (warpsTimeline, position.isBeats) ? 1 / position.secondsScale : 1;
            for (final Warp warp: warpsTimeline.events)
                warps.add (createWarp (warp.time * position.scale, warp.contentTime * secondsPerUnit));
            warps.sort (Comparator.comparingDouble (warp -> warp.time));
        }
        else
            audio = (Audio) timeline;

        final double beatsPerSecond = timeline instanceof Audio ? parentPosition.withUnit (false).scale : position.secondsScale;
        final boolean isTransposed = expressions.stream ().anyMatch (points -> points.target.expression == ExpressionType.TRANSPOSE && !points.points.isEmpty ());
        boolean isRaw = !isTransposed && Math.abs (beatsPerSecond / position.secondsScale - 1) < RATE_TOLERANCE;
        if (warps.size () < 2)
        {
            if (audio.duration <= 0)
            {
                this.messages.accept ("IDS_BITWIG_AUDIO_WITHOUT_LENGTH", content.trackName);
                return;
            }
            warps.clear ();
            warps.add (createWarp (0, 0));
            warps.add (createWarp (audio.duration * beatsPerSecond, audio.duration));
        }
        else
            // Bitwig also exports audio as raw which is not played with the original speed
            isRaw &= "raw".equals (audio.algorithm) && warps.stream ().allMatch (warp -> Math.abs (warp.time - warps.getFirst ().time - (warp.contentTime - warps.getFirst ().contentTime) * beatsPerSecond) < RATE_TOLERANCE * Math.max (1, warp.time));

        // There is nothing before the start and after the end of the file
        final double audioStart = Math.max (range.start, position.offset + toBeats (warps, 0));
        final double audioEnd = Math.min (range.end, position.offset + toBeats (warps, audio.duration > 0 ? audio.duration : warps.getLast ().contentTime));
        if (audioEnd - audioStart <= TOLERANCE)
            return;
        final Optional<BitwigObject> audioFile = this.audioFiles.apply (audio);
        if (audioFile.isEmpty ())
            return;

        final BitwigObject event = this.template.createAudioEvent ();
        event.set (BitwigProjectTag.POSITION, Double.valueOf (audioStart));
        event.set (BitwigProjectTag.DURATION, Double.valueOf (audioEnd - audioStart));
        event.set (BitwigProjectTag.IS_MUTED, Boolean.valueOf (range.isMuted));
        final double offset = audioStart - position.offset;
        event.set (BitwigProjectTag.EVENT_OFFSET, Double.valueOf (isRaw ? toSeconds (warps, offset) : offset));
        event.set (BitwigProjectTag.EVENT_END, Double.valueOf (audioFile.get ().getDouble (BitwigTag.AUDIO_LENGTH, 0)));
        event.set (BitwigProjectTag.EVENT_FADE_IN, Double.valueOf (range.fadeIn));
        event.set (BitwigProjectTag.EVENT_FADE_OUT, Double.valueOf (range.fadeOut));

        final BitwigObject properties = event.getObject (BitwigProjectTag.EXPRESSIONS);
        properties.getObject (BitwigProjectTag.AUDIO_SOURCE).set (BitwigProjectTag.AUDIO_FILE, audioFile.get ());
        properties.set (BitwigProjectTag.AUDIO_MODE, Integer.valueOf (getMode (audio.algorithm, isRaw)));
        final BitwigObject warpsObject = properties.getObject (BitwigProjectTag.AUDIO_WARPS);
        final BitwigObject warpTemplate = warpsObject.getObjects (BitwigProjectTag.EVENTS).getFirst ();
        final List<BitwigObject> bitwigWarps = new ArrayList<> ();
        for (final Warp warp: warps)
        {
            final BitwigObject bitwigWarp = warpTemplate.copy ();
            bitwigWarp.set (BitwigProjectTag.POSITION, Double.valueOf (warp.time));
            bitwigWarp.set (BitwigProjectTag.WARP_SECONDS, Double.valueOf (warp.contentTime));
            bitwigWarps.add (bitwigWarp);
        }
        warpsObject.set (BitwigProjectTag.EVENTS, bitwigWarps);
        this.convertExpressions (properties, expressions, new Position (0, parentPosition.scale, parentPosition.isBeats, parentPosition.secondsScale), content, false);
        content.audio.add (event);
    }


    private static int getMode (final String algorithm, final boolean isRaw)
    {
        if (isRaw)
            return BitwigProjectTag.MODE_RAW;
        return switch (algorithm)
        {
            case "repitch" -> BitwigProjectTag.MODE_REPITCH;
            case "elastique_pro" -> BitwigProjectTag.MODE_ELASTIQUE_PRO;
            case null, default -> BitwigProjectTag.MODE_STRETCH;
        };
    }


    private static Warp createWarp (final double time, final double contentTime)
    {
        final Warp warp = new Warp ();
        warp.time = time;
        warp.contentTime = contentTime;
        return warp;
    }


    private static double toBeats (final List<Warp> warps, final double seconds)
    {
        int index = 1;
        while (index < warps.size () - 1 && warps.get (index).contentTime <= seconds)
            index++;
        final Warp from = warps.get (index - 1);
        final Warp to = warps.get (index);
        final double length = to.contentTime - from.contentTime;
        return length <= 0 ? from.time : from.time + (seconds - from.contentTime) * (to.time - from.time) / length;
    }


    private static double toSeconds (final List<Warp> warps, final double position)
    {
        int index = 1;
        while (index < warps.size () - 1 && warps.get (index).time <= position)
            index++;
        final Warp from = warps.get (index - 1);
        final Warp to = warps.get (index);
        final double length = to.time - from.time;
        return length <= 0 ? from.contentTime : from.contentTime + (position - from.time) * (to.contentTime - from.contentTime) / length;
    }
}
