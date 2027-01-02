// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.samplefile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IFileBasedSampleData;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.exception.CombinationNotPossibleException;
import de.mossgrabers.convertwithmoss.exception.MultisampleException;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.KeyMapping;
import de.mossgrabers.convertwithmoss.ui.ProgressLogger;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects recursively sample files in folders (e.g. AIFF, WAV, ...), which can be the source for a
 * multi-sample. All sample files in a folder which have the same format are considered to belong to
 * one multi-sample.
 *
 * @author Jürgen Moßgraber
 */
public class SampleFileDetector extends AbstractDetector<SampleFileDetectorUI>
{
    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public SampleFileDetector (final INotifier notifier)
    {
        super ("Sample Files", "samplefile", notifier, new SampleFileDetectorUI ("samplefile"));
    }


    /** {@inheritDoc} */
    @Override
    public Set<String> getFileEndings ()
    {
        return this.settingsConfiguration.getAllFileEndings ();
    }


    /** {@inheritDoc} */
    @Override
    protected void detect (final File folder)
    {
        this.notifier.log ("IDS_NOTIFY_ANALYZING", folder.getAbsolutePath ());
        if (this.waitForDelivery ())
            return;

        // A folder can contain sample files of several of the configured types, each of which
        // becomes a multi-sample of its own
        final List<IMultisampleSource> multisampleSources = this.readPresetFile (folder);
        for (final IMultisampleSource multisampleSource: multisampleSources)
            if (!this.isCancelled ())
                this.multisampleSourceConsumer.accept (multisampleSource);
        this.notifier.sourceFileRead (multisampleSources.size ());
    }


    /** {@inheritDoc} */
    @Override
    protected void detectFiles (final List<File> files)
    {
        if (files.isEmpty ())
            return;

        this.notifier.log ("IDS_NOTIFY_ANALYZING", files.get (0).getParentFile ().getAbsolutePath ());
        if (this.waitForDelivery ())
            return;

        // All selected files of the same format belong to one multi-sample, like all files of a
        // folder do
        for (final SampleFileType sampleFileType: this.settingsConfiguration.getSampleFileTypes ())
        {
            this.fileEndings = sampleFileType.getFileEndings ();

            final List<File> matchingFiles = new ArrayList<> ();
            for (final File file: files)
                if (this.matchesFileEnding (file))
                    matchingFiles.add (file);
            if (matchingFiles.isEmpty ())
                continue;

            this.notifier.log ("IDS_NOTIFY_FOUND_RAW_FILES", Integer.toString (matchingFiles.size ()), sampleFileType.getName ());
            final List<IMultisampleSource> multisampleSources = this.readSampleFiles (sampleFileType, matchingFiles.get (0).getParentFile (), matchingFiles);
            for (final IMultisampleSource multisampleSource: multisampleSources)
                if (!this.isCancelled ())
                    this.multisampleSourceConsumer.accept (multisampleSource);
            this.notifier.sourceFileRead (multisampleSources.size ());
        }
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File folderWithSamples)
    {
        final List<SampleFileType> sampleFileTypes = this.settingsConfiguration.getSampleFileTypes ();

        // Note that listing the files descends into all sub-folders as well, therefore it must be
        // called exactly once. Calling it for each of the configured sample file types processed
        // every sub-folder - and reported every multi-sample it contains - once for each of them.
        final Set<String> endings = new TreeSet<> ();
        for (final SampleFileType sampleFileType: sampleFileTypes)
            Collections.addAll (endings, sampleFileType.getFileEndings ());
        final Optional<List<File>> filesOpt = this.listFiles (folderWithSamples, endings.toArray (new String [endings.size ()]));
        return filesOpt.isEmpty () ? Collections.emptyList () : this.readFolder (folderWithSamples, filesOpt.get ());
    }


    /**
     * Combine the sample files of one folder into multi-samples, one for each of the configured
     * sample file types.
     *
     * @param folderWithSamples The folder which contains the sample files
     * @param allFiles The files of the folder, files which are no sample files are ignored
     * @return The multi-samples
     */
    public List<IMultisampleSource> readFolder (final File folderWithSamples, final List<File> allFiles)
    {
        final List<IMultisampleSource> sources = new ArrayList<> ();
        for (final SampleFileType sampleFileType: this.settingsConfiguration.getSampleFileTypes ())
        {
            this.fileEndings = sampleFileType.getFileEndings ();

            final List<File> files = new ArrayList<> ();
            for (final File file: allFiles)
                if (this.matchesFileEnding (file))
                    files.add (file);
            if (files.isEmpty ())
                continue;

            this.notifier.log ("IDS_NOTIFY_FOUND_RAW_FILES", Integer.toString (files.size ()), sampleFileType.getName ());
            sources.addAll (this.readSampleFiles (sampleFileType, folderWithSamples, files));
        }

        return sources;
    }


