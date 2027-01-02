// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigParameters;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigPresetCreator;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigSamplerWriter;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigSamplerWriter.StoredSample;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;
import de.mossgrabers.tools.ui.Functions;


/**
 * Creates the Samplers and Drum Machines of a project. The samples are stored in the folder of the
 * project.
 *
 * @author Jürgen Moßgraber
 */
class BitwigInstrumentWriter extends BitwigPresetCreator
{
    /** Zones with more keys are not intended for a single pad. */
    private static final int          MAXIMUM_PAD_KEYS = 12;
    private static final int          PAD_ROOT_KEY     = 60;
    private static final int          FIRST_NOTE       = 36;
    private static final int          VISIBLE_PADS     = 16;

    private final BooleanSupplier     isProjectCancelled;
    private final File                projectFolder;
    private final BitwigSamplerWriter samplerWriter;


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param isProjectCancelled True if the conversion of the project was cancelled
     * @param projectFolder The folder of the project
     */
    BitwigInstrumentWriter (final INotifier notifier, final BooleanSupplier isProjectCancelled, final File projectFolder)
    {
        super (notifier);
        this.isProjectCancelled = isProjectCancelled;
        this.projectFolder = projectFolder;
        // All Samplers use the same instance, which creates unique names for the samples
        this.samplerWriter = new BitwigSamplerWriter (notifier, (_, zone, path) -> this.storeSample (zone, path));
    }


    /** {@inheritDoc} */
    @Override
    public boolean isCancelled ()
    {
        return this.isProjectCancelled.getAsBoolean ();
    }


    /**
     * Create a Sampler and store its samples.
     *
     * @param instrument The sound
     * @return The device
     * @throws IOException Could not store the samples
     */
    BitwigObject createSampler (final IInstrumentSource instrument) throws IOException
    {
        return this.createSampler (this.prepareSource (instrument));
    }


    private BitwigObject createSampler (final IMultisampleSource multisampleSource) throws IOException
    {
        // The copy gets new unique IDs, which must not be identical in several devices
        final BitwigObject sampler = BitwigSamplerWriter.loadTemplate ().getRootObject ().getObject (BitwigTag.PRESET_DEVICE).copy ();
        this.samplerWriter.fillSampler (sampler, multisampleSource);
        return sampler;
    }


    private IMultisampleSource prepareSource (final IInstrumentSource instrument) throws IOException
    {
        instrument.clipKeyRange ();
        final IMultisampleSource multisampleSource = instrument.getMultisampleSource ();
        this.combineStereoSamples (multisampleSource);
        applySettings (instrument, multisampleSource.getGroups ());
        return multisampleSource;
    }


    /**
     * Create a Drum Machine with one Sampler for each pad and store its samples.
     *
     * @param instrument The drum kit
     * @param drumMachine The device to fill, which contains 1 pad and 1 choke
     * @return The device. This is a Sampler if the zones cannot be distributed to pads
     * @throws IOException Could not store the samples
     */
    BitwigObject createDrumMachine (final IInstrumentSource instrument, final BitwigObject drumMachine) throws IOException
    {
        final IMultisampleSource multisampleSource = this.prepareSource (instrument);
        final List<IGroup> groups = multisampleSource.getNonEmptyGroups (false);
        if (!hasPads (groups))
            return this.createSampler (multisampleSource);

        final BitwigObject padsObject = new BitwigParameters (drumMachine, BitwigTag.DEVICE_CONTENTS).get (BitwigTag.PARAM_DRUM_PADS);
        final List<BitwigObject> pads = padsObject.getObjects (BitwigTag.DRUM_PAD_LIST);
        final BitwigObject padTemplate = pads.removeFirst ();
        // The notes of the pads by their exclusive group
        final Map<Integer, Set<Integer>> exclusiveGroups = new TreeMap<> ();
        int lowestNote = -1;
        for (int note = 0; note < 128; note++)
        {
            if (this.isCancelled ())
                break;
            final List<ISampleZone> zones = createPadZones (groups, note, exclusiveGroups);
            if (zones.isEmpty ())
                continue;
            final String name = getPadName (groups, note);
            if (zones.stream ().allMatch (zone -> zone.getTrigger () == TriggerType.RELEASE))
            {
                this.notifier.logError ("IDS_BITWIG_SAMPLER_SETTINGS_NOT_WRITTEN", name, Functions.getMessage ("IDS_BITWIG_SAMPLER_RELEASE_SAMPLES"));
                continue;
            }
            if (lowestNote < 0)
                lowestNote = note;

            final IMultisampleSource padSource = new DefaultMultisampleSource (multisampleSource.getSourceFile (), new String []
            {
                name
            }, name);
            padSource.setGroups (Collections.singletonList (new DefaultGroup (zones)));

            final BitwigObject pad = padTemplate.copy ();
            pad.set (BitwigTag.NAME, "PAD" + note);
            pad.set (BitwigTag.DRUM_PAD_NOTE, Integer.valueOf (note));
            pad.getObject (BitwigTag.DRUM_PAD_CHAIN).getObjects (BitwigTag.CHAIN_DEVICES).add (this.createSampler (padSource));
            pads.add (pad);
        }

        if (lowestNote < FIRST_NOTE || lowestNote >= FIRST_NOTE + VISIBLE_PADS)
            padsObject.set (BitwigTag.DRUM_FIRST_NOTE, Integer.valueOf (Math.max (0, lowestNote - lowestNote % 4)));
        createChokes (padsObject.getObjects (BitwigTag.DRUM_CHOKE_LIST), exclusiveGroups);
        drumMachine.set (BitwigTag.DEVICE_PRESET_NAME, multisampleSource.getName ());
        return drumMachine;
    }


