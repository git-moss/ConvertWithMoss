// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.su700;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat.AkaiMPC2000DirectoryEntry;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat.AkaiMPC2000DiskImage;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesDiskImage;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesFile;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesVolume;


/**
 * A volume of the Yamaha SU700: the list of the 20 songs (SONGCONT.DAT), the songs (*.SSQ) and the
 * samples (*.SSP). On a floppy disk all of them are in the root directory, on a hard disk the songs
 * are in the folder SUSQ and the samples in the folder SUSP. Hard disks have the file system of the
 * A-series.
 *
 * @author Jürgen Moßgraber
 */
public class Su700Volume
{
    /** The files which are stored on a hard disk. */
    public enum ContentType
    {
        /** There are only files of the SU700. */
        ONLY_SU700,
        /** There are no files of the SU700. */
        NO_SU700,
        /** There are files of the SU700 and programs of the A-series. */
        BOTH
    }


    /** The name of the file which contains the list of the songs. */
    static final String                                 SONG_LIST       = "SONGCONT.DAT";
    /** The ending of the songs. */
    static final String                                 ENDING_SONG     = ".SSQ";
    /** The ending of the samples. */
    static final String                                 ENDING_SAMPLE   = ".SSP";

    private static final String                         FOLDER_SONGS    = "SUSQ";
    private static final String                         FOLDER_SAMPLES  = "SUSP";
    /** The start of the names of the files on divided floppy disks. */
    private static final String                         DIVIDED_FILE    = "FDDIV_";
    /** The size of a 2.88MB disk, which is larger than all disks which the device supports. */
    private static final int                            MAX_FLOPPY_SIZE = 2949120;

    private final String                                name;
    private final String                                partitionName;
    private final Map<String, ASeriesVolume.FileReader> files           = new TreeMap<> ();


    /**
     * Constructor.
     *
     * @param name The name of the volume
     * @param partitionName The name of the partition which contains the volume, may be empty
     */
    private Su700Volume (final String name, final String partitionName)
    {
        this.name = name;
        this.partitionName = partitionName;
    }


    /**
     * Test if a folder contains the files of the SU700.
     *
     * @param folder The folder
     * @return True if there is a list of songs, a song or a sample
     */
    public static boolean isVolumeFolder (final File folder)
    {
        final File [] files = folder.listFiles (file -> isRelevant (file.getName ()) && file.isFile ());
        return files != null && files.length > 0;
    }


    /**
     * Test if a file is a song or a sample, which are read together with their folder.
     *
     * @param file The file
     * @return True if it is a song or a sample
     */
    public static boolean isVolumeFile (final File file)
    {
        final String normalized = normalize (file.getName ());
        return normalized.endsWith (ENDING_SONG) || normalized.endsWith (ENDING_SAMPLE);
    }


    /**
     * The hard disks of the SU700 and the A-series use the same file system. Test which files a
     * disk image contains.
     *
     * @param image The disk image
     * @param notifier Where to report errors
     * @return The type of the content
     */
    public static ContentType getContentType (final File image, final INotifier notifier)
    {
        if (!ASeriesDiskImage.isDiskImage (image))
            return ContentType.NO_SU700;

        boolean hasSu700 = false;
        boolean hasASeries = false;
        try
        {
            for (final ASeriesVolume volume: ASeriesDiskImage.readVolumes (image, notifier))
            {
                hasASeries |= !volume.getFiles (ASeriesFile.KIND_PROGRAM).isEmpty ();
                for (final String folder: Arrays.asList (ASeriesVolume.NO_FOLDER, FOLDER_SONGS, FOLDER_SAMPLES))
                    for (final String fileName: volume.getFiles (folder).keySet ())
                        hasSu700 |= isRelevant (fileName);
            }
        }
        catch (final IOException _)
        {
            // Is reported when the image is read
        }
        if (!hasSu700)
            return ContentType.NO_SU700;
        return hasASeries ? ContentType.BOTH : ContentType.ONLY_SU700;
    }


    /**
     * Test if a folder is one of the sub-folders of a volume, whose files are read together with
     * it.
     *
     * @param folder The folder
     * @return True if it is a sub-folder of a volume
     */
    public static boolean isSubFolder (final File folder)
    {
        final String folderName = folder.getName ();
        if (!FOLDER_SONGS.equalsIgnoreCase (folderName) && !FOLDER_SAMPLES.equalsIgnoreCase (folderName))
            return false;
        final File parent = folder.getAbsoluteFile ().getParentFile ();
        final File [] files = parent == null ? null : parent.listFiles (file -> SONG_LIST.equalsIgnoreCase (file.getName ()));
        return files != null && files.length > 0;
    }


