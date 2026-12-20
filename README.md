# 404BOOM

404BOOM is an Android drum and percussion synthesizer and companion app for the **Roland SP-404MKII**. Generate playable 16-pad kits at 48 kHz, build your own banks from synthesized or imported sounds, and export them as WAV files or send them to the sampler over USB.

See [CHANGELOG.md](CHANGELOG.md) for the latest refactor, genre, reliability and USB changes.

## Android and Windows builds

[Android CI](https://github.com/DEDANCHE/404BOOM/actions/workflows/android-ci.yml) publishes a debug APK. [Windows Desktop Portable](https://github.com/DEDANCHE/404BOOM/actions/workflows/build-android-windows.yml) publishes a Windows x64 portable ZIP. Both use standard GitHub-hosted runners. Open a successful run and download the appropriate artifact. From an Android SDK checkout, run `bash ./gradlew :app:assembleDebug`. To build an MSI locally with JDK 21, CMake, MSVC and WiX 3, run `gradlew.bat :desktopApp:buildDesktopNativeAudio :desktopApp:packageMsi`.

The Windows app supports local kit ZIP and folder exports, active kit packs, and SP-404 SD sample import. For SD import, select a single project's `SMPL` directory if multiple projects contain the same bank. The TR‑Xs tab, including `.t8k` and `.t6k` import and SD ZIP export, is currently available only on Android. The native desktop mixer has an audible WASAPI path on Windows. The macOS and Linux render loops currently lack hardware output.

### Windows controls

- Press **Ctrl + ,** for Options. Use **Appearance** to pick a theme, or press **Ctrl + Tab** in the main window to cycle forward and **Ctrl + Shift + Tab** to cycle back. Tab and Shift + Tab move keyboard focus.
- Press **Ctrl + E** to choose WAV formats, mono or stereo, and a ZIP archive or folder. Select a bank from A to J, then choose **Export bank** to open the file picker. **Queue bank** adds the kit to the batch. A dot marks a queued bank.
- Use the arrow keys to select a pad. The inspector stays beside the grid in tall windows. In compact windows, use the inspector for Mutate and Reroll.

## Get started

1. Open `[ENG1]` or `[ENG2]` for an engine kit, or `[ENG3]` for a bank dedicated to a particular instrument. Choose a machine/genre where available.
2. Play the pads and collect sounds from different banks in `[PADS]` — split between **`[SP404MK2]`** (16-pad collector banks with `[+IMP WAV]`, `[BLEND]`, and `[SD PULL]`) and **`[TR-Xs]`** (Roland **TR-6S** 6-pad / **TR-8S** 11-pad `.t6k` / `.t8k` kit manager with drag-and-drop zones and native Oboe preview).
3. Save kits in the User Kit Vault, or use `[OPT]` → **EXPORT MODE** and then **EXPORT** to send a kit to the sampler or save it as files.
4. Open `[SEQ]` to record, generate (`[GEN]`), and edit patterns in `[PAT]` or mix the sounds in `[MIX]`. [Sequencer controls](#sequencer-seq)

## Engines and instrument banks

| Group | Tabs |
| --- | --- |
| `[ENG1]` | `[VA]` virtual analog drums (including hardware-calibrated `8X8` & `9X9` profiles and SHATTA on both machines), `[FM]` FM percussion, `[MDL]` modal resonators, `[ADD]` additive synthesis, `[808]` tuned sub-bass, `[CHP]` chiptune percussion |
| `[ENG2]` | `[PRC]` membrane percussion, `[LAT]` Latin percussion, `[AFR]` African percussion, `[ASI]` Asian percussion and gamelan, `[MLT]` physical-modeled idiophones (Marimba, Xylophone, Balafon, Celesta, Kalimba, Music Box, Vibraphone — grouped by instrument), `[OLD]` seven vintage machines rendered by synthesis |
| `[ENG3]` | Dedicated 16-pad instrument banks listed below |

| Bank | Pads |
| --- | --- |
| `[BD]` | 16 bass drums and kicks |
| `[SN]` | 16 snares |
| `[HH]` | 16 closed, open and pedal hi-hats |
| `[CB]` | 16 cowbells and bells |
| `[HC]` | 16 handclaps |

The five banks draw from the cross-engine `ANY` pool. `[CB]` includes synthesized cowbells, campanas and African bells. `[HC]` includes handclaps from `[VA]`, the TR-808/TR-909 models and `[OLD]`, alongside clap patches from the other synthesis engines.

### Genre selection

- `[VA]` TR-808/TR-909, `[808]`, `[FM]`, `[MDL]` and `[ADD]` use a curated active menu and matching `ANY` pool. Their genre profiles are still synthesis-specific and all existing saved enum/share values remain readable.
- `[PRC]`, `[LAT]`, `[AFR]` and `[ASI]` keep their **complete** genre lists. Their `ANY` pools include every concrete style.
- Each acoustic genre applies an explicit profile over the renderer inputs—decay, drive, tone/cutoff, resonance, cavity/barrel response, pitch behavior and genre-specific excitation—before a bounded per-roll variation is applied.
- `[MLT]` remains grouped by instrument, while `[CHP]`, `[OLD]` and `[ENG3]` keep their established catalogs.
- SHATTA is available where supported across electronic and acoustic engines; Bèlè and Gwo Ka remain available in the applicable `[PRC]`, `[LAT]`, `[AFR]`, `[VA]`, `[FM]`, `[MDL]`, `[ADD]` and `[808]` kits.

## Sequencer [SEQ]

Load sounds in `[PADS]`, then open `[SEQ]`. `[PAT]` stores up to 160 patterns across banks A–J. `[MIX]` controls the sounds those patterns trigger. `[GEN]` generates multi-bar patterns from your loaded sound banks, and external MIDI input (`SeqMidiInput`) maps channels 1–10 / notes 36–51 to banks A–J. A pattern slot and a sound address are independent. For example, pattern B02 can trigger sounds A03 and J16. Sound banks A–J use `[PADS]` banks B1–B10 by default. Any `[PADS]` bank can be assigned to an A–J sound bank.

Tap `A/F`, `B/G`, `C/H`, `D/I` or `E/J` to choose a bank. Tap the active pair again to switch to its other letter. Check the `PATTERNS` or `SOUNDS` label to see what the pads address. In the tables, `→` means tap the controls in order. In `[PAT]`, hold `SHIFT` while pressing the other control, or tap `SHIFT` briefly to engage it for one-handed use. For the two bank commands marked **hold**, keep the first button pressed while tapping `EXIT`. Use the `−` and `+` buttons beside a control to adjust it.

### Select and play patterns

Start from `[SEQ]` → `[PAT]` → `PATTERN SELECT`.

| Gesture | Result |
| --- | --- |
| Tap an occupied pattern pad | Start its loop. Tap a different pattern to queue it at the end of the current loop. |
| **Hold `SUB PAD`** and press an occupied pattern pad | Switch as soon as the new pattern's sounds are ready. A short tap on `SUB PAD` also arms the next pad for one-handed use. |
| Tap the playing pad again or tap `EXIT` | Stop playback. `PLAY` shows the current pattern and bar. `NEXT` marks a queued change and `PREPARE` marks a pattern being loaded from a stopped transport. |
| **Hold `VALUE`** and press a pad | Select the slot without launching it. A short tap on `VALUE` also arms the next pad for one-handed use. |
| `REMAIN` → occupied pad | Inspect the loop range, note count and sound banks without launching playback. `PATTERN SOUNDS` lists the loaded, on-disk, unreadable and missing pads by bank. `LOOP` limits the list to notes in the playback loop, while `FULL` includes notes anywhere in the pattern. Loading sounds and comparing banks use the selected scope. `AUDITION` opens the bank’s 16-pad grid. Tap a used, loaded pad to hear it with the current `[MIX]` settings without starting the pattern. Tap `LOAD` next to `ON DISK` for that row or `LOAD ALL` when several rows have sounds on disk. Both load only the pads used by the pattern. Tap a bank assignment to open `[MIX]` → `BANK MAP` and compare how many of the required pad positions each `[PADS]` bank fills. `BACK TO PAT` or Android Back returns to the same pattern. Tap `REMAIN` again to leave the inspection. |
| `SHIFT` → pad without a shortcut | Select the slot without launching it. |
| `REC` while a pattern plays | Arm real-time overdubbing on that pattern. `WAIT FOR REC` lasts until the loop restarts. |
| **Hold `SHIFT`** and press `REC` while a pattern plays | Enter TR‑REC on the playing pattern. A short tap on `SHIFT` also arms the gesture for one-handed use. |
| `SHIFT` → pad `09` | Toggle the metronome in `PATTERN SELECT`, real-time recording or TR‑REC. |
| `SHIFT` → pad `10` | Cycle the real-time count-in through `OFF`, `1MEAS`, `2MEAS` and `WAIT` in `PATTERN SELECT` or real-time recording. |
| `SHIFT` → pad `11` → tap `SUB PAD` in time → `EXIT` | Set the selected pattern's BPM. Use `VALUE` → pad first to choose the pattern without launching it. `EXIT` applies the displayed tempo. |

Android Back follows `EXIT` inside `[PAT]`. Switching between `[PAT]` and `[MIX]` keeps the loop running and preserves the editing view. Leaving `[SEQ]` stops its playback.

### Create and record a pattern

1. With playback stopped, tap `REC` and choose an empty pattern pad in an unlocked bank. This opens `RECORD SETTING`.
2. Use `REMAIN` to switch between `REAL-TIME` and `TR-REC`. Set the tempo, length and signature, then tap `REC` again to start. `EXIT` from standby cancels the setup and leaves the pad free.
3. During a take, `RECORD SETTING` opens the current recording controls. `EXIT` from those settings returns to the take. From the recording screen, the first `EXIT` saves the pattern and returns to the slots while the loop plays. The next `EXIT` stops playback.

| Recording setting | Control |
| --- | --- |
| BPM | `CTRL 1` · 40–200 BPM. Tap `SUB PAD` in time to set the BPM directly in `RECORD SETTING` or `PATTERN EDIT`. |
| Length and time signature | Before starting the take, `CTRL 2` sets 1–64 bars. `SHIFT` + `CTRL 2` sets 1/4–7/4. |
| Metronome | `SHIFT` + `CTRL 3` sets `METRO VOL` to 0–5. With `SHIFT` active, the settings also show `9 CLICK` and, in real-time mode, `10 COUNTIN`. |
| Real-time quantization | `VALUE · QTZ` selects `OFF`, `GRID 32`, `GRID 16.3`, `GRID 16`, `GRID 8.3`, `GRID 8`, `GRID 4.3`, `GRID 4`, `SHUFFLE 16` or `SHUFFLE 8`. `CTRL 3` adjusts `STRENGTH` (0–100%) for straight grids or `SHUFFLE` for shuffled grids. |
| TR‑REC shuffle and tap quantization | `CTRL 3 · SHUFFLE` sets −50 to +50. Open `RECORD SETTING` during TR‑REC for `CTRL 2 · TAP QUANTIZ`, with straight and triplet grids from `1/32T` through `1/4` plus `OFF`. |

**Real-time recording.** Choose a `[PADS]` bank from the `B1`, `B2`, etc. row and play its pads as the loop runs. The paired letter keys also select sound banks. Each pass adds notes to the pattern. With `WAIT`, the first audible sound-pad strike starts recording. The record screen shows the armed count-in mode. Changing it during a take applies to the next take. A new take cancelled before recording any notes during the count-in or `WAIT` leaves its slot free.

| Gesture during recording | Result |
| --- | --- |
| `REC` in real-time | Alternate between recording and rehearsal. The loop keeps playing in rehearsal while pad strikes are auditioned. |
| `DEL` → hold one or more sound pads | Enable real-time erase, then remove those pads' notes over the time each pad is held. A pad used in the loop can be erased even when its sound is unavailable. Tap `DEL` again to leave erase. |
| `SHIFT` → `PATTERN SELECT` | Undo the current recording pass's note changes in real-time or TR‑REC. Real-time recording starts a new undo baseline when you resume from rehearsal. |

### TR‑REC and Microscope

| Gesture or control | Result |
| --- | --- |
| **Hold `SUB PAD`** → choose a `[PADS]` bank and pad | Use the `B1`, `B2`, etc. buttons above the sound pads to browse your banks. Release `SUB PAD` to return to the step grid. A brief tap opens the same selector for one-handed use. Hold `VALUE` with `SUB PAD` to select a sound silently. The choice is made as soon as the sound pad is pressed. For one-handed use, tap `VALUE` in the selector before choosing the pad. A pad referenced by the pattern remains selectable when its sample is unloaded. |
| Step pad | Add or remove the selected sound at that step. The grid marks active notes and held steps. |
| `VALUE −` / `VALUE +`, `STEPS 1/2` / `STEPS 2/2` | Move between bars and switch step pages when a bar contains more than 16 steps. |
| `REMAIN` | Switch between `TRIG` and `HOLD STEP`. |
| `CTRL 1` | In `TRIG` with `START` at 0%, select `SUBSTEP` divisions and masks. Filled dots mark the subdivisions that will trigger. Steps with multiple notes show the note count on the pad. In `HOLD STEP`, set a gate of 1–32 steps or `LAST` to hold from the played onset to the end of the pattern. `[TIE]` follows the played gate and respects the loop boundaries. |
| `CTRL 2 · PITCH` and `CTRL 3 · VELOCITY` | Set the pitch from −12 to +12 semitones in pad mode and the velocity from 0 to 127. |
| `PITCH/SPEED`, then `VALUE` and its `−` / `+` controls | Switch between pad pitch and chromatic entry. In chromatic mode, `VALUE` cycles Major, Minor, Dorian, Phrygian, Major Pentatonic and Minor Pentatonic. The `−` / `+` controls choose a pitch in the scale. |
| `SHIFT` + `CTRL 1` / `CTRL 2` / `CTRL 3` | Adjust BPM, shuffle or `START` timing offset (−50% to +99%). |
| `HOLD` | Solo the selected sound while working in TR‑REC. The solo follows the selected pad and remains active in the sound selector, Microscope and recording settings. Tap `HOLD` again or leave TR‑REC to restore the full mix. |
| **Hold `DEL`** → `A/F` or `B/G` | Clear notes in the displayed bar. `A/F` clears the selected sound. `B/G` clears all sounds in the bar. The counts use the played position of each note, including shuffle and offsets. A brief tap on `DEL` opens these commands for one-handed use. Tap `DEL` again to cancel that mode. |
| `REC` while the loop plays and a sound is selected | Tap-record one note at the played position using the TAP quantization setting, selected pitch, velocity and gate. Fine subdivisions follow the nearest audible grid position under shuffle, including when the loop wraps. The status shows the sound, bar and step, and reports when a note for the same sound already occupies the position. |
| **Hold `PATTERN EDIT`** → tap an occupied step for the selected sound | Open Microscope. A brief tap on `PATTERN EDIT` arms the next occupied step for one-handed use. Microscope groups notes by their played position, including shuffle and offsets. Moving a note keeps it selected and follows it across steps or bars. Use `CTRL 1 · ITEM` for multiple notes in a step, `CTRL 2 · PITCH` for pitch, `CTRL 3 · VELOCITY` for velocity and `VALUE · POSITION` to move the note one tick at a time. `DEL` removes the selected note. `EXIT` returns to the grid. |

To use a `[PADS]` bank that is outside the current A–J assignments, first select a destination sound bank with the paired letter buttons. Tap the desired `B` bank and confirm the assignment. Patterns and BIN files keep their A–J pad addresses. All patterns that use the assigned letter play the sounds from the newly assigned bank.

### Edit the loop and quantize existing notes

From `PATTERN SELECT`, tap `PATTERN EDIT` and choose an occupied slot in an unlocked bank.

| Gesture or control | Result |
| --- | --- |
| `CTRL 1 · BPM`, `CTRL 2 · LOOP START`, `CTRL 3 · LENGTH` | Set tempo and playback range. Shorten `LENGTH` to reveal `LOOP START`. The overview shows the playback range, marks bars that contain notes, and highlights the playing bar while the selected pattern runs. The bars outside the loop remain in the pattern until cropped. |
| `VALUE` → `DUPLICATE` | Append a copy of the pattern and double its length within the 64-bar and 24,000-note limits. |
| `VALUE` → `CROP` → `CONFIRM` | Keep the loop and discard the bars outside it. The confirmation shows the kept range and counts the bars and note starts outside it. `CROP` appears when the loop is shorter than the stored pattern. |
| **Hold `DEL`** → select bar pads → tap `VALUE` while still holding `DEL` | Remove the selected bars within the loop. Releasing `DEL` before validation cancels the selection. A short `DEL` tap opens the selector for one-handed use with `VALUE` → `CONFIRM`. Use `VALUE · PAGE` to reach other bars and keep at least one stored bar. The overview keeps the selection visible across pages and counts notes that start in the selected bars. |
| `RECORD SETTING` → choose sound pads → `VALUE` → `CONFIRM` | Quantize existing notes on the selected pads. Use the paired letter keys or the mapped `[PADS]` bank row to reach pads across banks. Choose the grid with `CTRL 2 · QTZ` and amount with `CTRL 3 · STR`. With `SHIFT` active, those controls set `QTZ.START` and `QTZ.END` by beat. The initial range is the playback loop. The range bar and note count show what the current selection covers. `VALUE` previews how many notes will move before confirmation. If the chosen pads have no notes in range or quantization would move no notes, the editor reports that and stays open. |

For straight grids, `STR` is the percentage of the timing correction. On shuffled grids, 50% gives even spacing. If two hits from the same pad would land together, the extra hit keeps its original timing.

### Copy, extract, exchange, delete and protect

Use these controls from `PATTERN SELECT`. `EXIT` cancels a pending operation. The copy screens mark an occupied destination for replacement. `BANK PROTECT` persists across restarts and blocks writing to protected pattern banks, including recording, editing, swapping, deletion, copying into the bank and BIN import. Playback and export remain available for protected patterns.

| Operation | Gesture |
| --- | --- |
| Copy a pattern | `COPY` → source pad → destination pad → `VALUE` or `COPY`. Use the bank keys to copy between banks. |
| Extract specific sound pads | After choosing source and destination in `COPY`, tap `REMAIN`, choose the referenced sound pads across one or more banks using the letter keys or the mapped `[PADS]` bank row, tap `REMAIN` again, then confirm with `VALUE` or `COPY`. At least one pad is required. The new pattern retains the original settings and the selected pads' notes across its full length. |
| Exchange or move a pattern | With playback stopped, `SHIFT` → pad `05` → choose two slots → `VALUE` or `COPY`. Choose an empty slot as one side of the exchange to move a pattern. |
| Delete a pattern | With playback stopped, `DEL` → occupied pad → `VALUE` or `DEL`. |
| Copy a bank | With playback stopped, **hold `COPY`** and tap `EXIT`. Choose the source, tap `VALUE ▶`, choose the destination and confirm with `VALUE` or `COPY`. `◀ VALUE` returns to source selection. The destination takes all 16 source slots, including empty ones. |
| Delete a bank | With playback stopped, **hold `DEL`** and tap `EXIT`. Choose the bank, check the displayed pattern count, then confirm with `VALUE`. |
| Lock or unlock a bank | Choose the pattern bank, tap `SHIFT` → `COPY`, then tap `VALUE` to confirm. Repeat to reverse the setting. |

### Pattern chains

In `PATTERN SELECT`, hold `HOLD` and tap a pad to choose one of 16 chain slots. A brief `HOLD` tap opens the slot picker for one-handed use. In `PATTERN CHAIN`, tap loaded pattern slots across banks A–J to insert up to 16 entries. Repeated slots are allowed. `VALUE −` and `VALUE +` move the insertion cursor. `DEL` removes the entry at the cursor, and `SHIFT` → `DEL` restores the last saved chain. An asterisk marks unsaved changes. `EXIT` saves the chain and returns to `PATTERN SELECT`.

`SUB PAD` starts or stops chain playback. `PREPARE`, `PLAY` and `NEXT` show the numbered chain entries, including when a pattern appears more than once. The list scrolls to follow the current entry or the editing cursor. `START/END` cycles `REPEAT ALL`, `CURRENT` and `OFF`. `ALL` loops the whole chain, `CURRENT` loops the entry at the cursor (or the last entry when the cursor is at the end), and `OFF` stops at the end of the last pattern. `REMAIN` toggles repeat on or off. Chains link by pattern slot address. Empty references are marked `[EMPTY]`. `CURRENT` can play any occupied entry independently. `ALL`, `OFF` and `BOUNCE` require every referenced slot to be occupied. Chain playback stops if the next pattern cannot be prepared before its transition. [Roland Pattern Chain guide](https://static.roland.com/manuals/sp-404mk2_reference_v500/en-US/7925133978493323.html)

Use `BOUNCE` in the chain editor to save one pass of the entire chain as `CHAIN_nn_BOUNCE.wav`. The editor shows the WAV duration and estimated file size. The app checks available space for the temporary WAV before rendering. It shows progress while rendering and provides `CANCEL EXPORT` until the file picker opens. Each entry contributes its playback loop at its own BPM. The WAV uses the current chain order, including edits made before `EXIT`, and the current `[MIX]` settings.

### Mix and audition in [MIX]

Choose the sound bank with the paired letter keys or the `[PADS]` bank row. This selection is shared with `[PAT]`. Tap a loaded sound's name to audition it. Use `VOLUME` (0–127) and `PAN` (−50 to +50, 0 center) on each sound. The faders preview changes while you drag and save the value when you release.

Open `BANK MAP` to see all ten A–J assignments. Select a letter, then tap a `[PADS]` bank to preview it. `AUDITION` opens the candidate’s pads and `LOAD` restores the displayed sounds that are on disk. Use `ASSIGN` and confirm to apply the change. `RESET` restores the selected letter's default mapping after confirmation. `EXIT` returns to the mixer. The mapping applies to every pattern that uses the selected letter.

| Gesture | Result |
| --- | --- |
| `SHIFT` → `REVERSE` → tap a sound's name | Toggle that pad's mute, then leave mute controls. |
| `SHIFT` → `REVERSE` → `REMAIN` → tap sound names | Keep Pad Mute mode active for multiple pads. Tap `REMAIN` again to release it or `EXIT` to clear the mute controls. Existing mute settings remain applied. |

### Pattern files

Select the pattern slot in `PATTERN SELECT` with `VALUE` → pad, then use the Android file picker for the action below.

| Control | File and behavior |
| --- | --- |
| `IMPORT BIN` | Open a Roland `PTNxxxxx.BIN` containing pad notes. Confirm before replacing an occupied slot. The file carries pad addresses, notes, signature and loop range. Import uses the destination's BPM or 120 BPM for an empty slot. A successful import opens `REMAIN` in `LOOP` scope if the destination is still selected. Otherwise, `INSPECT` opens it when you return to `PATTERN SELECT`. |
| `EXPORT BIN` | Save the full pattern, including notes outside the playback loop, as `PTNxxxxx.BIN`. Newly authored BIN patterns support 3/4 and 4/4. Imported patterns retain their meter code. The pad-note codec reports unsupported motion data, pitch encodings and gates longer than 65,536 ticks. |
| `BOUNCE` | Render one pass of the selected pattern's playback loop as a stereo 48 kHz, 16-bit WAV through the sequencer's mix bus. |
| `MULTIPAD` | Save one stereo 48 kHz, 32-bit float WAV per used, audible pad in a ZIP. All stems start together and have the same loop length. The filenames include the pad address and sound name. |

Pattern `BOUNCE` and `MULTIPAD` show render progress and offer `CANCEL EXPORT` before the file picker opens. `MULTIPAD` shows a separate ZIP progress percentage after rendering the stems. After choosing a destination, `SAVING` shows the WAV or ZIP transfer progress until the destination closes the file. If saving fails or the file picker is cancelled, `RETRY SAVE` lets you choose another destination for the rendered WAV or ZIP, including after restarting the app. For a rendered `BOUNCE` WAV waiting to be saved, `TO PAD` copies it to an empty pad in the chosen `[PADS]` bank, using the full stereo loop within the available audio budget. The WAV stays available for `RETRY SAVE` or `DISCARD`. `DISCARD` removes the temporary file. If an audible pad is unavailable, the audio export dialog lists the affected addresses for the pattern or chain. Use `LOAD SOUNDS` to restore the requested pads that are still on disk, then `RETRY EXPORT`. Tap a bank in the dialog to open `BANK MAP` and compare the candidate banks against every pad required by the export. `BACK TO EXPORT` or Android Back reopens the diagnostic with the new assignment. You can also load a sound into the required `[PADS]` slot. The WAV exports use the pattern's timing, pitch and gate, and apply `[MIX]` volume, pan, mute and choke groups. MULTIPAD stems come from before the shared limiter and retain headroom for DAW mixing. Drop the stems at the same start point in your DAW. [Roland pattern export guide](https://static.roland.com/manuals/sp-404mk2_app_v4/en-US/8027431578652811.html)

To transfer a BIN directly to the sampler, keep the same sound addresses and BPM, connect the SP‑404MKII, then use `USB BIN OUT`. Occupied slots require explicit overwrite. The write is staged, verified and recoverable. `USB BIN IN` reads a pattern from the selected hardware slot into 404BOOM. A local BIN can still be moved through the Roland desktop app if desired. [Roland pattern import guide](https://static.roland.com/manuals/sp-404mk2_app_v4/en-US/8026765978652043.html) · [SEQ roadmap](docs/SEQ-roadmap.md)

## Export to the SP-404MKII

| Export mode | Destination | Workflow |
| --- | --- | --- |
| `DIRECT BANK SMP` | Internal storage on the sampler | Connect by USB and grant Android USB access. In `[OPT]`, set **TARGET PROJECT** to the project already active on the sampler. In **EXPORT**, enable **USB 404 BANKS** and select the destination bank. Destination pads must be empty. |
| `USB SD /IMPORT` | SD card inserted in the sampler | Connect by USB, enable **USB TO SP-404 SD /IMPORT** in **EXPORT**, and choose a bank label. 404BOOM writes a folder of 48 kHz, 16-bit WAV files under `/IMPORT`. Assign the sounds to pads using the sampler's import menu. |
| `LOCAL SD / FILES` | A location selected in Android | Choose a ZIP archive or a folder of WAV files. For a folder export to a card connected to Android, open or create `IMPORT` on that card, then tap **Use this folder**. For a ZIP export, extract the files into `IMPORT` before importing them on the sampler. |

From the sampler's top screen, hold **SHIFT** and press **pad 14**, then select **SAMPLE** to import audio from the SD card. For this workflow, select **16-bit PCM** in 404BOOM. Local WAV export also supports 24-bit PCM at 96 kHz (native high-resolution procedural rendering where supported; imported audio may require resampling), with mono or stereo output. [Roland sample import guide](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7958977178537867.html)

Local ZIP and folder exports render procedural pads in 32-bit float at 96 kHz. The 24-bit WAV uses that rate directly; the 16-bit WAV is low-pass filtered and downsampled to 48 kHz before PCM quantization. Float-derived files get linked peak limiting and dither; stored 48 kHz 16-bit PCM is copied as-is when exporting its existing channel layout to 16-bit. Imported 48 kHz audio can be upsampled for 24-bit export, but upsampling does not recover lost detail. The pad mixer runs at 48 kHz; live FM and mallet strike layers are rendered in float at 96 kHz before conversion and blended into their 48 kHz tails.

New procedural kits save a versioned render profile. The shared synthesis decimator uses steeper Butterworth IIR filters (including a 30 kHz cutoff at 96 kHz) or a longer linear-phase FIR, depending on the patch. The longer FIR also preserves more of the audible band when converting the 96 kHz master to 48 kHz. SP-1200 color filters the signal before its 26.04 kHz sampler clock to reduce audible foldback. New mallet pads use the same 96 kHz master for export and 48 kHz preview. Older exact kit shares retain their saved filter profile; sampled vintage presets retain their hardware-specific DAC response. PCM converted from other rates for playback uses band-limited interpolation.

Pad WAVs begin with the voice and its render engine, for example `BD_MDL_dusty_sub_P02_00000042.wav`. Use the `P02` field to place the sample on pad 2 when importing from the SD card.

For `[OLD]`, **[STR]** writes each pad to a two-channel WAV with identical left and right channels. **[MNO]** writes a single channel. Pattern mixing and pan are handled in `[SEQ]`.

If Android disables **Use this folder** at the root of the SD card, open the `IMPORT` subfolder and select it there. Android 11 and later can restrict root selection for some SD cards. [Android storage picker documentation](https://developer.android.com/training/data-storage/shared/documents-files#document-tree-access)

USB MIDI live triggering is controlled separately under `[OPT]` → **USB MIDI LIVE**.

### USB safety

- Sequencer pattern overwrites use a staged `.PART` file and a recoverable `.BAK` copy. The original is restored if publication, verification or acknowledgement fails.
- A TR-X hardware fetch that references user samples is rejected unless the sample payload is actually available. 404BOOM never silently replaces referenced user tones with ROM defaults.

## Build from source

Open the repository in Android Studio. Install Android SDK 35, NDK `27.2.12479018`, CMake `3.22.1` and a JDK 21 toolchain. The app requires Android 8.0 (API 26) or later.

Run `./gradlew assembleDebug` on Linux or macOS, or `gradlew.bat assembleDebug` on Windows.

Run `testDebugUnitTest` for the JVM suite. With an Android device or emulator attached, run `connectedDebugAndroidTest` to verify the JNI preview loader. The host C++ mixer tests are available through CMake and CTest in `app/src/main/cpp`.

### Project structure

The Gradle build contains three projects:

| Module | Responsibility |
| --- | --- |
| `:app` | Android UI, ViewModel, persistence, USB, Oboe/native bridges and platform adapters |
| `:core:audio-dsp` | Pure JVM audio support and DSP primitives shared by the app |
| `:core:sequencer` | Pure JVM pattern model, MIDI codec and Roland pattern BIN codec |

Compose screens and ViewModel responsibilities are split into focused files, including `AsciiGeneratorWorkspace`, `ViewModelPadEditing`, sequencer pattern tools and dedicated session/generation/export coordinators.

## Credits

Thanks to **TuscanPL and the [SparkyMK2 contributors](https://github.com/TuscanPL/SparkyMK2)** for documenting the SP-404MKII USB CDC transport, file commands and `.SMP` sample format. Their protocol research informed 404BOOM's direct USB export implementation. [Transport notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/01-transport.md) · [File and sample format notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/02-files.md)

## License

Copyright © 2026 DEDANCHE.

404BOOM is licensed under the [GNU Affero General Public License v3.0 only](LICENSE) (`AGPL-3.0-only`).

### `[OLD]` Vintage Drums

`[OLD]` supplies sounds to the five `[ENG3]` banks. Tap **[MACHINE]** to choose one of seven synthesized drum machines.

- **DMX SYNTH** — the DMX kit rendered by pure synthesis (no samples). Each voice model was fitted only to the bundled DMX voice at its playback clock by `tools/audio/calibrate_old_synth.py`, then written to a virtual 8-bit companded EPROM and played through the DMX clock and DAC stage. `PIT` changes the playback clock like the DMX.
- **LM2 SYNTH** — 16-pad LM2 kit rendered by pure synthesis and calibrated only on the bundled LM-2 capture/ROM resources.
- **DRUMTRAKS SYNTH** — the 16-pad Drumtraks kit rendered by pure synthesis, calibrated only on the bundled Drumtraks EPROM bank.
- **DRUMULATOR SYNTH** — pure-synthesis variants of all six bundled Drumulator kits, calibrated only on the corresponding Drumulator preset resources.
- **SP-12 SYNTH** — Kit A and Kit B rendered by pure synthesis. Both kits use models fitted only to the bundled SP-12 ROM slices and reproduced through a virtual 12-bit SP-12 DAC.
- **505 SYNTH** — 16-pad pure-synthesis 505 kit calibrated only on the bundled 25 kHz TR-505 voices.
- **626 SYNTH** — Kit A and Kit B rendered by pure synthesis, calibrated only on the bundled 25 kHz TR-626 WAV voices.
- Every `[OLD]` voice exposes independent `PIT`, `DEC`, `TON`, `DRV`, `PNC` and `RES` controls. `VOL` is fixed at 100%; all six controls are neutral by default to preserve the factory voicing.
- New kits start at 0 semitones and 100% pad level.

### `[FM]` Four-Operator Percussion

Each operator has its own waveform, attack and end level. Op 2 through 4 also expose ratio, fixed frequency and modulation index. Use the `ALG` and `LP` controls to choose the routing and filter slope. The `SHELL` and `WIRES` controls balance the snare layers.

Playback uses three velocity layers and two alternating attacks per layer. The hats share a metal profile and the pedal or closed hat damps the open hat. The FM mix bus reserves transient headroom. `SP404K3` preserves every pad patch, render recipe and lock. K1 and K2 use the legacy renderer.

### `[MLT]` Physical-Modeled Idiophones
`[MLT]` now spans **7 instruments** (`35` concrete styles = `5` iconic genres per instrument + `ANY`):
- **Marimba (`MRB`)**, **Xylophone (`XYL`)**, **Balafon (`BLF`)** — arch-tuned bars (`1:4:10`, `1:3:6`, `1:3.82:7.55`), tube/calabash resonators, mirliton buzz, calibrated against CC0 VCSL WAV references.
- **Celesta (`CEL`)** — metal bars, felt-hammer analytic contact excitation, box modes (`CEL_CONCERT`, `CEL_SOFT`, `CEL_BRIGHT`, `CEL_DREAMY`, `CEL_VINTAGE`).
- **Kalimba (`KAL`)** — clamped cantilever steel tines (`1:6.08:16.85:33.2`), thumb pluck, mahogany box & Mbira buzz, calibrated against VCSL Kenya/Tanzania Kalimba & Zimbabwe Mbira.
- **Music Box (`MUB`)** — clamped steel comb (`1:6.18:17.20:33.8`), cylinder pin pluck, walnut/cedar box modes & warped-tooth beating (`MUB_BROKEN`).
- **Vibraphone (`VIB`)** — aluminum bars (`1:4.00:9.85` with upper-octave taper), motorized butterfly-valve tube tremolo, calibrated against VCSL Vibraphone WAVs.

Live playback uses three velocity layers with two alternating attacks per layer and a shared decay. Use `POS` to change the strike or pluck position. The vibraphone has separate `MOTOR`, `DEPTH`, `TUBE`, and `PEDAL` controls. `SP404K3` shares preserve the patch, render recipe, and lock state for every pad.

### Native Audio Engine (`Oboe` / C++)
- `AudioCore.h`: smooth-attack bus limiter + continuous `tanh` soft knee above `0.70f` and a dedicated mallet bus with a knee at `0.46f`. Choke fades last `10 ms`.
- `AudioEngine.cpp`: the initial Oboe buffer requests eight bursts, with a minimum of 768 frames.

### `[CHP]` Atari POKEY NTSC
In `[CHP]`, choose **Atari POKEY NTSC**, then pick Original Drum / Percussion, Arcade 80s Coin & Laser, Phonk 8-Bit, 90s Dancehall Casio / 8-Bit, or Boom Bap. Each kit has 16 pads synthesized from POKEY register writes. The `AUTO` groove uses the selected kit's own pad layout.

See the [CHP implementation roadmap](docs/CHP-roadmap.md) for the shipped NES/Famicom expansions, AY‑3‑8910, and HuC6280 profiles.

### Caribbean & Engine Notes
- `[MDL]`, `[PRC]`, `[LAT]`, `[AFR]`, `[VA]`, `[FM]`, `[ADD]`, and `[808]` include Shatta (99 BPM), Bèlè (100 BPM), and Gwo Ka (110 BPM) procedural kits and grooves (`[PRC]`, `[LAT]`, and `[AFR]` expose Bèlè/Gwo Ka in the active genre picker).
- Genre profiles preserve the identity of Bèlè/Gwo Ka after their calibrated/reference voice routing; per-roll variation changes continuous parameters without randomly replacing the genre topology.
- `[VA]` includes hardware-calibrated spectral/contour coloration (`VaColorContourShaper`) for the Roland TR-808 (`8X8`) and TR-909 (`9X9`) voice families.
- See the [global changelog](CHANGELOG.md) and [SEQ Roadmap](docs/SEQ-roadmap.md) for current architecture and feature history.
