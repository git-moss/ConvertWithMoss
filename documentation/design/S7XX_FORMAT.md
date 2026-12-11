# Roland S-7xx CD-ROM / Hard-Disk Image Format

This document describes the CD-ROM / hard-disk image format of the Roland S-750, S-770, S-760, DJ-70 and SP-700 samplers as far as it is needed to write images. The structure of the areas is read by `S770Hd`. All values are little-endian.

## Overview

| Offset   | Size     | Content |
|----------|----------|---------|
| 0x000000 | 0x000200 | ID area |
| 0x000200 | 0x000600 | Reserved area |
| 0x000800 | 0x080000 | Program text (operating system) |
| 0x080800 | 0x020000 | FAT (65536 16-bit entries) |
| 0x0A0800 | 0x06D000 | Directory area |
| 0x10D800 | 0x1A8000 | Parameter area |
| 0x2B5800 | -        | Audio area (segments of 0x2400 bytes = 4608 16-bit frames) |

## ID Area

| Offset | Size | Value |
|--------|------|-------|
| 0x000  | 4    | Revision, 0 |
| 0x004  | 10   | `S770 MR25A` |
| 0x00E  | 2    | 0 (0x0F is 0x40 on one image, 0 on the other) |
| 0x010  | 16   | 15 spaces, 0 |
| 0x020  | 32   | ` S-760 System Disk    Ver. 2.24`, 0 |
| 0x040  | 32   | `       Copyright   Roland      `, 0 |
| 0x060  | 160  | 0xFF |
| 0x100  | 16   | Disk name, `ID0:Formatted   ` on both images. The sampler shows the part after the colon (e.g. *Formatted*) when loading |
| 0x110  | 4    | Disk capacity in 512 byte sectors: 0x1214D4 = 0x2B5800 / 512 + 65524 segments * 18 sectors, which is the end of FAT index 65525 |
| 0x114  | 2    | Number of volumes |
| 0x116  | 2    | Number of performances |
| 0x118  | 2    | Number of patches |
| 0x11A  | 2    | Number of partials |
| 0x11C  | 2    | Number of samples |
| 0x11E  | 226  | 0xFF |

## Reserved Area and Program Text

The reserved area holds 0xFF at 0x200-0x3FF and 0 at 0x400-0x7FF (one of the images contains left-overs of a GPT partition table there, which is ignored). The program text contains the S-760 operating system on one image and is empty on the other one. Since both images work, the S-760 and SP-700 boot from their ROM and the program text is not needed.

## FAT

| Index        | Value |
|--------------|-------|
| 0            | 0xFFFA (FAT ID) |
| 1            | Number of free segments (entries with the value 0 in the range 116-65525) |
| 2-58         | 0xFFFE (reserved for the S-760 system) |
| 59-115       | 0xFFFD (reserved for the S-760 system) |
| 116-65525    | Audio segments: index of the next segment of the chain, 0xFFF8 at the end of a chain, 0 if free |
| 65526-65533  | 0xFFFF (behind the disk capacity) |
| 65534        | 0xFFFE |
| 65535        | 0xFFFF |

FAT index N references the audio segment at 0x2B5800 + (N - 2) * 0x2400. On S-760 disks the first audio data therefore starts at 0x3B6000 (FAT index 116). The segments of a sample are written consecutively on both images.

## Directory Area

The directory area holds 128 volume, 512 performance, 1024 patch, 4096 partial and 8192 sample entries of 32 bytes each (in this order). Unused entries are filled with 0.

| Offset | Size | Value |
|--------|------|-------|
| 0x00   | 16   | Name, padded with spaces. A first byte 0x00 marks a free entry, 0xFE a deleted entry |
| 0x10   | 1    | Type: 0x40 volume, 0x41 performance, 0x42 patch, 0x43 partial, 0x44 sample |
| 0x11   | 1    | Attributes, always 0 |
| 0x12   | 2    | Forward link: 0x8000 + index of the next entry, 0xFFFF for the last entry |
| 0x14   | 2    | Backward link: 0x8000 + index of the previous entry, 0xFFFF for the first entry |
| 0x16   | 2    | Link ID: increases by 1 along the forward chain. The value of the first entry is arbitrary (e.g. a counter of the tool which created the disk) |
| 0x18   | 4    | Reserved. Byte 0x1B of performances holds a small number (0-9) of unknown meaning, 0 for all other types |
| 0x1C   | 2    | Samples: FAT index of the first segment, 0 for all other types |
| 0x1E   | 2    | Number of audio segments of all samples which are (indirectly) referenced by the entry, each sample counted once |

