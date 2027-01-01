// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.algorithm;

import java.util.ArrayList;
import java.util.List;


/**
 * Converts the sample rate of one channel of audio with a band-limited interpolation: the samples
 * are convolved with a sinc kernel which is limited to a number of zero crossings by a Kaiser
 * window.
 * <p>
 * The kernel is stretched when down-sampling, which puts its cut-off frequency below the new
 * Nyquist frequency and is what keeps the frequencies above it from folding back into the audible
 * range. When up-sampling the kernel keeps the cut-off at the Nyquist frequency of the source,
 * which is what keeps the images of the original spectrum out of the result.
 *
 * @author Jürgen Moßgraber
 */
public final class SincResampler
{
    /** The number of zero crossings of the sinc kernel on each side of its center. */
    private static final int           ZERO_CROSSINGS     = 24;
    /** The number of kernel values which are pre-calculated per zero crossing. */
    private static final int           STEPS_PER_CROSSING = 128;
    /** The beta parameter of the Kaiser window, which gives about -100 dB of stop band. */
    private static final double        KAISER_BETA        = 9.0;
    /**
     * The cut-off is placed at this fraction of the Nyquist frequency instead of exactly at it. A
     * filter of a finite length has a transition band, and centering that band on the Nyquist
     * frequency lets the content just below it leak just above it. Measured on a 32 kHz sample
     * converted to 48 kHz: the energy above the source Nyquist frequency is -56 dB at a factor of
     * 1.0 and -79 dB at this one, at the cost of 1.8 dB of the content above 15.2 kHz.
     */
    private static final double        PASS_BAND          = 0.95;
    /**
     * The number of fractional positions for which the kernel weights of a loop are calculated
     * once, the weights in between are interpolated linearly. The error of the interpolation is
     * below -120 dB.
     */
    private static final int           LOOP_PHASES        = 2048;

    /**
     * The number of combinations of sample rates for which the weights are kept. Nearly always only
     * one is used, but the weights of unusual sample rates might need a lot of memory.
     */
    private static final int           MAXIMUM_LATTICES   = 4;

    /**
     * The maximum change of the pitch of a loop in cent. Shorter loops are repeated until the
     * rounding of their length to whole frames stays below it.
     */
    private static final double        MAXIMUM_LOOP_ERROR = 1.0;

    private static final double []     KERNEL             = createKernel ();

    /** The most recently used weights, the first one was not used for the longest time. */
    private static final List<Lattice> LATTICES           = new ArrayList<> ();


    /**
     * Private due to helper class.
     */
    private SincResampler ()
    {
        // Intentionally empty
    }


    /**
     * Convert the sample rate of one channel.
     *
     * @param input The input samples
     * @param sourceRate The sample rate of the input
     * @param targetRate The sample rate of the result
     * @return The converted samples
     */
    public static double [] resample (final double [] input, final int sourceRate, final int targetRate)
    {
        final double ratio = targetRate / (double) sourceRate;
        final int outputLength = (int) Math.round (input.length * ratio);
        final double [] output = new double [outputLength];
        if (outputLength == 0 || input.length == 0)
            return output;

        final Lattice lattice = getLattice (sourceRate, targetRate);
        for (int index = 0; index < outputLength; index++)
            output[index] = lattice.interpolate (input, (long) index * lattice.step);
        return output;
    }


