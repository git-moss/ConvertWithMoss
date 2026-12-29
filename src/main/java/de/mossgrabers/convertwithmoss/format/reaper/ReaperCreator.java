// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;
import de.mossgrabers.convertwithmoss.format.reaper.model.ReaperProject;


/**
 * Creates Reaper files which play the multi-samples with ReaSamplOmatic5000 plug-ins, one for each
 * sample. A multi-sample is written as a track template, libraries and performances as a project
 * with one track for each multi-sample.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperCreator extends AbstractWavCreator<WavChunkSettingsUI>
{
    /** All channels of all MIDI inputs, as it is stored by Reaper. */
    private static final String MIDI_INPUT_ALL = "5088";


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ReaperCreator (final INotifier notifier)
    {
        super ("Cockos Reaper", "Reaper", notifier, new WavChunkSettingsUI ("Reaper"));
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        if (this.isEmpty (multisampleSource))
            return;

        final String name = multisampleSource.getName ();
        final File templateFile = this.createUniqueFilename (destinationFolder, name, "RTrackTemplate");
        this.notifier.log ("IDS_NOTIFY_STORING", templateFile.getAbsolutePath ());

        // A template does not know its own folder, therefore the full path is necessary
        final String fileName = templateFile.getName ();
        final File sampleFolder = new File (destinationFolder, fileName.substring (0, fileName.lastIndexOf ('.')) + FOLDER_POSTFIX).getAbsoluteFile ();
        safeCreateDirectory (sampleFolder);
        final ReaperInstrumentWriter writer = new ReaperInstrumentWriter (this.notifier, this::isCancelled, this.settingsConfiguration, sampleFolder.getPath () + File.separator, false);
        final Chunk trackChunk = createTrack (name, new DefaultInstrumentSource (multisampleSource, IInstrumentSource.MIDI_CHANNEL_OMNI), writer);
        Files.writeString (templateFile.toPath (), ReaperProject.format (trackChunk), StandardCharsets.UTF_8);
        writer.writeSamples (sampleFolder);

        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
        performanceSource.setName (libraryName);
        for (final IMultisampleSource multisampleSource: multisampleSources)
            performanceSource.addInstrument (new DefaultInstrumentSource (multisampleSource, IInstrumentSource.MIDI_CHANNEL_OMNI));
        this.createPerformance (destinationFolder, performanceSource);
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        final List<IInstrumentSource> instruments = new ArrayList<> (performanceSource.getInstruments ());
        instruments.removeIf (instrument -> this.isEmpty (instrument.getMultisampleSource ()));
        if (instruments.isEmpty ())
            return;

        final File projectFolder = this.createUniqueFilename (destinationFolder, performanceSource.getName (), "");
        safeCreateDirectory (projectFolder);
        final File projectFile = new File (projectFolder, projectFolder.getName () + ".rpp");
        this.notifier.log ("IDS_NOTIFY_STORING", projectFile.getAbsolutePath ());

        final Chunk rootChunk = new Chunk ();
        rootChunk.setName ("REAPER_PROJECT");
        rootChunk.addParameters (List.of ("0.1", "6.33/win64"));
        // Do not depend on the default settings of the user
        setNode (rootChunk, "TEMPO", "120", "4", "4");
        setNode (rootChunk, "MASTER_NCH", "2");
        setNode (rootChunk, "MASTER_VOLUME", "1", "0");
        setNode (rootChunk, "MASTERMUTESOLO", "0");
        for (final IInstrumentSource instrument: instruments)
        {
            if (this.isCancelled ())
                return;
            // Store the samples of each track in a sub-folder. The project can be moved since the
            // paths are relative
            final String name = instrument.getName () == null || instrument.getName ().isBlank () ? instrument.getMultisampleSource ().getName () : instrument.getName ();
            final File sampleFolder = this.createUniqueFilename (projectFolder, name, "");
            safeCreateDirectory (sampleFolder);
            final ReaperInstrumentWriter writer = new ReaperInstrumentWriter (this.notifier, this::isCancelled, this.settingsConfiguration, sampleFolder.getName () + File.separator, true);

            final Chunk trackChunk = createTrack (name, instrument, writer);
            rootChunk.addChildNode (trackChunk);
            writer.writeSamples (sampleFolder);
        }
        Files.writeString (projectFile.toPath (), ReaperProject.format (rootChunk), StandardCharsets.UTF_8);

        this.progress.notifyDone ();
    }


    private boolean isEmpty (final IMultisampleSource multisampleSource)
    {
        if (!multisampleSource.getNonEmptyGroups (true).isEmpty ())
            return false;
        this.notifier.logError ("IDS_ERR_NO_GROUPS_IN_INST_SOURCE_SKIPPED", multisampleSource.getName ());
        return true;
    }


    /**
     * Create a track with the samplers and the mixer settings of an instrument.
     *
     * @param name The name of the track
     * @param instrument The instrument
     * @param writer The writer for the samplers
     * @return The track
     * @throws IOException Could not read the samples
     */
    private static Chunk createTrack (final String name, final IInstrumentSource instrument, final ReaperInstrumentWriter writer) throws IOException
    {
        final Chunk trackChunk = new Chunk ();
        trackChunk.setName (ReaperProject.CHUNK_TRACK);
        setNode (trackChunk, "NAME", name);
        // The track is not armed but already plays all channels of all MIDI inputs if it is
        setNode (trackChunk, "REC", "0", MIDI_INPUT_ALL, "1", "0", "0", "0", "0", "0");
        setNode (trackChunk, "NCHAN", "2");
        setNode (trackChunk, "MAINSEND", "1", "0");

        // The mixer settings are stored in the track
        final double gain = instrument.getGain ();
        final double panorama = instrument.getPanning ();
        instrument.setGain (0);
        instrument.setPanning (0);
        final double volume = Math.pow (10, gain / 20.0) * writer.addSamplers (trackChunk, name, instrument);
        setNode (trackChunk, "VOLPAN", String.format (Locale.US, "%.6f", Double.valueOf (volume)), String.format (Locale.US, "%.6f", Double.valueOf (Math.clamp (panorama, -1, 1))));
        setNode (trackChunk, "MUTESOLO", instrument.isMute () ? "1" : "0", instrument.isSolo () ? "1" : "0", "0");
        return trackChunk;
    }


    private static void setNode (final Chunk chunk, final String name, final String... parameters)
    {
        final Node node = new Node ();
        node.setName (name);
        node.addParameters (List.of (parameters));
        chunk.addChildNode (node);
    }
}
