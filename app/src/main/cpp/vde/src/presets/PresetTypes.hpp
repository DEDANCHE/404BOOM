#pragma once

#include "../core/MathUtils.hpp"
#include "../core/Types.hpp"
#include "../dsp/electronics/MachineElectronics.hpp"
#include "../dsp/modal/ModalBank.hpp"
#include "../machines/roland/RolandArticulation.hpp"
#include <algorithm>
#include <array>
#include <cstdint>

namespace vde {

/**
 * Compact, interpretable parametric description of a single vintage drum instrument.
 * Contains ZERO samples, ZERO PCM tables, and ZERO waveform dumps — strictly physical,
 * spectral, envelope, and dedicated hardware-electronics parameters.
 */
struct DrumPreset {
    static constexpr size_t kPresetMaxModes = 8;

    int         id         = 0;
    const char* name       = "Untitled";
    MachineId   machine    = MachineId::DMX;
    VoiceFamily family     = VoiceFamily::Kick;
    ChokeGroup  chokeGroup = ChokeGroup::None;

    // Core pitch, envelope & output calibration
    float baseFreqHz     = 58.0f;
    float pitchFastSt    = 22.0f;
    float pitchFastTauMs = 4.5f;
    float pitchSlowSt    = 5.0f;
    float pitchSlowTauMs = 38.0f;
    float attackMs       = 0.2f;
    float decayMs        = 240.0f;
    float releaseMs      = 30.0f;
    float outputGain     = 1.0f;

    // Modal & harmonic membrane/metal resonances (compact 8-mode table)
    size_t modalCount = 4;
    std::array<dsp::ModeSpec, kPresetMaxModes> modes{{
        {1.00f, 1.00f, 1.00f, 0.0f},
        {1.59f, 0.45f, 0.55f, 0.4f},
        {2.14f, 0.28f, 0.35f, 1.1f},
        {2.65f, 0.16f, 0.22f, 2.0f},
        {3.12f, 0.00f, 0.15f, 0.0f},
        {3.85f, 0.00f, 0.12f, 0.0f},
        {4.52f, 0.00f, 0.10f, 0.0f},
        {5.31f, 0.00f, 0.08f, 0.0f}
    }};
    float damping        = 0.32f;
    float modalMix       = 0.85f;
    float harmonicMix    = 0.55f;

    // Coupled batter/resonant head & shell model
    float bodyCoupling   = 0.10f;
    float shellFreqRatio = 1.48f;
    float shellDecayMult = 0.62f;

    // 2-op FM / metallic synthesis
    float fmRatio        = 1.47f;
    float fmIndex        = 1.8f;
    float fmFeedback     = 0.15f;
    float fmDecayMs      = 65.0f;
    float fmMix          = 0.0f;
    float metallicPulse  = 0.45f;
    float cymbalRingMix  = 0.0f;   // [0..1] pairwise bronze ring-mod density for Crash/Ride cymbals
    float cymbalPlateMix = 0.0f;   // [0..0.95] 4-stage all-pass bronze plate dispersion blend

    // Procedural impact / beater / stick transient
    float transientLevel    = 0.65f;
    float transientDecayMs  = 3.5f;
    float transientCutoffHz = 2800.0f;

    // 3-band dynamic spectral noise (snare wires, cymbal sizzle, attack air)
    float noiseLowHz     = 900.0f;
    float noiseLowQ      = 1.1f;
    float noiseLowGain   = 0.4f;
    float noiseMidHz     = 3400.0f;
    float noiseMidQ      = 1.3f;
    float noiseMidGain   = 0.8f;
    float noiseHighHz    = 7800.0f;
    float noiseHighQ     = 0.8f;
    float noiseHighGain  = 0.55f;
    float noiseDecayMs   = 110.0f;
    float noiseMix       = 0.0f;

    // Clap multi-pulse flam & procedural 1980s room / gated micro-reverb
    size_t clapCount = 4;
    std::array<float, 5> clapOffsetsMs{0.0f, 9.5f, 20.0f, 31.5f, 0.0f};
    std::array<float, 5> clapGains{0.95f, 0.82f, 0.90f, 1.00f, 0.0f};
    float clapBurstDecayMs = 14.0f;
    float clapTailDecayMs  = 165.0f;
    float reverbMix        = 0.0f;
    float reverbDecayMs    = 260.0f;
    float reverbDampHz     = 5200.0f;
    float reverbGateMs     = 0.0f;  // >0 enables 1980s gated cavern tail (R-100 BD2/SD2)

    // Stochastic collisions (shaker/cabasa/tambourine) & wood/rim waveguide
    float collisionProb     = 0.045f;
    float collisionDecayMs  = 95.0f;
    float waveguideFeedback = 0.88f;
    float waveguideDampHz   = 5600.0f;

    // Optional dual-slope punch/sustain envelope & hardware EPROM end-gate (0 = disabled)
    float fastDecayMs  = 0.0f;
    float fastDecayMix = 0.0f;   // [0..0.85]
    float epromGateMs  = 0.0f;   // >0 models finite 4-8 KB hardware EPROM length (smooth VCA shutoff)

