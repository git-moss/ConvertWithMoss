// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bento;

import java.util.List;

import org.w3c.dom.Element;

import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;

import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoInstrumentReader;
import de.mossgrabers.convertwithmoss.project.core.SongTrack;
import de.mossgrabers.tools.XMLUtils;


/**
 * Types, limits and units of a 1010music Bento project.
 *
 * @author Jürgen Moßgraber
 */
public final class BentoFormat
{
    /** The name of all project files. */
    static final String               PROJECT_FILE        = "project.xml";
    /** The folder on the memory card which contains the projects. */
    static final String               PROJECTS_FOLDER     = "Projects";

    /** The track with the scenes and global settings. */
    static final String               TRACK_MASTER        = "mastrack";
    /** A track with 16 pads which play a sample. */
    static final String               TRACK_ONE_SHOT      = BentoInstrumentReader.TRACK_ONE_SHOT;
    /** A track with a multi-sample. */
    static final String               TRACK_MULTI_SAMPLE  = BentoInstrumentReader.TRACK_MULTI_SAMPLE;
    /** A track with 16 loops. */
    static final String               TRACK_LOOP          = "looptrack";
    /** A track with 1 sample and several slices. */
    static final String               TRACK_SLICER        = "slicertrack";

    /** A track which plays an external instrument. */
    static final String               TRACK_EXTERNAL      = "extrack";

    /** The settings of a pad or multi-sample. */
    static final String               CELL_INSTRUMENT     = BentoInstrumentReader.CELL_INSTRUMENT;
    /** The loops which are started together, since firmware 1.5. */
    static final String               CELL_LOOP_GROUP     = "loopgroup";
    /** The settings of a loop. */
    static final String               CELL_LOOP           = "loopinst";
    /** A sample. */
    static final String               CELL_SAMPLE         = BentoInstrumentReader.CELL_SAMPLE;
    /** A sequence. */
    static final String               CELL_SEQUENCE       = "noteseq";
    /** A scene. */
    static final String               CELL_SCENE          = "scene";
    /** The sequence or loop of 1 track in a scene. */
    static final String               CELL_SCENE_ENTRY    = "sceneEntry";

    /** The maximum number of tracks. */
    static final int                  MAXIMUM_TRACKS      = 8;
    /** The version of the project files of firmware 1.6. */
    static final int                  VERSION             = 3;
    /** The maximum number of scenes. */
    static final int                  MAXIMUM_SCENES      = 16;
    /** The maximum number of sequences or loop groups of a track. */
    static final int                  MAXIMUM_SLOTS       = 8;
    /** The maximum number of repetitions of a scene. */
    static final int                  MAXIMUM_PLAY_COUNT  = 32;
    /** The maximum number of steps of a sequence. */
    static final int                  MAXIMUM_STEPS       = 256;
    /** The maximum number of notes of a sequence. */
    static final int                  MAXIMUM_EVENTS      = 512;
    /** The minimum tempo. */
    public static final int           MINIMUM_TEMPO       = 40;
    /** The maximum tempo. */
    public static final int           MAXIMUM_TEMPO       = 250;
    /** The minimum volume of a track in dB. */
    public static final double        MINIMUM_GAIN        = -96;
    /** The maximum volume of a track in dB. */
    public static final double        MAXIMUM_GAIN        = 12;

    /** The number of ticks of a beat for the length of a loop. */
    static final int                  LOOP_TICKS_PER_BEAT = 960;
    /** The MIDI note of the lower left pad. */
    public static final int           FIRST_PAD_NOTE      = BentoInstrumentReader.FIRST_PAD_NOTE;
    /** The number of pads. */
    static final int                  NUMBER_OF_PADS      = BentoInstrumentReader.NUMBER_OF_PADS;
    /** The MIDI channel which is used for the notes of pads (channel 10). */
    public static final int           DRUM_CHANNEL        = SongTrack.DRUM_CHANNEL;

    /** The number of ticks of a step with a length of 1/16. */
    public static final int           TICKS_PER_STEP      = 960;
    /** The number of ticks of a quarter note if the step mode of a sequence is off. */
    public static final int           FREE_TICKS_PER_BEAT = 960;
    /** The number of ticks of a quarter note. */
    static final int                  TICKS_PER_BEAT      = 3840;
    /** The index of the step length 1/16. */
    public static final int           STEP_LENGTH_16TH    = 10;
    /**
     * The step lengths in quarter notes: 8, 4, 2, 1 bars, 1/2, 1/2T, 1/4, 1/4T, 1/8, 1/8T, 1/16,
     * 1/16T, 1/32, 1/32T, 1/64.
     */
    static final double []            STEP_LENGTHS        =
    {
        32,
        16,
        8,
        4,
        2,
        4 / 3.0,
        1,
        2 / 3.0,
        1 / 2.0,
        1 / 3.0,
        1 / 4.0,
        1 / 6.0,
        1 / 8.0,
        1 / 12.0,
        1 / 16.0
    };

