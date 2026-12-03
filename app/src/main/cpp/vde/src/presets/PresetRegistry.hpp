#pragma once

#include "../machines/dmx/DmxPresets.hpp"
#include "../machines/lm2/Lm2Presets.hpp"
#include "../machines/r100/R100Presets.hpp"
#include "../machines/roland/RolandPresets.hpp"
#include "PresetTypes.hpp"
#include <cstddef>

namespace vde {

/**
 * Zero-allocation unified registry of vintage drum presets:
 *   - IDs  0..20 (21 presets): Oberheim DMX (1981)
 *   - IDs 21..36 (16 presets): LinnDrum LM-2 (1982)
 *   - IDs 37..60 (24 presets): Kawai R-100 (1986/1987)
 *   - IDs 61..75 (15 presets): Roland TR-707 (1985)
 *   - IDs 76..90 (15 presets): Roland TR-727 (1985)
 */
class PresetRegistry final {
public:
    static constexpr int kDmxStart  = 0;
    static constexpr int kDmxCount  = 21;
    static constexpr int kLm2Start  = 21;
    static constexpr int kLm2Count  = 16;
    static constexpr int kR100Start = 37;
    static constexpr int kR100Count = 24;
    static constexpr int kTr707Start = kR100Start + kR100Count;
    static constexpr int kTr707Count = 15;
    static constexpr int kTr727Start = kTr707Start + kTr707Count;
    static constexpr int kTr727Count = 15;
    static constexpr int kTotalPresets = kTr727Start + kTr727Count;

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
        if (presetId < kTr707Start) {
            return machines::r100::getPresets()[static_cast<size_t>(presetId - kR100Start)];
        }
        if (presetId < kTr727Start) {
            return machines::roland::getTr707Presets()[static_cast<size_t>(presetId - kTr707Start)];
        }
        return machines::roland::getTr727Presets()[static_cast<size_t>(presetId - kTr727Start)];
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
            case MachineId::TR707: outStart = kTr707Start; outCount = kTr707Count; break;
            case MachineId::TR727: outStart = kTr727Start; outCount = kTr727Count; break;
        }
    }
};

} // namespace vde
