# GigaSampler / GigaStudio Format (GIG)

GigaSampler (1998) and its successors GigaStudio 2 and 3 (Nemesys, later
Tascam, discontinued 2008) were the first software samplers which streamed
their samples from the hard disk. An instrument file (`*.gig`) contains any
number of instruments together with all their samples. Large libraries split
the samples into additional extension files (`*.gx01`, `*.gx02`, ...).

GIG is an extension of the Downloadable Sounds Level 2 format (DLS, see the DLS
specification of the MIDI Manufacturers Association). All DLS chunks keep their
meaning, the GigaStudio specific parameters are stored in additional chunks
whose IDs mostly start with `3`.

All values are little-endian. Chunks are padded to an even size as in every
RIFF file.

## Versions

The version is stored in the DLS `vers` chunk (2 x 32 bit, read as 4 x 16 bit):

| Offset | Size | Content |
|---|---|---|
| 0 | 2 | minor version |
| 2 | 2 | major version: 1 = GigaSampler, 2 = GigaStudio 2, 3 = GigaStudio 3 |
| 4 | 2 | build |
| 6 | 2 | release |

The version is displayed as `major.minor.release.build`. Files of GigaSampler
often have no `vers` chunk at all and are treated as version 1. Versions written by ConvertWithMoss: `1.0.304.57684`, `2.0.304.57684` and
`3.0.305.41851` (values found in files of the respective GigaStudio version).

The major version changes the size of several chunks:

| | Version 1 / 2 | Version 3 |
|---|---|---|
| `3lnk` size | 172 bytes | 1092 bytes |
| Dimensions per region | 5 | 8 |
| Dimension regions per region | 32 | 256 |
| Zones of a dimension | always 2^bits | any number up to 2^bits (stored) |
| `3ewa` size | 140 bytes | 148 bytes (+ 8 dimension upper limits) |
| Pool table entries (`ptbl`) | 32 bit offset | 64 bit (file number + offset) |
| Extension files | no | yes (`xfil`) |
| `3ewg` size | 12 bytes | 16416 bytes |
| `3ddp` size | 10 bytes | 16 bytes |
| Bit depth | 16 | 16 or 24 |

Features seen in real files: the release trigger dimension is only used since
version 2, the round robin dimension only in version 3. Files with major version
1 or 2 can still be loaded by GigaStudio 3.

## File layout

```
RIFF 'DLS '
  LIST 'INFO'      file information (INAM, ICMT, IENG, ICRD, ISFT, ...)
  vers             version (see above)
  colh             number of instruments (u32)
  dlid             optional DLS ID (GUID, 16 bytes)
  einf             statistics, version 2 and 3 only (see below)
  3crc             sample checksums, version 2 and 3 only (see below)
  LIST 'lins'      instruments
    LIST 'ins '    one per instrument
      LIST 'INFO'  INAM (instrument name), ISFT, ...
      dlid
      insh         instrument header
      LIST 'lrgn'  regions
        LIST 'rgn2'          one per region (key range)
          rgnh               region header
          wsmp               DLS wave sample (only used if no dimension region exists)
          wlnk               DLS wave link (sample of dimension region 0)
          3lnk               dimension definitions and sample indices
          LIST '3prg'        dimension regions
            LIST '3ewl'      one per dimension region
              wsmp           tuning, gain and loop of the dimension region
              3ewa           GigaStudio parameters of the dimension region
          LIST '3dnm'/'3dnl' dimension names (optional)
          3ddp               unknown, 0xFF bytes
      LIST 'lart'
        3ewg       GigaStudio instrument parameters
  LIST '3gri'      sample groups
    LIST '3gnl'
      3gnm         one per group: 64 byte name (e.g. 'Default Sample Group')
  xfil             extension files, version 3 only (optional)
  doxf             GigaPulse file, version 3 only (optional)
  ptbl             pool table: position of every sample in 'wvpl'
  LIST 'wvpl'      wave pool
    LIST 'wave'    one per sample
      fmt          WAVE format (PCM, 1 or 2 channels, 16 or 24 bit)
      LIST 'INFO'  INAM: sample name
      data         audio data (interleaved PCM or compressed)
      smpl         WAVE sampler chunk (loop type)
      3gix         sample group index (u16 + 2 bytes padding)
      ewav         compression information (only for compressed samples)
```

