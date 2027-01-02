// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

/**
 * Calculates the curves between 2 points of a Reaper envelope. The formulas were derived from
 * values which were measured with Reaper 7.86.
 *
 * @author Jürgen Moßgraber
 */
final class EnvelopeShape
{
    /** The value is linearly interpolated. */
    public static final int  LINEAR         = 0;
    /** The value is constant till the next point. */
    public static final int  SQUARE         = 1;

    private static final int SLOW_START_END = 2;
    private static final int FAST_START     = 3;
    private static final int FAST_END       = 4;
    private static final int BEZIER         = 5;


    /**
     * Private due to helper class.
     */
    private EnvelopeShape ()
    {
        // Intentionally empty
    }


    /**
     * Check if a shape is a curve.
     *
     * @param shape The shape
     * @return True if it is neither linear nor square
     */
    public static boolean isCurve (final int shape)
    {
        return shape >= SLOW_START_END && shape <= BEZIER;
    }


    /**
     * Calculate a position on a curve, which starts at (0, 0) and ends at (1, 1).
     *
     * @param shape The shape of the curve
     * @param tension The tension of a Bezier curve in the range of [-1..1], ignored for all others
     * @param progress The progress on the curve in the range of [0..1]
     * @return The relative time and the relative value
     */
    public static double [] calculate (final int shape, final double tension, final double progress)
    {
        final double remaining = 1 - progress;
        return switch (shape)
        {
            case SLOW_START_END -> new double []
                {
                    progress,
                    progress * progress * (3 - 2 * progress)
                };
            case FAST_START -> new double []
                {
                    progress,
                    1 - remaining * remaining * remaining
                };
            case FAST_END -> new double []
                {
                    progress,
                    progress * progress * progress
                };
            case BEZIER -> calculateBezier (Math.clamp (tension, -1, 1), progress);
            default -> new double []
                {
                    progress,
                    progress
                };
        };
    }


    private static double [] calculateBezier (final double tension, final double progress)
    {
        // The tension moves the 2 control points from their center position to (1, 0) or (0, 1)
        final double time1;
        final double value1;
        final double time2;
        final double value2;
        if (tension >= 0)
        {
            time1 = 0.25 + 0.75 * tension;
            value1 = 0.125 * (1 - tension);
            time2 = 0.75 + 0.25 * tension;
            value2 = 0.875 * (1 - tension);
        }
        else
        {
            time1 = 0.25 * (1 + tension);
            value1 = 0.125 - 0.875 * tension;
            time2 = 0.75 * (1 + tension);
            value2 = 0.875 - 0.125 * tension;
        }

        final double remaining = 1 - progress;
        final double factor1 = 3 * remaining * remaining * progress;
        final double factor2 = 3 * remaining * progress * progress;
        final double end = progress * progress * progress;
        return new double []
        {
            factor1 * time1 + factor2 * time2 + end,
            factor1 * value1 + factor2 * value2 + end
        };
    }
}
