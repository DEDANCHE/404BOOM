#pragma once

#include "../../core/DeterministicRng.hpp"
#include "../../core/MathUtils.hpp"
#include "../../core/Types.hpp"
#include "../envelopes/Envelopes.hpp"
#include "../filters/TptFilters.hpp"
#include "ClockAndZoh.hpp"
#include "CompandingDac.hpp"
#include <algorithm>
#include <cmath>

namespace vde::dsp::electronics {

/**
 * Per-voice / per-machine vintage electronics configuration.
 * Separates historical Original Mode hardware modeling from optional Modern Mode
 * post-overrides and anti-double-application calibration bypass.
 */
struct ElectronicsConfig {
    MachineId machine = MachineId::DMX;

    // Pre-DAC analog recording/EPROM headroom trim (models 1981-1986 capture ceiling)
    float preDacTrim          = 1.0f;

    // Historical per-voice clock & reconstruction filter parameters
    float clockHz             = 24000.0f;
    float clockJitter         = 0.002f;
    float filterCutoffHz      = 9500.0f;
    float filterResonance     = 0.08f;

    // LinnDrum LM-2 dynamic transient CV filter sweep (LM556 + TL082 -> CEM3320 on Bass/Toms/Congas)
    bool  hasDynamicFilterEnv = false;
    float filterEnvPeakHz     = 13000.0f;
    float filterEnvDecayMs    = 220.0f;

    // Analog VCA, accent, output stage, and tolerances
    float vcaDrive            = 0.22f;
    float accentLevel         = 0.5f;   // 0..1 (DMX 3-step accent, LM-2 dynamics, R-100 velocity)
    float analogAsymmetry     = 0.08f;
    float noiseFloorDb        = -84.0f;
    float dacDnl              = 0.015f;
    float componentTolerance  = 0.02f;  // +/-2% vintage resistor/capacitor spread

    // Kawai R-100 specific 12-bit non-linear law & output presence
    float r100PresenceDb      = 1.8f;

    float rolandBitDepth      = 8.0f;

    // Anti double-application flag for offline reference calibration
    bool  calibrationBypassElectronics = false;

    // Modern Mode non-destructive overrides (ignored when modernMode == false)
    bool  modernMode          = false;
    float overrideBitDepth    = 0.0f;   // 0 = native machine DAC; else 4..24 bits
    float overrideClockHz     = 0.0f;   // 0 = native machine clock; else 2000..48000 Hz
    float modernSaturation    = 0.0f;   // 0..1
    float softClipAmount      = 0.0f;   // 0..1
    float hardClipAmount      = 0.0f;   // 0..1

    /** Calibrated factory defaults for an Oberheim DMX (1981) voice card. */
    static ElectronicsConfig forDmx(float clockHz, float cutoffHz, float accent = 0.5f) noexcept {
        ElectronicsConfig c{};
        c.machine            = MachineId::DMX;
        c.clockHz            = clockHz;
        c.clockJitter        = 0.0025f;
        c.filterCutoffHz     = cutoffHz;
        c.filterResonance    = 0.08f;
        c.vcaDrive           = 0.26f;
        c.accentLevel        = accent;
        c.analogAsymmetry    = 0.09f;
        c.noiseFloorDb       = -82.0f;
        c.dacDnl             = 0.018f;
        c.componentTolerance = 0.02f;
        return c;
    }

    /** Calibrated factory defaults for a LinnDrum LM-2 (1982) voice channel. */
    static ElectronicsConfig forLm2(float clockHz, float cutoffHz,
                                    bool dynamicCemFilter = false,
                                    float envPeakHz = 12500.0f,
                                    float envDecayMs = 240.0f,
                                    float accent = 0.5f) noexcept {
        ElectronicsConfig c{};
        c.machine             = MachineId::LM2;
        c.clockHz             = clockHz;
        c.clockJitter         = 0.0018f;
        c.filterCutoffHz      = cutoffHz;
        c.filterResonance     = dynamicCemFilter ? 0.04f : 0.0f;
        c.hasDynamicFilterEnv = dynamicCemFilter;
        c.filterEnvPeakHz     = envPeakHz;
        c.filterEnvDecayMs    = envDecayMs;
        c.vcaDrive            = 0.14f;
        c.accentLevel         = accent;
        c.analogAsymmetry     = 0.05f;
        c.noiseFloorDb        = -85.0f;
        c.dacDnl              = 0.014f;
        c.componentTolerance  = 0.018f;
        return c;
    }