    // Compact 3-band analog body/mic coloration EQ (0 dB = exact bypass, 100% sample-free)
    float eq1Hz    = 450.0f;
    float eq1Q     = 1.0f;
    float eq1Db    = 0.0f;
    float eq2Hz    = 2800.0f;
    float eq2Q     = 1.0f;
    float eq2Db    = 0.0f;
    float eqHighHz = 8200.0f;
    float eqHighDb = 0.0f;

    // Post-electronics per-preset Butterworth HPF (0 = disabled; avoids over-attenuating warm LM-2/R-100 hats)
    float postHpfHz = 0.0f;

    // Optional low-frequency hi-hat resonance, independent of the filtered sizzle.
    float hatBodyHz = 0.0f;
    float hatBodyGain = 0.0f;
    float hatBodyDecayMs = 100.0f;
    bool fixedNoiseAirBandwidth = false;

    // 10-band Mel-spaced acoustic body & vintage console coloration (0 dB = exact bypass, 100% sample-free)
    std::array<float, 10> melEqDb{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};

    // Time-varying dynamic spectral tilt (attack brilliance -> tail damping, 0 dB = exact bypass)
    float tiltHz      = 2400.0f;
    float tiltStartDb = 0.0f;
    float tiltEndDb   = 0.0f;
    float tiltTauMs   = 45.0f;

    // 4-knot parametric piecewise-log amplitude contour (0 dB = exact unity bypass)
    float envT0Ms = 0.0f;
    float envDb0  = 0.0f;
    float envT1Ms = 20.0f;
    float envDb1  = 0.0f;
    float envT2Ms = 80.0f;
    float envDb2  = 0.0f;
    float envT3Ms = 220.0f;
    float envDb3  = 0.0f;

    // Dedicated vintage hardware electronics stage
    dsp::electronics::ElectronicsConfig electronics{};
    machines::roland::Articulation roland{};
};

/**
 * Modern Mode creative parameter block (maps 1-to-1 to vde_modern_param_t in vde_c_api.h).
 * Never mutates Original Mode presets; evaluated only when mode == EngineMode::Modern
 * (except bypassElectronics which also supports offline calibration diagnostics).
 */
struct ModernParams {
    float pitchSemitones    = 0.0f;   // [-48, +48]
    float attackMs          = 0.0f;   // [0, 200] (additive offset)
    float decayScale        = 1.0f;   // [0.05, 6.0]
    float sustainLevel      = 0.0f;   // [0, 1]
    float releaseMs         = 40.0f;  // [1, 2000]
    float pitchEnvSemitones = 0.0f;   // [-48, +48] additive sweep
    float transientShaper   = 0.0f;   // [-1, +1]
    float noiseLevel        = 1.0f;   // [0, 2]
    float modalBalance      = 1.0f;   // [0, 2]
    float harmonicBalance   = 1.0f;   // [0, 2]
    float fmAmount          = 1.0f;   // [0, 2]
    float resonance         = 0.0f;   // [0, 1] additive filter resonance
    float damping           = 0.0f;   // [0, 1] additive HF damping
    float saturation        = 0.0f;   // [0, 1]
    float softClip          = 0.0f;   // [0, 1]
    float hardClip          = 0.0f;   // [0, 1]
    float bitDepth          = 0.0f;   // 0 = native DAC; else [4, 24]
    float clockHz           = 0.0f;   // 0 = native clock; else [2000, 96000]
    bool  reverse           = false;
    float pan               = 0.0f;   // [-1, +1]
    float stereoWidth       = 0.35f;  // [0, 1]
    float velocitySens      = 0.75f;  // [0, 1]
    float glideMs           = 0.0f;   // [0, 250]
    float morphAmount       = 0.0f;   // [0, 1]
    int   morphTargetId     = -1;
    float layerMix          = 0.0f;   // [0, 1]
    int   layerPresetId     = -1;
    bool  bypassElectronics = false;

