// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;


/**
 * A combination of the Korg DSM-1, which layers or splits up to 4 programs. The part which plays a
 * program is called timbre.
 *
 * @author Jürgen Moßgraber
 */
public class DSM1Combination
{
    /** The size of a combination. */
    public static final int     SIZE               = 78;

    private static final int    NAME_LENGTH        = 8;
    private static final int    OFFSET_TYPE        = 9;
    private static final int    OFFSET_TIMBRES     = 10;
    private static final int    TIMBRE_SIZE        = 17;

    private static final int    TYPE_SINGLE        = 0;
    private static final int    TYPE_MULTI         = 6;

    /**
     * The number of timbres for each type: single, split 2, layer 2, split 4, layer 4, split/layer,
     * multi and manual. The other ones are not used but contain values.
     */
    private static final int [] NUM_TIMBRES        =
    {
        1,
        2,
        2,
        4,
        4,
        4,
        4,
        4
    };

    private static final int    OCTAVE             = 4;
    private static final int    SEMITONE           = 5;
    private static final int    KEY_LOW            = 6;
    private static final int    VELOCITY_LOW       = 7;
    private static final int    KEY_HIGH           = 8;
    private static final int    VELOCITY_HIGH      = 9;
    private static final int    NUM_VOICES         = 10;
    private static final int    LEVEL              = 12;
    private static final int    VELOCITY_DIRECTION = 14;
    private static final int    TUNE               = 15;
    private static final int    PROGRAM            = 16;


    /**
     * A timbre of a combination.
     *
     * @param program The index of the program
     * @param transpose The transposition in semitones
     * @param tune The tuning in semitones
     * @param level The level in the range of 0..63
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param velocityLow The lowest velocity in the range of 1..127
     * @param velocityHigh The highest velocity in the range of 1..127
     * @param isVelocityInverted True if soft notes are louder
     */
    public record Timbre (int program, int transpose, double tune, int level, int keyLow, int keyHigh, int velocityLow, int velocityHigh, boolean isVelocityInverted)
    {
        /**
         * Apply the parameters to a zone to which the ones of the program are already applied.
         *
         * @param zone The zone
         * @return False if the zone cannot be played
         */
        public boolean apply (final ISampleZone zone)
        {
            // The transposition changes the note which is sent to the program, which also selects
            // another sound
            final int low = Math.max (this.keyLow, zone.getKeyLow () - this.transpose);
            final int high = Math.min (this.keyHigh, zone.getKeyHigh () - this.transpose);
            if (low > high || low > 127 || high < 0)
                return false;
            zone.setKeyLow (Math.max (0, low));
            zone.setKeyHigh (Math.min (127, high));

            // The root note can be outside of the MIDI notes
            final int root = zone.getKeyRoot () - this.transpose;
            final int limitedRoot = Math.clamp (root, 0, 127);
            zone.setKeyRoot (limitedRoot);
            zone.setTuning (zone.getTuning () + limitedRoot - root + this.tune);

            zone.setVelocityLow (this.velocityLow);
            zone.setVelocityHigh (this.velocityHigh);
            zone.setGain (zone.getGain () + DSS1MultiSound.levelToGain (this.level, 63));
            if (this.isVelocityInverted)
                zone.getAmplitudeVelocityModulator ().setDepth (-zone.getAmplitudeVelocityModulator ().getDepth ());
            return true;
        }


        private boolean isNeutral ()
        {
            return this.transpose == 0 && this.tune == 0 && this.level >= 63 && this.keyLow == 0 && this.keyHigh == 127 && this.velocityLow <= 1 && this.velocityHigh == 127 && !this.isVelocityInverted;
        }
    }


    private final String       name;
    private final int          type;
    private final List<Timbre> timbres = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param data The data which contains the combination
     * @param offset The offset of the combination
     */
    public DSM1Combination (final byte [] data, final int offset)
    {
        // Contains also the arrows of the display
        this.name = new String (data, offset, NAME_LENGTH, StandardCharsets.US_ASCII).replaceAll ("[^ -}]", " ").trim ();
        this.type = Math.min (data[offset + OFFSET_TYPE] & 0xFF, NUM_TIMBRES.length - 1);

        for (int i = 0; i < NUM_TIMBRES[this.type]; i++)
        {
            final int timbreOffset = offset + OFFSET_TIMBRES + i * TIMBRE_SIZE;
            final int level = data[timbreOffset + LEVEL] & 0x7F;
            if (data[timbreOffset + NUM_VOICES] == 0 || level == 0)
                continue;
            final int transpose = (data[timbreOffset + OCTAVE] - 5) * 12 + data[timbreOffset + SEMITONE] - 11;
            // The velocities are only stored in the range of 0..63
            final int velocityLow = Math.max (1, (data[timbreOffset + VELOCITY_LOW] & 0x3F) * 2);
            final int velocityHigh = (data[timbreOffset + VELOCITY_HIGH] & 0x3F) * 2 + 1;
            if (velocityLow <= velocityHigh)
                this.timbres.add (new Timbre (data[timbreOffset + PROGRAM] & 0x1F, transpose, (data[timbreOffset + TUNE] - 32) / 32.0, level, data[timbreOffset + KEY_LOW] & 0x7F, data[timbreOffset + KEY_HIGH] & 0x7F, velocityLow, velocityHigh, data[timbreOffset + VELOCITY_DIRECTION] == 0));
        }
    }


    /**
     * Get the name.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Test if the timbres are played on different MIDI channels.
     *
     * @return True if they are
     */
    public boolean isMulti ()
    {
        return this.type == TYPE_MULTI;
    }


    /**
     * Test if the combination sounds identical to its only program.
     *
     * @return True if it does
     */
    public boolean isSameAsProgram ()
    {
        return this.type == TYPE_SINGLE && this.timbres.size () == 1 && this.timbres.get (0).isNeutral ();
    }


    /**
     * Get the timbres which can be heard.
     *
     * @return The timbres
     */
    public List<Timbre> getTimbres ()
    {
        return this.timbres;
    }
}
