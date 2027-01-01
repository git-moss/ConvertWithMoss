// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.korg.dss1;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.detector.AbstractDetector;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultGroup;
import de.mossgrabers.convertwithmoss.core.settings.MetadataSettingsUI;
import de.mossgrabers.tools.FileUtils;


/**
 * Detector for floppy disk images of the Korg DSS-1 and DSM-1 and the files of an upgraded DSS-1
 * (DS1, DMS). Each program becomes one multi-sample with a group for each oscillator, each
 * combination one with a group for each timbre. Multi-sounds which are not used by a program and
 * single sounds are converted as well.
 *
 * @author Jürgen Moßgraber
 */
public class DSS1Detector extends AbstractDetector<MetadataSettingsUI>
{
    private static final int    MULTI_SOUNDS_PER_SYSTEM = 16;
    private static final int    LIST_ENTRY_SIZE         = 11;
    /** The number of used multi-sounds followed by the 16 entries. */
    private static final int    LIST_SYSTEM_SIZE        = 1 + MULTI_SOUNDS_PER_SYSTEM * LIST_ENTRY_SIZE;
    private static final int    NAME_LENGTH             = 8;
    /** The start of the name if no multi-sound is assigned: '?NO-MSND'. */
    private static final String NOT_ASSIGNED            = "?";

    private static final String ENDING_SYSTEM           = ".ds1";
    private static final String ENDING_MULTI_SOUND      = ".dms";


    /**
     * The multi-sounds of a disk or folder and the results.
     *
     * @param sourceFile The source file
     * @param multiSounds The multi-sounds
     * @param usedMultiSounds The keys of the multi-sounds which are used by a program
     * @param knownPrograms The keys of all programs, the same ones are often stored in several
     *            systems
     * @param results The created multi-samples
     */
    private record Content (File sourceFile, Map<String, DSS1MultiSound> multiSounds, Set<String> usedMultiSounds, Set<String> knownPrograms, List<IMultisampleSource> results)
    {
        /**
         * Constructor.
         *
         * @param sourceFile The source file
         */
        Content (final File sourceFile)
        {
            this (sourceFile, new TreeMap<> (), new HashSet<> (), new HashSet<> (), new ArrayList<> ());
        }
    }


    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public DSS1Detector (final INotifier notifier)
    {
        super ("Korg DSS-1/DSM-1", "DSS1", notifier, new MetadataSettingsUI ("DSS1"), ".img", ".hfe", ".dsk", ".dss", ENDING_SYSTEM, ENDING_MULTI_SOUND);
    }


    /** {@inheritDoc} */
    @Override
    protected List<IMultisampleSource> readPresetFile (final File sourceFile)
    {
        try
        {
            final Content content = new Content (sourceFile);
            final String fileName = sourceFile.getName ().toLowerCase (Locale.US);
            if (fileName.endsWith (ENDING_MULTI_SOUND))
            {
                // Read together with the programs
                if (this.isUsedBySystem (sourceFile))
                    return Collections.emptyList ();
                this.readMultiSoundFile (content, sourceFile, FileUtils.getNameWithoutType (sourceFile));
            }
            else if (fileName.endsWith (ENDING_SYSTEM))
                this.readSystemFile (content);
            else
            {
                final byte [] image = DSSImageReader.read (sourceFile);
                if (DSM1Disk.isDSM1Disk (image))
                    this.readDSM1Disk (content, new DSM1Disk (image));
                else
                    this.readDSS1Disk (content, new DSS1Disk (image));
            }

            // The upgraded DSS-1 also stores empty multi-sounds, which is not an error
            if (content.results.isEmpty () && !content.multiSounds.isEmpty ())
                this.notifier.log ("IDS_DSS1_EMPTY");
            else if (content.results.isEmpty ())
                this.notifier.logError ("IDS_DSS1_NOTHING_FOUND", sourceFile.getAbsolutePath ());
            return content.results;
        }
        catch (final IOException | RuntimeException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_ERR_LOAD_FILE", ex);
            return Collections.emptyList ();
        }
    }

    // -----------------------------------------------------------
    // DSS-1 disks
    // -----------------------------------------------------------


