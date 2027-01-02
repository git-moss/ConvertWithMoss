// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.sfz;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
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
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.utils.NoteParser;
import de.mossgrabers.tools.FileUtils;
import de.mossgrabers.tools.Pair;
import de.mossgrabers.tools.ui.Functions;


/**
 * Detects recursively SFZ multi-sample files in folders. Files must end with <i>.sfz</i>.
 *
 * @author Jürgen Moßgraber
 */
public class SfzDetector extends AbstractDetector<SfzDetectorUI>
{
    private static final Pattern                 HEADER_PATTERN    = Pattern.compile ("<([a-z]+)>([^<]*)", Pattern.DOTALL);
    private static final Pattern                 ATTRIBUTE_PATTERN = Pattern.compile ("(\\b\\w+)=(.*?(?=\\s\\w+=|//|$))", Pattern.DOTALL);
    private static final Map<String, FilterType> FILTER_TYPE_MAP   = new HashMap<> ();
    private static final Map<String, LoopType>   LOOP_TYPE_MAP     = HashMap.newHashMap (3);
    /** The default key center of the filter key tracking. */
    private static final int                     FIL_CENTER_KEY    = 60;
    /** The shortest attack time in seconds from which a velocity tracking is calculated. */
    private static final double                  MINIMUM_ATTACK    = 0.001;

    static
    {
        FILTER_TYPE_MAP.put ("lpf", FilterType.LOW_PASS);
        FILTER_TYPE_MAP.put ("hpf", FilterType.HIGH_PASS);
        FILTER_TYPE_MAP.put ("bpf", FilterType.BAND_PASS);
        FILTER_TYPE_MAP.put ("brf", FilterType.BAND_REJECTION);

        LOOP_TYPE_MAP.put ("forward", LoopType.FORWARDS);
        LOOP_TYPE_MAP.put ("backward", LoopType.BACKWARDS);
        LOOP_TYPE_MAP.put ("alternate", LoopType.ALTERNATING);
    }

    private Map<String, String>             globalAttributes = Collections.emptyMap ();
    private Map<String, String>             masterAttributes = Collections.emptyMap ();
    private Map<String, String>             groupAttributes  = Collections.emptyMap ();
    private Map<String, String>             regionAttributes = Collections.emptyMap ();
    private final Set<String>               processedOpcodes = new HashSet<> ();
    private final Set<String>               allOpcodes       = new HashSet<> ();
    private final Map<ISampleZone, Integer> zoneKeySwitches  = new IdentityHashMap<> ();
    private final Map<Integer, String>      keySwitchLabels  = new TreeMap<> ();
    private int                             defaultKeySwitch = -1;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public SfzDetector (final INotifier notifier)
    {
        super ("SFZ", "SFZ", notifier, new SfzDetectorUI ("SFZ"), ".sfz");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File file)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final String content = this.loadTextFileWithReferences (file);
            this.clearAttributes ();
            return this.parseMetadataFile (file, content);
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Loads a text file in UTF-8 encoding. If UTF-8 fails a string is created anyway but with
     * unspecified behavior. If the file contains #include statements the referenced file is loaded
     * as well and included at the position.
     *
     * @param file The file to load
     * @return The loaded text
     * @throws IOException Could not load the file
     */
    private String loadTextFileWithReferences (final File file) throws IOException
    {
        final Map<String, String> cachedContents = new HashMap<> ();
        final Set<String> processingFiles = new HashSet<> ();
        return this.parseFile (file, cachedContents, processingFiles);
    }


    private String parseFile (final File file, final Map<String, String> cachedContents, final Set<String> processingFiles) throws IOException
    {
        final String absolutePath = file.getAbsolutePath ();

        // Check if the content is already cached
        if (cachedContents.containsKey (absolutePath))
            return cachedContents.get (absolutePath);

        // Check for endless loop
        if (processingFiles.contains (absolutePath))
            throw new IOException (Functions.getMessage ("IDS_SFZ_INCLUDE_LOOP_DETECTED", absolutePath));

        // Mark the file as currently processing
        processingFiles.add (absolutePath);

        final StringBuilder content = new StringBuilder ();
        final Iterator<String> iterator = this.loadTextFile (file).lines ().iterator ();
        while (iterator.hasNext ())
        {
            final String line = iterator.next ();
            if (line.startsWith ("#include"))
            {
                final Optional<String> includedFilePath = extractIncludedFilePath (line);
                if (includedFilePath.isEmpty ())
                    throw new IOException (Functions.getMessage ("IDS_SFZ_MALFORMED_INCLUDE", line));

                // Recursively parse the included file
                final File includedFile = new File (file.getParent (), includedFilePath.get ());
                content.append (this.parseFile (includedFile, cachedContents, processingFiles));
            }
            else
                content.append (line).append ('\n');
        }

        // Cache the content of the current file in case it is included multiple times...
        cachedContents.put (absolutePath, content.toString ());

        // Mark the file as processed
        processingFiles.remove (absolutePath);
        return content.toString ();
    }


    private static Optional<String> extractIncludedFilePath (final String line)
    {
        final int start = line.indexOf ('"');
        final int end = line.lastIndexOf ('"');
        if (start < 0 || end < 0 || start == end)
            return Optional.empty ();
        return Optional.of (line.substring (start + 1, end));
    }


    private void clearAttributes ()
    {
        this.globalAttributes = Collections.emptyMap ();
        this.masterAttributes = Collections.emptyMap ();
        this.groupAttributes = Collections.emptyMap ();
        this.regionAttributes = Collections.emptyMap ();
        this.processedOpcodes.clear ();
        this.allOpcodes.clear ();
        this.zoneKeySwitches.clear ();
        this.keySwitchLabels.clear ();
        this.defaultKeySwitch = -1;
    }


