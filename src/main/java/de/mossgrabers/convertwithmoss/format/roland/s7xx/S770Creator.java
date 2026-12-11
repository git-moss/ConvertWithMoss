// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.roland.s7xx;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.settings.ShortNameSettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.convertwithmoss.format.roland.RolandTimeTable;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770ImageWriter.Envelope;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770ImageWriter.Partial;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770ImageWriter.Patch;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770ImageWriter.Performance;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770ImageWriter.Sample;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770ImageWriter.SampleSlot;


/**
 * Creator for Roland S-7xx CD-ROM / hard-disk images (.iso). Each multi-sample becomes a patch. The
 * keyboard of a patch is split into partials, one for each key range with a different set of zones.
 * The up to 4 sample slots of a partial hold the velocity layers, a stereo zone uses 2 slots (the
 * left and right channel, panned hard left and right). Each patch is also added as a performance,
 * since the S-760 lists the performances of a disk for loading.
 *
 * @author Jürgen Moßgraber
 */
public class S770Creator extends AbstractCreator<ShortNameSettingsUI>
{
    private static final int                    LOWEST_KEY            = 21;
    private static final int                    HIGHEST_KEY           = 108;
    private static final int                    MAX_SAMPLE_RATE       = 48000;
    /**
     * All names start with a 3 character group followed by a colon (e.g. 'PNO:Piano p/f'). The
     * sampler always displays the 4th character as the separator, therefore it must be written.
     */
    private static final int                    GROUP_LENGTH          = 3;
    private static final int                    NAME_PART_LENGTH      = S770ImageWriter.NAME_LENGTH - GROUP_LENGTH - 1;
    /** The group of a patch without a known category. */
    private static final String                 DEFAULT_GROUP         = "---";
    /** The group of performances, as used for the multi sets on the Roland CD-ROMs. */
    private static final String                 PERFORMANCE_GROUP     = "MLT";
    private static final int []                 SAMPLE_RATES          =
    {
        48000,
        44100,
        24000,
        22050
    };

    private static final DestinationAudioFormat S7XX_FORMAT           = new DestinationAudioFormat (new int []
    {
        16
    }, MAX_SAMPLE_RATE, false);

    /** The S-7xx keeps a few frames of the release loop behind the end point of the sample. */
    private static final int                    GUARD_FRAMES          = 8;
    /** Loop mode 'One-shot'. */
    private static final int                    LOOP_MODE_ONE_SHOT    = 2;

    /** The LFO rates (Hz) measured on an XV-5080, see the detector. */
    private static final int []                 LFO_RATE_VALUES       =
    {
        0,
        30,
        40,
        50,
        60,
        70,
        80,
        90,
        100,
        110,
        127
    };
    private static final double []              LFO_RATE_HERTZ        =
    {
        0.0137,
        0.076,
        0.136,
        0.243,
        0.429,
        0.758,
        1.397,
        2.503,
        4.19,
        8.2,
        12.64
    };
    private static final double                 LFO_PITCH_RANGE       = 1800.0;
    /**
     * The pitch modulation of the modulation wheel at a depth of 63 in cents. Measured: a depth of
     * 30 matches a vibrato of 57 cents (on an SP-700 and XV-5080). The SP-700 displays a third of
     * the value, e.g. +10 for 30, which is also the usual vibrato depth on the Roland CD-ROMs.
     */
    private static final double                 MOD_WHEEL_PITCH_RANGE = 120.0;
    /**
     * The envelopes run twice as long as the time table. Measured: a release of 88 (2.1s in the
     * table) lasts about 4 seconds on an SP-700 and XV-5080.
     */
    private static final double                 ENVELOPE_TIME_FACTOR  = 2.0;
    /** The group of the disk name, as on disks formatted by an S-760. */
    private static final String                 DISK_GROUP            = "ID0";
    private static final double                 MIN_AMPLITUDE_FACTOR  = 0.001;

    private static final Map<String, String>    CATEGORIES            = new HashMap<> ();
    static
    {
        CATEGORIES.put (TagDetector.CATEGORY_BRASS, "BRS");
        CATEGORIES.put (TagDetector.CATEGORY_BASS, "BS ");
        CATEGORIES.put (TagDetector.CATEGORY_DRUM, "DRM");
        CATEGORIES.put (TagDetector.CATEGORY_FX, "FX ");
        CATEGORIES.put (TagDetector.CATEGORY_GUITAR, "GTR");
        CATEGORIES.put (TagDetector.CATEGORY_PIANO, "PNO");
        CATEGORIES.put (TagDetector.CATEGORY_PERCUSSION, "PRC");
        CATEGORIES.put (TagDetector.CATEGORY_STRINGS, "STR");
        CATEGORIES.put (TagDetector.CATEGORY_SYNTH, "SYN");
        CATEGORIES.put (TagDetector.CATEGORY_VOCAL, "VOX");
    }