    /** Calibrated factory defaults for a Kawai R-100 (1986/1987) voice channel. */
    static ElectronicsConfig forR100(float cutoffHz = 14500.0f,
                                     float presenceDb = 1.8f, float accent = 0.5f) noexcept {
        ElectronicsConfig c{};
        c.machine            = MachineId::R100;
        c.clockHz            = 31250.0f;
        c.clockJitter        = 0.0005f;
        c.filterCutoffHz     = cutoffHz;
        c.filterResonance    = 0.02f;
        c.vcaDrive           = 0.18f;
        c.accentLevel        = accent;
        c.analogAsymmetry    = 0.05f;
        c.noiseFloorDb       = -89.0f;
        c.dacDnl             = 0.010f;
        c.componentTolerance = 0.012f;
        c.r100PresenceDb     = presenceDb;
        return c;
    }

    static ElectronicsConfig forRoland(MachineId machine, float cutoffHz,
                                       bool dedicatedRom = false) noexcept {
        ElectronicsConfig c{};
        c.machine = machine;
        // The multiplexed channels share the DAC and hold their output between scans.
        // Dedicated cymbal/percussion channels have their own faster, lower-resolution DAC.
        c.clockHz = dedicatedRom ? 25000.0f : 12500.0f;
        c.rolandBitDepth = dedicatedRom ? 6.0f : 8.0f;
        c.clockJitter = 0.0007f;
        c.filterCutoffHz = cutoffHz;
        c.filterResonance = 0.0f;
        c.vcaDrive = 0.12f;
        c.analogAsymmetry = 0.025f;
        return c;
    }
};

namespace detail {

/**
 * Smooth pre-DAC EPROM/ROM capture headroom soft-limiter (0 dBFS ceiling).
 * Passes signals up to ±0.88 linearly and smoothly knees hot peaks into [-1, +1]
 * to avoid harsh pre-DAC flat-topping artifacts.
 */
inline float preDacSoftLimit(float x, float trim) noexcept {
    const float v = sanitizeFinite(x) * clampf(trim, 0.25f, 2.5f);
    const float a = std::fabs(v);
    if (a <= 0.88f) return v;
    const float excess = (a - 0.88f) / 0.12f;
    const float limited = 0.88f + 0.12f * fastTanh(excess);
    return (v < 0.0f) ? -limited : limited;
}

/**
 * Activity-gated analog noise floor tracker so authentic vintage hiss accompanies every
 * hit and its natural decay tail, yet fades cleanly to exact 0.0f at silence (preventing
 * 32 idle voices from stacking +15 dB of continuous background hiss).
 */
class NoiseFloorGate final {
public:
    void reset(float sampleRate) noexcept {
        const float sr = clampSampleRate(sampleRate);
        attackCoeff_  = expDecayCoeff(0.0005f, sr);
        releaseCoeff_ = expDecayCoeff(0.120f,  sr);
        env_          = 0.0f;
    }

    float gateGain(float signal) noexcept {
        const float mag = std::fabs(signal);
        const float coeff = (mag > env_) ? attackCoeff_ : releaseCoeff_;
        env_ = flushDenormal(mag + (env_ - mag) * coeff);
        return clampf(env_ * 24.0f, 0.0f, 1.0f);
    }

private:
    float attackCoeff_  = 0.95f;
    float releaseCoeff_ = 0.9998f;
    float env_          = 0.0f;
};

} // namespace detail

/**
 * Dedicated Oberheim DMX (1981) analog/digital voice electronics.
 *
 * Hardware signal path [DOCUMENTÉ]:
 *   Pre-DAC EPROM ceiling -> Per-voice CD4040 Variable Clock (16-28 kHz) latching
 *   -> AMD AM6070 8-bit mu-255 DAC (ZOH staircase at clock ticks)
 *   -> Curtis CEM3320 4-pole 24 dB/oct reconstruction LPF
 *   -> CEM3360 VCA (3 hardware accent voltage steps: Soft / Med / Accent)
 *   -> Asymmetric vintage op-amp output stage -> 22 Hz AC coupling + gated noise floor.
 */
class DmxElectronics final {
public:
    DmxElectronics() noexcept {
        trigger(ElectronicsConfig::forDmx(22000.0f, 9000.0f), 48000.0f, 1ULL);
    }

