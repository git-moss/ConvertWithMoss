// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.gig;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.file.dls.DlsRiffChunkId;


/**
 * A dimension region of a GigaStudio region. It references one sample and contains all parameters
 * for playing it back. The parameters are stored in the DLS wave sample chunk (wsmp) and the
 * GigaStudio specific chunk '3ewa'.
 *
 * @author Jürgen Moßgraber
 */
public class GigDimensionRegion
{
    /** All exponential (time and frequency) parameters use this basis. */
    private static final double    EXPONENTIAL_BASE     = 1.000000008813822;
    /** The value of the decay 2 time which indicates an infinite sustain. */
    private static final int       INFINITE_SUSTAIN     = 0x7FFFFFFF;
    /** The size of the wave sample chunk, it always contains space for 1 loop. */
    private static final int       WAVE_SAMPLE_SIZE     = 36;
    /** The size of the parameter chunk before version 3. */
    private static final int       PARAMETER_SIZE       = 140;
    /** The size of the parameter chunk since version 3. */
    private static final int       PARAMETER_SIZE_V3    = 148;
    /** The index 0 of a linear velocity curve, the indices 1-4 are less sensitive. */
    private static final int       LINEAR_CURVE         = 5;

    // Line-segment approximations of the velocity curves (x/y pairs)
    private static final int [] [] VELOCITY_CURVES      =
    {
        // Non-linear
        {
            1,
            4,
            24,
            5,
            57,
            17,
            92,
            57,
            122,
            127,
            127,
            127
        },
        {
            1,
            4,
            46,
            9,
            93,
            56,
            118,
            106,
            123,
            127,
            127,
            127
        },
        {
            1,
            4,
            46,
            9,
            57,
            20,
            102,
            107,
            107,
            127,
            127,
            127
        },
        {
            1,
            15,
            10,
            19,
            67,
            73,
            80,
            80,
            90,
            98,
            98,
            127,
            127,
            127
        },
        {
            1,
            25,
            33,
            57,
            82,
            81,
            92,
            127,
            127,
            127
        },
        // Linear
        {
            1,
            1,
            127,
            127
        },
        {
            1,
            21,
            127,
            127
        },
        {
            1,
            45,
            127,
            127
        },
        {
            1,
            74,
            127,
            127
        },
        {
            1,
            127,
            127,
            127
        },
        // Special
        {
            1,
            2,
            76,
            10,
            90,
            15,
            95,
            20,
            99,
            28,
            103,
            44,
            113,
            127,
            127,
            127
        },
        {
            1,
            2,
            27,
            5,
            67,
            18,
            89,
            29,
            95,
            35,
            107,
            67,
            118,
            127,
            127,
            127
        },
        {
            1,
            1,
            33,
            1,
            53,
            5,
            61,
            13,
            69,
            32,
            79,
            74,
            85,
            90,
            91,
            127,
            127,
            127
        },
        {
            1,
            32,
            28,
            35,
            66,
            48,
            89,
            59,
            95,
            65,
            99,
            73,
            117,
            127,
            127,
            127
        },
        {
            1,
            4,
            23,
            5,
            49,
            13,
            57,
            17,
            92,
            57,
            122,
            127,
            127,
            127
        }
    };

    // Wave sample chunk
    private int                    unityNote            = 60;
    private int                    fineTune             = 0;
    private int                    gain                 = 0;
    private final List<int []>     loops                = new ArrayList<> ();

    // Amplitude envelope
    private double                 eg1PreAttack         = 0;
    private double                 eg1Attack            = 0;
    private double                 eg1Decay1            = 0.005;
    private double                 eg1Decay2            = 0;
    private boolean                eg1InfiniteSustain   = true;
    private double                 eg1Sustain           = 1;
    private double                 eg1Release           = 0.3;

    // Pitch envelope
    private double                 eg3Attack            = 0;
    private int                    eg3Depth             = 0;

    // Pitch LFO
    private double                 lfo3Frequency        = 1;
    private int                    lfo3InternalDepth    = 0;
    private int                    lfo3ControlDepth     = 0;
    private int                    lfo3Controller       = 0;

