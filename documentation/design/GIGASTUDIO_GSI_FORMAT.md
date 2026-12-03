# GigaStudio Instrument Performance Format (GSI)

GigaStudio 3 introduced the *Instrument Performance* file (`*.gsi`). It stores
the instruments of one MIDI channel of the MIDI Mixer together with their mixer
settings. Its main use is the *stacked instrument*: up to 128 GIG instruments
which are layered on one MIDI channel, optionally limited to key ranges and
optionally switched by a key-switch or a MIDI controller. A GSI file contains
no samples, it only references instruments in GIG files.

Related file types (not analysed):

* `*.gsp` - GigaStudio 2/3 *Session Performance*: the complete setup of all
  ports and channels.
* `*.prf` - GigaSampler 1 session performance.

The format is not documented. This description is based on the analysis of 36
files of the 'Sonic Implants Symphonic Woodwinds' library (written in 2005) and
2 files of the 'SAM Solo Sessions GS3' promo content (written in 2004). Values
marked with *(?)* are guesses which could not be confirmed with the available
files.

All values are little-endian.

## Container

A GSI file is not a RIFF file but a Microsoft Compound File (OLE2, structured
storage, signature `D0 CF 11 E0 A1 B1 1A E1`). It contains 3 streams in the
root storage:

| Stream | Size | Content |
|---|---|---|
| `0` | 320 | header with the original path of the GSI file |
| `4000` | 136 | unknown |
| `100` | variable | the performance: stack, layers, instrument references |

### Stream '0'

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | size of the stream (320) |
| 4 | 2 | 7 *(?)* |
| 6 | 2 | 3 *(?)* (version?) |
| 8 | 312 | absolute path of the GSI file when it was saved, 0-terminated ASCII |

### Stream '4000'

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | 0x88 |
| 4 | 4 | 0x00 0xFF 0xFF 0xFF or 0 |
| 8 | 4 | 1 |
| 12 | 124 | 0 |

## Stream '100'

### Header

| Offset | Size | Content |
|---|---|---|
| 0 | 4 | 0x100 |
| 4 | 16 | creation date (Windows `SYSTEMTIME`: year, month, day of week, day, hour, minute, second, millisecond; 8 x u16) |
| 20 | 16 | 0 |
| 36 | 16 | modification date (`SYSTEMTIME`) |
| 52 | ... | performance record |

### Performance record (offset 0x34)

| Offset | Size | Content |
|---|---|---|
| 0x34 | 4 | size of the record without this field (up to the end of the stream) |
| 0x38 | 4 | record type/version: `05 03 00 00` (2005 files), `04 00 03 00` (2004 files) |
| 0x3C | 4 | number of instrument references (see below) |
| 0x40 | 4 | 1 *(?)* (number of stacks?) |
| 0x44 | 4 | size of the record (same value as at 0x34) |
| 0x50 | 256 | name of the stack, e.g. `Stacked Instrument - 0` |
| 0x164 | 4 | 1 *(?)* |

### Layer table (offset 0x188)

| Offset | Size | Content |
|---|---|---|
| 0x188 | 4 | size of the record without this field (up to the first instrument reference) |
| 0x18C | 4 | record type/version (as above) |
| 0x190 | 4 | number of layers (n) |
| 0x194 | 48 * n | layers |

Layer (48 bytes):

| Offset | Size | Content |
|---|---|---|
| 0 | 16 | GUID, identifies the loaded GIG file of the layer (equals the GUID of one of its instrument references) |
| 16 | 4 | 1 *(?)* (enabled?) |
| 20 | 4 | volume *(?)*, 0-127, default 127 |
| 24 | 4 | pan *(?)*, 0-127, default 64 (center) |
| 28 | 4 | 64 |
| 32 | 4 | 0 |
| 36 | 4 | 64 |
| 40 | 8 | 0 |

All layers of the Sonic Implants files use the defaults `1, 127, 64, 64, 0, 64,
0, 0`. The SAM 'Ensemble 1 Stage' file contains 3 layers with the values
106/81, 127/79 and 113/44 at offset 20/24, which fits a volume and stage
position (pan) for each instrument of an ensemble.

### Stack settings (2005 files only)

In the files of 2005, the layer table is followed by:

* 256 bytes: the name of the stack again.
* The stack settings block. Its offsets below are relative to the start of
  this block (`S = 0x194 + 48 * n + 0x100`).

| Offset | Size | Content |
|---|---|---|
| S + 0x00 | 4 | 0x00010EF8 (size?) |
| S + 0x04 | 4 | 0x2000 |
| S + 0x08 | 4 | marker `0xDEADF00D` |
| S + 0x1C | 12 | unknown, changes on every save (pointers or time stamps) |
| S + 0x2F, 0x3F, 0x4F | 1 | 2 *(?)* |
| S + 0x64 | 4 | instrument selector *(?)*: 2 in all files (key-switch); probably 0 = none (all layers play), 1 = MIDI controller |
| S + 0x6C | 4 | number of layers |
| S + 0x70 | 4 | number of layers |
| S + 0x7C | 1 | lowest key of the key-switch range |
| S + 0x7D | 1 | highest key of the key-switch range |
| S + 0x102 | 2 * 128 | key range of each layer: low key, high key; unused entries 0, 127 |
| S + 0x202 | 2 * 128 | velocity range of each layer *(?)*: low, high; always 0, 127 in the test files |

