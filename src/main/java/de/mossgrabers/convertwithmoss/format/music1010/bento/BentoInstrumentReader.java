// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.bento;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;

import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Lfo;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010PolyMode;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Reads the sound of a multi-sample or one-shot track of a 1010music Bento patch or project. Used
 * for the conversion of multi-samples as well as projects.
 *
 * @author Jürgen Moßgraber
 */
public class BentoInstrumentReader
{
    /** A track with a multi-sample. */
    public static final String                                         TRACK_MULTI_SAMPLE    = "multisamtrack";
    /** A track with 16 pads which play a sample. */
    public static final String                                         TRACK_ONE_SHOT        = "samtrack";
    /** The settings of a pad or multi-sample. */
    public static final String                                         CELL_INSTRUMENT       = "saminst";
    /** A sample. */
    public static final String                                         CELL_SAMPLE           = "samasst";
    /** The MIDI note of the lower left pad. */
    public static final int                                            FIRST_PAD_NOTE        = 36;
    /** The number of pads. */
    public static final int                                            NUMBER_OF_PADS        = 16;
    /** The category of multi-samples which are created from a one-shot track. */
    private static final String                                        CATEGORY_DRUMS        = "Drums";

    private static final String                                        ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";

    private final INotifier                                            notifier;
    private final File                                                 rootFolder;
    private final File                                                 presetFolder;
    private final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory;


    /**
     * Constructor.
     *
     * @param notifier Where to report errors
     * @param rootFolder The folder to which the paths of the samples are relative, might be null
     * @param presetFolder The folder which contains the patch or project file
     * @param multisampleFactory Creates a multi-sample source from a name and its groups
     */
    public BentoInstrumentReader (final INotifier notifier, final File rootFolder, final File presetFolder, final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory)
    {
        this.notifier = notifier;
        this.rootFolder = rootFolder;
        this.presetFolder = presetFolder;
        this.multisampleFactory = multisampleFactory;
    }


    /**
     * Check if the sound of a track can be read.
     *
     * @param trackElement The track
     * @return True if it is a multi-sample or a one-shot track
     */
    public static boolean isSupported (final Element trackElement)
    {
        return isDrumKit (trackElement) || TRACK_MULTI_SAMPLE.equals (trackElement.getAttribute (Music1010Tag.ATTR_TYPE));
    }


    /**
     * Check if a track contains pads.
     *
     * @param trackElement The track
     * @return True if it is a one-shot track
     */
    public static boolean isDrumKit (final Element trackElement)
    {
        return TRACK_ONE_SHOT.equals (trackElement.getAttribute (Music1010Tag.ATTR_TYPE));
    }


    /**
     * Convert the position of a pad to the index of its MIDI note or the other way round. The
     * positions start at the upper left pad but the notes at the lower left pad.
     *
     * @param pad The position of the pad or the index of the note, both in the range of [0..15]
     * @return The index of the note or the position of the pad
     */
    public static int swapPadRows (final int pad)
    {
        return pad ^ NUMBER_OF_PADS / 2;
    }


    /**
     * Find a sample. The paths are relative to the root of the memory card.
     *
     * @param path The path of the sample
     * @param rootFolder The root folder of the memory card, might be null
     * @param presetFolder The folder which contains the patch or project file. It is searched as
     *            well, since the file might have been copied without the other folders
     * @return The file or null if it does not exist
     */
    public static File findSample (final String path, final File rootFolder, final File presetFolder)
    {
        String relativePath = path.replace ('\\', '/');
        while (relativePath.startsWith ("/"))
            relativePath = relativePath.substring (1);

        if (rootFolder != null)
        {
            final File file = new File (rootFolder, relativePath);
            if (file.isFile ())
                return file;
        }

        final File file = new File (presetFolder, relativePath.substring (relativePath.lastIndexOf ('/') + 1));
        return file.isFile () ? file : null;
    }


    /**
     * Read the sound of a track. The gain and panorama of the result are the ones of the
     * instrument. The mixer settings of the track are not included.
     *
     * @param trackElement The track
     * @param defaultName The name to use if the track has none
     * @return The instrument, empty if the track contains no samples
     */
    public Optional<IInstrumentSource> read (final Element trackElement, final String defaultName)
    {
        final Element trackParamsElement = XMLUtils.getChildElementByName (trackElement, Music1010Tag.PARAMS);
        if (trackParamsElement == null)
            return Optional.empty ();

        String name = trackParamsElement.getAttribute (Music1010Tag.ATTR_CELLNAME);
        if (name == null || name.isBlank () || "Track 1".equals (name))
            name = defaultName;
        // 0 is Off, 1-16
        final int midiChannel = XMLUtils.getIntegerAttribute (trackParamsElement, Music1010Tag.ATTR_MIDI_INPUT_CHANNEL, 1) - 1;
        final Optional<IInstrumentSource> instrumentSource = isDrumKit (trackElement) ? this.readDrumKit (trackElement, name, midiChannel) : this.readMultisample (trackElement, name, midiChannel);
        if (instrumentSource.isPresent ())
            instrumentSource.get ().setName (name);
        return instrumentSource;
    }


