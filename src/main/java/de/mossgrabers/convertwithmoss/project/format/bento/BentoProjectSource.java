// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bento;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigInteger;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.UnsupportedAudioFileException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.bitwig.dawproject.Arrangement;
import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.ContentType;
import com.bitwig.dawproject.ExpressionType;
import com.bitwig.dawproject.Interpolation;
import com.bitwig.dawproject.MixerRole;
import com.bitwig.dawproject.Project;
import com.bitwig.dawproject.Referenceable;
import com.bitwig.dawproject.Scene;
import com.bitwig.dawproject.TimeSignatureParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Transport;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.device.BuiltinDevice;
import com.bitwig.dawproject.timeline.Audio;
import com.bitwig.dawproject.timeline.Clip;
import com.bitwig.dawproject.timeline.ClipSlot;
import com.bitwig.dawproject.timeline.Clips;
import com.bitwig.dawproject.timeline.Lanes;
import com.bitwig.dawproject.timeline.Markers;
import com.bitwig.dawproject.timeline.Note;
import com.bitwig.dawproject.timeline.Notes;
import com.bitwig.dawproject.timeline.Points;
import com.bitwig.dawproject.timeline.TimeUnit;
import com.bitwig.dawproject.timeline.Timeline;
import com.bitwig.dawproject.timeline.Warps;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.file.AudioFileReaders;
import de.mossgrabers.convertwithmoss.file.StreamUtils;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010PolyMode;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoInstrumentReader;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.HardwareDevice;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.reaper.ReaperMediaFiles;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Converts a 1010music Bento project file into a dawproject structure. Needs to be state-less. All
 * positions and lengths are in beats (quarter notes).
 *
 * @author Jürgen Moßgraber
 */
public class BentoProjectSource extends AbstractProjectTask<InfoSettingsUI> implements IProjectSource<InfoSettingsUI>
{
    private static final String FORMAT_NAME           = "1010music bento";
    private static final String ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";
    private static final double MAXIMUM_VOLUME        = Math.pow (10, BentoFormat.MAXIMUM_GAIN / 20.0);
    private static final int    UNITS_PER_BEAT        = 48;
    /** Use the longest sequence if it takes more beats until all sequences end at the same time. */
    private static final int    MAXIMUM_SCENE_LENGTH  = 1024;


    /** A sequence or a loop, which can be started in a scene. */
    private static class Slot
    {
        String              name;
        /** The length in beats. */
        double              length;
        /** The notes of a sequence. */
        final List<Element> events = new ArrayList<> ();
        double              ticksPerBeat;
        /** The settings of a loop. */
        Element             loopParams;
        File                sampleFile;
        AudioFormat         audioFormat;
        double              fileDuration;
        double              sampleStart;
        double              sampleDuration;
        boolean             isUsed;


        boolean hasContent ()
        {
            return !this.events.isEmpty () || this.sampleFile != null;
        }
    }


    /** A track and its sequences or loops. */
    private static class TrackInfo
    {
        String                   type;
        Track                    track;
        /** True if the track can only play one note at a time. */
        boolean                  isMonophonic;
        /** The slots by the value with which they are referenced in a scene, 1 is the first. */
        final Map<Integer, Slot> slots      = new TreeMap<> ();
        /** The track itself and additional tracks for loops which are played at the same time. */
        final List<TrackInfo>    tracks     = new ArrayList<> ();
        /** All loops, some of them might not be started by a scene. */
        final List<Slot>         otherSlots = new ArrayList<> ();
    }


    /** The content of a scene. */
    private static class SceneInfo
    {
        String                     name;
        int                        playCount = 1;
        double                     length    = 0;
        final Map<TrackInfo, Slot> slots     = new HashMap<> ();
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BentoProjectSource (final INotifier notifier)
    {
        super (FORMAT_NAME, "Bento", notifier, new InfoSettingsUI (FORMAT_NAME, "IDS_SELECT_BENTO_PROJECT_FILE"), ".xml");
    }


    /**
     * {@inheritDoc}
     *
     * All Bento projects have the same file name, the name of the project is the name of its
     * folder.
     */
    @Override
    public String getProjectName (final File sourceFile)
    {
        final File folder = sourceFile.getAbsoluteFile ().getParentFile ();
        return folder == null || folder.getName ().isBlank () ? IProjectSource.super.getProjectName (sourceFile) : folder.getName ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isProjectFile (final File file)
    {
        // All other XML files on the memory card are no projects
        return BentoFormat.PROJECT_FILE.equalsIgnoreCase (file.getName ());
    }


    /** {@inheritDoc} */
    @Override
    public File getProjectLocation (final File sourceFile)
    {
        final File folder = sourceFile.getAbsoluteFile ().getParentFile ();
        return folder == null ? sourceFile : folder;
    }


    /** {@inheritDoc} */
    @Override
    public DawProjectContainer read (final File sourceFile) throws IOException, ParseException
    {
        if (!BentoFormat.PROJECT_FILE.equalsIgnoreCase (sourceFile.getName ()))
        {
            this.notifier.logError ("IDS_BENTO_NOT_A_PROJECT_FILE", sourceFile.getName ());
            return null;
        }

        Referenceable.setAutoID (true);

        final Document document = this.loadXmlDocument (sourceFile);
        return document == null ? null : this.parseXMLFile (sourceFile, document);
    }


    private Document loadXmlDocument (final File sourceFile)
    {
        try (final FileInputStream in = new FileInputStream (sourceFile))
        {
            final String content = StreamUtils.readUtf8 (in);
            return XMLUtils.parseDocument (new InputSource (new StringReader (content)));
        }
        catch (final IOException | SAXException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_COULD_NOT_READ_PROJECT", ex);
            return null;
        }
    }


    /**
     * Load and parse the XML description file.
     *
     * @param sourceFile The project file
     * @param document The XML document to parse
     * @return The converted project, null if the file is not a supported Bento project
     * @throws IOException Could not parse the XML file
     */
    private DawProjectContainer parseXMLFile (final File sourceFile, final Document document) throws IOException
    {
        final Element top = document.getDocumentElement ();
        if (!Music1010Tag.ROOT.equals (top.getNodeName ()))
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, top.getNodeName ());
            return null;
        }

