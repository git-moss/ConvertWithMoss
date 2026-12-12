# Dream SAM9407 Sound Bank Format Notes (`.94b`)

The sound bank format of the Dream (later Atmel) SAM9407 synthesizer chip and its compatibles,
used by sound cards such as the Guillemot Maxi Studio ISIS / Maxi Sound 64 Home Studio, the
Terratec EWS64 and the Hoontech SoundTrack. A `.94b` holds one or more instruments and drum sets
with their samples; `.94i` is the single-instrument variant and `.98b` / `.98i` belong to the
successor SAM9708. The banks are loaded into the RAM of the card,
the format is therefore an image of the chip's memory structures plus a relocation table.

## File structure

A plain sequence of chunks, no RIFF container, no padding:

| Chunk | Content |
|---|---|
| `DRCP` | Optional, only in Dream's own banks (GMBK9708, GMBK9732): 243 bytes copyright text "(c)1997 - Atmel/Dream - All rights reserved ..." |
| `PRIO` | Bank name (8 bytes, ASCII, space or zero padded) + u16 priority (0-127; 0x7F, 0 and 1 seen) |
| `IMAP` | Instrument and drum set map (u16 words) |
| `RLOC` | Relocation table: 6-byte records |
| `PARA` | All instrument parameters as u16 words |
| `SAMP` | The sample memory: 16-bit signed little-endian mono PCM |

Each chunk: 4-byte ID, u32 little-endian size, data. All values are little-endian. Files cut at a
power-of-two size are truncated downloads: their `SAMP` size points behind the end of the file.

### IMAP

u16 triples `(program, bank, offset)` until `0xFFFF`, then the drum sets as triples
`(drum set number, bank, offset)` until a second `0xFFFF`. *program* is the MIDI program number
(0-127), *bank* the variation / bank select (e.g. 0 and 8 / 0x7F for the GS variations in the GM
banks), *offset* a word offset into `PARA`. Several entries can point to the same instrument.
Single-instrument files have one entry, e.g. `0005 0037 0000 FFFF FFFF` (program 5, bank 0x37) or
for a drum kit `FFFF 001B 0000 0294 FFFF` (no instruments, drum set 0x1B at word 0x294).

### RLOC

Records of u32 *file offset* + u16 *type*. The file offset is absolute and points to a word in
`PARA` which must be adjusted when the bank is loaded to a memory address other than 0.

* Type low byte 0: the word is a pointer into `PARA` (word offset from the start of `PARA`).
* Type low byte 1, 2, 3: the words are parts of a sample address in `SAMP` (see the sample block).
  Every sample block has one record of type 1, one of type 2 and two of type 3, at fixed distances.
* Type high byte: bits 0-6 = the 256K-word page of the sample, bit 7 = a flag which is also stored in
  the sample block (bit 13 of its 3rd word, meaning unknown).

The records are the easiest way to find all sample blocks: every type-1 record points to the first
word of the fixed part of a sample block.

## PARA

All pointers in `PARA` are word offsets from the start of `PARA`.

### Instrument

A list of zone entries, 3 words each:

| Byte | Content |
|---:|---|
| 0 | Velocity low (bits 0-6); bit 7: flag (set on the first entry of instruments with two layers, but also on the single-layer PIANO.94B) |
| 1 | Key low (bits 0-6); bit 7: flag (meaning unknown) |
| 2 | Velocity high |
| 3 | Key high (bits 0-6); **bit 7: last entry** |
| 4-5 | Pointer to the sample block of the zone |

The ranges are **(low, high]**: low is exclusive. Neighbouring zones share the split key (e.g. mono
analog bass: 0-69, 69-81, 81-93, 93-105), velocity layers are 0-80 / 80-127, and the drum set
structure for key 35 has the key range 34-35. Instruments with two layers list both layers one after
the other, each covering the keyboard (e.g. GS program 26 / bank 127: 4 + 3 zones).

### Drum set

Word 0: `0xFFFF`; word 1: low byte = first key, high byte = last key (e.g. 0x23-0x31 = keys 35-49);
then one pointer per key to an instrument (zone list as above) for that key.

### Sample block

The block starts with a header of variable length: a word with flags (e.g. `0x0B2C`, `0x006C`)
followed by 2-4 pointers to sub-records inside the block, which look like envelope segments (triples
such as `1FFF DFC3 604B`), and a pointer to a small table at the end of the block (e.g.
`0011 0201 0016 0403 0000 ...`). The zone entry points to the first word of the header; the last
pointer (to the end table) is stored in the word in front of it. The fixed part follows, it is found
through its type-1 relocation record. With *S* = the word of that record:

