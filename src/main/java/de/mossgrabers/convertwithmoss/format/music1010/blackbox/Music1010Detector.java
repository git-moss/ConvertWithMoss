// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.blackbox;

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
 * Detects recursively 1010music preset files in folders. Files must be named <i>preset.xml</i>.
 *
 * @author Jürgen Moßgraber
 */
public class Music1010Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";
    private static final String ERR_LOAD_FILE         = "IDS_NOTIFY_ERR_LOAD_FILE";


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Music1010Detector (final INotifier notifier)
    {
        super ("1010music blackbox", "1010music", notifier, new MetadataSettingsUI ("1010music"), ".xml");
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
        if (this.waitForDelivery () || !"preset.xml".equals (file.getName ()))
            return Collections.emptyList ();

        final Optional<IPerformanceSource> performanceSource = this.processPresetFile (file);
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
    protected List<IPerformanceSource> readPerformanceFile (final File sourceFile)
    {
        if (this.waitForDelivery () || !"preset.xml".equals (sourceFile.getName ()))
            return Collections.emptyList ();
        final Optional<IPerformanceSource> processPresetFile = this.processPresetFile (sourceFile);
        return processPresetFile.isEmpty () ? Collections.emptyList () : List.of (processPresetFile.get ());
    }


    /**
     * Reads and processes the 1010music preset file.
     *
     * @param file The preset file
     * @return The processed multi-sample (singleton list)
     */
    private Optional<IPerformanceSource> processPresetFile (final File file)
    {
        try (final FileInputStream in = new FileInputStream (file))
        {
            // There is a null byte at the end of the file which gets dropped by trim
            final String content = StreamUtils.readUtf8 (in).trim ();
            final Document document = XMLUtils.parseDocument (new InputSource (new StringReader (content)));
            return this.parseMetadataFile (file, file.getParent (), document);
        }
        catch (final IOException | SAXException ex)
        {
            this.notifier.logError (ERR_LOAD_FILE, ex);
            return Optional.empty ();
        }
    }


    /**
     * Load and parse the metadata description file.
     *
     * @param sourceFile The preset or library file
     * @param basePath The parent folder, in case of a library the relative folder in the ZIP
     *            directory structure
     * @param document The XML document to parse
     * @return The parsed multi-sample source
     */
    private Optional<IPerformanceSource> parseMetadataFile (final File sourceFile, final String basePath, final Document document)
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

        final List<Element> cellElements = XMLUtils.getChildElementsByName (sessionElement, Music1010Tag.CELL);
        final List<Element> multisampleElements = new ArrayList<> ();
        final List<Element> sampleElements = new ArrayList<> ();
        final List<Element> assetElements = new ArrayList<> ();
        filterCells (cellElements, multisampleElements, sampleElements, assetElements);

        final BlackboxInstrumentReader reader = new BlackboxInstrumentReader (this.notifier, new File (basePath), (name, groups) -> this.createMultisampleSource (sourceFile, name, groups));
        final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
        // Use the parent folders name since all presets are called preset.xml
        performanceSource.setName (FileUtils.getNameWithoutType (sourceFile.getParentFile ()));
        if (multisampleElements.isEmpty ())
        {
            this.notifier.log ("IDS_1010_MUSIC_NO_MULTISAMPLE");
            performanceSource.addInstrument (reader.readKit (sampleElements, sourceFile.getParentFile ().getName ()));
        }
        else
            for (final Element sampleElement: multisampleElements)
            {
                final Optional<IInstrumentSource> instrumentSource = reader.readMultisample (sampleElement, assetElements);
                if (instrumentSource.isPresent ())
                    performanceSource.addInstrument (instrumentSource.get ());
            }
        return Optional.of (performanceSource);
    }


    /**
     * Filter multi-sample and asset cells.
     *
     * @param cellElements All cell elements
     * @param multisampleElements The cell elements with type 'sample' and multi-sample mode enabled
     * @param sampleElements The cell elements with type 'sample', multi-sample mode disabled and
     *            cell-mode 0
     * @param assetElements The cell elements with type 'asset'
     */
    private static void filterCells (final List<Element> cellElements, final List<Element> multisampleElements, final List<Element> sampleElements, final List<Element> assetElements)
    {
        for (final Element cellElement: cellElements)
            switch (cellElement.getAttribute (Music1010Tag.ATTR_TYPE))
            {
                case "sample":
                    final Element paramsElement = XMLUtils.getChildElementByName (cellElement, Music1010Tag.PARAMS);
                    if (paramsElement == null)
                        continue;
                    if ("1".equals (paramsElement.getAttribute (Music1010Tag.ATTR_MULTISAMPLE_MODE)))
                        multisampleElements.add (cellElement);
                    else
                        sampleElements.add (cellElement);
                    break;
                case "asset":
                    assetElements.add (cellElement);
                    break;
                default:
                    // Ignore
                    break;
            }
    }
}
