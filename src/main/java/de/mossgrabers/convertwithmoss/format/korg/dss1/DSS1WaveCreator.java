// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleLoop;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.InMemorySampleData;


/**
 * Calculates waveforms for the looped cycles of a DSS-1. Its oscillators change the speed at which
 * the samples are output and do not interpolate between them, so a wave always has steps. This is
 * clearly audible if a wave with only some samples is played much lower than its original pitch, an
 * interpolating sampler turns it nearly into a sine. The steps are also necessary for a
 * synchronized oscillator, whose wave starts again each time the other oscillator starts again.<br>
 * The waves are created from their harmonics. There are two waves for each octave since the number
 * of harmonics which can be stored depends on the highest key.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1WaveCreator
{
    private static final int    SAMPLE_RATE      = 44100;
    /** The highest frequency of a harmonic when the highest key is played. */
    private static final int    MAX_FREQUENCY    = 20000;
    private static final int    MIN_WAVE_LENGTH  = 64;
    private static final int    MAX_WAVE_LENGTH  = 4096;
    /** The maximum number of samples in a cycle. */
    private static final int    MAX_CYCLE_LENGTH = 4096;
    /** The maximum number of samples of a sound to keep its steps. */
    private static final int    MAX_STEPS_LENGTH = 2048;
    /** The keys below are rarely used and do not get their own wave. */
    private static final int    LOWEST_KEY       = 24;
    private static final int    KEYS_PER_WAVE    = 6;
    /** Waves which are output slower than this have audible steps. */
    private static final double MIN_OUTPUT_RATE  = 12000;


    /**
     * Constructor.
     */
    private DSS1WaveCreator ()
    {
        // Intentionally empty
    }


    /**
     * Test if the steps of a sound are audible.
     *
     * @param sound The sound
     * @return True if they are audible
     */
    public static boolean hasAudibleSteps (final DSS1MultiSound.Sound sound)
    {
        final ISampleZone zone = sound.zone ();
        final int key = Math.clamp (LOWEST_KEY, zone.getKeyLow (), zone.getKeyHigh ());
        return sound.loopStart () >= 0 && sound.samples ().length <= MAX_STEPS_LENGTH && zone.getKeyTracking () > 0 && getOutputRate (sound, key) < MIN_OUTPUT_RATE;
    }


    /**
     * Create the zones of a sound with its steps.
     *
     * @param sound The sound
     * @return The zones
     */
    public static List<ISampleZone> createSteps (final DSS1MultiSound.Sound sound)
    {
        final ISampleZone zone = sound.zone ();
        if (!isSingleCycle (sound))
            return createRepeated (sound);
        final short [] cycle = sound.samples ();
        return createZones (zone, zone.getName (), zone.getKeyLow (), zone.getKeyHigh (), cycle, cycle.length, getOutputRate (sound, 60) / cycle.length);
    }


    /**
     * Create the zones of a sound which has more than the loop. The steps are kept by repeating
     * each sample.
     *
     * @param sound The sound
     * @return The zones
     */
    private static List<ISampleZone> createRepeated (final DSS1MultiSound.Sound sound)
    {
        final ISampleZone source = sound.zone ();
        final short [] samples = sound.samples ();
        final List<ISampleZone> zones = new ArrayList<> ();
        int low = source.getKeyLow ();
        while (low <= source.getKeyHigh ())
        {
            final int high = getHighKey (low, source.getKeyHigh ());
            int octaves = 0;
            while (getOutputRate (sound, high) * (2 << octaves) <= SAMPLE_RATE)
                octaves++;
            final int repetitions = 1 << octaves;
            final short [] repeated = new short [samples.length * repetitions];
            for (int i = 0; i < repeated.length; i++)
                repeated[i] = samples[i / repetitions];
            final double root = source.getKeyRoot () - source.getTuning () - 12.0 * octaves;
            final String name = String.format ("%s-%d", source.getName (), Integer.valueOf (zones.size () + 1));
            zones.add (createZone (source, name, low, high, repeated, sound.sampleRate (), sound.loopStart () * repetitions, root));
            low = high + 1;
        }
        return zones;
    }


    private static int getHighKey (final int keyLow, final int keyHigh)
    {
        return Math.min (keyHigh, Math.max (keyLow, LOWEST_KEY) + KEYS_PER_WAVE - 1);
    }


    private static ISampleZone createZone (final ISampleZone source, final String name, final int keyLow, final int keyHigh, final short [] samples, final int sampleRate, final int loopStart, final double root)
    {
        final ISampleZone zone = new DefaultSampleZone (source);
        zone.setName (name);
        zone.setSampleData (new InMemorySampleData (new DefaultAudioMetadata (1, sampleRate, 16, samples.length), samples));
        zone.setKeyLow (keyLow);
        zone.setKeyHigh (keyHigh);
        zone.setStart (0);
        zone.setStop (samples.length);
        zone.setKeyRoot (Math.clamp (Math.round (root), 0, 127));
        zone.setTuning (zone.getKeyRoot () - root);
        zone.getLoops ().clear ();
        final ISampleLoop loop = new DefaultSampleLoop ();
        loop.setStart (loopStart);
        loop.setEnd (samples.length - 1);
        zone.addLoop (loop);
        return zone;
    }


    /**
     * Test if the 2nd oscillator can be synchronized to the 1st one. This requires that the 1st one
     * only plays single cycles. Of the 2nd one only the start of its loops is played.
     *
     * @param sounds1 The sounds of the 1st oscillator
     * @param sounds2 The sounds of the 2nd oscillator
     * @return True if it can be synchronized
     */
    public static boolean canSynchronize (final List<DSS1MultiSound.Sound> sounds1, final List<DSS1MultiSound.Sound> sounds2)
    {
        return !sounds1.isEmpty () && sounds1.stream ().allMatch (DSS1WaveCreator::isSingleCycle) && sounds2.stream ().allMatch (sound -> sound.loopStart () >= 0 && sound.zone ().getKeyTracking () > 0);
    }


    /**
     * Create the zones of the 2nd oscillator if it is synchronized to the 1st one.
     *
     * @param sounds1 The sounds of the 1st oscillator
     * @param sounds2 The sounds of the 2nd oscillator
     * @return The zones
     */
    public static List<ISampleZone> createSynchronized (final List<DSS1MultiSound.Sound> sounds1, final List<DSS1MultiSound.Sound> sounds2)
    {
        final List<ISampleZone> zones = new ArrayList<> ();
        for (final DSS1MultiSound.Sound sound1: sounds1)
            for (final DSS1MultiSound.Sound sound2: sounds2)
            {
                final int keyLow = Math.max (sound1.zone ().getKeyLow (), sound2.zone ().getKeyLow ());
                final int keyHigh = Math.min (sound1.zone ().getKeyHigh (), sound2.zone ().getKeyHigh ());
                if (keyLow > keyHigh)
                    continue;
                final double frequency = getOutputRate (sound1, 60) / sound1.samples ().length;
                // The number of samples which are played until the oscillator starts again
                final double length = getOutputRate (sound2, 60) / frequency;
                final short [] loop = Arrays.copyOfRange (sound2.samples (), sound2.loopStart (), sound2.samples ().length);
                // Do not use the word sync, it is a keyword for the detection of the category
                final String name = String.format ("%s Cycle %02d", sound2.zone ().getName (), Integer.valueOf (zones.size () + 1));
                zones.addAll (createZones (sound2.zone (), name, keyLow, keyHigh, loop, length, frequency));
            }
        return zones;
    }


    private static boolean isSingleCycle (final DSS1MultiSound.Sound sound)
    {
        return sound.loopStart () == 0 && sound.samples ().length <= MAX_CYCLE_LENGTH && sound.zone ().getKeyTracking () > 0;
    }


    /**
     * Get the number of samples per second which are output for a key.
     *
     * @param sound The sound
     * @param key The key
     * @return The number of samples
     */
    private static double getOutputRate (final DSS1MultiSound.Sound sound, final int key)
    {
        final ISampleZone zone = sound.zone ();
        return sound.sampleRate () * Math.pow (2, (key - zone.getKeyRoot () + zone.getTuning ()) / 12.0);
    }


    /**
     * Create the zones for a wave.
     *
     * @param source The zone from which to copy all parameters
     * @param name The name of the zones
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param cycle The samples
     * @param length The number of samples which are played until the cycle starts again, can be
     *            larger than the cycle
     * @param frequency The frequency of the wave at the key 60
     * @return The zones
     */
    private static List<ISampleZone> createZones (final ISampleZone source, final String name, final int keyLow, final int keyHigh, final short [] cycle, final double length, final double frequency)
    {
        final List<ISampleZone> zones = new ArrayList<> ();
        int low = keyLow;
        while (low <= keyHigh)
        {
            final int high = getHighKey (low, keyHigh);
            final double highestFrequency = frequency * Math.pow (2, (high - 60) / 12.0);
            final int numHarmonics = Math.clamp ((int) (MAX_FREQUENCY / highestFrequency), 1, MAX_WAVE_LENGTH / 2 - 1);
            // Twice as much samples as necessary to make it easy for the interpolation of the
            // player
            final int waveLength = Math.clamp (4L * numHarmonics, MIN_WAVE_LENGTH, MAX_WAVE_LENGTH);
            final double [] wave = createWave (cycle, length, numHarmonics, waveLength);

            double peak = 0;
            for (final double value: wave)
                peak = Math.max (peak, Math.abs (value));
            final double scale = peak > Short.MAX_VALUE ? Short.MAX_VALUE / peak : 1;
            final short [] samples = new short [waveLength];
            for (int i = 0; i < waveLength; i++)
                samples[i] = (short) Math.round (wave[i] * scale);

            final double root = 60 + 12 * Math.log (SAMPLE_RATE / (double) waveLength / frequency) / Math.log (2);
            final String zoneName = zones.isEmpty () && high == keyHigh ? name : String.format ("%s-%d", name, Integer.valueOf (zones.size () + 1));
            final ISampleZone zone = createZone (source, zoneName, low, high, samples, SAMPLE_RATE, 0, root);
            zone.setGain (source.getGain () - 20 * Math.log10 (scale));
            zones.add (zone);

            low = high + 1;
        }
        return zones;
    }


    /**
     * Create one cycle of a wave with steps.
     *
     * @param cycle The samples
     * @param length The number of samples which are played until the cycle starts again
     * @param numHarmonics The number of harmonics to create
     * @param waveLength The number of samples to create
     * @return The created samples
     */
    private static double [] createWave (final short [] cycle, final double length, final int numHarmonics, final int waveLength)
    {
        // Only the position and the height of the steps is necessary to calculate the harmonics
        final int numSteps = (int) Math.ceil (length);
        final double [] positions = new double [numSteps];
        final double [] heights = new double [numSteps];
        for (int i = 0; i < numSteps; i++)
        {
            positions[i] = 2 * Math.PI * i / length;
            heights[i] = (double) cycle[i % cycle.length] - cycle[(i == 0 ? numSteps - 1 : i - 1) % cycle.length];
        }

        final double [] sine = new double [waveLength];
        for (int i = 0; i < waveLength; i++)
            sine[i] = Math.sin (2 * Math.PI * i / waveLength);

        final double [] wave = new double [waveLength];
        for (int harmonic = 1; harmonic <= numHarmonics; harmonic++)
        {
            double a = 0;
            double b = 0;
            for (int i = 0; i < numSteps; i++)
                if (heights[i] != 0)
                {
                    a += heights[i] * Math.cos (harmonic * positions[i]);
                    b += heights[i] * Math.sin (harmonic * positions[i]);
                }
            a /= Math.PI * harmonic;
            b /= Math.PI * harmonic;
            for (int i = 0; i < waveLength; i++)
            {
                final int phase = harmonic * i % waveLength;
                wave[i] += a * sine[phase] - b * sine[(phase + waveLength / 4) % waveLength];
            }
        }
        return wave;
    }
}
