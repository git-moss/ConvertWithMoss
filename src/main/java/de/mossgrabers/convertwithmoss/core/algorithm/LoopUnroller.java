// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.algorithm;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.UnsupportedAudioFileException;

import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LoopType;
import de.mossgrabers.convertwithmoss.file.AudioFileReaders;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;


/**
 * Converts alternating loops to forward loops, which sound the same but can be played by all
 * destinations. The backwards played part of the loop is added to the audio and becomes the 2nd
 * half of the loop. The first and the last frame of the loop are not repeated at the turning
 * points: the loop A B C D is played as A B C D C B, A B C D C B, ...
 * <p>
 * If the loop is played until its end when the key is released, the loop is added once more in
 * forward direction, so that the audio continues seamlessly with the part behind the loop.
 * Otherwise, the audio behind the loop is never played and is removed.
 *
 * @author Jürgen Moßgraber
 */
public final class LoopUnroller
{
    /**
     * The result of the conversion.
     *
     * @param converted The number of loops which were converted
     * @param skipped The number of alternating loops which could not be converted
     */
    public record Result (int converted, int skipped)
    {
        // Intentionally empty
    }


    /**
     * Constructor.
     */
    private LoopUnroller ()
    {
        // Intentionally empty
    }


    /**
     * Convert the alternating loops of all given zones to forward loops. The loops of reversed
     * zones and of zones with several loops are not converted. One-shots are ignored since they do
     * not play their loop.
     *
     * @param sampleZones The zones whose loops to convert
     * @param sharedSampleData The already created sample data by the hash of its content, see
     *            {@link AudioSampleReducer#reduceSamples}
     * @return The number of converted and skipped loops
     * @throws IOException Could not read a sample
     * @throws UnsupportedAudioFileException The audio format is not supported
     */
    public static Result unroll (final List<ISampleZone> sampleZones, final Map<String, WeakReference<WavFileSampleData>> sharedSampleData) throws IOException, UnsupportedAudioFileException
    {
        int converted = 0;
        int skipped = 0;
        for (final ISampleZone zone: sampleZones)
        {
            final List<ISampleLoop> loops = zone.getLoops ();
            final int numberOfLoops = (int) loops.stream ().filter (loop -> loop.getType () == LoopType.ALTERNATING).count ();
            if (numberOfLoops == 0 || zone.isOneShot ())
                continue;

            if (loops.size () == 1 && !zone.isReversed () && unrollLoop (zone, loops.get (0), sharedSampleData))
                converted++;
            else
                skipped += numberOfLoops;
        }
        return new Result (converted, skipped);
    }


    /**
     * Convert the alternating loop of a zone.
     *
     * @param zone The zone
     * @param loop The only loop of the zone
     * @param sharedSampleData The already created sample data by the hash of its content
     * @return True if the loop was converted, false if its position is not valid
     * @throws IOException Could not read the sample
     * @throws UnsupportedAudioFileException The audio format is not supported
     */
    private static boolean unrollLoop (final ISampleZone zone, final ISampleLoop loop, final Map<String, WeakReference<WavFileSampleData>> sharedSampleData) throws IOException, UnsupportedAudioFileException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
            return false;

        final ByteArrayOutputStream wavOut = new ByteArrayOutputStream ();
        sampleData.get ().writeSample (wavOut);
        try (final AudioInputStream audioInputStream = AudioFileReaders.getAudioInputStream (new ByteArrayInputStream (wavOut.toByteArray ())))
        {
            final AudioFormat format = audioInputStream.getFormat ();
            final int frameSize = format.getFrameSize ();
            final byte [] audio = audioInputStream.readAllBytes ();
            final int numberOfFrames = audio.length / frameSize;

            final int start = Math.max (0, loop.getStart ());
            // A loop end of -1 (or beyond the audio) means "loop to the end of the sample"
            int end = loop.getEnd ();
            if (end < 0 || end >= numberOfFrames)
                end = numberOfFrames - 1;
            if (start > end)
                return false;

            // The turning points are not repeated. A loop with 1 or 2 frames sounds the same in
            // both directions
            final int reversedFrames = Math.max (0, end - start - 1);
            final boolean isLoopUntilRelease = loop.isLoopUntilRelease ();

            final ByteArrayOutputStream out = new ByteArrayOutputStream (audio.length + 2 * reversedFrames * frameSize);
            out.write (audio, 0, (end + 1) * frameSize);
            for (int frame = end - 1; frame > start; frame--)
                out.write (audio, frame * frameSize, frameSize);

            if (isLoopUntilRelease)
            {
                // The stop of the zone is exclusive
                final int stop = zone.getStop () > end && zone.getStop () <= numberOfFrames ? zone.getStop () : numberOfFrames;
                out.write (audio, start * frameSize, (stop - start) * frameSize);
            }

            final byte [] unrolledAudio = out.toByteArray ();
            final int unrolledFrames = unrolledAudio.length / frameSize;
            final byte [] wavData = AudioSampleReducer.audioStreamToWavBytes (new AudioInputStream (new ByteArrayInputStream (unrolledAudio), format, unrolledFrames));
            zone.setSampleData (AudioSampleReducer.getSharedSampleData (wavData, sharedSampleData));
            zone.setStop (unrolledFrames);

            loop.setType (LoopType.FORWARDS);
            loop.setStart (start);
            loop.setEnd (end + reversedFrames);
            // The turning points are seamless, a cross-fade would only smear them
            loop.setCrossfade (0);
            return true;
        }
    }
}
