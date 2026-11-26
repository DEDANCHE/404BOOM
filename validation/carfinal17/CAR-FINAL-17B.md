
### CAR-FINAL-17B — Output headroom
- Post-chain output gain applied after anti-alias filtering, before float capture and PCM conversion: CHP 0.60, ADD 0.90; other engines unity. Applies to all genres in these two engines. Internal saturation is unchanged.
- Incremental Kotlin host compilation against CAR-FINAL-17 baseline JAR succeeded. All 432 pads rendered (seed 17); no silent pads or full-scale samples. CHP peak 30832, ADD peak 30616. Other seven engines have identical reported metrics.
- Baseline CSV and updated CSV retained in validation/carfinal17. Baseline rail counter omitted -32767; final peak confirms neither rail is reached. Full Android/JNI build, other seeds and listening tests remain pending.
