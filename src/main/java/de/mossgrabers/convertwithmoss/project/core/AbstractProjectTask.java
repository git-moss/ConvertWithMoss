// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.bitwig.dawproject.Channel;

import de.mossgrabers.convertwithmoss.core.AbstractCoreTask;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;


/**
 * Base class for the sources and destinations of projects.
 *
 * @param <T> The type of the settings
 *
 * @author Jürgen Moßgraber
 */
public abstract class AbstractProjectTask<T extends ICoreTaskSettings> extends AbstractCoreTask<T>
{
    private final AtomicBoolean isCancelled = new AtomicBoolean (false);


    /**
     * Constructor.
     *
     * @param name The descriptive name of the task
     * @param prefix The prefix to use for the metadata properties tags
     * @param notifier The notifier
     * @param settingsConfiguration The configuration of the settings
     * @param fileEndings The file ending(s) of the project files
     */
    protected AbstractProjectTask (final String name, final String prefix, final INotifier notifier, final T settingsConfiguration, final String... fileEndings)
    {
        super (name, prefix, notifier, settingsConfiguration, fileEndings);
    }


    /** {@inheritDoc} */
    @Override
    public void cancel ()
    {
        this.isCancelled.set (true);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isCancelled ()
    {
        return this.isCancelled.get ();
    }


    /**
     * Clears the cancelled state.
     */
    public void clearCancelled ()
    {
        this.isCancelled.set (false);
    }


    /**
     * Log the tracks which have a multi-sample or drum kit. To be used by destinations which cannot
     * store them. The samplers of Reaper are ignored since they are stored as plug-ins.
     *
     * @param dawProject The project
     */
    protected void logInstruments (final DawProjectContainer dawProject)
    {
        final List<MixerTrack> tracks = new ArrayList<> ();
        MixerTrack.collect (dawProject.getProject ().structure, 1, false, tracks);
        final List<String> names = tracks.stream ().filter (track -> dawProject.getInstrument (track.track ()).isPresent () && !hasReaperSampler (track)).map (MixerTrack::name).toList ();
        if (!names.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_INSTRUMENTS_NOT_CONVERTED", String.join (", ", names));
    }


    private static boolean hasReaperSampler (final MixerTrack track)
    {
        final Channel channel = track.track ().channel;
        return channel != null && channel.devices != null && channel.devices.stream ().anyMatch (ProjectInstrument::isReaperSampler);
    }


    /**
     * Copy the content of a media file. Stops as soon as the task is cancelled.
     *
     * @param in The content of the media file
     * @param out Where to write the content
     * @return False if the task was cancelled
     * @throws IOException Could not read or write the file
     */
    protected boolean copyMediaFile (final InputStream in, final OutputStream out) throws IOException
    {
        final byte [] data = new byte [65536];
        int size = 0;
        while ((size = in.read (data)) != -1)
        {
            if (this.isCancelled ())
                return false;
            out.write (data, 0, size);
        }
        return true;
    }


    /**
     * Delete the folder of a project which was not completed. Must only be called if the folder was
     * created by this conversion. If this is not possible an error is logged.
     *
     * @param folder The folder, which does not contain sub-folders
     */
    protected void deleteProjectFolder (final File folder)
    {
        try
        {
            final File [] files = folder.listFiles ();
            if (files != null)
                for (final File file: files)
                    Files.delete (file.toPath ());
            Files.delete (folder.toPath ());
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_DELETE_PROJECT", ex);
        }
    }
}
