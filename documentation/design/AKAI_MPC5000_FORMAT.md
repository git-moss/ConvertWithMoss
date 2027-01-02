# Akai MPC5000 Program Formats (.50k, .50s)

Status: **V** = verified (files, tutorial text or the PGM of the same kit), **M** = position matches the
order of the parameters in the manual and the values are plausible, **S** = confirmed by the import of the
MPC 3 software, **A** = assumption, **?** = unknown.

## General

| Ending | Content                                            | Size                                     |
|--------|----------------------------------------------------|------------------------------------------|
| .50k   | Keygroup program (since OS 2.00), 1..128 keygroups | 295700 = 0x114 + 128 * 0x904             |
| .50s   | Drum program, always 64 pads                       | 135444 = 0x50 + 64 * 0x840 + 0xC4        |
| .50v   | Program of the internal synthesizer                | Not analysed, contains no samples        |

* Samples are WAV files in the same folder, referenced by name without the ending.
* Loops are not in the program but in the `smpl` chunk of the WAV files.
* A keygroup and a pad are nearly the same structure, see [Keygroup and pad](#keygroup-and-pad).

## Byte order

**All 16-bit words are byte-swapped.** Swap each pair of bytes of the whole file first
(`HTBM04` becomes `THMB40`). All offsets below refer to the swapped data, in which integers and 32-bit
floats are little-endian.

## Header (0x50 bytes)

| Offset | Size  | Description                                                                           | Status |
|--------|-------|---------------------------------------------------------------------------------------|--------|
| 0x00   | 4     | Magic `8Sp0` (`S80p` in the unswapped file), identical in Alesis Fusion programs      | V      |
| 0x04   | 2 + 2 | File size minus 8, high word first                                                    | V      |
| 0x08   | 2 + 2 | 4, 18. The Fusion file has 2, 18                                                      | ?      |
| 0x0C   | 4     | Type, text in reverse order: `prgk` = .50k, `murd` = .50s and the Fusion drum program | V      |
| 0x10   | 8     | 29, 14, 11, 4 (16-bit each)                                                           | ?      |
| 0x3E   | 2     | Signed, transpose of the program in semitones                                         | S      |
| 0x40   | 2     | Signed, tuning of the program in cents                                                | S      |
| 0x48   | 4     | Float 1.0, program level                                                              | S      |
| 0x4C   | 4     | Float 0.5, program panorama                                                           | S      |

**.50k** continues with:

| Offset | Size        | Description                                              | Status |
|--------|-------------|----------------------------------------------------------|--------|
| 0x50   | 1           | 0                                                        | ?      |
| 0x51   | 1           | 1 in the bass `thumb-5k`, otherwise 0. Most likely mono  | A      |
| 0x52   | 2           | **Number of keygroups**                                  | V      |
| 0x54   | 12 * 16     | 4 integers each (0, 1, 1, 0x7888), Q-Link controls       | A      |
| 0x114  | 128 * 0x904 | Keygroups                                                | V      |

**Only read the given number of keygroups.** The ones behind it can contain remains of deleted
keygroups, e.g. `GrandPiano5-48m` has 22, but 34 contain samples. Used ones can be empty as well.

**.50s** continues with:

| Offset  | Size       | Description                    | Status |
|---------|------------|--------------------------------|--------|
| 0x50    | 64 * 0x840 | Pads A01 - D16                 | V      |
| 0x21050 | 4          | 0                              | ?      |
| 0x21054 | 12 * 16    | Q-Link controls as in the .50k | A      |

## Keygroup and pad

| .50k  | .50s  | Size    | Description                                                                  | Status |
|-------|-------|---------|------------------------------------------------------------------------------|--------|
| 0x000 | 0x000 | 2       | 1, 1                                                                         | ?      |
| 0x002 | 0x002 | 1       | Zone play: 0 = velocity (V), 1 = random (V), 2 = cycle (S)                   | V / S  |
| 0x003 | 0x003 | 1       | 1 in `thumb-5k` together with zone play 2, otherwise 0. Maybe crossfade      | ?      |
| 0x004 | 0x004 | 1       | Mute group, 0 = off                                                          | V      |
| 0x008 | 0x008 | 4 *     | 4 layers, 0x58 bytes each in the .50k and 0x60 in the .50s                   | V      |
| 0x16C | -     | 1       | Lowest key                                                                   | V      |
| 0x16D | -     | 1       | Highest key                                                                  | V      |
| -     | 0x18C | 1       | MIDI note of the pad                                                         | V      |
| 0x174 | 0x190 | 4       | Float, level                                                                 | M      |
| 0x178 | 0x194 | 4       | Float, panorama, 0.5 = center                                                | V      |
| 0x17C | 0x198 | 2       | Filter type, 1 = LoPass (the only value found)                               | V      |
| 0x17E | 0x19A | 2       | Slope of the filter: 0 to 4 = 1, 2, 4, 6, 8 poles                            | A      |
| 0x184 | 0x1A0 | 4       | Float, filter cutoff 0..1                                                    | V      |
| 0x188 | 0x1A4 | 4       | Float, filter resonance 0..1                                                 | S      |
| 0x194 | 0x1B0 | 0x38    | Amplitude envelope                                                           | V      |
| 0x1CC | 0x1E8 | 0x38    | Filter envelope                                                              | S      |
| 0x204 | 0x220 | 0x24    | LFO                                                                          | S      |
| 0x228 | 0x244 | 2       | Effects send, 0x0100 = FX 1, 0 = off                                         | V      |
| 0x22C | 0x248 | 4       | Float, effects send level                                                    | V      |
| 0x230 | 0x24C | 1       | Voice overlap, 0 = poly, 1 = mono                                            | V      |
| -     | 0x255 | 1       | 1 = simultaneous play is on                                                  | A      |
| -     | 0x256 | 4       | Up to 4 pads which are played simultaneously, 1 = A01, 0 = off               | V      |
| 0x238 | 0x25C | n *     | Modulations, 0x74 bytes each, 15 in the .50k and 13 in the .50s              | V      |

The offsets of the .50k are 0x1C lower from 0x174 to 0x230. The offsets of the effects send of the .50k are
concluded from this, its files only contain 0 there.

Layers with overlapping velocity ranges play at the same time if the zone play is set to velocity (manual,
'Playing several samples with one pad').

**Filter type and slope:** the word at 0x17E / 0x19A only has the values 0 to 4. The MPC 3 software ignores
the filter type and uses the slope as its own filter type (0 = off, 1 = low-pass 1 pole, 2 = 2 poles,
3 = 4 poles, 4 = 6 poles), all other values become 0. This seems to be an error of the software: in the
pianos it is 0 although they have a cutoff of 0.4 and 'V>Freq', and the original drum kits contain 0 and 1.

### Layer (0x58 / 0x60 bytes)

| Offset | Size | Description                                                                      | Status |
|--------|------|----------------------------------------------------------------------------------|--------|
| 0x00   | 1    | Always 1                                                                        | ?      |
| 0x01   | 1    | Highest velocity                                                                 | V      |
| 0x02   | 1    | Play mode: 0 = one shot, 1 = note on. Always 1 in the .50k                       | V      |
| 0x03   | 1    | Lowest velocity                                                                  | V      |
| 0x24   | 32   | Sample name, padded with 0, empty if not used                                    | V      |
| 0x44   | 1    | Signed, tuning in semitones                                                      | V      |
| 0x45   | 1    | Signed, fine tuning in cents (found -8 to 98)                                    | V      |
| 0x48   | 4    | Float, level                                                                     | V      |
| 0x4C   | 4    | Float, panorama: 0 = left, 0.5 = center, 1 = right                               | V      |
| 0x56   | 1    | .50k: 1 = key tracking is on                                                     | S      |
| 0x57   | 1    | .50k: root note, 0xFF = as stored in the sample (`smpl` chunk)                   | V      |

* A layer can be empty although a later one is used.
* The root notes of all layers of the pianos match the names of their samples (C3 = 60).
* The bytes 0x56 and 0x57 are 0 in the .50s, the pads are not tuned chromatically.

### Envelope (0x38 bytes)

| Offset | Description                                          | Status |
|--------|------------------------------------------------------|--------|
| 0x00   | Integer, always 1                                    | ?      |
| 0x04   | Float, delay                                         | M      |
| 0x08   | Float, attack                                        | V      |
| 0x0C   | Float, decay                                         | M      |
| 0x10   | Float, sustain level                                 | M      |
| 0x14   | Float, sustain decay. 1.0 = holds the sustain level  | M      |
| 0x18   | Float, release. The PGM decay 5 is stored as 0.05    | V      |
| 0x20   | 4 floats: 0.5, -0.05, 0.5, -0.05. Curves             | A      |

The times are normalized (0..1, displayed as 0..100). The conversion to seconds is unknown. The MPC 3 software
copies all values unchanged into its own envelopes, except delay and sustain decay which it ignores.

### LFO (0x24 bytes)

| Offset | Size | Description                                                                 | Status |
|--------|------|-----------------------------------------------------------------------------|--------|
| 0x00   | 1    | Waveform: 0 = triangle, 1 = square, 2 = sine, 3 = noise, 4 = random (S&H)   | S      |
| 0x10   | 4    | Float, rate 0..1                                                            | S      |
| 0x14   | 4    | Float, shape. A positive value (tested: 0.37) turns the triangle into a saw | S      |
| 0x18   | 4    | Integer, 0 = not synchronized to the tempo, otherwise the length            | S      |

The position of the delay and the value of the falling saw are unknown. The amounts are modulations.

### Modulation (0x74 bytes)

| Offset | Size | Description                                                                 | Status |
|--------|------|-----------------------------------------------------------------------------|--------|
| 0x00   | 4    | Source: 2 = velocity, 4 = aftertouch, 6 = modulation wheel, 7 = envelope, 8 = LFO | A |
| 0x04   | 4    | Index of the source, e.g. envelope 0 = amplitude, 1 = filter                | A      |
| 0x08   | 4    | Destination: 20 = LFO depth, 25 = pitch, 26 = level, 27 = panorama, 28 = cutoff | S  |
| 0x0C   | 4    | Index of the destination, mostly the index of the keygroup / pad            | V      |
| 0x10   | 4    | Float, depth                                                                | S      |
| 0x5A   | 1    | 1 or 2                                                                      | ?      |

The slots are fixed, only the depth differs:

| Slot | Source / index / destination | Parameter                                          | Status |
|------|------------------------------|----------------------------------------------------|--------|
| 0    | 7/0/26                       | Amplitude envelope, always 1                       | A      |
| 1    | 7/1/28                       | Amount of the filter envelope                      | A      |
| 2    | 8/0/25                       | LFO to pitch                                       | S      |
| 3    | 8/0/28                       | LFO to filter cutoff                               | S      |
| 4    | 8/0/26                       | LFO to level                                       | S      |
| 5    | 8/0/27                       | LFO to panorama                                    | S      |
| 6    | 2/0/25                       | V>Pitch                                            | A      |
| 7    | 2/0/26                       | V>Level, 1 in all files                            | A      |
| 8    | 2/0/9                        | V>Attack, index of the destination is 0            | A      |
| 9    | 2/0/24                       | V>Start                                            | A      |
| 10   | 2/0/4                        | V>Amount of the filter envelope, index is 1        | A      |
| 11   | 2/0/9                        | V>Time of the filter envelope, index is 1          | A      |
| 12   | 2/0/28                       | V>Freq, 0.58 to 0.70 in the pianos                 | A      |
| 13   | 6/0/20                       | Modwheel>LFO, only .50k                            | A      |
| 14   | 4/0/28                       | Aftertouch>Filter, only .50k                       | A      |

The MPC 3 software only imports the slots 2 to 5. These prove the meaning of source and destination, the
other slots are derived from it and the parameters in the manual.

## Writing

* 16-bit values of the header which are not listed above: 0x20 = 0x0241 (.50k) or 0x0210 (.50s),
  0x36 = 0x0023, 0x3C = 0x023C and 0x42 = 0x0100.
* Modulations: 0x5A is 2 for the slots 0, 7 and 13, otherwise 1. The index of the source is the index of the
  pad or keygroup but 0 for the slots 8 and 13 and 1 for the slots 10 and 11.
* The notes of the pads A01 to D16 in a new drum program: 37, 36, 42, 82, 40, 38, 46, 44, 48, 47, 45, 43, 49,
  55, 51, 53, 54, 69, 81, 80, 65, 66, 76, 77, 56, 62, 63, 64, 73, 74, 71, 39, 52, 57, 58, 59, 60, 61, 67, 68, 70,
  72, 75, 78, 79, 35, 41, 50, 83 to 98.

## Open questions

1. Scaling of the envelope times, the cutoff, the rate of the LFO and the modulation depths.
2. Filter types other than LoPass. Confirmation of the slope.
3. Delay of the LFO, falling saw and the values of the tempo synchronization.
4. Crossfade.
5. Pitch bend range of the program.
6. If the unused layers of a pad or keygroup are skipped with the zone plays cycle and random.
7. If overlapping keygroups are played together.

Questions 2 to 5 could be answered with programs which are saved on a device with known values.
