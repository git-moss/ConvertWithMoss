// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.yamaha.ex5;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Library.Audio;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Library.Element;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Library.Layer;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Library.Voice;


/**
 * Distributes the zones of a multi-sample to the elements of a voice of the Yamaha EX5/EX5R/EX7.
 * Each of the up to 4 elements of a voice has only one set of envelopes, filters and LFOs and one
 * cross-fade for all layers of its wave, and the device plays only 2 layers of a wave at once. A
 * multi-sample which needs more is simplified step by step. If all zones have only one key, a drum
 * voice is created, which has one element for each key.
 *
 * @author Jürgen Moßgraber
 */
class Ex5VoiceBuilder
{
    /** The number of layers of a wave which are played at once. */
    private static final int        MAX_PLAYED_LAYERS   = 2;
    /** There were not more than 105 elements in the drum voices of the factory. */
    private static final int        MAX_DRUM_ELEMENTS   = 128;
    /** The offsets of the parameters which are compared to find similar settings. */
    private static final int [] []  COMPARED_PARAMETERS =
    {
        {
            17,
            21
        },
        {
            30,
            44
        },
        {
            49,
            59
        },
        {
            64,
            73
        },
        {
            74,
            91
        },
        {
            96,
            106
        }
    };
    /** The settings of the pitch key scaling. */
    private static final double []  PITCH_SCALINGS      =
    {
        1,
        0.5,
        0.2,
        0.1,
        0.05,
        0
    };

    private final List<Zone>        zones;
    private final Map<Zone, int []> splitRanges         = new IdentityHashMap<> ();
    private final boolean           isDrum;
    private final double            gainOffset;
    private final List<Element>     elements            = new ArrayList<> ();
    private int                     numLeftOut          = 0;
    private int                     numSettings         = 0;
    private int                     numUsedSettings     = 0;
    private boolean                 isRangeSimplified   = false;


    /**
     * A zone with its converted audio.
     *
     * @param zone The zone
     * @param audio The audio: one for mono and 2 for stereo
     * @param tuning The tuning in semi-tones which compensates the sample rate
     * @param playMode The flags of the play mode
     * @param duration The duration of the sample in seconds if it is played with the lowest key
     */
    record Zone (ISampleZone zone, List<Audio> audio, double tuning, int playMode, double duration)
    {
        // Intentionally empty
    }


    /**
     * The settings which all zones of an element have in common.
     *
     * @param parameters The settings of the envelopes, filter and LFO
     * @param ranges The key range, key cross-fade, velocity range, velocity cross-fade, pitch key
     *            scaling and its center key
     */
    private record Settings (ByteBuffer parameters, List<Integer> ranges)
    {
        // Intentionally empty
    }


    /**
     * The zones of a wave and how many of their layers are played by each key and velocity.
     *
     * @param settings The settings
     * @param zones The zones
     * @param numPlayed The number of played layers for each key and velocity
     */
    private record Part (Settings settings, List<Zone> zones, int [] [] numPlayed)
    {
        /** {@inheritDoc} */
        @Override
        public boolean equals (final Object obj)
        {
            if (this == obj)
                return true;
            if (obj == null || this.getClass () != obj.getClass ())
                return false;
            final Part other = (Part) obj;
            return Objects.equals (this.settings, other.settings) && Objects.equals (this.zones, other.zones) && Arrays.deepEquals (this.numPlayed, other.numPlayed);
        }


        /** {@inheritDoc} */
        @Override
        public int hashCode ()
        {
            final int result = Objects.hash (this.settings, this.zones);
            return 31 * result + Arrays.deepHashCode (this.numPlayed);
        }


        /** {@inheritDoc} */
        @Override
        public String toString ()
        {
            return "Part [settings=" + this.settings + ", zones=" + this.zones + ", numPlayed=" + Arrays.deepToString (this.numPlayed) + "]";
        }
    }


