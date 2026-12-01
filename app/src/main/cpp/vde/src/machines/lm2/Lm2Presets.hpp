#pragma once

#include "../../presets/PresetTypes.hpp"
#include <array>

namespace vde::machines::lm2 {

using dsp::electronics::ElectronicsConfig;

/**
 * 16 LinnDrum LM-2 (1982) Original Mode parametric presets (IDs 21..36).
 * Covers all 15 factory EPROM voices + separate Ride Cymbal.
 * Hardware-faithful electronics:
 * - Dynamic transient CV CEM3320 4-pole LPF on Bass, Toms, and Congas [DOCUMENTÉ]
 * - Clean 2-pole analog anti-imaging LPF on Snare, Sidestick, Hats, Cymbals, Perc [DOCUMENTÉ]
 * - Per-voice 28-35 kHz clocks + AMD AM6070 8-bit mu-255 DAC [DOCUMENTÉ]
 */
inline const std::array<DrumPreset, 16>& getPresets() noexcept {
    static const std::array<DrumPreset, 16> kPresets = []() {
        std::array<DrumPreset, 16> arr{};

        // 21: LM-2 Bass Drum (acoustic natural punch + CEM3320 dynamic transient CV sweep)
        {
            DrumPreset p{};
            p.id = 21; p.name = "LM-2 Bass Drum";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Kick;
            p.baseFreqHz = 60.0f;
            p.pitchFastSt = 21.0f; p.pitchFastTauMs = 4.2f;
            p.pitchSlowSt = 4.5f;  p.pitchSlowTauMs = 42.0f;
            p.attackMs = 0.20f; p.decayMs = 230.0f; p.releaseMs = 30.0f;
            p.outputGain = 1.00f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.56f, 0.46f, 0.48f, 0.4f};
            p.modes[2] = {2.24f, 0.28f, 0.28f, 1.1f};
            p.modes[3] = {3.18f, 0.16f, 0.16f, 1.9f};
            p.damping = 0.36f; p.modalMix = 0.86f; p.harmonicMix = 0.58f;
            p.bodyCoupling = 0.14f; p.shellFreqRatio = 1.62f; p.shellDecayMult = 0.56f;
            p.transientLevel = 0.74f; p.transientDecayMs = 3.0f; p.transientCutoffHz = 3400.0f;
            p.noiseLowHz = 520.0f; p.noiseMidHz = 2400.0f; p.noiseHighHz = 5600.0f;
            p.noiseDecayMs = 18.0f; p.noiseMix = 0.16f;
            // [DOCUMENTÉ] Dynamic CEM3320 opens to 11.5 kHz on beater attack, closes to 1.35 kHz on tail
            p.electronics = ElectronicsConfig::forLm2(28200.0f, 1350.0f, true, 11500.0f, 210.0f, 0.62f);
            arr[0] = p;
        }

        // 22: LM-2 Snare Drum (iconic crisp acoustic snap + natural snare wire body)
        {
            DrumPreset p{};
            p.id = 22; p.name = "LM-2 Snare Drum";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Snare;
            p.baseFreqHz = 196.0f;
            p.pitchFastSt = 10.0f; p.pitchFastTauMs = 3.0f;
            p.pitchSlowSt = 1.8f;  p.pitchSlowTauMs = 26.0f;
            p.attackMs = 0.12f; p.decayMs = 195.0f; p.releaseMs = 26.0f;
            p.outputGain = 1.00f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 0.95f, 0.78f, 0.0f};
            p.modes[1] = {1.58f, 0.54f, 0.52f, 0.5f};
            p.modes[2] = {2.12f, 0.34f, 0.38f, 1.3f};
            p.modes[3] = {2.78f, 0.24f, 0.28f, 2.0f};
            p.modes[4] = {3.52f, 0.16f, 0.20f, 0.8f};
            p.damping = 0.34f; p.modalMix = 0.70f; p.harmonicMix = 0.42f;
            p.bodyCoupling = 0.18f; p.shellFreqRatio = 1.58f; p.shellDecayMult = 0.64f;
            p.transientLevel = 0.82f; p.transientDecayMs = 2.4f; p.transientCutoffHz = 4800.0f;
            p.noiseLowHz = 1150.0f; p.noiseLowQ = 1.0f; p.noiseLowGain = 0.58f;
            p.noiseMidHz = 3600.0f; p.noiseMidQ = 1.2f; p.noiseMidGain = 0.96f;
            p.noiseHighHz = 7600.0f; p.noiseHighQ = 0.75f; p.noiseHighGain = 0.72f;
            p.noiseDecayMs = 172.0f; p.noiseMix = 0.84f;
            p.reverbMix = 0.08f; p.reverbDecayMs = 165.0f; p.reverbDampHz = 5400.0f;
            p.electronics = ElectronicsConfig::forLm2(31200.0f, 12200.0f, false, 12200.0f, 200.0f, 0.62f);
            arr[1] = p;
        }

