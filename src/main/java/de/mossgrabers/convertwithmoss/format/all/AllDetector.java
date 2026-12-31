// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.all;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.IDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.AbstractFileSampleData;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.AkaiMPC2000Detector;
import de.mossgrabers.convertwithmoss.format.akai.mpc60.AkaiMPC60Detector;
import de.mossgrabers.convertwithmoss.format.akai.s1000.AkaiS1000Detector;
import de.mossgrabers.convertwithmoss.format.akai.s900.AkaiS900Detector;
import de.mossgrabers.convertwithmoss.format.casio.CasioFZDetector;
import de.mossgrabers.convertwithmoss.format.cmi3.FairlightCmi3Detector;
import de.mossgrabers.convertwithmoss.format.emu.emax.EmaxDetector;
import de.mossgrabers.convertwithmoss.format.emu.emulator1.Emulator1Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator2.Emulator2Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator3.Emulator3Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator4.Emu3DiskImage;
import de.mossgrabers.convertwithmoss.format.emu.emulator4.Emulator4Detector;
import de.mossgrabers.convertwithmoss.format.ensoniq.epsasr.EnsoniqEpsAsrDetector;
import de.mossgrabers.convertwithmoss.format.ensoniq.mirage.MirageDetector;
import de.mossgrabers.convertwithmoss.format.iso.DiskImageIdentifier;
import de.mossgrabers.convertwithmoss.format.iso.IsoFormat;
import de.mossgrabers.convertwithmoss.format.korg.dss1.DSS1Detector;
import de.mossgrabers.convertwithmoss.format.roland.s5xx.S5xxDetector;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Detector;
import de.mossgrabers.convertwithmoss.format.samplefile.SampleFileDetector;
import de.mossgrabers.convertwithmoss.format.samplefile.SampleFileType;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesCdRom;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesDetector;
import de.mossgrabers.convertwithmoss.format.yamaha.su700.Su700Detector;
import de.mossgrabers.convertwithmoss.format.yamaha.su700.Su700Volume;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects recursively the files of all supported formats in folders. Each file is handed to the
 * detector of its format, which uses the settings of its own source tab. If the ending of a file is
 * not sufficient to know its format, it is identified by its content. The files of plain CD-ROM
 * images (ISO 9660) are detected as well.
 *
 * @author Jürgen Moßgraber
 */
public class AllDetector extends AbstractDetector<AllDetectorUI>
{
    private static final String             IDS_NOTIFY_ANALYZING = "IDS_NOTIFY_ANALYZING";

    private static final Set<String>        DISK_IMAGE_ENDINGS   = Set.of (".img", ".iso", ".hfe", ".hda", ".hds", ".ima", ".out", ".sdk");
    /** Images of these formats can be read independent of the ending of the file. */
    private static final Set<IsoFormat>     ANY_ENDING_FORMATS   = Set.of (IsoFormat.AKAI_S1000_S1100, IsoFormat.AKAI_S3000, IsoFormat.EMU3, IsoFormat.ENSONIQ, IsoFormat.ROLAND_S5XX, IsoFormat.ROLAND_S7XX, IsoFormat.YAMAHA_A_SERIES);

    private final List<AbstractDetector<?>> detectors;
    private final SampleFileDetector        sampleFileDetector;

    private final IsoContentExtractor       isoContentExtractor  = new IsoContentExtractor ();
    /** All folders which contain a file of one of the formats. */
    private final Set<File>                 formatFolders        = new HashSet<> ();
    /** All folders which contain a sample that is used by a file of one of the formats. */
    private final Set<File>                 usedSampleFolders    = new HashSet<> ();
    private int                             folderDepth          = 0;


    /**
     * The result of the identification of a file.
     *
     * @param isoFormat The format if the file is a disk image otherwise null
     * @param detectors The detectors which read the file, empty if the format is not known
     */
    private record Identification (IsoFormat isoFormat, List<AbstractDetector<?>> detectors)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     * @param allDetectors The detectors of all formats, their settings are used
     */
    public AllDetector (final INotifier notifier, final List<IDetector<?>> allDetectors)
    {
        super ("All", "All", notifier, createSettings (allDetectors));

        this.detectors = new ArrayList<> ();
        SampleFileDetector foundSampleFileDetector = null;
        for (final IDetector<?> detector: allDetectors)
            if (detector instanceof final SampleFileDetector sampleDetector)
                foundSampleFileDetector = sampleDetector;
            else if (detector instanceof final AbstractDetector<?> abstractDetector)
                this.detectors.add (abstractDetector);
        this.sampleFileDetector = foundSampleFileDetector;
    }


