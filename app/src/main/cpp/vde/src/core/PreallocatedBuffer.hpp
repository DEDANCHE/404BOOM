#pragma once

#include "MathUtils.hpp"
#include <array>
#include <cstddef>
#include <algorithm>

namespace vde {

/** Fixed-capacity preallocated float buffer (zero dynamic allocations). */
template <size_t MaxSize>
class PreallocatedBuffer final {
public:
    void clear() noexcept {
        data_.fill(0.0f);
        length_ = 0;
    }

    void resize(size_t n) noexcept {
        length_ = (n > MaxSize) ? MaxSize : n;
    }

    float& operator[](size_t i) noexcept { return data_[i]; }
    const float& operator[](size_t i) const noexcept { return data_[i]; }

    float* data() noexcept { return data_.data(); }
    const float* data() const noexcept { return data_.data(); }

    size_t size() const noexcept { return length_; }
    constexpr size_t capacity() const noexcept { return MaxSize; }

private:
    std::array<float, MaxSize> data_{};
    size_t length_ = 0;
};

/**
 * Preallocated power-of-two fractional circular delay line for waveguides and micro-reverb.
 */
template <size_t MaxDelaySamples>
class CircularDelayLine final {
    static_assert((MaxDelaySamples >= 4) && ((MaxDelaySamples & (MaxDelaySamples - 1)) == 0),
                  "CircularDelayLine size must be a power of two >= 4");

public:
    void clear() noexcept {
        buf_.fill(0.0f);
        writePos_ = 0;
    }

    void write(float sample) noexcept {
        buf_[writePos_] = sanitizeFinite(sample);
        writePos_ = (writePos_ + 1u) & kMask;
    }

    /**
     * Reads the sample written `delaySamples` calls ago (exact z^{-delaySamples}
     * convention when read before the current tick's `write()`, for delaySamples >= 1).
     */
    float readInt(size_t delaySamples) const noexcept {
        const size_t d = (delaySamples < 1u)
            ? 1u
            : ((delaySamples >= MaxDelaySamples) ? (MaxDelaySamples - 1u) : delaySamples);
        const size_t idx = (writePos_ - d) & kMask;
        return buf_[idx];
    }

    /** Linearly interpolated fractional delay read (exact z^{-delaySamples}, delay >= 1.0). */
    float readFrac(float delaySamples) const noexcept {
        const float maxD = static_cast<float>(MaxDelaySamples - 2u);
        const float d = clampf(delaySamples, 1.0f, maxD);
        const size_t i0 = static_cast<size_t>(d);
        const float frac = d - static_cast<float>(i0);
        const float s0 = readInt(i0);
        const float s1 = readInt(i0 + 1u);
        return s0 + frac * (s1 - s0);
    }

private:
    static constexpr size_t kMask = MaxDelaySamples - 1u;
    std::array<float, MaxDelaySamples> buf_{};
    size_t writePos_ = 0;
};

} // namespace vde
