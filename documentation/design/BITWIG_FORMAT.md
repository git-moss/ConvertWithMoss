# Bitwig Studio presets (`.bwpreset`) and projects (`.bwproject`)

## Overview

Presets (`.bwpreset`) and projects (`.bwproject`) of Bitwig Studio use the same container. It starts with `BtWg`
and contains a tree of objects and an optional ZIP archive with the samples. A preset contains one device. This
document describes the container, the device *Sampler*, the pads of the *Drum Machine*, the modulator *ADSR* and the
project.

The Sampler got a major update in Bitwig 6.1. Everything here is about 6.1 and newer, which is also the oldest
version which can open written files.

| Class | Role |
| --- | --- |
| `format.bitwig.BitwigFile`, `BitwigObject`, `BitwigTag` | The container, its objects and their IDs |
| `format.bitwig.BitwigParameters` | The parameters of a device by their name |
| `format.bitwig.BitwigSamplerReader`, `BitwigSamplerWriter` | Sampler and Drum Machine from and to groups and zones |
| `format.bitwig.BitwigEnvelope`, `BitwigUnits` | The units and curves of the parameters |
| `format.bitwig.BitwigSampleLoader` | Loads the samples of presets and projects |
| `format.bitwig.BitwigPresetDetector`, `BitwigPresetCreator` | Presets |
| `project.format.bitwig.BitwigProjectSource`, `BitwigProjectDestination` | Projects |
| `project.format.bitwig.BitwigProjectTemplate`, `BitwigClipWriter`, `BitwigInstrumentWriter`, `BitwigPluginWriter` | Parts of the destination |
| `project.format.bitwig.BitwigAutomationClips`, `BitwigCurve` | Convert automation clips and curves to points and lines |
| `project.format.bitwig.BitwigProjectTag` | The IDs of the classes and fields of a project |

Since each class always has the same fields, objects are never created from scratch when writing. The template
`templates/bitwig/Sampler.bwpreset` is a preset with a Sampler, 2 ADSR modulators (pitch and filter cutoff), one group and
one zone, which are copied and filled. Its revision is `c6`.

Marked with (?): not confirmed.

## Container

All numbers are big-endian. IDs are hexadecimal.

| Part | Content |
| --- | --- |
| Header | ASCII characters: `BtWg`, format (12), offset of the body (8, hexadecimal), offset of the ZIP (16, 0 = none), see below |
| Metadata | u32 4, string `meta`, then entries (u32 1, string key, u8 type, value) up to u32 0. Padded with 5000 spaces and a line feed |
| Body | One object |
| ZIP | The samples |

The format has 3 numbers with 4 digits, e.g. `0003 0002 00c6`:

* The first one is the version of the container. Only the header is different:
  * 1: 40 characters, Bitwig 1.0 to 2.5.
  * 2: 60 characters, Bitwig 2.5 and the beta versions of 3.0. There are 20 zeros in front of the offset of the ZIP.
  * 3: 42 characters, since Bitwig 3.0. The offset of the ZIP is followed by `00`.
* The second one is 2 for files which are saved by the user and 4 for the content of Bitwig packages. The latter
  is encrypted and is **not** supported.
* The third one is the revision of the object tree: `c4` and `c6` = 6.1, `c9` = 6.2 Beta. 6.2 opens `c6` files.

### Objects

An object is a u32 class and a list of fields (u32 ID, u8 type, value) up to the ID 0. Where an object is expected
the class 0 is null and the class 1 a reference, which is followed by the u32 number of the object. Objects are
numbered from 1 in the order in which they start. There are no lengths: one unknown type makes the rest unreadable.
The body must end exactly at the offset of the ZIP (or the end of the file), which is used as a check.

| Type | Value | Type | Value |
| --- | --- | --- | --- |
| `01` `02` `03` `04` | Integer with 1, 2, 4 or 8 bytes | `0f` | u32 count, int32 values |
| `05` | Boolean (1 byte) | `12` | Objects up to the class 3 |
| `06` `07` | Float, double | `14` | Map: u8 1, string, object ... u8 0 |
| `08` | String | `15` | UUID (16 bytes) |
| `09` | Object | `16` | Color: 4 floats, RGBA |
| `0a` | Null | `17` `18` | u32 count, floats or doubles |
| `0b` | Reference (u32 number) | `19` | u32 count, strings |
| `0d` | u32 length, bytes | `1a` | Object and string |