    void reset() noexcept {
        zoh_.reset();
        cemFilter_.reset();
        dcBlocker_.reset();
        noiseGate_.reset(sampleRate_);
    }

    void trigger(const ElectronicsConfig& cfg, float sampleRate, uint64_t unitSeed) noexcept {
        sampleRate_ = clampSampleRate(sampleRate);
        DeterministicRng tolRng(unitSeed ^ 0x444D5831393831ULL);
        const float tol = clampf(cfg.componentTolerance, 0.0f, 0.08f);

        clockTol_  = tolRng.nextTolerance(tol * 0.6f);
        cutoffTol_ = tolRng.nextTolerance(tol * 1.2f);
        driveTol_  = tolRng.nextTolerance(tol * 0.8f);

        const float clk = (cfg.modernMode && cfg.overrideClockHz > 100.0f)
            ? cfg.overrideClockHz
            : cfg.clockHz * clockTol_;

        zoh_.reset();
        zoh_.configure(clk, sampleRate_, cfg.clockJitter);
        dac_.configure(cfg.dacDnl, unitSeed);
        cemFilter_.reset();
        cemFilter_.setDrive(clampf(cfg.vcaDrive * 0.65f * driveTol_, 0.0f, 1.0f));
        dcBlocker_.reset();
        dcBlocker_.setCutoff(22.0f, sampleRate_);
        noiseGate_.reset(sampleRate_);

        applyParams(cfg);
    }

    /** Click-free real-time parameter update while a voice is sounding. */
    void updateLiveConfig(const ElectronicsConfig& cfg) noexcept {
        const float clk = (cfg.modernMode && cfg.overrideClockHz > 100.0f)
            ? cfg.overrideClockHz
            : cfg.clockHz * clockTol_;
        zoh_.setClockHz(clk);
        applyParams(cfg);
    }

    float process(float x, const ElectronicsConfig& cfg, DeterministicRng& rng) noexcept {
        // 1-2. Hardware EPROM clock latches pre-trimmed signal into AM6070 DAC register (ZOH)
        if (zoh_.advanceClock(rng)) {
            const float pre = detail::preDacSoftLimit(x, cfg.preDacTrim);
            float latched;
            if (cfg.modernMode && cfg.overrideBitDepth >= 4.0f) {
                latched = varQuant_.process(pre, cfg.overrideBitDepth, false, rng);
            } else {
                latched = dac_.process(pre);
            }
            zoh_.latch(latched);
        }
        float y = zoh_.held();

        // 3. Curtis CEM3320 4-pole 24 dB/oct reconstruction LPF (cached G when static)
        y = cemFilter_.process(y, cutoffHz_, resonance_, sampleRate_);

        // 4. CEM3360 VCA + 3-step DMX accent push + asymmetric op-amp stage
        y *= accentPush_;
        const float stageDrive = clampf(vcaDrive_ + std::max(0.0f, accentPush_ - 1.0f) * 0.45f, 0.0f, 1.0f);
        y = analogSaturate(y, stageDrive, asymmetry_);

        // 5. Activity-gated vintage analog noise floor & AC coupling
        y += rng.nextApproxGaussian() * noiseGain_ * noiseGate_.gateGain(y);
        return sanitizeFinite(dcBlocker_.processHighPass(y));
    }

private:
    void applyParams(const ElectronicsConfig& cfg) noexcept {
        // DMX Original Mode quantizes VCA accent into its 3 hardware levels (Soft / Med / Accent)
        if (!cfg.modernMode) {
            if (cfg.accentLevel < 0.33f)      accentPush_ = 0.72f;
            else if (cfg.accentLevel < 0.67f) accentPush_ = 1.00f;
            else                              accentPush_ = 1.28f;
        } else {
            accentPush_ = lerpf(0.70f, 1.35f, clampf(cfg.accentLevel, 0.0f, 1.0f));
        }

        cutoffHz_   = clampf(cfg.filterCutoffHz * cutoffTol_, 350.0f, sampleRate_ * 0.44f);
        resonance_  = clampf(cfg.filterResonance, 0.0f, 0.85f);
        vcaDrive_   = clampf(cfg.vcaDrive * driveTol_, 0.0f, 1.0f);
        asymmetry_  = clampf(cfg.analogAsymmetry, 0.0f, 0.25f);
        noiseGain_  = dbToLinear(clampf(cfg.noiseFloorDb, -110.0f, -55.0f));
        cemFilter_.setDrive(clampf(vcaDrive_ * 0.65f, 0.0f, 1.0f));
    }

