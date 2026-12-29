// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.mpc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.timeline.Point;
import com.bitwig.dawproject.timeline.TimeSignaturePoint;

import de.mossgrabers.convertwithmoss.project.timeline.TempoConverter;
import de.mossgrabers.convertwithmoss.project.timeline.TempoMap;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.convertwithmoss.project.timeline.TrackContent;


/**
 * The time signatures of the arrangement. Converts positions in beats (quarter notes) to bars.
 *
 * @author Jürgen Moßgraber
 */
class BarMap
{
    private final List<Signature> signatures = new ArrayList<> ();
    private boolean               hasLostSignature;


    /**
     * A time signature.
     *
     * @param position The position in beats
     * @param bar The index of the bar at which it starts
     * @param numerator The numerator
     * @param denominator The denominator
     */
    record Signature (double position, int bar, int numerator, int denominator)
    {
        /**
         * Get the length of a bar.
         *
         * @return The length in beats
         */
        double getBarLength ()
        {
            return this.numerator * this.getBeatLength ();
        }


        /**
         * Get the length of a beat of the signature.
         *
         * @return The length in quarter notes
         */
        double getBeatLength ()
        {
            return 4.0 / this.denominator;
        }
    }


    /**
     * Constructor.
     *
     * @param project The project from which to read the time signatures
     * @param tempoMap The tempo changes
     */
    BarMap (final Project project, final TempoMap tempoMap)
    {
        final TimeSignatureParameter signature = project.transport == null ? null : project.transport.timeSignature;
        if (signature != null && signature.numerator != null && signature.denominator != null && signature.numerator.intValue () > 0 && signature.denominator.intValue () > 0)
            this.signatures.add (new Signature (0, 0, signature.numerator.intValue (), signature.denominator.intValue ()));
        else
            this.signatures.add (new Signature (0, 0, 4, 4));

        if (project.arrangement == null || project.arrangement.timeSignatureAutomation == null)
            return;
        final boolean isBeats = TimeUtils.updateIsBeats (project.arrangement.timeSignatureAutomation, TimeUtils.getArrangementTimeUnit (project.arrangement));
        final List<Point> points = new ArrayList<> (project.arrangement.timeSignatureAutomation.points);
        points.removeIf (point -> point.time == null);
        points.sort (Comparator.comparing (point -> point.time));
        for (final Point point: points)
            if (point instanceof final TimeSignaturePoint signaturePoint && signaturePoint.numerator != null && signaturePoint.denominator != null && signaturePoint.numerator.intValue () > 0 && signaturePoint.denominator.intValue () > 0)
                this.addSignature (isBeats ? point.time.doubleValue () : TempoConverter.secondsToBeats (point.time.doubleValue (), tempoMap.getTempoChanges ()), signaturePoint.numerator.intValue (), signaturePoint.denominator.intValue ());
    }


    private void addSignature (final double position, final int numerator, final int denominator)
    {
        final int bar = this.getNextBar (position);
        // A signature can only change at the start of a bar
        if (Math.abs (this.getPosition (bar) - position) > 0.01)
        {
            this.hasLostSignature = true;
            return;
        }
        final Signature previous = this.signatures.get (this.signatures.size () - 1);
        if (bar == previous.bar)
            this.signatures.remove (this.signatures.size () - 1);
        else if (previous.numerator == numerator && previous.denominator == denominator)
            return;
        this.signatures.add (new Signature (this.signatures.isEmpty () ? 0 : previous.position + (bar - previous.bar) * previous.getBarLength (), bar, numerator, denominator));
    }


    /**
     * Get all time signatures.
     *
     * @return The time signatures, there is always one at the first bar
     */
    List<Signature> getSignatures ()
    {
        return this.signatures;
    }


    /**
     * Check if there are time signatures which could not be converted.
     *
     * @return True if a time signature is not at the start of a bar
     */
    boolean hasLostSignature ()
    {
        return this.hasLostSignature;
    }


    /**
     * Get the signature at a position.
     *
     * @param position The position in beats
     * @return The signature
     */
    Signature getSignature (final double position)
    {
        int index = this.signatures.size () - 1;
        while (index > 0 && this.signatures.get (index).position > position + TrackContent.TOLERANCE)
            index--;
        return this.signatures.get (index);
    }


    /**
     * Get the first bar which starts at or after a position.
     *
     * @param position The position in beats
     * @return The index of the bar
     */
    int getNextBar (final double position)
    {
        final Signature signature = this.getSignature (position);
        return signature.bar + (int) Math.ceil ((position - signature.position) / signature.getBarLength () - 0.001);
    }


    /**
     * Get the position of a bar.
     *
     * @param bar The index of the bar
     * @return The position in beats
     */
    double getPosition (final int bar)
    {
        int index = this.signatures.size () - 1;
        while (index > 0 && this.signatures.get (index).bar > bar)
            index--;
        final Signature signature = this.signatures.get (index);
        return signature.position + (bar - signature.bar) * signature.getBarLength ();
    }
}
