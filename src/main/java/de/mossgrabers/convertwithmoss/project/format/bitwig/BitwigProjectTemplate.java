// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import de.mossgrabers.convertwithmoss.format.bitwig.BitwigFile;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.tools.ui.Functions;


/**
 * The project which is used as the template for written projects. It was saved with Bitwig Studio
 * 6.1 and contains one object of each kind. These are removed from the project and copied to create
 * new ones, which ensures that all fields are set to the values which Bitwig expects.
 *
 * @author Jürgen Moßgraber
 */
class BitwigProjectTemplate
{
    private static final String             TEMPLATE       = "de/mossgrabers/convertwithmoss/templates/bitwig/Project.bwproject";
    private static final String             INFO_STRUCTURE = "structure";

    private final BitwigFile                file;
    private final BitwigObject              rootObject;
    private final BitwigObject              projectGroup;
    private final BitwigObject              transport;
    private final BitwigObject              group;
    private final BitwigObject              instrumentTrack;
    private final BitwigObject              audioTrack;
    private final BitwigObject              effectTrack;
    private final BitwigObject              noteClip;
    private final BitwigObject              noteLane;
    private final BitwigObject              note;
    private final BitwigObject              audioClip;
    private final BitwigObject              audioEvent;
    private final BitwigObject              valueLane;
    private final BitwigObject              switchLane;
    private final BitwigObject              midiLane;
    private final BitwigObject              automationClip;
    private final BitwigObject              tempoLane;
    private final BitwigObject              signatureLane;
    private final BitwigObject              marker;
    private final BitwigObject              send;
    private final BitwigObject              deviceEntry;
    private final BitwigObject              vst2Entry;
    private final BitwigObject              vst3Entry;
    private final BitwigObject              clapEntry;
    private final BitwigObject              drumMachineEntry;
    /** The entries of the Bitwig effects by the ID of their device. */
    private final Map<String, BitwigObject> effectEntries  = new HashMap<> ();
    private final BitwigObject              parameterLane;
    private final BitwigObject              enabledLane;
    private final BitwigObject              info;
    private final BitwigObject              infoGroup;
    private final BitwigObject              infoInstrument;
    private final BitwigObject              infoAudio;
    private final BitwigObject              infoEffect;
    private int                             numberOfScenes = 1;


