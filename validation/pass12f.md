# Pass 12F — retired SFX cleanup
Removed legacy genre, UI state, history, roll jobs, export branches and groove selection. SFX2 source byte-identical to pass 12E. Legacy vault/share routing remains for compatibility; old local bank manifest/audio retained for recovery, not exposed as an active bank. Static symbol check passed. Android compilation attempted but Gradle distribution unavailable.

Remaining: validate old saved audio recovery, full Android compilation, audit DSP coefficients, global render memory budget, CPU and spectral tests, export/USB validation.