    /**
     * Read all programs, multi-sounds and sounds of a DSS-1 disk.
     *
     * @param content The content
     * @param disk The disk
     */
    private void readDSS1Disk (final Content content, final DSS1Disk disk)
    {
        for (final Map.Entry<String, byte []> entry: disk.getFiles (DSS1Disk.TYPE_MULTI_SOUND).entrySet ())
            if (DSS1MultiSound.isValid (entry.getValue (), entry.getKey ()))
                content.multiSounds.put (entry.getKey (), DSS1MultiSound.createFromDisk (entry.getValue ()));
            else
                this.notifier.logError ("IDS_DSS1_BROKEN_MULTI_SOUND", entry.getKey ().trim ());

        final Map<String, byte []> lists = disk.getFiles (DSS1Disk.TYPE_LIST);
        if (!lists.isEmpty ())
        {
            final byte [] list = lists.values ().iterator ().next ();
            // Sorted by name: SYS1 to SYS4
            int systemIndex = 0;
            for (final byte [] system: new TreeMap<> (disk.getFiles (DSS1Disk.TYPE_SYSTEM)).values ())
            {
                for (int i = 0; i < DSS1Program.NUM_PROGRAMS; i++)
                {
                    final DSS1Program program = new DSS1Program (system, i * NAME_LENGTH, DSS1Program.getDiskOffset (i));
                    final String [] names = new String [2];
                    for (int oscillator = 0; oscillator < 2; oscillator++)
                        names[oscillator] = new String (list, systemIndex * LIST_SYSTEM_SIZE + 1 + program.getMultiSoundIndex (oscillator) % MULTI_SOUNDS_PER_SYSTEM * LIST_ENTRY_SIZE, NAME_LENGTH, StandardCharsets.US_ASCII);
                    this.readProgram (content, program, names);
                }
                systemIndex++;
            }
        }

        this.addUnusedMultiSounds (content);
        this.readSounds (content, disk);
    }


    /**
     * Read the single sounds, which were not combined to a multi-sound.
     *
     * @param content The content
     * @param disk The disk
     */
    private void readSounds (final Content content, final DSS1Disk disk)
    {
        for (final Map.Entry<String, byte []> entry: disk.getFiles (DSS1Disk.TYPE_SOUND).entrySet ())
        {
            final String name = entry.getKey ().trim ();
            final Optional<ISampleZone> zone = DSS1Samples.readSound (entry.getValue (), name);
            if (zone.isEmpty ())
            {
                this.notifier.logError ("IDS_DSS1_BROKEN_SOUND", name);
                continue;
            }
            final IGroup group = new DefaultGroup (name);
            group.addSampleZone (zone.get ());
            content.results.add (this.createMultisampleSource (content.sourceFile, name, Collections.singletonList (group)));
        }
    }

    // -----------------------------------------------------------
    // DSM-1 disks
    // -----------------------------------------------------------


    /**
     * Read all programs, combinations and multi-sounds of a DSM-1 disk.
     *
     * @param content The content
     * @param disk The disk
     */
    private void readDSM1Disk (final Content content, final DSM1Disk disk)
    {
        // The banks can contain different multi-sounds with the same name
        for (final Map.Entry<Integer, DSS1MultiSound> entry: disk.getMultiSounds ().entrySet ())
        {
            if (entry.getValue ().isTruncated ())
                this.notifier.logError ("IDS_DSS1_TRUNCATED", entry.getValue ().getName ());
            content.multiSounds.put (entry.getKey ().toString (), entry.getValue ());
        }

        final List<DSM1Program> programs = disk.getPrograms ();
        for (final DSM1Program program: programs)
        {
            // Many programs are assigned to positions without a multi-sound
            final String key = Integer.toString (program.getMultiSoundIndex (0));
            if (content.multiSounds.containsKey (key))
                this.readProgram (content, program, key);
        }

        for (final DSM1Combination combination: disk.getCombinations ())
            this.readCombination (content, combination, programs);

        this.addUnusedMultiSounds (content);
    }


