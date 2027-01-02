// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Function;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.utils.SampleNames;
import de.mossgrabers.tools.ui.Functions;


/**
 * Fills a Sampler device with the samples and settings of a multi-sample. Used by presets and
 * projects.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigSamplerWriter
{
    private static final String             TEMPLATE       = "de/mossgrabers/convertwithmoss/templates/bitwig/Sampler.bwpreset";
    /** The folder of the samples in the ZIP archive of a preset or in the folder of a project. */
    private static final String             SAMPLE_FOLDER  = "samples/";
    private static final int                MAXIMUM_VOICES = 64;
    private static final double             TOLERANCE      = 0.0001;

    /** The difference up to which levels are similar. */
    private static final double             SIMILAR_VALUE  = 0.05;
    /** The difference up to which the depths of modulations are similar: 1 semitone. */
    private static final double             SIMILAR_DEPTH  = 0.0084;
    /** The difference up to which cutoff frequencies are similar in semitones. */
    private static final double             SIMILAR_CUTOFF = 2;

    private final INotifier                 notifier;
    private final ISampleStorage            sampleStorage;
    private final SampleNames               sampleNames    = new SampleNames ();
    private final Map<String, BitwigObject> audioFiles     = new LinkedHashMap<> ();


    /**
     * Stores the audio of a sample.
     */
    public interface ISampleStorage
    {
        /**
         * Store the audio as a WAV file.
         *
         * @param multisampleSource The multi-sample to which the zone belongs
         * @param zone The zone with the sample
         * @param path The path of the file to write
         * @return The size and checksum of the file
         * @throws IOException Could not store the audio
         */
        StoredSample store (IMultisampleSource multisampleSource, ISampleZone zone, String path) throws IOException;
    }


    /**
     * The information about a written sample.
     *
     * @param size The size of the file in bytes
     * @param checksum The MD5 checksum
     */
    public record StoredSample (long size, byte [] checksum)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object object)
        {
            return object instanceof StoredSample (final long otherSize, final byte [] otherChecksum) && this.size == otherSize && Arrays.equals (this.checksum, otherChecksum);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            return 31 * Long.hashCode (this.size) + Arrays.hashCode (this.checksum);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "StoredSample [size=" + this.size + ", checksum=" + HexFormat.of ().formatHex (this.checksum) + "]";
        }
    }


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param sampleStorage Stores the samples
     */
    public BitwigSamplerWriter (final INotifier notifier, final ISampleStorage sampleStorage)
    {
        this.notifier = notifier;
        this.sampleStorage = sampleStorage;
    }


    /**
     * Load the template, which is a preset with a Sampler.
     *
     * @return The preset
     * @throws IOException Could not load the template
     */
    public static BitwigFile loadTemplate () throws IOException
    {
        return new BitwigFile (Functions.rawFileFor (TEMPLATE));
    }


    /**
     * Get all files which were stored.
     *
     * @return The descriptions of the files
     */
    public List<BitwigObject> getFiles ()
    {
        final List<BitwigObject> files = new ArrayList<> ();
        for (final BitwigObject audioFile: this.audioFiles.values ())
            files.add (audioFile.getObject (BitwigTag.AUDIO_FILE));
        return files;
    }


    /**
     * Set all samples and settings of a Sampler.
     *
     * @param sampler The device, needs to be an unmodified one of the template
     * @param multisampleSource The multi-sample
     * @throws IOException Could not store the samples
     */
    public void fillSampler (final BitwigObject sampler, final IMultisampleSource multisampleSource) throws IOException
    {
        final BitwigParameters parameters = new BitwigParameters (sampler, BitwigTag.DEVICE_CONTENTS);
        final BitwigObject multiSample = parameters.get (BitwigTag.PARAM_SAMPLE).getObject (BitwigTag.SAMPLER_CONTENT);
        final List<BitwigObject> zoneObjects = multiSample.getObjects (BitwigTag.MULTI_SAMPLE_ZONES);
        final List<BitwigObject> groupObjects = multiSample.getObjects (BitwigTag.MULTI_SAMPLE_GROUPS);
        final BitwigObject zoneTemplate = zoneObjects.removeFirst ();
        final BitwigObject groupTemplate = groupObjects.removeFirst ();

        final TreeSet<String> lostSettings = new TreeSet<> ();
        final List<ISampleZone> zones = new ArrayList<> ();
        final Map<Integer, int []> keySwitchRanges = BitwigMultisampleCreator.calculateKeySwitchRanges (this.notifier, multisampleSource);
        for (final IGroup group: multisampleSource.getNonEmptyGroups (false))
        {
            final List<ISampleZone> groupZones = new ArrayList<> (group.getSampleZones ());
            groupZones.removeIf (zone -> zone.getSampleData ().isEmpty ());
            // Would be played at the start of the note
            if (groupZones.removeIf (zone -> zone.getTrigger () == TriggerType.RELEASE))
                lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_RELEASE_SAMPLES"));
            if (groupZones.isEmpty ())
                continue;

            int groupIndex = -1;
            if (group.getName () != null && !group.getName ().isBlank ())
            {
                final BitwigObject groupObject = groupTemplate.copy ();
                groupObject.set (BitwigTag.GROUP_NAME, group.getName ());
                groupIndex = groupObjects.size ();
                groupObjects.add (groupObject);
            }

            this.sampleNames.createUniqueNames (groupZones, false);
            final int [] selectRange = keySwitchRanges.get (Integer.valueOf (group.getKeySwitch ()));
            for (final ISampleZone zone: groupZones)
            {
                zoneObjects.add (this.createZone (zoneTemplate, multisampleSource, zone, groupIndex, selectRange));
                collectLostSettings (zone, lostSettings);
            }
            zones.addAll (groupZones);
        }

        fillMetadata (sampler, multiSample, multisampleSource);
        fillParameters (sampler, parameters, multisampleSource, zones, lostSettings);

        if (!lostSettings.isEmpty ())
            this.notifier.logError ("IDS_BITWIG_SAMPLER_SETTINGS_NOT_WRITTEN", multisampleSource.getName (), String.join (", ", lostSettings));
    }


    private static void fillMetadata (final BitwigObject sampler, final BitwigObject multiSample, final IMultisampleSource multisampleSource)
    {
        final IMetadata metadata = multisampleSource.getMetadata ();
        sampler.set (BitwigTag.DEVICE_PRESET_NAME, multisampleSource.getName ());
        sampler.set (BitwigTag.DEVICE_CREATOR, getText (metadata.getCreator ()));
        sampler.set (BitwigTag.DEVICE_DESCRIPTION, getText (metadata.getDescription ()));
        sampler.set (BitwigTag.DEVICE_CATEGORY, getText (metadata.getCategory ()));
        sampler.set (BitwigTag.DEVICE_TAGS, getTags (metadata));
        multiSample.set (BitwigTag.MULTI_SAMPLE_CREATOR, getText (metadata.getCreator ()));
        multiSample.set (BitwigTag.MULTI_SAMPLE_DESCRIPTION, getText (metadata.getDescription ()));
        multiSample.set (BitwigTag.MULTI_SAMPLE_CATEGORY, getText (metadata.getCategory ()));
        multiSample.set (BitwigTag.MULTI_SAMPLE_KEYWORDS, getTags (metadata));
    }


    /**
     * Get the keywords as tags, which are separated by spaces.
     *
     * @param metadata The metadata
     * @return The tags
     */
    static String getTags (final IMetadata metadata)
    {
        final List<String> tags = new ArrayList<> ();
        for (final String keyword: metadata.getKeywords ())
            if (keyword != null && !keyword.isBlank ())
                tags.add (keyword.trim ().replaceAll ("\\s+", "-"));
        return String.join (" ", tags);
    }


    /**
     * Get a text which is never null.
     *
     * @param text The text, might be null
     * @return The text
     */
    static String getText (final String text)
    {
        return text == null ? "" : text;
    }


    /**
     * Create a zone.
     *
     * @param zoneTemplate The object to copy
     * @param multisampleSource The multi-sample
     * @param zone The zone
     * @param groupIndex The index of the group or -1
     * @param selectRange The select range (low, high) of the key-switch of the group, null to use
     *            the full range
     * @return The zone object
     * @throws IOException Could not store the sample
     */
    private BitwigObject createZone (final BitwigObject zoneTemplate, final IMultisampleSource multisampleSource, final ISampleZone zone, final int groupIndex, final int [] selectRange) throws IOException
    {
        final BitwigObject zoneObject = zoneTemplate.copy ();
        final int keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        final int velocityLow = Math.clamp (zone.getVelocityLow (), 0, 127);
        setInteger (zoneObject, BitwigTag.ZONE_GROUP, groupIndex);
        setInteger (zoneObject, BitwigTag.ZONE_KEY_LOW, keyLow);
        setInteger (zoneObject, BitwigTag.ZONE_KEY_HIGH, zone.getKeyHigh () < 0 ? 127 : Math.clamp (zone.getKeyHigh (), keyLow, 127));
        setInteger (zoneObject, BitwigTag.ZONE_KEY_LOW_FADE, Math.max (0, zone.getNoteCrossfadeLow ()));
        setInteger (zoneObject, BitwigTag.ZONE_KEY_HIGH_FADE, Math.max (0, zone.getNoteCrossfadeHigh ()));
        setInteger (zoneObject, BitwigTag.ZONE_VELOCITY_LOW, velocityLow);
        setInteger (zoneObject, BitwigTag.ZONE_VELOCITY_HIGH, zone.getVelocityHigh () <= 0 ? 127 : Math.clamp (zone.getVelocityHigh (), velocityLow, 127));
        setInteger (zoneObject, BitwigTag.ZONE_VELOCITY_LOW_FADE, Math.max (0, zone.getVelocityCrossfadeLow ()));
        setInteger (zoneObject, BitwigTag.ZONE_VELOCITY_HIGH_FADE, Math.max (0, zone.getVelocityCrossfadeHigh ()));
        setInteger (zoneObject, BitwigTag.ZONE_SELECT_LOW, selectRange == null ? 0 : selectRange[0]);
        setInteger (zoneObject, BitwigTag.ZONE_SELECT_HIGH, selectRange == null ? 127 : selectRange[1]);
        setInteger (zoneObject, BitwigTag.ZONE_LOGIC, zone.getPlayLogic () == PlayLogic.ALWAYS ? 0 : 1);

        final BitwigObject sample = zoneObject.getObject (BitwigTag.ZONE_SAMPLE);
        final IAudioMetadata audioMetadata = zone.getSampleData ().get ().getAudioMetadata ();
        final double sampleRate = audioMetadata.getSampleRate ();
        final int numberOfSamples = audioMetadata.getNumberOfSamples ();
        final BitwigObject source = sample.getObject (BitwigTag.SAMPLE_SOURCE);
        source.set (BitwigTag.SAMPLE_AUDIO_FILE, this.getAudioFile (source.getObject (BitwigTag.SAMPLE_AUDIO_FILE), multisampleSource, zone, audioMetadata));

        final int start = Math.max (0, zone.getStart ());
        final int stop = zone.getStop () <= 0 ? numberOfSamples : zone.getStop ();
        sample.set (BitwigTag.SAMPLE_START, Double.valueOf (start / sampleRate));
        sample.set (BitwigTag.SAMPLE_END, Double.valueOf (stop / sampleRate));
        sample.set (BitwigTag.SAMPLE_GAIN, Double.valueOf (zone.getGain ()));
        setInteger (sample, BitwigTag.SAMPLE_ROOT_KEY, zone.getKeyRoot () < 0 ? keyLow : Math.min (127, zone.getKeyRoot ()));
        sample.set (BitwigTag.SAMPLE_TUNING, Double.valueOf (zone.getTuning ()));
        sample.set (BitwigTag.SAMPLE_KEY_TRACKING, Double.valueOf (Math.clamp (zone.getKeyTracking (), 0, 1)));
        sample.set (BitwigTag.SAMPLE_REVERSED, Boolean.valueOf (zone.isReversed ()));

        final List<ISampleLoop> loops = zone.getLoops ();
        int loopMode = 0;
        int loopStart = start;
        int loopEnd = stop;
        double loopFade = 0;
        int loopRelease = 0;
        if (!loops.isEmpty ())
        {
            final ISampleLoop loop = loops.getFirst ();
            loopMode = loop.getType () == LoopType.ALTERNATING ? 2 : 1;
            loopStart = Math.max (0, loop.getStart ());
            loopEnd = loop.getEnd () <= 0 ? stop : loop.getEnd ();
            loopFade = Math.clamp (loop.getCrossfade (), 0, 1);
            loopRelease = loop.isLoopUntilRelease () ? 2 : 0;
        }
        setInteger (sample, BitwigTag.SAMPLE_LOOP_MODE, loopMode);
        sample.set (BitwigTag.SAMPLE_LOOP_START, Double.valueOf (loopStart / sampleRate));
        sample.set (BitwigTag.SAMPLE_LOOP_END, Double.valueOf (loopEnd / sampleRate));
        sample.set (BitwigTag.SAMPLE_LOOP_FADE, Double.valueOf (loopFade));
        setInteger (sample, BitwigTag.SAMPLE_LOOP_RELEASE, loopRelease);
        return zoneObject;
    }


    /**
     * Get the description of the audio file of a zone. The audio is only stored once if it is used
     * by several zones.
     *
     * @param template The object to fill
     * @param multisampleSource The multi-sample
     * @param zone The zone
     * @param audioMetadata The metadata of the audio
     * @return The audio file
     * @throws IOException Could not store the audio
     */
    private BitwigObject getAudioFile (final BitwigObject template, final IMultisampleSource multisampleSource, final ISampleZone zone, final IAudioMetadata audioMetadata) throws IOException
    {
        final String fileName = zone.getName () + ".wav";
        final BitwigObject existingFile = this.audioFiles.get (fileName);
        if (existingFile != null)
            return existingFile;

        final String path = SAMPLE_FOLDER + fileName;
        final StoredSample storedSample = this.sampleStorage.store (multisampleSource, zone, path);
        template.set (BitwigTag.AUDIO_NAME, fileName);
        setInteger (template, BitwigTag.AUDIO_SAMPLE_RATE, audioMetadata.getSampleRate ());
        template.set (BitwigTag.AUDIO_LENGTH, Double.valueOf (audioMetadata.getNumberOfSamples () / (double) audioMetadata.getSampleRate ()));
        setInteger (template, BitwigTag.AUDIO_CHANNELS, audioMetadata.getChannels ());

        final BitwigObject file = template.getObject (BitwigTag.AUDIO_FILE);
        file.set (BitwigTag.FILE_NAME, fileName);
        file.set (BitwigTag.FILE_PATH, path);
        file.set (BitwigTag.FILE_SIZE, Long.valueOf (storedSample.size ()));
        file.getObject (BitwigTag.FILE_LOCATION).set (BitwigTag.LOCATION_PATH, fileName);
        file.getObject (BitwigTag.FILE_CHECKSUM).set (BitwigTag.CHECKSUM_MD5, storedSample.checksum ());
        this.audioFiles.put (fileName, template);
        return template;
    }


    /**
     * Set the parameters of the device. They are identical for all zones, therefore the values of
     * most of the zones are used.
     *
     * @param sampler The device
     * @param parameters The parameters of the device
     * @param multisampleSource The multi-sample
     * @param zones All zones
     * @param lostSettings Where to add the names of settings which are not supported
     */
    private static void fillParameters (final BitwigObject sampler, final BitwigParameters parameters, final IMultisampleSource multisampleSource, final List<ISampleZone> zones, final TreeSet<String> lostSettings)
    {
        final IEnvelopeModulator amplitudeModulator = getCommonValue (zones, ISampleZone::getAmplitudeEnvelopeModulator, (modulator1, modulator2) -> BitwigEnvelope.isSimilar (modulator1.getSource (), modulator2.getSource ()), "IDS_BITWIG_SAMPLER_DIFFERENT_ENVELOPES", lostSettings);
        if (BitwigEnvelope.isLimited (amplitudeModulator.getSource ()))
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_ENVELOPE"));
        BitwigEnvelope.writeSampler (parameters, amplitudeModulator.getSource ());

        final Double velocityDepth = getCommonValue (zones, zone -> Double.valueOf (zone.getAmplitudeVelocityModulator ().getDepth ()), BitwigSamplerWriter::isSimilar, "IDS_BITWIG_SAMPLER_DIFFERENT_VELOCITY", lostSettings);
        parameters.setDouble (BitwigTag.PARAM_VELOCITY_SENSITIVITY, BitwigUnits.depthToSensitivity (velocityDepth.doubleValue ()));
        final Double panorama = getCommonValue (zones, zone -> Double.valueOf (zone.getPanning ()), BitwigSamplerWriter::isSimilar, "IDS_BITWIG_SAMPLER_DIFFERENT_PANORAMA", lostSettings);
        parameters.setDouble (BitwigTag.PARAM_PANORAMA, Math.clamp (panorama.doubleValue (), -1, 1));
        final Boolean isOneShot = getCommonValue (zones, zone -> Boolean.valueOf (zone.isOneShot ()), Boolean::equals, "IDS_BITWIG_SAMPLER_DIFFERENT_ONE_SHOT", lostSettings);
        setInteger (parameters.get (BitwigTag.PARAM_SAMPLE_PLAYER), BitwigTag.PLAYER_ONE_SHOT, isOneShot.booleanValue () ? 1 : 0);

        final int polyphony = multisampleSource.getZonePolyphony ();
        if (polyphony > 0)
            setInteger (parameters.get (BitwigTag.PARAM_POLY), BitwigTag.POLY_VOICES, Math.min (MAXIMUM_VOICES, polyphony));

        // The modulators of the template are for the pitch and the filter cutoff
        final List<BitwigObject> modulators = sampler.getObject (BitwigTag.DEVICE_MODULATORS).getObjects (BitwigTag.MODULATOR_LIST);
        final BitwigObject pitchModulator = modulators.get (0);
        final BitwigObject filterModulator = modulators.get (1);

        final IEnvelopeModulator pitchEnvelope = getCommonValue (zones, ISampleZone::getPitchEnvelopeModulator, BitwigSamplerWriter::isSimilar, "IDS_BITWIG_SAMPLER_DIFFERENT_PITCH", lostSettings);
        if (!fillModulator (pitchModulator, pitchEnvelope))
            modulators.remove (pitchModulator);

        final Optional<IFilter> optFilter = getCommonValue (zones, ISampleZone::getFilter, BitwigSamplerWriter::isSimilar, "IDS_BITWIG_SAMPLER_DIFFERENT_FILTERS", lostSettings);
        if (optFilter.isEmpty ())
        {
            modulators.remove (filterModulator);
            return;
        }
        final IFilter filter = optFilter.get ();
        setInteger (parameters.get (BitwigTag.PARAM_FILTER_TYPE), BitwigTag.VALUE_ENUM, BitwigUnits.getFilterType (filter));
        parameters.setDouble (BitwigTag.PARAM_FILTER_CUTOFF, BitwigUnits.frequencyToNote (filter.getCutoff ()));
        parameters.setDouble (BitwigTag.PARAM_FILTER_RESONANCE, BitwigUnits.resonanceToValue (filter.getResonance ()));
        parameters.setDouble (BitwigTag.PARAM_FILTER_KEY_TRACKING, Math.clamp (filter.getCutoffKeyTracking (), 0, 1));
        if (!fillModulator (filterModulator, filter.getCutoffEnvelopeModulator ()))
            modulators.remove (filterModulator);
        if (Math.abs (filter.getCutoffVelocityModulator ().getDepth ()) > TOLERANCE || Math.abs (filter.getCutoffModWheelModulator ().getDepth ()) > TOLERANCE)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_CUTOFF_MODULATION"));
        if (Math.abs (filter.getCutoffLfoModulator ().getDepth ()) > TOLERANCE)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_LFO"));
    }


    /**
     * Set the envelope and the amount of a modulator.
     *
     * @param modulator The modulator
     * @param envelopeModulator The modulation to set
     * @return False if there is no modulation
     */
    private static boolean fillModulator (final BitwigObject modulator, final IEnvelopeModulator envelopeModulator)
    {
        if (Math.abs (envelopeModulator.getDepth ()) < TOLERANCE)
            return false;
        final BitwigParameters parameters = new BitwigParameters (modulator, BitwigTag.MODULATOR_CONTENTS);
        BitwigEnvelope.writeModulator (parameters, envelopeModulator.getSource ());
        final BitwigObject target = parameters.get (BitwigTag.PARAM_ENVELOPE_TARGETS).getObjects (BitwigTag.MODULATION_TARGETS).getFirst ();
        // The full range of the parameter is the maximum
        final BitwigObject range = target.getObject (BitwigTag.MODULATION_RANGE);
        final double maximum = range.getDouble (BitwigTag.RANGE_MAXIMUM, 0) - range.getDouble (BitwigTag.RANGE_MINIMUM, 0);
        target.set (BitwigTag.MODULATION_AMOUNT, Double.valueOf (Math.clamp (BitwigUnits.depthToAmount (envelopeModulator.getDepth ()), -maximum, maximum)));
        return true;
    }


    /**
     * Get the value which most of the zones have.
     *
     * @param <T> The type of the value
     * @param zones The zones
     * @param getter Gets the value of a zone
     * @param isSimilar Checks if 2 values sound nearly identical
     * @param messageID The ID of the text to add if the zones have different values
     * @param lostSettings Where to add the text
     * @return The value
     */
    private static <T> T getCommonValue (final List<ISampleZone> zones, final Function<ISampleZone, T> getter, final BiPredicate<T, T> isSimilar, final String messageID, final TreeSet<String> lostSettings)
    {
        final Map<T, Integer> counts = new LinkedHashMap<> ();
        for (final ISampleZone zone: zones)
            counts.merge (getter.apply (zone), Integer.valueOf (1), Integer::sum);

        T result = null;
        int maximum = 0;
        for (final T value: counts.keySet ())
        {
            int count = 0;
            for (final Map.Entry<T, Integer> entry: counts.entrySet ())
                if (isSimilar.test (value, entry.getKey ()))
                    count += entry.getValue ().intValue ();
            if (count > maximum)
            {
                maximum = count;
                result = value;
            }
        }
        if (maximum < zones.size ())
            lostSettings.add (Functions.getMessage (messageID));
        return result;
    }


    private static boolean isSimilar (final Double value1, final Double value2)
    {
        return Math.abs (value1.doubleValue () - value2.doubleValue ()) < SIMILAR_VALUE;
    }


    private static boolean isSimilar (final IEnvelopeModulator modulator1, final IEnvelopeModulator modulator2)
    {
        if (Math.abs (modulator1.getDepth () - modulator2.getDepth ()) > SIMILAR_DEPTH)
            return false;
        return Math.abs (modulator1.getDepth ()) < TOLERANCE && Math.abs (modulator2.getDepth ()) < TOLERANCE || BitwigEnvelope.isSimilar (modulator1.getSource (), modulator2.getSource ());
    }


    private static boolean isSimilar (final Optional<IFilter> optFilter1, final Optional<IFilter> optFilter2)
    {
        if (optFilter1.isEmpty () || optFilter2.isEmpty ())
            return optFilter1.isEmpty () && optFilter2.isEmpty ();
        final IFilter filter1 = optFilter1.get ();
        final IFilter filter2 = optFilter2.get ();
        if (BitwigUnits.getFilterType (filter1) != BitwigUnits.getFilterType (filter2) || Math.abs (BitwigUnits.frequencyToNote (filter1.getCutoff ()) - BitwigUnits.frequencyToNote (filter2.getCutoff ())) > SIMILAR_CUTOFF)
            return false;
        return Math.abs (filter1.getResonance () - filter2.getResonance ()) < SIMILAR_VALUE && isSimilar (filter1.getCutoffEnvelopeModulator (), filter2.getCutoffEnvelopeModulator ());
    }


    private static void collectLostSettings (final ISampleZone zone, final TreeSet<String> lostSettings)
    {
        if (zone.getExclusiveGroup () > 0)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_CHOKE_GROUPS"));
        if (zone.getPlayLogic () == PlayLogic.RANDOM)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_RANDOM"));
        if (zone.getTrigger () == TriggerType.FIRST || zone.getTrigger () == TriggerType.LEGATO)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_TRIGGER"));
        if (Math.abs (zone.getAmplitudeLfoModulator ().getDepth ()) > TOLERANCE || Math.abs (zone.getPitchLfoModulator ().getDepth ()) > TOLERANCE)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_LFO"));
        if (!zone.getLoops ().isEmpty () && zone.getLoops ().getFirst ().getType () == LoopType.BACKWARDS)
            lostSettings.add (Functions.getMessage ("IDS_BITWIG_SAMPLER_BACKWARD_LOOPS"));
    }


    private static void setInteger (final BitwigObject object, final int fieldID, final int value)
    {
        object.set (fieldID, Integer.valueOf (value));
    }
}
