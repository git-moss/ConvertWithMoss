// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.s1000;

import java.io.IOException;
import java.util.List;

import de.mossgrabers.convertwithmoss.exception.CompressionNotSupportedException;
import de.mossgrabers.convertwithmoss.file.wav.SampleChunk;
import de.mossgrabers.convertwithmoss.file.wav.SampleChunk.SampleChunkLoop;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiDiskImage;
import de.mossgrabers.convertwithmoss.format.akai.diskformat.AkaiStreamWhence;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.tools.ui.Functions;


/**
 * An Akai sample. Note: the word 'sample' is used on two levels. On one hand it represents a single
 * measurement value (e.g. see the method getSamples()) and on the other hand it is used for a whole
 * series of such measurements (as in the class name AkaiSample).
 *
 * @author Jürgen Moßgraber
 */
public class AkaiS1000Sample
{
    /** The loop mode PLAY_TO_END (= one-shot): a note-off is ignored, no loops are played. */
    public static final int              LOOP_MODE_PLAY_TO_END = 3;

    /** ID for a sample structure. */
    private static final int             AKAI_SAMPLE_ID        = 3;

    /** Position in the image where the sample starts. */
    private int                          imageOffset;

    private String                       name;
    private byte                         midiRootNote;

    /** -50...+50 */
    private byte                         tuneCents;
    /** -50...+50 */
    private byte                         tuneSemitones;

    private int                          startMarker;
    private int                          endMarker;

    private byte                         activeLoops;
    /** 0 = No Loop. */
    private byte                         firstActiveLoop;
    /** Loop mode: 0=in release 1=until release, 2=none, 3=play to end. */
    private byte                         loopMode;
    @SuppressWarnings("unused")
    private byte                         loopTuneOffset;

    private final AkaiS1000SampleLoop [] loops                 = new AkaiS1000SampleLoop [8];

    private int                          samplingFrequency;
    private int                          numberOfSamples;
    private short []                     samples;
    private WavFileSampleData            wavFileSampleData;


    /**
     * Constructor.
     *
     * @param disk The disk to read from
     * @param dataPosition The position where the data starts
     * @param isS3000 If it is an S3000 sample, which has a longer header (192 instead of 150 bytes)
     * @throws IOException Could not read the sample
     */
    public AkaiS1000Sample (final AkaiDiskImage disk, final int dataPosition, final boolean isS3000) throws IOException
    {
        disk.setPosition (dataPosition, AkaiStreamWhence.START);

        final int id = disk.readInt8 ();
        if (id != AKAI_SAMPLE_ID) // && id != AKAI_SAMPLE_ID2)
            throw new IOException (Functions.getMessage ("IDS_S1000_UNKNOWN_SAMPLE_ID", Integer.toString (id)));

        // 0 for 22050Hz, 1 for 44100Hz
        final int sampleRateIndex = disk.readInt8 ();
        this.midiRootNote = disk.readInt8 ();

        this.name = disk.readText ();

        // Always 128 - skip
        disk.readInt8 ();
        this.activeLoops = disk.readInt8 ();
        this.firstActiveLoop = disk.readInt8 ();
        // Always 0 - skip
        disk.readInt8 ();
        this.loopMode = disk.readInt8 ();
        this.tuneCents = disk.readInt8 ();
        this.tuneSemitones = disk.readInt8 ();

        // Always 0, 8, 2, 0 - skip
        for (int i = 0; i < 4; i++)
            disk.readInt8 ();

        this.numberOfSamples = disk.readInt32 ();
        this.startMarker = disk.readInt32 ();
        this.endMarker = disk.readInt32 ();

        for (int i = 0; i < 8; i++)
            this.loops[i] = new AkaiS1000SampleLoop (disk);

        // 0, 0, 255, 255 - skip
        disk.readInt32 ();
        this.samplingFrequency = disk.readInt16 () & 0xFFFF;
        // The sampler only fills in the exact frequency for the samples which it records at
        // 44100Hz, the ones recorded at 22050Hz leave it at zero and are only marked as such by the
        // index at the start of the header. Without that fall-back such a sample claims a sample
        // rate of 0Hz, which makes the written file unplayable and lets the re-sampling of the
        // processing options fail
        if (this.samplingFrequency == 0)
            this.samplingFrequency = sampleRateIndex == 0 ? 22050 : 44100;
        // Only valid on S3000 series
        this.loopTuneOffset = disk.readInt8 ();

        this.imageOffset = dataPosition + (isS3000 ? 192 : 150);

        disk.setPosition (this.imageOffset, AkaiStreamWhence.START);
        this.samples = new short [this.numberOfSamples];
        disk.readInt16 (this.samples, this.numberOfSamples);
    }


