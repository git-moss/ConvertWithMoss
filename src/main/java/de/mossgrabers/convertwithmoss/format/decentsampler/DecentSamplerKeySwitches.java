// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.decentsampler;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import de.mossgrabers.tools.XMLUtils;


/**
 * Reads the key-switches of a DecentSampler preset. DecentSampler has no dedicated key-switch
 * setting, a key-switch is a MIDI note whose bindings enable the groups of an articulation and
 * disable the groups of the other ones. Only MIDI notes whose bindings all enable or disable groups
 * (directly or via their tags) with a fixed value are recognized as key-switches. A group which is
 * enabled by several key-switches is played by all of them and therefore does not get a key-switch.
 * The names of the key-switches are taken from the options of a menu which enable the same groups.
 *
 * @author Jürgen Moßgraber
 */
final class DecentSamplerKeySwitches
{
    private final Map<Element, Integer> groupKeySwitches = new IdentityHashMap<> ();
    private final Map<Integer, String>  names            = new TreeMap<> ();
    private int                         bindingCount     = 0;


    /**
     * Read the key-switches of a preset.
     *
     * @param root The root element of the preset
     * @return The key-switches
     */
    static DecentSamplerKeySwitches read (final Element root)
    {
        final DecentSamplerKeySwitches keySwitches = new DecentSamplerKeySwitches ();
        final Element groupsElement = XMLUtils.getChildElementByName (root, DecentSamplerTag.GROUPS);
        final Element midiElement = XMLUtils.getChildElementByName (root, DecentSamplerTag.MIDI);
        if (groupsElement == null || midiElement == null)
            return keySwitches;
        final List<Element> groupElements = XMLUtils.getChildElementsByName (groupsElement, DecentSamplerTag.GROUP, false);

        // Find all notes which enable groups
        final Map<Integer, Set<Element>> keySwitchGroups = new TreeMap<> ();
        for (final Element noteElement: XMLUtils.getChildElementsByName (midiElement, DecentSamplerTag.MIDI_NOTE, false))
        {
            if (DecentSamplerUiState.isFalse (noteElement.getAttribute (DecentSamplerTag.ENABLED)))
                continue;
            final int note;
            try
            {
                note = Integer.parseInt (noteElement.getAttribute (DecentSamplerTag.MIDI_NOTE_NUMBER).trim ());
            }
            catch (final NumberFormatException _)
            {
                // Ranges of notes are not key-switches
                continue;
            }
            final List<Element> bindings = XMLUtils.getChildElementsByName (noteElement, DecentSamplerTag.BINDING, false);
            final Set<Element> enabledGroups = getEnabledGroups (bindings, groupElements);
            if (note < 0 || note > 127 || enabledGroups.isEmpty () || keySwitchGroups.containsKey (Integer.valueOf (note)))
                continue;
            keySwitchGroups.put (Integer.valueOf (note), enabledGroups);
            keySwitches.bindingCount += bindings.size ();
        }

        // Only groups which are enabled by exactly one key-switch get it
        final Map<Element, Integer> counts = new IdentityHashMap<> ();
        for (final Set<Element> enabledGroups: keySwitchGroups.values ())
            for (final Element groupElement: enabledGroups)
                counts.merge (groupElement, Integer.valueOf (1), Integer::sum);
        for (final Map.Entry<Integer, Set<Element>> entry: keySwitchGroups.entrySet ())
            for (final Element groupElement: entry.getValue ())
                if (counts.get (groupElement).intValue () == 1)
                    keySwitches.groupKeySwitches.put (groupElement, entry.getKey ());

        // Name the key-switches after the menu options which enable the same groups
        final Element uiElement = XMLUtils.getChildElementByName (root, DecentSamplerTag.UI);
        if (uiElement != null)
        {
            final NodeList menuElements = uiElement.getElementsByTagName (DecentSamplerTag.MENU);
            for (int i = 0; i < menuElements.getLength (); i++)
                for (final Element optionElement: XMLUtils.getChildElementsByName (menuElements.item (i), DecentSamplerTag.MENU_OPTION, false))
                {
                    final String name = optionElement.getAttribute (DecentSamplerTag.MENU_OPTION_NAME).trim ();
                    final Set<Element> enabledGroups = getEnabledGroups (XMLUtils.getChildElementsByName (optionElement, DecentSamplerTag.BINDING, false), groupElements);
                    if (name.isEmpty () || enabledGroups.isEmpty ())
                        continue;
                    for (final Map.Entry<Integer, Set<Element>> entry: keySwitchGroups.entrySet ())
                        if (entry.getValue ().equals (enabledGroups))
                            keySwitches.names.putIfAbsent (entry.getKey (), name);
                }
        }

        return keySwitches;
    }


    /**
     * Get the key-switch of a group.
     *
     * @param groupElement The group element
     * @return The MIDI note of the key-switch, -1 if the group is not selected by a key-switch
     */
    int getKeySwitch (final Element groupElement)
    {
        final Integer keySwitch = this.groupKeySwitches.get (groupElement);
        return keySwitch == null ? -1 : keySwitch.intValue ();
    }


