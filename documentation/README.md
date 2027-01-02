---
title: The ConvertWithMoss Manual
author: 
    - Jürgen Moßgraber
header-includes:
    - \usepackage{fancyhdr}
    - \pagestyle{fancy}
geometry: margin=2.5cm
papersize: a4paper
date: \today
...

<div style="page-break-after: always; visibility: hidden"> 
\pagebreak 
</div>

# Introduction & Installation

This tool converts multisamples in a [specific source format to a different destination format](README-FORMATS.md#). Furthermore, it can create multisample files from plain sample files like AIFF and WAV.

It also converts DAW projects between Cockos Reaper, Bitwig Studio, the 1010music Bento and blackbox, the Akai MPC 3 and the open DAWproject format, see the chapter [Converting projects](#converting-projects).

Additionally, the conversion process reads and writes metadata (name, category, creator, description and keywords) as well as envelopes and filter settings, if supported by the format. If the source format does not support metadata a guessing algorithm is applied based on the samples names.

Details about the specific converted parameters can be found in a [spreadsheet][1].

## Reporting bugs and asking questions

If you run into an error or you are stuck somewhere, feel free to get in touch. But make sure that you have read this manual and also have a look at the tutorial videos on my Youtube channel. To report bugs and/or ask questions write either to the ConvertWithMoss thread on KVR or create an issue in the ConvertWithMoss GitHub projects. All links can be found on the ConvertWithMoss [Download][2] page.

## Installation

[Download][2] and run the matching installer for your operating system.
After that you can start the application ConvertWithMoss.

### macOS issues

Since the build depends on the GitHub build infrastructure, you need a recent macOS version.
This is currently macOS 13 for Intel and macOS 14 for ARM based Macs. It might work down to macOS 11 but I cannot test that.

After installation macos will complain about different things when you try to run the application, which vary depending on your macOS version:

1. The application is unsafe to run since it is downloaded from the internet.
2. The application is unsafe to run since it is not signed by Apple.
3. The application files are corrupted.

To fix this, do the following:

* Run the application again and click away the error.
* Open the system settings and go to *Privacy & Security Settings*.
* Scroll to the very end, there should now be a message saying something like 'publisher of ConvertWithMoss could not be identified'.
* Click on the allow anyway button
* When you start ConvertWithMoss again you need to confirm again that you want to run the application.

If this did not work for any reason, try this:

Open the Terminal app and enter the application folder:

```sh
cd /Applications/ConvertWithMoss.app
```

Then remove the evil flag (Requires your administrator password):

```sh
sudo xattr -rc .
```

Since this seems not to work for everybody, there is another solution:

Temporarily, disable the Gatekeeper with

```sh
sudo spctl --master-disable
```

Open the application (should work now). Close it and enable Gatekeeper again to feel safe...

```sh
sudo spctl --master-enable
```

The application should now run also with Gatekeeper enabled.

Finally, have fun.

## Build from sources

Ensure to have the required `JDK` and latest `Maven` software installed and set the `JAVA_HOME` environment variable to specify which Java version to use; the minimum required version is `25`. Then use `mvn install` command to start the build.

See also the various build scripts in this directory as references on how to build the documentation and/or the application source files.

For Linux (BSD not tested) there is also a `Makefile` for build and install with the usual `make` and `make install` commands.

# Usage via the user interface

The buttons *Multi-Samples* and *Projects* in the middle of the right column switch between the two kinds of conversions. Each one has its own source, destination and formats, so nothing is lost if you switch between them. The last used one is selected again when the application is started. This chapter describes the conversion of multi-samples, see the chapter [Converting projects](#converting-projects) for the projects.

1. Select the source format on the left.
2. Now the source file(s) need to be selected. There are 2 conversion modes: 1) Convert several source files (batch mode) or 2) one single source file. Select either "Folder" for batch mode or "File" for single file conversion with the choice box in front of the source text field.
3. Select the source folder/file with the *Select* button (or type/copy it into the text field). In the default batch mode, the files can also be located in sub-folders.
   * In single file mode, *Select* opens a file dialog whose filter box lists every source format with its file endings, the current one preselected. Afterwards the source format is set from the picked file: a filter which you switched in the dialog wins, otherwise the file ending decides. If several formats use the same ending, e.g. for a disk image, the format *All* is selected, which identifies the file by its content. If *All* is already selected, it is not changed.
   * Each mode keeps a path history of its own, which is exchanged along with the entered path when you use the toggle. You can also simply type the path of a file into the field, which converts that file alone whatever the toggle says.
   * While typing a path, the rest of the name of the first matching folder is shown dimmed behind the cursor; *Cursor Right* takes it over. If the path already ends with a complete folder, *Cursor Right* appends its first sub-folder. *Cursor Up/Down* replace the last part of the path with the previous/next folder of its parent folder. In single file mode, files are offered as well. The same works for the destination folder. The path history is still available in the drop-down list (click the arrow or press *Alt+Down*).
4. Select the destination format on the right.
5. Select the output folder where you want to create the multisamples. You can add a non-existing folder to the name, which then is automatically created. E.g. you could select the Desktop and then add a folder *Conversions*.
6. Choose the type of the created output format: either single presets, a preset library which contains all found source files, a performance which contains several presets with settings or finally a library of performances. Only some destination formats support libraries and performances, all others are greyed out.
7. Press the *Convert* button to start the conversion. The progress is shown with notification messages in the log area, which you should check for potential errors like defect source files, skipped folder, etc. This log is also written to a file in the output folder.

Alternatively, press *Analyse* to analyse all potential source files but do not to write any file(s). Use this to quickly check for errors before finally running the slower conversion process. If the option *Log analysis details* is enabled, the run additionally logs for every found multi-sample what it contains (see the Options section below).

## Picking specific source presets (Contents...)

Every source format has a *Contents...* button. It reads the source without writing anything and shows all presets it found as a tree of their folders, of their file - if the file contains more than the one preset - and of the containers inside of that file (e.g. image, bank, preset). Each entry shows its number of zones, its key range and its category, which is useful to explore a bank or a preset folder you do not know yet. A preset which shares its name with another one in the same folder additionally shows the index which addresses it inside its file (e.g. *#12*), since library CD-ROMs do re-use a name for a variant of a preset; it is the same index the exported list writes. Tick the presets you want and only those are converted; the number of them is shown below the source path and *Clear* discards the selection again.

This works for a format where one file simply is one preset as well, e.g. a folder of Elektron Tonverk or Synthstrom Deluge presets. The tree then lists the presets themselves - under the folder they are in and with the name which is stored inside of the file, which is not necessarily the name of that file. The name of the file is added to a preset which is named differently. Only the files of the ticked presets are read again by the conversion, so narrowing a large folder down also makes the conversion much quicker.

*Export List...* writes the list itself - not the presets - to a CSV or JSON file, which is handy to keep an inventory of a disk image, a bank or a preset folder or to work with it in a spreadsheet or a script. Every listed preset becomes one line (CSV) or one object (JSON) with its name, category, number of zones, key range as note names and as MIDI note numbers, its folder, file and containers, its index inside of the file and whether it is ticked. The file format follows the ending you pick in the file dialog and a search filter applies to the export as well, so a filtered list writes only the presets which are shown.

*Import List...* reads such a list back in and ticks exactly the presets which it selects, which is the other half of picking the presets to convert in another application: export the list, open it in a spreadsheet, tick what should go onto your sampler, save it as CSV again and import it. A row selects its preset when its *Selected* field says so - `true`, `x`, `1` and `yes` all count, in any capitalisation - and if the list has no *Selected* field at all, every row of it selects its preset, so simply deleting the rows you do not want works as well. Presets which the list does not mention are not ticked. A row is matched by its file and the index inside of it, so presets of the same name in different banks stay apart and a library which has moved to another folder is still recognized by its file name; a row which has only a name selects every preset of that name. Semicolon separated files - as a spreadsheet writes them in some countries - are read as well, and rows which match nothing are reported instead of stopping the import.

Highlighting a preset and pressing *Play* - or double-clicking it - plays one note of it. The note is rendered from the preset as it was read, with its amplitude and filter envelopes, its filter and its LFOs applied, so you hear what the conversion produces and can pick the presets by ear instead of by name. The preset is read from its file again for this, which takes about a tenth of a second even inside a large disk image. Pressing *Play* again stops the note, as does closing the dialog.

## Processing

Clicking the *Process* button open a dialog to configure processing options which will be executed for each sample during the conversion process.

* **Enable**: Use this to activate or deactivate all processing features below.
* **Normalize**: Normalizes all samples. The algorithm normalizes across all samples of a multi-sample and not each sample individually.
* **Make Mono**: Combines all stereo (incl. mono-split) samples to mono samples.
* **Trim sample start/end**: If there is an unused area of the sample before the start or after the end, it will be removed.
* **Maximum number of samples**: Reduces the number of samples in a multi-sample to this number (clear the field to ignore). The algorithm tries to keep the distribution of samples over thes key- and velocity range.
* **Reduce bit-depth**: If the source sample has a higher bit-depth, it will be reduced to this setting.
* **Reduce sample frequency**: Reduces the sample frequency of all samples to the given value. If the sample frequency is smaller than the selected value the sample is not modified. A loop stays as seamless as it is in the source: it is converted as the repeating audio it is and stretched to a whole number of frames, which changes its pitch by less than a quarter of a cent (for a loop of 4096 frames or more). The same applies when a destination format converts the sample frequency itself. The conversion overshoots at steep edges, e.g. of square waves, therefore a sample which peaks close to full scale would clip: it is lowered to fit and its zone plays it louder by the same amount.
* **Always re-sample**: Does as well up-sampling to the set sample frequency and bit depth, if enabled.
* **Snap loops which click**: Moves the start and end of forward loops which click at the loop point, which some sample libraries have (e.g. auto-sampled instruments whose loop was not designed to be click-free). The wrap of every loop is measured first and a loop which already wraps cleanly is left untouched, as well as a loop with a cross-fade and a single-cycle loop - moving the boundaries of a clean loop can only break it. For a loop which clicks, a nearby zero-crossing and the position where the waveform continues best are tried, and the one with the smaller click is taken if it reduces the click clearly. A position which jumps at the loop point is not taken for a loop which does not jump there, even if the curve of the waveform is smoother: e.g. a loop whose last frame repeats its first frame bends a little at the loop point, while the nearest zero-crossings of a pulse wave can be half of its level apart. The log counts the loops which were moved - a moved loop clicks less, but not necessarily not at all; the note about clicking loops (see *Warn about loop clicks* in the Options section below) names the loops which still click. Enabled with `-Zs` on the command line.
* **Cross-fade loops**: Sets all loop cross-fades (if supported by the destination format) to this percentage value, or only those of the loops which still click, see below. For a destination whose sound engine cannot cross-fade at playback (e.g. Roland ZEN-Core), the cross-fade is instead baked into the written sample audio; a loop that already wraps cleanly is left untouched.
* **Only loops which still click**: Sets the loop cross-fade above only on forward loops which still click at the loop point after *Snap loops which click* - the loops which the note about clicking loops reports - and leaves all other loops as they are, including their own cross-fades: a loop which snapping fixed gets no cross-fade. Without snapping, the cross-fade is set on all loops which click. A loop counts as clicking when the jump at its loop point is large compared with the movement of the waveform around it and the loop point also breaks the curve of the waveform - the measure with which *Snap loops which click* decides which loops to move - so a loop which wraps seamlessly through a steep part of the waveform, e.g. at the edge of a saw wave, is neither reported nor cross-faded. A loop which has a cross-fade of its own is never reported, since that cross-fade already smooths the wrap. The percentage is the maximum: a cross-fade blends the end of the loop with the audio in front of the loop start, therefore it is limited to the audio which is there; a loop which starts at the very beginning of its sample cannot get one, and the note about clicking loops names such loops. The option is available when a cross-fade above 0% is selected. Enabled with `-Zlc` together with `-Zl` on the command line.
* **Alternating to forward loops**: Converts alternating loops (also called ping-pong or bidirectional) to forward loops which sound the same. Many destination formats only support forward loops (e.g. SoundFont 2 or the Sequential Prophet X) and would play an alternating loop only in forward direction. The backwards played part of the loop is added to the sample, which makes it longer. The audio behind the loop is removed, except if the loop is only played until the key is released. The conversion is applied to all alternating loops, therefore only enable it if the destination does not support them. The loops of zones which are played in reverse or which have several loops are not converted, which is logged. Set with `-Zu` on the command line.
* **Transpose (semitones)**: Transposes playback by the given number of semitones (-24 to 24) by moving the root notes of all samples. The key ranges are not changed, so each key still plays the same sample - only higher or lower. Useful for libraries whose presets are mapped an octave off (some commercial SoundFonts carry root keys one octave above the samples' true pitch and therefore sound an octave lower than played). Set with `-Zp` on the command line.
* **Transpose: Auto**: Instead of a fixed number of semitones, the pitch of the samples of each multi-sample is measured and its root notes are moved onto the nearest semitone of it, so that every preset of a library plays at the pitch of the keys - a preset which sounds two octaves up and one which is in tune are each corrected by what they need. The pitch of a sample is the highest fundamental whose harmonics hold most of the power of its spectrum - except for a chord of two or three notes, e.g. a fifth or a dyad of a synthesizer, which is measured at its root note instead of at the common fundamental of its notes, which lies an octave or more below them and does not sound; a chord whose root cannot be told is not measured. A chord of more notes, e.g. of a choir, is measured like a single note at the common fundamental. The pitch is measured in the loop of a sample - or in its loudest part after the attack if the loop has no clear pitch - in up to twelve zones spread over the multi-sample; a multi-sample is only transposed if at least three of them could be measured and at least 80% of them agree, so drums, sound effects and phrase kits whose zones are each rooted differently are left alone. A multi-sample of only one or two zones - typically one recording stretched across the keyboard - is only transposed if all of them could be measured and they sound a whole number of octaves away from their root keys: a root key set in another octave than the one of the recording is the common case, while a chord or an inharmonic sound can measure as any other interval. Only the root notes are moved: the audio, the key ranges and the tuning of the zones stay as they are. Enabled with `-Zpa` on the command line, where it overrides `-Zp`. Whether a transposition is wanted is a decision and not a defect: an instrument is often played one or two octaves away from the key - a bass patch, an oscillator at another footage, an operator at the frequency ratio of one half or two - and the measurement cannot tell that apart from a mapping which is simply wrong. The option is therefore meant for the presets which need it rather than for a whole library at once, where it would move the bass patches as well. If the option *Warn about sample pitch* is enabled (see the Options section below), the note about the pitch of the samples is logged without the transposition, so a conversion (or an analysis) which is run without it already reports which presets sound away from their keys ('Note: the samples of ... sound +23.8 semitones from their root keys'); those can then be converted again with the option. Every multi-sample which the option transposes is logged with the number of semitones it was moved by, so what it did can be checked afterwards. A multi-sample which the measurement leaves without a result is not transposed at all - if such a preset does sound away from its keys, use the fixed transposition above.

## Options

* **Create folder structure**: If enabled, sub-folders from the source folder are created as well in the output folder. For example, if I select my whole "Sounds" folder, there are sub-folders like `Sounds/07 Synth/Lead/01W Emerson'70 Samples`. In that case the output folder would contain e.g. `07 Synth/Lead/01W Emerson'70.multisample` if Bitwig multisample is selected as the destination format. A folder which a format treats as one file, e.g. the dsbundle of DecentSampler, is not reproduced: its presets go into the folder which contains it, like the presets of a library file.
* **Sort files into category folders**: If enabled, a folder is created for each category in the output folder and the files are stored in the one of their category, e.g. `Piano/Grand Piano.multisample`. If *Create folder structure* is enabled as well, the sub-folders are created inside of the category folders. Files without a category are stored in the folder `Unknown`. This works with all source formats but has no effect on libraries and projects.
* **Add new files**: Starts the conversion even if the output folder is not empty. Duplicates will get unique names by adding numbers.
* **Dark Mode**: Toggles the user interface between a light and dark layout.

### Log

* **Log analysis details**: If enabled, the *Analyse* run logs for every found multi-sample what it contains: the mapping of its zones (key/velocity ranges, root note, sample rate, bit resolution, channels, length), loops with their cross-fades, envelopes, LFOs and the filter with its modulators. Only attributes which a source actually uses are logged, so searching the log finds the sources which use a specific feature - e.g. all presets of a library with a filter envelope or a loop cross-fade. The details describe the source as it was read, before any processing is applied. On the command line use `-ad` instead of `-a`. The attribute names are deliberately not translated, so search patterns do not depend on the language of the user interface.
* **Warn about sample pitch**: If enabled, the pitch of the samples of every multi-sample is measured and a note is logged if they sound away from the root keys they are mapped to ('Note: the samples of ... sound +23.8 semitones from their root keys'), e.g. an octave because the instrument was transposed when it was recorded. Nothing is changed, see *Transpose: Auto* above for correcting it. Measuring the pitch takes time, therefore the option is off by default. The *Transpose: Auto* processing option measures the pitch independently of this option. On the command line use `-cp`.
* **Warn about loop clicks**: If enabled, the loops of every multi-sample are measured and a note is logged if they wrap with an audible step ('Note: 1 of the 14 loops of ... wrap with an audible step, the largest is 25% of the sample level'). The step is measured on the audio after the processing. Nothing is changed, see *Snap loops which click* and *Only loops which still click* above for removing such clicks. Measuring the loops takes time, therefore the option is off by default. The processing options measure the loops independently of this option. On the command line use `-cl`.

[1]: https://github.com/git-moss/ConvertWithMoss/blob/main/documentation/SupportedFeaturesSampleFormats.fods
[2]: https://mossgrabers.de/Software/ConvertWithMoss/ConvertWithMoss.html

# Converting projects

Press the button *Projects* in the middle of the right column to convert DAW projects. The available formats and their options are described in the chapter [Supported Project Formats](README-PROJECT-FORMATS.md).

1. Select the source format on the left. Choosing the same source and destination format is possible and might be helpful to check which information is converted and what is lost.
2. Select what to convert with the choice box in front of the source text field: *File* converts one single project, *Folder* converts all projects of the source format which are found in a folder and its sub-folders.
3. Select the source file or folder with the *Select* button (or type/copy it into the text field). The path completion and the path history work as described for the multi-samples.
4. Select the destination format on the right.
5. Select the output folder where you want to create the project(s). A folder which does not exist is created.
6. Press the *Convert* button to start the conversion. The progress is shown with notification messages in the log area. All parts of a project which cannot be converted are listed there. This log is also written to a file in the output folder.

Press *Analyse* to only read the projects without writing them. Use this to check for errors and for parts of the source project which are not supported. Restrictions of the destination format are only reported by the conversion.

The *Process* button is not available for projects.

## Converting several projects

The projects are converted in alphabetical order. If there is an error in one of them, it is logged and the next one is converted. The number of converted projects and a list of the failed ones is shown at the end. If the output folder is located inside of the source folder, it is not searched for projects.

If some of the projects already exist in the output folder, you are asked once if all of them should be overwritten. A project is never overwritten with its own conversion, a number is added to the name instead.

Two of the options are used for projects as well:

* **Create folder structure**: If enabled, the sub-folders of the source folder are created in the output folder too. Otherwise, all projects are created directly in the output folder and a number is added to equal names, e.g. `Song (2)`.
* **Add new files**: If enabled, projects which already exist in the output folder are skipped. This has no effect on the conversion of a single file.

# Usage via the command line interface (CLI)

Locate the ConvertWithMoss executable on your system. On **Windows** use the application ConvertWithMossCLI.exe which is in the same folder as ConvertWithMoss.exe.
Open a console window. As soon as you add attributes after the application it will run in CLI mode instead of opening the ConvertWithMoss application window.

First display all of the available attributes by typing:

```./ConvertWithMoss -h```

The following output is displayed (the processing parameters are omitted):

```
Usage: ConvertWithMoss [-afhPV] [-ad] [-cf] [-cl] [-cp] -d=DESTINATION [-l=LIBRARY]
                       -s=SOURCE [-t=TYPE] [-p[=KEY=VALUE...]]...
                       SOURCE... DESTINATION_FOLDER
      SOURCE... DESTINATION_FOLDER
                           The source folder to process or, instead, one or
                             more source files to convert only these (e.g. by
                             using a wildcard), followed by the destination
                             folder to write to.
  -a, --analyze            If present, only analyzes the potential source files.
      -ad, --analyze-details
                           Like --analyze, but additionally logs for every found
                             multi-sample what it contains: the mapping of its
                             zones, the sample format, loops, envelopes, LFOs
                             and the filter. Only attributes which a source
                             actually uses are logged, so searching the output
                             finds the source files which use a specific
                             feature.
      -cf, --category-folders
                           If present, the created files are sorted into folders
                             which are named by their category, e.g. 'Piano'.
                             The folder structure is recreated in these folders,
                             combine it with -f to prevent it. Libraries are not
                             affected.
      -cl, --check-loops   If present, the loops are measured and a note is
                             logged for every multi-sample with loops which
                             wrap with an audible step.
      -cp, --check-pitch   If present, the pitch of the samples is measured and
                             a note is logged for every multi-sample whose
                             samples sound away from their root keys.
  -d, --destination=DESTINATION
                           The destination format.
  -f, --flat               If present, the folder structure is not recreated in
                             the output folder.
  -h, --help               Show this help message and exit.
  -l, --library=LIBRARY    Name for the library. Set to create a library.
  -p=[KEY=VALUE...]        Key-value pairs in the form -pkey1=value1,
                             key2=value2,...
  -P, --machine-progress   If present, the progress of the conversion is
                             additionally written to the error output in a
                             machine-readable form ('CWM_PROGRESS pct=<0..100>
                             phase=<token> detail=<text>'), which allows a
                             hosting application to display it. Can also be
                             requested by setting the environment variable
                             CWM_MACHINE_PROGRESS to 1.
  -s, --source=SOURCE      The source format.
  -t, --type=TYPE          Set to either 'preset' (the default if absent),
                             'performance' or 'project' (without the quotes).
                             Use 'project' to convert DAW projects, which have
                             their own source and destination formats.
  -V, --version            Print version information and exit.
```

The parameters should be easy to understand since they are identical to what you can do with the user interface.
Here is an example for a conversion from Kontakt NKI files to 1010music format:

```./ConvertWithMoss -s nki -d 1010music D:\MySampler\Kontakt C:\ConversionOutput```

If you do not want to convert all files of a folder, give the files to convert instead of the folder, which is most useful with a wildcard. This converts only the two named programs and only the EXS files which start with 'Piano':

```./ConvertWithMoss -s exs24 -d 1010music "My Rhodes.exs" "My Wurli.exs" C:\ConversionOutput```

```./ConvertWithMoss -s exs24 -d 1010music D:\MySampler\Piano*.exs C:\ConversionOutput```

Note that sub-folders are not searched in this case, since the given files already state exactly what to convert. Each of the files is converted on its own, exactly like it would be as part of a full folder conversion.

To get a list of the available detectors simply set a non-existing one like this (same for the creators):

```./ConvertWithMoss -s whatever -d 1010music D:\MySampler\Kontakt C:\ConversionOutput```

All configuration settings for the detector and the creator are available as well. These settings are can be applied with the -p attribute and then adding a list of key/value pairs. To get a list of the available settings for the selected detector and creator simply add an illegel one like this:

```./ConvertWithMoss -s nki -d 1010music -pKey=Value D:\MySampler\Kontakt C:\ConversionOutput```

You will get the following output:

```
Unknown parameter: 'key'.
Accepted source parameters: [NkiPreferFolderName, NkiDefaultCreator, NkiCreators]
Accepted destination parameters: [1010musicWriteBroadcastAudioChunk, 1010musicWriteInstrumentChunk, 1010musicWriteSampleChunk, 1010musicRemoveJunkChunk, 1010musicInterpolationQuality, 1010musicResampleTo2448, 1010musicTrimStartToEnd]
```

The names of the parameters should be easy to match when looking at the ConvertWithMoss user interface. Checkboxes are boolean value which can be set with 0 and 1, for example:

```./ConvertWithMoss -s nki -d 1010music -p1010musicResampleTo2448=1 D:\MySampler\Kontakt C:\ConversionOutput```

Multiple settings are concatenated by using a comma:

```./ConvertWithMoss -s nki -d 1010music -pNkiDefaultCreator="Klaus Meier",1010musicResampleTo2448=1 D:\MySampler\Kontakt C:\ConversionOutput```

Finally, an example for creating a library of performances:

```./ConvertWithMoss -s nki -d ysfc -l Pads -t performance D:\MySampler\Kontakt C:\ConversionOutput```

A destination format which cannot hold what was asked for - a library of several presets, or performances at all - is reported as an error and nothing is converted. The user interface only offers the output types which the chosen destination supports; the command line accepts '-l' and '-t performance' for every destination, so they are checked before the detection starts.

Additionally, there are several parameters for processing the samples as well. They use 2 letters and always start with a 'Z'. Note that processing needs to be enabled by adding '-Ze'.

## Projects

Add `-t project` to convert DAW projects. The source and destination formats are `bento`, `bitwig`, `blackbox`, `dawproject`, `mpc` and `reaper`. The source can be a folder, which is searched including its sub-folders, or one or more project files:

```./ConvertWithMoss -s bento -d reaper -t project D:\Bento\Projects C:\ConversionOutput```

```./ConvertWithMoss -s reaper -d dawproject -t project -pDawProjectReplaceArrangement=1 "My Song.rpp" C:\ConversionOutput```

The following settings can be applied with the -p attribute:

* `ReaperDoNotCompressAudioFiles` (source): Set to 1 to not add the audio files to the DAWproject file.
* `DawProjectReplaceArrangement` (destination): Set to 1 to create the arrangement from the clips of the Clip Launcher.
* `DawProjectUseBuiltinDevices` / `BitwigUseBuiltinDevices` (destination): Set to 1 to convert ReaEQ, ReaComp, ReaGate and ReaLimit to built-in devices.
* `ReaperClipsSource`, `BentoClipsSource`, `BlackboxClipsSource` (destination): Set to `arrangement` (the default) or `scenes` to select from what the project is created.

The options `-a`, `-f` and `-P` can be used for projects as well. All options for the samples (`-l`, `-ad`, `-cf`, `-cp`, `-cl` and the processing parameters which start with a 'Z') are reported as an error.

An existing project is never overwritten since there is nobody who can confirm it. A number is added to the name of the new project instead.

## Exit codes

The application returns one of the following exit codes, which can be checked in a script:

* **0**: There was no error. This is also the case if nothing was found which could be converted.
* **1**: At least one file could not be read or converted. All others are converted nevertheless. See the log messages for the reason.
* **2**: There is something wrong with the arguments, e.g. an unknown format or a source which does not exist. Nothing was converted.

## Machine-readable progress

The output of a conversion is written for a human: the progress of a file is a row of dots. An application which runs ConvertWithMoss as a child process - e.g. to offer the conversion from inside of its own user interface - cannot derive a percentage from those dots. Adding '-P' therefore additionally writes the progress to the **error output** in a form which is easy to parse. The normal output is not changed by this, so both can be used at the same time. If the hosting application cannot add options to the command line, the environment variable `CWM_MACHINE_PROGRESS` can be set to '1' or 'true' instead, which has the same effect.

Each event is one line which is terminated with a line separator and flushed immediately:

```
CWM_PROGRESS pct=<0..100> phase=<token> detail=<text>
```

* **pct**: the percentage which is reached, 0 to 100.
* **phase**: one of `start` (the run begins), `convert` (a source file was started or finished), `sample` (a sample file of the current source file was loaded) and `done` (the run ended - if it was cancelled the percentage is the one which was reached and not 100).
* **detail**: the rest of the line, which may contain spaces since it is a file name or a path. It is reduced to printable ASCII characters, so that both processes do not need to agree on a character encoding; all other characters are replaced by a question mark.

Any line which is not understood should be ignored, which keeps the protocol open for further phases. Here is a shortened example of a conversion of two Kontakt instruments:

```
CWM_PROGRESS pct=0 phase=start detail=D:\MySampler\Kontakt
CWM_PROGRESS pct=0 phase=convert detail=Enigma.nki
CWM_PROGRESS pct=2 phase=sample detail=Kick_01.wav
CWM_PROGRESS pct=4 phase=sample detail=Snare_02.wav
CWM_PROGRESS pct=50 phase=convert detail=Enigma.nki
CWM_PROGRESS pct=50 phase=convert detail=Prophecy.nki
CWM_PROGRESS pct=52 phase=sample detail=Pad_C2.wav
CWM_PROGRESS pct=100 phase=convert detail=Prophecy.nki
CWM_PROGRESS pct=100 phase=done detail=
```

The percentage range is split into one slice per source file, which is why a finished file reports the start of the next one. How many samples a source file contains is only known once it was read, therefore the progress inside of a slice approaches the end of the slice with every loaded sample but only reaches it when the file is finished. This keeps a single large instrument - a Kontakt library often is one file with several hundred samples - moving instead of standing at the same percentage for minutes. Formats which do not read their samples from separate files, e.g. the disk images of the hardware samplers, only report the `convert` events.
