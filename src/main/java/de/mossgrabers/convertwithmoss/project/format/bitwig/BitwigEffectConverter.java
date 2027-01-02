// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.Parameter;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.device.BuiltinDevice;
import com.bitwig.dawproject.device.Compressor;
import com.bitwig.dawproject.device.Device;
import com.bitwig.dawproject.device.EqBand;
import com.bitwig.dawproject.device.EqBandType;
import com.bitwig.dawproject.device.Equalizer;
import com.bitwig.dawproject.device.Limiter;
import com.bitwig.dawproject.device.NoiseGate;

import de.mossgrabers.convertwithmoss.format.bitwig.BitwigObject;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigParameters;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigTag;


/**
 * Converts the Bitwig devices for which a DAWproject has a matching type: EQ+, Compressor, Gate and
 * Peak Limiter. The units are the same as if Bitwig exports them.
 *
 * @author Jürgen Moßgraber
 */
class BitwigEffectConverter
{
    /** The ID of the device EQ+. */
    static final String              EQ_PLUS           = "e4815188-ba6f-4d14-bcfc-2dcb8f778ccb";
    /** The ID of the device Compressor. */
    static final String              COMPRESSOR        = "2b1b4787-8d74-4138-877b-9197209eef0f";
    /** The ID of the device Gate. */
    static final String              GATE              = "556300ac-3a6e-4423-966a-5d5dde459a1b";
    /** The ID of the device Peak Limiter. */
    static final String              PEAK_LIMITER      = "8da7251e-2578-4bcc-b3c4-8f4ec2e115d0";

    /** The number of bands of EQ+. */
    private static final int         NUM_BANDS         = 8;
    private static final int         BAND_OFF          = 13;
    private static final int         DEFAULT_ORDER     = 2;
    private static final double      TOLERANCE         = 0.0001;

    private static final String      PARAM_OUTPUT_GAIN = "OUTPUT_GAIN";
    private static final String      PARAM_SHIFT       = "GLOBAL_SHIFT";
    private static final String      PARAM_ADAPTIVE_Q  = "ADAPTIVE_Q";
    private static final String      PARAM_TYPE        = "TYPE";
    private static final String      PARAM_RELEASE     = "RELEASE";

    /** The types of the bands. The ones without an order (2, 7 and 12) are bells as well. */
    private static final BandType [] BAND_TYPES        =
    {
        new BandType (EqBandType.LOW_PASS, 2),
        new BandType (EqBandType.HIGH_PASS, 2),
        new BandType (EqBandType.BELL, 2),
        new BandType (EqBandType.BELL, 2),
        new BandType (EqBandType.NOTCH, 2),
        new BandType (EqBandType.LOW_SHELF, 2),
        new BandType (EqBandType.HIGH_SHELF, 2),
        new BandType (EqBandType.BELL, 2),
        new BandType (EqBandType.LOW_PASS, 4),
        new BandType (EqBandType.LOW_PASS, 1),
        new BandType (EqBandType.HIGH_PASS, 1),
        new BandType (EqBandType.HIGH_PASS, 4),
        new BandType (EqBandType.BELL, 2),
        null,
        new BandType (EqBandType.LOW_PASS, 6),
        new BandType (EqBandType.LOW_PASS, 8),
        new BandType (EqBandType.HIGH_PASS, 6),
        new BandType (EqBandType.HIGH_PASS, 8)
    };
    private static final int         BELL              = 3;


    /**
     * The type of a band.
     *
     * @param type The type of the filter
     * @param order The order of the filter
     */
    private record BandType (EqBandType type, int order)
    {
        // Intentionally empty
    }


