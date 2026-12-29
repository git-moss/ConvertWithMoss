// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.music1010.blackbox;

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
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Envelope;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Lfo;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010PolyMode;
import de.mossgrabers.convertwithmoss.format.music1010.Music1010Tag;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;


/**
 * Reads the sounds of the pads of a 1010music blackbox preset. Used for the conversion of
 * multi-samples as well as for projects.
 *
 * @author Jürgen Moßgraber
 */
public class BlackboxInstrumentReader
{
    private static final String                                         ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";

    private final INotifier                                            notifier;
    private final File                                                 presetFolder;
    private final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory;


    /**
     * Constructor.
     *
     * @param notifier Where to report errors
     * @param presetFolder The folder which contains the preset file
     * @param multisampleFactory Creates a multi-sample source from a name and its groups
     */
    public BlackboxInstrumentReader (final INotifier notifier, final File presetFolder, final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory)
    {
        this.notifier = notifier;
        this.presetFolder = presetFolder;
        this.multisampleFactory = multisampleFactory;
    }


    /**
     * Read single samples as a kit. The pads are mapped to the notes from 36 upwards.
     *
     * @param sampleElements The cells of the pads
     * @param name The name of the kit
     * @return The instrument, contains no zones if there are no samples
     */
    public IInstrumentSource readKit (final List<Element> sampleElements, final String name)
    {
        final IGroup group = new DefaultGroup ("Group");
        final IMultisampleSource multisampleSource = this.multisampleFactory.apply (name, Collections.singletonList (group));

        for (final Element sampleElement: sampleElements)
        {
            final Optional<ISampleZone> optZone = this.createSampleZone (multisampleSource, sampleElement);
            if (optZone.isPresent ())
                group.addSampleZone (optZone.get ());
        }

        return new DefaultInstrumentSource (multisampleSource, -1);
    }


    private Optional<ISampleZone> createSampleZone (final IMultisampleSource multisampleSource, final Element sampleElement)
    {
        final int sampleIndex = XMLUtils.getIntegerAttribute (sampleElement, Music1010Tag.ATTR_ROW, 0) * 4 + XMLUtils.getIntegerAttribute (sampleElement, Music1010Tag.ATTR_COLUMN, 0);

        final Element paramsElement = XMLUtils.getChildElementByName (sampleElement, Music1010Tag.PARAMS);
        if (paramsElement == null)
            return Optional.empty ();

        // Windows accepts the slash as well
        final String filename = sampleElement.getAttribute (Music1010Tag.ATTR_FILENAME).replace ('\\', '/');
        if (filename.isBlank ())
            return Optional.empty ();

        File sampleFile = new File (this.presetFolder, filename);
        // If the file does not exist, try to find it outside of the Presets folder
        if (!sampleFile.exists ())
            sampleFile = new File (this.presetFolder, "../../" + filename);

        final String zoneName = FileUtils.getNameWithoutType (sampleFile);
        final ISampleData sampleData;
        try
        {
            if (!AudioFileUtils.checkSampleFile (sampleFile, this.notifier))
                return Optional.empty ();
            sampleData = new WavFileSampleData (sampleFile);
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, ex);
            return Optional.empty ();
        }

        final ISampleZone sampleZone = new DefaultSampleZone (zoneName, sampleData);

