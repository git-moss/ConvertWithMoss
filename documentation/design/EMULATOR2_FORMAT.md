# E-mu Emulator II Disk Format

The Emulator II (1984) is the generation *below* the Emulator III whose bank format is described in
`EIII_FORMAT.md` and *above* the Emulator whose disks are described in `EMULATOR1_FORMAT.md`. It
shares the track format and the companding with the Emulator and nothing with the Emulator III,
which is a 68000 machine with an E-mu filesystem on standard MFM media - the Emulator II is a Z80
machine writing a proprietary FM track format that no PC floppy controller can read.

## The machine, as far as conversion is concerned

| Property | Value | Confidence |
|----------|-------|------------|
| Sample resolution | 8 bit, AM6072 companded (not linear PCM) | **confirmed** (service manual, audio) |
| Sample rate | 27,777 Hz, fixed | *reported*, consistent with the loop periods of the factory voices |
| Sample memory | a 512 KB address space (1 MB on the Emulator II+, as two banks), of which the sampler saves **485,888 bytes** of bank: from the bank address `0x9600` to the end of the 512 KB | **confirmed** (the bank region of every factory disk is blank behind that) |
| Voices per bank | up to 99 | **confirmed** (voice list of 99 entries, the preset directory follows) |
| Presets per bank | up to 100 | **confirmed** (preset directory of 100 entries) |
| Keyboard | 61 keys, C2 to C7 = MIDI 36 to 96 | **confirmed** (pitch of named factory voices) |
| Voice settings | filter (SSM2045 4-pole low-pass) with cutoff, Q, keyboard tracking and envelope, VCA and VCF envelopes, LFO to pitch, filter and level, level, five velocity amounts, fine tuning, chorus | **decoded** except chorus and loop-in-release (see *Voice settings*) |

## Physical layout

From *Disk layout of Emulator II floppy disks* v1.2 by ///Esynthesist (emxp.net), reverse-engineered
from oscilloscope captures on the Shugart interface, corroborated by E-mu's own service manual (the
debug monitor's `GETDISK`/`PUTDISK` read whole tracks of `E00` bytes, track numbers `0`-`9F`,
straight into linear RAM) and by the measured file sizes.

- DSDD soft-sectored 5.25" or 3.5" media, 300 RPM, **FM**, 2 sides × **80 tracks**, tracks addressed
  linearly `00`-`9F` as cylinder × 2 + side
- **1 sector per track, 3584 bytes (0xE00)** - a raw image is `2 × 80 × 3584` = **573,440 bytes**
- Track: gap `FF`, sync 4 × `00`, mark `FA 96`, track number, CRC, sync, gap, sync, mark `FA 96`,
  3584 data bytes, CRC, sync 2 × `00`, gap `FF` to the index hole

Bit level, derived from the OS 3.1 disk which EMXP publishes as both a HFE and a raw sector image of
the same disk: each FM bit cell occupies **four bits (slots)** of the HFE stream, the clock pulse in
slot 1 and the data pulse in slot 3, bits and bytes **least significant bit first**, so a track uses
only the byte values `AA`, `A2`, `2A` and `22`. `FA 96` are two ordinary data bytes - there are no
missing-clock address marks. The CRC is polynomial `8005` fed least significant bit first (reflected
form `A001`, initial value `0000`) over the payload only - the track number, or the 3584 data bytes -
stored least significant byte first.

### The data field sits at its own phase

The header and the data field of a track are written separately, which is why the distance from
the header mark to the data mark is not what the published description says: the Emulator II - and
the images which the current HxC tools generate for it - puts **one sync byte, seven and a half
bytes of gap and four bytes of sync** between the header CRC and the data mark, i.e. the data mark
starts half a byte earlier than a byte-aligned reading expects. The older synthetic corpus of 1,437
disks has a whole byte there. A decoder which assembles bytes from the start of the track and looks
for `FA 96` on byte boundaries therefore read the synthetic corpus and **not a single track of the
90 factory disks**. `EmuFmDecoder` now works on the single flux pulses: it finds the 64-slot pulse
pattern of the mark at any phase, reads the header behind it, then finds the data mark again at any
phase behind the header CRC. With that all 160 tracks of every factory disk, the OS 3.1 disk and the
synthetic corpus decode with valid CRCs; re-encoding the decoded OS 3.1 disk with `EmuFmEncoder`
reproduces the HxC image **byte for byte**, which pins the field spacing exactly.

### Image containers