    /** The units of the values. */
    private enum ValueType
    {
        /** MIDI notes. */
        FREQUENCY(Unit.SEMITONES, value -> value, value -> value),
        /** Decibel. */
        GAIN(Unit.DECIBEL, value -> value, value -> value),
        /** The attenuation of the gate is a positive value in Bitwig. */
        ATTENUATION(Unit.DECIBEL, value -> -value, Math::abs),
        /** The cube root of the gain. */
        LEVEL(Unit.DECIBEL, value -> value <= 0 ? Double.NEGATIVE_INFINITY : 60.0 * Math.log10 (value), value -> Math.pow (10, value / 60.0)),
        /** The logarithm of Q. */
        Q(Unit.LINEAR, value -> Math.pow (10, value), value -> Math.log10 (Math.max (value, Double.MIN_NORMAL))),
        /** The logarithm of the seconds. */
        TIME(Unit.SECONDS, value -> Math.pow (10, value), value -> Math.log10 (Math.max (value, Double.MIN_NORMAL))),
        /** 0 = 1:1, 1 = infinite. */
        RATIO(Unit.PERCENT, value -> value * 100.0, value -> value / 100.0);


        private final Unit                unit;
        private final DoubleUnaryOperator toModel;
        private final DoubleUnaryOperator fromModel;


        ValueType (final Unit unit, final DoubleUnaryOperator toModel, final DoubleUnaryOperator fromModel)
        {
            this.unit = unit;
            this.toModel = toModel;
            this.fromModel = fromModel;
        }
    }


    /**
     * A parameter of a Bitwig device.
     *
     * @param id The ID of the parameter in the device
     * @param type The type of the values, null if it can only be on or off
     * @param minimum The minimum in the unit of Bitwig
     * @param maximum The maximum in the unit of Bitwig
     * @param offset Is added to the values of Bitwig
     * @param parameter The matching parameter of the DAWproject
     */
    record Setting (String id, ValueType type, double minimum, double maximum, double offset, Parameter parameter)
    {
        /**
         * Constructor for a parameter without an offset.
         *
         * @param id The ID of the parameter in the device
         * @param type The type of the values, null if it can only be on or off
         * @param minimum The minimum in the unit of Bitwig
         * @param maximum The maximum in the unit of Bitwig
         * @param parameter The matching parameter of the DAWproject
         */
        Setting (final String id, final ValueType type, final double minimum, final double maximum, final Parameter parameter)
        {
            this (id, type, minimum, maximum, 0, parameter);
        }


        /**
         * Get the path for the automation of the parameter.
         *
         * @return The path
         */
        String getPath ()
        {
            return BitwigProjectTag.PATH_CONTENTS + this.id;
        }


        /**
         * Check if it is the output gain of an equalizer.
         *
         * @return True if it is
         */
        boolean isOutputGain ()
        {
            return PARAM_OUTPUT_GAIN.equals (this.id);
        }


        /**
         * Convert a value of Bitwig.
         *
         * @param value The value
         * @return The value in the unit of the DAWproject parameter
         */
        double toModel (final double value)
        {
            return this.type == null ? value : this.type.toModel.applyAsDouble (value + this.offset);
        }


        /**
         * Convert a value of the DAWproject.
         *
         * @param value The value
         * @param unit The unit of the value, null to use the one of the parameter
         * @return The value in the unit of Bitwig, limited to the range of the parameter
         */
        double fromModel (final double value, final Unit unit)
        {
            return Math.clamp (this.convert (value, unit), this.minimum, this.maximum);
        }


        private double convert (final double value, final Unit unit)
        {
            final Unit valueUnit = unit == null && this.parameter instanceof final RealParameter realParameter ? realParameter.unit : unit;
            return switch (valueUnit)
            {
                case HERTZ -> this.type == ValueType.FREQUENCY ? 69.0 + 12.0 * Math.log (Math.max (value, 1) / 440.0) / Math.log (2) : this.type.fromModel.applyAsDouble (value);
                // The factor of a gain or the first value of a ratio like 4:1
                case LINEAR -> switch (this.type)
                {
                    case GAIN, ATTENUATION, LEVEL -> this.type.fromModel.applyAsDouble (20.0 * Math.log10 (Math.max (value, Double.MIN_NORMAL)));
                    case RATIO -> 1.0 - 1.0 / Math.max (1, value);
                    default -> this.type.fromModel.applyAsDouble (value);
                };
                case null, default -> this.type.fromModel.applyAsDouble (value);
            };
        }


