// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.synclavier;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.algorithm.MathUtils;
import de.mossgrabers.convertwithmoss.core.creator.AbstractCreator;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IEnvelopeModulator;
import de.mossgrabers.convertwithmoss.core.model.IFilter;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.settings.EmptySettingsUI;
import de.mossgrabers.convertwithmoss.file.AudioFileUtils;


/**
 * Creator for Synclavier Regen timbres. A timbre is written as a library folder which contains the
 * timbre text file (<i>NN-Entry.txt</i>), the referenced samples as obfuscated FLAC files
 * (<i>.sflc</i>, see {@link SynclavierRegenCodec}) and the two bank index files. The groups are
 * distributed to the partials and their layers (see {@link SynclavierRegenPartial}), a sample zone
 * becomes a patch list entry.
 *
 * @author Jürgen Moßgraber
 */
public class SynclavierRegenCreator extends AbstractCreator<EmptySettingsUI>
{
    private static final String              STRINGS                = "strings";
    private static final String              PERCUSSION             = "percussion";

    private static final String              DOUBLE_ZERO            = " 0 0 ";
    private static final String              LINE_FEED              = "\n";
    private static final String              FILTER_PREFIX          = "SynclavierTBPINoteFilter";
    // The octaves which the full depth of the model filter envelope covers
    private static final double              OCTAVES_FULL_DEPTH     = IEnvelope.MAX_ENVELOPE_DEPTH / 1200.0;
    private static final String              AMP_ENVELOPE_PREFIX    = "SynclavierPTPIVEnv";
    private static final String              PAN_PARAM              = "SynclavierPTPIPan";
    /** The partial pan is stored as an integer in the range [-63..63], 0 is centered. */
    private static final double              PAN_RANGE              = 63.0;
    private static final String              TIMBRE_VERSION         = "SynclavierVirtualInstrumentTimbreVersion000 7 12 24 16351 99 38";
    private static final String              SAMPLE_INDEX           = "mFilenameNoExt\tmTitle\tmComment\tmSampleRate\tmFrameLength\tmChannels\tmMIDIKey\tmFileHz\tmPitchTrack\tmMarkStart\tmTotalLen\tmLoopLen\tmLoopXfade\tmLoopBits\tmMedia\tmExtension\tmDLMLSB";
    private static final String              TIMBRE_INDEX           = "bankEntry\ttimbreName\ttimbreInfo\ttimbrePartials\ttimbreDLMLSB";
    /**
     * The Regen addresses the timbres of a library as 8 banks of 8, so a library holds 64 timbres.
     */
    private static final int                 MAX_TIMBRES            = 64;
    /** The entry index of a patch list entry contains the layer above the lowest 10 bits. */
    private static final int                 LAYER_FACTOR           = 1024;
    /** The value of the layer source which selects the layer randomly. */
    private static final int                 LAYER_SOURCE_RANDOM    = 2;
    /** The highest tuning of a patch list entry in semitones, up and down. */
    private static final double              MAX_ENTRY_TUNING       = 1.25;
    /** The pitch bend range of a timbre in semitones, if it is not stored. */
    private static final int                 DEFAULT_BEND_RANGE     = 2;
    /** The highest pitch bend range of the timbre, larger ones are set on the modulation slot. */
    private static final int                 MAX_TIMBRE_BEND_RANGE  = 25;
    /** The highest pitch bend range of a modulation slot (since firmware 1.20). */
    private static final int                 MAX_SLOT_BEND_RANGE    = 48;
    /** The Regen displays at most 220 characters of a library's Description.txt. */
    private static final int                 MAX_DESCRIPTION_LENGTH = 220;

