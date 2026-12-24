// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.gig;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.DetectSettings;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.gig.GigDimension;
import de.mossgrabers.convertwithmoss.file.gig.GigDimensionDefinition;
import de.mossgrabers.convertwithmoss.file.gig.GigDimensionRegion;
import de.mossgrabers.convertwithmoss.file.gig.GigFileWriter;
import de.mossgrabers.convertwithmoss.file.gig.GigInstrument;
import de.mossgrabers.convertwithmoss.file.gig.GigRegion;
import de.mossgrabers.convertwithmoss.file.gig.IGigSampleProvider;
import de.mossgrabers.convertwithmoss.file.riff.InfoRiffChunkId;
import de.mossgrabers.convertwithmoss.file.wav.FormatChunk;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.tools.StringUtils;


/**
 * Creator for GigaSampler/GigaStudio files (*.gig). The zones of a multi-sample are distributed to
 * regions with non-overlapping key ranges. The zones which share a key range are distributed to the
 * dimensions of the region: sample channel (stereo samples), layer (zones which play at the same
 * time), velocity, release trigger and round robin.
 *
 * @author Jürgen Moßgraber
 */
public class GigCreator extends AbstractCreator<GigCreatorUI>
{
    private static final DestinationAudioFormat DESTINATION_FORMAT_16    = new DestinationAudioFormat (new int []
    {
        16
    }, -1, false);
    private static final DestinationAudioFormat DESTINATION_FORMAT_16_24 = new DestinationAudioFormat (new int []
    {
        16,
        24
    }, -1, false);

    /** The filter cutoff of 0..127 is mapped exponentially from this frequency to 20kHz. */
    private static final double                 MIN_CUTOFF_FREQUENCY     = 20;
    /** The default frequency of the pitch LFO of GigaStudio. */
    private static final double                 DEFAULT_LFO_FREQUENCY    = 5.0;


    /**
     * A zone of the multi-sample and its sample.
     *
     * @param zone The zone
     * @param sampleData The sample data of the zone
     * @param channels The number of channels to write, 2 for a mono sample is written as 2
     *            identical channels
     * @param isRelease True if the zone is triggered on release
     * @param velocityLow The lower end of the velocity range
     * @param velocityHigh The upper end of the velocity range
     * @param keySwitch The key-switch which selects the zone, -1 if it always plays
     */
    private record ZoneEntry (ISampleZone zone, ISampleData sampleData, int channels, boolean isRelease, int velocityLow, int velocityHigh, int keySwitch)
    {
        /**
         * Check if the sample has 2 channels.
         *
         * @return True if stereo
         */
        boolean isStereo ()
        {
            return this.channels == 2;
        }


