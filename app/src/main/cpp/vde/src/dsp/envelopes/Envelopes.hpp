#pragma once

#include "../../core/MathUtils.hpp"
#include <array>
#include <cmath>

namespace vde::dsp {

/** Fast exponential attack/decay one-shot percussion envelope. */
class ExpDecayEnv final {
public:
    void trigger(float attackMs, float decayMs, float sampleRate, float peak = 1.0f) noexcept {
        const float sr = clampSampleRate(sampleRate);
        peak_ = clampf(peak, 0.0f, 4.0f);
        const float attSec = clampf(attackMs, 0.0f, 500.0f) * 0.001f;
        const float decSec = clampf(decayMs, 1.0f, 12000.0f) * 0.001f;
        attackSamples_ = static_cast<int>(attSec * sr);
        attackPos_ = 0;
        decayCoeff_ = t60Coeff(decSec, sr);
        value_ = (attackSamples_ <= 0) ? peak_ : 0.0f;
        active_ = true;
    }

    void choke(float chokeMs, float sampleRate) noexcept {
        if (!active_) return;
        attackPos_ = attackSamples_;
        decayCoeff_ = t60Coeff(clampf(chokeMs, 1.0f, 100.0f) * 0.001f, clampSampleRate(sampleRate));
    }

    float next() noexcept {
        if (!active_) return 0.0f;
        if (attackPos_ < attackSamples_) {
            ++attackPos_;
            value_ = peak_ * (static_cast<float>(attackPos_) / static_cast<float>(attackSamples_));
            return value_;
        }
        value_ *= decayCoeff_;
        if (value_ < 1.0e-5f) {
            value_ = 0.0f;
            active_ = false;
        }
        return value_;
    }

    bool  active() const noexcept { return active_; }
    float value()  const noexcept { return value_; }

private:
    float peak_ = 1.0f;
    float value_ = 0.0f;
    float decayCoeff_ = 0.999f;
    int   attackSamples_ = 0;
    int   attackPos_ = 0;
    bool  active_ = false;
};

/** Full ADSR percussion/modern envelope with auto-gate hold for drum triggers. */
class PercussionAdsrEnv final {
public:
    void trigger(float attackMs, float decayMs, float sustainLevel, float releaseMs,
                 float holdMs, float sampleRate) noexcept {
        const float sr    = clampSampleRate(sampleRate);
        const float attMs = clampf(attackMs, 0.0f, 5000.0f);
        attackStep_   = (attMs <= 0.05f) ? 1.0f : (1.0f / (attMs * 0.001f * sr));
        decayCoeff_   = t60Coeff(clampf(decayMs, 2.0f, 12000.0f) * 0.001f, sr);
        releaseCoeff_ = t60Coeff(clampf(releaseMs, 2.0f, 12000.0f) * 0.001f, sr);
        sustain_      = clampf(sustainLevel, 0.0f, 1.0f);
        holdRemaining_ = static_cast<int>(clampf(holdMs, 1.0f, 10000.0f) * 0.001f * sr);
        stage_ = (attackStep_ >= 1.0f) ? Stage::Decay : Stage::Attack;
        value_ = (stage_ == Stage::Decay) ? 1.0f : 0.0f;
    }

    void forceRelease(float releaseMs, float sampleRate) noexcept {
        if (stage_ == Stage::Idle) return;
        releaseCoeff_ = t60Coeff(clampf(releaseMs, 1.0f, 200.0f) * 0.001f, clampSampleRate(sampleRate));
        stage_ = Stage::Release;
    }

    float next() noexcept {
        switch (stage_) {
            case Stage::Idle:
                return 0.0f;
            case Stage::Attack:
                value_ += attackStep_;
                if (value_ >= 1.0f) {
                    value_ = 1.0f;
                    stage_ = Stage::Decay;
                }
                return value_;
            case Stage::Decay:
                value_ = sustain_ + (value_ - sustain_) * decayCoeff_;
                if (--holdRemaining_ <= 0) {
                    stage_ = Stage::Release;
                }
                return value_;
            case Stage::Release:
                value_ *= releaseCoeff_;
                if (value_ < 1.0e-5f) {
                    value_ = 0.0f;
                    stage_ = Stage::Idle;
                }
                return value_;
        }
        return 0.0f;
    }

