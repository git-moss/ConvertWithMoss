# Yamaha A3000/A4000/A5000 file and disk format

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
| 10 | 4 | wave: header size (0x200, 0xCC on floppy disks), other files: 0 |
| 14 | 4 | wave: 3, other files: 4 (A3000: 2) |
| 18 | 4 | wave: 0x7C; sample: 0x134; sample bank: file size - 0x54; program: file size - 0xE0 |
| 1C | 4 | wave: audio size in bytes; sample, bank, program: file size - 0x30 |
| 30 | 1 | object type: 2 wave, 16 sample, 17 sample bank, 20 program |
| 32 | 16 | object name |

From 0x38 on, a sample file contains the bulk dump of the object as described in the MIDI data format
of the owner's manual (file offset = dump offset + 0x38). A sample bank file starts the same way but
keeps the last 36 bytes of its parameter block at the end of the file. A program file starts the same
way as well (name at 0x78, number of assignments at 0x96) but its assignments follow at 0x120.

The files of the A3000 only differ in their length: a sample has 356 bytes, its parameter block ends
after 188 bytes. A sample bank does not have the last 36 bytes and a program not the last 176 bytes,
the size at 1C is 0.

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
| 8E | 4 | start |
| 92 | 4 | length |
| 96 | 4 | loop start |
| 9A | 4 | loop length |
| 200 | | audio, 16-bit signed |

A stereo sample plays two waves, by convention named with `-L` and `-R` at characters 15/16. Each wave
is played with its own values of the L/R pairs below: they can have different sample rates, pitch
words, positions and loops. The sample rate of the sample counts, the one of the wave can differ.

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
| 24 | 4 x 4: programs 1-32, 33-64, 65-96 and 97-128 which use the sample, the lowest bit is the first one |
| 40 | bit 1: mono |
| 41 | bit 4: fixed pitch, bit 3: velocity cross-fade (A3000), bit 2: key cross-fade, bit 1: monophonic, bits 6/7: EQ type |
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
| 72, 76 | length L/R |
| 80, 84 | loop start L/R |
| 88, 92 | loop length L/R |
| 97, 98, 99 | filter type, cutoff, resonance or width (0-31) |
| 100, 101, 102, 103 | filter scaling: breakpoint 1 and 2 (MIDI notes), cutoff change 1 and 2 (signed) |
| 104, 105 | velocity to cutoff, velocity to resonance or width (signed, 64-68 random) |
| 109 | random pitch |
| 110, 111 | level, pan (signed, -63..63, -64 random) |
| 114, 115 | velocity high, velocity low |
| 116, 117, 118, 119 | level scaling: breakpoint 1 and 2 (MIDI notes), level 1 and 2 (127 = no change) |
| 120 | velocity sensitivity (signed) |
| 121 | alternate group |
| 126-128, 129-132 | filter envelope: attack, decay, release rate; initial, attack, sustain, release level (signed) |
| 133, 134 | filter envelope rates: key scaling (-7..7), velocity sensitivity (-63..63) |
| 135, 136 | filter envelope: velocity sensitivity of the attack level and of the levels |
| 137-139, 140-143 | pitch envelope: attack, decay, release rate; initial, attack, sustain, release level (signed) |
| 144, 145, 146 | pitch envelope: key scaling of the rates (-7..7), velocity sensitivity of the rates and of the levels (-63..63) |
| 147 | pitch envelope range (signed semitones at level 127) |
| 148, 149, 150, 153 | AEG attack, decay, release rate, sustain level |
| 155 | AEG attack mode: 0 rate, 1 hold, 2 no attack |
| 156, 157 | AEG rates: key scaling (-7..7), velocity sensitivity (-63..63) |
| 158 | LFO wave: 0 saw up, 1 triangle, 2 square, 3 sample and hold |
| 159, 160 | LFO speed, delay |
| 161 | bit 0: LFO key sync, bit 1: invert cutoff, bit 2: invert pitch |
| 162, 163, 164 | LFO cutoff, pitch, amplitude depth |
| 169 | filter gain (signed, -31..31) |
| 180 | end (exclusive) |
| 184 | loop end (exclusive) |
| 188 | 6 controllers, 4 bytes each: device (1 = modulation wheel), function (1 = LFO pitch depth, 2 = LFO amplitude depth, 3 = LFO cutoff depth, 4 = cutoff), type (0 0/+offset, 1 -/+offset, 2 and 3 with a curve), range (signed). The A3000 stores them at 0, which the A4000 writes as well |
| 212, 213 | velocity cross-fade high, low (A3000: bit 3 of 41 switches on a width of 5) |
| 214, 215 | output 1 (0 off, 1 stereo out, 2-4 effect 1-3, 5-9 assignable and digital outs, 10-12 effect 4-6), output 1 level |
| 216, 217 | output 2, output 2 level |
| 218, 219, 220 | portamento type (0 off, 1 as set in the program, 2 rate fingered, 3 rate full time, 4 time fingered, 5 time full time), rate (1-127), time (1-127) |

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
| 24, 25 | 100-101, 102-103 | filter scaling breakpoints, cutoff changes |
| 26 | 104 | velocity to cutoff |
| 28 | 41 (bit 4) | fixed pitch |
| 33, 34 | 110, 111 | level, pan |
| 37, 38 | 114, 115 | velocity high, velocity low |
| 39, 40 | 116-117, 118-119 | level scaling breakpoints, levels |
| 41 | 120 | velocity sensitivity |
| 42 | 218 | portamento type |
| 43 | 41 (bit 1) | monophonic |
| 44 | 41 (bit 2) | key cross-fade |
| 45 | 41 (bit 3) | velocity cross-fade (A3000) |
| 46, 47 | 213, 212 | velocity cross-fade low, high |
| 48 | 121 | alternate group |
| 53, 54 | 126-128, 129-132 | filter envelope rates, levels |
| 55, 56 | 133, 134 | filter envelope rates: key scaling, velocity sensitivity |
| 59, 60, 64 | 137-139, 140-143, 147 | pitch envelope rates, levels, range |
| 61, 62 | 144, 145 | pitch envelope rates: key scaling, velocity sensitivity |
| 65, 66 | 148-150, 153 | AEG rates, sustain level |
| 67, 68, 69 | 156, 157, 155 | AEG rates: key scaling, velocity sensitivity; attack mode |
| 70, 71, 72 | 158, 159, 160 | LFO wave, speed, delay |
| 73, 74, 75 | 161 (bits 0, 2, 1) | LFO key sync, invert pitch, invert cutoff |
| 76, 77, 78 | 162, 163, 164 | LFO cutoff, pitch, amplitude depth |
| 83 | 188-211 | controllers |
| 84 | 169 | filter gain |
| 87, 88 | 219, 220 | portamento rate, time |

