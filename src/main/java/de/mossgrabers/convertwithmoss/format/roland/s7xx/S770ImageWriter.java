// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.roland.s7xx;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


/**
 * Writes a Roland S-7xx CD-ROM / hard-disk image. The layout is the one read by {@link S770Hd}. All
 * values which are not covered by the model were taken from the S-760 CD-ROM images which are known
 * to work on the hardware: the ID area of an S-760 formatted disk, the FAT with the 114 segments
 * which an S-760 reserves for its system at the start of the audio area, the directory entries
 * which are linked in the order of their slots and the constant tails of the HD-only parameter
 * blocks. No operating system is written since the S-760 and SP-700 boot from their ROM.
 *
 * @author Jürgen Moßgraber
 */
public class S770ImageWriter
{
    /** The maximum number of performances. */
    public static final int         MAX_PERFORMANCES      = S770Hd.NUM_PERFORMANCE_ENTRIES;
    /** The maximum number of patches. */
    public static final int         MAX_PATCHES           = S770Hd.NUM_PATCH_ENTRIES;
    /** The maximum number of partials. */
    public static final int         MAX_PARTIALS          = S770Hd.NUM_PARTIAL_ENTRIES;
    /** The maximum number of samples. */
    public static final int         MAX_SAMPLES           = S770Hd.NUM_SAMPLE_ENTRIES;
    /** The number of parts of a performance. */
    public static final int         NUM_PARTS             = 32;
    /** The number of keys of a patch, starting with A0. */
    public static final int         NUM_KEYS              = 88;
    /** The number of sample slots of a partial. */
    public static final int         NUM_SAMPLE_SLOTS      = 4;
    /** The length of all names. */
    public static final int         NAME_LENGTH           = 16;
    /** The number of 16-bit sample frames in one segment of the audio area. */
    public static final int         FRAMES_PER_SEGMENT    = 0x1200;

    private static final int        SEGMENT_SIZE          = 0x2400;

    private static final int        OFFSET_FAT            = 0x080800;
    private static final int        OFFSET_DIRECTORY      = 0x0A0800;
    private static final int        OFFSET_PARAMETERS     = 0x10D800;
    private static final int        OFFSET_AUDIO          = 0x2B5800;

    private static final int        DIRECTORY_ENTRY_SIZE  = 32;
    private static final int        VOLUME_SIZE           = 0x100;
    private static final int        PERFORMANCE_SIZE      = 0x200;
    private static final int        PATCH_SIZE            = 0x200;
    private static final int        PARTIAL_SIZE          = 0x80;
    private static final int        SAMPLE_SIZE           = 0x30;

    private static final int        NUM_FAT_ENTRIES       = 0x10000;
    private static final int        FAT_ID                = 0xFFFA;
    private static final int        FAT_END_OF_CHAIN      = 0xFFF8;
    /** The S-760 reserves the first 114 segments of the audio area for its system. */
    private static final int        FIRST_AUDIO_FAT_INDEX = 116;
    /** FAT index 2-58 are marked with 0xFFFE, 59-115 with 0xFFFD. */
    private static final int        FIRST_FFFD_FAT_INDEX  = 59;
    /** The highest FAT index which is covered by the disk capacity. */
    private static final int        LAST_AUDIO_FAT_INDEX  = 65525;
    /** The disk capacity in 512 byte sectors up to the end of the last usable segment. */
    private static final long       DISK_CAPACITY         = 0x1214D4L;

    private static final int        LINK_FLAG             = 0x8000;
    private static final int        NO_LINK               = 0xFFFF;

    private static final byte       PAD                   = (byte) 0xFF;

    private static final String     ID_STRING             = "S770 MR25A";
    private static final String     SYSTEM_STRING         = " S-760 System Disk    Ver. 2.24";
    private static final String     COPYRIGHT_STRING      = "       Copyright   Roland      ";

    /** An unused sample slot of a partial. */
    private static final byte []    EMPTY_SAMPLE_SLOT     =
    {
        (byte) 0xFF,
        (byte) 0xFF,
        8,
        127,
        0,
        0,
        0,
        1,
        0,
        127,
        0
    };

    /** The constant bytes of the performance controller switches (offset 0xE0 - 0xEF). */
    private static final byte []    PERFORMANCE_SWITCHES  =
    {
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        0,
        0,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xFF,
        0,
        0
    };

    private final List<Sample>      samples               = new ArrayList<> ();
    private final List<Partial>     partials              = new ArrayList<> ();
    private final List<Patch>       patches               = new ArrayList<> ();
    private final List<Performance> performances          = new ArrayList<> ();
    private int                     numSegments           = 0;
    private String                  diskName              = "ID0:Formatted";
    private boolean                 isFull                = false;


