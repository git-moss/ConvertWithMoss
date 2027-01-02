// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import de.mossgrabers.convertwithmoss.project.core.IMediaFiles;


/**
 * Access to the files of a Bitwig Studio project. The audio files are stored in the folder of the
 * project or anywhere else, the states of the plug-ins in a ZIP archive at the end of the project
 * file.
 *
 * @author Jürgen Moßgraber
 */
class BitwigMediaFiles implements IMediaFiles
{
    private final Map<String, File>   audioFiles   = new LinkedHashMap<> ();
    private final Map<String, String> pluginStates = new LinkedHashMap<> ();
    private final ZipFile             zipFile;


    /**
     * Constructor.
     *
     * @param projectFile The project file
     * @throws IOException Could not open the file
     */
    BitwigMediaFiles (final File projectFile) throws IOException
    {
        ZipFile archive = null;
        try
        {
            archive = new ZipFile (projectFile);
        }
        catch (final ZipException _)
        {
            // There is no ZIP archive if the project contains no plug-ins
        }
        this.zipFile = archive;
    }


    /**
     * Add the state of a plug-in.
     *
     * @param id The ID to use
     * @param path The path in the ZIP archive
     * @return False if it does not exist
     */
    boolean addPluginState (final String id, final String path)
    {
        if (this.zipFile == null || this.zipFile.getEntry (path) == null)
            return false;
        this.pluginStates.put (id, path);
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public InputStream stream (final String id) throws IOException
    {
        final File audioFile = this.audioFiles.get (id);
        if (audioFile != null)
            return new FileInputStream (audioFile);
        final String path = this.pluginStates.get (id);
        final ZipEntry entry = path == null ? null : this.zipFile.getEntry (path);
        if (entry == null)
            throw new FileNotFoundException (id);
        return this.zipFile.getInputStream (entry);
    }


    /** {@inheritDoc} */
    @Override
    public void add (final String id, final File mediaFile)
    {
        this.audioFiles.put (id, mediaFile);
    }


    /** {@inheritDoc} */
    @Override
    public List<String> getAll ()
    {
        final List<String> ids = new ArrayList<> (this.audioFiles.keySet ());
        ids.addAll (this.pluginStates.keySet ());
        return ids;
    }


    /** {@inheritDoc} */
    @Override
    public void close () throws IOException
    {
        if (this.zipFile != null)
            this.zipFile.close ();
    }
}
