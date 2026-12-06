#pragma once

#include "../core/LockFreeQueue.hpp"
#include "../core/MathUtils.hpp"
#include "../core/PreallocatedBuffer.hpp"
#include "../core/Types.hpp"
#include "../presets/PresetRegistry.hpp"
#include "../presets/PresetTypes.hpp"
#include "../voices/DrumVoice.hpp"
#include <array>
#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>

#ifndef VDE_REVERSE_POOL_SLOTS
#define VDE_REVERSE_POOL_SLOTS 4
#endif

namespace vde {

/**
 * Portable, zero-dependency, 32-voice polyphonic real-time drum synthesizer engine.
 *
 * Emulates Oberheim DMX (1981), LinnDrum LM-2 (1982), and Kawai R-100 (1986) purely via
 * mathematical synthesis + dedicated vintage electronics (ZERO samples, ZERO ROMs, ZERO WAVs),
 * plus Modern Mode creative sound design (Trap, Drill, Hoodtrap, Phonk, Boom Bap).
 *
 * Real-time audio-thread guarantees (`processStereo`):
 * - Zero dynamic memory allocations
 * - Zero mutexes or blocking calls
 * - Zero exceptions (`noexcept`)
 * - Hardware FTZ/DAZ denormal guard + finite NaN/Inf sanitization
 * - Supports 44.1, 48, 88.2, and 96 kHz sample rates
 */
class VintageDrumEngine final {
public:
    static constexpr size_t kEngineMaxVoices  = static_cast<size_t>(VDE_MAX_VOICES);
    static constexpr size_t kReversePoolSlots = static_cast<size_t>(VDE_REVERSE_POOL_SLOTS);

    explicit VintageDrumEngine(float sampleRateHz = 48000.0f) noexcept {
        setSampleRate(sampleRateHz);
        reset();
    }

    void reset() noexcept {
        cmdQueue_.clear();
        for (auto& v : voices_) {
            v.reset();
        }
        activeVoicesAtomic_.store(0, std::memory_order_relaxed);
        triggerCounter_ = 0;
        lastGlideHz_.fill(0.0f);
#if VDE_REVERSE_POOL_SLOTS > 0
        nextReverseSlot_ = 0;
#endif
    }

    bool setSampleRate(float sampleRateHz) noexcept {
        const bool exact = isSupportedSampleRate(sampleRateHz);
        sampleRate_ = clampSampleRate(sampleRateHz);
        for (auto& v : voices_) {
            v.reset();
        }
        activeVoicesAtomic_.store(0, std::memory_order_relaxed);
        return exact;
    }

    float sampleRate() const noexcept { return sampleRate_; }

    void setCpuModeBudget(int maxModesPerVoice) noexcept {
        const int clamped = (maxModesPerVoice < 2) ? 2 : ((maxModesPerVoice > 8) ? 8 : maxModesPerVoice);
        Command cmd{};
        cmd.type = CmdType::SetCpuBudget;
        cmd.i0   = clamped;
        cmdQueue_.push(cmd);
    }

    // ---- Lock-free control API (safe from UI / MIDI / sequencer thread) ----

    bool enqueueSetMode(EngineMode mode) noexcept {
        Command cmd{};
        cmd.type = CmdType::SetMode;
        cmd.i0   = static_cast<int>(mode);
        return cmdQueue_.push(cmd);
    }

    bool enqueueSetModernStyle(ModernStyle style) noexcept {
        Command cmd{};
        cmd.type = CmdType::SetStyle;
        cmd.i0   = static_cast<int>(style);
        return cmdQueue_.push(cmd);
    }

    bool enqueueSetModernParam(int paramId, float value) noexcept {
        Command cmd{};
        cmd.type = CmdType::SetModernParam;
        cmd.i0   = paramId;
        cmd.f0   = sanitizeFinite(value);
        return cmdQueue_.push(cmd);
    }

    bool enqueueTrigger(int presetId, float velocity, float pan, uint32_t seed) noexcept {
        Command cmd{};
        cmd.type = CmdType::Trigger;
        cmd.i0   = presetId;
        cmd.f0   = clampf(velocity, 0.0f, 1.0f);
        cmd.f1   = clampf(pan, -1.0f, 1.0f);
        cmd.u0   = seed;
        return cmdQueue_.push(cmd);
    }