| Extension | Meaning |
|-----------|---------|
| `.hfe` | HxC Floppy Emulator container, 2,540,544 bytes for an EII disk: 80 tracks, 2 sides, encoding `0x03` (`HfeFile.ENCODING_EMU_FM`), interface `0x0B` (`FLOPPYMODE_EMU_SHUGART`), 312 kbit/s, track list at block 1, track *i* at block 2 + 62·*i* with 31,250 bytes, padding `AA` |
| `.emuiifd` | HxC's extension for the **raw sector image**, 573,440 bytes |
| `.img` | the same raw bytes |
| `.E2O` | an operating system on its own, 72,704 bytes = the first 72,704 bytes of a disk (emxp.net publishes 2.1 / 2.3 / 3.0 / 3.1 / 2.6HD / 3.1HD) |
| `.eii` | a **bank file**: the bank memory alone, without the operating system, **485,887 bytes** = the 485,888 bytes the sampler saves less one. This is the *Sound Designer for EII* file of Digidesign's 1985 Macintosh software, which received the bank from the sampler over its RS-422 interface; EMXP's CDS3TOOL extracts them from the CDS3 CD-ROMs, EMXP writes them, and Arturia's *Emulator II V* imports them, which is why libraries in this form circulate. The bank starts at the first byte; the reader locates it from the self-pointers of the voice records anyway, so a file with a header in front of the bank is read too |

### OS extent

`EMUIIOS31.E2O` is byte-identical to the first 72,704 bytes of the OS disk, so the OS occupies tracks
0-20 and the **bank starts at track 22, offset `0x13400`** (78,848); across the synthetic corpus the
first block that differs between disks is exactly there. The bank region is tracks 22-159 =
494,592 bytes, but the sampler writes only its **bank memory of `0x76A00` = 485,888 bytes** into
it - from the bank address `0x9600` to the end of its 512 KB address space - and the last 8,704
bytes of the region are zero on every one of the 90 factory disks, including those whose last
voice reaches the end (its audio stops at `0x769FF`). A disk without an operating system is
possible - the machine loads a bank from the disk once it has booted from another one - which is
what the creator writes when no system file is named.

## Bank layout

The bank is the memory image of the operating system, so its layout is that of the OS data
structures. It is loaded at CPU address **`0x9600`** of the parameter memory: every 16-bit pointer
in the bank is `0x9600 + offset`, which is what identifies the voice records (see below). The
addresses of the sample memory (24 bit) use the same base: the audio at bank offset `x` has the
address `0x9600 + x`. All offsets here are relative to the bank start.

| Offset | Size | Content |
|--------|------|---------|
| `0x000` | 12 | blank (12 spaces on every disk) |
| `0x00C` | 11 × 61 | the expanded key maps of the selected preset, one byte per key of the 61-key keyboard (see *The selected preset*) |
| `0x2AB` | 35 | the header, name and parameters of the selected preset |
| `0x2CE` | 1 | the number of the selected preset |
| `0x2CF` | 99 | the **voice list**: the identifier of each voice number, `0x9B` + record index, 0 for an unused number |
| `0x332` | 2 × 100 | the **preset directory**: for each preset number from 1 the address (16 bit little-endian) of the length word in front of its record - the one in front of the chain or the end of another record -, 0 for an empty preset; the order is the one of the preset numbers, not of the records in memory. On 38 of the 90 factory disks it also holds one or two addresses between `0xFF58` and `0xFFD6` which are not part of the chain (not decoded) |
| `0x4BE` | 2 | the address of the length word in front of the preset chain |
| `0x4C0` | 2 | the address of the length word 0 which ends the preset chain: the start of the sample memory, the region start of the first voice on 83 of the 90 factory disks |
| `0x4C2` | 3 | the address behind the used sample memory: the end of the last voice region on 81 of the 86 disks with voices, behind it on the others |
| `0x4C5` | 3 | the address behind the sample memory, `0x80000` on 52 disks; the 38 disks with the additional directory entries hold a smaller value |
| `0x500` | 256 × n | the **voice records** |
| behind them | | the **preset records** |
| further behind | | the **sample memory** |

### Voice records

An array of **256-byte records from `0x500`**, each starting with the tag bytes `04 03`. The record
is the runtime structure of a voice, so most of it is the state of the sampler's playback engine;
the part which describes the sample is:

| Offset | Size | Content |
|--------|------|---------|
| `+0x00` | 2 | tag `04 03` |
| `+0x02` | 3 | the **counter block**: playback start − 1, 24-bit little-endian |
| `+0x06` | 3 | `0x500000` − the number of frames in front of the loop: the negative count the address counter is loaded with |
| `+0x0A` | 3 | loop start − 1 |
| `+0x0E` | 3 | `0x500000` − loop length (`0x600000` − loop length when flag bit 3 is set) |
| `+0x13` | 3 | the same |
| `+0x22`, `+0x26`, `+0x95`, `+0xA9` | 2-3 | pointers into the record itself: `0x9B00 + 0x100 × index + offset`, so the high byte names the record |
| `+0xBA` | 12 | name, ASCII, space padded |
| `+0xC6` | 1 | flags (the switches of the Voice Definition module, see *Voice flags*): bit 0 (`0x01`) = solo mode, **bit 2 (`0x04`) = loop on**, bit 3 (`0x08`) = alternating loop (`<-->` mode), bit 4 (`0x10`) = backwards, bit 5 (`0x20`) = loop in release; `0x24` (looped) and `0x20` (not looped) are the usual values, bit 1 is not decoded |
| `+0xC7` | 3 | **region start**, an address: the memory of the voice |
| `+0xCA` | 3 | **slot size** = the audio up to the end of the loop + 4 (+ 2 without a loop); the next voice's start on a contiguous bank |
| `+0xCD` | 3 | **loop start**, an address: the audio in front of it plays once |
| `+0xD0` | 3 | **loop length** in frames; 1 or 2 when the voice has no loop |
| `+0xD3` | 3 | **playback start**, an address: the region start on 3,707 of the 3,848 factory voices, later on the others |
| `+0xD6` | 3 | the number of frames from the playback start to the end of the loop + 4 (+ 2 without a loop) - the slot size for a voice which plays from its region start |
| `+0x1A`-`+0xB9`, `+0xF0`-`+0xFF` | | the settings of the voice: filter, envelopes, LFO, level, velocity (see *Voice settings*) |

**The loop is the end of a voice.** Its memory region holds the audio in front of the loop, then
the loop, then the padding; the sampler plays the first part once and then repeats the loop - or
plays it once when the loop is switched off - and nothing lies behind it. `Piano A 2` of *Grand
Piano & Strings* shows it in the audio: the level of the 12,295 frames behind its "sample end"
continues the decay of the 33,657 frames in front of them, with the pitch of the note. The first
description read `+0xCD` as the sample end and `+0xD3` as the loop start, and it took bit 1 of the
flags for the loop switch, so it looped the beginning of 274 voices and cut the loop region off
all others.

The counter block proves the reading: it holds exactly what the channel is loaded with, and on
3,727 of the 3,768 factory voices whose block is valid the number of frames it plays and its loop
equal the ones computed from the fields above (the other 41 differ by 4 frames). The block is
different on the 80 voices with flag bit 4 - they play backwards, so their counters start at the
end of the region and count from `0x700000` - which is why the fields above and not the counters
are what the reader uses; the counters serve as the check.

### Voice flags

The operating system (`EMUIIOS31.E2O`, the Z80 code of the Voice Definition module) toggles one
bit of `+0xC6` per switch - the code loads the mask and the offset `0xC6` and shows *yes* when the
bit is set: `0x01` *Solo Mode*, `0x08` *<--> Mode*, `0x10` *Backwards* and `0x20` *Lp in Rls*;
the loop switch is `0x04`. The factory disks agree: the 80 voices with `0x10` are mostly `*1` and
`*2` copies of string, brass, flute, organ and bass voices, and their counters run from the end of
the region; the 160 voices with `0x08` count the loop from `0x600000` (both loop counters); `0x20`
is set on 3,470 of the 3,624 voices - the sampler keeps looping in the release by default. Bit 1
(270 voices) stays undecoded.

ConvertWithMoss reads `0x08` as an alternating loop, `0x10` as a reversed zone and a cleared `0x20`
as a loop which ends at the release. When writing, an alternating loop sets `0x08` and counts its
loop counters from `0x600000`, a loop which does not end at the release sets `0x20`, and a reversed
zone is written with its audio reversed (and its loop mirrored) instead of the backwards flag,
whose counters are not fully understood for looped voices.

Two kinds of voices play from elsewhere than their region start. The `*1` copies of the stacked
strings (*Stacked Strings*, *Grand Piano & Strings*, *High Strings*, ...) start a few frames in
front of the loop start and are the sustain-only layer of the stack, and the fifteen voices of
*Mallet Cymbals* are windows into one 17-second recording which they share - their loop fields are
those of the whole recording and only the playback start and the length field at `+0xD6` describe
the window. The reader therefore plays from `+0xD3` for the smallest of: the frames up to the end
of the region, the length field, and the frames up to the end of the loop.

On the factory library 3,311 of the 3,848 voice records have the loop bit set.