    /**
     * Constructor.
     *
     * @throws IOException Could not load the template
     */
    BitwigProjectTemplate () throws IOException
    {
        this.file = new BitwigFile (Functions.rawFileFor (TEMPLATE));
        this.rootObject = this.file.getRootObject ();
        this.projectGroup = this.rootObject.getObject (BitwigProjectTag.PROJECT_GROUP);
        this.transport = this.rootObject.getObject (BitwigProjectTag.PROJECT_TRANSPORT);

        // The lists need to be empty in all copies
        this.group = removeFirst (this.projectGroup, BitwigProjectTag.GROUP_TRACKS);
        this.effectTrack = removeFirst (this.projectGroup, BitwigProjectTag.GROUP_EFFECTS);
        this.instrumentTrack = removeFirst (this.group, BitwigProjectTag.GROUP_TRACKS);
        this.audioTrack = removeFirst (this.group, BitwigProjectTag.GROUP_TRACKS);
        this.send = removeFirst (this.instrumentTrack.getObject (BitwigProjectTag.TRACK_MIXER), BitwigProjectTag.MIXER_SENDS);
        this.deviceEntry = removeFirst (this.instrumentTrack.getObject (BitwigProjectTag.TRACK_DEVICES), BitwigProjectTag.DEVICE_LIST);
        this.vst2Entry = removeFirst (this.instrumentTrack.getObject (BitwigProjectTag.TRACK_DEVICES), BitwigProjectTag.DEVICE_LIST);
        this.vst3Entry = removeFirst (this.instrumentTrack.getObject (BitwigProjectTag.TRACK_DEVICES), BitwigProjectTag.DEVICE_LIST);
        this.clapEntry = removeFirst (this.instrumentTrack.getObject (BitwigProjectTag.TRACK_DEVICES), BitwigProjectTag.DEVICE_LIST);
        this.drumMachineEntry = removeFirst (this.instrumentTrack.getObject (BitwigProjectTag.TRACK_DEVICES), BitwigProjectTag.DEVICE_LIST);
        final List<BitwigObject> effects = this.instrumentTrack.getObject (BitwigProjectTag.TRACK_DEVICES).getObjects (BitwigProjectTag.DEVICE_LIST);
        for (final BitwigObject effect: effects)
            this.effectEntries.put (effect.getObject (BitwigProjectTag.DEVICE).getString (BitwigTag.DEVICE_ID), effect);
        effects.clear ();

        this.noteClip = removeFirst (getArranger (this.instrumentTrack), BitwigProjectTag.EVENTS);
        this.noteLane = removeFirst (getContent (this.noteClip).getObject (BitwigProjectTag.CONTENT_LANES), BitwigProjectTag.LANES);
        this.note = removeFirst (this.noteLane, BitwigProjectTag.EVENTS);
        this.audioClip = removeFirst (getArranger (this.audioTrack), BitwigProjectTag.EVENTS);
        this.audioEvent = removeFirst (getContent (this.audioClip).getObject (BitwigProjectTag.CONTENT_LANES).getObjects (BitwigProjectTag.LANES).getFirst (), BitwigProjectTag.EVENTS);

        final BitwigObject automation = this.instrumentTrack.getObject (BitwigProjectTag.TRACK_AUTOMATION);
        this.valueLane = removeFirst (automation, BitwigProjectTag.AUTOMATION_LANES);
        this.switchLane = removeFirst (automation, BitwigProjectTag.AUTOMATION_LANES);
        this.midiLane = removeFirst (automation, BitwigProjectTag.AUTOMATION_LANES);
        final BitwigObject slot = this.midiLane.getObject (BitwigProjectTag.LANE_LAUNCHER).getObjects (BitwigProjectTag.SLOTS).getFirst ();
        this.automationClip = slot.getObject (BitwigProjectTag.SLOT_CLIP);
        slot.set (BitwigProjectTag.SLOT_CLIP, null);
        this.parameterLane = removeFirst (automation, BitwigProjectTag.AUTOMATION_LANES);
        this.enabledLane = removeFirst (automation, BitwigProjectTag.AUTOMATION_LANES);

        // These lanes are not copied since there is only one of them. They refer to the parameter
        final BitwigObject transportAutomation = this.transport.getObject (BitwigProjectTag.TRACK_AUTOMATION);
        final BitwigObject firstLane = removeFirst (transportAutomation, BitwigProjectTag.AUTOMATION_LANES);
        final BitwigObject secondLane = removeFirst (transportAutomation, BitwigProjectTag.AUTOMATION_LANES);
        final boolean isTempo = firstLane.getObject (BitwigProjectTag.LANE_TARGET).getObject (BitwigProjectTag.TARGET_PARAMETER) == this.transport.getObject (BitwigProjectTag.TEMPO);
        this.tempoLane = isTempo ? firstLane : secondLane;
        this.signatureLane = isTempo ? secondLane : firstLane;
        for (final BitwigObject user: this.transport.getUserObjects (BitwigProjectTag.TRACK_USERS))
            user.set (BitwigProjectTag.USER_LANE, null);

        this.marker = removeFirst (this.transport.getObject (BitwigProjectTag.TRANSPORT_MARKERS), BitwigProjectTag.EVENTS);

        this.info = new BitwigFile ((byte []) this.file.getMetadata ().get (INFO_STRUCTURE)).getRootObject ();
        final BitwigObject infoRoot = this.getInfoRoot ();
        this.infoGroup = removeFirst (infoRoot, BitwigProjectTag.INFO_TRACKS);
        this.infoInstrument = removeFirst (this.infoGroup, BitwigProjectTag.INFO_TRACKS);
        this.infoAudio = removeFirst (this.infoGroup, BitwigProjectTag.INFO_TRACKS);
        this.infoEffect = removeFirst (infoRoot, BitwigProjectTag.INFO_EFFECTS);
    }


    private static BitwigObject removeFirst (final BitwigObject object, final int listID)
    {
        return object.getObjects (listID).removeFirst ();
    }


    private static BitwigObject getArranger (final BitwigObject track)
    {
        return track.getObject (BitwigProjectTag.TRACK_CONTENT).getObject (BitwigProjectTag.CONTENT_ARRANGER);
    }


