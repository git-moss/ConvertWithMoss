// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.creator.DestinationAudioFormat;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;
import de.mossgrabers.convertwithmoss.core.settings.EmptySettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Library.Audio;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Library.AudioKey;


/**
 * Creates voices for the Yamaha synthesizers EX5, EX5R and EX7. Each multi-sample becomes a voice.
 * A S1M file contains the waves and samples and a S1V file with the same name the voices. A library
 * which does not fit into the memory of the device is written to several pairs of files.
 *
 * @author Jürgen Moßgraber
 */
public class Ex5Creator extends AbstractCreator<EmptySettingsUI>
{
    private static final int                    MAX_SAMPLE_RATE    = 48000;
    private static final DestinationAudioFormat DESTINATION_FORMAT = new DestinationAudioFormat (new int []
    {
        16
    }, MAX_SAMPLE_RATE, false);
    private static final String                 ENDING_SAMPLES     = ".S1M";
    private static final String                 ENDING_VOICES      = ".S1V";
    /** The disks of the device have the file system FAT without long names. */
    private static final int                    MAX_FILENAME       = 8;
    /**
     * The number of frames to write after the end of a loop, like most of the files of the device.
     */
    private static final int                    LOOP_TAIL          = 4;


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public Ex5Creator (final INotifier notifier)
    {
        super ("Yamaha EX5/EX5R/EX7", "EX5", notifier, EmptySettingsUI.INSTANCE);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.write (destinationFolder, multisampleSource.getName (), List.of (multisampleSource));
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        this.write (destinationFolder, libraryName, multisampleSources);
    }


    /**
     * Write the multi-samples. If they do not fit into the memory of the device several pairs of
     * files are written.
     *
     * @param destinationFolder The destination folder
     * @param name The name of the files
     * @param multisampleSources The multi-samples
     * @throws IOException Could not write
     */
    private void write (final File destinationFolder, final String name, final List<IMultisampleSource> multisampleSources) throws IOException
    {
        Ex5Library library = new Ex5Library ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            final String voiceName = multisampleSource.getName ();
            this.notifier.log ("IDS_EX5_WRITING_VOICE", voiceName);
            final List<Ex5VoiceBuilder.Zone> zones = this.convertZones (multisampleSource);
            if (this.isCancelled ())
                return;
            if (zones.isEmpty ())
            {
                this.notifier.logError ("IDS_EX5_EMPTY_VOICE", voiceName);
                continue;
            }

            final Ex5VoiceBuilder builder = new Ex5VoiceBuilder (zones);
            this.logLimits (voiceName, builder);
            final Ex5Library.Voice voice = builder.createVoice (voiceName, multisampleSource.getPolyphony () == 1 || multisampleSource.isMonophonicLegato ());
            if (library.addVoice (voice))
                continue;
            if (!library.isEmpty ())
            {
                final Ex5Library fullLibrary = library;
                library = new Ex5Library ();
                if (library.addVoice (voice))
                    this.notifier.log ("IDS_EX5_MEMORY_FULL", voiceName);
                this.writeLibrary (destinationFolder, name, fullLibrary);
                if (!library.isEmpty ())
                    continue;
            }
            this.notifier.logError ("IDS_EX5_VOICE_TOO_LARGE", voiceName);
        }