### Voice settings

The bytes `+0x1A` to `+0xB9` and `+0xF0` to `+0xFF` hold the settings of the voice - filter,
envelopes, LFO, level, velocity and tuning - in the form the playback engine uses, not as the
0-99 values the front panel shows: five 16-entry **velocity tables** (one entry per velocity zone,
entry 0 for the highest velocity), the **counters** of the envelope stages, and **pointers** into
the depth tables of the LFO. The meaning of the bytes and the laws were established by pairing
9,563 voice records - 3,121 of the factory library and 6,442 of OMI's *Universe of Sounds Vol. 1*
- with the zones of the SoundFont conversions which EMXP made of the same banks (archive.org,
`omi-uos-vol.-1-sf-2.7z`): for every SoundFont generator the byte (or pair of bytes) which is a
pure function of it, then the law from the paired values. `Emulator2VoiceSettings` implements it.

| Offset | Content | Law |
|--------|---------|-----|
| `+0x1A` | fine tuning | signed byte, 1/64 semitone (1.5625 cents) |
| `+0x1B` | high nibble: velocity to VCA attack | 0-15, EMXP writes 1333 timecents per unit; the model's time velocity tracking = n / 15 |
| `+0x1C` | LFO delay | (byte − 1) × 10 ms |
| `+0x1D` | LFO rate | Hz = 0.0669 × 2^(byte / 15.67), e.g. `0x60` = 4.7 Hz (fit to 20 values, median error 0.013 octaves) |
| `+0x1F` | high nibble: filter keyboard tracking | 8 = one octave per octave (Sound Designer displays "1.0 octave/octave" for the default `0x80`; EMXP writes 750 cents per unit) |
| `+0x25` (= `+0x93`) | filter envelope amount | a table: `0x14` = 1440 cents, `0x54` = 6000, `0xCC` = 12000 (about (value + 16) × 60 cents up to `0x88`, compressing towards 12000); `0x04` = none |
| `+0x28`/`+0x2A`/`+0x2C` | LFO to pitch / filter / level | 16-bit pointers into the depth tables: index = (high byte − `0x1C`) × 4 + low byte; pitch 1..8 = 13, 20, 26, 29, 35, 39, 41, 45 cents; filter 1..12 = 340 .. 1496 cents; level 1..9 = 1.6 .. 6 dB |
| `+0x2E` | filter envelope sustain | 0..`0x1E` = 0 .. 84 % of the amount, `0x1F` and `0x63` = full (EMXP maps both to 0, which contradicts the trend of the values below) |
| `+0x2F` | flags | bit 7 = filter envelope inverted (98 % of the negative amounts, 0 % of the positive ones); bits 0-6 enable the real-time control destinations 1-7 for the voice (see *Real-time controls*) |
| `+0x30`-`+0x3F` | cutoff per velocity zone | `0x0F` = 20 Hz, `0x59` = 310 Hz, `0x81` = 900 Hz, `0xB1` = 4.7 kHz, `0xFB` = 19.2 kHz - a table, about 20 units per octave in the middle; `0xF9` and above is open. Entry 0 − entry 15 = velocity to cutoff, −59.4 cents per unit |
| `+0x40`-`+0x4F` | level per velocity zone | `0xFF` = 0 dB, `0xF1` = −4 dB, `0xE7` = −7 dB, `0xD8` = −11 dB, `0xAC` = −19 dB; entry 0 − entry 15 = velocity to level: `0x1E` = 4 dB, `0x3C` = 8 dB, `0x78` = 22 dB, `0xA5` = 40 dB |
| `+0x50`/`+0x60`, `+0x70`/`+0x80` | VCF and VCA attack per velocity zone | counter pairs (passes, increment): time = 2.55 s × passes / increment; entry 0 is the parameter, the other entries the velocity variants |
| `+0x90`/`+0x92`, `+0x9E`/`+0xA0` | VCF decay, release | counter pairs (passes, negative increment): time = 2.55 s × passes / (256 − low); `255`/`0` = hold |
| `+0xA5`/`+0xA7`, `+0xB3`/`+0xB5` | VCA decay, release | the same |
| `+0xA9` | VCA envelope sustain | `0x07` = off (−144 dB), `0xDF` = −20 dB, `0xF7` = −5 dB, `0xFF` = full; a table |
| `+0xF0`-`+0xFF` | Q per velocity zone | `0x17` = 1 dB, `0x3F` = 8 dB, `0x73` = 20 dB, `0xD5` = 94 dB; below `0x17` none |