    /**
     * Get the names of the key-switches.
     *
     * @return The names indexed by the MIDI note of the key-switch
     */
    Map<Integer, String> getNames ()
    {
        return Collections.unmodifiableMap (this.names);
    }


    /**
     * Get the number of MIDI bindings which are converted into key-switches.
     *
     * @return The number of bindings
     */
    int getBindingCount ()
    {
        return this.bindingCount;
    }


    /**
     * Get the groups which a list of bindings enables. All bindings must enable or disable groups
     * with a fixed value, otherwise they do something else and no group is returned.
     *
     * @param bindings The bindings
     * @param groupElements All group elements
     * @return The enabled groups in the order of the groups, empty if the bindings do not switch
     *         groups
     */
    private static Set<Element> getEnabledGroups (final List<Element> bindings, final List<Element> groupElements)
    {
        final Set<Element> enabledGroups = Collections.newSetFromMap (new IdentityHashMap<> ());
        if (bindings.isEmpty ())
            return enabledGroups;
        for (final Element binding: bindings)
        {
            if (!DecentSamplerTag.TRANSLATION_FIXED.equals (binding.getAttribute (DecentSamplerTag.TRANSLATION)) || DecentSamplerUiState.isFalse (binding.getAttribute (DecentSamplerTag.ENABLED)))
                return Collections.emptySet ();
            final String value = binding.getAttribute (DecentSamplerTag.TRANSLATION_VALUE).trim ();
            final boolean isEnabled = "true".equalsIgnoreCase (value) || "1".equals (value);
            if (!isEnabled && !DecentSamplerUiState.isFalse (value))
                return Collections.emptySet ();

            final List<Element> targets = getTargetGroups (binding, groupElements);
            if (targets == null)
                return Collections.emptySet ();
            if (isEnabled)
                enabledGroups.addAll (targets);
        }

        // Keep the order of the groups to be able to compare the sets of menu options
        final Set<Element> ordered = new LinkedHashSet<> ();
        for (final Element groupElement: groupElements)
            if (enabledGroups.contains (groupElement))
                ordered.add (groupElement);
        return ordered;
    }


    /**
     * Get the groups which a binding enables or disables.
     *
     * @param binding The binding
     * @param groupElements All group elements
     * @return The groups, null if the binding does not enable or disable groups
     */
    private static List<Element> getTargetGroups (final Element binding, final List<Element> groupElements)
    {
        final String type = binding.getAttribute (DecentSamplerTag.BINDING_TYPE);
        if (!DecentSamplerTag.TYPE_GENERAL.equals (type) && !DecentSamplerTag.TYPE_AMP.equals (type))
            return null;
        final String level = binding.getAttribute (DecentSamplerTag.BINDING_LEVEL);
        final String parameter = binding.getAttribute (DecentSamplerTag.BINDING_PARAMETER);

        // A tag is enabled for all groups which reference it
        if (DecentSamplerTag.LEVEL_TAG.equals (level))
        {
            if (!DecentSamplerTag.PARAMETER_ENABLED.equals (parameter) && !DecentSamplerTag.PARAMETER_TAG_ON.equals (parameter))
                return null;
            final String identifier = binding.getAttribute (DecentSamplerTag.BINDING_IDENTIFIER);
            return getTaggedGroups (identifier.isBlank () ? binding.getAttribute (DecentSamplerTag.TAGS_ATTRIBUTE) : identifier, groupElements);
        }

        if (!DecentSamplerTag.LEVEL_GROUP.equals (level) || !DecentSamplerTag.PARAMETER_ENABLED.equals (parameter))
            return null;
        final String tags = binding.getAttribute (binding.hasAttribute (DecentSamplerTag.GROUP_TAGS_ATTRIBUTE) ? DecentSamplerTag.GROUP_TAGS_ATTRIBUTE : DecentSamplerTag.TAGS_ATTRIBUTE);
        if (!tags.isBlank ())
            return getTaggedGroups (tags, groupElements);
        final String index = binding.getAttribute (binding.hasAttribute (DecentSamplerTag.GROUP_INDEX) ? DecentSamplerTag.GROUP_INDEX : DecentSamplerTag.BINDING_POSITION).trim ();
        try
        {
            final int groupIndex = index.isEmpty () ? 0 : (int) Double.parseDouble (index);
            return groupIndex < 0 || groupIndex >= groupElements.size () ? Collections.emptyList () : List.of (groupElements.get (groupIndex));
        }
        catch (final NumberFormatException _)
        {
            return null;
        }
    }


    /**
     * Get all groups which reference one of the given tags.
     *
     * @param tags The comma-separated tags
     * @param groupElements All group elements
     * @return The groups
     */
    private static List<Element> getTaggedGroups (final String tags, final List<Element> groupElements)
    {
        final List<String> tagNames = Arrays.stream (tags.split (",")).map (String::trim).filter (tag -> !tag.isEmpty ()).toList ();
        return groupElements.stream ().filter (groupElement -> Arrays.stream (groupElement.getAttribute (DecentSamplerTag.TAGS_ATTRIBUTE).split (",")).map (String::trim).anyMatch (tagNames::contains)).toList ();
    }
}