    /**
     * Convert the sample rate of one channel which plays a loop. Converting it like any other audio
     * breaks the loop in two ways: the frames behind the loop end are not the frames which are
     * played after it, but the kernel mixes them into the end of the loop, and a loop of L frames
     * becomes L x ratio frames, which is rarely a whole number - the positions are rounded and the
     * waveform no longer meets itself at the wrap. Both give a click at every repeat which the
     * source does not have.
     * <p>
     * Therefore the loop is converted as the periodic signal it is played as: its frames are
     * interpolated from the loop repeated in both directions, and it is stretched to the nearest
     * whole number of frames, which changes its pitch by less than half a frame per loop length (a
     * loop of 4096 frames by less than 0.25 cents). A short loop, e.g. a single-cycle waveform,
     * would be audibly out of tune (8 frames which become 6 by more than a semitone). The result
     * contains several repetitions of such a loop, see {@link #getLoopRepetitions(int, double)}.
     * The audio in front of the loop is converted on a grid which ends exactly at the loop start
     * and the audio behind it on a grid which starts exactly behind the loop end, so both join the
     * loop without an offset.
     *
     * @param input The input samples
     * @param sourceRate The sample rate of the input
     * @param targetRate The sample rate of the result
     * @param loopStart The first frame of the loop
     * @param loopEnd The last frame of the loop (inclusive)
     * @return The converted samples, the loop is located at the positions given by
     *         {@link #mapLoop(int, int, int, int)}
     */
    public static double [] resampleLoop (final double [] input, final int sourceRate, final int targetRate, final int loopStart, final int loopEnd)
    {
        final int length = input.length;
        if (loopStart < 0 || loopEnd <= loopStart || loopEnd >= length)
            return resample (input, sourceRate, targetRate);

        final int [] targetLoop = mapLoop (loopStart, loopEnd, sourceRate, targetRate);
        final int targetStart = targetLoop[0];
        final int targetLoopLength = targetLoop[1] - targetStart + 1;
        final double [] output = new double [getLength (length, loopStart, loopEnd, sourceRate, targetRate)];
        final int targetTailLength = output.length - targetStart - targetLoopLength;

        final Lattice lattice = getLattice (sourceRate, targetRate);

        // In front of the loop: the output frame at the loop start is exactly the input frame
        final long startOffset = (long) loopStart * lattice.period;
        for (int index = 0; index < targetStart; index++)
            output[index] = lattice.interpolate (input, (index - targetStart) * (long) lattice.step + startOffset);

        // The loop: the input positions advance by sourceLength / targetLoopLength per frame
        final int loopLength = loopEnd - loopStart + 1;
        final long sourceLength = (long) loopLength * getLoopRepetitions (loopLength, targetRate / (double) sourceRate);
        final LoopWeights loopWeights = lattice.getLoopWeights ();
        for (int index = 0; index < targetLoopLength; index++)
        {
            final long numerator = index * sourceLength;
            final int base = loopStart + (int) (numerator / targetLoopLength);
            final double fraction = numerator % targetLoopLength / (double) targetLoopLength;
            output[targetStart + index] = lattice.interpolateLoop (input, loopWeights, base, fraction, loopStart, loopLength);
        }

        // Behind the loop: the first output frame is exactly the input frame behind the loop end
        final long endOffset = (loopEnd + 1L) * lattice.period;
        final int tailStart = targetStart + targetLoopLength;
        for (int index = 0; index < targetTailLength; index++)
            output[tailStart + index] = lattice.interpolate (input, index * (long) lattice.step + endOffset);

        return output;
    }


    /**
     * Calculate where a loop is located after {@link #resampleLoop(double[], int, int, int, int)}.
     * The start is scaled and the length is the scaled length of all repetitions of the loop
     * rounded to whole frames.
     *
     * @param loopStart The first frame of the loop in the source
     * @param loopEnd The last frame of the loop in the source (inclusive)
     * @param sourceRate The sample rate of the source
     * @param targetRate The sample rate of the result
     * @return The first and the last (inclusive) frame of the loop in the result
     */
    public static int [] mapLoop (final int loopStart, final int loopEnd, final int sourceRate, final int targetRate)
    {
        final double ratio = targetRate / (double) sourceRate;
        final int start = (int) Math.round (loopStart * ratio);
        final int sourceLength = loopEnd - loopStart + 1;
        final int loopLength = Math.max (1, (int) Math.round (sourceLength * ratio * getLoopRepetitions (sourceLength, ratio)));
        return new int []
        {
            start,
            start + loopLength - 1
        };
    }


    /**
     * Calculate where a position is located after
     * {@link #resampleLoop(double[], int, int, int, int)}. The audio behind the loop is moved if
     * the loop is repeated.
     *
     * @param position The position in the source
     * @param loopStart The first frame of the loop in the source, -1 if there is no loop
     * @param loopEnd The last frame of the loop in the source (inclusive), -1 if there is no loop
     * @param sourceRate The sample rate of the source
     * @param targetRate The sample rate of the result
     * @return The position in the result
     */
    public static int mapPosition (final int position, final int loopStart, final int loopEnd, final int sourceRate, final int targetRate)
    {
        final double ratio = targetRate / (double) sourceRate;
        if (loopEnd <= loopStart || position < loopEnd || getLoopRepetitions (loopEnd - loopStart + 1, ratio) == 1)
            return (int) Math.round (position * ratio);
        return mapLoop (loopStart, loopEnd, sourceRate, targetRate)[1] + (int) Math.round ((position - loopEnd) * ratio);
    }


    /**
     * Calculate how often a loop needs to be repeated that its pitch is not changed audibly by
     * rounding its length to whole frames.
     *
     * @param loopLength The number of frames of the loop in the source
     * @param ratio The target sample rate divided by the source sample rate
     * @return The number of repetitions, 1 if the loop is long enough
     */
    private static int getLoopRepetitions (final int loopLength, final double ratio)
    {
        final double length = loopLength * ratio;
        int repetitions = 1;
        // Ends at the latest with less than 900 frames, where half a frame is less than the maximum
        // error
        while (Math.abs (1200 * Math.log (Math.max (1, Math.round (length * repetitions)) / (length * repetitions)) / Math.log (2)) > MAXIMUM_LOOP_ERROR)
            repetitions++;
        return repetitions;
    }


