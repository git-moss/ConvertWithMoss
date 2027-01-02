# Akai S5000/S6000/Z4/Z8/MPC4000 Program Format (.akp)

Based on *"Akai S5000 / S6000 Sampler AKP file specification"* by Seb Francis (worked out on an
S6000 with OS 1.11). Additions to the original specification are marked with *(obs.)*.

## General

* RIFF file with the form type `APRG`. All values are single bytes, signed values are two's
  complement; the only multi-byte value is *Velocity->Start* (16 bit, little-endian).
* The chunk order is fixed. Chunk IDs are not unique (2 x `lfo `, 3 x `env `, 4 x `zone`), so
  chunks are identified by their position.
* The RIFF size field is 0 in all files written by the S5000/S6000. Files written by the Z4/Z8
  and by PC software (WorldSounds, Roland S-50 library) contain the real size. Readers must
  ignore it.
* *(obs.)* The first data byte of every chunk is the **version of the chunk structure**. Newer
  versions extend some chunks by 2 bytes (see [Generations](#generations)).
* The program contains neither the root note, the sample start/end nor the loops. These are
  read from the WAV file (`smpl` chunk) which must be in the same folder and is referenced by
  its name without the `.wav` extension (max. 20 characters).
* Cells marked `–` are undocumented. Writers use the listed default value.

## Generations

The chunk versions found in the analysed files form 3 generations. Since there is no OS version
in the file, the file dates are the only time reference.

| Generation | prg | tune   | lfo    | kloc | filt | zone   | kgrp size | File dates  |
|------------|-----|--------|--------|------|------|--------|-----------|-------------|
| 1          | 1   | 1 (22) | 1 (12) | 1    | 1    | 1 (46) | 336       | 1998        |
| 2          | 1   | 1 (22) | 2 (14) | 2    | 2    | 2 (46) | 336       | 1999        |
| 3          | 2   | 2 (24) | 2 (14) | 2    | 2    | 3 (48) | 344       | 2000 - 2002 |
| mixed      | 1   | 1 (22) | 2 (14) | 1    | 1    | 1 (46) | 336       | 2002        |

Chunk sizes in brackets. `out`, `mods` and `env` are version 1 in all files.

### Detecting the model

* **Z4/Z8/MPC4000**: a `z48 ` chunk precedes the `prg ` chunk. It contains the native program, see
  [z48 - Z4/Z8/MPC4000 program](#z48---z4z8mpc4000-program). The S5000/S6000 chunks of generation 3
  follow for compatibility. The Z8 also loads files without the `z48 ` chunk (one factory file has
  none).
* **MPC4000**: drum programs contain a `mpc ` chunk after the `z48 ` chunk. Keygroup programs cannot
  be distinguished from the ones of the Z4/Z8. The operating system of the MPC4000 calls itself
  "Z48 Operating System".
* **S5000/S6000**: no `z48 ` chunk. The generation indicates the OS age.

## File layout

| Chunk      | Offset Gen. 1 | Offset Gen. 3 | Data size Gen. 1 | Data size Gen. 3 |
|------------|---------------|---------------|------------------|------------------|
| `RIFF`     | 0x0000        | 0x0000        | 4 (`APRG`)       | 4 (`APRG`)       |
| `prg `     | 0x000C        | 0x000C        | 6                | 6                |
| `out `     | 0x001A        | 0x001A        | 8                | 8                |
| `tune`     | 0x002A        | 0x002A        | 22               | 24               |
| `lfo ` (1) | 0x0048        | 0x004A        | 12               | 14               |
| `lfo ` (2) | 0x005C        | 0x0060        | 12               | 14               |
| `mods`     | 0x0070        | 0x0076        | 38               | 38               |
| `kgrp` (1) | 0x009E        | 0x00A4        | 336              | 344              |
| `kgrp` (n) | + 344 each    | + 352 each    | 336              | 344              |

File size: Gen. 1 = 158 + 344 x keygroups, Gen. 3 = 164 + 352 x keygroups.

The `kgrp` chunk contains 9 sub-chunks (standard RIFF nesting). Offsets relative to the start
of the `kgrp` data:

| Sub-chunk     | Offset | Data size        |
|---------------|--------|------------------|
| `kloc`        | 0x00   | 16               |
| `env ` Amp    | 0x18   | 18               |
| `env ` Filter | 0x32   | 18               |
| `env ` Aux    | 0x4C   | 18               |
| `filt`        | 0x66   | 10               |
| `zone` 1 - 4  | 0x78   | 46 / 48 (Gen. 3) |

## Chunks

All offsets are relative to the start of the chunk data (after ID and size).

### prg - Program (6 bytes)

| Offset | Parameter           | Range         | Default |
|--------|---------------------|---------------|---------|
| 0x00   | Chunk version       | 1, 2          | 1 / 2   |
| 0x01   | MIDI program number | 0 = OFF, 1..  | 0       |
| 0x02   | Number of keygroups | 1 - 99        | 1       |
| 0x03   | –                   |               | 0       |
| 0x04   | –                   |               | 2       |
| 0x05   | –                   | *(obs.)* 0, 1 | 0       |

### out - Output (8 bytes)

| Offset | Parameter            | Range               | Default |
|--------|----------------------|---------------------|---------|
| 0x00   | Chunk version        | 1                   | 1       |
| 0x01   | Loudness             | 0 - 100             | 85      |
| 0x02   | Amp Mod 1            | -100 - 100 *(obs.)* | 0       |
| 0x03   | Amp Mod 2            | -100 - 100 *(obs.)* | 0       |
| 0x04   | Pan Mod 1            | -100 - 100 *(obs.)* | 0       |
| 0x05   | Pan Mod 2            | -100 - 100 *(obs.)* | 0       |
| 0x06   | Pan Mod 3            | -100 - 100 *(obs.)* | 0       |
| 0x07   | Velocity Sensitivity | -100 - 100          | 25      |

The specification lists 0 - 100 for the modulation amounts but negative values occur.

### tune - Tuning (22 / 24 bytes)

| Offset      | Parameter      | Range                | Default |
|-------------|----------------|----------------------|---------|
| 0x00        | Chunk version  | 1, 2                 | 1 / 2   |
| 0x01        | Semitone Tune  | -36 - 36             | 0       |
| 0x02        | Fine Tune      | -50 - 50             | 0       |
| 0x03 - 0x0E | Detune C ... B | -50 - 50 each        | 0       |
| 0x0F        | Pitchbend Up   | 0 - 24 semitones     | 2       |
| 0x10        | Pitchbend Down | 0 - 24 semitones     | 2       |
| 0x11        | Bend Mode      | 0 = NORMAL, 1 = HELD | 0       |
| 0x12        | Aftertouch     | -12 - 12             | 0       |
| 0x13        | –              | *(obs.)* 0, 1        | 0       |
| 0x14        | –              | *(obs.)* 0, 1        | 0 / 1   |
| 0x15        | –              | *(obs.)* 0, 1, 2, 4  | 0       |
| 0x16        | – (Gen. 3)     | *(obs.)* 0           | 0       |
| 0x17        | – (Gen. 3)     | *(obs.)* 0, 91, 121  | 0       |

### lfo - LFO 1 (12 / 14 bytes)

| Offset | Parameter     | Range                             | Default |
|--------|---------------|-----------------------------------|---------|
| 0x00   | Chunk version | 1, 2                              | 1 / 2   |
| 0x01   | Waveform      | see [LFO waveform](#lfo-waveform) | 1       |
| 0x02   | Rate          | 0 - 100                           | 43      |
| 0x03   | Delay         | 0 - 100                           | 0       |
| 0x04   | Depth         | 0 - 100                           | 0       |
| 0x05   | LFO Sync      | 0 = OFF, 1 = ON                   | 0       |
| 0x06   | –             |                                   | 1       |
| 0x07   | Modwheel      | 0 - 100                           | 15      |
| 0x08   | Aftertouch    | 0 - 100                           | 0       |
| 0x09   | Rate Mod      | -100 - 100                        | 0       |
| 0x0A   | Delay Mod     | -100 - 100                        | 0       |
| 0x0B   | Depth Mod     | -100 - 100                        | 0       |
| 0x0C   | – (Gen. 3)    |                                   | 0       |
| 0x0D   | – (Gen. 3)    |                                   | 0       |

### lfo - LFO 2 (12 / 14 bytes)

| Offset | Parameter      | Range                             | Default |
|--------|----------------|-----------------------------------|---------|
| 0x00   | Chunk version  | 1, 2                              | 1 / 2   |
| 0x01   | Waveform       | see [LFO waveform](#lfo-waveform) | 0       |
| 0x02   | Rate           | 0 - 100                           | 0       |
| 0x03   | Delay          | 0 - 100                           | 0       |
| 0x04   | Depth          | 0 - 100                           | 0       |
| 0x05   | –              |                                   | 1       |
| 0x06   | LFO Re-trigger | 0 = OFF, 1 = ON                   | 0       |
| 0x07   | –              |                                   | 0       |
| 0x08   | –              |                                   | 0       |
| 0x09   | Rate Mod       | -100 - 100                        | 0       |
| 0x0A   | Delay Mod      | -100 - 100                        | 0       |
| 0x0B   | Depth Mod      | -100 - 100                        | 0       |
| 0x0C   | – (Gen. 3)     |                                   | 0       |
| 0x0D   | – (Gen. 3)     |                                   | 5       |

#### LFO waveform

| Value | Waveform | Value | Waveform | Value | Waveform |
|-------|----------|-------|----------|-------|----------|
| 0     | SINE     | 3     | SQUARE+  | 6     | SAW UP   |
| 1     | TRIANGLE | 4     | SQUARE-  | 7     | SAW DOWN |
| 2     | SQUARE   | 5     | SAW BI   | 8     | RANDOM   |

### mods - Modulation sources (38 bytes)

*(obs.)* After a 4 byte header the chunk holds 17 pairs of *destination* and *source*. The
destination bytes are identical in all files and are written as listed. The specification only
names the sources.

| Offset | Destination (fixed)  | Source parameter      | Default source |
|--------|----------------------|-----------------------|----------------|
| 0x00   | Chunk version = 1    |                       |                |
| 0x01   | – = 0                |                       |                |
| 0x02   | Number of pairs = 17 |                       |                |
| 0x03   | – = 0                |                       |                |
| 0x04   | 2 (Amp)              | 0x05 Amp Mod 1 Src    | 6 (KEYBOARD)   |
| 0x06   | 2 (Amp)              | 0x07 Amp Mod 2 Src    | 3 (AFT'TOUCH)  |
| 0x08   | 1 (Pan)              | 0x09 Pan Mod 1 Src    | 8 (LFO2)       |
| 0x0A   | 1 (Pan)              | 0x0B Pan Mod 2 Src    | 6 (KEYBOARD)   |
| 0x0C   | 1 (Pan)              | 0x0D Pan Mod 3 Src    | 1 (MODWHEEL)   |
| 0x0E   | 4 (LFO 1 Rate)       | 0x0F LFO 1 Rate Src   | 6 (KEYBOARD)   |
| 0x10   | 5 (LFO 1 Delay)      | 0x11 LFO 1 Delay Src  | 6 (KEYBOARD)   |
| 0x12   | 3 (LFO 1 Depth)      | 0x13 LFO 1 Depth Src  | 6 (KEYBOARD)   |
| 0x14   | 7 (LFO 2 Rate)       | 0x15 LFO 2 Rate Src   | 0 (NO SOURCE)  |
| 0x16   | 8 (LFO 2 Delay)      | 0x17 LFO 2 Delay Src  | 0 (NO SOURCE)  |
| 0x18   | 6 (LFO 2 Depth)      | 0x19 LFO 2 Depth Src  | 0 (NO SOURCE)  |
| 0x1A   | 0 (Pitch)            | 0x1B Pitch Mod 1 Src  | 7 (LFO1)       |
| 0x1C   | 0 (Pitch)            | 0x1D Pitch Mod 2 Src  | 11 (AUX ENV)   |
| 0x1E   | 2 (Amp)              | 0x1F Amp Mod Src      | 5 (VELOCITY)   |
| 0x20   | 9 (Filter)           | 0x21 Filter Mod 1 Src | 5 (VELOCITY)   |
| 0x22   | 9 (Filter)           | 0x23 Filter Mod 2 Src | 8 (LFO2)       |
| 0x24   | 9 (Filter)           | 0x25 Filter Mod 3 Src | 10 (FILT ENV)  |

The program level modulation amounts are in the `out` and `lfo ` chunks, the keygroup level
amounts (pitch, amp, filter) in `kloc` and `filt`.

*(obs.)* The specification lists 9 (AMP ENV) as the default source of Filter Mod 3 but all
analysed files contain 10 (FILT ENV). Its amount (`filt` Mod Input 3) is the depth of the filter
envelope: the Z4/Z8 writes the same value to `filt` 0x07 and to the Filt Env Depth of the filter
envelope (`env` 0x09), the S5000/S6000 leaves `filt` 0x07 at 0. Readers must use the depth of the
filter envelope.

#### Modulation source

| Value | Source    | Value | Source   | Value | Source    |
|-------|-----------|-------|----------|-------|-----------|
| 0     | NO SOURCE | 5     | VELOCITY | 10    | FILT ENV  |
| 1     | MODWHEEL  | 6     | KEYBOARD | 11    | AUX ENV   |
| 2     | BEND      | 7     | LFO1     | 12    | dMODWHEEL |
| 3     | AFT'TOUCH | 8     | LFO2     | 13    | dBEND     |
| 4     | EXTERNAL  | 9     | AMP ENV  | 14    | dEXTERNAL |

### kloc - Keygroup location (16 bytes)

| Offset | Parameter     | Range                                       | Default |
|--------|---------------|---------------------------------------------|---------|
| 0x00   | Chunk version | 1, 2                                        | 1 / 2   |
| 0x01   | –             |                                             | 3       |
| 0x02   | –             |                                             | 1       |
| 0x03   | –             |                                             | 4       |
| 0x04   | Low Note      | 21 - 127                                    | 21      |
| 0x05   | High Note     | 21 - 127                                    | 127     |
| 0x06   | Semitone Tune | -36 - 36                                    | 0       |
| 0x07   | Fine Tune     | -50 - 50                                    | 0       |
| 0x08   | Override FX   | 0 = OFF, 1 = FX1, 2 = FX2, 3 = RV3, 4 = RV4 | 0       |
| 0x09   | FX Send Level | 0 - 100                                     | 0       |
| 0x0A   | Pitch Mod 1   | -100 - 100                                  | 100     |
| 0x0B   | Pitch Mod 2   | -100 - 100                                  | 0       |
| 0x0C   | Amp Mod       | -100 - 100                                  | 0       |
| 0x0D   | Zone Xfade    | 0 = OFF, 1 = ON                             | 0       |
| 0x0E   | Mute Group    | 0 = OFF, 1.. *(obs.)* 0 - 3                 | 0       |
| 0x0F   | –             | *(obs.)* Gen. 2/3: 0, 15, 128, 239          | 0       |

### env - Amp envelope (18 bytes)

| Offset | Parameter     | Range                  | Default |
|--------|---------------|------------------------|---------|
| 0x00   | Chunk version | 1                      | 1       |
| 0x01   | Attack        | 0 - 100                | 0       |
| 0x02   | –             |                        | 0       |
| 0x03   | Decay         | 0 - 100                | 50      |
| 0x04   | Release       | 0 - 100                | 15      |
| 0x05   | –             |                        | 0       |
| 0x06   | –             |                        | 0       |
| 0x07   | Sustain       | 0 - 100, see [scales](#envelope-and-modulation-scales) | 100 |
| 0x08   | –             |                        | 0       |
| 0x09   | –             |                        | 0       |
| 0x0A   | Velo->Attack  | -100 - 100, *(obs.)* positive = shorter at high velocities | 0 |
| 0x0B   | –             |                        | 0       |
| 0x0C   | Keyscale      | -100 - 100             | 0       |
| 0x0D   | –             |                        | 0       |
| 0x0E   | On Vel->Rel   | -100 - 100             | 0       |
| 0x0F   | Off Vel->Rel  | -100 - 100             | 0       |
| 0x10   | –             |                        | 0       |
| 0x11   | –             | *(obs.)* random values | 0       |

### env - Filter envelope (18 bytes)

| Offset | Parameter      | Range      | Default |
|--------|----------------|------------|---------|
| 0x00   | Chunk version  | 1          | 1       |
| 0x01   | Attack         | 0 - 100    | 0       |
| 0x02   | –              |            | 0       |
| 0x03   | Decay          | 0 - 100    | 50      |
| 0x04   | Release        | 0 - 100    | 15      |
| 0x05   | –              |            | 0       |
| 0x06   | –              |            | 0       |
| 0x07   | Sustain        | 0 - 100    | 100     |
| 0x08   | –              |            | 0       |
| 0x09   | Filt Env Depth | -100 - 100 | 0       |
| 0x0A   | Velo->Attack   | -100 - 100 | 0       |
| 0x0B   | –              |            | 0       |
| 0x0C   | Keyscale       | -100 - 100 | 0       |
| 0x0D   | –              |            | 0       |
| 0x0E   | On Vel->Rel    | -100 - 100 | 0       |
| 0x0F   | Off Vel->Rel   | -100 - 100 | 0       |
| 0x10   | –              |            | 0       |
| 0x11   | –              |            | 0       |

### env - Aux envelope (18 bytes)

| Offset | Parameter       | Range                              | Default |
|--------|-----------------|------------------------------------|---------|
| 0x00   | Chunk version   | 1                                  | 1       |
| 0x01   | Rate 1          | 0 - 100                            | 0       |
| 0x02   | Rate 2          | 0 - 100                            | 50      |
| 0x03   | Rate 3          | 0 - 100                            | 50      |
| 0x04   | Rate 4          | 0 - 100                            | 15      |
| 0x05   | Level 1         | 0 - 100                            | 100     |
| 0x06   | Level 2         | 0 - 100                            | 100     |
| 0x07   | Level 3         | 0 - 100                            | 100     |
| 0x08   | Level 4         | 0 - 100                            | 0       |
| 0x09   | –               |                                    | 0       |
| 0x0A   | Vel->Rate 1     | -100 - 100                         | 0       |
| 0x0B   | –               |                                    | 0       |
| 0x0C   | Keyboard->R2/R4 | -100 - 100                         | 0       |
| 0x0D   | –               |                                    | 0       |
| 0x0E   | Vel->Rate 4     | -100 - 100                         | 0       |
| 0x0F   | Off Vel->Rate 4 | -100 - 100                         | 0       |
| 0x10   | Vel->Out Level  | -100 - 100                         | 0       |
| 0x11   | –               | spec: 0x85, *(obs.)* random values | 0       |

### filt - Filter (10 bytes)

| Offset | Parameter      | Range                             | Default |
|--------|----------------|-----------------------------------|---------|
| 0x00   | Chunk version  | 1, 2                              | 1 / 2   |
| 0x01   | Filter Mode    | see [Filter mode](#filter-mode)   | 0       |
| 0x02   | Cutoff Freq    | 0 - 100                           | 100     |
| 0x03   | Resonance      | 0 - 12                            | 0       |
| 0x04   | Keyboard Track | -36 - 36, 12 = octave for octave *(?)* | 0  |
| 0x05   | Mod Input 1    | -100 - 100                        | 0       |
| 0x06   | Mod Input 2    | -100 - 100                        | 0       |
| 0x07   | Mod Input 3    | -100 - 100                        | 0       |
| 0x08   | Headroom       | 0 = 0 dB, 1 = 6 dB, ... 5 = 30 dB | 0       |
| 0x09   | –              | *(obs.)* Gen. 1: 0, Gen. 2/3: 5   | 0 / 5   |

#### Filter scales

*(obs.)* Measured with a Z4 which played a S5000/S6000 program with white noise (2-POLE LP). It is not
known if a S5000/S6000 behaves identically. The resonance 0 is nearly the one of 2 1-pole filters,
therefore the frequency of the setting is the one at -6 dB.

| Cutoff | 0  | 10 | 20 | 30  | 40  | 50  | 60  | 70   | 80   | 90   | 100  |
|--------|----|----|----|-----|-----|-----|-----|------|------|------|------|
| Hz     | 22 | 39 | 69 | 119 | 212 | 393 | 727 | 1358 | 2628 | 5762 | open |

* Resonance: the peak of 4 is 0 dB, of 8 7.3 dB and of 12 17.9 dB.
* All modulations move the cutoff in steps of its setting.
* Filter envelope: a depth of 100 moves the cutoff by 50 steps, 50 by 24 steps.
* Velocity (Mod Input with 50): -32 steps at velocity 1, -16 at 32, 0 at 64, +16 at 96 and +32 at 127.
  So, 1.5 is one step.
* Keyboard Track 12: 0 steps at the keys 60 and 72, 2 steps at key 84 (about 10%). This contradicts
  the range of the parameter, which looks like semitones for each octave. Probably only the Z4
  converts it like this, since it copies the value to its own modulation depth of up to 100.
* Zone level: -50 is -20.7 dB, -20 is -8.2 dB, 20 is 6.0 dB which is the maximum of the Z4.

#### Envelope and modulation scales

*(obs.)* Measured with a Z4 as well, with a sine wave. The attack of the amplitude is linear, its decay
and release fall with a constant number of dB per second. The filter envelope moves the cutoff
linearly in steps of its setting, the times are for the full range. Empty values are not measured.

| Setting                         | 20    | 30    | 40   | 50   | 60   | 70   | 80   | 90   | 100  |
|---------------------------------|-------|-------|------|------|------|------|------|------|------|
| Amp attack (s)                  | 0.012 | 0.023 | 0.19 | 0.28 | 0.58 | 1.66 | 5.46 | 15.5 | 43.7 |
| Amp decay, release, -60 dB (s)  | 0.039 | 0.21  | 0.45 | 1.36 | 4.63 | 12.8 | 38.4 | 38.4 | 38.4 |
| Filter attack, decay (s)        |       |       | 0.56 |      | 1.75 | 3.1  | 5.3  |      |      |
| Amp sustain (dB)                | -32.9 |       | -24.8 |     | -16.9 |     | -8.3 |      | 0    |

* All levels of the amplitude use about 0.41 dB for each step (2.42 steps for 1 dB): zone level,
  sustain and modulation amounts.
* Velocity Sensitivity 50: -20.0 dB at velocity 1, -10.1 dB at 32, 0 dB at 64, +7.7 dB at 96 and 127.
  The level is limited there, otherwise it would be +20 dB at 127.
* LFO depth 100 with an amount of 50: +/-1100 cents (pitch), about +/-20 dB (Amp Mod, limited at
  +7.7 dB) and about +/-20 steps (cutoff, at 10 Hz).
* LFO rate: 50 is 7.7 Hz, 75 is 10.0 Hz, which is the maximum of the Z4.
* Aux envelope with Pitch Mod 50: 1180 cents.
* Velo->Attack 50 with the attack 60: about 0.65 s at velocity 1, 0.24 s at 64, less than 10 ms at 127.
  So, it only shortens the attack, the full time is used at the lowest velocity.

#### Filter mode

| Value | Mode       | Value | Mode       | Value | Mode      |
|-------|------------|-------|------------|-------|-----------|
| 0     | 2-POLE LP  | 9     | LO<>HI     | 18    | PEAK 2    |
| 1     | 4-POLE LP  | 10    | LO<>BAND   | 19    | PEAK 3    |
| 2     | 2-POLE LP+ | 11    | BAND<>HI   | 20    | WIDE PEAK |
| 3     | 2-POLE BP  | 12    | NOTCH 1    | 21    | BI-PEAK   |
| 4     | 4-POLE BP  | 13    | NOTCH 2    | 22    | PHASER 1  |
| 5     | 2-POLE BP+ | 14    | NOTCH 3    | 23    | PHASER 2  |
| 6     | 1-POLE HP  | 15    | WIDE NOTCH | 24    | BI-PHASE  |
| 7     | 2-POLE HP  | 16    | BI-NOTCH   | 25    | VOWELISER |
| 8     | 1-POLE HP+ | 17    | PEAK 1     |       |           |

### zone - Velocity zone (46 / 48 bytes), 4 per keygroup

| Offset      | Parameter          | Range                                | Default |
|-------------|--------------------|--------------------------------------|---------|
| 0x00        | Chunk version      | 1, 2, 3                              | 1 / 3   |
| 0x01        | Sample name length | 0 - 20, 0 = no sample assigned       | 0       |
| 0x02 - 0x15 | Sample name        | ASCII, padded with 0x00              | 0       |
| 0x16 - 0x21 | –                  |                                      | 0       |
| 0x22        | Low Velocity       | 0 - 127                              | 0       |
| 0x23        | High Velocity      | 0 - 127                              | 127     |
| 0x24        | Fine Tune          | -50 - 50                             | 0       |
| 0x25        | Semitone Tune      | -36 - 36                             | 0       |
| 0x26        | Filter             | -100 - 100                           | 0       |
| 0x27        | Pan/Balance        | -50 - 50 = L50 - R50                 | 0       |
| 0x28        | Playback           | see [Playback](#playback)            | 4 / 6   |
| 0x29        | Output             | see [Output](#output)                | 0       |
| 0x2A        | Zone Level         | -100 - 100, see [Zone level](#zone-level) | 0  |
| 0x2B        | Keyboard Track     | 0 = OFF, 1 = ON                      | 1       |
| 0x2C - 0x2D | Velocity->Start    | -9999 - 9999 (16 bit, little-endian) | 0       |
| 0x2E        | – (Gen. 3)         | *(obs.)* 0                           | 0       |
| 0x2F        | – (Gen. 3)         | *(obs.)* 0, 113, 130                 | 0       |

Unused zones have a sample name length of 0. Generation 1 writes them with 0 apart from
version, Playback = 4 and Keyboard Track = 1. Generation 3 writes version 3, Playback = 6,
Keyboard Track = 1 and High Velocity = 0, but leaves memory garbage in the unused bytes
(e.g. 0x02 - 0x21). Readers must only rely on the name length.

#### Zone level

*(obs.)* The Z8 converts its own zone level, which is stored in dB, with the factor 2.42: e.g.
-8.2 dB = -20, -15.7 dB = -38, +4.0 dB = 10. So, one step is about 0.41 dB and -100 - 100 is about
-41 - +41 dB.

#### Playback

| Value | Zone version 1     | Zone version 2/3 *(obs.)* |
|-------|--------------------|---------------------------|
| 0     | NO LOOPING         | NO LOOPING                |
| 1     | ONE SHOT           | ONE SHOT                  |
| 2     | LOOP IN REL        | LOOP IN REL               |
| 3     | LOOP UNTIL REL     | LOOP UNTIL REL            |
| 4     | AS SAMPLE          | unknown                   |
| 5     | –                  | unknown                   |
| 6     | *(obs.)* AS SAMPLE | AS SAMPLE                 |

Since zone version 2 the value 6 is used by all unused zones and most used zones (like 4 in
version 1), hence it is AS SAMPLE. 4 and 5 were not found.

*(obs.)* Files created by PC software (Roland XV library) contain 6 in version 1 zones as well.
Readers treat it as AS SAMPLE in all versions.

#### Output

| Value  | Output                           |
|--------|----------------------------------|
| 0      | MULTI                            |
| 1 - 8  | stereo pairs 1/2, 3/4, ... 15/16 |
| 9 - 24 | mono outputs 1 - 16              |

### z48 - Z4/Z8/MPC4000 program

*(obs.)* Worked out by comparing the `z48 ` chunk of 30 programs with the S5000/S6000 chunks of the
same file. The names and ranges are taken from the *"Z4/Z8/MPC4000 MIDI System Exclusive Protocol
Specification"* 1.50, the conversion of the amplitude envelope from the operating system 1.51 of the
MPC4000. Multi-byte values are signed
16 bit, little-endian. Entries marked with *(?)* are assumptions. Sub-chunks with an odd size are
padded with one byte. Byte 0 of each sub-chunk is the version of its structure.

| Sub-chunk | Size     | Content                                 |
|-----------|----------|-----------------------------------------|
| `prg `    | 9 - 11   | Program                                 |
| `midi`    | 6        | Byte 1: polyphony *(?)*, others unknown |
| `mods`    | 129, 193 | Modulation sources and destinations     |
| `tune`    | 17       | Tuning, 0 in all files                  |
| `pich`    | 10       | Byte 1, 2: pitch-bend up and down       |
| `kgrp`    | 490      | One for each keygroup, up to 128        |

The S5000/S6000 chunks of the same file do not contain all settings:

* Only the first 99 keygroups are present and the level of the keygroups is missing.
* Filter types which the S5000/S6000 does not have are replaced by 2-POLE LP, e.g. OFF, 4-POLE LP+
  and TRIPLE.
* There is only one modulation matrix and only 2 LFOs for the whole program.
* The modulation amounts are multiplied with 1.5 and can overflow: 100 becomes -106.

#### prg - Program

| Offset      | Parameter                                  |
|-------------|--------------------------------------------|
| 0x01        | MIDI program number                        |
| 0x02        | Number of keygroups, 128 for drum programs |
| 0x03        | Type: 0 = keygroup, 1 = drum               |
| 0x07 - 0x08 | Level in 0.1 dB                            |

#### mods - Modulation matrix

Version 1 contains 64 sources followed by 64 destinations. Version 2 has 64 additional unknown
values in between. Slot *n* uses the depth *n* (-100 - 100) in `kmod` of each keygroup.

| Value | Source      | Value | Source        | Value | Source     |
|-------|-------------|-------|---------------|-------|------------|
| 0     | none        | 5     | VELOCITY      | 10    | LFO2       |
| 1     | MODWHEEL    | 6     | BIPOLAR VEL.  | 11    | AMP ENV    |
| 2     | BEND UP     | 7     | OFF VELOCITY  | 12    | FILT ENV   |
| 3     | BEND DOWN   | 8     | KEYBOARD      | 13    | AUX ENV    |
| 4     | AFT'TOUCH   | 9     | LFO1          | 14    | MIDI CTRL  |

15 - 22 are the Q-LINKS 1 - 8. 23 - 36 are a second set of sources with the same names: MODWHEEL,
BEND UP, BEND DOWN, Q-LINK 1 - 8, LFO1, LFO2 and MIDI CTRL. They probably match the sources dMODWHEEL
etc. of the S5000/S6000 *(?)*.

| Value   | Destination                                | Value   | Destination                              |
|---------|--------------------------------------------|---------|------------------------------------------|
| 0       | none                                       | 15      | RESONANCE                                |
| 1       | AMPLITUDE                                  | 16 - 21 | TF CUTOFF 1, TF RES 1 ... TF RES 3       |
| 2       | PAN                                        | 22 - 24 | AMP ENV attack, decay, release           |
| 3       | PITCH                                      | 25 - 27 | FILT ENV R1, R2, R4                      |
| 4 - 8   | LFO1 rate, depth, delay, phase, offset     | 28 - 30 | AUX ENV R1, R2, R4                       |
| 9 - 13  | LFO2 rate, depth, delay, phase, offset     | 31      | ZONE SELECT / CROSSFADE                  |
| 14      | CUTOFF                                     | 32 - 51 | ZONE 1 - 4 level, pan, pitch, start, filter |

Matching amounts of the S5000/S6000:

| Modulation                                  | S5000/S6000                       |
|---------------------------------------------|-----------------------------------|
| BIPOLAR VELOCITY to AMPLITUDE               | Velocity Sensitivity = 1.5 x      |
| BIPOLAR VELOCITY to CUTOFF, LFO1 to PITCH   | 1.5 x                             |
| MODWHEEL to LFO1 depth                      | LFO 1 Modwheel, identical         |
| FILT ENV to CUTOFF                          | Filt Env Depth, identical         |
| KEYBOARD to CUTOFF                          | Keyboard Track, identical         |
| VELOCITY to AMP ENV attack                  | Velo->Attack, **inverted sign**   |
| KEYBOARD to AMP ENV decay                   | Keyscale, identical               |

BIPOLAR VELOCITY lowers the destination below the middle velocity and raises it above it, therefore
the stored cutoff is the one at the middle velocity (64). The range of the source is -1 - 1. A depth
of 1 moves the cutoff by one step, see [Filter scales](#filter-scales).

#### kgrp - Keygroup

Contains `kloc` (19 bytes), `kmod` (65), 2 x `lfo ` (15), 3 x `env ` (12, amplitude, filter,
auxiliary), 4 x `filt` (4) and 4 x `zone` (49).

| Chunk  | Offset      | Parameter                                                                |
|--------|-------------|--------------------------------------------------------------------------|
| `kloc` | 0x02 - 0x03 | Tuning in cents                                                          |
|        | 0x06, 0x07  | Low key, high key                                                        |
|        | 0x08        | Mute group: 0 = OFF, 1 - 64                                              |
|        | 0x09        | Effects: 0 = OFF, 1 = A, 2 = B, 3 = C, 4 = D, 5 = AB, 6 = CD, 7 = MULTI  |
|        | 0x0A - 0x0B | Effects send level in 0.1 dB                                             |
|        | 0x0C - 0x0D | Level in 0.1 dB, -600 - 60                                               |
|        | 0x11        | Polyphony, 1 - 64                                                        |
|        | 0x12        | Zone crossfade: 0 = OFF, 1 = velocity, 2 = real time                     |
| `kmod` | 0x01 - 0x40 | Depths of the modulation slots, -100 - 100                               |
| `lfo ` | 0x01        | Rate, see below                                                          |
|        | 0x02, 0x03  | Delay, depth, identical with the S5000/S6000                             |
|        | 0x04        | 0 = triangle, 1 = sine, 2 = square, 3 = saw, 4 = saw down, 5 = random, 6 - 8 = user 1 - 3 |
|        | 0x0C, 0x0D  | Retrigger, MIDI sync                                                     |
| `env ` | 0x01 - 0x03 | Amplitude and filter: attack, decay, release. Auxiliary: rate 1 - 3      |
|        | 0x04        | Auxiliary: rate 4                                                        |
|        | 0x05 - 0x08 | Level 1 - 4, level 2 is the sustain of the amplitude and filter envelope |
| `filt` | 0x01        | Filter type, see below. The chunks 2 - 4 are the 3 filters of TRIPLE     |
|        | 0x02, 0x03  | Cutoff (0 - 100), resonance (0 - 64)                                     |
| `zone` | 0x01 - 0x20 | Sample name, ASCII, padded with 0x00, empty = unused zone                |
|        | 0x21, 0x22  | Low velocity, high velocity                                              |
|        | 0x23, 0x24  | Filter offset, pan (-50 - 50)                                            |
|        | 0x25        | 0 = AS SAMPLE, 1 = ONE SHOT, 2 = NO LOOP, 3 = LOOP                       |
|        | 0x26 - 0x27 | Tuning in cents                                                          |
|        | 0x28 - 0x29 | Velocity->Start                                                          |
|        | 0x2D - 0x2E | Level in 0.1 dB                                                          |
|        | 0x30        | Pitch: 0 = CONST, 1 = TRACK                                              |

| Value | Filter type | Value | Filter type | Value | Filter type | Value | Filter type |
|-------|-------------|-------|-------------|-------|-------------|-------|-------------|
| 0     | OFF         | 9     | 4-POLE BP+  | 18    | LO<>HI      | 27    | PEAK 2      |
| 1     | 2-POLE LP   | 10    | 6-POLE BP   | 19    | LO<>BAND    | 28    | PEAK 3      |
| 2     | 2-POLE LP+  | 11    | 1-POLE HP   | 20    | BAND<>HI    | 29    | WIDE PEAK   |
| 3     | 4-POLE LP   | 12    | 1-POLE HP+  | 21    | NOTCH 1     | 30    | BI-PEAK     |
| 4     | 4-POLE LP+  | 13    | 2-POLE HP   | 22    | NOTCH 2     | 31    | PHASER 1    |
| 5     | 6-POLE LP   | 14    | 2-POLE HP+  | 23    | NOTCH 3     | 32    | PHASER 2    |
| 6     | 2-POLE BP   | 15    | 4-POLE HP   | 24    | WIDE NOTCH  | 33    | BI-PHASE    |
| 7     | 2-POLE BP+  | 16    | 4-POLE HP+  | 25    | BI-NOTCH    | 34    | VOWELISER   |
| 8     | 4-POLE BP   | 17    | 6-POLE HP   | 26    | PEAK 1      | 35    | TRIPLE      |

The 3 filters of TRIPLE have their own types: 0 = OFF, 1 = 2-POLE LP, 2 = 1-POLE BP, 3 = 1-POLE HP,
4 = 2-POLE HP, 5 = NOTCH 1, 6 = EQ, 7 = EQ+.

The play mode of the zones has other values than in the SysEx specification (*Set Zone Playback*),
which uses the ones of the S5000/S6000.

The rate of the LFOs is converted to the S5000/S6000 as follows:

| z48         | 0 | 6  | 10 | 20 | 37 | 44 | 49 | 51 | 54 | 56, 58 | 100 |
|-------------|---|----|----|----|----|----|----|----|----|--------|-----|
| S5000/S6000 | 6 | 15 | 19 | 26 | 35 | 38 | 40 | 41 | 42 | 43     | 57  |

The amplitude envelope has its own scales. The values of the filter and auxiliary envelopes are
identical. The operating system contains a table with 101 values for each scale, here are some of
them:

| S5000/S6000        | 0 | 10 | 20 | 30 | 40 | 50 | 60 | 70 | 80  | 90  | 100 |
|--------------------|---|----|----|----|----|----|----|----|-----|-----|-----|
| z48 attack         | 0 | 3  | 4  | 5  | 8  | 16 | 29 | 48 | 69  | 89  | 100 |
| z48 decay, release | 0 | 3  | 5  | 13 | 27 | 47 | 69 | 88 | 100 | 100 | 100 |
| z48 sustain        | 0 | 16 | 26 | 32 | 42 | 51 | 58 | 67 | 75  | 87  | 100 |

Some files which were created from a S5000/S6000 program contain the values of the S5000/S6000 in
the `z48 ` chunk as well. There is no known way to detect them, therefore readers should use the
amplitude envelope of the S5000/S6000 chunks if the keygroup is present there.

### mpc - MPC4000 pads

*(obs.)* Only present in drum programs of the MPC4000. Contains one sub-chunk `pada` (98 bytes):
the version (1), the number of pads (96) and the MIDI note of each pad (banks A - F).

## AKM - Multi (.akm)

RIFF form type `AMUL`. Like programs, the RIFF size is 0 in files written by the S5000/S6000
and the real size in files written by the Z4/Z8. A multi references its programs by name; the
AKP files must be in the same folder. Additions which were verified by loading test files on a
Z8 and saving them again are marked with *(Z8)*.

| Chunk  | Size | Version | Content                                                    |
|--------|------|---------|------------------------------------------------------------|
| `z48 ` | var. | –       | Z4/Z8 only: Z-native multi, see [z48](#z48---z4z8-multi)   |
| `mpc ` | 114  | –       | Found in 1 Z8 file, not decoded                            |
| `mver` | 4    | 1       | Always `01 20 xx 00`; xx = 0 - 28, not the number of parts |
| `fx  ` | 530  | 2       | Effects, not decoded                                       |
| `part` | 48   | 3       | Part, always 32                                            |

Order S6000: `fx  `, 32 x `part`, `mver`. Order Z8: `z48 `, (`mpc `), `mver`, `fx  `, 32 x `part`.
`mver` does not identify model or OS: S6000 and Z8 files contain the same `01 20`. The model is
detected by the presence of the `z48 ` chunk.

When writing (`AkmFile`), generation 3 is written in the chunk order of the Z8 including the
`z48 ` chunk. If a read file has no `z48 ` chunk, it is created from the S5000/S6000 parts (tune
= transpose x 100 + fine tune, level and send level converted with the formula in
[Part level](#part-level), effects channels FX1, FX2, RV3, RV4 mapped to A, B, C, D, priority
NORMAL). Generations 1 and 2 are written in the chunk order of the S6000 without the `z48 ` and
`mpc ` chunks. Since no AKM files of generation 1 and 2 are known, all chunks are written in the
same versions. New files contain the `fx  ` chunk of the factory multi *GM PERC KIT1* (S6000) and
the `z48 ` effects of a multi created on the Z8.

*(obs.)* The `fx  ` chunk consists of 14 header bytes, 4 blocks of 128 bytes (most likely the
effect channels FX1, FX2, RV3 and RV4) and 4 trailing bytes. The Z8 writes 0 into the 4 blocks *(Z8)*.

### part - Part (48 bytes)

The Z4/Z8 writes its settings into this chunk as well (as far as the S5000/S6000 knows the
parameter), except for the effects settings and the priority which are only stored in the
`z48 ` chunk.

| Offset      | Parameter           | Range                                           | Default         |
|-------------|---------------------|-------------------------------------------------|-----------------|
| 0x00        | Chunk version       | 3                                               | 3               |
| 0x01        | Program name length | 0 - 32, 0 = unused part                         | 0               |
| 0x02 - 0x21 | Program name        | ASCII, padded with 0x00                         | 0               |
| 0x22        | MIDI channel        | 0 - 31 = 1A - 16A, 1B - 16B                     | index of part   |
| 0x23        | Transpose *(Z8)*    | -36 - 36 semitones                              | 0               |
| 0x24        | Low Key             | 0 - 127                                         | 21              |
| 0x25        | High Key            | 0 - 127                                         | 127             |
| 0x26        | Level               | 0 - 101, see [Part level](#part-level)          | 100             |
| 0x27        | Pan *(Z8)*          | -50 - 50 = L50 - R50                            | 0               |
| 0x28        | –                   | *(obs.)* 0, no visible effect *(Z8)*            | 0               |
| 0x29        | Fine Tune *(Z8)*    | -50 - 50 cents                                  | 0               |
| 0x2A        | Effects Channel     | 0 = OFF, 1 = FX1, 2 = FX2, 3 = RV3, 4 = RV4     | 0               |
| 0x2B        | Effects Send Level  | 0 - 100                                         | 0               |
| 0x2C        | Output *(Z8)*       | see [Part output](#part-output)                 | 0               |
| 0x2D        | –                   | *(obs.)* 0, no visible effect *(Z8)*            | 0               |
| 0x2E        | Mute *(Z8)*         | 0 = OFF, 1 = ON                                 | 0               |
| 0x2F        | –                   | *(obs.)* garbage, see below                     | 0               |

* The Z8 shows transpose and fine tune combined as *Tune* (e.g. `+02.01`).
* The effects channel and send level could not be verified on the Z8 since it has a different
  effects architecture and always writes 0. They correspond to *Override FX* and *FX Send
  Level* of the keygroup and the factory S6000 multis contain plausible values (e.g. pianos
  with RV3 and a send level of 30 - 35, a drum kit with OFF).
* Solo is not stored *(Z8)*.
* 0x2F contains the same random value (e.g. 0, 40, 111, 255) in all 32 parts of an S6000 file,
  most likely uninitialized memory.
* The *No.* shown for a part on the Z8 is the MIDI program number of the referenced program,
  which is stored in the `prg ` chunk of the AKP file and not in the multi *(Z8)*.

#### Part level

The level is roughly a linear gain factor with 100 = 0dB (dB = 20 x log10(value / 100)). When
loading a S5000/S6000 multi, the Z8 shows the level 100 as 0dB *(Z8)*. But when saving, it
converts its part level (in dB) as follows *(Z8)*:

| Z8 level | -60 dB | -50 dB | -40 dB | -30 dB | -20 dB | -10 dB | -1 dB | 0 dB | +6 dB |
|----------|--------|--------|--------|--------|--------|--------|-------|------|-------|
| Value    | 0      | 0      | 1      | 3      | 10     | 30     | 84    | 91   | 101   |

#### Part output

Verified on a Z8 with 8 outputs *(Z8)*. The values 5 - 7 and above 17 show L-R on the Z8; on
an S6000 (or an S5000 with output expander) they might be used for the additional outputs.

| Value   | Output                     |
|---------|----------------------------|
| 0       | L-R                        |
| 1 - 4   | stereo pairs 1-2 ... 7-8   |
| 5 - 7   | unused                     |
| 8, 9    | L, R                       |
| 10 - 17 | mono outputs 1 - 8         |

### z48 - Z4/Z8 multi

Contains the Z-native multi as nested chunks. Sub-chunks with an odd size are padded with one
byte.

| Sub-chunk | Size | Content                                                               |
|-----------|------|-----------------------------------------------------------------------|
| `mult`    | 3    | Version (1), – (0), number of parts (32)                              |
| `qlnk`    | 65   | Version (1), 8 Q-Links with 8 bytes each (*obs.* contain -100 / 100)  |
| `mflt`    | 409  | Version (1), MIDI filter                                              |
| `fx  `    | 360  | Effects, nested `mhdr`, `chdn`, `modu`, `chpr`, `fxda`; not decoded   |
| `part`    | 49   | Part, one per part (32)                                               |

#### part - Z4/Z8 part (49 bytes)

All parameters verified on a Z8. Multi-byte values are signed 16 bit, little-endian.

| Offset      | Parameter          | Range                                                  | Default       |
|-------------|--------------------|--------------------------------------------------------|---------------|
| 0x00        | Chunk version      | 1                                                      | 1             |
| 0x01 - 0x20 | Program name       | ASCII, padded with 0x00, empty = unused part           | 0             |
| 0x21 - 0x22 | Tune               | cents (-3600 - 3600), e.g. 201 = `+02.01`              | 0             |
| 0x23        | –                  | *(obs.)* 0                                             | 0             |
| 0x24        | MIDI channel       | 0 - 31 = 1A - 16A, 1B - 16B                            | index of part |
| 0x25 - 0x26 | Level              | 10 x dB, -600 - 60 (-60.0 - +6.0 dB)                   | 0             |
| 0x27        | Pan                | -50 - 50 = L50 - R50                                   | 0             |
| 0x28        | Output             | 0 = L-R, 1 - 4 = 1-2 ... 7-8, 5 - 14 = L, R, 1 - 8     | 0             |
| 0x29        | Effects            | 0 = OFF, 1 = A, 2 = B, 3 = C, 4 = D, 5 = AB, 6 = CD    | 0             |
| 0x2A - 0x2B | Effects Send Level | 10 x dB, -400 - 60 (-40.0 - +6.0 dB)                   | -400          |
| 0x2C        | Low Key            | 0 - 127                                                | 21            |
| 0x2D        | High Key           | 0 - 127                                                | 127           |
| 0x2E        | Priority           | 1 = NORMAL, 2 = HIGH, 3 = HOLD                         | 1             |
| 0x2F        | –                  | *(obs.)* 0                                             | 0             |
| 0x30        | Mute               | 0 = OFF, 1 = ON                                        | 0             |

The output values 1 - 4 are verified (3 = 5-6), the mono outputs are taken from the Z4/Z8
SysEx specification (*Set Part Output*). Note that the numbering differs from the S5000/S6000
part. The priority values differ from the SysEx specification (0 = HOLD, 1 = HIGH, 2 = NORM,
3 = LOW).
