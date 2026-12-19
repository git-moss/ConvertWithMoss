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
import java.util.TreeMap;


/**
 * A volume of the Yamaha A-series: the folders SMPL (waves), SBNK (samples), SBAC (sample banks),
 * SEQU (sequences) and PROG (programs) with one file for each object. A volume is either read from a
 * disk image or from a folder, e.g. one which was copied from a disk or exported by an emulator.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesVolume
{
    /** The folders of a volume in the order in which the device writes them. */
    public static final String [] FOLDERS    = new String []
    {
        ASeriesFile.KIND_WAVE,
        ASeriesFile.KIND_SAMPLE,
        ASeriesFile.KIND_SAMPLE_BANK,
        "SEQU",
        ASeriesFile.KIND_PROGRAM
    };

    /** The name of the index file which the factory CD-ROMs store in their folders. */
    private static final String    INDEX_FILE = "0000";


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


    /**
     * A file of the volume.
     *
     * @param size The size of the file
     * @param reader Reads the content of the file
     */
    public record FileContent (long size, FileReader reader)
    {
        /**
         * Read the content.
         *
         * @return The content
         * @throws IOException Could not read
         */
        public byte [] read () throws IOException
        {
            return this.reader.read ();
        }
    }


    private final String                                 name;
    private final String                                 partitionName;
    private final Map<String, Map<String, FileContent>> folders = new LinkedHashMap<> ();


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
            this.folders.put (folder, new TreeMap<> (String.CASE_INSENSITIVE_ORDER));
    }


    /**
     * Test if a folder is a volume.
     *
     * @param folder The folder
     * @return True if it contains a PROG, SBNK or SMPL folder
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
     * Read a volume from a folder.
     *
     * @param folder The folder of the volume
     * @return The volume
     */
    public static ASeriesVolume readFolder (final File folder)
    {
        final File parent = folder.getParentFile ();
        final ASeriesVolume volume = new ASeriesVolume (folder.getName (), parent == null ? "" : parent.getName ());
        final File [] children = folder.listFiles (File::isDirectory);
        if (children == null)
            return volume;
        for (final File child: children)
        {
            final String kind = child.getName ().toUpperCase (Locale.US);
            final File [] files = child.listFiles (File::isFile);
            if (files == null)
                continue;
            Arrays.sort (files, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));

            // The factory CD-ROMs name the files Fxxx and keep the object names in an index file
            final Map<String, String> index = readIndex (new File (child, INDEX_FILE));
            for (final File file: files)
            {
                final String fileName = file.getName ();
                if (fileName.startsWith (".") || INDEX_FILE.equals (fileName))
                    continue;
                final String objectName = index.getOrDefault (fileName.toUpperCase (Locale.US), decodeName (fileName));
                volume.addFile (kind, objectName, file.length (), () -> Files.readAllBytes (file.toPath ()));
            }
        }
        return volume;
    }


    /**
     * Read the index file of a folder of a factory CD-ROM: 32 byte entries with the object name
     * (16 characters) and the name of the file which contains it.
     *
     * @param indexFile The index file
     * @return The object names by their (upper case) file names, empty if there is no index
     */
    private static Map<String, String> readIndex (final File indexFile)
    {
        final Map<String, String> index = new TreeMap<> ();
        if (!indexFile.isFile ())
            return index;
        try
        {
            final byte [] data = Files.readAllBytes (indexFile.toPath ());
            for (int offset = 0; offset + 32 <= data.length; offset += 32)
            {
                final String objectName = ASeriesFile.readName (data, offset, 16);
                final String fileName = ASeriesFile.readName (data, offset + 16, 16).trim ();
                if (!objectName.isBlank () && !fileName.isBlank ())
                    index.put (fileName.toUpperCase (Locale.US), objectName);
            }
        }
        catch (final IOException _)
        {
            // No index
        }
        return index;
    }


    /**
     * Decode the name of a file in an exported volume, which escapes '/' and '%' as %2F and %25.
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
     * Write the volume into a folder.
     *
     * @param parentFolder The folder in which to create the folder of the volume
     * @return The folder of the volume
     * @throws IOException Could not write
     */
    public File writeFolder (final File parentFolder) throws IOException
    {
        final File volumeFolder = new File (parentFolder, this.name);
        for (final Map.Entry<String, Map<String, FileContent>> folder: this.folders.entrySet ())
        {
            final File kindFolder = new File (volumeFolder, folder.getKey ());
            if (!kindFolder.exists () && !kindFolder.mkdirs ())
                throw new IOException ("Could not create folder: " + kindFolder.getAbsolutePath ());
            for (final Map.Entry<String, FileContent> file: folder.getValue ().entrySet ())
                Files.write (new File (kindFolder, file.getKey ().replace ("%", "%25").replace ("/", "%2F")).toPath (), file.getValue ().read ());
        }
        return volumeFolder;
    }


    /**
     * Add a file.
     *
     * @param folder The folder, e.g. SMPL
     * @param objectName The name of the object
     * @param size The size of the file
     * @param reader Reads the content of the file
     */
    public void addFile (final String folder, final String objectName, final long size, final FileReader reader)
    {
        this.folders.computeIfAbsent (folder.toUpperCase (Locale.US), _ -> new TreeMap<> (String.CASE_INSENSITIVE_ORDER)).put (objectName.stripTrailing (), new FileContent (size, reader));
    }


    /**
     * Add a file whose content is in memory.
     *
     * @param folder The folder, e.g. SMPL
     * @param objectName The name of the object
     * @param content The content of the file
     */
    public void addFile (final String folder, final String objectName, final byte [] content)
    {
        this.addFile (folder, objectName, content.length, () -> content);
    }


    /**
     * Get the files of a folder.
     *
     * @param folder The folder, e.g. SMPL
     * @return The files by their object names
     */
    public Map<String, FileContent> getFiles (final String folder)
    {
        return this.folders.getOrDefault (folder, Map.of ());
    }


    /**
     * Read a file.
     *
     * @param folder The folder, e.g. SMPL
     * @param objectName The name of the object
     * @return The content or null if the volume does not contain the file
     * @throws IOException Could not read the file
     */
    public byte [] readFile (final String folder, final String objectName) throws IOException
    {
        final FileContent content = this.getFiles (folder).get (objectName.stripTrailing ());
        return content == null ? null : content.read ();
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
