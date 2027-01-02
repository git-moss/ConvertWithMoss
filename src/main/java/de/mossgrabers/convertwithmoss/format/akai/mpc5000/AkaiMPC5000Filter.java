// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

/**
 * The filter of a pad or keygroup of an Akai MPC5000 program.
 *
 * @param type The type of the filter, only low-pass is known
 * @param slope The index of the slope, see getPoles
 * @param cutoff The cutoff in the range of [0..1]
 * @param resonance The resonance in the range of [0..1]
 * @param velocityToCutoff The modulation of the cutoff by the velocity ('V>Freq')
 * @param envelopeAmount The modulation of the cutoff by the envelope in the range of [-1..1]
 * @param envelope The filter envelope
 *
 * @author Jürgen Moßgraber
 */
public record AkaiMPC5000Filter (int type, int slope, double cutoff, double resonance, double velocityToCutoff, double envelopeAmount, AkaiMPC5000Envelope envelope)
{
    /** The only filter type which is known. */
    static final int TYPE_LOW_PASS = 1;

    /** The filter of an unused pad or keygroup. It has no effect since it is fully opened. */
    static final AkaiMPC5000Filter DEFAULT = new AkaiMPC5000Filter (TYPE_LOW_PASS, 0, 1, 0, 0, 0, AkaiMPC5000Envelope.DEFAULT);

    private static final int [] POLES =
    {
        1,
        2,
        4,
        6,
        8
    };


    /**
     * Get the number of poles. The values are derived: there are 5 settings and the manual mentions
     * slopes from 1 to 8 poles.
     *
     * @return The number of poles
     */
    public int getPoles ()
    {
        return POLES[this.slope >= 0 && this.slope < POLES.length ? this.slope : 0];
    }


    /**
     * Get the index of the slope which is the closest one to the given number of poles.
     *
     * @param poles The number of poles
     * @return The index, the steeper slope if 2 are equally close
     */
    public static int getSlope (final int poles)
    {
        int slope = 0;
        for (int i = 1; i < POLES.length; i++)
            if (Math.abs (POLES[i] - poles) <= Math.abs (POLES[slope] - poles))
                slope = i;
        return slope;
    }
}
