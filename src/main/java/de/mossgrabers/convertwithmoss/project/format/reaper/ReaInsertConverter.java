// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;
import de.mossgrabers.convertwithmoss.project.timeline.Conversions;


/**
 * Converts the state of the plug-in ReaInsert, which is used for external instruments and effects.
 *
 * @author Jürgen Moßgraber
 */
public class ReaInsertConverter
{
    /** The ID of the plug-in. */
    public static final int    VST_ID            = 0x72656F69;
    /** The name of the plug-in. */
    public static final String PLUGIN_NAME       = "ReaInsert";

    private static final int   STATE_SIZE        = 56;
    private static final int   STATE_ID          = 0x0DDDEEEE;
    /** The number of bytes from the first output up to the flags. */
    private static final int   ROUTING_SIZE      = 24;
    private static final int   NONE              = -1;

    /** The delay is calculated from the latency of the audio device. */
    private static final int   FLAG_AUTO_LATENCY = 0x100000;
    /** The position of the 5 bits of the MIDI channel to which the notes are sent. */
    private static final int   SHIFT_CHANNEL     = 5;
    private static final int   MASK_CHANNEL      = 0x1F;


    /**
     * Private constructor since this is a utility class.
     */
    private ReaInsertConverter ()
    {
        // Intentionally empty
    }


    /**
     * Create the state of the plug-in. No ports are selected since they are not known.
     *
     * @param device The settings to convert
     * @return The state
     */
    static byte [] createState (final HardwareDevice device)
    {
        final ByteBuffer buffer = ByteBuffer.allocate (STATE_SIZE);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        buffer.putInt (STATE_ID);
        buffer.putInt (ROUTING_SIZE);
        // The left and right output and input followed by the MIDI device
        for (int i = 0; i < 5; i++)
            buffer.putInt (NONE);
        buffer.putInt (FLAG_AUTO_LATENCY | device.midiChannel () << SHIFT_CHANNEL);
        // The manual delay in seconds
        buffer.putDouble (0);
        buffer.putDouble (Conversions.dbToLinear (device.sendGain ()));
        buffer.putDouble (Conversions.dbToLinear (device.returnGain ()));
        return buffer.array ();
    }


    /**
     * Read the settings from the state of the plug-in. The delay is ignored since it depends on the
     * audio interface.
     *
     * @param state The state of the plug-in
     * @return The settings, null if the state has an unknown format
     */
    static HardwareDevice createDevice (final byte [] state)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (state);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        if (state.length < STATE_SIZE || buffer.getInt () != STATE_ID || buffer.getInt () != ROUTING_SIZE)
            return null;
        final String audioOutput = formatChannels (buffer.getInt (), buffer.getInt ());
        final String audioInput = formatChannels (buffer.getInt (), buffer.getInt ());
        final int midiDevice = buffer.getInt ();
        final int midiChannel = Math.min (buffer.getInt () >> SHIFT_CHANNEL & MASK_CHANNEL, 16);
        // The manual delay
        buffer.getDouble ();
        final double sendGain = linearToDb (buffer.getDouble ());
        final double returnGain = linearToDb (buffer.getDouble ());
        // The channel is also set if the port was not selected yet
        final boolean isInstrument = midiDevice != NONE || midiChannel > 0;
        return new HardwareDevice (isInstrument, midiDevice == NONE ? "" : "device " + midiDevice, midiChannel, audioOutput, audioInput, sendGain, returnGain, 1);
    }


    private static double linearToDb (final double value)
    {
        return value <= 0 ? Double.NEGATIVE_INFINITY : 20.0 * Math.log10 (value);
    }


    private static String formatChannels (final int left, final int right)
    {
        if (left < 0 && right < 0)
            return "";
        if (left < 0 || right < 0)
            return Integer.toString (Math.max (left, right) + 1);
        return left + 1 + "/" + (right + 1);
    }
}
