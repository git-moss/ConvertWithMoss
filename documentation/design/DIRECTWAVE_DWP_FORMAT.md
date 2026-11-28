# DirectWave DWP Format

Reverse-engineered structure of FL Studio DirectWave program files (`.dwp`), as written by
DirectWave on FL Studio Desktop when a program is saved with the *Monolithic file* option
disabled. The same file is what FL Studio Mobile imports (packaged in one folder together
with its WAV samples, optionally zipped).

Everything below is little-endian.

## Overall layout

```
offset 0x00: 'DwPr' magic (4 bytes ASCII)
offset 0x04: fixed header/preamble (up to 0x5A; up to 0x5E in the version 0x24)
after it:    flat, gapless stream of blocks until end of file
```

### Block envelope

Every block, both at top level and nested inside a sample container:

```
u32  tag
u32  payloadLength
u32  reserved        (always 0 in the specimen)
u8   payload[payloadLength]
```

There are no absolute offsets anywhere; the format is purely sequential.

## Preamble (0x00 - 0x59)

Mostly opaque global settings, copied verbatim by the creator. Known/derived fields:

| offset | type    | value in specimen | meaning                  |
|-------:|---------|------------------:|--------------------------|
| 0x00   | char[4] | `DwPr`            | magic                    |
| 0x04   | u32     | 38                | version (38 = FL Studio 20.x specimen, 37 = FL Studio Mobile factory files) |
| 0x08   | u32     | 6                 | unknown                  |
| 0x0C   | u32     | 16                | unknown                  |
| 0x24   | u32     | 1                 | tag of the program block (0x0001), see *Banks (DWB)* |
| 0x28   | u32     | 47259             | **file size − 48** (verified in all seven specimens); patched by the creator. It is the payload length of the program block. |
| 0x30   | u32     | 100               | unknown (a volume?)      |
| 0x34   | u32     | 30                | unknown                  |
| 0x42   | f32     | 1.0               | unknown, probably the master volume (1.0 in five factory files, 0.83/0.45 elsewhere) |
| 0x4A   | u32     | 48                | **the number of sample containers** - verified in all seven specimens. DirectWave trusts this count: writing a wrong value crashes FL Studio with an access violation when the program is loaded (observed with FL Studio 2026 on macOS), so it must always match the number of 0x0003 blocks. |

The remaining bytes are unknown and kept as-is from the factory files.

## Top-level blocks (in file order)

| tag    | count | length | content |
|-------:|------:|-------:|---------|
| 0x0066 | 1     | n      | instrument name (ASCII, no terminator) |
| 0x0067 | 1     | n      | path of the .dwp itself, single backslashes: `G:\5\Instrument.dwp` |
| 0x0068 | 1     | 10     | zeroed (fixed size - it matching the name length in the first specimen was a coincidence) |
| 0x0069 | 1     | 18     | `u16 0` and the four floats `0.75, 0.75, 0.5, 0.75` |
| 0x006A | 1     | 17     | `u8 0` and the four floats `0.25, 0.5, 0.75, 0.25` |
| 0x006B | 1     | 17     | `u8 0` and the four floats `0.25, 0.5, 0.25, 0.0` |
| 0x006C | 2     | 20     | `u32 0` and the floats `0.1, 1.0, 0.0, 0.0` |
| 0x006D | 4     | 4      | zeroed |
| 0x006E | 100   | 13     | parameter slot: `u32 id, u8 0, f32 1.0, u32 0` with the ids 0..99 |

The blocks 0x0069 to 0x006C are **program parameters, not metadata** - all 117 available
programs of all three format versions carry exactly the payloads above (the version 0x24
programs of the legacy pack are the only ones which deviate, and only where the program
actually uses the parameter). Writing them zeroed produces a program which loads and plays
but does not sound like its source; that was how the values were found.
| 0x0003 | N | var | one nested sample container per sample zone (N = the count at preamble 0x4A) |
| 0x0002 | 1 | 0 | terminator |

## Sample container (tag 0x0003)

The payload is a nested block stream with the same envelope. Blocks in order:

| tag    | length | content |
|-------:|-------:|---------|
| 0x01F4 | 25     | zone mapping, see below |
| 0x01F5 | n      | sample name without extension, e.g. `Instrument_C3_127` |
| 0x01F6 | n      | sample path, single backslashes: `D:\Instrument\Instrument_C3_127.wav` |
| 0x01F7 | 40     | audio format, see below |
| 0x01F8 | 8      | `f32 0.5, s8 semitones, s8 fine (cents), u8 key tracking, u8 0` - the tuning of the zone, see below |
| 0x01F9 | 14     | opaque parameters (zeroed in the 0x26 specimen; `0, 0.5, 0.5, 1.0` floats in the factory files) |
| 0x01FA | 48     | opaque parameters (factory: `0.5, 0.5, 0.5, 1.0` floats then zeros; the 0x26 specimen instead holds zeros, 1.0 at +12 and what looks like uninitialized heap noise) |
| 0x01FB | 20     | **filter 1 / filter 2** (twice), see below |
| 0x01FC | 2      | zeroed |
| 0x01FD | 16     | **the amplitude envelope**: 4 floats attack, decay, sustain, release (see below) |
| 0x01FE-0x0201 | 9 | opaque parameters (one each) |
| 0x0202 | 16     | **Zone Env 1 / Zone Env 2** (twice): 4 floats attack, decay, sustain, release (see below) |
| 0x0203 | 20     | opaque, varies per program (twice) |
| 0x0204 | 8      | 16 of them: `u16, u16, f32` triples, opaque parameters |
| 0x0004 | 0      | container terminator |

The creator copies all opaque blocks verbatim from the first sample container of the
factory 'Nylon Guitar' program, so written files stay inside the byte patterns of the six
known-good Image-Line files.

