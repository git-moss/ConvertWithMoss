// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.reaper;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import com.bitwig.dawproject.BoolParameter;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Unit;
import com.bitwig.dawproject.Utility;
import com.bitwig.dawproject.device.EqBand;
import com.bitwig.dawproject.device.EqBandType;
import com.bitwig.dawproject.device.Equalizer;

import de.mossgrabers.convertwithmoss.project.timeline.Conversions;


/**
 * Converts the built-in equalizer of a DAWproject to the state of the ReaEQ plug-in, which is part
 * of Reaper.
 *
 * @author Jürgen Moßgraber
 */
public class ReaEqConverter
{
    /** The VST 2 ID of ReaEQ: 'reeq'. */
    public static final int                       VST_ID               = 0x72656571;

    /** Bitwig stores the order of the filter in the order attribute instead of the band index. */
    private static final String                   BITWIG_EQ_PLUS_ID    = "e4815188-ba6f-4d14-bcfc-2dcb8f778ccb";

    /** The number of bytes of a band, which is also the first value of the state. */
    private static final int                      BAND_SIZE            = 33;
    private static final int                      HEADER_SIZE          = 8;
    private static final int                      FOOTER_SIZE          = 32;

    private static final double                   MINIMUM_FREQUENCY    = 20;
    private static final double                   MAXIMUM_FREQUENCY    = 24000;
    /** The range of the bandwidth in octaves. */
    private static final double                   MINIMUM_BANDWIDTH    = 0.01;
    private static final double                   MAXIMUM_BANDWIDTH    = 4;
    /** The range of the gain in dB. */
    private static final double                   MAXIMUM_GAIN         = 60;
    /** The Q of a filter without a resonance. */
    private static final double                   BUTTERWORTH_Q        = Math.sqrt (0.5);
    /** The order of the low and high pass filters of ReaEQ. */
    private static final int                      FILTER_ORDER         = 2;
    private static final int                      MAXIMUM_FILTER_ORDER = 16;

    private static final Map<EqBandType, Integer> BAND_TYPES           = new EnumMap<> (EqBandType.class);
    static
    {
        BAND_TYPES.put (EqBandType.LOW_SHELF, Integer.valueOf (0));
        BAND_TYPES.put (EqBandType.HIGH_SHELF, Integer.valueOf (1));
        BAND_TYPES.put (EqBandType.LOW_PASS, Integer.valueOf (3));
        BAND_TYPES.put (EqBandType.HIGH_PASS, Integer.valueOf (4));
        BAND_TYPES.put (EqBandType.NOTCH, Integer.valueOf (6));
        BAND_TYPES.put (EqBandType.BAND_PASS, Integer.valueOf (7));
        BAND_TYPES.put (EqBandType.BELL, Integer.valueOf (8));
    }

    private final List<ReaEqBand> bands               = new ArrayList<> ();
    private final double          outputGain;
    private int                   numUnsupportedBands = 0;


    /**
     * Constructor.
     *
     * @param equalizer The equalizer to convert
     */
    public ReaEqConverter (final Equalizer equalizer)
    {
        // ReaEQ has no input gain but the result is identical
        this.outputGain = getGain (equalizer.inputGain) * getGain (equalizer.outputGain);

        final boolean hasFilterOrder = BITWIG_EQ_PLUS_ID.equalsIgnoreCase (equalizer.deviceID);
        for (final EqBand band: equalizer.bands)
            this.convertBand (band, hasFilterOrder);
    }


    /**
     * Check if the equalizer changes the sound. E.g. Cubase adds one to nearly all channels.
     *
     * @return True if there is an active or unsupported band or if the gain is not 0dB
     */
    public boolean isUsed ()
    {
        if (this.numUnsupportedBands > 0 || Math.abs (this.outputGain - 1) > 0.0001)
            return true;
        for (final ReaEqBand band: this.bands)
            if (band.isEnabled)
                return true;
        return false;
    }


    /**
     * Get the number of active bands which could not be converted.
     *
     * @return The number of bands
     */
    public int getNumUnsupportedBands ()
    {
        return this.numUnsupportedBands;
    }


