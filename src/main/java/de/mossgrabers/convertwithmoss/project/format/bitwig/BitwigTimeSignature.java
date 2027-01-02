// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.format.bitwig;

/**
 * A time signature. Bitwig stores it in 1 number: bits 4 to 7 contain the logarithm of the
 * denominator and the bits from 26 on the numerator. The meaning of the lowest 4 bits is not known,
 * they are always 4.
 *
 * @param numerator The numerator
 * @param denominator The denominator
 *
 * @author Jürgen Moßgraber
 */
record BitwigTimeSignature (int numerator, int denominator)
{
    private static final int DENOMINATOR_SHIFT = 4;
    private static final int NUMERATOR_SHIFT = 26;
    private static final int LOWEST_BITS = 4;


    /**
     * Decode a time signature.
     *
     * @param value The encoded value, 0 if there is none
     * @return The time signature, 4/4 if there is none
     */
    static BitwigTimeSignature decode (final int value)
    {
        final int numerator = value >>> NUMERATOR_SHIFT;
        return numerator == 0 ? new BitwigTimeSignature (4, 4) : new BitwigTimeSignature (numerator, 1 << (value >> DENOMINATOR_SHIFT & 0xF));
    }


    /**
     * Encode the time signature.
     *
     * @return The value
     */
    int encode ()
    {
        return this.numerator << NUMERATOR_SHIFT | Integer.numberOfTrailingZeros (Integer.highestOneBit (Math.max (1, this.denominator))) << DENOMINATOR_SHIFT | LOWEST_BITS;
    }
}
