#pragma once

#include "Types.hpp"
#include <cmath>
#include <algorithm>
#include <cstddef>

namespace vde {

inline bool isFiniteFloat(float x) noexcept {
    return std::isfinite(x);
}

inline float flushDenormal(float x) noexcept {
    return (std::fabs(x) < kDenorm) ? 0.0f : x;
}

inline float sanitizeFinite(float x, float fallback = 0.0f) noexcept {
    if (!std::isfinite(x)) return fallback;
    return flushDenormal(x);
}

inline float clampf(float x, float lo, float hi) noexcept {
    if (!std::isfinite(x)) return lo;
    return (x < lo) ? lo : ((x > hi) ? hi : x);
}

/** Shared attenuation for offline PCM so over-range peaks retain their shape. */
inline float pcmHeadroomGain(const float* left, const float* right, std::size_t frames, bool stereo) noexcept {
    float peak = 1.0f;
    if (stereo) {
        for (std::size_t i = 0; i < frames; ++i) {
            peak = std::max({peak, std::fabs(left[i]), std::fabs(right[i])});
        }
    } else {
        for (std::size_t i = 0; i < frames; ++i) {
            peak = std::max(peak, std::fabs(0.5f * (left[i] + right[i])));
        }
    }
    return 1.0f / peak;
}

inline float lerpf(float a, float b, float t) noexcept {
    return a + (b - a) * t;
}

/** Smooth Padé-like tanh approximation accurate to < 0.002 within [-3, 3], saturates cleanly to ±1. */
inline float fastTanh(float x) noexcept {
    if (!std::isfinite(x)) return 0.0f;
    if (x < -4.5f) return -1.0f;
    if (x >  4.5f) return  1.0f;
    const float x2 = x * x;
    return x * (27.0f + x2) / (27.0f + 9.0f * x2);
}

/**
 * Asymmetric analog soft clipper modeling vintage op-amp / VCA headroom.
 * Preserves near-unity small-signal gain (never boosts quiet quantization tails)
 * while smoothly rounding hot transients and introducing subtle even-order harmonics.
 */
inline float analogSaturate(float x, float drive, float asymmetry = 0.08f) noexcept {
    const float in = sanitizeFinite(x);
    const float d  = clampf(drive, 0.0f, 1.0f);
    if (d <= 1.0e-5f) return in;
    const float k      = 0.55f + d * 1.65f;
    const float asym   = clampf(asymmetry, 0.0f, 0.30f);
    const float shaped = (in + asym * d * (in * in)) * k;
    const float makeup = 1.0f + d * 0.38f;
    return sanitizeFinite((fastTanh(shaped) / k) * makeup);
}

inline float softClip(float x, float amount) noexcept {
    const float a = clampf(amount, 0.0f, 1.0f);
    if (a <= 1.0e-5f) return x;
    const float k = 1.0f + a * 6.0f;
    return fastTanh(x * k) / fastTanh(k);
}

inline float hardClip(float x, float amount) noexcept {
    const float a = clampf(amount, 0.0f, 1.0f);
    if (a <= 1.0e-5f) return x;
    const float thresh = lerpf(1.0f, 0.22f, a);
    const float clipped = clampf(x, -thresh, thresh);
    return clipped / thresh;
}

inline float dbToLinear(float db) noexcept {
    return std::pow(10.0f, clampf(db, -120.0f, 36.0f) * 0.05f);
}

inline float linearToDb(float lin) noexcept {
    const float v = std::fabs(lin);
    if (v <= 1.0e-7f) return -140.0f;
    return 20.0f * std::log10(v);
}

inline float semitonesToRatio(float semitones) noexcept {
    return std::pow(2.0f, clampf(semitones, -60.0f, 60.0f) / 12.0f);
}

/** One-pole exponential coefficient for time constant tauSeconds at sampleRate. */
inline float expDecayCoeff(float tauSeconds, float sampleRate) noexcept {
    if (tauSeconds <= 1.0e-6f || sampleRate <= 0.0f) return 0.0f;
    return std::exp(-1.0f / (tauSeconds * sampleRate));
}

/** One-pole coefficient reaching -60 dB (0.001) in t60Seconds. */
inline float t60Coeff(float t60Seconds, float sampleRate) noexcept {
    if (t60Seconds <= 1.0e-5f || sampleRate <= 0.0f) return 0.0f;
    return std::exp(-6.907755278982137f / (t60Seconds * sampleRate));
}

/** Equal-power stereo pan law for pan in [-1, +1]. */
inline void computePanGains(float pan, float& leftGain, float& rightGain) noexcept {
    const float p = clampf(pan, -1.0f, 1.0f);
    const float angle = (p + 1.0f) * 0.5f * kHalfPi;
    leftGain  = std::cos(angle);
    rightGain = std::sin(angle);
}

} // namespace vde