The order of the top level chunks varies between the versions. GigaStudio 2
writes `einf` before `3crc`, GigaStudio 3 the other way round, GigaSampler
writes neither. A reader must not rely on the order.

The `data` chunks can be very large (a single file can be up to 2 GB for
version 1/2 and up to 4 GB for version 3). ConvertWithMoss therefore reads the
chunk tree with random access and loads the audio data only when needed.

## Wave pool and extension files

### ptbl - Pool table

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | size of the header (8) |
| 4 | 4 | number of samples |
| 8 | ... | one entry per sample |

Version 1/2: each entry is a 32-bit offset. Version 3: each entry is 8 bytes,
the first 32 bits are the number of the file which contains the sample
(0 = the GIG file, 1 = `.gx01`, 2 = `.gx02`, ...), the second 32 bits the
offset. The offset is relative to the start of the data of the `wvpl` list
(i.e. directly after its list type `wvpl`) and points to the start of the
`LIST 'wave'` of the sample.

The sample index which is used in `wlnk` and `3lnk` is the index into this
table.

### xfil - Extension files

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | number of extension files |
| 4 | 144 * n | one entry per file |

Entry (144 bytes):

| Offset | Size | Content |
|---|---|---|
| 0 | 128 | file name, 0-terminated ASCII, e.g. `Virtual Grand Piano Demo.gx01` |
| 128 | 16 | DLS ID (GUID) of the extension file, must match its `dlid` chunk |

An extension file is a complete RIFF file with the form type `DLS ` which
contains a `dlid` chunk and a `LIST 'wvpl'` with the waves of the samples. The file number of
the pool table refers to the n-th entry of this list (1-based). The files are
searched in the folder of the GIG file.

### doxf - GigaPulse

Refers to an extension file with the ending `.gx99` which contains the
convolution data of GigaPulse (e.g. microphone models). It does not contain any
samples and is ignored by ConvertWithMoss.

### Sample chunks

* `fmt`: standard WAVE format chunk. The format tag is always 1 (PCM), even
  for compressed samples.
* `smpl`: standard WAVE sampler chunk. Only the loop type at offset 40 is used
  (0 = forwards, 1 = alternating, 2 = backwards); the loop start and length of
  the playback are taken from the `wsmp` chunk of the dimension region.
* `3gix`: index of the sample group (`3gnm`) the sample belongs to.

## Compression

Compressed samples (GigaStudio 'lossless compression', `.gig` files of some
libraries) are marked by the presence of an `ewav` chunk in the wave list. The
`data` chunk then contains frames of 2048 sample frames (16-bit) or 256 sample
frames (24-bit). Each frame starts with one mode byte per channel, followed by
the parameter headers of the channels, followed by the audio data:

| Mode | Bits per sample | Header | Bytes per channel and frame (without header) |
|---|---|---|---|
| 0 | 16 (raw) | 0 | 4096 |
| 1 | 8 (delta) | 4 | 2048 |
| 2 | 24 (raw) | 0 | 768 |
| 3 | 16 (2nd order delta) | 12 | 512 |
| 4 | 12 (2nd order delta) | 12 | 384 |
| 5 | 8 (2nd order delta) | 12 | 256 |

Modes 0 and 1 are used for 16-bit samples, modes 2-5 for 24-bit samples. The
last frame is shorter; its number of samples is calculated from the remaining
bytes.

* 16-bit, mode 1: the header contains the start value `y` and the start delta
  `dy` (2 x signed 16 bit). For each sample: `dy -= delta; y -= dy`. Stereo
  samples are interleaved (left and right byte/word alternating).
