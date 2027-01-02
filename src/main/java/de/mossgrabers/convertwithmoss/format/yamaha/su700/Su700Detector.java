// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.su700;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultLfo;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Laws;
import de.mossgrabers.convertwithmoss.format.yamaha.su700.Su700Song.Track;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects the songs of the Yamaha SU700 sampler: in folders with its files (SONGCONT.DAT, *.SSQ and
 * *.SSP) and in floppy and hard disk images. The SU700 has no key ranges, each track plays one
 * sample. Therefore, each song becomes a kit with one key for each track. All samples which are not
 * used by a song become a further kit.
 *
 * @author Jürgen Moßgraber
 */
public class Su700Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String IDS_BROKEN_FILE  = "IDS_SU700_BROKEN_FILE";

    private static final int    NUM_KEYS         = 128;
    /** The key of the first sample (C1). */
    private static final int    FIRST_KEY        = 36;

    // The offsets of the settings of a track in a scene
    private static final int    LEVEL            = 0;
    private static final int    PANNING          = 2;
    private static final int    ATTACK           = 3;
    private static final int    RELEASE          = 4;
    private static final int    LFO_SPEED        = 9;
    private static final int    LFO_AMPLITUDE    = 10;
    private static final int    LFO_CUTOFF       = 11;
    private static final int    LFO_PITCH        = 12;
    private static final int    CUTOFF           = 17;
    private static final int    RESONANCE        = 18;

    private static final int    FILTER_LOW_PASS  = 0;
    private static final int    FILTER_BAND_PASS = 1;
    private static final int    FILTER_HIGH_PASS = 2;
    /** The filter is always active, a low-pass is completely open with these settings. */
    private static final int    OPEN_CUTOFF      = 127;
    private static final int    NO_RESONANCE     = 20;

    /** The change of the pitch (up and down) by one step of the depth of the LFO in cents. */
    private static final double LFO_PITCH_CENTS  = 9.375;
    /** The change of the cutoff (peak to peak) by one step of the depth of the LFO in cents. */
    private static final double LFO_CUTOFF_CENTS = 43.0;
    /** The change of the level (peak to peak) by one step of the depth of the LFO in dB. */
    private static final double LFO_AMPLITUDE_DB = 0.752;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Su700Detector (final INotifier notifier)
    {
        super ("Yamaha SU700", "SU700", notifier, new MetadataSettingsUI ("SU700"), ".ssq", ".ssp", ".img", ".ima", ".hds", ".hda", ".iso");
    }


    /** {@inheritDoc} */
    @Override
    protected Optional<List<File>> listFiles (final File folder, final String... endings)
    {
        final File [] children = folder.listFiles ();
        if (children == null)
            return Optional.empty ();
        Arrays.sort (children, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));

        final List<File> matchingFiles = new ArrayList<> ();
        // The songs and samples of a folder are processed as a whole
        if (Su700Volume.isVolumeFolder (folder))
            matchingFiles.add (folder);
        for (final File child: children)
        {
            if (this.isCancelled ())
                break;
            if (child.isDirectory ())
            {
                if (!Su700Volume.isSubFolder (child))
                    this.detect (child);
            }
            else if (!isSong (child) && !isSample (child) && this.matchesFileEnding (child))
                matchingFiles.add (child);
        }
        return Optional.of (matchingFiles);
    }


    /** {@inheritDoc} */
    @Override
    protected boolean matchesFileEnding (final File file)
    {
        return file.isDirectory () ? Su700Volume.isVolumeFolder (file) : super.matchesFileEnding (file);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            if (sourceFile.isDirectory ())
                return this.readVolume (sourceFile, Su700Volume.readFolder (sourceFile), null, this.createFolders (sourceFile));

            // A single song or sample
            if (isSong (sourceFile) || isSample (sourceFile))
            {
                File folder = sourceFile.getAbsoluteFile ().getParentFile ();
                if (Su700Volume.isSubFolder (folder))
                    folder = folder.getParentFile ();
                return this.readVolume (sourceFile, Su700Volume.readFolder (folder), Su700Volume.normalize (sourceFile.getName ()), this.createFolders (sourceFile));
            }

            return this.readDiskImage (sourceFile);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Read all songs of all volumes of a disk image.
     *
     * @param sourceFile The disk image
     * @return The multi-samples
     * @throws IOException Could not read the disk image
     */
    private List<IMultisampleSource> readDiskImage (final File sourceFile) throws IOException
    {
        final String imageName = FileUtils.getNameWithoutType (sourceFile);
        final List<Su700Volume> volumes = Su700Volume.readDiskImage (sourceFile, imageName, this.notifier);
        if (volumes.isEmpty ())
        {
            this.notifier.logError ("IDS_SU700_NOT_A_DISK_IMAGE", sourceFile.getName ());
            return Collections.emptyList ();
        }

        // Only divide the folder of the image if there are several volumes or partitions
        final Set<String> partitionNames = new HashSet<> ();
        for (final Su700Volume volume: volumes)
            partitionNames.add (volume.getPartitionName ());
        final List<IMultisampleSource> results = new ArrayList<> ();
        for (final Su700Volume volume: volumes)
        {
            if (this.isCancelled ())
                break;
            final List<String> names = new ArrayList<> ();
            if (volumes.size () > 1)
                names.add (volume.getName ());
            if (partitionNames.size () > 1)
                names.add (volume.getPartitionName ());
            names.add (imageName);
            results.addAll (this.readVolume (sourceFile, volume, null, this.createFolders (sourceFile, names.toArray (new String [names.size ()]))));
        }
        return results;
    }


    /**
     * Read the songs of a volume and the samples which are not used by any song.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume
     * @param onlyFile The name of the only song or sample to read, null to read all
     * @param folders The folders which contain the volume, the innermost first
     * @return The multi-samples
     */
    private List<IMultisampleSource> readVolume (final File sourceFile, final Su700Volume volume, final String onlyFile, final String [] folders)
    {
        if (volume.isDivided ())
            this.notifier.logError ("IDS_SU700_DIVIDED", volume.getName ());

        final Map<String, Optional<Su700Sample>> sampleCache = new HashMap<> ();
        final Set<String> usedSamples = new HashSet<> ();
        final List<IMultisampleSource> results = new ArrayList<> ();
        for (final Su700Song song: this.readSongs (volume))
        {
            if (this.isCancelled ())
                return results;
            final List<Track> tracks = song.getTracks ();
            for (final Track track: tracks)
                usedSamples.add (toFileName (track.getSampleName (), Su700Volume.ENDING_SAMPLE));
            if (onlyFile != null && !onlyFile.equals (toFileName (song.getName (), Su700Volume.ENDING_SONG)))
                continue;

            final IGroup group = new DefaultGroup (song.getName ());
            final int firstKey = getFirstKey (tracks.size ());
            // The keys do not depend on missing samples
            for (int i = 0; i < tracks.size (); i++)
            {
                final Optional<Su700Sample> sample = this.readSample (volume, tracks.get (i).getSampleName (), sampleCache);
                if (sample.isPresent ())
                    group.addSampleZone (createZone (song, tracks.get (i), sample.get (), firstKey + i));
            }
            if (group.getSampleZones ().isEmpty ())
                this.notifier.log ("IDS_SU700_EMPTY_SONG", song.getName ());
            else
                results.add (this.createSource (sourceFile, volume, song.getName (), group, folders));
        }

        this.readUnusedSamples (sourceFile, volume, onlyFile, folders, sampleCache, usedSamples, results);
        return results;
    }


    /**
     * Read the songs of a volume with the settings of their tracks. The names of the samples are
     * normally read from the list of the songs. A song which is not in the list contains them as
     * well.
     *
     * @param volume The volume
     * @return The songs
     */
    private List<Su700Song> readSongs (final Su700Volume volume)
    {
        final List<Su700Song> songs = new ArrayList<> ();
        try
        {
            final Optional<byte []> content = volume.readFile (Su700Volume.SONG_LIST);
            if (content.isPresent ())
                songs.addAll (Su700Song.readList (content.get ()));
        }
        catch (final IOException ex)
        {
            this.notifier.logError (IDS_BROKEN_FILE, Su700Volume.SONG_LIST, ex.getMessage ());
        }

        final Set<String> songFiles = new HashSet<> ();
        for (final Su700Song song: songs)
            songFiles.add (toFileName (song.getName (), Su700Volume.ENDING_SONG));
        for (final String songName: volume.getNames (Su700Volume.ENDING_SONG))
            if (songFiles.add (toFileName (songName, Su700Volume.ENDING_SONG)))
                songs.add (new Su700Song (songName));

        for (final Su700Song song: songs)
        {
            final String fileName = toFileName (song.getName (), Su700Volume.ENDING_SONG);
            try
            {
                final Optional<byte []> content = volume.readFile (fileName);
                if (content.isPresent ())
                    song.readSettings (content.get ());
                else
                    this.notifier.logError ("IDS_SU700_MISSING_SONG", fileName);
            }
            catch (final IOException ex)
            {
                this.notifier.logError (IDS_BROKEN_FILE, fileName, ex.getMessage ());
            }
        }
        return songs;
    }


    /**
     * Create one multi-sample with all samples which are not used by a song.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume
     * @param onlyFile The name of the only song or sample to read, null to read all
     * @param folders The folders which contain the volume, the innermost first
     * @param sampleCache The already read samples
     * @param usedSamples The names of the files of the used samples
     * @param results Where to add the multi-samples
     */
    private void readUnusedSamples (final File sourceFile, final Su700Volume volume, final String onlyFile, final String [] folders, final Map<String, Optional<Su700Sample>> sampleCache, final Set<String> usedSamples, final List<IMultisampleSource> results)
    {
        final List<String> sampleNames = new ArrayList<> ();
        for (final String sampleName: volume.getNames (Su700Volume.ENDING_SAMPLE))
        {
            final String fileName = toFileName (sampleName, Su700Volume.ENDING_SAMPLE);
            if (onlyFile == null ? !usedSamples.contains (fileName) : onlyFile.equals (fileName))
                sampleNames.add (sampleName);
        }

        for (int start = 0; start < sampleNames.size (); start += NUM_KEYS)
        {
            if (this.isCancelled ())
                return;
            final List<String> names = sampleNames.subList (start, Math.min (sampleNames.size (), start + NUM_KEYS));
            final String name = onlyFile == null ? volume.getName () + " Samples" + (start == 0 ? "" : " " + (start / NUM_KEYS + 1)) : names.get (0);
            final IGroup group = new DefaultGroup (name);
            int key = getFirstKey (names.size ());
            for (final String sampleName: names)
            {
                final Optional<Su700Sample> sample = this.readSample (volume, sampleName, sampleCache);
                if (sample.isEmpty ())
                    continue;
                group.addSampleZone (createZone (sampleName, sample.get (), key));
                key++;
            }
            if (!group.getSampleZones ().isEmpty ())
                results.add (this.createSource (sourceFile, volume, name, group, folders));
        }
    }


    /**
     * Read a sample. An error is logged if this is not possible.
     *
     * @param volume The volume
     * @param sampleName The name of the sample
     * @param sampleCache The already read samples
     * @return The sample, empty if it is missing or damaged
     */
    private Optional<Su700Sample> readSample (final Su700Volume volume, final String sampleName, final Map<String, Optional<Su700Sample>> sampleCache)
    {
        final String fileName = toFileName (sampleName, Su700Volume.ENDING_SAMPLE);
        return sampleCache.computeIfAbsent (fileName, _ -> {
            try
            {
                final Optional<byte []> content = volume.readFile (fileName);
                if (content.isPresent ())
                    return Optional.of (new Su700Sample (content.get ()));
                this.notifier.logError ("IDS_SU700_MISSING_SAMPLE", fileName);
            }
            catch (final IOException ex)
            {
                this.notifier.logError (IDS_BROKEN_FILE, fileName, ex.getMessage ());
            }
            return Optional.empty ();
        });
    }


    /**
     * Create the zone of a sample without any settings.
     *
     * @param name The name to use if the sample has none
     * @param sample The sample
     * @param key The key on which to play the sample
     * @return The zone
     */
    private static ISampleZone createZone (final String name, final Su700Sample sample, final int key)
    {
        final String sampleName = sample.getName ();
        final ISampleZone zone = new DefaultSampleZone (sampleName.isEmpty () ? name : sampleName, key, key);
        zone.setKeyRoot (key);
        zone.setSampleData (sample.getSampleData ());
        zone.setStart (sample.getStart ());
        zone.setStop (sample.getEnd ());
        return zone;
    }


    /**
     * Create the zone of a track.
     *
     * @param song The song
     * @param track The track
     * @param sample The sample
     * @param key The key on which to play the sample
     * @return The zone
     */
    private static ISampleZone createZone (final Su700Song song, final Track track, final Su700Sample sample, final int key)
    {
        final ISampleZone zone = createZone (track.getSampleName (), sample, key);
        if (track.isLoop () && sample.getEnd () - sample.getStart () > 1)
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setStart (sample.getStart ());
            loop.setEnd (sample.getEnd () - 1);
            zone.addLoop (loop);
        }

        zone.setGain (Ex5Laws.volumeToDb (track.getSetting (LEVEL)));
        zone.setPanning (Math.clamp ((track.getSetting (PANNING) - 64) / 63.0, -1.0, 1.0));
        double tuning = Su700Laws.pitchToTuning (track.getPitch ());
        if (track.isPitchTracked () && track.getSampleTempo () > 0 && song.getTempo () > 0)
            tuning += 12.0 * Math.log (song.getTempo () / (double) track.getSampleTempo ()) / Math.log (2);
        zone.setTuning (tuning);

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        final int attack = track.getSetting (ATTACK);
        envelope.setAttackTime (attack == 0 ? 0 : Ex5Laws.attackToTime (attack));
        envelope.setSustainLevel (1);
        envelope.setReleaseTime (Su700Laws.releaseToTime (track.getSetting (RELEASE)));

        createFilter (zone, track);
        createLfo (zone, track);
        return zone;
    }


    /**
     * Create the filter of a zone.
     *
     * @param zone The zone
     * @param track The track
     */
    private static void createFilter (final ISampleZone zone, final Track track)
    {
        final int type = track.getFilterType ();
        final int cutoff = track.getSetting (CUTOFF);
        final int resonance = track.getSetting (RESONANCE);
        if (type == FILTER_LOW_PASS && cutoff == OPEN_CUTOFF && resonance < NO_RESONANCE && track.getSetting (LFO_CUTOFF) == 0)
            return;

        // The device always uses both of its filters in series
        final FilterType filterType = switch (type)
        {
            case FILTER_LOW_PASS -> FilterType.LOW_PASS;
            case FILTER_BAND_PASS -> FilterType.BAND_PASS;
            case FILTER_HIGH_PASS -> FilterType.HIGH_PASS;
            default -> FilterType.BAND_REJECTION;
        };
        final double frequency = Su700Laws.cutoffToFrequency (cutoff, resonance, type == FILTER_LOW_PASS, type == FILTER_HIGH_PASS);
        zone.setFilter (new DefaultFilter (filterType, 4, frequency, Su700Laws.resonanceToLevel (resonance)));
    }


    /**
     * Create the LFO of a zone. The amplitude and cutoff modulation only lower the level and the
     * cutoff, the model modulates up and down, therefore half of the range is used as the depth.
     *
     * @param zone The zone
     * @param track The track
     */
    private static void createLfo (final ISampleZone zone, final Track track)
    {
        final int amplitudeDepth = track.getSetting (LFO_AMPLITUDE);
        final int cutoffDepth = track.getSetting (LFO_CUTOFF);
        final int pitchDepth = track.getSetting (LFO_PITCH);
        final double rate = Su700Laws.lfoSpeedToRate (track.getSetting (LFO_SPEED));
        if (rate <= 0 || amplitudeDepth == 0 && cutoffDepth == 0 && pitchDepth == 0)
            return;

        final ILfo lfo = new DefaultLfo ();
        lfo.setWaveform (switch (track.getLfoWaveform ())
        {
            case 0 -> LfoWaveform.SAWTOOTH_DOWN;
            case 1 -> LfoWaveform.SAWTOOTH_UP;
            case 3 -> LfoWaveform.SQUARE;
            default -> LfoWaveform.TRIANGLE;
        });
        lfo.setRate (rate);
        lfo.setKeySync (true);

        if (pitchDepth > 0)
        {
            final ILfoModulator modulator = zone.getPitchLfoModulator ();
            modulator.setSource (lfo);
            modulator.setDepth (pitchDepth * LFO_PITCH_CENTS / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
        if (amplitudeDepth > 0)
        {
            final ILfoModulator modulator = zone.getAmplitudeLfoModulator ();
            modulator.setSource (lfo);
            modulator.setDepth (Math.min (1.0, amplitudeDepth * LFO_AMPLITUDE_DB / 2.0 / ILfoModulator.MAX_VOLUME_DEPTH));
        }
        final Optional<IFilter> filter = zone.getFilter ();
        if (cutoffDepth > 0 && filter.isPresent ())
        {
            final ILfoModulator modulator = filter.get ().getCutoffLfoModulator ();
            modulator.setSource (lfo);
            modulator.setDepth (cutoffDepth * LFO_CUTOFF_CENTS / 2.0 / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
    }


    /**
     * Create a multi-sample.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume
     * @param name The name of the multi-sample
     * @param group The group with all zones
     * @param folders The folders which contain the volume, the innermost first
     * @return The multi-sample
     */
    private IMultisampleSource createSource (final File sourceFile, final Su700Volume volume, final String name, final IGroup group, final String [] folders)
    {
        final String [] parts =
        {
            name,
            SafeFileNames.create (volume.getName ())
        };
        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, parts, name, new ArrayList<> (List.of (group)));
        final String [] subPath = new String [folders.length + 1];
        subPath[0] = name;
        System.arraycopy (folders, 0, subPath, 1, folders.length);
        multisampleSource.setSubPath (subPath);

        final IMetadata metadata = multisampleSource.getMetadata ();
        if (TagDetector.CATEGORY_UNKNOWN.equals (metadata.getCategory ()))
            metadata.setCategory (TagDetector.CATEGORY_LOOPS);
        return multisampleSource;
    }


    /**
     * Create the names of the folders which contain a volume: the given ones inside of the source
     * and the folders of the source below the selected source folder.
     *
     * @param sourceFile The source file or folder
     * @param names The names of the folders inside of the source, the innermost first
     * @return The names, the innermost first. The last one is the source folder
     */
    private String [] createFolders (final File sourceFile, final String... names)
    {
        final List<String> folders = new ArrayList<> ();
        // The selected folder itself is not reproduced
        if (sourceFile.equals (this.sourceFolder))
            folders.add (this.sourceFolder.getName ());
        else
        {
            for (final String name: names)
                folders.add (SafeFileNames.create (name));
            final File folder = sourceFile.isDirectory () ? sourceFile : sourceFile.getParentFile ();
            folders.addAll (Arrays.asList (AudioFileUtils.getFolderNames (AudioFileUtils.createPathParts (folder, this.sourceFolder, ""))));
        }
        return folders.toArray (new String [folders.size ()]);
    }


    /**
     * Get the key of the first sample of a kit.
     *
     * @param numSamples The number of samples
     * @return The key, lower than C1 if there are too many samples
     */
    private static int getFirstKey (final int numSamples)
    {
        return Math.min (FIRST_KEY, NUM_KEYS - numSamples);
    }


    /**
     * Get the name of the file of a song or sample.
     *
     * @param name The name of the song or sample
     * @param ending The ending
     * @return The name of the file
     */
    private static String toFileName (final String name, final String ending)
    {
        return Su700Volume.normalize (name + ending);
    }


    /**
     * Test if a file is a song.
     *
     * @param file The file
     * @return True if it has the ending of a song
     */
    private static boolean isSong (final File file)
    {
        return file.getName ().toUpperCase (Locale.US).endsWith (Su700Volume.ENDING_SONG);
    }


    /**
     * Test if a file is a sample.
     *
     * @param file The file
     * @return True if it has the ending of a sample
     */
    private static boolean isSample (final File file)
    {
        return file.getName ().toUpperCase (Locale.US).endsWith (Su700Volume.ENDING_SAMPLE);
    }
}
