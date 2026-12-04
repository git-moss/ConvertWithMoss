// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.battery;

/**
 * The tags and attributes of the XML document of a Battery 1 kit (*.kit).
 *
 * @author Jürgen Moßgraber
 */
public class BatteryKitTag
{
    /** The root tag. */
    public static final String ROOT                   = "BatteryPatch";
    /** The tag of a cell. */
    public static final String SAMPLE_SLOT            = "SampleSlot";
    /** The tag of a sample (velocity layer) of a cell. */
    public static final String SAMPLE                 = "Sample";

    /** The name attribute of the kit. */
    public static final String KIT_NAME               = "name";
    /** The volume attribute of the kit. */
    public static final String KIT_VOLUME             = "volume";
    /** The version attribute of the kit. */
    public static final String KIT_VERSION            = "version";

    /** The index of the cell. */
    public static final String SLOT_INDEX             = "index";
    /** The label of the cell. */
    public static final String SLOT_LABEL             = "label";
    /** The volume of the cell. */
    public static final String SLOT_VOLUME            = "volume";
    /** The panning of the cell. */
    public static final String SLOT_PAN               = "pan";
    /** The audio output of the cell. */
    public static final String SLOT_OUTPUT            = "output";
    /** The mute group of the cell. */
    public static final String SLOT_MUTE_GROUP        = "muteGroup";
    /** The MIDI channel of the cell. */
    public static final String SLOT_MIDI_CHANNEL      = "midiChannel";
    /** The root key of the cell. */
    public static final String SLOT_ROOT_KEY          = "rootKey";
    /** The flags of the cell. */
    public static final String SLOT_STATUS            = "status";
    /** The lowest key of the cell. */
    public static final String SLOT_LOW_KEY           = "lowKey";
    /** The highest key of the cell. */
    public static final String SLOT_HIGH_KEY          = "highKey";
    /** The attack of the volume envelope. */
    public static final String SLOT_VOL_ATTACK        = "vattack";
    /** The hold of the volume envelope. */
    public static final String SLOT_VOL_HOLD          = "vhold";
    /** The decay of the volume envelope. */
    public static final String SLOT_VOL_DECAY         = "vdecay";
    /** The sustain of the volume envelope. */
    public static final String SLOT_VOL_SUSTAIN       = "vsustain";
    /** The release of the volume envelope. */
    public static final String SLOT_VOL_RELEASE       = "vrelease";
    /** The first decay of the pitch envelope. */
    public static final String SLOT_PITCH_DECAY1      = "pdecay1";
    /** The second decay of the pitch envelope. */
    public static final String SLOT_PITCH_DECAY2      = "pdecay2";
    /** The break of the pitch envelope. */
    public static final String SLOT_PITCH_BREAK       = "pbreak";
    /** The amount of the pitch envelope. */
    public static final String SLOT_PITCH_AMOUNT      = "pamount";
    /** The pitch (tuning) of the cell as a factor of the playback speed. */
    public static final String SLOT_PITCH             = "pitch";
    /** The start of the loop. */
    public static final String SLOT_LOOP_START        = "fxstart";
    /** The length of the loop. */
    public static final String SLOT_LOOP_LENGTH       = "fxlength";
    /** The number of loop repetitions. */
    public static final String SLOT_LOOP_COUNT        = "fxcount";
    /** The start of the sample. */
    public static final String SLOT_SAMPLE_START      = "sstart";
    /** The unit of the loop start. */
    public static final String SLOT_LOOP_START_UNIT   = "fxstartUnit";
    /** The unit of the loop length. */
    public static final String SLOT_LOOP_LENGTH_UNIT  = "fxlengthUnit";
    /** The unit of the sample start. */
    public static final String SLOT_SAMPLE_START_UNIT = "sstartUnit";
    /** The unit of the tuning. */
    public static final String SLOT_TUNING_UNIT       = "tuningUnit";
    /** The amount of the modulation matrix. */
    public static final String SLOT_MASTER_AMOUNT     = "masterAmount";
    /** The name of the modulation preset. */
    public static final String SLOT_MOD_PRESET_NAME   = "modPresetName";
    /** The prefix of the source attribute of an entry of the modulation matrix. */
    public static final String SLOT_MOD_SOURCE        = "modSrc";
    /** The prefix of the destination attribute of an entry of the modulation matrix. */
    public static final String SLOT_MOD_DESTINATION   = "modDest";
    /** The prefix of the amount attribute of an entry of the modulation matrix. */
    public static final String SLOT_MOD_AMOUNT        = "modAmt";
    /** The amount of the wave shaper. */
    public static final String SLOT_WAVESHAPER        = "waveshaper";
    /** The amount of the bit reduction. */
    public static final String SLOT_BIT_REDUCTION     = "bitreduction";

    /** The file attribute of a sample. */
    public static final String SAMPLE_FILE            = "file";
    /** The lowest velocity of a sample. */
    public static final String SAMPLE_LOW_VELOCITY    = "lowVelo";
    /** The highest velocity of a sample. */
    public static final String SAMPLE_HIGH_VELOCITY   = "highVelo";
    /** The volume of a sample. */
    public static final String SAMPLE_LAYER_VOLUME    = "layerVolume";


    /**
     * Private since this is a constants class.
     */
    private BatteryKitTag ()
    {
        // Intentionally empty
    }
}
