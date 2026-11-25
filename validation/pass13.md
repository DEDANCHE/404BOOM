# Pass 13 — 96 kHz coefficient audit
Base: pass12g. SFX historical remains removed; SFX2 retained.
- SFX2: 20 distinct one-pole coefficients precomputed at effective rate; 21 filter control schedules scaled to retain their original update cadence.
- HandPerc and Modal: scale filter update periods with offline rate; Modal pluck comb maximum delay scales with offline rate.
- Pass13RateTest: compiled and run against actual RenderRateMath.kt; mathematical checks passed. No full engine or APK compilation (wrapper JAR absent).
Remaining: full engine spectral/temporal tests, remaining coefficient audit, global temporary memory budget, CPU profiling, imported audio precision, APK and USB hardware validation. Do not mark migration complete.
