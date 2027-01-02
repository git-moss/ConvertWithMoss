// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.util.Arrays;
import java.util.Objects;


/**
 * An element of a voice of the Yamaha EX5/EX5R/EX7: it plays a wave or, in a drum voice, a sample.
 *
 * @author Jürgen Moßgraber
 */
class Ex5Element
{
    /** The size of an element. */
    static final int            SIZE              = 132;

    /** Flag of the play mode: play to the end of the sample after the key was released. */
    static final int            PLAY_MODE_RELEASE = 0x80;
    /** Flag of the play mode: do not play the loop. */
    static final int            PLAY_MODE_NO_LOOP = 0x40;
    /** Flag of the play mode: play backwards. */
    static final int            PLAY_MODE_REVERSE = 0x20;
    /** Flag of the play mode: the other flags replace the ones of the sample. */
    static final int            PLAY_MODE_ACTIVE  = 0x10;

    private static final int    KIND_MASK         = 0x1F;
    private static final int    KIND_WAVE         = 0;
    private static final int    KIND_DRUM         = 3;

    private static final int    OFFSET_FILTER_1   = 89;
    private static final int    OFFSET_FILTER_2   = 104;
    private static final int    RESONANCE_MASK    = 0x1F;

    /** The percentages of the settings of the pitch key scaling. */
    private static final int [] PITCH_SCALINGS    =
    {
        100,
        50,
        20,
        10,
        5,
        0,
        100,
        100
    };

    private final int           number;
    private final byte []       data;