        /**
         * Get the position in the round robin cycle.
         *
         * @return The position (starting with 1), 0 if the zone is not played round robin
         */
        int getRoundRobinPosition ()
        {
            return this.zone.getPlayLogic () == PlayLogic.ROUND_ROBIN ? Math.max (0, this.zone.getSequencePosition ()) : 0;
        }
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public GigCreator (final INotifier notifier)
    {
        super ("GigaStudio", "GIG", notifier, new GigCreatorUI ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsKeySwitches ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public boolean checkProcessingCompatibility (final DetectSettings detectSettings)
    {
        final int bitDepth = detectSettings.reduceBitDepth;
        if (bitDepth <= 0 || bitDepth == 16 || bitDepth == 24 && this.settingsConfiguration.getVersion () >= 3)
            return true;
        this.notifier.log ("IDS_PROCESSING_REDUCE_BIT_DEPTH_NOT_SUPPORTED", Integer.toString (bitDepth), this.settingsConfiguration.getVersion () >= 3 ? "16, 24" : "16");
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final String name = SafeFileNames.create (multisampleSource.getName ());
        this.storeInstruments (destinationFolder, Collections.singletonList (multisampleSource), name);
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        this.storeInstruments (destinationFolder, multisampleSources, libraryName);
    }


    /**
     * Create a GIG file which contains one instrument for each multi-sample.
     *
     * @param destinationFolder The folder in which to create the file
     * @param multisampleSources The multi-samples
     * @param name The name of the file
     * @throws IOException Could not store the file
     */
    private void storeInstruments (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String name) throws IOException
    {
        final int version = this.settingsConfiguration.getVersion ();
        final File gigFile = this.createUniqueFilename (destinationFolder, name, "gig");
        this.notifier.log ("IDS_NOTIFY_STORING", gigFile.getAbsolutePath ());

        // Several zones and instruments might use the same sample, store it only once
        final List<IGigSampleProvider> samples = new ArrayList<> ();
        final Map<ISampleData, Map<Integer, Integer>> sampleIndices = new IdentityHashMap<> ();
        final List<GigInstrument> instruments = new ArrayList<> ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            if (this.isCancelled ())
                return;
            instruments.add (this.createInstrument (multisampleSource, version, samples, sampleIndices));
        }

        final int [] writtenSamples = new int [1];
        final GigFileWriter writer = new GigFileWriter (version);
        writer.write (gigFile, createInfoFields (multisampleSources, name), instruments, samples, () -> {
            this.notifier.log ("IDS_NOTIFY_PROGRESS");
            writtenSamples[0]++;
            if (writtenSamples[0] % 80 == 0)
                this.notifier.log ("IDS_NOTIFY_LINE_FEED");
        }, this::isCancelled);

        this.progress.notifyDone ();
    }


    /**
     * Create the global info fields of the file.
     *
     * @param multisampleSources The multi-samples
     * @param name The name of the file
     * @return The info fields
     */
    private static Map<InfoRiffChunkId, String> createInfoFields (final List<IMultisampleSource> multisampleSources, final String name)
    {
        final Set<String> creators = new LinkedHashSet<> ();
        final Set<String> descriptions = new LinkedHashSet<> ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            final IMetadata metadata = multisampleSource.getMetadata ();
            if (!metadata.getCreator ().isBlank ())
                creators.add (metadata.getCreator ());
            if (!metadata.getDescription ().isBlank ())
                descriptions.add (metadata.getDescription ());
        }

        final Map<InfoRiffChunkId, String> infoFields = new EnumMap<> (InfoRiffChunkId.class);
        infoFields.put (InfoRiffChunkId.INFO_INAM, StringUtils.fixASCII (name));
        infoFields.put (InfoRiffChunkId.INFO_ICMT, StringUtils.fixASCII (String.join ("\n", descriptions)));
        infoFields.put (InfoRiffChunkId.INFO_IENG, StringUtils.fixASCII (String.join (", ", creators)));
        final Date creationDate = multisampleSources.get (0).getMetadata ().getCreationDateTime ();
        infoFields.put (InfoRiffChunkId.INFO_ICRD, new SimpleDateFormat ("yyyy-MM-dd").format (creationDate == null ? new Date () : creationDate));
        infoFields.put (InfoRiffChunkId.INFO_ISFT, "ConvertWithMoss");
        return infoFields;
    }


    /**
     * Create a GIG instrument from a multi-sample.
     *
     * @param multisampleSource The multi-sample
     * @param version The version of the format to write
     * @param samples The samples of the wave pool, new samples are added
     * @param sampleIndices The indices of the samples in the wave pool, new samples are added
     * @return The instrument
     * @throws IOException Could not read the sample information
     */
    private GigInstrument createInstrument (final IMultisampleSource multisampleSource, final int version, final List<IGigSampleProvider> samples, final Map<ISampleData, Map<Integer, Integer>> sampleIndices) throws IOException
    {
        final String instrumentName = multisampleSource.getName ();

        final List<ZoneEntry> entries = new ArrayList<> ();
        int bendRange = 0;
        for (final IGroup group: this.combineSplitStereo (multisampleSource))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final Optional<ISampleData> sampleDataOpt = zone.getSampleData ();
                if (sampleDataOpt.isEmpty ())
                {
                    this.notifier.logError ("IDS_ERR_NO_SAMPLE_DATA", zone.getName ());
                    continue;
                }
                final ISampleData sampleData = sampleDataOpt.get ();
                final int channels = sampleData.getAudioMetadata ().getChannels ();
                if (channels > 2)
                {
                    this.notifier.logError ("IDS_NOTIFY_ERR_MONO", Integer.toString (channels), zone.getName ());
                    continue;
                }

                // Velocity 0 is never played, therefore a range starting at 1 covers 0 as well
                final int velocityLow = zone.getVelocityLow () <= 1 ? 0 : Math.min (zone.getVelocityLow (), 127);
                final int velocityHigh = Math.clamp (zone.getVelocityHigh (), velocityLow, 127);
                // The trigger might be set on the group or the zone
                final boolean isRelease = zone.getTrigger () == TriggerType.RELEASE || group.getTrigger () == TriggerType.RELEASE;
                entries.add (new ZoneEntry (zone, sampleData, channels, isRelease, velocityLow, velocityHigh, group.getKeySwitch ()));
                bendRange = Math.max (bendRange, Math.abs (zone.getBendUp ()));
            }

