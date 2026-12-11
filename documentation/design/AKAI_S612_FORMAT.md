# Akai S612 Format Notes (QuickDisk `.qd`, SysEx `.s612`)

The S612 (1985) is Akai's first rack sampler: one sound in memory (12 bit, 32,256 samples), saved on
2.8" QuickDisks in the MD280 drive or sent as a SysEx dump. Two containers circulate:

* **QuickDisk images (`.qd`)** for HxC / FlashFloppy
* **SysEx dumps (`.s612`)**: the dump body prefixed with `"S612"`.

Both hold the same 32,256 samples. The S700 / X7000 load S612 disks as well (see
`AKAI_S700_X7000_FORMAT.md`; it also describes the `.qd` container, MFM decoding and the CRC).

## QuickDisk block (0xFC2A bytes, one sound per disk side)

Offsets from the first sync byte (the block is found like an S700 block, but does not contain the
text `"S700"` at 0x08):

| Offset | Content |
|---:|---|
| 0x00 | 7 sync bytes `0x16` |
| 0x07 | Marker `0xA5` |
| 0x08 | 32 parameter bytes (see below) |
| 0x28 | 0xFC00 bytes = 32,256 samples: u16 LE words, **12-bit offset binary in the top 12 bits**: `value = (word >> 4) - 2048` |
| 0xFC28 | CRC-16/ARC (LE) over 0x07 ... 0xFC27 |

## Parameters (32 bytes)

The same 32 bytes as in the SysEx dump. Words are little-endian. Checked against the 68 sounds of
the factory library (Grey, Blue, Red).

| Byte | Content | Range / notes |
|---:|---|---|
| 0-1 | Loop point (address) | |
| 2-3 | Splice segment = END - LOOP - 1 | Kept by the sampler |
| 4 | Replay mode | **1 = ALTERNATE, 2 = ONE SHOT, 3 = LOOPING** |
| 5 | Initial waveform readout: 0x08 (start before end), 0x28 (start behind end) | |
| 6 | 0x18 (loop before end), 0x38 (loop behind end) | |
| 7-9 | 0 | |
| 10-11 | Start point (address) | Multiple of 256 |
| 12-13 | First replay segment = END - START - 1 | |
| 14 | Unknown | 0, once 0xFF |
| 15 | Sample level | -8..7 (later S612 version, 0 in the library) |
| 16 | LFO rate | 4..19 (knob + 4), shown as 0..12 |
| 17 | LFO depth | 0..254, shown x 0.4 (0..100) |
| 18-19 | LFO delay | 4..1020, shown as 101 - 0.0985 x (1020 = no delay) |
| 20 | Filter | 0..63, shown as 63 - x (0 = open) |
| 21 | Decay time (after the key is released) | 0..254, shown x 0.4 (0..100) |
| 22 | **Fine tune** | signed 1/8 semi-tones, -16..16 |
| 23 | **Key transpose** | signed semi-tones, -24..36 |
| 24-25 | End point (address) | Multiple of 256, at most 0xFF00 |
| 26-27 | Splice segment again | Written like bytes 2-3, but the library often has other values in ALTERNATE mode - unknown |
| 28 | Velocity to filter | 0..7, shown as 7 - x (later version) |
| 29 | Filter key balance | -7..7 (later version) |
| 30 | Velocity to loudness | -8..7 (later version) |
| 31 | Loudness key balance | -8..7 (later version) |

* **Addresses:** the sample memory runs from address 0x8200 to 0x10000 (32,256 words), so the sample
  index = address - 0x8200. Start and end are set in steps of 256 within 0x8200..0xFF00.
* **End** is the position after the last sample which is played. The loop runs from LOOP to END: the
  sample before END is continued by the sample at LOOP. A loop point behind the end plays the sample
  once.
* **Fine tune:** in 1/8 semi-tone (12.5 cents). The firmware calculates the pitch as
  `(key - 24) * 8 + fine tune + pitch bend` in 1/8 semi-tones and looks up the period in a table of 96
  steps per octave. The fine tune knob adds -8..8 to the stored value, the sum is limited to -16..16.
* **Transpose:** set by pressing a key, transpose = key - 60. It is added to every received key; keys
  outside 36..96 are moved into the range by octaves.
* **Root key:** the S612 records with the period of the last played key, at most key 72, and plays
  with the same table. Therefore the sample has its recorded pitch on key 72 - transpose at 31,250 Hz
  (on a lower recording key it was sampled at a lower rate but plays the same way).
* **Filter, decay, LFO:** the firmware sends the raw values to the hardware, their units are not known.
  The X7000 converts them into S700 settings when it loads a disk of the S612 (see below).

## Loading on the X7000

The X7000 firmware (v1.2 and v1.6) converts the parameters into the settings of a S700 sample:

| S612 | S700 |
|---|---|
| Replay mode 1 / 2 / 3 | ALTERNATE / ONE SHOT / LOOPING |
| LFO rate r | LFO speed `min(99, (r * 8 - 13) * 2)` |
| LFO depth d | LFO depth `d / 2 - d / 8` |
| LFO delay d | LFO delay `max(0, 99 - d / 2)` |
| Filter f | FILTER `99 - f` |
| Decay d | RELEASE `d / 4` |
| Fine tune f | FINE `2 * f - 1` (1/16 semi-tones; a carry over +-16 changes the semi-tone) |
| - | RECBW 60 (15,698 Hz), RECNP 60 |

RECBW 60 on RECNP 60 is the same as 31,395 Hz on key 72; the -1/16 semi-tone of the fine tune
compensates most of the difference to 31,250 Hz. The X7000 is meant to subtract the transpose from
RECNP but stores the result to a wrong address (0x0013), therefore it ignores the transpose.

## SysEx dump (`.s612`)

| Offset | Content |
|---:|---|
| 0  | `"S612"` |
| 4  | Parameter block: 32 bytes, each sent as a 7-bit low / 1-bit high byte pair (64 bytes), followed by one odd byte |
| 69 | Wave memory: 32,256 words, each as a pair of 7-bit bytes (low 7 bits first, then the next 7 bits) |

* Parameter byte n = `(d[4 + 2n] & 0x7F) | (d[4 + 2n + 1] & 1) << 7`, the same 32 parameters as on
  the disk (see above).
* Word = `(d[i] & 0x7F) | (d[i+1] & 0x7F) << 7` = 14 bits holding the 12-bit offset-binary sample in
  the top bits; to signed 16 bit: `word * 4 - 32768`.
* SysEx messages: request first block `F0 47 <ch> 41 20 21 F7`, next block `F0 47 <ch> 42 20 21 F7`
  (the data blocks end with 0x21, 0x45 marks the end); request parameters `F0 47 <ch> 41 20 41 F7`;
  write block `F0 47 <ch> 40 20 21 <block> F7` (acknowledged with 0x4D), then
  `F0 47 <ch> 44 20 21 <data> F7`.

## Sample rate

The S612 samples at **31,250 Hz** (1 MHz / 32) on key 72, an octave per octave lower on lower keys
(e.g. about 16 kHz on key 60).

## Trimming

Only needed if the end point is invalid (e.g. a blank disk): the memory after the recording holds the
idle level of the recorder; trim trailing samples whose absolute value is below 16 (12 bit).