### Zone tuning (0x01F8, 8 bytes)

```
f32 0.5      (unknown)
s8  semitones  (the 'Semi' column of the zone list)
s8  fine       (the 'Fine' column, in cents)
u8  key track  (the 'K-Trk' column in percent, 100 in all zones of the factory programs)
u8  0
```

Decoded from a probe made in FL Studio 2026 (*Testdateien/FL Studio Directwave/probe_tune.fst*):
four zones with the same sample, one untouched, one with Fine -50, one with Fine +50 and one with
Semi +12. The only block which differs between the zones is 0x01F8: bytes 4/5 are `00 00`,
`00 CE`, `00 32` and `0C 00`. The probe is a channel state of FL Studio (*Save channel state
as...*), since the DirectWave Player of the trial version cannot save programs; the state holds
the same block stream as a DWP file, without the `DwPr` preamble, followed by the audio.
A zone with K-Trk set to 50 stores 0x32 in byte 6. The detector reads it as the key tracking of
the zone, the creator writes it.

### Pitch envelope (Zone Env 1 routed to Voice Pitch)

A zone envelope only has an effect when a matrix slot routes it to a target: source 9 is Zone
Env 1 (10 is Zone Env 2), target 1 is Voice Pitch. The first 0x0202 block is Zone Env 1, the
second one Zone Env 2. Their four floats are the attack, decay, sustain and release knob
positions in the same order as the amplitude envelope.

Decoded the other way round: probe programs were written with the workspace generator (the
'undertale' program with absolute sample paths, Zone Env 1 and the matrix slot set in all
zones), opened in the DirectWave Player of FL Studio 2026, a C5 note was rendered (*Export* >
WAV) and the pitch of the rendering was measured by autocorrelation against the 261.7 Hz of
the untreated sample. Files: *Testdateien/FL Studio Directwave/probe_pitchenv\*.dwp* and
*render_pitchenv\*.wav*.

| Probe | Zone Env 1 (A, D, S, R) | Amount | Measured |
|-------|-------------------------|--------|----------|
| probe_pitchenv | 0.3, 0.3, 0, 0.3 | 1.0 | rises to +1200 cent within 0.045 s, back to 0 at 0.155 s |
| probe_pitchenv25 | 0.5, 0.5, 0.5, 0.3 | 0.25 | falls to -287 cent at 0.6 s, holds -75 cent |
| probe_pitchenv_s08 | 0, 0.4, 0.8, 0.3 | 0.25 | starts at about -300 cent, holds -192 cent from 0.1 s |

* The amount follows the same law as for the LFOs: bipolar around 0.5, strength = cube of
  twice the distance, 2400 cent at full strength. 0.25 is a strength of -0.125 = -300 cent.
* The output of a zone envelope is the **square** of its level: a sustain knob of 0.5 holds
  -300 x 0.25 = -75 cent, a sustain knob of 0.8 holds -300 x 0.64 = -192 cent (both exact).
* DirectWave raises the pitch by at most one octave: the full positive strength of the first
  probe (2400 cent) is cut off at +1200 cent.
* The times roughly follow the knob law of the amplitude envelope (attack plus decay of the
  first probe take 2 x 0.077 s), but the decay of the third probe settles faster than the
  0.24 s of the law, presumably because the squared output approaches the sustain level
  quicker. The times are therefore approximate.

The detector reads a slot from Zone Env 1 or 2 to Voice Pitch as the pitch envelope of the zone
(sustain level = knob squared), the creator writes the pitch envelope into Zone Env 1 (sustain
knob = square root of the level) and adds the matrix slot.

### Zone mapping (0x01F4, 25 bytes)

```
u8  rootKey
u8  lowKey
u8  highKey
u8  lowVelocity      (0 in all specimens)
u8  highVelocity     (127 in all specimens)
u8  zero[4]
f32 zone gain at offset 9  (linear amplitude, 1.0 = 0 dB; a factory zone holds 0.675 = ca. -3.4 dB)
f32 zone panning at offset 13 (0.5 = center)
u8  flag at offset 17      (0x01 in the specimen, 0x00 in the factory files)
u8  zero[4]
u8  0x02 at offset 22
u8  zero[2]
```

**Byte order proof for root/low/high:** the specimen is chromatic from C3 to B6. The first
zone (`Instrument_C3_127`) holds `24 00 24` and the last (`Instrument_B6_127`) holds
`53 53 7F` — i.e. the first zone is root 36, low 0 (extended to the bottom), high 36 and
the last is root 83, low 83, high 127 (extended to the top). Only root/low/high fits both
edge zones; the low/root/high order published by Dwp-Creator fits neither.

This also pins the note-name convention to Image-Line's: `C3` ↔ MIDI 36, i.e.
**MIDI = 12 × octave + semitone** (C5 = middle C = 60, no negative octaves, top note G10 =
127). This matters for parsing/writing sample names and Automap tokens.

### Audio format (0x01F7, 40 bytes)

```
offset 0:  u32 frameCount   (verified: WAV data-chunk size / bytes per frame)
offset 4:  u32 0
offset 8:  u32 channelCount (1 and 2 verified)
offset 12: u32 bytesPerFrame (4 = stereo 16 bit in the 0x26 specimen - but NOT reliable, see below)
offset 16: f32 sampleRate   (44100.0 — the rate is stored as a float!)
offset 20: u32 loopMode     (see the loop mode enum below)
offset 24: u32 loopStart    (frames)
offset 28: u32 loopEnd      (frames)
offset 32: u32 0
offset 36: u32 sourceBitDepth (16; 32 for the two programs sampled as 32-bit float)
```