* 24-bit, modes 3-5: the header contains 4 signed 24-bit values `y`, `y - dy`,
  `ddy` and `dddy`. For each sample: `dddy -= delta; ddy -= dddy;
  dy = -dy - ddy; y += dy`. Mode 4 packs two 12-bit deltas into 3 bytes. Stereo
  samples are not interleaved, the data of the right channel follows the data
  of the left channel of the frame.
* 24-bit samples might have been truncated before the compression. If the
  version of the `ewav` chunk (u32 at offset 0) is larger than 2, the number of
  truncated bits is stored at offset 84 (stereo) or 64 (mono); the decoded
  values are shifted left by this number.

ConvertWithMoss never writes compressed samples.

## Instrument

### insh - Instrument header (DLS)

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | number of regions |
| 4 | 4 | bank: bits 8-14 = MSB, bits 0-6 = LSB, bit 31 = drum instrument |
| 8 | 4 | program number (0-127) |

### 3ewg - Instrument parameters

| Offset | Size | Content |
|---|---|---|
| 0 | 2 | effect send |
| 2 | 4 | attenuation |
| 6 | 2 | fine tune in cents (signed) |
| 8 | 2 | pitch-bend range in semi-tones |
| 10 | 1 | bit 0 = piano release mode, bits 1-7 = lowest key of the key-switch range |
| 11 | 1 | highest key of the key-switch range |

Version 3 adds 16404 more bytes. From offset 32 they can contain MIDI rules
(controller trigger, legato, alternator; not decoded). They are written as
zeros.

## Region

A region covers a key range. All variations of the sound on this key range
(velocity layers, round robins, release samples, key-switches, ...) are not
separate regions as in DLS but *dimension regions* of the one region.

### rgnh - Region header (DLS)

| Offset | Size | Content |
|---|---|---|
| 0 | 2 | lowest key |
| 2 | 2 | highest key |
| 4 | 2 | lowest velocity (ignored by GigaStudio, written as 0) |
| 6 | 2 | highest velocity (ignored by GigaStudio, written as 127) |
| 8 | 2 | options (1 = self non-exclusive) |
| 10 | 2 | key group (exclusive group, 0 = none) |
| 12 | 2 | layer (optional) |

### 3lnk - Dimension definitions

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | number of dimension regions |
| 4 | 8 * 5 / 8 * 8 | dimension definitions (5 in version 1/2, 8 in version 3) |
| 44 / 68 | 4 * 32 / 4 * 256 | sample index (pool table) of each dimension region, -1 = no sample |

Dimension definition (8 bytes):

| Offset | Size | Content |
|---|---|---|
| 0 | 1 | dimension type, see below (0 = unused slot) |
| 1 | 1 | number of bits |
| 2 | 1 | bit position (sum of the bits of all previous dimensions) |
| 3 | 1 | bit mask (only informative) |
| 4 | 1 | number of zones; 0 before version 3 which means 2^bits |
| 5 | 3 | unused |

The index of a dimension region is the sum of `zone << bitPosition` over all
dimensions. Indices which are not reachable (e.g. zone 3 of a dimension with 3
zones in version 3) are unused.

Dimension types:

| Code | Dimension | ConvertWithMoss |
|---|---|---|
| 0x80 | Sample channel (left/right of a stereo pair of mono samples) | combined to stereo, otherwise panned left/right |
| 0x81 | Layer | separate group per layer ('Layer 1', 'Layer 2', ...) |
| 0x82 | Velocity | velocity range of the zone |
| 0x83 | Channel aftertouch | separate groups |
| 0x84 | Release trigger | zone 1 = release trigger zone |
| 0x85 | Keyboard (key-switch) | key-switch of the group, see below |
| 0x86 | Round robin | play logic round robin with sequence position |
| 0x87 | Random | as round robin |
| 0x88 | Smart MIDI | separate groups |
| 0x89 | Round robin keyboard | as round robin |
| 0x01-0x5F | MIDI controller with this number, e.g. 0x01 modulation wheel, 0x40 sustain pedal | separate groups |