    /**
     * Counts the key ranges of a multi-sample which needed to be reduced to fit into the 4 sample
     * slots of a partial.
     */
    private static class ReductionCounter
    {
        /** The number of key ranges whose lowest velocity layers were removed. */
        int numRemovedLayers;
        /** The number of key ranges whose stereo samples were mixed down to mono. */
        int numMixedToMono;
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public S770Creator (final INotifier notifier)
    {
        super ("Roland S-7xx", "S7xx", notifier, new ShortNameSettingsUI ("S7xx"));
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.writeImage (destinationFolder, List.of (multisampleSource), multisampleSource.getName (), null);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        if (!multisampleSources.isEmpty ())
            this.writeImage (destinationFolder, multisampleSources, libraryName, null);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformance (final File destinationFolder, final IPerformanceSource performanceSource) throws IOException
    {
        this.createPerformanceLibrary (destinationFolder, List.of (performanceSource), performanceSource.getName ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformanceLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPerformanceLibrary (final File destinationFolder, final List<IPerformanceSource> performanceSources, final String libraryName) throws IOException
    {
        // Instruments which are used by several performances are only stored once
        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        final Set<IMultisampleSource> added = Collections.newSetFromMap (new IdentityHashMap<> ());
        for (final IPerformanceSource performanceSource: performanceSources)
            for (final IInstrumentSource instrumentSource: performanceSource.getInstruments ())
                if (added.add (instrumentSource.getMultisampleSource ()))
                    multisampleSources.add (instrumentSource.getMultisampleSource ());
        if (!multisampleSources.isEmpty ())
            this.writeImage (destinationFolder, multisampleSources, libraryName, performanceSources);
    }


    /**
     * Write the image file.
     *
     * @param destinationFolder The folder in which to create the image
     * @param multisampleSources The multi-samples to store as patches
     * @param name The name of the image
     * @param performanceSources The performances to store or null to add a performance for each
     *            patch
     * @throws IOException Could not write the image
     */
    private void writeImage (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String name, final List<IPerformanceSource> performanceSources) throws IOException
    {
        final S770ImageWriter image = new S770ImageWriter ();
        image.setDiskName (createName (DISK_GROUP, name));
        final Map<Object, Integer> sampleIndicesByContent = new HashMap<> ();
        final Set<String> usedSampleNames = new HashSet<> ();
        final Map<IMultisampleSource, Integer> patchIndices = new IdentityHashMap<> ();
        final Map<IMultisampleSource, String> patchNames = new IdentityHashMap<> ();
        for (int i = 0; i < multisampleSources.size (); i++)
        {
            if (this.isCancelled ())
                return;

            final IMultisampleSource multisampleSource = multisampleSources.get (i);
            final S770ImageWriter.Mark mark = image.mark ();
            final String patchName = this.createPatchName (multisampleSource);
            final boolean hasPatchSlot = image.getNumPatches () < S770ImageWriter.MAX_PATCHES;
            final Optional<Patch> patch = hasPatchSlot ? this.createPatch (image, multisampleSource, patchName, sampleIndicesByContent, usedSampleNames) : Optional.empty ();

            // Stop if the image is full: the multi-sample which does not fit is removed completely
            // and the remaining sources are not converted
            if (!hasPatchSlot || image.isFull ())
            {
                for (final String sampleName: image.rollback (mark))
                    usedSampleNames.remove (sampleName);
                sampleIndicesByContent.values ().removeIf (sampleIndex -> sampleIndex.intValue () >= mark.numSamples ());
                final List<String> remainingNames = new ArrayList<> ();
                for (int j = i; j < multisampleSources.size (); j++)
                    remainingNames.add (multisampleSources.get (j).getName ());
                this.notifier.logError ("IDS_S7XX_IMAGE_FULL", Integer.toString (remainingNames.size ()), String.join (", ", remainingNames));
                break;
            }

            if (patch.isEmpty ())
                continue;
            final int patchIndex = image.addPatch (patch.get ());
            patchIndices.put (multisampleSource, Integer.valueOf (patchIndex));
            patchNames.put (multisampleSource, patchName);
        }

        if (image.getNumPatches () == 0)
        {
            this.notifier.logError ("IDS_S7XX_NO_PATCHES", name);
            return;
        }
        if (this.isCancelled ())
            return;

        if (performanceSources == null)
        {
            // Each patch is offered as a performance which plays the patch on MIDI channel 1
            for (final IMultisampleSource multisampleSource: multisampleSources)
            {
                final Integer patchIndex = patchIndices.get (multisampleSource);
                if (patchIndex == null)
                    continue;
                final Performance performance = new Performance ();
                performance.name = patchNames.get (multisampleSource);
                performance.patches[0] = patchIndex.intValue ();
                if (image.addPerformance (performance) < 0)
                {
                    this.notifier.logError ("IDS_S7XX_TOO_MANY_PERFORMANCES", performance.name);
                    break;
                }
            }
        }
        else
            for (final IPerformanceSource performanceSource: performanceSources)
                if (image.addPerformance (createPerformance (performanceSource, patchIndices)) < 0)
                {
                    this.notifier.logError ("IDS_S7XX_TOO_MANY_PERFORMANCES", performanceSource.getName ());
                    break;
                }

        final File outputFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (name), "iso");
        this.notifier.log ("IDS_NOTIFY_STORING", outputFile.getAbsolutePath ());
        image.write (outputFile);
        this.progress.notifyDone ();
    }


    /**
     * Create a performance from a performance source.
     *
     * @param performanceSource The performance source
     * @param patchIndices The indices of the written patches
     * @return The performance
     */
    private static Performance createPerformance (final IPerformanceSource performanceSource, final Map<IMultisampleSource, Integer> patchIndices)
    {
        final Performance performance = new Performance ();
        performance.name = createName (PERFORMANCE_GROUP, performanceSource.getName ());

        // Only parts which play a patch are enabled
        Arrays.fill (performance.midiChannels, -1);
        int part = 0;
        for (final IInstrumentSource instrumentSource: performanceSource.getInstruments ())
        {
            if (part >= S770ImageWriter.NUM_PARTS)
                break;
            final Integer patchIndex = patchIndices.get (instrumentSource.getMultisampleSource ());
            if (patchIndex == null)
                continue;
            performance.patches[part] = patchIndex.intValue ();
            final int midiChannel = instrumentSource.getMidiChannel ();
            performance.midiChannels[part] = midiChannel >= 0 && midiChannel < 16 ? midiChannel : -1;
            performance.levels[part] = (int) Math.round (Math.clamp (MathUtils.dBToDouble (instrumentSource.getGain ()), 0, 1) * 127);
            performance.pannings[part] = (int) Math.round (instrumentSource.getPanning () * 32);
            performance.keysLow[part] = instrumentSource.getClipKeyLow ();
            performance.keysHigh[part] = instrumentSource.getClipKeyHigh ();
            part++;
        }
        return performance;
    }


    /**
     * Create the name of a patch. A known category is put in front of the name separated by a
     * colon, e.g. 'STR:Violins', like the Roland libraries do. Without a known category the group
     * is '---'.
     *
     * @param multisampleSource The multi-sample source
     * @return The name
     */
    private String createPatchName (final IMultisampleSource multisampleSource)
    {
        final String name = multisampleSource.getName ();
        final String patchName = this.settingsConfiguration.isShortenName () ? createShortName (name) : name;
        final String category = CATEGORIES.get (multisampleSource.getMetadata ().getCategory ());
        return createName (category == null ? DEFAULT_GROUP : category, patchName);
    }


    /**
     * Create a name in the format of the S-7xx: a group of 3 characters, a colon and the name with
     * up to 12 characters. A name which already has this format (e.g. read from an S-7xx image)
     * keeps its group.
     *
     * @param group The group of 3 characters
     * @param name The name
     * @return The S-7xx name
     */
    private static String createName (final String group, final String name)
    {
        final String trimmedName = name.trim ();
        if (hasGroup (trimmedName))
            return trimmedName.length () > S770ImageWriter.NAME_LENGTH ? trimmedName.substring (0, S770ImageWriter.NAME_LENGTH) : trimmedName;
        return group + ":" + (trimmedName.length () > NAME_PART_LENGTH ? trimmedName.substring (0, NAME_PART_LENGTH) : trimmedName);
    }


    /**
     * Check if a name starts with a group, e.g. 'PNO:'.
     *
     * @param name The name to check
     * @return True if the 4th character is a colon
     */
    private static boolean hasGroup (final String name)
    {
        return name.length () > GROUP_LENGTH && name.charAt (GROUP_LENGTH) == ':';
    }


    /**
     * Create a patch and its partials and samples.
     *
     * @param image The image to add the partials and samples to
     * @param multisampleSource The multi-sample source
     * @param patchName The name of the patch
     * @param sampleIndicesByContent Already added samples
     * @param usedSampleNames The names of the already added samples
     * @return The patch, empty if no zone could be added or if the image is full
     * @throws IOException Could not convert the sample data
     */
    private Optional<Patch> createPatch (final S770ImageWriter image, final IMultisampleSource multisampleSource, final String patchName, final Map<Object, Integer> sampleIndicesByContent, final Set<String> usedSampleNames) throws IOException
    {
        this.prepareSampleRates (multisampleSource);

        final List<ISampleZone> zones = new ArrayList<> ();
        int numZonesOutOfRange = 0;
        for (final IGroup group: multisampleSource.getNonEmptyGroups (true))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (zone.getKeyHigh () < LOWEST_KEY || zone.getKeyLow () > HIGHEST_KEY)
                    numZonesOutOfRange++;
                else
                    zones.add (zone);
            }

        // Each key range with a different set of zones becomes a partial
        final Patch patch = new Patch ();
        patch.name = patchName;
        final Map<List<ISampleZone>, Integer> partialsByZones = new HashMap<> ();
        final ReductionCounter reductions = new ReductionCounter ();
        boolean hasPartial = false;
        for (int key = LOWEST_KEY; key <= HIGHEST_KEY; key++)
        {
            final List<ISampleZone> keyZones = new ArrayList<> ();
            for (final ISampleZone zone: zones)
                if (zone.getKeyLow () <= key && zone.getKeyHigh () >= key)
                    keyZones.add (zone);
            if (keyZones.isEmpty ())
                continue;

            Integer partialIndex = partialsByZones.get (keyZones);
            if (partialIndex == null)
            {
                partialIndex = Integer.valueOf (this.createPartial (image, patchName.substring (0, GROUP_LENGTH), keyZones, sampleIndicesByContent, usedSampleNames, reductions));
                if (image.isFull ())
                    return Optional.empty ();
                partialsByZones.put (keyZones, partialIndex);
            }
            patch.keyPartials[key - LOWEST_KEY] = partialIndex.intValue ();
            if (partialIndex.intValue () >= 0)
                hasPartial = true;
        }

        // Report the reductions once for the whole multi-sample
        final String sourceName = multisampleSource.getName ();
        if (numZonesOutOfRange > 0)
            this.notifier.logError ("IDS_S7XX_ZONES_OUT_OF_RANGE", Integer.toString (numZonesOutOfRange), sourceName);
        if (reductions.numRemovedLayers > 0)
            this.notifier.logError ("IDS_S7XX_TOO_MANY_LAYERS", Integer.toString (reductions.numRemovedLayers), sourceName);
        if (reductions.numMixedToMono > 0)
            this.notifier.log ("IDS_S7XX_MIXED_TO_MONO", Integer.toString (reductions.numMixedToMono), sourceName);

        if (!hasPartial)
        {
            this.notifier.logError ("IDS_S7XX_NO_ZONES", sourceName);
            return Optional.empty ();
        }

        patch.isMonophonic = multisampleSource.getPolyphony () == 1;
        final ISampleZone firstZone = zones.get (0);
        patch.bendUp = Math.round (Math.abs (firstZone.getBendUp ()) / 100.0f);
        patch.bendDown = Math.round (Math.abs (firstZone.getBendDown ()) / 100.0f);
        patch.modWheelPitchDepth = toPitchDepth (firstZone.getPitchLfoModulator ().getDepthModWheelModulator ().getDepth (), MOD_WHEEL_PITCH_RANGE);
        patch.modWheelAmplitudeDepth = toTremoloDepth (firstZone.getAmplitudeLfoModulator ().getDepthModWheelModulator ().getDepth ());
        final Optional<IFilter> filter = firstZone.getFilter ();
        if (filter.isPresent ())
            patch.modWheelFilterDepth = toDepth (filter.get ().getCutoffLfoModulator ().getDepthModWheelModulator ().getDepth ());
        return Optional.of (patch);
    }


    /**
     * The S-7xx plays 48, 44.1, 24 and 22.05kHz. Sample with a higher rate are down-sampled to
     * 48kHz, if any other rate is used, all samples are converted to 48kHz.
     *
     * @param multisampleSource The multi-sample source
     * @throws IOException Could not convert the sample data
     */
    private void prepareSampleRates (final IMultisampleSource multisampleSource) throws IOException
    {
        this.recalculateAllSamplePositions (multisampleSource, MAX_SAMPLE_RATE, true);
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final Optional<ISampleData> sampleData = zone.getSampleData ();
                if (sampleData.isPresent () && getFrequencyIndex (sampleData.get ().getAudioMetadata ().getSampleRate ()) < 0)
                {
                    this.recalculateSamplePositions (multisampleSource, MAX_SAMPLE_RATE);
                    return;
                }
            }
    }


