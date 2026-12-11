// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.roland.s7xx;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.IPerformanceSource;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultPerformanceSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.convertwithmoss.format.roland.RolandTimeTable;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Partial.LfoSection;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Partial.SampleSection;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Partial.TvaSection;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Partial.TvfSection;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Patch.BenderSection;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Patch.LfoModulationSection;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.Pair;
import de.mossgrabers.tools.StringUtils;


/**
 * Detects recursively Roland S-7xx sampler disk files in folders. Files must end with <i>.out</i>,
 * <i>.img</i> or <i>.iso</i>.
 *
 * @author Jürgen Moßgraber
 */
public class S770Detector extends AbstractDetector<MetadataSettingsUI>
{
    // The highest key
    private static final int                      TOP_KEY               = 108;

    private static final int []                   SAMPLING_FREQUENCIES  = new int [6];
    private static final LoopType []              LOOP_MODES            = new LoopType [7];
    private static final Map<Integer, FilterType> FILTER_TYPES          = new HashMap<> ();
    private static final Map<String, String>      CATEGORIES            = new HashMap<> ();

    /**
     * The LFO wave forms in the order of the S-7xx: Sin, Tri, SwUP, SwDW, Squ, Rnd, B.UP, B.DW. The
     * bend shapes have no counterpart and are mapped to the saw-tooth with the same direction.
     */
    private static final LfoWaveform []           LFO_WAVEFORMS         =
    {
        LfoWaveform.SINE,
        LfoWaveform.TRIANGLE,
        LfoWaveform.SAWTOOTH_UP,
        LfoWaveform.SAWTOOTH_DOWN,
        LfoWaveform.SQUARE,
        LfoWaveform.RANDOM,
        LfoWaveform.SAWTOOTH_UP,
        LfoWaveform.SAWTOOTH_DOWN
    };

    /**
     * LFO rate values and their frequencies in Hertz, measured from a square LFO on an XV-5080
     * which loaded an S-7xx patch. The values below 30 are extrapolated with the slope between 30
     * and 100 (the rate roughly doubles every 12 steps).
     */
    private static final int []                   LFO_RATE_VALUES       =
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
    private static final double []                LFO_RATE_HERTZ        =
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

    /**
     * The pitch modulation of the LFO at a depth of 63 in cents. Measured: a square LFO with a
     * depth of 63 switches the pitch between 1.5 octaves above and below the note.
     */
    private static final double                   LFO_PITCH_RANGE       = 1800.0;
    /**
     * The pitch modulation of the modulation wheel at a depth of 63 in cents. Measured: a depth of
     * 30 matches a vibrato of 57 cents (on an SP-700 and XV-5080). The SP-700 displays a third of
     * the value, e.g. +10 for 30, which is also the usual vibrato depth on the Roland CD-ROMs.
     */
    private static final double                   MOD_WHEEL_PITCH_RANGE = 120.0;
    /**
     * The envelopes run twice as long as the time table. Measured: a release of 88 (2.1s in the
     * table) lasts about 4 seconds on an SP-700 and XV-5080.
     */
    private static final double                   ENVELOPE_TIME_FACTOR  = 2.0;
    /** The smallest amplitude factor of a tremolo to avoid an infinite dB value. */
    private static final double                   MIN_AMPLITUDE_FACTOR  = 0.001;

