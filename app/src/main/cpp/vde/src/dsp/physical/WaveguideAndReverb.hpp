#pragma once

#include "../../core/MathUtils.hpp"
#include "../../core/PreallocatedBuffer.hpp"
#include "../filters/TptFilters.hpp"
#include <array>

namespace vde::dsp {

/**
 * Short fractional-delay digital waveguide with dispersion damping filter
 * for woodblocks, claves, rimshots, sidesticks, and metallic rod strikes.
 * Uses exact z^{-delaySamples} CircularDelayLine convention for accurate pitch.
 */
class ShortWaveguide final {
public:
    ShortWaveguide() noexcept {
        configure(1200.0f, 0.90f, 6000.0f, 48000.0f);
    }

    void reset() noexcept {
        delay_.clear();
        damp_.reset();
    }

    void configure(float freqHz, float feedback, float dampHz, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        const float f  = clampf(freqHz, 60.0f, sr * 0.25f);
        // Compensate ~0.5 sample average phase lag of the 1-pole loop damping filter
        delaySamples_ = clampf(sr / f - 0.5f, 2.0f, 2000.0f);
        feedback_ = clampf(feedback, -0.992f, 0.992f);
        damp_.setCutoff(dampHz, sr);
    }

    float process(float exciter) noexcept {
        const float delayed  = delay_.readFrac(delaySamples_);
        const float filtered = damp_.processLowPass(delayed);
        const float node     = sanitizeFinite(sanitizeFinite(exciter) + filtered * feedback_);
        delay_.write(node);
        return node;
    }

private:
    CircularDelayLine<2048> delay_{};
    OnePoleTpt damp_{};
    float delaySamples_ = 40.0f;
    float feedback_     = 0.90f;
};

/**
 * Procedural 4-line Hadamard FDN micro-reverb with optional 1980s gate envelope
 * (used for DMX/LM-2/R-100 handclap room tail and Kawai R-100 gated cavern snare/kick).
 * Zero allocations; mutually prime delay lengths scaled for 44.1-96 kHz.
 */
class ProceduralMicroReverb final {
public:
    ProceduralMicroReverb() noexcept {
        configure(240.0f, 6000.0f, 0.0f, 48000.0f);
    }

    void reset() noexcept {
        for (size_t i = 0; i < 4; ++i) {
            lines_[i].clear();
            damp_[i].reset();
        }
        gateCounter_ = 0;
        gateGain_    = 1.0f;
    }

    void configure(float decayMs, float dampHz, float gateMs, float sampleRate) noexcept {
        const float sr    = clampSampleRate(sampleRate);
        const float scale = sr / 48000.0f;
        // Mutually prime short room reflection delays (~5.3 ms to ~18.5 ms at 48 kHz)
        static constexpr float kBaseDelays[4] = {257.0f, 419.0f, 613.0f, 887.0f};
        const float rt60 = clampf(decayMs, 30.0f, 2500.0f) * 0.001f;
        for (size_t i = 0; i < 4; ++i) {
            delays_[i] = clampf(kBaseDelays[i] * scale, 16.0f, 2000.0f);
            const float delaySec = delays_[i] / sr;
            fb_[i] = clampf(std::pow(0.001f, delaySec / rt60), 0.1f, 0.96f);
            damp_[i].setCutoff(clampf(dampHz, 800.0f, sr * 0.42f), sr);
        }
        gateSamples_   = (gateMs > 1.0f) ? static_cast<int>(gateMs * 0.001f * sr) : 0;
        gateFadeCoeff_ = expDecayCoeff(0.012f, sr);
        gateCounter_   = 0;
        gateGain_      = 1.0f;
    }