        if (!library.isEmpty ())
            this.writeLibrary (destinationFolder, name, library);
    }


    /**
     * Log the settings of a multi-sample which are not possible with this device.
     *
     * @param name The name of the voice
     * @param builder The created voice
     */
    private void logLimits (final String name, final Ex5VoiceBuilder builder)
    {
        if (builder.isRangeSimplified ())
            this.notifier.log ("IDS_EX5_SPLIT_CROSSFADES", name);
        if (builder.getNumUsedSettings () < builder.getNumSettings ())
            this.notifier.log ("IDS_EX5_COMBINED_SETTINGS", name, Integer.toString (builder.getNumSettings ()), Integer.toString (builder.getNumUsedSettings ()));
        if (builder.getNumLeftOut () > 0)
            this.notifier.logError ("IDS_EX5_TOO_MANY_LAYERS", name, Integer.toString (builder.getNumLeftOut ()));
    }


    /**
     * Write the 2 files of a library.
     *
     * @param destinationFolder The destination folder
     * @param name The name of the files
     * @param library The library
     * @throws IOException Could not write
     */
    private void writeLibrary (final File destinationFolder, final String name, final Ex5Library library) throws IOException
    {
        final String filename = createDOSName (destinationFolder, name);
        final File samplesFile = new File (destinationFolder, filename + ENDING_SAMPLES);
        this.notifier.log ("IDS_NOTIFY_STORING", samplesFile.getAbsolutePath ());
        library.writeSamples (samplesFile);
        final File voicesFile = new File (destinationFolder, filename + ENDING_VOICES);
        this.notifier.log ("IDS_NOTIFY_STORING", voicesFile.getAbsolutePath ());
        library.writeVoices (voicesFile);
        this.notifier.log ("IDS_NOTIFY_PROGRESS_DONE");
    }


    /**
     * Create a name with up to 8 characters for which neither a file with samples nor one with
     * voices exists.
     *
     * @param folder The folder
     * @param name The name
     * @return The name without an ending
     */
    private static String createDOSName (final File folder, final String name)
    {
        // Remove the accents
        final String plainName = Normalizer.normalize (name, Normalizer.Form.NFD).replaceAll ("\\p{M}", "");
        String base = plainName.trim ().toUpperCase (Locale.US).replaceAll ("[^A-Z0-9-]+", "_");
        if (base.isEmpty ())
            base = "_";
        String result = base.substring (0, Math.min (base.length (), MAX_FILENAME));
        int counter = 1;
        while (new File (folder, result + ENDING_SAMPLES).exists () || new File (folder, result + ENDING_VOICES).exists ())
        {
            counter++;
            final String suffix = Integer.toString (counter);
            result = base.substring (0, Math.min (base.length (), MAX_FILENAME - suffix.length ())) + suffix;
        }
        return result;
    }


    /**
     * Convert the zones of a multi-sample.
     *
     * @param multisampleSource The multi-sample
     * @return The zones, empty if there is none which can be converted
     * @throws IOException Could not convert the audio
     */
    private List<Ex5VoiceBuilder.Zone> convertZones (final IMultisampleSource multisampleSource) throws IOException
    {
        // Samples above the maximum sample rate are reduced, the positions of their zones need to
        // follow
        this.recalculateSamplePositions (multisampleSource, 1, MAX_SAMPLE_RATE);

        final List<Ex5VoiceBuilder.Zone> result = new ArrayList<> ();
        int otherLoopTypes = 0;
        int numAlternatives = 0;
        for (final IGroup group: multisampleSource.getNonEmptyGroups (true))
            for (final ISampleZone zone: group.getSampleZones ())
            {
                if (this.isCancelled ())
                    return result;
                // All zones would be played at once
                if (zone.getPlayLogic () != PlayLogic.ALWAYS && zone.getSequencePosition () > 1)
                {
                    numAlternatives++;
                    continue;
                }
                final Optional<ISampleData> sampleData = zone.getSampleData ();
                if (sampleData.isEmpty ())
                {
                    this.notifier.logError (IDS_NOTIFY_ERR_MISSING_SAMPLE_DATA, zone.getName ());
                    continue;
                }

                this.logResampling (zone, DESTINATION_FORMAT);
                final WaveFile waveFile = AudioFileUtils.convertToWav (sampleData.get (), DESTINATION_FORMAT);
                final int numChannels = waveFile.getFormatChunk ().getNumberOfChannels ();
                if (numChannels > 2)
                {
                    this.notifier.logError ("IDS_NOTIFY_ERR_MONO", Integer.toString (numChannels), zone.getName ());
                    continue;
                }
                final byte [] pcm = waveFile.getDataChunk ().getData ();
                if (pcm.length < 2 * numChannels)
                    continue;

                final List<ISampleLoop> loops = zone.getLoops ();
                if (!zone.isReversed () && !loops.isEmpty () && loops.get (0).getType () != LoopType.FORWARDS)
                    otherLoopTypes++;
                result.add (convertZone (zone, pcm, numChannels, waveFile.getFormatChunk ().getSampleRate ()));
            }

        if (otherLoopTypes > 0)
            this.notifier.log ("IDS_EX5_LOOP_TYPE", Integer.toString (otherLoopTypes));
        if (numAlternatives > 0)
            this.notifier.log ("IDS_EX5_ROUND_ROBIN", Integer.toString (numAlternatives));
        return result;
    }


    /**
     * Convert a zone. Only the part of the audio which is played is stored.
     *
     * @param zone The zone
     * @param pcm The audio: 16-bit, little-endian
     * @param numChannels The number of channels
     * @param sampleRate The sample rate
     * @return The converted zone
     * @throws IOException Could not create the fingerprint of the audio
     */
    private static Ex5VoiceBuilder.Zone convertZone (final ISampleZone zone, final byte [] pcm, final int numChannels, final int sampleRate) throws IOException
    {
        final int numFrames = pcm.length / (2 * numChannels);
        int start = Math.clamp (zone.getStart (), 0, numFrames - 1);
        int end = zone.getStop () > start ? Math.min (zone.getStop (), numFrames) : numFrames;
        int playMode = Ex5Element.PLAY_MODE_ACTIVE;
        int loopStart = -1;
        int loopLength = 0;
        int numAdded = 0;
        final List<ISampleLoop> loops = zone.getLoops ();
        if (zone.isReversed ())
            playMode |= Ex5Element.PLAY_MODE_REVERSE;
        else if (loops.isEmpty ())
            playMode |= Ex5Element.PLAY_MODE_NO_LOOP;
        else
        {
            final ISampleLoop loop = loops.get (0);
            loopStart = Math.clamp (loop.getStart (), 0, numFrames - 1);
            final int loopEnd = loop.getEnd () > loopStart ? (int) Math.min (loop.getEnd () + 1L, numFrames) : numFrames;
            loopLength = loopEnd - loopStart;
            start = Math.min (start, loopStart);
            if (loop.isLoopUntilRelease () && loopEnd < end)
                playMode |= Ex5Element.PLAY_MODE_RELEASE;
            else
            {
                end = loopEnd;
                numAdded = LOOP_TAIL;
            }
        }
        end = Math.min (end, start + Ex5Library.MAX_FRAMES);

        final List<Audio> channels = new ArrayList<> (numChannels);
        final int keyRoot = Ex5VoiceBuilder.getKeyRoot (zone);
        for (int channel = 0; channel < numChannels; channel++)
        {
            final byte [] data = new byte [2 * (end - start + numAdded)];
            for (int i = 0; i < data.length / 2; i++)
            {
                final int frame = start + i;
                // The frames after the end of a loop are the ones of its start
                final int offset = 2 * ((frame < end ? frame : loopStart + (frame - end) % loopLength) * numChannels + channel);
                data[2 * i] = pcm[offset + 1];
                data[2 * i + 1] = pcm[offset];
            }
            final String suffix = numChannels == 1 ? "" : channel == 0 ? "-L" : "-R";
            final AudioKey key = new AudioKey (createFingerprint (data), loopStart < 0 ? -1 : loopStart - start, loopLength);
            channels.add (new Audio (key, createSampleName (zone.getName (), suffix), keyRoot, data));
        }

        // The device plays all samples with 44.1kHz
        final double tuning = 12.0 * Math.log (sampleRate / (double) Ex5Laws.SAMPLE_RATE) / Math.log (2);
        final double lowestPitch = (Ex5VoiceBuilder.getKeyLow (zone) - keyRoot) * zone.getKeyTracking () + zone.getTuning ();
        final double duration = (end - start) / (sampleRate * Math.pow (2, lowestPitch / 12.0));
        return new Ex5VoiceBuilder.Zone (zone, channels, tuning, playMode, duration);
    }


    /**
     * Create the name of a sample.
     *
     * @param name The name of the zone
     * @param suffix The text to append for a channel
     * @return The name with up to 8 characters
     */
    private static String createSampleName (final String name, final String suffix)
    {
        final String text = name == null ? "" : name.trim ();
        return text.substring (0, Math.min (text.length (), 8 - suffix.length ())) + suffix;
    }


    /**
     * Create a fingerprint of audio data, which is used to find zones that play the same audio.
     *
     * @param data The audio data
     * @return The SHA-256 hash as a hex string
     * @throws IOException The hash algorithm is not available
     */
    private static String createFingerprint (final byte [] data) throws IOException
    {
        try
        {
            return HexFormat.of ().formatHex (MessageDigest.getInstance ("SHA-256").digest (data));
        }
        catch (final NoSuchAlgorithmException ex)
        {
            throw new IOException (ex);
        }
    }
}
