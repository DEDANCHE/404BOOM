# C1.7 — extreme modal stability
Run independently: `python validation/mdl-c17/check.py 48000` and `python validation/mdl-c17/check.py 96000` (NumPy required).
The test reconstructs the actual TPT coefficient equations and checks eigenvalues of the zero-input state matrix, including sampled linear coefficient transitions. This is an analytical test, not execution of Kotlin or proof of stability under arbitrary time-varying modulation. Low-Q capped cases are stable but exact decay is not asserted. No production DSP changes. Android and acoustic reference validation remain open.
