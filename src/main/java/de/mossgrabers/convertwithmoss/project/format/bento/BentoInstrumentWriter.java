// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bento;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoCreator;
import de.mossgrabers.convertwithmoss.project.core.ZoneTools;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Writes the multi-samples and drum kits of the tracks of a Bento project. The samples are stored
 * in the folder of the project.
 *
 * @author Jürgen Moßgraber
 */
class BentoInstrumentWriter extends BentoCreator
{
    /** The maximum difference of 2 levels in dB which is ignored. */
    private static final double   GAIN_TOLERANCE     = 0.1;
    private static final double   PANORAMA_TOLERANCE = 0.01;
    /** The maximum difference of 2 tunings in semitones which is ignored. */
    private static final double   TUNING_TOLERANCE   = 0.01;
    /** The maximum transposition in semitones, assumed to be the same as on the Blackbox. */
    private static final double   MAXIMUM_PITCH      = 24;

    private final BooleanSupplier isProjectCancelled;
    private final File            projectFolder;
    private final String          samplePath;
    private final ZoneTools       zoneTools          = new ZoneTools ();
    private boolean               hasSilentSample    = false;


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param isProjectCancelled Returns true if the conversion was cancelled
     * @param projectFolder The folder of the project
     */
    BentoInstrumentWriter (final INotifier notifier, final BooleanSupplier isProjectCancelled, final File projectFolder)
    {
        super (notifier);
        this.isProjectCancelled = isProjectCancelled;
        this.projectFolder = projectFolder;
        // The path is relative to the root of the memory card
        this.samplePath = BentoFormat.PROJECTS_FOLDER + "\\" + projectFolder.getName () + "\\";
    }


    /** {@inheritDoc} */
    @Override
    public boolean isCancelled ()
    {
        return this.isProjectCancelled.getAsBoolean ();
    }


    /**
     * Write a multi-sample.
     *
     * @param document The XML document
     * @param trackElement The track to which to add the multi-sample
     * @param trackName The name of the track for logging
     * @param instrument The instrument
     * @throws IOException Could not write the samples
     */
    void writeMultisample (final Document document, final Element trackElement, final String trackName, final IInstrumentSource instrument) throws IOException
    {
        instrument.clipKeyRange ();
        final IMultisampleSource multisampleSource = instrument.getMultisampleSource ();
        final List<IGroup> groups = this.cleanGroups (multisampleSource);
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final IGroup group: groups)
            zones.addAll (group.getSampleZones ());
        if (zones.isEmpty ())
            return;

        // The settings are only available for the whole instrument
        final double gain = ZoneTools.getCommonValue (zones, ISampleZone::getGain);
        final double panorama = ZoneTools.getCommonValue (zones, ISampleZone::getPanning);
        final double tuning = ZoneTools.getCommonValue (zones, ISampleZone::getTuning);
        if (ZoneTools.hasOtherValue (zones, ISampleZone::getGain, gain, GAIN_TOLERANCE) || ZoneTools.hasOtherValue (zones, ISampleZone::getPanning, panorama, PANORAMA_TOLERANCE) || ZoneTools.hasOtherValue (zones, ISampleZone::getTuning, tuning, TUNING_TOLERANCE))
            this.notifier.logError ("IDS_BENTO_DIFFERENT_ZONE_SETTINGS", trackName);

        if (!this.hasSilentSample && (multisampleSource.getLowestKey () > 0 || multisampleSource.getHighestKey () < 127))
        {
            Files.write (new File (this.projectFolder, SILENT_SAMPLE + ".wav").toPath (), Functions.rawFileFor (SILENT_SAMPLE_FILE));
            this.hasSilentSample = true;
        }