Dimensions which are stored as separate groups get a group name like
`Layer 1 - Keyswitch 2 - Sustain Pedal 1`.

The keyboard dimension selects its zone by the last key which was played in the
key-switch range of the instrument (`3ewg` offsets 10/11). The range is divided
equally into the zones (`zone = (key - low) * zones / (high - low + 1)`, as
LinuxSampler does), so several keys can select the same zone and a zone may not
be reachable at all. Until a key-switch is played, zone 0 is active. When
reading, the lowest key which selects a zone becomes the key-switch of its
group; unreachable zones are skipped. Without a valid range (high <= low) the
zones are stored as separate groups.

The zone ranges of a dimension are taken from (in this order):

1. version 3: the *dimension upper limits* of the dimension regions (`3ewa`
   offset 140 + slot), each zone ends at the upper limit of its dimension
   region;
2. the velocity dimension of version 1/2: the velocity upper limit (`3ewa`
   offset 124) if it is not 0;
3. otherwise the range 0-127 is split into equal parts
   (`(zone + 1) * 128 / zones - 1`).

Stereo samples are stored as interleaved WAVE data. A region which uses stereo
samples has a sample channel dimension with 2 zones (1 bit); both zones
reference the same (stereo) sample. Instruments with separate left and right
mono samples use the same dimension with different samples.

### 3dnm / 3dnl - Dimension names

Optional list of dimension names (`3dnm` in version 3, `3dnl` before). Not
used, written empty.

### 3ddp

Unknown, always filled with 0xFF (10 bytes in version 1/2, 16 bytes in
version 3).

## Dimension region

### wsmp - Wave sample (DLS)

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | size of the header (20) |
| 4 | 2 | unity note (root key) |
| 6 | 2 | fine tune (signed, cents) |
| 8 | 4 | gain (signed): attenuation, dB = -gain / 655360 |
| 12 | 4 | options (crossfade, always 0) |
| 16 | 4 | number of loops (0 or 1) |
| 20 | 16 | loop: size (16), type (0), start, length (in sample frames) |

GigaStudio always writes the space for one loop, even if there is no loop; the
chunk is therefore always 36 bytes.

### 3ewa - GigaStudio parameters

