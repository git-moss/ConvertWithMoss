// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.akp.riff;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.FilterType;
import de.mossgrabers.convertwithmoss.exception.ParseException;
import de.mossgrabers.convertwithmoss.format.akai.akp.riff.AkpModulations.Slot;


/**
 * A key-group of a Z4/Z8/MPC4000 program. All settings which also exist on the S5000/S6000 are
 * converted to its scales, like the Z8 does it when it writes the S5000/S6000 chunks. Therefore,
 * both are converted to sample zones in the same way.
 *
 * @author Jürgen Moßgraber
 */
class AkpZ48Keygroup
{
    private static final int       NUMBER_OF_ZONES           = 4;
    private static final int       NUMBER_OF_TRIPLE_FILTERS  = 3;
    private static final int       LENGTH_NAME               = 32;

    private static final int       LENGTH_LOCATION           = 19;
    private static final int       LENGTH_LFO                = 15;
    private static final int       LENGTH_ENVELOPE           = 12;
    private static final int       LENGTH_FILTER             = 4;
    private static final int       LENGTH_ZONE               = 49;

    private static final int       SOURCE_MODWHEEL           = 1;
    private static final int       SOURCE_VELOCITY           = 5;
    private static final int       SOURCE_BIPOLAR_VELOCITY   = 6;
    private static final int       SOURCE_KEYBOARD           = 8;
    private static final int       SOURCE_LFO1               = 9;
    private static final int       SOURCE_LFO2               = 10;
    private static final int       SOURCE_AMP_ENV            = 11;
    private static final int       SOURCE_FILTER_ENV         = 12;
    private static final int       SOURCE_AUX_ENV            = 13;

    private static final int       DESTINATION_AMPLITUDE     = 1;
    private static final int       DESTINATION_PITCH         = 3;
    private static final int       DESTINATION_LFO1_DEPTH    = 5;
    private static final int       DESTINATION_LFO2_DEPTH    = 10;
    private static final int       DESTINATION_CUTOFF        = 14;
    /** The cutoff of the first TRIPLE filter, each one is followed by its resonance. */
    private static final int       DESTINATION_TRIPLE_CUTOFF = 16;
    private static final int       DESTINATION_AMP_ATTACK    = 22;
    private static final int       DESTINATION_AMP_DECAY     = 23;
    private static final int       DESTINATION_FILTER_RATE_1 = 25;
    private static final int       DESTINATION_FILTER_RATE_2 = 26;
    private static final int       DESTINATION_AUX_RATE_1    = 28;
    private static final int       DESTINATION_AUX_RATE_2    = 29;

    private static final int       FILTER_OFF                = 0;
    private static final int       FILTER_TRIPLE             = 35;
    /**
     * The 3 filters of TRIPLE have their own types, mapped to the matching normal ones: OFF, 2-POLE
     * LP, 1-POLE BP, 1-POLE HP, 2-POLE HP, NOTCH 1, EQ and EQ+. The EQs only boost a band and have
     * no counterpart.
     */
    private static final int []    TRIPLE_FILTER_TYPES       =
    {
        FILTER_OFF,
        1,
        6,
        11,
        13,
        21,
        FILTER_OFF,
        FILTER_OFF
    };

    /**
     * The modulation amounts of the S5000/S6000 are 1.5 times as large, e.g. 20 is converted to 30.
     * The exceptions are the depth of the filter envelope and the modulations of the envelopes and
     * of the depth of the LFOs. The modulations of the attack by the velocity have the opposite
     * sign.
     */
    private static final double    MODULATION_FACTOR         = 1.5;

    /** The settings of the LFO rate and the matching ones of the S5000/S6000. */
    private static final int [] [] LFO_RATES                 =
    {
        {
            0,
            6,
            10,
            20,
            37,
            44,
            49,
            51,
            54,
            56,
            58,
            100
        },
        {
            6,
            15,
            19,
            26,
            35,
            38,
            40,
            41,
            42,
            43,
            43,
            57
        }
    };

    // The amplitude envelope has other scales than the one of the S5000/S6000. The tables are
    // reduced to the values which are necessary to interpolate the others with a deviation of 1

    /** The settings of the amplitude attack and the matching ones of the S5000/S6000. */
    private static final int [] [] ATTACK_TIMES              =
    {
        {
            0,
            3,
            4,
            5,
            8,
            19,
            56,
            91,
            100
        },
        {
            0,
            7,
            14,
            30,
            40,
            53,
            74,
            91,
            100
        }
    };

