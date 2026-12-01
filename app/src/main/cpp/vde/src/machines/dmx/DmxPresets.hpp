#pragma once

#include "../../presets/PresetTypes.hpp"
#include <array>

namespace vde::machines::dmx {

using dsp::electronics::ElectronicsConfig;

/**
 * 21 Oberheim DMX (1981) Original Mode parametric presets (IDs 0..20).
 * 100% sample-free mathematical synthesis + dedicated AM6070 / CEM3320 / CEM3360 electronics.
 * Initial physical/spectral coefficients are engineering estimates calibrated to RESEARCH.md
 * and designed for further refinement via tools/vde/optimization/optimize_preset.py.
 */
inline const std::array<DrumPreset, 21>& getPresets() noexcept {
    static const std::array<DrumPreset, 21> kPresets = []() {
        std::array<DrumPreset, 21> arr{};

        auto makeKick = [](int id, const char* name, float accent, float gain,
                           float decayMs, float trLevel, float trCutoffHz, float noiseMix, float cemCutoffHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::Kick;
            p.baseFreqHz = 56.0f;
            p.pitchFastSt = 24.0f; p.pitchFastTauMs = 3.8f;
            p.pitchSlowSt = 5.5f;  p.pitchSlowTauMs = 34.0f;
            p.attackMs = 0.15f; p.decayMs = decayMs; p.releaseMs = 28.0f;
            p.outputGain = gain;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.62f, 0.42f, 0.42f, 0.35f};
            p.modes[2] = {2.38f, 0.24f, 0.24f, 1.05f};
            p.modes[3] = {3.45f, 0.14f, 0.12f, 1.80f};
            p.damping = 0.42f; p.modalMix = 0.82f; p.harmonicMix = 0.68f;
            p.bodyCoupling = 0.12f; p.shellFreqRatio = 1.72f; p.shellDecayMult = 0.48f;
            p.transientLevel = trLevel; p.transientDecayMs = 2.6f; p.transientCutoffHz = trCutoffHz;
            p.noiseLowHz = 380.0f; p.noiseMidHz = 1850.0f; p.noiseHighHz = 4400.0f;
            p.noiseDecayMs = 15.0f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forDmx(20200.0f, cemCutoffHz, accent);
            return p;
        };

        auto makeSnare = [](int id, const char* name, float accent, float gain,
                            float decayMs, float trLevel, float noiseMix, float cemCutoffHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::Snare;
            p.baseFreqHz = 186.0f;
            p.pitchFastSt = 11.0f; p.pitchFastTauMs = 2.8f;
            p.pitchSlowSt = 2.0f;  p.pitchSlowTauMs = 22.0f;
            p.attackMs = 0.10f; p.decayMs = decayMs; p.releaseMs = 22.0f;
            p.outputGain = gain;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 0.92f, 0.72f, 0.0f};
            p.modes[1] = {1.59f, 0.52f, 0.48f, 0.6f};
            p.modes[2] = {2.14f, 0.30f, 0.34f, 1.4f};
            p.modes[3] = {2.82f, 0.22f, 0.25f, 2.1f};
            p.modes[4] = {3.65f, 0.15f, 0.18f, 0.9f};
            p.damping = 0.38f; p.modalMix = 0.65f; p.harmonicMix = 0.40f;
            p.bodyCoupling = 0.16f; p.shellFreqRatio = 1.66f; p.shellDecayMult = 0.58f;
            p.transientLevel = trLevel; p.transientDecayMs = 2.2f; p.transientCutoffHz = 4200.0f;
            p.noiseLowHz = 1050.0f; p.noiseLowQ = 1.1f; p.noiseLowGain = 0.55f;
            p.noiseMidHz = 3300.0f; p.noiseMidQ = 1.3f; p.noiseMidGain = 1.00f;
            p.noiseHighHz = 6800.0f; p.noiseHighQ = 0.8f; p.noiseHighGain = 0.62f;
            p.noiseDecayMs = decayMs * 0.90f; p.noiseMix = noiseMix;
            p.reverbMix = 0.06f; p.reverbDecayMs = 140.0f; p.reverbDampHz = 4600.0f;
            p.electronics = ElectronicsConfig::forDmx(24000.0f, cemCutoffHz, accent);
            return p;
        };

