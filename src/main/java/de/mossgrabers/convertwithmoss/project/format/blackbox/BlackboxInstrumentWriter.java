// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.blackbox;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.music1010.blackbox.Music1010Creator;
import de.mossgrabers.convertwithmoss.project.core.ZoneTools;
import de.mossgrabers.convertwithmoss.project.format.bento.BentoFormat;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Writes the multi-samples and drum kits of the tracks to the pads of a blackbox preset. The
 * samples of a drum kit are stored in the folder of the preset, the ones of each multi-sample in a
 * sub-folder.
 *
 * @author Jürgen Moßgraber
 */
class BlackboxInstrumentWriter extends Music1010Creator
{
    /** The maximum difference of 2 levels in dB which is ignored. */
    private static final double   GAIN_TOLERANCE     = 0.1;
    private static final double   PANORAMA_TOLERANCE = 0.01;
    /** The maximum difference of 2 tunings in semitones which is ignored. */
    private static final double   TUNING_TOLERANCE   = 0.01;
    /** The maximum transposition in semitones. */
    private static final double   MAXIMUM_PITCH      = 24;

    private final BooleanSupplier isProjectCancelled;
    private final Document        document;
    private final Element         assetsElement;
    private final File            presetFolder;
    private final String          presetPath;
    private final ZoneTools       kitZoneTools       = new ZoneTools ();
    private int                   numberOfAssets     = 0;
    private boolean               hasSilentSample    = false;


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param isProjectCancelled Returns true if the conversion was cancelled
     * @param document The XML document
     * @param assetsElement Where to add the samples of the multi-samples
     * @param presetFolder The folder of the preset
     * @param presetPath The path of the folder relative to the root of the memory card
     */
    BlackboxInstrumentWriter (final INotifier notifier, final BooleanSupplier isProjectCancelled, final Document document, final Element assetsElement, final File presetFolder, final String presetPath)
    {
        super (notifier);
        this.isProjectCancelled = isProjectCancelled;
        this.document = document;
        this.assetsElement = assetsElement;
        this.presetFolder = presetFolder;
        this.presetPath = presetPath;
    }


    /** {@inheritDoc} */
    @Override
    public boolean isCancelled ()
    {
        return this.isProjectCancelled.getAsBoolean ();
    }


    /**
     * Get the number of samples of all multi-samples.
     *
     * @return The number
     */
    int getNumberOfAssets ()
    {
        return this.numberOfAssets;
    }


    /**
     * Get the groups of an instrument without overlapping zones.
     *
     * @param multisampleSource The instrument
     * @return The groups
     * @throws IOException Could not combine split-stereo files
     */
    List<IGroup> getGroups (final IMultisampleSource multisampleSource) throws IOException
    {
        return this.cleanGroups (multisampleSource);
    }


    /**
     * Write a multi-sample.
     *
     * @param padElement The cell of the pad
     * @param pad The index of the pad
     * @param trackName The name of the track
     * @param instrument The instrument
     * @param trackGain The level of the track in dB
     * @param trackPanorama The panorama of the track in the range of [-1..1]
     * @return True if the multi-sample contains samples
     * @throws IOException Could not write the samples
     */
    boolean writeMultisample (final Element padElement, final int pad, final String trackName, final IInstrumentSource instrument, final double trackGain, final double trackPanorama) throws IOException
    {
        instrument.clipKeyRange ();
        final IMultisampleSource multisampleSource = instrument.getMultisampleSource ();
        final List<IGroup> groups = this.cleanGroups (multisampleSource);
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final IGroup group: groups)
            zones.addAll (group.getSampleZones ());
        if (zones.isEmpty ())
            return false;

        // The settings are only available for the whole pad
        final double gain = ZoneTools.getCommonValue (zones, ISampleZone::getGain);
        final double panorama = ZoneTools.getCommonValue (zones, ISampleZone::getPanning);
        final double tuning = ZoneTools.getCommonValue (zones, ISampleZone::getTuning);
        if (ZoneTools.hasOtherValue (zones, ISampleZone::getGain, gain, GAIN_TOLERANCE) || ZoneTools.hasOtherValue (zones, ISampleZone::getPanning, panorama, PANORAMA_TOLERANCE) || ZoneTools.hasOtherValue (zones, ISampleZone::getTuning, tuning, TUNING_TOLERANCE))
            this.notifier.logError ("IDS_BENTO_DIFFERENT_ZONE_SETTINGS", trackName);

        if (!this.hasSilentSample && (multisampleSource.getLowestKey () > 0 || multisampleSource.getHighestKey () < 127))
        {
            Files.write (new File (this.presetFolder, SILENT_SAMPLE + ".wav").toPath (), Functions.rawFileFor (SILENT_SAMPLE_FILE));
            this.hasSilentSample = true;
        }

        // The name of the folder is the name of the pad
        final File sampleFolder = new File (this.presetFolder, UniqueName.create (FileUtils.createSafeFilename (trackName), name -> new File (this.presetFolder, name).exists ()));
        if (!sampleFolder.mkdir ())
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED", sampleFolder.getAbsolutePath ()));
        final String samplePath = this.presetPath + "\\" + sampleFolder.getName ();
        padElement.setAttribute (Music1010Tag.ATTR_FILENAME, samplePath);