On the reference images the forward chain runs through the entries in the order of their slots (on the image with volumes it is the loading order). The writer links the entries in the order of their slots.

## Parameter Area

The parameter area holds 128 volumes (256 bytes), 512 performances (512 bytes), 1024 patches (512 bytes), 4096 partials (128 bytes) and 8192 samples (48 bytes). Unused entries are filled with 0xFF.

### Volume

16 bytes name, 16 bytes unknown, 64 16-bit performance indices (0xFFFF for none), 0x60 bytes 0xFF. Only one of the reference images contains a volume, so volumes are optional and not written.

### Performance

| Offset | Size  | Value |
|--------|-------|-------|
| 0x000  | 16    | Name |
| 0x010  | 32    | Patch of each part (low byte of the index, 0xFF for none) |
| 0x030  | 16    | MIDI channels, 2 parts per byte (low nibble: even part) |
| 0x040  | 32    | Level of each part (bits 0-6), bit 7: MIDI receive enabled |
| 0x060  | 32    | Lowest key of each part (21 = A0) |
| 0x080  | 32    | Highest key of each part (108 = C8) |
| 0x0A0  | 32    | Lower fade width of each part |
| 0x0C0  | 32    | Upper fade width of each part |
| 0x0E0  | 16    | 8 16-bit switch masks (1 bit per part): program change, pitch bend, modulation, hold, bend range, volume, after-touch switch, after-touch mode. Always `FF FF FF FF FF FF FF FF 00 00 FF FF FF FF 00 00` |
| 0x0F0  | 16    | Velocity curve types, 0 |
| 0x100  | 64    | Patch of each part (16-bit, 0xFFFF for none) |
| 0x140  | 63    | 0xFF, unknown |
| 0x17F  | 33    | 0, unknown |
| 0x1A0  | 32    | Output selection of each part, 0 |
| 0x1C0  | 32    | Panning of each part, -32..32 |
| 0x1E0  | 4     | 0xFF, unknown |
| 0x1E4  | 28    | 0 |

On the reference images, the parts 1-16 receive on the MIDI channels 1-16 (enabled, also without a patch), the parts 17-32 are disabled.

### Patch

| Offset | Size | Value |
|--------|------|-------|
| 0x000  | 16   | Name |
| 0x010  | 16   | Program change number, stereo mix level (127), total pan, patch level, 8-out assignment (0xFF), priority, cutoff offset, velocity sensitivity offset, octave shift, coarse tune, fine tune, SMT control selection (0xFF), SMT control sensitivity, out assignment, analog feel, 0 |
| 0x020  | 88   | Partial of each key A0-C8 (low byte of the index) |
| 0x078  | 8    | 0 |
| 0x080  | 88   | Assign type of each key (0 = poly, 1 = mono, other values appear on the reference images) |
| 0x0D8  | 8    | 0 |
| 0x0E0  | 4    | Bender: pitch up (2), pitch down (2), TVA, TVF |
| 0x0E4  | 7    | After-touch |
| 0x0EB  | 4    | Modulation wheel: LFO rate, LFO pitch depth, LFO TVA depth, LFO TVF depth |
| 0x0EF  | 1    | 0 |
| 0x0F0  | 8    | Controller (selection 2) |
| 0x0F8  | 8    | 0 |
| 0x100  | 176  | Partial of each key (16-bit) |
| 0x1B0  | 80   | 0xFF |

### Partial

