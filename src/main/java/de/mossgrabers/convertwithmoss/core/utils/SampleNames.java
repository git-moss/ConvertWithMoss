// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.utils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.model.IFileBasedSampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.tools.FileUtils;


/**
 * Creates unique names for the samples of several multi-samples which are stored in one folder.
 *
 * @author Jürgen Moßgraber
 */
public class SampleNames
{
    /** The names of the samples by their key. */
    private final Map<String, String> names     = new HashMap<> ();
    /** The names in lower case. */
    private final Set<String>         usedNames = new HashSet<> ();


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
}
