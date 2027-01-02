// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.tal;

/**
 * The TAL sampler format consists of several XML tags.
 *
 * @author Jürgen Moßgraber
 */
public class TALSamplerTag
{
    /** The root tag. */
    public static final String ROOT                    = "tal";
    /** The programs tag. */
    public static final String PROGRAMS                = "programs";
    /** The program tag. */
    public static final String PROGRAM                 = "program";

    /** The sample layer tag. */
    public static final String SAMPLE_LAYER            = "samplelayer";
    /** The multi-samples tag. */
    public static final String MULTISAMPLES            = "multisamples";
    /** The sample tag. */
    public static final String MULTISAMPLE             = "multisample";

    /** The current program attribute tag. */
    public static final String ROOT_CUR_PROGRAM        = "curprogram";
    /** The version tag. */
    public static final String ROOT_VERSION            = "version";

    /** The program name attribute tag. */
    public static final String PROGRAM_NAME            = "programname";
    /** The layer enabled attribute tag. */
    public static final String PROGRAM_LAYER_ON        = "sampleenabled";
    /** The number of voices which can be played. */
    public static final String PROGRAM_NUM_VOICES      = "numvoices";
    /** The pitchbend range. */
    public static final String PITCHBEND_RANGE         = "globalpitchbendrange";

    /** The multi-sample URL tag. */
    public static final String MULTISAMPLE_URL         = "url";

    /** The start tag sample attribute. */
    public static final String START_SAMPLE            = "startsample";
    /** The end tag sample attribute. */
    public static final String END_SAMPLE              = "endsample";

    /** The root note tag sample attribute. */
    public static final String ROOT_NOTE               = "rootkey";
    /** The low note tag sample attribute. */
    public static final String LO_NOTE                 = "lowkey";
    /** The high note tag sample attribute. */
    public static final String HI_NOTE                 = "highkey";
    /** The low velocity tag sample attribute. */
    public static final String LO_VEL                  = "velocitystart";
    /** The high velocity tag sample attribute. */
    public static final String HI_VEL                  = "velocityend";
    /** The volume tag on different levels. */
    public static final String VOLUME                  = "volume";
    /** The sample panning attribute. */
    public static final String PANNING                 = "pan";
    /** The layer transpose attribute. */
    public static final String LAYER_TRANSPOSE         = "layertranspose";
    /** The layer volume attribute. */
    public static final String LAYER_VOLUME            = "samplevolume";
    /** The layer panning attribute. */
    public static final String LAYER_PANNING           = "samplepan";
    /** The tune sample attribute. */
    public static final String SAMPLE_TUNE             = "sampletune";
    /** The fine tune sample attribute. */
    public static final String SAMPLE_FINE_TUNE        = "samplefinetune";
    /** The sample transpose attribute. */
    public static final String TRANSPOSE               = "transpose";
    /** The transpose tag sample attribute. */
    public static final String DETUNE                  = "detune";

    /** The pitch key tracking tag sample attribute (0: no tracking, 1 tracking enabled). */
    public static final String PITCH_KEY_TRACK         = "track";

    /** The loop enabled tag sample attribute. */
    public static final String LOOP_ENABLED            = "loopenabled";
    /** The loop start tag sample attribute. */
    public static final String LOOP_START              = "loopstartsample";
    /** The loop end tag sample attribute. */
    public static final String LOOP_END                = "loopendsample";
    /** The loop alternate attribute tag. */
    public static final String LOOP_ALTERNATE          = "pingpongloop";

    /** The sample reverse attribute. */
    public static final String REVERSE                 = "reverse";
    /**
     * The loop cross-fade attribute, relative to the length of the loop. Despite its name it is not
     * a fade-in: the cross-fade ends at the loop end.
     */
    public static final String FADE_IN_SAMPLES         = "fadeinsamples";

    /** TAL-Sampler has a few ROM Samples with base waveforms included, always zero. */
    public static final String IS_ROM_SAMPLE           = "isromsample";
    /** The sample slice number attribute, always zero. */
    public static final String SLICE                   = "slice";
    /** Should the phase be inverted? */
    public static final String PHASE_INVERSE           = "phaseinverse";
    /** Invert stereo: 1 -> normal; 0 -> inverted stereo output. */
    public static final String STEREO_INVERSE          = "stereoinverse";
    /** The mute (= exclusive) group of the sample, 0 means that it is not assigned to one. */
    public static final String MUTE_GROUP              = "mutegroup";

    /** The velocity tracking of a sample (since version 14), missing means 0. */
    public static final String VELOCITY_TRACKING       = "velocitytracking";
    /** The delay of a sample in seconds (since version 14), missing means 0. */
    public static final String START_DELAY             = "startdelay";
    /** The sample is muted (since version 14). */
    public static final String MUTED                   = "muted";
    /** The number of steps of the round robin of a sample (since version 14). */
    public static final String ROUND_ROBIN_LENGTH      = "roundrobinlength";
    /** The step of the round robin on which a sample plays, starts with 1 (since version 14). */
    public static final String ROUND_ROBIN_POSITION    = "roundrobinposition";
    /** The round robin of a sample is random (since version 14). */
    public static final String ROUND_ROBIN_RANDOM      = "roundrobinrandom";
    /** The envelope of a sample is enabled (since version 14). */
    public static final String SAMPLE_ENV_ENABLED      = "envenabled";
    /** The attack of the envelope of a sample in seconds. */
    public static final String SAMPLE_ENV_ATTACK       = "envattack";
    /** The hold of the envelope of a sample in seconds. */
    public static final String SAMPLE_ENV_HOLD         = "envhold";
    /** The decay of the envelope of a sample in seconds. */
    public static final String SAMPLE_ENV_DECAY        = "envdecay";
    /** The sustain of the envelope of a sample. */
    public static final String SAMPLE_ENV_SUSTAIN      = "envsustain";
    /** The release of the envelope of a sample in seconds. */
    public static final String SAMPLE_ENV_RELEASE      = "envrelease";
    /** The high-pass cutoff of the 6dB filter of a sample. */
    public static final String SAMPLE_FILTER_HIGH_PASS = "filterhighpass";
    /**
     * The key tracking of the filter of a sample, bipolar. The mode, cutoff and resonance have the
     * same names as the ones of the program.
     */
    public static final String SAMPLE_FILTER_KEY_TRACK = "filterkeyfollow";

