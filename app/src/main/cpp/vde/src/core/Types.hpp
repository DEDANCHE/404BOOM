#pragma once

#include <cmath>
#include <cstddef>
#include <cstdint>

#if defined(__SSE__) || defined(_M_X64) || (defined(_M_IX86_FP) && _M_IX86_FP >= 1)
#include <xmmintrin.h>
#define VDE_ARCH_SSE 1
#endif

#if defined(__SSE2__) || defined(_M_X64) || (defined(_M_IX86_FP) && _M_IX86_FP >= 2)
#define VDE_ARCH_SSE2 1
#endif

#if defined(__aarch64__) || defined(_M_ARM64)
#define VDE_ARCH_ARM64 1
#endif

#ifndef VDE_MAX_VOICES
#define VDE_MAX_VOICES 32
#endif

#ifndef VDE_DEFAULT_MODE_BUDGET
#define VDE_DEFAULT_MODE_BUDGET 12
#endif

namespace vde {

constexpr float kPi      = 3.14159265358979323846f;
constexpr float kTwoPi   = 6.28318530717958647692f;
constexpr float kHalfPi  = 1.57079632679489661923f;
constexpr float kEps     = 1.0e-12f;
constexpr float kDenorm  = 1.0e-20f;

constexpr float kMinSampleRate = 44100.0f;
constexpr float kMaxSampleRate = 96000.0f;
constexpr int   kMaxVoices     = VDE_MAX_VOICES;
constexpr int   kMaxModalModes = 16;

enum class MachineId : uint8_t {
    DMX  = 0,
    LM2  = 1,
    R100 = 2,
    TR707 = 3,
    TR727 = 4
};

constexpr bool isRolandMachine(MachineId machine) noexcept {
    return machine == MachineId::TR707 || machine == MachineId::TR727;
}

enum class EngineMode : uint8_t {
    Original = 0,
    Modern   = 1
};

enum class VoiceFamily : uint8_t {
    Kick        = 0,
    Snare       = 1,
    TomConga    = 2,
    CymbalHiHat = 3,
    Clap        = 4,
    Metallic    = 5,
    Shaker      = 6,
    WoodRim     = 7
};

enum class ModernStyle : uint8_t {
    None         = 0,
    Trap         = 1,
    Drill        = 2,
    Hoodtrap     = 3,
    Phonk        = 4,
    BoomBap      = 5,
    Dancehall90s = 6
};

enum class ChokeGroup : uint8_t {
    None    = 0,
    HiHat   = 1,
    Cymbal  = 2,
    Perc    = 3,
    SharedVoice1 = 4,
    SharedVoice2 = 5,
    SharedVoice3 = 6,
    SharedVoice4 = 7,
    SharedVoice5 = 8,
    SharedVoice6 = 9,
    SharedVoice7 = 10
};

inline bool isSupportedSampleRate(float sr) noexcept {
    return sr == 44100.0f || sr == 48000.0f || sr == 88200.0f || sr == 96000.0f;
}

inline float clampSampleRate(float sr) noexcept {
    if (!std::isfinite(sr) || sr < kMinSampleRate) return kMinSampleRate;
    if (sr > kMaxSampleRate) return kMaxSampleRate;
    return sr;
}

/**
 * RAII hardware Flush-To-Zero (FTZ) / Denormals-Are-Zero (DAZ) scope guard
 * for deterministic real-time audio callbacks on x86_64 and ARM64.
 */
class DenormalGuard final {
public:
    DenormalGuard() noexcept {
#if defined(VDE_ARCH_SSE)
        savedCsr_ = _mm_getcsr();
#if defined(VDE_ARCH_SSE2)
        // Bit 15 = FTZ, Bit 6 = DAZ (DAZ requires SSE2)
        _mm_setcsr(savedCsr_ | 0x8040u);
#else
        // Bit 15 = FTZ
        _mm_setcsr(savedCsr_ | 0x8000u);
#endif
#elif defined(VDE_ARCH_ARM64) && (defined(__clang__) || defined(__GNUC__))
        uint64_t fpcr = 0;
        __asm__ __volatile__("mrs %0, fpcr" : "=r"(fpcr));
        savedFpcr_ = fpcr;
        // Bit 24 = FZ (Flush-to-Zero)
        fpcr |= (1ULL << 24);
        __asm__ __volatile__("msr fpcr, %0" : : "r"(fpcr));
#endif
    }

    ~DenormalGuard() noexcept {
#if defined(VDE_ARCH_SSE)
        _mm_setcsr(savedCsr_);
#elif defined(VDE_ARCH_ARM64) && (defined(__clang__) || defined(__GNUC__))
        __asm__ __volatile__("msr fpcr, %0" : : "r"(savedFpcr_));
#endif
    }

    DenormalGuard(const DenormalGuard&) = delete;
    DenormalGuard& operator=(const DenormalGuard&) = delete;

private:
#if defined(VDE_ARCH_SSE)
    unsigned int savedCsr_ = 0;
#elif defined(VDE_ARCH_ARM64) && (defined(__clang__) || defined(__GNUC__))
    uint64_t savedFpcr_ = 0;
#endif
};

} // namespace vde
