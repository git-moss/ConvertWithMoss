# Supported Project Formats

The following DAW project formats are supported, all of them can be read and written:

* [1010music bento project](#1010music-bento-project)
* [Akai MPC 3 project](#akai-mpc-3-project)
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
* The multi-samples of multi-sample tracks and the kits of one-shot tracks are converted if the destination format supports them (Akai MPC 3 and Bento). Reaper and DAWproject only get their notes.
* The notes of all sequences are converted. The pads of one-shot tracks use MIDI channel 10 and start with note 36 (C1) at the lower left pad.
* The loops of loop tracks are converted to audio clips, including volume, panorama and pitch. All loops of a loop group are played at the same time, additional tracks are created for them. If the beat count of a loop is set to *Auto* and the project was saved with an old firmware version, the number of beats is estimated from its length and the tempo of the project.
* Each scene becomes a scene of the Clip Launcher. Additionally, an arrangement is created in which the scenes are played one after the other with their play count and a marker for each scene. Sequences and loops which are not used in a scene are added as additional scenes.
* The sound of wavetable, granular and slicer tracks, the sends, effects, the swing setting and reversed loops are not converted. To convert the multi-samples and kits of a project to other sampler formats, press the button *Multi-Samples* and use the format [1010music bento](README-FORMATS.md#1010music-bento).

### Bento project as the destination

The created projects require firmware 1.6 or newer.

The project is written to the sub-folder *Projects* of the selected folder. Select the root of the memory card or copy the created folder into the folder *Projects* of the memory card. Do not rename the folder since the project contains its name.

The option *Create Bento Scenes from* selects if the scenes are created from the arrangement or from the scenes of the project.

* The arrangement is split into up to 16 scenes at the markers and additionally after 16 bars. Repetitions are recognized and converted to the play count of the scene. Since each track can only have 8 sequences or loops, parts which return later use the same ones again. The markers are ignored if this allows to convert more of the arrangement.
* Notes are converted to sequences on multi-sample tracks. If a track only contains notes from 36 to 51 on MIDI channel 10 a one-shot track is created. Tracks which do not have a multi-sample or drum kit in the source project have no sound: load a patch for each of them on the Bento.
* Multi-samples and drum kits (from Akai MPC 3 and Bento projects) are written including their samples, which are stored in the folder of the project. The Bento only has one setting for the level, panorama, tuning, filter and envelope of a multi-sample. If they are different for the samples, the most common level, panorama and tuning and the filter and envelope of the first sample are used.
* Drum kits are written to the 16 pads of a one-shot track. The notes from 36 to 51 use their normal pad. All others are moved to free pads, first the ones which are played. The log lists the moved notes and the ones for which no pad is left. Only the sample with the highest velocity is used for a pad.
* Tracks which only contain a multi-sample or drum kit but no notes are added if less than 8 tracks are used.
* The audio of a track is combined into 1 loop (WAV, 24 bit) for each scene. This includes the volume and fades of the clips. The loops have a fixed beat count, which means that they follow the tempo of the Bento.
* The volume and mute state of groups is applied to their tracks.
* The Bento supports 8 tracks. A track with notes and audio needs 2 of them.
* Tempo and time signature changes, automation, devices and sends are not converted. The tempo is rounded to full BPM.

## Akai MPC 3 project

Reads and writes the projects (*.xpj) of the MPC 3 standalone devices and the desktop software. The samples are in a folder with the same name which ends with '_\[ProjectData\]'. Always copy both. Projects of the MPC 2 are not supported.

### MPC project as the source

* The tempo, time signatures, metadata and the name, color, volume, panorama, mute and solo state of all tracks are converted. If a track is routed to a submix, the level of the submix is added to the track.
* The arrangement of the sequences is converted to the arrangement. If there are several sequences, they are placed one after the other with a marker for each of them. If the project contains a song, the first one defines the order and repetitions of the sequences. The locators are converted to markers.
* The rows of the clip matrix are converted to scenes of the Clip Launcher.
* Keygroup and drum programs are converted if the destination format supports them (Bento and Akai MPC 3), otherwise only their notes. The notes of drum tracks use MIDI channel 10. The transposition of the tracks and sequences and the velocity scale are applied to the notes.
* The events of audio tracks are converted to audio clips.
* The MIDI automation of clips (controllers, pitch bend and channel pressure) is converted. The automation of MPC parameters is not.
* The sound of plug-in tracks, effects, sends, the probability, ratchet and modifiers of notes as well as fades, warp markers and reverse playback of audio events are not converted.

### MPC project as the destination

The created projects require MPC 3.10 or newer.

* The arrangement is written as one sequence with up to 999 bars. The first 6 markers are converted to its locators.
* Each scene is written as a row of the clip matrix. The start and the loop of the clips are kept.
* The clip matrix requires the MPC Pro Pack. If it is not activated (or the MPC was not restarted after the activation), the message 'The project contains an unsupported number of clip rows' is shown and the rows are removed. The arrangement is not affected. Do not save the project in this state, otherwise the clip matrix is lost.
* Multi-samples (from Bento and Akai MPC 3 projects) are written as keygroup tracks and drum kits as drum tracks including their samples. If a track has no sound, a drum track is created if all of its notes are on MIDI channel 10, otherwise a keygroup track. Load a program for each of them on the MPC.
* The audio of a track is written to WAV files (24 bit), which include the volume and fades of the clips. Repeated parts share one file. If the audio needs to be stretched to the tempo of the project, *Warp* is enabled for it. A track with notes and audio needs 2 tracks.
* The volume and mute state of groups is applied to their tracks. The maximum volume of a track is +6dB.
* Tempo changes, automation, devices and sends are not converted.

## Cockos Reaper

### Source Options

* Do not add audio files to DAWproject file: If enabled, the audio files are not added to a DAWproject file, which contains their original (relative or absolute) file paths instead.

### Destination Options

* Create Reaper Arrangement from: Select *DAWproject Scenes* to create the arrangement from the clips of the Clip Launcher. This puts all clips from the scenes in the arranger. Each scene section has the length of the longest clip in the scene. Additionally, range markers are created for each scene using the name of the scene.

### Limitations

* There are no clips in clips in Reaper: nested clips in a DAWproject are *flattened*, each visible part of a clip and each pass of a loop is a separate item.
* If a clip with fades contains several clips, its fade-in is only applied to the first and its fade-out only to the last item in Reaper. As a workaround consolidate all clips before the export.
* Only the active take of an item is converted. The effects of an item or take, the take envelopes of MIDI items as well as empty items are not converted.
* The volume and panorama envelopes of tracks which are applied before the effects (Pre-FX) are not converted.
* Markers are converted but regions are not.
* The volume of the master track is limited to 0dB.
* Pre-FX sends are converted to pre-fader sends.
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
* VST 2, VST 3 and CLAP plug-ins are supported but not AU plug-ins.
* Disabled envelopes of plug-ins are not converted. The automation of VST parameters supports normalized real-valued parameters with linear or hold points. Some DAWs may not correctly import the tempo automation. The automation of VST 3 plug-ins relies on Reaper resolving the parameter IDs when the plug-in is available; verify the automation after opening the project, especially if a plug-in or parameter is missing.
* The mute automation of the master track as well as the sends and clips of the master track are not converted.
* VCA channels are converted to normal tracks.
* Timbre and formant expressions of clips and notes as well as gain, panorama and transpose expressions of notes are not converted.
* Complex routings (beyond normal sends and the output of a track) are not converted.
