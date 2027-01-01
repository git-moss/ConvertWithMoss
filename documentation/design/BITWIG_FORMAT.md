# Bitwig Studio presets (`.bwpreset`): container, Sampler and Drum Machine

## Overview

Presets (`.bwpreset`) and projects (`.bwproject`) of Bitwig Studio use the same container. It starts with `BtWg`
and contains a tree of objects and an optional ZIP archive with the samples. A preset contains one device. This
document describes the container, the device *Sampler*, the pads of the *Drum Machine* and the modulator *ADSR*.

The Sampler got a major update in Bitwig 6.1. Everything here is about 6.1 and newer, which is also the oldest
version which can open written files.

| Class | Role |
| --- | --- |
| `format.bitwig.BitwigFile`, `BitwigObject`, `BitwigTag` | The container, its objects and their IDs |
| `format.bitwig.BitwigParameters` | The parameters of a device by their name |
| `format.bitwig.BitwigSamplerReader`, `BitwigSamplerWriter` | Sampler and Drum Machine from and to groups and zones |
| `format.bitwig.BitwigEnvelope`, `BitwigUnits` | The units and curves of the parameters |
| `format.bitwig.BitwigPresetDetector`, `BitwigPresetCreator` | Presets |

Since each class always has the same fields, objects are never created from scratch when writing. The template
`templates/bitwig/Sampler.bwpreset` is a preset with a Sampler, 2 ADSR modulators (pitch and filter cutoff), one group and
one zone, which are copied and filled. Its revision is `c6`.

**Basis of this document**

* Presets saved by Bitwig 6.1.10 and 6.2 Beta 3 from a multi-sample with a different value for each attribute.
* Presets written from this description, which were opened in Bitwig.
* A recording of 18 sampler settings for the times, curves and levels. The formulas differ from it by less than
  0.2% for the envelope of the Sampler and by less than 3% at single points for the ADSR modulator.

Marked with (?): not confirmed.

## Container

All numbers are big-endian. IDs are hexadecimal.

| Part | Content |
| --- | --- |
| Header | 42 ASCII characters: `BtWg`, format (12), offset of the body (8, hexadecimal), offset of the ZIP (16, 0 = none), `00` |
| Metadata | u32 4, string `meta`, then entries (u32 1, string key, u8 type, value) up to u32 0. Padded with 5000 spaces and a line feed |
| Body | One object |
| ZIP | The samples |

The format has 3 numbers with 4 digits, e.g. `0003 0002 00c6`:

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

## Sampler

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
  `multi-samples/<name>.multisample` and `129f` is the name of the WAV file in it. All zones then share one `129e`.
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

The device on a pad receives the note of the pad: with key tracking the same Sampler sounds different on each pad.

## Limitations

* There is one amplitude envelope, filter and modulation for all zones. If they are different in the source, the
  most common ones are used and this is logged.
* The Sampler has no release samples, no filter types with 1 or 3 poles and no velocity curve.
* The bell filter, other devices, effects and modulators are ignored when reading and logged.
