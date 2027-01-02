# Common options

The following settings are available in several source and destination formats and only explained once.

## Common Source Options

### Sample File Search

* Go this number of directories upwards to start file search: If a referenced sample (or other required file types of the format) cannot be found, this option configures how many folders upwards the search should be started. 0 means to start from the current directory where the source file is located and search downwards in the sub-folders as well.

### Automatic Metadata detection

If there are no metadata fields (category, creator, etc.) specified in the format, information is retrieved from Broadcast Audio Extension chunks in the WAV files. If no such chunks are present, ConvertWithMoss can detect from the name and path of the file. The following settings can be used to tweak the detection process:

* Prefer folder name: If enabled the name of the multi-sample will be extracted from the folder instead of the sample names.
* Category tag at name start declares the category: Many commercial libraries prefix each preset name with its category (e.g. 'PAD Solina', 'BASS Growler'). If enabled, such a tag at the very start of the name declares the category and takes precedence over keyword matches elsewhere in the name (e.g. 'BELL Vibrato Strings' is then detected as Bell instead of Strings). Common abbreviations are recognized as well: BRAS, DRM, FLUT, GRAN, ORG, PERC, PHYS, PLUK, POLY, REES, SFX, STRG, SWEP, VOC. Leave it off for libraries which do not follow this naming convention (a name like 'Syn Brass' would otherwise be detected as Synth instead of Brass).
* Default creator: The name which is set as the creator of the multi-samples, if no creator tag could be found.
* Creator tag(s): Here you can set a number of creator names, which need to be separated by comma. You can also use this to look up other things. For example, I set the names of the synthesizers which I sampled. My string looks like: "01W,FM8,Pro-53,Virus B,XV" (without the quotes).

## Common Destination Options

### Sample File Format

Formats whose samples can also be stored in other audio file formats than WAV offer the option *Sample Files - Audio file format* to select it. Only formats are offered which are documented to be supported by the respective sampler. The format is set on the command line with the parameter *&lt;prefix&gt;SampleFileFormat*, e.g. `-p DecentSamplerSampleFileFormat=FLAC`.