        auto makeTom = [](int id, const char* name, float freqHz, float clockHz, float cutoffHz, float decayMs) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 9.0f; p.pitchFastTauMs = 4.2f;
            p.pitchSlowSt = 3.2f; p.pitchSlowTauMs = 48.0f;
            p.attackMs = 0.2f; p.decayMs = decayMs; p.releaseMs = 35.0f;
            p.outputGain = 0.95f;
            p.modalCount = 6;
            // Circular membrane Bessel mode ratios (01, 11, 21, 02, 31, 12)
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.59f, 0.52f, 0.62f, 0.5f};
            p.modes[2] = {2.14f, 0.34f, 0.44f, 1.2f};
            p.modes[3] = {2.30f, 0.26f, 0.38f, 2.0f};
            p.modes[4] = {2.65f, 0.18f, 0.28f, 0.8f};
            p.modes[5] = {2.92f, 0.14f, 0.22f, 1.7f};
            p.damping = 0.34f; p.modalMix = 0.90f; p.harmonicMix = 0.42f;
            p.bodyCoupling = 0.18f; p.shellFreqRatio = 1.44f; p.shellDecayMult = 0.72f;
            p.transientLevel = 0.65f; p.transientDecayMs = 3.0f; p.transientCutoffHz = 3400.0f;
            p.noiseLowHz = 800.0f; p.noiseMidHz = 2600.0f; p.noiseHighHz = 5500.0f;
            p.noiseDecayMs = 24.0f; p.noiseMix = 0.14f;
            p.electronics = ElectronicsConfig::forDmx(clockHz, cutoffHz, 0.55f);
            return p;
        };

        auto makeHat = [](int id, const char* name, float decayMs, float accent, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::HiHat;
            p.baseFreqHz = 365.0f;
            p.attackMs = 0.12f; p.decayMs = decayMs; p.releaseMs = 18.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 0.65f, 0.80f, 0.1f};
            p.modes[1] = {1.447f, 0.78f, 0.75f, 0.8f};
            p.modes[2] = {1.617f, 0.82f, 0.70f, 1.6f};
            p.modes[3] = {1.926f, 0.88f, 0.65f, 2.3f};
            p.modes[4] = {2.503f, 0.74f, 0.55f, 0.4f};
            p.modes[5] = {2.664f, 0.68f, 0.50f, 1.9f};
            p.damping = 0.25f; p.modalMix = 0.48f; p.harmonicMix = 0.72f;
            p.fmRatio = 1.447f; p.fmIndex = 2.6f; p.fmFeedback = 0.32f; p.fmDecayMs = decayMs * 0.85f; p.fmMix = 0.55f;
            p.metallicPulse = 0.58f;
            p.transientLevel = 0.55f; p.transientDecayMs = 1.8f; p.transientCutoffHz = 7800.0f;
            p.noiseLowHz = 4200.0f; p.noiseLowQ = 1.4f; p.noiseLowGain = 0.45f;
            p.noiseMidHz = 7400.0f; p.noiseMidQ = 1.2f; p.noiseMidGain = 0.95f;
            p.noiseHighHz = 10200.0f; p.noiseHighQ = 0.75f; p.noiseHighGain = 0.85f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.82f;
            p.electronics = ElectronicsConfig::forDmx(27200.0f, 10800.0f, accent);
            return p;
        };

        // 0..2: Kick Soft / Med / Accent
        arr[0] = makeKick(0, "DMX Kick Soft",   0.18f, 0.90f, 195.0f, 0.68f, 2600.0f, 0.15f, 5600.0f);
        arr[1] = makeKick(1, "DMX Kick Med",    0.52f, 1.00f, 215.0f, 0.82f, 3100.0f, 0.21f, 6400.0f);
        arr[2] = makeKick(2, "DMX Kick Accent", 0.90f, 1.08f, 235.0f, 0.98f, 3650.0f, 0.28f, 7400.0f);

        // 3..5: Snare Soft / Med / Accent
        arr[3] = makeSnare(3, "DMX Snare Soft",   0.18f, 0.90f, 148.0f, 0.72f, 0.78f, 7800.0f);
        arr[4] = makeSnare(4, "DMX Snare Med",    0.52f, 1.00f, 165.0f, 0.86f, 0.88f, 8800.0f);
        arr[5] = makeSnare(5, "DMX Snare Accent", 0.90f, 1.08f, 185.0f, 1.00f, 0.98f, 9800.0f);

        // 6..8: Toms High / Mid / Low
        arr[6] = makeTom(6, "DMX Tom High", 192.0f, 23800.0f, 8400.0f, 240.0f);
        arr[7] = makeTom(7, "DMX Tom Mid",  136.0f, 20800.0f, 7200.0f, 300.0f);
        arr[8] = makeTom(8, "DMX Tom Low",   92.0f, 18200.0f, 6000.0f, 370.0f);

        // 9..11: Hi-Hat Closed / Closed Acc / Open
        arr[9]  = makeHat(9,  "DMX HH Closed",     56.0f, 0.45f, 0.82f);
        arr[10] = makeHat(10, "DMX HH Closed Acc", 72.0f, 0.85f, 0.96f);
        arr[11] = makeHat(11, "DMX HH Open",      420.0f, 0.60f, 0.90f);

        // 12..14: Ride Soft / Ride Loud / Crash
        auto makeCymbal = [](int id, const char* name, float baseHz, float decayMs,
                             float noiseMix, float fmMix, float accent, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = 0.25f; p.decayMs = decayMs; p.releaseMs = 60.0f;
            p.outputGain = gain;
            p.modalCount = 8;
            p.modes[0] = {1.00f,  0.80f, 1.00f, 0.0f};
            p.modes[1] = {1.382f, 0.72f, 0.92f, 0.7f};
            p.modes[2] = {1.763f, 0.68f, 0.85f, 1.4f};
            p.modes[3] = {2.219f, 0.64f, 0.78f, 2.2f};
            p.modes[4] = {2.785f, 0.56f, 0.68f, 0.5f};
            p.modes[5] = {3.412f, 0.48f, 0.58f, 1.9f};
            p.modes[6] = {4.180f, 0.42f, 0.46f, 2.6f};
            p.modes[7] = {5.120f, 0.34f, 0.38f, 1.1f};
            p.damping = 0.22f; p.modalMix = 0.64f; p.harmonicMix = 0.70f;
            p.fmRatio = 1.618f; p.fmIndex = 2.2f; p.fmFeedback = 0.28f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = fmMix;
            p.metallicPulse = 0.42f;
            p.transientLevel = 0.68f; p.transientDecayMs = 2.4f; p.transientCutoffHz = 6200.0f;
            p.noiseLowHz = 3200.0f; p.noiseLowGain = 0.55f;
            p.noiseMidHz = 6400.0f; p.noiseMidGain = 0.88f;
            p.noiseHighHz = 9800.0f; p.noiseHighGain = 0.78f;
            p.noiseDecayMs = decayMs * 0.92f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forDmx(27800.0f, 11000.0f, accent);
            return p;
        };
        arr[12] = makeCymbal(12, "DMX Ride Soft", 412.0f, 920.0f,  0.55f, 0.48f, 0.25f, 0.84f);
        arr[13] = makeCymbal(13, "DMX Ride Loud", 418.0f, 1150.0f, 0.64f, 0.55f, 0.82f, 0.96f);
        arr[14] = makeCymbal(14, "DMX Crash",     310.0f, 1380.0f, 0.92f, 0.62f, 0.78f, 0.96f);

        // 15..16: Shaker / Shaker Acc
        auto makeShaker = [](int id, const char* name, float accent, float decayMs, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 5400.0f;
            p.attackMs = 4.5f; p.decayMs = decayMs; p.releaseMs = 20.0f;
            p.outputGain = gain;
            p.modalCount = 3;
            p.modes[0] = {1.00f, 0.45f, 0.50f, 0.0f};
            p.modes[1] = {1.28f, 0.38f, 0.42f, 1.1f};
            p.modes[2] = {1.62f, 0.30f, 0.36f, 2.2f};
            p.damping = 0.28f; p.modalMix = 0.28f;
            p.collisionProb = 0.065f; p.collisionDecayMs = decayMs * 0.85f;
            p.noiseLowHz = 3600.0f; p.noiseLowGain = 0.35f;
            p.noiseMidHz = 6800.0f; p.noiseMidGain = 0.95f;
            p.noiseHighHz = 9600.0f; p.noiseHighGain = 0.75f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.78f;
            p.electronics = ElectronicsConfig::forDmx(23500.0f, 9800.0f, accent);
            return p;
        };
        arr[15] = makeShaker(15, "DMX Shaker",     0.42f, 92.0f,  0.80f);
        arr[16] = makeShaker(16, "DMX Shaker Acc", 0.85f, 118.0f, 0.94f);

        // 17: DMX Handclap (classic multi-person studio clap + short 1981 room)
        {
            DrumPreset p{};
            p.id = 17; p.name = "DMX Handclap";
            p.machine = MachineId::DMX; p.family = VoiceFamily::Clap;
            p.baseFreqHz = 1120.0f;
            p.attackMs = 0.1f; p.decayMs = 240.0f; p.releaseMs = 35.0f;
            p.outputGain = 0.98f;
            p.clapCount = 4;
            p.clapOffsetsMs = {0.0f, 10.5f, 21.0f, 33.0f, 0.0f};
            p.clapGains     = {1.00f, 0.84f, 0.88f, 0.92f, 0.0f};
            p.clapBurstDecayMs = 15.0f; p.clapTailDecayMs = 180.0f;
            p.noiseLowHz = 980.0f; p.noiseLowQ = 1.6f; p.noiseLowGain = 0.78f;
            p.noiseMidHz = 2150.0f; p.noiseMidQ = 1.4f; p.noiseMidGain = 1.00f;
            p.noiseHighHz = 5200.0f; p.noiseHighQ = 0.9f; p.noiseHighGain = 0.45f;
            p.noiseDecayMs = 185.0f; p.noiseMix = 1.00f;
            p.reverbMix = 0.28f; p.reverbDecayMs = 260.0f; p.reverbDampHz = 4400.0f;
            p.electronics = ElectronicsConfig::forDmx(22800.0f, 8200.0f, 0.65f);
            arr[17] = p;
        }

        // 18: DMX Rimshot
        {
            DrumPreset p{};
            p.id = 18; p.name = "DMX Rimshot";
            p.machine = MachineId::DMX; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 465.0f;
            p.pitchFastSt = 6.0f; p.pitchFastTauMs = 1.8f;
            p.attackMs = 0.05f; p.decayMs = 74.0f; p.releaseMs = 15.0f;
            p.outputGain = 0.96f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 0.95f, 0.85f, 0.0f};
            p.modes[1] = {1.78f, 0.72f, 0.65f, 0.7f};
            p.modes[2] = {2.95f, 0.50f, 0.42f, 1.5f};
            p.modes[3] = {4.18f, 0.32f, 0.28f, 2.1f};
            p.damping = 0.30f; p.modalMix = 0.85f;
            p.waveguideFeedback = 0.89f; p.waveguideDampHz = 5200.0f;
            p.transientLevel = 0.95f; p.transientDecayMs = 1.4f; p.transientCutoffHz = 5400.0f;
            p.noiseLowHz = 1200.0f; p.noiseMidHz = 3400.0f; p.noiseHighHz = 6200.0f;
            p.noiseDecayMs = 22.0f; p.noiseMix = 0.25f;
            p.electronics = ElectronicsConfig::forDmx(23600.0f, 8900.0f, 0.70f);
            arr[18] = p;
        }

        // 19: DMX Tambourine
        {
            DrumPreset p{};
            p.id = 19; p.name = "DMX Tambourine";
            p.machine = MachineId::DMX; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 2850.0f;
            p.attackMs = 0.5f; p.decayMs = 195.0f; p.releaseMs = 30.0f;
            p.outputGain = 0.92f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 0.78f, 0.90f, 0.0f};
            p.modes[1] = {1.31f, 0.82f, 0.82f, 0.8f};
            p.modes[2] = {1.74f, 0.74f, 0.74f, 1.6f};
            p.modes[3] = {2.19f, 0.66f, 0.62f, 2.3f};
            p.modes[4] = {2.68f, 0.55f, 0.52f, 0.4f};
            p.modes[5] = {3.15f, 0.44f, 0.44f, 1.9f};
            p.damping = 0.22f; p.modalMix = 0.74f;
            p.collisionProb = 0.085f; p.collisionDecayMs = 155.0f;
            p.noiseLowHz = 3800.0f; p.noiseLowGain = 0.45f;
            p.noiseMidHz = 7200.0f; p.noiseMidGain = 0.92f;
            p.noiseHighHz = 10400.0f; p.noiseHighGain = 0.80f;
            p.noiseDecayMs = 175.0f; p.noiseMix = 0.65f;
            p.electronics = ElectronicsConfig::forDmx(25600.0f, 10200.0f, 0.60f);
            arr[19] = p;
        }

        // 20: DMX Cowbell (EPROM variant)
        {
            DrumPreset p{};
            p.id = 20; p.name = "DMX Cowbell (EPROM)";
            p.machine = MachineId::DMX; p.family = VoiceFamily::Metallic;
            p.baseFreqHz = 552.0f;
            p.attackMs = 0.1f; p.decayMs = 210.0f; p.releaseMs = 25.0f;
            p.outputGain = 0.94f;
            p.modalCount = 4;
            p.modes[0] = {1.00f,  1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.498f, 0.88f, 0.85f, 0.5f};
            p.modes[2] = {2.420f, 0.42f, 0.48f, 1.3f};
            p.modes[3] = {3.580f, 0.26f, 0.30f, 2.2f};
            p.damping = 0.26f; p.modalMix = 0.78f;
            p.fmRatio = 1.498f; p.fmIndex = 2.1f; p.fmFeedback = 0.22f; p.fmDecayMs = 95.0f; p.fmMix = 0.72f;
            p.transientLevel = 0.78f; p.transientDecayMs = 1.6f; p.transientCutoffHz = 4800.0f;
            p.electronics = ElectronicsConfig::forDmx(24400.0f, 8600.0f, 0.65f);
            arr[20] = p;
        }

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::dmx
