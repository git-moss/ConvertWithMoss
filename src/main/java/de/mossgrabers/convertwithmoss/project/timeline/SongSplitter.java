// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.timeline;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Marker;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.Timeline;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.core.MixerTrack;


/**
 * Splits the arrangement or the scenes of a project into sections for formats which can only store
 * a list of scenes. All positions and lengths of the result are in beats (quarter notes).
 *
 * @author Jürgen Moßgraber
 */
public class SongSplitter
{
    /** The length of a bar, always 4/4. */
    public static final int                BEATS_PER_BAR = 4;

    private final INotifier                notifier;
    private final Project                  project;
    private final TempoMap                 tempoMap;
    /** The names of the tracks which are not fully converted by the ID of the message. */
    private final Map<String, Set<String>> messages      = new TreeMap<> ();
    /** The content of the arrangement, null if not converted yet. */
    private Map<Track, TrackContent>       arrangement;


    /**
     * A part of the project which becomes a scene.
     *
     * @param name The name, might be null
     * @param start The start in beats
     * @param length The length in beats
     */
    public record Section (String name, double start, double length)
    {
        // Intentionally empty
    }


    /**
     * The project split into sections.
     *
     * @param sections The sections
     * @param contents The content of the tracks for each section
     */
    public record Song (List<Section> sections, Map<Track, List<TrackContent>> contents)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     * @param project The project to split
     */
    public SongSplitter (final INotifier notifier, final Project project)
    {
        this.notifier = notifier;
        this.project = project;
        this.tempoMap = createTempoMap (project, notifier);
    }


    /**
     * Get the tempo at the start of the project.
     *
     * @return The tempo
     */
    public double getTempo ()
    {
        return this.tempoMap.getTempoAt (0).getTempo ();
    }


    /**
     * Log everything which could not be converted, incl. the devices and sends.
     *
     * @param mixerTracks The tracks
     * @param isConverted Checks if a device is converted
     */
    public void logMessages (final List<MixerTrack> mixerTracks, final Predicate<Device> isConverted)
    {
        for (final MixerTrack mixerTrack: mixerTracks)
        {
            final Channel channel = mixerTrack.channel ();
            if (channel == null)
                continue;
            if (channel.devices != null && !channel.devices.stream ().allMatch (isConverted))
                this.messages.computeIfAbsent ("IDS_BENTO_DEVICES_NOT_CONVERTED", _ -> new LinkedHashSet<> ()).add (mixerTrack.name ());
            // Bitwig creates a send to each effect track, which is turned down if not used
            if (channel.sends != null && channel.sends.stream ().anyMatch (send -> send.volume == null || send.volume.value == null || send.volume.value.doubleValue () > 0))
                this.messages.computeIfAbsent ("IDS_BENTO_TRACK_SENDS_NOT_CONVERTED", _ -> new LinkedHashSet<> ()).add (mixerTrack.name ());
        }
        for (final Map.Entry<String, Set<String>> message: this.messages.entrySet ())
            this.notifier.logError (message.getKey (), String.join (", ", message.getValue ()));
    }


    /**
     * Use the parts between the markers of the arrangement as sections.
     *
     * @param maximumLength The maximum length of a section in beats
     * @return The song split at the markers and the song split without using them, empty if the
     *         arrangement does not contain any notes or audio
     */
    public List<Song> splitArrangement (final double maximumLength)
    {
        if (this.project.arrangement == null || this.project.arrangement.lanes == null)
            return List.of ();

        if (this.arrangement == null)
        {
            final ClipFlattener flattener = new ClipFlattener (this.notifier, this.tempoMap, this.messages);
            flattener.addTimeline (this.project.arrangement.lanes, null, true);
            this.arrangement = flattener.getContents ();
        }
        double end = 0;
        for (final TrackContent content: this.arrangement.values ())
            end = Math.max (end, content.getEnd ());
        if (end <= 0)
            return List.of ();

        end = Math.ceil (end / BEATS_PER_BAR - TrackContent.TOLERANCE) * BEATS_PER_BAR;
        return List.of (createSong (splitSections (this.getMarkers (end), maximumLength), this.arrangement), createSong (splitSections (List.of (new Section (null, 0, end)), maximumLength), this.arrangement));
    }