        boolean isInRange (final double value)
        {
            final double converted = this.convert (value, null);
            return converted >= this.minimum - TOLERANCE && converted <= this.maximum + TOLERANCE;
        }


        /**
         * Set the range of an automation target.
         *
         * @param range The range
         */
        void fillRange (final BitwigObject range)
        {
            if (this.type == null)
                return;
            range.set (BitwigTag.RANGE_MINIMUM, Double.valueOf (this.minimum));
            range.set (BitwigTag.RANGE_MAXIMUM, Double.valueOf (this.maximum));
            // The format of the displayed values
            final int scale;
            final int unit;
            switch (this.type)
            {
                case FREQUENCY:
                    scale = 2;
                    unit = 4;
                    break;
                case GAIN, ATTENUATION:
                    scale = 1;
                    unit = 2;
                    break;
                case Q:
                    scale = 3;
                    unit = 0;
                    break;
                case TIME:
                    scale = 3;
                    unit = 3;
                    break;
                default:
                    scale = 0;
                    unit = 1;
                    break;
            }
            range.set (BitwigProjectTag.RANGE_SCALE, Integer.valueOf (scale));
            range.set (BitwigProjectTag.RANGE_DIGITS, Integer.valueOf (scale == 1 ? 2 : 0));
            range.set (BitwigProjectTag.RANGE_UNIT, Integer.valueOf (unit));
        }
    }


    /**
     * Private constructor since this is a utility class.
     */
    private BitwigEffectConverter ()
    {
        // Intentionally empty
    }


    /**
     * Create the device of a DAWproject with all settings.
     *
     * @param bitwigDevice The device
     * @param settings Where to add the parameters of the device by the path for their automation
     * @return The device, null if there is no matching type
     */
    static BuiltinDevice createDevice (final BitwigObject bitwigDevice, final Map<String, Setting> settings)
    {
        final BitwigParameters parameters = new BitwigParameters (bitwigDevice, BitwigTag.DEVICE_CONTENTS);
        final BuiltinDevice device;
        final List<Setting> deviceSettings;
        switch (bitwigDevice.getString (BitwigTag.DEVICE_ID))
        {
            case EQ_PLUS:
                final Equalizer equalizer = new Equalizer ();
                device = equalizer;
                deviceSettings = createEqualizerSettings (equalizer, parameters);
                break;
            case COMPRESSOR:
                final Compressor compressor = new Compressor ();
                compressor.threshold = new RealParameter ();
                compressor.ratio = new RealParameter ();
                compressor.attack = new RealParameter ();
                compressor.release = new RealParameter ();
                compressor.inputGain = new RealParameter ();
                compressor.outputGain = new RealParameter ();
                compressor.autoMakeup = new BoolParameter ();
                device = compressor;
                deviceSettings = getSettings (compressor);
                break;
            case GATE:
                final NoiseGate gate = new NoiseGate ();
                gate.threshold = new RealParameter ();
                gate.attack = new RealParameter ();
                gate.release = new RealParameter ();
                gate.range = new RealParameter ();
                device = gate;
                deviceSettings = getSettings (gate);
                break;
            case PEAK_LIMITER:
                final Limiter limiter = new Limiter ();
                limiter.threshold = new RealParameter ();
                limiter.inputGain = new RealParameter ();
                limiter.release = new RealParameter ();
                device = limiter;
                deviceSettings = getSettings (limiter);
                break;
            default:
                return null;
        }

        for (final Setting setting: deviceSettings)
        {
            settings.put (setting.getPath (), setting);
            final BitwigObject bitwigParameter = parameters.get (setting.id);
            if (setting.parameter instanceof final BoolParameter boolParameter)
                boolParameter.value = Boolean.valueOf (bitwigParameter != null && bitwigParameter.getBoolean (BitwigTag.VALUE_BOOLEAN, false));
            else if (setting.parameter instanceof final RealParameter realParameter)
            {
                realParameter.unit = setting.type.unit;
                realParameter.min = Double.valueOf (setting.type.toModel.applyAsDouble (setting.minimum));
                realParameter.max = Double.valueOf (setting.type.toModel.applyAsDouble (setting.maximum));
                realParameter.value = Double.valueOf (setting.toModel (parameters.getDouble (setting.id, 0)));
            }
            setting.parameter.name = getName (setting.id);
        }
        return device;
    }


