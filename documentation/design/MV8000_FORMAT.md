# Roland MV-8000 patch format (.MV0) — reverse-engineered

## Container (IFF-like, all values big-endian)

```
offset  size  content
0       4     "MVFF" magic
4       4     u32 size of everything after this field (fileSize - 8)
8       4     u32 version (0x75 in all factory files)
12      4     form type: "PAT " = patch. Other forms exist: "MFXA" = MFX effect
              preset (e.g. MV-8800 bass-synth presets, no sample data) — not a patch.
16      ...   chunks: 4-char id + u32 size + payload, no padding
```

Chunks in a patch file, in order:

| id     | size      | content |
|--------|-----------|---------|
| `FMT ` | 12        | u32 0, u32 1 (patch count?), u32 sample count |
| `PRM ` | 15862     | patch parameters (fixed size, bit-packed, see below) |
| `SMPL` | variable  | u32 0, then per sample: `PRM ` (38 bytes) + `WAVE` (4 byte header + PCM) |

## Sample sub-chunks inside SMPL

Per-sample `PRM ` (38 bytes):

```
offset  size  content
0       4     u32 = 2 (constant; format/type tag)
4       4     u32 sample ID — referenced by SMT slots (unique, arbitrary base)
8       12    name, ASCII. Stereo pairs are stored as two mono samples whose names
              end in 0x7F 'L' / 0x7F 'R' (consecutive IDs, L first)
20      4     u32 start point (frames)
24      4     u32 loop start (frames)
28      4     u32 end point (frames, exclusive; it is the loop end as well)
32      1     0x27 in all factory samples, 0x00 or 0x25 in later Roland kits (the
              MV-8800 loads all of them; meaning unknown)
33      1     root key (MIDI note; 36 or 60 for unpitched material)
34      4     u32 BPM × 100 (12000 = 120.00 in all factory samples); the first byte
              is 1 for an interleaved stereo sample (e.g. 28 of 31 samples of
              TR-808mk2, 12 of 16 of Dirt & Grime, all of CR-7800), followed by a
              24-bit BPM × 100. The end point and the wave size count stereo frames
```

