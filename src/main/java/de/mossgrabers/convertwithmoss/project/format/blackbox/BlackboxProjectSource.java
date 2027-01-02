// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.blackbox;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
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
import de.mossgrabers.convertwithmoss.format.music1010.blackbox.BlackboxInstrumentReader;
import de.mossgrabers.convertwithmoss.project.core.AbstractProjectTask;
import de.mossgrabers.convertwithmoss.project.core.DawProjectContainer;
import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.ProjectInstrument;
import de.mossgrabers.convertwithmoss.project.format.bento.BentoFormat;
import de.mossgrabers.convertwithmoss.project.format.reaper.ReaperMediaFiles;
import de.mossgrabers.convertwithmoss.project.timeline.TimeUtils;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Converts a preset of the 1010music blackbox with its sequences and song sections into a
 * dawproject structure. Needs to be state-less. All positions and lengths are in beats (quarter
 * notes).
 *
 * @author Jürgen Moßgraber
 */
public class BlackboxProjectSource extends AbstractProjectTask<InfoSettingsUI> implements IProjectSource<InfoSettingsUI>
{
    private static final String FORMAT_NAME           = "1010music blackbox";
    private static final String ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";
    private static final double MAXIMUM_VOLUME        = gainToVolume (BentoFormat.MAXIMUM_GAIN);
    private static final int    BEATS_PER_BAR         = 4;


    /** The audio of a pad which plays a loop. */
    private static class Loop
    {
        String      name;
        File        sampleFile;
        AudioFormat audioFormat;
        /** The length in beats. */
        double      length;
        double      fileDuration;
        double      sampleStart;
        double      sampleDuration;
        double      transposition;
        boolean     isLooped;
        /** True if it is started by a section. */
        boolean     isUsed;
        boolean     isGated;
    }


    /** A track, which contains one pad or all pads with a single sample. */
    private static class TrackInfo
    {
        Track                   track;
        /** The loop, null if the track contains notes. */
        Loop                    loop;
        /** True if the pads are mapped to notes. */
        boolean                 isKit;
        /** True if the track can only play one note at a time. */
        boolean                 isMonophonic;
        /** Notes of a monophonic track which cannot be heard. */
        final Set<SequenceNote> silentNotes = Collections.newSetFromMap (new IdentityHashMap<> ());
    }


    /**
     * A note of a sequence.
     *
     * @param pad The index of the pad
     * @param pitch The MIDI note
     * @param start The start in beats
     * @param length The length in beats
     * @param velocity The velocity in the range of [0..1]
     */
    private record SequenceNote (int pad, int pitch, double start, double length, double velocity)
    {
        // Intentionally empty
    }


    /** A sequence. It can contain the notes of all pads. */
    private static class Sequence
    {
        String                   name;
        double                   length;
        boolean                  isUsed;
        final List<SequenceNote> notes = new ArrayList<> ();
    }


    /** A section of the song. */
    private static class Section
    {
        String               name;
        double               length;
        final List<Sequence> sequences = new ArrayList<> ();
        /** The loops which are played for the full section. */
        final List<Loop>     loops     = new ArrayList<> ();
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BlackboxProjectSource (final INotifier notifier)
    {
        super (FORMAT_NAME, "Blackbox", notifier, new InfoSettingsUI (FORMAT_NAME, "IDS_SELECT_BLACKBOX_PRESET_FILE"), ".xml");
    }


    /**
     * {@inheritDoc}
     *
     * All presets have the same file name, the name of the project is the name of its folder.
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
        // All other XML files on the memory card are no presets
        return BlackboxFormat.PRESET_FILE.equalsIgnoreCase (file.getName ());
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
        if (!this.isProjectFile (sourceFile))
        {
            this.notifier.logError ("IDS_BLACKBOX_NOT_A_PRESET_FILE", sourceFile.getName ());
            return null;
        }

        Referenceable.setAutoID (true);

        try (final FileInputStream in = new FileInputStream (sourceFile))
        {
            // There can be null bytes at the end of the file which get dropped by trim
            final Document document = XMLUtils.parseDocument (new InputSource (new StringReader (StreamUtils.readUtf8 (in).trim ())));
            return this.parseDocument (sourceFile, document);
        }
        catch (final SAXException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_COULD_NOT_READ_PROJECT", ex);
            return null;
        }
    }


    /**
     * Convert the preset.
     *
     * @param sourceFile The preset file
     * @param document The XML document to parse
     * @return The converted project, null if the file is not a supported preset
     * @throws IOException Could not create the project
     */
    private DawProjectContainer parseDocument (final File sourceFile, final Document document) throws IOException
    {
        final Element top = document.getDocumentElement ();
        final Element sessionElement = Music1010Tag.ROOT.equals (top.getNodeName ()) ? XMLUtils.getChildElementByName (top, Music1010Tag.SESSION) : null;
        if (sessionElement == null)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, top.getNodeName ());
            return null;
        }

