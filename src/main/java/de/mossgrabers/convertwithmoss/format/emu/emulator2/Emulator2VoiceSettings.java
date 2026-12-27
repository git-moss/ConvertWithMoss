// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.emu.emulator2;

import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.ILfo;
import de.mossgrabers.convertwithmoss.core.model.ILfoModulator;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.core.model.enumeration.LfoWaveform;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultFilter;


/**
 * The settings of a voice of the Emulator II - filter, envelopes, LFO, level, velocity and tuning -
 * and how they are decoded from the bytes 0x1A to 0xB9 and 0xF0 to 0xFF of the voice record.
 * <p>
 * The record is the runtime structure of the voice: the operating system keeps most settings in the
 * form the playback engine uses - tables with one entry per velocity zone (level, cutoff, Q, VCA
 * attack and VCF attack), the counters of the envelope stages, and pointers into the tables of the
 * LFO depths. The meaning of the bytes and the laws were established by aligning 9,563 voice
 * records of the factory and the OMI libraries with the SoundFont conversions which EMXP made of
 * the same banks; see documentation/design/EMULATOR2_FORMAT.md. The envelope counters follow from
 * the 10 ms tick of the envelopes exactly, everything else is a lookup which EMXP resolved.
 *
 * @author Jürgen Moßgraber
 */
class Emulator2VoiceSettings
{
    /** Fine tuning, a signed byte in 1/64 semi-tone. */
    static final int                  FINE_TUNE                      = 0x1A;
    /** Velocity to VCA attack in the high nibble, velocity to VCF attack in the low nibble. */
    private static final int          VELOCITY_TO_ATTACK             = 0x1B;
    /** LFO delay in 10 ms, less one. */
    static final int                  LFO_DELAY                      = 0x1C;
    /** LFO rate. */
    static final int                  LFO_RATE                       = 0x1D;
    /** Filter keyboard tracking in the high nibble, 8 = one octave per octave. */
    private static final int          KEY_TRACKING                   = 0x1F;
    /** The amount of the filter envelope. */
    private static final int          ENVELOPE_AMOUNT                = 0x25;
    /** The copy of the amount, the level from which the decay of the filter envelope starts. */
    private static final int          ENVELOPE_AMOUNT_COPY           = 0x93;
    /** The pointers into the LFO depth tables: LFO to pitch, to filter and to level. */
    static final int                  LFO_TO_PITCH                   = 0x28;
    static final int                  LFO_TO_FILTER                  = 0x2A;
    static final int                  LFO_TO_LEVEL                   = 0x2C;
    /** The sustain level of the filter envelope. */
    private static final int          VCF_SUSTAIN                    = 0x2E;
    /** The VCF sustain value which holds the full amount. */
    private static final int          VCF_SUSTAIN_FULL               = 0x1F;
    /**
     * Flags; the top bit inverts the filter envelope, the bits 0 to 6 enable the real-time control
     * destinations 1 to 7 for the voice (see Emulator2Constants.REALTIME_*).
     */
    static final int                  FLAGS                          = 0x2F;
    /** The flags of all real-time control destinations which a voice can enable. */
    static final int                  REALTIME_ENABLE_ALL            = 0x7F;
    private static final int          FLAG_NEGATIVE_ENVELOPE         = 0x80;
    /** The 16 entry velocity tables, entry 0 for the highest velocity. */
    private static final int          CUTOFF_TABLE                   = 0x30;
    static final int                  LEVEL_TABLE                    = 0x40;
    private static final int          VCF_ATTACK_HIGH                = 0x50;
    private static final int          VCF_ATTACK_LOW                 = 0x60;
    private static final int          VCA_ATTACK_HIGH                = 0x70;
    private static final int          VCA_ATTACK_LOW                 = 0x80;
    private static final int          Q_TABLE                        = 0xF0;
    private static final int          TABLE_LAST_ENTRY               = 15;
    /**
     * The counters of the decay and release stages: the number of passes and the negative
     * increment.
     */
    private static final int          VCF_DECAY_HIGH                 = 0x90;
    private static final int          VCF_DECAY_LOW                  = 0x92;
    private static final int          VCF_RELEASE_HIGH               = 0x9E;
    private static final int          VCF_RELEASE_LOW                = 0xA0;
    private static final int          VCA_DECAY_HIGH                 = 0xA5;
    private static final int          VCA_DECAY_LOW                  = 0xA7;
    /** The sustain level of the VCA envelope. */
    private static final int          VCA_SUSTAIN                    = 0xA9;
    /** The VCA sustain value which silences the sustain. */
    private static final int          VCA_SUSTAIN_OFF                = 0x07;
    private static final int          VCA_RELEASE_HIGH               = 0xB3;
    private static final int          VCA_RELEASE_LOW                = 0xB5;

    /** One pass of an envelope counter takes 255 ticks of 10 ms. */
    private static final double       COUNTER_PASS                   = 2.55;
    /**
     * The time which stands for a stage that holds its level, as the SoundFont conversions use it.
     */
    private static final double       HOLD_TIME                      = 100;
    /** The LFO depth pointers point into tables which start at this page. */
    private static final int          LFO_TABLE_PAGE                 = 0x1C;
    /** The cutoff value from which on the filter is open. */
    private static final int          CUTOFF_OPEN                    = 0xF9;
    /** A cutoff value which means no cutoff parameter at all. */
    private static final int          ENVELOPE_AMOUNT_NONE           = 0x04;
    /** A Q table value below this holds no resonance. */
    private static final int          Q_NONE                         = 0x17;
    /** The Q table value which the factory voices without a resonance hold. */
    private static final int          Q_OFF                          = 0x0F;
    /** The cutoff table value of a filter which is fully open. */
    private static final int          CUTOFF_FULLY_OPEN              = 0xFF;
    /** The largest velocity to level attenuation in dB, the reference of the depth of the model. */
    static final double               MAX_LEVEL_DEPTH_DB             = 96;
    /** One unit of the cutoff table is this many cents of velocity to cutoff. */
    private static final double       VELOCITY_CUTOFF_CENTS_PER_UNIT = 59.4;
    /** The fine tune unit in cents. */
    private static final double       FINE_TUNE_CENTS                = 100.0 / 64;

