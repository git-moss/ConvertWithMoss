// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.enumeration.TriggerType;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.convertwithmoss.core.utils.SampleNames;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;
import de.mossgrabers.convertwithmoss.format.reaper.model.ReaperProject;
import de.mossgrabers.convertwithmoss.format.reaper.model.VstChunk;
import de.mossgrabers.tools.ui.Functions;


/**
 * Converts multi-samples and drum kits to ReaSamplOmatic5000 plug-ins. Each of them can only play 1
 * sample, therefore a plug-in is necessary for each sample zone.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperInstrumentWriter extends AbstractWavCreator<WavChunkSettingsUI>
{
    /** Prevents clicks if there is no release. */
    private static final double     MINIMUM_RELEASE = 0.003;
    /** Shorter delays of the envelope are not audible. */
    private static final double     MAXIMUM_DELAY   = 0.01;
    private static final double     TOLERANCE       = 0.0001;
    /** A low pass filter with this frequency in Hertz does not change the sound. */
    private static final double     OPEN_FREQUENCY  = 19000;

    private final BooleanSupplier   isProjectCancelled;
    private final SampleNames       sampleNames     = new SampleNames ();
    private final String            samplePath;
    private final boolean           useMidiChannel;
    private final List<SampleGroup> samples         = new ArrayList<> ();


    /**
     * The samples of a track.
     *
     * @param multisampleSource The multi-sample
     * @param zones The zones with the samples
     */
    private record SampleGroup (IMultisampleSource multisampleSource, List<ISampleZone> zones)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     *
     * @param notifier For logging
     * @param isProjectCancelled Returns true if the conversion was cancelled
     * @param settings The settings for writing the samples
     * @param samplePath The path to add to the names of the samples in the plug-ins. Reaper
     *            searches relative paths in the folder of the project, which is not possible for a
     *            track template
     * @param useMidiChannel True to play only the notes on the MIDI channel of the instrument. In a
     *            song, the notes of a track can be on another channel
     */
    public ReaperInstrumentWriter (final INotifier notifier, final BooleanSupplier isProjectCancelled, final WavChunkSettingsUI settings, final String samplePath, final boolean useMidiChannel)
    {
        super ("Reaper", "ReaperSampler", notifier, settings);
        this.isProjectCancelled = isProjectCancelled;
        this.samplePath = samplePath;
        this.useMidiChannel = useMidiChannel;
    }


    /** {@inheritDoc} */
    @Override
    public boolean isCancelled ()
    {
        return this.isProjectCancelled.getAsBoolean ();
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        // Only used to create the plug-ins
        throw new UnsupportedOperationException ();
    }


    /**
     * Check if a file name is already used by a sample.
     *
     * @param fileName The name, upper and lower case is ignored
     * @return True if it is used
     */
    public boolean isUsed (final String fileName)
    {
        return this.samples.stream ().anyMatch (group -> group.zones.stream ().anyMatch (zone -> (zone.getName () + this.getSampleFileEnding ()).equalsIgnoreCase (fileName)));
    }


    /**
     * Add the plug-ins for an instrument to a track.
     *
     * @param trackChunk The track, must not contain any plug-ins yet
     * @param trackName The name of the track for logging
     * @param instrument The instrument
     * @return The factor by which the volume of the track must be increased since the plug-ins
     *         could not play the sound loud enough, 1 if they can
     * @throws IOException Could not read the samples
     */
    public double addSamplers (final Chunk trackChunk, final String trackName, final IInstrumentSource instrument) throws IOException
    {
        instrument.clipKeyRange ();
        final IMultisampleSource multisampleSource = instrument.getMultisampleSource ();
        final List<ISampleZone> zones = new ArrayList<> (multisampleSource.getAllSampleZones (false));
        zones.removeIf (zone -> zone.getSampleData ().isEmpty ());

        final TreeSet<String> lostSettings = new TreeSet<> ();
        // Would be played at the start of the note
        if (zones.removeIf (zone -> zone.getTrigger () == TriggerType.RELEASE))
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_RELEASE_SAMPLES"));
        if (zones.isEmpty ())
            return 1;

        for (final ISampleZone zone: zones)
        {
            collectLostSettings (zone, lostSettings);
            // There is no separate end of a loop
            if (!zone.getLoops ().isEmpty ())
            {
                final int loopEnd = zone.getLoops ().getFirst ().getEnd ();
                if (loopEnd > Math.max (0, zone.getStart ()))
                    zone.setStop (loopEnd);
            }
        }

        final Map<ISampleZone, int []> sequences = findSequences (zones);
        // Only the played part of the samples is stored
        this.sampleNames.createUniqueNames (zones, true);
        final double gain = zones.stream ().mapToDouble (ISampleZone::getGain).max ().getAsDouble () + instrument.getGain ();
        final double trackVolume = Math.max (1, Math.pow (10, gain / 20.0) / ReaSamplOmaticState.MAXIMUM_LEVEL);
        final Chunk fxChunk = addChunk (trackChunk, ReaperProject.CHUNK_FXCHAIN);
        for (final ISampleZone zone: zones)
        {
            final ReaSamplOmaticState state = this.createState (zone, instrument, lostSettings);
            state.level /= trackVolume;
            final int [] sequence = sequences.get (zone);
            if (sequence != null)
            {
                // The first one plays 1 of N notes, the second one 1 of the remaining N-1 notes...
                state.probability = 1.0 / (sequence[1] - sequence[0]);
                state.isRoundRobin = zone.getPlayLogic () == PlayLogic.ROUND_ROBIN;
                state.isFilteringNotes = true;
            }

            final Node bypassNode = new Node ();
            bypassNode.setName (ReaperProject.FXCHAIN_BYPASS);
            bypassNode.addParameters (List.of ("0", "0"));
            fxChunk.addChildNode (bypassNode);
            final Chunk vstChunk = addChunk (fxChunk, ReaperProject.CHUNK_VST, "VSTi: ReaSamplOmatic5000 (Cockos)", "reasamplomatic.dll", "0", zone.getName (), ReaSamplOmaticState.FULL_ID);
            new VstChunk ().stateToChunk (ReaSamplOmaticState.VST_ID, state.write (), true, 0, vstChunk);
        }

        if (!lostSettings.isEmpty ())
            this.notifier.logError ("IDS_REAPER_SAMPLER_SETTINGS_NOT_CONVERTED", trackName, String.join (", ", lostSettings));
        this.samples.add (new SampleGroup (multisampleSource, zones));
        return trackVolume;
    }


    private static Chunk addChunk (final Chunk parentChunk, final String name, final String... parameters)
    {
        final Chunk chunk = new Chunk ();
        chunk.setName (name);
        chunk.addParameters (List.of (parameters));
        parentChunk.addChildNode (chunk);
        return chunk;
    }


    /**
     * Write the samples of all created plug-ins.
     *
     * @param sampleFolder The folder in which to store the samples
     * @throws IOException Could not write the samples
     */
    public void writeSamples (final File sampleFolder) throws IOException
    {
        for (final SampleGroup group: this.samples)
        {
            if (this.isCancelled ())
                return;
            this.notifier.log ("IDS_NOTIFY_WRITING_INSTRUMENT", group.multisampleSource.getName ());
            this.writeSamples (sampleFolder, group.multisampleSource, group.zones, this.getSampleFileEnding (), new DestinationAudioFormat (), true);
            // The progress of the samples does not end the line
            this.notifier.logText ("\n");
        }
    }


    private ReaSamplOmaticState createState (final ISampleZone zone, final IInstrumentSource instrument, final TreeSet<String> lostSettings) throws IOException
    {
        final ReaSamplOmaticState state = new ReaSamplOmaticState ();
        state.fileName = this.samplePath + zone.getName () + this.getSampleFileEnding ();
        state.keyLow = Math.clamp (zone.getKeyLow (), 0, 127);
        state.keyHigh = Math.clamp (zone.getKeyHigh (), state.keyLow, 127);
        // Not set by all sources
        state.velocityLow = Math.clamp (zone.getVelocityLow (), 0, 127);
        state.velocityHigh = zone.getVelocityHigh () <= 0 ? 127 : Math.clamp (zone.getVelocityHigh (), state.velocityLow, 127);
        if (state.velocityLow <= 1)
            state.velocityLow = 0;

        // Level and panorama
        state.level = Math.pow (10, (zone.getGain () + instrument.getGain ()) / 20.0);
        state.panorama = Math.clamp (zone.getPanning () + instrument.getPanning (), -1, 1);
        // The minimum level is the one of the lowest velocity of the sample and not of velocity 0
        final double velocityDepth = Math.clamp (zone.getAmplitudeVelocityModulator ().getDepth (), -1, 1);
        final double lowLevel = 1 - velocityDepth * (1 - state.velocityLow / 127.0);
        final double highLevel = 1 - velocityDepth * (1 - state.velocityHigh / 127.0);
        if (state.velocityLow == state.velocityHigh || highLevel <= 0)
            state.minimumVelocityLevel = 1;
        else
            state.minimumVelocityLevel = lowLevel / highLevel;
        state.level *= highLevel;

        // Pitch
        final double keyTracking = zone.getKeyTracking ();
        final int root = zone.getKeyRoot () < 0 ? state.keyLow : zone.getKeyRoot ();
        state.pitchAdjust = zone.getTuning ();
        if (Math.abs (keyTracking) < TOLERANCE)
            state.mode = ReaSamplOmaticState.MODE_FIXED;
        else
        {
            state.mode = Math.abs (keyTracking - 1) < TOLERANCE ? ReaSamplOmaticState.MODE_NOTE : ReaSamplOmaticState.MODE_FREE;
            state.pitchAdjust += instrument.getTranspose () + instrument.getTuning () / 100.0;
        }
        state.pitchLow = keyTracking * (state.keyLow - root);
        state.pitchHigh = keyTracking * (state.keyHigh - root);
        final int bend = Math.max (Math.abs (zone.getBendUp ()), Math.abs (zone.getBendDown ()));
        if (bend > 0)
            state.bendRange = bend / 100.0;

        // Envelope
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        state.attack = Math.max (0, envelope.getAttackTime ());
        // The release is linear, the decay is the time in which 63% of the way are done
        state.release = Math.max (MINIMUM_RELEASE, envelope.getReleaseTime () * getFadeTime (envelope.getReleaseSlope ()) / getFadeTime (0));
        if (envelope.getSustainLevel () >= 0)
        {
            state.sustain = envelope.getSustainLevel ();
            state.decay = (Math.max (0, envelope.getHoldTime ()) + Math.max (0, envelope.getDecayTime ())) * getFadeTime (envelope.getDecaySlope ()) / Math.log (10);
        }
        if (envelope.getDelayTime () > MAXIMUM_DELAY)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_ENVELOPE_DELAY"));
        if (state.attack > ReaSamplOmaticState.MAXIMUM_ATTACK || state.sustain < 1 && state.decay > ReaSamplOmaticState.MAXIMUM_DECAY || state.release > ReaSamplOmaticState.MAXIMUM_LONG_RELEASE)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_ENVELOPE"));

        final int polyphony = instrument.getMultisampleSource ().getPolyphony ();
        if (polyphony > 0)
            state.voices = polyphony;

        state.midiChannel = this.useMidiChannel && instrument.getMidiChannel () >= 0 && instrument.getMidiChannel () < 16 ? instrument.getMidiChannel () + 1 : 0;

        // Playback, loops are only available if the note-off is used
        state.obeyNoteOff = !zone.isOneShot ();
        final List<ISampleLoop> loops = zone.getLoops ();
        if (!loops.isEmpty () && state.obeyNoteOff)
        {
            final ISampleLoop loop = loops.getFirst ();
            final ISampleData sampleData = zone.getSampleData ().get ();
            final double sampleRate = sampleData.getAudioMetadata ().getSampleRate ();
            state.isLooped = true;
            state.loopStart = Math.max (0, loop.getStart () - Math.max (0, zone.getStart ())) / sampleRate;
            state.loopCrossfade = loop.getCrossfadeInSamples () / sampleRate;
        }
        return state;
    }


    /**
     * Get the part of the time of an envelope segment after which only 10% of the way to its end
     * are left. Segments with different curves sound similar if this time is identical.
     *
     * @param slope The slope of the segment in the range of [-1..1]
     * @return The part in the range of [0..1]
     */
    static double getFadeTime (final double slope)
    {
        final double curve = 10 * Math.clamp (slope, -1, 1);
        return Math.abs (curve) < TOLERANCE ? 0.9 : Math.log (1 - 0.9 * (1 - Math.exp (curve))) / curve;
    }


    /**
     * Find the zones which are played alternately.
     *
     * @param zones The zones, which are moved to the end since they do not forward their notes
     * @return The index and the number of the zones with the same key and velocity range
     */
    private static Map<ISampleZone, int []> findSequences (final List<ISampleZone> zones)
    {
        final Map<String, List<ISampleZone>> ranges = new HashMap<> ();
        for (final ISampleZone zone: zones)
            if (zone.getPlayLogic () != PlayLogic.ALWAYS)
                ranges.computeIfAbsent (zone.getKeyLow () + "|" + zone.getKeyHigh () + "|" + zone.getVelocityLow () + "|" + zone.getVelocityHigh (), _ -> new ArrayList<> ()).add (zone);

        final Map<ISampleZone, int []> sequences = new HashMap<> ();
        for (final List<ISampleZone> sequence: ranges.values ())
        {
            if (sequence.size () < 2)
                continue;
            sequence.sort (Comparator.comparingInt (ISampleZone::getSequencePosition));
            for (int i = 0; i < sequence.size (); i++)
                sequences.put (sequence.get (i), new int []
                {
                    i,
                    sequence.size ()
                });
        }
        zones.sort (Comparator.comparingInt (zone -> sequences.containsKey (zone) ? 1 + sequences.get (zone)[0] : 0));
        return sequences;
    }


    private static void collectLostSettings (final ISampleZone zone, final TreeSet<String> lostSettings)
    {
        if (zone.getFilter ().isPresent () && !isOpen (zone.getFilter ().get ()))
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_FILTER"));
        if (zone.getExclusiveGroup () > 0)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_CHOKE_GROUPS"));
        if (zone.getNoteCrossfadeLow () > 0 || zone.getNoteCrossfadeHigh () > 0 || zone.getVelocityCrossfadeLow () > 0 || zone.getVelocityCrossfadeHigh () > 0)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_CROSSFADES"));
        if (zone.getTrigger () != TriggerType.ATTACK)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_TRIGGER"));
        if (zone.isReversed ())
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_REVERSE"));
        if (zone.getAmplitudeLfoModulator ().getDepth () != 0 || zone.getPitchLfoModulator ().getDepth () != 0)
            lostSettings.add ("LFO");
        if (zone.getPitchEnvelopeModulator ().getDepth () != 0)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_PITCH_ENVELOPE"));
        if (!zone.getLoops ().isEmpty () && zone.getLoops ().getFirst ().getType () != LoopType.FORWARDS)
            lostSettings.add (Functions.getMessage ("IDS_REAPER_SAMPLER_LOOP_TYPE"));
    }


    /**
     * Check if a filter does not change the sound.
     *
     * @param filter The filter
     * @return True if it is a low pass filter which is completely open
     */
    private static boolean isOpen (final IFilter filter)
    {
        return filter.getType () == FilterType.LOW_PASS && filter.getCutoff () >= OPEN_FREQUENCY && filter.getCutoffEnvelopeModulator ().getDepth () >= 0;
    }
}
