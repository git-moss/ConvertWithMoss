// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc5000;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


/**
 * A pad of an Akai MPC5000 drum program or a keygroup of a keygroup program. Both have nearly the
 * same structure. Up to 4 samples can be assigned to it.
 *
 * @author Jürgen Moßgraber
 */
public class AkaiMPC5000Pad
{
    /** The size of a keygroup in bytes. */
    static final int                     KEYGROUP_SIZE                 = 0x904;
    /** The size of a pad in bytes. */
    static final int                     PAD_SIZE                      = 0x840;

    /** The samples are selected by their velocity range. */
    public static final int              ZONE_PLAY_VELOCITY            = 0;
    /** The samples are selected randomly. */
    public static final int              ZONE_PLAY_RANDOM              = 1;
    /** The samples are played one after the other. */
    public static final int              ZONE_PLAY_CYCLE               = 2;

    /** The number of samples of a pad or keygroup. */
    static final int                     NUMBER_OF_LAYERS              = 4;

    private static final int             NUMBER_OF_SIMULTANEOUS_PADS   = 4;
    private static final int             OFFSET_LAYERS                 = 0x08;
    private static final int             KEYGROUP_LAYER_SIZE           = 0x58;
    private static final int             PAD_LAYER_SIZE                = 0x60;

    /** The amplitude envelope always modulates the level. */
    private static final int             MODULATION_ENVELOPE_TO_LEVEL  = 0;
    private static final int             MODULATION_ENVELOPE_TO_CUTOFF = 1;
    private static final int             MODULATION_LFO_TO_PITCH       = 2;
    private static final int             MODULATION_LFO_TO_CUTOFF      = 3;
    private static final int             MODULATION_LFO_TO_LEVEL       = 4;
    private static final int             MODULATION_LFO_TO_PANNING     = 5;
    private static final int             MODULATION_VELOCITY_TO_LEVEL  = 7;
    private static final int             MODULATION_VELOCITY_TO_CUTOFF = 12;
    /** Only available for keygroups. */
    private static final int             MODULATION_WHEEL_TO_LFO       = 13;
    private static final int             MODULATION_SIZE               = 0x74;

    /** The modulations which are identical in all known files: source, its index, destination. */
    private static final int [] []       MODULATIONS                   =
    {
        {
            7,
            0,
            26
        },
        {
            7,
            1,
            28
        },
        {
            8,
            0,
            25
        },
        {
            8,
            0,
            28
        },
        {
            8,
            0,
            26
        },
        {
            8,
            0,
            27
        },
        {
            2,
            0,
            25
        },
        {
            2,
            0,
            26
        },
        {
            2,
            0,
            9
        },
        {
            2,
            0,
            24
        },
        {
            2,
            0,
            4
        },
        {
            2,
            0,
            9
        },
        {
            2,
            0,
            28
        },
        {
            6,
            0,
            20
        },
        {
            4,
            0,
            28
        }
    };
    /** The pads have only the first ones of the modulations. */
    private static final int             NUMBER_OF_PAD_MODULATIONS     = 13;

