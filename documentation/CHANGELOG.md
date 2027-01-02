# Changes

## 23.0.0 (work-in-progress)

* New: The previously standalone application ProjectConverter is integrated: projects can be converted between Cockos Reaper, Bitwig Studio, DAWproject, the 1010music Bento and blackbox and the Akai MPC 3. The buttons 'Multi-Samples' and 'Projects' switch between the two kinds of conversions. Each one has its own source, destination and formats. The last used one is selected again after a restart. All projects of a folder and its sub-folders can be converted at once. If there is an error in one of them, the next one is converted. The failed ones are listed at the end. 'Analyse' reads the projects and shows what is not supported without writing them. Projects can be converted from the command line with the option '-t project', e.g. '-s reaper -d dawproject -t project'. Existing projects are never overwritten, a number is added to the name instead. The automation of the enabled state (mute) of sends is converted between DAWproject and Reaper. Projects of the Akai MPC 3 (*.xpj) can be read and written: sequences, songs (only reading), the clip matrix, locators, mixer settings, notes and audio tracks. The arrangement becomes a sequence and the scenes become the rows of the clip matrix. Written projects require MPC 3.10 or later. The multi-samples and drum kits of the tracks are converted between the 1010music Bento and blackbox, the Akai MPC 3 and Reaper (ReaSamplOmatic5000), including their samples. Before, only the notes of these tracks were converted. Presets of the 1010music blackbox can be read and written as projects: sequences, song scenes, clips, multi-samples and drum sounds. Written presets require firmware 3.0. The 16 pads are distributed evenly to the tracks, the log lists the sounds for which no pad is left. A project is never overwritten with its own conversion, a number is added to the name instead. Canceling a conversion also stops in the middle of a large audio file. Incomplete projects are deleted and an already existing DAWproject file is kept. Reaper to DAWproject: The length and sample rate of WAV files which contain another chunk before the format (e.g. written by Cubase) were wrong, since they were detected as MP3.
* New: The new source format 'All' reads the files of all supported formats at once, e.g. to convert a folder which contains files of different formats. It replaces 'ISO/IMG file' (on the command line use `-s all` instead of `-s iso`). If several formats use the same file ending (e.g. *.img, *.iso, *.hfe, *.xml, *.pgm or *.kit), the format is identified by the content of the file. This includes the disk images of the Akai MPC60 and S900/S950, Casio FZ, E-mu Emax, Emulator and Emulator II, Ensoniq Mirage, Fairlight CMI IIx and Yamaha SU700, which could not be read with 'ISO/IMG file'. The settings of each format are the ones of its own source tab. The files on plain CD-ROM images (ISO 9660) are read, e.g. CD-ROMs with SoundFonts or MPC2000 programs. Before, they were rejected with the message 'Plain ISO 9660 disk format'. Folders with sample files (e.g. WAV) can be converted as well, if they are not related to a file of one of the formats (e.g. SFZ). The option is off by default.
* New: The setting 'Sort files into category folders' (`-cf` on the command line) stores the created files in folders which are named by their category, e.g. 'Piano'. It works with all source formats.
* New: Added the processing option 'Alternating to forward loops' (`-Zu` on the command line). Alternating loops, e.g. of the Roland S-50 series, are converted to forward loops which sound the same by adding the backwards played part to the sample. Before, destinations which only support forward loops played such a loop only in forward direction.
* New: Added support for presets of Bitwig Studio (*.bwpreset) which contain a Sampler or a Drum Machine. Reading and writing includes the amplitude envelope with its curves, the filter and the envelopes for the pitch and the filter cutoff (ADSR modulators), which are not part of the Bitwig Multisample format. Presets of all versions of Bitwig Studio can be read. Written presets contain the samples and require Bitwig Studio 6.1 or newer. The presets of the packages from the Bitwig website are encrypted and cannot be read.
* New: Added support for projects of Bitwig Studio (*.bwproject), which can be read (tested with version 1.1 and 3.2 to 6.2) and written (requires 6.1): tracks, groups, effect tracks, sends, arranger and launcher clips, markers, note and audio expressions VST 2, VST 3 and CLAP plug-ins with their states, EQ+, Compressor, Gate, Peak Limiter, HW Instrument and HW FX and the automation of the mixer, plug-ins, these devices, tempo, time signature and MIDI. The Sampler and Drum Machine are converted from and to multi-samples.
* New: The log shows with which version a project was written (the file version for Bento and blackbox), also for Bitwig presets.
* New: Added support for reading floppy disk images of the Korg DSS-1 and DSM-1 (*.img, *.dsk, *.dss, *.hfe), also if they were created with CopyQM, and the files of an upgraded DSS-1 (*.DS1, *.DMS). Each program becomes a multi-sample with the sounds of both oscillators incl. loops, tuning, velocity switch, oscillator sync, filter, envelopes, auto bend, vibrato and filter LFO. The combinations of the DSM-1 (layers and splits of up to 4 programs) are converted as well. The times of the envelopes and the settings of the LFOs are based on the firmware of the devices. The cutoff frequencies as well as the speed of the auto bend and the vibrato of the DSM-1 are only approximated.
* New: Added support for programs of the Akai MPC5000, which can be read and written: drum programs (*.50s) and keygroup programs (*.50k) incl. velocity, cycle and random zone play, mute groups, simultaneously played pads, the amplitude envelope, the low-pass filter with its envelope and the LFO. The times of the envelopes and the speed of the LFO are estimated. Other filter types are not supported since no example files are available. Written programs were tested with the MPC 3 software but not on a device.
* Improved: The command line returns an exit code: 0 if there was no error, 1 if at least one file could not be converted and 2 if the arguments are wrong. Before, it was 0 in nearly all cases. Please check scripts which rely on it.
* Improved: Conversions are faster. The processing options (e.g. re-sampling, normalizing and trimming) use all cores of the processor and converting the sample frequency needs less time, e.g. for the Yamaha YSFC format. Formats which need to convert the samples (e.g. Kontakt, SoundFont 2 and the 1010music formats) do not create temporary files anymore.
* Improved: The check if a WAV file can be used only reads its header, which is much faster if the samples are stored on a slow drive.
* Improved: More names are recognized when detecting the category of a multi-sample: e.g. CP-70, RD-1000, Rhod, Wurli and PF (Piano), Glock, Kilimba and Vibe (Chromatic Percussion), DW-8000, Oberh and PolySix (Synth), Calliope, Shaku and Zamfir (Pipe), B-3 and BX-3 (Organ), Simmons (Drum), Tambor (Percussion), BigBand (Ensemble), Reeds and W.W. (Winds) as well as S.E. (FX).
* Fixed: DAWproject to Bento, blackbox and Akai MPC 3: The tracks in groups of DAWproject files which were exported from Bitwig Studio were missing.
* Fixed: Samples with very short loops, e.g. single-cycle waveforms, were out of tune if their sample frequency was converted, e.g. by more than a semitone for a loop of 8 samples. Such loops are now repeated, which keeps the pitch within 1 cent.
* Fixed: 12-bit samples (e.g. of the Roland S-50 series) which were normalized or trimmed by the processing had a wrong block size in the header of their WAV files, which other applications might not be able to read.
* 1010music bento
  * New: Projects: External tracks are converted from and to the Bitwig device HW Instrument and the Reaper plug-in ReaInsert, incl. the MIDI channel and the input gain. The original ports are listed in the log since they have different names in each application. Before, a multi-sample track without a patch was created.
  * New: The kits of one-shot tracks are read as drum kits, each pad is mapped to its MIDI note (36 to 51).
  * New: Projects and patches of firmware 1.6 (version 3) can be read.
  * Improved: The multi-samples of a project are named after their tracks, e.g. 'Buzzard' and 'Grit Bass' instead of 'MOSS' and 'MOSS (2)'.
  * Fixed: The samples were not found on macOS and Linux ('The sample file does not exist or cannot be accessed').
  * Fixed: The pitch setting of a multi-sample was ignored.
  * Fixed: Written multi-samples were about 11 dB too loud and did not react to the velocity. The influence of the velocity on the level is now written to the matching setting (velamount) instead of the modulation matrix.
  * Fixed: The influence of the velocity on the level was ignored when reading, e.g. 80% of the factory patch '10 Grand' and 0% of most others. All of them were converted with the full influence.
  * Fixed: The times of the envelope were wrong, e.g. a release of 28% was read as 1.8 seconds but the sound is nearly silent after half a second. They were measured on a Bento and now also contain the curves.
  * Fixed: If one track of a project had no samples, none of its multi-samples was converted.
* 1010music blackbox
  * Fixed: The influence of the velocity on the level was written much too strong (the velocity 64 was 34 dB quieter than 127 instead of 12 dB) and high velocities were too loud. It is now converted as measured on a blackbox.
  * Fixed: The times of the envelope were wrong, see 1010music bento. They were measured on a blackbox and are identical.
  * Fixed: If a preset contains several multi-samples, each of them contained the samples of all multi-samples.
  * Fixed: Pads whose level does not depend on the velocity were read with the full influence. The influence of the pads of a kit was ignored.
  * Fixed: Pads of a kit which react to the velocity were read about 5 dB too quiet (with the default setting of the blackbox).
  * Fixed: The samples were not found on macOS and Linux ('Sample file does not exist').
* Akai AKP/AKM (S5000/S6000/Z4/Z8/MPC4000)
  * New: Programs which were written by a Z4, Z8 or MPC4000 are read from their Z4/Z8/MPC4000 settings. Before, only the S5000/S6000 settings were used which these files contain as well. This adds all 128 key-groups of a drum program (before 99), the level of the key-groups (e.g. the hi-hats of the factory program 'Ambience Set' were 28.9 dB too loud), the filter types OFF, 4-pole low-pass with resonance and all 6-pole filters as well as the modulation of the cutoff by the modulation wheel. Only the first active filter of the type TRIPLE is converted, which is logged.
  * New: The log shows if a drum program was written by a MPC4000.
  * New: The influence of the velocity on the filter cutoff is read and written.
  * Fixed: The level of the zones was read and written much too weak, e.g. -20 as -1.2 dB instead of -8.3 dB. The full range is about -41 to +41 dB and not -6 to +6 dB.
  * Fixed: The influence of the velocity on the attack was read and written with the wrong direction. Positive values shorten the attack of notes which are played harder.
  * Fixed: Many sounds were too dark since the filter cutoff was converted with a wrong scale, e.g. 50 as 141 Hz instead of 393 Hz. The cutoff, the resonance and the depth of the filter envelope (it was twice as strong) are now converted as measured on a Z4.
  * Fixed: The sustain and the velocity sensitivity were converted linearly instead of in dB: many sounds were sustained too loudly (e.g. 80 as -2 dB instead of -8 dB) and nearly did not react to the velocity. Both are now converted as measured on a Z4.
  * Fixed: The times of the envelopes are now converted as measured on a Z4. The decay and release of the amplitude fall exponentially and are longer than before.
  * Fixed: The depth of the envelope for the pitch was 5 times too strong, the one of the LFOs for the pitch and the volume too weak.
* Akai MPC / Force
  * Fixed: The velocity sensitivity of MPC 3 programs, tracks and projects (XPM in JSON format, XTY, XTD, XPJ) was neither read nor written, the full sensitivity was always used.
* Cockos Reaper
  * New: Tracks with ReaSamplOmatic5000 plug-ins can be read from projects, track templates and FX chains and written. A preset is written as a track template, libraries and performances as a project with one track for each multi-sample.
* Sample files
  * New: MP3 samples are supported as a source, also if they are stored inside of a WAV file. The option is off by default.
* TAL Sampler
  * New: Added support for the presets of TAL Sampler 5 (file version 14): round robin (sequential and random), the amplitude envelope, delay, velocity tracking and filter of each sample and overlapping samples in a layer are read and written.
  * New: The destination option 'File Version' (`TALSamplerFileVersion` on the command line) selects if the presets are written for TAL Sampler 4 (12) or TAL Sampler 5 (14, the default).
  * Fixed: The number of voices of TAL Sampler 5 presets was wrong, e.g. 8 voices were read as 4, since it supports 24 instead of 12 voices.
  * Fixed: Muted samples of TAL Sampler 5 presets were converted as well.
  * Fixed: Samples were written to the same layer if the key and velocity range of one of them completely encloses the other one, e.g. a sample on all keys and one on a single key. TAL Sampler 4 does not support overlapping samples in a layer.
* Waldorf Quantum/Iridium
  * Fixed: The source options were shared with the Korg wavestate/modwave. They are now stored separately, please set them again if you changed them.
* Yamaha A3000/A4000/A5000 (thanks to bendecaf)
  * Fixed: Samples which do not start at the beginning of their wave were read with an end which is too early and could lose their loop, e.g. 'OberBrass2b054*S' on the CD-ROM PSLCD-101. When writing, their end was too late.
  * Fixed: The play range and the loop in the header of written waves were wrong.
  * Fixed: All written samples were marked as used by program 001 instead of the program which plays them.

## 22.2.0

* New: Added support for reading the files of the Yamaha EX5, EX5R and EX7 synthesizers: samples (*.s1m), voices (*.s1v), all synthesizer data (*.s1y) and the full memory (*.s1a). Voices which play own samples are converted incl. drum kits, envelopes, filters and LFO, as well as the waves and samples which are not used by a voice. The files with the voices need the matching S1M file in the same folder.
* New: Added support for writing the Yamaha EX5, EX5R and EX7. Each multi-sample becomes a voice, a library is written as one pair of files with up to 256 voices: samples (*.s1m) and voices (*.s1v). Multi-samples whose zones have only one key each become drum voices. The restrictions of the device are logged, e.g. if there are more than 4 different envelopes or filters in a voice. The files were not tested with a device.
* New: Added support for reading songs and samples of the Yamaha SU700 (*.ssq, *.ssp with the file SONGCONT.DAT), from folders as well as floppy and hard disk images. Each song becomes a kit with the samples of its tracks. This is not tested with files of a real device yet, please report if it works with yours.
* Improved: More names are recognized when detecting the category of a multi-sample: Arabic and Samba (World), Anklung, Crotale, Timp and several Latin instruments, e.g. Caxixi, Pandeiro and Zabumba (Percussion) as well as single-cycle waveforms (Synth), which were detected as Vocal ('Sing') before.
* Fixed: The destination (or source) area got wider when clicking on a drop-down list in a wide window, e.g. 'Output' of the Yamaha A3000/A4000/A5000. Both areas now always have the same width.
* Fixed: The change of the filter cutoff by the velocity had different units: when converting from SoundFont 1/2, DLS and Emulator II to formats like SFZ and Kurzweil it was 4 times too strong, in the other direction too weak.
* Akai MPC / Force (checked against the format documentation of the inMusic MPC SDK)
  * New: MPC 3 programs (XPM in JSON format, MPC 3.11 or later) of type drum are read, each pad becomes a zone on the MIDI note of the pad note map, including its trigger mode (e.g. one-shot) and whether its layers are cycled or chosen randomly. Other program types (plugin, MIDI, CV, audio) are reported as unsupported.
  * New: Drum tracks are read from track files (*.xtd) and projects (*.xpj), also as the instruments of a performance.
  * New: Uncompressed MPC 3 files (XPM, XTY, XPJ) are read as well, the MPC itself also loads them.
  * New: The mute groups are read and written (XPM, XTY, XPJ, XTD read only), e.g. a closed hi-hat which stops the open one.
  * Fixed: The tuning of layers in written XTY/XPJ files was cut off at 36 semitones up and down. The exceeding semitones are now stored in the root note, also in written XPM files, which contained values outside of the range of the MPC.
  * Fixed: The root note of a layer which uses the root note of its sample (0) was read 1 semitone too low, the root note in the sample list is the MIDI note (e.g. 60), only the one of a layer is stored 1 higher. Written XTY/XPJ files stored the root note of the sample list 1 higher as well.
  * Fixed: The samples of MPC 3 programs (since program version 6) and of track files (since track version 6) are listed in the program, they were only looked up in the sample list of the file. The layers are matched to the sample list by the file path, the name is only a fallback.
  * Fixed: The played region of a layer is read from its slice information, the MPC ignores the sample start/end of the layer.
  * Fixed: Only the first 'numKeygroups' instruments of a key-group program are read.
  * Fixed: Keygroups of MPC 3 files (XTY, XPJ) which ignore the base note were read with key tracking, they always play at their own pitch.
  * Fixed: The trigger mode (one-shot, note-off) and the cycle/random setting of the layers of MPC 3 files (XTY, XPJ) were not read.
  * Fixed: Some written XPJ projects could not be opened in MPC 3.11 (no error message was shown), depending on how their data happened to be compressed.
  * Fixed: Round robin, random and release-triggered zones were written to XTY/XPJ files as normal layers, all of them played at once. They are now stored as cycled, random and note-off keygroups.
  * Fixed: No error was shown if a multi-sample needs more than the 128 keygroups of a XTY/XPJ track, the other keygroups were silently left out.
  * Fixed: Written XTY layers ignored the start and end of the zone and always played the full sample.
  * Fixed: The end of the played region of written XTY/XPJ layers is set to the sample length if the zone has no end and the pitch of a layer is stored consistent with its coarse and fine tuning. Written projects list the samples of each track in its program as well.
  * Fixed: Legacy XML programs (XPM) are recognized by their first character '<' and the program type is matched case-insensitively ('Clip' programs are read as drum programs).
  * Fixed: The order of cycled layers in legacy XML programs (XPM) was not read, e.g. all layers of a keygroup played at once in a written SFZ.
  * Fixed: Written legacy XML programs (XPM) are indented by 2 spaces, the MPC reads the program name from a line which starts with exactly 4 spaces.
* Fairlight CMI
  * Improved: Zones of written Series III voices which only differ in their key range share one sub-voice, which saves memory on the device (thanks to PythonBlue).
  * Fixed: Written Series III voices did not load correctly in QasarBeach: the first sub-voice could not be read, sub-voices were out of tune and sample loops did not work. The files are now also written with the same version number as the original voices (thanks to PythonBlue).
* GigaStudio/GigaSampler
  * Fixed: Mono samples which share keys with stereo samples are written as stereo samples since GigaStudio does not support mixing them.
* ISLA S2400
  * Fixed: Kits which were saved on the device could not be read, 'Sample file does not exist' was shown for all pads followed by 'The ISLA S2400 kit ... does not contain any tracks'.
* Korg KMP
  * Fixed: A centered mono sample was only written to the KMP file of the right channel if it was the first one and all others were panned hard left or right.
* NI Kontakt
  * New: The portamento is read and written as a Glide modulator (not supported by Kontakt 1).
  * New: The modulation of the attack of the volume envelope by the velocity is read and written (not supported by Kontakt 1).
  * Fixed: Monophonic multi-samples with layers (or separate zones for the left and right side) were written with a polyphony of 1, so only one of the layers was heard. They now get one voice for each layer.
* NI Maschine
  * New: Maschine 2/3 groups (*.mxgrp) can be read. A group is converted into one drum kit with the pads on the MIDI notes 36 to 51, incl. the volume, panning and choke group of the pads. Pads which do not contain a Sampler (e.g. plugins and drum synths) are ignored. Before, only the first pad was converted if the ending of such a file was changed to *.mxsnd.
  * Improved: Samples of libraries are looked up with their full path relative to the folder of the library, e.g. 'Samples/Drums/Kick', before searching only for their file name.
  * Fixed: In rare cases the data of a preset was split at a wrong position if the length of a sample path looked like the start of the next parameter.
* Roland MC-707/MC-101
  * Fixed: The wave gain of the partials of a tone (-18 to +12 dB) was not read, so tones which use it were converted too loud or too quiet.
  * Fixed: The gain of the zones of written drum kits and multisample tones was stored twice, in the sample and in the key, so a zone with e.g. -6 dB might have been played with -12 dB. The same sample used with different gains in a drum kit is now stored only once.
* Roland ZEN-Core
  * Fixed: Stereo and velocity-layered tones were written 12 dB too quiet (the wave gain of the partials was set to -12 dB).
  * Fixed: The level and the wave gain of the partials of a tone were not read.
* SFZ
  * New: The change of the attack time by the velocity (ampeg_vel2attack) is read and written, e.g. from the Akai S1000/S3000, Logic EXS24 and Yamaha A-series.
  * Fixed: The center key of the filter key tracking (fil_keycenter) was ignored when reading, so the cutoff was wrong if it is not 60. Negative filter key tracking was neither written nor read.
  * Fixed: The tuning of a region (transpose and tune) was cut off at 36 semitones up and down when reading, it is now read up to 127 semitones.
  * Fixed: Monophonic multi-samples with layers (or separate zones for the left and right side) were written with a polyphony of 1, so only one of the layers was heard. They now get one voice for each layer.
* SoundFont 1/2
  * Improved: Zones which play the same sample share its audio, so that destination formats which support it store the audio only once, e.g. the 17 samples of a piano with 1056 zones. This also applies if the samples are processed (e.g. trimmed, normalized or reduced in bit depth), with all source formats.
  * Fixed: Presets which open the filter with the velocity were written with a cutoff which is much too low (e.g. 99Hz instead of 3.5kHz at the highest velocity) and with a wrong amount of the modulation. When reading, the amount was 4 times too large in formats like SFZ and the cutoff too high.
  * Fixed: The key tracking of the cutoff, which SoundFont 2 does not support, was ignored. The cutoff in the middle of the key range of a zone is now written.
  * Fixed: Mono samples were converted to stereo samples with 2 identical channels, which doubled their size (e.g. in the memory of a hardware sampler). They are now kept as mono samples.
  * Fixed: Samples in written SoundFont 2 files could start too early. Each sample with an odd length moved the start of all following samples by 1 more frame, e.g. by up to 576 frames in a file with 2112 samples, and the 2 channels of a stereo sample against each other.
  * Fixed: The filter cutoff in written SoundFont 2 files was limited to 1500Hz-13.5kHz, e.g. a cutoff of 115Hz was written as 1500Hz, which sounded far too bright. The full range of the format (about 20Hz to 20kHz) is now used.
  * Fixed: Written SoundFont 2 files which contain 16-bit as well as 24-bit samples had an invalid chunk for the additional 8 bits of the 24-bit samples (it was too short and shifted), so these samples were only read with 16-bit.
* Synclavier Regen (updated to firmware 1.20)
  * New: The layers of the patch list (since firmware 1.10) are read and written. Before, all layers of a partial were read as playing together at all velocities. Velocity ranges without cross-fades are now written as the layers of one partial, which leaves the other partials free and allows more than 12 velocity ranges.
  * New: Round-robin and random zones are written as randomly selected layers, before all of them were played at once. If a timbre needs more than 12 partials (each velocity range with round-robins needs its own), only the first alternative of some velocity ranges is written. Randomly selected layers are read as random zones.
  * New: The pitch bend range is read and written, before it was always 2 semitones.
  * New: The sustain level offset of the note filter envelope is read.
  * Fixed: Partials with more than 128 zones were written with entries which the Regen ignores. The zones are distributed to several layers or partials.
  * Fixed: Zones with different velocity ranges in the same group were written with one common velocity range and therefore overlapped.
  * Fixed: Zones with the velocity range 1-127 were written as velocity limited.
  * Fixed: Zones whose tuning differs by more than 125 cents from the other zones of the partial were written with a wrong pitch, e.g. +1.25 instead of +2 semitones. The exceeding semitones are now stored in the root key.
* Yamaha A3000/A4000/A5000 (previously named Yamaha A4000/A5000)
  * New: CD-ROM images (*.iso) of the A3000, A4000 and A5000 can be read, e.g. the factory CD-ROMs PSLCD-101 to PSLCD-202, by this as well as by the ISO/IMG source. Before, 'Plain ISO 9660 disk format' was shown.
  * New: Floppy disk images (*.img, *.ima) and folders with the files of a floppy disk can be read. A volume which is distributed across several disks is read as a whole, incl. the waves which are split across 2 disks.
  * New: A3kDisky archives (*.a3k) can be read.
  * New: Hard disk images with the ending *.hda are read as well, before they were only read by the ISO/IMG source.
  * New: The level scaling and the filter scaling of a sample or sample bank are read as the key tracking of the volume and the cutoff and written from it, e.g. the pianos on the CD-ROM PSLCD-101 get softer towards the high keys.
  * New: The key and velocity cross-fades and the change of the cutoff by the velocity and the modulation wheel are read and written.
  * New: The LFO depths which are controlled by the modulation wheel are read and written, e.g. the vibrato of 'M Lead' on the CD-ROM PSLCD-201.
  * New: The key scaling and the velocity sensitivity of the envelope rates are applied to the envelope times of each sample, e.g. the high notes of a piano decay faster.
  * New: The velocity sensitivity of the attack rate is read and written, e.g. 'MuteMx8A' on the CD-ROM PSLCD-104 has a slow attack only if it is played softly.
  * New: The settings Mono and portamento are read and written, e.g. 'M Lead' on the CD-ROM PSLCD-201 and 'Sb Chem' on the CD-ROM PSLCD-101.
  * Improved: If a volume does not contain any program, each sample bank becomes a multi-sample with the parameters of the bank. Before, the samples of all banks were combined into one multi-sample without them.
  * Improved: If no category can be detected from the names of the program and its samples, it is detected from the name of the volume, e.g. '04 Synthe Bass 1', or of the partition.
  * Improved: More categories are detected: 'Hoover' and the abbreviation 'Ld' (e.g. 'TechLd') as Lead, 'Cym' as Drum and 'Hi Hat' as Hi-Hat. Except for 'Ld' this applies to all formats.
  * Improved: A message is shown if a partition of a hard disk image cannot be read since its header is damaged or the image ends before it. Before, it was skipped without any message.
  * Improved: The messages about damaged and missing programs, sample banks, samples and waves contain the name of the volume, e.g. 'Could not read '001' of volume 'Orch Full': The data is damaged (not a valid A-series program).' instead of 'Could not read '001': Not an A-series program file.'
  * Fixed: The attack mode of the amplitude envelope was ignored: samples which start with the full level and hold it had a slow attack instead, e.g. the pianos 'GRND1  A' and 'GRND2  A' on the CD-ROM PSLCD-101.
  * Fixed: The right wave of a stereo sample was played with the tuning, the range and the loop of the left one. If they are different, 2 zones are created. E.g. the right side of 'Chor4.2M' on the CD-ROM 'A3000 ProSnd Lib' was off by about 50 cents from D#3 to A3.
  * Fixed: The filter was too bright if the cutoff offset of a program lowers the cutoff below 0, e.g. 'Sb Chem' on the CD-ROM PSLCD-101. The offset was limited before the change by the velocity and the envelope was added.
  * Fixed: The negative levels of a filter envelope which also has positive levels were converted as 0, which was too bright, e.g. 'CFGrand' on the CD-ROM 'A5000 Standards'.
  * Fixed: The high-pass and band rejection filters cut too much if the velocity, the scaling or the envelope lower the cutoff below 0, e.g. the string ensemble 'Celli  1' on the CD-ROM PSLCD-104.
  * Fixed: The level and the transposition of the program were ignored. Programs with a transposition were read one octave off, e.g. 'Vln vxt2' on the CD-ROM PSLCD-104.
  * Fixed: The samples of a mounted factory CD-ROM were not found ('The object ... is missing in the volume') since the names were read from a wrong position of the index files. The volumes are now also named after their real name instead of e.g. 'F001'.
  * Fixed: Very short waves with less than 512 bytes (incl. their header) could not be read from floppy disks.
  * Fixed: Only the first partition of a hard disk image was read if there are gaps between its partitions, without any message.
  * Fixed: Some waves with more than 200KB ('Invalid number of extents') and files which are stored in more than 4 parts on a fragmented disk could not be read from hard disk images.
  * Fixed: The option 'Create folder structure' only created the folder of the volume or no folder at all. The folders of the source and a folder for each image or archive are now created as well, e.g. 'cdrom/Guitar-Bass/Ba12 Pick     2m', with a folder for the partition if there are several ones.
  * Fixed: Programs were not written if the name of their volume is not possible as a folder name, e.g. '10 Bass    /3.1M' or '120 bpm* Hand' ('Could not create output folder').

## 22.1.0

* New: Added support for the Yamaha A4000 and A5000 samplers. Programs are read from hard disk images (*.hds, *.img; the ISO/IMG source reads the ones ending with *.img as well) and from folders with volumes (PROG, SBNK, SMPL). Each program becomes a multi-sample with the key and velocity ranges, tuning, level, panning, velocity sensitivity, loops (incl. loop until release, reverse and one-shot), amplitude envelope, pitch bend range, alternate group, filter, filter envelope, pitch envelope and LFO (pitch, amplitude and cutoff) of its samples, incl. the settings of sample banks and the offsets of the program. Multi-samples are written as volumes with a program and its samples, into a hard disk image which the samplers mount as a SCSI disk or as volume folders. A library which does not fit on one disk is written into several images. The samples can be sent to effect 1 of the program instead of the stereo output.
* New: Added support for Akai S612, S700 and X7000 QuickDisk images (*.qd, HxC/FlashFloppy format), read only. Each disk becomes a multi-sample. S700/X7000: the sample's loop, sample rate, root key, key range (first program in which it is used), loudness, filter, release and vibrato. S612: start, end, loop (forward or alternating), transposition, fine tuning, filter, decay and vibrato.
* New: Added support for SoundFont 1 files (*.sbk, Creative Sound Blaster AWE32), read only. They are read with the SoundFont 2 code and their parameters are converted into the units of SoundFont 2. Zones which use samples from the ROM of the sound card are skipped since the samples are not contained in the file.
* New: Added support for sound banks of the Dream SAM9407 (*.94b, e.g. Guillemot Maxi Studio ISIS, Terratec EWS64, Hoontech SoundTrack), read only. Each instrument and drum set becomes a multi-sample with its samples, key and velocity ranges, layers, loops and tuning. Envelopes and filter are not converted.
* Akai S1000/S3000
  * New: Disk images (*.iso) can be written, which can be burned on a CD-ROM or used with a SCSI emulator. Each multi-sample becomes a volume with its programs and samples, the volumes are distributed over partitions of up to 60MB. The option "Target Sampler" selects the S1000 format (loaded by all S1000 and S3000 models) or the S3000 format. All groups of a multi-sample are combined into one program, the option "Write each group as a separate program" writes a program for each group instead.
  * New: Source option "Combine layered programs (same MIDI program number) into one multi-sample" (enabled by default). If disabled, each program becomes a multi-sample of its own. Also available in the ISO/IMG detector.
  * Fixed: The samples of S3000 images started with 21 frames of the sample header (a click at the start) and lost their last 21 frames. The header of an S3000 sample is 192 bytes long, not 150 bytes as the one of the S1000.
  * Fixed: The polyphony of the programs was read 1 voice too low (e.g. 15 instead of 16 voices), on the S3000 it was additionally limited to 16 instead of 32 voices.
  * Fixed: Volumes with more than 341 files lost all files from the 342nd file on, programs referenced samples which could not be found ('Referenced sample missing') and some programs were missing completely, e.g. 139 sample references on disc A of the Spectrasonics BackBeat CD-ROM. The directory of an S3000 volume continues seamlessly from its first into its second block, the 342nd entry starts in the last 8 bytes of the first block.
  * Fixed: Only the first 9 partitions of an image were read, e.g. partitions J-M of disc B of the Spectrasonics BackBeat CD-ROM (13 partitions) were skipped. All partitions are read now.
