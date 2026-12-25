# Roland MC-707 / MC-101 project format (`.mpj`)

Both devices run the ZEN-Core engine (see `ZENCORE_FORMAT.md`); the project file embeds ZEN-Core
tone records in the same 1632-byte layout as the FANTOM's `PATa` records, so that document's tone
findings apply here and are extended by this one (partial strides, kit records).

> **Scope.** A project is the MC's only user-content container: it holds the 8×16 clip grid with
> sequences, the per-project **user tone bank (64)**, **user drum-kit bank (64)**, **user sample
> pool (500 slots + PCM)** and the looper-clip audio. ConvertWithMoss reads tones/kits that play
> *user samples* (with their PCM) and writes new projects containing converted sounds in the user
> banks. Sequences, looper clips and ROM-wave-only sounds are out of scope.

Projects live on the SD card as `ROLAND/PROJECT/<name>.mpj` (a sibling `startup.txt` holds the
file name of the project to auto-load). MC-707 and MC-101 use the **byte-identical** format and
platform tag `MC77` — one implementation covers both.

---

## 1. Container

All integers little-endian. **No CRC tables anywhere** (unlike `.SVZ`; this matches the `.SVD`
container variant).

**File header (16 bytes):** `u16 0x007E` (offset of the TOC's last byte, as in `SVD5`) + `"PRJ5"` +
10 zero bytes.

**TOC** at 0x10, seven 16-byte entries:

```
0x00  4  tag       "PRJa","STPa","SYSa","USRa","LPPa","LPDa","USDa"
0x04  4  platform  "MC77"
0x08  4  u32 offset (absolute)
0x0C  4  u32 size
```

**Section framing:** every section starts with a 16-byte block header
`u32 count, u32 unitSize, u32 dataOffset (16), u32 0`, then the payload. `PRJa`/`STPa`/`SYSa`/
`USRa`/`USDa` use `count=1, unitSize = size-16` (one opaque record). `LPPa` uses `count=128,
unitSize=16`; `LPDa` uses `count=128, dataOffset=32`.

**Fixed layout.** Section sizes and offsets are constant in every Roland-authored project —
only `LPDa` (looper audio) and `USDa` (user-sample PCM) vary; all following sections shift
accordingly:

| Section | Offset | Size | Content |
|---------|--------|------|---------|
| `PRJa` | 0x80 | 0x634090 | project name, 8×17 clip records (sound name + sequence), clip tone/kit banks (§4) |
| `STPa` | 0x634110 | 0x210 | setup |
| `SYSa` | 0x634320 | 0x210 | system |
| `USRa` | 0x634530 | 0x191420 | **user banks: tones, kits, sample params, multisample maps** (§2) |
| `LPPa` | 0x7C5950 | 0x810 | looper clip directory (128 × 16, `FFFFFFFF` = empty) |
| `LPDa` | 0x7C6160 | variable (empty: 0x820) | looper clip audio pool |
| `USDa` | after LPDa | variable (empty: 0x10) | **user sample PCM** (§3) |

---

## 2. `USRa` — user banks (payload offsets, i.e. section offset + 0x10)

```
0x000000  64 × 1632   user tone bank ("InitTone")                        §5
0x019800  64 × 3328   user drum-kit common records ("InitDrum")          §6
0x04D800  64 × 88 × 216  kit key records, keys 21(A0)..108(C8) per kit   §6
0x176800  500 × 84    sample parameter table                             §7
0x180C10  128 × 528   multisample key maps: name[16] + 128 × {u16 sample
                      (1-based table slot, 0 = unassigned), u8 level, u8 0}
                      — present but **unused in every Roland-authored
                      project**; written only by the opt-in multisample-tone
                      path (tone wave group 3, see §5/§9), hardware-unverified
```

(ends exactly at the payload size 0x191410)

## 3. `USDa` — user sample PCM

Payload: one `SMPh` header + one `SMPd` chunk per sample, concatenated. **Chunk order i =
sample-table slot i.**

```
SMPh (0x20): "SMPh" + u32 headerSize 0x20 + u32 version 2 + u32 sampleCount + 16 zero bytes
SMPd (0x30 header + data):
  0x00  4  "SMPd"
  0x04  2  u16 header size 0x30
  0x06  2  u16 ceil(channelBytes / 32768)
  0x08  4  u32 dataSize = roundUp1024(channels*channelBytes + 256)
  0x0C  4  u32 channelBytes — the PCM bytes of ONE channel (frames = channelBytes / 2)
  0x10 16  name, original file name incl. ".wav" (space padded)
  0x20  4  u32 chunkIndex, with bit 15 (0x8000) set for a STEREO sample
  0x24  4  u32 sample rate (44100 — the MC's native rate)
  0x28  4  garbage in Roland files (uninitialized pointer; two byte-identical duplicate
           imports carry different values here) — written as 0, evidently not validated
  0x2C  4  0
  0x30 64  zero pre-pad
  0x70 ..  PCM, 16-bit LE, zero-padded to dataSize; a stereo sample stores ALL frames of the left
           channel (channelBytes) followed by ALL frames of the right channel - not interleaved
```

The frame count is `channelBytes / 2` for mono and stereo alike, which is what makes the preset
durations come out round (`pb_resoLoop2` = exactly 4.000 s, `Daedelus_Chord_2` = exactly 3.000 s).

**Channel layout.** A stereo sample is stored channel by channel, not as interleaved frames.
Read as interleaved frames, every stereo sample of the VHS Soundpack project sounds twice in a row
at double speed and an octave up (the left channel, then the right one): the decoded "left" and
"right" correlate at 0.997 (adjacent samples of one channel) and the second half of the audio is an
envelope copy of the first, while the channel-by-channel reading gives one strike per sample, the
expected pitch and two channels which correlate at 0.36 to 0.57 like a real stereo recording. The
tone `VHS 4LAY PIANO1` was the first sample anybody listened to.

**Channel count.** Bit 15 of the tag at `0x20` selects mono or stereo; the total audio is
`channels * channelBytes`. Roland's factory projects store stereo throughout, while the device's
own sample import writes **mono** — it downmixes stereo source material, so a project made on the
machine has the bit clear on every chunk. Verified over 396 chunks across 13 projects (7 factory
presets, 5 third-party, 1 device-authored) with no disagreement between the bit and the extent of
the audio actually present.

**Pre-pad.** The audio does not begin at the end of the header but 64 zero bytes later, in
device-written and Roland-authored chunks alike. The `+256` margin in `dataSize` covers it.
Reading from `0x30` loses the first 32 frames and shifts everything after them.

## 4. `PRJa` — clip sound banks (read-side only)

Section-relative offsets (fixed):

```
0x000010  project name (16 chars)
0x0010F0  136 × 0x5C40  clip records: 8 tracks × (16 clips + 1 current);
                        +0x00 sound name copy, then sound-common + sequence data (opaque)
0x31EBB0  102 × 1632    clip TONE bank  (6 groups × 17 — slots 0-15 = clips, 16 = current)
0x3475F0  136 × 3328    clip KIT common bank (8 groups × 17)
0x3B5DF0  136 × 88 × 216 clip KIT key bank
0x630170  trailer (opaque)
```

The three banks butt-join exactly (tone bank end = kit bank start; kit commons end = key bank
start). Records use the same layouts as the `USRa` banks, so a detector can read the preset
projects' clip sounds too. (Why the tone bank has 6 groups where the kit banks have 8 is not
understood; the observed named records fit 6×17 exactly.)