        final Element paramsElement = XMLUtils.getChildElementByName (padElement, Music1010Tag.PARAMS);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_MULTISAMPLE_MODE, 1);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, BlackboxFormat.TRIGGER_TYPE_GATE);
        setSampleLength (paramsElement, zones.getFirst ());
        final double pitch = tuning + instrument.getTranspose () + instrument.getTuning () / 100.0;
        this.writeSettings (padElement, multisampleSource, groups, gain + instrument.getGain () + trackGain, panorama + instrument.getPanning () + trackPanorama, pitch);

        // Only the played part of the samples is stored
        new ZoneTools ().createUniqueNames (zones, true);
        final int firstAsset = this.numberOfAssets;
        this.numberOfAssets = createSamples (this.document, this.assetsElement, multisampleSource, groups, samplePath, this.presetPath, firstAsset, pad, true);
        if (this.numberOfAssets - firstAsset > BlackboxFormat.MAXIMUM_PAD_SAMPLES)
            this.notifier.logError ("IDS_BLACKBOX_TOO_MANY_PAD_SAMPLES", trackName, Integer.toString (this.numberOfAssets - firstAsset), Integer.toString (BlackboxFormat.MAXIMUM_PAD_SAMPLES));

        // Must be the last step since it changes the start and end of the zones
        this.writeSamples (sampleFolder, multisampleSource, zones, this.getSampleFileEnding (), DEFAULT_AUDIO_FORMAT, true);
        return true;
    }


    /**
     * Write a pad of a drum kit.
     *
     * @param padElement The cell of the pad
     * @param zones The zones which are played by the pad
     * @param instrument The drum kit
     * @param trackGain The level of the track in dB
     * @param trackPanorama The panorama of the track in the range of [-1..1]
     * @throws IOException Could not write the sample
     */
    void writeDrumPad (final Element padElement, final List<ISampleZone> zones, final IInstrumentSource instrument, final double trackGain, final double trackPanorama) throws IOException
    {
        final IMultisampleSource padSource = ZoneTools.createPadSource (zones);
        final List<IGroup> groups = padSource.getGroups ();
        final List<ISampleZone> padZones = groups.getFirst ().getSampleZones ();
        final ISampleZone zone = padZones.getFirst ();
        this.kitZoneTools.createUniqueNames (padZones, true);
        padElement.setAttribute (Music1010Tag.ATTR_FILENAME, this.presetPath + "\\" + zone.getName () + ".wav");

        this.writeSettings (padElement, padSource, groups, zone.getGain () + instrument.getGain () + trackGain, zone.getPanning () + instrument.getPanning () + trackPanorama, zone.getTuning ());
        final Element paramsElement = XMLUtils.getChildElementByName (padElement, Music1010Tag.PARAMS);
        if (!zone.isOneShot ())
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, BlackboxFormat.TRIGGER_TYPE_GATE);
        // A pad does not overlap with itself
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_POLY_MODE, 0);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_REVERSE, zone.isReversed () ? 1 : 0);
        final int length = setSampleLength (paramsElement, zone);
        if (!zone.getLoops ().isEmpty ())
        {
            final ISampleLoop loop = zone.getLoops ().getFirst ();
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_MODE, loop.getType () == LoopType.ALTERNATING ? 2 : 1);
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_START, Math.max (0, loop.getStart () - zone.getStart ()));
            XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_END, Math.clamp ((long) loop.getEnd () - zone.getStart (), 0, length));
            setThousandth (paramsElement, Music1010Tag.ATTR_LOOP_FADE_AMOUNT, loop.getCrossfade ());
        }

        // Must be the last step since it changes the start and end of the zone
        this.writeSamples (this.presetFolder, padSource, padZones, this.getSampleFileEnding (), DEFAULT_AUDIO_FORMAT, true);
    }


    /**
     * Set the length of the played part of a sample.
     *
     * @param paramsElement The parameters of the pad
     * @param zone The zone with the sample
     * @return The length in frames
     * @throws IOException Could not read the sample
     */
    private static int setSampleLength (final Element paramsElement, final ISampleZone zone) throws IOException
    {
        final int start = Math.max (0, zone.getStart ());
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        final int numberOfFrames = sampleData.isEmpty () ? zone.getStop () : sampleData.get ().getAudioMetadata ().getNumberOfSamples ();
        final int stop = zone.getStop () > start ? Math.min (zone.getStop (), numberOfFrames) : numberOfFrames;
        final int length = Math.max (0, stop - start);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_LENGTH, length);
        XMLUtils.setIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_END, length);
        return length;
    }


    private void writeSettings (final Element padElement, final IMultisampleSource multisampleSource, final List<IGroup> groups, final double gain, final double panorama, final double pitch)
    {
        createSettings (this.document, padElement, multisampleSource, groups);
        final Element paramsElement = XMLUtils.getChildElementByName (padElement, Music1010Tag.PARAMS);
        setMixer (paramsElement, gain - getVelocityOffset (multisampleSource), panorama);
        if (Math.abs (pitch) > MAXIMUM_PITCH)
            this.notifier.logError ("IDS_BENTO_PITCH_LIMITED", multisampleSource.getName (), Integer.toString ((int) MAXIMUM_PITCH));
        setThousandth (paramsElement, Music1010Tag.ATTR_PITCH, Math.clamp (pitch, -MAXIMUM_PITCH, MAXIMUM_PITCH));
    }


    /**
     * Set the level and panorama of a pad.
     *
     * @param paramsElement The parameters of the pad
     * @param gain The level in dB
     * @param panorama The panorama in the range of [-1..1]
     */
    static void setMixer (final Element paramsElement, final double gain, final double panorama)
    {
        setThousandth (paramsElement, Music1010Tag.ATTR_GAIN, Math.clamp (gain, BentoFormat.MINIMUM_GAIN, BentoFormat.MAXIMUM_GAIN));
        setThousandth (paramsElement, Music1010Tag.ATTR_PANNING, Math.clamp (panorama, -1, 1));
    }


    private static void setThousandth (final Element element, final String attribute, final double value)
    {
        XMLUtils.setIntegerAttribute (element, attribute, (int) Math.round (value * 1000.0));
    }
}