    /**
     * Constructor.
     *
     * @param zones The zones of the multi-sample
     */
    Ex5VoiceBuilder (final List<Zone> zones)
    {
        this.zones = zones;
        this.isDrum = isDrumKit (zones);
        for (final Zone zone: zones)
            this.splitRanges.put (zone, this.createSplitRange (zone));

        // The device can only lower the level
        double offset = 0;
        for (final Zone zone: zones)
        {
            final int [] range = this.getTrackingRange (zone);
            offset = Math.min (offset, -getGain (zone.zone (), Ex5ElementBuilder.getLoudestKey (zone.zone ().getAmplitudeKeyTracking (), range[0], range[1])));
        }
        this.gainOffset = offset;

        if (this.isDrum)
            this.createDrumElements ();
        else
            this.createWaveElements ();
    }


    /**
     * Create the voice.
     *
     * @param name The name of the voice
     * @param isMonophonic True if only one note is played at once
     * @return The voice
     */
    public Voice createVoice (final String name, final boolean isMonophonic)
    {
        final ISampleZone zone = this.zones.get (0).zone ();
        return new Voice (name, this.isDrum, isMonophonic, zone.getBendUp () / 100, zone.getBendDown () / 100, this.elements);
    }


    /**
     * Get the number of zones which are not played since too many zones overlap.
     *
     * @return The number of zones
     */
    public int getNumLeftOut ()
    {
        return this.numLeftOut;
    }


    /**
     * Get the number of different settings of the envelopes, filters and LFOs of the zones.
     *
     * @return The number
     */
    public int getNumSettings ()
    {
        return this.numSettings;
    }


    /**
     * Get the number of different settings of the envelopes, filters and LFOs which are used.
     *
     * @return The number
     */
    public int getNumUsedSettings ()
    {
        return this.numUsedSettings;
    }


    /**
     * Test if cross-fades were replaced by splits or a pitch key tracking was rounded.
     *
     * @return True if it was necessary
     */
    public boolean isRangeSimplified ()
    {
        return this.isRangeSimplified;
    }


    /**
     * Test if a multi-sample is a drum kit: each zone has only one key and there are several of
     * them.
     *
     * @param zones The zones
     * @return True if a drum voice can play them
     */
    private static boolean isDrumKit (final List<Zone> zones)
    {
        final Set<Integer> keys = new HashSet<> ();
        int numElements = 0;
        for (final Zone zone: zones)
        {
            if (getKeyLow (zone.zone ()) != getKeyHigh (zone.zone ()))
                return false;
            keys.add (Integer.valueOf (getKeyLow (zone.zone ())));
            numElements += zone.audio ().size ();
        }
        return keys.size () > 1 && numElements <= MAX_DRUM_ELEMENTS;
    }


    /**
     * Create one element for each zone (2 if it is stereo).
     */
    private void createDrumElements ()
    {
        for (final Zone zone: this.zones)
        {
            final ISampleZone sampleZone = zone.zone ();
            final int key = getKeyLow (sampleZone);
            final int [] range = this.splitRanges.get (zone);
            this.isRangeSimplified |= hasVelocityFade (sampleZone);
            final double tuning = zone.tuning () + sampleZone.getTuning () + (key - getKeyRoot (sampleZone)) * sampleZone.getKeyTracking ();
            final int steps = Math.clamp (Math.round (tuning * 128.0), -Ex5Laws.CENTER * 128, (Ex5Laws.CENTER - 1) * 128 + 63);
            final int coarse = Math.floorDiv (steps + 64, 128);
            for (int i = 0; i < zone.audio ().size (); i++)
            {
                final byte [] data = Ex5ElementBuilder.create (sampleZone, true, 0, key, key);
                data[1] = (byte) Math.round (Ex5Laws.dbToVolume (getGain (sampleZone, key) + this.gainOffset));
                // 0 is the panning by the key
                data[4] = (byte) Math.max (1, getPanning (zone, i));
                data[5] = (byte) zone.playMode ();
                data[6] = (byte) (Ex5Laws.CENTER + steps - coarse * 128);
                data[7] = (byte) (Ex5Laws.CENTER + coarse);
                data[9] = (byte) key;
                // The release of the key is ignored by a one-shot
                data[10] = (byte) (sampleZone.isOneShot () && sampleZone.getLoops ().isEmpty () ? 0 : 1);
                data[12] = (byte) range[2];
                data[13] = (byte) range[3];
                data[67] = (byte) Math.clamp (sampleZone.getExclusiveGroup (), 0, 127);
                this.elements.add (new Element (data, List.of (createLayer (zone, i, 0, key, key, range[2], range[3]))));
            }
        }
    }