    /**
     * The number of entries of the image at a certain point in time. Used to remove the entries
     * which were added after that point.
     *
     * @param numSamples The number of samples
     * @param numPartials The number of partials
     * @param numPatches The number of patches
     * @param numSegments The number of used audio segments
     */
    public record Mark (int numSamples, int numPartials, int numPatches, int numSegments)
    {
        // Intentionally empty
    }


    /**
     * A sample (mono, 16-bit little-endian).
     */
    public static class Sample
    {
        /** The name. */
        public String  name;
        /** The 16-bit little-endian mono PCM data. */
        public byte [] data;
        /** The index of the sampling frequency: 0 = 48kHz, 1 = 44.1kHz, 2 = 24kHz, 3 = 22.05kHz. */
        public int     frequencyIndex;
        /** The start frame. */
        public int     start;
        /** The start frame of the sustain loop. */
        public int     loopStart;
        /** The end frame of the sustain loop. */
        public int     loopEnd;
        /** The end frame of the sample, which is also the end of the release loop. */
        public int     end;
        /**
         * The loop mode: 0 = Forward, 1 = Forward + Release, 2 = One-shot, 3 = Forward + One-shot,
         * 4 = Alternate, 5 = Reverse One-shot, 6 = Reverse.
         */
        public int     loopMode;
        /** The original key. */
        public int     originalKey;

        int            fatIndex;
        int            numSegments;
    }


    /**
     * One of the 4 sample slots of a partial.
     */
    public static class SampleSlot
    {
        /** The index of the sample. */
        public int sampleIndex;
        /** The pitch key follow, 0..8 = 0..100%. */
        public int pitchKeyFollow = 8;
        /** The sample level, 0..127. */
        public int level          = 127;
        /** The panning, -32..32. */
        public int pan;
        /** The coarse tune in semitones. */
        public int coarseTune;
        /** The fine tune in cent. */
        public int fineTune;
        /** The lowest velocity. */
        public int velocityLow    = 1;
        /** The velocity fade width at the lower end. */
        public int velocityFadeLow;
        /** The highest velocity. */
        public int velocityHigh   = 127;
        /** The velocity fade width at the upper end. */
        public int velocityFadeHigh;
    }


    /**
     * The envelope of the TVF or TVA. The start level is reached after time 1, level 2 after time
     * 2, the sustain level 3 after time 3 and the release (time 4) goes to 0.
     */
    public static class Envelope
    {
        /** The 4 levels: start, level 1, level 2, sustain. */
        public final int [] levels =
        {
            0,
            127,
            127,
            127
        };
        /** The 4 times: attack, time 2, time 3 (decay), release. */
        public final int [] times  = new int [4];
        /** The velocity sensitivity of the times, -63..63. */
        public int          timeVelocitySensitivity;
        /** The key follow of the times, -63..63. */
        public int          timeKeyFollow;
    }


    /**
     * A partial.
     */
    public static class Partial
    {
        /** The name. */
        public String                 name;
        /** The 1 to 4 used sample slots. */
        public final List<SampleSlot> slots                  = new ArrayList<> ();

        /** The filter mode: 0 = LPF, 1 = BPF, 2 = HPF, 255 = Off. */
        public int                    filterMode             = 255;
        /** The cutoff, 0..127. */
        public int                    cutoff                 = 127;
        /** The resonance, 0..127. */
        public int                    resonance;
        /** The velocity sensitivity of the cutoff, -63..63. */
        public int                    cutoffVelocitySensitivity;
        /** The envelope of the TVF (also used for the pitch). */
        public final Envelope         filterEnvelope         = new Envelope ();
        /** The depth of the envelope on the cutoff, -63..63. */
        public int                    filterEnvelopeDepth;
        /** The depth of the envelope on the pitch, -63..63. */
        public int                    pitchEnvelopeDepth;
        /** The key follow of the cutoff, -63..63. */
        public int                    cutoffKeyFollow;

        /** The velocity curve type of the TVA, 0 = Off. */
        public int                    amplitudeVelocityCurve = 1;
        /** The envelope of the TVA. */
        public final Envelope         amplitudeEnvelope      = new Envelope ();
        /** The key follow of the level, -63..63. */
        public int                    levelKeyFollow;

        /** The LFO wave form. */
        public int                    lfoWaveForm;
        /** The LFO rate, 0..127. */
        public int                    lfoRate                = 88;
        /** The LFO key sync. */
        public boolean                lfoKeySync             = true;
        /** The LFO delay, 0..127. */
        public int                    lfoDelay;
        /** The LFO pitch depth, -63..63. */
        public int                    lfoPitchDepth;
        /** The LFO cutoff depth, -63..63. */
        public int                    lfoFilterDepth;
        /** The LFO level depth, -63..63. */
        public int                    lfoAmplitudeDepth;

        Set<Integer>                  sampleIndices;
    }