    bool enqueueChokeGroup(ChokeGroup group) noexcept {
        Command cmd{};
        cmd.type = CmdType::ChokeGroup;
        cmd.i0   = static_cast<int>(group);
        return cmdQueue_.push(cmd);
    }

    bool enqueueAllNotesOff() noexcept {
        Command cmd{};
        cmd.type = CmdType::AllNotesOff;
        return cmdQueue_.push(cmd);
    }

    // ---- Direct synchronous helpers (for offline CLI / single-thread pad rendering) ----

    void setModeDirect(EngineMode mode) noexcept { mode_ = mode; }
    void setModernStyleDirect(ModernStyle style) noexcept { style_ = style; }
    void setModernParamsDirect(const ModernParams& params) noexcept { modern_ = params.sanitized(); }
    void setCpuModeBudgetDirect(int maxModes) noexcept {
        cpuModeBudget_ = static_cast<size_t>((maxModes < 2) ? 2 : ((maxModes > 8) ? 8 : maxModes));
    }

    void triggerDirect(int presetId, float velocity, float pan, uint32_t seed) noexcept {
        handleTrigger(presetId, velocity, pan, seed);
    }

    /** Offline calibration helper: triggers a caller-supplied DrumPreset with exact engine parity. */
    void triggerCustomPresetDirect(const DrumPreset& customPreset,
                                   float velocity, float pan, uint32_t seed) noexcept {
        const ModernParams eff = (mode_ == EngineMode::Modern)
            ? modern_.withStyleOverlay(style_, customPreset.family, customPreset.machine, customPreset.chokeGroup)
            : modern_;
        const uint64_t seed64 = (static_cast<uint64_t>(seed) << 1) ^ 0xA5A5A5A55A5A5A5AULL;
        triggerSinglePreset(customPreset, eff, clampf(velocity, 0.0f, 1.0f),
                            clampf(pan, -1.0f, 1.0f), seed64, 1.0f, true);
    }

    void chokeGroupDirect(ChokeGroup group) noexcept {
        handleChokeGroup(group);
    }

    // ---- Real-time audio callback (0 alloc, 0 mutex, 0 exception) ----

    void processStereo(float* outLeft, float* outRight, size_t numFrames) noexcept {
        if (outLeft == nullptr || outRight == nullptr || numFrames == 0u) return;

        DenormalGuard ftzGuard{};
        drainCommands();

        for (size_t i = 0; i < numFrames; ++i) {
            float sumL = 0.0f;
            float sumR = 0.0f;
            for (size_t v = 0; v < kEngineMaxVoices; ++v) {
                if (voices_[v].active()) {
                    voices_[v].processAdd(sumL, sumR);
                }
            }
            outLeft[i]  = masterSafetyLimit(sumL);
            outRight[i] = masterSafetyLimit(sumR);
        }

        int activeCount = 0;
        for (size_t v = 0; v < kEngineMaxVoices; ++v) {
            if (voices_[v].active()) ++activeCount;
        }
        activeVoicesAtomic_.store(activeCount, std::memory_order_relaxed);
    }

    int getActiveVoiceCount() const noexcept {
        return activeVoicesAtomic_.load(std::memory_order_relaxed);
    }

    EngineMode   mode() const noexcept         { return mode_; }
    ModernStyle  modernStyle() const noexcept  { return style_; }
    const ModernParams& modernParams() const noexcept { return modern_; }

private:
    enum class CmdType : uint8_t {
        Trigger = 0,
        ChokeGroup,
        AllNotesOff,
        SetMode,
        SetStyle,
        SetModernParam,
        SetCpuBudget
    };

    struct Command {
        CmdType  type = CmdType::AllNotesOff;
        int      i0   = 0;
        float    f0   = 0.0f;
        float    f1   = 0.0f;
        uint32_t u0   = 0u;
    };