    /**
     * Create a multi-sample from a combination of a DSM-1 with a group for each timbre.
     *
     * @param content The content
     * @param combination The combination
     * @param programs All programs of the disk
     */
    private void readCombination (final Content content, final DSM1Combination combination, final List<DSM1Program> programs)
    {
        if (combination.isSameAsProgram ())
            return;
        // The timbres are played on different MIDI channels, their programs are already converted
        if (combination.isMulti ())
        {
            this.notifier.log ("IDS_DSS1_MULTI_IGNORED", combination.getName ());
            return;
        }

        final List<IGroup> groups = new ArrayList<> ();
        for (final DSM1Combination.Timbre timbre: combination.getTimbres ())
        {
            final DSM1Program program = programs.get (timbre.program ());
            final DSS1MultiSound multiSound = content.multiSounds.get (Integer.toString (program.getMultiSoundIndex (0)));
            if (multiSound == null || !program.isAudible ())
                continue;

            final IGroup group = new DefaultGroup (program.getName ());
            for (final DSS1MultiSound.Sound sound: multiSound.createSounds ())
                if (program.apply (sound, program.getLayers ().get (0)) && timbre.apply (sound.zone ()))
                    group.addSampleZone (sound.zone ());
            if (!group.getSampleZones ().isEmpty ())
                groups.add (group);
        }

        if (!groups.isEmpty ())
            content.results.add (this.createMultisampleSource (content.sourceFile, combination.getName (), groups));
    }

    // -----------------------------------------------------------
    // Files of an upgraded DSS-1
    // -----------------------------------------------------------


    /**
     * Read all programs of a DS1 file and the multi-sounds from the DMS files.
     *
     * @param content The content
     * @throws IOException Could not read a file
     */
    private void readSystemFile (final Content content) throws IOException
    {
        final DSS1SystemFile systemFile = new DSS1SystemFile (content.sourceFile);
        final Map<String, File> files = new HashMap<> ();
        final File [] folderFiles = content.sourceFile.getAbsoluteFile ().getParentFile ().listFiles ();
        if (folderFiles != null)
            for (final File file: folderFiles)
                if (file.getName ().toLowerCase (Locale.US).endsWith (ENDING_MULTI_SOUND))
                    files.put (createFileKey (FileUtils.getNameWithoutType (file)), file);

        final List<String> names = systemFile.getMultiSoundNames ();
        for (final String name: names)
        {
            final File file = files.get (createFileKey (name));
            if (file != null)
                this.readMultiSound (content, file, name);
        }

        for (final DSS1Program program: systemFile.getPrograms ())
        {
            final String [] programNames = new String [2];
            for (int oscillator = 0; oscillator < 2; oscillator++)
            {
                final int index = program.getMultiSoundIndex (oscillator);
                programNames[oscillator] = index < names.size () && !names.get (index).isEmpty () ? names.get (index) : NOT_ASSIGNED;
            }
            this.readProgram (content, program, programNames);
        }

        this.addUnusedMultiSounds (content);
    }


    private void readMultiSoundFile (final Content content, final File file, final String name) throws IOException
    {
        this.readMultiSound (content, file, name);
        this.addUnusedMultiSounds (content);
    }


    private void readMultiSound (final Content content, final File file, final String name) throws IOException
    {
        final byte [] data = Files.readAllBytes (file.toPath ());
        if (data.length < DSS1MultiSound.DSS1_HEADER_SIZE)
        {
            this.notifier.logError ("IDS_DSS1_BROKEN_MULTI_SOUND", file.getName ());
            return;
        }
        final DSS1MultiSound multiSound = DSS1MultiSound.createFromFile (data);
        if (multiSound.isTruncated ())
            this.notifier.logError ("IDS_DSS1_TRUNCATED", file.getName ());
        content.multiSounds.put (name, multiSound);
    }


    /**
     * Test if a multi-sound is in the list of a DS1 file in the same folder.
     *
     * @param multiSoundFile The file of the multi-sound
     * @return True if it is
     */
    private boolean isUsedBySystem (final File multiSoundFile)
    {
        final File [] folderFiles = multiSoundFile.getAbsoluteFile ().getParentFile ().listFiles ();
        if (folderFiles == null)
            return false;
        final String key = createFileKey (FileUtils.getNameWithoutType (multiSoundFile));
        for (final File file: folderFiles)
            if (file.getName ().toLowerCase (Locale.US).endsWith (ENDING_SYSTEM))
                try
                {
                    for (final String name: new DSS1SystemFile (file).getMultiSoundNames ())
                        if (!name.isEmpty () && key.equals (createFileKey (name)))
                        {
                            this.notifier.log ("IDS_DSS1_READ_WITH_SYSTEM", file.getName ());
                            return true;
                        }
                }
                catch (final IOException _)
                {
                    // Reported when the DS1 file itself is read
                }
        return false;
    }