## 5. Tone record (1632 bytes) — ZEN-Core `PATa`

Identical layout to the FANTOM `PATa` (`ZENCORE_FORMAT.md` §3.1); MC-707 findings extend it with
the partial strides:

```
0x000 16  name
0x098  1  1 in every Roland-authored (non-init) tone, 0 in InitTone — purpose unknown, write 1
Partial block p = 0..3 at 0x0C8 + p*0x7C (P1 0x0C8, P2 0x144, P3 0x1C0, P4 0x23C):
  +0x00  2  u16 partial level 0-127 (InitTone: 127; Roland's own tones mostly 100)
  +0x02  1  coarse tune, signed semi-tones −48..+48
  +0x03  1  fine tune, signed cents −50..+50
  +0x04  2  u16 random pitch depth in cents (0 in every examined tone)
  +0x06  1  pan, signed: −64 = hard left, 0 = centre, +63 = hard right
  +0x07  1  pan keyfollow, signed −100..+100
  +0x17  1  wave group: 0 = ROM/preset wave, 2 = user sample, (3 = multisample — FANTOM;
            no MC project uses it, untested on MC)
  +0x18  1  0x08 for ROM waves, 0x00 for user samples
  +0x1A  2  u16 wave number L — for group 2: 1-based sample-table slot
  +0x1C  2  u16 wave number R (0; stereo lives inside the one sample slot on MC)
  +0x1E  1  wave gain 0-5 = −18/−12/−6/0/+6/+12 dB (3 = 0 dB)
  +0x22  2  s16 pitch keyfollow −200..+200 (100 = chromatic)
  +0x24  2  u16 TVF filter type × 0x100 (P1: file offset 0x0EC)
            0=OFF, 1=LPF, 2=BPF, 3=HPF, 4=PKG, 5=LPF2, 6=LPF3
  +0x28  2  u16 TVF cutoff 0-1023   (P1: 0x0F0)
  +0x2E  2  u16 TVF resonance 0-1023 (P1: 0x0F6)
TVA envelope p = 0..3 at 0x37A + p*0x10: 4 × u16 times + 4 × u16 levels, 0-1023
  (P1 = the documented FANTOM offsets 0x37A..0x388; defaults T=0/400/400/400·rel 150, L=1023)
Keyboard table at 0x098 + p*0x0C (12 bytes per partial): +0 partial switch (0 = off, the partial
  does not sound even with a wave; 1 = on), +4/+5 key range lower/upper, +8/+9 velocity range
  lower/upper. Read from 45 user-sample tones of one project: the four-partial splits read
  0-48 / 49-55 / 56-62 / 63-127 with the sample roots G1 / D2 / G2 / D3 (`VHS 4LAY PIANO1`),
  0-48 / 49-61 / 62-73 / 74-127 (`VHS SPIEL 1`, `VHS BASSOON`), 0-54 / 55-66 / 67-73 / 74-127
  (`VHS ORCHSTRINGS`), layered tones read 0-127 on every partial, and `VHS MELLSTRINGS` and
  `VHS LEAD HORN` keep the wave of a switched-off fourth partial. Corrects `ZENCORE_FORMAT.md` §3.1,
  whose rows were aligned at 0x0A0.
Partial control blocks (36 bytes) at 0x5D0 + p*0x24: byte 1 holds the partial index, the rest is
  unresolved; ConvertWithMoss copies the complete block pattern of a Roland-authored single-partial
  user-sample tone verbatim (partial 1 active, 2-4 off).
```