    /**
     * Load and parse the metadata description file.
     *
     * @param sourceFile The file
     * @param content The content to parse
     * @return The parsed multi-sample source
     */
    private List<IMultisampleSource> parseMetadataFile (final File sourceFile, final String content)
    {
        final List<Pair<String, Map<String, String>>> result = parseSfz (content);
        if (result.isEmpty ())
        {
            this.notifier.logError ("IDS_ERR_COULD_NOT_DETECT_MULTI_SAMPLE");
            return Collections.emptyList ();
        }

        final List<IGroup> groups = this.parseGroups (sourceFile.getParentFile (), result);
        if (groups.isEmpty ())
        {
            this.notifier.logError ("IDS_ERR_COULD_NOT_DETECT_MULTI_SAMPLE");
            return Collections.emptyList ();
        }

        final Optional<String> globalName = this.getAttribute (SfzOpcode.GLOBAL_LABEL);
        final IMultisampleSource multisampleSource = this.createMultisampleSource (sourceFile, globalName.isPresent () ? globalName.get () : FileUtils.getNameWithoutType (sourceFile), groups);

        // The polyphony is a plain number of voices, it can be set on all levels
        final int polyphony = this.getIntegerValue (SfzOpcode.POLYPHONY);
        if (polyphony > 0)
            multisampleSource.setPolyphony (polyphony);

        multisampleSource.setDefaultKeySwitch (this.defaultKeySwitch);
        for (final Map.Entry<Integer, String> label: this.keySwitchLabels.entrySet ())
            multisampleSource.setKeySwitchName (label.getKey ().intValue (), label.getValue ());

        if (this.settingsConfiguration.logUnsupportedOpcodes ())
            this.printUnsupportedOpcodes (this.diffOpcodes ());

        return Collections.singletonList (multisampleSource);
    }


    /**
     * Parses all groups (= regions in SFZ).
     *
     * @param basePath The path where the SFZ file is located, this is the base path for samples
     * @param headers All parsed headers with their key/value pairs
     * @return The parsed groups
     */
    private List<IGroup> parseGroups (final File basePath, final List<Pair<String, Map<String, String>>> headers)
    {
        File sampleBaseFolder = basePath;

        final List<IGroup> groups = new ArrayList<> ();
        IGroup group = new DefaultGroup ();
        for (final Pair<String, Map<String, String>> pair: headers)
        {
            final Map<String, String> attributes = pair.getValue ();
            this.allOpcodes.addAll (attributes.keySet ());

            switch (pair.getKey ())
            {
                case SfzHeader.CONTROL:
                    this.processedOpcodes.add (SfzOpcode.DEFAULT_PATH);
                    final String defaultPath = attributes.get (SfzOpcode.DEFAULT_PATH);
                    if (defaultPath != null)
                    {
                        // The default path might be relative, so make sure it is fully
                        // canonical otherwise samples will not be found
                        sampleBaseFolder = FileUtils.makeCanonical (new File (basePath, defaultPath.replace ('\\', '/')));
                        if (!sampleBaseFolder.exists ())
                        {
                            this.notifier.logError ("IDS_NOTIFY_ERR_SAMPLE_FOLDER_DOES_NOT_EXIST", sampleBaseFolder.getAbsolutePath ());
                            return groups;
                        }
                    }
                    break;

                case SfzHeader.GLOBAL:
                    this.globalAttributes = attributes;
                    break;

                case SfzHeader.MASTER:
                    this.masterAttributes = attributes;
                    break;

                case SfzHeader.GROUP:
                    if (!group.getSampleZones ().isEmpty ())
                        groups.add (group);
                    group = new DefaultGroup ();

                    this.groupAttributes = attributes;

                    final Optional<String> groupLabel = this.getAttribute (SfzOpcode.GROUP_LABEL);
                    if (groupLabel.isPresent ())
                        group.setName (groupLabel.get ());

                    final TriggerType triggerType = this.getTriggerType (this.getAttribute (SfzOpcode.TRIGGER));
                    if (triggerType != TriggerType.ATTACK)
                        group.setTrigger (triggerType);

                    // We do not need the value but mark it as processed
                    this.getIntegerValue (SfzOpcode.SEQ_LENGTH);

                    break;

                case SfzHeader.REGION:
                    this.regionAttributes = attributes;

                    final Optional<String> sampleName = this.getAttribute (SfzOpcode.SAMPLE);
                    if (sampleName.isEmpty ())
                        continue;

                    final File sampleFile = this.createCanonicalFile (sampleBaseFolder, sampleName.get ());
                    try
                    {
                        final ISampleZone sampleZone = this.createSampleZone (sampleFile);
                        this.parseRegion (sampleZone);
                        this.readMissingValues (sampleZone);
                        this.parseKeySwitch (sampleZone);
                        group.addSampleZone (sampleZone);
                    }
                    catch (final FileNotFoundException ex)
                    {
                        this.notifier.logError ("IDS_ERR_COULD_NOT_CREATE_ZONE", ex.getMessage ());
                    }
                    catch (final IOException ex)
                    {
                        this.notifier.logError (ex);
                    }
                    break;

                default:
                    // Other headers are not supported
                    break;
            }
        }

        // Don't forget to add the last group
        if (!group.getSampleZones ().isEmpty ())
            groups.add (group);

        final List<IGroup> keySwitchGroups = this.splitByKeySwitch (groups);

        // Fix empty names, use the name of the key-switch if available
        for (int i = 0; i < keySwitchGroups.size (); i++)
        {
            group = keySwitchGroups.get (i);
            final String name = group.getName ();
            if (name == null || name.isBlank ())
            {
                final String label = this.keySwitchLabels.get (Integer.valueOf (group.getKeySwitch ()));
                group.setName (label == null ? "Group " + (i + 1) : label);
            }
        }

        return keySwitchGroups;
    }


    /**
     * Read the key-switch of a region and the default key-switch. A region plays only if the last
     * played key-switch is its key-switch. Regions without a key-switch always play.
     *
     * @param sampleZone The zone which was created from the region
     */
    private void parseKeySwitch (final ISampleZone sampleZone)
    {
        // The range of the key-switches is not needed but mark it as processed
        this.getKeyValue (SfzOpcode.SW_LO_KEY);
        this.getKeyValue (SfzOpcode.SW_HI_KEY);

        final int defaultSwitch = this.getKeyValue (SfzOpcode.SW_DEFAULT);
        if (defaultSwitch >= 0)
            this.defaultKeySwitch = defaultSwitch;

        // A range of key-switches (sw_lolast to sw_hilast) is not supported, only the lowest one
        // is used
        int keySwitch = this.getKeyValue (SfzOpcode.SW_LAST);
        if (keySwitch < 0)
            keySwitch = this.getKeyValue (SfzOpcode.SW_LO_LAST);
        this.getKeyValue (SfzOpcode.SW_HI_LAST);
        if (keySwitch < 0)
            return;

        final Integer keySwitchValue = Integer.valueOf (keySwitch);
        this.zoneKeySwitches.put (sampleZone, keySwitchValue);
        final Optional<String> label = this.getAttribute (SfzOpcode.SW_LABEL);
        if (label.isPresent () && !label.get ().isBlank ())
            this.keySwitchLabels.putIfAbsent (keySwitchValue, label.get ().trim ());
    }