    void drainCommands() noexcept {
        Command cmd{};
        while (cmdQueue_.pop(cmd)) {
            switch (cmd.type) {
                case CmdType::Trigger:
                    handleTrigger(cmd.i0, cmd.f0, cmd.f1, cmd.u0);
                    break;
                case CmdType::ChokeGroup:
                    handleChokeGroup(static_cast<ChokeGroup>(cmd.i0));
                    break;
                case CmdType::AllNotesOff:
                    for (auto& v : voices_) v.choke(6.0f);
                    break;
                case CmdType::SetMode:
                    mode_ = (cmd.i0 == 1) ? EngineMode::Modern : EngineMode::Original;
                    break;
                case CmdType::SetStyle:
                    if (cmd.i0 >= 0 && cmd.i0 <= 6) {
                        style_ = static_cast<ModernStyle>(cmd.i0);
                    }
                    break;
                case CmdType::SetModernParam:
                    applyModernParam(cmd.i0, cmd.f0);
                    break;
                case CmdType::SetCpuBudget:
                    cpuModeBudget_ = static_cast<size_t>((cmd.i0 < 2) ? 2 : ((cmd.i0 > 8) ? 8 : cmd.i0));
                    break;
            }
        }
    }

    void applyModernParam(int paramId, float value) noexcept {
        switch (paramId) {
            case 0:  modern_.pitchSemitones    = clampf(value, -48.0f, 48.0f);    break;
            case 1:  modern_.attackMs          = clampf(value, 0.0f, 200.0f);     break;
            case 2:  modern_.decayScale        = clampf(value, 0.05f, 6.0f);      break;
            case 3:  modern_.sustainLevel      = clampf(value, 0.0f, 1.0f);       break;
            case 4:  modern_.releaseMs         = clampf(value, 1.0f, 2000.0f);    break;
            case 5:  modern_.pitchEnvSemitones = clampf(value, -48.0f, 48.0f);    break;
            case 6:  modern_.transientShaper   = clampf(value, -1.0f, 1.0f);      break;
            case 7:  modern_.noiseLevel        = clampf(value, 0.0f, 2.0f);       break;
            case 8:  modern_.modalBalance      = clampf(value, 0.0f, 2.0f);       break;
            case 9:  modern_.harmonicBalance   = clampf(value, 0.0f, 2.0f);       break;
            case 10: modern_.fmAmount          = clampf(value, 0.0f, 2.0f);       break;
            case 11: modern_.resonance         = clampf(value, 0.0f, 1.0f);       break;
            case 12: modern_.damping           = clampf(value, 0.0f, 1.0f);       break;
            case 13: modern_.saturation        = clampf(value, 0.0f, 1.0f);       break;
            case 14: modern_.softClip          = clampf(value, 0.0f, 1.0f);       break;
            case 15: modern_.hardClip          = clampf(value, 0.0f, 1.0f);       break;
            case 16: modern_.bitDepth          = (value < 4.0f) ? 0.0f : clampf(value, 4.0f, 24.0f); break;
            case 17: modern_.clockHz           = (value < 100.0f) ? 0.0f : clampf(value, 2000.0f, 96000.0f); break;
            case 18: modern_.reverse           = (value >= 0.5f);                 break;
            case 19: modern_.pan               = clampf(value, -1.0f, 1.0f);      break;
            case 20: modern_.stereoWidth       = clampf(value, 0.0f, 1.0f);       break;
            case 21: modern_.velocitySens      = clampf(value, 0.0f, 1.0f);       break;
            case 22: modern_.glideMs           = clampf(value, 0.0f, 250.0f);     break;
            case 23: modern_.morphAmount       = clampf(value, 0.0f, 1.0f);       break;
            case 24: {
                const float maxId = static_cast<float>(PresetRegistry::count() - 1);
                modern_.morphTargetId = static_cast<int>(std::lrintf(clampf(sanitizeFinite(value, -1.0f), -1.0f, maxId)));
                break;
            }
            case 25: modern_.layerMix          = clampf(value, 0.0f, 1.0f);       break;
            case 26: {
                const float maxId = static_cast<float>(PresetRegistry::count() - 1);
                modern_.layerPresetId = static_cast<int>(std::lrintf(clampf(sanitizeFinite(value, -1.0f), -1.0f, maxId)));
                break;
            }
            case 27: modern_.bypassElectronics = (value >= 0.5f);                 break;
            default: break;
        }

        // Propagate live Modern Mode parameter changes smoothly to active voices
        if (mode_ == EngineMode::Modern) {
            for (auto& v : voices_) {
                if (v.active()) {
                    const int pid = v.presetId();
                    v.updateLiveModern(modern_.withStyleOverlay(
                        style_, PresetRegistry::family(pid),
                        PresetRegistry::machine(pid), PresetRegistry::chokeGroup(pid)));
                }
            }
        }
    }