    /**
     * Create up to 4 elements which play a wave. All cross-fades are kept if possible, otherwise
     * the ones of the keys and finally the ones of the velocities are replaced by a split.
     */
    private void createWaveElements ()
    {
        final List<ByteBuffer> parameters = this.createParameters ();
        this.numSettings = new HashSet<> (parameters).size ();
        for (int i = 0; i < 3; i++)
        {
            final boolean keepKeyFades = i == 0;
            final boolean keepVelocityFades = i < 2;
            final Optional<List<Part>> parts = this.createParts (parameters, keepKeyFades, keepVelocityFades);
            if (parts.isEmpty ())
                continue;

            for (final Zone zone: this.zones)
                this.isRangeSimplified |= !keepKeyFades && (hasKeyFade (zone.zone ()) || isScaled (zone.zone ())) || !keepVelocityFades && hasVelocityFade (zone.zone ());
            final Set<ByteBuffer> usedParameters = new HashSet<> ();
            for (final Part part: parts.get ())
            {
                usedParameters.add (part.settings ().parameters ());
                this.elements.add (this.createElement (part));
            }
            this.numUsedSettings = usedParameters.size ();
            return;
        }
    }


    /**
     * Create the settings of the envelopes, filter and LFO for all zones.
     *
     * @return The settings
     */
    private List<ByteBuffer> createParameters ()
    {
        // Use one duration for all one-shots since they would need different elements otherwise
        double oneShotTime = 0;
        for (final Zone zone: this.zones)
            if (zone.zone ().isOneShot ())
                oneShotTime = Math.max (oneShotTime, zone.duration ());
        final List<ByteBuffer> result = new ArrayList<> ();
        for (final Zone zone: this.zones)
        {
            final int [] range = this.getTrackingRange (zone);
            result.add (ByteBuffer.wrap (Ex5ElementBuilder.create (zone.zone (), false, oneShotTime, range[0], range[1])));
        }
        return result;
    }