    /**
     * The levels of the stages of the envelopes are stored a second time in the record: the sustain
     * level of the VCA envelope is also the level of its sustain stage and the start of its release
     * stage, the sustain level of the VCF envelope (in the unit of the amount) the target of its
     * decay stage, the level of its sustain stage and the start of its release stage. All 3,624
     * voices of the factory library hold the same value in all of them.
     */
    private static final int []       VCA_SUSTAIN_COPIES             =
    {
        0xAF,
        0xB6
    };
    /** The VCF sustain level as the target of the decay and the level of the following stages. */
    private static final int []       VCF_SUSTAIN_TARGETS            =
    {
        0x94,
        0x9A,
        0xA1
    };

    /** The cutoff table value to Hertz. */
    private static final double [] [] CUTOFF_HZ                      =
    {
        {
            0x0F,
            20
        },
        {
            0x1D,
            27
        },
        {
            0x1F,
            30
        },
        {
            0x23,
            35
        },
        {
            0x27,
            40
        },
        {
            0x29,
            45
        },
        {
            0x2B,
            50
        },
        {
            0x33,
            88
        },
        {
            0x37,
            112
        },
        {
            0x3B,
            136
        },
        {
            0x3D,
            150
        },
        {
            0x3F,
            175
        },
        {
            0x41,
            190
        },
        {
            0x43,
            200
        },
        {
            0x45,
            210
        },
        {
            0x4B,
            240
        },
        {
            0x4D,
            250
        },
        {
            0x51,
            270
        },
        {
            0x53,
            280
        },
        {
            0x55,
            290
        },
        {
            0x57,
            300
        },
        {
            0x59,
            310
        },
        {
            0x5B,
            320
        },
        {
            0x5D,
            333
        },
        {
            0x5F,
            350
        },
        {
            0x61,
            363
        },
        {
            0x63,
            376
        },
        {
            0x65,
            400
        },
        {
            0x67,
            415
        },
        {
            0x69,
            430
        },
        {
            0x6B,
            450
        },
        {
            0x6D,
            475
        },
        {
            0x6F,
            500
        },
        {
            0x71,
            530
        },
        {
            0x73,
            570
        },
        {
            0x75,
            600
        },
        {
            0x77,
            630
        },
        {
            0x79,
            665
        },
        {
            0x7B,
            700
        },
        {
            0x7D,
            750
        },
        {
            0x7F,
            820
        },
        {
            0x81,
            900
        },
        {
            0x83,
            980
        },
        {
            0x85,
            1080
        },
        {
            0x87,
            1200
        },
        {
            0x89,
            1300
        },
        {
            0x8B,
            1400
        },
        {
            0x8D,
            1520
        },
        {
            0x8F,
            1670
        },
        {
            0x91,
            1800
        },
        {
            0x93,
            1900
        },
        {
            0x95,
            2050
        },
        {
            0x97,
            2200
        },
        {
            0x99,
            2350
        },
        {
            0x9B,
            2500
        },
        {
            0x9D,
            2630
        },
        {
            0x9F,
            2800
        },
        {
            0xA1,
            2930
        },
        {
            0xA3,
            3100
        },
        {
            0xA5,
            3300
        },
        {
            0xA7,
            3500
        },
        {
            0xA9,
            3750
        },
        {
            0xAD,
            4200
        },
        {
            0xAF,
            4450
        },
        {
            0xB1,
            4700
        },
        {
            0xB3,
            5000
        },
        {
            0xB5,
            5200
        },
        {
            0xB7,
            5500
        },
        {
            0xB9,
            5750
        },
        {
            0xBB,
            6000
        },
        {
            0xBD,
            6300
        },
        {
            0xC1,
            6850
        },
        {
            0xC3,
            7100
        },
        {
            0xC7,
            7700
        },
        {
            0xC9,
            8000
        },
        {
            0xCB,
            8300
        },
        {
            0xCD,
            8700
        },
        {
            0xCF,
            9000
        },
        {
            0xD1,
            9350
        },
        {
            0xD9,
            10700
        },
        {
            0xDB,
            11050
        },
        {
            0xE5,
            13000
        },
        {
            0xE7,
            13450
        },
        {
            0xEB,
            14500
        },
        {
            0xF1,
            16000
        },
        {
            0xF3,
            16600
        },
        {
            0xFB,
            19200
        }
    };
    /** The Q table value to resonance in dB. */
    private static final double [] [] RESONANCE_DB                   =
    {
        {
            0x17,
            1
        },
        {
            0x1B,
            2
        },
        {
            0x1F,
            3
        },
        {
            0x23,
            4
        },
        {
            0x2D,
            5
        },
        {
            0x31,
            6
        },
        {
            0x39,
            7
        },
        {
            0x3F,
            8
        },
        {
            0x45,
            9
        },
        {
            0x4B,
            10
        },
        {
            0x51,
            11
        },
        {
            0x55,
            12
        },
        {
            0x5D,
            14
        },
        {
            0x5F,
            15
        },
        {
            0x65,
            16
        },
        {
            0x6B,
            18
        },
        {
            0x73,
            20
        },
        {
            0x7D,
            24
        },
        {
            0x85,
            27
        },
        {
            0x8B,
            29
        },
        {
            0x93,
            32
        },
        {
            0xAD,
            48
        },
        {
            0xB9,
            67
        },
        {
            0xD5,
            94
        }
    };
    /** The level table value to attenuation in dB. */
    private static final double [] [] ATTENUATION_DB                 =
    {
        {
            0xAC,
            19
        },
        {
            0xD5,
            11
        },
        {
            0xDD,
            9
        },
        {
            0xE2,
            8
        },
        {
            0xE5,
            7
        },
        {
            0xE8,
            6
        },
        {
            0xF1,
            4
        },
        {
            0xF4,
            3
        },
        {
            0xF9,
            1
        },
        {
            0xFF,
            0
        }
    };
    /**
     * The difference between the first and the last level table entry to the velocity range in dB.
     */
    private static final double [] [] VELOCITY_LEVEL_DB              =
    {
        {
            0,
            0
        },
        {
            0x0F,
            2
        },
        {
            0x1E,
            4
        },
        {
            0x2D,
            7
        },
        {
            0x3C,
            8
        },
        {
            0x4B,
            11
        },
        {
            0x5A,
            15
        },
        {
            0x69,
            18
        },
        {
            0x78,
            22
        },
        {
            0x87,
            28
        },
        {
            0x96,
            32
        },
        {
            0xA5,
            40
        }
    };
    /** The envelope amount value to cents. */
    private static final double [] [] ENVELOPE_AMOUNT_CENTS          =
    {
        {
            0x08,
            360
        },
        {
            0x0C,
            720
        },
        {
            0x14,
            1440
        },
        {
            0x20,
            2520
        },
        {
            0x24,
            2880
        },
        {
            0x28,
            3240
        },
        {
            0x2C,
            3600
        },
        {
            0x30,
            3840
        },
        {
            0x34,
            4080
        },
        {
            0x38,
            4320
        },
        {
            0x40,
            4800
        },
        {
            0x44,
            5040
        },
        {
            0x48,
            5280
        },
        {
            0x4C,
            5520
        },
        {
            0x50,
            5760
        },
        {
            0x54,
            6000
        },
        {
            0x58,
            6240
        },
        {
            0x5C,
            6480
        },
        {
            0x60,
            6720
        },
        {
            0x64,
            6960
        },
        {
            0x68,
            7200
        },
        {
            0x6C,
            7440
        },
        {
            0x74,
            7920
        },
        {
            0x7C,
            8400
        },
        {
            0x80,
            8880
        },
        {
            0x88,
            9120
        },
        {
            0x90,
            9600
        },
        {
            0x98,
            10080
        },
        {
            0xA0,
            10560
        },
        {
            0xA8,
            10920
        },
        {
            0xAC,
            11160
        },
        {
            0xB4,
            11280
        },
        {
            0xB8,
            11400
        },
        {
            0xBC,
            11520
        },
        {
            0xC6,
            11760
        },
        {
            0xCC,
            12000
        }
    };
    /** The VCF sustain value to the sustain level. */
    private static final double [] [] VCF_SUSTAIN_LEVEL              =
    {
        {
            0x00,
            0
        },
        {
            0x05,
            0.008
        },
        {
            0x0A,
            0.021
        },
        {
            0x0C,
            0.031
        },
        {
            0x0E,
            0.043
        },
        {
            0x10,
            0.066
        },
        {
            0x11,
            0.079
        },
        {
            0x12,
            0.092
        },
        {
            0x13,
            0.11
        },
        {
            0x14,
            0.132
        },
        {
            0x15,
            0.157
        },
        {
            0x17,
            0.235
        },
        {
            0x19,
            0.334
        },
        {
            0x1A,
            0.396
        },
        {
            0x1C,
            0.595
        },
        {
            0x1E,
            0.84
        },
        {
            0x1F,
            1
        }
    };
    /** The VCA sustain value to the attenuation of the sustain in dB. */
    private static final double [] [] VCA_SUSTAIN_DB                 =
    {
        {
            0x47,
            138
        },
        {
            0x5F,
            132
        },
        {
            0x67,
            126
        },
        {
            0x77,
            120
        },
        {
            0x7F,
            114
        },
        {
            0x8F,
            102
        },
        {
            0x97,
            90
        },
        {
            0x9F,
            81
        },
        {
            0xA7,
            74
        },
        {
            0xAF,
            67
        },
        {
            0xB7,
            53
        },
        {
            0xBF,
            45
        },
        {
            0xC7,
            38
        },
        {
            0xCF,
            33
        },
        {
            0xD7,
            28
        },
        {
            0xDF,
            20
        },
        {
            0xE7,
            15
        },
        {
            0xEF,
            10
        },
        {
            0xF7,
            5
        },
        {
            0xFF,
            0
        }
    };
    /** The LFO to pitch table index to cents. */
    private static final double [] [] LFO_PITCH_CENTS                =
    {
        {
            0,
            0
        },
        {
            1,
            13
        },
        {
            2,
            20
        },
        {
            3,
            26
        },
        {
            4,
            29
        },
        {
            5,
            35
        },
        {
            6,
            39
        },
        {
            7,
            41
        },
        {
            8,
            45
        },
        {
            15,
            63
        }
    };
    /** The LFO to filter table index to cents. */
    private static final double [] [] LFO_FILTER_CENTS               =
    {
        {
            0,
            0
        },
        {
            1,
            340
        },
        {
            2,
            544
        },
        {
            3,
            680
        },
        {
            4,
            782
        },
        {
            6,
            1020
        },
        {
            9,
            1292
        },
        {
            11,
            1428
        },
        {
            12,
            1496
        },
        {
            15,
            1700
        }
    };
    /** The LFO to level table index to dB. */
    private static final double [] [] LFO_LEVEL_DB                   =
    {
        {
            0,
            0
        },
        {
            1,
            1.6
        },
        {
            2,
            2.5
        },
        {
            3,
            3.2
        },
        {
            4,
            3.6
        },
        {
            5,
            4.3
        },
        {
            6,
            4.8
        },
        {
            7,
            5.1
        },
        {
            9,
            6.0
        },
        {
            15,
            8.0
        }
    };
    /**
     * The time of a VCF envelope stage for the time its counter takes on the VCA: the filter
     * envelope drives the cutoff through the exponential response of the filter, which EMXP
     * accounts for with this curve.
     */
    private static final double [] [] VCF_TIME                       =
    {
        {
            0.01,
            0.01
        },
        {
            0.02,
            0.02
        },
        {
            0.03,
            0.05
        },
        {
            0.04,
            0.09
        },
        {
            0.05,
            0.17
        },
        {
            0.061,
            0.25
        },
        {
            0.082,
            0.32
        },
        {
            0.102,
            0.45
        },
        {
            0.121,
            0.55
        },
        {
            0.15,
            0.65
        },
        {
            0.182,
            0.84
        },
        {
            0.212,
            0.93
        },
        {
            0.283,
            1.05
        },
        {
            0.319,
            1.15
        },
        {
            0.425,
            1.28
        },
        {
            0.51,
            1.45
        },
        {
            0.637,
            1.65
        },
        {
            0.85,
            1.8
        },
        {
            1.02,
            2.0
        },
        {
            1.27,
            2.2
        },
        {
            1.7,
            2.5
        },
        {
            1.91,
            2.8
        },
        {
            2.55,
            3.2
        },
        {
            3.4,
            3.6
        },
        {
            3.83,
            4.2
        },
        {
            5.1,
            5.1
        },
        {
            6.38,
            6.4
        },
        {
            7.65,
            8.2
        },
        {
            10.2,
            10.2
        },
        {
            15.3,
            15.3
        }
    };
    /**
     * The counters (passes, increment) of the envelope stage times which the factory library uses,
     * from an instant attack up to 15.3 seconds. The attack stages of all 3,624 voices use only
     * these pairs, the decay and release stages the same ones with 256 less the increment as their
     * low value (from the second pair on), the hold (255 / 0) aside. The time of a pair is 2.55
     * seconds times the passes divided by the increment.
     */
    private static final int [] []    ENVELOPE_STEPS                 =
    {
        {
            0,
            0
        },
        {
            1,
            255
        },
        {
            1,
            127
        },
        {
            1,
            85
        },
        {
            1,
            63
        },
        {
            1,
            51
        },
        {
            1,
            42
        },
        {
            1,
            31
        },
        {
            1,
            25
        },
        {
            1,
            21
        },
        {
            1,
            17
        },
        {
            1,
            14
        },
        {
            1,
            12
        },
        {
            1,
            9
        },
        {
            1,
            8
        },
        {
            1,
            6
        },
        {
            1,
            5
        },
        {
            1,
            4
        },
        {
            1,
            3
        },
        {
            2,
            5
        },
        {
            1,
            2
        },
        {
            2,
            3
        },
        {
            3,
            4
        },
        {
            1,
            1
        },
        {
            4,
            3
        },
        {
            3,
            2
        },
        {
            2,
            1
        },
        {
            5,
            2
        },
        {
            3,
            1
        },
        {
            4,
            1
        },
        {
            5,
            1
        },
        {
            6,
            1
        }
    };