    VariableClockZoh       zoh_{};
    Am6070MuLawDac         dac_{};
    VariableBitQuantizer   varQuant_{};
    Cem3320Filter          cemFilter_{};
    OnePoleTpt             dcBlocker_{};
    detail::NoiseFloorGate noiseGate_{};

    float sampleRate_ = 48000.0f;
    float clockTol_   = 1.0f;
    float cutoffTol_  = 1.0f;
    float driveTol_   = 1.0f;
    float cutoffHz_   = 9000.0f;
    float resonance_  = 0.08f;
    float vcaDrive_   = 0.26f;
    float asymmetry_  = 0.09f;
    float accentPush_ = 1.0f;
    float noiseGain_  = 0.00008f;
};

/**
 * Dedicated LinnDrum LM-2 (1982) analog/digital voice electronics.
 *
 * Hardware signal path [DOCUMENTÉ]:
 *   Pre-DAC EPROM ceiling -> Per-voice XR2206 Variable Clock (28-35 kHz) latching
 *   -> AMD AM6070 8-bit mu-255 DAC (ZOH staircase at clock ticks)
 *   -> Channel-authentic reconstruction filter:
 *        * Bass / Toms / Congas (`hasDynamicFilterEnv = true`): Curtis CEM3320 4-pole LPF
 *          with LM556 + TL082 dynamic transient CV sweep (opens fast on attack, closes
 *          smoothly on decay to suppress 8-bit quantization tail hiss).
 *        * Snare / Sidestick / Hats / Cymbals / Perc (`hasDynamicFilterEnv = false`):
 *          clean 2-pole 12 dB/oct analog RC/Sallen-Key anti-imaging LPF (Butterworth Q=0.707).
 *   -> Warm natural analog output buffer -> 18 Hz AC coupling + gated noise floor.
 */
class Lm2Electronics final {
public:
    Lm2Electronics() noexcept {
        trigger(ElectronicsConfig::forLm2(31000.0f, 11000.0f, false), 48000.0f, 1ULL);
    }

    void reset() noexcept {
        zoh_.reset();
        cemFilter_.reset();
        fixedLpf_.reset();
        dcBlocker_.reset();
        noiseGate_.reset(sampleRate_);
    }

    void trigger(const ElectronicsConfig& cfg, float sampleRate, uint64_t unitSeed) noexcept {
        sampleRate_ = clampSampleRate(sampleRate);
        DeterministicRng tolRng(unitSeed ^ 0x4C4D3231393832ULL);
        const float tol = clampf(cfg.componentTolerance, 0.0f, 0.08f);

        clockTol_  = tolRng.nextTolerance(tol * 0.5f);
        cutoffTol_ = tolRng.nextTolerance(tol * 1.1f);
        driveTol_  = tolRng.nextTolerance(tol * 0.7f);

        const float clk = (cfg.modernMode && cfg.overrideClockHz > 100.0f)
            ? cfg.overrideClockHz
            : cfg.clockHz * clockTol_;

        zoh_.reset();
        zoh_.configure(clk, sampleRate_, cfg.clockJitter);
        dac_.configure(cfg.dacDnl * 0.85f, unitSeed);
        cemFilter_.reset();
        fixedLpf_.reset();
        dcBlocker_.reset();
        dcBlocker_.setCutoff(18.0f, sampleRate_);
        noiseGate_.reset(sampleRate_);

        hasDynFilter_ = cfg.hasDynamicFilterEnv;
        applyParams(cfg);

        if (hasDynFilter_) {
            // [DOCUMENTÉ] LM556 + TL082 transient CV opens CEM3320 (< 1 ms) then closes on decay
            filterCvEnv_.trigger(0.4f, clampf(cfg.filterEnvDecayMs, 25.0f, 1500.0f), sampleRate_, 1.0f);
        }
    }

    /** Click-free real-time parameter update while a voice is sounding. */
    void updateLiveConfig(const ElectronicsConfig& cfg) noexcept {
        const float clk = (cfg.modernMode && cfg.overrideClockHz > 100.0f)
            ? cfg.overrideClockHz
            : cfg.clockHz * clockTol_;
        zoh_.setClockHz(clk);
        applyParams(cfg);
    }