        final double pitch = tuning + instrument.getTranspose () + instrument.getTuning () / 100.0;
        this.writeInstrument (document, trackElement, multisampleSource, groups, zones, gain + instrument.getGain (), panorama + instrument.getPanning (), pitch, true);
    }


    /**
     * Write a drum kit.
     *
     * @param document The XML document
     * @param trackElement The track to which to add the pads
     * @param trackName The name of the track for logging
     * @param instrument The instrument
     * @param pads The position of the pad for each note
     * @throws IOException Could not write the samples
     */
    void writeDrumKit (final Document document, final Element trackElement, final String trackName, final IInstrumentSource instrument, final Map<Integer, Integer> pads) throws IOException
    {
        final Map<Integer, List<ISampleZone>> padZones = new TreeMap<> ();
        for (final IGroup group: this.cleanGroups (instrument.getMultisampleSource ()))
            for (final ISampleZone zone: group.getSampleZones ())
                for (int note = Math.max (0, zone.getKeyLow ()); note <= Math.min (127, zone.getKeyHigh ()); note++)
                {
                    final Integer pad = pads.get (Integer.valueOf (note));
                    if (pad != null)
                        padZones.computeIfAbsent (pad, _ -> new ArrayList<> ()).add (zone);
                }

        final int numberOfLostLayers = padZones.values ().stream ().mapToInt (zones -> zones.size () - 1).sum ();
        if (numberOfLostLayers > 0)
            this.notifier.logError ("IDS_BENTO_PAD_LAYERS_NOT_CONVERTED", trackName, Integer.toString (numberOfLostLayers));

        for (final Map.Entry<Integer, List<ISampleZone>> entry: padZones.entrySet ())
        {
            // A pad can only play 1 sample, use the one of the highest velocity
            final ISampleZone zone = Collections.max (entry.getValue (), Comparator.comparingInt (ISampleZone::getVelocityHigh));

            final IGroup group = new DefaultGroup ();
            group.addSampleZone (zone);
            final List<IGroup> groups = Collections.singletonList (group);
            final IMultisampleSource padSource = new DefaultMultisampleSource (null, new String []
            {
                zone.getName ()
            }, zone.getName ());
            padSource.setGroups (groups);
            final Element paramsElement = this.writeInstrument (document, trackElement, padSource, groups, group.getSampleZones (), zone.getGain () + instrument.getGain (), zone.getPanning () + instrument.getPanning (), zone.getTuning (), false);
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_POSITION, entry.getKey ().intValue ());
            paramsElement.setAttribute (Music1010Tag.ATTR_MULTISAMPLE_MODE, "0");
            // Same as in the kits of the Bento: a pad does not overlap with itself
            paramsElement.setAttribute (Music1010Tag.ATTR_POLY_MODE, "0");
        }
    }


    private Element writeInstrument (final Document document, final Element trackElement, final IMultisampleSource multisampleSource, final List<IGroup> groups, final List<ISampleZone> zones, final double gain, final double panorama, final double pitch, final boolean addSilence) throws IOException
    {
        // Only the played part of the samples is stored
        this.zoneTools.createUniqueNames (zones, true);
        final Element paramsElement = this.addMultisample (document, trackElement, multisampleSource, groups, this.samplePath, addSilence ? this.samplePath : null, true);
        // The default settings contain a low-pass filter
        if (multisampleSource.getGlobalFilter ().isEmpty ())
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_FILTER_CUTOFF, 0);
        setThousandth (paramsElement, Music1010Tag.ATTR_GAIN, Math.clamp (gain, BentoFormat.MINIMUM_GAIN, BentoFormat.MAXIMUM_GAIN));
        setThousandth (paramsElement, Music1010Tag.ATTR_PANNING, Math.clamp (panorama, -1, 1));
        if (Math.abs (pitch) > MAXIMUM_PITCH)
            this.notifier.logError ("IDS_BENTO_PITCH_LIMITED", multisampleSource.getName (), Integer.toString ((int) MAXIMUM_PITCH));
        setThousandth (paramsElement, Music1010Tag.ATTR_PITCH, Math.clamp (pitch, -MAXIMUM_PITCH, MAXIMUM_PITCH));

        // Must be the last step since it changes the start and end of the zones
        this.writeSamples (this.projectFolder, multisampleSource, zones, this.getSampleFileEnding (), DEFAULT_AUDIO_FORMAT, true);
        return paramsElement;
    }


    private static void setThousandth (final Element element, final String attribute, final double value)
    {
        XMLUtils.setIntegerAttribute (element, attribute, (int) Math.round (value * 1000.0));
    }
}
