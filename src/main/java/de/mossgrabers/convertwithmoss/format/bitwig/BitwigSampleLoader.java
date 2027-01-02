// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.MachineProgressReporter;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.file.aiff.AiffFileSampleData;
import de.mossgrabers.convertwithmoss.file.sf2.Sf2File;
import de.mossgrabers.convertwithmoss.file.sf2.Sf2Instrument;
import de.mossgrabers.convertwithmoss.file.sf2.Sf2Preset;
import de.mossgrabers.convertwithmoss.file.sf2.Sf2SampleDescriptor;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigSamplerReader.ISampleLoader;
import de.mossgrabers.convertwithmoss.format.sf2.Sf2SampleData;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Loads the samples of the Samplers in a preset or project. They are stored in the preset, in the
 * folder of the project or somewhere else on the computer.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigSampleLoader implements ISampleLoader
{
    private final INotifier                                   notifier;
    private final File                                        sourceFile;
    /** The files which were extracted from the preset by their path. */
    private final Map<String, File>                           extractedFiles = new HashMap<> ();
    /** The samples of the SoundFonts by their name. */
    private final Map<File, Map<String, Sf2SampleDescriptor>> soundFonts     = new HashMap<> ();


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param sourceFile The preset or project
     */
    public BitwigSampleLoader (final INotifier notifier, final File sourceFile)
    {
        this.notifier = notifier;
        this.sourceFile = sourceFile;
    }


    /** {@inheritDoc} */
    @Override
    public ISampleData load (final BitwigObject audioFile) throws IOException
    {
        final BitwigObject file = audioFile.getObject (BitwigTag.AUDIO_FILE);
        if (file == null)
            throw new FileNotFoundException (audioFile.getString (BitwigTag.AUDIO_NAME));

        final String path = file.getString (BitwigTag.FILE_PATH);
        final String fileName = file.getString (BitwigTag.FILE_NAME);
        if (!path.isBlank () && this.containsFile (path))
        {
            if (hasEnding (path, ".wav", ".aif", ".aiff"))
                return createSampleData (this.sourceFile, new File (path));
            return this.loadSampleFile (this.extractFile (path), fileName, audioFile);
        }

        // The sample is not stored in the preset
        final Optional<File> sampleFile = findFile (this.sourceFile.getAbsoluteFile ().getParentFile (), file);
        if (sampleFile.isEmpty ())
            throw new FileNotFoundException (fileName);
        return this.loadSampleFile (sampleFile.get (), fileName, audioFile);
    }


    /**
     * Find a file which is not stored in the preset or project file.
     *
     * @param folder The folder which contains the preset or project
     * @param file The description of the file
     * @return The file, empty if it does not exist
     */
    public static Optional<File> findFile (final File folder, final BitwigObject file)
    {
        final List<File> candidates = new ArrayList<> ();
        // The samples of a project are in a sub-folder of the project
        final String path = file.getString (BitwigTag.FILE_PATH);
        if (!path.isBlank ())
            candidates.add (new File (folder, path));

        final List<BitwigObject> locations = new ArrayList<> ();
        locations.add (file.getObject (BitwigTag.FILE_LOCATION));
        final BitwigObject otherLocations = file.getObject (BitwigTag.FILE_OTHER_LOCATIONS);
        if (otherLocations != null)
            locations.addAll (otherLocations.getObjects (BitwigTag.LOCATION_LIST));
        for (final BitwigObject location: locations)
            if (location != null && !location.getString (BitwigTag.LOCATION_PATH).isBlank ())
                candidates.add (new File (location.getString (BitwigTag.LOCATION_PATH)));

        final String fileName = file.getString (BitwigTag.FILE_NAME);
        if (!fileName.isBlank ())
        {
            candidates.add (new File (folder, fileName));
            candidates.add (new File (folder, "samples/" + fileName));
        }
        return candidates.stream ().filter (File::isFile).findFirst ();
    }


    /**
     * Load a sample from a file, which can be an audio file or a file which contains several
     * samples.
     *
     * @param file The file
     * @param fileName The original name of the file
     * @param audioFile The description of the sample
     * @return The sample data
     * @throws IOException Could not load the sample
     */
    private ISampleData loadSampleFile (final File file, final String fileName, final BitwigObject audioFile) throws IOException
    {
        final String audioPath = audioFile.getString (BitwigTag.AUDIO_PATH);
        final String audioName = audioFile.getString (BitwigTag.AUDIO_NAME);
        if (hasEnding (fileName, ".multisample"))
            return createSampleData (file, new File (audioPath.isBlank () ? audioName : audioPath));
        if (!hasEnding (fileName, ".sf2"))
            return AbstractDetector.createSampleData (file, this.notifier);

        Map<String, Sf2SampleDescriptor> samples = this.soundFonts.get (file);
        if (samples == null)
        {
            samples = readSoundFont (file, fileName);
            this.soundFonts.put (file, samples);
        }
        final Sf2SampleDescriptor sample = samples.get (FileUtils.getNameWithoutType (audioName));
        if (sample == null)
            throw new FileNotFoundException (fileName + ": " + audioName);
        return new Sf2SampleData (sample);
    }


    /**
     * Get all samples of a SoundFont.
     *
     * @param file The file
     * @param fileName The original name of the file
     * @return The samples by their name
     * @throws IOException Could not read the SoundFont
     */
    private static Map<String, Sf2SampleDescriptor> readSoundFont (final File file, final String fileName) throws IOException
    {
        final Map<String, Sf2SampleDescriptor> samples = new HashMap<> ();
        try
        {
            for (final Sf2Preset preset: new Sf2File (file).getPresets ())
                for (int i = 0; i < preset.getZoneCount (); i++)
                {
                    final Sf2Instrument instrument = preset.getZone (i).getInstrument ();
                    if (instrument == null)
                        continue;
                    for (int n = 0; n < instrument.getZoneCount (); n++)
                    {
                        final Sf2SampleDescriptor sample = instrument.getZone (n).getSample ();
                        if (sample != null)
                            samples.putIfAbsent (sample.getName ().trim (), sample);
                    }
                }
        }
        catch (final ParseException ex)
        {
            throw new IOException (fileName + ": " + ex.getMessage (), ex);
        }
        return samples;
    }


    private static boolean hasEnding (final String name, final String... endings)
    {
        final String lowerCaseName = name.toLowerCase (Locale.US);
        for (final String ending: endings)
            if (lowerCaseName.endsWith (ending))
                return true;
        return false;
    }


    private boolean containsFile (final String path) throws IOException
    {
        try (final ZipFile zipFile = new ZipFile (this.sourceFile))
        {
            return zipFile.getEntry (path) != null;
        }
        catch (final ZipException _)
        {
            // There is no ZIP archive if the preset contains no samples
            return false;
        }
    }


    /**
     * Extract a file from the preset into a temporary file.
     *
     * @param path The path of the file in the preset
     * @return The temporary file
     * @throws IOException Could not extract the file
     */
    private File extractFile (final String path) throws IOException
    {
        final File existingFile = this.extractedFiles.get (path);
        if (existingFile != null)
            return existingFile;

        final File tempFile = File.createTempFile ("ConvertWithMoss-", path.substring (path.lastIndexOf ('.')));
        tempFile.deleteOnExit ();
        try (final ZipFile zipFile = new ZipFile (this.sourceFile))
        {
            final ZipEntry entry = zipFile.getEntry (path);
            try (final InputStream in = new BufferedInputStream (zipFile.getInputStream (entry)))
            {
                Files.copy (in, tempFile.toPath (), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        this.extractedFiles.put (path, tempFile);
        return tempFile;
    }


    private static ISampleData createSampleData (final File zipFile, final File sampleFile) throws IOException
    {
        final String name = sampleFile.getName ();
        final ISampleData sampleData;
        if (hasEnding (name, ".wav"))
            sampleData = new WavFileSampleData (zipFile, sampleFile);
        else if (hasEnding (name, ".aif", ".aiff"))
            sampleData = new AiffFileSampleData (zipFile, sampleFile);
        else
            throw new IOException (Functions.getMessage ("IDS_ERR_SOURCE_FORMAT_NOT_SUPPORTED", name));
        MachineProgressReporter.reportSample (sampleFile);
        return sampleData;
    }
}