        final String version = sessionElement.getAttribute (Music1010Tag.ATTR_VERSION);
        this.notifier.log ("IDS_NOTIFY_PROJECT_FILE_VERSION", FORMAT_NAME, version.isBlank () ? "?" : version);

        final Map<Integer, Element> pads = new TreeMap<> ();
        final Map<Integer, Element> sequenceElements = new TreeMap<> ();
        final Map<Integer, Element> sectionElements = new TreeMap<> ();
        final List<Element> assetElements = new ArrayList<> ();
        Element songElement = null;
        for (final Element cellElement: XMLUtils.getChildElementsByName (sessionElement, Music1010Tag.CELL))
        {
            final int row = XMLUtils.getIntegerAttribute (cellElement, Music1010Tag.ATTR_ROW, 0);
            final int column = XMLUtils.getIntegerAttribute (cellElement, Music1010Tag.ATTR_COLUMN, 0);
            final Integer index = Integer.valueOf (row * BlackboxFormat.COLUMNS + column);
            switch (cellElement.getAttribute (Music1010Tag.ATTR_TYPE))
            {
                case BlackboxFormat.CELL_PAD:
                    if (!cellElement.getAttribute (Music1010Tag.ATTR_FILENAME).isBlank ())
                        pads.put (index, cellElement);
                    break;
                case BlackboxFormat.CELL_SEQUENCE:
                    // There is a hidden 5th column, which would replace the next row
                    if (column < BlackboxFormat.COLUMNS)
                        sequenceElements.put (Integer.valueOf (getSequenceIndex (index.intValue (), XMLUtils.getIntegerAttribute (cellElement, BlackboxFormat.ATTR_LAYER, 0))), cellElement);
                    break;
                case BlackboxFormat.CELL_SECTION:
                    sectionElements.put (Integer.valueOf (row), cellElement);
                    break;
                case BlackboxFormat.CELL_ASSET:
                    assetElements.add (cellElement);
                    break;
                case BlackboxFormat.CELL_SONG:
                    songElement = cellElement;
                    break;
                default:
                    // The effects are not converted
                    break;
            }
        }
        final Element songParams = songElement == null ? document.createElement (Music1010Tag.PARAMS) : getParams (songElement);

