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

} // namespace vde::dsp