    /**
     * The key-switch can be set on each region but is stored on the group. Groups which contain
     * regions with different key-switches are split into one group for each key-switch.
     *
     * @param groups The groups to split
     * @return The groups with one key-switch each
     */
    private List<IGroup> splitByKeySwitch (final List<IGroup> groups)
    {
        final List<IGroup> result = new ArrayList<> ();
        for (final IGroup group: groups)
        {
            final Map<Integer, List<ISampleZone>> zonesByKeySwitch = new LinkedHashMap<> ();
            for (final ISampleZone zone: group.getSampleZones ())
                zonesByKeySwitch.computeIfAbsent (this.zoneKeySwitches.getOrDefault (zone, Integer.valueOf (-1)), _ -> new ArrayList<> ()).add (zone);

            boolean isFirst = true;
            for (final Map.Entry<Integer, List<ISampleZone>> entry: zonesByKeySwitch.entrySet ())
            {
                final int keySwitch = entry.getKey ().intValue ();
                IGroup keySwitchGroup = group;
                if (!isFirst)
                {
                    keySwitchGroup = new DefaultGroup ();
                    keySwitchGroup.copyAttributes (group);
                    final String name = group.getName ();
                    final String label = this.keySwitchLabels.getOrDefault (entry.getKey (), "Keyswitch " + keySwitch);
                    keySwitchGroup.setName (name == null || name.isBlank () ? "" : name + " - " + label);
                }
                keySwitchGroup.setSampleZones (entry.getValue ());
                keySwitchGroup.setKeySwitch (keySwitch);
                result.add (keySwitchGroup);
                isFirst = false;
            }
        }
        return result;
    }


    /**
     * Parse all SFZ header with their key/value pairs.
     *
     * @param content The text to parse
     * @return The parse headers and key/value pairs
     */
    private static List<Pair<String, Map<String, String>>> parseSfz (final String content)
    {
        final List<Pair<String, Map<String, String>>> headersWithOpCodes = new ArrayList<> ();

        final Matcher blockMatcher = HEADER_PATTERN.matcher (content);
        while (blockMatcher.find ())
        {
            final String headerName = blockMatcher.group (1);
            if (headerName == null || headerName.isBlank ())
                continue;

            final String attributeBlock = blockMatcher.group (2);
            final Map<String, String> attributes = new HashMap<> ();
            if (attributeBlock != null && !attributeBlock.isBlank ())
            {
                final Matcher keyValueMatcher = ATTRIBUTE_PATTERN.matcher (attributeBlock);
                while (keyValueMatcher.find ())
                {
                    final String key = keyValueMatcher.group (1);
                    final String value = keyValueMatcher.group (2);
                    if (key != null && !key.isBlank () && value != null)
                        attributes.put (key.trim (), value.trim ());
                }
            }

            headersWithOpCodes.add (new Pair<> (headerName, attributes));
        }

        return headersWithOpCodes;
    }


