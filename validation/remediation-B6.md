# B6 — 808
Adaptive oversampling now considers glide endpoints, positive punch, conservative fast-whip and LFO bounds. Sub protection bypasses optional pre-filter glue and remains enabled for vintage-only processing. Filter nonlinearities remain unchanged; this is not a guarantee of a distortion-free fundamental.
Standalone Kotlin regression: 17,907 checks passed (B6BassOversampleTest.kt). Full renderer compilation, FFT, CPU and Android device validation not performed.