        try (final IMediaFiles mediaFiles = new ReaperMediaFiles (); final DawProjectContainer dawProject = new DawProjectContainer (this.getProjectName (sourceFile), mediaFiles))
        {
            final Project project = dawProject.getProject ();
            project.application.name = FORMAT_NAME + " (converted with " + Functions.getMessage ("TITLE") + ")";
            project.application.version = version;
            dawProject.getMetadata ().title = dawProject.getName ();

            final double tempo = convertTransport (project, songParams);
            final Track masterTrack = createMasterTrack ();
            final Map<Integer, TrackInfo> tracks = this.convertPads (dawProject, sourceFile, pads, assetElements, masterTrack.channel, tempo);
            if (this.isCancelled ())
                return null;
            // All pads of a kit have the same track
            final Collection<TrackInfo> allTracks = tracks.values ().stream ().distinct ().toList ();
            for (final TrackInfo trackInfo: allTracks)
                project.structure.add (trackInfo.track);
            project.structure.add (masterTrack);

            final Map<Integer, Sequence> sequences = this.readSequences (sequenceElements, tracks);
            final List<Section> song = readSong (sectionElements, sequences, tracks, XMLUtils.getIntegerAttribute (songParams, BlackboxFormat.ATTR_SECTION_COUNT, 1));
            this.convertSections (project, mediaFiles, song, sequences.values (), tracks, allTracks);
            this.logSettings (pads, tracks, songParams);
            return dawProject;
        }
    }


    private static double convertTransport (final Project project, final Element songParams)
    {
        final double tempo = XMLUtils.getDoubleAttribute (songParams, Music1010Tag.ATTR_TEMPO, 120);
        project.transport = new Transport ();
        project.transport.tempo = Utility.createRealParameter (Unit.BPM, BentoFormat.MINIMUM_TEMPO, BentoFormat.MAXIMUM_TEMPO, tempo);
        // There is no time signature
        project.transport.timeSignature = new TimeSignatureParameter ();
        project.transport.timeSignature.numerator = Integer.valueOf (BEATS_PER_BAR);
        project.transport.timeSignature.denominator = Integer.valueOf (4);
        return tempo;
    }


    private static Track createMasterTrack ()
    {
        final Track masterTrack = new Track ();
        masterTrack.name = "Master";
        masterTrack.contentType = new ContentType []
        {
            ContentType.AUDIO
        };
        masterTrack.channel = new Channel ();
        masterTrack.channel.role = MixerRole.MASTER;
        masterTrack.channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, 1.0, 1.0);
        masterTrack.channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, 0.5);
        return masterTrack;
    }


    /**
     * Create the tracks. All pads with a single sample are combined to one drum kit, all others get
     * their own track.
     *
     * @param dawProject Where to add the instruments
     * @param sourceFile The preset file
     * @param pads The cells of the pads by their index
     * @param assetElements The samples of the multi-samples
     * @param masterChannel The channel of the master track
     * @param tempo The tempo
     * @return The tracks by the index of the pads
     */
    private Map<Integer, TrackInfo> convertPads (final DawProjectContainer dawProject, final File sourceFile, final Map<Integer, Element> pads, final List<Element> assetElements, final Channel masterChannel, final double tempo)
    {
        final File presetFolder = sourceFile.getAbsoluteFile ().getParentFile ();
        final BlackboxInstrumentReader reader = new BlackboxInstrumentReader (this.notifier, presetFolder, (name, groups) -> {
            final IMultisampleSource multisampleSource = new DefaultMultisampleSource (sourceFile, new String []
            {
                name
            }, name);
            multisampleSource.setGroups (groups);
            return multisampleSource;
        });

        final Map<Integer, TrackInfo> tracks = new TreeMap<> ();
        final List<Element> kitElements = new ArrayList<> ();
        final List<String> lostSounds = new ArrayList<> ();
        TrackInfo kit = null;
        for (final Map.Entry<Integer, Element> entry: pads.entrySet ())
        {
            if (this.isCancelled ())
                return tracks;

            final Element padElement = entry.getValue ();
            final Element params = getParams (padElement);
            final String path = padElement.getAttribute (Music1010Tag.ATTR_FILENAME).replace ('\\', '/');
            final int cellMode = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_CELL_MODE, BlackboxFormat.CELL_MODE_SAMPLE);
            final boolean isMultisample = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_MULTISAMPLE_MODE, 0) > 0;

            if (cellMode == BlackboxFormat.CELL_MODE_SAMPLE && !isMultisample)
            {
                if (kit == null)
                {
                    kit = new TrackInfo ();
                    kit.isKit = true;
                    kit.track = createTrack ("Kit", ContentType.NOTES, masterChannel);
                }
                kitElements.add (padElement);
                tracks.put (entry.getKey (), kit);
                continue;
            }

            final TrackInfo trackInfo = new TrackInfo ();
            if (cellMode == BlackboxFormat.CELL_MODE_CLIP)
            {
                trackInfo.loop = this.readLoop (path, params, presetFolder, tempo);
                if (trackInfo.loop == null)
                    continue;
                trackInfo.track = createTrack (trackInfo.loop.name, ContentType.AUDIO, masterChannel);
                applyMixer (trackInfo.track.channel, params, XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_GAIN, 0) / 1000.0);
            }
            else
            {
                trackInfo.track = createTrack (isMultisample ? new File (path).getName () : FileUtils.getNameWithoutType (new File (path)), ContentType.NOTES, masterChannel);
                if (isMultisample)
                    this.notifier.log ("IDS_NOTIFY_READING_INSTRUMENT", trackInfo.track.name);
                trackInfo.isMonophonic = isMultisample && XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_POLY_MODE, Music1010PolyMode.POLY_X) == 0;
                final Optional<IInstrumentSource> instrument = isMultisample ? reader.readMultisample (padElement, assetElements) : Optional.empty ();
                if (instrument.isEmpty () || instrument.get ().getMultisampleSource ().getGroups ().getFirst ().getSampleZones ().isEmpty ())
                {
                    lostSounds.add (trackInfo.track.name);
                    applyMixer (trackInfo.track.channel, params, XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_GAIN, 0) / 1000.0);
                }
                else
                {
                    // There are no tracks, therefore the settings of the pad are the ones of the
                    // mixer
                    final IInstrumentSource source = instrument.get ();
                    applyMixer (trackInfo.track.channel, params, source.getGain ());
                    source.setGain (0);
                    source.setPanning (0);
                    source.setMute (false);
                    source.setName (trackInfo.track.name);
                    dawProject.setInstrument (trackInfo.track, new ProjectInstrument (source, false));
                }
            }
            tracks.put (entry.getKey (), trackInfo);
        }

        if (kit != null)
        {
            this.notifier.log ("IDS_NOTIFY_READING_INSTRUMENT", kit.track.name);
            final IInstrumentSource source = reader.readKit (kitElements, kit.track.name);
            source.setName (kit.track.name);
            if (!source.getMultisampleSource ().getGroups ().getFirst ().getSampleZones ().isEmpty ())
                dawProject.setInstrument (kit.track, new ProjectInstrument (source, true));
        }
        if (!lostSounds.isEmpty ())
            this.notifier.logError ("IDS_BLACKBOX_SOUND_NOT_CONVERTED", String.join (", ", lostSounds));
        return tracks;
    }


    private static Track createTrack (final String name, final ContentType contentType, final Channel masterChannel)
    {
        final Track track = new Track ();
        track.name = name;
        track.contentType = new ContentType []
        {
            contentType
        };
        track.channel = new Channel ();
        track.channel.role = MixerRole.REGULAR;
        track.channel.destination = masterChannel;
        track.channel.volume = Utility.createRealParameter (Unit.LINEAR, 0.0, MAXIMUM_VOLUME, 1.0);
        track.channel.pan = Utility.createRealParameter (Unit.NORMALIZED, 0.0, 1.0, 0.5);
        track.channel.mute = new BoolParameter ();
        track.channel.mute.value = Boolean.FALSE;
        track.channel.solo = Boolean.FALSE;
        return track;
    }


    private static void applyMixer (final Channel channel, final Element params, final double gain)
    {
        channel.volume.value = Double.valueOf (Math.min (MAXIMUM_VOLUME, gainToVolume (gain)));
        final double panorama = Math.clamp (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_PANNING, 0) / 1000.0, -1, 1);
        channel.pan.value = Double.valueOf ((panorama + 1.0) / 2.0);
        channel.mute.value = Boolean.valueOf (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_MUTE, 0) > 0);
    }


    /**
     * Read the audio of a pad which plays a loop.
     *
     * @param path The path of the sample
     * @param params The parameters of the pad
     * @param presetFolder The folder of the preset
     * @param tempo The tempo of the preset
     * @return The loop, null if the sample could not be read
     */
    private Loop readLoop (final String path, final Element params, final File presetFolder, final double tempo)
    {
        // The paths are relative to the root of the memory card, which contains the folder
        // 'Presets' with a sub-folder for each preset
        final File presetsFolder = presetFolder.getParentFile ();
        final File sampleFile = BentoInstrumentReader.findSample (path, presetsFolder == null ? null : presetsFolder.getParentFile (), presetFolder);
        if (sampleFile == null)
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", path);
            return null;
        }

        final Loop loop = new Loop ();
        loop.name = FileUtils.getNameWithoutType (sampleFile);
        loop.sampleFile = sampleFile;
        final double frames;
        try
        {
            final AudioFileFormat fileFormat = AudioFileReaders.getAudioFileFormat (sampleFile);
            loop.audioFormat = fileFormat.getFormat ();
            frames = fileFormat.getFrameLength ();
        }
        catch (final UnsupportedAudioFileException | IOException _)
        {
            this.notifier.logError ("IDS_NOTIFY_UNKNOWN_AUDIO_FORMAT", sampleFile.getAbsolutePath ());
            return null;
        }

        final double sampleRate = loop.audioFormat.getSampleRate ();
        final double start = Math.max (0, XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SAMPLE_START, 0));
        final int sampleLength = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SAMPLE_LENGTH, 0);
        final double length = Math.min (sampleLength > 0 ? sampleLength : frames, frames - start);
        if (length <= 0 || sampleRate <= 0)
        {
            this.notifier.logError ("IDS_NOTIFY_NO_AUDIO_FILE_LENGTH", sampleFile.getAbsolutePath ());
            return null;
        }
        loop.fileDuration = frames / sampleRate;
        loop.sampleStart = start / sampleRate;
        loop.sampleDuration = length / sampleRate;
        loop.transposition = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_PITCH, 0) / 1000.0;
        loop.isLooped = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_LOOP_TRACK_LOOP_MODE, 1) > 0;
        loop.isGated = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, 0) == BlackboxFormat.TRIGGER_TYPE_GATE;

        if (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_REVERSE, 0) > 0)
            this.notifier.logError ("IDS_BENTO_REVERSE_NOT_CONVERTED", loop.name);

        final double playedBeats = loop.sampleDuration * tempo / 60.0;
        final int beatCount = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_BEAT_COUNT, 0);
        if (XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_SYNC_TYPE, 0) <= 0)
            loop.length = playedBeats;
        else if (beatCount > 0)
            loop.length = beatCount;
        else
        {
            loop.length = BentoFormat.estimateBeats (playedBeats);
            this.notifier.log ("IDS_BENTO_ESTIMATED_LOOP_LENGTH", loop.name, Integer.toString ((int) loop.length));
        }
        return loop;
    }


    private Map<Integer, Sequence> readSequences (final Map<Integer, Element> sequenceElements, final Map<Integer, TrackInfo> tracks)
    {
        final Map<Integer, Sequence> sequences = new TreeMap<> ();
        int lostNotes = 0;
        for (final Map.Entry<Integer, Element> entry: sequenceElements.entrySet ())
        {
            final Element params = getParams (entry.getValue ());
            final Element eventsElement = XMLUtils.getChildElementByName (entry.getValue (), Music1010Tag.SEQUENCE);
            if (eventsElement == null)
                continue;

            final Sequence sequence = new Sequence ();
            final int layer = entry.getKey ().intValue () % BlackboxFormat.SEQUENCE_LAYERS;
            sequence.name = "Seq " + (entry.getKey ().intValue () / BlackboxFormat.SEQUENCE_LAYERS + 1) + (layer == 0 ? "" : " " + (char) ('A' + layer));
            final int stepLengthIndex = XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_STEP_LENGTH, BentoFormat.STEP_LENGTH_16TH);
            if (!BentoFormat.isStepLength (stepLengthIndex))
            {
                this.notifier.logError ("IDS_BLACKBOX_UNKNOWN_STEP_LENGTH", sequence.name, Integer.toString (stepLengthIndex));
                continue;
            }
            final double stepLength = BentoFormat.getStepLength (stepLengthIndex);
            sequence.length = stepLength * Math.max (1, XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_STEP_COUNT, 16));
            final double ticksPerBeat = BentoFormat.getTicksPerBeat (params, stepLength);
            for (final Element event: XMLUtils.getChildElementsByName (eventsElement, Music1010Tag.SEQUENCE_EVENT))
            {
                if (!"note".equals (event.getAttribute (Music1010Tag.ATTR_TYPE)))
                    continue;
                final int pad = XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_PAD, 0) - BlackboxFormat.FIRST_PAD_CHANNEL;
                final double start = XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_START, 0) / ticksPerBeat;
                if (!tracks.containsKey (Integer.valueOf (pad)))
                {
                    lostNotes++;
                    continue;
                }
                if (start >= sequence.length)
                    continue;
                final double length = Math.max (1, XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_LENGTH, BentoFormat.TICKS_PER_STEP)) / ticksPerBeat;
                final double velocity = Math.clamp (XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_VELOCITY, 100), 1, 127) / 127.0;
                sequence.notes.add (new SequenceNote (pad, XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_PITCH, 0), start, length, velocity));
            }
            // An empty sequence can define the length of a section
            sequences.put (entry.getKey (), sequence);
        }
        if (lostNotes > 0)
            this.notifier.logError ("IDS_BLACKBOX_NOTES_WITHOUT_PAD", Integer.toString (lostNotes));
        return sequences;
    }


    /**
     * Read the sections of the song.
     *
     * @param sectionElements The sections by their index
     * @param sequences The sequences by their index
     * @param tracks The tracks by the index of the pads
     * @param sectionCount The number of used sections
     * @return The sections, empty if none of them plays a sequence or loop
     */
    private static List<Section> readSong (final Map<Integer, Element> sectionElements, final Map<Integer, Sequence> sequences, final Map<Integer, TrackInfo> tracks, final int sectionCount)
    {
        final List<Section> song = new ArrayList<> ();
        boolean hasContent = false;
        for (final Map.Entry<Integer, Element> entry: sectionElements.entrySet ())
        {
            if (entry.getKey ().intValue () >= sectionCount)
                break;
            final Element params = getParams (entry.getValue ());
            final Section section = new Section ();
            final String name = entry.getValue ().getAttribute (BlackboxFormat.ATTR_NAME);
            section.name = name.isBlank () ? "Section " + (entry.getKey ().intValue () + 1) : name;
            final Element eventsElement = XMLUtils.getChildElementByName (entry.getValue (), Music1010Tag.SEQUENCE);
            if (eventsElement != null)
                for (final Element event: XMLUtils.getChildElementsByName (eventsElement, Music1010Tag.SEQUENCE_EVENT))
                {
                    // Since firmware 3 all sequences and pads are listed
                    if (BlackboxFormat.EVENT_SCENE_ITEM.equals (event.getAttribute (Music1010Tag.ATTR_TYPE)) && XMLUtils.getIntegerAttribute (event, BlackboxFormat.ATTR_ITEM_ACTIVE, 0) <= 0)
                        continue;
                    final int index = XMLUtils.getIntegerAttribute (event, Music1010Tag.ATTR_EVENT_PAD, 0);
                    if (index >= BlackboxFormat.FIRST_PAD_CHANNEL)
                    {
                        final TrackInfo trackInfo = tracks.get (Integer.valueOf (index - BlackboxFormat.FIRST_PAD_CHANNEL));
                        if (trackInfo != null && trackInfo.loop != null && !section.loops.contains (trackInfo.loop))
                        {
                            trackInfo.loop.isUsed = true;
                            section.loops.add (trackInfo.loop);
                            hasContent = true;
                        }
                        continue;
                    }
                    final Sequence sequence = sequences.get (Integer.valueOf (getSequenceIndex (index, XMLUtils.getIntegerAttribute (event, BlackboxFormat.ATTR_ITEM_LAYER, 0))));
                    if (sequence != null && !section.sequences.contains (sequence))
                    {
                        sequence.isUsed = true;
                        section.sequences.add (sequence);
                        hasContent |= !sequence.notes.isEmpty ();
                    }
                }
            section.length = getSectionLength (params, section);
            song.add (section);
        }
        // Empty sections have no length
        song.removeIf (section -> section.length <= 0);
        return hasContent ? song : new ArrayList<> ();
    }


    /**
     * Get the length of a section. Since firmware 3 it is the length of the longest sequence or
     * loop multiplied with the number of repetitions, empty sequences count as well (tested on a
     * device). Before, it was a fixed number of bars.
     *
     * @param params The parameters of the section
     * @param section The section with its sequences and loops
     * @return The length in beats
     */
    private static double getSectionLength (final Element params, final Section section)
    {
        if (params.hasAttribute (BlackboxFormat.ATTR_REPEATS))
        {
            double longest = 0;
            for (final Sequence sequence: section.sequences)
                longest = Math.max (longest, sequence.length);
            for (final Loop loop: section.loops)
                longest = Math.max (longest, loop.length);
            return longest * Math.max (1, XMLUtils.getIntegerAttribute (params, BlackboxFormat.ATTR_REPEATS, 1));
        }
        final int bars = XMLUtils.getIntegerAttribute (params, BlackboxFormat.ATTR_SECTION_BARS, 0);
        return bars > 0 ? bars * BEATS_PER_BAR : Math.max (1, XMLUtils.getIntegerAttribute (params, BlackboxFormat.ATTR_SECTION_LENGTH, 32)) / 4.0;
    }


    private static int getSequenceIndex (final int position, final int layer)
    {
        return position * BlackboxFormat.SEQUENCE_LAYERS + Math.clamp (layer, 0, BlackboxFormat.SEQUENCE_LAYERS - 1);
    }


    /**
     * Create the scenes and the arrangement, in which the sections are played one after the other.
     *
     * @param project The project
     * @param mediaFiles Where to add the samples
     * @param song The sections
     * @param sequences All sequences
     * @param tracks The tracks by the index of the pads
     * @param allTracks All tracks
     */
    private void convertSections (final Project project, final IMediaFiles mediaFiles, final List<Section> song, final Collection<Sequence> sequences, final Map<Integer, TrackInfo> tracks, final Collection<TrackInfo> allTracks)
    {
        // Do not lose the sequences and loops which are not part of the song
        final List<Section> unused = createUnusedSections (sequences, tracks, allTracks);
        final List<Section> arrangement = song.isEmpty () ? unused : song;
        if (!song.isEmpty () && !unused.isEmpty ())
            this.notifier.log ("IDS_BENTO_UNUSED_SEQUENCES", Integer.toString (unused.size ()));
        final List<Section> scenes = new ArrayList<> (song);
        scenes.addAll (unused);

        final Map<File, String> samplePaths = new HashMap<> ();
        for (final Section section: scenes)
        {
            final Scene scene = new Scene ();
            scene.name = section.name;
            final Lanes lanes = new Lanes ();
            TimeUtils.setTimeUnit (lanes, true);
            scene.content = lanes;
            for (final TrackInfo trackInfo: allTracks)
            {
                final ClipSlot clipSlot = new ClipSlot ();
                clipSlot.track = trackInfo.track;
                clipSlot.hasStop = Boolean.TRUE;
                final List<Clip> clips = createClips (mediaFiles, samplePaths, section, tracks, trackInfo, 0);
                // There can only be 1 clip in a scene
                if (!clips.isEmpty ())
                    clipSlot.clip = clips.getFirst ();
                lanes.lanes.add (clipSlot);
            }
            project.scenes.add (scene);
        }

        for (final TrackInfo trackInfo: allTracks)
            if (!trackInfo.silentNotes.isEmpty ())
                this.notifier.log ("IDS_BENTO_SILENT_NOTES", trackInfo.track.name, Integer.toString (trackInfo.silentNotes.size ()));

        project.arrangement = new Arrangement ();
        project.arrangement.lanes = new Lanes ();
        TimeUtils.setTimeUnit (project.arrangement.lanes, true);
        if (!arrangement.isEmpty ())
        {
            project.arrangement.markers = new Markers ();
            TimeUtils.setTimeUnit (project.arrangement.markers, true);
            double position = 0;
            for (final Section section: arrangement)
            {
                project.arrangement.markers.markers.add (Utility.createMarker (position, section.name));
                position += section.length;
            }
        }
        for (final TrackInfo trackInfo: allTracks)
        {
            final Lanes trackLanes = new Lanes ();
            trackLanes.track = trackInfo.track;
            final Clips clips = new Clips ();
            trackLanes.lanes.add (clips);
            project.arrangement.lanes.lanes.add (trackLanes);
            double position = 0;
            for (final Section section: arrangement)
            {
                clips.clips.addAll (createClips (mediaFiles, samplePaths, section, tracks, trackInfo, position));
                position += section.length;
            }
        }
    }


    private static List<Section> createUnusedSections (final Collection<Sequence> sequences, final Map<Integer, TrackInfo> tracks, final Collection<TrackInfo> allTracks)
    {
        final List<Section> sections = new ArrayList<> ();
        for (final Sequence sequence: sequences)
            if (!sequence.isUsed && !sequence.notes.isEmpty ())
            {
                final Section section = new Section ();
                section.name = sequence.name;
                section.length = sequence.length;
                section.sequences.add (sequence);
                sections.add (section);
            }

        // The other loops of a preset are normally started with the pads and belong together
        final Section loopSection = new Section ();
        loopSection.name = "Loops";
        for (final TrackInfo trackInfo: allTracks)
        {
            if (trackInfo.loop == null || trackInfo.loop.isUsed || sequences.stream ().anyMatch (sequence -> sequence.notes.stream ().anyMatch (note -> tracks.get (Integer.valueOf (note.pad)) == trackInfo)))
                continue;
            loopSection.loops.add (trackInfo.loop);
            loopSection.length = Math.max (loopSection.length, trackInfo.loop.length);
        }
        if (!loopSection.loops.isEmpty ())
            sections.add (loopSection);
        return sections;
    }


    /**
     * Create the clips of a track for a section. The sequences are repeated until the end of the
     * section.
     *
     * @param mediaFiles Where to add the samples
     * @param samplePaths The already added samples
     * @param section The section
     * @param tracks The tracks by the index of the pads
     * @param trackInfo The track
     * @param position The position of the section
     * @return The clips
     */
    private static List<Clip> createClips (final IMediaFiles mediaFiles, final Map<File, String> samplePaths, final Section section, final Map<Integer, TrackInfo> tracks, final TrackInfo trackInfo, final double position)
    {
        if (section.loops.contains (trackInfo.loop))
            return List.of (createLoopClip (mediaFiles, samplePaths, trackInfo.loop, position, section.length));

        // Only keep the sequences which play a pad of the track
        final List<Sequence> sequences = section.sequences.stream ().filter (sequence -> sequence.notes.stream ().anyMatch (note -> tracks.get (Integer.valueOf (note.pad)) == trackInfo)).toList ();
        if (sequences.isEmpty ())
            return List.of ();
        if (trackInfo.loop != null)
            return createLoopClips (mediaFiles, samplePaths, section, sequences, tracks, trackInfo, position);

        // Keep a single sequence as a loop, otherwise combine all of them
        final double length = sequences.size () == 1 ? Math.min (sequences.getFirst ().length, section.length) : section.length;
        final Notes notes = new Notes ();
        // A monophonic pad only plays the last one of the notes which start at the same time. If
        // they are in different sequences, it is the one of the last sequence (tested on a
        // blackbox)
        final Map<Double, SequenceNote> monophonicNotes = new HashMap<> ();
        if (trackInfo.isMonophonic)
            for (final Sequence sequence: sequences)
                for (double offset = 0; offset < length; offset += sequence.length)
                    for (final SequenceNote sequenceNote: sequence.notes)
                        if (tracks.get (Integer.valueOf (sequenceNote.pad)) == trackInfo)
                            monophonicNotes.put (Double.valueOf (offset + sequenceNote.start), sequenceNote);
        for (final Sequence sequence: sequences)
            for (double offset = 0; offset < length; offset += sequence.length)
                for (final SequenceNote sequenceNote: sequence.notes)
                {
                    final double start = offset + sequenceNote.start;
                    if (start >= length || tracks.get (Integer.valueOf (sequenceNote.pad)) != trackInfo)
                        continue;
                    if (trackInfo.isMonophonic && monophonicNotes.get (Double.valueOf (start)) != sequenceNote)
                    {
                        trackInfo.silentNotes.add (sequenceNote);
                        continue;
                    }
                    final Note note = new Note ();
                    note.time = Double.valueOf (start);
                    note.duration = Double.valueOf (sequenceNote.length);
                    // A pad with a single sample ignores the pitch
                    note.key = Math.clamp (trackInfo.isKit ? BentoFormat.FIRST_PAD_NOTE + sequenceNote.pad : sequenceNote.pitch, 0, 127);
                    note.channel = trackInfo.isKit ? BentoFormat.DRUM_CHANNEL : 0;
                    note.velocity = Double.valueOf (sequenceNote.velocity);
                    notes.notes.add (note);
                }
        notes.notes.sort (Comparator.comparing ((final Note note) -> note.time).thenComparingInt (note -> note.key));
        if (trackInfo.isMonophonic)
            BentoFormat.removeOverlaps (notes);

        final Clip clip = Utility.createClip (notes, position, section.length);
        clip.name = sequences.size () == 1 ? sequences.getFirst ().name : section.name;
        clip.contentTimeUnit = TimeUnit.BEATS;
        clip.playStart = Double.valueOf (0);
        clip.loopStart = Double.valueOf (0);
        clip.loopEnd = Double.valueOf (length);
        return List.of (clip);
    }


    /**
     * Create the clips of a loop which is started by the notes of sequences. It is played until the
     * end of the note (gate), its next start or the end of the section.
     *
     * @param mediaFiles Where to add the samples
     * @param samplePaths The already added samples
     * @param section The section
     * @param sequences The sequences which start the loop
     * @param tracks The tracks by the index of the pads
     * @param trackInfo The track
     * @param position The position of the section
     * @return The clips
     */
    private static List<Clip> createLoopClips (final IMediaFiles mediaFiles, final Map<File, String> samplePaths, final Section section, final List<Sequence> sequences, final Map<Integer, TrackInfo> tracks, final TrackInfo trackInfo, final double position)
    {
        final Map<Double, Double> starts = new TreeMap<> ();
        for (final Sequence sequence: sequences)
            for (double offset = 0; offset < section.length; offset += sequence.length)
                for (final SequenceNote note: sequence.notes)
                    if (offset + note.start < section.length && tracks.get (Integer.valueOf (note.pad)) == trackInfo)
                        starts.put (Double.valueOf (offset + note.start), Double.valueOf (note.length));

        final List<Clip> clips = new ArrayList<> ();
        final List<Double> positions = new ArrayList<> (starts.keySet ());
        for (int i = 0; i < positions.size (); i++)
        {
            final double start = positions.get (i).doubleValue ();
            double duration = (i + 1 < positions.size () ? positions.get (i + 1).doubleValue () : section.length) - start;
            if (trackInfo.loop.isGated)
                duration = Math.min (duration, starts.get (positions.get (i)).doubleValue ());
            clips.add (createLoopClip (mediaFiles, samplePaths, trackInfo.loop, position + start, duration));
        }
        return clips;
    }


    private static Clip createLoopClip (final IMediaFiles mediaFiles, final Map<File, String> samplePaths, final Loop loop, final double position, final double duration)
    {
        final String path = samplePaths.computeIfAbsent (loop.sampleFile, file -> {
            final String uniquePath = UniqueName.create ("samples/" + file.getName (), samplePaths::containsValue);
            mediaFiles.add (uniquePath, file);
            return uniquePath;
        });
        final Audio audio = Utility.createAudio (path, (int) loop.audioFormat.getSampleRate (), loop.audioFormat.getChannels (), loop.fileDuration);
        audio.algorithm = "stretch";

        final Warps warps = new Warps ();
        warps.timeUnit = TimeUnit.BEATS;
        warps.contentTimeUnit = TimeUnit.SECONDS;
        warps.content = audio;
        warps.events.add (Utility.createWarp (0, 0));
        warps.events.add (Utility.createWarp (loop.fileDuration * loop.length / loop.sampleDuration, loop.fileDuration));

        final Clip clip = Utility.createClip (warps, position, loop.isLooped ? duration : Math.min (duration, loop.length));
        if (loop.transposition != 0)
        {
            final Points points = new Points ();
            points.unit = Unit.SEMITONES;
            points.target.expression = ExpressionType.TRANSPOSE;
            points.points.add (Utility.createPoint (0, loop.transposition, Interpolation.LINEAR));
            final Lanes lanes = new Lanes ();
            lanes.lanes.add (warps);
            lanes.lanes.add (points);
            clip.content = lanes;
        }
        clip.name = loop.name;
        clip.contentTimeUnit = TimeUnit.BEATS;
        // The warp always starts at the beginning of the file
        final double start = loop.sampleStart * loop.length / loop.sampleDuration;
        clip.playStart = Double.valueOf (start);
        if (loop.isLooped)
        {
            clip.loopStart = Double.valueOf (start);
            clip.loopEnd = Double.valueOf (start + loop.length);
        }
        return clip;
    }


    /**
     * Log the settings which cannot be converted.
     *
     * @param pads The cells of the pads
     * @param tracks The tracks by the index of the pads
     * @param songParams The settings of the song
     */
    private void logSettings (final Map<Integer, Element> pads, final Map<Integer, TrackInfo> tracks, final Element songParams)
    {
        final List<String> sends = new ArrayList<> ();
        final List<String> mutes = new ArrayList<> ();
        for (final Map.Entry<Integer, Element> entry: pads.entrySet ())
        {
            final Element params = getParams (entry.getValue ());
            final String name = FileUtils.getNameWithoutType (new File (entry.getValue ().getAttribute (Music1010Tag.ATTR_FILENAME).replace ('\\', '/')));
            if (XMLUtils.getIntegerAttribute (params, BlackboxFormat.ATTR_FX1_SEND, 0) > 0 || XMLUtils.getIntegerAttribute (params, BlackboxFormat.ATTR_FX2_SEND, 0) > 0)
                sends.add (name);
            final TrackInfo trackInfo = tracks.get (entry.getKey ());
            if (trackInfo != null && trackInfo.isKit && XMLUtils.getIntegerAttribute (params, Music1010Tag.ATTR_MUTE, 0) > 0)
                mutes.add (name);
        }
        if (!sends.isEmpty ())
            this.notifier.logError ("IDS_BLACKBOX_SENDS_NOT_CONVERTED", String.join (", ", sends));
        if (!mutes.isEmpty ())
            this.notifier.logError ("IDS_BLACKBOX_PAD_MUTE_NOT_CONVERTED", String.join (", ", mutes));

        final int swing = XMLUtils.getIntegerAttribute (songParams, Music1010Tag.ATTR_SWING, 50);
        if (swing != 50)
            this.notifier.logError ("IDS_BENTO_SWING_NOT_CONVERTED", Integer.toString (swing));
    }


    private static Element getParams (final Element element)
    {
        final Element params = XMLUtils.getChildElementByName (element, Music1010Tag.PARAMS);
        // All attributes have their default value if there are no parameters
        return params == null ? element.getOwnerDocument ().createElement (Music1010Tag.PARAMS) : params;
    }


    private static double gainToVolume (final double gain)
    {
        return gain <= BentoFormat.MINIMUM_GAIN ? 0 : Math.pow (10, gain / 20.0);
    }
}
