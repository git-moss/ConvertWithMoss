// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.ni.kontakt;

import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;


/**
 * Creates a KSP script which colors the keys of the key-switches on the keyboard of Kontakt, each
 * key-switch with a different color. The names of the articulations are added as comments.
 *
 * @author Jürgen Moßgraber
 */
public final class KeySwitchScript
{
    /** The description (title) of the script slot. */
    public static final String     DESCRIPTION       = "Key-switches";

    // The colors of the key-switches, repeated if there are more key-switches
    private static final String [] KEY_SWITCH_COLORS =
    {
        "$KEY_COLOR_ORANGE",
        "$KEY_COLOR_RED",
        "$KEY_COLOR_GREEN",
        "$KEY_COLOR_VIOLET",
        "$KEY_COLOR_YELLOW",
        "$KEY_COLOR_MAGENTA",
        "$KEY_COLOR_TURQUOISE",
        "$KEY_COLOR_PLUM"
    };


    /**
     * Private due to utility class.
     */
    private KeySwitchScript ()
    {
        // Intentionally empty
    }


    /**
     * Create the source code of the script.
     *
     * @param multisampleSource The multi-sample
     * @return The source code with line feeds as line breaks, empty if the multi-sample has no
     *         key-switches
     */
    public static Optional<String> createSource (final IMultisampleSource multisampleSource)
    {
        if (!multisampleSource.hasKeySwitches ())
            return Optional.empty ();

        final StringBuilder source = new StringBuilder ("{ Colors the keys of the key-switches, created by ConvertWithMoss }\n\non init\n");
        int colorIndex = 0;
        for (final Integer keySwitch: multisampleSource.getKeySwitches ())
        {
            source.append ("    set_key_color(").append (keySwitch).append (", ").append (KEY_SWITCH_COLORS[colorIndex % KEY_SWITCH_COLORS.length]).append (")  { ").append (createSafeComment (multisampleSource.getKeySwitchName (keySwitch.intValue ()))).append (" }\n");
            colorIndex++;
        }
        source.append ("end on\n");
        return Optional.of (source.toString ());
    }


    /**
     * Only printable ASCII characters are used in the comments. Curly braces would end the comment.
     *
     * @param text The text
     * @return The safe text
     */
    private static String createSafeComment (final String text)
    {
        final StringBuilder result = new StringBuilder ();
        for (final char c: text.toCharArray ())
            if (c == '{' || c == '}')
                result.append (c == '{' ? '(' : ')');
            else
                result.append (c >= 32 && c < 127 ? c : '_');
        return result.toString ();
    }
}
