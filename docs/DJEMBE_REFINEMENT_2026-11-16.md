# AFR djembe refinement — 16 November 2026

Implemented on synthesis/djembe-refinement, based on 49aba30 (the completed AFR control/dynamics/cancellation fixes). No APK rebuild or installation was performed for this refinement. No Oboe, USB, or export implementation was changed. No additional lo-fi processing was added.

## Review findings and changes

Previously the djembe routes used generic conga excitation and damping. Bass shared the open-tone voice, while flam shared the slap enum and relied on rattleDensity crossing 0.6 to select heel-toe. That made the instrument's stroke identity implicit in an unrelated control. Mute's decay parameter stopped changing the render above 180 ms, and the hand receiver otherwise capped AFR's declared 1600 ms decay at 1400 ms.

- Appended DJEMBE_BASS and DJEMBE_FLAM to the public voice enum; existing voice order and names are retained. AFR now exposes 14 voice types, including five djembe strokes. Generated pad 4 uses bass and pad 7 uses flam explicitly.
- Added AFR-only stroke profiles in the shared hand renderer: separate modal weights/damping, velocity-dependent modal balance, a short cavity-pressure excitation, and a restrained shell/contact component.
- Bass emphasizes the low mode and cavity; tone retains more middle partials; slap emphasizes higher partials and a short noise contact; mute damps modes faster. These differences exist with the same carrier frequency, not just from choosing different notes.
- Flam re-excites modal and contact envelopes after an approximately 18–32 ms gap determined continuously by density. It does not reset oscillator phase or the random stream. Slap no longer switches to a second stroke at density 0.6.
- AFR hand renders now receive the full validated decay value. Mute keeps its shorter physical damping profile while DEC continues to work above 180 ms. All five strokes respond independently at 1450 and 1600 ms.
- Pressure pulses and modal damping constants are precomputed. After the final possible strike, modes below 1e-8 envelope amplitude skip oscillator work. A comparison against an unpruned reference covers all five strokes, with a maximum allowed difference of two 16-bit PCM steps.

Existing non-AFR public receiver entry points retain their original control handling and sound. The new decay override also lets AFR shekere use the declared upper decay range; ordinary LAT hand percussion retains its previous validation limits.

## Voice behavior

| AFR voice | Excitation and damping |
|---|---|
| DJEMBE_BASS | Strong low mode, weaker upper modes, stronger 6 ms cavity-pressure pulse. |
| DJEMBE_OPEN (tone) | Open modal body with intermediate partial balance and a shorter contact pulse. |
| DJEMBE_SLAP | Stronger upper modes, faster low-mode damping, 5.5 ms contact envelope and shell component. |
| DJEMBE_MUTE | Suppressed upper modes and faster damping, with an independently effective decay control. |
| DJEMBE_FLAM | Slap profile with explicit delayed second excitation and continuous gap control. |

## Validation

The new source and existing receivers were compiled directly with Kotlin 2.0.21 against cached project dependencies, using JBR 21. The final focused JUnit run passed 24 tests: 10 AFR routing regressions, 6 percussion-bank regressions, and 8 new djembe regressions.

The new tests establish same-pitch bass < tone < slap normalized attack brightness; shorter normalized mute tail; identical initial flam/slap samples and increased energy after the delayed strike; increasing energy at velocities 16/64/127; explicit generated bass/flam roles across ten genres; continuity across the old density threshold; effective extended decay; and preservation of waveform shape when pruning silent modes.

Existing routing tests cover every one of the 14 AFR voices: deterministic output, silence at zero level, visible RES/PNC/cavity control response, pitch-bend sign/time/direction, entry and mid-render cancellation. All ten generated AFR genres meet their existing level/headroom policy. Eight default membrane/modal/hand reference fixtures are byte-identical to the pre-refinement receiver outputs, including conga, cuica and shaker.

The earlier AFR fix baseline passed the full 79-test Android unit suite before this refinement. That full suite was not rerun for the new work; the 24 focused tests and desktop compatibility checks above apply to these final changes. No new APK, phone installation, listening test, thermal test, or Oboe benchmark was performed.

## Generation cost

A desktop comparison used identical seed 404, HARD_127/FULL, generation plus KitShaper, three warmups and the median of five measured passes in separate JVMs. The baseline is 49aba30 production code; it already contains the earlier AFR speed fixes.

| Genre | Before ms | Refined ms |
|---|---:|---:|
| Ethio | 311.76 | 328.10 |
| Amapiano | 445.60 | 398.62 |
| Shona | 353.73 | 384.86 |

These mixed results do not establish a speed improvement: the extra stroke/cavity processing has a cost, and independent runs varied substantially (for example, the earlier Amapiano baseline was 360.17 ms). The new model should be checked on the phone when an APK rebuild is next authorized. The silent-mode optimization preserves the audible modes instead of reducing the attack mode count. Raw measurements and reproduction scripts are stored in ../review-tools/djembe-refinement-2026-11-16 outside the repository.

## Acoustic basis and limits

Published djembe stroke classification supports treating bass, tone and slap as different early spectra: [Krzyzaniak and Paine, NIME 2015](https://www.nime.org/proceedings/2015/nime2015_147.pdf). This motivates different excitation profiles; it does not establish that these particular coefficients reproduce a measured drum. The model remains a lightweight six-mode membrane/cavity instrument, not a newly measured physical replica. The cavity pitch stays adjustable rather than forcing a supposedly universal djembe resonance.

Existing saved open/slap/mute patches will intentionally sound different after this refinement. Old saved slap patches with high density no longer implicitly become flams; fresh generated flam pads use the explicit new voice. The 2.8-second allocation cap remains, so very long decay values still have a bounded final fade. Further refinement should use level-matched listening against recorded bass/tone/slap/mute/flam references before adding more resonators or CPU cost.