The envelopes run on a **10 ms tick**: an attack ramps a 255-step level up by the increment every
tick, a decay or release ramps it down by 256 − low, and the high byte counts the passes, so the VCA
times follow from the counters exactly (3,727 of 3,768 valid pairs within a few frames, the rest
differ by 4 frames). The VCF stages use the same counters but EMXP maps them through a curve
which is steeper for short times - 0.05 → 0.17 s, 0.51 → 1.45 s, 2.55 → 3.2 s, equal from 5 s on -
which the filter's exponential response to its envelope explains; the reader takes EMXP's curve as
the reference, it is not measured on hardware. The counter pair `255`/`0` is a stage which holds
its level (no decay, a release which never ends), which EMXP writes as 100 s.

**The envelope stages.** Each stage of the two envelopes is a block of 7 bytes which the playback
engine walks through: the pass counter, a copy of it, the increment, the level the stage starts
from, the level it moves to and a pointer to the next block (`0x9B00 + 0x100 × record + offset`, or
`0x0FF3` behind the release). The blocks of the VCF are at `+0x90` (decay), `+0x97` (sustain) and
`+0x9E` (release), those of the VCA at `+0xA5`, `+0xAC` and `+0xB3`; the attacks are the velocity
tables at `+0x50`/`+0x60` and `+0x70`/`+0x80`, which start at the levels `+0x24` and `+0x20` (0)
and rise to `+0x25` (the filter envelope amount) and `+0x21` (`0xFF`). On all 3,624 voices of the
90 factory disks the copies agree: the pass counters are stored twice, the VCA decay starts at
`0xFF` and moves to the VCA sustain `+0xA9`, which `+0xAF` and `+0xB6` repeat; the VCF decay starts
at the amount (`+0x93` = `+0x25`) and moves to a sustain target which `+0x9A` and `+0xA1` repeat
(`+0x94`). This target does not follow from the VCF sustain value `+0x2E` by one law - e.g. `0x0C`
gives `0x4C` on an amount of `0xCC`, `0x00` gives `0x94` on an amount of `0x30` -, so how the
sampler derives one from the other is not decoded; the writer sets the target to the sustain level
times the amount, which is exact for no and for a full sustain.

