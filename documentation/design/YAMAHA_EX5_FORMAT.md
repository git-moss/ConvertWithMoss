# Yamaha EX5/EX5R/EX7 file and disk format

The EX5 (1998), its rack version EX5R and the smaller EX7 are synthesizers with a sampler. All numbers in the files are big-endian, the ones of the FAT file system are little-endian. The offsets of files and disks are hexadecimal, offsets in records are decimal. All other numbers are decimal if they do not start with 0x. Bit 0 is the lowest bit.

## Files

Each file starts with a header of 128 bytes: a 16 character ID, e.g. `SY1200SPA  V1.00`, followed by
zeros (the header of the waves uses the last byte, see below).

| Ending | ID | Content |
| ------ | -- | ------- |
| S1M | `SY1200SPA` | waves (key banks) and samples |
| S1V | `SY1200VCA` | 256 voices |
| S1Y | `SY1200SYT` | system settings, 128 performances and 256 voices |
| S1A | `SY1200ALL` | all data of the memory, see below |
| S1P | `SY1200PTN` | patterns |
| S1S | `SY1200SNG` | songs |
| S1R | `SY1200ARP` | arpeggios |

The names of the levels are confusing: a *sample* is the audio, a *wave* maps samples to key and
velocity ranges, an *element* of a voice plays one wave with envelopes, filters and LFOs. The elements
of a drum voice play a sample directly.

An S1A file has its own header (128 bytes), followed by complete files including their headers:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 0x80 | header `SY1200ALL` |
| 80 | 0x73780 | S1Y |
| 73800 | 0x380 | key map: header (128), 128 entries of 6 bytes |
| 73B80 | | S1M |
| | | sequencer data, starts with `SY1200SEQ` |

## Waves and samples (S1M)

There is space for 1024 waves, 1024 layers and 1024 samples. All tables have a fixed size:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 16 | `SY1200SPA  V1.00` |
| 7F | 1 | required memory: bits 2-5 DRAM (0x04 4M, 0x08 8M, 0x10 16M, 0x20 32M), bits 6-7 flash (0x40 4M, 0x80 8M) |
| 80 | 4 | used size of the wave block |
| 84 | 2 | number of layers of all waves (can be too high, use the ones of the waves) |
| 86 | 1024 x 4 | offset of each wave in bytes from the start of the wave block, 0xFFFFFFFF = no wave |
| 1086 | 0x7800 | wave block: the waves, one after the other; the rest can contain remains of deleted waves |
| 8886 | 1024 x 30 | sample headers |
| 10086 | 1024 x 4 | size of the audio of each sample in bytes, 0 = not used |
| 11086 | | audio of all samples without gaps, in the order of the size table |

The file is padded to a multiple of 128 bytes.

### Wave (12 bytes + layers)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 8 | name |
| 8 | 1 | always 0 |
| 9 | 1 | number of layers |
| 10 | 1 | always 0 |
| 11 | 1 | category |
| 12 | 18 each | layers |

### Layer (18 bytes)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 2 | bits 0-13: number of the sample header, bits 14-15: bank (0 ROM, 1 DRAM, 2 flash) |
| 2 | 1 | attenuation in steps of 0.376 dB (6.02 / 16), 0 = full volume (the usual value) |
| 3 | 1 | alternate group |
| 4, 5 | 1 | lowest and highest key |
| 6, 7 | 1 | lowest and highest velocity |
| 8 | 1 | bits 0-6: panning (0 left, 64 center, 127 right), bit 7: fixed pitch |
| 9 | 1 | coarse tuning in semitones, 64 = 0 |
| 10 | 1 | fine tuning in 1/128 semitones, 64 = 0 |
| 11 | 1 | play mode, see below |
| 12 | 2 | offset of the start (signed) |
| 14 | 2 | offset of the attack length (signed) |
| 16 | 2 | offset of the loop length (signed) |

The sample is played at its original speed if key - original key + coarse + fine = 0, e.g. a sample with
the original key 60 and a coarse tuning of 24 has its original pitch at the key 36. All samples have a
sample rate of 44.1 kHz, others are compensated with the tuning.

