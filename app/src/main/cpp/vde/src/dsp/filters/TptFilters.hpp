#pragma once

#include "../../core/MathUtils.hpp"
#include <cmath>

namespace vde::dsp {

/**
 * Zero-Delay Feedback (ZDF) / Topology-Preserving Transform (TPT) State Variable Filter
 * (Andrew Simper / Vadim Zavalishin trapezoidal integrator).
 * Unconditionally stable under rapid audio-rate cutoff and Q modulation.
 */
class TptSvf final {
public:
    enum class Mode : uint8_t {
        LowPass  = 0,
        BandPass = 1,
        HighPass = 2,
        Notch    = 3,
        Peak     = 4
    };

    void reset() noexcept {
        ic1eq_ = 0.0f;
        ic2eq_ = 0.0f;
    }

    void configure(float cutoffHz, float q, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        const float fc = clampf(cutoffHz, 15.0f, sr * 0.46f);
        const float qSafe = clampf(q, 0.5f, 18.0f);
        g_ = std::tan(kPi * fc / sr);
        k_ = 1.0f / qSafe;
        a1_ = 1.0f / (1.0f + g_ * (g_ + k_));
        a2_ = g_ * a1_;
        a3_ = g_ * a2_;
    }

    struct Outputs {
        float lp;
        float bp;
        float hp;
        float notch;
    };

    Outputs processAll(float v0) noexcept {
        const float in = sanitizeFinite(v0);
        const float v3 = in - ic2eq_;
        const float v1 = a1_ * ic1eq_ + a2_ * v3;
        const float v2 = ic2eq_ + a2_ * ic1eq_ + a3_ * v3;
        ic1eq_ = flushDenormal(2.0f * v1 - ic1eq_);
        ic2eq_ = flushDenormal(2.0f * v2 - ic2eq_);
        const float hp = in - k_ * v1 - v2;
        return {v2, v1, hp, in - k_ * v1};
    }

    float process(float v0, Mode mode) noexcept {
        const Outputs o = processAll(v0);
        switch (mode) {
            case Mode::LowPass:  return o.lp;
            case Mode::BandPass: return o.bp;
            case Mode::HighPass: return o.hp;
            case Mode::Notch:    return o.notch;
            case Mode::Peak:     return o.lp - o.hp;
        }
        return o.lp;
    }

private:
    float g_ = 0.1f, k_ = 1.41421356f;
    float a1_ = 1.0f, a2_ = 0.0f, a3_ = 0.0f;
    float ic1eq_ = 0.0f, ic2eq_ = 0.0f;
};

/** Simple TPT 1-pole low-pass / high-pass filter (6 dB/oct). */
class OnePoleTpt final {
public:
    void reset() noexcept { s_ = 0.0f; }

    void setCutoff(float cutoffHz, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        const float fc = clampf(cutoffHz, 10.0f, sr * 0.47f);
        const float wd = kPi * fc / sr;
        const float g  = std::tan(wd);
        G_ = g / (1.0f + g);
    }

    float processLowPass(float x) noexcept {
        const float in = sanitizeFinite(x);
        const float v = (in - s_) * G_;
        const float y = v + s_;
        s_ = flushDenormal(y + v);
        return y;
    }

    float processHighPass(float x) noexcept {
        return sanitizeFinite(x) - processLowPass(x);
    }

private:
    float G_ = 0.1f;
    float s_ = 0.0f;
};

/**
 * 4-Pole 24 dB/oct ZDF nonlinear low-pass filter modeling the Curtis CEM3320 VCF
 * used in Oberheim DMX and LinnDrum LM-2 voice cards.
 * Supports smooth audio-rate cutoff modulation (LM-2 dynamic transient CV sweep)
 * and gentle OTA/CEM inter-stage saturation.
 */
class Cem3320Filter final {
public:
    void reset() noexcept {
        s1_ = s2_ = s3_ = s4_ = 0.0f;
        lastFc_ = -1.0f;
        lastSr_ = -1.0f;
    }

    void setDrive(float drive) noexcept {
        drive_ = clampf(drive, 0.0f, 1.0f);
    }

