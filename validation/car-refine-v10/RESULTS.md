# V10 final host regression
Fresh compilation of production core/audio Kotlin excluding Android-dependent AudioDecoder, PadPreviewPlayer, NativeAudio and SampleSlicer; includes ExportRateConverter. No DSP stubs or precompiled DSP dependencies. Kotlin 2.0 experimental warning and existing always-false condition warning in SynthAudioCommon:887.
- MultiSeedAudit: seeds 17, 91, 23; 1296 pads, 144 per engine, no full-scale samples, maximum peak 32151/32768.
- VelocityAudit: seed 17, velocities 32/64/96/127; 1728 renders, no full-scale samples or nonfinite spectral centroids.
- WallAudit: nine rate/seed combinations, all pass; wall/middle collision ratio 1.9966–2.1015.
- No production changes in V10. No real reference WAV supplied/found; V9 acoustic fidelity and physical membrane coupling not certified. Android build excluded. Initial combined run timed out; completed separate seed and engine runs replace partial results.
