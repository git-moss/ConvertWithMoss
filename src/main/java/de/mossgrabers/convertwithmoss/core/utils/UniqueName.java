// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.utils;

import java.util.function.Predicate;


/**
 * Creates unique file names.
 *
 * @author Jürgen Moßgraber
 */
public class UniqueName
{
    /**
     * Private constructor since this is a utility class.
     */
    private UniqueName ()
    {
        // Intentionally empty
    }


    /**
     * If the name is already used a number is added in front of the file ending, e.g. 'Kick
     * (2).wav'.
     *
     * @param name The name of the file, can contain a path
     * @param isUsed Checks if a name is already used
     * @return The unique name
     */
    public static String create (final String name, final Predicate<String> isUsed)
    {
        if (!isUsed.test (name))
            return name;

        final int dotPosition = name.lastIndexOf ('.');
        final boolean hasEnding = dotPosition > name.lastIndexOf ('/') + 1;
        final String prefix = hasEnding ? name.substring (0, dotPosition) : name;
        final String ending = hasEnding ? name.substring (dotPosition) : "";

        return addNumber (prefix, ending, isUsed);
    }


    /**
     * If the name is already used a number is added to its end, e.g. 'Song 1.5 (2)'.
     *
     * @param name The name, which has no file ending
     * @param isUsed Checks if a name is already used
     * @return The unique name
     */
    public static String createWithoutEnding (final String name, final Predicate<String> isUsed)
    {
        return isUsed.test (name) ? addNumber (name, "", isUsed) : name;
    }


    private static String addNumber (final String prefix, final String ending, final Predicate<String> isUsed)
    {
        int counter = 2;
        String uniqueName;
        do
        {
            uniqueName = prefix + " (" + counter + ")" + ending;
            counter++;
        } while (isUsed.test (uniqueName));
        return uniqueName;
    }
}
