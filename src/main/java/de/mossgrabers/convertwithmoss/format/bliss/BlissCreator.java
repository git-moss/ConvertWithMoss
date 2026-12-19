// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bliss;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.zip.ZipOutputStream;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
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
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.settings.EmptySettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.XMLUtils;


/**
 * Creator for discoDSP Bliss multi-sample files. Such a file is a renamed ZIP file with the ending
 * ".zbp" and contains all samples (in FLAC format) and a metadata description file
 * (program.xml/bank.xml).
 *
 * @author Jürgen Moßgraber
 */
public class BlissCreator extends AbstractCreator<EmptySettingsUI>
{
    private static final String                    MOD_LFO                  = "mod_lfo";

    private static final String                    TAG_VALUE                = "value";
    private static final String                    TAG_SENSE                = "sense";

    // The version number to use: 3.20.0
    private static final int                       BLISS_VERSION            = 0x31400;

    /**
     * Bliss plays all samples at 44.1 kHz, whatever the rate of their FLAC file or of their zone
     * is: samples with another rate play out of tune (or crash the plugin), therefore all samples
     * are converted to 44.1 kHz.
     */
    private static final int                       SAMPLE_RATE              = 44100;

    private static final DestinationAudioFormat    DESTINATION_AUDIO_FORMAT = new DestinationAudioFormat (new int []
    {
        16,
        24
    }, SAMPLE_RATE, true);

    private static final Map<FilterType, Integer>  FILTER_TYPE_MAP          = new EnumMap<> (FilterType.class);
    private static final Map<LfoWaveform, Integer> LFO_WAVE_FORMS           = new EnumMap<> (LfoWaveform.class);
    static
    {
        LFO_WAVE_FORMS.put (LfoWaveform.SINE, Integer.valueOf (0));
        LFO_WAVE_FORMS.put (LfoWaveform.TRIANGLE, Integer.valueOf (1));
        LFO_WAVE_FORMS.put (LfoWaveform.SAWTOOTH_UP, Integer.valueOf (2));
        LFO_WAVE_FORMS.put (LfoWaveform.SQUARE, Integer.valueOf (3));
        LFO_WAVE_FORMS.put (LfoWaveform.RANDOM, Integer.valueOf (4));

        FILTER_TYPE_MAP.put (FilterType.LOW_PASS, Integer.valueOf (1));
        FILTER_TYPE_MAP.put (FilterType.HIGH_PASS, Integer.valueOf (2));
        FILTER_TYPE_MAP.put (FilterType.BAND_PASS, Integer.valueOf (3));
        FILTER_TYPE_MAP.put (FilterType.BAND_REJECTION, Integer.valueOf (5));
    }

    private int programIndex = -1;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BlissCreator (final INotifier notifier)
    {
        super ("Bliss Preset/Bank", "ZBP", notifier, EmptySettingsUI.INSTANCE);
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return;
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);
        final Element topElement = document.createElement (BlissTag.PROGRAM);
        document.appendChild (topElement);

        this.recalculateSamplePositions (multisampleSource, SAMPLE_RATE);
        createPresetXML (document, topElement, multisampleSource);
        final Optional<String> xml = this.createXMLString (document);
        if (xml.isEmpty ())
            return;