    /** The settings of the amplitude decay and release and the matching ones of the S5000/S6000. */
    private static final int [] [] DECAY_TIMES               =
    {
        {
            0,
            2,
            4,
            7,
            20,
            93,
            100
        },
        {
            0,
            3,
            16,
            23,
            36,
            73,
            80
        }
    };

    /** The settings of the amplitude sustain and the matching ones of the S5000/S6000. */
    private static final int [] [] SUSTAIN_LEVELS            =
    {
        {
            0,
            11,
            22,
            26,
            44,
            53,
            56,
            62,
            70,
            76,
            81,
            97,
            100
        },
        {
            0,
            2,
            17,
            20,
            43,
            52,
            58,
            63,
            74,
            79,
            86,
            97,
            100
        }
    };

    private final int []           sources;
    private final int []           destinations;
    private final byte []          location;
    private final byte []          modulationDepths;
    private final byte [] []       lfos                      = new byte [2] [];
    private final byte []          ampEnvelope;
    private final byte []          filterEnvelope;
    private final byte []          auxEnvelope;
    private final byte []          filter;
    private final int              filterType;
    private final int              cutoffDestination;
    private final boolean          isTripleFilter;
    private final List<byte []>    zones                     = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param data The data of the key-group chunk
     * @param sources The modulation sources of the program
     * @param destinations The modulation destinations of the program
     * @throws ParseException Could not parse the key-group
     */
    AkpZ48Keygroup (final byte [] data, final int [] sources, final int [] destinations) throws ParseException
    {
        this.sources = sources;
        this.destinations = destinations;

        final Map<String, List<byte []>> subChunks = AkpZ48Program.readSubChunks (data);
        this.location = AkpZ48Program.getSubChunk (subChunks, "kloc", 0, LENGTH_LOCATION);
        this.modulationDepths = AkpZ48Program.getSubChunk (subChunks, "kmod", 0, AkpZ48Program.NUMBER_OF_MODULATIONS + 1);
        for (int i = 0; i < this.lfos.length; i++)
            this.lfos[i] = AkpZ48Program.getSubChunk (subChunks, "lfo ", i, LENGTH_LFO);
        this.ampEnvelope = AkpZ48Program.getSubChunk (subChunks, "env ", 0, LENGTH_ENVELOPE);
        this.filterEnvelope = AkpZ48Program.getSubChunk (subChunks, "env ", 1, LENGTH_ENVELOPE);
        this.auxEnvelope = AkpZ48Program.getSubChunk (subChunks, "env ", 2, LENGTH_ENVELOPE);

        // The filter is followed by the 3 filters which are only used if the type is TRIPLE. The
        // model supports only one filter, therefore the first one which can be converted is used
        byte [] activeFilter = AkpZ48Program.getSubChunk (subChunks, "filt", 0, LENGTH_FILTER);
        int activeFilterType = Byte.toUnsignedInt (activeFilter[0x01]);
        int activeCutoffDestination = DESTINATION_CUTOFF;
        this.isTripleFilter = activeFilterType == FILTER_TRIPLE;
        if (this.isTripleFilter)
        {
            activeFilterType = FILTER_OFF;
            for (int i = 0; i < NUMBER_OF_TRIPLE_FILTERS && activeFilterType == FILTER_OFF; i++)
            {
                activeFilter = AkpZ48Program.getSubChunk (subChunks, "filt", 1 + i, LENGTH_FILTER);
                final int tripleType = Byte.toUnsignedInt (activeFilter[0x01]);
                activeFilterType = tripleType < TRIPLE_FILTER_TYPES.length ? TRIPLE_FILTER_TYPES[tripleType] : FILTER_OFF;
                activeCutoffDestination = DESTINATION_TRIPLE_CUTOFF + 2 * i;
            }
        }
        this.filter = activeFilter;
        this.filterType = activeFilterType;
        this.cutoffDestination = activeCutoffDestination;

        for (int i = 0; i < NUMBER_OF_ZONES; i++)
        {
            final byte [] zone = AkpZ48Program.getSubChunk (subChunks, "zone", i, LENGTH_ZONE);
            if (zone[1] != 0)
                this.zones.add (zone);
        }
    }


