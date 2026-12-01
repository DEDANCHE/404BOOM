#pragma once

#include "../../core/MathUtils.hpp"
#include "../filters/TptFilters.hpp"

namespace vde::dsp {

/**
 * Parametric 3-band spectral shaper (low body, midrange formant, high air/presence)
 * using zero-delay TPT SVF bands for sculpting machine-specific spectral signatures.
 */
class SpectralShaper final {
public:
    void reset() noexcept {
        low_.reset();
        mid_.reset();
        high_.reset();
    }

    void configure(float lowHz, float lowGainDb,
                   float midHz, float midQ, float midGainDb,
                   float highHz, float highGainDb,
                   float sampleRate) noexcept {
        low_.configure(lowHz, 0.707f, sampleRate);
        mid_.configure(midHz, midQ, sampleRate);
        high_.configure(highHz, 0.707f, sampleRate);
        lowAmt_  = dbToLinear(clampf(lowGainDb,  -18.0f, 18.0f)) - 1.0f;
        midAmt_  = dbToLinear(clampf(midGainDb,  -18.0f, 18.0f)) - 1.0f;
        highAmt_ = dbToLinear(clampf(highGainDb, -18.0f, 18.0f)) - 1.0f;
    }

    float process(float x) noexcept {
        const float in = sanitizeFinite(x);
        const float lo = low_.process(in, TptSvf::Mode::LowPass)   * lowAmt_;
        const float mi = mid_.process(in, TptSvf::Mode::BandPass)  * midAmt_;
        const float hi = high_.process(in, TptSvf::Mode::HighPass) * highAmt_;
        return sanitizeFinite(in + lo + mi + hi);
    }

private:
    TptSvf low_{};
    TptSvf mid_{};
    TptSvf high_{};
    float lowAmt_  = 0.0f;
    float midAmt_  = 0.0f;
    float highAmt_ = 0.0f;
};

} // namespace vde::dsp
