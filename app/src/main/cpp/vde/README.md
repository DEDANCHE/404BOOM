# VintageDrumEngine (C++17 Sample-Free DSP Core)

Portable, real-time, **100% sample-free** C++17 drum synthesis engine emulating:
- **Oberheim DMX (1981)** — 21 presets (`AM6070` µ-255 DAC, CD4040 variable clock ZOH, `CEM3320` 24 dB/oct LPF, `CEM3360` 3-step VCA)
- **LinnDrum LM-2 (1982)** — 16 presets (`AM6070` µ-255 DAC, `LM556 + TL082` dynamic CV `CEM3320` filter on Bass/Toms/Congas, 12 dB/oct LPF on Snare/Hats/Cymbals/Perc)
- **Kawai R-100 (1986/1987)** — 24 presets (`M60009` 31.25 kHz playback clock, logarithmic quantization fitted to the KAA ROM code spacing, gated FDN micro-reverb). The [CP1 decoding documentation](https://zine.r-massive.com/kawai-r50-r100-series-roms/) and [R100Builder manual](https://www.musictechnologiesgroup.com/files/R100Builder.pdf) provide independent references for the factory bank and playback rate.
- **Roland TR-707 and TR-727 (1985)** — 15 presets per machine. Both use a clocked hold, linear quantization and per-voice reconstruction filters. Shared hardware channels use paired choke groups. [Roland service notes](https://analogpolyphonic.com/public/files/roland-tr-707-service-notes.pdf#page=6)

Plus machine-aware **Modern Mode** transformations tailored for **Trap**, **Drill**, **Hoodtrap**, **Phonk**, **Boom Bap**, and **90's Digital Dancehall (`DH90`)**.

In 404BOOM, the 9 selectable `[OLD]` machines (DMX, LM-2, TR-707, TR-727, TR-505, RZ-1, Drumtraks, Drumulator, and SP-12) run in Kotlin and load sample/EPROM data from Android resources. RX5 patch support remains available for older saved kits, but RX5 is no longer exposed in the `[OLD]` picker or factory pool. This C++ core still renders archived synthesis kits, including R-100, TR-707, TR-727, and legacy DMX/LM-2 synthesis kits. The Android sample engine can also restore saved DX kits. See the [app integration and preset ID ranges](../../../../../docs/vde/API.md).

## Highlights
- **Zero samples, zero PCM ROMs, zero embedded WAVs** — pure hybrid physical, modal (double-precision `SecondOrderResonator`), additive, FM/PM, waveguide, stochastic, bronze-plate dispersion (`BronzePlateDispersion` 4-stage Schroeder all-pass + band-limited pairwise ring-modulation), spectral/contour (`MelFormantEq`, `DynamicSpectralTilt`, `PiecewiseLogContour`), and analog/digital electronics modeling.
- **Zero external DSP dependencies** — pure C++17 header/source library integrable in 404BOOM (Android JNI `[ENG2] -> [OLD]` & `[ENG3]`), JUCE, VST3, CLAP, Daisy Seed, Korg logueSDK v2, Linux, Windows, and macOS.
- **Strict real-time safety** — 0 dynamic allocation (verified via global `::operator new` hook), 0 mutex, 0 exceptions, FTZ/DAZ denormal protection, deterministic PRNG, 32-voice polyphony, sample-rate invariant across **44.1 / 48 / 88.2 / 96 kHz**.

See `docs/vde/RESEARCH.md`, `docs/vde/ROADMAP.md`, `docs/vde/API.md`, `docs/vde/CHANGELOG.md`, and `docs/vde/AUDIO_VALIDATION.md` for full technical documentation and verified local benchmarks.