    /**
     * Read the given sample files and combine them into a multi-sample.
     *
     * @param sampleFileType The type of the sample files
     * @param folderWithSamples The folder which contains the sample files
     * @param files The sample files to read
     * @return The multi-sample
     */
    private List<IMultisampleSource> readSampleFiles (final SampleFileType sampleFileType, final File folderWithSamples, final List<File> files)
    {
        // Analyze all files
        final ProgressLogger progress = new ProgressLogger (this.notifier);
        final List<IFileBasedSampleData> sampleData = new ArrayList<> (files.size ());
        for (final File file: files)
        {
            // Check for task cancellation
            if (this.isCancelled ())
                return Collections.emptyList ();

            try
            {
                sampleData.add (AbstractDetector.createSampleData (file, this.notifier));
                progress.notifyProgress ();
            }
            catch (final IOException ex)
            {
                this.notifier.logError ("IDS_NOTIFY_SKIPPED", folderWithSamples.getAbsolutePath (), file.getAbsolutePath (), ex.getMessage ());
                return Collections.emptyList ();
            }
        }

        progress.notifyNewline ();

        return this.createMultisample (sampleFileType, folderWithSamples, sampleData);
    }


    /**
     * Detect metadata, order samples and finally create the multi-sample.
     *
     * @param sampleFileType The sample file type
     * @param folderWithSamples The folder which contains the sample files
     * @param sampleData The detected sample files
     * @return The multi-sample
     */
    private List<IMultisampleSource> createMultisample (final SampleFileType sampleFileType, final File folderWithSamples, final List<IFileBasedSampleData> sampleData)
    {
        if (sampleData.isEmpty ())
            return Collections.emptyList ();

        try
        {
            // If there are instrument chunks, use them otherwise create the multi-sample from the
            // file names
            final List<IGroup> groups;
            String name;
            if (sampleFileType.hasInstrumentData (sampleData))
            {
                final IGroup group = new DefaultGroup ("Group");
                groups = Collections.singletonList (group);
                final List<String> filenames = new ArrayList<> (sampleData.size ());
                for (final IFileBasedSampleData fileSampleData: sampleData)
                {
                    final ISampleZone sampleZone = new DefaultSampleZone (FileUtils.getNameWithoutType (new File (fileSampleData.getFilename ())), fileSampleData);
                    group.addSampleZone (sampleZone);
                    sampleFileType.fillInstrumentData (sampleZone, fileSampleData);
                    filenames.add (new File (fileSampleData.getFilename ()).getName ());

                    // Merge the metadata of the sample file itself (e.g. WAV 'smpl' chunks) on top
                    final Optional<ISampleData> sampleDataOpt = sampleZone.getSampleData ();
                    if (sampleDataOpt.isPresent ())
                        sampleDataOpt.get ().addZoneData (sampleZone, true, true);
                }
                name = KeyMapping.findCommonPrefix (filenames);
                if (name.isBlank ())
                    name = folderWithSamples.getName ();
            }
            else
            {
                final KeyMapping keyMapping = new KeyMapping (new ArrayList<> (sampleData), this.settingsConfiguration.isAscending (), this.settingsConfiguration.getCrossfadeNotes (), this.settingsConfiguration.getCrossfadeVelocities (), this.settingsConfiguration.getGroupPatterns (), this.settingsConfiguration.getMonoSplitPatterns ());
                if (this.settingsConfiguration.isPreferFolderName ())
                {
                    name = cleanupName (folderWithSamples.getName (), this.settingsConfiguration.getPostfixTexts ());
                    if (name.isBlank ())
                        name = keyMapping.getName ();
                }
                else
                    name = keyMapping.getName ();
                groups = keyMapping.getSampleMetadata ();
            }

            if (name.isBlank ())
            {
                this.notifier.logError ("IDS_NOTIFY_NO_NAME");
                name = FileUtils.getNameWithoutType (sampleData.get (0).getFilename ());
            }
            name = cleanupName (name, this.settingsConfiguration.getPostfixTexts ());

            // Remove all loops if requested
            if (this.settingsConfiguration.isShouldIgnoreLoops ())
                for (final IGroup group: groups)
                    for (final ISampleZone zone: group.getSampleZones ())
                        zone.getLoops ().clear ();

            this.notifier.log ("IDS_NOTIFY_DETECTED_GROUPS", Integer.toString (groups.size ()));
            if (this.waitForDelivery ())
                return Collections.emptyList ();

            final String [] parts = this.createParts (folderWithSamples, name);
            return Collections.singletonList (this.createMultisampleSource (folderWithSamples, parts, name, groups));
        }
        catch (final IOException | MultisampleException | CombinationNotPossibleException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_SAVE_FAILED", ex);
        }

        return Collections.emptyList ();
    }


    /**
     * Tests if the name is not empty and removes configured post-fix texts.
     *
     * @param name The name to check
     * @param postfixTexts The post-fix texts to remove
     * @return The cleaned up name or null if it is empty
     */
    private static String cleanupName (final String name, final String... postfixTexts)
    {
        String n = name;
        for (final String pt: postfixTexts)
            if (name.endsWith (pt))
            {
                n = n.substring (0, n.length () - pt.length ());
                break;
            }
        n = n.trim ();
        if (n.endsWith ("-") || n.endsWith ("_"))
            n = n.substring (0, n.length () - 1);
        return n;
    }


    private String [] createParts (final File folder, final String name)
    {
        final String [] parts = AudioFileUtils.createPathParts (folder, this.sourceFolder, name);
        if (parts.length <= 1)
            return parts;

        // Remove the samples folder
        final List<String> subpaths = new ArrayList<> (Arrays.asList (parts));
        subpaths.remove (1);
        return subpaths.toArray (new String [subpaths.size ()]);
    }
}