    private int                    velocityResponse     = 3;
    private int                    velocityScaling      = 32;
    private int                    sampleStartOffset    = 0;
    private boolean                pitchTrack           = true;
    private int                    pan                  = 0;
    private int                    velocityUpperLimit   = 0;

    // Filter
    private boolean                filterEnabled        = false;
    private int                    filterCutoff         = 127;
    private int                    filterResonance      = 0;
    private int                    filterType           = 0;
    private boolean                filterKeyTracking    = false;

    private final int []           dimensionUpperLimits = new int [8];


    /**
     * Constructor for a dimension region with default values.
     */
    public GigDimensionRegion ()
    {
        Arrays.fill (this.dimensionUpperLimits, 127);
    }


    /**
     * Constructor.
     *
     * @param dimensionRegionList The '3ewl' list chunk of the dimension region
     */
    public GigDimensionRegion (final GigChunk dimensionRegionList)
    {
        final Optional<GigChunk> waveSampleChunk = dimensionRegionList.getSubChunk (DlsRiffChunkId.WSMP_ID);
        if (waveSampleChunk.isPresent ())
            this.readWaveSample (waveSampleChunk.get ());

        final Optional<GigChunk> parameterChunk = dimensionRegionList.getSubChunk (GigRiffChunkId.CHUNK_3EWA);
        if (parameterChunk.isPresent () && parameterChunk.get ().hasData (140))
            this.readParameters (parameterChunk.get ());
        else
            Arrays.fill (this.dimensionUpperLimits, 127);
    }


    /**
     * Read the DLS wave sample chunk.
     *
     * @param chunk The chunk
     */
    private void readWaveSample (final GigChunk chunk)
    {
        if (!chunk.hasData (20))
            return;

        final int headerSize = (int) chunk.getUnsigned32 (0);
        this.unityNote = chunk.getUnsigned16 (4);
        this.fineTune = chunk.getSigned16 (6);
        this.gain = chunk.getSigned32 (8);
        final long numLoops = chunk.getUnsigned32 (16);

        int offset = headerSize;
        for (long i = 0; i < numLoops; i++)
        {
            if (!chunk.hasData (offset + 16))
                break;
            final int loopSize = (int) chunk.getUnsigned32 (offset);
            final int loopStart = (int) chunk.getUnsigned32 (offset + 8);
            final int loopLength = (int) chunk.getUnsigned32 (offset + 12);
            this.loops.add (new int []
            {
                loopStart,
                loopLength
            });
            offset += Math.max (16, loopSize);
        }
    }


