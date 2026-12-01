#pragma once

#include "MathUtils.hpp"

namespace vde {

/** One-pole exponential parameter smoother for click-free real-time automation. */
class ParamSmoother final {
public:
    void configure(float sampleRate, float smoothMs = 5.0f, float initialValue = 0.0f) noexcept {
        const float tau = clampf(smoothMs, 0.05f, 500.0f) * 0.001f;
        coeff_ = expDecayCoeff(tau, clampSampleRate(sampleRate));
        current_ = sanitizeFinite(initialValue);
        target_  = current_;
    }

    void snap(float value) noexcept {
        current_ = sanitizeFinite(value);
        target_  = current_;
    }

    void setTarget(float value) noexcept {
        target_ = sanitizeFinite(value);
    }

    float next() noexcept {
        current_ = target_ + coeff_ * (current_ - target_);
        current_ = flushDenormal(current_);
        return current_;
    }

    float current() const noexcept { return current_; }
    float target()  const noexcept { return target_; }

private:
    float coeff_   = 0.99f;
    float current_ = 0.0f;
    float target_  = 0.0f;
};

} // namespace vde
