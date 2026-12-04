// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.battery;

/**
 * Constants and conversions of the Battery 1 kit format (*.kit). The format is not documented, the
 * meaning of the flags was derived from the factory kits.
 *
 * @author Jürgen Moßgraber
 */
public class BatteryKitConstants
{
    /** The number of cells of a Battery 1 kit (6 rows with 9 cells). */
    public static final int    MAX_CELLS              = 54;
    /** The number of cells of a Battery 4 kit (8 rows with 16 cells). */
    public static final int    MAX_CELLS_BATTERY4     = 128;
    /** The number of entries of the modulation matrix of a cell. */
    public static final int    NUM_MODULATION_ENTRIES = 8;
    /** The version which is written to the kit. */
    public static final String KIT_VERSION            = "3.3";

    /**
     * The flag which marks that the key range of a cell tracks the pitch (the samples are pitched
     * across the key range relative to the root key).
     */
    public static final int    STATUS_KEY_TRACKING    = 0x0008;
    /** The flag which marks that the volume envelope is a one-shot (AHD) envelope. */
    public static final int    STATUS_ENVELOPE_AHD    = 0x0020;
    /** The flag which marks that the volume envelope is active. */
    public static final int    STATUS_ENVELOPE_ON     = 0x0080;
    /** The flag which is set in all cells of kits stored by later versions of Battery 1. */
    public static final int    STATUS_DEFAULT         = 0x0200;
    /** The flag which marks that the loop is active. */
    public static final int    STATUS_LOOP_ON         = 0x0400;

    /** The modulation source velocity. */
    public static final int    MOD_SOURCE_VELOCITY    = 1;
    /** The modulation destination volume. */
    public static final int    MOD_DESTINATION_VOLUME = 1;

    /** The default value of the MIDI channel (omni). */
    public static final int    DEFAULT_MIDI_CHANNEL   = 16;
    /** The default attack of the volume envelope. */
    public static final int    DEFAULT_VOL_ATTACK     = 10;
    /** The default hold of the volume envelope. */
    public static final int    DEFAULT_VOL_HOLD       = 50;
    /** The default decay of the volume envelope. */
    public static final int    DEFAULT_VOL_DECAY      = 40;
    /** The default sustain of the volume envelope. */
    public static final int    DEFAULT_VOL_SUSTAIN    = 80;
    /** The default release of the volume envelope. */
    public static final int    DEFAULT_VOL_RELEASE    = 40;
    /** The default decays of the pitch envelope. */
    public static final int    DEFAULT_PITCH_DECAY    = 50;
    /** The default number of loop repetitions (endless). */
    public static final int    DEFAULT_LOOP_COUNT     = 127;
    /** The default amount of the modulation matrix. */
    public static final int    DEFAULT_MASTER_AMOUNT  = 100;
    /** The default amount of the wave shaper. */
    public static final double DEFAULT_WAVESHAPER     = 4.0;


    /**
     * Private since this is a constants class.
     */
    private BatteryKitConstants ()
    {
        // Intentionally empty
    }


    /**
     * Converts the pitch of a cell, which is the factor of the playback speed (1.0 plays the
     * sample at its original pitch), to semi-tones.
     *
     * @param pitch The pitch factor
     * @return The tuning in semi-tones
     */
    public static double pitchToSemitones (final double pitch)
    {
        return pitch <= 0 ? 0 : 12.0 * Math.log (pitch) / Math.log (2.0);
    }


    /**
     * Converts a tuning in semi-tones to the pitch factor of a cell. Battery 1 tunes a cell by up
     * to 2 octaves up and down.
     *
     * @param semitones The tuning in semi-tones
     * @return The pitch factor
     */
    public static double semitonesToPitch (final double semitones)
    {
        return Math.pow (2.0, Math.clamp (semitones, -24.0, 24.0) / 12.0);
    }


    /**
     * Converts a linear volume factor (1.0 is 0dB) to decibels.
     *
     * @param volume The volume factor
     * @return The volume in dB
     */
    public static double volumeToDb (final double volume)
    {
        return volume <= 0 ? -150.0 : Math.max (-150.0, 20.0 * Math.log10 (volume));
    }


    /**
     * Converts a volume in decibels to the linear volume factor (1.0 is 0dB).
     *
     * @param dB The volume in dB
     * @return The volume factor
     */
    public static double dbToVolume (final double dB)
    {
        return dB <= -150.0 ? 0 : Math.pow (10.0, dB / 20.0);
    }
}