    /**
     * A patch.
     */
    public static class Patch
    {
        /** The name. */
        public String       name;
        /** The partial (index) for each of the 88 keys, -1 for no partial. */
        public final int [] keyPartials = new int [NUM_KEYS];
        /** True if the patch is monophonic. */
        public boolean      isMonophonic;
        /** The pitch bend range up in semitones. */
        public int          bendUp      = 2;
        /** The pitch bend range down in semitones. */
        public int          bendDown    = 2;
        /** The modulation wheel depth of the LFO on the pitch, -63..63. */
        public int          modWheelPitchDepth;
        /** The modulation wheel depth of the LFO on the cutoff, -63..63. */
        public int          modWheelFilterDepth;
        /** The modulation wheel depth of the LFO on the level, -63..63. */
        public int          modWheelAmplitudeDepth;


        /**
         * Constructor.
         */
        public Patch ()
        {
            Arrays.fill (this.keyPartials, -1);
        }
    }


    /**
     * A performance.
     */
    public static class Performance
    {
        /** The name. */
        public String       name;
        /** The patch (index) of each part, -1 for none. */
        public final int [] patches      = new int [NUM_PARTS];
        /** The MIDI channel of each part, -1 for off. */
        public final int [] midiChannels = new int [NUM_PARTS];
        /** The level of each part, 0..127. */
        public final int [] levels       = new int [NUM_PARTS];
        /** The panning of each part, -32..32. */
        public final int [] pannings     = new int [NUM_PARTS];
        /** The lowest key of each part. */
        public final int [] keysLow      = new int [NUM_PARTS];
        /** The highest key of each part. */
        public final int [] keysHigh     = new int [NUM_PARTS];


        /**
         * Constructor. The parts 1-16 are set to the MIDI channels 1-16 without a patch, the other
         * parts are off.
         */
        public Performance ()
        {
            Arrays.fill (this.patches, -1);
            Arrays.fill (this.levels, 127);
            Arrays.fill (this.keysLow, 21);
            Arrays.fill (this.keysHigh, 108);
            for (int i = 0; i < NUM_PARTS; i++)
                this.midiChannels[i] = i < 16 ? i : -1;
        }
    }


    /**
     * Set the name of the disk, which the sampler shows when loading from it. Like all names it
     * should consist of a group, a colon and the name, e.g. 'ID0:My Library'.
     *
     * @param diskName The name, cut off after 16 characters
     */
    public void setDiskName (final String diskName)
    {
        this.diskName = diskName;
    }


    /**
     * Check if a sample, partial or patch could not be added since there was no space left for it.
     *
     * @return True if the image is full
     */
    public boolean isFull ()
    {
        return this.isFull;
    }


    /**
     * Get the current number of entries.
     *
     * @return The mark to use with {@link #rollback(Mark)}
     */
    public Mark mark ()
    {
        return new Mark (this.samples.size (), this.partials.size (), this.patches.size (), this.numSegments);
    }


    /**
     * Remove all samples, partials and patches which were added after the given mark. Also resets
     * the full state.
     *
     * @param mark The mark
     * @return The names of the removed samples
     */
    public List<String> rollback (final Mark mark)
    {
        final List<String> removedNames = new ArrayList<> ();
        while (this.samples.size () > mark.numSamples ())
            removedNames.add (this.samples.removeLast ().name);
        while (this.partials.size () > mark.numPartials ())
            this.partials.removeLast ();
        while (this.patches.size () > mark.numPatches ())
            this.patches.removeLast ();
        this.numSegments = mark.numSegments ();
        this.isFull = false;
        return removedNames;
    }


    /**
     * Get the number of samples.
     *
     * @return The number of samples
     */
    public int getNumSamples ()
    {
        return this.samples.size ();
    }


    /**
     * Get the number of partials.
     *
     * @return The number of partials
     */
    public int getNumPartials ()
    {
        return this.partials.size ();
    }


    /**
     * Get the number of patches.
     *
     * @return The number of patches
     */
    public int getNumPatches ()
    {
        return this.patches.size ();
    }


    /**
     * Get the number of performances.
     *
     * @return The number of performances
     */
    public int getNumPerformances ()
    {
        return this.performances.size ();
    }


    /**
     * Get the number of segments which are still free in the audio area.
     *
     * @return The number of free segments
     */
    public int getNumFreeSegments ()
    {
        return LAST_AUDIO_FAT_INDEX - FIRST_AUDIO_FAT_INDEX + 1 - this.numSegments;
    }


    /**
     * Get the number of segments which are required to store the given number of frames.
     *
     * @param numFrames The number of 16-bit frames
     * @return The number of segments
     */
    public static int getNumSegments (final int numFrames)
    {
        return Math.ceilDiv (numFrames, FRAMES_PER_SEGMENT);
    }