    /**
     * Use the scenes of the project as sections.
     *
     * @param maximumLength The maximum length of a section in beats
     * @return The song, null if the scenes do not contain any notes or audio
     */
    public Song splitScenes (final double maximumLength)
    {
        if (this.project.scenes == null)
            return null;

        final TempoMap startTempo = this.tempoMap.getStartTempo ();
        final List<Section> sections = new ArrayList<> ();
        final Map<Track, List<TrackContent>> contents = new IdentityHashMap<> ();
        final boolean isBeats = TimeUtils.getArrangementTimeUnit (this.project.arrangement);
        for (final Scene scene: this.project.scenes)
        {
            final List<ClipSlot> clipSlots = new ArrayList<> ();
            if (scene.content != null)
                collectClipSlots (scene.content, null, clipSlots);
            if (clipSlots.isEmpty ())
                continue;

            final boolean sceneIsBeats = TimeUtils.updateIsBeats (scene.content, isBeats);
            TimeUtils.setMissingDurations (clipSlots, sceneIsBeats, startTempo);
            final double duration = TimeUtils.getMaxDuration (clipSlots);
            if (duration <= 0)
            {
                this.notifier.logError ("IDS_NOTIFY_SCENE_WITHOUT_LENGTH", String.valueOf (scene.name));
                continue;
            }

            final ClipFlattener flattener = new ClipFlattener (this.notifier, startTempo, this.messages);
            for (final ClipSlot clipSlot: clipSlots)
            {
                final Clip clip = clipSlot.clip;
                final Double originalDuration = clip.duration;
                // Shorter loops are repeated
                if (clip.loopEnd != null)
                    clip.duration = Double.valueOf (duration);
                flattener.addClip (clip, clipSlot.track, TimeUtils.updateIsBeats (clipSlot, sceneIsBeats), 0);
                clip.duration = originalDuration;
            }

            final double beats = startTempo.convertLength (0, duration, sceneIsBeats, true);
            double length = Math.max (1, Math.ceil (beats / BEATS_PER_BAR - TrackContent.TOLERANCE)) * BEATS_PER_BAR;
            if (length > maximumLength)
            {
                this.notifier.logError ("IDS_BENTO_SCENE_TOO_LONG", String.valueOf (scene.name), Integer.toString ((int) (maximumLength / BEATS_PER_BAR)));
                length = maximumLength;
            }
            for (final Map.Entry<Track, TrackContent> entry: flattener.getContents ().entrySet ())
            {
                final List<TrackContent> slices = contents.computeIfAbsent (entry.getKey (), _ -> new ArrayList<> ());
                while (slices.size () < sections.size ())
                    slices.add (new TrackContent ());
                slices.add (entry.getValue ().slice (0, length));
            }
            sections.add (new Section (scene.name, 0, length));
        }
        for (final List<TrackContent> slices: contents.values ())
            while (slices.size () < sections.size ())
                slices.add (new TrackContent ());
        final boolean hasContent = contents.values ().stream ().flatMap (List::stream).anyMatch (content -> !content.isEmpty ());
        return hasContent ? new Song (sections, contents) : null;
    }


    /**
     * Find the shortest length after which the content of all tracks is repeated.
     *
     * @param contents The content of all tracks in the section
     * @param maximumCount The maximum number of repetitions
     * @param length The length of the section in beats
     * @return The length of the repeated part in beats or the full length if nothing is repeated
     */
    public static double findRepeatedLength (final List<TrackContent> contents, final int maximumCount, final double length)
    {
        for (double period = BEATS_PER_BAR; period <= length / 2 + TrackContent.TOLERANCE; period += BEATS_PER_BAR)
        {
            final double count = length / period;
            if (count != Math.rint (count) || count > maximumCount)
                continue;
            boolean isRepeated = true;
            for (final TrackContent content: contents)
                isRepeated &= content.isRepeated (period, length);
            if (isRepeated)
                return period;
        }
        return length;
    }


