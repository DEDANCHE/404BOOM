#pragma once

#include "../../core/MathUtils.hpp"
#include <array>
#include <cmath>

namespace vde::dsp {

/**
 * Damped sinusoidal additive partial bank with per-partial frequency-dependent decay
 * and pitch-multiplier modulation (ideal for harmonic kicks, rides, and bells).
 * Temporarily mutes partials that sweep above Nyquist without killing them permanently.
 */
template <size_t MaxPartials = 12>
class AdditiveBank final {
public:
    struct PartialSpec {
        float ratio     = 1.0f;
        float amplitude = 0.5f;
        float decaySec  = 0.25f;
        float phaseRad  = 0.0f;
    };

    void trigger(const PartialSpec* specs, size_t count, float baseFreqHz,
                 float decayScale, float sampleRate, size_t cpuBudget = MaxPartials) noexcept {
        const float sr = clampSampleRate(sampleRate);
        const size_t limit = (cpuBudget < MaxPartials) ? cpuBudget : MaxPartials;
        count_  = (count < limit) ? count : limit;
        baseHz_ = clampf(baseFreqHz, 20.0f, sr * 0.45f);
        for (size_t i = 0; i < count_; ++i) {
            ratios_[i] = clampf(specs[i].ratio, 0.10f, 32.0f);
            env_[i]    = clampf(specs[i].amplitude, 0.0f, 2.0f);
            decay_[i]  = t60Coeff(clampf(specs[i].decaySec * decayScale, 0.004f, 10.0f), sr);
            const float p = sanitizeFinite(specs[i].phaseRad);
            phase_[i]  = p - std::floor(p / kTwoPi) * kTwoPi;
        }
    }

    float next(float pitchMult, float sampleRate) noexcept {
        const float sr   = clampSampleRate(sampleRate);
        const float pm   = clampf(pitchMult, 0.05f, 16.0f);
        const float maxW = kTwoPi * 0.47f;
        float sum = 0.0f;
        for (size_t i = 0; i < count_; ++i) {
            if (env_[i] < 1.0e-5f) continue;
            const float w = kTwoPi * (baseHz_ * ratios_[i] * pm) / sr;
            if (w < maxW) {
                sum += std::sin(phase_[i]) * env_[i];
                phase_[i] += w;
                if (phase_[i] >= kTwoPi) phase_[i] -= kTwoPi;
            }
            // Decay envelope even while momentarily muted above Nyquist during fast pitch sweeps
            env_[i] = flushDenormal(env_[i] * decay_[i]);
        }
        return sanitizeFinite(sum);
    }

private:
    std::array<float, MaxPartials> ratios_{};
    std::array<float, MaxPartials> env_{};
    std::array<float, MaxPartials> decay_{};
    std::array<float, MaxPartials> phase_{};
    size_t count_ = 0;
    float baseHz_ = 100.0f;
};

} // namespace vde::dsp
