// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.dream;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.convertwithmoss.format.dream.Dream94bFile.Program;
import de.mossgrabers.convertwithmoss.format.dream.Dream94bFile.SampleBlock;
import de.mossgrabers.convertwithmoss.format.dream.Dream94bFile.Zone;
import de.mossgrabers.tools.FileUtils;


/**
 * Detects and reads the sound banks of the Dream SAM9407 synthesizer chip (*.94b), used by sound
 * cards like the Guillemot Maxi Studio ISIS, Terratec EWS64 and Hoontech SoundTrack. Each program
 * and each drum set of the bank becomes a multi-sample. The format is not documented and was
 * reverse-engineered; samples, key and velocity ranges, layers, loops and tuning are converted but
 * not the envelopes, filter and other sound parameters, which are not decoded.
 *
 * @author Jürgen Moßgraber
 */
public class Dream94bDetector extends AbstractDetector<MetadataSettingsUI>
{
    /**
     * The root key in cents of a sample with a pitch of 0. Not documented, measured on the pitch of
     * the samples of several banks.
     */
    private static final double ROOT_CENTS_AT_PITCH_0 = 6480;
    /** Samples which are played once end with a short loop. */
    private static final int    MAX_ONE_SHOT_LOOP     = 16;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Dream94bDetector (final INotifier notifier)
    {
        super ("Dream SAM9407 Sound Bank", "Dream94b", notifier, new MetadataSettingsUI ("Dream94b"), ".94b");
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        if (this.waitForDelivery ())
            return Collections.emptyList ();

        final Dream94bFile bankFile;
        try
        {
            bankFile = new Dream94bFile (Files.readAllBytes (sourceFile.toPath ()));
        }
        catch (final IOException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
        if (bankFile.isTruncated ())
            this.notifier.logError ("IDS_DREAM94B_TRUNCATED", sourceFile.getName ());

        final String bankName = bankFile.getName ().isBlank () ? FileUtils.getNameWithoutType (sourceFile) : bankFile.getName ();
        final List<Program> instruments = bankFile.getInstruments ();
        final List<Program> drumSets = bankFile.getDrumSets ();
        final boolean isSingle = instruments.size () + drumSets.size () == 1;

        final List<IMultisampleSource> multisampleSources = new ArrayList<> ();
        final Map<SampleBlock, ISampleData> sampleDataCache = new HashMap<> ();
        // Program variations of the GM banks often use the same instrument
        final Set<Integer> convertedOffsets = new HashSet<> ();
        int missingSamples = 0;
        for (final Program program: instruments)
        {
            if (!convertedOffsets.add (Integer.valueOf (program.offset ())))
                continue;
            final String name = isSingle ? bankName : String.format ("%s %03d-%03d", bankName, Integer.valueOf (program.bank ()), Integer.valueOf (program.number () + 1));
            missingSamples += this.createMultisample (sourceFile, name, bankFile, bankFile.getZones (program.offset ()), sampleDataCache, multisampleSources);
        }
        for (final Program drumSet: drumSets)
        {
            if (!convertedOffsets.add (Integer.valueOf (drumSet.offset ())))
                continue;
            final String name = isSingle ? bankName : String.format ("%s Drums %03d", bankName, Integer.valueOf (drumSet.number () + 1));
            missingSamples += this.createMultisample (sourceFile, name, bankFile, bankFile.getDrumSetZones (drumSet.offset ()), sampleDataCache, multisampleSources);
        }

        if (missingSamples > 0)
            this.notifier.logError ("IDS_DREAM94B_MISSING_SAMPLES", Integer.toString (missingSamples));
        if (multisampleSources.isEmpty ())
            this.notifier.logError ("IDS_DREAM94B_NO_INSTRUMENTS", sourceFile.getName ());
        return multisampleSources;
    }


    /**
     * Create the multi-sample of a program or drum set. Zones which overlap a zone of a layer (in
     * keys and velocities) start a new layer.
     *
     * @param sourceFile The file of the bank
     * @param name The name of the multi-sample
     * @param bankFile The bank
     * @param zones The zones of the program or drum set
     * @param sampleDataCache The samples which were already created, zones can share samples
     * @param multisampleSources Where to add the multi-sample
     * @return The number of zones whose sample could not be found
     */
    private int createMultisample (final File sourceFile, final String name, final Dream94bFile bankFile, final List<Zone> zones, final Map<SampleBlock, ISampleData> sampleDataCache, final List<IMultisampleSource> multisampleSources)
    {
        int missingSamples = 0;
        final List<List<Zone>> layers = new ArrayList<> ();
        for (final Zone zone: zones)
        {
            if (zone.sample ().isEmpty ())
            {
                missingSamples++;
                continue;
            }
            Optional<List<Zone>> layer = layers.stream ().filter (l -> l.stream ().noneMatch (other -> overlaps (zone, other))).findFirst ();
            if (layer.isEmpty ())
            {
                layer = Optional.of (new ArrayList<> ());
                layers.add (layer.get ());
            }
            layer.get ().add (zone);
        }
        if (layers.isEmpty ())
            return missingSamples;

        final List<IGroup> groups = new ArrayList<> ();
        int zoneCounter = 1;
        for (int i = 0; i < layers.size (); i++)
        {
            final IGroup group = new DefaultGroup ("Layer " + (i + 1));
            for (final Zone zone: layers.get (i))
            {
                final SampleBlock sample = zone.sample ().get ();
                final ISampleData sampleData = sampleDataCache.computeIfAbsent (sample, s -> new InMemorySampleData (new DefaultAudioMetadata (1, Dream94bFile.SAMPLE_RATE, 16, s.end () - s.start () + 1), bankFile.getSampleData (s)));
                group.addSampleZone (createSampleZone (String.format ("%s %03d", name, Integer.valueOf (zoneCounter)), zone, sample, sampleData));
                zoneCounter++;
            }
            groups.add (group);
        }
        multisampleSources.add (this.createMultisampleSource (sourceFile, name, groups));
        return missingSamples;
    }


    /**
     * Create a sample zone.
     *
     * @param zoneName The name of the zone
     * @param zone The zone of the bank
     * @param sample The sample of the zone
     * @param sampleData The audio of the sample
     * @return The sample zone
     */
    private static ISampleZone createSampleZone (final String zoneName, final Zone zone, final SampleBlock sample, final ISampleData sampleData)
    {
        final ISampleZone sampleZone = new DefaultSampleZone (zoneName, zone.keyLow (), zone.keyHigh ());
        sampleZone.setVelocityLow (zone.velocityLow ());
        sampleZone.setVelocityHigh (zone.velocityHigh ());
        sampleZone.setSampleData (sampleData);
        final int length = sample.end () - sample.start () + 1;
        sampleZone.setStart (0);
        sampleZone.setStop (length - 1);

        final double cents = ROOT_CENTS_AT_PITCH_0 - sample.pitch () * 100.0 / 256.0;
        final int rootKey = (int) Math.round (cents / 100.0);
        sampleZone.setKeyRoot (Math.clamp (rootKey, 0, 127));
        sampleZone.setTuning ((rootKey * 100.0 - cents) / 100.0);

        // A loop which starts in front of the sample uses an unknown play mode
        final int loopStart = sample.loopStart () - sample.start ();
        if (loopStart < 0)
            return sampleZone;
        if (length - loopStart <= MAX_ONE_SHOT_LOOP)
            sampleZone.setOneShot (true);
        else
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setType (LoopType.FORWARDS);
            loop.setStart (loopStart);
            loop.setEnd (length - 1);
            sampleZone.addLoop (loop);
        }
        return sampleZone;
    }


    /**
     * Test if the key and velocity ranges of two zones overlap.
     *
     * @param zone1 The first zone
     * @param zone2 The second zone
     * @return True if they overlap
     */
    private static boolean overlaps (final Zone zone1, final Zone zone2)
    {
        return zone1.keyLow () <= zone2.keyHigh () && zone2.keyLow () <= zone1.keyHigh () && zone1.velocityLow () <= zone2.velocityHigh () && zone2.velocityLow () <= zone1.velocityHigh ();
    }
}