    /**
     * Create the state of the ReaEQ plug-in.
     *
     * @return The state
     */
    public byte [] createState ()
    {
        final ByteBuffer buffer = ByteBuffer.allocate (HEADER_SIZE + this.bands.size () * BAND_SIZE + FOOTER_SIZE);
        buffer.order (ByteOrder.LITTLE_ENDIAN);

        buffer.putInt (BAND_SIZE);
        buffer.putInt (this.bands.size ());

        for (final ReaEqBand band: this.bands)
        {
            buffer.putInt (band.type);
            buffer.putInt (band.isEnabled ? 1 : 0);
            buffer.putDouble (band.frequency);
            buffer.putDouble (band.gain);
            buffer.putDouble (band.bandwidth);
            // Logarithmic scaling of the frequency automation
            buffer.put ((byte) 1);
        }

        // Show the grid and the tabs
        buffer.putInt (1);
        buffer.putInt (1);
        buffer.putDouble (this.outputGain);
        // Do not show the phase
        buffer.putInt (0);
        // Default width and height
        buffer.putInt (0);
        buffer.putInt (0);
        // Metering settings
        buffer.putInt (2);

        return buffer.array ();
    }


    /**
     * Create an equalizer from the state of the ReaEQ plug-in.
     *
     * @param state The state
     * @param unsupportedSettings Where to add the names of settings which cannot be converted
     * @return The equalizer or null if the format of the state is not supported
     */
    public static Equalizer createEqualizer (final byte [] state, final List<String> unsupportedSettings)
    {
        final ByteBuffer buffer = ByteBuffer.wrap (state);
        buffer.order (ByteOrder.LITTLE_ENDIAN);
        if (buffer.getInt () != BAND_SIZE)
            return null;

        final Equalizer equalizer = new Equalizer ();
        final int numBands = buffer.getInt ();
        for (int i = 0; i < numBands; i++)
        {
            final EqBandType type = getBandType (buffer.getInt ());
            final boolean isEnabled = buffer.getInt () > 0;
            final double frequency = buffer.getDouble ();
            final double gain = buffer.getDouble ();
            final double bandwidth = buffer.getDouble ();
            // Logarithmic scaling of the frequency automation
            buffer.get ();

            final String name = "Band " + (i + 1);
            if (type == null)
            {
                if (isEnabled)
                    unsupportedSettings.add (name);
                continue;
            }

            final EqBand band = new EqBand ();
            band.type = type;
            band.freq = Utility.createRealParameter (Unit.HERTZ, MINIMUM_FREQUENCY, MAXIMUM_FREQUENCY, frequency);
            band.freq.name = name + " Frequency";
            band.gain = createGain (gain);
            band.gain.name = name + " Gain";
            band.Q = Utility.createRealParameter (Unit.LINEAR, toQ (MAXIMUM_BANDWIDTH), toQ (MINIMUM_BANDWIDTH), toQ (bandwidth));
            band.Q.name = name + " Q";
            band.enabled = new BoolParameter ();
            band.enabled.value = Boolean.valueOf (isEnabled);
            band.enabled.name = name + " On";
            equalizer.bands.add (band);
        }

        // Skip the display settings for the grid and the tabs
        buffer.getInt ();
        buffer.getInt ();
        equalizer.outputGain = createGain (buffer.getDouble ());
        equalizer.outputGain.name = "Output Gain";
        return equalizer;
    }


    private static EqBandType getBandType (final int type)
    {
        // 2 and 9 are older and alternative versions of the bell filter
        if (type == 2 || type == 9)
            return EqBandType.BELL;
        for (final Entry<EqBandType, Integer> entry: BAND_TYPES.entrySet ())
            if (entry.getValue ().intValue () == type)
                return entry.getKey ();
        return null;
    }


    private static RealParameter createGain (final double gain)
    {
        final double decibel = Math.clamp (20.0 * Math.log10 (gain), -MAXIMUM_GAIN, MAXIMUM_GAIN);
        return Utility.createRealParameter (Unit.DECIBEL, -MAXIMUM_GAIN, MAXIMUM_GAIN, decibel);
    }


