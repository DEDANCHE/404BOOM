#pragma once

#include "../../dsp/envelopes/Envelopes.hpp"
#include "../../dsp/oscillators/Oscillators.hpp"
#include <array>

namespace vde::machines::roland {

// Narrow resonances measured separately from the broadband strike. Peak time and
// T60 describe each mode in milliseconds at the original tuning.
struct StrikeMode {
    float hz = 0.0f;
    float gain = 0.0f;
    float peakMs = 0.0f;
    float t60Ms = 0.0f;
};

struct Articulation {
    int sourceId = 0;
    std::array<StrikeMode, 3> strikes{};
    float whistleMix = 0.0f;
    float longWhistle = 0.0f;
    float toothDepth = 0.0f;
};

// The quijada has alternating strong/weak tooth impacts spaced about 21.6 ms
// apart. Its broadband noise and its narrow jaw resonances share the excitation.
class JawRattle final {
public:
    void reset() noexcept {
        phase_ = 0.0f;
        step_ = 0.0f;
        accent_ = true;
    }

    void trigger(float framesPerMs) noexcept {
        step_ = 1.0f / (21.6f * framesPerMs);
        phase_ = 0.0f;
        accent_ = true;
    }

    float next() noexcept {
        constexpr float peakPhase = 0.29f;
        const float ramp = phase_ < peakPhase ? phase_ / peakPhase
                           : (1.0f - phase_) / (1.0f - peakPhase);
        const float pulse = ramp * ramp * (accent_ ? 1.0f : 0.76f);
        phase_ += step_;
        if (phase_ >= 1.0f) {
            phase_ -= 1.0f;
            accent_ = !accent_;
        }
        return 0.38f + 1.38f * pulse;
    }
private:
    float phase_ = 0, step_ = 0;
    bool accent_ = true;
};

class StrikeBank final {
public:
    void reset() noexcept {
        count_ = 0;
        for (auto& m : modes_) {
            m.osc.reset();
            m.hz = 0.0f;
        }
    }

    void trigger(const Articulation& articulation, float scale, float masterDecayMs,
                 float sampleRate, size_t budget) noexcept {
        count_ = 0;
        for (const auto& spec : articulation.strikes) {
            if (spec.gain <= 0.0f || spec.hz <= 0.0f || count_ >= budget) continue;
            auto& mode = modes_[count_++];
            mode.hz = spec.hz;
            mode.osc.reset();
            // The common VCA also decays. Subtract its log slope so it doesn't
            // shorten the intended T60 twice. Longer modes follow the VCA.
            const float slope = 1.0f / std::max(1.0f, spec.t60Ms * scale)
                              - 1.0f / masterDecayMs;
            const float decayMs = 1.0f / std::max(slope, 1.0f / 12000.0f);
            mode.env.trigger(spec.peakMs * scale, decayMs, sampleRate, spec.gain);
        }
    }

    bool active() const noexcept { return count_ != 0; }

    float next(float pitchRatio, float sampleRate) noexcept {
        float output = 0.0f;
        for (size_t i = 0; i < count_; ++i) {
            auto& mode = modes_[i];
            const float level = mode.env.next();
            const float hz = mode.hz * pitchRatio;
            if (level > 0.0f && hz < 0.46f * sampleRate)
                output += mode.osc.nextSine(hz, sampleRate) * level;
        }
        return output;
    }

private:
    struct Mode {
        dsp::PhaseOscillator osc{};
        dsp::ExpDecayEnv env{};
        float hz = 0.0f;
    };
    std::array<Mode, 3> modes_{};
    size_t count_ = 0;
};

// Two pressure accents and a moving jet pitch. Interpolate acoustic parameters,
// never PCM. The long version has a further pitch rise before the source cuts.
class WhistleGesture final {
public:
    void reset() noexcept {
        segment_ = 0;
        remaining_ = 0;
        hz_ = 0.0f;
        pressure_ = 0.0f;
        hzStep_ = 0.0f;
        pressureStep_ = 0.0f;
    }

    void trigger(float length, float decayScale, float masterDecayMs,
                 float attackMs, float sampleRate) noexcept {
        length_ = length;
        framesPerMs_ = decayScale * sampleRate * 0.001f;
        masterDecayMs_ = masterDecayMs;
        attackMs_ = attackMs;
        segment_ = 0;
        startSegment();
    }

    void next(float& hz, float& pressure) noexcept {
        hz = hz_;
        pressure = pressure_;
        if (segment_ + 1 >= points_.size()) {
            // Decay smoothly after the final measured point so morphing without epromGateMs never hangs.
            pressure_ = flushDenormal(pressure_ * 0.992f);
            return;
        }
        hz_ += hzStep_;
        pressure_ += pressureStep_;
        if (--remaining_ == 0) {
            ++segment_;
            startSegment();
        }
    }

private:
    struct Point { float ms, shortHz, longHz, shortLevel, longLevel; };
    inline static constexpr std::array<Point, 23> points_{{
        {0, 2770, 2770, .8f, .8f}, {5, 2756, 2756, .84f, .80f},
        {9, 2627, 2632, .71f, .74f}, {13, 2482, 2546, .15f, .18f},
        {22, 2853, 2859, .72f, .76f}, {32, 2805, 2783, .42f, .47f},
        {55, 2810, 2832, .55f, .77f}, {75, 2568, 2589, .30f, .58f},
        {100, 2595, 2622, .18f, .64f}, {125, 2568, 2579, .03f, .51f},
        {140, 2568, 2670, 0, .56f}, {153, 2568, 2880, 0, .65f},
        {167, 2568, 2719, 0, .51f}, {173, 2568, 2627, 0, .54f},
        {185, 2568, 2859, 0, .63f},
        {194, 2568, 2710, 0, .59f}, {201, 2568, 2860, 0, .62f}, {212, 2568, 2810, 0, .55f},
        {225, 2568, 2690, 0, .57f}, {235, 2568, 2825, 0, .55f}, {249, 2568, 2765, 0, .46f},
        {259, 2568, 2740, 0, .35f}, {270, 2568, 2725, 0, .09f}
    }};

    float pressureAt(const Point& p) const noexcept {
        const float pressure = lerpf(p.shortLevel, p.longLevel, length_);
        // Remove the nominal VCA decay from the measured pressure. The caller
        // applies the actual VCA, including edited attack, sustain and release.
        return pressure * dbToLinear(std::min(36.0f, 60.0f *
            std::max(0.0f, p.ms - attackMs_) / masterDecayMs_));
    }

    void startSegment() noexcept {
        const auto& from = points_[segment_];
        hz_ = lerpf(from.shortHz, from.longHz, length_);
        pressure_ = pressureAt(from);
        if (segment_ + 1 >= points_.size()) return;
        const auto& to = points_[segment_ + 1];
        remaining_ = std::max(1, static_cast<int>(std::lround((to.ms - from.ms) * framesPerMs_)));
        const float step = 1.0f / static_cast<float>(remaining_);
        hzStep_ = (lerpf(to.shortHz, to.longHz, length_) - hz_) * step;
        pressureStep_ = (pressureAt(to) - pressure_) * step;
    }
    size_t segment_ = 0;
    int remaining_ = 0;
    float length_ = 0, framesPerMs_ = 48, masterDecayMs_ = 330, attackMs_ = 5;
    float hz_ = 0, pressure_ = 0, hzStep_ = 0, pressureStep_ = 0;
};

} // namespace vde::machines::roland
