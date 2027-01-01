// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.tal;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleUnaryOperator;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.tools.XMLUtils;


/**
 * Creator for TAL Sampler multi-sample files. A talsmpl file has a description file encoded in XML.
 * The related samples are in a separate folder.
 *
 * @author Jürgen Moßgraber
 */
public class TALSamplerCreator extends AbstractWavCreator<TALSamplerCreatorUI>
{
    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public TALSamplerCreator (final INotifier notifier)
    {
        super ("TAL Sampler", "TALSampler", notifier, new TALSamplerCreatorUI ("TALSampler"));
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final String sampleName = SafeFileNames.create (multisampleSource.getName ());
        final String relativeFolderName = sampleName + FOLDER_POSTFIX;

        final Optional<String> metadata = this.createMetadata (relativeFolderName, multisampleSource);
        if (metadata.isEmpty ())
            return;

        final File multiFile = this.createUniqueFilename (destinationFolder, sampleName, "talsmpl");
        this.notifier.log ("IDS_NOTIFY_STORING", multiFile.getAbsolutePath ());

        this.storePreset (relativeFolderName, destinationFolder, multisampleSource, multiFile, metadata.get ());

        this.progress.notifyDone ();
    }


    /**
     * Create a TAL sampler file.
     *
     * @param relativeFolderName A relative path for the samples
     * @param destinationFolder Where to store the preset file
     * @param multisampleSource The multi-sample to store in the library
     * @param multiFile The output file
     * @param metadata The metadata description file
     * @throws IOException Could not store the file
     */
    private void storePreset (final String relativeFolderName, final File destinationFolder, final IMultisampleSource multisampleSource, final File multiFile, final String metadata) throws IOException
    {
        try (final FileWriter writer = new FileWriter (multiFile, StandardCharsets.UTF_8))
        {
            writer.write (metadata);
        }

        // Store all samples
        final File sampleFolder = new File (destinationFolder, relativeFolderName);
        safeCreateDirectory (sampleFolder);
        this.writeSamples (sampleFolder, multisampleSource);
    }


    /**
     * Create the text of the description file.
     *
     * @param folderName The name to use for the sample folder
     * @param multisampleSource The multi-sample
     * @return The XML structure
     */
    private Optional<String> createMetadata (final String folderName, final IMultisampleSource multisampleSource)
    {
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return Optional.empty ();
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);

        final int version = this.settingsConfiguration.getFileVersion ();
        final boolean isVersion5 = version >= TALSamplerConstants.VERSION_5;

        final Element rootElement = document.createElement (TALSamplerTag.ROOT);
        document.appendChild (rootElement);
        rootElement.setAttribute (TALSamplerTag.ROOT_CUR_PROGRAM, "0");
        rootElement.setAttribute (TALSamplerTag.ROOT_VERSION, Integer.toString (version));

        // No metadata at all, except program name

        final Element programsElement = XMLUtils.addElement (document, rootElement, TALSamplerTag.PROGRAMS);
        final Element programElement = XMLUtils.addElement (document, programsElement, TALSamplerTag.PROGRAM);
        programElement.setAttribute (TALSamplerTag.PROGRAM_NAME, multisampleSource.getName ());