    private static TempoMap createTempoMap (final Project project, final INotifier notifier)
    {
        double tempo = 120;
        if (project.transport != null)
        {
            if (project.transport.tempo != null && project.transport.tempo.value != null)
                tempo = project.transport.tempo.value.doubleValue ();
            final TimeSignatureParameter signature = project.transport.timeSignature;
            if (signature != null && signature.numerator != null && signature.denominator != null && (signature.numerator.intValue () != 4 || signature.denominator.intValue () != 4))
                notifier.logError ("IDS_BENTO_TIME_SIGNATURE_NOT_CONVERTED", signature.numerator + "/" + signature.denominator);
        }

        final Points tempoAutomation = project.arrangement == null ? null : project.arrangement.tempoAutomation;
        final TempoMap tempoMap = TempoMap.create (tempoAutomation, tempoAutomation == null || TimeUtils.updateIsBeats (tempoAutomation, TimeUtils.getArrangementTimeUnit (project.arrangement)), tempo);
        if (tempoMap.getTempoChanges ().size () > 1)
            notifier.logError ("IDS_BENTO_TEMPO_CHANGES_NOT_CONVERTED");
        return tempoMap;
    }


    private static Song createSong (final List<Section> sections, final Map<Track, TrackContent> trackContents)
    {
        final Map<Track, List<TrackContent>> contents = new IdentityHashMap<> ();
        for (final Map.Entry<Track, TrackContent> entry: trackContents.entrySet ())
        {
            final List<TrackContent> slices = new ArrayList<> ();
            for (final Section section: sections)
                slices.add (entry.getValue ().slice (section.start, section.start + section.length));
            contents.put (entry.getKey (), slices);
        }
        return new Song (sections, contents);
    }


    /**
     * Get all markers which are at the start of a bar, since the scenes only change there.
     *
     * @param end The end of the arrangement
     * @return The sections from one marker to the next one, there is always at least one
     */
    private List<Section> getMarkers (final double end)
    {
        final List<Section> result = new ArrayList<> ();
        final List<Section> markers = new ArrayList<> ();
        markers.add (new Section (null, 0, 0));
        if (this.project.arrangement.markers != null)
        {
            final boolean isBeats = TimeUtils.updateIsBeats (this.project.arrangement.markers, TimeUtils.getArrangementTimeUnit (this.project.arrangement));
            for (final Marker marker: this.project.arrangement.markers.markers)
            {
                final double position = isBeats ? marker.time : TempoConverter.secondsToBeats (marker.time, this.tempoMap.getTempoChanges ());
                final double barPosition = Math.round (position / BEATS_PER_BAR) * (double) BEATS_PER_BAR;
                if (Math.abs (barPosition - position) > 0.01 || barPosition >= end)
                    continue;
                if (barPosition == 0)
                    markers.set (0, new Section (marker.name, 0, 0));
                else
                    markers.add (new Section (marker.name, barPosition, 0));
            }
        }
        markers.sort (Comparator.comparingDouble (Section::start));
        for (int i = 0; i < markers.size (); i++)
        {
            final double start = markers.get (i).start;
            final double length = (i + 1 < markers.size () ? markers.get (i + 1).start : end) - start;
            if (length > 0)
                result.add (new Section (markers.get (i).name, start, length));
        }
        return result;
    }


    /**
     * Split the sections if they are longer than a sequence can be.
     *
     * @param sections The sections to split
     * @param maximumLength The maximum length of a section in beats
     * @return The sections
     */
    private static List<Section> splitSections (final List<Section> sections, final double maximumLength)
    {
        final List<Section> result = new ArrayList<> ();
        for (final Section section: sections)
            for (double offset = 0; offset < section.length; offset += maximumLength)
                result.add (new Section (section.name, section.start + offset, Math.min (maximumLength, section.length - offset)));
        return result;
    }


    private static void collectClipSlots (final Timeline timeline, final Track ownerTrack, final List<ClipSlot> clipSlots)
    {
        final Track track = timeline.track == null ? ownerTrack : timeline.track;
        if (timeline instanceof final Lanes lanes)
            for (final Timeline lane: lanes.lanes)
                collectClipSlots (lane, track, clipSlots);
        else if (timeline instanceof final ClipSlot clipSlot && clipSlot.clip != null && track != null)
        {
            clipSlot.track = track;
            clipSlots.add (clipSlot);
        }
    }
}