| Word | Content |
|---|---|
| S-5 | `0xB5EC` in all blocks |
| S-4 ... S-1 | Unknown (`0814 7F00 1132 7F06`, `1834 5523 1032 6404`, ...; probably level, filter, effects sends) |
| S | Flags: `0x0080` base, bit 1 (0x02) mostly set, bits 5-6 (0x60) set on most blocks with a one-shot loop (but also on 221 with real loops), bits 8-11 sometimes set (0x0B, 0x0D) - relocation type 1 |
| S+1 | **Pitch** (s16) in 1/256 semi-tone |
| S+2 | Bits 6-9: page of the sample (as in RLOC), bit 13: flag (RLOC type bit 7), bit 14 set in the GM banks |
| S+3, S+4 | **Loop start** = `W[S+3] * 4 + (W[S+4] >> 14)`; low 14 bits of S+4 = 1 - relocation type 2 |
| S+5, S+6 | **Start** = `W[S+6] * 4 + (W[S+5] >> 14)` - relocation type 3 |
| S+7, S+8 | **End** (last sample, inclusive) = `W[S+8] * 4 + (W[S+7] >> 14)`; the low 14 bits of S+7 vary (`39C1`, `3391`, `3FF1`, ...), meaning unknown - relocation type 3 |
| S+9 ... | Further parameters (e.g. `0004 7F0E 5006 3BD1 0001 2900 ...`), unknown |

Addresses are in sample words relative to the page: the absolute sample index in `SAMP` is
`page * 0x40000 + address`. This was checked on all 2,777 sample blocks of the complete files:
start <= loop <= end lies within `SAMP` except for 28 blocks whose loop start lies a few words before
the start (all with additional flag bits in word S, possibly reverse playback).

* **One-shot:** there is no separate flag known; one-shot samples have a loop of 8 samples at the
  end of the sample (361 of 2,777 blocks have a loop of at most 16 samples, about half of them over
  silence, the others are faded by the envelope).
* Loops are exact: the single-cycle waves of mono analog bass loop over exactly one period (50, 100,
  200 and 401 samples).

### FM and ROM voices

Blocks whose header word has bit 13 set (`0x29xx`, e.g. `296C`, `292C`) are FM voices: they contain
no `0xB5EC` part and no relocated sample address but operator-like data (`CB00 0003 000A 1800 ...`).
A few PCM blocks have the `0xB5EC` part but an address which is not relocated (start near 0): they
play a sample of the ROM of the sound card. Both cannot be converted (e.g. TIMO_FM: 17 of 32 sample
blocks; the GM banks: 42-55 blocks).

### Pitch and sample rate

The samples are 44.1 kHz. The root key is

`root = 64.8 - pitch / 256` (the fraction is the fine tuning)

The constant is empirical: the measured pitch of 101 tonal samples of the GM banks gives 64.79 +-
0.11 (modulo 12); PIANO.94B gives 64.9 for all 9 zones. With 44.1 kHz the measured roots lie inside
the key ranges of their zones (e.g. PIANO: keys 55-66 -> root 59.2, keys 83-90 -> root 84.1), which
does not work for another sample rate. The difference of 4.8 semi-tones to key 60 probably comes from
the chip's internal reference rate. Between octave samples the pitch value changes by 3072
(= 12 x 256).

## SAMP

16-bit signed little-endian mono samples. The memory is divided into pages of 0x40000 words (512 KB);
each page starts with 16 zero words, the first sample of a page starts at its word 16. Samples of
one page do not cross into the next. The large GM bank GMBK9732 uses 7 pages (1.68 M words).

## Open points

* Envelopes (amplitude and probably filter / pitch), filter, LFO, volume, pan, effects sends: the
  sub-records and the unknown words of the sample block.
* The meaning of the flags (zone bytes 0/1 bit 7, sample block word S bits 1, 5, 6, 8-11, word S+2
  bits 13/14, the low 14 bits of the end address) and the blocks with a loop start before the start.
* The exact pitch constant (64.8 vs. 64.9) - a bank with a known 440 Hz sample would settle it.
* `.94i` (single instrument) and `.98b` / `.98i` (SAM9708) were not available.
* The FM voices (operators, ROM waveforms).