The field order of the partial block is that of Roland's ZEN-Core *Tone Partial* parameter map
(FANTOM MIDI implementation): level, coarse tune, fine tune, random pitch, pan, pan keyfollow …
wave group, wave IDs, gain, FXM, pitch keyfollow, filter — every parameter which the map writes as
several nibbles is one little-endian u16 in the file. This pins the block base at **0x0C8**, six
bytes ahead of the hardware-verified pan at 0x0CE, and it also fixes the end of the keyboard table
(0x098 + p*0x0C, `ZENCORE_FORMAT.md` §3.1): its fourth row ends at 0x0C7 with the velocity range
of Partial 4 (0x0C4/0x0C5), right in front of Partial 1's level at 0x0C8 - the byte which device
exports read as 127.

**Layered partials, corpus-verified:** tones which play the *same* sample on two partials with a
different coarse tune and pan are common — `BORN SLIPPY` of an examined project plays sample 196 at
−12 semi-tones/pan −10 and at −2 semi-tones/pan +13, `QS WarmString C3` doubles one sample at −24
and −12, `HELLUS` detunes its second layer by +5 cents. The values seen across 13 projects are
levels 0-127, coarse tunes clustering on ±12/±24 (octaves) and ±7 (fifths), fine tunes within
±50 cents and pans within −64..+63 — all inside the documented parameter ranges.

