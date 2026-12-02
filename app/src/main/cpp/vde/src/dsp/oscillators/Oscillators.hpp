#pragma once

#include "../../core/MathUtils.hpp"
#include <array>
#include <cmath>

namespace vde::dsp {

/** High-precision normalized phase oscillator [0, 1) supporting sine, triangle, and pulse. */
class PhaseOscillator final {
public:
    void reset(float initialPhase01 = 0.0f) noexcept {
        const float p = sanitizeFinite(initialPhase01);
        phase_ = p - std::floor(p);
    }

    float nextSine(float freqHz, float sampleRate, float phaseModRad = 0.0f) noexcept {
        const float sr  = clampSampleRate(sampleRate);
        const float inc = clampf(freqHz, 0.0f, sr * 0.48f) / sr;
        const float out = std::sin(phase_ * kTwoPi + sanitizeFinite(phaseModRad));
        phase_ += inc;
        if (phase_ >= 1.0f) phase_ -= std::floor(phase_);
        return out;
    }

    float nextSquare(float freqHz, float sampleRate, float pulseWidth = 0.5f) noexcept {
        const float sr  = clampSampleRate(sampleRate);
        const float inc = clampf(freqHz, 0.0f, sr * 0.48f) / sr;
        const float pw  = clampf(pulseWidth, 0.05f, 0.95f);
        const float out = (phase_ < pw) ? 1.0f : -1.0f;
        phase_ += inc;
        if (phase_ >= 1.0f) phase_ -= std::floor(phase_);
        return out;
    }

    float nextTriangle(float freqHz, float sampleRate) noexcept {
        const float sr  = clampSampleRate(sampleRate);
        const float inc = clampf(freqHz, 0.0f, sr * 0.48f) / sr;
        const float out = 4.0f * std::fabs(phase_ - 0.5f) - 1.0f;
        phase_ += inc;
        if (phase_ >= 1.0f) phase_ -= std::floor(phase_);
        return out;
    }

private:
    float phase_ = 0.0f;
};

/** Two-operator FM / PM oscillator with self-feedback for cowbells, metallic perc, and snare clang. */
class TwoOpFmOsc final {
public:
    void reset(float carrierPhase01 = 0.0f, float modPhase01 = 0.0f) noexcept {
        carrier_.reset(carrierPhase01);
        mod_.reset(modPhase01);
        lastMod_ = 0.0f;
    }

    float next(float carrierHz, float modRatio, float fmIndexRad, float feedback, float sampleRate) noexcept {
        const float sr    = clampSampleRate(sampleRate);
        const float modHz = clampf(carrierHz * clampf(modRatio, 0.1f, 24.0f), 0.0f, sr * 0.47f);
        const float m     = mod_.nextSine(modHz, sr, lastMod_ * clampf(feedback, 0.0f, 1.5f));
        lastMod_ = m;
        return carrier_.nextSine(carrierHz, sr, m * clampf(fmIndexRad, 0.0f, 16.0f));
    }

private:
    PhaseOscillator carrier_{};
    PhaseOscillator mod_{};
    float lastMod_ = 0.0f;
};

/**
 * Inharmonic metallic partial bank (up to 8 partials, sine + soft-pulse blend)
 * for cymbals, hi-hats, rides, china cymbals, and metallic percussion.
 */
class MetallicBank final {
public:
    static constexpr size_t kMaxPartials = 8;

    void configure(const float* ratios, const float* amps, size_t count, float baseHz, float pulseMix = 0.45f) noexcept {
        count_    = (count > kMaxPartials) ? kMaxPartials : count;
        baseHz_   = clampf(baseHz, 40.0f, 12000.0f);
        pulseMix_ = clampf(pulseMix, 0.0f, 1.0f);
        for (size_t i = 0; i < count_; ++i) {
            ratios_[i] = clampf(ratios[i], 0.10f, 16.0f);
            amps_[i]   = clampf(amps[i], 0.0f, 2.0f);
        }
    }

    void reset(uint32_t seedPhaseSalt = 0u) noexcept {
        for (size_t i = 0; i < kMaxPartials; ++i) {
            const float ph = static_cast<float>((i * 37u + seedPhaseSalt * 17u) & 255u) / 256.0f;
            oscs_[i].reset(ph);
        }
    }

    float next(float pitchMult, float fmAmount, float sampleRate, float ringMix = 0.0f) noexcept {
        if (count_ == 0) return 0.0f;
        const float sr = clampSampleRate(sampleRate);
        const float pm = clampf(pitchMult, 0.05f, 16.0f);
        const float fm = clampf(fmAmount, 0.0f, 8.0f);
        const float rm = clampf(ringMix, 0.0f, 1.0f);

        float sum  = 0.0f;
        float prev = 0.0f;
        size_t activeCount = 0;
        float sVals[kMaxPartials]{};
        float fVals[kMaxPartials]{};
        float aVals[kMaxPartials]{};
        for (size_t i = 0; i < count_; ++i) {
            const float f = baseHz_ * ratios_[i] * pm;
            if (f >= sr * 0.46f) continue;
            // Anchor anti-aliasing FM/pulse taper to 48 kHz nominal frequency so 48 kHz and 96 kHz
            // produce identical harmonic spectra without ultrasonic foldback into vintage ZOH clocks
            const float fNom      = f / 48000.0f;
            const float safeFm    = fm * clampf((0.30f - fNom) / 0.18f, 0.15f, 1.0f);
            const float safePulse = pulseMix_ * clampf((0.26f - fNom) / 0.16f, 0.0f, 1.0f);
            const float s         = oscs_[i].nextSine(f, sr, prev * safeFm);
            const float p         = fastTanh(s * 3.8f);
            const float val       = lerpf(s, p, safePulse);
            prev = s;
            sum += val * amps_[i];
            sVals[activeCount] = s;
            fVals[activeCount] = f;
            aVals[activeCount] = amps_[i];
            ++activeCount;
        }
        if (activeCount == 0) return 0.0f;

        // Optional pairwise bronze ring-modulation generates 15..28 extra inharmonic sum/diff
        // partials (f_i +/- f_j) strictly band-limited below 20.5 kHz for dense metallic plate shimmer
        if (rm > 0.005f && activeCount >= 2u) {
            float ringSum = 0.0f;
            float ringW   = 0.0f;
            for (size_t i = 0; i < activeCount; ++i) {
                for (size_t j = i + 1u; j < activeCount; ++j) {
                    if (fVals[i] + fVals[j] > 20500.0f) continue;
                    const float w = aVals[i] * aVals[j];
                    ringSum += sVals[i] * sVals[j] * w;
                    ringW   += w;
                }
            }
            if (ringW > 1.0e-5f) {
                const float normRing = (ringSum / std::sqrt(ringW)) * 1.45f;
                sum = lerpf(sum, sum * 0.72f + normRing * static_cast<float>(activeCount) * 0.55f, rm);
            }
        }

        const float invN = 1.0f / static_cast<float>(activeCount);
        return sanitizeFinite(sum * invN * 2.2f);
    }

private:
    std::array<PhaseOscillator, kMaxPartials> oscs_{};
    std::array<float, kMaxPartials> ratios_{1.0f, 1.4471f, 1.6170f, 1.9265f, 2.5028f, 2.6637f, 3.184f, 3.891f};
    std::array<float, kMaxPartials> amps_{1.0f, 0.92f, 0.88f, 0.82f, 0.76f, 0.70f, 0.60f, 0.50f};
    size_t count_   = 6;
    float baseHz_   = 320.0f;
    float pulseMix_ = 0.45f;
};

} // namespace vde::dsp