        final File multiFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (multisampleSource.getName ()), "zbp");
        this.notifier.log ("IDS_NOTIFY_STORING", multiFile.getAbsolutePath ());

        try (final ZipOutputStream zos = new ZipOutputStream (new FileOutputStream (multiFile)))
        {
            zos.setMethod (ZipOutputStream.STORED);
            AbstractCreator.storeTextFile (zos, "program.xml", xml.get (), multisampleSource.getMetadata ().getCreationDateTime ());
            this.programIndex = 0;
            this.storeSampleFiles (zos, null, multisampleSource);
        }
        this.progress.notifyDone ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsKeySwitches ()
    {
        return true;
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
        final Optional<Document> optionalDocument = this.createXMLDocument ();
        if (optionalDocument.isEmpty ())
            return;
        final Document document = optionalDocument.get ();
        document.setXmlStandalone (true);
        final Element bankElement = document.createElement (BlissTag.BANK);
        document.appendChild (bankElement);
        final Element programsElement = XMLUtils.addElement (document, bankElement, BlissTag.PROGRAMS);

        final File bankFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (libraryName), "zbb");
        this.notifier.log ("IDS_NOTIFY_STORING", bankFile.getAbsolutePath ());

        List<IMultisampleSource> sources = multisampleSources;
        if (multisampleSources.size () > 128)
        {
            sources = multisampleSources.subList (0, 128);
            this.notifier.log ("IDS_BLISS_LIMITED_PROGRAM_TO_128");
        }

        try (final ZipOutputStream zos = new ZipOutputStream (new FileOutputStream (bankFile)))
        {
            zos.setMethod (ZipOutputStream.STORED);
            for (int i = 0; i < 128; i++)
            {
                final Element programElement = XMLUtils.addElement (document, programsElement, BlissTag.PROGRAM);
                final IMultisampleSource multisampleSource = i < sources.size () ? sources.get (i) : null;
                if (multisampleSource != null)
                    this.recalculateSamplePositions (multisampleSource, SAMPLE_RATE);
                createPresetXML (document, programElement, multisampleSource);
                this.programIndex = i;
                if (multisampleSource != null)
                    this.storeSampleFiles (zos, null, multisampleSource);
            }

            final Optional<String> xml = this.createXMLString (document);
            if (xml.isPresent ())
                AbstractCreator.storeTextFile (zos, "bank.xml", xml.get (), null);
        }
        this.progress.notifyDone ();
    }


    /**
     * Create the text of the description file.
     *
     * @param document The XML document
     * @param topElement The top element to which to add the children
     * @param multisampleSource The multi-sample
     * @throws IOException Could not access a sample
     */
    private static void createPresetXML (final Document document, final Element topElement, final IMultisampleSource multisampleSource) throws IOException
    {
        XMLUtils.setIntegerAttribute (topElement, "version", BLISS_VERSION);
        topElement.setAttribute ("name", multisampleSource == null ? "..." : multisampleSource.getName ());
        final Element zonesElement = XMLUtils.addElement (document, topElement, BlissTag.ZONES);

        int zoneIndex = 0;
        int roundRobinGroup = 0;
        if (multisampleSource != null)
        {
            final TreeSet<Integer> keySwitches = multisampleSource.getKeySwitches ();
            final Map<IGroup, Integer> roundRobinGroups = multisampleSource.getRoundRobinGroups ();
            for (final IGroup group: multisampleSource.getNonEmptyGroups (true))
            {
                final List<ISampleZone> zones = group.getSampleZones ();

                // Round robin is only supported on a group level, not on program level with
                // multiple groups
                int sequenceLength = -1;
                if (!roundRobinGroups.containsKey (group))
                {
                    for (final ISampleZone zone: zones)
                    {
                        // Bliss can only cycle through the zones. A random selection is stored as a
                        // round-robin as well, since cycling is musically much closer to it than
                        // playing all zones at once. Randomly selected zones have no sequence
                        // position, therefore all zones of the group form the sequence.
                        final PlayLogic playLogic = zone.getPlayLogic ();
                        if (playLogic == PlayLogic.RANDOM)
                            sequenceLength = Math.max (sequenceLength, zones.size ());
                        else if (playLogic == PlayLogic.ROUND_ROBIN)
                            sequenceLength = Math.max (sequenceLength, zone.getSequencePosition ());
                    }
                    if (sequenceLength > 1)
                        roundRobinGroup++;
                }

                for (int zonePosition = 0; zonePosition < zones.size (); zonePosition++)
                {
                    // A program may contain up to 128 zones
                    if (zoneIndex == 128)
                        break;
                    final ISampleZone zone = zones.get (zonePosition);
                    // Randomly selected zones have no sequence position, therefore it is derived
                    // from the position of the zone inside of its group
                    final int sequencePosition = zone.getPlayLogic () == PlayLogic.RANDOM ? zonePosition + 1 : zone.getSequencePosition ();
                    final Element zoneElement = createSampleZone (document, roundRobinGroup, sequenceLength, sequencePosition, zonesElement, zone);
                    // The zone plays only if its key-switch was the last one played in the range of
                    // all key-switches, zones without a key-switch always play
                    final int keySwitch = group.getKeySwitch ();
                    if (keySwitch >= 0)
                    {
                        XMLUtils.setIntegerAttribute (zoneElement, "sw_last", keySwitch);
                        XMLUtils.setIntegerAttribute (zoneElement, "sw_lokey", keySwitches.first ().intValue ());
                        XMLUtils.setIntegerAttribute (zoneElement, "sw_hikey", keySwitches.last ().intValue ());
                    }
                    zoneIndex++;
                }
            }
        }
        XMLUtils.setIntegerAttribute (topElement, "num_zones", zoneIndex);
    }


    /**
     * Creates the metadata for one sample zone.
     *
     * @param document The XML document
     * @param roundRobinGroup The index of the group () if it is used for round-robin
     * @param sequenceLength The sequence length for round-robin
     * @param sequencePosition The position of the zone in the round-robin sequence
     * @param multisampleElement The element where to add the sample zone information
     * @param zone Where to get the sample zone info from
     * @return The created zone element
     * @throws IOException Could not access the sample
     */
    private static Element createSampleZone (final Document document, final int roundRobinGroup, final int sequenceLength, final int sequencePosition, final Element multisampleElement, final ISampleZone zone) throws IOException
    {
        final Element zoneElement = XMLUtils.addElement (document, multisampleElement, BlissTag.ZONE);
        zoneElement.setAttribute ("name", zone.getName () + ".wav");
        zoneElement.setAttribute ("path", "");

        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
            throw new IOException ("Empty sample data in zone: " + zone.getName ());

        // The audio of a zone without a loop is converted to the sample rate of Bliss when it is
        // written, see rewriteFile; the zones with a loop were already converted, see
        // recalculateSamplePositions
        final IAudioMetadata audioMetadata = sampleData.get ().getAudioMetadata ();
        final long numSamples = (long) audioMetadata.getNumberOfSamples () * SAMPLE_RATE / audioMetadata.getSampleRate ();
        XMLUtils.setIntegerAttribute (zoneElement, "num_samples", (int) numSamples);
        XMLUtils.setIntegerAttribute (zoneElement, "sample_rate", SAMPLE_RATE);
        XMLUtils.setIntegerAttribute (zoneElement, "mp_gain", (int) Math.round (zone.getGain ()));
        XMLUtils.setDoubleAttribute (zoneElement, "vel_amp", zone.getAmplitudeVelocityModulator ().getDepth (), 2);
        // Bliss reads a missing value as 1.0, which lets the velocity morph the parameters as well;
        // only the modulation wheel morphs them, see applyLfo
        XMLUtils.setDoubleAttribute (zoneElement, "vel_mod", 0.0, 1);
        XMLUtils.setIntegerAttribute (zoneElement, "mp_pan", (int) Math.round (zone.getPanning () * 100.0));
        final int trigger;
        if (zone.isOneShot ())
            trigger = 2;
        else
            trigger = zone.getTrigger () == TriggerType.RELEASE ? 1 : 0;
        XMLUtils.setIntegerAttribute (zoneElement, "midi_trigger", trigger);
        XMLUtils.setIntegerAttribute (zoneElement, "midi_root_key", zone.getKeyRoot ());

        if (sequenceLength > 1)
        {
            XMLUtils.setIntegerAttribute (zoneElement, "seq_length", sequenceLength);
            XMLUtils.setIntegerAttribute (zoneElement, "seq_position", sequencePosition);
            XMLUtils.setIntegerAttribute (zoneElement, "res_group", roundRobinGroup);
        }

        final Element lowElement = XMLUtils.addElement (document, zoneElement, BlissTag.LOW_INPUT_RANGE);
        XMLUtils.setIntegerAttribute (lowElement, "midi_key", zone.getKeyLow ());
        XMLUtils.setIntegerAttribute (lowElement, "midi_vel", zone.getVelocityLow ());
        final Element highElement = XMLUtils.addElement (document, zoneElement, BlissTag.HIGH_INPUT_RANGE);
        XMLUtils.setIntegerAttribute (highElement, "midi_key", zone.getKeyHigh ());
        XMLUtils.setIntegerAttribute (highElement, "midi_vel", zone.getVelocityHigh ());

        final double tune = zone.getTuning ();
        final int coarseTuning = (int) Math.round (tune);
        XMLUtils.setIntegerAttribute (zoneElement, "midi_coarse_tune", coarseTuning);
        XMLUtils.setIntegerAttribute (zoneElement, "midi_fine_tune", (int) Math.round ((tune - coarseTuning) * 100.0));
        XMLUtils.setIntegerAttribute (zoneElement, "midi_keycents", (int) Math.round (zone.getKeyTracking () * 100.0));

        // Create loop. 'loop_mode' must always be written since a missing attribute is not
        // interpreted as 'no loop' but as a forward loop.
        final List<ISampleLoop> loops = zone.getLoops ();
        if (loops.isEmpty ())
            XMLUtils.setIntegerAttribute (zoneElement, "loop_mode", 0);
        else
        {
            int loopMode = 1;
            final ISampleLoop loop = loops.get (0);
            switch (loop.getType ())
            {
                case FORWARDS:
                    loopMode = 1;
                    break;
                case ALTERNATING:
                    loopMode = 2;
                    break;
                case BACKWARDS:
                    loopMode = 3;
                    break;
                default:
                    loopMode = 1;
                    break;
            }
            XMLUtils.setIntegerAttribute (zoneElement, "loop_mode", loopMode);
            XMLUtils.setIntegerAttribute (zoneElement, "loop_start", loop.getStart ());
            XMLUtils.setIntegerAttribute (zoneElement, "loop_end", loop.getEnd ());
            XMLUtils.setDoubleAttribute (zoneElement, "loop_crossfade_len", loop.getCrossfade (), 2);
        }

        // Set envelopes
        setEnvelopeModulator (document, "amp", zoneElement, zone.getAmplitudeEnvelopeModulator ());

        boolean hasModEnvelope = false;
        final IEnvelopeModulator pitchEnvelopeModulator = zone.getPitchEnvelopeModulator ();
        final double pitchDepth = pitchEnvelopeModulator.getDepth ();
        if (pitchDepth != 0)
        {
            // Must be at max. Depth is set via mod_env_dest1amt below!
            pitchEnvelopeModulator.setDepth (1);
            setEnvelopeModulator (document, "mod", zoneElement, pitchEnvelopeModulator);
            hasModEnvelope = true;
            XMLUtils.setIntegerAttribute (zoneElement, "mod_env_dest1", 2);
            setDoubleValueAttribute (document, zoneElement, "mod_env_dest1amt", pitchDepth / 2.0 + 0.5);
        }

        // Set filter
        final Optional<IFilter> filterOpt = zone.getFilter ();
        ILfoModulator cutoffModulator = null;
        if (filterOpt.isPresent ())
        {
            final IFilter filter = filterOpt.get ();
            final Integer filterIndex = FILTER_TYPE_MAP.get (filter.getType ());
            if (filterIndex != null)
            {
                XMLUtils.setIntegerAttribute (zoneElement, "flt1_type", filterIndex.intValue ());

                final Element cutoffElement = XMLUtils.addElement (document, zoneElement, "flt1_cut_frq");
                final Element resonanceElement = XMLUtils.addElement (document, zoneElement, "flt1_res_amt");

                // The [0..1] value is first squared (x²) to give it a perceptual curve, then
                // linearly mapped to 20 Hz – 22050 Hz
                final double normalizedCutoff = BlissLfoAmount.normalizeCutoff (filter.getCutoff ());
                XMLUtils.setDoubleAttribute (cutoffElement, TAG_VALUE, normalizedCutoff, 8);
                XMLUtils.setDoubleAttribute (resonanceElement, TAG_VALUE, filter.getResonance (), 8);

                final IEnvelopeModulator cutoffEnvelopeModulator = filter.getCutoffEnvelopeModulator ();
                final double cutoffDepth = cutoffEnvelopeModulator.getDepth ();
                if (cutoffDepth != 0)
                {
                    if (!hasModEnvelope)
                    {
                        // Must be at max. Depth is set via mod_env_dest1amt below!
                        cutoffEnvelopeModulator.setDepth (1);
                        setEnvelopeModulator (document, "mod", zoneElement, cutoffEnvelopeModulator);
                    }

                    XMLUtils.setIntegerAttribute (zoneElement, "mod_env_dest2", 3);
                    setDoubleValueAttribute (document, zoneElement, "mod_env_dest2amt", cutoffDepth / 2.0 + 0.5);
                }
                XMLUtils.setDoubleAttribute (zoneElement, "flt1_vel_trk", filter.getCutoffVelocityModulator ().getDepth (), 2);
                XMLUtils.setDoubleAttribute (zoneElement, "flt1_kbd_trk", filter.getCutoffKeyTracking (), 2);

                XMLUtils.setIntegerAttribute (zoneElement, "flt1_boost", 0);
                XMLUtils.setIntegerAttribute (zoneElement, "flt2_boost", 0);

                cutoffModulator = filter.getCutoffLfoModulator ();
            }
        }

        // There are 2 LFOs, the modulation wheel morphs their amount
        int lfoIndex = 0;
        final ILfoModulator ampModulator = zone.getAmplitudeLfoModulator ();
        if (ampModulator.isActive ())
            applyLfo (document, zoneElement, ++lfoIndex, ampModulator, BlissLfoAmount.DESTINATION_AMP, 0);
        final ILfoModulator pitchModulator = zone.getPitchLfoModulator ();
        if (pitchModulator.isActive ())
            applyLfo (document, zoneElement, ++lfoIndex, pitchModulator, BlissLfoAmount.DESTINATION_PITCH, 0);
        if (cutoffModulator != null && cutoffModulator.isActive () && lfoIndex < 2)
            applyLfo (document, zoneElement, lfoIndex + 1, cutoffModulator, BlissLfoAmount.DESTINATION_CUTOFF, zone.getFilter ().get ().getCutoff ());

        return zoneElement;
    }


    /** {@inheritDoc} */
    @Override
    protected boolean requiresRewrite (final DestinationAudioFormat destinationFormat)
    {
        // Bliss stores all samples in FLAC format, therefore they always need to be re-written by
        // the rewriteFile method below - which also applies the trimming of the zone start/end.
        return true;
    }


    /** {@inheritDoc} */
    @Override
    protected void rewriteFile (final IMultisampleSource multisampleSource, final ISampleZone zone, final OutputStream outputStream, final DestinationAudioFormat destinationFormat, final boolean trim) throws IOException
    {
        final Optional<ISampleData> sampleDataOpt = zone.getSampleData ();
        if (sampleDataOpt.isEmpty ())
            return;

        // compressToFLAC only ensures FLAC compatibility - the limits of the format (at most
        // 96 kHz, no 8 bit) must be applied here, together with the zone start/end trim
        ISampleData sampleData = sampleDataOpt.get ();
        final boolean trimStart = zone.getStart () > 0;
        if (trimStart || AudioFileUtils.getRequiredResampling (sampleData.getAudioMetadata (), DESTINATION_AUDIO_FORMAT).isPresent ())
        {
            this.logResampling (zone, DESTINATION_AUDIO_FORMAT);
            final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData, DESTINATION_AUDIO_FORMAT);
            if (trimStart)
                trimStartToEnd (waveFile, zone);
            sampleData = new WavFileSampleData (waveFile);
        }

        outputStream.write (AudioFileUtils.compressToFLAC (sampleData));
    }


    /** {@inheritDoc} */
    @Override
    protected String createFileName (final int zoneIndex, final ISampleZone zone)
    {
        return String.format ("program_%03d/zone_%03d.flac", Integer.valueOf (this.programIndex), Integer.valueOf (zoneIndex));
    }


    private static void setEnvelopeModulator (final Document document, final String prefix, final Element zoneElement, final IEnvelopeModulator envelopeModulator)
    {
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_amt", envelopeModulator.getDepth ());
        final IEnvelope envelope = envelopeModulator.getSource ();
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_att", normalizeTime (envelope.getAttackTime ()));
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_att_shp", normalizeSlope (envelope.getAttackSlope ()));
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_dec", normalizeTime (envelope.getHoldTime ()) + normalizeTime (envelope.getDecayTime ()));
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_dec_shp", normalizeSlope (envelope.getDecaySlope ()));
        final double sustainLevel = envelope.getSustainLevel ();
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_sus", sustainLevel < 0 ? 1 : sustainLevel);
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_rel", normalizeTime (envelope.getReleaseTime ()));
        setDoubleValueAttribute (document, zoneElement, prefix + "_env_rel_shp", normalizeSlope (envelope.getReleaseSlope ()));
    }


    private static double normalizeTime (final double seconds)
    {
        if (seconds < 0.001)
            return 0;
        return Math.pow ((seconds - 0.001) / 15.999, 0.25);
    }


    private static double normalizeLfoTime (final double seconds)
    {
        if (seconds < 0)
            return 0;
        return Math.pow (seconds / 16.0, 0.25);
    }


    // -1..1 (logarithmic..exponential) ->
    // 0..1 (0.0: concave (slow start, fast end), 0.5: linear, 1.0: convex (fast start, slow end))
    private static double normalizeSlope (final double value)
    {
        return -value / 2.0 + 0.5;
    }


    private static void setDoubleValueAttribute (final Document document, final Element parentElement, final String childElementName, final double value)
    {
        final Element childElement = XMLUtils.addElement (document, parentElement, childElementName);
        XMLUtils.setDoubleAttribute (childElement, TAG_VALUE, value, 2);
    }


    /**
     * Set the parameters of an LFO route. The modulation wheel morphs the amount of the route.
     *
     * @param document The XML document
     * @param zoneElement The zone element
     * @param lfoIndex The index of the LFO [1..2]
     * @param modulator The LFO modulator
     * @param destinationIndex The destination of the route
     * @param cutoff The cutoff frequency of the filter in Hertz, only used for the cutoff
     */
    private static void applyLfo (final Document document, final Element zoneElement, final int lfoIndex, final ILfoModulator modulator, final int destinationIndex, final double cutoff)
    {
        XMLUtils.setIntegerAttribute (zoneElement, MOD_LFO + lfoIndex + "_dest", destinationIndex);
        final Element amountElement = XMLUtils.addElement (document, zoneElement, MOD_LFO + lfoIndex + "_amt");
        XMLUtils.setDoubleAttribute (amountElement, TAG_VALUE, BlissLfoAmount.toValue (destinationIndex, modulator.getDepth (), cutoff), 6);
        XMLUtils.setDoubleAttribute (amountElement, TAG_SENSE, BlissLfoAmount.toSense (destinationIndex, modulator, cutoff), 6);

        final ILfo lfo = modulator.getSource ();
        XMLUtils.setIntegerAttribute (zoneElement, MOD_LFO + lfoIndex + "_type", LFO_WAVE_FORMS.getOrDefault (lfo.getWaveform (), Integer.valueOf (0)).intValue ());
        setDoubleValueAttribute (document, zoneElement, MOD_LFO + lfoIndex + "_del", normalizeLfoTime (lfo.getDelay ()));
        double startPhase = lfo.isKeySync () ? lfo.getStartPhase () : 1.0;
        if (startPhase < 0)
            startPhase = 1.0;
        setDoubleValueAttribute (document, zoneElement, MOD_LFO + lfoIndex + "_phs", startPhase);
        final Element rateElement = XMLUtils.addElement (document, zoneElement, MOD_LFO + lfoIndex + "_rat");
        XMLUtils.setDoubleAttribute (rateElement, TAG_VALUE, lfoFrequencyToRate (lfo.getRate ()), 4);
    }


    private static double lfoFrequencyToRate (final double hz)
    {
        if (hz < 0)
            return 0.7;
        return 1 + (Math.log (hz / 220.5) / Math.log (2)) / 14;
    }
}
