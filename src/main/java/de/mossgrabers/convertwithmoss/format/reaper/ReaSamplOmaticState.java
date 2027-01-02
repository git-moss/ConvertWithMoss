// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.reaper;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;


/**
 * The state of a ReaSamplOmatic5000 plug-in, which plays 1 sample. It starts with the
 * null-terminated name of the sample followed by the parameters. Most of the parameters are stored
 * in the range of [0..1].
 *
 * @author Jürgen Moßgraber
 */
public class ReaSamplOmaticState
{
    /** The ID of the plug-in in the project file. */
    public static final String  PLUGIN_ID            = "1920167789";
    /** The ID of the plug-in with the additional VST 3 compatible part. */
    static final String         FULL_ID              = PLUGIN_ID + "<56535472736f6d72656173616d706c6f>";
    /** The VST 2 ID of ReaSamplOmatic5000: 'rsom'. */
    static final int            VST_ID               = 0x72736F6D;

    /** The note changes the pitch from the start to the end note, can be configured freely. */
    static final int            MODE_FREE            = 0;
    /** The note does not change the pitch. */
    static final int            MODE_FIXED           = 1;
    /** The note changes the pitch in semitones. */
    static final int            MODE_NOTE            = 2;

    /** The maximum attack and release in seconds. */
    static final double         MAXIMUM_ATTACK       = 2;
    /** The maximum of the additional release parameter in seconds. */
    static final double         MAXIMUM_LONG_RELEASE = 4;
    static final double         MAXIMUM_DECAY        = 15;
    private static final double MINIMUM_DECAY        = 0.01;
    /** The maximum level as a factor (+6dB). */
    static final double         MAXIMUM_LEVEL        = 2;
    private static final double MAXIMUM_LOOP_START   = 30;
    private static final double MAXIMUM_PITCH        = 80;
    private static final double MAXIMUM_BEND         = 12;
    private static final int    MAXIMUM_VOICES       = 64;
    private static final int    MAXIMUM_NOTE         = 127;

    /** The number of bytes of the parameters. */
    private static final int    PARAMETERS_SIZE      = 268;
    /** The number of bytes without the last 2 parameters, which are missing in old versions. */
    private static final int    MINIMUM_SIZE         = 252;

    /** The path of the sample, either absolute or relative to the project. */
    String                      fileName;
    /** The level as a factor. */
    double                      level                = 1;
    /** The panorama in the range of [-1..1]. */
    double                      panorama             = 0;
    /** The level of the lowest velocity as a factor. */
    double                      minimumVelocityLevel = 1;
    int                         keyLow               = 0;
    int                         keyHigh              = MAXIMUM_NOTE;
    /** The transposition of the lowest and highest note in semitones. */
    double                      pitchLow             = 0;
    double                      pitchHigh            = 0;
    /** 0 = all channels. */
    int                         midiChannel          = 0;
    int                         voices               = MAXIMUM_VOICES;
    /** The times of the envelope in seconds. */
    double                      attack               = 0;
    double                      decay                = 0.25;
    double                      release              = 0;
    /** The sustain level as a factor. */
    double                      sustain              = 1;
    boolean                     obeyNoteOff          = false;
    boolean                     isLooped             = false;
    /** The played part of the sample in the range of [0..1]. */
    double                      sampleStart          = 0;
    double                      sampleEnd            = 1;
    /** The additional transposition of all notes in semitones. */
    double                      pitchAdjust          = 0;
    int                         mode                 = MODE_NOTE;
    /** The range of the pitch bend in semitones. */
    double                      bendRange            = 2;
    int                         velocityLow          = 0;
    int                         velocityHigh         = MAXIMUM_NOTE;
    /** The probability that a note is played in the range of [0..1]. */
    double                      probability          = 1;
    boolean                     isRoundRobin         = false;
    /** Played notes are not forwarded to the next plug-in. */
    boolean                     isFilteringNotes     = false;
    /** The length of the crossfade of the loop in seconds. */
    double                      loopCrossfade        = 0;
    /** The start of the loop in seconds, relative to the start of the played part. */
    double                      loopStart            = 0;


