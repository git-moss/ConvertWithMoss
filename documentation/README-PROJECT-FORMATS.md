# Supported Project Formats

The following DAW project formats are supported, all of them can be read and written:

* [1010music bento project](#1010music-bento-project)
* [1010music blackbox preset](#1010music-blackbox-preset)
* [Akai MPC 3 project](#akai-mpc-3-project)
* [Bitwig Studio project](#bitwig-studio-project)
* [Cockos Reaper](#cockos-reaper)
* [DAWproject](#dawproject)

The features which are converted for each project format are listed on the page *Project* of the [table of supported features](https://github.com/git-moss/ConvertWithMoss/blob/main/documentation/SupportedFeaturesSampleFormats.fods), separately for reading and writing. Download the file and open it with a spreadsheet application like LibreOffice Calc. The colors mean:

* Green: supported
* Orange: partially supported
* Red: not supported or not possible with this format

## 1010music bento project

### Bento project as the source

Select the file *project.xml* in the folder of the project, which is located in the folder *Projects* on the memory card of the Bento. The converted project gets the name of this folder. To convert all projects, select the folder *Projects*. The samples are searched relative to the root of the memory card. Therefore, select the project directly on the memory card or in a full copy of it.

* The tempo and the name, volume, panorama, mute and solo state of all tracks are converted.
* The multi-samples of multi-sample tracks and the kits of one-shot tracks are converted if the destination format supports them (Akai MPC 3, Bento, blackbox and Reaper). DAWproject only gets their notes.
* If a multi-sample track is set to *Mono*, only one of the notes which start at the same time can be heard: the one which was added last. The others are removed and each note is shortened to the start of the next one.
* The notes of all sequences are converted. The pads of one-shot tracks use MIDI channel 10 and start with note 36 (C1) at the lower left pad.
* The loops of loop tracks are converted to audio clips, including volume, panorama and pitch. All loops of a loop group are played at the same time, additional tracks are created for them. If the beat count of a loop is set to *Auto* and the project was saved with an old firmware version, the number of beats is estimated from its length and the tempo of the project.
* External tracks are converted to ReaInsert (Reaper) and HW Instrument (Bitwig) including the MIDI channel and input gain. The ports cannot be converted, they are listed in the log.
* Each scene becomes a scene of the Clip Launcher. Additionally, an arrangement is created in which the scenes are played one after the other with their play count and a marker for each scene. Sequences and loops which are not used in a scene are added as additional scenes.
* The sound of wavetable, granular and slicer tracks, the sends, effects, the swing setting and reversed loops are not converted. To convert the multi-samples and kits of a project to other sampler formats, press the button *Multi-Samples* and use the format [1010music bento](README-FORMATS.md#1010music-bento).

### Bento project as the destination

The created projects require firmware 1.6 or newer.

The project is written to the sub-folder *Projects* of the selected folder. Select the root of the memory card or copy the created folder into the folder *Projects* of the memory card. Do not rename the folder since the project contains its name.

The option *Create Bento Scenes from* selects if the scenes are created from the arrangement or from the scenes of the project.

* The arrangement is split into up to 16 scenes at the markers and additionally after 16 bars. Repetitions are recognized and converted to the play count of the scene. Since each track can only have 8 sequences or loops, parts which return later use the same ones again. The markers are ignored if this allows to convert more of the arrangement.
* Notes are converted to sequences on multi-sample tracks. If a track only contains notes from 36 to 51 on MIDI channel 10 a one-shot track is created. Tracks which do not have a multi-sample or drum kit in the source project have no sound: load a patch for each of them on the Bento.
* Multi-samples and drum kits (from Akai MPC 3, Bento, blackbox and Reaper projects) are written including their samples, which are stored in the folder of the project. The Bento only has one setting for the level, panorama, tuning, filter and envelope of a multi-sample. If they are different for the samples, the most common level, panorama and tuning and the filter and envelope of the first sample are used.
* Drum kits are written to the 16 pads of a one-shot track. The notes from 36 to 51 use their normal pad. All others are moved to free pads, first the ones which are played. The log lists the moved notes and the ones for which no pad is left. Only the sample with the highest velocity is used for a pad.
* Tracks which only contain a multi-sample or drum kit but no notes are added if less than 8 tracks are used.
* Tracks with the Bitwig device *HW Instrument* or the Reaper plug-in *ReaInsert* with a MIDI device or channel are converted to External tracks including the MIDI channel and input gain. The ports cannot be converted: the MIDI port is set to *All* and the inputs *In 1* to *In 3* are used in turn, since an input cannot be switched off. Select the correct ones on the Bento, the log lists the original names. Such tracks are also added if they contain no notes and less than 8 tracks are used.
* The audio of a track is combined into 1 loop (WAV, 24 bit) for each scene. This includes the volume and fades of the clips. The loops have a fixed beat count, which means that they follow the tempo of the Bento.
* The volume and mute state of groups is applied to their tracks.
* The Bento supports 8 tracks. A track with notes and audio needs 2 of them.
* Tempo and time signature changes, automation, other devices and sends are not converted. The tempo is rounded to full BPM.

## 1010music blackbox preset

The blackbox has no projects, its presets contain the sounds, sequences and song scenes.

### Blackbox preset as the source

Select the file *preset.xml* in the folder of the preset, which is located in the folder *Presets* on the memory card. The converted project gets the name of this folder. To convert all presets, select the folder *Presets*. The samples are searched relative to the root of the memory card. Therefore, select the preset directly on the memory card or in a full copy of it.

* All pads with a single sample are combined to one drum kit (track *Kit*), which uses MIDI channel 10 and the notes from 36 on. Each multi-sample and each loop (clip) gets its own track. The sounds are converted if the destination format supports them (Akai MPC 3, Bento, blackbox and Reaper). DAWproject only gets their notes.
* If a multi-sample is set to *Mono*, only one of the notes which start at the same time can be heard: the one which was added last. If they are in different sequences, it is the one of the last sequence. The others are removed and each note is shortened to the start of the next one.
* The notes of all sequences are converted, incl. their layers A to D. If a scene plays several sequences for the same track, they are combined.
* Clips which are started by a scene or by the notes of a sequence are converted to audio clips. If the beat count is set to *Auto*, the number of beats is estimated from the length of the sample and the tempo of the preset.
* Each scene of the song becomes a scene of the Clip Launcher. Additionally, an arrangement is created in which the scenes are played one after the other with a marker for each scene. The length of a scene is the one of its longest sequence or clip multiplied with the play count. Presets which were saved before firmware 3 store the length of a section in bars, which is kept. The blackbox itself shortens some of these sections when it loads such a preset.
* Sequences and loops which are not used in a scene are added as additional scenes.
* The sound of slicer and granular pads, the sends, effects and the swing setting are not converted.

### Blackbox preset as the destination

The created presets require firmware 3.0 or newer.

The preset is written to the sub-folder *Presets* of the selected folder. Select the root of the memory card or copy the created folder into the folder *Presets* of the memory card. Do not rename the folder since the preset contains its name.

The option *Create blackbox Scenes from* selects if the scenes are created from the arrangement or from the scenes of the project.

* The blackbox has no tracks but 16 pads: each multi-sample, each sound of a drum kit and each different loop needs one of them. If there are not enough pads, sounds which are not played or are on muted tracks are dropped first. The others are distributed evenly: each track gets a pad for its most important sound, then for the second one and so on. The log lists all sounds for which no pad is left.
* The arrangement is split into up to 32 scenes at the markers and additionally after 16 bars. Repetitions are recognized and converted to the play count of the scene. If there are not enough pads or scenes, the scenes can be up to 128 bars long since longer loops need less pads. Sequences with more than 16 bars use longer steps.
* The blackbox moves notes to the steps of the sequence if its *Step Mode* is on. Therefore, it is switched off for all sequences which contain notes that do not start and end on a step, e.g. triplets.
* Each track gets its own sequences. If more than 16 of them are necessary, all notes of a scene are combined to one sequence.
* The sounds of a drum kit use the pad which matches their note (36 to 51) if it is free, all others are moved to free pads. Only the sample with the highest velocity is used for a pad.
* Multi-samples and drum kits (from Akai MPC 3, Bento, blackbox and Reaper projects) are written including their samples, which are stored in the folder of the preset. There is only one setting for the level, panorama, tuning, filter and envelope of a multi-sample. The blackbox supports up to 64 samples for each multi-sample and 80 for all of them, the log contains a message if there are more. Tracks without a sound in the source project use an empty pad: load a sample or multi-sample to the pads which are listed in the log.
* The audio of a track is combined into 1 loop (WAV, 24 bit) for each scene. This includes the fades of the clips. The loops have a fixed beat count, which means that they follow the tempo of the blackbox.
* The volume and panorama of the tracks and the volume of the master are applied to the pads. A preset does not store the mute state: the level of muted tracks is set to the minimum. The solo state is not converted.
* Tempo and time signature changes, automation, devices and sends are not converted. The tempo is rounded to full BPM.

## Akai MPC 3 project

Reads and writes the projects (*.xpj) of the MPC 3 standalone devices and the desktop software. The samples are in a folder with the same name which ends with '_\[ProjectData\]'. Always copy both. Projects of the MPC 2 are not supported.

### MPC project as the source

* The tempo, time signatures, metadata and the name, color, volume, panorama, mute and solo state of all tracks are converted. If a track is routed to a submix, the level of the submix is added to the track.
* The arrangement of the sequences is converted to the arrangement. If there are several sequences, they are placed one after the other with a marker for each of them. If the project contains a song, the first one defines the order and repetitions of the sequences. The locators are converted to markers.
* The rows of the clip matrix are converted to scenes of the Clip Launcher.
* Keygroup and drum programs are converted if the destination format supports them (Bento, blackbox, Akai MPC 3 and Reaper), otherwise only their notes. The notes of drum tracks use MIDI channel 10. The transposition of the tracks and sequences and the velocity scale are applied to the notes.
* The events of audio tracks are converted to audio clips.
* The MIDI automation of clips (controllers, pitch bend and channel pressure) is converted. The automation of MPC parameters is not.
* The sound of plug-in tracks, effects, sends, the probability, ratchet and modifiers of notes as well as fades, warp markers and reverse playback of audio events are not converted.

### MPC project as the destination

The created projects require MPC 3.10 or newer.

* The arrangement is written as one sequence with up to 999 bars. The first 6 markers are converted to its locators.
* Each scene is written as a row of the clip matrix. The start and the loop of the clips are kept.
* The clip matrix requires the MPC Pro Pack. If it is not activated (or the MPC was not restarted after the activation), the message 'The project contains an unsupported number of clip rows' is shown and the rows are removed. The arrangement is not affected. Do not save the project in this state, otherwise the clip matrix is lost.
* Multi-samples (from Bento, Bitwig, blackbox, Akai MPC 3 and Reaper projects) are written as keygroup tracks and drum kits as drum tracks including their samples. If a track has no sound, a drum track is created if all of its notes are on MIDI channel 10, otherwise a keygroup track. Load a program for each of them on the MPC.
* The audio of a track is written to WAV files (24 bit), which include the volume and fades of the clips. Repeated parts share one file. If the audio needs to be stretched to the tempo of the project, *Warp* is enabled for it. A track with notes and audio needs 2 tracks.
* The volume and mute state of groups is applied to their tracks. The maximum volume of a track is +6dB.
* Tempo changes, automation, devices and sends are not converted.

## Bitwig Studio project

Reads and writes the projects (*.bwproject) of Bitwig Studio. A project is a folder which contains the project file and its audio files in the sub-folder *samples*. Always copy the complete folder.

### Bitwig project as the source

Tested with projects of Bitwig Studio 1.1 and 3.2 to 6.2.

If all projects of a folder are converted, the backups in the sub-folders *auto-backups* are ignored. To convert a backup, select its project file or the folder *auto-backups*.

* The tempo and time signature including their automation, the markers, the metadata and the name, color, volume, panorama, mute and solo state, output and sends of all tracks, groups and effect tracks are converted.
* The clips of the arranger and the launcher are converted, including loops, fades, warp markers and the expressions of notes and audio events.
* The automation of the mixer, the sends and of MIDI (controllers, pitch bend and channel pressure) is converted. Automation clips are resolved. The ones of the launcher are only converted if there is a clip with notes or audio in the same slot which has the same start and loop. Curves are converted to 10 lines, which is also how Bitwig plays them. The automation of plug-in parameters, of the on/off state of devices and of *EQ+*, *Compressor*, *Gate* and *Peak Limiter* is converted as well, other automation of Bitwig devices is not.
* VST 2, VST 3 and CLAP plug-ins are converted with their state if they are directly on the track, but not if they are inside of another device (e.g. a layer).
* The first Sampler or Drum Machine of a track is converted if the destination format supports multi-samples and drum kits, see [Bitwig Preset](README-FORMATS.md) for what is supported.
* *EQ+*, *Compressor*, *Gate* and *Peak Limiter* are converted to the equalizer, compressor, noise gate and limiter of the DAWproject format, which become ReaEQ, ReaComp, ReaGate and ReaLimit in Reaper. Only settings which are available in the DAWproject format are converted, e.g. not the release bias of the Peak Limiter. The settings of all other Bitwig devices are not converted.
* *HW Instrument* and *HW FX* are converted to ReaInsert in Reaper, *HW Instrument* additionally to External tracks of the Bento. The MIDI channel and gains are converted but not the latency, MIDI clock and MPE settings as well as devices inside of them. The ports cannot be converted since they have other names in each application, the log lists them. HW CV devices are not converted.
* Audio events which are played backwards, muted notes and the chance and repeats of notes are not converted.
* Pre- and post-fader sends are converted. The setting *Auto* is replaced with the one of the effect track.

### Bitwig project as the destination

The created projects require Bitwig Studio 6.1 or newer.

* Option *Convert ReaEQ, ReaComp, ReaGate and ReaLimit to built-in devices*: Replaces these plug-ins with EQ+, Compressor, Gate and Peak Limiter, see the same option of the DAWproject destination. If the option is off, they are written as VST 2 plug-ins with all of their settings.

* Clips inside of clips are resolved, since a clip of Bitwig can only contain notes or parts of audio files.
* A track with notes and audio becomes a hybrid track. If notes and audio are played at the same time, the audio is stored on an additional track with the same name. Clips of a group are stored on an additional track in the group.
* The automation in arranger clips is stored on the track. The one in launcher clips becomes automation clips, except of switches (e.g. mute) and in clips of groups. Bitwig keeps the last value of an automation clip if a scene without automation is started afterwards.
* Multi-samples are written as a Sampler and drum kits as a Drum Machine with one Sampler for each pad, including the choke groups. A kit is written as one Sampler if it contains samples with a large key range. The samples are stored in the folder of the project.
* The maximum volume of a track is +6dB and of a send 0dB. There are only sends to effect tracks.
* VST 2, VST 3 and CLAP plug-ins are written with their state and automation.
* The equalizers, compressors, noise gates and limiters of a DAWproject are written as *EQ+*, *Compressor*, *Gate* and *Peak Limiter* including their automation. The sound is similar but not identical if they come from another DAW. An equalizer with more than 8 bands needs several EQ+. Equalizers without an active band are skipped. Settings which are not available or out of range (e.g. a band-pass filter or the ratio of a gate) are listed in the log. Other devices are not converted.
* The plug-in *ReaInsert* of Reaper and External tracks of the Bento are written as *HW Instrument* or, if ReaInsert has neither a MIDI device nor a channel, as *HW FX*. Select the ports in Bitwig, the log lists the original ones.

## Cockos Reaper

### Source Options

* Do not add audio files to DAWproject file: If enabled, the audio files are not added to a DAWproject file, which contains their original (relative or absolute) file paths instead.

### Destination Options

* Create Reaper Arrangement from: Select *DAWproject Scenes* to create the arrangement from the clips of the Clip Launcher. This puts all clips from the scenes in the arranger. Each scene section has the length of the longest clip in the scene. Additionally, range markers are created for each scene using the name of the scene.

### Multi-samples and drum kits

The sounds of the tracks are converted from and to the plug-in *ReaSamplOmatic5000*, which is part of Reaper.

* Reaper as the destination: A ReaSamplOmatic5000 is added to the track for each sample, since it can only play one. A track with a large multi-sample can therefore contain 100 and more of them. The samples are stored in the folder of the project.
* The key and velocity ranges, level, panorama, tuning, influence of the velocity, envelope and loop of each sample are converted. ReaSamplOmatic5000 has no filter, LFO, pitch envelope, choke groups and reversed playback. The log contains a message if one of these settings is used.
* The maximum level of ReaSamplOmatic5000 is +6dB. If a sound is louder, the volume of the track is increased instead, which has no effect on pre-fader sends.
* Reaper as the source: All active ReaSamplOmatic5000 plug-ins of a track are combined to one multi-sample if the destination format supports it. If each of them plays only one note, which either ignores the note-off or the pitch, they are converted to a drum kit. Plug-ins in FX containers, instances with several samples and the automation of their parameters are not converted.
* In a DAWproject file they are stored as plug-ins like all others. It contains the path of the samples but not the samples.

### Limitations

* There are no clips in clips in Reaper: nested clips in a DAWproject are *flattened*, each visible part of a clip and each pass of a loop is a separate item.
* If a clip with fades contains several clips, its fade-in is only applied to the first and its fade-out only to the last item in Reaper. As a workaround consolidate all clips before the export.
* Only the active take of an item is converted. The effects of an item or take, the take envelopes of MIDI items as well as empty items are not converted.
* The volume and panorama envelopes of tracks which are applied before the effects (Pre-FX) are not converted.
* Markers are converted but regions are not.
* The volume of the master track is limited to 0dB.
* Pre-FX sends are converted to pre-fader sends.
* *ReaInsert* is only converted from and to Bitwig and Bento projects. The ports and the delay are not converted. If Reaper is the destination, the automatic latency adjustment is enabled.
* MIDI data can only be stored in items: If a MIDI envelope on a track of a DAWproject changes where there is no MIDI item, an additional item with the name 'MIDI Envelopes' is created.
* Curved envelopes are converted to several linear segments which follow the curve. Inactive envelopes are not converted, except the tempo envelope.
* Automation items are converted to normal automation points, including all repetitions. Automation items which use the built-in LFO are not converted.
* If the tempo changes between 2 automation points, additional points are created to keep the values between them.
* The slope of stretch markers is not converted, the speed between 2 stretch markers is constant. The stretch markers of items which play their audio file repeatedly are not converted.
* Only the audio of MP4 and QuickTime video files is exported. Video items in other formats or without audio are skipped.

## DAWproject

This open format is supported by several DAWs, e.g. Bitwig Studio, Studio One and Cubase.

### Destination Options

* Replace Arrangement with Clip Launcher clips: Creates the arrangement from the clips of the Clip Launcher, similar to the Reaper destination (see above). This might be helpful for DAWs which support the DAWproject format but do not have a Clip Launcher.
* Convert ReaEQ, ReaComp, ReaGate and ReaLimit to built-in devices: Replaces these plug-ins with the generic equalizer, compressor, noise gate and limiter of the DAWproject format. Enable it if the plug-ins are not available in the destination DAW. The sound is similar but not identical, settings which cannot be converted (e.g. the filters of the detector) are listed in the log. Plug-ins with automated parameters are not replaced. If the option is off, they are exported as VST 2 plug-ins with all of their settings.

### Limitations

* Bitwig ignores the setting that the pitch of an audio clip changes with the play rate.
* Bitwig limits the level of sends to 0dB, louder sends of a Reaper project are reduced. Since its sends have no panorama, the panorama automation of sends is ignored as well.
* Built-in devices are not converted, except the equalizer, compressor, noise gate and limiter: from DAWproject to Reaper they are converted to ReaEQ, ReaComp, ReaGate and ReaLimit without their automation. The sound is similar but not identical. Steep low and high pass filters of Bitwig are converted to several bands. Equalizers without an active band are skipped.
* The settings of external instruments and effects (*HW Instrument* and *HW FX* in Bitwig) are not part of a DAWproject. Only the devices are converted.
* VST 2, VST 3 and CLAP plug-ins are supported but not AU plug-ins.
* Disabled envelopes of plug-ins are not converted. The automation of VST parameters supports normalized real-valued parameters with linear or hold points. Some DAWs may not correctly import the tempo automation. The automation of VST 3 plug-ins relies on Reaper resolving the parameter IDs when the plug-in is available; verify the automation after opening the project, especially if a plug-in or parameter is missing.
* The mute automation of the master track as well as the sends and clips of the master track are not converted.
* VCA channels are converted to normal tracks.
* Timbre and formant expressions of clips and notes as well as gain, panorama and transpose expressions of notes are not converted.
* Complex routings (beyond normal sends and the output of a track) are not converted.