    static
    {
        SAMPLING_FREQUENCIES[0] = 48000;
        SAMPLING_FREQUENCIES[1] = 44100;
        SAMPLING_FREQUENCIES[2] = 24000;
        SAMPLING_FREQUENCIES[3] = 22050;
        // Following rates are from S-550/5-330/W-30 disks
        SAMPLING_FREQUENCIES[4] = 30000;
        SAMPLING_FREQUENCIES[5] = 15000;

        LOOP_MODES[0] = LoopType.FORWARDS;
        LOOP_MODES[1] = LoopType.FORWARDS;
        LOOP_MODES[2] = null;
        LOOP_MODES[3] = LoopType.FORWARDS;
        LOOP_MODES[4] = LoopType.ALTERNATING;
        LOOP_MODES[5] = LoopType.BACKWARDS;
        LOOP_MODES[6] = LoopType.BACKWARDS;

        FILTER_TYPES.put (Integer.valueOf (0), FilterType.LOW_PASS);
        FILTER_TYPES.put (Integer.valueOf (1), FilterType.BAND_PASS);
        FILTER_TYPES.put (Integer.valueOf (2), FilterType.HIGH_PASS);

        CATEGORIES.put ("PFM", TagDetector.CATEGORY_UNKNOWN);
        CATEGORIES.put ("PRC", TagDetector.CATEGORY_UNKNOWN);
        CATEGORIES.put ("MLT", TagDetector.CATEGORY_UNKNOWN);

        CATEGORIES.put ("BRS", TagDetector.CATEGORY_BRASS);
        CATEGORIES.put ("BS", TagDetector.CATEGORY_BASS);
        CATEGORIES.put ("DRM", TagDetector.CATEGORY_DRUM);
        CATEGORIES.put ("FX", TagDetector.CATEGORY_FX);
        CATEGORIES.put ("GTR", TagDetector.CATEGORY_GUITAR);
        CATEGORIES.put ("PNO", TagDetector.CATEGORY_PIANO);
        CATEGORIES.put ("PRC", TagDetector.CATEGORY_PERCUSSION);
        CATEGORIES.put ("STR", TagDetector.CATEGORY_STRINGS);
        CATEGORIES.put ("SYN", TagDetector.CATEGORY_SYNTH);
        CATEGORIES.put ("VOX", TagDetector.CATEGORY_VOCAL);
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public S770Detector (final INotifier notifier)
    {
        super ("Roland S-7xx", "S7xx", notifier, new MetadataSettingsUI ("S7xx"), ".out", ".img", ".iso");
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPerformances ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public List<IPerformanceSource> readPerformanceFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            try (final InputStream input = new BufferedInputStream (new FileInputStream (sourceFile)))
            {
                final S770Header header = new S770Header (input);
                final boolean isDiskette = header.getDiskFormat () == S770DiskFormat.DISKETTE;
                this.notifier.log ("IDS_S7XX_VERSION", header.getS70Str (), header.getVersionStr (), header.getDiskName (), isDiskette ? "diskette" : "CD-ROM/HD");

                final IS770Image image;
                if (isDiskette)
                {
                    final Optional<S770Diskette> diskette = this.loadDiskette (sourceFile, input, header);
                    if (diskette.isEmpty ())
                        return Collections.emptyList ();
                    image = diskette.get ();
                }
                else
                {
                    final S770Hd hdImage = new S770Hd (input, header);
                    final int numIncompleteSampleChains = hdImage.getNumIncompleteSampleChains ();
                    if (numIncompleteSampleChains > 0)
                        this.notifier.logError ("IDS_S7XX_INCOMPLETE_SAMPLE_CHAINS", Integer.toString (numIncompleteSampleChains));
                    image = hdImage;
                }

                return this.readPerformances (sourceFile, image);
            }
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
        }
        return Collections.emptyList ();
    }