    /**
     * Add a sample. The audio data is padded to a multiple of the segment size.
     *
     * @param sample The sample to add
     * @return The index of the sample or -1 if there is no space left for the sample
     */
    public int addSample (final Sample sample)
    {
        final int sampleSegments = Math.max (1, getNumSegments (sample.data.length / 2));
        if (this.samples.size () >= MAX_SAMPLES || sampleSegments > this.getNumFreeSegments ())
        {
            this.isFull = true;
            return -1;
        }
        sample.fatIndex = FIRST_AUDIO_FAT_INDEX + this.numSegments;
        sample.numSegments = sampleSegments;
        this.numSegments += sampleSegments;
        this.samples.add (sample);
        return this.samples.size () - 1;
    }


    /**
     * Add a partial.
     *
     * @param partial The partial to add, all sample slots must reference added samples
     * @return The index of the partial or -1 if all partial slots are used
     */
    public int addPartial (final Partial partial)
    {
        if (this.partials.size () >= MAX_PARTIALS)
        {
            this.isFull = true;
            return -1;
        }
        partial.sampleIndices = new HashSet<> ();
        for (final SampleSlot slot: partial.slots)
            partial.sampleIndices.add (Integer.valueOf (slot.sampleIndex));
        this.partials.add (partial);
        return this.partials.size () - 1;
    }


    /**
     * Add a patch.
     *
     * @param patch The patch to add, all keys must reference added partials
     * @return The index of the patch or -1 if all patch slots are used
     */
    public int addPatch (final Patch patch)
    {
        if (this.patches.size () >= MAX_PATCHES)
        {
            this.isFull = true;
            return -1;
        }
        this.patches.add (patch);
        return this.patches.size () - 1;
    }


    /**
     * Add a performance.
     *
     * @param performance The performance to add, all parts must reference added patches
     * @return The index of the performance or -1 if all performance slots are used
     */
    public int addPerformance (final Performance performance)
    {
        if (this.performances.size () >= MAX_PERFORMANCES)
            return -1;
        this.performances.add (performance);
        return this.performances.size () - 1;
    }


    /**
     * Write the image. The image ends with the last used segment of the audio area.
     *
     * @param file The file to write to
     * @throws IOException Could not write the file
     */
    public void write (final File file) throws IOException
    {
        try (final OutputStream out = new BufferedOutputStream (Files.newOutputStream (file.toPath ())))
        {
            out.write (this.createIdArea ());
            // Reserved area and program text
            final byte [] reserved = new byte [OFFSET_FAT - 0x200];
            Arrays.fill (reserved, 0, 0x200, PAD);
            out.write (reserved);
            out.write (this.createFat ());
            out.write (this.createDirectoryArea ());
            out.write (this.createParameterArea ());

            // The system segments of the S-760 are left empty
            out.write (new byte [(FIRST_AUDIO_FAT_INDEX - 2) * SEGMENT_SIZE]);
            for (final Sample sample: this.samples)
            {
                out.write (sample.data);
                out.write (new byte [sample.numSegments * SEGMENT_SIZE - sample.data.length]);
            }
        }
    }


    /**
     * Create the ID area (512 bytes).
     *
     * @return The ID area
     */
    private byte [] createIdArea ()
    {
        final ByteBuffer buffer = createBuffer (0x200);
        Arrays.fill (buffer.array (), 0x60, 0x200, PAD);
        buffer.putInt (0, 0);
        putText (buffer, 0x04, ID_STRING, ID_STRING.length (), (byte) 0);
        putText (buffer, 0x10, "", 15, (byte) ' ');
        putText (buffer, 0x20, SYSTEM_STRING, 31, (byte) ' ');
        putText (buffer, 0x40, COPYRIGHT_STRING, 31, (byte) ' ');
        putText (buffer, 0x100, this.diskName, NAME_LENGTH, (byte) ' ');
        buffer.putInt (0x110, (int) DISK_CAPACITY);
        // No volume is written, all performances are listed directly
        buffer.putShort (0x114, (short) 0);
        buffer.putShort (0x116, (short) this.performances.size ());
        buffer.putShort (0x118, (short) this.patches.size ());
        buffer.putShort (0x11A, (short) this.partials.size ());
        buffer.putShort (0x11C, (short) this.samples.size ());
        return buffer.array ();
    }