        // 23: LM-2 Sidestick
        {
            DrumPreset p{};
            p.id = 23; p.name = "LM-2 Sidestick";
            p.machine = MachineId::LM2; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 540.0f;
            p.pitchFastSt = 5.0f; p.pitchFastTauMs = 1.5f;
            p.attackMs = 0.05f; p.decayMs = 64.0f; p.releaseMs = 14.0f;
            p.outputGain = 0.95f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 0.92f, 0.84f, 0.0f};
            p.modes[1] = {1.92f, 0.76f, 0.64f, 0.6f};
            p.modes[2] = {3.14f, 0.52f, 0.44f, 1.4f};
            p.modes[3] = {4.42f, 0.30f, 0.28f, 2.2f};
            p.damping = 0.28f; p.modalMix = 0.88f;
            p.waveguideFeedback = 0.91f; p.waveguideDampHz = 6200.0f;
            p.transientLevel = 0.94f; p.transientDecayMs = 1.3f; p.transientCutoffHz = 6000.0f;
            p.noiseLowHz = 1400.0f; p.noiseMidHz = 3800.0f; p.noiseHighHz = 7000.0f;
            p.noiseDecayMs = 18.0f; p.noiseMix = 0.18f;
            p.electronics = ElectronicsConfig::forLm2(31200.0f, 11800.0f, false, 11800.0f, 200.0f, 0.60f);
            arr[2] = p;
        }

        // 24..25: LM-2 Closed / Open Hi-Hat
        auto makeLm2Hat = [](int id, const char* name, float decayMs, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::HiHat;
            p.baseFreqHz = 392.0f;
            p.attackMs = 0.12f; p.decayMs = decayMs; p.releaseMs = 20.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            p.modes[0] = {1.00f,  0.62f, 0.82f, 0.2f};
            p.modes[1] = {1.418f, 0.76f, 0.78f, 0.9f};
            p.modes[2] = {1.652f, 0.82f, 0.72f, 1.7f};
            p.modes[3] = {1.984f, 0.85f, 0.66f, 2.4f};
            p.modes[4] = {2.541f, 0.74f, 0.56f, 0.5f};
            p.modes[5] = {2.812f, 0.66f, 0.48f, 1.8f};
            p.damping = 0.22f; p.modalMix = 0.52f; p.harmonicMix = 0.74f;
            p.fmRatio = 1.482f; p.fmIndex = 2.4f; p.fmFeedback = 0.28f; p.fmDecayMs = decayMs * 0.85f; p.fmMix = 0.52f;
            p.metallicPulse = 0.50f;
            p.transientLevel = 0.58f; p.transientDecayMs = 1.6f; p.transientCutoffHz = 8600.0f;
            p.noiseLowHz = 4600.0f; p.noiseLowGain = 0.42f;
            p.noiseMidHz = 8200.0f; p.noiseMidGain = 0.95f;
            p.noiseHighHz = 11600.0f; p.noiseHighGain = 0.88f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.80f;
            p.electronics = ElectronicsConfig::forLm2(34500.0f, 13800.0f, false, 13800.0f, 200.0f, 0.58f);
            return p;
        };
        arr[3] = makeLm2Hat(24, "LM-2 Closed HH",  64.0f, 0.86f);
        arr[4] = makeLm2Hat(25, "LM-2 Open HH",   460.0f, 0.92f);

        // 26..28: LM-2 High / Mid / Low Toms (with dynamic CEM3320 CV sweep!)
        auto makeLm2Tom = [](int id, const char* name, float freqHz, float clockHz,
                             float restCutHz, float peakCutHz, float decayMs) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 8.5f; p.pitchFastTauMs = 4.5f;
            p.pitchSlowSt = 3.0f; p.pitchSlowTauMs = 56.0f;
            p.attackMs = 0.20f; p.decayMs = decayMs; p.releaseMs = 36.0f;
            p.outputGain = 0.96f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.59f, 0.50f, 0.66f, 0.4f};
            p.modes[2] = {2.14f, 0.34f, 0.46f, 1.1f};
            p.modes[3] = {2.30f, 0.28f, 0.40f, 1.9f};
            p.modes[4] = {2.65f, 0.18f, 0.30f, 0.7f};
            p.modes[5] = {2.92f, 0.14f, 0.24f, 1.6f};
            p.damping = 0.30f; p.modalMix = 0.92f; p.harmonicMix = 0.44f;
            p.bodyCoupling = 0.20f; p.shellFreqRatio = 1.42f; p.shellDecayMult = 0.76f;
            p.transientLevel = 0.62f; p.transientDecayMs = 3.2f; p.transientCutoffHz = 3800.0f;
            p.noiseLowHz = 780.0f; p.noiseMidHz = 2500.0f; p.noiseHighHz = 5600.0f;
            p.noiseDecayMs = 26.0f; p.noiseMix = 0.12f;
            p.electronics = ElectronicsConfig::forLm2(clockHz, restCutHz, true, peakCutHz, decayMs * 0.85f, 0.58f);
            return p;
        };
        arr[5] = makeLm2Tom(26, "LM-2 High Tom", 184.0f, 31500.0f, 2100.0f, 12200.0f, 275.0f);
        arr[6] = makeLm2Tom(27, "LM-2 Mid Tom",  130.0f, 29800.0f, 1650.0f, 11400.0f, 340.0f);
        arr[7] = makeLm2Tom(28, "LM-2 Low Tom",   88.0f, 28400.0f, 1250.0f, 10500.0f, 415.0f);

        // 29..30: LM-2 High / Low Conga (with dynamic CEM3320 CV sweep!)
        auto makeLm2Conga = [](int id, const char* name, float freqHz, float clockHz,
                               float restCutHz, float decayMs) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 6.0f; p.pitchFastTauMs = 3.2f;
            p.pitchSlowSt = 1.8f; p.pitchSlowTauMs = 32.0f;
            p.attackMs = 0.35f; p.decayMs = decayMs; p.releaseMs = 28.0f;
            p.outputGain = 0.94f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.52f, 0.56f, 0.62f, 0.6f};
            p.modes[2] = {2.06f, 0.36f, 0.42f, 1.4f};
            p.modes[3] = {2.58f, 0.22f, 0.28f, 2.2f};
            p.modes[4] = {3.18f, 0.14f, 0.18f, 0.9f};
            p.damping = 0.38f; p.modalMix = 0.94f; p.harmonicMix = 0.38f;
            p.bodyCoupling = 0.22f; p.shellFreqRatio = 1.35f; p.shellDecayMult = 0.70f;
            p.transientLevel = 0.68f; p.transientDecayMs = 3.8f; p.transientCutoffHz = 2800.0f;
            p.noiseLowHz = 900.0f; p.noiseMidHz = 2400.0f; p.noiseHighHz = 4800.0f;
            p.noiseDecayMs = 20.0f; p.noiseMix = 0.16f;
            p.electronics = ElectronicsConfig::forLm2(clockHz, restCutHz, true, 10800.0f, decayMs * 0.80f, 0.55f);
            return p;
        };
        arr[8] = makeLm2Conga(29, "LM-2 High Conga", 285.0f, 30800.0f, 2200.0f, 215.0f);
        arr[9] = makeLm2Conga(30, "LM-2 Low Conga",  205.0f, 29400.0f, 1750.0f, 255.0f);

        // 31: LM-2 Cabasa (tight steel-bead stochastic collisions)
        {
            DrumPreset p{};
            p.id = 31; p.name = "LM-2 Cabasa";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 6200.0f;
            p.attackMs = 2.0f; p.decayMs = 88.0f; p.releaseMs = 18.0f;
            p.outputGain = 0.86f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 0.52f, 0.55f, 0.0f};
            p.modes[1] = {1.24f, 0.46f, 0.48f, 0.8f};
            p.modes[2] = {1.53f, 0.38f, 0.40f, 1.6f};
            p.modes[3] = {1.86f, 0.30f, 0.34f, 2.3f};
            p.damping = 0.24f; p.modalMix = 0.36f;
            p.collisionProb = 0.095f; p.collisionDecayMs = 74.0f;
            p.noiseLowHz = 4200.0f; p.noiseLowGain = 0.32f;
            p.noiseMidHz = 7600.0f; p.noiseMidGain = 0.96f;
            p.noiseHighHz = 11200.0f; p.noiseHighGain = 0.85f;
            p.noiseDecayMs = 82.0f; p.noiseMix = 0.80f;
            p.electronics = ElectronicsConfig::forLm2(32500.0f, 13400.0f, false, 13400.0f, 180.0f, 0.55f);
            arr[10] = p;
        }

        // 32: LM-2 Tambourine
        {
            DrumPreset p{};
            p.id = 32; p.name = "LM-2 Tambourine";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 3150.0f;
            p.attackMs = 0.6f; p.decayMs = 215.0f; p.releaseMs = 30.0f;
            p.outputGain = 0.90f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 0.80f, 0.92f, 0.0f};
            p.modes[1] = {1.29f, 0.84f, 0.84f, 0.7f};
            p.modes[2] = {1.71f, 0.76f, 0.76f, 1.5f};
            p.modes[3] = {2.14f, 0.68f, 0.64f, 2.2f};
            p.modes[4] = {2.62f, 0.56f, 0.54f, 0.5f};
            p.modes[5] = {3.08f, 0.46f, 0.44f, 1.8f};
            p.damping = 0.20f; p.modalMix = 0.78f;
            p.collisionProb = 0.088f; p.collisionDecayMs = 170.0f;
            p.noiseLowHz = 4200.0f; p.noiseLowGain = 0.40f;
            p.noiseMidHz = 7800.0f; p.noiseMidGain = 0.94f;
            p.noiseHighHz = 11400.0f; p.noiseHighGain = 0.84f;
            p.noiseDecayMs = 190.0f; p.noiseMix = 0.64f;
            p.electronics = ElectronicsConfig::forLm2(33000.0f, 13600.0f, false, 13600.0f, 200.0f, 0.58f);
            arr[11] = p;
        }

        // 33: LM-2 Hand Clap (classic tight Linn clap)
        {
            DrumPreset p{};
            p.id = 33; p.name = "LM-2 Hand Clap";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Clap;
            p.baseFreqHz = 1240.0f;
            p.attackMs = 0.1f; p.decayMs = 215.0f; p.releaseMs = 30.0f;
            p.outputGain = 0.98f;
            p.clapCount = 4;
            p.clapOffsetsMs = {0.0f, 8.2f, 17.5f, 28.0f, 0.0f};
            p.clapGains     = {1.00f, 0.86f, 0.90f, 0.92f, 0.0f};
            p.clapBurstDecayMs = 13.0f; p.clapTailDecayMs = 155.0f;
            p.noiseLowHz = 1080.0f; p.noiseLowQ = 1.7f; p.noiseLowGain = 0.76f;
            p.noiseMidHz = 2450.0f; p.noiseMidQ = 1.5f; p.noiseMidGain = 1.00f;
            p.noiseHighHz = 6200.0f; p.noiseHighQ = 0.9f; p.noiseHighGain = 0.52f;
            p.noiseDecayMs = 160.0f; p.noiseMix = 1.00f;
            p.reverbMix = 0.24f; p.reverbDecayMs = 235.0f; p.reverbDampHz = 5200.0f;
            p.electronics = ElectronicsConfig::forLm2(31800.0f, 12400.0f, false, 12400.0f, 200.0f, 0.62f);
            arr[12] = p;
        }

        // 34: LM-2 Cowbell
        {
            DrumPreset p{};
            p.id = 34; p.name = "LM-2 Cowbell";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Metallic;
            p.baseFreqHz = 564.0f;
            p.attackMs = 0.1f; p.decayMs = 230.0f; p.releaseMs = 25.0f;
            p.outputGain = 0.94f;
            p.modalCount = 4;
            p.modes[0] = {1.00f,  1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.472f, 0.90f, 0.88f, 0.6f};
            p.modes[2] = {2.365f, 0.44f, 0.50f, 1.4f};
            p.modes[3] = {3.490f, 0.26f, 0.32f, 2.1f};
            p.damping = 0.24f; p.modalMix = 0.82f;
            p.fmRatio = 1.472f; p.fmIndex = 1.95f; p.fmFeedback = 0.18f; p.fmDecayMs = 110.0f; p.fmMix = 0.68f;
            p.transientLevel = 0.76f; p.transientDecayMs = 1.8f; p.transientCutoffHz = 5200.0f;
            p.electronics = ElectronicsConfig::forLm2(32000.0f, 12000.0f, false, 12000.0f, 200.0f, 0.60f);
            arr[13] = p;
        }

        // 35..36: LM-2 Crash & Ride Cymbals
        auto makeLm2Cymbal = [](int id, const char* name, float baseHz, float decayMs,
                                float noiseMix, float fmMix, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = 0.22f; p.decayMs = decayMs; p.releaseMs = 70.0f;
            p.outputGain = gain;
            p.modalCount = 8;
            p.modes[0] = {1.00f,  0.82f, 1.00f, 0.0f};
            p.modes[1] = {1.365f, 0.74f, 0.92f, 0.6f};
            p.modes[2] = {1.742f, 0.70f, 0.86f, 1.3f};
            p.modes[3] = {2.195f, 0.65f, 0.78f, 2.1f};
            p.modes[4] = {2.748f, 0.58f, 0.68f, 0.4f};
            p.modes[5] = {3.390f, 0.50f, 0.58f, 1.8f};
            p.modes[6] = {4.160f, 0.44f, 0.48f, 2.5f};
            p.modes[7] = {5.080f, 0.36f, 0.38f, 1.0f};
            p.damping = 0.20f; p.modalMix = 0.66f; p.harmonicMix = 0.72f;
            p.fmRatio = 1.592f; p.fmIndex = 2.0f; p.fmFeedback = 0.24f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = fmMix;
            p.metallicPulse = 0.38f;
            p.transientLevel = 0.66f; p.transientDecayMs = 2.2f; p.transientCutoffHz = 6800.0f;
            p.noiseLowHz = 3500.0f; p.noiseLowGain = 0.52f;
            p.noiseMidHz = 7000.0f; p.noiseMidGain = 0.88f;
            p.noiseHighHz = 11200.0f; p.noiseHighGain = 0.84f;
            p.noiseDecayMs = decayMs * 0.94f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forLm2(35000.0f, 14400.0f, false, 14400.0f, 200.0f, 0.60f);
            return p;
        };
        arr[14] = makeLm2Cymbal(35, "LM-2 Crash Cymbal", 322.0f, 1450.0f, 0.90f, 0.58f, 0.94f);
        arr[15] = makeLm2Cymbal(36, "LM-2 Ride Cymbal",  438.0f, 1220.0f, 0.56f, 0.46f, 0.90f);

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::lm2