    float process(float input, float cutoffHz, float resonance01, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        const float fc = clampf(cutoffHz, 40.0f, sr * 0.45f);
        if (std::fabs(fc - lastFc_) > 0.5f || sr != lastSr_) {
            const float g = std::tan(kPi * fc / sr);
            G_  = g / (1.0f + g);
            G2_ = G_ * G_;
            G3_ = G2_ * G_;
            G4_ = G2_ * G2_;
            lastFc_ = fc;
            lastSr_ = sr;
        }

        // CEM3320 in DMX/LM-2 runs near-zero resonance; Modern Mode allows up to self-osc edge
        const float k = clampf(resonance01, 0.0f, 0.96f) * 3.85f;
        const float S = G3_ * s1_ + G2_ * s2_ + G_ * s3_ + s4_;
        const float u = (sanitizeFinite(input) - k * S) / (1.0f + k * G4_);

        // Unity small-signal passband gain with smooth OTA saturation on hot peaks
        const float satGain = 1.0f + drive_ * 1.45f;
        const float uSat = (drive_ > 0.005f) ? (fastTanh(u * satGain) / satGain) : u;

        const float G = G_;
        auto stage = [G](float x, float& state) noexcept -> float {
            const float v = (x - state) * G;
            const float y = v + state;
            state = flushDenormal(y + v);
            return y;
        };

        const float y1 = stage(uSat, s1_);
        const float y2 = stage(y1,   s2_);
        const float y3 = stage(y2,   s3_);
        const float y4 = stage(y3,   s4_);
        return sanitizeFinite(y4 * (1.0f + k * 0.22f));
    }

private:
    float s1_ = 0.0f, s2_ = 0.0f, s3_ = 0.0f, s4_ = 0.0f;
    float G_ = 0.1f, G2_ = 0.01f, G3_ = 0.001f, G4_ = 0.0001f;
    float lastFc_ = -1.0f, lastSr_ = -1.0f;
    float drive_ = 0.12f;
};

/**
 * RBJ Audio EQ Cookbook transposed direct-form-II biquad section (Peaking / High-Shelf).
 * Zero heap allocation, exact unity bypass when |gainDb| < 0.05 dB, sample-rate invariant.
 */
class BiquadEqSection final {
public:
    void reset() noexcept {
        z1_ = 0.0f;
        z2_ = 0.0f;
    }

    void configureBypass() noexcept {
        bypass_ = true;
        b0_ = 1.0f; b1_ = 0.0f; b2_ = 0.0f;
        a1_ = 0.0f; a2_ = 0.0f;
        reset();
    }

    void configurePeak(float freqHz, float q, float gainDb, float sampleRate) noexcept {
        if (std::fabs(gainDb) < 0.05f) {
            configureBypass();
            return;
        }
        const float sr = clampSampleRate(sampleRate);
        const float fc = clampf(freqHz, 30.0f, sr * 0.45f);
        const float qSafe = clampf(q, 0.35f, 8.0f);
        const float db = clampf(gainDb, -16.0f, 16.0f);

        const float A = std::pow(10.0f, db * 0.025f);
        const float w0 = kTwoPi * fc / sr;
        const float cw = std::cos(w0);
        const float sw = std::sin(w0);
        const float alpha = sw / (2.0f * qSafe);

        const float a0 = 1.0f + alpha / A;
        const float invA0 = 1.0f / a0;
        b0_ = (1.0f + alpha * A) * invA0;
        b1_ = (-2.0f * cw) * invA0;
        b2_ = (1.0f - alpha * A) * invA0;
        a1_ = (-2.0f * cw) * invA0;
        a2_ = (1.0f - alpha / A) * invA0;
        bypass_ = false;
        reset();
    }