    private static List<Setting> createEqualizerSettings (final Equalizer equalizer, final BitwigParameters parameters)
    {
        final List<Setting> settings = new ArrayList<> ();
        // The frequencies of all bands are moved by this value
        final double shift = parameters.getDouble (PARAM_SHIFT, 0);
        for (int i = 1; i <= NUM_BANDS; i++)
        {
            final BitwigObject type = parameters.get (PARAM_TYPE + i);
            final int typeIndex = type == null ? BAND_OFF : type.getInteger (BitwigProjectTag.VALUE_ENUM, BAND_OFF);
            final BandType bandType = typeIndex < 0 || typeIndex >= BAND_TYPES.length ? null : BAND_TYPES[typeIndex];
            if (bandType == null)
                continue;
            final EqBand band = new EqBand ();
            band.type = bandType.type;
            band.order = Integer.valueOf (bandType.order);
            band.freq = new RealParameter ();
            band.gain = new RealParameter ();
            band.Q = new RealParameter ();
            band.enabled = new BoolParameter ();
            equalizer.bands.add (band);
            addBandSettings (settings, band, i, shift);
        }
        // Same as Bitwig, the parameter is only set if it changes the sound
        final RealParameter outputGain = new RealParameter ();
        if (Math.abs (parameters.getDouble (PARAM_OUTPUT_GAIN, 0)) > TOLERANCE)
            equalizer.outputGain = outputGain;
        settings.add (createOutputGain (outputGain));
        return settings;
    }


    private static Setting createOutputGain (final RealParameter parameter)
    {
        return new Setting (PARAM_OUTPUT_GAIN, ValueType.GAIN, -20, 20, parameter);
    }


    private static void addBandSettings (final List<Setting> settings, final EqBand band, final int index, final double shift)
    {
        // 20 Hz to 20 kHz
        settings.add (new Setting ("FREQ" + index, ValueType.FREQUENCY, 15.486820576352429, 135.0762319922975, shift, band.freq));
        settings.add (new Setting ("GAIN" + index, ValueType.GAIN, -30, 30, band.gain));
        settings.add (new Setting ("Q" + index, ValueType.Q, -1.6021, 1.6021, band.Q));
        settings.add (new Setting ("ENABLE" + index, null, 0, 1, band.enabled));
    }


    private static List<Setting> getSettings (final Compressor compressor)
    {
        return List.of (new Setting ("THRESHOLD", ValueType.GAIN, -60, 0, compressor.threshold), new Setting ("RATIO", ValueType.RATIO, 0, 1, compressor.ratio), new Setting ("ATTACK", ValueType.TIME, -3.69, -1.15, compressor.attack), new Setting (PARAM_RELEASE, ValueType.TIME, -1.41, 0.15, compressor.release), new Setting ("INPUT", ValueType.GAIN, -20, 20, compressor.inputGain), new Setting ("OUTPUT", ValueType.GAIN, -20, 20, compressor.outputGain), new Setting ("MAKEUP_GAIN", null, 0, 1, compressor.autoMakeup));
    }


