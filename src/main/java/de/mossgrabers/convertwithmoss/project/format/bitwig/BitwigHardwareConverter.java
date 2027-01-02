// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Timeline;

import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigParameters;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;


/**
 * Converts the settings of the Bitwig devices 'HW Instrument' and 'HW FX'.
 *
 * @author Jürgen Moßgraber
 */
class BitwigHardwareConverter
{
    private static final String INPUT        = "IN_ROUTING";
    private static final String OUTPUT       = "OUT_ROUTING";
    private static final String MIDI_CHANNEL = "MIDI_CHANNEL";
    private static final String GAIN         = "GAIN";
    private static final String SEND_GAIN    = "OUT_GAIN";
    private static final String RETURN_GAIN  = "IN_GAIN";
    private static final String MIX          = "MIX";
    private static final String NOTE_EFFECTS = "NOTE_FX";
    private static final String EFFECTS      = "FX";

    private static final double MAXIMUM_GAIN = 24;


    /**
     * Private constructor since this is a utility class.
     */
    private BitwigHardwareConverter ()
    {
        // Intentionally empty
    }


    /**
     * Read the settings of a device.
     *
     * @param bitwigDevice The device
     * @return The settings, empty if it is another device
     */
    static Optional<HardwareDevice> read (final BitwigObject bitwigDevice)
    {
        final String deviceID = bitwigDevice.getString (BitwigTag.DEVICE_ID);
        final boolean isInstrument = HardwareDevice.INSTRUMENT_ID.equals (deviceID);
        if (!isInstrument && !HardwareDevice.EFFECT_ID.equals (deviceID))
            return Optional.empty ();

        final BitwigParameters parameters = new BitwigParameters (bitwigDevice, BitwigTag.DEVICE_CONTENTS);
        final String audioInput = getPort (parameters.get (INPUT), BitwigProjectTag.INPUT_ROUTING, BitwigProjectTag.INPUT_PORTS, BitwigProjectTag.AUDIO_PORT_NAME);
        if (isInstrument)
        {
            final String midiOutput = getPort (parameters.get (OUTPUT), BitwigProjectTag.OUTPUT_ROUTING, BitwigProjectTag.OUTPUT_MIDI_PORTS, BitwigProjectTag.MIDI_PORT_NAME);
            final BitwigObject channel = parameters.get (MIDI_CHANNEL);
            final int midiChannel = Math.clamp (channel == null ? 0 : channel.getInteger (BitwigProjectTag.VALUE_ENUM, 0), 0, 15) + 1;
            return Optional.of (new HardwareDevice (true, midiOutput, midiChannel, "", audioInput, 0, parameters.getDouble (GAIN, 0), 1));
        }
        final String audioOutput = getPort (parameters.get (OUTPUT), BitwigProjectTag.OUTPUT_ROUTING, BitwigProjectTag.OUTPUT_AUDIO_PORTS, BitwigProjectTag.AUDIO_PORT_NAME);
        return Optional.of (new HardwareDevice (false, "", 0, audioOutput, audioInput, parameters.getDouble (SEND_GAIN, 0), parameters.getDouble (RETURN_GAIN, 0), parameters.getDouble (MIX, 1)));
    }


    /**
     * Check if there are other devices inside of a HW Instrument.
     *
     * @param bitwigDevice The device
     * @return True if there is at least one
     */
    static boolean hasNestedDevices (final BitwigObject bitwigDevice)
    {
        final BitwigParameters parameters = new BitwigParameters (bitwigDevice, BitwigTag.DEVICE_CONTENTS);
        for (final String slotName: new String []
        {
            NOTE_EFFECTS,
            EFFECTS
        })
        {
            final BitwigObject slot = parameters.get (slotName);
            final BitwigObject chain = slot == null ? null : slot.getObject (BitwigProjectTag.SLOT_CHAIN);
            final BitwigObject devices = chain == null ? null : chain.getObject (BitwigTag.DRUM_PAD_CHAIN);
            if (devices != null && !devices.getObjects (BitwigTag.CHAIN_DEVICES).isEmpty ())
                return true;
        }
        return false;
    }