    /**
     * Read the volume of a folder, which is a copy of a floppy disk or of the volume of a hard
     * disk.
     *
     * @param folder The folder
     * @return The volume
     */
    public static Su700Volume readFolder (final File folder)
    {
        final Su700Volume volume = new Su700Volume (folder.getName (), "");
        volume.addFolder (folder);
        final File [] children = folder.listFiles (File::isDirectory);
        if (children != null)
            for (final File child: children)
                if (isSubFolder (child))
                    volume.addFolder (child);
        return volume;
    }


    /**
     * Read the volumes of a floppy or hard disk image.
     *
     * @param image The disk image
     * @param imageName The name of the image without its ending
     * @param notifier Where to report errors
     * @return The volumes, empty if the image does not contain files of the SU700
     * @throws IOException Could not read the image
     */
    public static List<Su700Volume> readDiskImage (final File image, final String imageName, final INotifier notifier) throws IOException
    {
        final List<Su700Volume> volumes = new ArrayList<> ();
        if (ASeriesDiskImage.isDiskImage (image))
        {
            for (final ASeriesVolume source: ASeriesDiskImage.readVolumes (image, notifier))
            {
                final Su700Volume volume = new Su700Volume (source.getName (), source.getPartitionName ());
                for (final String folder: Arrays.asList (ASeriesVolume.NO_FOLDER, FOLDER_SONGS, FOLDER_SAMPLES))
                    for (final Map.Entry<String, ASeriesVolume.FileReader> file: source.getFiles (folder).entrySet ())
                        volume.addFile (file.getKey (), file.getValue ());
                if (!volume.files.isEmpty ())
                    volumes.add (volume);
            }
            return volumes;
        }

        if (image.length () > MAX_FLOPPY_SIZE)
            return volumes;
        final AkaiMPC2000DiskImage floppy = new AkaiMPC2000DiskImage (image);
        final Su700Volume volume = new Su700Volume (imageName, "");
        for (final AkaiMPC2000DirectoryEntry entry: floppy.getEntries ())
            volume.addFile (entry.getFullName (), () -> floppy.readFile (entry, notifier));
        if (!volume.files.isEmpty ())
            volumes.add (volume);
        return volumes;
    }


    /**
     * Get the name of the volume.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the name of the partition which contains the volume.
     *
     * @return The name, may be empty
     */
    public String getPartitionName ()
    {
        return this.partitionName;
    }


    /**
     * Test if the volume contains a part of songs which are divided across several floppy disks.
     *
     * @return True if this is the case
     */
    public boolean isDivided ()
    {
        for (final String fileName: this.files.keySet ())
            if (fileName.startsWith (DIVIDED_FILE))
                return true;
        return false;
    }


    /**
     * Get the names of all files with an ending.
     *
     * @param ending The ending
     * @return The names without the ending in alphabetical order
     */
    public List<String> getNames (final String ending)
    {
        final List<String> names = new ArrayList<> ();
        for (final String fileName: this.files.keySet ())
            if (fileName.endsWith (ending))
                names.add (fileName.substring (0, fileName.length () - ending.length ()));
        return names;
    }


    /**
     * Read a file.
     *
     * @param fileName The name of the file incl. its ending
     * @return The content, empty if the file does not exist
     * @throws IOException Could not read the file
     */
    public Optional<byte []> readFile (final String fileName) throws IOException
    {
        final ASeriesVolume.FileReader reader = this.files.get (normalize (fileName));
        return reader == null ? Optional.empty () : Optional.of (reader.read ());
    }


    /**
     * Add all files of a folder.
     *
     * @param folder The folder
     */
    private void addFolder (final File folder)
    {
        final File [] children = folder.listFiles (File::isFile);
        if (children != null)
            for (final File child: children)
                this.addFile (child.getName (), () -> Files.readAllBytes (child.toPath ()));
    }


    /**
     * Add a file if it is one of the SU700.
     *
     * @param fileName The name of the file
     * @param reader Reads the content of the file
     */
    private void addFile (final String fileName, final ASeriesVolume.FileReader reader)
    {
        if (isRelevant (fileName))
            this.files.put (normalize (fileName), reader);
    }


    /**
     * Test if a file is one of the SU700.
     *
     * @param fileName The name of the file
     * @return True if this is the case
     */
    private static boolean isRelevant (final String fileName)
    {
        final String normalized = normalize (fileName);
        return SONG_LIST.equals (normalized) || normalized.endsWith (ENDING_SONG) || normalized.endsWith (ENDING_SAMPLE) || normalized.startsWith (DIVIDED_FILE);
    }


    /**
     * Normalize the name of a file. The names have 8 characters, on a hard disk they are filled up
     * with spaces in front of the ending. FAT only knows upper case.
     *
     * @param fileName The name
     * @return The name in upper case without the spaces in front of the ending
     */
    static String normalize (final String fileName)
    {
        final String upper = fileName.toUpperCase (Locale.US);
        final int pos = upper.lastIndexOf ('.');
        return pos < 0 ? upper.stripTrailing () : upper.substring (0, pos).stripTrailing () + upper.substring (pos).stripTrailing ();
    }
}
