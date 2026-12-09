# E-mu Emulator X bank format (EXB / EBL)

A sound bank consists of

* one **`*.exb`** file which holds all presets of the bank and a list of the samples it uses, and
* a sibling folder named **`SamplePool`** which holds one **`*.ebl`** file per sample.

The sample files are named `<bank name>SL<index>.ebl` with a three digit, 1-based, zero padded
index, e.g. `PROcussionSL018.ebl`. This naming convention is the only link between a bank and its
samples; the bank stores no path. Sample indices may have gaps.

A second variant stores all samples of a bank in a single sample pool file
`SamplePool/<bank name>.ebl` and links them with `EXSL` instead of `E5SL` chunks, see
[Sample pool link chunk](#sample-pool-link-chunk-exsl). It was found in the 'Sample Pools' edition of
the *Planet Earth* sound set (2004), whose 'Single Samples' edition stores the same library with one
file per sample.

Numbers are **big-endian** unless noted otherwise. Only the numeric fields of the EBL sample header
and the EBL trailer are little-endian. Strings are UTF-16LE in a fixed size field, padded with
zeros; a field of 64 bytes therefore holds up to 32 characters.

## Container

Both file types use the same IFF-like container:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 0      | 4    | `FORM`                                                             |
| 4      | 4    | Size of everything that follows (file size - 8)                    |
| 8      | 4    | `E5B0`                                                             |
| 12     | 4    | `TOC2`                                                             |
| 16     | 4    | Size of the table of contents                                      |
| 20     | *n*  | Table of contents, 78 bytes per entry                              |
| ...    |      | The chunks the table of contents points to                         |

`TOC2` is usually the first of the top-level chunks which follow the form type `E5B0`. The banks
which take their samples from a single sample pool file store a chunk `INFO` of 8 bytes in front of
it, which holds `ROM1` and a zero 32-bit number; the table of contents then starts at offset 36. A
reader should therefore walk the top-level chunks until it finds `TOC2`.

A table of contents entry is:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 0      | 4    | Chunk tag, one of `E5P1` (preset), `E5SL` or `EXSL` (sample link), `E5S1` (sample) |
| 4      | 4    | Size of the chunk payload                                          |
| 8      | 4    | Offset of the chunk from the start of the file                     |
| 12     | 2    | Index of the chunk (0-based for presets, 1-based for samples)      |
| 14     | 64   | Name                                                               |

## Format generations

The chunks are versioned and grew over the lifetime of the product, so a reader must take their
size from the chunk header instead of assuming it. The observed generations are:

| Chunk                | Old                         | New                                   |
|----------------------|-----------------------------|---------------------------------------|
| `Phdr` preset header | version 1, 142 bytes        | version 2, 148 bytes; version 3, 154  |
| `Zhdr` zone header   | version 1, 16 bytes         | version 2, 28 bytes                   |
| `E5Vs` voice settings| 12 bytes                    | 14 bytes                              |
| `E5Oc` oscillator    | version 2, 40 bytes         | version 3, 50 bytes                   |
| `LIST FuGL`          | absent                      | 1279 bytes, three function generators |
| Sample header        | version 1, audio at 184     | version 2, audio at 188, `EXLZ` trailer |

Fields were appended rather than inserted: the chorus width at offset 27 of `E5Oc` sits at the same
place in both the 40 and the 50 byte version, and the sample index and original key of `Zhdr` are at
the same offsets in both of its versions.

## Chunks

A chunk the table of contents points to starts with its tag, a big-endian size, and a 2 byte index
which repeats the index of the table of contents entry. The size covers the index and the payload,
so a chunk occupies `payload size + 10` bytes and the entries follow each other without padding:

```
tag(4) size(4) index(2) payload(size - 2)
```

Nested chunks inside a payload have no index; they are plain `tag(4) size(4) payload(size)`. A
`LIST` chunk holds a 4 byte list type followed by its child chunks, as in RIFF.

An `*.exb` file lists all presets first and then all samples. After the last chunk the factory banks
contain slack space filled with `0x01` bytes, which is included in the `FORM` size. The slack is not
required.

## Sample link chunk (`E5SL`)

The payload is a single big-endian 32-bit number, the 1-based index of the sample. It is always
identical to the chunk index and to the number in the file name of the `*.ebl` file. The name of the
table of contents entry is the sample name and matches the name stored inside the `*.ebl` file.

## Sample pool link chunk (`EXSL`)

The payload is 20 bytes: a big-endian 32-bit number, the 1-based number of the sample in the single
sample pool file `SamplePool/<bank name>.ebl`, followed by a 16 byte ID. All links of a bank hold the
same ID, which does not appear in the sample pool file, so the file is found by its name only. In
*Planet Earth* the number always equals the chunk index, which is the sample index the zones use.

The sample pool file is the same container as a sample file, but its table of contents holds one
`E5S1` entry per sample, whose index is the number of the sample. The payload of each chunk is a
complete sample as described below; in *Planet Earth* all 755 of them use header version 1. The
audio of the compared sample 'Bass Kalimba F1' is identical to the one of the 'Single Samples'
edition, which uses header version 2, except that the version 1 sample holds one more frame at the
start and at the end; its loop is therefore one frame later.

## Sample file (`*.ebl`)

An `*.ebl` file is a container with a table of contents of exactly one `E5S1` entry. The payload of
that chunk starts at offset 108 of the file. All offsets below are relative to the start of that
payload; `108 + offset` is the position in the file.

| Offset | Size | Endian | Content                                                        |
|--------|------|--------|----------------------------------------------------------------|
| 0      | 2    |        | Zero                                                           |
| 2      | 2    | LE     | Header version, 1 or 2                                         |
| 4      | 64   |        | Name                                                           |
| 68     | 4    | BE     | 301 in some banks, per-sample and check-sum-like in others (see below) |
| 72     | 4    | LE     | Start of the left channel data                                 |
| 76     | 4    | LE     | Start of the right channel data                                |
| 80     | 4    | LE     | End of the left channel data                                   |
| 84     | 4    | LE     | End of the right channel data                                  |
| 88     | 4    | LE     | Loop start of the left channel                                 |
| 92     | 4    | LE     | Loop start of the right channel                                |
| 96     | 4    | LE     | Loop end of the left channel (the last sample of the loop)     |
| 100    | 4    | LE     | Loop end of the right channel                                  |
| 104    | 4    | LE     | Sample rate in Hz                                              |
| 108    | 2    | LE     | Unknown, 94 or 95 in some banks and 0 in the others            |
| 110    | 2    | LE     | 1 if the sample is looped, otherwise 0                         |
| 112    | 1    |        | Always 1                                                       |
| 113    | 1    |        | Number of channels minus one: 0 for mono, 1 for stereo         |
| 114    | 1    |        | Mask of the used channels: 1 for mono, 3 for stereo            |
| 115    | 1    |        | Bytes per sample of one channel: 2 for 16-bit PCM, 4 for 32-bit floating-point data |
| 116    | 64   |        | Comment, UTF-16; names the sound set a sample was taken from   |
| 180    | 1    |        | Zero                                                           |
| 181    | 4    | LE     | Offset of the trailer, 0 if there is none (version 2 only)     |
| 185    | 3    |        | Zero (version 2 only, version 1 pads with 3 bytes to offset 184)|

Two of these fields are not reproduced when writing, which is why a written bank is not
byte-identical to its source even though the audio data is:

* The value at offset 68 is 301 in the PROcussion bank and zero in the Halion Synth Kit, which is
  where the 'format marker' reading came from. In the E-mu General MIDI and the DSF Classic
  Synthesizers banks it differs for every single sample, so it is far more likely a check sum or an
  identifier. The creator writes 301.
* The comment at offset 116 names the sound set a sample was taken from ('Mini Moog - Xboard',
  'Keyboard - GM') and is filled in three of the four banks measured. It is provenance of the
  original authoring, cannot be derived from the converted data and the model has nowhere to carry
  it, so the creator leaves it empty.

The audio data follows at the offset given by the start of the left channel, which is 184 for
version 1 and 188 for version 2. It is 16-bit signed little-endian PCM, that is, the raw content of
a WAV data chunk, unless offset 115 holds 4: then it is 32-bit little-endian IEEE floating-point
data, which is how the Emulator X stores samples with a resolution above 16 bit - the X3 manual
notes that '24-bit samples are stored on disk using 32-bits'. The channel starts and ends and the
loop points of the header count bytes of that width; the `MARK` trailer counts frames either way.

The two channels are stored one after the other, not interleaved. A sample is mono if the right
channel is empty, which the factory banks express in two ways: version 1 sets the right channel
start behind its end, version 2 gives both channels the same start and end. A stereo sample stores
the right channel behind the left one, starting at the next 4 byte boundary *behind* the end of the
left channel - so the gap between the two is 4 bytes if the left channel already ends on such a
boundary and 2 bytes if it does not. This holds for all 153 stereo samples of the corpus.

Two zero bytes follow the audio data. Version 2 files may then carry a trailer, an `EXLZ` chunk with
a little-endian size which contains further little-endian chunks:

* `INFO`, 8 bytes, meaning unknown, always `1, 1`.
* `MARK`, 8 bytes, the loop start and the loop end as sample frame numbers. The loop start is the
  first frame of the loop, the loop end is the frame behind the loop, so it repeats the offsets of
  the header.

## Preset chunk (`E5P1`)

The payload is a sequence of chunks:

| Tag         | Size | Content                                                           |
|-------------|------|-------------------------------------------------------------------|
| `Phdr`      | 154  | Preset header                                                     |
| `E5IC`      | 20   | Initial controller values, `-1` for 'unset'                       |
| `E5CL`      | 516  | Preset wide modulation cords, unused in the factory banks         |
| `E5MP`      | 12   | The rates of the two lag processors (see the voice)               |
| `EXPs`      | 12   | Preset settings, byte 5 is the preset volume (100)                |
| `LIST AEL ` | 44   | Arpeggiator, two `E5E1` chunks                                    |
| `LIST RmpL` | 48   | Ramp generators, two `ERmp` chunks                                |
| `LIST CrdL` | 292  | Preset modulation cords, 16 `E5Cd` chunks                         |
| `LIST E5VL` | *n*  | The voices, one `E5V1` chunk each                                 |
| `EXEd`      | 92   | Editor state, optional                                            |

The voice lists of the ZERO-G banks claim 92 bytes more than their preset holds - the size of the
optional `EXEd` chunk, which these presets do not contain - while their voices end with the preset.
A chunk which runs past the end of its parent therefore has to be cut there, not dropped.

`Phdr` is:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 0      | 4    | Version, 3                                                         |
| 4      | 64   | Preset name                                                        |
| 68     | 64   | Category of the preset ('Synthesizer', 'Keyboard - GM'); empty in some banks. Read and written, mapped onto the categories of the model |
| 132    | 4    | Number of voices                                                   |
| 136    | 8    | Zero                                                               |
| 144    | 4    | `0xFFFFFFFF`                                                       |
| 148    | 6    | Zero                                                               |

## Voice chunk (`E5V1`)

A voice is one layer of a preset. It has a key range, a velocity range and a full set of synthesis
parameters, and it references its samples through a zone list. All factory presets use exactly one
zone per voice, so a voice is effectively one sample zone; a keyboard map is built from many voices.

| Tag         | Size | Content                                                           |
|-------------|------|-------------------------------------------------------------------|
| `Vhdr`      | 16   | Voice header, incl. the pitch bend range                          |
| `E5Vs`      | 14   | Voice settings, byte 5 and byte 13 are 100                        |
| `E5MP`      | 12   | The rates of the two lag processors                               |
| `LIST TWL ` | 52   | Three `ETW ` windows: key, velocity and real-time                 |
| `LIST CCWL` | 94   | Five `ECCw` continuous controller windows                         |
| `E5Oc`      | 50   | Oscillator                                                        |
| `E5Am`      | 12   | Amplifier                                                         |
| `E5Fl`      | 62   | Filter                                                            |
| `LIST EvL ` | 220  | Three `E5Ev` envelopes: amplitude, filter and auxiliary           |
| `LIST LFOL` | 64   | Two `E5LF` LFOs                                                   |
| `LIST FuGL` | 1279 | Three `EFGn` function generators                                  |
| `LIST CrdL` | 652  | 36 `E5Cd` modulation cords                                        |
| `LIST E5ZL` | *n*  | The zones                                                         |

A window chunk `ETW ` is `version(4) low(1) lowFade(1) highFade(1) high(1)`. The first window of the
`TWL ` list is the key range, the second the velocity range and the third the real-time range. The
fade values are the crossfade widths, which the manual confirms are given in number of keys
respectively velocity steps.

The `CrdL` list holds 36 modulation cords, which matches the 'Cord 1-36 Amount' modulation
destination of the manual. A cord is `version(4) source(1) destination(1) amount(float, 4)` with the
amount in percent. The numeric codes of the sources and destinations are not documented; the cord
which routes velocity (source 0x0C) to the amplifier volume (destination 0x40) is the first cord of
every factory voice and carries the velocity sensitivity.

`E5Oc` carries the tuning: byte 14 is the transpose and byte 15 the coarse tuning, both signed and
in semitones, and the float at offset 16 is the fine tuning in cents. The manual gives the ranges as
-36..+36 semitones, -72..+24 semitones and ±100 cents, which the factory banks stay inside; the fine
tuning is always a multiple of 100/64 cents because the E-mu tunes in 1/64 semitone steps. Transpose
shifts the keyboard position of the voice while coarse tuning stretches its samples - for a voice
with a single zone, which is what the factory banks use throughout, both simply offset the playback
pitch. The float at offset 27 is the chorus width.

`E5Am` is `version(4) volume(float, 4) pan(1) reserved(3)`. The volume is the value in decibels, the
range the manual gives is -96 dB to +10 dB with a default of 0 dB. Across all 18670 voices no value
ever exceeds 10.0, which is that maximum; the third party banks, whose authors never touched the
control, store 0.0 throughout, which is the default; and the E-mu factory banks store 10.0
throughout, which is E-mu turning their ROM conversions up to the maximum. Values in between are
hand set levels such as 8.981 or -20.577.

The pan is a signed byte, which the manual confirms as -64 for hard left to +63 for hard right. The
E-mu banks stay inside that range but banks written by third party converters use up to ±127, so a
reader has to clamp.

`E5Fl` is `version(4) type(1) cutoff(float, 4) gain(float, 4) reserved(49)`, always version 1 and
62 bytes long. The cutoff is normalized to 0..1; the gain, which is the resonance, is zero in every
voice of the corpus.

The filter type is **not** an index into the list of 55 filters the manual prints - the Emulator X3
inserted the 'Morph Designer' filter in the middle of that list, which would have renumbered every
filter behind it and broken older banks. It is the `group | variant` encoding of the EOS hardware
samplers, which the Emulator X inherited together with the filter set itself, with the variant in
the low three bits. All 226274 voices of the collection confirm this: the codes which occur are
exactly the group boundaries and there is not a single code in the gaps between them, in particular
none at 3..7, 10..15 or 19..31.

| Code       | Filter                                                             |
|------------|--------------------------------------------------------------------|
| 0, 1, 2    | Low-pass 4-pole (the standard filter), 2-pole, 6-pole              |
| 8, 9       | High-pass 2-pole, 4-pole                                           |
| 16, 17, 18 | Band-pass 2-pole, 4-pole, contrary band-pass (the closest to a notch) |
| 32..34     | Swept EQs                                                          |
| 64..66, 72 | Phasers, flanger                                                   |
| 80, 81     | Vowel formant filters                                              |
| 96, 97, 104| Programmable morph filters                                         |
| 131..163   | The 12th order filters which the Emulator X added beyond the EOS set |
| 127        | No Filter                                                          |

Only the low-pass, high-pass and band-pass groups have an equivalent outside the E-mu world.

### Fields of Emulator X

Emulator X contains a table of the names of all 637 voice parameters (e.g.
`oscillator/bend-up-range`), a dispatcher which maps each of them to a field of the voice objects
and a writer for each chunk. Together they give the meaning of most fields of the voice chunks. The
offsets are relative to the payload of the chunk, which starts with the 4 byte version.

`Vhdr`:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 0      | 4    | Version, 1                                                         |
| 4      | 1    | Number of zones                                                    |
| 5      | 1    | Unknown, 0                                                         |
| 6      | 1    | Amplifier 'classic response', 1 in all factory banks               |
| 7      | 4    | Pitch bend up range in semitones (float), 2.0 in the factory banks |
| 11     | 4    | Pitch bend down range in semitones (float, positive), 2.0          |
| 15     | 1    | Zero                                                               |

The bend range is the range of the pitch wheel itself: the 'Vintage Keys' bank has no cord from
the pitch wheel at all but bends by 2 semitones. Emulator X handles the range in whole semitones.

`E5Oc`:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 4      | 1    | Unknown                                                            |
| 5      | 1    | Key assign group                                                   |
| 6      | 2    | Key delay in milliseconds                                          |
| 8      | 2    | Key delay as a tempo value, used depending on the key delay mode   |
| 10     | 4    | Sample offset in percent of the sample length (float), 0..100      |
| 14     | 1    | Transpose in semitones (signed), -36..36                           |
| 15     | 1    | Coarse tuning in semitones (signed), -72..24                       |
| 16     | 4    | Fine tuning in cents (float)                                       |
| 20     | 4    | Glide rate                                                         |
| 24     | 1    | Fixed Pitch Mode                                                   |
| 25     | 1    | Key mode, 0..14                                                    |
| 26     | 1    | Unknown                                                            |
| 27     | 4    | Chorus width in percent (float)                                    |
| 31     | 4    | Chorus amount in percent (float)                                   |
| 35     | 1    | Chorus initial ITD in 1/32 (signed), -32..32                       |
| 36     | 1    | Key latch                                                          |
| 37     | 1    | Glide curve                                                        |
| 38     | 1    | Key delay mode                                                     |
| 39     | 1    | Unknown                                                            |
| 40     | 4    | Speed (float)                                                      |
| 44     | 4    | Loop select in percent (float)                                     |
| 48     | 2    | Loop start flag                                                    |

`E5Am`: byte 9 is a parameter without a name in the table (0x45), byte 10 the envelope dynamic
range.

`E5Fl`:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 4      | 1    | Filter type                                                        |
| 5      | 4    | Cutoff, 0..1 (float)                                               |
| 9      | 4    | Gain, 0..1 (float), the resonance of the low-, high- and band-pass filters |
| 13     | 12   | Morph parameters 1 to 8 (signed bytes) and 4 further bytes         |
| 25     | 36   | The six sections of the Morph Designer filter, 6 bytes each (low gain, low frequency, high gain, high frequency, type) |
| 61     | 1    | Zero                                                               |

`E5Vs` holds four pairs of a byte and a percentage (bytes 4 to 11) and a percentage as 16 bit value
(100); their meaning is unknown. `E5MP` holds the rates of the two lag processors (float × 10);
these are the floats which are mostly 4.0 and 7.0 in other banks.

How the 20 E-mu sound sets (119748 voices) use these fields:

* Bend range: ±2 semitones in 114891 voices, ±12 in 2519, 0 (no bend) in 751, others such as ±5,
  ±8 or +5/-7 (asymmetric). 1135 voices have a cord from the pitch wheel in addition.
* Filter gain: set in 6764 voices, 2318 of them with a low-pass filter; 1305 of these also have
  the cord from controller B into the resonance, which adds to it.
* Sample offset: set in 2852 voices, most often 0.787% (1/127). The engine starts the sample at
  this percentage of the range between the start and the end of the sample. 47 voices use 100%
  without any modulation of the sample start (destination 0x34) - why is unknown.
* Chorus width 100% in 46701 voices, chorus amount in 8028, key mode in 1395, assign group in
  9960, glide rate in 1274, key delay in 1700, `E5Am` byte 9 in 11797.

### The cutoff is often parked at the bottom

A static cutoff read on its own is misleading. Of the 78619 voices which use a filter, 39321 have
the cutoff at or near zero, and 96.7% of those route a modulation cord into the filter frequency
(destination 0x38) which opens it again - the Proteus 2000 family of banks does this almost
everywhere. Reading such a voice as a filter at 57 Hz without its modulation turns it into silence.

The sources which drive the filter frequency are, in order of frequency, 0x14 (50497 cords), 0x0C
(velocity), 0x11, 0x50 and 0x51.

## Modulation cord sources and destinations

The manual lists both in a fixed order but without their numbers. The numbers are not consecutive;
like the filter types they are grouped, which is what let the Emulator X3 add sources and
destinations without renumbering the existing ones. The following are established, the first three
from the EOS documentation of the E4B format and the rest from this collection:

| Code        | Source                                                              |
|-------------|---------------------------------------------------------------------|
| 0x08, 0x09  | Key, in the two polarities the manual lists as `+` and `~`          |
| 0x0A..0x0C  | Velocity, in the three polarities `+`, `~` and `<`                  |
| 0x14..0x23  | The 16 assignable MIDI controllers A to P                           |
| 0x50, 0x51  | Filter envelope                                                     |

| Code  | Destination                                                               |
|-------|---------------------------------------------------------------------------|
| 0x2F  | Fine pitch, 1 semitone at 100%                                            |
| 0x30  | Pitch, 32 semitones at 100%                                               |
| 0x38  | Filter frequency                                                          |
| 0x39  | Realtime resonance                                                        |
| 0x40  | Amplifier volume                                                          |
| 0x41  | Amplifier pan                                                             |
| 0xA8+ | Amount of cord 1 to 36                                                    |

The numbers are the ones of the EOS samplers (see E4B_FORMAT.md), which also gives the LFO sources:
0x60/0x61 is LFO 1 centered/positive, 0x68/0x69 LFO 2 and 0x11 the modulation wheel. The default
cords of a voice route the modulation wheel into the amount of cord 3 (0xAA), which routes LFO 1 to
the pitch with amount 0 - the modulation wheel vibrato - and cord 4 routes LFO 2 to the pitch with
amount 0.

That 0x14..0x23 are the controllers A to P is established by the `E5IC` chunk, which holds their 16
initial values with 0xFF for 'not set'. Of the 5404 presets which use source 0x14, **every single
one** sets the initial value of controller A, while 7355 of the 7911 presets which do not use it
leave it unset; the same holds for 0x15 and controller B and for 0x20..0x23 and the controllers M to
P. It also matches the manual, which gives the standard function of controller A as 'Controls Filter
Frequency' and of controller B as 'Controls Filter Resonance' - and indeed 0x14 drives destination
0x38 in 50497 cords and 0x15 drives destination 0x39 in 48897.

So the cutoff a voice actually starts at can be calculated:

```
start = static cutoff + sum over the cords into 0x38 of (initial value / 127) * (cord amount / 100)
```

In 3354 of the 5376 presets which route a controller to the cutoff that initial value is between 96
and 127, which opens the filter almost completely; the rest start anywhere between closed and open.
The meaning of the remaining sources, in particular of the ones which are neither a controller nor
the filter envelope, is still unknown.

### Further cords and parameters (18 sound sets, 7513 presets, 104722 voices)

The *Single Samples* editions of 18 E-mu sound sets (Mo'Phatt, Orbit, Planet Earth, PROcussion,
Proteus 1-3, Proteus X Composer, PX-7, SP-1200, Vintage Keys, Virtuoso 2000 and others) confirm and
extend the cord table:

* **Resonance**: the static resonance is not stored, the banks set it with controller B (0x15)
  into the resonance (0x39), which 33512 voices have. With the initial value of controller B the
  resonance a voice starts with follows as for the cutoff; it is above 0 in about 5000 voices.
* **Key tracking**: key `+` (0x08, 2242 voices, mostly 20-40 %) and key `~` (0x09, 2842 voices,
  mostly 70-100 %) into the cutoff. As on the Emulator IV a +100 % cord from key `+` tracks 0.713
  octave per octave; the centered source swings over twice the range and therefore tracks twice as
  steeply.
* **Pitch envelope**: the auxiliary envelope (0x58, 0x59, 0x5A) into the pitch, 127 voices.
* **Pitch bend**: the bend range is stored in the voice header (see above). Additionally, 1103
  voices route the pitch wheel (0x10) into the pitch, mostly with 6 % (2 semitones on the 32
  semitone scale); whether Emulator X adds this cord to the bend range is not known. The two floats
  of the `E5MP` chunks (mostly 4.0 and 7.0) are the rates of the lag processors.
* **Fixed Pitch Mode**: byte 24 of `E5Oc` (0/1, 772 voices, mostly drum kits, effects and drones).
  In Orbit-3 it is set in *sfx:Dirt 1 NTP*, whose name marks it as non-transposing, and the manual
  describes the mode as turning the keyboard transposition of the voice off, e.g. for drones. It is
  read as a key tracking of 0 and written for a zone without key tracking.
* **Not available in the format**: the manual of the Emulator X has no playback direction (reverse
  is a destructive edit of the sample) and no 'loop in release' option; the loop of a sample always
  plays on. *Cycle Groups* (a round robin of the Emulator X3) are set in the key CC window; no bank
  of the corpus uses them, so their encoding is unknown.
* **Formerly undecoded flags** (see the fields taken from Emulator X above): byte 38 of `E5Oc`
  (0/1, 533 voices of 39 presets, guitars, strings and keys) is the key delay mode, bytes 6 and 8
  of `E5Oc` are the key delay. Byte 9 of `E5Am` (0-3, 1302 voices, many of them drum kits) and the
  rare byte 4 of `E5Oc` are still unknown.

An envelope chunk `E5Ev` is `version(4) reserved(6)` followed by six stages of
`time(float, 4) level(float, 4) curve(1)`. The level is a percentage (-100..100). The
manual describes the stages as attack 1, attack 2, decay 1, decay 2, release 1 and release 2: the
envelope runs from zero towards the level of each stage in turn, holds at the level of decay 2 until
the note is released - that level is therefore the sustain level - and then runs through the two
release stages. Every voice has three of them, the amplitude, the filter and the auxiliary envelope;
the modulation cords give the latter two no depth in any factory bank.

Byte 8 of the chunk is the envelope mode: 1 = time based, 2 = tempo based ('Factory' in the
display, which shows the time × 127 as an integer rate). The 20 E-mu sound sets use the tempo based
mode in 1162 of 359244 envelopes. Byte 9 is probably the repeat flag. The curve byte of the stages
is 0 in all of them.

The time is not in seconds (the largest time in the 'Vintage Keys' bank is 0.4496) but a position in
the range of 0..1 on a table of 256 times. The following was taken from the code of Emulator X
which displays and sets the times in seconds (`EmulatorX.exe` of 2008):

* The position is multiplied by 255 and the time is interpolated linearly between the two
  neighbouring entries of the table. The first 128 entries are the E-mu envelope times from 0 to
  163.6 seconds (0, 0.012, 0.024, 0.036, 0.048, 0.054, ... 142.362, 163.6); each of the following
  128 entries is a semitone ratio (2^(1/12)) longer than the previous one, up to 265931 seconds.
* The time of the table is the time for the full level range. The time of a stage is that time ×
  the absolute level change of the stage (the level in the range of -1..1 minus the level of the
  previous stage, 0 in front of attack 1); release 1 and a stage without a level change use the
  full time. E.g. a decay 2 from 100% to a sustain of 75% at the position 0.2832 (index 72.2 of the
  table, 4.096 seconds) takes 1.024 seconds.
* Chunks of version 1 store the positions twice as large, Emulator X halves them when it reads
  them.
* Emulator X sets the default release 1 time to 20/127 (0.6606 seconds).
* The sound engine does not use this table but one of 256 speeds (the time per block divided by
  the time of the table) and interpolates between the speeds; the result differs from the
  interpolated times by far less than 1%. A stage runs with this speed through its level change,
  which gives the same time as above.

In the tempo based mode, the time is the rate divided by 127. The engine looks it up in a table of
128 speeds, interpolates between them and multiplies the result with the level change of the stage
and with the tempo, which makes the duration of a stage a number of beats independent of its level
change:

* Rate 0 is instant.
* Rates 1 to 6 last 2/3, 0.7, 0.75, 0.8, 5/6 and 0.9 sixteenths of a beat.
* From rate 7 on, the duration is 1/16 beat × 2^(octave) × the ratio of the step inside the
  octave (12 steps: 1, 25/24, 9/8, 6/5, 5/4, 4/3, 7/5, 3/2, 8/5, 5/3, 9/5, 15/8). Rate 7 is a 1/16
  beat, rate 19 a 1/8 beat, rate 127 64 beats (32 seconds at 120 BPM). In the 20 E-mu sound sets
  2051 tempo based stages use rate 127.
* The tempo is the one of Emulator X, 120 BPM by default and at most 240 BPM.

The table and the tempo based rates are in `EmulatorXEnvelopeTime`; tempo based envelopes are read
at 120 BPM.

## LFO chunk (`E5LF`)

The `LIST LFOL` holds two `E5LF` chunks of 22 bytes, LFO 1 and LFO 2:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 0      | 4    | Version, 2                                                         |
| 4      | 4    | Delay in seconds (float)                                           |
| 8      | 4    | Rate in Hertz (float), 0.08 to 18.01                               |
| 12     | 1    | Note division if the rate follows the tempo, 1 in an unused LFO    |
| 13     | 1    | Wave shape, numbered like the EOS samplers (see E4B_FORMAT.md)     |
| 14     | 4    | Variation (float)                                                  |
| 18     | 1    | Key sync, 1 = the LFO restarts with each note                      |
| 19     | 1    | 1 = the rate follows the tempo (BPM), the rate field then is 4.082 |
| 20     | 1    | A further LFO parameter, mostly 0                                  |
| 21     | 1    | Zero                                                               |

An unused LFO has the rate 8.176 Hz, division 1 and shape 1 (sine).

## Zone list (`LIST E5ZL`)

Per zone a `Zhdr` chunk followed by a `LIST TWL ` with two `ETW ` windows, the key range and the
velocity range of the zone. They are relative to the ranges of the voice. A voice with a single zone
leaves them fully open and puts the mapping into the voice; a multisample voice, of which the corpus
has 91 with up to 33 zones each, puts the mapping into the zones instead.

Velocity layers are built with the zone windows, not with the voice window: the voice velocity
window is fully open in all 18670 voices of the corpus, while the zones of the electric piano
libraries split the velocity range into three or four layers such as 0..65, 66..115 and 116..127.

`Zhdr` is:

| Offset | Size | Content                                                            |
|--------|------|--------------------------------------------------------------------|
| 0      | 4    | Version, 2                                                         |
| 4      | 2    | Index of the sample, matching an `E5SL` entry                      |
| 6      | 4    | Zero                                                               |
| 10     | 1    | Original key of the sample as a MIDI note number                   |
| 11     | 5    | Zero                                                               |
| 16     | 8    | `0xFFFFFFFF` twice, the loop override, unused in the factory banks |
| 24     | 4    | Zero                                                               |
