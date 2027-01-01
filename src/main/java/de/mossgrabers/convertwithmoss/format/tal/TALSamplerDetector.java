// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.tal;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleUnaryOperator;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.IModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.XMLUtils;
import de.mossgrabers.tools.ui.Functions;


/**
 * Detects recursively TAL Sampler files in folders. Files must end with <i>.talsmpl</i>.
 *
 * @author Jürgen Moßgraber
 */
public class TALSamplerDetector extends AbstractDetector<MetadataSettingsUI>
{
    private static final String IDS_NOTIFY_ERR_BAD_METADATA_FILE = "IDS_NOTIFY_ERR_BAD_METADATA_FILE";


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public TALSamplerDetector (final INotifier notifier)
    {
        super ("TAL Sampler", "TALSampler", notifier, new MetadataSettingsUI ("TALSampler"), ".talsmpl");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final String content = this.loadTextFile (file).trim ();
            return this.parseMetadataFile (file, content);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Load and parse the metadata description file.
     *
     * @param multiSampleFile The file
     * @param content The content of the file
     * @return The result
     */
    private List<IMultisampleSource> parseMetadataFile (final File multiSampleFile, final String content)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final Document document = XMLUtils.parseDocument (new InputSource (new StringReader (content)));
            return this.parseDescription (multiSampleFile, document);
        }
        catch (final SAXException ex)
        {
            this.notifier.logError (IDS_NOTIFY_ERR_BAD_METADATA_FILE, ex);
        }
        catch (final IOException ex)
        {
            this.notifier.logError (ex, false);
        }
        return Collections.emptyList ();
    }


    /**
     * Process the TAL Sampler metadata file and the related wave files.
     *
     * @param sourceFile The multi-sample file
     * @param document The metadata XML document
     * @return The parsed multi-sample source
     * @throws IOException Could not parse the description
     */
    private List<IMultisampleSource> parseDescription (final File sourceFile, final Document document) throws IOException
    {
        final Element top = document.getDocumentElement ();

        if (!TALSamplerTag.ROOT.equals (top.getNodeName ()))
        {
            this.notifier.logError (IDS_NOTIFY_ERR_BAD_METADATA_FILE, "Unknown Root");
            return Collections.emptyList ();
        }

        final Element programsElement = XMLUtils.getChildElementByName (top, TALSamplerTag.PROGRAMS);
        if (programsElement == null)
        {
            this.notifier.logError (IDS_NOTIFY_ERR_BAD_METADATA_FILE, "Missing Programs tag");
            return Collections.emptyList ();
        }

        // TAL Sampler lists its presets by file name, so the file name is the name of the preset.
        // The 'programname' attribute is the name the program was saved under, which the producer
        // of a pack often changes by renaming the file afterwards - e.g. to prefix the synthesizer
        // the samples come from. It is only needed to tell the programs of a file apart.
        final String fileName = FileUtils.getNameWithoutType (sourceFile);
        final double version = parseVersion (top.getAttribute (TALSamplerTag.ROOT_VERSION));
        final List<Element> programElements = XMLUtils.getChildElementsByName (programsElement, TALSamplerTag.PROGRAM, false);
        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        for (final Element programElement: programElements)
        {
            final String programName = programElement.getAttribute (TALSamplerTag.PROGRAM_NAME);
            final String name = programElements.size () > 1 && !programName.isBlank () ? fileName + " - " + programName : fileName;

            // Parse all groups, each is one layer of the plug-in
            final List<IGroup> groups = new ArrayList<> (4);
            final List<Integer> groupLayers = new ArrayList<> (4);
            final Map<ISampleZone, Element> sampleElements = new IdentityHashMap<> ();
            final File parentFolder = sourceFile.getParentFile ();
            for (int groupCounter = 0; groupCounter < 4; groupCounter++)
                // Group is disabled?
                if (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.PROGRAM_LAYER_ON + TALSamplerConstants.LAYERS[groupCounter], 0) > 0)
                {
                    final Element groupElement = XMLUtils.getChildElementByName (programElement, TALSamplerTag.SAMPLE_LAYER + groupCounter);
                    if (groupElement != null)
                    {
                        final IGroup group = new DefaultGroup ();
                        group.setName ("Group " + (groupCounter + 1));
                        for (final Element layerElement: XMLUtils.getChildElementsByName (groupElement, TALSamplerTag.MULTISAMPLES, false))
                            for (final Element sampleElement: XMLUtils.getChildElementsByName (layerElement, TALSamplerTag.MULTISAMPLE, false))
                            {
                                final Optional<ISampleZone> sampleZone = this.parseSample (parentFolder, programElement, groupCounter, sampleElement);
                                if (sampleZone.isPresent ())
                                {
                                    group.addSampleZone (sampleZone.get ());
                                    sampleElements.put (sampleZone.get (), sampleElement);
                                }
                            }
                        groups.add (group);
                        groupLayers.add (Integer.valueOf (groupCounter));
                    }
                }

            final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, name, groups);
            multisampleSource.setPolyphony (TALSamplerConstants.denormalizeVoices (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.PROGRAM_NUM_VOICES, 1.0), version));
            // The plug-in has one filter, but each layer is switched through it or not - a layer
            // which is not switched through it plays unfiltered
            final Optional<IFilter> optFilter = parseModulationAttributes (programElement, multisampleSource, version);
            if (optFilter.isPresent ())
                for (int i = 0; i < groups.size (); i++)
                    if (isFilterOn (programElement, groupLayers.get (i).intValue ()))
                        for (final ISampleZone zone: groups.get (i).getSampleZones ())
                            zone.setFilter (optFilter.get ());

            this.applySampleModulations (name, sampleElements);

            multisampleSources.add (multisampleSource);
        }

        return multisampleSources;
    }


    /**
     * Parse the sample information.
     *
     * @param parentFolder The parent folder which contains the sample
     * @param programElement The program element
     * @param groupCounter The index of the group
     * @param sampleElement The XML sample element
     * @return The created sample metadata
     * @throws IOException Could not create the sample metadata
     */
    private Optional<ISampleZone> parseSample (final File parentFolder, final Element programElement, final int groupCounter, final Element sampleElement) throws IOException
    {
        if (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.MUTED, 0) == 1)
        {
            this.notifier.log ("IDS_TAL_MUTED_SAMPLE", sampleElement.getAttribute (TALSamplerTag.MULTISAMPLE_URL));
            return Optional.empty ();
        }

        final String filename = sampleElement.getAttribute (TALSamplerTag.MULTISAMPLE_URL);
        if (filename == null || filename.isBlank ())
        {
            // Notify but do not crash
            this.notifier.logError ("IDS_NOTIFY_ERR_NO_SAMPLE_FILE");
            return Optional.empty ();
        }

        if (filename.endsWith (".talwav"))
            throw new IOException (Functions.getMessage ("IDS_TAL_ENCRYPTED_SAMPLES_NOT_SUPPORTED", filename));

        if (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.IS_ROM_SAMPLE, 0) == 1)
            throw new IOException (Functions.getMessage ("IDS_TAL_ROM_SAMPLES_NOT_SUPPORTED", filename));

        final ISampleZone zone;
        try
        {
            zone = this.createSampleZone (lookupSampleFile (parentFolder, filename));
        }
        catch (final FileNotFoundException ex)
        {
            this.notifier.logError (ex, false);
            return Optional.empty ();
        }

        final String layer = TALSamplerConstants.LAYERS[groupCounter];

        // A missing volume of the sample is 0dB. The volume of the layer and the main volume of the
        // program apply to all of its zones. A layer with the volume 0 is only heard through a
        // modulation of its volume, which is not converted, therefore it is not silenced
        double gain = TALSamplerConstants.zoneVolumeToDb (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.VOLUME, TALSamplerConstants.ZONE_VOLUME_0_DB));
        final double layerVolume = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LAYER_VOLUME + layer, 0.5);
        if (layerVolume > 0)
            gain += TALSamplerConstants.volumeToDb (layerVolume);
        final double mainVolume = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.VOLUME, 0.5);
        if (mainVolume > 0)
            gain += TALSamplerConstants.volumeToDb (mainVolume);
        zone.setGain (gain);
        // The panning of the layer (-1 to 1 like the one of the zone) applies to all of its zones
        final double layerPanning = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LAYER_PANNING + layer, 0.5) * 2.0 - 1.0;
        zone.setPanning (Math.clamp (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.PANNING, 0.5) * 2.0 - 1.0 + layerPanning, -1.0, 1.0));

        zone.setStart ((int) Math.round (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.START_SAMPLE, -1)));
        zone.setStop ((int) Math.round (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.END_SAMPLE, -1)));
        // The flag is stored numerically (0/1) like all other TAL flags
        zone.setReversed (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.REVERSE, 0) > 0);

        final double sampleTune = Math.round (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.SAMPLE_TUNE + layer, 0.5) * 48.0 - 24.0);
        final double sampleFine = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.SAMPLE_FINE_TUNE + layer, 0.5) * 2.0 - 1.0;
        final double transpose = Math.round (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.TRANSPOSE, 0.5) * 48.0 - 24.0);
        final double detune = Math.round (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.DETUNE, 0.5) * 48.0 - 24.0);
        zone.setTuning (sampleTune + transpose + detune + sampleFine);
        zone.setKeyTracking (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.PITCH_KEY_TRACK, 1));

        zone.setKeyRoot (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.ROOT_NOTE, -1));
        // A preset does not necessarily contain the ranges (often there is no velocity range at
        // all), a missing range keeps the full range of the zone
        zone.setKeyLow (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.LO_NOTE, zone.getKeyLow ()));
        zone.setKeyHigh (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.HI_NOTE, zone.getKeyHigh ()));
        zone.setVelocityLow (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.LO_VEL, zone.getVelocityLow ()));
        zone.setVelocityHigh (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.HI_VEL, zone.getVelocityHigh ()));

        // The transpose of a layer is not a tuning of its samples: TAL-Sampler adds it to the
        // played note before it looks up the zone which plays that note. With a transpose of -24
        // the key C3 plays the zone of C1 as it plays C1 and not the zone of C3 two octaves lower,
        // which would play its sample at a quarter of its speed. The zones of the layer are
        // therefore moved on the keyboard by the transpose, which plays the same
        final int layerTranspose = (int) Math.round (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LAYER_TRANSPOSE + layer, 0.5) * 48.0 - 24.0);
        if (!transposeZone (zone, layerTranspose))
            return Optional.empty ();

        // The mute group is the exclusive group, 0 means that the sample is not assigned to one
        zone.setExclusiveGroup (Math.max (0, XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.MUTE_GROUP, 0)));

        final int sequencePosition = XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.ROUND_ROBIN_POSITION, 0);
        if (sequencePosition > 0 && XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.ROUND_ROBIN_LENGTH, 0) > 1)
        {
            zone.setPlayLogic (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.ROUND_ROBIN_RANDOM, 0) == 1 ? PlayLogic.RANDOM : PlayLogic.ROUND_ROBIN);
            zone.setSequencePosition (sequencePosition);
        }

        // No note and velocity cross-fades

        if (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.LOOP_ENABLED, 0) == 1)
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            if (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.LOOP_ALTERNATE, 0) == 1)
                loop.setType (LoopType.ALTERNATING);
            loop.setStart (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.LOOP_START, -1));
            loop.setEnd (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.LOOP_END, -1));
            // TAL-Sampler plays the loop with this cross-fade, the loops are authored for it
            loop.setCrossfade (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.FADE_IN_SAMPLES, 0));
            zone.addLoop (loop);
        }

        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isPresent ())
            sampleData.get ().addZoneData (zone, false, false);
        return Optional.of (zone);
    }


    /**
     * Move a zone on the keyboard by the transpose of its layer, so that a key plays what the note
     * of the key plus the transpose played before: the key range and the root key are moved by the
     * negative transpose. A root key which moves out of the MIDI range stays at its end and the
     * rest is added to the tuning.
     *
     * @param zone The zone to move
     * @param transpose The transpose of the layer in semi-tones
     * @return False if the zone cannot be played from the keyboard anymore
     */
    private static boolean transposeZone (final ISampleZone zone, final int transpose)
    {
        if (transpose == 0)
            return true;

        final int keyLow = zone.getKeyLow () - transpose;
        final int keyHigh = zone.getKeyHigh () - transpose;
        if (keyHigh < 0 || keyLow > 127)
            return false;
        zone.setKeyLow (Math.max (0, keyLow));
        zone.setKeyHigh (Math.min (127, keyHigh));

        final int keyRoot = zone.getKeyRoot ();
        if (keyRoot >= 0)
        {
            final int movedRoot = keyRoot - transpose;
            final int limitedRoot = Math.clamp (movedRoot, 0, 127);
            zone.setKeyRoot (limitedRoot);
            zone.setTuning (zone.getTuning () + limitedRoot - movedRoot);
        }
        return true;
    }


    /**
     * Look up the file of a sample. The preset stores the path which the sample had when the preset
     * was saved, relative to the preset or absolute. An absolute path mostly belongs to the
     * computer on which a pack was produced, e.g. 'F:\Nuendo\000007 Prophet VS\Samples\x.wav', and
     * a path of Windows is not even one on macOS or Linux, which do not separate folders with
     * back-slashes. A pack ships its samples with its presets, therefore a sample which is not
     * found at its path is looked up by its file name in the folder of the preset and below it.
     *
     * @param presetFolder The folder which contains the preset
     * @param samplePath The path of the sample as stored in the preset
     * @return The sample file; if it cannot be found, the file of the stored path, which lets the
     *         caller report it as missing
     */
    private static File lookupSampleFile (final File presetFolder, final String samplePath)
    {
        final String path = samplePath.replace ('\\', '/');
        final File file = new File (path);
        final File sampleFile = file.isAbsolute () ? file : new File (presetFolder, path);
        if (sampleFile.isFile ())
            return sampleFile;
        final Optional<File> foundFile = findFileRecursively (presetFolder, file.getName ());
        return foundFile.isPresent () ? foundFile.get () : sampleFile;
    }


    private static Optional<IFilter> parseModulationAttributes (final Element programElement, final IMultisampleSource multisampleSource, final double version)
    {
        final List<TALSamplerModulator> modulators = parseModulators (programElement);

        // -----------------------------------------------------------
        // Amplitude

        final double ampAttack = getEnvelopeTime (programElement, TALSamplerTag.ADSR_AMP_ATTACK);
        final double ampHold = getEnvelopeTime (programElement, TALSamplerTag.ADSR_AMP_HOLD);
        final double ampDecay = getDecayTime (programElement, TALSamplerTag.ADSR_AMP_DECAY);
        final double ampSustain = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.ADSR_AMP_SUSTAIN, 1);
        final double ampRelease = getEnvelopeTime (programElement, TALSamplerTag.ADSR_AMP_RELEASE);

        // TAL Sampler 5 has a velocity tracking for each sample, the matrix entry is not required
        double ampVelocityModAmount = version < TALSamplerConstants.VERSION_5 ? 0.5 : 0;
        for (final TALSamplerModulator modulator: modulators)
            if (modulator.isDestination (TALSamplerModulator.DEST_ID_VOLUME_A) && modulator.isSource (TALSamplerModulator.SOURCE_ID_VELOCITY))
            {
                ampVelocityModAmount = modulator.getModAmount ();
                break;
            }

        // -----------------------------------------------------------
        // Filter

        // The settings of the filter belong to the whole program, the layers which are switched
        // through it get it, see parseDescription
        Optional<IFilter> optFilter = Optional.empty ();
        if (isFilterOn (programElement, 0) || isFilterOn (programElement, 1) || isFilterOn (programElement, 2) || isFilterOn (programElement, 3))
        {
            final Optional<IFilter> filterType = TALSamplerConstants.getFilterType (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.FILTER_MODE, 0));
            if (filterType.isPresent ())
            {
                final IFilter baseFilter = filterType.get ();

                final double cutoff = MathUtils.denormalizeCutoff (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.FILTER_CUTOFF, 1.0));
                final double resonance = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.FILTER_RESONANCE, 0);
                final IFilter filter = new DefaultFilter (baseFilter.getType (), baseFilter.getPoles (), cutoff, resonance);
                optFilter = Optional.of (filter);

                filter.setCutoffKeyTracking (Math.clamp (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.FILTER_KEYBOARD, 0), -1, 1));

                // The amount of the filter envelope is bipolar, 0.5 is 0 %
                final double filterModDepth = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.FILTER_ENVELOPE, 0.5) * 2.0 - 1.0;
                if (filterModDepth != 0)
                {
                    final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
                    cutoffModulator.setDepth (filterModDepth);

                    final IEnvelope filterEnvelope = cutoffModulator.getSource ();
                    filterEnvelope.setAttackTime (getEnvelopeTime (programElement, TALSamplerTag.ADSR_VCF_ATTACK));
                    filterEnvelope.setHoldTime (getEnvelopeTime (programElement, TALSamplerTag.ADSR_VCF_HOLD));
                    filterEnvelope.setDecayTime (getDecayTime (programElement, TALSamplerTag.ADSR_VCF_DECAY));
                    filterEnvelope.setSustainLevel (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.ADSR_VCF_SUSTAIN, 1));
                    filterEnvelope.setReleaseTime (getEnvelopeTime (programElement, TALSamplerTag.ADSR_VCF_RELEASE));
                }

                for (final TALSamplerModulator modulator: modulators)
                    if (modulator.isDestination (TALSamplerModulator.DEST_ID_CUTOFF) && modulator.isSource (TALSamplerModulator.SOURCE_ID_VELOCITY))
                    {
                        filter.getCutoffVelocityModulator ().setDepth (modulator.getModAmount ());
                        break;
                    }

                // The plug-in adds wheel x amount to the normalized cutoff, whose range of 0 to 1
                // is
                // the whole range of the filter - the unit of the depth of the model as well
                for (final TALSamplerModulator modulator: modulators)
                    if (modulator.isDestination (TALSamplerModulator.DEST_ID_CUTOFF) && modulator.isSource (TALSamplerModulator.SOURCE_ID_MOD_WHEEL))
                    {
                        filter.getCutoffModWheelModulator ().setDepth (modulator.getModAmount ());
                        break;
                    }
            }
        }

        // -----------------------------------------------------------
        // Pitch

        // Pitch-bend
        final int bend = (int) Math.clamp (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.PITCHBEND_RANGE, 1.0) * 1200.0, 0.0, 1200.0);

        // Envelope
        final double pitchAttack = getEnvelopeTime (programElement, TALSamplerTag.ADSR_MOD_ATTACK);
        final double pitchHold = getEnvelopeTime (programElement, TALSamplerTag.ADSR_MOD_HOLD);
        final double pitchDecay = getDecayTime (programElement, TALSamplerTag.ADSR_MOD_DECAY);
        final double pitchSustain = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.ADSR_MOD_SUSTAIN, 1);
        final double pitchRelease = getEnvelopeTime (programElement, TALSamplerTag.ADSR_MOD_RELEASE);

        // Envelope 3 needs to be set to modulate the global pitch
        double globalPitchEnvelopeDepth = -1;
        for (final TALSamplerModulator modulator: modulators)
            if (modulator.isSource (TALSamplerModulator.SOURCE_ID_ENV3) && modulator.isDestination (TALSamplerModulator.DEST_ID_TUNE_A, TALSamplerModulator.DEST_ID_MASTER_TUNE))
            {
                globalPitchEnvelopeDepth = modulator.getModAmount ();
                break;
            }

        // Set all zones of all groups to the same amplitude and pitch envelope
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                zone.setBendUp (bend);
                zone.setBendDown (-bend);

                final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
                amplitudeEnvelope.setAttackTime (ampAttack);
                amplitudeEnvelope.setHoldTime (ampHold);
                amplitudeEnvelope.setDecayTime (ampDecay);
                amplitudeEnvelope.setSustainLevel (ampSustain);
                amplitudeEnvelope.setReleaseTime (ampRelease);

                zone.getAmplitudeVelocityModulator ().setDepth (ampVelocityModAmount);

                if (globalPitchEnvelopeDepth > 0)
                {
                    final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
                    pitchModulator.setDepth (globalPitchEnvelopeDepth);

                    final IEnvelope pitchEnvelope = pitchModulator.getSource ();
                    pitchEnvelope.setAttackTime (pitchAttack);
                    pitchEnvelope.setHoldTime (pitchHold);
                    pitchEnvelope.setDecayTime (pitchDecay);
                    pitchEnvelope.setSustainLevel (pitchSustain);
                    pitchEnvelope.setReleaseTime (pitchRelease);
                }
            }

        applyLfos (programElement, modulators, multisampleSource, optFilter, version);

        return optFilter;
    }


    /**
     * Apply the velocity tracking, the delay, the envelope and the filter which each sample has
     * since TAL Sampler 5. They are missing in older files. Must be called after the modulations of
     * the program were applied.
     *
     * @param name The name of the preset
     * @param sampleElements The sample zones and their elements
     */
    private void applySampleModulations (final String name, final Map<ISampleZone, Element> sampleElements)
    {
        boolean hasTwoEnvelopes = false;
        boolean hasTwoFilters = false;
        boolean hasLowAndHighPass = false;

        for (final Map.Entry<ISampleZone, Element> entry: sampleElements.entrySet ())
        {
            final ISampleZone zone = entry.getKey ();
            final Element sampleElement = entry.getValue ();

            // The velocity modulation of the matrix is added to the tracking of the sample
            final double velocityTracking = XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.VELOCITY_TRACKING, 0);
            if (velocityTracking > 0)
            {
                final IModulator velocityModulator = zone.getAmplitudeVelocityModulator ();
                velocityModulator.setDepth (Math.clamp (velocityModulator.getDepth () + velocityTracking, -1.0, 1.0));
            }

            final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
            if (XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_ENABLED, 0) == 1)
            {
                // The times are stored in seconds. The plug-in multiplies both envelopes, which can
                // only be converted if the one of the program does not change the level
                final double releaseTime = TALSamplerConstants.sampleTimeToLinear (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_RELEASE, 0));
                if (amplitudeEnvelope.getAttackTime () > 0 || amplitudeEnvelope.getSustainLevel () < 1 || amplitudeEnvelope.getReleaseTime () < Math.min (releaseTime, TALSamplerConstants.MAX_ENVELOPE_TIME))
                    hasTwoEnvelopes = true;

                amplitudeEnvelope.setAttackTime (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_ATTACK, 0));
                amplitudeEnvelope.setHoldTime (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_HOLD, 0));
                amplitudeEnvelope.setDecayTime (TALSamplerConstants.sampleTimeToLinear (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_DECAY, 0)));
                amplitudeEnvelope.setSustainLevel (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_ENV_SUSTAIN, 1));
                amplitudeEnvelope.setReleaseTime (releaseTime);
            }

            final double startDelay = XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.START_DELAY, 0);
            if (startDelay > 0)
                amplitudeEnvelope.setDelayTime (startDelay);

            final int filterMode = XMLUtils.getIntegerAttribute (sampleElement, TALSamplerTag.FILTER_MODE, 0);
            final double cutoffValue = XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.FILTER_CUTOFF, 1.0);
            final double cutoff = filterMode == 1 ? TALSamplerConstants.denormalizeCutoff6 (cutoffValue) : MathUtils.denormalizeCutoff (cutoffValue);
            final double resonance = TALSamplerConstants.sampleResonanceToModel (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.FILTER_RESONANCE, 0));
            final double highPass = XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_FILTER_HIGH_PASS, 0);
            final Optional<IFilter> optFilter = TALSamplerConstants.createSampleFilter (filterMode, cutoff, TALSamplerConstants.denormalizeCutoff6 (highPass), resonance);
            if (filterMode == 1 && highPass > 0 && optFilter.get ().getType () == FilterType.LOW_PASS)
                hasLowAndHighPass = true;
            if (optFilter.isPresent ())
            {
                final IFilter filter = optFilter.get ();
                if (zone.getFilter ().isPresent ())
                {
                    // A fully open low-pass has no effect, do not lose the one of the program
                    if (filter.getType () == FilterType.LOW_PASS && filter.getCutoff () >= MathUtils.denormalizeCutoff (1.0))
                        continue;
                    hasTwoFilters = true;
                }

                // The key tracking is bipolar, 0.5 is 0 %
                filter.setCutoffKeyTracking (Math.clamp (XMLUtils.getDoubleAttribute (sampleElement, TALSamplerTag.SAMPLE_FILTER_KEY_TRACK, 0.5) * 2.0 - 1.0, -1.0, 1.0));
                zone.setFilter (filter);
            }
        }

        if (hasTwoEnvelopes)
            this.notifier.log ("IDS_TAL_TWO_ENVELOPES", name);
        if (hasTwoFilters)
            this.notifier.log ("IDS_TAL_TWO_FILTERS", name);
        if (hasLowAndHighPass)
            this.notifier.log ("IDS_TAL_LOW_AND_HIGH_PASS", name);
    }


    /**
     * Read the modulations of the master tune, the master volume and the filter cutoff by the three
     * LFOs and apply them to the LFO modulators of all zones and to the filter. A modulation of the
     * amount of such an entry by the modulation wheel ('Matrix n') is added to the normalized
     * amount of the entry and is converted as the difference of the depth with the wheel fully up.
     * Tempo synchronized rates are read like free running ones.
     *
     * @param programElement The program element
     * @param modulators The entries of the modulation matrix
     * @param multisampleSource The multi-sample source which contains the zones
     * @param optFilter The filter if present
     * @param version The version of the file format
     */
    private static void applyLfos (final Element programElement, final List<TALSamplerModulator> modulators, final IMultisampleSource multisampleSource, final Optional<IFilter> optFilter, final double version)
    {
        final double mainVolume = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.VOLUME, 0.5);

        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                applyLfo (zone.getPitchLfoModulator (), programElement, modulators, TALSamplerModulator.DEST_ID_MASTER_TUNE, version, amount -> amount * TALSamplerConstants.TUNE_RANGE_CENTS / IEnvelope.MAX_ENVELOPE_DEPTH);
                applyLfo (zone.getAmplitudeLfoModulator (), programElement, modulators, TALSamplerModulator.DEST_ID_MASTER_VOLUME, version, amount -> TALSamplerConstants.volumeAmountToDb (mainVolume, amount) / ILfoModulator.MAX_VOLUME_DEPTH);
            }

        if (optFilter.isPresent ())
            applyLfo (optFilter.get ().getCutoffLfoModulator (), programElement, modulators, TALSamplerModulator.DEST_ID_CUTOFF, version, amount -> amount * TALSamplerConstants.CUTOFF_RANGE / IEnvelope.MAX_ENVELOPE_DEPTH);
    }


    /**
     * Apply the first entry of the modulation matrix which modulates the given destination by one
     * of the LFOs to an LFO modulator.
     *
     * @param modulator The LFO modulator to fill
     * @param programElement The program element which contains the LFO settings
     * @param modulators The entries of the modulation matrix
     * @param destination The ID of the destination
     * @param version The version of the file format
     * @param toDepth Converts the displayed amount of an entry into the depth of the model
     */
    private static void applyLfo (final ILfoModulator modulator, final Element programElement, final List<TALSamplerModulator> modulators, final int destination, final double version, final DoubleUnaryOperator toDepth)
    {
        for (int i = 0; i < modulators.size (); i++)
        {
            final TALSamplerModulator entry = modulators.get (i);
            final int lfoIndex = entry.getSource () - TALSamplerModulator.SOURCE_ID_LFO1;
            if (lfoIndex < 0 || lfoIndex > 2 || !entry.isDestination (destination))
                continue;

            final String lfoNumber = Integer.toString (lfoIndex + 1);
            // A unipolar LFO moves the destination only in one direction, which is approximated
            // with half of the depth
            final double scale = XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LFO_UNIPOLAR + lfoNumber, 0) > 0 ? 0.5 : 1.0;
            final double depth = toDepth.applyAsDouble (entry.getDisplayAmount ());
            modulator.setDepth (Math.clamp (depth * scale, -1.0, 1.0));

            for (final TALSamplerModulator wheel: modulators)
                if (wheel.isSource (TALSamplerModulator.SOURCE_ID_MOD_WHEEL) && wheel.isDestination (TALSamplerModulator.DEST_ID_MATRIX_AMOUNT + i))
                {
                    final double normalizedAmount = Math.clamp ((entry.getModAmount () + 1.0) / 2.0 + wheel.getDisplayAmount (), 0.0, 1.0);
                    final double amount = normalizedAmount * 2.0 - 1.0;
                    final double wheelDepth = toDepth.applyAsDouble (amount * amount * amount);
                    modulator.getDepthModWheelModulator ().setDepth (Math.clamp ((wheelDepth - depth) * scale, -1.0, 1.0));
                    break;
                }

            final ILfo lfo = modulator.getSource ();
            lfo.setWaveform (TALSamplerConstants.getLfoWaveform (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LFO_WAVEFORM + lfoNumber, 0), version));
            lfo.setRate (TALSamplerConstants.lfoRateToHertz (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LFO_RATE + lfoNumber, 0.5)));
            lfo.setKeySync (XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.LFO_TRIGGER + lfoNumber, 0) > 0);
            return;
        }
    }


    /**
     * Parse the version of the file format.
     *
     * @param version The version text, e.g. 1.5 or 11
     * @return The version, a large number if it cannot be parsed
     */
    private static double parseVersion (final String version)
    {
        try
        {
            return Double.parseDouble (version.trim ());
        }
        catch (final NumberFormatException _)
        {
            return Double.MAX_VALUE;
        }
    }


    /**
     * Check if a layer is switched through the filter.
     *
     * @param programElement The program element
     * @param layer The index of the layer, 0 to 3
     * @return True if the layer plays through the filter
     */
    private static boolean isFilterOn (final Element programElement, final int layer)
    {
        return XMLUtils.getDoubleAttribute (programElement, TALSamplerTag.FILTER_LAYER_ON + TALSamplerConstants.LAYERS[layer], 0) > 0;
    }


    private static List<TALSamplerModulator> parseModulators (final Element soundShapeElement)
    {
        final List<TALSamplerModulator> modulators = new ArrayList<> ();
        final Element modulationElement = XMLUtils.getChildElementByName (soundShapeElement, TALSamplerTag.MOD_MATRIX);
        if (modulationElement != null)
            for (final Element modulationEntryElement: XMLUtils.getChildElementsByName (modulationElement, TALSamplerTag.MOD_MATRIX_ENTRY, false))
                modulators.add (new TALSamplerModulator (modulationEntryElement));
        return modulators;
    }


    /**
     * Read the time of an envelope stage, see
     * {@link TALSamplerConstants#denormalizeEnvelopeTime(double)}.
     *
     * @param element The program element
     * @param attribute The attribute of the stage
     * @return The time in seconds, 0 if the attribute is missing
     */
    private static double getEnvelopeTime (final Element element, final String attribute)
    {
        return TALSamplerConstants.denormalizeEnvelopeTime (XMLUtils.getDoubleAttribute (element, attribute, 0));
    }


    /**
     * Read the time of a decay, see {@link TALSamplerConstants#denormalizeDecayTime(double)}.
     *
     * @param element The program element
     * @param attribute The attribute of the decay
     * @return The time in seconds, 0 if the attribute is missing
     */
    private static double getDecayTime (final Element element, final String attribute)
    {
        return TALSamplerConstants.denormalizeDecayTime (XMLUtils.getDoubleAttribute (element, attribute, 0));
    }
}