    /**
     * Parses the key/values of a region header.
     *
     * @param sampleMetadata Where to store the parsed information
     */
    private void parseRegion (final ISampleZone sampleMetadata)
    {
        final TriggerType triggerType = this.getTriggerType (this.getAttribute (SfzOpcode.TRIGGER));
        if (triggerType != TriggerType.ATTACK)
            sampleMetadata.setTrigger (triggerType);

        final Optional<String> direction = this.getAttribute (SfzOpcode.DIRECTION);
        if (direction.isPresent ())
            sampleMetadata.setReversed ("reverse".equals (direction.get ()));
        final int sequencePosition = this.getIntegerValue (SfzOpcode.SEQ_POSITION);
        if (sequencePosition > 0)
        {
            sampleMetadata.setPlayLogic (PlayLogic.ROUND_ROBIN);
            sampleMetadata.setSequencePosition (sequencePosition);
        }

        // The regions of an exclusive group switch each other off. A region which is switched off
        // by another group, e.g. an open hi-hat by the closed one, has no exclusive group
        final int exclusiveGroup = this.getIntegerValue (SfzOpcode.GROUP, 0);
        if (exclusiveGroup > 0 && this.getIntegerValue (SfzOpcode.OFF_BY, 0) == exclusiveGroup)
            sampleMetadata.setExclusiveGroup (exclusiveGroup);

        final int offset = this.getIntegerValue (SfzOpcode.OFFSET);
        if (offset >= 0)
            sampleMetadata.setStart (offset);
        final int end = this.getIntegerValue (SfzOpcode.END);
        if (end >= 0)
            sampleMetadata.setStop (end);

        // -----------------------------------------------------------
        // Key range

        final int key = this.getKeyValue (SfzOpcode.KEY);
        if (key >= 0)
        {
            sampleMetadata.setKeyRoot (key);
            sampleMetadata.setKeyLow (key);
            sampleMetadata.setKeyHigh (key);
        }

        // The key range is defined by 'lokey' and 'hikey'. The cross-fade opcodes only describe
        // the width of the fade and must not modify the range.
        final int lowKey = this.getKeyValue (SfzOpcode.LO_KEY);
        if (lowKey >= 0)
            sampleMetadata.setKeyLow (lowKey);
        final int xfInLowKey = this.getKeyValue (SfzOpcode.XF_IN_LO_KEY);
        final int xfInHighKey = this.getKeyValue (SfzOpcode.XF_IN_HI_KEY);
        if (xfInLowKey >= 0 && xfInHighKey >= 0)
            sampleMetadata.setNoteCrossfadeLow (xfInHighKey - xfInLowKey);

        final int highKey = this.getKeyValue (SfzOpcode.HI_KEY);
        if (highKey >= 0)
            sampleMetadata.setKeyHigh (highKey);
        final int xfOutLowKey = this.getKeyValue (SfzOpcode.XF_OUT_LO_KEY);
        final int xfOutHighKey = this.getKeyValue (SfzOpcode.XF_OUT_HI_KEY);
        if (xfOutLowKey >= 0 && xfOutHighKey >= 0)
            sampleMetadata.setNoteCrossfadeHigh (xfOutHighKey - xfOutLowKey);

        // The center key
        final int pitchKeyCenter = this.getKeyValue (SfzOpcode.PITCH_KEY_CENTER);
        if (pitchKeyCenter >= 0)
            sampleMetadata.setKeyRoot (pitchKeyCenter);

        // -----------------------------------------------------------
        // Velocity

        // Like the key range above, the velocity range is defined by 'lovel' and 'hivel'. The
        // cross-fade opcodes only describe the width of the fade and must not modify the range.
        final int lowVel = this.getIntegerValue (SfzOpcode.LO_VEL);
        if (lowVel >= 0)
            sampleMetadata.setVelocityLow (lowVel);
        final int xfInLowVel = this.getIntegerValue (SfzOpcode.XF_IN_LO_VEL);
        final int xfInHighVel = this.getIntegerValue (SfzOpcode.XF_IN_HI_VEL);
        if (xfInLowVel >= 0 && xfInHighVel >= 0)
            sampleMetadata.setVelocityCrossfadeLow (xfInHighVel - xfInLowVel);

        final int highVel = this.getIntegerValue (SfzOpcode.HI_VEL);
        if (highVel >= 0)
            sampleMetadata.setVelocityHigh (highVel);
        final int xfOutLowVel = this.getIntegerValue (SfzOpcode.XF_OUT_LO_VEL);
        final int xfOutHighVel = this.getIntegerValue (SfzOpcode.XF_OUT_HI_VEL);
        if (xfOutLowVel >= 0 && xfOutHighVel >= 0)
            sampleMetadata.setVelocityCrossfadeHigh (xfOutHighVel - xfOutLowVel);

        // -----------------------------------------------------------
        // Sample Loop

        this.parseLoop (sampleMetadata);

        // -----------------------------------------------------------
        // Tune

        double tune = this.getDoubleValue (SfzOpcode.TUNE, 0);
        if (tune == 0)
            tune = this.getDoubleValue (SfzOpcode.PITCH, 0);
        // The transposition in whole semitones adds to the fine tuning in cents
        tune += this.getIntegerValue (SfzOpcode.TRANSPOSE, 0) * 100.0;
        sampleMetadata.setTuning (Math.clamp (tune, -12700, 12700) / 100.0);

        final double pitchKeytrack = this.getDoubleValue (SfzOpcode.PITCH_KEYTRACK, 100);
        sampleMetadata.setKeyTracking (Math.clamp (pitchKeytrack, 0, 100) / 100.0);

        sampleMetadata.setBendUp (this.getIntegerValue (SfzOpcode.BEND_UP, 200));
        sampleMetadata.setBendDown (this.getIntegerValue (SfzOpcode.BEND_DOWN, -200));

        int envelopeDepth = this.getIntegerValue (SfzOpcode.PITCHEG_DEPTH, 0);
        if (envelopeDepth == 0)
            envelopeDepth = this.getIntegerValue (SfzOpcode.PITCH_DEPTH, 0);
        final IEnvelopeModulator pitchModulator = sampleMetadata.getPitchEnvelopeModulator ();
        pitchModulator.setDepth (envelopeDepth / (double) IEnvelope.MAX_ENVELOPE_DEPTH);

        final IEnvelope pitchEnvelope = pitchModulator.getSource ();
        pitchEnvelope.setDelayTime (this.getDoubleValue (SfzOpcode.PITCHEG_DELAY, SfzOpcode.PITCH_DELAY));
        pitchEnvelope.setAttackTime (this.getDoubleValue (SfzOpcode.PITCHEG_ATTACK, SfzOpcode.PITCH_ATTACK));
        pitchEnvelope.setHoldTime (this.getDoubleValue (SfzOpcode.PITCHEG_HOLD, SfzOpcode.PITCH_HOLD));
        pitchEnvelope.setDecayTime (this.getDoubleValue (SfzOpcode.PITCHEG_DECAY, SfzOpcode.PITCH_DECAY));
        pitchEnvelope.setReleaseTime (this.getDoubleValue (SfzOpcode.PITCHEG_RELEASE, SfzOpcode.PITCH_RELEASE));

        final double startValue = this.getDoubleValue (SfzOpcode.PITCHEG_START, SfzOpcode.PITCH_START);
        final double sustainValue = this.getDoubleValue (SfzOpcode.PITCHEG_SUSTAIN, SfzOpcode.PITCH_SUSTAIN);
        pitchEnvelope.setStartLevel (startValue < 0 ? -1 : startValue / 100.0);
        pitchEnvelope.setSustainLevel (sustainValue < 0 ? -1 : sustainValue / 100.0);

        pitchEnvelope.setAttackSlope (this.getDoubleValue (SfzOpcode.PITCHEG_ATTACK_SHAPE, 0) / 10.0);
        pitchEnvelope.setDecaySlope (this.getDoubleValue (SfzOpcode.PITCHEG_DECAY_SHAPE, 0) / 10.0);
        pitchEnvelope.setReleaseSlope (this.getDoubleValue (SfzOpcode.PITCHEG_RELEASE_SHAPE, 0) / 10.0);

        // -----------------------------------------------------------
        // Pitch LFO (vibrato)

        // Without a depth there is no modulation, therefore the oscillator is not read at all
        final double lfoDepth = this.getDoubleValue (SfzOpcode.PITCHLFO_DEPTH, 0);
        final double lfoWheelDepth = this.getModWheelValue (SfzOpcode.PITCHLFO_DEPTH_CC1, SfzOpcode.PITCHLFO_DEPTH_ONCC1);
        if (lfoDepth != 0 || lfoWheelDepth != 0)
        {
            // The depth is given in cent, the depth of the model covers
            // IEnvelope#MAX_ENVELOPE_DEPTH cent
            final ILfoModulator pitchLfoModulator = sampleMetadata.getPitchLfoModulator ();
            pitchLfoModulator.setDepth (lfoDepth / IEnvelope.MAX_ENVELOPE_DEPTH);
            pitchLfoModulator.getDepthModWheelModulator ().setDepth (lfoWheelDepth / IEnvelope.MAX_ENVELOPE_DEPTH);

            final ILfo pitchLfo = pitchLfoModulator.getSource ();
            pitchLfo.setRate (this.getDoubleValue (SfzOpcode.PITCHLFO_FREQ, -1));
            // The LFOs of SFZ 1 use a sine wave
            pitchLfo.setWaveform (LfoWaveform.SINE);
            pitchLfo.setDelay (this.getDoubleValue (SfzOpcode.PITCHLFO_DELAY, -1));
            pitchLfo.setFadeIn (this.getDoubleValue (SfzOpcode.PITCHLFO_FADE, -1));
        }

        // -----------------------------------------------------------
        // Volume

        this.parseVolume (sampleMetadata);

        // -----------------------------------------------------------
        // Filter

        this.parseFilter (sampleMetadata);
    }