    /**
     * Create a partial for the zones of a key range.
     *
     * @param image The image to add the partial and its samples to
     * @param group The group of the patch, used for the names of the partial and its samples
     * @param zones The zones of the key range
     * @param sampleIndicesByContent Already added samples
     * @param usedSampleNames The names of the already added samples
     * @param reductions Counts the key ranges which needed to be reduced to fit into a partial
     * @return The index of the partial or -1 if it could not be created (e.g. the image is full)
     * @throws IOException Could not convert the sample data
     */
    private int createPartial (final S770ImageWriter image, final String group, final List<ISampleZone> zones, final Map<Object, Integer> sampleIndicesByContent, final Set<String> usedSampleNames, final ReductionCounter reductions) throws IOException
    {
        final List<ISampleZone> layers = new ArrayList<> (zones);
        layers.sort (Comparator.comparingInt (ISampleZone::getVelocityLow));

        // Only 4 sample slots are available: mix stereo samples to mono if there are too many,
        // drop the lowest velocity layers if there are still too many
        int numSlots = 0;
        for (final ISampleZone zone: layers)
            numSlots += getNumberOfChannels (zone) == 2 ? 2 : 1;
        final boolean mixToMono = numSlots > S770ImageWriter.NUM_SAMPLE_SLOTS;
        final int lowestVelocity = layers.get (0).getVelocityLow ();
        if (layers.size () > S770ImageWriter.NUM_SAMPLE_SLOTS)
        {
            reductions.numRemovedLayers++;
            while (layers.size () > S770ImageWriter.NUM_SAMPLE_SLOTS)
                layers.remove (0);
        }
        else if (mixToMono)
            reductions.numMixedToMono++;

        final Partial partial = new Partial ();
        partial.name = createName (group, layers.get (0).getName ());
        for (final ISampleZone zone: layers)
        {
            final boolean isStereo = !mixToMono && getNumberOfChannels (zone) == 2;
            for (int channel = isStereo ? 0 : -1; channel < (isStereo ? 2 : 0); channel++)
            {
                final int sampleIndex = this.addSample (image, group, zone, channel, sampleIndicesByContent, usedSampleNames);
                if (sampleIndex < 0)
                {
                    if (image.isFull ())
                        return -1;
                    continue;
                }
                final SampleSlot slot = createSampleSlot (zone, sampleIndex);
                // The 2 mono halves of a stereo zone are hard-panned to re-create the stereo image
                if (isStereo)
                    slot.pan = channel == 0 ? -32 : 32;
                partial.slots.add (slot);
            }
        }
        if (partial.slots.isEmpty ())
            return -1;
        // The lowest remaining layer also covers the velocities of the removed layers
        partial.slots.get (0).velocityLow = Math.min (partial.slots.get (0).velocityLow, lowestVelocity);

        final ISampleZone firstZone = layers.get (0);
        fillAmplitude (partial, firstZone);
        fillFilter (partial, firstZone);
        fillLfo (partial, firstZone);

        return image.addPartial (partial);
    }


