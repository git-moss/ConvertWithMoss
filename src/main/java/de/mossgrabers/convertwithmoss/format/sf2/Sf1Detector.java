// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.sf2;

import de.mossgrabers.convertwithmoss.core.INotifier;


/**
 * Detects recursively SoundFont 1 files in folders. Files must end with <i>.sbk</i>. SoundFont 1 is
 * the format of the Creative Sound Blaster AWE32. It has the same structure as a SoundFont 2 but
 * different units for most of the generators, therefore the file is read with the SoundFont 2 code
 * which converts the generators. Samples in the ROM of the sound card are not contained in the file
 * and their zones are skipped.
 *
 * @author Jürgen Moßgraber
 */
public class Sf1Detector extends Sf2Detector
{
    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Sf1Detector (final INotifier notifier)
    {
        super ("SoundFont 1", "Sf1", notifier, ".sbk");
    }
}