    float process(float x, const ElectronicsConfig& cfg, DeterministicRng& rng) noexcept {
        // 1-2. Hardware clock latches signal into AM6070 DAC register (ZOH)
        if (zoh_.advanceClock(rng)) {
            const float pre = detail::preDacSoftLimit(x, cfg.preDacTrim);
            float latched;
            if (cfg.modernMode && cfg.overrideBitDepth >= 4.0f) {
                latched = varQuant_.process(pre, cfg.overrideBitDepth, false, rng);
            } else {
                latched = dac_.process(pre);
            }
            zoh_.latch(latched);
        }
        float y = zoh_.held();

        // 3. Hardware-accurate channel reconstruction filter
        if (hasDynFilter_) {
            float fc = baseCutoffHz_;
            if (filterCvEnv_.active()) {
                const float env = filterCvEnv_.next();
                // Precomputed logCutoffRatio_ replaces expensive per-sample std::pow()
                fc = baseCutoffHz_ * std::exp(logCutoffRatio_ * env);
            }
            y = cemFilter_.process(y, fc, resonance_, sampleRate_);
        } else {
            // 2-pole 12 dB/oct analog anti-imaging LPF (Snare, Hats, Cymbals, Perc)
            y = fixedLpf_.process(y, TptSvf::Mode::LowPass);
        }

        // 4. Warm natural LM-2 output buffer (generous acoustic headroom)
        y *= accentGain_;
        y = analogSaturate(y, vcaDrive_, asymmetry_);

        // 5. Activity-gated noise floor & AC coupling
        y += rng.nextApproxGaussian() * noiseGain_ * noiseGate_.gateGain(y);
        return sanitizeFinite(dcBlocker_.processHighPass(y));
    }

private:
    void applyParams(const ElectronicsConfig& cfg) noexcept {
        hasDynFilter_   = cfg.hasDynamicFilterEnv;
        baseCutoffHz_   = clampf(cfg.filterCutoffHz * cutoffTol_, 220.0f, sampleRate_ * 0.44f);
        peakCutoffHz_   = clampf(cfg.filterEnvPeakHz * cutoffTol_, baseCutoffHz_, sampleRate_ * 0.45f);
        logCutoffRatio_ = std::log(peakCutoffHz_ / baseCutoffHz_);
        resonance_      = clampf(cfg.filterResonance, 0.0f, 0.85f);
        vcaDrive_       = clampf(cfg.vcaDrive * 0.80f * driveTol_, 0.0f, 1.0f);
        asymmetry_      = clampf(cfg.analogAsymmetry * 0.75f, 0.0f, 0.20f);
        accentGain_     = lerpf(0.76f, 1.18f, clampf(cfg.accentLevel, 0.0f, 1.0f));
        noiseGain_      = dbToLinear(clampf(cfg.noiseFloorDb, -110.0f, -55.0f));

        cemFilter_.setDrive(clampf(vcaDrive_ * 0.45f, 0.0f, 1.0f));
        const float fixedQ = 0.70710678f + resonance_ * 2.5f;
        fixedLpf_.configure(baseCutoffHz_, fixedQ, sampleRate_);
    }

    VariableClockZoh       zoh_{};
    Am6070MuLawDac         dac_{};
    VariableBitQuantizer   varQuant_{};
    Cem3320Filter          cemFilter_{};
    TptSvf                 fixedLpf_{};
    ExpDecayEnv            filterCvEnv_{};
    OnePoleTpt             dcBlocker_{};
    detail::NoiseFloorGate noiseGate_{};