**The envelope times.** The attack, decay and release counters of the factory voices use only 31
pairs, from 0.01 to 15.3 seconds (passes / increment: 1/255, 1/127, 1/85, 1/63, 1/51, 1/42, 1/31,
1/25, 1/21, 1/17, 1/14, 1/12, 1/9, 1/8, 1/6, 1/5, 1/4, 1/3, 2/5, 1/2, 2/3, 3/4, 1/1, 4/3, 3/2, 2/1,
5/2, 3/1, 4/1, 5/1, 6/1), the attacks also 0/0 (instant), the decays and releases the same pairs
with 256 − increment as their low byte and 255/0 to hold. The velocity variants of an attack table
step through these times: entry *k* is the attack of entry 0 plus round(*n* × *k* / 15) steps,
*n* being the velocity to attack amount of `+0x1B` - exact on all tables with the amounts 1, 7
and 15, within one step on the 956 tables of all amounts (no weight per entry fits all amounts
exactly; the front panel's 0-99 scale is presumably finer than these steps). No voice with an
amount of 0 has a varying table.

One setting the SoundFonts cannot carry stays undecoded: the chorus (a second, detuned channel),
presumably bit 1 of the flags (*loop in release* is bit 5, see *Voice flags*). Cross-check of the reading
against the SoundFont route through the model - every preset of the 90 factory disks read from
the disk and from EMXP's SoundFont, 512 presets and 3,543 zones compared attribute by attribute:
cutoff within 15 % on 97 %, VCA attack / decay / release within 15 % on 98 / 96 / 96 %, VCF stages
within 30 % on 98 %, sustains and velocity depths exact on 99 / 96 %, tuning and gain exact. The
remaining differences are EMXP's - it gives the copies of a voice (`*1`) the values of the
original, and it writes 19.2 kHz as a filter where this reader leaves the filter open - except
for 68 of the 9,563 zones, whose cutoff table holds a cutoff while EMXP writes none.

The old table position `0x5BA` of the first description was the name field of this record;
counting the records from `0x502` put the tag bytes at the end of the previous record, which is why
the presets seemed to start inside the last voice.

### The heap

Voice records and preset records share the memory behind the key maps. Usually all voices come
first and the presets follow, but a bank saved with an empty preset selected starts with that
preset's record at `0x502` and continues with the voices in the next 256-byte slot (*Marcato
Strings*, *Grand Piano #2*, *Conga*). The reader therefore walks the heap: a slot which starts with
`04 03` is a voice record, otherwise a chain of preset records is expected, and after a chain the
next voice slot is the next multiple of 256 bytes.

### Preset records

The two bytes in front of the first preset record hold its length, and **every record ends with
the length of the next one** (0 ends the chain). Behind the chain the heap holds leftovers - the
records of deleted presets, and on some banks memory that never was a preset - into which a stale
length word can point, so a record is only taken for a preset when its header has the small bytes
and the top bit and its key ranges have counts and cover at most the 61 keys; the leftovers fail
that with random bytes. The name is no criterion: the first reader required ASCII and stopped at
the signature presets of the Northstar and OMI libraries, which lost the presets behind them on
142 of the 1,481 banks of the community library, 792 presets (*Bamboo Flute Fx*: 2 of 10 survived). A record:

| Offset | Size | Content |
|--------|------|---------|
| `+0` | 9 | header `01 04 00 00 00 00 02 03 89` on the newer OS versions, `01 00 00 00 00 00 00 00 81` / `00 … 80` on older ones; `00 00 00 01 04 00 02 03 89` on the first record of some chains; the top bit of the last byte is always set; the eight bytes in front of it are the **real-time controls** (see below), which is why they are always small values (0 to 6) |
| `+9` | 12 | name, space padded; ASCII, except that the Sound Designer software of the Macintosh wrote its Mac Roman characters into it - `p&c© 1986 N*` is the signature preset of the Northstar libraries - and some names end with a stray tab or carriage return |
| `+21` | 14 | parameters (*unknown*, `00 0B 00 00 00 00 00 00 00 00 00 00 50 04` is the most frequent) |
| `+35` | | the **key range entries** |
| | 4 | end marker `00 3D 00 00` (`0x3D` = 61 = the key behind the keyboard) |
| | 2 | length of the next record |

A key range entry is 5 bytes: `[mode << 6 | count] [flags] [voice] [transposition] [level]`.
The count is the number of keys, the ranges follow each other from the lowest key and sum to 61 -
or to less, when a preset leaves the upper keys unassigned (47 of the 7,800 presets of the
community library, e.g. `Crowd Noise` with 18 keys). The mode tells **which of the two voices the
entry sets**: 2 the first voice, 1 the second voice (its voice, transposition and level are then in
the bytes of the entry) and 3 both - the second voice follows as 3 more bytes `[voice]
[transposition] [level]`. **A voice which an entry does not set continues from the previous entry**,
with its transposition rising by one per key; voice 0 means none. This is how the sampler expands
the entries into the key maps: all 5,489 keys of the selected presets of the 90 factory disks
match it. 1,021 entries of the factory disks have mode 1, 639 of them with voice 0 - a single key
which only drops the second voice and keeps playing the first one, e.g. key 64 of `Synth Strg 1`. The
voice is a 1-based *voice number*, resolved through the voice list at `0x2CF` to a record; a bank
without a voice list numbers its records in their order. The level is `0x70` on 361 of 375 factory
ranges.

The second byte holds the flags of the range, which the sampler expands into the ninth key map
(see *The selected preset*): bit 3 (`0x08`) is set on most entries and not decoded, **bit 5
(`0x20`) switches the voice and bit 6 (`0x40`) the second voice to the non-transpose mode**. The
code which packs the key maps into a record (`0x3910` in the OS file) starts a new entry where
this byte changes; the *NonTransp. Mode* function sets the bit for the keys of a range (`0x20` or
`0x40`, depending on the voice which is edited) and the playback code replaces the transposition of
a key by `0x10` - the recorded pitch - when it is set. None of the factory disks uses it.
ConvertWithMoss reads it as a key tracking of 0 and writes it for a zone with a key tracking below
50 %; the root key stays where the transposition puts it, which is the key that plays the recorded
pitch.

### Real-time controls

The first 8 bytes of a preset record are the Real Time Control module of the preset: one byte for
each of the 8 sources of the operations manual which holds the destination the source controls.

```
source:      1 left wheel, 2 right wheel, 3 pedal, 4-6 MIDI control A-C, 7-8 footswitch 1-2
destination: 0 off, 1 pitch, 2 filter Fc, 3 level, 4 LFO to pitch, 5 LFO to filter Fc,
             6 LFO to level, 7 attack rate (sources 1-6); 0-5 the footswitch functions (7-8)
```

The common header `01 04 00 00 00 00 02 03` is the setup of the factory library: the left wheel
bends the pitch, the right wheel - the modulation wheel - dials in the vibrato and the footswitches
have the functions 2 and 3. The older `01 00 …` leaves the right wheel unassigned; `00 00 00 01 04
00 02 03` assigns the pitch and the vibrato to the MIDI controls A and B instead of the wheels.
Which MIDI controllers these receive is presumably held in the preset parameters, which are not
decoded.

A voice exempts itself from a destination by clearing bit *n* of its flags at `+0x2F` for the
destination *n* + 1 - the *Control Enable* function of the Voice Definition module. The bit
positions follow from the 4 bank files of the test corpus (216 voices): every voice without an LFO
amount has the bits of LFO to pitch, filter and level (`0x08`, `0x10`, `0x20`) set; 45 of the 46
voices with a vibrato depth clear `0x08`, 15 of the 16 with an LFO amount on the filter clear
`0x10` and 14 of the 16 with one on the level clear `0x20` - `0x7F` (all enabled) becomes `0x77`,
`0x6F` and `0x5F`.

**The amount of a voice has priority over a real-time control.** The operations manual states it
for the three LFO destinations ("this function is operative only if Voice Definition function 23A
is set at 00"), so the wheel only dials an LFO routing into the voices which have no amount for it.
The factory voices additionally exempt themselves where they have an amount. How deep the wheel
modulates when it is fully up is not documented; the converter takes the largest value of each
depth table.

ConvertWithMoss reads an LFO routing which the right wheel controls, which the voice enables and
for which the voice has no amount as a modulation wheel depth of the largest table value. When
writing, the right wheel of a preset is assigned to the first LFO routing - pitch, filter, level -
which one of its zones only dials in with the modulation wheel (no assignment otherwise); a voice
enables only the LFO routings which it leaves to the wheel.

### Key mapping

The transposition is stored for the first key of a range and rises by one per key. **Key index 0 is
MIDI 36 and the value `0x10` plays a voice at its recorded pitch**, so

```
MIDI note = 36 + key index
root key  = MIDI note of the first key + 0x10 − transposition
```

This was settled with the factory disk *Grand Piano*: its six voices `piano A2`, `F#3`, `D4`,
`A#4`, `F#5` and `D6` measure 111.6, 187.7, 295.5, 470.8 and 750.7 Hz - their names in scientific
pitch - and the rule puts every one of them exactly on the key of its name (45, 54, 62, 70, 78, 86);
the Rhodes voices of the community disk *CLAVINET* (98 Hz = G2 on key 43, 196 Hz on 55) confirm it.
The first description used key 26 and the unity value `0x0E`, which is the same mapping shifted by
an octave: it was derived from a 12-string guitar disk whose preset is transposed down an octave in
the way guitar music is written, and it put every converted preset an octave too low.

### The selected preset

The eleven 61-byte tables at `0x00C` are the working copy of the selected preset which the OS keeps
expanded per key: voice number, voice identifier, transposition, the voice number and the
identifier of the second voice, its transposition (a copy of the first one when the range plays
one voice), level (`0x70`), second level, the flags of the entry (`0x1F4`), a table which is `0x0F`
except at the first key of each range, and a zero table - the order in which the OS unpacks an
entry. They only describe the selected preset, which is why
the first reader, which read them, saw one preset per disk - the factory disks hold up to 18.

### Sample memory

The audio follows the records: on 83 of the 90 factory disks the region of the first voice starts
exactly at the **length word 0 which ends the preset chain** (on 7 of them its two bytes belong to
the voice), and the voices' slots follow each other without gaps in the order in which the voices
were recorded. The counter block of a voice holds its playback start − 1 (3,544 of 3,624 voices),
so the sampler plays from the address itself. The first description took the addresses for bank
offsets, which put the audio `0x95FE` bytes behind the end of the chain.

The sampler lets a voice be recorded into the whole of its address space but saves only the bank
memory below `0x80000` − `0x9600`, so the audio behind bank offset `0x76A00` is on no disk: 124
voices on 32 of the 90 factory disks reach beyond it - *Orchestra Tune* by 26,859 frames, *Grand
Piano* by 121 - and none of the OS 3.1 messages knows a bank on two disks (its "Insert Another
Disk" prompts belong to the disk copy and format functions). Such a voice is cut at the end of
the bank memory and noted when a preset plays it; the first description took the whole 494,592-byte region for bank
memory and read the blank last 8,704 bytes as audio, and reported the bank as continued on another
disk.

### The sample encoding

The service manual settles it: "Each output channel consists of an input latch (74HCT374), a DAC
(6072), a VCF/VCA (SSM2045) and a switched capacitor filter". The **AM6072 is a companding DAC**, so
the expansion is done in hardware and the stored byte is already the code of the converter: a sign
in bit 7, a chord in bits 6 to 4 and a step in bits 3 to 0, and

```
magnitude = ((step * 2 + 33) << chord) - 33          full scale 8031
```

The same code is confirmed one-to-one on the Emulator, whose EMXP SoundFonts are exactly this
expansion × 0.7 for all 256 byte values (see `EMULATOR1_FORMAT.md`). `EmuCompanding` holds the
transfer function in both directions for the Emulator and the Emulator II; the Emax keeps its
own copy in `EmaxConstants`.

Unlike the Emulator, the **Emulator II stores its audio pre-emphasized** and de-emphasizes it when
it plays it. The SoundFonts which EMXP makes of the factory disks are the expansion through a
first-order de-emphasis

```
y[n] = 0.9805 × y[n−1] + 1.75 × magnitude[n−1]
```

The fit to the 10 samples of *ARP 2600* gives the same coefficients to four digits with a
remaining error of 0.01 %; the raw expansion correlates only by about 0.3 with them. The filter
lowers the treble by 6 dB per octave against the bass (the pole is at about 87 Hz), which is why
the expansion alone sounds harsh. It is applied in the order in which the voice plays, from the end
for a voice which plays backwards. It raises the low frequencies up to 22× (with the gain of
`EmuCompanding`), so 2 % of the factory voices - drums with a strong low thump, e.g. *Snare* of
*Bass, Synth, Drums* - exceed 16 bit; the reader attenuates them to fit and raises the gain of their
zones by the same amount. The writer stores the audio pre-emphasized with the inverse filter.

## The converter

`Emulator2Detector` reads `.img`, `.emuiifd` and `.hfe` disk images and `.eii` bank files; every
preset of a bank becomes one multi-sample: a zone per key range with the key range, the root key,
the name, the loop and the expanded audio of its voice - from the playback start to the end of
the loop -, and the second voices of the ranges as a second group. Over the 90 factory disks this
gives **605 presets** with 5,214 zones, 4,254 of them looped (the first reader gave one preset per
disk with an octave error and loops on unlooped voices; 5 disks it could not read at all; the
second lost the loops of all but 274 voices); 26 disks of the older community corpus give 125. The
bank files which the tests used were carved out of the factory images; they decode to the same
zones as the disks, less the one frame their last byte would have held.

`Emulator2Creator` writes a bank disk from one multi-sample or from a library: each multi-sample
becomes a preset, the zones of its first group the voices of the key ranges, the zones of its second
group their second voices, identical audio is stored once. The audio is mixed to mono, re-sampled to
27,777 Hz and companded, and cut at the end of the loop, since the sampler plays the loop as the end
of a voice; the voice records take their settings from the voice `piano A2` of the disk *Grand
Piano* with the name, the addresses, the counter block, the loop flag and the pointers replaced
and with the fine tuning, the level table, the LFO (rate, delay, the three depth pointers), the
real-time control enable flags, the VCA envelope with its velocity to attack, the cutoff and Q
tables, the keyboard tracking and the filter envelope (amount, direction, stages, sustain, velocity
to attack) of the zone - a round trip of the 3,624 factory voices through the model gives the same
settings again, except for a velocity to cutoff which reaches the full range of the model, which
comes back 1 % smaller -, the preset records, the preset directory, the memory pointers at `0x4BE`-`0x4C7` and the key maps of
the first preset are written as described, each voice starts with 2 blank frames like the voices of
the factory disks (1,018 of 1,174 start with two silent bytes; EMXP leaves them out of its SoundFonts,
which is why its samples start 2 frames behind the address, and so does the reader when both bytes
are silent and the loop does not start in front of them, which keeps a round trip unchanged), the sample memory starts directly behind
the length word which ends the preset chain and ends at the 485,888 bytes the sampler saves, and the
operating system is copied from the `.E2O` file or disk image named in the settings. The image is
written as a HFE with the field spacing of the HxC images or as a raw `.emuiifd`. Round trip: the
15 presets of *Grand Piano* converted to SFZ and back to a disk read back with identical key
ranges, roots, lengths and loops.

### Still to decode

The chorus switch of a voice (presumably bit 1 of the voice flags at `+0xC6`), the high nibble of
`+0x1E` (an amount of 0 to 15 on 490 voices, mostly brass, sax and
synthesizer voices), the relation of the VCF sustain target to the sustain value (see *Voice
settings*), the preset parameters (presumably the arpeggiator, the MIDI setup with the controller
numbers of the MIDI controls A to C, and the pitch bend range) and bit 3 of the flags of a key
range entry.