    private void parseFilter (final ISampleZone sampleZone)
    {
        double cutoff = this.getDoubleValue (SfzOpcode.CUTOFF, -1);
        final Optional<String> filterTypeAttribute = this.getAttribute (SfzOpcode.FILTER_TYPE);

        // Don't create a filter if there is no cutoff and no filter type
        if (cutoff < 0 && filterTypeAttribute.isEmpty ())
            return;

        if (cutoff < 0)
            cutoff = IFilter.MAX_FREQUENCY;

        // The key tracking of the model is always relative to the key 60
        final int filterKeyTracking = Math.clamp (this.getIntegerValue (SfzOpcode.FIL_KEY_TRACK, 0), -100, 100);
        final int filterKeyCenter = this.getIntegerValue (SfzOpcode.FIL_KEY_CENTER, FIL_CENTER_KEY);
        cutoff *= Math.pow (2, filterKeyTracking / 100.0 * (FIL_CENTER_KEY - filterKeyCenter) / 12.0);

        final String filterTypeStr = filterTypeAttribute.isEmpty () ? "lpf_2p" : filterTypeAttribute.get ();
        if (filterTypeStr.length () < 6)
            return;

        FilterType filterType = FILTER_TYPE_MAP.get (filterTypeStr.substring (0, 3));
        // Unsupported filter type?
        if (filterType == null)
            filterType = FilterType.LOW_PASS;
        int poles;
        try
        {
            poles = Integer.parseInt (filterTypeStr.substring (4, 5));
            if (poles <= 0)
                poles = 2;
        }
        catch (final NumberFormatException _)
        {
            poles = 2;
        }

        final double resonance = this.getDoubleValue (SfzOpcode.RESONANCE, 0);
        int envelopeDepth = this.getIntegerValue (SfzOpcode.FILEG_DEPTH, 0);
        if (envelopeDepth == 0)
            envelopeDepth = this.getIntegerValue (SfzOpcode.FIL_DEPTH, 0);

        final IFilter filter = new DefaultFilter (filterType, poles, cutoff, resonance / IFilter.MAX_RESONANCE);
        sampleZone.setFilter (filter);

        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
        cutoffModulator.setDepth (envelopeDepth / (double) IEnvelope.MAX_ENVELOPE_DEPTH);

        // Filter envelope
        final IEnvelope filterEnvelope = cutoffModulator.getSource ();
        filterEnvelope.setDelayTime (this.getDoubleValue (SfzOpcode.FILEG_DELAY, SfzOpcode.FIL_DELAY));
        filterEnvelope.setAttackTime (this.getDoubleValue (SfzOpcode.FILEG_ATTACK, SfzOpcode.FIL_ATTACK));
        filterEnvelope.setHoldTime (this.getDoubleValue (SfzOpcode.FILEG_HOLD, SfzOpcode.FIL_HOLD));
        filterEnvelope.setDecayTime (this.getDoubleValue (SfzOpcode.FILEG_DECAY, SfzOpcode.FIL_DECAY));
        filterEnvelope.setReleaseTime (this.getDoubleValue (SfzOpcode.FILEG_RELEASE, SfzOpcode.FIL_RELEASE));

        final double startValue = this.getDoubleValue (SfzOpcode.FILEG_START, SfzOpcode.FIL_START);
        final double sustainValue = this.getDoubleValue (SfzOpcode.FILEG_SUSTAIN, SfzOpcode.FIL_SUSTAIN);
        filterEnvelope.setStartLevel (startValue < 0 ? -1 : startValue / 100.0);
        filterEnvelope.setSustainLevel (sustainValue < 0 ? -1 : sustainValue / 100.0);

        filterEnvelope.setAttackSlope (this.getDoubleValue (SfzOpcode.FILEG_ATTACK_SHAPE, 0) / 10.0);
        filterEnvelope.setDecaySlope (this.getDoubleValue (SfzOpcode.FILEG_DECAY_SHAPE, 0) / 10.0);
        filterEnvelope.setReleaseSlope (this.getDoubleValue (SfzOpcode.FILEG_RELEASE_SHAPE, 0) / 10.0);

        // Filter cutoff LFO modulation
        final double lfoDepth = this.getDoubleValue (SfzOpcode.FILLFO_DEPTH, 0);
        final double lfoWheelDepth = this.getModWheelValue (SfzOpcode.FILLFO_DEPTH_CC1, SfzOpcode.FILLFO_DEPTH_ONCC1);
        if (lfoDepth != 0 || lfoWheelDepth != 0)
        {
            // The depth is given in cent, the depth of the model covers
            // IEnvelope#MAX_ENVELOPE_DEPTH cent
            final ILfoModulator cutoffLfoModulator = filter.getCutoffLfoModulator ();
            cutoffLfoModulator.setDepth (lfoDepth / IEnvelope.MAX_ENVELOPE_DEPTH);
            cutoffLfoModulator.getDepthModWheelModulator ().setDepth (lfoWheelDepth / IEnvelope.MAX_ENVELOPE_DEPTH);

            final ILfo cutoffLfo = cutoffLfoModulator.getSource ();
            cutoffLfo.setRate (this.getDoubleValue (SfzOpcode.FILLFO_FREQ, -1));
            // The LFOs of SFZ 1 use a sine wave
            cutoffLfo.setWaveform (LfoWaveform.SINE);
            cutoffLfo.setDelay (this.getDoubleValue (SfzOpcode.FILLFO_DELAY, -1));
            cutoffLfo.setFadeIn (this.getDoubleValue (SfzOpcode.FILLFO_FADE, -1));
        }

        // Filter velocity modulation
        final int filterVelocity = this.getIntegerValue (SfzOpcode.FIL_VELOCITY_TRACK, 0);
        filter.getCutoffVelocityModulator ().setDepth (filterVelocity / (double) IFilter.MAX_VELOCITY_CUTOFF_DEPTH);

        // The key tracking is given in cent per key, 100 is the cutoff following the keyboard one
        // to
        // one, which is the full tracking of the model
        filter.setCutoffKeyTracking (filterKeyTracking / 100.0);

        // Filter cutoff modulation by the modulation wheel in cent - the depth of the model covers
        // IEnvelope#MAX_ENVELOPE_DEPTH cent
        double cutoffWheel = this.getDoubleValue (SfzOpcode.CUTOFF_ONCC1, 0);
        if (cutoffWheel == 0)
            cutoffWheel = this.getDoubleValue (SfzOpcode.CUTOFF_CC1, 0);
        if (cutoffWheel != 0)
            filter.getCutoffModWheelModulator ().setDepth (cutoffWheel / IEnvelope.MAX_ENVELOPE_DEPTH);
    }