* Integers are stored with the smallest type: the type of a field is not fixed.
* String: u32 length and the characters. If the highest bit of the length is set the text is UTF-16, otherwise ASCII.
* Each class has the same fields in the same order in all files of a revision. `c9` adds `463a` to the class `d3`
  and `47eb` to the class `7b1`.

### Metadata

Describes the device for the browser: `type` (`application/bitwig-preset`), `application_version_name`, `creator`,
`comment`, `preset_category`, `tags`, `device_id`, `device_name`, `device_category`, `referenced_device_ids`,
`referenced_modulator_ids`, ...

## Preset

| Field of the root object | Content |
| --- | --- |
| `1421` | The device (class `40`) |
| `1422` | References to all files in the ZIP |
| `1423` | True if the preset contains files |

| Field of a device | Content |
| --- | --- |
| `12de` | Name of the preset |
| `9a`, `99` | Name and UUID of the device |
| `9e`, `9f`, `a1`, `a2` | Creator, description, category, tags |
| `18f5.1a46[]` | Modulators |
| `a4.20c[]` | Parameters: `2b9` is the name. The value is in `136` (double), `12f` (boolean), `273` (enumeration) or `330` (integer) |

| Device | UUID |
| --- | --- |
| Sampler | `468bc14b-b2e7-45a1-9666-e83117fe404e` |
| Drum Machine | `8ea97e45-0255-40fd-bc7e-94419741e9d1` |
| ADSR (modulator) | `fad02a39-b88e-48da-9c54-8413ae396264` |

In Bitwig 1.0 the root object is the device itself.

## Sampler

Presets since Bitwig 2.5 have the same names and units. The differences before 6.1 are: the audio file is stored directly
in the field `748` of the sample, there is no `SAMPLE_PLAYER` and before 3.0 the voices are in `VOICE_LIMIT` (`330`) and
`MONO` (`12f`) instead of `POLY`.

### Parameters

| Name | Value |
| --- | --- |
| `AMP_ATTACK_TIME`, `AMP_HOLD_TIME`, `AMP_DECAY_TIME`, `AMP_RELEASE_TIME` | log10 of the seconds: -3 (1 ms) to 1 (10 s) |
| `AMP_SUSTAIN_LEVEL` | 0..1, see below |
| `AMP_ATTACK_SHAPE`, `AMP_DECAY_SHAPE`, `AMP_RELEASE_SHAPE` | -1..1, 0 = linear |
| `VELOCITY_SENSITIVETY` (spelled like this) | dB, default 30: `gain = -value * (1 - velocity / 127)` dB |
| `FILTER_TYPE` | See below |
| `FILT_FREQ` | MIDI note with decimals: 15.49 (20 Hz) to 142.1 (30 kHz) |
| `FILT_RESO` | -1..1, displayed as 0..100%. How the resonance depends on it is not known (?) |
| `FILTER_KEYTRACK` | Key tracking of the filter |
| `OUTPUT` | Cube root of the linear gain |
| `PAN` | -1..1 |
| `TRANSPOSE` | Semitones, -36..36 |
| `SELECT` | Position for the select ranges of the zones |
| `POLY` | `28ff` number of voices (1..64), `2902` glide time |
| `SAMPLE_PLAYER` | `42e0`: 0 = the envelope follows the note, 1 = one-shot. `4194`: play mode, 0 = Repitch (?) |
| `SAMPLE.74c` | The content: class `210` = one sample, class `219` = multi-sample |

| `FILTER_TYPE` | Filter | `FILTER_TYPE` | Filter |
| --- | --- | --- | --- |
| 0 | Low pass, 2 poles | 8 | Low pass, 4 poles |
| 1 | High pass, 2 poles | 11 | High pass, 4 poles |
| 2 | Band pass, 2 poles | 12 | Band pass, 4 poles |
| 3 | Bell | 13 | Off |
| 4 | Notch | others | Shown as Bypass |

### Amplitude envelope

Attack, hold, decay, sustain and release. All segments have a fixed length, also if the sustain level is not 0.
The level is the **square** of the envelope: a sustain of 50% is -12 dB and a linear attack sounds like `x^2`.

