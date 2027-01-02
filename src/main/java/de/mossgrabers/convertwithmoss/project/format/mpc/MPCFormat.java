// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.mpc;

/**
 * Names, limits and units of a MPC 3 project.
 *
 * @author Jürgen Moßgraber
 */
final class MPCFormat
{
    /** The ending of a project file. */
    static final String PROJECT_ENDING         = ".xpj";

    /** The number of pulses of a quarter note. */
    static final int    PULSES_PER_BEAT        = 960;
    /** The number of locators of a sequence. */
    static final int    NUMBER_OF_LOCATORS     = 6;
    /** The number of rows of the clip matrix of a new project. */
    static final int    NUMBER_OF_CLIP_ROWS    = 8;
    /** The maximum number of bars of a sequence. */
    static final int    MAXIMUM_BARS           = 999;
    /** The minimum tempo. */
    static final double MINIMUM_TEMPO          = 30;
    /** The maximum tempo. */
    static final double MAXIMUM_TEMPO          = 300;
    /** The maximum volume of a track in dB. */
    static final double MAXIMUM_GAIN           = 6;

    /** The program type of a drum program. */
    static final int    PROGRAM_DRUM           = 0;
    /** The program type of a key-group program. */
    static final int    PROGRAM_KEYGROUP       = 1;
    /** The program type of a plug-in. */
    static final int    PROGRAM_PLUGIN         = 3;
    /** The program type of an audio track. */
    static final int    PROGRAM_AUDIO          = 6;
    /** The program type of a sub-mix. */
    static final int    PROGRAM_SUBMIX         = 8;

    /** An automation event of the track. */
    static final int    EVENT_TRACK_AUTOMATION = 1;
    /** A note event. */
    static final int    EVENT_NOTE             = 3;
    /** An event with a part of an audio file. */
    static final int    EVENT_AUDIO            = 4;

    /** The automation parameters up to this one are the MIDI continuous controllers. */
    static final int    PARAMETER_MAX_CC       = 127;
    /** The automation parameter of the pitch bend. */
    static final int    PARAMETER_PITCH_BEND   = 128;
    /** The automation parameter of the channel pressure. */
    static final int    PARAMETER_PRESSURE     = 129;

    /** The output of a track is a sub-mix. */
    static final int    ROUTE_SUBMIX           = 1;

    /**
     * The volume of an audio event which does not change the level (assumed): all known events have
     * this value, which is 0dB if 1 is the maximum of +6dB as in the mixer.
     */
    static final double AUDIO_VOLUME_0_DB      = 0.5011872053146362;
    /** The MIDI channel which is used for the notes of drum kits (channel 10). */
    static final int    DRUM_CHANNEL           = 9;


    /**
     * Private constructor for utility class.
     */
    private MPCFormat ()
    {
        // Intentionally empty
    }
}