    /**
     * Read the GigaStudio parameters chunk ('3ewa').
     *
     * @param chunk The chunk
     */
    private void readParameters (final GigChunk chunk)
    {
        this.lfo3Frequency = decodeExponential (chunk.getSigned32 (4));
        this.eg3Attack = decodeExponential (chunk.getSigned32 (8));
        this.lfo3InternalDepth = chunk.getSigned16 (18);
        this.lfo3ControlDepth = chunk.getSigned16 (26);

        this.eg1Attack = decodeExponential (chunk.getSigned32 (28));
        this.eg1Decay1 = decodeExponential (chunk.getSigned32 (32));
        this.eg1Sustain = chunk.getUnsigned16 (38) / 1000.0;
        this.eg1Release = decodeExponential (chunk.getSigned32 (40));
        final int eg1Decay2Value = chunk.getSigned32 (80);
        this.eg1Decay2 = decodeExponential (eg1Decay2Value);
        this.eg1InfiniteSustain = eg1Decay2Value == INFINITE_SUSTAIN;
        this.eg1PreAttack = chunk.getUnsigned16 (86) / 1000.0;

        this.velocityResponse = chunk.getUnsigned8 (96);
        this.velocityScaling = chunk.getUnsigned8 (98);
        this.sampleStartOffset = chunk.getUnsigned16 (104);
        // Bit 0 set means that the pitch does NOT follow the keyboard
        this.pitchTrack = (chunk.getUnsigned8 (108) & 0x01) == 0;
        // Signed 7 bit value
        final int panValue = chunk.getUnsigned8 (109);
        this.pan = panValue < 64 ? panValue : -(panValue - 63);

        final int lfo3Control = chunk.getUnsigned8 (112);
        this.lfo3Controller = lfo3Control & 0x07;

        // Positive values up to 1200, negative values are stored as 12-bit complement
        final int eg3DepthValue = chunk.getUnsigned16 (116);
        this.eg3Depth = eg3DepthValue <= 1200 ? eg3DepthValue : -((eg3DepthValue ^ 0xFFF) + 1);

        this.velocityUpperLimit = chunk.getSigned8 (124);

        final int cutoff = chunk.getUnsigned8 (132);
        this.filterEnabled = (cutoff & 0x80) != 0;
        this.filterCutoff = cutoff & 0x7F;
        this.filterResonance = chunk.getUnsigned8 (136) & 0x7F;
        this.filterKeyTracking = (chunk.getUnsigned8 (137) & 0x80) != 0;
        this.filterType = chunk.getUnsigned8 (139);
        // Bit 6 of the pitch LFO controller selects the 'turbo' low-pass filter
        if (this.filterType == 0 && (lfo3Control & 0x40) != 0)
            this.filterType = 0xFF;

        // Only present in version 3 files
        if (chunk.hasData (148))
            for (int i = 0; i < this.dimensionUpperLimits.length; i++)
                this.dimensionUpperLimits[i] = chunk.getUnsigned8 (140 + i);
    }


    /**
     * Create the content of the DLS wave sample chunk (wsmp).
     *
     * @return The content
     */
    public byte [] createWaveSampleData ()
    {
        final ByteBuffer buffer = ByteBuffer.allocate (WAVE_SAMPLE_SIZE).order (ByteOrder.LITTLE_ENDIAN);
        buffer.putInt (20);
        buffer.putShort ((short) this.unityNote);
        buffer.putShort ((short) this.fineTune);
        buffer.putInt (this.gain);
        // The sampler options are used for the cross-fade values, which are not used
        buffer.putInt (0);
        // There is always space for 1 loop
        buffer.putInt (this.loops.isEmpty () ? 0 : 1);
        if (!this.loops.isEmpty ())
        {
            final int [] loop = this.loops.get (0);
            buffer.putInt (16);
            // Forward loop
            buffer.putInt (0);
            buffer.putInt (loop[0]);
            buffer.putInt (loop[1]);
        }
        return buffer.array ();
    }


