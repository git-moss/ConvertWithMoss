// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;


/**
 * Converts the envelope of the Sampler and the ADSR modulator. All formulas were derived from a
 * recording, see the documentation of the format.
 *
 * @author Jürgen Moßgraber
 */
final class BitwigEnvelope
{
    /** The longest time which is written for a segment of the Sampler in seconds. */
    static final double         MAXIMUM_TIME           = 10;

    /** 1ms. */
    private static final double MINIMUM_TIME_LOG       = -3;
    /** The time for the value 0 in seconds. */
    private static final double ADSR_ATTACK_TIME       = 0.0027235;
    /** The time constant for the value 0 in seconds. */
    private static final double ADSR_TIME_CONSTANT     = 0.002477;
    private static final double ADSR_TIME_EXPONENT     = 8;
    private static final double ADSR_ATTACK_SLOPE      = -0.11;
    /** With this slope a segment is the same as an exponential curve with 5 time constants. */
    private static final double ADSR_EXPONENTIAL_SLOPE = -0.5;

    /** The number of points at which two curves are compared. */
    private static final int    CURVE_POINTS           = 32;
    private static final int    CURVE_ITERATIONS       = 40;
    private static final double TOLERANCE              = 0.0001;

    /** Smaller differences of 2 times are not heard, in seconds. */
    private static final double MINIMUM_DIFFERENCE     = 0.01;
    /** The relative difference up to which 2 times are similar. */
    private static final double SIMILAR_TIME           = 0.2;
    /** The difference up to which 2 levels are similar. */
    private static final double SIMILAR_LEVEL          = 0.05;


    /**
     * Private constructor since this is a utility class.
     */
    private BitwigEnvelope ()
    {
        // Intentionally empty
    }


    /**
     * Get the amplitude envelope of a Sampler.
     *
     * @param sampler The parameters of the Sampler
     * @return The envelope
     */
    static IEnvelope readSampler (final BitwigParameters sampler)
    {
        final IEnvelope envelope = new DefaultEnvelope ();
        envelope.setAttackTime (readTime (sampler, "AMP_ATTACK_TIME"));
        envelope.setHoldTime (readTime (sampler, "AMP_HOLD_TIME"));
        envelope.setDecayTime (readTime (sampler, "AMP_DECAY_TIME"));
        envelope.setReleaseTime (readTime (sampler, "AMP_RELEASE_TIME"));
        // The level is the square of the envelope
        final double sustain = Math.clamp (sampler.getDouble ("AMP_SUSTAIN_LEVEL", 1), 0, 1);
        envelope.setSustainLevel (sustain * sustain);

        final double attackShape = sampler.getDouble ("AMP_ATTACK_SHAPE", 0);
        final double decayShape = sampler.getDouble ("AMP_DECAY_SHAPE", 0);
        final double releaseShape = sampler.getDouble ("AMP_RELEASE_SHAPE", 0);
        if (envelope.getAttackTime () > 0)
            envelope.setAttackSlope (findBestValue (BitwigEnvelope::getSlopeCurve, x -> getAttackLevel (x, attackShape)));
        if (sustain < 1 - TOLERANCE)
            envelope.setDecaySlope (findBestValue (BitwigEnvelope::getSlopeCurve, x -> getFallPart (x, decayShape, sustain)));
        envelope.setReleaseSlope (findBestValue (BitwigEnvelope::getSlopeCurve, x -> getFallPart (x, releaseShape, 0)));
        return envelope;
    }


    /**
     * Set the amplitude envelope of a Sampler.
     *
     * @param sampler The parameters of the Sampler
     * @param envelope The envelope
     */
    static void writeSampler (final BitwigParameters sampler, final IEnvelope envelope)
    {
        writeTime (sampler, "AMP_ATTACK_TIME", envelope.getAttackTime ());
        writeTime (sampler, "AMP_HOLD_TIME", envelope.getHoldTime ());
        writeTime (sampler, "AMP_DECAY_TIME", envelope.getDecayTime ());
        // The default of the Sampler for multi-samples is 10ms
        writeTime (sampler, "AMP_RELEASE_TIME", envelope.getReleaseTime () < 0 ? 0.01 : envelope.getReleaseTime ());
        final double sustainLevel = envelope.getSustainLevel ();
        final double sustain = sustainLevel < 0 ? 1 : Math.sqrt (Math.min (1, sustainLevel));
        sampler.setDouble ("AMP_SUSTAIN_LEVEL", sustain);

        // The shape has no effect without an attack, keep the default
        sampler.setDouble ("AMP_ATTACK_SHAPE", envelope.getAttackTime () > 0 ? findBestValue (BitwigEnvelope::getAttackLevel, x -> getSlopeCurve (x, envelope.getAttackSlope ())) : 0);
        sampler.setDouble ("AMP_DECAY_SHAPE", sustain < 1 - TOLERANCE ? findBestValue ((x, shape) -> getFallPart (x, shape, sustain), x -> getSlopeCurve (x, envelope.getDecaySlope ())) : 0);
        sampler.setDouble ("AMP_RELEASE_SHAPE", findBestValue ((x, shape) -> getFallPart (x, shape, 0), x -> getSlopeCurve (x, envelope.getReleaseSlope ())));
    }


