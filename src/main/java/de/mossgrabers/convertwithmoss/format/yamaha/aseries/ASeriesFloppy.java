// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat.AkaiMPC2000DirectoryEntry;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.diskformat.AkaiMPC2000DiskImage;
import de.mossgrabers.tools.FileUtils;


/**
 * The floppy disks of the Yamaha A3000/A4000/A5000, either as an image or as a folder with the
 * files of the disk. A disk contains one volume in FAT12 format. All files are in the root
 * directory and have shortened names (e.g. RHODES_C.003), the kind and the name of an object are
 * therefore read from its header.
 * <p>
 * The file YAMAHA.SYM starts with a zero followed by entries of 38 bytes: the first one is the name
 * of the volume, the entry n + 1 the full path of the file with the ending n. The path '\A3000.SYM'
 * marks a single disk. A volume which does not fit on one disk is continued on further ones: the
 * markers have an additional letter (\A3000F.SYM on the first and \A3000E.SYM on the last disk) and
 * the number of the disk replaces the last 2 characters of the volume name. A wave can be split
 * across disks, each part has a header which contains its position.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesFloppy
{
    private static final String    INDEX_FILE       = "YAMAHA.SYM";
    /** The name of the index file as it is stored in a FAT directory. */
    private static final String    INDEX_FAT_NAME   = "YAMAHA  SYM";
    private static final int       INDEX_ENTRY_SIZE = 38;
    private static final String    MARKER_START     = "\\A3000";
    private static final String    MARKER_END       = ".SYM";
    /** The length of the volume name without the number of the disk. */
    private static final int       SET_NAME_LENGTH  = 14;

    /** The size of a 2.88MB disk, which is larger than all disks which the samplers support. */
    private static final int       MAX_DISK_SIZE    = 2949120;
    private static final int       SECTOR           = 512;
    private static final int       DIRECTORY_ENTRY  = 32;
    private static final String [] IMAGE_ENDINGS    =
    {
        ".img",
        ".ima"
    };

    private static final int       WAVE_HEADER_SIZE = 0x10;
    private static final int       WAVE_TOTAL_SIZE  = 0x1C;
    private static final int       WAVE_PART_SIZE   = 0x20;
    private static final int       WAVE_PART_OFFSET = 0x24;


    /**
     * The information about a disk.
     *
     * @param file The image or folder
     * @param name The name of the volume (without the number of the disk)
     * @param number The number of the disk, 0 if the volume is not distributed across several disks
     */
    private record Disk (File file, String name, int number)
    {
        // Intentionally empty
    }


    /**
     * Private constructor for utility class.
     */
    private ASeriesFloppy ()
    {
        // Intentionally empty
    }


    /**
     * Test if a file is the image of an A-series floppy disk.
     *
     * @param file The file
     * @return True if it contains the index file
     */
    public static boolean isFloppyImage (final File file)
    {
        if (!file.isFile () || file.length () > MAX_DISK_SIZE)
            return false;
        try
        {
            return isFloppyImage (Files.readAllBytes (file.toPath ()));
        }
        catch (final IOException _)
        {
            return false;
        }
    }


    /**
     * Test if the data is the start of the image of an A-series floppy disk.
     *
     * @param data The data, which must contain the root directory
     * @return True if the root directory contains the index file
     */
    public static boolean isFloppyImage (final byte [] data)
    {
        if (data.length < SECTOR || readLittleEndian16 (data, 11) != SECTOR)
            return false;
        final int reservedSectors = readLittleEndian16 (data, 14);
        final int numFATs = data[16] & 0xFF;
        final int numEntries = readLittleEndian16 (data, 17);
        final int sectorsPerFAT = readLittleEndian16 (data, 22);
        final long rootDirectory = (reservedSectors + (long) numFATs * sectorsPerFAT) * SECTOR;
        for (int i = 0; i < numEntries; i++)
        {
            final long offset = rootDirectory + (long) i * DIRECTORY_ENTRY;
            if (offset + DIRECTORY_ENTRY > data.length || data[(int) offset] == 0)
                return false;
            if (INDEX_FAT_NAME.equals (new String (data, (int) offset, INDEX_FAT_NAME.length (), StandardCharsets.US_ASCII)))
                return true;
        }
        return false;
    }


    /**
     * Test if a folder contains the files of an A-series floppy disk.
     *
     * @param folder The folder
     * @return True if it contains the index file
     */
    public static boolean isFloppyFolder (final File folder)
    {
        return folder.isDirectory () && findIndexFile (folder).isPresent ();
    }


    /**
     * Read the volume of a floppy disk. If the volume is distributed across several disks, the
     * other ones are searched next to the first one.
     *
     * @param source The image or the folder of the disk
     * @param notifier Where to report errors
     * @return The volume, empty if this is one of the further disks of a volume whose first disk is
     *         present as well
     * @throws IOException Could not read a disk
     */
    public static Optional<ASeriesVolume> readVolume (final File source, final INotifier notifier) throws IOException
    {
        final List<Disk> disks = findDisks (source, notifier);
        final Disk firstDisk = disks.get (0);
        if (!isSameFile (firstDisk.file (), source))
        {
            notifier.log ("IDS_ASERIES_CONTINUED_DISK", source.getName (), firstDisk.file ().getName ());
            return Optional.empty ();
        }

        final String name = firstDisk.name ().isBlank () ? getFileName (source) : firstDisk.name ();
        final ASeriesVolume volume = new ASeriesVolume (name, "");
        final Map<String, List<byte []>> waves = new LinkedHashMap<> ();
        for (final Disk disk: disks)
            for (final byte [] data: readFiles (disk.file (), notifier).values ())
            {
                final String kind = ASeriesFile.getKind (data);
                if (kind == null)
                    continue;
                final String objectName = ASeriesFile.readName (data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH);
                if (ASeriesFile.KIND_WAVE.equals (kind))
                    waves.computeIfAbsent (objectName, _ -> new ArrayList<> ()).add (data);
                else
                    volume.addFile (kind, objectName, () -> data);
            }

        for (final Map.Entry<String, List<byte []>> wave: waves.entrySet ())
        {
            final Optional<byte []> data = joinWave (wave.getKey (), wave.getValue (), notifier);
            if (data.isPresent ())
                volume.addFile (ASeriesFile.KIND_WAVE, wave.getKey (), data::get);
        }
        return Optional.of (volume);
    }


    /**
     * Join the parts of a wave which is split across several disks.
     *
     * @param name The name of the wave
     * @param parts The files of the wave, normally only one
     * @param notifier Where to report a missing part
     * @return The content of the complete wave file. Ends in front of the first missing part and is
     *         empty if this is the first one
     */
    private static Optional<byte []> joinWave (final String name, final List<byte []> parts, final INotifier notifier)
    {
        parts.sort (Comparator.comparingInt (part -> ASeriesFile.readInt32 (part, WAVE_PART_OFFSET)));

        final byte [] firstPart = parts.get (0);
        final int totalSize = ASeriesFile.readInt32 (firstPart, WAVE_TOTAL_SIZE);
        final ByteArrayOutputStream out = new ByteArrayOutputStream ();
        final int firstHeaderSize = ASeriesFile.readInt32 (firstPart, WAVE_HEADER_SIZE);
        if (firstHeaderSize < ASeriesFile.OFFSET_NAME + ASeriesFile.NAME_LENGTH || firstHeaderSize > firstPart.length)
            return Optional.of (firstPart);
        out.write (firstPart, 0, firstHeaderSize);

        int position = 0;
        for (final byte [] part: parts)
        {
            final int headerSize = ASeriesFile.readInt32 (part, WAVE_HEADER_SIZE);
            if (ASeriesFile.readInt32 (part, WAVE_PART_OFFSET) != position || headerSize < 0 || headerSize > part.length)
                continue;
            final int size = Math.clamp (ASeriesFile.readInt32 (part, WAVE_PART_SIZE), 0, part.length - headerSize);
            out.write (part, headerSize, size);
            position += size;
        }

        if (position < totalSize)
            notifier.logError ("IDS_ASERIES_INCOMPLETE_WAVE", name);
        if (position == 0)
            return Optional.empty ();

        final byte [] data = out.toByteArray ();
        ASeriesFile.writeInt32 (data, WAVE_TOTAL_SIZE, position);
        ASeriesFile.writeInt32 (data, WAVE_PART_SIZE, position);
        ASeriesFile.writeInt32 (data, WAVE_PART_OFFSET, 0);
        return Optional.of (data);
    }


    /**
     * Find all disks of the volume to which a disk belongs.
     *
     * @param source The image or the folder of the disk
     * @param notifier Where to report errors
     * @return The disks sorted by their number, only the given one if it is a single disk
     * @throws IOException Could not read the disk
     */
    private static List<Disk> findDisks (final File source, final INotifier notifier) throws IOException
    {
        final Disk sourceDisk = readDisk (source, notifier);
        final File parent = source.getAbsoluteFile ().getParentFile ();
        final File [] siblings = parent == null ? null : parent.listFiles (file -> source.isDirectory () ? isFloppyFolder (file) : hasImageEnding (file) && isFloppyImage (file));
        if (sourceDisk.number () == 0 || siblings == null)
            return List.of (sourceDisk);

        final List<Disk> disks = new ArrayList<> ();
        for (final File sibling: siblings)
        {
            final Disk disk = isSameFile (sibling, source) ? sourceDisk : readDisk (sibling, notifier);
            if (disk.number () > 0 && disk.name ().equals (sourceDisk.name ()))
                disks.add (disk);
        }
        // The source might not have one of the endings if it was selected directly
        if (disks.stream ().noneMatch (disk -> isSameFile (disk.file (), source)))
            disks.add (sourceDisk);
        disks.sort (Comparator.comparingInt (Disk::number).thenComparing (disk -> disk.file ().getName (), String.CASE_INSENSITIVE_ORDER));

        // The name might be blank, therefore there can be several volumes with the same name. Each
        // disk continues the first volume which ends with the previous disk
        final List<List<Disk>> volumes = new ArrayList<> ();
        for (final Disk disk: disks)
        {
            List<Disk> match = null;
            for (final List<Disk> volume: volumes)
                if (volume.get (volume.size () - 1).number () == disk.number () - 1)
                {
                    match = volume;
                    break;
                }
            if (match == null)
            {
                match = new ArrayList<> ();
                volumes.add (match);
            }
            match.add (disk);
        }
        for (final List<Disk> volume: volumes)
            for (final Disk disk: volume)
                if (isSameFile (disk.file (), source))
                    return volume;
        return List.of (sourceDisk);
    }


    /**
     * Read the information about a disk from its index file.
     *
     * @param source The image or the folder of the disk
     * @param notifier Where to report errors
     * @return The information
     * @throws IOException Could not read the disk
     */
    private static Disk readDisk (final File source, final INotifier notifier) throws IOException
    {
        final byte [] index;
        if (source.isDirectory ())
        {
            final Optional<File> indexFile = findIndexFile (source);
            index = indexFile.isPresent () ? Files.readAllBytes (indexFile.get ().toPath ()) : new byte [0];
        }
        else
            index = readFiles (source, notifier).getOrDefault (INDEX_FILE, new byte [0]);

        boolean isContinued = false;
        for (int offset = 1 + INDEX_ENTRY_SIZE; offset + INDEX_ENTRY_SIZE <= index.length; offset += INDEX_ENTRY_SIZE)
        {
            final String path = readIndexEntry (index, offset);
            if (path.startsWith (MARKER_START) && path.endsWith (MARKER_END) && path.length () > MARKER_START.length () + MARKER_END.length ())
                isContinued = true;
        }

        final String name = readIndexEntry (index, 1);
        if (isContinued && name.length () == ASeriesFile.NAME_LENGTH)
        {
            final String number = name.substring (SET_NAME_LENGTH).trim ();
            if (number.matches ("\\d+"))
                return new Disk (source, name.substring (0, SET_NAME_LENGTH).stripTrailing (), Integer.parseInt (number));
        }
        return new Disk (source, name.stripTrailing (), 0);
    }


    /**
     * Read an entry of the index file.
     *
     * @param index The content of the index file
     * @param offset The offset of the entry
     * @return The text up to the first zero
     */
    private static String readIndexEntry (final byte [] index, final int offset)
    {
        int end = offset;
        while (end < index.length && end < offset + INDEX_ENTRY_SIZE && index[end] != 0)
            end++;
        return new String (index, Math.min (offset, index.length), Math.max (0, end - offset), StandardCharsets.ISO_8859_1);
    }


    /**
     * Read all files of a disk.
     *
     * @param source The image or the folder of the disk
     * @param notifier Where to report errors
     * @return The content of the files by their (upper case) names
     * @throws IOException Could not read the disk
     */
    private static Map<String, byte []> readFiles (final File source, final INotifier notifier) throws IOException
    {
        final Map<String, byte []> files = new LinkedHashMap<> ();
        if (source.isDirectory ())
        {
            final File [] children = source.listFiles (file -> file.isFile () && !file.getName ().startsWith (".") && file.length () <= MAX_DISK_SIZE);
            if (children == null)
                throw new IOException ("Could not read the folder.");
            Arrays.sort (children, Comparator.comparing (File::getName, String.CASE_INSENSITIVE_ORDER));
            for (final File child: children)
                files.put (child.getName ().toUpperCase (Locale.US), Files.readAllBytes (child.toPath ()));
            return files;
        }

        final AkaiMPC2000DiskImage image = new AkaiMPC2000DiskImage (source);
        for (final AkaiMPC2000DirectoryEntry entry: image.getEntries ())
            files.put (entry.getFullName ().toUpperCase (Locale.US), image.readFile (entry, notifier));
        return files;
    }


    /**
     * Find the index file in a folder.
     *
     * @param folder The folder
     * @return The index file
     */
    private static Optional<File> findIndexFile (final File folder)
    {
        final File [] files = folder.listFiles (file -> INDEX_FILE.equalsIgnoreCase (file.getName ()) && file.isFile ());
        return files == null || files.length == 0 ? Optional.empty () : Optional.of (files[0]);
    }


    /**
     * Test if a file has one of the endings of floppy disk images.
     *
     * @param file The file
     * @return True if this is the case
     */
    private static boolean hasImageEnding (final File file)
    {
        final String lower = file.getName ().toLowerCase (Locale.US);
        for (final String ending: IMAGE_ENDINGS)
            if (lower.endsWith (ending))
                return true;
        return false;
    }


    /**
     * Test if 2 files are the same one, one of them might have a relative path.
     *
     * @param file1 The first file
     * @param file2 The second file
     * @return True if they are the same
     */
    private static boolean isSameFile (final File file1, final File file2)
    {
        return file1.getAbsoluteFile ().equals (file2.getAbsoluteFile ());
    }


    /**
     * Get the name of a disk from its file name.
     *
     * @param source The image or the folder of the disk
     * @return The name
     */
    private static String getFileName (final File source)
    {
        return source.isDirectory () ? source.getName () : FileUtils.getNameWithoutType (source);
    }


    /**
     * Read an unsigned 16-bit little-endian value.
     *
     * @param data The data
     * @param offset The offset
     * @return The value
     */
    private static int readLittleEndian16 (final byte [] data, final int offset)
    {
        return data[offset] & 0xFF | (data[offset + 1] & 0xFF) << 8;
    }
}
