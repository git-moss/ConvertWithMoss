// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.bitwig.dawproject.Track;

import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoInstrumentReader;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent.NoteEvent;


/**
 * A track of a song which is split into sections. Contains either notes or audio.
 *
 * @author Jürgen Moßgraber
 */
public class SongTrack
{
    /** The MIDI channel which is used for the notes of pads (channel 10). */
    public static final int         DRUM_CHANNEL = 9;

    /** The track of the project. */
    public MixerTrack               mixerTrack;
    /** True if the track contains audio, otherwise notes. */
    public boolean                  isAudio;
    /** The multi-sample or drum kit, null if there is none. */
    public ProjectInstrument        instrument;
    /** The content of each section, empty if the track is silent. */
    public final List<TrackContent> sections     = new ArrayList<> ();


    /**
     * Create the tracks. Tracks which contain notes and audio are split. The order of the project
     * is kept. Tracks which only have an instrument are added as well.
     *
     * @param <T> The type of the tracks
     * @param factory Creates a new track
     * @param dawProject The project
     * @param addHardware True to add the tracks which only have an external instrument as well
     * @param numberOfSections The number of sections
     * @param mixerTracks All tracks of the project
     * @param contents The content of the tracks for each section
     * @return The tracks
     */
    public static <T extends SongTrack> List<T> create (final Supplier<T> factory, final DawProjectContainer dawProject, final boolean addHardware, final int numberOfSections, final List<MixerTrack> mixerTracks, final Map<Track, List<TrackContent>> contents)
    {
        final List<T> tracks = new ArrayList<> ();
        for (final MixerTrack mixerTrack: mixerTracks)
        {
            final ProjectInstrument instrument = dawProject.getInstrument (mixerTrack.track ()).orElse (null);
            final boolean hasHardware = addHardware && dawProject.getHardwareInstrument (mixerTrack.track ()).isPresent ();
            List<TrackContent> sections = contents.get (mixerTrack.track ());
            if (sections == null)
            {
                if (instrument == null && !hasHardware)
                    continue;
                sections = Collections.nCopies (numberOfSections, new TrackContent ());
            }
            for (final boolean isAudio: new boolean []
            {
                false,
                true
            })
            {
                final T track = factory.get ();
                track.mixerTrack = mixerTrack;
                track.isAudio = isAudio;
                track.instrument = isAudio ? null : instrument;
                for (final TrackContent section: sections)
                {
                    final TrackContent content = new TrackContent ();
                    if (isAudio)
                        content.audioParts.addAll (section.audioParts);
                    else
                        content.notes.addAll (section.notes);
                    track.sections.add (content);
                }
                if (track.instrument != null || hasHardware && !isAudio || track.hasContent ())
                    tracks.add (track);
            }
        }

        return tracks;
    }


    /**
     * Check if the notes of the track play the pads of a drum kit.
     *
     * @return True if the instrument is a drum kit or, if there is no instrument, if all notes are
     *         on the MIDI channel 10 and in the range of the 16 pads
     */
    public boolean isDrumTrack ()
    {
        if (this.isAudio)
            return false;
        if (this.instrument != null)
            return this.instrument.isDrumKit ();
        for (final TrackContent content: this.sections)
            for (final NoteEvent note: content.notes)
                if (note.channel () != DRUM_CHANNEL || note.key () < BentoInstrumentReader.FIRST_PAD_NOTE || note.key () >= BentoInstrumentReader.FIRST_PAD_NOTE + BentoInstrumentReader.NUMBER_OF_PADS)
                    return false;
        return true;
    }


    /**
     * Check if there are notes or audio in one of the sections.
     *
     * @return True if there is content
     */
    public boolean hasContent ()
    {
        return this.sections.stream ().anyMatch (content -> !content.isEmpty ());
    }
}
