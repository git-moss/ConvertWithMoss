// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;


/**
 * A volume of the Yamaha A-series: the folders SMPL (waves), SBNK (samples), SBAC (sample banks),
 * SEQU (sequences) and PROG (programs) with one file for each object. A volume is either read from
 * a disk image or from a folder, e.g. one which was copied from a disk or exported by an emulator.
 * The names of the objects are case-sensitive.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesVolume
{
    /** The folders of a volume in the order in which the device writes them. */
    protected static final String [] FOLDERS            =
    {
        ASeriesFile.KIND_WAVE,
        ASeriesFile.KIND_SAMPLE,
        ASeriesFile.KIND_SAMPLE_BANK,
        "SEQU",
        ASeriesFile.KIND_PROGRAM
    };

    /** The name of the folder for files which are stored directly in the volume. */
    public static final String       NO_FOLDER          = "";
    /** The name of the index file which the factory CD-ROMs store in their folders. */
    protected static final String    INDEX_FILE         = "0000";
    /** The name of the object in the index of a partition which contains the name of the CD-ROM. */
    protected static final String    DISK_NAME_OBJECT   = "_DSKNAME";

    /** The characters which cannot be part of a file name on all operating systems. */
    private static final String      ESCAPED_CHARACTERS = "%/\\:*?\"<>|";
    /** The names which cannot be used for a file on Windows, neither with a file ending. */
    private static final Pattern     RESERVED_NAMES     = Pattern.compile ("(CON|PRN|AUX|NUL|CONIN\\$|CONOUT\\$|(COM|LPT)\\d)( *\\..*)?", Pattern.CASE_INSENSITIVE);


    /**
     * Reads the content of a file when it is needed.
     */
    @FunctionalInterface
    public interface FileReader
    {
        /**
         * Read the content.
         *
         * @return The content
         * @throws IOException Could not read
         */
        byte [] read () throws IOException;
    }


    private final String                               name;
    private final String                               partitionName;
    private final Map<String, Map<String, FileReader>> filesByFolder = new LinkedHashMap<> ();


    /**
     * Constructor.
     *
     * @param name The name of the volume
     * @param partitionName The name of the partition or disk which contains the volume, may be
     *            empty
     */
    public ASeriesVolume (final String name, final String partitionName)
    {
        this.name = name;
        this.partitionName = partitionName;
        for (final String folder: FOLDERS)
            this.filesByFolder.put (folder, new TreeMap<> ());
    }


    /**
     * Test if a folder is a volume.
     *
     * @param folder The folder
     * @return True if it contains the folders SBNK and SMPL
     */
    public static boolean isVolumeFolder (final File folder)
    {
        if (!folder.isDirectory ())
            return false;
        final File [] children = folder.listFiles (File::isDirectory);
        if (children == null)
            return false;
        boolean hasSamples = false;
        boolean hasWaves = false;
        for (final File child: children)
        {
            final String upper = child.getName ().toUpperCase (Locale.US);
            if (ASeriesFile.KIND_SAMPLE.equals (upper))
                hasSamples = true;
            else if (ASeriesFile.KIND_WAVE.equals (upper))
                hasWaves = true;
        }
        return hasSamples && hasWaves;
    }


    /**
     * Test if a file in one of the folders of a volume contains an object.
     *
     * @param file The file
     * @return False for the index file and hidden files
     */
    public static boolean isObjectFile (final File file)
    {
        final String fileName = file.getName ();
        return file.isFile () && !fileName.startsWith (".") && !INDEX_FILE.equals (fileName);
    }


    /**
     * Get the name of the object which a file in one of the folders of a volume contains.
     *
     * @param file The file
     * @return The name of the object
     */
    public static String getObjectName (final File file)
    {
        return getObjectName (file.getName (), readIndex (file.getParentFile ()));
    }


    /**
     * Get the name of the object which a file contains.
     *
     * @param fileName The name of the file
     * @param index The object names by their (upper case) file names, empty if there is no index
     * @return The name from the index or the decoded file name if the index does not contain it
     */
    private static String getObjectName (final String fileName, final Map<String, String> index)
    {
        final String objectName = index.get (fileName.toUpperCase (Locale.US));
        return objectName == null ? decodeName (fileName).stripTrailing () : objectName;
    }


    /**
     * Read a volume from a folder.
     *
     * @param folder The folder of the volume
     * @return The volume
     */
    public static ASeriesVolume readFolder (final File folder)
    {
        final File parent = folder.getParentFile ();
        final Map<String, String> volumeIndex = parent == null ? Map.of () : readIndex (parent);
        final ASeriesVolume volume = new ASeriesVolume (getObjectName (folder.getName (), volumeIndex), parent == null ? "" : readPartitionName (parent, volumeIndex));
        final File [] children = folder.listFiles (File::isDirectory);
        if (children == null)
            return volume;
        for (final File child: children)
        {
            final File [] files = child.listFiles (ASeriesVolume::isObjectFile);
            if (files == null)
                continue;
            Arrays.sort (files, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));
            final Map<String, String> index = readIndex (child);
            for (final File file: files)
                volume.addFile (child.getName (), getObjectName (file.getName (), index), () -> Files.readAllBytes (file.toPath ()));
        }
        return volume;
    }


    /**
     * Get the name of the partition or disk which contains a volume. The folder of a mounted
     * factory CD-ROM only has a number, its name is stored in a file.
     *
     * @param folder The folder which contains the volume
     * @param index The index of the folder
     * @return The name
     */
    private static String readPartitionName (final File folder, final Map<String, String> index)
    {
        for (final Map.Entry<String, String> entry: index.entrySet ())
            if (DISK_NAME_OBJECT.equals (entry.getValue ()))
                try
                {
                    return ASeriesFile.readName (Files.readAllBytes (new File (folder, entry.getKey ()).toPath ()), 0, ASeriesFile.NAME_LENGTH);
                }
                catch (final IOException _)
                {
                    // Use the name of the folder
                }
        return decodeName (folder.getName ());
    }


    /**
     * Read the index file of a folder of a factory CD-ROM, which names the files Fxxx.
     *
     * @param folder The folder
     * @return The object names by their (upper case) file names, empty if there is no index
     */
    private static Map<String, String> readIndex (final File folder)
    {
        final File indexFile = new File (folder, INDEX_FILE);
        if (indexFile.isFile ())
            try
            {
                return readIndex (Files.readAllBytes (indexFile.toPath ()));
            }
            catch (final IOException _)
            {
                // No index
            }
        return new TreeMap<> ();
    }


    /**
     * Read the entries of an index file: 32 bytes each with an unknown byte (seems to be a
     * checksum), the object name (16 characters), another unknown byte and the name of the file
     * which contains the object.
     *
     * @param data The content of the index file
     * @return The object names by their (upper case) file names
     */
    static Map<String, String> readIndex (final byte [] data)
    {
        final Map<String, String> index = new TreeMap<> ();
        for (int offset = 0; offset + 32 <= data.length; offset += 32)
        {
            final String objectName = ASeriesFile.readName (data, offset + 1, ASeriesFile.NAME_LENGTH);
            final String fileName = ASeriesFile.readName (data, offset + 18, 14).trim ();
            if (!objectName.isBlank () && !fileName.isBlank ())
                index.put (fileName.toUpperCase (Locale.US), objectName);
        }
        return index;
    }


    /**
     * Write the volume into a folder.
     *
     * @param parentFolder The folder in which to create the folder of the volume
     * @return The folder of the volume
     * @throws IOException Could not write
     */
    public File writeFolder (final File parentFolder) throws IOException
    {
        final File volumeFolder = new File (parentFolder, encodeName (this.name));
        for (final Map.Entry<String, Map<String, FileReader>> folder: this.filesByFolder.entrySet ())
        {
            final File kindFolder = new File (volumeFolder, folder.getKey ());
            if (!kindFolder.exists () && !kindFolder.mkdirs ())
                throw new IOException ("Could not create folder: " + kindFolder.getAbsolutePath ());
            for (final Map.Entry<String, FileReader> file: folder.getValue ().entrySet ())
                Files.write (new File (kindFolder, encodeName (file.getKey ())).toPath (), file.getValue ().read ());
        }
        return volumeFolder;
    }


    /**
     * Encode the name of an object as a file name. Everything which is not possible in a file name
     * on Windows, macOS or Linux is escaped as %XX, like the emulators do with '/' and '%': special
     * characters, a dot at the start (a hidden file) or the end and the names which Windows
     * reserves for devices.
     *
     * @param objectName The object name
     * @return The file name
     */
    private static String encodeName (final String objectName)
    {
        final boolean isReserved = INDEX_FILE.equals (objectName) || RESERVED_NAMES.matcher (objectName).matches ();
        final int last = objectName.length () - 1;
        final StringBuilder sb = new StringBuilder ();
        for (int i = 0; i <= last; i++)
        {
            final char c = objectName.charAt (i);
            final boolean isOuterDot = c == '.' && (i == 0 || i == last);
            if (c < 0x20 || c > 0x7E || ESCAPED_CHARACTERS.indexOf (c) >= 0 || isOuterDot || isReserved && i == 0)
                sb.append (String.format ("%%%02X", Integer.valueOf (c & 0xFF)));
            else
                sb.append (c);
        }
        return sb.toString ();
    }


    /**
     * Decode a file name of an exported volume, in which characters are escaped as %XX.
     *
     * @param fileName The file name
     * @return The object name
     */
    private static String decodeName (final String fileName)
    {
        if (fileName.indexOf ('%') < 0)
            return fileName;
        try
        {
            return URLDecoder.decode (fileName.replace ("+", "%2B"), StandardCharsets.ISO_8859_1);
        }
        catch (final IllegalArgumentException _)
        {
            return fileName;
        }
    }


    /**
     * Add a file.
     *
     * @param folder The folder, e.g. SMPL
     * @param objectName The name of the object
     * @param reader Reads the content of the file
     */
    public void addFile (final String folder, final String objectName, final FileReader reader)
    {
        this.filesByFolder.computeIfAbsent (folder.toUpperCase (Locale.US), _ -> new TreeMap<> ()).put (objectName.stripTrailing (), reader);
    }


    /**
     * Add all files of another volume.
     *
     * @param volume The other volume
     */
    public void addFiles (final ASeriesVolume volume)
    {
        for (final Map.Entry<String, Map<String, FileReader>> folder: volume.filesByFolder.entrySet ())
            this.filesByFolder.computeIfAbsent (folder.getKey (), _ -> new TreeMap<> ()).putAll (folder.getValue ());
    }


    /**
     * Remove all files which another volume contains.
     *
     * @param volume The other volume
     */
    public void removeFiles (final ASeriesVolume volume)
    {
        for (final Map.Entry<String, Map<String, FileReader>> folder: this.filesByFolder.entrySet ())
            folder.getValue ().keySet ().removeAll (volume.getFiles (folder.getKey ()).keySet ());
    }


    /**
     * Get the files of a folder.
     *
     * @param folder The folder, e.g. SMPL
     * @return The files by their object names
     */
    public Map<String, FileReader> getFiles (final String folder)
    {
        return this.filesByFolder.getOrDefault (folder, Map.of ());
    }


    /**
     * Read a file.
     *
     * @param folder The folder, e.g. SMPL
     * @param objectName The name of the object
     * @return The content, empty if the volume does not contain the file
     * @throws IOException Could not read the file
     */
    public Optional<byte []> readFile (final String folder, final String objectName) throws IOException
    {
        final Map<String, FileReader> files = this.getFiles (folder);
        final String fileName = objectName.stripTrailing ();
        final FileReader reader = files.get (fileName);
        if (reader != null)
            return Optional.of (reader.read ());

        // The case of a file name might have been changed when the volume was copied to a folder
        for (final Map.Entry<String, FileReader> file: files.entrySet ())
            if (file.getKey ().equalsIgnoreCase (fileName))
                return Optional.of (file.getValue ().read ());
        return Optional.empty ();
    }


    /**
     * Get the name.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the name of the partition or disk which contains the volume.
     *
     * @return The name, may be empty
     */
    public String getPartitionName ()
    {
        return this.partitionName;
    }
}