    /**
     * Check if at least one zone of the key-group plays a sample.
     *
     * @return True if the key-group is used
     */
    boolean isUsed ()
    {
        return !this.zones.isEmpty ();
    }


    /**
     * Check if the filter type is TRIPLE.
     *
     * @return True if the filter type is TRIPLE
     */
    boolean isTripleFilter ()
    {
        return this.isTripleFilter;
    }


    /**
     * Create the sample zones.
     *
     * @param tuningChunk The tuning chunk of the program
     * @param s5000Keygroup The matching key-group of the S5000/S6000 chunks, missing for the
     *            key-groups above 99
     * @return One sample zone for each used zone
     */
    List<ISampleZone> createSampleZones (final AkpTuning tuningChunk, final Optional<AkpKeygroup> s5000Keygroup)
    {
        final AkpKeygroup keygroup = new AkpKeygroup ();

        final AkpKeygroupLocation keygroupLocation = keygroup.getLocation ();
        keygroupLocation.setLowNote (Byte.toUnsignedInt (this.location[0x06]));
        keygroupLocation.setHighNote (Byte.toUnsignedInt (this.location[0x07]));
        keygroupLocation.setMuteGroup (Byte.toUnsignedInt (this.location[0x08]));

        this.fillAmpEnvelope (keygroup.getAmpEnvelope (), s5000Keygroup.map (AkpKeygroup::getAmpEnvelope));
        this.fillFilterEnvelope (keygroup.getFilterEnvelope ());
        this.fillAuxEnvelope (keygroup.getAuxEnvelope ());

        // Both LFOs have the same settings, which are those of LFO 2 of the S5000/S6000. Each one
        // has its own modulation wheel amount, therefore the source of the LFO 2 depth is used by
        // both of them
        final AkpModulations modulations = new AkpModulations ();
        modulations.setSource (Slot.LFO2_DEPTH, AkpModulations.SOURCE_MODWHEEL);
        final AkpLfo lfo1 = this.createLfo (0, DESTINATION_LFO1_DEPTH);
        final AkpLfo lfo2 = this.createLfo (1, DESTINATION_LFO2_DEPTH);

        final AkpFilter keygroupFilter = keygroup.getFilter ();
        keygroupFilter.setCutoff (Byte.toUnsignedInt (this.filter[0x02]));
        keygroupFilter.setResonance (Byte.toUnsignedInt (this.filter[0x03]));

        // Only one envelope and one LFO can be converted for each destination
        keygroupLocation.setPitchMod1 (this.fillLfoModulation (modulations, Slot.PITCH_MOD_1, lfo1, DESTINATION_PITCH));
        keygroupLocation.setPitchMod2 (this.fillEnvelopeModulation (modulations, Slot.PITCH_MOD_2, DESTINATION_PITCH, true));
        keygroupLocation.setAmpMod (this.fillLfoModulation (modulations, Slot.AMP_MOD, lfo1, DESTINATION_AMPLITUDE));
        keygroupFilter.setModInput (0, this.fillLfoModulation (modulations, Slot.FILTER_MOD_1, lfo1, DESTINATION_CUTOFF));
        keygroupFilter.setModInput (1, this.fillEnvelopeModulation (modulations, Slot.FILTER_MOD_2, DESTINATION_CUTOFF, false));

        final AkpOutput output = new AkpOutput ();
        output.setVelocitySensitivity (Math.clamp (toS5000Amount (this.getVelocityDepth (DESTINATION_AMPLITUDE)), -100, 100));

        for (int i = 0; i < this.zones.size (); i++)
            fillZone (keygroup.getZones ().get (i), this.zones.get (i));

        // The depth is the number of cutoff steps. The key tracking was measured as about 10% with
        // a depth of 12, therefore 100 is assumed to be 100%
        final double keyTracking = Math.clamp (this.getCutoffDepth (SOURCE_KEYBOARD) / 100.0, -1, 1);
        final List<ISampleZone> sampleZones = keygroup.createSampleZones (modulations, tuningChunk, output, lfo1, lfo2, getFilterType (this.filterType), getFilterPoles (this.filterType), this.getCutoffDepth (SOURCE_BIPOLAR_VELOCITY), this.getCutoffDepth (SOURCE_VELOCITY), this.getCutoffDepth (SOURCE_MODWHEEL), keyTracking);

        // The tuning is in cents and the levels are in 0.1 dB, which is more exact than the
        // settings of the S5000/S6000. The level of the key-group does not exist there
        final double keygroupTuning = getSigned16 (this.location, 0x02) / 100.0;
        final double keygroupLevel = getSigned16 (this.location, 0x0C) / 10.0;
        for (int i = 0; i < sampleZones.size (); i++)
        {
            final ISampleZone sampleZone = sampleZones.get (i);
            final byte [] zone = this.zones.get (i);
            sampleZone.setTuning (sampleZone.getTuning () + keygroupTuning + getSigned16 (zone, 0x26) / 100.0);
            sampleZone.setGain (keygroupLevel + getSigned16 (zone, 0x2D) / 10.0);
        }
        return sampleZones;
    }