    private static List<Setting> getSettings (final NoiseGate gate)
    {
        return List.of (new Setting ("THRESHOLD_LEVEL", ValueType.LEVEL, 0, 1, gate.threshold), new Setting ("ATTACK", ValueType.TIME, -4, -1, gate.attack), new Setting (PARAM_RELEASE, ValueType.TIME, -3, 0, gate.release), new Setting ("DEPTH", ValueType.ATTENUATION, 0, 120, gate.range));
    }


    private static List<Setting> getSettings (final Limiter limiter)
    {
        return List.of (new Setting ("CEILING", ValueType.GAIN, -36, 0, limiter.threshold), new Setting ("GAIN", ValueType.GAIN, -36, 36, limiter.inputGain), new Setting (PARAM_RELEASE, ValueType.TIME, -2, 1, limiter.release));
    }


    /**
     * Get the displayed name of a parameter.
     *
     * @param id The ID of the parameter
     * @return The name
     */
    static String getName (final String id)
    {
        final int band = id.isEmpty () ? -1 : Character.digit (id.charAt (id.length () - 1), 10);
        if (band >= 0)
            return "Band " + band + " " + switch (id.substring (0, id.length () - 1))
            {
                case "FREQ" -> "Frequency";
                case "GAIN" -> "Gain";
                case "ENABLE" -> "Enabled";
                default -> "Q";
            };
        return switch (id)
        {
            case "INPUT", "GAIN" -> "Input Gain";
            case "OUTPUT", PARAM_OUTPUT_GAIN -> "Output Gain";
            case "MAKEUP_GAIN" -> "Makeup Gain";
            case "THRESHOLD_LEVEL" -> "Threshold";
            case "DEPTH" -> "Gain Reduction Amount";
            default -> id.charAt (0) + id.substring (1).toLowerCase (Locale.US);
        };
    }


    /**
     * Get the ID of the Bitwig device which matches a device.
     *
     * @param device The device
     * @return The ID, null if there is none
     */
    static String getDeviceID (final Device device)
    {
        return switch (device)
        {
            case final Equalizer _ -> EQ_PLUS;
            case final Compressor _ -> COMPRESSOR;
            case final NoiseGate _ -> GATE;
            case final Limiter _ -> PEAK_LIMITER;
            default -> null;
        };
    }


    /**
     * Check if an equalizer changes the sound. E.g. Cubase adds one to nearly all channels.
     *
     * @param equalizer The equalizer
     * @return True if there is an active band or if the gain is not 0dB
     */
    static boolean isUsed (final Equalizer equalizer)
    {
        if (EQ_PLUS.equalsIgnoreCase (equalizer.deviceID) || Math.abs (getGain (equalizer)) > TOLERANCE)
            return true;
        for (final EqBand band: equalizer.bands)
            if (band.enabled == null || !Boolean.FALSE.equals (band.enabled.value))
                return true;
        return false;
    }


    /**
     * Get the number of EQ+ devices which are necessary for all bands of an equalizer.
     *
     * @param equalizer The equalizer
     * @return The number of devices
     */
    static int getNumberOfDevices (final Equalizer equalizer)
    {
        return Math.max (1, (equalizer.bands.size () + NUM_BANDS - 1) / NUM_BANDS);
    }


