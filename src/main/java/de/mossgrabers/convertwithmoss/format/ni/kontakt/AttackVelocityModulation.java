// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.kontakt;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;


/**
 * Converts between the velocity tracking of the attack time and the modulation of the attack of an
 * AHDSR envelope by the velocity. Kontakt scales the logarithmic value of the attack knob, which is
 * ln ((time + 2) / 2) with the time in milliseconds, with (1 - (1 - x) * intensity)^3. x is the
 * velocity (0..1) for a positive intensity and 1 - velocity for a negative one. The attack of the
 * envelope is therefore the longest one, the modulation can only shorten it. Since the formula of
 * the model is different, both are identical at the center velocity and at the velocity with the
 * shortest attack.
 *
 * @param attackTime The attack time of the envelope in seconds
 * @param intensity The intensity of the modulation of the attack by the velocity in the range of
 *            [-1..1], 0 if there is none
 *
 * @author Jürgen Moßgraber
 */
public record AttackVelocityModulation (double attackTime, double intensity)
{
    /** The name of the modulation target. */
    public static final String TARGET_ATTACK = "ahdsr_attack";

    private static final double KNOB_OFFSET = 2.0;
    private static final double MAX_ATTACK_MILLIS = 15000.0;
    private static final double MAX_VELOCITY = 127.0;


    /**
     * Create the modulation from an envelope of the model.
     *
     * @param envelope The envelope
     * @return The attack time and the modulation
     */
    public static AttackVelocityModulation create (final IEnvelope envelope)
    {
        final double attack = Math.max (0, envelope.getAttackTime ());
        final double tracking = envelope.getTimeVelocityTracking ();
        if (attack == 0 || tracking == 0)
            return new AttackVelocityModulation (attack, 0);

        // The distances from the velocity with the longest attack
        final double center = getDistance (tracking < 0, IEnvelope.TIME_TRACKING_VELOCITY_CENTER);
        final int endVelocity = tracking > 0 ? 127 : 1;
        final double end = getDistance (tracking < 0, endVelocity);

        final double centerKnob = timeToKnob (attack);
        final double endKnob = timeToKnob (attack * Math.pow (2, tracking * (IEnvelope.TIME_TRACKING_VELOCITY_CENTER - endVelocity) / IEnvelope.VELOCITIES_PER_HALF_TIME));
        final double ratio = Math.cbrt (endKnob / centerKnob);
        double amount = Math.clamp ((1 - ratio) / (end - ratio * center), 0, 1);
        double knob = centerKnob / cube (1 - amount * center);

        // If the longest attack is not possible, use the average of the modulations which are
        // exact for one of both velocities
        final double maxKnob = Math.max (timeToKnob (MAX_ATTACK_MILLIS / 1000.0), centerKnob);
        if (knob > maxKnob)
        {
            knob = maxKnob;
            final double centerAmount = (1 - Math.cbrt (centerKnob / knob)) / center;
            final double endAmount = (1 - Math.cbrt (endKnob / knob)) / end;
            amount = Math.clamp ((centerAmount + endAmount) / 2.0, 0, 1);
        }
        return new AttackVelocityModulation (knobToTime (knob), tracking > 0 ? -amount : amount);
    }


    /**
     * Set the attack time and the velocity tracking of an envelope of the model.
     *
     * @param envelope The envelope, its attack time needs to be the one of the Kontakt envelope
     * @param intensity The intensity of the modulation of the attack by the velocity
     * @param isLinear True if the time is scaled instead of the value of the knob, which is the
     *            behavior of Kontakt 2
     */
    public static void apply (final IEnvelope envelope, final double intensity, final boolean isLinear)
    {
        final double attack = envelope.getAttackTime ();
        if (attack <= 0 || intensity == 0)
            return;

        final int endVelocity = intensity < 0 ? 127 : 1;
        final double centerTime = getModulatedTime (attack, intensity, isLinear, IEnvelope.TIME_TRACKING_VELOCITY_CENTER);
        final double endTime = getModulatedTime (attack, intensity, isLinear, endVelocity);
        // A shorter attack than 1 millisecond cannot be heard
        final double octaves = Math.log (Math.max (0.001, centerTime) / Math.max (0.001, endTime)) / Math.log (2);
        envelope.setAttackTime (centerTime);
        envelope.setTimeVelocityTracking (Math.clamp (octaves * IEnvelope.VELOCITIES_PER_HALF_TIME / (endVelocity - IEnvelope.TIME_TRACKING_VELOCITY_CENTER), -1, 1));
    }


    private static double getModulatedTime (final double attack, final double intensity, final boolean isLinear, final int velocity)
    {
        final double factor = cube (1 - Math.min (1, Math.abs (intensity)) * getDistance (intensity > 0, velocity));
        return isLinear ? attack * factor : knobToTime (timeToKnob (attack) * factor);
    }


    /**
     * Get the distance of a velocity from the one with the longest attack.
     *
     * @param isRising True if the attack is the longest one at the highest velocity
     * @param velocity The velocity
     * @return The distance in the range of [0..1]
     */
    private static double getDistance (final boolean isRising, final int velocity)
    {
        final double value = velocity / MAX_VELOCITY;
        return isRising ? 1 - value : value;
    }


    private static double timeToKnob (final double seconds)
    {
        return Math.log ((seconds * 1000.0 + KNOB_OFFSET) / KNOB_OFFSET);
    }


    private static double knobToTime (final double knob)
    {
        return KNOB_OFFSET * (Math.exp (knob) - 1) / 1000.0;
    }


    private static double cube (final double value)
    {
        return value * value * value;
    }
}
