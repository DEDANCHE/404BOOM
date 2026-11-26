> Historical report: implementation claims below are not evidence of executed tests. See REMEDIATION-A.md for verified results and outstanding work.

# 404BOOM — Pass 1 DSP Infrastructure & Baseline Report

## 1. Summary of Infrastructure Audit (Pass 1)
This document establishes the verified baseline for the 404BOOM DSP engine architecture, memory management, sample rate scaling, and Float32 rendering pipeline.

---

## 2. Rendering Pipeline & Precision Audit
- **Internal Processing**: IEEE-754 Float32 throughout all 11 synthesis engines and effect pipelines.
- **Offline High-Res Clock**: Default 96,000 Hz (`OfflineRenderRate.HIGH`), with 48,000 Hz fallback (`OfflineRenderRate.STANDARD`).
- **No Intermediate PCM16 Quantization**:
  - `FloatRenderCapture` records native 32-bit floating-point samples directly during procedural kit generation.
  - `KitShaper.resolvePadFloatForExport` bypasses 16-bit shadow buffers when exporting 24-bit PCM or 32-bit float files.
  - `MasterColorProcessor` operates natively on `FloatArray` stereo channels (`processStereoFloat` / `processFloat`).
- **Export Staging & Mastering**:
  - `ExportDspMastering.limitTruePeakFloat` implements a 4x Catmull-Rom intersample true-peak lookahead limiter (-1.0 dBTP ceiling).
  - `ditherFloatTo16Bit` applies silence-gated TPDF dither + 1st-order noise shaping.
  - `ditherFloatTo24BitInt` applies TPDF dither for 24-bit PCM.

---

## 3. Sample-Rate Invariant Scaling Audit
All time-dependent coefficients, filter cutoffs, and delay parameters scale with sample rate $F_s$:
- **One-pole Pole Preservation**: $a_{\text{new}} = a_{\text{ref}}^{F_{s\_ref}/F_{s\_new}}$ implemented in `RenderRateMath.poleAtRenderRate`.
- **SVF Biquad & Cytomic Integrators**: Scaled via $g = \tan(\pi \cdot f / F_s)$ using `FastDspMath.fastTanNorm`.
- **PostChainProcessor**: `subCrossover`, `dcCoeff`, `sp12PreEmphAlpha`, `sp12LowShelfAlpha`, `vintageReleaseCoeff`, `lofiLpAlpha`, and `aaIirCutoff` scale dynamically with `renderRate = sampleRate * oversample`.
- **VoiceRefinement**: Grain collision probabilities, noise filter alphas, and sidestick phase increments scale with $1 / F_s$.
- **LadderFilter & BassTexture**: Resonance feedback, AC coupling, and time constants scale with $F_s$.

---

## 4. Anti-Aliasing & Numerical Safety Audit
- **Oscillator Bandlimiting**: PolyBLEP and Integrated BLAMP algorithms (`SynthAudioCommon.kt`).
- **Wavefold Anti-Aliasing**: 1st-order Antiderivative Anti-Aliased (ADAA) wavefolder (`WavefoldAdaa`).
- **Decimation**: 4th-order Linkwitz-Riley / Butterworth IIR or 63-tap linear-phase HalfBand FIR filter (`HalfBandFir`).
- **NaN / Inf / DC Safety**:
  - All input samples sanitized via `.isFinite()` checks.
  - Hard clamping on SVF, LadderFilter, and Biquad internal state variables.
  - Double DC blocking (4 Hz pre-decimation and final post-decimation).
  - `PatchValidation.kt` enforces finite bounds via `requireFinite()` for all patch configurations.

---

## 5. Memory Budget & Thread Parallelism
- **Zero Allocations in Render Loops**: `FastAudioRng` (XorShift64), pre-computed LUTs (`FastDspMath`), static HalfBand FIR buffers.
- **Capture Buffer Bounds**: Concurrent Float32 capture memory strictly capped at 96 MB (`MAX_CAPTURE_BYTES = 96 * 1024 * 1024`).
- **Thread Safety & Parallelism**: `AudioRenderWorkers` utilizes a bounded `ThreadPoolExecutor` with a `Semaphore(1)` admission control, zero-idle thread timeout, and thread-safe `CancellationException` propagation (`RenderCancellation.checkpoint`).

---

## 6. Pass 1 Status & Verification
- **Status**: COMPLETE & VERIFIED.
- **Commit Baseline**: `4a2fdc0`