    /**
     * Create the sample slot of a partial for a zone.
     *
     * @param zone The zone
     * @param sampleIndex The index of the sample
     * @return The slot
     */
    private static SampleSlot createSampleSlot (final ISampleZone zone, final int sampleIndex)
    {
        final SampleSlot slot = new SampleSlot ();
        slot.sampleIndex = sampleIndex;
        slot.pitchKeyFollow = (int) Math.round (Math.clamp (zone.getKeyTracking (), 0, 1) * 8);
        slot.level = (int) Math.round (Math.clamp (MathUtils.dBToDouble (zone.getGain ()), 0, 1) * 127);
        slot.pan = (int) Math.round (Math.clamp (zone.getPanning (), -1, 1) * 32);
        final double tuning = zone.getTuning ();
        slot.coarseTune = (int) Math.round (tuning);
        slot.fineTune = (int) Math.round ((tuning - slot.coarseTune) * 100);
        slot.velocityLow = zone.getVelocityLow ();
        slot.velocityFadeLow = zone.getVelocityCrossfadeLow ();
        slot.velocityHigh = zone.getVelocityHigh ();
        slot.velocityFadeHigh = zone.getVelocityCrossfadeHigh ();
        return slot;
    }


    /**
     * Add the sample of a zone to the image. Identical samples are only added once.
     *
     * @param image The image
     * @param group The group of the patch, used for the name of the sample
     * @param zone The zone
     * @param channel The channel to add (0 = left, 1 = right) or -1 to add a mono sample (a stereo
     *            sample is mixed to mono)
     * @param sampleIndicesByContent Already added samples
     * @param usedSampleNames The names of the already added samples
     * @return The index of the sample or -1 if it could not be added (e.g. the image is full)
     * @throws IOException Could not convert the sample data
     */
    private int addSample (final S770ImageWriter image, final String group, final ISampleZone zone, final int channel, final Map<Object, Integer> sampleIndicesByContent, final Set<String> usedSampleNames) throws IOException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
        {
            this.notifier.logError (IDS_NOTIFY_ERR_MISSING_SAMPLE_DATA, zone.getName ());
            return -1;
        }

