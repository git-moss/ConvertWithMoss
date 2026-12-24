// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.synclavier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;

import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.enumeration.PlayLogic;


/**
 * The layout of one partial of a Synclavier Regen timbre. The patch list of a partial has up to 12
 * layers, each with its own keyboard map. The layer is selected either by the velocity or randomly
 * for each note. The velocity range of the whole partial - and its fades - is the crossfade window
 * of the partial. This class distributes the groups of a multi-sample to partials and layers.
 *
 * @author Jürgen Moßgraber
 */
final class SynclavierRegenPartial
{
    /** The maximum number of partials of a timbre. */
    static final int         MAX_PARTIALS      = 12;
    /** The maximum number of layers of the patch list of a partial. */
    static final int         MAX_LAYERS        = 12;
    /** The maximum number of patch list entries of a layer. */
    static final int         MAX_LAYER_ENTRIES = 128;

    /** The patch list entry gain covers -12 to 24 dB. */
    private static final int MAX_GAIN_SPREAD   = 36;


    /**
     * A sample zone with the key and velocity range it is written with.
     *
     * @param zone The zone
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param window The velocity window
     */
    record Entry (ISampleZone zone, int keyLow, int keyHigh, Window window)
    {
        /**
         * Constructor. Uses the ranges of the zone.
         *
         * @param zone The zone
         * @param keepFades False to replace the velocity fades with hard switches
         */
        private Entry (final ISampleZone zone, final boolean keepFades)
        {
            this (zone, Math.clamp (zone.getKeyLow (), 0, 127), zone.getKeyHigh () < 0 ? 127 : Math.min (127, zone.getKeyHigh ()), Window.create (zone, keepFades));
        }


        /**
         * Test if the entry can be played at all. E.g. the combination of the ranges of the presets
         * and instruments of a SoundFont may be empty.
         *
         * @return False if the key or velocity range is empty
         */
        private boolean isPlayable ()
        {
            return this.keyLow <= this.keyHigh && this.window.low () <= this.window.high ();
        }


        /**
         * Test if both entries would sound at the same time. Keys which are only shared to fade
         * from one entry to the other do not count.
         *
         * @param other The other entry
         * @return True if they overlap
         */
        private boolean overlaps (final Entry other)
        {
            return this.window.overlaps (other.window) && this.coreLow () <= other.coreHigh () && other.coreLow () <= this.coreHigh ();
        }


        /**
         * Get the lowest key which is not part of a fade.
         *
         * @return The key
         */
        private int coreLow ()
        {
            return Math.min (this.keyHigh, this.keyLow + Math.max (0, this.zone.getNoteCrossfadeLow ()));
        }


        /**
         * Get the highest key which is not part of a fade.
         *
         * @return The key
         */
        private int coreHigh ()
        {
            return Math.max (this.coreLow (), this.keyHigh - Math.max (0, this.zone.getNoteCrossfadeHigh ()));
        }
    }


    /**
     * A velocity window.
     *
     * @param low The lowest velocity
     * @param high The highest velocity
     * @param fadeIn The number of velocity steps to fade in at the lower end
     * @param fadeOut The number of velocity steps to fade out at the upper end
     */
    record Window (int low, int high, int fadeIn, int fadeOut)
    {
        /**
         * Create the velocity window of a zone.
         *
         * @param zone The zone
         * @param keepFades False to replace the fades with hard switches
         * @return The window
         */
        private static Window create (final ISampleZone zone, final boolean keepFades)
        {
            // A velocity of 0 is a note-off, therefore a range which starts at 1 is not a limit
            int low = zone.getVelocityLow () <= 1 ? 0 : Math.min (127, zone.getVelocityLow ());
            int high = zone.getVelocityHigh () < 0 ? 127 : Math.min (127, zone.getVelocityHigh ());
            if (low > high)
                return new Window (low, high, 0, 0);
            final int fadeIn = low == 0 ? 0 : Math.clamp (zone.getVelocityCrossfadeLow (), 0, high - low);
            final int fadeOut = high == 127 ? 0 : Math.clamp (zone.getVelocityCrossfadeHigh (), 0, high - low);
            if (keepFades)
                return new Window (low, high, fadeIn, fadeOut);

            // Switch in the middle of the fades instead
            if (fadeIn > 0)
                low += fadeIn / 2 + 1;
            if (fadeOut > 0)
                high -= (fadeOut + 1) / 2;
            return new Window (Math.min (low, high), high, 0, 0);
        }