| Offset | Size | Value |
|--------|------|-------|
| 0x00   | 16   | Name |
| 0x10   | 11   | Sample slot 1: sample (16-bit, 0xFFFF for none), pitch key follow (8 = 100%), level, pan (-32..32, 33 random, 34/35 key follow), coarse tune, fine tune, velocity low, fade low, velocity high, fade high. An empty slot is `FF FF 08 7F 00 00 00 01 00 7F 00` |
| 0x1B   | 1    | 0 |
| 0x1C   | 4    | 8-out assignment (0), stereo mix level (127), partial level (127), 6-out assignment (0xFF) |
| 0x20   | 11   | Sample slot 2 |
| 0x2B   | 1    | 0 |
| 0x2C   | 4    | Pan, coarse tune, fine tune, breath control (1) |
| 0x30   | 11   | Sample slot 3 |
| 0x3B   | 5    | 0 |
| 0x40   | 11   | Sample slot 4 |
| 0x4B   | 21   | TVF: mode (0 LPF, 1 BPF, 2 HPF, 0xFF off), cutoff, resonance, velocity curve type, cutoff velocity sensitivity ('Vel-C.sens'), time velocity sensitivity, envelope velocity sensitivity ('Envelope-Vel Sens', velocity changes the envelope depth), 4 levels, 4 times, envelope TVF depth, envelope pitch depth, key follow point (60), time key follow, depth key follow, cutoff key follow |
| 0x60   | 16   | TVA: velocity curve type, velocity curve sensitivity, time velocity sensitivity, 4 levels, 4 times, 0, key follow point (60), time key follow, 0, level key follow |
| 0x70   | 9    | LFO: wave form, rate, key sync, delay, delay key follow, detune, pitch depth, TVF depth, TVA depth |
| 0x79   | 7    | 0 |

The TVF velocity sensitivities were identified with the S-760 owner's manual and on an SP-700: on the Roland CD-ROMs the envelope velocity sensitivity (0x51) is only set on partials with an envelope TVF depth (99 of 99 and 241 of 253), the cutoff velocity sensitivity (0x4F) is shown as 'TVF Velo Sens' on the SP-700.

Times: all times are values of the time table of the S-760 firmware (see `RolandTimeTable`). The envelope stages run twice as long as the table: a release of 88 (2.1s in the table) lasts about 4 seconds on an SP-700 and an XV-5080.

Pitch LFO depth: a depth of 63 of the partial LFO modulates the pitch by +/-1800 cents (measured on an XV-5080), a modulation wheel depth of 30 in the patch gives a vibrato of about 57 cents (+/-120 cents at 63, compared on an SP-700 and XV-5080). The SP-700 displays a third of the stored modulation wheel depth, e.g. +10 for 30, which is the usual vibrato depth on the Roland CD-ROMs.

Envelopes: level 1 of the TVA is 0 in all 1165 partials of the reference images, level 2 is nearly always 127 and level 4 is either 0 (decaying sounds) or 127, time 4 is mostly short. This indicates that the first level is the start level, time 1 the attack to level 2, time 2 the transition to level 3, time 3 the decay to the sustain level 4 and time 4 the release.

### Sample

| Offset | Size | Value |
|--------|------|-------|
| 0x00   | 16   | Name |
| 0x10   | 4    | Start point |
| 0x14   | 4    | Sustain loop start |
| 0x18   | 4    | Sustain loop end |
| 0x1C   | 4    | Release loop start |
| 0x20   | 4    | Release loop end = end of the sample |
| 0x24   | 1    | Loop mode: 0 Forward, 1 Forward + Release, 2 One-shot, 3 Forward + One-shot, 4 Alternate, 5 Reverse One-shot, 6 Reverse |
| 0x25   | 1    | Sustain loop enable, always 0 |
| 0x26   | 1    | Sustain loop tune |
| 0x27   | 1    | Release loop tune |
| 0x28   | 2    | Segment top, always 0 |
| 0x2A   | 2    | Segment length = number of audio segments (identical to the directory entry) |
| 0x2C   | 1    | Sampling frequency: 0 48kHz, 1 44.1kHz, 2 24kHz, 3 22.05kHz (4 = 30kHz on converted S-550 samples) |
| 0x2D   | 1    | Original key |
| 0x2E   | 2    | 0 (a few samples contain garbage) |

The points are frame addresses shifted left by 8 bits, the lowest byte is a fraction. The addresses count from the first frame of the segment chain. On 643 of 647 samples the release loop is 4 frames long, its end is the end of the sample. One-shot samples have their sustain loop 18 to 14 frames before the end.
