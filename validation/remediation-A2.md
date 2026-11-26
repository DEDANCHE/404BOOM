# A2 — Native capture contract and regression thresholds
- Native capture now requires explicit finalization, including when the sample count happens to equal the backing capacity.
- Reject append and repeated finish after finalization. Zero-length finalization uses the tracked allocator.
- Restore African kit RMS tolerance to 3 dB and peak limit to 27570. These stricter integration assertions have not been executed; failures must be investigated, not hidden by widening thresholds.
- Isolated Kotlin test A2CaptureTest: 12 checks passed at 48/96 kHz, using production capture, rate, tail policy and the unmodified FastDspMath object extracted from SynthAudioCommon.kt. No Android integration test.
- Remaining P0: end-to-end memory ownership across returned buffers, shaping, resampling, mastering and WAV encoding. The existing capture budget is not a global heap bound. Implement scoped ownership and concurrency tests before claiming completion.
- Next: global memory budget, then electronic DSP pass B. Android build and spectral validation remain outstanding.