    /**
     * Check if the Sampler cannot play the full length of an envelope or not all of its parts.
     *
     * @param envelope The envelope
     * @return True if it is limited
     */
    static boolean isLimited (final IEnvelope envelope)
    {
        if (envelope.getDelayTime () > MINIMUM_DIFFERENCE || envelope.getAttackTime () > MAXIMUM_TIME || envelope.getReleaseTime () > MAXIMUM_TIME)
            return true;
        return isDecaying (envelope) && Math.max (envelope.getHoldTime (), envelope.getDecayTime ()) > MAXIMUM_TIME;
    }


    /**
     * Check if 2 envelopes sound nearly identical.
     *
     * @param envelope1 The first envelope
     * @param envelope2 The second envelope
     * @return True if they are similar
     */
    static boolean isSimilar (final IEnvelope envelope1, final IEnvelope envelope2)
    {
        if (!isSimilarTime (envelope1.getDelayTime (), envelope2.getDelayTime ()) || !isSimilarTime (envelope1.getAttackTime (), envelope2.getAttackTime ()) || !isSimilarTime (envelope1.getReleaseTime (), envelope2.getReleaseTime ()))
            return false;
        final boolean isDecaying = isDecaying (envelope1);
        if (isDecaying != isDecaying (envelope2))
            return false;
        // Without a decay its length has no effect
        return !isDecaying || Math.abs (envelope1.getSustainLevel () - envelope2.getSustainLevel ()) < SIMILAR_LEVEL && isSimilarTime (envelope1.getHoldTime (), envelope2.getHoldTime ()) && isSimilarTime (envelope1.getDecayTime (), envelope2.getDecayTime ());
    }


    private static boolean isDecaying (final IEnvelope envelope)
    {
        return envelope.getSustainLevel () >= 0 && envelope.getSustainLevel () < 1 - SIMILAR_LEVEL / 2.0;
    }


    private static boolean isSimilarTime (final double time1, final double time2)
    {
        final double difference = Math.abs (Math.max (0, time1) - Math.max (0, time2));
        return difference < MINIMUM_DIFFERENCE || difference < SIMILAR_TIME * Math.max (time1, time2);
    }


    /**
     * Get the envelope of an ADSR modulator.
     *
     * @param modulator The parameters of the modulator
     * @return The envelope
     */
    static IEnvelope readModulator (final BitwigParameters modulator)
    {
        final IEnvelope envelope = new DefaultEnvelope ();
        envelope.setAttackTime (ADSR_ATTACK_TIME * Math.exp (ADSR_TIME_EXPONENT * modulator.getDouble ("ATTACK", 0)));
        envelope.setAttackSlope (ADSR_ATTACK_SLOPE);
        envelope.setDecayTime (readTimeConstant (modulator, "DECAY"));
        envelope.setDecaySlope (ADSR_EXPONENTIAL_SLOPE);
        envelope.setReleaseTime (readTimeConstant (modulator, "RELEASE"));
        envelope.setReleaseSlope (ADSR_EXPONENTIAL_SLOPE);
        final double sustain = Math.clamp (modulator.getDouble ("SUSTAIN", 1), 0, 1);
        envelope.setSustainLevel (sustain * sustain);
        return envelope;
    }


    /**
     * Set the envelope of an ADSR modulator. The curves of the modulator are fixed, therefore the
     * times are set so that 90% of the way of each segment are done at the same time.
     *
     * @param modulator The parameters of the modulator
     * @param envelope The envelope
     */
    static void writeModulator (final BitwigParameters modulator, final IEnvelope envelope)
    {
        final double attack = Math.max (0, envelope.getAttackTime ()) * getFadeTime (envelope.getAttackSlope ()) / getFadeTime (ADSR_ATTACK_SLOPE);
        modulator.setDouble ("ATTACK", timeToValue (attack, ADSR_ATTACK_TIME));
        // There is no hold phase
        final double decay = Math.max (0, envelope.getHoldTime ()) + Math.max (0, envelope.getDecayTime ()) * getFadeTime (envelope.getDecaySlope ());
        modulator.setDouble ("DECAY", timeToValue (decay / Math.log (10), ADSR_TIME_CONSTANT));
        final double release = Math.max (0, envelope.getReleaseTime ()) * getFadeTime (envelope.getReleaseSlope ());
        modulator.setDouble ("RELEASE", timeToValue (release / Math.log (10), ADSR_TIME_CONSTANT));
        final double sustainLevel = envelope.getSustainLevel ();
        modulator.setDouble ("SUSTAIN", sustainLevel < 0 ? 1 : Math.sqrt (Math.min (1, sustainLevel)));
    }


