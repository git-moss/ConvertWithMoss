// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.gig;

import java.io.IOException;
import java.io.OutputStream;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.AbstractSampleData;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;
import de.mossgrabers.convertwithmoss.file.gig.GigSample;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;


/**
 * The data of a sample stored in a GigaStudio file. The audio data is read (and decompressed) only
 * when the sample is written.
 *
 * @author Jürgen Moßgraber
 */
public class GigSampleData extends AbstractSampleData
{
    private final GigSample sample;


    /**
     * Constructor.
     *
     * @param sample The sample in the GIG file
     */
    public GigSampleData (final GigSample sample)
    {
        this.sample = sample;
    }


    /** {@inheritDoc} */
    @Override
    public void writeSample (final OutputStream outputStream) throws IOException
    {
        final byte [] audioData = this.sample.readAudio ();
        final WaveFile waveFile = new WaveFile (this.sample.getChannels (), this.sample.getSampleRate (), this.sample.getBitsPerSample (), audioData);
        waveFile.write (outputStream);
    }


    /** {@inheritDoc} */
    @Override
    public void addZoneData (final ISampleZone zone, final boolean addRootKey, final boolean addLoops) throws IOException
    {
        // All data is read from the dimension region
    }


    /** {@inheritDoc} */
    @Override
    protected void createAudioMetadata () throws IOException
    {
        this.audioMetadata = new DefaultAudioMetadata (this.sample.getChannels (), this.sample.getSampleRate (), this.sample.getBitsPerSample (), this.sample.getNumberOfFrames ());
    }
}