        matchChannels (entries);

        final Set<String> warnings = new LinkedHashSet<> ();
        final int [] keySwitchRange = getKeySwitchRange (entries, version, warnings);

        // Split the keyboard at all borders of the zones, each part becomes a region
        final TreeSet<Integer> keyBorders = new TreeSet<> ();
        for (final ZoneEntry entry: entries)
        {
            keyBorders.add (Integer.valueOf (Math.clamp (entry.zone ().getKeyLow (), 0, 127)));
            keyBorders.add (Integer.valueOf (Math.clamp (entry.zone ().getKeyHigh (), 0, 127) + 1));
        }

        final Set<ZoneEntry> writtenEntries = Collections.newSetFromMap (new IdentityHashMap<> ());
        final List<GigRegion> regions = new ArrayList<> ();
        final List<Integer> borders = new ArrayList<> (keyBorders);
        for (int i = 0; i + 1 < borders.size (); i++)
        {
            final int keyLow = borders.get (i).intValue ();
            final int keyHigh = borders.get (i + 1).intValue () - 1;
            final List<ZoneEntry> regionEntries = new ArrayList<> ();
            for (final ZoneEntry entry: entries)
                if (entry.zone ().getKeyLow () <= keyLow && entry.zone ().getKeyHigh () >= keyHigh)
                    regionEntries.add (entry);
            if (!regionEntries.isEmpty ())
                regions.add (this.createRegion (keyLow, keyHigh, regionEntries, keySwitchRange, version, writtenEntries, warnings, samples, sampleIndices));
        }

        for (final String warning: warnings)
            this.notifier.logError (warning, instrumentName);
        final int droppedZones = entries.size () - writtenEntries.size ();
        if (droppedZones > 0)
            this.notifier.logError ("IDS_GIG_DROPPED_ZONES", Integer.toString (droppedZones), instrumentName);

        final GigInstrument instrument = new GigInstrument (instrumentName, false, Math.round (bendRange / 100.0f), regions);
        if (keySwitchRange[2] > 0)
            instrument.setKeyswitchRange (keySwitchRange[0], keySwitchRange[0] + keySwitchRange[1] - 1);
        return instrument;
    }


    /**
     * GigaStudio does not support mono and stereo samples on the same keys. Therefore, the mono
     * samples which share keys with a stereo sample are written as stereo samples with 2 identical
     * channels.
     *
     * @param entries All zones of the instrument, the mono ones might be replaced
     */
    private static void matchChannels (final List<ZoneEntry> entries)
    {
        // A replaced zone might share further keys with other mono zones
        boolean hasChanged = true;
        while (hasChanged)
        {
            final boolean [] stereoKeys = new boolean [128];
            for (final ZoneEntry entry: entries)
                if (entry.isStereo ())
                    for (int key = Math.clamp (entry.zone ().getKeyLow (), 0, 127); key <= Math.clamp (entry.zone ().getKeyHigh (), 0, 127); key++)
                        stereoKeys[key] = true;

            hasChanged = false;
            for (int i = 0; i < entries.size (); i++)
            {
                final ZoneEntry entry = entries.get (i);
                if (entry.isStereo ())
                    continue;
                boolean sharesKeys = false;
                for (int key = Math.clamp (entry.zone ().getKeyLow (), 0, 127); key <= Math.clamp (entry.zone ().getKeyHigh (), 0, 127); key++)
                    sharesKeys |= stereoKeys[key];
                if (sharesKeys)
                {
                    entries.set (i, new ZoneEntry (entry.zone (), entry.sampleData (), 2, entry.isRelease (), entry.velocityLow (), entry.velocityHigh (), entry.keySwitch ()));
                    hasChanged = true;
                }
            }
        }
    }