    void configureHighShelf(float freqHz, float gainDb, float sampleRate, float slope = 0.85f) noexcept {
        if (std::fabs(gainDb) < 0.05f) {
            configureBypass();
            return;
        }
        const float sr = clampSampleRate(sampleRate);
        const float fc = clampf(freqHz, 500.0f, sr * 0.44f);
        const float db = clampf(gainDb, -18.0f, 18.0f);
        const float S  = clampf(slope, 0.4f, 1.5f);

        const float A = std::pow(10.0f, db * 0.025f);
        const float w0 = kTwoPi * fc / sr;
        const float cw = std::cos(w0);
        const float sw = std::sin(w0);
        const float beta = std::sqrt(std::max(0.0f, (A * A + 1.0f) * (1.0f / S - 1.0f) + 2.0f * A));
        const float alpha = 0.5f * sw * beta;

        const float a0 = (A + 1.0f) - (A - 1.0f) * cw + 2.0f * std::sqrt(A) * alpha;
        const float invA0 = 1.0f / std::max(a0, 1.0e-6f);
        b0_ = (A * ((A + 1.0f) + (A - 1.0f) * cw + 2.0f * std::sqrt(A) * alpha)) * invA0;
        b1_ = (-2.0f * A * ((A - 1.0f) + (A + 1.0f) * cw)) * invA0;
        b2_ = (A * ((A + 1.0f) + (A - 1.0f) * cw - 2.0f * std::sqrt(A) * alpha)) * invA0;
        a1_ = (2.0f * ((A - 1.0f) - (A + 1.0f) * cw)) * invA0;
        a2_ = ((A + 1.0f) - (A - 1.0f) * cw - 2.0f * std::sqrt(A) * alpha) * invA0;
        bypass_ = false;
        reset();
    }

    float process(float x) noexcept {
        if (bypass_) return x;
        const float in = sanitizeFinite(x);
        const float y  = b0_ * in + z1_;
        z1_ = flushDenormal(b1_ * in - a1_ * y + z2_);
        z2_ = flushDenormal(b2_ * in - a2_ * y);
        return sanitizeFinite(y);
    }

    bool active() const noexcept { return !bypass_; }

private:
    float b0_ = 1.0f, b1_ = 0.0f, b2_ = 0.0f;
    float a1_ = 0.0f, a2_ = 0.0f;
    float z1_ = 0.0f, z2_ = 0.0f;
    bool  bypass_ = true;
};

/**
 * Compact 3-band analog body/mic coloration EQ (2 peaking bands + 1 high shelf).
 * Models vintage microphone proximity, studio body resonance, and preamp spectral tilt
 * with 8 compact scalar parameters and exact zero-cost bypass when gains are 0 dB.
 */
class BodyColorEq final {
public:
    void reset() noexcept {
        band1_.reset();
        band2_.reset();
        highShelf_.reset();
    }

    void configure(float f1, float q1, float db1,
                   float f2, float q2, float db2,
                   float fHi, float dbHi, float sampleRate) noexcept {
        band1_.configurePeak(f1, q1, db1, sampleRate);
        band2_.configurePeak(f2, q2, db2, sampleRate);
        highShelf_.configureHighShelf(fHi, dbHi, sampleRate, 0.85f);
        active_ = band1_.active() || band2_.active() || highShelf_.active();
    }

    float process(float x) noexcept {
        if (!active_) return x;
        float y = band1_.process(x);
        y = band2_.process(y);
        return highShelf_.process(y);
    }

private:
    BiquadEqSection band1_{};
    BiquadEqSection band2_{};
    BiquadEqSection highShelf_{};
    bool            active_ = false;
};

/**
 * 10-band Mel-spaced acoustic body & vintage mic/console formant filter.
 * Uses 10 fixed perceptual anchor frequencies (70 Hz .. 13.2 kHz, Q=1.45),
 * exact 0 dB gain at DC (zero DC offset), exact zero-cost per-band bypass when |db| < 0.05,
 * unconditional BIBO stability under morphing, and 100% sample-rate invariance (44.1..96 kHz).
 */
class MelFormantEq final {
public:
    static constexpr size_t kBands = 10;
    static constexpr float kCenterHz[kBands] = {
        70.0f, 150.0f, 310.0f, 620.0f, 1150.0f,
        2000.0f, 3300.0f, 5300.0f, 8400.0f, 13200.0f
    };

