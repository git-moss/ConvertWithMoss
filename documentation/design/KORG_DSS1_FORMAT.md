# Korg DSS-1/DSM-1 Formats

All numbers are little-endian. Items marked with (?) are assumptions.

## DSS-1 disk

80 cylinders, 2 sides, 5 sectors with 1,024 bytes = 819,200 bytes. The DSS-1 translates the sector numbers: the logical sectors 1, 2, 3, 4, 5 are stored at the positions 1, 3, 5, 2, 4 of a track. Images might also contain the sectors in sorted order.

The logical sector 1 of the first track is reserved, the following 8 contain the directory.

### Directory entry (64 bytes)

| Offset | Content |
|---|---|
| 0 | 0 = used, 0xE5 = unused |
| 1 | Index of the part, large files need several entries |
| 2 | ID of the file, not required |
| 3 | Name (8) and type (3): `WTB` multi-sound, `SPG` system, `LST` list of multi-sounds, `SAV` MIDI parameters, `PCM` single sound |
| 14 | Number of sectors, 25 = all 24 are used and another part follows |
| 16 | 24 x sector (1-5, bit 7 = side) and cylinder |

## Multi-sound (WTB)

| Offset | Size | Content |
|---|---|---|
| 0 | 8 | Name |
| 8 | 3 | Length in samples |
| 11 | 1 | Bits 0-4: number of sounds, bit 6: loops are on (called 'Loop Flag' in the MIDI documentation) |
| 12 | 1 | Maximum interval between original and top key |
| 13 | 16 x 21 | Sounds |
| 349 | | Samples |

### Samples

Unsigned 12-bit (2048 = 0), 2 in 3 bytes: the first byte contains the upper 8 bits of the first sample, the upper half of the 2nd byte its lower 4 bits, the lower half the lower 4 bits of the second sample and the 3rd byte its upper 8 bits. **The groups of 3 bytes start again with each sector**: 341 groups (682 samples) fit into a sector, the last byte is not used. The first sector has (1,024 - header) / 3 groups.

### Sound (21 bytes)

| Offset | Size | Content |
|---|---|---|
| 0 | 1 | Top key, the lowest key is the one after the top key of the previous sound |
| 1 | 1 | Original key |
| 2 | 1 | Tune: 1..127 = -63..63 = -1..1 semitone |
| 3 | 1 | Level: 1..64 |
| 4 | 1 | Cutoff: 1..64 |
| 5 | 3 | Length of the allocated memory |
| 8 | 3 | Start |
| 11 | 3 | Unknown length |
| 14 | 3 | Start of the loop, absolute |
| 17 | 3 | Length of the loop, 1 = no loop. The sound ends at the end of the loop |
| 20 | 1 | Bits 0-1: 32, 24, 16, 48 kHz; bits 6-7: 0 = transpose |

Sounds with a length of 1 mute a key range. The real sample rates are 1 MHz divided by 32, 42, 64 and 21: 31,250, 23,810, 15,625 and 47,619 Hz. Measured with the tuned sounds of 48 disks (498 sounds with 32 kHz, 31 with 24 kHz, 6 with 16 kHz and 21 with 48 kHz).

## Single sound (PCM)

A sound which is not part of a multi-sound. 3 bytes: the length in the lower 18 bits, bits 3-4 of the last byte are the sample rate (?, only 1 file uses it). The samples follow in the same format as in a multi-sound.

## List (LST)

For each of the 4 systems 177 bytes: number of multi-sounds, 16 x name (8) and length (3).

## System (SPG)

32 names with 8 bytes, the parameters start at 1,024. The first sector contains 10 programs with 80 bytes, the next two 11 each. The order is the one of the program parameter map of the MIDI documentation but both delay times (46 and 53) have 2 bytes. The used ones:

