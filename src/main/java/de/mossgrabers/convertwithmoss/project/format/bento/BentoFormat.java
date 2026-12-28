// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bento;

import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoInstrumentReader;


/**
 * Types, limits and units of a 1010music Bento project.
 *
 * @author Jürgen Moßgraber
 */
final class BentoFormat
{
    /** The name of all project files. */
    static final String    PROJECT_FILE        = "project.xml";
    /** The folder on the memory card which contains the projects. */
    static final String    PROJECTS_FOLDER     = "Projects";

    /** The track with the scenes and global settings. */
    static final String    TRACK_MASTER        = "mastrack";
    /** A track with 16 pads which play a sample. */
    static final String    TRACK_ONE_SHOT      = BentoInstrumentReader.TRACK_ONE_SHOT;
    /** A track with a multi-sample. */
    static final String    TRACK_MULTI_SAMPLE  = BentoInstrumentReader.TRACK_MULTI_SAMPLE;
    /** A track with 16 loops. */
    static final String    TRACK_LOOP          = "looptrack";
    /** A track with 1 sample and several slices. */
    static final String    TRACK_SLICER        = "slicertrack";

    /** The settings of a pad or multi-sample. */
    static final String    CELL_INSTRUMENT     = BentoInstrumentReader.CELL_INSTRUMENT;
    /** The loops which are started together, since firmware 1.5. */
    static final String    CELL_LOOP_GROUP     = "loopgroup";
    /** The settings of a loop. */
    static final String    CELL_LOOP           = "loopinst";
    /** A sample. */
    static final String    CELL_SAMPLE         = BentoInstrumentReader.CELL_SAMPLE;
    /** A sequence. */
    static final String    CELL_SEQUENCE       = "noteseq";
    /** A scene. */
    static final String    CELL_SCENE          = "scene";
    /** The sequence or loop of 1 track in a scene. */
    static final String    CELL_SCENE_ENTRY    = "sceneEntry";

    /** The maximum number of tracks. */
    static final int       MAXIMUM_TRACKS      = 8;
    /** The version of the project files of firmware 1.6. */
    static final int       VERSION             = 3;
    /** The maximum number of scenes. */
    static final int       MAXIMUM_SCENES      = 16;
    /** The maximum number of sequences or loop groups of a track. */
    static final int       MAXIMUM_SLOTS       = 8;
    /** The maximum number of repetitions of a scene. */
    static final int       MAXIMUM_PLAY_COUNT  = 32;
    /** The maximum number of steps of a sequence. */
    static final int       MAXIMUM_STEPS       = 256;
    /** The maximum number of notes of a sequence. */
    static final int       MAXIMUM_EVENTS      = 512;
    /** The minimum tempo. */
    static final int       MINIMUM_TEMPO       = 40;
    /** The maximum tempo. */
    static final int       MAXIMUM_TEMPO       = 250;
    /** The minimum volume of a track in dB. */
    static final double    MINIMUM_GAIN        = -96;
    /** The maximum volume of a track in dB. */
    static final double    MAXIMUM_GAIN        = 12;

    /** The number of ticks of a beat for the length of a loop. */
    static final int       LOOP_TICKS_PER_BEAT = 960;
    /** The MIDI note of the lower left pad. */
    static final int       FIRST_PAD_NOTE      = BentoInstrumentReader.FIRST_PAD_NOTE;
    /** The number of pads. */
    static final int       NUMBER_OF_PADS      = BentoInstrumentReader.NUMBER_OF_PADS;
    /** The MIDI channel which is used for the notes of pads (channel 10). */
    static final int       DRUM_CHANNEL        = 9;

    /** The number of ticks of a step with a length of 1/16. */
    static final int       TICKS_PER_STEP      = 960;
    /** The number of ticks of a quarter note. */
    static final int       TICKS_PER_BEAT      = 3840;
    /** The index of the step length 1/16. */
    static final int       STEP_LENGTH_16TH    = 10;
    /**
     * The step lengths in quarter notes: 8, 4, 2, 1 bars, 1/2, 1/2T, 1/4, 1/4T, 1/8, 1/8T, 1/16,
     * 1/16T, 1/32, 1/32T, 1/64.
     */
    static final double [] STEP_LENGTHS        =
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


    /**
     * Private constructor for utility class.
     */
    private BentoFormat ()
    {
        // Intentionally empty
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
}
