#pragma once

#include "../core/MathUtils.hpp"
#include "../core/Types.hpp"
#include "../dsp/electronics/MachineElectronics.hpp"
#include "../dsp/modal/ModalBank.hpp"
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

    // Dedicated vintage hardware electronics stage
    dsp::electronics::ElectronicsConfig electronics{};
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

    /**
     * Applies genre-specific production transforms (Trap, Drill, Hoodtrap, Phonk, Boom Bap)
     * as a non-destructive Modern Mode macro overlay tailored to the voice family.
     */
    ModernParams withStyleOverlay(ModernStyle style, VoiceFamily family) const noexcept {
        ModernParams p = *this;
        switch (style) {
            case ModernStyle::None:
                return p;
            case ModernStyle::Trap:
                if (family == VoiceFamily::Kick) {
                    p.pitchSemitones = clampf(p.pitchSemitones - 5.0f, -48.0f, 48.0f);
                    p.decayScale     = clampf(p.decayScale * 2.4f, 0.05f, 6.0f);
                    p.sustainLevel   = std::max(p.sustainLevel, 0.35f);
                    p.harmonicBalance = clampf(p.harmonicBalance * 1.35f, 0.0f, 2.0f);
                    p.saturation     = clampf(p.saturation + 0.38f, 0.0f, 1.0f);
                    p.softClip       = clampf(p.softClip + 0.25f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 2.0f, -48.0f, 48.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.45f, -1.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.22f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    p.decayScale      = clampf(p.decayScale * 0.55f, 0.05f, 6.0f);
                    p.pitchSemitones  = clampf(p.pitchSemitones + 3.0f, -48.0f, 48.0f);
                }
                break;
            case ModernStyle::Drill:
                if (family == VoiceFamily::Kick) {
                    p.pitchSemitones  = clampf(p.pitchSemitones - 4.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 2.8f, 0.05f, 6.0f);
                    p.sustainLevel    = std::max(p.sustainLevel, 0.40f);
                    p.glideMs         = std::max(p.glideMs, 48.0f);
                    p.saturation      = clampf(p.saturation + 0.48f, 0.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.20f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::WoodRim) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 3.5f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.72f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.55f, -1.0f, 1.0f);
                } else if (family == VoiceFamily::CymbalHiHat) {
                    p.decayScale      = clampf(p.decayScale * 0.42f, 0.05f, 6.0f);
                    p.damping         = clampf(p.damping + 0.25f, 0.0f, 1.0f);
                }
                break;
            case ModernStyle::Hoodtrap:
                if (family == VoiceFamily::Kick) {
                    p.pitchSemitones  = clampf(p.pitchSemitones - 2.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 1.45f, 0.05f, 6.0f);
                    p.transientShaper = clampf(p.transientShaper + 0.50f, -1.0f, 1.0f);
                    p.hardClip        = clampf(p.hardClip + 0.42f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Snare || family == VoiceFamily::Clap) {
                    p.pitchSemitones  = clampf(p.pitchSemitones + 4.0f, -48.0f, 48.0f);
                    p.decayScale      = clampf(p.decayScale * 0.65f, 0.05f, 6.0f);
                    p.saturation      = clampf(p.saturation + 0.35f, 0.0f, 1.0f);
                } else {
                    p.clockHz = (p.clockHz > 100.0f) ? p.clockHz : 18500.0f;
                }
                break;
            case ModernStyle::Phonk:
                if (family == VoiceFamily::Metallic) {
                    p.fmAmount        = clampf(p.fmAmount * 1.45f, 0.0f, 2.0f);
                    p.saturation      = clampf(p.saturation + 0.45f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.35f, 0.0f, 1.0f);
                } else if (family == VoiceFamily::Kick) {
                    p.pitchSemitones  = clampf(p.pitchSemitones - 3.0f, -48.0f, 48.0f);
                    p.saturation      = clampf(p.saturation + 0.55f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.40f, 0.0f, 1.0f);
                } else {
                    p.bitDepth        = (p.bitDepth >= 4.0f) ? p.bitDepth : 9.0f;
                    p.clockHz         = (p.clockHz > 100.0f) ? p.clockHz : 16500.0f;
                    p.saturation      = clampf(p.saturation + 0.32f, 0.0f, 1.0f);
                }
                break;
            case ModernStyle::BoomBap:
                if (family == VoiceFamily::Kick || family == VoiceFamily::Snare) {
                    p.transientShaper = clampf(p.transientShaper + 0.30f, -1.0f, 1.0f);
                    p.saturation      = clampf(p.saturation + 0.28f, 0.0f, 1.0f);
                    p.softClip        = clampf(p.softClip + 0.22f, 0.0f, 1.0f);
                    p.bitDepth        = (p.bitDepth >= 4.0f) ? p.bitDepth : 12.0f;
                    p.clockHz         = (p.clockHz > 100.0f) ? p.clockHz : 26040.0f;
                } else {
                    p.damping         = clampf(p.damping + 0.18f, 0.0f, 1.0f);
                    p.clockHz         = (p.clockHz > 100.0f) ? p.clockHz : 26040.0f;
                }
                break;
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

    out.modalCount = std::max(a.modalCount, b.modalCount);
    for (size_t i = 0; i < DrumPreset::kPresetMaxModes; ++i) {
        out.modes[i].freqRatio = lerpf(a.modes[i].freqRatio, b.modes[i].freqRatio, t);
        out.modes[i].amplitude = lerpf(a.modes[i].amplitude, b.modes[i].amplitude, t);
        out.modes[i].decayMult = lerpf(a.modes[i].decayMult, b.modes[i].decayMult, t);
        out.modes[i].phaseRad  = lerpf(a.modes[i].phaseRad,  b.modes[i].phaseRad,  t);
    }

    // Blend electronics clock, filter cutoff/resonance, LM-2 CV, R-100 presence, drive & asymmetry
    out.electronics.machine          = (t < 0.5f) ? a.electronics.machine : b.electronics.machine;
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
