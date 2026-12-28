# Akai MPC 3 project format (`.xpj`)

## Overview

A project of the MPC 3 (standalone devices and desktop software) is one file `<name>.xpj` and a folder
`<name>_[ProjectData]` with all samples as WAV files. This document describes the parts which the project
conversion of ConvertWithMoss reads and writes. The programs (key-groups, layers, envelopes, filters) are
the same as in track and program files.

| Class | Role |
| --- | --- |
| `format.akai.mpc.MPC3FileReader` | Reads the JSON files and creates multi-samples from programs. Used for multi-samples and projects |
| `format.akai.mpc.MPC3ProjectFile`, `MPC3TrackFile` | Create the JSON document from templates |
| `project.format.mpc.MPCProjectSource` | Project to DAWproject model |
| `project.format.mpc.MPCProjectDestination`, `BarMap` | DAWproject model to project |

**Basis of this document**

* `TstProject.xpj` (3.7, all track types but no events) and 7 projects of an MPC Live III (3.9 and 3.10) with
  notes, automation, locators and clips, which are the test files of [mpc-bridge](https://github.com/brcina/mpc-bridge).
* The official [MPC SDK](https://github.com/inmusic-software/mpc-sdk) (`features/formats`).
* [MPC-project-file-definitions](https://github.com/kurtjcu/MPC-project-file-definitions) for the audio events.

Marked with (?): not confirmed with a real file or on a device.

## File

A GZIP stream with 5 header lines and a JSON document with one member `data`:

```
ACVS
3.10.1.12
SerialisableProjectData
json
Linux
{ "data": { ... } }
```

* The stream needs to be flushed after the header and at the end, otherwise MPC 3.11 fails to open some files.
* Floating point values need a decimal point (`1.0`).
* Each object has its own `version`. Older versions can be mixed with newer ones, missing members get a default value.
* Maps are arrays of `{"key": ..., "value": ...}`, arrays with a fixed size are objects with `value0`, `value1`, ...

## Project

| Member | Content |
| --- | --- |
| `masterTempo`, `masterTempoEnabled` | Only used if enabled, otherwise each sequence has its own tempo |
| `mixer.volume` | Volume of the master |
| `info` | Title, artist, ... |
| `samples` | All samples: `name`, `path` (file name), `metadata` |
| `tracks` | The tracks followed by 8 submixes, 4 returns and 16 outputs |
| `sequences` | Map from the index to the sequence |
| `songs` | 32 songs. `items` contains objects with `item.sequenceIndex` and `item.repeats` (the dots are part of the names) (?) |
| `sharedClipMatrixData` | The rows of the clip matrix, shared by all sequences |
| `rowLaunchSnapshotAssignments.controlGroupData` | One entry for each row plus one for the arrangement |
| `clipPlayerData.trackClipTransportMap` | What each track plays: 0 = arrangement, 1... = row |

## Tracks

* The type is `program.type`: 0 drum, 1 key-group, 3 plug-in, 4 MIDI, 5 CV, 6 audio, 7 return, 8 submix, 9 output.
* Clips refer to a track by its name, therefore it needs to be unique.
* The mixer is `program.mixable` (`volume`, `pan`, `mute`, `solo`), not the members of the track.
  Volume in dB = 40 * log10 (volume) + 6, the maximum is +6dB. Panorama 0..1.
* `program.mixable.audioRoute.destination` 1 is a submix (`audioRouteSubIndex`), 2 an output.
* `transposition` and `velocityScale` are applied to the notes. Drum tracks are not transposed.
* If `lengthFollowsSequenceLength` is off, the track is repeated after `length` pulses (?).
* Drum programs always have 128 pads (`drum.instruments`), `padNoteMap.noteForPad` contains the note of each pad.
  The factory kits use other notes than 36, 37, ...
* `synthSection.velocitySensitivity` (0..1) of an instrument is the influence of the velocity on the level. Key-group
  programs use the one in `keygroup.synthSection` for all key-groups if `keygroup.legacyMode` is off.

## Sequences and clips

All positions are in pulses, 960 for a quarter note.

| Member of a sequence | Content |
| --- | --- |
| `bpm`, `tempoEnable` | Tempo |
| `lengthBars`, `lengthPulses`, `loop...` | Length and loop |
| `timeSignatureTrack.timeSignatures` | `beatsPerBar`, `beatLength` (pulses, 960 = 1/4, 480 = 1/8), `barStart` |
| `transposition` | Also applied to the clips of the clip matrix, not to drums |
| `trackClipMaps[0]` | The arrangement: one clip for each track (incl. the buses) by the name of the track |
| `locators` | 6 positions (`bar`, `beat`, `pulse`, starting with 0) and names. Unused ones have the bar -1, up to version 3.7 all are 0 |

A clip has `startPulses`, `endPulses`, `loopStartPulses`, `loopEndPulses`, `loop` and `eventList.events`.
Version 3 additionally contains `timeSignatureList`.

* In the arrangement it plays from the start to the end, the loop is a copy of the one of the sequence.
* In the clip matrix it plays from the start to the end of the loop, which is then repeated. Without a loop from
  the start to the end.
* The MPC keeps events outside of this range, e.g. after a clip was shortened. They are not played.

## Events

All events have `time` (relative to the clip), `type` and `muted`.

| Type | Object | Content |
| --- | --- | --- |
| 1 | `automation` | Automation of the track: `parameter` 0-127 MIDI controller, 128 pitch bend, 129 channel pressure, 130 program change, 131 polyphonic aftertouch, others are parameters of the MPC. `value` 0..1 |
| 2 | `automation` | Automation of a pad |
| 3 | `note` | `note`, `velocity` (0..1, 0 is not played), `length`, `probability`, `ratchet`, 16 modifiers |
| 4 | `audio` | `sample`, `sliceStart` / `sliceEnd` (frames), `length` (pulses), `tempo`, `warpEnable`, `volume`, ... |

Audio events:

* `tempo` is the one of the audio. It is stretched to the tempo of the sequence if `warpEnable` is set (confirmed).
* `volume` is 0.5011872 in all known events. This is 0dB (confirmed), since 1 is +6dB in the mixer.
* The units of `fadeIn` and `fadeOut` and the format of `warpMarkers` are not known.