    /**
     * Calculate the key-switch range of the instrument and the number of zones of the key-switch
     * dimension. GigaStudio divides the range equally into the zones. The smallest number of zones
     * is used for which each key-switch is the lowest key of its zone. Before version 3 the number
     * of zones must be a power of 2.
     *
     * @param entries All zones of the instrument
     * @param version The version of the format to write
     * @param warnings Collects the IDs of the warnings to report
     * @return The lowest key of the range, the number of keys and the number of zones, 0 zones if
     *         there are no key-switches
     */
    private static int [] getKeySwitchRange (final List<ZoneEntry> entries, final int version, final Set<String> warnings)
    {
        final TreeSet<Integer> keySwitches = new TreeSet<> ();
        for (final ZoneEntry entry: entries)
            if (entry.keySwitch () >= 0)
                keySwitches.add (Integer.valueOf (Math.min (entry.keySwitch (), 127)));
        if (keySwitches.isEmpty ())
            return new int []
            {
                0,
                0,
                0
            };

        // Leave room for the sample channel and the release trigger dimensions. A single
        // key-switch still needs the dimension, otherwise it would always play
        final int maxZones = 1 << (version >= 3 ? 6 : version == 2 ? 3 : 4);
        final int low = keySwitches.first ().intValue ();
        final int span = keySwitches.last ().intValue () - low + 1;
        for (int zones = Math.max (2, keySwitches.size ()); zones <= maxZones; zones++)
        {
            if (version < 3 && Integer.bitCount (zones) != 1)
                continue;
            for (int keys = Math.max (span, zones); low + keys <= 128; keys++)
                if (isKeySwitchRangeValid (keySwitches, low, keys, zones))
                    return new int []
                    {
                        low,
                        keys,
                        zones
                    };
        }

        // Too many key-switches, the higher ones are not written
        warnings.add ("IDS_GIG_TOO_MANY_KEYSWITCHES");
        return new int []
        {
            Math.min (low, 128 - maxZones),
            maxZones,
            maxZones
        };
    }


    /**
     * Check if each key-switch is the lowest key of its zone of the key-switch dimension.
     *
     * @param keySwitches The key-switches
     * @param low The lowest key of the key-switch range
     * @param keys The number of keys of the key-switch range
     * @param zones The number of zones of the key-switch dimension
     * @return True if valid
     */
    private static boolean isKeySwitchRangeValid (final Set<Integer> keySwitches, final int low, final int keys, final int zones)
    {
        for (final Integer keySwitch: keySwitches)
        {
            final int zone = (keySwitch.intValue () - low) * zones / keys;
            if (getKeySwitch (low, keys, zones, zone) != keySwitch.intValue ())
                return false;
        }
        return true;
    }


    /**
     * Get the key-switch which selects a zone of the key-switch dimension, which is the lowest key
     * of the zone.
     *
     * @param low The lowest key of the key-switch range
     * @param keys The number of keys of the key-switch range
     * @param zones The number of zones of the key-switch dimension
     * @param zone The zone
     * @return The key-switch
     */
    private static int getKeySwitch (final int low, final int keys, final int zones, final int zone)
    {
        return low + (zone * keys + zones - 1) / zones;
    }