        final Element sessionElement = XMLUtils.getChildElementByName (top, Music1010Tag.SESSION);
        if (sessionElement == null)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, Music1010Tag.SESSION);
            return null;
        }
        final int version = XMLUtils.getIntegerAttribute (sessionElement, Music1010Tag.ATTR_VERSION, -1);
        if (version < 1 || version > BentoFormat.VERSION)
        {
            this.notifier.logError ("IDS_PROJECT_BENTO_WRONG_VERSION", version < 0 ? "'none'" : Integer.toString (version));
            return null;
        }

        this.notifier.log ("IDS_NOTIFY_PROJECT_FILE_VERSION", FORMAT_NAME, Integer.toString (version));

        Element masterElement = null;
        final List<Element> trackElements = new ArrayList<> ();
        for (final Element trackElement: XMLUtils.getChildElementsByName (sessionElement, Music1010Tag.TRACK))
            if (BentoFormat.TRACK_MASTER.equals (trackElement.getAttribute (Music1010Tag.ATTR_TYPE)))
                masterElement = trackElement;
            else
                trackElements.add (trackElement);
        // E.g. a patch file
        if (masterElement == null)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, BentoFormat.TRACK_MASTER);
            return null;
        }
        // The order in the file is not the one on the device, which is also used by the scenes
        trackElements.sort (Comparator.comparingInt (BentoProjectSource::getPosition));

        try (final IMediaFiles mediaFiles = new ReaperMediaFiles (); final DawProjectContainer dawProject = new DawProjectContainer (this.getProjectName (sourceFile), mediaFiles))
        {
            final Project project = dawProject.getProject ();
            project.application.name = "1010music Bento (converted with " + Functions.getMessage ("TITLE") + ")";
            project.application.version = Integer.toString (version);
            dawProject.getMetadata ().title = dawProject.getName ();

            final double tempo = convertTransport (project, getParams (masterElement));
            final Track masterTrack = this.convertMaster (getParams (masterElement));

            final Map<Integer, TrackInfo> tracks = new TreeMap<> ();
            for (final Element trackElement: trackElements)
            {
                if (this.isCancelled ())
                    return null;
                tracks.put (Integer.valueOf (getPosition (trackElement)), this.convertTrack (trackElement, masterTrack.channel, sourceFile, tempo));
            }
            final List<TrackInfo> allTracks = new ArrayList<> ();
            for (final TrackInfo trackInfo: tracks.values ())
                allTracks.addAll (trackInfo.tracks);
            for (final TrackInfo trackInfo: allTracks)
                project.structure.add (trackInfo.track);
            final List<String> lostInstruments = this.readInstruments (dawProject, sourceFile, trackElements, tracks);
            if (!lostInstruments.isEmpty ())
                this.notifier.logError ("IDS_BENTO_INSTRUMENT_NOT_CONVERTED", String.join (", ", lostInstruments));
            project.structure.add (masterTrack);

            this.convertScenes (project, mediaFiles, readScenes (masterElement, tracks), allTracks);
            this.logEffects (masterElement, trackElements);
            return dawProject;
        }
    }


    private static void addHardwareDevice (final DawProjectContainer dawProject, final Element trackElement, final Track track)
    {
        final Element params = getParams (trackElement);
        final String audioInput = BentoFormat.getAudioInput (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_INPUT, 0));
        // No notes are sent if the channel is 0
        final int midiChannel = Math.clamp (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_MIDI_OUTPUT_CHANNEL, 0), 0, 16);
        final String midiOutput = midiChannel == 0 ? BentoFormat.NO_MIDI_OUTPUT : BentoFormat.getMidiOutput (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_MIDI_OUTPUT_PORT, 0));
        final double gain = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_INPUT_GAIN, 0) / 1000.0;
        final HardwareDevice hardwareDevice = new HardwareDevice (true, midiOutput, midiChannel, "", audioInput, 0, gain, 1);
        final BuiltinDevice device = hardwareDevice.createDevice ();
        track.channel.devices = new ArrayList<> (List.of (device));
        dawProject.setHardwareDevice (device, hardwareDevice);
    }


    /**
     * Read the multi-samples and drum kits of the tracks.
     *
     * @param dawProject Where to add the instruments
     * @param sourceFile The project file
     * @param trackElements The tracks
     * @param tracks The converted tracks by their position
     * @return The names of the tracks which have a sound which cannot be converted
     */
    private List<String> readInstruments (final DawProjectContainer dawProject, final File sourceFile, final List<Element> trackElements, final Map<Integer, TrackInfo> tracks)
    {
        final File projectFolder = sourceFile.getAbsoluteFile ().getParentFile ();
        final BentoInstrumentReader reader = new BentoInstrumentReader (this.notifier, getRootFolder (projectFolder), projectFolder, (name, groups) -> {
            final IMultisampleSource multisampleSource = new DefaultMultisampleSource (sourceFile, new String []
            {
                name
            }, name);
            multisampleSource.setGroups (groups);
            return multisampleSource;
        });

        final List<String> lostInstruments = new ArrayList<> ();
        for (final Element trackElement: trackElements)
        {
            final TrackInfo trackInfo = tracks.get (Integer.valueOf (getPosition (trackElement)));
            if (BentoFormat.TRACK_LOOP.equals (trackInfo.type) || this.isCancelled ())
                continue;
            if (BentoFormat.TRACK_EXTERNAL.equals (trackInfo.type))
            {
                addHardwareDevice (dawProject, trackElement, trackInfo.track);
                continue;
            }
            if (!BentoInstrumentReader.isSupported (trackElement))
            {
                lostInstruments.add (trackInfo.track.name);
                continue;
            }
            this.notifier.log ("IDS_NOTIFY_READING_INSTRUMENT", trackInfo.track.name);
            final Optional<IInstrumentSource> instrument = reader.read (trackElement, trackInfo.track.name);
            if (instrument.isEmpty ())
                continue;
            instrument.get ().setName (trackInfo.track.name);
            // The state of the pad is not part of the mixer
            if (instrument.get ().isMute ())
                trackInfo.track.channel.mute.value = Boolean.TRUE;
            dawProject.setInstrument (trackInfo.track, new ProjectInstrument (instrument.get (), BentoInstrumentReader.isDrumKit (trackElement)));
        }
        return lostInstruments;
    }


    private static double convertTransport (final Project project, final Element masterParams)
    {
        final double tempo = XMLUtils.getDoubleAttribute (masterParams, Music1010Tag.ATTR_TEMPO, 120);
        project.transport = new Transport ();
        project.transport.tempo = Utility.createRealParameter (Unit.BPM, BentoFormat.MINIMUM_TEMPO, BentoFormat.MAXIMUM_TEMPO, tempo);
        // There is no time signature
        project.transport.timeSignature = new TimeSignatureParameter ();
        project.transport.timeSignature.numerator = Integer.valueOf (4);
        project.transport.timeSignature.denominator = Integer.valueOf (4);
        return tempo;
    }


    private Track convertMaster (final Element masterParams)
    {
        final Track masterTrack = new Track ();
        masterTrack.name = "Master";
        masterTrack.contentType = new ContentType []
        {
            ContentType.AUDIO
        };
        masterTrack.channel = new Channel ();
        masterTrack.channel.role = MixerRole.MASTER;
        // Same limit as for Reaper projects
        final int gain = XMLUtils.getIntegerAttribute (masterParams, Music1010Tag.ATTR_MASTER_GAIN, 0);
        if (gain > 0)
            this.notifier.logError ("IDS_NOTIFY_MASTER_VOLUME_TOO_HIGH");
        masterTrack.channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, gainToVolume (Math.min (0, gain)));
        masterTrack.channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, 0.5);
        return masterTrack;
    }


    /**
     * Convert the mixer settings of a track and read its sequences or loops.
     *
     * @param trackElement The track
     * @param masterChannel The channel of the master track
     * @param projectFile The project file
     * @param tempo The tempo
     * @return The track
     */
    private TrackInfo convertTrack (final Element trackElement, final Channel masterChannel, final File projectFile, final double tempo)
    {
        final TrackInfo trackInfo = new TrackInfo ();
        trackInfo.type = trackElement.getAttribute (Music1010Tag.ATTR_TYPE);
        trackInfo.track = createTrack (trackElement, masterChannel);
        trackInfo.tracks.add (trackInfo);
        if (BentoFormat.TRACK_LOOP.equals (trackInfo.type))
            assignLoops (trackElement, trackInfo, this.readLoops (trackElement, projectFile, tempo), masterChannel);
        else
        {
            trackInfo.isMonophonic = isMonophonic (trackElement);
            this.readSequences (trackElement, trackInfo);
        }
        return trackInfo;
    }


    private static Track createTrack (final Element trackElement, final Channel masterChannel)
    {
        final Element params = getParams (trackElement);
        final Track track = new Track ();
        final String name = params.getAttribute (Music1010Tag.ATTR_CELLNAME);
        track.name = name.isBlank () ? "Track " + (getPosition (trackElement) + 1) : name;
        track.contentType = new ContentType []
        {
            BentoFormat.TRACK_LOOP.equals (trackElement.getAttribute (Music1010Tag.ATTR_TYPE)) ? ContentType.AUDIO : ContentType.NOTES
        };

        track.channel = new Channel ();
        track.channel.role = MixerRole.REGULAR;
        track.channel.destination = masterChannel;
        track.channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, MAXIMUM_VOLUME, gainToVolume (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_GAIN, 0)));
        final double panorama = Math.clamp (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_PANNING, 0) / 1000.0, -1, 1);
        track.channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, (panorama + 1.0) / 2.0);
        track.channel.mute = new BoolParameter ();
        track.channel.mute.value = Boolean.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_MUTE, 0) > 0);
        track.channel.solo = Boolean.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_SOLO, 0) > 0);
        return track;
    }


    /**
     * Check if a multi-sample track can only play one note at a time. The pads of the other tracks
     * have their own setting and are independent of each other.
     *
     * @param trackElement The track element
     * @return True if it is monophonic
     */
    private static boolean isMonophonic (final Element trackElement)
    {
        if (!BentoFormat.TRACK_MULTI_SAMPLE.equals (trackElement.getAttribute (Music1010Tag.ATTR_TYPE)))
            return false;
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
            if (BentoInstrumentReader.CELL_INSTRUMENT.equals (cellElement.getAttribute (Music1010Tag.ATTR_TYPE)))
                return XMLUtils.getIntegerAttribute (getParams (cellElement), Music1010Tag.ATTR_POLY_MODE, Music1010PolyMode.POLY_X) == 0;
        return false;
    }


    /**
     * A monophonic track only plays the last note in the file of all notes which start at the same
     * time. This was compared with the audio which was recorded by the Bento.
     *
     * @param events The notes from which to remove the ones which cannot be heard
     * @return The number of the removed notes
     */
    private static int removeSilentNotes (final List<Element> events)
    {
        final Map<Integer, Element> lastEvents = new HashMap<> ();
        for (final Element event: events)
            lastEvents.put (Integer.valueOf (XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_START, 0)), event);
        final int size = events.size ();
        events.removeIf (event -> lastEvents.get (Integer.valueOf (XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_START, 0))) != event);
        return size - events.size ();
    }


    private void readSequences (final Element trackElement, final TrackInfo trackInfo)
    {
        int numberOfSilentNotes = 0;
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
        {
            if (!BentoFormat.CELL_SEQUENCE.equals (cellElement.getAttribute (Music1010Tag.ATTR_TYPE)))
                continue;

            final Element params = getParams (cellElement);
            final int position = getPosition (cellElement);
            final int stepLengthIndex = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_STEP_LENGTH, BentoFormat.STEP_LENGTH_16TH);
            final Slot slot = new Slot ();
            final String name = params.getAttribute (Music1010Tag.ATTR_CELLNAME);
            slot.name = name.isBlank () ? "Seq " + (position + 1) : name;
            if (!BentoFormat.isStepLength (stepLengthIndex))
            {
                this.notifier.logError ("IDS_BENTO_UNKNOWN_STEP_LENGTH", trackInfo.track.name, slot.name, Integer.toString (stepLengthIndex));
                continue;
            }
            final double stepLength = BentoFormat.getStepLength (stepLengthIndex);
            slot.ticksPerBeat = BentoFormat.getTicksPerBeat (params, stepLength);
            slot.length = stepLength * Math.max (1, XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_STEP_COUNT, 16));
            final Element sequenceElement = XMLUtils.getChildElementByName (cellElement, Music1010Tag.SEQUENCE);
            if (sequenceElement != null)
                for (final Element eventElement: XMLUtils.getChildElementsByName (sequenceElement, Music1010Tag.SEQUENCE_EVENT))
                    if ("note".equals (eventElement.getAttribute (Music1010Tag.ATTR_TYPE)))
                        slot.events.add (eventElement);
            if (trackInfo.isMonophonic)
                numberOfSilentNotes += removeSilentNotes (slot.events);
            trackInfo.slots.put (Integer.valueOf (position + 1), slot);
        }
        if (numberOfSilentNotes > 0)
            this.notifier.log ("IDS_BENTO_SILENT_NOTES", trackInfo.track.name, Integer.toString (numberOfSilentNotes));
    }


    /**
     * Read the loops. Each loop cell is followed by a cell with the sample.
     *
     * @param trackElement The track element
     * @param projectFile The project file
     * @param tempo The tempo of the project
     * @return The loops by their position
     */
    private Map<Integer, Slot> readLoops (final Element trackElement, final File projectFile, final double tempo)
    {
        final Map<Integer, Slot> loops = new TreeMap<> ();
        Element loopElement = null;
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
            switch (cellElement.getAttribute (Music1010Tag.ATTR_TYPE))
            {
                case BentoFormat.CELL_LOOP:
                    loopElement = cellElement;
                    break;

                case BentoFormat.CELL_SAMPLE:
                    if (loopElement == null)
                        break;
                    final int position = getPosition (loopElement);
                    final Slot slot = this.readLoop (getParams (loopElement), getParams (cellElement), projectFile, tempo);
                    loopElement = null;
                    if (slot != null)
                        loops.put (Integer.valueOf (position), slot);
                    break;

                default:
                    break;
            }
        return loops;
    }


    /**
     * Assign the loops to the slots which are started by the scenes. All loops of a group are
     * played at the same time. Therefore, the 2nd and all further loops are put on additional
     * tracks.
     *
     * @param trackElement The track element
     * @param trackInfo The track
     * @param loops The loops by their position
     * @param masterChannel The channel of the master track
     */
    private static void assignLoops (final Element trackElement, final TrackInfo trackInfo, final Map<Integer, Slot> loops, final Channel masterChannel)
    {
        trackInfo.otherSlots.addAll (loops.values ());

        final Map<Slot, TrackInfo> usedTracks = new HashMap<> ();
        for (final Map.Entry<Integer, Integer> group: readLoopGroups (trackElement).entrySet ())
        {
            final Set<TrackInfo> freeTracks = new LinkedHashSet<> (trackInfo.tracks);
            for (final Map.Entry<Integer, Slot> loop: loops.entrySet ())
            {
                if ((group.getValue ().intValue () & 1 << loop.getKey ().intValue ()) == 0)
                    continue;
                // Keep a loop on the same track if possible
                TrackInfo loopTrack = usedTracks.get (loop.getValue ());
                if (loopTrack == null || !freeTracks.contains (loopTrack))
                {
                    if (freeTracks.isEmpty ())
                    {
                        loopTrack = new TrackInfo ();
                        loopTrack.type = trackInfo.type;
                        loopTrack.track = createTrack (trackElement, masterChannel);
                        loopTrack.track.name += " (" + (trackInfo.tracks.size () + 1) + ")";
                        trackInfo.tracks.add (loopTrack);
                    }
                    else
                        loopTrack = freeTracks.iterator ().next ();
                    usedTracks.putIfAbsent (loop.getValue (), loopTrack);
                }
                freeTracks.remove (loopTrack);
                loopTrack.slots.put (group.getKey (), loop.getValue ());
            }
        }
    }


    /**
     * Read the loop groups.
     *
     * @param trackElement The track element
     * @return The loops of a group as a bit mask by the number with which the group is referenced
     *         in a scene
     */
    private static Map<Integer, Integer> readLoopGroups (final Element trackElement)
    {
        final Map<Integer, Integer> groups = new TreeMap<> ();
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
            if (BentoFormat.CELL_LOOP_GROUP.equals (cellElement.getAttribute (Music1010Tag.ATTR_TYPE)))
            {
                final Element params = getParams (cellElement);
                groups.put (Integer.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_LOOP_GROUP_INDEX, 0) + 1), Integer.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_LOOP_GROUP_MASK, 0)));
            }
        // Projects of older firmware versions have no groups
        if (groups.isEmpty ())
            for (int i = 0; i < BentoFormat.MAXIMUM_SLOTS; i++)
                groups.put (Integer.valueOf (i + 1), Integer.valueOf (1 << i));
        return groups;
    }


    private Slot readLoop (final Element loopParams, final Element sampleParams, final File projectFile, final double tempo)
    {
        final String path = sampleParams.getAttribute (Music1010Tag.ATTR_FILENAME);
        if (path.isBlank ())
            return null;
        final File sampleFile = findSample (path, projectFile);
        if (sampleFile == null)
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", path);
            return null;
        }

        final Slot slot = new Slot ();
        slot.loopParams = loopParams;
        slot.name = FileUtils.getNameWithoutType (sampleFile);

        final double frames;
        try
        {
            final AudioFileFormat fileFormat = AudioFileReaders.getAudioFileFormat (sampleFile);
            slot.audioFormat = fileFormat.getFormat ();
            frames = fileFormat.getFrameLength ();
        }
        catch (final UnsupportedAudioFileException | IOException _)
        {
            this.notifier.logError ("IDS_NOTIFY_UNKNOWN_AUDIO_FORMAT", sampleFile.getAbsolutePath ());
            return null;
        }

        final double sampleRate = slot.audioFormat.getSampleRate ();
        final double start = Math.max (0, XMLUtils.getIntegerAttribute (sampleParams, Music1010Tag.ATTR_SAMPLE_START, 0));
        final int sampleLength = XMLUtils.getIntegerAttribute (sampleParams, Music1010Tag.ATTR_SAMPLE_LENGTH, 0);
        final double length = Math.min (sampleLength > 0 ? sampleLength : frames, frames - start);
        if (length <= 0 || sampleRate <= 0)
        {
            this.notifier.logError ("IDS_NOTIFY_NO_AUDIO_FILE_LENGTH", sampleFile.getAbsolutePath ());
            return null;
        }
        slot.sampleFile = sampleFile;
        slot.fileDuration = frames / sampleRate;
        slot.sampleStart = start / sampleRate;
        slot.sampleDuration = length / sampleRate;

        if (XMLUtils.getIntegerAttribute (loopParams, Music1010Tag.ATTR_REVERSE, 0) > 0)
            this.notifier.logError ("IDS_BENTO_REVERSE_NOT_CONVERTED", slot.name);

        final boolean isSynced = XMLUtils.getIntegerAttribute (loopParams, Music1010Tag.ATTR_SYNC_TYPE, 0) > 0;
        final int beatCount = XMLUtils.getIntegerAttribute (loopParams, Music1010Tag.ATTR_BEAT_COUNT, 0);
        final int detectedLength = XMLUtils.getIntegerAttribute (loopParams, Music1010Tag.ATTR_CLIP_LENGTH, 0);
        final double playedBeats = slot.sampleDuration * tempo / 60.0;
        if (!isSynced)
            slot.length = playedBeats;
        else if (beatCount > 0)
            slot.length = beatCount;
        else if (detectedLength > 0)
            slot.length = detectedLength / (double) BentoFormat.LOOP_TICKS_PER_BEAT;
        else
        {
            slot.length = BentoFormat.estimateBeats (playedBeats);
            this.notifier.log ("IDS_BENTO_ESTIMATED_LOOP_LENGTH", slot.name, Integer.toString ((int) slot.length));
        }
        return slot;
    }


    /**
     * Find a sample. The paths are relative to the root of the memory card, which contains the
     * folder 'Projects' with a sub-folder for each project.
     *
     * @param path The path of the sample
     * @param projectFile The project file
     * @return The file or null if it does not exist
     */
    private static File findSample (final String path, final File projectFile)
    {
        final File projectFolder = projectFile.getAbsoluteFile ().getParentFile ();
        return BentoInstrumentReader.findSample (path, getRootFolder (projectFolder), projectFolder);
    }


    /**
     * Get the root folder of the memory card.
     *
     * @param projectFolder The folder of the project
     * @return The folder or null if there is none
     */
    private static File getRootFolder (final File projectFolder)
    {
        final File projectsFolder = projectFolder.getParentFile ();
        return projectsFolder == null ? null : projectsFolder.getParentFile ();
    }


    /**
     * Read the scenes. A scene is followed by one entry for each track.
     *
     * @param masterElement The master track, which contains the scenes
     * @param tracks The tracks by their position
     * @return The scenes in the order in which they are played
     */
    private static List<SceneInfo> readScenes (final Element masterElement, final Map<Integer, TrackInfo> tracks)
    {
        final Map<Integer, SceneInfo> scenes = new TreeMap<> ();
        SceneInfo scene = null;
        for (final Element cellElement: XMLUtils.getChildElementsByName (masterElement, Music1010Tag.CELL))
        {
            final Element params = getParams (cellElement);
            switch (cellElement.getAttribute (Music1010Tag.ATTR_TYPE))
            {
                case BentoFormat.CELL_SCENE:
                    scene = new SceneInfo ();
                    final int position = getPosition (cellElement);
                    final String name = params.getAttribute (Music1010Tag.ATTR_CELLNAME);
                    scene.name = name.isBlank () ? "Scene " + (position + 1) : name;
                    scene.playCount = Math.max (1, XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SCENE_PLAY_COUNT, 1));
                    scenes.put (Integer.valueOf (position), scene);
                    break;

                case BentoFormat.CELL_SCENE_ENTRY:
                    final TrackInfo trackInfo = tracks.get (Integer.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SCENE_TRACK_INDEX, -1)));
                    if (scene == null || trackInfo == null)
                        break;
                    // 0 means that the track has no sequence or loop group in the scene
                    final Integer slotNumber = Integer.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SCENE_SEQUENCE_INDEX, 0));
                    for (final TrackInfo track: trackInfo.tracks)
                    {
                        final Slot slot = track.slots.get (slotNumber);
                        if (slot != null)
                            addToScene (scene, track, slot);
                    }
                    break;

                default:
                    break;
            }
        }
        return new ArrayList<> (scenes.values ());
    }


    private static void addToScene (final SceneInfo scene, final TrackInfo trackInfo, final Slot slot)
    {
        slot.isUsed = true;
        scene.slots.put (trackInfo, slot);
        scene.length = getSceneLength (scene.slots.values ());
    }


    /**
     * A scene is played until all of its sequences and loops end at the same time.
     *
     * @param slots The sequences and loops
     * @return The length in beats
     */
    private static double getSceneLength (final Collection<Slot> slots)
    {
        double longest = 0;
        // All step lengths including the triplets are multiples of this unit
        long commonLength = 1;
        for (final Slot slot: slots)
        {
            longest = Math.max (longest, slot.length);
            final long length = Math.round (slot.length * UNITS_PER_BEAT);
            // Ignore samples which are not synchronized to the tempo
            if (length <= 0 || !isLooped (slot) || Math.abs (length - slot.length * UNITS_PER_BEAT) > 0.001)
                continue;
            commonLength = commonLength / BigInteger.valueOf (commonLength).gcd (BigInteger.valueOf (length)).longValue () * length;
            if (commonLength > MAXIMUM_SCENE_LENGTH * UNITS_PER_BEAT)
                return longest;
        }
        return Math.max (longest, commonLength / (double) UNITS_PER_BEAT);
    }


    /**
     * Create the scenes and the arrangement, in which the scenes are played one after the other.
     *
     * @param project The project
     * @param mediaFiles Where to add the samples
     * @param scenes The scenes of the Bento project
     * @param tracks All tracks
     */
    private void convertScenes (final Project project, final IMediaFiles mediaFiles, final List<SceneInfo> scenes, final Collection<TrackInfo> tracks)
    {
        final Map<File, String> samplePaths = new HashMap<> ();

        // Empty scenes have no length
        scenes.removeIf (scene -> scene.slots.isEmpty ());
        final List<SceneInfo> song = new ArrayList<> (scenes);

        // Do not lose the sequences and loops which are not part of a scene
        final List<SceneInfo> unusedScenes = createUnusedScenes (tracks);
        if (song.isEmpty ())
            song.addAll (unusedScenes);
        else if (!unusedScenes.isEmpty ())
            this.notifier.log ("IDS_BENTO_UNUSED_SEQUENCES", Integer.toString (unusedScenes.size ()));
        scenes.addAll (unusedScenes);

        for (final SceneInfo sceneInfo: scenes)
        {
            final Scene scene = new Scene ();
            scene.name = sceneInfo.name;
            final Lanes lanes = new Lanes ();
            TimeUtils.setTimeUnit (lanes, true);
            scene.content = lanes;
            for (final TrackInfo trackInfo: tracks)
            {
                final ClipSlot clipSlot = new ClipSlot ();
                clipSlot.track = trackInfo.track;
                clipSlot.hasStop = Boolean.TRUE;
                final Slot slot = sceneInfo.slots.get (trackInfo);
                if (slot != null && slot.hasContent ())
                    clipSlot.clip = createClip (mediaFiles, samplePaths, trackInfo, slot, 0, slot.length);
                lanes.lanes.add (clipSlot);
            }
            project.scenes.add (scene);
        }

        project.arrangement = new Arrangement ();
        project.arrangement.lanes = new Lanes ();
        TimeUtils.setTimeUnit (project.arrangement.lanes, true);
        project.arrangement.markers = new Markers ();
        TimeUtils.setTimeUnit (project.arrangement.markers, true);
        final Map<TrackInfo, Clips> trackClips = new HashMap<> ();
        for (final TrackInfo trackInfo: tracks)
        {
            final Lanes trackLanes = new Lanes ();
            trackLanes.track = trackInfo.track;
            final Clips clips = new Clips ();
            trackLanes.lanes.add (clips);
            project.arrangement.lanes.lanes.add (trackLanes);
            trackClips.put (trackInfo, clips);
        }

        double position = 0;
        for (final SceneInfo sceneInfo: song)
        {
            project.arrangement.markers.markers.add (Utility.createMarker (position, sceneInfo.name));
            for (final Map.Entry<TrackInfo, Slot> entry: sceneInfo.slots.entrySet ())
                if (entry.getValue ().hasContent ())
                    addSceneClips (mediaFiles, samplePaths, trackClips.get (entry.getKey ()).clips, entry.getKey (), entry.getValue (), position, sceneInfo);
            position += sceneInfo.length * sceneInfo.playCount;
        }
        // There must be at least 1 marker
        if (project.arrangement.markers.markers.isEmpty ())
            project.arrangement.markers = null;
    }


    private static void addSceneClips (final IMediaFiles mediaFiles, final Map<File, String> samplePaths, final List<Clip> clips, final TrackInfo trackInfo, final Slot slot, final double position, final SceneInfo scene)
    {
        if (isLooped (slot))
        {
            clips.add (createClip (mediaFiles, samplePaths, trackInfo, slot, position, scene.length * scene.playCount));
            return;
        }
        // A sample which is not looped is started again with each repetition of the scene
        for (int i = 0; i < scene.playCount; i++)
            clips.add (createClip (mediaFiles, samplePaths, trackInfo, slot, position + i * scene.length, slot.length));
    }


    private static boolean isLooped (final Slot slot)
    {
        return slot.loopParams == null || XMLUtils.getIntegerAttribute (slot.loopParams, Music1010Tag.ATTR_LOOP_TRACK_LOOP_MODE, 1) > 0;
    }


    private static List<SceneInfo> createUnusedScenes (final Collection<TrackInfo> tracks)
    {
        final List<SceneInfo> scenes = new ArrayList<> ();
        for (final TrackInfo trackInfo: tracks)
        {
            // Loops can be in several groups
            final Set<Slot> unusedSlots = new LinkedHashSet<> (trackInfo.slots.values ());
            unusedSlots.addAll (trackInfo.otherSlots);
            unusedSlots.removeIf (slot -> slot.isUsed || !slot.hasContent ());
            final List<Slot> slots = new ArrayList<> (unusedSlots);
            for (int i = 0; i < slots.size (); i++)
            {
                if (i == scenes.size ())
                {
                    final SceneInfo scene = new SceneInfo ();
                    scene.name = "Unused " + (i + 1);
                    scenes.add (scene);
                }
                addToScene (scenes.get (i), trackInfo, slots.get (i));
            }
        }
        return scenes;
    }


    private static Clip createClip (final IMediaFiles mediaFiles, final Map<File, String> samplePaths, final TrackInfo trackInfo, final Slot slot, final double position, final double duration)
    {
        final Clip clip = Utility.createClip (null, position, duration);
        clip.name = slot.name;
        clip.contentTimeUnit = TimeUnit.BEATS;
        clip.playStart = Double.valueOf (0);
        if (slot.sampleFile == null)
        {
            clip.content = createNotes (trackInfo, slot);
            clip.loopStart = Double.valueOf (0);
            clip.loopEnd = Double.valueOf (slot.length);
            return clip;
        }

        clip.content = createLoopContent (mediaFiles, samplePaths, slot);
        // The warp always starts at the beginning of the file
        final double start = slot.sampleStart * slot.length / slot.sampleDuration;
        clip.playStart = Double.valueOf (start);
        if (isLooped (slot))
        {
            clip.loopStart = Double.valueOf (start);
            clip.loopEnd = Double.valueOf (start + slot.length);
        }
        return clip;
    }


    private static Notes createNotes (final TrackInfo trackInfo, final Slot slot)
    {
        // The pads of these tracks do not have a pitch
        final boolean hasPads = BentoFormat.TRACK_ONE_SHOT.equals (trackInfo.type) || BentoFormat.TRACK_SLICER.equals (trackInfo.type);

        final Notes notes = new Notes ();
        for (final Element event: slot.events)
        {
            final Note note = new Note ();
            final double start = XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_START, 0) / slot.ticksPerBeat;
            if (start >= slot.length)
                continue;
            note.time = Double.valueOf (start);
            note.duration = Double.valueOf (Math.max (1, XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_LENGTH, BentoFormat.TICKS_PER_STEP)) / slot.ticksPerBeat);
            final int pitch = XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_PITCH, 0);
            final int pad = XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_PAD, 0);
            note.key = Math.clamp (hasPads ? BentoFormat.FIRST_PAD_NOTE + BentoFormat.swapPadRows (pad) + pitch : pitch, 0, 127);
            note.channel = hasPads ? BentoFormat.DRUM_CHANNEL : 0;
            note.velocity = Double.valueOf (Math.clamp (XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_VELOCITY, 100), 1, 127) / 127.0);
            notes.notes.add (note);
        }
        notes.notes.sort (Comparator.comparing ((final Note note) -> note.time).thenComparingInt (note -> note.key));
        if (trackInfo.isMonophonic)
            BentoFormat.removeOverlaps (notes);
        return notes;
    }


    private static Timeline createLoopContent (final IMediaFiles mediaFiles, final Map<File, String> samplePaths, final Slot slot)
    {
        final String path = samplePaths.computeIfAbsent (slot.sampleFile, file -> {
            final String uniquePath = UniqueName.create ("samples/" + file.getName (), samplePaths::containsValue);
            mediaFiles.add (uniquePath, file);
            return uniquePath;
        });
        final Audio audio = Utility.createAudio (path, (int) slot.audioFormat.getSampleRate (), slot.audioFormat.getChannels (), slot.fileDuration);
        audio.algorithm = "stretch";

        final Warps warps = new Warps ();
        warps.timeUnit = TimeUnit.BEATS;
        warps.contentTimeUnit = TimeUnit.SECONDS;
        warps.content = audio;
        warps.events.add (Utility.createWarp (0, 0));
        warps.events.add (Utility.createWarp (slot.fileDuration * slot.length / slot.sampleDuration, slot.fileDuration));

        final int gain = XMLUtils.getIntegerAttribute (slot.loopParams, Music1010Tag.ATTR_GAIN, 0);
        final int panorama = XMLUtils.getIntegerAttribute (slot.loopParams, Music1010Tag.ATTR_PANNING, 0);
        final int pitch = XMLUtils.getIntegerAttribute (slot.loopParams, Music1010Tag.ATTR_PITCH, 0);
        if (gain == 0 && panorama == 0 && pitch == 0)
            return warps;

        final Lanes lanes = new Lanes ();
        lanes.lanes.add (warps);
        if (gain != 0)
            lanes.lanes.add (createExpression (ExpressionType.GAIN, Unit.LINEAR, gainToVolume (gain)));
        if (panorama != 0)
            lanes.lanes.add (createExpression (ExpressionType.PAN, Unit.LINEAR, Math.clamp (panorama / 1000.0, -1, 1)));
        if (pitch != 0)
            lanes.lanes.add (createExpression (ExpressionType.TRANSPOSE, Unit.SEMITONES, pitch / 1000.0));
        return lanes;
    }


    private static Points createExpression (final ExpressionType type, final Unit unit, final double value)
    {
        final Points points = new Points ();
        points.unit = unit;
        points.target.expression = type;
        points.points.add (Utility.createPoint (0, value, Interpolation.LINEAR));
        return points;
    }


    /**
     * Log the settings which cannot be converted.
     *
     * @param masterElement The master track
     * @param trackElements The other tracks
     */
    private void logEffects (final Element masterElement, final List<Element> trackElements)
    {
        final Set<String> names = new HashSet<> ();
        final Set<String> mutedNames = new LinkedHashSet<> ();
        for (final Element trackElement: trackElements)
        {
            final Element params = getParams (trackElement);
            if (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_FX1_SEND, 0) > 0 || XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_TRACK_FX2_SEND, 0) > 0)
                names.add (params.getAttribute (Music1010Tag.ATTR_CELLNAME));
            for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
                if (XMLUtils.getIntegerAttribute (getParams (cellElement), Music1010Tag.ATTR_PAD_MUTE, 0) > 0)
                    mutedNames.add (params.getAttribute (Music1010Tag.ATTR_CELLNAME));
        }
        if (!mutedNames.isEmpty ())
            this.notifier.logError ("IDS_BENTO_PAD_MUTE_NOT_CONVERTED", String.join (", ", mutedNames));
        if (!names.isEmpty ())
            this.notifier.logError ("IDS_BENTO_SENDS_NOT_CONVERTED", String.join (", ", names.stream ().sorted ().toList ()));

        final int swing = XMLUtils.getIntegerAttribute (getParams (masterElement), Music1010Tag.ATTR_SWING, 50);
        if (swing != 50)
            this.notifier.logError ("IDS_BENTO_SWING_NOT_CONVERTED", Integer.toString (swing));
    }


    private static Element getParams (final Element element)
    {
        final Element params = XMLUtils.getChildElementByName (element, Music1010Tag.PARAMS);
        // All attributes have their default value if there are no parameters
        return params == null ? element.getOwnerDocument ().createElement (Music1010Tag.PARAMS) : params;
    }


    private static int getPosition (final Element element)
    {
        return XMLUtils.getIntegerAttribute (getParams (element), Music1010Tag.ATTR_POSITION, 0);
    }


    private static double gainToVolume (final int gain)
    {
        return gain <= BentoFormat.MINIMUM_GAIN * 1000 ? 0 : Math.pow (10, gain / 20000.0);
    }
}