    /**
     * Private constructor since this is a utility class.
     */
    private Emulator2VoiceSettings ()
    {
        // Intentionally empty
    }


    /**
     * Apply the settings of a voice record to a zone.
     *
     * @param zone The zone
     * @param voiceRecord The 256 bytes of the voice record
     * @param modWheelDestination The real-time destination which the right wheel (the modulation
     *            wheel) of the preset controls, 0 for none
     */
    static void apply (final ISampleZone zone, final byte [] voiceRecord, final int modWheelDestination)
    {
        // Tuning
        zone.setTuning (voiceRecord[FINE_TUNE] * FINE_TUNE_CENTS / 100.0);

        // Level and velocity to level: entry 0 of the level table is the level at the highest
        // velocity, the last entry the level at the lowest one
        final int level = voiceRecord[LEVEL_TABLE] & 0xFF;
        zone.setGain (-lookup (ATTENUATION_DB, level));
        final double velocityToLevel = lookup (VELOCITY_LEVEL_DB, level - (double) (voiceRecord[LEVEL_TABLE + TABLE_LAST_ENTRY] & 0xFF));
        zone.getAmplitudeVelocityModulator ().setDepth (Math.clamp (velocityToLevel / MAX_LEVEL_DEPTH_DB, -1, 1));

        // VCA envelope
        final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        amplitudeEnvelope.setAttackTime (attackTime (voiceRecord[VCA_ATTACK_HIGH] & 0xFF, voiceRecord[VCA_ATTACK_LOW] & 0xFF));
        amplitudeEnvelope.setDecayTime (decayTime (voiceRecord[VCA_DECAY_HIGH] & 0xFF, voiceRecord[VCA_DECAY_LOW] & 0xFF));
        amplitudeEnvelope.setSustainLevel (Math.clamp (1 - lookup (VCA_SUSTAIN_DB, voiceRecord[VCA_SUSTAIN] & 0xFF) / 100.0, 0, 1));
        amplitudeEnvelope.setReleaseTime (decayTime (voiceRecord[VCA_RELEASE_HIGH] & 0xFF, voiceRecord[VCA_RELEASE_LOW] & 0xFF));
        amplitudeEnvelope.setTimeVelocityTracking (((voiceRecord[VELOCITY_TO_ATTACK] & 0xFF) >> 4) / 15.0);

        // LFO: one triangle LFO which the voice routes to the pitch, the filter and the level
        final int flags = voiceRecord[FLAGS] & 0xFF;
        final double lfoRate = lfoRate (voiceRecord[LFO_RATE] & 0xFF);
        final double lfoDelay = Math.max (0, (voiceRecord[LFO_DELAY] & 0xFF) - 1) / 100.0;
        final double lfoToPitch = lookup (LFO_PITCH_CENTS, lfoTableIndex (voiceRecord, LFO_TO_PITCH));
        final double pitchModWheel = getModWheelDepth (LFO_PITCH_CENTS, lfoToPitch, flags, modWheelDestination, Emulator2Constants.REALTIME_LFO_TO_PITCH);
        if (lfoToPitch > 0 || pitchModWheel > 0)
        {
            final ILfoModulator modulator = zone.getPitchLfoModulator ();
            modulator.setDepth (lfoToPitch / IEnvelope.MAX_ENVELOPE_DEPTH);
            modulator.getDepthModWheelModulator ().setDepth (pitchModWheel / IEnvelope.MAX_ENVELOPE_DEPTH);
            setLfo (modulator.getSource (), lfoRate, lfoDelay);
        }
        final double lfoToLevel = lookup (LFO_LEVEL_DB, lfoTableIndex (voiceRecord, LFO_TO_LEVEL));
        final double levelModWheel = getModWheelDepth (LFO_LEVEL_DB, lfoToLevel, flags, modWheelDestination, Emulator2Constants.REALTIME_LFO_TO_LEVEL);
        if (lfoToLevel > 0 || levelModWheel > 0)
        {
            final ILfoModulator modulator = zone.getAmplitudeLfoModulator ();
            modulator.setDepth (lfoToLevel / ILfoModulator.MAX_VOLUME_DEPTH);
            modulator.getDepthModWheelModulator ().setDepth (levelModWheel / ILfoModulator.MAX_VOLUME_DEPTH);
            setLfo (modulator.getSource (), lfoRate, lfoDelay);
        }

        // Filter: a 4-pole low-pass, whose cutoff table holds the cutoff at the highest velocity
        // in its first entry and the cutoff at the lowest one in its last
        final int cutoff = voiceRecord[CUTOFF_TABLE] & 0xFF;
        final double velocityToCutoff = VELOCITY_CUTOFF_CENTS_PER_UNIT * (cutoff - (voiceRecord[CUTOFF_TABLE + TABLE_LAST_ENTRY] & 0xFF));
        final int amountValue = voiceRecord[ENVELOPE_AMOUNT] & 0xFF;
        double envelopeAmount = amountValue == ENVELOPE_AMOUNT_NONE ? 0 : lookup (ENVELOPE_AMOUNT_CENTS, amountValue);
        if ((voiceRecord[FLAGS] & FLAG_NEGATIVE_ENVELOPE) != 0)
            envelopeAmount = -envelopeAmount;
        final double lfoToFilter = lookup (LFO_FILTER_CENTS, lfoTableIndex (voiceRecord, LFO_TO_FILTER));
        final double filterModWheel = getModWheelDepth (LFO_FILTER_CENTS, lfoToFilter, flags, modWheelDestination, Emulator2Constants.REALTIME_LFO_TO_FILTER);
        // An open filter stays out of the way, as it does in the SoundFont reader: the envelope,
        // the velocity and the LFO could only close it from there
        if (cutoff >= CUTOFF_OPEN)
            return;

        final int q = voiceRecord[Q_TABLE] & 0xFF;
        final double resonance = q < Q_NONE ? 0 : lookup (RESONANCE_DB, q);
        final IFilter filter = new DefaultFilter (FilterType.LOW_PASS, 4, lookup (CUTOFF_HZ, cutoff) * Math.pow (2, -velocityToCutoff / 1200.0), resonance / IFilter.MAX_RESONANCE);
        filter.setCutoffKeyTracking (Math.min (1, ((voiceRecord[KEY_TRACKING] & 0xFF) >> 4) / 8.0));
        filter.getCutoffVelocityModulator ().setDepth (Math.clamp (velocityToCutoff / IFilter.MAX_VELOCITY_CUTOFF_DEPTH, -1, 1));
        final IEnvelopeModulator envelopeModulator = filter.getCutoffEnvelopeModulator ();
        envelopeModulator.setDepth (envelopeAmount / IEnvelope.MAX_ENVELOPE_DEPTH);
        if (envelopeAmount != 0)
        {
            final IEnvelope filterEnvelope = envelopeModulator.getSource ();
            filterEnvelope.setAttackTime (vcfTime (attackTime (voiceRecord[VCF_ATTACK_HIGH] & 0xFF, voiceRecord[VCF_ATTACK_LOW] & 0xFF)));
            filterEnvelope.setDecayTime (vcfTime (decayTime (voiceRecord[VCF_DECAY_HIGH] & 0xFF, voiceRecord[VCF_DECAY_LOW] & 0xFF)));
            filterEnvelope.setSustainLevel (lookup (VCF_SUSTAIN_LEVEL, Math.min (voiceRecord[VCF_SUSTAIN] & 0xFF, 0x1F)));
            filterEnvelope.setReleaseTime (vcfTime (decayTime (voiceRecord[VCF_RELEASE_HIGH] & 0xFF, voiceRecord[VCF_RELEASE_LOW] & 0xFF)));
            // The low nibble holds the velocity to VCF attack amount, as the high one the amount
            // on the VCA attack: on all 199 factory voices whose VCF attack table varies with the
            // velocity it is set, on the 3,646 others it is 0
            filterEnvelope.setTimeVelocityTracking ((voiceRecord[VELOCITY_TO_ATTACK] & 0x0F) / 15.0);
        }
        if (lfoToFilter > 0 || filterModWheel > 0)
        {
            final ILfoModulator modulator = filter.getCutoffLfoModulator ();
            modulator.setDepth (lfoToFilter / IEnvelope.MAX_ENVELOPE_DEPTH);
            modulator.getDepthModWheelModulator ().setDepth (filterModWheel / IEnvelope.MAX_ENVELOPE_DEPTH);
            setLfo (modulator.getSource (), lfoRate, lfoDelay);
        }
        zone.setFilter (filter);
    }