    void reset() noexcept {
        for (size_t i = 0; i < kBands; ++i) {
            bands_[i].reset();
        }
    }

    void configure(const float* gainsDb, float sampleRate) noexcept {
        activeMask_ = 0u;
        const float sr = clampSampleRate(sampleRate);
        for (size_t i = 0; i < kBands; ++i) {
            const float db = (gainsDb != nullptr) ? clampf(gainsDb[i], -14.0f, 14.0f) : 0.0f;
            if (std::fabs(db) >= 0.05f && kCenterHz[i] < sr * 0.44f) {
                bands_[i].configurePeak(kCenterHz[i], 1.45f, db, sr);
                activeMask_ |= (1u << i);
            } else {
                bands_[i].configureBypass();
            }
        }
    }

    float process(float x) noexcept {
        if (activeMask_ == 0u) return x;
        float y = x;
        for (size_t i = 0; i < kBands; ++i) {
            if ((activeMask_ & (1u << i)) != 0u) {
                y = bands_[i].process(y);
            }
        }
        return y;
    }

private:
    BiquadEqSection bands_[kBands]{};
    uint32_t        activeMask_ = 0u;
};

/**
 * Time-varying dynamic spectral tilt (1st-order complementary split-band crossfade).
 * Sweeps upper-band gain from tiltStartDb (attack brilliance) to tiltEndDb (tail damping)
 * with exponential time constant tiltTauMs. Exact unity bypass when both gains are ~0 dB,
 * zero zipper artifacts, zero DC offset, and 100% sample-rate invariant.
 */
class DynamicSpectralTilt final {
public:
    void reset() noexcept {
        split_.reset();
        active_ = false;
        env_ = 0.0f;
        curGain_ = 1.0f;
        targetGain_ = 1.0f;
        gainStep_ = 0.0f;
        strideCounter_ = 0u;
    }

    void trigger(float splitHz, float startDb, float endDb, float tauMs, float sampleRate) noexcept {
        split_.reset();
        startDb_ = clampf(startDb, -15.0f, 15.0f);
        endDb_   = clampf(endDb,   -15.0f, 15.0f);
        if (std::fabs(startDb_) < 0.05f && std::fabs(endDb_) < 0.05f) {
            active_ = false;
            return;
        }
        const float sr = clampSampleRate(sampleRate);
        split_.setCutoff(clampf(splitHz, 350.0f, std::min(12000.0f, sr * 0.42f)), sr);
        const float tauSec = clampf(tauMs, 4.0f, 2500.0f) * 0.001f;
        envCoeffBlock_ = std::exp(-static_cast<float>(kControlStride) / std::max(1.0f, tauSec * sr));
        env_ = 1.0f;
        curGain_ = dbToLinear(startDb_);
        targetGain_ = curGain_;
        gainStep_ = 0.0f;
        strideCounter_ = 0u;
        active_ = true;
    }

    float process(float x) noexcept {
        if (!active_) return x;
        if (strideCounter_ == 0u) {
            const float nextEnv = flushDenormal(env_ * envCoeffBlock_);
            const float nextDb  = endDb_ + (startDb_ - endDb_) * nextEnv;
            targetGain_ = dbToLinear(nextDb);
            gainStep_   = (targetGain_ - curGain_) * (1.0f / static_cast<float>(kControlStride));
            env_        = nextEnv;
            strideCounter_ = kControlStride;
        }
        --strideCounter_;
        curGain_ += gainStep_;
        const float low  = split_.processLowPass(x);
        const float high = sanitizeFinite(x) - low;
        return sanitizeFinite(low + high * curGain_);
    }

private:
    static constexpr uint32_t kControlStride = 16u;
    OnePoleTpt split_{};
    float      startDb_       = 0.0f;
    float      endDb_         = 0.0f;
    float      env_           = 0.0f;
    float      envCoeffBlock_ = 0.99f;
    float      curGain_       = 1.0f;
    float      targetGain_    = 1.0f;
    float      gainStep_      = 0.0f;
    uint32_t   strideCounter_ = 0u;
    bool       active_        = false;
};

} // namespace vde::dsp