    ModernParams sanitized() const noexcept {
        ModernParams s{};
        s.pitchSemitones    = clampf(pitchSemitones, -48.0f, 48.0f);
        s.attackMs          = clampf(attackMs, 0.0f, 200.0f);
        s.decayScale        = clampf(decayScale, 0.05f, 6.0f);
        s.sustainLevel      = clampf(sustainLevel, 0.0f, 1.0f);
        s.releaseMs         = clampf(releaseMs, 2.0f, 2000.0f);
        s.pitchEnvSemitones = clampf(pitchEnvSemitones, -48.0f, 48.0f);
        s.transientShaper   = clampf(transientShaper, -1.0f, 1.0f);
        s.noiseLevel        = clampf(noiseLevel, 0.0f, 2.0f);
        s.modalBalance      = clampf(modalBalance, 0.0f, 2.0f);
        s.harmonicBalance   = clampf(harmonicBalance, 0.0f, 2.0f);
        s.fmAmount          = clampf(fmAmount, 0.0f, 2.0f);
        s.resonance         = clampf(resonance, 0.0f, 1.0f);
        s.damping           = clampf(damping, 0.0f, 1.0f);
        s.saturation        = clampf(saturation, 0.0f, 1.0f);
        s.softClip          = clampf(softClip, 0.0f, 1.0f);
        s.hardClip          = clampf(hardClip, 0.0f, 1.0f);
        s.bitDepth          = (std::isfinite(bitDepth) && bitDepth >= 4.0f) ? clampf(bitDepth, 4.0f, 24.0f) : 0.0f;
        s.clockHz           = (std::isfinite(clockHz) && clockHz >= 100.0f) ? clampf(clockHz, 2000.0f, 96000.0f) : 0.0f;
        s.reverse           = reverse;
        s.pan               = clampf(pan, -1.0f, 1.0f);
        s.stereoWidth       = clampf(stereoWidth, 0.0f, 1.0f);
        s.velocitySens      = clampf(velocitySens, 0.0f, 1.0f);
        s.glideMs           = clampf(glideMs, 0.0f, 500.0f);
        s.morphAmount       = clampf(morphAmount, 0.0f, 1.0f);
        s.morphTargetId     = (morphTargetId >= 0) ? morphTargetId : -1;
        s.layerMix          = clampf(layerMix, 0.0f, 1.0f);
        s.layerPresetId     = (layerPresetId >= 0) ? layerPresetId : -1;
        s.bypassElectronics = bypassElectronics;
        return s;
    }

    /**
     * Applies genre-specific production transforms (Trap, Drill, Hoodtrap, Phonk, Boom Bap,
     * 90's Digital Dancehall) as a non-destructive Modern Mode macro overlay tailored to each
     * machine (DMX / LM-2 / R-100 / TR-707 / TR-727), voice family, and choke group.
     */
    ModernParams withStyleOverlay(ModernStyle style,
                                  VoiceFamily family,
                                  MachineId machine = MachineId::DMX,
                                  ChokeGroup choke = ChokeGroup::None) const noexcept {
        ModernParams p = sanitized();
        const bool isDmx    = (machine == MachineId::DMX);
        const bool isLm2    = (machine == MachineId::LM2);
        const bool isR100   = (machine == MachineId::R100);
        const bool isRoland = isRolandMachine(machine);
        const bool isHat    = (family == VoiceFamily::CymbalHiHat && choke == ChokeGroup::HiHat);

        auto setBitIfDefault = [&](float bits) noexcept {
            // Never raise bit depth above native TR-707/TR-727 8-bit/6-bit hardware resolution.
            if (!isRoland && p.bitDepth < 4.0f) p.bitDepth = bits;
        };
        auto setClockIfDefault = [&](float hz) noexcept {
            // Never upsample native TR-707/TR-727 12.5 kHz / 25 kHz hardware clocks.
            if (!(isRoland && hz >= 12500.0f) && p.clockHz <= 100.0f) p.clockHz = hz;
        };

        switch (style) {
            case ModernStyle::None:
                return p;

            case ModernStyle::Trap:
                if (family == VoiceFamily::Kick) {
                    const float pitchDrop = isR100 ? -3.5f : -2.5f;
                    const float decMult   = isDmx ? 3.0f : (isLm2 ? 2.6f : 2.1f);
                    const float susMin    = isR100 ? 0.36f : (isDmx ? 0.42f : 0.40f);
                    p.pitchSemitones    = clampf(p.pitchSemitones + pitchDrop, -48.0f, 48.0f);
                    p.pitchEnvSemitones = clampf(p.pitchEnvSemitones + (isR100 ? 6.0f : 4.5f), -48.0f, 48.0f);
                    p.decayScale        = clampf(p.decayScale * decMult, 0.05f, 6.0f);
                    p.sustainLevel      = std::max(p.sustainLevel, susMin);
                    p.harmonicBalance   = clampf(p.harmonicBalance * (isDmx ? 1.45f : 1.38f), 0.0f, 2.0f);
                    p.saturation        = clampf(p.saturation + (isR100 ? 0.34f : 0.38f), 0.0f, 1.0f);
                    p.softClip          = clampf(p.softClip + (isR100 ? 0.24f : 0.28f), 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isR100 ? 1.5f : 2.0f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.78f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.48f, -1.0f, 1.0f);
                    p.noiseLevel      = clampf(p.noiseLevel * 1.18f, 0.0f, 2.0f);
                    p.hardClip        = clampf(p.hardClip + (isR100 ? 0.16f : 0.22f), 0.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    if (isHat) {
                        p.decayScale      = clampf(p.decayScale * 0.52f, 0.05f, 6.0f);
                        p.pitchSemitones  = clampf(p.pitchSemitones + 3.0f, -48.0f, 48.0f);
                        p.transientShaper = clampf(p.transientShaper + 0.25f, -1.0f, 1.0f);
                        p.damping         = clampf(p.damping + 0.08f, 0.0f, 1.0f);
                    } else {
                        p.decayScale      = clampf(p.decayScale * 0.85f, 0.05f, 6.0f);
                        p.pitchSemitones  = clampf(p.pitchSemitones + 1.5f, -48.0f, 48.0f);
                        p.damping         = clampf(p.damping + 0.12f, 0.0f, 1.0f);
                    }
                } else if (family == VoiceFamily::TomConga) {
                    p.pitchSemitones  = clampf(p.pitchSemitones - 3.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.72f, 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.22f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::WoodRim) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.70f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.42f, -1.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.18f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Metallic) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 1.5f, -48.0f, 48.0f);
                    p.fmAmount        = clampf(p.fmAmount * 1.20f, 0.0f, 2.0f);
                    p.decayScale      = clampf(p.decayScale * 0.80f, 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.22f, 0.0f, 1.0f);
                } else { // Shaker
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.68f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.20f, -1.0f, 1.0f);
                }
                break;

