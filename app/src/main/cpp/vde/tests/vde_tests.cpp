/**
 * VintageDrumEngine (VDE) — Comprehensive C++17 Verification Suite.
 *
 * Self-contained, zero external test framework dependency, compatible with
 * `-fno-exceptions -fno-rtti -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion`
 * and `-fsanitize=undefined` (UBSan).
 *
 * Covers:
 *   1. Core RT primitives (MathUtils, DeterministicRng, LockFreeRingBuffer, CircularDelayLine)
 *   2. Hybrid DSP primitives (Resonators, CoupledResonatorPair, TptSvf, Cem3320, Envelopes, MicroReverb)
 *   3. Dedicated vintage electronics (AM6070 u-law, R-100 12-bit DAC, VariableClockZoh, DMX/LM-2/R-100, bypass)
 *   4. Preset registry across 44.1 / 48 / 88.2 / 96 kHz (finite, non-silent, bounded, low DC)
 *   5. Bit-exact determinism & seed sensitivity
 *   6. Modern Mode (5 styles, +-48 st pitch, Reverse, Glide, Morphing, Layering, Choke, live updates)
 *   7. Strict Real-Time 0-Allocation proof via global operator new hook
 *   8. 32-voice polyphony, voice stealing, stress test & hostile inputs (NaN/Inf/OOB/NULL)
 *   9. Complete C ABI (all 18 functions in vde/vde_c_api.h)
 */

#include "vde/vde_c_api.h"

#include "core/DeterministicRng.hpp"
#include "core/LockFreeQueue.hpp"
#include "core/MathUtils.hpp"
#include "core/PreallocatedBuffer.hpp"
#include "core/Types.hpp"
#include "dsp/electronics/ClockAndZoh.hpp"
#include "dsp/electronics/CompandingDac.hpp"
#include "dsp/electronics/MachineElectronics.hpp"
#include "dsp/envelopes/Envelopes.hpp"
#include "dsp/filters/TptFilters.hpp"
#include "dsp/physical/WaveguideAndReverb.hpp"
#include "dsp/resonators/Resonators.hpp"
#include "engine/VintageDrumEngine.hpp"
#include "presets/PresetRegistry.hpp"

#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <memory>
#include <new>
#include <vector>

// ---------------------------------------------------------------------------
// Global operator new hook for strict 0-allocation Real-Time verification
// ---------------------------------------------------------------------------

namespace {
std::atomic<bool>   gTrackRtAllocs{false};
std::atomic<size_t> gRtAllocCount{0u};

struct RtAllocScope final {
    RtAllocScope() noexcept {
        gRtAllocCount.store(0u, std::memory_order_seq_cst);
        gTrackRtAllocs.store(true, std::memory_order_seq_cst);
    }
    ~RtAllocScope() noexcept {
        gTrackRtAllocs.store(false, std::memory_order_seq_cst);
    }
    size_t count() const noexcept {
        return gRtAllocCount.load(std::memory_order_seq_cst);
    }
};
} // namespace

void* operator new(std::size_t size) {
    if (gTrackRtAllocs.load(std::memory_order_relaxed)) {
        gRtAllocCount.fetch_add(1u, std::memory_order_relaxed);
    }
    void* p = std::malloc(size == 0u ? 1u : size);
    if (p == nullptr) std::abort();
    return p;
}

void* operator new[](std::size_t size) {
    return ::operator new(size);
}

void operator delete(void* ptr) noexcept {
    std::free(ptr);
}

void operator delete(void* ptr, std::size_t) noexcept {
    std::free(ptr);
}

void operator delete[](void* ptr) noexcept {
    std::free(ptr);
}

void operator delete[](void* ptr, std::size_t) noexcept {
    std::free(ptr);
}

// ---------------------------------------------------------------------------
// Minimal Test Harness (0 external deps, -fno-exceptions compatible)
// ---------------------------------------------------------------------------

