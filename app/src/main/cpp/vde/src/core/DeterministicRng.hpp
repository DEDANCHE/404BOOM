#pragma once

#include <cstdint>

namespace vde {

/**
 * Deterministic, real-time-safe 64-bit XorShift* PRNG.
 * Zero allocations, exact bit-for-bit reproducibility across platforms.
 */
class DeterministicRng final {
public:
    explicit DeterministicRng(uint64_t seed = 0x9E3779B97F4A7C15ULL) noexcept {
        reseed(seed);
    }

    void reseed(uint64_t seed) noexcept {
        // SplitMix64 mixing avoids zero/low-entropy initial state
        uint64_t z = seed + 0x9E3779B97F4A7C15ULL;
        z = (z ^ (z >> 30)) * 0xBF58476D1CE4E5B9ULL;
        z = (z ^ (z >> 27)) * 0x94D049BB133111EBULL;
        state_ = z ^ (z >> 31);
        if (state_ == 0ULL) state_ = 0xD1B54A32D192ED03ULL;
    }

    uint64_t nextU64() noexcept {
        uint64_t x = state_;
        x ^= x >> 12;
        x ^= x << 25;
        x ^= x >> 27;
        state_ = x;
        return x * 0x2545F4914F6CDD1DULL;
    }

    uint32_t nextU32() noexcept {
        return static_cast<uint32_t>(nextU64() >> 32);
    }

    /** Uniform float in [0.0f, 1.0f). */
    float nextFloat01() noexcept {
        const uint32_t u = nextU32() >> 8; // 24-bit mantissa precision
        return static_cast<float>(u) * (1.0f / 16777216.0f);
    }

    /** Uniform bipolar float in [-1.0f, +1.0f). */
    float nextBipolar() noexcept {
        return nextFloat01() * 2.0f - 1.0f;
    }

    /** Fast zero-mean approximate Gaussian (std dev ~0.58, bounded [-1, +1]). */
    float nextApproxGaussian() noexcept {
        const float sum = nextBipolar() + nextBipolar() + nextBipolar();
        return sum * (1.0f / 3.0f);
    }

    /** Deterministic signed tolerance multiplier in [1 - frac, 1 + frac]. */
    float nextTolerance(float frac) noexcept {
        return 1.0f + nextBipolar() * frac;
    }

private:
    uint64_t state_ = 0xD1B54A32D192ED03ULL;
};

} // namespace vde
