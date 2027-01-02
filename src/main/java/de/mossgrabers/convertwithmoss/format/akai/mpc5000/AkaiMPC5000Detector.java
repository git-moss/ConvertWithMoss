// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.format.akai.AkaiEnvelopeTime;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPCLfo;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects Akai MPC5000 program files. Files must end with <i>.50s</i> (drum program) or <i>.50k</i>
 * (keygroup program).
 *
 * @author Jürgen Moßgraber
 */
public class AkaiMPC5000Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final int MAX_MUTE_GROUP   = 32;
    private static final int DEFAULT_ROOT_KEY = 60;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public AkaiMPC5000Detector (final INotifier notifier)
    {
        super ("Akai MPC5000", "MPC5000", notifier, new MetadataSettingsUI ("MPC5000"), ".50s", ".50k");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        try
        {
            final AkaiMPC5000Program program = new AkaiMPC5000Program (Files.readAllBytes (sourceFile.toPath ()));
            final List<IGroup> groups = this.createGroups (program, sourceFile.getParentFile ());
            if (groups.isEmpty ())
            {
                this.notifier.logError ("IDS_MPC5000_NO_SAMPLES", sourceFile.getName ());
                return Collections.emptyList ();
            }
            final String programName = FileUtils.getNameWithoutType (sourceFile).trim ();
            return Collections.singletonList (this.createMultisampleSource (sourceFile, programName, groups));
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }


    /**
     * Create the groups of a program. The first one contains the zones of all pads or keygroups.
     * Pads which are triggered by another pad are additionally mapped to the note of that pad. They
     * are in their own groups since the zone play of each pad works independently.
     *
     * @param program The program
     * @param folder The folder which contains the samples
     * @return The groups, empty if there is no sample
     * @throws IOException Could not read a sample
     */
    private List<IGroup> createGroups (final AkaiMPC5000Program program, final File folder) throws IOException
    {
        final Set<String> missingSamples = new TreeSet<> ();
        final Set<Integer> unknownFilterTypes = new TreeSet<> ();
        boolean hasSynchronizedLfo = false;
        final List<IGroup> groups = new ArrayList<> ();

        final List<AkaiMPC5000Pad> pads = program.getPads ();
        final IGroup mainGroup = new DefaultGroup ();
        groups.add (mainGroup);
        for (final AkaiMPC5000Pad pad: pads)
        {
            this.addSampleZones (mainGroup, pad, pad, program, folder, missingSamples);
            if (hasSamples (pad))
            {
                final int filterType = pad.getFilter ().type ();
                if (filterType != AkaiMPC5000Filter.TYPE_LOW_PASS)
                    unknownFilterTypes.add (Integer.valueOf (filterType));
                if (pad.getLfo ().isActive () && pad.getLfo ().sync () != 0)
                    hasSynchronizedLfo = true;
            }

            // The triggered pads do not trigger further pads
            final List<Integer> simultaneousPads = pad.getSimultaneousPads ();
            for (int i = 0; i < simultaneousPads.size (); i++)
            {
                final int padIndex = simultaneousPads.get (i).intValue ();
                if (padIndex >= pads.size ())
                    continue;
                while (groups.size () <= i + 1)
                    groups.add (new DefaultGroup ("Simult " + groups.size ()));
                this.addSampleZones (groups.get (i + 1), pads.get (padIndex), pad, program, folder, missingSamples);
            }
        }

        for (final Integer filterType: unknownFilterTypes)
            this.notifier.logError ("IDS_MPC5000_UNKNOWN_FILTER_TYPE", filterType.toString ());
        if (hasSynchronizedLfo)
            this.notifier.logError ("IDS_MPC5000_SYNCHRONIZED_LFO");

        groups.removeIf (group -> group.getSampleZones ().isEmpty ());
        return groups;
    }


    /**
     * Create the zones of all layers of a pad or keygroup.
     *
     * @param group The group to which to add the zones
     * @param pad The pad which contains the samples
     * @param triggerPad The pad which plays the samples, its keys are used
     * @param program The program which contains the pad
     * @param folder The folder which contains the samples
     * @param missingSamples The names of the samples which are already known to be missing or
     *            broken
     * @throws IOException Could not read a sample
     */
    private void addSampleZones (final IGroup group, final AkaiMPC5000Pad pad, final AkaiMPC5000Pad triggerPad, final AkaiMPC5000Program program, final File folder, final Set<String> missingSamples) throws IOException
    {
        final boolean isKeygroup = program.isKeygroupProgram ();
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final AkaiMPC5000Layer layer: pad.getLayers ())
        {
            if (!layer.isUsed ())
                continue;
            final Optional<ISampleZone> zoneOpt = this.createSampleZone (pad, layer, program, folder, missingSamples);
            if (zoneOpt.isEmpty ())
                continue;
            final ISampleZone zone = zoneOpt.get ();
            zone.setKeyLow (triggerPad.getKeyLow ());
            zone.setKeyHigh (triggerPad.getKeyHigh ());
            if (zone.getKeyRoot () < 0)
                zone.setKeyRoot (isKeygroup ? DEFAULT_ROOT_KEY : triggerPad.getKeyLow ());
            zones.add (zone);
        }

        applyZonePlay (zones, pad.getZonePlay ());
        for (final ISampleZone zone: zones)
            group.addSampleZone (zone);
    }


    /**
     * Set the play logic of the layers of a pad or keygroup. The velocity ranges only select the
     * layers if the zone play is set to velocity. They are still stored for the other ones but need
     * to be ignored.
     *
     * @param zones The zones of the pad or keygroup
     * @param zonePlay The zone play
     */
    private static void applyZonePlay (final List<ISampleZone> zones, final int zonePlay)
    {
        if (zonePlay != AkaiMPC5000Pad.ZONE_PLAY_RANDOM && zonePlay != AkaiMPC5000Pad.ZONE_PLAY_CYCLE)
            return;

        for (int i = 0; i < zones.size (); i++)
        {
            final ISampleZone zone = zones.get (i);
            zone.setVelocityLow (0);
            zone.setVelocityHigh (127);
            if (zones.size () > 1)
            {
                zone.setPlayLogic (zonePlay == AkaiMPC5000Pad.ZONE_PLAY_RANDOM ? PlayLogic.RANDOM : PlayLogic.ROUND_ROBIN);
                zone.setSequencePosition (i + 1);
            }
        }
    }


    private Optional<ISampleZone> createSampleZone (final AkaiMPC5000Pad pad, final AkaiMPC5000Layer layer, final AkaiMPC5000Program program, final File folder, final Set<String> missingSamples) throws IOException
    {
        final boolean isKeygroup = program.isKeygroupProgram ();

        // The same sample can be used several times, report a problem only once
        final String sampleName = layer.sampleName ();
        if (missingSamples.contains (sampleName))
            return Optional.empty ();
        final File sampleFile = findFileIgnoreCase (folder, sampleName + ".wav");
        if (!AudioFileUtils.checkSampleFile (sampleFile, this.notifier))
        {
            missingSamples.add (sampleName);
            return Optional.empty ();
        }

        final WavFileSampleData sampleData = new WavFileSampleData (sampleFile);
        final ISampleZone zone = new DefaultSampleZone (sampleName, sampleData);

        // The loops are only stored in the samples and are ignored in the play mode ONE SHOT
        final boolean isOneShot = layer.isOneShot ();
        if (isKeygroup)
            zone.setKeyRoot (layer.rootKey ());
        sampleData.addZoneData (zone, true, !isOneShot);
        zone.setOneShot (isOneShot);

        zone.setVelocityLow (layer.velocityLow ());
        zone.setVelocityHigh (layer.velocityHigh ());
        zone.setExclusiveGroup (Math.clamp (pad.getMuteGroup (), 0, MAX_MUTE_GROUP));

        // A pad always plays its sample with the original pitch
        zone.setTuning (isKeygroup ? zone.getTuning () + layer.tuning () + program.getTranspose () : layer.tuning ());
        zone.setKeyTracking (isKeygroup && layer.isKeyTracking () ? 1 : 0);

        zone.setGain (MathUtils.valueToDb (program.getLevel () * pad.getLevel () * layer.level ()));
        zone.setPanning (Math.clamp ((program.getPanning () + pad.getPanning () + layer.panning () - 1.5) * 2.0, -1.0, 1.0));
        zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (pad.getVelocityToLevel (), 0.0, 1.0));

        final IAudioMetadata audioMetadata = sampleData.getAudioMetadata ();
        final double sampleLength = audioMetadata.getNumberOfSamples () / (double) audioMetadata.getSampleRate ();
        zone.getAmplitudeEnvelopeModulator ().setSource (convertEnvelope (pad.getAmplitudeEnvelope (), isOneShot, sampleLength));

        final Optional<IFilter> filter = createFilter (pad);
        if (filter.isPresent ())
            zone.setFilter (filter.get ());

        applyLfo (zone, pad.getLfo ());

        return Optional.of (zone);
    }


    /**
     * Convert an envelope.
     *
     * @param mpcEnvelope The envelope to convert
     * @param isOneShot True if the sample is played up to its end regardless of a note-off
     * @param sampleLength The length of the sample in seconds
     * @return The converted envelope
     */
    private static IEnvelope convertEnvelope (final AkaiMPC5000Envelope mpcEnvelope, final boolean isOneShot, final double sampleLength)
    {
        final IEnvelope envelope = new DefaultEnvelope ();
        envelope.setDelayTime (toSeconds (mpcEnvelope.delay ()));
        envelope.setAttackTime (toSeconds (mpcEnvelope.attack ()));

        if (isOneShot)
        {
            // The sustain parameters have no effect and a note-off is ignored
            envelope.setSustainLevel (1.0);
            envelope.setReleaseTime (sampleLength);
            return envelope;
        }

        double decay = toSeconds (mpcEnvelope.decay ());
        double sustainLevel = Math.clamp (mpcEnvelope.sustainLevel (), 0.0, 1.0);
        final double sustainDecay = mpcEnvelope.sustainDecay ();
        if (sustainLevel > 0 && sustainDecay < 1)
        {
            // The sound fades out from the sustain level while the note is held. There is no such
            // stage, therefore it is added to the decay
            decay += toSeconds (sustainDecay);
            sustainLevel = 0;
        }
        envelope.setDecayTime (decay);
        envelope.setSustainLevel (sustainLevel);
        envelope.setReleaseTime (toSeconds (mpcEnvelope.release ()));
        return envelope;
    }


    /**
     * Create the filter.
     *
     * @param pad The pad
     * @return The filter if it has an effect
     */
    private static Optional<IFilter> createFilter (final AkaiMPC5000Pad pad)
    {
        // The filter is always active but a fully opened low-pass has no effect. The cutoff can
        // only be lowered by the envelope and the LFO
        final AkaiMPC5000Filter mpcFilter = pad.getFilter ();
        final double cutoff = Math.clamp (mpcFilter.cutoff (), 0.0, 1.0);
        final double resonance = Math.clamp (mpcFilter.resonance (), 0.0, 1.0);
        final boolean hasEffect = cutoff < 1 || resonance > 0 || mpcFilter.envelopeAmount () < 0 || pad.getLfo ().cutoff () > 0;
        if (mpcFilter.type () != AkaiMPC5000Filter.TYPE_LOW_PASS || !hasEffect)
            return Optional.empty ();

        final IFilter filter = new DefaultFilter (FilterType.LOW_PASS, mpcFilter.getPoles (), Math.min (MathUtils.denormalizeCutoff (cutoff), IFilter.MAX_FREQUENCY), resonance);
        filter.getCutoffVelocityModulator ().setDepth (Math.clamp (mpcFilter.velocityToCutoff (), -1.0, 1.0));
        final double envelopeAmount = Math.clamp (mpcFilter.envelopeAmount (), -1.0, 1.0);
        if (envelopeAmount != 0)
        {
            final IEnvelopeModulator envelopeModulator = filter.getCutoffEnvelopeModulator ();
            envelopeModulator.setDepth (envelopeAmount);
            envelopeModulator.setSource (convertEnvelope (mpcFilter.envelope (), false, 0));
        }
        return Optional.of (filter);
    }


    /**
     * Apply the LFO to the pitch, the level and the filter cutoff. The MPC software copies the
     * values unchanged, therefore the same scaling is used.
     *
     * @param zone The zone
     * @param mpcLfo The LFO
     */
    private static void applyLfo (final ISampleZone zone, final AkaiMPC5000Lfo mpcLfo)
    {
        if (!mpcLfo.isActive () || mpcLfo.sync () != 0)
            return;

        final ILfo lfo = MPCLfo.createLfo (mpcLfo.getLfoWaveform (), mpcLfo.rate (), true);
        final double wheelShare = mpcLfo.wheelShare ();
        MPCLfo.setLfoModulator (zone.getPitchLfoModulator (), lfo, mpcLfo.pitch (), MPCLfo.PITCH_SCALE, wheelShare);
        MPCLfo.setLfoModulator (zone.getAmplitudeLfoModulator (), lfo, mpcLfo.level (), MPCLfo.VOLUME_SCALE, wheelShare);
        final Optional<IFilter> filter = zone.getFilter ();
        if (filter.isPresent ())
            MPCLfo.setLfoModulator (filter.get ().getCutoffLfoModulator (), lfo, mpcLfo.cutoff (), MPCLfo.CUTOFF_SCALE, wheelShare);
    }


    private static boolean hasSamples (final AkaiMPC5000Pad pad)
    {
        for (final AkaiMPC5000Layer layer: pad.getLayers ())
            if (layer.isUsed ())
                return true;
        return false;
    }


    /**
     * Convert the time of an envelope stage. The curve of the MPC5000 is not known, therefore the
     * one of the other Akai samplers is used.
     *
     * @param value The value in the range of [0..1]
     * @return The time in seconds
     */
    private static double toSeconds (final double value)
    {
        return value <= 0 ? 0 : AkaiEnvelopeTime.toSecondsS5000 ((int) Math.round (value * 100.0));
    }
}
