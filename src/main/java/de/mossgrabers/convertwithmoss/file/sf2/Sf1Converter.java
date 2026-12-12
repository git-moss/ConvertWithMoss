// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.file.sf2;

import java.util.ArrayList;
import java.util.List;

import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;


/**
 * Converts the generators of a SoundFont 1 (the format of the Creative Sound Blaster AWE32) into
 * the ones of a SoundFont 2. Both use the same generator IDs but SoundFont 1 stores most amounts in
 * the register units of the EMU8000 chip. The conversion formulas are the ones of Takashi Iwai's
 * awesfx (sbkconv.c) with the exception of the attenuation, see {@link #convertAttenuation(int)}.
 * Furthermore, a SoundFont 1 sets the pitch of a sample with an additional generator in the
 * instrument zone and its samples can be located in the ROM of the sound card.
 *
 * @author Jürgen Moßgraber
 */
public final class Sf1Converter
{
    /** The ID of the generator for the pitch of the sample in cents, only used in SoundFont 1. */
    public static final int        SAMPLE_PITCH          = 55;

    private static final int       MOD_LFO_TO_PITCH      = 5;
    private static final int       CHORUS_EFFECTS_SEND   = 15;
    private static final int       REVERB_EFFECTS_SEND   = 16;

    /** The key on which a sample plays with the pitch set by the sample pitch generator. */
    private static final int       SAMPLE_PITCH_ROOT_KEY = 60;
    /** The cutoff in absolute cents of a filter which is fully open (about 20kHz). */
    private static final int       FILTER_CUTOFF_OPEN    = 14400;
    /** The attenuation in centibels of a muted zone, the maximum of a SoundFont 2. */
    private static final int       ATTENUATION_MUTED     = 1440;

    /**
     * The generators whose default value differs from the one of a SoundFont 2. A SoundFont 1
     * defaults to the converted value of 0: no sustain and the slowest LFOs.
     */
    private static final int [] [] SOUNDFONT1_DEFAULTS   =
    {
        {
            Generator.FREQ_MOD_LFO,
            -725
        },
        {
            Generator.FREQ_VIB_LFO,
            -15600
        },
        {
            Generator.MOD_ENV_SUSTAIN,
            1000
        },
        {
            Generator.VOL_ENV_SUSTAIN,
            1000
        }
    };


    /**
     * Private due to utility class.
     */
    private Sf1Converter ()
    {
        // Intentionally empty
    }


    /**
     * Converts the generators of all preset and instrument zones of a SoundFont 1 into the units
     * of a SoundFont 2. The instrument zones which use a sample from the ROM of the sound card are
     * removed since the sample is not contained in the file.
     *
     * @param presets The presets, the last one only signals the end of the list
     * @param instruments The instruments, the last one only signals the end of the list
     * @return The number of removed instrument zones
     */
    public static int convert (final List<Sf2Preset> presets, final List<Sf2Instrument> instruments)
    {
        for (int i = 0; i < presets.size () - 1; i++)
        {
            final Sf2Preset preset = presets.get (i);
            for (int zoneIndex = 0; zoneIndex < preset.getZoneCount (); zoneIndex++)
                convertGenerators (preset.getZone (zoneIndex));
        }

        int numberOfRomZones = 0;
        for (int i = 0; i < instruments.size () - 1; i++)
            numberOfRomZones += convertInstrument (instruments.get (i));
        return numberOfRomZones;
    }


    /**
     * Converts the generators of all zones of an instrument and removes the zones which use a
     * sample from the ROM.
     *
     * @param instrument The instrument
     * @return The number of removed zones
     */
    private static int convertInstrument (final Sf2Instrument instrument)
    {
        Sf2InstrumentZone globalZone = null;
        final List<Sf2InstrumentZone> romZones = new ArrayList<> ();
        final List<Sf2InstrumentZone> zones = new ArrayList<> ();
        for (int zoneIndex = 0; zoneIndex < instrument.getZoneCount (); zoneIndex++)
        {
            final Sf2InstrumentZone zone = instrument.getZone (zoneIndex);
            if (zone.isGlobal ())
                globalZone = zone;
            else if (zone.getSample () == null || zone.getSample ().getSampleType () == Sf2SampleDescriptor.ROM_MONO)
                romZones.add (zone);
            else
                zones.add (zone);
        }
        for (final Sf2InstrumentZone zone: romZones)
            instrument.removeZone (zone);

        if (globalZone != null)
            convertGenerators (globalZone);
        for (final Sf2InstrumentZone zone: zones)
        {
            convertGenerators (zone);
            applyPitch (zone, globalZone);
            for (final int [] soundFont1Default: SOUNDFONT1_DEFAULTS)
                if (getValue (zone, globalZone, soundFont1Default[0]) == null)
                    zone.setSignedGenerator (soundFont1Default[0], soundFont1Default[1]);
        }
        if (globalZone != null)
            globalZone.removeGenerator (SAMPLE_PITCH);

        return romZones.size ();
    }


