// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.util.HashMap;
import java.util.Map;


/**
 * Access to the parameters of a Bitwig device or modulator by their name.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigParameters
{
    private final Map<String, BitwigObject> parameters = new HashMap<> ();


    /**
     * Constructor.
     *
     * @param owner The device or modulator
     * @param contentsID The ID of the field which contains the parameters
     */
    public BitwigParameters (final BitwigObject owner, final int contentsID)
    {
        final BitwigObject contents = owner.getObject (contentsID);
        if (contents != null)
            for (final BitwigObject parameter: contents.getObjects (BitwigTag.PARAMETERS))
                if (parameter != null)
                    this.parameters.put (parameter.getString (BitwigTag.NAME), parameter);
    }


    /**
     * Get a parameter.
     *
     * @param name The name of the parameter
     * @return The parameter or null if it does not exist
     */
    public BitwigObject get (final String name)
    {
        return this.parameters.get (name);
    }


    /**
     * Get the floating point value of a parameter.
     *
     * @param name The name of the parameter
     * @param defaultValue The value to return if the parameter does not exist
     * @return The value
     */
    public double getDouble (final String name, final double defaultValue)
    {
        final BitwigObject parameter = this.parameters.get (name);
        return parameter == null ? defaultValue : parameter.getDouble (BitwigTag.VALUE_DOUBLE, defaultValue);
    }


    /**
     * Set the floating point value of a parameter.
     *
     * @param name The name of the parameter, must exist
     * @param value The value
     */
    public void setDouble (final String name, final double value)
    {
        this.parameters.get (name).set (BitwigTag.VALUE_DOUBLE, Double.valueOf (value));
    }
}