    /**
     * Get the object with the lanes of a clip.
     *
     * @param clip The clip
     * @return The object
     */
    static BitwigObject getContent (final BitwigObject clip)
    {
        return clip.getObject (BitwigProjectTag.CLIP_CONTENT).getObject (BitwigProjectTag.CONTENT);
    }


    private static List<BitwigObject> getScenes (final BitwigObject group)
    {
        return group.getObject (BitwigProjectTag.GROUP_LAUNCHER).getObject (BitwigProjectTag.LAUNCHER_SCENES).getObjects (BitwigProjectTag.SCENES);
    }


    private BitwigObject getInfoRoot ()
    {
        return this.info.getObject (BitwigProjectTag.INFO_ROOT);
    }


    /**
     * Get the project to write.
     *
     * @return The file
     */
    BitwigFile getFile ()
    {
        return this.file;
    }


    /**
     * Get the project.
     *
     * @return The project
     */
    BitwigObject getRootObject ()
    {
        return this.rootObject;
    }


    /**
     * Get the group which contains all tracks.
     *
     * @return The group
     */
    BitwigObject getProjectGroup ()
    {
        return this.projectGroup;
    }


    /**
     * Get the transport.
     *
     * @return The transport
     */
    BitwigObject getTransport ()
    {
        return this.transport;
    }


    /**
     * Set the number of scenes. Each track, group and automation lane contains an entry for each
     * scene. Therefore, this needs to be called before any of them is created.
     *
     * @param numberOfScenes The number of scenes, at least 1
     * @return The scenes of the project
     */
    List<BitwigObject> setNumberOfScenes (final int numberOfScenes)
    {
        this.numberOfScenes = numberOfScenes;
        final List<BitwigObject> scenes = getScenes (this.projectGroup);
        scenes.getFirst ().set (BitwigProjectTag.SCENE_NAME, "");
        scenes.getFirst ().set (BitwigProjectTag.SCENE_COLOR, new float [4]);
        this.fillList (scenes);
        this.fillList (this.transport.getObject (BitwigProjectTag.TRANSPORT_LAUNCHER).getObject (BitwigProjectTag.LAUNCHER_SCENES).getObjects (BitwigProjectTag.SCENES));
        this.fillSlots (this.projectGroup.getObject (BitwigProjectTag.GROUP_MASTER));
        return scenes;
    }


    private void fillList (final List<BitwigObject> list)
    {
        final BitwigObject first = list.getFirst ();
        while (list.size () < this.numberOfScenes)
            list.add (first.copy ());
    }


    private void fillSlots (final BitwigObject track)
    {
        this.fillList (track.getObject (BitwigProjectTag.TRACK_CONTENT).getObject (BitwigProjectTag.CONTENT_LAUNCHER).getObjects (BitwigProjectTag.SLOTS));
    }


    /**
     * Create a group without any tracks.
     *
     * @return The group
     */
    BitwigObject createGroup ()
    {
        final BitwigObject result = this.group.copy ();
        setUniqueIDs (result);
        setUniqueIDs (result.getObject (BitwigProjectTag.GROUP_MASTER));
        this.fillList (getScenes (result));
        this.fillSlots (result.getObject (BitwigProjectTag.GROUP_MASTER));
        return result;
    }


    /**
     * Create an instrument track.
     *
     * @return The track
     */
    BitwigObject createInstrumentTrack ()
    {
        return this.createTrack (this.instrumentTrack);
    }


    /**
     * Create an audio track.
     *
     * @return The track
     */
    BitwigObject createAudioTrack ()
    {
        return this.createTrack (this.audioTrack);
    }


    /**
     * Create an effect track.
     *
     * @return The track
     */
    BitwigObject createEffectTrack ()
    {
        return this.createTrack (this.effectTrack);
    }


    private BitwigObject createTrack (final BitwigObject track)
    {
        final BitwigObject result = track.copy ();
        setUniqueIDs (result);
        this.fillSlots (result);
        return result;
    }


    private static void setUniqueIDs (final BitwigObject track)
    {
        track.set (BitwigProjectTag.UNIQUE_ID, UUID.randomUUID ());
        track.set (BitwigProjectTag.TRACK_UNIQUE_ID, UUID.randomUUID ());
        final BitwigObject controls = track.getObject (BitwigProjectTag.TRACK_CONTROLS);
        if (controls != null)
            controls.set (BitwigProjectTag.UNIQUE_ID, UUID.randomUUID ());
    }


