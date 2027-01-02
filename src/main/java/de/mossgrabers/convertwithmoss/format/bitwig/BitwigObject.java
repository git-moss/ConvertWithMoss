// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;


/**
 * An object in a Bitwig file. It has a class and a list of fields. The files contain no names, both
 * are only identified by numbers, see {@link BitwigTag}.
 * <p>
 * The values of the fields are represented as follows: integers as Long, other numbers as Float and
 * Double, lists of objects as List and maps as Map. An object can be used several times, each one
 * is only stored once in the file.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigObject
{
    /** The types of the fields. */
    static final int          TYPE_INT8          = 0x01;
    static final int          TYPE_INT16         = 0x02;
    static final int          TYPE_INT32         = 0x03;
    static final int          TYPE_INT64         = 0x04;
    static final int          TYPE_BOOLEAN       = 0x05;
    static final int          TYPE_FLOAT         = 0x06;
    static final int          TYPE_DOUBLE        = 0x07;
    static final int          TYPE_STRING        = 0x08;
    static final int          TYPE_OBJECT        = 0x09;
    static final int          TYPE_NULL          = 0x0A;
    static final int          TYPE_REFERENCE     = 0x0B;
    static final int          TYPE_BYTES         = 0x0D;
    static final int          TYPE_INT_ARRAY     = 0x0F;
    static final int          TYPE_OBJECT_LIST   = 0x12;
    static final int          TYPE_OBJECT_MAP    = 0x14;
    static final int          TYPE_UUID          = 0x15;
    static final int          TYPE_COLOR         = 0x16;
    static final int          TYPE_FLOAT_ARRAY   = 0x17;
    static final int          TYPE_DOUBLE_ARRAY  = 0x18;
    static final int          TYPE_STRING_ARRAY  = 0x19;
    static final int          TYPE_OBJECT_STRING = 0x1A;

    /** The field of device chains and pads which contains their unique ID. */
    private static final int  UNIQUE_ID          = 0x2AB8;

    private final int         classID;
    private final List<Field> fields             = new ArrayList<> ();


    /**
     * An object together with a text.
     *
     * @param object The object, might be null
     * @param text The text
     */
    record ObjectString (BitwigObject object, String text)
    {
        // Intentionally empty
    }


    /**
     * A field of an object.
     */
    static class Field
    {
        final int id;
        final int type;
        Object    value;


        /**
         * Constructor.
         *
         * @param id The ID of the field
         * @param type The type of the field
         * @param value The value
         */
        Field (final int id, final int type, final Object value)
        {
            this.id = id;
            this.type = type;
            this.value = value;
        }
    }


    /**
     * Constructor.
     *
     * @param classID The ID of the class
     */
    BitwigObject (final int classID)
    {
        this.classID = classID;
    }


    /**
     * Get the ID of the class.
     *
     * @return The ID
     */
    public int getClassID ()
    {
        return this.classID;
    }


    /**
     * Get all fields.
     *
     * @return The fields in the order of the file
     */
    List<Field> getFields ()
    {
        return this.fields;
    }


    /**
     * Get an integer.
     *
     * @param fieldID The ID of the field
     * @param defaultValue The value to return if the field does not exist
     * @return The value
     */
    public int getInteger (final int fieldID, final int defaultValue)
    {
        return this.getValue (fieldID) instanceof final Number number ? number.intValue () : defaultValue;
    }


    /**
     * Get a floating point number.
     *
     * @param fieldID The ID of the field
     * @param defaultValue The value to return if the field does not exist
     * @return The value
     */
    public double getDouble (final int fieldID, final double defaultValue)
    {
        return this.getValue (fieldID) instanceof final Number number ? number.doubleValue () : defaultValue;
    }


    /**
     * Get a boolean.
     *
     * @param fieldID The ID of the field
     * @param defaultValue The value to return if the field does not exist
     * @return The value
     */
    public boolean getBoolean (final int fieldID, final boolean defaultValue)
    {
        return this.getValue (fieldID) instanceof final Boolean bool ? bool.booleanValue () : defaultValue;
    }


    /**
     * Get a text.
     *
     * @param fieldID The ID of the field
     * @return The text, empty if the field does not exist
     */
    public String getString (final int fieldID)
    {
        final Object value = this.getValue (fieldID);
        return value instanceof String || value instanceof UUID ? value.toString () : "";
    }


    /**
     * Get an object.
     *
     * @param fieldID The ID of the field
     * @return The object or null if it does not exist
     */
    public BitwigObject getObject (final int fieldID)
    {
        return this.getValue (fieldID) instanceof final BitwigObject object ? object : null;
    }


    /**
     * Get a list of objects, which can be modified.
     *
     * @param fieldID The ID of the field
     * @return The objects, empty if the field does not exist
     */
    @SuppressWarnings("unchecked")
    public List<BitwigObject> getObjects (final int fieldID)
    {
        return this.getValue (fieldID) instanceof final List<?> list ? (List<BitwigObject>) list : new ArrayList<> ();
    }


    /**
     * Get the values of a field which contains a color.
     *
     * @param fieldID The ID of the field
     * @return Red, green, blue and alpha in the range of [0..1], null if the field does not exist
     */
    public float [] getColor (final int fieldID)
    {
        return this.getValue (fieldID) instanceof final float [] color && color.length == 4 ? color : null;
    }


    /**
     * Get the object from a field which references an object together with a path.
     *
     * @param fieldID The ID of the field
     * @return The object, null if the field does not exist or if it is not set
     */
    public BitwigObject getTarget (final int fieldID)
    {
        return this.getValue (fieldID) instanceof ObjectString (final BitwigObject object, _) ? object : null;
    }


    /**
     * Set the object of a field which references an object together with a path. The path is not
     * modified.
     *
     * @param fieldID The ID of the field
     * @param target The object
     */
    public void setTarget (final int fieldID, final BitwigObject target)
    {
        if (this.getValue (fieldID) instanceof ObjectString (_, final String path))
            this.set (fieldID, new ObjectString (target, path));
    }


    /**
     * Get the objects from a field which contains an object for each user.
     *
     * @param fieldID The ID of the field
     * @return The objects, empty if the field does not exist
     */
    @SuppressWarnings("unchecked")
    public Collection<BitwigObject> getUserObjects (final int fieldID)
    {
        return this.getValue (fieldID) instanceof final Map<?, ?> map ? ((Map<String, BitwigObject>) map).values () : Collections.emptyList ();
    }


    /**
     * Set the value of an existing field. New fields cannot be added, since each class always has
     * the same ones.
     *
     * @param fieldID The ID of the field
     * @param value The value, needs to fit to the type of the field
     */
    public void set (final int fieldID, final Object value)
    {
        for (final Field field: this.fields)
            if (field.id == fieldID)
            {
                field.value = value instanceof final Integer number ? Long.valueOf (number.longValue ()) : value;
                return;
            }
        throw new IllegalArgumentException ("Class " + Integer.toHexString (this.classID) + " has no field " + Integer.toHexString (fieldID));
    }


    /**
     * Create a copy of this object and all objects which it contains. The IDs of device chains and
     * pads are replaced with new ones, since they need to be unique.
     *
     * @return The copy
     */
    public BitwigObject copy ()
    {
        return this.copy (new IdentityHashMap<> ());
    }


    /**
     * Create a copy of this object with a different class, which needs to have the same fields.
     *
     * @param newClassID The ID of the class
     * @return The copy
     */
    public BitwigObject copyAs (final int newClassID)
    {
        final BitwigObject result = new BitwigObject (newClassID);
        result.fields.addAll (this.copy ().fields);
        return result;
    }


    private BitwigObject copy (final Map<BitwigObject, BitwigObject> copies)
    {
        final BitwigObject existingCopy = copies.get (this);
        if (existingCopy != null)
            return existingCopy;
        final BitwigObject result = new BitwigObject (this.classID);
        copies.put (this, result);
        for (final Field field: this.fields)
            result.fields.add (new Field (field.id, field.type, field.id == UNIQUE_ID ? UUID.randomUUID () : copyValue (field.value, copies)));
        return result;
    }


    private static Object copyValue (final Object value, final Map<BitwigObject, BitwigObject> copies)
    {
        return switch (value)
        {
            case final BitwigObject object -> object.copy (copies);
            case final List<?> list -> {
                final List<Object> result = new ArrayList<> (list.size ());
                for (final Object element: list)
                    result.add (copyValue (element, copies));
                yield result;
            }
            case final Map<?, ?> map -> {
                final Map<Object, Object> result = new LinkedHashMap<> ();
                map.forEach ((key, element) -> result.put (key, copyValue (element, copies)));
                yield result;
            }
            case ObjectString (final BitwigObject object, final String text) -> new ObjectString (object == null ? null : object.copy (copies), text);
            // All other types are never modified
            case null, default -> value;
        };
    }


    private Object getValue (final int fieldID)
    {
        for (final Field field: this.fields)
            if (field.id == fieldID)
                return field.value;
        return null;
    }
}