        this.logResampling (zone, S7XX_FORMAT);
        final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData.get (), S7XX_FORMAT);
        final int numChannels = waveFile.getFormatChunk ().getNumberOfChannels ();
        if (numChannels > 2)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_MONO", Integer.toString (numChannels), zone.getName ());
            return -1;
        }
        final int frequencyIndex = getFrequencyIndex (waveFile.getFormatChunk ().getSampleRate ());
        final byte [] pcm = extractChannel (waveFile.getDataChunk ().getData (), numChannels, channel);
        final int numFrames = pcm.length / 2;
        if (numFrames == 0 || frequencyIndex < 0)
            return -1;

        final Sample sample = new Sample ();
        sample.frequencyIndex = frequencyIndex;
        sample.originalKey = Math.clamp (zone.getKeyRoot () < 0 ? zone.getKeyLow () : zone.getKeyRoot (), 0, 127);
        // The stop is inclusive
        sample.end = Math.clamp (zone.getStop () > 0 ? zone.getStop () : numFrames - 1, 1, numFrames - 1);
        sample.start = Math.clamp (zone.getStart (), 0, sample.end - 1);
        setLoop (sample, zone);

        // Re-use an already added sample with identical content and parameters, e.g. when the same
        // sample is mapped to several key ranges or velocity layers
        final Object contentKey = List.of (ByteBuffer.wrap (pcm), Integer.valueOf (frequencyIndex), Integer.valueOf (sample.originalKey), Integer.valueOf (sample.start), Integer.valueOf (sample.end), Integer.valueOf (sample.loopStart), Integer.valueOf (sample.loopEnd), Integer.valueOf (sample.loopMode));
        final Integer existingIndex = sampleIndicesByContent.get (contentKey);
        if (existingIndex != null)
            return existingIndex.intValue ();

        // Keep some frames behind the end point for the release loop
        final int paddedFrames = Math.max (numFrames, sample.end + 1 + GUARD_FRAMES);
        sample.data = new byte [paddedFrames * 2];
        System.arraycopy (pcm, 0, sample.data, 0, pcm.length);
        final String suffix = channel < 0 ? "" : channel == 0 ? "-L" : "-R";
        sample.name = createUniqueSampleName (group, zone.getName (), suffix, usedSampleNames);

        final int sampleIndex = image.addSample (sample);
        if (sampleIndex >= 0)
                sampleIndicesByContent.put (contentKey, Integer.valueOf (sampleIndex));
        return sampleIndex;
    }


    /**
     * Set the loop mode and the sustain loop of a sample.
     *
     * @param sample The sample
     * @param zone The zone from which to get the loop
     */
    private static void setLoop (final Sample sample, final ISampleZone zone)
    {
        final List<ISampleLoop> loops = zone.getLoops ();
        if (!zone.isOneShot () && !loops.isEmpty ())
        {
            final ISampleLoop loop = loops.get (0);
            final int loopStart = Math.clamp (loop.getStart (), sample.start, sample.end);
            final int loopEnd = Math.clamp (loop.getEnd (), sample.start, sample.end);
            if (loopEnd > loopStart)
            {
                sample.loopStart = loopStart;
                sample.loopEnd = loopEnd;
                // 0 = Forward, 1 = Forward + Release, 4 = Alternate, 6 = Reverse
                final LoopType type = loop.getType ();
                if (type == LoopType.ALTERNATING)
                    sample.loopMode = 4;
                else if (type == LoopType.BACKWARDS)
                    sample.loopMode = 6;
                else
                    sample.loopMode = loop.isLoopUntilRelease () ? 1 : 0;
                return;
            }
        }

        // A one-shot is not looped. Like on the Roland disks the sustain loop is placed in front of
        // the release loop at the end of the sample
        sample.loopMode = LOOP_MODE_ONE_SHOT;
        sample.loopStart = Math.max (sample.start, sample.end - 18);
        sample.loopEnd = Math.max (sample.start, sample.end - 14);
    }


    /**
     * Fill the TVA section of a partial from a zone.
     *
     * @param partial The partial
     * @param zone The zone
     */
    private static void fillAmplitude (final Partial partial, final ISampleZone zone)
    {
        partial.amplitudeVelocityCurve = zone.getAmplitudeVelocityModulator ().getDepth () > 0 ? 1 : 0;
        partial.levelKeyFollow = toDepth (zone.getAmplitudeKeyTracking ());
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        if (envelope != null)
            fillEnvelope (partial.amplitudeEnvelope, envelope, true);
    }


    /**
     * Fill the TVF section of a partial from a zone. The envelope of the TVF is also the pitch
     * envelope.
     *
     * @param partial The partial
     * @param zone The zone
     */
    private static void fillFilter (final Partial partial, final ISampleZone zone)
    {
        IEnvelope envelope = null;
        final Optional<IFilter> optFilter = zone.getFilter ();
        if (optFilter.isPresent ())
        {
            final IFilter filter = optFilter.get ();
            partial.filterMode = switch (filter.getType ())
            {
                case LOW_PASS -> 0;
                case BAND_PASS -> 1;
                case HIGH_PASS -> 2;
                default -> 255;
            };
            if (partial.filterMode != 255)
            {
                partial.cutoff = (int) Math.round (MathUtils.normalizeCutoff (filter.getCutoff ()) * 127);
                partial.resonance = (int) Math.round (Math.clamp (filter.getResonance (), 0, 1) * 127);
                partial.cutoffVelocitySensitivity = toDepth (filter.getCutoffVelocityModulator ().getDepth ());
                partial.cutoffKeyFollow = toDepth (filter.getCutoffKeyTracking ());
                final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
                if (cutoffModulator.getDepth () != 0 && cutoffModulator.getSource () != null)
                {
                    envelope = cutoffModulator.getSource ();
                    partial.filterEnvelopeDepth = toDepth (cutoffModulator.getDepth ());
                }
            }
        }

        final IEnvelopeModulator pitchModulator = zone.getPitchEnvelopeModulator ();
        if (pitchModulator.getDepth () != 0 && pitchModulator.getSource () != null)
        {
            // There is only one envelope for both
            if (envelope == null)
                envelope = pitchModulator.getSource ();
            partial.pitchEnvelopeDepth = toDepth (pitchModulator.getDepth ());
        }

        if (envelope != null)
            fillEnvelope (partial.filterEnvelope, envelope, false);
    }


    /**
     * Fill an envelope of a partial. The start level is followed by the attack (time 1) to level
     * 1, the hold (time 2) to level 2, the decay (time 3) to the sustain level and the release
     * (time 4).
     *
     * @param destination The envelope to fill
     * @param source The source envelope
     * @param isAmplitude True if it is the amplitude envelope
     */
    private static void fillEnvelope (final Envelope destination, final IEnvelope source, final boolean isAmplitude)
    {
        final double startLevel = source.getStartLevel ();
        final double holdLevel = source.getHoldLevel ();
        final double sustainLevel = source.getSustainLevel ();
        final int level1 = holdLevel < 0 ? 127 : toLevel (holdLevel);
        destination.levels[0] = startLevel < 0 ? isAmplitude ? 0 : 127 : toLevel (startLevel);
        destination.levels[1] = level1;
        destination.levels[2] = level1;
        destination.levels[3] = sustainLevel < 0 ? 127 : toLevel (sustainLevel);

        destination.times[0] = toTime (source.getAttackTime () / ENVELOPE_TIME_FACTOR);
        destination.times[1] = toTime (source.getHoldTime () / ENVELOPE_TIME_FACTOR);
        destination.times[2] = toTime (source.getDecayTime () / ENVELOPE_TIME_FACTOR);
        destination.times[3] = toTime (source.getReleaseTime () / ENVELOPE_TIME_FACTOR);

        destination.timeKeyFollow = toDepth (source.getTimeKeyTracking ());
        destination.timeVelocitySensitivity = toDepth (source.getTimeVelocityTracking ());
    }


    /**
     * Fill the LFO section of a partial from a zone. There is only one LFO, its settings are taken
     * from the first active one of the pitch, cutoff and amplitude LFOs.
     *
     * @param partial The partial
     * @param zone The zone
     */
    private static void fillLfo (final Partial partial, final ISampleZone zone)
    {
        final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
        final ILfoModulator amplitudeModulator = zone.getAmplitudeLfoModulator ();
        final Optional<IFilter> filter = zone.getFilter ();
        final ILfoModulator filterModulator = filter.isPresent () ? filter.get ().getCutoffLfoModulator () : null;

        ILfo lfo = null;
        if (pitchModulator.getDepth () != 0 || pitchModulator.getDepthModWheelModulator ().getDepth () != 0)
            lfo = pitchModulator.getSource ();
        else if (filterModulator != null && (filterModulator.getDepth () != 0 || filterModulator.getDepthModWheelModulator ().getDepth () != 0))
            lfo = filterModulator.getSource ();
        else if (amplitudeModulator.getDepth () != 0 || amplitudeModulator.getDepthModWheelModulator ().getDepth () != 0)
            lfo = amplitudeModulator.getSource ();
        if (lfo == null)
            return;

        partial.lfoWaveForm = toLfoWaveForm (lfo.getWaveform ());
        partial.lfoRate = hertzToLfoRate (lfo.getRate ());
        partial.lfoKeySync = lfo.isKeySync ();
        partial.lfoDelay = lfo.getDelay () <= 0 ? 0 : toTime (lfo.getDelay ());
        partial.lfoPitchDepth = toPitchDepth (pitchModulator.getDepth (), LFO_PITCH_RANGE);
        if (filterModulator != null)
            partial.lfoFilterDepth = toDepth (filterModulator.getDepth ());
        partial.lfoAmplitudeDepth = toTremoloDepth (amplitudeModulator.getDepth ());
    }


    /**
     * Convert the LFO wave form. The order on the S-7xx is: Sin, Tri, SwUP, SwDW, Squ, Rnd.
     *
     * @param waveform The wave form
     * @return The S-7xx wave form
     */
    private static int toLfoWaveForm (final LfoWaveform waveform)
    {
        if (waveform == null)
            return 0;
        return switch (waveform)
        {
            case TRIANGLE -> 1;
            case SAWTOOTH_UP -> 2;
            case SAWTOOTH_DOWN -> 3;
            case SQUARE -> 4;
            case RANDOM -> 5;
            default -> 0;
        };
    }


    /**
     * Convert an LFO rate in Hertz to the rate value. Inverse of the measured table of the detector.
     *
     * @param hertz The rate in Hertz
     * @return The rate value in the range of 0..127
     */
    private static int hertzToLfoRate (final double hertz)
    {
        if (hertz <= LFO_RATE_HERTZ[0])
            return 0;
        for (int i = 1; i < LFO_RATE_HERTZ.length; i++)
            if (hertz <= LFO_RATE_HERTZ[i])
            {
                final double ratio = Math.log (hertz / LFO_RATE_HERTZ[i - 1]) / Math.log (LFO_RATE_HERTZ[i] / LFO_RATE_HERTZ[i - 1]);
                return (int) Math.round (LFO_RATE_VALUES[i - 1] + ratio * (LFO_RATE_VALUES[i] - LFO_RATE_VALUES[i - 1]));
            }
        return 127;
    }


    /**
     * Convert a pitch LFO depth of the model to the value range of the S-7xx.
     *
     * @param depth The depth in the range of [-1..1]
     * @param range The pitch modulation in cents at a value of 63
     * @return The value in the range of [-63..63]
     */
    private static int toPitchDepth (final double depth, final double range)
    {
        final double pitchFactor = range / IEnvelope.MAX_ENVELOPE_DEPTH / 63.0;
        return (int) Math.round (Math.clamp (depth / pitchFactor, -63, 63));
    }


    /**
     * Convert an amplitude LFO depth of the model (dB relative to the maximum volume depth) to the
     * value range of the S-7xx. Inverse of the detector.
     *
     * @param depth The depth in the range of [-1..1]
     * @return The value in the range of [-63..63]
     */
    private static int toTremoloDepth (final double depth)
    {
        if (depth == 0)
            return 0;
        final double db = Math.abs (depth) * ILfoModulator.MAX_VOLUME_DEPTH;
        final double amount = Math.min (1.0 - MIN_AMPLITUDE_FACTOR, 1.0 - Math.pow (10, -db / 20.0));
        return (int) Math.round (Math.signum (depth) * amount * 63);
    }


    /**
     * Convert a depth in the range of [-1..1] to [-63..63].
     *
     * @param depth The depth
     * @return The value
     */
    private static int toDepth (final double depth)
    {
        return (int) Math.round (Math.clamp (depth, -1, 1) * 63);
    }


    /**
     * Convert a level in the range of [0..1] to [0..127].
     *
     * @param level The level
     * @return The value
     */
    private static int toLevel (final double level)
    {
        return (int) Math.round (Math.clamp (level, 0, 1) * 127);
    }


    /**
     * Convert a time in seconds to an envelope time value with the time table of the sound engine
     * (see {@link RolandTimeTable}).
     *
     * @param seconds The time in seconds
     * @return The time value in the range of 0..127
     */
    private static int toTime (final double seconds)
    {
        return seconds <= 0 ? 0 : RolandTimeTable.secondsToValue (seconds);
    }


    /**
     * Get the index of a sample rate.
     *
     * @param sampleRate The sample rate
     * @return The index or -1 if the sample rate is not supported
     */
    private static int getFrequencyIndex (final int sampleRate)
    {
        for (int i = 0; i < SAMPLE_RATES.length; i++)
            if (SAMPLE_RATES[i] == sampleRate)
                return i;
        return -1;
    }


    /**
     * Get the number of channels of the sample of a zone.
     *
     * @param zone The zone
     * @return The number of channels, 0 if there is no sample
     * @throws IOException Could not read the audio metadata
     */
    private static int getNumberOfChannels (final ISampleZone zone) throws IOException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        return sampleData.isEmpty () ? 0 : sampleData.get ().getAudioMetadata ().getChannels ();
    }


    /**
     * Extract a channel of 16-bit little-endian PCM data or mix 2 channels to mono.
     *
     * @param pcmData The (interleaved) PCM data
     * @param numChannels The number of channels of the PCM data
     * @param channel The channel to extract or -1 to mix all channels
     * @return The mono data
     */
    private static byte [] extractChannel (final byte [] pcmData, final int numChannels, final int channel)
    {
        if (numChannels == 1)
            return pcmData;

        final int numFrames = pcmData.length / (2 * numChannels);
        final byte [] monoData = new byte [numFrames * 2];
        for (int i = 0; i < numFrames; i++)
        {
            final int position = i * numChannels * 2;
            final int left = (short) (pcmData[position] & 0xFF | pcmData[position + 1] << 8);
            final int right = (short) (pcmData[position + 2] & 0xFF | pcmData[position + 3] << 8);
            final int value = switch (channel)
            {
                case 0 -> left;
                case 1 -> right;
                default -> (left + right) / 2;
            };
            monoData[i * 2] = (byte) value;
            monoData[i * 2 + 1] = (byte) (value >> 8);
        }
        return monoData;
    }


    /**
     * Create a unique sample name with at most 16 characters, starting with the group of the
     * patch.
     *
     * @param group The group of the patch
     * @param zoneName The name of the zone
     * @param suffix A suffix to append, e.g. to mark the channel of a stereo sample
     * @param usedSampleNames The already used names
     * @return The unique name
     */
    private static String createUniqueSampleName (final String group, final String zoneName, final String suffix, final Set<String> usedSampleNames)
    {
        final String trimmedName = zoneName.trim ();
        final String prefix = (hasGroup (trimmedName) ? trimmedName.substring (0, GROUP_LENGTH) : group) + ":";
        final String namePart = hasGroup (trimmedName) ? trimmedName.substring (GROUP_LENGTH + 1) : trimmedName;
        final int maxLength = NAME_PART_LENGTH - suffix.length ();
        final String baseName = prefix + (namePart.length () > maxLength ? namePart.substring (0, maxLength) : namePart);
        final int baseLength = prefix.length () + maxLength;
        String name = baseName + suffix;
        int counter = 1;
        while (!usedSampleNames.add (name))
        {
            counter++;
            final String number = Integer.toString (counter);
            name = baseName.substring (0, Math.min (baseName.length (), baseLength - number.length ())) + number + suffix;
        }
        return name;
    }
}