    float sampleRate_     = 48000.0f;
    float clockTol_       = 1.0f;
    float cutoffTol_      = 1.0f;
    float driveTol_       = 1.0f;
    float baseCutoffHz_   = 6500.0f;
    float peakCutoffHz_   = 13000.0f;
    float logCutoffRatio_ = 0.693147f;
    bool  hasDynFilter_   = false;
    float resonance_      = 0.04f;
    float vcaDrive_       = 0.14f;
    float asymmetry_      = 0.05f;
    float accentGain_     = 1.0f;
    float noiseGain_      = 0.000056f;
};

/**
 * Dedicated Kawai R-100 (1986/1987) analog/digital voice electronics.
 *
 * Hardware signal path [DOCUMENTÉ / ESTIMÉ]:
 *   Pre-DAC ROM ceiling -> M60009-0104FP Variable ASIC Clock (~32 kHz, crystal-stable)
 *   -> 12-bit non-linear compressed PCM DAC (latched strictly on ASIC clock ticks)
 *   -> 4-pole Butterworth analog post-DAC anti-imaging LPF (~13-15.5 kHz)
 *   -> Cutoff-aware crisp 1986 upper-mid presence (~3.6 kHz)
 *   -> Punchy op-amp output stage -> 20 Hz AC coupling + gated noise floor.
 */
class R100Electronics final {
public:
    R100Electronics() noexcept {
        trigger(ElectronicsConfig::forR100(), 48000.0f, 1ULL);
    }

    void reset() noexcept {
        zoh_.reset();
        lpfStage1_.reset();
        lpfStage2_.reset();
        presenceBand_.reset();
        dcBlocker_.reset();
        noiseGate_.reset(sampleRate_);
    }

    void trigger(const ElectronicsConfig& cfg, float sampleRate, uint64_t unitSeed) noexcept {
        sampleRate_ = clampSampleRate(sampleRate);
        DeterministicRng tolRng(unitSeed ^ 0x5231303031393836ULL);
        const float tol = clampf(cfg.componentTolerance, 0.0f, 0.06f);

        clockTol_  = tolRng.nextTolerance(tol * 0.25f);
        cutoffTol_ = tolRng.nextTolerance(tol * 0.8f);
        driveTol_  = tolRng.nextTolerance(tol * 0.6f);

        const float clk = (cfg.modernMode && cfg.overrideClockHz > 100.0f)
            ? cfg.overrideClockHz
            : cfg.clockHz * clockTol_;

        zoh_.reset();
        zoh_.configure(clk, sampleRate_, cfg.clockJitter * 0.25f);
        dac_.configure(cfg.dacDnl, unitSeed);
        lpfStage1_.reset();
        lpfStage2_.reset();
        presenceBand_.reset();
        dcBlocker_.reset();
        dcBlocker_.setCutoff(20.0f, sampleRate_);
        noiseGate_.reset(sampleRate_);

        applyParams(cfg);
    }

    /** Click-free real-time parameter update while a voice is sounding. */
    void updateLiveConfig(const ElectronicsConfig& cfg) noexcept {
        const float clk = (cfg.modernMode && cfg.overrideClockHz > 100.0f)
            ? cfg.overrideClockHz
            : cfg.clockHz * clockTol_;
        zoh_.setClockHz(clk);
        applyParams(cfg);
    }

    float process(float x, const ElectronicsConfig& cfg, DeterministicRng& rng) noexcept {
        // 1-2. M60009 ASIC clock latches pre-trimmed signal into 12-bit non-linear DAC (ZOH)
        if (zoh_.advanceClock(rng)) {
            const float pre = detail::preDacSoftLimit(x, cfg.preDacTrim);
            float latched;
            if (cfg.modernMode && cfg.overrideBitDepth >= 4.0f) {
                latched = varQuant_.process(pre, cfg.overrideBitDepth, false, rng);
            } else {
                latched = dac_.process(pre);
            }
            zoh_.latch(latched);
        }
        float y = zoh_.held();

        // 3. 4-pole Butterworth analog post-DAC anti-imaging LPF
        y = lpfStage1_.process(y, TptSvf::Mode::LowPass);
        y = lpfStage2_.process(y, TptSvf::Mode::LowPass);

        // 4. Cutoff-tracked crisp 1986 industrial upper-mid presence
        if (std::fabs(presenceAmt_) > 1.0e-4f) {
            y += presenceBand_.process(y, TptSvf::Mode::BandPass) * presenceAmt_;
        }

        // 5. Punchy op-amp output stage + activity-gated noise floor + AC coupling
        y *= accentGain_;
        y = analogSaturate(y, vcaDrive_, asymmetry_);
        y += rng.nextApproxGaussian() * noiseGain_ * noiseGate_.gateGain(y);
        return sanitizeFinite(dcBlocker_.processHighPass(y));
    }

private:
    void applyParams(const ElectronicsConfig& cfg) noexcept {
        // 4th-order Butterworth analog anti-imaging filter (Q1 = 0.5412, Q2 = 1.3066)
        const float fc = clampf(cfg.filterCutoffHz * cutoffTol_, 800.0f, sampleRate_ * 0.44f);
        const float qBoost = 1.0f + clampf(cfg.filterResonance, 0.0f, 0.7f) * 1.8f;
        lpfStage1_.configure(fc, 0.541196f, sampleRate_);
        lpfStage2_.configure(fc, 1.306563f * qBoost, sampleRate_);

        // Scale upper-mid presence down smoothly if LPF cutoff sits below 4.5 kHz
        const float presenceScale = clampf((fc - 2400.0f) / 3600.0f, 0.0f, 1.0f);
        presenceBand_.configure(3600.0f, 0.95f, sampleRate_);
        presenceAmt_ = (dbToLinear(clampf(cfg.r100PresenceDb, -6.0f, 8.0f)) - 1.0f) * presenceScale;

        vcaDrive_   = clampf(cfg.vcaDrive * driveTol_, 0.0f, 1.0f);
        asymmetry_  = clampf(cfg.analogAsymmetry * 0.65f, 0.0f, 0.18f);
        accentGain_ = lerpf(0.75f, 1.24f, clampf(cfg.accentLevel, 0.0f, 1.0f));
        noiseGain_  = dbToLinear(clampf(cfg.noiseFloorDb, -115.0f, -60.0f));
    }