    /** The global amplitude envelope attack attribute. */
    public static final String ADSR_AMP_ATTACK         = "adsrampattack";
    /** The global amplitude envelope hold attribute. */
    public static final String ADSR_AMP_HOLD           = "adsramphold";
    /** The global amplitude envelope decay attribute. */
    public static final String ADSR_AMP_DECAY          = "adsrampdecay";
    /** The global amplitude envelope sustain attribute. */
    public static final String ADSR_AMP_SUSTAIN        = "adsrampsustain";
    /** The global amplitude envelope release attribute. */
    public static final String ADSR_AMP_RELEASE        = "adsramprelease";

    /** The global filter envelope attack attribute. */
    public static final String ADSR_VCF_ATTACK         = "adsrvcfattack";
    /** The global filter envelope hold attribute. */
    public static final String ADSR_VCF_HOLD           = "adsrvcfhold";
    /** The global filter envelope decay attribute. */
    public static final String ADSR_VCF_DECAY          = "adsrvcfdecay";
    /** The global filter envelope sustain attribute. */
    public static final String ADSR_VCF_SUSTAIN        = "adsrvcfsustain";
    /** The global filter envelope release attribute. */
    public static final String ADSR_VCF_RELEASE        = "adsrvcfrelease";

    /** The global modulation (pitch) envelope attack attribute. */
    public static final String ADSR_MOD_ATTACK         = "adsrmodattack";
    /** The global modulation (pitch) envelope hold attribute. */
    public static final String ADSR_MOD_HOLD           = "adsrmodhold";
    /** The global modulation (pitch) envelope decay attribute. */
    public static final String ADSR_MOD_DECAY          = "adsrmoddecay";
    /** The global modulation (pitch) envelope sustain attribute. */
    public static final String ADSR_MOD_SUSTAIN        = "adsrmodsustain";
    /** The global modulation (pitch) envelope release attribute. */
    public static final String ADSR_MOD_RELEASE        = "adsrmodrelease";

    /** The amplitude envelope attack attribute. */
    public static final String AMP_ENV_ATTACK          = "attack";
    /** The amplitude envelope decay attribute. */
    public static final String AMP_ENV_DECAY           = "decay";
    /** The amplitude envelope sustain attribute. */
    public static final String AMP_ENV_SUSTAIN         = "sustain";
    /** The amplitude envelope release attribute. */
    public static final String AMP_ENV_RELEASE         = "release";

    /** The filter cutoff attribute. */
    public static final String FILTER_CUTOFF           = "filtercutoff";
    /** The filter resonance attribute. */
    public static final String FILTER_RESONANCE        = "filterresonance";
    /** The filter mode attribute. */
    public static final String FILTER_MODE             = "filtermode";
    /**
     * The filter keyboard tracking attribute. [0..1] -> 0%..100%, the plug-in clamps a negative
     * value to 0%.
     */
    public static final String FILTER_KEYBOARD         = "filterkeyboardvalue";
    /** The filter envelope intensity attribute. [0..1] -> -100%..100% */
    public static final String FILTER_ENVELOPE         = "filterenvelope";
    /** The filter layer on/off attribute. */
    public static final String FILTER_LAYER_ON         = "filterlayer";

    /** The LFO rate attribute, followed by the LFO number 1 to 3. [0..1] -> 0..200Hz */
    public static final String LFO_RATE                = "lforate";
    /** The LFO wave form attribute, followed by the LFO number 1 to 3. */
    public static final String LFO_WAVEFORM            = "lfowaveform";
    /** The LFO trigger (restart with each note) attribute, followed by the LFO number 1 to 3. */
    public static final String LFO_TRIGGER             = "lfotrigger";
    /** The LFO tempo synchronization attribute, followed by the LFO number 1 to 3. */
    public static final String LFO_SYNC                = "lfosync";
    /** The LFO unipolar attribute, followed by the LFO number 1 to 3. */
    public static final String LFO_UNIPOLAR            = "lfounipolar";

    /** The modulation matrix tag. */
    public static final String MOD_MATRIX              = "modmatrix";
    /** The modulation matrix entry tag. */
    public static final String MOD_MATRIX_ENTRY        = "entry";

    /** The modulation matrix source ID attribute. */
    public static final String MOD_MATRIX_SOURCE_ID    = "modmatrixsourceid";
    /** The modulation matrix source ID attribute. */
    public static final String MOD_MATRIX_AMOUNT       = "modmatrixamount";
    /** The modulation matrix parameter ID attribute. */
    public static final String MOD_MATRIX_PARAMETER_ID = "parameterid";


    /**
     * Private constructor for utility class.
     */
    private TALSamplerTag ()
    {
        // Intentionally empty
    }
}