    /**
     * Create the FAT area (65536 16-bit entries).
     *
     * @return The FAT area
     */
    private byte [] createFat ()
    {
        final int [] fat = new int [NUM_FAT_ENTRIES];
        fat[0] = FAT_ID;
        for (int i = 2; i < FIRST_AUDIO_FAT_INDEX; i++)
            fat[i] = i < FIRST_FFFD_FAT_INDEX ? 0xFFFE : 0xFFFD;
        for (final Sample sample: this.samples)
        {
            for (int i = 0; i < sample.numSegments - 1; i++)
                fat[sample.fatIndex + i] = sample.fatIndex + i + 1;
            fat[sample.fatIndex + sample.numSegments - 1] = FAT_END_OF_CHAIN;
        }
        // The segments behind the disk capacity are marked as not available
        for (int i = LAST_AUDIO_FAT_INDEX + 1; i < NUM_FAT_ENTRIES; i++)
            fat[i] = 0xFFFF;
        fat[NUM_FAT_ENTRIES - 2] = 0xFFFE;
        fat[1] = this.getNumFreeSegments ();

        final ByteBuffer buffer = createBuffer (NUM_FAT_ENTRIES * 2);
        for (final int value: fat)
            buffer.putShort ((short) value);
        return buffer.array ();
    }


    /**
     * Create the directory area. The entries are double-linked in the order of their slots. The
     * size of an entry is the number of audio segments of all samples it references.
     *
     * @return The directory area
     */
    private byte [] createDirectoryArea ()
    {
        final ByteBuffer buffer = createBuffer (OFFSET_PARAMETERS - OFFSET_DIRECTORY);

        // Volumes are not used
        buffer.position (S770Hd.NUM_VOLUME_ENTRIES * DIRECTORY_ENTRY_SIZE);

        final int performanceStart = buffer.position ();
        for (int i = 0; i < this.performances.size (); i++)
        {
            final Set<Integer> sampleIndices = new HashSet<> ();
            for (final int patchIndex: this.performances.get (i).patches)
                if (patchIndex >= 0)
                    sampleIndices.addAll (this.getPatchSamples (this.patches.get (patchIndex)));
            S770ImageWriter.putDirectoryEntry (buffer, this.performances.get (i).name, S770FileType.PERFORMANCE, i, this.performances.size (), 0, this.countSegments (sampleIndices));
        }

        buffer.position (performanceStart + S770Hd.NUM_PERFORMANCE_ENTRIES * DIRECTORY_ENTRY_SIZE);
        final int patchStart = buffer.position ();
        for (int i = 0; i < this.patches.size (); i++)
            S770ImageWriter.putDirectoryEntry (buffer, this.patches.get (i).name, S770FileType.PATCH, i, this.patches.size (), 0, this.countSegments (this.getPatchSamples (this.patches.get (i))));

        buffer.position (patchStart + S770Hd.NUM_PATCH_ENTRIES * DIRECTORY_ENTRY_SIZE);
        final int partialStart = buffer.position ();
        for (int i = 0; i < this.partials.size (); i++)
            S770ImageWriter.putDirectoryEntry (buffer, this.partials.get (i).name, S770FileType.PARTIAL, i, this.partials.size (), 0, this.countSegments (this.partials.get (i).sampleIndices));

        buffer.position (partialStart + S770Hd.NUM_PARTIAL_ENTRIES * DIRECTORY_ENTRY_SIZE);
        for (int i = 0; i < this.samples.size (); i++)
        {
            final Sample sample = this.samples.get (i);
            S770ImageWriter.putDirectoryEntry (buffer, sample.name, S770FileType.SAMPLE, i, this.samples.size (), sample.fatIndex, sample.numSegments);
        }

        return buffer.array ();
    }


    /**
     * Write one directory entry at the current position of the buffer.
     *
     * @param buffer The buffer to write to
     * @param name The name of the entry
     * @param fileType The type of the entry
     * @param index The index of the entry
     * @param numEntries The number of used entries of this type
     * @param fatIndex The index of the first segment of a sample, 0 for all other types
     * @param numSegments The number of segments of all referenced samples
     */
    private static void putDirectoryEntry (final ByteBuffer buffer, final String name, final S770FileType fileType, final int index, final int numEntries, final int fatIndex, final int numSegments)
    {
        final int position = buffer.position ();
        putText (buffer, position, name, NAME_LENGTH, (byte) ' ');
        buffer.position (position + NAME_LENGTH);
        buffer.put ((byte) fileType.getValue ());
        // File attributes
        buffer.put ((byte) 0);
        buffer.putShort ((short) (index + 1 < numEntries ? LINK_FLAG | index + 1 : NO_LINK));
        buffer.putShort ((short) (index > 0 ? LINK_FLAG | index - 1 : NO_LINK));
        buffer.putShort ((short) index);
        // Reserved
        buffer.putInt (0);
        buffer.putShort ((short) fatIndex);
        buffer.putShort ((short) numSegments);
    }