    /**
     * Read a multi-sample track. It has one instrument cell and one cell for each sample.
     *
     * @param trackElement The track
     * @param name The name of the multi-sample
     * @param midiChannel The MIDI channel
     * @return The instrument, empty if the track contains no samples
     */
    private Optional<IInstrumentSource> readMultisample (final Element trackElement, final String name, final int midiChannel)
    {
        Element instElement = null;
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
            if (CELL_INSTRUMENT.equals (cellElement.getAttribute (Music1010Tag.ATTR_TYPE)))
                instElement = cellElement;
        final Element instParamsElement = instElement == null ? null : XMLUtils.getChildElementByName (instElement, Music1010Tag.PARAMS);
        if (instParamsElement == null)
            return Optional.empty ();

        final IGroup group = new DefaultGroup ("Group");
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
            if (CELL_SAMPLE.equals (cellElement.getAttribute (Music1010Tag.ATTR_TYPE)))
                this.readZone (group, cellElement, instParamsElement);
        if (group.getSampleZones ().isEmpty ())
            return Optional.empty ();

        final double tuning = getThousandth (instParamsElement, Music1010Tag.ATTR_PITCH);
        if (tuning != 0)
            for (final ISampleZone zone: group.getSampleZones ())
                zone.setTuning (zone.getTuning () + tuning);

        final IMultisampleSource multisampleSource = this.multisampleFactory.apply (new File (name).getName (), Collections.singletonList (group));
        Music1010PolyMode.readPolyphony (instParamsElement, multisampleSource);
        final Optional<IFilter> filter = readFilter (instParamsElement);
        if (filter.isPresent () && multisampleSource.getGlobalFilter ().isEmpty ())
            multisampleSource.setGlobalFilter (filter.get ());
        readVelocityModulators (instParamsElement, instElement, group);
        Music1010Lfo.readLfoModulators (instParamsElement, instElement, group, false);

        final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, midiChannel);
        // The level is stored in dB * 1000 and the panorama in the range of -1000 to 1000
        instrumentSource.setGain (getThousandth (instParamsElement, Music1010Tag.ATTR_GAIN));
        instrumentSource.setPanning (Math.clamp (getThousandth (instParamsElement, Music1010Tag.ATTR_PANNING), -1.0, 1.0));
        instrumentSource.setMute (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_PAD_MUTE, 0) > 0);
        return Optional.of (instrumentSource);
    }


    /**
     * Read a one-shot track. It has one instrument cell for each pad, which is followed by the cell
     * with its sample.
     *
     * @param trackElement The track
     * @param name The name of the kit
     * @param midiChannel The MIDI channel
     * @return The instrument, empty if the track contains no samples
     */
    private Optional<IInstrumentSource> readDrumKit (final Element trackElement, final String name, final int midiChannel)
    {
        final IGroup kitGroup = new DefaultGroup ("Kit");
        Element instElement = null;
        for (final Element cellElement: XMLUtils.getChildElementsByName (trackElement, Music1010Tag.CELL))
            switch (cellElement.getAttribute (Music1010Tag.ATTR_TYPE))
            {
                case CELL_INSTRUMENT:
                    instElement = cellElement;
                    break;

                case CELL_SAMPLE:
                    if (instElement != null)
                        this.readPad (kitGroup, instElement, cellElement);
                    instElement = null;
                    break;

                default:
                    break;
            }
        if (kitGroup.getSampleZones ().isEmpty ())
            return Optional.empty ();

        final IMultisampleSource multisampleSource = this.multisampleFactory.apply (new File (name).getName (), Collections.singletonList (kitGroup));
        multisampleSource.getMetadata ().setCategory (CATEGORY_DRUMS);
        return Optional.of (new DefaultInstrumentSource (multisampleSource, midiChannel));
    }


    private void readPad (final IGroup kitGroup, final Element instElement, final Element sampleElement)
    {
        final Element instParamsElement = XMLUtils.getChildElementByName (instElement, Music1010Tag.PARAMS);
        final int pad = instParamsElement == null ? -1 : XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_POSITION, 0);
        if (pad < 0 || pad >= NUMBER_OF_PADS)
            return;

        // All settings are independent for each pad
        final IGroup padGroup = new DefaultGroup ();
        this.readZone (padGroup, sampleElement, instParamsElement);
        if (padGroup.getSampleZones ().isEmpty ())
            return;

        // The key and velocity ranges of the sample are not used by a pad. The note only selects
        // the pad, the sample is always played with its own pitch
        final ISampleZone zone = padGroup.getSampleZones ().get (0);
        final int note = FIRST_PAD_NOTE + swapPadRows (pad);
        zone.setKeyLow (note);
        zone.setKeyHigh (note);
        zone.setKeyRoot (note);
        zone.setKeyTracking (0);
        zone.setGain (zone.getGain () + getThousandth (instParamsElement, Music1010Tag.ATTR_GAIN));
        zone.setPanning (Math.clamp (getThousandth (instParamsElement, Music1010Tag.ATTR_PANNING), -1.0, 1.0));
        zone.setTuning (zone.getTuning () + getThousandth (instParamsElement, Music1010Tag.ATTR_PITCH));

        final Optional<IFilter> filter = readFilter (instParamsElement);
        if (filter.isPresent ())
            zone.setFilter (filter.get ());
        readVelocityModulators (instParamsElement, instElement, padGroup);
        Music1010Lfo.readLfoModulators (instParamsElement, instElement, padGroup, false);
        kitGroup.addSampleZone (zone);
    }


    /**
     * Read a sample and all settings of the instrument which apply to each of its samples.
     *
     * @param group Where to add the zone
     * @param sampleElement The cell with the sample
     * @param instParamsElement The parameters of the instrument
     */
    private void readZone (final IGroup group, final Element sampleElement, final Element instParamsElement)
    {
        final Element paramsElement = XMLUtils.getChildElementByName (sampleElement, Music1010Tag.PARAMS);
        if (paramsElement == null)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, "Missing Params tag");
            return;
        }
        final String path = paramsElement.getAttribute (Music1010Tag.ATTR_FILENAME);
        // The silent sample is only a workaround which is added by the converter
        if (path == null || path.isBlank () || path.endsWith (BentoCreator.SILENT_SAMPLE + ".wav"))
            return;
        final File sampleFile = findSample (path, this.rootFolder, this.presetFolder);
        if (sampleFile == null)
        {
            this.notifier.logError ("IDS_BENTO_SAMPLE_NOT_FOUND", path);
            return;
        }

        final ISampleZone zone;
        try
        {
            if (!AudioFileUtils.checkSampleFile (sampleFile, this.notifier))
                return;
            zone = new DefaultSampleZone (FileUtils.getNameWithoutType (sampleFile), new WavFileSampleData (sampleFile));
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, ex);
            return;
        }

        // No gain - could be set from instrument chunk
        // No zone logic
        // No Key Tracking

        zone.setKeyRoot (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_ROOT_NOTE, -1));
        zone.setKeyLow (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_NOTE, -1));
        zone.setKeyHigh (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_NOTE, -1));

        final int velLow = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_VEL, -1);
        final int velHigh = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_VEL, -1);
        if (velLow > 0)
            zone.setVelocityLow (velLow);
        if (velHigh > 0)
            zone.setVelocityHigh (velHigh);

        // -----------------------------------------------------------
        // Play-range & Loops

        final int start = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_START, 0);
        zone.setStart (start);
        // The attribute is the play-back length, not an absolute end position
        final int length = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_LENGTH, -1);
        if (length > 0)
            zone.setStop (start + length);
        readLoop (zone, paramsElement, instParamsElement, length > 0);

        zone.setReversed (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_REVERSE, 0) > 0);
        // 'Trigger' (0) plays the full sample and ignores a note-off.
        if (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, 1) == 0)
            zone.setOneShot (true);
        // 0 means no choke group
        final int exclusiveGroup = XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_CHOKE_GROUP, 0);
        if (exclusiveGroup > 0)
            zone.setExclusiveGroup (exclusiveGroup);

        // -----------------------------------------------------------
        // Volume envelope

        final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        amplitudeEnvelope.setAttackTime (MathUtils.denormalizeTime (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_AMPEG_ATTACK, 0), 9.0));
        amplitudeEnvelope.setDecayTime (MathUtils.denormalizeTime (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_AMPEG_DECAY, 0), 38.0));
        amplitudeEnvelope.setSustainLevel (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_AMPEG_SUSTAIN, 1) / 1000.0);
        amplitudeEnvelope.setReleaseTime (MathUtils.denormalizeTime (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_AMPEG_RELEASE, 0), 38.0));

        group.addSampleZone (zone);
    }


    /**
     * Read the loop. The mode and cross-fade are settings of the instrument but the positions are
     * stored for each sample.
     *
     * @param zone The zone to which to add the loop
     * @param paramsElement The parameters of the sample
     * @param instParamsElement The parameters of the instrument
     * @param hasLength True if the play-back length is set
     */
    private static void readLoop (final ISampleZone zone, final Element paramsElement, final Element instParamsElement, final boolean hasLength)
    {
        final int loopMode = XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_LOOP_MODE, 0);
        final int loopStart = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_START, -1);
        final int loopEnd = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_END, -1);
        if (loopMode <= 0 || loopStart < 0 || loopEnd <= 0)
            return;

        final ISampleLoop loop = new DefaultSampleLoop ();
        loop.setType (loopMode == 2 ? LoopType.ALTERNATING : LoopType.FORWARDS);
        loop.setCrossfade (XMLUtils.getIntegerAttribute (instParamsElement, Music1010Tag.ATTR_LOOP_FADE_AMOUNT, 0) / 1000.0);
        loop.setStart (loopStart);
        loop.setEnd (loopEnd);
        zone.addLoop (loop);

        // Some patches contain a play-back length which ends before the loop end (e.g. the length
        // of the sample before it was re-sampled to 48kHz), extend it to include the full loop
        if (hasLength && loopEnd > zone.getStop ())
            zone.setStop (loopEnd);
    }


    private static void readVelocityModulators (final Element instParamsElement, final Element instElement, final IGroup group)
    {
        Double gainMod = null;
        if (instParamsElement.hasAttribute (Music1010Tag.ATTR_VELOCITY_AMOUNT))
            gainMod = Double.valueOf (Math.clamp (getThousandth (instParamsElement, Music1010Tag.ATTR_VELOCITY_AMOUNT), -1.0, 1.0));

        // Files of older versions of the converter contain the influence of the velocity on the
        // level as a modulation
        Double cutoffMod = null;
        for (final Element modElement: XMLUtils.getChildElementsByName (instElement, Music1010Tag.MOD_SOURCE))
        {
            final String source = modElement.getAttribute (Music1010Tag.ATTR_MOD_SOURCE);
            if ("velocity".equals (source))
            {
                final int amount = XMLUtils.getIntegerAttribute (modElement, Music1010Tag.ATTR_MOD_AMOUNT, 0);
                if (amount != 0)
                {
                    final double normalizedAmount = MathUtils.normalize (amount, -1000, 1000);
                    final String destination = modElement.getAttribute (Music1010Tag.ATTR_MOD_DESTINATION);
                    if ("gaindb".equals (destination))
                        gainMod = Double.valueOf (normalizedAmount);
                    else if ("dualfilcutoff".equals (destination))
                        cutoffMod = Double.valueOf (normalizedAmount);
                }
            }
        }

        if (gainMod == null && cutoffMod == null)
            return;

        for (final ISampleZone zone: group.getSampleZones ())
        {
            if (gainMod != null)
                zone.getAmplitudeVelocityModulator ().setDepth (gainMod.doubleValue ());
            if (cutoffMod != null)
            {
                final Optional<IFilter> optFilter = zone.getFilter ();
                if (optFilter.isPresent ())
                    optFilter.get ().getCutoffVelocityModulator ().setDepth (cutoffMod.doubleValue ());
            }
        }
    }


    /**
     * Read the filter of an instrument.
     *
     * @param paramsElement The parameters of the instrument
     * @return The filter, empty if it is off
     */
    private static Optional<IFilter> readFilter (final Element paramsElement)
    {
        final int frequency = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_FILTER_CUTOFF, 0);
        if (frequency == 0)
            return Optional.empty ();

        final FilterType type = frequency < 0 ? FilterType.LOW_PASS : FilterType.HIGH_PASS;
        final double normalizedFrequency = Math.clamp ((frequency < 0 ? frequency + 1000 : frequency) / 1000.0, 0.0, 1.0);
        final double cutoff = MathUtils.denormalizeFrequency (normalizedFrequency, IFilter.MAX_FREQUENCY);

        // Note: Resonance is in the range [0..1] but it is not documented what value 1
        // represents. Therefore, we assume 40dB maximum and a linear range (could also
        // be logarithmic).
        final int resonance = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_FILTER_RESONANCE, 0);
        return Optional.of (new DefaultFilter (type, 4, cutoff, Math.clamp (resonance / 1000.0, 0, 1.0)));
    }


    private static double getThousandth (final Element element, final String attribute)
    {
        return XMLUtils.getIntegerAttribute (element, attribute, 0) / 1000.0;
    }
}
