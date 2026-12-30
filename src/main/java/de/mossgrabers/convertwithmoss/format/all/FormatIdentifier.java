// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.all;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.format.akai.mpc1000.AkaiMPC1000Detector;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.AkaiMPC2000Detector;
import de.mossgrabers.convertwithmoss.format.groovesynthesis.ThirdWaveDetector;
import de.mossgrabers.convertwithmoss.format.isla.s2400.S2400Constants;
import de.mossgrabers.convertwithmoss.format.isla.s2400.S2400Detector;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoDetector;
import de.mossgrabers.convertwithmoss.format.music1010.blackbox.Music1010Detector;
import de.mossgrabers.convertwithmoss.format.ni.battery.BatteryDetector;
import de.mossgrabers.convertwithmoss.format.roland.s1xx.S1xxDetector;
import de.mossgrabers.convertwithmoss.format.roland.sp404mk2.SP404Mk2Constants;
import de.mossgrabers.convertwithmoss.format.roland.sp404mk2.SP404Mk2Detector;
import de.mossgrabers.convertwithmoss.format.sequential.prophetx.ProphetXDetector;
import de.mossgrabers.convertwithmoss.format.sequential.prophetx.ProphetXTag;
import de.mossgrabers.convertwithmoss.format.synthstrom.DelugeDetector;
import de.mossgrabers.convertwithmoss.format.synthstrom.DelugeTag;
import de.mossgrabers.convertwithmoss.format.teenage.opxy.OpXyDetector;
import de.mossgrabers.convertwithmoss.format.teenage.opxy.OpXyTag;


/**
 * Identifies the format of files whose ending is used by several of the supported formats or which
 * is a common one that is also used by many other applications (e.g. XML, JSON or ZIP). Disk images
 * are identified by
 * {@link de.mossgrabers.convertwithmoss.format.iso.DiskImageIdentifier#identify(File)}.
 *
 * @author Jürgen Moßgraber
 */
class FormatIdentifier
{
    private static final Set<String> ENDINGS            = Set.of (".xml", ".pgm", ".kit", ".bin", ".zip", ".json", ".syx");

    /** The name of the first element, declarations and comments do not start with a letter. */
    private static final Pattern     ELEMENT_PATTERN    = Pattern.compile ("<([A-Za-z][\\w.-]*)");
    /** Older files of the Deluge have these elements in front of the root element. */
    private static final Set<String> DELUGE_PREFIX_TAGS = Set.of ("firmwareVersion", "earliestCompatibleFirmware");

    private static final int         HEADER_SIZE        = 4096;
    private static final int         SYSEX_START        = 0xF0;
    private static final int         SYSEX_ROLAND       = 0x41;
    private static final int         SYSEX_MODEL_S10    = 0x10;


    /**
     * Private constructor since this is a utility class.
     */
    private FormatIdentifier ()
    {
        // Intentionally empty
    }


    /**
     * Test if the format of a file needs to be identified by its content.
     *
     * @param sourceFile The file
     * @return True if the ending is not sufficient to know the format
     */
    static boolean isAmbiguous (final File sourceFile)
    {
        return ENDINGS.contains (getEnding (sourceFile));
    }


    /**
     * Identify the format of a file with one of the ambiguous endings.
     *
     * @param sourceFile The file
     * @return The class of the detector which reads the format, empty if it is an unknown one
     */
    static Optional<Class<? extends AbstractDetector<?>>> identify (final File sourceFile)
    {
        try
        {
            return switch (getEnding (sourceFile))
            {
                case ".xml" -> identifyXml (sourceFile);
                case ".pgm" -> identifyPgm (readHeader (sourceFile));
                case ".kit" -> identifyKit (readHeader (sourceFile));
                case ".bin" -> identifyBin (sourceFile);
                case ".zip" -> containsProphetXGroup (sourceFile) ? Optional.of (ProphetXDetector.class) : Optional.empty ();
                case ".json" -> OpXyTag.PATCH_FILE.equalsIgnoreCase (sourceFile.getName ()) ? Optional.of (OpXyDetector.class) : Optional.empty ();
                case ".syx" -> isRolandS10 (readHeader (sourceFile)) ? Optional.of (S1xxDetector.class) : Optional.empty ();
                default -> Optional.empty ();
            };
        }
        catch (final IOException _)
        {
            return Optional.empty ();
        }
    }


