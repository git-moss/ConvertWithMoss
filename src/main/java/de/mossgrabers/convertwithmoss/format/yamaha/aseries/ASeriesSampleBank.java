// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;


/**
 * A sample bank file (kind SBAC) of the Yamaha A-series: a group of samples which a program plays
 * like one sample. The file contains the main part of a parameter block (see ASeriesSample) at
 * 0x78. A parameter of the bank replaces the one of its samples if the enable flag of the parameter
 * is set: there is one bit for each parameter number of the MIDI data format, stored in 32-bit
 * words from 0x134 on. The number of samples is stored at 0x144, their names follow from 0x14C on.
 *
 * @author Jürgen Moßgraber
 */
public class ASeriesSampleBank
{
    private static final int       BLOCK                = 0x78;
    private static final int       OFFSET_FLAGS         = BLOCK + ASeriesSample.MAIN_PARAMETERS_SIZE;
    private static final int       OFFSET_REVISION      = 0x14;
    private static final int       OFFSET_TAIL_POSITION = 0x18;
    private static final int       OFFSET_TAIL          = 0x30;
    private static final int       REVISION_A4000       = 4;
    private static final int       OFFSET_COUNT         = 0x144;
    private static final int       OFFSET_MEMBERS       = 0x14C;
    private static final int       MEMBER_SIZE          = 20;

    //@formatter:off
    /**
     * The parameters of a bank which are used: the number of the parameter, its offset in the
     * parameter block, the number of bytes and the bits which belong to it. The keys, the fine
     * tuning and the wave positions always come from the samples.
     */
    private static final int [] [] PARAMETERS           =
    {
        {  5,  44, 1, 0xFF }, // Pitch bend range
        {  9,  45, 1, 0xFF }, // Coarse tuning
        { 21,  97, 1, 0xFF }, // Filter type
        { 22,  98, 1, 0xFF }, // Filter cutoff
        { 23,  99, 1, 0xFF }, // Filter resonance
        { 24, 100, 2, 0xFF }, // Filter scaling breakpoints
        { 25, 102, 2, 0xFF }, // Filter scaling cutoffs
        { 26, 104, 1, 0xFF }, // Velocity to cutoff
        { 28,  41, 1, 0x10 }, // Fixed pitch
        { 33, 110, 1, 0xFF }, // Level
        { 34, 111, 1, 0xFF }, // Panning
        { 37, 114, 1, 0xFF }, // Upper end of the velocity range
        { 38, 115, 1, 0xFF }, // Lower end of the velocity range
        { 39, 116, 2, 0xFF }, // Level scaling breakpoints
        { 40, 118, 2, 0xFF }, // Level scaling levels
        { 41, 120, 1, 0xFF }, // Velocity sensitivity
        { 42, 218, 1, 0xFF }, // Portamento type
        { 43,  41, 1, 0x02 }, // Monophonic
        { 44,  41, 1, 0x04 }, // Key cross-fade
        { 45, 212, 2, 0xFF }, // Velocity cross-fade (A3000)
        { 46, 213, 1, 0xFF }, // Lower velocity cross-fade
        { 47, 212, 1, 0xFF }, // Upper velocity cross-fade
        { 48, 121, 1, 0xFF }, // Alternate group
        { 53, 126, 3, 0xFF }, // Filter envelope rates
        { 54, 129, 4, 0xFF }, // Filter envelope levels
        { 55, 133, 1, 0xFF }, // Filter envelope rate key scaling
        { 56, 134, 1, 0xFF }, // Filter envelope rate velocity sensitivity
        { 59, 137, 3, 0xFF }, // Pitch envelope rates
        { 60, 140, 4, 0xFF }, // Pitch envelope levels
        { 61, 144, 1, 0xFF }, // Pitch envelope rate key scaling
        { 62, 145, 1, 0xFF }, // Pitch envelope rate velocity sensitivity
        { 64, 147, 1, 0xFF }, // Pitch envelope range
        { 65, 148, 3, 0xFF }, // Amplitude envelope rates
        { 66, 153, 1, 0xFF }, // Amplitude envelope sustain level
        { 67, 156, 1, 0xFF }, // Amplitude envelope rate key scaling
        { 68, 157, 1, 0xFF }, // Amplitude envelope rate velocity sensitivity
        { 69, 155, 1, 0xFF }, // Amplitude envelope attack mode
        { 70, 158, 1, 0xFF }, // LFO wave
        { 71, 159, 1, 0xFF }, // LFO speed
        { 72, 160, 1, 0xFF }, // LFO delay
        { 73, 161, 1, 0x01 }, // LFO key sync
        { 74, 161, 1, 0x04 }, // LFO pitch inversion
        { 75, 161, 1, 0x02 }, // LFO cutoff inversion
        { 76, 162, 1, 0xFF }, // LFO cutoff depth
        { 77, 163, 1, 0xFF }, // LFO pitch depth
        { 78, 164, 1, 0xFF }, // LFO amplitude depth
        { 83, 188, 24, 0xFF }, // Controllers
        { 84, 169, 1, 0xFF }, // Filter gain
        { 87, 219, 1, 0xFF }, // Portamento rate
        { 88, 220, 1, 0xFF }  // Portamento time
    };
    //@formatter:on