        /**
         * Test if the window covers all velocities.
         *
         * @return True if it does
         */
        boolean isFull ()
        {
            return this.low == 0 && this.high == 127;
        }


        /**
         * Test if the window has at least one fade.
         *
         * @return True if it has
         */
        private boolean hasFades ()
        {
            return this.fadeIn > 0 || this.fadeOut > 0;
        }


        /**
         * Test if both windows contain the same velocity.
         *
         * @param other The other window
         * @return True if they overlap
         */
        private boolean overlaps (final Window other)
        {
            return this.low <= other.high && other.low <= this.high;
        }
    }


    /**
     * A layer of the patch list.
     *
     * @param velocityLow The lowest velocity (not used if the layers are selected randomly)
     * @param velocityHigh The highest velocity (not used if the layers are selected randomly)
     * @param entries The patch list entries of the layer
     */
    record Layer (int velocityLow, int velocityHigh, List<Entry> entries)
    {
        // Intentionally empty
    }


    private final List<Layer> layers;
    private final Window      window;
    private final boolean     isRandom;


    /**
     * Constructor.
     *
     * @param layers The layers of the patch list
     * @param window The velocity window of the whole partial
     * @param isRandom True if the layers are selected randomly
     */
    private SynclavierRegenPartial (final List<Layer> layers, final Window window, final boolean isRandom)
    {
        this.layers = layers;
        this.window = window;
        this.isRandom = isRandom;
    }


    /**
     * Get the layers of the patch list.
     *
     * @return The layers, at least one
     */
    List<Layer> getLayers ()
    {
        return this.layers;
    }


    /**
     * Get the velocity window of the whole partial.
     *
     * @return The window
     */
    Window getWindow ()
    {
        return this.window;
    }


    /**
     * Test if one of the layers is selected randomly for each note.
     *
     * @return True if random, otherwise the layer is selected by the velocity
     */
    boolean isRandom ()
    {
        return this.isRandom;
    }


    /**
     * Get all zones of the partial.
     *
     * @return The zones, each only once
     */
    List<ISampleZone> getZones ()
    {
        final Set<ISampleZone> zones = Collections.newSetFromMap (new IdentityHashMap<> ());
        final List<ISampleZone> result = new ArrayList<> ();
        for (final Layer layer: this.layers)
            for (final Entry entry: layer.entries ())
                if (zones.add (entry.zone ()))
                    result.add (entry.zone ());
        return result;
    }


    /**
     * Test if the zones of the partial have different envelopes or pannings. Since a partial has
     * only one of each, these differences cannot be stored.
     *
     * @return True if there are differences
     */
    boolean hasDifferentSettings ()
    {
        final List<ISampleZone> zones = this.getZones ();
        for (final ISampleZone zone: zones)
            if (!hasSameEnvelopeAndPanning (zones.get (0), zone))
                return true;
        return false;
    }


    /**
     * Counts the alternating zones which did not find a place in the partials.
     *
     * @param groups The groups from which the partials were created
     * @param partials The partials
     * @return The number of missing zones
     */
    static int countMissingAlternatives (final List<IGroup> groups, final List<SynclavierRegenPartial> partials)
    {
        final Set<ISampleZone> zones = Collections.newSetFromMap (new IdentityHashMap<> ());
        for (final SynclavierRegenPartial partial: partials)
            zones.addAll (partial.getZones ());
        int count = 0;
        for (final IGroup group: groups)
            for (final ISampleZone zone: group.getSampleZones ())
                if (zone.getPlayLogic () != PlayLogic.ALWAYS && new Entry (zone, true).isPlayable () && !zones.contains (zone))
                    count++;
        return count;
    }


    /**
     * Distributes the zones of the groups to partials. The result may contain more partials than a
     * timbre provides.
     *
     * @param groups The groups
     * @return The partials
     */
    static List<SynclavierRegenPartial> create (final List<IGroup> groups)
    {
        final List<SynclavierRegenPartial> partials = create (groups, true, Integer.MAX_VALUE);
        if (partials.size () <= MAX_PARTIALS)
            return partials;
        // Each velocity range with a fade needs its own partial but without the fades they can be
        // layers. A hard switch is better than missing ranges
        final List<SynclavierRegenPartial> partialsWithoutFades = create (groups, false, Integer.MAX_VALUE);
        List<SynclavierRegenPartial> result = partialsWithoutFades.size () < partials.size () ? partialsWithoutFades : partials;

        // Each velocity range with alternating zones needs its own partial as well, since the
        // layers are either selected by velocity or randomly. Use only the first alternative for as
        // many of them as necessary, less variation is better than missing ranges
        for (int maxRandomPartials = MAX_PARTIALS - 1; maxRandomPartials >= 0 && result.size () > MAX_PARTIALS; maxRandomPartials--)
        {
            final List<SynclavierRegenPartial> reducedPartials = create (groups, false, maxRandomPartials);
            if (reducedPartials.size () < result.size ())
                result = reducedPartials;
        }
        return result;
    }