    /**
     * Distribute the zones to waves. If there are too many different settings, the most similar
     * ones are combined.
     *
     * @param parameters The settings of the envelopes, filter and LFO of all zones
     * @param keepKeyFades True to keep the cross-fades of the keys and the pitch key scalings
     * @param keepVelocityFades True to keep the cross-fades of the velocities
     * @return The waves, empty if there are too many. This is not possible if nothing is kept,
     *         zones which are too many are left out then
     */
    private Optional<List<Part>> createParts (final List<ByteBuffer> parameters, final boolean keepKeyFades, final boolean keepVelocityFades)
    {
        final Map<Settings, List<Zone>> groups = new LinkedHashMap<> ();
        final Set<List<Integer>> ranges = new HashSet<> ();
        for (int i = 0; i < this.zones.size (); i++)
        {
            final Zone zone = this.zones.get (i);
            final List<Integer> range = this.createRanges (zone, keepKeyFades, keepVelocityFades);
            ranges.add (range);
            groups.computeIfAbsent (new Settings (parameters.get (i), range), _ -> new ArrayList<> ()).add (zone);
        }
        // Zones with different ranges cannot be combined
        if (ranges.size () > Ex5Library.MAX_VOICE_ELEMENTS)
            return Optional.empty ();

        final List<Settings []> pairs = createPairs (groups);
        int position = 0;
        while (true)
        {
            if (groups.size () <= Ex5Library.MAX_VOICE_ELEMENTS)
            {
                final List<Part> parts = this.createParts (groups);
                if (parts.size () <= Ex5Library.MAX_VOICE_ELEMENTS)
                    return Optional.of (parts);
            }

            // Combine the next 2 settings
            while (position < pairs.size () && !(groups.containsKey (pairs.get (position)[0]) && groups.containsKey (pairs.get (position)[1])))
                position++;
            if (position == pairs.size ())
                break;
            final Settings [] pair = pairs.get (position);
            final boolean keepFirst = groups.get (pair[0]).size () >= groups.get (pair[1]).size ();
            final List<Zone> moved = groups.remove (pair[keepFirst ? 1 : 0]);
            groups.get (pair[keepFirst ? 0 : 1]).addAll (moved);
        }

        if (keepKeyFades || keepVelocityFades)
            return Optional.empty ();
        final List<Part> parts = this.createParts (groups);
        final List<Part> removed = parts.subList (Ex5Library.MAX_VOICE_ELEMENTS, parts.size ());
        for (final Part part: removed)
            this.numLeftOut += part.zones ().size ();
        removed.clear ();
        return Optional.of (parts);
    }


    /**
     * Create all pairs of settings with the same ranges.
     *
     * @param groups The zones for each settings
     * @return The pairs, the most similar ones first
     */
    private static List<Settings []> createPairs (final Map<Settings, List<Zone>> groups)
    {
        if (groups.size () < 2)
            return Collections.emptyList ();
        final List<Settings> settings = new ArrayList<> (groups.keySet ());
        final List<Settings []> pairs = new ArrayList<> ();
        for (int i = 0; i < settings.size (); i++)
            for (int k = i + 1; k < settings.size (); k++)
                if (settings.get (i).ranges ().equals (settings.get (k).ranges ()))
                    pairs.add (new Settings []
                    {
                        settings.get (i),
                        settings.get (k)
                    });
        pairs.sort (Comparator.comparingInt (pair -> getDistance (pair[0].parameters (), pair[1].parameters ())));
        return pairs;
    }


    /**
     * Get the difference of 2 settings.
     *
     * @param parameters1 The first settings
     * @param parameters2 The second settings
     * @return The sum of the differences of all parameters
     */
    private static int getDistance (final ByteBuffer parameters1, final ByteBuffer parameters2)
    {
        int distance = 0;
        for (final int [] range: COMPARED_PARAMETERS)
            for (int i = range[0]; i <= range[1]; i++)
                distance += Math.abs ((parameters1.get (i) & 0xFF) - (parameters2.get (i) & 0xFF));
        return distance;
    }


    /**
     * Create one wave for each settings. It needs several ones if more layers overlap than the
     * device plays or if there are too many layers.
     *
     * @param groups The zones for each settings
     * @return The waves
     */
    private List<Part> createParts (final Map<Settings, List<Zone>> groups)
    {
        final List<Part> parts = new ArrayList<> ();
        for (final Map.Entry<Settings, List<Zone>> entry: groups.entrySet ())
        {
            final int first = parts.size ();
            for (final Zone zone: entry.getValue ())
            {
                boolean isAdded = false;
                for (int i = first; i < parts.size () && !isAdded; i++)
                    isAdded = this.addZone (parts.get (i), zone);
                if (isAdded)
                    continue;
                final Part part = new Part (entry.getKey (), new ArrayList<> (), new int [128] [128]);
                this.addZone (part, zone);
                parts.add (part);
            }
        }
        return parts;
    }


