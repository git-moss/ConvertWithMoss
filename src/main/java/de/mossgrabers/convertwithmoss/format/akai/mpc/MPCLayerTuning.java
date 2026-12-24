// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;


/**
 * The root note and tuning of a layer of a MPC key-group.
 *
 * @param rootNote The root note as a MIDI note in the range of [0..127]
 * @param tuning The tuning in semitones in the range of [-36..36]
 *
 * @author Jürgen Moßgraber
 */
public record MPCLayerTuning (int rootNote, double tuning)
{
    /** The maximum tuning of a layer in semitones up and down. */
    private static final double MAX_TUNING = 36.0;


    /**
     * Calculate the root note and tuning of a layer from a zone. The tuning of a layer is limited.
     * If the pitch follows the keyboard, the exceeding semitones can be stored by moving the root
     * note, which results in the same pitch. Reports an error if the tuning needs to be limited.
     *
     * @param zone The zone
     * @param notifier Where to report errors
     * @return The root note and tuning
     */
    public static MPCLayerTuning create (final ISampleZone zone, final INotifier notifier)
    {
        // Fall back to the lower key, if there is no root note
        final int keyRoot = zone.getKeyRoot () < 0 ? zone.getKeyLow () : zone.getKeyRoot ();
        int rootNote = Math.max (0, keyRoot);
        double tuning = zone.getTuning ();
        if (zone.getKeyTracking () != 0 && Math.abs (tuning) > MAX_TUNING)
        {
            final int exceedingSemitones = (int) (tuning > 0 ? Math.ceil (tuning - MAX_TUNING) : Math.floor (tuning + MAX_TUNING));
            final int movedRootNote = Math.clamp ((long) rootNote - exceedingSemitones, 0, 127);
            tuning -= rootNote - movedRootNote;
            rootNote = movedRootNote;
        }
        if (Math.abs (tuning) > MAX_TUNING)
        {
            notifier.logError ("IDS_MPC_TUNING_LIMITED", zone.getName (), Integer.toString ((int) MAX_TUNING));
            tuning = Math.clamp (tuning, -MAX_TUNING, MAX_TUNING);
        }
        return new MPCLayerTuning (rootNote, tuning);
    }
}
