// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.creator.ICreator;
import de.mossgrabers.convertwithmoss.core.detector.IDetector;
import de.mossgrabers.convertwithmoss.project.core.ProjectCLI;
import de.mossgrabers.tools.ui.EndApplicationException;
import de.mossgrabers.tools.ui.Functions;
import picocli.CommandLine;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Model.OptionSpec;
import picocli.CommandLine.Model.PositionalParamSpec;
import picocli.CommandLine.ParseResult;


/**
 * The back-end for the conversion process started from a Command Line Interface (CLI).
 *
 * @author Jürgen Moßgraber
 */
public class CLIBackend implements INotifier
{
    /** Everything was converted. */
    private static final int          EXIT_CODE_OK              = 0;
    /** At least one file could not be converted. */
    private static final int          EXIT_CODE_FAILED          = 1;
    /** This is also the exit code of picocli for wrong arguments. */
    private static final int          EXIT_CODE_WRONG_ARGUMENTS = 2;

    private static final String       TYPE_PROJECT              = "project";
    /** The options, besides the processing ones, which cannot be used for projects. */
    private static final Set<String>  MULTI_SAMPLE_OPTIONS      = Set.of ("-cf", "-l", "-ad", "-cp", "-cl");

    private static final Set<Integer> ALLOWED_FREQUENCIES       = new HashSet<> ();
    private static final Set<Integer> ALLOWED_BIT_DEPTHS        = new HashSet<> ();
    static
    {
        ALLOWED_FREQUENCIES.add (Integer.valueOf (48000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (44100));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (32000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (31250));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (30000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (28000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (27000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (24000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (22050));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (16000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (12000));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (11025));
        ALLOWED_FREQUENCIES.add (Integer.valueOf (8000));

        ALLOWED_BIT_DEPTHS.add (Integer.valueOf (24));
        ALLOWED_BIT_DEPTHS.add (Integer.valueOf (16));
        ALLOWED_BIT_DEPTHS.add (Integer.valueOf (8));
    }

    private final Map<String, IDetector<?>> detectorsByName = new HashMap<> ();
    private final Map<String, ICreator<?>>  creatorsByName  = new HashMap<> ();
    private volatile boolean                hasFinished     = false;
    private volatile boolean                hasFailed       = false;
    /** True if there was an error since the last source file was read. */
    private boolean                         hasError        = false;
    private final ConverterBackend          backend;


    /**
     * Constructor.
     */
    public CLIBackend ()
    {
        this.backend = new ConverterBackend (this);

        for (final IDetector<?> detector: this.backend.getDetectors ())
            this.detectorsByName.put (detector.getPrefix ().toLowerCase (), detector);
        for (final ICreator<?> creator: this.backend.getCreators ())
            this.creatorsByName.put (creator.getPrefix ().toLowerCase (), creator);
    }


    /**
     * Parse the given command line arguments and executes a conversion.
     *
     * @param arguments The arguments
     */
    public void parseCommandLine (final String [] arguments)
    {
        try
        {
            initStrings ();

            final CommandSpec spec = CommandSpec.create ().name ("ConvertWithMoss");
            spec.mixinStandardHelpOptions (true).version (Functions.getMessage ("TITLE"));

            spec.addOption (OptionSpec.builder ("-s", "--source").paramLabel ("SOURCE").type (String.class).description ("The source format.").required (true).build ());
            spec.addOption (OptionSpec.builder ("-d", "--destination").paramLabel ("DESTINATION").type (String.class).description ("The destination format.").required (true).build ());
            spec.addOption (OptionSpec.builder ("-t", "--type").paramLabel ("TYPE").type (String.class).description ("Set to either 'preset' (the default if absent), 'performance' or 'project' (without the quotes). Use 'project' to convert DAW projects, which have their own source and destination formats.").build ());
            spec.addOption (OptionSpec.builder ("-a", "--analyze").paramLabel ("ANALYZE").description ("If present, only analyzes the potential source files.").build ());
            spec.addOption (OptionSpec.builder ("-ad", "--analyze-details").paramLabel ("ANALYZE_DETAILS").description ("Like --analyze, but additionally logs for every found multi-sample what it contains: the mapping of its zones, the sample format, loops, envelopes, LFOs and the filter. Only attributes which a source actually uses are logged, so searching the output finds the source files which use a specific feature.").build ());
            spec.addOption (OptionSpec.builder ("-cp", "--check-pitch").paramLabel ("CHECK_PITCH").description ("If present, the pitch of the samples is measured and a note is logged for every multi-sample whose samples sound away from their root keys.").build ());
            spec.addOption (OptionSpec.builder ("-cl", "--check-loops").paramLabel ("CHECK_LOOPS").description ("If present, the loops are measured and a note is logged for every multi-sample with loops which wrap with an audible step.").build ());
            spec.addOption (OptionSpec.builder ("-f", "--flat").paramLabel ("FLAT").description ("If present, the folder structure is not recreated in the output folder.").build ());
            spec.addOption (OptionSpec.builder ("-cf", "--category-folders").paramLabel ("CATEGORY_FOLDERS").description ("If present, the created files are sorted into folders which are named by their category, e.g. 'Piano'. The folder structure is recreated in these folders, combine it with -f to prevent it. Libraries are not affected.").build ());
            spec.addOption (OptionSpec.builder ("-l", "--library").paramLabel ("LIBRARY").type (String.class).description ("Name for the library. Set to create a library.").build ());
            spec.addOption (OptionSpec.builder ("-p").paramLabel ("KEY=VALUE").description ("Key-value pairs in the form -pkey1=value1,key2=value2,...").required (false).arity ("0..*").type (Map.class).auxiliaryTypes (String.class, String.class).defaultValue (null).build ());
            spec.addOption (OptionSpec.builder ("-P", "--machine-progress").paramLabel ("MACHINE_PROGRESS").description ("If present, the progress of the conversion is additionally written to the error output in a machine-readable form ('CWM_PROGRESS pct=<0..100> phase=<token> detail=<text>'), which allows a hosting application to display it. Can also be requested by setting the environment variable CWM_MACHINE_PROGRESS to 1.").build ());

            // Processing parameters
            spec.addOption (OptionSpec.builder ("-Ze", "--ProcessEnable").paramLabel ("PROCESS_ENABLE").type (Boolean.class).description ("Enables processing if set to true.").build ());
            spec.addOption (OptionSpec.builder ("-Zn", "--ProcessNormalize").paramLabel ("PROCESS_NORMALIZE").type (Boolean.class).description ("Enables normalization if set to true and processing is enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zm", "--ProcessMakeMono").paramLabel ("PROCESS_MAKE_MONO").type (Boolean.class).description ("Converts all samples to mono, if processing is enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zt", "--ProcessTrim").paramLabel ("PROCESS_TRIM").type (Boolean.class).description ("Trims the start and end of all samples, if processing is enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zx", "--ProcessMaxSamples").paramLabel ("PROCESS_MAX_SAMPLES").type (Integer.class).description ("Reduces the number of all samples to this maximum number, if processing is enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zb", "--ProcessBitDepth").paramLabel ("PROCESS_BIT_DEPTH").type (Integer.class).description ("Reduces the bit-depth of all samples to this maximum value, if processing is enabled. Valid numbers are: 8, 16 and 24").build ());
            spec.addOption (OptionSpec.builder ("-Zf", "--ProcessFrequency").paramLabel ("PROCESS_FREQUENCY").type (Integer.class).description ("Reduces the sample-rate of all samples to this maximum value, if processing is enabled. Valid numbers are: 48000, 44100, 32000, 31250, 30000, 28000, 27000, 24000, 22050, 16000, 12000, 11025 and 8000").build ());
            spec.addOption (OptionSpec.builder ("-Za", "--ProcessAlwaysResample").paramLabel ("PROCESS_ALWAYS_RESAMPLE").type (Boolean.class).description ("Does as well up-sampling to the set sample frequency and bit depth, if enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zl", "--ProcessLoopCrossfade").paramLabel ("PROCESS_LOOP_CROSSFADE").type (Integer.class).description ("Sets a fixed loop crossfade as a percentage. Valid values are 0-100.").build ());
            spec.addOption (OptionSpec.builder ("-Zlc", "--ProcessLoopCrossfadeClicking").paramLabel ("PROCESS_LOOP_CROSSFADE_CLICKING").type (Boolean.class).description ("Sets the loop crossfade of -Zl only on forward loops which still click at their wrap after snapping with -Zs, if enabled - loops which the snapping fixed get none - limited to the audio in front of the loop start, if processing is enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zs", "--ProcessSnapLoops").paramLabel ("PROCESS_SNAP_LOOPS").type (Boolean.class).description ("Moves the boundaries of forward loops which click at their wrap to a nearby zero-crossing or to where the waveform continues best, if processing is enabled.").build ());
            spec.addOption (OptionSpec.builder ("-Zu", "--ProcessUnrollLoops").paramLabel ("PROCESS_UNROLL_LOOPS").type (Boolean.class).description ("Converts alternating loops to forward loops which sound the same by adding the backwards played part to the sample, if processing is enabled. Use it for destinations which only support forward loops.").build ());
            spec.addOption (OptionSpec.builder ("-Zpa", "--ProcessTransposeToPitch").paramLabel ("PROCESS_TRANSPOSE_TO_PITCH").type (Boolean.class).description ("Transposes each multi-sample by the pitch measured in its samples, if processing is enabled. Overrides -Zp.").build ());
            spec.addOption (OptionSpec.builder ("-Zp", "--ProcessTranspose").paramLabel ("PROCESS_TRANSPOSE").type (Integer.class).description ("Transposes playback by the given number of semitones (-24 to 24) by moving the sample root keys, if processing is enabled. The key ranges are not changed.").build ());

            spec.addPositional (PositionalParamSpec.builder ().paramLabel ("SOURCE... DESTINATION_FOLDER").hideParamSyntax (true).type (List.class).auxiliaryTypes (File.class).index ("0..*").arity ("2..*").description ("The source folder to process or, instead, one or more source files to convert only these (e.g. by using a wildcard), followed by the destination folder to write to.").required (true).build ());

            final CommandLine commandLine = new CommandLine (spec);

            commandLine.setExecutionStrategy (this::run);
            System.exit (commandLine.execute (arguments));
        }
        catch (final Exception ex)
        {
            ex.printStackTrace ();
            System.exit (EXIT_CODE_FAILED);
        }
    }


    private int run (final ParseResult parseResult)
    {
        // Handle help or version information
        final Integer helpExitCode = CommandLine.executeHelpRequest (parseResult);
        if (helpExitCode != null)
            return helpExitCode.intValue ();

        if (parseResult.matchedOptionValue ('P', null) != null)
            MachineProgressReporter.activate ();

        // Basic setup
        final String sourceFormat = parseResult.matchedOptionValue ('s', "");
        final String destinationFormat = parseResult.matchedOptionValue ('d', "");

        if (TYPE_PROJECT.equalsIgnoreCase (parseResult.matchedOptionValue ('t', "")))
            return this.runProject (parseResult, sourceFormat, destinationFormat);

        final IDetector<?> detector = this.detectorsByName.get (sourceFormat.toLowerCase ());
        if (detector == null)
        {
            System.err.println (Functions.getMessage ("IDS_CLI_UNKNOWN_SOURCE_FORMAT", sourceFormat, this.detectorsByName.keySet ().toString ()));
            return EXIT_CODE_WRONG_ARGUMENTS;
        }
        final ICreator<?> creator = this.creatorsByName.get (destinationFormat.toLowerCase ());
        if (creator == null)
        {
            System.err.println (Functions.getMessage ("IDS_CLI_UNKNOWN_DESTINATION_FORMAT", destinationFormat, this.creatorsByName.keySet ().toString ()));
            return EXIT_CODE_WRONG_ARGUMENTS;
        }
        // Parameter options for the specific detector and creator
        final Map<String, String> parameters = parseResult.matchedOptionValue ('p', Collections.emptyMap ());
        if (!detector.getSettings ().checkSettingsCLI (this, parameters) || !creator.getSettings ().checkSettingsCLI (this, parameters))
            return EXIT_CODE_WRONG_ARGUMENTS;
        if (!parameters.isEmpty ())
        {
            final String [] detectorCliParameterNames = detector.getSettings ().getCLIParameterNames ();
            final String [] creatorCliParameterNames = creator.getSettings ().getCLIParameterNames ();
            System.err.println (Functions.getMessage ("IDS_CLI_UNKNOWN_PARAMETER", parameters.keySet ().iterator ().next (), Arrays.toString (detectorCliParameterNames), Arrays.toString (creatorCliParameterNames)));
            return EXIT_CODE_WRONG_ARGUMENTS;
        }

        final DetectSettings detectSettings = new DetectSettings ();

        // Processing parameters
        detectSettings.enableProcessing = parseResult.matchedOptionValue ("Ze", Boolean.FALSE).booleanValue ();
        detectSettings.enableNormalize = parseResult.matchedOptionValue ("Zn", Boolean.FALSE).booleanValue ();
        detectSettings.enableMakeMono = parseResult.matchedOptionValue ("Zm", Boolean.FALSE).booleanValue ();
        detectSettings.enableTrimSample = parseResult.matchedOptionValue ("Zt", Boolean.FALSE).booleanValue ();
        detectSettings.maxNumberOfSamples = parseResult.matchedOptionValue ("Zx", Integer.valueOf (-1)).intValue ();
        final Integer bitDepth = parseResult.matchedOptionValue ("Zb", Integer.valueOf (0));
        if (bitDepth != null && bitDepth.intValue () > 0)
        {
            if (!ALLOWED_BIT_DEPTHS.contains (bitDepth))
            {
                System.err.println (Functions.getMessage ("IDS_CLI_WRONG_BIT_DEPTH", bitDepth.toString ()));
                return EXIT_CODE_WRONG_ARGUMENTS;
            }
            detectSettings.reduceBitDepth = bitDepth.intValue ();
        }
        final Integer frequency = parseResult.matchedOptionValue ("Zf", Integer.valueOf (0));
        if (frequency != null && frequency.intValue () > 0)
        {
            if (!ALLOWED_FREQUENCIES.contains (frequency))
            {
                System.err.println (Functions.getMessage ("IDS_CLI_WRONG_FREQUENCY", frequency.toString ()));
                return EXIT_CODE_WRONG_ARGUMENTS;
            }
            detectSettings.reduceFrequency = frequency.intValue ();
        }
        detectSettings.alwaysResample = parseResult.matchedOptionValue ("Za", Boolean.FALSE).booleanValue ();
        detectSettings.loopCrossfades = parseResult.matchedOptionValue ("Zl", Integer.valueOf (-1)).intValue () + 1;
        detectSettings.crossfadeClicking = parseResult.matchedOptionValue ("Zlc", Boolean.FALSE).booleanValue ();
        detectSettings.snapLoopsToZero = parseResult.matchedOptionValue ("Zs", Boolean.FALSE).booleanValue ();
        detectSettings.unrollLoops = parseResult.matchedOptionValue ("Zu", Boolean.FALSE).booleanValue ();
        final Integer transpose = parseResult.matchedOptionValue ("Zp", Integer.valueOf (0));
        if (transpose != null && transpose.intValue () != 0)
        {
            if (Math.abs (transpose.intValue ()) > 24)
            {
                System.err.println (Functions.getMessage ("IDS_CLI_WRONG_TRANSPOSE", transpose.toString ()));
                return EXIT_CODE_WRONG_ARGUMENTS;
            }
            detectSettings.transposeSemitones = transpose.intValue ();
        }
        detectSettings.transposeToPitch = parseResult.matchedOptionValue ("Zpa", Boolean.FALSE).booleanValue ();

        // The destination may need to adjust or reject the processing options, e.g. because it
        // writes a fixed sample rate. The graphical interface asks it here as well (see MainFrame).
        if (detectSettings.enableProcessing && !creator.checkProcessingCompatibility (detectSettings))
            return EXIT_CODE_WRONG_ARGUMENTS;

        // Renaming option & folder check
        try
        {
            applyPaths (detectSettings, parseResult.matchedPositionalValue (0, Collections.<File> emptyList ()));
        }
        catch (final IllegalArgumentException ex)
        {
            System.err.println (ex.getMessage ());
            return EXIT_CODE_WRONG_ARGUMENTS;
        }

        final String type = parseResult.matchedOptionValue ('t', null);
        final boolean detectPerformances = "performance".equalsIgnoreCase (type);
        detectSettings.libraryName = parseResult.matchedOptionValue ('l', null);
        detectSettings.wantsMultipleFiles = detectSettings.libraryName != null;
        detectSettings.createFolderStructure = parseResult.matchedOptionValue ('f', null) == null;
        detectSettings.createCategoryFolders = parseResult.matchedOptionValue ("cf", null) != null;
        detectSettings.logAnalysisDetails = parseResult.matchedOptionValue ("ad", null) != null;
        detectSettings.checkSamplePitch = parseResult.matchedOptionValue ("cp", null) != null;
        detectSettings.checkLoopClicks = parseResult.matchedOptionValue ("cl", null) != null;
        final boolean onlyAnalyse = detectSettings.logAnalysisDetails || parseResult.matchedOptionValue ('a', null) != null;

        // Creating a library or a performance is an empty operation for a destination which does
        // not support it - everything detected would be collected and then silently dropped.
        // Therefore fail before the detection starts.
        if (!onlyAnalyse)
        {
            if (detectSettings.wantsMultipleFiles && !(detectPerformances ? creator.supportsPerformanceLibraries () : creator.supportsPresetLibraries ()))
            {
                System.err.println (Functions.getMessage ("IDS_CLI_NO_LIBRARY_SUPPORT", creator.getName ()));
                return EXIT_CODE_WRONG_ARGUMENTS;
            }
            if (detectPerformances && !(creator.supportsPerformances () || creator.supportsPerformanceLibraries ()))
            {
                System.err.println (Functions.getMessage ("IDS_CLI_NO_PERFORMANCE_SUPPORT", creator.getName ()));
                return EXIT_CODE_WRONG_ARGUMENTS;
            }
        }

        this.backend.detect (detector, creator, detectSettings, detectPerformances, onlyAnalyse);

        while (!this.hasFinished)
            try
            {
                Thread.sleep (10);
            }
            catch (final InterruptedException _)
            {
                Thread.currentThread ().interrupt ();
            }

        return this.hasFailed ? EXIT_CODE_FAILED : EXIT_CODE_OK;
    }


    /**
     * Convert DAW projects.
     *
     * @param parseResult The parsed command line
     * @param sourceFormat The name of the source format
     * @param destinationFormat The name of the destination format
     * @return The exit code
     */
    private int runProject (final ParseResult parseResult, final String sourceFormat, final String destinationFormat)
    {
        for (final OptionSpec option: parseResult.matchedOptions ())
        {
            final String optionName = option.shortestName ();
            if (MULTI_SAMPLE_OPTIONS.contains (optionName) || optionName.startsWith ("-Z"))
            {
                System.err.println (Functions.getMessage ("IDS_CLI_NOT_FOR_PROJECTS", optionName));
                return EXIT_CODE_WRONG_ARGUMENTS;
            }
        }

        final ProjectCLI projectCLI = new ProjectCLI (this);
        if (!projectCLI.configure (sourceFormat, destinationFormat, parseResult.matchedOptionValue ('p', Collections.emptyMap ())))
            return EXIT_CODE_WRONG_ARGUMENTS;

        final DetectSettings settings = new DetectSettings ();
        try
        {
            applyPaths (settings, parseResult.matchedPositionalValue (0, Collections.<File> emptyList ()));
        }
        catch (final IllegalArgumentException ex)
        {
            System.err.println (ex.getMessage ());
            return EXIT_CODE_WRONG_ARGUMENTS;
        }
        settings.createFolderStructure = parseResult.matchedOptionValue ('f', null) == null;

        return projectCLI.convert (settings, parseResult.matchedOptionValue ('a', null) != null) ? EXIT_CODE_OK : EXIT_CODE_FAILED;
    }


    /** {@inheritDoc} */
    @Override
    public void log (final String messageID, final String... replaceStrings)
    {
        System.out.print (Functions.getMessage (messageID, replaceStrings));
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final String messageID, final String... replaceStrings)
    {
        this.hasError = true;
        System.err.print (Functions.getMessage (messageID, replaceStrings));
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final String messageID, final Throwable throwable)
    {
        this.hasError = true;
        System.err.print (Functions.getMessage (messageID, throwable));
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final Throwable throwable)
    {
        this.hasError = true;
        System.err.print (throwable.getMessage ());
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final Throwable throwable, final boolean logExceptionStack)
    {
        this.hasError = true;
        String message = throwable.getMessage ();
        if (message == null)
            message = throwable.getClass ().getName ();
        if (logExceptionStack)
        {
            final StringBuilder sb = new StringBuilder (message).append ('\n');
            final StringWriter sw = new StringWriter ();
            final PrintWriter pw = new PrintWriter (sw);
            throwable.printStackTrace (pw);
            sb.append (sw.toString ()).append ('\n');
            message = sb.toString ();
        }
        System.err.println (message);
    }


    /** {@inheritDoc} */
    @Override
    public void logText (final String text)
    {
        System.out.print (text);
    }


    /** {@inheritDoc} */
    @Override
    public void sourceFileRead (final int numberOfSources)
    {
        // An error is only a warning if there is something to convert nevertheless
        if (this.hasError && numberOfSources == 0)
            this.hasFailed = true;
        this.hasError = false;
    }


    /** {@inheritDoc} */
    @Override
    public void conversionFailed ()
    {
        this.hasFailed = true;
    }


    /** {@inheritDoc} */
    @Override
    public void updateButtonStates (final boolean canClose)
    {
        // Not used
    }


    /** {@inheritDoc} */
    @Override
    public void finished (final boolean cancelled)
    {
        // Creates libraries if requested
        this.backend.finish (cancelled);

        this.hasFinished = true;
    }


    /**
     * Initialize the string resources.
     *
     * @throws EndApplicationException Could not read the string resources
     */
    private static void initStrings () throws EndApplicationException
    {
        try
        {
            Functions.init (ResourceBundle.getBundle ("Strings", Locale.getDefault ()), null, 400, 500);
        }
        catch (final MissingResourceException mre)
        {
            throw new EndApplicationException ("Strings.properties not found", mre);
        }
    }


    /**
     * Split the given paths into the source(s) and the destination folder, check them for existence
     * and apply them to the detection settings. The last path is always the destination folder. The
     * source is either one folder to search or one or more files to convert.
     *
     * @param detectSettings Where to apply the paths to
     * @param paths The source path(s) followed by the destination folder
     * @throws IllegalArgumentException One of the paths has a problem
     */
    private static void applyPaths (final DetectSettings detectSettings, final List<File> paths) throws IllegalArgumentException
    {
        final List<File> sources = paths.subList (0, paths.size () - 1);
        final File destinationFolder = paths.get (paths.size () - 1);

        // Check source folder or files
        final File firstSource = sources.get (0);
        if (sources.size () == 1 && firstSource.isDirectory ())
            detectSettings.sourceFolder = firstSource;
        else
        {
            for (final File source: sources)
            {
                if (!source.isFile ())
                    throw new IllegalArgumentException (Functions.getMessage ("IDS_NOTIFY_SOURCE_DOES_NOT_EXIST", source.getAbsolutePath ()));
                detectSettings.sourceFiles.add (source.getAbsoluteFile ());
            }
            // All sub-paths are calculated relative to the folder which contains the files
            detectSettings.sourceFolder = getCommonFolder (detectSettings.sourceFiles);
        }
        if (detectSettings.sourceFolder == null || !detectSettings.sourceFolder.isDirectory ())
            throw new IllegalArgumentException (Functions.getMessage ("IDS_NOTIFY_SOURCE_DOES_NOT_EXIST", firstSource.getAbsolutePath ()));

        // Check output folder
        if (!destinationFolder.exists () && !destinationFolder.mkdirs ())
            throw new IllegalArgumentException (Functions.getMessage ("IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED", destinationFolder.getAbsolutePath ()));
        if (!destinationFolder.isDirectory ())
            throw new IllegalArgumentException (Functions.getMessage ("IDS_NOTIFY_FOLDER_DESTINATION_NOT_A_FOLDER", destinationFolder.getAbsolutePath ()));
        detectSettings.outputFolder = destinationFolder;
    }


    /**
     * Get the deepest folder which contains all of the given files. This is simply the parent
     * folder if all files are located in the same folder, which is the normal case.
     *
     * @param files The files
     * @return The common folder or null if there is none
     */
    private static File getCommonFolder (final List<File> files)
    {
        File commonFolder = files.get (0).getParentFile ();
        for (final File file: files)
        {
            final String path = file.getParentFile ().getAbsolutePath ();
            while (commonFolder != null && !path.equals (commonFolder.getAbsolutePath ()) && !path.startsWith (commonFolder.getAbsolutePath () + File.separator))
                commonFolder = commonFolder.getParentFile ();
        }
        return commonFolder;
    }
}
