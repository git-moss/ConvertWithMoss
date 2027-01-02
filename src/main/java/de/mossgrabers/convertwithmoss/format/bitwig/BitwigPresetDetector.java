// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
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
            bitwigFile = new BitwigFile (sourceFile, this.notifier, "IDS_BITWIG_PRESET_VERSION");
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
            this.notifier.logError ("IDS_BITWIG_NO_SAMPLER", sourceFile.getName ());
            return Collections.emptyList ();
        }

        // The first versions stored the device directly
        final BitwigObject rootObject = bitwigFile.getRootObject ();
        final BitwigObject presetDevice = rootObject.getClassID () == BitwigTag.CLASS_DEVICE ? rootObject : rootObject.getObject (BitwigTag.PRESET_DEVICE);
        final BitwigSamplerReader reader = new BitwigSamplerReader (this.notifier, new BitwigSampleLoader (this.notifier, sourceFile));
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
        if (multisampleSources.isEmpty ())
            this.notifier.logError ("IDS_BITWIG_NO_SAMPLES", sourceFile.getName ());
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
}
