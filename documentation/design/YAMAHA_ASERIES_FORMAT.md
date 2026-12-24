# Yamaha A4000/A5000 file and disk format

The A4000 and A5000 write identical files; the A5000 also keeps the settings of its effects 4-6 in
the program, which the A4000 stores too. All numbers are big-endian. Offsets are hexadecimal.

## Volumes and files

A volume is a folder with the sub-folders `SMPL`, `SBNK`, `SBAC`, `SEQU` and `PROG` (in this order on
disk). Each object is one file, named like the object (up to 16 characters, padded with spaces on
disk). The file name of a program is its number (`001` - `128`). The device distinguishes upper and
lower case. In a volume which is exported to a folder, characters which are not possible in a file
name are escaped as `%XX`.

Every file starts with `FSFSDEV3SPLX` and the 4 character kind, followed by:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 10 | 4 | wave: header size (0x200), other files: 0 |
| 14 | 4 | wave: 3, other files: 4 |
| 18 | 4 | wave: 0x7C; sample: 0x134; sample bank: file size - 0x54; program: file size - 0xE0 |
| 1C | 4 | wave: audio size in bytes; sample, bank, program: file size - 0x30 |
| 30 | 1 | object type: 2 wave, 16 sample, 17 sample bank, 20 program |
| 32 | 16 | object name |

From 0x38 on, a sample file contains the bulk dump of the object as described in the MIDI data format
of the owner's manual (file offset = dump offset + 0x38). A sample bank file starts the same way but
keeps the last 36 bytes of its parameter block at the end of the file. A program file starts the same
way as well (name at 0x78, number of assignments at 0x96) but its assignments follow at 0x120.

### Wave (`SMPL`)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 1C, 20 | 4 | audio size in bytes |
| 28 | 2 | sample rate |
| 2A | 2 | 2 (bytes per frame) |
| 7C | 2 | sample rate |
| 7E | 1 | original key |
| 7F | 1 | fine tune |
| 80 | 2 | pitch word |
| 85 | 1 | loop mode |
| 94 | 4 | end |
| 98 | 4 | loop start |
| 9C | 4 | loop length |
| 200 | | audio, 16-bit signed |

A stereo sample plays two waves, by convention named with `-L` and `-R` at characters 15/16.

### Sample (`SBNK`, 392 bytes)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 32 | 16 | sample name |
| 6C | 4 | first 3 characters of the left wave name and `X` |
| 78 | 16 | left (or mono) wave |
| 88 | 16 | right wave, zero for a mono sample |
| A8 | 224 | sample parameter block |

Sample parameter block (offsets relative to its start; L/R pairs store the value for both waves):

| Offset | Content |
| ------ | ------- |
| 27 | 1 if used by a program |
| 40 | bit 1: mono |
| 41 | bit 4: fixed pitch, bit 2: key cross-fade, bits 6/7: EQ type |
| 42 | MIDI receive channel |
| 43, 44 | pitch bend type, pitch bend range (semitones) |
| 45 | coarse tune (signed semitones) |
| 46, 47 | original key L/R |
| 48, 50 | sample rate L/R |
| 52, 53 | fine tune L/R (signed, one step = 1.2 cent) |
| 54, 56 | pitch word L/R (signed) |
| 58, 59 | key high (128 = original key), key low (signed, negative = original key) |
| 61 | loop mode: 0 none, 1 loop, 2 loop until key-off then to the end, 3 reverse, 4 one-shot, 5 reverse one-shot |
| 64, 68 | start L/R |
| 72, 76 | end L/R (exclusive) |
| 80, 84 | loop start L/R |
| 88, 92 | loop length L/R |
| 97, 98, 99 | filter type, cutoff, resonance or width (0-31) |
| 110, 111 | level, pan (signed, -63..63, -64 random) |
| 114, 115 | velocity high, velocity low |
| 120 | velocity sensitivity (signed) |
| 121 | alternate group |
| 126-128, 129-132 | filter envelope: attack, decay, release rate; initial, attack, sustain, release level (signed) |
| 137-139, 140-143 | pitch envelope: attack, decay, release rate; initial, attack, sustain, release level (signed) |
| 147 | pitch envelope range (signed semitones at level 127) |
| 148, 149, 150, 153 | AEG attack, decay, release rate, sustain level |
| 158 | LFO wave: 0 saw up, 1 triangle, 2 square, 3 sample and hold |
| 159, 160 | LFO speed, delay |
| 161 | bit 0: LFO key sync, bit 1: invert cutoff, bit 2: invert pitch |
| 162, 163, 164 | LFO cutoff, pitch, amplitude depth |
| 169 | filter gain (signed, -31..31) |
| 180 | end |
| 184 | loop end (exclusive) |
| 214, 215 | output 1 (0 off, 1 stereo out, 2-4 effect 1-3, 5-9 assignable and digital outs, 10-12 effect 4-6), output 1 level |
| 216, 217 | output 2, output 2 level |