            case ModernStyle::Drill:
                if (family == VoiceFamily::Kick) {
                    const float pitchDrop = isR100 ? -3.0f : -2.0f;
                    const float decMult   = isDmx ? 3.1f : (isLm2 ? 2.7f : 2.2f);
                    const float susMin    = isR100 ? 0.38f : (isDmx ? 0.44f : 0.42f);
                    p.pitchSemitones    = clampf(p.pitchSemitones + pitchDrop, -48.0f, 48.0f);
                    p.pitchEnvSemitones = clampf(p.pitchEnvSemitones + (isR100 ? 10.0f : 8.8f), -48.0f, 48.0f);
                    p.decayScale        = clampf(p.decayScale * decMult, 0.05f, 6.0f);
                    p.sustainLevel      = std::max(p.sustainLevel, susMin);
                    p.glideMs           = std::max(p.glideMs, 48.0f);
                    p.saturation        = clampf(p.saturation + (isDmx ? 0.48f : 0.43f), 0.0f, 1.0f);
                    p.hardClip          = clampf(p.hardClip + (isR100 ? 0.18f : 0.22f), 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::WoodRim) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isR100 ? 2.5f : 3.5f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.65f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.58f, -1.0f, 1.0f);
                    p.noiseLevel      = clampf(p.noiseLevel * 1.15f, 0.0f, 2.0f);
                    p.hardClip        = clampf(p.hardClip + 0.24f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 3.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.68f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.45f, -1.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.18f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    if (isHat) {
                        p.pitchSemitones  = clampf(p.pitchSemitones + 2.0f, -48.0f, 48.0f);
                        p.decayScale      = clampf(p.decayScale * 0.38f, 0.05f, 6.0f);
                        p.damping         = clampf(p.damping + 0.26f, 0.0f, 1.0f);
                        p.transientShaper = clampf(p.transientShaper + 0.30f, -1.0f, 1.0f);
                    } else {
                        p.decayScale      = clampf(p.decayScale * 0.78f, 0.05f, 6.0f);
                        p.damping         = clampf(p.damping + 0.22f, 0.0f, 1.0f);
                    }
                } else if (family == VoiceFamily::TomConga) {
                    p.pitchSemitones  = clampf(p.pitchSemitones - 2.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.60f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.35f, -1.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.16f, 0.0f, 1.0f);
                } else { // Metallic / Shaker
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.62f, 0.05f, 6.0f);
                    p.damping         = clampf(p.damping + 0.20f, 0.0f, 1.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.25f, -1.0f, 1.0f);
                }
                break;

