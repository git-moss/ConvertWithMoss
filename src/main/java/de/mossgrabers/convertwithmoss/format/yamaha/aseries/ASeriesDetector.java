// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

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
import java.util.function.IntToDoubleFunction;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultLfo;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects programs of the Yamaha A3000/A4000/A5000 samplers: in folders which contain volumes (a
 * folder with the sub-folders PROG, SBNK, SMPL, e.g. copied from a disk or exported by an
 * emulator), in folders with the files of a floppy disk, in hard disk images of the A4000/A5000
 * (*.hds, *.hda, *.img), floppy disk images (*.img, *.ima), CD-ROM images (*.iso) and A3kDisky
 * archives (*.a3k). Each program becomes a multi-sample. If a volume has no programs, each sample
 * bank and all samples without a bank become a multi-sample.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesDetector extends AbstractDetector<MetadataSettingsUI>
{
    /**
     * The categories of volumes by the start of their names. These names are too ambiguous for the
     * general detection, e.g. 'China' is also a cymbal of a drum kit and 'Capitol' contains the
     * whistle 'Apito'.
     */
    private static final Map<String, String> VOLUME_CATEGORIES = Map.of ("CHINA", TagDetector.CATEGORY_WORLD, "LATIN", TagDetector.CATEGORY_WORLD, "LTN", TagDetector.CATEGORY_WORLD, "APITO", TagDetector.CATEGORY_PERCUSSION, "COHI", TagDetector.CATEGORY_PERCUSSION, "TAN TAN", TagDetector.CATEGORY_PERCUSSION, "BESTOFFMDX", TagDetector.CATEGORY_SYNTH, "BESTOFSY99", TagDetector.CATEGORY_SYNTH);


    /**
     * Creates an object from the content of its file.
     *
     * @param <T> The type of the object
     */
    @FunctionalInterface
    private interface ObjectParser<T>
    {
        /**
         * Create the object.
         *
         * @param data The content of the file
         * @return The object
         * @throws IOException The content is not valid
         */
        T parse (byte [] data) throws IOException;
    }


    /**
     * Collects the voice modes of the samples of a multi-sample. The device sets them for each
     * sample but the multi-sample has only one.
     */
    private static class VoiceMode
    {
        private boolean isMonophonic   = true;
        private double  portamentoTime = -1;


        /**
         * Add a played sample.
         *
         * @param sample The sample
         * @param entry The settings of the program for the sample
         */
        public void add (final ASeriesSample sample, final ASeriesProgram.Entry entry)
        {
            this.isMonophonic = this.isMonophonic && entry.isMonophonic (sample);
            final double time = entry.getPortamentoTime (sample);
            this.portamentoTime = this.portamentoTime < 0 ? time : Math.min (this.portamentoTime, time);
        }


        /**
         * Set the voice mode of the multi-sample. It is monophonic if all samples are. The
         * portamento does not depend on it, the device also glides polyphonic samples.
         *
         * @param multisampleSource The multi-sample
         */
        public void applyTo (final IMultisampleSource multisampleSource)
        {
            if (this.portamentoTime > 0)
                multisampleSource.setPortamentoTime (this.portamentoTime);
            if (!this.isMonophonic)
                return;
            // The device does not start the envelopes again if another key is held
            multisampleSource.setPolyphony (1);
            multisampleSource.setMonophonicLegato (true);
        }
    }


    /**
     * The audio of a wave (mono) or 2 waves (stereo).
     *
     * @param sampleData The sample data
     * @param numFrames The number of sample frames
     * @param sampleRate The sample rate
     */
    private record Audio (ISampleData sampleData, int numFrames, int sampleRate)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ASeriesDetector (final INotifier notifier)
    {
        super ("Yamaha A3000/A4000/A5000", "ASeries", notifier, new MetadataSettingsUI ("ASeries"), ".hds", ".hda", ".img", ".ima", ".iso", ".a3k");
    }


    /** {@inheritDoc} */
    @Override
    protected Optional<List<File>> listFiles (final File folder, final String... endings)
    {
        // A volume is processed as a whole
        if (isVolumeFolder (folder))
            return Optional.of (Collections.singletonList (folder));

        final File [] children = folder.listFiles ();
        if (children == null)
            return Optional.empty ();
        Arrays.sort (children, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));

        final List<File> matchingFiles = new ArrayList<> ();
        for (final File child: children)
        {
            if (this.isCancelled ())
                break;
            if (child.isDirectory ())
            {
                if (isVolumeFolder (child))
                    matchingFiles.add (child);
                else
                    this.detect (child);
            }
            else if (this.matchesFileEnding (child))
                matchingFiles.add (child);
        }
        return Optional.of (matchingFiles);
    }


    /** {@inheritDoc} */
    @Override
    protected boolean matchesFileEnding (final File file)
    {
        if (isVolumeFolder (file) || isProgramFile (file))
            return true;
        return super.matchesFileEnding (file);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        if (sourceFile.isDirectory () && ASeriesVolume.isVolumeFolder (sourceFile))
        {
            final ASeriesVolume volume = ASeriesVolume.readFolder (sourceFile);
            return this.readVolume (sourceFile, volume, null, this.createFolders (sourceFile, volume.getName ()));
        }

        if (isProgramFile (sourceFile))
        {
            final File volumeFolder = sourceFile.getParentFile ().getParentFile ();
            return this.readVolume (sourceFile, ASeriesVolume.readFolder (volumeFolder), ASeriesVolume.getObjectName (sourceFile), this.createFolders (sourceFile));
        }

        return this.readDiskImage (sourceFile);
    }


    /**
     * Read all programs of all volumes of a hard disk, floppy disk or CD-ROM image, of an A3kDisky
     * archive or of a folder with the files of a floppy disk.
     *
     * @param sourceFile The disk image, archive or folder
     * @return The multi-samples
     */
    public List<IMultisampleSource> readDiskImage (final File sourceFile)
    {
        try
        {
            final Optional<List<ASeriesVolume>> volumes = this.readVolumes (sourceFile);
            if (volumes.isEmpty ())
            {
                this.notifier.logError ("IDS_ASERIES_NOT_A_DISK_IMAGE", sourceFile.getName ());
                return Collections.emptyList ();
            }

            // The folder of the source, only divided further if it contains several partitions or
            // volumes
            final Set<String> partitionNames = new HashSet<> ();
            for (final ASeriesVolume volume: volumes.get ())
                partitionNames.add (volume.getPartitionName ());
            final String sourceName = sourceFile.isDirectory () ? sourceFile.getName () : FileUtils.getNameWithoutType (sourceFile);

            final List<IMultisampleSource> results = new ArrayList<> ();
            for (final ASeriesVolume volume: volumes.get ())
            {
                if (this.isCancelled ())
                    break;
                final List<String> names = new ArrayList<> ();
                if (volumes.get ().size () > 1)
                    names.add (volume.getName ());
                if (partitionNames.size () > 1)
                    names.add (volume.getPartitionName ());
                names.add (sourceName);
                results.addAll (this.readVolume (sourceFile, volume, null, this.createFolders (sourceFile, names.toArray (new String [names.size ()]))));
            }
            return results;
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Read the volumes of a source. The type of the source is detected from its content since the
     * same file ending is used for different ones.
     *
     * @param sourceFile The disk image, archive or folder
     * @return The volumes, empty if it is none of the supported types
     * @throws IOException Could not read the source
     */
    private Optional<List<ASeriesVolume>> readVolumes (final File sourceFile) throws IOException
    {
        if (sourceFile.isDirectory () || ASeriesFloppy.isFloppyImage (sourceFile))
        {
            final Optional<ASeriesVolume> volume = ASeriesFloppy.readVolume (sourceFile, this.notifier);
            return Optional.of (volume.isEmpty () ? Collections.emptyList () : Collections.singletonList (volume.get ()));
        }
        if (ASeriesDiskImage.isDiskImage (sourceFile))
            return Optional.of (ASeriesDiskImage.readVolumes (sourceFile, this.notifier));
        if (ASeriesArchive.isArchive (sourceFile))
            return Optional.of (Collections.singletonList (ASeriesArchive.readVolume (sourceFile)));
        if (ASeriesCdRom.isCdRom (sourceFile))
            return Optional.of (ASeriesCdRom.readVolumes (sourceFile));
        return Optional.empty ();
    }


    /**
     * Read the programs of a volume.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume
     * @param onlyProgram The object name of the only program to read, null to read all
     * @param folders The folders which contain the volume, the innermost first
     * @return The multi-samples
     */
    private List<IMultisampleSource> readVolume (final File sourceFile, final ASeriesVolume volume, final String onlyProgram, final String [] folders)
    {
        this.notifier.log ("IDS_ASERIES_READING_VOLUME", volume.getName ());

        // The samples of all programs of the volume which play the same waves share their audio
        final Map<List<String>, Optional<Audio>> audioCache = new HashMap<> ();
        final List<IMultisampleSource> results = new ArrayList<> ();
        final Set<String> programNames = volume.getFiles (ASeriesFile.KIND_PROGRAM).keySet ();
        for (final String programName: programNames)
        {
            if (this.isCancelled ())
                break;
            if (onlyProgram != null && !onlyProgram.equals (programName))
                continue;

            final Optional<ASeriesProgram> program = this.readObject (volume, ASeriesFile.KIND_PROGRAM, programName, ASeriesProgram::read);
            if (program.isEmpty ())
                continue;

            String name = program.get ().getName ();
            if (name.isBlank ())
                name = volume.getName () + " " + programName;

            final IGroup group = new DefaultGroup (name);
            final VoiceMode voiceMode = new VoiceMode ();
            for (final ASeriesProgram.Entry entry: program.get ().getEntries ())
                this.addZones (group, volume, entry, audioCache, voiceMode);
            final double gain = ASeriesLaws.levelToDb (program.get ().getLevel ());
            for (final ISampleZone zone: group.getSampleZones ())
                zone.setGain (zone.getGain () + gain);

            if (group.getSampleZones ().isEmpty ())
            {
                this.notifier.logError ("IDS_ASERIES_EMPTY_PROGRAM", name);
                continue;
            }
            final IMultisampleSource multisampleSource = this.createSource (sourceFile, volume, name, group, folders);
            voiceMode.applyTo (multisampleSource);
            results.add (multisampleSource);
        }

        if (programNames.isEmpty () && onlyProgram == null)
            this.readVolumeWithoutPrograms (sourceFile, volume, audioCache, results, folders);
        return results;
    }


    /**
     * Read a volume which does not contain any program. Each sample bank becomes a multi-sample.
     * All samples which are not part of a sample bank become one multi-sample as well.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume
     * @param audioCache The audio of the volume which was already read
     * @param results Where to add the multi-samples
     * @param folders The folders which contain the volume, the innermost first
     */
    private void readVolumeWithoutPrograms (final File sourceFile, final ASeriesVolume volume, final Map<List<String>, Optional<Audio>> audioCache, final List<IMultisampleSource> results, final String [] folders)
    {
        final Set<String> bankSamples = new HashSet<> ();
        for (final String bankName: volume.getFiles (ASeriesFile.KIND_SAMPLE_BANK).keySet ())
        {
            if (this.isCancelled ())
                return;
            final Optional<ASeriesSampleBank> bank = this.readObject (volume, ASeriesFile.KIND_SAMPLE_BANK, bankName, ASeriesSampleBank::read);
            if (bank.isEmpty ())
                continue;
            bankSamples.addAll (bank.get ().getSampleNames ());
            final IGroup group = new DefaultGroup (bankName);
            final VoiceMode voiceMode = new VoiceMode ();
            this.addZones (group, volume, new ASeriesProgram.Entry (bankName, true), audioCache, voiceMode);
            if (group.getSampleZones ().isEmpty ())
                continue;
            final IMultisampleSource multisampleSource = this.createSource (sourceFile, volume, bankName, group, folders);
            voiceMode.applyTo (multisampleSource);
            results.add (multisampleSource);
        }

        final IGroup group = new DefaultGroup (volume.getName ());
        final VoiceMode voiceMode = new VoiceMode ();
        for (final String sampleName: volume.getFiles (ASeriesFile.KIND_SAMPLE).keySet ())
            if (!bankSamples.contains (sampleName))
                this.addZones (group, volume, new ASeriesProgram.Entry (sampleName), audioCache, voiceMode);
        if (group.getSampleZones ().isEmpty ())
            return;
        final IMultisampleSource multisampleSource = this.createSource (sourceFile, volume, volume.getName (), group, folders);
        voiceMode.applyTo (multisampleSource);
        results.add (multisampleSource);
    }


    /**
     * Create the names of the folders which contain a volume: the given ones inside of the source
     * and the folders of the source below the selected source folder.
     *
     * @param sourceFile The source file or folder
     * @param names The names of the folders inside of the source, the innermost first. They can
     *            contain characters which are not possible in a folder name, e.g. '10 Bass /3.1M'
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
            final String [] parts = AudioFileUtils.createPathParts (sourceFile.getParentFile (), this.sourceFolder, "");
            folders.addAll (Arrays.asList (AudioFileUtils.getFolderNames (parts)));
        }
        return folders.toArray (new String [folders.size ()]);
    }


    /**
     * Create the multi-sample of a program or of a volume without programs.
     *
     * @param sourceFile The source file or folder
     * @param volume The volume which contains the samples
     * @param name The name of the multi-sample
     * @param group The group with all zones
     * @param folders The folders which contain the volume, the innermost first
     * @return The multi-sample
     */
    private IMultisampleSource createSource (final File sourceFile, final ASeriesVolume volume, final String name, final IGroup group, final String [] folders)
    {
        // The metadata is always detected from the names of the volume and the partition, even if
        // they
        // are not used as folders
        final String [] parts = volume.getPartitionName ().isBlank () ? new String []
        {
            name,
            SafeFileNames.create (volume.getName ())
        } : new String []
        {
            name,
            SafeFileNames.create (volume.getName ()),
            SafeFileNames.create (volume.getPartitionName ())
        };
        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, parts, name, new ArrayList<> (List.of (group)));

        final String [] subPath = new String [folders.length + 1];
        subPath[0] = name;
        System.arraycopy (folders, 0, subPath, 1, folders.length);
        multisampleSource.setSubPath (subPath);

        final IMetadata metadata = multisampleSource.getMetadata ();
        if (TagDetector.CATEGORY_UNKNOWN.equals (metadata.getCategory ()))
            metadata.setCategory (isLead (name) ? TagDetector.CATEGORY_LEAD : detectVolumeCategory (volume));
        return multisampleSource;
    }


    /**
     * Check if the name of a program contains the abbreviation 'Ld' as a word, e.g. 'TechLd'. The
     * names on the device have only 8 characters. It is too short to be a general keyword since it
     * is also a part of words like 'Gold'.
     *
     * @param name The name of the program
     * @return True if it is a lead sound
     */
    private static boolean isLead (final String name)
    {
        return Arrays.asList (TagDetector.splitWords (name)).contains ("Ld");
    }


    /**
     * Detect the category from the name of the volume and, if this is not possible, from the name
     * of the partition. The factory CD-ROMs sort their programs by the type of the sound, e.g. '04
     * Synthe Bass 1' or 'TP24 Vibes 5m'.
     *
     * @param volume The volume
     * @return The category, unknown if none could be detected
     */
    private static String detectVolumeCategory (final ASeriesVolume volume)
    {
        final String volumeName = volume.getName ().trim ().toUpperCase (Locale.US);
        for (final Map.Entry<String, String> entry: VOLUME_CATEGORIES.entrySet ())
            if (volumeName.startsWith (entry.getKey ()))
                return entry.getValue ();
        // Sound effects, e.g. '14 S.E. /2.3M'
        if (volumeName.contains ("S.E."))
            return TagDetector.CATEGORY_FX;

        final String category = TagDetector.detectCategory (Collections.singletonList (volumeName));
        if (!TagDetector.CATEGORY_UNKNOWN.equals (category))
            return category;

        // The instruments and not the sound effect
        final String partitionName = volume.getPartitionName ().toUpperCase (Locale.US);
        if (partitionName.contains ("WIND"))
            return TagDetector.CATEGORY_WINDS;
        return TagDetector.detectCategory (Collections.singletonList (partitionName));
    }


    /**
     * Read an object of a volume. An error is logged if this is not possible, the other objects of
     * the volume are not affected by it.
     *
     * @param <T> The type of the object
     * @param volume The volume
     * @param kind The kind of the object
     * @param objectName The name of the object
     * @param parser Creates the object
     * @return The object, empty if it is missing or damaged
     */
    private <T> Optional<T> readObject (final ASeriesVolume volume, final String kind, final String objectName, final ObjectParser<T> parser)
    {
        try
        {
            final Optional<byte []> data = volume.readFile (kind, objectName);
            if (data.isPresent ())
                return Optional.of (parser.parse (data.get ()));
            this.notifier.logError ("IDS_ASERIES_MISSING_OBJECT", objectName, volume.getName ());
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_ASERIES_BROKEN_OBJECT", objectName, volume.getName (), ex.getMessage ());
        }
        return Optional.empty ();
    }


    /**
     * Create the zones of a sample or of all samples of a sample bank which is assigned to a
     * program.
     *
     * @param group The group to which to add the zones
     * @param volume The volume
     * @param entry The assignment of the program
     * @param audioCache The audio of the volume which was already read
     * @param voiceMode Collects the voice modes of all played samples
     */
    private void addZones (final IGroup group, final ASeriesVolume volume, final ASeriesProgram.Entry entry, final Map<List<String>, Optional<Audio>> audioCache, final VoiceMode voiceMode)
    {
        if (!entry.isSampleBank ())
        {
            final Optional<ASeriesSample> sample = this.readObject (volume, ASeriesFile.KIND_SAMPLE, entry.getName (), ASeriesSample::read);
            if (sample.isPresent ())
                this.addSample (group, volume, sample.get (), entry, audioCache, voiceMode);
            return;
        }

        final Optional<ASeriesSampleBank> bank = this.readObject (volume, ASeriesFile.KIND_SAMPLE_BANK, entry.getName (), ASeriesSampleBank::read);
        if (bank.isEmpty ())
            return;
        for (final String sampleName: bank.get ().getSampleNames ())
        {
            final Optional<ASeriesSample> sample = this.readObject (volume, ASeriesFile.KIND_SAMPLE, sampleName, ASeriesSample::read);
            if (sample.isPresent ())
            {
                bank.get ().applyTo (sample.get ());
                this.addSample (group, volume, sample.get (), entry, audioCache, voiceMode);
            }
        }
    }


    /**
     * Create the zone of a sample. A stereo sample needs 2 zones if its waves are not played in the
     * same way.
     *
     * @param group The group to which to add the zones
     * @param volume The volume
     * @param sample The sample
     * @param entry The settings of the program for the sample
     * @param audioCache The audio of the volume which was already read
     * @param voiceMode Collects the voice modes of all played samples
     */
    private void addSample (final IGroup group, final ASeriesVolume volume, final ASeriesSample sample, final ASeriesProgram.Entry entry, final Map<List<String>, Optional<Audio>> audioCache, final VoiceMode voiceMode)
    {
        final int numZones = group.getSampleZones ().size ();
        if (sample.areWavesInParallel ())
            this.addZone (group, volume, sample, entry, audioCache, 0);
        else
        {
            this.addZone (group, volume, sample.createMono (false), entry, audioCache, -1);
            this.addZone (group, volume, sample.createMono (true), entry, audioCache, 1);
        }
        if (group.getSampleZones ().size () > numZones)
            voiceMode.add (sample, entry);
    }


    /**
     * Create the zone of a sample.
     *
     * @param group The group to which to add the zone
     * @param volume The volume
     * @param sample The sample
     * @param entry The settings of the program for the sample
     * @param audioCache The audio of the volume which was already read
     * @param side -1 or 1 if the sample is the left or right wave of a stereo sample, otherwise 0
     */
    private void addZone (final IGroup group, final ASeriesVolume volume, final ASeriesSample sample, final ASeriesProgram.Entry entry, final Map<List<String>, Optional<Audio>> audioCache, final int side)
    {
        // The program moves the key range together with the original key and then limits it
        final int keyShift = entry.getKeyShift ();
        int keyLow = Math.max (sample.getKeyLow () + keyShift, entry.getKeyLow ());
        int keyHigh = Math.min (sample.getKeyHigh () + keyShift, entry.getKeyHigh ());
        int velocityLow = Math.max (Math.max (sample.getVelocityLow (), entry.getVelocityLow ()), 1);
        int velocityHigh = Math.min (sample.getVelocityHigh (), entry.getVelocityHigh ());
        if (keyLow > keyHigh || velocityLow > velocityHigh)
            return;

        // The transposition of the program: the played key plays the sample of this key plus the
        // transposition
        final int transpose = entry.getTranspose ();
        keyLow = Math.max (keyLow, transpose);
        keyHigh = Math.min (keyHigh, 127 + transpose);
        if (keyLow > keyHigh)
            return;

        final Optional<Audio> audio = this.readAudio (volume, sample, audioCache);
        if (audio.isEmpty ())
            return;
        final int numFrames = audio.get ().numFrames ();

        entry.applyTo (sample);

        // The device fades out next to the ranges, also beyond the limits of the program. The
        // cross-fades of the model are a part of the ranges
        final int keyFadeLow = entry.isKeyCrossfade (sample) ? Math.min (ASeriesLaws.KEY_CROSSFADE, keyLow - Math.max (0, transpose)) : 0;
        final int keyFadeHigh = entry.isKeyCrossfade (sample) ? Math.min (ASeriesLaws.KEY_CROSSFADE, 127 + Math.min (0, transpose) - keyHigh) : 0;
        final int velocityFadeLow = Math.min (sample.getVelocityCrossfadeLow (), velocityLow - 1);
        final int velocityFadeHigh = Math.min (sample.getVelocityCrossfadeHigh (), 127 - velocityHigh);
        keyLow -= keyFadeLow;
        keyHigh += keyFadeHigh;
        velocityLow -= velocityFadeLow;
        velocityHigh += velocityFadeHigh;

        // Both sides need their own names since they have different audio
        final String zoneName = side == 0 ? sample.getName () : sample.getName ().trim () + (side < 0 ? "-L" : "-R");
        final ISampleZone zone = new DefaultSampleZone (zoneName, keyLow, keyHigh);
        zone.setNoteCrossfadeLow (keyFadeLow);
        zone.setNoteCrossfadeHigh (keyFadeHigh);
        zone.setVelocityCrossfadeLow (velocityFadeLow);
        zone.setVelocityCrossfadeHigh (velocityFadeHigh);
        zone.setSampleData (audio.get ().sampleData ());
        if (sample.isFixedPitch ())
            zone.setKeyTracking (0);
        zone.setVelocityLow (velocityLow);
        zone.setVelocityHigh (velocityHigh);

        // An original key which was moved out of the MIDI range is replaced by the tuning
        final int originalKey = sample.getOriginalKey () + keyShift;
        final int keyRoot = Math.clamp (originalKey, 0, 127);
        zone.setKeyRoot (keyRoot);
        // The device plays with the sample rate of the sample, not with the one of the wave
        final int sampleRate = sample.getSampleRate ();
        final int waveRate = audio.get ().sampleRate ();
        final double rateTuning = sampleRate > 0 && sampleRate != waveRate ? 12.0 * Math.log (sampleRate / (double) waveRate) / Math.log (2) : 0;
        zone.setTuning (sample.getCoarseTune () + sample.getFineTuning () + rateTuning + entry.getTuning () + keyRoot - originalKey);

        zone.setGain (ASeriesLaws.levelToDb (sample.getLevel ()) + ASeriesLaws.filterGainToDb (sample.getFilterGain ()));
        createLevelScaling (zone, sample);
        final int pan = sample.getPan ();
        final double panning = pan <= ASeriesSample.PAN_RANDOM ? 0 : Math.clamp (pan / 63.0, -1.0, 1.0);
        if (side == 0)
            zone.setPanning (panning);
        else
        {
            // A mono sample which is panned to one side is 3dB louder than this side of a stereo
            // sample. The panning of a stereo sample changes the level of its sides
            final double amplitude = Math.cos ((1 - side * panning) * Math.PI / 4.0);
            if (amplitude < 0.0001)
                return;
            zone.setGain (zone.getGain () + 20.0 * Math.log10 (amplitude));
            zone.setPanning (side);
        }
        zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (sample.getVelocitySensitivity () / 127.0, -1.0, 1.0));
        zone.setExclusiveGroup (sample.getAlternateGroup ());
        final int bendRange = sample.getBendRange ();
        zone.setBendUp (bendRange * 100);
        zone.setBendDown (-bendRange * 100);

        // Play range and loop
        final int start = Math.clamp (sample.getStart (), 0, numFrames - 1);
        final int end = sample.getEnd () <= start ? numFrames : Math.min (sample.getEnd (), numFrames);
        zone.setStart (start);
        zone.setStop (end);
        final int loopMode = sample.getLoopMode ();
        switch (loopMode)
        {
            case ASeriesSample.LOOP_MODE_LOOP, ASeriesSample.LOOP_MODE_LOOP_THEN_END:
                int loopStart = sample.getLoopStart ();
                int loopEnd = loopStart + sample.getLoopLength ();
                // The device repeats the whole play range if the loop is not a part of it
                if (loopStart < start || loopEnd > end || loopEnd <= loopStart)
                {
                    loopStart = start;
                    loopEnd = end;
                }
                if (loopEnd - loopStart > 1)
                {
                    final ISampleLoop loop = new DefaultSampleLoop ();
                    loop.setStart (loopStart);
                    loop.setEnd (loopEnd - 1);
                    loop.setLoopUntilRelease (loopMode == ASeriesSample.LOOP_MODE_LOOP_THEN_END);
                    zone.addLoop (loop);
                }
                break;
            case ASeriesSample.LOOP_MODE_REVERSE:
                zone.setReversed (true);
                break;
            case ASeriesSample.LOOP_MODE_ONE_SHOT:
                zone.setOneShot (true);
                break;
            case ASeriesSample.LOOP_MODE_REVERSE_ONE_SHOT:
                zone.setReversed (true);
                zone.setOneShot (true);
                break;
            default:
                // No loop
                break;
        }

        // Amplitude envelope
        final int [] aeg = sample.getAmplitudeEnvelope ();
        final int [] rateScaling = sample.getAmplitudeEnvelopeScaling ();
        final int attackMode = sample.getAttackMode ();
        // The velocity only changes the attack. It is applied to the middle of the velocity range
        // if
        // the zone does not contain the center velocity of the tracking
        final boolean isTracked = zone.getVelocityLow () <= IEnvelope.TIME_TRACKING_VELOCITY_CENTER && zone.getVelocityHigh () >= IEnvelope.TIME_TRACKING_VELOCITY_CENTER;
        final double [] rateChanges = ASeriesLaws.getAmplitudeRateChanges (rateScaling, getCenterKey (zone), isTracked ? IEnvelope.TIME_TRACKING_VELOCITY_CENTER : getCenterVelocity (zone));
        final double sustain = ASeriesLaws.levelToAmplitude (aeg[3]);
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        final double attackTime = ASeriesLaws.attackRateToTime (ASeriesLaws.changeRate (aeg[0], rateChanges[0]));
        if (isTracked && attackMode != ASeriesSample.ATTACK_MODE_NONE)
            envelope.setTimeVelocityTracking (Math.clamp (rateScaling[1] / ASeriesLaws.AEG_VELOCITY_RANGE, -1, 1));
        envelope.setAttackTime (attackMode == ASeriesSample.ATTACK_MODE_RATE ? attackTime : 0);
        if (attackMode == ASeriesSample.ATTACK_MODE_HOLD)
            envelope.setHoldTime (attackTime);
        envelope.setDecayTime (ASeriesLaws.decayRateToDecayTime (ASeriesLaws.changeRate (aeg[1], rateChanges[1]), sustain));
        envelope.setSustainLevel (sustain);
        envelope.setReleaseTime (ASeriesLaws.decayRateToTime (ASeriesLaws.changeRate (aeg[2], rateChanges[2])));

        final IFilter filter = createFilter (zone, sample, entry.getCutoffOffset (), transpose);
        createPitchEnvelope (zone, sample);
        createLfo (zone, sample, filter);
        transpose (zone, transpose);
        group.addSampleZone (zone);
    }


    /**
     * Get the middle of the key range of a zone. The key scaling of the envelope rates is applied
     * for this key.
     *
     * @param zone The zone
     * @return The key
     */
    private static double getCenterKey (final ISampleZone zone)
    {
        return (zone.getKeyLow () + zone.getKeyHigh ()) / 2.0;
    }


    /**
     * Get the middle of the velocity range of a zone.
     *
     * @param zone The zone
     * @return The velocity
     */
    private static double getCenterVelocity (final ISampleZone zone)
    {
        return (zone.getVelocityLow () + zone.getVelocityHigh ()) / 2.0;
    }


    /**
     * Change the rates of a pitch or filter envelope.
     *
     * @param values The attack, decay and release rate and the levels
     * @param change The change of the rates
     * @return The values
     */
    private static int [] changeRates (final int [] values, final double change)
    {
        for (int i = 0; i < 3; i++)
            values[i] = ASeriesLaws.changeRate (values[i], change);
        return values;
    }


    /**
     * The levels of the filter envelope can be positive and negative but the model only supports
     * one direction. The same cutoffs are reached with a cutoff which is reduced by the lowest
     * level and levels which are raised by it. The release level is not considered since it is
     * hardly heard.
     *
     * @param values The attack, decay and release rate, the initial, attack, sustain and release
     *            level. The levels are changed if they have different directions
     * @return The change of the cutoff, 0 or negative
     */
    private static int removeNegativeLevels (final int [] values)
    {
        final int lowest = Math.min (values[3], Math.min (values[4], values[5]));
        final int highest = Math.max (values[3], Math.max (values[4], values[5]));
        if (lowest >= 0 || highest <= 0)
            return 0;
        for (int i = 3; i < values.length; i++)
            values[i] -= lowest;
        return lowest;
    }


    /**
     * Apply the transposition of the program to a zone.
     *
     * @param zone The zone, its key range must be inside of the MIDI range after the transposition
     * @param transpose The number of semi-tones by which the sound of a key is transposed
     */
    private static void transpose (final ISampleZone zone, final int transpose)
    {
        if (transpose == 0)
            return;
        zone.setKeyLow (zone.getKeyLow () - transpose);
        zone.setKeyHigh (zone.getKeyHigh () - transpose);
        // An original key which was moved out of the MIDI range is replaced by the tuning
        final int originalKey = zone.getKeyRoot () - transpose;
        final int keyRoot = Math.clamp (originalKey, 0, 127);
        zone.setKeyRoot (keyRoot);
        zone.setTuning (zone.getTuning () + keyRoot - originalKey);
    }


    /**
     * Create the amplitude key tracking of a zone from the level scaling. The model only supports a
     * linear change across the whole keyboard, therefore the levels at both ends of the key range
     * of the zone are used.
     *
     * @param zone The zone, its gain must already be set
     * @param sample The sample
     */
    private static void createLevelScaling (final ISampleZone zone, final ASeriesSample sample)
    {
        final int [] scaling = sample.getLevelScaling ();
        final int keyLow = zone.getKeyLow ();
        final int keyHigh = zone.getKeyHigh ();
        final double gainLow = ASeriesLaws.levelToDb (ASeriesLaws.scalingToValue (scaling, keyLow));
        final double gainHigh = ASeriesLaws.levelToDb (ASeriesLaws.scalingToValue (scaling, keyHigh));
        final double tracking = keyHigh == keyLow ? 0 : Math.clamp ((gainHigh - gainLow) / (keyHigh - keyLow), -1.0, 1.0);
        zone.setAmplitudeKeyTracking (tracking);
        // The key tracking is relative to the root key. If it was limited, the louder end matches
        final double gainAtRoot = gainLow > gainHigh ? gainLow + tracking * (zone.getKeyRoot () - keyLow) : gainHigh + tracking * (zone.getKeyRoot () - keyHigh);
        zone.setGain (zone.getGain () + gainAtRoot);
    }


    /**
     * Create the filter of a zone with its envelope.
     *
     * @param zone The zone
     * @param sample The sample
     * @param cutoffOffset The change of the cutoff by the program
     * @param transpose The transposition of the program, which is not yet applied to the zone
     * @return The filter or null if the type is not supported
     */
    private static IFilter createFilter (final ISampleZone zone, final ASeriesSample sample, final int cutoffOffset, final int transpose)
    {
        final int type = sample.getFilterType ();
        final FilterType filterType;
        final int poles;
        switch (type)
        {
            case ASeriesSample.FILTER_LOW_PASS_12:
                filterType = FilterType.LOW_PASS;
                poles = 2;
                break;
            case ASeriesSample.FILTER_LOW_PASS_18:
                filterType = FilterType.LOW_PASS;
                poles = 3;
                break;
            case ASeriesSample.FILTER_LOW_PASS_24:
                filterType = FilterType.LOW_PASS;
                poles = 4;
                break;
            case ASeriesSample.FILTER_HIGH_PASS_12:
                filterType = FilterType.HIGH_PASS;
                poles = 2;
                break;
            case ASeriesSample.FILTER_HIGH_PASS_24:
                filterType = FilterType.HIGH_PASS;
                poles = 4;
                break;
            case ASeriesSample.FILTER_BAND_PASS:
                filterType = FilterType.BAND_PASS;
                poles = 2;
                break;
            case ASeriesSample.FILTER_BAND_REJECTION:
                filterType = FilterType.BAND_REJECTION;
                poles = 2;
                break;
            default:
                // Bypass or a peak/dip filter (equalizer)
                return null;
        }

        // The filter scaling: the model only supports a linear change across the whole keyboard,
        // therefore the cutoffs at both ends of the key range of the zone are used
        final int minimum = ASeriesLaws.getMinimumCutoff (type);
        final int maximum = ASeriesLaws.getMaximumCutoff (type, sample.getResonance ());
        final int [] scaling = sample.getFilterScaling ();
        final int keyLow = zone.getKeyLow ();
        final int keyHigh = zone.getKeyHigh ();
        final int [] envelopeValues = changeRates (sample.getFilterEnvelope (), ASeriesLaws.getFilterRateChange (sample.getFilterEnvelopeScaling (), getCenterKey (zone), getCenterVelocity (zone)));
        final int programCutoff = sample.getCutoff () + cutoffOffset + removeNegativeLevels (envelopeValues);
        final int cutoffLow = programCutoff + ASeriesLaws.scalingToValue (scaling, keyLow);
        final int cutoffHigh = programCutoff + ASeriesLaws.scalingToValue (scaling, keyHigh);
        final double frequencyLow = ASeriesLaws.cutoffToFrequency (type, Math.clamp (cutoffLow, minimum, maximum));
        final double frequencyHigh = ASeriesLaws.cutoffToFrequency (type, Math.clamp (cutoffHigh, minimum, maximum));
        final double tracking = keyHigh == keyLow ? 0 : Math.clamp (ASeriesLaws.factorToCents (frequencyHigh / frequencyLow) / 100.0 / (keyHigh - keyLow), -1.0, 1.0);
        // The key tracking of the model is relative to a fixed key. If it was limited, the middle
        // matches
        final int centerKey = ASeriesLaws.CUTOFF_CENTER_KEY + transpose;
        final double keyFactor = ASeriesLaws.centsToFactor (tracking * 100.0 * (centerKey - (keyLow + keyHigh) / 2.0));

        // The envelope and the modulations are calculated for the middle of the key range. The
        // cutoff is only limited after they are added
        final int cutoff = (cutoffLow + cutoffHigh) / 2;
        final double frequency = ASeriesLaws.cutoffToFrequency (type, Math.clamp (cutoff, minimum, maximum));

        // The velocity of the model only raises the cutoff from the one at the velocity 0, the
        // cutoffs at both ends of the velocity range of the zone are used
        final int velocityLow = zone.getVelocityLow ();
        final int velocityHigh = zone.getVelocityHigh ();
        double centsLow = getVelocityCents (sample, cutoff, minimum, maximum, velocityLow);
        double centsHigh = getVelocityCents (sample, cutoff, minimum, maximum, velocityHigh);
        if (Math.abs (centsHigh - centsLow) > IFilter.MAX_VELOCITY_CUTOFF_DEPTH)
        {
            // Do not use up the depth for a filter which is already closed
            final int velocityMinimum = Math.clamp (cutoff, minimum, 0);
            centsLow = getVelocityCents (sample, cutoff, velocityMinimum, maximum, velocityLow);
            centsHigh = getVelocityCents (sample, cutoff, velocityMinimum, maximum, velocityHigh);
        }
        final double velocityDepth = velocityHigh == velocityLow ? 0 : Math.clamp ((centsHigh - centsLow) / (velocityHigh - velocityLow) * 127.0 / IFilter.MAX_VELOCITY_CUTOFF_DEPTH, -1.0, 1.0);
        final double velocityCents = (centsLow + centsHigh) / 2.0 - velocityDepth * IFilter.MAX_VELOCITY_CUTOFF_DEPTH * (velocityLow + velocityHigh) / 2.0 / 127.0;

        final double centerFrequency = Math.sqrt (frequencyLow * frequencyHigh) * keyFactor * ASeriesLaws.centsToFactor (velocityCents);
        final IFilter filter = new DefaultFilter (filterType, poles, centerFrequency, ASeriesLaws.settingToResonance (type, sample.getResonance ()));
        filter.setCutoffKeyTracking (tracking);
        filter.getCutoffVelocityModulator ().setDepth (velocityDepth);

        final double wheelSteps = sample.getModWheelSteps (ASeriesSample.FUNCTION_CUTOFF);
        if (wheelSteps != 0)
        {
            final int wheelCutoff = Math.clamp (Math.round (cutoff + wheelSteps), minimum, maximum);
            filter.getCutoffModWheelModulator ().setDepth (Math.clamp (ASeriesLaws.factorToCents (ASeriesLaws.cutoffToFrequency (type, wheelCutoff) / frequency) / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));
        }

        // The levels of the filter envelope are steps of the cutoff. Levels above the maximum are
        // only limited if the filter is already open and the ones below the minimum if it is
        // already
        // closed, otherwise the times would not match anymore
        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
        final IntToDoubleFunction toCents = level -> {
            final int value;
            if (cutoff < minimum)
                value = Math.max (cutoff + level, minimum);
            else
                value = cutoff < maximum ? cutoff + level : Math.min (cutoff + level, maximum);
            return ASeriesLaws.factorToCents (ASeriesLaws.cutoffToFrequency (type, value) / frequency);
        };
        final double depth = createEnvelope (envelopeValues, ASeriesLaws.FILTER_ENVELOPE_TIME, toCents, cutoffModulator.getSource ());
        cutoffModulator.setDepth (Math.clamp (depth / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));

        zone.setFilter (filter);
        return filter;
    }


    /**
     * Get the change of the cutoff by the velocity.
     *
     * @param sample The sample
     * @param cutoff The cutoff without the velocity
     * @param minimum The lowest cutoff
     * @param maximum The highest cutoff which the device plays
     * @param velocity The velocity
     * @return The change in cents
     */
    private static double getVelocityCents (final ASeriesSample sample, final int cutoff, final int minimum, final int maximum, final int velocity)
    {
        final int sensitivity = sample.getVelocityToCutoff ();
        if (sensitivity == 0)
            return 0;
        final int type = sample.getFilterType ();
        final long change = Math.round (sensitivity * (velocity - ASeriesLaws.CENTER_VELOCITY) / ASeriesLaws.CONTROL_PER_STEP);
        return ASeriesLaws.factorToCents (ASeriesLaws.cutoffToFrequency (type, Math.clamp (cutoff + change, minimum, maximum)) / ASeriesLaws.cutoffToFrequency (type, Math.clamp (cutoff, minimum, maximum)));
    }


    /**
     * Create the pitch envelope of a zone. A level of 127 is the range of the envelope.
     *
     * @param zone The zone
     * @param sample The sample
     */
    private static void createPitchEnvelope (final ISampleZone zone, final ASeriesSample sample)
    {
        final int range = sample.getPitchEnvelopeRange ();
        if (range == 0)
            return;
        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        // The pitch moves with a constant speed: the time of a move over 127 levels is that of a
        // range of 12 semi-tones scaled to the range
        final double timeAt0 = ASeriesLaws.PITCH_ENVELOPE_TIME * Math.abs (range) / 12.0;
        final double depth = createEnvelope (changeRates (sample.getPitchEnvelope (), ASeriesLaws.getPitchRateChange (sample.getPitchEnvelopeScaling (), getCenterKey (zone), getCenterVelocity (zone))), timeAt0, level -> level / 127.0 * range * 100.0, pitchModulator.getSource ());
        pitchModulator.setDepth (Math.clamp (depth / IEnvelope.MAX_ENVELOPE_DEPTH, -1.0, 1.0));
    }


    /**
     * Fill an envelope from the rates and levels of a pitch or filter envelope. The device moves
     * from the initial level to the attack level, then to the sustain level and after the key is
     * released to the release level; the levels are bipolar. The envelope of the model is unipolar,
     * the levels are therefore scaled by the largest one, levels with the other sign become 0.
     *
     * @param values The attack, decay and release rate, the initial, attack, sustain and release
     *            level
     * @param timeAt0 The time of a move over 127 levels at rate 0
     * @param toCents Converts a level to the change of the pitch or cutoff in cents
     * @param envelope The envelope to fill
     * @return The largest change in cents with its sign, 0 if the envelope has no effect
     */
    private static double createEnvelope (final int [] values, final double timeAt0, final IntToDoubleFunction toCents, final IEnvelope envelope)
    {
        final double [] levels = new double [4];
        double largest = 0;
        for (int i = 0; i < levels.length; i++)
        {
            levels[i] = toCents.applyAsDouble (values[3 + i]);
            if (Math.abs (levels[i]) > Math.abs (largest))
                largest = levels[i];
        }
        if (Math.abs (largest) < 1)
            return 0;
        for (int i = 0; i < levels.length; i++)
            levels[i] = Math.max (0, levels[i] / largest);

        // An attack which ends at the sustain level is a decay from the initial level, which more
        // formats can express than an attack which falls
        if (values[4] == values[5] && Math.abs (values[3]) > Math.abs (values[4]))
        {
            envelope.setAttackTime (0);
            envelope.setHoldLevel (levels[0]);
            envelope.setDecayTime (ASeriesLaws.envelopeRateToTime (values[0], values[4] - values[3], timeAt0));
        }
        else
        {
            envelope.setAttackTime (ASeriesLaws.envelopeRateToTime (values[0], values[4] - values[3], timeAt0));
            envelope.setHoldLevel (levels[1]);
            envelope.setDecayTime (ASeriesLaws.envelopeRateToTime (values[1], values[5] - values[4], timeAt0));
        }
        envelope.setStartLevel (levels[0]);
        envelope.setSustainLevel (levels[2]);
        envelope.setReleaseTime (ASeriesLaws.envelopeRateToTime (values[2], values[6] - values[5], timeAt0));
        envelope.setEndLevel (levels[3]);
        return largest;
    }


    /**
     * Create the LFO of a zone. The one LFO of the sample modulates the pitch, the amplitude and
     * the cutoff with their own depths. The amplitude and cutoff modulation only lower the level
     * and the cutoff, the model modulates up and down, therefore half of the range is used as the
     * depth.
     *
     * @param zone The zone
     * @param sample The sample
     * @param filter The filter of the zone, null if none
     */
    private static void createLfo (final ISampleZone zone, final ASeriesSample sample, final IFilter filter)
    {
        final int [] values = sample.getLfo ();
        final int speed = values[1];
        // The modulation wheel can add to the depths
        final double cutoffWheel = getWheelDepth (sample, ASeriesSample.FUNCTION_LFO_CUTOFF, values[4]);
        final double pitchWheel = getWheelDepth (sample, ASeriesSample.FUNCTION_LFO_PITCH, values[5]);
        final double amplitudeWheel = getWheelDepth (sample, ASeriesSample.FUNCTION_LFO_AMPLITUDE, values[6]);
        if (speed == 0 || speed == 64 || values[4] == 0 && values[5] == 0 && values[6] == 0 && cutoffWheel == 0 && pitchWheel == 0 && amplitudeWheel == 0)
            return;

        final ILfo lfo = new DefaultLfo ();
        lfo.setWaveform (switch (values[0])
        {
            case 0 -> LfoWaveform.SAWTOOTH_UP;
            case 2 -> LfoWaveform.SQUARE;
            case 3 -> LfoWaveform.RANDOM;
            default -> LfoWaveform.TRIANGLE;
        });
        lfo.setRate (ASeriesLaws.lfoSpeedToRate (speed));
        lfo.setDelay (ASeriesLaws.lfoDelayToTime (values[2]));
        lfo.setFadeIn (ASeriesLaws.lfoDelayToFadeIn (values[2]));
        lfo.setKeySync ((values[3] & 1) != 0);

        if (values[5] > 0 || pitchWheel != 0)
        {
            final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
            pitchModulator.setSource (lfo);
            final double cents = ASeriesLaws.LFO_PITCH_CENTS * ((values[3] & 4) == 0 ? 1 : -1);
            pitchModulator.setDepth (values[5] * cents / IEnvelope.MAX_ENVELOPE_DEPTH);
            pitchModulator.getDepthModWheelModulator ().setDepth (pitchWheel * cents / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
        if (values[6] > 0 || amplitudeWheel != 0)
        {
            final ILfoModulator amplitudeModulator = zone.getAmplitudeLfoModulator ();
            amplitudeModulator.setSource (lfo);
            final double depth = ASeriesLaws.LFO_AMPLITUDE_DB / 2.0 / ILfoModulator.MAX_VOLUME_DEPTH;
            amplitudeModulator.setDepth (values[6] * depth);
            amplitudeModulator.getDepthModWheelModulator ().setDepth (amplitudeWheel * depth);
        }
        if ((values[4] > 0 || cutoffWheel != 0) && filter != null)
        {
            final ILfoModulator cutoffModulator = filter.getCutoffLfoModulator ();
            cutoffModulator.setSource (lfo);
            final double cents = ASeriesLaws.LFO_CUTOFF_STEPS / 2.0 * ASeriesLaws.CENTS_PER_CUTOFF_STEP * ((values[3] & 2) == 0 ? 1 : -1);
            cutoffModulator.setDepth (values[4] * cents / IEnvelope.MAX_ENVELOPE_DEPTH);
            cutoffModulator.getDepthModWheelModulator ().setDepth (cutoffWheel * cents / IEnvelope.MAX_ENVELOPE_DEPTH);
        }
    }


    /**
     * Get the number of steps which the modulation wheel at its top adds to a depth of the LFO.
     *
     * @param sample The sample
     * @param function The function of the controller
     * @param depth The depth without the wheel
     * @return The number of steps, the sum is limited to the range of the depth
     */
    private static double getWheelDepth (final ASeriesSample sample, final int function, final int depth)
    {
        return Math.clamp (depth + sample.getModWheelSteps (function), 0, 127) - depth;
    }


    /**
     * Read the audio of a sample: one wave (mono) or 2 waves (stereo). If only one of the waves of
     * a stereo sample can be read, the sample becomes mono.
     *
     * @param volume The volume
     * @param sample The sample
     * @param audioCache The audio which was already read by the names of its waves, empty if it
     *            cannot be read
     * @return The audio, empty if it cannot be read
     */
    private Optional<Audio> readAudio (final ASeriesVolume volume, final ASeriesSample sample, final Map<List<String>, Optional<Audio>> audioCache)
    {
        final List<String> waveNames = new ArrayList<> ();
        waveNames.add (sample.getLeftWaveName ());
        if (!sample.getRightWaveName ().isBlank ())
            waveNames.add (sample.getRightWaveName ());

        return audioCache.computeIfAbsent (waveNames, _ -> {
            final List<ASeriesWave> waves = new ArrayList<> ();
            for (final String waveName: waveNames)
                this.readObject (volume, ASeriesFile.KIND_WAVE, waveName, ASeriesWave::read).ifPresent (waves::add);
            return waves.isEmpty () ? Optional.empty () : Optional.of (createAudio (waves, sample.getSampleRate ()));
        });
    }


    /**
     * Interleave the audio of the waves.
     *
     * @param waves The wave of each channel
     * @param defaultSampleRate The sample rate to use if the waves do not contain it
     * @return The audio
     */
    private static Audio createAudio (final List<ASeriesWave> waves, final int defaultSampleRate)
    {
        final int numChannels = waves.size ();
        int numFrames = Integer.MAX_VALUE;
        for (final ASeriesWave wave: waves)
            numFrames = Math.min (numFrames, wave.getAudio ().length / 2);

        // The device stores the audio big-endian
        final byte [] pcm = new byte [numFrames * numChannels * 2];
        for (int channel = 0; channel < numChannels; channel++)
        {
            final byte [] audio = waves.get (channel).getAudio ();
            for (int i = 0; i < numFrames; i++)
            {
                final int offset = (i * numChannels + channel) * 2;
                pcm[offset] = audio[2 * i + 1];
                pcm[offset + 1] = audio[2 * i];
            }
        }

        final int waveRate = waves.get (0).getSampleRate ();
        final int sampleRate = waveRate > 0 ? waveRate : defaultSampleRate;
        final IAudioMetadata audioMetadata = new DefaultAudioMetadata (numChannels, sampleRate, 16, numFrames);
        return new Audio (new InMemorySampleData (audioMetadata, pcm), numFrames, sampleRate);
    }


    /**
     * Test if a folder is processed as a whole.
     *
     * @param folder The folder to test
     * @return True if it is a volume or contains the files of a floppy disk
     */
    private static boolean isVolumeFolder (final File folder)
    {
        return ASeriesVolume.isVolumeFolder (folder) || ASeriesFloppy.isFloppyFolder (folder);
    }


    /**
     * Test if a file is a program in the PROG folder of a volume.
     *
     * @param file The file to test
     * @return True if it is a program file
     */
    private static boolean isProgramFile (final File file)
    {
        if (!ASeriesVolume.isObjectFile (file))
            return false;
        final File parent = file.getParentFile ();
        return parent != null && ASeriesFile.KIND_PROGRAM.equals (parent.getName ().toUpperCase (Locale.US)) && parent.getParentFile () != null && ASeriesVolume.isVolumeFolder (parent.getParentFile ());
    }
}
