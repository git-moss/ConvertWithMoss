// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.iso;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.AkaiMPC2000Detector;
import de.mossgrabers.convertwithmoss.format.akai.s1000.AkaiS1000DetectorUI;
import de.mossgrabers.convertwithmoss.format.emu.emulator3.Emulator3Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator4.Emu3DiskImage;
import de.mossgrabers.convertwithmoss.format.emu.emulator4.Emulator4Detector;
import de.mossgrabers.convertwithmoss.format.ensoniq.epsasr.EnsoniqEpsAsrDetector;
import de.mossgrabers.convertwithmoss.format.roland.s5xx.S5xxDetector;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Detector;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesCdRom;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesDetector;


/**
 * Detects recursively ISO files in folders. Files must end with <i>.ISO</i>. Performances are read
 * from the images of the formats which support them (E-mu EOS and Roland S-7xx).
 *
 * @author Jürgen Moßgraber
 */
public class IsoDetector extends AbstractIsoDetector<AkaiS1000DetectorUI>
{
    private static final String         IDS_ISO_PROCESSING_FORMAT = "IDS_ISO_PROCESSING_FORMAT";

    private final EnsoniqEpsAsrDetector ensoniqDetector;
    private final Emulator3Detector     emulator3Detector;
    private final Emulator4Detector     emulator4Detector;
    private final S5xxDetector          rolandS5xxDetector;
    private final S770Detector          rolandS7xxDetector;
    private final ASeriesDetector       yamahaASeriesDetector;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public IsoDetector (final INotifier notifier)
    {
        super ("ISO/IMG file", "ISO", notifier, new AkaiS1000DetectorUI ("ISO"), ".iso", ".img", ".out", ".sdk", ".hda");

        this.emulator3Detector = new Emulator3Detector (notifier);
        this.emulator4Detector = new Emulator4Detector (notifier);
        this.ensoniqDetector = new EnsoniqEpsAsrDetector (notifier);
        this.rolandS5xxDetector = new S5xxDetector (notifier);
        this.rolandS7xxDetector = new S770Detector (notifier);
        this.yamahaASeriesDetector = new ASeriesDetector (notifier);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        final IsoFormat isoFormat = IsoFormatIdentifier.identifyIso (sourceFile);
        switch (isoFormat)
        {
            case AKAI_MPC2000:
            case AKAI_MPC2000XL:
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                return AkaiMPC2000Detector.processAkaiMPC2000Disk (sourceFile, this.sourceFolder, this.notifier, this.settingsConfiguration);

            case AKAI_S1000_S1100:
            case AKAI_S3000:
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                return this.processAkaiS1000Disk (sourceFile);

            case EMU3:
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                return this.processEmuDisk (sourceFile);

            case ENSONIQ:
                this.ensoniqDetector.setSourceFolder (this.sourceFolder);
                this.ensoniqDetector.setSettings (this.settingsConfiguration);
                return this.ensoniqDetector.readPresetFile (sourceFile);

            case ISO_9660:
                // Most samplers have their own CD-ROM format, the Yamaha A-series is an exception
                if (ASeriesCdRom.isCdRom (sourceFile))
                    return this.processASeriesDisk (sourceFile);
                this.notifier.logError ("IDS_ISO_UNSUPPORTED_9660");
                return Collections.emptyList ();

            case ROLAND_S5XX:
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                this.rolandS5xxDetector.setSourceFolder (this.sourceFolder);
                return this.rolandS5xxDetector.readPresetFile (sourceFile);

            case ROLAND_S7XX:
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                this.rolandS7xxDetector.setSourceFolder (this.sourceFolder);
                return this.rolandS7xxDetector.readPresetFile (sourceFile);

            case YAMAHA_A_SERIES:
                return this.processASeriesDisk (sourceFile);

            case UNKNOWN:
            default:
                this.notifier.logError ("IDS_ISO_UNSUPPORTED_FORMAT", IsoFormat.getName (isoFormat));
                return Collections.emptyList ();
        }
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public List<IPerformanceSource> readPerformanceFile (final File sourceFile)
    {
        final IsoFormat isoFormat = IsoFormatIdentifier.identifyIso (sourceFile);
        final List<IPerformanceSource> results;
        switch (isoFormat)
        {
            case EMU3:
                // Only the EOS samplers have multimaps, the banks of the Emulator III are ignored
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                this.emulator4Detector.setSourceFolder (this.sourceFolder);
                this.emulator4Detector.setSettings (this.settingsConfiguration);
                results = this.emulator4Detector.readPerformanceFile (sourceFile);
                break;

            case ROLAND_S7XX:
                this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (isoFormat));
                this.rolandS7xxDetector.setSourceFolder (this.sourceFolder);
                this.rolandS7xxDetector.setSettings (this.settingsConfiguration);
                results = this.rolandS7xxDetector.readPerformanceFile (sourceFile);
                break;

            case ISO_9660:
                if (ASeriesCdRom.isCdRom (sourceFile))
                {
                    this.notifier.logError ("IDS_ISO_NO_PERFORMANCES", IsoFormat.getName (IsoFormat.YAMAHA_A_SERIES), sourceFile.getName ());
                    return Collections.emptyList ();
                }
                this.notifier.logError ("IDS_ISO_UNSUPPORTED_9660");
                return Collections.emptyList ();

            case UNKNOWN:
                this.notifier.logError ("IDS_ISO_UNSUPPORTED_FORMAT", IsoFormat.getName (isoFormat));
                return Collections.emptyList ();

            default:
                results = Collections.emptyList ();
                break;
        }

        if (results.isEmpty ())
            this.notifier.logError ("IDS_ISO_NO_PERFORMANCES", IsoFormat.getName (isoFormat), sourceFile.getName ());
        return results;
    }