    /**
     * Create the content of the GigaStudio parameters chunk ('3ewa'). The layout is the one read in
     * readParameters. Values which are not supported are set to the values found in files created
     * by GigaStudio.
     *
     * @param isVersion3 True to create the chunk for version 3, which contains the dimension upper
     *            limits
     * @return The content
     */
    public byte [] createParameterData (final boolean isVersion3)
    {
        final int size = isVersion3 ? PARAMETER_SIZE_V3 : PARAMETER_SIZE;
        final ByteBuffer buffer = ByteBuffer.allocate (size).order (ByteOrder.LITTLE_ENDIAN);
        buffer.putInt (0, size);
        buffer.putInt (4, encodeExponential (this.lfo3Frequency));
        buffer.putInt (8, encodeExponential (this.eg3Attack));
        buffer.putShort (18, (short) this.lfo3InternalDepth);
        buffer.putShort (26, (short) this.lfo3ControlDepth);

        // Amplitude envelope
        buffer.putInt (28, encodeExponential (this.eg1Attack));
        buffer.putInt (32, encodeExponential (this.eg1Decay1));
        buffer.putShort (38, (short) Math.round (Math.clamp (this.eg1Sustain, 0, 1) * 1000));
        buffer.putInt (40, encodeExponential (this.eg1Release));
        buffer.putInt (80, this.eg1InfiniteSustain ? INFINITE_SUSTAIN : encodeExponential (this.eg1Decay2));
        buffer.putShort (86, (short) Math.round (Math.clamp (this.eg1PreAttack, 0, 1) * 1000));

        // Amplitude LFO, filter envelope and filter LFO are not used, use the default values of
        // GigaStudio
        buffer.putInt (48, encodeExponential (3.0));
        buffer.putInt (52, encodeExponential (0));
        buffer.putInt (56, encodeExponential (0.005));
        buffer.putShort (62, (short) 1000);
        buffer.putInt (64, encodeExponential (2.0));
        buffer.putInt (72, encodeExponential (3.0));
        buffer.putInt (88, INFINITE_SUSTAIN);

        buffer.put (96, (byte) this.velocityResponse);
        buffer.put (98, (byte) this.velocityScaling);
        // Unknown, always 10 in files created by GigaStudio
        buffer.put (100, (byte) 10);
        buffer.putShort (104, (short) this.sampleStartOffset);
        buffer.put (108, (byte) (this.pitchTrack ? 0x00 : 0x01));
        buffer.put (109, (byte) (this.pan >= 0 ? this.pan : -this.pan + 63));
        // Self mask: high velocity notes stop low velocity notes
        buffer.put (110, (byte) 0x01);
        // Bit 6 selects the 'turbo' low-pass filter
        buffer.put (112, (byte) (this.lfo3Controller & 0x07 | (this.filterType == 0xFF ? 0x40 : 0x00)));
        buffer.putShort (116, (short) (this.eg3Depth >= 0 ? this.eg3Depth : -this.eg3Depth - 1 ^ 0xFFF));
        buffer.put (124, (byte) this.velocityUpperLimit);

        // Filter
        buffer.put (132, (byte) ((this.filterEnabled ? 0x80 : 0x00) | this.filterCutoff & 0x7F));
        // No cutoff controller
        buffer.put (133, (byte) 0x01);
        buffer.put (134, (byte) 20);
        // Bit 7 set means that the resonance is not dynamic
        buffer.put (136, (byte) (0x80 | this.filterResonance & 0x7F));
        buffer.put (137, (byte) ((this.filterKeyTracking ? 0x80 : 0x00) | 60));
        // Linear velocity curve with a dynamic range of 3
        buffer.put (138, (byte) 3);
        buffer.put (139, (byte) (this.filterType == 0xFF ? 0x00 : this.filterType));

        if (isVersion3)
            for (int i = 0; i < this.dimensionUpperLimits.length; i++)
                buffer.put (140 + i, (byte) this.dimensionUpperLimits[i]);
        return buffer.array ();
    }


    /**
     * Get the MIDI note which plays the sample at its original pitch.
     *
     * @return The note
     */
    public int getUnityNote ()
    {
        return this.unityNote;
    }


    /**
     * Get the fine tuning.
     *
     * @return The fine tuning in cents
     */
    public int getFineTune ()
    {
        return this.fineTune;
    }


    /**
     * Get the gain of the sample. GigaStudio uses the DLS gain value as an attenuation.
     *
     * @return The gain in dB
     */
    public double getGainDecibels ()
    {
        return -this.gain / 655360.0;
    }


    /**
     * Get the loops.
     *
     * @return The loops, each as an array with the start and the length in sample frames
     */
    public List<int []> getLoops ()
    {
        return this.loops;
    }


    /**
     * Get the start level of the amplitude envelope (pre-attack).
     *
     * @return The level in the range of [0..1]
     */
    public double getEG1PreAttack ()
    {
        return this.eg1PreAttack;
    }


    /**
     * Get the attack time of the amplitude envelope.
     *
     * @return The time in seconds
     */
    public double getEG1Attack ()
    {
        return this.eg1Attack;
    }


    /**
     * Get the first decay time of the amplitude envelope.
     *
     * @return The time in seconds
     */
    public double getEG1Decay1 ()
    {
        return this.eg1Decay1;
    }


