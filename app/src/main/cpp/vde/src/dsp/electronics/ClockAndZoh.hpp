#pragma once

#include "../../core/DeterministicRng.hpp"
#include "../../core/MathUtils.hpp"
#include <cmath>

namespace vde::dsp::electronics {

/**
 * Variable vintage playback clock with true Zero-Order Hold (ZOH) staircase output.
 *
 * Models the hardware sample-address clock & DAC latch register of vintage drum machines:
 * - Oberheim DMX: ~16-28 kHz per-voice CD4040 / analog trimmer clock [DOCUMENTÉ]
 * - LinnDrum LM-2: ~28-35 kHz per-voice XR2206 VCO / divider clock [DOCUMENTÉ]
 * - Kawai R-100: ~31.25-32 kHz M60009-0104FP ASIC variable pitch clock [DOCUMENTÉ]
 *
 * Key hardware-accurate invariants:
 * 1. Immediate first-sample latch on trigger (phase_ primed to 1.0f on reset so sample n=0
 *    is never dropped at 88.2 / 96 kHz host rates).
 * 2. Sample-rate-invariant analog VCO/RC jitter bandwidth across 44.1 / 48 / 88.2 / 96 kHz.
 * 3. Live clock updates (`setClockHz`) without resetting phase (click-free tuning/glide).
 * 4. Latch-tick notification (`tick`) so downstream DAC quantization executes strictly at
 *    the hardware clock rate rather than redundantly at host sample rate.
 */
class VariableClockZoh final {
public:
    void reset() noexcept {
        // Unprimed state ensures sample n=0 latches immediately while preserving exact
        // 1/clockHz spacing to sample tick #1 across 44.1 / 48 / 88.2 / 96 kHz.
        phase_      = 0.0f;
        heldSample_ = 0.0f;
        jitterMod_  = 0.0f;
        primed_     = false;
    }

    void configure(float clockHz, float hostSampleRate, float jitterAmount = 0.0f) noexcept {
        hostSr_ = clampSampleRate(hostSampleRate);
        jitter_ = clampf(jitterAmount, 0.0f, 0.03f);
        // Sample-rate-invariant RC jitter correlation (~0.25 ms time constant -> ~640 Hz BW)
        jitterCoeff_ = expDecayCoeff(0.00025f, hostSr_);
        setClockHz(clockHz);
    }

    /** Click-free live clock update (does not reset phase accumulator). */
    void setClockHz(float clockHz) noexcept {
        clockHz_  = clampf(clockHz, 2000.0f, hostSr_);
        baseStep_ = clockHz_ / hostSr_;
    }

    /**
     * Advances the hardware clock by one host sample.
     * Returns true on a rising clock edge (new DAC latch needed), false while holding.
     */
    bool advanceClock(DeterministicRng& rng) noexcept {
        if (!primed_) {
            primed_ = true;
            return true;
        }
        if (baseStep_ >= 0.995f) {
            return true;
        }

        float step = baseStep_;
        if (jitter_ > 1.0e-5f) {
            jitterMod_ = flushDenormal(
                jitterMod_ * jitterCoeff_ + rng.nextBipolar() * (1.0f - jitterCoeff_));
            step = clampf(baseStep_ * (1.0f + jitterMod_ * jitter_), 0.015f, 1.0f);
        }

        phase_ += step;
        if (phase_ >= 1.0f) {
            phase_ -= std::floor(phase_);
            return true;
        }
        return false;
    }

    /** Convenience sample-and-hold when no per-tick DAC callback is needed. */
    float process(float input, DeterministicRng& rng) noexcept {
        const float in = sanitizeFinite(input);
        if (advanceClock(rng)) {
            heldSample_ = in;
        }
        return heldSample_;
    }

    /** Latch a pre-quantized DAC output value on a clock tick and emit the held staircase. */
    void  latch(float value) noexcept { heldSample_ = sanitizeFinite(value); }
    float held() const noexcept       { return heldSample_; }
    float clockHz() const noexcept    { return clockHz_; }

private:
    float hostSr_      = 48000.0f;
    float clockHz_     = 28000.0f;
    float baseStep_    = 0.5833f;
    float jitter_      = 0.0f;
    float jitterCoeff_ = 0.92f;
    float jitterMod_   = 0.0f;
    float phase_       = 0.0f;
    float heldSample_  = 0.0f;
    bool  primed_      = false;
};

} // namespace vde::dsp::electronics