    /**
     * Distributes the zones of the groups to partials.
     *
     * @param groups The groups
     * @param keepFades False to replace the velocity fades with hard switches
     * @param maxRandomPartials The maximum number of partials with randomly selected layers. Of all
     *            other alternating zones only the first alternative is used
     * @return The partials
     */
    private static List<SynclavierRegenPartial> create (final List<IGroup> groups, final boolean keepFades, final int maxRandomPartials)
    {
        final List<SynclavierRegenPartial> partials = new ArrayList<> ();
        final List<List<Entry>> sheets = new ArrayList<> ();

        // Zones which alternate with each other
        final List<List<Entry>> alternating = new ArrayList<> ();
        for (final IGroup group: groups)
        {
            final List<List<Entry>> groupSheets = new ArrayList<> ();
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final Entry entry = new Entry (zone, keepFades);
                if (!entry.isPlayable ())
                    continue;
                if (zone.getPlayLogic () == PlayLogic.ALWAYS)
                    addToSheet (groupSheets, entry);
                else
                    addAlternating (alternating, entry);
            }
            for (final List<Entry> sheet: groupSheets)
                splitToFit (sheet, sheets);
        }
        // If not all of them can be kept, prefer the ones with the most zones
        if (maxRandomPartials < alternating.size ())
            alternating.sort (Comparator.<List<Entry>> comparingInt (Collection::size).reversed ());
        for (final List<Entry> entries: alternating)
            createRandomPartial (entries, partials, sheets, partials.size () < maxRandomPartials);

        // Velocity layers become the layers of one partial
        merge (sheets, (first, second) -> isVelocityLayer (first) && isVelocityLayer (second) && hasSameSettings (first, second));
        // Many sources have one group per zone. Pack them only if necessary, first the ones which
        // do not lose any setting
        if (partials.size () + sheets.size () > MAX_PARTIALS)
            merge (sheets, SynclavierRegenPartial::hasSameSettings);
        if (partials.size () + sheets.size () > MAX_PARTIALS)
            merge (sheets, (_, _) -> true);

