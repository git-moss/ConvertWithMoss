# Yamaha SU700 file and disk format

The SU700 is a loop and phrase sampler with a sequencer. A song has up to 40 tracks, each plays one
sample. Its hard disks use the file system of the A-series samplers (see *YAMAHA_ASERIES_FORMAT.md*) but
the files are different: there are no `FSFSDEV3SPLX` headers and no programs, samples or sample banks.
All numbers are big-endian. The offsets of files are hexadecimal, offsets in records are decimal. All
other numbers are decimal if they do not start with 0x.

See *Open points* at the end.

## Disks and files

| File | Floppy disk (FAT12) | Hard disk (SFS) | Content |
| ---- | ------------------- | --------------- | ------- |
| `SONGCONT.DAT` | root | folder of the volume | the 20 songs with the names of their samples |
| `*.SSQ` | root | sub-folder `SUSQ` | a song: settings, tracks, scenes, effects, events |
| `*.SSP` | root | sub-folder `SUSP` | a sample |

The names have 8 characters. On a hard disk they are padded with spaces before the ending
(`BEAT01  .SSQ`), on a floppy disk they are not (`BEAT01.SSQ`).

A hard disk has the same tag `YAMAHA_dev3` as the one of an A-series sampler. They can only be
distinguished by the content of the volumes.

Songs can be divided across several floppy disks. Such a disk contains a file `FDDIV_nn.DAT` (nn =
number of the disk), which is a stream of blocks with the song, the settings of the samples and their
audio. Its structure was not analysed.

## Songs (`SONGCONT.DAT`)

The file has always 7400 bytes: 20 songs with 370 bytes.

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 9 | name of the song = name of the SSQ file: 8 characters and a zero |
| 9 | 40 x 9 | names of the samples = names of the SSP files; not used if the first byte is 0 |
| 369 | 1 | 0 = song is not used, 1 = used |

The position of a sample is its track, in the same order as the tracks of the SSQ file:

| Sample | Track type | Default name (song 1) |
| ------ | ---------- | --------------------- |
| 0-7 | LOOP 1-8 | `S01LP01` - `S01LP08` |
| 8-23 | COMPOSED LOOP 1-16 | `S01CL01` - `S01CL16` |
| 24-39 | FREE 1-16 | `S01FR01` - `S01FR16` |

A song which is not used can still have a name. The file can also refer to samples which do not exist.

## Samples (`*.SSP`)

The file looks like an AIFF file (`FORM`, `AIFF`, chunks with an even size) but has no `SSND` chunk. The
audio is stored in one `APPL` chunk for each channel. A normal AIFF reader does not find any audio.

| Chunk | Content |
| ----- | ------- |
| `COMM` | as in AIFF: channels (1 or 2), frames, bits (8 or 16), sample rate (80-bit float) |
| `MARK` | as in AIFF: marker 1 is the start, marker 2 the end (inclusive); the names do not matter |
| `NAME` | name of the sample, 8 characters |
| `INST` | is written but ignored by the device |
| `APPL` | audio of one channel |

`APPL` chunk (offsets from the start of the chunk):

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 4 | `APPL` |
| 4 | 4 | size of the chunk |
| 8 | 4 | `SU7M` mono or left channel, `SU7R` right channel |
| 12 | 4 | size of the audio in bytes (N), rounded up to a multiple of 4 |
| 16 | 2 | number of padding bytes (P) |
| 18 | P | padding, the audio starts at a multiple of 512 in the file |
| 18 + P | N | audio |
| | | padding to a multiple of 512, can contain anything |

The audio is signed. Its order is swapped in groups of 4 bytes (A B C D):

* 16-bit: C D A B, i.e. two big-endian frames are exchanged.
* 8-bit: D C B A, i.e. four frames are in reversed order.

This is the content of the memory of the sound chip: it has words of 32 bit whose lower half (or lowest
byte) is the first frame. The last group must be swapped completely before the audio is cut to the
number of frames in `COMM`.

A file which the device has written has a size of channels x (512 + N rounded up to 512). The audio of
the left channel starts at 0x200, the one of the right channel at 0x400 + N rounded up to 512. A reader
should nevertheless walk through the chunks.

If the end is behind the last frame, the device sets it to frames - 5. This is also the default for an
imported sample. There is no loop in the file, looping is a matter of the track.

## Song (`*.SSQ`)