    /**
     * Get the depth which the modulation wheel dials into an LFO routing of a voice. The wheel
     * controls the routing if the preset assigns the right wheel to it, the voice does not exempt
     * itself from it and the voice has no amount of its own: the operations manual states that the
     * amount of the voice has priority over the wheel. When it is fully up, the wheel reaches the
     * largest amount, which is not documented and therefore an assumption.
     *
     * @param table The depth table of the routing
     * @param amount The amount of the voice, in the unit of the table
     * @param flags The flags of the voice which enable the real-time control destinations
     * @param modWheelDestination The real-time destination which the right wheel controls
     * @param destination The real-time destination of the routing
     * @return The depth with the wheel fully up in the unit of the table, 0 if the wheel does not
     *         control the routing
     */
    private static double getModWheelDepth (final double [] [] table, final double amount, final int flags, final int modWheelDestination, final int destination)
    {
        if (amount > 0 || modWheelDestination != destination || (flags & getRealtimeEnableFlag (destination)) == 0)
            return 0;
        return table[table.length - 1][1];
    }


    /**
     * Get the flag of the voice flags which enables a real-time control destination for the voice.
     *
     * @param destination The 1-based real-time destination, e.g. REALTIME_LFO_TO_PITCH
     * @return The flag
     */
    static int getRealtimeEnableFlag (final int destination)
    {
        return 1 << (destination - 1);
    }


