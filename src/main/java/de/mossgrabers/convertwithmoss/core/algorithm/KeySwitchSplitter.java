// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.algorithm;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.detector.DefaultMultisampleSource;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultSampleZone;


/**
 * Splits a multi-sample which uses key-switches into one multi-sample for each key-switch. This is
 * required for all formats which cannot store key-switches, otherwise all articulations would play
 * at the same time.
 *
 * @author Jürgen Moßgraber
 */
public class KeySwitchSplitter
{
    /**
     * Constructor.
     */
    protected KeySwitchSplitter ()
    {
        // Intentionally empty
    }


    /**
     * Splits the given multi-sample into one multi-sample for each key-switch. Each of them
     * contains the groups of its key-switch and all groups which do not depend on a key-switch
     * (e.g. release noises which are shared by all articulations), both in their original order.
     * The name of the multi-sample is extended by the name of the articulation. The key-switches
     * are removed from the groups. The groups of the given multi-sample are moved into the new
     * ones, therefore it must not be used afterwards.
     *
     * @param multisampleSource The multi-sample to split
     * @return The multi-samples, the one of the default key-switch first followed by the others in
     *         the order of their key-switches; only the given multi-sample if it has no
     *         key-switches
     */
    public static List<IMultisampleSource> split (final IMultisampleSource multisampleSource)
    {
        final List<IMultisampleSource> result = new ArrayList<> ();
        if (!multisampleSource.hasKeySwitches ())
        {
            result.add (multisampleSource);
            return result;
        }

        final int defaultKeySwitch = multisampleSource.findDefaultKeySwitch ();
        final List<Integer> keySwitches = new ArrayList<> (multisampleSource.getKeySwitches ());
        keySwitches.remove (Integer.valueOf (defaultKeySwitch));
        keySwitches.add (0, Integer.valueOf (defaultKeySwitch));

        // The key-switches of the groups are reset while splitting, therefore keep the original
        // ones
        final List<IGroup> groups = new ArrayList<> (multisampleSource.getGroups ());
        final int [] groupKeySwitches = new int [groups.size ()];
        for (int i = 0; i < groups.size (); i++)
            groupKeySwitches[i] = groups.get (i).getKeySwitch ();

        for (int i = 0; i < keySwitches.size (); i++)
        {
            final int keySwitch = keySwitches.get (i).intValue ();
            final String name = multisampleSource.getName () + " - " + multisampleSource.getKeySwitchName (keySwitch);
            final IMultisampleSource articulation = new DefaultMultisampleSource (multisampleSource.getSourceFile (), multisampleSource.getSubPath (), name);
            copySettings (multisampleSource, articulation);

            final List<IGroup> articulationGroups = new ArrayList<> ();
            for (int g = 0; g < groups.size (); g++)
            {
                final IGroup group = groups.get (g);
                if (groupKeySwitches[g] == keySwitch)
                {
                    group.setKeySwitch (-1);
                    articulationGroups.add (group);
                }
                // The groups without a key-switch are part of all articulations. Each articulation
                // gets its own copy since the creators change the zones while writing them
                else if (groupKeySwitches[g] < 0)
                    articulationGroups.add (i == 0 ? group : copyGroup (group));
            }
            articulation.setGroups (articulationGroups);
            result.add (articulation);
        }
        return result;
    }


    /**
     * Copy the metadata and the play settings of a multi-sample.
     *
     * @param source The multi-sample from which to copy
     * @param destination The multi-sample to which to copy
     */
    private static void copySettings (final IMultisampleSource source, final IMultisampleSource destination)
    {
        final IMetadata sourceMetadata = source.getMetadata ();
        final IMetadata destinationMetadata = destination.getMetadata ();
        destinationMetadata.setCategory (sourceMetadata.getCategory ());
        destinationMetadata.setCreator (sourceMetadata.getCreator ());
        destinationMetadata.setCreationDateTime (sourceMetadata.getCreationDateTime ());
        destinationMetadata.setDescription (sourceMetadata.getDescription ());
        destinationMetadata.setKeywords (sourceMetadata.getKeywords ());

        destination.setPolyphony (source.getPolyphony ());
        destination.setMonophonicLegato (source.isMonophonicLegato ());
        destination.setPortamentoTime (source.getPortamentoTime ());
    }


    /**
     * Create a copy of a group with copies of all of its zones. The zones of the copy reference the
     * same sample data.
     *
     * @param group The group to copy
     * @return The copy
     */
    private static IGroup copyGroup (final IGroup group)
    {
        final IGroup copy = new DefaultGroup (group.getName ());
        copy.copyAttributes (group);
        for (final ISampleZone zone: group.getSampleZones ())
        {
            final ISampleZone zoneCopy = new DefaultSampleZone (zone);
            final Optional<ISampleData> sampleData = zone.getSampleData ();
            if (sampleData.isPresent ())
                zoneCopy.setSampleData (sampleData.get ());
            copy.addSampleZone (zoneCopy);
        }
        return copy;
    }
}