    /**
     * Get the name of a port. There is one for each computer or audio interface with which the
     * project was used.
     *
     * @param parameter The parameter which contains the port
     * @param routingID The ID of the field with the port
     * @param portsID The ID of the field with the list
     * @param nameID The ID of the field with the name
     * @return The names, empty if no port is selected
     */
    private static String getPort (final BitwigObject parameter, final int routingID, final int portsID, final int nameID)
    {
        final BitwigObject routing = parameter == null ? null : parameter.getObject (routingID);
        if (routing == null)
            return "";
        final List<BitwigObject> ports = routing.getObjects (portsID);
        return String.join (" / ", ports.stream ().map (port -> port.getString (nameID)).filter (name -> name != null && !name.isBlank ()).distinct ().toList ());
    }


    /**
     * Set the settings of a device. The ports are not set since they are not known.
     *
     * @param hardwareDevice The settings
     * @param noteChannel The MIDI channel of the notes (0 to 15), used if the channel is not set
     * @param bitwigDevice The Bitwig device
     */
    static void write (final HardwareDevice hardwareDevice, final int noteChannel, final BitwigObject bitwigDevice)
    {
        final BitwigParameters parameters = new BitwigParameters (bitwigDevice, BitwigTag.DEVICE_CONTENTS);
        if (hardwareDevice.isInstrument ())
        {
            parameters.get (MIDI_CHANNEL).set (BitwigProjectTag.VALUE_ENUM, Integer.valueOf (hardwareDevice.midiChannel () > 0 ? hardwareDevice.midiChannel () - 1 : noteChannel));
            parameters.setDouble (GAIN, limitGain (hardwareDevice.returnGain ()));
            return;
        }
        parameters.setDouble (SEND_GAIN, limitGain (hardwareDevice.sendGain ()));
        parameters.setDouble (RETURN_GAIN, limitGain (hardwareDevice.returnGain ()));
        parameters.setDouble (MIX, hardwareDevice.mix ());
    }


    /**
     * Find the MIDI channel of the first note of a track.
     *
     * @param project The project
     * @param track The track
     * @return The channel (0 to 15), 0 if there are no notes
     */
    static int findNoteChannel (final Project project, final Track track)
    {
        // There are no notes on effect channels without a track
        if (track == null)
            return 0;
        final List<Timeline> timelines = new ArrayList<> ();
        if (project.arrangement != null)
            timelines.add (project.arrangement.lanes);
        if (project.scenes != null)
            for (final Scene scene: project.scenes)
                timelines.add (scene.content);
        for (final Timeline timeline: timelines)
        {
            final int channel = findNoteChannel (timeline, null, track);
            if (channel >= 0)
                return channel;
        }
        return 0;
    }


    private static int findNoteChannel (final Timeline timeline, final Track parentTrack, final Track track)
    {
        if (timeline == null)
            return -1;
        final Track timelineTrack = timeline.track == null ? parentTrack : timeline.track;
        final List<Timeline> children = new ArrayList<> ();
        switch (timeline)
        {
            case final Notes notes:
                return timelineTrack != track || notes.notes.isEmpty () ? -1 : notes.notes.get (0).channel;
            case final Lanes lanes:
                children.addAll (lanes.lanes);
                break;
            case final Clips clips:
                for (final Clip clip: clips.clips)
                    children.add (clip.content);
                break;
            case final ClipSlot slot:
                if (slot.clip != null)
                    children.add (slot.clip.content);
                break;
            default:
                return -1;
        }
        for (final Timeline child: children)
        {
            final int channel = findNoteChannel (child, timelineTrack, track);
            if (channel >= 0)
                return channel;
        }
        return -1;
    }


    private static double limitGain (final double gain)
    {
        return Math.clamp (gain, -MAXIMUM_GAIN, MAXIMUM_GAIN);
    }
}