    private final int                    zonePlay;
    private final int                    muteGroup;
    private final List<AkaiMPC5000Layer> layers                        = new ArrayList<> ();
    private final int                    keyLow;
    private final int                    keyHigh;
    private final double                 level;
    private final double                 panning;
    private final double                 velocityToLevel;
    private final AkaiMPC5000Envelope    amplitudeEnvelope;
    private final AkaiMPC5000Filter      filter;
    private final AkaiMPC5000Lfo         lfo;
    private final List<Integer>          simultaneousPads              = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param data The data of the program
     * @param offset The offset of the pad or keygroup
     * @param isKeygroup True if it is a keygroup otherwise a pad
     */
    AkaiMPC5000Pad (final ByteBuffer data, final int offset, final boolean isKeygroup)
    {
        this.zonePlay = data.get (offset + 0x02);
        this.muteGroup = Byte.toUnsignedInt (data.get (offset + 0x04));

        final int layerSize = isKeygroup ? KEYGROUP_LAYER_SIZE : PAD_LAYER_SIZE;
        for (int i = 0; i < NUMBER_OF_LAYERS; i++)
            this.layers.add (AkaiMPC5000Layer.read (data, offset + OFFSET_LAYERS + i * layerSize));

        final int modulationsOffset;
        if (isKeygroup)
        {
            this.keyLow = Byte.toUnsignedInt (data.get (offset + 0x16C));
            this.keyHigh = Byte.toUnsignedInt (data.get (offset + 0x16D));
            modulationsOffset = offset + 0x238;
        }
        else
        {
            // A pad only plays 1 note
            this.keyLow = Byte.toUnsignedInt (data.get (offset + 0x18C));
            this.keyHigh = this.keyLow;
            modulationsOffset = offset + 0x25C;

            if (data.get (offset + 0x255) != 0)
                for (int i = 0; i < NUMBER_OF_SIMULTANEOUS_PADS; i++)
                {
                    // 1 is the pad A01, 0 is off
                    final int padNumber = Byte.toUnsignedInt (data.get (offset + 0x256 + i));
                    if (padNumber > 0)
                        this.simultaneousPads.add (Integer.valueOf (padNumber - 1));
                }
        }

        // These parameters are in the same order but at different positions
        final int parameterOffset = offset + (isKeygroup ? 0x174 : 0x190);
        this.level = data.getFloat (parameterOffset);
        this.panning = data.getFloat (parameterOffset + 0x04);
        this.amplitudeEnvelope = AkaiMPC5000Envelope.read (data, parameterOffset + 0x20);
        this.velocityToLevel = readDepth (data, modulationsOffset, MODULATION_VELOCITY_TO_LEVEL);

        final int filterType = Short.toUnsignedInt (data.getShort (parameterOffset + 0x08));
        final int filterSlope = Short.toUnsignedInt (data.getShort (parameterOffset + 0x0A));
        final double cutoff = data.getFloat (parameterOffset + 0x10);
        final double resonance = data.getFloat (parameterOffset + 0x14);
        final double velocityToCutoff = readDepth (data, modulationsOffset, MODULATION_VELOCITY_TO_CUTOFF);
        final double envelopeAmount = readDepth (data, modulationsOffset, MODULATION_ENVELOPE_TO_CUTOFF);
        this.filter = new AkaiMPC5000Filter (filterType, filterSlope, cutoff, resonance, velocityToCutoff, envelopeAmount, AkaiMPC5000Envelope.read (data, parameterOffset + 0x58));

        final int lfoOffset = parameterOffset + 0x90;
        final double pitchAmount = readDepth (data, modulationsOffset, MODULATION_LFO_TO_PITCH);
        final double cutoffAmount = readDepth (data, modulationsOffset, MODULATION_LFO_TO_CUTOFF);
        final double levelAmount = readDepth (data, modulationsOffset, MODULATION_LFO_TO_LEVEL);
        final double panningAmount = readDepth (data, modulationsOffset, MODULATION_LFO_TO_PANNING);
        final double wheelShare = isKeygroup ? readDepth (data, modulationsOffset, MODULATION_WHEEL_TO_LFO) : 0;
        this.lfo = new AkaiMPC5000Lfo (Byte.toUnsignedInt (data.get (lfoOffset)), data.getFloat (lfoOffset + 0x14), data.getFloat (lfoOffset + 0x10), data.getInt (lfoOffset + 0x18), pitchAmount, cutoffAmount, levelAmount, panningAmount, wheelShare);
    }


    /**
     * Constructor.
     *
     * @param keyLow The lowest key
     * @param keyHigh The highest key, needs to be identical to the lowest one for a pad
     * @param zonePlay The way how one of the samples is selected, see the ZONE_PLAY_* constants
     * @param muteGroup The mute group: 0 = Off, 1 to 32
     * @param layers Up to 4 layers
     * @param velocityToLevel The modulation of the level by the velocity in the range of [0..1]
     * @param amplitudeEnvelope The amplitude envelope
     * @param filter The filter
     * @param lfo The LFO
     */
    AkaiMPC5000Pad (final int keyLow, final int keyHigh, final int zonePlay, final int muteGroup, final List<AkaiMPC5000Layer> layers, final double velocityToLevel, final AkaiMPC5000Envelope amplitudeEnvelope, final AkaiMPC5000Filter filter, final AkaiMPC5000Lfo lfo)
    {
        this.keyLow = keyLow;
        this.keyHigh = keyHigh;
        this.zonePlay = zonePlay;
        this.muteGroup = muteGroup;
        this.layers.addAll (layers);
        this.level = 1;
        this.panning = 0.5;
        this.velocityToLevel = velocityToLevel;
        this.amplitudeEnvelope = amplitudeEnvelope;
        this.filter = filter;
        this.lfo = lfo;
    }