    /**
     * Create the parameter area. Unused entries are filled with 0xFF.
     *
     * @return The parameter area
     */
    private byte [] createParameterArea ()
    {
        final ByteBuffer buffer = createBuffer (OFFSET_AUDIO - OFFSET_PARAMETERS);
        Arrays.fill (buffer.array (), PAD);

        int offset = S770Hd.NUM_VOLUME_ENTRIES * VOLUME_SIZE;
        for (int i = 0; i < this.performances.size (); i++)
            putPerformance (buffer, offset + i * PERFORMANCE_SIZE, this.performances.get (i));

        offset += S770Hd.NUM_PERFORMANCE_ENTRIES * PERFORMANCE_SIZE;
        for (int i = 0; i < this.patches.size (); i++)
            putPatch (buffer, offset + i * PATCH_SIZE, this.patches.get (i));

        offset += S770Hd.NUM_PATCH_ENTRIES * PATCH_SIZE;
        for (int i = 0; i < this.partials.size (); i++)
            putPartial (buffer, offset + i * PARTIAL_SIZE, this.partials.get (i));

        offset += S770Hd.NUM_PARTIAL_ENTRIES * PARTIAL_SIZE;
        for (int i = 0; i < this.samples.size (); i++)
            putSample (buffer, offset + i * SAMPLE_SIZE, this.samples.get (i));

        return buffer.array ();
    }


    /**
     * Write a performance parameter block (512 bytes).
     *
     * @param buffer The buffer to write to
     * @param offset The offset of the block
     * @param performance The performance
     */
    private static void putPerformance (final ByteBuffer buffer, final int offset, final Performance performance)
    {
        Arrays.fill (buffer.array (), offset, offset + PERFORMANCE_SIZE, (byte) 0);
        putText (buffer, offset, performance.name, NAME_LENGTH, (byte) ' ');
        for (int i = 0; i < NUM_PARTS; i++)
        {
            final int patchIndex = performance.patches[i];
            // The 8-bit field holds the low byte of the index, the 16-bit field the full one
            buffer.put (offset + 0x10 + i, (byte) patchIndex);
            buffer.putShort (offset + 0x100 + i * 2, (short) patchIndex);

            final int midiChannel = performance.midiChannels[i];
            final int channelPosition = offset + 0x30 + i / 2;
            final int channelValue = (midiChannel < 0 ? 0 : midiChannel & 0x0F) << (i % 2 == 0 ? 0 : 4);
            buffer.put (channelPosition, (byte) (buffer.get (channelPosition) | channelValue));
            buffer.put (offset + 0x40 + i, (byte) ((midiChannel < 0 ? 0 : 0x80) | Math.clamp (performance.levels[i], 0, 127)));

            buffer.put (offset + 0x60 + i, (byte) Math.clamp (performance.keysLow[i], 21, 108));
            buffer.put (offset + 0x80 + i, (byte) Math.clamp (performance.keysHigh[i], 21, 108));
            buffer.put (offset + 0x1C0 + i, (byte) Math.clamp (performance.pannings[i], -32, 32));
        }
        System.arraycopy (PERFORMANCE_SWITCHES, 0, buffer.array (), offset + 0xE0, PERFORMANCE_SWITCHES.length);

        // Constant, meaning unknown
        Arrays.fill (buffer.array (), offset + 0x140, offset + 0x17F, PAD);
        Arrays.fill (buffer.array (), offset + 0x1E0, offset + 0x1E4, PAD);
    }


    /**
     * Write a patch parameter block (512 bytes).
     *
     * @param buffer The buffer to write to
     * @param offset The offset of the block
     * @param patch The patch
     */
    private static void putPatch (final ByteBuffer buffer, final int offset, final Patch patch)
    {
        Arrays.fill (buffer.array (), offset, offset + 0x1B0, (byte) 0);
        putText (buffer, offset, patch.name, NAME_LENGTH, (byte) ' ');

        // Stereo mix level, total pan, patch level, 8-out assignment, ..., SMT control selection
        buffer.put (offset + 0x11, (byte) 127);
        buffer.put (offset + 0x13, (byte) 127);
        buffer.put (offset + 0x14, PAD);
        buffer.put (offset + 0x1B, PAD);

        for (int i = 0; i < NUM_KEYS; i++)
        {
            final int partialIndex = patch.keyPartials[i];
            buffer.put (offset + 0x20 + i, (byte) partialIndex);
            buffer.put (offset + 0x80 + i, (byte) (patch.isMonophonic ? 1 : 0));
            buffer.putShort (offset + 0x100 + i * 2, (short) partialIndex);
        }

        // Bender
        buffer.put (offset + 0xE0, (byte) Math.clamp (patch.bendUp, 0, 12));
        buffer.put (offset + 0xE1, (byte) Math.clamp (patch.bendDown, 0, 48));
        // LFO modulation by the modulation wheel
        buffer.put (offset + 0xEC, (byte) Math.clamp (patch.modWheelPitchDepth, -63, 63));
        buffer.put (offset + 0xED, (byte) Math.clamp (patch.modWheelAmplitudeDepth, -63, 63));
        buffer.put (offset + 0xEE, (byte) Math.clamp (patch.modWheelFilterDepth, -63, 63));
        // Controller selection
        buffer.put (offset + 0xF0, (byte) 2);
    }