| Record | Content |
| ------ | ------- |
| `FLhd` | size of the file (4 bytes), then usually 6 bytes which are not needed |
| `MThd` | number of event tracks (4 bytes); this is **not** a MIDI file |
| `Comn` | size (4 bytes, 46), common settings |
| 40 x `Trkp` | size (4 bytes, 64), settings of a track |
| `Tgsn` | 8 scenes, no size |
| `Efsn` | size (4 bytes), effects of the 8 scenes |
| `Tr` | events of a track |

The firmware V1 writes 00 00 00 16 00 64 as the 6 bytes after the size. It also loads files without them
(`MThd` starts at 8) and files which start with `MThd`.

### Common settings (`Comn`, 46 bytes)

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 2 | tempo in 0.1 BPM (400-2999) |
| 2 | 1 | beats per measure (1-4) |
| 26 | 17 | MIDI controllers |

### Track (`Trkp`, 64 bytes)

Only the parameters which matter for a conversion:

| Offset | Size | Content |
| ------ | ---- | ------- |
| 0 | 1 | length of the loop in quarter notes (1-128) |
| 1 | 1 | tracking: 0 slice (LOOP) or normal (other types), 1 change the pitch with the tempo |
| 2 | 1 | filter type: 0 low-pass, 1 band-pass, 2 high-pass, 3 band-elimination |
| 3 | 1 | MIDI receive channel (0-15, 16 = off) |
| 4 | 2 | output: 0 stereo, 1-6 individual outputs, 7-9 pairs of them |
| 7 | 1 | MIDI note which is sent (60 = C3) |
| 10 | 9 | name of the sample; only the first 8 characters are reliable |
| 19 | 1 | 0 = notes overlap, 1 = a note stops the previous one |
| 22 | 1 | 0xFF no sample, 0 mono, 1 stereo |
| 23 | 1 | LFO wave: 0 saw down, 1 saw up, 2 triangle, 3 square |
| 24 | 4 | number of frames |
| 28 | 2 | sample rate |
| 30 | 1 | 0 = 16-bit, 0x80 = 8-bit |
| 31 | 1 | length of the sample in beats |
| 32, 36 | 4 | start and end in frames |
| 42 | 2 | original tempo of the sample in 0.1 BPM, can be 0 |

### Scenes (`Tgsn`)

There are 8 scenes. An unused one has only the 2 bytes 0xFF 0xFF. A used one has 882 bytes: 22 bytes for
each of the 40 tracks and 2 further ones (mute of the master and of the audio input).

| Offset | Default | Content |
| ------ | ------- | ------- |
| 0 | 100 | level |
| 1 | 0 | pitch (signed) |
| 2 | 64 | panning |
| 3, 4 | 0 (LOOP: 24), 45 | attack, release |
| 5-8 | | groove |
| 9 | 25 | LFO speed |
| 10, 11, 12 | 0 | LFO depth of amplitude, cutoff and pitch |
| 13, 14 | 64, 54 | high equalizer: gain, frequency |
| 15, 16 | 64, 12 | low equalizer: gain, frequency |
| 17, 18 | 127, 16 | cutoff, resonance |
| 19 | 0 | 1 = muted |
| 20 | | sample length (2 bytes, only LOOP tracks) |

All values without a sign have the range 0-127.

The bytes of the first track must not be mistaken for the mark of an unused scene: both start at the
same position, there is no header.

## Laws

they were not compared with a recording. All attenuations have steps of 6.02 / 16 = 0.376 dB.

* Level: attenuation = 40 * log10 (level / 127) dB, i.e. the amplitude is (level / 127)^2 (table at
  0x5D4). The default 100 is -4.1 dB, 0 is silence.
* Pitch: 20 cent for each step (value * 256 / 15 in units of 1/1024 octave), signed. If the tracking
  *change the pitch* is selected, the ratio of the tempo of the song to the one of the sample is added.
* Panning: attenuation of the left channel = table[panning], of the right one = table[127 - panning]
  (table at 0x694). The power is constant:

| Panning | 0 | 16 | 32 | 48 | 64 | 80 | 96 | 112 | 127 |
| ------- | - | -- | -- | -- | -- | -- | -- | --- | --- |
| Left (dB) | 0 | 0 | -0.8 | -1.5 | -3 | -5.3 | -8.7 | -14.7 | off |
| Right (dB) | off | -14.3 | -8.3 | -4.9 | -3 | -1.5 | -0.8 | 0 | 0 |

