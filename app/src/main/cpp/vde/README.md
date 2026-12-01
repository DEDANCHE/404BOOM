# VintageDrumEngine (C++17 Sample-Free DSP Core)

Portable, real-time, **100% sample-free** C++17 drum synthesis engine emulating:
- **Oberheim DMX (1981)**
- **LinnDrum LM-2 (1982)**
- **Kawai R-100 (1986)**

Plus **Modern Mode** transformations tailored for Trap, Drill, Hoodtrap, Phonk, and Boom Bap.

## Highlights
- **Zero samples, zero PCM ROMs, zero embedded WAVs** — pure hybrid physical, modal, additive, FM/PM, waveguide, stochastic, and analog/digital electronics modeling.
- **Zero external DSP dependencies** — pure C++17 header/source library integrable in 404BOOM (Android JNI), JUCE, VST3, CLAP, Daisy Seed, Korg logueSDK v2, Linux, Windows, and macOS.
- **Strict real-time safety** — no dynamic allocation, no mutex, no exceptions, FTZ/DAZ denormal protection, deterministic PRNG, 32-voice polyphony, 44.1 / 48 / 88.2 / 96 kHz.

See `docs/vde/RESEARCH.md`, `docs/vde/ROADMAP.md`, and `docs/vde/API.md` for full technical documentation.