    /**
     * Check if all zones can be distributed to pads.
     *
     * @param groups The groups with the zones
     * @return False if there is a zone with a large key range or a key-switch
     */
    private static boolean hasPads (final List<IGroup> groups)
    {
        for (final IGroup group: groups)
        {
            if (group.getKeySwitch () >= 0)
                return false;
            for (final ISampleZone zone: group.getSampleZones ())
                if (zone.getKeyLow () < 0 || zone.getKeyHigh () - zone.getKeyLow () >= MAXIMUM_PAD_KEYS)
                    return false;
        }
        return !groups.isEmpty ();
    }


    /**
     * Create the zones of a pad. They have no key tracking, therefore the pad can be moved to
     * another note.
     *
     * @param groups The groups with the zones of the kit
     * @param note The note of the pad
     * @param exclusiveGroups Where to add the note if the zones have an exclusive group
     * @return The zones, empty if there is no sound for the note
     */
    private static List<ISampleZone> createPadZones (final List<IGroup> groups, final int note, final Map<Integer, Set<Integer>> exclusiveGroups)
    {
        final List<ISampleZone> padZones = new ArrayList<> ();
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (note < zone.getKeyLow () || note > zone.getKeyHigh () || zone.getSampleData ().isEmpty ())
                    continue;
                final ISampleZone padZone = new DefaultSampleZone (zone);
                padZone.setSampleData (zone.getSampleData ().get ());
                final int keyRoot = zone.getKeyRoot () < 0 ? zone.getKeyLow () : zone.getKeyRoot ();
                padZone.setTuning (zone.getTuning () + (note - keyRoot) * zone.getKeyTracking ());
                padZone.setKeyTracking (0);
                padZone.setKeyRoot (PAD_ROOT_KEY);
                padZone.setKeyLow (0);
                padZone.setKeyHigh (127);
                padZone.setNoteCrossfadeLow (0);
                padZone.setNoteCrossfadeHigh (0);
                if (zone.getExclusiveGroup () > 0)
                    exclusiveGroups.computeIfAbsent (Integer.valueOf (zone.getExclusiveGroup ()), _ -> new TreeSet<> ()).add (Integer.valueOf (note));
                padZone.setExclusiveGroup (0);
                padZones.add (padZone);
            }
        return padZones;
    }


    /**
     * Get the name of a pad. If a group only contains zones of this pad, it is the name of the
     * group, otherwise the one of the first zone.
     *
     * @param groups The groups with the zones of the kit
     * @param note The note of the pad
     * @return The name
     */
    private static String getPadName (final List<IGroup> groups, final int note)
    {
        String zoneName = null;
        for (final IGroup group: groups)
        {
            boolean isPadGroup = group.getName () != null && !group.getName ().isBlank ();
            boolean hasNote = false;
            for (final ISampleZone zone: group.getSampleZones ())
            {
                isPadGroup &= zone.getKeyLow () == note && zone.getKeyHigh () == note;
                if (note < zone.getKeyLow () || note > zone.getKeyHigh ())
                    continue;
                hasNote = true;
                if (zoneName == null)
                    zoneName = zone.getName ();
            }
            if (isPadGroup && hasNote)
                return group.getName ();
        }
        return zoneName == null ? "" : zoneName;
    }


    /**
     * All pads of an exclusive group stop each other.
     *
     * @param chokes Where to add the chokes, contains 1 as the template
     * @param exclusiveGroups The notes of the pads by their exclusive group
     */
    private static void createChokes (final List<BitwigObject> chokes, final Map<Integer, Set<Integer>> exclusiveGroups)
    {
        final BitwigObject template = chokes.removeFirst ();
        for (final Set<Integer> notes: exclusiveGroups.values ())
            for (final Integer source: notes)
                for (final Integer target: notes)
                    if (!source.equals (target))
                    {
                        final BitwigObject choke = template.copy ();
                        choke.set (BitwigTag.CHOKE_SOURCE, source);
                        choke.set (BitwigTag.CHOKE_TARGET, target);
                        chokes.add (choke);
                    }
    }


    /**
     * The settings of the instrument are applied to the zones, since the Sampler has no matching
     * ones.
     *
     * @param instrument The instrument
     * @param groups The groups
     */
    private static void applySettings (final IInstrumentSource instrument, final List<IGroup> groups)
    {
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
            {
                zone.setGain (zone.getGain () + instrument.getGain ());
                zone.setPanning (Math.clamp (zone.getPanning () + instrument.getPanning (), -1, 1));
                zone.setTuning (zone.getTuning () + instrument.getTranspose () + instrument.getTuning () / 100.0);
            }
    }


    private StoredSample storeSample (final ISampleZone zone, final String path) throws IOException
    {
        final File file = new File (this.projectFolder, path);
        final MessageDigest digest = BitwigProjectDestination.createDigest ();
        try (final OutputStream out = new DigestOutputStream (new BufferedOutputStream (new FileOutputStream (file)), digest))
        {
            zone.getSampleData ().get ().writeSample (out);
        }
        return new StoredSample (file.length (), digest.digest ());
    }
}
