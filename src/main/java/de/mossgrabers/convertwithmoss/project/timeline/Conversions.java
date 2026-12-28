// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.timeline;

/**
 * Utility functions for converting values.
 *
 * @author Jürgen Moßgraber
 */
public class Conversions
{
    private static final int    PITCH_BEND_CENTER    = 8192;
    /** The volume at the top of a fader in Reaper: 12dB. */
    private static final double MAXIMUM_FADER_VOLUME = Math.pow (10, 12.0 / 20.0);


    /**
     * Private constructor since this is a utility class.
     */
    private Conversions ()
    {
        // Intentionally empty
    }


    /**
     * Converts a dB value to linear value.
     *
     * @param valueDb The dB value to convert
     * @param maxLevelDB The maximum possible dB value
     * @return The linear value
     */
    public static double dBToValue (final double valueDb, final double maxLevelDB)
    {
        final double dbValue = 20 * Math.log10 (valueDb) + maxLevelDB;
        return dbToLinear (dbValue);
    }


    /**
     * Converts a value in decibel to a linear value.
     *
     * @param dbValue The value in dB, 0 is unity gain
     * @return The linear value, 1 is unity gain
     */
    public static double dbToLinear (final double dbValue)
    {
        if (dbValue <= -150)
            return 0.0000000298023223876953125;
        return Math.exp (dbValue / 8.6858896380650365530225783783321);
    }


    /**
     * Converts a linear value to a dB value.
     *
     * @param linearValue The linear value to convert
     * @param maxLevelDB The maximum possible dB value
     * @return The dB value
     */
    public static double valueToDb (final double linearValue, final double maxLevelDB)
    {
        final double dBValue = linearToDb (linearValue);
        return Math.pow (10, (dBValue - maxLevelDB) / 20.0);
    }


    private static double linearToDb (final double linearValue)
    {
        if (linearValue < 0.0000000298023223876953125)
            return -150;
        return Math.max (-150.0, Math.log (linearValue) * 8.6858896380650365530225783783321);
    }


    /**
     * Converts a volume to the position of a fader in Reaper, which is also used for the vertical
     * position in volume envelopes. The formula was derived from values which were measured with
     * Reaper.
     *
     * @param volume The linear volume, 1 = 0dB
     * @return The position of the fader in the range of [0..1], 1 = 12dB
     */
    public static double volumeToFader (final double volume)
    {
        return Math.cbrt ((Math.sqrt (1.0 + 8.0 * Math.max (0, volume) / MAXIMUM_FADER_VOLUME) - 1.0) / 2.0);
    }


    /**
     * Converts the position of a fader in Reaper to a volume.
     *
     * @param position The position of the fader in the range of [0..1], 1 = 12dB
     * @return The linear volume, 1 = 0dB
     */
    public static double faderToVolume (final double position)
    {
        final double cube = position * position * position;
        return MAXIMUM_FADER_VOLUME / 2.0 * (cube + cube * cube);
    }


    /**
     * Get a value on the line between 2 values.
     *
     * @param start The value at the start
     * @param end The value at the end
     * @param position The position between the 2 values in the range of [0..1]
     * @param isVolume True if the values are volumes, the line follows the scaling of the fader
     * @return The value
     */
    public static double interpolate (final double start, final double end, final double position, final boolean isVolume)
    {
        if (!isVolume)
            return start + position * (end - start);
        final double startFader = volumeToFader (start);
        return faderToVolume (startFader + position * (volumeToFader (end) - startFader));
    }


    /**
     * Converts a value of a Reaper panorama envelope to a normalized value. Note that the envelope
     * is inverted compared to the panorama of the track!
     *
     * @param envelopeValue The value in the range of [-1..1], 1 is left
     * @return The value in the range of [0..1], 0 is left
     */
    public static double panEnvelopeToNormalized (final double envelopeValue)
    {
        return (1.0 - envelopeValue) / 2.0;
    }


    /**
     * Converts a normalized value to a value of a Reaper panorama envelope. Note that the envelope
     * is inverted compared to the panorama of the track!
     *
     * @param normalizedValue The value in the range of [0..1], 0 is left
     * @return The value in the range of [-1..1], 1 is left
     */
    public static double normalizedToPanEnvelope (final double normalizedValue)
    {
        return 1.0 - normalizedValue * 2.0;
    }


    /**
     * Converts a linear panorama value to a normalized value.
     *
     * @param linearValue The value in the range of [-1..1], -1 is left
     * @return The value in the range of [0..1], 0 is left
     */
    public static double linearPanToNormalized (final double linearValue)
    {
        return (Math.clamp (linearValue, -1.0, 1.0) + 1.0) / 2.0;
    }


    /**
     * Convert a MIDI pitch bend value to a normalized value. There is one more value below the
     * center than above. Therefore, both halves are converted separately to get exactly 0.5 for the
     * center.
     *
     * @param pitchBend The pitch bend in the range of [0..16383], the center is 8192
     * @return The value in the range of [0..1], the center is 0.5
     */
    public static double pitchBendToNormalized (final int pitchBend)
    {
        final int offset = pitchBend - PITCH_BEND_CENTER;
        return 0.5 + offset / (2.0 * (offset > 0 ? PITCH_BEND_CENTER - 1 : PITCH_BEND_CENTER));
    }


    /**
     * Convert a normalized value to a MIDI pitch bend value.
     *
     * @param normalizedValue The value in the range of [0..1], the center is 0.5
     * @return The not rounded pitch bend in the range of [0..16383], the center is 8192
     */
    public static double normalizedToPitchBend (final double normalizedValue)
    {
        final double offset = normalizedValue - 0.5;
        return PITCH_BEND_CENTER + offset * 2.0 * (offset > 0 ? PITCH_BEND_CENTER - 1 : PITCH_BEND_CENTER);
    }
}