    /**
     * Create a region for the given key range from all zones which cover it.
     *
     * @param keyLow The lower end of the key range
     * @param keyHigh The upper end of the key range
     * @param entries The zones which cover the key range
     * @param keySwitchRange The lowest key of the key-switch range, the number of keys and the
     *            number of zones of the key-switch dimension
     * @param version The version of the format to write
     * @param writtenEntries Collects the zones which are written
     * @param warnings Collects the IDs of the warnings to report
     * @param samples The samples of the wave pool, the samples of the written zones are added
     * @param sampleIndices The indices of the samples in the wave pool
     * @return The region
     */
    private GigRegion createRegion (final int keyLow, final int keyHigh, final List<ZoneEntry> entries, final int [] keySwitchRange, final int version, final Set<ZoneEntry> writtenEntries, final Set<String> warnings, final List<IGigSampleProvider> samples, final Map<ISampleData, Map<Integer, Integer>> sampleIndices)
    {
        // Release triggers are not supported by GigaSampler, round robin requires GigaStudio 3
        boolean hasStereo = false;
        boolean hasRelease = false;
        int roundRobins = 1;
        // All key-switch zones are needed if one zone of the key range is selected by a
        // key-switch
        int keySwitches = 1;
        for (final ZoneEntry entry: entries)
        {
            if (entry.keySwitch () >= 0)
                keySwitches = keySwitchRange[2];
            if (entry.isStereo ())
                hasStereo = true;
            if (entry.isRelease ())
                if (version >= 2)
                    hasRelease = true;
                else
                    warnings.add ("IDS_GIG_NO_RELEASE_TRIGGER");
            if (entry.getRoundRobinPosition () > 1)
                if (version >= 3)
                    roundRobins = Math.max (roundRobins, entry.getRoundRobinPosition ());
                else
                    warnings.add ("IDS_GIG_NO_ROUND_ROBIN");
        }

        // Split the velocity range at all borders of the zones
        final TreeSet<Integer> velocityBorders = new TreeSet<> ();
        velocityBorders.add (Integer.valueOf (0));
        velocityBorders.add (Integer.valueOf (128));
        for (final ZoneEntry entry: entries)
        {
            velocityBorders.add (Integer.valueOf (entry.velocityLow ()));
            velocityBorders.add (Integer.valueOf (entry.velocityHigh () + 1));
        }
        List<int []> velocityZones = new ArrayList<> ();
        final List<Integer> borders = new ArrayList<> (velocityBorders);
        for (int i = 0; i + 1 < borders.size (); i++)
            velocityZones.add (new int []
            {
                borders.get (i).intValue (),
                borders.get (i + 1).intValue () - 1
            });

        // The number of layers is the maximum number of zones which play at the same time
        int layers = 1;
        for (int keySwitchZone = 0; keySwitchZone < keySwitches; keySwitchZone++)
        {
            final int keySwitch = keySwitches > 1 ? getKeySwitch (keySwitchRange[0], keySwitchRange[1], keySwitches, keySwitchZone) : -1;
            for (final int [] velocityZone: velocityZones)
                for (int release = 0; release < (hasRelease ? 2 : 1); release++)
                    for (int roundRobin = 0; roundRobin < roundRobins; roundRobin++)
                        layers = Math.max (layers, getActiveZones (entries, velocityZone, release == 1, roundRobin, roundRobins, keySwitch, version).size ());
        }

        // Reduce the dimensions until they fit into the maximum number of dimension regions,
        // the key-switches are never reduced
        final int maxBits = version >= 3 ? 8 : 5;
        final int fixedBits = (hasStereo ? 1 : 0) + (hasRelease ? 1 : 0) + getBits (keySwitches);
        while (fixedBits + getBits (layers) + getBits (velocityZones.size ()) + getBits (roundRobins) > maxBits)
            if (roundRobins > 1)
                roundRobins = 1 << getBits (roundRobins) - 1;
            else if (layers > 1)
                layers = 1 << getBits (layers) - 1;
            else
                velocityZones = mergeVelocityZones (velocityZones);

        // Create the dimension definitions
        final List<GigDimensionDefinition> definitions = new ArrayList<> ();
        int bitPosition = 0;
        if (hasStereo)
            bitPosition = addDefinition (definitions, GigDimension.SAMPLE_CHANNEL, 2, bitPosition);
        if (layers > 1)
            bitPosition = addDefinition (definitions, GigDimension.LAYER, layers, bitPosition);
        if (velocityZones.size () > 1)
            bitPosition = addDefinition (definitions, GigDimension.VELOCITY, velocityZones.size (), bitPosition);
        if (hasRelease)
            bitPosition = addDefinition (definitions, GigDimension.RELEASE_TRIGGER, 2, bitPosition);
        if (roundRobins > 1)
            bitPosition = addDefinition (definitions, GigDimension.ROUND_ROBIN, roundRobins, bitPosition);
        if (keySwitches > 1)
            bitPosition = addDefinition (definitions, GigDimension.KEYBOARD, keySwitches, bitPosition);

        // Create all dimension regions
        final int numDimensionRegions = 1 << bitPosition;
        final List<GigDimensionRegion> dimensionRegions = new ArrayList<> (numDimensionRegions);
        final List<Integer> regionSampleIndices = new ArrayList<> (numDimensionRegions);
        int keyGroup = 0;
        for (int index = 0; index < numDimensionRegions; index++)
        {
            final GigDimensionRegion dimensionRegion = new GigDimensionRegion ();
            int layer = 0;
            int velocityZone = 0;
            boolean isRelease = false;
            int roundRobin = 0;
            int keySwitch = -1;
            boolean isValid = true;
            for (final GigDimensionDefinition definition: definitions)
            {
                final int zone = index >> definition.bitPosition () & (1 << definition.bits ()) - 1;
                // Before version 3 the velocity zones must fill all bits, the unused ones are never
                // reached since the previous zone ends at 127
                if (zone >= definition.zones () && (definition.dimension () != GigDimension.VELOCITY || version >= 3))
                    isValid = false;
                // The upper limits are used since version 3, the zones are equally sized except
                // for the velocity
                final int numZones = definition.zones ();
                final int upperLimit = zone >= numZones ? 127 : (zone + 1) * 128 / numZones - 1;
                switch (definition.dimension ())
                {
                    case LAYER:
                        layer = zone;
                        dimensionRegion.setDimensionUpperLimit (definition.slot (), upperLimit);
                        break;
                    case VELOCITY:
                        velocityZone = Math.min (zone, velocityZones.size () - 1);
                        final int velocityHigh = zone >= velocityZones.size () ? 127 : velocityZones.get (velocityZone)[1];
                        dimensionRegion.setDimensionUpperLimit (definition.slot (), velocityHigh);
                        dimensionRegion.setVelocityUpperLimit (version >= 3 ? 0 : velocityHigh);
                        break;
                    case RELEASE_TRIGGER:
                        isRelease = zone > 0;
                        dimensionRegion.setDimensionUpperLimit (definition.slot (), upperLimit);
                        break;
                    case ROUND_ROBIN:
                        roundRobin = zone;
                        dimensionRegion.setDimensionUpperLimit (definition.slot (), upperLimit);
                        break;
                    case KEYBOARD:
                        keySwitch = getKeySwitch (keySwitchRange[0], keySwitchRange[1], definition.zones (), zone);
                        dimensionRegion.setDimensionUpperLimit (definition.slot (), upperLimit);
                        break;
                    default:
                        dimensionRegion.setDimensionUpperLimit (definition.slot (), upperLimit);
                        break;
                }
            }

            int sampleIndex = GigRegion.NO_SAMPLE;
            if (isValid)
            {
                final List<ZoneEntry> activeZones = getActiveZones (entries, velocityZones.get (velocityZone), isRelease, roundRobin, roundRobins, keySwitch, version);
                if (layer < activeZones.size ())
                {
                    final ZoneEntry entry = activeZones.get (layer);
                    fillDimensionRegion (dimensionRegion, entry.zone ());
                    sampleIndex = this.getSampleIndex (entry, version, samples, sampleIndices);
                    writtenEntries.add (entry);
                    if (keyGroup == 0)
                        keyGroup = Math.max (0, entry.zone ().getExclusiveGroup ());
                }
            }
            dimensionRegions.add (dimensionRegion);
            regionSampleIndices.add (Integer.valueOf (sampleIndex));
        }

        return new GigRegion (keyLow, keyHigh, keyGroup, definitions, dimensionRegions, regionSampleIndices);
    }