    /**
     * Read a hard disk, floppy disk or CD-ROM image of the Yamaha A3000/A4000/A5000.
     *
     * @param sourceFile The image file
     * @return The multi-sample sources
     */
    private List<IMultisampleSource> processASeriesDisk (final File sourceFile)
    {
        this.notifier.log (IDS_ISO_PROCESSING_FORMAT, IsoFormat.getName (IsoFormat.YAMAHA_A_SERIES));
        this.yamahaASeriesDetector.setSourceFolder (this.sourceFolder);
        this.yamahaASeriesDetector.setSettings (this.settingsConfiguration);
        return this.yamahaASeriesDetector.readDiskImage (sourceFile);
    }


    /**
     * Read an image which uses the proprietary E-mu disk filesystem. The Emulator III and the EOS
     * samplers both write it, and neither of them can read the banks of the other, so both are
     * tried on the same image. Reporting is left to this method, since a format which finds nothing
     * only means that the image belongs to the other one.
     *
     * @param sourceFile The image file
     * @return The multi-sample sources of whichever format the image holds
     */
    private List<IMultisampleSource> processEmuDisk (final File sourceFile)
    {
        try
        {
            // Reading the files of an image reads all of their content, which is the whole image
            // for a full library CD-ROM. Both formats are offered the same files, otherwise the
            // format which is tried second reads the image a second time
            final List<Emu3DiskImage.ImageFile> imageFiles = Emu3DiskImage.readFiles (sourceFile);

            this.emulator4Detector.setSourceFolder (this.sourceFolder);
            this.emulator4Detector.setSettings (this.settingsConfiguration);
            final List<IMultisampleSource> results = new ArrayList<> (this.emulator4Detector.readImageBanks (sourceFile, imageFiles));

            this.emulator3Detector.setSourceFolder (this.sourceFolder);
            this.emulator3Detector.setSettings (this.settingsConfiguration);
            results.addAll (this.emulator3Detector.readImageBanks (sourceFile, imageFiles));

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
}