    private static double readTime (final BitwigParameters sampler, final String name)
    {
        final double value = sampler.getDouble (name, MINIMUM_TIME_LOG);
        return value <= MINIMUM_TIME_LOG ? 0 : Math.pow (10, value);
    }


    private static void writeTime (final BitwigParameters sampler, final String name, final double time)
    {
        sampler.setDouble (name, time <= 0 ? MINIMUM_TIME_LOG : Math.max (MINIMUM_TIME_LOG, Math.log10 (Math.min (MAXIMUM_TIME, time))));
    }


    private static double readTimeConstant (final BitwigParameters modulator, final String name)
    {
        final double timeConstant = ADSR_TIME_CONSTANT * Math.exp (ADSR_TIME_EXPONENT * modulator.getDouble (name, 0));
        return timeConstant * Math.log (10) / getFadeTime (ADSR_EXPONENTIAL_SLOPE);
    }


    private static double timeToValue (final double time, final double minimumTime)
    {
        return time <= minimumTime ? 0 : Math.min (1, Math.log (time / minimumTime) / ADSR_TIME_EXPONENT);
    }


    /**
     * Get the part of the time of an envelope segment after which only 10% of the way to its end
     * are left.
     *
     * @param slope The slope of the segment in the range of [-1..1]
     * @return The part in the range of [0..1]
     */
    private static double getFadeTime (final double slope)
    {
        final double curve = 10 * Math.clamp (slope, -1, 1);
        return Math.abs (curve) < TOLERANCE ? 0.9 : Math.log (1 - 0.9 * (1 - Math.exp (curve))) / curve;
    }


    /**
     * Get the curve of a segment of {@link IEnvelope}.
     *
     * @param x The position in the segment in the range of [0..1]
     * @param slope The slope in the range of [-1..1]
     * @return The part of the way which is done in the range of [0..1]
     */
    private static double getSlopeCurve (final double x, final double slope)
    {
        final double curve = 10 * slope;
        return Math.abs (curve) < TOLERANCE ? x : (1 - Math.exp (curve * x)) / (1 - Math.exp (curve));
    }


    /**
     * Get the curve of a segment of the Sampler envelope.
     *
     * @param x The position in the segment in the range of [0..1]
     * @param shape The shape in the range of [-1..1], positive values start slowly
     * @return The part of the way which is done in the range of [0..1]
     */
    private static double getShapeCurve (final double x, final double shape)
    {
        if (shape < 0)
            return 1 - getShapeCurve (1 - x, -shape);
        final double y = x * (1 - shape + shape * x);
        return y * (1 - shape + shape * y);
    }


    /**
     * Get the level during the attack of the Sampler.
     *
     * @param x The position in the segment in the range of [0..1]
     * @param shape The shape in the range of [-1..1]
     * @return The level in the range of [0..1]
     */
    private static double getAttackLevel (final double x, final double shape)
    {
        // The direction is the opposite one of decay and release
        final double y = getShapeCurve (x, -shape);
        return y * y;
    }


    /**
     * Get the part of the way from the full level to the end level which is done during the decay
     * or release of the Sampler.
     *
     * @param x The position in the segment in the range of [0..1]
     * @param shape The shape in the range of [-1..1]
     * @param end The end of the segment as it is displayed, which is the square root of the level
     * @return The part of the way which is done in the range of [0..1]
     */
    private static double getFallPart (final double x, final double shape, final double end)
    {
        final double y = 1 - (1 - end) * getShapeCurve (x, shape);
        return (1 - y * y) / (1 - end * end);
    }


    /**
     * Find the value with which a curve is most similar to another one.
     *
     * @param curve The curve to adapt, the parameters are the position and the value to find
     * @param targetCurve The other curve
     * @return The value in the range of [-1..1]
     */
    private static double findBestValue (final DoubleBinaryOperator curve, final DoubleUnaryOperator targetCurve)
    {
        double low = -1;
        double high = 1;
        for (int i = 0; i < CURVE_ITERATIONS; i++)
        {
            final double third = (high - low) / 3.0;
            if (getDifference (curve, low + third, targetCurve) < getDifference (curve, high - third, targetCurve))
                high -= third;
            else
                low += third;
        }
        final double result = (low + high) / 2.0;
        return Math.abs (result) < TOLERANCE ? 0 : result;
    }


    private static double getDifference (final DoubleBinaryOperator curve, final double value, final DoubleUnaryOperator targetCurve)
    {
        double sum = 0;
        for (int i = 1; i < CURVE_POINTS; i++)
        {
            final double x = i / (double) CURVE_POINTS;
            final double difference = curve.applyAsDouble (x, value) - targetCurve.applyAsDouble (x);
            sum += difference * difference;
        }
        return sum;
    }
}