With the position `x` (0..1) in the segment and the shape `s`, the covered part of the segment is:

```
f (x, s)    = x * (1 - s + s * x)
slow (x, s) = f (f (x, s), s)               for s >= 0
slow (x, s) = 1 - slow (1 - x, -s)          for s < 0

attack  = slow (x, -s)
decay   = 1 - (1 - sustain) * slow (x, s)
release = level at note off * (1 - slow (x, s))
```

So the shape 1 is `x^4`. Positive values are a fast start of the attack but a slow start of decay and release.

### Multi-sample (class `219`)

| Field | Content |
| --- | --- |
| `76d[]` | Zones (class `21a`) |
| `fac[]` | Groups (class `346`): `fae` name, `2692` color |
| `fb4`, `fb5`, `fb6`, `fb7` | Category, creator, keywords, description |

| Field of a zone | Content |
| --- | --- |
| `76e` | The sample (class `210`) |
| `2693` | Index of the group, -1 = none |
| `76f`, `770`, `fa6`, `fa7` | Lowest and highest key, lower and upper fade |
| `771`, `772`, `fa8`, `fa9` | Lowest and highest velocity, lower and upper fade |
| `2696`, `2697`, `2698`, `2699` | Lowest and highest select value, lower and upper fade |
| `269a` | 0 = always, 1 = round robin |
| `274b`, `274c`, `274d` | The parameters 1 to 3 of the zone |

| Field of a sample | Content |
| --- | --- |
| `4112.748` | The audio file (class `4a9`) |
| `75c`, `75d`, `75b` | Root key, fine tuning in semitones, key tracking (0..1) |
| `9e6` | Gain in dB |
| `75e`, `75f` | Start and end in **seconds** |
| `763` | Loop: 0 = off, 1 = forwards, 2 = ping-pong |
| `760`, `761`, `762` | Start and end of the loop in seconds, crossfade (0..1) |
| `4358` | Loop at note off: 0 = remain in loop, 1 = exit loop immediately, 2 = continue freely |
| `764` | Reversed |

### Audio file (class `4a9`)

| Field | Content |
| --- | --- |
| `129f` | Name of the WAV file |
| `94`, `95`, `96` | Sample rate, length in seconds, channels |
| `129e` | The file: `512` name, `d3a` path in the ZIP, `d3b.3b` original path, `513.16` MD5 checksum, `17` size in bytes, `129c[]` all audio files which it contains |

* The path in the ZIP is `samples/<name>.wav`. If a `.multisample` was loaded, Bitwig stores this complete file as
  `multi-samples/<name>.multisample` (or `.sf2` for a SoundFont) and `129f` is the name of the WAV file in it. All zones then share one `129e`.
* Written files always contain plain WAV files.

## ADSR modulator

The Sampler has no envelopes for the pitch and the filter. They are added as modulators.

`18c7.20c[]` contains the parameters. `EG.e20[]` are the targets: `e3d` is the path of the parameter
(`CONTENTS/FILT_FREQ`, `CONTENTS/TRANSPOSE`) and `e32` the amount in the unit of the parameter, which is semitones
for both. `1334` describes the range of the parameter.

| Name | Value |
| --- | --- |
| `ATTACK` | `2.72 ms * e^(8 * value)`: 2.7 ms to 8.1 s |
| `DECAY`, `RELEASE` | Time constant of an exponential curve: `2.48 ms * e^(8 * value)`: 2.5 ms to 7.4 s |
| `SUSTAIN` | The level is the square of the value |
| `DEPTH` | Multiplied with the amount |

* The attack is `(1 - e^(-1.1 * x)) / (1 - e^-1.1)`, which is a slope of -0.11.
* Decay and release never end exactly. 5 time constants with a slope of -0.5 are the same curve.

## Drum Machine

The parameter `DRUM_PADS` has the pads in `8e0[]` (class `252`): `2b9` is `PAD<note>`, `8e5` the MIDI note,
`349.87[]` the devices of the pad and `825` its mixer (`821` volume as the cube root of the gain, `822` panorama).

`8ee` is the note of the pad at the bottom left. `1812[]` (class `688`) are the chokes: playing the pad with the note `1814` stops
the one with the note `1815`. They are written in both directions for each choke group, the direction of a single one is assumed (?).

