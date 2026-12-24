// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.aseries;

import java.io.IOException;
import java.util.ArrayList;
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
    private static final int       BLOCK          = 0x78;
    private static final int       OFFSET_FLAGS   = BLOCK + ASeriesSample.MAIN_PARAMETERS_SIZE;
    private static final int       OFFSET_COUNT   = 0x144;
    private static final int       OFFSET_MEMBERS = 0x14C;
    private static final int       MEMBER_SIZE    = 20;

    //@formatter:off
    /**
     * The parameters of a bank which are used: the number of the parameter, its offset in the
     * parameter block, the number of bytes and the bits which belong to it. The keys, the fine
     * tuning and the wave positions always come from the samples.
     */
    private static final int [] [] PARAMETERS     =
    {
        {  5,  44, 1, 0xFF }, // Pitch bend range
        {  9,  45, 1, 0xFF }, // Coarse tuning
        { 21,  97, 1, 0xFF }, // Filter type
        { 22,  98, 1, 0xFF }, // Filter cutoff
        { 23,  99, 1, 0xFF }, // Filter resonance
        { 28,  41, 1, 0x10 }, // Fixed pitch
        { 33, 110, 1, 0xFF }, // Level
        { 34, 111, 1, 0xFF }, // Panning
        { 37, 114, 1, 0xFF }, // Upper end of the velocity range
        { 38, 115, 1, 0xFF }, // Lower end of the velocity range
        { 41, 120, 1, 0xFF }, // Velocity sensitivity
        { 48, 121, 1, 0xFF }, // Alternate group
        { 53, 126, 3, 0xFF }, // Filter envelope rates
        { 54, 129, 4, 0xFF }, // Filter envelope levels
        { 59, 137, 3, 0xFF }, // Pitch envelope rates
        { 60, 140, 4, 0xFF }, // Pitch envelope levels
        { 64, 147, 1, 0xFF }, // Pitch envelope range
        { 65, 148, 3, 0xFF }, // Amplitude envelope rates
        { 66, 153, 1, 0xFF }, // Amplitude envelope sustain level
        { 70, 158, 1, 0xFF }, // LFO wave
        { 71, 159, 1, 0xFF }, // LFO speed
        { 72, 160, 1, 0xFF }, // LFO delay
        { 73, 161, 1, 0x01 }, // LFO key sync
        { 74, 161, 1, 0x04 }, // LFO pitch inversion
        { 75, 161, 1, 0x02 }, // LFO cutoff inversion
        { 76, 162, 1, 0xFF }, // LFO cutoff depth
        { 77, 163, 1, 0xFF }, // LFO pitch depth
        { 78, 164, 1, 0xFF }, // LFO amplitude depth
        { 84, 169, 1, 0xFF }  // Filter gain
    };
    //@formatter:on

    private final byte []          data;


    /**
     * Constructor.
     *
     * @param data The content of a sample bank file
     */
    private ASeriesSampleBank (final byte [] data)
    {
        this.data = data;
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
            throw new IOException ("Not an A-series sample bank file.");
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
                sample.replaceParameter (this.data, BLOCK, parameter[1], parameter[2], parameter[3]);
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