    /**
     * Write a partial parameter block (128 bytes).
     *
     * @param buffer The buffer to write to
     * @param offset The offset of the block
     * @param partial The partial
     */
    private static void putPartial (final ByteBuffer buffer, final int offset, final Partial partial)
    {
        Arrays.fill (buffer.array (), offset, offset + PARTIAL_SIZE, (byte) 0);
        putText (buffer, offset, partial.name, NAME_LENGTH, (byte) ' ');

        for (int i = 0; i < NUM_SAMPLE_SLOTS; i++)
        {
            final int slotOffset = offset + 0x10 + i * 0x10;
            if (i < partial.slots.size ())
                putSampleSlot (buffer, slotOffset, partial.slots.get (i));
            else
                System.arraycopy (EMPTY_SAMPLE_SLOT, 0, buffer.array (), slotOffset, EMPTY_SAMPLE_SLOT.length);
        }

        // Stereo mix level, partial level, 6-out assignment
        buffer.put (offset + 0x1D, (byte) 127);
        buffer.put (offset + 0x1E, (byte) 127);
        buffer.put (offset + 0x1F, PAD);
        // Breath control
        buffer.put (offset + 0x2F, (byte) 1);

        // TVF
        buffer.put (offset + 0x4B, (byte) partial.filterMode);
        buffer.put (offset + 0x4C, (byte) Math.clamp (partial.cutoff, 0, 127));
        buffer.put (offset + 0x4D, (byte) Math.clamp (partial.resonance, 0, 127));
        // Velocity curve type and the velocity curve sensitivity which changes the cutoff
        buffer.put (offset + 0x4E, (byte) 1);
        buffer.put (offset + 0x4F, (byte) Math.clamp (partial.cutoffVelocitySensitivity, -63, 63));
        putEnvelope (buffer, offset + 0x50, offset + 0x52, partial.filterEnvelope);
        // The velocity sensitivity of the envelope depth is not used
        buffer.put (offset + 0x51, (byte) 0);
        buffer.put (offset + 0x5A, (byte) Math.clamp (partial.filterEnvelopeDepth, -63, 63));
        buffer.put (offset + 0x5B, (byte) Math.clamp (partial.pitchEnvelopeDepth, -63, 63));
        // Key follow point C4
        buffer.put (offset + 0x5C, (byte) 60);
        buffer.put (offset + 0x5D, (byte) Math.clamp (partial.filterEnvelope.timeKeyFollow, -63, 63));
        buffer.put (offset + 0x5F, (byte) Math.clamp (partial.cutoffKeyFollow, -63, 63));

        // TVA
        buffer.put (offset + 0x60, (byte) partial.amplitudeVelocityCurve);
        buffer.put (offset + 0x61, (byte) 0);
        putEnvelope (buffer, offset + 0x62, offset + 0x63, partial.amplitudeEnvelope);
        buffer.put (offset + 0x6C, (byte) 60);
        buffer.put (offset + 0x6D, (byte) Math.clamp (partial.amplitudeEnvelope.timeKeyFollow, -63, 63));
        buffer.put (offset + 0x6F, (byte) Math.clamp (partial.levelKeyFollow, -63, 63));

        // LFO
        buffer.put (offset + 0x70, (byte) partial.lfoWaveForm);
        buffer.put (offset + 0x71, (byte) Math.clamp (partial.lfoRate, 0, 127));
        buffer.put (offset + 0x72, (byte) (partial.lfoKeySync ? 1 : 0));
        buffer.put (offset + 0x73, (byte) Math.clamp (partial.lfoDelay, 0, 127));
        buffer.put (offset + 0x76, (byte) Math.clamp (partial.lfoPitchDepth, -63, 63));
        buffer.put (offset + 0x77, (byte) Math.clamp (partial.lfoFilterDepth, -63, 63));
        buffer.put (offset + 0x78, (byte) Math.clamp (partial.lfoAmplitudeDepth, -63, 63));
    }


    /**
     * Write a sample slot of a partial (11 bytes).
     *
     * @param buffer The buffer to write to
     * @param offset The offset of the slot
     * @param slot The slot
     */
    private static void putSampleSlot (final ByteBuffer buffer, final int offset, final SampleSlot slot)
    {
        buffer.putShort (offset, (short) slot.sampleIndex);
        buffer.put (offset + 2, (byte) Math.clamp (slot.pitchKeyFollow, 0, 8));
        buffer.put (offset + 3, (byte) Math.clamp (slot.level, 0, 127));
        buffer.put (offset + 4, (byte) Math.clamp (slot.pan, -32, 32));
        buffer.put (offset + 5, (byte) Math.clamp (slot.coarseTune, -48, 48));
        buffer.put (offset + 6, (byte) Math.clamp (slot.fineTune, -50, 50));
        buffer.put (offset + 7, (byte) Math.clamp (slot.velocityLow, 1, 127));
        buffer.put (offset + 8, (byte) Math.clamp (slot.velocityFadeLow, 0, 127));
        buffer.put (offset + 9, (byte) Math.clamp (slot.velocityHigh, 1, 127));
        buffer.put (offset + 10, (byte) Math.clamp (slot.velocityFadeHigh, 0, 127));
    }


