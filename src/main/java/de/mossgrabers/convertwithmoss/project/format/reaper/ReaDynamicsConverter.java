// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.device.Compressor;
import com.bitwig.dawproject.device.Limiter;
import com.bitwig.dawproject.device.NoiseGate;

import de.mossgrabers.convertwithmoss.project.timeline.Conversions;


/**
 * Converts the built-in compressor, noise gate and limiter of a DAWproject to the states of the
 * plug-ins ReaComp, ReaGate and ReaLimit, which are part of Reaper.
 *
 * @author Jürgen Moßgraber
 */
public class ReaDynamicsConverter
{
    /** The VST 2 ID of ReaComp: 'recm'. */
    public static final int     REACOMP_ID              = 0x7265636D;
    /** The VST 2 ID of ReaGate: 'regt'. */
    public static final int     REAGATE_ID              = 0x72656774;
    /** The VST 2 ID of ReaLimit: 'rlmt'. */
    public static final int     REALIMIT_ID             = 0x726C6D74;

    private static final String SETTING_THRESHOLD       = "Threshold";
    private static final String SETTING_RATIO           = "Ratio";
    private static final String SETTING_ATTACK          = "Attack";
    private static final String SETTING_RELEASE         = "Release";

    private static final int    NUM_PARAMETERS          = 21;

    // The indices of the ReaComp parameters
    private static final int    COMP_THRESHOLD          = 0;
    private static final int    COMP_RATIO              = 1;
    private static final int    COMP_ATTACK             = 2;
    private static final int    COMP_RELEASE            = 3;
    private static final int    COMP_PRE_COMP           = 4;
    private static final int    COMP_LOWPASS            = 6;
    private static final int    COMP_HIGHPASS           = 7;
    private static final int    COMP_DRY                = 10;
    private static final int    COMP_WET                = 11;
    private static final int    COMP_RMS_SIZE           = 13;
    private static final int    COMP_KNEE               = 14;
    private static final int    COMP_AUTO_MAKEUP        = 15;

    // The indices of the ReaGate parameters
    private static final int    GATE_THRESHOLD          = 0;
    private static final int    GATE_ATTACK             = 1;
    private static final int    GATE_RELEASE            = 2;
    private static final int    GATE_PRE_OPEN           = 3;
    private static final int    GATE_HOLD               = 4;
    private static final int    GATE_LOWPASS            = 5;
    private static final int    GATE_HIGHPASS           = 6;
    private static final int    GATE_DRY                = 9;
    private static final int    GATE_WET                = 10;
    private static final int    GATE_NOISE              = 11;
    private static final int    GATE_HYSTERESIS         = 12;
    private static final int    GATE_MIDI_NOTE          = 16;

    /** The maximum attack of ReaComp and ReaGate in seconds. */
    private static final double MAXIMUM_ATTACK          = 0.5;
    /** The maximum release of ReaComp and ReaGate in seconds. */
    private static final double MAXIMUM_RELEASE         = 5;
    private static final double MAXIMUM_RATIO           = 100;
    /** The default RMS size of ReaComp: 5ms. */
    private static final double DEFAULT_RMS_SIZE        = 0.05;
    /** The default MIDI note of ReaGate: 69. */
    private static final double DEFAULT_MIDI_NOTE       = 69.0 / 127.0;
    private static final double SILENCE                 = Conversions.dbToLinear (-150);

    private static final double MINIMUM_RANGE           = -120;
    /** The tolerance to check if a setting has its default value. */
    private static final double TOLERANCE               = 0.001;

    private static final int    LIMITER_VERSION         = 3;
    private static final int    LIMITER_SIZE            = 48;
    private static final int    LIMITER_CONSTANT_GAIN   = 2;
    /** The release of ReaLimit is in dB per second. A release time is seen as the time for 10dB. */
    private static final double LIMITER_RELEASE_RANGE   = 10;
    private static final double MINIMUM_LIMITER_RELEASE = 6;
    /** Faster releases are displayed as -Inf. */
    private static final double MAXIMUM_LIMITER_RELEASE = 126;
    /** The default release of ReaLimit in dB per second. */
    private static final double DEFAULT_LIMITER_RELEASE = 15;

    private final List<String>  unsupportedSettings     = new ArrayList<> ();


