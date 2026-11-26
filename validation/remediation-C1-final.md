# MDL follow-up on C23
- Output-rate dependent modal guard: 16–18.5 kHz transition at 48 kHz, 32–37 kHz at 96 kHz; applied consistently to admission, initial gain and pitch updates including Ombak.
- Quiet termination cannot precede the conservative excitation horizon plus existing tail hold. This can increase render duration.
- C1FinalModalTest: compiled actual ModalRefinement with kotlinc; 720014 numerical checks passed (monotonicity, endpoints, detuned guard composition).
- Full renderer/Android build, FFT, CPU and acoustic validation not performed. No claim of complete MDL validation. Existing radiation filter voicing unchanged.
