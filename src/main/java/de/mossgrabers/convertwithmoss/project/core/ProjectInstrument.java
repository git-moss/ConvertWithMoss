// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import com.bitwig.dawproject.device.Device;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.format.reaper.ReaSamplOmaticState;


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
    /**
     * Check if a device is the sampler of Reaper. Its samples are available as an instrument.
     *
     * @param device The device
     * @return True if it is
     */
    public static boolean isReaperSampler (final Device device)
    {
        return ReaSamplOmaticState.PLUGIN_ID.equals (device.deviceID);
    }
}