    /**
     * Fill a zone. The tuning and the level are not set.
     *
     * @param zone The zone to fill
     * @param data The data of the zone
     */
    private static void fillZone (final AkpZone zone, final byte [] data)
    {
        int length = 0;
        while (length < LENGTH_NAME && data[1 + length] != 0)
            length++;
        zone.setSampleName (new String (data, 1, length, StandardCharsets.ISO_8859_1).trim ());
        zone.setLowVelocity (Byte.toUnsignedInt (data[0x21]));
        zone.setHighVelocity (Byte.toUnsignedInt (data[0x22]));
        zone.setFilter (data[0x23]);
        zone.setPanning (data[0x24]);
        zone.setPlayback (switch (data[0x25])
        {
            case 1 -> AkpZone.PLAYBACK_ONE_SHOT;
            case 2 -> AkpZone.PLAYBACK_NO_LOOPING;
            case 3 -> AkpZone.PLAYBACK_LOOP_IN_RELEASE;
            default -> AkpZone.PLAYBACK_AS_SAMPLE_V2;
        });
        zone.setKeyboardTrack (data[0x30] != 0);
    }


    /**
     * Fill the amplitude envelope. Files which were created from a S5000/S6000 program can contain
     * settings in the scale of the S5000/S6000 instead, which cannot be detected. Therefore, the
     * settings of the S5000/S6000 key-group are used if it is present.
     *
     * @param envelope The envelope to fill
     * @param s5000Envelope The amplitude envelope of the matching S5000/S6000 key-group
     */
    private void fillAmpEnvelope (final AkpEnvelope envelope, final Optional<AkpEnvelope> s5000Envelope)
    {
        if (s5000Envelope.isPresent ())
        {
            final AkpEnvelope source = s5000Envelope.get ();
            envelope.setAttack (source.getAttack ());
            envelope.setDecay (source.getDecay ());
            envelope.setRelease (source.getRelease ());
            envelope.setSustain (source.getSustain ());
        }
        else
        {
            envelope.setAttack (interpolate (ATTACK_TIMES, Byte.toUnsignedInt (this.ampEnvelope[0x01])));
            envelope.setDecay (interpolate (DECAY_TIMES, Byte.toUnsignedInt (this.ampEnvelope[0x02])));
            envelope.setRelease (interpolate (DECAY_TIMES, Byte.toUnsignedInt (this.ampEnvelope[0x03])));
            envelope.setSustain (interpolate (SUSTAIN_LEVELS, Byte.toUnsignedInt (this.ampEnvelope[0x06])));
        }
        envelope.setVelocityToAttack (-this.getVelocityDepth (DESTINATION_AMP_ATTACK));
        envelope.setKeyscale (this.getDepth (SOURCE_KEYBOARD, DESTINATION_AMP_DECAY));
    }


    /**
     * Fill the filter envelope. Its times have the same scale as on the S5000/S6000.
     *
     * @param envelope The envelope to fill
     */
    private void fillFilterEnvelope (final AkpEnvelope envelope)
    {
        envelope.setAttack (Byte.toUnsignedInt (this.filterEnvelope[0x01]));
        envelope.setDecay (Byte.toUnsignedInt (this.filterEnvelope[0x02]));
        envelope.setRelease (Byte.toUnsignedInt (this.filterEnvelope[0x03]));
        envelope.setSustain (Byte.toUnsignedInt (this.filterEnvelope[0x06]));
        envelope.setDepth (this.getCutoffDepth (SOURCE_FILTER_ENV));
        envelope.setVelocityToAttack (-this.getVelocityDepth (DESTINATION_FILTER_RATE_1));
        envelope.setKeyscale (this.getDepth (SOURCE_KEYBOARD, DESTINATION_FILTER_RATE_2));
    }