    /**
     * Calculate the number of frames which {@link #resampleLoop(double[], int, int, int, int)}
     * creates.
     *
     * @param length The number of frames of the source
     * @param loopStart The first frame of the loop in the source
     * @param loopEnd The last frame of the loop in the source (inclusive)
     * @param sourceRate The sample rate of the source
     * @param targetRate The sample rate of the result
     * @return The number of frames of the result
     */
    public static int getLength (final int length, final int loopStart, final int loopEnd, final int sourceRate, final int targetRate)
    {
        final double ratio = targetRate / (double) sourceRate;
        if (loopStart < 0 || loopEnd <= loopStart || loopEnd >= length)
            return (int) Math.round (length * ratio);
        final int [] targetLoop = mapLoop (loopStart, loopEnd, sourceRate, targetRate);
        return targetLoop[1] + 1 + (int) Math.round ((length - loopEnd - 1) * ratio);
    }


    /**
     * Get the kernel weights for converting between two sample rates. Calculating them takes longer
     * than the conversion of a short sample, therefore they are kept for the next ones.
     *
     * @param sourceRate The sample rate of the input
     * @param targetRate The sample rate of the result
     * @return The weights
     */
    private static Lattice getLattice (final int sourceRate, final int targetRate)
    {
        synchronized (LATTICES)
        {
            for (int i = 0; i < LATTICES.size (); i++)
                if (LATTICES.get (i).sourceRate == sourceRate && LATTICES.get (i).targetRate == targetRate)
                {
                    final Lattice lattice = LATTICES.remove (i);
                    LATTICES.add (lattice);
                    return lattice;
                }

            final Lattice lattice = new Lattice (sourceRate, targetRate);
            LATTICES.add (lattice);
            if (LATTICES.size () > MAXIMUM_LATTICES)
                LATTICES.remove (0);
            return lattice;
        }
    }


    /** The kernel weights for several fractional positions. */
    private static final class LoopWeights
    {
        private final double [] [] weights;
        private final double []    sums;


        /**
         * Constructor.
         *
         * @param weights The weights for each fractional position
         * @param sums The sums of the weights for each fractional position
         */
        private LoopWeights (final double [] [] weights, final double [] sums)
        {
            this.weights = weights;
            this.sums = sums;
        }
    }


    /**
     * The kernel weights for the fractional positions which occur when converting between two
     * sample rates. The position of an output frame in the input is index * step / period,
     * therefore only 'period' different fractional positions occur and the weights of each of them
     * are calculated once instead of once per output frame. Several threads can use it at the same
     * time.
     */
    private static final class Lattice
    {
        private final int          sourceRate;
        private final int          targetRate;
        private final int          step;
        private final int          period;
        private final double       cutoff;
        private final int          first;
        private final int          taps;
        private final double [] [] weights;
        private final double []    weightSums;
        private LoopWeights        loopWeights;


        /**
         * Constructor.
         *
         * @param sourceRate The sample rate of the input
         * @param targetRate The sample rate of the result
         */
        Lattice (final int sourceRate, final int targetRate)
        {
            this.sourceRate = sourceRate;
            this.targetRate = targetRate;

            final double ratio = targetRate / (double) sourceRate;
            this.cutoff = Math.min (1.0, ratio) * PASS_BAND;
            final double halfWidth = ZERO_CROSSINGS / this.cutoff;

            final int divisor = gcd (sourceRate, targetRate);
            this.step = sourceRate / divisor;
            this.period = targetRate / divisor;

            this.first = (int) Math.ceil (-halfWidth);
            final int last = (int) Math.floor (1.0 + halfWidth);
            this.taps = last - this.first + 1;
            this.weights = new double [this.period] [this.taps];
            this.weightSums = new double [this.period];
            for (int phase = 0; phase < this.period; phase++)
                this.weightSums[phase] = this.calculateWeights (phase / (double) this.period, this.weights[phase]);
        }


        /**
         * Interpolate the input at a position on the lattice.
         *
         * @param input The input samples
         * @param position The position in the input multiplied by the period, may be negative
         * @return The interpolated value
         */
        double interpolate (final double [] input, final long position)
        {
            final int base = (int) Math.floorDiv (position, this.period);
            final int phase = Math.floorMod (position, this.period);
            final double [] phaseWeights = this.weights[phase];

            // Taps outside of the sample contribute nothing but still count towards the weight,
            // which fades the very start and end instead of stepping at it
            final int offset = base + this.first;
            final int startTap = Math.max (0, -offset);
            final int endTap = Math.min (this.taps, input.length - offset);
            double sum = 0;
            for (int tap = startTap; tap < endTap; tap++)
                sum += input[offset + tap] * phaseWeights[tap];
            return this.weightSums[phase] == 0 ? 0 : sum / this.weightSums[phase];
        }