    /**
     * Get the second decay time of the amplitude envelope, which fades out the sustain level. Only
     * used if the sustain is not infinite.
     *
     * @return The time in seconds
     */
    public double getEG1Decay2 ()
    {
        return this.eg1Decay2;
    }


    /**
     * Check if the sustain of the amplitude envelope is infinite.
     *
     * @return True if the sustain level is held until the note is released
     */
    public boolean isEG1InfiniteSustain ()
    {
        return this.eg1InfiniteSustain;
    }


    /**
     * Get the sustain level of the amplitude envelope.
     *
     * @return The level in the range of [0..1]
     */
    public double getEG1Sustain ()
    {
        return this.eg1Sustain;
    }


    /**
     * Get the release time of the amplitude envelope.
     *
     * @return The time in seconds
     */
    public double getEG1Release ()
    {
        return this.eg1Release;
    }


    /**
     * Get the attack time of the pitch envelope.
     *
     * @return The time in seconds
     */
    public double getEG3Attack ()
    {
        return this.eg3Attack;
    }


    /**
     * Get the depth of the pitch envelope.
     *
     * @return The depth in cents (-1200..1200)
     */
    public int getEG3Depth ()
    {
        return this.eg3Depth;
    }


    /**
     * Get the frequency of the pitch LFO.
     *
     * @return The frequency in Hertz
     */
    public double getLFO3Frequency ()
    {
        return this.lfo3Frequency;
    }


    /**
     * Get the internal depth of the pitch LFO.
     *
     * @return The depth in cents (-1200..1200)
     */
    public int getLFO3InternalDepth ()
    {
        return this.lfo3InternalDepth;
    }


    /**
     * Get the depth of the pitch LFO which is controlled by the LFO controller.
     *
     * @return The depth in cents (-1200..1200)
     */
    public int getLFO3ControlDepth ()
    {
        return this.lfo3ControlDepth;
    }


    /**
     * Get the controller of the pitch LFO.
     *
     * @return 0 = internal, 1 = modulation wheel, 2 = aftertouch, 3 = internal and modulation
     *         wheel, 4 = internal and aftertouch
     */
    public int getLFO3Controller ()
    {
        return this.lfo3Controller;
    }


    /**
     * Get the number of sample frames by which the playback start is moved.
     *
     * @return The offset in sample frames
     */
    public int getSampleStartOffset ()
    {
        return this.sampleStartOffset;
    }


    /**
     * Check if the pitch follows the played key.
     *
     * @return True if the pitch follows the keyboard
     */
    public boolean isPitchTrack ()
    {
        return this.pitchTrack;
    }


    /**
     * Get the panning.
     *
     * @return The panning in the range of [-64..63]
     */
    public int getPan ()
    {
        return this.pan;
    }


    /**
     * Get the upper velocity limit of the velocity zone of a version 2 file.
     *
     * @return The limit, 0 if not set
     */
    public int getVelocityUpperLimit ()
    {
        return this.velocityUpperLimit;
    }


    /**
     * Get the upper limit of the zone of the dimension in the given slot (only version 3 files).
     *
     * @param slot The slot of the dimension (0-7)
     * @return The upper limit, 0 if not set
     */
    public int getDimensionUpperLimit (final int slot)
    {
        return this.dimensionUpperLimits[slot];
    }


    /**
     * Check if the filter is enabled.
     *
     * @return True if enabled
     */
    public boolean isFilterEnabled ()
    {
        return this.filterEnabled;
    }


    /**
     * Get the cutoff of the filter.
     *
     * @return The cutoff in the range of [0..127]
     */
    public int getFilterCutoff ()
    {
        return this.filterCutoff;
    }


    /**
     * Get the resonance of the filter.
     *
     * @return The resonance in the range of [0..127]
     */
    public int getFilterResonance ()
    {
        return this.filterResonance;
    }


    /**
     * Get the type of the filter.
     *
     * @return 0x00 = low-pass, 0xFF = low-pass turbo, 0x01 = band-pass, 0x02 = high-pass, 0x03 =
     *         band-reject, 0x1n = low-pass, 0x2n = high-pass, 0x3n = band-pass, 0x4n = band-reject
     *         with n poles
     */
    public int getFilterType ()
    {
        return this.filterType;
    }