    private static AllDetectorUI createSettings (final List<IDetector<?>> allDetectors)
    {
        final List<ICoreTaskSettings> formatSettings = new ArrayList<> ();
        ICoreTaskSettings sampleFileSettings = null;
        for (final IDetector<?> detector: allDetectors)
            if (detector instanceof SampleFileDetector)
                sampleFileSettings = detector.getSettings ();
            else
                formatSettings.add (detector.getSettings ());
        return new AllDetectorUI ("All", formatSettings, sampleFileSettings);
    }


    /**
     * Get the file endings. There are too many to list them.
     *
     * @return Always empty
     */
    @Override
    public Set<String> getFileEndings ()
    {
        return Collections.emptySet ();
    }


    /** {@inheritDoc} */
    @Override
    protected void configureFileEndings (final boolean detectPerformances)
    {
        final Set<String> endings = new TreeSet<> ();
        for (final AbstractDetector<?> detector: this.detectors)
            if (!detectPerformances || detector.supportsPerformances ())
            {
                detector.prepareDelegation (this.sourceFolder, detectPerformances);
                Collections.addAll (endings, detector.getActiveFileEndings ());
            }
        this.fileEndings = endings.toArray (new String [endings.size ()]);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void initDetection ()
    {
        this.isoContentExtractor.dispose ();
        this.formatFolders.clear ();
        this.usedSampleFolders.clear ();
        this.folderDepth = 0;
        for (final AbstractDetector<?> detector: this.detectors)
            detector.initDetection ();
    }


    /** {@inheritDoc} */
    @Override
    public void cancel ()
    {
        super.cancel ();
        for (final AbstractDetector<?> detector: this.detectors)
            detector.cancel ();
        this.sampleFileDetector.cancel ();
    }


    /** {@inheritDoc} */
    @Override
    public void shutdown ()
    {
        this.isoContentExtractor.dispose ();
        super.shutdown ();
    }


    /** {@inheritDoc} */
    @Override
    public synchronized Optional<IMultisampleSource> readSource (final File sourceFolder, final File sourceFile, final int indexInFile, final boolean detectPerformances)
    {
        // The sample files of a folder must not be mixed up with the other sources which are found
        // in the folder or its sub-folders
        if (sourceFile.isDirectory ())
        {
            this.sourceFolder = sourceFolder;
            this.detectPerformances = detectPerformances;
            if (this.findFolderDetector (sourceFile).isEmpty ())
            {
                final List<IMultisampleSource> sources = this.readSampleFiles (sourceFile, this.findSampleFiles (sourceFile), sourceFolder);
                return indexInFile < sources.size () ? Optional.of (sources.get (indexInFile)) : Optional.empty ();
            }
        }

        return super.readSource (sourceFolder, sourceFile, indexInFile, detectPerformances);
    }

    // -----------------------------------------------------------
    // Searching
    // -----------------------------------------------------------


    /** {@inheritDoc} */
    @Override
    protected void detect (final File folder)
    {
        this.folderDepth++;
        try
        {
            super.detect (folder);
        }
        finally
        {
            this.folderDepth--;
        }

        // All files must have been read to know which samples they use
        if (this.folderDepth == 0 && this.settingsConfiguration.isConvertSampleFiles () && !this.detectPerformances)
            this.detectSampleFolders (folder);
    }


    /** {@inheritDoc} */
    @Override
    protected void detectFiles (final List<File> files)
    {
        final List<File> formatFiles = new ArrayList<> ();
        final Map<File, List<File>> sampleFiles = new TreeMap<> ();
        final Set<String> sampleEndings = this.getSampleFileEndings ();
        for (final File file: files)
            if (!this.matchesFileEnding (file) && hasEnding (file, sampleEndings))
                sampleFiles.computeIfAbsent (file.getParentFile (), _ -> new ArrayList<> ()).add (file);
            else
                formatFiles.add (file);

        super.detectFiles (formatFiles);

        for (final Map.Entry<File, List<File>> entry: sampleFiles.entrySet ())
            this.deliverSampleFiles (entry.getKey (), entry.getValue ());
    }


    /** {@inheritDoc} */
    @Override
    protected Optional<List<File>> listFiles (final File folder, final String... endings)
    {
        // The files of some folders belong together and are read as a whole
        final Optional<AbstractDetector<?>> folderDetector = this.findFolderDetector (folder);
        if (folderDetector.isPresent ())
        {
            if (folderDetector.get () instanceof ASeriesDetector)
                return Optional.of (Collections.singletonList (folder));

            final Optional<List<File>> files = super.listFiles (folder, endings);
            if (files.isEmpty ())
                return files;
            final List<File> result = new ArrayList<> ();
            result.add (folder);
            for (final File file: files.get ())
                if (!Su700Volume.isVolumeFile (file))
                    result.add (file);
            return Optional.of (result);
        }

        // Already read together with the parent folder
        if (Su700Volume.isSubFolder (folder))
            return Optional.of (Collections.emptyList ());

        return super.listFiles (folder, endings);
    }


    /** {@inheritDoc} */
    @Override
    protected boolean matchesFileEnding (final File file)
    {
        for (final AbstractDetector<?> detector: this.detectors)
            if ((!this.detectPerformances || detector.supportsPerformances ()) && detector.isSource (file))
                return true;
        return false;
    }


    /**
     * Find the detector which reads the given folder as a whole.
     *
     * @param folder The folder
     * @return The detector, empty if it is a normal folder
     */
    private Optional<AbstractDetector<?>> findFolderDetector (final File folder)
    {
        if (this.detectPerformances)
            return Optional.empty ();
        final AbstractDetector<?> aSeriesDetector = this.getDetector (ASeriesDetector.class);
        if (aSeriesDetector.isSource (folder))
            return Optional.of (aSeriesDetector);
        final AbstractDetector<?> su700Detector = this.getDetector (Su700Detector.class);
        return !Su700Volume.isSubFolder (folder) && su700Detector.isSource (folder) ? Optional.of (su700Detector) : Optional.empty ();
    }

    // -----------------------------------------------------------
    // Reading
    // -----------------------------------------------------------


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        return this.readPresets (sourceFile, this.sourceFolder);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IPerformanceSource> readPerformanceFile (final File sourceFile)
    {
        return this.readPerformances (sourceFile, this.sourceFolder);
    }


    /**
     * Read all presets of a file.
     *
     * @param sourceFile The file or folder
     * @param rootFolder The folder which is the reference for all sub-path calculations
     * @return The presets
     */
    private List<IMultisampleSource> readPresets (final File sourceFile, final File rootFolder)
    {
        final Identification identification = this.identify (sourceFile);
        if (!this.checkIdentification (sourceFile, identification))
            return Collections.emptyList ();

        final List<IMultisampleSource> results = new ArrayList<> ();
        if (identification.isoFormat == IsoFormat.ISO_9660 && identification.detectors.isEmpty ())
        {
            final Optional<File> contentFolder = this.extractIsoContent (sourceFile);
            if (contentFolder.isEmpty ())
                return results;
            for (final File file: this.findSourceFiles (contentFolder.get ()))
            {
                if (this.waitForDelivery ())
                    break;
                this.notifier.log (IDS_NOTIFY_ANALYZING, getRelativePath (contentFolder.get (), file));
                results.addAll (this.readPresets (file, contentFolder.get ()));
            }
            if (this.settingsConfiguration.isConvertSampleFiles ())
                for (final File folder: this.findUnrelatedSampleFolders (contentFolder.get ()))
                    results.addAll (this.readSampleFiles (folder, this.findSampleFiles (folder), contentFolder.get ()));
            for (final IMultisampleSource multisampleSource: results)
                moveToIso (multisampleSource, sourceFile, rootFolder);
            return results;
        }

        if (identification.isoFormat == IsoFormat.EMU3)
            results.addAll (this.readEmuDisk (sourceFile, rootFolder));
        else
            for (final AbstractDetector<?> detector: identification.detectors)
            {
                detector.prepareDelegation (rootFolder, false);
                results.addAll (detector.readDelegatedPresets (sourceFile));
            }

        if (this.settingsConfiguration.isConvertSampleFiles ())
            this.collectUsedSampleFolders (results);
        return results;
    }


    /**
     * Read all performances of a file.
     *
     * @param sourceFile The file
     * @param rootFolder The folder which is the reference for all sub-path calculations
     * @return The performances
     */
    private List<IPerformanceSource> readPerformances (final File sourceFile, final File rootFolder)
    {
        final Identification identification = this.identify (sourceFile);
        if (!this.checkIdentification (sourceFile, identification))
            return Collections.emptyList ();

        final List<IPerformanceSource> results = new ArrayList<> ();
        if (identification.isoFormat == IsoFormat.ISO_9660 && identification.detectors.isEmpty ())
        {
            final Optional<File> contentFolder = this.extractIsoContent (sourceFile);
            if (contentFolder.isEmpty ())
                return results;
            for (final File file: this.findSourceFiles (contentFolder.get ()))
            {
                if (this.waitForDelivery ())
                    break;
                this.notifier.log (IDS_NOTIFY_ANALYZING, getRelativePath (contentFolder.get (), file));
                results.addAll (this.readPerformances (file, contentFolder.get ()));
            }
            for (final IPerformanceSource performanceSource: results)
                for (final IInstrumentSource instrumentSource: performanceSource.getInstruments ())
                    moveToIso (instrumentSource.getMultisampleSource (), sourceFile, rootFolder);
            return results;
        }

        for (final AbstractDetector<?> detector: identification.detectors)
            if (detector.supportsPerformances ())
            {
                detector.prepareDelegation (rootFolder, true);
                results.addAll (detector.readDelegatedPerformances (sourceFile));
            }
            else if (identification.isoFormat != IsoFormat.EMU3)
                this.notifier.log ("IDS_ALL_NO_PERFORMANCES", detector.getName ());
        return results;
    }


    /**
     * Read an image which uses the proprietary E-mu disk filesystem. The Emulator III and the EOS
     * samplers both write it, and neither of them can read the banks of the other, so both are
     * tried on the same image. Reporting is left to this method, since a format which finds nothing
     * only means that the image belongs to the other one.
     *
     * @param sourceFile The image file
     * @param rootFolder The folder which is the reference for all sub-path calculations
     * @return The multi-sample sources of whichever format the image holds
     */
    private List<IMultisampleSource> readEmuDisk (final File sourceFile, final File rootFolder)
    {
        final Emulator3Detector emulator3Detector = this.getDetector (Emulator3Detector.class);
        final Emulator4Detector emulator4Detector = this.getDetector (Emulator4Detector.class);
        emulator3Detector.prepareDelegation (rootFolder, false);
        emulator4Detector.prepareDelegation (rootFolder, false);

        try
        {
            // Reading the files of an image reads all of their content, which is the whole image
            // for a full library CD-ROM. Both formats are offered the same files, otherwise the
            // format which is tried second reads the image a second time
            final List<Emu3DiskImage.ImageFile> imageFiles = Emu3DiskImage.readFiles (sourceFile);
            final List<IMultisampleSource> results = new ArrayList<> (emulator4Detector.readImageBanks (sourceFile, imageFiles));
            results.addAll (emulator3Detector.readImageBanks (sourceFile, imageFiles));
            if (results.isEmpty ())
                this.notifier.logError ("IDS_ISO_NO_EMU_BANKS", sourceFile.getName ());
            return results;
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }

    // -----------------------------------------------------------
    // Identification
    // -----------------------------------------------------------


    /**
     * Identify the format of a file.
     *
     * @param sourceFile The file or folder
     * @return The detected format
     */
    private Identification identify (final File sourceFile)
    {
        if (sourceFile.isDirectory ())
        {
            final Optional<AbstractDetector<?>> folderDetector = this.findFolderDetector (sourceFile);
            return new Identification (null, folderDetector.isPresent () ? List.of (folderDetector.get ()) : Collections.emptyList ());
        }

        if (hasEnding (sourceFile, DISK_IMAGE_ENDINGS))
        {
            final IsoFormat isoFormat = DiskImageIdentifier.identify (sourceFile);
            return new Identification (isoFormat, this.getDiskImageDetectors (sourceFile, isoFormat));
        }

        if (FormatIdentifier.isAmbiguous (sourceFile))
        {
            final Optional<Class<? extends AbstractDetector<?>>> detectorClass = FormatIdentifier.identify (sourceFile);
            return new Identification (null, detectorClass.isPresent () ? List.of (this.getDetector (detectorClass.get ())) : Collections.emptyList ());
        }

        for (final AbstractDetector<?> detector: this.detectors)
            if ((!this.detectPerformances || detector.supportsPerformances ()) && detector.isSource (sourceFile))
                return new Identification (null, List.of (detector));
        return new Identification (null, Collections.emptyList ());
    }


    /**
     * Get the detectors which read the given format of a disk image.
     *
     * @param sourceFile The disk image
     * @param isoFormat The format
     * @return The detectors, empty if there is none
     */
    private List<AbstractDetector<?>> getDiskImageDetectors (final File sourceFile, final IsoFormat isoFormat)
    {
        return switch (isoFormat)
        {
            case AKAI_MPC2000, AKAI_MPC2000XL -> List.of (this.getDetector (AkaiMPC2000Detector.class));
            case AKAI_MPC60 -> List.of (this.getDetector (AkaiMPC60Detector.class));
            case AKAI_S900 -> List.of (this.getDetector (AkaiS900Detector.class));
            case AKAI_S1000_S1100, AKAI_S3000 -> List.of (this.getDetector (AkaiS1000Detector.class));
            case CASIO_FZ -> List.of (this.getDetector (CasioFZDetector.class));
            case EMAX -> List.of (this.getDetector (EmaxDetector.class));
            case EMU3 -> List.of (this.getDetector (Emulator4Detector.class), this.getDetector (Emulator3Detector.class));
            case EMULATOR_1 -> List.of (this.getDetector (Emulator1Detector.class));
            case EMULATOR_2 -> List.of (this.getDetector (Emulator2Detector.class));
            case ENSONIQ -> List.of (this.getDetector (EnsoniqEpsAsrDetector.class));
            case ENSONIQ_MIRAGE -> List.of (this.getDetector (MirageDetector.class));
            case FAIRLIGHT_CMI -> List.of (this.getDetector (FairlightCmi3Detector.class));
            // Most samplers have their own CD-ROM format, the Yamaha A-series is an exception
            case ISO_9660 -> ASeriesCdRom.isCdRom (sourceFile) ? List.of (this.getDetector (ASeriesDetector.class)) : Collections.emptyList ();
            case KORG_DSS1 -> List.of (this.getDetector (DSS1Detector.class));
            case ROLAND_S5XX -> List.of (this.getDetector (S5xxDetector.class));
            case ROLAND_S7XX -> List.of (this.getDetector (S770Detector.class));
            case YAMAHA_A_SERIES -> this.getYamahaDetectors (sourceFile);
            case YAMAHA_SU700 -> List.of (this.getDetector (Su700Detector.class));
            case UNKNOWN -> Collections.emptyList ();
        };
    }


    /**
     * The hard disks of the A-series and the SU700 have the same format and one disk can contain
     * the files of both.
     *
     * @param sourceFile The disk image
     * @return The detectors
     */
    private List<AbstractDetector<?>> getYamahaDetectors (final File sourceFile)
    {
        final AbstractDetector<?> aSeriesDetector = this.getDetector (ASeriesDetector.class);
        final AbstractDetector<?> su700Detector = this.getDetector (Su700Detector.class);
        return switch (Su700Volume.getContentType (sourceFile, this.notifier))
        {
            case ONLY_SU700 -> List.of (su700Detector);
            case BOTH -> List.of (aSeriesDetector, su700Detector);
            case NO_SU700 -> List.of (aSeriesDetector);
        };
    }


    /**
     * Report files which cannot be read.
     *
     * @param sourceFile The file
     * @param identification The result of the identification
     * @return True if the file can be read
     */
    private boolean checkIdentification (final File sourceFile, final Identification identification)
    {
        final boolean isPlainIso = identification.isoFormat == IsoFormat.ISO_9660;
        if (identification.detectors.isEmpty () && !isPlainIso)
        {
            // It is only an error if the user explicitly selected the file
            if (this.folderDepth == 0)
                this.notifier.logError ("IDS_ALL_NOT_IDENTIFIED", sourceFile.getName ());
            else
                this.notifier.log ("IDS_ALL_NOT_IDENTIFIED", sourceFile.getName ());
            return false;
        }

        this.formatFolders.add (getCanonicalFile (sourceFile.isDirectory () ? sourceFile : sourceFile.getParentFile ()));

        if (identification.isoFormat == null)
        {
            this.notifier.log ("IDS_ALL_DETECTED_FORMAT", identification.detectors.get (0).getName ());
            return true;
        }

        this.notifier.log ("IDS_ALL_DETECTED_FORMAT", IsoFormat.getName (identification.isoFormat));
        if (isPlainIso || ANY_ENDING_FORMATS.contains (identification.isoFormat) || identification.detectors.get (0).isSource (sourceFile))
            return true;
        this.notifier.logError ("IDS_ALL_ENDING_NOT_SUPPORTED", IsoFormat.getName (identification.isoFormat), sourceFile.getName (), String.join (", ", identification.detectors.get (0).getActiveFileEndings ()));
        return false;
    }


    private <D extends AbstractDetector<?>> D getDetector (final Class<D> detectorClass)
    {
        for (final AbstractDetector<?> detector: this.detectors)
            if (detector.getClass ().equals (detectorClass))
                return detectorClass.cast (detector);
        throw new IllegalArgumentException (detectorClass.getName ());
    }

    // -----------------------------------------------------------
    // Plain CD-ROM images
    // -----------------------------------------------------------


    /**
     * Extract the content of a plain CD-ROM image into a temporary folder.
     *
     * @param sourceFile The image
     * @return The folder, empty if the image contains no file of a supported format
     */
    private Optional<File> extractIsoContent (final File sourceFile)
    {
        final Set<String> endings = new HashSet<> (Arrays.asList (this.fileEndings));
        endings.addAll (this.getSampleFileEndings ());
        try
        {
            final Optional<File> folder = this.isoContentExtractor.extract (sourceFile, endings, this::isCancelled, () -> this.notifier.log ("IDS_ALL_EXTRACTING_ISO"));
            if (folder.isEmpty () && !this.isCancelled ())
                this.notifier.log ("IDS_ALL_NOTHING_IN_ISO", sourceFile.getName ());
            return folder;
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Optional.empty ();
        }
    }


    /**
     * Find all files of the supported formats in a folder and its sub-folders.
     *
     * @param folder The folder
     * @return The files and folders which are read as a whole
     */
    private List<File> findSourceFiles (final File folder)
    {
        final Optional<AbstractDetector<?>> folderDetector = this.findFolderDetector (folder);
        if (folderDetector.isPresent () && folderDetector.get () instanceof ASeriesDetector)
            return Collections.singletonList (folder);

        final List<File> files = new ArrayList<> ();
        if (Su700Volume.isSubFolder (folder))
            return files;
        if (folderDetector.isPresent ())
            files.add (folder);

        final Set<String> endings = Set.of (this.fileEndings);
        for (final File child: listSorted (folder))
            if (child.isDirectory ())
                files.addAll (this.findSourceFiles (child));
            else if (hasEnding (child, endings) && !child.getName ().startsWith ("._") && !(folderDetector.isPresent () && Su700Volume.isVolumeFile (child)))
                files.add (child);
        return files;
    }


    /**
     * Change the source of a multi-sample, which was read from an extracted file, to the CD-ROM
     * image. The folders of the CD-ROM become sub-folders of a folder with the name of the image.
     *
     * @param multisampleSource The multi-sample
     * @param isoFile The CD-ROM image
     * @param rootFolder The folder which is the reference for all sub-path calculations
     */
    private static void moveToIso (final IMultisampleSource multisampleSource, final File isoFile, final File rootFolder)
    {
        final String [] innerPath = multisampleSource.getSubPath ();
        final String [] outerPath = AudioFileUtils.createPathParts (isoFile.getParentFile (), rootFolder, multisampleSource.getName ());
        final List<String> path = new ArrayList<> (Arrays.asList (innerPath));
        // The last one is the extracted folder which has the name of the image
        if (path.size () < 2)
            path.add (FileUtils.getNameWithoutType (isoFile));
        path.addAll (Arrays.asList (outerPath).subList (1, outerPath.length));
        multisampleSource.setSubPath (path.toArray (new String [path.size ()]));
        multisampleSource.setFolder (isoFile);
    }

    // -----------------------------------------------------------
    // Sample files
    // -----------------------------------------------------------


    /**
     * Convert the sample files which are not related to a file of one of the formats.
     *
     * @param rootFolder The folder to search including its sub-folders
     */
    private void detectSampleFolders (final File rootFolder)
    {
        for (final File folder: this.findUnrelatedSampleFolders (rootFolder))
        {
            if (this.waitForDelivery ())
                return;
            this.deliverSampleFiles (folder, this.findSampleFiles (folder));
        }
    }


    private void deliverSampleFiles (final File folder, final List<File> files)
    {
        this.notifier.log (IDS_NOTIFY_ANALYZING, folder.getAbsolutePath ());
        final List<IMultisampleSource> multisampleSources = this.readSampleFiles (folder, files, this.sourceFolder);
        for (final IMultisampleSource multisampleSource: multisampleSources)
            if (!this.isCancelled ())
                this.multisampleSourceConsumer.accept (multisampleSource);
        this.notifier.sourceFileRead (multisampleSources.size ());
    }


    private List<IMultisampleSource> readSampleFiles (final File folder, final List<File> files, final File rootFolder)
    {
        this.sampleFileDetector.prepareDelegation (rootFolder, false);
        return this.sampleFileDetector.readFolder (folder, files);
    }


    /**
     * Find all folders with sample files which are not related to a file of one of the formats. A
     * folder is related if it or its parent folder contains such a file or a sample which is used
     * by such a file. The first also covers files which could not be read.
     *
     * @param folder The folder to search including its sub-folders
     * @return The folders
     */
    private List<File> findUnrelatedSampleFolders (final File folder)
    {
        final List<File> folders = new ArrayList<> ();
        if (this.isCancelled ())
            return folders;

        for (final File child: listSorted (folder))
            if (child.isDirectory ())
                folders.addAll (this.findUnrelatedSampleFolders (child));

        final File canonicalFolder = getCanonicalFile (folder);
        if (!this.isRelatedFolder (canonicalFolder) && !this.isRelatedFolder (canonicalFolder.getParentFile ()) && !this.findSampleFiles (folder).isEmpty ())
            folders.add (folder);
        return folders;
    }


    private boolean isRelatedFolder (final File canonicalFolder)
    {
        return this.usedSampleFolders.contains (canonicalFolder) || this.formatFolders.contains (canonicalFolder);
    }


    private List<File> findSampleFiles (final File folder)
    {
        final Set<String> endings = this.getSampleFileEndings ();
        final List<File> files = new ArrayList<> ();
        for (final File child: listSorted (folder))
            if (child.isFile () && hasEnding (child, endings) && !child.getName ().startsWith ("._"))
                files.add (child);
        return files;
    }


    /**
     * Get the endings of the sample files to convert.
     *
     * @return The endings of the types which are selected in the settings of the sample files,
     *         empty if sample files should not be converted
     */
    private Set<String> getSampleFileEndings ()
    {
        final Set<String> endings = new HashSet<> ();
        if (this.settingsConfiguration.isConvertSampleFiles () && !this.detectPerformances)
            for (final SampleFileType sampleFileType: this.sampleFileDetector.getSettings ().getSampleFileTypes ())
                Collections.addAll (endings, sampleFileType.getFileEndings ());
        return endings;
    }


    /**
     * Remember the folders of all samples which are used by the given multi-samples.
     *
     * @param multisampleSources The multi-samples
     */
    private void collectUsedSampleFolders (final List<IMultisampleSource> multisampleSources)
    {
        final Set<File> folders = new HashSet<> ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
            for (final IGroup group: multisampleSource.getGroups ())
                for (final ISampleZone zone: group.getSampleZones ())
                {
                    final Optional<ISampleData> sampleData = zone.getSampleData ();
                    if (sampleData.isPresent () && sampleData.get () instanceof final AbstractFileSampleData fileSampleData && fileSampleData.getSampleFile ().isPresent ())
                        folders.add (fileSampleData.getSampleFile ().get ().getAbsoluteFile ().getParentFile ());
                }
        for (final File folder: folders)
            this.usedSampleFolders.add (getCanonicalFile (folder));
    }

    // -----------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------


    private static File [] listSorted (final File folder)
    {
        final File [] children = folder.listFiles ();
        if (children == null)
            return new File [0];
        Arrays.sort (children, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));
        return children;
    }


    private static boolean hasEnding (final File file, final Set<String> endings)
    {
        final String name = file.getName ().toLowerCase (Locale.US);
        for (final String ending: endings)
            if (name.endsWith (ending))
                return true;
        return false;
    }


    private static String getRelativePath (final File folder, final File file)
    {
        return folder.toPath ().relativize (file.toPath ()).toString ();
    }


    private static File getCanonicalFile (final File file)
    {
        try
        {
            return file.getCanonicalFile ();
        }
        catch (final IOException _)
        {
            return file.getAbsoluteFile ();
        }
    }
}