    /**
     * Fill the auxiliary envelope. Its rates have the same scale as on the S5000/S6000.
     *
     * @param envelope The envelope to fill
     */
    private void fillAuxEnvelope (final AkpAuxEnvelope envelope)
    {
        for (int i = 0; i < 4; i++)
        {
            envelope.setRate (i, Byte.toUnsignedInt (this.auxEnvelope[0x01 + i]));
            envelope.setLevel (i, Byte.toUnsignedInt (this.auxEnvelope[0x05 + i]));
        }
        envelope.setVelocityToRate1 (-this.getVelocityDepth (DESTINATION_AUX_RATE_1));
        envelope.setKeyboardToRate2And4 (this.getDepth (SOURCE_KEYBOARD, DESTINATION_AUX_RATE_2));
    }


    /**
     * Create an LFO.
     *
     * @param index The index of the LFO
     * @param depthDestination The modulation destination of the depth of the LFO
     * @return The LFO
     */
    private AkpLfo createLfo (final int index, final int depthDestination)
    {
        final byte [] data = this.lfos[index];
        final AkpLfo lfo = new AkpLfo (false);
        lfo.setRate (interpolate (LFO_RATES, Byte.toUnsignedInt (data[0x01])));
        lfo.setDelay (Byte.toUnsignedInt (data[0x02]));
        lfo.setDepth (Byte.toUnsignedInt (data[0x03]));
        // The remaining ones are the user wave forms
        lfo.setWaveform (switch (data[0x04])
        {
            case 1 -> AkpLfo.SINE;
            case 2 -> AkpLfo.SQUARE;
            case 3 -> AkpLfo.SAW_UP;
            case 4 -> AkpLfo.SAW_DOWN;
            case 5 -> AkpLfo.RANDOM;
            default -> AkpLfo.TRIANGLE;
        });
        lfo.setRetrigger (data[0x0C] != 0);
        lfo.setDepthMod (this.getDepth (SOURCE_MODWHEEL, depthDestination));
        return lfo;
    }


    /**
     * Use the first LFO which modulates a destination as the source of a modulation slot.
     *
     * @param modulations The modulations in which to set the source
     * @param slot The modulation slot
     * @param lfo1 The first LFO
     * @param destination The modulation destination
     * @return The modulation amount, 0 if the destination is not modulated by an LFO
     */
    private int fillLfoModulation (final AkpModulations modulations, final Slot slot, final AkpLfo lfo1, final int destination)
    {
        final boolean isCutoff = destination == DESTINATION_CUTOFF;
        final int depth1 = isCutoff ? this.getCutoffDepth (SOURCE_LFO1) : this.getDepth (SOURCE_LFO1, destination);
        if (depth1 != 0 && (lfo1.getDepth () > 0 || lfo1.getDepthMod () != 0))
        {
            modulations.setSource (slot, AkpModulations.SOURCE_LFO1);
            return toS5000Amount (depth1);
        }
        modulations.setSource (slot, AkpModulations.SOURCE_LFO2);
        return toS5000Amount (isCutoff ? this.getCutoffDepth (SOURCE_LFO2) : this.getDepth (SOURCE_LFO2, destination));
    }


    /**
     * Use the first envelope which modulates a destination as the source of a modulation slot.
     *
     * @param modulations The modulations in which to set the source
     * @param slot The modulation slot
     * @param destination The modulation destination
     * @param useFilterEnvelope True to check the filter envelope as well
     * @return The modulation amount, 0 if the destination is not modulated by an envelope
     */
    private int fillEnvelopeModulation (final AkpModulations modulations, final Slot slot, final int destination, final boolean useFilterEnvelope)
    {
        final boolean isCutoff = destination == DESTINATION_CUTOFF;
        final int auxDepth = isCutoff ? this.getCutoffDepth (SOURCE_AUX_ENV) : this.getDepth (SOURCE_AUX_ENV, destination);
        if (auxDepth != 0)
        {
            modulations.setSource (slot, AkpModulations.SOURCE_AUX_ENV);
            return toS5000Amount (auxDepth);
        }
        final int filterDepth = useFilterEnvelope ? this.getDepth (SOURCE_FILTER_ENV, destination) : 0;
        if (filterDepth != 0)
        {
            modulations.setSource (slot, AkpModulations.SOURCE_FILTER_ENV);
            return toS5000Amount (filterDepth);
        }
        modulations.setSource (slot, AkpModulations.SOURCE_AMP_ENV);
        return toS5000Amount (isCutoff ? this.getCutoffDepth (SOURCE_AMP_ENV) : this.getDepth (SOURCE_AMP_ENV, destination));
    }


