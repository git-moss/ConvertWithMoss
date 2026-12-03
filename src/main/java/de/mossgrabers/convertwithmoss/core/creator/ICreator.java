// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.creator;

import java.io.File;
import java.io.IOException;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.DetectSettings;
import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;


/**
 * Creates and stores a multi-sample file.
 *
 * @param <T> The type of the settings
 *
 * @author Jürgen Moßgraber
 */
public interface ICreator<T extends ICoreTaskSettings> extends ICoreTask<T>
{
    /**
     * Check if a preset can be created from a multi-sample source. This is called before anything
     * is written for the preset - also before its output folder is created - so that a source which
     * the destination cannot play does not leave an empty folder behind. A creator which declines a
     * source logs the reason.
     *
     * @param multisampleSource The multi-sample source from which to create the preset
     * @return True if the preset can be created
     * @throws IOException Could not check the source
     */
    default boolean canCreatePreset (final IMultisampleSource multisampleSource) throws IOException
    {
        return true;
    }


    /**
     * Create and store a multi-sample file.
     *
     * @param destinationFolder Where to store the created file
     * @param multisampleSource The multi-sample source from which to create
     * @throws IOException Could not store the file
     */
    void createPreset (File destinationFolder, IMultisampleSource multisampleSource) throws IOException;


    /**
     * Combines several multi-samples input files and stores them into one library file.
     *
     * @param destinationFolder Where to store the created file
     * @param multisampleSources The multi-sample sources from which to create
     * @param libraryName The name to use for the library file
     * @throws IOException Could not store the file
     */
    void createPresetLibrary (File destinationFolder, List<IMultisampleSource> multisampleSources, String libraryName) throws IOException;


    /**
     * Combines several multi-samples input files and stores them into one library file.
     *
     * @param destinationFolder Where to store the created file
     * @param performanceSource The performance source from which to create
     * @throws IOException Could not store the file
     */
    void createPerformance (File destinationFolder, IPerformanceSource performanceSource) throws IOException;


    /**
     * Combines several performance input files and stores them into one library file.
     *
     * @param destinationFolder Where to store the created file
     * @param performanceSources The performance sources from which to create
     * @param libraryName The name to use for the library file
     * @throws IOException Could not store the file
     */
    void createPerformanceLibrary (File destinationFolder, List<IPerformanceSource> performanceSources, String libraryName) throws IOException;


    /**
     * Check if the creator supports to combine several multi-samples into one file.
     *
     * @return Returns true if the creator can combine several files
     */
    boolean supportsPresetLibraries ();


    /**
     * Check if the creator supports to convert a performance source into a performance.
     *
     * @return Returns true if supported
     */
    boolean supportsPerformances ();


    /**
     * Check if the creator supports to combine several performances into one file.
     *
     * @return Returns true if the creator can combine several files
     */
    boolean supportsPerformanceLibraries ();


    /**
     * Check if the creator supports key-switches (the key-switches of the groups). If not, a
     * multi-sample with key-switches is split into one multi-sample for each key-switch before it
     * is handed to the creator.
     *
     * @return Returns true if the creator can store key-switches
     */
    default boolean supportsKeySwitches ()
    {
        return false;
    }


    /**
     * Clears the cancelled state. Call before each run.
     */
    void clearCancelled ();


    /**
     * Check if the target format is compatible with the given processing settings.
     *
     * @param detectSettings The processing settings
     * @return True if compatible
     */
    boolean checkProcessingCompatibility (DetectSettings detectSettings);
}
