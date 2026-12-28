// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;


/**
 * The sound of a track. The mixer settings of the track are not included, they are part of its
 * channel.
 *
 * @param source The multi-sample and the settings of the instrument
 * @param isDrumKit True if each note plays another sample, which is not transposed (a drum kit with
 *            pads), false if it is a multi-sample
 *
 * @author Jürgen Moßgraber
 */
public record ProjectInstrument (IInstrumentSource source, boolean isDrumKit)
{
    // Intentionally empty
}
