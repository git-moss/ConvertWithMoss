# Akai S700 / X7000 (X3700) Format Notes (QuickDisk `.qd`, SysEx)

The S700 (rack) and the X7000 (61 keys; also the X3700 with 3 octaves) are the same sampler and use
the **same format**: the X7000 writes `"S700 FORMAT 0.00"` disks. Both load S612 disks too (see
`AKAI_S612_FORMAT.md`). Specs: 12 bit, 6 sample slots (16 with the ASK70 board), 32 programs,
32,752 samples per slot in memory.

## QuickDisk image (`.qd`, HxC / FlashFloppy)

The 2.8" QuickDisk is one spiral track per side; the image holds that track as raw MFM cells.

| Offset | Content |
|---:|---|
| 0 | 512-byte header: `"HXCQDDRV"` or `"\0\0\0QD"` (FlashFloppy only checks `"QD"` at byte 3), rest 0 |
| 0x200 | Track table: track offset u32 LE, track length in bytes u32 LE, read/write window start u32, end u32 (bytes from the track start) |
| offset | The cells, 8 per byte, **first cell in the lowest bit**, 4.917 µs each |

Images written by the S700 are 204,800 bytes with the track at 0x400 (203,417 bytes), window
12,713-177,989. Unused areas hold the fill pattern (a 1 cell in every four, byte `0x11`).

### Blocks on the track

* MFM: a clock cell and a data cell per bit, bytes **least significant bit first**; a clock cell is set
  only between two 0 bits.
* A block starts with a run of 1 bits, then **7 sync bytes `0x16`** and the **marker `0xA5`**. Find
  blocks by searching the cell pattern of `16 16 16 16 16 16 16 A5` (from its first data cell, as the
  first clock cell depends on the bit before).
* Every block ends with a **CRC-16/ARC** (polynomial 0x8005 reflected = 0xA001, initial 0) over the
  bytes from the marker on; computed over marker..CRC it gives 0.
* Saving again may leave older (possibly damaged) copies of the block on the track: use the first
  block with a good CRC, else the first one.
* On write, the S700 puts the block (preceded by a marked `F0` byte - an extra clock cell before its
  first 1 bit - and 3 sync bytes, followed by 8 sync bytes) at cell 144,453, MFM zero bits from cell
  134,273, the fill pattern before and after.

## S700 disk block (0xC0C4 bytes, one sample per disk side)

Offsets from the first sync byte. Bytes and little-endian words:

| Offset | Content |
|---:|---|
| 0x00 | 7 sync bytes `0x16` |
| 0x07 | Marker `0xA5` |
| 0x08 | `"S700 FORMAT 0.00"` (16 chars) |
| 0x28 | 32 programs x 4 bytes: lowest key, highest key, transpose (bits 0-6 signed 7 bit, +-60 semitones; bit 7 = constant pitch), audio trigger (bit 7 set = off, else note in bits 0-6) |
| 0xA8 | Scan mode (RPMODE): 1 one-shot, 2 looping, 4 alternating, 9 drum trigger |
| 0xA9 | START (SSTRT) u16 |
| 0xAB | u16 END - START - 1 (kept by the S700) |
| 0xAD | END + 1 (SEND) u16 |
| 0xAF | LOOP point (SLOOP) u16 |
| 0xB1 | u16 END - LOOP - 1 (kept by the S700) |
| 0xB3-0xB8 | LFO speed, LFO depth, LFO delay, filter, release, loudness (0-99) |
| 0xB9 | Fine tune, s8, 1/16 semitone |
| 0xBA | Nominal recording pitch (RECNP) = root key, 24-96 (MIDI, C3 = 60) |
| 0xBB | Recording bandwidth (RECBW) = rate code |
| 0xBC | Reversed (0 / 0xFF) - display only, the audio is stored as it plays |
| 0xBD-0xBF | Velocity to filter, to loudness, to release (0-99) |
| 0xC0 | 2 undefined bytes |
| 0xC2 | Audio: 0x4000 bytes of low nibbles (two samples per byte, the **even sample in the low nibble**), then 0x8000 bytes of the high 8 bits |
| 0xC0C2 | CRC-16 (LE) over 0x07 ... 0xC0C1 |

* Audio: 32,768 samples of **12-bit offset binary** (0x800 = 0):
  `value = (high[i] << 4 | nibble[i]) - 2048`. Memory holds 32,752 samples; the disk a few more
  (silence after them).
* A program a sample is not in has low > high; the S700 writes `24, 0, 0, 0xBC` (audio trigger off
  keeps note 60).