    /**
     * Get the index of the sample of the zone in the wave pool. The sample is added to the wave
     * pool when it is used the first time. Only samples of zones which are written are added.
     *
     * @param entry The zone
     * @param version The version of the format to write
     * @param samples The samples of the wave pool
     * @param sampleIndices The indices of the samples in the wave pool
     * @return The index
     */
    private int getSampleIndex (final ZoneEntry entry, final int version, final List<IGigSampleProvider> samples, final Map<ISampleData, Map<Integer, Integer>> sampleIndices)
    {
        // The same sample might be needed with 1 and with 2 channels
        final Map<Integer, Integer> indicesByChannels = sampleIndices.computeIfAbsent (entry.sampleData (), _ -> new HashMap<> ());
        final Integer sampleIndex = indicesByChannels.get (Integer.valueOf (entry.channels ()));
        if (sampleIndex != null)
            return sampleIndex.intValue ();

        final DestinationAudioFormat destinationFormat = version >= 3 ? DESTINATION_FORMAT_16_24 : DESTINATION_FORMAT_16;
        this.logResampling (entry.zone (), destinationFormat);
        final int newIndex = samples.size ();
        indicesByChannels.put (Integer.valueOf (entry.channels ()), Integer.valueOf (newIndex));
        samples.add (new ZoneSampleProvider (entry.zone (), entry.sampleData (), entry.channels (), destinationFormat));
        return newIndex;
    }


    /**
     * Get all zones which play in the given velocity zone.
     *
     * @param entries All zones of the region
     * @param velocityZone The velocity zone (lower and upper end)
     * @param isRelease True to get the zones triggered on release
     * @param roundRobin The position in the round robin cycle (starting with 0)
     * @param roundRobins The number of positions in the round robin cycle
     * @param keySwitch The selected key-switch, zones which are selected by a different key-switch
     *            are not active, zones without a key-switch are always active
     * @param version The version of the format to write
     * @return The zones in their original order
     */
    private static List<ZoneEntry> getActiveZones (final List<ZoneEntry> entries, final int [] velocityZone, final boolean isRelease, final int roundRobin, final int roundRobins, final int keySwitch, final int version)
    {
        final List<ZoneEntry> activeZones = new ArrayList<> ();
        for (final ZoneEntry entry: entries)
        {
            // The velocity zones are split at the borders of all zones, therefore a zone either
            // covers a velocity zone completely or not at all. If velocity zones were merged to
            // save dimension bits, the zones which play at the upper end are used
            if (entry.velocityLow () > velocityZone[1] || entry.velocityHigh () < velocityZone[1] || entry.isRelease () != isRelease)
                continue;
            if (entry.keySwitch () >= 0 && entry.keySwitch () != keySwitch)
                continue;
            // Zones which are not played round robin play in all positions, if round robin is not
            // supported only the first position is used
            final int position = entry.getRoundRobinPosition ();
            if (position > 0 && (version >= 3 ? (position - 1) % roundRobins != roundRobin : position > 1))
                continue;
            activeZones.add (entry);
        }
        return activeZones;
    }