**User-sample reference, device-verified:** Soaring's `Stack Chord 2D` plays sample slot 1
(`Daedelus_Chord_2`) with `group=2, waveL=1, waveR=0`; UK Nights has three more such tones.
Pitch tracks the keyboard chromatically relative to the sample's **original key** in the sample
table (§7). This is the pattern the creator writes for single-zone sources.

## 6. Drum kit records

**Kit common (3328 bytes):** name[16] + level/defaults (`+0x14` 0x7F, `+0x17` 0x64); rest left at
template defaults.

**Key record (216 bytes)** — one per key 21..108 (`record j` = key `21+j`), one wave per key:

```
0x00 16  wave name (display copy; 16 spaces = unassigned key)
0x11  1  key level (0-127; Roland kits use 0x78)
0x12  1  wave pitch key: 0x3C plays the sample at native pitch; write 0x3C + (key − zoneRoot)
         while keeping the sample-table original key at 0x3C — correct whether the engine
         interprets it absolutely or relative to the sample root
0x18  8  wave reference mode bytes:
           ROM inst:    00 00 01 00 01 00 08 00
           user sample: 00 01 01 00 01 02 08 00     (+0x1C on-switch, +0x1D wave group 2)
           unassigned:  00 01 01 00 00 00 00 00
0x20  4  u32 wave number — group 2: 1-based sample-table slot; ROM: inst index
0x24  4×28 velocity/WMT sub-blocks (defaults; not decoded)
0xCC  3×u16 TVA envelope times   (defaults 400,400,400; TR-909 kick: 26,200,100)
0xD2  3×u16 TVA envelope levels  (defaults 1023,1023,1023)
```

Device-verified: Mirio's `MOSS KIT` maps `Putt_Snare_1/Putt_Hat_1/…` onto keys via exactly this
pattern (and its duplicate sample import proves the wave number is the 1-based table slot: two
identical files at slots 0 and 3, keys reference 2 and 4). Multi-zone sources are written as kits —
one sample per key with per-key pitch, the same approach as the MV-8000 converter.

## 7. Sample parameter table (84 bytes per slot, 500 slots)

```
0x00 16  name without extension (space padded) — non-blank exactly when the slot is in use
0x10  4  u32 1 = slot in use, but ONLY in Roland-authored projects (see below)
0x40  1  1 when the sample plays its full length (untrimmed), else 0
0x41  1  level (0x7F)
0x42  1  fine tune? (unclear; one preset sample has 0x7C here — written 0)
0x43  1  coarse tune, signed (one preset sample: 0xFE = −2 — written 0)
0x44  1  loop switch
0x45  1  original key (device import default 0x3C)
0x48  4  u32 start point   (frames)
0x4C  4  u32 loop start    (frames)
0x50  4  u32 end point     (frame index; untrimmed = frameCount − 1)
```

All positions are in **frames** (= `SMPd channelBytes / 2`), independent of the channel count.

**Detecting a used slot.** Neither flag works on its own. Roland's factory projects set the u32 at
`0x10`, but a project authored on the device leaves it zero across all 500 records while holding
hundreds of samples. `0x40` is not a substitute: it means *untrimmed*, so a trimmed sample clears
it while still being in use (`UK Nights` has 5 samples, only 2 with the bit set). A loop does not
clear it. The one rule that holds everywhere is the **name field**: non-blank exactly when the slot
is in use, and the count of named slots equals the number of `SMPd` chunks in all 13 projects
examined.

## 8. The init-project template (from firmware)

The firmware update (`MC707_UPA_up.bin` / `MC101_UPA_up.bin`) is a plain **tar** archive of four
partitions. `RPG68_C0C` is a QSPI resource image (directory at 0x20: 32-byte entries, name[16] +
u32 offset + u32 size) containing the factory content banks (`tone_pcmx_cmn.bin`: 837 × 1432-byte
ROM tones — note: *not* the 1632-byte project record) and **`init.lzs`** — the compressed image of
the device's INIT PROJECT ("INIT PRJ").