    /**
     * Create the state of the ReaComp plug-in.
     *
     * @param compressor The compressor to convert
     * @return The state
     */
    public byte [] convertCompressor (final Compressor compressor)
    {
        final double inputGain = this.getValue (compressor.inputGain, "InputGain", Unit.DECIBEL, 0);
        final double outputGain = this.getValue (compressor.outputGain, "OutputGain", Unit.DECIBEL, 0);

        final double [] values = new double [NUM_PARAMETERS];
        // ReaComp has no input gain: lower the threshold instead and add it to the output gain
        values[COMP_THRESHOLD] = Conversions.dbToLinear (this.getValue (compressor.threshold, SETTING_THRESHOLD, Unit.DECIBEL, 0) - inputGain);
        values[COMP_RATIO] = (this.getRatio (compressor.ratio) - 1.0) / (MAXIMUM_RATIO - 1.0);
        values[COMP_ATTACK] = getTime (this.getValue (compressor.attack, SETTING_ATTACK, Unit.SECONDS, 0.003), MAXIMUM_ATTACK);
        values[COMP_RELEASE] = getTime (this.getValue (compressor.release, SETTING_RELEASE, Unit.SECONDS, 0.1), MAXIMUM_RELEASE);
        values[COMP_LOWPASS] = 1;
        values[COMP_DRY] = SILENCE;
        values[COMP_WET] = Conversions.dbToLinear (inputGain + outputGain);
        values[COMP_RMS_SIZE] = DEFAULT_RMS_SIZE;
        values[COMP_AUTO_MAKEUP] = compressor.autoMakeup != null && Boolean.TRUE.equals (compressor.autoMakeup.value) ? 1 : 0;
        return createState (values);
    }


    /**
     * Create the state of the ReaGate plug-in.
     *
     * @param gate The noise gate to convert
     * @return The state
     */
    public byte [] convertGate (final NoiseGate gate)
    {
        // The gate is always fully closed in ReaGate
        if (gate.ratio != null)
            this.unsupportedSettings.add (SETTING_RATIO);

        // Without a range the closed gate is silent
        final double range = this.getValue (gate.range, "Range", Unit.DECIBEL, Double.NEGATIVE_INFINITY);
        final double dry = Conversions.dbToLinear (-Math.abs (range));

        final double [] values = new double [NUM_PARAMETERS];
        values[GATE_THRESHOLD] = Conversions.dbToLinear (this.getValue (gate.threshold, SETTING_THRESHOLD, Unit.DECIBEL, Double.NEGATIVE_INFINITY));
        values[GATE_ATTACK] = getTime (this.getValue (gate.attack, SETTING_ATTACK, Unit.SECONDS, 0.003), MAXIMUM_ATTACK);
        values[GATE_RELEASE] = getTime (this.getValue (gate.release, SETTING_RELEASE, Unit.SECONDS, 0.1), MAXIMUM_RELEASE);
        values[GATE_LOWPASS] = 1;
        // The dry signal is always audible, together with the wet signal of the open gate it must
        // be
        // 0dB
        values[GATE_DRY] = dry;
        values[GATE_WET] = 1.0 - dry;
        values[GATE_NOISE] = SILENCE;
        values[GATE_HYSTERESIS] = 1;
        values[GATE_MIDI_NOTE] = DEFAULT_MIDI_NOTE;
        return createState (values);
    }


    /**
     * Create the state of the ReaLimit plug-in.
     *
     * @param limiter The limiter to convert
     * @return The state
     */
    public byte [] convertLimiter (final Limiter limiter)
    {
        // ReaLimit has no attack
        if (limiter.attack != null)
            this.unsupportedSettings.add (SETTING_ATTACK);

        final double threshold = this.getValue (limiter.threshold, SETTING_THRESHOLD, Unit.DECIBEL, 0);
        final double inputGain = this.getValue (limiter.inputGain, "InputGain", Unit.DECIBEL, 0);
        final double outputGain = this.getValue (limiter.outputGain, "OutputGain", Unit.DECIBEL, 0);
        final double releaseTime = this.getValue (limiter.release, SETTING_RELEASE, Unit.SECONDS, LIMITER_RELEASE_RANGE / DEFAULT_LIMITER_RELEASE);
        final double release = releaseTime <= 0 ? MAXIMUM_LIMITER_RELEASE : Math.clamp (LIMITER_RELEASE_RANGE / releaseTime, MINIMUM_LIMITER_RELEASE, MAXIMUM_LIMITER_RELEASE);

        final ByteBuffer buffer = ByteBuffer.allocate (LIMITER_SIZE);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        buffer.putInt (LIMITER_VERSION);
        // The flags: 1 = true peak, 2 = constant gain, 64 = low latency
        buffer.putInt (0);
        // ReaLimit raises the level by the difference between the ceiling and the threshold
        buffer.putDouble (threshold - inputGain);
        buffer.putDouble (threshold + outputGain);
        // Display settings
        buffer.putInt (2);
        buffer.putInt (0);
        buffer.putInt (0);
        buffer.putInt (0);
        buffer.putDouble (Math.pow (10, -release / 20.0));
        return buffer.array ();
    }