    /**
     * Add a zone to a wave if there is enough space.
     *
     * @param part The wave
     * @param zone The zone
     * @return True if it was added
     */
    private boolean addZone (final Part part, final Zone zone)
    {
        final int numLayers = zone.audio ().size ();
        // Use the number for stereo zones since their mixture with mono ones is rare
        if ((part.zones ().size () + 1) * MAX_PLAYED_LAYERS > Ex5Library.MAX_WAVE_LAYERS)
            return false;

        final int [] range = this.getLayerRange (zone, part.settings ().ranges ());
        for (int key = range[0]; key <= range[1]; key++)
            for (int velocity = range[2]; velocity <= range[3]; velocity++)
                if (part.numPlayed ()[key][velocity] + numLayers > MAX_PLAYED_LAYERS)
                    return false;
        for (int key = range[0]; key <= range[1]; key++)
            for (int velocity = range[2]; velocity <= range[3]; velocity++)
                part.numPlayed ()[key][velocity] += numLayers;
        part.zones ().add (zone);
        return true;
    }


    /**
     * Create the ranges of the element for a zone. If the zone does not have a cross-fade, it is
     * the full range, since the range of the layer is sufficient.
     *
     * @param zone The zone
     * @param keepKeyFades True to keep the cross-fade of the keys and the pitch key scaling
     * @param keepVelocityFades True to keep the cross-fade of the velocities
     * @return The ranges, see Settings
     */
    private List<Integer> createRanges (final Zone zone, final boolean keepKeyFades, final boolean keepVelocityFades)
    {
        final ISampleZone sampleZone = zone.zone ();
        int [] keys =
        {
            0,
            127,
            0
        };
        int scaling = 0;
        int centerKey = Ex5Laws.CENTER_KEY;
        if (keepKeyFades && isScaled (sampleZone))
        {
            // The scaled key selects the layer, therefore the range of the element is used
            final int [] range = this.splitRanges.get (zone);
            keys[0] = range[0];
            keys[1] = range[1];
            scaling = getPitchScaling (sampleZone);
            centerKey = getKeyRoot (sampleZone);
        }
        else if (keepKeyFades && hasKeyFade (sampleZone))
            keys = getFadeRange (getKeyLow (sampleZone), getKeyHigh (sampleZone), sampleZone.getNoteCrossfadeLow (), sampleZone.getNoteCrossfadeHigh (), 0);

        int [] velocities =
        {
            1,
            127,
            0
        };
        if (keepVelocityFades && hasVelocityFade (sampleZone))
            velocities = getFadeRange (getVelocityLow (sampleZone), getVelocityHigh (sampleZone), sampleZone.getVelocityCrossfadeLow (), sampleZone.getVelocityCrossfadeHigh (), 1);
        return List.of (Integer.valueOf (keys[0]), Integer.valueOf (keys[1]), Integer.valueOf (keys[2]), Integer.valueOf (velocities[0]), Integer.valueOf (velocities[1]), Integer.valueOf (velocities[2]), Integer.valueOf (scaling), Integer.valueOf (centerKey));
    }


    /**
     * Get the range of an element with a cross-fade. The device fades out next to the range and has
     * only one width for both ends, the layer ends the shorter one.
     *
     * @param low The lower end of the zone
     * @param high The upper end of the zone
     * @param fadeLow The width of the lower cross-fade
     * @param fadeHigh The width of the upper cross-fade
     * @param minimum The lowest possible value
     * @return The lower end, the upper end and the width
     */
    private static int [] getFadeRange (final int low, final int high, final int fadeLow, final int fadeHigh, final int minimum)
    {
        int lowerWidth = Math.clamp (fadeLow, 0, high - low);
        int upperWidth = Math.clamp (fadeHigh, 0, high - low);
        // Overlapping cross-fades meet in the middle
        final int overlap = low + lowerWidth - (high - upperWidth);
        if (overlap > 0)
        {
            lowerWidth = Math.max (0, lowerWidth - overlap / 2);
            upperWidth = Math.max (0, high - low - lowerWidth);
        }
        return new int []
        {
            lowerWidth > 0 ? low + lowerWidth : minimum,
            upperWidth > 0 ? high - upperWidth : 127,
            Math.max (lowerWidth, upperWidth)
        };
    }


