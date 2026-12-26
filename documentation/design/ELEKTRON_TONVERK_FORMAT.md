# Elektron Tonverk file formats (`.elmulti`, `.eldrum`, `.tvpst`)

## Overview

The Tonverk stores its sounds in three kinds of text files. All of them are a small sub-set of
[TOML](https://toml.io); the samples are not part of the files, they are referenced by name or path.

| File | Content | Samples referenced by |
| --- | --- | --- |
| `.elmulti` | The mapping of a multi-sample: key-zones, velocity layers, sample slots, loops. No sound parameters. | File name, relative to the folder of the file |
| `.eldrum` | The same structure for a drum kit. | File name, relative to the folder of the file |
| `.tvpst` | A preset, i.e. a full sound: category, tags, all parameters of the track (generator machine, effects, LFOs, arpeggiator, modulation) and, for the Multi and Drum machines, the mapping embedded as a nested table. | Absolute path on the SD card |

**Basis of this document.** It describes what the ConvertWithMoss code in
`format/elektron` reads and writes, plus the two presets which are used as templates
(`templates/tonverk/multi-template.tvpst` and `drum-template.tvpst`). It is not a complete
description of the device: parameters which the code does not interpret are listed by name only, and
the generator machines other than One-Shot, Multi, Drum and Grainer are not covered. The value laws
in [Value laws](#value-laws) are approximations, see there for how they were obtained.

| Class | Role |
| --- | --- |
| `TonverkMultiFile` | Parser, writer and data model (`TonverkKeyZone`, `TonverkVelocityLayer`, `TonverkSampleSlot`) of `.elmulti` / `.eldrum` |
| `TonverkMultiDetector`, `TonverkMultiCreator` | Mapping file ⇄ model; the loop and sample rules of the device |
| `TonverkPresetFile` | Parser and writer of `.tvpst` |
| `TonverkPresetDetector`, `TonverkPresetCreator` | Preset ⇄ model |
| `TonverkValues` | Normalized value ⇄ seconds, Hertz, semitones |
| `TonverkTags` | The categories and tags of the device |

## Syntax

* One `key = value` pair per line. Empty lines and lines which start with `#` are ignored.
* Texts are written in single quotes: `name = 'Grand Piano'`. A single-quoted text cannot contain a
  single quote (the Tonverk rejects it), such a text is written in double quotes with contained
  double quotes escaped as `\"`. The reader accepts both kinds of quotes.
* Numbers in the mapping are bare: integers (`pitch = 60`) and floats (`key-center = 60.0`).
  Floats with an integral value are written with one decimal place, all others with up to 8
  significant digits (`0.49411765`).
* Booleans are bare: `keep-looping-on-release = true`.
* Arrays are either inline (`tags = []`) or one item per line with a trailing comma, closed by a
  `]` on its own line.
* Tables are `[name]`, arrays of tables `[[name]]`. A new `[[...]]` header starts a new element;
  the nesting follows from the dotted name.

## Mapping structure

The mapping is identical in all three files. Only the names of the table headers differ: in a
mapping file they are `[[key-zones]]`, `[[key-zones.velocity-layers]]` and
`[[key-zones.velocity-layers.sample-slots]]`, in a preset they are prefixed with the path of the
mapping slot (see [Mapping slot](#mapping-slot)).

```
key-zone            one root note
  └─ velocity-layer   one velocity threshold
       └─ sample-slot   one sample; several slots = round-robin
```

### Key-zone

| Key | Type | Meaning |
| --- | --- | --- |
| `pitch` | integer 0-127 | The MIDI note of the zone. |
| `key-center` | float | The note at which the sample plays at its original pitch. The sample is transposed by `pitch - key-center` semitones, which is the tuning of the zone. Usually equal to `pitch`. |

There are no key ranges. The Tonverk plays the zone whose `pitch` is closest to the played note.
The reader therefore derives the ranges from the sorted pitches: a zone ends at
`pitch + (nextPitch - pitch) / 2` (integer division) and the next one starts one key above; the first
zone starts at 0, the last one ends at 127.

Since the tuning belongs to the key-zone, all samples of a zone share it. The writer sets
`key-center = pitch - tuning` if all samples of the zone have the same tuning and `key-center = pitch`
otherwise.

### Velocity layer

| Key | Type | Meaning |
| --- | --- | --- |
| `velocity` | float 0-1 | The velocity threshold of the layer (MIDI velocity / 127). The layer plays from this velocity up to the threshold of the next layer. |
| `strategy` | text | How several sample slots of the layer are selected. Only `'Forward'` is known. |

The reader converts the thresholds to ranges: the lowest layer of a zone starts at velocity 0, each
layer ends one below the threshold of the next one, the last one ends at 127.

**A velocity of exactly `0.0` makes the Tonverk reject the whole file** (the samples of a
mapping file are then imported as loose samples). The factory files use `0.49411765` for a single
layer, the writer does the same for every layer whose lower velocity is 0.

Velocity layers exist only per key-zone, they cannot be configured independently of the key-zones.

### Sample slot

| Key | Type | Meaning |
| --- | --- | --- |
| `sample` | text | The sample file. Mapping file: a file name in the folder of the file. Preset: an absolute device path, see [Sample paths](#sample-paths). |
| `trim-start`, `trim-end` | integer, frames | The part of the file which belongs to this slot. Only for multi-samples which are stored in one single audio file; with one file per sample the Tonverk rejects the mapping. Read, never written - the samples are cut instead. |
| `loop-mode` | text | `'Forward'` or `'Off'`. No loop if omitted. |
| `loop-start`, `loop-end` | integer, frames | The loop, the end is inclusive. Only written with `loop-mode = 'Forward'`. |
| `loop-crossfade` | integer, frames | The length of the loop cross-fade. Omitted if 0. |
| `keep-looping-on-release` | boolean | `true`: the loop continues while the note is released. Omitted (false): the loop ends with the release of the key and the rest of the sample is played. |

Several sample slots in one velocity layer are a round-robin: they alternate with each note and
never sound together. The reader puts each such set into a group of its own with the play logic
*round-robin*; all other zones go into one group.

`loop-mode = 'Off'` is written for every sample without a loop and also for one-shots (a one-shot
has priority over a loop, the slot can only store one of both). It is therefore not read back as a
one-shot.

### Loop rules of the device

A mapping or preset which violates one of these rules is not loaded:

1. **The loop must not end on the last frame of the sample.** The loops of the factory samples end
   at least one frame before it. The writer appends the first frame of the loop to such a sample,
   which is the frame that is played after the loop end anyway.
2. **The cross-fade must fit in front of the loop start.** The Tonverk cross-fades the end of the
   loop with the audio in front of the loop start, so `loop-crossfade` frames must exist there.

How the writer fits a cross-fade (`TonverkMultiCreator.fitLoopCrossfades`): it keeps a lead-in of
256 frames in front of the cross-fade (the factory samples leave at least 198) and limits the
cross-fade to 50% of the loop (the factory samples go up to 71.5%). If the cross-fade does not fit,
the loop start is moved forward to `cross-fade + 256`. The start of a single-cycle loop (up to 512
frames) is never moved since its length is its pitch; its cross-fade is shortened to
`loop-start - 256` instead. Both changes are logged.

### Samples

* WAV or AIFF, 16 or 24 bit. The option *Re-sample to 24bit/48kHz* converts everything to that
  format; the device plays other formats as well, but there are reports of issues with them.
* Each sample is cut to the start and end of its zone since `trim-start` / `trim-end` cannot be
  used with separate files.
* A `smpl` chunk is written only for a sample with a loop. The factory files contain no empty
  `smpl` chunks and the WAV parser of the device is strict.
* When re-sampling, loop positions are truncated. A loop of up to 512 frames is scaled by its
  length and rounded once instead, since rounding both ends separately can change the length by a
  frame, which detunes a waveform of 90 frames by about 19 cents.
* The samples are named like the factory samples:

      <name>-<velocity layer, 3 digits>-<MIDI note, 3 digits>-<note name>[-rr<n>].wav

  e.g. `Solina-000-060-c3.wav`. The note name is lower case with `#` for sharps, MIDI note 60 is
  `c3`. The velocity layer counts from 0 for each key-zone. The suffix `-rr1`, `-rr2`, ... marks the
  second and further samples of a round-robin.

## Mapping file (`.elmulti`, `.eldrum`)

```toml
# ELEKTRON MULTI-SAMPLE MAPPING FORMAT
version = 0
name = 'Solina'

[[key-zones]]
pitch = 48
key-center = 48.0

[[key-zones.velocity-layers]]
velocity = 0.49411765
strategy = 'Forward'

[[key-zones.velocity-layers.sample-slots]]
sample = 'Solina-000-048-c2.wav'
loop-mode = 'Forward'
loop-start = 20480
loop-end = 91244
loop-crossfade = 4096
keep-looping-on-release = true
```

| Root key | Type | Meaning |
| --- | --- | --- |
| `version` | integer | Format version, `0` is written. |
| `name` | text | The name of the multi-sample. |

The file sits in a folder together with its samples; the writer creates
`<name>/<name>.elmulti`. `.eldrum` files have the same structure and are read with the same
parser; only `.elmulti` is written.

Any other key at any level is reported as unknown and ignored.

## Preset (`.tvpst`)

```toml
version = 2
category = 'KEYS'
tags = [
    'PAD',
    'VINTAGE',
]

[parameters]
arp_enabled = '0'
...
gen_machine = '1'
gen_multi_filter_frequency = '1'
...

[parameters.gen_multi_mapping_slot]
version = 0
name = 'Solina'

[[parameters.gen_multi_mapping_slot.key-zones]]
pitch = 48
key-center = 48.0

[[parameters.gen_multi_mapping_slot.key-zones.velocity-layers]]
velocity = 0.49411765
strategy = 'Forward'

[[parameters.gen_multi_mapping_slot.key-zones.velocity-layers.sample-slots]]
sample = '/mnt/sdcard/User/Multi-sampled Instruments/Solina/Solina-000-048-c2.wav'
loop-mode = 'Off'
```

The order is fixed by the writer to the one of the device: root keys, `[parameters]`, mapping slot.

### Root

| Key | Type | Meaning |
| --- | --- | --- |
| `version` | integer | Format version, `2`. |
| `category` | text | The main category by which the LOAD PRESET menu filters: `'KEYS'` or `'DRUMS'`. |
| `tags` | array of texts | The tags of the preset, sorted alphabetically. Always present, `[]` if there are none. |

The device has a fixed set of upper-case tags (as used by the factory presets):

    ACOUSTIC  ARPEGGIO  ATMOSPHERIC  BASS  BRASS  BRIGHT  CHORD  DARK  DEEP  EPIC  EVOLVING
    EXPRESSIVE  GLITCH  HARD  HI-HAT  KICK  LEAD  LOOP  METALLIC  NOISY  PAD  PERCUSSION  SNARE
    SOFT  SOUND FX  STRINGS  TEXTURE  VINTAGE

When reading, the category and the tags become the category and the keywords of the model. When
writing, `category` is `DRUMS` for the Drum machine or a drum category of the source (drum, kick,
snare, hi-hat, clap, percussion) and `KEYS` otherwise; the category and the keywords of the source
which match a tag (ignoring the case, plus the synonyms FX → `SOUND FX`, Loops → `LOOP`,
arp/arpeggiated → `ARPEGGIO`, atmo → `ATMOSPHERIC`) become the tags, everything else is dropped.

### `[parameters]`

A flat list of all parameters of the track. **Every value is a quoted text**, also the numbers:
`gen_multi_pan = '0.5'`. Continuous parameters are normalized to 0-1, bipolar ones are centered
at 0.5. Selections are integers (`'2'`) or names (`'Sine'`, `'Free'`); empty modulation destinations
are `''`.

The writer does not build this list. It loads one of the two templates - presets with the effects
bypassed and the LFOs, arpeggiator and modulation neutralized -, replaces the values described
below and writes all other parameters as they are.

#### Parameters which are independent of the machine

Not interpreted, written from the template.

| Parameters | Content |
| --- | --- |
| `arp_enabled`, `arp_speed`, `arp_note_length`, `arp_mode`, `arp_range` | Arpeggiator |
| `lfo{1,2}_speed`, `_multiplier`, `_destination`, `_depth`, `_waveform`, `_start_phase`, `_trig_mode`, `_smoothing`; `lfo2_fade` | The two LFOs of the track. Waveforms seen: `Sine`, `Triangle`, `Random`; trigger modes seen: `Free`, `Hold`. |
| `pitchbend_value`, `pitchbend_mod{1-4}_destination`, `pitchbend_mod{1-4}_depth` | Modulation by pitch bend |
| `aftertouch_...`, `modwheel_...`, `breath_control_...` | The same for aftertouch, modulation wheel and breath control |
| `fx1_machine`, `fx1_<effect>_<parameter>` | Insert effect 1. The names of the parameters contain the effect, e.g. `fx1_dirtshaper_drive`. |
| `fx2_machine`, `fx2_<effect>_<parameter>` | Insert effect 2, e.g. `fx2_saturator_delay_time`, `fx2_comb_frequency`. |
| `midi_machine` | MIDI machine |

#### `gen_machine`

Selects the generator machine and with it the prefix of all its parameters:

| `gen_machine` | Machine | Prefix | Sample |
| --- | --- | --- | --- |
| `'0'` | One-Shot (Single Player) | `gen_oneshot` | `gen_oneshot_sample_slot` |
| `'1'` | Multi (Multi Player) | `gen_multi` | Mapping slot |
| `'2'` | Drum | `gen_drum`, voices `gen_drum_voice0` - `gen_drum_voice7` | Mapping slot |
| `'4'` | Grainer | `gen_granular` | `gen_granular_sample_slot` |

A preset with another value is skipped (*Unknown Tonverk generator machine*). A file without any
parameters is reported as empty or corrupt.

#### Sound parameters

`<p>` is the prefix of the machine, for the Drum machine the prefix of the voice
(`gen_drum_voice<n>`). Each of the eight drum voices has the complete set.

| Parameter | Value | Read as | Written |
| --- | --- | --- | --- |
| `<p>_amp_mode` | `2` = ADSR, otherwise AHD (the drum template uses `1`) | Selects the envelope shape | Always `2` |
| `<p>_amp_env_attack` | 0-1 | Attack time, [attack law](#envelope-times) | yes |
| `<p>_amp_env_hold` | 0-1 | Hold time (AHD only), hold law | Always `0`, the hold time is added to the decay |
| `<p>_amp_env_decay` | 0-1 | Decay time, decay law | hold + decay time |
| `<p>_amp_env_sustain` | 0-1 | Sustain level (ADSR only; AHD: 0) | yes; 1 if the source has none |
| `<p>_amp_env_release` | 0-1 | Release time (ADSR only; AHD: 0), release law | yes |
| `<p>_amp_env_reset` | | - | - |
| `<p>_filter_type` | 0-1, morphs low-pass → band-pass → high-pass (12 dB/octave). Grainer: an index, see below. | < 1/3 low-pass, < 2/3 band-pass, else high-pass | low-pass `0`, band-pass `0.5`, high-pass `1`; band-rejection as low-pass |
| `<p>_filter_frequency` | 0-1 | Cutoff, [cutoff law](#filter-cutoff) | yes |
| `<p>_filter_resonance` | 0-1 | Resonance, as it is | yes |
| `<p>_filter_env_delay`, `_attack`, `_decay`, `_release` | 0-1 | Times of the filter envelope (DADSR), same laws as the amplitude envelope | yes |
| `<p>_filter_env_sustain` | 0-1 | Sustain level | yes; 0 if the source has none |
| `<p>_filter_env_depth` | 0-1, bipolar, 0.5 = none | Depth `(value - 0.5) * 2` | `depth / 2 + 0.5` |
| `<p>_volume` | 0-1, linear | Gain `20 * log10 (value)` dB | `10 ^ (dB / 20)`, limited to 1 |
| `<p>_pan` | 0-1, 0.5 = center | Panning `(value - 0.5) * 2` | `panning / 2 + 0.5` |

A filter is always read, also if it is fully open. The filter of the Grainer machine has no morph
but a list of types: `0` Low-pass 4 (24 dB/octave), `1` Low-pass 2, `2` Band-pass 2,
`3` High-pass 2, `4` Low-pass notch (read as low-pass), `5` Notch 1, `6` Notch 2 (both read as
band-rejection). The Grainer has no filter envelope.

The Multi machine has one set of these parameters for all samples. The reader applies it to every
zone; the writer takes it from the first zone of the source.

Further parameters of the machines, not interpreted and written from the template:

| Parameters | Machine |
| --- | --- |
| `gen_multi_poly_mode`, `_note_priority`, `_reuse_voices`, `_octave`, `_velocity_curve`, `_tune`, `_vibrato_depth`, `_vibrato_speed`, `_vibrato_fade` | Multi |
| `gen_drum_note_priority`, `gen_drum_note_reuse_voices`, `gen_drum_velocity_curve`, `gen_drum_tune`, `gen_drum_gain`, `gen_drum_filter_routing` | Drum, all voices |
| `<voice>_tune`, `_play_mode`, `_sample_start`, `_play_length`, `_loop_point` | Drum, per voice |
| `<p>_overdrive`, `_base`, `_width` | Multi; Drum per voice |
| `<p>_filter_env_reset`, `gen_multi_filter_stereo_spread`, `gen_multi_filter_key_tracking`, `<voice>_stereo_spread` | Multi; Drum per voice |
| `<p>_lfo{1,2}_speed`, `_multiplier`, `_fade`, `_wave`, `_start_phase`, `_smoothing`, `_trig_mode`, `_destination`, `_depth` | The two LFOs of the voice. Multi; Drum per voice |
| `<p>_mod_env_delay`, `_attack`, `_decay`, `_sustain`, `_release`, `_reset`, `_destination`, `_depth` | Modulation envelope. Multi; Drum per voice |

#### One-Shot and Grainer

These machines play one sample, which is not stored in a mapping slot but in the parameters. They
are read only.

| Parameter | Value | Read as |
| --- | --- | --- |
| `<p>_sample_slot` | Absolute device path | The sample, mapped to all keys and velocities |
| `<p>_tune` | 0-1, bipolar. One-Shot: ±60 semitones, Grainer: ±24 | `(value - 0.5) * 2 * range` semitones. The full semitones move the root key away from 60, the rest is the tuning. |
| `<p>_sample_start`, `<p>_sample_end` | 0-1, relative to the length of the sample | Start and end of the zone |
| `<p>_loop_start`, `<p>_loop_end` | 0-1, relative to the length of the sample | A forward loop, if the end is behind the start and the two do not span the whole sample (the device stores the positions also if the loop is off) |
| `<p>_loop_xfade` | 0-1 | Cross-fade, relative to the length of the loop |

The grain parameters of the Grainer are not read, its sample is converted for plain playback.

### Mapping slot

Only for the Multi and Drum machines. The table `[parameters.<prefix>_mapping_slot]`
(`gen_multi_mapping_slot`, `gen_drum_mapping_slot`) follows the parameters:

| Key | Type | Meaning |
| --- | --- | --- |
| `version` | integer | `0` is written. |
| `name` | text | The name of the mapping. |

It contains the [mapping structure](#mapping-structure) with the headers
`[[parameters.<prefix>_mapping_slot.key-zones]]`, `...key-zones.velocity-layers]]` and
`...key-zones.velocity-layers.sample-slots]]`. The keys, the velocity rule and the loop rules are
the same as in a mapping file.

**Multi machine.** Read and written exactly like a `.elmulti` file.

**Drum machine.** The n-th key-zone is played by the n-th voice: the zone gives the key (`pitch`)
and the sample, `gen_drum_voice<n>_*` the sound. When reading, each zone is mapped to its single key
and all velocities. The machine always has eight voices, so the writer always writes eight
key-zones, each with one velocity layer (`0.49411765`) and one sample slot: the first eight zones
of the source on their root keys; if there are fewer, the remaining voices repeat them on the free
keys above the highest one. Further zones are dropped with a message.

### Sample paths

A preset references its samples by their absolute path on the device, whose SD card is mounted at
`/mnt/sdcard/`. A bare file name as in a mapping file is not found. The presets are flat files in
`User/Presets` (there are no sub-folders), therefore the writer mirrors the layout of the card
below the output folder:

    User/Presets/<name>.tvpst
    User/Multi-sampled Instruments/<name>/<name>-000-060-c3.wav
        referenced as /mnt/sdcard/User/Multi-sampled Instruments/<name>/<name>-000-060-c3.wav

When reading, the file is searched on the computer (`TonverkPresetDetector.resolveSample`): the
path is tried as it is; then the mount prefix is removed and the rest is looked up in the folder of
the preset and in all folders above it, also with leading folders of the path left out. A folder or
file which is not found by its exact name is matched ignoring the case and leading and trailing
spaces. Characters which the FAT file system of the card does not allow are stored by the device as
private-use characters and are decoded before the look-up: U+F001-U+F01F are the control characters
0x01-0x1F, U+F020-U+F027 are `" * / < > ? \ |`, U+F028 is a trailing space and U+F029 a trailing
period. A missing sample is reported once per preset; a preset of which no sample is found is
skipped.

## Value laws

The device does not store times and frequencies but normalized values, and the curves between them
are not part of the files. The laws below are the ones of `TonverkValues`. Their inverse is exact,
so a preset which is read and written again keeps its values; a conversion from or to a format with
physical units is an approximation.

### Envelope times

    seconds = floor * (ceiling / floor) ^ (normalized ^ warp)

| Stage | Floor (s) | Ceiling (s) | Warp | Source |
| --- | --- | --- | --- | --- |
| Attack | 0.010 | 4.46 | 0.911 | Measured |
| Decay | 0.011 | 30.8 | 0.533 | Measured, same curve as the release |
| Release | 0.011 | 30.8 | 0.533 | Measured |
| Hold | 0.010 | 4.46 | 0.911 | Not measured, attack curve assumed |
| Delay | 0.010 | 4.0 | 0.911 | Not measured, attack curve assumed |

The measured curves were fitted to recordings of presets with known values which were re-sampled
on the device (2026-06-28):

| Stage | Normalized → seconds |
| --- | --- |
| Attack (a linear ramp) | 0.25 → 0.056, 0.50 → 0.256, 0.97 → 3.77 |
| Decay / release (an exponential fade, measured to -60 dB) | 0.30 → 0.72, 0.60 → 4.65, 0.90 → 19.96 |

Times below the floor are written as 0, times above the ceiling as 1.

### Filter cutoff

    Hertz = 20 * 1000 ^ normalized          (20 Hz - 20 kHz)

This range is an assumption, it was not measured.

## Not converted

* The arpeggiator, the effects, the LFOs, the modulation envelope and the modulation by pitch bend,
  aftertouch, modulation wheel and breath control.
* Overdrive, base/width filter, key tracking of the filter, stereo spread, vibrato, velocity curve,
  the tune of the Multi and Drum machines, play mode and sample start/length of the drum voices.
* The grain parameters of the Grainer machine.
* All generator machines which do not play samples.
* Tunings which differ between the samples of one key-zone, and key ranges which do not follow from
  the closest root note.