    /**
     * Get the names of all settings which could not be converted.
     *
     * @return The names
     */
    public List<String> getUnsupportedSettings ()
    {
        return this.unsupportedSettings;
    }


    /**
     * Create a compressor from the state of the ReaComp plug-in.
     *
     * @param state The state
     * @param unsupportedSettings Where to add the names of settings which cannot be converted
     * @return The compressor
     */
    public static Compressor createCompressor (final byte [] state, final List<String> unsupportedSettings)
    {
        final float [] values = readState (state);

        checkSetting (values[COMP_PRE_COMP], 0, "Pre-comp", unsupportedSettings);
        checkSetting (values[COMP_KNEE], 0, "Knee", unsupportedSettings);
        checkSetting (values[COMP_LOWPASS], 1, "Lowpass", unsupportedSettings);
        checkSetting (values[COMP_HIGHPASS], 0, "Highpass", unsupportedSettings);
        checkSetting (values[COMP_RMS_SIZE], DEFAULT_RMS_SIZE, "RMS size", unsupportedSettings);
        checkSetting (values[COMP_DRY], 0, "Dry", unsupportedSettings);

        final Compressor compressor = new Compressor ();
        compressor.threshold = createParameter (SETTING_THRESHOLD, Unit.DECIBEL, -60, 0, toDecibel (values[COMP_THRESHOLD]));
        final double ratio = 1.0 + values[COMP_RATIO] * (MAXIMUM_RATIO - 1.0);
        compressor.ratio = createParameter (SETTING_RATIO, Unit.PERCENT, 0, 100, ratio >= MAXIMUM_RATIO ? 100 : 100.0 * (1.0 - 1.0 / ratio));
        compressor.attack = createParameter (SETTING_ATTACK, Unit.SECONDS, 0, MAXIMUM_ATTACK, values[COMP_ATTACK] * MAXIMUM_ATTACK);
        compressor.release = createParameter (SETTING_RELEASE, Unit.SECONDS, 0, MAXIMUM_RELEASE, values[COMP_RELEASE] * MAXIMUM_RELEASE);
        compressor.inputGain = createParameter ("Input Gain", Unit.DECIBEL, -20, 20, 0);
        compressor.outputGain = createParameter ("Output Gain", Unit.DECIBEL, -20, 20, toDecibel (values[COMP_WET]));
        compressor.autoMakeup = new BoolParameter ();
        compressor.autoMakeup.name = "Makeup Gain";
        compressor.autoMakeup.value = Boolean.valueOf (values[COMP_AUTO_MAKEUP] >= 0.5);
        return compressor;
    }


    /**
     * Create a noise gate from the state of the ReaGate plug-in.
     *
     * @param state The state
     * @param unsupportedSettings Where to add the names of settings which cannot be converted
     * @return The noise gate
     */
    public static NoiseGate createGate (final byte [] state, final List<String> unsupportedSettings)
    {
        final float [] values = readState (state);

        checkSetting (values[GATE_PRE_OPEN], 0, "Pre-open", unsupportedSettings);
        checkSetting (values[GATE_HOLD], 0, "Hold", unsupportedSettings);
        checkSetting (values[GATE_HYSTERESIS], 1, "Hysteresis", unsupportedSettings);
        checkSetting (values[GATE_LOWPASS], 1, "Lowpass", unsupportedSettings);
        checkSetting (values[GATE_HIGHPASS], 0, "Highpass", unsupportedSettings);
        checkSetting (values[GATE_NOISE], 0, "Noise", unsupportedSettings);
        // The level of the open gate, there is no output gain
        final double openLevel = values[GATE_WET] + values[GATE_DRY];
        checkSetting (openLevel, 1, "Wet", unsupportedSettings);

        final NoiseGate gate = new NoiseGate ();
        gate.threshold = createParameter (SETTING_THRESHOLD, Unit.DECIBEL, Double.NEGATIVE_INFINITY, 0, toDecibel (values[GATE_THRESHOLD]));
        gate.attack = createParameter (SETTING_ATTACK, Unit.SECONDS, 0, MAXIMUM_ATTACK, values[GATE_ATTACK] * MAXIMUM_ATTACK);
        gate.release = createParameter (SETTING_RELEASE, Unit.SECONDS, 0, MAXIMUM_RELEASE, values[GATE_RELEASE] * MAXIMUM_RELEASE);
        gate.range = createParameter ("Range", Unit.DECIBEL, MINIMUM_RANGE, 0, openLevel <= 0 ? 0 : Math.clamp (toDecibel (values[GATE_DRY] / openLevel), MINIMUM_RANGE, 0));
        return gate;
    }