    /**
     * Get the ranges of a zone if its cross-fades are replaced by splits in their middle.
     *
     * @param zone The zone
     * @return The lowest and highest key and the lowest and highest velocity
     */
    private int [] createSplitRange (final Zone zone)
    {
        final ISampleZone sampleZone = zone.zone ();
        final int [] result =
        {
            getSplitLow (sampleZone, true),
            this.getSplitHigh (sampleZone, true),
            getSplitLow (sampleZone, false),
            this.getSplitHigh (sampleZone, false)
        };
        for (int i = 0; i < 4; i += 2)
            if (result[i] > result[i + 1])
            {
                result[i] = getLow (sampleZone, i == 0);
                result[i + 1] = getHigh (sampleZone, i == 0);
            }
        return result;
    }


    /**
     * Get the lower end of the key or velocity range of a zone in the middle of its cross-fade.
     *
     * @param zone The zone
     * @param isKey True for the keys, false for the velocities
     * @return The lower end
     */
    private static int getSplitLow (final ISampleZone zone, final boolean isKey)
    {
        final int fade = Math.max (0, isKey ? zone.getNoteCrossfadeLow () : zone.getVelocityCrossfadeLow ());
        return getLow (zone, isKey) + fade - fade / 2;
    }


    /**
     * Get the upper end of the key or velocity range of a zone in the middle of its cross-fade.
     * This is directly below the zone which fades in.
     *
     * @param zone The zone
     * @param isKey True for the keys, false for the velocities
     * @return The upper end
     */
    private int getSplitHigh (final ISampleZone zone, final boolean isKey)
    {
        final int fade = Math.max (0, isKey ? zone.getNoteCrossfadeHigh () : zone.getVelocityCrossfadeHigh ());
        final int high = getHigh (zone, isKey);
        final int middle = high - fade / 2;
        if (fade == 0)
            return high;
        // The number of common keys differs by 1 between the formats
        for (final Zone other: this.zones)
        {
            final ISampleZone otherZone = other.zone ();
            final boolean isOverlapping = getLow (otherZone, !isKey) <= getHigh (zone, !isKey) && getLow (zone, !isKey) <= getHigh (otherZone, !isKey);
            if (isOverlapping && getLow (otherZone, isKey) > getLow (zone, isKey) && getSplitLow (otherZone, isKey) == middle)
                return middle - 1;
        }
        return middle;
    }


    /**
     * Get the lower end of the key or velocity range of a zone.
     *
     * @param zone The zone
     * @param isKey True for the keys, false for the velocities
     * @return The lower end
     */
    private static int getLow (final ISampleZone zone, final boolean isKey)
    {
        return isKey ? getKeyLow (zone) : getVelocityLow (zone);
    }


    /**
     * Get the upper end of the key or velocity range of a zone.
     *
     * @param zone The zone
     * @param isKey True for the keys, false for the velocities
     * @return The upper end
     */
    private static int getHigh (final ISampleZone zone, final boolean isKey)
    {
        return isKey ? getKeyHigh (zone) : getVelocityHigh (zone);
    }


    /**
     * Get the range of the layer of a zone.
     *
     * @param zone The zone
     * @param ranges The ranges of the element
     * @return The lowest and highest key and the lowest and highest velocity
     */
    private int [] getLayerRange (final Zone zone, final List<Integer> ranges)
    {
        final ISampleZone sampleZone = zone.zone ();
        final int [] result = this.splitRanges.get (zone).clone ();
        if (ranges.get (6).intValue () > 0)
        {
            result[0] = 0;
            result[1] = 127;
        }
        else if (ranges.get (2).intValue () > 0)
        {
            result[0] = getKeyLow (sampleZone);
            result[1] = getKeyHigh (sampleZone);
        }
        if (ranges.get (5).intValue () > 0)
        {
            result[2] = getVelocityLow (sampleZone);
            result[3] = getVelocityHigh (sampleZone);
        }
        return result;
    }