    /**
     * Maps the ConvertWithMoss categories to the Regen's canonical category tags (see the Regen
     * manual, section 3.2 - Tags). Categories without a clear Regen equivalent are not listed and
     * fall back to the sanitized category name, so a category is always written as at least a
     * custom tag.
     */
    private static final Map<String, String> REGEN_CATEGORY_TAGS    = new HashMap<> ();
    static
    {
        REGEN_CATEGORY_TAGS.put ("bass", "bass");
        REGEN_CATEGORY_TAGS.put ("bell", "chime");
        REGEN_CATEGORY_TAGS.put ("brass", "brass");
        REGEN_CATEGORY_TAGS.put ("vocal", "vox");
        REGEN_CATEGORY_TAGS.put ("chromatic percussion", "chime");
        REGEN_CATEGORY_TAGS.put ("drone", "drone");
        REGEN_CATEGORY_TAGS.put ("drum", PERCUSSION);
        REGEN_CATEGORY_TAGS.put ("acoustic drum", PERCUSSION);
        REGEN_CATEGORY_TAGS.put ("clap", PERCUSSION);
        REGEN_CATEGORY_TAGS.put ("hi-hat", PERCUSSION);
        REGEN_CATEGORY_TAGS.put ("kick", PERCUSSION);
        REGEN_CATEGORY_TAGS.put ("snare", PERCUSSION);
        REGEN_CATEGORY_TAGS.put (PERCUSSION, PERCUSSION);
        REGEN_CATEGORY_TAGS.put ("ensemble", STRINGS);
        REGEN_CATEGORY_TAGS.put (STRINGS, STRINGS);
        REGEN_CATEGORY_TAGS.put ("fx", "sfx");
        REGEN_CATEGORY_TAGS.put ("destruction", "sfx");
        REGEN_CATEGORY_TAGS.put ("keyboard", "keys");
        REGEN_CATEGORY_TAGS.put ("piano", "keys");
        REGEN_CATEGORY_TAGS.put ("lead", "lead");
        REGEN_CATEGORY_TAGS.put ("monosynth", "lead");
        REGEN_CATEGORY_TAGS.put ("orchestral", "orchestral");
        REGEN_CATEGORY_TAGS.put ("organ", "organ");
        REGEN_CATEGORY_TAGS.put ("pad", "pad");
        REGEN_CATEGORY_TAGS.put ("pipe", "wind");
        REGEN_CATEGORY_TAGS.put ("winds", "wind");
        REGEN_CATEGORY_TAGS.put ("loops", "beatloop");
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public SynclavierRegenCreator (final INotifier notifier)
    {
        super ("Synclavier Regen", "SynclavierRegen", notifier, EmptySettingsUI.INSTANCE);
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsPresetLibraries ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        this.writeLibrary (destinationFolder, multisampleSource.getName (), Collections.singletonList (multisampleSource));
    }


    /** {@inheritDoc} */
    @Override
    public void createPresetLibrary (final File destinationFolder, final List<IMultisampleSource> multisampleSources, final String libraryName) throws IOException
    {
        final int total = multisampleSources.size ();
        if (total <= MAX_TIMBRES)
        {
            this.writeLibrary (destinationFolder, libraryName, multisampleSources);
            return;
        }

        // A Regen library holds at most 64 timbres (8 banks of 8), so a larger set is written as
        // several numbered libraries.
        final int parts = (total + MAX_TIMBRES - 1) / MAX_TIMBRES;
        this.notifier.log ("IDS_SYNCLAVIER_LIBRARY_SPLIT", Integer.toString (total), Integer.toString (parts));
        for (int part = 0; part < parts; part++)
        {
            final int from = part * MAX_TIMBRES;
            final int to = Math.min (from + MAX_TIMBRES, total);
            this.writeLibrary (destinationFolder, libraryName + " " + (part + 1), multisampleSources.subList (from, to));
        }
    }


    /**
     * Writes a Synclavier Regen library folder for the given multi-samples.
     *
     * @param destinationFolder The folder into which the library folder is created
     * @param libraryName The name of the library
     * @param multisampleSources The multi-samples to write (each becomes one timbre)
     * @throws IOException Could not write a file
     */
    private void writeLibrary (final File destinationFolder, final String libraryName, final List<IMultisampleSource> multisampleSources) throws IOException
    {
        final String safeLibraryName = SafeFileNames.create (libraryName);
        final File libraryFolder = createUniqueFolder (destinationFolder, safeLibraryName);
        this.notifier.log ("IDS_NOTIFY_STORING", libraryFolder.getAbsolutePath ());

        final Set<String> usedSampleNames = new HashSet<> ();
        // Maps a sample identity (name plus audio format) to the already written file base name, so
        // a sample which is used by several partials or timbres is stored only once - just like the
        // original banks share their samples
        final Map<String, String> writtenSamples = new HashMap<> ();
        final StringBuilder sampleIndex = new StringBuilder (SAMPLE_INDEX).append (LINE_FEED);
        final StringBuilder timbreIndex = new StringBuilder (TIMBRE_INDEX).append (LINE_FEED);

        for (int bankEntry = 0; bankEntry < multisampleSources.size (); bankEntry++)
        {
            final IMultisampleSource source = multisampleSources.get (bankEntry);
            final StringBuilder timbre = new StringBuilder ();

            final IMetadata metadata = source.getMetadata ();
            final String comment = flattenComment (metadata);
            timbre.append (flattenName (source.getName ())).append (LINE_FEED);
            timbre.append (comment).append (LINE_FEED);
            timbre.append (TIMBRE_VERSION).append (LINE_FEED);

            int partialMask = 0;
            // A timbre has at most 12 partials, but a partial holds up to 12 layers with a whole
            // keyboard map each in its patch list
            final List<IGroup> groups = source.getNonEmptyGroups (false);
            List<SynclavierRegenPartial> partials = SynclavierRegenPartial.create (groups);
            final int missingAlternatives = SynclavierRegenPartial.countMissingAlternatives (groups, partials);
            if (missingAlternatives > 0)
                this.notifier.log ("IDS_SYNCLAVIER_ALTERNATIVES_CAP", source.getName (), Integer.toString (missingAlternatives));
            if (partials.size () > SynclavierRegenPartial.MAX_PARTIALS)
            {
                this.notifier.logError ("IDS_SYNCLAVIER_PARTIAL_CAP", source.getName (), Integer.toString (partials.size ()));
                partials = partials.subList (0, SynclavierRegenPartial.MAX_PARTIALS);
            }
            for (final SynclavierRegenPartial regenPartial: partials)
                if (regenPartial.isRandom () && regenPartial.hasDifferentSettings ())
                {
                    this.notifier.log ("IDS_SYNCLAVIER_ALTERNATIVES_SETTINGS", source.getName ());
                    break;
                }
            appendFilter (timbre, source, groups);
            appendBendRange (timbre, groups);
            // A partial which does not play at all velocities is limited by its window on the
            // crossfade (dynamic) axis
            final boolean hasVelocityWindows = hasVelocityWindows (partials);
            if (hasVelocityWindows)
                timbre.append ("SynclavierTBPIDynEnvSrc 0 0 0 10").append (LINE_FEED);
            for (int partial = 0; partial < partials.size (); partial++)
            {
                final SynclavierRegenPartial regenPartial = partials.get (partial);
                final List<ISampleZone> zones = regenPartial.getZones ();
                // Volume and tuning are split into a shared per-partial part and a per-zone
                // remainder:
                // the patch entry gain field only reaches down to -12 dB and the tuning field only
                // spans
                // +-125 cents, so a deeper attenuation goes into the per-partial volume and whole
                // semitones go into the per-partial transpose (Tran), leaving the fine rest in the
                // entry.
                final double partialVolume = partialVolume (zones);
                final int partialTranspose = partialTranspose (zones);
                final List<String> sampleNames = new ArrayList<> ();
                for (final ISampleZone zone: zones)
                {
                    final Optional<ISampleData> sampleData = zone.getSampleData ();
                    if (sampleData.isEmpty ())
                        throw new IOException ("Empty sample data in zone: " + zone.getName ());
                    final IAudioMetadata audioMetadata = sampleData.get ().getAudioMetadata ();

                    final String identity = zone.getName () + "|" + audioMetadata.getNumberOfSamples () + "|" + audioMetadata.getSampleRate () + "|" + audioMetadata.getChannels ();
                    String sampleName = writtenSamples.get (identity);
                    if (sampleName == null)
                    {
                        sampleName = uniqueSampleName (usedSampleNames, zone.getName ());
                        writeSample (libraryFolder, sampleName, zone);
                        sampleIndex.append (sampleRow (sampleName, audioMetadata)).append (LINE_FEED);
                        writtenSamples.put (identity, sampleName);
                    }
                    sampleNames.add (sampleName);
                }
                appendLayers (timbre, partial, regenPartial, zones, sampleNames, safeLibraryName, partialVolume, partialTranspose);
                // The volume line also marks the partial as active (required for the partial
                // bit-mask)
                timbre.append ("SynclavierPTPIVolume ").append (partial).append (DOUBLE_ZERO).append (number (partialVolume)).append (LINE_FEED);
                timbre.append ("SynclavierPTPISynthMode ").append (partial).append (" 0 0 2").append (LINE_FEED);
                if (partialTranspose != 0)
                    timbre.append ("SynclavierPTPITran ").append (partial).append (DOUBLE_ZERO).append (number (partialTranspose)).append (LINE_FEED);
                // The pan is a per-partial setting, so use the average pan of the partial's zones
                final int pan = partialPan (zones);
                if (pan != 0)
                    timbre.append (PAN_PARAM).append (' ').append (partial).append (DOUBLE_ZERO).append (number (pan)).append (LINE_FEED);
                if (!zones.isEmpty ())
                    appendAmplitudeEnvelope (timbre, partial, zones.get (0));
                if (hasVelocityWindows)
                    appendVelocityWindow (timbre, partial, regenPartial.getWindow ());
                partialMask |= 1 << partial;
            }

            final String fileName = timbreFileName (bankEntry);
            try (final FileWriter writer = new FileWriter (new File (libraryFolder, fileName), StandardCharsets.UTF_8))
            {
                writer.write (timbre.toString ());
            }

            timbreIndex.append (bankEntry).append ('\t').append (flattenName (source.getName ())).append ('\t').append (comment).append ('\t').append (partialMask).append ("\t0").append (LINE_FEED);
        }

        writeTextFile (new File (libraryFolder, "_" + safeLibraryName + ".tsv"), sampleIndex.toString ());
        writeTextFile (new File (libraryFolder, "_TimbreIndex.tsv"), timbreIndex.toString ());
        // The library description is the combined (unique) descriptions of its timbres, exactly as
        // the
        // SF2 creator forms its library comment, but capped to the Regen's 220 character display
        // limit.
        // When none of the timbres has a description, no Description.txt is written and the device
        // shows
        // its own default.
        final Set<String> descriptions = new LinkedHashSet<> ();
        for (final IMultisampleSource multisampleSource: multisampleSources)
        {
            final String description = multisampleSource.getMetadata ().getDescription ();
            if (description != null && !description.isBlank ())
                descriptions.add (description.strip ());
        }
        final String libraryDescription = combineDescriptions (descriptions);
        if (!libraryDescription.isEmpty ())
            writeTextFile (new File (libraryFolder, "Description.txt"), libraryDescription + LINE_FEED);

        this.progress.notifyDone ();
    }


    /**
     * Appends the timbre-global note filter. The filter is taken from the source's global filter
     * (as set by e.g. the EXS24 detector) or, if there is none, from the first zone that carries a
     * filter (as set by e.g. the SFZ detector). This is the inverse of the filter mapping in
     * {@link SynclavierRegenDetector}.
     *
     * @param timbre The timbre text to append to
     * @param source The multi-sample source (checked for a global filter)
     * @param groups The partials (groups) of the timbre (checked for a per-zone filter)
     */
    private static void appendFilter (final StringBuilder timbre, final IMultisampleSource source, final List<IGroup> groups)
    {
        IFilter filter = source.getGlobalFilter ().orElse (null);
        if (filter == null)
            for (final IGroup group: groups)
            {
                for (final ISampleZone zone: group.getSampleZones ())
                {
                    final Optional<IFilter> optFilter = zone.getFilter ();
                    if (optFilter.isPresent ())
                    {
                        filter = optFilter.get ();
                        break;
                    }
                }
                if (filter != null)
                    break;
            }
        if (filter == null)
            return;

        appendGlobal (timbre, "Type", noteFilterTypeIndex (filter) / 255.0);

        // The contour of the note filter envelope is stored as levels in octaves relative to the
        // cutoff, which is its sustain level: the start level, the peak level at the end of the
        // attack and the end level the release heads to ('DecayDelta'). The model measures its
        // levels from the filter cutoff instead, so the cutoff is moved to the sustain level first
        // (the inverse of the mapping in the detector).
        final IEnvelopeModulator cutoffModulator = filter.getCutoffEnvelopeModulator ();
        final IEnvelope filterEnvelope = cutoffModulator.getSource ();
        final double depth = cutoffModulator.getDepth ();
        final boolean hasContour = !Double.isNaN (depth) && depth != 0;
        final double span = hasContour ? depth * OCTAVES_FULL_DEPTH : 0;
        final double sustain = hasContour ? levelOrDefault (filterEnvelope.getSustainLevel (), 0) : 0;
        appendGlobal (timbre, "Cutoff", MathUtils.normalizeCutoff (filter.getCutoff () * Math.pow (2, span * sustain)));
        appendGlobal (timbre, "Resonance", Math.clamp (filter.getResonance (), 0, 1));
        appendGlobal (timbre, "PitchTrack", filter.getCutoffKeyTracking ());
        if (hasContour)
        {
            appendGlobalDelta (timbre, "StartDelta", span * (levelOrDefault (filterEnvelope.getStartLevel (), 0) - sustain));
            appendGlobalDelta (timbre, "PeakDelta", span * (levelOrDefault (filterEnvelope.getHoldLevel (), 1) - sustain));
            appendGlobalDelta (timbre, "DecayDelta", span * (levelOrDefault (filterEnvelope.getEndLevel (), 0) - sustain));
        }
        appendGlobalTime (timbre, "Attack", filterEnvelope.getAttackTime ());
        appendGlobalTime (timbre, "Decay", filterEnvelope.getDecayTime ());
        appendGlobalTime (timbre, "Release", filterEnvelope.getReleaseTime ());
    }


    /**
     * Appends a level of the note filter contour. A level of zero is the cutoff itself and is not
     * written, like the Regen omits untouched parameters.
     *
     * @param timbre The timbre text to append to
     * @param key The parameter name
     * @param octaves The level in octaves relative to the cutoff
     */
    private static void appendGlobalDelta (final StringBuilder timbre, final String key, final double octaves)
    {
        if (Math.abs (octaves) >= 0.00005)
            appendGlobal (timbre, key, Math.clamp (octaves, -10, 10));
    }


    private static double levelOrDefault (final double level, final double defaultLevel)
    {
        return level < 0 ? defaultLevel : level;
    }


    /**
     * Appends the per-partial amplitude envelope (Delay, Attack to Peak, Initial Decay to Sustain,
     * Final Decay = release), the inverse of the amplitude envelope mapping in the detector.
     *
     * @param timbre The timbre text to append to
     * @param partial The partial index
     * @param zone The first zone of the partial (its envelope is used for the partial)
     */
    private static void appendAmplitudeEnvelope (final StringBuilder timbre, final int partial, final ISampleZone zone)
    {
        final IEnvelope envelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
        appendPartialTime (timbre, partial, "Delay", envelope.getDelayTime ());
        appendPartialTime (timbre, partial, "Attack", envelope.getAttackTime ());
        appendPartialTime (timbre, partial, "IDecay", envelope.getDecayTime ());
        appendPartialTime (timbre, partial, "FDecay", envelope.getReleaseTime ());
        final double peak = envelope.getHoldLevel ();
        appendPartial (timbre, partial, "Peak", peak < 0 ? 100.0 : Math.clamp (peak * 100.0, 0, 100));
        final double sustain = envelope.getSustainLevel ();
        appendPartial (timbre, partial, "Sust", sustain < 0 ? 100.0 : Math.clamp (sustain * 100.0, 0, 100));
    }


    /**
     * Appends the patch list of a partial: the source which selects the layer, the velocity range
     * of each layer and the entries of each layer.
     *
     * @param timbre The timbre text to append to
     * @param partial The partial index
     * @param regenPartial The layout of the partial
     * @param zones The zones of the partial
     * @param sampleNames The (safe) sample base names of the zones
     * @param libraryName The (safe) library name
     * @param partialVolume The shared per-partial volume (dB)
     * @param partialTranspose The shared per-partial transpose (semitones)
     * @throws IOException Could not read the audio metadata
     */
    private static void appendLayers (final StringBuilder timbre, final int partial, final SynclavierRegenPartial regenPartial, final List<ISampleZone> zones, final List<String> sampleNames, final String libraryName, final double partialVolume, final int partialTranspose) throws IOException
    {
        final Map<ISampleZone, String> names = new IdentityHashMap<> ();
        for (int i = 0; i < zones.size (); i++)
            names.put (zones.get (i), sampleNames.get (i));

        final List<SynclavierRegenPartial.Layer> layers = regenPartial.getLayers ();
        final boolean isRandom = regenPartial.isRandom ();
        if (isRandom)
            timbre.append ("SynclavierPTPILayerCode ").append (partial).append (DOUBLE_ZERO).append (LAYER_SOURCE_RANDOM).append (LINE_FEED);
        for (int layerIndex = 0; layerIndex < layers.size (); layerIndex++)
        {
            final SynclavierRegenPartial.Layer layer = layers.get (layerIndex);
            // The range of a single layer is already the crossfade window of the partial
            if (!isRandom && layers.size () > 1)
                timbre.append ("SynclavierPTPatchListVelocity ").append (partial).append (' ').append (layerIndex).append (' ').append (layer.velocityLow ()).append (' ').append (layer.velocityHigh ()).append (LINE_FEED);
            int entry = layerIndex * LAYER_FACTOR;
            for (final SynclavierRegenPartial.Entry layerEntry: layer.entries ())
            {
                final ISampleZone zone = layerEntry.zone ();
                final IAudioMetadata audioMetadata = zone.getSampleData ().orElseThrow (IOException::new).getAudioMetadata ();
                timbre.append (patchEntry (partial, entry, layerEntry, audioMetadata, libraryName, names.get (zone), partialVolume, partialTranspose)).append (LINE_FEED);
                entry++;
            }
        }
    }


    /**
     * Appends the pitch bend range of the timbre, if it is not the default of 2 semitones. There is
     * only one range for all zones and both directions, the bend up range of the first zone is
     * used.
     *
     * @param timbre The timbre text to append to
     * @param groups The groups of the source
     */
    private static void appendBendRange (final StringBuilder timbre, final List<IGroup> groups)
    {
        if (groups.isEmpty ())
            return;
        final double range = Math.clamp (Math.abs (groups.get (0).getSampleZones ().get (0).getBendUp ()) / 100.0, 0, MAX_SLOT_BEND_RANGE);
        if (range == DEFAULT_BEND_RANGE)
            return;
        timbre.append ("SynclavierTBPIBendDepth 0 0 0 ").append (number (Math.min (range, MAX_TIMBRE_BEND_RANGE))).append (LINE_FEED);
        // The first modulation slot routes the pitch bend to the tuning, its range has precedence
        if (range > MAX_TIMBRE_BEND_RANGE)
            timbre.append ("SynclavierEMPIBendDepth 0 0 0 ").append (Math.round (range)).append (LINE_FEED);
    }


    /**
     * Checks if at least one of the partials is restricted to a velocity sub-range.
     *
     * @param partials The partials
     * @return True if there is one
     */
    private static boolean hasVelocityWindows (final List<SynclavierRegenPartial> partials)
    {
        for (final SynclavierRegenPartial partial: partials)
            if (!partial.getWindow ().isFull ())
                return true;
        return false;
    }


    /**
     * Appends the per-partial crossfade window (XFStart/In/Out/End) that limits the partial to a
     * velocity range (the dynamic axis source is set to velocity for the whole timbre).
     *
     * @param timbre The timbre text to append to
     * @param partial The partial index
     * @param window The velocity window of the partial
     */
    private static void appendVelocityWindow (final StringBuilder timbre, final int partial, final SynclavierRegenPartial.Window window)
    {
        final int low = window.low ();
        final int high = window.high ();
        final int xfIn = Math.min (high, low + window.fadeIn ());
        final int xfOut = Math.max (xfIn, high - window.fadeOut ());
        timbre.append ("SynclavierPTPIXFStart ").append (partial).append (DOUBLE_ZERO).append (low).append (LINE_FEED);
        timbre.append ("SynclavierPTPIXFIn ").append (partial).append (DOUBLE_ZERO).append (xfIn).append (LINE_FEED);
        timbre.append ("SynclavierPTPIXFOut ").append (partial).append (DOUBLE_ZERO).append (xfOut).append (LINE_FEED);
        timbre.append ("SynclavierPTPIXFEnd ").append (partial).append (DOUBLE_ZERO).append (high).append (LINE_FEED);
    }


    /**
     * The Synclavier note-filter type index for a filter. The Regen note filter is multi-mode; the
     * type field selects one of six variants (value = index / 255): 1 = Low Pass 12 dB, 2 = High
     * Pass 12 dB, 3 = Band Pass 12 dB, 4 = Low Pass 24 dB, 5 = High Pass 24 dB, 6 = Band Pass 24 dB
     * (12 dB = 2-pole, 24 dB = 4-pole; recovered from the device firmware). A notch/band-rejection
     * filter has no Regen equivalent and falls back to low-pass.
     *
     * @param filter The filter
     * @return The type index 1..6
     */
    private static int noteFilterTypeIndex (final IFilter filter)
    {
        final int mode = switch (filter.getType ())
        {
            case HIGH_PASS -> 2;
            case BAND_PASS -> 3;
            default -> 1;
        };
        return mode + (filter.getPoles () >= 4 ? 3 : 0);
    }


    private static void appendGlobal (final StringBuilder timbre, final String key, final double value)
    {
        timbre.append (FILTER_PREFIX).append (key).append (" 0 0 0 ").append (number (value)).append (LINE_FEED);
    }


    private static void appendGlobalTime (final StringBuilder timbre, final String key, final double time)
    {
        if (time >= 0)
            appendGlobal (timbre, key, Math.clamp (time, 0, 30));
    }


    private static void appendPartial (final StringBuilder timbre, final int partial, final String key, final double value)
    {
        timbre.append (AMP_ENVELOPE_PREFIX).append (key).append (' ').append (partial).append (DOUBLE_ZERO).append (number (value)).append (LINE_FEED);
    }


    private static void appendPartialTime (final StringBuilder timbre, final int partial, final String key, final double time)
    {
        if (time >= 0)
            appendPartial (timbre, partial, key, Math.clamp (time, 0, 30));
    }


    /**
     * Computes the representative pan of a partial from the average panning of its zones. The
     * generic model stores panning per zone while a Synclavier partial has a single pan setting, so
     * the average of the partial's zones is used. Note that the panning of the group is
     * deliberately not used: all detectors flatten it into their sample zones, so the average
     * already contains it - together with the panning contributed by the zones themselves.
     *
     * @param zones The zones of the partial
     * @return The pan in the range [-63..63], 0 if centered
     */
    private static int partialPan (final List<ISampleZone> zones)
    {
        if (zones.isEmpty ())
            return 0;
        double sum = 0;
        for (final ISampleZone zone: zones)
            sum += zone.getPanning ();
        return (int) Math.round (Math.clamp (sum / zones.size (), -1, 1) * PAN_RANGE);
    }


    /**
     * Computes the shared per-partial volume (a dB attenuation) so that each zone's remaining gain
     * fits the patch entry gain field, whose floor is -12 dB. It is how far the quietest zone would
     * underflow that floor, clamped to the Regen partial-volume range of -50..0 dB. 0 for the
     * common case where no zone is below -12 dB.
     *
     * @param zones The zones of the partial
     * @return The per-partial volume in dB
     */
    private static double partialVolume (final List<ISampleZone> zones)
    {
        if (zones.isEmpty ())
            return 0;
        double minGain = Double.MAX_VALUE;
        for (final ISampleZone zone: zones)
            minGain = Math.min (minGain, zone.getGain ());
        return Math.clamp (Math.min (0, minGain + 12.0), -50, 0);
    }


    /**
     * Computes the shared per-partial transpose (whole semitones) from the average tuning of the
     * partial's zones. Only used when the tuning exceeds what the per-zone patch entry tuning field
     * can hold (+-125 cents); the per-zone fine remainder stays in the entry (see patchEntry for
     * zones which are too far away from the average). Clamped to the Regen range of -24..+24
     * semitones. 0 for the common case of a fine tuning.
     *
     * @param zones The zones of the partial
     * @return The per-partial transpose in semitones
     */
    private static int partialTranspose (final List<ISampleZone> zones)
    {
        if (zones.isEmpty ())
            return 0;
        double sum = 0;
        for (final ISampleZone zone: zones)
            sum += zone.getTuning ();
        final double average = sum / zones.size ();
        if (Math.abs (average) <= MAX_ENTRY_TUNING)
            return 0;
        return Math.clamp ((int) Math.round (average), -24, 24);
    }


    private static String number (final double value)
    {
        if (value == Math.rint (value) && !Double.isInfinite (value))
            return String.format (Locale.US, "%.1f", Double.valueOf (value));
        return String.format (Locale.US, "%.4f", Double.valueOf (value));
    }


    /**
     * Builds a patch list entry line for a zone.
     *
     * @param partial The partial (group) index
     * @param entry The entry index within the partial (including the layer)
     * @param partialEntry The sample zone and its key range
     * @param audioMetadata The audio meta data of the sample
     * @param libraryName The (safe) library name, used as the virtual folder prefix
     * @param sampleName The (safe) sample base name
     * @param partialVolume The shared per-partial volume (dB) that is written separately and
     *            therefore removed from this entry's gain
     * @param partialTranspose The shared per-partial transpose (semitones) that is written
     *            separately and therefore removed from this entry's tuning
     * @return The line
     */
    private static String patchEntry (final int partial, final int entry, final SynclavierRegenPartial.Entry partialEntry, final IAudioMetadata audioMetadata, final String libraryName, final String sampleName, final double partialVolume, final int partialTranspose)
    {
        final ISampleZone zone = partialEntry.zone ();
        final int frames = audioMetadata.getNumberOfSamples ();
        final int channels = Math.max (1, audioMetadata.getChannels ());
        final int sampleRate = audioMetadata.getSampleRate ();

        // Reverse the hardware laws: volume fraction from gain (dB) and tuning fraction from cents.
        // The
        // shared per-partial volume and transpose are removed first as they are written as their
        // own
        // per-partial lines (SynclavierPTPIVolume / SynclavierPTPITran)
        final double volumeFraction = Math.clamp ((zone.getGain () - partialVolume + 12.0) / 36.0, 0, 1);
        double tuning = zone.getTuning () - partialTranspose;
        int keyRoot = zone.getKeyRoot ();
        // The zones of a partial may have very different tunings. Whole semitones which exceed the
        // tuning field are moved to the root key: a lower root key plays the sample higher
        if (Math.abs (tuning) > MAX_ENTRY_TUNING)
        {
            final int movedKeyRoot = Math.clamp (keyRoot - Math.round (tuning), 0, 127);
            tuning += movedKeyRoot - keyRoot;
            keyRoot = movedKeyRoot;
        }
        final double tuneFraction = Math.clamp ((tuning * 100.0 + 125.0) / 250.0, 0, 1);

        final double startFraction = frames <= 0 ? 0 : Math.clamp (zone.getStart () / (double) frames, 0, 1);
        double endFraction = frames <= 0 || zone.getStop () <= 0 ? 1 : Math.clamp (zone.getStop () / (double) frames, 0, 1);
        if (endFraction <= startFraction)
            endFraction = 1;

        int loopBits = 0;
        double loopStartFraction = 0;
        double loopEndFraction = 1;
        final List<ISampleLoop> loops = zone.getLoops ();
        if (!loops.isEmpty () && frames > 0)
        {
            final ISampleLoop loop = loops.get (0);
            loopBits = loop.getCrossfade () > 0 ? 3 : 1;
            loopStartFraction = Math.clamp (loop.getStart () / (double) frames, 0, 1);
            loopEndFraction = Math.clamp (loop.getEnd () / (double) frames, 0, 1);
        }
        // One-shot: note-off is ignored and the sample is always played back to its end. Only the
        // values 4 (one-shot) and 5 (one-shot + loop) are documented, therefore the cross-fade bit
        // is not combined with the one-shot bit
        if (zone.isOneShot ())
            loopBits = loopBits == 0 ? 4 : 5;

        final StringBuilder sb = new StringBuilder ("SynclavierPTPatchListEntry ");
        sb.append (partial).append (' ').append (entry).append (' ');
        sb.append (partialEntry.keyLow ()).append (' ').append (partialEntry.keyHigh ()).append (' ').append (keyRoot).append (' ');
        sb.append (fraction (volumeFraction)).append (' ').append (fraction (tuneFraction)).append (' ');
        sb.append (fraction (startFraction)).append (' ').append (fraction (endFraction)).append (' ');
        sb.append (fraction (loopStartFraction)).append (' ').append (fraction (loopEndFraction)).append (' ');
        sb.append (loopBits).append (" 0 ").append (channels).append (' ').append (frames).append (' ').append (sampleRate).append (' ');
        sb.append (libraryName).append ('/').append (sampleName).append (".wav");
        return sb.toString ();
    }


    /**
     * Builds a row for the sample index TSV.
     *
     * @param sampleName The (safe) sample base name
     * @param audioMetadata The audio meta data of the sample
     * @return The row
     */
    private static String sampleRow (final String sampleName, final IAudioMetadata audioMetadata)
    {
        final StringBuilder sb = new StringBuilder (sampleName);
        // mTitle, mComment
        sb.append ("\t\t");
        sb.append ('\t').append (audioMetadata.getSampleRate ());
        sb.append ('\t').append (audioMetadata.getNumberOfSamples ());
        sb.append ('\t').append (Math.max (1, audioMetadata.getChannels ()));
        // mMIDIKey, mFileHz, mPitchTrack, mMarkStart, mTotalLen, mLoopLen, mLoopXfade, mLoopBits.
        // The loop is carried by the timbre's patch list entry, so the index loop columns stay 0.
        sb.append ("\t0\t0\t0\t0\t0\t0\t0\t0");
        // mMedia (3 = internal), mExtension, mDLMLSB
        sb.append ("\t3\t.sflc\t0");
        return sb.toString ();
    }


    /**
     * Encodes the sample of a zone as FLAC, obfuscates it and writes it as an SFLC file.
     *
     * @param libraryFolder The destination folder
     * @param sampleName The (safe) sample base name (also the obfuscation key)
     * @param zone The zone whose sample is written
     * @throws IOException Could not write the file
     */
    private static void writeSample (final File libraryFolder, final String sampleName, final ISampleZone zone) throws IOException
    {
        final Optional<ISampleData> sampleData = zone.getSampleData ();
        if (sampleData.isEmpty ())
            throw new IOException ("Empty sample data in zone: " + zone.getName ());
        final byte [] flacData = AudioFileUtils.compressToFLAC (sampleData.get ());
        final byte [] obfuscated = SynclavierRegenCodec.transform (flacData, sampleName);
        Files.write (new File (libraryFolder, sampleName + ".sflc").toPath (), obfuscated);
    }


    /**
     * Maps a bank entry index to the timbre file name. The mapping is
     * <code>NN = 10 * (be / 8 + 1) + be % 8 + 1</code>.
     *
     * @param bankEntry The bank entry index (starting at 0)
     * @return The file name (e.g. <i>11-Entry.txt</i>)
     */
    private static String timbreFileName (final int bankEntry)
    {
        final int nn = 10 * (bankEntry / 8 + 1) + bankEntry % 8 + 1;
        return nn + "-Entry.txt";
    }


    private static String uniqueSampleName (final Set<String> usedNames, final String name)
    {
        final String base = SafeFileNames.create (name);
        String candidate = base;
        int counter = 2;
        while (!usedNames.add (candidate.toLowerCase (Locale.US)))
        {
            candidate = base + "-" + counter;
            counter++;
        }
        return candidate;
    }


    /**
     * Combines several descriptions into one library description, newline-separated, respecting the
     * Regen's {@link #MAX_DESCRIPTION_LENGTH} character display limit. Whole descriptions are added
     * until the next one would exceed the limit; if the first description alone is too long it is
     * truncated.
     *
     * @param descriptions The individual (already stripped, non-blank) descriptions
     * @return The combined description, never longer than {@link #MAX_DESCRIPTION_LENGTH}
     *         characters
     */
    private static String combineDescriptions (final Set<String> descriptions)
    {
        final StringBuilder sb = new StringBuilder ();
        for (final String description: descriptions)
        {
            final int separator = sb.isEmpty () ? 0 : 1;
            if (sb.length () + separator + description.length () > MAX_DESCRIPTION_LENGTH)
            {
                // The first description alone exceeds the limit, so truncate it; otherwise stop
                // adding
                if (sb.isEmpty ())
                    sb.append (description, 0, MAX_DESCRIPTION_LENGTH);
                break;
            }
            if (separator > 0)
                sb.append ('\n');
            sb.append (description);
        }
        return sb.toString ();
    }


    /**
     * Replaces tabs and line breaks in a name with spaces so that it stays one line and one column
     * in the text files of the library (the timbre files and the tab separated index files).
     *
     * @param name The name
     * @return The flattened name
     */
    private static String flattenName (final String name)
    {
        return name.replace ('\t', ' ').replace ('\r', ' ').replace ('\n', ' ');
    }


    /**
     * Builds the timbre comment from the meta data. The Regen stores the tags as #hash-tags inside
     * the comment (see the Regen manual, section 3.2): the category becomes the primary category
     * tag, the keywords become the property tags. On reading, the first tag is taken as the
     * category again, so the category is written first. Tags are lower-cased and reduced to a
     * single token; duplicates are removed.
     *
     * @param metadata The meta data
     * @return The comment line (description followed by the #hash-tags)
     */
    private static String flattenComment (final IMetadata metadata)
    {
        final StringBuilder sb = new StringBuilder ();
        final String description = metadata.getDescription ();
        if (description != null && !description.isBlank ())
            sb.append (description.replace ("\r", "").replace ("\t", " ").replace ("\n", "¶"));

        final Set<String> tags = new LinkedHashSet<> ();
        final Optional<String> categoryTag = regenCategoryTag (metadata.getCategory ());
        if (categoryTag.isPresent ())
            tags.add (categoryTag.get ());
        final String [] keywords = metadata.getKeywords ();
        if (keywords != null)
            for (final String keyword: keywords)
            {
                final Optional<String> tag = sanitizeTag (keyword);
                if (tag.isPresent ())
                    tags.add (tag.get ());
            }
        for (final String tag: tags)
            sb.append (" #").append (tag);
        return sb.toString ();
    }


    /**
     * Maps a ConvertWithMoss category to a Regen category tag. Categories with a clear Regen
     * equivalent are mapped to the canonical tag; the rest fall back to the sanitized category name
     * so the category is still written as a (custom) tag.
     *
     * @param category The category (may be null or "Unknown")
     * @return The Regen category tag or null if there is no usable category
     */
    private static Optional<String> regenCategoryTag (final String category)
    {
        if (category == null || category.isBlank () || "Unknown".equalsIgnoreCase (category))
            return Optional.empty ();
        final String mapped = REGEN_CATEGORY_TAGS.get (category.toLowerCase (Locale.US));
        return mapped != null ? Optional.of (mapped) : sanitizeTag (category);
    }


    /**
     * Sanitizes a tag to the Regen convention: lower-case and reduced to letters and digits (tags
     * are always shown in lower case and are a single token).
     *
     * @param tag The tag text
     * @return The sanitized tag or null if nothing remains
     */
    private static Optional<String> sanitizeTag (final String tag)
    {
        if (tag == null)
            return Optional.empty ();
        final String sanitized = tag.toLowerCase (Locale.US).replaceAll ("[^a-z0-9]", "");
        return Optional.ofNullable (sanitized.isBlank () ? null : sanitized);
    }


    private static String fraction (final double value)
    {
        return String.format (Locale.US, "%.6f", Double.valueOf (value));
    }


    private static File createUniqueFolder (final File destinationFolder, final String name) throws IOException
    {
        File folder = new File (destinationFolder, name);
        int counter = 2;
        while (folder.exists ())
        {
            folder = new File (destinationFolder, name + " " + counter);
            counter++;
        }
        safeCreateDirectory (folder);
        return folder;
    }


    private static void writeTextFile (final File file, final String content) throws IOException
    {
        try (final FileWriter writer = new FileWriter (file, StandardCharsets.UTF_8))
        {
            writer.write (content);
        }
    }
}
