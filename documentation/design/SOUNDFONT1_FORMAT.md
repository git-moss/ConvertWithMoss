# SoundFont 1 Format Notes (`.sbk`)

SoundFont 1 is the format of the Creative Sound Blaster AWE32 (1994). SoundFont 2 is its successor;
the RIFF structure is nearly the same, but most generator amounts are register units of the EMU8000
chip and the sample headers are reduced to the addresses.

## Differences to SoundFont 2

* Same `RIFF` / `sfbk` container with the `INFO`, `sdta` and `pdta` lists; `INFO/ifil` has the major
  version **1** (`isng` = `EMU8000`, `irom` = `1MGM`, `iver` = 2.8 in the known files).
* `sdta` contains a **`snam`** chunk in front of `smpl`: the sample names, 20 bytes each (zero padded).
* `pdta/shdr` records are **16 bytes**: start, end, loop start and loop end (u32 each, in sample
  points; end and loop end point behind the last sample as in SoundFont 2). There is no name, sample
  rate, root key, pitch correction, link or type, and no terminal record. All samples are mono, 16 bit
  and **44.1 kHz**; sample n has the n-th name of `snam`.
* `phdr`, `pbag`, `pgen`, `inst`, `ibag` and `igen` have the SoundFont 2 layout, including the terminal
  records (`EOP`, `EOI`).
* `pmod` and `imod` contain only one terminal record of **6 bytes**: there are no modulators.

## ROM samples

The sample headers first list the samples in the ROM of the sound card (the AWE32 General MIDI set,
names starting with `*`), their addresses refer to the ROM. The first sample stored in the file starts
at address 0, it and all following samples are in `smpl` (packed with 40 zero points in between). The
ROM samples are not in the file, zones which use them can not be converted.

## Generators

The generator IDs are the ones of SoundFont 2 (0-58), with generator **55** (unused in SoundFont 2)
being the **pitch of the sample in cents**. The pitch of a zone:

* `cents = 55` (default 6000), plus `(58 - 60) * 100` if the overriding root key (58) is set: the
  sample pitch is the pitch which plays on key 60, the root key moves it.
* Root key = `floor((cents + 50) / 100)`, the remainder `root * 100 - cents` (-50..49) is added to the
  fine tuning.

E.g. 55 = 7050 with 58 = 48 gives 5850 cents: root key 59 with +50 cents (the sample measures a pitch
of 58.53). Coarse (51) and fine tune (52) are in semi-tones and cents as in SoundFont 2.

### Amount conversion (SoundFont 1 -> SoundFont 2)

| Generator | SoundFont 2 value |
|---|---|
| modLfoToPitch (5), vibLfoToPitch (6), modEnvToPitch (7) | `(1200 * v / 64 + 1) / 2` |
| initialFilterFc (8) | `v == 127 ? 14400 : 59 * v + 4366` |
| initialFilterQ (9) | `v * 3 / 2` |
| modLfoToFilterFc (10) | `1200 * 3 * v / 64` |
| modEnvToFilterFc (11) | `1200 * 6 * v / 64` |
| modLfoToVolume (13) | `120 * v / 64` |
| chorusEffectsSend (15), reverbEffectsSend (16) | `v * 1000 / 256` |
| pan (17) | `v * 1000 / 127 - 500` |
| delays, attacks, holds, decays, releases (21, 23, 25-28, 30, 33-36, 38) | milliseconds -> time-cents: `1200 * log2(max(v, 1) / 1000)` |
| freqModLFO (22) | `v <= 0 ? -725 : 1200 * log2(v) - 7925` |
| freqVibLFO (24) | `v <= 0 ? -15600 : 1200 * log2(v) - 7925` |
| sustainModEnv (29) | `v < 96 ? 1000 * (96 - v) / 96 : 0` |
| keynumToModEnvHold/Decay (31, 32), keynumToVolEnvHold/Decay (39, 40) | `v * 5.55` |
| sustainVolEnv (37) | `v < 96 ? (2000 - 21 * v) / 2 : 0` |
| initialAttenuation (48) | linear volume, 127 = full level: `-200 * log10(v / 127)` centibels (0 = muted) |
| scaleTuning (56) | `v ? 50 : 100` |
| all others | unchanged |

Generators which are not set default to the converted value of 0, which differs from SoundFont 2 for
freqModLFO (-725), freqVibLFO (-15600), sustainModEnv (1000) and sustainVolEnv (1000): an envelope
without sustain decays to silence.

Preset zones: the AWE32 driver uses a generator of a preset zone only if the instrument zone does
not set it (SoundFont 2 adds it). The known files have no preset generators except the instrument.
