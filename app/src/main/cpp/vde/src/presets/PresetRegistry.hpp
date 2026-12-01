#pragma once

#include "../machines/dmx/DmxPresets.hpp"
#include "../machines/lm2/Lm2Presets.hpp"
#include "../machines/r100/R100Presets.hpp"
#include "PresetTypes.hpp"
#include <cstddef>

namespace vde {

/**
 * Zero-allocation unified registry of all 61 historical vintage drum presets:
 *   - IDs  0..20 (21 presets): Oberheim DMX (1981)
 *   - IDs 21..36 (16 presets): LinnDrum LM-2 (1982)
 *   - IDs 37..60 (24 presets): Kawai R-100 (1986/1987)
 */
class PresetRegistry final {
public:
    static constexpr int kDmxStart  = 0;
    static constexpr int kDmxCount  = 21;
    static constexpr int kLm2Start  = 21;
    static constexpr int kLm2Count  = 16;
    static constexpr int kR100Start = 37;
    static constexpr int kR100Count = 24;
    static constexpr int kTotalPresets = kDmxCount + kLm2Count + kR100Count; // 61

    static constexpr int count() noexcept { return kTotalPresets; }

    static const DrumPreset& get(int presetId) noexcept {
        if (presetId < 0 || presetId >= kTotalPresets) {
            return machines::dmx::getPresets()[0];
        }
        if (presetId < kLm2Start) {
            return machines::dmx::getPresets()[static_cast<size_t>(presetId - kDmxStart)];
        }
        if (presetId < kR100Start) {
            return machines::lm2::getPresets()[static_cast<size_t>(presetId - kLm2Start)];
        }
        return machines::r100::getPresets()[static_cast<size_t>(presetId - kR100Start)];
    }

    static const char* name(int presetId) noexcept {
        if (presetId < 0 || presetId >= kTotalPresets) return "Invalid";
        return get(presetId).name;
    }

    static MachineId machine(int presetId) noexcept {
        return get(presetId).machine;
    }

    static VoiceFamily family(int presetId) noexcept {
        return get(presetId).family;
    }

    static ChokeGroup chokeGroup(int presetId) noexcept {
        return get(presetId).chokeGroup;
    }

    static void machineRange(MachineId m, int& outStart, int& outCount) noexcept {
        switch (m) {
            case MachineId::DMX:  outStart = kDmxStart;  outCount = kDmxCount;  break;
            case MachineId::LM2:  outStart = kLm2Start;  outCount = kLm2Count;  break;
            case MachineId::R100: outStart = kR100Start; outCount = kR100Count; break;
        }
    }
};

} // namespace vde
