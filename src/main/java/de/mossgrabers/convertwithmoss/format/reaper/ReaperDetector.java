// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;
import de.mossgrabers.convertwithmoss.format.reaper.model.ReaperProject;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects the ReaSamplOmatic5000 plug-ins in Reaper projects, track templates and FX chains. All
 * plug-ins of a track are combined to one multi-sample.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperDetector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String ENDING_FX_CHAIN       = ".rfxchain";
    private static final String ENDING_TRACK_TEMPLATE = ".rtracktemplate";


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public ReaperDetector (final INotifier notifier)
    {
        super ("Cockos Reaper", "Reaper", notifier, new MetadataSettingsUI ("Reaper"), ".rpp", ENDING_TRACK_TEMPLATE, ENDING_FX_CHAIN);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        for (final IInstrumentSource instrument: this.readInstruments (sourceFile))
            multisampleSources.add (instrument.getMultisampleSource ());
        return multisampleSources;
    }


    /** {@inheritDoc} */
    @Override
    protected List<IPerformanceSource> readPerformanceFile (final File sourceFile)
    {
        final List<IInstrumentSource> instruments = this.readInstruments (sourceFile);
        if (instruments.isEmpty ())
            return Collections.emptyList ();
        final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
        performanceSource.setName (FileUtils.getNameWithoutType (sourceFile));
        for (final IInstrumentSource instrument: instruments)
            performanceSource.addInstrument (instrument);
        return Collections.singletonList (performanceSource);
    }


    /**
     * Read all tracks which contain at least one ReaSamplOmatic5000.
     *
     * @param sourceFile The project, track template or FX chain
     * @return The instruments with the mixer settings of the tracks
     */
    private List<IInstrumentSource> readInstruments (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        final Chunk rootChunk;
        try
        {
            rootChunk = parseFile (sourceFile);
        }
        catch (final IOException | ParseException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }

        final ReaperInstrumentReader reader = new ReaperInstrumentReader (this.notifier, sourceFile.getAbsoluteFile ().getParentFile (), (name, groups) -> this.createMultisampleSource (sourceFile, name, groups));
        final List<IInstrumentSource> instruments = new ArrayList<> ();
        for (final Node node: rootChunk.getChildNodes (ReaperProject.CHUNK_TRACK))
        {
            if (this.waitForDelivery ())
                return Collections.emptyList ();
            if (!(node instanceof final Chunk trackChunk))
                continue;
            String name = getParameter (trackChunk, "NAME", 0, "");
            if (name.isBlank ())
                name = FileUtils.getNameWithoutType (sourceFile);
            final Optional<IInstrumentSource> optInstrument = reader.read (name, trackChunk);
            if (optInstrument.isEmpty ())
                continue;

            final IInstrumentSource instrument = optInstrument.get ();
            final double volume = parseDouble (getParameter (trackChunk, "VOLPAN", 0, "1"), 1);
            instrument.setGain (volume <= 0 ? -96 : 20.0 * Math.log10 (volume));
            instrument.setPanning (Math.clamp (parseDouble (getParameter (trackChunk, "VOLPAN", 1, "0"), 0), -1, 1));
            instrument.setMute (parseDouble (getParameter (trackChunk, "MUTESOLO", 0, "0"), 0) > 0);
            instrument.setSolo (parseDouble (getParameter (trackChunk, "MUTESOLO", 1, "0"), 0) > 0);
            instruments.add (instrument);
        }
        if (instruments.isEmpty ())
            this.notifier.logError ("IDS_REAPER_NO_SAMPLER", sourceFile.getName ());
        return instruments;
    }


    /**
     * Parse a file. Track templates and FX chains contain only a part of a project.
     *
     * @param sourceFile The file
     * @return The project
     * @throws IOException Could not read the file
     * @throws ParseException The structure of the file is broken
     */
    private static Chunk parseFile (final File sourceFile) throws IOException, ParseException
    {
        final List<String> lines = new ArrayList<> (Files.readAllLines (sourceFile.toPath (), StandardCharsets.UTF_8));
        final String fileName = sourceFile.getName ().toLowerCase (Locale.US);
        final boolean isChain = fileName.endsWith (ENDING_FX_CHAIN);
        if (isChain)
        {
            lines.addAll (0, List.of ("<TRACK", "<FXCHAIN"));
            lines.addAll (List.of (">", ">"));
        }
        if (isChain || fileName.endsWith (ENDING_TRACK_TEMPLATE))
        {
            lines.add (0, "<REAPER_PROJECT");
            lines.add (">");
        }
        return ReaperProject.parse (lines);
    }


    private static String getParameter (final Chunk chunk, final String name, final int index, final String defaultValue)
    {
        final Optional<Node> node = chunk.getChildNode (name);
        return node.isEmpty () || node.get ().getParameters ().size () <= index ? defaultValue : node.get ().getParameters ().get (index);
    }


    private static double parseDouble (final String value, final double defaultValue)
    {
        try
        {
            return Double.parseDouble (value);
        }
        catch (final NumberFormatException _)
        {
            return defaultValue;
        }
    }
}