    /**
     * The names of the files are in upper case and the characters which are not allowed are
     * replaced.
     *
     * @param name The name of a multi-sound or file
     * @return The normalized name
     */
    private static String createFileKey (final String name)
    {
        return name.trim ().toUpperCase (Locale.US).replaceAll ("[^A-Z0-9#!-]", "_");
    }

    // -----------------------------------------------------------
    // Creating the multi-samples
    // -----------------------------------------------------------


    /**
     * Create a multi-sample from a program.
     *
     * @param content The content
     * @param program The program
     * @param multiSoundKeys The keys of the multi-sounds of the oscillators
     */
    private void readProgram (final Content content, final AbstractDSSProgram program, final String... multiSoundKeys)
    {
        if (!program.isAudible () || !content.knownPrograms.add (program.createKey (multiSoundKeys)))
            return;

        final List<IGroup> groups = new ArrayList<> ();
        // The 1st oscillator controls a synchronized one even if it cannot be heard
        final boolean isSynchronized = program.isSynchronized () && program.getOscillatorLevel (1) > 0;
        boolean isSyncIgnored = false;
        List<DSS1MultiSound.Sound> firstSounds = Collections.emptyList ();
        for (final AbstractDSSProgram.Layer layer: program.getLayers ())
        {
            final boolean isFirst = layer.oscillator () == 0;
            if (isFirst)
                firstSounds = Collections.emptyList ();
            final String key = multiSoundKeys[layer.multiSound ()];
            final boolean isAudible = program.getOscillatorLevel (layer.oscillator ()) > 0;
            if (!isAudible && !isSynchronized || key.startsWith (NOT_ASSIGNED))
                continue;
            final DSS1MultiSound multiSound = content.multiSounds.get (key);
            if (multiSound == null)
            {
                this.notifier.logError ("IDS_DSS1_MULTI_SOUND_NOT_FOUND", key.trim (), program.getName ());
                continue;
            }
            content.usedMultiSounds.add (key);

            final List<DSS1MultiSound.Sound> sounds = new ArrayList<> ();
            for (final DSS1MultiSound.Sound sound: multiSound.createSounds ())
                if (program.apply (sound, layer))
                    sounds.add (sound);
            if (isFirst)
                firstSounds = sounds;
            if (!isAudible)
                continue;

            final IGroup group = new DefaultGroup (multiSound.getName ());
            if (!isFirst && isSynchronized && DSS1WaveCreator.canSynchronize (firstSounds, sounds))
                DSS1WaveCreator.createSynchronized (firstSounds, sounds).forEach (group::addSampleZone);
            else
            {
                isSyncIgnored |= !isFirst && isSynchronized;
                addZones (group, sounds);
            }
            if (!group.getSampleZones ().isEmpty ())
                groups.add (group);
        }
        if (isSyncIgnored)
            this.notifier.log ("IDS_DSS1_SYNC_IGNORED", program.getName ());

        if (!groups.isEmpty ())
            content.results.add (this.createMultisampleSource (content.sourceFile, program.getName (), groups));
    }


    private static void addZones (final IGroup group, final List<DSS1MultiSound.Sound> sounds)
    {
        for (final DSS1MultiSound.Sound sound: sounds)
            if (DSS1WaveCreator.hasAudibleSteps (sound))
                DSS1WaveCreator.createSteps (sound).forEach (group::addSampleZone);
            else
                group.addSampleZone (sound.zone ());
    }


    /**
     * Create multi-samples from the multi-sounds which are not used by a program.
     *
     * @param content The content
     */
    private void addUnusedMultiSounds (final Content content)
    {
        for (final Map.Entry<String, DSS1MultiSound> entry: content.multiSounds.entrySet ())
            if (!content.usedMultiSounds.contains (entry.getKey ()))
            {
                final DSS1MultiSound multiSound = entry.getValue ();
                final IGroup group = new DefaultGroup (multiSound.getName ());
                addZones (group, multiSound.createSounds ());
                if (!group.getSampleZones ().isEmpty ())
                    content.results.add (this.createMultisampleSource (content.sourceFile, multiSound.getName (), Collections.singletonList (group)));
            }
    }
}