    /**
     * Create a clip without any notes.
     *
     * @return The clip
     */
    BitwigObject createNoteClip ()
    {
        return this.noteClip.copy ();
    }


    /**
     * Create a lane without any notes.
     *
     * @return The lane
     */
    BitwigObject createNoteLane ()
    {
        return this.noteLane.copy ();
    }


    /**
     * Create a note, which contains all expressions with 1 point.
     *
     * @return The note
     */
    BitwigObject createNote ()
    {
        return this.note.copy ();
    }


    /**
     * Create an audio clip which contains 1 empty lane.
     *
     * @return The clip
     */
    BitwigObject createAudioClip ()
    {
        return this.audioClip.copy ();
    }


    /**
     * Create an audio event, which contains the supported expressions with 1 point and 1 warp
     * marker.
     *
     * @return The event
     */
    BitwigObject createAudioEvent ()
    {
        return this.audioEvent.copy ();
    }


    /**
     * Create an automation lane for a parameter of the mixer, which contains 1 point.
     *
     * @param isSwitch True if the parameter can only be on or off
     * @return The lane
     */
    BitwigObject createMixerLane (final boolean isSwitch)
    {
        return this.createLane (isSwitch ? this.switchLane : this.valueLane);
    }


    /**
     * Create an automation lane for a device, which contains 1 point.
     *
     * @param isSwitch True for the on/off state of the device, otherwise for a parameter of a
     *            plug-in
     * @return The lane
     */
    BitwigObject createDeviceLane (final boolean isSwitch)
    {
        return this.createLane (isSwitch ? this.enabledLane : this.parameterLane);
    }


    /**
     * Create an automation lane for a MIDI controller, which contains 1 point.
     *
     * @return The lane
     */
    BitwigObject createMidiLane ()
    {
        return this.createLane (this.midiLane);
    }


    /**
     * Get the automation lane for the tempo, which contains 1 point.
     *
     * @return The lane
     */
    BitwigObject getTempoLane ()
    {
        this.fillList (this.tempoLane.getObject (BitwigProjectTag.LANE_LAUNCHER).getObjects (BitwigProjectTag.SLOTS));
        return this.tempoLane;
    }


    /**
     * Get the automation lane for the time signature, which contains 1 point.
     *
     * @return The lane
     */
    BitwigObject getSignatureLane ()
    {
        this.fillList (this.signatureLane.getObject (BitwigProjectTag.LANE_LAUNCHER).getObjects (BitwigProjectTag.SLOTS));
        return this.signatureLane;
    }


    /**
     * Create a launcher clip for an automation lane, which contains 1 point.
     *
     * @return The clip
     */
    BitwigObject createAutomationClip ()
    {
        return this.automationClip.copy ();
    }


    private BitwigObject createLane (final BitwigObject lane)
    {
        final BitwigObject result = lane.copy ();
        this.fillList (result.getObject (BitwigProjectTag.LANE_LAUNCHER).getObjects (BitwigProjectTag.SLOTS));
        return result;
    }


    /**
     * Create a marker.
     *
     * @return The marker
     */
    BitwigObject createMarker ()
    {
        return this.marker.copy ();
    }


    /**
     * Create a send.
     *
     * @param target The effect track
     * @return The send, which is disabled
     */
    BitwigObject createSend (final BitwigObject target)
    {
        final BitwigObject result = this.send.copy ();
        result.set (BitwigProjectTag.SEND_TARGET, target);
        result.set (BitwigProjectTag.SEND_IS_ENABLED, Boolean.FALSE);
        final BitwigObject level = result.getObject (BitwigProjectTag.SEND_LEVEL);
        level.set (BitwigProjectTag.PARAMETER_VALUE, Double.valueOf (0));
        level.set (BitwigProjectTag.PARAMETER_NAME, target.getString (BitwigProjectTag.TRACK_NAME));
        return result;
    }


