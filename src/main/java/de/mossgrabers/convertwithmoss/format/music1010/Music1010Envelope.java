// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010;

import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.tools.XMLUtils;


/**
 * Conversion of the amplitude envelope of the Bento and blackbox. The times and curves were
 * measured on both devices with the values 100, 200, 280, 400, 500, 600, 800 and 1000. The times
 * are the maximum multiplied with the 3rd power of the value.
 *
 * @author Jürgen Moßgraber
 */
public class Music1010Envelope
{
    private static final double MAXIMUM_ATTACK = 9;
    private static final double MAXIMUM_DECAY  = 38;

    private static final double ATTACK_SLOPE   = -0.15;
    private static final double DECAY_SLOPE    = -0.54;


    /**
     * Private due to helper class.
     */
    private Music1010Envelope ()
    {
        // Intentionally empty
    }


    /**
     * Read the amplitude envelope.
     *
     * @param paramsElement The parameters of the sound
     * @param envelope The envelope to fill
     */
    public static void read (final Element paramsElement, final IEnvelope envelope)
    {
        envelope.setAttackTime (toSeconds (paramsElement, Music1010Tag.ATTR_AMPEG_ATTACK, MAXIMUM_ATTACK));
        envelope.setDecayTime (toSeconds (paramsElement, Music1010Tag.ATTR_AMPEG_DECAY, MAXIMUM_DECAY));
        envelope.setSustainLevel (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_AMPEG_SUSTAIN, 1) / 1000.0);
        envelope.setReleaseTime (toSeconds (paramsElement, Music1010Tag.ATTR_AMPEG_RELEASE, MAXIMUM_DECAY));
        envelope.setAttackSlope (ATTACK_SLOPE);
        envelope.setDecaySlope (DECAY_SLOPE);
        envelope.setReleaseSlope (DECAY_SLOPE);
    }


    /**
     * Write the amplitude envelope.
     *
     * @param paramsElement The parameters of the sound
     * @param envelope The envelope
     */
    public static void write (final Element paramsElement, final IEnvelope envelope)
    {
        final double sustain = envelope.getSustainLevel ();
        paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_ATTACK, toValue (envelope.getAttackTime (), MAXIMUM_ATTACK));
        paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_DECAY, toValue (Math.max (0, envelope.getHoldTime ()) + Math.max (0, envelope.getDecayTime ()), MAXIMUM_DECAY));
        paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_RELEASE, toValue (envelope.getReleaseTime (), MAXIMUM_DECAY));
        paramsElement.setAttribute (Music1010Tag.ATTR_AMPEG_SUSTAIN, Integer.toString (sustain < 0 ? 1000 : (int) Math.round (sustain * 1000.0)));
    }


    private static double toSeconds (final Element paramsElement, final String attributeName, final double maximum)
    {
        return maximum * Math.pow (Math.clamp (XMLUtils.getIntegerAttribute (paramsElement, attributeName, 0) / 1000.0, 0, 1), 3);
    }


    private static String toValue (final double seconds, final double maximum)
    {
        // The value is negative if it is not set
        return Integer.toString ((int) Math.round (1000 * Math.cbrt (Math.clamp (seconds, 0, maximum) / maximum)));
    }
}
