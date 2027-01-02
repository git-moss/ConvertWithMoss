// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;

import de.mossgrabers.convertwithmoss.core.IInstrumentSource;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.detector.DefaultInstrumentSource;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.format.reaper.model.Chunk;
import de.mossgrabers.convertwithmoss.format.reaper.model.Node;
import de.mossgrabers.convertwithmoss.format.reaper.model.ReaperProject;
import de.mossgrabers.convertwithmoss.format.reaper.model.VstChunk;
import de.mossgrabers.tools.FileUtils;


/**
 * Creates a multi-sample or drum kit from the ReaSamplOmatic5000 plug-ins of a track.
 *
 * @author Jürgen Moßgraber
 */
public class ReaperInstrumentReader
{
    private static final double                                        TOLERANCE         = 0.0001;
    /** Similar to the curve of analog envelopes. */
    private static final double                                        EXPONENTIAL_SLOPE = -0.54;

    private final INotifier                                            notifier;
    private final File                                                 projectFolder;
    private final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory;


    /**
     * Constructor.
     *
     * @param notifier Where to report errors
     * @param projectFolder The folder of the project
     * @param multisampleFactory Creates a multi-sample source from a name and its groups
     */
    public ReaperInstrumentReader (final INotifier notifier, final File projectFolder, final BiFunction<String, List<IGroup>, IMultisampleSource> multisampleFactory)
    {
        this.notifier = notifier;
        this.projectFolder = projectFolder;
        this.multisampleFactory = multisampleFactory;
    }


    /**
     * Read all active ReaSamplOmatic5000 plug-ins of a track.
     *
     * @param trackName The name of the track
     * @param trackChunk The chunk of the track
     * @return The multi-sample and its MIDI channel, empty if there are none
     */
    public Optional<IInstrumentSource> read (final String trackName, final Chunk trackChunk)
    {
        final Optional<Node> chainNode = trackChunk.getChildNode (ReaperProject.CHUNK_FXCHAIN);
        if (chainNode.isEmpty () || !(chainNode.get () instanceof final Chunk chainChunk))
            return Optional.empty ();

        final IGroup group = new DefaultGroup (trackName);
        boolean isActive = true;
        final Map<List<Integer>, Integer> sequencePositions = new HashMap<> ();
        final Set<Integer> midiChannels = new HashSet<> ();
        for (final Node node: chainChunk.getChildNodes ())
            if (ReaperProject.FXCHAIN_BYPASS.equals (node.getName ()))
                isActive = node.getParameters ().stream ().limit (2).allMatch ("0"::equals);
            else if (isActive && ReaperProject.CHUNK_VST.equals (node.getName ()) && node instanceof final Chunk chunk && isSampler (chunk))
                try
                {
                    final ReaSamplOmaticState state = ReaSamplOmaticState.read (new VstChunk ().chunkToState (chunk));
                    final Optional<ISampleZone> zone = this.createZone (state);
                    if (zone.isEmpty ())
                        continue;
                    if (state.isFilteringNotes)
                    {
                        zone.get ().setPlayLogic (state.isRoundRobin ? PlayLogic.ROUND_ROBIN : PlayLogic.RANDOM);
                        // Only the samples with the same range are played alternately
                        final List<Integer> range = List.of (Integer.valueOf (state.keyLow), Integer.valueOf (state.keyHigh), Integer.valueOf (state.velocityLow), Integer.valueOf (state.velocityHigh));
                        zone.get ().setSequencePosition (sequencePositions.merge (range, Integer.valueOf (1), Integer::sum).intValue ());
                    }
                    group.addSampleZone (zone.get ());
                    midiChannels.add (Integer.valueOf (state.midiChannel));
                }
                catch (final IOException | RuntimeException ex)
                {
                    // Corrupted states can cause all kinds of exceptions
                    this.notifier.logError ("IDS_REAPER_SAMPLER_NOT_READ", trackName, String.valueOf (ex.getMessage ()));
                }

        if (group.getSampleZones ().isEmpty ())
            return Optional.empty ();

        final int midiChannel = midiChannels.size () == 1 ? midiChannels.iterator ().next ().intValue () : 0;
        final IMultisampleSource multisampleSource = this.multisampleFactory.apply (trackName, Collections.singletonList (group));
        final IInstrumentSource instrument = new DefaultInstrumentSource (multisampleSource, midiChannel == 0 ? IInstrumentSource.MIDI_CHANNEL_OMNI : midiChannel - 1);
        instrument.setName (trackName);
        return Optional.of (instrument);
    }


    /**
     * Check if each note plays another sample with its original pitch.
     *
     * @param multisampleSource The multi-sample
     * @return True if it is a drum kit
     */
    public static boolean isDrumKit (final IMultisampleSource multisampleSource)
    {
        return multisampleSource.getAllSampleZones (false).stream ().allMatch (zone -> zone.getKeyLow () == zone.getKeyHigh () && (zone.isOneShot () || zone.getKeyTracking () == 0));
    }


    private static boolean isSampler (final Chunk chunk)
    {
        final List<String> parameters = chunk.getParameters ();
        return parameters.size () > 4 && parameters.get (4).startsWith (ReaSamplOmaticState.PLUGIN_ID);
    }


