// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.akai.mpc;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;


/**
 * Assigns the exclusive groups of a multi-sample to the mute groups of the MPC.
 *
 * @author Jürgen Moßgraber
 */
public class MPCMuteGroups
{
    /** The number of available mute groups, 0 is off. */
    public static final int             MAX_MUTE_GROUPS = 32;

    private final Map<Integer, Integer> muteGroups      = new HashMap<> ();


    /**
     * Constructor.
     *
     * @param multisampleSource The multi-sample which contains the exclusive groups to assign
     */
    public MPCMuteGroups (final IMultisampleSource multisampleSource)
    {
        final TreeSet<Integer> exclusiveGroups = new TreeSet<> ();
        for (final ISampleZone zone: multisampleSource.getAllSampleZones (false))
            if (zone.getExclusiveGroup () > 0)
                exclusiveGroups.add (Integer.valueOf (zone.getExclusiveGroup ()));
        if (exclusiveGroups.isEmpty ())
            return;

        // Keep the numbers if possible, otherwise number them consecutively. More than 32 different
        // groups cannot be stored
        final boolean keepNumbers = exclusiveGroups.last ().intValue () <= MAX_MUTE_GROUPS;
        int muteGroup = 1;
        for (final Integer exclusiveGroup: exclusiveGroups)
        {
            if (muteGroup > MAX_MUTE_GROUPS)
                break;
            this.muteGroups.put (exclusiveGroup, keepNumbers ? exclusiveGroup : Integer.valueOf (muteGroup));
            muteGroup++;
        }
    }


    /**
     * Get the mute group of a zone.
     *
     * @param zone The zone
     * @return The mute group in the range of [1..32] or 0 if the zone is not in a mute group
     */
    public int getMuteGroup (final ISampleZone zone)
    {
        return this.muteGroups.getOrDefault (Integer.valueOf (zone.getExclusiveGroup ()), Integer.valueOf (0)).intValue ();
    }
}