        for (final List<Entry> sheet: sheets)
            partials.add (createPartial (sheet));
        return partials;
    }


    /**
     * Creates a partial whose layers are selected by velocity.
     *
     * @param sheet The entries of the partial
     * @return The partial
     */
    private static SynclavierRegenPartial createPartial (final List<Entry> sheet)
    {
        final List<Layer> layers = createLayers (sheet);
        final Window first = sheet.get (0).window ();
        final Window window = first.hasFades () ? first : new Window (layers.get (0).velocityLow (), layers.get (layers.size () - 1).velocityHigh (), 0, 0);
        return new SynclavierRegenPartial (layers, window, false);
    }


    /**
     * Creates the velocity layers of a partial. Layers must not overlap, therefore a zone which
     * covers the velocity ranges of several other zones is added to several layers.
     *
     * @param sheet The entries of the partial
     * @return The layers sorted by their velocity range
     */
    private static List<Layer> createLayers (final List<Entry> sheet)
    {
        final TreeSet<Integer> limits = new TreeSet<> ();
        for (final Entry entry: sheet)
        {
            limits.add (Integer.valueOf (entry.window ().low ()));
            limits.add (Integer.valueOf (entry.window ().high () + 1));
        }

        final List<Layer> layers = new ArrayList<> ();
        int low = -1;
        for (final Integer limit: limits)
        {
            final int next = limit.intValue ();
            if (low >= 0)
            {
                final List<Entry> entries = new ArrayList<> ();
                for (final Entry entry: sheet)
                    if (entry.window ().low () <= low && entry.window ().high () >= next - 1)
                        entries.add (entry);
                if (!entries.isEmpty ())
                    layers.add (new Layer (low, next - 1, entries));
            }
            low = next;
        }
        return layers;
    }


    /**
     * Adds an entry to a sheet in which it does not sound together with another entry. Since a
     * partial has only one panning, a sheet with the same panning is preferred. This keeps e.g. the
     * left and right zones of split stereo samples in separate partials.
     *
     * @param sheets The sheets, a new one is added if necessary
     * @param entry The entry to add
     */
    private static void addToSheet (final List<List<Entry>> sheets, final Entry entry)
    {
        List<Entry> target = null;
        for (final List<Entry> sheet: sheets)
            if (isCombinable (sheet, Collections.singletonList (entry)))
            {
                if (hasSamePanning (sheet.get (0).zone (), entry.zone ()))
                {
                    sheet.add (entry);
                    return;
                }
                if (target == null)
                    target = sheet;
            }
        if (target == null)
        {
            target = new ArrayList<> ();
            sheets.add (target);
        }
        target.add (entry);
    }


    /**
     * Test if two lists of entries can share the patch list of a partial: No entries are played at
     * the same time and, since a partial has only one crossfade window, there are either no fades
     * or all windows are identical.
     *
     * @param first The first entries, which are combinable among each other
     * @param second The second entries, which are combinable among each other
     * @return True if they can be combined
     */
    private static boolean isCombinable (final List<Entry> first, final List<Entry> second)
    {
        final Window firstWindow = first.get (0).window ();
        final Window secondWindow = second.get (0).window ();
        if ((firstWindow.hasFades () || secondWindow.hasFades ()) && !firstWindow.equals (secondWindow))
            return false;
        for (final Entry entry1: first)
            for (final Entry entry2: second)
                if (entry1.overlaps (entry2))
                    return false;
        return true;
    }


    /**
     * Test if both zones have the same panning.
     *
     * @param first The first zone
     * @param second The second zone
     * @return True if identical
     */
    private static boolean hasSamePanning (final ISampleZone first, final ISampleZone second)
    {
        return Math.abs (first.getPanning () - second.getPanning ()) <= 0.005;
    }


    /**
     * Test if both zones have the same settings of the ones which exist only once per partial.
     *
     * @param first The first zone
     * @param second The second zone
     * @return True if the amplitude envelope and the panning are identical
     */
    private static boolean hasSameEnvelopeAndPanning (final ISampleZone first, final ISampleZone second)
    {
        return hasSamePanning (first, second) && first.getAmplitudeEnvelopeModulator ().getSource ().equals (second.getAmplitudeEnvelopeModulator ().getSource ());
    }


    /**
     * Test if the entries fit into the limits of one partial.
     *
     * @param sheet The entries
     * @return True if they fit
     */
    private static boolean fits (final List<Entry> sheet)
    {
        final List<Layer> layers = createLayers (sheet);
        return layers.size () <= MAX_LAYERS && !exceedsEntries (layers);
    }


    /**
     * Test if one of the layers has too many entries.
     *
     * @param layers The layers
     * @return True if there is one
     */
    private static boolean exceedsEntries (final List<Layer> layers)
    {
        for (final Layer layer: layers)
            if (layer.entries ().size () > MAX_LAYER_ENTRIES)
                return true;
        return false;
    }


    /**
     * Splits the entries until they fit into the limits of a partial.
     *
     * @param sheet The entries to split
     * @param results Where to add the parts
     */
    private static void splitToFit (final List<Entry> sheet, final List<List<Entry>> results)
    {
        final List<Layer> layers = createLayers (sheet);
        final boolean exceedsEntries = exceedsEntries (layers);
        if (layers.size () <= MAX_LAYERS && !exceedsEntries)
        {
            results.add (sheet);
            return;
        }

        // Split by velocity if a single key has already too many velocity ranges, otherwise the
        // number of layers is the result of different velocity ranges across the keyboard
        final boolean byVelocity = !exceedsEntries && getMaxEntriesOfKey (sheet) > MAX_LAYERS;
        final Comparator<Entry> byKey = Comparator.comparingInt (Entry::keyLow);
        final Comparator<Entry> byLow = Comparator.comparingInt (entry -> entry.window ().low ());
        final List<Entry> sorted = new ArrayList<> (sheet);
        sorted.sort (byVelocity ? byLow.thenComparing (byKey) : byKey.thenComparing (byLow));

        int split = sorted.size () / 2;
        if (byVelocity)
        {
            // Keep all keys of a velocity range together
            int candidate = split;
            while (candidate > 0 && sorted.get (candidate - 1).window ().low () == sorted.get (candidate).window ().low ())
                candidate--;
            if (candidate > 0)
                split = candidate;
        }
        splitToFit (new ArrayList<> (sorted.subList (0, split)), results);
        splitToFit (new ArrayList<> (sorted.subList (split, sorted.size ())), results);
    }


    /**
     * Get the highest number of entries which are mapped to the same key.
     *
     * @param sheet The entries
     * @return The number of entries
     */
    private static int getMaxEntriesOfKey (final List<Entry> sheet)
    {
        final int [] counts = new int [128];
        int max = 0;
        for (final Entry entry: sheet)
            for (int key = entry.keyLow (); key <= entry.keyHigh (); key++)
            {
                counts[key]++;
                max = Math.max (max, counts[key]);
            }
        return max;
    }


    /**
     * Merges the entries of as many partials as possible.
     *
     * @param sheets The entries of all partials, contains the merged ones afterwards
     * @param condition The condition which 2 of them must fulfill additionally to be merged
     */
    private static void merge (final List<List<Entry>> sheets, final BiPredicate<List<Entry>, List<Entry>> condition)
    {
        final List<List<Entry>> merged = new ArrayList<> ();
        for (final List<Entry> sheet: sheets)
        {
            boolean isMerged = false;
            for (int i = 0; i < merged.size () && !isMerged; i++)
            {
                final List<Entry> target = merged.get (i);
                if (!condition.test (target, sheet) || !isCombinable (target, sheet))
                    continue;
                final List<Entry> combined = new ArrayList<> (target);
                combined.addAll (sheet);
                if (fits (combined))
                {
                    merged.set (i, combined);
                    isMerged = true;
                }
            }
            if (!isMerged)
                merged.add (sheet);
        }
        sheets.clear ();
        sheets.addAll (merged);
    }


    /**
     * Test if all entries are limited to a velocity range without fades.
     *
     * @param sheet The entries
     * @return True if limited
     */
    private static boolean isVelocityLayer (final List<Entry> sheet)
    {
        for (final Entry entry: sheet)
            if (entry.window ().isFull () || entry.window ().hasFades ())
                return false;
        return true;
    }


    /**
     * Test if the entries can share the settings which exist only once per partial.
     *
     * @param first The first entries
     * @param second The second entries
     * @return True if the envelope and the panning are identical and the range of the gains can be
     *         stored. The tuning is no limit since whole semitones can be stored in the root key
     */
    private static boolean hasSameSettings (final List<Entry> first, final List<Entry> second)
    {
        final ISampleZone reference = first.get (0).zone ();
        double minGain = reference.getGain ();
        double maxGain = minGain;
        for (final List<Entry> sheet: List.of (first, second))
            for (final Entry entry: sheet)
            {
                final ISampleZone zone = entry.zone ();
                if (!hasSameEnvelopeAndPanning (reference, zone))
                    return false;
                minGain = Math.min (minGain, zone.getGain ());
                maxGain = Math.max (maxGain, zone.getGain ());
            }
        return maxGain - minGain <= MAX_GAIN_SPREAD;
    }


    /**
     * Adds an entry to the first list whose entries it alternates with.
     *
     * @param alternating The lists of alternating entries, a new one is added if necessary
     * @param entry The entry to add
     */
    private static void addAlternating (final List<List<Entry>> alternating, final Entry entry)
    {
        for (final List<Entry> entries: alternating)
            if (entries.get (0).window ().equals (entry.window ()) && !isSamePosition (entries, entry))
            {
                entries.add (entry);
                return;
            }
        final List<Entry> entries = new ArrayList<> ();
        entries.add (entry);
        alternating.add (entries);
    }


    /**
     * Two zones with the same position in the sequence are played together, therefore they do not
     * alternate with each other. Not all sources provide a position. In that case the left and
     * right zones of split stereo samples are detected by their panning.
     *
     * @param entries The entries to compare to
     * @param entry The entry to check
     * @return True if one of the entries is played together with the given one on the same keys
     */
    private static boolean isSamePosition (final List<Entry> entries, final Entry entry)
    {
        final int position = getPosition (entry);
        for (final Entry other: entries)
        {
            if (!other.overlaps (entry))
                continue;
            final int otherPosition = getPosition (other);
            if (position > 0 ? otherPosition == position : otherPosition <= 0 && isStereoPair (other.zone (), entry.zone ()))
                return true;
        }
        return false;
    }


    /**
     * Test if one of the zones is panned fully to the left and the other one fully to the right.
     *
     * @param first The first zone
     * @param second The second zone
     * @return True if panned to opposite sides
     */
    private static boolean isStereoPair (final ISampleZone first, final ISampleZone second)
    {
        return Math.min (first.getPanning (), second.getPanning ()) <= -0.99 && Math.max (first.getPanning (), second.getPanning ()) >= 0.99;
    }


    /**
     * Get the position of an entry in the sequence.
     *
     * @param entry The entry
     * @return The position starting with 1, less if there is none
     */
    private static int getPosition (final Entry entry)
    {
        return entry.zone ().getPlayLogic () == PlayLogic.ALWAYS ? -1 : entry.zone ().getSequencePosition ();
    }


    /**
     * Creates a partial which plays one of its layers randomly. Each layer is chosen with the same
     * probability for all keys, therefore keys with fewer alternatives repeat them.
     *
     * @param entries The entries which alternate, all have the same velocity window
     * @param partials Where to add the partial
     * @param sheets Where to add the entries if there are no alternatives
     * @param keepAlternatives False to use only the first alternative of each key
     */
    private static void createRandomPartial (final List<Entry> entries, final List<SynclavierRegenPartial> partials, final List<List<Entry>> sheets, final boolean keepAlternatives)
    {
        final TreeSet<Integer> limits = new TreeSet<> ();
        for (final Entry entry: entries)
        {
            limits.add (Integer.valueOf (entry.keyLow ()));
            limits.add (Integer.valueOf (entry.keyHigh () + 1));
        }

        // All alternatives of each key range
        final List<Integer> keys = new ArrayList<> (limits);
        final List<List<Entry>> ranges = new ArrayList<> ();
        int numberOfLayers = 1;
        for (int i = 0; i < keys.size () - 1; i++)
        {
            final int low = keys.get (i).intValue ();
            final int high = keys.get (i + 1).intValue () - 1;
            final List<Entry> alternatives = new ArrayList<> ();
            for (final Entry entry: entries)
                if (entry.keyLow () <= low && entry.keyHigh () >= high)
                    alternatives.add (new Entry (entry.zone (), low, high, entry.window ()));
            if (alternatives.isEmpty ())
                continue;
            alternatives.sort (Comparator.comparingInt (SynclavierRegenPartial::getPosition));
            ranges.add (alternatives);
            numberOfLayers = Math.min (MAX_LAYERS, leastCommonMultiple (numberOfLayers, alternatives.size ()));
        }

        if (numberOfLayers == 1)
        {
            final List<List<Entry>> singleSheets = new ArrayList<> ();
            for (final Entry entry: entries)
                addToSheet (singleSheets, entry);
            for (final List<Entry> sheet: singleSheets)
                splitToFit (sheet, sheets);
            return;
        }

        if (!keepAlternatives)
            numberOfLayers = 1;
        final List<Layer> layers = new ArrayList<> ();
        for (int i = 0; i < numberOfLayers; i++)
        {
            final Set<Entry> layerEntries = new LinkedHashSet<> ();
            Entry previous = null;
            for (final List<Entry> alternatives: ranges)
            {
                Entry entry = alternatives.get (i % alternatives.size ());
                // Join neighboring parts of the same zone again
                if (previous != null && previous.zone () == entry.zone () && previous.keyHigh () + 1 == entry.keyLow ())
                {
                    layerEntries.remove (previous);
                    entry = new Entry (entry.zone (), previous.keyLow (), entry.keyHigh (), entry.window ());
                }
                layerEntries.add (entry);
                previous = entry;
            }
            layers.add (new Layer (0, 127, new ArrayList<> (layerEntries)));
        }
        if (keepAlternatives)
            partials.add (new SynclavierRegenPartial (layers, entries.get (0).window (), true));
        else
            splitToFit (layers.get (0).entries (), sheets);
    }


    /**
     * Calculates the least common multiple.
     *
     * @param first The first number
     * @param second The second number
     * @return The least common multiple
     */
    private static int leastCommonMultiple (final int first, final int second)
    {
        int a = first;
        int b = second;
        while (b != 0)
        {
            final int rest = a % b;
            a = b;
            b = rest;
        }
        return first / a * second;
    }
}