    private Optional<ISampleZone> createZone (final ReaSamplOmaticState state) throws IOException
    {
        // No sample selected
        if (state.fileName.isBlank ())
            return Optional.empty ();
        final Optional<File> sampleFile = this.findSample (state.fileName);
        if (sampleFile.isEmpty ())
        {
            this.notifier.logError ("IDS_NOTIFY_AUDIO_FILE_NOT_FOUND", state.fileName);
            return Optional.empty ();
        }

        final ISampleData sampleData = AbstractDetector.createSampleData (sampleFile.get (), this.notifier);
        final int numberOfFrames = sampleData.getAudioMetadata ().getNumberOfSamples ();
        final int sampleRate = sampleData.getAudioMetadata ().getSampleRate ();
        final ISampleZone zone = new DefaultSampleZone (FileUtils.getNameWithoutType (sampleFile.get ()), sampleData);
        zone.setStart ((int) Math.round (state.sampleStart * numberOfFrames));
        zone.setStop ((int) Math.round (state.sampleEnd * numberOfFrames));
        zone.setKeyLow (state.keyLow);
        zone.setKeyHigh (state.keyHigh);
        zone.setVelocityLow (Math.max (1, state.velocityLow));
        zone.setVelocityHigh (state.velocityHigh);
        zone.setPanning (state.panorama);
        setLevel (zone, state);
        final int bend = (int) Math.round (state.bendRange * 100);
        zone.setBendUp (bend);
        zone.setBendDown (-bend);
        setPitch (zone, state);

        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        envelope.setAttackTime (state.attack);
        // The decay is the time in which 63% of the way are done. The release is linear, which is
        // not supported by many samplers
        envelope.setDecayTime (state.decay * Math.log (10) / ReaperInstrumentWriter.getFadeTime (EXPONENTIAL_SLOPE));
        envelope.setDecaySlope (EXPONENTIAL_SLOPE);
        envelope.setSustainLevel (Math.min (1, state.sustain));
        envelope.setReleaseTime (state.release * ReaperInstrumentWriter.getFadeTime (0) / ReaperInstrumentWriter.getFadeTime (EXPONENTIAL_SLOPE));
        envelope.setReleaseSlope (EXPONENTIAL_SLOPE);

        zone.setOneShot (!state.obeyNoteOff);
        if (state.isLooped && state.obeyNoteOff)
        {
            final ISampleLoop loop = new DefaultSampleLoop ();
            loop.setStart (Math.min (zone.getStart () + (int) Math.round (state.loopStart * sampleRate), zone.getStop ()));
            loop.setEnd (zone.getStop ());
            loop.setCrossfadeInSeconds (state.loopCrossfade, sampleRate);
            zone.addLoop (loop);
        }
        return Optional.of (zone);
    }


    /**
     * Set the level and its dependency on the velocity. The velocity range of the sample goes from
     * the minimum level to the normal level.
     *
     * @param zone The zone to fill
     * @param state The state of the plug-in
     */
    private static void setLevel (final ISampleZone zone, final ReaSamplOmaticState state)
    {
        double level = state.level;
        double depth = 0;
        final int range = state.velocityHigh - state.velocityLow;
        if (range > 0 && Math.abs (state.minimumVelocityLevel - 1) > TOLERANCE)
        {
            final double levelPerStep = state.level * (1 - state.minimumVelocityLevel) / range;
            level = state.level + levelPerStep * (127 - state.velocityHigh);
            depth = level <= 0 ? -1 : 127 * levelPerStep / level;
            if (depth > 1)
            {
                // Silent at velocity 0 is the maximum
                depth = 1;
                level = state.level * 127.0 / state.velocityHigh;
            }
            depth = Math.max (-1, depth);
        }
        zone.setGain (level <= 0 ? -96 : 20.0 * Math.log10 (level));
        zone.getAmplitudeVelocityModulator ().setDepth (depth);
    }


    private static void setPitch (final ISampleZone zone, final ReaSamplOmaticState state)
    {
        double pitchLow = state.pitchLow;
        double keyTracking = 1;
        if (state.mode == ReaSamplOmaticState.MODE_FIXED)
        {
            keyTracking = 0;
            pitchLow = 0;
        }
        else if (state.mode == ReaSamplOmaticState.MODE_FREE && state.keyHigh > state.keyLow)
            keyTracking = (state.pitchHigh - state.pitchLow) / (state.keyHigh - state.keyLow);

        zone.setKeyTracking (Math.abs (keyTracking) < TOLERANCE ? 0 : keyTracking);
        // The root note plays the sample with its original pitch, the rest is the tuning
        final int root = Math.abs (keyTracking) < TOLERANCE ? state.keyLow : Math.clamp (Math.round (state.keyLow - pitchLow / keyTracking), 0, 127);
        zone.setKeyRoot (root);
        final double tuning = state.pitchAdjust + pitchLow - keyTracking * (state.keyLow - root);
        zone.setTuning (Math.abs (tuning) < TOLERANCE ? 0 : tuning);
    }


    private Optional<File> findSample (final String fileName)
    {
        final String path = fileName.replace ('\\', '/');
        final File file = new File (path);
        // Also check the folder of the project since it might have been moved
        for (final File sampleFile: List.of (file.isAbsolute () ? file : new File (this.projectFolder, path), new File (this.projectFolder, path.substring (path.lastIndexOf ('/') + 1))))
            if (sampleFile.isFile ())
                return Optional.of (sampleFile);
        return Optional.empty ();
    }
}
