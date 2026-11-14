# Phone validation — 14 November 2026

Device: connected Pixel 8 Pro. Test package: `com.dedanche.sp404companion.audio`. The original installed app was preserved. These checks were completed on the audio branch before the user authorized publishing and merging it to main.

## Generation

Nondebuggable `audioPreview`, installed with the debug signing key, then explicitly compiled by Android with `cmd package compile -m speed -f`. Three sequential warm comparisons against frozen baseline code; medians below. Each comparison runs original first and upgraded second. These are focused observations, not exhaustive or order-randomized benchmarks.

| Engine / representative style | Workload | Original median | Upgraded median |
| --- | --- | ---: | ---: |
| 808 / Electro | Full 16-pad kit | 350 ms | 253 ms |
| VA / Trap Drill | Pads 0, 2, 4, 11 | 136 ms | 100 ms |
| FM / Digitone Club | Pads 0, 2, 4, 11 | 196 ms | 154 ms |
| Modal / Amapiano Log | Pads 0, 2, 4, 11 | 106 ms | 112 ms |
| Chip / Gameboy DMG | Pads 0, 2, 4, 11 | 50 ms | 32 ms |
| PD/grain / Casio CZ | Pads 0, 2, 4, 11 | 176 ms | 128 ms |

Seed 404, HARD-127 dynamics, FULL tails. Modal remains about 6 ms slower in this small workload; upgraded tail allocation and processing are different. Do not claim every voice/style is faster. A real Boom-Bap 808 roll through the app also logged 316 ms. Cold initialization, device thermals, other apps, and generated patch parameters affect results. Earlier debug measurements are not comparable to these optimized warm measurements.

## Startup and compatibility

The first nondebuggable build exposed an ART `VerifyError` in the very large Compose screen method. Separating only the new controls was insufficient. Dividing the screen into eight independent composable sections resolved the failure without changing the existing export/USB UI behavior. The corrected optimized build displayed the pad screen, remained alive during three benchmark runs, and passed a fresh cold launch (180 ms reported activity launch time; this is not kit-generation or audio latency).

The final APK passes ELF LOAD and ZIP alignment checks for all eight packaged arm64/x86-64 libraries. The phone reports 4,096-byte pages, so actual execution on a 16 KB runtime is still unverified.

## Audio and automated checks

33 JVM tests passed (12 new audio regressions plus 21 existing tests). Native tests passed again on the phone after the final callback optimization: frame offsets, arbitrary buffers, choke isolation, stealing fades, swing, 100,000-command queue concurrency, live 808 pitch/gates, and zero allocations in the tested render paths.

Sample/live playback and groove controls were exercised on the phone. An earlier live session recorded three underruns and adapted its buffer from 192 toward 480 frames; commands dropped remained zero. This prompted caching live-voice constants, bypassing unused waveform work, and updating only the selected filter. The earlier zero-underrun sample-playback observation must not be generalized to live playback or all loads. Long stress runs and physical tap-to-output latency measurements remain outstanding.