    /**
     * Halves the number of velocity zones by merging neighboring zones.
     *
     * @param velocityZones The velocity zones
     * @return The merged zones
     */
    private static List<int []> mergeVelocityZones (final List<int []> velocityZones)
    {
        final List<int []> merged = new ArrayList<> ();
        for (int i = 0; i < velocityZones.size (); i += 2)
        {
            final int [] zone = velocityZones.get (i);
            final int high = i + 1 < velocityZones.size () ? velocityZones.get (i + 1)[1] : zone[1];
            merged.add (new int []
            {
                zone[0],
                high
            });
        }
        return merged;
    }


    /**
     * Add a dimension definition.
     *
     * @param definitions Where to add the definition
     * @param dimension The dimension
     * @param zones The number of zones
     * @param bitPosition The bit position of the dimension
     * @return The bit position of the next dimension
     */
    private static int addDefinition (final List<GigDimensionDefinition> definitions, final GigDimension dimension, final int zones, final int bitPosition)
    {
        final int bits = getBits (zones);
        definitions.add (new GigDimensionDefinition (definitions.size (), dimension, bits, zones, bitPosition));
        return bitPosition + bits;
    }


    /**
     * Calculates the number of bits required for the given number of zones.
     *
     * @param zones The number of zones
     * @return The number of bits, 0 for 1 zone
     */
    private static int getBits (final int zones)
    {
        return zones <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros (zones - 1);
    }


    /**
     * Set the parameters of a dimension region from a sample zone.
     *
     * @param dimensionRegion The dimension region to fill
     * @param zone The sample zone
     */
    private static void fillDimensionRegion (final GigDimensionRegion dimensionRegion, final ISampleZone zone)
    {
        dimensionRegion.setUnityNote (zone.getKeyRoot () < 0 ? 60 : zone.getKeyRoot ());
        dimensionRegion.setFineTune ((int) Math.round (zone.getTuning () * 100.0));
        dimensionRegion.setGainDecibels (zone.getGain ());
        final double panning = Math.clamp (zone.getPanning (), -1, 1);
        dimensionRegion.setPan ((int) Math.round (panning < 0 ? panning * 64 : panning * 63));
        dimensionRegion.setPitchTrack (zone.getKeyTracking () >= 0.5);
        if (zone.getStart () > 0)
            dimensionRegion.setSampleStartOffset (zone.getStart ());

        final List<ISampleLoop> loops = zone.getLoops ();
        if (!loops.isEmpty ())
        {
            final ISampleLoop loop = loops.get (0);
            if (loop.getStart () >= 0 && loop.getEnd () > loop.getStart ())
                dimensionRegion.setLoop (loop.getStart (), loop.getEnd () - loop.getStart () + 1);
        }

        dimensionRegion.setVelocitySensitivity (Math.clamp (zone.getAmplitudeVelocityModulator ().getDepth (), 0, 1));

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        final double startLevel = envelope.getStartLevel ();
        final double attack = envelope.getAttackTime ();
        final double decay = envelope.getDecayTime ();
        final double sustain = envelope.getSustainLevel ();
        final double release = envelope.getReleaseTime ();
        dimensionRegion.setEG1 (startLevel < 0 ? 0 : startLevel, attack < 0 ? 0 : attack, decay < 0 ? 0.005 : decay, sustain < 0 ? 1 : sustain, release < 0 ? 0.3 : release);

        // The pitch envelope of GigaStudio starts at its depth and returns to the original pitch,
        // which can only be represented if the source envelope starts at its maximum
        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        final IEnvelope pitchEnvelope = pitchModulator.getSource ();
        if (pitchModulator.getDepth () != 0 && pitchEnvelope.getStartLevel () >= 0.5)
        {
            final double pitchDecay = Math.max (0, pitchEnvelope.getAttackTime ()) + Math.max (0, pitchEnvelope.getHoldTime ()) + Math.max (0, pitchEnvelope.getDecayTime ());
            dimensionRegion.setEG3 (pitchDecay, (int) Math.round (pitchModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH));
        }

        final ILfoModulator pitchLfoModulator = zone.getPitchLfoModulator ();
        final int internalDepth = (int) Math.round (pitchLfoModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH);
        final int modWheelDepth = (int) Math.round (pitchLfoModulator.getDepthModWheelModulator ().getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH);
        final double rate = pitchLfoModulator.getSource ().getRate ();
        dimensionRegion.setLFO3 (rate > 0 ? rate : DEFAULT_LFO_FREQUENCY, internalDepth, modWheelDepth);

        final Optional<IFilter> filterOpt = zone.getFilter ();
        if (filterOpt.isPresent ())
        {
            final IFilter filter = filterOpt.get ();
            final int type = switch (filter.getType ())
            {
                case HIGH_PASS -> 0x02;
                case BAND_PASS -> 0x01;
                case BAND_REJECTION -> 0x03;
                // More than 2 poles is the 'turbo' low-pass
                default -> filter.getPoles () > 2 ? 0xFF : 0x00;
            };
            final double cutoff = Math.clamp (filter.getCutoff (), MIN_CUTOFF_FREQUENCY, IFilter.MAX_FREQUENCY);
            final int cutoffValue = (int) Math.round (127.0 * Math.log (cutoff / MIN_CUTOFF_FREQUENCY) / Math.log (IFilter.MAX_FREQUENCY / MIN_CUTOFF_FREQUENCY));
            dimensionRegion.setFilter (type, cutoffValue, (int) Math.round (Math.clamp (filter.getResonance (), 0, 1) * 127), filter.getCutoffKeyTracking () >= 0.5);
        }
    }