### Program (`PROG`)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 32 | 16 | file name (program number) |
| 6C | 4 | first 3 characters of the name and 0x60 |
| 78 | 8 | program name |
| 8B | 1 | level |
| 8E | 1 | transposition (signed semitones) |
| 90 | 3 | portamento type (0-3 = the types 2-5 of a sample), rate, time |
| 96 | 2 | number of assigned samples and banks |
| 120 | 56 each | assignments, at least 8 are stored |
| end - B0 | 176 | further program settings |

Assignment (offsets relative to its start): 0 name (16), 20 type (16 sample, 17 sample bank),
21 MIDI channel (0xFF = the sample's), 22 level offset, 23 velocity sensitivity offset, 24 pan offset,
25 and 27 velocity cross-fade high and low offset, 26 fine tune offset, 28 coarse tune offset, 30 key limit high, 31 key limit low, 32 key range shift,
33 velocity limit high, 34 velocity limit low, 35 bits 0-1
portamento (0 off, 1 as set in the program, 3 the sample's), bits 2-3 monophonic and bits 4-5 key
cross-fade (both 0 off, 1 on, 3 the sample's), 36 alternate group (0xFF = the sample's), 37, 38 and 39
AEG attack, decay and release rate offset, 41 cutoff offset, 42 filter gain offset, 43 resonance
offset.

An offset is added to the parameter of the sample (after the one of its bank was applied) and the sum
is limited to the range of the parameter; a random pan stays random. The cutoff is an exception: the sum
is only limited after the velocity, the scaling and the envelope are added. The key range shift moves the
original key together with the key range, which the key limits then restrict.

The transposition of the program changes the sound which a key plays: with -12 the key C3 plays the
sound of C2, therefore the key ranges (incl. the limits) move up by 12 keys. The description in the
owner's manual is the other way round.

Below breakpoint 1 a scaling uses its first and above breakpoint 2 its second value, it changes linearly
in between. It uses the played key plus the transposition, the key range shift does not affect it.

## Hard disks (SFS)

| Location | Content |
| -------- | ------- |
| sector 0 and 1 | `YAMAHA_dev3`; A0: sectors of the disk, A8: table with 8 partitions, 8 bytes each: first sector (3 for the first partition) and number of sectors, both 0 if not used |
| sector 2 | 8 character disk id (hex digits); the sampler mounts only one of several disks with the same id, so each disk needs its own |
| partition sector +0 and +2 | `YAMAHA_dev3`; 40: name (16); 90: size in 1KB blocks; 9C: block of the 2nd bitmap; A4: block of the inode table; 11C: sectors of the partition; 14C: sectors of the disk |

There can be a gap between the partitions (1 sector on a 2 GB disk with 8 partitions), their positions
must therefore be read from the table.

Blocks are 1KB, counted from the start of the partition. With B = blocks / 8192 (rounded up), the
two copies of the block bitmap are at blocks 2 and 2 + B (bit b, MSB first, set = block b in use) and
the inode table at 2 + 2B: 358 blocks, each with 14 inodes of 72 bytes:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 2 | number of extents |
| 2 | 4 | blocks |
| 6 | 4 | size in bytes |
| A | 4 x 12 | extents: first block, blocks, bytes |
| 3A | 8 | 0xFF |
| 42 | 1 | 0x94 directory, 0x9E file, 0xBE large file (see below) |
| 43 | 3 | `dir` for a directory |
| 46 | 2 | link count (directory: 2 + sub-directories) |

Up to 4 extents are stored in the inode. If a file has more, the first extent of the inode points to a
list with all extents, which consists of one or more blocks: the number of extents in this block (4
bytes, up to 84), 4 bytes, the next block of the list (4 bytes, 0 for the last one), then the extents
(first block, blocks, bytes). This only depends on the number of extents and not on the mode. The mode
0xBE of a large file (seen for all files with more than 200 blocks) only describes the allocation in
units of 200 blocks; the A4000 writes extents of at most 200 blocks but loads files with one long
extent as well.

Inode 0 is `sfserram` (B blocks, 1 bit for each block of the partition), 1 the root directory, 2
`sfserrlog`, which is empty. Directories are lists
of 32 byte entries: 32, the length of the name + 1, the inode and the name. The root directory
contains the volumes. Space is allocated in units of 2 blocks.

The device formats and mounts disks from 1 MB on. A partition has at most 1 GB (0x1FFFFE sectors) and
the inode table limits it to 5009 files and folders in addition to the 3 inodes above.

## CD-ROMs

The CD-ROMs use the ISO 9660 format. The root directory contains one folder for each partition (8 hex
digits), which contains the volumes `F001`, `F002`, ... A volume contains the folders of the object
kinds, whose files are named `F001`, `F002`, ... as well. Each folder (except for the root and the
volumes) contains the index file `0000` with 32 bytes for each file or folder:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 1 | unknown, probably a checksum |
| 1 | 16 | name of the volume or object |
| 11 | 1 | unknown |
| 12 | 14 | file name, padded with zeros |

The last entry of the index of a partition is `_DSKNAME`, its file contains the name of the partition
(16 characters).

## Floppy disks

A floppy disk (FAT12) contains one volume. All files are in the root directory. Their names are
shortened to 8 characters, the ending is a consecutive number, e.g. `RHODES_C.003`. The real names are
in the header of each object and in the file `YAMAHA.SYM`: a zero followed by entries of 38 bytes, which
end with a zero. The first entry is the name of the volume, entry n + 1 (counted from 0) is the path of
the file with the ending n, e.g. `\SBNK\RHODES C1      *`.

The empty file with the path `\A3000.SYM` marks a volume on a single disk. If a volume needs several
disks, the marker is `\A3000F.SYM` on the first and `\A3000E.SYM` on the last one, and the number of the
disk (`01`, `02`, ...) replaces the last 2 characters of the volume name. A wave can be split across
disks. Each part has the full header: 1C is the size of the audio of the complete wave, 20 the size of
this part and 24 its position in the complete wave.

## A3kDisky archives (*.a3k)

The archives of the tool A3kDisky contain the unchanged files of one volume. The numbers of the archive
itself are little-endian:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 4 | version (1) |
| 4 | 4 | offset of the table of contents |
| 8 | 4 | number of entries |
| C | 10 | `A3kDiskyPC` |
| 456 | | the content of the files |

The table of contents has 271 bytes for each file: the path (258 bytes, `Volume\SBNK\Object`), the offset
(4) and the size (4) of the content and 5 further bytes. The first file is a description of the volume
as plain text (`/A3kFileInfo.txt`). The path can be blank (`\\`), the kind and name must then be read from
the header of the object.

## Parameter laws

Measured on the audio output of the A4000 firmware, which ran in an emulator:

* Envelope rates 0-127: every 8 steps halve the time. The attack reaches the full level (nearly
  linearly) in 19.5 x 2^(-rate / 8) s. Decay and release fall linearly in dB, 60dB in
  122.4 x 2^(-rate / 8) s.
* AEG attack modes: 1 plays the full level at once and holds it for the time of the attack before the
  decay starts, 2 starts the decay at once.
* Key scaling of the envelope rates: adds scaling x (key - 50) / 11.3 to all rates of the amplitude and
  of the filter envelope and scaling x (key - 24) / 6 to the ones of the pitch envelope.
* Velocity sensitivity of the envelope rates: adds sensitivity x (velocity - 64) / 32 to the attack rate
  of the amplitude envelope (the decay and the release do not change), about / 96 to all rates of the
  filter and / 80 to the ones of the pitch envelope.
* Level and sustain level: amplitude = (value / 127)^2.
* Filter gain: raises or lowers the amplitude by up to 12 dB, also without a filter: 1 - 31 raise it to
  72, 76, 84, 88, 92, 96, 104, 108, 112, 116, 120, 124, 128, 136, 144, 152, 160, 168, 176, 184, 192,
  200, 200, 208, 216, 224, 232, 240, 240, 248, 256 / 64; -1 - -31 lower it to 62, 60, 58, 58, 56, 54,
  52, 50, 50, 48, 46, 44, 42, 40, 38, 36, 34, 32, 31, 30, 29, 28, 27, 25, 24, 23, 22, 20, 19, 18,
  16 / 64.
* The level of the program and of the level scaling follow the same law as the level (within 0.7 dB, the
  device uses a table with fewer steps).
* Key cross-fade: the sample is also played on the keys next to its key range and fades out over 5 keys:
  -3.3, -8.5, -15.7, -27.7 dB and silence, which is about an amplitude of (1 - distance / 5)^2. The
  velocity cross-fade does the same next to the velocity range over as many velocities as set (the
  owner's manual says that a higher value makes the fade more abrupt, it is the other way round). Both
  also reach beyond the limits of the program.
* Velocity to cutoff: sensitivity x (velocity - 64) / 32 steps. Controller to cutoff and to the
  depths of the LFO: range x value / 32 steps with the type 0, range x (value - 64) / 32 steps with the type 1; the types 2 and 3 reach the same
  value as type 0. A controller has no effect before it is received the first time.
* Pan: 63 and -63 only play the right or left output, which is 2.5 dB louder than one side in the center.
  A stereo sample in the center plays each side as loud as a mono sample in the center.
* Monophonic: all monophonic samples of a program share one voice, also if they are not in a sample bank;
  layers have a voice each. They are always played legato: the envelopes do not start again as long as
  another key is held. If the last key is released, the pitch returns to the one which is still held.
* Portamento: a rate glides with 2434 x 2^(-rate / 16) semitones per second, a time takes about
  0.06 x time seconds for any interval (long times move in coarse steps).
* A cutoff of 0 or less (also as the result of all modulations) closes the low-pass filters completely.
  High-pass filters do not change the sound anymore.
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
