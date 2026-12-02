// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.emu.emulator2;

/**
 * Constants of the E-mu Emulator II bank, which is stored in the second part of a floppy disk. See
 * documentation/design/EMULATOR2_FORMAT.md for how these were established.
 *
 * @author Jürgen Moßgraber
 */
public class Emulator2Constants
{
    /** The disk has 80 tracks per side. */
    public static final int    CYLINDERS              = 80;
    /** The disk has two sides. */
    public static final int    HEADS                  = 2;
    /** The size of one track. */
    public static final int    TRACK_SIZE             = 3584;
    /** The size of a raw disk image: 2 sides of 80 tracks with one 3584 byte sector each. */
    public static final int    IMAGE_SIZE             = CYLINDERS * HEADS * TRACK_SIZE;
    /** The bank starts behind the operating system, at track 22. */
    public static final int    BANK_OFFSET            = 22 * TRACK_SIZE;
    /** The memory address at which the bank is loaded, which the pointers in the bank use. */
    public static final int    BANK_ADDRESS           = 0x9600;
    /** The size of the address space of the sampler: 512 KB. */
    public static final int    MEMORY_SIZE            = 0x80000;
    /**
     * The size of the bank memory which the sampler saves: from the bank address to the end of its
     * address space. This is what the bank region of a disk holds - the rest of it is blank - and
     * what a bank file (EII) contains, less one byte.
     */
    public static final int    BANK_MEMORY_SIZE       = MEMORY_SIZE - BANK_ADDRESS;

    /** The keyboard of the Emulator II has 61 keys, C2 to C7. */
    public static final int    NUM_KEYS               = 61;
    /** The MIDI note of the lowest key. */
    public static final int    LOWEST_KEY             = 36;
    /** The transposition value at which a voice plays at its recorded pitch. */
    public static final int    TRANSPOSE_UNITY        = 0x10;

    /** The name of the selected preset. */
    public static final int    SELECTED_NAME          = 0x000;
    /** The key map of the selected preset: the voice number each key plays. */
    public static final int    KEY_MAP_VOICE_NUMBER   = 0x00C;
    /** The key map of the selected preset: the identifier of the voice each key plays. */
    public static final int    KEY_MAP_VOICE_ID       = 0x049;
    /** The key map of the selected preset: the transposition of each key. */
    public static final int    KEY_MAP_TRANSPOSE      = 0x086;
    /** The key map of the selected preset: the flags of the key range entry of each key. */
    public static final int    KEY_MAP_FLAGS          = 0x1F4;
    /** The record of the selected preset. */
    public static final int    SELECTED_PRESET        = 0x2AB;
    /** The voice list of the bank: the identifier of each of its up to 99 voice numbers. */
    public static final int    VOICE_LIST             = 0x2CF;
    /** The number of entries of the voice list; the preset directory follows directly. */
    public static final int    VOICE_LIST_SIZE        = 99;
    /** The identifier of the first voice record; an identifier below it means 'no voice'. */
    public static final int    VOICE_ID_BASE          = 0x9B;
    /**
     * The directory of the presets: for each preset number, starting with 1, the address of the
     * length word in front of its record, 16 bit little-endian, 0 for an empty preset.
     */
    public static final int    PRESET_DIRECTORY       = 0x332;
    /** The number of entries of the preset directory, which is the largest number of presets. */
    public static final int    PRESET_DIRECTORY_SIZE  = 100;
    /** The address of the length word in front of the chain of preset records, 16 bit. */
    public static final int    CHAIN_START            = 0x4BE;
    /**
     * The address of the length word 0 which ends the chain of preset records, 16 bit. The sample
     * memory starts there.
     */
    public static final int    CHAIN_END              = 0x4C0;
    /** The address behind the used sample memory, 24 bit little-endian. */
    public static final int    SAMPLE_MEMORY_END      = 0x4C2;
    /** The address behind the whole sample memory, 24 bit little-endian. */
    public static final int    SAMPLE_MEMORY_TOP      = 0x4C5;