**The loop lives here** (not in a separate block): all sustained factory programs are
looped — the Strings Section loops 66224..132300, the Rhodes from roughly half, the Nylon
Guitar in a short tail — and all percussive programs (Picked Bass, Club Pluck) have
mode/start/end 0/0/0. Two trimmed Rhodes zones have a loop end slightly beyond their frame
count, so readers should tolerate that. Note the factory WAV files carry no `smpl` chunks;
the DWP is the only loop source there.

The field at offset 12 holds the bytes per frame only in the version 0x26 specimen. In the
version 0x25 factory files it holds varying powers of two (4 to 128, differing between the
samples of one program, loosely following the frame count — possibly a waveform display
cache stride). It must therefore not be used to derive the sample resolution when reading.

## Sample resolution

The stored paths are absolute paths of the machine that saved the program (the factory
files use environment-variable prefixes like `%ILSharedData%\...` and `%USERPROFILE%\...`)
and must be ignored. DirectWave desktop saves the program as `<Name>.dwp` next to a `<Name>` folder
containing the WAV files; the FL Studio Mobile import layout (as used by Dwp-Creator's
export and FLM zip imports) is a single `<Name>` folder containing both `<Name>.dwp` and
the WAV files. The detector therefore looks for each sample (last path component of tag
0x01F6) next to the .dwp file, then in a `<dwp base name>` sub-folder, then in a sub-folder
named like the second-to-last component of the stored path.

### How DirectWave resolves the sample path (tested)

Eight generated programs, identical apart from the sample path block 0x01F6 and the location
of their WAV files, were loaded into FL Studio Desktop (Windows) from `C:\DirectWaveTest`. All
of them loaded without an error message, but only these played:

| 0x01F6 | WAV files | plays |
|--------|-----------|-------|
| (monolithic control, FLAC embedded) | - | yes |
| `D:\<Name>\<sample>.wav` (drive and folder do not exist) | `<Name>\` next to the .dwp | yes |
| `<Name>\<sample>.wav` (relative) | `<Name>\` next to the .dwp | yes |
| `C:\DirectWaveTest\<Name>\<sample>.wav` (the real path) | `<Name>\` next to the .dwp | yes |
| like the previous one, but 66151 frames (not a multiple of 512) | `<Name>\` next to the .dwp | yes |
| `<sample>.wav` (file name only) | `<Name>\` next to the .dwp | no |
| `<sample>.wav` (file name only) | next to the .dwp | no |
| empty (only the sample name 0x01F5) | `<Name>\` next to the .dwp | no |

DirectWave therefore resolves a sample from the **last two components** of the stored path - the
folder and the file name - relative to the folder of the .dwp file; the drive and the folders
above are ignored, and a path without a folder component is not found (not even next to the
.dwp). The sample name block 0x01F5 is not used to find the file. The block rule for embedded
audio (see below) does not apply to WAV files, which can have any length.

The creator writes non-monolithic programs accordingly: the WAV files go into a `<Name>` folder
next to `<Name>.dwp` and 0x01F6 is `D:\<Name>\<sample>.wav`, so no path of the converting
machine ends up in the file. The WAV files keep the resolution of the source and the field at
offset 36 of the audio format block is set to it; 16 and 32 bit are what real programs carry,
24 bit is not yet verified. How FL Studio on macOS treats the backslashes is not known.

## Monolithic files

A program saved with the *Monolithic file* option keeps exactly the same preamble and block
structure; the samples are added as one extra block per sample container, which is the last
block of the container - after the sixteen 0x0204 blocks and before the 0x0004 terminator. The
block writer of the plug-in has two variants of it, selected by a mode value right before the
block is written:

| tag | content |
|----:|---------|
| 0x0205 | **uncompressed PCM**, one channel after the other (planar, not interleaved): for each channel `frameCount + 512` samples of the resolution of the audio format block - little-endian integers for 16 and 24 bit, floats for 32 bit. The writer loops over the channels and writes `(frameCount + 512) * bytesPerSample` bytes per channel. |
| 0x0206 | `u32 length, u32 0, FLAC stream` - the same audio **FLAC compressed**; the plug-in encodes it through a temporary file (`DirectWaveTemporaryFLACFile_can_be_deleted.flac`). |

The FLAC variant was confirmed on 85 monolithic programs of a commercial library (2040 sample
containers, version 0x26): in every one of them the length field equals the payload size minus
8, the field at offset 4 is 0, and the block sits between the last 0x0204 block and the
terminator. Every one of the 2040 embedded samples is 16 bit, stereo and 44.1 kHz, but the
resolution is not a constraint - a written program with 24 bit audio loads and plays.

The PCM variant is what older versions of the plug-in wrote (issue #381): a version 0x25
program saved by the DirectWave of 2018 carries its four stereo 16 bit samples as 0x0205 blocks
of exactly `(frameCount + 512) * 2 * 2` bytes, the first half of each block being the left
channel. The two halves are *not* interleaved frames: the right channel of the specimen is the
left one attenuated by 1.3 dB (a slightly panned source, identical apart from the gain in every
frequency band), and read as interleaved stereo the samples play an octave too high, since
every other sample then belongs to the other channel. The detector reads both variants; the
creator writes the FLAC one.

The sample path block (0x01F6) is still present in both variants and still holds the path of the
machine which saved the program, which is why the
[dwsanitizer](https://github.com/kachine/dwsanitizer) project can mask paths in monolithic
files; it is ignored when the embedded audio is present.

### The audio is stored in blocks of 512 frames, with a guard of 256 frames at each end

The frame count of every one of the 2040 FLAC embedded samples is a **multiple of 512**, and the
embedded audio of both variants always holds exactly 512 frames *more* than the frame count in
the audio format block: **256 frames of silence before the sample and 256 after it**. The FLAC
specimens of the commercial library decode to `[256 zero frames][frameCount frames of
audio][256 zero frames]`, and each channel plane of the PCM specimen has the same layout. Samples
in the non-monolithic programs have arbitrary lengths, so the rule belongs to the embedded-audio
path.

**The loop points do not count the guard**: a loop position addresses the sample, which starts
behind the leading 256 frames. Three independent observations pin this down:

* The loops of the PCM specimen are cross-faded (the last ca. 20000 frames before the loop end
  equal the frames before the loop start, converging to a bit-exact match at the end). That
  match holds up to the decoded frame `loopEnd + 256` and collapses within the next 16 frames
  (relative error 0.0 → 0.76 → 1.0 in all four zones), so the stored loop end is 256 frames
  before the end of the cross-fade in the padded buffer - i.e. the stored positions are relative
  to the sample.
* The loop end of a zone never exceeds the frame count - in 0 of the 1776 looped zones of the
  FLAC corpus (the loop ends sit 4 to 2952 frames before it, 1143 of them within 50) - where
  positions which count the guard could legitimately reach `frameCount + 255`.
* 11 of the 12 zones of the 'Strings Section' factory program (external samples) loop to
  exactly the frame count of their sample, 132300 = 3.000 s.

The detector therefore cuts the guard off and hands over `frameCount` frames starting at frame
256 with the loop points as stored, for both variants. The creator writes the same layout - 256
silent frames, the audio padded with silence to a multiple of 512 frames, 256 silent frames -
which reproduces what DirectWave itself writes; before this was understood it padded only at the
end, which made the plug-in skip the first 256 frames (5.8 ms) of every written sample and land
the loops 256 frames late.

A program whose samples do not fill their last block crashes the plug-in while loading (see the
crash section below), which is why the audio is padded to a full block.

The tags were found before a specimen was available by dumping the block writer of the
plug-in binary (see below): the payload length is a constant 8 bytes before the tag for
every block of fixed size, so the blocks *without* such a constant are the variable-length
ones - the sample name, the sample path and the two tags 0x0205 and 0x0206. The writer of the
current plug-in (FL Studio 2026) still carries both branches.

## Amplitude envelope (0x01FD)

Four floats: attack, decay, sustain, release as knob positions 0..1. Identified by
differential analysis of the factory programs:

* Attack is 0 in all seven specimens (sampled content plays instantly).
* Sustain is 1.0 everywhere except the 'Electric' piano, where it is **0.0** — and the
  Electric samples are looped, so sustain 0 with a long decay is exactly how a sampler
  makes a looped electric piano die away.
* Decay is 0.5 by default; Electric raises it to 0.81 (the long e-piano decay); the
  version 0x26 default is 1.0.
* Release is 0.25 by default and is nudged up on precisely the two sustained factory
  instruments (Rhodes 0.32, Strings 0.325); the version 0x26 default is 0.18.

The defaults differ per version: 0x25 = `0, 0.5, 1.0, 0.25`, 0x26 = `0, 1.0, 1.0, 0.18`.
The detector skips the envelope when the block equals the version defaults.

The knob-to-time law was measured the same way as the filter cutoff: a program was written
whose six zones differ only in the decay knob (0.20 … 0.95, sustain 0, so the note dies
while the key is held) next to five reference zones whose fade-out is baked into their
audio at exactly 0.5, 1, 2, 4 and 8 seconds. A recording of all of them gives

| decay knob | 0.20 | 0.35 | 0.50 | 0.65 | 0.80 | 0.95 |
|---|---|---|---|---|---|---|
| measured | 0.016 s | 0.14 s | 0.57 s | 1.65 s | 3.73 s | 7.49 s |

(measured to -40 dB and corrected by the 3 % which the reference zones show that metric to
be short - the 0.5 s reference measures 0.49 s and the 1 s reference 0.96 s). A
least-squares fit gives

```
seconds = 9.07 * position ^ 3.96
```

which reproduces every point within 3 %; the nearby round law `9 * position^4` is within
6.5 %. The previously assumed `10 * position^3` was wrong by up to a factor of three at
short times. The sustain is a level and therefore exact.

## Enumerations from the plugin binary

The DirectWave plug-in binary (`DirectWave_x64.dylib` of FL Studio 2026) contains its
enumerations as fixed-width (10 byte, NUL terminated) string tables, which makes them
authoritative rather than inferred. Search the binary for `Off      ` to find them; the
three tables follow each other:

| index | filter type | LFO waveform | loop mode |
|------:|-------------|--------------|-----------|
| 0 | Off | Sine | Disabled |
| 1 | Lowpass | Abs Sine | One-Shot |
| 2 | Highpass | Triangle | Forward |
| 3 | Bandpass | Square | Sustained |
| 4 | Notch | Saw | Bounce |
| 5 | Allpass | Inv Saw | |
| 6 | Minisynth | Random | |
| 7 | Vox | LP Random | |

The filter list is confirmed a second time by the editor library (`libeditor.dylib`), which
carries the plug-in's menus as Delphi VCL form data: the *FilterTypeMenu* holds one
`TQuickMenuItem` per type whose `Tag` property is the enum value (`Off` has no Tag, i.e.
0, then Lowpass = 1 … Vox = 7). That extraction is trustworthy because the *LoopTypeMenu*
right next to it yields exactly the loop values which the real files prove
(Disabled = 0, Forward = 2).

The loop mode table confirms the decoding of the loop mode field: the 0 and 2 of the
specimens are *Disabled* and *Forward*, and it adds *One-Shot* (plays to the end and
ignores a note-off), *Sustained* (loop while the key is held, then play the remainder =
the model's loop-until-release) and *Bounce* (= alternating/ping-pong). All five are
converted in both directions.

A fourth table right after them holds the modulation **sources** and **targets** in one
list of 14 byte entries. The first 24 entries are the sources:

```
 1 Note Key      5 Program Lfo 1   9 Zone Env 1    13 Amp Follower
 2 Note Velocity 6 Program Lfo 2  10 Zone Env 2    14 Sample Pos
 3 Mod Wheel     7 <Reserved>     11 Zone Lfo 1    15 Random Value
 4 Pitch Bend    8 <Reserved>     12 Zone Lfo 2    16-19 Mod Val 1-4
