#pragma once

#include "../../core/DeterministicRng.hpp"
#include "../../core/MathUtils.hpp"
#include <array>
#include <cmath>
#include <cstdint>

namespace vde::dsp::electronics {

/**
 * AMD AM6070 8-bit Bell mu-255 15-segment piecewise-linear companding DAC.
 *
 * [DOCUMENTÉ] Used in Oberheim DMX (1981) and LinnDrum LM-2 (1982) voice cards.
 * Format: 1 sign bit + 3 chord bits (0..7) + 4 step bits (0..15).
 * Decoded magnitude in 14-bit DAC current units:
 *     mag(chord, step) = ((2 * step + 33) << chord) - 33   (range 0 .. 8031)
 * Chord 0 step 0 (+0 / -0) decodes to exact 0.0f (zero idle click/offset).
 *
 * [ESTIMÉ] Optional differential & integral nonlinearity (dnlAmount) models small
 * chord-boundary current-ladder mismatches, smooth ladder INL bow, and true bipolar
 * zero-crossing step asymmetry observed on vintage AM6070 units.
 */
class Am6070MuLawDac final {
public:
    static constexpr float kFullScaleUnits = 8031.0f;
    static constexpr float kInvFullScale   = 1.0f / kFullScaleUnits;

    void configure(float dnlAmount, uint64_t unitSeed) noexcept {
        dnlAmount_ = clampf(dnlAmount, 0.0f, 0.15f);
        DeterministicRng rng(unitSeed ^ 0xA6070DACE115ULL);
        for (size_t c = 0; c < chordBias_.size(); ++c) {
            // Subtle deterministic gain mismatch per current-steering chord ladder
            chordBias_[c] = 1.0f + rng.nextBipolar() * dnlAmount_ * 0.30f;
        }
        // True zero-crossing step error & subtle integral nonlinearity bow
        zeroCrossStep_ = rng.nextBipolar() * dnlAmount_ * 0.0035f;
        inlBow_        = rng.nextBipolar() * dnlAmount_ * 0.12f;
    }

    /** Encode normalized float [-1, +1] to 8-bit AM6070 sign-magnitude companded code. */
    static uint8_t encode(float x) noexcept {
        const float clamped = clampf(sanitizeFinite(x), -1.0f, 1.0f);
        const uint8_t signBit = (clamped < 0.0f) ? 0x80u : 0x00u;
        int mag = static_cast<int>(std::fabs(clamped) * kFullScaleUnits + 0.5f);
        if (mag > 8031) mag = 8031;

        // Add Bell mu-255 bias (33) so chord boundaries align with powers of two (64..8192)
        const int biased = mag + 33;
        uint8_t chord = 0u;
        if      (biased >= 4096) chord = 7u;
        else if (biased >= 2048) chord = 6u;
        else if (biased >= 1024) chord = 5u;
        else if (biased >=  512) chord = 4u;
        else if (biased >=  256) chord = 3u;
        else if (biased >=  128) chord = 2u;
        else if (biased >=   64) chord = 1u;
        else                     chord = 0u;

        const uint8_t step = static_cast<uint8_t>((static_cast<unsigned int>(biased) >> (chord + 1u)) & 0x0Fu);
        return static_cast<uint8_t>(signBit | (chord << 4u) | step);
    }

    /** Decode 8-bit AM6070 code back to normalized bipolar float [-1, +1]. */
    float decode(uint8_t code) const noexcept {
        const bool negative = (code & 0x80u) != 0u;
        const uint8_t chord = static_cast<uint8_t>((code >> 4u) & 0x07u);
        const uint8_t step  = static_cast<uint8_t>(code & 0x0Fu);

        const int units = (((static_cast<int>(step) << 1) + 33) << chord) - 33;
        if (units == 0) {
            // Exact hardware zero for +0 / -0 (no idle DC offset or silence step)
            return 0.0f;
        }

        float mag = static_cast<float>(units) * kInvFullScale;
        float signedOut = negative ? -mag : mag;

        if (dnlAmount_ > 1.0e-5f) {
            signedOut *= chordBias_[chord];
            // Continuous subtle ladder INL bow + bipolar zero-cross crossover glitch
            signedOut += inlBow_ * (signedOut * mag);
            signedOut += (negative ? -zeroCrossStep_ : zeroCrossStep_);
        }
        return clampf(sanitizeFinite(signedOut), -1.10f, 1.10f);
    }