* The loop runs from LOOP to END (the sampler's END is the loop end). If reversed, the stored audio and
  points are as played; reverse them back to get the original.

### Rate codes

`rate = 26400 * 2^((code - 69) / 12)` Hz, one semitone apart, code 76 = 39,555 Hz (shown as "16kHz"
bandwidth) down to 3,924 Hz ("1.6kHz"). The sampler rounds other rates down to one of these. Exact
values (period in ns / Hz): 76 = 25,281 / 39,555.4, 75 = 26,784 / 37,335.72, 74 = 28,377 / 35,239.81,
73 = 30,064 / 33,262.37, 72 = 31,852 / 31,395.2, 71 = 33,746 / 29,633.14, 70 = 35,753 / 27,969.68,
69 = 37,879 / 26,399.85, ... 36 = 254,817 / 3,924.38 (41 rates).

### Programs / mapping

A disk holds **one sample** and its key range in each of the 32 programs; a program is the set of
samples (max. 6 or 16 slots) that have a range in it. Root and fine tune belong to the sample, so
keygroups of one sample in different programs differ only by key range, transpose and constant
pitch. Converting a program therefore needs all disks of a bank (one per slot). Keys up to 99.

## MIDI

### Sample dump (MIDI Sample Dump Standard style)

* One SysEx: 19-byte header `F0 7E 01 <slot> 00 0C <period 3 bytes> <total words 3> <loop start 3>
  <loop end 3> <alternating>`; 3-byte values are 7 bits each, least significant first; period in ns.
* Then 122-byte blocks: block number (mod 128), 60 samples as 12-bit offset binary in 2 bytes
  (`0 d11..d5`, `0 d4..d0 0 0`), XOR checksum of the 120 data bytes; finally `F7`. The receiver ACKs
  (`F0 7E 7F F7`) after the header and each block. Max 546 blocks for 32,752 words.
* Request: `F0 7E 00 <slot> 00 F7`. Slots 0-5 (above 5 = the sample being edited on a standard unit;
  with 16 slots, 6-15 address those slots).
* Quirk: the sampler wants ~200 more words announced than the sample has, otherwise the loop end
  clicks. An X7000 dump once had no usable period in its header - prefer the rate from the parameters.

### Sample parameters (Akai exclusive)

* Request (RSPRM): `F0 47 <ch> 04 <id> <slot> 00 F7`; parameters (SPRM): `F0 47 <ch> 0A <id> <slot> 00`,
  155 data bytes as pairs (low 7 bits, then top bit), XOR checksum, `F7` (319 bytes).
* id: "65" in the document, meant as decimal (0x41); 0x65 is tried too.
* Data = the disk's bytes from 0x28 to 0xC1 with one undefined byte inserted after the 32 programs.

## Parameter values in real units (measured on an X7000)

| Parameter | Conversion |
|---|---|
| LEVEL (loudness) | 0.345 dB per step: 0 dB at 99, -34.2 dB at 0 |
| VEL>LEVEL | `dB = (1 - a) * -7.7 + a * -40.3 * (1 - (vel - 1) / 126)`, `a = VEL>LEVEL / 99` |
| FILTER | 6-pole Butterworth low-pass (36 dB/oct, no resonance), cutoff `306 Hz * 2^(FILTER / 17.3)` (16.2 kHz = open at 99), no key tracking |
| VEL>FILTER | cutoff steps `FILTER + VEL>FILTER * (vel - 64) / 64`, clamped 0-99 |
| RELEASE | exponential; time to -60 dB doubles every 10 steps: 17 ms at 0, 0.14 s at 30, 0.57 s at 50, 2.3 s at 70, 4.6 s at 80, 11.4 s from 90 |
| VEL>RELEASE | uses the **note-off** velocity: `RELEASE + VEL>RELEASE * (64 - offVel) / 64` |
| LFO SPEED | sine, `1.65 + 0.0634 * SPEED` Hz; 0 = off |
| LFO DEPTH | 8 steps of ~6.4 cents: `floor(8 * DEPTH / 101)`, up to +-47 cents |
| LFO DELAY | one depth step every `2.35 / (100 - DELAY)` s |

No amplitude envelope apart from the release; notes start at full level. Release also applies to
one-shots; a drum trigger plays to its end.

## Sound parameter ranges

As a contemporary X7000 editor handles them (it keeps the parameters as the SPRM message has them,
offsets in 7 bit / 1 bit pairs): key ranges 0..99, transpose -60..60 (a single 7 bit signed byte,
bit 7 of the pair = constant pitch), audio trigger 128 = off, LFO speed / depth / delay, filter,
release, loudness and the velocity amounts 0..99, fine tune -100..100 (an editor limit, the firmware
adds it in 1/16 semitones). Replay modes: 1 ONE SHOT, 2 LOOPING, 4 ALTERNATE, 9 DRUM TRIGGER. Global
settings: MIDI channel, MIDI mode, transmit channel, omni (off / on / multi), pitch wheel range
0..12 (default 2), program change on/off.

An S612 sound is converted by taking over its start, loop and end (S612 address - 0x8200, see
`AKAI_S612_FORMAT.md`).

## Pitch

The firmware (S700 v1.6, X7000 v1.2 and v1.6) calculates the pitch of a voice in 1/16 semi-tones as
the sum of key x 16, the master tune, the pitch bend, the transpose of the program and
`(RECBW - RECNP) * 16 + FINE - 384`; the period comes from a table with 192 steps per octave
(6.25 cents each). Therefore FINE is in 1/16 semi-tones and a sample plays at its recorded pitch on
the key RECNP.