    /**
     * Check if the filter cutoff follows the played key.
     *
     * @return True if the cutoff follows the keyboard
     */
    public boolean isFilterKeyTracking ()
    {
        return this.filterKeyTracking;
    }


    /**
     * Set the MIDI note which plays the sample at its original pitch.
     *
     * @param unityNote The note
     */
    public void setUnityNote (final int unityNote)
    {
        this.unityNote = Math.clamp (unityNote, 0, 127);
    }


    /**
     * Set the fine tuning.
     *
     * @param fineTune The fine tuning in cents
     */
    public void setFineTune (final int fineTune)
    {
        this.fineTune = Math.clamp (fineTune, Short.MIN_VALUE, Short.MAX_VALUE);
    }


    /**
     * Set the gain of the sample.
     *
     * @param gainDecibels The gain in dB
     */
    public void setGainDecibels (final double gainDecibels)
    {
        // GigaStudio uses the DLS gain value as an attenuation
        this.gain = (int) Math.round (Math.clamp (-gainDecibels, -3000, 3000) * 655360.0);
    }


    /**
     * Set the loop. Only 1 loop is supported.
     *
     * @param start The start of the loop in sample frames
     * @param length The length of the loop in sample frames
     */
    public void setLoop (final int start, final int length)
    {
        this.loops.clear ();
        this.loops.add (new int []
        {
            start,
            length
        });
    }


    /**
     * Set the amplitude envelope.
     *
     * @param preAttack The start level in the range of [0..1]
     * @param attack The attack time in seconds
     * @param decay The decay time in seconds
     * @param sustain The sustain level in the range of [0..1]
     * @param release The release time in seconds
     */
    public void setEG1 (final double preAttack, final double attack, final double decay, final double sustain, final double release)
    {
        this.eg1PreAttack = preAttack;
        this.eg1Attack = attack;
        this.eg1Decay1 = decay;
        this.eg1Sustain = sustain;
        this.eg1Release = release;
        this.eg1InfiniteSustain = true;
    }


    /**
     * Set the pitch envelope.
     *
     * @param attack The time in seconds to return from the depth to the original pitch
     * @param depth The depth in cents (-1200..1200)
     */
    public void setEG3 (final double attack, final int depth)
    {
        this.eg3Attack = attack;
        this.eg3Depth = Math.clamp (depth, -1200, 1200);
    }


    /**
     * Set the pitch LFO.
     *
     * @param frequency The frequency in Hertz
     * @param internalDepth The permanent depth in cents (-1200..1200)
     * @param controlDepth The depth controlled by the modulation wheel in cents (-1200..1200)
     */
    public void setLFO3 (final double frequency, final int internalDepth, final int controlDepth)
    {
        this.lfo3Frequency = frequency;
        this.lfo3InternalDepth = Math.clamp (internalDepth, -1200, 1200);
        this.lfo3ControlDepth = Math.clamp (controlDepth, -1200, 1200);
        // 0 = internal, 1 = modulation wheel, 3 = internal and modulation wheel
        if (this.lfo3ControlDepth == 0)
            this.lfo3Controller = 0;
        else
            this.lfo3Controller = this.lfo3InternalDepth == 0 ? 1 : 3;
    }