    /**
     * Replaces the sample pitch generator of a zone by the root key and fine tuning of a SoundFont
     * 2. The sample pitch is the pitch of the sample in cents which plays on key 60, an overriding
     * root key moves it by the difference to key 60 (as awesfx does it, which matches the pitch of
     * the samples).
     *
     * @param zone The instrument zone
     * @param globalZone The global zone of the instrument, might be null
     */
    private static void applyPitch (final Sf2InstrumentZone zone, final Sf2InstrumentZone globalZone)
    {
        final Integer samplePitch = getValue (zone, globalZone, SAMPLE_PITCH);
        int cents = samplePitch == null ? SAMPLE_PITCH_ROOT_KEY * 100 : samplePitch.intValue ();
        final Integer rootKey = getValue (zone, globalZone, Generator.OVERRIDING_ROOT_KEY);
        if (rootKey != null && rootKey.intValue () >= 0)
            cents += (rootKey.intValue () - SAMPLE_PITCH_ROOT_KEY) * 100;

        // Round to the nearest key, the remainder (-50 to 49 cents) becomes part of the fine
        // tuning
        final int root = Math.floorDiv (cents + 50, 100);
        final Integer fineTune = getValue (zone, globalZone, Generator.FINE_TUNE);
        zone.setSignedGenerator (Generator.FINE_TUNE, (fineTune == null ? 0 : fineTune.intValue ()) + root * 100 - cents);
        zone.setSignedGenerator (Generator.OVERRIDING_ROOT_KEY, Math.clamp (root, 0, 127));
        zone.removeGenerator (SAMPLE_PITCH);
    }


    /**
     * Get the signed value of a generator of an instrument zone or of its global zone.
     *
     * @param zone The zone
     * @param globalZone The global zone, might be null
     * @param generator The ID of the generator
     * @return The value or null if neither zone sets the generator
     */
    private static Integer getValue (final AbstractZone zone, final AbstractZone globalZone, final int generator)
    {
        Integer value = zone.getGeneratorValue (generator);
        if (value == null && globalZone != null)
            value = globalZone.getGeneratorValue (generator);
        return value == null ? null : Integer.valueOf (MathUtils.fromSignedComplement (value.intValue ()));
    }


    /**
     * Converts all generators of a zone which have different units in a SoundFont 1.
     *
     * @param zone The zone
     */
    private static void convertGenerators (final AbstractZone zone)
    {
        for (final Integer generatorID: new ArrayList<> (zone.getGeneratorOrder ()))
        {
            final int generator = generatorID.intValue ();
            final int value = MathUtils.fromSignedComplement (zone.getGeneratorValue (generator).intValue ());
            final int convertedValue = convertValue (generator, value);
            if (convertedValue != value)
                zone.setSignedGenerator (generator, convertedValue);
        }
    }


    /**
     * Converts the value of a SoundFont 1 generator into the units of SoundFont 2.
     *
     * @param generator The ID of the generator
     * @param value The SoundFont 1 value
     * @return The SoundFont 2 value
     */
    private static int convertValue (final int generator, final int value)
    {
        switch (generator)
        {
            case MOD_LFO_TO_PITCH, Generator.VIB_LFO_TO_PITCH, Generator.MOD_ENV_TO_PITCH:
                return (1200 * value / 64 + 1) / 2;

            case Generator.INITIAL_FILTER_CUTOFF:
                return value == 127 ? FILTER_CUTOFF_OPEN : 59 * value + 4366;

            case Generator.INITIAL_FILTER_RESONANCE:
                return value * 3 / 2;

            case Generator.MOD_LFO_TO_FILTER_CUTOFF:
                return 1200 * 3 * value / 64;

            case Generator.MOD_ENV_TO_FILTER_CUTOFF:
                return 1200 * 6 * value / 64;

            case Generator.MOD_LFO_TO_VOLUME:
                return 120 * value / 64;

            case CHORUS_EFFECTS_SEND, REVERB_EFFECTS_SEND:
                return value * 1000 / 256;

            case Generator.PANNING:
                return value * 1000 / 127 - 500;

            case Generator.FREQ_MOD_LFO, Generator.FREQ_VIB_LFO:
                if (value <= 0)
                    return generator == Generator.FREQ_MOD_LFO ? -725 : -15600;
                return (int) (1200 * Math.log (value) / Math.log (2) - 7925);

            case Generator.MOD_ENV_SUSTAIN:
                return value < 96 ? 1000 * (96 - value) / 96 : 0;

            case Generator.VOL_ENV_SUSTAIN:
                return value < 96 ? (2000 - 21 * value) / 2 : 0;

            case Generator.KEYNUM_TO_MOD_ENV_HOLD, Generator.KEYNUM_TO_MOD_ENV_DECAY, Generator.KEYNUM_TO_VOL_ENV_HOLD, Generator.KEYNUM_TO_VOL_ENV_DECAY:
                return (int) (value * 5.55);

            case Generator.INITIAL_ATTENUATION:
                return convertAttenuation (value);

            case Generator.SCALE_TUNE:
                return value == 0 ? 100 : 50;

            case Generator.DELAY_MOD_LFO, Generator.DELAY_VIB_LFO, Generator.MOD_ENV_DELAY, Generator.MOD_ENV_ATTACK, Generator.MOD_ENV_HOLD, Generator.MOD_ENV_DECAY, Generator.MOD_ENV_RELEASE, Generator.VOL_ENV_DELAY, Generator.VOL_ENV_ATTACK, Generator.VOL_ENV_HOLD, Generator.VOL_ENV_DECAY, Generator.VOL_ENV_RELEASE:
                // Milliseconds to time-cents
                return (int) (Math.log (Math.max (value, 1) / 1000.0) / Math.log (2) * 1200);

            default:
                // Same units (offsets, ranges, tuning, sample, flags, ...)
                return value;
        }
    }


    /**
     * Converts the attenuation. A SoundFont 1 stores the volume as a linear amplitude (127 = full
     * level). awesfx multiplies the result by 10 since its driver divides the attenuation of a
     * SoundFont 2 by 10 (option atten_sense), the value in centibels is without that factor.
     *
     * @param value The volume, 0-127
     * @return The attenuation in centibels
     */
    private static int convertAttenuation (final int value)
    {
        if (value <= 0)
            return ATTENUATION_MUTED;
        return Math.max (0, (int) (-200.0 * Math.log10 (value / 127.0)));
    }
}
