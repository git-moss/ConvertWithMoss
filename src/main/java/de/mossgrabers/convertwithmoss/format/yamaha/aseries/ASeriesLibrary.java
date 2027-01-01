// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;


/**
 * Distributes programs to volumes with up to 128 programs. The samples and waves get names which
 * are unique in their volume and identical waves are only stored once for all programs of a volume.
 * If the volumes are written to a disk, only as many programs are added as fit on it.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesLibrary
{
    private static final int WAVE_BASE_LENGTH = 14;
    private static final int LOOP_GUARD       = 8;


    /**
     * Identifies the audio of a sample, which is stored in one wave (mono) or 2 waves (stereo). The
     * loop is a part of it since its continuation is stored in the wave.
     *
     * @param fingerprint The fingerprint of the audio
     * @param numChannels The number of channels
     * @param sampleRate The sample rate
     * @param loopStart The start of the loop, -1 if there is no loop
     * @param loopEnd The end of the loop (exclusive), -1 if there is no loop
     */
    public record AudioKey (String fingerprint, int numChannels, int sampleRate, int loopStart, int loopEnd)
    {
        // Intentionally empty
    }


    /**
     * A sample and its audio.
     *
     * @param name The name from which the names of the sample and the waves are created
     * @param sample The parameters of the sample
     * @param audioKey Identifies the audio
     * @param pcm The audio as interleaved little-endian 16-bit values
     */
    public record Zone (String name, ASeriesSample sample, AudioKey audioKey, byte [] pcm)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final Zone other = (Zone) obj;
            return Objects.equals (this.name, other.name) && Objects.equals (this.sample, other.sample) && Objects.equals (this.audioKey, other.audioKey) && Arrays.equals (this.pcm, other.pcm);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            final int result = Objects.hash (this.name, this.sample, this.audioKey);
            return 31 * result + Arrays.hashCode (this.pcm);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Zone [name=" + this.name + ", sample=" + this.sample + ", audioKey=" + this.audioKey + ", pcm=" + Arrays.toString (this.pcm) + "]";
        }
    }


    private final String                   name;
    private final boolean                  isDisk;
    private final List<ASeriesVolume>      volumes     = new ArrayList<> ();
    private int                            numVolumes  = 0;

    // The content of the last volume
    private final Map<AudioKey, String []> waves       = new HashMap<> ();
    private final Set<String>              waveNames   = new HashSet<> ();
    private final Set<String>              sampleNames = new HashSet<> ();
    private int                            numPrograms = 0;


    /**
     * Constructor.
     *
     * @param name The name of the library, from which the names of the volumes are created
     * @param isDisk True if the volumes must fit on a disk
     */
    public ASeriesLibrary (final String name, final boolean isDisk)
    {
        this.name = name;
        this.isDisk = isDisk;
    }


    /**
     * Add a program to the last volume or to a new one if the last volume is full.
     *
     * @param programName The name of the program
     * @param zones The samples which the program plays
     * @return False if the program does not fit on the disk anymore, continue with removeVolumes in
     *         this case
     * @throws IOException Could not add the program
     */
    public boolean addProgram (final String programName, final List<Zone> zones) throws IOException
    {
        if (this.volumes.isEmpty () || this.numPrograms == ASeriesProgram.MAX_PROGRAMS)
            this.addVolume ();

        final ASeriesVolume volume = this.volumes.getLast ();
        final ASeriesVolume files = this.createFiles (programName, zones);
        volume.addFiles (files);
        if (!this.isDisk || ASeriesDiskImage.fitsOnDisk (this.volumes))
        {
            this.numPrograms++;
            return true;
        }

        volume.removeFiles (files);
        if (this.numPrograms == 0)
        {
            this.volumes.removeLast ();
            this.numVolumes--;
        }
        return false;
    }


    /**
     * Get the volumes and remove them from the library, which continues with a new volume.
     *
     * @return The volumes
     */
    public List<ASeriesVolume> removeVolumes ()
    {
        final List<ASeriesVolume> result = new ArrayList<> (this.volumes);
        this.volumes.clear ();
        return result;
    }


    /**
     * Add a number to a name except for the first one, e.g. 'Name', 'Name 2', 'Name 3'.
     *
     * @param name The name
     * @param number The number, starting at 1
     * @return The name for the device
     */
    public static String createNumberedName (final String name, final int number)
    {
        final String suffix = number == 1 ? "" : " " + number;
        return ASeriesFile.toDeviceName (name, ASeriesFile.NAME_LENGTH - suffix.length ()) + suffix;
    }


    /**
     * Add a new, empty volume, to which the next programs are added.
     */
    private void addVolume ()
    {
        this.numVolumes++;
        this.volumes.add (new ASeriesVolume (createNumberedName (this.name, this.numVolumes), ""));
        this.waves.clear ();
        this.waveNames.clear ();
        this.sampleNames.clear ();
        this.numPrograms = 0;
    }


    /**
     * Create the files of a program and of the samples and waves which are not in the volume yet.
     *
     * @param programName The name of the program
     * @param zones The samples which the program plays
     * @return The files
     */
    private ASeriesVolume createFiles (final String programName, final List<Zone> zones)
    {
        final ASeriesVolume files = new ASeriesVolume ("", "");
        final ASeriesProgram program = new ASeriesProgram (ASeriesFile.toDeviceName (programName, ASeriesProgram.PROGRAM_NAME_LENGTH));
        final int number = this.numPrograms + 1;
        for (final Zone zone: zones)
        {
            // Zones of all programs of the volume which play the same audio share the waves
            String [] names = this.waves.get (zone.audioKey);
            if (names == null)
            {
                names = this.createWaves (files, zone);
                this.waves.put (zone.audioKey, names);
            }

            final String sampleName = createUniqueName (zone.name, ASeriesFile.NAME_LENGTH, this.sampleNames);
            final ASeriesSample sample = zone.sample;
            sample.setName (sampleName);
            sample.setWaveNames (names[0], names.length > 1 ? names[1] : null);
            sample.setProgramLink (number);
            files.addFile (ASeriesFile.KIND_SAMPLE, sampleName, sample::getData);
            program.getEntries ().add (new ASeriesProgram.Entry (sampleName));
        }

        final byte [] programData = program.write (number);
        files.addFile (ASeriesFile.KIND_PROGRAM, ASeriesProgram.getFileName (number), () -> programData);
        return files;
    }


    /**
     * Create the wave files of a zone, one for each channel.
     *
     * @param files Where to add the files
     * @param zone The zone
     * @return The names of the waves, the left (or mono) one first
     */
    private String [] createWaves (final ASeriesVolume files, final Zone zone)
    {
        final String baseName = createUniqueName (zone.name, WAVE_BASE_LENGTH, this.waveNames);
        final AudioKey audioKey = zone.audioKey;
        final String [] names = new String [audioKey.numChannels];
        for (int channel = 0; channel < names.length; channel++)
        {
            names[channel] = padRight (baseName, WAVE_BASE_LENGTH) + (channel == 0 ? "-L" : "-R");
            final byte [] audio = extractChannel (zone.pcm, channel, audioKey);
            final byte [] waveData = new ASeriesWave (names[channel], audioKey.sampleRate, audio).write (zone.sample, channel == 1);
            files.addFile (ASeriesFile.KIND_WAVE, names[channel], () -> waveData);
        }
        return names;
    }


    /**
     * Extract one channel as big-endian 16-bit values. The wave is extended by the 4 frames which
     * the device does not play. Like the device does when it imports a looped WAV file, the 8
     * frames which follow the end of a loop are set to the continuation of the loop from its start,
     * which the sound engine reads when it interpolates at the end of the loop.
     *
     * @param pcm The interleaved little-endian 16-bit audio
     * @param channel The channel to extract
     * @param audioKey The number of channels and the loop
     * @return The audio of the channel
     */
    private static byte [] extractChannel (final byte [] pcm, final int channel, final AudioKey audioKey)
    {
        final int numChannels = audioKey.numChannels;
        final int numFrames = pcm.length / (2 * numChannels);
        final int loopStart = audioKey.loopStart;
        final int loopEnd = audioKey.loopEnd;
        final boolean hasLoop = loopStart >= 0 && loopEnd > loopStart;
        final int totalFrames = Math.max (numFrames + ASeriesSample.END_GUARD, hasLoop ? loopEnd + LOOP_GUARD : 0);
        final byte [] audio = new byte [totalFrames * 2];
        for (int i = 0; i < totalFrames; i++)
        {
            int source = i;
            if (hasLoop && i >= loopEnd && i < loopEnd + LOOP_GUARD)
                source = loopStart + (i - loopEnd) % (loopEnd - loopStart);
            if (source >= numFrames)
                continue;
            final int offset = (source * numChannels + channel) * 2;
            audio[2 * i] = pcm[offset + 1];
            audio[2 * i + 1] = pcm[offset];
        }
        return audio;
    }


    /**
     * Create a name which is unique in a volume. The device distinguishes upper and lower case but
     * the file systems to which a volume can be exported might not.
     *
     * @param name The name
     * @param maxLength The maximum length
     * @param usedNames The names (upper case) which are already used, the new one is added
     * @return The unique name
     */
    private static String createUniqueName (final String name, final int maxLength, final Set<String> usedNames)
    {
        String base = ASeriesFile.toDeviceName (name.isBlank () ? "Sample" : name, maxLength);
        if (base.isBlank ())
            base = "Sample";
        String result = base;
        int counter = 2;
        while (!usedNames.add (result.toUpperCase (Locale.US)))
        {
            final String suffix = " " + counter++;
            result = ASeriesFile.toDeviceName (base, maxLength - suffix.length ()) + suffix;
        }
        return result;
    }


    /**
     * Pad a text with spaces at the end.
     *
     * @param text The text
     * @param length The minimum length of the result
     * @return The padded text
     */
    private static String padRight (final String text, final int length)
    {
        final StringBuilder sb = new StringBuilder (text);
        while (sb.length () < length)
            sb.append (' ');
        return sb.toString ();
    }
}