    /**
     * Create a limiter from the state of the ReaLimit plug-in.
     *
     * @param state The state
     * @return The limiter or null if the format of the state is not supported
     */
    public static Limiter createLimiter (final byte [] state)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (state);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        if (state.length < LIMITER_SIZE || buffer.getInt () != LIMITER_VERSION)
            return null;

        final boolean isConstantGain = (buffer.getInt () & LIMITER_CONSTANT_GAIN) > 0;
        final double threshold = buffer.getDouble ();
        final double ceiling = buffer.getDouble ();
        final double release = -toDecibel (buffer.getDouble (LIMITER_SIZE - 8));

        final Limiter limiter = new Limiter ();
        // Without constant gain the level is raised by the difference between the ceiling and the
        // threshold
        limiter.threshold = createParameter (SETTING_THRESHOLD, Unit.DECIBEL, -60, 12, isConstantGain ? threshold : ceiling);
        limiter.inputGain = createParameter ("Input Gain", Unit.DECIBEL, -60, 60, isConstantGain ? 0 : ceiling - threshold);
        limiter.release = createParameter (SETTING_RELEASE, Unit.SECONDS, 0.01, 10, Math.clamp (LIMITER_RELEASE_RANGE / release, 0.01, 10));
        return limiter;
    }


    private static void checkSetting (final double value, final double defaultValue, final String name, final List<String> unsupportedSettings)
    {
        if (Math.abs (value - defaultValue) > TOLERANCE)
            unsupportedSettings.add (name);
    }


    private static RealParameter createParameter (final String name, final Unit unit, final double minimum, final double maximum, final double value)
    {
        final RealParameter parameter = Utility.createRealParameter (unit, minimum, maximum, value);
        parameter.name = name;
        return parameter;
    }


    private static double toDecibel (final double value)
    {
        return value <= SILENCE ? Double.NEGATIVE_INFINITY : 20.0 * Math.log10 (value);
    }


    private static float [] readState (final byte [] state)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (state);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        // The number of parameters depends on the version
        final float [] values = new float [Math.max (NUM_PARAMETERS, state.length / 4)];
        for (int i = 0; i < state.length / 4; i++)
            values[i] = buffer.getFloat ();
        return values;
    }


    /**
     * Get the ratio of the compressor.
     *
     * @param parameter The ratio in percent: 0 = 1:1, 50 = 2:1, 100 = infinite
     * @return The ratio in the range of [1..100]
     */
    private double getRatio (final RealParameter parameter)
    {
        // Not all applications might use percent
        if (parameter != null && parameter.value != null && parameter.unit == Unit.LINEAR)
            return Math.clamp (parameter.value.doubleValue (), 1, MAXIMUM_RATIO);
        final double slope = 1.0 - this.getValue (parameter, SETTING_RATIO, Unit.PERCENT, 0) / 100.0;
        return slope <= 1.0 / MAXIMUM_RATIO ? MAXIMUM_RATIO : Math.max (1, 1.0 / slope);
    }


    private double getValue (final RealParameter parameter, final String name, final Unit unit, final double defaultValue)
    {
        if (parameter == null || parameter.value == null)
            return defaultValue;
        if (parameter.unit != null && parameter.unit != unit)
        {
            this.unsupportedSettings.add (name);
            return defaultValue;
        }
        return parameter.value.doubleValue ();
    }


    private static double getTime (final double seconds, final double maximum)
    {
        return Math.clamp (seconds / maximum, 0, 1);
    }


    private static byte [] createState (final double [] values)
    {
        final ByteBuffer buffer = ByteBuffer.allocate (4 * values.length);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        for (final double value: values)
            buffer.putFloat ((float) value);
        return buffer.array ();
    }
}
