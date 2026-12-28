// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import de.mossgrabers.convertwithmoss.core.model.IFileBasedSampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.utils.UniqueName;
import de.mossgrabers.tools.FileUtils;


/**
 * Helper class to store the sample zones of several tracks in one project.
 *
 * @author Jürgen Moßgraber
 */
public class ZoneTools
{
    /** The names of the samples by their key. */
    private final Map<String, String> names     = new HashMap<> ();
    /** The names in lower case. */
    private final Set<String>         usedNames = new HashSet<> ();


    /**
     * The names of the zones are used as the names of the sample files. Zones which play the same
     * sample keep the same name but different samples need to have different names, also if they are
     * used by different tracks.
     *
     * @param zones The zones to rename
     * @param isTrimmed True if only the played part of a sample is stored. Zones which play
     *            different parts need different names as well
     */
    public void createUniqueNames (final List<ISampleZone> zones, final boolean isTrimmed)
    {
        for (final ISampleZone zone: zones)
        {
            final ISampleData sampleData = zone.getSampleData ().orElse (null);
            String key = sampleData instanceof final IFileBasedSampleData fileData && fileData.getFilename () != null ? fileData.getFilename () : zone.getName () + System.identityHashCode (sampleData);
            if (isTrimmed)
                key += "|" + zone.getStart () + "|" + zone.getStop ();
            zone.setName (this.names.computeIfAbsent (key, _ -> {
                final String name = UniqueName.createWithoutEnding (FileUtils.createSafeFilename (zone.getName ()), n -> this.usedNames.contains (n.toLowerCase (Locale.US)));
                this.usedNames.add (name.toLowerCase (Locale.US));
                return name;
            }));
        }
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
