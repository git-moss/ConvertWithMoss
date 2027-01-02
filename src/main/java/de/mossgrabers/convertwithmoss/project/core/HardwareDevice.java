// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.bitwig.dawproject.device.BuiltinDevice;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.DeviceRole;


/**
 * The settings of a device which plays an external instrument or sends the audio to an external
 * effect. A DAWproject can only store the name of such a device but not its settings. The ports are
 * only descriptions for the user since they have different names in each application.
 *
 * @param isInstrument True if an instrument is played via MIDI, false if it is an effect
 * @param midiOutput The description of the MIDI port to which the notes are sent, might be empty
 * @param midiChannel The MIDI channel (1 to 16), 0 if the channel of the notes is not changed
 * @param audioOutput The description of the output to which the audio is sent, might be empty
 * @param audioInput The description of the input which receives the audio, might be empty
 * @param sendGain The level of the audio which is sent in dB
 * @param returnGain The level of the received audio in dB
 * @param mix The amount of the received audio in the range of [0..1], the rest is the original one
 *
 * @author Jürgen Moßgraber
 */
public record HardwareDevice (boolean isInstrument, String midiOutput, int midiChannel, String audioOutput, String audioInput, double sendGain, double returnGain, double mix)
{
    /** The ID of the Bitwig device 'HW Instrument'. */
    public static final String INSTRUMENT_ID = "6a27aef7-bba5-4b0d-af98-7c192f84fbc2";
    /** The ID of the Bitwig device 'HW FX'. */
    public static final String EFFECT_ID = "29b93a99-eb3a-4b19-8c12-8b4391f5a1ea";

    private static final String INSTRUMENT_NAME = "HW Instrument";
    private static final String EFFECT_NAME = "HW FX";


    /**
     * Get the default settings if only the type of the device is known.
     *
     * @param device The device
     * @return The settings, empty if it is not a device for external hardware
     */
    static Optional<HardwareDevice> createDefault (final Device device)
    {
        final boolean isInstrument = INSTRUMENT_ID.equalsIgnoreCase (device.deviceID);
        if (!isInstrument && !EFFECT_ID.equalsIgnoreCase (device.deviceID))
            return Optional.empty ();
        return Optional.of (new HardwareDevice (isInstrument, "", 0, "", "", 0, 0, 1));
    }


    /**
     * Create the device for a DAWproject. It is identical to the one which is exported by Bitwig.
     *
     * @return The device
     */
    public BuiltinDevice createDevice ()
    {
        final BuiltinDevice device = new BuiltinDevice ();
        device.deviceID = this.isInstrument ? INSTRUMENT_ID : EFFECT_ID;
        device.deviceName = this.isInstrument ? INSTRUMENT_NAME : EFFECT_NAME;
        device.deviceRole = this.isInstrument ? DeviceRole.INSTRUMENT : DeviceRole.AUDIO_FX;
        device.name = device.deviceName;
        return device;
    }


    /**
     * Describe the original ports, so that the user can select them again.
     *
     * @param trackName The name of the track
     * @return The name of the track, followed by the ports if they are known
     */
    public String describePorts (final String trackName)
    {
        final List<String> ports = new ArrayList<> ();
        addPort (ports, "MIDI output", this.midiOutput);
        addPort (ports, "audio output", this.audioOutput);
        addPort (ports, "audio input", this.audioInput);
        return ports.isEmpty () ? trackName : trackName + " (" + String.join (", ", ports) + ")";
    }


    private static void addPort (final List<String> ports, final String type, final String name)
    {
        if (!name.isBlank ())
            ports.add (type + " '" + name + "'");
    }
}
