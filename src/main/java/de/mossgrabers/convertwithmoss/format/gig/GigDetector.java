// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.gig;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.gig.GigDimensionDefinition;
import de.mossgrabers.convertwithmoss.file.gig.GigDimensionRegion;
import de.mossgrabers.convertwithmoss.file.gig.GigFile;
import de.mossgrabers.convertwithmoss.file.gig.GigInstrument;
import de.mossgrabers.convertwithmoss.file.gig.GigRegion;
import de.mossgrabers.convertwithmoss.file.gig.GigSample;
import de.mossgrabers.convertwithmoss.file.riff.InfoRiffChunkId;
import de.mossgrabers.convertwithmoss.file.wav.InfoChunk;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects recursively GigaSampler/GigaStudio files in folders. Files must end with <i>.gig</i>. The
 * samples of larger libraries are stored in additional extension files (*.gx01, *.gx02, ...) which
 * need to be in the same folder.
 *
 * @author Jürgen Moßgraber
 */
public class GigDetector extends AbstractDetector<MetadataSettingsUI>
{
    /** The filter cutoff of 0..127 is mapped exponentially from this frequency to 20kHz. */
    private static final double MIN_CUTOFF_FREQUENCY = 20;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public GigDetector (final INotifier notifier)
    {
        super ("GigaStudio", "GIG", notifier, new MetadataSettingsUI ("GIG"), ".gig");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            return this.readGigFile (file);
        }
        catch (final IOException | ParseException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
        }
        return Collections.emptyList ();
    }


    /**
     * Load the GIG file.
     *
     * @param file The GIG file
     * @return The parsed multi-sample sources, one for each instrument
     * @throws IOException Could not read from the file
     * @throws ParseException Could not parse the file
     */
    private List<IMultisampleSource> readGigFile (final File file) throws IOException, ParseException
    {
        final GigFile gigFile = new GigFile (file);
        final String version = gigFile.getVersion ();
        if (version.isEmpty ())
            this.notifier.log ("IDS_GIG_FOUND_FORMAT", gigFile.getFormatName ());
        else
            this.notifier.log ("IDS_GIG_FOUND_VERSION", gigFile.getFormatName (), version);
        for (final String missingFile: gigFile.getMissingExtensionFiles ())
            this.notifier.logError ("IDS_GIG_MISSING_EXTENSION_FILE", missingFile);

        // Several instruments might use the same samples
        final Map<Integer, GigSampleData> sampleDataCache = new HashMap<> ();
        final List<IMultisampleSource> multiSampleSources = new ArrayList<> ();
        for (final GigInstrument instrument: gigFile.getInstruments ())
        {
            if (this.waitForDelivery ())
                return Collections.emptyList ();

            this.notifier.log ("IDS_GIG_FOUND_INSTRUMENT", instrument.getName ());
            final Optional<IMultisampleSource> multisample = this.createMultisample (file, gigFile, instrument, sampleDataCache);
            if (multisample.isPresent ())
                multiSampleSources.add (multisample.get ());
        }
        return multiSampleSources;
    }


    /**
     * Create a multi-sample from a GIG instrument.
     *
     * @param sourceFile The source file
     * @param gigFile The read GIG file
     * @param instrument The GIG instrument
     * @param sampleDataCache The already created sample data objects
     * @return The multi-sample source
     */
    private Optional<IMultisampleSource> createMultisample (final File sourceFile, final GigFile gigFile, final GigInstrument instrument, final Map<Integer, GigSampleData> sampleDataCache)
    {
        final Map<String, IGroup> groups = new LinkedHashMap<> ();
        final Set<String> groupedDimensions = new TreeSet<> ();
        int missingSamples = 0;
        for (final GigRegion region: instrument.getRegions ())
        {
            if (this.waitForDelivery ())
                return Optional.empty ();
            missingSamples += createZones (gigFile, instrument, region, groups, groupedDimensions, sampleDataCache);
        }

        if (missingSamples > 0)
            this.notifier.logError ("IDS_GIG_MISSING_SAMPLES", Integer.toString (missingSamples), instrument.getName ());
        if (!groupedDimensions.isEmpty ())
            this.notifier.log ("IDS_GIG_DIMENSIONS_AS_GROUPS", instrument.getName (), String.join (", ", groupedDimensions));
        if (groups.isEmpty ())
            return Optional.empty ();

        final String name = FileUtils.getNameWithoutType (sourceFile);
        final File parentFile = sourceFile.getParentFile ();
        final String [] parts = AudioFileUtils.createPathParts (parentFile, this.sourceFolder, name);
        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, parts, instrument.getName (), new ArrayList<> (groups.values ()));
        this.fillMetadata (gigFile.getInfoChunk (), parts, multisampleSource.getMetadata (), name, instrument);

        // GigaStudio plays the first zone of the key-switch dimension until a key-switch is
        // pressed, which is the lowest key-switch
        int keySwitchNumber = 1;
        for (final Integer keySwitch: multisampleSource.getKeySwitches ())
            multisampleSource.setKeySwitchName (keySwitch.intValue (), "Keyswitch " + keySwitchNumber++);
        if (multisampleSource.hasKeySwitches ())
            multisampleSource.setDefaultKeySwitch (multisampleSource.getKeySwitches ().first ().intValue ());
        return Optional.of (multisampleSource);
    }


    /**
     * Fill the metadata of the multi-sample from the info fields of the file and its names.
     *
     * @param infoChunk The info fields of the file
     * @param parts The parts of the path of the file
     * @param metadata The metadata to fill
     * @param name The name of the file
     * @param instrument The GIG instrument
     */
    private void fillMetadata (final InfoChunk infoChunk, final String [] parts, final IMetadata metadata, final String name, final GigInstrument instrument)
    {
        final StringBuilder description = new StringBuilder ();
        for (final InfoRiffChunkId infoID: new InfoRiffChunkId []
        {
            InfoRiffChunkId.INFO_ICMT,
            InfoRiffChunkId.INFO_ICOP,
            InfoRiffChunkId.INFO_IPRD,
            InfoRiffChunkId.INFO_ISRC
        })
        {
            final Optional<String> value = infoChunk.getInfoField (infoID);
            if (value.isEmpty ())
                continue;
            if (!description.isEmpty ())
                description.append ('\n');
            // Do not prefix the comment with its label
            if (infoID != InfoRiffChunkId.INFO_ICMT)
                description.append (infoID.getDescription ()).append (": ");
            description.append (value.get ().trim ());
        }

        final String [] texts =
        {
            name,
            instrument.getName ()
        };
        metadata.detectMetadata (this.settingsConfiguration, texts, AudioFileUtils.getFolderNames (parts), instrument.isDrumInstrument () ? TagDetector.CATEGORY_DRUM : null);

        final String descriptionText = description.toString ();
        if (TagDetector.CATEGORY_UNKNOWN.equals (metadata.getCategory ()))
            metadata.setCategory (TagDetector.detectCategory (descriptionText.split ("\n")));

        final Optional<String> creator = infoChunk.getInfoField (InfoRiffChunkId.INFO_IENG, InfoRiffChunkId.INFO_IART, InfoRiffChunkId.INFO_ITCH);
        if (creator.isPresent ())
            metadata.setCreator (creator.get ().trim ());
        metadata.setCreationDateTime (infoChunk.getCreationDate ());
        metadata.setDescription (descriptionText);
    }


    /**
     * Create the sample zones for all dimension regions of a region.
     *
     * @param gigFile The GIG file
     * @param instrument The instrument
     * @param region The region
     * @param groups The groups to which to add the zones
     * @param groupedDimensions Collects the names of the dimensions which are stored as groups
     * @param sampleDataCache The already created sample data objects
     * @return The number of dimension regions which reference a sample which is not present
     */
    private static int createZones (final GigFile gigFile, final GigInstrument instrument, final GigRegion region, final Map<String, IGroup> groups, final Set<String> groupedDimensions, final Map<Integer, GigSampleData> sampleDataCache)
    {
        final List<GigDimensionDefinition> definitions = region.getDimensionDefinitions ();
        final int [] zones = new int [definitions.size ()];
        int missingSamples = 0;
        do
            if (createZone (gigFile, instrument, region, zones, groups, groupedDimensions, sampleDataCache))
                missingSamples++;
        while (nextZoneCombination (definitions, zones));
        return missingSamples;
    }


    /**
     * Select the next combination of the zones of all dimensions.
     *
     * @param definitions The definitions of the dimensions
     * @param zones The current zone of each dimension, is updated
     * @return False if all combinations were visited
     */
    private static boolean nextZoneCombination (final List<GigDimensionDefinition> definitions, final int [] zones)
    {
        for (int i = 0; i < zones.length; i++)
        {
            zones[i]++;
            if (zones[i] < definitions.get (i).zones ())
                return true;
            zones[i] = 0;
        }
        return false;
    }


    /**
     * Create the sample zone for one combination of the zones of all dimensions.
     *
     * @param gigFile The GIG file
     * @param instrument The instrument
     * @param region The region
     * @param zones The zone of each dimension
     * @param groups The groups to which to add the zone
     * @param groupedDimensions Collects the names of the dimensions which are stored as groups
     * @param sampleDataCache The already created sample data objects
     * @return True if the dimension region references a sample which is not present
     */
    private static boolean createZone (final GigFile gigFile, final GigInstrument instrument, final GigRegion region, final int [] zones, final Map<String, IGroup> groups, final Set<String> groupedDimensions, final Map<Integer, GigSampleData> sampleDataCache)
    {
        final List<GigDimensionDefinition> definitions = region.getDimensionDefinitions ();
        int index = 0;
        for (int i = 0; i < zones.length; i++)
            index |= zones[i] << definitions.get (i).bitPosition ();

        // Unused dimension regions do not reference a sample
        final Optional<GigDimensionRegion> dimensionRegionOpt = region.getDimensionRegion (index);
        final int sampleIndex = region.getSampleIndex (index);
        if (dimensionRegionOpt.isEmpty () || sampleIndex == GigRegion.NO_SAMPLE)
            return false;
        final Optional<GigSample> sample = gigFile.getSample (sampleIndex);
        if (sample.isEmpty ())
            return true;
        // Some libraries use an empty sample (e.g. 'zero mono') for unused zones, e.g. of
        // key-switches without an articulation. Most samplers cannot load such a sample
        try
        {
            if (sample.get ().getNumberOfFrames () == 0)
                return false;
        }
        catch (final IOException _)
        {
            return true;
        }

        int velocityLow = 0;
        int velocityHigh = 127;
        double panning = Double.NaN;
        TriggerType trigger = TriggerType.ATTACK;
        PlayLogic playLogic = PlayLogic.ALWAYS;
        int sequencePosition = -1;
        int layer = 0;
        int keySwitch = -1;
        final StringBuilder groupName = new StringBuilder ();

        for (int i = 0; i < zones.length; i++)
        {
            final GigDimensionDefinition definition = definitions.get (i);
            final int zone = zones[i];
            switch (definition.dimension ())
            {
                case VELOCITY:
                    velocityHigh = region.getZoneUpperLimit (definition, index, zone);
                    if (zone > 0)
                        velocityLow = region.getZoneUpperLimit (definition, replaceZone (index, definition, zone - 1), zone - 1) + 1;
                    // Zones which can never be reached (e.g. if the upper limit of all zones is
                    // 127)
                    if (velocityLow > velocityHigh)
                        return false;
                    break;

                case SAMPLE_CHANNEL:
                    // Stereo samples are stored interleaved and both channels reference the same
                    // sample. Only separate mono samples need to be panned
                    final int otherSampleIndex = region.getSampleIndex (replaceZone (index, definition, zone == 0 ? 1 : 0));
                    if (otherSampleIndex == sampleIndex)
                    {
                        if (zone > 0)
                            return false;
                    }
                    else if (otherSampleIndex != GigRegion.NO_SAMPLE && sample.get ().getChannels () == 1)
                        panning = zone == 0 ? -1 : 1;
                    break;

                case LAYER:
                    layer = zone;
                    break;

                case RELEASE_TRIGGER:
                    if (zone > 0)
                        trigger = TriggerType.RELEASE;
                    break;

                case ROUND_ROBIN, RANDOM, ROUND_ROBIN_KEYBOARD:
                    // There is no random play logic, round robin is the closest
                    playLogic = PlayLogic.ROUND_ROBIN;
                    sequencePosition = zone + 1;
                    break;

                case KEYBOARD:
                    // Without a valid key-switch range the zones are stored in separate groups
                    if (instrument.getKeyswitchHigh () > instrument.getKeyswitchLow ())
                    {
                        keySwitch = getKeySwitch (instrument, definition.zones (), zone);
                        // Zones which cannot be reached by any key of the key-switch range
                        if (keySwitch < 0)
                            return false;
                    }
                    else
                        groupedDimensions.add (definition.dimension ().getName ());
                    // Keep the zone in the name to have separate groups for each key-switch
                    groupName.append (" - ").append (definition.dimension ().getName ()).append (' ').append (zone + 1);
                    break;

                default:
                    // All other dimensions (controllers, ...) cannot be selected in the
                    // destination formats, therefore they are stored in separate groups
                    groupName.append (" - ").append (definition.dimension ().getName ()).append (' ').append (zone + 1);
                    groupedDimensions.add (definition.dimension ().getName ());
                    break;
            }
        }

        final GigDimensionRegion dimensionRegion = dimensionRegionOpt.get ();
        final GigSample gigSample = sample.get ();
        final GigSampleData sampleData = sampleDataCache.computeIfAbsent (Integer.valueOf (sampleIndex), _ -> new GigSampleData (gigSample));
        final String sampleName = gigSample.getName ();
        final ISampleZone zone = new DefaultSampleZone (sampleName.isBlank () ? "Sample " + (sampleIndex + 1) : sampleName, sampleData);

        zone.setKeyLow (region.getKeyLow ());
        zone.setKeyHigh (region.getKeyHigh ());
        zone.setKeyRoot (dimensionRegion.getUnityNote ());
        zone.setVelocityLow (velocityLow);
        zone.setVelocityHigh (velocityHigh);
        zone.setTrigger (trigger);
        zone.setPlayLogic (playLogic);
        zone.setSequencePosition (sequencePosition);
        zone.setExclusiveGroup (region.getKeyGroup ());

        zone.setGain (dimensionRegion.getGainDecibels ());
        final int pan = dimensionRegion.getPan ();
        zone.setPanning (Double.isNaN (panning) ? Math.clamp (pan < 0 ? pan / 64.0 : pan / 63.0, -1, 1) : panning);
        zone.setTuning ((dimensionRegion.getFineTune () + instrument.getFineTune ()) / 100.0);
        if (!dimensionRegion.isPitchTrack ())
            zone.setKeyTracking (0);
        if (dimensionRegion.getSampleStartOffset () > 0)
            zone.setStart (dimensionRegion.getSampleStartOffset ());
        final int bendRange = instrument.getPitchbendRange () * 100;
        zone.setBendUp (bendRange);
        zone.setBendDown (-bendRange);

        for (final int [] loopData: dimensionRegion.getLoops ())
        {
            if (loopData[1] <= 0)
                continue;
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setType (gigSample.getLoopType ());
            loop.setStart (loopData[0]);
            loop.setEnd (loopData[0] + loopData[1] - 1);
            zone.addLoop (loop);
        }

        zone.getAmplitudeVelocityModulator ().setDepth (dimensionRegion.getVelocitySensitivity ());
        applyAmplitudeEnvelope (dimensionRegion, zone);
        applyPitchModulation (dimensionRegion, zone);
        final Optional<IFilter> filter = createFilter (dimensionRegion);
        if (filter.isPresent ())
            zone.setFilter (filter.get ());

        final String name = "Layer " + (layer + 1) + groupName + (trigger == TriggerType.RELEASE ? " - Release" : "");
        final IGroup group = groups.computeIfAbsent (name, DefaultGroup::new);
        group.setTrigger (trigger);
        group.setKeySwitch (keySwitch);
        group.addSampleZone (zone);
        return false;
    }


    /**
     * Get the key-switch which selects a zone of the key-switch dimension. The key-switch range is
     * equally divided into the zones of the dimension. If several keys select the same zone, the
     * lowest one is used.
     *
     * @param instrument The instrument which contains the key-switch range
     * @param zones The number of zones of the key-switch dimension
     * @param zone The zone
     * @return The MIDI note of the key-switch, -1 if the zone cannot be selected by any key
     */
    private static int getKeySwitch (final GigInstrument instrument, final int zones, final int zone)
    {
        final int low = instrument.getKeyswitchLow ();
        final int high = Math.min (instrument.getKeyswitchHigh (), 127);
        final int range = high - low + 1;
        for (int i = 0; i < range; i++)
            if (i * zones / range == zone)
                return low + i;
        return -1;
    }


    /**
     * Calculate the index of the dimension region which has a different zone in the given
     * dimension.
     *
     * @param index The index of the dimension region
     * @param definition The definition of the dimension
     * @param zone The zone to set
     * @return The index of the dimension region
     */
    private static int replaceZone (final int index, final GigDimensionDefinition definition, final int zone)
    {
        final int mask = ((1 << definition.bits ()) - 1) << definition.bitPosition ();
        return index & ~mask | zone << definition.bitPosition ();
    }


    /**
     * Set the amplitude envelope of the zone.
     *
     * @param dimensionRegion The dimension region
     * @param zone The zone
     */
    private static void applyAmplitudeEnvelope (final GigDimensionRegion dimensionRegion, final ISampleZone zone)
    {
        final IEnvelope envelope = new DefaultEnvelope ();
        if (dimensionRegion.getEG1PreAttack () > 0)
            envelope.setStartLevel (dimensionRegion.getEG1PreAttack ());
        envelope.setAttackTime (dimensionRegion.getEG1Attack ());
        if (dimensionRegion.isEG1InfiniteSustain ())
        {
            envelope.setDecayTime (dimensionRegion.getEG1Decay1 ());
            envelope.setSustainLevel (dimensionRegion.getEG1Sustain ());
        }
        else
        {
            // If the sustain is not infinite, the sustain level fades out with the second decay
            // time. Since there is no second decay stage, decay directly to silence
            envelope.setDecayTime (dimensionRegion.getEG1Decay1 () + dimensionRegion.getEG1Decay2 ());
            envelope.setSustainLevel (0);
        }
        envelope.setReleaseTime (dimensionRegion.getEG1Release ());

        final IEnvelopeModulator amplitudeModulator = zone.getAmplitudeEnvelopeModulator ();
        amplitudeModulator.setDepth (1.0);
        amplitudeModulator.setSource (envelope);
    }


    /**
     * Set the pitch envelope and the pitch LFO (vibrato) of the zone.
     *
     * @param dimensionRegion The dimension region
     * @param zone The zone
     */
    private static void applyPitchModulation (final GigDimensionRegion dimensionRegion, final ISampleZone zone)
    {
        // The pitch envelope starts at its depth and returns to the original pitch during the
        // attack time
        final int eg3Depth = dimensionRegion.getEG3Depth ();
        if (eg3Depth != 0)
        {
            final IEnvelope pitchEnvelope = new DefaultEnvelope ();
            pitchEnvelope.setStartLevel (1);
            pitchEnvelope.setAttackTime (0);
            pitchEnvelope.setDecayTime (dimensionRegion.getEG3Attack ());
            pitchEnvelope.setSustainLevel (0);
            final IEnvelopeModulator pitchEnvelopeModulator = zone.getPitchEnvelopeModulator ();
            pitchEnvelopeModulator.setDepth (Math.clamp (eg3Depth, -IEnvelope.MAX_ENVELOPE_DEPTH, IEnvelope.MAX_ENVELOPE_DEPTH) / (double) IEnvelope.MAX_ENVELOPE_DEPTH);
            pitchEnvelopeModulator.setSource (pitchEnvelope);
        }

        // The internal depth is permanently applied, the control depth is controlled by the
        // modulation wheel (other controllers cannot be converted)
        final int controller = dimensionRegion.getLFO3Controller ();
        final boolean usesInternalDepth = controller == 0 || controller == 3 || controller == 4;
        final boolean usesModWheel = controller == 1 || controller == 3;
        final int internalDepth = usesInternalDepth ? dimensionRegion.getLFO3InternalDepth () : 0;
        final int modWheelDepth = usesModWheel ? dimensionRegion.getLFO3ControlDepth () : 0;
        if (internalDepth == 0 && modWheelDepth == 0)
            return;

        final ILfoModulator pitchLfoModulator = zone.getPitchLfoModulator ();
        pitchLfoModulator.setDepth (Math.clamp (internalDepth, -IEnvelope.MAX_ENVELOPE_DEPTH, IEnvelope.MAX_ENVELOPE_DEPTH) / (double) IEnvelope.MAX_ENVELOPE_DEPTH);
        pitchLfoModulator.getDepthModWheelModulator ().setDepth (Math.clamp (modWheelDepth, -IEnvelope.MAX_ENVELOPE_DEPTH, IEnvelope.MAX_ENVELOPE_DEPTH) / (double) IEnvelope.MAX_ENVELOPE_DEPTH);
        pitchLfoModulator.getSource ().setRate (dimensionRegion.getLFO3Frequency ());
    }


    /**
     * Create the filter of the zone.
     *
     * @param dimensionRegion The dimension region
     * @return The filter, empty if the filter is disabled
     */
    private static Optional<IFilter> createFilter (final GigDimensionRegion dimensionRegion)
    {
        if (!dimensionRegion.isFilterEnabled ())
            return Optional.empty ();

        final int type = dimensionRegion.getFilterType ();
        final FilterType filterType;
        int poles = 2;
        switch (type)
        {
            case 0x00:
                filterType = FilterType.LOW_PASS;
                break;
            case 0xFF:
                // The 'turbo' low-pass has more poles
                filterType = FilterType.LOW_PASS;
                poles = 4;
                break;
            case 0x01:
                filterType = FilterType.BAND_PASS;
                break;
            case 0x02:
                filterType = FilterType.HIGH_PASS;
                break;
            case 0x03:
                filterType = FilterType.BAND_REJECTION;
                break;
            default:
                // Extended filter types: the upper nibble is the type, the lower nibble is the
                // number of poles
                switch (type >> 4)
                {
                    case 1:
                        filterType = FilterType.LOW_PASS;
                        break;
                    case 2:
                        filterType = FilterType.HIGH_PASS;
                        break;
                    case 3:
                        filterType = FilterType.BAND_PASS;
                        break;
                    case 4:
                        filterType = FilterType.BAND_REJECTION;
                        break;
                    default:
                        return Optional.empty ();
                }
                poles = Math.max (1, type & 0x0F);
                break;
        }

        // The cutoff is not documented, map the range of 0..127 exponentially to 20Hz - 20kHz
        final double cutoff = MIN_CUTOFF_FREQUENCY * Math.pow (IFilter.MAX_FREQUENCY / MIN_CUTOFF_FREQUENCY, dimensionRegion.getFilterCutoff () / 127.0);
        final IFilter filter = new DefaultFilter (filterType, poles, cutoff, dimensionRegion.getFilterResonance () / 127.0);
        if (dimensionRegion.isFilterKeyTracking ())
            filter.setCutoffKeyTracking (1);
        return Optional.of (filter);
    }
}