    /** Decorrelated stereo 4-line FDN tap (all 4 prime lines contribute equally). */
    void processStereo(float input, float& outLeft, float& outRight) noexcept {
        float d[4];
        for (size_t i = 0; i < 4; ++i) {
            d[i] = damp_[i].processLowPass(lines_[i].readFrac(delays_[i])) * fb_[i];
        }
        // Orthogonal 4x4 Hadamard feedback matrix (energy-preserving factor 0.5)
        const float h0 = 0.5f * ( d[0] + d[1] + d[2] + d[3]);
        const float h1 = 0.5f * ( d[0] - d[1] + d[2] - d[3]);
        const float h2 = 0.5f * ( d[0] + d[1] - d[2] - d[3]);
        const float h3 = 0.5f * ( d[0] - d[1] - d[2] + d[3]);

        const float in = sanitizeFinite(input) * 0.5f;
        lines_[0].write(in + h0);
        lines_[1].write(in + h1);
        lines_[2].write(in + h2);
        lines_[3].write(in + h3);

        if (gateSamples_ > 0) {
            ++gateCounter_;
            if (gateCounter_ > gateSamples_) {
                gateGain_ = flushDenormal(gateGain_ * gateFadeCoeff_);
            }
        }
        const float scale = 0.36f * gateGain_;
        // Mono-compatible, near-orthogonal stereo tap (corr ~ 0.01, zero line cancellation in mono)
        outLeft  = sanitizeFinite(( 0.95f * d[0] + 0.20f * d[1] - 0.90f * d[2] + 0.20f * d[3]) * scale);
        outRight = sanitizeFinite(( 0.20f * d[0] + 0.95f * d[1] + 0.20f * d[2] - 0.90f * d[3]) * scale);
    }

    float process(float input) noexcept {
        float l = 0.0f, r = 0.0f;
        processStereo(input, l, r);
        return 0.70710678f * (l + r);
    }

private:
    std::array<CircularDelayLine<2048>, 4> lines_{};
    std::array<OnePoleTpt, 4>              damp_{};
    std::array<float, 4>                   delays_{257.0f, 419.0f, 613.0f, 887.0f};
    std::array<float, 4>                   fb_{0.7f, 0.7f, 0.7f, 0.7f};
    int   gateSamples_   = 0;
    int   gateCounter_   = 0;
    float gateFadeCoeff_ = 0.99f;
    float gateGain_      = 1.0f;
};

/**
 * 4-stage cascaded Schroeder All-Pass bronze plate dispersion diffuser.
 * Models nonlinear 2D cymbal plate wave dispersion (crisp stick impact blooming into dense
 * shimmering metallic wash) using mutually prime millisecond delays, strictly energy-conserving
 * all-pass coefficients, zero heap allocation, and 100% sample-rate invariance (44.1..96 kHz).
 */
class BronzePlateDispersion final {
public:
    void reset() noexcept {
        for (size_t i = 0; i < 4u; ++i) {
            lines_[i].clear();
        }
        damp_.reset();
    }

    void configure(float dampHz, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        // Mutually prime short plate wave travel delays (2.83 .. 9.83 ms -> fits <1024 @ 96 kHz)
        static constexpr float kDelayMs[4] = {2.83f, 4.57f, 6.91f, 9.83f};
        for (size_t i = 0; i < 4u; ++i) {
            delays_[i] = clampf(kDelayMs[i] * 0.001f * sr, 8.0f, 1000.0f);
        }
        damp_.setCutoff(clampf(dampHz, 2500.0f, std::min(16500.0f, sr * 0.42f)), sr);
        reset();
    }

    float process(float input) noexcept {
        static constexpr float kG[4] = {0.64f, -0.62f, 0.60f, -0.58f};
        float x = sanitizeFinite(input);
        for (size_t i = 0; i < 4u; ++i) {
            const float d = lines_[i].readFrac(delays_[i]);
            const float y = -kG[i] * x + d;
            lines_[i].write(flushDenormal(x + kG[i] * y));
            x = y;
        }
        return sanitizeFinite(damp_.processLowPass(x));
    }

private:
    std::array<CircularDelayLine<1024>, 4> lines_{};
    OnePoleTpt                             damp_{};
    std::array<float, 4>                   delays_{136.0f, 219.0f, 332.0f, 472.0f};
};

} // namespace vde::dsp