Filter types: 0 bypass, 1 LowPass1 (12 dB per octave), 2 LowPass2 (24 dB), 3 HiPass1 (12 dB),
4 HiPass2 (24 dB), 5 BandPass, 6 BandElim, 7 LowPass3 (18 dB), 8 Peak1, 9 Peak2, 10 2Peaks, 11 2Dips,
12 DualLPFs, 13 LPF+Peak, 14 DualHPFs, 15 HPF+Peak, 16 LPF+HPF.

The sound engine plays the pitch word: 1024 per octave,
`round(1024 * (key - 1) / 12) + trunc(1024 * log2(44100 / rate)) - round(1.024 * fine)`. It is
negative for very low keys, e.g. -210 for key 0 at 48 kHz.

The loop must be a part of the range from the start to the end: if the start is behind the loop
start, the end in front of the loop end or the loop length negative, the device repeats the whole
range from the start to the end.

When the sampler imports a looped WAV file, it writes the 8 frames after the loop end with the
continuation from the loop start. The last 4 frames of a wave are not played.

### Sample bank (`SBAC`)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 32 | 16 | sample bank name |
| 78 | 188 | first part of the parameter block (offsets as in the sample parameter block) |
| 134 | 3 x 4 | enable flags of the parameters 0-31, 32-63 and 64-95, the lowest bit is the first one |
| 144 | 1 | number of samples (up to 127) |
| 14C | 20 each | the samples: name (16), 4 bytes; at least 8 are stored |
| 30 + value at 18 | 36 | rest of the parameter block (from offset 188: controllers and outputs) |

A program plays the samples of a bank with their own waves, keys, key ranges, fine tuning, loops and
positions. All other parameters come from the bank if the enable flag of the parameter is set,
otherwise from the sample. The bits are the parameter numbers (P2) of the sample parameter table in
the MIDI data format of the owner's manual. The ones which the converter reads:

| Parameter | Offset in the block | Content |
| --------- | ------------------- | ------- |
| 5 | 44 | pitch bend range |
| 9 | 45 | coarse tune |
| 21, 22, 23 | 97, 98, 99 | filter type, cutoff, resonance |
| 28 | 41 (bit 4) | fixed pitch |
| 33, 34 | 110, 111 | level, pan |
| 37, 38 | 114, 115 | velocity high, velocity low |
| 41 | 120 | velocity sensitivity |
| 48 | 121 | alternate group |
| 53, 54 | 126-128, 129-132 | filter envelope rates, levels |
| 59, 60, 64 | 137-139, 140-143, 147 | pitch envelope rates, levels, range |
| 65, 66 | 148-150, 153 | AEG rates, sustain level |
| 70, 71, 72 | 158, 159, 160 | LFO wave, speed, delay |
| 73, 74, 75 | 161 (bits 0, 2, 1) | LFO key sync, invert pitch, invert cutoff |
| 76, 77, 78 | 162, 163, 164 | LFO cutoff, pitch, amplitude depth |
| 84 | 169 | filter gain |

### Program (`PROG`)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 32 | 16 | file name (program number) |
| 6C | 4 | first 3 characters of the name and 0x60 |
| 78 | 8 | program name |
| 96 | 2 | number of assigned samples and banks |
| 120 | 56 each | assignments, at least 8 are stored |
| end - B0 | 176 | further program settings |

