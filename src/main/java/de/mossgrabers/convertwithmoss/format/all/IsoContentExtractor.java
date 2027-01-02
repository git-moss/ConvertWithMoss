// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.all;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

import de.mossgrabers.convertwithmoss.file.iso9660.Iso9660Image;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Extracts the content of plain CD-ROM images (ISO 9660) into temporary folders. Since the samples
 * of a multi-sample are read when it is written, the files must be kept until the end of the
 * conversion.
 *
 * @author Jürgen Moßgraber
 */
class IsoContentExtractor
{
    /** The characters which are not allowed in file names on Windows. */
    private static final Pattern  ILLEGAL_CHARACTERS = Pattern.compile ("[\\\\/:*?\"<>|\\x00-\\x1F]");
    /** Protects against damaged images with endless directories. */
    private static final int      MAX_DEPTH          = 32;

    /** The content folders of the already extracted images. */
    private final Map<File, File> contentFolders     = new HashMap<> ();
    /** All created files and folders, a folder is always in front of its content. */
    private final List<File>      createdFiles       = new ArrayList<> ();


    /**
     * A file to extract.
     *
     * @param entry The entry in the image
     * @param path The names of the folders and of the file
     */
    private record IsoFile (Iso9660Image.Entry entry, List<String> path)
    {
        // Intentionally empty
    }


    /**
     * Extract the content of an image, if it contains at least one of the wanted files. In this
     * case all files are extracted, since the wanted ones might need other ones. An image which was
     * already extracted is not extracted again.
     *
     * @param isoFile The image
     * @param endings The endings of the wanted files in lower-case
     * @param isCancelled Returns true if the process was cancelled
     * @param startCallback Called before the extraction starts
     * @return The folder which has the name of the image, empty if there is no wanted file or the
     *         process was cancelled
     * @throws IOException Could not extract the files
     */
    synchronized Optional<File> extract (final File isoFile, final Set<String> endings, final BooleanSupplier isCancelled, final Runnable startCallback) throws IOException
    {
        final File existingFolder = this.contentFolders.get (isoFile);
        if (existingFolder != null)
            return Optional.of (existingFolder);

        final Iso9660Image image = new Iso9660Image (isoFile, true);
        final List<IsoFile> files = new ArrayList<> ();
        collectFiles (image, image.getRoot (), new ArrayList<> (), files);

        long size = 0;
        boolean hasWantedFile = false;
        for (final IsoFile file: files)
        {
            size += file.entry.size ();
            hasWantedFile |= hasEnding (file.path.get (file.path.size () - 1), endings);
        }
        if (!hasWantedFile)
            return Optional.empty ();

        startCallback.run ();
        final File temporaryFolder = Files.createTempDirectory ("ConvertWithMoss-").toFile ();
        this.register (temporaryFolder);
        if (temporaryFolder.getUsableSpace () < size)
            throw new IOException (Functions.getMessage ("IDS_ALL_NOT_ENOUGH_SPACE", temporaryFolder.getParent (), Long.toString (size / (1024 * 1024) + 1)));

        final File contentFolder = this.createFolder (temporaryFolder, FileUtils.getNameWithoutType (isoFile));
        for (final IsoFile file: files)
        {
            if (isCancelled.getAsBoolean ())
                return Optional.empty ();

            File folder = contentFolder;
            final int numFolders = file.path.size () - 1;
            for (int i = 0; i < numFolders; i++)
                folder = this.createFolder (folder, file.path.get (i));
            final File destinationFile = new File (folder, file.path.get (numFolders));
            this.register (destinationFile);
            image.extract (file.entry, destinationFile);
        }

        this.contentFolders.put (isoFile, contentFolder);
        return Optional.of (contentFolder);
    }


    /**
     * Delete all extracted files.
     */
    synchronized void dispose ()
    {
        for (int i = this.createdFiles.size () - 1; i >= 0; i--)
            try
            {
                Files.deleteIfExists (this.createdFiles.get (i).toPath ());
            }
            catch (final IOException _)
            {
                // Still in use, it is deleted when the application is closed
            }
        this.createdFiles.clear ();
        this.contentFolders.clear ();
    }


    private static void collectFiles (final Iso9660Image image, final Iso9660Image.Entry directory, final List<String> path, final List<IsoFile> files) throws IOException
    {
        if (path.size () > MAX_DEPTH)
            throw new IOException ("Damaged directory: " + directory.name ());

        for (final Iso9660Image.Entry entry: image.list (directory))
        {
            final List<String> entryPath = new ArrayList<> (path);
            entryPath.add (createSafeName (entry.name ()));
            if (entry.isDirectory ())
                collectFiles (image, entry, entryPath, files);
            else
                files.add (new IsoFile (entry, entryPath));
        }
    }


    /**
     * The name must not lead out of the destination folder and must be valid on all systems. All
     * other characters are kept since the files reference each other by their names.
     *
     * @param name The name of the entry
     * @return The name to use
     */
    private static String createSafeName (final String name)
    {
        final String safeName = ILLEGAL_CHARACTERS.matcher (name).replaceAll ("_").trim ();
        return safeName.isEmpty () || ".".equals (safeName) || "..".equals (safeName) ? "_" : safeName;
    }


    private File createFolder (final File parentFolder, final String name) throws IOException
    {
        final File folder = new File (parentFolder, name);
        if (folder.isDirectory ())
            return folder;
        if (!folder.mkdir ())
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED", folder.getAbsolutePath ()));
        this.register (folder);
        return folder;
    }


    private void register (final File file)
    {
        this.createdFiles.add (file);
        // For the command line and if a file is still in use
        file.deleteOnExit ();
    }


    private static boolean hasEnding (final String fileName, final Set<String> endings)
    {
        final String name = fileName.toLowerCase (Locale.US);
        for (final String ending: endings)
            if (name.endsWith (ending))
                return true;
        return false;
    }
}