    /**
     * Parse the settings of the loop.
     *
     * @param sampleMetadata Where to store the data
     */
    private void parseLoop (final ISampleZone sampleMetadata)
    {
        final ISampleLoop loop = new DefaultSampleLoop ();

        final Optional<String> loopMode = this.getAttribute (SfzOpcode.LOOP_MODE);
        if (loopMode.isPresent ())
            switch (loopMode.get ())
            {
                default:
                case "no_loop":
                    // No looping
                    return;

                case "one_shot":
                    // A note-off is ignored and the sample is always played to its end; there is
                    // no looping in this mode
                    sampleMetadata.setOneShot (true);
                    return;

                case "loop_continuous", "loop_sustain":
                    // 'loop_sustain' loops until the key is released and then plays the remainder
                    // of the sample; 'loop_continuous' keeps looping
                    loop.setLoopUntilRelease ("loop_sustain".equals (loopMode.get ()));
                    final Optional<String> loopType = this.getAttribute (SfzOpcode.LOOP_TYPE);
                    if (loopType.isPresent ())
                    {
                        final LoopType type = LOOP_TYPE_MAP.get (loopType.get ());
                        if (type != null)
                            loop.setType (type);
                    }
                    break;
            }

        final int loopStart = this.getIntegerValue (SfzOpcode.LOOP_START, SfzOpcode.LOOPSTART);
        if (loopStart >= 0)
            loop.setStart (loopStart);
        final int loopEnd = this.getIntegerValue (SfzOpcode.LOOP_END, SfzOpcode.LOOPEND);
        if (loopEnd >= 0)
            loop.setEnd (loopEnd);

        final double crossfadeInSeconds = this.getDoubleValue (SfzOpcode.LOOP_CROSSFADE, 0);
        if (crossfadeInSeconds > 0)
            try
            {
                final Optional<ISampleData> sampleData = sampleMetadata.getSampleData ();
                if (sampleData.isPresent ())
                    loop.setCrossfadeInSeconds (crossfadeInSeconds, sampleData.get ().getAudioMetadata ().getSampleRate ());
            }
            catch (final IOException ex)
            {
                this.notifier.logError (ex);
            }

        final double loopTuning = this.getDoubleValue (SfzOpcode.LOOP_TUNE, 0);
        loop.setTuning (loopTuning / 100.0);

        // The loop might not have valid start and end set, in that case they will be read from the
        // WAV file
        sampleMetadata.addLoop (loop);
    }