    void handleChokeGroup(ChokeGroup group) noexcept {
        if (group == ChokeGroup::None) return;
        for (auto& v : voices_) {
            if (v.active() && v.chokeGroup() == group) {
                if ((group == ChokeGroup::HiHat || group == ChokeGroup::Cymbal) &&
                    isRolandMachine(PresetRegistry::machine(v.presetId())) &&
                    PresetRegistry::family(v.presetId()) != VoiceFamily::CymbalHiHat) {
                    continue;
                }
                v.choke(8.0f);
            }
        }
    }

    size_t allocateVoiceSlot() noexcept {
        // 1. Prefer an idle slot
        for (size_t i = 0; i < kEngineMaxVoices; ++i) {
            if (!voices_[i].active()) return i;
        }
        // 2. Steal oldest already-choking slot
        size_t bestIdx = 0;
        bool   foundChoking = false;
        uint64_t oldestChoke = UINT64_MAX;
        for (size_t i = 0; i < kEngineMaxVoices; ++i) {
            if (voices_[i].choking() && voices_[i].age() < oldestChoke) {
                oldestChoke = voices_[i].age();
                bestIdx = i;
                foundChoking = true;
            }
        }
        if (foundChoking) return bestIdx;

        // 3. Steal lowest-energy tailing voice (tie-break by oldest)
        float lowestEnergy = 1.0e9f;
        uint64_t oldestAge = UINT64_MAX;
        for (size_t i = 0; i < kEngineMaxVoices; ++i) {
            const float e = voices_[i].energyEstimate();
            if (e < lowestEnergy - 0.002f || (std::fabs(e - lowestEnergy) <= 0.002f && voices_[i].age() < oldestAge)) {
                lowestEnergy = e;
                oldestAge = voices_[i].age();
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    void acquireReverseBuffer(float*& outL, float*& outR, int& outPoolIdx) noexcept {
        outL = nullptr;
        outR = nullptr;
        outPoolIdx = -1;
#if VDE_REVERSE_POOL_SLOTS > 0
        // Pick a pool slot not currently in use by any active voice, else round-robin oldest
        for (size_t s = 0; s < kReversePoolSlots; ++s) {
            const size_t cand = (nextReverseSlot_ + s) % kReversePoolSlots;
            bool inUse = false;
            for (const auto& v : voices_) {
                if (v.active() && v.reversePoolIndex() == static_cast<int>(cand)) {
                    inUse = true;
                    break;
                }
            }
            if (!inUse) {
                nextReverseSlot_ = (cand + 1u) % kReversePoolSlots;
                outL = reversePoolL_[cand].data();
                outR = reversePoolR_[cand].data();
                outPoolIdx = static_cast<int>(cand);
                return;
            }
        }
        // All slots busy: gracefully recycle oldest reverse voice slot
        const size_t slot = nextReverseSlot_;
        nextReverseSlot_ = (nextReverseSlot_ + 1u) % kReversePoolSlots;
        for (auto& v : voices_) {
            if (v.active() && v.reversePoolIndex() == static_cast<int>(slot)) {
                v.reset();
            }
        }
        outL = reversePoolL_[slot].data();
        outR = reversePoolR_[slot].data();
        outPoolIdx = static_cast<int>(slot);
#endif
    }

    // Each Roland owns its assigned hardware channels even while another machine plays.
    static bool shareChokeDomain(MachineId a, MachineId b) noexcept {
        return a == b || (!isRolandMachine(a) && !isRolandMachine(b));
    }

    void triggerSinglePreset(const DrumPreset& preset,
                             const ModernParams& effModern,
                             float velocity,
                             float pan,
                             uint64_t seed,
                             float gainScale,
                             bool enforceChoke) noexcept {
        // Hardware choke enforcement (disabled on paired layer voice to prevent self-choking)
        if (enforceChoke && preset.chokeGroup != ChokeGroup::None) {
            for (auto& voice : voices_) {
                if (voice.active() && voice.chokeGroup() == preset.chokeGroup &&
                    shareChokeDomain(voice.machine(), preset.machine)) {
                    voice.choke(8.0f);
                }
            }
        }

        const size_t slot = allocateVoiceSlot();
        const size_t famIdx = static_cast<size_t>(preset.family);
        const float prevHz = (famIdx < lastGlideHz_.size()) ? lastGlideHz_[famIdx] : 0.0f;

        float* revL = nullptr;
        float* revR = nullptr;
        int    revIdx = -1;
        if (mode_ == EngineMode::Modern && effModern.reverse) {
            acquireReverseBuffer(revL, revR, revIdx);
        }

        voices_[slot].trigger(preset, mode_, effModern, velocity, pan, seed, sampleRate_,
                              cpuModeBudget_, prevHz, ++triggerCounter_,
                              revL, revR, revIdx, gainScale);

        if (famIdx < lastGlideHz_.size()) {
            lastGlideHz_[famIdx] = voices_[slot].baseFreqHz();
        }
    }

    void handleTrigger(int presetId, float velocity, float pan, uint32_t seed) noexcept {
        if (presetId < 0 || presetId >= PresetRegistry::count()) {
            return;
        }
        DrumPreset primary = PresetRegistry::get(presetId);
        const bool isModern = (mode_ == EngineMode::Modern);

        // Modern Mode Morphing between compatible presets (non-destructive)
        if (isModern && modern_.morphAmount > 1.0e-3f &&
            modern_.morphTargetId >= 0 && modern_.morphTargetId < PresetRegistry::count() &&
            modern_.morphTargetId != primary.id) {
            const DrumPreset& target = PresetRegistry::get(modern_.morphTargetId);
            primary = morphPresets(primary, target, modern_.morphAmount);
        }

        const ModernParams effModern = isModern
            ? modern_.withStyleOverlay(style_, primary.family, primary.machine, primary.chokeGroup)
            : modern_;

        // Modern Mode Layering (equal-power blend with secondary preset)
        const bool doLayer = isModern &&
                             effModern.layerMix > 1.0e-3f &&
                             effModern.layerPresetId >= 0 &&
                             effModern.layerPresetId < PresetRegistry::count();

        const float mainGain  = doLayer ? std::sqrt(1.0f - clampf(effModern.layerMix, 0.0f, 1.0f)) : 1.0f;
        const float layerGain = doLayer ? std::sqrt(clampf(effModern.layerMix, 0.0f, 1.0f)) : 0.0f;

        const uint64_t seed64 = (static_cast<uint64_t>(seed) << 1) ^ 0xA5A5A5A55A5A5A5AULL;
        triggerSinglePreset(primary, effModern, velocity, pan, seed64, mainGain, true);

        if (doLayer) {
            const DrumPreset& layerPreset = PresetRegistry::get(effModern.layerPresetId);
            const ModernParams layerModern = modern_.withStyleOverlay(
                style_, layerPreset.family, layerPreset.machine, layerPreset.chokeGroup);
            const bool layerChoke = layerPreset.chokeGroup != primary.chokeGroup ||
                !shareChokeDomain(layerPreset.machine, primary.machine);
            triggerSinglePreset(layerPreset, layerModern, velocity, pan, seed64 ^ 0x13579BDF2468ACE0ULL, layerGain, layerChoke);
        }
    }

    /** Transparent master safety limiter above ±0.95 prevents digital clipping under 32-voice bursts. */
    static float masterSafetyLimit(float x) noexcept {
        const float v = sanitizeFinite(x);
        const float a = std::fabs(v);
        if (a <= 0.95f) return v;
        const float excess = (a - 0.95f) / 0.15f;
        const float lim = 0.95f + 0.15f * fastTanh(excess);
        return (v < 0.0f) ? -lim : lim;
    }

    float        sampleRate_    = 48000.0f;
    EngineMode   mode_          = EngineMode::Original;
    ModernStyle  style_         = ModernStyle::None;
    ModernParams modern_{};
    size_t       cpuModeBudget_  = static_cast<size_t>(VDE_DEFAULT_MODE_BUDGET);
    uint64_t     triggerCounter_ = 0;

    std::atomic<int> activeVoicesAtomic_{0};
    LockFreeRingBuffer<Command, 256> cmdQueue_{};
    std::array<DrumVoice, kEngineMaxVoices> voices_{};
    std::array<float, 8> lastGlideHz_{};

#if VDE_REVERSE_POOL_SLOTS > 0
    size_t nextReverseSlot_ = 0;
    std::array<PreallocatedBuffer<DrumVoice::kMaxReverseFrames>, kReversePoolSlots> reversePoolL_{};
    std::array<PreallocatedBuffer<DrumVoice::kMaxReverseFrames>, kReversePoolSlots> reversePoolR_{};
#endif
};

} // namespace vde