    /**
     * The rate of the LFO.
     *
     * @param value The rate byte
     * @return The rate in Hertz
     */
    private static double lfoRate (final int value)
    {
        return 0.0669 * Math.pow (2, value / 15.67);
    }


    /**
     * Set up the LFO of a modulator.
     *
     * @param lfo The LFO
     * @param rate The rate in Hertz
     * @param delay The delay in seconds
     */
    private static void setLfo (final ILfo lfo, final double rate, final double delay)
    {
        lfo.setWaveform (LfoWaveform.TRIANGLE);
        lfo.setRate (rate);
        lfo.setDelay (delay);
    }


    /**
     * The index into a LFO depth table, which the record holds as a pointer: the page above the
     * table page counts 4 entries.
     *
     * @param voiceRecord The voice record
     * @param offset The position of the pointer
     * @return The index, 0 if the pointer does not point into the tables
     */
    private static int lfoTableIndex (final byte [] voiceRecord, final int offset)
    {
        final int page = voiceRecord[offset + 1] & 0xFF;
        if (page < LFO_TABLE_PAGE)
            return 0;
        return (page - LFO_TABLE_PAGE) * 4 + (voiceRecord[offset] & 0xFF);
    }


    /**
     * The time of an attack stage: the counter increments a 255 step ramp by the low value every 10
     * ms, the high value times.
     *
     * @param high The number of passes
     * @param low The increment
     * @return The time in seconds, 0 for an instant attack
     */
    private static double attackTime (final int high, final int low)
    {
        return low == 0 ? 0 : COUNTER_PASS * high / low;
    }