    /**
     * Parse the parameters of the volume and amplitude envelope.
     *
     * @param sampleZone Where to store the data
     */
    private void parseVolume (final ISampleZone sampleZone)
    {
        sampleZone.setGain (this.getDoubleValue (SfzOpcode.VOLUME, 0));
        final double panning = this.getDoubleValue (SfzOpcode.PANNING, 0);
        sampleZone.setPanning (Math.clamp (panning, -100, 100) / 100.0);

        // Amplitude envelope

        final IEnvelope amplitudeEnvelope = sampleZone.getAmplitudeEnvelopeModulator ().getSource ();
        amplitudeEnvelope.setDelayTime (this.getDoubleValue (SfzOpcode.AMPEG_DELAY, SfzOpcode.AMP_DELAY));
        this.parseVolumeAttack (amplitudeEnvelope, sampleZone);
        amplitudeEnvelope.setHoldTime (this.getDoubleValue (SfzOpcode.AMPEG_HOLD, SfzOpcode.AMP_HOLD));
        amplitudeEnvelope.setDecayTime (this.getDoubleValue (SfzOpcode.AMPEG_DECAY, SfzOpcode.AMP_DECAY));
        amplitudeEnvelope.setReleaseTime (this.getDoubleValue (SfzOpcode.AMPEG_RELEASE, SfzOpcode.AMP_RELEASE));

        final double startValue = this.getDoubleValue (SfzOpcode.AMPEG_START, SfzOpcode.AMP_START);
        final double sustainValue = this.getDoubleValue (SfzOpcode.AMPEG_SUSTAIN, SfzOpcode.AMP_SUSTAIN);
        amplitudeEnvelope.setStartLevel (startValue < 0 ? -1 : startValue / 100.0);
        amplitudeEnvelope.setSustainLevel (sustainValue < 0 ? -1 : sustainValue / 100.0);

        amplitudeEnvelope.setAttackSlope (this.getDoubleValue (SfzOpcode.AMPEG_ATTACK_SHAPE, 0) / 10.0);
        amplitudeEnvelope.setDecaySlope (this.getDoubleValue (SfzOpcode.AMPEG_DECAY_SHAPE, 0) / 10.0);
        amplitudeEnvelope.setReleaseSlope (this.getDoubleValue (SfzOpcode.AMPEG_RELEASE_SHAPE, 0) / 10.0);

        // Amplitude velocity modulation

        final double ampVelTrack = this.getDoubleValue (SfzOpcode.AMP_VELOCITY_TRACK, 100);
        sampleZone.getAmplitudeVelocityModulator ().setDepth (ampVelTrack / 100.0);

        // The amplifier velocity curve points describe the amplitude (0..1) at a velocity. Fit
        // the closest power law x^p to the points and store it as the curve of the modulator,
        // which describes the response as x^(3^curve)
        final double velocityCurvePower = this.readVelocityCurvePower ();
        if (velocityCurvePower > 0)
            sampleZone.getAmplitudeVelocityModulator ().setCurve (Math.clamp (Math.log (velocityCurvePower) / Math.log (3), -1, 1));

        // Amplitude key modulation. The opcode is given in decibels per key, 100% key tracking is
        // defined as 1 dB per key
        sampleZone.setAmplitudeKeyTracking (Math.clamp (this.getDoubleValue (SfzOpcode.AMP_KEY_TRACK, 0), -1, 1));
        // The key tracking is always relative to the root key of the zone, therefore the center key
        // is only marked as processed
        this.getIntegerValue (SfzOpcode.AMP_KEY_CENTER);

        // Amplitude LFO (tremolo)

        // Without a depth there is no modulation, therefore the oscillator is not read at all
        final double lfoDepth = this.getDoubleValue (SfzOpcode.AMPLFO_DEPTH, 0);
        final double lfoWheelDepth = this.getModWheelValue (SfzOpcode.AMPLFO_DEPTH_CC1, SfzOpcode.AMPLFO_DEPTH_ONCC1);
        if (lfoDepth != 0 || lfoWheelDepth != 0)
        {
            final ILfoModulator amplitudeLfoModulator = sampleZone.getAmplitudeLfoModulator ();
            // Input is in the range of [-10..10] dB
            amplitudeLfoModulator.setDepth (lfoDepth / ILfoModulator.MAX_VOLUME_DEPTH);
            amplitudeLfoModulator.getDepthModWheelModulator ().setDepth (lfoWheelDepth / ILfoModulator.MAX_VOLUME_DEPTH);

            final ILfo amplitudeLfo = amplitudeLfoModulator.getSource ();
            amplitudeLfo.setRate (this.getDoubleValue (SfzOpcode.AMPLFO_FREQ, -1));
            // The LFOs of SFZ 1 use a sine wave
            amplitudeLfo.setWaveform (LfoWaveform.SINE);
            amplitudeLfo.setDelay (this.getDoubleValue (SfzOpcode.AMPLFO_DELAY, -1));
            amplitudeLfo.setFadeIn (this.getDoubleValue (SfzOpcode.AMPLFO_FADE, -1));
        }
    }


    /**
     * Get the value of an opcode which modulates a parameter with the modulation wheel. The value
     * of the SFZ v1 opcode is used if present, otherwise the one of the SFZ v2 alias.
     *
     * @param opcode The SFZ v1 opcode
     * @param alias The SFZ v2 alias
     * @return The value or 0 if not set
     */
    private double getModWheelValue (final String opcode, final String alias)
    {
        final double value = this.getDoubleValue (opcode, 0);
        final double aliasValue = this.getDoubleValue (alias, 0);
        return value == 0 ? aliasValue : value;
    }


    private TriggerType getTriggerType (final Optional<String> optTrigger)
    {
        if (!optTrigger.isPresent ())
            return TriggerType.ATTACK;

        final String trigger = optTrigger.get ();
        switch (trigger)
        {
            case "release":
                return TriggerType.RELEASE;

            case "release_key":
                this.notifier.logError ("IDS_NOTIFY_SFZ_PARTIALLY_UNSUPPORTED_TRIGGER", trigger);
                return TriggerType.RELEASE;

            case "first":
                return TriggerType.FIRST;

            case "legato":
                return TriggerType.LEGATO;

            default:
            case "attack":
                return TriggerType.ATTACK;
        }
    }


    /**
     * Calculate the difference between the supported and present opcodes.
     *
     * @return The unsupported opcodes which are present in the parsed SFZ file
     */
    private Set<String> diffOpcodes ()
    {
        final Set<String> unsupported = new TreeSet<> ();
        this.allOpcodes.forEach (attribute -> {
            if (!this.processedOpcodes.contains (attribute))
                unsupported.add (attribute);
        });
        this.allOpcodes.clear ();
        return unsupported;
    }


    /**
     * Formats and reports all unsupported opcodes.
     *
     * @param unsupportedOpcodes The unsupported opcodes
     */
    private void printUnsupportedOpcodes (final Set<String> unsupportedOpcodes)
    {
        final StringBuilder sb = new StringBuilder ();

        unsupportedOpcodes.forEach (attribute -> {
            if (!sb.isEmpty ())
                sb.append (", ");
            sb.append (attribute);
        });

        if (!sb.isEmpty ())
            this.notifier.logError ("IDS_NOTIFY_UNSUPPORTED_OPCODES", sb.toString ());
    }


    /**
     * Get the attribute key value for the given key. The value might be a MIDI note or a text (e.g.
     * c#2). The value is searched starting from region upwards to group, master and finally global.
     *
     * @param key The key of the value to lookup
     * @return The value or -1 if not found or is not an integer
     */
    private int getKeyValue (final String key)
    {
        final Optional<String> value = this.getAttribute (key);
        return value.isEmpty () ? -1 : NoteParser.parseNote (value.get ());
    }


    /**
     * Get the value of the first or second key, whichever is present. If none is present -1 is
     * returned.
     *
     * @param key1 The first key to check
     * @param key2 The second key to check if the first is not present
     * @return The value
     */
    private int getIntegerValue (final String key1, final String key2)
    {
        final int value = this.getIntegerValue (key1);
        return value < 0 ? this.getIntegerValue (key2) : value;
    }


    /**
     * Get the attribute integer value for the given key. The value is searched starting from region
     * upwards to group, master and finally global.
     *
     * @param key The key of the value to lookup
     * @return The value or -1 if not found or is not an integer
     */
    private int getIntegerValue (final String key)
    {
        return this.getIntegerValue (key, -1);
    }


