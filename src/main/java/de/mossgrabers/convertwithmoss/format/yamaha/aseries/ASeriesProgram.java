// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;


/**
 * A program file (kind PROG) of the Yamaha A-series. The file name is the number of the program
 * (001-128), the program itself has a name of up to 8 characters. The program settings (level, LFO,
 * effects) are followed by one 56 byte entry for each assigned sample or sample bank, at least 8
 * entries are stored. A 176 byte block with further settings ends the file. The A4000 and A5000
 * write the same file, the A5000 uses the settings of its 3 additional effects which the A4000
 * keeps as well.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesProgram
{
    /** The maximum number of programs in a volume. */
    public static final int     MAX_PROGRAMS        = 128;
    /** The length of a program name. */
    public static final int     PROGRAM_NAME_LENGTH = 8;

    /** The object type of a sample. */
    private static final int    TYPE_SAMPLE         = 16;
    /** The object type of a sample bank. */
    private static final int    TYPE_SAMPLE_BANK    = 17;

    private static final int    OFFSET_SHORT_NAME   = 0x6C;
    private static final int    OFFSET_NAME         = 0x78;
    private static final int    OFFSET_LEVEL        = 0x8B;
    private static final int    OFFSET_TRANSPOSE    = 0x8E;
    /** The type (0-3), the rate and the time of the portamento. */
    private static final int    OFFSET_PORTAMENTO   = 0x90;
    private static final int    OFFSET_COUNT        = 0x96;
    private static final int    OFFSET_ENTRIES      = 0x120;
    private static final int    ENTRY_SIZE          = 56;
    private static final int    MIN_ENTRIES         = 8;
    private static final int    TAIL_SIZE           = 176;

    private static final String HEADER_TEMPLATE     = "465346534445563353504c5850524f470000000000000004000002b00000036000000000000000000000000000000000" + "140c3030312020202020202020202020202000f8000af67a015400000000000000000000000000000000000000000000" + "00000000000000000000000050676d60000000000000000050676d20303031200005ffff000000014000407f000000fe" + "005a5a2778ff0003017f7f00000000000000000000000000000000000000000000000000000000000000000000000000" + "017f7f00000000000000000000000000000000000000000000000000000000000000000000000000017f7f0000000000" + "00000000000000000000000000000000000000000000000000000000000000005b0801205d1a01205e2c012000000000";
    private static final String ENTRY_TEMPLATE      = "000000000000000000000000000000000000000000ff00000000000000ff7f00007f00ffff000000ff00000000ff0000ff00000100000000";
    private static final String TAIL_TEMPLATE       = "017f7f00000000000000000000000000000000000000000000000000000000000000000000000000017f7f0000000000" + "0000000000000000000000000000000000000000000000000000000000000000017f7f00000000000000000000000000" + "0000000000000000000000000000000000000000000000005b0801205d1a01205e2c012000000000ffff000000014000" + "4000014000404040404040404040404040404040404004000000000000000000";

    // Offsets in an entry
    private static final int    E_TYPE              = 20;
    private static final int    E_LEVEL             = 22;
    private static final int    E_VELOCITY_SENS     = 23;
    private static final int    E_PAN               = 24;
    private static final int    E_FADE_HIGH         = 25;
    private static final int    E_FINE              = 26;
    private static final int    E_FADE_LOW          = 27;
    private static final int    E_COARSE            = 28;
    private static final int    E_KEY_HIGH          = 30;
    private static final int    E_KEY_LOW           = 31;
    private static final int    E_KEY_SHIFT         = 32;
    private static final int    E_VELOCITY_HIGH     = 33;
    private static final int    E_VELOCITY_LOW      = 34;
    /** 2 bits each: portamento, monophonic and key cross-fade. */
    private static final int    E_SWITCHES          = 35;
    private static final int    E_ALTERNATE_GROUP   = 36;
    private static final int    E_AEG_ATTACK        = 37;
    private static final int    E_AEG_DECAY         = 38;
    private static final int    E_AEG_RELEASE       = 39;
    private static final int    E_CUTOFF            = 41;
    private static final int    E_FILTER_GAIN       = 42;
    private static final int    E_RESONANCE         = 43;


    /**
     * A sample or sample bank which is assigned to the program, with the settings which the program
     * applies to it.
     */
    public static class Entry
    {
        private final byte [] data;
        private int           transpose  = 0;
        /** The portamento of the program, null if there is no program. */
        private int []        portamento = null;


        /**
         * Constructor for a sample without any program settings.
         *
         * @param name The name of the sample
         */
        public Entry (final String name)
        {
            this (name, false);
        }


        /**
         * Constructor for a sample or sample bank without any program settings.
         *
         * @param name The name of the sample or sample bank
         * @param isSampleBank True for a sample bank, false for a sample
         */
        public Entry (final String name, final boolean isSampleBank)
        {
            this (ASeriesFile.fromHex (ENTRY_TEMPLATE));
            ASeriesFile.writeName (this.data, 0, ASeriesFile.NAME_LENGTH, name);
            this.data[E_TYPE] = (byte) (isSampleBank ? TYPE_SAMPLE_BANK : TYPE_SAMPLE);
        }


        /**
         * Constructor.
         *
         * @param data The 56 bytes of the entry
         */
        private Entry (final byte [] data)
        {
            this.data = data;
        }


        /**
         * Get the name of the sample or sample bank.
         *
         * @return The name
         */
        public String getName ()
        {
            return ASeriesFile.readName (this.data, 0, ASeriesFile.NAME_LENGTH);
        }


        /**
         * Is a sample bank assigned?
         *
         * @return True for a sample bank, false for a sample
         */
        public boolean isSampleBank ()
        {
            return this.data[E_TYPE] == TYPE_SAMPLE_BANK;
        }


        /**
         * Get the change of the cutoff. It is not a part of {@link #applyTo (ASeriesSample)} since
         * the sum can exceed the range of the parameter. The device only limits the cutoff after
         * all modulations are added.
         *
         * @return The number of steps
         */
        public int getCutoffOffset ()
        {
            return this.data[E_CUTOFF];
        }


        /**
         * Check if the sample is played monophonic.
         *
         * @param sample The sample
         * @return True if monophonic
         */
        public boolean isMonophonic (final ASeriesSample sample)
        {
            // 0 = off, 1 = on, 3 = use the setting of the sample
            final int value = this.data[E_SWITCHES] >> 2 & 3;
            return value > 1 ? sample.isMonophonic () : value == 1;
        }


        /**
         * Get the portamento time of the sample.
         *
         * @param sample The sample
         * @return The time in seconds to glide by one octave, 0 if there is no portamento
         */
        public double getPortamentoTime (final ASeriesSample sample)
        {
            // 0 = off, 1 = use the settings of the program, 3 = use the settings of the sample
            final int value = this.data[E_SWITCHES] & 3;
            int [] settings = sample.getPortamento ();
            int type = value > 1 ? settings[0] : value;
            if (type == ASeriesSample.PORTAMENTO_PROGRAM && this.portamento != null)
            {
                settings = this.portamento;
                type = ASeriesSample.PORTAMENTO_RATE_FINGERED + settings[0];
            }
            if (type < ASeriesSample.PORTAMENTO_RATE_FINGERED)
                return 0;
            return type < ASeriesSample.PORTAMENTO_TIME_FINGERED ? ASeriesLaws.portamentoRateToTime (settings[1]) : ASeriesLaws.portamentoValueToTime (settings[2]);
        }


        /**
         * Get the number of semi-tones by which the key range of the sample is moved together with
         * its original key.
         *
         * @return The number of semi-tones
         */
        public int getKeyShift ()
        {
            return this.data[E_KEY_SHIFT];
        }


        /**
         * Get the transposition of the program.
         *
         * @return The transposition in semi-tones -127..127. It changes the sound which a key
         *         plays: with -12 the key C3 plays what C2 plays without it
         */
        public int getTranspose ()
        {
            return this.transpose;
        }


        /**
         * Test if the sample is cross-faded with its neighbours. The program can replace the
         * setting of the sample.
         *
         * @param sample The sample
         * @return True if the key cross-fade is enabled
         */
        public boolean isKeyCrossfade (final ASeriesSample sample)
        {
            // 0 = off, 1 = on, 3 = use the setting of the sample
            final int value = this.data[E_SWITCHES] >> 4 & 3;
            return value > 1 ? sample.isKeyCrossfade () : value == 1;
        }


        /**
         * Get the lowest key which plays the sample.
         *
         * @return The MIDI note
         */
        public int getKeyLow ()
        {
            return this.data[E_KEY_LOW] & 0x7F;
        }


        /**
         * Get the highest key which plays the sample.
         *
         * @return The MIDI note
         */
        public int getKeyHigh ()
        {
            return this.data[E_KEY_HIGH] & 0x7F;
        }


        /**
         * Get the lowest velocity which plays the sample.
         *
         * @return The velocity
         */
        public int getVelocityLow ()
        {
            return this.data[E_VELOCITY_LOW] & 0x7F;
        }


        /**
         * Get the highest velocity which plays the sample.
         *
         * @return The velocity
         */
        public int getVelocityHigh ()
        {
            return this.data[E_VELOCITY_HIGH] & 0x7F;
        }


        /**
         * Get the offset to the tuning of the sample.
         *
         * @return The offset in semi-tones
         */
        public double getTuning ()
        {
            return this.data[E_COARSE] + this.data[E_FINE] * ASeriesLaws.CENTS_PER_FINE_STEP / 100.0;
        }


        /**
         * Apply the settings of the program to the parameters of a sample. All of them are offsets
         * which the device adds to the parameter and limits to its range, except for the alternate
         * group which replaces the one of the sample.
         *
         * @param sample The sample
         */
        public void applyTo (final ASeriesSample sample)
        {
            sample.setLevel (Math.clamp ((long) sample.getLevel () + this.data[E_LEVEL], 0, 127));
            sample.setVelocitySensitivity (Math.clamp ((long) sample.getVelocitySensitivity () + this.data[E_VELOCITY_SENS], -127, 127));
            if (sample.getPan () > ASeriesSample.PAN_RANDOM)
                sample.setPan (Math.clamp ((long) sample.getPan () + this.data[E_PAN], -63, 63));
            sample.setVelocityCrossfade (Math.clamp ((long) sample.getVelocityCrossfadeLow () + this.data[E_FADE_LOW], 0, 127), Math.clamp ((long) sample.getVelocityCrossfadeHigh () + this.data[E_FADE_HIGH], 0, 127));
            if (this.data[E_ALTERNATE_GROUP] >= 0)
                sample.setAlternateGroup (this.data[E_ALTERNATE_GROUP]);

            final int [] envelope = sample.getAmplitudeEnvelope ();
            final int attack = Math.clamp ((long) envelope[0] + this.data[E_AEG_ATTACK], 0, 127);
            final int decay = Math.clamp ((long) envelope[1] + this.data[E_AEG_DECAY], 0, 127);
            final int release = Math.clamp ((long) envelope[2] + this.data[E_AEG_RELEASE], 0, 127);
            sample.setAmplitudeEnvelope (attack, decay, envelope[3], release);

            final int resonance = Math.clamp ((long) sample.getResonance () + this.data[E_RESONANCE], 0, 31);
            sample.setFilter (sample.getFilterType (), sample.getCutoff (), resonance);
            sample.setFilterGain (Math.clamp ((long) sample.getFilterGain () + this.data[E_FILTER_GAIN], -ASeriesLaws.MAX_FILTER_GAIN, ASeriesLaws.MAX_FILTER_GAIN));
        }
    }


    private final String      name;
    private final List<Entry> entries = new ArrayList<> ();
    private int               level   = 127;


    /**
     * Constructor.
     *
     * @param name The name of the program
     */
    public ASeriesProgram (final String name)
    {
        this.name = name;
    }


    /**
     * Read a program file.
     *
     * @param data The content of the file
     * @return The program
     * @throws IOException The file is not a program file
     */
    public static ASeriesProgram read (final byte [] data) throws IOException
    {
        if (!ASeriesFile.KIND_PROGRAM.equals (ASeriesFile.getKind (data)) || data.length < OFFSET_ENTRIES)
            throw new IOException ("The data is damaged (not a valid A-series program).");

        final ASeriesProgram program = new ASeriesProgram (ASeriesFile.readName (data, OFFSET_NAME, PROGRAM_NAME_LENGTH));
        program.level = data[OFFSET_LEVEL] & 0x7F;
        final int count = ASeriesFile.readUnsigned16 (data, OFFSET_COUNT);
        for (int i = 0; i < count; i++)
        {
            final int offset = OFFSET_ENTRIES + i * ENTRY_SIZE;
            if (offset + ENTRY_SIZE > data.length)
                break;
            final int type = data[offset + E_TYPE];
            if (type == TYPE_SAMPLE || type == TYPE_SAMPLE_BANK)
            {
                final Entry entry = new Entry (Arrays.copyOfRange (data, offset, offset + ENTRY_SIZE));
                entry.transpose = data[OFFSET_TRANSPOSE];
                entry.portamento = new int []
                {
                    data[OFFSET_PORTAMENTO] & 3,
                    data[OFFSET_PORTAMENTO + 1],
                    data[OFFSET_PORTAMENTO + 2]
                };
                program.entries.add (entry);
            }
        }
        return program;
    }


    /**
     * Create the content of the program file.
     *
     * @param number The number of the program (1-128), which is the name of the file
     * @return The content of the file
     */
    public byte [] write (final int number)
    {
        final int numEntries = Math.max (MIN_ENTRIES, this.entries.size ());
        final int size = OFFSET_ENTRIES + numEntries * ENTRY_SIZE + TAIL_SIZE;
        final byte [] data = new byte [size];

        final byte [] header = ASeriesFile.fromHex (HEADER_TEMPLATE);
        System.arraycopy (header, 0, data, 0, header.length);
        ASeriesFile.writeInt32 (data, 0x18, size - 224);
        ASeriesFile.writeInt32 (data, 0x1C, size - 48);
        ASeriesFile.writeName (data, ASeriesFile.OFFSET_NAME, ASeriesFile.NAME_LENGTH, getFileName (number));
        ASeriesFile.writeName (data, OFFSET_NAME, PROGRAM_NAME_LENGTH, this.name);
        // The device stores the first 3 characters of the name followed by 0x60
        for (int i = 0; i < 3; i++)
            data[OFFSET_SHORT_NAME + i] = data[OFFSET_NAME + i];
        data[OFFSET_SHORT_NAME + 3] = 0x60;
        ASeriesFile.writeUnsigned16 (data, OFFSET_COUNT, this.entries.size ());

        final byte [] unusedEntry = ASeriesFile.fromHex (ENTRY_TEMPLATE);
        for (int i = 0; i < numEntries; i++)
            System.arraycopy (i < this.entries.size () ? this.entries.get (i).data : unusedEntry, 0, data, OFFSET_ENTRIES + i * ENTRY_SIZE, ENTRY_SIZE);

        final byte [] tail = ASeriesFile.fromHex (TAIL_TEMPLATE);
        System.arraycopy (tail, 0, data, size - TAIL_SIZE, TAIL_SIZE);
        return data;
    }


    /**
     * Get the name of the file of a program.
     *
     * @param number The number of the program (1-128)
     * @return The name, e.g. 001
     */
    public static String getFileName (final int number)
    {
        return String.format ("%03d", Integer.valueOf (number));
    }


    /**
     * Get the name.
     *
     * @return The name
     */
    public String getName ()
    {
        return this.name;
    }


    /**
     * Get the level.
     *
     * @return The level 0..127
     */
    public int getLevel ()
    {
        return this.level;
    }


    /**
     * Get the assigned samples and sample banks.
     *
     * @return The entries
     */
    public List<Entry> getEntries ()
    {
        return this.entries;
    }
}