    /**
     * Get the depth of a modulation.
     *
     * @param source The modulation source
     * @param destination The modulation destination
     * @return The sum of the depths of all slots with this source and destination, a single one is
     *         in the range of [-100..100]
     */
    private int getDepth (final int source, final int destination)
    {
        int depth = 0;
        for (int i = 0; i < AkpZ48Program.NUMBER_OF_MODULATIONS; i++)
            if (this.sources[i] == source && this.destinations[i] == destination)
                depth += this.modulationDepths[1 + i];
        return depth;
    }


    /**
     * Get the depth with which the velocity modulates a destination.
     *
     * @param destination The modulation destination
     * @return The sum of both velocity sources
     */
    private int getVelocityDepth (final int destination)
    {
        return this.getDepth (SOURCE_VELOCITY, destination) + this.getDepth (SOURCE_BIPOLAR_VELOCITY, destination);
    }


    /**
     * Get the depth with which a source modulates the cutoff of the used filter. The filters of
     * TRIPLE have their own destinations in addition to the common one.
     *
     * @param source The modulation source
     * @return The depth
     */
    private int getCutoffDepth (final int source)
    {
        final int depth = this.getDepth (source, DESTINATION_CUTOFF);
        return this.isTripleFilter ? depth + this.getDepth (source, this.cutoffDestination) : depth;
    }


    /**
     * Convert the depth of a modulation to the scale of the S5000/S6000.
     *
     * @param depth The depth
     * @return The amount
     */
    private static int toS5000Amount (final int depth)
    {
        return (int) Math.round (depth * MODULATION_FACTOR);
    }


    /**
     * Get the type of a filter mode.
     *
     * @param filterMode The filter mode
     * @return The type or null if the filter is off or not supported: the combinations of 2 filters
     *         (18-20), the phasers (31-33) and the VOWELISER (34)
     */
    private static FilterType getFilterType (final int filterMode)
    {
        return switch (filterMode)
        {
            case 1, 2, 3, 4, 5 -> FilterType.LOW_PASS;
            // The peak filters boost a band around the cutoff, the closest match is a band-pass
            case 6, 7, 8, 9, 10, 26, 27, 28, 29, 30 -> FilterType.BAND_PASS;
            case 11, 12, 13, 14, 15, 16, 17 -> FilterType.HIGH_PASS;
            case 21, 22, 23, 24, 25 -> FilterType.BAND_REJECTION;
            default -> null;
        };
    }


    /**
     * Get the number of poles of a filter mode.
     *
     * @param filterMode The filter mode
     * @return The number of poles
     */
    private static int getFilterPoles (final int filterMode)
    {
        return switch (filterMode)
        {
            case 11, 12 -> 1;
            case 3, 4, 8, 9, 15, 16 -> 4;
            case 5, 10, 17 -> 6;
            default -> 2;
        };
    }


    /**
     * Convert a setting with a table. The values between the known ones are interpolated.
     *
     * @param table The settings in ascending order and the matching ones of the S5000/S6000
     * @param value The setting
     * @return The converted setting
     */
    private static int interpolate (final int [] [] table, final int value)
    {
        final int [] inputs = table[0];
        final int [] outputs = table[1];
        for (int i = 1; i < inputs.length; i++)
            if (value <= inputs[i])
            {
                final double position = (value - inputs[i - 1]) / (double) (inputs[i] - inputs[i - 1]);
                return (int) Math.round (outputs[i - 1] + position * (outputs[i] - outputs[i - 1]));
            }
        return outputs[outputs.length - 1];
    }


    /**
     * Get a signed 16 bit value.
     *
     * @param data The data
     * @param offset The offset of the value
     * @return The value
     */
    private static int getSigned16 (final byte [] data, final int offset)
    {
        return (short) (Byte.toUnsignedInt (data[offset]) | Byte.toUnsignedInt (data[offset + 1]) << 8);
    }
}