Assignment (offsets relative to its start): 0 name (16), 20 type (16 sample, 17 sample bank),
21 MIDI channel (0xFF = the sample's), 22 level offset, 23 velocity sensitivity offset, 24 pan offset,
26 fine tune offset, 28 coarse tune offset, 30 key limit high, 31 key limit low, 32 key range shift,
33 velocity limit high, 34 velocity limit low, 36 alternate group (0xFF = the sample's), 37, 38 and 39
AEG attack, decay and release rate offset, 41 cutoff offset, 42 filter gain offset, 43 resonance
offset.

An offset is added to the parameter of the sample (after the one of its bank was applied) and the sum
is limited to the range of the parameter; a random pan stays random. The key range shift moves the
original key together with the key range, which the key limits then restrict.

## Hard disks (SFS)

| Location | Content |
| -------- | ------- |
| sector 0 and 1 | `YAMAHA_dev3`; A0: sectors of the disk, A8: first sector of the first partition (3), AC: its sectors |
| sector 2 | 8 character disk id (hex digits); the sampler mounts only one of several disks with the same id, so each disk needs its own |
| partition sector +0 and +2 | `YAMAHA_dev3`; 40: name (16); 90: size in 1KB blocks; 9C: block of the 2nd bitmap; A4: block of the inode table; 11C: sectors of the partition; 14C: sectors of the disk |

Blocks are 1KB, counted from the start of the partition. With B = blocks / 8192 (rounded up), the
two copies of the block bitmap are at blocks 2 and 2 + B (bit b, MSB first, set = block b in use) and
the inode table at 2 + 2B: 358 blocks, each a 2 byte header (1 once used) and 14 inodes of 72 bytes:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 4 | blocks |
| 4 | 4 | size in bytes |
| 8 | 4 x 12 | extents: first block, blocks, bytes |
| 38 | 8 | 0xFF |
| 40 | 1 | 0x94 directory, 0x9E file, 0xBE large file (see below) |
| 41 | 4 | `dir` for a directory |
| 45 | 1 | link count (directory: 2 + sub-directories) |
| 47 | 1 | flag |

A large file (mode 0xBE, e.g. a long recording; the A4000 writes extents of at most 200 blocks)
keeps its extents in a block of their own, which its first extent points to: the number of
extents (4 bytes), 8 bytes, then the extents (first block, blocks, bytes). The A4000 loads files
with one long extent as well.

Inode 0 is `sfserram` (B blocks, 1 bit for each block of the partition), 1 the root directory, 2
`sfserrlog`. The flag of `sfserrlog` must be 1 on a disk which contains files. Directories are lists
of 32 byte entries: 32, the length of the name + 1, the inode and the name. The root directory
contains the volumes. Space is allocated in units of 2 blocks.

The device formats and mounts disks from 1 MB on. A partition has at most 1 GB (0x1FFFFE sectors) and
the inode table limits it to 5009 files and folders in addition to the 3 inodes above.

## Parameter laws

Measured on the audio output of the A4000 firmware, which ran in an emulator:

* Envelope rates 0-127: every 8 steps halve the time. The attack reaches the full level (nearly
  linearly) in 19.5 x 2^(-rate / 8) s. Decay and release fall linearly in dB, 60dB in
  122.4 x 2^(-rate / 8) s.
* Level and sustain level: amplitude = (value / 127)^2.
* Filter gain: raises or lowers the amplitude by up to 12 dB, also without a filter: 1 - 31 raise it to
  72, 76, 84, 88, 92, 96, 104, 108, 112, 116, 120, 124, 128, 136, 144, 152, 160, 168, 176, 184, 192,
  200, 200, 208, 216, 224, 232, 240, 240, 248, 256 / 64; -1 - -31 lower it to 62, 60, 58, 58, 56, 54,
  52, 50, 50, 48, 46, 44, 42, 40, 38, 36, 34, 32, 31, 30, 29, 28, 27, 25, 24, 23, 22, 20, 19, 18,
  16 / 64.
* Pan: 63 and -63 only play the right or left output.
* Velocity sensitivity: the level changes by sensitivity / 127 x 40 x log10(velocity / 127) dB.
* Pitch envelope: pitch = level / 127 x range semitones; the pitch moves linearly with a constant
  speed: 127 levels take 47.5 x 2^(-rate / 8) s at a range of 12 semitones, the time is
  proportional to the pitch distance (levels and range).
* Filter envelope: one level is one cutoff step; 127 levels take 47.2 x 2^(-rate / 8) s.
* Pitch and filter envelope stages: the device writes the attack at key-on and the decay once the
  attack level is reached; it looks for that every 10 ms. An envelope without an attack is
  therefore written as an attack from the attack level to the sustain level, which starts falling
  at once.
* Cutoff: 16 steps are about one octave, fewer at the upper end. These corner (or centre) frequencies
  describe the filters best:

| Cutoff | Low-pass, band-pass (Hz) | High-pass, band-elimination (Hz) |
| ------ | ------------------------ | -------------------------------- |
| 0 | 57 | 57 |
| 8 | 84 | 84 |
| 16 | 123 | 120 |
| 24 | 170 | 165 |
| 32 | 228 | 225 |
| 40 | 347 | 330 |
| 48 | 496 | 480 |
| 56 | 690 | 650 |
| 64 | 940 | 880 |
| 72 | 1450 | 1330 |
| 80 | 2150 | 1900 |
| 88 | 3100 | 2700 |
| 96 | 4500 | 3600 |
| 104 | 8200 | 6000 |
| 112 | 16500 | 16500 |

* Cutoff limit: the device limits the cutoff (together with the offsets, the envelope and the LFO)
  depending on the filter type and the resonance q: types 1 and 3 to 102 (q = 0), 103 (q = 1) and
  100 + 3 q, the types 2, 4, 6 and 7 to 108 + 2 q, 112 is the end of the range. A low-pass with a low
  resonance is therefore never completely open.
* Resonance: types 1 and 3 have no peak up to q = 3, then 56 steps raise it by 40 dB; the types 2, 4
  and 7 need 28 steps for 40 dB. The width of a band-pass increases with the value, the one of a
  band-elimination filter decreases.
* LFO speed: 0.0844 x speed Hz for 0-63, 0.675 x (speed - 64) Hz for 64-127 (0 and 64 stop the
  LFO). Delay: about 5.15 x 2^((delay - 127) / 18) s, then a fade-in of the same length (at most
  2.4 s). Pitch depth: 4.72 cent per step up and down. Amplitude depth: lowers the level by up to
  0.734 dB per step. Cutoff depth: lowers the cutoff by up to 0.57 steps per step.