* Attack: the time from silence to the full level is 19.8 * 2 ^ ((value - 127) / 8) seconds, below 72 it
  is a bit shorter (see the table of the attack in *YAMAHA_EX5_FORMAT.md*): 24 is about 4 ms, 64 about
  80 ms, 96 1.35 s and 127 19.8 s.
* Release: the level falls by 60 dB in 118.5 * 2 ^ ((value - 128) / 8) seconds, linear in dB: 45 is 0.09
  s, 64 0.46 s, 96 7.4 s and 127 109 s. In the sequencer the length of a note contains the attack, then
  the level is kept and the release starts at the end of the note.
* Filter: both filters of the chip are used in series with the same values, i.e. the low-pass has 24 dB
  per octave. The coefficient is a = 0x3B8 + 8 * cutoff, 32 steps are one octave. The formulas for the
  frequency and the Q are the ones of the EX5 (see there) with p = resonance / 4 (integer). The dB
  values are the ones of one filter, the peak of both is twice as high; 16 is no resonance.

| Cutoff | 0 | 16 | 32 | 48 | 64 | 80 | 96 | 112 | 120 | 127 |
| ------ | - | -- | -- | -- | -- | -- | -- | --- | --- | --- |
| Hz | 378 | 536 | 756 | 1074 | 1514 | 2154 | 3047 | 4361 | 5293 | 5648 |

| Resonance | 0 | 16 | 32 | 48 | 64 | 80 | 96 | 112 | 127 |
| --------- | - | -- | -- | -- | -- | -- | -- | --- | --- |
| dB | -6 | -3.5 | 0 | 2.5 | 6 | 8.5 | 12 | 14.5 | 17 |
| Highest Hz | 4940 | 5648 | 5888 | 6129 | 6129 | 5888 | 5648 | 5175 | 4940 |

* The cutoff is limited depending on the resonance (last row, table at 0x654), for a high-pass always to
  4824 Hz. The default (127, 16) is therefore the most open position of the filter, there is no bypass.
  It should be converted as *no filter* if it is a low-pass with these values.
* LFO speed (table at 0x3AAC): 0.169 Hz * (value - 1) up to 64 (10.6 Hz), from 65 to 95 0.675 Hz for
  every second step (16.2 Hz at 81), from 96 on 0.675 Hz for each step, up to 42.6 Hz at 127. The
  default 25 is 4.05 Hz.
* LFO amplitude depth: lowers the level by up to 0.752 dB for each step. LFO pitch depth: +/- 9.375 cent
  for each step, i.e. up to about one octave. LFO cutoff depth: the unit was not found, the same chip in
  the A4000 lowers the cutoff by up to 43 cent for each step (measured).
* Equalizer: 2 shelving filters (tables at 0x22D4 high, 0x714 low). The gain has 32 steps (value / 4)
  from -12 to +12 dB, 64 is 0 dB. The frequency is an index, it is displayed as: 4 = 32, 36, 40, 45, 50,
  56, 63, 70, 80, 90, 100, 110, 125, 140, 160, 180, 200, 225, 250, 280, 315, 355, 400, 450, 28 = 500,
  560, 630, 700, 800, 900, 1.0k, 1.1k, 1.2k, 1.4k, 1.6k, 1.8k, 40 = 2.0k, 2.2k, 2.5k, 2.8k, 3.2k, 3.6k,
  4.0k, 4.5k, 5.0k, 5.6k, 6.3k, 7.0k, 8.0k, 9.0k, 10k, 11k, 12k, 14k, 58 = 16k. The low equalizer uses
  4-40, the high one 28-58.

## Conversion

*Su700Detector* reads folders, floppy disk images and the volumes of hard disk images, see
*README-FORMATS.md*. The SU700 has no key ranges, velocity layers or original keys, therefore each song
becomes a kit. Notes:

* Only the samples of the LOOP tracks are looped. A COMPOSED LOOP track repeats a phrase of notes and
  not its sample.
* The list of the songs contains the names of the samples. If a song is not in the list, the names in
  its tracks are used.
* If the pitch follows the tempo, the tuning is the ratio of the tempo of the song (`Comn` 0) to the one
  of the sample (`Trkp` 42).

## Open points

* Everything needs to be checked with real files, there is no example yet.
* Unit of the LFO cutoff depth.
* Do the values of the first scene match the ones which the device plays after loading a song?
* Is the end marker inclusive in all cases? The device calculates the length as end + 1 - start.
* Structure of `FDDIV_nn.DAT`.
* How a repeated LOOP track is played with the tracking *slice*: the slices are calculated by the device
  and are not stored.
