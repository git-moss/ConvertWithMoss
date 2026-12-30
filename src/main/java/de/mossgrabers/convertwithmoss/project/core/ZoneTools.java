// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.utils.SampleNames;


/**
 * Helper class to store the sample zones of several tracks in one project.
 *
 * @author Jürgen Moßgraber
 */
public class ZoneTools
{
    private final SampleNames sampleNames = new SampleNames ();


    /**
     * The names of the zones are used as the names of the sample files. Zones which play the same
     * sample keep the same name but different samples need to have different names, also if they
     * are used by different tracks.
     *
     * @param zones The zones to rename
     * @param isTrimmed True if only the played part of a sample is stored. Zones which play
     *            different parts need different names as well
     */
    public void createUniqueNames (final List<ISampleZone> zones, final boolean isTrimmed)
    {
        this.sampleNames.createUniqueNames (zones, isTrimmed);
    }


    /**
     * Get the zones which are played by each pad of a drum kit.
     *
     * @param groups The groups with the zones
     * @param pads The position of the pad for each note
     * @return The zones by the position of the pad, pads without a zone are not contained
     */
    public static Map<Integer, List<ISampleZone>> getPadZones (final List<IGroup> groups, final Map<Integer, Integer> pads)
    {
        final Map<Integer, List<ISampleZone>> padZones = new TreeMap<> ();
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                for (int note = Math.max (0, zone.getKeyLow ()); note <= Math.min (127, zone.getKeyHigh ()); note++)
                {
                    final Integer pad = pads.get (Integer.valueOf (note));
                    if (pad != null)
                        padZones.computeIfAbsent (pad, _ -> new ArrayList<> ()).add (zone);
                }
        return padZones;
    }


    /**
     * Create a source for a pad which can only play 1 sample. Uses the zone of the highest
     * velocity.
     *
     * @param zones The zones of the pad
     * @return The source, contains 1 group with 1 zone
     */
    public static IMultisampleSource createPadSource (final List<ISampleZone> zones)
    {
        final ISampleZone zone = Collections.max (zones, Comparator.comparingInt (ISampleZone::getVelocityHigh));
        final IGroup group = new DefaultGroup ();
        group.addSampleZone (zone);
        final IMultisampleSource padSource = new DefaultMultisampleSource (null, new String []
        {
            zone.getName ()
        }, zone.getName ());
        padSource.setGroups (Collections.singletonList (group));
        return padSource;
    }


    /**
     * Get the value which most of the zones have.
     *
     * @param zones The zones
     * @param getter Gets the value of a zone
     * @return The value, 0 if there are no zones
     */
    public static double getCommonValue (final List<ISampleZone> zones, final ToDoubleFunction<ISampleZone> getter)
    {
        final Map<Double, Integer> counts = new HashMap<> ();
        double result = 0;
        int maximum = 0;
        for (final ISampleZone zone: zones)
        {
            final Double value = Double.valueOf (getter.applyAsDouble (zone));
            final int count = counts.merge (value, Integer.valueOf (1), Integer::sum).intValue ();
            if (count > maximum)
            {
                maximum = count;
                result = value.doubleValue ();
            }
        }
        return result;
    }


    /**
     * Check if there is a zone which has a different value.
     *
     * @param zones The zones
     * @param getter Gets the value of a zone
     * @param value The value to compare with
     * @param tolerance The maximum difference which is ignored
     * @return True if there is one
     */
    public static boolean hasOtherValue (final List<ISampleZone> zones, final ToDoubleFunction<ISampleZone> getter, final double value, final double tolerance)
    {
        return zones.stream ().anyMatch (zone -> Math.abs (getter.applyAsDouble (zone) - value) > tolerance);
    }
}