    /**
     * Create an element.
     *
     * @param part The wave
     * @return The element
     */
    private Element createElement (final Part part)
    {
        final List<Integer> ranges = part.settings ().ranges ();
        final byte [] data = part.settings ().parameters ().array ().clone ();
        data[9] = ranges.get (0).byteValue ();
        data[10] = ranges.get (1).byteValue ();
        data[11] = ranges.get (2).byteValue ();
        data[12] = ranges.get (3).byteValue ();
        data[13] = ranges.get (4).byteValue ();
        data[14] = ranges.get (5).byteValue ();
        data[30] = ranges.get (6).byteValue ();
        data[31] = ranges.get (7).byteValue ();

        final Ex5Element element = new Ex5Element (0, data);
        final List<Layer> layers = new ArrayList<> ();
        for (final Zone zone: part.zones ())
        {
            final ISampleZone sampleZone = zone.zone ();
            // The layer adds what the level scaling of the element does not contain
            final int centerKey = (getKeyLow (sampleZone) + getKeyHigh (sampleZone)) / 2;
            final double gain = getGain (sampleZone, centerKey) + this.gainOffset - Ex5Laws.volumeToDb (element.getVolume (centerKey));
            final int [] range = this.getLayerRange (zone, ranges);
            for (int i = 0; i < zone.audio ().size (); i++)
                layers.add (createLayer (zone, i, Ex5Laws.dbToAttenuation (-gain), range[0], range[1], range[2], range[3]));
        }
        return new Element (data, layers);
    }


    /**
     * Create a layer for one channel of a zone.
     *
     * @param zone The zone
     * @param channel The channel
     * @param attenuation The attenuation
     * @param keyLow The lowest key
     * @param keyHigh The highest key
     * @param velocityLow The lowest velocity
     * @param velocityHigh The highest velocity
     * @return The layer
     */
    private static Layer createLayer (final Zone zone, final int channel, final int attenuation, final int keyLow, final int keyHigh, final int velocityLow, final int velocityHigh)
    {
        final ISampleZone sampleZone = zone.zone ();
        final boolean isFixedPitch = getPitchScaling (sampleZone) == PITCH_SCALINGS.length - 1;
        return new Layer (zone.audio ().get (channel), attenuation, Math.clamp (sampleZone.getExclusiveGroup (), 0, 127), keyLow, keyHigh, velocityLow, velocityHigh, getPanning (zone, channel), isFixedPitch ? -1 : getKeyRoot (sampleZone), sampleZone.getTuning () + zone.tuning (), zone.playMode ());
    }


    /**
     * Get the panning of one channel of a zone.
     *
     * @param zone The zone
     * @param channel The channel
     * @return The panning 0..127
     */
    private static int getPanning (final Zone zone, final int channel)
    {
        final double panning = Math.clamp (zone.zone ().getPanning (), -1.0, 1.0);
        if (zone.audio ().size () == 1)
            return Ex5Laws.CENTER + (int) Math.round (panning * 63.0);
        // The panning of a stereo sample moves the channel on the other side
        return channel == 0 ? (int) Math.round (Math.max (0, panning) * 127.0) : 127 + (int) Math.round (Math.min (0, panning) * 127.0);
    }


    /**
     * Get the gain of a zone at a key.
     *
     * @param zone The zone
     * @param key The key
     * @return The gain in dB
     */
    private static double getGain (final ISampleZone zone, final int key)
    {
        return zone.getGain () + zone.getAmplitudeKeyTracking () * (key - getKeyRoot (zone));
    }


    /**
     * Get the setting of the pitch key scaling which is closest to the key tracking of a zone.
     *
     * @param zone The zone
     * @return The index of the setting, the last one is a fixed pitch
     */
    private static int getPitchScaling (final ISampleZone zone)
    {
        int result = 0;
        for (int i = 1; i < PITCH_SCALINGS.length; i++)
            if (Math.abs (PITCH_SCALINGS[i] - zone.getKeyTracking ()) < Math.abs (PITCH_SCALINGS[result] - zone.getKeyTracking ()))
                result = i;
        return result;
    }