The device on a pad receives the note of the pad: with key tracking the same Sampler sounds different on each pad.

## Project

Based on a project with a different value for each attribute, which Bitwig 6.1.10 imported from a DAWproject, and on
projects of Bitwig 5.0, 5.1 and 5.2.5, which were compared with the DAWproject files which Bitwig exported from them.
Checked with 43 projects of Bitwig 1.1.7 and 3.2 to 6.2 Beta 3. The structure only changed with Bitwig 6.0 (revision `be`).
All positions and lengths are in beats. `x[]` is a list.

### Root object (class `2e`)

| Field | Content |
| --- | --- |
| `44` | Name of the project |
| `11b3`, `11bb`, `11b4`, `11b8`, `11b9`, `46` | Title, artist, original artist, year, genre, comment |
| `11b5`, `11b6`, `11b7`, `11ba` | Album, songwriter, producer, copyright (?) |
| `190` | Transport, `bd9` before Bitwig 6 |
| `4dd` | The group (class `1dd`) which contains all tracks |
| `4d` | The state of the user interface for each user |

The texts are also stored with readable names in the metadata of the file, which also has the list of all tracks
(`structure`, a file inside of the file with a header of 43 bytes) and the used files (`used_files`).

### Transport (class `d7`)

* `211.2c8` tempo, `212.1cbe` time signature: bits 26 and up = numerator, bits 4 to 7 = logarithm of the denominator,
  the lowest bits are always 4. 4/4 = `10000024`, 7/8 = `1c000034`.
* `2adc.21f[]` markers (class `266`): `2af` position, `98b` name, `e52` color. Before Bitwig 6: `4dd.58.98f.21f[]`.
* `3f73`, `3f74`: the displayed range of the tempo automation.
* `2dc9.4ba[]`: the automation of the tempo and time signature. Before Bitwig 6 it was on the master track (?).

### Groups and tracks

| Field | Content |
| --- | --- |
| `f`, `a51` | IDs, have to be unique |
| `15b`, `54c` | Name, color (alpha 0 = none) |
| `1380` | False if the track is deactivated |
| `4de[]`, `4df[]`, `4e0` | Group (class `1dd`): tracks and groups, effect tracks, master track |
| `2bfb.2ddb.293[]` | Group: the scenes (class `6d`), `109` name, `25ec` color. Before Bitwig 6: `4dd.4e2.293[]` |
| `927` | Track (class `90`): 0 = instrument, 1 = audio or effect, 2 = hybrid (notes and audio) or master |
| `165` | Track: the mixer |
| `897.89b` | Track: the output, an object with a path. Path `361` = a track, `4489/4488` = the root object (master) |
| `896.89a` | Track: the input, the root object and the path `82` |
| `164.144[]` | Track: the devices, `197` is the device of an entry |

* Mixer: `1a4.2c8` volume (cube root), `1a5.2c8` panorama (-1 to 1), `1a6.d2` mute, `1a8` solo, `a5[]` sends.
* Send (class `27c`): `bd0` effect track, `ab3.2c8` level (cube root, maximum 0 dB), `3558` enabled, `ab3.335` name of the
  effect track, `acd` 0 = auto (the setting of the effect track), 1 = pre-fader, 2 = post-fader. The setting is `acc` of the
  effect track (true = *Pre-fader (Cue)*). Each track has a send to each effect track, unused ones are disabled.
* The name, color and children are on the group, its mixer and output are the ones of its master track.
* Each track, group and automation lane has an entry for each scene.

### Clips

* Arranger: `2bf8.2d8e.21f[]`, launcher: `2bf8.2d8f.231[]` with the clip in `240`. Before Bitwig 6: `15d.238.21f[]` and
  `15e.231[]`.
* Clip: class `47` = notes, `ee` = audio (in the launcher of 6.0 Beta `1569` and `156c`). `2af` position, `26` length, `10f8` muted, `1947` and `1948` fades.
* Play range in `2adb`, before Bitwig 6 in the content (`98f`): `991` loop on, `992` loop (`2af`, `26`), `98c.2af` start,
  `98d.2af` end (start + length of the clip, also if it is looped).
* Content in `2ae9.10e9`, before Bitwig 6 `288`: `2d24` name, `2d27` color (before: `286` and `280` of the clip),
  `49c.18cb[]` lanes. `2aed.10e6[]` of the track refers to the contents of all of its clips.
