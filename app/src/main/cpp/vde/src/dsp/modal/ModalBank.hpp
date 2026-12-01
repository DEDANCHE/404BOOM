#pragma once

#include "../../core/Types.hpp"
#include "../../core/MathUtils.hpp"
#include "../resonators/Resonators.hpp"
#include <algorithm>
#include <array>

namespace vde::dsp {

struct ModeSpec {
    float freqRatio = 1.0f;   // Relative to voice base frequency
    float amplitude = 0.5f;   // Initial strike / excitation gain
    float decayMult = 1.0f;   // Relative to voice base decay T60
    float phaseRad  = 0.0f;   // Initial phase on strike
};

/**
 * Adaptive modal synthesis bank (up to kMaxModalModes = 16 modes).
 * Automatically respects a CPU mode budget and skips above-Nyquist modes cleanly.
 */
template <size_t MaxModes = kMaxModalModes>
class ModalBank final {
public:
    void reset() noexcept {
        for (size_t i = 0; i < MaxModes; ++i) {
            resonators_[i].reset();
            active_[i] = false;
        }
        activeModes_ = 0;
    }

    void configureAndStrike(const ModeSpec* specs, size_t numModes,
                            float baseFreqHz, float baseDecaySec,
                            float damping01, float strikeGain,
                            float sampleRate, size_t cpuBudgetModes = MaxModes) noexcept {
        const float sr = clampSampleRate(sampleRate);
        const size_t limit = (cpuBudgetModes < MaxModes) ? cpuBudgetModes : MaxModes;
        activeModes_ = (numModes < limit) ? numModes : limit;
        const float damp = clampf(damping01, 0.0f, 1.0f);
        const float nyquistGuard = sr * 0.46f;

        for (size_t i = 0; i < activeModes_; ++i) {
            const float f = baseFreqHz * specs[i].freqRatio;
            resonators_[i].reset();
            if (!std::isfinite(f) || f < 18.0f || f >= nyquistGuard) {
                active_[i] = false;
                continue;
            }
            // Only damp modes above the fundamental (protects sub-modes with freqRatio < 1.0)
            const float aboveFund = std::max(0.0f, specs[i].freqRatio - 1.0f);
            const float hfDamp = 1.0f / (1.0f + damp * aboveFund * 1.35f);
            const float t60 = clampf(baseDecaySec * specs[i].decayMult * hfDamp, 0.004f, 8.0f);
            resonators_[i].configure(f, t60, sr, specs[i].amplitude);
            resonators_[i].strike(specs[i].amplitude * strikeGain, specs[i].phaseRad);
            active_[i] = true;
        }
        for (size_t i = activeModes_; i < MaxModes; ++i) {
            active_[i] = false;
        }
    }

    float process(float exciter) noexcept {
        const float exc = sanitizeFinite(exciter);
        float sum = 0.0f;
        for (size_t i = 0; i < activeModes_; ++i) {
            if (!active_[i]) continue;
            sum += resonators_[i].process(exc);
        }
        return sanitizeFinite(sum);
    }

    size_t activeModes() const noexcept { return activeModes_; }

private:
    std::array<SecondOrderResonator, MaxModes> resonators_{};
    std::array<bool, MaxModes>                 active_{};
    size_t activeModes_ = 0;
};

} // namespace vde::dsp
