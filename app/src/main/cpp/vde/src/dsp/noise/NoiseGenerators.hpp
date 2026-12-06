#pragma once

#include "../../core/DeterministicRng.hpp"
#include "../../core/MathUtils.hpp"
#include "../filters/TptFilters.hpp"
#include <array>

namespace vde::dsp {

/**
 * Deterministic white + Paul Kellet pink noise generator.
 * Note: Paul Kellet coefficients are calibrated for 44.1/48 kHz and remain smoothly
 * pink (-3 dB/oct) across the audible spectrum at 88.2/96 kHz.
 */
class WhitePinkNoise final {
public:
    void reset(uint64_t seed) noexcept {
        rng_.reseed(seed);
        b0_ = b1_ = b2_ = b3_ = b4_ = b5_ = b6_ = 0.0f;
    }

    float nextWhite() noexcept {
        return rng_.nextBipolar();
    }

    float nextPink() noexcept {
        const float w = rng_.nextBipolar();
        b0_ = flushDenormal(0.99886f * b0_ + w * 0.0555179f);
        b1_ = flushDenormal(0.99332f * b1_ + w * 0.0750759f);
        b2_ = flushDenormal(0.96900f * b2_ + w * 0.1538520f);
        b3_ = flushDenormal(0.86650f * b3_ + w * 0.3104856f);
        b4_ = flushDenormal(0.55000f * b4_ + w * 0.5329522f);
        b5_ = flushDenormal(-0.7616f * b5_ - w * 0.0168980f);
        const float pink = (b0_ + b1_ + b2_ + b3_ + b4_ + b5_ + b6_ + w * 0.5362f) * 0.18f;
        b6_ = w * 0.115926f;
        return sanitizeFinite(pink);
    }

    DeterministicRng& rng() noexcept { return rng_; }

private:
    DeterministicRng rng_{};
    float b0_ = 0.0f, b1_ = 0.0f, b2_ = 0.0f, b3_ = 0.0f;
    float b4_ = 0.0f, b5_ = 0.0f, b6_ = 0.0f;
};

/**
 * 3-band dynamic spectral noise generator for snare wires, cymbal sizzle, and air transients.
 * Each band has independent center frequency, Q, and amplitude weighting.
 */
class DynamicBandNoise final {
public:
    DynamicBandNoise() noexcept {
        configure(1200.0f, 1.0f, 0.4f, 4200.0f, 1.2f, 0.7f, 8500.0f, 0.707f, 0.5f, 48000.0f);
    }

    void reset(uint64_t seed) noexcept {
        noise_.reset(seed);
        for (auto& f : bands_) f.reset();
        airBandLimit_.reset();
    }

    void configure(float fLow, float qLow, float gLow,
                   float fMid, float qMid, float gMid,
                   float fHigh, float qHigh, float gHigh,
                   float sampleRate, bool fixedAirBandwidth = false) noexcept {
        const float sr = clampSampleRate(sampleRate);
        srNoiseScale_  = std::sqrt(sr / 48000.0f);
        useAirLimit_   = fixedAirBandwidth || (sr > 52000.0f);
        if (useAirLimit_) {
            airBandLimit_.configure(20500.0f, 0.70710678f, sr);
        }
        bands_[0].configure(fLow,  qLow,  sr);
        bands_[1].configure(fMid,  qMid,  sr);
        bands_[2].configure(fHigh, qHigh, sr);
        gains_[0] = clampf(gLow,  0.0f, 4.0f);
        gains_[1] = clampf(gMid,  0.0f, 4.0f);
        gains_[2] = clampf(gHigh, 0.0f, 4.0f);
    }

    float next(float lowEnv = 1.0f, float midEnv = 1.0f, float highEnv = 1.0f) noexcept {
        const float w  = noise_.nextWhite() * srNoiseScale_;
        const float b0 = bands_[0].process(w, TptSvf::Mode::BandPass) * gains_[0] * sanitizeFinite(lowEnv);
        const float b1 = bands_[1].process(w, TptSvf::Mode::BandPass) * gains_[1] * sanitizeFinite(midEnv);
        float       b2 = bands_[2].process(w, TptSvf::Mode::HighPass);
        if (useAirLimit_) {
            b2 = airBandLimit_.process(b2, TptSvf::Mode::LowPass);
        }
        b2 *= gains_[2] * sanitizeFinite(highEnv);
        return sanitizeFinite(b0 + b1 + b2);
    }

private:
    WhitePinkNoise        noise_{};
    std::array<TptSvf, 3> bands_{};
    TptSvf                airBandLimit_{};
    std::array<float, 3>  gains_{0.4f, 0.7f, 0.5f};
    float                 srNoiseScale_ = 1.0f;
    bool                  useAirLimit_  = false;
};

/**
 * Stochastic particle collision generator (PhISEM-inspired) for tambourine jingles,
 * cabasa steel beads, and maraca/shaker grains.
 * Bounded energy and sample-rate-invariant collision rate across 44.1-96 kHz.
 */
class StochasticCollisionGen final {
public:
    void reset(uint64_t seed) noexcept {
        rng_.reseed(seed);
        systemEnergy_ = 0.0f;
        soundEnergy_  = 0.0f;
    }

    void trigger(float energy, float systemDecayMs, float collisionProb, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        systemEnergy_  = clampf(energy, 0.05f, 2.0f);
        soundEnergy_   = systemEnergy_;
        sysDecay_      = expDecayCoeff(clampf(systemDecayMs, 8.0f, 3600.0f) * 0.001f, sr);
        sndDecay_      = expDecayCoeff(0.0045f, sr);
        // Scale collision probability inversely with SR for invariant impulses/sec
        probPerSample_ = clampf(collisionProb * (48000.0f / sr), 0.0005f, 0.35f);
        impulseGain_   = std::sqrt(sr / 48000.0f);
    }

    float next() noexcept {
        if (systemEnergy_ < 1.0e-5f && soundEnergy_ < 1.0e-5f) return 0.0f;
        float impulse = 0.0f;
        if (rng_.nextFloat01() < probPerSample_) {
            const float hitAmp = systemEnergy_ * (0.45f + 0.55f * rng_.nextFloat01());
            soundEnergy_ = clampf(soundEnergy_ + hitAmp * 0.65f, 0.0f, 3.0f);
            impulse = rng_.nextBipolar() * hitAmp * impulseGain_;
        }
        const float grain = rng_.nextBipolar() * soundEnergy_ * 0.45f * impulseGain_ + impulse;
        systemEnergy_ = flushDenormal(systemEnergy_ * sysDecay_);
        soundEnergy_  = flushDenormal(soundEnergy_ * sndDecay_);
        return clampf(sanitizeFinite(grain), -3.0f, 3.0f);
    }

private:
    DeterministicRng rng_{};
    float systemEnergy_  = 0.0f;
    float soundEnergy_   = 0.0f;
    float sysDecay_      = 0.999f;
    float sndDecay_      = 0.98f;
    float probPerSample_ = 0.04f;
    float impulseGain_   = 1.0f;
};

} // namespace vde::dsp
