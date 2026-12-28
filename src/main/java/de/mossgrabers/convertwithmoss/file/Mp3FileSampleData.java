// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.AbstractFileSampleData;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultAudioMetadata;


/**
 * The data of a MP3 sample file or a WAV file which contains MP3 data.
 *
 * @author Jürgen Moßgraber
 */
public class Mp3FileSampleData extends AbstractFileSampleData
{
    /** The resolution of the decoded audio. */
    private static final int BIT_RESOLUTION = 16;


    /**
     * Constructor.
     *
     * @param file The file where the sample is stored
     * @throws IOException Could not read the file or it does not contain MP3 data
     */
    public Mp3FileSampleData (final File file) throws IOException
    {
        super (file);

        // Only reads the headers, the audio is decoded when it is written
        final Mp3Info info = new Mp3Info (Files.readAllBytes (file.toPath ()));
        this.audioMetadata = new DefaultAudioMetadata (info.getChannels (), info.getSampleRate (), BIT_RESOLUTION, info.getNumberOfSamples ());
    }


    /** {@inheritDoc} */
    @Override
    public void writeSample (final OutputStream outputStream) throws IOException
    {
        final byte [] data = Files.readAllBytes (this.sampleFile.toPath ());
        final Mp3Info info = new Mp3Info (data);
        final int frameSize = info.getChannels () * BIT_RESOLUTION / 8;

        final byte [] decodedData;
        try
        {
            decodedData = AudioFileUtils.decompress (new ByteArrayInputStream (data, info.getDataOffset (), info.getDataLength ()));
        }
        catch (final RuntimeException ex)
        {
            throw new IOException (ex);
        }

        // Remove the silence which was added by the encoder and the decoder, otherwise loops are at
        // the wrong position. The end is filled up if the decoder skipped damaged frames
        final int start = Math.min (decodedData.length, info.getSamplesToSkip () * frameSize);
        final byte [] audioData = Arrays.copyOfRange (decodedData, start, start + info.getNumberOfSamples () * frameSize);

        final AudioFormat format = new AudioFormat (info.getSampleRate (), BIT_RESOLUTION, info.getChannels (), true, false);
        final ByteArrayOutputStream wavOutput = new ByteArrayOutputStream ();
        try (final AudioInputStream audioStream = new AudioInputStream (new ByteArrayInputStream (audioData), format, info.getNumberOfSamples ()))
        {
            AudioSystem.write (audioStream, AudioFileFormat.Type.WAVE, wavOutput);
        }
        wavOutput.writeTo (outputStream);
    }


    /** {@inheritDoc} */
    @Override
    public void addZoneData (final ISampleZone zone, final boolean addRootKey, final boolean addLoops) throws IOException
    {
        // MP3 stores no root key and no loops, but the length of the audio is the play range of the
        // zone as long as the source format did not set one - like every other sample format
        if (zone.getStart () < 0)
            zone.setStart (0);
        if (zone.getStop () <= 0)
            zone.setStop (this.getAudioMetadata ().getNumberOfSamples ());
    }


    /** {@inheritDoc} */
    @Override
    public void updateMetadata (final IMetadata metadata)
    {
        // Could be implemented with e.g. JAudioTagger
    }
}