            case ModernStyle::Hoodtrap:
                if (family == VoiceFamily::Kick) {
                    p.pitchSemitones    = clampf(p.pitchSemitones + (isR100 ? -2.0f : -1.5f), -48.0f, 48.0f);
                    p.pitchEnvSemitones = clampf(p.pitchEnvSemitones + 7.0f, -48.0f, 48.0f);
                    p.decayScale        = clampf(p.decayScale * (isDmx ? 1.65f : (isLm2 ? 1.45f : 1.25f)), 0.05f, 6.0f);
                    p.transientShaper   = clampf(p.transientShaper + 0.52f, -1.0f, 1.0f);
                    p.saturation        = clampf(p.saturation + 0.30f, 0.0f, 1.0f);
                    p.hardClip          = clampf(p.hardClip + (isR100 ? 0.38f : 0.45f), 0.0f, 1.0f);
                    if (isR100) p.damping = clampf(p.damping + 0.14f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 4.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.62f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.48f, -1.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.38f, 0.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.26f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::WoodRim) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 4.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.58f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.50f, -1.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.32f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isHat ? 4.0f : 2.0f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * (isHat ? 0.45f : 0.72f), 0.05f, 6.0f);
                    p.hardClip        = clampf(p.hardClip + (isHat ? 0.18f : 0.12f), 0.0f, 1.0f);
                    setClockIfDefault(18500.0f);
                } else { // TomConga / Metallic / Shaker
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.68f, 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.28f, 0.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.20f, 0.0f, 1.0f);
                    setClockIfDefault(18500.0f);
                }
                break;

            case ModernStyle::Phonk:
                if (family == VoiceFamily::Metallic) {
                    p.fmAmount        = clampf(p.fmAmount * 1.50f, 0.0f, 2.0f);
                    p.decayScale      = clampf(p.decayScale * 1.25f, 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.52f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.38f, 0.0f, 1.0f);
                    setBitIfDefault(9.0f);
                    setClockIfDefault(16500.0f);
                } else if (family == VoiceFamily::Kick) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isR100 ? -2.5f : -2.0f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * (isDmx ? 1.85f : (isLm2 ? 1.65f : 1.45f)), 0.05f, 6.0f);
                    p.sustainLevel    = std::max(p.sustainLevel, 0.20f);
                    p.saturation      = clampf(p.saturation + 0.56f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.40f, 0.0f, 1.0f);
                    setBitIfDefault(9.5f);
                    setClockIfDefault(16500.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 1.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.78f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.35f, -1.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.42f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.28f, 0.0f, 1.0f);
                    setBitIfDefault(9.0f);
                    setClockIfDefault(16500.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isHat ? 2.5f : 0.0f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * (isHat ? 0.55f : 0.78f), 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.28f, 0.0f, 1.0f);
                    setBitIfDefault(9.0f);
                    setClockIfDefault(16500.0f);
                } else { // TomConga / WoodRim / Shaker
                    p.pitchSemitones  = clampf(p.pitchSemitones - 1.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.75f, 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.35f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.24f, 0.0f, 1.0f);
                    setBitIfDefault(9.0f);
                    setClockIfDefault(16500.0f);
                }
                break;

            case ModernStyle::BoomBap: {
                // Authentic SP-1200 / MPC60 repitch dust: keep DMX gritty below native 20.2 kHz
                const float bbClockHz = isDmx ? 18500.0f : 26040.0f;
                setBitIfDefault(12.0f);
                setClockIfDefault(bbClockHz);
                if (family == VoiceFamily::Kick) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isDmx ? -1.5f : -2.0f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 1.05f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.38f, -1.0f, 1.0f);
                    p.damping         = clampf(p.damping + 0.22f, 0.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.34f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.26f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isR100 ? -2.0f : -1.5f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.90f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.35f, -1.0f, 1.0f);
                    p.noiseLevel      = clampf(p.noiseLevel * 1.12f, 0.0f, 2.0f);
                    p.damping         = clampf(p.damping + 0.18f, 0.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.30f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.24f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isHat ? -2.0f : -1.5f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * (isHat ? 0.68f : 0.82f), 0.05f, 6.0f);
                    p.damping         = clampf(p.damping + 0.26f, 0.0f, 1.0f);
                } else { // Clap / TomConga / WoodRim / Metallic / Shaker
                    p.pitchSemitones  = clampf(p.pitchSemitones - 2.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.82f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.24f, -1.0f, 1.0f);
                    p.damping         = clampf(p.damping + 0.22f, 0.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.22f, 0.0f, 1.0f);
                }
                break;
            }

            case ModernStyle::Dancehall90s: {
                // 90's Digital Dancehall (Steely & Clevie / King Jammy / Penthouse / Madhouse / Dave Kelly)
                // Round chest-punching yard kick, high-pitched cracking digital snare, cutting rims/timbales,
                // swept digital tom zaps, bright cutting cowbell & tight ticking 12-bit/24 kHz hats.
                const float dhClockHz = isDmx ? 20200.0f : 24000.0f;
                setBitIfDefault(12.0f);
                setClockIfDefault(dhClockHz);
                if (family == VoiceFamily::Kick) {
                    const float pitchShift = isR100 ? -1.0f : 0.5f;
                    const float decMult    = isDmx ? 1.35f : (isLm2 ? 1.22f : 0.96f);
                    p.pitchSemitones    = clampf(p.pitchSemitones + pitchShift, -48.0f, 48.0f);
                    p.pitchEnvSemitones = clampf(p.pitchEnvSemitones + 8.0f, -48.0f, 48.0f);
                    p.decayScale        = clampf(p.decayScale * decMult, 0.05f, 6.0f);
                    p.harmonicBalance   = clampf(p.harmonicBalance * 1.25f, 0.0f, 2.0f);
                    p.transientShaper   = clampf(p.transientShaper + 0.42f, -1.0f, 1.0f);
                    p.saturation        = clampf(p.saturation + 0.34f, 0.0f, 1.0f);
                    p.softClip          = clampf(p.softClip + 0.26f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare) {
                    const float snPitch = isLm2 ? 4.5f : (isDmx ? 3.5f : 2.5f);
                    p.pitchSemitones  = clampf(p.pitchSemitones + snPitch, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.72f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.52f, -1.0f, 1.0f);
                    p.noiseLevel      = clampf(p.noiseLevel * 1.22f, 0.0f, 2.0f);
                    p.saturation      = clampf(p.saturation + 0.28f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.20f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::WoodRim) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isR100 ? 2.0f : 3.0f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.78f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.58f, -1.0f, 1.0f);
                    p.resonance       = clampf(p.resonance + 0.18f, 0.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.26f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::TomConga) {
                    p.pitchSemitones    = clampf(p.pitchSemitones + 2.5f, -48.0f, 48.0f);
                    p.pitchEnvSemitones = clampf(p.pitchEnvSemitones + 9.0f, -48.0f, 48.0f);
                    p.decayScale        = clampf(p.decayScale * 0.70f, 0.05f, 6.0f);
                    p.transientShaper   = clampf(p.transientShaper + 0.35f, -1.0f, 1.0f);
                    p.saturation        = clampf(p.saturation + 0.24f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.76f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.38f, -1.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.24f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Metallic) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.0f, -48.0f, 48.0f);
                    p.fmAmount        = clampf(p.fmAmount * 1.25f, 0.0f, 2.0f);
                    p.decayScale      = clampf(p.decayScale * 0.82f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.32f, -1.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.30f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + (isHat ? 2.0f : 1.5f), -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * (isHat ? 0.56f : 0.80f), 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + (isHat ? 0.30f : 0.15f), -1.0f, 1.0f);
                } else { // Shaker
                    p.pitchSemitones  = clampf(p.pitchSemitones + 1.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.72f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.25f, -1.0f, 1.0f);
                }
                break;
            }
        }
        return p;
    }
};