The upper 4 bits of the play mode are flags: bit 4: use the bits 5 and 6 of the layer instead of the
ones of the sample, bit 5: reverse, bit 6: no loop, bit 7: play from the loop to the end of the sample
when the key is released (it is always used). 0x10 is a loop, 0x50 no loop and 0x30 reverse. Without bit
4 (0x00, 0x20, 0x40) the sample header decides: e.g. in a stereo pair the left layer has 0x00 and the
right one 0x20. Bit 5 must therefore not be read as reverse on its own. If bit 4 is set in the play mode
of the element, its flags are used instead of the ones of the layer.

The device plays only the first 2 layers which match the key and the velocity. Some files contain
waves which only collect the samples of a drum kit, all of their layers have the full key range.

A layer can refer to a sample header which is not used (number of the audio is 0xFFFF), such a layer
must be ignored.

A stereo sound consists of two layers of the same wave with the same ranges, which are panned to 0 and
127. The names of the samples often but not always end with `-L` and `-R`. Awave Studio also knows pairs
of mono waves, this was not found in the files.

Layers which refer to the ROM (bank 0) play the factory samples of the device, whose audio is not in the
file.

### Sample header (30 bytes)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 8 | name (`NewSampl` = default) |
| 8 | 1 | category |
| 9 | 4 | bits 30-31: format of the audio, bits 27-29: scaling, bits 25-26: compression mode, bits 0-24: address in the memory of the device (not needed) |
| 13 | 1 | bits 0-5: fraction of the loop, bit 6: no loop, bit 7: port |
| 14 | 3 | number of frames before the loop start |
| 17 | 1 | bits 0-6: fine tuning of the loop (signed, 1/1024 octave), bit 7: reverse |
| 18 | 3 | loop length in frames, 0 = no loop |
| 21 | 1 | original key (MIDI note) |
| 22 | 3 | start length, mostly 0; meaning unknown |
| 25 | 3 | number of frames after the end of the loop |
| 28 | 2 | number of the audio (index of the size table), 0xFFFF = header is not used |

The layers and the drum elements refer to the number of the sample header, not to the number of the
audio. Both are identical in most but not in all files.

The bytes 9 to 20 are the contents of the registers of the sound chip. The loop starts at the value
of 14 and ends (exclusive) after the loop length. The exact loop length is shortened by the fraction /
64 frames, which matters for very short loops. Without a loop, the value of 14 is the length of the
sample.

### Audio

A sample is always mono and has 44.1 kHz. The format is stored for each sample, one file can contain
several of them.