* Note lane (class `42`): `ee` key, `2681` MIDI channel, `21f[]` notes (class `66`): `2af`, `26`, `ef` velocity,
  `f0` release velocity, `2dfc` chance, `10f8` muted, `288` expressions.
* Expressions: `c32` timbre (-1 to 1), `c33` transposition (semitones), `c34` gain (cube root), `c35` panorama (-1 to 1),
  `16aa` pressure (0 to 1). The points are relative to the start of the note or of the audio file.
* Audio event (class `d4`): `2af`, `26`, `c05` length of the file in seconds, `1259` and `125a` fades (a negative fade in is a
  crossfade), `288` with the expressions, `20d.4b4` audio file, `4b0` stretch mode, `10ad` reversed, `192.21f[]` warp markers
  (`2af` beats, `a6` seconds).
* `c04` is the start in the audio: in beats (position in the warp markers) if it is stretched, in seconds in raw mode.
* Stretch modes: 0 raw, 1 stretch, 2 repitch, 3 stretch HD, 10 elastique pro.

### Automation

* Since Bitwig 6: `2dc9.4ba[]` of a track (class `23d`): `2a3` target, `2d8c.35ac` points.
  Before: `15d.239[]` (class `122`): `4cc` target, `48e` points.
* Target: `41` the parameter object, `133b` name of the device (`Mixer`, `MIDI`), `133a` name of the parameter.
* MIDI target (class `2a4`): `bf8` 0 = pitch bend (-1 to 1), 1 = pressure, 2 = CC, `2705` channel, `bf9` controller. These
  objects are also listed in `bfd.bfc[]` of the track.
* Points: `2af` position, `28f` value in the unit of the parameter, `12e` for mute, `e3` for time signatures. A jump are 2 points
  at the same position. `359e` is about the part up to the next point: 1 = line, 0 = the value is held. `ba6` is the curvature
  (-1 to 1): negative values start slowly, positive ones fast, independent of the direction of the line. Bitwig plays a curve as
  10 lines of the same length, the values are in `BitwigCurve`. They were measured with an exported recording, a formula which
  matches all of them was not found. After half of the length about `0.5 * (1 - |ba6|)` of the way are done, but at least 0.01.
* Automation clips since Bitwig 6: class `d90` in `2d8c.21f[]` of the lane or in `2d8d.231[]` (`240`) for the launcher. Position and
  play range are the same as of other clips, the points are in `2ae9.10e9` (class `3c`) `.48e`. The points of the lane itself are
  only in front of, between and after the clips.
  `2aec.10e6[]` of the lane contains the contents (class `3c`) of all its clips. Each lane has at least 1 point in the arranger,
  also if it is only used by launcher clips. All known automation clips contain values, there are none for switches.
* Before Bitwig 6 the clips contain their automation: `49d[]` (class `3c`) of the content, `4cc` target, `48e` points.

### Files

* The folder of a project contains the empty file `.bitwig-project`. Without it, Bitwig Studio does not recognize it as a project folder.
* Audio files and samples: `samples/<name>` in the folder of the project, see the audio file of the Sampler.
* The entry of a plug-in in the list of the devices has its own class: `1a6` = VST 2, `729` = VST 3, `1014` = CLAP, `a3` = Bitwig device.
* Target of a device: class `65`, `ec` the entry of the device, `ed` the path of the parameter: `On` for the on/off state,
  `CONTENTS/PARAM` and the decimal index (VST 2), `CONTENTS/ROOT_GENERIC_MODULE/PID` and the hexadecimal ID (VST 3, CLAP), before
  Bitwig 4.3 without `ROOT_GENERIC_MODULE/`. `e92` is the range. The values of all plug-in parameters are 0 to 1.
* Plug-ins: class `1a5` = VST 2 (`ce4` ID as a number), `728` = VST 3 (`ce4` ID as a text), `1012` = CLAP (`2ec9` ID). `be5` is the name of the state file, which is
  stored as `plugin-states/<name>` in the ZIP archive at the end of the project file. The formats are the same as in a
  DAWproject (`.fxb`, `.vstpreset`, `.clap-preset`).

### EQ+, Compressor, Gate and Peak Limiter