    bool active() const noexcept { return stage_ != Stage::Idle; }
    bool inAttack() const noexcept { return stage_ == Stage::Attack; }
    float value() const noexcept { return value_; }

private:
    enum class Stage : uint8_t { Idle, Attack, Decay, Release };
    Stage stage_ = Stage::Idle;
    float value_ = 0.0f;
    float attackStep_ = 1.0f;
    float decayCoeff_ = 0.999f;
    float releaseCoeff_ = 0.999f;
    float sustain_ = 0.0f;
    int   holdRemaining_ = 0;
};

/**
 * Dual-stage nonlinear pitch drop envelope modeling acoustic drumhead tension drop:
 * fast beater impact sweep + slower membrane settling curve.
 */
class NonlinearPitchEnv final {
public:
    void trigger(float fastSemitones, float fastTauMs, float slowSemitones, float slowTauMs,
                 float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        fastSt_ = clampf(fastSemitones, -48.0f, 60.0f);
        slowSt_ = clampf(slowSemitones, -48.0f, 48.0f);
        fastCoeff_ = expDecayCoeff(clampf(fastTauMs, 0.3f, 500.0f) * 0.001f, sr);
        slowCoeff_ = expDecayCoeff(clampf(slowTauMs, 2.0f, 2000.0f) * 0.001f, sr);
        fastVal_ = 1.0f;
        slowVal_ = 1.0f;
    }

    /** Returns instantaneous frequency multiplier >= 0.0625. Skips std::pow once settled. */
    float nextMultiplier() noexcept {
        const float st = fastSt_ * fastVal_ + slowSt_ * slowVal_;
        fastVal_ = flushDenormal(fastVal_ * fastCoeff_);
        slowVal_ = flushDenormal(slowVal_ * slowCoeff_);
        if (std::fabs(st) < 1.0e-4f) {
            return 1.0f;
        }
        return semitonesToRatio(st);
    }

private:
    float fastSt_ = 0.0f, slowSt_ = 0.0f;
    float fastCoeff_ = 0.95f, slowCoeff_ = 0.995f;
    float fastVal_ = 0.0f, slowVal_ = 0.0f;
};

/**
 * Multi-pulse micro-spaced envelope for authentic handclap flams (3-5 hand strikes
 * spaced 7-15 ms apart followed by fused clap body & room tail).
 */
class MultiPulseClapEnv final {
public:
    static constexpr size_t kMaxBursts = 5;

    void trigger(const float* offsetsMs, const float* gains, size_t count,
                 float burstDecayMs, float tailDecayMs, float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        count_ = (count > kMaxBursts) ? kMaxBursts : count;
        maxOffsetSample_ = 0;
        for (size_t i = 0; i < count_; ++i) {
            offsetSamples_[i] = static_cast<int>(clampf(offsetsMs[i], 0.0f, 120.0f) * 0.001f * sr);
            burstGains_[i]    = clampf(gains[i], 0.0f, 2.0f);
            if (offsetSamples_[i] > maxOffsetSample_) {
                maxOffsetSample_ = offsetSamples_[i];
            }
        }
        burstCoeff_ = t60Coeff(clampf(burstDecayMs, 2.0f, 80.0f) * 0.001f, sr);
        tailCoeff_  = t60Coeff(clampf(tailDecayMs, 25.0f, 1200.0f) * 0.001f, sr);
        samplePos_ = 0;
        burstEnv_  = 0.0f;
        tailEnv_   = 0.0f;
        active_    = (count_ > 0);
    }

    float next() noexcept {
        if (!active_) return 0.0f;
        for (size_t i = 0; i < count_; ++i) {
            if (samplePos_ == offsetSamples_[i]) {
                burstEnv_ = std::max(burstEnv_, burstGains_[i]);
                if (offsetSamples_[i] == maxOffsetSample_) {
                    tailEnv_ = std::max(tailEnv_, burstGains_[i] * 0.72f);
                }
            }
        }
        ++samplePos_;
        const float out = burstEnv_ + tailEnv_;
        burstEnv_ = flushDenormal(burstEnv_ * burstCoeff_);
        tailEnv_  = flushDenormal(tailEnv_ * tailCoeff_);
        if (count_ > 0 && samplePos_ > maxOffsetSample_ && out < 1.0e-5f) {
            active_ = false;
        }
        return out;
    }

    bool active() const noexcept { return active_; }

private:
    std::array<int, kMaxBursts>   offsetSamples_{0, 480, 960, 1440, 0};
    std::array<float, kMaxBursts> burstGains_{1.0f, 0.85f, 0.92f, 1.0f, 0.0f};
    size_t count_ = 4;
    int    maxOffsetSample_ = 1440;
    int    samplePos_ = 0;
    float  burstCoeff_ = 0.99f;
    float  tailCoeff_  = 0.999f;
    float  burstEnv_   = 0.0f;
    float  tailEnv_    = 0.0f;
    bool   active_     = false;
};

} // namespace vde::dsp
