# MDL refinement V1
Base: FM refinement V2 (FM changes preserved).
- Waveguide damping pole normalized to 96 kHz internal reference.
- Waveguide ring doubled to 32768 to avoid delay clipping at 384 kHz / 24 Hz.
- Strike-position comb capacity derived from internal rate and minimum pitch.
- Smoothstep modal guard retains original 16–18.5 kHz acoustic band.
Validation: isolated Kotlin helper tests, 40301 checks; no full renderer or APK build.
Remaining: measure waveguide tuning/decay, modal frequency and envelope accuracy, excitation and geometry timbres, aliasing, CPU, full APK. Larger ring adds 128 KiB per active waveguide. No GitHub changes.