        /**
         * Get the weights to interpolate a loop. Only calculated if there is a loop.
         *
         * @return The weights
         */
        synchronized LoopWeights getLoopWeights ()
        {
            if (this.loopWeights == null)
            {
                final double [] [] phaseWeights = new double [LOOP_PHASES + 1] [this.taps];
                final double [] sums = new double [LOOP_PHASES + 1];
                for (int phase = 0; phase <= LOOP_PHASES; phase++)
                    sums[phase] = this.calculateWeights (phase / (double) LOOP_PHASES, phaseWeights[phase]);
                this.loopWeights = new LoopWeights (phaseWeights, sums);
            }
            return this.loopWeights;
        }


        /**
         * Interpolate the loop, which is repeated in both directions, at any position.
         *
         * @param input The input samples
         * @param phases The weights to interpolate a loop
         * @param base The integer part of the position
         * @param fraction The fractional part of the position
         * @param loopStart The first frame of the loop
         * @param loopLength The number of frames of the loop
         * @return The interpolated value
         */
        double interpolateLoop (final double [] input, final LoopWeights phases, final int base, final double fraction, final int loopStart, final int loopLength)
        {
            final double scaled = fraction * LOOP_PHASES;
            final int phase = Math.min ((int) scaled, LOOP_PHASES - 1);
            final double mix = scaled - phase;
            final double [] lowerWeights = phases.weights[phase];
            final double [] upperWeights = phases.weights[phase + 1];

            final int loopEnd = loopStart + loopLength;
            int index = loopStart + Math.floorMod (base + this.first - loopStart, loopLength);
            double sum = 0;
            int tap = 0;
            while (tap < this.taps)
            {
                // Continue up to the end of the loop, then start again at its beginning
                final int offset = index - tap;
                final int endTap = Math.min (this.taps, loopEnd - offset);
                for (; tap < endTap; tap++)
                    sum += input[offset + tap] * (lowerWeights[tap] + (upperWeights[tap] - lowerWeights[tap]) * mix);
                index = loopStart;
            }
            final double weightSum = phases.sums[phase] + (phases.sums[phase + 1] - phases.sums[phase]) * mix;
            return weightSum == 0 ? 0 : sum / weightSum;
        }


        private double calculateWeights (final double fraction, final double [] result)
        {
            double sum = 0;
            for (int tap = 0; tap < this.taps; tap++)
            {
                final double weight = kernelValue (this.cutoff * (fraction - (this.first + tap)));
                result[tap] = weight;
                sum += weight;
            }
            return sum;
        }


        /**
         * Look the kernel up at the given distance from its center.
         *
         * @param distance The distance in zero crossings
         * @return The interpolated kernel value
         */
        private static double kernelValue (final double distance)
        {
            final double position = Math.abs (distance) * STEPS_PER_CROSSING;
            final int index = (int) position;
            if (index >= KERNEL.length - 1)
                return 0;
            return KERNEL[index] + (KERNEL[index + 1] - KERNEL[index]) * (position - index);
        }

    }


    /**
     * Calculate the greatest common divisor.
     *
     * @param a The first value
     * @param b The second value
     * @return The greatest common divisor
     */
    private static int gcd (final int a, final int b)
    {
        return b == 0 ? a : gcd (b, a % b);
    }


    /**
     * Pre-calculate one half of the windowed sinc kernel.
     *
     * @return The kernel values from its center outwards
     */
    private static double [] createKernel ()
    {
        final int length = ZERO_CROSSINGS * STEPS_PER_CROSSING + 1;
        final double [] kernel = new double [length];
        final double normalization = besselI0 (KAISER_BETA);
        for (int i = 0; i < length; i++)
        {
            final double x = i / (double) STEPS_PER_CROSSING;
            final double sinc = i == 0 ? 1.0 : Math.sin (Math.PI * x) / (Math.PI * x);
            final double relative = x / ZERO_CROSSINGS;
            final double window = besselI0 (KAISER_BETA * Math.sqrt (Math.max (0, 1.0 - relative * relative))) / normalization;
            kernel[i] = sinc * window;
        }
        return kernel;
    }


    /**
     * The modified Bessel function of the first kind and order zero, calculated from its series.
     *
     * @param x The parameter
     * @return The value
     */
    private static double besselI0 (final double x)
    {
        double sum = 1.0;
        double term = 1.0;
        final double half = x / 2.0;
        for (int i = 1; i < 64; i++)
        {
            term *= half / i;
            final double square = term * term;
            sum += square;
            if (square < sum * 1e-17)
                break;
        }
        return sum;
    }
}