    VariableClockZoh       zoh_{};
    KawaiR100Dac           dac_{};
    VariableBitQuantizer   varQuant_{};
    TptSvf                 lpfStage1_{};
    TptSvf                 lpfStage2_{};
    TptSvf                 presenceBand_{};
    OnePoleTpt             dcBlocker_{};
    detail::NoiseFloorGate noiseGate_{};

    float sampleRate_  = 48000.0f;
    float clockTol_    = 1.0f;
    float cutoffTol_   = 1.0f;
    float driveTol_    = 1.0f;
    float presenceAmt_ = 0.0f;
    float vcaDrive_    = 0.18f;
    float asymmetry_   = 0.05f;
    float accentGain_  = 1.0f;
    float noiseGain_   = 0.000035f;
};

/**
 * Unified per-voice vintage electronics dispatcher.
 * Selects the dedicated hardware circuit (DMX / LM-2 / R-100) with zero heap allocation,
 * supports live click-free parameter modulation, anti-double-application calibration bypass,
 * and non-destructive Modern Mode post-shaping (saturation, soft clip, hard clip).
 */
class RolandElectronics final {
public:
    void reset() noexcept {
        hold_.reset();
        reconstruction_.reset();
        dcBlocker_.reset();
    }

    void trigger(const ElectronicsConfig& cfg, float rate) noexcept {
        sampleRate_ = clampSampleRate(rate);
        reset();
        hold_.configure(cfg.clockHz, sampleRate_, cfg.clockJitter);
        dcBlocker_.setCutoff(18.0f, sampleRate_);
        updateLiveConfig(cfg);
    }

    void updateLiveConfig(const ElectronicsConfig& cfg) noexcept {
        hold_.setClockHz(cfg.modernMode && cfg.overrideClockHz > 100.0f
            ? cfg.overrideClockHz : cfg.clockHz);
        bits_ = cfg.modernMode && cfg.overrideBitDepth >= 4.0f
            ? cfg.overrideBitDepth : cfg.rolandBitDepth;
        accentGain_ = lerpf(0.65f, 1.19f, clampf(cfg.accentLevel, 0.0f, 1.0f));
        const float q = 0.70710678f * (1.0f + clampf(cfg.filterResonance, 0.0f, 0.92f) * 1.6f);
        reconstruction_.configure(
            clampf(cfg.filterCutoffHz, 300.0f, sampleRate_ * 0.44f), q, sampleRate_);
    }