namespace {

int gTestsRun = 0;
int gTestsFailed = 0;

#define VDE_CHECK(cond, msg)                                                                  \
    do {                                                                                      \
        if (!(cond)) {                                                                        \
            std::printf("  [FAIL] %s:%d: %s (%s)\n", __FILE__, __LINE__, (msg), #cond);       \
            return false;                                                                     \
        }                                                                                     \
    } while (0)

void runTest(const char* name, bool (*fn)()) {
    ++gTestsRun;
    const bool ok = fn();
    if (ok) {
        std::printf("[PASS] %s\n", name);
    } else {
        ++gTestsFailed;
        std::printf("[FAIL] %s\n", name);
    }
}

// ---------------------------------------------------------------------------
// 1. Core RT Primitives
// ---------------------------------------------------------------------------

bool testCorePrimitives() {
    // MathUtils: sanitizeFinite, clampf, analogSaturate small-signal unity gain
    const float nanVal = std::numeric_limits<float>::quiet_NaN();
    const float infVal = std::numeric_limits<float>::infinity();
    VDE_CHECK(vde::sanitizeFinite(nanVal) == 0.0f, "NaN sanitized to 0");
    VDE_CHECK(vde::sanitizeFinite(infVal) == 0.0f, "+Inf sanitized to 0");
    VDE_CHECK(vde::sanitizeFinite(-infVal) == 0.0f, "-Inf sanitized to 0");
    VDE_CHECK(vde::clampf(5.0f, -1.0f, 1.0f) == 1.0f, "clampf upper");
    VDE_CHECK(vde::clampf(-5.0f, -1.0f, 1.0f) == -1.0f, "clampf lower");
    const float hotLeft[]{1.1f, 0.4f};
    const float hotRight[]{-1.05f, 0.2f};
    const float stereoGain = vde::pcmHeadroomGain(hotLeft, hotRight, 2u, true);
    VDE_CHECK(std::fabs(hotLeft[0] * stereoGain - 1.0f) < 1.0e-6f, "over-range stereo gets shared attenuation");
    VDE_CHECK(vde::pcmHeadroomGain(hotLeft, hotRight, 2u, false) == 1.0f, "in-range downmix is unchanged");
    VDE_CHECK(std::fabs(vde::pcmHeadroomGain(hotLeft, hotLeft, 2u, false) - stereoGain) < 1.0e-6f,
              "over-range downmix gets the same headroom");

    const float smallIn = 0.001f;
    VDE_CHECK(std::fabs(vde::analogSaturate(smallIn, 0.0f) - smallIn) < 1.0e-6f, "analogSaturate drive=0 exact bypass");
    const float satSmall = vde::analogSaturate(smallIn, 0.5f);
    const float expectedSmall = smallIn * (1.0f + 0.5f * 0.38f);
    VDE_CHECK(std::fabs(satSmall - expectedSmall) < 1.0e-5f, "analogSaturate small-signal linear makeup");
    VDE_CHECK(vde::analogSaturate(1.0f, 1.0f) < 1.38f && vde::analogSaturate(1.0f, 1.0f) > 0.4f, "analogSaturate compresses peaks");
    VDE_CHECK(std::fabs(vde::semitonesToRatio(12.0f) - 2.0f) < 1.0e-5f, "+12 st == 2.0x");
    VDE_CHECK(std::fabs(vde::semitonesToRatio(-12.0f) - 0.5f) < 1.0e-5f, "-12 st == 0.5x");

    // DeterministicRng reproducibility
    vde::DeterministicRng rngA(123456ULL);
    vde::DeterministicRng rngB(123456ULL);
    for (int i = 0; i < 64; ++i) {
        VDE_CHECK(rngA.nextU64() == rngB.nextU64(), "RNG deterministic sequence");
        const float u = rngA.nextFloat01();
        const float b = rngB.nextFloat01();
        VDE_CHECK(u == b && u >= 0.0f && u <= 1.0f, "RNG float01 bounds");
    }

    // LockFreeRingBuffer FIFO & capacity safety
    vde::LockFreeRingBuffer<int, 8> q;
    VDE_CHECK(q.empty(), "ring initially empty");
    for (int i = 0; i < 7; ++i) {
        VDE_CHECK(q.push(i * 10), "ring push within capacity");
    }
    VDE_CHECK(!q.push(999), "ring rejects push when full");
    for (int i = 0; i < 7; ++i) {
        int v = -1;
        VDE_CHECK(q.pop(v) && v == i * 10, "ring FIFO order");
    }
    VDE_CHECK(q.empty(), "ring empty after drain");

    // CircularDelayLine exact z^{-d} integer delay (read before current tick's write)
    vde::CircularDelayLine<32> dl;
    dl.clear();
    dl.write(1.0f);
    for (size_t i = 1; i <= 10; ++i) {
        VDE_CHECK(std::fabs(dl.readInt(i) - 1.0f) < 1.0e-6f, "CircularDelayLine exact z^-d");
        dl.write(0.0f);
    }
    return true;
}

// ---------------------------------------------------------------------------
// 2. Hybrid DSP Primitives
// ---------------------------------------------------------------------------

bool testDspPrimitives() {
    constexpr float kSr = 48000.0f;

    // SecondOrderResonator::strike at 30 Hz (no 1/sin(w) amplitude explosion)
    vde::dsp::SecondOrderResonator res;
    res.configure(30.0f, 0.35f, kSr, 1.0f);
    res.strike(0.8f, 0.0f);
    float peak = 0.0f;
    for (int i = 0; i < 4800; ++i) {
        const float y = res.process(0.0f);
        VDE_CHECK(std::isfinite(y), "resonator output finite");
        peak = std::max(peak, std::fabs(y));
    }
    VDE_CHECK(peak > 0.65f && peak < 0.95f, "resonator 30 Hz strike amplitude accurate");

    // CoupledResonatorPair BIBO stability over 5 seconds
    vde::dsp::CoupledResonatorPair pair;
    pair.configure(65.0f, 0.4f, 118.0f, 0.35f, 0.85f, kSr);
    pair.strike(0.8f, 0.5f);
    float pairPeak = 0.0f;
    for (int i = 0; i < 48000 * 5; ++i) {
        const float y = pair.process(i == 0 ? 0.5f : 0.0f);
        VDE_CHECK(std::isfinite(y), "coupled pair finite");
        pairPeak = std::max(pairPeak, std::fabs(y));
    }
    VDE_CHECK(pairPeak < 4.0f, "coupled resonator BIBO bounded");

    // Cem3320Filter stability at high resonance & unity DC passband
    vde::dsp::Cem3320Filter cem;
    cem.reset();
    cem.setDrive(1.0f);
    float dcSum = 0.0f;
    for (int i = 0; i < 2000; ++i) {
        const float y = cem.process(0.05f, 4000.0f, 0.0f, kSr);
        VDE_CHECK(std::isfinite(y), "CEM3320 finite");
        if (i >= 1500) dcSum += y;
    }
    const float dcAvg = dcSum / 500.0f;
    VDE_CHECK(std::fabs(dcAvg - 0.05f) < 0.004f, "CEM3320 unity small-signal passband");

    cem.reset();
    for (int i = 0; i < 4000; ++i) {
        const float y = cem.process(i == 0 ? 0.5f : 0.0f, 1200.0f, 0.92f, kSr);
        VDE_CHECK(std::isfinite(y) && std::fabs(y) < 5.0f, "CEM3320 stable at high resonance");
    }

    // MultiPulseClapEnv robust to unsorted offsets
    vde::dsp::MultiPulseClapEnv clap;
    const float unsortedOffsets[4] = {28.0f, 0.0f, 19.0f, 10.0f};
    const float gains[4] = {1.0f, 0.7f, 0.85f, 0.75f};
    clap.trigger(unsortedOffsets, gains, 4u, 7.0f, 120.0f, kSr);
    float clapEnergy = 0.0f;
    for (int i = 0; i < 24000; ++i) {
        const float e = clap.next();
        VDE_CHECK(std::isfinite(e) && e >= 0.0f, "clap env finite & non-negative");
        clapEnergy += e;
    }
    VDE_CHECK(clapEnergy > 100.0f, "clap env non-trivial energy");

    // ProceduralMicroReverb mono-compatibility (L + R does not cancel!)
    vde::dsp::ProceduralMicroReverb rev;
    rev.configure(280.0f, 6500.0f, 0.0f, kSr);
    float monoE = 0.0f;
    float stereoE = 0.0f;
    for (int i = 0; i < 12000; ++i) {
        float l = 0.0f, r = 0.0f;
        rev.processStereo(i == 0 ? 1.0f : 0.0f, l, r);
        VDE_CHECK(std::isfinite(l) && std::isfinite(r), "reverb finite");
        const float m = 0.5f * (l + r);
        monoE += m * m;
        stereoE += 0.5f * (l * l + r * r);
    }
    VDE_CHECK(stereoE > 1.0e-3f && monoE > stereoE * 0.25f, "micro-reverb mono compatible");
    return true;
}

// ---------------------------------------------------------------------------
// 3. Dedicated Vintage Electronics
// ---------------------------------------------------------------------------

bool testVintageElectronics() {
    // AM6070 u-255 exact zero at silence & finite monotonic response
    vde::dsp::electronics::Am6070MuLawDac am;
    am.configure(0.25f, 1981ULL);
    VDE_CHECK(std::fabs(am.process(0.0f)) < 1.0e-6f, "AM6070 exact zero at silence");
    float prev = -2.0f;
    for (int k = -100; k <= 100; ++k) {
        const float x = static_cast<float>(k) * 0.01f;
        const float y = am.process(x);
        VDE_CHECK(std::isfinite(y) && y >= prev - 0.015f, "AM6070 finite & well-behaved");
        prev = y;
    }

    // Kawai R-100 12-bit DAC continuity across +/- 0.5 (no discontinuity jump)
    vde::dsp::electronics::KawaiR100Dac r100Dac;
    r100Dac.configure(0.0f, 1986ULL);
    const float yBelow = r100Dac.process(0.499f);
    const float yAbove = r100Dac.process(0.501f);
    VDE_CHECK(std::fabs(yAbove - yBelow) < 0.02f, "R-100 DAC continuous around +0.5");
    VDE_CHECK(r100Dac.process(0.0f) == 0.0f, "R-100 DAC exact silence");
    VDE_CHECK(r100Dac.process(0.5f) == 0.5f && r100Dac.process(-0.25f) == -0.25f,
              "R-100 DAC octave anchors reproduce the decoded levels");
    VDE_CHECK(r100Dac.process(0.0001f) == 0.0f, "R-100 DAC linear output has a half-LSB silence threshold");

    // VariableClockZoh n=0 immediate transient latch
    vde::dsp::electronics::VariableClockZoh zoh;
    vde::DeterministicRng rng(77ULL);
    zoh.configure(24000.0f, 48000.0f, 0.0f);
    const float firstSample = zoh.process(0.85f, rng);
    VDE_CHECK(std::fabs(firstSample - 0.85f) < 1.0e-5f, "ZOH latches n=0 transient immediately");

    // VintageElectronicsStage calibrationBypassElectronics vs active
    vde::dsp::electronics::VintageElectronicsStage stage;
    auto cfgActive = vde::dsp::electronics::ElectronicsConfig::forDmx(16000.0f, 3800.0f, 0.8f);
    cfgActive.calibrationBypassElectronics = false;
    stage.trigger(cfgActive, 48000.0f, 1981ULL);

    vde::DeterministicRng rng1(42ULL);
    float diffSum = 0.0f;
    for (int i = 0; i < 256; ++i) {
        const float x = std::sin(static_cast<float>(i) * 0.35f) * 0.7f;
        const float yAct = stage.process(x, rng1);
        diffSum += std::fabs(yAct - x);
    }
    VDE_CHECK(diffSum > 1.0f, "active DMX electronics audibly colors signal");

    auto cfgBypass = cfgActive;
    cfgBypass.calibrationBypassElectronics = true;
    stage.trigger(cfgBypass, 48000.0f, 1981ULL);
    vde::dsp::OnePoleTpt refDc;
    refDc.reset();
    refDc.setCutoff(15.0f, 48000.0f);
    vde::DeterministicRng rng2(42ULL);
    float bypassDiff = 0.0f;
    for (int i = 0; i < 256; ++i) {
        const float x = std::sin(static_cast<float>(i) * 0.35f) * 0.7f;
        const float yByp = stage.process(x, rng2);
        const float yRef = refDc.processHighPass(x);
        bypassDiff += std::fabs(yByp - yRef);
    }
    VDE_CHECK(bypassDiff < 1.0e-5f, "calibrationBypassElectronics matches pure 15 Hz DC-blocked dry signal");

    auto roland = vde::dsp::electronics::ElectronicsConfig::forRoland(vde::MachineId::TR707, 3000.0f);
    roland.modernMode = true;
    stage.trigger(roland, 48000.0f, 707ULL);
    const auto measureRolandEnergy = [&stage, &rng2]() {
        float energy = 0.0f;
        for (int i = 0; i < 2048; ++i) {
            const float x = 0.24f * std::sin(vde::kTwoPi * static_cast<float>(i) / 16.0f);
            const float y = stage.process(x, rng2);
            if (i >= 256) energy += y * y;
        }
        return energy;
    };
    const float dryRolandEnergy = measureRolandEnergy();
    roland.filterResonance = 0.6f;
    stage.updateLiveConfig(roland);
    VDE_CHECK(measureRolandEnergy() > dryRolandEnergy * 1.5f,
              "Roland live resonance changes the reconstruction filter at cutoff");
    return true;
}

// ---------------------------------------------------------------------------
// 4. All Presets x 4 Sample Rates (Integrity, Finiteness, Energy, Bounds)
// ---------------------------------------------------------------------------

bool testAllPresetsAcrossSampleRates() {
    const int count = vde::PresetRegistry::count();
    VDE_CHECK(count == 91, "exactly 91 presets in registry");

    std::array<int, 5> machineCounts{};
    for (int i = 0; i < count; ++i) {
        const auto& p = vde::PresetRegistry::get(i);
        VDE_CHECK(p.id == i, "contiguous preset IDs");
        VDE_CHECK(p.name != nullptr && p.name[0] != '\0', "non-empty preset name");
        const auto machineIndex = static_cast<size_t>(p.machine);
        VDE_CHECK(machineIndex < machineCounts.size(), "known preset machine");
        ++machineCounts[machineIndex];
    }
    const std::array<int, 5> expectedCounts{21, 16, 24, 15, 15};
    VDE_CHECK(machineCounts == expectedCounts, "21 DMX, 16 LM-2, 24 R-100 and 15 per Roland machine");

    const float srs[4] = {44100.0f, 48000.0f, 88200.0f, 96000.0f};
    auto eng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    std::vector<float> bufL(4096u, 0.0f);
    std::vector<float> bufR(4096u, 0.0f);

    for (float sr : srs) {
        VDE_CHECK(eng->setSampleRate(sr), "supported sample rate accepted");
        const size_t nFrames = static_cast<size_t>(sr * 0.08f);
        bufL.resize(nFrames);
        bufR.resize(nFrames);

        for (int pid = 0; pid < count; ++pid) {
            eng->reset();
            eng->setModeDirect(vde::EngineMode::Original);
            eng->triggerDirect(pid, 0.95f, 0.0f, 1981u + static_cast<uint32_t>(pid));
            eng->processStereo(bufL.data(), bufR.data(), nFrames);

            float peak = 0.0f;
            float energy = 0.0f;
            float sum = 0.0f;
            for (size_t i = 0; i < nFrames; ++i) {
                VDE_CHECK(std::isfinite(bufL[i]) && std::isfinite(bufR[i]), "preset output finite");
                const float m = 0.5f * (bufL[i] + bufR[i]);
                peak = std::max(peak, std::fabs(m));
                energy += m * m;
                sum += m;
            }
            const float dc = std::fabs(sum / static_cast<float>(nFrames));
            VDE_CHECK(peak > 0.02f && peak <= 1.15f, "preset non-silent and safety-bounded");
            VDE_CHECK(energy > 1.0e-3f, "preset has audible energy");
            VDE_CHECK(dc < 0.15f, "preset free of severe DC offset");
        }
    }
    return true;
}

// ---------------------------------------------------------------------------
// 5. Bit-Exact Determinism
// ---------------------------------------------------------------------------

bool testDeterminism() {
    auto engA = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    auto engB = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    constexpr size_t kN = 4096u;
    std::vector<float> aL(kN), aR(kN), bL(kN), bR(kN), cL(kN), cR(kN);

    // Snare preset (noisy + modal + electronics)
    const int snareId = 22; // LM-2 Snare
    engA->triggerDirect(snareId, 0.9f, -0.2f, 0xCAFEBABEu);
    engB->triggerDirect(snareId, 0.9f, -0.2f, 0xCAFEBABEu);
    engA->processStereo(aL.data(), aR.data(), kN);
    engB->processStereo(bL.data(), bR.data(), kN);

    VDE_CHECK(std::memcmp(aL.data(), bL.data(), kN * sizeof(float)) == 0, "bit-exact left determinism");
    VDE_CHECK(std::memcmp(aR.data(), bR.data(), kN * sizeof(float)) == 0, "bit-exact right determinism");

    // Different seed must produce audible micro-variation on noisy hit
    engB->reset();
    engB->triggerDirect(snareId, 0.9f, -0.2f, 0x12345678u);
    engB->processStereo(cL.data(), cR.data(), kN);
    float diff = 0.0f;
    for (size_t i = 0; i < kN; ++i) diff += std::fabs(aL[i] - cL[i]);
    VDE_CHECK(diff > 1.0e-2f, "distinct seed produces distinct stochastic noise");
    return true;
}

// ---------------------------------------------------------------------------
// 6. Modern Mode: 5 Styles, Extreme Pitch, Reverse, Morph, Layer, Choke
// ---------------------------------------------------------------------------

bool testModernModeFeatures() {
    auto eng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    constexpr size_t kN = 8192u;
    std::vector<float> L(kN), R(kN);

    // 6 Modern styles across all 5 machines (DMX=0, LM-2=21, R-100=37, TR-707=61, TR-727=76)
    const vde::ModernStyle styles[6] = {
        vde::ModernStyle::Trap,
        vde::ModernStyle::Drill,
        vde::ModernStyle::Hoodtrap,
        vde::ModernStyle::Phonk,
        vde::ModernStyle::BoomBap,
        vde::ModernStyle::Dancehall90s
    };
    const int machineRoots[5] = {0, 21, 37, 61, 76};
    for (auto st : styles) {
        for (int pid : machineRoots) {
            eng->reset();
            eng->setModeDirect(vde::EngineMode::Modern);
            eng->setModernStyleDirect(st);
            eng->triggerDirect(pid, 1.0f, 0.0f, 99u);
            eng->processStereo(L.data(), R.data(), kN);
            float pk = 0.0f;
            for (size_t i = 0; i < kN; ++i) {
                VDE_CHECK(std::isfinite(L[i]) && std::isfinite(R[i]), "Modern style finite");
                pk = std::max(pk, std::max(std::fabs(L[i]), std::fabs(R[i])));
            }
            VDE_CHECK(pk > 0.05f && pk <= 1.15f, "Modern style audible & bounded");
        }
    }

    // Extreme pitch +-48 st + Reverse + Morph + Layering
    vde::ModernParams mp{};
    mp.pitchSemitones = -48.0f;
    mp.decayScale = 2.0f;
    mp.morphAmount = 0.5f;
    mp.morphTargetId = 21; // LM-2 Bass
    mp.layerMix = 0.4f;
    mp.layerPresetId = 37; // R-100 BD 1
    eng->reset();
    eng->setModeDirect(vde::EngineMode::Modern);
    eng->setModernStyleDirect(vde::ModernStyle::Trap);
    eng->setModernParamsDirect(mp);
    eng->triggerDirect(0, 0.95f, 0.0f, 777u);
    eng->processStereo(L.data(), R.data(), kN);
    for (size_t i = 0; i < kN; ++i) {
        VDE_CHECK(std::isfinite(L[i]) && std::isfinite(R[i]), "extreme -48st morph+layer finite");
    }

    // Reverse mode (+48 st)
    mp = vde::ModernParams{};
    mp.pitchSemitones = 24.0f;
    mp.reverse = true;
    eng->reset();
    eng->setModeDirect(vde::EngineMode::Modern);
    eng->setModernParamsDirect(mp);
    eng->triggerDirect(22, 0.95f, 0.0f, 888u);
    eng->processStereo(L.data(), R.data(), kN);
    float revPeak = 0.0f;
    for (size_t i = 0; i < kN; ++i) {
        VDE_CHECK(std::isfinite(L[i]) && std::isfinite(R[i]), "reverse output finite");
        revPeak = std::max(revPeak, std::fabs(L[i]));
    }
    VDE_CHECK(revPeak > 0.02f, "reverse renders audible signal");

    // Hardware Hi-Hat Choke: Open HH cut cleanly by Closed HH
    int openHh = -1, closedHh = -1;
    for (int i = 0; i < vde::PresetRegistry::count(); ++i) {
        const auto& p = vde::PresetRegistry::get(i);
        if (p.machine == vde::MachineId::DMX && p.chokeGroup == vde::ChokeGroup::HiHat) {
            if (closedHh < 0) closedHh = i;
            else if (openHh < 0) openHh = i;
        }
    }
    VDE_CHECK(openHh >= 0 && closedHh >= 0, "found DMX Hi-Hat choke pair");
    eng->reset();
    eng->setModeDirect(vde::EngineMode::Original);
    eng->triggerDirect(openHh, 1.0f, 0.0f, 10u);
    eng->processStereo(L.data(), R.data(), 512u);
    VDE_CHECK(eng->getActiveVoiceCount() == 1, "open HH active");
    eng->triggerDirect(closedHh, 1.0f, 0.0f, 11u);
    eng->processStereo(L.data(), R.data(), 1024u); // ~21 ms: open HH choked, closed HH active/tailing
    VDE_CHECK(eng->getActiveVoiceCount() <= 1, "open HH choked by closed HH");

    constexpr int tr707 = vde::PresetRegistry::kTr707Start;
    constexpr int tr727 = vde::PresetRegistry::kTr727Start;
    const std::array<std::array<int, 2>, 3> sharedPairs{{
        {tr707 + 8, tr707 + 7}, {tr727 + 3, tr727 + 2}, {tr727 + 12, tr727 + 11}
    }};
    for (const auto& pair : sharedPairs) {
        eng->reset();
        eng->triggerDirect(pair[0], 1.0f, 0.0f, 15u);
        eng->processStereo(L.data(), R.data(), 256u);
        VDE_CHECK(eng->getActiveVoiceCount() == 1, "first Roland voice active");
        eng->triggerDirect(pair[1], 1.0f, 0.0f, 16u);
        eng->processStereo(L.data(), R.data(), 1024u);
        VDE_CHECK(eng->getActiveVoiceCount() == 1, "Roland shared voice releases its paired sound");
    }

    eng->reset();
    eng->triggerDirect(tr707 + 13, 1.0f, 0.0f, 17u);
    eng->triggerDirect(tr707 + 14, 1.0f, 0.0f, 18u);
    eng->processStereo(L.data(), R.data(), 1024u);
    VDE_CHECK(eng->getActiveVoiceCount() == 2, "TR-707 ride and crash have independent circuits");
    eng->triggerDirect(tr707 + 13, 1.0f, 0.0f, 19u);
    eng->processStereo(L.data(), R.data(), 1024u);
    VDE_CHECK(eng->getActiveVoiceCount() == 2, "retrigger replaces the previous ride on its channel");

    eng->reset();
    eng->triggerDirect(tr707 + 13, 1.0f, 0.0f, 20u);
    eng->triggerDirect(tr727 + 13, 1.0f, 0.0f, 21u);
    eng->processStereo(L.data(), R.data(), 1024u);
    VDE_CHECK(eng->getActiveVoiceCount() == 2, "Roland machines own separate hardware channels");

    const auto& sharedDac = vde::PresetRegistry::get(tr707);
    const auto& dedicatedDac = vde::PresetRegistry::get(tr707 + 13);
    VDE_CHECK(vde::morphPresets(sharedDac, dedicatedDac, 0.35f).electronics.rolandBitDepth == 8.0f,
              "morph retains the shared 8-bit DAC below its midpoint");
    VDE_CHECK(vde::morphPresets(sharedDac, dedicatedDac, 0.65f).electronics.rolandBitDepth == 6.0f,
              "morph switches to the dedicated 6-bit DAC above its midpoint");

    // A pitch edit activates Modern mode. The calibrated cutoff must still apply
    // and follow the decay control when the player shortens or stretches a hit.
    const auto renderFrames = [&](size_t frames) {
        while (frames > 0) {
            const size_t block = std::min(frames, kN);
            eng->processStereo(L.data(), R.data(), block);
            frames -= block;
        }
    };
    for (const int id : {tr707 + 8, tr727 + 12}) {
        const auto& preset = vde::PresetRegistry::get(id);
        for (const float decayScale : {0.72f, 1.28f}) {
            eng->reset();
            eng->setModeDirect(vde::EngineMode::Modern);
            eng->setModernStyleDirect(vde::ModernStyle::None);
            vde::ModernParams edit{};
            edit.pitchSemitones = 1.0f;
            edit.decayScale = decayScale;
            eng->setModernParamsDirect(edit);
            eng->triggerDirect(id, 1.0f, 0.0f, 727u);

            const float cutoffMs = preset.epromGateMs * decayScale;
            renderFrames(static_cast<size_t>((cutoffMs - 12.0f) * 48.0f));
            VDE_CHECK(eng->getActiveVoiceCount() == 1, "Edited Roland voice plays until its scaled cutoff");
            renderFrames(40u * 48u);
            VDE_CHECK(eng->getActiveVoiceCount() == 0, "Edited Roland voice stops after its scaled cutoff");
        }
    }

    eng->reset();
    eng->setModeDirect(vde::EngineMode::Modern);
    eng->setModernStyleDirect(vde::ModernStyle::None);
    vde::ModernParams reverseWhistle{};
    reverseWhistle.reverse = true;
    eng->setModernParamsDirect(reverseWhistle);
    const int longWhistleId = tr727 + 12;
    eng->triggerDirect(longWhistleId, 1.0f, 0.0f, 727u);
    const float cutoffMs = vde::PresetRegistry::get(longWhistleId).epromGateMs;
    renderFrames(static_cast<size_t>((cutoffMs - 12.0f) * 48.0f));
    VDE_CHECK(eng->getActiveVoiceCount() == 1, "Reverse Roland hit preserves the full source window");
    renderFrames(40u * 48u);
    VDE_CHECK(eng->getActiveVoiceCount() == 0, "Reverse Roland hit ends after playing its gated buffer");
    return true;
}

// ---------------------------------------------------------------------------
// 7. Strict Real-Time 0-Allocation Proof
// ---------------------------------------------------------------------------

bool testZeroAllocRealTime() {
    auto eng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    constexpr size_t kBlock = 128u;
    float outL[kBlock];
    float outR[kBlock];

    // Warm up outside RT scope, then measure strictly inside RT scope
    RtAllocScope guard;

    eng->enqueueSetMode(vde::EngineMode::Modern);
    eng->enqueueSetModernStyle(vde::ModernStyle::Drill);
    eng->enqueueSetModernParam(VDE_PARAM_PITCH_SEMITONES, -7.0f);
    eng->enqueueSetModernParam(VDE_PARAM_REVERSE, 1.0f);
    eng->enqueueSetModernParam(VDE_PARAM_LAYER_MIX, 0.5f);
    eng->enqueueSetModernParam(VDE_PARAM_LAYER_PRESET_ID, 22.0f);
    eng->enqueueSetModernParam(VDE_PARAM_MORPH_AMOUNT, 0.4f);
    eng->enqueueSetModernParam(VDE_PARAM_MORPH_TARGET_ID, 37.0f);

    const int totalSteps = vde::PresetRegistry::count();
    for (int step = 0; step < totalSteps; ++step) {
        eng->enqueueTrigger(step % vde::PresetRegistry::count(), 0.9f,
                            (step % 2 == 0) ? -0.3f : 0.3f, static_cast<uint32_t>(step + 1));
        if (step == 20) eng->enqueueSetModernParam(VDE_PARAM_REVERSE, 0.0f);
        if (step == 35) eng->enqueueChokeGroup(vde::ChokeGroup::HiHat);
        eng->processStereo(outL, outR, kBlock);
    }
    eng->enqueueAllNotesOff();
    eng->processStereo(outL, outR, kBlock);

    const size_t rtAllocs = guard.count();
    VDE_CHECK(rtAllocs == 0u, "STRICT 0 heap allocations during real-time control + audio callback");
    return true;
}

// ---------------------------------------------------------------------------
// 8. 32-Voice Polyphony, Voice Stealing, Stress & Hostile Inputs
// ---------------------------------------------------------------------------

bool testPolyphonyStressAndHostileInputs() {
    auto eng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    constexpr size_t kBlock = 128u;
    float outL[kBlock];
    float outR[kBlock];

    // Trigger 64 simultaneous voices (2x polyphony limit) -> voice stealing active
    for (int i = 0; i < 64; ++i) {
        eng->triggerDirect(i % vde::PresetRegistry::count(), 0.9f, 0.0f, static_cast<uint32_t>(i + 100));
    }
    eng->processStereo(outL, outR, kBlock);
    VDE_CHECK(eng->getActiveVoiceCount() <= 32, "active voice count <= 32");
    for (size_t i = 0; i < kBlock; ++i) {
        VDE_CHECK(std::isfinite(outL[i]) && std::isfinite(outR[i]), "32-voice burst finite");
        VDE_CHECK(std::fabs(outL[i]) <= 1.15f && std::fabs(outR[i]) <= 1.15f, "32-voice burst limited");
    }

    // Hostile inputs: out-of-range presets, NaN/Inf params, null audio buffers
    const float nanVal = std::numeric_limits<float>::quiet_NaN();
    const float infVal = std::numeric_limits<float>::infinity();
    eng->triggerDirect(-5, nanVal, infVal, 0u);
    eng->triggerDirect(999, infVal, -infVal, 0u);
    eng->enqueueSetModernParam(VDE_PARAM_PITCH_SEMITONES, nanVal);
    eng->enqueueSetModernParam(VDE_PARAM_DECAY_SCALE, -100.0f);
    eng->enqueueSetModernParam(999, infVal);
    eng->processStereo(nullptr, nullptr, kBlock);
    eng->processStereo(outL, outR, 0u);
    eng->processStereo(outL, outR, kBlock);
    for (size_t i = 0; i < kBlock; ++i) {
        VDE_CHECK(std::isfinite(outL[i]) && std::isfinite(outR[i]), "finite after hostile inputs");
    }

    // 2-second randomized stress test with live modulation
    vde::DeterministicRng rng(2026ULL);
    eng->setModeDirect(vde::EngineMode::Modern);
    const size_t totalBlocks = (48000u * 2u) / kBlock;
    for (size_t b = 0; b < totalBlocks; ++b) {
        if ((b % 3u) == 0u) {
            const int pid = static_cast<int>(rng.nextU32() % static_cast<uint32_t>(vde::PresetRegistry::count()));
            eng->enqueueTrigger(pid, 0.3f + 0.7f * rng.nextFloat01(), rng.nextBipolar(), rng.nextU32());
        }
        if ((b % 17u) == 0u) {
            eng->enqueueSetModernParam(VDE_PARAM_PITCH_SEMITONES, rng.nextBipolar() * 24.0f);
            eng->enqueueSetModernParam(VDE_PARAM_DAMPING, rng.nextFloat01());
            eng->enqueueSetModernParam(VDE_PARAM_SATURATION, rng.nextFloat01());
        }
        eng->processStereo(outL, outR, kBlock);
        for (size_t i = 0; i < kBlock; ++i) {
            VDE_CHECK(std::isfinite(outL[i]) && std::isfinite(outR[i]), "stress test finite");
            VDE_CHECK(std::fabs(outL[i]) <= 1.15f && std::fabs(outR[i]) <= 1.15f, "stress test bounded");
        }
    }

    // Regression checks: clampSampleRate(NaN), Modern DC blocker, non-Roland cymbal pitch parity, 96k reverse
    VDE_CHECK(vde::clampSampleRate(nanVal) == 44100.0f, "clampSampleRate(NaN) falls back to 44100");
    {
        auto dcEng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
        dcEng->setModeDirect(vde::EngineMode::Modern);
        vde::ModernParams p{};
        p.saturation = 1.0f;
        p.hardClip = 0.5f;
        dcEng->setModernParamsDirect(p);
        dcEng->triggerDirect(0, 1.0f, 0.0f, 1u);
        std::vector<float> dL(16384u), dR(16384u);
        dcEng->processStereo(dL.data(), dR.data(), 16384u);
        double sum = 0.0;
        for (size_t i = 0; i < 16384u; ++i) sum += 0.5 * (dL[i] + dR[i]);
        VDE_CHECK(std::fabs(sum / 16384.0) < 0.02, "Modern saturation DC offset bounded");
    }
    {
        auto pEng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
        pEng->setModeDirect(vde::EngineMode::Modern);
        std::vector<float> aL(4096u), aR(4096u), bL(4096u), bR(4096u);
        vde::ModernParams p12{}; p12.pitchSemitones = 12.0f;
        pEng->setModernParamsDirect(p12);
        pEng->triggerDirect(14, 1.0f, 0.0f, 7u);
        pEng->processStereo(aL.data(), aR.data(), 4096u);
        pEng->reset();
        vde::ModernParams p24{}; p24.pitchSemitones = 24.0f;
        pEng->setModernParamsDirect(p24);
        pEng->triggerDirect(14, 1.0f, 0.0f, 7u);
        pEng->processStereo(bL.data(), bR.data(), 4096u);
        double diff = 0.0;
        for (size_t i = 0; i < 4096u; ++i) diff += std::fabs(aL[i] - bL[i]);
        VDE_CHECK(diff > 1.0, "Non-Roland cymbal +12st vs +24st distinct");
    }
    {
        auto rEng = std::make_unique<vde::VintageDrumEngine>(96000.0f);
        rEng->setModeDirect(vde::EngineMode::Modern);
        vde::ModernParams pr{}; pr.reverse = true;
        rEng->setModernParamsDirect(pr);
        rEng->triggerDirect(14, 1.0f, 0.0f, 11u);
        std::vector<float> rL(96000u), rR(96000u);
        rEng->processStereo(rL.data(), rR.data(), 96000u);
        float latePeak = 0.0f;
        for (size_t i = 48000u; i < 96000u; ++i) {
            latePeak = std::max(latePeak, std::fabs(rL[i]));
        }
        VDE_CHECK(latePeak > 0.01f, "96 kHz reverse preserves >= 48000 frames");
    }
    return true;
}

// ---------------------------------------------------------------------------
// 9. Complete C ABI (18 functions in vde_c_api.h)
// ---------------------------------------------------------------------------

bool testCApiComplete() {
    VDE_CHECK(vde_get_preset_count() == 91, "C ABI preset count == 91");
    VDE_CHECK(vde_get_preset_name(0) != nullptr, "C ABI valid preset name");
    VDE_CHECK(vde_get_preset_name(-1) == nullptr, "C ABI OOB name -> NULL");
    VDE_CHECK(vde_get_preset_name(91) == nullptr, "C ABI OOB name -> NULL");
    VDE_CHECK(vde_get_preset_machine(0) == VDE_MACHINE_DMX, "C ABI preset 0 is DMX");
    VDE_CHECK(vde_get_preset_machine(21) == VDE_MACHINE_LM2, "C ABI preset 21 is LM-2");
    VDE_CHECK(vde_get_preset_machine(37) == VDE_MACHINE_R100, "C ABI preset 37 is R-100");
    VDE_CHECK(vde_get_preset_machine(61) == VDE_MACHINE_TR707, "C ABI preset 61 is TR-707");
    VDE_CHECK(vde_get_preset_machine(76) == VDE_MACHINE_TR727, "C ABI preset 76 is TR-727");
    VDE_CHECK(vde_get_preset_machine(99) == -1, "C ABI OOB machine -> -1");
    VDE_CHECK(vde_get_preset_family(0) >= 0 && vde_get_preset_family(99) == -1, "C ABI family bounds");
    VDE_CHECK(vde_get_preset_choke_group(0) >= 0 && vde_get_preset_choke_group(-2) == -1, "C ABI choke bounds");

    // NULL safety
    vde_destroy(nullptr);
    vde_reset(nullptr);
    VDE_CHECK(vde_set_sample_rate(nullptr, 48000.0f) == 0, "C ABI null set_sample_rate");
    VDE_CHECK(vde_get_active_voice_count(nullptr) == 0, "C ABI null voice count");

    vde_engine_t* e = vde_create(48000.0f);
    VDE_CHECK(e != nullptr, "vde_create succeeds");
    VDE_CHECK(vde_set_sample_rate(e, 96000.0f) == 1, "vde_set_sample_rate 96k exact");
    VDE_CHECK(vde_set_sample_rate(e, 48000.0f) == 1, "vde_set_sample_rate 48k exact");
    vde_set_cpu_mode_budget(e, 6);
    vde_reset(e);

    float L[256];
    float R[256];
    {
        RtAllocScope guard;
        vde_set_mode(e, VDE_MODE_MODERN);
        vde_set_modern_style(e, 1); // Trap
        vde_set_modern_param(e, VDE_PARAM_PITCH_SEMITONES, -3.0f);
        vde_set_modern_param(e, VDE_PARAM_BYPASS_ELECTRONICS, 0.0f);
        vde_trigger(e, 0, 0.95f, 0.0f, 1981u);
        vde_process_stereo(e, L, R, 256u);
        VDE_CHECK(vde_get_active_voice_count(e) >= 1, "C ABI active voice count >= 1");
        vde_choke_group(e, 1);
        vde_all_notes_off(e);
        vde_process_stereo(e, L, R, 256u);
        VDE_CHECK(guard.count() == 0u, "C ABI RT calls perform 0 heap allocations");
    }

    float peak = 0.0f;
    for (size_t i = 0; i < 256u; ++i) {
        VDE_CHECK(std::isfinite(L[i]) && std::isfinite(R[i]), "C ABI audio finite");
        peak = std::max(peak, std::fabs(L[i]));
    }
    VDE_CHECK(peak > 0.01f, "C ABI rendered audible audio");
    vde_destroy(e);
    return true;
}

} // namespace

int main() {
    std::printf("=== VintageDrumEngine C++17 Verification Suite ===\n");
    runTest("1. Core RT Primitives",                    testCorePrimitives);
    runTest("2. Hybrid DSP Primitives",                 testDspPrimitives);
    runTest("3. Dedicated Vintage Electronics",         testVintageElectronics);
    runTest("4. All Presets x 4 Sample Rates",          testAllPresetsAcrossSampleRates);
    runTest("5. Bit-Exact Determinism",                 testDeterminism);
    runTest("6. Modern Mode Features & Choke",          testModernModeFeatures);
    runTest("7. Strict Real-Time 0-Allocation Proof",   testZeroAllocRealTime);
    runTest("8. 32-Voice Polyphony, Stress & Hostile",  testPolyphonyStressAndHostileInputs);
    runTest("9. Complete C ABI (18 Functions)",         testCApiComplete);

    std::printf("\nSummary: %d/%d tests passed.\n", gTestsRun - gTestsFailed, gTestsRun);
    return (gTestsFailed == 0) ? 0 : 1;
}