    /**
     * The time of a decay or release stage: the counter decrements by 256 less the low value every
     * 10 ms, the high value passes of 255 steps.
     *
     * @param high The number of passes
     * @param low The negative increment
     * @return The time in seconds
     */
    private static double decayTime (final int high, final int low)
    {
        // The counters 255 / 0 hold the level: no decay, or a release which never ends
        if (low == 0)
            return high == 0xFF ? HOLD_TIME : 0;
        return COUNTER_PASS * high / (256 - low);
    }


    /**
     * The time of a filter envelope stage.
     *
     * @param counterTime The time the counter takes on the VCA
     * @return The time in seconds
     */
    private static double vcfTime (final double counterTime)
    {
        if (counterTime <= 0)
            return 0;
        final double [] [] table = VCF_TIME;
        if (counterTime <= table[0][0])
            return table[0][1] * counterTime / table[0][0];
        for (int i = 1; i < table.length; i++)
            if (counterTime <= table[i][0])
            {
                // Interpolate on the logarithmic scales of both axes
                final double t = Math.log (counterTime / table[i - 1][0]) / Math.log (table[i][0] / table[i - 1][0]);
                return table[i - 1][1] * Math.pow (table[i][1] / table[i - 1][1], t);
            }
        return counterTime;
    }


    /**
     * Look up a value in a table of (key, value) pairs which is sorted by the key, interpolating
     * between the keys and clamping to the ends.
     *
     * @param table The table
     * @param key The key
     * @return The value
     */
    private static double lookup (final double [] [] table, final double key)
    {
        if (key <= table[0][0])
            return table[0][1];
        for (int i = 1; i < table.length; i++)
            if (key <= table[i][0])
            {
                final double t = (key - table[i - 1][0]) / (table[i][0] - table[i - 1][0]);
                return table[i - 1][1] + t * (table[i][1] - table[i - 1][1]);
            }
        return table[table.length - 1][1];
    }


    /**
     * Get the level table value of an attenuation, the inverse of the lookup which apply uses.
     *
     * @param attenuationDb The attenuation in decibels, 0 or more
     * @return The value of the level table
     */
    static int attenuationValue (final double attenuationDb)
    {
        return inverseLookup (ATTENUATION_DB, attenuationDb);
    }


    /**
     * Get the difference between the first and the last level table entry which stands for a
     * velocity range, the inverse of the lookup which apply uses.
     *
     * @param rangeDb The velocity range in decibels, 0 or more
     * @return The difference of the table entries
     */
    static int velocityLevelRange (final double rangeDb)
    {
        return inverseLookup (VELOCITY_LEVEL_DB, rangeDb);
    }


    /**
     * Get the value of the LFO rate which comes closest to a rate, the inverse of lfoRate.
     *
     * @param hertz The rate in Hertz
     * @return The value of the rate byte
     */
    static int lfoRateValue (final double hertz)
    {
        return Math.clamp (Math.round (15.67 * Math.log (hertz / 0.0669) / Math.log (2)), 0, 255);
    }


    /**
     * Get the value of the LFO delay which comes closest to a delay: 10 ms steps, less one.
     *
     * @param seconds The delay in seconds
     * @return The value of the delay byte
     */
    static int lfoDelayValue (final double seconds)
    {
        return Math.clamp (Math.round (Math.max (0, seconds) * 100.0) + 1, 1, 255);
    }


    /**
     * Get the index into the LFO to pitch depth table which comes closest to a depth.
     *
     * @param cents The depth in cents
     * @return The index
     */
    static int lfoPitchIndex (final double cents)
    {
        return inverseLookup (LFO_PITCH_CENTS, cents);
    }


    /**
     * Get the index into the LFO to filter depth table which comes closest to a depth.
     *
     * @param cents The depth in cents
     * @return The index
     */
    static int lfoFilterIndex (final double cents)
    {
        return inverseLookup (LFO_FILTER_CENTS, cents);
    }


    /**
     * Get the index into the LFO to level depth table which comes closest to a depth.
     *
     * @param decibels The depth in decibels
     * @return The index
     */
    static int lfoLevelIndex (final double decibels)
    {
        return inverseLookup (LFO_LEVEL_DB, decibels);
    }


    /**
     * Write the pointer into an LFO depth table, the inverse of lfoTableIndex: the low byte holds
     * the index modulo 4, the high byte the page of the table which holds 4 entries each.
     *
     * @param data The data which holds the voice record
     * @param offset The position of the pointer in the data
     * @param index The index into the table
     */
    static void writeLfoTableIndex (final byte [] data, final int offset, final int index)
    {
        data[offset] = (byte) (index % 4);
        data[offset + 1] = (byte) (LFO_TABLE_PAGE + index / 4);
    }