    /** The array of voice records. */
    public static final int    VOICE_TABLE            = 0x500;
    /** The size of one voice record. */
    public static final int    VOICE_SIZE             = 0x100;
    /** The largest number of voices a bank holds. */
    public static final int    MAX_VOICES             = VOICE_LIST_SIZE;
    /** The two bytes which start every voice record. */
    public static final int    VOICE_TAG_1            = 0x04;
    /** The second tag byte. */
    public static final int    VOICE_TAG_2            = 0x03;
    /**
     * The counters the sampler loads into a channel which plays the voice, 24 bit little-endian:
     * the playback start less one.
     */
    public static final int    VOICE_START_MINUS_ONE  = 0x02;
    /** The negative number of frames in front of the loop, counted from the counter base. */
    public static final int    VOICE_COUNTER_LENGTH   = 0x06;
    /** The loop start less one. */
    public static final int    VOICE_COUNTER_END      = 0x0A;
    /** The negative loop length. */
    public static final int    VOICE_COUNTER_LOOP     = 0x0E;
    /** The negative loop length once more. */
    public static final int    VOICE_COUNTER_LOOP_2   = 0x13;
    /** The base from which the negative counters count. */
    public static final int    VOICE_COUNTER_BASE     = 0x500000;
    /**
     * The high byte of the first of the pointers of a voice record into itself, which is the memory
     * page of the record: 0x9B for the first record, one more for each further one.
     */
    public static final int    VOICE_POINTER_PAGE     = 0x23;
    /** The high byte of the second pointer into the record. */
    public static final int    VOICE_POINTER_PAGE_2   = 0x27;
    /** The flags of the voice. */
    public static final int    VOICE_FLAGS            = 0xC6;
    /** The loop of the voice is switched on. */
    public static final int    VOICE_FLAG_LOOP        = 0x04;
    /** The loop of the voice plays forwards and backwards (the '<-->' mode). */
    public static final int    VOICE_FLAG_ALTERNATING = 0x08;
    /** The voice plays backwards. */
    public static final int    VOICE_FLAG_BACKWARDS   = 0x10;
    /** The loop of the voice keeps repeating in the release ('Lp in Rls'). */
    public static final int    VOICE_FLAG_LOOP_IN_REL = 0x20;
    /** The base of the loop counters of a voice with an alternating loop. */
    public static final int    VOICE_COUNTER_BASE_ALT = 0x600000;
    /** The name of the voice, ASCII, space padded. */
    public static final int    VOICE_NAME             = 0xBA;
    /** The length of the name of a voice. */
    public static final int    VOICE_NAME_LENGTH      = 12;
    /**
     * The start of the memory region of a voice, 24 bit little-endian. Like all addresses of the
     * sample memory it is the position in the bank plus the bank address. The region holds the
     * audio in front of the loop, the loop and a few padding bytes.
     */
    public static final int    VOICE_REGION_START     = 0xC7;
    /** The size of the memory region of the voice. */
    public static final int    VOICE_SLOT_SIZE        = 0xCA;
    /**
     * The start of the loop of a voice, an address. The audio in front of it is played once; the
     * loop is repeated when it is switched on and played once when it is not.
     */
    public static final int    VOICE_LOOP_START       = 0xCD;
    /** The length of the loop of a voice in frames. */
    public static final int    VOICE_LOOP_LENGTH      = 0xD0;
    /**
     * The start of the playback of a voice, an address: the start of its region, unless the voice
     * was set to start later, e.g. a copy of a voice which plays only its sustained part.
     */
    public static final int    VOICE_PLAY_START       = 0xD3;
    /**
     * The number of frames the voice plays from its playback start plus the padding of its slot.
     */
    public static final int    VOICE_PLAY_LENGTH      = 0xD6;
    /** The bytes of a slot behind the loop of a voice with a loop. */
    public static final int    VOICE_SLOT_PADDING     = 4;
    /** The bytes of a slot behind the audio of a voice without a loop. */
    public static final int    VOICE_UNLOOPED_PADDING = 2;
    /**
     * The voices start with this many blank frames (1,018 of the 1,174 voices of the factory
     * disks), which EMXP leaves out.
     */
    public static final int    VOICE_BLANK_FRAMES     = 2;
    /** The loop length of a voice without a loop; the factory library also holds 2. */
    public static final int    VOICE_NO_LOOP_LENGTH   = 1;