    /**
     * Test if a zone needs an element with a pitch key scaling. This is not necessary for 100% and
     * a fixed pitch.
     *
     * @param zone The zone
     * @return True if it is needed
     */
    private static boolean isScaled (final ISampleZone zone)
    {
        final int scaling = getPitchScaling (zone);
        return scaling > 0 && scaling < PITCH_SCALINGS.length - 1;
    }


    /**
     * Test if a zone has a cross-fade of the keys.
     *
     * @param zone The zone
     * @return True if there is one
     */
    private static boolean hasKeyFade (final ISampleZone zone)
    {
        return zone.getNoteCrossfadeLow () > 0 || zone.getNoteCrossfadeHigh () > 0;
    }


    /**
     * Test if a zone has a cross-fade of the velocities.
     *
     * @param zone The zone
     * @return True if there is one
     */
    private static boolean hasVelocityFade (final ISampleZone zone)
    {
        return zone.getVelocityCrossfadeLow () > 0 || zone.getVelocityCrossfadeHigh () > 0;
    }


    /**
     * Get the key range of all zones which have the same key tracking of the volume and the cutoff
     * as a zone. They can share the scalings of an element.
     *
     * @param zone The zone
     * @return The lowest and the highest key
     */
    private int [] getTrackingRange (final Zone zone)
    {
        final int [] range =
        {
            getKeyLow (zone.zone ()),
            getKeyHigh (zone.zone ())
        };
        if (this.isDrum)
            return range;
        for (final Zone other: this.zones)
            if (other.zone ().getAmplitudeKeyTracking () == zone.zone ().getAmplitudeKeyTracking () && getCutoffKeyTracking (other.zone ()) == getCutoffKeyTracking (zone.zone ()))
            {
                range[0] = Math.min (range[0], getKeyLow (other.zone ()));
                range[1] = Math.max (range[1], getKeyHigh (other.zone ()));
            }
        return range;
    }


    /**
     * Get the key tracking of the cutoff of a zone.
     *
     * @param zone The zone
     * @return The key tracking, 0 without a filter
     */
    private static double getCutoffKeyTracking (final ISampleZone zone)
    {
        return zone.getFilter ().isPresent () ? zone.getFilter ().get ().getCutoffKeyTracking () : 0;
    }


    /**
     * Get the lowest key of a zone.
     *
     * @param zone The zone
     * @return The key
     */
    static int getKeyLow (final ISampleZone zone)
    {
        return Math.clamp (zone.getKeyLow (), 0, 127);
    }


    /**
     * Get the highest key of a zone.
     *
     * @param zone The zone
     * @return The key
     */
    static int getKeyHigh (final ISampleZone zone)
    {
        return Math.clamp (zone.getKeyHigh (), getKeyLow (zone), 127);
    }


    /**
     * Get the root key of a zone.
     *
     * @param zone The zone
     * @return The root key, the lowest key of the zone if it is not set
     */
    static int getKeyRoot (final ISampleZone zone)
    {
        return Math.clamp (zone.getKeyRoot () < 0 ? zone.getKeyLow () : zone.getKeyRoot (), 0, 127);
    }


    /**
     * Get the lowest velocity of a zone.
     *
     * @param zone The zone
     * @return The velocity
     */
    private static int getVelocityLow (final ISampleZone zone)
    {
        return Math.clamp (zone.getVelocityLow (), 1, 127);
    }


    /**
     * Get the highest velocity of a zone.
     *
     * @param zone The zone
     * @return The velocity
     */
    private static int getVelocityHigh (final ISampleZone zone)
    {
        return Math.clamp (zone.getVelocityHigh (), getVelocityLow (zone), 127);
    }
}