    /**
     * Get the attribute integer value for the given key. The value is searched starting from region
     * upwards to group, master and finally global.
     *
     * @param key The key of the value to lookup
     * @param defaultValue The value to return if the key is not present or cannot be read
     * @return The value or -1 if not found or is not an integer
     */
    private int getIntegerValue (final String key, final int defaultValue)
    {
        final Optional<String> value = this.getAttribute (key);
        if (value.isEmpty ())
            return defaultValue;
        try
        {
            return Integer.parseInt (value.get ());
        }
        catch (final NumberFormatException _)
        {
            return defaultValue;
        }
    }


    /**
     * Get the value of the first or second key, whichever is present. If none is present -1 is
     * returned.
     *
     * @param key1 The first key to check
     * @param key2 The second key to check if the first is not present
     * @return The value
     */
    private double getDoubleValue (final String key1, final String key2)
    {
        final double value = this.getDoubleValue (key1, -1);
        return value < 0 ? this.getDoubleValue (key2, -1) : value;
    }


    /**
     * Parse the attack time of the volume envelope and its change by the velocity. SFZ changes the
     * time linearly but the model exponentially, see SfzCreator.createVolumeAttack for the
     * conversion.
     *
     * @param envelope Where to store the values
     * @param sampleZone The sample zone
     */
    private void parseVolumeAttack (final IEnvelope envelope, final ISampleZone sampleZone)
    {
        final double attack = this.getDoubleValue (SfzOpcode.AMPEG_ATTACK, SfzOpcode.AMP_ATTACK);
        envelope.setAttackTime (attack);
        final double change = this.getDoubleValue (SfzOpcode.AMPEG_VEL2ATTACK, 0) / 127.0;
        if (change == 0)
            return;

        final int velocityLow = Math.max (1, sampleZone.getVelocityLow ());
        final int velocityHigh = sampleZone.getVelocityHigh () <= 0 ? 127 : sampleZone.getVelocityHigh ();
        final int center = Math.clamp (IEnvelope.TIME_TRACKING_VELOCITY_CENTER, velocityLow, Math.max (velocityLow, velocityHigh));
        int end = change < 0 ? velocityHigh : velocityLow;
        if (end == center)
            end = change < 0 ? velocityLow : velocityHigh;
        final double base = Math.max (0, attack);
        final double centerTime = base + center * change;
        if (end == center || centerTime < MINIMUM_ATTACK)
        {
            envelope.setAttackTime (Math.max (0, centerTime));
            return;
        }

        final double endTime = Math.max (MINIMUM_ATTACK, base + end * change);
        final double octaves = Math.log (centerTime / endTime) / Math.log (2);
        final double tracking = Math.clamp (octaves * IEnvelope.VELOCITIES_PER_HALF_TIME / (end - center), -1, 1);
        envelope.setTimeVelocityTracking (tracking);
        // The model needs the time at the center velocity, which might not be a part of the zone
        envelope.setAttackTime (centerTime * Math.pow (2, tracking * (center - IEnvelope.TIME_TRACKING_VELOCITY_CENTER) / IEnvelope.VELOCITIES_PER_HALF_TIME));
    }


    /**
     * Get the attribute double value for the given key. The value is searched starting from region
     * upwards to group, master and finally global.
     *
     * @param key The key of the value to lookup
     * @param defaultValue The value to return if the key is not present or cannot be read
     * @return The value or 0 if not found or is not a double
     */
    private double getDoubleValue (final String key, final double defaultValue)
    {
        final Optional<String> value = this.getAttribute (key);
        if (value.isEmpty ())
            return defaultValue;
        try
        {
            return Double.parseDouble (value.get ());
        }
        catch (final NumberFormatException _)
        {
            return defaultValue;
        }
    }


    /**
     * Read all amplifier velocity curve opcodes (amp_velcurve_N) and calculate the power p of the
     * closest matching power law x^p on the normalized velocity with a least squares fit in the
     * logarithmic domain.
     *
     * @return The power, 0 if no curve points are present
     */
    private double readVelocityCurvePower ()
    {
        final Map<Integer, Double> curvePoints = new HashMap<> ();
        this.readVelocityCurvePoints (this.globalAttributes, curvePoints);
        this.readVelocityCurvePoints (this.masterAttributes, curvePoints);
        this.readVelocityCurvePoints (this.groupAttributes, curvePoints);
        this.readVelocityCurvePoints (this.regionAttributes, curvePoints);

        double sumXX = 0;
        double sumXY = 0;
        for (final Map.Entry<Integer, Double> point: curvePoints.entrySet ())
        {
            final int velocity = point.getKey ().intValue ();
            final double value = point.getValue ().doubleValue ();
            // The point at velocity 127 carries no information about the power (x = 1) and very
            // small values are dominated by their rounding and would bias the fit
            if (velocity < 1 || velocity >= 127 || value <= 0.001 || value > 1)
                continue;
            final double x = Math.log (velocity / 127.0);
            sumXX += x * x;
            sumXY += x * Math.log (value);
        }
        return sumXX == 0 ? 0 : sumXY / sumXX;
    }


    private void readVelocityCurvePoints (final Map<String, String> attributes, final Map<Integer, Double> curvePoints)
    {
        for (final Map.Entry<String, String> entry: attributes.entrySet ())
        {
            final String key = entry.getKey ();
            if (!key.startsWith (SfzOpcode.AMP_VELOCITY_CURVE))
                continue;
            this.processedOpcodes.add (key);
            try
            {
                curvePoints.put (Integer.valueOf (key.substring (SfzOpcode.AMP_VELOCITY_CURVE.length ())), Double.valueOf (entry.getValue ()));
            }
            catch (final NumberFormatException _)
            {
                // Ignore malformed opcodes
            }
        }
    }


    /**
     * Get the attribute value for the given key. The value is searched starting from the region
     * upwards to group, master and finally global.
     *
     * @param key The key of the value to lookup
     * @return The optional value or empty if not found
     */
    private Optional<String> getAttribute (final String key)
    {
        String value = this.regionAttributes.get (key);
        if (value == null)
        {
            value = this.groupAttributes.get (key);
            if (value == null)
            {
                value = this.masterAttributes.get (key);
                if (value == null)
                    value = this.globalAttributes.get (key);
            }
        }

        if (value != null)
            this.processedOpcodes.add (key);
        return Optional.ofNullable (value);
    }
}