    /**
     * Create an entry for the list of the devices of a track.
     *
     * @param device The device
     * @param name The name to display
     * @return The entry
     */
    BitwigObject createDeviceEntry (final BitwigObject device, final String name)
    {
        final BitwigObject result = this.deviceEntry.copy ();
        result.set (BitwigProjectTag.UNIQUE_ID, UUID.randomUUID ());
        result.set (BitwigProjectTag.DEVICE, device);
        result.set (BitwigProjectTag.DEVICE_ENTRY_NAME, name);
        return result;
    }


    /**
     * Create a Drum Machine, which contains 1 pad without a device and 1 choke.
     *
     * @return The device
     */
    BitwigObject createDrumMachine ()
    {
        return this.drumMachineEntry.copy ().getObject (BitwigProjectTag.DEVICE);
    }


    /**
     * Create an entry for the list of the devices of a track, which contains a Bitwig effect.
     *
     * @param deviceID The ID of the device, needs to be one of {@link BitwigEffectConverter}
     * @return The entry
     */
    BitwigObject createEffectEntry (final String deviceID)
    {
        final BitwigObject result = this.effectEntries.get (deviceID).copy ();
        result.set (BitwigProjectTag.UNIQUE_ID, UUID.randomUUID ());
        return result;
    }


    /**
     * Create an entry for the list of the devices of a track, which contains a plug-in.
     *
     * @param entryClassID The class of the entry
     * @return The entry
     */
    BitwigObject createPluginEntry (final int entryClassID)
    {
        final BitwigObject entry = switch (entryClassID)
        {
            case BitwigProjectTag.CLASS_ENTRY_VST2 -> this.vst2Entry;
            case BitwigProjectTag.CLASS_ENTRY_VST3 -> this.vst3Entry;
            default -> this.clapEntry;
        };
        final BitwigObject result = entry.copy ();
        result.set (BitwigProjectTag.UNIQUE_ID, UUID.randomUUID ());
        return result;
    }


    /**
     * Update the list of all tracks in the metadata, which Bitwig shows in its file browser.
     *
     * @throws IOException Could not write the list
     */
    void updateInfo () throws IOException
    {
        this.fillInfo (this.getInfoRoot (), this.projectGroup);
        this.file.getMetadata ().put (INFO_STRUCTURE, BitwigFile.toBlock (this.info));
    }


    private void fillInfo (final BitwigObject infoObject, final BitwigObject groupObject)
    {
        final List<BitwigObject> tracks = new ArrayList<> ();
        for (final BitwigObject track: groupObject.getObjects (BitwigProjectTag.GROUP_TRACKS))
        {
            final boolean isGroup = track.getClassID () == BitwigProjectTag.CLASS_GROUP;
            final BitwigObject infoTrack;
            if (isGroup)
            {
                infoTrack = this.infoGroup.copy ();
                this.fillInfo (infoTrack, track);
            }
            else
                infoTrack = switch (track.getInteger (BitwigProjectTag.TRACK_KIND, BitwigProjectTag.KIND_INSTRUMENT))
                {
                    case BitwigProjectTag.KIND_AUDIO -> this.infoAudio.copy ();
                    case BitwigProjectTag.KIND_HYBRID -> this.infoInstrument.copyAs (BitwigProjectTag.CLASS_INFO_HYBRID);
                    default -> this.infoInstrument.copy ();
                };
            infoTrack.set (BitwigProjectTag.INFO_NAME, track.getString (BitwigProjectTag.TRACK_NAME));
            tracks.add (infoTrack);
        }
        infoObject.set (BitwigProjectTag.INFO_TRACKS, tracks);

        final List<BitwigObject> effects = new ArrayList<> ();
        for (final BitwigObject track: groupObject.getObjects (BitwigProjectTag.GROUP_EFFECTS))
        {
            final BitwigObject infoTrack = this.infoEffect.copy ();
            infoTrack.set (BitwigProjectTag.INFO_NAME, track.getString (BitwigProjectTag.TRACK_NAME));
            effects.add (infoTrack);
        }
        infoObject.set (BitwigProjectTag.INFO_EFFECTS, effects);
        infoObject.getObject (BitwigProjectTag.INFO_MASTER).set (BitwigProjectTag.INFO_NAME, groupObject.getObject (BitwigProjectTag.GROUP_MASTER).getString (BitwigProjectTag.TRACK_NAME));
    }
}