    /**
     * Create a pad or keygroup without samples.
     *
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @return The pad
     */
    static AkaiMPC5000Pad createUnused (final int keyLow, final int keyHigh)
    {
        return new AkaiMPC5000Pad (keyLow, keyHigh, ZONE_PLAY_VELOCITY, 0, Collections.emptyList (), 1, AkaiMPC5000Envelope.DEFAULT, AkaiMPC5000Filter.DEFAULT, AkaiMPC5000Lfo.DEFAULT);
    }


    /**
     * Write the pad or keygroup. All values which are unknown are set to the ones which are found
     * in the unused pads and keygroups of files which were stored on a device.
     *
     * @param data The data of the program, needs to be filled with 0
     * @param offset The offset of the pad or keygroup
     * @param index The index of the pad or keygroup
     * @param isKeygroup True if it is a keygroup otherwise a pad
     */
    void write (final ByteBuffer data, final int offset, final int index, final boolean isKeygroup)
    {
        data.put (offset, (byte) 1);
        data.put (offset + 0x01, (byte) 1);
        data.put (offset + 0x02, (byte) this.zonePlay);
        data.put (offset + 0x04, (byte) this.muteGroup);

        final int layerSize = isKeygroup ? KEYGROUP_LAYER_SIZE : PAD_LAYER_SIZE;
        for (int i = 0; i < NUMBER_OF_LAYERS; i++)
        {
            final AkaiMPC5000Layer layer = i < this.layers.size () ? this.layers.get (i) : AkaiMPC5000Layer.createUnused (isKeygroup);
            layer.write (data, offset + OFFSET_LAYERS + i * layerSize, isKeygroup);
        }

        final int modulationsOffset;
        if (isKeygroup)
        {
            data.put (offset + 0x16C, (byte) this.keyLow);
            data.put (offset + 0x16D, (byte) this.keyHigh);
            modulationsOffset = offset + 0x238;
        }
        else
        {
            data.put (offset + 0x18C, (byte) this.keyLow);
            modulationsOffset = offset + 0x25C;

            if (!this.simultaneousPads.isEmpty ())
            {
                data.put (offset + 0x255, (byte) 1);
                for (int i = 0; i < this.simultaneousPads.size (); i++)
                    data.put (offset + 0x256 + i, (byte) (this.simultaneousPads.get (i).intValue () + 1));
            }
        }

        final int parameterOffset = offset + (isKeygroup ? 0x174 : 0x190);
        data.putFloat (parameterOffset, (float) this.level);
        data.putFloat (parameterOffset + 0x04, (float) this.panning);
        data.putShort (parameterOffset + 0x08, (short) this.filter.type ());
        data.putShort (parameterOffset + 0x0A, (short) this.filter.slope ());
        data.putFloat (parameterOffset + 0x10, (float) this.filter.cutoff ());
        data.putFloat (parameterOffset + 0x14, (float) this.filter.resonance ());
        this.amplitudeEnvelope.write (data, parameterOffset + 0x20);
        this.filter.envelope ().write (data, parameterOffset + 0x58);
        this.lfo.write (data, parameterOffset + 0x90);

        final int numberOfModulations = isKeygroup ? MODULATIONS.length : NUMBER_OF_PAD_MODULATIONS;
        for (int i = 0; i < numberOfModulations; i++)
        {
            final int modulationOffset = modulationsOffset + i * MODULATION_SIZE;
            data.putInt (modulationOffset, MODULATIONS[i][0]);
            data.putInt (modulationOffset + 0x04, MODULATIONS[i][1]);
            data.putInt (modulationOffset + 0x08, MODULATIONS[i][2]);
            data.putInt (modulationOffset + 0x0C, switch (i)
            {
                case 8, 13 -> 0;
                case 10, 11 -> 1;
                default -> index;
            });
            data.putFloat (modulationOffset + 0x10, (float) this.getDepth (i));
            data.put (modulationOffset + 0x5A, (byte) (i == MODULATION_ENVELOPE_TO_LEVEL || i == MODULATION_VELOCITY_TO_LEVEL || i == MODULATION_WHEEL_TO_LFO ? 2 : 1));
        }
    }