    /**
     * The settings of one of the 2 filters.
     *
     * @param type The type
     * @param hasEnvelope True if the filter envelope changes the cutoff
     * @param hasLfo True if the LFO changes the cutoff
     * @param resonance The resonance 0..31, -1 if it is off
     * @param cutoff The cutoff 0..255
     * @param attenuation The attenuation of the signal, see the format description
     * @param breakPoints The keys of the 4 break points, null if there are none
     * @param offsets The changes of the cutoff at the break points
     * @param keyScaling The key scaling of the cutoff, 0 is none
     * @param velocitySensitivity The velocity sensitivity, 0 is none
     * @param velocityToEnvelope The velocity sensitivity of the levels of the envelope, 0 is none
     * @param envelopeDepth The depth of the envelope, 0 is none
     */
    record Filter (int type, boolean hasEnvelope, boolean hasLfo, int resonance, int cutoff, int attenuation, int [] breakPoints, int [] offsets, int keyScaling, int velocitySensitivity, int velocityToEnvelope, int envelopeDepth)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final Filter other = (Filter) obj;
            return this.type == other.type && this.hasEnvelope == other.hasEnvelope && this.hasLfo == other.hasLfo && this.resonance == other.resonance && this.cutoff == other.cutoff && this.attenuation == other.attenuation && Arrays.equals (this.breakPoints, other.breakPoints) && Arrays.equals (this.offsets, other.offsets) && this.keyScaling == other.keyScaling && this.velocitySensitivity == other.velocitySensitivity && this.velocityToEnvelope == other.velocityToEnvelope && this.envelopeDepth == other.envelopeDepth;
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            int result = Objects.hash (Integer.valueOf (this.type), Boolean.valueOf (this.hasEnvelope), Boolean.valueOf (this.hasLfo), Integer.valueOf (this.resonance), Integer.valueOf (this.cutoff), Integer.valueOf (this.attenuation), Integer.valueOf (this.keyScaling), Integer.valueOf (this.velocitySensitivity), Integer.valueOf (this.velocityToEnvelope), Integer.valueOf (this.envelopeDepth));
            result = 31 * result + Arrays.hashCode (this.breakPoints);
            return 31 * result + Arrays.hashCode (this.offsets);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Filter [type=" + this.type + ", hasEnvelope=" + this.hasEnvelope + ", hasLfo=" + this.hasLfo + ", resonance=" + this.resonance + ", cutoff=" + this.cutoff + ", attenuation=" + this.attenuation + ", breakPoints=" + Arrays.toString (this.breakPoints) + ", offsets=" + Arrays.toString (this.offsets) + ", keyScaling=" + this.keyScaling + ", velocitySensitivity=" + this.velocitySensitivity + ", velocityToEnvelope=" + this.velocityToEnvelope + ", envelopeDepth=" + this.envelopeDepth + "]";
        }
    }


    /**
     * The stages of the pitch or filter envelope.
     *
     * @param levels The levels hold, attack, decay 1, decay 2, release 1 and release 2, 128 is the
     *            center
     * @param times The times to reach these levels, the first one is the time for which the hold
     *            level is kept
     */
    record Envelope (int [] levels, double [] times)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final Envelope other = (Envelope) obj;
            return Arrays.equals (this.levels, other.levels) && Arrays.equals (this.times, other.times);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            final int result = Arrays.hashCode (this.levels);
            return 31 * result + Arrays.hashCode (this.times);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Envelope [levels=" + Arrays.toString (this.levels) + ", times=" + Arrays.toString (this.times) + "]";
        }
    }


    /**
     * Constructor.
     *
     * @param number The number of the element inside of its voice
     * @param data The data of the element
     */
    Ex5Element (final int number, final byte [] data)
    {
        this.number = number;
        this.data = data;
    }


    /**
     * Get the number of the element.
     *
     * @return The number
     */
    public int getNumber ()
    {
        return this.number;
    }


    /**
     * Test if the element plays a wave.
     *
     * @return True if it is a wave
     */
    public boolean isWave ()
    {
        return (this.data[0] & KIND_MASK) == KIND_WAVE;
    }


    /**
     * Test if the element is a key of a drum voice.
     *
     * @return True if it is a drum element
     */
    public boolean isDrum ()
    {
        return (this.data[0] & KIND_MASK) == KIND_DRUM;
    }


    /**
     * Test if the wave or sample is in the preset memory of the device.
     *
     * @return True if it is a preset
     */
    public boolean isPreset ()
    {
        return (this.data[0] & ~KIND_MASK) == 0;
    }


    /**
     * Get the number of the wave or, for a drum element, of the sample.
     *
     * @return The number
     */
    public int getSourceIndex ()
    {
        return this.get (2) << 8 | this.get (3);
    }


    /**
     * Get the panning.
     *
     * @return The panning -64..63
     */
    public int getPanning ()
    {
        final int panning = this.get (4);
        // 0 is the panning by the key, the highest bit is a random panning
        if (panning == 0 || (panning & 0x80) != 0)
            return 0;
        return panning == Ex5Laws.CENTER ? 0 : (panning < Ex5Laws.CENTER ? panning - 1 : panning) - Ex5Laws.CENTER;
    }


    /**
     * Get the flags of the play mode.
     *
     * @return The flags
     */
    public int getPlayMode ()
    {
        return this.get (5) & 0xF0;
    }


    /**
     * Get the coarse tuning. It also moves the key ranges of the layers of the wave.
     *
     * @return The number of semi-tones
     */
    public int getCoarseTuning ()
    {
        return this.get (7) - Ex5Laws.CENTER;
    }


    /**
     * Get the fine tuning.
     *
     * @return The tuning in semi-tones
     */
    public double getFineTuning ()
    {
        return (this.get (6) - Ex5Laws.CENTER) / 128.0;
    }


    /**
     * Get the detuning, which is a constant frequency.
     *
     * @return The detuning, 0 is none
     */
    public int getDetune ()
    {
        return this.get (8) - 128;
    }


    /**
     * Get a parameter at an offset.
     *
     * @param offset The offset, see the format description
     * @return The unsigned value
     */
    public int get (final int offset)
    {
        return this.data[offset] & 0xFF;
    }


    /**
     * Get the change of a position in the sample of a drum element.
     *
     * @param offset The offset, see the format description
     * @return The number of frames
     */
    public int getFrameOffset (final int offset)
    {
        return (short) (this.get (offset) << 8 | this.get (offset + 1));
    }


    /**
     * Get the lower 4 bits of a parameter.
     *
     * @param offset The offset, see the format description
     * @return The value 0..15
     */
    public int getLow (final int offset)
    {
        return this.data[offset] & 0x0F;
    }


    /**
     * Get the higher 4 bits of a parameter.
     *
     * @param offset The offset, see the format description
     * @return The value 0..15
     */
    public int getHigh (final int offset)
    {
        return this.data[offset] >> 4 & 0x0F;
    }


    /**
     * Get the change of the pitch from one key to the next one.
     *
     * @return The change in percent of a semi-tone
     */
    public int getPitchScaling ()
    {
        return this.isDrum () ? 100 : PITCH_SCALINGS[this.get (30) & 7];
    }


    /**
     * Get the key which the element plays if a key is pressed. This is the key which selects the
     * layers of the wave and defines the pitch.
     *
     * @param key The pressed key
     * @return The key, can be a fraction and outside of the MIDI range
     */
    public double getPlayedKey (final int key)
    {
        final int centerKey = this.get (31);
        return centerKey + (key - centerKey) * this.getPitchScaling () / 100.0 + this.getCoarseTuning ();
    }


    /**
     * Get the volume incl. the level scaling.
     *
     * @param key The key
     * @return The volume 0..127
     */
    public double getVolume (final int key)
    {
        final int volume = this.get (1);
        // Drum elements do not have a level scaling
        if (this.isDrum ())
            return volume;
        final double scaling = (this.get (68) - Ex5Laws.CENTER) * (key - Ex5Laws.CENTER_KEY) / 32.0 + Ex5Laws.interpolateBreakPoints (this.getValues (60), this.getValues (64), key) - 128.0;
        return Math.clamp (volume + volume * scaling / 128.0, 0.0, 127.0);
    }


    /**
     * Get the key scaling of the times of the amplitude envelope.
     *
     * @return The key scaling 0..14
     */
    public int getAmplitudeKeyScaling ()
    {
        return this.isDrum () ? Ex5Laws.CENTER_SENSITIVITY : this.getHigh (71);
    }


    /**
     * Test if both filters get the unfiltered signal.
     *
     * @return True if they are parallel, false if they are in series
     */
    public boolean areFiltersParallel ()
    {
        return (this.get (73) & 0x40) != 0;
    }


    /**
     * Get the settings of a filter.
     *
     * @param isFirst True to get filter 1, false for filter 2
     * @return The settings
     */
    public Filter getFilter (final boolean isFirst)
    {
        final int offset = isFirst ? OFFSET_FILTER_1 : OFFSET_FILTER_2;
        final int flags = this.get (offset);
        final int resonance = (flags & 0x40) == 0 ? -1 : this.get (73) & RESONANCE_MASK;
        final boolean isDrum = this.isDrum ();
        final int [] breakPoints = isDrum ? null : this.getValues (offset + 3);
        final int [] offsets = isDrum ? null : this.getValues (offset + 7);
        return new Filter (flags & 0x0F, (flags & 0x10) != 0, (flags & 0x20) != 0, resonance, this.get (offset + 1), this.get (offset + 2), breakPoints, offsets, isDrum ? 0 : this.get (offset + 11) - Ex5Laws.CENTER, this.getLow (offset + 12) - Ex5Laws.CENTER_SENSITIVITY, this.getLow (offset + 13) - Ex5Laws.CENTER_SENSITIVITY, this.get (offset + 14) - Ex5Laws.CENTER);
    }


    /**
     * Get the pitch envelope.
     *
     * @param key The key for which to calculate the times
     * @param velocity The velocity for which to calculate the times
     * @return The envelope
     */
    public Envelope getPitchEnvelope (final double key, final double velocity)
    {
        return this.getEnvelope (32, 39, this.getLow (45), this.getLow (46), this.getHigh (47), this.getLow (47), key, velocity);
    }


    /**
     * Get the filter envelope.
     *
     * @param key The key for which to calculate the times
     * @param velocity The velocity for which to calculate the times
     * @return The envelope
     */
    public Envelope getFilterEnvelope (final double key, final double velocity)
    {
        return this.getEnvelope (74, 80, this.getLow (86), this.getLow (87), this.getHigh (88), this.getLow (88), key, velocity);
    }


    /**
     * Get the pitch or filter envelope.
     *
     * @param levelOffset The offset of the levels
     * @param timeOffset The offset of the times
     * @param keyScaling The key scaling of the times
     * @param holdSensitivity The velocity sensitivity of the hold time
     * @param attackSensitivity The velocity sensitivity of the attack time
     * @param sensitivity The velocity sensitivity of the other times
     * @param key The key for which to calculate the times
     * @param velocity The velocity for which to calculate the times
     * @return The envelope
     */
    private Envelope getEnvelope (final int levelOffset, final int timeOffset, final int keyScaling, final int holdSensitivity, final int attackSensitivity, final int sensitivity, final double key, final double velocity)
    {
        // The times of drum elements do not depend on the key
        final int scaling = this.isDrum () ? Ex5Laws.CENTER_SENSITIVITY : keyScaling;
        final int [] levels = new int [6];
        final double [] times = new double [6];
        for (int i = 0; i < 6; i++)
        {
            levels[i] = this.get (levelOffset + i);
            final int velocitySensitivity = switch (i)
            {
                case 0 -> holdSensitivity;
                case 1 -> attackSensitivity;
                default -> sensitivity;
            };
            times[i] = Ex5Laws.valueToTime (Ex5Laws.scaleTime (this.get (timeOffset + i), scaling, key, velocitySensitivity, velocity));
        }
        return new Envelope (levels, times);
    }


    /**
     * Get the values of 4 break points or their offsets.
     *
     * @param offset The offset of the first one
     * @return The 4 values
     */
    private int [] getValues (final int offset)
    {
        return new int []
        {
            this.get (offset),
            this.get (offset + 1),
            this.get (offset + 2),
            this.get (offset + 3)
        };
    }
}