* WAV: The default.
* AIFF: Uncompressed like WAV. The options of the [WAV Chunk Information](#wav-chunk-information) are applied accordingly: the instrument and sample (loop) information is written to the Instrument and Marker chunks, the metadata texts to the Author and Annotation chunks.
* CAF: Uncompressed like WAV. The instrument and sample (loop) information is written to the Instrument and Region chunks, the metadata texts to the Information chunk.
* FLAC: Loss-less compressed. FLAC files carry no instrument or loop information, which is no problem since the formats which offer it store this information in their preset files.

AIFF and FLAC samples are written with integer samples of at most 24 bit, 32-bit samples (also floating point ones) are converted to 24 bit.

### WAV Chunk Information

If the format uses WAV files to store the samples, the following options to additionally write metadata information to the respective chunks are available:

* Broadcast Audio Metadata: This can contain a description text, the creator of the sample and the creation date and time.
* Instrument: Contains the root note, fine tuning, gain, the key range and the velocity range.
* Sample: Contains the root note, fine tuning and loop points.
* Remove JUNK, junk, FLLR and MD5 chunks: Enable this option to drop these chunks. Junk and filler chunks are only for aligning the following chunks to certain data positions. The MD5 chunk contains a checksum which is currently not updated and therefore should be dropped.

# Common parameters

Some parameters are supported by many formats but need a common reference point or cannot be expressed by every format. They are converted as follows, which is identical for all source and destination formats.

* One-shot playback (a note-off is ignored and the sample is always played back to its end) and the exclusive ('choke') group (all sounding notes of the same group are stopped when a note of that group is started, e.g. a closed hi-hat cutting off an open one) are stored for each sample zone. Formats which keep them on the group, oscillator or instrument level can only write them if all zones of that level agree on the value, otherwise nothing is written.
* Formats which cannot express a random selection of a zone fall back to round-robin and never to playing all zones at once. The variation is then a fixed cycle instead of a random one.
* The amplitude keyboard-tracking has no natural 1:1 reference like the pitch and the filter cutoff keyboard-tracking. Its unit is therefore fixed to 1 decibel per key relative to the root key of the sample zone, which means that the maximum raises the volume by 12 dB per octave above the root key. Formats whose own scaling is not documented approximate their range linearly.
* The envelope time keyboard- and velocity-scaling shortens or lengthens all times of an envelope depending on the played key and velocity (in contrast to the envelope slopes, which describe the curvature of a segment and not its duration). It has no effect at MIDI note 60 and at velocity 64; a positive value shortens the times towards higher keys and velocities, a negative value lengthens them.

# Supported Formats

The following multi-sample formats are supported. See the chapter [Supported Project Formats](README-PROJECT-FORMATS.md) for DAW projects.

* [All](#all)
* [1010music bento](#1010music-bento)
* [1010music blackbox, tangerine, bitbox](#1010music-blackbox-tangerine-bitbox)
* [Ableton Sampler](#ableton-sampler)
* [Akai AKP/AKM (S5000/S6000/Z4/Z8/MPC4000)](#akai-akpakm-s5000s6000z4z8mpc4000)
* [Akai MESA](#akai-mesa) - read only
* [Akai MPC Modern](#akai-mpc-modern)
* [Akai MPC60](#akai-mpc60) - read only
* [Akai MPC500/MPC1000/MPC2500](#akai-mpc500mpc1000mpc2500) - read only
* [Akai MPC2000/MPC2000XL/MPC3000](#akai-mpc2000mpc2000xlmpc3000) - read only
* [Akai MPC5000](#akai-mpc5000)
* [Akai S612/S700/X7000 QuickDisk image](#akai-s612s700x7000-quickdisk-image) - read only
* [Akai S900/S950 image](#akai-s900s950-series-disk-image) - read only
* [Akai S1000/S3000 image](#akai-s1000s3000-series-disk-image)
* [Arturia Synclavier V](#arturia-synclavier-v)
* [Audiomodern Soundbox format](#audiomodern-soundbox)
* [Bitwig Multisample](#bitwig-multisample)
* [Bitwig Preset](#bitwig-preset)
* [Casio FZ-1/FZ-10M/FZ-20M](#casio-fz-1fz-10mfz-20m)
* [Cockos Reaper (ReaSamplOmatic5000)](#cockos-reaper-reasamplomatic5000)
* [CWITEC TX16Wx](#cwitec-tx16wx)
* [DecentSampler](#decentsampler)
* [discoDSP Bliss](#discodsp-bliss)
* [Downloadable Sounds (DLS)](#downloadable-sounds-dls) - read only
* [Dream SAM9407 Sound Bank](#dream-sam9407-sound-bank) - read only
* [Elektron Tonverk Multisample & Preset](#elektron-tonverk)
* [E-mu Emulator](#e-mu-emulator)
* [E-mu Emulator II](#e-mu-emulator-ii)
* [E-mu Emax](#e-mu-emax--emax-ii)
* [E-mu Emulator III/IIIX/ESI](#e-mu-emulator-iiiiiixesi)
* [E-mu Emulator IV](#e-mu-emulator-iv)
* [E-mu Emulator X](#e-mu-emulator-x)
* [Ensoniq EPS/EPS16+/ASR-10](#ensoniq-epseps16asr-10) - read only
* [Ensoniq Mirage](#ensoniq-mirage) - read only
* [Expert Sleepers disting EX](#expert-sleepers-disting-ex)
* [Fairlight CMI Voice](#fairlight-cmi-voice)
* [FL Studio DirectWave](#fl-studio-directwave)
* [GigaStudio/GigaSampler](#gigastudiogigasampler)
* [Groove Synthesis 3rd Wave](#groove-synthesis-3rd-wave)
* [ISLA S2400](#isla-s2400)
* [Korg DSS-1/DSM-1](#korg-dss-1dsm-1) - read only
* [Korg KSC/KMP/KSF](#korg-ksckmpksf)
* [Korg wavestate/modwave](#korg-wavestatemodwave)
* [Kurzweil K2000/K2500/K2600](#kurzweil-k2000k2500k2600)
* [Kurzweil PC3/Forte](#kurzweil-pc3forte)
* [Logic EXS24](#logic-exs24)
* [Native Instruments Battery](#native-instruments-battery)
* [Native Instruments Kontakt](#native-instruments-kontakt)
* [Native Instruments Maschine](#native-instruments-maschine)
* [Polyend Tracker](#polyend-tracker)
* [Propellerhead Reason NN-XT](#propellerhead-reason-nn-xt)
* [Renoise](#renoise)
* [Roland MC-707/MC-101](#roland-mc-707mc-101)
* [Roland MV-8000/MV-8800](#roland-mv-8000mv-8800)
* [Roland S-10 Series](#roland-s-10-series) - read only
* [Roland S-50 Series](#roland-s-50-series) - read only
* [Roland S-770 Series](#roland-s-770-series)
* [Roland SP-404MK2](#roland-sp-404mk2)
* [Roland ZEN-Core](#roland-zen-core)
* [Sample files (AIFF, CAF, FLAC, MP3, NCW, OGG, WAV)](#sample-files-aiff-caf-flac-mp3-ncw-ogg-wav)
* [Sequential Prophet X](#sequential-prophet-x)
* [SFZ](#sfz)
* [SoundFont 1](#soundfont-1) - read only
* [SoundFont 2](#soundfont-2)
* [Spectrasonics Omnisphere 3](#spectrasonics-omnisphere-3)
* [Synclavier Regen](#synclavier-regen)
* [Synthstrom Deluge](#synthstrom-deluge)
* [TAL Sampler](#tal-sampler)
* [Teenage Engineering OP-XY](#teenage-engineering-op-xy)
* [Waldorf Quantum MkI, MkII / Iridium / Iridium Core](#waldorf-quantum-mki-mkii--iridium--iridium-core)
* [Yamaha A3000/A4000/A5000](#yamaha-a3000-a4000-and-a5000)
* [Yamaha EX5/EX5R/EX7](#yamaha-ex5-ex5r-and-ex7)
* [Yamaha SU700](#yamaha-su700) - read only
* [Yamaha YSFC](#yamaha-ysfc)

## All

This source reads the files of all formats which are described in this document at once. Select it to convert a folder which contains files of different formats or if you do not know the format of a file. There is no matching destination.

* Each file is read by its own format and the settings of the source tab of this format are used. On the command line use the parameters of the specific formats, e.g. `-s all -p S1000CombineLayeredPrograms=0`.
* If several formats use the same file ending (e.g. *.IMG, *.ISO, *.HFE, *.HDA, *.XML, *.PGM or *.KIT) the format is identified by the content of the file. The detected format is shown in the log. If it could not be identified, the file is skipped, which is also shown in the log.
* Plain CD-ROM images in ISO 9660 format are read as well, e.g. CD-ROMs with SoundFonts or MPC2000 programs. All supported files on the CD-ROM are converted. For this, the content is extracted into the temporary folder of the operating system, which needs enough free space. The extracted files are deleted when the next conversion is started or the application is closed.
* If performances are converted, only the formats which support performances are read.

### Source Options

* Convert unrelated sample files: If enabled, folders which only contain sample files (e.g. WAV) are converted as well with the settings of the source tab [Sample Files](#sample-files-aiff-caf-flac-mp3-ncw-ogg-wav). A folder is ignored if it or its parent folder contains a file of one of the formats (e.g. SFZ) or a sample which is used by such a file. Off by default. On the command line use the parameter `AllConvertSampleFiles` with the value `1` or `0`.

## 1010music bento

This format can contain either a single *patch* (1 track) or all 8 tracks of a *project*. Each track contains an instrument engine. ConvertWithMoss supports the multi-sample engine and reads the kits of the one-shot engine as well. All user patches need to be placed in the *UserPatches/SampInst* folder on the SD-card. The factory patches reside in *Patches/SampInst*. The main information of a preset is stored in a file which is always called *patch.xml* or *project.xml* for a project file. This file is located in a folder with the name of the preset/project.

The related samples need to be in the same folder as the patch.xml file.

If the format is selected as the source, there are two things to consider:

* One or multiple tracks contain a multi-sample: for each of the multi-samples a file in the destination format is created. The multi-samples of a project are named after their tracks.
* The pads of a one-shot track are converted to one multi-sample (drum kit) with the notes from 36 (lower left pad) to 51.

### Destination Options

* Option to set the *Interpolation Quality*. Setting it to *High* requires a bit more processing power on the 1010music devices.
* Option to trim sample to range of zone start to end. Since the format does not support a sample start attribute for multi-sample, this fixes the issue.

If 'Performance' is selected as the destination type, some workarounds are applied:

* MIDI channel: There is no OMNI setting. They are currently set to Off.
* Key ranges: The 1010music devices do not support key-ranges which means a multi-sample is always sounding across the full note range. As a workaround a silent sample (a totally empty one-shot sample is used) is applied to the lower and upper range which should not sound.

## 1010music blackbox, tangerine, bitbox

This format is simply called a *preset*. A preset contains 16 slots and each slot can either contain a simple sample or a complex multi-sample. All presets need to be placed in the *Presets* folder on the SD-card. The main information of a preset is stored in a file which is always called *preset.xml*. This file is located in a folder with the name of the preset (eg. /Presets/MyLovelyPiano/preset.xml).

The related samples can be anywhere on the SD-card, if referenced accordingly in the preset.xml file. But to make the handling easier, the output of this tool puts all sample files in the same folder as the preset.xml file. Therefore, only one folder needs to be copied to the Presets folder on the SD-card.

If the format is selected as the source, there are two things to consider:

* One or multiple slots contain a multi-sample: for each of the multi-samples a file in the destination format is created.
* All slots contain only single samples: one file in the destination format is created which combines all 16 slots. The notes are from 36 upwards if not configured differently in the preset.

### Destination Options

* Option to set the *Interpolation Quality*. Setting it to *High* requires a bit more processing power on the 1010music devices.
* Option to trim sample to range of zone start to end. Since the format does not support a sample start attribute for multi-sample, this fixes the issue.

If 'Performance' is selected as the destination type, some workarounds are applied:

* MIDI channel: There is no explicit OMNI setting. Instead, if MIDI channel 1 is selected on the device it acts as the OMNI channel, which means it is always sounding and renders MIDI channel 1 to be unusable. As a solution all MIDI channels are increased by 1 (channel 1 is 2, channel 2 is 3, ...) and channel 16 is set to Off. All instruments which have OMNI configured are set to channel 1.
* Key ranges: The 1010music devices do not support key-ranges which means a multi-sample is always sounding across the full note range. As a workaround a silent sample (a totally empty one-shot sample is used) is applied to the lower and upper range which should not sound.

## Ableton Sampler

Ableton uses a generic preset format (*.adv) for all of their devices. For combined rack presets another format (*.adg) is used. All their formats are XML documents which are usually compressed with the open GZIP algorithm; uncompressed documents are read as well.

ConvertWithMoss can extract Sampler and Simpler presets from ADV files as well as all instances of Sampler or Simpler in ADG files when selected as a source. This includes the presets and Live Sets of the Core Library which comes with Live. Most of the packs which are installed from Ableton, e.g. 'Orchestral Strings', cannot be extracted since their AIFF files use a proprietary encryption algorithm. It writes ADV files as the destination.

To convert the presets of the Core Library, select its folder in the installation of Live or one of its sub-folders. On macOS it is at `/Applications/Ableton Live <version/edition>.app/Contents/App-Resources/Core Library`, on Windows at `C:\ProgramData\Ableton\Live <version/edition>\Resources\Core Library`. Presets, Live Sets and Live Packs refer to the samples of the Core Library without containing them. Such a sample is taken from the Core Library which contains the source, otherwise from the Core Library of a Live installed in the standard location (on macOS also in `~/Applications`), a release version before a beta. This also works for presets which were copied out of the installation, whose absolute sample paths point to the machine on which Ableton built the library.

Live Sets (*.als) and Live Packs (*.alp) are read as well:

* A Live Set delivers every Sampler and Simpler on its tracks, also those in racks, as a multi-sample which is named after the Live Set and the track. Devices without any sample are left out. The samples are searched relative to the project folder which contains the Live Set.
* A Live Pack is the file in which Live content is distributed and installed. It is read directly, without unpacking it in Live first: all Sampler and Simpler devices of the presets and Live Sets in the pack are read, and their samples, which a pack stores compressed with FLAC, are taken from the pack itself. With the option *Create folder structure*, the folders of the pack are recreated in the output folder below a folder which is named like the pack, as if the pack had been unpacked. Presets in packs of older Live versions (e.g. from 2008 and 2009) are stored in a binary format which is not supported; they are counted and reported. Samples of the Core Library are taken from the installed Live as described above; samples which a pack uses from another pack are only found if the other pack is included.

ADV files and their samples need to be placed in the Ableton user library in the correct folders to allow Ableton to open it. Therefore, ConvertWithMoss creates the necessary folder structure which can be simply copied to the user library. If the source has sub-folders the global option *Create folder structure* should be deactivated otherwise it can be quite tedious to collect all the results files with their additional Ableton sub-folder structure.

Round-robin is supported in both representations: the native round-robin flag of Live 12 and the classic Sampler way of spreading the cycles across the sample-select (selector) ranges of otherwise identical zones. When writing, the selector representation is used whenever the native flag is not available (Ableton 11) or does not apply (only some of the groups alternate); at the default selector position only the first cycle is heard and the other cycles can be reached by modulating the sample selector.

Sampler has no key-switches. When writing, each key-switch (articulation) gets its own slice of the selector range in ascending order of the key-switches (e.g. 0-41, 42-84 and 85-127 for 3 key-switches) and the articulation is chosen with the Sample Selector, which is set to the slice of the default articulation. Round-robin cycles which are stored as selector ranges are split further inside of the slice of their articulation. The log lists the range of each articulation. When reading, selector ranges are only interpreted as round-robin cycles.

### Destination Options

* Option to set the *Ableton Version*. Setting it to *12* will add additional Round-Robin information (but cannot be loaded in Ableton 11).
* [Sample File Format](#sample-file-format): WAV, AIFF or FLAC.

## Akai AKP/AKM (S5000/S6000/Z4/Z8/MPC4000)

This format uses a chunk based binary format with the ending AKP. It supports up to 99 key-groups. A key-group covers a note range with up to 4 velocity layers. AKM files are a multi configuration of up to 32 AKP preset files. The AKP files are only referenced from the AKM. Available parameters are the MIDI channel, panning, volume, transpose, fine tune and key-range. AKM files written by a Z4/Z8 contain additional Z4/Z8 parts with a higher resolution of the volume and tuning, which are used if present. The same is true for AKP files: if they were written by a Z4, Z8 or MPC4000, they are read from their Z4/Z8/MPC4000 settings, which contain up to 128 key-groups, the level of the key-groups, more filter types and the modulation of the cutoff by the modulation wheel. If the filter type is TRIPLE only the first active one of its 3 filters is converted, which is logged. AKP files are always written with the S5000/S6000 settings, which the Z8 reads as well.
AKP files are used if destination is Preset or Preset Library. AKM files are used if destination is Performance or Performance Library.
AKP and AKM files can be read and written. Performances are written as AKM files (Performance only, not Performance Library).

Each written program is stored in its own folder together with its samples (16-bit WAV files with up to 48kHz) since the samples are only referenced by their name and need to be in the same folder as the program. The program contains no root key and no loops, they are stored in the sample chunk of the WAV files. Names of programs and samples are limited to 20 characters. A written multi (AKM) is stored in its own folder together with all its programs and samples. A multi supports up to 32 parts, the remaining instruments are dropped. Since there is no OMNI mode, instruments without a MIDI channel are set to channel 1A. Generation 3 multis contain the additional Z4/Z8 parts. Written programs and multis were verified on a Z4/Z8, but not on a S5000/S6000.

### Destination Options

* File Format Generation: The AKP format was extended with newer operating system versions. Generation 1 is the format of the first S5000/S6000 operating systems, generation 2 extends the LFOs and generation 3 the tuning and the zones. Generation 3 is also written by the Z4/Z8. Select the generation which matches the operating system of the sampler; generation 3 is the default. On the command line use the parameter `S5000Generation` with the value 1, 2 or 3.

### Destination Restrictions

* A key-group covers a key range with up to 4 velocity zones. Zones with the same key range share a key-group if their envelopes, filter and modulations are identical, otherwise additional overlapping key-groups are created.
* Only 99 key-groups are allowed. An error is displayed in this case and the remaining key-groups are dropped.
* The lowest note of a key-group is 21 (A0). Zones below are limited to it.
* The envelopes, the filter and the modulation amounts are set per key-group, the velocity sensitivity, the pitch-bend range and the LFOs per program. They are taken from the first zone of the key-group respectively the program. The pitch LFO is mapped to LFO 1, the filter and volume LFOs to LFO 2 (the volume LFO is dropped if it differs from the filter LFO).

## Akai S612/S700/X7000 QuickDisk image

The Akai S612 (1985) and its successors S700 (rack) and X7000 (keyboard, 1986) are 12-bit samplers which store their sounds on 2.8" QuickDisks. The S700 and the X7000 are the same sampler and write the same disks; they also load the disks of the S612. These samplers are not related to the Roland S-7xx series. A QuickDisk side holds a single sample. The disks get onto a computer as images of the HxC floppy emulator or FlashFloppy (Gotek) in the QuickDisk format (*.qd*), which hold the raw MFM track of a disk side. The format is described in *documentation/design/AKAI_S700_X7000_FORMAT.md* and *AKAI_S612_FORMAT.md*.

When reading, one disk becomes one multi-sample with one zone:

* S700/X7000 disk: the sample with its start, end and loop (forward, alternating or a drum trigger which plays to its end), its sample rate (one of the 41 rates of the sampler from 3.9 to 39.6 kHz), root key and fine tuning, and its key range, transposition and constant pitch from the first of the 32 programs in which the sample is used. The sound settings are converted as measured on an X7000: the loudness (0.345 dB per step) and its velocity sensitivity, the 6-pole low-pass filter (306 Hz to 16.2 kHz) and its velocity sensitivity, the release time and the vibrato (speed, depth, delay and the modulation wheel). A disk holds the key ranges of its sample only, the programs of a bank which spans several disks are not combined. Many sounds decay within the sample memory and keep the loop which the sampler sets by default over the last 17 samples, which only repeats the silence after the sound; such a loop (more than 34 dB below the peak of the sample) is left out.
* S612 disk: the sample at 31,250 Hz on the keys 36-96, with its start, end and loop (forward or alternating), its transposition and fine tuning (1/8 semi-tone steps); the S612 plays the sample with its recorded pitch on key 72 minus the transposition. Its filter, decay and LFO are converted in the same way as the X7000 does when it loads a disk of the S612.

## Akai S900/S950 series disk image

The Akai S900 is a 12-bit sampler, with a variable sample rate from 7.5 kHz through to 40 kHz. Up to 32 samples can be created and stored to disk along with any edit settings. An expanded version, the Akai S950, was released in 1988 alongside the higher end S1000. The S950 soon followed the S900 and offered increased memory and sampling rates. The sample rate was now variable from 7.5 to 48kHz and it could hold up to 99 samples in memory. Memory could be expanded from 750KB to 2.25MB. Unlike the S1000 series, the S900 series allows a sample to loop alternating forwards and backwards.

**Help needed:**
* I am missing the info about the different velocity modulation settings. If you own one of these machines it would be great if you could provide me some examples with different velocity settings (keeping all other parameters identical).
* Furthermore, if you have a HFE file with valid data I would like to take a look.

## Akai S1000/S3000 series disk image

The Akai S1000 and S3000 series are landmark professional digital samplers first introduced by Akai in the late 1980s and early 1990s. The S1000 became widely adopted in studios and electronic music production for its 16-bit PCM sampling, extensive on-board editing, and reliable MIDI integration. The S3000 series built on that legacy with expanded memory, improved filtering, and more advanced modulation and layering capabilities, offering deeper sound design flexibility.

The CD format used with the S1000/S3000 series was a proprietary Akai CD-ROM structure built on standard ISO-9660 physical media but organized according to Akai’s own disk architecture. Data was stored as 16-bit linear PCM sample files along with separate program and keygroup parameter data, arranged in volumes that the sampler’s operating system could index via SCSI. Unlike generic audio CDs (Red Book), these discs were data CDs containing structured directories and allocation tables specific to Akai’s file system, enabling direct loading of samples, programs, and partitions into memory. While ConvertWithMoss cannot directly read the CDs, it can read images created from them with other tools (normally named *.iso) and it can write such images, which can be burned on a CD-ROM or used with a SCSI emulator (e.g. ZuluSCSI, BlueSCSI or SCSI2SD).

Programs of a volume which share their MIDI program number (on the same MIDI channel) are combined into one multi-sample with one group per program: selecting that program number on the sampler activates all of them, so they always sound layered. Many CD-ROMs build their final patches this way from 2 or 3 component programs, e.g. 'DIGIJAZZ A' + 'DIGIJAZZ B' become the multi-sample 'DIGIJAZZ'. Zones with an upper velocity of 0 are skipped: a velocity of 0 is a note-off and can never trigger them - they are used to mute the layers which belong to the partner program and to carry copyright information.

### Source Options

* Combine layered programs (same MIDI program number) into one multi-sample: If enabled (the default), the programs which play layered are combined into one multi-sample with one group per program as described above. If disabled, each program becomes a multi-sample of its own. On the command line use the parameter `S1000CombineLayeredPrograms` with the value `1` or `0`.

### Writing

Each converted multi-sample is written into its own volume, which is named after it and contains its programs and samples. All volumes of a conversion are written into one image (*.iso*); if a library name is set the image is named after it otherwise one image is created for each multi-sample. The volumes are distributed over as many partitions of up to 60MB as required (at most 9, the image is at most 512MB like the commercial CD-ROMs). If the image is full, the remaining multi-samples are not written and listed in the log.

* All groups of a multi-sample are combined into one program. If the option *Write each group as a separate program* is enabled, each group becomes a program of its own instead. All programs of a volume share the MIDI program number 1 and therefore play layered.
* The zones of a program which have the same key range are combined into one key-group, which plays up to 4 samples (velocity layers). Stereo samples are split into a left and a right mono sample (named with the suffixes -L and -R) which are panned hard left and right and occupy 2 of the 4 samples. If a key range requires more than 4 samples or a program more than 99 key-groups, additional programs are created which are layered on top.
* The lowest key of a key-group is C0 (24). If a program contains lower keys, the program is transposed with its octave shift if possible. Otherwise, the key ranges are clipped to start at C0 and zones which lie completely below it are removed.
* The samples are converted to 16-bit. Samples with a sample rate above 44.1kHz are down-sampled to 44.1kHz, samples below 22.05kHz are up-sampled to 22.05kHz.
* Names are converted to the 12 characters of the Akai character set (upper case letters, digits, space and the characters # + - .).
* A volume can contain at most 125 (S1000) resp. 509 (S3000) programs and samples. Zones which do not fit are dropped. The samplers can be expanded to at most 32MB of sample memory; a note is logged if a volume requires more.
* Written are the key and velocity ranges, the root key, the tuning, the key tracking, the volume and panning, the first loop (forwards only) and one-shot zones, the amplitude envelope, the low-pass filter with its envelope (envelope 2), the pitch envelope (if the filter does not use envelope 2), the velocity to volume and to filter cutoff, the pitch-bend range, the polyphony and the vibrato (LFO 1 to pitch).

### Destination Options

* Target Sampler: *S1000/S1100* writes S1000 volumes, programs and samples, which can be loaded by all samplers of the S1000 and S3000 series and the Z4/Z8. *S3000/S3200/S2000/S2800/CD3000* writes the S3000 format, which additionally stores the waveform of the vibrato LFO, the filter resonance and the pitch-bend down range. On the command line use the parameter `S1000TargetFormat` with the value `s1000` or `s3000`.
* Write each group as a separate program: Disabled by default, which combines all groups of a multi-sample into one program (plus additional layered programs if the limits of a program are exceeded). If enabled, each group is written as a program of its own, which keeps the names of the groups and their program settings (e.g. the vibrato and the pitch-bend range) but requires more programs. On the command line use the parameter `S1000WriteGroupsAsPrograms` with the value `1` or `0`.

## Akai MESA

The Akai MESA S3P format is a computer-side representation of Akai S-series program data used by the original MESA (Mac/PC Multi-Editor and Sample Accelerator) librarian/editor software for the [S-3000](#akai-s1000s3000-series-disk-image) family. In practice the .S3P extension contains a classic S3000-style Program (instrument) encoded in a format akin to MIDI SysEx dumps, with the sample waveforms stored externally as accompanying WAV files on a computer. Internally the Program’s structure—keygroups, sample references, mapping, filters and loop parameters—is essentially the same as an Akai S-series Program on disk; MESA simply encapsulates the Akai program data in its own file container for editing and transfer.

## Akai MPC Modern

### Keygroups / Drum

A MPC Keygroup or MPC Drum setup is stored in a folder. It contains a description file (.xpm) and the sample files (.WAV). Both keygroup and drum types are supported. Each pad of a drum program is mapped to the MIDI note which is set for the pad.

There are 2 different formats of the description file, both can be read: MPC 2 programs are XML files with the samples in the same folder. MPC 3 programs (written by MPC 3.11 or later) have the same structure as the program of a track, see below, and their samples are in a folder which ends with '_\[ProgramData\]'. Plugin, MIDI, CV and audio programs contain no samples and are not supported.

### Akai MPC Project/Track

A track file (*.xty for keygroup tracks, *.xtd for drum tracks) is a MPC v3 specific file that saves all settings, samples, macros, FX and MIDI data associated with a track. A track consists of two elements; the track file itself and a trackData folder containing the samples used within the track (ending with '_\[TrackData\]'). The keygroup or drum kit of the track is extracted as a multi-sample source.
A project file (*.xpj) contains all track and project settings. All tracks which contain a keygroup or a drum kit with samples are extracted as a multi-sample source, its samples are in a folder which ends with '_\[ProjectData\]'. Uncompressed MPC 3 files can be read as well.

If 'Performance' is selected as the source type, project and track files are read as performances: each track which contains a keygroup or a drum kit with samples becomes one instrument with the MIDI input channel ('All' or 1-16), the volume and panorama of the track mixer and the transposition of the keygroup (drum kits are not transposed).

### Source Options

* Ignore Loops: There are XPM files which do not contain loops but the related WAV files do (seems to happen with the MPC Autosampler). ConvertWithMoss uses the loops from the WAV files in that case. This might not be what you intended if a multi-sample should be one-shot. Enable this option to ignore the loops.

### Destination Options

* Output Format (only shown if 'Preset' is selected as the destination type): Writes either a MPC 2 keygroup - a folder with the description file (.xpm) and the samples - or a MPC 3 track file (.xty) with its sample folder (ending with '_\[TrackData\]'). The track files replicate the complete 'SerialisableTrackData' structure of files written by MPC firmware 3.7 - all 128 instrument slots with their layers, the key-group performance controls and the sample list. They were tested with the MPC 3.11 desktop software.
* If 'Performance' is selected as the destination type, a MPC 3 project file (.xpj) is written with its sample folder (ending with '_\[ProjectData\]'), independent of the Output Format. Each instrument becomes one keygroup track with its MIDI input channel, volume, panorama and transposition.
* If 'Preset Library' is selected as the destination type, all multi-samples are written as keygroup tracks into one MPC 3 project file (.xpj) with its sample folder, independent of the Output Format. The tracks receive on all MIDI channels. The projects are based on an empty project written by the MPC 3.10 software and require MPC firmware/software 3.10 or later. They were tested with the MPC 3.11 desktop software.
* Limit layers to (only shown if 'Preset' is selected as the destination type): MPC Firmware 3.4 increased the number of possible layers in a keygroup to 8. This option allows you to choose between 4 (for older firmware revisions) or 8. Projects (Preset Library, Performance) always use 8 layers since they require MPC 3.10.

### Destination Restrictions

* A round robin or random keygroup can only contain up to 4/8 layers (groups), since the MPC picks one of the layers of a keygroup. An error is displayed in this case and the additional layers are left out.
* Only 128 keygroups are allowed. An error is displayed if there are more. XTY and XPJ files only contain the first 128 keygroups. XPM files contain all of them but might not be loadable.
* The trigger mode (one-shot, note-off, note-on) is a setting of the whole keygroup. In XTY and XPJ files zones with different trigger modes are therefore written to different keygroups, even if they have the same key range.
* The mute group (exclusive group) is a setting of the whole keygroup as well. There are 32 mute groups; if the numbers of the source are higher, they are numbered consecutively. If there are more than 32 different groups, the additional ones are not written.
* The tuning of a layer is limited to 36 semitones up and down. Larger values are stored by moving the root note. If this is not possible (the sample does not follow the keyboard or the root note would leave the MIDI range), the tuning is limited and an error is displayed.
* A project contains up to 128 keygroup tracks; further instruments are not written. A track has no fine tuning, it is added to the tuning of the samples.

## Akai MPC60

Reads Akai MPC60 Set files (*.SET). Such files are monoliths containing the samples as well. This format stores 32 'pads'. Each pad is assigned to 1 MIDI note but they must not and the default is that they are off. Therefore, the pads are simply mapped to MIDI keys in ascending order starting with MIDI note 36.   
A pad can reference another pad for a velocity split.

The sampling rate is fixed to 40kHz which is quite uncommon and some programs might not be able to play it back.

Floppy disk backups (ending with *.IMG or *.HFE) in MPC60 format can be read as well.

**Several parameters are still unknown. Currently, mainly the samples and names are converted. Please get in touch if you have a MPC60 and can spend some time in analysis by storing different parameter settings.**

## Akai MPC500/MPC1000/MPC2500

Reads Akai MPC500/MPC1000/MPC2500 programs (*.PGM) which reference WAV files. This format stores 64 'pads'. Each pad is assigned to 1 MIDI note and can contain up to four samples with different velocity settings.

**I am missing the info about the filter envelope. If you own one of these machines it would be great if you could provide me some examples with different filter envelope settings (keeping all other parameters identical).**

## Akai MPC2000/MPC2000XL/MPC3000

Reads Akai MPC2000/MPC2000XL/MPC3000 programs (*.PGM). This format stores 64 'pads'. Each pad is assigned to 1 MIDI note and can contain up to three samples with 2 velocity splits. All PGM files can only reference SND's in the same folder as the PGM.

CD-Rom/Harddisk backups (ending with *.ISO, *.IMG or *.HFE) in MPC2000 and MPC2000XL format can be read as well.

## Akai MPC5000

The Akai MPC5000 has 2 program formats which reference WAV files. The samples must be in the same folder as the program. Both can be read and written. **Written programs can be loaded in the MPC 3 software but are not verified on a MPC5000. Please get in touch if you have one and can test them.**

* Drum programs (*.50s) contain 64 'pads'. Each pad is assigned to 1 MIDI note and can contain up to four samples. If a pad also plays other pads ('Simultaneous Play'), their samples are mapped to the note of this pad as well.
* Keygroup programs (*.50k) contain up to 128 keygroups. Each one covers a note range and can contain up to four samples.

The level, panorama, tuning, velocity ranges, zone play (velocity, cycle, random), play mode, mute group, amplitude envelope, the influence of the velocity on the level, the low-pass filter incl. its envelope and the influence of the velocity on the cutoff and the LFO (pitch, level and filter cutoff) are converted. The transpose, tuning, level and panorama of a program are added to its samples. The loops are read from the WAV files. Programs which the MPC5000 stored in the format of the MPC1000 (*.PGM) are read with the format *Akai MPC500/MPC1000/MPC2500*. The file format is described in *documentation/design/AKAI_MPC5000_FORMAT.md*.

**Several parameters are still unknown: the other filter types, the delay of the LFO, the falling saw waveform and the pitch bend range. LFOs which are synchronized to the tempo are ignored. The times of the envelopes and the speed and depth of the LFO are estimated. The slope of the filter, the amount of the filter envelope and the influence of the velocity on the level and of the modulation wheel on the LFO are derived from the structure of the files and could not be verified. Please get in touch if you have a MPC5000 and can store some programs with different parameter settings.**

Each written program is stored in its own folder together with its samples (WAV files with 16-bit and up to 44.1kHz). The names of programs and samples are limited to 16 characters.

### Destination Options

* Program Type: *Automatic* creates a drum program if all zones cover only 1 key and not more than 64 keys are used, otherwise a keygroup program. *Keygroup program* and *Drum program* always create the selected type. On the command line use the parameter `MPC5000ProgramType` with the value 0 (automatic), 1 (keygroup) or 2 (drum).

### Destination Restrictions

* A keygroup or pad contains up to 4 samples. They are either selected by the velocity, overlapping ones play at the same time, or played one after the other respectively randomly. If a source combines both, only the first sample of each velocity range is used.
* Keygroup programs: Samples with the same key range which do not fit into one keygroup or have different envelope, filter or LFO settings are put into additional keygroups which overlap. Only 128 keygroups are allowed, the remaining ones are dropped.
* Drum programs: If a pad has more than 4 samples the additional ones are dropped. The mute group, the envelopes, the filter and the LFO of a pad are taken from its first sample. The modulation wheel is not supported. Only 64 keys can be used, the remaining ones are dropped.
* Only low-pass filters are written. The pitch envelope and the pitch bend range are not written. There is only 1 LFO, its settings are taken from the strongest modulation. A falling saw is written as a triangle and its delay and fade-in are not written. The times of the envelopes and the speed and depth of the LFO are estimated.
* The maximum level of a sample is 0dB. If there are louder ones, all samples are lowered to keep the balance.

## Arturia Synclavier V

Arturia's Synclavier V (developed with Synclavier Digital) recreates the classic Synclavier synthesizer. Its *Export Preset* and *Export Bank* functions produce *.synx* files: ZIP archives which contain one preset file per exported preset. A preset holds up to twelve *partials* (layers); each partial can either synthesize its sound (FM plus resynthesis frames) or play a referenced sound file directly (its carrier is in *Audition* mode). Sound files are referenced by name and live in the Arturia sample pool (`/Library/Arturia/Samples/Synclavier V/` on macOS, `C:\ProgramData\Arturia\Samples\Synclavier V` on Windows) or, for imported samples, under their original absolute path.

Reading: every preset of a synx file (a bank export contains several) becomes one multi-sample. Partials which play a sound file become its groups/zones with their key window and cross-fades (the *keyboard envelope*), velocity window and cross-fades (the *crossfade envelope*, when the dynamic envelope source is velocity), root key, fine tuning (file tuning plus the partial tuning, transpose and octave), volume (partial plus file volume), panning, sample start/end, loop (either the explicit file loop or, with the *intrinsic* option, the loop stored in the WAV file itself) and the volume envelope (delay, attack, initial decay to the sustain level, final decay as release; the times run through the quantized Synclavier time table). Referenced sound files are first taken from the audio embedded in the preset itself (exports are self-contained), then searched under their absolute path, relative to the synx file and in the Arturia sample pool. Synthesis-only presets contain no audio to convert and are skipped with a note - the same applies to presets whose samples were only the source of a resynthesis (the classic *Time Slices*).

Writing: each sample zone becomes a partial in Audition mode (at most 12 zones - reduce the number of layers if necessary), with the same parameters as above; velocity layers set the dynamic envelope source to velocity. The samples are embedded in the written preset files, exactly as the application's own exports do, so a written synx file is self-contained. All other synthesis parameters come from a neutral template. To use a converted file, import it into Synclavier V (verified with version 2.13); alternatively the archive can be unzipped and its presets renamed to *NN-Entry.txt* for the Synclavier Regen, as described in the Synclavier Regen documentation supplement. Writing a library creates one synx file which contains all the presets, like a bank export.

### Destination Options

The *Write the samples into a sample pool folder* option additionally writes the samples as plain WAV files under `User/&lt;preset&gt;/` next to the synx files. This works around a flaw of the application's import: the embedded samples are loaded into the running instance but not copied into the sample pool - they are extracted relative to the working directory of the host process - so a preset loaded from the browser database in a later session reports its samples as missing at the pool path (and the standalone application, whose working directory is not writable, fails the import altogether; import inside a DAW). Merging the written *User* folder into the Arturia sample pool (see above for its location) makes the imported presets permanent.

## Audiomodern Soundbox

Soundbox is a sample player plug-in with 4 layers; each layer plays one *group* which contains the mapped samples. Sound packs (*.sbpack*) are ZIP archives with the pack description, all presets and all samples, they are installed with the *Import* function of the plug-in.

Reading: every preset of a pack becomes one multi-sample. Each active layer becomes a group with its samples as zones: key range, root note, velocity range, sample start/end, loop with cross-fade (also ping-pong), reverse play-back, volume, panning and tuning. The layer volume, fine tune, transpose and octave settings as well as the amplitude envelope (ADSR) of the layer engine are folded into its zones. A filter effect in one of the 4 effect slots of the layer (or of the master) becomes the filter of its zones with its cutoff and resonance; the voice mode (mono/legato/poly) and the glide of the first layer become the polyphony and portamento of the instrument. The other 9 effect types (reverb, delay, EQ, distortion, chorus, phaser, lofi, compressor, noise) have no counterpart in the multi-sample model and are not converted. The round robin layers which newer plug-in versions support are read as separate groups with round robin play logic. The fade-in/out of a sound and all the sequencer, arpeggiator and effects settings are not converted. The envelope values are the 0-100% knob positions of the plug-in. The time laws were measured with plug-in 1.2.1 and are converted accordingly: the attack knob maps linearly to 0-4 seconds, the release knob linearly to 0-20 seconds (the decay knob is assumed to follow the release law; it is inaudible at the 100% sustain which all factory presets use).

Writing: each multi-sample source becomes one preset of the written pack (writing a library creates one pack which contains all the presets). The round robin groups of the source become the round robin layers of one Soundbox group (verified with plug-in 1.2.1); all other groups are mapped to the up to 4 layers of the preset, which play simultaneously - since every zone keeps its velocity range this makes no audible difference. More groups than layers are merged into the first layer. The panning is stored per sound. Gain and the fractional part of the tuning which is common to all zones of a layer is stored lossless in the layer parameters, the rest per sound (the tuning in full semi-tones, the gain as a percentage which cannot exceed 100%). The amplitude envelope of the first zone becomes the layer ADSR, and a filter which is common to all zones of a layer is written as a filter effect into its first effect slot. To use the written pack, import it into Soundbox with the *Import* button of the preset browser.

## Bitwig Multisample

This open format is currently supported by the stock sampler in Bitwig Studio and Presonus Studio One. A multisample file is a zip archive which contains all samples in WAV format and a metadata file in XML format.
It supports multiple groups, key and velocity crossfades as well as several metadata information: creator, sound category and keywords.

The parser supports all information from the format except the group color and select parameters 1 to 3, which are not mappable.

The format has no key-switches. When writing, each key-switch (articulation) gets its own slice of the select range (`<select>`) and the articulation is chosen with the Select parameter of the Sampler, which can be controlled directly, automated or modulated. Since the position of the Select parameter is not stored in the file, the default articulation gets the first slice and is heard with the Select parameter at its minimum; the others follow in ascending order of their key-switches. The log lists the range of each articulation. When reading, the select range is ignored.

This converter supports (split) stereo uncompressed and IEEE float 32 bit formats for the WAV files.

## Bitwig Preset

Presets of Bitwig Studio (*.bwpreset*) which contain a *Sampler* or a *Drum Machine* device. In contrast to the Bitwig Multisample format, a preset contains the settings of the Sampler as well, e.g. its envelope and filter. The samples are stored in the preset.

As a source, each Sampler in the preset becomes one multi-sample, also if it is inside of another device, e.g. an *Instrument Layer*. A Drum Machine becomes a drum kit: each pad with a Sampler becomes a group which is mapped to the note of the pad. Pads which choke each other become choke groups, muted pads are not converted. Converted are the zones with their key and velocity ranges and crossfades, loops, tuning, gain, round robin, one-shot, the number of voices, the amplitude envelope incl. its curves, the velocity sensitivity and the filter. The pitch and the cutoff of the filter have no envelopes in the Sampler, therefore *ADSR* modulators which are assigned to these 2 parameters are converted. Not supported and logged are sliced samples, other modulators, the bell filter, the play modes except Repitch and the select ranges. Glide, effects and all other devices are ignored. Presets of all versions of Bitwig Studio can be read, also if the Sampler uses a SoundFont or a multi-sample file.

The presets of the packages from the Bitwig website are encrypted and cannot be read. Only presets which were saved by yourself are supported.

As the destination, a preset with one Sampler is written, also for drum kits. It requires Bitwig Studio 6.1 or newer. The Sampler has only one envelope, filter, panorama and velocity sensitivity for all samples. If they are different, the settings which fit to most of the samples are used and the difference is logged. Split stereo samples are combined to stereo samples. The Sampler has only filters with 2 and 4 poles: 1 pole becomes 2 and 3 poles become 4. Each part of the envelope can last up to 10 seconds. Key-switches are written as select ranges in the same way as for the Bitwig Multisample format.

### Destination Options

* Options to write/update [WAV Chunk Information](#wav-chunk-information)

## Casio FZ-1/FZ-10M/FZ-20M

The Casio FZ series are 16-bit samplers from 1987 with a built-in 3.5" floppy drive. The implementation follows the official 'FZ-1 Data Structures' documentation from Casio.

As a source, floppy disk images (*.img*, raw 1,310,720 bytes, or *.hfe* for HxC/Gotek floppy emulators) as well as bare dump files (*.fzf* full dump, *.fzv* voice, *.fzb* bank - both with a file head and in the head-less layout of the *fzdump* utility, in which the circulating libraries like the factory library come) are read. Files which span several disks are merged automatically if the disk images are in the same folder. Each bank of a dump becomes one multi-sample: its areas define the key splits, velocity splits, area volumes and the root keys; the voices provide the 16-bit samples (36, 18 or 9 kHz) with their sustain loop, loop cross-fade, pitch correction, play mode (normal or reversed), the velocity to amplitude depth, the amplitude and filter envelopes and the filter with its resonance. Dumps without a bank become one multi-sample from the key ranges of the voices. The pitch bend range is read from the effect parameters. The envelope rates and the filter cutoff of the FZ have no documented unit, they are converted with an approximated law.

As the destination, a ready-to-use floppy disk image (*.img*) with one full dump file is written, which can be written to a disk or copied to a floppy emulator. The zones become the areas of a bank with one voice each (up to 64). Samples are converted to 16-bit mono; their sample rate is kept and the difference to the closest FZ hardware rate is compensated with the pitch parameter of the voice, so the samples are stored without any loss. If the samples do not fit onto the 1.25 MB of a floppy disk, zones are dropped from the end with an error message. Writing has not been verified on real hardware yet.

## Cockos Reaper (ReaSamplOmatic5000)

Reaper is a digital audio workstation which contains the simple sampler plug-in *ReaSamplOmatic5000*. It can only play one sample, therefore a multi-sample is a track with one plug-in for each sample. This format converts such tracks. To convert complete songs, see the chapter [Supported Project Formats](README-PROJECT-FORMATS.md).

* Source: Reaper projects (*rpp*), track templates (*RTrackTemplate*) and FX chains (*RfxChain*). All active ReaSamplOmatic5000 plug-ins of a track are combined to one multi-sample with the name of the track. If a project is read as a performance, the volume, panorama, mute and solo settings of the tracks are used as well. Plug-ins in FX containers and instances with several samples are not supported.
* Destination *Preset*: A track template with one track. The samples are stored in a folder next to it.
* Destination *Preset Library* and *Performance*: A folder with a Reaper project, which contains one track for each multi-sample. The samples of each track are stored in a sub-folder. The folder can be moved to another location. For a performance, the plug-ins only play the notes on the MIDI channel of their instrument.

The tracks are prepared to play all MIDI inputs, you only need to arm them for recording.

The following limitations apply:

* **A track template contains the full paths of its samples**, since Reaper does not search them relative to the template. Do not move the samples after the conversion. Directly convert to the final location, e.g. to the sub-folder *TrackTemplates* of the Reaper resource folder. To open this folder, select *Options - Show REAPER resource path in explorer/finder...* in Reaper.
* A multi-sample with many samples creates the same number of plug-ins on the track, which can be 100 and more. Reduce the number of samples with the processing options if this is a problem.
* ReaSamplOmatic5000 has no filter, LFO, pitch envelope, choke groups, cross-fades of keys and velocities, reversed playback, legato trigger and samples which are played at the end of a note. The maximum times of the envelope are 2 seconds for the attack and 4 seconds for the release. The log contains a message if one of these settings is used.
* The maximum level is +6dB. If a sound is louder, the volume of the track is increased instead.
* Loops always run to the end of the played part of the sample. The part behind the loop is not stored.

### Destination Options

* Options to write/update [WAV Chunk Information](#wav-chunk-information)

## CWITEC TX16Wx

TX16Wx is a free sampler plug-in available for Windows and MacOS. TX16Wx Professional is the commercial expansion of TX16Wx. It adds some advanced features like effects, signal routing or trigger switching. But the free version is already very powerful and covers all of the features that ConvertWithMoss supports.

The output formats use a XML format and keep the samples separate. There following file formats are supported:

* txprog: Single program files.
* txbank: A bank of program files, the program files are only referenced and individual txprog files are created as well.
* txperf: A performance which contains performance settings for several program files, the program files are only referenced and individual txprog files are created as well.


The two LFOs are converted from and to the entries of the modulation table which route them to the pitch (vibrato), the volume (tremolo) and the filter frequency, incl. the modulation wheel as the via source of such an entry, which scales the modulation between the amount and the via amount. The wave form, rate, fade-in, start position, key sync and amplitude of the LFOs are converted; a tempo synchronized rate is read as the rate in Hertz, the wave form Exponent as a triangle.

Key-switches are read and written as group switchers (`<switcher>`, TX16Wx Professional only). A group with a key-switch plays if its key was the last one pressed in the key-switch range (the 'last' condition). When writing, the key-switch range covers all key-switches and the default key is set in every switcher. When reading, a range of 'last' keys uses its lowest key; all other conditions of a switcher (down, up, previous, random, BPM, sequence, modulation source) are ignored and logged.

### Destination Options

* [Sample File Format](#sample-file-format): WAV, AIFF or FLAC.

## DecentSampler

The Decent Sampler plugin is a free (but closed source) sample player plugin that allows you to play sample libraries in the DecentSampler format (files with extensions: dspreset and dslibrary). See https://www.decentsamples.com/product/decent-sampler-plugin/
The format specification is available here: https://www.decentsamples.com/wp-content/uploads/2020/06/format-documentation.html#the-sample-element

A dspreset file contains a single preset and the description of the multi-sample. The related samples are normally kept in a separate folder. WAV, AIFF and FLAC files are supported. A dslibrary file contains several dspreset files including the samples compressed in ZIP format. A dsbundle is similar but uncompressed.

There are no metadata fields (category, creator, etc.) specified in the format. Therefore, information is stored and retrieved from Broadcast Audio Extension chunks in the WAV files. If no such chunks are present an [automatic detection](#automatic-metadata-detection) is applied.

A pitch LFO (vibrato) is converted as an `<lfo>` bound to the group tuning, carrying its rate (in Hertz), depth and delay. The oscillator's fade-in has no equivalent and is dropped, and the waveform is mapped to the nearest of sine, square and saw. A volume LFO (tremolo) is converted as an `<lfo>` bound to the group volume in the same way; since the volume parameter is linear, the depth in decibels is translated into the linear swing whose lowest point lies that many decibels below full volume.

Key-switches are read and written. DecentSampler has no dedicated key-switch setting, a key-switch is a MIDI note (`<note>` in the `<midi>` section) whose bindings enable the groups of an articulation and disable the groups of the others. When reading, notes whose bindings all switch groups on or off (by their index or tags) with a fixed value are recognized as key-switches, the names are taken from the options of a menu which switch the same groups and the default is the key-switch whose groups are enabled when the preset is loaded. A group which is enabled by several key-switches always plays. When writing, a note is created for each key-switch, only the groups of the default key-switch are enabled and the keys of the key-switches are colored on the keyboard, each with a different color (unless the template already colors the keyboard). Since coloring disables the highlighting of the playable keys, they are colored as well.

### Source Options

* Create one multi-sample per group: Creates a separate multi-sample for each group instead of one multi-sample which contains all groups. Intended for presets which contain several alternative kits or articulations as groups and switch between them via their user interface (only one group is enabled at a time). Disabled groups are converted as well when this option is enabled; when it is off, only the enabled groups are converted.
* Log unused XML elements and attributes: If enabled the XML elements and attributes which are not used in the translation process are logged.

### Destination Options

* Output Format - Create Bundle: Choose to create a bundle (instead of single presets or a library).
* Make monophonic: Restricts the sound to 1 note, use e.g. for lead sounds. If it is disabled, the polyphony of the source is applied instead (if it has one).
* Add low-pass filter to all groups if none is present: This always adds a low-pass filter on a group level, if no filter is present yet in the source material. Enable it if you want to have controls for a filter envelope in your template.
* Template and resources folder: Allows to modify the UI and effects section of the presets (see below).
* [Sample File Format](#sample-file-format): WAV, AIFF or FLAC.
* Options to write/update [WAV Chunk Information](#wav-chunk-information).

A one-shot is written by switching off the amplitude envelope of its samples (ampEnvEnabled), unless a sample is looped, since it would never stop then. The samples of an exclusive group carry a tag by which they silence each other (silencedByTags).

If no 'Template and resources folder' is configured the default template is used which creates several controls for an amp envelope, a lowpass filter with envelope, a delay and reverb as well as pitch-modulation via mod-wheel.
To modify this template, first create an empty folder somewhere on your disc. Select this folder in the 'Template and resources folder' field. Then click on the button 'Create template in the selected folder'. This copies the template 'ui.xml' into this folder. You can copy additional images and documentation files to the folder. These resource files will be added to the output as well. This template will be applied to all created dspresets. But note that you can have multiple templates if you use several template folders which can then be switched for each conversion run.

The template can contain 1 effects, modulators, midi and ui tag. The content of the modulators-tag will be added to the existing modulators-tag which gets created by ConvertWithMoss. Make sure to use the correct indices!

There are two issues with amplitude envelopes:

1. If an envelope is applied to a certain level (sample, group or instrument) it does not work to change the values with a knob on a different level. Therefore, ConvertWithMoss tries to set the envelope on the highest possible level (the instrument) if all of the sample envelopes are identical.
2. If controls are assigned to an envelope value to change it, it will not pick up this value but will use the value set for the control-element instead. To work around this issue the following variables can be used in the template and will be replaced with the instrument amplitude values:

* %ENV_ATTACK_VALUE%
* %ENV_DECAY_VALUE%
* %ENV_SUSTAIN_VALUE%
* %ENV_RELEASE_VALUE%
* %ENV_VELOCITY_SENSITIVITY%

## discoDSP Bliss

Bliss is a multi-platform (Windows, MacOS & Linux) sampler by discoDSP (https://www.discodsp.com/bliss/).
It provides support for multi-samples and a bank system (containing up to 128 patches).
Both the program (.zbp) as well as the bank (.zbb) are stored as monoliths (zipped) with a XML description file and all samples. The samples are stored in FLAC format (16/24 bit). The full format specification is available here: https://github.com/reales/bliss-format.

Key-switches (Bliss 3.8 or later) are read and written. A zone with a key-switch (`sw_last`) plays only if its key-switch was the last one played in the key-switch range (`sw_lokey` to `sw_hikey`), zones without a key-switch always play. The format defines neither a default key-switch nor names for the key-switches, therefore they get lost when writing.

## Downloadable Sounds (DLS)

The DLS format (*.dls) is a standardized file format developed for storing and distributing collections of digital musical instrument sounds, enabling their use in software synthesizers and hardware devices compatible with the MIDI protocol. It encapsulates audio samples, instrument definitions, articulations, and performance parameters into a single file. Developed in the 1990s initially by the Interactive Audio Special Interest Group (IASIG) and later standardized by the MIDI Manufacturers Association (MMA), with the first formal specification released in 1999.
There is no write support.

The amplitude and pitch envelopes, the sample loops and a pitch LFO (vibrato) are read. The vibrato's depth, its frequency (converted from absolute pitch cents to Hertz) and its start delay are carried over to the pitch LFO. Only a connection which is not modulated by a controller is read as the vibrato; the format normally contains a second one controlled by the modulation wheel, which is the amount the wheel can dial in and would sound permanently if it were converted. A volume LFO (tremolo) is read from an uncontrolled connection of the oscillator to the gain under the same rule; it shares the frequency and delay of the vibrato since the format has only one modulation oscillator.

## Dream SAM9407 Sound Bank

The sound banks (*.94b*) of the Dream SAM9407 synthesizer chip and its compatibles, which were used on sound cards like the Guillemot Maxi Studio ISIS / Maxi Sound 64 Home Studio, the Terratec EWS64 and the Hoontech SoundTrack. A bank contains instruments (programs) and drum sets with their samples (16 bit, 44.1kHz). Each instrument and drum set becomes a multi-sample, named after the bank with the bank (variation) and program number.

The samples, key and velocity ranges, layers, loops and the tuning are converted, the envelopes, filter and other sound parameters are not (they are not decoded). Instruments which use FM synthesis or samples in the ROM of the sound card cannot be converted, these zones are skipped.
There is no write support.

## Elektron Tonverk

The Elektron Tonverk is a dedicated hardware sampler that marks an important milestone for Elektron as its first instrument to support multi-samples. This allows users to map multiple sampled sounds across keys or velocity ranges, creating more expressive and realistic instruments than single-sample playback alone.

ConvertWithMoss supports two Elektron Tonverk formats: the basic multi-sample mapping files (*.elmulti / *.eldrum) and the full preset (*.tvpst). The file formats are described in *documentation/design/ELEKTRON_TONVERK_FORMAT.md*.

### Multi-Sample Mapping (.elmulti / .eldrum)

The elmulti format is very basic and limited. It only supports the basic multi-sample layout and does not contain any synthesizer parameters like envelopes or filter settings.
Furthermore, even this basic setup has some limitations:

* There are no key ranges, the Tonverk always plays the sample with the closest root note. This can lead to different key-ranges than in the source multi-sample.
* Velocity layers are fixed to the key-ranges (like on the modern Akai MPCs).
* Duplicated velocity layers always result in round-robin of these samples (they do not sound at the same time).
* Only 1 Pitch per key zone can be set which means you cannot tune individual samples.
* A loop needs at least one frame of the sample behind its end and its cross-fade at most as much audio in front of the loop start as it is long, otherwise the Tonverk does not load the multi-sample, and neither a preset with such a loop. A sample whose loop ends on its last frame therefore gets the first frame of the loop appended, which keeps the sound, and the start of a loop whose cross-fade does not fit is moved forward to make room for it; the cross-fade is limited to half of the loop. The start of a single-cycle loop is kept and its cross-fade shortened instead.

#### Destination Options

* Re-sample to 24bit/48kHz: If enabled, samples will be resampled to 24bit and 48kHz. While the device can play other resolutions as well, there are reports of issues when you do so.
* [Sample File Format](#sample-file-format): WAV or AIFF.

### Preset (.tvpst)

In contrast to the mapping files, a Tonverk preset is a full sound that also contains the synthesizer parameters. The sample-based generator machines are read:

* **Multi**: a multi-sample mapped to key- and velocity-ranges.
* **One-Shot**: a single sample mapped across the whole keyboard.
* **Drum**: a kit of eight drum voices, each on its own key with its own settings.
* **Grainer**: granular playback of a single sample. Since grains cannot be represented in the multi-sample model, the sample is converted like a One-Shot; the granular engine parameters are not converted.

The amplitude envelope (AHD or ADSR), the multi-mode filter together with its envelope, the sample loops, gain and panning are converted. The remaining, synthesizer-specific parameters (arpeggiator, effects, global LFOs and the modulation matrix) have no equivalent in the multi-sample model and are therefore not converted.

When writing, the output folder mirrors the SD card of the Tonverk: the preset is written to *User/Presets* and its samples to *User/Multi-sampled Instruments/&lt;preset name&gt;*, from where the preset references them by their absolute path on the card. Copy the presets and the sample folders into the folders of the same names on the SD card; the sample folders must end up exactly there, otherwise the preset does not find its samples. The full parameter block is created from a neutral factory template (effects bypassed, LFOs, arpeggiator and modulation neutralized) and only the converted parameters above are filled in from the source. The preset gets one of the two main categories of the Tonverk, DRUMS for a drum kit or a drum source and KEYS otherwise, and the category and the keywords of the source which match a tag of the Tonverk (e.g. BASS, PAD, STRINGS, SOUND FX, DARK) become its tags.

Note: the Tonverk stores envelope times and the filter cut-off frequency as normalized values using internal, non-published curves. ConvertWithMoss uses documented approximations for these. A Tonverk-to-Tonverk conversion is therefore loss-less, while a conversion to or from a unit-based format (such as Waldorf Quantum/Iridium or the Synthstrom Deluge) is a close approximation.

#### Destination Options

* Output Engine: Selects which machine to write. *Multi-Sample* and *Drum Kit* force that machine; *Auto (from source)* writes a Drum machine when the source looks like a drum kit (a percussion category or up to eight single-key zones) and a Multi machine otherwise.
* Remove category tag at name start: If enabled, a category tag written in upper case at the start of the name is removed from the preset name, e.g. 'PAD Poly800 Better Than a 106' is written as 'Poly800 Better Than a 106', since the display of the Tonverk shows only the start of a long name. The tag still sets the category and the tags of the preset. Off by default.
* Number presets starting at: If a number is entered, the presets get a three digit number in front of their name like the factory presets, e.g. '176 Poly800 Better Than a 106' (the factory presets use the numbers 001 to 175). The numbering starts with this number for every conversion and follows the order in which the presets are converted, which is the alphabetical order of the source files. Since the preset folder of the Tonverk has no sub-folders, this keeps the presets of a library together. Empty by default (no numbers). CLI: `TonverkFirstPresetNumber=176`.
* Re-sample to 24bit/48kHz: If enabled, samples will be resampled to 24bit and 48kHz. While the device can play other resolutions as well, there are reports of issues when you do so.
* [Sample File Format](#sample-file-format): WAV or AIFF.

## E-mu Emulator

The E-mu Emulator (1981) is the first sampler of the line: a 49 key keyboard whose lower and upper halves each play one *bank* of 8 bit companded samples - about 2 seconds of audio at 27,778 Hz per half - loaded from a single-sided 5.25" floppy disk. The multi-sampling software which followed the initial release divides a half into up to eight zones of equal width which each play one sample, and the disk also carries the operating system of the machine (the Emulator has no ROM), so every sound disk is a boot disk. The disks are written in a FM track format which no PC floppy controller can read, so a disk gets onto a computer as an image of a HxC/Gotek floppy emulator (*.hfe*) or as a raw sector image (*.emufd*, 125,440 bytes, or *.img*).

When reading, one disk becomes one multi-sample: the zones of the lower half (MIDI notes 36-59) and of the upper half (60-84) with their key ranges, and for each zone its root key and fine tuning - the disk stores the sample clock of every key in a pitch table, from which they follow exactly -, its loop, its filter setting (a three step low-pass, whose cutoff frequencies are the ones EMXP assigns) and its audio, which is expanded from the companded bytes the sampler feeds to its AM6072 DAC. A disk which was made before the multi-sampling software existed holds one sample per half, which fills the half. The sequencer memory on the last track is not read.

When writing, one multi-sample becomes one disk. The zones which cover a half of the keyboard are mapped onto the smallest number of zones the sampler offers (1, 2, 3, 4, 6 or 8, of equal width); each zone of the sampler plays the zone of the source which covers most of its keys, but every single key gets the sample clock which the root key and the tuning of its source zone ask for, so no key plays out of tune where the zone borders do not align. The audio is mixed to mono, re-sampled to 27,778 Hz where the source is faster - a slower source keeps its rate, which the pitch table compensates - and companded. A half holds 57,088 bytes of audio; what does not fit is shortened with a message, and a sample longer than a half is shortened to it. Velocity layers are not supported, the loudest layer of a key is used. The disk needs the operating system of the sampler on its first two tracks to boot; the system is copyrighted E-mu code and not part of this program, therefore it is copied from a system file (*.E1O*, as the EMXP project publishes them) or from any Emulator disk image (*.hfe*, *.emufd*) named in the settings. Without one the system tracks stay empty and the sampler cannot boot from the disk. Written disks have not been verified on hardware yet.

### Destination Options

* Output: Write a HxC floppy emulator image (*.hfe*), which is what a Gotek or HxC drive in the sampler reads, or a raw disk image (*.emufd*) for the EMXP and HxC tools. CLI: `EIOutputFormat=hfe|raw`.
* Operating system: The file from which the two system tracks are taken, optional. CLI: `EIOperatingSystem=<path>`.

## E-mu Emulator II

The E-mu Emulator II (1984) stores a *bank* - up to 100 voices, each a sample with its loop and its settings, and up to 100 presets which assign the voices to the 61 keys - on a double-sided floppy disk of 573,440 bytes, of which the first 22 tracks may hold the operating system and the rest the bank. Like the Emulator, it writes a FM track format of its own, so a disk gets onto a computer only as an image of a HxC/Gotek floppy emulator (*.hfe*) or as a raw sector image (*.emuiifd*, *.img*). A bank is also read from a *bank file* (*.eii*), which holds the bank memory alone: the *Sound Designer for EII* file of the 1985 Macintosh software which received a bank from the sampler, as the EMXP tools extract and write it and as Arturia's Emulator II V imports it.

When reading, every preset of a bank becomes one multi-sample. A preset divides the keyboard (MIDI notes 36-96) into ranges which each play a voice at a transposition, and optionally a second voice, so the first voices become the first group of the multi-sample and the second voices the second group. From each voice the name, the loop (when it is switched on) and the audio are read, the latter expanded from the companded bytes which the sampler feeds to its AM6072 DAC; the root key of a range follows from its transposition. The loop is the end of a voice on the Emulator II: the audio in front of it plays once and the loop repeats, so a voice is converted up to the end of its loop. The settings of a voice are converted as well: the 4-pole low-pass filter with its cutoff, Q, keyboard tracking, envelope and velocity amount, the amplitude envelope with its velocity amounts on level and attack, the LFO with its rate, delay and its depths on pitch, filter and level, the fine tuning and the level. They were decoded by aligning the voice records with the SoundFont conversions which EMXP made of the same banks (see the design document); the chorus of a voice is not converted. The sampler saves 485,888 bytes of bank memory; a voice which was sampled into the memory behind that - which happens on a third of the factory disks - is cut there and noted, the rest of its audio is on no disk.

When writing, each multi-sample becomes one preset of the bank, several of them as a library on one disk: the zones of the first group become the voices of the key ranges, the zones of a second group their second voices, and identical audio is stored once. The audio is mixed to mono, re-sampled to the fixed 27,777 Hz of the sampler, companded and, since the sampler plays the loop as the end of a voice, cut at the end of its loop; the fine tuning, the level and the velocity to level amount, the amplitude envelope with its velocity to attack amount, the low-pass filter with its cutoff, Q, keyboard tracking, velocity amount and envelope, and the LFO of a zone are written into its voice; the settings which are not decoded (e.g. the chorus) are taken from a voice of the factory library (an unfiltered piano). The envelope times are rounded to the 31 times which the sampler uses (0.01 to 15.3 seconds), and the sustain of the filter envelope is an approximation, since how the sampler stores it is not fully decoded. The 485,888 bytes of bank memory hold about 17 seconds of audio; a voice which does not fit is shortened or skipped with a message. The operating system is not part of this program; it is copied from a system file (*.E2O*, as the EMXP project publishes them) or from any Emulator II disk image named in the settings. Without one the disk holds the bank alone, which the sampler loads once it has booted from another disk. Written disks have not been verified on hardware yet.

### Destination Options

* Output: Write a HxC floppy emulator image (*.hfe*) or a raw disk image (*.emuiifd*). CLI: `EIIOutputFormat=hfe|raw`.
* Operating system: The file from which the system tracks are taken, optional. CLI: `EIIOperatingSystem=<path>`.

## E-mu Emax / Emax II

The E-mu Emax (1986) is the eight voice successor of the Emulator II, the Emax II (1989) its 16-bit successor. Everything they hold - up to 100 presets, their voices and the audio of all samples - lives in one *bank*, a straight dump of the memory of the sampler. Such a bank is what their floppy disks, their hard disks and the *.EM1* and *.EB2* files of the E-mu sound library contain.

Both samplers use the same structures and are read from the same files; which of the two a bank belongs to is read from the bank itself. Banks are read from *.em1*, *.eb1*, *.em2* and *.eb2* files, from raw floppy disk images (*.em1fd*, *.em2fd*, *.img*, 800 KB: 80 cylinders of 10 sectors on two sides), from HxC floppy emulator images (*.hfe*) of such disks and from hard disk and CD-ROM images (*.ez1*, *.ez2*, *.iso*, *.img*), where every bank of the image is converted. A bank is found by its header rather than at a fixed position, so it does not matter whether a file holds the bank alone, an operating system in front of it, or several banks one after the other.

When reading, every preset of a bank becomes one multi-sample. A preset maps each of the 88 keys of the sampler (MIDI notes 21-108) to a key area, and every key area plays a primary voice and optionally a secondary one - the *Dual Voice* of the sampler - so the primary voices become the first group and the secondary voices the second. From each voice the root key, key range, tuning, attenuation, panning, delay, non-transpose flag, its amplitude envelope with the velocity amount on the level, its low-pass filter with cutoff, Q, keyboard tracking, velocity amount and its own envelope, and the LFO with its rate, delay and its depth on the pitch (vibrato) and on the level (tremolo) are read; from its sample come the loop and the sample rate. The audio of the Emax is expanded from the companded bytes which the sampler feeds to its AM6072 DAC, the same 8-bit-in, 13-bit-out transfer function the Emulator II uses; the audio of the Emax II is 16 bit and is taken as it is.

Note that a bank does not say how many presets it holds and may keep one in any of its 100 slots - the library banks put their sequence demos into the last ones - so every slot is examined. Library banks which were edited on the sampler also contain preset slots whose record was overwritten; those are detected and skipped with a note instead of producing broken multi-samples.

The Emax packs the 48 parameters of a voice into 32 bytes as a bit stream. That packing was resolved by aligning 37,965 voices of the Emax II library CD-ROMs with SoundFont files which EMXP produced from the same banks, so the physical value behind each setting - envelope times in seconds, cutoff frequencies in Hertz, attenuation in decibels - is the one that tool decided on; where the Emax manual gives a range, the two agree exactly. Three parameters are not converted: the LFO variation, which randomises the LFO rate per key, and the two output channel assignments of a voice.

When writing, each source becomes one preset and several sources can be collected into one bank as a library (at most 100 presets). Samples are mixed down to mono - the samplers play one channel per voice and place it in the stereo field with its panning - are encoded the way the target sampler stores them and are de-duplicated by their content, so audio which several zones share is only stored once. Each sample keeps its own sample rate, which the format supports. Every parameter which is read is written back as well, so a bank survives a conversion to and from this format unchanged. The handful of parameters which are not decoded are taken from a template which is the most frequent setting of the factory library, so that a written bank plays with the defaults of the sampler instead of with zeroes. An Emax bank is written as *.em1* with the whole 512 KB of its sample memory, an Emax II bank as *.eb2* with only the audio which is in use, which is the layout EMXP describes for the hard disks and CD-ROMs of the sampler.

Note that the sample memory is small - 512 KB on the Emax, 2 MB on the Emax II - and the parameter memory only 28 KB, which a converted library exceeds quickly; what does not fit is skipped with an error naming the preset or zone. Note also that written banks have not been verified on hardware yet - they round-trip through the reader byte for byte and match the structure of the E-mu library banks.

#### Destination Options

* Target device: Whether to write a bank for the *Emax* (512 KB of companded 8-bit audio) or for the *Emax II* (2 MB of 16-bit audio).
* Sample rate: The rate at which the samples are stored. Both samplers support 10000, 15625, 20000, 22050, 27778, 31250, 41667 and 44100 Hz, and the rate decides both how much audio fits into the sample memory and how far the sampler can transpose a sample upwards (25 semitones at 10000 Hz down to none at 44100 Hz). *Automatic* (the default) keeps each sample at the highest rate which is not above the rate of its source audio, so nothing is ever up-sampled. A source whose zones need more upward transposition than its rate allows is reported, since choosing a lower rate is the way to fix that.

## E-mu Emulator III/IIIX/ESI

The E-mu Emulator III (1987) and its successors - the Emulator IIIX and the ESI-32, ESI-2000 and ESI-4000 - store a sound as a *bank*, a single file which contains both the presets and their 16-bit sample data. The samplers keep such banks on their own disk format, so the files usually carry no extension; when they are written to a DOS/FAT disk the E-mu tools name them *.e3b* (Emulator III), *.e3x* (Emulator IIIX) and *.esi* (ESI series). All three variants use the same structures and differ only in where their address tables sit and how many objects they hold (100 presets and 99 samples for the Emulator III, 256 and 999 for the later ones). The layout was derived from the source code of the GPL tool emu3bm by David García Goñi and verified against the EIIIX and ESI-4000 library CD-ROMs (see *documentation/design/EIII_FORMAT.md*).

Banks are also read directly from CD-ROM and hard disk images of the samplers (*.iso*, *.img*, *.hda*), which use the proprietary E-mu disk filesystem; every bank found in such an image is converted.

Banks which the samplers saved onto floppy disks (*.img*, raw 1.44 MB images) are read as well. A bank which did not fit onto one disk spans a set of disks; the set is assembled automatically when its first disk is read and the other disks are skipped. All disks of a set need to be in the same folder - they are recognized by the bank name in their disk headers, not by their file names, since the collections in the wild number their files in different ways. Floppy sets of the original Emulator III are not supported (only IIIX and ESI sets were available for verification).

When reading, each preset becomes one multi-sample. A preset maps each of the 88 keys of the sampler (MIDI notes 21-108) to a note zone, and every note zone references up to two zones - the primary and the secondary layer - which become the groups of the multi-sample; the velocity ranges the preset assigns to its two layers are applied to them. Presets can be chained with the preset link, which is how the samplers build more than two velocity layers; such a chain is collected into a single multi-sample so that its layers stay together instead of appearing as separate presets. From each zone the root key, key range, tuning, level, panorama, amplitude envelope, velocity-to-level amount, filter (cutoff, resonance, key tracking and filter envelope) and the auxiliary envelope (when it modulates the pitch) are read, as well as the loop of its sample - forward and forward/backward ('fwd/bkwd') loops, the latter becoming alternating loops - and its reverse playback flag. Only the ESI samplers store a filter type; for the Emulator III and IIIX the single low-pass filter of the device is used. Filters which have no counterpart in other formats (phasers, flangers, vocal formant filters and the swept EQs of the ESI) are dropped. Banks whose presets were partly deleted are handled: an empty preset or sample slot is skipped instead of ending the search, so the objects behind it are still converted.

When writing, all groups of a source become presets which are chained with the preset link, one preset per group, and several sources can be collected into one bank as a library. The samples are stored in the bank as 16-bit mono or stereo and are de-duplicated by their content, so a sample which several zones share is only written once. The first and last two frames of every sample are silenced and loop positions are moved away from the sample ends, both of which the samplers require. Note that the key range of the devices is limited to MIDI notes 21-108 and that a bank cannot exceed the 128 MB sample memory of the samplers.

Banks can also be written as a CD-ROM image (*.iso*) with the proprietary E-mu disk filesystem, which is how a converted library reaches a sampler of this generation: these units read neither FAT hard disks nor any other file system of a computer, so their own filesystem is the only way in. The image holds one bank per source instead of merging all of them into one bank - a bank is loaded into the memory of the sampler as a whole, which even fully expanded is a fraction of a converted library. Its geometry, its file entries and its directory copy the Emulator IIIX library CD-ROMs, up to the number of banks a folder holds (112).

Note: written banks have not been verified on hardware yet. They round-trip through the reader and match the structure of the E-mu library CD-ROMs.

#### Source Options

* Prepend the bank name to the preset name: The presets of the E-mu libraries are often named after their articulation or variation ('Dark Tremolo') while the instrument they play is only given by the name of their bank. If enabled (the default), the bank name is put in front of the preset name unless the preset name already starts with it.

#### Destination Options

* Target Device: Selects the bank format to write: *Emulator IIIX (e3x)* or *ESI-32/2000/4000 (esi)*. The Emulator IIIX format is the more compatible one since the ESI samplers read it as well; the ESI format additionally enables the real-time control of the filter Q, which is what the ESI factory banks do.
* Create CD-ROM image (.iso) for SCSI CD-ROM emulators: The banks are written into a CD-ROM image (*.iso*) with the proprietary E-mu disk filesystem instead of into plain bank files. Copy the image to the SD card of a SCSI emulator (e.g. rename it to *CD1.iso* for a ZuluSCSI in CD-ROM mode) and load the banks on the sampler from the emulated CD-ROM drive, exactly like from a library CD-ROM. Each converted source becomes one bank of the image (at most 112) and the library name becomes the name of its folder; without a library name every source becomes an image of its own.

## E-mu Emulator IV

The E-mu Emulator IV series (Emulator 4, E4X, E4XT, E4K, e-Synth, e-6400 and the other EOS samplers, 1994-2002) stores its banks in single *.e4b* files which contain all presets, their parameters and the sample data. A preset layers several voices; each voice maps a set of zones (a key/velocity range referencing a sample) and carries the tuning, volume, filter, envelope and modulation settings for them.

### Reading

Banks can be read from single *.e4b* files and also directly from CD-ROM and hard disk images of the EOS samplers (*.iso*, *.img*, *.hda* - e.g. images for SCSI emulators like the ZuluSCSI or dumps of commercial E-mu CD-ROMs), which use the proprietary E-mu disk filesystem. All banks of an image are read; files of the older EIII samplers, which use the same filesystem for their banks, are skipped.

When reading, every preset of a bank becomes one multi-sample and every voice becomes a group. Names, key and velocity ranges, root keys, tuning, volume, panning, loops, the amplitude envelope with its velocity modulation, the filter (type, cutoff, resonance, key tracking and envelope with its depth), the pitch bend range and the pitch envelope (the auxiliary envelope routed to the pitch) and the 16-bit sample data are read. The per-zone offsets for fine tuning, volume and panning are applied on top of the settings of their voice, and the pitch offset of a sample is applied as a fine tuning as far as it detunes the sample beyond compensating its sample rate. The EOS effect filter types (phasers, flangers, vocal formants, EQ morphs) have no model equivalent, such voices are converted without a filter.

The name of the bank is passed on as the description of the multi-sample, which the formats that have a field of their own for the bank take it from - the Waldorf Quantum/Iridium for example shows it next to the preset name.

The presets of the commercial EOS libraries are named after the articulation or the variation they provide (*Dark Tremolo*, *Long Release*, ...) while the instrument they actually play is only given by the name of their bank. The name of the bank is therefore prepended to the name of the preset as well, except when the preset name already starts with it - the *Dark Tremolo* preset of the *Greek Bazouki* bank becomes *Greek Bazouki - Dark Tremolo* while *Greek Bazouki XS* is kept unchanged. This also keeps the presets of different banks apart, which would otherwise overwrite each other since a name like *Natural Range* is used in many banks. If the folder structure of the source is created, each bank additionally gets a folder of its own.

A written bank does not repeat this in its preset names, since the file itself is that bank and its preset names hold only 16 characters - which the bank alone would fill. The file name of the bank keeps the full name.

### Writing

When writing, each multi-sample becomes one preset; a library collects all multi-samples into a single bank (up to 1000 presets and 1000 samples). Every zone is written as its own voice, which keeps all per-zone settings; the panning, which only exists per zone, is written into the zone entry. Samples are stored as 16-bit mono PCM with their original sample rate (rates above 48kHz, the EOS maximum, are down-sampled); stereo samples are mixed down to mono. Identical samples mapped to multiple zones are stored only once. Since EOS only has a sample-level forward loop, alternating loops are written as forward loops and only the first loop of a zone is kept. The pitch bend range is written in whole semitones and the same for both directions (the larger of the two ranges of the zone), a pitch envelope as the auxiliary envelope with a modulation cord to the pitch. Written banks validate against the reference parser of the mpc2emu project but have not been verified on real hardware yet.

#### Source Options

* Prepend the bank name to the preset name: Enabled by default, see above. Disable it to keep the preset names exactly as they are in the bank - the bank is then only carried in the description, and the written file names are the bare preset names.

#### Destination Options

* Create CD-ROM image (.iso) for SCSI CD-ROM emulators: The bank is wrapped into a CD-ROM image (*.iso*) with the proprietary E-mu disk filesystem. Copy the image to the SD card of a SCSI emulator (e.g. rename it to *CD1.iso* for a ZuluSCSI in CD-ROM mode) and load the bank on the sampler from the emulated CD-ROM drive. This works on all EOS versions and on units which cannot read FAT hard disks (EOS before 4.7); a plain bank file instead requires a FAT formatted hard disk and EOS 4.7 or later.

## E-mu Emulator X

The Emulator X (2004), Emulator X2 (2005) and Emulator X3 (2008) were the software samplers with which E-mu moved its Emulator line from hardware to the PC. They kept the Z-plane filters and the modulation cord architecture of the EOS hardware samplers and were sold both on their own and bundled with E-mu sound cards, together with a large library of sound banks - many of which are conversions of the classic E-mu ROM modules like Vintage Keys, PROcussion and the SP-1200 library.

A sound bank consists of a *.exb* file, which holds all presets of the bank, and a folder named *SamplePool* next to it, which holds one *.ebl* file per sample. The two are linked by the file names: a sample file is called *&lt;bank name&gt;SL&lt;index&gt;.ebl*, e.g. *PROcussionSL018.ebl*. Keep the bank and its sample pool together, otherwise the samples cannot be found.

A preset is a list of voices. Every voice has a key range and a velocity range (both with crossfades), references one or more samples through its zones and carries its own tuning, volume, panning, filter and envelopes. A voice usually maps exactly one sample, so a keyboard map is built from many voices, while velocity layers are built inside the voices. ConvertWithMoss collects all zones which cover the same velocity range into one group.

Reading and writing are supported. Written sample files are byte-identical to the ones the Emulator X writes, but the banks themselves have not been verified with the Emulator X yet.

### Issues and Workarounds

1. Only the parameters which have a counterpart in the model are converted: key and velocity ranges with their crossfades, the original key, tuning, volume, panning, the loop, the amplitude envelope, the velocity to volume modulation, the filter type, cutoff, resonance and key tracking, the filter envelope, the pitch envelope (the auxiliary envelope routed to the pitch) and the category of the preset. The LFOs, function generators, arpeggiator and the remaining modulation cords are written with the defaults of the factory banks.
2. The chunks of the format are versioned and several generations exist. All of them can be read; sample files are always written in the newer of the two layouts, which is what the Emulator X3 uses.
3. Of the 55 filter types, only the low-pass (2, 4 and 6 poles), high-pass (2 and 4), band-pass (2 and 4) and the contrary band-pass, which is the closest the format has to a notch, have a model equivalent; the swept EQs, phasers, flangers, vowel formant filters, distortions and morph filters are read as 'no filter'. A wide open low-pass, which is how the factory banks express an unfiltered voice, is read as 'no filter' as well and is written back as the 'No Filter' type. The format stores no static filter resonance: the banks set it with MIDI controller B and its initial value, which is read as the resonance the voice starts with; the resonance is written the same way.
4. Many presets park the filter cutoff at the bottom and open it again with a modulation cord. Two cases are converted: an assignable MIDI controller, whose initial value the preset stores and which therefore gives the cutoff the voice actually starts at, and the filter envelope. If the cutoff is parked but is opened by a modulation source which cannot be converted, no filter is written at all, because a filter at 57 Hz without its modulation would turn the voice into silence.
5. The E-mu factory banks set the volume of every voice to the maximum of +10 dB, so converting them applies that gain. Reduce it with the processing options if the result clips.
6. Sample files (*.ebl*) can also be read on their own, which gives one multi-sample per sample and is useful for a sample pool without its bank. Sample files which belong to a bank in the same folder are skipped, because they are already read through that bank.
7. The category which the sound designer gave a preset ('Synthesizer', 'Keyboard - GM') is read and written. Since the model has a fixed set of categories, the category is mapped onto the closest one of those, so a bank written back from an Emulator X source carries the mapped name and not the original wording.
8. A written bank is not byte-identical to the bank it was read from, even though its audio data is: two per-sample fields are not reproduced. One is a value which is a constant in some banks but differs per sample in others, where it looks like a check sum; the other is a comment which names the sound set a sample was originally taken from. Neither can be derived from the converted data. The sample names themselves are kept.

## Ensoniq EPS/EPS16+/ASR-10

The Ensoniq EPS, Ensoniq EPS16+, and Ensoniq ASR-10 were influential hardware samplers from the late 1980s and 1990s, known for their distinctive sound, practical workflow, and integrated sequencing features. The EPS made professional sampling more accessible, while the EPS16+ added effects processing and stereo audio routing. The ASR-10 extended the series with greater processing power, improved editing, and expanded performance capabilities.

The file format is more or less identical on the 3 models with the additions of the added parameters of the later models (all files can be exchanged between the models). However, there are plenty of different storage formats which contain the actual instrument files:

* HFE, GKH, EDE, EDA: These formats contain the data of a full diskette with some additional metadata.
* IMG: The raw data of a diskette without any addition information.
* ISO: FAT file system which can contain many EPS/ASR files.
* EFE: This format contains exactly 1 EPS/ASR file with additional metadata.

ConvertWithMoss can read them all but writing is not supported.

## Ensoniq Mirage

The Ensoniq Mirage, introduced in 1984, was a groundbreaking 8-bit digital sampler that democratized sampling technology for musicians. Priced at around $1,695, it was one of the first affordable samplers on the market—a fraction of the cost of competitors like the Fairlight CMI or E-mu Emulator. The Mirage featured 8-voice polyphony, a small 2-digit LED display, and used 3.5" floppy disks for storing samples and sounds. Despite its limited memory (just 128KB) and lo-fi character, it became hugely popular in the mid-1980s and found its way onto countless recordings across pop, hip-hop, and electronic music.The Mirage was available in both keyboard (DSK-1, DSK-8) and rack-mount (DSM-1) versions.

Its open architecture was fairly unusual for hardware of that era and gave the Mirage an active user community of developers and enthusiasts who continued to push the instrument's boundaries well beyond what Ensoniq originally intended which led to several alternative operating systems. One of them is Triton Soundprocess, it uses its own filesystem which is not supported (if someone has any knowledge about it, please get in touch).

This disk format is proprietary with a complex layout. Each disk contains 3 sounds. Each sound consists of a lower and upper layer. Each layer can have up to 8 samples. Each layer has 4 programs with different parameter settings. The programs of the lower and upper layer can be selected differently which gives 4x4=16 different configurations! To make things confusing these sounds are interleaved with OS and sequence data on the disk. ConvertWithMoss can read such disk files (*.hfe, *.img or *.edm).

### Issues and Workarounds

1. Since the format does not provide any naming, the name of the files are used. If a file contains exactly 2 dashes the name is split into 3 parts and they are used for the 3 sounds. E.g. label a file like 'Name1-Name2-Name3.img' to get a proper names for the multi-samples.
2. To keep things manageable only the matching programs are exported (e.g. Program 1 from the lower layer with Program 1 from the upper layer). This means each disk will result to 3x4=12 multi-samples.
3. Another issue is that the format does not store the root note of the samples. The pitch is only determined by the sample-rate and the tuning. The current sample-rate is extracted from the disk as well but in theory it could be totally wrong.
4. The filter cutoff value is not fully understood. Therefore, settings which produce no sound are ignored and noi filter is set in such a case.
5. There can be some very short loop lengths (like 256 samples) which might cause a playback issue with some multi-sample players.
6. It uses quite uncommon sample rate which might cause a playback issue with some multi-sample players.

## Expert Sleepers disting EX

The disting EX is a multi-function Eurorack module which provides many different algorithms. On of them is the SD Multisample algorithm which is an eight voice polyphonic, three part multi-timbral, sample playback instrument, playing WAV files from the MicroSD card. It can have up to 3 input CV/gate pairs, or can be played via MIDI or I2C. It supports both velocity switches and round robins per sample.
The basic multi-sample setup is encoded in the file-names of the samples. Further information like the amplitude envelope are stored in a preset (*.dexpreset). The preset references only the name of the folder which contains the related samples. All samples in the folder considered to be belonging to the multi-sample.

### Destination Options

* Re-sample to 16bit/44.1kHz: If enabled, samples will be resampled to 16bit and 44.1kHz. While the device can play higher resolutions as well it decrease the number of voices it can play.
* Trim sample to range of zone start to end: Since the format does not support a sample start attribute, this fixes the issue.

## Fairlight CMI Voice

The Fairlight CMI (**C**omputer **M**usical **I**nstrument) was an advanced digital synthesizer, sampler, and music workstation, often described as an "orchestra in a box." Series III, introduced in 1985, featured 16-bit sampling with rates up to 100 kHz (mono) / 50 kHz (stereo), for the time extensive memory (14-64MB), and sophisticated sequencing systems like CAPS (**C**omposer, **A**rranger, **P**erformer **S**equencer). This model improved upon its predecessors with better sound quality, MIDI compatibility, and user-friendly editing tools.

Voice Files (*.VC) store individual instrument subvoices (samples) and synthesis data. The file is split into headers/control parameters followed by raw linear 8-bit audio samples (or 16-bit for Series III). Fairlight CMI IIx used variable rates from 2.1 kHz to 32 kHz (default 14.08 kHz). Series III expanded up to 100 kHz at 16 bits. Early CMI memory was limited (e.g., 16KB per channel).

ConvertWithMoss can read/write 3 versions of the format: 

* the 16-bit Series III files with all of their sub-voices (key ranges, loops, tuning, gain and the amplitude envelope) and 
* the fixed-size 8-bit files of the CMI I/II/IIx (16384 samples with their loop segments), as well as 
* the QasarBeach recreation of the IIx.
 
When the control (CO) file referenced by an 8-bit voice is present next to it, its parameters win (as on the CMI itself): the loop, the attack and the damping, which becomes the release of the amplitude envelope. Voices saved by QasarBeach itself (its own 16-bit format marked with a 'QBV2' tag) are read as well, with their name and loop. The 8-bit dialect stores no sample rate: the CMI II reads one 128-sample segment per waveform period, so a voice plays at its original pitch on the key with the frequency of its sampling rate divided by 128. Such a voice is therefore read with the documented default rate of the IIx (14080 Hz) and its root on the matching 110 Hz A below the middle C.

Additionally, IMD, IMG and HFE files which contain several VC files can be read.

### Destination Options

* Target Format:
  * Series III: One voice file per multi-sample. Each sample zone becomes a sub-voice with its key range in the 128-key mapping table, with 16-bit mono or stereo audio, loop, tuning, gain and amplitude envelope. Since the format has no velocity dimension, the loudest velocity layer wins where zones overlap. Up to 127 sub-voices fit into a file.
  * IIx with CO control file: One fixed-size 8-bit voice file per sample zone, as read by the CMI itself and by the QasarBeach recreation. Note that the Arturia CMI V cannot load these files: it imports presets and banks only in its own *.cmix* format and its sample slots only take ordinary audio files. The audio is mixed to mono, re-sampled to the root frequency of the zone times 128 - which makes the voice play at its original pitch on its root key (verified against QasarBeach) - and cut to the 16384 samples of a voice. The loop is stored in segments of 128 samples. Each voice comes with the control (CO) file it references, which carries the loop, the attack and damping (release) of the amplitude envelope and the level - the CMI takes the control parameters from this file, therefore both files have to stay together. QasarBeach does not: two voices which differ only in the attack, damping and level of their control file play identically there, so for QasarBeach the native format below is the better target. Note that the fixed voice length limits a voice to 16384 samples, e.g. half a second at the rate of a middle C root.

  * QasarBeach (QBV2): One voice file per sample zone in the native 16-bit format of the QasarBeach recreation, which carries the loop, the release (damping) and the level inside the file - a voice loads into QasarBeach ready to play. The unknown parts of the format are filled from a template captured from a QasarBeach save; the time law of the damping is measured only roughly yet.

Written files have not been tested on real Fairlight hardware yet.

## FL Studio DirectWave

DirectWave is the software sampler of Image-Line's FL Studio; FL Studio Mobile plays its programs as well. A program is stored in a DWP file, a bank of programs in a DWB file. When a program is saved with the *Monolithic file* option disabled, the samples are stored as WAV files in a folder named like the program.

As a source, DWP programs are read from their binary structure (see DIRECTWAVE_DWP_FORMAT.md in the design documentation): name, key/velocity ranges, root, tuning (semitones and cents), gain, panning, loop (all five loop modes including one-shot and loop-until-release), amplitude envelope, filter, pitch LFO (vibrato) and volume LFO (tremolo) of each zone (the sample chunks of the WAV files are used as the loop fall-back). The cutoff law of the filter was measured by listening (45 Hz to 20 kHz, exponential); the time law of the envelope knobs was measured the same way. The samples are searched next to the DWP file and in the sub-folder named like the program. Monolithic programs, which carry their samples inside the DWP file (FLAC compressed or as uncompressed PCM), are read as well. A DWB bank contains up to 128 programs with the same structure: each program of the bank which contains samples becomes one multi-sample (if several programs have the same name, the number of their slot is appended, e.g. *Piano 003*). If 'Performance' is selected as the destination type, only DWB files are used as sources and each bank becomes one performance: every MIDI channel which plays a program with samples becomes one instrument with the MIDI channel, volume (multiplied by the expression), panning, mute and solo of the channel; the pitch-bend range of the channel is applied to all zones of its program. For files without the known binary structure the mapping is reconstructed from the names of the sample files, which supports both the names written when sampling a plugin (e.g. *Piano 4xCycles_C5_100_2.wav*, round-robin cycles become groups) and the Automap tokens documented in the DirectWave manual (e.g. *sample_C4+KA3-F#4+V64-95.wav*). Note that DirectWave note names follow the FL Studio convention where the middle C (MIDI note 60) is called C5.

As a destination, one DWP file is written per instrument. By default it is monolithic, i.e. a single self-contained file which carries all its samples as FLAC compressed audio. FL Studio Desktop loads it directly and for FL Studio Mobile it only needs to be copied into its user files. If the *Monolithic file* option is disabled, the samples are written as WAV files with the resolution of the source (e.g. 16 or 24 bit) into a folder named like the program next to the DWP file, which is the layout of FL Studio Desktop. Keep the DWP file and the folder together; they can be moved to any other location as long as the folder keeps its name.

If 'Performance' is selected as the destination type, a DWB bank is written. Each instrument becomes the program in the slot of its MIDI channel and the channel plays it with the volume, panning, mute and solo of the instrument; the pitch-bend range of the channel is taken from the first zone of the instrument (limited to ±999 cents). Since a channel of a bank plays only one program, an instrument without a MIDI channel (Omni) or on a channel which is already used is moved to the next free channel; if all 16 channels are used, the remaining instruments are dropped. The transposition and the key range of an instrument are not written. The samples of a bank are always embedded. The DWP structure carries name, key/velocity ranges, root, tuning (the semitones are applied to the root key, the cents are written as the fine tuning), gain, panning, loop, amplitude envelope, a low-pass/high-pass/band-pass/notch filter and the two zone LFOs (LFO 1 modulates the pitch, LFO 2 the volume) per zone. Only the first round-robin cycle is kept since trigger groups cannot be written.

To import a DWP file into FL Studio Mobile, copy it to the iOS device and open it with FL Studio Mobile. This will copy the file to the user instrument folder.

### Destination Options

* Monolithic file (store the samples inside of the DWP file): Enabled by default; not used for banks (Performance), which always embed their samples. If disabled, the samples are written as WAV files into a folder named like the program next to the DWP file. On the command line: `-p DirectWaveMonolithic=0`.

## GigaStudio/GigaSampler

GigaSampler and its successor GigaStudio (by Nemesys, later Tascam) were software samplers for Windows which streamed their samples directly from disk. The GIG format (*.gig) is an extension of the DLS format. A GIG file can contain several instruments, each of them is converted into a separate multi-sample. Larger libraries store their samples in additional extension files (*.gx01, *.gx02, ...) which must be located next to the GIG file. GigaPulse convolution files (*.gx99) are ignored. Compressed samples (lossless, used by some commercial libraries) are decompressed.

A region of an instrument can be split into up to 8 dimensions (e.g. velocity, layers, round robin or release trigger), each combination of the zones of all dimensions plays one sample. The dimensions are converted as follows:

* Velocity: The velocity range of the zone.
* Sample channel: Stereo samples are stored in one sample, therefore only the first channel is used.
* Layer: Each layer is stored in a separate group ('Layer 1', 'Layer 2', ...).
* Release trigger: The zones are triggered on note release and are stored in a separate group ('Layer 1 - Release').
* Round robin, random: The zones are played round robin (there is no random play mode).
* Keyswitch: The zones of each key-switch are stored in separate groups ('Layer 1 - Keyswitch 2') which are selected by the key-switch. The key-switch range of the instrument is divided equally into the zones of the dimension, the lowest key of each zone becomes the key-switch. The first key-switch is active by default. If the instrument has no valid key-switch range, the zones are stored in separate groups which play at the same time.
* All other dimensions (controllers like the sustain pedal or the modulation wheel, smart MIDI) cannot be switched in the destination formats. Their zones are stored in separate groups (e.g. 'Layer 1 - Sustain Pedal 2'), which are played at the same time. Remove the groups which are not needed in the destination.

The key and velocity ranges, root key, tuning, gain, panning, pitch tracking, sample start offset, loops, the pitch-bend range, the velocity sensitivity, the amplitude envelope, the pitch envelope, the pitch LFO (vibrato, also when controlled by the modulation wheel) and the filter (type, cutoff, resonance and key tracking) are read. Since the cutoff value (0-127) is not documented, it is mapped exponentially to the range of 20Hz to 20kHz.

When writing, one GIG file is created for each multi-sample or one file with all multi-samples as instruments for a library. The zones are distributed to regions which do not overlap on the keyboard. Zones which share keys are distributed to the dimensions of a region: stereo samples use the sample channel dimension, zones which play at the same time become layers, zones with different velocity ranges are split by the velocity dimension, release trigger, round robin and key-switch zones use the respective dimensions. Zones without a key-switch play with all key-switches. The same parameters are written which are read (see above). GigaStudio does not support mono and stereo samples on the same keys, in this case the mono samples are written as stereo samples with 2 identical channels. The samples are written uncompressed. Written files are tested with libgig but not yet with GigaStudio itself.

### Destination Options

* Format version: The version of the format to write. The versions differ in the supported features:
  * GigaSampler: 16-bit samples, up to 32 dimension regions per key range, no release trigger and no round robin.
  * GigaStudio 2: Like GigaSampler but with release triggers.
  * GigaStudio 3: 16 or 24-bit samples, up to 256 dimension regions per key range, release trigger and round robin.

  If the zones on the same keys need more dimension regions than available, round robin zones are reduced first, then layers and finally the velocity zones are merged. Key-switches are never reduced, but at most 16 (GigaSampler), 8 (GigaStudio 2) or 64 (GigaStudio 3) key-switch zones are possible. Not written zones are reported. A GIG file can be up to 2GB (GigaSampler, GigaStudio 2) or 4GB (GigaStudio 3) large.

## Groove Synthesis 3rd Wave

The 3rd Wave is a wavetable synthesizer from Groove Synthesis whose oscillators can play samples as well. The samples are kept in *sample slots* (S00, S01, ...): a slot holds up to 8 mono samples, each with its key range around its assigned note, fine tuning, volume, play range and loop. On its USB drive the device stores a slot as a multi-sample file (ending *.bin*, in the *Audio* folder) and a program together with the slots and wavetables it uses as a unified program file (ending *.pgdata*, in the *Programs* folder).

As a source, both file types are read. A multi-sample file becomes a multi-sample with the samples of its slot. A unified program file becomes one multi-sample which plays like the program: each oscillator of a part which plays a sample slot becomes a group with the level, tuning and panning of the oscillator and its part, on the keys of the keyboard sections which the part plays and shifted by the transposition of its keyboard. A program which plays a stereo sample with two parts panned to both sides, a program whose parts split the keyboard and a program which layers several sounds therefore each arrive as one instrument. An oscillator which does not follow the keyboard plays its samples with the same pitch on all keys. A slot of which the program does not play all samples is read as a multi-sample of its own as well, named after the program and the slot. Each sample becomes a zone with its key range, assigned note (root), fine tuning, volume, play range and loop including its cross-fade: *looping on when note on* becomes a loop which ends at the release of the note, *looping always on* a loop which continues. The wavetable and analog oscillators, envelopes, filters, modulation, effects, arpeggiator and sequencer of a program are not converted; a program whose parameters have an unknown layout is read as its sample slots. A sample which the device plays with 8 or 12 bit keeps the 16 bit of its recording, which is reported.

As a destination, a unified program file with its samples is written by default. Copy it into the *Programs* folder of the device, select the program location it shall replace and load it with *Import unified program data file* in the Global menu (*Bulk unified program data import* loads all files of the folder into consecutive locations); the device loads the samples into free sample slots. The program is the init program of the device ('init prog'), in which each part plays one sample slot with its first oscillator; the other oscillators are silent. A sample slot holds at most 8 samples: a multi-sample with more samples is split into several slots in the order of the keys, each played by a part of its own, and the parts split the keyboard between them. Samples which play at the same time - samples with the same assigned note or whose assigned note lies in the key range of another, e.g. the two channels of a stereo sample, which are panned to both sides, or a second sound which is tuned an octave down - are played by further parts, which get the panning of their samples. The tuning which the samples of a part share is set on its oscillator and their level on the oscillator and the part. Samples which a source doubles are played once with the sum of their volumes. A program has 4 parts: if its samples need more, the panned samples are played by parts in the center, and if that is still not enough, the layers which come last are not written; the two sides of a stereo sample keep the same keys. Velocity layers and round robins cannot be played by a program, only the loudest velocity layer and the first round are written; the multi-sample output writes them all. All samples of a program need to fit into the sample memory of the device, 35 seconds at 48 kHz; if they do not, the program is not written and the processing options can reduce the number of samples and their sample rate. The envelopes, the filter and the other settings of the source are not converted, the program keeps the ones of the init program.

Alternatively, multi-sample files are written, one for each sample slot. Copy them into the *Audio* folder of the device and load them with *Import multisample* or *Bulk multisample import* in the Global menu; the latter imports all files of the folder in alphabetical order into consecutive slots. Then select a slot with the wavetable control of an oscillator. Multi-samples with more than 8 samples, with layered samples or with more samples than fit into the memory are written as further slots, numbered after the name of the multi-sample.

For both, the samples are written as 16 bit mono (stereo samples are mixed down) with a sample rate between 10 and 48 kHz; other sample rates are converted. Coarse tuning moves the assigned note and the key range of a sample is limited to two octaves around it. A sample which plays the same pitch on all keys plays in tune on the key in the middle of its key range. In a program file the gain of a sample is stored as its volume, up to +6 dB, together with the volume of its part up to +10.6 dB; the multi-sample files have no volume, there the gain is applied to the audio. A gain which cannot be stored is applied to the audio only up to the peak level of the sample. Only the first loop is written, forwards and within the play range, and reversed samples are written reversed. Samples which play on the release of a note are not written. The written files are not yet verified on hardware.

### Destination Options

* Output: *Program with samples (.pgdata)* writes a unified program file, *Multi-sample slots (.bin)* one multi-sample file for each sample slot. On the command line: `-p ThirdWaveOutputFormat=pgdata` or `bin`.

## ISLA S2400

The ISLA Instruments S2400 is a sampling drum machine. It stores a set of pads as a *kit*: a folder which contains a kit file (ending *.kit*) named after the folder plus one WAV file per pad. A project (an *.S24 file with its kit) uses the same kit file for its sounds. This converter handles the kit, which is where the samples and their settings live; the sequencer data of a project is not read or written.

As a source, each pad (track) of the kit becomes one zone. The pads are mapped to consecutive MIDI notes starting at note 36 for pad A1, which matches the default sample track MIDI map of the device. Each zone carries the name of its WAV file, the base gain in dB, the fine tuning in cents, the choke group, the filter (low-pass, band-pass or high-pass with its cutoff in Hertz and its resonance) and the volume envelope. A HiFi envelope stores its attack, hold, decay, sustain and release; since the device expresses the envelope times as a percentage of the sample length they are converted back to seconds using the length of the sample. A classic envelope is approximated by its release stage. The loop points are read from the *smpl* chunk of the WAV file, which is where the device stores them.

As a destination, one kit folder is written per multi-sample: the kit file named after the folder and one WAV file per zone (up to the 32 pads of the device, additional zones are ignored). The samples are written in the device native 48 kHz / 16-bit format - a sample above 48 kHz is down-sampled, a sample at 44.1 kHz is kept since the device supports it - and their loop is stored in the *smpl* chunk so that the device picks it up.

## Korg DSS-1/DSM-1

The DSS-1 is a 12-bit sampling synthesizer from 1986 with a built-in 3.5" floppy drive, the DSM-1 is its rack version with more memory. The following files are supported:

* Images of the floppy disks: raw images (*.img, *.dsk, *.dss), CopyQM images (*.dsk, *.dss) and HxC floppy emulator files (*.hfe).
* The files of a DSS-1 with the memory and USB upgrade: programs (*.DS1) and multi-sounds (*.DMS). Both need to be in the same folder. A DMS file which is used by a DS1 file is only read together with it.

A DSS-1 disk contains up to 4 systems (A-D) with 32 programs each. Every program becomes one multi-sample with a group for each of the 2 oscillators. Programs which are stored identically in several systems are only converted once, unused programs are ignored. Multi-sounds which are not used by any program and single sounds are converted as well.

A DSM-1 disk contains 32 programs, which play one multi-sound each. The combinations, which layer or split up to 4 programs, are converted to additional multi-samples with a group for each program. Combinations which only play an unchanged program are ignored. The ones of the type Multi are not converted since their programs are played on different MIDI channels.

The key ranges, loops, tuning, octave, interval, levels, velocity switch, pitch bend range, filter, both envelopes, the vibrato, the filter LFO and the auto bend are converted. The modulation wheel adds vibrato like the joystick of the DSS-1. The times, rates and depths are taken from the firmware of the devices. Only the cutoff frequencies as well as the speed of the auto bend and the vibrato of the DSM-1 are an approximation. The influence of the velocity on the auto bend of the DSM-1 is converted for a velocity of 100.

The waves of the DSS-1 have audible steps if they are played much lower than their original pitch. Such waves are converted to several samples, which contain the steps. This is also done for an oscillator which is synchronized to the first one. Since these are static waves, a change of the sound by bending only the synchronized oscillator gets lost. Oscillator sync is ignored if the first oscillator does not play a short looped wave.

Noise, equalizer, delays, unison and the aftertouch are not converted.

## Korg KSC/KMP/KSF

The KSC/KMP/KSF format (*.KSC, *.KMP, *.KSF) was first introduced in the Korg Trinity workstation (1995) and since then supported in many Korg workstations and entertainment keyboards up to the latest Korg Nautilus (2020). The following devices are known to support the format:

* Trinity
* Triton
* OASYS
* M3
* Kronos
* KROSS (only for pads)
* PA1X/PA800/PA2X/PA3X/PA4X
* Nautilus

The format is documented in detail (more or less) in the appendix of the respective parameter guides. A multi-sample is distributed across 4 types of files which makes the handling a bit tricky:

* KSF: One KSF file contains one single mono sample. Even if the KSF files can store stereo files, they do not work. Therefore, they need to be split into 2 KSF files. The format only supports uncompressed 8 or 16 bit samples up to 48kHz. Files in other formats are automatically converted.
* KMP: The KMP format contains 1 layer of a multi-sample, which means there are only key splits but no groups and no velocity settings. The file references several KSF files which contain the sample data for each key region.
* KSC: A KSC contains a list of KMP files (and sometimes other files) which allows to load them in one go. It contains no other additional information.
* PCG: This contains a full program which combines several KMPs into a complete multi-sample (stereo positioning and velocity layers). Since these are different for each workstation and not publicly documented, they are currently not supported.

### PA series

The .PCM format belongs to the KORG Family of PA Models. It is used in combination with a KMP file which has a different format as the KMP/KSF combination. **These formats are not supported.** 

### Source Options

* Use KSC files as the input: By default ConvertWithMoss searches for KPM files. If enabled, KSC files are searched and the KMP files referenced in a KSC file are loaded (if found). Furthermore, it tries to combine stereo-split files into stereo files by the prefixes of the KMP names and the long names stored in the KSF files (they normally end with -L for the left and -R for the right channel).

### Destination Options

* Enable the +12dB option: Increases the volume of each sample by +12dB. Use for low volume samples.
* Set sample volume to +99: If enabled, sets all sample volumes to +99. Use for very low volume samples.
* Shorten the name for the device display: Keeps only the last separated part of the name (after " - ", " / ", " : " or " | "), e.g. *Greek Bazouki - Dark Tremolo* becomes *Dark Tremolo*. The multi-sample name of this format holds only 24 characters, so a source whose name is qualified with the bank it comes from otherwise loses exactly the part which tells its presets apart. The file and folder names are not affected. The dropped part is not written anywhere else, therefore this is disabled by default. CLI: `KMPShortenName=1`.

## Korg wavestate/modwave

The korgmultisample format is currently used by the Korg wavestate and modwave keyboards as well as their VST plugin siblings. Files in that format (*.korgmultisample) can be opened with the Korg Sample Builder software and transferred to the keyboard.

Since the format is pretty simple all data stored in the file is available for the conversion.

Since the format supports only one group of a multi-sample, multiple destination files are created for each group available in the source. If there is more than one group in the source the name of the created file has the velocity range of the group added. Using that information a multi-sample with up to 4 groups can be created as a Performance in the device.

## Kurzweil K2000/K2500/K2600

The Kurzweil K2000 (1991), K2500 and K2600 samplers/synthesizers share one object file format with the extensions *.krz*, *.k25* and *.k26*. A file is a bank of numbered objects: programs (presets), keymaps (the mapping of sample recordings across the keys and the 8 dynamic velocity levels) and samples, which may contain several recordings (multiple root keys, stereo pairs). The layout was derived from the source code of the GPL tool KurzFiler by Marc Halbruegge (see *documentation/design/KURZWEIL_FORMAT.md*).

When reading, each program becomes one multi-sample: its layers reference keymaps from which the key ranges, velocity levels, root keys, tunings, volume adjusts, loops and the 16-bit sample data are read. From the program layers the key and velocity windows, the amplitude envelope (unless the layer plays the 'natural' envelope of its samples), the filter (type, number of poles, cutoff, resonance) and the filter envelope or velocity modulation of the cutoff with its depth are read as well. The local LFOs (LFO1, LFO2) are read with their shape, rate and phase when they modulate the pitch (vibrato), the filter cutoff or the volume (tremolo), including the depth which the modulation wheel adds as the depth control of the second source. Keymaps and samples which are not referenced by any program are converted as multi-samples of their own. Many factory and commercial K-series files map samples from the device ROM which is not present in the file; such zones cannot be converted and are skipped with a note.

When writing, a file is created which uses only K2000 features and therefore loads on all three device families (the current Kurzweil range - K2700, PC4, Forte - imports these files as well). Each multi-sample becomes a program with one layer and a keymap; the velocity layers of the source are quantized onto the 8 dynamic levels of the keymap. The layer carries the global amplitude envelope of the multi-sample as well as the global filter, which is mapped onto the nearest filter of the device (1/2/4-pole low-pass, 2/4-pole bandpass, high-pass, notch) together with its cutoff, resonance and filter envelope or cutoff velocity modulation (the device has one modulation slot on the filter page; the envelope has priority). The LFO modulations of the pitch, the filter cutoff and the volume are written as the second source of the pitch, filter and amplifier page with the modulation wheel as its depth control; the layer has 2 LFOs, which are shared when the modulations use the same LFO settings (a third different LFO uses the second one). One sample object is written per zone (16-bit; the sample rate is kept up to 96kHz, the maximum sample playback rate of the devices) with the zone gain in its volume adjust. Since the device plays a loop until the end of the sample, the data after the loop end is cut off. If any zone is stereo, all samples of the program are written as stereo pairs. The keymap covers MIDI notes 12-127 (C0-G9 in Kurzweil terms), keys below are dropped. Several multi-samples can be written into one file as a library; if the object IDs (200-999 per type) do not suffice, multiple files are created.

#### Destination Options

* Target Device: Selects the device family for which the file is named: *K2000 (krz)*, *K2500 (k25)* or *K2600 (k26)*. Since the written objects use only K2000 features, the selection only sets the file extension.
* Shorten the name for the device display: Keeps only the last separated part of the name (after " - ", " / ", " : " or " | "), e.g. *Greek Bazouki - Dark Tremolo* becomes *Dark Tremolo*. The name field of this format holds only 16 characters, so a source whose name is qualified with the bank it comes from otherwise loses exactly the part which tells its presets apart. The dropped part is not written anywhere else, therefore this is disabled by default. CLI: `KurzweilShortenName=1`.

## Kurzweil PC3/Forte

The Kurzweil PC3 series (PC3, PC3K, PC3A, PC3LE, from 2007), the Forte and Forte SE, the PC4 and the K2700 share one object file format, the successor of the K2000/K2500/K2600 format. A file is a bank of numbered objects - programs, keymaps, samples, setups or multis, effect chains and more - with the extensions *.pc3*, *.p3k*, *.p3a*, *.ple*, *.for*, *.fse*, *.pc4*, *.p4s* and *.k27* by the device which wrote it (*.k2p* for the K2661 ROM compatibility samples of the PC3K); every device of the family loads the files of the others. Only the PC3K, the Forte family, the PC4 and the K2700 hold user samples, which a file stores as 16-bit sample objects (the Forte generation in a sample object of its own with 64-bit positions); the other devices play the ROM samples of the device, which are not present in their files. The layout follows the object viewer *Kurzweil Object View* by Brian Cowell (see *documentation/design/KURZWEIL_PC3_FORMAT.md*).

When reading, each program becomes one multi-sample: its layers reference the keymaps (one keymap or, for a stereo layer, two, which then play on the left and on the right side) from which the key ranges, velocity levels, root keys, tunings, volume adjusts, loops and the sample data are read. From the layers the key and velocity windows, the transposition, the amplitude envelope (unless the layer plays the 'natural' envelope of its samples), the velocity tracking of the amplifier and - if a layer uses one of the filter functions of the K2000/K2500/K2600 (the 1- and 2-pole low-pass, the 1-pole high-pass, the 2-pole bandpass and notch filters and the 4-pole filters) - the filter with its cutoff, resonance and filter envelope or cutoff velocity modulation are read. The local LFOs (LFO1, LFO2) are read with their rate and phase when they modulate the pitch (vibrato), the filter cutoff or the volume (tremolo), including the depth which the modulation wheel adds as the depth control of the second source; since the shape numbering of these devices is not known, all LFO shapes are read as a sine. Layers which are switched off never play and are skipped. Keymaps and samples which are not referenced by a program are converted as multi-samples of their own. Programs and keymaps which map the ROM samples of the device - all programs of the PC3, PC3A and PC3LE and most factory sound packs - cannot be converted and are skipped with a note.

When writing, a file of the selected target device is created: a PC3K file (*.p3k*) with the sample objects of the PC3K, or a Forte, Forte SE, PC4, PC4 SE or K2700 file (*.for*, *.fse*, *.pc4*, *.p4s*, *.k27*) with the program layout and the sample objects of the Forte generation; every device of the family loads the files of the others. The PC3, PC3A and PC3LE have no user sample memory and are therefore no destinations. Each multi-sample becomes a program with one layer per group (up to the 32 layers of a program; further groups share the last layer). A layer plays a keymap with one sample object per zone and carries the amplitude envelope of its group; the velocity ranges of the zones are quantized onto the 8 dynamic levels of the keymap. The velocity sensitivity of the amplitude becomes the velocity tracking of the amplifier of the layer. A low-pass filter is written as the 1-pole low-pass (one pole) or the 2-pole low-pass with its resonance (two or more poles) of the devices, a high-pass filter as their 1-pole high-pass, a bandpass filter as their 2-pole bandpass and a notch filter as their 2-pole notch filter, each with the filter envelope or, if there is none, the cutoff velocity modulation. The LFO modulations of the pitch, the filter cutoff and the volume are written as the second source of the pitch, filter and amplifier record with the modulation wheel as its depth control; the layer has 2 LFOs, which are written with their rate and phase but always as a sine. The samples are written in 16-bit with the zone gain in their volume adjust; the sample rate is kept up to 96kHz, the maximum sample playback rate of the devices. Since the device plays a loop until the end of the sample, the data after the loop end is cut off. If any zone of a layer is stereo, all samples of the layer are written as stereo pairs. The keymap covers MIDI notes 12-127 (C0-G9 in Kurzweil terms), keys below are dropped. Several multi-samples can be written into one file as a library; if the object IDs (1024-4095 per type) do not suffice, multiple files are created. Written files are not yet verified on hardware.

#### Destination Options

* Target Device: The device whose file is written - PC3K (*p3k*), Forte / Forte 7 (*for*), Forte SE (*fse*), PC4 (*pc4*), PC4 SE (*p4s*) or K2700 (*k27*). The selection sets the file extension, the program layout of the device generation and the type of the sample objects (the PC3K layout with 32-bit positions or the Forte generation layout with 64-bit positions). All devices of the family load the files of the others. CLI: `PC3TargetDevice=pc3k|forte|fortese|pc4|pc4se|k2700` (the extensions are accepted as well).
* Shorten the name for the device display: Keeps only the last separated part of the name (after " - ", " / ", " : " or " | "), e.g. *Greek Bazouki - Dark Tremolo* becomes *Dark Tremolo*. The name field of this format holds only 16 characters, so a source whose name is qualified with the bank it comes from otherwise loses exactly the part which tells its presets apart. The dropped part is not written anywhere else, therefore this is disabled by default. CLI: `PC3ShortenName=1`.

## Logic EXS24

The Logic EXS24 format is a proprietary sample format used by Logic Pro, a digital audio workstation. It is primarily used for storing and playback of sampled instruments and sounds within Logic Pro. The format allows for comprehensive mapping and editing of samples, as well as providing various modulation and performance options.

The format only stores absolute paths to the sample files. Therefore, the easiest way to make the converter find the sample files is to place them in the same folder as the EXS file. If it cannot be found in this folder the sample file is searched recursively starting from a number of levels up from the source folder of the EXS. *The number of folders can be configured*.

Logic can store all samples of an instrument in one consolidated audio file in which every zone plays its own section of the recording. Such an instrument is converted the way it is authored - the one sample file with the play range of each zone - so the result contains that single large sample and not one file per zone.

Key-switches are read and written with the group setting 'Select Group by: Note'. A group can only be selected by one condition, therefore a group with a key-switch cannot be part of a round robin cycle as well: only the first group of each such cycle is written and a warning is logged.

## Native Instruments Battery

Battery is a drum sampler from Native Instruments. A Battery kit consists of cells, each cell plays its velocity layers on one key or a key range. The file format changed with every version of Battery, the following kit formats are supported as a source:

| Battery Version | File Ending | Format |
| :-------------- | :---------- | :----- |
| 1               | kit         | XML document |
| 2               | kt2         | Kontakt 2 instrument format (not tested, no example files available) |
| 3               | kt3         | Kontakt 2 instrument format (Battery 3.0) or Kontakt 4.2 instrument format (later versions) |
| 4               | nbkt        | NI container format of Kontakt 5+ incl. monoliths |

Since Battery 2 to 4 are based on the Kontakt engine, these kits are read like the [Kontakt](#native-instruments-kontakt) instruments of the same format: each cell is a group of the instrument. Battery stores the settings of a cell as Kontakt modulators and insert effects, therefore the active volume and pitch envelopes, LFOs, the velocity to volume modulation and filters are read as well. The settings which Battery stores in its scripts (e.g. the velocity curve, articulations and humanize) are not read.

Battery 1 kits are read with the key range, root key and key tracking, the volume and panning of the cells, the velocity layers with their volume, the tuning, sample start, loop, mute group (as the exclusive group) and the velocity to volume modulation. The samples are expected in the folder next to the kit which is named after it followed by ' samples' (e.g. 'Argon samples'), otherwise they are searched next to the kit and in the folders below. The envelopes, the pitch envelope, the wave shaper, the bit reduction and the other entries of the modulation matrix are not read. Since Battery plays all samples on a single key at their original pitch, the root key is only used if key tracking is enabled for a key range.

Since Battery kits are drum kits, the category is set to 'Drum' unless a drum or percussion category is detected.

If selected as a destination, a Battery 4 kit (*.nbkt) or a Battery 1 kit (*.kit) is written and the samples are placed in a sub-folder with the name of the kit followed by ' samples'. Battery 2 and 3 can open Battery 1 kits, Battery 4 cannot. All zones of a group which play the same key range are combined into one cell as its velocity layers, therefore a group of a drum kit becomes one cell while a group which spreads its zones across the keyboard is split into several cells. A cell is labelled with the name of its group, the cells of a split group with the name of their first zone without the part which the names of all of these cells have in common (e.g. '01W FreezeDrum_ms0_036_c1' becomes '036_c1'), since Battery displays only the beginning of a label. A Battery 4 kit has 128 cells, a Battery 1 kit 54, additional cells are dropped.

A Battery 4 kit contains a Kontakt program in which each cell is a group, it is written like a [Kontakt](#native-instruments-kontakt) 6.8 instrument with the same parameters.

In a Battery 1 kit, the tuning, panning, loop, sample start, mute group and velocity to volume modulation of a cell are taken from its first zone. A cell on a single key plays its samples without key tracking, a root key which differs from the key is added to the tuning.

### Destination Options

* Output Format: Choose between Battery 1 (*.kit, can also be opened by Battery 2 and 3) and Battery 4 (*.nbkt).

## Native Instruments Kontakt

Kontakt is a sampler from Native Instruments which uses a plethora of file formats which all are sadly proprietary and therefore no documentation is publicly available. Nevertheless, several people analyzed the format and by now sufficient information is available to provide the support as the source.

However, the format changed many times across the different Kontakt versions. So far, the following formats (NKI/NKM) are known and supported as a source:

| Kontakt Version |
| :-------------- |
| 1               |
| 1.5             |
| 2 - 4.1.x       |
| 4.2.2+          |
| 5 - 8           |

A NKI file contains one instrument which is a multi-sample with many parameters. Currently, the usual multi-sample parameters are supported incl. loops. Furthermore, metadata information, the amplitude, pitch and filter cutoff envelope, filter parameters as well as pitchbend.
(Most) NCW encoded sample files can be read as well.
A NKM file contains up to 64 instruments and is supported as well as a source.

The velocity to volume modulator is read with its intensity and its response curve: Kontakt maps its normalized volume value to decibels with *60 · log10(x)*, so the amplitude follows the cube of the velocity. Destination formats which can express the curve reproduce this response, e.g. SFZ writes *amp_velcurve_N* points (see the SFZ section).

The change of the attack time of the volume envelope by the velocity is read and written as a modulation of the attack, which is not available in Kontakt 1. Since such a modulation can only shorten the attack, the attack of the envelope is set to the longest one (up to 15 seconds). The attack is exact for a velocity of 64 and for the velocity with the shortest attack, as long as the longest attack does not exceed this limit.

The portamento is read and written as a Glide modulator of the pitch, which is not available in Kontakt 1. It is written with the constant time mode ('Time'). When reading, a glide with a constant speed ('Speed') is converted to the time for one octave, a time which is synchronized to the tempo is ignored. Kontakt glides by up to 1 octave and also if the previous key was already released.

Encrypted files are not supported. If a multi contains at least one instrument of a protected library, Kontakt encrypts the whole multi - all of its instruments - when it is saved, therefore none of them can be read from the NKM file. Remove the instruments of protected libraries in Kontakt and save the multi again, or save the other instruments individually as NKI files, to convert them.

If selected as a destination, a NKI file is written and all samples are placed in a sub-folder with the same name.

If selected as a source and 'Performance' is selected as the destination type, only NKM files are used as sources.

Key-switches are read and written in all formats: a group with the start option 'Start on Key' plays after one of the keys of its range was played until another key-switch is played. When reading, the lowest key of the range becomes the key-switch. The instrument option 'Key Switch Default Key' (not available in Kontakt 1) sets the key-switch which is active when the instrument is loaded. When writing, round-robin groups get the 'Start on Key' and the cycle start options combined with 'and'. In the Kontakt 2 and 5+ formats, a script is added to the first script slot which colors the keys of the key-switches on the keyboard, each one with a different color (the script command requires a Kontakt version which supports `set_key_color`). Kontakt 1 does not support scripts.

### Destination Options

* Output Format: Choose between Kontakt 1 (does not contain any metadata information), 2 or 6.8.

## Native Instruments Maschine

### MSND

MSND is a binary format for Maschine 1. It got dropped completely in later versions and it cannot even be opened in Maschine 2/3. You can use ConvertWithMoss to convert it e.g. into Maschine 2 or 3 format (MXSND).

The LFO of the Maschine 1 Sampler is converted with its modulation of the pitch and the filter cutoff. The rate in Hertz is approximated from the Speed parameter, a tempo synchronized speed is read like an unsynchronized one. The 'MW > LFO Depth' parameter (Maschine 1.5 and later) is converted as the modulation wheel depth of the LFO. An LFO amount of 100% moves the pitch 1 octave up and down.

### MXSND

The MXSND format is a proprietary binary format used by Maschine 2 and 3. MXSND uses the same container wrapper format as Kontakt 5+. Maschine 1 used a different format with the ending MSND (see above).

Only MXSND files which contain an instance of a Maschine Sampler can be read. The Maschine Sampler supports basic features but has e.g. no groups or release layers (see the detailed parameter documentation).

The LFO of the Maschine Sampler is converted with its modulation of the pitch and the filter cutoff as well as the Modwheel destination 'LFO' as the modulation wheel depth of the LFO. The rate in Hertz is approximated from the Speed parameter, a tempo synchronized speed (Retrig, Lock) is read like an unsynchronized one.

Note that Maschine contains an auto-sampler with which you can sample plugins or external synths and writes MXSND as the output. This means that you can then convert it to other formats with ConvertWithMoss.

### MXGRP

MXGRP files contain a Maschine 2 or 3 group with its 16 pads (sounds). They can only be read. A group is converted into one drum kit: each pad which contains a Maschine Sampler becomes a group which is mapped to its own key, starting with MIDI note 36 (C1) for the first pad.

The volume, panning and choke group of the pads are converted as well as the parameters of their Samplers (see above).

* Pads which contain something else than a Sampler (e.g. a plugin, a Maschine drum synth or an audio loop) are ignored, which is logged. Groups without any Sampler cannot be converted.
* Only the samples which are played by the pad are converted. If a pad contains an instrument which is spread across the keyboard, these are the samples at the base key of the pad.
* Effects and the settings of the group itself (e.g. its volume) are not converted.
* Groups which were saved with the first versions of Maschine 2 are not supported. Open and save them with a later version.

### Source Options

* Scan for Maschine 1 MSND files: Scans the source folder for files ending with *.msnd (Maschine 1 format) as well. If the source is a library which contains both version, deactivate this option to prevent duplicates.

### Destination Options

* Output Format: Select the Maschine output format. Selecting **Maschine 1** will create a MSND file, otherwise a MXSND file is created.
* [Sample File Format](#sample-file-format): WAV or AIFF.

## Polyend Tracker

The Polyend Tracker (and the Tracker Mini / Tracker+) is a standalone hardware sampler, sequencer and tracker. Its instrument format (file ending *pti*) is a single binary file which holds exactly one 16-bit / 44.1kHz PCM sample (mono or stereo) together with the instrument parameters. Both reading and writing are supported.

When reading, the play mode, the playback start/end and loop points, the loop mode (forward / backward / ping-pong), the filter (low-, high- and band-pass with cutoff, resonance and the cutoff envelope), the amplitude and pitch envelopes as well as the volume, panning and tuning are converted. Instruments in one of the slice play modes are split into one sample zone per slice; each slice is trimmed to its own audio and mapped chromatically to a single key starting at MIDI note 60 (middle C).

When writing, the play mode (one-shot or one of the loop modes), the start/end and loop points, the filter, the amplitude/cutoff/pitch envelopes as well as the volume, panning and tuning are stored. The audio is converted to 16-bit / 44.1kHz; mono or stereo is preserved.

### Limitations

* A Polyend Tracker instrument holds only a single sample. When converting a multi-sample, the zone whose key range covers MIDI note 60 (middle C) is stored - otherwise the first zone - and all other zones are ignored (a note is logged).
* The wavetable and granular play modes are read as a plain one-shot sample. The wavetable/granular specific parameters and the delay/reverb sends and overdrive are not converted.
* The playback start/end, loop and slice positions are stored proportionally to the sample length (0 to 65535). Loop points can therefore differ by a tiny fraction of the sample length after a round-trip.
* The filter cutoff frequency mapping is an approximation since the Tracker's normalized cutoff to frequency curve is internal and not part of the format.
* The LFOs of the volume, filter cutoff and fine tune automation are converted. The LFO speed is synchronized to the tempo and converted assuming 120 BPM. The Tracker has no modulation wheel control of the LFO depth. Since an automation uses either its envelope or its LFO, an LFO is only written if the envelope is not used; the volume LFO only if the amplitude envelope has no attack, release or sustain level below the maximum.
* This format has **not** been verified on physical Polyend Tracker hardware. It was validated against the official *tracker-lib* reference implementation and round-trip conversions.

## Propellerhead Reason NN-XT

The Propellerhead Reason NN-XT is a software sampler that is included in the Reason software package. Reason is a digital audio workstation (DAW) software developed by Propellerhead Software. It allows users to load and play back sampled sounds, such as instruments or drum hits. The file ending is *sxt*.

There are metadata fields for creator and a creator URL.

LFO 1 is converted with its modulation of the pitch, the filter cutoff and the level as well as the modulation wheel control of its depth ('LFO 1 Amt'). LFO 2 (triangle, always key synchronized) is read if it modulates the pitch and LFO 1 does not; its pan modulation is not supported. The LFO modes 'Group Rate' and 'Tempo Sync' are read like 'Free Run'. When writing, LFO 1 uses the LFO of the first active modulation (pitch, filter cutoff, level), other modulations are only written if they use the same LFO.

## Renoise

Renoise is a tracker-based digital audio workstation. Its instrument format (file ending *xrni*) is a ZIP archive which contains an *Instrument.xml* description file and all samples (in FLAC format) in a *SampleData* folder. Both reading and writing are supported. Files saved by Renoise 3.0 up to 3.5 (document version 24 - 34) can be read; created files use document version 33 (Renoise 3.3) so they load in newer Renoise versions as well as in the Renoise Redux plug-in.

The converter maps the key and velocity ranges, root note, tuning (transpose + fine-tune), volume, panning and the loop (off / forward / backward / ping-pong). The amplitude envelope is stored as the AHDSR volume modulation device. A per-sample filter (low-pass, high-pass, band-pass and band-stop) is stored as the native sampler filter inside the modulation set together with its cutoff, resonance and an optional cutoff envelope; a pitch envelope is stored as well. A pitch LFO (vibrato) and a volume LFO (tremolo) are stored as LFO modulation devices, carrying their waveform, rate, depth and onset time. The instrument comment is used as the description metadata. Samples whose velocity ranges are identical are combined into one velocity layer (group); if the keyzone overlapping mode is set to *Cycle* the overlapping samples are treated as round-robin and if it is set to *Random* as a random selection.

Renoise has no loop cross-fade parameter, so by default loops are written exactly as they are (faithful). If the loop cross-fade processing option is enabled, the cross-fade is baked into the sample audio so that looped samples wrap seamlessly - this is useful for source formats whose loops contain a discontinuity (e.g. some SoundFonts).

The following limitations apply:

* Renoise uses a 10 octave keyboard (notes 0 to 119), so notes above B-9 are clamped when writing.
* The keyzone overlapping mode is a setting of the whole instrument, therefore round-robin and random zones cannot be mixed: if at least one zone uses a random selection, all overlapping zones are played randomly.
* The filter cutoff frequency mapping is an approximation since Renoise's normalized cutoff to frequency curve is internal and not part of the format.
* There are no dedicated category, author or keyword fields in the format; only the name and a free-text comment are available.
* Samples stored as 32-bit FLAC inside a source instrument cannot be transcoded (a limitation of the bundled FLAC decoder) and are skipped with an error.

## Roland MC-707/MC-101

The Roland MC-707 and MC-101 GROOVEBOX run the ZEN-Core sound engine and keep all of their user content in a single project file (*.mpj*) on the SD card: the tracks with their clips, the project's user tone and drum-kit banks and the user samples with their audio. Both devices use the byte-identical format, so a written project loads on either one.

A written project is the device's own init project with the converted sounds placed in its user banks, so everything outside of the converted content is in the exact factory-default state. Copy the file to the `ROLAND/PROJECT` folder of the SD card and load it as a project; the sounds appear as the project's user tones and user drum kits, the samples in the project's sample list. A single-zone source becomes a **user tone** whose first partial plays the sample chromatically, carrying the source's filter (type, cutoff, resonance) and amplitude envelope - the exact record pattern of Roland's own user-sample preset tones. A multi-zone source becomes a **user drum kit** that maps each key of the kit range (A0-C8) to its zone's sample with the key transposition baked into the per-key pitch, the pattern of Roland's own user-sample preset kits. Samples are stored the way the device's sample import stores them: stereo 16-bit at the native 44.1 kHz with the two channels stored one after the other (mono sources are duplicated to both channels), with level, original key, start, loop start and end in the project's sample-parameter table. When creating a library, all sources are packed into the user banks of one project file.

Reading extracts every tone and drum kit that plays user samples - from the user banks as well as from the per-clip sounds of the tracks (this includes Roland's downloadable preset projects). The audio of ROM-wave sounds is not contained in the file and cannot be converted. Runs of neighboring kit keys playing the same sample with an ascending chromatic pitch merge back into one key-ranged zone, so a written project round-trips. The switch, the key range and the velocity range of each partial of a tone are applied: a switched-off partial is skipped, and partials with their own key ranges form a keyboard split.

The following options are supported:

* **Write as multisample tones instead of drum kits**: the project format also contains a multisample key-map table - the analog of the FANTOM's, whose tone record layout the MC shares. With this option a multi-zone source becomes one chromatic **multisample tone** (a key map plus a tone whose first partial plays it), which represents melodic multisamples faithfully. It is off by default because no Roland-authored project uses that table, so unlike the drum-kit pattern it could not be verified against real files; treat it as experimental until confirmed on hardware. Multisample tones written this way are read back.

The following limitations apply:

* A project holds up to 64 user tones, 64 user drum kits and 500 samples; sources beyond that are skipped with an error.
* A drum kit key (and a multisample map key) plays a single sample, so overlapping velocity layers are reduced to the loudest layer; drum kit zones outside of A0-C8 are dropped.
* The tone's chromatic keyboard tracking spans the full keyboard; per-partial key/velocity ranges are not written (their binary encoding is not fully decoded).
* The envelope time curve (seconds to the 0-1023 range) is an approximation, as with the other ZEN-Core formats.

## Roland MV-8000/MV-8800

The Roland MV-8000 Production Studio (2003) and its successor MV-8800 are pad-based sampling workstations. A patch consists of up to 96 partials which are assigned to the 96 pads (6 pad banks with 16 pads), each partial layers up to 4 samples (SMT slots) with velocity ranges and crossfades. Stereo samples are stored as 2 mono samples. Patches are stored in single *.mv0* files which contain all parameters and the sample data (16-bit/44.1kHz).

Names, the category, the note mapping, velocity ranges and crossfades, loops, play modes, pitch key-follow, SMT level/panning/coarse/fine tuning, the amplitude envelope, the filter (type, cutoff, resonance, envelope) and the sample data are read and written. The envelope times are converted with the time table of the sound engine, which the MV-8000 inherits from the S-7xx series: 0.01 to 21.8 seconds over the 0-127 setting. Note that MV-8800 *.mvf* files are effect presets (e.g. for the Analog Bass Synth) and not patches, they cannot be converted.

When writing patches, samples are converted to 16-bit/44.1kHz. Since the note range of a patch is limited to MIDI notes 21-116, zones outside of this range are clipped or skipped. Identical samples mapped to multiple key ranges are stored only once.

### Destination Options

* Shorten the name for the device display: Keeps only the last separated part of the name (after " - ", " / ", " : " or " | "), e.g. *Greek Bazouki - Dark Tremolo* becomes *Dark Tremolo*. The name field of this format holds only 12 characters, so a source whose name is qualified with the bank it comes from otherwise loses exactly the part which tells its presets apart. The dropped part is not written anywhere else, therefore this is disabled by default. CLI: `MV8000ShortenName=1`.

## Roland S-10 Series

### Roland S-10 family

The Roland S-10 family comprises the S-10 digital sampling keyboard and its rack-mounted derivatives, notably the MKS-100 and the subsequently enhanced S-220, which represent Roland’s early implementation of relatively compact, low-cost digital sampling technology. The S-10, introduced in the mid-1980s, employed linear 12-bit A/D conversion at selectable sampling rates of 30 or 15 kHz, with approximately 4.4 seconds of total memory at 30 kHz distributed across four sample banks; its architecture provided eight-voice polyphony. The S-220 added four-part multitimbrality.

Sample storage was based on Roland's 2.8-inch Quick Disk format, and the instruments supported MIDI-based sample transfer despite predating the later MIDI Sample Dump Standard.

* Currently, only the system exclusive format is supported. **If you can provide QD examples, please get in touch.**
* Only reading is supported.
* Files from the S-220 are not tested and might not work **If you can provide examples, please get in touch.**

## Roland S-50 Series

The Roland S-50 series (S-50, S-330, S-550, W-30), introduced in the mid-1980s, represented a significant development in digital sampling technology. Based on 12-bit pulse-code modulation (PCM) sampling, the system combined waveform acquisition, editing, and keyboard performance capabilities within a single instrument. The series was notable for its integration of video-based graphical editing, enabling detailed visualization and manipulation of sampled waveforms.

The format of the S-50 is slightly different to the one used on the other models. All of them store 12-bit samples with 15/30kHz sample rate. It is a good idea to up-sample them (with the Processing feature) to e.g. 16-bit/44.1kHz to prevent compatibility issues. Only reading is supported.

There was a specific CD-ROM drive for the S-550 (CD-5). This format can be read as well. The main difference to the diskette format is that it uses 16-bit samples.

The samples are stored without emphasis. Some other converters apply a de-emphasis filter to them, therefore their results sound duller.

## Roland S-770 Series

The Roland S-770 series comprises a family of digital PCM samplers introduced between 1989 and 1995, including the S-750, S-770, S-760, DJ-70, DJ-70 MkII, and SP-700. These instruments share a common sampling architecture based on high-resolution PCM playback, digital resonant Time Variant Filters (TVFs), and sophisticated modulation and envelope generators. The flagship S-770 expanded the platform with advanced multisampling capabilities, internal digital signal processing, and video-based graphical editing, while the later S-760 provided similar functionality in a more compact and cost-effective form. The DJ-70 and SP-700 adapted the technology for performance-oriented and phrase-sampling applications.

Reading supports both HD/CD-Rom and diskette image files. Also files that span multiple diskettes are supported (all disk files need to be in the same folder).

The samples are stored without emphasis. Some other converters apply a de-emphasis filter to them, therefore their results sound duller.

Writing creates a CD-ROM image (*.iso*) in the layout of a disk formatted by an S-760. Copy the image to the SD card of a SCSI emulator (e.g. a ZuluSCSI in CD-ROM mode) or burn it on a CD-ROM and load the performances on the sampler from the CD-ROM drive. The image contains no operating system, the S-760 and SP-700 start from their internal ROM. The disk is named after the library or multi-sample, e.g. *ID0:Strings*. An image holds up to 512 performances, 1024 patches, 4096 partials and 8192 samples with about 600MB of audio data. A library is written into one image. The layout was taken from S-760 CD-ROM images which are known to work on the hardware, the written images are not yet tested on the hardware. The following mapping is applied:

* Each multi-sample becomes a patch. Since the sampler lists the performances of a disk for loading, a performance is added for each patch which plays it on MIDI channel 1. A performance source is written as a performance with up to 32 parts (patch, MIDI channel, level, panning and key range of each instrument).
* The keyboard of a patch (A0-C8, zones outside of this range are skipped) is split into partials: each key range with a different set of zones becomes a partial. The 4 sample slots of a partial hold the velocity layers incl. their velocity fades. A stereo zone uses 2 slots, its left and right channel are stored as 2 mono samples which are panned hard left and right. If more than 4 slots are required, the stereo samples of the key range are mixed down to mono, if there are more than 4 velocity layers, the lowest layers are removed.
* Samples are stored with 48, 44.1, 24 or 22.05kHz. Samples with a higher sample rate are down-sampled to 48kHz. If any other sample rate is used in a multi-sample, all of its samples are converted to 48kHz.
* All names consist of a group of 3 characters, a colon and up to 12 characters, e.g. *STR:Violins*, since the sampler always displays the 4th character as the separator. The group of a patch is its category (e.g. *STR*, *PNO*) or *---* if the category is unknown, partials and samples use the group of their patch and performances which are converted from a performance use *MLT*.
* The amplitude envelope, the filter (low-, band- and high-pass) incl. its envelope, the pitch envelope (shares the envelope of the filter), the LFO (from the first active pitch, cutoff or amplitude LFO) and the modulation wheel depths, the tuning, level, panning, key tracking and the pitch bend range are converted.

### Destination Options

* Shorten the name for the device display: Keeps only the last separated part of the name (after " - ", " / ", " : " or " | "). The name fields of this format hold only 16 characters. CLI: `S7xxShortenName=1`.

The LFO of a partial is converted to the pitch, cutoff and amplitude LFOs, the LFO depths of the modulation wheel are added as modulation wheel depths. The LFO rates and the pitch depth were measured on an XV-5080 (a depth of 63 modulates the pitch by ±1.5 octaves), the scaling of the TVF and TVA depths is estimated. The delay key follow, the detune and the modulation of the LFO rate are not converted, the bend wave forms (B.UP, B.DW) are converted to saw-tooth waves.

## Roland SP-404MK2

The Roland SP-404MKII is a pad-based sampler and effector. A project holds 10 banks (A-J) of 16 pads each (160 pads); every pad plays a single sample with its own start/end, loop, level, pan, pitch and BPM. It is not a keyboard multi-sampler - there are no key-ranges - so, as with the other pad devices, ConvertWithMoss treats each **populated bank as one multi-sample** and each **pad as a single-key zone** (a drum-kit-shaped mapping).

A project is a folder (`PROJECT_XX`) holding a `PADCONF.BIN` pad-configuration file and a `SMPL` folder of `BANK<bank>-<pad>.SMP` samples in Roland's own `RFWV` wave container (48 kHz, 16-bit, big-endian PCM). Both the 31,488-byte and the 52,000-byte `PADCONF.BIN` forms are read; the 52,000-byte form, which the device and the SP-404MKII App store and export, is written. Point ConvertWithMoss at a project folder (or a folder of projects, e.g. the `EXPORT/PROJECT` folder of an SD card) to read it. Writing produces the same `PROJECT_XX/PADCONF.BIN` + `SMPL/*.SMP` layout; copy it into the `IMPORT` folder of an SD card and load it with the device's *IMPORT PROJECT* function.

Reading extracts each pad's sample together with its name, start/end trim, loop (start, forward or ping-pong), level, panning, pitch, play mode (reverse), GATE (a pad without GATE plays as a one-shot), FIXED VELOCITY, mute group (exclusive group, at most the 10 groups A-J) and envelope (ATTACK and RELEASE, 127 = 3 seconds; HOLD shortens the played range); a multi-zone source written back becomes one pad per zone with the same parameters. The following limitations apply:

* Each pad plays one sample, so overlapping velocity layers are reduced to the loudest layer and a bank holds at most 16 zones; zones beyond a bank are carried into the next bank.
* The loop always runs to the end of the played range, a loop end before the sample end is not possible.
* A sample file contains a 480-byte block which looks encrypted and depends on the sample length. Its encoding is unknown, therefore it is written zeroed and the SP-404MKII App does not import the samples of written projects. Whether the device accepts them is not tested yet.
* Patterns (`PTN`), pattern chains and project artwork are not converted.

## Roland ZEN-Core

The ZEN-Core sound engine powers Roland's FANTOM-0, FANTOM / FANTOM EX, Juno-X, Jupiter-X/Xm and the MC-707/MC-101 grooveboxes, which all share one *.svz* container - and one model tag (`KY019`) - holding a tone (or a bank of tones) together with its user samples and its keyboard mapping. ConvertWithMoss writes an importable *.svz* - a single tone for one multi-sample, or a multi-tone bank that shares one sample pool for several - which is loaded on the device through its *UTILITY -> IMPORT* function. The GAIA-2 and the ZENOLOGY plug-in run the same engine but are not supported, because neither can load the user samples a multi-sample needs: the GAIA-2 has no sampler at all (its *IMPORT* accepts only tones) and the ZENOLOGY plug-in imports only the tone from a *.svz*, so a multi-sample would play silent there. The user samples, multisample key map, filter and envelopes of a *.svz* are also read back (the envelope times through the same hardware-calibrated law the writer uses). Besides the files of the devices, the samples-only *.svz* files which Roland's *SVZ Sample Converter* creates are read as well, also the ones of sample packs which store their WAV files scrambled.

When a tone is read, the switch, the key range and the velocity range of each of its four partials are applied: a switched-off partial is skipped, the zones of a partial are limited to its key range and its velocity range becomes the velocity range of its zones.

User samples are written at the device-native 48 kHz / 16-bit. As the ZEN-Core voice engine has no loop cross-fade or de-click of its own, click-free playback (hardware-verified on a FANTOM-0) is prepared into the samples: the loop end is re-seated so the wrap reproduces the waveform's own step into the loop start, and a loop with no seamless end point (an evolving pad) gets its tail cross-faded in phase into the loop-start lead-in.

**Smoothing audible loop jumps - the *Cross-fade loops* processing option.** A loop can wrap click-free and still jump audibly on every pass: when the sound evolves across the loop region (a swelling pad), the level just before the loop end differs from the level at the loop start. That jump sits in the source's own loop points and plays the same way on the source instrument, so it is faithfully kept by default. Since the ZEN-Core engine cannot cross-fade at playback, enabling the *Set fixed loop-crossfade* processing option (or a cross-fade specified by the source preset) bakes the cross-fade into the written sample audio instead. A loop that already wraps cleanly is left untouched - byte-identical to a conversion without the option - so it is safe to enable for a whole library; a moderate value such as 30 % is a good starting point (hardware-verified: the loop stays audible as a musical evolution but no longer jumps). All samples are stored mono, since the voice engine mis-plays an interleaved-stereo sample (the two channels alternate into the output as a buzz). A stereo source is written the factory way - split into a left and a right mono sample played by a two-partial tone, Partial 1 panned hard left and Partial 2 hard right - which is hardware-verified click-free true stereo. Velocity layers are mapped onto separate tone partials - each distinct source velocity range plays its own partial (in stereo, its own pair of hard-panned partials), up to four mono or two stereo layers, the voice engine's four-partial limit, with any excess layers merged into the top one; a single velocity range is written as one multi-sample. Samples and multisamples are named with a content hash, since the device silently re-uses already imported ones of the same name, an inert spacer sample always closes the sample pool (the device does not reliably load the wave data of the last sample in a pool - hardware-verified with pools of one and of six samples - so no real sample is written into the last slot), and sample name fields are zero-padded as the device requires. Each tone additionally carries the source's filter (type, cutoff, resonance) and its amplitude, pitch and TVF-filter envelopes - both the envelope time law (each stage's seconds-to-value curve was measured on a FANTOM-0 with a calibration bank; the previous approximation played all envelope stages several times too fast and collapsed times below ~0.3 s to instant) and the pitch and filter envelope depths are hardware-calibrated; a near-instant amplitude attack is floored to a small hardware-calibrated value, since the voice engine emits a transient at note-on when the amplifier opens too fast; percussive material whose own onset hides that transient (saws, plucks, drum hits - hardware-verified at every pitch) keeps the fastest attack and its full transient, while smooth material (string pads) gets a floor whose ~11 ms ramp is faster than half a cycle of a bass fundamental. Tone names are capped at the format's 16 characters - the name the device displays - and names in a bank that would truncate identically stay recognizable: part of the shared head is elided with a ~ and the distinctive tail is kept (e.g. *082_RTW2_106_BASS_SAW* and *..._SQR* become *082_RTW2_106~SAW* and *082_RTW2_106~SQR*). A source without any convertible sample is skipped with an error instead of being written as a silent tone, and a broken source does not lose the rest of a library. There are no destination options: the file always carries the shared `KY019` header of the sample-capable hardware.

### Destination Options

* Shorten the name for the device display: Keeps only the last separated part of the name (after " - ", " / ", " : " or " | "), e.g. *Greek Bazouki - Dark Tremolo* becomes *Dark Tremolo*. The name field of this format holds only 16 characters, so a source whose name is qualified with the bank it comes from otherwise loses exactly the part which tells its presets apart. The dropped part is not written anywhere else, therefore this is disabled by default. CLI: `ZenCoreShortenName=1`.

## Sample files (AIFF, CAF, FLAC, MP3, NCW, OGG, WAV)

This powerful algorithm allows to create multi-samples from single sample files incl. detection of metadata.

All files of the same type located in the same folder are considered as a part of one multi-sample. You can also select a top folder. If you do so, all sub-folders are checked for potential multi-sample folders.

WAV files can already contain metadata to configure a complete multi-sample (but sadly rarely used). Therefore, all WAV files of a folder are checked if they contain instrument chunks. If this is the case they are used to create the layout of the multi-sample (range and velocity splits as well as gain and pitch settings). The Instrument chunks of AIFF and CAF files are used in the same way. If no such information is available the same algorithm is applied as for the other supported formats: it tries to detect the necessary key range and velocity information from the names of the WAV files as well as metadata:

* Notes are first detected from the files metadata (if supported by the format). If none is present, different parser settings are applied on the file name to detect a note name (or MIDI note value).
* A category is extracted from the file name as well based on a list of several synonyms and abbreviations (e.g. Solo as a synonym for Lead). If this fails the same logic is applied to the folder names (e.g. you might have sorted your lead sounds in a folder called *Lead*).
* Characterizations like *hard* are extracted as well with a similar algorithm as for the category.

AIFF files are read with integer sound data, AIFC files with integer sound data in either byte order (e.g. the little-endian 'sowt') or with 32-bit floating-point sound data ('fl32'). Compressed AIFC files are not supported.

CAF (Apple Core Audio Format) files are read when they contain linear PCM (integer or float in either byte order), IMA4 (Apple's IMA 4:1 ADPCM), µLaw, aLaw, Apple Lossless (ALAC) or MPEG-4 AAC (the low complexity profile, i.e. plain AAC without the high efficiency extensions) audio data. This includes the sample files which the instruments of Logic Pro reference. Files with other codecs are reported with the name of their codec. Root note, key/velocity ranges, gain and tuning are read from the Instrument chunk, loops from the referenced regions or the sustain loop markers and metadata texts from the Information chunk. The ALAC and AAC codecs are ports of their reference implementations (Apple and FFmpeg) and work on all platforms.

MP3 files are only read. The option is off by default since many sample libraries contain demo songs in this format. The silence which the encoder adds at the start and the end is removed if its length is stored in the file, which is the case for files written with the LAME encoder. Otherwise, the sample starts a bit late (about 25ms at 44.1kHz).

As the destination, the audio file format of the written sample files can be selected: WAV, AIFF, CAF (with linear PCM), CAF-ALAC (CAF compressed with Apple Lossless), CAF-AAC (CAF compressed with MPEG-4 AAC, which is lossy - prefer CAF or CAF-ALAC when fidelity matters) or FLAC. This turns the format into a general audio file converter, e.g. from WAV to AIFF or from AIFF to FLAC. All conversions except CAF-AAC are lossless with one exception: FLAC supports at maximum 24-bit, therefore 32-bit samples are reduced. The AAC encoder chooses its scalefactors for a fixed quantization precision instead of using a psychoacoustic model, which results in a simple, high bit rate encoding. AIFF and FLAC files are written with at most 24 bit, 32-bit integer and floating point samples are converted to 24 bit; CAF-ALAC converts floating point samples to 32-bit integer (WAV and CAF keep them as float). The WAV chunk options are applied to the other formats accordingly: the instrument and sample (loop) information is written to the Instrument and Marker chunks of AIFF files and to the Instrument and Region chunks of CAF files, the metadata texts to the Author/Annotation chunks of AIFF files and to the Information chunk of CAF files. FLAC files carry no instrument information.

### Source Options - Groups

Detected groups will be equally distributed across the velocity range. E.g. if 2 groups are detected the first will be mapped to the velocity range of 0-63 and the second to 64-127.

* Detection pattern: Comma separated list of patterns to detect groups. The pattern must contain a star character ("*"), which indicates the position which contains the group number.
* Order of group numbering: Enable to map groups inversed. This means that the highest number will be mapped to the lowest velocity range.

### Source Options - Mono Splits

WAV file can contain different sample formats. This converter supports (split) stereo uncompressed and IEEE float 32 bit formats. Only WAV files in Mono or Stereo are supported. Stereo samples might be split up into 2 mono files (the left and right channel). This tool will combine them into a stereo file.

* Left channel detection pattern: Comma separated list of patterns to detect the left channel from the filename. E.g. "_L".

### Source Options

* Crossfade notes: You can automatically create crossfades between the different note ranges. This makes especially sense if you only sampled a couple of notes. Set the number of notes, which should be cross-faded between two samples (0-127). If you set a too high number the crossfade is automatically limited to the maximum number of notes between the two neighboring samples.
* Crossfade velocities: You can automatically create crossfades between the different groups. This makes especially sense if you sampled several sample groups with different velocity values. Set the number of velocity steps (0-127), which should be crossfaded between two samples. If you set a too high number the crossfade is automatically limited to the maximum number of velocity steps between the two neighbouring samples.
* Post-fix text to remove: The algorithm automatically removes the note information to extract the name of the multi-sample but there might be further text at the end of the name, which you might want to remove. For example the multi-samples I created with SampleRobot have a group information like "_ms0_0". You can set a comma separated list of such post-fix texts in that field.
* Ignore loops: Sometimes the source files contain wrong loops. Especially helpful for one-shot samples.

### Destination Options

* Audio file format: The format of the written sample files: WAV, AIFF, CAF, CAF-ALAC (CAF compressed with Apple Lossless), CAF-AAC (lossy) or FLAC.

## Sequential Prophet X

The Prophet X and Prophet XL are hybrid synthesizers from Sequential whose sample engine plays multi-sampled instruments. An instrument is a folder which contains its samples as WAV files and a *group file* (ending *.grp*): a tab-separated table with a header line and one line per sample - the file name, the key and velocity range, the loop, the number in a round robin set, the frequency at which the sample sounds and whether it tracks the keyboard. An optional *Volume.txt* next to it holds one gain factor per velocity. The device imports such instruments from a USB drive as ZIP archives which lie in the folder *px/&lt;user bank&gt;/&lt;category&gt;/*, e.g. *px/u00/15 Synth/Rhodes.zip*.

Reading takes both plain instrument folders (via their group file) and the import archives, including those which the free *PXToolkit* writes; the empty samples with which that tool keeps unmapped keys silent are skipped. Each line becomes a zone with its key range, velocity range, loop, root key and fine tuning (both from the frequency), key tracking (a *Mono Pitch* sample plays untransposed on every key) and its round robin number, which puts the samples of a set into groups that play in turn. The category comes from the category folder in which the instrument lies, or from the *Category* column if it lies in none, and the name from the *Instrument Name* column. The velocity volumes of *Volume.txt* are fitted to the amplitude velocity modulation (depth and curve); without the file the device uses its built-in curve, which is left to the defaults.

Writing creates, by default, the import archive in the USB layout: copy the *px* folder onto a USB drive which was formatted by the device, insert it into the sample import port, set *Update Library* in the Global menu to *User* and press *Update Now*. The folder *u00* is the user bank 1 on the device, *u07* the bank 8. Keys which no zone covers are mapped to an empty sample, as PXToolkit does, since the device otherwise plays the nearest zone on them. Names are reduced to ASCII, which is all the display of the device shows, and the sample files carry only their format and data chunk. The category is the closest one of the 17 categories of the device to the category of the source, unless one is selected. The samples are written as 16 bit / 48 kHz WAV files: the device ignores the sample rate of a file and plays everything at 48 kHz, so any other rate would sound transposed. A zone with a play range is cut to it, since the format has no play range. Only the first loop of a zone is written and always as a forward loop; a backwards or alternating loop and reversed playback are reported. Round robin and random zones get their number in their set and the device picks one of them at random; zones which trigger on release are skipped. The velocity response is written to *Volume.txt* if all zones share one which differs from the default of full, linear velocity. The mapping utility of the device allows at most 128 samples per instrument, more are reported but written. The device identifies an instrument by a UUID as well as by its name; the UUID is derived from the bank, the category and the name, so a source which is converted again gives the same instrument. Envelopes, filter and LFO settings are not part of an instrument on the device but of the program which plays it, so they are not written. When a Prophet X instrument is converted to a Prophet X instrument again, enable the flat output, otherwise the *px* folder of the source is recreated below the destination folder and the new *px* folder lands inside it. Reading was verified on the archives of a third-party sample pack; the written archives follow the conventions of PXToolkit, whose archives play on the device, but are not yet verified on hardware themselves.

### Destination Options

* Category: The category of the device in which to store the instrument. *From the source* takes the closest one to the category of the source.
* User bank: The user bank (u00 to u31) of the device in which to store the instrument.
* Write the import archive: If enabled, the instrument is written as *px/&lt;bank&gt;/&lt;category&gt;/&lt;name&gt;.zip*, ready to be imported from a USB drive. If disabled, a plain folder with the group file and the samples is written instead.

## SFZ

"The SFZ format is a file format to define how a collection of samples are arranged for performance. The goal behind the SFZ format is to provide a free, simple, minimalistic and expandable format to arrange, distribute and use audio samples with the highest possible quality and the highest possible performance flexibility" (cited from https://sfzformat.com/).

The SFZ file contains only the description of the multi-sample. The related samples are normally kept in a separate folder. The converter supports samples in WAV, OGG and FLAC format. MP3 samples are read as well, although they are not part of the SFZ specification.

SFZ can only mark a sample as a one-shot (`loop_mode=one_shot`) if it has no loop. A looped zone therefore keeps its loop and is not written as a one-shot.

Exclusive groups are read and written with the `group` and `off_by` opcodes: the regions of an exclusive group carry its number in both, so that each of them switches off the others. A region which is switched off by another group than its own, e.g. an open hi-hat which the closed one stops but not vice versa, cannot be expressed as an exclusive group and is read without one.

A pitch LFO (vibrato) is read and written via the `pitchlfo_freq` (Hertz), `pitchlfo_depth` (cent), `pitchlfo_delay` and `pitchlfo_fade` (seconds) opcodes. A volume LFO (tremolo) is read and written via the `amplfo_freq` (Hertz), `amplfo_depth` (decibels), `amplfo_delay` and `amplfo_fade` (seconds) opcodes.

Key-switches are read and written via the `sw_last` opcode, the default key-switch via `sw_default` and its name via `sw_label` (ARIA). When writing, the range of all key-switches is set with `sw_lokey` and `sw_hikey` and each group gets the `sw_last` of its key-switch. When reading, regions of one group with different key-switches are split into separate groups. Of a key-switch range (`sw_lolast` to `sw_hilast`) only the lowest key-switch is used; `sw_up`, `sw_down` and `sw_previous` are not supported.

The intensity of the velocity to volume modulation is read and written via the `amp_veltrack` opcode. If the source also describes the response curve of the modulation (e.g. the velocity modulation of Kontakt scales the amplitude with the cube of the velocity), the curve is written as `amp_velcurve_N` points between which the players interpolate linearly. When reading, `amp_velcurve_N` points are fitted to the closest power law and stored as the curve of the modulation, so the response survives a round trip.

The change of the attack time of the volume envelope by the velocity is read and written via the `ampeg_vel2attack` opcode. SFZ changes the time linearly but most samplers change it exponentially. The time is exact for a velocity of 64 and for the end of the velocity range with the shorter attack, between them the attack is too long (e.g. twice as long at a velocity of 100) and on the other side of 64 too short.

### Source Options

* Log unsupported SFZ opcodes: If enabled, opcodes which are found in the source but are not used (not supported) as input for the conversion are logged.

### Destination Options

* [Sample File Format](#sample-file-format): WAV, AIFF or FLAC. AIFF is part of the SFZ 2 specification; FLAC is not required by the specification, make sure that your player supports it. The parameter *SFZConvertToFlac* of older versions is still supported on the command line.

## SoundFont 1

SoundFont 1 (*.sbk*) is the original SoundFont format of the Creative Sound Blaster AWE32 (1994). Its structure is nearly identical to the one of [SoundFont 2](#soundfont-2), therefore it is read with the same code and has the same source options, but most of its parameters are stored in the register units of the EMU8000 chip of the sound card, which are converted. All samples are mono with 16 bit at 44.1kHz. The root key and tuning of a sample are calculated from its pitch which is stored in the instrument zone.

A SoundFont 1 can use the samples in the ROM of the sound card (e.g. the 1MB General MIDI set of the AWE32), which are not contained in the file. The zones which use these samples are skipped and their number is logged; presets which only use samples from the ROM are skipped completely.

### Source Options

The same as for [SoundFont 2](#soundfont-2).

## SoundFont 2

The original SoundFont file format was developed in the early 1990s by E-mu Systems and Creative Labs. It was first used on the Sound Blaster AWE32 sound card for its General MIDI support.

A SoundFont can contain several presets grouped into banks. Presets refer to one or more instruments which are distributed over a keyboard by key and velocity ranges. The sample data contained in the file is in mono or split stereo with 16 or 24 bit.

The conversion process creates one destination file for each preset found in a SoundFont file. If a SoundFont contains only one preset, its name is taken from the file name, since a SoundFont stores at most 19 characters of a preset name and libraries with one preset per file often name only the file. The mono files are combined into stereo files, samples without a matching other channel stay mono. If the left and right channel mono samples contain different loops, the loop of the left channel is used.

There are metadata fields for creator and some description specified in the format. However, additional information like a category is retrieved from Broadcast Audio Extension chunks in the WAV files. If no such chunks are present an [automatic detection](#automatic-metadata-detection) is applied.

The vibrato low frequency oscillator (generators `vibLfoToPitch`, `freqVibLFO` and `delayVibLFO`) is converted to and from the pitch LFO, carrying its depth, rate and delay. The volume modulation of the modulation low frequency oscillator (generators `modLfoToVolume`, `freqModLfo` and `delayModLfo`) is converted to and from the volume LFO (tremolo) in the same way. The waveform is always a triangle in this format and there is no fade-in.

### Source Options

* Log unused SF2 generators: If enabled, generators which are found in the source but are not used (not supported) as input for the conversion are logged.
* Keep mismatched stereo samples as mono: If enabled, two samples that the SoundFont links as a stereo pair but whose left and right halves differ in length are kept as separate mono samples instead of being combined into one stereo sample. Off by default. Some SoundFonts - notably commercial E-mu banks - carry unreliable stereo links that flag unrelated mono samples as a pair, so enabling this avoids welding two different sounds into a single stereo sample; leave it off if a bank contains genuine stereo pairs whose channels differ slightly in length. (A differing pitch or sample rate always keeps the samples separate.)
* Prefix with file name: If enabled, the name of the Soundfont file is added to all resulting destination files.
* Prefix with program number: If enabled, the preset number of the preset is added to the resulting destination file.

### Destination Options

* Re-sample 24-bit to 16-bit: If enabled, 24-bit source samples are converted to 16-bit files. Use this prevent issues with certain software which can only handle 16-bit samples.

## Spectrasonics Omnisphere 3

Spectrasonics Omnisphere 3 is a software synthesizer designed for music production, sound design, and film scoring. It combines sample-based sounds with multiple synthesis methods and includes a large library of presets, effects, and modulation tools.
Its user interface supports the import of single samples but not multi-samples. But ConvertWithMoss can create multi-samples as well. Factory files have a slightly different format and are not supported.

Several file types are relevant:

* .db: these files contain one or more samples.
* .zmap: these files contain the basic multi-sample layout and reference one or more db files.
* .prt_omn: these files represent one preset which reference one to four zmap files.

LFOs of a preset which modulate the coarse tuning, the filter cutoff or the amplitude trim of a layer in the modulation matrix are converted, as well as the modulation wheel controlling the depth of these LFOs. Rounded Square is converted to Square, Sample and Hold as well as Random to Random and Heart Beat to Sine, the rate of tempo synchronized LFOs is read like an unsynchronized one. Written presets use LFO 1 for the pitch, LFO 2 for the filter cutoff and LFO 3 for the amplitude of layer A.

The db files need to be in the same folder as the zmap file. The presets need to be in the Omnisphere patches folder under User.

First locate the Omnisphere STEAM folder on your computer. On Windows it is normally:

> `C:\ProgramData\Spectrasonics\STEAM`

The db and zmap files are stored in:

> `<STEAM_FOLDER>\Omnisphere\Settings Library\Patches\User`

The preset files are stored in:

> `<STEAM_FOLDER>\Omnisphere\Soundsources\User`

You can create sub-folders in these folders as well.

### Reading preset files

When reading preset files the related db and zmap files must be in the sub-folder `Soundsources\User` which is either in the same directory as the zmap file or in an up-wards directory.

### Writing preset files

ConvertWithMoss creates a sub-folder for each source multi-sample. This folder contains all db files as well as the zmap and prt_omn files. Copy the whole folder to

> `<STEAM_FOLDER>\Omnisphere\Soundsources\User`

then move the prt_omn file to 

> `<STEAM_FOLDER>\Omnisphere\Settings Library\Patches\User`

**Note 1**: You can create a sub-folder with the name of a category, e.g. "Vox Humana" and put it there.
**Note 2**: When opening Omnisphere both the presets and soundsources need to be rescanned! If only the presets are scanned an error shows up that the soundsource cannot be located!

## Synclavier Regen

The Synclavier Regen (2023) is a desktop re-creation of the classic Synclavier synthesizer. Its sounds are organized in *libraries* - a folder placed under *Libraries/* on the device SD card that holds one or more *timbres* together with their samples and two index files. A timbre is a plain UTF-8 text file named *NN-Entry.txt* which starts with a title and a comment line followed by *SynclavierVirtualInstrumentTimbreVersion...* and the parameter lines. A timbre has up to twelve *partials* (layers); each partial maps its samples across the keyboard through *SynclavierPTPatchListEntry* lines (key range, root key, volume, tuning, start, loop). ConvertWithMoss reads a whole library folder (each timbre becomes one multi-sample) and writes a library folder that can be copied to the device SD card.

Names, the comment and its *#tags* (on writing, the category is written as the Regen's primary category tag - mapped to its canonical tag list, see the Regen manual - and the keywords as property tags; on reading, the first tag becomes the category and the rest the keywords), the partial/zone layout (a partial which is muted in the editor keeps its samples in the timbre but is not played, so it is skipped), key ranges, root keys, per-zone volume (`gain[dB] = 36 * f - 12`) and tuning (`tune[cents] = 250 * f - 125`), the per-partial volume (dB) and pitch (a fine tune in cents, a semitone transpose and an octave transpose), the sample start, the loop (start, end, cross-fade), velocity layers (as the layers of the patch list, up to 12 per partial, which requires firmware 1.10 or later; velocity ranges with cross-fades or different envelopes become separate partials with a crossfade window), round-robin and random zones (written as layers which are selected randomly, the Regen has no sequential order; up to 12 alternatives which share one envelope and panning; each velocity range needs its own partial, therefore only the first alternative of some ranges is written if a timbre would need more than 12 partials), the pitch bend range (up to 48 semitones, more than 25 require firmware 1.20), the per-partial amplitude envelope, the per-partial panning and the timbre-global multi-mode filter (low-pass, high-pass or band-pass with a 2- or 4-pole slope; cutoff, resonance, the filter envelope with its start, peak and end levels, and keyboard tracking) are read and written. If the layers of a partial are selected by the modulation wheel, only the layer which plays with the wheel at rest is read. The additive/FM synthesis parameters (the index envelope, harmonic coefficients, frame partials, modulation matrix) and the effects (e.g. the stereo delays of firmware 1.20) are not converted. Mono and stereo samples in 16- or 24-bit at any sample rate are supported.

Commercial libraries store their samples as *.sflc* files: a normal FLAC file whose bytes are obfuscated with a key-stream that is keyed by the file's own base name. ConvertWithMoss reads these transparently and, on writing, produces the same obfuscated *.sflc* files (so renaming an *.sflc* file breaks it). User libraries may instead reference plain *.wav* or *.flac* samples, which are also read. Samples that are used by several partials or timbres are stored only once, as in the original libraries. When a source folder is converted as a whole (the library option), all timbres are written into a single library folder together with the shared sample pool and the *_&lt;name&gt;.tsv* and *_TimbreIndex.tsv* index files; otherwise each timbre is written as its own small library folder.

### Getting a converted library onto the Regen

The Regen loads sounds from *libraries* on a FAT32-formatted SD card. To convert your sounds and use them on the device:

1. Convert with *Synclavier Regen* as the destination. When converting a whole folder of sounds, enable the library option (the *Create Library* / library name field in the GUI, or `-l "<Name>"` on the command line) so they become one library you can browse on the device. Without it, every sound is written as its own separate one-timbre library, which quickly clutters the browser.
2. Copy the produced library folder(s) into the `Libraries/` folder at the top level of the SD card - create `Libraries/` first if the card is blank. Everything a library needs is inside its own folder: the `NN-Entry.txt` timbres, the samples and the `_<name>.tsv` / `_TimbreIndex.tsv` index files. Copy the whole folder, not its contents.
3. Insert the card into the Regen and choose *Load* on the *"Load SD Card?"* prompt.
4. On the device, open the library browser, switch to the *User* libraries, select your library and load its timbres (they are addressed as *bank-entry*, e.g. *2-4*, matching the `NN-Entry.txt` numbering).

A Regen library holds at most **64 timbres** (8 banks of 8). When a conversion produces more, it is automatically written as several numbered libraries (`<Name> 1`, `<Name> 2`, …), each within the limit.

To give a library a cover and description in the browser, add a `CDImage.png` (1:1 aspect ratio) and a `Description.txt` (up to 220 characters) to its folder - both names are case-sensitive. The `Description.txt` is written automatically from the descriptions of the converted sounds (the same metadata description carried by other formats; the unique descriptions of a library's timbres are combined, as the SoundFont creator does for its comment). When none of the sounds has a description, no `Description.txt` is written and the device shows its default. Either way you can add or replace it.

## Synthstrom Deluge

The Synthstrom Audible Deluge is a standalone hardware synthesizer, sampler and sequencer. Its sounds are stored as XML files (file ending *xml*) on the SD-card; a *sound* holds a (multi-)sample based synth voice and a *kit* holds a set of drums. The samples themselves are referenced by a path which is relative to the SD-card root (e.g. *SAMPLES/My Patch/C3.wav*). Both reading and writing are supported.

The Deluge has gone through several firmware generations which changed how the XML is written: the official firmware (up to v4) stores the parameters as child elements while the community firmware additionally writes them as attributes. When reading, **both** variants - and both *sound* and *kit* files - are understood, so patches authored on either firmware are translated without losing information. The sample mapping (key ranges), the original root note (from the *transpose* / *cents* offset, or the fixed root note of a drum), the sample playback start/end and loop points, the loop mode (one-shot or loop), the reversed flag, the low- and high-pass filter (with the various filter modes), the amplitude and filter envelopes, and the filter keyboard-tracking, filter velocity and velocity-to-volume modulations are converted.

When writing, a multi-sample can be stored either as a *sound* (synth) patch or as a drum *kit* - see the *Output Type* option below. A *sound* uses a single sample oscillator whose zones are written as a *sampleRanges* list - or both of its oscillators for two layers which sound together, see the *Oscillator mode* option below. A *kit* writes one drum per note (a *sound* inside the kit's *soundSources*), laid out low to high. Since a Deluge drum is a single sample, velocity layers and round-robins (several zones on the same note) are consolidated to the loudest layer. Because a one-sample-per-note layout is not necessarily a kit (a per-note synth bass looks the same), the type is chosen explicitly rather than guessed. A kit holds at most one drum per note from 36 up (92 drums); a larger source is truncated with a logged warning. The file is written in the **element-based form of the official v4 firmware** (`firmwareVersion="4.1.0-alpha"`), so it loads on both the official v4 firmware and on the community firmware - no community-only features are used. The output mirrors the Deluge SD-card layout: the patch is written to a *SYNTHS* (or *KITS*) sub-folder and its samples to *SAMPLES/&lt;name&gt;/* next to it, and the *fileName* references are written relative to that card root.

The Deluge has no loop cross-fade parameter of its own, so - exactly like the Renoise format - a loop cross-fade is baked into the looped sample audio. This happens automatically (there is no extra option) whenever a forward loop has a cross-fade: set one with the *Set fixed loop-crossfade* processing option, or it is taken from the source. This removes clicks at the loop point of samples whose loop was not designed to be click-free without a cross-fade (many auto-sampled instruments rely on the host applying a cross-fade at play time). With no cross-fade set, the loop is written exactly as it is.

### Destination Options

* Output Type: Choose whether to write a *Synth (Sound)* preset (the default) or a *Drum Kit*. A kit writes one drum per sample; use it for drum/percussion sets. CLI: `DelugeOutputType=kit` (or `sound`).
* Oscillator mode: How many of the two oscillators of a *Synth (Sound)* play samples. *Single (loudest layer)*, the default, plays the samples with the first oscillator and keeps the loudest zone of each key, see the limitations below. *Dual (two layers)* plays the zones which sound together on the same note as those of the first oscillator - e.g. a swell on top of a body - with the second oscillator. CLI: `DelugeOscillatorMode=dual` (or `single`).
  * Only zones which sound together on the same note count as layers. Key ranges which follow each other (also when they overlap by less than half of the smaller one), velocity layers (also when their velocity ranges overlap or cross-fade), round-robins and the two channels of a stereo recording all fit onto one oscillator. A Deluge key map selects its samples by the note only, so velocity layers and round-robins are reduced to the loudest zone of each key, as with *Single*. Mono zones panned hard left and right which are mapped alike are combined into stereo samples. An overlapping copy of a zone - the same sample with the same root note, tuning and panning - is not a layer either: the overlap is trimmed.
  * Near-silent zones are left out as with *Single*, see the limitations below, and are not counted as layers either. If only one layer is left, only one oscillator is written.
  * A source on which more than two layers sound together on a note is not written in this mode, since the Deluge would not play it like its source. Neither is a source whose two layers have attack times which are more than 2 seconds apart: both oscillators share one amplitude envelope, so a layer which the source fades in over several seconds would start at full level with the note, or the layer which starts with the note would fade in. Different decay, sustain or release times and different filters are kept, they only change how long the second layer sounds and how bright it is. The log names the preset and the keys, e.g. *Skipped 'Feeling Down': 4 layers sound together on key 38; the Deluge has 2 oscillators.* or *Skipped 'Chiffons': the attack times of its 2 layers are more than 2 seconds apart on keys 21-108; the Deluge has 1 amplitude envelope for both oscillators.* This is checked before anything is written, so a skipped preset leaves no files or folders behind. Convert it with *Single* to get it with one oscillator.
  * Two oscillators together play at the level of one oscillator at full volume, so the summed layers cannot get louder than a single oscillator (two equally loud layers play at -6 dB each), and they keep the balance of their levels in the source. On keys on which only one of the two layers sounds, the other oscillator plays a short silent sample (*Silence.wav*), since a Deluge key map has no gaps and would otherwise stretch its neighboring sample onto these keys. Both oscillators share the amplitude envelope and the filter of the sound, which are taken from the lowest zone of the first oscillator; a layer which only sounds at some velocities in the source plays at all velocities.
  * Samples which are triggered when a note is released are left out. A source without layers which sound together is written with one oscillator as with *Single*, apart from its stereo recordings, whose two channels are combined. The option does not apply to a *Drum Kit*, whose drums always play a single sample.
* Consolidate kit (one drum per type): For a *Drum Kit*, reduce the kit to a single drum per recognized type (kick, snare, hi-hat, tom, ...) and order the drums by drum role - kick on the lowest row - following the factory TR-808 layout, so a beat can be programmed without switching rows. Several drums of the same type are reduced to the first; unrecognized drums are all kept and appended at the end. Each consolidated drum is labelled by its role (Kick, Snare, Hat Closed, ...) for a clean read-out on the device, while the sample files keep their original names. CLI: `DelugeConsolidateKit=1`.
* Shorten kit name: For a *Drum Kit*, give the kit a short name for the device display - the last separated segment of the name (separators " - ", " / ", " : ", " | "), prefixed with the zero-padded "Kit" number if present (e.g. "80s hits SSS043 - Kit 07 - Full Kit 2" becomes "007 Full Kit 2"), so it does not scroll as much on the OLED. A redundant trailing "Kit NN" segment is dropped in favour of the preceding one, and a trailing date or version suffix ("-20220718", "v2") is removed while model numbers ("TR-808", "R-50") are kept. CLI: `DelugeShortenKitName=1`.
* [Sample File Format](#sample-file-format): WAV or AIFF (supported since firmware 2.1).
* Options to write/update [WAV Chunk Information](#wav-chunk-information).

### Limitations

* A Deluge sample oscillator plays one sample per key - its key map has no velocity ranges. Only one velocity layer is therefore written: if a source contains several velocity layers, the loudest zone of each key is kept and the others are ignored. The *Dual* oscillator mode plays two layers which sound together, see the *Oscillator mode* option.
* The sample ranges of a key map have no level of their own, all of them play at the level of their oscillator. A zone whose gain is 40 dB or more below the loudest zone of the preset - often a layer which the source switched off by its volume - is therefore near-silent: it is left out in both oscillator modes instead of playing at the full level, and the log names it, e.g. *Left out of 'Limbafon 3' as near-silent (40 dB or more below its loudest zone): Metalofone A2*. On keys which only such a zone covers, the neighboring sample plays, as on any gap of a key map. A *Drum Kit* keeps all of its drums.
* The loop mode belongs to the sample oscillator and not to the individual samples. A one-shot is therefore only written if all zones of the sound are one-shots, otherwise the loop of the source is kept.
* The amplitude envelope attack, decay and release times are converted using the Deluge's internal rate tables (attack about 0.7 ms .. 3 s, decay/release about 6 ms .. 6 s); times outside that range are clamped. The filter cut-off / resonance are stored as the Deluge's internal 32-bit parameter values and are a musically faithful approximation rather than an exact match.
* The patch cables from the two LFOs to the pitch, the volume and the filter frequency are converted with the scaling of the firmware, incl. the modulation wheel (CC 1, which the firmware routes to the source *Y*) when it controls the depth of such a cable. LFO 1 runs freely, LFO 2 restarts with each note; tempo synchronized rates are read at 120 BPM. The Deluge LFOs have no delay or fade-in. A depth which only the modulation wheel applies cannot be written exactly, since the wheel can only scale the depth of a cable by up to 2: such a modulation starts at half of its depth. If more than two different LFOs are needed, modulators share one.
* Effects and other device-specific modulation are not converted. The Deluge's reverb, delay, chorus / mod-FX, distortion, EQ, sidechain/compressor and arpeggiator are outside the multi-sample model, as are the modulations of other destinations. A patch that relies on them - for example a pad whose long tail comes from reverb and delay rather than a long amplitude release - therefore sounds drier or shorter after conversion, even though its oscillator, envelopes and filter are translated faithfully.

## TAL Sampler

TAL-Sampler is an analog modeled synthesizer with a sampler engine as the sound source, including a modulation matrix and self-oscillating filters. Most of the presets in it's library store the sample files in an encrypted format (*.wavsmpl), this format is not supported. Only presets using plain WAV or AIFF files are supported. The name of a converted preset is the name of its file, which is also how TAL Sampler lists its presets; the name stored inside the file is the one under which the preset was saved once, and pack producers often rename the files afterwards. A sample is looked up at the path which the preset stores and, if it is not there, by its file name next to the preset and in the folders below it, since the stored path often belongs to the computer on which the preset was saved (e.g. `F:\Samples\Piano C3.wav`).

The envelopes are converted with the time law of the plug-in: a stage with the value x lasts 7.2 x^4 seconds, from an instant stage up to 7.2 seconds, whatever the length of the samples is (measured by rendering TAL-Sampler 4.7.2 offline). The amount of the filter envelope and the amount of an entry of the modulation matrix are bipolar, the middle of their range is no modulation. Of the modulation matrix the entries velocity to volume, velocity to cutoff, envelope 3 to pitch and modulation wheel to cutoff are converted. The volumes follow the laws of the plug-in as well: the volume of a sample is a linear amplitude factor (1.0 is +2.1 dB), the main volume and the volume of a layer are 40 log(2x) dB (0.5 is 0 dB, 1.0 is +12 dB), and all three apply to every zone. Since the volume of a sample reaches only +2.1 dB, a louder zone is written with the main volume and then the volume of the layers carrying the gain above it. The plug-in has one filter, through which each layer is switched or not: only the layers which are switched through it get the filter, and a written preset switches only the layers through it whose samples have a filter - a destination which knows only one filter for the whole preset writes none if the layers differ.

Choosing TAL Sampler as the destination format, creates a *talsmpl*
file and stores all samples in a sub-folder by the same name. The samples of the source groups are distributed across the 4 layers of TAL Sampler in such a way that the key and velocity splits do not overlap. This is a workaround for the fact that TAL Sampler 4 does not support overlapping samples. Since groups have only the name and trigger type as attributes, which are not supported in TAL Sampler anyway, this should work in most cases. If there are still overlapping samples a warning is displayed.

TAL Sampler 5 stores its presets with the file version 14, which is read and written as well. Each sample can have its own round robin (sequential or random), amplitude envelope, delay, velocity tracking and filter. Up to 8 overlapping samples can play together in one layer, a further layer is only used if there are more, or if overlapping samples have a different fine tuning. The envelope, velocity tracking and filter of the samples are only written if they differ between the samples, otherwise the ones of the preset are used. The times of the envelope are stored in seconds, its decay and release fall exponentially by 100 dB in this time (measured with TAL-Sampler 5.0.3). They are converted to the linear time which reaches -20 dB at the same moment, as the decay of the preset. The filters of the samples are at most 12 dB steep and cannot be modulated. If a preset uses the envelope or the filter of the preset together with the one of a sample, only the one of the sample is read. Muted samples are not converted. The time stretching, the grain settings and the equalizer are not supported.

The decay is the exception to the time law of the envelopes above: it approaches the sustain level exponentially and much slower than the other stages - with the value 0.4 it falls by 6 dB after 0.35 seconds and by every further 6 dB after the same time again. It is converted to the linear decay which reaches -20 dB at the same moment, 37.1 x^3.75 seconds (0.4 is 1.2 seconds, 0.6 is 5.5 seconds), and written back with the inverse law.

The three LFOs are converted from and to the entries of the modulation matrix which route them to the master tune (vibrato), the master volume (tremolo) and the filter cutoff, incl. an entry which modulates the amount of such an entry with the modulation wheel ('Matrix n'). The rate (200 x^3 Hz), the wave form and the trigger are converted, tempo synchronized rates are read like free running ones. The plug-in displays the amount of an entry as the cube of the stored value: the master tune covers -12 to +12 semitones, the cutoff the whole range of the filter and the volume amount is added to the main volume. When writing, LFO 1 modulates the pitch, LFO 2 the volume and LFO 3 the cutoff.

### Destination Options

* File Version: *14 (TAL Sampler 5)* uses the new features of TAL Sampler 5, *12 (TAL Sampler 4)* creates presets for the previous version. CLI: `TALSamplerFileVersion=12` or `14` (the default).
* [Sample File Format](#sample-file-format): WAV, AIFF or FLAC.

## Teenage Engineering OP-XY

The OP-XY is a portable sampler and sequencer from Teenage Engineering. Its multi-sample presets are open: a preset is a folder with the ending *.preset* which contains all samples as WAV files and a *patch.json* file with the mapping and the settings of the synthesizer engine.

Reading a preset gives the key range, root key, tuning, gain, play range and loop (with its cross-fade and release behavior) of every region, plus the amplitude envelope, the velocity sensitivity and the pitch bend range which the device stores once for the whole preset. Presets which are saved on the device store only the upper key of each region; such a region starts one key above the region below it, as the device plays it.

Writing creates such a folder, which only needs to be copied to the device. Note the limits which the device manual states: a preset holds at most 24 zones, a sample may be at most 20 seconds long (longer ones are reported), and multiple velocities are not supported - of several zones which cover the same keys only the one which plays at the highest velocity is kept. The regions are written as the device expects them, i.e. covering the keyboard without gaps: a region ends at its own upper key and starts one key above the previous one. Samples are written as 16 bit WAV files with at most 44.1 kHz. The velocity sensitivity is filled from the source; if the source states nothing, the default of the device (displayed as 64) is used.

The filter of a preset (*fx* in *patch.json*, the state variable filter *svf*) is read and written as a 2-pole low-pass together with its envelope (*envelope.filter*). Its 8 parameters are taken as the values of the 4 knobs of the filter page in their order - cut-off, resonance, envelope amount and key tracking - as the device guide names them. This order and the scaling of the cut-off and of the envelope amount are derived from the documentation and not yet verified with presets of the device. Other filter types of the device are not read since their names in the file are not known. The device has no pitch envelope.

## Waldorf Quantum MkI, MkII / Iridium / Iridium Core

This family of Waldorf synthesizers supports the playback of multi-samples. One preset can contain several layers - 2 on the first generation of the instruments and 4 on the MK2 generation (Iridium MK2, Quantum MK2 and instruments upgraded to MK2 hardware). A layer is a complete preset in itself and the layers are simply concatenated. Each layer can have up to 3 oscillators of which each oscillator can contain its own multi-sample. The format is not documented by Waldorf; the file layout, the sample map and the value laws which are read and written are described in *documentation/design/WALDORF_QPAT_FORMAT.md*.

If this format is used as the source it produces one output preset per layer which plays samples; a layer which is switched off, or which plays a wave-table instead of samples, is reported and skipped. If used as the destination format, each group of the source multi-sample is applied to one of the 3 oscillators of a layer - a group whose samples are not filtered while others of the layer are, e.g. a layer of TAL-Sampler which is not switched through its filter, is routed directly to the amplifier (the destination *VCA* of the oscillator, verified on an Iridium MK2 with OS 4.0.6) and an oscillator routed like that is read without the filter; with the *Layers* option a preset holds up to 6 multi-samples on 2 layers or up to 9 or 12 on 3 or 4 layers of the MK2 generation instead of 3, and all groups which do not fit are added to the multi-sample of the last oscillator, as before. Note that the device cannot select a layer by velocity - it splits its layers by key, by MIDI channel or cycles them - so a velocity split is always written into the sample maps of one layer and only sounds which are meant to be heard together are spread across the layers. A round robin stays inside one sample map as well: entries of a map which overlap in key and velocity alternate on successive notes on the device, which is how it plays a round robin, and overlapping entries are read back as one (the device has no random selection, so random zones alternate too). A monophonic source is written with the mono mode of the patch.

The volume, panning and tuning of an oscillator are offsets on top of the values of its sample map entries, therefore the two are combined when reading instead of the oscillator replacing the sample map. When writing, the volume and panning of a group are stored on its oscillator and only the remainder in its sample map, so they survive a Quantum/Iridium round-trip - previously the oscillator was always written as 0 dB and Center. The volume, gain and panning of a layer are applied on top of its oscillators when reading. The importer of the device copies only the samples which the first layer names, so the samples of a second layer are named in a map of the first layer as well, in entries which never play.

A modulation of the filter cutoff by the modulation wheel, the pitch envelopes of the oscillators, a vibrato, a tremolo and a modulation of the filter cutoff by a low frequency oscillator are carried through the modulation matrix. Its 40 slots are filled from the first one in that order, so a preset shows its modulations at the top of its matrix page: the wheel uses the source *Wheel* on the destination *Filter1 Cutoff*, the pitch envelope of an oscillator its free envelope on *Osc1-3 Pitch*, the vibrato LFO 1 on the destination *Pitch* - which moves all three oscillators at once -, the tremolo LFO 2 on *VCA* and the filter modulation LFO 3 on *Filter1 Cutoff*; at most seven slots are written and the LFOs 4-6 never. When reading, each modulation is found by its source and destination in any slot. The device squares the amount of a pitch destination before it applies it and reaches 24 semitones with the full amount (Iridium MK2 firmware 4.0.6), so a pitch envelope and a vibrato are written with the square root of their share of that range - a vibrato of 50 cents takes an amount of 14.4 %. The amount of the filter modulation is not squared, its full amount moves the cutoff across the whole range of the filter, 11.25 octaves. The tremolo runs its oscillator unipolar with a negative amount, so it attenuates from the full level of the amplifier downwards, and its depth is scaled with the loudness law of the device, where the maximum depth of 96 dB is the swing down to silence. All three oscillators are written in the *Poly* mode, so that the modulations belong to the played note. The list of destinations grew with the firmware, so the index of a destination depends on the format version of the preset - the *VCA* is 107 up to version 13, 108 in version 14 and 117 in version 15 - and the device looks a destination up by its name. Destinations are written with their name and the index of the written version and read by their name, which finds the modulations of presets written by older firmware versions as well. A low frequency oscillator of a read preset which is synchronized to the tempo of the song is not converted, since a multi-sample does not carry a tempo; a phase which the device runs freely is not converted either. The device has no fade-out for a modulation, therefore the *Decay* of a written oscillator is off.

A monophonic source - one with a polyphony of 1 or one which is played legato - is written with the mono mode of the preset, and a preset in the mono mode is read with a polyphony of 1, played legato. A portamento is written as the glide of the preset: its time is the *Glide Rate*, which the device plays as a glide of the same length between any two notes, at most 2 seconds, in the *Legato* mode for a legato source and in the *Onset* mode otherwise. When the zones of a group which follow the keyboard share a key tracking other than 100 %, it becomes the key tracking of their oscillator.

Since the device has a field of its own for the bank, a source which carries its bank in front of its name is written with that bank removed from the preset name - the device shows it in the Bank field anyway and the display offers little room. The file name keeps the full name, so the files can still be told apart in a file browser. An explicit *Bank* from the destination options replaces the source's bank, which is then no longer written anywhere else, so in that case the preset name keeps it - but only as long as the qualified name fits into the name field, which holds 32 characters (the manual of the Iridium MK2 states the same limit for a name entered on the device). Everything beyond that is cut off, which removes exactly the part that tells the presets of one bank apart, so such a name is written without the bank of the source.

### Destination Options

* Re-sample to 16bit/44.1kHz: If enabled, samples will be resampled to 16bit and 44.1kHz. While the device can play higher resolutions as well it might impact the performance.
* Author: Written into the preset's Author field, which the device shows and can group presets by. When left empty, the creator from the source metadata is kept (e.g. the sound designer stored in a SoundFont).
* Bank: Written into the preset's Bank field. When left empty, the description from the source metadata is kept. Both the Author and the Bank only take as much text as the device shows completely: its *Load Patch* page shows the name, the bank and the author of the selected preset in a narrow column and leaves out every character which does not fit - e.g. of the bank 'Digital Collection Vintage' only 'Digital Collection Vinta' is visible. The font is proportional, so how many characters fit depends on the characters: on average 17 capital letters or 20 lower-case ones, but e.g. 11 of the letter 'm'. On the command line (QPATAuthor / QPATBank) a value which is too wide is reported, together with the part which the device would show, and nothing is converted.
* Prefix file names with an import number: Prefixes each written preset file with a 5-digit number (e.g. *05002-Name.qpat*), which mirrors the naming of the device's own preset export; on import the device assigns the preset to that number. The *First import number* is used for the first written preset and each further preset increases the number by one; the source presets are converted in alphabetical order.
* Maximum number of layers: A layer holds up to 3 multi-samples, one on each oscillator, and the groups of the source which do not fit into the layers of the option are merged into the last of them. Those groups sound at the same time, but entries which overlap in one sample map alternate on successive notes instead, therefore a warning names the preset, the samples which are merged and the number of layers which keeps them apart. With 2 layers a source with more than 3 groups is written as 2 layers with up to 6 multi-samples, which keeps the groups apart and gives the second set of them its own filter and amplitude envelope; with 3 or 4 layers a source with more than 6 groups is written with up to 9 or 12 multi-samples - 3 leaves the fourth layer of an MK2 free for a sound of your own. Only as many layers as the groups need are used. Two layers are stored the same way by every instrument of the family, so such a preset plays on a Quantum, an Iridium and an Iridium Core as well as on the MK2 generation; a preset with 3 or 4 layers uses the layout of the MK2 generation (format version 15, four stored layers of which the unused ones are switched off), which only the Iridium MK2, the Quantum MK2 and first-generation instruments upgraded with the MK2 hardware can play - the first generation holds two layers. Only groups which sound at the same time are put into a separate layer - the device cannot select a layer by velocity, so a velocity split stays inside the sample maps. The default is 2 layers, which every instrument of the family plays; 1 layer keeps every preset in a single layer, e.g. to stack it with sounds of your own on the device, at the price of the alternating groups. Verified on an Iridium MK2: a written 2-layer preset loads and its second layer carries its own filter and amplitude envelope. The device imports only the samples which the first layer names, so the samples of the later layers are named in the last sample map of the first layer as well, in entries which never play - verified on an Iridium MK2 (OS 4.0.6): a test preset whose second layer brings a sample of its own plays both layers after the import, while the same preset without the entries fails to load that sample. Verified on an Iridium MK2 (OS 4.0.6) as well: a written 4-layer preset with one sample pitch per layer plays all four pitches, and a 3-layer preset with its switched-off fourth layer plays its three.
* Shorten file names to the displayed preset name: Names the written file after the preset name which the device displays instead of the full name of the source. A preset of a bank otherwise carries its bank in the file name (e.g. *05000-Full Arco String - Arco Strings Lo.qpat*, 45 characters), which is more than the import screen of the device shows - measured on an Iridium MK2, its file list displays about 43 characters and cuts off the rest, exactly the end that tells the presets apart. With this option the example becomes *05000-Arco Strings Lo.qpat*, and the whole file name - including the import number prefix and the file ending - is kept within 40 characters. Disabled by default, since the full name is what tells the presets of different banks apart in a file browser on the computer.
* Options to write/update [WAV Chunk Information](#wav-chunk-information)

## Yamaha A3000, A4000 and A5000

The A-series has three models, the A3000, A4000 and A5000. The A3000 also had a major Version 2 revision that is often treated as a separate variant. All are 16-bit rackmount samplers that take up to 128 MB of RAM.

They are rack samplers from Yamaha and store their data in volumes, which contain the programs (folder PROG), the samples (SBNK, the parameters with which a sample plays its waves), the sample banks (SBAC) and the waves (SMPL, the audio of one channel). The A5000 writes the same files as the A4000. Hard disks have their own file system, which the DISK-Format command of the sampler writes and which is the only kind of disk the sampler saves to.

### Using it as the source format

The following sources are supported:

* Hard disk images (*.hds, *.hda, *.img) with all their partitions and volumes, e.g. the internal disk of an emulator of the sampler or the image of a SCSI disk.
* CD-ROM images (*.iso) of the A3000, A4000 and A5000 in ISO 9660 format with all their partitions and volumes, e.g. the factory CD-ROMs.
* Floppy disk images (*.img, *.ima) and folders with the files of a floppy disk (with the file YAMAHA.SYM). A volume which is distributed across several floppy disks is read as a whole if the images (or folders) of all disks are in the same folder: the further disks are read together with the first one, incl. the waves which are split across 2 disks.
* A3kDisky archives (*.a3k), which contain one volume.
* Folders which contain volumes, i.e. a folder with the sub-folders PROG, SBNK and SMPL, e.g. copied from a disk or a mounted CD-ROM (the names are read from the index files 0000). A single program file (in the PROG folder) can be selected as well.

A file which is damaged or missing is logged and only what needs it is left out, e.g. the zones which play a damaged wave.

Each program becomes a multi-sample with a zone for every assigned sample (the samples of a sample bank each get their own zone). The parameters which are enabled in a sample bank replace those of its samples, the program adds its offsets. If a volume does not contain any program, each sample bank becomes a multi-sample as well as all samples which are not part of a sample bank. The following parameters are converted:

* The key and velocity range of the sample, limited by the key and velocity limits which the program applies to it. The key range shift of the program moves the key range together with the original key.
* The original key, the coarse and the fine tuning (one step of the fine tuning is 1.2 cent) and the tuning offsets of the program. A sample with a fixed pitch is read without key tracking.
* The level (the amplitude is the square of level / 127), the filter gain (up to 12dB, also without a filter), the panning (random panning is read as centered) and the velocity sensitivity (at its maximum, the level follows the square of the velocity), incl. the offsets of the program.
* The start and end of the sample and the loop modes: loop (forward), loop until the key is released and then play to the end, reverse, one-shot and reverse one-shot. The sampler repeats everything from the start to the end if the loop starts before the start or ends after the end of the sample; it is read this way.
* The amplitude envelope: the rates are converted with the times measured with the firmware of the sampler. Every 8 steps of a rate halve the time: the attack reaches the full level in 19.5 x 2^(-rate / 8) seconds, the decay and the release fall by 60dB in 122.4 x 2^(-rate / 8) seconds. The sustain level is an amplitude of (level / 127)^2. The program can change the rates. With the attack mode *Hold* the full level is played immediately and held for the time of the attack, it is read as a hold time without an attack.
* The key scaling and the velocity sensitivity of the rates of all 3 envelopes. They are applied to the times for the middle of the key and velocity range of a sample (except for the velocity sensitivity of the attack, which is converted as such), which is why e.g. the high notes of a piano decay faster than the low ones.
* A stereo sample whose waves have different pitches, positions or loops becomes 2 zones, one for the left and one for the right wave.
* The pitch bend range and the alternate group (as an exclusive group), which the program can replace.
* The setting *Mono* and the portamento, which the program can switch on or off. The multi-sample becomes monophonic if all samples of the program are. The sampler always plays monophonic samples legato: the envelopes do not start again as long as another key is held. A portamento rate glides with 2434 x 2^(-rate / 16) semi-tones per second, it is read as the time for one octave. A portamento time takes 0.06 x time seconds. The portamento is also read if the samples are polyphonic, the sampler glides in both cases.
* The level and the transposition of the program. With a transposition of -12 a key plays the sound of the key one octave below, the key ranges are moved accordingly. The level is read like the level of a sample.
* The level and the filter scaling as the key tracking of the volume and of the cutoff. The key tracking is linear, therefore the values at both ends of the key range of a sample are used: a sample which contains a breakpoint in the middle of a large key range is only approximated.
* The key cross-fade (the sampler fades out over 5 keys next to the key range) and the velocity cross-fade (it fades out over as many velocities next to the velocity range as set). The key and velocity ranges are extended by the cross-fades.
* The change of the cutoff by the velocity (sensitivity x (velocity - 64) / 32 steps of the cutoff) and by the modulation wheel (range x wheel / 32 steps). The random modes are not converted. A controller with the type -/+offset does not change the cutoff before the wheel is moved, it is read with this cutoff and the change from the middle to the top of the wheel.
* The filter type (low-pass with 12, 18 or 24dB per octave, high-pass with 12 or 24dB per octave, band-pass and band-elimination; the peak and dip types are equalizers, they are not converted, neither are the types which combine 2 filters), cutoff and resonance, incl. the offsets of the program. 16 steps of the cutoff are about one octave, the corner frequency is 57Hz at the cutoff 0, about 900Hz at 64 and 16.5kHz at 112. The sampler limits the cutoff (also together with the envelope) to 102 (7kHz) with a 12dB and to 108 (11.6kHz) with an 18 or 24dB filter without resonance and to 112 with a high resonance; a higher cutoff is read as this limit.
* The pitch envelope: a level of 127 is the range of the envelope in semi-tones, the pitch moves linearly between the levels with a constant speed: a move over 127 levels takes 47.5 x 2^(-rate / 8) seconds with a range of 12 semi-tones and proportionally less with a smaller range.
* The filter envelope: a level is one step of the cutoff, a move over 127 levels takes 47.2 x 2^(-rate / 8) seconds.
* The LFO with its wave (saw, triangle, square, sample and hold), speed (0.0844Hz per step up to 63, 0.675Hz per step counted from 64 for 64-127), delay, key sync and the depth of the pitch (4.72 cent per step), amplitude and cutoff modulation. The modulation wheel can add to the depths (range x wheel / 32 steps), e.g. for a vibrato. The amplitude and cutoff modulation of the sampler only lower the level and the cutoff, half of their range is used as the depth.

The envelopes of the sampler have bipolar levels, those of the converted envelopes are unipolar. A filter envelope with positive and negative levels is converted with a lower cutoff and raised levels, which reaches the same cutoffs. For the pitch envelope, a level with the opposite sign of the largest one is converted as 0. The changes of the resonance and of the levels of the pitch and filter envelope by the velocity, the other controllers, the sample EQ, the outputs and the effects of the program are not converted. The volumes of the A3000 are read as well, with the parameter laws (e.g. the envelope times) which were measured with the A4000.

### Using it as the destination format

Each multi-sample becomes a volume, named like the multi-sample, with one program (001) which plays one sample for each zone. A library becomes one volume with a program for each multi-sample; since a volume holds up to 128 programs, larger libraries are split into several volumes. Program names have up to 8, volume and sample names up to 16 characters.

A disk image is only as large as its content plus some free space for changes on the sampler (1MB and 1/16 of the size). A disk holds up to 1GB and 5009 files, i.e. about 2500 mono samples with their waves. A library which needs more is written into several images (e.g. *MyLibrary.hds* and *MyLibrary 2.hds*). A single program which does not fit on a disk is left out, which is logged.

The samples are written with 16 bit and their own sample rate, sample rates above 48kHz are reduced to 48kHz. Stereo zones become stereo samples with a left and a right wave. Zones which play the same audio with the same loop share their waves, also between the programs of a volume. Like the sampler does, the 8 frames which follow the end of a loop are filled with the continuation of the loop and 4 frames are added at the end of each wave, which the sampler does not play.

* The sampler only loops forwards. Alternating and backwards loops are written as forward loops, which is logged.
* The level of a sample only lowers the amplitude. Zones with a positive gain are raised with the filter gain by up to 12dB. If a zone needs more, all zones of the program are lowered to keep their balance.
* The key tracking of the volume and of the cutoff is written as the level and filter scaling between both ends of the key range of a sample.
* Monophonic multi-samples are written with the setting *Mono* and the portamento time as a portamento rate (*fingered*, i.e. only legato notes glide). Polyphonic samples with a portamento always glide on the sampler.
* The velocity tracking of the envelope times is written as the velocity sensitivity of the attack rate, the velocity does not change the decay and the release on the sampler.
* A hold time without an attack is written with the attack mode *Hold*, otherwise the hold time is added to the decay.
* The key cross-fade has a fixed width of 5 keys on the sampler and can only be switched on for both ends of a sample. It is written if a zone has a cross-fade at each end which is not an end of the keyboard; its middle matches the one of the zone.
* Low-pass filters with 1 or 2 poles are written with 12dB, with 3 poles with 18dB and with 4 poles with 24dB per octave, high-pass filters with 12 or 24dB per octave. The filters of the sampler do not open completely: low-pass and band-rejection filters which stay above 16kHz and high-pass filters which stay below 40Hz (incl. their envelope and LFO) are therefore written as bypass.

#### Destination Options

* Output: a hard disk image (*.hds) with all volumes, which the A4000/A5000 (or an emulator of it) mounts as a SCSI disk, or the folders of the volumes (PROG, SBNK, SMPL, ...), which a disk emulator or an emulator of the sampler turns into a disk. Characters and names which are not possible as file names (on any operating system) are escaped as %XX. On the command line: `ASeriesOutputFormat=image` or `ASeriesOutputFormat=folder`.
* Sample output: the samples are sent to the stereo output (no effect) or to effect 1 of the program, so that an effect which is selected on the EfSetupA page (PLAY - F4 EFFECT) is applied right away. On the command line: `ASeriesSampleOutput=stereo` or `ASeriesSampleOutput=effect1`.

## Yamaha EX5, EX5R and EX7

These synthesizers (1998) contain a sampler. The EX5R is the rack version of the EX5, the EX7 a smaller version; all of them use the same files. A *sample* is the audio, a *wave* maps samples to the keyboard and a *voice* plays up to 4 waves, each with its own envelopes, filters and LFOs. A drum voice plays one sample on each key.

### Using it as the source format

The following files are supported:

* S1M: waves and samples.
* S1V (voices) and S1Y (all synthesizer data): these files do not contain samples, they need the matching S1M file in the same folder. This is the one with the same name. If there is none, the samples are searched in all S1M files of the folder which are not named like another S1V or S1Y file.
* S1A: contains all of the above.

Each voice which plays samples becomes a multi-sample with a group for each wave. Each wave which is not played by a voice becomes a multi-sample as well. All samples which are neither used by a wave nor by a voice are collected in one further multi-sample with one sample on each key.

Only the sounds which are stored in the files can be converted. The waves in the internal memory of the device and the synthesized elements (AN: virtual analog, VL: physical modelling) are left out. A voice which only consists of them is ignored, otherwise a note is logged that the voice is incomplete.

The laws of the parameters were read from the firmware of the EX5R. The following parameters are converted:

* The samples in all 4 formats (16-bit, 12-bit, 8-bit and compressed) with their loops incl. the tuning of the loop, reversed samples and loops which play to the end of the sample when the key is released. The sample rate is always 44.1kHz. The device only plays the first 2 layers of a wave which match the key and the velocity; layers which are never played are left out.
* The key and velocity ranges of the wave and of the element, incl. the cross-fades of the element, the original key, the coarse and fine tuning, the detuning (it is a constant frequency, the value for the middle of the key range is used), the pitch key scaling and the pitch bend range. Voices which are not polyphonic become monophonic.
* The volume of the voice, the element and the layer, the level scaling (as a linear key tracking between both ends of the key range of a zone) and the output level of the filter. The velocity sensitivity is matched at the velocity 64, since the device has a steeper curve.
* The panning (random panning and panning by the key are read as centered) and the alternate group (as an exclusive group).
* The amplitude envelope: the 3 decays are combined to one which needs the same time to fall by 24dB, or to the sustain level if it is higher, the 2 releases to one. The key scaling and the velocity sensitivity are applied to the times for the middle of the key and velocity range of a zone.
* The filter: the device has 2 filters for each element. If they are in series and have the same type and cutoff, their poles are added, otherwise only the one which is more audible is converted. The device limits the cutoff depending on the resonance, therefore a filter without resonance does not open completely (7.6kHz for a low-pass with 24dB per octave). The cutoff scaling is converted to a linear key tracking.
* The filter and the pitch envelope with their levels, times and depths. The times are the ones which the firmware calculates, they were not compared with a recording.
* LFO 1 with its wave, speed and the depths of the pitch, amplitude and cutoff modulation. The delay and the fade-in are not converted since their units are not known.
* The keys of a drum voice which ignore the release of the key are read as one-shot.

LFO 2, the static filter (equalizer), the controllers, the portamento, the effects, the performances of S1Y and S1A files, the patterns and songs as well as disk images are not converted.

### Using it as the destination format

Each multi-sample becomes a voice. A preset or a library is written as 2 files with the same name: an S1M file with the waves and samples and an S1V file with the voices. Since the disks of the device only know short names, the file names have up to 8 characters, e.g. *GRAND_PI.S1M* and *GRAND_PI.S1V*. The names of voices have up to 12, the ones of waves and samples up to 8 characters.

**Loading an S1V file replaces all 256 voices of the device**, the voices which are not used contain the initialized voice. Save your own voices first. First load the S1M file, then the S1V file.

**The files were not tested with a device**, only by reading them again and by comparing their structure with files of the device.

The files contain up to 256 voices with together 1024 elements, waves, layers and samples each and 64MB of samples, the largest memory extension of the device. A library which needs more is written into several pairs of files (e.g. *MYLIB* and *MYLIB2*). A single voice which does not fit is left out, which is logged. The device has 1MB of memory without an extension.

The samples are written with 16 bit. The device plays all samples with 44.1kHz, other sample rates up to 48kHz are matched by the tuning, higher ones are reduced to 48kHz. Only the played part of a sample is stored. Stereo zones become 2 samples, which are panned to the left and right. Zones which play the same audio with the same loop share their samples, also between the voices.

If all zones have only one key, e.g. a drum kit, a drum voice is created (with up to 128 mono zones, a stereo zone needs 2 of them). Each key has its own envelopes, filter and LFO, and one-shots ignore the release of the key. All other multi-samples become a normal voice, which has more restrictions:

* A voice has 4 elements and each of them has only one set of envelopes, filter and LFO. If the zones have more than 4 different ones, the most similar ones are combined, which is logged.
* Each element plays up to 2 samples at once, i.e. 8 mono or 4 stereo zones can be played by one key and velocity. Further zones are left out, which is logged.
* All zones of an element have the same cross-fade. The cross-fades of up to 4 velocity layers are therefore possible but not the ones between many zones next to each other. If there are too many, the zones are split in the middle of the cross-fades, first the ones of the keys and then the ones of the velocities, which is logged. This is always the case for drum voices.
* A key tracking of the pitch which is neither 0 nor 100% is written as 50, 20, 10 or 5%. It needs its own element as well and is otherwise written as 0 or 100%.
* One-shots play for the duration of the longest one after the key was released.

The following applies to both types of voices:

* The device only loops forwards. Alternating and backwards loops are written as forward loops, which is logged.
* The device can only lower the level. If a zone has a positive gain, all zones of the voice are lowered to keep their balance.
* It cannot alternate between samples (round-robin), only the first one is written, which is logged.
* Low-pass filters are written with 6, 12, 18 or 24dB, high-pass filters with 12 or 24dB per octave. The filters of the device do not open completely, e.g. only up to 7.6kHz for a low-pass filter with 24dB per octave without resonance. Low-pass and band-rejection filters which stay above 12kHz and high-pass filters which stay below 40Hz (incl. their envelope and LFO) are therefore written without a filter, lower ones are limited to the maximum. The lowest cutoff of a drum voice is 224Hz.
* One step of the velocity sensitivity of the cutoff is 833 cent, the cutoff matches at the velocity 64.
* All modulations by the LFO share its waveform and speed (0.17 to 41.9Hz). The delay and the fade-in of the LFO, the portamento and the modulation wheel are not written since their encoding is not known.
* The voices do not use any effect.

## Yamaha SU700

The SU700 is a loop and phrase sampler with a sequencer. A song has up to 40 tracks (8 LOOP, 16 COMPOSED LOOP and 16 FREE tracks), each of them plays one sample. There are no key ranges, velocity layers or original keys.

**It is not tested with files of a real device yet.** Please report if it works or does not work with yours.

### Using it as the source format

The following sources are supported:

* Folders with the files of a floppy disk or of a volume of a hard disk: *SONGCONT.DAT* (the list of the songs), the songs (*.SSQ) and the samples (*.SSP). The files can also be in the sub-folders SUSQ and SUSP like on a hard disk. A single song or sample can be selected as well.
* Floppy disk images (*.img, *.ima).
* Hard disk images (*.hds, *.hda, *.img, *.iso) with all their partitions and volumes. They have the same file system as the ones of the A-series.

Each song becomes a kit: the samples of its tracks are on successive keys starting with C1, in the order LOOP 1-8, COMPOSED LOOP 1-16 and FREE 1-16. All samples of a volume which are not used by a song become a further kit. The following parameters are converted, the settings are the ones of the first used scene of the song:

* The samples (mono or stereo, 8 or 16 bit) with their start and end. The samples of the LOOP tracks are looped from the start to the end.
* The level (the amplitude is the square of level / 127), the panning and the pitch (20 cent for each step). If a track changes its pitch with the tempo, the sample is tuned to the tempo of the song.
* The attack and the release.
* The filter (low-pass, band-pass, high-pass and band-elimination, 24dB per octave) with its cutoff and resonance. A low-pass which is completely open is not converted.
* The LFO with its wave, speed and the depths of the pitch, amplitude and cutoff modulation.

The sequences, the grooves, the equalizer, the effects and the outputs are not converted, muted tracks are converted like all others. Songs which are divided across several floppy disks are not supported.

## Yamaha YSFC

This format is used in many Yamaha Workstation. While the format is the same, the content is different.

### Using it as the source format

The following file formats are supported as a source:

* Motif XS: X0A, X0W
* Motif XF: X3A, X3W
* MOXF: X6A, X6W
* Montage: X7A, X7L, X7U
* MODX/MODX+: X8A, X8L, X8U
* Montage M: Y2U, Y2L

The wave files in professional Yamaha libraries are often compressed. Such files are not supported. Furthermore, only self-contained libraries (= libraries which do not reference samples in other libraries) are supported.

So far, reading of Performances is only supported for some formats. This means that for all other formats only the basic multi-sample data is converted (no filter and envelopes data is converted).

| Format                                          | Performance Data |
| :---------------------------------------------- | :--------------- |
| Motif XS: X0A, X0W                              |                  |
| Motif XF: X3A, X3W                              |                  |
| MOXF: X6A, X6W                                  |                  |
| Montage: X7A, X7L, X7U with Performance Data    | Yes              |
| MODX/MODX+: X8A, X8L, X8U with Performance Data | Yes              |
| Montage M: Y2U, Y2L                             |                  |

The Element LFO is converted to the pitch, amplitude and filter cutoff LFOs (wave form, speed incl. the extended speed of MODX 1.10+/Montage 2.50+, key on reset and the 3 modulation depths). Since the values are not documented, they were measured on a MODX+; the filter depth is an estimate. The delay and fade-in times are not converted.

The Part LFO is converted as well if one of its 3 boxes targets Element Level, Element Pitch or Element Filter Cutoff (wave form, speed, phase, key on reset and the box depths scaled by the depth ratio of each element). It has priority over the Element LFO. A control box with the modulation wheel as the source and 'P.LFO Depth 1-3' as the destination is converted to a modulation wheel controlled depth, which reaches the maximum with the wheel fully up. When writing, the Part LFO is used with the 3 boxes Element Level, Element Pitch and Element Filter Cutoff and a control box is added for each box whose depth is raised by the modulation wheel; the Element LFO is only written if the rate is above the range of the Part LFO (about 12 Hz) and the modulation wheel is not used. The wave form, speed and key sync of the first active modulator are used since a part has only one LFO. The level and cutoff depths of the Part LFO are not measured exactly and assume the same curve as the pitch depth.

### Source Options

* Create multi-samples for: 
  * Waveforms: this reads only the raw-multi-sample(s) without additional Performance information. Use this option if the Performances do not reference all multi-samples in the library/user-bank.
  * Performances: Only supported for Montage and MODX/MODX+ files and when Performance data is present in the file. This sill create one multi-sample source for each Performance.

### Using it as the destination format

Currently, the user and library formats of the Montage (not Montage M!) and MODX/MODX+ are available as the destination format. The backup formats X7A and X8A are supported only as a source. The structure is as follows (bottom-up):

* A key-group references several samples which form a multi-sample setup (key-/velocity ranges)
* An element references 1 key-group (adds synthesis parameters)
* A part can contain up to 8 elements (this forms already a complex setup with layers and ranges)
* A performance can contain up to 16 parts (e.g. to perform a song by muting, soloing parts via scenes)
* A library contains several performances

**Destination Type: Preset or Preset Library**

When creating presets or libraries as the destination type, each multi-sample source creates one performance with one active part. Each group of the the multi-sample source is assigned to 1 element for which 1 key-group is created as well which contains the samples. If there are more groups than elements, the remaining groups are all added to the last element. If there are no groups all samples will be assigned to key-group/element one.

Note: There are no checks that the created libraries stay in the boundaries of the workstation specifications (e.g. the number of the maximum allowed samples or the required memory size)!

**Destination Type: Performance or Performance Library**

When creating (ConvertWithMoss) performances as the destination type, each performance source creates one (Yamaha) performance with one active part for each multi-sample (instrument) of the source. Since the parts 9-16 can only be addressed externally and even worse they have a fixed MIDI channel only the parts 1-8 are used.
MIDI channels of the instrument sources are mapped to scenes. Scene 1 represents first MIDI channel of the instrument sources, Scene 2 the second and so on until Scene 8. Each instrument source is assigned to 1 part. The keyboard is enabled for the scene with the respective MIDI channel. If the MIDI channel is set to OMNI it is active for all scenes.

If there are more than 8 instruments sources the following strategy is applied to reduce them to a maximum of 8:

1. All instrument sources are grouped by their MIDI channel. If there are more than 8 different MIDI channels, the highest of them are removed since they couldn't be mapped to scenes anyway.
2. If there are still more than 8 instrument sources, 2 instrument sources with the same MIDI channel and (if possible) the same key-range are aggregated into 1 instrument. Such aggregations are repeated until there are no more than 8 instrument sources.
3. Each of the up to 8 instrument sources is finally mapped to 1 performance part.

Other mappings are identical to creating presets/libraries.

### Destination Options

* File Format: Chooses the output format which is created.
* Create only Waveforms: No Performances will be written. Only Waveform data.
