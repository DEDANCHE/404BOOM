#pragma once

#include <atomic>
#include <cstddef>
#include <type_traits>

namespace vde {

/**
 * Lock-free, wait-free Single-Producer Single-Consumer (SPSC) ring buffer
 * for non-blocking UI/MIDI -> audio callback communication.
 * Capacity must be a power of two; T must be trivially copyable (no heap/throw).
 */
template <typename T, size_t Capacity>
class LockFreeRingBuffer final {
    static_assert((Capacity >= 2) && ((Capacity & (Capacity - 1)) == 0),
                  "LockFreeRingBuffer capacity must be a power of two >= 2");
    static_assert(std::is_trivially_copyable<T>::value,
                  "LockFreeRingBuffer element type must be trivially copyable");

public:
    LockFreeRingBuffer() noexcept = default;

    void clear() noexcept {
        readIdx_.store(0, std::memory_order_relaxed);
        writeIdx_.store(0, std::memory_order_relaxed);
    }

    bool push(const T& item) noexcept {
        const size_t w = writeIdx_.load(std::memory_order_relaxed);
        const size_t next = (w + 1u) & kMask;
        if (next == readIdx_.load(std::memory_order_acquire)) {
            return false; // full
        }
        storage_[w] = item;
        writeIdx_.store(next, std::memory_order_release);
        return true;
    }

    bool pop(T& outItem) noexcept {
        const size_t r = readIdx_.load(std::memory_order_relaxed);
        if (r == writeIdx_.load(std::memory_order_acquire)) {
            return false; // empty
        }
        outItem = storage_[r];
        readIdx_.store((r + 1u) & kMask, std::memory_order_release);
        return true;
    }

    bool empty() const noexcept {
        return readIdx_.load(std::memory_order_acquire) ==
               writeIdx_.load(std::memory_order_acquire);
    }

    size_t approxSize() const noexcept {
        const size_t w = writeIdx_.load(std::memory_order_acquire);
        const size_t r = readIdx_.load(std::memory_order_acquire);
        return (w - r) & kMask;
    }

private:
    static constexpr size_t kMask = Capacity - 1u;

    alignas(64) std::atomic<size_t> writeIdx_{0};
    alignas(64) std::atomic<size_t> readIdx_{0};
    T storage_[Capacity]{};
};

} // namespace vde