        // No trigger
        // The trigger type 'Trigger' (0) plays the full sample and ignores a note-off
        final boolean isOneShot = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, 1) == 0;
        sampleZone.setOneShot (isOneShot);

        // The choke group of the pad, 0 means no choke group
        sampleZone.setExclusiveGroup (Math.max (0, XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_CHOKE_GROUP, 0)));

        final int start = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_START, 0);
        sampleZone.setStart (start);
        sampleZone.setStop (start + XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_LENGTH, 0));
        sampleZone.setReversed (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_REVERSE, 0) == 1);

        // High velocities raise the level
        final double velocityDepth = readVolumeVelocityDepth (sampleElement);
        sampleZone.setGain (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_GAIN, 0) / 1000.0 + BlackboxVelocity.getLevelOffset (velocityDepth));

        sampleZone.setTuning (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_PITCH, 0) / 1000.0);
        sampleZone.setPanning (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_PANNING, 0) / 1000.0);

        // No zone logic

        sampleZone.setKeyTracking (0);
        final int rootNote = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_ROOT_NOTE, -1);
        if (rootNote > 0)
            sampleZone.setKeyRoot (rootNote);
        sampleZone.setKeyLow (36 + sampleIndex);
        sampleZone.setKeyHigh (36 + sampleIndex);
        sampleZone.setVelocityLow (1);
        sampleZone.setVelocityHigh (127);

        // -----------------------------------------------------------
        // Loops

        if (!isOneShot)
        {
            final int loopMode = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_MODE, -1);
            if (loopMode > 0)
            {
                final ISampleLoop loop = new DefaultSampleLoop ();
                loop.setType (loopMode == 2 ? LoopType.ALTERNATING : LoopType.FORWARDS);
                loop.setStart (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_START, 0));
                loop.setEnd (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_END, 0));
                loop.setCrossfade (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LOOP_FADE_AMOUNT, 0) / 1000.0);
                sampleZone.addLoop (loop);
            }
        }

        // -----------------------------------------------------------
        // Volume envelope

        Music1010Envelope.read (paramsElement, sampleZone.getAmplitudeEnvelopeModulator ().getSource ());

        parseEffects (paramsElement, multisampleSource);
        sampleZone.getAmplitudeVelocityModulator ().setDepth (velocityDepth);

        return Optional.of (sampleZone);
    }


    /**
     * Read the multi-sample of a pad.
     *
     * @param sampleElement The cell of the pad
     * @param allAssetElements The cells with the samples of all pads
     * @return The instrument, empty if the pad has no samples
     */
    public Optional<IInstrumentSource> readMultisample (final Element sampleElement, final List<Element> allAssetElements)
    {
        final String pathPrefix = sampleElement.getAttribute (Music1010Tag.ATTR_FILENAME).replace ('\\', '/');
        if (pathPrefix.isBlank ())
            return Optional.empty ();

        final String name = new File (pathPrefix).getName ();
        final IGroup group = new DefaultGroup ("Group");
        final IMultisampleSource multisampleSource = this.multisampleFactory.apply (name, Collections.singletonList (group));

        final Element paramsElement = XMLUtils.getChildElementByName (sampleElement, Music1010Tag.PARAMS);
        int midiChannel = -1;
        boolean isMuted = false;
        double gain = 0;
        double panning = 0;
        if (paramsElement != null)
        {

            // MIDI-channel 1 (value == 1) acts as the OMNI mode. value == 0 is Off and will also be
            // set to MIDI channel 1.
            midiChannel = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_MIDI_MODE, 1) - 1;
            if (midiChannel == 0)
                midiChannel = -1;
            else if (midiChannel == -1)
                midiChannel = 0;

            isMuted = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_MUTE, 0) > 0;
            // High velocities raise the level
            gain = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_GAIN, 0) / 1000.0 + BlackboxVelocity.getLevelOffset (readVolumeVelocityDepth (sampleElement));
            panning = Math.clamp (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_PANNING, 0) / 1000.0, -1.0, 1.0);

            final File previousFolder = null;
            for (final Element assetElement: allAssetElements)
            {
                // The samples of all multi-samples are stored in one list
                if (!isAssetOf (assetElement, sampleElement))
                    continue;
                final String filename = assetElement.getAttribute (Music1010Tag.ATTR_FILENAME).replace ('\\', '/');
                if (!filename.isBlank ())
                    this.parseSampleData (group, assetElement, previousFolder, filename, paramsElement);
            }

            // The trigger type is only available for the full instrument. 'Trigger' (0) plays the
            // full sample and ignores a note-off.
            if (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_SAMPLE_TRIGGER_TYPE, 1) == 0)
                for (final ISampleZone zone: group.getSampleZones ())
                    zone.setOneShot (true);

            // The choke group is only available for the full instrument, 0 means no choke group
            final int exclusiveGroup = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_CHOKE_GROUP, 0);
            if (exclusiveGroup > 0)
                for (final ISampleZone zone: group.getSampleZones ())
                    zone.setExclusiveGroup (exclusiveGroup);

            Music1010PolyMode.readPolyphony (paramsElement, multisampleSource);
            parseEffects (paramsElement, multisampleSource);
        }

        readVelocityModulators (sampleElement, group);
        if (paramsElement != null)
            Music1010Lfo.readLfoModulators (paramsElement, sampleElement, group, true);

        final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, midiChannel);
        instrumentSource.setMute (isMuted);
        instrumentSource.setGain (gain);
        instrumentSource.setPanning (panning);
        return Optional.of (instrumentSource);
    }


    /**
     * Check if a sample belongs to a pad.
     *
     * @param assetElement The cell of the sample
     * @param sampleElement The cell of the pad
     * @return True if it is a sample of the pad, also if the sample contains no position
     */
    private static boolean isAssetOf (final Element assetElement, final Element sampleElement)
    {
        final Element paramsElement = XMLUtils.getChildElementByName (assetElement, Music1010Tag.PARAMS);
        if (paramsElement == null)
            return true;
        final int row = XMLUtils.getIntegerAttribute (sampleElement, Music1010Tag.ATTR_ROW, 0);
        final int column = XMLUtils.getIntegerAttribute (sampleElement, Music1010Tag.ATTR_COLUMN, 0);
        return XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_ASSET_SOURCE_ROW, row) == row && XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_ASSET_SOURCE_COLUMN, column) == column;
    }


    /**
     * Read the influence of the velocity on the level.
     *
     * @param sampleElement The sample element
     * @return The depth, 0 if there is no modulation
     */
    private static double readVolumeVelocityDepth (final Element sampleElement)
    {
        for (final Element modElement: XMLUtils.getChildElementsByName (sampleElement, Music1010Tag.MOD_SOURCE))
            if ("velocity".equals (modElement.getAttribute (Music1010Tag.ATTR_MOD_SOURCE)) && "gaindb".equals (modElement.getAttribute (Music1010Tag.ATTR_MOD_DESTINATION)))
                return BlackboxVelocity.amountToDepth (XMLUtils.getIntegerAttribute (modElement, Music1010Tag.ATTR_MOD_AMOUNT, 0));
        return 0;
    }


    private static void readVelocityModulators (final Element sampleElement, final IGroup group)
    {
        final double velocityDepth = readVolumeVelocityDepth (sampleElement);
        for (final ISampleZone zone: group.getSampleZones ())
            zone.getAmplitudeVelocityModulator ().setDepth (velocityDepth);

        Double cutoffMod = null;
        for (final Element modElement: XMLUtils.getChildElementsByName (sampleElement, Music1010Tag.MOD_SOURCE))
        {
            final String source = modElement.getAttribute (Music1010Tag.ATTR_MOD_SOURCE);
            if ("velocity".equals (source))
            {
                final int amount = XMLUtils.getIntegerAttribute (modElement, Music1010Tag.ATTR_MOD_AMOUNT, 0);
                if (amount != 0)
                {
                    final double normalizedAmount = MathUtils.normalize (amount, -1000, 1000);
                    final String destination = modElement.getAttribute (Music1010Tag.ATTR_MOD_DESTINATION);
                    if ("dualfilcutoff".equals (destination))
                        cutoffMod = Double.valueOf (normalizedAmount);
                }
            }
        }

        if (cutoffMod == null)
            return;

        for (final ISampleZone zone: group.getSampleZones ())
        {
            final Optional<IFilter> optFilter = zone.getFilter ();
            if (optFilter.isPresent ())
                optFilter.get ().getCutoffVelocityModulator ().setDepth (cutoffMod.doubleValue ());
        }
    }


    /**
     * Parse a asset cell into a sample data object.
     *
     * @param group The object to fill in the data
     * @param assetElement The XML asset element
     * @param previousFolder The folder in which previously samples were found
     * @param sampleName The filename of the sample asset
     * @param instParamsElement The parameters of the instrument
     * @return The updated previous folder
     */
    private File parseSampleData (final IGroup group, final Element assetElement, final File previousFolder, final String sampleName, final Element instParamsElement)
    {
        File sampleFile = new File (this.presetFolder, sampleName);
        // If the file does not exist, try to find it outside of the Presets folder
        File prevFolder = previousFolder;
        if (!sampleFile.exists ())
        {
            // Find the sample file starting 2 folders up
            final int height = 2;
            sampleFile = AbstractDetector.findSampleFile (this.notifier, this.presetFolder, prevFolder, sampleFile.getName (), height);
            if (sampleFile != null && sampleFile.exists ())
                prevFolder = sampleFile.getParentFile ();
        }

        final String zoneName = FileUtils.getNameWithoutType (sampleFile);
        final ISampleData sampleData;
        try
        {
            if (!AudioFileUtils.checkSampleFile (sampleFile, this.notifier))
                return prevFolder;
            sampleData = new WavFileSampleData (sampleFile);
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, ex);
            return prevFolder;
        }

        final Element paramsElement = XMLUtils.getChildElementByName (assetElement, Music1010Tag.PARAMS);
        if (paramsElement == null)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, "Missing Params tag");
            return prevFolder;
        }

        final ISampleZone sampleZone = new DefaultSampleZone (zoneName, sampleData);

        // No trigger
        // No start - set from Sample chunk in addMetadata below
        // No stop - set from Sample chunk in addMetadata below
        // No reverse
        // No gain - could be set from instrument chunk
        // No tune - set from Sample chunk in addMetadata below
        // No zone logic
        // No Key Tracking

        sampleZone.setKeyRoot (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_ROOT_NOTE, -1));
        sampleZone.setKeyLow (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_NOTE, -1));
        sampleZone.setKeyHigh (XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_NOTE, -1));

        final int velLow = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_LO_VEL, -1);
        final int velHigh = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_HI_VEL, -1);
        if (velLow > 0)
            sampleZone.setVelocityLow (velLow);
        if (velHigh > 0)
            sampleZone.setVelocityHigh (velHigh);

        // -----------------------------------------------------------
        // Loops

        try
        {
            sampleData.addZoneData (sampleZone, false, true);
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ERR_BAD_METADATA_FILE, ex);
        }

        // -----------------------------------------------------------
        // Volume envelope

        Music1010Envelope.read (instParamsElement, sampleZone.getAmplitudeEnvelopeModulator ().getSource ());

        group.addSampleZone (sampleZone);

        return prevFolder;
    }


    /**
     * Parse the effects on the top level.
     *
     * @param paramsElement The parameter element of the sample cell
     * @param multisampleSource The multi-sample to fill
     */
    private static void parseEffects (final Element paramsElement, final IMultisampleSource multisampleSource)
    {
        if (multisampleSource.getGlobalFilter ().isPresent ())
            return;

        final int frequency = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_FILTER_CUTOFF, 0);
        if (frequency == 0)
            return;

        final FilterType type = frequency < 0 ? FilterType.LOW_PASS : FilterType.HIGH_PASS;
        final double normalizedFrequency = Math.clamp ((frequency < 0 ? frequency + 1000 : frequency) / 1000.0, 0.0, 1.0);
        final double cutoff = MathUtils.denormalizeFrequency (normalizedFrequency, IFilter.MAX_FREQUENCY);

        // Note: Resonance is in the range [0..1] but it is not documented what value 1
        // represents. Therefore, we assume 40dB maximum and a linear range (could also
        // be logarithmic).
        final int resonance = XMLUtils.getIntegerAttribute (paramsElement, Music1010Tag.ATTR_FILTER_RESONANCE, 0);
        multisampleSource.setGlobalFilter (new DefaultFilter (type, 4, cutoff, Math.clamp (resonance / 1000.0, 0, 1.0)));
    }
}