    private void convertBand (final EqBand band, final boolean hasFilterOrder)
    {
        final boolean isEnabled = band.enabled == null || band.enabled.value == null || band.enabled.value.booleanValue ();
        final Integer type = band.type == null ? null : BAND_TYPES.get (band.type);
        final double frequency = getFrequency (band.freq);
        if (type == null || Double.isNaN (frequency))
        {
            if (isEnabled)
                this.numUnsupportedBands++;
            return;
        }

        final double q = band.Q == null || band.Q.value == null ? BUTTERWORTH_Q : band.Q.value.doubleValue ();

        if (band.type == EqBandType.LOW_PASS || band.type == EqBandType.HIGH_PASS)
        {
            // Steep filters need several bands in series. Without resonance the result is a
            // Butterworth filter, the resonance is applied to the stage with the highest Q
            final int order = hasFilterOrder && band.order != null ? Math.clamp (band.order.intValue (), FILTER_ORDER, MAXIMUM_FILTER_ORDER) : FILTER_ORDER;
            final int numStages = (order + 1) / FILTER_ORDER;
            for (int i = 0; i < numStages; i++)
            {
                double stageQ = 1.0 / (2.0 * Math.cos ((2 * i + 1) * Math.PI / (4.0 * numStages)));
                if (i == numStages - 1)
                    stageQ *= q / BUTTERWORTH_Q;
                this.bands.add (new ReaEqBand (type.intValue (), isEnabled, frequency, 1, toBandwidth (stageQ)));
            }
            return;
        }

        // The gain has no effect on these types
        final boolean hasGain = band.type != EqBandType.NOTCH && band.type != EqBandType.BAND_PASS;
        this.bands.add (new ReaEqBand (type.intValue (), isEnabled, frequency, hasGain ? getGain (band.gain) : 1, toBandwidth (q)));
    }


    /**
     * Get the frequency in Hertz.
     *
     * @param parameter The frequency parameter, Bitwig uses semitones (MIDI notes)
     * @return The frequency or NaN if it is missing or has an unsupported unit
     */
    private static double getFrequency (final RealParameter parameter)
    {
        if (parameter == null || parameter.value == null)
            return Double.NaN;
        final double value = parameter.value.doubleValue ();
        final double frequency;
        if (parameter.unit == Unit.SEMITONES)
            frequency = 440.0 * Math.pow (2, (value - 69.0) / 12.0);
        else if (parameter.unit == null || parameter.unit == Unit.HERTZ)
            frequency = value;
        else
            return Double.NaN;
        return Math.clamp (frequency, MINIMUM_FREQUENCY, MAXIMUM_FREQUENCY);
    }


    /**
     * Get the gain as a linear value.
     *
     * @param parameter The gain parameter, in decibel if there is no unit
     * @return The linear value, 1 if there is no value
     */
    private static double getGain (final RealParameter parameter)
    {
        if (parameter == null || parameter.value == null)
            return 1;
        final double value = parameter.value.doubleValue ();
        return parameter.unit == Unit.LINEAR ? value : Conversions.dbToLinear (value);
    }


    /**
     * Convert the Q of a filter to its bandwidth.
     *
     * @param q The Q
     * @return The bandwidth in octaves
     */
    private static double toBandwidth (final double q)
    {
        if (q <= 0)
            return MAXIMUM_BANDWIDTH;
        final double x = 1.0 / (2.0 * q);
        // 2 * asinh (x) / ln (2)
        final double bandwidth = 2.0 * Math.log (x + Math.sqrt (x * x + 1.0)) / Math.log (2);
        return Math.clamp (bandwidth, MINIMUM_BANDWIDTH, MAXIMUM_BANDWIDTH);
    }


    /**
     * Convert the bandwidth of a filter to its Q.
     *
     * @param bandwidth The bandwidth in octaves
     * @return The Q
     */
    private static double toQ (final double bandwidth)
    {
        return 1.0 / (2.0 * Math.sinh (Math.log (2) / 2.0 * Math.clamp (bandwidth, MINIMUM_BANDWIDTH, MAXIMUM_BANDWIDTH)));
    }


    private record ReaEqBand (int type, boolean isEnabled, double frequency, double gain, double bandwidth)
    {
        // Intentionally empty
    }
}