    /**
     * Set how strong the volume depends on the velocity. One of the linear velocity curves is
     * selected which matches best.
     *
     * @param sensitivity The sensitivity in the range of [0..1], 1 means silent at the lowest
     *            velocity, 0 means no influence of the velocity
     */
    public void setVelocitySensitivity (final double sensitivity)
    {
        int bestDepth = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int depth = 0; depth < 5; depth++)
        {
            final double distance = Math.abs (1.0 - VELOCITY_CURVES[LINEAR_CURVE + depth][1] / 127.0 - sensitivity);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                bestDepth = depth;
            }
        }
        this.velocityResponse = LINEAR_CURVE + bestDepth;
        // 20 means no scaling
        this.velocityScaling = 20;
    }


    /**
     * Set the number of sample frames by which the playback start is moved.
     *
     * @param sampleStartOffset The offset in sample frames (0-65535)
     */
    public void setSampleStartOffset (final int sampleStartOffset)
    {
        this.sampleStartOffset = Math.clamp (sampleStartOffset, 0, 0xFFFF);
    }


    /**
     * Set if the pitch follows the played key.
     *
     * @param pitchTrack True if the pitch follows the keyboard
     */
    public void setPitchTrack (final boolean pitchTrack)
    {
        this.pitchTrack = pitchTrack;
    }


    /**
     * Set the panning.
     *
     * @param pan The panning in the range of [-64..63]
     */
    public void setPan (final int pan)
    {
        this.pan = Math.clamp (pan, -64, 63);
    }


    /**
     * Set the upper velocity limit of the velocity zone (used before version 3).
     *
     * @param velocityUpperLimit The limit
     */
    public void setVelocityUpperLimit (final int velocityUpperLimit)
    {
        this.velocityUpperLimit = Math.clamp (velocityUpperLimit, 0, 127);
    }


    /**
     * Set the upper limit of the zone of the dimension in the given slot (used since version 3).
     *
     * @param slot The slot of the dimension (0-7)
     * @param upperLimit The upper limit
     */
    public void setDimensionUpperLimit (final int slot, final int upperLimit)
    {
        this.dimensionUpperLimits[slot] = Math.clamp (upperLimit, 0, 127);
    }


    /**
     * Set the filter.
     *
     * @param type The type of the filter, see getFilterType
     * @param cutoff The cutoff in the range of [0..127]
     * @param resonance The resonance in the range of [0..127]
     * @param keyTracking True if the cutoff follows the keyboard
     */
    public void setFilter (final int type, final int cutoff, final int resonance, final boolean keyTracking)
    {
        this.filterEnabled = true;
        this.filterType = type;
        this.filterCutoff = Math.clamp (cutoff, 0, 127);
        this.filterResonance = Math.clamp (resonance, 0, 127);
        this.filterKeyTracking = keyTracking;
    }


    /**
     * Calculates how strong the volume depends on the velocity. The result is the attenuation at
     * the lowest velocity.
     *
     * @return The sensitivity in the range of [0..1], 1 means silent at the lowest velocity, 0
     *         means no influence of the velocity
     */
    public double getVelocitySensitivity ()
    {
        // 0-4: non-linear, 5-9 linear, 10-14 special curve, the remainder of the division by 5 is
        // the depth
        if (this.velocityResponse >= VELOCITY_CURVES.length)
            return 1;
        final int [] curve = VELOCITY_CURVES[this.velocityResponse];

        // Value of the curve at velocity 1
        double y = curve[1] / 127.0;
        // Scale up for s > 20, down for s < 20 (0 or 20 means no scaling)
        final int s = this.velocityScaling == 0 ? 20 : this.velocityScaling;
        if (s < 20 && y >= 0.5)
            y = y / ((2 - 40.0 / s) * y + 40.0 / s - 1);
        else
            y = y * (s / 20.0);
        return 1.0 - Math.clamp (y, 0, 1);
    }


    /**
     * Decodes an exponential value (time or frequency).
     *
     * @param value The encoded value
     * @return The decoded value (in seconds or Hertz)
     */
    private static double decodeExponential (final int value)
    {
        return Math.pow (EXPONENTIAL_BASE, value);
    }


    /**
     * Encodes an exponential value (time or frequency).
     *
     * @param value The value (in seconds or Hertz)
     * @return The encoded value
     */
    private static int encodeExponential (final double value)
    {
        // 0 is stored as the smallest possible value
        if (value <= 0)
            return Integer.MIN_VALUE;
        final double encoded = Math.log (value) / Math.log (EXPONENTIAL_BASE);
        return (int) Math.round (Math.clamp (encoded, Integer.MIN_VALUE, Integer.MAX_VALUE - 1.0));
    }
}