`WAVE` payload: a 4 byte header which is 0 in all Roland samples, followed by 16-bit
big-endian signed PCM (mono, or interleaved stereo if flagged, see above). The device
sample rate is fixed 44.1 kHz (no rate field exists). The MV-8800 (OS 1.01) refuses a
patch with 'Unknown file format' if the header is not 0 (issue #520). The frame
positions of the playback points count from the first frame after the header.

The end point may be at the end of the wave data: all samples of the later Roland kits
(TR-527, Dirt & Grime, CR-7800) end exactly there. The end point is exclusive: for a
forward loop the frame *at* the end point continues the waveform at the loop start
(tested on the 172 factory loops with integer loop points - the frame at `end`
matches the loop start with a median error of 0.1 % of the level, the frames before
and after it do not).

**The three playback points are stored a second time in every SMT slot which
references the sample (see the slot layout below), and the hardware plays and
displays the slot copy.** In all 1918 slots of the factory patches both copies are
identical. A slot whose points are left at zero is silent on the device (end point
0), whatever the sample parameter block says - files written by ConvertWithMoss
before 20.2.0 did exactly this.

## Patch PRM chunk (15862 bytes)

Bit offsets are MSB-first within the whole chunk unless marked otherwise.

```
bytes 0-7      u32 3 (constant), u32 flags (0; 0x0F seen in 5 factory kits)
bits 64-148    patch name, 12 × 7-bit ASCII
bits 148-155   category, 7-bit; values = Roland XV-5080 category enum
               (verified: PNO=1 EP=2 KEY=3 BEL=4 MLT=5 ORG=6 AGT=9 EGT=10 BS=12
                SBS=13 STR=14 BRS=19 SBR=20 SAX=21 HLD=22 SYN=27 BPD=28 SPD=29
                VOX=30 PRC=34 DRM=37)
bits 155-416   patch common parameters (mostly undecoded; patch-level defaults)
bytes 52-147   note→partial table, 96 entries: entry k = MIDI note (k + 21);
               value 0x7F = unassigned, else 0x80 + partial index.
               (K=21 anchored by the factory Grand Piano: table starts at the
               88-key bottom A0=21 and its top zone ends exactly at its top
               sample A6=93.)
bytes 148-15795  96 partial records × 163 bytes (byte-aligned)
bytes 15796-15861  66-byte tail, byte-identical in all factory files
```

### Partial record (163 bytes = 1304 bits, bit offsets relative to record start)

All positions below are confirmed by the firmware descriptor tables (fw).

```
bits 0-84      partial name, 12 × 7-bit ASCII ("Init Partial" = unused default)
bits 84-91     7-bit field, default 0; the firmware stamps 0x27 on used partials
bits 91-98     partial level (0-127, default 127)
bits 98-105    partial pan (1-127, default 64)
bits 105-110   mute group (5 bits, 1-17 = Off + group 1-16, default 1=Off)
bits 110-117   unknown (0-127, default 127)
bits 117-124   unknown (0-127, default 100)
bits 124-131   unknown (0-127, default 100)
bits 131-138   partial coarse tune (16-112, 64 = 0, ±48 semitones)
bits 138-145   partial fine tune (14-114, 64 = 0, ±50 cent)
bit  145       unknown switch, default 1
bits 146+210k  SMT slot k (k = 0..3), 210 bits each — see below
bits 986-993   unknown (14-114, 64 center; mostly 64 in factory content)
bits 993-1298  TVF / TVA / LFO block — see below
bits 1298-1304 padding
```

### SMT slot (210 bits, offsets relative to slot start = record bit 146 + 210k)

All positions (fw). Slot 1 has three small fields at [0..7) (w1/w5/w1, unknown); on
slots 2-4 the firmware lists [0..7) as a 14..114 center-64 field (unknown, 64 in all
factory files).

| bits      | field | notes |
|-----------|-------|-------|
| [7..23)   | sample ID: 16-bit region, value 0..9999 right-aligned (read [9..23)) | 0 = slot unused |
| 23, 24    | switches; 23 is set on used slots | exact meaning unknown |
| [25..31)  | **pitch key-follow**, 6 bits: -200%..+200% in 12.5% steps; 32 = 0% (fixed pitch), 40 = +100% (chromatic) | factory content uses only 32 (684 slots) and 40 (1234 slots) |
| [31..38)  | SMT level 0-127 (default 127) | |
| [38..45)  | SMT pan: 32 = left, 64 = center, 96 = right | stereo pair halves are hard-panned 32/96 |
| [45..52)  | SMT coarse tune (16-112, 64 = 0, ±48 semitones) | |
| [52..59)  | SMT fine tune (14-114, 64 = 0, ±50 cent) | |
| [59..66)  | velocity range lower (1-126, default 1) | complementary splits verified |
| [66..73)  | velocity fade lower (0-125, default 0) | |
| [73..80)  | velocity range upper (2-127, default 127) | |
| [80..87)  | velocity fade upper (0-125, default 0) | |
| [87..119) | **start point** (u32 frames) + [119..127) 8-bit sub-frame part | identical to the start point of the sample in all factory slots; the hardware plays these slot points |
| [127..159)| **loop start** (u32 frames) + [159..167) 8-bit sub-frame part | identical to the loop start of the sample; the 8-bit part is non-zero in 680 of 1918 slots (loops tuned below one frame) |
| [167..199)| **end point** (u32 frames, exclusive) + [199..207) 8-bit sub-frame part | identical to the end point of the sample; also the loop end |
| [207..210)| **play mode**, 3 bits (0-4, default 1): 0 = loop [loopStart..endPoint], 1 = one-shot (ignores loop, plays to sample end); 2/4 = rare alternative loop modes (alternating/reverse?), 3 = rare one-shot variant. Uneven values do not loop | factory census: mode 1 ×1006, mode 0 ×899, mode 2 ×9, mode 3 ×4 |

### TVF / TVA / LFO block (record bits 993-1298, all (fw))

Envelopes are 4-segment Roland style: rise to L1 in T1, to L2 in T2, to L3 (sustain)
in T3; T4 = release. Defaults from the firmware match the factory "Init Partial"
exactly. Envelope times are 0-127 (hardware time curve unknown; the S-7xx formula
`20 * 2^((v-127)/21)` seconds is a reasonable approximation, with 0 = instant).

| bits        | field | default/range |
|-------------|-------|---------------|
| [993..997)  | TVF filter type (4-bit): 0 Off, 1 LPF, 2 BPF, 3 HPF | 0 |
| [997..1004) | TVF cutoff | 127, 0-127 (firmware label: "TVF Filter Cutoff Frequency [0-127]") |
| [1004..1011)| TVF resonance | 0, 0-127 |
| [1011..1013)| TVF velocity curve (2-bit) | 1, 0-3 |
| [1013..1041)| four ±63 params (64 = 0): velocity/keyfollow sensitivities; **[1034..1041) = TVF envelope depth** (verified: filter-sweep basses use 127 = +63) | 64 |
| [1041..1069)| TVF envelope levels L1-L4 | 127, 127, 127, 0 |
| [1069..1101)| TVF envelope times T1-T4 (8-bit cells) | 0, 10, 10, 0 |
| [1101..1115)| two ±63 params (keyfollow-related) | 64 |
| [1115..1122)| TVF keyfollow point (note 21-116) | 60 |
| [1122..1136)| two ±63 params | 64 |
| [1136..1138)| TVA velocity curve (2-bit) | 1, 0-3 |
| [1138..1159)| three ±63 params (level velocity sens etc.) | 64 |
| [1159..1180)| TVA envelope levels L1-L3 (L3 = sustain) | 127, 127, 127 |
| [1180..1212)| TVA envelope times T1-T4 (8-bit cells) | 0, 10, 10, 10 |
| [1212..1219)| TVA keyfollow point (note 21-116) | 60 |
| [1219..1233)| two ±63 params | 64 |
| [1233..1236)| LFO waveform (3-bit, 0-7) | 0 |
| [1236..1244)| LFO rate (8-bit cell, 0-149: 128+ = tempo-sync) | 102 |
| [1244..1251)| LFO offset/depth-related | 0, 0-127 |
| [1251..1252)| LFO key sync switch | 0 |
| [1252..1259)| LFO delay/fade time | 0, 0-127 |
| [1259..1294)| five LFO depths ±63 (pitch, TVF, TVA, pan, ...) | 64 |
| [1294..1298)| four 1-bit switches | 0 |

Notes:

- Stereo: an SMT pair (k, k+1) whose samples are a `...0x7F L` / `...0x7F R` name pair
  forms one stereo layer; the two halves are hard-panned 32/96.
- Key-follow and play mode are independent: the factory '@' basses (e.g. 'CompJBass @')
  are keytracked but unlooped (play through); pizzicato/vibes are keytracked one-shots;
  drum kits and menu patches are fixed-pitch one-shots; pianos and pads are keytracked
  and looped.
- Sound-design layers may place roots outside the zone (shimmer layers etc.);
  the root is authoritative for tracked slots.

## Firmware notes

The `.PRG` OS updater files are SH-4 flash images: a boot loader, then at file offset
0x20000 a "Roland ECS05 application program" header with an `LZ98L016` tag, the
uncompressed size (u32 BE at header+0x1c) and an LZSS stream (header+0x20): standard
Okumura LZSS — LSB-first flag bytes, 1 = literal, 0 = copy pair (12-bit ring offset =
low byte | high nibble << 4, length = low nibble + 3, 4 KB ring).

The decompressed image contains per-object **parameter descriptor tables** (patch,
partial, sample, MFX, ...) as 20-byte big-endian records:
`u16 byteOffset, u8 bitWidth, u8 bitOffset(0-7), u16 default16, u16 pad, u32 default,
u32 min, u32 max` — the (byteOffset*8 + bitOffset, bitWidth) pairs directly describe
the packed patch data. Special width codes: 0xF0 = 16-bit region (14-bit value,
sample IDs), 0xE0 = 32-bit region, 0xF8 = value descriptor of an 8-bit cell,
0xFC = filler/reserved marker. In MV-8000 OS 3.54 the partial table is at decompressed
offset 0x5372C4 (patch table at 0x536E00). The "Init Partial" record of the factory
patches matches the table defaults exactly.

## Envelope and LFO times

Every time is a 0-127 setting which the sound engine looks up in a **128 entry table**.
The table was read out of two firmwares, which hold the identical value sequence:

| firmware | offset | layout |
|----------|--------|--------|
| S-760 system disk, version 2.24 (`S760224.OUT`) | `0xB63EE` | u16 little-endian, descending |
| MV-8000 OS 3.54, decompressed image | `0x50538C` | u16 big-endian, ascending |

All 127 overlapping entries match, which is also the evidence that the MV-8000 runs the
S-7xx sound engine rather than the XV one whose category list it borrows (two further
tables are shared - a 2:1 pitch/frequency ratio ramp and a linear ramp - and the S-760
system disk identifies itself as `S770 MR25A`). The table runs 30 to 65535 as a
geometric series with a ratio of 1.0624 per step, spanning 2184:1.

**The unit is 1/3000 of a second.** The S-760 owner's manual documents the LFO delay -
a 0-127 setting like the envelope times - as covering "0.01 - 22 sec". 0.01 s / 30 gives
1/3000 s per entry, and the last entry is then 65535/3000 = 21.8 s, so both ends of the
documented range are matched within one percent:

    t(setting) = TABLE[setting] / 3000 seconds     ~ 0.01 * 2^(setting/11.45)
               = 0.0100 s at 0 .. 21.845 s at 127

The formula used before - `20 * 2^((v-127)/21)`, borrowed from the S-7xx with no
calibration - spans only 64:1 and cannot express anything below 302 ms, so it was up to
29 times too slow at the fast end (setting 1 is 0.011 s and not 0.313 s; setting 15, the
median of the factory patches, is 0.025 s and not 0.496 s) and agreed only near the top.

### What is inference rather than proof

The manual documents that range for the LFO *delay*, and the code which indexes the
table has not been located, so that the envelope times use the same table is not shown
directly. What supports it: it is the only long-span geometric time table in the S-760
(the other two span 131:1 and 102:1 over 5-720 ms), and the ZEN-Core envelope law which
ConvertWithMoss measured on FANTOM-0 hardware spans 0.010 s to 21.5 s, agreeing at both
ends within about 1.5 %. Recording an MV-8000 or MV-8800 settles it: a patch which maps
one looped sine to a row of pads whose only difference is the time under test gives the
law directly.

Finding the indexing code in the S-760 firmware is blocked on its memory banking. Its CPU
is an Intel **S80C196KB** (MCS-96, 16 bit, little-endian; block diagram page 4 and parts
list page 5 of the service notes) whose 64 KB address space is expanded to 1 MB by the
`HG62E33B0B` gate array (`ABUS0`-`ABUS19`), with 1 MB of program DRAM (`IC68`/`IC69`)
holding the whole disk image. An overlay mapping can be recovered exactly wherever a
computed goto appears - `add Rn,#imm; br [Rn]` places the branch table at a known file
offset, so K = offset - imm, which gives K = `0x8400` for file `0xA5DB`-`0xF100` - but
under every recovered mapping the table lies outside the 16 bit range, and which window
the gate array maps is internal to that custom part.

## Not decoded / open

- The LFO rate table (the LFO rate is a 0-149 setting, 128 and above being tempo-sync).
- The exact roles of the ±63 sensitivity params around the TVF/TVA envelopes, and the
  unit of the 8-bit sub-frame parts of the slot playback points (1/256 frame?).
- Patch common bits 155-416 beyond category/level/pan/mute-group/tuning (contains at
  least one per-patch varying param around bits 317-325).
- MV-8800: the partial descriptor table in the MV-8800 OS 1.01 firmware (decompressed
  offset 0x575148) is byte-identical to the MV-8000's (all 262 records) — the patch
  format is the same on both machines. MV-8800 "bass synth" .MVF files are form MFXA
  (effect presets), not patches.