| Format | Content |
| ------ | ------- |
| 0 | 16-bit signed, big-endian |
| 1 | 12-bit signed, packed |
| 2 | 8-bit signed (two's complement) |
| 3 | 8-bit compressed |

There can be up to 6 unused frames at the end of the formats 1 to 3, the length is the sum of the values
at 14, 18 and 25.

The 12-bit format stores 4 frames in 6 bytes b0 - b5:

```
frame 0 = (b0 & 0x0F) << 8 | b1
frame 1 = b3 << 4 | b0 >> 4
frame 2 = (b5 & 0x0F) << 8 | b2
frame 3 = b4 << 4 | b5 >> 4
```

The compressed format stores the change of the difference between two frames (delta) in one byte. It is
expanded with a table: e = bits 5-6, base = 0, 0x20, 0x60, 0xE0 for e = 0-3, value = ((byte & 0x1F) <<
e) + base; it is negative if bit 7 is set (0x80 = 0x88). With s = scaling and all variables starting at
0:

```
old       = sample >> s
sample    = (old + delta + table[byte]) << s, limited to -0x8000 ... (0x7FFF >> s) << s
y         = k * ((sample >> s) - old) + rest
delta     = y >> n                (arithmetic shift)
rest      = y & (2^n - 1), minus 2^n if it is not 0
```

The compression mode selects k / 2^n: 0 = 7/8, 1 = 3/4, 2 = 1/2, 3 = 0 (delta and rest are always 0).
The result has 16 bits. This was checked with 195 samples: the frames at the end of the loops match the
ones at the start.

## Voices (S1V)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 0x80 | header `SY1200VCA` |
| 80 | 1024 x 2 | element map: voice which uses the element, number of the element in the voice (0x80 = not used) |
| 880 | 256 x 236 | common parameters of the voices |
| F480 | 1024 x 132 | elements |
| 30480 | | end of the file |

A normal voice has up to 4 elements, a drum voice one for each sound. To find the elements of a voice,
the element map must be searched for its number. The elements of a drum voice whose number is not lower
than the number of elements of the voice (byte 14) and the inactive elements of a normal voice are
remains and must be ignored.

An S1Y file contains the same three tables, starting with the element map, at 4332C: after the header
(128 bytes), the system settings (172 bytes, the welcome message at offset 4 with 40 characters) and the
performances (128 x 2148 bytes). It ends with 84 bytes of padding.

### Common parameters (236 bytes)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 12 | name |
| 12 | 1 | category |
| 13 | 1 | volume |
| 14 | 1 | normal voice: bits 0-3: element 1-4 is active; drum voice: number of elements |
| 15, 16 | 1 | velocity sensitivity: depth and offset |
| 17, 18 | 1 | send level of reverb and chorus |
| 19 | 19 | reverb |
| 39 | 20 | chorus |
| 59 | 1 | bits 0-2: type of the voice, bits 3-4: routing of the insert effects |
| 60 | 16 | insert effect 1 |
| 76 | 1 | panning of the FDSP effect |
| 77 | 33 | insert effect 2 |
| 110 | 1 | tempo control |
| 113, 114 | 1 | send level of the insert effects to reverb and chorus |
| 115 | 21 | FDSP effect |
| 136 | 1 | bit 0: portamento, bit 1: portamento mode, bit 3: AN mono/poly, bit 4: 0 = mono, 1 = poly (derived from the names of the voices), bit 5: AN priority, bit 6: single/multi |
| 137 | 1 | portamento time |
| 138 | 13 x 2 | the active controller sets (one bit for each) of: pitch bend, modulation wheel, aftertouch, modulation wheel 2, foot, breath, ribbon controller, knobs 1-6 |
| 164 | 16 | depth of the 16 controller sets |
| 180 | 16 | destination of the 16 controller sets |
| 196 | 16 | elements of the 16 controller sets |
| 212, 213 | 1 | pitch bend range up and down in semitones, 64 = 0 (66 and 62 = +/- 2) |
| 214 | 6 x 3 | scenes |
| 232 | 4 | arpeggio: type, lowest key, highest key, tempo |

Types: 0 AWM, 1 VL, 2 FDSP, 3 AN (poly), 4 AN (layer), 5 AN + FDSP, 6 drum.

### Element (132 bytes)

The column *Range* contains the raw values. The table of the bulk dump and the one of
the single parameters were combined by their order.

| Offset | Range | Content |
| ------ | ----- | ------- |
| 0 | | type: 0x00 AWM preset, 0x40 AWM RAM, 0x80 AWM flash, 0x01 VL, 0x02 AN, 0x03 drum preset, 0x23 drum RAM, 0x43 drum flash |
| 1 | 0-127 | volume, see *Laws* |
| 2 | | number of the wave (2 bytes), **drum: number of the sample header** |
| 4 | | bits 0-6: panning (1 left, 64 center, 127 right; 0 = panning by the key, see 5), bit 7: random panning (with the panning as the depth). The panning of the layer is added |
| 5 | | bits 0-3: panning scaling (drum: output), bits 4-7: play mode, the same flags as in a layer (0x80 is the default) |
| 6, 7 | 0-127 | fine and coarse tuning, 64 = 0 (units as in the layer) |
| 8 | 53-203 | detune, 128 = 0 |
| 9, 10 | 0-127 | lowest and highest key |
| 11 | 0-127 | key cross-fade |
| 12, 13 | 0-127 | lowest and highest velocity |
| 14 | 0-127 | velocity cross-fade |
| 15 | 0-127 | lowest expression |

A drum element uses 9 for the key (it plays only on this key), 10 for the note-off (1 = the release of
the key is received, 0 = it is ignored; derived from the files: the drum loops use 1) and 11 for the key
assign mode.

The rest depends on the type of the element. Only AWM and drum elements play samples, the elements VL
(physical modelling) and AN (virtual analog) cannot be converted. The parameters of an AWM element are:

| Offset | Range | Content |
| ------ | ----- | ------- |
| 16 | 0-127 | delay |
| 17 | | LFO 1: bits 0-5: speed, bits 6-7: wave (0 saw, 1 triangle, 2 square, 3 sample and hold) |
| 18 | 0-255 | LFO 1: pitch depth, see *Laws* |
| 19 | | LFO 1: bits 0-6: amplitude depth, bit 7: invert the pitch modulation |
| 20 | | LFO 1: bits 0-6: cutoff depth, bit 7: invert the cutoff modulation |
| 21 | | LFO 1: bits 0-6: delay, bit 7: key sync |
| 22 | 0-255 | LFO 1: fade-in time |
| 23 | | LFO 1 speed: bits 0-3: velocity sensitivity, bits 4-7: random |
| 24 | 0-63 | LFO 2: speed |
| 25 | | LFO 2: bits 0-2: wave, bits 3-4: phase |
| 26, 27 | 0-127 | LFO 2: destination, depth |
| 28 | | LFO 2: bits 0-6: delay, bit 7: key sync |
| 29 | 0-255 | LFO 2: fade-in time |
| 30 | | bits 0-2: pitch key scaling, bits 3-7: micro tuning table |
| 31 | 0-127 | center key of the pitch key scaling |
| 32-37 | 0-255 | pitch envelope levels (128 = 0): hold, attack, decay 1, decay 2, release 1, release 2 |
| 38 | 0-127 | pitch envelope: depth, 64 = 100% |
| 39-44 | 0-127 | pitch envelope times: hold, attack, decay 1, decay 2, release 1, release 2 |
| 45 | | pitch envelope: bits 0-3: key scaling of the times, bits 4-5: loop segment |
| 46 | | pitch envelope: bits 0-3: velocity to hold time, bits 4-7: random pitch |
| 47 | | pitch envelope: bits 0-3: velocity to the other times, bits 4-7: velocity to attack time |
| 48 | 0-14 | pitch envelope: velocity to levels |
| 49 | 0-255 | amplitude envelope: hold level = level at the start |
| 50 | | amplitude envelope: bits 0-6: attack time, bit 7: hold mode (the time is a hold time at full volume, the hold level is 0) |
| 51, 52 | 0-127, 0-255 | amplitude envelope: decay 1 time and level |
| 53, 54 | 0-127, 0-255 | amplitude envelope: decay 2 time and level |
| 55, 56 | 0-127, 0-255 | amplitude envelope: decay 3 time and level (the sustain level) |
| 57 | | amplitude envelope: bits 0-6: release 1 time, bit 7: release 1 is active |
| 58 | 0-255 | amplitude envelope: release 1 level |
| 59 | 0-127 | amplitude envelope: release 2 time |
| 60-63 | 0-127 | level scaling: 4 break points (keys) |
| 64-67 | 0-255 | level scaling: 4 offsets |
| 68 | 0-127 | key scaling of the level |
| 69 | 0-127 | velocity to level |
| 70 | | bits 4-7: velocity to decay level |
| 71 | | amplitude envelope: bits 0-3: velocity to attack time, bits 4-7: key scaling of the times |
| 72 | | amplitude envelope: bits 0-3: velocity to the other times, bits 4-7: velocity to decay 1 time |
| 73 | | bits 0-4: resonance of the filters, bit 6: filters 1 and 2 are parallel instead of serial |
| 74-79 | | filter envelope levels (128 = 0): hold, attack, decay 1, decay 2, release 1, release 2 |
| 80-85 | 0-127 | filter envelope times: hold, attack, decay 1, decay 2, release 1, release 2 |
| 86 | | filter envelope: bits 0-3: key scaling of the times, bits 4-5: loop segment |
| 87 | | bits 0-3: velocity to hold time, bits 4-7: velocity to resonance |
| 88 | | filter envelope: bits 0-3: velocity to the other times, bits 4-7: velocity to attack time |
| 89-103 | | filter 1, see below |
| 104-118 | | filter 2, see below |
| 119 | 0-8 | static filter: type |
| 120, 121 | 0-255, 0-127 | static filter: frequency 1, gain 1 |
| 122 | 0-31 | static filter: resonance or bandwidth |
| 123, 124 | | static filter: velocity sensitivity and random of frequency 1, gain 1 and resonance |
| 125, 126 | 0-255, 0-127 | static filter: frequency 2, gain 2 |
| 128 | | static filter: velocity sensitivity of frequency 2 and gain 2 |
| 129, 130 | 0-127 | static filter: key scaling, input gain |
| 131 | | bits 0-1: insert effect, bit 5: FDSP effect |

Filter 1 and 2 (15 bytes, offsets relative to their start):

| Offset | Range | Content |
| ------ | ----- | ------- |
| 0 | | bits 0-3: type (see below), bit 4: envelope on, bit 5: LFO on, bit 6: resonance on |
| 1 | 0-255 | cutoff |
| 2 | 0-255 | attenuation in steps of 0.376 dB: serial: filter 1 = unfiltered signal, filter 2 = output of the filters; parallel: of each filter |
| 3-6 | 0-127 | cutoff scaling: 4 break points (keys) |
| 7-10 | 0-255 | cutoff scaling: 4 offsets, 128 = 0, in steps of the cutoff |
| 11 | 0-127 | key scaling of the cutoff, 64 = 0, 127 = 100% |
| 12 | | bits 0-3: velocity to cutoff, bits 4-7: velocity to gain |
| 13 | | bits 0-3: velocity to envelope level, bits 4-7: random cutoff |
| 14 | 0-127 | depth of the envelope, 64 = 0 |

The velocity sensitivities and key scalings which use 4 bits have the range 0-14, 7 is the center (no
effect).

The levels of the amplitude envelope are attenuations: 0 is full volume, 255 silence. The envelope
starts at the hold level (default 255), the attack goes to full volume, decay 1-3 to their levels
(default 0). If bit 7 of 57 is set, the release goes to the release 1 level (58) with the release 1 time
and then to silence with the release 2 time. Otherwise it goes directly to silence with the **release 2
time (59)**, the values of release 1 are ignored.

A drum element has the same parameters except for: 24-31 not used, 62/63 offset of the sample start,
64/65 offset of the loop length, 67 alternate group, 107 reverb send and 108 chorus send (which replace
break points and offsets of the scalings).

Drum elements do not have a level scaling and the key does not change the times of their envelopes:
the functions which start a drum element set the level scaling (0x2157AA) and the key scaling of the
times (0x213336) to 0. The bytes 8, 45, 68 and 86 as well as the bits 4-7 of 71 are 0 in all 1034 drum
elements of the files, which must not be read as the lowest scaling.

### Filter types

| Filter 1 | Filter 2 | Display | Filter |
| -------- | -------- | ------- | ------ |
| 8 | 0 | LPF24 (D or A) | low-pass, 24 dB per octave: both filters in series with the values of filter 1 |
| 12 | 0 | LPF18 | low-pass, 18 dB per octave |
| 0 | 0-3 | LPF12 | low-pass, 12 dB per octave |
| 4 | 0-3 | LPF6 | low-pass, 6 dB per octave, no resonance |
| 1 | 0-3 | BPF | band-pass |
| 2 | 0-3 | HPF | high-pass, 12 dB per octave |
| 3 | 0-3 | BEF | band-elimination |

Filter 2 has the types 0 low-pass, 1 band-pass, 2 high-pass and 3 band-elimination. Only the types 0-4
are set in the chip, bit 3 marks the fixed combinations. The two LPF24 differ in the resonance: it is on
for both filters or only for the first one. The names were assigned by the values in the voices.

*Thru* is stored as type 8 without resonance and with the attenuations swapped: filter 1 has 32 or less
and filter 2 255, i.e. only the unfiltered signal is audible. The usual values with a filter are 255 and
32 (-12 dB).

## Laws

For comparison: with the same rate the simulated chip needs 19.8 s for the attack and 118.5 s for a decay of 60 dB at rate 0, both halved every 8 steps. The times which were measured with the A4000 are 19.5 s and 122.4 s.

All attenuations (levels of the amplitude envelope, layer, filters) have steps of 6.02 / 16 = 0.376 dB.

### Pitch

The key of the element is calculated first, it selects the layers of the wave as well: center key (31) +
(key - center key) * scaling + coarse tuning (7) - 64. The scaling (bits 0-2 of 30) is 100, 50, 20, 10,
5 or 0%. The pitch in cent, relative to the original speed of the sample, is the sum of

* (key of the element - original key + coarse tuning of the layer - 64) * 100, or with a fixed pitch
  only (coarse tuning of the layer - 64) * 100
* the fine tunings of the layer and of the element: (value - 64) * 100 / 128
* the detuning (8): it has a table for each key (0x286964 up, 0x286864 down), which is a constant beat
  of about 0.2 Hz for each step: 4.9 cent at the key 36, 1.3 at 60 and 0.33 at 84.

### Times

The decays of the amplitude envelope and all stages of the filter and the pitch envelope use the same
table (0x282EBC). It contains real times: the duration does **not** depend on the distance of the
levels, the firmware calculates the matching speed. The amplitude changes linearly in dB.

```
time = max (0.0029, 0.6168 * 1.0953 ^ (value - 64)) seconds       (exact within 0.4% from 8 on)
```

The attack of the amplitude envelope and the release 2 are different, they set the speed directly
(0x28333C and 0x2832BC). The attack is the time from silence to full volume, it is fast at the start and
gets slower (in dB). For the release the time of 60 dB is given:

| Value | 0 | 8 | 16 | 24 | 32 | 40 | 48 | 56 | 64 | 72 | 80 | 88 | 96 | 104 | 112 | 120 | 127 |
| ----- | - | - | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | --- | --- | --- | --- |
| Decay (s) | 0.0029 | 0.0038 | 0.0078 | 0.016 | 0.034 | 0.069 | 0.144 | 0.298 | 0.617 | 1.28 | 2.64 | 5.48 | 11.3 | 23.5 | 48.6 | 101 | 190 |
| Attack (s) | 0.0029 | 0.0030 | 0.0031 | 0.0036 | 0.0048 | 0.0075 | 0.014 | 0.033 | 0.074 | 0.157 | 0.324 | 0.656 | 1.32 | 2.65 | 5.32 | 10.6 | 19.8 |
| Release 2 (s) | 0.0018 | 0.0045 | 0.011 | 0.029 | 0.069 | 0.206 | 0.371 | 0.617 | 1.06 | 1.65 | 2.47 | 3.70 | 4.94 | 6.58 | 8.46 | 10.8 | 13.2 |

From 72 on the attack is 19.8 * 2 ^ ((value - 127) / 8) seconds (within 8%).

The value is lowered before the lookup (and limited to 0-127) by:

* key scaling: (scaling - 7) * (key - 60) / 8, i.e. higher keys are faster with a positive scaling
* velocity: (sensitivity - 7) * velocity / 16 if it is positive, (7 - sensitivity) * (128 - velocity) /
  16 if it is negative

### Volume

The volume of the element is converted to an attenuation with a table (0x28553C), some values in steps
of 0.376 dB:

| Volume | 0 | 1 | 8 | 16 | 32 | 48 | 64 | 80 | 96 | 100 | 112 | 120 | 125-127 |
| ------ | - | - | - | -- | -- | -- | -- | -- | -- | --- | --- | --- | ------- |
| Attenuation | 255 | 224 | 128 | 95 | 63 | 45 | 31 | 21 | 12 | 11 | 5 | 2 | 0 |

This is about 40 * log10 (volume / 127) dB. Added to it are:

* the attenuation of the layer
* velocity (69), s = value - 64: (127 - velocity) * (s + 1) / 51.2 if s is positive, velocity * -s /
  51.2 if it is negative. With 64 the velocity has no effect.

The level scaling (60-68) changes the volume (before the table) by volume * x / 128 with x = offset -
128 + (key scaling - 64) * (key - 60) / 32. The offset is interpolated between the break points.

The velocity also changes the decay levels (70): level - (sensitivity - 7) * (velocity - 64) * 37 / 256.

### Cutoff and resonance

A step of the cutoff is 1/51 octave: about 224 Hz * 2 ^ (cutoff / 51), within 7%. The calculated values
are:

| Cutoff | 0 | 32 | 64 | 96 | 128 | 160 | 192 | 224 | 255 |
| ------ | - | -- | -- | -- | --- | --- | --- | --- | --- |
| Hz | 224 | 368 | 574 | 842 | 1339 | 2078 | 3201 | 5087 | 7334 |

The chip limits the frequency (incl. all modulations) depending on the resonance (0x284104): to 4246 Hz
with resonance 0, 5411 Hz with 4 or if the resonance is off, 5798 Hz with 8, 6387 Hz with 16 and 6880 Hz
with 31. This is the frequency of the resonance, the -3 dB point of a filter without resonance is about
1.3 times higher. Added to the cutoff are (in octaves):

* velocity (12, bits 0-3): (sensitivity - 7) * velocity * 7 / 5 / 256
* break points: (offset - 128) * 5 / 256
* key scaling: (scaling - 64) * (key - 60) / 3 / 256, i.e. 100% with 127
* envelope: ((level - 128) * 16 + 15) * (depth - 64) / 64 / 256, i.e. up to 8 octaves. The level is
  lowered by the velocity: * (1 - (sensitivity - 7) * 36 * (128 - velocity) / 32768), if the sensitivity
  is negative by * (1 - (7 - sensitivity) * 36 * velocity / 32768).

The chip calculates the cutoff with 11 bits: a = 0x305 + 5 * cutoff, k = ((0x101 + (a & 0xFF)) << (a >>
8)) / 65536, f = 44100 / pi * asin (k / 2).

The Q of the filter is 1 without resonance, otherwise p = resonance + 4, Q = 128 / ((16 - (p & 7)) << (4
- (p >> 3))):

| Resonance | 0 | 4 | 8 | 12 | 16 | 20 | 24 | 28 | 31 |
| --------- | - | - | - | -- | -- | -- | -- | -- | -- |
| Q | 0.67 | 1 | 1.33 | 2 | 2.67 | 4 | 5.33 | 8 | 9.85 |
| dB | -3.5 | 0 | 2.5 | 6 | 8.5 | 12 | 14.5 | 18.1 | 19.9 |

### Pitch envelope

The offset in cent is (level - 128) * 18.75 * depth / 64 (one more step for levels above 128), i.e. +/-
2 octaves with the depth 64 and +/- 4 octaves with 127 (the default).

### LFO 1

* Speed: frequency = 0.1689 Hz * n (n = 44100 / 0x3FC00). Up to 31 n is the speed. The register has
  36-63 for the speeds 32-59 (0x2845D4), 60-63 are identical to 59. Since
  the values 32-35 are skipped, it must be a range switch with n = 8 * (register - 32). This gives a
  continuous course from 5.2 Hz (31) over 5.4 Hz (32) to 41.9 Hz (59).
* Pitch depth: up to 127: +/- 1.17 cent * depth, above: +/- 9.375 cent * (depth - 112), from 239 on +/-
  1191 cent (0x2842C4). It is limited to lower values if the speed is low.
* Amplitude depth: lowers the level by up to 0.752 dB * depth.
* The unit of the cutoff depth was not found. The same chip in the A4000 lowers the cutoff by up to 43
  cent for each step (measured).

LFO 2 is calculated by the firmware and has a destination.

## Disks

Files can be stored on floppy disks (FAT12, 1.44 MB), on removable media and on hard disks. The names
have the format 8.3.

### Hard disks

A hard disk uses FAT16 with a different boot sector, which a generic reader for FAT cannot read. The
device header is in sector 1: the 16 characters `SY1200 V0.0.0   ` at 210. It must be checked before the
tag `YAMAHA_dev3` of the A-series in sector 0, since that can be a remainder of an earlier format.

The boot sector is sector 256 (20000), its fields are little-endian:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0B | 2 | bytes per sector: 512 |
| 0D | 1 | sectors per cluster: a power of 2, up to 64 |
| 0E | 2 | reserved sectors: 2 |
| 10 | 1 | number of FATs: 2 |
| 11 | 2 | number of entries of the root directory |
| 13 | 2 | number of data **clusters** (not of sectors), up to 0xFFFD |
| 15 | 1 | 0xF8 |
| 16 | 2 | sectors per FAT |
| 18, 1A | 2 | sectors per track: 32, heads: 8 |
| 20 | 4 | number of sectors: both FATs and the data |
| 36 | 8 | `FAT16   ` |
| 1FE | 2 | 0x55 0xAA |

The first FAT starts at sector 258, followed by the second one, the root directory and the data with
cluster 2. Only 0xFFFF ends a chain, all other values up to the number of clusters (e.g. 0xFFF8) are
normal clusters. The directories are the ones of DOS.

### Removable media

Removable media has a normal boot sector in sector 0 with the OEM name `YAMAHA??` and `FAT16   `. There
are two differences to other FAT16 disks: only 0xFFFF ends a chain and there can be 65525 clusters,
which a strict reader takes for FAT32. An image can be one sector shorter than its boot sector says.

## Conversion

*Ex5Detector* reads the files S1M, S1V, S1Y and S1A, *Ex5Creator* writes a pair of S1M and S1V, see
*README-FORMATS.md*. Notes on reading:

* An S1V or S1Y file does not contain samples, they are in an S1M file, usually with the same or a
  similar name in the same folder. A wave which does not exist must be expected: many voice files
  contain remains of other banks.
* The elements with own samples mostly have the attenuation 0 at the output of the filters, the ones of
  the preset voices up to 32. 0 is therefore converted as 0 dB.
* The fraction and the fine tuning of the loop are converted to the tuning of the loop. The fraction
  changes the pitch of the loop by 2 to 22 cent in 18 of the 910 samples (short loops) and by less in
  all others.

Notes on writing. The files were not tested with a device; what a device needs to load a file is derived
from the existing ones:

* The addresses of the samples in the memory (bytes 9-12 of the sample header, in units of 4 bytes)
  differ between the files of the same size: they start in the range of 0xFC0000, 0x17C0000, 0x1BC0000
  or 0x1FC0000, presumably depending on the memory of the device which has written them. They can
  therefore not be used when loading a file on another device. *Ex5Creator* writes them without gaps
  from 0xFC0000 on, like an existing file with 8 MB.
* Byte 7F of S1M: all files up to 1 MB of audio have 0x40 (one has 0), larger ones up to 8 MB have 0x44.
  The higher values for more memory were not found in a file.
* Most of the looped samples have 4 frames after the end of the loop, some have none. The continuation
  of the loop is written into them.
* The other bytes of a voice and of an element are the ones of the initialized voice of the device. The
  file with the voices always contains 256 of them.
* The factory drum voices have up to 105 elements, several of them can have the same key.

## Open points

* Filter and pitch envelope: the times are the ones which the firmware intends. According to the measurements of
  the A4000 the cutoff moves twice as fast as the amplitude, in this case the times of the filter
  envelope would be halved. A recording is required.
* Hold mode of the amplitude envelope (bit 7 of 50): duration of the hold time.
* Loop segments of the filter and the pitch envelope.
* LFO 1: unit of the delay and fade-in time. LFO 2: speed, waves and destinations.
* Static filter (119-130).
* Start length of the sample header (22).
* Type of drum elements in the flash memory. There was no example.
* The disk formats.

The files of the EX7 (demos and factory sets) have the same format as the ones of the EX5.