```

Entry 24 is a `---` separator and the rest are the 47 modulation targets, which double as
the names of the automatable parameters:

```
 0 Voice Pitch      12 Amp Env Att      24 Delay Send
 1 Voice Gain       13 Amp Env Dec      25 Chorus Send
 2 Voice Pan        14 Amp Env Sus      26 Reverb Send
 3 Sample Start     15 Amp Env Rel      27 Dry Amount
 4 Loop Start       16 Ring Mod Rate    28 Ts. Time
 5 Loop End         17 Ring Mod Mix     29 Ts. Grain
 6 Fl1 Cutoff       18 Decimator Stp    30 Ts. Smooth
 7 Fl1 Resonance    19 Decimator Mix    31-46 Mod Amt P1-1 .. P4-4
 8 Fl1 Shape        20 Reducer Bits
 9 Fl2 Cutoff       21 Reducer Mix
10 Fl2 Resonance    22 Phaser Freq
11 Fl2 Shape        23 Phaser Mix
```

This confirms the structure the manual describes - two filters with cutoff/resonance/shape
per zone, an ADSR amplitude envelope, and a 4x4 modulation matrix - and matches the block
inventory below (two 0x01FB filter blocks, the 0x01FD envelope, sixteen 0x0204 matrix
slots). In a matrix slot the source is the source index above and the **target is the index
in this table plus one** (the separator is target 0 = no target).

## Filter blocks (0x01FB, twice - filter 1 and filter 2)

```
offset 0: u32 type   (the filter type enum above - an INTEGER, not a float)
offset 4: f32 cutoff (knob position 0-1)
offset 8: f32 resonance (knob position 0-1)
offset 12: f32 unknown (0.0 in all specimens; the 'Shape' of the parameter table?)
offset 16: f32 unknown (0.0 in all specimens)
```

Every specimen has both filters Off, so the layout was settled by experiment: three probe
programs were written which put a Lowpass into the candidate fields, and only the variant
with the **type as a 32-bit integer at offset 0 combined with a low cutoff at offset 4**
silenced the zone (a low-pass at a near-minimum cutoff mutes a 220 Hz saw wave), while the
control zone in the same program stayed audible. The variant which put the type into the
2-byte block 0x01FC changed nothing.

The cutoff knob is mapped exponentially **from 45 Hz to 20 kHz**. Since the knob laws are
not stored in the binary (see below), the range was measured by listening: a program with
ten zones was written which play the same 220 Hz saw wave through a low-pass filter with
the cutoff knob at 0.10, 0.18, 0.26 … 1.0. The fundamental starts to pass at the zone with
the knob at **0.26** - which puts the cutoff at 220 Hz there - and the wave is fully open
at **0.66**. A range of 45 Hz to 20 kHz reproduces the first (219.7 Hz) almost exactly and
puts the second at ca. 2.5 kHz, i.e. about the 11th harmonic, which is consistent with
'fully open'; it also explains the two quiet zones below (83 Hz and 135 Hz cutoff against a
220 Hz fundamental). The remaining uncertainty is roughly ±10 %. Only the first filter is converted since the model has one filter per
zone; the second block is left at its template default (Off).

## Parameter block hypotheses (single tweaked specimen)

The DirectWave manual gives the structure that matches the remaining blocks: two LFOs and
a 4x4 modulation matrix.
* 0x0204 (16 of them, 8 bytes) = **the 4x4 modulation matrix**: `u16 source, u16 target,
  f32 amount`. Both indices address the source/target table of the plug-in binary (see the
  enumeration section), the target with an offset of one. That decoding makes the two
  defaults of the desktop programs read correctly: `(2,2,0.5)` = Note Velocity to Voice Gain
  and `(4,1,0.5714)` = Pitch Bend to Voice Pitch. The FL Studio Mobile programs default to
  `(2,2,1.0)`, `(3,34,0.75)` = Mod Wheel to Mod Amt P1-3 and `(12,1,0.5)` = Zone LFO 2 to
  Voice Pitch instead, which is why their containers must not be used as a template for
  programs written for the desktop plug-in.
* 0x0202 (twice, 16 bytes) = **Zone Env 1 / Zone Env 2**, four floats each. The four
  Acoustic Guitar programs which route Zone Env 1 to the filter cutoff are the only ones
  whose first block differs from the default, which is what identifies it.
* 0x0203 (twice, 20 bytes) = **Zone LFO 1 / Zone LFO 2**, see below.

## LFOs (0x0203, twice) and the modulation matrix (0x0204)

```
offset 0: u32 waveform (the LFO waveform enum above)
offset 4: f32 rate     (knob position 0-1)
offset 8: 3 unknown floats (1.0, 0.0, 0.0 in the factory programs)
```

An LFO does nothing on its own; it has to be routed in the modulation matrix, so a slot and
its LFO block are always read and written together. Of the whole corpus only 'Electric'
routes a zone LFO to something audible (Zone LFO 1 to Voice Pan) and it is also the only
program whose LFO 1 rate differs from the default 0.1 - which identifies the rate field.

Three probe programs pinned the laws, each with eight zones on the eight white keys of one
octave, all playing the same 220 Hz sine, differing in exactly one value; a recording of the
eight notes gives the law directly, since the modulation rate is the cycle rate of the
recorded envelope and the depth is its peak-to-peak swing.

**The rate** knob is quadratic:

| knob | 0.0 | 0.3 | 0.45 | 0.6 | 0.75 | 0.9 | 1.0 |
|---|---|---|---|---|---|---|---|
| measured | off | 1.79 Hz | 4.07 Hz | 7.19 Hz | 11.23 Hz | 16.20 Hz | 19.98 Hz |
| `20 * knob^2` | 0 | 1.80 | 4.05 | 7.20 | 11.25 | 16.20 | 20.00 |

Every point lands on the law, and the law predicts the 2.52 Hz which both depth probes show
at their knob position of 0.355 - an independent confirmation, since those two recordings
were made for a different purpose. A knob of 0 is off.

**The modulation amount is bipolar**: 0.5 is no modulation, the distance from it is the
strength and the side is the sign. The strength is the **cube** of that distance doubled,
`strength = (2 * |amount - 0.5|)^3`, which is why the 22 factory programs which carry a
`Zone LFO 2 -> Voice Pitch` slot at exactly 0.5 do not wobble. Measured against the pitch,
where the deviation of the recorded sine can be read in cent:

| amount | 0.4 / 0.6 | 0.25 / 0.75 | 0.9 |
|---|---|---|---|
| strength | 0.008 | 0.125 | 0.512 |
| measured | 19.3 / 19.6 ct | 299.3 / 298.8 ct | 1220.7 ct |
| `2400 * strength` | 19.2 ct | 300.0 ct | 1228.8 ct |

So a pitch modulation reaches **2400 cent at the full strength** and the law holds within
2 % over a range of 60:1. The two zones at the amounts 0 and 1 sweep two octaves at 2.5 Hz,
which the pitch tracker can no longer follow; they are not part of the fit.

**A gain modulation is linear**, not in decibels: the strength is the modulation index of
the linear gain, so a strength of 1 lets the gain reach zero. Measured as the index of a
sinusoid fitted to the recorded envelope:

| strength | 0.008 | 0.064 | 0.125 | 0.216 | 0.343 | 0.512 | 0.729 | 1.0 |
|---|---|---|---|---|---|---|---|---|
| measured index | 0.026 | 0.065 | 0.120 | 0.229 | 0.347 | 0.533 | 0.746 | 0.926 |

The mean absolute error is 0.019 and the only real deviation is at the full strength, where
the trough of the modulation is digital silence which the fit cannot reach.

**Both laws were confirmed through the plug-in itself**: a converted program with a 5 Hz
vibrato of 100 cent and a 4 Hz tremolo of 12 dB plays back at 4.99 Hz and 93.9 cent against
the 5.00 Hz and 94.4 cent of a reference rendered from the written program, and its
modulation index measures 0.5996 against the 0.6063 of the reference. Measure the depth by
fitting a sinusoid to the envelope, not as its peak-to-peak swing - the release tail of a
played note inflates the latter by several decibels.

**A filter cutoff modulation (target 7, Fl1 Cutoff) moves the cutoff by 12800 cent at the full
strength**, again with the cubic strength. Measured with a probe program: white noise through
the low-pass filter at knob 0.5 with a resonance of 0.6, so that the cutoff shows as a peak in
the spectrum, modulated by a square LFO at 0.2 Hz which holds each level for 2.5 seconds. The
peak swings symmetrically around its unmodulated position (ca. 490 Hz):

| amount | 0.6 | 0.7 | 0.75 | 0.8 | 0.9 / 1.0 | 0.25 |
|---|---|---|---|---|---|---|
| strength | 0.008 | 0.064 | 0.125 | 0.216 | 0.512 / 1.0 | -0.125 |
| measured peaks | no visible swing | 302 / 780 Hz | 191 / 1198 Hz | 94 / 2349 Hz | fully open / silent | 1254 / 191 Hz |
| octaves / strength | - | 10.7 | 10.6 | 10.7 | - | 10.9 |

The amount below 0.5 inverts the LFO (its first level is the high one). Note that the
unmodulated peak at knob 0.5 sits at ca. 490 Hz, not at the 949 Hz the 45 Hz to 20 kHz knob
range predicts; a resonance peak is not necessarily the cutoff, therefore the knob range was
left as it is, but it should be measured again.

Both directions convert the two zone LFOs: LFO 1 to the pitch (vibrato) and LFO 2 to the
gain (tremolo). A volume depth in decibels maps to the modulation index the same way the
Decent Sampler support does it, `index = 1 - 10^(-dB/20)`. A filter cutoff LFO is read from
either zone LFO; when writing, it shares the zone LFO of the pitch or of the volume if that
one has the same waveform and rate, otherwise it takes an unused one, and it is dropped if both
are in use with different settings.

The modulation wheel dials in an LFO the way the FL Studio Mobile programs do it: a second
slot routes the source *Mod Wheel* (3) to the target *Mod Amt* of the LFO slot, which is
`32 + the index of the slot` (P1-1 is 32, P1-3 is 34). **The target numbering and that the
modulation is added to the amount of the LFO slot are confirmed**: the FL Studio demo does not
pass the modulation wheel to DirectWave at all (even a direct Mod Wheel to Voice Pitch slot
does nothing), therefore a probe used the *Note Velocity* (2) as the source instead. Hard notes
turned a vibrato slot at 0.5 into a vibrato, deepened one at 0.75 with a velocity slot at 1.0
and made it shallower with one at 0.0, while the same slot aimed at 33 or 35 changed nothing.
In FL Studio the wheel reaches the plug-in once CC1 is linked to *Omni - Mod Wheel (Wrapper)*.

**How far the wheel moves the amount was then measured**: a probe routed a square LFO (0.2 Hz) to
the pitch of a 220 Hz sine and the wheel to the Mod Amt of that slot, and was played with the
wheel fully up. The swing matches when the **strength** of the wheel slot (the same cube law)
times 0.5 is added to the **amount** of the LFO slot, which then goes through the cube law
again:

| LFO slot / wheel slot | 0.5 / 0.6 | 0.5 / 0.75 | 0.5 / 0.9 | 0.5 / 0.25 | 0.75 / 0.75 | 0.75 / 0.25 |
|---|---|---|---|---|---|---|
| resulting amount | 0.504 | 0.5625 | 0.756 | 0.4375 | 0.8125 | 0.6875 |
| predicted swing | 0 ct | ±5 ct | ±322 ct | ±5 ct (inverted) | ±593 ct | ±124 ct |
| measured swing | 0 ct | ±5 ct | ±342 ct | ±5 ct (inverted) | ±593 ct | ±124 ct |

So the 0.75 of the Mobile programs only adds 0.0625 to the amount. The two extreme combinations
0.5 / 1.0 and 0.5 / 0.0 (resulting amounts 1.0 and 0.0, predicted ±2400 cent) both measured
**±1200 cent** - either the pitch modulation is limited to one octave or the resulting amount is
limited; this was not investigated further (the pitch law above was only measured up to the
strength 0.512).

The end point with the wheel fully up is right, but **the way there is not linear**: the wheel
moves the amount of the LFO slot linearly and the cube law is applied afterwards, so with an LFO
slot at 0.5 the depth grows with the cube of the wheel position - half-way up gives only about an
eighth of the full depth and most of the change happens in the last quarter of the travel. This
is how the plug-in works and cannot be compensated in the program: the amount of the wheel slot
only sets the end point, two wheel slots are summed before the cube law as well, and a base
depth on the LFO slot would soften the curve but keep the LFO audible with the wheel down.

## Two crashes, one lesson

Both crashes seen while developing this support came from writing a value into a field
where the real files only ever show a different value population:

* The sample count at preamble 0x4A kept the template's value instead of the real number
  of containers - DirectWave trusts the count and reads past the end of the container
  list, which crashes the plug-in loader with an access violation.
* The field at offset 12 of the audio format block was written as 2 (bytes per frame),
  while real files hold powers of two from 4 to 128 (the DirectWave zone list shows this
  field in its 'Ticks' column). The loader accepted it, but the editor crashed when it
  drew the zone.
* A sample whose frame count is not a multiple of 512 crashes the loader with an access
  violation a few bytes past the end of a heap block. The lengths of the samples of a
  converted instrument are whatever the source has - resampling 48 kHz material to 44.1 kHz
  produced 25 ragged lengths out of 63 and crashed; the same instrument converted without
  resampling happened to land on 128 frame boundaries and loaded. See the block rule above.

Therefore: **never write a value outside the population observed in real files** unless
the meaning is confirmed from a table inside the plug-in binary (as the loop modes above
are).

A quieter version of the same mistake costs sound instead of a crash: the first version of
the creator built its programs from the container of an FL Studio Mobile factory program and
zeroed the program parameter blocks 0x0069 to 0x006C. Every written program loaded, but the
percussive attack of the source instrument was gone. The templates therefore come from a real
**monolithic desktop** program; a written file now equals a real program byte for byte except
for the six blocks which carry the converted content (zone mapping, sample name, sample path,
audio format, amplitude envelope, embedded audio).

## The knob laws are not in the binary (searched)

The cutoff and envelope-time laws were searched for in the plug-in binary and are **not
stored as data**:

* No lookup tables: a scan for monotonically rising float arrays of 48 entries or more in
  an audio-plausible range returns nothing.
* No range pairs: no adjacent (minimum, maximum) frequency constants in single or double
  precision anywhere in either library.
* The parameters do have ranges - the binary contains the source file name
  `DirectWaveParameters.cpp` and the assertion text `RangeMin < RangeMax` - but no data
  table of parameter descriptors references the parameter name strings, so the ranges are
  passed as immediates when the parameter list is built in code. Extracting them would
  require disassembling that constructor.

What the search did yield is the display formatting of the parameters, which corroborates
several decodings: `%.1f dB` and `-oo dB` for gains (so the gain really is a level with a
silent bottom, as the -96 dB parked layers of converted E-mu presets assume), `%.2d L` /
`Center` / `+%.2d R` for panning (0.5 is the center), `%d Ticks` for the field at offset
12 of the audio format block (which the zone list shows in its *Ticks* column), and
`%.1f Hz` / `%.2f kHz` / `%.2f sec` / `%.2f ms` / `%d Cents` for the remaining units.

Both the cutoff and the envelope time law were therefore measured by listening instead
(see the filter and envelope sections above): a program whose zones differ in one knob
only, played from the on-screen keyboard of the plug-in, with reference zones whose
behavior is baked into their audio to calibrate the measurement. The plug-in wrapper's
own parameter list is *not* a way to read the values: it shows the channel settings of FL
Studio, not the 47 DirectWave parameters.

## Banks (DWB)

Decoded from one specimen: *The Boyfriend Soundfont (by NyxTheShield).dwb* (version 0x26, 8
programs on the MIDI channels 1-8), which comes with the DWP of its first program.

The first 0x24 bytes of a program file are a header which banks share - they are byte-identical
apart from the magic (`DwPr` / `DwBk`). In a program file the header is followed by exactly one
block: the fields at 0x24 and 0x28 of the preamble table are the tag (0x0001) and the payload
length of that **program block**, whose payload is the rest of the file. A bank is the same header
followed by:

| tag    | count | length | content |
|-------:|------:|-------:|---------|
| 0x0206 | 1     | 7      | bank settings, `01 00 00 00 00 00 01` in the specimen, meaning unknown |
| 0x0005 | 16    | 628    | one block per MIDI channel, see below |
| 0x0001 | 128   | var    | one program block per program slot |

The payload of a program block is the content of a DWP file from offset 0x30 on (the remainder of
the preamble and the program blocks), so a field at offset X of a DWP is at X - 0x30 in the slot
(e.g. the sample count at 0x1A). Program 0 of the specimen is identical to the shipped DWP in all
144 blocks apart from the path block 0x0067, which in the bank points to a temporary file
(`...\Temp\Image-Line\DirectWave\temp_conv0000.dwp`). The field at slot offset 0x0C (DWP 0x3C)
is the index of the slot. Slots without a program still carry the complete block structure: the
slots 8-15 of the specimen have the name but no sample container, the slots 16-127 the name `---`
and an empty path. All programs of the specimen have the same name (the 31 character truncated
name of the DWP they were loaded from).

The detector reads a program by putting the header with the magic `DwPr` and the 12 byte header
of the program block in front of the payload, which gives the bytes of the DWP file of that
program, and parses it like a DWP.

The creator writes a bank the other way round: the header and the bank settings block are copied
from the specimen, the channel blocks from its unused channel 8 (with the MIDI channel, the
program slot, the volume and the panning patched) and each program block carries a DWP created as
for a single program minus its first 48 bytes, with the slot index patched at 0x0C. An empty slot
is a DWP with the name `---`, an empty path and no sample container. Built from the slots of the
specimen, this layout reproduces the specimen except for the playing state in the channel blocks
(offsets 4 and 548-555), and the empty slot written by the creator is byte-identical to the
specimen's slots 16-127. Like DirectWave, the creator assigns the program slot of a channel to
the channel's number. DirectWave also accepts FLAC (0x0206) sample data in banks, which the
creator writes, although the specimen only uses PCM: a test bank with a FLAC and a PCM version of
the same program played both.

### Channel block (0x0005, 628 bytes)

DirectWave shows these parameters per channel: instrument (= program slot), output, pitch-bend
range (-999..+999, default +200), pitch-bend position (0..1, default 0.5 = center), modwheel
position (0..1), volume, panning (0..1, default 0.5 = center), expression (0..1), mute and solo.
The fields were located with probe banks which changed one candidate field per channel:

| offset | type | specimen                             | meaning |
|-------:|------|--------------------------------------|---------|
| 0      | u32  | 0..15                                | MIDI channel |
| 4      | u32  | 79, 89, 72, 60, 78, 78, 89, 64, 60...| probably the last played note (60 on the unused channels), state |
| 520    | u32  | 0..15                                | instrument: the program slot which the channel plays |
| 524    | u8   | 0                                    | **mute** (any value other than 0, tested 1-0x80) |
| 525    | u8   | 0                                    | **solo** (any value other than 0, tested 1 and 2) |
| 526-527| u8   | 0                                    | no visible effect |
| 532    | s32  | 200                                  | **pitch-bend range** in cents, signed (+123 and -50 tested) |
| 548    | f32  | tiny values or +inf (twice)          | state, not used |
| 564    | f32  | 0                                    | **pitch-bend position**, -1..1 with 0 = center (0.2 shows a positive bend) |
| 568    | f32  | 0                                    | **modwheel position** |
| 572    | f32  | 0.7874 (= 100/127)                   | **volume**, displayed as 0..1 |
| 576    | f32  | 0.5                                  | **panning** (0.5 = center) |
| 580    | f32  | 1.0                                  | **expression** |

All other bytes are 0. Writing values into 528, 536-560 and 584-620 had no visible effect; the
output is not identified since FL Studio offers only one output for DirectWave. The detector
reads the volume, multiplied by the expression, as a MIDI channel volume relative to its default
of 100/127 (40 * log10, the curve of the General MIDI recommendation). DirectWave displays the
raw value (0.787 and 0.5), so the curve is an assumption. A program has no pitch-bend range of its
own (pitch bend only appears as a source of the modulation matrix), therefore the range of the
channel is applied to all zones of the program it plays; when writing, the range of the first zone
is set on the channel. The pitch-bend and modwheel positions are playing state and not converted.

### Sample data

All 92 sample containers of the specimen carry their audio as uncompressed PCM (0x0205) - also a
version 0x26 file, so the PCM variant is not only written by older versions. The PCM blocks have
exactly `(frameCount + 512) * bytesPerSample * channels` bytes in 16 bit as well as 32 bit, mono
and stereo, 44.1 and 48 kHz.

## Not yet decoded

* The LFO block layout and the source/target enums of the modulation matrix.
* Trigger groups (round-robin/random cycles) and their location in the opaque bytes.
* The bank settings block (0x0206) and most of the channel blocks (0x0005) of a bank.

## Detector fall-back: sampled/Automap file names

When the preset file is not a parseable `DwPr` stream (e.g. a .dwb bank), the detector
falls back to parsing the names of the WAV files in the associated sample folder:

* Auto-sampling names (written by FL Studio's *Create DirectWave instrument*):
  `<program> Layers_<note>_<velocity>.wav` for a single cycle or
  `<program> <N>xCycles_<note>_<velocity>_<cycle>.wav` for N round-robin cycles.
  Key and velocity ranges are reconstructed by mid-point interpolation between the
  sampled root notes/velocities (the algorithm of the DirectWave-to-Sampler project).
* Automap token names (documented in the DirectWave manual): everything after the last
  `_` is a list of `+`-separated tokens: a bare note = root key, `K<low>-<high>` = key
  range, `V<low>-<high>` = velocity range, `TG<n>` = trigger group, `TY<n>` = trigger
  type (0 normal, 1 cycle, 2 random, 3 avoid previous), `TF<n>`/`TO<n>` frequency/overlap.
  Example from the manual: `samplename_C4+KA3-F#4+V64-95+TG1+TY3+TF100+TO15.wav`.

All note names use the Image-Line octave convention described above.