    /**
     * Write the time velocity sensitivity, the 4 levels and the 4 times of an envelope.
     *
     * @param buffer The buffer to write to
     * @param sensitivityOffset The offset of the time velocity sensitivity
     * @param levelOffset The offset of the levels, the times follow directly
     * @param envelope The envelope
     */
    private static void putEnvelope (final ByteBuffer buffer, final int sensitivityOffset, final int levelOffset, final Envelope envelope)
    {
        buffer.put (sensitivityOffset, (byte) Math.clamp (envelope.timeVelocitySensitivity, -63, 63));
        for (int i = 0; i < 4; i++)
        {
            buffer.put (levelOffset + i, (byte) Math.clamp (envelope.levels[i], 0, 127));
            buffer.put (levelOffset + 4 + i, (byte) Math.clamp (envelope.times[i], 0, 127));
        }
    }


    /**
     * Write a sample parameter block (48 bytes).
     *
     * @param buffer The buffer to write to
     * @param offset The offset of the block
     * @param sample The sample
     */
    private static void putSample (final ByteBuffer buffer, final int offset, final Sample sample)
    {
        Arrays.fill (buffer.array (), offset, offset + SAMPLE_SIZE, (byte) 0);
        putText (buffer, offset, sample.name, NAME_LENGTH, (byte) ' ');
        // The addresses carry a fraction in the lowest byte, which is not used
        buffer.putInt (offset + 0x10, sample.start << 8);
        buffer.putInt (offset + 0x14, sample.loopStart << 8);
        buffer.putInt (offset + 0x18, sample.loopEnd << 8);
        // The release loop covers the last frames of the sample
        buffer.putInt (offset + 0x1C, Math.max (sample.loopEnd, sample.end - 4) << 8);
        buffer.putInt (offset + 0x20, sample.end << 8);
        buffer.put (offset + 0x24, (byte) sample.loopMode);
        buffer.putShort (offset + 0x28, (short) 0);
        buffer.putShort (offset + 0x2A, (short) sample.numSegments);
        buffer.put (offset + 0x2C, (byte) sample.frequencyIndex);
        buffer.put (offset + 0x2D, (byte) Math.clamp (sample.originalKey, 0, 127));
    }


    /**
     * Get the indices of all samples which are used by the partials of a patch.
     *
     * @param patch The patch
     * @return The sample indices
     */
    private Set<Integer> getPatchSamples (final Patch patch)
    {
        final Set<Integer> sampleIndices = new HashSet<> ();
        for (final int partialIndex: patch.keyPartials)
            if (partialIndex >= 0)
                sampleIndices.addAll (this.partials.get (partialIndex).sampleIndices);
        return sampleIndices;
    }


    /**
     * Sum up the number of audio segments of the given samples.
     *
     * @param sampleIndices The indices of the samples
     * @return The number of segments
     */
    private int countSegments (final Set<Integer> sampleIndices)
    {
        int count = 0;
        for (final Integer sampleIndex: sampleIndices)
            count += this.samples.get (sampleIndex.intValue ()).numSegments;
        return count;
    }


    /**
     * Create a little-endian buffer.
     *
     * @param size The size of the buffer
     * @return The buffer
     */
    private static ByteBuffer createBuffer (final int size)
    {
        return ByteBuffer.allocate (size).order (ByteOrder.LITTLE_ENDIAN);
    }


    /**
     * Write an ASCII text with a fixed length. Non-ASCII characters are replaced by '?'.
     *
     * @param buffer The buffer to write to
     * @param offset The offset of the text
     * @param text The text, cut off if it is longer than the length
     * @param length The length of the field
     * @param padding The value to fill the rest of the field with
     */
    private static void putText (final ByteBuffer buffer, final int offset, final String text, final int length, final byte padding)
    {
        final byte [] textBytes = text.getBytes (StandardCharsets.US_ASCII);
        for (int i = 0; i < length; i++)
        {
            byte value = i < textBytes.length ? textBytes[i] : padding;
            // Prevent the free/deleted markers of the directory and control characters
            if (i < textBytes.length && (value < 0x20 || value > 0x7E))
                value = '?';
            buffer.put (offset + i, value);
        }
    }
}