/** Returns true when two presets share an acoustically compatible morphing topology. */
inline bool arePresetsMorphCompatible(const DrumPreset& a, const DrumPreset& b) noexcept {
    if (a.family == b.family) return true;
    const auto isMembrane = [](VoiceFamily f) noexcept {
        return f == VoiceFamily::Kick || f == VoiceFamily::TomConga;
    };
    const auto isSnareLike = [](VoiceFamily f) noexcept {
        return f == VoiceFamily::Snare || f == VoiceFamily::Clap || f == VoiceFamily::WoodRim;
    };
    const auto isMetalShaker = [](VoiceFamily f) noexcept {
        return f == VoiceFamily::CymbalHiHat || f == VoiceFamily::Metallic || f == VoiceFamily::Shaker;
    };
    return (isMembrane(a.family) && isMembrane(b.family)) ||
           (isSnareLike(a.family) && isSnareLike(b.family)) ||
           (isMetalShaker(a.family) && isMetalShaker(b.family));
}

/**
 * Smoothly morphs acoustic and electronic parameters between two DrumPresets (t in [0, 1]).
 * Preserves the primary preset's identity and choke group while smoothly blending
 * resonances, pitch envelopes, noise bands, FM, collisions, waveguide, and electronics.
 */
inline DrumPreset morphPresets(const DrumPreset& a, const DrumPreset& b, float amount) noexcept {
    const float t = clampf(amount, 0.0f, 1.0f);
    if (t <= 1.0e-4f) return a;
    if (t >= 0.9999f) {
        DrumPreset out = b;
        out.id         = a.id;
        out.chokeGroup = a.chokeGroup;
        if (isRolandMachine(a.machine) || isRolandMachine(b.machine)) {
            out.machine = a.machine;
        }
        return out;
    }

    DrumPreset out = a;
    out.baseFreqHz       = lerpf(a.baseFreqHz,       b.baseFreqHz,       t);
    out.pitchFastSt      = lerpf(a.pitchFastSt,      b.pitchFastSt,      t);
    out.pitchFastTauMs   = lerpf(a.pitchFastTauMs,   b.pitchFastTauMs,   t);
    out.pitchSlowSt      = lerpf(a.pitchSlowSt,      b.pitchSlowSt,      t);
    out.pitchSlowTauMs   = lerpf(a.pitchSlowTauMs,   b.pitchSlowTauMs,   t);
    out.attackMs         = lerpf(a.attackMs,         b.attackMs,         t);
    out.decayMs          = lerpf(a.decayMs,          b.decayMs,          t);
    out.releaseMs        = lerpf(a.releaseMs,        b.releaseMs,        t);
    out.outputGain       = lerpf(a.outputGain,       b.outputGain,       t);
    out.damping          = lerpf(a.damping,          b.damping,          t);
    out.modalMix         = lerpf(a.modalMix,         b.modalMix,         t);
    out.harmonicMix      = lerpf(a.harmonicMix,      b.harmonicMix,      t);
    out.bodyCoupling     = lerpf(a.bodyCoupling,     b.bodyCoupling,     t);
    out.shellFreqRatio   = lerpf(a.shellFreqRatio,   b.shellFreqRatio,   t);
    out.shellDecayMult   = lerpf(a.shellDecayMult,   b.shellDecayMult,   t);
    out.fmRatio          = lerpf(a.fmRatio,          b.fmRatio,          t);
    out.fmIndex          = lerpf(a.fmIndex,          b.fmIndex,          t);
    out.fmFeedback       = lerpf(a.fmFeedback,       b.fmFeedback,       t);
    out.fmDecayMs        = lerpf(a.fmDecayMs,        b.fmDecayMs,        t);
    out.fmMix            = lerpf(a.fmMix,            b.fmMix,            t);
    out.metallicPulse    = lerpf(a.metallicPulse,    b.metallicPulse,    t);
    out.cymbalRingMix    = lerpf(a.cymbalRingMix,    b.cymbalRingMix,    t);
    out.cymbalPlateMix   = lerpf(a.cymbalPlateMix,   b.cymbalPlateMix,   t);
    out.transientLevel   = lerpf(a.transientLevel,   b.transientLevel,   t);
    out.transientDecayMs = lerpf(a.transientDecayMs, b.transientDecayMs, t);
    out.transientCutoffHz = lerpf(a.transientCutoffHz, b.transientCutoffHz, t);
    out.noiseLowHz       = lerpf(a.noiseLowHz,       b.noiseLowHz,       t);
    out.noiseLowQ        = lerpf(a.noiseLowQ,        b.noiseLowQ,        t);
    out.noiseLowGain     = lerpf(a.noiseLowGain,     b.noiseLowGain,     t);
    out.noiseMidHz       = lerpf(a.noiseMidHz,       b.noiseMidHz,       t);
    out.noiseMidQ        = lerpf(a.noiseMidQ,        b.noiseMidQ,        t);
    out.noiseMidGain     = lerpf(a.noiseMidGain,     b.noiseMidGain,     t);
    out.noiseHighHz      = lerpf(a.noiseHighHz,      b.noiseHighHz,      t);
    out.noiseHighQ       = lerpf(a.noiseHighQ,       b.noiseHighQ,       t);
    out.noiseHighGain    = lerpf(a.noiseHighGain,    b.noiseHighGain,    t);
    out.noiseDecayMs     = lerpf(a.noiseDecayMs,     b.noiseDecayMs,     t);
    out.noiseMix         = lerpf(a.noiseMix,         b.noiseMix,         t);
    out.clapBurstDecayMs = lerpf(a.clapBurstDecayMs, b.clapBurstDecayMs, t);
    out.clapTailDecayMs  = lerpf(a.clapTailDecayMs,  b.clapTailDecayMs,  t);
    out.clapCount        = std::max(a.clapCount, b.clapCount);
    for (size_t i = 0; i < 5u; ++i) {
        out.clapOffsetsMs[i] = lerpf(a.clapOffsetsMs[i], b.clapOffsetsMs[i], t);
        out.clapGains[i]     = lerpf(a.clapGains[i],     b.clapGains[i],     t);
    }
    out.reverbMix        = lerpf(a.reverbMix,        b.reverbMix,        t);
    out.reverbDecayMs    = lerpf(a.reverbDecayMs,    b.reverbDecayMs,    t);
    out.reverbDampHz     = lerpf(a.reverbDampHz,     b.reverbDampHz,     t);
    out.reverbGateMs     = lerpf(a.reverbGateMs,     b.reverbGateMs,     t);
    out.collisionProb    = lerpf(a.collisionProb,    b.collisionProb,    t);
    out.collisionDecayMs = lerpf(a.collisionDecayMs, b.collisionDecayMs, t);
    out.waveguideFeedback = lerpf(a.waveguideFeedback, b.waveguideFeedback, t);
    out.waveguideDampHz  = lerpf(a.waveguideDampHz,  b.waveguideDampHz,  t);
    out.fastDecayMs      = lerpf(a.fastDecayMs,      b.fastDecayMs,      t);
    out.fastDecayMix     = lerpf(a.fastDecayMix,     b.fastDecayMix,     t);
    out.epromGateMs      = lerpf(a.epromGateMs,      b.epromGateMs,      t);
    out.eq1Hz            = lerpf(a.eq1Hz,            b.eq1Hz,            t);
    out.eq1Q             = lerpf(a.eq1Q,             b.eq1Q,             t);
    out.eq1Db            = lerpf(a.eq1Db,            b.eq1Db,            t);
    out.eq2Hz            = lerpf(a.eq2Hz,            b.eq2Hz,            t);
    out.eq2Q             = lerpf(a.eq2Q,             b.eq2Q,             t);
    out.eq2Db            = lerpf(a.eq2Db,            b.eq2Db,            t);
    out.eqHighHz         = lerpf(a.eqHighHz,         b.eqHighHz,         t);
    out.eqHighDb         = lerpf(a.eqHighDb,         b.eqHighDb,         t);
    out.postHpfHz        = lerpf(a.postHpfHz,        b.postHpfHz,        t);
    out.hatBodyHz = lerpf(a.hatBodyHz > 0.0f ? a.hatBodyHz : b.hatBodyHz,
                         b.hatBodyHz > 0.0f ? b.hatBodyHz : a.hatBodyHz, t);
    out.hatBodyGain = lerpf(a.hatBodyGain, b.hatBodyGain, t);
    out.hatBodyDecayMs = lerpf(a.hatBodyDecayMs, b.hatBodyDecayMs, t);
    out.fixedNoiseAirBandwidth = t < 0.5f ? a.fixedNoiseAirBandwidth : b.fixedNoiseAirBandwidth;
    for (size_t i = 0; i < 10u; ++i) {
        out.melEqDb[i]   = lerpf(a.melEqDb[i],       b.melEqDb[i],       t);
    }
    out.tiltHz           = lerpf(a.tiltHz,           b.tiltHz,           t);
    out.tiltStartDb      = lerpf(a.tiltStartDb,      b.tiltStartDb,      t);
    out.tiltEndDb        = lerpf(a.tiltEndDb,        b.tiltEndDb,        t);
    out.tiltTauMs        = lerpf(a.tiltTauMs,        b.tiltTauMs,        t);
    out.envT0Ms          = lerpf(a.envT0Ms,          b.envT0Ms,          t);
    out.envDb0           = lerpf(a.envDb0,           b.envDb0,           t);
    out.envT1Ms          = lerpf(a.envT1Ms,          b.envT1Ms,          t);
    out.envDb1           = lerpf(a.envDb1,           b.envDb1,           t);
    out.envT2Ms          = lerpf(a.envT2Ms,          b.envT2Ms,          t);
    out.envDb2           = lerpf(a.envDb2,           b.envDb2,           t);
    out.envT3Ms          = lerpf(a.envT3Ms,          b.envT3Ms,          t);
    out.envDb3           = lerpf(a.envDb3,           b.envDb3,           t);

    out.modalCount = std::max(a.modalCount, b.modalCount);
    if (isRolandMachine(a.machine) || isRolandMachine(b.machine)) {
        out.roland.whistleMix = lerpf(a.roland.whistleMix, b.roland.whistleMix, t);
        out.roland.toothDepth = lerpf(a.roland.toothDepth, b.roland.toothDepth, t);
        const float longWeight = lerpf(a.roland.longWhistle * a.roland.whistleMix,
                                       b.roland.longWhistle * b.roland.whistleMix, t);
        out.roland.longWhistle = out.roland.whistleMix > 0.0f ? longWeight / out.roland.whistleMix : 0.0f;
        for (size_t i = 0; i < out.roland.strikes.size(); ++i) {
            const auto& left = a.roland.strikes[i];
            const auto& right = b.roland.strikes[i];
            auto& dst = out.roland.strikes[i];
            if (left.gain == 0.0f) dst = right;
            else if (right.gain > 0.0f) {
                dst.hz = lerpf(left.hz, right.hz, t);
                dst.peakMs = lerpf(left.peakMs, right.peakMs, t);
                dst.t60Ms = lerpf(left.t60Ms, right.t60Ms, t);
            }
            dst.gain = lerpf(left.gain, right.gain, t);
        }
    }
    for (size_t i = 0; i < DrumPreset::kPresetMaxModes; ++i) {
        out.modes[i].freqRatio = lerpf(a.modes[i].freqRatio, b.modes[i].freqRatio, t);
        out.modes[i].amplitude = lerpf(a.modes[i].amplitude, b.modes[i].amplitude, t);
        out.modes[i].decayMult = lerpf(a.modes[i].decayMult, b.modes[i].decayMult, t);
        out.modes[i].phaseRad  = lerpf(a.modes[i].phaseRad,  b.modes[i].phaseRad,  t);
    }

    // Blend electronics clock, filter cutoff/resonance, LM-2 CV, R-100 presence, drive & asymmetry
    out.electronics.machine          = (t < 0.5f) ? a.electronics.machine : b.electronics.machine;
    out.electronics.rolandBitDepth   = (t < 0.5f) ? a.electronics.rolandBitDepth : b.electronics.rolandBitDepth;
    out.electronics.hasDynamicFilterEnv = (t < 0.5f) ? a.electronics.hasDynamicFilterEnv : b.electronics.hasDynamicFilterEnv;
    out.electronics.clockHz          = lerpf(a.electronics.clockHz,          b.electronics.clockHz,          t);
    out.electronics.filterCutoffHz   = lerpf(a.electronics.filterCutoffHz,   b.electronics.filterCutoffHz,   t);
    out.electronics.filterResonance  = lerpf(a.electronics.filterResonance,  b.electronics.filterResonance,  t);
    out.electronics.filterEnvPeakHz  = lerpf(a.electronics.filterEnvPeakHz,  b.electronics.filterEnvPeakHz,  t);
    out.electronics.filterEnvDecayMs = lerpf(a.electronics.filterEnvDecayMs, b.electronics.filterEnvDecayMs, t);
    out.electronics.vcaDrive         = lerpf(a.electronics.vcaDrive,         b.electronics.vcaDrive,         t);
    out.electronics.analogAsymmetry  = lerpf(a.electronics.analogAsymmetry,  b.electronics.analogAsymmetry,  t);
    out.electronics.r100PresenceDb   = lerpf(a.electronics.r100PresenceDb,   b.electronics.r100PresenceDb,   t);
    return out;
}

} // namespace vde