`init.lzs` is textbook **Okumura LZSS**: 4096-byte ring buffer **pre-filled with zeros**, write
position starts at 0xFEE, flag bytes LSB-first (1 = literal, 0 = match), matches are
`u8 lo, u8 hi` → 12-bit *absolute* ring offset `lo | (hi & 0xF0) << 4`, length `(hi & 0x0F) + 3`.
The stream starts at file offset 0x20. It decompresses to 8,153,245 bytes — 243 bytes short of the
canonical 8,153,488-byte project; the missing tail is the self-repeating empty looper directory
pattern plus the 16-byte empty `USDa`, completed byte-identically from any preset project.

MC-707 and MC-101 embed **byte-identical** init projects. ConvertWithMoss ships this
(gzip-compressed, ~32 KB) as its write template: a Roland-authored, all-default canvas whose
`USRa`/`USDa` sections are patched with the converted content, the project name stamped at
`PRJa+0x10`, and the `USDa` TOC size updated.

## 9. ConvertWithMoss implementation

Classes in `format/roland/mc707`; read + write `.mpj`.

- **Creator** (`MC707Creator`): resamples to 44.1 kHz/16-bit stereo; single-zone sources become
  **user tones** (group-2 partial 1, template = a neutralized Roland user-sample tone record),
  multi-zone sources become **user drum kits** (per-key samples, baked per-key pitch); overlapping
  velocity layers are reduced to the loudest layer. Sample dedup by content, capacities 64
  tones / 64 kits / 500 samples per project. `createPresetLibrary` packs many sources into one
  project (the natural unit — one file = one SD-card project). An opt-in setting
  (`MC707CreatorUI`) writes multi-zone sources as **multisample tones** instead: a map-table
  record (one sample per key, loudest layer) plus a tone whose partial 1 uses wave group 3 with
  the wave-bank byte 0x08 and Wave L = Wave R = the 1-based map slot — the FANTOM's
  device-authored multisample-tone pattern on the shared record layout (on the FANTOM R = 0
  plays mono; the MC's own group-2 tones use R = 0 over their inherently-stereo sample slots,
  so each path copies its best evidence). Off by default: no Roland-authored MC
  project uses the map table, so the path cannot be validated against real files.
  The gain of a zone is stored in **one** place only, since it is not known whether the engine
  multiplies the level of the sample slot (`0x41`) with the one of the kit key or map entry: a drum
  kit stores it in the key level (`0x11`) and sets the sample slot to 127, a tone stores it in the
  sample slot and sets the map entry to 127 (as in the FANTOM files, where the per-key level is 0x7F).
- **Detector** (`MC707Detector`): reads both the `USRa` user banks and the `PRJa` clip banks;
  extracts every tone/kit that references user samples, with the TVF filter and TVA envelope of a
  tone (partial 1) and the TVA envelope of each drum-kit key (`0xCC`: 3 times then 3 levels, the
  level after the decay stage being the sustain), per-key zones merged from kit keys, loop/root/
  level from the sample table, PCM from `USDa`. Zones only merge into one key range when their
  envelopes agree as well. The gain of the zones of a multisample tone is the level of the sample
  slot times the one of the map entry, the one of a kit zone is the key level.

## 10. Not decoded / open

- Tone partial control blocks (0x5D0): switch/range field offsets — written as verbatim pattern.
- The 128 × 528 multisample map table: no Roland-authored usage exists; wave group 3 on MC is
  therefore unverified (written only by the opt-in multisample-tone setting).
- Kit key WMT sub-blocks, sequence/clip records, looper `LPPa`/`LPDa` internals, `STPa`/`SYSa`.
- `SMPd+0x28` (garbage in Roland files, written 0) — flagged in case a future firmware validates it.
- **Hardware acceptance of written projects is untested** (no device available); the written files
  are byte-pattern-faithful to Roland's own, and unmodified projects round-trip byte-identically
  through the section writer.