    /**
     * Set all settings of a Bitwig device.
     *
     * @param device The device of the DAWproject
     * @param deviceIndex The index of the EQ+ if there are several ones
     * @param bitwigDevice The Bitwig device to fill
     * @param unsupportedSettings Where to add the names of settings which are limited or not
     *            supported
     * @return The parameters which can be automated
     */
    static List<Setting> fillDevice (final Device device, final int deviceIndex, final BitwigObject bitwigDevice, final List<String> unsupportedSettings)
    {
        final BitwigParameters parameters = new BitwigParameters (bitwigDevice, BitwigTag.DEVICE_CONTENTS);
        final List<Setting> settings = switch (device)
        {
            case final Equalizer equalizer -> fillEqualizer (equalizer, deviceIndex, parameters, unsupportedSettings);
            case final Compressor compressor -> getSettings (compressor);
            case final NoiseGate gate -> {
                if (gate.ratio != null)
                    unsupportedSettings.add ("Ratio");
                yield getSettings (gate);
            }
            case final Limiter limiter -> {
                if (limiter.outputGain != null && limiter.outputGain.value != null && limiter.outputGain.value.doubleValue () != 0)
                    unsupportedSettings.add ("Output Gain");
                yield getSettings (limiter);
            }
            default -> List.of ();
        };

        final List<Setting> result = new ArrayList<> ();
        for (final Setting setting: settings)
        {
            final BitwigObject bitwigParameter = parameters.get (setting.id);
            if (setting.parameter == null || bitwigParameter == null)
                continue;
            result.add (setting);
            if (setting.parameter instanceof final BoolParameter boolParameter)
                bitwigParameter.set (BitwigTag.VALUE_BOOLEAN, Boolean.valueOf (!Boolean.FALSE.equals (boolParameter.value)));
            else if (setting.parameter instanceof final RealParameter realParameter && realParameter.value != null)
            {
                if (!setting.isInRange (realParameter.value.doubleValue ()))
                    unsupportedSettings.add (getName (setting.id));
                bitwigParameter.set (BitwigTag.VALUE_DOUBLE, Double.valueOf (setting.fromModel (realParameter.value.doubleValue (), null)));
            }
        }
        return result;
    }


    private static List<Setting> fillEqualizer (final Equalizer equalizer, final int deviceIndex, final BitwigParameters parameters, final List<String> unsupportedSettings)
    {
        final List<Setting> settings = new ArrayList<> ();
        // Only Bitwig stores the order of the filter in the order attribute, others use it for the
        // index of the band
        final boolean isBitwig = EQ_PLUS.equalsIgnoreCase (equalizer.deviceID);
        // The Q would depend on the gain
        parameters.get (PARAM_ADAPTIVE_Q).set (BitwigTag.VALUE_BOOLEAN, Boolean.valueOf (isBitwig));
        if (deviceIndex == 0)
            if (equalizer.inputGain != null && equalizer.inputGain.value != null && equalizer.inputGain.value.doubleValue () != 0 || equalizer.outputGain == null)
                parameters.setDouble (PARAM_OUTPUT_GAIN, Math.clamp (getGain (equalizer), -20, 20));
            else
                settings.add (createOutputGain (equalizer.outputGain));

        final int offset = deviceIndex * NUM_BANDS;
        for (int i = 0; i < Math.min (NUM_BANDS, equalizer.bands.size () - offset); i++)
        {
            final EqBand band = equalizer.bands.get (offset + i);
            final int type = getTypeIndex (band, isBitwig && band.order != null ? band.order.intValue () : DEFAULT_ORDER);
            if (type < 0)
            {
                if (band.enabled == null || !Boolean.FALSE.equals (band.enabled.value))
                    unsupportedSettings.add ("Band " + (offset + i + 1));
                continue;
            }
            parameters.get (PARAM_TYPE + (i + 1)).set (BitwigProjectTag.VALUE_ENUM, Integer.valueOf (type));
            addBandSettings (settings, band, i + 1, 0);
        }
        return settings;
    }


    private static int getTypeIndex (final EqBand band, final int order)
    {
        if (band.type == EqBandType.BELL)
            return BELL;
        int result = -1;
        for (int i = 0; i < BAND_TYPES.length; i++)
            if (BAND_TYPES[i] != null && BAND_TYPES[i].type == band.type && (result < 0 || Math.abs (BAND_TYPES[i].order - order) < Math.abs (BAND_TYPES[result].order - order)))
                result = i;
        return result;
    }


    private static double getGain (final Equalizer equalizer)
    {
        double gain = 0;
        for (final RealParameter parameter: new RealParameter []
        {
            equalizer.inputGain,
            equalizer.outputGain
        })
            if (parameter != null && parameter.value != null)
                gain += createOutputGain (parameter).convert (parameter.value.doubleValue (), null);
        return gain;
    }
}