    /**
     * Write the envelopes and the filter of a zone into the settings of a voice record, the inverse
     * of apply: the VCA envelope with its velocity to attack, the cutoff, Q and keyboard tracking
     * of the filter with its velocity to cutoff, and the filter envelope with its amount, its
     * direction, its stages and its velocity to attack. Settings which the zone does not set keep
     * the values of the record, which holds the template voice.
     *
     * @param zone The zone
     * @param voiceRecord The 256 bytes of the voice record
     */
    static void writeEnvelopesAndFilter (final ISampleZone zone, final byte [] voiceRecord)
    {
        // VCA envelope: the sampler has no delay and no hold stage
        final IEnvelope amplitudeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        final int velocityToVcaAttack = toNibble (amplitudeEnvelope.getTimeVelocityTracking () * 15);
        writeAttack (voiceRecord, VCA_ATTACK_HIGH, VCA_ATTACK_LOW, amplitudeEnvelope.getAttackTime (), velocityToVcaAttack);
        writeDecay (voiceRecord, VCA_DECAY_HIGH, VCA_DECAY_LOW, amplitudeEnvelope.getDecayTime ());
        final double sustain = amplitudeEnvelope.getSustainLevel ();
        if (sustain >= 0)
        {
            // The inverse of the lookup of apply, which takes the sustain level from the
            // attenuation in hundreds of the full level; no sustain silences the voice
            final int sustainValue = sustain <= 0 ? VCA_SUSTAIN_OFF : Math.clamp (inverseLookup (VCA_SUSTAIN_DB, (1 - Math.min (1, sustain)) * 100.0), 0, 255);
            voiceRecord[VCA_SUSTAIN] = (byte) sustainValue;
            for (final int offset: VCA_SUSTAIN_COPIES)
                voiceRecord[offset] = (byte) sustainValue;
        }
        writeDecay (voiceRecord, VCA_RELEASE_HIGH, VCA_RELEASE_LOW, amplitudeEnvelope.getReleaseTime ());

        final int velocityToVcfAttack = writeFilter (zone.getFilter (), voiceRecord);
        voiceRecord[VELOCITY_TO_ATTACK] = (byte) (velocityToVcaAttack << 4 | velocityToVcfAttack);
    }


    /**
     * Write the filter of a zone into the settings of a voice record. The sampler has one 4-pole
     * low-pass filter, other filter types are not written and the filter stays open.
     *
     * @param optFilter The filter of the zone, if any
     * @param voiceRecord The 256 bytes of the voice record
     * @return The velocity to VCF attack amount (0-15)
     */
    private static int writeFilter (final Optional<IFilter> optFilter, final byte [] voiceRecord)
    {
        if (optFilter.isEmpty () || optFilter.get ().getType () != FilterType.LOW_PASS)
            return 0;
        final IFilter filter = optFilter.get ();
        // The cutoff at the highest velocity, the one of the model is at the lowest velocity
        final double velocityToCutoff = filter.getCutoffVelocityModulator ().getDepth () * IFilter.MAX_VELOCITY_CUTOFF_DEPTH;
        final int softCutoff = inverseLookup (CUTOFF_HZ, filter.getCutoff ());
        final int hardCutoff = inverseLookup (CUTOFF_HZ, filter.getCutoff () * Math.pow (2, velocityToCutoff / 1200.0));
        if (softCutoff >= CUTOFF_OPEN && hardCutoff >= CUTOFF_OPEN)
            return 0;
        final int cutoff = Math.min (hardCutoff, CUTOFF_OPEN - 1);

        // The cutoff table runs from the cutoff at the highest velocity down to the one at the
        // lowest velocity, linearly as for the level table; a positive depth opens the filter the
        // harder the key is played
        final int lowestCutoff = Math.clamp (Math.round (cutoff - velocityToCutoff / VELOCITY_CUTOFF_CENTS_PER_UNIT), 0, CUTOFF_FULLY_OPEN);
        final double resonance = filter.getResonance () * IFilter.MAX_RESONANCE;
        final int q = resonance < RESONANCE_DB[0][1] ? Q_OFF : Math.clamp (inverseLookup (RESONANCE_DB, resonance), Q_NONE, 255);
        for (int i = 0; i <= TABLE_LAST_ENTRY; i++)
        {
            voiceRecord[CUTOFF_TABLE + i] = (byte) Math.round (cutoff + (lowestCutoff - cutoff) * i / (double) TABLE_LAST_ENTRY);
            voiceRecord[Q_TABLE + i] = (byte) q;
        }
        final int keyTracking = toNibble (filter.getCutoffKeyTracking () * 8);
        voiceRecord[KEY_TRACKING] = (byte) (keyTracking << 4 | voiceRecord[KEY_TRACKING] & 0x0F);

        // The filter envelope: its amount has no sign, the top bit of the flags inverts it
        final IEnvelopeModulator envelopeModulator = filter.getCutoffEnvelopeModulator ();
        final double envelopeAmount = envelopeModulator.getDepth () * IEnvelope.MAX_ENVELOPE_DEPTH;
        if (envelopeAmount < 0)
            voiceRecord[FLAGS] |= (byte) FLAG_NEGATIVE_ENVELOPE;
        else
            voiceRecord[FLAGS] &= (byte) ~FLAG_NEGATIVE_ENVELOPE;
        final int amount = Math.abs (envelopeAmount) < ENVELOPE_AMOUNT_CENTS[0][1] / 2 ? ENVELOPE_AMOUNT_NONE : inverseLookup (ENVELOPE_AMOUNT_CENTS, Math.abs (envelopeAmount));
        voiceRecord[ENVELOPE_AMOUNT] = (byte) amount;
        voiceRecord[ENVELOPE_AMOUNT_COPY] = (byte) amount;
        if (amount == ENVELOPE_AMOUNT_NONE)
            return 0;

        final IEnvelope filterEnvelope = envelopeModulator.getSource ();
        final int velocityToVcfAttack = toNibble (filterEnvelope.getTimeVelocityTracking () * 15);
        writeAttack (voiceRecord, VCF_ATTACK_HIGH, VCF_ATTACK_LOW, vcfCounterTime (filterEnvelope.getAttackTime ()), velocityToVcfAttack);
        writeDecay (voiceRecord, VCF_DECAY_HIGH, VCF_DECAY_LOW, vcfCounterTime (filterEnvelope.getDecayTime ()));
        writeDecay (voiceRecord, VCF_RELEASE_HIGH, VCF_RELEASE_LOW, vcfCounterTime (filterEnvelope.getReleaseTime ()));

        // The sustain value and the sustain level in the unit of the amount which the stages use.
        // How the sampler relates the two is not decoded: the factory voices do not follow one
        // law, so the level is set proportionally to the amount, which is exact for no and for a
        // full sustain. An envelope without a sustain level holds the full amount
        final double sustain = filterEnvelope.getSustainLevel () < 0 ? 1 : Math.min (1, filterEnvelope.getSustainLevel ());
        voiceRecord[VCF_SUSTAIN] = (byte) (sustain >= 1 ? VCF_SUSTAIN_FULL : Math.clamp (inverseLookup (VCF_SUSTAIN_LEVEL, sustain), 0, VCF_SUSTAIN_FULL - 1));
        final int sustainTarget = (int) Math.round (sustain * amount);
        for (final int offset: VCF_SUSTAIN_TARGETS)
            voiceRecord[offset] = (byte) sustainTarget;
        return velocityToVcfAttack;
    }