Times and frequencies are stored exponentially:
`value = 1.000000008813822 ^ raw`, `raw = ln (value) / ln (1.000000008813822)`.
A raw value of `0x80000000` means 0.

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | size of the chunk |
| 4 | 4 | LFO 3 (pitch) frequency in Hz (exp.) |
| 8 | 4 | EG 3 (pitch) attack time in seconds (exp.) |
| 12 | 2 | unknown |
| 14 | 2 | LFO 1 (amplitude) internal depth |
| 16 | 2 | unknown |
| 18 | 2 | LFO 3 (pitch) internal depth in cents (signed) |
| 20 | 2 | unknown |
| 22 | 2 | LFO 1 (amplitude) control depth |
| 24 | 2 | unknown |
| 26 | 2 | LFO 3 (pitch) control depth in cents (signed) |
| 28 | 4 | EG 1 (amplitude) attack (exp.) |
| 32 | 4 | EG 1 decay 1 (exp.) |
| 36 | 2 | unknown |
| 38 | 2 | EG 1 sustain level in 0.1 % (0-1000) |
| 40 | 4 | EG 1 release (exp.) |
| 44 | 1 | EG 1 controller (attack/decay/release influence) |
| 45 | 1 | EG 1 controller options |
| 46 | 1 | EG 2 controller |
| 47 | 1 | EG 2 controller options |
| 48 | 4 | LFO 1 frequency (exp.), default 3 Hz |
| 52 | 4 | EG 2 (filter) attack (exp.) |
| 56 | 4 | EG 2 decay 1 (exp.), default 0.005 s |
| 60 | 2 | unknown |
| 62 | 2 | EG 2 sustain in 0.1 %, default 1000 |
| 64 | 4 | EG 2 release (exp.), default 2 s |
| 68 | 2 | unknown |
| 70 | 2 | LFO 2 (filter) control depth |
| 72 | 4 | LFO 2 frequency (exp.), default 3 Hz |
| 76 | 2 | unknown |
| 78 | 2 | LFO 2 internal depth |
| 80 | 4 | EG 1 decay 2 (exp.), `0x7FFFFFFF` = infinite sustain |
| 84 | 2 | unknown |
| 86 | 2 | EG 1 pre-attack level in 0.1 % |
| 88 | 4 | EG 2 decay 2 (exp.), `0x7FFFFFFF` = infinite sustain |
| 92 | 2 | unknown |
| 94 | 2 | EG 2 pre-attack level |
| 96 | 1 | velocity response curve and depth (see below) |
| 97 | 1 | release velocity response |
| 98 | 1 | velocity response curve scaling (0 or 20 = none) |
| 99 | 1 | attenuation controller threshold |
| 100 | 1 | unknown, always 10 |
| 101 | 3 | unknown |
| 104 | 2 | sample start offset in frames |
| 106 | 2 | unknown |
| 108 | 1 | bit 0: pitch does *not* follow the keyboard; bit 4/5: dimension bypass by CC 94/95 |
| 109 | 1 | pan: 0..63 = right (0 = center), 64..127 = left (-(value - 63)) |
| 110 | 1 | bit 0: self mask (a note stops lower velocity notes on the same key) |
| 111 | 1 | unknown |
| 112 | 1 | bits 0-2: LFO 3 controller (0 = internal, 1 = modulation wheel, 2 = aftertouch, 3 = internal + modulation wheel, 4 = internal + aftertouch); bit 5: LFO 3 sync; bit 6: 'turbo' low-pass filter; bit 7: invert attenuation controller |
| 113 | 1 | attenuation controller |
| 114 | 1 | LFO 2 controller (bits 0-2), sync (bit 5), external resonance controller (bit 6), flip phase (bit 7) |
| 115 | 1 | LFO 1 controller (bits 0-2), resonance controller (bits 3-5), sync (bit 6), flip phase (bit 7) |
| 116 | 2 | EG 3 depth in cents, 12-bit two's complement (-1200..1200) |
| 118 | 2 | unknown |
| 120 | 1 | channel offset * 4 |
| 121 | 1 | bit 0: MS decode, bit 1: sustain defeat |
| 122 | 2 | unknown |
| 124 | 1 | velocity upper limit (version 1/2) |
| 125 | 3 | unknown |
| 128 | 1 | release trigger decay |
| 129 | 2 | unknown |
| 131 | 1 | bit 7: EG 1 hold |
| 132 | 1 | bit 7: filter enabled; bits 0-6: cutoff frequency (0-127) |
| 133 | 1 | cutoff controller (1 = none) |
| 134 | 1 | bits 0-6: cutoff velocity scale (default 20); bit 7: invert cutoff controller |
| 135 | 1 | unknown |
| 136 | 1 | bits 0-6: resonance; bit 7: resonance is not dynamic |
| 137 | 1 | bit 7: cutoff follows the keyboard; bits 0-6: key tracking breakpoint (default 60) |
| 138 | 1 | cutoff velocity: curve * 5 + dynamic range (default 3) |
| 139 | 1 | filter type: 0 = low-pass, 1 = band-pass, 2 = high-pass, 3 = band-reject |
| 140 | 8 | version 3 only: upper limit of the zone of this dimension region for each of the 8 dimensions |

The filter cutoff is a value of 0-127 without a documented frequency;
ConvertWithMoss maps it exponentially to 20 Hz - 20 kHz. The 'turbo' low-pass
(bit 6 of offset 112) is read as a 4-pole low-pass, all others as 2-pole
filters.

#### Velocity response