        // If the instrument does not specify a polyphony, all voices are enabled as before
        int polyphony = multisampleSource.getPolyphony ();
        if (multisampleSource.isMonophonicLegato ())
            polyphony = 1;
        if (polyphony > 0)
            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.PROGRAM_NUM_VOICES, TALSamplerConstants.normalizeVoices (polyphony, version), 6);
        else
            programElement.setAttribute (TALSamplerTag.PROGRAM_NUM_VOICES, "1.0");

        // Add up to 4 groups
        int groupCounter = 0;
        final List<IGroup> sourceGroups = multisampleSource.getNonEmptyGroups (true);
        final Optional<IFilter> sharedFilter = getSharedFilter (sourceGroups);
        final List<IGroup> groups = isVersion5 ? this.distributeToLayers (sourceGroups, sharedFilter.isPresent ()) : this.optimizeGroups (sourceGroups);

        // The settings of the samples are only used if they differ
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final IGroup group: groups)
            zones.addAll (group.getSampleZones ());
        final boolean useSampleEnvelopes = isVersion5 && hasDifferentEnvelopes (zones);
        final boolean useSampleVelocity = isVersion5 && hasDifferentVelocityDepths (zones);
        final boolean useSampleFilters = isVersion5 && sharedFilter.isEmpty ();
        if (useSampleFilters && hasFilterModulation (zones))
            this.notifier.log ("IDS_TAL_FILTER_MODULATION_LOST", multisampleSource.getName ());

        // The volume of a sample reaches only +2.1dB, the main volume and then the volume of the
        // layers carry the gain above it
        final double gainAboveDB = getGainAboveSampleVolume (groups);
        final double mainVolumeDB = Math.min (gainAboveDB, TALSamplerConstants.volumeToDb (1.0));
        final double layerVolumeDB = gainAboveDB - mainVolumeDB;
        XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.VOLUME, TALSamplerConstants.dbToVolume (mainVolumeDB), 6);

        for (final IGroup group: groups)
        {
            final Element groupElement = XMLUtils.addElement (document, programElement, TALSamplerTag.SAMPLE_LAYER + groupCounter);
            final Element multisamplesElement = XMLUtils.addElement (document, groupElement, TALSamplerTag.MULTISAMPLES);

            programElement.setAttribute (TALSamplerTag.PROGRAM_LAYER_ON + TALSamplerConstants.LAYERS[groupCounter], "1.0");
            if (layerVolumeDB > 0)
                XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.LAYER_VOLUME + TALSamplerConstants.LAYERS[groupCounter], TALSamplerConstants.dbToVolume (layerVolumeDB), 6);

            // No group name and trigger types

            for (final ISampleZone sample: group.getSampleZones ())
            {
                final Element sampleElement = createSample (document, folderName, programElement, groupCounter, multisamplesElement, sample, gainAboveDB, this.getSampleFileEnding ());
                if (isVersion5)
                    addSampleModulationAttributes (sampleElement, sample, zones, useSampleEnvelopes, useSampleVelocity, useSampleFilters);
            }

            groupCounter++;
            if (groupCounter == 4)
                break;
        }

        addModulationAttributes (document, groups, programElement, sharedFilter, useSampleEnvelopes, useSampleVelocity, TALSamplerConstants.getMatrixEntries (version));

        return this.createXMLString (document);
    }


    /**
     * Creates the metadata for one sample.
     *
     * @param document The XML document
     * @param folderName The name to use for the sample folder
     * @param programElement The program element
     * @param groupCounter The index of the group
     * @param groupElement The element where to add the sample information
     * @param zone Where to get the sample info from
     * @param gainAboveDB The part of the gain which the main volume and the volume of the layer
     *            carry, in dB
     * @param fileEnding The file ending of the sample files
     * @return The created sample element
     */
    private static Element createSample (final Document document, final String folderName, final Element programElement, final int groupCounter, final Element groupElement, final ISampleZone zone, final double gainAboveDB, final String fileEnding)
    {
        // -----------------------------------------------------------
        // Sample element and attributes

        final Element sampleElement = XMLUtils.addElement (document, groupElement, TALSamplerTag.MULTISAMPLE);
        sampleElement.setAttribute (TALSamplerTag.MULTISAMPLE_URL, AbstractCreator.formatFileName (folderName, zone.getName () + fileEnding));

        // Always write the volume: a missing attribute is not read back as 0dB
        XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.VOLUME, TALSamplerConstants.dbToZoneVolume (zone.getGain () - gainAboveDB), 6);
        XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.PANNING, (zone.getPanning () + 1.0) / 2.0, 2);

        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.START_SAMPLE, Math.max (0, zone.getStart ()));
        final int stop = zone.getStop ();
        if (stop >= 0)
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.END_SAMPLE, stop);
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.REVERSE, zone.isReversed () ? 1 : 0);

        // transpose // tune in semi-tones = floor((48.0f * transpose + 0.5f) - 24.0f)
        final double tune = zone.getTuning ();
        if (tune != 0)
        {
            // transpose and de-tune are both +-24 semi-tones and are summed up by the plug-in,
            // fine tuning is set on the program with +-100 cent

            final int semitones = (int) Math.round (tune);
            final double fine = tune - semitones;
            // The amount which does not fit into the transpose range is moved to the de-tune
            final int transpose = Math.clamp (semitones, -24, 24);
            final int detune = Math.clamp (semitones - (long) transpose, -24, 24);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.TRANSPOSE, (transpose + 24.0) / 48.0, 4);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.DETUNE, (detune + 24.0) / 48.0, 4);
            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.SAMPLE_FINE_TUNE + TALSamplerConstants.LAYERS[groupCounter], (fine + 1.0) / 2.0, 4);
        }

        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.PITCH_KEY_TRACK, zone.getKeyTracking () > 0 ? 1 : 0);

        // -----------------------------------------------------------
        // Key & Velocity attributes

        final int keyLow = limitToDefault (zone.getKeyLow (), 0);
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.ROOT_NOTE, limitToDefault (zone.getKeyRoot (), keyLow));
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LO_NOTE, keyLow);
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.HI_NOTE, limitToDefault (zone.getKeyHigh (), 127));
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LO_VEL, limitToDefault (zone.getVelocityLow (), 1));
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.HI_VEL, limitToDefault (zone.getVelocityHigh (), 127));

        // No note and velocity cross-fades

        // -----------------------------------------------------------
        // Loops

        final List<ISampleLoop> loops = zone.getLoops ();
        if (loops.isEmpty ())
        {
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LOOP_ENABLED, 0);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.FADE_IN_SAMPLES, 0, 1);
        }
        else
        {
            final ISampleLoop sampleLoop = loops.get (0);
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LOOP_ENABLED, 1);
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LOOP_START, limitToDefault (sampleLoop.getStart (), 0));
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LOOP_END, limitToDefault (sampleLoop.getEnd (), stop));

            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.FADE_IN_SAMPLES, sampleLoop.getCrossfade (), 4);

            final LoopType type = sampleLoop.getType ();
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.LOOP_ALTERNATE, type == LoopType.ALTERNATING ? 1 : 0);
        }

        // -----------------------------------------------------------
        // Static not relevant attributes

        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.IS_ROM_SAMPLE, 0);
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.SLICE, 0);
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.PHASE_INVERSE, 0);
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.STEREO_INVERSE, 1);

        // The mute group is the exclusive group, 0 means that the sample is not assigned to one
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.MUTE_GROUP, Math.max (0, zone.getExclusiveGroup ()));

        return sampleElement;
    }


    /**
     * Add the attributes which each sample has since TAL Sampler 5. Like the plug-in, they are only
     * written if they are used.
     *
     * @param sampleElement The sample element
     * @param zone Where to get the sample info from
     * @param zones All zones
     * @param useSampleEnvelopes True to write the envelope of the sample, otherwise the one of the
     *            program is used
     * @param useSampleVelocity True to write the velocity tracking of the sample, otherwise the
     *            modulation matrix is used
     * @param useSampleFilters True to write the filter of the sample, otherwise the one of the
     *            program is used
     */
    private static void addSampleModulationAttributes (final Element sampleElement, final ISampleZone zone, final List<ISampleZone> zones, final boolean useSampleEnvelopes, final boolean useSampleVelocity, final boolean useSampleFilters)
    {
        // -----------------------------------------------------------
        // Round robin

        if (zone.getPlayLogic () != PlayLogic.ALWAYS)
        {
            int count = 0;
            int index = 1;
            int length = zone.getSequencePosition ();
            for (final ISampleZone other: zones)
                if (other.getPlayLogic () != PlayLogic.ALWAYS && isOverlapping (zone, other))
                {
                    count++;
                    if (other == zone)
                        index = count;
                    length = Math.max (length, other.getSequencePosition ());
                }

            // Not all formats have positions, e.g. for a random selection
            final boolean hasPosition = zone.getSequencePosition () > 0;
            if (!hasPosition)
                length = Math.max (length, count);

            if (length > 1)
            {
                XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.ROUND_ROBIN_LENGTH, length);
                XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.ROUND_ROBIN_POSITION, hasPosition ? zone.getSequencePosition () : index);
                XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.ROUND_ROBIN_RANDOM, zone.getPlayLogic () == PlayLogic.RANDOM ? 1 : 0);
            }
        }

        // -----------------------------------------------------------
        // Amplitude

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        if (envelope.getDelayTime () > 0)
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.START_DELAY, envelope.getDelayTime (), 4);

        if (useSampleEnvelopes)
        {
            final double [] stages = getEnvelopeStages (zone);
            XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_ENABLED, 1);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_ATTACK, stages[0], 4);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_HOLD, stages[1], 4);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_DECAY, stages[2], 4);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_SUSTAIN, stages[3], 4);
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_RELEASE, stages[4], 4);
        }

        if (useSampleVelocity)
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.VELOCITY_TRACKING, Math.clamp (zone.getAmplitudeVelocityModulator ().getDepth (), 0.0, 1.0), 4);

        // -----------------------------------------------------------
        // Filter

        final Optional<IFilter> optFilter = zone.getFilter ();
        if (!useSampleFilters || optFilter.isEmpty ())
            return;
        final IFilter filter = optFilter.get ();
        final int filterMode = TALSamplerConstants.getSampleFilterMode (filter);
        final double cutoff = filterMode == 1 ? TALSamplerConstants.normalizeCutoff6 (filter.getCutoff ()) : MathUtils.normalizeCutoff (filter.getCutoff ());
        // The 6dB filter has a low-pass and a high-pass, the other one of them is fully open
        final boolean isHighPass6 = filterMode == 1 && filter.getType () == FilterType.HIGH_PASS;
        XMLUtils.setIntegerAttribute (sampleElement, TALSamplerTag.FILTER_MODE, filterMode);
        XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.FILTER_CUTOFF, isHighPass6 ? 1.0 : cutoff, 6);
        if (filterMode == 1)
            XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_FILTER_HIGH_PASS, isHighPass6 ? cutoff : 0, 6);
        XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.FILTER_RESONANCE, TALSamplerConstants.modelToSampleResonance (filter.getResonance ()), 6);
        XMLUtils.setDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_FILTER_KEY_TRACK, (Math.clamp (filter.getCutoffKeyTracking (), -1.0, 1.0) + 1.0) / 2.0, 4);
    }


    /**
     * Get the stages of the amplitude envelope of a zone as the plug-in stores them. Stages which
     * the source did not set (negative) do not change the level.
     *
     * @param zone The zone
     * @return The attack, hold and decay time in seconds, the sustain level [0..1] and the release
     *         time in seconds
     */
    private static double [] getEnvelopeStages (final ISampleZone zone)
    {
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        final double sustainLevel = envelope.getSustainLevel ();
        return new double []
        {
            Math.max (0, envelope.getAttackTime ()),
            Math.max (0, envelope.getHoldTime ()),
            TALSamplerConstants.linearToSampleTime (envelope.getDecayTime (), envelope.getDecaySlope ()),
            sustainLevel < 0 ? 1.0 : Math.min (1.0, sustainLevel),
            TALSamplerConstants.linearToSampleTime (envelope.getReleaseTime (), envelope.getReleaseSlope ())
        };
    }


    /**
     * Check if the zones have different amplitude envelopes.
     *
     * @param zones The zones
     * @return True if at least one is different
     */
    private static boolean hasDifferentEnvelopes (final List<ISampleZone> zones)
    {
        if (zones.isEmpty ())
            return false;
        final double [] firstStages = getEnvelopeStages (zones.get (0));
        for (final ISampleZone zone: zones)
            if (!Arrays.equals (firstStages, getEnvelopeStages (zone)))
                return true;
        return false;
    }


    /**
     * Check if the amplitude of the zones is modulated differently by the velocity.
     *
     * @param zones The zones
     * @return True if at least one is different
     */
    private static boolean hasDifferentVelocityDepths (final List<ISampleZone> zones)
    {
        if (zones.isEmpty ())
            return false;
        final double firstDepth = zones.get (0).getAmplitudeVelocityModulator ().getDepth ();
        for (final ISampleZone zone: zones)
            if (Double.compare (firstDepth, zone.getAmplitudeVelocityModulator ().getDepth ()) != 0)
                return true;
        return false;
    }


    /**
     * Check if the cutoff of a filter is modulated, which is not possible with the filters of the
     * samples.
     *
     * @param zones The zones
     * @return True if at least one is modulated
     */
    private static boolean hasFilterModulation (final List<ISampleZone> zones)
    {
        for (final ISampleZone zone: zones)
        {
            final Optional<IFilter> optFilter = zone.getFilter ();
            if (optFilter.isEmpty ())
                continue;
            final IFilter filter = optFilter.get ();
            if (filter.getCutoffEnvelopeModulator ().getDepth () != 0 || filter.getCutoffVelocityModulator ().getDepth () != 0 || filter.getCutoffModWheelModulator ().getDepth () != 0 || filter.getCutoffLfoModulator ().isActive ())
                return true;
        }
        return false;
    }


    /**
     * Get the filter which is shared by all zones which have one. The plug-in has only one filter,
     * through which each layer is switched or not, so zones without a filter can be kept but
     * different filters cannot.
     *
     * @param groups The groups whose zones to check
     * @return The filter, empty if no zone has one or if the zones have different ones
     */
    private static Optional<IFilter> getSharedFilter (final List<IGroup> groups)
    {
        IFilter sharedFilter = null;
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final Optional<IFilter> optFilter = zone.getFilter ();
                if (optFilter.isEmpty ())
                    continue;
                if (sharedFilter == null)
                    sharedFilter = optFilter.get ();
                else if (!sharedFilter.equals (optFilter.get ()))
                    return Optional.empty ();
            }
        return Optional.ofNullable (sharedFilter);
    }


    /**
     * Check if a zone of the group has a filter.
     *
     * @param group The group
     * @return True if at least one of its zones has a filter
     */
    private static boolean hasFilter (final IGroup group)
    {
        for (final ISampleZone zone: group.getSampleZones ())
            if (zone.getFilter ().isPresent ())
                return true;
        return false;
    }


    /**
     * Add the envelopes, the filter, the LFOs and the modulation matrix of the program.
     *
     * @param document The XML document
     * @param groups The groups, the settings are taken from the first zone
     * @param programElement The program element
     * @param optFilter The filter of the program, if any
     * @param useSampleEnvelopes True if each sample has its own amplitude envelope
     * @param useSampleVelocity True if each sample has its own velocity tracking
     * @param matrixEntries The number of entries of the modulation matrix
     */
    private static void addModulationAttributes (final Document document, final List<IGroup> groups, final Element programElement, final Optional<IFilter> optFilter, final boolean useSampleEnvelopes, final boolean useSampleVelocity, final int matrixEntries)
    {
        if (groups.isEmpty ())
            return;

        final ISampleZone zone = groups.get (0).getSampleZones ().get (0);
        final List<TALSamplerModulator> modulators = new ArrayList<> (10);

        // Pitch-bend
        final int bendUp = Math.abs (zone.getBendUp ());
        final double bendUpValue = bendUp == 0 ? 0.16 : Math.clamp (bendUp / 1200.0, 0, 1.0);
        XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.PITCHBEND_RANGE, bendUpValue, 3);

        // -----------------------------------------------------------
        // Amplitude

        final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        if (useSampleEnvelopes)
        {
            // The envelope of the program must not change the level. The release is the longest
            // one, otherwise it would cut off the release of the samples. The plug-in writes the
            // same values when it imports a SFZ file
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_ATTACK, 0);
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_HOLD, 0);
            setDecayTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_DECAY, 0);
            setEnvelopeLevelAttribute (programElement, TALSamplerTag.ADSR_AMP_SUSTAIN, 1);
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_RELEASE, TALSamplerConstants.MAX_ENVELOPE_TIME);
        }
        else
        {
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_ATTACK, amplitudeEnvelope.getAttackTime ());
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_HOLD, amplitudeEnvelope.getHoldTime ());
            setDecayTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_DECAY, amplitudeEnvelope.getDecayTime ());
            setEnvelopeLevelAttribute (programElement, TALSamplerTag.ADSR_AMP_SUSTAIN, amplitudeEnvelope.getSustainLevel ());
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_AMP_RELEASE, amplitudeEnvelope.getReleaseTime ());
        }

        // The modulator is always written since a missing entry cannot be distinguished from a
        // depth of zero when reading the file back
        final double ampModDepth = useSampleVelocity ? 0 : zone.getAmplitudeVelocityModulator ().getDepth ();
        modulators.add (new TALSamplerModulator (TALSamplerModulator.SOURCE_ID_VELOCITY, TALSamplerModulator.DEST_ID_VOLUME_A, ampModDepth));

        // -----------------------------------------------------------
        // Filter

        if (optFilter.isPresent ())
        {
            final IFilter filter = optFilter.get ();

            // The plug-in has one filter and each layer is switched through it or not: a layer
            // whose zones have no filter plays unfiltered
            for (int i = 0; i < 4; i++)
                if (i >= groups.size () || hasFilter (groups.get (i)))
                    programElement.setAttribute (TALSamplerTag.FILTER_LAYER_ON + TALSamplerConstants.LAYERS[i], "1.0");

            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.FILTER_MODE, TALSamplerConstants.getFilterValue (filter), 16);
            // The attribute only holds a positive key tracking, the plug-in clamps a negative one
            // to 0 %
            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.FILTER_KEYBOARD, Math.clamp (filter.getCutoffKeyTracking (), 0.0, 1.0), 2);

            final double cutoff = MathUtils.normalizeCutoff (filter.getCutoff ());
            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.FILTER_CUTOFF, cutoff, 4);
            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.FILTER_RESONANCE, filter.getResonance (), 4);

            // The amount of the filter envelope is bipolar, 0.5 is 0 %; it is always written so
            // that
            // a depth of zero is stored as such
            final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
            final double filterModDepth = cutoffModulator.getDepth ();
            XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.FILTER_ENVELOPE, (filterModDepth + 1.0) / 2.0, 4);
            if (filterModDepth != 0)
            {
                final IEnvelope filterEnvelope = cutoffModulator.getSource ();
                setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_VCF_ATTACK, filterEnvelope.getAttackTime ());
                setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_VCF_HOLD, filterEnvelope.getHoldTime ());
                setDecayTimeAttribute (programElement, TALSamplerTag.ADSR_VCF_DECAY, filterEnvelope.getDecayTime ());
                setEnvelopeLevelAttribute (programElement, TALSamplerTag.ADSR_VCF_SUSTAIN, filterEnvelope.getSustainLevel ());
                setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_VCF_RELEASE, filterEnvelope.getReleaseTime ());
            }

            final double cutoffModDepth = filter.getCutoffVelocityModulator ().getDepth ();
            if (cutoffModDepth != 0)
                modulators.add (new TALSamplerModulator (TALSamplerModulator.SOURCE_ID_VELOCITY, TALSamplerModulator.DEST_ID_CUTOFF, cutoffModDepth));

            // The plug-in adds wheel x amount to the normalized cutoff, whose range of 0 to 1 is
            // the
            // whole range of the filter - the unit of the depth of the model as well
            final double cutoffWheelDepth = filter.getCutoffModWheelModulator ().getDepth ();
            if (cutoffWheelDepth != 0)
                modulators.add (new TALSamplerModulator (TALSamplerModulator.SOURCE_ID_MOD_WHEEL, TALSamplerModulator.DEST_ID_CUTOFF, cutoffWheelDepth));
        }

        // -----------------------------------------------------------
        // Pitch

        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        final double pitchModDepth = pitchModulator.getDepth ();
        if (pitchModDepth > 0)
        {
            final IEnvelope pitchEnvelope = pitchModulator.getSource ();
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_MOD_ATTACK, pitchEnvelope.getAttackTime ());
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_MOD_HOLD, pitchEnvelope.getHoldTime ());
            setDecayTimeAttribute (programElement, TALSamplerTag.ADSR_MOD_DECAY, pitchEnvelope.getDecayTime ());
            setEnvelopeLevelAttribute (programElement, TALSamplerTag.ADSR_MOD_SUSTAIN, pitchEnvelope.getSustainLevel ());
            setEnvelopeTimeAttribute (programElement, TALSamplerTag.ADSR_MOD_RELEASE, pitchEnvelope.getReleaseTime ());

            // Envelope 3 needs to be set to modulate the global pitch
            modulators.add (new TALSamplerModulator (TALSamplerModulator.SOURCE_ID_ENV3, TALSamplerModulator.DEST_ID_MASTER_TUNE, pitchModDepth));
        }

        // -----------------------------------------------------------
        // LFOs

        final double mainVolume = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.VOLUME, 0.5);
        addLfo (programElement, modulators, zone.getPitchLfoModulator (), 1, TALSamplerModulator.DEST_ID_MASTER_TUNE, depth -> depth * IEnvelope.MAX_ENVELOPE_DEPTH / TALSamplerConstants.TUNE_RANGE_CENTS);
        addLfo (programElement, modulators, zone.getAmplitudeLfoModulator (), 2, TALSamplerModulator.DEST_ID_MASTER_VOLUME, depth -> TALSamplerConstants.dbToVolumeAmount (mainVolume, depth * ILfoModulator.MAX_VOLUME_DEPTH));
        if (optFilter.isPresent ())
            addLfo (programElement, modulators, optFilter.get ().getCutoffLfoModulator (), 3, TALSamplerModulator.DEST_ID_CUTOFF, depth -> depth * IEnvelope.MAX_ENVELOPE_DEPTH / TALSamplerConstants.CUTOFF_RANGE);

        // Create modulator matrix
        while (modulators.size () < matrixEntries)
            modulators.add (new TALSamplerModulator ());
        final Element modMatrixElement = XMLUtils.addElement (document, programElement, TALSamplerTag.MOD_MATRIX);
        for (final TALSamplerModulator modulator: modulators)
            modulator.createModElements (document, modMatrixElement);
    }


    /**
     * Add the entry of the modulation matrix for an active LFO modulator and set the attributes of
     * the LFO. The modulation wheel controls the depth with a further entry which modulates the
     * amount of the LFO entry ('Matrix n'): its amount is added to the normalized amount of the
     * entry. Tempo synchronization is not used.
     *
     * @param programElement The program element
     * @param modulators The entries of the modulation matrix to add to
     * @param modulator The LFO modulator
     * @param lfoNumber The number of the LFO to use, 1 to 3
     * @param destination The ID of the destination
     * @param toDisplayAmount Converts a depth of the model into the displayed amount of an entry
     */
    private static void addLfo (final Element programElement, final List<TALSamplerModulator> modulators, final ILfoModulator modulator, final int lfoNumber, final int destination, final DoubleUnaryOperator toDisplayAmount)
    {
        if (!modulator.isActive ())
            return;

        final ILfo lfo = modulator.getSource ();
        final LfoWaveform waveform = lfo.getWaveform ();
        // There is no falling saw-tooth, a rising one with an inverted depth is identical
        final double polarity = waveform == LfoWaveform.SAWTOOTH_DOWN ? -1.0 : 1.0;
        final double depth = modulator.getDepth () * polarity;
        final double wheelDepth = modulator.getDepthModWheelModulator ().getDepth () * polarity;

        final double amount = Math.clamp (toDisplayAmount.applyAsDouble (depth), -1.0, 1.0);
        final int entryIndex = modulators.size ();
        modulators.add (TALSamplerModulator.fromDisplayAmount (TALSamplerModulator.SOURCE_ID_LFO1 + lfoNumber - 1, destination, amount));
        if (wheelDepth != 0)
        {
            final double wheelAmount = Math.clamp (toDisplayAmount.applyAsDouble (depth + wheelDepth), -1.0, 1.0);
            final double normalizedDifference = (Math.cbrt (wheelAmount) - Math.cbrt (amount)) / 2.0;
            modulators.add (TALSamplerModulator.fromDisplayAmount (TALSamplerModulator.SOURCE_ID_MOD_WHEEL, TALSamplerModulator.DEST_ID_MATRIX_AMOUNT + entryIndex, normalizedDifference));
        }

        final String number = Integer.toString (lfoNumber);
        XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.LFO_RATE + number, TALSamplerConstants.hertzToLfoRate (lfo.getRate ()), 6);
        XMLUtils.setDoubleAttribute (programElement, TALSamplerTag.LFO_WAVEFORM + number, TALSamplerConstants.getLfoWaveformValue (waveform), 1);
        programElement.setAttribute (TALSamplerTag.LFO_TRIGGER + number, lfo.isKeySync () ? "1.0" : "0.0");
        programElement.setAttribute (TALSamplerTag.LFO_SYNC + number, "0.0");
    }


    /**
     * Write the time of an envelope stage, see
     * {@link TALSamplerConstants#normalizeEnvelopeTime(double)}. A time which the source did not
     * set (negative) is not written.
     *
     * @param element The program element
     * @param attribute The attribute of the stage
     * @param seconds The time in seconds
     */
    private static void setEnvelopeTimeAttribute (final Element element, final String attribute, final double seconds)
    {
        if (seconds >= 0)
            XMLUtils.setDoubleAttribute (element, attribute, TALSamplerConstants.normalizeEnvelopeTime (seconds), 4);
    }


    /**
     * Write the time of a decay, see {@link TALSamplerConstants#normalizeDecayTime(double)}. A time
     * which the source did not set (negative) is not written.
     *
     * @param element The program element
     * @param attribute The attribute of the decay
     * @param seconds The time in seconds
     */
    private static void setDecayTimeAttribute (final Element element, final String attribute, final double seconds)
    {
        if (seconds >= 0)
            XMLUtils.setDoubleAttribute (element, attribute, TALSamplerConstants.normalizeDecayTime (seconds), 4);
    }


    /**
     * Write the level of an envelope stage. A level which the source did not set (negative) is not
     * written.
     *
     * @param element The program element
     * @param attribute The attribute of the stage
     * @param level The level in the range of [0..1]
     */
    private static void setEnvelopeLevelAttribute (final Element element, final String attribute, final double level)
    {
        if (level >= 0)
            XMLUtils.setDoubleAttribute (element, attribute, Math.clamp (level, 0.0, 1.0), 3);
    }


    /**
     * Get the gain of the loudest sample above the largest volume of a sample (+2.1dB), limited to
     * what the main volume and the volume of a layer can add (+12dB each).
     *
     * @param groups The groups to write, only the first 4 are written
     * @return The gain in dB, 0 if no sample is louder than +2.1dB
     */
    private static double getGainAboveSampleVolume (final List<IGroup> groups)
    {
        double maxGain = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < Math.min (4, groups.size ()); i++)
            for (final ISampleZone zone: groups.get (i).getSampleZones ())
                maxGain = Math.max (maxGain, zone.getGain ());
        final double gainAbove = maxGain - TALSamplerConstants.zoneVolumeToDb (1.0);
        return gainAbove > 0 ? Math.min (gainAbove, 2 * TALSamplerConstants.volumeToDb (1.0)) : 0;
    }


    /**
     * Tries to integrate the given groups with their samples into up to 4 groups and distribute the
     * samples across the groups in such a way that the key and velocity splits do not overlap due
     * to the limitations of TAL Sampler. Groups have only the name and trigger type as attributes
     * which are not supported in TAL Sampler anyway.
     *
     * @param groups The groups to optimize
     * @return The optimized groups
     */
    private List<IGroup> optimizeGroups (final List<IGroup> groups)
    {
        final List<IGroup> optimizedGroups = new ArrayList<> ();
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                this.findMatchingGroup (optimizedGroups, zone).addSampleZone (zone);
        return optimizedGroups;
    }


    /**
     * Check if there is a group among the optimized groups to which the sample can be added. If
     * none can be found and there are less than 4 groups a new group is created and added otherwise
     * the 1st group is returned and a warning is logged.
     *
     * @param optimizedGroups The optimized groups
     * @param zone The sample zone to test for
     * @return The group to which the sample should be added
     */
    private IGroup findMatchingGroup (final List<IGroup> optimizedGroups, final ISampleZone zone)
    {
        for (final IGroup optGroup: optimizedGroups)
            if (!hasOverlappingSample (optGroup, zone))
                return optGroup;
        if (optimizedGroups.size () < 4)
        {
            final IGroup group = new DefaultGroup ();
            optimizedGroups.add (group);
            return group;
        }
        this.notifier.logError ("IDS_TAL_OVERLAPPING_SAMPLES", zone.getName ());
        return optimizedGroups.get (0);
    }


    /**
     * Distribute the samples to the 4 layers of TAL Sampler 5, which supports overlapping samples
     * in a layer. A further layer is only required if too many samples play together, for
     * overlapping samples with a different fine tuning (which is a setting of the layer) and to
     * separate the samples with and without the filter of the program.
     *
     * @param groups The groups to distribute
     * @param hasProgramFilter True if the filter of the program is used
     * @return The layers
     */
    private List<IGroup> distributeToLayers (final List<IGroup> groups, final boolean hasProgramFilter)
    {
        final List<IGroup> layers = new ArrayList<> ();
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                this.findLayer (layers, zone, hasProgramFilter).addSampleZone (zone);
        return layers;
    }


    /**
     * Find the layer to which to add a sample. A new one is created if necessary and if there are
     * less than 4.
     *
     * @param layers The already existing layers
     * @param zone The sample zone to add
     * @param hasProgramFilter True if the filter of the program is used
     * @return The layer
     */
    private IGroup findLayer (final List<IGroup> layers, final ISampleZone zone, final boolean hasProgramFilter)
    {
        IGroup otherTuningLayer = null;
        for (final IGroup layer: layers)
        {
            if (hasProgramFilter && hasFilter (layer) != zone.getFilter ().isPresent ())
                continue;

            int together = 0;
            boolean isRoundRobin = false;
            boolean hasOtherTuning = false;
            for (final ISampleZone other: layer.getSampleZones ())
                if (isOverlapping (zone, other))
                {
                    if (zone.getPlayLogic () != PlayLogic.ALWAYS && other.getPlayLogic () != PlayLogic.ALWAYS)
                        isRoundRobin = true;
                    else
                        together++;
                    if (Math.abs (getFineTuning (zone) - getFineTuning (other)) >= 0.01)
                        hasOtherTuning = true;
                }

            // The steps of a round robin need to be in the same layer
            if (isRoundRobin)
                return layer;
            if (together >= TALSamplerConstants.MAX_OVERLAPPING)
                continue;
            if (!hasOtherTuning)
                return layer;
            if (otherTuningLayer == null)
                otherTuningLayer = layer;
        }

        if (layers.size () < 4)
        {
            final IGroup layer = new DefaultGroup ();
            layers.add (layer);
            return layer;
        }

        if (otherTuningLayer != null)
            return otherTuningLayer;
        this.notifier.logError ("IDS_TAL_TOO_MANY_OVERLAPPING_SAMPLES", zone.getName ());
        return layers.get (0);
    }


    /**
     * Get the part of the tuning which is a setting of the layer, see createSample.
     *
     * @param zone The sample zone
     * @return The fine tuning in semi-tones
     */
    private static double getFineTuning (final ISampleZone zone)
    {
        return zone.getTuning () - Math.round (zone.getTuning ());
    }


    /**
     * Test if the samples of the given group has an overlapping key/velocity range with the given
     * sample.
     *
     * @param group The group which contains the samples to test
     * @param sampleMetadata The sample to test with
     * @return True if it has an overlapping sample
     */
    private static boolean hasOverlappingSample (final IGroup group, final ISampleZone sampleMetadata)
    {
        for (final ISampleZone otherSampleMetadata: group.getSampleZones ())
            if (isOverlapping (sampleMetadata, otherSampleMetadata))
                return true;
        return false;
    }


    /**
     * Test if the key and velocity ranges of 2 samples overlap.
     *
     * @param zone1 The first sample
     * @param zone2 The second sample
     * @return True if there is at least one key and velocity which plays both
     */
    private static boolean isOverlapping (final ISampleZone zone1, final ISampleZone zone2)
    {
        if (limitToDefault (zone1.getKeyLow (), 0) > limitToDefault (zone2.getKeyHigh (), 127) || limitToDefault (zone2.getKeyLow (), 0) > limitToDefault (zone1.getKeyHigh (), 127))
            return false;
        return limitToDefault (zone1.getVelocityLow (), 1) <= limitToDefault (zone2.getVelocityHigh (), 127) && limitToDefault (zone2.getVelocityLow (), 1) <= limitToDefault (zone1.getVelocityHigh (), 127);
    }
}
