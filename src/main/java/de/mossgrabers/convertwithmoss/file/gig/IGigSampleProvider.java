// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.io.IOException;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;


/**
 * Provides the data of a sample which is written to the wave pool of a GigaStudio file. The audio
 * data is requested only when the sample is written to keep the memory usage low.
 *
 * @author Jürgen Moßgraber
 */
public interface IGigSampleProvider
{
    /**
     * Get the name of the sample.
     *
     * @return The name
     */
    String getName ();


    /**
     * Get the number of channels of the sample.
     *
     * @return 1 or 2
     */
    int getChannels ();


    /**
     * Get the MIDI note which plays the sample at its original pitch.
     *
     * @return The note
     */
    int getUnityNote ();


    /**
     * Get the loop of the sample.
     *
     * @return The loop, if any
     */
    Optional<ISampleLoop> getLoop ();


    /**
     * Read the audio data. The format must be 16 or 24-bit PCM with 1 or 2 channels.
     *
     * @return The audio data
     * @throws IOException Could not read the audio data
     */
    WaveFile readWaveFile () throws IOException;
}