* E-mu Emulator X
  * New: The pitch bend range of a voice is read and written (2 semitones up and down in the factory banks), before it was always 2 semitones.
  * New: The sample offset of a voice is read as the start of the zone and the start of a zone is written as the sample offset.
  * New: The filter gain is read as the resonance and added to the resonance set by MIDI controller B, which the factory banks use instead.
  * Fixed: The times of the envelopes were read and written as seconds but Emulator X stores them as positions on its table of envelope times (up to 163.6 seconds), as the time which a stage needs for the full level range. The times were therefore far too short, e.g. most voices of the 'Vintage Keys' bank fade out to a sustain level of 0.001% and the 'epo:ARPinet' preset faded out in 0.28 seconds instead of 4.1 seconds, which sounded like the notes stopped right away, and the decay of the 'epo:Clavinet' preset took 0.38 instead of 15.5 seconds (issue #519). Written banks had much too long envelopes accordingly. Envelopes in the tempo based mode ('Factory' in Emulator X), whose times are note values, are read at 120 BPM, the default tempo of Emulator X.
* Roland MV-8000
  * Fixed: Converted patches could not be loaded on the MV-8000/MV-8800 ('Unknown file format', e.g. with a patch converted from an Akai AKP, an MPC PGM or WAV files). The wave data of a sample starts with a 4 byte header, which was missing, instead 4 bytes of silence were written behind the wave data. When reading, the samples are no longer shifted by 2 frames.
  * Fixed: Stereo samples of later Roland patches (e.g. the TR-808mk2, CR-7800 and Dirt & Grime kits) were read as mono samples with the left and right channel alternating, so only the first half of such a sample was played, at half the speed (an octave too low). They are now read as stereo samples.
  * Fixed: The velocity ranges and fades of the samples were written in the range of 1-127 (fades 0-127), but the firmware of the MV-8000 accepts only 1-126 for the lower bound, 2-127 for the upper bound and 0-125 for the fades. A zone which only plays at velocity 127, or with a wider fade, is now written within these limits.
* Roland S-7xx
  * New: CD-ROM images (*.iso) can be written for the S-760/SP-700 (SCSI emulator or CD-ROM). Each multi-sample becomes a patch with a performance, performances with up to 32 parts are supported. Velocity layers use the 4 sample slots of the partials, stereo samples are written as 2 panned mono samples.
  * Fixed: The envelopes were read shifted by one stage: the attack time was read as a delay, the hold level as the start of the decay and the sustain level as the end level, e.g. a TVA envelope with an attack of 0.1s and a sustain level of 50% started after a delay of 0.1s and sustained at full level.
  * Fixed: The velocity sensitivity of the filter cutoff was read from the velocity sensitivity of the TVF envelope depth, e.g. the cutoff of a partial with 'TVF Velo Sens' 50 did not change with the velocity.
  * Fixed: The envelope times were read only half as long as on the hardware, e.g. a release of 4 seconds was read as 2 seconds.
  * Fixed: The modulation wheel depth of the pitch LFO was read far too strong, e.g. the usual depth of 30 (shown as +10 on the SP-700) became a vibrato of more than 8 semitones instead of about half a semitone.

## 22.0.0

* New: Added support for Native Instruments Battery kits (NI Battery). Reading: Battery 1 (*.kit), Battery 2 (*.kt2, not tested), Battery 3 (*.kt3) and Battery 4 (*.nbkt incl. monoliths); each cell becomes a group incl. its active envelopes and the velocity to volume modulation. Writing: Battery 4 kits (*.nbkt) or Battery 1 kits (*.kit) which can be opened with Battery 1 to 3.
* New: The source and destination path fields complete folders while typing: the rest of the first matching folder is shown dimmed behind the cursor and taken over with Cursor Right. Cursor Right on a complete folder appends its first sub-folder, Cursor Up/Down step to the previous/next folder. In single file mode, files are offered as well. The path history is still available in the drop-down list (Alt+Down).
* New: Destinations whose samplers support it can store the samples in other audio file formats than WAV: AIFF and FLAC for Ableton Sampler, DecentSampler, SFZ, TAL-Sampler and TX16Wx; AIFF for Elektron Tonverk, NI Maschine and Synthstrom Deluge.
* New: The abbreviation SFX is recognized as a category tag at the start of a name (FX).
* New: Key-switches are supported (currently read and written by Bliss, DecentSampler, GigaStudio/GigaSampler, Kontakt, Logic EXS24, SFZ and TX16Wx; Ableton Sampler and Bitwig Multisample write them as sample-select ranges). If the destination format cannot store them, one preset is created for each articulation. Zones which do not depend on a key-switch are added to all of them.
* Improved: The notes about samples which sound away from their root keys ('Note: the samples of ... sound +23.8 semitones from their root keys') and about loops which wrap with an audible step ('Note: 1 of the 14 loops of ... wrap with an audible step') are now optional (settings "Warn about sample pitch" and "Warn about loop clicks", on the command line `-cp` and `-cl`) and off by default. If they are off, the samples are not measured at all, which speeds up the conversion. The processing options 'Transpose: Auto', 'Snap loops which click' and 'Only loops which still click' still work without them. The log options are in their own section of the Settings dialog.
* Fixed: WAV files with a sample chunk (smpl) which lacks its last field (32 instead of 36 bytes, e.g. 'env tamb 1.wav' of the Battery 1 library) could not be read ("Can't read sample file. Either not a WAV or broken").
* Fixed: WAV files which lack the pad byte after a chunk of an odd size (e.g. 24-bit mono samples followed by a sample chunk) could not be read ("Can't read sample file. Either not a WAV or broken"). The following chunk is now found at the position where it actually starts.
* Fixed: Presets with the same name in one conversion (e.g. 'Dual Mode #2' in two banks of an Emax hard disk image) wrote their samples into the same folder, so one preset played the samples of the other one and loops could be invalid. The second preset is now named e.g. 'Dual Mode #2 (2)'.
* Fixed: Zones with the same name but different audio were stored into one sample file, so all but one played the wrong audio and loops could be invalid (e.g. two different voices 'Vox 1 C3' on the Emulator II disk '60's Organ'). Such zones now get numbered names, e.g. 'Vox 1 C3 2'. Zones which play the same audio still share one file.
* Fixed: Additional chunks of written WAV files (broadcast audio metadata, instrument, sample, info) are now stored behind the audio data. Some samplers play a chunk which is stored in front of the audio data as audio (see NI Kontakt).
* Fixed: The 'sampler data' field of written sample chunks (smpl) contained the size of the loop list (e.g. 24 for one loop) instead of 0. The field counts only the bytes of sampler specific data which follow the loops.
* Performances
  * New: Instruments in performances have a mute and solo state.
* 1010music Blackbox
  * New: The mute state of the cells is read and written. But it seems to be ignored by the blackbox (tested with 3.1.9).
  * Fixed: The level and panning of the multi-sample cells were not read and always written as 0dB/center.
* 1010music Bento
  * New: The mute and solo state of the tracks is read and written.
  * Fixed: The level and panning of the tracks were not read and always written as 0dB/center.
* Ableton
  * New: Key-switches are written as sample-select (selector) ranges since Sampler has no key-switches: each articulation gets its own slice of the selector (e.g. 0-41, 42-84 and 85-127 for 3 key-switches) and is chosen with the Sample Selector, which is set to the default articulation. Round-robin cycles which are stored as selector ranges are split further inside of the slice of their articulation.
* Akai S5000/S6000/Z4/Z8
  * New: AKM: The mute state of the parts is read and written. Since there is no solo, all parts which are not soloed are muted if at least one instrument is soloed.
* Akai MPC / Force
  * New: The mute and solo state of the tracks (program mixer) is read and written.
  * New: Performances are written as MPC 3 projects (XPJ, requires MPC 3.10 or later): each instrument becomes a keygroup track with its MIDI input channel, volume, panorama and transposition. The samples of all tracks are stored in the '_[ProjectData]' folder of the project.
  * New: Preset libraries are written as one MPC 3 project (XPJ) with a keygroup track for each multi-sample (up to 128).
  * New: Projects (XPJ) and tracks (XTY) can be read as performances: each keygroup track becomes an instrument with the MIDI input channel ('All' or 1-16), the volume and panorama of the track mixer (e.g. 0.497 is -6.15dB) and the transposition of the keygroup.
  * Fixed: Written XTY tracks had a dark grey track colour which is not part of the colour palette of the MPC. They are now written in green (#00FF80).
* Akai MPC60/MPC2000
  * Fixed: Disk images (IMG, HFE) of other samplers (e.g. a Casio FZ disk) caused a 'NegativeArraySizeException' instead of being reported as not being a MPC disk image.
* Bitwig Multisample
  * New: Key-switches are written as select ranges since the Sampler has no key-switches: each articulation gets its own slice of the select range and is chosen with the Select parameter. The default articulation gets the first slice (e.g. 0-41 for 3 key-switches), which is heard with the Select parameter at its minimum.
* Bliss
  * New: Key-switches are read and written (Bliss 3.8 or later, `sw_last`, `sw_lokey`, `sw_hikey`). Zones of one group with different key-switches are read into separate groups.
* Casio FZ-1
  * New: Files which span several disks are merged automatically if the disk images (IMG, HFE) are in the same folder. A continuation disk on its own is reported and ignored. If the continuation disk is missing, the file is read with a warning, voices whose wave data is completely on the missing disk are dropped.
  * Fixed: Files on disk images (IMG, HFE) were read shifted by one sector (the first sector range includes the file head) and with swapped voice/bank counters: voice files were not found at all and banks contained only one long sample.
  * Fixed: Voices without a name (or with the same name) were all stored into one sample file. Such voices are now named 'Voice 01', 'Voice 02', etc. These names are not used for the detection of the category (before, 'Voice' always resulted in the category 'Vocal').
  * Fixed: Written disk images used the wrong order of the bank/voice counters and a sector range without the file head. Disk images written by previous versions are no longer read correctly.
* DecentSampler
  * New: Key-switches are read and written. They are MIDI notes which enable the groups of an articulation and disable the others. When writing, the keys of the key-switches are colored on the keyboard.
* E-mu Emax / Emax II
  * Fixed: The samples of the Emax sounded thin and harsh: the Emax stores its audio pre-emphasized like the Emulator II and de-emphasizes it when playing. The samples are now de-emphasized when read and pre-emphasized when written (with the filter of the Emulator II). The Emax II is not affected.
  * Fixed: The samples of Emax banks on floppy and hard disk images (HFE, IMG, EM1FD, EZ1) started 8 KB (about 0.3 s) too early with the end of the previous sample: the Emax keeps 8 KB of unused memory in front of the sample memory on its disks. EM1 files were not affected.
 * Fixed: Loops of resampled samples could be one frame too long or too short, which detuned short loops against the start of the sample (the pitch jumped when the loop started).
* E-mu Emulator I
  * Fixed: Loops of resampled samples could be one frame too long or too short, which detuned short loops against the start of the sample.
* E-mu Emulator II
  * Fixed: Sample rate adjustment for exported samples from Emulator II images, increased by 1 Hz for the sake of compatibility with other Emulator II tools like EMXP.
  * Fixed: The samples were read from the wrong position (0x9600 bytes off), e.g. the voices of the factory disks played the audio of other voices. The sample addresses of the voices are memory addresses which start at the bank address 0x9600.
  * Fixed: Written banks stored the sample addresses, the preset directory and the memory pointers of the sampler wrongly, e.g. EMXP could not load a bank with a single preset. All of them are now written as on the factory disks (checked with all 90 factory disks). Banks written by previous versions can no longer be read correctly.
  * Fixed: A bank holds at most 99 voices (not 100), the 100th entry of the voice list is part of the preset directory.
  * Fixed: Key ranges which only change the second voice (e.g. key 64 of 'Synth Strg 1' on the disk 'Marcato Strings') had no sample: the first voice of the previous range continues there. Key ranges which only change the first voice keep the second voice of the previous range.
  * Fixed: Written presets with keys without a sample or with a second voice on only some keys played the wrong voices on the sampler.
  * Fixed: The samples sounded harsh: the Emulator II stores its audio pre-emphasized and de-emphasizes it when playing. The samples are now de-emphasized when read (with the filter of EMXP) and pre-emphasized when written.
  * Fixed: Voices with the same name but different audio were stored into one sample file, so presets played the wrong audio and some loops were invalid (e.g. the two voices 'Vox 1 C3' in the preset 'CHORUS VOX' of the disk '60's Organ'; 154 voices on 28 of the 90 factory disks). Such voices are now numbered, e.g. 'Vox 1 C3 2'.
  * Fixed: The loops of some voices were 2 frames too short, e.g. all voices of the disk 'Grand Piano & Strings' and 'M Vce A#1' of 'Female Choir'.
  * Fixed: Loops of resampled samples could be one frame too long or too short, which detuned short loops against the start of the sample.
  * Improved: Written voices start with 2 blank frames like the voices of the factory disks, since EMXP leaves out the first 2 frames of a voice. When reading, these blank frames are left out as well, so a round trip keeps the samples and loops unchanged.
* E-mu Emulator IV
  * New: Multis can be read as performances (also from ISO/IMG/HDA images). Every channel A1-A16 and B1-B16 which plays a preset becomes an instrument with the volume and panning of the channel.  
  * New: Performances are written as a bank whose multimap assigns the presets to the MIDI channels (A1-B16) with the volume and panning of the instruments. The multisetup is named after the performance.
  * New: A warning is shown if the samples of a bank need more than the 128 MB sample memory of an Emulator IV.
  * Fixed: The multimap of written banks had a wrong layout.
  * Fixed: Loops are read and written with their 'loop in release' setting. Written samples had a loop which stopped at the release of the key and played on to the end of the sample, while the loops of the factory banks keep playing in the release; loops which stop at the release were read as playing on.
* E-mu Emulator X
  * New: The Fixed Pitch Mode of a voice is read as a key tracking of 0 and written for zones without key tracking, e.g. drum kits and drones.
* Elektron Tonverk Preset
  * New: Option to remove a category tag at the start of the preset name, e.g. 'PAD Poly800 Better Than a 106' is written as 'Poly800 Better Than a 106', since the display of the Tonverk shows only the start of a long name. The tag is removed only if it is written in upper case and still sets the category and the tags of the preset.
  * New: Option to number the presets like the factory presets, starting with a given number, e.g. '176 Poly800 Better Than a 106'. Since the preset folder of the Tonverk has no sub-folders, this keeps the presets of a library together.
* FL Studio DirectWave
  * New: Performances are written as DWB banks: each instrument becomes the program of its MIDI channel, which plays it with the volume, panning, mute, solo and pitch-bend range of the instrument.
  * New: DWB banks are read from their binary structure (previously, only banks with separate WAV files could be read from the names of the sample files). Each program of the bank becomes a multi-sample; as a performance source, each MIDI channel which plays a program becomes an instrument with its MIDI channel, volume, panning, mute and solo, and the pitch-bend range of the channel is applied to the zones.
  * New: Option 'Monolithic file' (enabled by default, CLI: `-p DirectWaveMonolithic=0` to disable). If disabled, the samples are not embedded into the DWP file but written as WAV files with the resolution of the source into a folder named like the program next to the DWP file, which is how DirectWave stores a program when its 'Monolithic file' option is disabled.
* GigaStudio/GigaSampler
  * New: GIG files (*.gig) can be read (GigaSampler, GigaStudio 2 and 3). Each instrument of a file becomes a multi-sample. Samples in extension files (*.gx01, *.gx02, ...) and compressed samples are supported. The velocity, layer, release trigger, round robin and key-switch dimensions are converted, all other dimensions (controllers) are stored in separate groups (e.g. 'Layer 1 - Sustain Pedal 2'). Envelopes, the vibrato, the filter, loops and the pitch-bend range are read as well. The format and version of each file are logged (e.g. 'Detected GigaStudio 3 format (version 3.0.305.41851)'), missing extension files are reported.
  * New: GIG files can be written as GigaSampler, GigaStudio 2 or GigaStudio 3 files (setting 'Format version', on the command line `GigVersion` with 1, 2 or 3). Overlapping zones are distributed to the sample channel, layer, velocity, release trigger, round robin and key-switch dimensions. A library is written as one file with all multi-samples as instruments. Samples are stored uncompressed with 16 bit (GigaStudio 3: 16 or 24 bit), a file can have up to 2 GB (GigaStudio 3: 4 GB).
  * New: Empty samples which some libraries use for unused zones are left out, since most samplers cannot load them (e.g. DecentSampler reported an error).
* ISO/IMG file
  * New: Performances can be read from E-mu EOS (multimaps) and Roland S-7xx images.
* Kontakt
  * Fixed: If only some of the samples of an instrument were not found at their stored location (e.g. a Battery kit which references the samples of another kit with '../07 Artist Kits/Dracula Eastwood Kit Samples/SNARE 1.wav'), they were neither searched nor reported and the zones were silently converted without audio. They are now looked up by their name next to the instrument and in the folders below it, and samples which are still not found are reported ("The sample file does not exist or cannot be accessed").
  * New: Key-switches are read and written (all Kontakt formats, group start option 'Start on Key' and the instrument option 'Key Switch Default Key' which is not available in Kontakt 1). If a group also plays round robin, both start criteria are combined with 'and'. In the Kontakt 2 and 5+ formats, a script colors the keys of the key-switches on the keyboard, each one with a different color.
  * New: NKM: The mute and solo state of the instruments is read and written (Kontakt 2 and 5+).
  * Improved: A NKM which contains at least one instrument of a protected library is now reported as such, since Kontakt then encrypts all of its instruments. Previously, only "The file contains an encrypted sub-tree (encrypted files are not supported)." was logged.
  * Fixed: Instruments and multis which store absolute sample paths (e.g. saved by Kontakt 5.4) searched for all of their samples ("Looking for sample in ...") although the samples were found at the stored location.
  * Fixed: Every note clicked at its start if a sample contained a chunk in front of its audio data, e.g. the broadcast audio metadata chunk (bext) written with the option 'Broadcast Audio Metadata'. Kontakt plays the content of such a chunk as audio, which put about 7 ms of header data with spikes in front of the sample. Since the source samples can contain such a chunk as well, the samples are now always rewritten with all additional chunks behind the audio data.
* Logic EXS24
  * New: Key-switches are read and written ('Select Group by Note'). Since a group can either be selected by a note or by round robin, only the first group of a round robin cycle is written for groups with a key-switch.
* Maschine
  * Fixed: Sounds which store absolute sample paths searched for all of their samples although the samples were found at the stored location.
* Roland SP-404MK2
  * New: Read and write the start/end trim and the loop start of a pad, the play mode (reverse, ping-pong loop), GATE (a pad without GATE is a one-shot), FIXED VELOCITY, the mute group (exclusive group; up to 10 groups A-J are written) and the envelope (ATTACK and RELEASE, 127 = 3 seconds; HOLD shortens the played range when read).
  * Fixed: The audio of a sample file starts at byte 512, not at byte 32. Every pad started with 480 bytes of noise (5 ms for a mono and 2.5 ms for a stereo sample), written sample files had the audio 480 bytes too early.
  * Fixed: The pitch was read from and written to the wrong fields (the loop switch and the coarse pitch) and written pads kept VINYL on, which ignores the pitch fields. The LOOP switch was read from and written to the GATE field.
  * Fixed: Projects are now written in the 52,000 byte form of PADCONF.BIN which the device and the SP-404MKII App store; the app imported only the tempos of the 31,488 byte form. Note that the app still does not import the samples of written projects since a 480 byte block in the sample files, which looks encrypted, cannot be created.
* Sample Files
  * Fixed: 32-bit float samples were written as corrupt AIFF files (noise). AIFF files are now written with at most 24 bit.
* SFZ
  * New: Key-switches are read and written (`sw_lokey`, `sw_hikey`, `sw_last`, `sw_default`, `sw_label`). Regions with different key-switches in one group are split into separate groups. Of a key-switch range (`sw_lolast`, `sw_hilast`) only the lowest key-switch is used.
  * New: The option 'Convert samples to FLAC format' is replaced by the audio file format selection (WAV, AIFF, FLAC). The old setting and the CLI parameter SFZConvertToFlac are still supported.
  * Fixed: Instruments, groups or samples with a '=' in their name could not be loaded (e.g. 'Puili Surround-Mod=Ambience') since SFZ cannot escape it. It is now replaced with '_'.
  * Fixed: If only some zones of a group play round-robin, all other zones of the group played only every n-th time (e.g. GigaPiano-II, where only the pedal noises cycle). The sequence length is now set on the round-robin regions.
* SoundFont 2
  * Fixed: An envelope time of -32768 time-cents was read as 1 second instead of 0.
  * Fixed: Panned left/right mono samples combined to stereo could all get the same name, which resulted in only one sample file being used for all zones.
  * Fixed: The name of a SoundFont which contains only one preset is now taken from the file name. A SoundFont stores at most 19 characters of a preset name, so longer names were cut off, e.g. 'PAD Poly800 Better' instead of 'PAD Poly800 Better Than a 106' (24 of the 40 SoundFonts of Vulture Culture's 'Legendary Synths'), and libraries with one preset per file often name only the file, e.g. 'Organ2' is stored in 'BASS M1 Organ2.sf2' and 'LEAD Source Torture' in 'PAD Source Tortured Robots.sf2'. The stored names are still used for SoundFonts with several presets.
* TAL Sampler
  * Fixed: An LFO with the wave form Sine was written as Noise. The value of Sine exists only since version 12 of the file format, the plug-in reads files of an older version - ConvertWithMoss wrote version 9 - with only 5 wave forms. Files are now written as version 12 and the wave forms of older files are read with the scale of their version.
* Teenage Engineering OP-XY
  * New: Read and write the filter (cut-off, resonance, envelope amount, key tracking) and the filter envelope. The order of the filter parameters is taken from the documentation of the device, the scaling of the cut-off and the envelope amount is estimated; this is not yet verified with presets of the device.
* TX16W
  * New: Key-switches are read and written as group switchers with the 'last' key condition, the key-switch range and the default key (requires TX16Wx Professional). Other switcher conditions (e.g. down, up, previous, sequence or a modulation source) are logged and ignored.
  * Fixed: Note names were read one octave too high (e.g. a root key 'C4' as MIDI note 72 instead of 60, the program range 'C-1' to 'G9' as 12 to 127). TX16Wx stores the canonical MIDI octave names where C-1 is note 0.
  * Fixed: Reading a performance slot with a transpose but without a detune value crashed.
* Yamaha YSFC
  * New: The mute state of the performance parts is read and written. Since there is no solo, all parts which are not soloed are muted if at least one instrument is soloed.
  * Fixed: Instruments with an OMNI MIDI channel did not get keyboard control enabled in the scenes. Wrong scenes were enabled.
  * Fixed: Montage: The names of the assignable knobs of the performance were broken (e.g. "ssig" instead of "Assign 1").
  * Fixed: Montage: The scenes for the MIDI channels were not activated.

## 21.0.0

* New: Added support for the Kurzweil PC3 series, Forte, Forte SE, PC4 and K2700 (PC3, P3K, K2P, P3A, PLE, FOR, FSE, PC4, P4S, K27): the programs of these object files are read with their keymaps, user samples, envelopes, velocity tracking and filters, in the sample layout of the PC3K as well as in the one of the Forte generation; files of the PC3K (P3K), Forte and Forte SE (FOR, FSE), PC4 and PC4 SE (PC4, P4S) and K2700 (K27) are written. Written files are not yet verified on hardware.
* New: Added support for the Groove Synthesis 3rd Wave (PGDATA, BIN): a unified program file is read as one instrument with the level, tuning, panning and keyboard range of the parts which play its samples (e.g. stereo, split and layered programs), a multi-sample file as its sample slot; unified program files, whose parts layer and split the samples, and multi-sample files are written. Written files are not yet verified on hardware.
* New: Added support for LFO modulation with modulation wheel (CC 1): Akai AKP, Akai S900/S950, CWITEC TX16Wx, discoDSP Bliss, Decent Sampler, DLS, Kontakt, Kurzweil K2000/K2500/K2600, Kurzweil PC3/Forte, NI Maschine, Polyend Tracker, Reason NN-XT, Roland S-10 Series, Roland S-7xx, SFZ, Soundfont 2, Spectrasonics Omnisphere, Synthstrom Deluge, TAL Sampler, Waldorf QPAT, Yamaha YSFC (Montage, MODX)
* New: A note reports when the samples of a multi-sample sound away from the root keys they are mapped to - e.g. an octave, because the instrument was transposed when it was recorded - and the Transpose processing option set to 'Auto' (`-Zpa` on the command line) moves the root notes of each multi-sample onto its measured pitch. Only the root notes are moved, the audio and the key ranges stay as they are. A multi-sample of only one or two zones - typically one recording stretched across the keyboard - has no other zones to agree with and is only trusted with a whole number of octaves: a root key set in another octave than the recording is the common case, while a chord or an inharmonic sound can measure as any interval. A chord of two or three notes - e.g. a fifth pad or a dyad of two synthesizer notes - is measured at its root note instead of at the common fundamental of its notes, which lies an octave or more below them and does not sound.
* New: The Process dialog lists the loop options in the order in which they are applied: 'Snap loops which click' first, then 'Cross-fade loops' (formerly 'Set fixed loop-crossfade') with 'Only loops which still click' (formerly 'Only loops which click'). Together they snap the loops which click and cross-fade only the loops which snapping could not fix, which the dialog did not show. 'Only loops which still click' is available when a cross-fade above 0% is selected, since it does nothing without one. The log counts the loops which snapping 'moved' instead of 'adjusted' - a moved loop can still click - and the note about loops which still click after snapping names 'Only loops which still click' instead of the loop cross-fade, which cross-fades all loops. When loops still click although they were cross-faded, the note says that they start at the beginning of their sample, where there is no audio for a cross-fade.
* New: A loop only counts as clicking - for the note about clicking loops and for 'Only loops which still click' - if its loop point also breaks the curve of the waveform, which is how 'Snap loops which click' decides whether a loop clicks. The jump at the loop point alone also counted loops which wrap seamlessly through a steep part of the waveform, e.g. at the edge of a square or pulse wave, where the waveform moves that far from one frame to the next anyway. The snapping left such loops alone as clean, and 'Only loops which still click' then cross-faded them.
* Improved: The note about a preset which plays its samples as recorded far away from the middle of the keyboard names the setting of the Transpose processing option which plays them as recorded closest to the middle, in whole octaves, which keep the keys in tune. The note said that the option can move the preset, which suggested 'Auto' as well, but 'Auto' only moves root keys onto the pitch measured in their samples, not towards the middle of the keyboard. A multi-sample which the processing transposed no longer gets the note, since it no longer plays as the source maps it.
* Improved: The pitch of the samples - for the Transpose processing option set to 'Auto' and the note about it - is measured in the loop of a sample also when the loop ends on the last frame of the sample, which was skipped, and in the loudest part after the attack when the loop has no clear pitch. Noise in a sample no longer decides between a pitch and the octave below it: the octave above a candidate is the pitch whenever the odd harmonics, which it does not explain, hold less than 5% of the power on its harmonics.
* Fixed: Loops played the wrong audio after the loop point when the samples were resampled (e.g. -Zf 22050) and several zones referenced the same sample, e.g. E-mu Emulator III presets using the chorus option, TX16Wx regions sharing a wave, Ensoniq Mirage presets with both oscillators active.
* Fixed: 'Snap loops which click' could move a loop which does not click to a position which does. A loop whose last frame repeats its first frame bends a little at the loop point, which the snapping counted as a click, and the nearest zero-crossings of a pulse wave can be half of its level apart: a loop of the 'Prophet-5 Fat PWM' presets of the Hollowsun TAL-Sampler library, which repeats seamlessly, was moved by 4 frames to a position which jumps by 45% of the level at every repeat. A position which jumps at the loop point is not taken anymore for a loop which does not jump there.
* Fixed: Reducing the sample frequency with the processing options clipped samples which peak close to full scale. Such a sample is now lowered to fit and its zone plays it louder by the same amount.
* Fixed: The note about loops which click reported loops with a cross-fade of less than 1% of the loop, while 'Snap loops which click' leaves every loop with a cross-fade alone, since the cross-fade already smooths the wrap. The note then named loops which the option had skipped - '0 adjusted' - and recommended the option, and 'Only loops which click' replaced the cross-fade of these loops with its own. A loop with a cross-fade is now never reported, whatever its length, and when the loops were snapped, the note says that the loops it names still click instead of recommending the option. The converted audio and loops do not change, and 'Only loops which click' keeps the cross-fades of the source.
* Fixed: The note about loops which click reported many loops of 24 and 32 bit samples which do not click, and the loop cross-fade for the loops which click was set on them. A jump at the loop point counts as a click when it is many times the normal movement of the waveform around it, but that movement was computed with integers, which overflow for loud 24 and 32 bit audio, and turned negative: every jump above 2% of the level counted.
* Fixed: 8 bit samples were converted to full-scale noise for destinations which need samples with more bits, e.g. 16 bit for Waldorf Quantum/Iridium (QPAT) and the Teenage Engineering OP-XY - samples from 8 bit WAV and AIFF files as well as e.g. the voices of the Fairlight CMI IIx. WAV stores 8 bit samples unsigned and all others signed, but the conversion kept the unsigned format of the source for the 16 bit samples, which are then read as signed ones: every sample is moved by half of the full scale and the waveform wraps around at each zero crossing. The 6 CMI IIx test voices wrapped 255 to 4,864 times per sample when converted to QPAT, and the 48 converted 8 bit samples of the 'RobotA/B 9 octaves' presets of the Iridium MK2 factory library, written for the OP-XY, were shifted by up to 30% of the full scale and no longer followed their source; now they match it within one 8 bit step. Destinations which keep the 8 bits, e.g. SFZ, were not affected.
* Fixed: A WAV file which ends before its audio does, e.g. because a copy was interrupted, stopped the conversion of its multi-sample when processing was enabled. Without processing, the file was copied as it is, with a header which states audio that is not there, and the zone ended behind the audio. The audio which is present is now used, faded out over its last 10 ms so that it does not end with a click, and written with a header which matches it; a warning names the file and how many of its sample frames are present. The play range of a zone ends with the audio, a zone which only plays the missing part is left out, and a loop which reaches into the faded out or missing part is removed, since it would jump from silence back to the loop start at every repeat. Reading such a file also dropped up to 16 KB of the audio in front of its end.
* Fixed: A WAV file which the check of a loaded sample rejects - one with more than two channels, without a format chunk or without audio data - is left out, as the logged error says. The result of the check was ignored, so the file was loaded anyway, e.g. a file with 4 channels was written into a converted QPAT preset, although the instruments play only mono and stereo samples.
* Fixed: WAV files with a MIDI unity note in the wrong byte order (e.g. written by the Akai MPC500/1000/2500) created huge root keys (e.g. pitch_keycenter=1006632960).
* 1010music bento / blackbox
  * New: Read/write the LFO and its routing to Level, Pitch and Filter Cutoff incl. the modulation wheel depth. Tempo synchronized rates are converted assuming 120 BPM.
  * New: Read/write the polyphony (Poly Mode: Mono, Poly 2, 4, 6, 8, X). When writing, the smallest Poly Mode which can play the polyphony of the source is selected, e.g. Poly 4 for 3 voices; Poly X is used if the source has no polyphony set.
  * Fixed: bento - The loop crossfade (loopfadeamt) was not read.
* Ableton
  * New: Read/write the 3 LFOs and their routing to Volume, Pitch and Filter Cutoff incl. the modulation wheel. Tempo synchronized rates are converted assuming 120 BPM.
  * New: Samples of the Core Library which comes with Live are found for presets, Live Sets and Live Packs, also for presets which were copied out of the installation: in the Core Library which contains the source, otherwise in the one of Live installed in its standard location. They were searched like the samples of a project, relative to the preset.
  * New: Live Packs (ALP) are read: the Sampler and Simpler devices of all presets and Live Sets in a pack are converted with the samples from the pack, without unpacking it in Live first. The samples, which a pack stores compressed with FLAC, are decoded when they are read. Packs whose samples are encrypted (*.eflac) cannot be converted.
  * New: Live Sets (ALS) are read: every Sampler and Simpler on the tracks of a Live Set, also in racks, becomes a multi-sample named after the Live Set and its track.
  * Improved: AIFF samples which are encrypted (AIFC compression type 'able'), e.g. some of the samples which come with Live, are reported as such instead of as compressed.
  * Fixed: Samples were not found when the presets were not written to the root of the User Library. Samples are now referenced relative to the preset (#498).
  * Fixed: Presets which are stored as plain XML instead of compressed XML could not be read ('Not in GZIP format'), e.g. all 23 drum kits of the '80s hits' pack of Subsocial Studios.
  * Fixed: The samples of presets and Live Sets which were saved with Live 10 or earlier were not found, since these versions store the path of a sample as a list of folders with the name of the file separately.
* Akai AKP/AKM (S5000/S6000/Z4/Z8/MPC4000)
  * New: The transpose and fine tune of AKM parts are applied.
  * New: AKM files written by a Z4/Z8 use the more exact Z4/Z8 part settings (level in 0.1dB, tune in cents).
  * New: Performances can be written as AKM multis (up to 32 parts) together with their programs and samples.
  * New: AKP programs are written (destination 'Akai AKP', on the command line `-d s5000`), in one of the 3 file format generations of the S5000/S6000 operating systems (generation 3 is also used by the Z4/Z8). Each program is stored in a folder together with its samples. Key ranges, velocity zones, tuning, panning, level, playback mode, the envelopes, the filter, the pitch envelope and the LFOs are converted.
  * New: The keyboard tracking of the zones, the mute group of the key-groups and the filter offset of the zones are converted.
  * New: The velocity and keyboard scaling of the envelope times (Velo->Attack, Keyscale, Vel->Rate 1, Keyboard->R2/R4) are converted.
  * New: The filter modes BI-NOTCH (as a notch) and PEAK 1-3, WIDE PEAK and BI-PEAK (as a band-pass) are converted.
  * New: The two LFOs are converted as modulators of the pitch (vibrato), the volume (tremolo) and the filter cutoff, depending on the modulation sources of the program.
  * New: The amplitude, filter and auxiliary envelopes are converted as pitch and filter cutoff modulators, depending on the modulation sources of the program. Before, only the auxiliary envelope was converted as a pitch modulator.
  * Improved: Zones routed to a mono output are no longer panned.
  * Improved: A fully opened low-pass filter without any effect is no longer added to the converted zones.
  * Fixed: The panning of AKM parts was read from the wrong position.
  * Fixed: Samples of programs created by PC software (e.g. the Roland XV library) which contain the playback value 6 (AS SAMPLE) in version 1 zones were not looped.
  * Fixed: Files written by a S5000/S6000 were reported as "Z4/Z8" when the RIFF size was set. Z4/Z8 files are now detected by their 'z48 ' chunk.
  * Fixed: The pitch envelope modulation via 'Pitch Mod 2' was not detected.
  * Fixed: Programs which use the key-group or zone tuning to transpose samples by full semi-tones (e.g. +12) now move the root key instead of keeping a large pitch offset.
  * Fixed: The auxiliary (pitch) envelope stages were shifted by one stage.
  * Fixed: Playback mode LOOP UNTIL REL is now converted as a loop which ends on note-off; unknown playback values no longer create a loop.
  * Fixed: Envelope times were much too long, they now use the curve of the S1000/S3000.
  * Fixed: Samples written by an Akai sampler with a sample tuning were mapped 2 octaves too high since the root key was read from the generic part of the WAV sample chunk instead of the Akai specific data.
* Akai MPC60
  * Fixed: Pads without a decay were silent, the decay now ends at the end of the sample.
* Akai MPC500/1000/2500
  * New: Read the LFO of the pads (MPC1000 OS 2 and MPC2500): waveform, rate and delay (converted at 120 BPM) and the amounts for pitch, level and filter cutoff.
  * New: Read the filter envelope (time and amount) of filter 1.
  * Fixed: Programs saved by the MPC2500 could not be read ("MPC1000 PGM 1.01").
  * Fixed: Velocity to level was applied as the depth of the amplitude envelope, pads with a value of 0 had no envelope.
  * Fixed: Empty pads could cause 'Referenced sample missing' errors (e.g. in the MPC1000 factory programs).
  * Fixed: Pads with decay mode 'Start' were silent
* Akai MPC2000/2000XL/3000
  * New: Voice overlap 'Note Off' is converted (stop on note-off), all other pads are one-shot.
  * New: Read the filter envelope (attack, decay, amount).
  * Fixed: The start and end of SND sounds were ignored.
  * Fixed: Pads with decay mode 'Start' were silent, decay mode 'End' faded out directly after the attack.
  * Fixed: Velocity to level was applied as the depth of the amplitude envelope.
* Akai MPC/Force
  * New: Read and write the key-group LFO (Sine, Triangle, S&H, Saw, Saw Down, Square, Noise) with its rate, reset and the amounts for pitch, volume and filter cutoff. The 'Wheel > LFO' setting is converted to/from modulation wheel control of the LFO amounts.
* Akai S1000/S3000
  * New: Read LFO 1 (vibrato with depth, mod wheel, rate, delay; S3000: waveform) and the assignable S3000 LFO 1/2 modulations of pitch, loudness (tremolo) and filter cutoff.
  * Fixed: The program parameters after the key temperament were read 1 byte off.
* Audiomodern Soundbox
  * New: Read/write LFO modulation (tremolo, vibrato, filter cutoff) from/to the 4 LFO engines of the Modulation tab (shape, rate, sync, retrigger). Assignments to the layer volume, fine tune/transpose/octave and the filter frequency of the filter effect are converted.
  * Fixed: The panning of the samples was not converted, all samples played in the center. E.g. split stereo samples - two mono samples of one recording, hard panned left and right - played layered in the center instead of in stereo. The panning is now written to the value which the sample editor of the plug-in sets, for every sample, and read from it.
* discoDSP Bliss
  * New: Added support for reading/writing version 3.8 - 3.20 features (round-robin, one-shot). Writing now always uses version 3.20.
  * Fixed: Read version is now logged in decimal not hexadecimal.
  * Fixed: Samples with a sample rate other than 44.1 kHz played out of tune, since the sample rate of a zone was not written and Bliss assumes 44.1 kHz.
  * Fixed: The amount of a filter cutoff envelope routed in the first envelope destination slot was read from the second slot.
  * Fixed: The pitch bend range is now written (the larger one of up and down, since Bliss has only one).
* CWITEC TX16Wx
  * New: Read/write the 2 LFOs routed by the modulation table to the pitch, the volume and the filter frequency incl. the modulation wheel as the via source.
* DecentSampler
  * New: The stored values of the controls of the user interface are applied, as DecentSampler does when it loads a preset.
  * New: One-shots, exclusive groups (silencedByTags), disabled tags, tag volumes and gain effects are read. A message lists the features of a preset which cannot be converted.
  * New: One-shots and exclusive groups are written.
  * New: The user interface template (ui.xml) was updated. The template's filter controls no longer overwrite the cutoff, resonance and filter envelope of the converted preset. Its mod wheel vibrato is now removed if the source has its own mod wheel vibrato. If you use your own copy of the template, recreate it with **Create templates** or add these changes to your copy:
    * Filter controls: set the values of the Cutoff, Resonance, Filter Attack, Decay, Sustain, Release and Env. Amount knobs to %FILTER_CUTOFF_VALUE%, %FILTER_RESONANCE_VALUE%, %FILTER_ENV_ATTACK_VALUE%, %FILTER_ENV_DECAY_VALUE%, %FILTER_ENV_SUSTAIN_VALUE%, %FILTER_ENV_RELEASE_VALUE% and %FILTER_ENV_AMOUNT_VALUE%.
    * Filter envelope bindings: replace modulatorIndex="0" with modulatorTags="filterEnvelope".
    * Mod wheel vibrato: add tags="modWheelVibrato" to its LFO and replace position="1" in its CC 1 binding with modulatorTags="modWheelVibrato".
  * Fixed: The settings of a group or of all groups were not used for their samples (e.g. velocity ranges), the pan of a group was added to the pan of its samples, and the volume of all groups was ignored.
  * Fixed: Envelope curves which are not set were linear instead of the default curves of DecentSampler.
  * Fixed: A linear envelope curve was not written, so DecentSampler played its default curve.
  * Fixed: An envelope which is the same in all groups was written to each sample, which left the envelope knobs of the user interface without effect.
  * Fixed: With 'Create folder structure', the presets of a dsbundle were written into an output folder named like the bundle, which the Finder shows as a bundle file again. A dsbundle is a folder which DecentSampler treats as one file, like a dslibrary, whose presets already went into the folder which contains the library file. The presets of a bundle now go into the folder which contains the bundle as well, also when the bundle is the selected source folder or has sub-folders. The name of the bundle is still used for the detection of the metadata like any folder name, and the Contents dialog still shows the bundle as the folder it is.
  * Fixed: A preset which sets the same attribute twice on one element could not be read: the whole preset was skipped with 'Could not parse XML ... Attribute "textColor" was already specified for element "labeled-knob"', while DecentSampler loads it. A repeated attribute is now ignored and its first value used. The log names the attribute and the element when the two values differ and the attribute is one which the conversion uses.
* DLS
  * New: The filter (DLS Level 2) is read: a 2-pole low-pass with cutoff, resonance (Q), filter envelope (EG2), velocity to cutoff, key tracking and the LFO incl. its modulation wheel depth. A filter which is disabled (e.g. most presets of the Roland GM2 set) or fully open is left out.
  * Fixed: The articulations of DLS Level 2 files (art2 chunks in lar2 lists) were not read, so their envelopes, LFO, velocity, tuning and filters were missing; only DLS Level 1 articulations were used.
  * Fixed: A pitch bend range was read 65536 times too large (e.g. 13,107,200 instead of 200 cents), since the fixed point value of the connection was not converted to cents.
* E-mu Emulator II
  * New: The amplitude envelope (attack, decay, sustain, release, velocity to attack), the filter (cutoff, Q, keyboard tracking, velocity to cutoff) and the filter envelope (amount, direction, attack, decay, sustain, release, velocity to attack) of a voice are written; before, every voice got these settings of the template voice, an unfiltered piano with a long decay. The envelope times are rounded to the 31 times the sampler uses (0.01 to 15.3 s); the sustain of the filter envelope is an approximation.
  * New: The LFO of a voice is written (rate, delay, vibrato, tremolo and filter depth); before, every voice got the settings of the template voice without an LFO.
  * New: The modulation wheel assignment of a preset to LFO to pitch, filter or level is read as a modulation wheel controlled LFO depth on the voices without an LFO amount of their own, and written for zones whose LFO depth is only controlled by the modulation wheel. Written presets no longer always assign the right wheel to the vibrato.
  * New: Read/write the alternating loop ('<--> Mode'), loop in release ('Lp in Rls') and the non-transpose mode of a key range (as a key tracking of 0). Voices which play backwards are read as reversed zones, e.g. the 'Cello *2' and 'AP Saw *2' voices of the factory disks 'Cello & Violin' and 'ARP 2600'; a reversed zone is written with its audio reversed. Before, all loops were read as forward loops which keep repeating in the release, backwards voices played forwards, and written voices always looped in the release.
* E-mu Emax / Emax II
  * New: The modulation wheel assignment of a preset to LFO to pitch, filter or level is read as a modulation wheel controlled LFO depth, which overrides the LFO amount of the voices, and written for zones with a modulation wheel controlled LFO depth.
* E-mu Emulator III / IIIX / ESI
  * New: The modulation wheel assignments of a preset to LFO->Pitch, LFO->Cutoff and LFO->VCA are read as a modulation wheel controlled LFO depth; it overrides the LFO amount of the zone, as the factory banks rely on.
  * Fixed: Written presets routed the modulation wheel to the vibrato of all zones, which overrode a converted vibrato so that it only sounded with the wheel up; the wheel is now only assigned if the source has a modulation wheel depth, and zones with a fixed vibrato exempt themselves from it. The last 3 bytes of the real-time controls are written like in the factory banks; they were shifted by one.
* E-mu Emulator IV
  * New: Read/write the pitch bend range (the pitch wheel to pitch cord, in whole semitones) and the pitch envelope (the auxiliary envelope with its cord to the pitch). Before, every zone got the default bend range of +/-2 semitones and no pitch envelope when reading, and the bend range and pitch envelope of the source were lost when writing.
  * New: The centered key source (key ~) to the filter cutoff is read as key tracking as well, e.g. by 82 voices of the ORBIT bank; only the key + source was read before.
  * New: Read/write the LFOs (rate, shape, delay, key sync) and their modulation cords to the amplifier volume, the pitch and the filter frequency (tremolo, vibrato, cutoff LFO) incl. the modulation wheel control of the LFO depth.
* E-mu Emulator X
  * New: Read/write the LFOs (rate, shape, delay, key sync) and their modulation cords to the amplifier volume, the pitch and the filter frequency (tremolo, vibrato, cutoff LFO) incl. the modulation wheel control of the LFO depth.
  * New: Read/write the filter resonance (MIDI controller B and its initial value, which is how the banks set it), the filter key tracking (the key to cutoff cords) and the pitch envelope (the auxiliary envelope with its cord to the pitch). The resonance was always 0 before.
  * New: Banks which store all of their samples in a single sample pool file - 'SamplePool/<bank name>.ebl' instead of one file per sample - are read.
  * Fixed: The banks of the ZERO-G library could not be read, each one reported 'No presets with sample zones found'. Their voice lists claim 92 bytes more than the preset holds, and such a list was dropped together with all of its voices. A chunk which runs past the end of its parent is now cut there, which reads all 378 presets of the 68 banks; all other banks are read exactly as before.
  * Fixed: Samples which store their audio as 32 bit floating-point values were read as 16 bit audio and sounded like loud noise, twice as long as the sample. The Emulator X stores every sample with a resolution above 16 bit in this format, e.g. the ones imported from 24 or 32 bit WAV files. Such samples are now read as floating-point audio with their loops in place; they stay 32 bit floating-point where the destination allows it, e.g. when converting to WAV files, and are converted to the resolution of the destination otherwise. 16 bit samples are read exactly as before.
* Elektron Tonverk Preset
  * Fixed: Presets with loops could not be loaded by the Tonverk when a loop ended on the last frame of its sample or its cross-fade was longer than the audio in front of the loop start, which the Tonverk cross-fades the end of the loop with. The loops of the factory samples always end at least one frame before the end of their sample, and their cross-fades are always shorter than the audio in front of the loop start, by at least 198 frames, and at most 71.5% of their loop. A sample whose loop ends on its last frame now gets the first frame of the loop appended, the frame which follows the loop end when it plays, so the loop and the sound stay the same. A cross-fade which does not fit moves the loop start forward until 256 frames of the sample are left in front of the cross-fade, so the cross-fade blends the end of the loop into the audio which the loop skips, like a sampler which cross-fades into the start of the loop; a cross-fade which covers most of the loop is limited to half of the remaining loop.
  * Fixed: Converted presets did not show up in the preset menu of the Tonverk. They carried the category and the keywords of their source as their category and tags, e.g. 'Bell' or 'Chromatic Percussion' and 'analog', while the Tonverk knows only its two main categories DRUMS and KEYS, by which the LOAD PRESET menu filters, and its own set of upper-case tags; a preset without keywords had no 'tags' entry at all, which every preset that the device saves has. A preset now gets the category DRUMS when it is written as a drum kit or its source is drums and KEYS otherwise, the category and the keywords of the source which match a tag of the Tonverk become its tags (e.g. 'Bass' as BASS, 'FX' as SOUND FX, 'dark' as DARK), the others are left out, and an empty 'tags' entry is written when none matches.
* Ensoniq EPS/EPS16+/ASR-10
  * New: Read the LFO (wave, speed, delay, reset) and its modulation of the pitch (vibrato), the filter 1 cutoff and the volume (tremolo) incl. the modulation wheel control of the LFO depth.
  * Fixed: Velocity modulation of the volume and the filter 1 cutoff was read from the pressure source instead of the velocity sources.
  * Fixed: The pitch envelope depth was far too large (the amount is in 1/8 semi-tones, max. 15.7).
* Ensoniq Mirage
  * New: Read the pitch LFO (vibrato) incl. the modulation wheel control of the depth.
* FL Studio DirectWave
  * New: The tuning of a zone (the Semi and Fine columns of the zone list) is read and the cents of the tuning are written; before, only the semitones were applied to the root key when writing and the tuning was not read at all.
  * New: Read and write an LFO which modulates the filter cutoff.
  * New: Read and write the modulation wheel depth of the pitch, volume and filter cutoff LFOs.
  * New: Read and write the pitch envelope (Zone Env 1 or 2 routed to Voice Pitch in the modulation matrix). Note that DirectWave raises the pitch by at most one octave.
  * New: Read and write the key tracking of a zone (the K-Trk column of the zone list).
* Logic EXS24
  * New: Read/write the LFOs (rate incl. tempo synced values, waveform, fade-in) and their routing in the modulation matrix to the pitch, the volume and the filter 1 cutoff (vibrato, tremolo, cutoff LFO) incl. the modulation wheel as Via source.
  * Improved: The conversion of the pitch modulation amount is more accurate for small values (e.g. 343 is now 50 cents instead of 59).
  * Fixed: AIFF files with certain number of spaces in the comment could fail to load.
  * Fixed: Zones without a sample played the sample of another zone - the one whose number matched the index of the zone - or logged 'Sample index out of bounds'. Logic stores a zone without a sample, which plays nothing, with the sample number -1. Zones without a sample are now left out and counted in one message. Only if not a single zone of a file references a sample, the zones still play the samples in their order.
  * Fixed: Sample names which originally contained double quotes in their filenames but got automatically replaced with dashes on Windows are now found.
* NI Kontakt
  * Kontakt 1
    * New: Read release trigger groups and round-robin.
    * Fixed: Envelopes were ignored.
    * Fixed: Bypassed filters were applied.
    * Fixed: Writing: Samples with non-ASCII characters in their names could not be found. These characters are now replaced.
  * Kontakt 1/2
    * New: Added write support for Kontakt 2 (NKI + NKM).
    * Fixed: Volume conversion used 20 dB instead of 6 dB per doubling.
    * Fixed: The exclusive group was assigned to the wrong voice group.
    * Fixed: Sample files were not found if a zone name contained characters which are not allowed
      in file names.
  * Kontakt 1-4.1
    * New: Decay-break-decay envelopes are approximated.
    * New: Read LFOs (volume, pitch, filter cutoff), the velocity, key and modulation wheel modulation of the filter cutoff and the polyphony.
    * Fixed: The sample start was ignored if no sample end was set and negative sample ends were not supported (e.g. loop slices).
    * Fixed: Removed "Unknown filter type" errors for effects like equalizers.
    * Fixed: Round-robin was only detected in the first group start criteria.
    * Fixed: The filter cutoff frequency was much too low (e.g. 5Hz instead of 143Hz).
    * Fixed: A sawtooth LFO was read as ascending instead of descending.
  * Kontakt 2-4.1
    * New: Read the filter from the group insert effects.
    * Improved: Groups which can only be triggered by the sequencer are ignored.
    * Fixed: monolith: Instruments with an impulse response sample (convolution) assigned the wrong sample to all zones.
    * Fixed: Kontakt 3-4.1: Group and instrument tuning was wrong and the zone tuning was lost.
  * Kontakt 5+
    * New: Kontakt 6.8 can now be selected as output format and writes NKI and NKM files.
    * New: Reads the insert filter effects of groups (Legacy, Pro-53, Ladder, SV, Daft and AR filter types with cutoff and resonance) and more modulators: LFOs (volume, pitch, filter cutoff), DBD and AHD envelopes, voice groups.
    * Fixed: Instruments saved with Kontakt 8 lost most of their modulation.
    * Fixed: The attack curve of envelopes had the wrong sign.
    * Fixed: A '-' in the sound info was read as the author or description.
    * Fixed: The MIDI channel 'Omni' of instruments in a multi was read as 'off'.
  * NKM multis
    * New: (Kontakt 1/2) the volume and panning are read into the instruments of the performance, Omni is detected, Kontakt 2 programs read the MIDI transpose.
    * New: (Kontakt 4.2+) the master volume and master tune of the multi as well as the MIDI transpose, volume and panning of the instruments are read into the performance.
    * New: Muted instruments are not converted; if instruments are soloed, only these are converted.
    * Fixed: The MIDI channel of NKM instruments could be taken from the wrong slot.
    * Fixed: (Kontakt 1) the volume, panning and tuning of the instruments were applied twice.
* NI Maschine
  * New: Read/write the LFO of Maschine 1 (MSND) and Maschine 2/3 (MXSND) sounds and its routing to Pitch and Filter Cutoff. The 'MW > LFO Depth' setting (Maschine 1.5 and later) is converted as the modulation wheel depth. The rate in Hertz is approximated from the Speed knob, tempo synchronized speeds are read like unsynchronized ones.
  * New: Written MSND files contain the parameters of Maschine 1.5 and later, which adds the pitch-bend range.
  * Fixed: Maschine did not find the samples of written MSND files, they had to be located manually.
  * Fixed: Written MSND files contained a Metaverb insert effect.
* Polyend Tracker
  * New: Read/write the LFOs of the volume, filter cutoff and fine tune automation. The tempo synchronized speed is converted assuming 120 BPM. Since an automation uses either its envelope or its LFO, an LFO is only written if the envelope is not used; the volume LFO only if the amplitude envelope has no attack, release or sustain level below the maximum.
* Reason NN-XT
  * New: Read/write LFO 1 and its modulation of pitch, filter cutoff and level incl. the modulation wheel ('LFO 1 Amt'). LFO 2 is read if it modulates the pitch and LFO 1 does not. The modes 'Group Rate' and 'Tempo Sync' are read like 'Free Run'.
  * Fixed: The LFO 1 delay and tempo sync rate were written with wrong default values.
* Renoise
  * New: Read and write an LFO which modulates the filter cutoff (incl. modulation wheel depth).* 
* SFZ
  * New: Exclusive groups are read and written ('group' and 'off_by').
* Roland S-7xx
  * New: Read the LFO of the partials and its depths for Pitch, TVF (filter cutoff) and TVA (level) incl. the LFO depths of the modulation wheel (Mod section of the patch). The rates and the pitch depth were measured on an XV-5080: rate 100 is about 4.2 Hz, a pitch depth of 63 is ±1.5 octaves. The scaling of the TVF and TVA depths is estimated (63 = full cutoff range resp. down to silence).
  * Fixed: Samples with undocumented sample frequencies (index >= 6) are now modded with 6 and a warning is logged.
* Spectrasonics Omnisphere 3
  * New: Read/write LFOs which modulate the pitch, the filter cutoff and the amplitude of a layer incl. the modulation wheel controlling the LFO depth. Tempo synchronized rates are read like unsynchronized ones. Written presets use LFO 1 for the pitch, LFO 2 for the filter cutoff and LFO 3 for the amplitude. The amplitude of layer A is written as the default 0.75, since an amplitude modulation is not audible at the maximum.
  * Fixed: The depth of the pitch envelope was read from and written to the target parameter of the modulation matrix, which is the coarse tuning, instead of the amount. Converted presets were transposed by the envelope depth.
* Synthstrom Deluge
  * New: Read/write the patch cables from the two LFOs to the pitch, the volume and the filter frequency incl. the modulation wheel (source Y) controlling their depth. Rates and depths are converted with the scaling of the firmware, e.g. the vibrato of the factory preset 'Violin' is 4.7 Hz with a depth of 13 cents. Tempo synchronized rates are read at 120 BPM.
  * New: The option 'Oscillator mode' set to 'Dual (two layers)' (`DelugeOscillatorMode=dual` on the command line) plays the zones of a synth which sound together on the same note as those of the first oscillator - e.g. a swell on top of a body - with its second oscillator, which was always silent. Only zones which sound together count as layers: key ranges which follow each other, velocity layers, round-robins and the two channels of a stereo recording fit onto one oscillator - hard panned mono pairs are combined into stereo samples - and an overlapping copy of a zone, the same sample with the same root note, tuning and panning, is trimmed instead of being counted. A zone 40 dB or more below the loudest one of the preset, often a layer which the source switched off by its volume, is neither counted nor written; if only one layer is left, only one oscillator is written. The two oscillators together play at the level of one oscillator at full volume and keep the balance of their layers, and an oscillator plays a short silent sample on the keys on which only the other layer sounds, since a Deluge key map has no gaps. A preset on which more than two layers sound together is not written in this mode, and neither is one whose two layers have attack times more than 2 seconds apart, since both oscillators share one amplitude envelope and a layer which fades in over several seconds would start at full level with the note; different decay, sustain or release times and different filters are kept. The log names the preset and the keys, e.g. "Skipped 'Feeling Down': 4 layers sound together on key 38; the Deluge has 2 oscillators."; this is checked before anything is written for the preset.
  * Fixed: A zone 40 dB or more below the loudest zone of a synth - often a layer which the source switched off by its volume - played at the full level, since the sample ranges of the Deluge have no level of their own, and could even replace the audible zones.
* TAL Sampler
  * New: Read/write the 3 LFOs routed by the modulation matrix to the master tune, the master volume and the filter cutoff incl. the modulation wheel modulating the amount of such an entry. E.g. an LFO with the rate 0.3 runs at 5.4 Hz and the displayed amount 6 semitones of the master tune is a vibrato of +-600 cents.
  * Fixed: The decay of the envelopes was converted with the time law of the attack and the release, 7.2 x^4 seconds, but TAL-Sampler decays much slower: exponentially towards the sustain level, by 6 dB after 0.35 seconds with the value 0.4 and after 1.35 seconds with 0.6, rendered offline (4.7.2). A decay is now converted to the linear decay which reaches -20 dB at the same moment, 37.1 x^3.75 seconds, and written back with the inverse law.
  * Fixed: The filter was applied to all layers if the first layer is switched through it and to none otherwise, but TAL-Sampler switches each layer through its filter or not. Only the layers which are switched through the filter get it now, and a written preset switches only the layers through it whose samples have a filter. A destination which knows only one filter for the whole preset writes none when the layers differ, as for any other source whose zones differ.
* Teenage Engineering OP-XY
  * Fixed: The key ranges of presets which were saved on the device were read wrong. The device stores only the highest key of each region - a region starts on the key above the region below it - but every region was read as starting on the lowest key of the keyboard, so that all of them overlapped.
* Waldorf Quantum/Iridium
  * New: A warning is logged when the groups of a preset need more oscillators than the maximum number of layers provides, 3 per layer. The groups which do not fit are merged into the last sample map, where entries which overlap alternate on successive notes instead of sounding together; the warning names the preset, the samples which are merged and the number of layers which keeps them apart.
  * New: An oscillator whose samples have no filter while others of the layer have one plays around the filter: it is written with the destination 'VCA', which sends it directly to the amplifier, and read without the filter. A filtered and an unfiltered group are not merged into one oscillator anymore.
  * Fixed: A group whose gain is above 0 dB lost that part of it. The gain of a group is written as the volume of its oscillator, which ends at 0 dB, and it was taken off the entries of the sample map in full. The part above 0 dB now stays in the entries of the sample map. A DecentSampler preset whose two layers are raised by 1.7 and 2.3 dB arrived that much quieter, with the balance between its layers changed.
* Yamaha YSFC
  * New: Read/write the Element LFO of Montage and MODX performances (pitch, amplitude and filter modulation depths, wave form, speed incl. the extended speed). The scaling was measured on a MODX+, e.g. speed 40 is 5.7 Hz and a pitch modulation depth of 127 is +-570 cents.
  * New: Read/write the Part LFO with the destinations Element Level, Pitch and Filter Cutoff, including control boxes which connect the modulation wheel to 'P.LFO Depth 1-3'. It is written instead of the Element LFO since only its depth can be controlled by the wheel. The scaling was measured on a MODX+: speed 41 is 1.8 Hz and the depth curve is very steep, a pitch depth of 64 is +-113 cents, 127 is +-2400 cents.

## 20.3.0

* Many thanks to Douglas Carmichael for plenty of contributions and fixes!
* New: Added support for the E-mu Emulator (1981), the first Emulator (HFE, EMUFD, IMG). Written disks are not yet verified on hardware.
* New: Added support for the E-mu Emax and Emax II (EM1, EB1, EM2, EB2, EM1FD, EM2FD, EZ1, EZ2, IMG, ISO, HFE). Written banks are not yet verified on hardware.
* New: Added support for the sample instruments of the Sequential Prophet X / XL (GRP, ZIP): the instrument folders with their group file and the ZIP archives which the device imports from a USB drive, as written by the mapping utility of 8Dio and by PXToolkit. Reading was verified on a third-party sample pack; written instruments follow the same conventions but are not yet verified on hardware.
* New: If no category could be detected, another attempt is made by using all group and zone names.
* New: The fixed loop cross-fade of the processing options can be set on only the loops which click ('Only loops which click', `-Zlc` together with `-Zl` on the command line). The loops which the note about clicking loops reports get the cross-fade - after they were snapped to zero-crossings, if that is enabled, so only the loops which snapping could not fix - and all other loops keep what they have, including their own cross-fades. Since a cross-fade blends the end of the loop with the audio in front of the loop start, it is limited to the audio which is there. Converted to Waldorf Quantum/Iridium with 8%, Espen Kraft's 'DX Dreams' gets a cross-fade on 18 of its 2,336 loops in 12 presets, where the fixed cross-fade sets all of them, and the notes about clicking loops are gone; without the option the output is unchanged.
* Fixed: That attempt crashed when a group has no name, which e.g. the round-robin groups of an Elektron Tonverk preset do not have: the preset was skipped with 'Cannot invoke "String.split(String)" because the return value of "IGroup.getName()" is null' whenever the file and folder names gave no category, e.g. when converting a single preset file.
* Fixed: The main window had a minimum size of 1280x840 pixels and therefore did not fit onto smaller screens like the 1366x768 pixels of many laptops - it opened larger than the screen and could not be made smaller. The minimum and the initial size of the window are now limited to the visible area of the screen.
* Fixed: 32-bit float samples (e.g. the WAV files which DirectWave writes) were always converted to 16 bit, even though the log announced the 24 bit of the destination format. A float sample is now converted to the highest resolution the destination supports - 24 bit for e.g. SoundFont 2, Bliss, Tonverk, DirectWave and FLAC, 32 bit for ALAC - and keeps its float format for destinations without a restriction, e.g. when only the chunks of a WAV file are updated.
* Fixed: Sample search did only search upwards but not downwards from the current directory.
* Fixed: Ignore very short loops (1-2 samples) stored in WAV sample chunks.
* Fixed: Converting the sample frequency of a sample made seamless loops click at every repeat - with the processing options as well as for a destination which converts it itself (e.g. Waldorf Quantum/Iridium, Yamaha YSFC, Roland MC-707 and MV-8000). The frames behind the loop end are not the frames which are played after it, but the conversion mixed them into the end of the loop, and a loop rarely has a whole number of frames at the new frequency, so its end moved against its waveform. A loop is now converted as the repeating audio it is and stretched to a whole number of frames, which changes its pitch by less than a quarter of a cent for a loop of 4096 frames. Espen Kraft's 'PX Vol. 2 Digital Voices' (1,129 stereo loops, measured in each channel, with the loop end of the SoundFonts read correctly - see SoundFont 2) converted from 48 kHz to 44.1 kHz: 493 of the 2,258 loop channels clicked and 103 do now, as many as at 48 kHz (115); written by the Waldorf Quantum/Iridium destination without processing, 342 of its 1,145 looped sample map entries clicked and 100 do now. Samples without a loop are converted exactly as before.
* Fixed: 'Snap loops to zero-crossings' broke loops which were fine. It moved the loop start and the loop end independently to zero-crossings of the mixed channels, which changes the length of the loop, and applied it whenever the two values came closer together. On the same library it moved 862 of the 1,129 loops and then 613 of the 2,258 loop channels clicked instead of 103. Now only a loop which clicks is moved - to a nearby zero-crossing or to where the waveform continues best, whichever clicks less - and only if that clearly reduces the click, measured in every channel; a loop with a cross-fade is left alone. Now 32 click and none of them was clean before; of the 105 loops of Espen Kraft's 'Digital Collection Vol. 1' without their cross-fades 68 click instead of 94 with the old method. The option is therefore now called 'Snap loops which click'.
* Fixed: 'Trim sample start/end' cut off the last frame of a loop which ends before the end of the sample.
* Fixed: AIFF files with a chunk of an odd length in front of their sound data - e.g. an author chunk of 13 characters - could not be read. The audio system of Java does not skip the pad byte which follows such a chunk and rejects the file, so the conversion failed with 'Could not retrieve audio file format' or wrote the sample as an empty file ('Resetting to invalid mark'). The format and the audio of such a file are now read from its chunks, as they already were for AIFC files. On the test machine this affected the 45 samples of the 'EmptyVessel' factory presets of TAL-Sampler, which now convert to exactly the audio which macOS decodes from them; the other 974 AIFF files convert as before.
* Fixed: A file name could contain a character which a shell or the Windows command processor expands before the file is ever opened - the back-tick, the dollar sign, the semicolon and the percent sign. A converted library is copied to a card, renamed, backed up and read by scripts, and the back-tick substitutes a command, so the E-mu Xtreme Lead 1 preset named "4AM` Flyin'" was written as a preset file and a sample folder which carry it. The apostrophe and the ampersand were already replaced for the same reason, and these four now are as well. The number sign is kept - it is part of almost every note name - and so are the exclamation mark, which only an interactive shell expands, and the tilde, which only expands where it starts a path. Only the names of files and folders are affected: the name a device displays still carries the characters of the source.
* Fixed: The destination was not asked whether it can work with the processing options when converting from the command line - only the graphical interface asked it. A destination which cannot use an option now reports that on the command line as well.
* Fixed: Zones which the source panned hard left and right were combined into stereo samples even when they were not the two channels of one recording. A sound which layers the same mono samples hard panned and detuned against each other - a common way to create a wide pad - became a dual mono file of twice the size and lost the tuning of one of its two layers. Only zones which reference two different samples and share their tuning are combined now, all others are kept as the separate layers they are. The 'Super Pad' of the E-mu Xtreme Lead 1 library for example arrives at the Waldorf Quantum/Iridium as two oscillators panned left and right and detuned by -4 and +4 cent, the way the source has it, instead of one centred oscillator which plays the same sample on both channels.
* Fixed: Two sets of hard panned zones which do not map alike - e.g. two velocity layers, one panned hard left and one hard right - were combined into stereo samples as well. The left and the right zones were paired by their order alone, so a pair could consist of zones with different key or velocity ranges; the two channels of one recording share their key range, root note, velocity range, play range and tuning, and only such pairs are combined now. The name of a combined zone was the part which the names of its two channels share at their start, which is nothing when the channel is marked at the start ('L Piano C3', 'R Piano C3') - every combined zone was then named the same and wrote one and the same sample file, so the patch played a single sample on every key. The shared part is now taken from the end of the names as well, and a name which is not shared at all is kept as the one of the left channel.
* Fixed: A zone whose sample is FLAC or OGG had no play range, so destinations which write one wrote the -1 of an unset range. Every sample format fills the play range of a zone in when the source format does not supply one - the length of the audio - but the FLAC and the OGG reader did not, since neither format stores a root key or loops and there seemed to be nothing to add. Converting FLAC or OGG sources therefore wrote -1 as the sample end into Korg KMP/KSF and Reason SXT (as 0xFFFFFFFF), as the slice start and end of an Akai MPC keygroup, and into the Kontakt NKI; the TAL Sampler sums the length of all zones for its amplitude release, which came out negative and clamped the release to its maximum; SoundFont-style destinations like SFZ and Bitwig left the sample end out altogether. The two readers now fill the play range in like the WAV, AIFF, CAF and NCW readers already do.
* Fixed: The keywords of a preset were matched as parts of words, so a harp got the keyword 'arp', a trumpet 'mpe', a harmonica 'harmonic' and a harpsichord 'chord'. A keyword now has to be a whole word of the name, of the folder names or of the description; the words of a compound name like 'PPG_PadSlow3WaveWideST' count as well. Destinations which write the keywords, e.g. the attributes of a Waldorf Quantum/Iridium patch, no longer show them.
* Fixed: Every word of a folder name which is a keyword was given to all presets in the folder, even when the folder name is the title of a library and not a description of its sounds. All presets of Espen Kraft's 'The Digital Collection' got the keyword 'digital' - a Waldorf Quantum/Iridium shows it as the attribute 'Digital' - the strings of Vol. 6 as well, which were sampled from an Oberheim Matrix-12, an analog synthesizer. Whether a volume got it depended only on how its download folder was named. A folder name now provides keywords only if all of its words are keywords or category names, like 'Digital', 'Mono' or 'Analog Synths', whichever folder is selected as the source. Of 975 presets from 12 libraries, 'digital' was removed from the 367 of the four volumes whose folder names carry the word and of 'PX Vol. 2 Digital Voices', and 'poly' from one preset; no category changed. With 'Category from name prefix' the name of the preset is now checked before the folder names, as documented: 2 of 921 presets change, e.g. 'Flute Pad' in the folder 'STRINGS PADS' is now Pipe instead of Strings.
* Fixed: The name of a folder decided the category of all presets in it even when it is the title of a library, since the longest category keyword wins: 'Prophet' in 'Espen Kraft TAL The digital collection Vol4 Sequential Prophet VS' made synthesizers of 'Bass 1', 'Bells 1', 'Choir 1', 'Organ 1' and 'Piano 1', 'Voices' in 'Espen Kraft PX Vol 2 Digital Voices 43 patches SF2' made vocals of 'D-50 EP Classic' and 'D-50 Dry Organ', and the 'str' of the folder 'Sampler Instruments' of E-mu's 'Planet Earth' (Logic EXS24) made strings of its drum kits. As for the keywords, only a folder name which describes the sound of its content takes part now. The last attempt, which uses the names of the groups and zones, read note names as organs, since the letters and digits of a name were not separated: the 'c3' of the sample 'S_000_060_c3' is the Hammond C3 of the organ category. Now they are separate words. Of 2,521 presets of 26 libraries in 7 formats, 423 changed their category: 321 lost a wrong one and are left without a category when their names carry none, 102 got the one of their names or of a describing folder, like 'Bass 1' Bass and 'Earth Kit 01' Drum. A category keyword inside another word still matches, e.g. 'Prima Domra' is a snare (from 'prima').
* Fixed: 'Wave' was a keyword of the Chip category, so every sound whose name or folder contains it - the wavetable synthesizers Waldorf Microwave, PPG Wave and Korg Wavestation among them - was categorized as Chip unless a longer keyword matched: 27 of the 50 presets in the 'Waldorf MicroWaveXT' folder of Espen Kraft's 'Digital Collection Vol. 7' came out as Chip, e.g. 'MWIIXT Mellow Pad', 'PPG Wavetable Sawmill' of Vol. 1 as well, and 162 of the 214 presets of the 'BlueWave' pack, whose folder carries the word. The Chip category now recognizes Chiptune, Computer, Gameboy, Nintendo, Commodore, Arcade, 8-Bit, Atari, Amiga, C64 and CPU instead.
* Ableton
  * Fixed: A filter whose resonance is not stored in the preset got a resonance of 16,000 on a scale of 0 to 1 - the default of the cutoff frequency had been copied - which a destination like the Waldorf Quantum/Iridium writes as it is; the default is now 0. The amount of the filter envelope (+-72 semitones in Simpler) was read and written with 72 semitones as the full depth of the model instead of its 120, so an envelope of e.g. 36 semitones arrived as one of 60 semitones at a destination which applies the depth of the model.
* Akai MPC
  * Fixed: Writing a sample chunk is now enabled by default. It seems that the MPC is always reading the loop data from the chunk.
  * Fixed: Writing/reading XTY format was off by 1 semitone.
  * Fixed: Writing XTY used a template which had a panning of +13 and a reverb effect. Panning is now centered and the reverb effect has been removed.
  * Fixed: Creator configuration was not always stored.
* Akai MPC500/MPC1000/MPC2500
  * Fixed: The length of a sample was rounded down to whole seconds before it became the release of a one-shot pad, so every one-shot shorter than a second got a release of 0 seconds - which a destination with an amplitude envelope cuts off at note-off - and a longer one a release up to a second too short.
* Akai S900/S950
  * Fixed: The vibrato depth was converted ten times too deep: the full depth of the sampler is 3 semitones, but it was written as a quarter of the 120 semitones of the model, so a program with a vibrato arrived on a Waldorf Iridium with a wobble of the 24 semitones its pitch modulation allows at most.
* Akai S-1000/S-3000
  * New: The octave shift, the stereo level and the stereo pan of a program are converted (also for MESA S3P files). A program which is shifted by one or two octaves was converted at its unshifted pitch; the level (0-99) and the pan (-50..50) of the program in the stereo mix are applied on top of the levels and pans of its key-groups.
* Audiomodern Soundbox
  * Fixed: Every sample position of a pack whose samples are FLAC was lost, which made converted presets silent on some destinations. The positions of a sound are fractions of the length of its sample, and the frame count they were multiplied with was taken from the zone, where only a WAV sample fills it in - for FLAC it was still -1. Every trimmed sample start was dropped and every loop became a loop of zero length at the start of the sample, which e.g. a Waldorf Iridium plays as silence. The frame count now comes from the audio metadata, which every sample format supplies. The packs of the factory corpus hold WAV and were not affected; in the 'Wired' pack, which holds FLAC, 743 of the 1553 zones had such a loop.
  * Fixed: The band-pass and the high-pass of a filter effect were swapped, which silenced converted presets. The plug-in stores the filter type as a juce::dsp::StateVariableTPTFilterType (0 = low-pass, 1 = band-pass, 2 = high-pass) and not in the assumed low-pass/high-pass/band-pass order, so e.g. the high-pass at 62 Hz which the 'Wired' pack puts on many of its pads - a plain rumble filter - became a band-pass at 62 Hz, which removes practically the whole sound. The three types the plug-in has are now read and written with their own indices; a band-rejection, which the plug-in cannot store, is written as its low-pass default.
* Casio FZ
  * Fixed: The levels of the filter envelope were scaled twice: its depth was set to the highest level of its stages, but the stage levels were still taken as fractions of the full range instead of that highest level, so an envelope which peaks below the full range sustained lower than the voice does - at a quarter of the range instead of the half for a peak of 128 and a sustain of 64. The stage levels are now relative to the peak.
* E-mu Emax
  * New: The LFO modulation of the filter cutoff is read and written (the LFO to cutoff amount, 340 cents per step); before, only the vibrato and the tremolo of the LFO were converted.
* E-mu Emulator II
  * New: Writing of Emulator II disks (HFE, EMUIIFD): each multi-sample becomes a preset of the bank, several of them as a library on one disk, with the voices of the key ranges, second voices, loops and the companded audio at 27,777 Hz. The settings of the voices are not decoded and are taken from a voice of the factory library; the operating system is copied from a system file or a disk image named in the settings. Not yet verified on hardware.
  * New: Bank files (EII) are read: the bank memory alone, without the operating system, as the Sound Designer software of 1985 received it from the sampler, as the EMXP tools extract and write it and as Arturia's Emulator II V imports it.
  * New: The settings of the voices are converted: the 4-pole low-pass filter with cutoff, Q, keyboard tracking, envelope and velocity amount, the amplitude envelope with its velocity amounts on the level and the attack, the LFO with rate, delay and its depths on pitch, filter and level, the fine tuning and the level. The bytes hold them the way the playback engine uses them - velocity tables, envelope counters, pointers into depth tables - and were decoded by aligning 9,563 voice records of the factory and OMI libraries with the SoundFont conversions which EMXP made of the same banks; read from the disk and read from those SoundFonts, the 512 presets of the factory library agree on 96-99% of their cutoffs, envelope times, sustains, velocity depths, tunings and levels (the rest are EMXP's own quirks). The chorus of a voice is not converted.
  * Fixed: Disks written by the sampler itself could not be read at all - only images which the HxC tools generated from raw dumps. The Emulator II writes the header and the data field of a track separately and the data field starts half a byte earlier than the published track description says, which the byte-aligned decoder never found. The decoder now works on the flux pulses and re-synchronizes on each mark; all 160 tracks of each of the 90 factory disks decode with valid checksums, and the older images still do.
  * Fixed: Every converted preset was an octave too low and shifted by ten keys. The key map was read with the lowest key at MIDI note 26 and the transposition value 0x0E as unity; the six voices of the factory disk 'Grand Piano', whose names state their pitch, prove the lowest key to be C2 (36) and the unity value to be 0x10.
  * Fixed: Only the working copy of the selected preset was read, so a disk with several presets gave one of them and a disk whose selected preset was empty gave nothing. The preset records are now decoded - the factory disks hold up to 18 presets and 605 in total instead of 84 - including the second voice which a key range can play, which becomes a second group.
  * Fixed: The loop of every voice was converted whether it was switched on or not, so plucked and struck voices looped their first period. The loop flag is now read; the loop of a voice may reach beyond its sample end, which the memory slot of the voice reserves room for, and the audio is read up to the end of the loop.
  * Fixed: A voice whose audio reaches beyond the end of the disk was skipped with a note; the audio which is on the disk is now used.
  * Fixed: Nearly every looped voice lost its loop, and with it the end of its audio. The loop switch is bit 2 of the voice flags and not bit 1, and the field which was read as the sample end is the loop start: on the Emulator II the loop is the end of a voice - the audio in front of it plays once, the loop repeats. 3,311 of the 3,848 voices of the factory library are looped and the reading agrees with the playback counters which the sampler stores next to the fields on all of them; before, 274 voices looped their beginning and all others ended at their loop start. Voices which start their playback later than their memory begins - the sustain-only layers of the stacked strings - and voices which are windows into a recording they share ('Mallet Cymbals') are read as the sampler plays them.
  * Fixed: A bank was reported to continue on another disk when a voice reached beyond the disk. The sampler saves 485,888 bytes of bank memory, from its address 0x9600 to the end of its 512 KB, and the last 8,704 bytes of the bank region of a disk are always blank - they were read as audio. A voice which was sampled into the memory behind that - 124 voices on 32 of the 90 factory disks - is cut there and noted; the rest of its audio is on no disk, a bank on two disks does not exist.
  * Fixed: The presets behind a preset whose name holds characters outside ASCII were lost - the copyright presets with which the Northstar and OMI libraries sign their banks ('p&c© 1986 N*') stopped the reading of the preset chain, which cost 142 of the 1,481 banks of the community library 792 presets ('Bamboo Flute Fx': 2 of 10). A preset record is now recognised by its structure (header and key ranges) and the names are decoded with the Mac Roman characters which the Sound Designer software wrote; a stray control character at the end of a name no longer turns a voice into 'Voice n'. Voices which no preset plays are no longer counted in the note about the bank memory.
  * Fixed: Written disks laid the loop out the same wrong way and flagged voices without a loop as looped. The audio of a voice is now written up to the end of its loop and the records match the factory library; still not verified on hardware.
  * Fixed: The end of a loop lay one frame behind the audio of its voice. A voice stores the loop start and the loop length - the number of frames of the loop, whose last frame is also the last frame of the voice - but the start plus the length was taken as the last frame of the loop. Written disks dropped that last frame from the audio and stored a loop one frame shorter than the source loop.
* E-mu Emulator III
  * New: The 'Reverse Playback' flag of a sample is now read and applied to its zones.
  * New: The tremolo (LFO to VCA) and the LFO modulation of the filter cutoff are read; the Emulator III documentation gives no depth for a full amount, so they are scaled like the LFO depths of the Emax, whose steps are known. The vibrato was read but never written: the shape, the rate, the delay and the three amounts of the LFO are now written as well, so a conversion between Emulator III banks keeps them.
  * Fixed: Every loop was read one frame too long, which makes a seamless loop click in the converted preset. The loop end of a sample is stored as the last frame of the loop, and one frame was added to it. That frame had been found by measuring the step from the loop end to the loop start, which is smallest one frame too late since a seamless loop repeats its first frame behind its last one; the curvature across the seam is smallest at the stored frame itself (library CD-ROMs 'ESI-32 General MIDI' and 'Analog Odyssey', 300 loops each).
  * Fixed: Forward/backward ('fwd/bkwd') loops of Emulator III banks were lost. The loop type of a sample is a 2 bit field - 0: off, 1: forward, 2: forward/backward - and only the forward bit was tested, so a forward/backward sample was converted as not looped at all. Such loops are now read as alternating loops, which destinations that support them play as intended (e.g. TAL Sampler as a ping-pong loop). The field layout was verified against the sampler's OS 2.42 firmware; only the original Emulator III knows this loop type, the Emulator IIIX and ESI have dropped it.
* E-mu Emulator IV
  * New: The velocity to filter cutoff modulation (the velocity to filter frequency cord, slot 4 of the EOS default cord set) is read and written.
  * Fixed: Every loop was read one frame too long, which makes a seamless loop click in the converted preset - the same mistake as for the Emulator III, whose sample structure the format uses. The curvature across the loop seam is smallest at the stored frame for 261 of 300 loops of the 'Analogia' CD-ROM. Reading a factory bank and writing it again now reproduces its loop positions exactly; before, every loop end grew by one frame.
* E-mu Emulator X
  * New: The velocity to VCF attack amount of a voice is read: the low nibble of the byte whose high nibble holds the velocity to VCA attack amount, set on exactly the 199 factory voices whose VCF attack table varies with the velocity.
  * New: The velocity to filter cutoff modulation cord is read and written.
  * New: A written voice carries the fine tuning, the level and the velocity to level amount of its zone instead of the ones of the template voice, which played every voice about 6 dB down and without velocity sensitivity. The 16 entries of the level table run linearly from the level at the highest velocity to the one at the lowest, as the sampler fills them on all 2,935 factory voices with a velocity range. The other settings of a voice are still taken from the template.
  * Fixed: Every loop was read one frame too long and written one frame too short. The loop end of the model is the last frame of the loop, but it was handled as the frame behind the loop. The header of a sample stores the last frame of the loop and its marker trailer the frame behind it, which is what the sample files of the factory banks hold: all 2002 looped samples written from the 'Vintage Keys' bank now match them, and the curvature across the loop seams of that bank is smallest at the stored frame.
* Elektron Tonverk Preset
  * Fixed: A sample which could not be found was reported once for every key-zone which is cut out of it - a Multi preset which spreads one WAV file across the keyboard gave a dozen identical lines. A missing sample is now reported once per preset, and a preset none of whose samples could be found is reported as skipped.
  * Fixed: The samples which alternate on successive notes within one velocity layer (round robins) were converted as layers which sound at the same time - the five round robins of a key became five stacked layers, which e.g. the Waldorf Quantum/Iridium spread over three oscillators and played three at once on the lowest keys. Also for elmulti files.
* Logic EXS24
  * Fixed: Instruments which are stored in the big-endian variant of the format could not be read at all - the log only said 'Unknown magic tag'. Those files flag the type byte of a block with 0x80 and additionally set bit 15 of its size, so the very first block was read 32,768 bytes too long and swallowed all of the following ones. The flag is now masked out and such an instrument reads completely: e.g. the 'Muted Electric Bass' and 'Muted Electric Guitar' instruments of the Logic library give their 218 and 125 zones with their groups, velocity ranges, loops, envelopes and filter.
  * Fixed: An instrument whose zones share their samples never finished being analysed. The sample file of a zone was searched for, opened and - if it is compressed - decoded again for every single zone, and Logic instruments with consolidated samples map all of their zones into one file: the 'Erhu' instrument of the Logic library has 6,083 zones which all play one 17 minute AAC-compressed CAF file, which meant 6,083 decodes of the same audio. Each sample of an instrument is now looked up and read once, which converts that instrument in about a minute; a sample which cannot be found is likewise reported once instead of once per zone.
  * Fixed: A block of type 5, which Logic writes behind the parameters block of some instruments, was reported as an unknown block type. It holds tagged records of float values which do not belong to the multi-sample and is now skipped silently.
* NI Kontakt
  * Fixed: Fixed a null pointer exception reading Kontakt 1 NKIs which was introduced in 20.2.
  * Fixed: Prevent adding duplicated website info to metadata description (reading Kontakt 2 - 4.2).
  * Fixed: An instrument with the 'Wave' icon - the waveform, Kontakt's generic icon of a sampled sound - was categorized as Chip. Like an instrument with the 'New' icon it is now categorized from its name and folder.
* Renoise
  * New: The 'Map key to pitch' switch of a sample is read and written. A drum kit whose samples do not follow the key was converted as a chromatic instrument, and the switch was always written as on.
* Roland S-10 Series
  * Fixed: The vibrato depth was converted as if the full depth of the model were 2 octaves instead of 10, five times too deep, and a layer which is enabled for the vibrato kept the full depth of 10 octaves when the performance parameters of the disk are missing.
* Roland SP-404MK2
  * Fixed: The loop of a pad which loops the whole sample ended one frame behind the sample, e.g. 0..144000 for a sample of 144000 frames. It ends at the last frame of the sample now.
* Roland MC-707/MC-101
  * New: The pitch key follow of a partial (100 = chromatic, 0 = the same pitch on every key) is read and written, and the keys of a written drum kit which play a zone without key tracking all get the pitch of its root key.
  * Fixed: A stereo sample was read and written with its two channels interleaved, but the project stores all frames of the left channel followed by all frames of the right channel. Every stereo sample of a read project therefore played at double speed, an octave up and twice in a row - the left channel, then the right one - which the audition of the Contents dialog played as two notes for every tone of the VHS Soundpack, and a written project would have played its samples the same way on the device. Both directions now use the layout of the device. Roland's own projects store every sample in stereo; a project recorded on the device stores mono samples, which were not affected.
  * Fixed: The key range, the velocity range and the switch of the partials of a tone were not read, so every partial covered the whole keyboard: a keyboard split - 'VHS 4LAY PIANO1' of the VHS Soundpack puts four piano samples on partials with the ranges C-2..C2, C#2..G2, G#2..D3 and D#3..G8 - arrived as four layers which all sound on every key, which is also what the audition of the Contents dialog played, and a switched-off partial which kept its wave played as well. The keyboard table of the tone (one 12-byte row per partial with its switch, key range and velocity range) is now read: a switched-off partial is skipped and the zones of a partial are limited to its key range.
* Roland ZEN-Core
  * New: The pitch key follow of a partial is read and written - the same field as on the MC-707, 100 = chromatic in all templates. A drum zone was converted as chromatic and written to follow the keyboard.
  * Fixed: Loops were read one frame too long, and written one frame too short unless the seam search moved their end. The engine loops from the loop start up to the frame before the end point (measured on the hardware), while the end of a loop in this application is its last frame. On the loops of samples exported by a FANTOM-0 the curvature across the loop seam was smallest one frame before the end which was read and is smallest at it now; a loop ending at frame 29999 is written with the end point 30000 instead of 29999.
  * Fixed: Every loop was read one frame too long and written one frame too short. Kontakt stores a loop as its start and its length - the number of frames of the loop - but the start plus the length was taken as the last frame. Reading the Kontakt, Logic EXS24 and TAL-Sampler editions of the BlueWave library, which use the same samples, gave loop ends one frame behind the other two editions for 3557 of the 3634 zones of the 'Raw_Osc' instruments; now all three agree, and the curvature across the loop seams is smallest at the end which is read.
  * Fixed: The switch and the key range of the partials of a tone were not read, only their velocity range: a switched-off partial which kept its wave played, and a partial with a key range covered the whole keyboard. The keyboard table is one 12-byte row per partial starting at 0x98 (switch, key range, velocity range), which also explains why its switch byte seemed to belong to the next partial.
  * Fixed: The samples of sample packs which store their WAV files scrambled, e.g. the '02_Melodic' pack, were read as noise. Such a sample holds a complete WAV file like the ones of Roland's SVZ Sample Converter, but every byte of it is substituted - with one law for the low and one for the high bytes of the 16-bit samples - and it was taken for raw audio behind a longer header. The WAV file is now decoded and read like the converter's.
* SFZ
  * New: The modulation of the filter cutoff by the modulation wheel is read and written (cutoff_oncc1 or cutoff_cc1, in cent).
  * New: Opcode groups are now aggregated to group and global level.
  * New: The 'transpose' opcode is read; it was ignored, so a region which is transposed by whole semitones played at the wrong pitch (75 of the 1,787 SFZ files on the test machine use it). When writing, whole semitones go into 'transpose' and only the remainder into 'tune', whose range the specification limits to one semitone.
  * Fixed: Unused opcodes were not logged.
  * Fixed: The key tracking of the filter ('fil_keytrack') was read and written with 1,200 as the full tracking. The opcode is in cent per key, so 100 is the cutoff following the keyboard one to one, which is what the model calls full tracking: a fully tracked filter of an SFZ from another tool arrived with 8 % tracking, e.g. on a Waldorf Iridium. SFZ to SFZ conversions are unchanged.
  * Fixed: The depth of the pitch LFO ('pitchlfo_depth') and of the filter LFO ('fillfo_depth') was read and written with 1,200 cent as the full depth of the model, while the pitch and filter envelopes and every other format use the 12,000 cent of IEnvelope.MAX_ENVELOPE_DEPTH - the law with which the Waldorf Quantum/Iridium destination was verified on the device. A vibrato of 50 cent therefore arrived on an Iridium as one of 500 cent and a filter LFO of 600 cent as one of 60 semitones. The depths are now read and written in the unit of the model, limited to the +-1,200 cent of the opcodes when written; SFZ to SFZ conversions are unchanged.
* Sample Files
  * New: The 'Pitch' switch of a zone is read and written: a zone with the switch off plays its sample at the same pitch on every key (e.g. a drum) and was converted as a chromatic instrument - 644 of the 66,392 zones of the DSF E-mu Proteus library have it off - and every written zone had it on. The transposition of the instrument is read as well.
  * Fixed: Sub-folders were scanned once for each of the configured sample file types and every scan converted the multi-samples it found again - with all six types enabled, a folder one level below the source folder gave six copies of its multi-sample and a folder two levels below 36. The folders are now listed once and the files are sorted into their types afterwards, which also stops the report of a type of which a folder holds no file at all ('Detected 0 CAF (*.caf) files.').
  * Fixed: Only the first multi-sample of a folder was converted, so a folder which holds sample files of several of the configured types - e.g. both WAV and AIFF files - lost all but the first of them.
* SoundFont 2
  * Fixed: Every loop was one frame too long when reading and one frame too short when writing. The loop end of a SoundFont is the first frame behind the loop, the loop end of all other formats and of this application is the last frame of the loop, but the value was taken over unchanged in both directions. A loop which is seamless in the SoundFont therefore clicked at every repeat after the conversion: of the 2,254 loops of Espen Kraft's 'PX Vol. 2 Digital Voices', 1,023 did so in a plain conversion to WAV files and 115 do now, about as many as the SoundFonts themselves contain. A written SoundFont plays its loops correctly now as well - fluidsynth played a loop of whole sine periods with a glitch at every repeat before and plays it seamlessly now.
  * Fixed: 24-bit samples were missing the padding byte in case that the number of samples were uneven. This made reading the created SF2 file fail in some tools (e.g. Polyphone).
  * Fixed: The specification version is now set to 2.04 if 24-bit samples are used otherwise it is still 2.01. This prevented 24-bit files to be loaded in Viena.
  * Fixed: Set bank and program number for the closing EOP preset to 0 (was 255) to comply with specification.
  * Fixed: Written SoundFonts were silent at full velocity in players which apply modulators (e.g. FL Studio, fluidsynth). The velocity to volume modulator was written with the positive direction, which attenuates by the full 96 dB at velocity 127 and not at all at velocity 0, so only the softest notes were audible - the velocity to filter cutoff modulator was inverted the same way. Both are now written with the negative direction of the default modulators of the SoundFont specification; the volume one thereby also supersedes that default, so a source without velocity sensitivity no longer falls back to the full sensitivity of the default.
  * Fixed: The key range and the velocity range were written behind the panning and tuning generators of a zone. The SoundFont specification requires them to be the first two generators, and players which enforce this (e.g. fluidsynth) discarded them, so every zone played on all keys.
  * Fixed: Negative modulator amounts, e.g. of a velocity to filter cutoff modulator, were read as large positive numbers, and the direction of a velocity modulator was ignored when reading.
  * Fixed: The coarse offset generators of a zone - sample start, sample end, loop start and loop end in units of 32768 frames - were ignored when reading, so a play range or loop which begins beyond the first 32768 frames of a sample was placed 32768 frames (or a multiple) too early, e.g. the loops of the E-mu library SoundFonts which EMXP writes.
  * Fixed: The modulators of the global zone of an instrument or preset were ignored - only the modulators of the zone itself were read - so e.g. the velocity to volume and velocity to cutoff amounts of SoundFonts which keep them in the global zone (again the EMXP conversions of the E-mu libraries) were lost.
  * Fixed: The depth of the vibrato LFO ('vibLfoToPitch') was read and written with 1,200 cent as the full depth of the model instead of the 12,000 cent which the modulation envelope of the same file and every other format use, so a SoundFont vibrato arrived ten times too deep at a destination which applies the depth of the model - a 50 cent vibrato as 500 cent on a Waldorf Iridium. SoundFont to SoundFont conversions are unchanged.
* Synclavier Regen
  * Fixed: Partials which are muted in the editor were converted as layers. The editor keeps the samples of a muted partial in the timbre, so e.g. the switched-off sub-octave pulse of 'Prodigy Pad' (Starsky's Prodigy) became the first layer - and since it has no release time, destinations with one amplitude envelope per preset (e.g. Waldorf Iridium/Quantum) got an instant release instead of the 3.5 seconds of the pad. Only the active partials are converted now - those which carry a volume line, which is also how the device builds the active-partial mask of its timbre index.
  * Fixed: The contour of the note filter envelope was lost: only its peak level was read, the start level and the end level which the release heads to were ignored, and no sustain level was set - so destinations which default a missing sustain to the full level (e.g. Waldorf Iridium/Quantum) kept the filter at its peak for the whole note; none of the 26 filter envelopes of 'Starsky's Prodigy' ever decayed there. The three levels are octaves relative to the cutoff, which is the sustain level of the contour (Regen manual, 'Filter Envelope'); they are now read and written completely, and a contour which reaches below the cutoff is re-based so that the envelope of the model can carry it.
* TAL Sampler
  * Fixed: The cross-fade of a loop was ignored when reading and always written as 0. TAL-Sampler stores it in the attribute 'fadeinsamples', which despite its name is not a fade-in but the cross-fade relative to the length of the loop, ending at the loop end, and plays its loops with it - 104 of the 105 loops of Espen Kraft's 'Digital Collection Vol. 1' have one of 55% to 100%. Without it the loops wrapped with an audible click, e.g. in the presets converted for the Waldorf Iridium, which plays the cross-fade from its sample map. The cross-fade is now read and written.
  * Fixed: A preset without a velocity range - e.g. all 138 presets of Espen Kraft's 'Digital Collection Vol. 1' - was read with the velocity range -1 to -1, and most destinations wrote it as it was: Waldorf Quantum/Iridium, Bliss and Omnisphere wrote -1, Yamaha YSFC 255, E-mu Emulator IV and Emulator X 0 to 0, E-mu Emulator III and Roland MV-8000 1 to 1, Kurzweil played the sample only up to velocity 15, Synclavier Regen closed the velocity window and 1010music blackbox and bento did not write the preset at all. A missing key or velocity range now covers the full range.
  * Fixed: The name of a preset was taken from the 'programname' attribute inside the file instead of from the file name. TAL Sampler lists its presets by file name, and the attribute keeps the name the program was saved under, which the producer of a pack often changes afterwards by renaming the file - Espen Kraft's 'Vol. 7 Super Hybrid' prefixes the synthesizer the samples come from ('MM Bass 13.talsmpl' holds the program name 'Bass 13'), so 65 of its 99 presets lost that part of their name and the presets of its three synthesizers collided under one name.
  * Fixed: The amount of the filter envelope was read and written as if 0 were no modulation, but TAL-Sampler stores it bipolar with 0.5 as 0 % - the value the plug-in shows as '0.00 %'. Every preset whose filter envelope is turned off was therefore converted with a filter envelope of +50 % (209 of the 391 presets with a filter on the test machine), and a negative amount became a positive one. With the instant filter release of the plug-in's default and a low cutoff this snapped the filter shut at every note-off: 'MWIIXT MKS Strings' of Espen Kraft's 'Vol. 7 Super Hybrid' stopped the moment a key was released on a Waldorf Iridium, whatever its 6 second amplitude release said.
  * Fixed: The times of the envelopes were scaled with the average length of the samples, so the same envelope came out differently with different samples, and far off: the amplitude release of 'MWIIXT MKS Strings' (0.59) was written as 6.18 seconds and its attack (0.336) as 3.52 seconds. TAL-Sampler plays a stage of the value x in 7.2 x^4 seconds whatever the samples are - measured by rendering the plug-in (4.7.2) offline: the release values 0.4, 0.6, 0.8 and 1.0 fade a note out in 0.19, 0.93, 2.95 and 7.2 seconds, and the attack follows the same law. The preset above now gets a release of 0.87 seconds and an attack of 0.09 seconds, which is what the plug-in plays.
  * Fixed: Samples were only looked up at the path stored in the preset, appended to the folder of the preset: an absolute path was therefore never found, and on macOS and Linux, where the back-slash does not separate folders, no path of Windows either. A sample which is not at its path is now looked up by its file name next to the preset and in the folders below it, where packs keep their samples. Of 1,602 presets on the test machine 29 lost samples this way and all of them find them now: the 25 presets of the 'SOURCE Sample Pack 1' reference all their samples like `..\SOURCE\SoundFont\0- LEAD Source Triangl-0-C1.wav`, and `String 1` of Espen Kraft's `Vol. 4 Sequential Prophet VS` stores its samples as `F:\Nuendo\000007 Prophet VS\Samples\STRINGS\String 1 C3.wav` - they lie next to it - and was not converted at all.
  * Fixed: The transpose of a layer was read as a tuning of its samples, but TAL-Sampler adds it to the played note before it looks up the zone which plays that note. Both layers of Espen Kraft's 'T1000 Strings' ('Digital Collection Vol. 6') are transposed by -24 semi-tones, so the key C3 plays the zone of C1 as it plays C1 - the conversion played the zone of C3 two octaves lower instead, at a quarter of the speed of its sample, which sounds slowed down and unnatural. The zones of a transposed layer are now moved on the keyboard by the transpose: rendered offline with the plug-in (4.7.2), the preset with its zones moved by 24 keys and without the transpose plays the keys G1, G2, G3 and G4 identically to the original, sample for sample. 234 of the 1,644 programs in the TAL-Sampler libraries on the test machine transpose a layer, mostly by an octave.
  * Fixed: The panning and the volume of a layer were not read. 'T1000 Strings' plays its two layers detuned against each other and panned 70 % left and 81 % right, the conversion put both into the centre; 171 of the 1,644 programs pan a layer, and 303 of the 431 programs with more than one layer give their layers different volumes. The volume is read with the law which the plug-in displays, 40 log(2x) dB - 0.5 is 0 dB and 1.0 is +12 dB; measured, 0.25 plays 11.9 dB quieter than 0.5. A layer with the volume 0 keeps the level of its zones, since it is only heard through a modulation of its volume.
  * Fixed: The volume of a sample was read and written as if 0.353 were -12 dB and 1.0 were +6 dB, but TAL-Sampler plays it as a linear amplitude factor: 0.7843 is 0 dB, 0.353 is -6.9 dB and 1.0 - the volume of every sample in Espen Kraft's libraries - is +2.1 dB (rendered offline at eight volumes, within 0.01 dB). The main volume of a program, 40 log(2x) dB like the volume of a layer, was not read at all, although it balances the presets of a library: Espen Kraft sets 'Kawai PHM Digi StringChoir' of 'Digital Collection Vol. 1' to -1.1 dB and 'D-50 Subdude Reso Pad' to +6.3 dB, so converted, the first played 5.0 dB louder than in TAL-Sampler and the second 2.4 dB quieter. Of the 598 presets of the eight volumes the typical one was 3.9 dB too loud, 338 by 3 to 7.6 dB, and 43 were up to 4.8 dB too quiet. Both are now read with the laws of the plug-in. When writing, the volume of a sample reaches only +2.1 dB, so the main volume and then the volume of the layers carry the gain above it, up to +26 dB: written again as a TAL-Sampler preset, 'D-50 Subdude Reso Pad' played 12.9 dB quieter than the original and now plays within 0.04 dB of it.
  * New: A modulation of the filter cutoff by the modulation wheel - an entry of the modulation matrix with the source MW on the cutoff - is read and written. Espen Kraft's 'Vol. 7 Super Hybrid' builds its seven string presets on it: their filter is closed until the wheel opens it, so converted without the routing they stay closed.
* Waldorf Quantum/Iridium
  * New: The modulation of the filter cutoff by the modulation wheel is read and written, with the source Wheel on the destination Filter1 Cutoff. The written slots of the matrix are now filled from the first one, the wheel first and then the pitch envelopes, the vibrato, the tremolo and the filter LFO, so a preset shows its modulations at the top of its matrix page - previously each modulation had a fixed slot and a preset with only a wheel showed it in the slot 7. The amount is the share of the range of the filter which the wheel at its top adds to the cutoff, which is how the device applies it (Iridium MK2 firmware 4.0.6); 291 of the 1,787 factory patches of an Iridium MK2 route the wheel to the cutoff this way.
  * New: The Author and Bank options only take as much text as the device shows completely. Its Load Patch page shows the bank and the author of a preset in a narrow column and leaves out what does not fit - of the bank 'Digital Collection Vintage' only 'Digital Collection Vinta'. The font is proportional, so the width of the text is measured with the widths of the characters of its DIN font instead of counting characters: 'Digital Vintage Voices' (22 characters) fits, 'DW-8000 Breathy Breakup Pad' is cut after 20. On the command line a value which is too wide is reported with the part the device would show.
  * New: The volume and the pan of the whole timbre (TBPIVolume, an attenuation in dB, and TBPIPan, -63..63) are read and applied on top of the settings of the partials; a timbre which the editor turned down - by up to 16 dB in the Studio G Dallas library - was converted at full level.
  * New: The 'Use a second layer' option became 'Maximum number of layers' with 1 to 4 layers. With 3 or 4 layers a source with more than 6 groups is written with up to 9 or 12 multi-samples in the layout of the MK2 generation: the layer count 2, the format version 15 and always four stored layers, of which the unused ones are switched off, exactly as the Iridium MK2 stores its own patches (304 files of the corpus). The loader of the device clears the file offsets of the layers 3 and 4 in files up to the version 14, which is why four layers need the version 15; the first generation of the instruments holds two layers (its manuals) and cannot play such a file. Verified on an Iridium MK2 (OS 4.0.6): a written 4-layer patch with one sample pitch per layer plays all four pitches, a 3-layer patch with its switched-off fourth layer plays its three. Only as many layers as the groups need are used, so a source with up to 6 groups is still written as the 2-layer patch which every instrument of the family plays. The samples of all later layers are named in the first layer for the importer of the device. A setting of the old option is taken over.
  * New: Round robins are written into one sample map. Entries of a map which overlap in key and velocity alternate on successive notes on the device, which is exactly a round robin; the zones of a round robin were spread over separate oscillators as if they were stacked layers, so all of them sounded at once on every note. When reading, overlapping entries of a map become a round robin. The device has no random selection, so random zones alternate as well.
  * New: A monophonic source is written with the mono mode of the patch (PolyMonoMode), which is read back as well. A source with a polyphony of 1 is written with it too, and a patch in the mono mode is read with a polyphony of 1.
  * New: The modulation of the filter cutoff by a low frequency oscillator is read and written, with LFO 3 on the destination Filter1 Cutoff. The device adds the amount to the cutoff without squaring it, and the full amount covers the whole range of the filter, 135 semitones (Iridium MK2 firmware 4.0.6). Verified on an Iridium MK2: +8.89 % moves the cutoff by an octave.
  * New: The portamento of a source is written as the glide of the patch and read back. The device glides for 2 x GlideRate^2 seconds, the same time for every interval (Iridium MK2 firmware 4.0.6), which is what the portamento time of a source means; a legato source uses the glide type Legato. Verified on an Iridium MK2: a glide of 1 second takes 1.000 seconds over 2 and over 4 semitones.
  * New: A key tracking other than 100 % which all key-tracked zones of a group share is written as the key tracking of their oscillator instead of 100 %.
  * New: The key window of an oscillator (Osc{i}MinNote/MaxNote) is applied when reading: a zone outside of it is silent on the device and is dropped, a zone across its edge is cut at it.
  * New: The volume, the gain and the panning of a layer (LayerVolume, LayerGain, LayerPan) are applied to the zones of the layer when reading. A layer at a LayerVolume of 0.81 - the value of one of the factory patches - is 3.7 dB quieter than its oscillators say. The laws come from the firmware of the Iridium MK2: LayerVolume follows the law of the oscillator volume (40 x log10), LayerGain adds 0 to 24 dB.
  * New: A sample map with more than 1024 entries is reported. The device stores at most 1024 entries per map and drops every further one with the error 'Number of entries in sample map exceeded' (Iridium MK2 firmware 4.0.6).
  * Fixed: A key map whose zones overlap was split across oscillators, which left each of them with a hole. The zones of a group are separated into layers when they overlap in key and velocity, since that is what a stack looks like - but a source sometimes gives the zones of one key map ranges which overlap slightly: the E-mu Xtreme Lead 1 'Air Age' maps its lowest sample up to key 54 while the next one starts at 43. Its five zones were spread over two oscillators, the first of which was then silent from key 55 to 71, the middle of the keyboard. Zones whose root notes and lower key limits both rise from zone to zone are now kept as the one map they are; a stack does not look like that, because its layers sound on the same notes and therefore share their lower key limit. Checked against the 1,670 groups of more than one zone in eight banks of the E-mu Xtreme Lead 1 and Planet Earth libraries: of the 570 whose zones overlap, 17 are key maps by this rule, and not one of them holds two zones with the same key range.
  * Fixed: Groups which never sound at the same time were spread over the oscillators, and a source which keeps its round robins in separate groups was played with several of them at once. An SFZ file with one group per round-robin position put positions 1 and 2 on the first two oscillators, which sound on every note, and cycled only the remaining positions on the third; the Elektron Tonverk presets with round robins went the same way. Zones which never sound together - velocity layers, round robins and key ranges which follow each other - now share one sample map and one oscillator: the device selects the entry by key and velocity and alternates the entries which overlap. Only zones which do sound together on the same note, a stack of layers, still get an oscillator each, and so do groups which differ in their panning or key tracking, which only an oscillator can hold.
  * Fixed: Zones which only sound on note-off (release samples) were written into the sample maps and sounded on note-on, stacked on the attack samples. The device has no release trigger for a sample map, so they are skipped now, which the log reports.
  * Fixed: The attributes of a patch were written in the spelling of their source - the keywords of the analysis in lower case ('arp', 'digital'), the tags of a source pack in capitals ('KEYS', 'VINTAGE') - so the device listed 'KEYS', 'Keys' and 'keys' as three filter entries which each found a part of the sounds. Every attribute is now written in the spelling of the factory sound sets ('Keys', 'Pad', 'Arp', 'FX'; 'Atmo' for 'atmospheric', 'Drum' for 'DRUMS'), and a word the factory sets do not use is capitalized ('Vintage', 'Dark'). On a card with 1,220 converted presets 498 carried at least one attribute in another spelling.
  * Fixed: A multi-sample without a zone which sounds on note-on - e.g. one of which no sample could be found - stopped the writing of its patch with 'Index 0 out of bounds for length 0'. It is now skipped with a note, like the SFZ, Kontakt and Maschine destinations do.
  * Fixed: 'Snap loops which click' did not remove the loop click when the source was not recorded at 44.1 kHz. The loops were snapped in the processing stage, but this format re-samples to 44.1 kHz afterwards, which moves every boundary off the zero-crossing it was snapped to. The up-sampling is now done first: 'always re-sample' is enabled, which the processing line of the log reports. Measured over one bank of the E-mu Xtreme Lead 1 library, whose samples are recorded between 25 and 32 kHz: across its 333 loops of 4096 frames or more the jump at the loop wrap drops from 4.57% to 2.14% of the sample level on average, the loops which jump by more than a tenth of the level fall from 63 to 15, 142 loops improve and 21 get worse. On the 'Shaku High', whose 0.9 second pad loop thumped once per repeat, that loop goes from 14.4% to 0.2%. A loop shorter than 4096 frames is still left alone, since snapping a loop of a few frames would change its pitch.
  * Fixed: A preset could play every key with the same pitch. The sample maps were written without the line feed and the NUL byte with which the device ends every map it writes, and the device does not stop reading a map at its length: it appended the digits which followed the map in its memory to the Track Pitch flag of the last entry - presets which an Iridium MK2 saved again carry values such as 10, 19 or 1000000 there instead of 1. Such an entry no longer tracks the keyboard; 6 of 12 converted single-sample presets of one pack were affected, and which ones depended on the memory of the device and not on the files. Every sample map now ends like the maps of the device.
  * Fixed: Nearly every sample start and loop point was one frame early on the device, and a loop which starts at the beginning of its sample was one frame short. The positions of a sample map are fractions of the sample, and the firmware converts them with the last frame as 1.0 - frame = (int) (0.001 + (frames - 1) x fraction) in single precision - while they were written and read as fractions of the number of frames. They are now written as the middle of the frame on that scale, which the device converts into exactly the intended frame, and read the way the device converts them. The sample end is written as the last frame, which the device plays.
  * Fixed: A key or velocity range which the source did not set was written into the sample map as -1, which the device takes over as the range of the entry, so the entry never played - it had to be set to 0-127 on the device. Such a range is now written as the full range, as the distribution of the zones across the layers already assumed. The lowest velocity of a range is written as 0 instead of 1, like in the patches of the device, since the device plays a very soft note with the velocity 0.
  * Fixed: A velocity which is written as a fraction of the range (0.5 instead of 63), which the device accepts, stopped the reading of the patch with a number format error. It is now read the way the device reads it.
  * Fixed: The cutoff of the filter was written with the normalized parameter value as its display text, so the device listed a patch with a cutoff of e.g. 61.7 Hz as '0.2592 Hz'. A cutoff at the top of the range of the model (20,000 Hz) also wrote a parameter value slightly above the 1.0 the device expects; it is now limited to the 19,912.2 Hz of the device.
  * Fixed: Pitch envelopes and vibratos were written far too shallow and read far too deep. The device squares the amount of a matrix slot which modulates a pitch before it applies it, keeping its sign, and multiplies the result with 24 semitones (Iridium MK2 firmware 4.0.6): an amount of 50 % raises the pitch by 6 semitones, not by 12, and the amount which was written for a vibrato of 50 cents plays one of about 1 cent. The amounts are now written and read with the law of the device. The vibratos which the factory patches put on the modulation wheel, 11 to 20 %, are 29 to 96 cents with it. Verified on an Iridium MK2 (OS 4.0.6): an oscillator modulated at +50 % plays 6.00 semitones above an unmodulated one, and a converted vibrato of 50 cents swings +/-49.97 cents, where the previous conversion swings +/-1.04 cents.
  * Fixed: Every attack, decay and release was played 60 ms shorter than the source asked for, and a stage shorter than 60 ms was written as instant. The sound engine plays the value x of such a stage as 60 x 10^(3 (x - 1)) - 0.06 seconds, while the display of the device shows 60 x 10^(3 (x - 1)) - 0.001 seconds - the law which was used. Measured on an Iridium MK2 with OS 4.0.6: stages written for 0.07, 0.1, 0.25, 0.5, 1 and 2 seconds took 0.011, 0.041, 0.190, 0.441, 0.940 and 1.940 seconds, alike for the attack, the decay and the release. The times are now written and read with the law of the sound engine. The shortest amplitude attack and release which avoid a click stay at the 10 ms which the device played before.
  * Fixed: The decay of a pitch envelope was lost when the source did not set a start level. Such an envelope was written like one which starts at a level: no attack, and the attack time of the source as its decay. An SFZ pitch drop over 0.5 seconds arrived as an instant blip. Only an envelope with a start level above 0 is written that way now. Verified on an Iridium MK2: the converted pitch drop starts every note an octave high and slides down in a straight line, where the previous conversion plays the note at its pitch from the start.
  * Fixed: The tremolo of a patch written by an older firmware was not found, and a slot which modulates another destination with the index 117 could be read as a tremolo. The list of matrix destinations grew with the firmware - the VCA is 107 up to the format version 13, 108 in version 14 and 117 in version 15 - and the device resolves a destination by the name in the hint of the parameter (Iridium MK2 firmware 4.0.6). Destinations are now read by their name, by the index of the format version if the hint is empty, and written with the index of the written version.
  * Fixed: A patch written with the second layer enabled did not play the samples of that layer. When the device imports a patch, it copies the samples into its memory, but it collects them from the sample maps of the first layer only - the importer reads the resource table of the first header of the file and walks its maps (Iridium MK2 firmware 4.0.6, PatchLib::importPatch). A sample which only a later layer names is never copied, and when the patch is loaded that layer reports 'loading samples/<patch>/<file>.wav failed' and stays silent - which an Iridium MK2 showed for every two-layer patch whose second layer brought samples of its own, while a second layer which re-uses the samples of the first played. Of the 104 two-layer patches which the E-mu Xtreme Lead 1 library produces, 85 bring samples of their own into the second layer. The first layer now names every such sample in an additional entry which never plays - its velocity window is 0 to 0, which no note-on reaches, its gain is 0 and it covers only the key 0 - so the importer copies it. When reading, such an entry is skipped. Verified on an Iridium MK2 (OS 4.0.6): a two-layer test patch whose second layer brings a sample of its own plays both layers after the import, while the same patch without the entry fails with 'loading samples/.../L2_saw_octave.wav failed'.
  * Fixed: The 'Exp alt' curve of a decay or a release was written with the value 0.5 instead of its option index 1. The device rounds the value of an enumeration to the nearest option when it shows its name, which made the written value look right, while what its sound engine makes of a value between two options is not known. The exact index is written now.
  * Fixed: An entry of a sample map which does not follow the keyboard (Track Pitch 0) was read as tracking it: the key tracking of the oscillator replaced the flag of the entry. The flag is now kept - an entry which the device plays at a fixed pitch stays at a fixed pitch, only a tracking entry gets the tracking amount of the oscillator. Only the value 1 tracks the keyboard on the device; the value 2 plays the entry at the pitch of its pitch column whatever the key is, and the digits which the device appends behind a map without a terminator (10, 19, 1000000) play at a fixed pitch as well, so every value other than 1 is read as a fixed pitch.
  * Fixed: A preset whose name was already in the destination folder got a counter in its file name (e.g. 'Bass 2 (2).qpat'), but its samples were written into the sample folder of the first preset, where samples of the same name overwrote those of the first preset - which then played the audio of the second one. The sample folder now carries the same counter as the file name.

## 20.2.0

* Many thanks to Douglas Carmichael for plenty of contributions and fixes!
* New: Added support for the ISLA Instruments S2400 kit format (KIT). Each pad of a kit becomes one zone mapped to a MIDI note (A1 is note 36, as in the default sample track MIDI map), carrying its sample, gain, fine tuning, choke group, filter (low/band/high-pass with its cutoff in Hertz and resonance) and HiFi volume envelope; loops are read from and written to the WAV 'smpl' chunk, where the device stores them. Writing creates the kit folder with the kit file named after it and one WAV per pad in the device native 48 kHz / 16-bit format. The format was reverse-engineered from the official S2400 Kit Builder web application since the device firmware is encrypted - not yet verified on real hardware.
* New: Added support for the E-mu Emulator II (IMG, EMUIIFD, HFE). One disk becomes one multi-sample: the key map of the bank gives the zones with their key ranges and root keys and each voice its name, its loop and its audio, which is expanded from the companded bytes the sampler feeds to its AM6072 DAC. A bank which is larger than one floppy is reported as continuing on another disk. Read only.
* New: Added support for the Roland S-10/S-220/MKS-100 System Exclusive files (*.syx) - read only
* New: The Analyse run can log for every found multi-sample what it contains (option "Log analysis details", on the command line `-ad`): the mapping of its zones with their sample format, loops with their cross-fades, envelopes, LFOs and the filter with its modulators. Only attributes which a source actually uses are logged, so searching the log finds the sources which use a specific feature - e.g. all presets of a library with a filter envelope, a loop cross-fade or a release trigger. The details describe the source as it was read, before any processing is applied.
* New: A note is logged when a loop of a converted preset audibly clicks at its wrap-around point (the step back to the loop start is many times the normal movement of the waveform and a substantial part of the level). Sample libraries ship such loops surprisingly often - 17 of 152 presets across three commercial Ensoniq libraries - and without the note the first hint is the converted preset ticking on the destination device. Nothing is changed: the loop is written as the source authored it, and the note points to the snap-to-zero-crossing and loop cross-fade processing options which remove such clicks. A loop which already has a cross-fade is not reported.
* New: A note is logged when samples are re-sampled because the destination format does not support their sample rate or bit resolution - e.g. a 24 bit / 48 kHz sample which is written as a Waldorf Quantum/Iridium preset with its 'Re-sample to 16bit/44.1kHz' option enabled, or written for a device whose hardware dictates the format of its samples. So far this conversion happened silently and the log gave no hint that the created preset does not contain the audio of the source unchanged; the note states the source format and the format it becomes. Each distinct conversion is logged once per run.
* New: Added several new tags for better category detection.
* Fixed: The sample and program files which a preset references are now looked up ignoring the upper/lower case of their name. Sampler file systems are case-insensitive and their CD-ROMs store all names in upper case, but a preset might well reference them in lower case. On a case-sensitive file system, which is the normal case on Linux, none of those samples could be found (e.g. 'STR SEC.6 -L.WAV' referenced as 'STR SEC.6 -L.wav'). This affects the Akai S5000/S6000 (AKP/AKM), Akai MESA, Akai MPC and MPC1000, FL Studio DirectWave, Teenage Engineering OP-XY and Synclavier Regen formats as well as all formats which use the common sample search (Ableton, Deluge, EXS24, NI Kontakt, NI Maschine, 1010music, SXT and TX16Wx) - the latter did only try the file ending in all upper and all lower case, so a name which differs in its case anywhere else was still not found.
* Fixed: When a sample was not found next to its preset, the search jumped the configured number of folder levels up in one go and took whatever the recursive search found first. Two libraries below the same folder which name their samples alike - the normal case for the variants of a library - then fed a preset the sample of the other library, which sounds wrong and, since the preset keeps its own loop points, clicks at the loop. The search now goes up one level at a time and stops at the first level which contains the file, so a sample close to the preset always wins over one of the same name further away.
* Fixed: The category names 'Winds' and 'World' were not detected when they were read back from a preset which stores the category as text: 'Winds' was detected as FX - from the 'Wind' sound effect - and 'World' was not detected at all. The name of a category is now a keyword of its own, which is checked for all of them.
* Fixed: Samples which are converted to the sample rate of the destination format (the conversions the re-sampling note reports) are now converted with the same band-limited resampler which the sample processing options use. The Java sound converter used before produced a slightly wrong number of frames - 88204 instead of exactly 88200 when a 2 second 48 kHz sample becomes 44.1 kHz - which stretches the audio against the sample and loop positions that are re-calculated with the exact rate ratio. A loop which wraps perfectly in the source then steps at its wrap-around point, the more the longer the loop is: measured on a 200 Hz sine with a 1.5 second loop, the step was 4.5% of the peak level and is 0.04% now. Up- and down-sampling also gain the band-limiting of that resampler, which the Java converter does not have.
* Fixed: An option which is enabled by default in the user interface was disabled when the conversion was started from the command line without giving that option. The command line only tested the value of a parameter, so an absent parameter always meant 'off', while the check-box of the same option is ticked in the user interface - the identical conversion therefore produced a different result depending on how it was started. Twelve options across eleven formats were affected, among them 'Re-sample to 16bit/44.1kHz' of the Waldorf Quantum/Iridium and 'Re-sample to 24bit/48kHz' of the Elektron Tonverk and the 1010music formats. Converting the Elektron Tonverk factory library to a Waldorf Quantum/Iridium preset from the command line wrote 1554 samples which the device cannot play: the library ships 64 bit float files and single-cycle waveforms whose pitch the Tonverk stores as a sample rate of up to 12 MHz, and without the re-sampling both were passed through unchanged. A parameter which is not given now keeps the default of its option.
* Backend
  * New: Added transpose, tuning, gain and panning attributes to performances (1010music bento/blackbox, Akai AKM, NI Kontakt 1, Roland S-7xx, TX16w, Yamaha Montage/MODX).
  * New: Improved setting of MIDI channels, with distinct values for OFF and OMNI for all performances.
  * Fixed: An error while one preset of a source file was converted ended the conversion of that whole file, so that every preset after it was silently lost - a disk image, a bank or a library delivers all of its presets from one read. The error is now reported with the name of the preset which caused it and with its stack, and the source is continued with the next preset. The same applies to performances.
* User Interface
  * Improved: The audition of the Contents dialog holds the note as long as the sound needs to show its character instead of fixed 2 seconds: through the delay, attack and decay of its amplitude envelope, dwelling on the sustain, or until the body of its longest sample was heard once (an evolving texture or a phrase which only loops near its end) - at most 6 seconds. A sound which decays to silence is held through its whole decay, so nothing of its natural tail is cut off; short one-shots still end at their sample end as before.
  * New: Contents dialog: A preset which shares its name with another preset in the same folder of the tree additionally shows the index which addresses it inside its file, e.g. 'Soul Ah's   (#12, 21 zones, C1-C6)'. Sample library CD-ROMs re-use a name for a variant of a preset more often than one would expect - the 'Emulator Standards' library of the E-mu Emulator III does so in 45 of its banks, where the bank 'Soul Ahs' holds two presets called 'Soul Ah's' which differ in their velocity sensitivity - and those rows were indistinguishable, so it was not possible to tell which of them to tick. The index is the one the exported list writes and by which the imported list selects a preset, so the tree and the list address the same preset. A name which is unique in its folder is shown unchanged.
  * New: Contents dialog: The new 'Export List...' button writes the listed presets - not the presets themselves - as a CSV or JSON file with the name, category, number of zones, key range (as note names and MIDI note numbers), folder, file, containers, index inside of the file and the ticked state of each of them. This gives an inventory of a disk image, a bank or a preset folder which can be used in a spreadsheet or a script. A search filter applies to the written list as well.
  * New: Contents dialog: The new 'Import List...' button reads such a list back in and ticks exactly the presets which it selects, so the presets to convert can be picked in another application: export the list, tick the presets in e.g. a spreadsheet, save it as CSV again and import it. A row selects its preset when its 'Selected' field says so ('true', 'x', '1' or 'yes'); a list without that field selects every preset it contains, so deleting rows works as well. Presets are matched by their file and their index inside of it, which tells presets of the same name in different banks apart and still finds a library which was moved to another folder.
* Akai MPC
  * Fixed: The Version element was created but never added to a written XPM file. Since it is the element by which the format is recognized, such a file was rejected when it was read back ("Could not read metadata: Unknown Root"). The platform is now written as well, so that the version log line is complete.
* Akai S-900
  * New: Reading of missing filter parameters (envelope, velocity mod., key-tracking), pitch LFO and envelope.
  * Fixed: The amplitude envelope and pitch key-tracking were read from the wrong bytes.
  * Fixed: Referenced samples can be on a continuation disk. For disks which point to a missing samples a continuation disk is searched in the same folder.
  * Fixed: Improved logging.
  * Fixed: The filter cutoff is now converted with the law of the sampler instead of a straight line over its range. The S900 does not filter digitally: each of its 8 voices runs through an analog switched-capacitor low-pass (MF6CN-50, a 6th order Butterworth) whose corner sits at a fixed fraction of the clock it is fed with, and that clock is a timer counter which the operating system loads with a divider it looks up with the setting. The scale follows from what the sampler does when it records: its block diagram sets the same filter to 0.4 times the sampling frequency while its operating system loads the divider with 80000/frequency, which fixes the cut-off at 32000/divider. The setting is scaled, offset and clipped to the range of that table, so the filter is fully closed below a setting of 24, fully open from 76 upwards, and follows a curve in between: setting 50 is 889 Hz and not 10.1 kHz, setting 70 is 4 kHz and not 14.1 kHz. Measured over the SL5000 factory library (20 disks, 71 programs, 209 filters) the cut-offs move from a range of 9.3-19.6 kHz to 0.7-6.4 kHz - the sampler is a good deal darker than a linear reading of the setting suggests, which is a large part of its character.
* Akai S-1000/S-3000
  * New: Programs of a volume which share their MIDI program number (on the same MIDI channel) are combined into one multi-sample with one group per program. Selecting that program number on the sampler activates all of them, so they always sound layered - many CD-ROMs build their final patches this way from 2 or 3 component programs, which each sounded like a bare fragment when they were converted one by one (e.g. 'DIGIJAZZ A' + 'DIGIJAZZ B' of East West's Twisted Textures, a bright and a dark layer, become the multi-sample 'DIGIJAZZ'). Each program keeps its own envelopes, filter and volume in its group, and the combination can be seen on the multi-sample itself: it is named after the programs it combines and every one of them becomes a group which carries its name.
  * Fixed: Ignore undefined volumes (type 0xFFFFE5E5) and continue conversion.
  * Fixed: Images with broken sample or program data blocks can now be read. Conversion does not stop but continues with also improved error logging.
  * Fixed: The loudness of a program and the loudness offset of a key-group sample are now converted with the scale of the sound hardware, which spans 60.5 dB over its range in steps of 0.237 dB. The program loudness was read as a fraction of full level (90 of 99 became -0.8 dB where the sampler plays it 6.2 dB down) and the offset of a key-group sample was assumed to span +/-6 dB where it actually spans +/-30 dB. Both errors flatten the balance a sound designer set between the layers of a preset: the two programs of 'JAZZNSPACE' in East West's Twisted Textures are 18.3 dB apart on the sampler and were 3.3 dB apart after conversion, which put the bright layer far in front of the sound instead of behind it.
  * Fixed: The envelope of the loudness is now shaped the way the sound hardware moves it. The level of a voice is an index into the gain table of the sampler, which is exponential with a step of 0.237 dB, and the operating system adds the rate of the envelope to that index - a stage is therefore a straight line in decibel and a curve in loudness. It was written as a straight line in loudness, which keeps a note near its full level for most of the stage and then drops it: the electric piano of 'DIGIJAZZ', whose decay is 9.5 seconds, reached -6 dB after 4.7 seconds and -20 dB after 8.6, where the sampler is 6 dB down after 0.9 seconds and 20 dB down after 3.1 - it did not sound like a piano at all. The envelope of the filter is deliberately left as it is, since its index addresses the cut-off table, which is exponential in frequency, so a straight line there already is one in the cut-off of the destination.
  * Fixed: The sustain of an envelope is now converted with the same loudness scale. It is not a share of the level but an attenuation: the sampler scales the parameter with its loudness table and subtracts the remainder to the full level from the index into its gain table while a note is held. A sustain of 50 therefore does not hold a note at half of its level but 30.4 dB below it, which is 3 %. Read as half the level such a note sits about 24 dB too loud and the difference a sound designer set between the layers of a preset disappears. Measured over a commercial CD-ROM 2975 of its 5975 amplitude envelopes change, 242 of them by more than 6 dB and the largest by 15.4 dB.
  * Fixed: The filter cut-off is now converted with the law of the sampler instead of a straight line over its range. The filter setting is scaled to the range of the sound hardware and looks up the coefficient of the three one-pole stages which form the 18dB/octave low-pass, which places the middle of the range far lower than a linear reading suggests: setting 43 is 306 Hz and not 8.7 kHz, setting 53 is 627 Hz and not 10.7 kHz. Converted presets were therefore up to 5 octaves too bright - the filter of a dark, evolving layer did nothing at all, so a preset which layers a bright and a dark program (the way most S1000 CD-ROMs build their sounds) converted with both layers wide open.
  * Fixed: The times of the two ADSR envelopes are now converted with the rate table of the sampler instead of a straight line over the range of a setting. The sound hardware moves an envelope at a rate which the operating system looks up with '99 - setting', and those rates span a range of 16384 to 1 - a setting of 60 is therefore not 'a bit above half of the maximum time' but a small fraction of it. The same table serves the attack, the decay and the release of both envelopes, so the separate maxima which were assumed for them (2 seconds for the attack and the release, 6 seconds for the decay) do not exist either. Measured over two commercial libraries the settings which are actually used sit between 30 and 86, where the old law was up to seven times too long in the middle of the range and up to twenty times too short at its end: the electric piano of 'DIGIJAZZ' now decays over 9.5 seconds and releases in 0.11 seconds, as an electric piano does, instead of decaying in 5.0 seconds and releasing in 0.75.
  * Fixed: Do not report samples for key-groups with upper velocity set to zero. These are used creatively by some companies to add their copyright info to each key-group.
  * Fixed: Samples which were recorded at 22050Hz were read with a sample rate of 0Hz. The sampler fills in the exact sample rate only for the samples it records at 44100Hz and marks the 22050Hz ones solely by an index at the start of the sample header, which was not read. Such a sample was written as an unplayable file which claims a sample rate of 0Hz and, with the sample rate processing option enabled, made the conversion fail - which stopped the whole disk image, so that all presets after it were lost (32 of the 124 presets of a commercial CD-ROM).
  * Fixed: Zones with an upper velocity of 0 are skipped entirely. A velocity of 0 is a note-off, so such a zone can never be triggered - they mute the layers which belong to the partner program of a layered stack (and carry the copyright info, see above). Before, they became dead zones on the destination and the audition played them as always-on, which doubled the layers.
* Audiomodern Soundbox
  * New: Added reading/writing of category.
* Bliss
  * Fixed: A zone with a trimmed sample start was re-sampled to exactly 96 kHz (the maximum rate of the format was applied as a fixed rate, up-sampling included). Worse, the trim positions count in frames of the source rate, so after the up-sampling they pointed at the wrong place and cut the later part of the sample audio away. The samples now keep their rate; only the actual limits of the format are enforced - a rate above 96 kHz or a bit resolution which the format does not store (e.g. 8 bit) is converted, and this now also happens for zones which are not trimmed, whose samples went into the file unchanged before.
* Casio FZ
  * Fixed: The filter cut-off is now converted with the law of the filter chips instead of an assumed exponential curve. The value which a voice stores is not what the chips receive: the sampler adds 32 to it before it writes the result as an 8 bit code, so the range of the value covers exactly the codes 32 to 159 - and 159 is both the code the sampler initializes its filters with and the point its own documentation calls fully open, which is the confirmation that the offset is right. The frequencies of those codes follow three linear sections rather than an exponential curve (20 Hz at code 0 and 20 kHz at code 159 from the service manual, 4.5 kHz at code 108 and 9 kHz at code 124 from the anti-aliasing filters the sampler itself selects). Converted presets were therefore far too dark: measured over the FZ-1 factory library (12 disks, 153 programs, 1221 filtered zones) the cut-offs move from a range of 89 Hz - 11 kHz to 2.5 - 17.2 kHz, which is 1.9 octaves at the median.
  * Fixed: The times of the 8-stage envelopes are now converted with the increment table of the sampler instead of an assumed law. The sampler advances an envelope by an amount which it looks up with the rate of the stage, 500 times a second, and those increments span 3 to 32767 - the times are therefore not a curve which halves every 8 rates as was assumed. The error is largest in the middle of the range, where the settings of real voices sit: a rate of 16 is 0.47 seconds and not 15, a rate of 32 is 0.14 seconds and not 3.75, and only at the very top of the range do the two agree. Measured over the FZ-1 factory library (12 disks, 153 programs, 674 envelopes) the amplitude decays drop from a maximum of 2.8 to 0.84 seconds and the releases from 6.3 to 0.85 - the brass ensemble of 'BRASS ENS 1' decays in 0.11 seconds and releases in 0.08, where it was 0.84 and 0.16 before.
* CWITEC TX16Wx
  * New: Added support for bank output (*.txbank). Select 'Preset Library' as destination output.
* DecentSampler
  * Fixed: The command line parameters 'DecentSamplerTemplateFolderPath' and 'DecentSamplerAddFilterToGroups' were read into each other's setting: the template folder path was taken from the add-filter parameter and the add-filter flag from the path. Giving a template folder on the command line therefore never reached the creator - it set the filter flag to false instead, since a path is not '1' - and giving the filter flag put the literal value into the template path. Neither option could be used from the command line; the user interface was not affected. The add-filter option now also keeps its default of enabled when its parameter is not given.
* E-mu Emulator III/IIIX/ESI
  * Fixed: Reading a CD-ROM or hard disk image kept its own copy of the audio of a sample for every zone which plays it. The presets of a bank map the same samples over and over - the first volume of the 'Emulator Standards' library plays 1480 samples from 25580 zones - so an image was expanded to many times its size while it was read: that 304 MB volume held 3.5 GB of audio instead of the 192 MB it contains, and the conversion ended with 'Java heap space' and no presets at all on a machine whose Java heap is smaller than that. The audio of a sample is now decoded once and shared by all zones which play it, whether they belong to the same preset or not, which is what the samplers themselves do. Reading that volume now holds 192 MB and finishes in a 512 MB heap.
* Fairlight CMI
  * Fixed: Reading a Voice file whose version is not recognized wrote a copy of that file into a hard-coded folder of the developer's machine which did crash the conversion.
* FL Studio DirectWave
  * Fixed: Monolithic programs whose samples are stored uncompressed could not be read ("None of the samples of the program could be found next to the DWP file and it contains no embedded sample data"). DirectWave writes the embedded audio of a monolithic program either FLAC compressed or, in older versions, as uncompressed PCM in a block of its own; only the FLAC variant was recognized. The uncompressed block stores the channels one after the other instead of interleaved.
  * Fixed: The embedded audio of a monolithic program is stored with 256 frames of silence before the sample and 256 after it, and the loop points of DirectWave do not count the leading silence. The silence was kept when such a program was read, so every sample started 5.8 ms late and its loop sat 256 frames early in the audio - silent on the perfectly periodic synthesizer loops of the library this was verified with, a click on anything sampled. Written programs padded the audio at the end only, so DirectWave skipped the first 5.8 ms of every sample and looped 256 frames late. Both now use the layout of the plug-in.
* ISO File
  * Fixed: An image of the E-mu disk file system was read twice, once for each of the two E-mu formats which share that file system (Emulator III and EOS) since neither of them can read the banks of the other. Reading the files of an image reads all of their content, so a full library CD-ROM was loaded a second time only to find that it holds no bank of the second format. The image is now read once and both formats are offered its files.
* Roland MV-8000
  * Fixed: A written patch loaded on the device but was silent, and the device showed a start point, loop start and end point of 0 for every sample. The hardware plays - and displays - the three points which are stored in the SMT slot of a partial, not the ones of the sample parameter block, and only the latter were written. The slot points are written now; the 103 factory patches carry identical values in both places in all of their 1918 slots. Reading prefers the slot points as well, so a patch whose points were edited on the device converts with the points it actually plays.
  * Fixed: The wave data of a written sample now keeps 2 frames behind its end point, as the device does for every sample it writes itself - none of the 1918 samples of the factory patches ends closer to the end of its data. A sample whose end point sat at the last frame of its data (a one-shot which plays to its very end, e.g. every sample of an Akai S1000 program whose end marker is its last frame) is padded with 2 frames of silence.
  * Fixed: The envelope times are now converted with the time table of the sound engine instead of a formula borrowed from the S-7xx series. Every time is a 0-127 setting which the engine looks up in a 128 entry table, and that table sits in the firmware of both machines - at offset 0xB63EE of the S-760 system disk and 0x50538C of the decompressed MV-8000 operating system, with all 127 overlapping entries identical, which is also what shows that the MV-8000 runs the S-7xx sound engine and not the XV one whose category list it borrows. Its unit follows from the S-760 owner's manual, which documents the LFO delay - a 0-127 setting like the envelope times - as covering "0.01 - 22 sec": the table runs 30 to 65535, so an entry is 1/3000 second and the range is 0.0100 to 21.845 seconds, matching both ends of the documented range within one percent. The formula used before spans only 64:1 and cannot express anything below 302 ms, so it was up to 29 times too slow where the music is - a setting of 1 is 0.011 s and not 0.313 s, and 15, the median of the factory patches, is 0.025 s and not 0.496 s - and agreed only near the top of the range. The electric piano of the factory patch 'Mark V' now attacks in 0.011 s and releases in 0.016 s, as an electric piano does, instead of taking 0.3 s to do either.
* Roland S-7xx
  * Fixed: The envelope times are now converted with the same table, which is the sampler's own; the formula used before was an uncalibrated approximation of it with the same 29-fold error at the fast end.
* Teenage Engineering OP-XY
  * Fixed: The samples which do not make it into the written preset - the dropped velocity layers and the regions beyond the maximum of 24 - were still copied into the preset folder, although the description file does not reference them. They only occupied space on the device and could make the preset folder too big to load. Only the samples of the written regions are stored now.
* Waldorf Quantum/Iridium
  * New: All layers of a preset are read instead of only the first two. The MK2 generation of the instruments stores 4 layers where the first one stores 2, and it always writes all four of them with the unused ones switched off; a layer which is switched off or which does not play samples is now reported and skipped instead of being converted or, as before, taking the whole preset down with it.
  * New: A written preset can use a second layer ('Use a second layer for more than 3 groups', on the command line `QPATUseSecondLayer=1`). Each layer has 3 oscillators with a multi-sample of its own, so a preset holds up to 6 multi-samples instead of 3 and a source with more groups no longer has to merge them all into the last oscillator; the second set of groups also gets its own filter and amplitude envelope, which the oscillators of one layer have to share. Two layers are stored the same way by every instrument of the family, from the Quantum to the Iridium MK2. Only sounds which are meant to be heard together are put into a separate layer: the device has no velocity range for a layer, so a velocity split stays inside the sample maps. Disabled by default, which writes exactly what previous versions wrote. Verified on an Iridium MK2: a written two-layer preset loads and its second layer carries its own filter and its own amplitude envelope, and the oscillators which are not written stay off instead of keeping what the previously loaded preset had.
  * New: A vibrato and a tremolo of the source are now written and read back - this was the last of the larger formats without them. The device has 6 low frequency oscillators and 40 modulation matrix slots, of which the slots 1-3 already carry the pitch envelopes of the 3 oscillators, so the vibrato takes the slot 4 and the tremolo the slot 5 and the slots 6-40 as well as the LFOs 3-6 stay untouched for the user. The vibrato drives the destination 'Pitch', which moves all three oscillators with a single slot instead of one slot per oscillator - a vibrato of a multi-sample belongs to the whole instrument and not to one of its layers. The tremolo drives the destination 'VCA' from the full level of the amplifier downwards with a unipolar oscillator, so that it attenuates instead of being pressed against the upper end of the amplifier for half of every cycle; its depth uses the loudness law of the device, where the full depth of the model (96 dB) is the swing from the full level down to silence. The waveform, rate, delay and fade-in are converted with the laws of the sound engine, which were read from the firmware of an Iridium MK2: the rate is 1/240 Hz + (100 Hz - 1/240 Hz) * x^4, which gives at the middle of its range the 6.25 Hz that the manual documents as the default, and the delay and the fade-in are 20 * x^2 and 10 * x^2 seconds. An oscillator of a read preset which runs on the tempo of the song is skipped, since a multi-sample carries no tempo with which its note lengths could be converted into Hertz.
  * Fixed: A preset whose second layer does not play samples - a wave-table or virtual-analog layer next to a sampled one - was dropped completely, including the layer which did have samples ("Preset is not sample based"). 6 of the 16 two-layer presets of one factory folder were lost this way. Such a layer is now skipped and the sampled ones are converted.
  * Fixed: A preset which contains a resource of an unknown type could not be read at all ("Unknown resource type"). The MK2 stores its parameter sequence in such a resource, so every MK2 preset which uses one was lost. Unknown resource types are now reported and skipped, and the message finally names the type.
  * Fixed: The instrument on which a preset was saved was logged as 'null' for the Iridium MK2, and the layer mode was taken from a header field which only holds a meaningful value when the preset really has more than one layer, so single-layer presets were logged with a random mode.
  * Fixed: Presets clicked when a key was released if the source left the amplitude release unset. An unset release becomes zero when it is clamped into range, and the de-click minimum was only applied to a release which is already greater than zero - so exactly the instant release which the minimum exists to prevent was written through unchanged. A release of zero gates the VCA off in a single sample and cuts the waveform wherever it stands, which for a looped zone is at full level, so the preset clicked on every key release. The minimum is now applied to the amplitude release whether or not the source set one. The attack is unchanged: it still passes a zero through, since a sample starts from silence at its own beginning.
  * Fixed: The depth of a pitch envelope was converted on the wrong scale, in both directions. A depth of the model covers 12000 cent while one slot of the modulation matrix reaches 24 semi-tones, but the conversion treated the model as if it covered 4800 cent. Writing therefore made every pitch envelope 2.5 times too shallow - a source which sweeps 756 cent was written as an amount of -12.60 %, which the device plays as 302 cent - and reading made every one of them 2.5 times too deep, so a preset of the device whose slot stands at +50 %, and which the device plays as +12 semi-tones, was read as 3000 cent instead of 1200. The two errors mirror each other exactly, which is why a round-trip through the format looked correct and only the sound of the device gave it away. Of the 1292 zones which carry a pitch envelope on the E-mu Emulator III 'Emulator Standards' CD-ROM, 927 change what the device plays and the remaining 365 ask for more pitch than the device can reach at all and stay at the end of its range. The vibrato uses the same conversion, so both now agree.
  * Fixed: A percussive sound lost its attack. The instant attack which such a source asks for gates the VCA open in one sample, which clicks, so every short amplitude attack was lifted to the shortest length the device can play - and that erases the strike of a drum, a plucked string or a piano. The audio is now inspected: the stage is only lifted when the first sample of a zone is far enough from zero to be heard as a click (2 % of its own peak, the same ratio at which a loop wrap becomes audible), and a source which fades in from silence keeps its instant attack. The device itself uses an attack of zero in 35 % of its factory presets.
  * Fixed: The key tracking of the filter was written at twice the intended amount. The parameter spans -200 % to +200 % - the same scale the key tracking of an oscillator uses, where +100 % is the 1:1 tracking of the manual - but it was written over -100 % to +100 %, so a source which tracks the keyboard fully ended up at +200 % on the device (verified on an Iridium MK2). Such a preset opens its filter twice as far towards the top of the keyboard as the source does, and since the cut-off runs into its limit early the upper half of the range sounds equally bright. Reading is corrected the same way, which affects the presets of the device itself: a filter key tracking read from a preset was half of what the device shows.
  * Fixed: A layer which the source pans as a whole is now panned on the oscillator which plays it. The panning of the single entries of a sample map is ignored by the device, so a preset which places its layers left and right - the way samplers build a wide, detuned sound, e.g. 'DIGIPAD ST' of East West's Twisted Textures, whose two layers sit hard left and hard right six cents apart - collapsed to the centre. Layers whose zones are not panned alike are left in the centre as before, and of 264 oscillators across a converted CD-ROM 166 stay centred while the presets which gain a panning are the ones whose names announce a stereo spread.
  * Fixed: Reading a preset shifted the sample start/end and loop points of many zones one frame down. The positions are stored as a fraction of the sample length with 8 decimal places, which can land marginally below the exact frame boundary (frame 3977 of 5469 is written as 0.72718961, and 0.72718961 * 5469 = 3976.9999787); the fraction was truncated instead of rounded, which loses one frame for every such position - on a converted card of 165 presets, 759 of 2270 loop positions were affected. The device's own exported presets write fractions which land marginally below the frame the same way, so rounding to the nearest frame is also what the device does when it reads them.
  * Fixed: The attributes of a written preset - the device lists them next to the preset name and filters the patches by them - now use the wording of the factory sound sets: 'Keys' instead of 'Keyboard', 'Bells' instead of 'Bell', 'Percussive' instead of 'Percussion', 'Loop' instead of 'Loops' and so on. Both words ended up in the filter list of the device otherwise, each of them finding only a part of the sounds.
  * Fixed: A preset whose category could not be detected wrote the word 'Unknown' into the first attribute, which fills the filter list of the device with an entry that says nothing. The attribute is left empty now, like the factory sound sets do. A keyword which repeats the category is no longer written a second time.
* Yamaha YSFC
  * Fixed: The play start, loop start and loop end of a written library still counted in frames of the source sample rate, although the audio itself is always converted to 44.1 kHz. For a 48 kHz source - e.g. every sample of a Korg Trinity KMP multi-sample - each position landed about 9% too far into the sample and the loop end that far beyond the end of the sample data, which clicks on every loop pass. The positions are now re-calculated to the destination rate, as the other creators with a fixed destination rate do.

## 20.1.0

* Many thanks to Douglas Carmichael for plenty of contributions and fixes!
* New: Added support for the FL Studio DirectWave format (reading of DWP programs with their key/velocity ranges, gain, panning, loops, amplitude envelope, filter and the pitch and volume LFOs, including monolithic programs which carry all their samples inside of the file; the mapping of DWB banks and of sampled plug-ins is reconstructed from the names of their sample files; written programs are always monolithic, i.e. one self-contained file per instrument which stores all of its samples as FLAC compressed audio).
* New: Added support for the Teenage Engineering OP-XY multi-sample preset format (reading and writing of the *.preset folders with their patch.json description file, including the loop with its release behavior and cross-fade and the velocity sensitivity of the engine).
* New: Added support for the Casio FZ-1/FZ-10M/FZ-20M format (reading of floppy disk images (IMG, HFE) and bare dump files (FZF, FZV, FZB - including the head-less layout of the 'fzdump' utility, in which the circulating libraries like the factory library come) with banks, voices, loops, envelopes and filters; writing creates a ready-to-use floppy disk image with a full dump, e.g. for a Gotek/HxC floppy emulator - not yet verified on real hardware).
* New: Added support for the Audiomodern Soundbox format (reading and writing of sound packs (SBPACK): every preset of a pack becomes one multi-sample with the key/velocity ranges, root notes, sample start/end, loops with cross-fade (also ping-pong), reverse flag, volume, panning and tuning of its sounds and the volume, panning, tuning and amplitude envelope of the layers folded in; round robin layers are read as round robin groups and round robin groups are written as round robin layers; a filter in one of the effect slots becomes the filter of the zones and the voice mode and glide become the polyphony and portamento; writing creates one pack with one preset per source and stores identical samples only once - import the written pack into the plug-in, verified with Soundbox 1.2.1).
* User Interface
  * New: The folder/file history does now remember the selected source format for the folder/file and restores it on selection.
  * New: Contents dialog: The filter field can now be cleared with 'X' and has the focus when the dialog is opened.
  * Fixed: Contents dialog: Using 'Select All' on filtered content did still select all presets not only the filtered ones.
  * Fixed: Tabbing in dialogs did not work.
  * Fixed: Processing dialog: the Enable option could not be reached with tab.
* Processing
  * New: Added support to handle 32-bit float samples as input.
  * Fixed: Upsampling the bit resolution from 8 bit resulted in silent samples.
  * Fixed: Upsampling from 8 to 24 bit set the result to PCM_UNSIGNED instead of PCM_SIGNED.
  * Fixed: Handling of 12‑ and 20‑bit samples was not correct when converting to mono.
  * Fixed: Truncating the end did only check the 1st loop.
* Command Line Interface
  * New: The new option '-P' additionally writes the progress of a conversion to the error output in a machine-readable form, so that an application which runs ConvertWithMoss as a child process can display it - the progress dots of the normal output cannot be turned into a percentage. The percentage moves with the finished source files and, inside of a source file, with its loaded samples, which keeps a single large instrument moving as well. Setting the environment variable CWM_MACHINE_PROGRESS to 1 has the same effect, for hosts which cannot add options to the command line. Without the option nothing is written and nothing is changed.
* 1010music bento
  * Fixed: On macOS and Linux the patches of a performance were written into a single folder whose name literally contains the backslashes of the device path (`UserPatches\SampInst\`) instead of the nested UserPatches/SampInst folders; such a folder cannot even be copied onto the FAT32/exFAT card of the device. The paths inside of the project file were and are correct.
* 1010music blackbox, bento
  * Fixed: The preset paths written into presets and performances used the multi-sample name as-is, but the actually created folders have illegal file name characters removed and a number appended when the name already exists. Such presets referenced non-existing folders (e.g. for sources with a ':' in their name, like Roland S-7xx patches). The written paths now always match the created folders.
  * Fixed: blackbox: The silence workaround samples of a performance were referenced in the folder of the instrument but the sample is stored in the performance folder.
* Akai MPC60, MPC2000/3000, S-9x0, S-1000, Ensoniq ASR/EPS, Roland S-5xx, S-7xx
  * New: Patches are now put in sub-folders with their image name. On the S-5xx, if it is a CD-ROM, the CD-ROM name is another sub-folder. S-1000 adds Volume names.
* Ableton
  * New: Round-robin cycles which are stored as sample-select (selector) ranges - the only round-robin representation the Sampler of Live 10/11 has - are now read as round-robin groups instead of zones which all play at once. When writing, round-robin groups are stored as selector ranges whenever the native round-robin flag of Live 12 is not available (Ableton 11) or does not apply because only some of the groups alternate.
  * Fixed: A preset whose samples were not found at the calculated root path failed with 'No presets were found in the source' although the samples were present. This happened e.g. for a preset saved inside of or next to a Live project folder which keeps its samples in a nested folder (the root path search only recognized a folder with a direct 'Samples' child). The root folder of a Live project (marked by its 'Ableton Project Info' folder) is now recognized as well, the absolute sample path stored in the preset is tried as a fall-back and finally the sample file is searched by its name starting from the folder of the preset. A sample which is still not found only logs an error and drops its zone instead of the whole preset.
  * Fixed: A written preset was malformed XML when the preset name contains one of the characters '&', '<', '>' or a quote (the name is now escaped).
* DecentSampler
  * Fixed: The folder name of a created DSBUNDLE kept characters which are illegal in file names (e.g. the ':' of Roland S-7xx patch names).
* E-mu Emulator III/IIIX/ESI
  * New: Banks can now be written as a ready-to-use CD-ROM image (ISO) for SCSI CD-ROM emulators (e.g. ZuluSCSI), which is the only way to get a converted library onto these samplers since they read no file system of a computer. Each converted source becomes one bank of the image (at most 112), whose geometry, file entries and directory copy the Emulator IIIX library CD-ROMs. Written images have not been tested on real hardware yet.
* Fairlight CMI
  * New: IMG, IMD and HFE files which contain several Voice files can be read.
  * New: Voice files can now be written: either as a Series III voice (16-bit mono or stereo, up to 127 sub-voices with their key ranges, loops, tuning, gain and amplitude envelope) or as the fixed-size 8-bit voice files of the CMI I/II/IIx with their loop segments (one file per sample zone, e.g. for the QasarBeach recreation - the Arturia CMI V does not read voice files; the audio is re-sampled to the root frequency times 128, which is the pitch law of the CMI II - verified against QasarBeach; each voice comes with the control (CO) file it references, which carries the loop, attack, damping and level). Written files have not been tested on real hardware yet.
  * New: Voices can also be written in the native 16-bit format of the QasarBeach recreation (QBV2), which carries the loop, release and level inside the file and therefore loads ready to play; such files are read as well.
  * New: Voice files of the 8-bit CMI I/II/IIx dialect are now read as well, both with their full header and as bare 16 KB audio-only files. A control (CO) file present next to a voice wins over the voice header (as on the CMI itself) and also provides the attack and release of the amplitude envelope.
* Korgmultisample
  * Fixed: The loop end was ignored when writing: the single end field of the format (which is the sample end and the loop end at once) was always set to the sample end. A loop which ends earlier now moves the end to the loop end - audio behind an active loop can never be heard anyway - so held notes no longer cycle across e.g. the faded-out tail of a pad sample.
* NI Kontakt
  * New: The velocity to volume modulator is now converted with its response curve: Kontakt maps its normalized volume to decibels with 60*log10(x), so the amplitude follows the cube of the velocity. Destinations which can express the curve reproduce this response, e.g. SFZ receives matching amp_velcurve_N points.
  * Fixed: Added a workaround for missing samples with Kontakt 2/3 Monolithic NKM files created with AWave Studio which falsely classify samples as NKI files.
  * Fixed: The group and the instrument tune of a Kontakt 2 file were read as a linear offset in octaves although they are frequency ratios, like the already correctly read zone tune (and like all tune values of Kontakt 1 and 4.2/5+). Both are 1 - the neutral ratio - in a program whose tuning was never touched, and each contributed a full octave, so every converted program played 24 semitones too high. A tune of 0, which cannot be a ratio, is now taken as neutral instead of producing an infinite value.
  * Fixed: The soloed groups of a Kontakt 4.2/5+ program were honored even when the program has group solo switched off. Kontakt keeps the solo flags of the groups when solo mode is left, so a program with such left-overs converted to those groups only and dropped every other group.
* Roland MC-707/MC-101
  * Fixed: Projects which were created on the device (rather than by Roland) reported 'No tones or drum kits using user samples found' although they contain user samples, e.g. a project with 386 samples in 90 sounds. A slot of the sample parameter table was only taken as being in use when the flag at offset 0x10 is set, which Roland's own projects do set but the sample import of the device does not; a slot is now recognized by its name, which matches the number of stored samples in every project examined.
  * Fixed: The audio of the read samples was taken from the wrong offset and with twice the length: the size field of a sample chunk counts the bytes of one channel (not 16 bit words) and the audio starts 64 zero bytes behind the chunk header. The samples are now also read with their real channel count, which bit 15 of the chunk tag selects - the sample import of the device writes mono, while Roland's projects are stereo throughout.
  * Fixed: The TVF filter and the TVA amplitude envelope of a tone and the TVA envelope of a drum kit key were not read at all, so every converted sound fell back to a default envelope and lost its filter (e.g. a low-pass at a seventh of its range with resonance).
  * Fixed: The level, coarse/fine tuning and panning of a tone partial were not read. A tone which layers the same sample on several partials - the usual way to build an octave, a chord or a wide detuned sound on the device - therefore converted into several identical zones which only doubled the volume (e.g. 33 of the 90 sounds of one project were affected). The tuning is now read as the tuning of the zone and the panning as its panning, and the partial level scales the level of the sample slot. Writing stores the tuning and panning of a source in its tone.
  * Fixed: The filter and the amplitude envelope of every zone were taken from the tone's first partial, although each partial has its own. A layer with a slow attack or a different filter played with the settings of the first layer. The filter types LPF2 and LPF3 are now read as a low-pass as well, instead of being dropped.
  * Fixed: Written sample chunks lacked the 64 zero bytes which precede the audio in device-written and Roland-written chunks alike, so the device would play them from 32 frames too early. The 'untrimmed' flag of a written sample is no longer cleared by a loop, which had made a looped sample read back as an unused slot.
* Roland S-7xx
  * New: The 3 character prefixes are now interpreted as a category. If no category could be matched they are added to the full name (without the ':').
  * Fixed: CD-ROM/hard-disk images: the audio data of the samples is now located through the file allocation table and the directory entries instead of assuming one contiguous block at the fixed start offset of S-760 formatted disks. Images formatted by an S-750/S-770 system (whose audio area starts 1 MB earlier) and disks which contain deleted or fragmented entries either failed with 'Referenced sample data is larger than the available data' (e.g. the SV-SP70-01 Library Preview Disc) or could silently assign wrong audio to the samples. Deleted entries between the entries in use are now skipped as well instead of shifting all following patch, partial and sample references.
  * Fixed: Continuation disks with postfix spaces in the disk name could not be detected.
* Sample Files
  * New: Added support for reading CAF (Apple Core Audio Format) files. Linear PCM (integer and float in both byte orders), IMA4, µLaw, aLaw, Apple Lossless and MPEG-4 AAC (low complexity profile) audio data is decoded; files with other codecs are reported with the name of their codec. The instrument info (root note, key/velocity ranges, gain, tuning), loops and metadata texts are read from the respective chunks. CAF files are also picked up by all formats which reference sample files, e.g. the sample files of Logic Pro EXS24 instruments.
  * New: The destination 'Sample Files (WAV)' is now called 'Sample Files' and got an option for the audio file format of the written samples: WAV, AIFF, CAF, CAF-ALAC (compressed with Apple Lossless), CAF-AAC (compressed with MPEG-4 AAC, lossy) or FLAC. This allows audio file conversions (e.g. WAV to AIFF or AIFF to FLAC); all paths except CAF-AAC are lossless. The instrument, loop and metadata information is written to the matching chunks of AIFF and CAF files. The Apple Lossless decoder and encoder are ports of the reference implementation published by Apple, the AAC decoder is a port of the FFmpeg AAC decoder and the AAC encoder follows the structure of the FFmpeg encoder with a fixed precision target instead of its psychoacoustic model. All of them work on all platforms.
* SFZ
  * New: The response curve of the velocity to volume modulation is now written as amp_velcurve_N points when the source describes one (e.g. Kontakt, whose velocity modulation scales the amplitude with the cube of the velocity). When reading, amp_velcurve_N points are fitted to the closest power law, so the response survives a round trip.
* Synclavier Regen
  * Fixed: A tab or line break in a preset name or description corrupted the line/column structure of the written timbre and index text files; such characters are now replaced.
* Yamaha YSFC
  * Fixed: The waveform entry names written with the 'Create only waveforms' option kept the multi-sample name as-is; it is now folded to ASCII and limited to 20 characters like the names written with performances.
  * Fixed: The 'Create only waveforms' option could not be enabled from the command line interface - passing YsfcCreateOnlyWaveforms failed with 'Unknown parameter'.
* Processing
  * Fixed: Changing the sample rate of the samples used a linear interpolation, which is not band-limited: reducing the rate folded all frequencies above the new Nyquist frequency back into the audible range (measured on a sweep which lies entirely above it: -9 dB instead of silence) and raising it left images of the source spectrum above the original Nyquist frequency. Both are now converted with a windowed sinc interpolation, which lowers the aliasing of that sweep by 92 dB and the images of a 32 kHz sample raised to 48 kHz from -41 dB to -84 dB.
* WAV
  * New: WAV files which contain a complete Ogg stream instead of PCM data (marked with one of the Ogg Vorbis WAVE format codes, e.g. the samples of the legacy DirectWave packs of FL Studio) are read by de-compressing the embedded stream. They were rejected as an unsupported source format before.
  * Fixed: The audio metadata of a WAV file inside of a ZIP file could not be read when the file contains a large padding chunk in front of the data chunk (e.g. the PAD chunks in Audiomodern Soundbox packs). Destinations which need the metadata quietly dropped such a preset with only 'Resetting to invalid mark' in the log, e.g. converting such sources to Waldorf Quantum/Iridium. The metadata is now read with the RIFF parser instead of javax.sound.

## 20.0.0

* Many thanks to Douglas Carmichael for plenty of contributions and fixes!
* Many thanks to David García Goñi for providing specifications of the E-mu formats and refined Kurzweil specifications!
* Many thanks to Linus Wileryd for the improved icon set!
* New: Added support for the Arturia Synclavier V format (reading and writing of SYNX preset and bank exports; partials which play a sound file become sample zones).
* New: Added support for the E-mu Emulator III/IIIX/ESI bank format (E3B, E3X, ESI).
* New: Added support for the E-mu Emulator IV bank format (E4B). Banks can also be read directly from CD-ROM and hard disk images of the EOS samplers (ISO, IMG, HDA), including via the ISO/IMG source format. New: Writing creates a bank as a ready-to-use CD-ROM image for SCSI CD-ROM emulators (e.g. ZuluSCSI), which is the only way to load banks on units running EOS versions before 4.7. Written banks have not been tested on real hardware yet.
* New: Added support for the E-mu Emulator X format (EXB banks with their EBL sample pool).
* New: Added support for the Roland S-550 CD-ROM format.
* New: Added support for the Roland SP-404MK2 format (reading and writing of projects; each bank of pads becomes a multi-sample).
* New: When a converted preset plays its samples an octave or more from the middle of the keyboard (common for vintage phrase and vocal presets, which were triggered from drum machines rather than played on keys), a log line names the root it plays at, so the faithful mapping is not mistaken for a conversion error.
* User Interface
  * New: There is now a toggle switch before the source field to switch between batch conversion (as it worked before) or only picking a single file to convert. Each mode keeps a history of its own, which is exchanged along with the entered path when the toggle is used.
  * New: A source format where one file contains several presets - a bank, a disk image or a library - has a *Contents...* button, which shows all presets found in the source as a tree of their file and their containers. Each entry shows its number of zones, its key range and its category, so that an unknown bank can be explored, and only the ticked presets are converted. One note of the preset highlighted in the *Contents...* dialog can be played with the *Play* button or a double-click. It is rendered from the preset as it was read - amplitude and filter envelopes, filter, pitch and volume LFOs, velocity and panning - so it tells what the conversion will produce, which allows to pick the presets of an unknown bank by ear. This works for every source format, since it renders the model and not the format.
  * New: The *Play* button plays the note of a sample root close to the keyboard middle, so that phrase and vocal presets are heard as they were recorded.
  * New: Added tooltips to format lists to be able to see the full text of an entry.
* Command Line Interface
  * New: One or more source files can be given instead of the source folder, which converts only these files (e.g. `ConvertWithMoss -s exs24 -d 1010music MySampler/Piano*.exs Output`). The last given path stays the destination folder.
* Backend
  * New: Added support for a LFO (low frequency oscillator) modulating pitch (vibrato) with its rate, depth and delay: DecentSampler, DLS, Renoise, SFZ, SoundFont 2. Other formats pending.
  * New: Added support for a LFO modulating the volume (tremolo) with its rate, depth and delay: DecentSampler, DLS, Renoise, SFZ, SoundFont 2. Other formats pending.
  * New: The Korg KSC/KMP/KSF, Kurzweil K2x00, Roland MV-8000 and Roland ZEN-Core destinations have an option to shorten a name to its last separated segment for the short name field of the device (e.g. 'Greek Bazouki - Dark Tremolo' becomes 'Dark Tremolo'), which otherwise cuts off exactly the part that tells the presets apart. Disabled by default.
  * New: Added more instrument names to the category detector.
  * Fixed: A destination which cannot write what was asked for wrote nothing at all: the sources were read, collected and then silently dropped, since creating a library or a performance is an empty operation for a format which does not support it. E.g. converting 175 Elektron Tonverk presets to Waldorf QPAT with '-l MyLib' finished with an empty output folder, and Kontakt multis to QPAT with '-t performance' did the same. The command line now fails with an error message before the detection starts. The user interface is not affected, since it only offers the output types which the destination supports.
  * Fixed: Detecting a source which contains many presets was dominated by a fixed 10 millisecond pause taken after every single detected preset. A CD-ROM image of an E-mu sampler with 812 presets needed 11 seconds, of which 8 were that pause; two of them with 2339 presets needed 36 seconds. The pause is now taken every 64 presets, which keeps a cancellation responsive but takes the two images down to 1.4 seconds.
* 1010music blackbox / bento
  * Fixed: The loop cross-fade of a blackbox pad was read from the loop-end attribute instead of the fade-amount attribute - virtually every looped pad got a cross-fade spanning the entire loop, which destinations that bake cross-fades into the audio smeared audibly.
  * Fixed: A performance instrument on OMNI was written into a bento project with MIDI input channel 'Off', so the track received no MIDI at all - the same defect was fixed for the blackbox in 19.1.0.
  * Fixed: The loop type and cross-fade of a bento cell were assigned from themselves instead of the cell's default loop - a ping-pong loop read as a forward loop.
  * Fixed: The sample length attribute of a bento cell was treated as an absolute end position although it is the play-back length (the blackbox reading is correct) - a cell with a moved sample start lost that many frames from its end.
  * Fixed: The root velocity written into a bento project was half of the velocity range's width instead of its mid-point, which for a layer of 80..127 lies outside of the layer.
* Ableton
  * Fixed: An unset envelope start or end level was written as 1.0 although Live's default is silence - a slow-attack pad converted with no swell at all (the envelope ramped from full to full), and unset pitch-envelope levels became a full-depth offset. Unset start/end levels are now written as 0, unset hold/sustain levels as 1.
  * Fixed: The sign of the filter and pitch (aux) envelope amounts was stripped when reading, so downward sweeps inverted - converting an ADV with a negative filter envelope back to ADV flipped it to positive.
  * Fixed: The detune of the sustain loop was read from the multi-sample part (which is the zone tuning, already applied) instead of the sustain loop element, so the zone detune was applied twice after a round trip.
* Akai AKP/AKM
  * Fixed: The pitch bend range was passed as semitones into the model's cents field, so the bend wheel effectively did nothing on converted programs.
  * Fixed: The volume of a multi part was multiplied onto the dB gain of the zones (a no-op for 0dB zones) instead of being added as a dB offset, and the part panning was scaled twice as wide as the field allows.
* Akai MPC
  * New: The destination can now write MPC 3 track files (*.xty) with their '_[TrackData]' sample folder as an alternative to MPC 2 keygroup folders (new 'Output Format' option, issue #117). The files replicate the complete track structure of MPC firmware 3.7 from a template - the firmware's own reader is strict about its serialized object tree - and only the multi-sample fields are patched in.
  * New: The volume of a MPC 3 layer (an object holding the linear gain coefficient) is now read.
  * Fixed: The pitch bend range of a MPC 3 track or project was read as cents but the file stores semitones, so the default of 2 semitones became 2 cents. The fraction of an octave stored next to it confirms the unit.
  * Fixed: The tuning of a MPC 3 layer was read from the coarse and fine tune of its instrument, which the caller had already applied - the instrument tuning was doubled and the layer's own tuning was lost.
* Akai MPC2000/3000
  * Fixed: The tune of a program pad and of a SND sample were read unsigned - every negatively tuned pad of e.g. the factory library CD came out drastically sharp (a -0.05 semitone pad read as more than +600 semitones and was clamped to +12).
* Akai MPC60
  * Fixed: The 12 bit sample data was unpacked with the low nibble at 1/16 of its weight and the result byte-swapped, which reduced the audio to roughly 8 bit quality with a signal-correlated error. The 12 bits are now left-justified as in the reference implementation.
* Akai S900/S950
  * Fixed: The fractional part of the nominal pitch was applied with an inverted sign: a sample recorded e.g. a quarter tone sharp was played another quarter tone sharp instead of being corrected. Also the loudness offset was read unsigned, so any attenuation became a boost.
* Akai S1000/S3000
  * Fixed: The pitch bend range was passed as semitones into the model's cents field - the bend wheel effectively did nothing.
  * Fixed: The program volume (a 0..1 value) was written directly as the dB gain of every zone, overwriting the per-layer loudness set before - the velocity-layer balance of every program was discarded.
  * Fixed: The fraction byte of the keygroup and keygroup-sample fixed point tunings was treated as signed, so negative fine tunes came out about a semitone flat (e.g. -0.05 semitones read as -1.05). The sample header tuning in literal cents is no longer rescaled.
* Arturia Synclavier V
  * New: Added an option to write the samples additionally as plain WAV files in the layout of the sample pool ('User/&lt;preset&gt;'): the application's import loads the embedded samples but does not copy them into its sample pool, so imported presets loaded in a later session report them as missing. Merging the written 'User' folder into the pool makes them permanent.
* CWITEC TX16Wx
  * Fixed: The wave IDs of a written program restarted at 0 for every group, although they must be unique across the program - in a program with several groups all regions resolved to the waves of the last group when read (also in the TX16Wx plug-in itself). Additionally the reader now creates an own zone object per region, since several regions may reference the same wave; before, such regions shared one object and overwrote each other's key and velocity ranges.
  * Fixed: The depth of a pitch envelope was written in cents of the full model depth (12000 cents) but read as a fraction of 4800 cents, inflating the depth 2.5 times in a round trip.
  * Fixed: Cutoff Key-Tracking is now adjusted to 24000ct maximum range (was only 1200ct maximum).
* DecentSampler
  * Fixed: A volume value without a dB unit is a linear amplitude but was scaled as 'value times 6dB' - volume="0.5" (-6dB) read as +3dB and an explicit volume="1.0" differed from an absent attribute.
* Disting EX
  * Fixed: The creator names round-robin samples with an '_RR<n>' suffix but the detector's file name pattern only accepted '_R<n>' - such file names did not match at all, so the note and velocity information of every round-robin sample was lost when reading. Both spellings are accepted now.
* DLS
  * Fixed: The pitch envelope was built from the times of EG1 (the amplitude envelope) instead of its own EG2 times.
  * Fixed: The fine tune of a region (stored in cents) was divided by 32768 as if it were a semi-tone fraction - a -50 cent detune shrank to -0.15 cents, erasing the detune of every region.
  * Fixed: The signed 16 bit accessor of the RIFF chunk framework read big-endian although RIFF is little-endian throughout; the region fine tune (its only user) additionally came out byte-swapped.
* Kurzweil K2x00
  * Fixed: An envelope stage with both a zero time and a zero level is unused on the device and keeps the level of the previous stage, but was read literally. A program which leaves its decay stage unused - like the reported FM basses, which sustain at the attack level and only fade out with a long release - was therefore converted to a silent preset. Additionally, the attack velocity is now converted as a cutoff modulation source of the F1 slot in both directions; the same programs open their nearly closed cutoff by velocity and converted very dull without it.
* Logic EXS24
  * Fixed: The velocity sensitivity of the volume envelope was read and written inverted: a file with full sensitivity (-60dB, which is also the format default) was read as no velocity response at all and vice versa. Since both directions were inverted, the defect was invisible in a round trip but e.g. a written EXS did not respond to velocity in Logic.
  * Fixed: The parameters with IDs above 255 (among them the envelope delay and attack slope) were written in a layout which neither the reader nor Logic understands and their padding leaked 4 additional zero bytes per unused slot into the old parameter block - the affected parameters were lost from every written file.
  * Fixed: The velocity modulation of the filter cutoff was formatted but never added to the written file.
  * Fixed: The panning of a group was decoded twice, so every left-panned group ended up hard left (the flattened per-zone panning was correct, only the group offset was affected).
* NI Kontakt
  * Fixed: The filter cutoff of a Kontakt 1 file is stored logarithmically normalized to [0..1] but was read as a frequency in Hertz - a mid-range filter became a low-pass below 1 Hz and the converted preset was practically silent. Writing was already correct, which is why round trips through ConvertWithMoss hid it.
  * Fixed: The upper key limit of an instrument in a Kontakt 1 multi (NKM) was stored as the lower clip key - the clip range became [high..127] and destinations which apply it dropped or mis-clipped most zones of a performance conversion.
  * Fixed: The upper velocity crossfade of a written Kontakt 1 file was calculated from the lower velocity crossfade value.
  * Fixed: The loop cross-fade of a written Kontakt 1 file was the cross-fade fraction cast to a whole number, so every cross-fade became 0 samples. The field is a length in samples.
  * Fixed: The lower velocity crossfade of a Kontakt 4.2/5+ zone was read from the lower key crossfade field.
  * Fixed: Muted and soloed groups were ignored when reading Kontakt 4.2/5+ files - the zones of muted groups (often alternate articulations parked by the sound designer) stacked onto the active ones. Zones of muted groups are now skipped, and if any group is soloed only the soloed groups are converted.
* NI Maschine
  * Fixed: The velocity to volume amount was written from the amplitude envelope modulation depth instead of the velocity modulation amount (both the Maschine 1 and 2 writers) - a source without velocity response became fully velocity sensitive.
* Reason NN-XT
  * Fixed: The velocity fade-out was read raw although it is stored inverted (0x80 = off, otherwise 127 minus the fade range, as the writer encodes it) - a zone without a fade read as a fade over the whole velocity range and an SXT round trip turned 'off' into a full-range fade.
* Roland S-5xx
  * Fixed: Removed Null-characters from description texts.
  * Fixed: The TVF key follow used an integer division, so any tracking below the maximum was rounded down to none; the value was also read unsigned, so negative tracking was impossible.
  * Fixed: The unison detune of a patch (documented -50..50 cents) was read unsigned, so a negative detune turned into more than 2 semitones upwards.
* Roland S-7xx
  * Fixed: The three panning stages (patch, partial and sample mix) were multiplied instead of added, so a centered stage - the default - erased the panning of all others: the stereo image of every factory patch built from hard-panned sample pairs collapsed to doubled mono, and two same-side pans flipped to the other side. On a library CD-ROM all 3765 panned zones were read dead center.
  * Fixed: Five signed parameters (the TVF envelope depth, the pitch envelope depth, the cutoff velocity sensitivity, the cutoff key follow and the TVA level key follow, all -63..63) were read unsigned - a negative value such as a downward filter sweep of -20 became +3.75 with the direction inverted.
  * Fixed: The envelope time law missed that 0 means instant, so every stage was at least 302 ms long - including a fabricated 302 ms delay before every note, which 3204 zones of the same CD-ROM carried into the converted files. Envelope times which are really programmed are unchanged.
  * Fixed: A loop cross-fade was fabricated from the fractional address bytes of the loop points; the S-7xx has no loop cross-fade parameter.
* Roland ZEN-Core
  * Fixed: A bank (a SVZ which holds one tone per preset, as written by the preset library destination) was read as one single multi-sample: all samples of the file were merged into it and only the shaping of its first tone was applied, so every preset but the first was lost. Each tone is now read as a multi-sample of its own, built from the multi-samples which its partials play. A SVZ with one tone is unchanged.
  * Fixed: The pan and the velocity window of the tone partials were ignored when reading, so a stereo instrument (two hard-panned partials over two mono multi-samples) collapsed into stacked centered zones and velocity layers all sounded at once. Each partial's zones now carry its pan and velocity range; a partial whose right wave differs from its left one is read as a stereo pair.
  * Fixed: The levels of the pitch and filter (TVF) envelopes are signed 16 bit values but were read unsigned, so e.g. a pitch envelope starting at -1023 (a classic pitch drop) read as starting at the positive maximum.
* Renoise
  * Fixed: A modulation set was created for every key zone. Now zones with identical modulation share one set, which gives the usual single instrument-wide modulation set; additional sets are only created for zones which genuinely modulate differently.
  * New: A pitch LFO (vibrato) is read from and written as a LFO modulation device (waveform, rate, depth and onset time; the value curves were calibrated against Renoise 3.5.4).
  * New: A volume LFO (tremolo) is read from and written as a LFO modulation device targeting the volume; since the volume chain is linear, the depth in decibels is expressed as the linear swing whose lowest point lies that many decibels below full volume.
  * Fixed: The depth of a pitch envelope was read as the model maximum of 120 semitones instead of the pitch modulation range of the modulation set (12 semitones by default) and was dropped entirely when writing - a 2 semitone pitch envelope e.g. inflated to 120 semitones in a round trip. The depth is now read from and written as the pitch modulation range of the mixer device, which also keeps the pitch LFO consistent.
* Sample Files
  * Fixed: When building a multi-sample from plain sample files, an embedded root note (e.g. from the WAV 'smpl' chunk) was ignored since the key mapping ran before the file metadata was loaded - file name digits won instead ("Marimba-01..03" mapped to the MIDI notes 1..3) or the detection failed although every file carries its root. The file's own root note now takes precedence over the name.
* SFZ
  * Fixed: The key and velocity crossfade ranges (xfin/xfout) were written outside of the zone's range, where the zone does not even play - and for zones at the edges the 0/127 clamps collapsed the fade range entirely (e.g. a fade at the top of a full-velocity zone was written as the empty range 127..127 and lost). The fades are now anchored inside the zone's range.
  * Fixed: A negative filter envelope depth (a downward sweep, e.g. of an 808-style kick) was silently dropped when writing; the fileg_depth opcode is now also written for negative depths.
* SoundFont 2
  * Fixed: Generators which only appear on the preset level were dropped entirely when the instrument level did not carry the same generator, although the specification defines them as offsets to the default value in that case. A preset whose global zone transposes a plain instrument down an octave was read an octave too high, preset-level attenuation and envelope offsets vanished, and a preset-level filter offset never created a filter. Such generators are routine in commercial and General MIDI SoundFonts.
  * Fixed: A preset-level generator offset was added without the signed conversion when the instrument level carried the generator and the value was looked up unsigned - a negative offset (e.g. lowering the filter cutoff) was added as a huge positive number.
  * Fixed: The filter resonance was read as centibels divided by 100 instead of 10, so every resonance came out ten times too small (20 dB read as 2 dB) and each SoundFont-to-SoundFont round trip divided it by ten again. Writing was already correct.
  * Fixed: Negative pitch and filter envelope modulation amounts (downward sweeps, e.g. the pitch drop of an 808-style kick) were dropped when writing; both generators are signed in the format and reading them was already correct.
* Synclavier Regen
  * Fixed: A source with more than 12 groups lost everything beyond the first 12 - many sources deliver one group per sample zone, so nearly the whole key map was dropped and large multi-samples converted silent. Groups whose zones share the same velocity range and do not overlap on the keyboard are now packed into shared partials (a partial holds a whole key map in its patch list), so such sources fit completely; only genuine layers beyond 12 are still dropped.
* Synthstrom Deluge
  * Fixed: The velocity sensitivity of the volume (the velocity to volume patch cable) was read into and written from the amplitude envelope modulation depth instead of the velocity modulation amount - a source without velocity response became fully velocity sensitive and vice versa.
  * Fixed: An instrument without loops which is not a one-shot was written with the loop mode ONCE, which ignores a note-off on the device (and was read back as a one-shot). Such instruments are now written with CUT, which stops the play-back on a note-off.
  * Fixed: The transpose and detune of a kit drum were discarded when reading a kit, so pitched kit drums lost their tuning even in a Deluge to Deluge conversion.
* TAL Sampler
  * Fixed: The creator omitted the volume attribute for 0dB zones but the reader decodes a missing attribute as about -21.8dB, so every zone of a read-back .talsmpl dropped by that amount. The volume is now always written and the reader's default is the raw value which represents 0dB.
* Waldorf Quantum/Iridium
  * New: A source which carries its bank in front of its name is written without it in the preset name, since the device shows the bank in a field of its own. The file name keeps the full name. An explicit Bank from the settings replaces the source's bank, in which case the name keeps it - but only as long as it fits into the 32 character name field of the device. Everything beyond that is cut off, which removes exactly the part that tells the presets of one bank apart: 'Full Arco String - Arco Strings Lo' and '... Hi' both ended up as 'Full Arco String - Arco Strings' on the display. Such a name is now written without the bank of the source, which the file name still carries.
  * New: A 'Shorten file names to the displayed preset name' option names the written file after the preset name which the device shows and keeps the whole file name within 40 characters (the import screen of an Iridium MK2 displays about 43 and cuts off the rest), e.g. '05000-Full Arco String - Arco Strings Lo.qpat' (45 characters, clipped on the device) becomes '05000-Arco Strings Lo.qpat'. Disabled by default.
  * Fixed: The amount of a matrix entry modulating the oscillator pitch (the pitch envelope) was read with the wrong offset: a positive amount was read as a negative one (e.g. +50% as -25%) and +100% was dropped entirely.
  * Fixed: The velocity modulation of the volume was written from the amplitude envelope modulation depth instead of the velocity modulation amount. E.g. a source with a velocity amount of 0% was written as +100%.
* WAV
  * Fixed: The sample chunk stores a note with a negative fine tuning as the next higher unity note with the complementary positive fraction, but the correction was applied in the wrong direction on both sides: reading added 1 to the unity note where 1 must be subtracted and writing subtracted where it must add. The two errors cancelled between ConvertWithMoss' own reader and writer, which is why round trips never showed it - but any WAV from another tool whose pitch fraction is above 50 cents was read two semitones off, and every written WAV with a negative fine tuning carried a unity note two semitones below what conforming samplers expect.
  * Fixed: A sample chunk whose pitch fraction is above 50 cents overwrote the root key which the preset format itself supplied (e.g. the root of a Bitwig multisample's XML), since the fine-tuning merge was not gated on the root being unset - combined with the direction error above, such a zone ended up more than two octaves off. The root key and fine tuning of the sample chunk are now only used when the format does not provide a root of its own.
* Yamaha YSFC
  * Fixed: Envelope times were quantized to whole seconds when writing, since the lookup into the time table compared against truncated table entries - every sub-second time became about 0.9 seconds (e.g. a release of 0.3s tripled) in all written amplitude, filter and pitch envelopes.
  * Fixed: The tuning of a zone was written to both the keybank and the element although the two stack on the device (and when reading), which doubled the detune of every written zone. The element tuning is now left neutral.
  * Fixed: When reading performances, a performance was added to the result once per part, so a multi-part performance was converted multiple times.

## 19.1.0

* Many thanks to Douglas Carmichael for plenty of contributions and fixes!
* New: Added support for the Kurzweil K2000/K2500/K2600 format (KRZ, K25, K26). Known issue: Envelopes are not always read correctly.
* User Interface
  * New: The Settings and Processing dialogs opened with a bright white frame and, on macOS, repainted whenever the main window was clicked. Since there is no nice fix for this, the dialogs have now been replaced with pseudo dialogs which are part of the main window.
  * New: Removed the hover highlighting from the titles in the Processing dialog.
* Backend
  * New: Added support for the one-shot playback mode (a note-off is ignored and the sample is always played back to its end): Ableton, Akai AKP, Akai MPC, Akai MPC1000, Akai S900, Akai S1000, Kontakt, Korg multisample, Logic EXS24, 1010music blackbox/bento, Polyend Tracker, Renoise, Roland MV-8000, Roland S-5xx, Roland S-7xx, Roland ZEN-Core, SFZ, Synclavier, Synthstrom Deluge, Tonverk, TX16Wx, Yamaha YSFC. Formats previously collapsed this into "has no loop" or guessed it from the envelope.
  * New: Added support for exclusive ('choke') groups, which stop all sounding notes of the same group when a note of that group starts, e.g. a closed hi-hat cutting off an open one: Akai MPC1000, Akai MPC60, DLS, Kontakt, Logic EXS24, 1010music blackbox/bento, Renoise, Roland MV-8000, SoundFont 2, TAL Sampler, Yamaha YSFC.
  * New: Added support for a random play logic next to round-robin: Ableton, Akai MPC, DecentSampler, Logic EXS24, Renoise, Yamaha YSFC. Formats which cannot express a random selection now fall back to round-robin instead of playing all layers at once.
  * New: Added support for amplitude keyboard-tracking, the counterpart of the filter cutoff keyboard-tracking: Akai S1000, DLS, Logic EXS24, Roland MV-8000, Roland S-7xx, SFZ, Synthstrom Deluge, Yamaha YSFC.
  * New: Added support for envelope time keyboard- and velocity-scaling, which scales the envelope times by the played key and velocity (as opposed to the already supported slopes, which describe the curvature of a segment): Akai S1000, Ensoniq EPS/ASR, Ensoniq Mirage, Logic EXS24, Reason NN-XT, Roland S-7xx, SoundFont 2, Yamaha YSFC.
  * New: Added support for per-instrument voice settings (polyphony and monophonic legato): Akai S1000, DecentSampler, Disting EX, Ensoniq Mirage, Logic EXS24, Reason NN-XT, Roland S-7xx, SFZ, Synthstrom Deluge, TAL Sampler.
  * New: Added support for group volume, panning and tuning offsets: Kontakt, DecentSampler, Logic EXS24, Synclavier, TX16Wx, Waldorf Quantum/Iridium.
  * New: Added support for a pitch low frequency oscillator (vibrato) with its rate, depth and delay: DecentSampler, DLS, SFZ, SoundFont 2. Previously any vibrato was dropped on conversion.
  * New: Source folders and files are now processed in a stable alphabetical order instead of the file-system enumeration order, so consecutive runs behave identically (and e.g. the QPAT import numbers are assigned in a predictable order).
  * New: Improved logging if WAV file could not be written.
  * New: Keep dots when making file names safe.
  * Fixed: Two filters which differed only in their cutoff envelope were treated as equal, so zones which are not identical could be combined into one; a filter with a cutoff envelope but without a cutoff velocity modulation could additionally throw an exception.
  * Fixed: Copying a sample zone did not copy the sequence position belonging to the play logic and did not copy the velocity modulator of the amplitude.
* 1010music bento
  * Fixed: With the "Trim start and end" processing option enabled the loop points were left at their untrimmed positions - the sample length was already corrected - so a trimmed sample with a non-zero start got a displaced loop.
* 1010music blackbox
  * Fixed: The choke group attribute of an unused template slot was written as "okegrp" instead of "chokegrp".
  * Fixed: The MIDI channel of a performance was written one channel too high and MIDI channel 16 was turned into "Off". The value is the MIDI channel 1-16 (where channel 1 doubles as the OMNI mode) and not an additionally offset one; OMNI is now written as channel 1 instead of switching MIDI input off.
* Ableton
  * Fixed: The warning that the round-robin configuration could not be translated was logged when it could be translated and not when it could not. The written file is not affected.
  * Fixed: No preset was written at all (the conversion failed with a "sample file not found" error) when a zone name contained one of the characters & . ' : / \ * ? " < > | - the sample file is written with those characters replaced by an underscore, but the preset looked it up and referenced it under the unchanged name.
  * Fixed: The upper velocity crossfade was calculated from the lower velocity crossfade value.
* AIFF
  * New: Added support for reading AIFC files with un-compressed PCM sound data, e.g. the little-endian ('sowt') files written by the Elektron Tonverk or the Teenage Engineering OP-1. Compressed AIFC files are still rejected with an error message.
  * Fixed: Converting an AIFF file with the file ending '.aiff' (instead of '.aif') deleted the source sample file: an internal workaround copies such files to a temporary file but the cleanup deleted the original instead of the temporary copy.
  * Fixed: Reading the sound data chunk of an AIFF file returned only the first few bytes (the bit resolution was mistaken for the data size), which corrupted the fallback conversion path for AIFF files that the Java sound system cannot read.
* Akai MPC500/1000/2000(XL)/2500/3000
  * New: Always create filter, even when cutoff is at maximum.
* Bliss
  * Fixed: The loop mode was only written when a zone had a loop, but a missing loop mode is read back as a forward loop, so zones without a loop turned into fully looped ones.
  * Fixed: The samples in a written preset or bank (.zbp/.zbb) were stored as raw source audio under a ".flac" name instead of being FLAC encoded, so neither Bliss nor ConvertWithMoss itself could read back a written file. The zone start/end trimming was skipped for the same reason.
* CWITEC TX16Wx
  * Fixed: Ignore modulation slots which are switched off.
* DecentSampler
  * New: Added a source option "Create one multi-sample per group": creates a separate multi-sample for each group (disabled groups included), e.g. for presets which contain several alternative kits as groups and switch between them via their user interface.
  * Fixed: Disabled groups were only skipped when written as enabled="0" but not as enabled="false". Presets that switch between several kits via a drop-down in their UI (each kit is a group and only one is enabled) were converted with all kits stacked on the same keys and playing at once.
  * Fixed: A loop which is explicitly disabled with loopEnabled="false" was still created when loop points were present; loops from the sample file chunks were imported as well in this case. Presets without the loopEnabled attribute are not affected.
  * Fixed: The panning of a group was not scaled, so any group with a panning moved all of its zones fully to one side.
* Elektron Tonverk Preset
  * New: Read the Grainer generator machine (granular playback of a single sample). Since grains cannot be represented in the multi-sample model, the sample is converted like a One-Shot and the granular engine parameters are not converted.
  * Fixed: An envelope hold time was dropped when writing a preset. It is now added to the decay time - the hold phase only exists in the device's AHD mode while the written envelope is always ADSR - the same way all other formats without a separate hold stage handle it.
  * Fixed: Writing a Tonverk preset failed in the packaged application with "Resource '.../tonverk/multi-template.tvpst' not found.
* Expert Sleepers Disting EX
  * Fixed: The amplitude envelope was only written when the internal hash code of the envelope value happened to be positive, so about half of all converted presets silently kept the factory default envelope instead.
  * Fixed: The envelope sustain level was never written and stayed at its maximum, so a percussive source (sustain 0) held at full level forever.
* Korg KMP
  * Fixed: Detector did hang on first found KMP file.
* Logic EXS24
  * New: Implemented Velocity -> Filter Cutoff Modulation (read/write)
  * Fixed: The panning of a group was read as an unsigned value and was not scaled, so a group panned fully left moved all of its zones fully right.
  * Fixed: The attack time at the lowest velocity was never written and stayed at 0, which gave all written presets an instant attack at low velocity.
* Polyend Tracker
  * Fixed: The filter cut-off envelope amount was written from - and read back into - the modulation depth as if that depth were a frequency in Hertz, but it is a normalized [-1..1] value. The written amount collapsed to nearly zero, so the filter sweep disappeared; both directions now use the normalized value.
* Reason NN-XT
  * Fixed: All loops were lost when reading a preset: the loop was created but never added to the zone. Writing loops was not affected.
  * Fixed: The pitch key tracking was never read, so zones with a reduced key tracking (e.g. fixed-pitch percussion) were imported as fully tracking.
  * Fixed: The depth of the filter envelope was written into the field of the pitch envelope, so the filter modulation was lost and the pitch modulation was overwritten with it.
* SFZ
  * Fixed: The velocity range was taken from the cross-fade opcodes, so it grew by the width of the cross-fade with every conversion (e.g. lovel/hivel 40/100 became 30/110 and then 20/120). The same was already fixed for the key range.
* Spectrasonics Omnisphere 3
  * Fixed: Envelope stages which are not set were written as "not a number" (attack, hold, decay and release) or as a negative sustain level. Unset times are now written as zero and an unset sustain level as the full level.
  * Fixed: The zone tuning was written and read as cents although the model value is in semi-tones, so the tuning was off by a factor of 100 against every other format (an Omnisphere-to-Omnisphere conversion was not affected since both directions had the same error).
* Synthstrom Deluge
  * New: Added an Output Type creator option (Synth/Kit, CLI DelugeOutputType) to write a drum kit instead of a synth (sound) preset. A kit writes one drum per note, consolidating velocity layers and round-robins to the loudest layer (a Deluge drum is a single sample). The type is chosen explicitly because a one-sample-per-note layout is not necessarily a kit (e.g. a per-note synth bass).
  * New: Added a "Consolidate kit" option (CLI DelugeConsolidateKit) which reduces a drum kit to one drum per type (kick, snare, hi-hat, ...) ordered by drum role following the factory TR-808 layout (kick on the lowest row), so a beat can be programmed without switching rows. The consolidated drums are labelled by their role for a clean read-out on the device.
  * New: Added a "Shorten kit name" option (CLI DelugeShortenKitName) which names a kit "NNN &lt;last name segment&gt;" (e.g. "80s hits SSS043 - Kit 07 - Full Kit 2" becomes "007 Full Kit 2") so it scrolls less on the device display; a trailing date/version suffix is removed while model numbers like TR-808 are kept.
  * Fixed: Kit drums were pitched by their keyboard mapping note, so a drum mapped to e.g. note 35 played 25 semitones too low (audible on toms). Kit drums now play at their natural pitch (transpose 0), like the factory kits; only an explicit detune is kept.
* TAL Sampler
  * Fixed: Read the pitch envelope depth from the correct matrix row.
  * Fixed: The sample "reverse" flag was never read as enabled: it is stored numerically (0/1) like all other TAL flags but was parsed as a true/false text boolean.
  * Fixed: Disabled groups were only skipped when written as enabled="0" but not as enabled="false". Presets that switch between several kits via a drop-down in their UI (each kit is a group and only one is enabled) were converted with all kits stacked on the same keys and playing at once.
* TX16Wx
  * Fixed: Envelope levels which are not set were written as -100%, which is a valid but completely different envelope. They now fall back to the neutral level.
* Waldorf Quantum/Iridium
  * New: Added a creator option to prefix written preset file names with a 5-digit import number (e.g. 05002-Name.qpat), mirroring the device's own export naming so the device assigns each preset to that number on import.
  * New: The oscillator volume and panning are now preserved instead of always being written as 0 dB / Center, so a Quantum/Iridium round-trip keeps them.
  * Fixed: The oscillator volume and panning overwrote the volume and panning of the sample map entries instead of being combined with them, which is what made a round-trip lose them.
  * Fixed: A preset without an oscillator panning panned all of its samples half right, because the converted [-1..1] panning was initialized with a value of the raw [0..1] range.
  * Fixed: The sample map referenced the samples with a different name sanitizing than the one used to write the sample files - an umlaut was transliterated in the map but kept in the file name, an '&' was kept in the map but replaced in the file name - so the device could not resolve the samples and showed the "Find Sample Map" screen.
  * Fixed: The sign of the fine tuning was inverted when reading a preset, so a Quantum/Iridium preset converted back to a Quantum/Iridium preset detuned its samples in the wrong direction.
* Roland MV-8000/MV-8800
  * Fixed: Reading a patch could hang with full CPU load and no output. The loop over the sample slots did not advance on an empty slot, and since a patch rarely uses all of its slots this affected almost every patch.
* Roland S-7xx
  * Fixed: The two envelope time key-follow fields were read as unsigned although they are signed.
* Roland ZEN-Core
  * Fixed: SVZ sample packs produced by Roland's own SF2-to-SVZ converter (e.g. the commercial "ARP Solina Strings" / Vulture Culture SOURCE packs) could not be read - their samples were detected as "50 channels" and the length calculation failed. These chunks embed a complete WAV file rather than raw PCM; the embedded WAV is now read directly.

## 19.0.0

* New: Added support for the Polyend Tracker (PTI) instrument format (thanks to Douglas Carmichael).
* New: Added support for the Renoise instrument (XRNI) format (thanks to Douglas Carmichael).
* New: Added support for the Synthstrom Deluge instrument format (thanks to Douglas Carmichael).
* New: Added support for the Elektron Tonverk preset (TVPST) (thanks to Douglas Carmichael).
* New: Added support for the Roland MV-8000/MV-8800 patch format (MV0) (thanks to Douglas Carmichael).
* New: Added support for the Roland ZEN-Core sound format (SVZ) (thanks to Douglas Carmichael).
* New: Added support for the Synclavier Regen timbre/library format (SFLC) (thanks to Douglas Carmichael).
* New: Added support for the Roland MC-707/MC-101 project format (MPJ) (thanks to Douglas Carmichael).
* New: Added support for the Fairlight CMI 3 - read only (thanks to PythonBlue).
* New: Added support for the Downloadable Sound format (DLS) - read only.
* User Interface
  * New: Improved user interface for long lists of formats.
  * New: Added menu item when right clicking a log message to open the mentioned folder (if there is one).
  * Fixed: The source format list showed a stray comma before the file extensions (thanks to Douglas Carmichael).
* Backend
  * New: Added support for sustain / 'loop until release' loop mode (the loop runs while the key is held and then plays the remainder of the sample on release, as opposed to a continuous loop) - Ableton, Ensoniq EPS/ASR, EXS24, NI Kontakt, Renoise, SoundFont 2, SFZ, SXT, Tonverk (thanks to Douglas Carmichael).
  * New: Added support for filter cutoff keyboard-tracking: Ableton Sampler, Akai AKP/AKM, Akai S1000, Bliss, Ensoniq, EXS, Omnisphere, SXT, Roland, SFZ, Synthstrom Deluge, TAL Sampler, TX16W, Waldorf, Yamaha YSFC.
  * New: Added several new tags for category detection.
  * New: Added an opt-in metadata option "Category tag at name start declares the category" (off by default): many commercial libraries prefix each preset name with its category (e.g. 'PAD Solina', 'BASS Growler'). When enabled, such a prefix takes precedence over keyword matches elsewhere in the name, which could otherwise win accidentally (e.g. 'BELL Vibrato Strings' was detected as Strings instead of Bell), and common abbreviations (BRAS, DRM, FLUT, GRAN, ORG, PERC, PHYS, PLUK, POLY, REES, STRG, SWEP, VOC) are recognized as well. Also added 'Reese' as a Bass category tag (thanks to Douglas Carmichael).
  * New: Added an opt-in *Snap loops to zero-crossings* processing option.
  * New: Added a *Transpose* processing option (-24 to 24 semitones, CLI -Zp): moves the root notes of all samples so the presets play higher or lower without changing which sample is mapped to which key (thanks to Douglas Carmichael).
  * Fixed: Ignores hidden files/folders and the known Windows system folders when checking for empty-folder (thanks to Douglas Carmichael).
  * Fixed: A library name typed with its file ending (e.g. "MyLibrary.xrni") produced a doubled-up file name ("MyLibrary_xrni.xrni") - the ending is now recognized for every destination format (thanks to Douglas Carmichael).
  * Fixed: The "Trim start and end" processing option cut the audio to the zone's start/end but left the loop points at their old positions, so a trimmed sample with a non-zero start got a displaced loop - the loop end could even point past the end of the trimmed audio. The loop points now move with the cut (thanks to Douglas Carmichael).
  * Fixed: Replaced the external FLAC encoder library with an own implementation: the library crashed on samples whose length modulo 4096 was 2, 3 or 4 (e.g. "The FLAC encoder failed for sample '...'" when writing Renoise files; SFZ with FLAC option, Bliss and Synclavier Regen were affected as well) (thanks to Douglas Carmichael).
  * Fixed: Fixed some potential NullPointerExceptions.
* 1010music (thanks to Douglas Carmichael)
  * Fixed: The amplitude decay and release times were written with a different time scale than the one used when reading them back (25 seconds instead of 38 seconds full-scale), so a converted blackbox/Bento preset played its decay and release noticeably shorter than the source. The write scale now matches the read scale.
* disting EX (thanks to Douglas Carmichael)
  * Fixed: A misplaced parenthesis in the amplitude decay conversion divided only the decay time (not hold plus decay) by the time constant, so any hold time was effectively dropped from the written decay.
* Elektron Tonverk Multisample (thanks to Douglas Carmichael)
  * New: Relabelled "Elektron Tonverk Multisample" to not confuse it with the new "Elektron Tonverk Preset".
  * Fixed: Loops were dropped when reading the multi-sample mapping (.elmulti/.eldrum) format - the loop was parsed but never attached to the sample zone, so converted instruments lost their loop.
  * Fixed: A mapping slot without explicit sample-trim points read a sample start and end of -1 instead of the whole sample (e.g. a converted Waldorf QPAT then showed a sample start and end of -1 on the device).
* EXS24
  * New: Read/write filter envelope depth from/to modulation matrix.
  * Fixed: Loop type was not applied.
  * Fixed: Envelope times were converted from the EXS24 parameter linearly, but the device applies a fourth-power curve, so short times were greatly overstated - and the attack stage additionally skipped even the linear scaling, coming out about 12.7 times too long on top of that. A quick attack (e.g. 7.5 ms) was read as over a second, so plucked and struck instruments faded in too slowly to be heard and appeared silent. Envelope times are now converted with the hardware-calibrated curve seconds = 10 * (parameter / 127)^4, matching Logic to within one percent (thanks to Douglas Carmichael).
* FLAC/OGG
  * Fixed: FLAC or OGG samples stored inside a ZIP archive (e.g. discoDSP Bliss or DecentSampler libraries) could fail to decompress.
  * Fixed: Stereo (multi-channel) samples stored in a compressed format were truncated to half their length when decompressed while writing to an uncompressed destination.
  * Fixed: Implemented workaround for converting 32-bit FLAC files (might not always work).
  * Fixed: The number of sample frames (and the bit resolution) of an OGG file was reported as -1, since Vorbis does not store them in its header. Every destination format that works with the sample length wrote corrupt values for OGG sources - e.g. a Waldorf Quantum/Iridium preset converted from an SFZ with OGG samples wrote its loop points as large negative numbers instead of [0..1] fractions, so the device could not resolve the sample maps and showed the "Locate Samples" screen. The frame count is now read from the granule position of the last Ogg page (thanks to Douglas Carmichael).
  * Fixed: Decoding an OGG file dropped the final Vorbis block (about 10ms for a 44.1kHz file): the Java Sound wrapper around the decoder stops draining it at the last whole block and ignores the end-of-stream length trim. Every converted sample came out slightly short and sample loops ending at (or near) the end of the file lost their loop end. OGG files are now decoded with a direct decoder that drives the same underlying engine but emits all sample frames - the output length matches the granule position of the last Ogg page, so sample positions and loop points are sample-exact (thanks to Douglas Carmichael).
* Maschine 1
  * Fixed: File version number was always written as 0.
* Maschine 2/3 (thanks to Douglas Carmichael)
  * Fixed: The modulation (filter/pitch) envelope times were converted incorrectly. When reading, the attack and decay were left in milliseconds instead of seconds (a thousand times too long) and the release skipped the time-curve mapping entirely; when writing, the release skipped that mapping as well. The modulation envelope now uses the same conversion as the amplitude envelope.
* MPC
  * Fixed: Program in XTY file was not read.
* Omnisphere
  * New: Added support for reading envelope slopes.
  * New: If the required folder structure is not found when reading an Omnisphere preset, the files are now also searched in the same folder as the preset file.
  * Fixed: Reading an Omnisphere preset with multiple sample voice elements did only return the samples of the last voice.
  * Fixed: Save formatting of ampersand character when writing.
* SoundFont 2 (thanks to Douglas Carmichael)
  * New: A note is logged when the analyzed sample pitches of a preset consistently contradict its root keys by whole octaves, so presets that will sound octaves off are visible before converting (several E-mu E4 Producer Series presets carry roots one octave above the samples' true pitch) - the new Transpose processing option can correct this.
  * New: Added a "Keep mismatched stereo samples as mono" source option (off by default). Some SoundFonts - notably commercial E-mu banks - carry unreliable stereo links that flag two unrelated mono samples as a stereo pair; if their left and right halves also differ in length they were welded into a single stereo sample. When the option is enabled a length mismatch keeps the two samples separate as mono (a pitch or sample-rate mismatch always does). It is off by default because some banks contain genuine stereo pairs whose channels differ slightly in length.
  * Fixed: "Marker" presets that reference no samples (commercial SoundFonts often include one or two named after the vendor or copyright, e.g. "E-mu Systems 2007") were converted into empty instruments. Presets without any samples are now skipped.
  * Fixed: Marker presets whose samples contain only digital silence are now skipped as well - the E-mu E4 Producer Series banks mark their vendor presets with half a second of dithered silence instead of no sample at all.
  * Fixed: Stereo pairs with one channel that simply carries extra frames at its start (its loop and its length are offset by the same amount, e.g. every right channel sample in the DigitalSoundFactory E-mu E4 banks is 1 frame longer and loops 1 frame later) are now re-aligned when the channels are combined, instead of writing a skewed stereo file and warning about a loop mismatch.
  * Fixed: The "left and right samples do not match" notices (differing pitch, sample rate or length) are now only shown when the "log unsupported attributes" option is enabled, so a normal conversion of a quirky bank is no longer flooded with warnings.
* TX16W
  * Fixed: First check if the referenced absolute sample file path exists before searching all local folders.
* Waldorf Quantum/Iridium (thanks to Douglas Carmichael)
  * New: The preset Author and Bank fields can now be set with the *Author* and *Bank* creator options (or the CLI parameters QPATAuthor / QPATBank); leaving them empty keeps the values from the source. This lets a converted library be tagged so its presets are grouped and browsable by author and bank on the device.
  * New: A layered preset - one that stacks several samples on the same note (e.g. a body plus a swell, common in rompler banks) - is now spread across the three oscillators instead of collapsing into one, so the sound keeps its full body. Each set of zones that would sound simultaneously gets its own oscillator (up to three).
  * Fixed: Sample Loop mode 2 was not set to alternating but backwards.
  * Fixed: Samples were referenced with a leading drive number (an absolute path such as `4:samples/...`). This caused two problems on the device: a preset placed on a drive other than the hard-coded one showed the "Find Sample Map" screen and the samples had to be located by hand, and the device doubled the prefix when using its own "Export -> With Samples" (e.g. `3:2:samples/...`), so the samples could not be backed up. Sample paths are now written relative to the preset, which the device resolves against the folder the preset was loaded from - the samples load automatically on any drive and export/back up cleanly (confirmed on Iridium OS 4).
  * Fixed: A very short envelope time (at or below 0.06 seconds - in particular a zero attack, decay or release) was written as an out-of-range parameter value; exactly zero produced negative infinity. The corrupt value could cause a click at the start of every note on the device. Such times are now clamped to the shortest representable value.
  * Fixed: A very short but non-zero envelope attack, decay or release (below the ~0.06 second device minimum) collapsed to parameter value 0, i.e. an instant stage, which still clicked on note-on and note-off for samples that do not start or end at a zero crossing. Non-zero times are now clamped up to the shortest audible value instead of to instant, while a genuine zero stays an instant stage (verified on Iridium hardware).
  * Fixed: A patch with more than one sample map (a multi-oscillator sample-based patch) wrote every map's resource offset as 0, so on the device maps 2 and 3 were read overlapping map 1 and their samples could not be located - the device showed the "Find Sample Map" screen. Each map's offset is now written as the running total of the preceding maps' lengths (verified on Iridium hardware).
  * Fixed: An amplitude envelope with no attack and no decay that sustains below full level popped at the start of every note - the device snapped to the 100% attack peak and instantly dropped to the sustain level. Such an envelope is now written flat (full sustain) with the sustain level folded into the sample gain, so the loudness is unchanged but the discontinuity is gone.
  * Fixed: A sample zone without an explicit start/end (e.g. converted from a format that stores only loop points) was written with a sample start and end of -1; the whole sample is now used.
  * Fixed: A preset created from a single sample played at a fixed pitch instead of following the keyboard, because the Particle oscillator was not switched to its "Normal" sample mode (thanks to Douglas Carmichael).
  * Fixed: Sample start/end and loop positions are now clamped to the [0..1] range expected by the device. Source formats may reference positions slightly beyond the length of the audio data, e.g. loop points authored for the original sample but shipped with a lossy-compressed file that decodes to a marginally shorter length.

## 18.1.1

* New: If the source does not contain pitch bend values, the default is now 2 semi-tones (instead of 0).
* Ableton
  * Fixed: Created files could not be opened if the source file did not contain a loop.
* Akai MPC
  * Fixed: Root note was not read from WAV file when missing in XML.
* Ensoniq EPS/EPS16+/ASR-10
  * Fixed: Samples had appended silence which doubled the length of the sample.
* Omnisphere 3
  * Fixed: Pitch-bend was scaled wrong.

## 18.1.0

* New: Added CLI parameters ProcessAlwaysResample and ProcessLoopCrossfade.
* New: Added processing option to set a fixed loop cross-fade.
* New: Redesign of processing dialog.
* Elektron Tonverk (thanks to Douglas Carmichael)
  * New: Sample chunks are only written when a loop is present and instrument/broadcast audio chunks are off by default since the Tonverk WAV parser is strict (factory files only contain 'fmt ', 'data' and 'smpl' chunks).
  * Fixed: The preset file is now written with the correct '.elmulti' extension (was '.emulti') which the Tonverk requires.
  * Fixed: Samples are now physically trimmed to the zone start/end instead of writing 'trim-start'/'trim-end' which the Tonverk only supports for single-file multi-samples and rejected the preset otherwise.
  * Fixed: Loop positions written to the preset file were not updated for re-sampling and trimming. Loops are also clamped into the sample boundaries and short single-cycle loops keep their exact length when re-sampling to prevent pitch drift.
  * Fixed: A velocity layer with velocity 0.0 made the Tonverk reject the whole preset and import the WAV files as loose samples. The factory default velocity is used instead.
  * Fixed: The key-center was written with an inverted tuning direction.
  * Fixed: Sample file references in the preset file could differ from the written WAV file names if a zone name contained characters which needed to be replaced. Samples are now named following the Elektron factory convention 'Name-VVV-NNN-note.wav'.
  * Fixed: 'keep-looping-on-release' is now written for looped samples (the Tonverk otherwise stops looping on key release).
  * Fixed: Preset names containing a single quote produced an invalid preset file.
* Ensoniq EPS/EPS16+/ASR-10
  * New: Added a 'P' in front of the Patch-number for better readability.
  * Fixed: EFE files which use "Instrument" instead of "Instr" as the file type identifier could not be loaded.
* Omnisphere 3
  * Fixed: Samples with a delayed play-back start were not written (empty db-file). 

## 18.0.0

* Added support for Elektron Tonverk elmulti.
* Added support for Omnisphere 3.
* Added support for reading Roland S-50, S-330, S-550, W-30.
* Added support for reading Roland S-750, S-770, S-760, DJ-70, DJ-70 MkII, and SP-700.
* Added support for loop tuning: Ableton ADV/ADG, EXS24, Korgmultisample, Kontakt, SFZ, YSFC (partially).
* New: Processing can now up-sample as well (option: 'Always re-sample').
* New: Removed renaming feature.
* New: Made settings and processing dialogs non-resizable.
* Fixed: Processing did not work when Normalize was not enabled.
* Fixed: Processing did not work for 12-bit samples.
* 1010music samplers
  * New: If there are overlapping sample zones which so far cannot be handled by the 1010music samplers, the overlapping ones are removed to create limited but working output files.
* Akai MPC
  * New: Combined "Akai MPC Keygroup" and "Akai MPC Project/Track" detectors to "Akai MPC Modern".
  * New: Added support to read JSON based .xpm files.
* Akai S1000/S3000
  * Fixed: Loops were not imported.
* ISO File
  * New: Added detection of Ensoniq EPS/ASR ISOs.
  * New: Added detection of Roland images.
* Kontakt 4
  * Fixed: Added some workarounds for malformed umlauts in author field.
* Korgmultisample
  * Fixed: Sample files are now already checked for existence during scanning the sources. If the sample file is not found, it is searched in the same folder as the korgmultisample file.
* NI
  * New: Renamed "Kontakt NKI" to "NI Kontakt".
  * New: Renamed "Maschine Sound" to "NI Maschine".
* SFZ
  * New: Improved layout of metadata header with long description texts.
* WAV
  * Fixed: When writing WAV files the padding byte was counted as content.
  * Fixed: When writing WAV files preserve the chunks 'meta', 'atem' and 'ID3 '.
  * Fixed: Don't overwrite WAV samples multiple times if they already exist
  * Fixed: Failed resolution conversions are now logged properly.
  * Fixed: Conversion from 32-bit float to 16-bit PCM did not always work.

## 17.1.0

* Added support for reading Ensoniq Mirage disks (*.hfe, *.img, *.edm).
* Added support for reading Ensoniq EPS/EPS16+/ASR-10 disks (*.hfe, *.img, *.gkh, *.ede, *.eda, *.efe).
* Ableton Sampler
  * New: Read/write of round-robin setting (requires Ableton 12).
  * New: Add a creator option to either write files for Ableton 11 or Ableton 12.
  * New: Constant Power XF is set now to true (instead of linear crossfade).
  * Fixed: Transposition was off by 1 octave when writing.
* EXS24
  * Fixed: Group volume was not decoded correctly.
* Yamaha YSFC
  * Fixed: Samples need to be fixed to 44.1kHz (includes up-sampling).

## 17.0.0

* Added support for reading Akai MPC60 programs.
* Added support for reading Akai MPC500/MPC1000/MPC2500 programs.
* Added support for reading Akai MPC2000/MPC2000XL/MPC3000 programs.
* Added support for reading Akai S900/S950 programs.
* Added specific entry for Akai S1000/S3000 (and not only generic ISO). Searches for IMG files as well.
* New: Source formats show their file endings with a tooltip.
* ISO File
  * New: Added support for MPC2000 format.
  * New: Shows an info text if it is a plain ISO 9660 file which can be accessed with OS functionality.  
* Korg KMP
  * Fixed: Velocity layers need to be stored in separate KMP files.
* Yamaha YSFC
  * Fixed: Libraries are now limited to a max. of 128 performances.
  * Fixed: The performance names are now limited to 20 characters.

## 16.5.1

* Fixed: Processing: Sample reduction did not always work and improved logging.

## 16.5.0

* Added support for discoDSP Bliss.
* Added option to maximize samples.
* Added several options to minimize the size of a multi-sample.
* New: Improved sample writing progress logging output.
* Fixed: Don't report WAV files with padded zeros at the end as broken.
* 1010music Samplers
  * New: If the source material contains layered samples, a warning will be displayed.
* DecentSampler
  * New: Write seqLength attribute for group as well.
* Kontakt 5+
  * Fixed: Envelope hold and decay times were reversed.

## 16.2.0

* Added support for reading Akai MESA (*.s3p).
* Added support for reading Akai S1000/S3000 series images (*.iso).
* Fixed: Gain could not be set below +0.125dB.
* Fixed: Reading broken WAV files could make ConvertWithMoss hang.
* Ableton ADV, Sf2, TX16W, Yamaha YSFC
  * Fixed: Negative fine tuning values could be off by 1 when written.
* Akai AKP, MPC XPJ/XTY, TAL Sampler, TX16W
  * Fixed: Reading: Pitch-bend down was inverted (pitching up instead of down).
* DecentSampler
  * Fixed: Creating presets did miss adding seqMode attribute for round_robin groups.
* EXS24
  * Fixed: Writing: Coarse and fine tuning was always set to 0.
* Sf2
  * Fixed: 24-bit samples were not extracted correctly when read.

## 16.1.1

* Fixed: Application could not be closed if it was installed for the first time.
* Kontakt
  * Fixed: Prevent a crash when InternalModulator cannot be read.

## 16.1.0

* Added support for reading Akai MPC XPJ and XTY files.
* Akai AKP/AKM
  * New: Renamed "Akai S5000/S6000" to "Akai AKP/AKM".
  * New: Added reading support for Akai Z4/Z8/MPC4000 AKP/AKM format.
  * New: Added version information to the log file.
  * New: Improved conversion of filter resonance.
  * New: The root note is now modified instead re-pitching it via tuning parameter.
* Akai XPM
  * Fixed: Never read loops from WAV files.
* SFZ
  * Fixed: Prevent creation of filter type with poles not supported by SFZ (2 poles will be set in such a case).

## 16.0.0

* Added reading support for Akai S5000/S6000 AKP/AKM format.
* User Interface
  * Moved several setting to a specific Settings dialog.
  * Updated button icons.
* Fixed: Tuning value was set for panning.
* Kontakt
  * Fixed: Tuning was not written correctly.
* MPC Keygroups
  * New: Added an option to ignore loops

## 15.5.1

* Fixed: Split-stereo files were not combined into stereo files for formats which require it (e.g. Bento).

## 15.5.0

* Added support for 1010music Bento
* Fixed: The header of written FLAC files did not contain the sample length, which is valid but many readers rely on that value and crash otherwise.
* 1010music blackbox
  * Fixed: Empty sample trick for silent ranges was applied to single presets as well but the sample was not added.
* DecentSampler
  * Fixed: If the *Template and resources folder* was not set, the current folder was copied completely.
* Maschine 2/3
  * Fixed: Added workaround for presets which have set *Sampler* in the sound info as their name.
* MPC
  * New: The file version and source platform is now logged.
  * New: Improved check for valid loops. If none is present it is loaded from the WAV file if present.
* TAL Sampler
  * New: Conversion does not stop after first missing sample. All missing samples are logged.
  * Fixed: Could not read file when the program element had more than 200 attributes.
  * Fixed: Version 11 of the format has now a double to indicate of a layer is enabled or not which led to empty results.
* Yamaha YSFC
  * Fixed: End of loop was always set to the end of the sample.

## 15.1.0

* New: Added support for Maschine 1 MSND files.
* Fixed: Application icons show up again.
* Maschine MXSND
  * Fixed: Older Maschine 2 files were not converted correctly or did show exceptions.
* MPC Keygroups
  * Fixed: Don't read loops from WAV files which can cause unwanted full loops.

## 15.0.0

* New: Added support for Maschine MXSND files.
* Fixed: Restoration of main window on startup ensures that it is at least 25% visible on the screen.
* Fixed: CLI: Some parameters could be falsely rejected.
* 1010music
  * Fixed: Improved lookup of samples when reading presets.
* EXS
  * Fixed: Read loop cross-fade was not calculated correctly (integer instead of double).
  * Fixed: Loop cross-fade was written as samples not as milliseconds.
* SF2
  * New: Use all metadata fields for category detection if none could be extracted from the path.
* SFZ
  * Fixed: Read loop cross-fade was not calculated correctly (integer instead of double).
  * Fixed: Writing loop cross-fade was not calculated correctly (was rounded to full seconds).

## 14.2.0

* Kontakt
  * Fixed: Reading: Fixed an issue reading internal modulators.
* Korg KSF
  * Fixed: Reading: The play-back end is now set to the length of the sample to prevent issues with output formats which require the end (e.g. Korg wavestate).
  * Fixed: The KSF loop end is exclusive and therefore was off by 1.
* Soundfont 2 (thanks to Douglas Carmichael)
  * New: Added option to resample 24bit to 16bit.
  * Fixed: Always writes a global chunk.

## 14.1.0

* Logging: Improved logging output of missing samples. Added ConvertWithMoss version number and source/destination-format to log.
* Sample search: Added support for finding samples with wrong upper/lower case in the extension of the samples name.
* Improved processing cancellation.
* DecentSampler
  * New: The value for the amplitude velocity sensitivity is now initialized in the template via the new variable %ENV_VELOCITY_SENSITIVITY%.
  * New: The delay Mix default value is now set to zero in the template.
* Kontakt
  * Fixed: Reading of Soundinfo could fail in rare cases with file version 4.2.
  * Fixed: File lists of version 4.2.4 and 5.0.x were not always read correctly.
* Yamaha YSFC
  * Fixed: Montage files were not written correctly.

## 14.0.0

* The application can now be run without the user interface for batch processing via the command line interface (CLI). See the manual for details.
* The destination type has now a new option which allows to create performance libraries. Currently, only the Yamaha YSFC format is supported.
* 1010music
  * New: Can be a source format for performances.
  * New: Accept sample cells which are set to granular as well as a source.
  * Fixed: Filter cutoff frequency was not read correctly.
* Kontakt
  * New: Can be a source format for destination types library and performance.
  * Fixed: MIDI channels for Kontakt 4.2 multis were not read.
* Korgmultisample
  * Fixed: Potential crash when source file has no creation date set.
* TX16Wx
  * New: Can be a source and destination format for performances.
* Yamaha YSFC
  * New: Can be a source and destination format for Performances.
  * Fixed: Pitch Key Follow Sensitivity was not read/written.
  * Fixed: Filter types were not always mapped correctly.

## 13.1.0

* DecentSampler
  * New: Amplitude envelope settings are now aggregated to group or instrument level if they are identical.
  * New: The template effects.xml is now integrated into the ui.xml for simplicity reasons and brings new features (see the manual!).
  * New: Added an option to always add a low-pass filter on a group level. Enable it if you want to have controls for a filter envelope in your template.
  * New: Added a more fancy UI template with a volume envelope, filter incl. envelope, delay, reverb effect and pitch-modulation via mod-wheel.
* Korg KSC/KMP/KSF
  * New: KSC files get now a DOS-safe filename as well. Check for duplicated names is now separate for folders and normal files.
* Sample Files
  * New: Added option to ignore the loops in the source sample files.
* SFZ
  * New: Amplitude envelope settings are now aggregated to group or global level if they are identical.

## 13.0.0

* New: Rearranged the destination area of the user interface. There is now a new section which allows to switch between creating single patches, libraries containing multiple patches and performances which contain a certain configuration of patches (e.g. different MIDI channels). Output formats are filtered to the ones which support these options.
* New: Improved maximum size of RIFF files that can be written.
* Fixed: Envelope could be wrong if the input envelope uses the hold-time instead of decay-time and the output format does not support a hold-time.
* Fixed: The logging does now always scroll fully to the end when the conversion or analysis process has finished.
* 1010music format
  * New: Can be a destination format for Performances (see the manual for details).
  * New: Stereo-split samples are now combined (if possible) to stereo samples since the format does not support panning on a sample level.
* Kontakt
  * New: Kontakt can be an input format for Performances (see the manual for details).
  * New: Kontakt 4.2-7: Pitchmodulation by Pitchbend and Amplitudemodulation by Velocity are now read.
  * Fixed: Fixed crash with reading envelopes from NI-container.
* Decent Sampler
  * New: Write: There are now templates for the UI and effect sections which can be modified as well as further resources can be added automatically. See the manual for more info.
  * New: Read: Filter and pitch envelopes are now read as well.
  * Fixed: Read: Loops were not read from wave files when loop info was missing in DecentSampler file.
  * Fixed: Read: seqMode and seqPosition were falsely reported as not used.
  * Fixed: Write: Curve settings were not applied for filter and pitch envelopes.
  * Fixed: Write: Pitch envelopes do work now.
* Korg KSC/KMP/KSF - Read
  * New: Added option to load KSC files (instead of only KMP). Combines related mono files into stereo files.
  * New: The long name stored in the KMP is now set as the multi-samples name instead of the short filename.
* SF2
  * New: Added support to write as library (adds all found source-multi-samples into 1 sf2 file).

## 12.2.2

* Fixed: Checking for empty output folder ignores now the ConvertWithMoss log file.
* EXS
  * Fixed: The loop end was off by 1.
* SF2
  * Fixed: Added support for reading missing generators: startAddrsOffset, endAddrsOffset, startloopAddrsOffset and endloopAddrsOffset.
* SFZ
  * Fixed: Loops were not read from wave files when loop info was missing in SFZ file.

## 12.2.1

* EXS24
  * Fixed: Creating EXS files was broken (0 > -24).
* Kontakt 2
  * New: Round-robin information is read.
* Reason NN-XT
  * Fixed: Sample indices were not written correctly (every group started again to count from zero).

## 12.2.0

* Fixed: Sample files with problematic characters in their name got updated accordingly but not the references to them.
* Ableton ADV
  * Fixed: Reading: Velocity range settings did overwrite the key range settings.
* Kontakt 1/2
  * Fixed: Improved detection of metadata like name, category and description.
* Kontakt 5-7
  * New: Reading amplitude and pitch envelopes is now supported.
  * New: Added automatically finding samples with wrong absolute or relative paths.
  * Fixed: Monolith NKIs which referenced a NCM file more than once could not be converted.
  * Fixed: AIFF files could be treated as WAV files.
* WAV - Read
  * Fixed: Split stereo files were not combined to stereo file instead only the left side was included.
  * Fixed: Samples could (still) have doubled file endings (.wav.wav).
* Waldorf QPat
  * Fixed: Split stereo files were not combined to a stereo file instead only the left side was included.
  * Fixed: Fine tune was applied in the wrong direction.

## 12.1.0

* Fixed: Most of the created files had two dots before the file extension.
* Fixed: Output folder was not checked for existence when only Analyze was executed but it is required now for the log file.
* Fixed: Crash when left/right WAV files should be combined to stereo.
* DecentSampler
  * Fixed: Added workaround for absolute sample paths in dslibrary files.
* Kontakt
  * New: Improved category detection, especially for Instruments in NKM files.
* Kontakt 1/2
  * Fixed: Improved lookup of sample files which are referenced by absolute paths.
  * Fixed: Added support for file paths which include encoded UTF-8 characters in the format of %xxxx.
* Kontakt 5+
  * Fixed: File could not be read if a sound description was set.

## 12.0.0

* New: Implemented a new logging component. Much faster and does not crash anymore.
* Fixed: Sample files with illegal file system characters could not be created.
* Yamaha YSFC
  * New: Performances can be created in destination libraries for Montage and MODX/MODX+ (optional).
  * New: Performance data of Montage and MODX/MODX+ can now be read and applied.
  * New: Waveform data of Montage M (*.Y2U) can now be read as well.
  * New: Added progress logging when extracting samples from a library.
  * Fixed: Library files of pre-Montage models were not read correctly.
  * Fixed: Waveform panning was not always correct.

## 11.7.0

* New: Writing of samples can now be cancelled as well.
* Fixed: Logger text is now cleared regularly to prevent a crash. To have the log still available, all messages are now logged into a file ConvertWithMoss.log which is created in the output directory.
* Kontakt
  * Fixed: Regression: Reading Kontakt 5-7 file lists were broken.
  * Fixed: NCW files are now only read when needed for writing and the memory is freed up directly afterwards to support NKIs which reference a very large amounts of NCW files.
* Korg KMP
  * New: KSF files which reference another KSF file are now read properly.
  * New: Reading: Applied +12dB option.
  * New: KMP/KSF files which contain SKIPPEDSAMPLE as a filename are now ignored (conversion was canceled previously).
* Sample Files
  * New: Notify about the number of sample files found in a folder before the mapping starts.

## 11.6.0

* EXS24
  * New: Added support for round-robin. Files are larger now since this info is in an additional block.
  * Fixed: Reading: group indices were off by 1.
* SFZ
  * New: Added support for round-robin on group-level (not only zone-level).
* Kontakt
  * New: Added support reading for Kontakt 8
  * New: Added support for reading new file lists in 7.10+.
* Korgmultisample
  * Fixed: Files created with Sample Builder 1.2.7 could not be read.
  * Fixed: If a korgmultisample file was located in a subfolder, its samples could not be found.

## 11.5.0

* Added support for Waldorf Quantum MkI/MkII, Iridium, Iridium Core sample format.
* Checking if destination folder is empty ignores now OS thumbnail files like .DS_Store on MAC and Thumbs.db on Windows.
* Decent Sampler
  * New: Added logging of line/column numbers with the error if the dspreset file cannot be parsed.
* EXS24
  * Fixed: Parameters were not correctly read/written. Already created files should be created again.

## 11.4.0

* Decent Sampler
  * New: Added support dspresets using AIFF files.
  * New: Added option to (not) log unused XML elements and attributes. This is off by default since the warnings confused many users.
  * New: Tweaked envelope times a bit.
  * New: Removed groups which are disabled (since there is no way to translate the modulated activation to other formats).
  * New: Filters on group level are now read as well.
  * New: Improved mapping of round-robin
  * Fixed: Added support for note numbers with a prefixed 0 (e.g. '060').
  * Fixed: Global filter was not read.
* EXS24
  * New: Removed excessive logging when searching for a sample.
  * Fixed: Data chunk offset was mostly not correctly written to EXS.
* Sample Files
  * New: Implemented workaround for reading WAV files with a non-standard chunk at the end.
* Sf2
  * New: Added option to (not) log unused SF2 generators. This is off by default since the warnings confused many users.

## 11.3.0

* Ableton ADV
  * Fixed: Date of last sample change was in milli-seconds but needs to be seconds. Ableton 12 refused to load the file.
* EXS24
  * Fixed: Reading failed due to a not-removed log-output.
* MPC Keygroups
  * Fixed: The loop crossfade was not converted correctly in both directions.
* Sample Files
  * New: Implemented workaround for reading broken WAV files which have the wave data after the data chunk.
  * Fixed: Sample detection stopped already when no files were found for one sample format.
  * Fixed: Do not stop detection when no common name could be found among the input samples but use the name of the first sample.

## 11.2.0

* New: Source and destination path stores now the last 20 selections.
* New: Implemented loading of AIFF files since some crashed the Java Sound API.
* DecentSampler
  * New: Added option to create a dsbundle as output format.
  * New: Added option to combine all detected multi-sample sources into one library or bundle.
* Korg KMP
  * New: Proper support for stereo files. Turns out these workstations cannot play back real stereo files, therefore, a stereo file needs to be split into 2 KMP files.
  * New: Additionally, a KSC file is created to ease loading of stereo files.
  * New: Added 2 options to increase the volume.
  * New: Added option to split source groups into individual KMPs.
  * New: Increased sample rate limit to 48kHz (was 44.1kHz).
  * New: Improved creating unique folder names for KMP files.
  * Fixed: Zones needed to be ordered by their upper key-limit otherwise the file did not work and could even crash the workstation.
  * Fixed: Reverse playback state was not read correctly.
  * Fixed: Prevent several characters in file names which could crash the workstation.
* MPC Keygroups
  * New: Added option to create up to 8 layers which is now supported with MPC Firmware 3.4.
* SFZ
  * New: Added support for reading SFZ files which reference other SFZ files with #include statements.
  * New: Added option to (not) log unsupported SFZ opcodes. This is off by default since the warnings confused many users.
* Soundfont 2
  * New: Added options to add the filename and the preset number to the resulting destination file names.

## 11.1.0

* New: AIFF/WAV files are now lazy loaded which keeps the memory usage down.
* EXS24
  * New: Increased the directories upwards search option to 6.
* KMP
  * Fixed: Creation did crash.
* Sample Files
  * New: Aggregated AIFF and WAV sources into 'Sample Files' source. Added AIFF, FLAC, NCW and OGG files as well. All types can be selected and detected at once.
  * Fixed: Note detection from file names could be wrong when flat notes were part of it (e.g. Eb2 was detected as B2).
  * Fixed: Category detection on sample file names did not always work

## 11.0.0

* Added support for Yamaha YSFC format (read/write: Montage, MODX/MODX+, read: Motif XS, Motif XF, MOXF).
* Bitwig Writing
  * New: Support for RIFF chunk updates (fixes issues with certain MPC WAV files as source).

## 10.6.0

* All formats
  * New: If multi-samples with the same name are created during a conversion process, unique postfixes are now appended.
  * Fixed: Average bytes per second was not stored correctly in WAV files.
* Kontakt - Reading
  * New: Support for NCW files with 32-bit float samples.

## 10.5.0

* Several accessibility improvements and fixes: 
  * Button mnemonics were partially broken.
  * Improved order of tabulator traversal.
  * Added more tooltip info
  * Set default button states, can be execute by pressing *Return*.
* Fixed: Switching off dark mode required a restart.
* All formats
  * Fixed: Fixed a crash when envelope was not set.
* AIFF/WAV
  * Fixed: Velocity layer information was removed from file names which lead to duplicate filenames.
* Reason NN-XT
  * Fixed: Reading/Writing negative tunings was broken.

## 10.2.0

* Kontakt 1-4, MPC Keygroups, Soundfont 2, TAL Sampler, TX16Wx
  * New: Added support for amplitude and filter velocity modulation.
* Kontakt - Writing
  * New: Improved pitch envelope.
* Kontakt 4.2-7 - Reading
  * Fixed: Group volume, panning and key-tracking was not applied.
* EXS, SXT, TX16Wx - Reading
  * New: Speed up finding samples.
  * Fixed: If levels to search upwards was set to 0, it did not search downwards.
* WAV
  * Fixed: Reading/writing the pitch fraction field of the sample chunk was not always correct.

## 10.1.0

* All formats
  * Fixed: Increased the heap memory to 64GB to support larger source files.
  * Fixed: WAV files in 32-bit float can now be converted to 16-bit PCM (workaround for bug in Java AudioSystem).
* 1010music format - Writing
  * New: Added an option to trim samples with a delayed start.
* disting EX - Writing
  * New: Added an option to trim samples with a delayed start.
  * Fixed: The MIDI note for the switch (SW) was off by 1 octave (disting assumes C3 as MIDI note 48 instead of 60). This caused playback issues.
  * Fixed: Release trigger groups are now removed from the output since the distingEX does not support release triggers.
* SFZ
  * Fixed: Pitch bend was by factor 100 too small (semi-tones instead of cents).

## 10.0.0

* Added support for disting EX multi-sample preset format.
* All formats
  * New: Added support for amplitude and filter velocity modulation (1010music, Ableton ADV, SFZ). Only amplitude: DecentSampler, EXS24.
  * Fixed: Improved handling of missing root note information.
* 1010music format - Reading
  * Fixed: Samples could not always be found.
* EXS - Writing
  * Fixed: Filter cutoff was calculated incorrectly and could lead to silent patches.
  * Fixed: Envelope parts which were not set were handled incorrectly.
* SFZ - Reading
  * Fixed: Attributes of previous converted SFZ did leak into next conversion.
  * Fixed: Only create a filter when there is at least a cutoff or filter type attribute present.

## 9.5.0

* Added support to write Soundfont 2.
* All formats
  * Fixed: In rare cases key-ranges could be stored incorrectly if not fully present in the source file
* 1010music format - Writing
  * New: Set samtrigtype to zero if one-shot.
  * Fixed: Writing sample start, length and reverse were missing.
* DecentSampler - Read
  * Fixed: The sub-folder which contains the library/preset was added to the name which could cause issues in the destination format.
* Sf2 - Reading
  * Fixed: Pitch envelope was only set when a filter was present as well.
* TX16Wx - Read
  * Fixed: samples could sometimes not be found on Macos/Linux
* WAV - Read
  * New: Metadata is now read from info sub-chunks and stored in the Comment metadata field.
* WAV - Write
  * Fixed: Update of Broadcast Audio chunk did fail if no date/time metadata was set.
  * Fixed: Destination file name could be empty if 'prefer folder name' was selected.

## 9.0.1

* Ableton - Read/Write
  * Fixed: The template contained and error and resulting ADV files could not be loaded in Ableton.
  * Fixed: Names from ADG files were not unique.

## 9.0.0

* New: Added support for Ableton ADV (read/write) and ADG (only read) files.
* New: Added support for creating multi-samples from AIFF files and the contained metadata.
* New: Envelope improvements
  * SFZ: Added attack, decay and release slope attributes to amplitude, filter and pitch envelopes.
* DecentSampler - Read
  * New: Read/write amplitude attackCurve, decayCurve and releaseCurve attributes.
  * Fixed: When processing a dslibrary file the name of the library file was always used as the destination preset name instead of the dspreset name. Therefore, only one preset from the library was created.
* Kontakt 1-2 - Read/Write
  * New: Added attack curve to amplitude, filter and pitch envelopes.
* MPC Keygroups - Read/Write
  * New: Added attack, decay and release slope attributes to amplitude, filter and pitch envelopes.
* TX16Wx Read/Write
  * New: Added attack, decay and release slope attributes to amplitude, filter and pitch envelopes. Added all envelope levels.
* WAV - Read
  * New: If the name ends with a dash it is removed.
  * Fixed: Samples could have doubled file endings (.wav.wav).
  * Fixed: If Instrument chunks were present in the files, the conversion did not work (there was an error shown that the MIDI note could not be detected which was misleading as well).

## 8.5.1

* Kontakt - Reading
  * Fixed: In Kontakt 4.2 to 7 the loop data was not read correctly. This could create loops of length 0 for One-Shots.
* Multisample - Write
  * Fixed: Bitwig could not process the ZIP compressed samples due to an added info field. Additional info is removed again.

## 8.5.0

* Added support for reading and writing CWITEC TX16Wx (*.txprog) files.
* Added support for reading and writing Propellerhead Reason NN-XT (*.sxt) files.
* All formats
  * New: Added chunk update settings to all output formats that reference WAV files.
  * Fixed: Fixed some issues with conversion of filter and pitch envelope modulation depth.
* Decent Sampler
  * New: Minimum version is now set to "1.11".
  * New: Added support for new filter types: lowpass, lowpass_1pl, bandpass, highpass, peak and notch.
  * New: Added filter envelope.
  * New: Added support for panning.
  * New: Removed all knobs except reverb settings to be able to set these parameters on the samples level.
* Kontakt - Reading
  * New: Use category detection when category is set to 'New'.
* SFZ - Writing
  * Fixed: The length of the loop crossfade was calculated incorrectly.
* MPC - Writing
  * New: Set filter on groups from 1st zone of the group instead of the 1st zone of the 1st group.

## 8.0.0

* Added support for reading and writing Logic EXS24 files.
* Fixed: Font color of logger in light mode was wrong.
* NKI - Read
  * Fixed: A proper error message will be output if a sample file is missing.

## 7.5.0

* All formats
  * New: Implemented workaround to accept AIFF files with an ending of 'aiff' (instead of only 'aif').
* 1010music format - Writing
  * New: Added option to convert samples to 24bit/48 kHz which saves a bit on processor power on the 1010music devices.
* Korg KMP - Writing
  * Fixed: Loop points were not correct when the source sample was not 44.1kHz.
* SFZ - Reading
  * New: Added support for SFZ files which use sample files in OGG or FLAC format.
* SFZ - Writing
  * New: Added option to create FLAC samples.
  * New: Added options to write instrument, sample and broadcast audio chunks.
* TAL Sampler - Reading
  * Fixed: Metadata configuration widgets were missing.

## 7.4.0

* Added support for 1010music format (blackbox, tangerine, bitbox).
* All formats
  * New: Support for creation date/time in formats which support it.
  * New: Unsupported WAV file metadata chunks are kept when read/written.
  * New: Samples in ZIP files get the modification date of the multi-sample source.
  * New: Added 'Hammond' as organ synomym and 'Ambient' and 'Atmo' as pad synonyms in category detector.
  * Fixed: Tab labels were not visible on Linux.
* WAV - Reading
  * New: Reads metadata (originator, description, creation date/time) from the broadcast audio chunk (if present) of the 1st WAV file.
* WAV - Writing
  * New: Added options to write instrument, sample and broadcast audio chunks.
  * Fixed: WAV file chunks were not aligned to multiples of 2.
* SFZ, DecentSampler, MPC Keygroup, TAL Sampler - Reading
  * New: Reads metadata (originator, description, creation date/time) from the broadcast audio chunk (if present) of the 1st WAV file.
* SFZ, DecentSampler, MPC Keygroup, TAL Sampler - Writing
  * New: Writes metadata (originator, description, creation date/time) to the broadcast audio chunk of all WAV files.
* MPC - Writing
  * Fixed: The sample chunk of a MPC destination WAV file was missing the number of loops value.

## 7.3.0

* Added support for TAL Sampler format (reading + writing).
* Improved user interface.
* Sf2 - Reading
  * Fixed: 24 and 16 bit detection were flipped and produces an exception.
* SFZ - Reading
  * New: AIFF files can be used as input.
* Kontakt - Reading
  * Fixed: Zone tuning was not set correctly.
  * Fixed: If a file was referenced more than once in a monolith, all of them had the same zone settings.
* Korg KMP - Reading
  * Fixed: Pitch tracking was inverted.

## 7.2.1

* DecentSampler - Writing
  * Fixed: Tuning was not set correctly
* Kontakt - Reading
  * New: Support for Kontakt 7.6.
  * Fixed: Kontakt 5-7: Sample zones from monolith files did miss all settings.
  * Fixed: Kontakt 5-7: Pitch was not handled correctly.

## 7.2.0

* Kontakt - Reading
  * New: Support for Kontakt 4.2 and 5-7 NKMs.
  * Improved: Detection of encryption.
  * Fixed: Improved Kontakt 5-7 file path reading and handling.

## 7.1.1

* Kontakt - Reading
  * Fixed: Regression from 7.1.0 - Kontakt 5-7 files could not be read at all.
  * Fixed: Kontakt 5-7 relative paths can contain redirections to parent directories which were not added.
  * Fixed: Support for Kontakt 2 files which contain an XML document with a leading UTF-BOM.

## 7.1.0

* Fixed: Loops could be incorrect if sample rate was not 44.1kHz and audio file metadata could be wrong as well in that case.
* Korg KMP/KSF
  * New: Convert source samples to support bit resolutions (8, 16) and maximum sample rate of 48kHz.
  * Fixed: Improved check for duplicated DOS file names and unique ones are now created.
* Kontakt - Reading
  * New: Kontakt 2-4 monoliths in big-endian encoding are now supported.
  * New: Added support for alternative Kontakt 1 file-ex sample path reference.
  * New: Added support for Kontakt 1.5 files.
  * Improved: Finding samples when absolute sample file paths are used.
  * Fixed: Fixed several issues with Kontakt 2-4 monoliths.
  * Fixed: NCW files with mid/side encoding were not handled correctly.

## 7.0.0

* '(Velocity) Layers' have been renamed to 'Groups' in the user interface.
* Fixed: Some issues with reading WAV files.
* MPC keygroups
  * Improved: Loop information is written to the WAV file which seems to be used by the MPC.
* Native Instruments NKI files - Reading
  * New: Conversion of Kontakt 4.2 - 7 files: metadata, zones, loops, NCW and monoliths files work but no support for envelopes and filters.
* Native Instruments NKI files - Writing
  * Fixed: Created Kontakt 1 files could be opened with Kontakt but not saved again due to the use of forward slashes for sample paths. Backward slashes are used now.
* Sf2 - Reading
  * New: Use filename (without ending) for instruments named 'NewInstr'.
  * Fixed: Panning setting was not corrected when mono files were combined to stereo.
  * Fixed: If left and right sample had different lengths, the shorter sample had data from the following sample added.

## 6.3.0

* Default volume envelopes are applied based on the detected category if none is present.
* Decent Sampler
  * Fixed: Read: Wrong velocity range (0-0) when velocity settings were missing.
* MPC keygroups
  * Fixed: Read/Write: Improved mapping of envelopes.
  * Fixed: Write: Pitch was not correct.
* SFZ
  * Fixed: Increased allowed range of pitch values.
  * Fixed: Panning was not read / written.

## 6.2.1

* Decent Sampler - Reading
  * New: Implemented workaround for invalid XML document (contains comments before XML header).
  * New: Added support for notes which are formatted as text instead of MIDI numbers.
  * Fixed: Groups were not detected.

## 6.2.0

* Added support for reading Native Instruments NKM files (Kontakt Multis) in Kontakt version 1-4.
* Native Instruments NKI files - Reading
  * For Kontakt 5+ NKI files the exact version number is displayed (but reading is still not supported).
* Native Instruments NKI files - Writing
  * New: Intensity of default envelopes is now set to 1 (was 0).
  * New: The default pitch envelope has now 0 for all parameters.
  * Fixed: Envelope hold and decay were flipped.

## 6.1.0

* Tabs are now ordered alphabetically.
* Bitwig Multisample
  * Fixed: If a loop was set to Off it was still applied.
* Native Instruments NKI files
  * New: Added support to write NKI files in Kontakt 1 format.
  * New: Added support for AIFF files (will be converted to WAV).
  * New: Added support for reading Kontakt NKI files stored in big-endian format. But could not test with any monolith file, therefore an error is shown.
  * New: Added support for pitch envelopes.
  * New: Added support for filter settings and cutoff envelope.
  * Fixed: High velocity crossover value did overwrite low velocity crossover.
* Korg KMP
  * Fixed: Extracting groups into single KMP files did overwrite the KSF sample files.

## 6.0.0

* New: Added option to rename multi-samples (thanks to Philip Stolz).
* New: Improved mapping of envelopes to MPC keygroups (thanks to Philip Stolz).
* New: Added support for reading Kontakt NKI files (only the format of the versions before Kontakt 4.2 are supported, thanks to Philip Stolz).
* Fixed: Added missing reading of panning value.

## 5.2.1

* Fixed: Bitwig Multisample files with old layer formatting had duplicated layers as output.
* Fixed: Missing trigger types in Decent Sampler files did show an unnecessary error.

## 5.2

* New: Added support for trigger type (attack, release, first, legato) for SFZ, Decent Sampler, MPC Keygroups (only attack, release on instrument).

## 5.1

* New: WAV files are added as destination format e.g. in case you only want to extract WAV files from SF2 files.
* New: Store WAV ending in lower-case when converted from MPC Keygroups.
* Fixed: (Bitwig) Multisample files must not be compressed for faster access. Bitwig can also handle compressed files but other hosts supporting the format might fail. If you created Multisample files with this converter, simply run a new conversion on them with Multisample as source and destination to fix the issue.
* Fixed: Created (Bitwig) Multisample metadata file contained wrong group indices (off by 1).

## 5.0

* New: Added reading/writing of Korg KMP/KSF files.
* New: Added icons to the buttons.

## 4.7.1

* Fixed: Name detection was broken (if 'Prefer folder name' was off).
* Fixed: Akai XPM: Velocity range was not read correctly.

## 4.7

* New: WAV: Layer detection pattern fields are now checked to contain a '*'.
* Fixed: WAV: Having the layer detection pattern field empty led to undetectable MIDI notes.
* Fixed: WAV: The order of potential note names in file names could have been wrong and therefore a detection could fail.

## 4.6

* New: SF2, SFZ, MPC: Support for Pitch bend range settings.
* New: SF2, SFZ, Decent Sampler, MPC: Support for filter settings (incl. filter envelope).
* New: SF2, SFZ, MPC: Support for Pitch envelope settings.
* Fixed: SFZ: Logging of unsupported opcodes did add up.
* Fixed: SFZ: Sample paths in metadata now always use forward slash.
* Fixed: Decent Sampler: Sample files from dslibrary could not be written.
* Fixed: Decent Sampler: Tuning was not read correctly (off by factor 100).
* Fixed: Decent Sampler: Round-robin was not read and not written correctly.

## 4.5

* New: Support for amplitude envelope: Decent Sampler, MPC Keygroups, SFZ: read/write; SF2: read
* New: Decent Sampler: Support 'tuning' and 'groupTuning' on group tags as well as 'globalTuning' on the groups tag.
* New: SF2: Support initialAttenuation generator.
* Fixed: SF2: Sample files extracted from Sf2 were always set as 44.1kHz.
* Fixed: SFZ: Presets with illegal characters were corrected for the sample folder name but not in the SFZ file reference.
* Fixed: SFZ: Loop attributes were not read when loop_type was missing.
* Fixed: SFZ: Loop attribute alternative names loopstart, loopend were not read.
* Fixed: SFZ: Loop was not set to off when no loop was present.
* Fixed: MPC Keygroups: Loop end was not set correctly if different from sample end.
* Fixed: Decent Sampler: group name was wrongly reported as not supported.
* Fixed: WAV: Check of sample chunks when combining mono to stereo does now only require to have the same pitch.
* Fixed: Error message for left/right mono samples with different pitch was missing.

## 4.0

* New: Added reading/writing of Korg Wavestate (.korgmultisample) files.
* New: Added reading of Akai MPC Keygroup files.
* New: Added the WAV creator detector parameters to SFZ, Decent Sampler and MPC Keygroups as well.
* New: Added a dark mode.
* Fixed: WAV: Detection of root note from sample names could be wrong when multiple options apply and the last one was wrong.
* Fixed: SFZ: Ignore illegal characters in SFZ files.
* Fixed: Bitwig multisample: Key tune parameter was not stored correctly.

## 3.2

* New: Support WAV files in extensible format.
* New: SFZ: Create names for groups without a name.
* New: SFZ: Check for trigger opcode but only 'attack' is supported.
* Fixed: SFZ: Key values which did not use MIDI note numbers were not read (e.g. c#3).
* Fixed: Improved handling of large chunks in WAV files.
* Fixed: Fixed issues with sample paths created on different OS.
* Fixed: Fixed some issues with error message formatting.
* Fixed: Do not create the top source folder in the output folder (only the sub-folders).

## 3.1

* New: Akai MPC Keygroup - round-robin groups are now converted (up to 4).
* New: Akai MPC Keygroup - more than 4 groups can now be converted; this creates multiple keygroups.
* Fixed: Akai MPC Keygroup - root notes of samples were off by 1.

## 3.0

* New: Added writing of Akai MPC Keygroup files.

## 2.2.0

* New: DecentSampler creator got some options to choose which controls to create and to make the sound monophonic.
* Fixed: WAV detector: Upper group was not always 127.

## 2.1.1

* Fixed: WAV detector did not read loops from WAV files.

## 2.1

* Fixed: WAV detector did also deliver results for empty folders.
* Fixed: Setup for created DecentSampler Filter and Reverb is working now.

## 2.0

* New: Added reading and writing of DecentSampler preset and library files.
* New: Improved note detection from file names.
* Fixed: SFZ detector - global_label was not read.
* Fixed: SFZ parser - Comments at line end were not removed which conflicted with attribute values.
* Fixed: WAV detector - Crash if left and right mono sample had different lengths.
* Fixed: Creating folders for SFZ could raise an exception.
* Fixed: Source and destination tabs could be removed.
