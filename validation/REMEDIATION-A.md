# Remediation A — partial
- Procedural native render failure now fails explicitly rather than silently converting stored PCM16. Explicit preserved audio branch unchanged.
- Preview boundary fade: 0.25 ms smoothstep per channel at 48 kHz, before mono downmix. Very short buffers with fewer than four frames are silenced.
- ADD: rate-dependent partial and coupling guard (19.7 kHz at 48 kHz, 44.1 kHz at 96 kHz); spectral benefit and aliasing not yet measured.
- Historical DSP reports marked as unverified implementation claims.
## Executed tests
- Kotlin PreviewEdgeFadeTest: 16 mono/stereo boundary cases passed, actual production helper.
- C++ AudioCoreTests: passed frame offsets, arbitrary buffers, choke isolation, steal fades, swing, SPSC concurrency, live 808 pitch/gates, zero callback allocations.
## Remaining
- Global memory ownership/budget, restore or justify relaxed regression thresholds, full Kotlin/Android build and tests, verify procedural failure and preserved audio paths, ADD spectral measurements, all remaining engine refinements and hardware validation. No claim of complete pass A.