    /**
     * Write the velocity table of an attack stage: entry 0 holds the attack at the highest
     * velocity, the other entries get longer by the velocity to attack amount, which adds one step
     * of the envelope times over the table per unit (amount 15 adds one step per entry). The tables
     * of the factory voices follow this within one step.
     *
     * @param voiceRecord The 256 bytes of the voice record
     * @param highOffset The position of the 16 pass counters
     * @param lowOffset The position of the 16 increments
     * @param seconds The attack time in seconds, negative if not set
     * @param velocityAmount The velocity to attack amount (0-15)
     */
    private static void writeAttack (final byte [] voiceRecord, final int highOffset, final int lowOffset, final double seconds, final int velocityAmount)
    {
        if (seconds < 0 && velocityAmount == 0)
            return;
        final int base = getEnvelopeStep (Math.max (0, seconds), true);
        for (int i = 0; i <= TABLE_LAST_ENTRY; i++)
        {
            final int step = Math.min (base + Math.round (velocityAmount * i / (float) TABLE_LAST_ENTRY), ENVELOPE_STEPS.length - 1);
            voiceRecord[highOffset + i] = (byte) ENVELOPE_STEPS[step][0];
            voiceRecord[lowOffset + i] = (byte) ENVELOPE_STEPS[step][1];
        }
    }


    /**
     * Write the counters of a decay or release stage. The pass counter is stored twice, as the
     * factory voices do.
     *
     * @param voiceRecord The 256 bytes of the voice record
     * @param highOffset The position of the pass counter
     * @param lowOffset The position of the negative increment
     * @param seconds The time in seconds, negative if not set
     */
    private static void writeDecay (final byte [] voiceRecord, final int highOffset, final int lowOffset, final double seconds)
    {
        if (seconds < 0)
            return;
        final int passes;
        final int low;
        if (seconds >= HOLD_TIME)
        {
            passes = 0xFF;
            low = 0;
        }
        else
        {
            final int step = getEnvelopeStep (seconds, false);
            passes = ENVELOPE_STEPS[step][0];
            low = 256 - ENVELOPE_STEPS[step][1];
        }
        voiceRecord[highOffset] = (byte) passes;
        voiceRecord[highOffset + 1] = (byte) passes;
        voiceRecord[lowOffset] = (byte) low;
    }


    /**
     * Get the envelope step whose time comes closest to a time, compared on a logarithmic scale.
     *
     * @param seconds The time in seconds
     * @param allowInstant True to allow the instant step (only attacks have one)
     * @return The index into ENVELOPE_STEPS
     */
    private static int getEnvelopeStep (final double seconds, final boolean allowInstant)
    {
        final double shortest = COUNTER_PASS * ENVELOPE_STEPS[1][0] / ENVELOPE_STEPS[1][1];
        if (seconds < shortest / 2)
            return allowInstant ? 0 : 1;
        int best = 1;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 1; i < ENVELOPE_STEPS.length; i++)
        {
            final double distance = Math.abs (Math.log (seconds / (COUNTER_PASS * ENVELOPE_STEPS[i][0] / ENVELOPE_STEPS[i][1])));
            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }


    /**
     * The time a counter takes on the VCA for the time of a filter envelope stage, the inverse of
     * vcfTime.
     *
     * @param filterTime The time of the filter envelope stage in seconds, negative if not set
     * @return The time of the counter in seconds, negative if not set
     */
    private static double vcfCounterTime (final double filterTime)
    {
        if (filterTime <= 0)
            return filterTime;
        final double [] [] table = VCF_TIME;
        if (filterTime <= table[0][1])
            return table[0][0] * filterTime / table[0][1];
        for (int i = 1; i < table.length; i++)
            if (filterTime <= table[i][1])
            {
                // Interpolate on the logarithmic scales of both axes
                final double t = Math.log (filterTime / table[i - 1][1]) / Math.log (table[i][1] / table[i - 1][1]);
                return table[i - 1][0] * Math.pow (table[i][0] / table[i - 1][0], t);
            }
        return filterTime;
    }


    /**
     * Round a value to a nibble.
     *
     * @param value The value
     * @return The value rounded and clamped to the range of [0..15]
     */
    private static int toNibble (final double value)
    {
        return Math.clamp (Math.round (value), 0, 15);
    }


    /**
     * Look up the key of a value in a table of (key, value) pairs whose values change monotonically
     * with the keys, interpolating between the values and clamping to the ends.
     *
     * @param table The table
     * @param value The value
     * @return The key, rounded to an integer
     */
    private static int inverseLookup (final double [] [] table, final double value)
    {
        final boolean ascending = table[table.length - 1][1] >= table[0][1];
        if (ascending ? value <= table[0][1] : value >= table[0][1])
            return (int) Math.round (table[0][0]);
        for (int i = 1; i < table.length; i++)
            if (ascending ? value <= table[i][1] : value >= table[i][1])
            {
                final double t = (value - table[i - 1][1]) / (table[i][1] - table[i - 1][1]);
                return (int) Math.round (table[i - 1][0] + t * (table[i][0] - table[i - 1][0]));
            }
        return (int) Math.round (table[table.length - 1][0]);
    }
}
