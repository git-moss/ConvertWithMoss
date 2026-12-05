// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.battery;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.convertwithmoss.format.ni.kontakt.KontaktDetector;
import de.mossgrabers.convertwithmoss.format.ni.kontakt.type.IKontaktFormat;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Detector for Native Instruments Battery kits. Battery 1 kits (*.kit) are XML documents. Battery 2
 * and 3 kits (*.kt2, *.kt3) use the Kontakt 2 respectively 4.2 instrument format and Battery 4 kits
 * (*.nbkt) the NI container format of Kontakt 5+. Each cell of the kit becomes a group of the
 * multi-sample.
 *
 * @author Jürgen Moßgraber
 */
public class BatteryDetector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String BATTERY                          = "Battery";
    private static final String IDS_NOTIFY_ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";
    private static final String ENDING_BATTERY1                  = ".kit";
    private static final String SAMPLE_FOLDER_POSTFIX            = " samples";

    private File                previousFolder                   = null;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BatteryDetector (final INotifier notifier)
    {
        super ("NI Battery", BATTERY, notifier, new MetadataSettingsUI (BATTERY), ENDING_BATTERY1, ".kt2", ".kt3", ".nbkt");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        final String fileName = sourceFile.getName ().toLowerCase ();
        if (fileName.endsWith (ENDING_BATTERY1))
            return this.readBattery1Kit (sourceFile);

        // Battery 2-4 are based on the Kontakt engine and store their kits in the Kontakt formats
        try (final RandomAccessFile fileAccess = new RandomAccessFile (sourceFile, "r"))
        {
            final IKontaktFormat format = KontaktDetector.detectFormat (this.notifier, fileAccess);
            final List<IMultisampleSource> result = format.readNKI (this.sourceFolder, sourceFile, fileAccess, this.settingsConfiguration);
            if (result.isEmpty ())
                this.notifier.logError ("IDS_NI_COULD_NOT_DETECT_GROUPS");

            for (final IMultisampleSource multisampleSource: result)
                this.updateMetadata (multisampleSource.getMetadata ());
            return result;
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ex, false);
        }
        return Collections.emptyList ();
    }


    /**
     * Read and parse a Battery 1 kit file.
     *
     * @param sourceFile The kit file
     * @return The parsed multi-sample source
     */
    private List<IMultisampleSource> readBattery1Kit (final File sourceFile)
    {
        try
        {
            final String content = this.loadTextFile (sourceFile).trim ();
            final Document document = XMLUtils.parseDocument (new InputSource (new StringReader (content)));
            final Optional<IMultisampleSource> multisampleSource = this.parseKit (sourceFile, document.getDocumentElement ());
            if (multisampleSource.isPresent ())
                return Collections.singletonList (multisampleSource.get ());
        }
        catch (final SAXException ex)
        {
            this.notifier.logError (IDS_NOTIFY_ERR_BAD_METADATA_FILE, ex);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
        }
        return Collections.emptyList ();
    }


    /**
     * Parse the kit element of a Battery 1 kit.
     *
     * @param sourceFile The kit file
     * @param kitElement The top element
     * @return The parsed multi-sample source
     * @throws IOException Could not read a sample
     */
    private Optional<IMultisampleSource> parseKit (final File sourceFile, final Element kitElement) throws IOException
    {
        if (!BatteryKitTag.ROOT.equals (kitElement.getNodeName ()))
        {
            this.notifier.logError (IDS_NOTIFY_ERR_BAD_METADATA_FILE, "Unknown Root");
            return Optional.empty ();
        }

        // The samples are stored in a folder next to the kit which is named after the kit, e.g.
        // 'Argon samples'
        final String kitName = FileUtils.getNameWithoutType (sourceFile);
        final File parentFolder = sourceFile.getParentFile ();
        final File sampleFolder = new File (parentFolder, kitName + SAMPLE_FOLDER_POSTFIX);
        final File sampleBaseFolder = sampleFolder.isDirectory () ? sampleFolder : parentFolder;

        final double kitGain = BatteryKitConstants.volumeToDb (XMLUtils.getDoubleAttribute (kitElement, BatteryKitTag.KIT_VOLUME, 1.0));

        final List<IGroup> groups = new ArrayList<> ();
        for (final Element slotElement: XMLUtils.getChildElementsByName (kitElement, BatteryKitTag.SAMPLE_SLOT, false))
        {
            final IGroup group = this.parseCell (sampleBaseFolder, slotElement, kitGain);
            if (!group.getSampleZones ().isEmpty ())
                groups.add (group);
        }

        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, kitName, groups);
        this.updateMetadata (multisampleSource.getMetadata ());
        return Optional.of (multisampleSource);
    }


    /**
     * Parse a cell of a Battery 1 kit.
     *
     * @param sampleBaseFolder The folder which contains the samples
     * @param slotElement The element of the cell
     * @param kitGain The gain of the whole kit in dB
     * @return The group which contains the velocity layers of the cell as zones
     * @throws IOException Could not read a sample
     */
    private IGroup parseCell (final File sampleBaseFolder, final Element slotElement, final double kitGain) throws IOException
    {
        final IGroup group = new DefaultGroup ();
        final int index = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_INDEX, 0);
        final String label = slotElement.getAttribute (BatteryKitTag.SLOT_LABEL).trim ();
        group.setName (label.isBlank () ? "Cell " + (index + 1) : label);

        final int status = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_STATUS, 0);
        final int lowKey = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_LOW_KEY, 0);
        final int highKey = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_HIGH_KEY, lowKey);

        // The samples of a cell are only pitched across its key range if key tracking is active,
        // the root key is ignored otherwise (and often set to a different key)
        final boolean isKeyTracking = (status & BatteryKitConstants.STATUS_KEY_TRACKING) > 0;
        final int rootKey = isKeyTracking ? XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_ROOT_KEY, lowKey) : lowKey;

        final double cellGain = kitGain + BatteryKitConstants.volumeToDb (XMLUtils.getDoubleAttribute (slotElement, BatteryKitTag.SLOT_VOLUME, 1.0));
        final double panning = Math.clamp (XMLUtils.getDoubleAttribute (slotElement, BatteryKitTag.SLOT_PAN, 0.5) * 2.0 - 1.0, -1.0, 1.0);
        final double tuning = BatteryKitConstants.pitchToSemitones (XMLUtils.getDoubleAttribute (slotElement, BatteryKitTag.SLOT_PITCH, 1.0));
        final int sampleStart = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_SAMPLE_START, 0);
        final int muteGroup = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_MUTE_GROUP, 0);
        final double velocityDepth = getVelocityToVolumeDepth (slotElement);

        for (final Element sampleElement: XMLUtils.getChildElementsByName (slotElement, BatteryKitTag.SAMPLE, false))
        {
            final String filename = sampleElement.getAttribute (BatteryKitTag.SAMPLE_FILE);
            if (filename == null || filename.isBlank ())
            {
                this.notifier.logError ("IDS_NOTIFY_ERR_NO_SAMPLE_FILE");
                continue;
            }

            final ISampleZone zone;
            try
            {
                final File sampleFile = findSampleFile (this.notifier, sampleBaseFolder, this.previousFolder, filename.replace ('\\', '/'), 1);
                zone = this.createSampleZone (sampleFile);
                this.previousFolder = sampleFile.getParentFile ();
            }
            catch (final FileNotFoundException ex)
            {
                this.notifier.logError (ex, false);
                continue;
            }

            zone.setKeyLow (lowKey);
            zone.setKeyHigh (highKey);
            zone.setKeyRoot (rootKey);
            zone.setKeyTracking (isKeyTracking ? 1 : 0);
            zone.setVelocityLow (XMLUtils.getIntegerAttribute (sampleElement, BatteryKitTag.SAMPLE_LOW_VELOCITY, 1));
            zone.setVelocityHigh (XMLUtils.getIntegerAttribute (sampleElement, BatteryKitTag.SAMPLE_HIGH_VELOCITY, 127));
            zone.setGain (cellGain + BatteryKitConstants.volumeToDb (XMLUtils.getDoubleAttribute (sampleElement, BatteryKitTag.SAMPLE_LAYER_VOLUME, 1.0)));
            zone.setPanning (panning);
            zone.setTuning (tuning);
            zone.setExclusiveGroup (Math.max (0, muteGroup));
            zone.getAmplitudeVelocityModulator ().setDepth (velocityDepth);

            final Optional<ISampleData> sampleData = zone.getSampleData ();
            if (sampleData.isPresent ())
                sampleData.get ().addZoneData (zone, false, false);

            if (sampleStart > 0)
                zone.setStart (sampleStart);

            if ((status & BatteryKitConstants.STATUS_LOOP_ON) > 0)
            {
                final int loopStart = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_LOOP_START, 0);
                final int loopLength = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_LOOP_LENGTH, 0);
                if (loopLength > 0)
                {
                    final ISampleLoop loop = new DefaultSampleLoop ();
                    loop.setStart (loopStart);
                    loop.setEnd (loopStart + loopLength);
                    zone.addLoop (loop);
                }
            }

            group.addSampleZone (zone);
        }

        return group;
    }


    /**
     * Get the depth of the velocity to volume modulation from the modulation matrix of a cell.
     *
     * @param slotElement The element of the cell
     * @return The depth in the range of [-1..1], 0 if there is no such modulation
     */
    private static double getVelocityToVolumeDepth (final Element slotElement)
    {
        for (int i = 0; i < BatteryKitConstants.NUM_MODULATION_ENTRIES; i++)
        {
            final int source = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_MOD_SOURCE + i, 0);
            final int destination = XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_MOD_DESTINATION + i, 0);
            if (source == BatteryKitConstants.MOD_SOURCE_VELOCITY && destination == BatteryKitConstants.MOD_DESTINATION_VOLUME)
                return Math.clamp (XMLUtils.getIntegerAttribute (slotElement, BatteryKitTag.SLOT_MOD_AMOUNT + i, 0) / 100.0, -1.0, 1.0);
        }
        return 0;
    }


    /**
     * A Battery kit is a drum kit. Use the drum category if the detected one is a different one
     * (e.g. 'Strings' from the categories of the Kontakt header of a Battery 3 kit, which Battery
     * does not set). Battery 3 and 4 also store their name as the author of the kit.
     *
     * @param metadata The metadata to update
     */
    private void updateMetadata (final IMetadata metadata)
    {
        final String category = metadata.getCategory ();
        if (!TagDetector.CATEGORY_DRUM.equals (category) && !TagDetector.CATEGORY_ACOUSTIC_DRUM.equals (category) && !TagDetector.CATEGORY_PERCUSSION.equals (category))
            metadata.setCategory (TagDetector.CATEGORY_DRUM);

        final String creator = metadata.getCreator ();
        if (creator != null && creator.startsWith (BATTERY))
        {
            final String defaultCreator = this.settingsConfiguration.getCreatorName ();
            metadata.setCreator (defaultCreator == null ? "" : defaultCreator);
        }
    }
}
