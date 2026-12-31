// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.iso;

import java.util.EnumMap;
import java.util.Map;


/**
 * Constants for different CD formats.
 *
 * @author Jürgen Moßgraber
 */
public enum IsoFormat
{
    /** The format used by Akai MPC2000. */
    AKAI_MPC2000,
    /** The format used by Akai MPC2000XL. */
    AKAI_MPC2000XL,
    /** The format used by Akai MPC60. */
    AKAI_MPC60,
    /** The format used by Akai S900/S950. */
    AKAI_S900,
    /** The format used by Akai S1000/S1100. */
    AKAI_S1000_S1100,
    /** The format used by Akai S3000. */
    AKAI_S3000,
    /** The format used by Casio FZ-1/10M/20M. */
    CASIO_FZ,
    /** The format used by the E-mu Emax and Emax II. */
    EMAX,
    /** The format used by the E-mu EOS samplers (Emulator IV series). */
    EMU3,
    /** The format used by the E-mu Emulator. */
    EMULATOR_1,
    /** The format used by the E-mu Emulator II. */
    EMULATOR_2,
    /** Ensoniq EPS16+/ASR */
    ENSONIQ,
    /** The format used by the Ensoniq Mirage. */
    ENSONIQ_MIRAGE,
    /** The format used by the Fairlight CMI IIx. */
    FAIRLIGHT_CMI,
    /** The ISO 9660 format. */
    ISO_9660,
    /** The formats used by the Korg DSS-1 and DSM-1. */
    KORG_DSS1,
    /** The format used by Roland S550 and compatible samplers. */
    ROLAND_S5XX,
    /** The format used by Roland S7xx and compatible samplers. */
    ROLAND_S7XX,
    /**
     * The hard disk and floppy disk formats of the Yamaha A3000/A4000/A5000. The hard disks of the
     * SU700 use the same file system.
     */
    YAMAHA_A_SERIES,
    /** The format of the floppy disks of the Yamaha SU700. */
    YAMAHA_SU700,
    /** Unknown format. */
    UNKNOWN;


    private static final Map<IsoFormat, String> NAMES = new EnumMap<> (IsoFormat.class);
    static
    {
        NAMES.put (AKAI_MPC2000, "Akai MPC2000");
        NAMES.put (AKAI_MPC2000XL, "Akai MPC2000XL");
        NAMES.put (AKAI_MPC60, "Akai MPC60");
        NAMES.put (AKAI_S900, "Akai S900/S950");
        NAMES.put (AKAI_S1000_S1100, "Akai S1000/S1100 series");
        NAMES.put (AKAI_S3000, "Akai S3000/MPC2000 series");
        NAMES.put (CASIO_FZ, "Casio FZ-1/10M/20M");
        NAMES.put (EMAX, "E-mu Emax");
        NAMES.put (EMU3, "E-mu Emulator III/EOS");
        NAMES.put (EMULATOR_1, "E-mu Emulator");
        NAMES.put (EMULATOR_2, "E-mu Emulator II");
        NAMES.put (ENSONIQ, "Ensoniq");
        NAMES.put (ENSONIQ_MIRAGE, "Ensoniq Mirage");
        NAMES.put (FAIRLIGHT_CMI, "Fairlight CMI IIx");
        NAMES.put (ISO_9660, "ISO 9660");
        NAMES.put (KORG_DSS1, "Korg DSS-1/DSM-1");
        NAMES.put (ROLAND_S5XX, "Roland S5xx");
        NAMES.put (ROLAND_S7XX, "Roland S7xx");
        NAMES.put (YAMAHA_A_SERIES, "Yamaha A3000/A4000/A5000");
        NAMES.put (YAMAHA_SU700, "Yamaha SU700");
        NAMES.put (UNKNOWN, "Unknown Format");
    }


    /**
     * Get the more readable name for the given format.
     *
     * @param isoFormat The format for which to get the name
     * @return The name
     */
    public static String getName (final IsoFormat isoFormat)
    {
        return NAMES.get (isoFormat);
    }
}