    /** The name of the MIDI output channel if no notes are sent. */
    static final String               NO_MIDI_OUTPUT      = "None";
    /** The names of the audio inputs on the device. */
    private static final List<String> AUDIO_INPUTS        = List.of ("In 1", "In 2", "In 3", "Computer", "USBH", "In 1L", "In 2L", "In 3L", "Computer L", "USBH L");
    /** The names of the MIDI output ports on the device. */
    private static final List<String> MIDI_OUTPUTS        = List.of ("All", "TRS 1", "TRS 2", "USB");
    /** The number of analog stereo inputs. */
    private static final int          ANALOG_INPUTS       = 3;

    /** The maximum deviation from full bars to use the exact length of a loop. */
    private static final double       BAR_TOLERANCE       = 0.02;


    /**
     * Private constructor for utility class.
     */
    private BentoFormat ()
    {
        // Intentionally empty
    }


    /**
     * Get the name of an audio input.
     *
     * @param index The index of the input
     * @return The name as it is shown on the device
     */
    static String getAudioInput (final int index)
    {
        return index >= 0 && index < AUDIO_INPUTS.size () ? AUDIO_INPUTS.get (index) : Integer.toString (index);
    }


    /**
     * Get the name of a MIDI output port.
     *
     * @param index The index of the port
     * @return The name as it is shown on the device
     */
    static String getMidiOutput (final int index)
    {
        return index >= 0 && index < MIDI_OUTPUTS.size () ? MIDI_OUTPUTS.get (index) : Integer.toString (index);
    }


    /**
     * Find an audio input. An input cannot be switched off, therefore the analog ones are used in
     * turn if the name is not known. Otherwise, several tracks would play the same signal.
     *
     * @param name The name of the input
     * @param trackIndex The index of the external track
     * @return The index of the input
     */
    static int findAudioInput (final String name, final int trackIndex)
    {
        final int index = AUDIO_INPUTS.indexOf (name);
        return index < 0 ? trackIndex % ANALOG_INPUTS : index;
    }


    /**
     * Find a MIDI output port.
     *
     * @param name The name of the port
     * @return The index of the port, the one for all ports if the name is not known
     */
    static int findMidiOutput (final String name)
    {
        return Math.max (0, MIDI_OUTPUTS.indexOf (name));
    }


    /**
     * Check if there is a step length with the given index.
     *
     * @param index The index
     * @return True if it exists
     */
    public static boolean isStepLength (final int index)
    {
        return index >= 0 && index < STEP_LENGTHS.length;
    }


    /**
     * Get the length of a step.
     *
     * @param index The index of the step length
     * @return The length in quarter notes
     */
    public static double getStepLength (final int index)
    {
        return STEP_LENGTHS[index];
    }


    /**
     * Convert the position of a pad to its MIDI note or the other way round. The positions start at
     * the upper left pad but the notes at the lower left pad.
     *
     * @param pad The position of the pad or the index of the note, both in the range of [0..15]
     * @return The index of the note or the position of the pad
     */
    static int swapPadRows (final int pad)
    {
        return BentoInstrumentReader.swapPadRows (pad);
    }


    /**
     * The beat count of a loop can be set to 'Auto' and older firmware versions do not store the
     * calculated value. If the sample has full bars in the tempo of the project use these.
     * Otherwise, use the power of 2 which is closest to the tempo of the project.
     *
     * @param playedBeats The length of the sample if it is played without stretching
     * @return The number of beats
     */
    public static double estimateBeats (final double playedBeats)
    {
        final double fullBars = Math.round (playedBeats / 4.0) * 4.0;
        if (fullBars > 0 && Math.abs (playedBeats - fullBars) < BAR_TOLERANCE)
            return fullBars;
        return Math.clamp (Math.pow (2, Math.round (Math.log (playedBeats) / Math.log (2))), 1, 512);
    }


    /**
     * Get the resolution of the notes of a sequence. If the step mode is on, the ticks are relative
     * to the steps, otherwise they do not depend on the length of a step (tested on a Bento and a
     * blackbox).
     *
     * @param params The parameters of the sequence
     * @param stepLength The length of a step in quarter notes
     * @return The number of ticks of a quarter note
     */
    public static double getTicksPerBeat (final Element params, final double stepLength)
    {
        return XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_STEP_MODE, 1) == 0 ? FREE_TICKS_PER_BEAT : TICKS_PER_STEP / stepLength;
    }


    /**
     * On a monophonic track, each note is ended by the next one. A longer note does not continue
     * after a shorter one has ended (tested on a blackbox).
     *
     * @param notes The notes sorted by their start. Only one note can start at the same time
     */
    public static void removeOverlaps (final Notes notes)
    {
        for (int i = 1; i < notes.notes.size (); i++)
        {
            final Note previousNote = notes.notes.get (i - 1);
            previousNote.duration = Double.valueOf (Math.min (previousNote.duration.doubleValue (), notes.notes.get (i).time.doubleValue () - previousNote.time.doubleValue ()));
        }
    }
}