    /**
     * Constructor.
     *
     * @param sampleName The name of the sample
     * @param wavFileSampleData The wave file / sample data
     * @throws CompressionNotSupportedException Could not get the length of the sample
     * @throws IOException Could not retrieve the WAV file
     */
    public AkaiS1000Sample (final String sampleName, final WavFileSampleData wavFileSampleData) throws CompressionNotSupportedException, IOException
    {
        this.wavFileSampleData = wavFileSampleData;
        final WaveFile waveFile = wavFileSampleData.getWaveFile ();

        final SampleChunk sampleChunk = waveFile.getSampleChunk ();
        // Existence has been checked already

        this.name = sampleName;
        this.midiRootNote = (byte) sampleChunk.getMIDIUnityNoteRaw ();

        this.tuneCents = (byte) Math.clamp (sampleChunk.getMIDIPitchFractionAsCents (), -50, 50);
        this.tuneSemitones = 0;

        this.startMarker = 0;
        this.endMarker = waveFile.getDataChunk ().calculateLength (waveFile.getFormatChunk ()) - 1;

        final List<SampleChunkLoop> sampleLoops = sampleChunk.getLoops ();
        if (sampleLoops.isEmpty ())
            return;

        this.activeLoops = 1;
        this.firstActiveLoop = 0;
        this.loopMode = 1;

        final SampleChunkLoop sampleChunkLoop = sampleLoops.get (0);
        final int end = sampleChunkLoop.getEnd ();
        this.loops[0] = new AkaiS1000SampleLoop ();
        this.loops[0].setEndMarker (end);
        this.loops[0].setCoarseLength (end - sampleChunkLoop.getStart ());
    }


    /**
     * Get the name of the sample.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the root note of the sample.
     *
     * @return The root note in the range of [0..127]
     */
    public byte getMidiRootNote ()
    {
        return this.midiRootNote;
    }


    /**
     * Get the fine-tuning.
     *
     * @return The tuning by in the range of [-128..127], needs to be scaled to [-50..+50]!
     */
    public int getTuneCents ()
    {
        return this.tuneCents;
    }


    /**
     * Get the semi-tone tuning.
     *
     * @return The tuning in the range of [-50..+50]
     */
    public int getTuneSemitones ()
    {
        return this.tuneSemitones;
    }


    /**
     * Get the play-back start of the sample.
     *
     * @return The start sample
     */
    public int getStartMarker ()
    {
        return this.startMarker;
    }


    /**
     * Get the play-back end of the sample.
     *
     * @return The end sample
     */
    public int getEndMarker ()
    {
        return this.endMarker;
    }


    /**
     * Get the number of active loops.
     *
     * @return The number of active loops
     */
    public byte getActiveLoops ()
    {
        return this.activeLoops;
    }


    /**
     * Get the first active loop.
     *
     * @return The first active loop, 0 means none
     */
    public byte getFirstActiveLoop ()
    {
        return this.firstActiveLoop;
    }


    /**
     * Get the loop mode. 0=LOOP_IN_REL 1=LOOP_UNTIL_REL, 2=NO LOOPING, 3=PLAY_TO_END
     * <p>
     * LOOP_IN_REL: when a key is pressed, the sample will play through all the loops until the
     * first HOLD loop is reached. When the key is released, the HOLD loop will continue to play as
     * the release falls away.
     * <p>
     * LOOP_UNTIL_REL: Again, the sample will play, with all loops, until the first HOLD loop is
     * reached. However, when the key is released, the loop will end, and the remaining portion of
     * the sample (if any) will be played.
     * <p>
     * NO LOOPING: it plays the sample through without loops for as long as the key is held down. As
     * soon as the key is released, the sound will start to decay.
     * <p>
     * PLAY_TO_END (= one-shot): no loops are played, but an instantaneous trigger signal or key
     * press will play the whole of the sample (the key does not have to be pressed for the whole
     * length of the sample).
     *
     * @return The loop mode
     */
    public byte getLoopMode ()
    {
        return this.loopMode;
    }


    /**
     * Get all loops.
     *
     * @return The loops
     */
    public AkaiS1000SampleLoop [] getLoops ()
    {
        return this.loops;
    }


    /**
     * Get the sampling frequency.
     *
     * @return The frequency in Hertz, e.g. 44100
     */
    public int getSamplingFrequency ()
    {
        return this.samplingFrequency;
    }


    /**
     * Get the number of samples (= individual measurements).
     *
     * @return The number of samples
     */
    public int getNumberOfSamples ()
    {
        return this.numberOfSamples;
    }


    /**
     * Get all 16-bit samples.
     *
     * @return All samples, the length matches the result of getNumberOfSamples()
     */
    public short [] getSamples ()
    {
        return this.samples;
    }


    /**
     * Get the MESA WAV file.
     *
     * @return The WAV file used by MESA
     */
    public WavFileSampleData getWavFileSampleData ()
    {
        return this.wavFileSampleData;
    }
}