    /** A preset record starts with a 9 byte header, whose last byte has its top bit set. */
    public static final int    PRESET_HEADER_SIZE     = 9;
    /**
     * The real-time controls of a preset are the first 8 bytes of its header: one byte for each of
     * the sources 1 to 8 which holds the destination the source controls, 0 for none.
     */
    public static final int    PRESET_REALTIME        = 0;
    /** The real-time source of the right wheel, which is the modulation wheel. */
    public static final int    REALTIME_RIGHT_WHEEL   = 2;
    /** The real-time destination LFO to pitch; it only works on voices without a vibrato depth. */
    public static final int    REALTIME_LFO_TO_PITCH  = 4;
    /** The real-time destination LFO to filter; it only works on voices without an LFO amount. */
    public static final int    REALTIME_LFO_TO_FILTER = 5;
    /** The real-time destination LFO to level; it only works on voices without an LFO amount. */
    public static final int    REALTIME_LFO_TO_LEVEL  = 6;
    /** The name of a preset follows the header. */
    public static final int    PRESET_NAME_OFFSET     = PRESET_HEADER_SIZE;
    /** The length of the name of a preset. */
    public static final int    PRESET_NAME_LENGTH     = 12;
    /** The parameters of a preset follow its name. */
    public static final int    PRESET_PARAMETERS_SIZE = 14;
    /** The key range entries of a preset follow its parameters. */
    public static final int    PRESET_ENTRIES_OFFSET  = PRESET_HEADER_SIZE + PRESET_NAME_LENGTH + PRESET_PARAMETERS_SIZE;
    /** The size of a key range entry. */
    public static final int    ENTRY_SIZE             = 5;
    /** The size of the secondary voice which follows a key range entry in the dual mode. */
    public static final int    ENTRY_SECONDARY_SIZE   = 3;
    /** The key range entry: the number of keys in the lower 6 bits, the mode in the upper 2. */
    public static final int    ENTRY_COUNT_MASK       = 0x3F;
    /**
     * The mode of an entry: 0 ends the list, 1 sets the second voice, 2 the first voice and 3 both.
     * A voice which an entry does not set continues from the previous entry.
     */
    public static final int    ENTRY_MODE_SHIFT       = 6;
    /** The mode which ends the list of entries. */
    public static final int    ENTRY_MODE_END         = 0;
    /** The mode of an entry which sets the second voice only, in its voice and transposition. */
    public static final int    ENTRY_MODE_SECOND      = 1;
    /** The mode of an entry which sets the first voice only. */
    public static final int    ENTRY_MODE_FIRST       = 2;
    /** The mode of an entry which sets both voices, the second one follows the entry. */
    public static final int    ENTRY_MODE_DUAL        = 3;
    /**
     * The flags of an entry: bit 3 is set by the sampler, bit 5 switches the voice and bit 6 the
     * second voice to the non-transpose mode, in which every key plays the recorded pitch.
     */
    public static final int    ENTRY_FLAGS            = 1;
    /** The flag of an entry which plays its voice without transposition. */
    public static final int    ENTRY_NON_TRANSPOSE    = 0x20;
    /** The flag of an entry which plays its second voice without transposition. */
    public static final int    ENTRY_NON_TRANSPOSE_2  = 0x40;
    /** The voice number of an entry, 1 based; 0 means none. */
    public static final int    ENTRY_VOICE            = 2;
    /** The transposition of the first key of an entry. */
    public static final int    ENTRY_TRANSPOSE        = 3;
    /** The level of an entry. */
    public static final int    ENTRY_LEVEL            = 4;
    /**
     * The list of entries ends with a 4 byte end marker followed by the length of the next record.
     */
    public static final int    ENTRY_END_SIZE         = 4;

    /** The Emulator II plays back at this fixed rate and cannot vary it. */
    public static final int    SAMPLE_RATE            = 27778;

    /**
     * The audio is stored pre-emphasized and de-emphasized when it is played: output = pole ×
     * previous output + gain × expanded input. The values are those of the SoundFonts which EMXP
     * makes of the factory disks (the disk 'ARP 2600' matches with a remaining error of 0.01 %);
     * the gain applies to the expansion of EmuCompanding.
     */
    public static final double DEEMPHASIS_POLE        = 0.9805;
    /** The gain of the de-emphasis. */
    public static final double DEEMPHASIS_GAIN        = 0.4375;


    /**
     * Private constructor since this is a utility class.
     */
    private Emulator2Constants ()
    {
        // Intentionally empty
    }
}