    float process(float x, const ElectronicsConfig& cfg, DeterministicRng& rng) noexcept {
        if (hold_.advanceClock(rng)) {
            const float input = detail::preDacSoftLimit(x, cfg.preDacTrim);
            // Subtle TPDF dither prevents 6-bit/8-bit linear quantization hard-gating on long decay tails
            hold_.latch(quantizer_.process(input, bits_, bits_ <= 8.5f, rng) * accentGain_);
        }
        const float y = reconstruction_.process(hold_.held(), TptSvf::Mode::LowPass);
        return dcBlocker_.processHighPass(analogSaturate(y, cfg.vcaDrive, cfg.analogAsymmetry));
    }

private:
    VariableClockZoh hold_{};
    VariableBitQuantizer quantizer_{};
    TptSvf reconstruction_{};
    OnePoleTpt dcBlocker_{};
    float sampleRate_ = 48000.0f;
    float bits_ = 8.0f;
    float accentGain_ = 1.0f;
};

class VintageElectronicsStage final {
public:
    VintageElectronicsStage() noexcept {
        bypassDc_.setCutoff(15.0f, 48000.0f);
        postModernDc_.setCutoff(16.0f, 48000.0f);
    }

    void reset() noexcept {
        dmx_.reset();
        lm2_.reset();
        r100_.reset();
        roland_.reset();
        bypassDc_.reset();
        postModernDc_.reset();
    }

    void trigger(const ElectronicsConfig& cfg, float sampleRate, uint64_t unitSeed) noexcept {
        config_ = cfg;
        const float sr = clampSampleRate(sampleRate);
        bypassDc_.reset();
        bypassDc_.setCutoff(15.0f, sr);
        postModernDc_.reset();
        postModernDc_.setCutoff(16.0f, sr);

        switch (cfg.machine) {
            case MachineId::DMX:  dmx_.trigger(cfg, sampleRate, unitSeed);  break;
            case MachineId::LM2:  lm2_.trigger(cfg, sampleRate, unitSeed);  break;
            case MachineId::R100: r100_.trigger(cfg, sampleRate, unitSeed); break;
            case MachineId::TR707:
            case MachineId::TR727: roland_.trigger(cfg, sampleRate); break;
        }
    }

    /** Click-free live parameter update during a sounding voice (Modern Mode / glide). */
    void updateLiveConfig(const ElectronicsConfig& cfg) noexcept {
        config_ = cfg;
        switch (cfg.machine) {
            case MachineId::DMX:  dmx_.updateLiveConfig(cfg);  break;
            case MachineId::LM2:  lm2_.updateLiveConfig(cfg);  break;
            case MachineId::R100: r100_.updateLiveConfig(cfg); break;
            case MachineId::TR707:
            case MachineId::TR727: roland_.updateLiveConfig(cfg); break;
        }
    }

    float process(float x, DeterministicRng& rng) noexcept {
        float y = sanitizeFinite(x);

        // Anti double-application: bypass vintage DAC/clock/analog coloration during
        // isolated acoustic analysis or pre-electronics reference fitting.
        if (config_.calibrationBypassElectronics) {
            return sanitizeFinite(bypassDc_.processHighPass(y));
        }

        switch (config_.machine) {
            case MachineId::DMX:  y = dmx_.process(y, config_, rng);  break;
            case MachineId::LM2:  y = lm2_.process(y, config_, rng);  break;
            case MachineId::R100: y = r100_.process(y, config_, rng); break;
            case MachineId::TR707:
            case MachineId::TR727: y = roland_.process(y, config_, rng); break;
        }

        // Modern Mode post-electronics creative shaping (Trap / Drill / Phonk / Boom Bap)
        if (config_.modernMode) {
            if (config_.modernSaturation > 1.0e-4f) {
                y = analogSaturate(y, config_.modernSaturation, 0.10f);
            }
            if (config_.softClipAmount > 1.0e-4f) {
                y = softClip(y, config_.softClipAmount);
            }
            if (config_.hardClipAmount > 1.0e-4f) {
                y = hardClip(y, config_.hardClipAmount);
            }
            if (config_.modernSaturation > 1.0e-4f || config_.softClipAmount > 1.0e-4f || config_.hardClipAmount > 1.0e-4f) {
                y = postModernDc_.processHighPass(y);
            }
        }

        return clampf(sanitizeFinite(y), -2.0f, 2.0f);
    }

    const ElectronicsConfig& config() const noexcept { return config_; }

private:
    ElectronicsConfig config_{};
    DmxElectronics    dmx_{};
    Lm2Electronics    lm2_{};
    R100Electronics   r100_{};
    RolandElectronics roland_{};
    OnePoleTpt        bypassDc_{};
    OnePoleTpt        postModernDc_{};
};

} // namespace vde::dsp::electronics