    float process(float x) const noexcept {
        return decode(encode(x));
    }

private:
    float dnlAmount_     = 0.015f;
    float zeroCrossStep_ = 0.0f;
    float inlBow_        = 0.0f;
    std::array<float, 8> chordBias_{1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f};
};

/**
 * Kawai R-100 12-bit non-linear compressed PCM DAC model.
 *
 * [DOCUMENTÉ] Kawai R-100 (1986/1987) stores 12-bit non-linear compressed PCM on
 * MN234001 mask ROMs clocked around ~31.25-32 kHz.
 * [ESTIMÉ] Because Kawai's exact proprietary compression LUT is unpublished, this stage
 * models a calibrated 12-bit logarithmic companded quantizer (default mu = 15.0)
 * plus continuous R-2R ladder INL/DNL (zero discontinuity at half-scale or silence):
 * noticeably cleaner than 8-bit AM6070 while preserving the crisp 1986 12-bit punch.
 */
class KawaiR100Dac final {
public:
    static constexpr float kHalfLevels = 2047.0f; // 12-bit signed (-2047..+2047)
    static constexpr float kInvHalf    = 1.0f / kHalfLevels;

    void configure(float compandMu, float dnlAmount, uint64_t unitSeed) noexcept {
        mu_ = clampf(compandMu, 0.0f, 64.0f);
        log1pMu_ = (mu_ > 1.0e-4f) ? std::log(1.0f + mu_) : 1.0f;
        invLog1pMu_ = 1.0f / log1pMu_;
        dnlAmount_ = clampf(dnlAmount, 0.0f, 0.08f);

        DeterministicRng rng(unitSeed ^ 0x4B574952313030ULL);
        msbCrossover_ = rng.nextBipolar() * dnlAmount_ * 0.0020f;
        ladderInl_    = rng.nextBipolar() * dnlAmount_ * 0.09f;
    }

    float process(float x) const noexcept {
        const float in   = clampf(sanitizeFinite(x), -1.0f, 1.0f);
        const float sign = (in < 0.0f) ? -1.0f : 1.0f;
        const float mag  = std::fabs(in);

        float compressed = mag;
        if (mu_ > 1.0e-4f) {
            compressed = std::log(1.0f + mu_ * mag) * invLog1pMu_;
        }

        // Quantize to 12-bit signed code
        const int code = static_cast<int>(compressed * kHalfLevels + 0.5f);
        if (code == 0) {
            return 0.0f;
        }
        const float qCode = static_cast<float>(code) * kInvHalf;

        float expanded = qCode;
        if (mu_ > 1.0e-4f) {
            expanded = (std::exp(qCode * log1pMu_) - 1.0f) / mu_;
        }

        float y = sign * expanded;
        if (dnlAmount_ > 1.0e-5f) {
            // Smooth continuous R-2R ladder INL + bipolar MSB crossover error (no ±0.5 step click)
            y += ladderInl_ * (y * expanded);
            y += sign * msbCrossover_;
        }
        return clampf(sanitizeFinite(y), -1.10f, 1.10f);
    }

private:
    float mu_           = 15.0f;
    float log1pMu_      = 2.7725887f;
    float invLog1pMu_   = 0.36067376f;
    float dnlAmount_    = 0.01f;
    float msbCrossover_ = 0.0f;
    float ladderInl_    = 0.0f;
};

/**
 * Modern Mode variable bit-depth quantizer (4..24 bits).
 * Caches quantization step sizes to avoid per-sample std::pow() calls.
 * Bypasses cleanly at >= 23.5 bits. Supports optional TPDF dither.
 */
class VariableBitQuantizer final {
public:
    float process(float x, float bits, bool dither, DeterministicRng& rng) noexcept {
        const float in = sanitizeFinite(x);
        if (bits >= 23.5f) return in;
        const float b = clampf(bits, 4.0f, 24.0f);
        if (std::fabs(b - cachedBits_) > 1.0e-3f) {
            cachedBits_ = b;
            levels_     = std::pow(2.0f, b - 1.0f);
            invLevels_  = 1.0f / levels_;
        }

        float v = clampf(in, -1.0f, 1.0f) * levels_;
        if (dither) {
            v += (rng.nextFloat01() - rng.nextFloat01()) * 0.5f;
        }
        const float q = std::floor(v + 0.5f) * invLevels_;
        return clampf(sanitizeFinite(q), -1.0f, 1.0f);
    }

private:
    float cachedBits_ = -1.0f;
    float levels_     = 128.0f;
    float invLevels_  = 1.0f / 128.0f;
};

} // namespace vde::dsp::electronics