    /** {@inheritDoc} */
    @Override
    public List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            try (final InputStream input = new BufferedInputStream (new FileInputStream (sourceFile)))
            {
                final S770Header header = new S770Header (input);
                final boolean isDiskette = header.getDiskFormat () == S770DiskFormat.DISKETTE;
                this.notifier.log ("IDS_S7XX_VERSION", header.getS70Str (), header.getVersionStr (), header.getDiskName (), isDiskette ? "diskette" : "CD-ROM/HD");

                final IS770Image image;
                if (isDiskette)
                {
                    final Optional<S770Diskette> diskette = this.loadDiskette (sourceFile, input, header);
                    if (diskette.isEmpty ())
                        return Collections.emptyList ();
                    image = diskette.get ();
                }
                else
                {
                    final S770Hd hdImage = new S770Hd (input, header);
                    final int numIncompleteSampleChains = hdImage.getNumIncompleteSampleChains ();
                    if (numIncompleteSampleChains > 0)
                        this.notifier.logError ("IDS_S7XX_INCOMPLETE_SAMPLE_CHAINS", Integer.toString (numIncompleteSampleChains));
                    image = hdImage;
                }

                final Map<Integer, IMultisampleSource> patches = this.readPatches (sourceFile, image);
                for (final Map.Entry<Integer, IMultisampleSource> patch: patches.entrySet ())
                    this.notifier.log ("IDS_S7XX_CONVERTING_PATCH", String.format ("%02d %s", Integer.valueOf (patch.getKey ().intValue () + 1), patch.getValue ().getName ()));
                return new ArrayList<> (patches.values ());
            }
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
        }
        return Collections.emptyList ();
    }


    private Optional<S770Diskette> loadDiskette (final File sourceFile, final InputStream input, final S770Header header) throws IOException
    {
        final int indexDiskette = header.getIndexDiskette ();
        final int numDiskettes = header.getNumDiskettes ();
        if (indexDiskette != 0)
        {
            this.notifier.log ("IDS_S7XX_CONTINUATION_DISK_IGNORED", Integer.toString (indexDiskette + 1), Integer.toString (numDiskettes + 1));
            return Optional.empty ();
        }

        final String diskName = header.getDiskName ();
        final List<byte []> continuationData = new ArrayList<> ();
        for (int i = 1; i <= numDiskettes; i++)
        {
            final Optional<byte []> continuationDisk = S770Diskette.findContinuationDisk (sourceFile, diskName, i, numDiskettes);
            if (continuationDisk.isEmpty ())
            {
                this.notifier.logError ("IDS_S7XX_CONTINUATION_DISK_NOT_FOUND", Integer.toString (i + 1), Integer.toString (numDiskettes + 1));
                return Optional.empty ();
            }
            this.notifier.log ("IDS_S7XX_CONTINUATION_DISK_FOUND", Integer.toString (i + 1), Integer.toString (numDiskettes + 1));
            continuationData.add (continuationDisk.get ());
        }

        return Optional.of (new S770Diskette (input, header, continuationData));
    }


    private List<IPerformanceSource> readPerformances (final File sourceFile, final IS770Image image)
    {
        final Map<Integer, IMultisampleSource> patches = this.readPatches (sourceFile, image);

        final List<IPerformanceSource> performanceSources = new ArrayList<> ();

        final List<S770Performance> performances = image.getPerformances ();
        for (int i = 0; i < performances.size (); i++)
        {
            final S770Performance performance = performances.get (i);
            final String performanceName = StringUtils.fixASCII (performance.getPerformanceName ()).replace ('?', ' ').trim ();
            if (performanceName.isBlank ())
                continue;
            this.notifier.log ("IDS_S7XX_CONVERTING_PERFORMANCE", String.format ("%02d %s", Integer.valueOf (i + 1), performanceName));

            final IPerformanceSource performanceSource = new DefaultPerformanceSource ();
            performanceSource.setName (performanceName);
            performanceSources.add (performanceSource);

            final int [] partsPatchSelections = performance.getPartsPatchSelection ();
            final int [] midiChannels = performance.getPartsMidiChannel ();
            final boolean [] isMidiEnabled = performance.isPartsMidiEnabled ();
            final int [] partsLevels = performance.getPartsLevel ();
            final int [] partsPanning = performance.getPartsPanning ();
            final int [] partsZoneLower = performance.getPartsZoneLower ();
            final int [] partsZoneUpper = performance.getPartsZoneUpper ();

            for (int p = 0; p < 32; p++)
            {
                if (partsPatchSelections[p] < 0)
                    continue;

                final Integer patchIndex = Integer.valueOf (partsPatchSelections[p]);
                final IMultisampleSource multisampleSource = patches.get (patchIndex);
                if (multisampleSource == null)
                {
                    this.notifier.logError ("IDS_S7XX_MISSING_PATCH", patchIndex.toString ());
                    continue;
                }
                final IInstrumentSource instrumentSource = new DefaultInstrumentSource (multisampleSource, isMidiEnabled[p] ? midiChannels[p] : IInstrumentSource.MIDI_CHANNEL_OFF);
                performanceSource.addInstrument (instrumentSource);
                instrumentSource.setGain (MathUtils.valueToDb (partsLevels[p] / 127.0));
                instrumentSource.setPanning (partsPanning[p] / 32.0);
                instrumentSource.setClipKeyLow (partsZoneLower[p]);
                instrumentSource.setClipKeyHigh (partsZoneUpper[p]);
            }
        }

        return performanceSources;
    }


    private Map<Integer, IMultisampleSource> readPatches (final File sourceFile, final IS770Image image)
    {
        final Map<Integer, IMultisampleSource> multisampleSources = new TreeMap<> ();

        final String metadataDescription = createMetadataDescription (image.getHeader ());

        String fileName = FileUtils.getNameWithoutType (sourceFile.getName ());
        final String diskName = image.getHeader ().getDiskName ();
        if (diskName != null && !diskName.isBlank ())
            fileName += " " + diskName;

        final List<S770Patch> patches = image.getPatches ();
        for (int i = 0; i < patches.size (); i++)
        {
            final S770Patch patch = patches.get (i);
            final String patchName = patch.getName ().trim ();
            if (!patch.isActive () || patchName.isBlank ())
                continue;

            final Pair<String, String> itemCategoryAndName = getItemCategoryAndName (patchName);
            final IMultisampleSource multisampleSource = this.readPatch (sourceFile, patch, itemCategoryAndName.getValue (), metadataDescription, image);
            multisampleSource.extendSubPath (fileName);
            multisampleSources.put (Integer.valueOf (i), multisampleSource);

            extractCategory (patchName, multisampleSource, itemCategoryAndName.getKey ());
        }

        return multisampleSources;
    }


    private static void extractCategory (final String patchName, final IMultisampleSource multisampleSource, final String category)
    {
        if (category.isBlank ())
            return;

        final String cat = CATEGORIES.get (category);
        if (cat != null && !TagDetector.CATEGORY_UNKNOWN.equalsIgnoreCase (cat))
            multisampleSource.getMetadata ().setCategory (cat);
        else // Some presets use the category part as additional characters for the name
            multisampleSource.setName (patchName.replace (":", " "));
    }


    private IMultisampleSource readPatch (final File sourceFile, final S770Patch patch, final String patchName, final String metadataDescription, final IS770Image image)
    {
        final List<IGroup> groups = new ArrayList<> ();
        for (int i = 0; i < 4; i++)
            groups.add (new DefaultGroup ("Layer " + (i + 1)));

        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, patchName, groups);

        final List<S770Partial> partials = image.getPartials ();
        final List<S770Sample> samples = image.getSamples ();

        int lowKey = 21;
        int highKey;
        int partialId = -1;

        final int [] keysPartialSelection = patch.getKeysPartialSelection ();
        // Key 21-108
        for (int p = 0; p < keysPartialSelection.length; p++)
        {
            final int key = 21 + p;

            final int nextPartialId = keysPartialSelection[p];
            if (partialId == -1)
                partialId = nextPartialId;
            else if (partialId != nextPartialId || key == TOP_KEY)
            {
                highKey = key == TOP_KEY ? TOP_KEY : key - 1;

                // Only create zone if tone is enabled
                if (partialId >= 0 && partialId < partials.size ())
                {
                    final S770Partial partial = partials.get (partialId);
                    final SampleSection [] sampleSections = partial.getSamples ();
                    for (int i = 0; i < sampleSections.length; i++)
                    {
                        final SampleSection sampleSection = sampleSections[i];

                        final int sampleIndex = sampleSection.getSampleSelection ();
                        if (sampleIndex < 0 || sampleIndex >= samples.size ())
                            continue;

                        final S770Sample sample = samples.get (sampleIndex);
                        // The referenced sample might be deleted or its data could not be read
                        final byte [] waveData = sample.getWaveData ();
                        if (waveData == null || waveData.length == 0)
                            continue;

                        final String sampleName = sample.getSampleName ().trim ();
                        final ISampleZone sampleZone = new DefaultSampleZone (sampleName, lowKey, highKey);
                        this.applyParameters (sampleZone, patch, partial, sampleSection, sample);
                        groups.get (i).addSampleZone (sampleZone);
                    }
                }

                lowKey = key;
                partialId = nextPartialId;
            }
        }

        final int octaveShift = patch.getOctaveShift () * 12;
        if (octaveShift != 0)
            for (final IGroup group: multisampleSource.getGroups ())
                for (final ISampleZone sampleZone: group.getSampleZones ())
                {
                    sampleZone.setKeyLow (Math.max (0, sampleZone.getKeyLow () - octaveShift));
                    sampleZone.setKeyHigh (Math.min (127, sampleZone.getKeyHigh () - octaveShift));
                    sampleZone.setTuning (sampleZone.getTuning () + octaveShift);
                }

        // The assign type is stored per key, only a patch whose used keys are all set to Mono is
        // monophonic. The S-7xx has neither a legato nor a portamento parameter, the patch priority
        // only steers the voice stealing and therefore has no representation in the model.
        if (patch.isMonophonic ())
            multisampleSource.setPolyphony (1);

        multisampleSource.getMetadata ().setDescription (metadataDescription);
        return multisampleSource;
    }


    private void applyParameters (final ISampleZone sampleZone, final S770Patch patch, final S770Partial partial, final SampleSection sampleSection, final S770Sample sample)
    {
        sampleZone.setSampleData (this.createSampleData (sample));
        sampleZone.setVelocityLow (sampleSection.getSmtVelocityLower ());
        sampleZone.setVelocityCrossfadeLow (sampleSection.getSmtFadeWidthLower ());
        sampleZone.setVelocityHigh (sampleSection.getSmtVelocityUpper ());
        sampleZone.setVelocityCrossfadeHigh (sampleSection.getSmtFadeWidthUpper ());
        sampleZone.setKeyRoot (sample.getOriginalKey ());
        sampleZone.setStart ((int) sample.getStartSample ().getAddress ());

        // 0 = Forward, 1 = Fwd+R, 2 = Oneshot, 3 = Fwd+One, 4 = Alt, 5 = Rev One, 6 = Rev
        final int loopMode = sample.getLoopMode ();
        // Oneshot ignores a note-off and plays the sample up to its end
        sampleZone.setOneShot (loopMode == 2);
        if (loopMode != 2)
        {
            final ISampleLoop sampleLoop = new DefaultSampleLoop ();
            sampleLoop.setType (LOOP_MODES[loopMode]);
            sampleLoop.setLoopUntilRelease (loopMode == 1);
            // The fine values of the loop points are sub-frame address fractions, not a
            // cross-fade - the S-7xx has no loop cross-fade parameter
            sampleLoop.setStart ((int) sample.getSustainLoopStart ().getAddress ());
            sampleLoop.setEnd ((int) sample.getSustainLoopEnd ().getAddress ());
            sampleLoop.setTuning (sample.getSustainLoopTune () / 100.0);
            sampleZone.getLoops ().add (sampleLoop);
        }

        // Pitch parameters

        // Can only map values in the range of 0..8 which relates to 0..100%
        final int pitchKeyFollow = sampleSection.getPitchKf ();
        if (pitchKeyFollow >= 0 && pitchKeyFollow <= 8)
            sampleZone.setKeyTracking (pitchKeyFollow / 8.0);

        final double fineTuning = (patch.getFineTune () + partial.getFineTune () + sampleSection.getFineTune ()) / 100.0;
        sampleZone.setTuning (patch.getCoarseTune () + partial.getCoarseTune () + sampleSection.getCoarseTune () + fineTuning);

        // Volume parameters
        final double level = patch.getPatchLevel () / 127.0 * (patch.getStereoMixLevel () / 127.0) * (partial.getPartialLevel () / 127.0) * (partial.getStereoMixLevel () / 127.0) * (sampleSection.getSampleLevel () / 127.0);
        sampleZone.setGain (MathUtils.valueToDb (level));

        // Every stage is a signed offset from the center, so the stages add up - multiplying
        // them would erase all panning as soon as one stage is centered, which is the default
        double pan = patch.getTotalPan () / 31.0 + partial.getPan () / 32.0;
        final int samplePan = sampleSection.getPan ();
        // Ignore unsupported panning options (33: random, 34/35: key follow)
        if (samplePan <= 32)
            pan += samplePan / 32.0;
        sampleZone.setPanning (Math.clamp (pan, -1, 1));

        final TvaSection tva = partial.getTva ();
        final IEnvelope ampEnvelope = createEnvelope (tva.getLevels (), tva.getTimes (), tva.getEnvTimeKf (), tva.getTimeVelocitySensitivity ());
        sampleZone.getAmplitudeEnvelopeModulator ().setSource (ampEnvelope);
        // Unclear how to apply tva.getVelocityCurveRatio ()
        sampleZone.getAmplitudeVelocityModulator ().setDepth (tva.getVelocityCurveType () == 0 ? 0 : 1);
        // The native range of the level key follow is [-63..63] which maps to the model range of
        // [-1..1] - identical to the cutoff key follow of the TVF section
        sampleZone.setAmplitudeKeyTracking (Math.clamp (tva.getLevelKf () / 63.0, -1, 1));

        createFilter (sampleZone, partial.getTvf ());
        applyLfos (sampleZone, partial.getLfoGenerator (), patch.getLfoModulation ());

        final BenderSection bender = patch.getBender ();
        sampleZone.setBendUp (bender.getPitchCtrlUp () * 100);
        sampleZone.setBendDown (-bender.getPitchCtrlDown () * 100);
    }


    private ISampleData createSampleData (final S770Sample sample)
    {
        final byte [] waveData = sample.getWaveData ();
        int sampleRateIndex = sample.getSampleFrequency () & 0xF;
        if (sampleRateIndex >= SAMPLING_FREQUENCIES.length)
        {
            this.notifier.logError ("IDS_S7XX_UNKNOWN_SAMPLE_FREQUENCY", Integer.toString (sampleRateIndex), sample.getSampleName (), Integer.toString (SAMPLING_FREQUENCIES[sampleRateIndex % SAMPLING_FREQUENCIES.length]));
            sampleRateIndex %= SAMPLING_FREQUENCIES.length;
        }
        final int sampleRate = SAMPLING_FREQUENCIES[sampleRateIndex];
        return new InMemorySampleData (new DefaultAudioMetadata (1, sampleRate, 16, waveData.length / 2), waveData);
    }


    private static void createFilter (final ISampleZone sampleZone, final TvfSection tvf)
    {
        final IEnvelope envelope = createEnvelope (tvf.getLevels (), tvf.getTimes (), tvf.getEnvTimeKf (), tvf.getTimeVelocitySensitivity ());

        final int filterMode = tvf.getFilterMode ();
        if (filterMode >= 0 && filterMode <= 2)
        {
            final double cutoff = MathUtils.denormalizeCutoff (tvf.getCutoff () / 127.0);
            final IFilter filter = new DefaultFilter (FILTER_TYPES.get (Integer.valueOf (filterMode)), 4, cutoff, tvf.getResonance () / 127.0);

            final IEnvelopeModulator cutoffEnvelopeModulator = filter.getCutoffEnvelopeModulator ();
            cutoffEnvelopeModulator.setSource (envelope);
            cutoffEnvelopeModulator.setDepth (tvf.getEnvTvfDepth () / 63.0);

            // The velocity sensitivity of the envelope depth (tvf.getEnvelopeVelocitySens ()) has
            // no
            // counterpart in the model
            filter.getCutoffVelocityModulator ().setDepth (tvf.getVelocityCurveType () == 0 ? 0 : tvf.getCutoffVelocitySens () / 63.0);
            filter.setCutoffKeyTracking (Math.clamp (tvf.getCutoffKf () / 63.0, -1, 1));

            sampleZone.setFilter (filter);
        }

        final int envPitchDepth = tvf.getEnvPitchDepth ();
        if (envPitchDepth != 0)
        {
            final IEnvelopeModulator pitchEnvelopeModulator = sampleZone.getPitchEnvelopeModulator ();
            pitchEnvelopeModulator.setSource (envelope);
            pitchEnvelopeModulator.setDepth (envPitchDepth / 63.0);
        }
    }


    /**
     * Apply the LFO of the partial to the pitch, cutoff and amplitude LFO modulators of the zone.
     * The modulation wheel depths of the patch are added on top of the LFO depths of the partial
     * when the wheel is fully up. The TVF and TVA depths are not measured: a depth of 63 is
     * expected to sweep the full cutoff range respectively to reduce the level down to silence. The
     * delay key follow, the de-tuning and the modulation of the rate by the wheel cannot be mapped.
     *
     * @param sampleZone The zone to which to apply the LFOs
     * @param lfoSection The LFO section of the partial
     * @param modulation The modulation wheel section of the patch
     */
    private static void applyLfos (final ISampleZone sampleZone, final LfoSection lfoSection, final LfoModulationSection modulation)
    {
        final double pitchFactor = LFO_PITCH_RANGE / IEnvelope.MAX_ENVELOPE_DEPTH / 63.0;
        final double modWheelPitchFactor = MOD_WHEEL_PITCH_RANGE / IEnvelope.MAX_ENVELOPE_DEPTH / 63.0;
        applyLfo (sampleZone.getPitchLfoModulator (), lfoSection, lfoSection.getPitch () * pitchFactor, modulation.getLfoPitchCtrl () * modWheelPitchFactor);

        final Optional<IFilter> filter = sampleZone.getFilter ();
        if (filter.isPresent ())
            applyLfo (filter.get ().getCutoffLfoModulator (), lfoSection, lfoSection.getTvfModulationDepth () / 63.0, modulation.getLfoTvfDepth () / 63.0);

        applyLfo (sampleZone.getAmplitudeLfoModulator (), lfoSection, tremoloDepth (lfoSection.getTvaModulationDepth ()), tremoloDepth (modulation.getLfoTvaDepth ()));
    }


    /**
     * Set the depths and the LFO settings of an LFO modulator if any of the depths is not 0.
     *
     * @param modulator The LFO modulator
     * @param lfoSection The LFO section of the partial
     * @param depth The depth of the modulation in the range of [-1..1]
     * @param modWheelDepth The additional depth with the modulation wheel fully up in the range of
     *            [-1..1]
     */
    private static void applyLfo (final ILfoModulator modulator, final LfoSection lfoSection, final double depth, final double modWheelDepth)
    {
        if (depth == 0 && modWheelDepth == 0)
            return;

        modulator.setDepth (Math.clamp (depth, -1.0, 1.0));
        modulator.getDepthModWheelModulator ().setDepth (Math.clamp (modWheelDepth, -1.0, 1.0));

        final ILfo lfo = modulator.getSource ();
        final int waveForm = lfoSection.getWaveForm ();
        lfo.setWaveform (waveForm >= 0 && waveForm < LFO_WAVEFORMS.length ? LFO_WAVEFORMS[waveForm] : LfoWaveform.SINE);
        lfo.setRate (lfoRateToHertz (lfoSection.getRate ()));
        lfo.setDelay (lfoSection.getDelay () == 0 ? 0 : calculateTime (lfoSection.getDelay ()));
        lfo.setKeySync (lfoSection.getKeySync () > 0);
    }


    /**
     * Convert a TVA modulation depth to the depth of a volume LFO modulator. A depth of 63 reduces
     * the level down to silence.
     *
     * @param value The TVA modulation depth in the range of [-63..63]
     * @return The depth in the range of [-1..1] which relates to [-96..96] dB
     */
    private static double tremoloDepth (final int value)
    {
        if (value == 0)
            return 0;
        final double amount = Math.min (1.0, Math.abs (value) / 63.0);
        final double db = -20.0 * Math.log10 (Math.max (MIN_AMPLITUDE_FACTOR, 1.0 - amount));
        return Math.signum (value) * Math.min (1.0, db / ILfoModulator.MAX_VOLUME_DEPTH);
    }


    /**
     * Convert an LFO rate value to Hertz by interpolating the measured frequencies logarithmically.
     *
     * @param value The rate value in the range of 0..127
     * @return The frequency in Hertz
     */
    private static double lfoRateToHertz (final int value)
    {
        final int rate = Math.clamp (value, 0, 127);
        for (int i = 1; i < LFO_RATE_VALUES.length; i++)
            if (rate <= LFO_RATE_VALUES[i])
            {
                final double ratio = (rate - LFO_RATE_VALUES[i - 1]) / (double) (LFO_RATE_VALUES[i] - LFO_RATE_VALUES[i - 1]);
                return LFO_RATE_HERTZ[i - 1] * Math.pow (LFO_RATE_HERTZ[i] / LFO_RATE_HERTZ[i - 1], ratio);
            }
        return LFO_RATE_HERTZ[LFO_RATE_HERTZ.length - 1];
    }


    private static String createMetadataDescription (final S770Header header)
    {
        final StringBuilder sb = new StringBuilder ();

        String str = header.getVersionStr ();
        if (str != null && !str.isBlank ())
            sb.append (str.trim ()).append ("\n");

        str = header.getCopyrightStr ();
        if (str != null && !str.isBlank ())
            sb.append (str.trim ()).append ("\n");

        str = header.getDiskName ();
        if (str != null && !str.isBlank ())
            sb.append (str.trim ()).append ("\n");

        return sb.toString ().trim ();
    }


    private static IEnvelope createEnvelope (final int [] levels, final int [] times, final int envTimeKeyFollow, final int timeVelocitySensitivity)
    {
        final IEnvelope envelope = new DefaultEnvelope ();

        // The first level is the start level (it is 0 for the TVA of all factory partials), time 1
        // is the attack to level 2, time 2 goes to level 3, time 3 is the decay to the sustain
        // level
        // (level 4) and time 4 the release to 0
        envelope.setStartLevel (levels[0] / 127.0);
        envelope.setAttackTime (calculateEnvelopeTime (times[0]));
        envelope.setHoldLevel (levels[1] / 127.0);
        if (levels[2] == levels[1])
        {
            envelope.setHoldTime (times[1] == 0 ? 0 : calculateEnvelopeTime (times[1]));
            envelope.setDecayTime (calculateEnvelopeTime (times[2]));
        }
        else
        {
            // There is only one decay stage in the model, combine both
            envelope.setHoldTime (0);
            envelope.setDecayTime ((times[1] == 0 ? 0 : calculateEnvelopeTime (times[1])) + calculateEnvelopeTime (times[2]));
        }
        envelope.setSustainLevel (levels[3] / 127.0);
        envelope.setReleaseTime (calculateEnvelopeTime (times[3]));
        envelope.setEndLevel (0);

        // Both are stored in the native range of [-63..63] with 0 for no scaling, which maps to the
        // model range of [-1..1]. The polarity of both is identical to the model: a positive value
        // shortens the envelope times towards higher keys resp. higher velocities
        envelope.setTimeKeyTracking (Math.clamp (envTimeKeyFollow / 63.0, -1, 1));
        envelope.setTimeVelocityTracking (Math.clamp (timeVelocitySensitivity / 63.0, -1, 1));

        return envelope;
    }


    /**
     * Calculate the time of an envelope stage.
     *
     * @param value The time value in the range of 0..127
     * @return The time in seconds
     */
    private static double calculateEnvelopeTime (final int value)
    {
        return calculateTime (value) * ENVELOPE_TIME_FACTOR;
    }


    /**
     * Convert an envelope time value to seconds with the time table of the sound engine (see
     * {@link RolandTimeTable}).
     *
     * @param value The time value in the range of 0..127
     * @return The time in seconds
     */
    private static double calculateTime (final int value)
    {
        return RolandTimeTable.valueToSeconds (value);
    }


    /**
     * Splits the item name into the category value and the actual name part.
     *
     * @param name The name to split
     * @return The category value (empty string if not present) and the actual name part
     */
    private static Pair<String, String> getItemCategoryAndName (final String name)
    {
        final String [] split = name.split (":");
        if (split.length >= 2 && !split[0].isBlank ())
            return new Pair<> (split[0].trim (), split[1].trim ());
        return new Pair<> ("", name);
    }
}