    private static double readDepth (final ByteBuffer data, final int modulationsOffset, final int modulation)
    {
        return data.getFloat (modulationsOffset + modulation * MODULATION_SIZE + 0x10);
    }


    /**
     * Get the depth of a modulation.
     *
     * @param modulation The index of the modulation
     * @return The depth, 0 if the modulation is not supported
     */
    private double getDepth (final int modulation)
    {
        return switch (modulation)
        {
            case MODULATION_ENVELOPE_TO_LEVEL -> 1;
            case MODULATION_ENVELOPE_TO_CUTOFF -> this.filter.envelopeAmount ();
            case MODULATION_LFO_TO_PITCH -> this.lfo.pitch ();
            case MODULATION_LFO_TO_CUTOFF -> this.lfo.cutoff ();
            case MODULATION_LFO_TO_LEVEL -> this.lfo.level ();
            case MODULATION_LFO_TO_PANNING -> this.lfo.panning ();
            case MODULATION_VELOCITY_TO_LEVEL -> this.velocityToLevel;
            case MODULATION_VELOCITY_TO_CUTOFF -> this.filter.velocityToCutoff ();
            case MODULATION_WHEEL_TO_LFO -> this.lfo.wheelShare ();
            default -> 0;
        };
    }


    /**
     * Get the way how one of the samples is selected.
     *
     * @return See the ZONE_PLAY_* constants
     */
    public int getZonePlay ()
    {
        return this.zonePlay;
    }


    /**
     * Get the mute group.
     *
     * @return The mute group: 0 = Off, 1 to 32
     */
    public int getMuteGroup ()
    {
        return this.muteGroup;
    }


    /**
     * Get the layers.
     *
     * @return The 4 layers, some or all of them might not have an assigned sample
     */
    public List<AkaiMPC5000Layer> getLayers ()
    {
        return this.layers;
    }


    /**
     * Get the lowest key.
     *
     * @return The MIDI note
     */
    public int getKeyLow ()
    {
        return this.keyLow;
    }


    /**
     * Get the highest key.
     *
     * @return The MIDI note, identical to the lowest key for a pad
     */
    public int getKeyHigh ()
    {
        return this.keyHigh;
    }


    /**
     * Get the level.
     *
     * @return The level in the range of [0..1]
     */
    public double getLevel ()
    {
        return this.level;
    }


    /**
     * Get the panning.
     *
     * @return The panning in the range of [0..1], 0.5 is the center
     */
    public double getPanning ()
    {
        return this.panning;
    }


    /**
     * Get the modulation of the level by the velocity.
     *
     * @return The intensity in the range of [0..1], 0 is off
     */
    public double getVelocityToLevel ()
    {
        return this.velocityToLevel;
    }


    /**
     * Get the filter.
     *
     * @return The filter
     */
    public AkaiMPC5000Filter getFilter ()
    {
        return this.filter;
    }


    /**
     * Get the LFO.
     *
     * @return The LFO
     */
    public AkaiMPC5000Lfo getLfo ()
    {
        return this.lfo;
    }


    /**
     * Get the amplitude envelope.
     *
     * @return The envelope
     */
    public AkaiMPC5000Envelope getAmplitudeEnvelope ()
    {
        return this.amplitudeEnvelope;
    }


    /**
     * Get the pads which are played together with this pad.
     *
     * @return The indices of up to 4 pads, always empty for a keygroup
     */
    public List<Integer> getSimultaneousPads ()
    {
        return this.simultaneousPads;
    }
}
