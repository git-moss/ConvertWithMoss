// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.bento;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.StreamUtils;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Detects recursively 1010music Bento patch files in folders. Files must be named <i>patch.xml</i>.
 *
 * @author Jürgen Moßgraber
 */
public class BentoDetector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";
    private static final String ERR_LOAD_FILE         = "IDS_NOTIFY_ERR_LOAD_FILE";
    /** The version of firmware 1.6. */
    private static final int    MAXIMUM_VERSION       = 3;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BentoDetector (final INotifier notifier)
    {
        super ("1010music bento", "Bento", notifier, new MetadataSettingsUI ("Bento"), ".xml");
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        final String filename = file.getName ();
        final boolean isProject = "project.xml".equals (filename);
        if (!isProject && !"patch.xml".equals (filename))
            return Collections.emptyList ();

        final String basePath = isProject ? file.getParentFile ().getParentFile ().getParent () : file.getParent ();
        final Optional<IPerformanceSource> performanceSource = this.processPresetFile (file, basePath);
        if (performanceSource.isEmpty ())
            return Collections.emptyList ();

        final List<IInstrumentSource> instruments = performanceSource.get ().getInstruments ();
        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        for (final IInstrumentSource instrument: instruments)
            multisampleSources.add (instrument.getMultisampleSource ());
        return multisampleSources;
    }


    /** {@inheritDoc} */
    @Override
    protected List<IPerformanceSource> readPerformanceFile (final File file)
    {
        if (this.waitForDelivery () || !"project.xml".equals (file.getName ()))
            return Collections.emptyList ();
        // Step out of the Projects folder; Patches folder is expected on that level!
        final String basePath = file.getParentFile ().getParentFile ().getParent ();
        final Optional<IPerformanceSource> processPresetFile = this.processPresetFile (file, basePath);
        return processPresetFile.isEmpty () ? Collections.emptyList () : Collections.singletonList (processPresetFile.get ());
    }


    /**
     * Reads and processes the 1010music Bento patch/project file.
     *
     * @param file The preset file
     * @param basePath The base path to look for samples
     * @return The processed multi-sample (singleton list)
     */
    private Optional<IPerformanceSource> processPresetFile (final File file, final String basePath)
    {
        try (final FileInputStream in = new FileInputStream (file))
        {
            final String content = StreamUtils.readUtf8 (in);
            final Document document = XMLUtils.parseDocument (new InputSource (new StringReader (content)));
            return this.parseXMLFile (file, basePath, document);
        }
        catch (final IOException | SAXException ex)
        {
            this.notifier.logError (ERR_LOAD_FILE, ex);
            return Optional.empty ();
        }
    }


    /**
     * Load and parse the XML description file.
     *
     * @param sourceFile The preset or library file
     * @param basePath The parent folder, in case of a library the relative folder in the ZIP
     *            directory structure
     * @param document The XML document to parse
     * @return The parsed multi-sample source
     */
    private Optional<IPerformanceSource> parseXMLFile (final File sourceFile, final String basePath, final Document document)
    {
        final Element top = document.getDocumentElement ();
        if (!Music1010Tag.ROOT.equals (top.getNodeName ()))
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, "Unknown Root");
            return Optional.empty ();
        }

        final Element sessionElement = XMLUtils.getChildElementByName (top, Music1010Tag.SESSION);
        if (sessionElement == null)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, "Missing Session tag");
            return Optional.empty ();
        }
        final String versionAttribute = sessionElement.getAttribute (Music1010Tag.ATTR_VERSION);
        if (versionAttribute == null || Integer.parseInt (versionAttribute) > MAXIMUM_VERSION)
        {
            this.notifier.logError ("IDS_1010_MUSIC_WRONG_VERSION", versionAttribute == null ? "'none'" : versionAttribute);
            return Optional.empty ();
        }

        final List<Element> trackElements = XMLUtils.getChildElementsByName (sessionElement, Music1010Tag.TRACK);
        if (trackElements.isEmpty ())
            return Optional.empty ();

        final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
        // Use the parent folders name since all presets are called preset.xml
        performanceSource.setName (FileUtils.getNameWithoutType (sourceFile.getParentFile ()));

        final BentoInstrumentReader reader = new BentoInstrumentReader (this.notifier, new File (basePath), sourceFile.getParentFile (), (name, groups) -> this.createMultisampleSource (sourceFile, name, groups));
        for (final Element trackElement: trackElements)
        {
            if (!BentoInstrumentReader.isSupported (trackElement))
                continue;
            final Optional<IInstrumentSource> instrumentSource = reader.read (trackElement, performanceSource.getName ());
            if (instrumentSource.isEmpty ())
                continue;
            addTrackSettings (instrumentSource.get (), XMLUtils.getChildElementByName (trackElement, Music1010Tag.PARAMS));
            performanceSource.addInstrument (instrumentSource.get ());
        }

        return Optional.of (performanceSource);
    }


    /**
     * Combine the mixer settings of the track with the ones of the instrument.
     *
     * @param instrumentSource The instrument
     * @param trackParamsElement The parameters of the track
     */
    private static void addTrackSettings (final IInstrumentSource instrumentSource, final Element trackParamsElement)
    {
        // The level is stored in dB * 1000 and the panning in the range of -1000 to 1000
        instrumentSource.setGain (instrumentSource.getGain () + XMLUtils.getIntegerAttribute (trackParamsElement, Music1010Tag.ATTR_TRACK_GAIN, 0) / 1000.0);
        instrumentSource.setPanning (Math.clamp (instrumentSource.getPanning () + XMLUtils.getIntegerAttribute (trackParamsElement, Music1010Tag.ATTR_TRACK_PANNING, 0) / 1000.0, -1.0, 1.0));
        instrumentSource.setMute (instrumentSource.isMute () || XMLUtils.getIntegerAttribute (trackParamsElement, Music1010Tag.ATTR_TRACK_MUTE, 0) > 0);
        instrumentSource.setSolo (XMLUtils.getIntegerAttribute (trackParamsElement, Music1010Tag.ATTR_TRACK_SOLO, 0) > 0);
    }
}