    private static Optional<Class<? extends AbstractDetector<?>>> identifyXml (final File sourceFile) throws IOException
    {
        final String rootTag = findRootTag (new String (readHeader (sourceFile), StandardCharsets.UTF_8));

        if (DelugeTag.KIT.equals (rootTag) || DelugeTag.SOUND.equals (rootTag))
            return Optional.of (DelugeDetector.class);

        // Bento and blackbox use the same root tag but fixed file names
        if (Music1010Tag.ROOT.equals (rootTag))
            switch (sourceFile.getName ())
            {
                case "preset.xml":
                    return Optional.of (Music1010Detector.class);
                case "patch.xml", "project.xml":
                    return Optional.of (BentoDetector.class);
                default:
                    return Optional.empty ();
            }

        return Optional.empty ();
    }


    private static String findRootTag (final String content)
    {
        final Matcher matcher = ELEMENT_PATTERN.matcher (content);
        while (matcher.find ())
        {
            final String tag = matcher.group (1);
            if (!DELUGE_PREFIX_TAGS.contains (tag))
                return tag;
        }
        return "";
    }


    private static Optional<Class<? extends AbstractDetector<?>>> identifyPgm (final byte [] header)
    {
        if (header.length >= 20 && new String (header, 4, 11, StandardCharsets.US_ASCII).equals ("MPC1000 PGM"))
            return Optional.of (AkaiMPC1000Detector.class);

        // The second byte is 4 for the MPC2000 and 0 for the MPC3000
        if (header.length >= 2 && header[0] == 0x07 && (header[1] == 0x04 || header[1] == 0x00))
            return Optional.of (AkaiMPC2000Detector.class);

        // Many other devices and applications use this ending as well
        return Optional.empty ();
    }


    private static Optional<Class<? extends AbstractDetector<?>>> identifyKit (final byte [] header)
    {
        // The first field of a S2400 kit is always the version
        if (header.length >= 3 && header[0] >= S2400Constants.REC_U32 && header[0] <= S2400Constants.REC_BLOB && (header[1] & 0xFF | (header[2] & 0xFF) << 8) == S2400Constants.FIELD_VERSION)
            return Optional.of (S2400Detector.class);

        // Battery 1 kits are XML documents
        return findRootTag (new String (header, StandardCharsets.UTF_8)).isEmpty () ? Optional.empty () : Optional.of (BatteryDetector.class);
    }


    private static Optional<Class<? extends AbstractDetector<?>>> identifyBin (final File sourceFile) throws IOException
    {
        if (sourceFile.getName ().toLowerCase (Locale.US).endsWith (SP404Mk2Constants.PADCONF_ENDING))
            return Optional.of (SP404Mk2Detector.class);
        return new String (readHeader (sourceFile), StandardCharsets.ISO_8859_1).startsWith ("W3_") ? Optional.of (ThirdWaveDetector.class) : Optional.empty ();
    }


    private static boolean containsProphetXGroup (final File sourceFile) throws IOException
    {
        try (final ZipFile zipFile = new ZipFile (sourceFile))
        {
            final Enumeration<? extends ZipEntry> entries = zipFile.entries ();
            while (entries.hasMoreElements ())
                if (entries.nextElement ().getName ().toLowerCase (Locale.US).endsWith (ProphetXTag.GROUP_FILE_ENDING))
                    return true;
            return false;
        }
    }


    private static boolean isRolandS10 (final byte [] header)
    {
        return header.length >= 4 && (header[0] & 0xFF) == SYSEX_START && header[1] == SYSEX_ROLAND && header[3] == SYSEX_MODEL_S10;
    }


    /**
     * Read the start of a file.
     *
     * @param sourceFile The file
     * @return The first bytes, less if the file is shorter
     * @throws IOException Could not read the file
     */
    private static byte [] readHeader (final File sourceFile) throws IOException
    {
        try (final FileInputStream in = new FileInputStream (sourceFile))
        {
            final byte [] header = in.readNBytes (HEADER_SIZE);
            // Skip a byte order mark
            return header.length >= 3 && (header[0] & 0xFF) == 0xEF && (header[1] & 0xFF) == 0xBB && (header[2] & 0xFF) == 0xBF ? Arrays.copyOfRange (header, 3, header.length) : header;
        }
    }


    private static String getEnding (final File sourceFile)
    {
        final String name = sourceFile.getName ().toLowerCase (Locale.US);
        final int position = name.lastIndexOf ('.');
        return position < 0 ? "" : name.substring (position);
    }
}