| Offset | Content |
|---|---|
| 0, 1 | Level of oscillator 1 and 2, the sum is 100 |
| 4 | Filter: 12 or 24 dB (? which value) |
| 5, 6, 7, 8, 9 | Filter: envelope polarity, cutoff (0-127), envelope intensity, resonance, keyboard tracking |
| 13-18 | Filter envelope: attack, decay, break point, slope, sustain, release |
| 20 | Level, 0 for unused programs |
| 21-26 | Amplitude envelope |
| 28, 32 | Velocity to cutoff and level |
| 40 | Pitch bend range |
| 60, 61 | Multi-sound of oscillator 1 and 2, index in the list of the system |
| 65, 66 | Octave: 16', 8', 4' |
| 67, 68 | Oscillator 2: detune, interval |
| 77 | Velocity switch: 0 = off, 1-31 = threshold (? x 4), oscillator 2 plays the hard notes |

Not documented: the times of the envelopes, the frequencies of the cutoff and the range of the detune.

## Files of the upgraded DSS-1

`DMS`: a multi-sound. The header is identical to the one on the disk but in the name some characters are replaced with `_`. The samples follow at 349 without gaps as unsigned 16-bit values, the upper 12 bits are used.

`DS1`: the programs of all 4 systems.

| Offset | Size | Content |
|---|---|---|
| 0 | 128 x 8 | Names |
| 1,024 | 1 | Number of multi-sounds |
| 1,025 | 64 x 11 | Multi-sounds: name (8) and length (3). The programs use the index in this list |
| 1,729 | 128 x 80 | Parameters, same format as on the disk |
| 11,969 | 10 | MIDI parameters |

## DSM-1 disk

80 cylinders, 2 sides, 10 sectors with 1,024 bytes = 1,638,400 bytes. The sectors are not interleaved. There is no directory. Sectors (starting with 0):

| Sector | Content |
|---|---|
| 3 + 4, 7 + 8 | 2 x 16 combinations with 78 bytes |
| 5 | 32 names with 8 bytes, then the first 16 programs with 48 bytes |
| 6 | 16 programs |
| 9 | Number of all multi-sounds, then for each bank: number of multi-sounds, 8 x name (8), length (3), start in the bank (3). `NOASSIGN` if not used |
| 10, 14 | Headers of the multi-sounds 1-4 and 5-8 of bank 2 |
| 12, 16 | Bank 1 |
| 18, 22 | Bank 3 |
| 26, 20 | Bank 4 |
| 60 + 385 x bank | Samples of the bank, 682 in each sector as on the DSS-1 disk |

The header of a multi-sound has 301 bytes, 4 of them are stored in a sector. It is identical to the one of the DSS-1 but a sound has only 18 bytes, the 3 bytes of the unknown length (offset 11) are missing. All addresses are relative to the start of the multi-sound.

The parameters of a program are in the order of the program parameter map of the MIDI documentation. Parameter 0 is the multi-sound: bits 4-5 bank, bits 0-3 index.

### Combination (78 bytes)

| Offset | Size | Content |
|---|---|---|
| 0 | 8 | Name |
| 8 | 1 | Voice combine mode, not required |
| 9 | 1 | Type: 0 = single, 1 = split 2, 2 = layer 2, 3 = split 4, 4 = layer 4, 5 = split/layer, 6 = multi, 7 = manual |
| 10 | 4 x 17 | Timbres A-D, only the ones required by the type are used |

| Offset in timbre | Content |
|---|---|
| 0 | MIDI channel |
| 1-3 | Program change, modulation, aftertouch on / off |
| 4, 5 | Transposition: octave (5 = 0), semitone (11 = 0). It changes the note, which also selects another sound |
| 6, 8 | Lowest and highest key, before the transposition |
| 7, 9 | Lowest and highest velocity, 0..63 |
| 10 | Number of voices, 0 = not used (?) |
| 11 | Keyboard assign mode |
| 12 | Level, 0..63 |
| 13 | Mono |
| 14 | Direction of the velocity to level, 0 = inverted |
| 15 | Tune: 0..64 = -32..32 = -1..1 semitone |
| 16 | Program |