The value at offset 96 is `curve * 5 + depth` with the curves 0 = non-linear,
1 = linear, 2 = special, and the depth 0-4 (larger values are unknown curves). 
ConvertWithMoss uses the attenuation of the curve at
the lowest velocity (optionally scaled by offset 98) as the amplitude velocity
modulation depth. When writing, the linear curve (5-9) which is closest to the
velocity modulation depth of the zone is selected.

### Envelopes and LFOs as used by ConvertWithMoss

* EG 1 (amplitude): pre-attack level, attack, decay 1, sustain, release. If
  decay 2 is not infinite, the sound fades out: decay 1 + decay 2 becomes the
  decay time and the sustain level 0.
* EG 3 (pitch): the pitch starts at the depth and returns to the original
  pitch within the attack time. It is mapped to a pitch envelope with a start
  level of 1, a decay time of the EG 3 attack and a sustain level of 0.
* LFO 3 (pitch): frequency, internal depth and modulation wheel depth (control
  depth) become the vibrato.
* EG 2 (filter envelope), LFO 1 (tremolo) and LFO 2 (filter LFO) are not
  converted; written with the GigaStudio defaults.

## Statistics and checksums

### einf - Statistics (version 2 and 3)

One part for the whole file followed by one part per instrument. Each part has
the size `number of samples / 8 + 49` bytes:

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | 0 |
| 4 | 4 | number of used sample channels |
| 8 | 4 | number of used samples |
| 12 | 4 | number of instruments (file part) / 1 (instrument part) |
| 16 | 4 | number of regions |
| 20 | 4 | number of dimension regions |
| 24 | 4 | number of loops |
| 28 | 8 | 0 |
| 36 | 4 | instrument index (instrument part) |
| 40 | 4 | total number of samples |
| 44 | 4 | 0 |
| 48 | n/8 + 1 | bit field: bit i = sample i is used |

### 3crc - Checksums (version 2 and 3)

One entry of 8 bytes per sample (in the order of the pool table): a 32-bit flag
(1 = valid) followed by the CRC-32 (standard, as in ZIP) of the audio data of
the sample.

## Implementation notes

* **Reading:** every instrument becomes a multi-sample. The format version is
  logged. Samples in missing extension files are reported and the affected
  zones are skipped. 16-bit and 24-bit compressed samples are decompressed.
* **Writing:** the version is selected in the options (`GigVersion` 1, 2 or
  3). Zones are sorted into regions by their key ranges; overlapping zones of a
  region are distributed over the dimensions sample channel, layer, velocity,
  release trigger (version 2 and 3), round robin (version 3) and keyboard
  (key-switch), in this order. For the keyboard dimension the smallest number of
  zones (a power of 2 before version 3) and the shortest key-switch range are
  searched for which each key-switch is the lowest key of its zone, e.g. the
  key-switches 29, 31, 33 and 35 are written as 4 zones over the range 29-36.
  Zones without a key-switch are written into all key-switch zones. The
  key-switch bits are reserved first (at most 4 bits for version 1, 3 for
  version 2 and 6 for version 3); higher key-switches are dropped.
  The bit budget is 5 bits (32 dimension regions) for version 1/2 and 8 bits
  (256) for version 3; if it is exceeded, round robins are removed first, then
  layers, then neighbouring velocity zones are merged. Before version 3 the
  number of velocity zones is padded to a power of 2. Dropped zones are logged.
* Mixed mono and stereo samples in one region are not possible (the sample
  channel dimension applies to the whole region); mono samples are then used
  for both channels.
* Samples are written uncompressed, 16-bit (versions 1/2) or 16/24-bit
  (version 3), only if they are referenced. The audio data is streamed into
  the file and the pool table is patched afterwards.
* A file must not exceed 2 GB (version 1/2) or 4 GB (version 3); writing
  extension files is not supported.

## Status

Reading was tested with the GigaSampler 3 factory library (including the
extension file of the 'Virtual Grand Piano' demo) and with about 160 files of
commercial libraries of all three versions. Written files have not yet
been tested in GigaSampler/GigaStudio itself.
