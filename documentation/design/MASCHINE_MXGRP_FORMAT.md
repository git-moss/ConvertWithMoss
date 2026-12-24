# Native Instruments Maschine 2+ group (`.mxgrp`) format — reverse-engineered

## What a group is

A group is the drum kit of Maschine: 16 pads, each of them holds one *sound*. A sound is a chain of
devices of which the first one creates the audio, e.g. the Sampler, a drum synth or a plugin. A
`.mxsnd` file contains exactly one such sound, a `.mxgrp` file contains 16 of them plus the group
itself (its effects, patterns, ...). The samples are not part of the file, they are referenced by
path.

**ConvertWithMoss mapping.** One group file = one multi-sample source (read only). Each pad with a
Sampler becomes one group which is mapped to one key: the first pad to MIDI note 36, the last one to
51. The notes are a choice of the converter, they are not stored in the file.

**Basis of this document.** 66 kits with Samplers, 2 kits which only contain drum synths and 15
effect groups, saved with Maschine 2.5.1, 2.8.1, 2.13.0 and 2.15.2. The meaning of the values was derived
from comparing the files, it was not verified in Maschine. Groups of Maschine 3 were not available.

## Container

The file uses the same container as `.mxsnd` and Kontakt 5+ (`hsin`). The relevant chunks are:

* *Authoring Application* (101): must be Maschine.
* *Soundinfo Item* (108): name, author, vendor, description, tags and attributes of the group.
* *Preset Chunk Item* (109): the data of the group, see below.

## Preset data

The preset data is a binary Boost serialization archive (`serialization::archive`). It starts with
its size (4 bytes, little-endian), followed by the version and the serialized objects. Each object
starts with its index (1 byte length + value, little-endian, continuously increasing), which is used
to split the archive into *rows*. All offsets in this document are numbers of rows.

| First version number | Seen with Maschine |
| --- | --- |
| `0x0A` | 2.0.0 (only `.mxsnd` available) |
| `0x0E` | 2.5.1 |
| `0x11` | 2.8.1, 2.13.0 |
| `0x12` | 2.15.2 |

Integers are stored as 1 byte length + value (length 0 = value 0), floats as 4 bytes little-endian.
The index can also appear by chance in the data of a row. This matters if it appears in front of the
real one: the path of a library sample is stored as `01 02 01`, its length and the text. If row
12289 (`0x3001`) is expected next and the path has a length of 48 (`0x30`), then `02 01 30` looks
like the index of that row (found in the *Frontline Kit* of the Young Phantom library). Therefore, an
index is ignored if it is followed by a text of exactly that length.

A row with a parameter starts with `00` and repeats its value. A row with a text consists of `00`,
the length (as an integer) and the text in UTF-8.

### Class IDs

This is the main difference to a file with only one sound: Boost writes the name of a class only for
its first instance. All further instances reference the class by its ID. Therefore,
`NI::MASCHINE::DATA::Sampler` is found only once in a group, no matter how many Samplers there are:

    first Sampler:    00 01 01 01 01 00 00 00 00 01 01 01 27 01 1B "NI::MASCHINE::DATA::Sampler" ...
    further Samplers: 00 01 01 01 01 00 00 00 01 27

The class ID (`27` in the example) depends on the version of the format and on the devices which are
stored in front of it. It must be read from the first instance. The first instance of a class may also have
additional bytes and rows, which causes the differences described below.

## Pads

The 16 sounds are stored one after the other in the order of the group. The settings of a pad are
located in front of its name, the devices behind it.

### Settings

The distance D between the settings and the name is 51 rows for version `0x0E` and 575 rows for
the versions `0x11` and `0x12`. ConvertWithMoss does not rely on the version but searches for the distance at which
valid settings are found for all pads.

| Row (relative to *name - D*) | Content |
| --- | --- |
| -38 | Volume, float in the range of [0..1], 0.75 = 0dB (assumed to use the scale of the zone gain) |
| -34 | Panning, float in the range of [-1..1] |
| 0 | ID of the sound in the range of [0..15], mostly but not always identical to the pad index |
| 8 | Base key, the note which is played by the pad, 60 by default |
| 13 | Choke group, 0 = off |

All of these rows are located 4 rows earlier for the first pad.

The volume and panning are easily assigned to the wrong pad since they directly follow the data of
the previous one. They belong to the following pad: the first pad has got such a block in front of
it and there is none behind the last pad.

### Name and devices

| Row (relative to *name*) | Content |
| --- | --- |
| 0 | Name of the pad |
| 22 | First device, the row is empty or different if there is none |
| 23 | Sampler: number of zones |
| 24 | Sampler: first zone |

The number of zones is the first integer of the row. Only for the first Sampler in the file it is
preceded by zeros: 6 of them or 4 if an earlier pad contains another instrument, e.g. a drum synth.

## Sampler

The zones and the parameters of the Sampler are identical to `.mxsnd`. A zone has 80 rows:

| Row | Content |
| --- | --- |
| 0 | Path of the sample |
| 4 / 7 | Start / end of the sample |
| 11 / 14 | Start / end of the loop |
| 18 / 22 | Loop on/off / cross-fade |
| 34 | Root key |
| 38 / 41 | Lowest / highest key |
| 45 / 48 | Lowest / highest velocity |
| 52 / 56 / 60 | Gain / panning / tuning |

The row with the path starts with `00 00` for the first zone of the first Sampler only. It is
followed by an integer which is larger than 0 for library samples (1 more byte follows) and the path.
Library paths are relative to the root folder of the library, e.g.
`Samples/Drums/Kick/Kick 909 1.wav`, the kits are located in `Groups/Kits`.

The zones can be followed by references to other audio files, each with 32 rows (the 2nd one contains
the path). Their number is stored in the row which is located 4 rows after the last zone. It is the
6th integer after the leading `00` (the 10th one for the first Sampler in the file). They are not
converted.

The global parameters of the Sampler (envelopes, filter, LFO, ...) start 4 rows after the last zone
plus the rows of the references,
see `MaschinePresetAccessor.readGlobalParameters`.

### Which zones does a pad play?

The zones of most pads cover the full key range (0-127), often split by velocity. But a pad can also
contain an instrument which is spread across the keyboard. A pad always plays its base key, so only
the zones whose key range contains the base key are sounding. The base key of all pads with a Sampler
of the examined kits hits at least one zone.

The pitch follows from the distance of the base key to the root key. If a pad is mapped to the key K,
the root key needs to be set to *K + root key - base key*.

## Not converted / unknown

* Drum synths, plugins (`PluginHost`), the Bass Synth and audio loops (`AudioModule`).
* The effects of the pads and all settings of the group, incl. its volume.
* Patterns (`NoteEvent`), scenes and modulation (`FloatModulationEvent`).
* The structure of groups with a version older than `0x0D`.
