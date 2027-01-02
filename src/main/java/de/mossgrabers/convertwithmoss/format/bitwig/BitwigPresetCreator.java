// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.bitwig;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.SafeFileNames;
import de.mossgrabers.convertwithmoss.core.creator.AbstractWavCreator;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.settings.WavChunkSettingsUI;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigSamplerWriter.StoredSample;


/**
 * Creator for Bitwig Studio presets which contain a Sampler. The samples are stored in the preset.
 *
 * @author Jürgen Moßgraber
 */
public class BitwigPresetCreator extends AbstractWavCreator<WavChunkSettingsUI>
{
    /**
     * Constructor.
     *
     * @param notifier The notifier
     */
    public BitwigPresetCreator (final INotifier notifier)
    {
        super ("Bitwig Preset", "BitwigPreset", notifier, new WavChunkSettingsUI ("BitwigPreset"));
    }


    /** {@inheritDoc} */
    @Override
    public boolean supportsKeySwitches ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void createPreset (final File destinationFolder, final IMultisampleSource multisampleSource) throws IOException
    {
        if (multisampleSource.getNonEmptyGroups (true).isEmpty ())
        {
            this.notifier.logError ("IDS_ERR_NO_GROUPS_IN_SOURCE");
            return;
        }

        final File presetFile = this.createUniqueFilename (destinationFolder, SafeFileNames.create (multisampleSource.getName ()), "bwpreset");
        this.notifier.log ("IDS_NOTIFY_STORING", presetFile.getAbsolutePath ());

        this.combineStereoSamples (multisampleSource);

        // The checksums of the samples are stored in front of the samples. Therefore, write the
        // samples first
        final File archiveFile = File.createTempFile ("ConvertWithMoss-", ".zip");
        try
        {
            final BitwigFile bitwigFile = BitwigSamplerWriter.loadTemplate ();
            final BitwigObject rootObject = bitwigFile.getRootObject ();
            final BitwigObject sampler = rootObject.getObject (BitwigTag.PRESET_DEVICE);
            try (final ZipOutputStream zipOutputStream = new ZipOutputStream (new BufferedOutputStream (new FileOutputStream (archiveFile))))
            {
                final BitwigSamplerWriter writer = new BitwigSamplerWriter (this.notifier, (source, zone, path) -> this.storeSample (zipOutputStream, source, zone, path));
                writer.fillSampler (sampler, multisampleSource);
                rootObject.set (BitwigTag.PRESET_FILES, writer.getFiles ());
            }
            if (this.isCancelled ())
                return;
            fillMetadata (bitwigFile.getMetadata (), sampler, multisampleSource.getMetadata ());

            try (final OutputStream out = new FileOutputStream (presetFile))
            {
                bitwigFile.write (out, true);
                Files.copy (archiveFile.toPath (), out);
            }
        }
        finally
        {
            Files.deleteIfExists (archiveFile.toPath ());
        }

        this.progress.notifyDone ();
    }


    /**
     * Combine the left and right samples, since the Sampler has no panorama for each sample.
     *
     * @param multisampleSource The multi-sample
     * @throws IOException Could not read the samples
     */
    protected void combineStereoSamples (final IMultisampleSource multisampleSource) throws IOException
    {
        // Keep the release samples which are removed by the combination, the writer reports them
        final List<IGroup> releaseGroups = multisampleSource.getNonEmptyGroups (false);
        releaseGroups.removeAll (multisampleSource.getNonEmptyGroups (true));
        final List<IGroup> groups = new ArrayList<> (this.combineSplitStereo (multisampleSource));
        groups.addAll (releaseGroups);
        multisampleSource.setGroups (groups);
    }


    /**
     * Set the metadata which is displayed in the browser of Bitwig.
     *
     * @param presetMetadata The metadata of the preset to fill
     * @param sampler The device
     * @param metadata The metadata of the multi-sample
     */
    private static void fillMetadata (final Map<String, Object> presetMetadata, final BitwigObject sampler, final IMetadata metadata)
    {
        presetMetadata.put ("creator", BitwigSamplerWriter.getText (metadata.getCreator ()));
        presetMetadata.put ("comment", BitwigSamplerWriter.getText (metadata.getDescription ()));
        presetMetadata.put ("preset_category", BitwigSamplerWriter.getText (metadata.getCategory ()));
        presetMetadata.put ("tags", BitwigSamplerWriter.getTags (metadata));

        final List<String> modulatorIDs = new ArrayList<> ();
        if (!sampler.getObject (BitwigTag.DEVICE_MODULATORS).getObjects (BitwigTag.MODULATOR_LIST).isEmpty ())
            modulatorIDs.add (BitwigTag.MODULATOR_ADSR);
        presetMetadata.put ("referenced_modulator_ids", modulatorIDs.toArray (new String [modulatorIDs.size ()]));
    }


    /**
     * Add a sample to the archive.
     *
     * @param zipOutputStream The archive
     * @param multisampleSource The multi-sample
     * @param zone The zone with the sample
     * @param path The path in the archive
     * @return The size and checksum
     * @throws IOException Could not store the sample
     */
    private StoredSample storeSample (final ZipOutputStream zipOutputStream, final IMultisampleSource multisampleSource, final ISampleZone zone, final String path) throws IOException
    {
        this.progress.notifyProgress ();

        final MessageDigest digest;
        try
        {
            digest = MessageDigest.getInstance ("MD5");
        }
        catch (final NoSuchAlgorithmException ex)
        {
            // Every Java platform supports MD5
            throw new IOException (ex);
        }

        final ZipEntry entry = new ZipEntry (path);
        zipOutputStream.putNextEntry (entry);
        // Must not be closed since this would close the archive
        final DigestOutputStream out = new DigestOutputStream (zipOutputStream, digest);
        if (this.requiresRewrite (DESTINATION_FORMAT))
            this.rewriteFile (multisampleSource, zone, out, DESTINATION_FORMAT, false);
        else
            zone.getSampleData ().get ().writeSample (out);
        zipOutputStream.closeEntry ();
        return new StoredSample (entry.getSize (), digest.digest ());
    }
}
