// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import de.mossgrabers.convertwithmoss.file.iso9660.Iso9660Image;


/**
 * The CD-ROMs of the Yamaha A3000/A4000/A5000, which use the ISO 9660 format. The root directory
 * contains one folder for each partition, which contains the volumes F001, F002, ... Each volume
 * contains the folders PROG, SBNK, SMPL, ... with the objects, which are named F001, F002, ... as
 * well. The index file 0000 of each folder contains the real names.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesCdRom
{
    /**
     * Private constructor for utility class.
     */
    private ASeriesCdRom ()
    {
        // Intentionally empty
    }


    /**
     * Test if a file is the image of an A-series CD-ROM.
     *
     * @param file The file
     * @return True if it is an ISO 9660 image which contains at least one volume
     */
    public static boolean isCdRom (final File file)
    {
        if (!Iso9660Image.isIso9660Image (file))
            return false;
        try
        {
            final Iso9660Image image = new Iso9660Image (file);
            for (final Iso9660Image.Entry partition: image.list (image.getRoot ()))
                if (partition.isDirectory ())
                    for (final Iso9660Image.Entry volume: image.list (partition))
                        if (volume.isDirectory () && isVolume (image.list (volume)))
                            return true;
        }
        catch (final IOException _)
        {
            // Not readable
        }
        return false;
    }


    /**
     * Read the volumes of all partitions of a CD-ROM image. The content of the objects is read when
     * it is needed.
     *
     * @param file The CD-ROM image
     * @return The volumes
     * @throws IOException Could not read the image
     */
    public static List<ASeriesVolume> readVolumes (final File file) throws IOException
    {
        final Iso9660Image image = new Iso9660Image (file);
        final List<ASeriesVolume> volumes = new ArrayList<> ();
        for (final Iso9660Image.Entry partition: image.list (image.getRoot ()))
        {
            if (!partition.isDirectory ())
                continue;

            final List<Iso9660Image.Entry> entries = image.list (partition);
            final Map<String, String> index = readIndex (image, entries);
            String partitionName = "";
            for (final Iso9660Image.Entry entry: entries)
                if (!entry.isDirectory () && ASeriesVolume.DISK_NAME_OBJECT.equals (index.get (entry.name ())))
                    partitionName = ASeriesFile.readName (image.read (entry), 0, ASeriesFile.NAME_LENGTH);

            for (final Iso9660Image.Entry entry: entries)
            {
                if (!entry.isDirectory ())
                    continue;
                final List<Iso9660Image.Entry> folders = image.list (entry);
                if (isVolume (folders))
                    volumes.add (readVolume (image, folders, index.getOrDefault (entry.name (), entry.name ()), partitionName));
            }
        }
        return volumes;
    }


    /**
     * Read a volume.
     *
     * @param image The CD-ROM image
     * @param folders The content of the folder of the volume
     * @param name The name of the volume
     * @param partitionName The name of the partition
     * @return The volume
     * @throws IOException Could not read a directory
     */
    private static ASeriesVolume readVolume (final Iso9660Image image, final List<Iso9660Image.Entry> folders, final String name, final String partitionName) throws IOException
    {
        final ASeriesVolume volume = new ASeriesVolume (name, partitionName);
        for (final Iso9660Image.Entry folder: folders)
        {
            if (!folder.isDirectory ())
                continue;
            final List<Iso9660Image.Entry> objects = image.list (folder);
            final Map<String, String> index = readIndex (image, objects);
            for (final Iso9660Image.Entry object: objects)
                if (!object.isDirectory () && !ASeriesVolume.INDEX_FILE.equals (object.name ()))
                    volume.addFile (folder.name (), index.getOrDefault (object.name (), object.name ()), () -> image.read (object));
        }
        return volume;
    }


    /**
     * Read the index file of a folder.
     *
     * @param image The CD-ROM image
     * @param entries The content of the folder
     * @return The object names by their file names, empty if there is no index
     * @throws IOException Could not read the index
     */
    private static Map<String, String> readIndex (final Iso9660Image image, final List<Iso9660Image.Entry> entries) throws IOException
    {
        for (final Iso9660Image.Entry entry: entries)
            if (!entry.isDirectory () && ASeriesVolume.INDEX_FILE.equals (entry.name ()))
                return ASeriesVolume.readIndex (image.read (entry));
        return new TreeMap<> ();
    }


    /**
     * Test if a folder is a volume.
     *
     * @param entries The content of the folder
     * @return True if it contains the folders SBNK and SMPL
     */
    private static boolean isVolume (final List<Iso9660Image.Entry> entries)
    {
        boolean hasSamples = false;
        boolean hasWaves = false;
        for (final Iso9660Image.Entry entry: entries)
            if (entry.isDirectory ())
            {
                final String upper = entry.name ().toUpperCase (Locale.US);
                hasSamples |= ASeriesFile.KIND_SAMPLE.equals (upper);
                hasWaves |= ASeriesFile.KIND_WAVE.equals (upper);
            }
        return hasSamples && hasWaves;
    }
}