    /**
     * Provides the sample of a zone for the wave pool.
     */
    private static class ZoneSampleProvider implements IGigSampleProvider
    {
        private final ISampleZone            zone;
        private final ISampleData            sampleData;
        private final int                    channels;
        private final DestinationAudioFormat destinationFormat;


        /**
         * Constructor.
         *
         * @param zone The first zone which uses the sample
         * @param sampleData The sample data
         * @param channels The number of channels to write
         * @param destinationFormat The audio format to convert the sample to
         */
        ZoneSampleProvider (final ISampleZone zone, final ISampleData sampleData, final int channels, final DestinationAudioFormat destinationFormat)
        {
            this.zone = zone;
            this.sampleData = sampleData;
            this.channels = channels;
            this.destinationFormat = destinationFormat;
        }


        /** {@inheritDoc} */
        @Override
        public String getName ()
        {
            return StringUtils.fixASCII (this.zone.getName ());
        }


        /** {@inheritDoc} */
        @Override
        public int getChannels ()
        {
            return this.channels;
        }


        /** {@inheritDoc} */
        @Override
        public int getUnityNote ()
        {
            return this.zone.getKeyRoot () < 0 ? 60 : this.zone.getKeyRoot ();
        }


        /** {@inheritDoc} */
        @Override
        public Optional<ISampleLoop> getLoop ()
        {
            final List<ISampleLoop> loops = this.zone.getLoops ();
            return loops.isEmpty () ? Optional.empty () : Optional.of (loops.get (0));
        }


        /** {@inheritDoc} */
        @Override
        public WaveFile readWaveFile () throws IOException
        {
            final WaveFile waveFile = AudioFileUtils.convertToWav (this.sampleData, this.destinationFormat);
            final FormatChunk formatChunk = waveFile.getFormatChunk ();
            if (this.channels != 2 || formatChunk.getNumberOfChannels () != 1)
                return waveFile;

            // Write the mono sample on both channels
            final byte [] mono = waveFile.getDataChunk ().getData ();
            final int bitsPerSample = formatChunk.getSignificantBitsPerSample ();
            final int frameSize = bitsPerSample / 8;
            final int numFrames = mono.length / frameSize;
            final byte [] stereo = new byte [2 * numFrames * frameSize];
            for (int i = 0; i < numFrames; i++)
            {
                System.arraycopy (mono, i * frameSize, stereo, 2 * i * frameSize, frameSize);
                System.arraycopy (mono, i * frameSize, stereo, (2 * i + 1) * frameSize, frameSize);
            }
            return new WaveFile (2, formatChunk.getSampleRate (), bitsPerSample, stereo);
        }
    }
}