The parameters are read from `a4.20c[]` by their name (`2b9`), same as the ones of the Sampler. The path of an automation is
`CONTENTS/<name>`, its values have the unit of the parameter. Confirmed with a DAWproject export of Bitwig Studio.

| Device | UUID | DAWproject |
|---|---|---|
| EQ+ | `e4815188-ba6f-4d14-bcfc-2dcb8f778ccb` | `Equalizer` |
| Compressor | `2b1b4787-8d74-4138-877b-9197209eef0f` | `Compressor` |
| Gate | `556300ac-3a6e-4423-966a-5d5dde459a1b` | `NoiseGate` |
| Peak Limiter | `8da7251e-2578-4bcc-b3c4-8f4ec2e115d0` | `Limiter` |

| Device | Parameter | Value |
|---|---|---|
| EQ+ | `TYPE1` to `TYPE8` | Type of the band (`273`), see below |
| | `FREQ1` to `FREQ8` | MIDI note, 15.487 (20Hz) to 135.076 (20kHz) |
| | `GAIN1` to `GAIN8`, `OUTPUT_GAIN` | dB |
| | `Q1` to `Q8` | log10 of Q, -1.6021 to 1.6021 |
| | `ENABLE1` to `ENABLE8` | On/off |
| | `GLOBAL_SHIFT` | Assumed to move the frequency of all bands in semitones, was always 0 |
| | `ADAPTIVE_Q` | On/off |
| Compressor | `THRESHOLD`, `INPUT`, `OUTPUT` | dB |
| | `RATIO` | 0 = 1:1, 0.5 = 2:1, 1 = infinite |
| | `ATTACK`, `RELEASE` | log10 of the seconds, -3.69 to -1.15 and -1.41 to 0.15 |
| | `MAKEUP_GAIN` | On/off |
| Gate | `THRESHOLD_LEVEL` | Cube root of the gain, dB = 60 * log10 (value) |
| | `DEPTH` | Attenuation in dB, 0 to 120 |
| | `ATTACK`, `RELEASE` | log10 of the seconds, -4 to -1 and -3 to 0 |
| Peak Limiter | `GAIN`, `CEILING` | dB |
| | `RELEASE` | log10 of the seconds, -2 to 1 |
| | `RELEASE_BIAS` | Not part of a DAWproject |

Types of a band, the number is the order of the filter: 0 low-pass 2, 1 high-pass 2, 2, 3, 7 and 12 bell, 4 notch, 5 low shelf,
6 high shelf, 8 low-pass 4, 9 low-pass 1, 10 high-pass 1, 11 high-pass 4, 13 off, 14 low-pass 6, 15 low-pass 8, 16 high-pass 6,
17 high-pass 8.

### HW Instrument and HW FX

| Device | UUID |
|---|---|
| HW Instrument | `6a27aef7-bba5-4b0d-af98-7c192f84fbc2` |
| HW FX | `29b93a99-eb3a-4b19-8c12-8b4391f5a1ea` |

| Parameter | Value |
|---|---|
| `IN_ROUTING` | Object `10ff` (class `42a`, null if no input is selected) with a list `1190` of class `45b`: `1d18` name of the port, `11a2` name of the audio interface |
| `OUT_ROUTING` | Object `10fe`. HW Instrument: class `449` with a list `11a8` of class `461`, `11a7` is the name of the MIDI port. HW FX: class `427` with a list `118d` of class `45b`, see above |
| `MIDI_CHANNEL` | `273`, 0 to 15 (HW Instrument) |
| `GAIN` | Level of the input in dB (HW Instrument) |
| `OUT_GAIN`, `IN_GAIN` | Send and return level in dB (HW FX, assumed from the names) |
| `MIX` | 0 to 1 (HW FX) |
| `LATENCY` | `14d2`, integer, the unit is unknown |
| `NOTE_FX`, `FX` | Slots with a device chain: `8e1.349.87[]` (HW Instrument) |

The lists contain one entry for each computer or audio interface with which the project was used.

## Limitations

* There is one amplitude envelope, filter and modulation for all zones. If they are different in the source, the
  most common ones are used and this is logged.
* The Sampler has no release samples, no filter types with 1 or 3 poles and no velocity curve.
* The bell filter, other devices, effects (except the ones described below) and modulators are ignored when reading and logged.
