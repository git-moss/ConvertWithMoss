// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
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
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject.Field;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects the Sampler and Drum Machine devices in Bitwig Studio presets. Files must end with
 * <i>.bwpreset</i>.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigPresetDetector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String MULTI_SAMPLE_ENDING = ".multisample";


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BitwigPresetDetector (final INotifier notifier)
    {
        super ("Bitwig Preset", "BitwigPreset", notifier, new MetadataSettingsUI ("BitwigPreset"), ".bwpreset");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        final BitwigFile bitwigFile;
        try
        {
            bitwigFile = new BitwigFile (sourceFile);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }

        // The Samplers might be in other devices, e.g. an Instrument Layer
        final List<BitwigObject> devices = new ArrayList<> ();
        collectDevices (bitwigFile.getRootObject (), devices, Collections.newSetFromMap (new IdentityHashMap<> ()));
        if (devices.isEmpty ())
        {
            this.notifier.log ("IDS_BITWIG_NO_SAMPLER", sourceFile.getName ());
            return Collections.emptyList ();
        }

        final BitwigObject presetDevice = bitwigFile.getRootObject ().getObject (BitwigTag.PRESET_DEVICE);
        final Map<String, File> extractedFiles = new HashMap<> ();
        final BitwigSamplerReader reader = new BitwigSamplerReader (this.notifier, audioFile -> this.loadSample (sourceFile, audioFile, extractedFiles));
        final String presetName = FileUtils.getNameWithoutType (sourceFile);
        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        for (final BitwigObject device: devices)
        {
            if (this.waitForDelivery ())
                return Collections.emptyList ();
            final boolean isDrumMachine = BitwigSamplerReader.isDrumMachine (device);
            final List<IGroup> groups = isDrumMachine ? reader.readDrumMachine (device) : reader.readSampler (device);
            if (groups.isEmpty ())
                continue;
            final String deviceName = device.getString (BitwigTag.DEVICE_PRESET_NAME);
            final String name = devices.size () == 1 || deviceName.isBlank () ? presetName : presetName + " - " + deviceName;
            final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, name, groups);
            if (!isDrumMachine)
                multisampleSource.setPolyphony (BitwigSamplerReader.getPolyphony (device));
            if (presetDevice != null)
                updateMetadata (multisampleSource.getMetadata (), presetDevice);
            multisampleSources.add (multisampleSource);
        }
        return multisampleSources;
    }


    private static void updateMetadata (final IMetadata metadata, final BitwigObject device)
    {
        final String creator = device.getString (BitwigTag.DEVICE_CREATOR);
        if (!creator.isBlank ())
            metadata.setCreator (creator);
        final String description = device.getString (BitwigTag.DEVICE_DESCRIPTION);
        if (!description.isBlank ())
            metadata.setDescription (description);
        final String category = device.getString (BitwigTag.DEVICE_CATEGORY);
        if (!category.isBlank ())
            metadata.setCategory (category);
        final String tags = device.getString (BitwigTag.DEVICE_TAGS);
        if (!tags.isBlank ())
            metadata.setKeywords (tags.trim ().split ("\\s+"));
    }


    /**
     * Find all Samplers and Drum Machines.
     *
     * @param value The value to search, can be an object or a collection
     * @param devices Where to add the devices
     * @param visitedObjects The objects which were already searched
     */
    private static void collectDevices (final Object value, final List<BitwigObject> devices, final Set<BitwigObject> visitedObjects)
    {
        switch (value)
        {
            case final BitwigObject object:
                if (!visitedObjects.add (object))
                    return;
                final boolean isDrumMachine = BitwigSamplerReader.isDrumMachine (object);
                if (isDrumMachine || BitwigSamplerReader.isSampler (object))
                    devices.add (object);
                // The Samplers of the pads belong to the kit
                if (!isDrumMachine)
                    for (final Field field: object.getFields ())
                        collectDevices (field.value, devices, visitedObjects);
                return;

            case final Collection<?> list:
                for (final Object element: list)
                    collectDevices (element, devices, visitedObjects);
                return;

            case final Map<?, ?> map:
                collectDevices (map.values (), devices, visitedObjects);
                return;

            case null, default:
                return;
        }
    }


    /**
     * Load a sample. It is either stored in the preset, in a multi-sample file which is stored in
     * the preset or it is a file on the computer.
     *
     * @param presetFile The preset
     * @param audioFile The description of the sample
     * @param extractedFiles The files which were already extracted from the preset
     * @return The sample data
     * @throws IOException Could not load the sample
     */
    private ISampleData loadSample (final File presetFile, final BitwigObject audioFile, final Map<String, File> extractedFiles) throws IOException
    {
        final BitwigObject file = audioFile.getObject (BitwigTag.AUDIO_FILE);
        if (file == null)
            throw new FileNotFoundException (audioFile.getString (BitwigTag.AUDIO_NAME));

        final String path = file.getString (BitwigTag.FILE_PATH);
        final boolean isMultiSample = file.getString (BitwigTag.FILE_NAME).toLowerCase (Locale.US).endsWith (MULTI_SAMPLE_ENDING);
        if (!path.isBlank () && containsFile (presetFile, path))
        {
            if (isMultiSample)
                return this.createSampleData (extractFile (presetFile, path, extractedFiles), new File (audioFile.getString (BitwigTag.AUDIO_NAME)));
            final String lowerCasePath = path.toLowerCase (Locale.US);
            if (lowerCasePath.endsWith (".wav") || lowerCasePath.endsWith (".aif") || lowerCasePath.endsWith (".aiff"))
                return this.createSampleData (presetFile, new File (path));
            return createSampleData (extractFile (presetFile, path, extractedFiles), this.notifier);
        }

        // The sample is not stored in the preset
        final BitwigObject location = file.getObject (BitwigTag.FILE_LOCATION);
        File sampleFile = new File (location == null ? "" : location.getString (BitwigTag.LOCATION_PATH));
        if (!sampleFile.exists ())
            sampleFile = new File (presetFile.getParentFile (), file.getString (BitwigTag.FILE_NAME));
        if (!sampleFile.exists ())
            throw new FileNotFoundException (sampleFile.getName ());
        return isMultiSample ? this.createSampleData (sampleFile, new File (audioFile.getString (BitwigTag.AUDIO_NAME))) : createSampleData (sampleFile, this.notifier);
    }


    private static boolean containsFile (final File presetFile, final String path) throws IOException
    {
        try (final ZipFile zipFile = new ZipFile (presetFile))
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
     * @param presetFile The preset
     * @param path The path of the file in the preset
     * @param extractedFiles The files which were already extracted
     * @return The temporary file
     * @throws IOException Could not extract the file
     */
    private static File extractFile (final File presetFile, final String path, final Map<String, File> extractedFiles) throws IOException
    {
        final File existingFile = extractedFiles.get (path);
        if (existingFile != null)
            return existingFile;

        final File tempFile = File.createTempFile ("ConvertWithMoss-", path.substring (path.lastIndexOf ('.')));
        tempFile.deleteOnExit ();
        try (final ZipFile zipFile = new ZipFile (presetFile))
        {
            final ZipEntry entry = zipFile.getEntry (path);
            try (final InputStream in = new BufferedInputStream (zipFile.getInputStream (entry)))
            {
                Files.copy (in, tempFile.toPath (), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        extractedFiles.put (path, tempFile);
        return tempFile;
    }
}