The key-switch range assigns its keys to the layers in their order: the lowest
key selects layer 0, the next key layer 1 and so on. The manual recommends one
key per layer, but the range can contain more keys than there are layers.
Examples (key names with C4 = 60, which matches the names of the files):

| File | Layers | Key-switch range | Layer key ranges |
|---|---|---|---|
| Stack-2 Oboes Leg-Stacc KS(C1) | Legato, Staccato | C1 - D1 | G3-G6, G3-G6 |
| Stack-2 Bassoons MXfade Leg-Stacc KS(C1) | Legato, Staccato | C1 - C#1 | G1-E5, G1-E5 |
| Stack-2 C Flutes Leg-Stacc KS(C1) | Legato, Staccato, Staccatissimo | C1 - D1 | G3-E7, G3-D7, G3-D7 |
| Stack-Contra Bassoon Leg-Stacc KS(C0) | Legato, Staccato | C0 - D0 | G0-C4, G0-C3 |
| Stack-2 Piccolos Leg-Stacc KS(C3) | Legato, Staccato, Staccatissimo | C3 - D3 | G4-E8, A4-E8, A4-E8 |
| Stack- Winds Effects Preview Instrument KS(C1) | 7 effect instruments | C1 - F#1 | C2-C#4, C2-G4, C2-C3, ... |

The referenced GIG instruments do not contain a key-switch dimension
themselves; the switching is done only by the stack.

The files of 2004 (SAM) do not contain the stack name and the settings block;
the instrument references follow directly after the layer table. These stacks
have no key-switch and no key ranges, all layers play together.

### Instrument references

The rest of the stream (directly after the end of the layer table record)
contains one record of 0x248 bytes for each instrument
which is loaded. GigaStudio always loads complete GIG files, therefore all
instruments of the referenced GIG files are listed, not only the ones which are
used by the stack. The number of records is stored at offset 0x3C.

| Offset | Size | Content |
|---|---|---|
| 0x000 | 260 | absolute path of the GIG file when the GSI was saved, 0-terminated ASCII |
| 0x104 | 260 | name of the instrument (`INAM` of the instrument in the GIG file) |
| 0x208 | 16 | GUID |
| 0x218 | 4 | index of the instrument in the GIG file (0-based) |
| 0x21C | 4 | 1 = this is the instrument which is played by the layer of this GIG file |
| 0x220 | 32 | 0 |
| 0x240 | 4 | program number *(?)*: equals the index for the instruments of the first GIG file and continues with an offset for the following files (e.g. 44, 46, 47) |
| 0x244 | 4 | 0 |

Assignment of instruments to layers:

1. The GUID of a layer equals the GUID of one of the instrument references.
   This identifies the GIG file (path) of the layer.
2. The instrument which is played is the one of this GIG file with the flag at
   0x21C set to 1. This is not necessarily the instrument with the same GUID:
   e.g. in 'Stack-2 Oboes MXfade Leg-Stacc KS(C1)' the GUID of layer 0 points
   to 'Oboes Legato Vibrato Dynamic R' (index 0) but the flag is set on
   'Oboes Leg Vib MW>XFade R' (index 3), which matches the name of the file.
3. If 2 layers use the same GIG file (e.g. Staccato and Staccatissimo of the
   flutes), each of them has its own flagged instrument.

### Resolving the GIG files

The paths are absolute paths of the computer on which the file was saved (e.g.
`G:\Sonic Implants Symphonic Collection\...\2 Oboes Legato.gig` or
`D:\1 Gigastudio\1 SAM Solo Sessions GIGA\GS3\SAM Tuba GS3 Promo 1 stage.gig`).
They do not match the installation of the user. In the Sonic Implants library
the GSI files are in a folder `Stacks` and the GIG files in sibling folders
(e.g. `..\2 Oboes\2 Oboes Legato.gig`). The file name might even be different:
the SAM GSI references `SAM Tuba GS3 Promo 1 stage.gig` while the delivered
file is called `SAM Solo Sessions GS3 Promo 1 Stage.gig`. A reader therefore
needs to search the GIG files by their name (case-insensitive) in the folder of
the GSI file and the folders around it and, if not found, by the instrument
names.

## Conversion options (not implemented)

* As a performance: each layer becomes one instrument limited to its key range;
  the key-switch is lost.
* As one multi-sample: each layer becomes one group (limited to its key range)
  which is selected by the key-switch key of the layer. This requires
  key-switch support in ConvertWithMoss.

## Sources

* GigaStudio 3 User Manual (Tutorial 2 'Creating & working with performances',
  'Stacking instruments').
* GigaStudio 4 Reference Manual and GVI Manual ('Stack Properties', 'Adding a
  keyswitch to an instrument stack').