    /**
     * Create the data of the state.
     *
     * @return The data
     */
    byte [] write ()
    {
        final byte [] name = this.fileName.getBytes (StandardCharsets.UTF_8);
        final ByteBuffer buffer = ByteBuffer.allocate (name.length + 1 + PARAMETERS_SIZE);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        buffer.put (name).put ((byte) 0);

        buffer.putDouble (Math.clamp (this.level, 0, MAXIMUM_LEVEL));
        buffer.putDouble (Math.clamp ((this.panorama + 1) / 2, 0, 1));
        buffer.putDouble (Math.clamp (this.minimumVelocityLevel, 0, MAXIMUM_LEVEL));
        buffer.putDouble (this.keyLow / (double) MAXIMUM_NOTE);
        buffer.putDouble (this.keyHigh / (double) MAXIMUM_NOTE);
        buffer.putDouble (normalizePitch (this.pitchLow));
        buffer.putDouble (normalizePitch (this.pitchHigh));
        buffer.putDouble (this.midiChannel / 16.0);
        buffer.putDouble (Math.clamp ((this.voices - 1) / (MAXIMUM_VOICES - 1.0), 0, 1));
        buffer.putDouble (Math.clamp (this.attack / MAXIMUM_ATTACK, 0, 1));
        buffer.putDouble (Math.clamp (this.release / MAXIMUM_ATTACK, 0, 1));
        buffer.putDouble (this.obeyNoteOff ? 1 : 0);
        buffer.putDouble (this.isLooped ? 1 : 0);
        buffer.putDouble (this.sampleStart);
        buffer.putDouble (this.sampleEnd);
        buffer.putDouble (normalizePitch (this.pitchAdjust));
        buffer.putInt (this.mode);
        // The meaning of these 3 values is not known, they are identical in all known states
        buffer.putDouble (0);
        buffer.putDouble (1);
        buffer.putInt (MAXIMUM_VOICES);
        buffer.putDouble (Math.clamp (this.bendRange / MAXIMUM_BEND, 0, 1));
        // Default resampling mode (assumed)
        buffer.putInt (-1);
        buffer.putDouble (this.velocityLow / (double) MAXIMUM_NOTE);
        buffer.putDouble (this.velocityHigh / (double) MAXIMUM_NOTE);
        buffer.putDouble (this.probability);
        buffer.putDouble (this.isRoundRobin ? 1 : 0);
        buffer.putDouble (this.isFilteringNotes ? 1 : 0);
        buffer.putDouble (Math.clamp (this.loopCrossfade, 0, 1));
        buffer.putDouble (Math.clamp (this.loopStart / MAXIMUM_LOOP_START, 0, 1));
        buffer.putDouble (Math.clamp ((this.decay - MINIMUM_DECAY) / (MAXIMUM_DECAY - MINIMUM_DECAY), 0, 1));
        buffer.putDouble (Math.clamp (this.sustain, 0, MAXIMUM_LEVEL));
        buffer.putDouble (Math.clamp (this.release / MAXIMUM_LONG_RELEASE, 0, 1));
        // Only use the additional release parameter if the normal one is too short
        buffer.putDouble (this.release > MAXIMUM_ATTACK ? 1 : 0);
        // No legacy re-use of voices, no portamento
        buffer.putDouble (0);
        buffer.putDouble (0);
        return buffer.array ();
    }


    /**
     * Read a state.
     *
     * @param data The data of the state
     * @return The state
     * @throws IOException The format is not supported
     */
    static ReaSamplOmaticState read (final byte [] data) throws IOException
    {
        int nameLength = 0;
        while (nameLength < data.length && data[nameLength] != 0)
            nameLength++;
        if (data.length - nameLength - 1 < MINIMUM_SIZE)
            throw new IOException ("Unsupported length.");

        final ReaSamplOmaticState state = new ReaSamplOmaticState ();
        state.fileName = new String (data, 0, nameLength, StandardCharsets.UTF_8);
        final ByteBuffer buffer = ByteBuffer.wrap (data, nameLength + 1, data.length - nameLength - 1);
        buffer.order (ByteOrder.LITTLE_ENDIAN);

        state.level = readValue (buffer, MAXIMUM_LEVEL);
        state.panorama = readValue (buffer, 1) * 2 - 1;
        state.minimumVelocityLevel = readValue (buffer, MAXIMUM_LEVEL);
        state.keyLow = readNote (buffer);
        state.keyHigh = readNote (buffer);
        state.pitchLow = readPitch (buffer);
        state.pitchHigh = readPitch (buffer);
        state.midiChannel = (int) Math.round (readValue (buffer, 1) * 16);
        state.voices = 1 + (int) Math.round (readValue (buffer, 1) * (MAXIMUM_VOICES - 1));
        state.attack = readValue (buffer, 1) * MAXIMUM_ATTACK;
        state.release = readValue (buffer, 1) * MAXIMUM_ATTACK;
        state.obeyNoteOff = readValue (buffer, 1) >= 0.5;
        state.isLooped = readValue (buffer, 1) >= 0.5;
        state.sampleStart = readValue (buffer, 1);
        state.sampleEnd = readValue (buffer, 1);
        state.pitchAdjust = readPitch (buffer);
        state.mode = buffer.getInt ();
        if (state.mode < MODE_FREE || state.mode > MODE_NOTE)
            throw new IOException ("Unknown mode.");
        buffer.getDouble ();
        buffer.getDouble ();
        buffer.getInt ();
        state.bendRange = readValue (buffer, 1) * MAXIMUM_BEND;
        buffer.getInt ();
        state.velocityLow = readNote (buffer);
        state.velocityHigh = readNote (buffer);
        state.probability = readValue (buffer, 1);
        state.isRoundRobin = readValue (buffer, 1) >= 0.5;
        state.isFilteringNotes = readValue (buffer, 1) >= 0.5;
        state.loopCrossfade = readValue (buffer, 1);
        state.loopStart = readValue (buffer, 1) * MAXIMUM_LOOP_START;
        state.decay = MINIMUM_DECAY + readValue (buffer, 1) * (MAXIMUM_DECAY - MINIMUM_DECAY);
        state.sustain = readValue (buffer, MAXIMUM_LEVEL);
        final double longRelease = readValue (buffer, 1) * MAXIMUM_LONG_RELEASE;
        if (readValue (buffer, 1) >= 0.5)
            state.release = longRelease;
        return state;
    }


    private static double normalizePitch (final double pitch)
    {
        return Math.clamp ((pitch + MAXIMUM_PITCH) / (2 * MAXIMUM_PITCH), 0, 1);
    }


    private static double readPitch (final ByteBuffer buffer) throws IOException
    {
        return readValue (buffer, 1) * 2 * MAXIMUM_PITCH - MAXIMUM_PITCH;
    }


    private static int readNote (final ByteBuffer buffer) throws IOException
    {
        return (int) Math.round (readValue (buffer, 1) * MAXIMUM_NOTE);
    }


    private static double readValue (final ByteBuffer buffer, final double maximum) throws IOException
    {
        final double value = buffer.getDouble ();
        // Detects states with a different structure
        if (!(value >= -0.0001 && value <= maximum + 0.0001))
            throw new IOException ("Value out of range.");
        return Math.clamp (value, 0, maximum);
    }
}
