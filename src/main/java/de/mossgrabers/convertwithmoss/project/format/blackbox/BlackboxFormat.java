// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.blackbox;

/**
 * Constants of the preset files of the 1010music blackbox. A preset has 16 pads, 16 sequences with
 * up to 4 layers and up to 32 song sections (called scenes since firmware 3). A pad plays a sample,
 * a loop, slices or a multi-sample.
 *
 * @author Jürgen Moßgraber
 */
final class BlackboxFormat
{
    /** The name of all preset files. */
    static final String PRESET_FILE         = "preset.xml";
    /** The folder on the memory card which contains the presets. */
    static final String PRESETS_FOLDER      = "Presets";
    /** The version of the preset files since firmware 3. */
    static final int    VERSION             = 2;

    /** A pad with a sound. */
    static final String CELL_PAD            = "sample";
    /** The settings of an empty pad. */
    static final String CELL_EMPTY_PAD      = "samtempl";
    /** A sample of a multi-sample. */
    static final String CELL_ASSET          = "asset";
    /** A sequence. */
    static final String CELL_SEQUENCE       = "noteseq";
    /** A section of the song. */
    static final String CELL_SECTION        = "section";
    /** The settings of the song. */
    static final String CELL_SONG           = "song";

    /** The number of columns of the pads and sequences. */
    static final int    COLUMNS             = 4;
    /** The number of rows of the pads and sequences. */
    static final int    ROWS                = 4;
    /** The number of sequences. */
    static final int    NUMBER_OF_SEQUENCES = 16;
    /** The number of layers (variations) of a sequence. */
    static final int    SEQUENCE_LAYERS     = 4;
    /** The maximum number of steps of a sequence. */
    static final int    MAXIMUM_STEPS       = 256;
    /** The maximum number of sections, since firmware 3. */
    static final int    MAXIMUM_SECTIONS    = 32;
    /** The maximum number of repetitions of a section. */
    static final int    MAXIMUM_REPEATS     = 32;
    /** The maximum number of samples of all multi-samples. */
    static final int    MAXIMUM_SAMPLES     = 80;
    /** The maximum number of samples of a multi-sample. */
    static final int    MAXIMUM_PAD_SAMPLES = 64;
    /** The number of pads. */
    static final int    NUMBER_OF_PADS      = 16;
    /** The events of a sequence store the pad as this value plus its index. */
    static final int    FIRST_PAD_CHANNEL   = 256;

    /** The cell mode of a pad which plays a sample. */
    static final int    CELL_MODE_SAMPLE    = 0;
    /** The cell mode of a pad which plays a loop (clip). */
    static final int    CELL_MODE_CLIP      = 1;

    /** The trigger type of a pad which only plays as long as the note. */
    static final int    TRIGGER_TYPE_GATE   = 1;
    /** The trigger type of a pad which is started and stopped with a note. */
    static final int    TRIGGER_TYPE_TOGGLE = 2;

    /** The name of a section. */
    static final String ATTR_NAME           = "name";
    /** The number of repetitions of a section, since firmware 3. */
    static final String ATTR_REPEATS        = "sectionrepeats";
    /** The length of a section in bars, before firmware 3. */
    static final String ATTR_SECTION_BARS   = "sectionlenbars";
    /** The length of a section in steps of 1/16, only in very old presets. */
    static final String ATTR_SECTION_LENGTH = "sectionlen";
    /** The number of used sections. */
    static final String ATTR_SECTION_COUNT  = "sectcount";
    /** The layer of a sequence. */
    static final String ATTR_LAYER          = "seqsublayer";
    /** The layer of the sequence which is played in a section. */
    static final String ATTR_ITEM_LAYER     = "silayer";
    /** 1 if a sequence or loop is played in a section. */
    static final String ATTR_ITEM_ACTIVE    = "cond";
    /** The type of the events of a section since firmware 3. */
    static final String EVENT_SCENE_ITEM    = "sceneitem";
    /** The level of the effect 1 (delay) of a pad. */
    static final String ATTR_FX1_SEND       = "fx1send";
    /** The level of the effect 2 (reverb) of a pad. */
    static final String ATTR_FX2_SEND       = "fx2send";


    /**
     * Private constructor for utility class.
     */
    private BlackboxFormat ()
    {
        // Intentionally empty
    }
}
