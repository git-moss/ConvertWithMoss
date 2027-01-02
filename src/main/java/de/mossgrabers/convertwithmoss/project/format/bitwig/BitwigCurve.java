// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;


/**
 * Converts the curved parts of an automation to lines. Bitwig plays a curve as 10 lines of the same
 * length. Their values were measured with an exported recording, the formula is not known.
 *
 * @author Jürgen Moßgraber
 */
class BitwigCurve
{
    /**
     * The part of the way which is done after each line. There is one row for each 0.1 of the
     * curvature from 0 (linear) to 1. Values below 0.03 were mostly too quiet to be measured and
     * are interpolated.
     */
    private static final double [] [] CURVES    =
    {
        {
            0,
            0.1,
            0.2,
            0.3,
            0.4,
            0.5,
            0.6,
            0.7,
            0.8,
            0.9,
            1
        },
        {
            0,
            0.0821,
            0.1688,
            0.2594,
            0.3526,
            0.4499,
            0.5523,
            0.6574,
            0.7674,
            0.8812,
            1
        },
        {
            0,
            0.0679,
            0.1396,
            0.2191,
            0.3064,
            0.4,
            0.5021,
            0.6124,
            0.7314,
            0.8618,
            1
        },
        {
            0,
            0.0534,
            0.1146,
            0.1805,
            0.26,
            0.3492,
            0.4503,
            0.5661,
            0.6943,
            0.8388,
            1
        },
        {
            0,
            0.039,
            0.0868,
            0.1441,
            0.214,
            0.2988,
            0.3981,
            0.5155,
            0.6546,
            0.8147,
            1
        },
        {
            0,
            0.0266,
            0.0624,
            0.1102,
            0.1696,
            0.247,
            0.3436,
            0.4632,
            0.61,
            0.787,
            1
        },
        {
            0,
            0.0156,
            0.0399,
            0.0763,
            0.1275,
            0.1958,
            0.2878,
            0.4075,
            0.5613,
            0.7585,
            1
        },
        {
            0,
            0.008,
            0.0227,
            0.0474,
            0.0865,
            0.1451,
            0.2301,
            0.349,
            0.5107,
            0.7238,
            1
        },
        {
            0,
            0.0025,
            0.009,
            0.02,
            0.046,
            0.0966,
            0.1716,
            0.2865,
            0.4548,
            0.6868,
            1
        },
        {
            0,
            0.0005,
            0.0015,
            0.004,
            0.018,
            0.0499,
            0.1162,
            0.2211,
            0.3929,
            0.6433,
            1
        },
        {
            0,
            0,
            0,
            0,
            0,
            0.0098,
            0.0567,
            0.1549,
            0.3261,
            0.5966,
            1
        }
    };

    private static final int          LINES     = 10;
    private static final double       TOLERANCE = 0.0001;


    /**
     * Private constructor since this is a utility class.
     */
    private BitwigCurve ()
    {
        // Intentionally empty
    }


    /**
     * Replace all curves with lines.
     *
     * @param points The points of an automation
     * @return The points without curves
     */
    static List<BitwigObject> toLines (final Collection<BitwigObject> points)
    {
        final List<BitwigObject> result = new ArrayList<> (points.size ());
        BitwigObject previous = null;
        for (final BitwigObject point: points)
        {
            if (previous != null)
                addLines (previous, point, result);
            result.add (point);
            previous = point;
        }
        return result;
    }


    private static void addLines (final BitwigObject start, final BitwigObject end, final List<BitwigObject> result)
    {
        final double curvature = start.getDouble (BitwigProjectTag.POINT_CURVE, 0);
        if (curvature == 0 || start.getInteger (BitwigProjectTag.POINT_INTERPOLATION, BitwigProjectTag.INTERPOLATION_LINEAR) == BitwigProjectTag.INTERPOLATION_HOLD)
            return;
        final double position = start.getDouble (BitwigProjectTag.POSITION, 0);
        final double length = end.getDouble (BitwigProjectTag.POSITION, 0) - position;
        // Parameters which can only be on or off have a different field
        final double value = start.getDouble (BitwigProjectTag.POINT_VALUE, Double.NaN);
        final double difference = end.getDouble (BitwigProjectTag.POINT_VALUE, Double.NaN) - value;
        if (length < TOLERANCE || Double.isNaN (difference) || difference == 0)
            return;

        // The curve must not be applied twice
        final BitwigObject first = start.copy ();
        first.set (BitwigProjectTag.POINT_CURVE, Double.valueOf (0));
        result.set (result.size () - 1, first);
        for (int i = 1; i < LINES; i++)
        {
            final BitwigObject point = first.copy ();
            point.set (BitwigProjectTag.POSITION, Double.valueOf (position + length * i / LINES));
            point.set (BitwigProjectTag.POINT_VALUE, Double.valueOf (value + difference * getPart (i, curvature)));
            result.add (point);
        }
    }


    /**
     * Get the part of the way which is done after a number of lines.
     *
     * @param line The number of lines
     * @param curvature The curvature in the range of [-1..1], negative values start slowly
     * @return The part in the range of [0..1]
     */
    private static double getPart (final int line, final double curvature)
    {
        if (curvature > 0)
            return 1 - getPart (LINES - line, -curvature);
        final double row = Math.min (1, -curvature) * (CURVES.length - 1);
        final int index = Math.min ((int) row, CURVES.length - 2);
        final double lower = CURVES[index][line];
        return lower + (CURVES[index + 1][line] - lower) * (row - index);
    }
}