    private final byte []          data;
    private final byte []          parameterData;


    /**
     * Constructor.
     *
     * @param data The content of a sample bank file
     */
    private ASeriesSampleBank (final byte [] data)
    {
        this.data = data;

        // The last part of the parameter block is stored at the end of the file, except for the
        // A3000 which does not have it
        final byte [] main = Arrays.copyOfRange (data, BLOCK, BLOCK + ASeriesSample.MAIN_PARAMETERS_SIZE);
        final int tailSize = ASeriesSample.BLOCK_SIZE - ASeriesSample.MAIN_PARAMETERS_SIZE;
        final int tailOffset = OFFSET_TAIL + ASeriesFile.readInt32 (data, OFFSET_TAIL_POSITION);
        if (ASeriesFile.readInt32 (data, OFFSET_REVISION) >= REVISION_A4000 && tailOffset >= OFFSET_MEMBERS && tailOffset + tailSize <= data.length)
        {
            this.parameterData = Arrays.copyOf (main, ASeriesSample.BLOCK_SIZE);
            System.arraycopy (data, tailOffset, this.parameterData, main.length, tailSize);
        }
        else
            this.parameterData = ASeriesSample.addExtension (main, 0);
    }


    /**
     * Read a sample bank file.
     *
     * @param data The content of the file
     * @return The sample bank
     * @throws IOException The file is not a sample bank file
     */
    public static ASeriesSampleBank read (final byte [] data) throws IOException
    {
        if (!ASeriesFile.KIND_SAMPLE_BANK.equals (ASeriesFile.getKind (data)) || data.length < OFFSET_MEMBERS)
            throw new IOException ("The data is damaged (not a valid A-series sample bank).");
        return new ASeriesSampleBank (data);
    }


    /**
     * Get the names of the samples of the bank.
     *
     * @return The names
     */
    public List<String> getSampleNames ()
    {
        final List<String> names = new ArrayList<> ();
        final int count = this.data[OFFSET_COUNT] & 0xFF;
        for (int i = 0; i < count; i++)
        {
            final int offset = OFFSET_MEMBERS + MEMBER_SIZE * i;
            if (offset + ASeriesFile.NAME_LENGTH > this.data.length)
                break;
            names.add (ASeriesFile.readName (this.data, offset, ASeriesFile.NAME_LENGTH));
        }
        return names;
    }


    /**
     * Replace the parameters of a sample which are enabled in the bank.
     *
     * @param sample The sample
     */
    public void applyTo (final ASeriesSample sample)
    {
        for (final int [] parameter: PARAMETERS)
            if (this.isEnabled (parameter[0]))
                sample.replaceParameter (this.parameterData, 0, parameter[1], parameter[2], parameter[3]);
    }


    /**
     * Test if a parameter of the bank replaces the one of its samples.
     *
     * @param parameterNumber The number of the parameter in the MIDI data format
     * @return True if the enable flag of the parameter is set
     */
    private boolean isEnabled (final int parameterNumber)
    {
        final int flags = ASeriesFile.readInt32 (this.data, OFFSET_FLAGS + parameterNumber / 32 * 4);
        return (flags >> parameterNumber % 32 & 1) != 0;
    }
}
