#pragma once

#include "../../presets/PresetTypes.hpp"
#include <array>

namespace vde::machines::r100 {

using dsp::electronics::ElectronicsConfig;

/**
 * 24 Kawai R-100 (1986/1987) Original Mode parametric presets (IDs 37..60).
 * Exact 8 banks x 3 factory voice inventory [DOCUMENTÉ]:
 *   BD 1/2/3, SD 1/2/3, Tom Hi/Mid/Lo, HH Closed/Open,
 *   Crash 1/2, Ride 1/2, China, Clap, Cowbell, Shaker, Agogo, Conga, Tambourine, Timbale, Claves.
 * Paired with dedicated R100Electronics (32 kHz M60009 ASIC ZOH + 12-bit non-linear DAC +
 * 4-pole Butterworth post-DAC LPF + crisp 1986 industrial upper-mid bite).
 */
inline const std::array<DrumPreset, 24>& getPresets() noexcept {
    static const std::array<DrumPreset, 24> kPresets = []() {
        std::array<DrumPreset, 24> arr{};

        // 37..39: Bass Drums 1 (Tight), 2 (Gated Cavern), 3 (Heavy)
        auto makeR100Kick = [](int id, const char* name, float baseHz, float fastSt,
                               float decayMs, float revMix, float revGateMs, float presenceDb) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::Kick;
            p.baseFreqHz = baseHz;
            p.pitchFastSt = fastSt; p.pitchFastTauMs = 3.2f;
            p.pitchSlowSt = 5.0f;   p.pitchSlowTauMs = 30.0f;
            p.attackMs = 0.10f; p.decayMs = decayMs; p.releaseMs = 25.0f;
            p.outputGain = 1.02f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.68f, 0.48f, 0.44f, 0.3f};
            p.modes[2] = {2.52f, 0.28f, 0.24f, 1.0f};
            p.modes[3] = {3.70f, 0.18f, 0.14f, 1.8f};
            p.damping = 0.34f; p.modalMix = 0.84f; p.harmonicMix = 0.72f;
            p.bodyCoupling = 0.12f; p.shellFreqRatio = 1.78f; p.shellDecayMult = 0.50f;
            p.transientLevel = 0.90f; p.transientDecayMs = 2.0f; p.transientCutoffHz = 4200.0f;
            p.noiseLowHz = 600.0f; p.noiseMidHz = 3200.0f; p.noiseHighHz = 7200.0f;
            p.noiseDecayMs = 16.0f; p.noiseMix = 0.22f;
            p.reverbMix = revMix; p.reverbDecayMs = 460.0f; p.reverbDampHz = 5200.0f; p.reverbGateMs = revGateMs;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14200.0f, presenceDb, 0.70f);
            return p;
        };
        arr[0] = makeR100Kick(37, "R-100 BD 1 (Tight)",        58.0f, 26.0f, 195.0f, 0.00f,   0.0f, 2.2f);
        arr[1] = makeR100Kick(38, "R-100 BD 2 (Gated Cavern)", 54.0f, 24.0f, 245.0f, 0.42f, 185.0f, 2.6f);
        arr[2] = makeR100Kick(39, "R-100 BD 3 (Heavy)",        49.0f, 28.0f, 285.0f, 0.08f,   0.0f, 1.8f);

        // 40..42: Snare Drums 1 (Crack), 2 (Gated Cavern), 3 (Punch)
        auto makeR100Snare = [](int id, const char* name, float baseHz, float decayMs,
                                float noiseMix, float revMix, float revGateMs, float presenceDb) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::Snare;
            p.baseFreqHz = baseHz;
            p.pitchFastSt = 12.5f; p.pitchFastTauMs = 2.4f;
            p.pitchSlowSt = 2.2f;  p.pitchSlowTauMs = 20.0f;
            p.attackMs = 0.08f; p.decayMs = decayMs; p.releaseMs = 24.0f;
            p.outputGain = 1.02f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 0.94f, 0.76f, 0.0f};
            p.modes[1] = {1.62f, 0.56f, 0.50f, 0.6f};
            p.modes[2] = {2.18f, 0.36f, 0.36f, 1.4f};
            p.modes[3] = {2.88f, 0.26f, 0.26f, 2.1f};
            p.modes[4] = {3.75f, 0.18f, 0.18f, 0.9f};
            p.damping = 0.30f; p.modalMix = 0.68f; p.harmonicMix = 0.44f;
            p.bodyCoupling = 0.18f; p.shellFreqRatio = 1.68f; p.shellDecayMult = 0.60f;
            p.transientLevel = 0.94f; p.transientDecayMs = 1.8f; p.transientCutoffHz = 5600.0f;
            p.noiseLowHz = 1250.0f; p.noiseLowQ = 1.1f; p.noiseLowGain = 0.60f;
            p.noiseMidHz = 3900.0f; p.noiseMidQ = 1.3f; p.noiseMidGain = 1.05f;
            p.noiseHighHz = 8400.0f; p.noiseHighQ = 0.8f; p.noiseHighGain = 0.78f;
            p.noiseDecayMs = decayMs * 0.92f; p.noiseMix = noiseMix;
            p.reverbMix = revMix; p.reverbDecayMs = 540.0f; p.reverbDampHz = 5800.0f; p.reverbGateMs = revGateMs;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14600.0f, presenceDb, 0.72f);
            return p;
        };
        arr[3] = makeR100Snare(40, "R-100 SD 1 (Crack)",        208.0f, 175.0f, 0.90f, 0.06f,   0.0f, 2.8f);
        arr[4] = makeR100Snare(41, "R-100 SD 2 (Gated Cavern)", 182.0f, 260.0f, 0.96f, 0.52f, 215.0f, 3.0f);
        arr[5] = makeR100Snare(42, "R-100 SD 3 (Punch)",        168.0f, 185.0f, 0.80f, 0.10f,   0.0f, 2.2f);

        // 43..45: 3 distinct R-100 Tom models (High, Mid, Low)
        auto makeR100Tom = [](int id, const char* name, float freqHz, float decayMs, float damp) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 10.5f; p.pitchFastTauMs = 3.8f;
            p.pitchSlowSt = 3.4f;  p.pitchSlowTauMs = 46.0f;
            p.attackMs = 0.15f; p.decayMs = decayMs; p.releaseMs = 34.0f;
            p.outputGain = 0.98f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.59f, 0.56f, 0.64f, 0.5f};
            p.modes[2] = {2.14f, 0.36f, 0.44f, 1.2f};
            p.modes[3] = {2.30f, 0.28f, 0.38f, 2.0f};
            p.modes[4] = {2.65f, 0.20f, 0.28f, 0.8f};
            p.modes[5] = {2.92f, 0.15f, 0.22f, 1.7f};
            p.damping = damp; p.modalMix = 0.92f; p.harmonicMix = 0.46f;
            p.bodyCoupling = 0.18f; p.shellFreqRatio = 1.46f; p.shellDecayMult = 0.72f;
            p.transientLevel = 0.78f; p.transientDecayMs = 2.4f; p.transientCutoffHz = 4400.0f;
            p.noiseLowHz = 950.0f; p.noiseMidHz = 3100.0f; p.noiseHighHz = 6800.0f;
            p.noiseDecayMs = 22.0f; p.noiseMix = 0.18f;
            p.reverbMix = 0.10f; p.reverbDecayMs = 240.0f; p.reverbDampHz = 5200.0f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14400.0f, 2.0f, 0.68f);
            return p;
        };
        arr[6] = makeR100Tom(43, "R-100 High Tom", 198.0f, 255.0f, 0.28f);
        arr[7] = makeR100Tom(44, "R-100 Mid Tom",  138.0f, 325.0f, 0.30f);
        arr[8] = makeR100Tom(45, "R-100 Low Tom",   94.0f, 405.0f, 0.32f);

        // 46..47: R-100 Closed / Open Hi-Hat
        auto makeR100Hat = [](int id, const char* name, float decayMs, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::HiHat;
            p.baseFreqHz = 415.0f;
            p.attackMs = 0.10f; p.decayMs = decayMs; p.releaseMs = 16.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            p.modes[0] = {1.00f,  0.66f, 0.80f, 0.1f};
            p.modes[1] = {1.432f, 0.80f, 0.74f, 0.8f};
            p.modes[2] = {1.688f, 0.84f, 0.68f, 1.5f};
            p.modes[3] = {2.045f, 0.86f, 0.62f, 2.2f};
            p.modes[4] = {2.592f, 0.76f, 0.54f, 0.4f};
            p.modes[5] = {2.915f, 0.70f, 0.46f, 1.9f};
            p.damping = 0.20f; p.modalMix = 0.52f; p.harmonicMix = 0.78f;
            p.fmRatio = 1.525f; p.fmIndex = 2.8f; p.fmFeedback = 0.34f; p.fmDecayMs = decayMs * 0.85f; p.fmMix = 0.58f;
            p.metallicPulse = 0.56f;
            p.transientLevel = 0.68f; p.transientDecayMs = 1.4f; p.transientCutoffHz = 9200.0f;
            p.noiseLowHz = 4800.0f; p.noiseLowGain = 0.44f;
            p.noiseMidHz = 8600.0f; p.noiseMidGain = 0.98f;
            p.noiseHighHz = 12000.0f; p.noiseHighGain = 0.92f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.84f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14800.0f, 2.4f, 0.68f);
            return p;
        };
        arr[9]  = makeR100Hat(46, "R-100 Closed HH",  52.0f, 0.88f);
        arr[10] = makeR100Hat(47, "R-100 Open HH",   440.0f, 0.94f);

        // 48..52: 5 Cymbals (Crash 1, Crash 2, Ride 1, Ride 2, China Cymbal)
        auto makeR100Cymbal = [](int id, const char* name, float baseHz, float decayMs,
                                 float noiseMix, float fmIdx, float pulse, float presenceDb) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = 0.18f; p.decayMs = decayMs; p.releaseMs = 65.0f;
            p.outputGain = 0.94f;
            p.modalCount = 8;
            p.modes[0] = {1.00f,  0.80f, 1.00f, 0.0f};
            p.modes[1] = {1.345f, 0.74f, 0.92f, 0.7f};
            p.modes[2] = {1.728f, 0.70f, 0.84f, 1.4f};
            p.modes[3] = {2.240f, 0.66f, 0.76f, 2.2f};
            p.modes[4] = {2.815f, 0.58f, 0.66f, 0.5f};
            p.modes[5] = {3.480f, 0.52f, 0.56f, 1.9f};
            p.modes[6] = {4.290f, 0.44f, 0.46f, 2.6f};
            p.modes[7] = {5.240f, 0.36f, 0.36f, 1.1f};
            p.damping = 0.18f; p.modalMix = 0.66f; p.harmonicMix = 0.76f;
            p.fmRatio = 1.642f; p.fmIndex = fmIdx; p.fmFeedback = 0.32f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = 0.60f;
            p.metallicPulse = pulse;
            p.transientLevel = 0.72f; p.transientDecayMs = 2.0f; p.transientCutoffHz = 7400.0f;
            p.noiseLowHz = 3400.0f; p.noiseLowGain = 0.56f;
            p.noiseMidHz = 7200.0f; p.noiseMidGain = 0.94f;
            p.noiseHighHz = 11400.0f; p.noiseHighGain = 0.86f;
            p.noiseDecayMs = decayMs * 0.92f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14900.0f, presenceDb, 0.70f);
            return p;
        };
        arr[11] = makeR100Cymbal(48, "R-100 Crash 1",      316.0f, 1380.0f, 0.90f, 2.4f, 0.46f, 2.2f);
        arr[12] = makeR100Cymbal(49, "R-100 Crash 2",      368.0f, 1180.0f, 0.94f, 2.7f, 0.52f, 2.6f);
        arr[13] = makeR100Cymbal(50, "R-100 Ride 1",       446.0f, 1150.0f, 0.52f, 1.9f, 0.36f, 2.0f);
        arr[14] = makeR100Cymbal(51, "R-100 Ride 2",       512.0f, 1020.0f, 0.46f, 2.2f, 0.40f, 2.4f);
        arr[15] = makeR100Cymbal(52, "R-100 China Cymbal", 274.0f,  980.0f, 0.98f, 3.8f, 0.72f, 3.2f);

        // 53: R-100 Handclap (snappy 1986 industrial clap)
        {
            DrumPreset p{};
            p.id = 53; p.name = "R-100 Handclap";
            p.machine = MachineId::R100; p.family = VoiceFamily::Clap;
            p.baseFreqHz = 1320.0f;
            p.attackMs = 0.08f; p.decayMs = 235.0f; p.releaseMs = 28.0f;
            p.outputGain = 1.00f;
            p.clapCount = 4;
            p.clapOffsetsMs = {0.0f, 7.8f, 16.5f, 26.0f, 0.0f};
            p.clapGains     = {1.00f, 0.88f, 0.92f, 0.94f, 0.0f};
            p.clapBurstDecayMs = 12.0f; p.clapTailDecayMs = 165.0f;
            p.noiseLowHz = 1180.0f; p.noiseLowQ = 1.6f; p.noiseLowGain = 0.76f;
            p.noiseMidHz = 2750.0f; p.noiseMidQ = 1.5f; p.noiseMidGain = 1.05f;
            p.noiseHighHz = 6800.0f; p.noiseHighQ = 0.9f; p.noiseHighGain = 0.62f;
            p.noiseDecayMs = 175.0f; p.noiseMix = 1.00f;
            p.reverbMix = 0.30f; p.reverbDecayMs = 310.0f; p.reverbDampHz = 5600.0f; p.reverbGateMs = 175.0f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14400.0f, 2.6f, 0.72f);
            arr[16] = p;
        }

        // 54: R-100 Cowbell
        {
            DrumPreset p{};
            p.id = 54; p.name = "R-100 Cowbell";
            p.machine = MachineId::R100; p.family = VoiceFamily::Metallic;
            p.baseFreqHz = 582.0f;
            p.attackMs = 0.08f; p.decayMs = 220.0f; p.releaseMs = 24.0f;
            p.outputGain = 0.96f;
            p.modalCount = 4;
            p.modes[0] = {1.00f,  1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.512f, 0.90f, 0.86f, 0.5f};
            p.modes[2] = {2.440f, 0.46f, 0.48f, 1.3f};
            p.modes[3] = {3.620f, 0.28f, 0.32f, 2.1f};
            p.damping = 0.22f; p.modalMix = 0.80f;
            p.fmRatio = 1.512f; p.fmIndex = 2.4f; p.fmFeedback = 0.26f; p.fmDecayMs = 105.0f; p.fmMix = 0.74f;
            p.transientLevel = 0.84f; p.transientDecayMs = 1.5f; p.transientCutoffHz = 5600.0f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14500.0f, 2.4f, 0.70f);
            arr[17] = p;
        }

        // 55: R-100 Shaker
        {
            DrumPreset p{};
            p.id = 55; p.name = "R-100 Shaker";
            p.machine = MachineId::R100; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 6400.0f;
            p.attackMs = 3.2f; p.decayMs = 96.0f; p.releaseMs = 18.0f;
            p.outputGain = 0.88f;
            p.modalCount = 3;
            p.modes[0] = {1.00f, 0.48f, 0.52f, 0.0f};
            p.modes[1] = {1.26f, 0.42f, 0.44f, 1.0f};
            p.modes[2] = {1.58f, 0.34f, 0.36f, 2.0f};
            p.damping = 0.22f; p.modalMix = 0.32f;
            p.collisionProb = 0.082f; p.collisionDecayMs = 82.0f;
            p.noiseLowHz = 4400.0f; p.noiseLowGain = 0.36f;
            p.noiseMidHz = 8200.0f; p.noiseMidGain = 0.98f;
            p.noiseHighHz = 11800.0f; p.noiseHighGain = 0.88f;
            p.noiseDecayMs = 92.0f; p.noiseMix = 0.82f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14800.0f, 2.0f, 0.65f);
            arr[18] = p;
        }

        // 56: R-100 Agogo
        {
            DrumPreset p{};
            p.id = 56; p.name = "R-100 Agogo";
            p.machine = MachineId::R100; p.family = VoiceFamily::Metallic;
            p.baseFreqHz = 845.0f;
            p.attackMs = 0.08f; p.decayMs = 265.0f; p.releaseMs = 28.0f;
            p.outputGain = 0.94f;
            p.modalCount = 5;
            p.modes[0] = {1.00f,  1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.396f, 0.84f, 0.88f, 0.7f};
            p.modes[2] = {2.185f, 0.54f, 0.62f, 1.4f};
            p.modes[3] = {3.120f, 0.36f, 0.44f, 2.2f};
            p.modes[4] = {4.350f, 0.22f, 0.30f, 0.9f};
            p.damping = 0.18f; p.modalMix = 0.86f;
            p.fmRatio = 1.396f; p.fmIndex = 2.0f; p.fmFeedback = 0.20f; p.fmDecayMs = 135.0f; p.fmMix = 0.66f;
            p.transientLevel = 0.80f; p.transientDecayMs = 1.4f; p.transientCutoffHz = 6200.0f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14600.0f, 2.2f, 0.68f);
            arr[19] = p;
        }

        // 57: R-100 Conga
        {
            DrumPreset p{};
            p.id = 57; p.name = "R-100 Conga";
            p.machine = MachineId::R100; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = 252.0f;
            p.pitchFastSt = 6.8f; p.pitchFastTauMs = 3.0f;
            p.pitchSlowSt = 2.0f; p.pitchSlowTauMs = 30.0f;
            p.attackMs = 0.25f; p.decayMs = 225.0f; p.releaseMs = 26.0f;
            p.outputGain = 0.96f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.54f, 0.54f, 0.60f, 0.5f};
            p.modes[2] = {2.08f, 0.36f, 0.42f, 1.3f};
            p.modes[3] = {2.62f, 0.22f, 0.28f, 2.1f};
            p.modes[4] = {3.24f, 0.14f, 0.18f, 0.8f};
            p.damping = 0.34f; p.modalMix = 0.92f; p.harmonicMix = 0.40f;
            p.bodyCoupling = 0.20f; p.shellFreqRatio = 1.38f; p.shellDecayMult = 0.68f;
            p.transientLevel = 0.74f; p.transientDecayMs = 3.0f; p.transientCutoffHz = 3600.0f;
            p.noiseLowHz = 1000.0f; p.noiseMidHz = 2800.0f; p.noiseHighHz = 5600.0f;
            p.noiseDecayMs = 18.0f; p.noiseMix = 0.16f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14200.0f, 2.0f, 0.66f);
            arr[20] = p;
        }

        // 58: R-100 Tambourine
        {
            DrumPreset p{};
            p.id = 58; p.name = "R-100 Tambourine";
            p.machine = MachineId::R100; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 3280.0f;
            p.attackMs = 0.4f; p.decayMs = 205.0f; p.releaseMs = 28.0f;
            p.outputGain = 0.92f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 0.82f, 0.90f, 0.0f};
            p.modes[1] = {1.28f, 0.84f, 0.82f, 0.7f};
            p.modes[2] = {1.70f, 0.76f, 0.74f, 1.5f};
            p.modes[3] = {2.16f, 0.68f, 0.62f, 2.2f};
            p.modes[4] = {2.64f, 0.56f, 0.52f, 0.4f};
            p.modes[5] = {3.12f, 0.46f, 0.42f, 1.8f};
            p.damping = 0.18f; p.modalMix = 0.80f;
            p.collisionProb = 0.092f; p.collisionDecayMs = 162.0f;
            p.noiseLowHz = 4400.0f; p.noiseLowGain = 0.42f;
            p.noiseMidHz = 8200.0f; p.noiseMidGain = 0.96f;
            p.noiseHighHz = 11800.0f; p.noiseHighGain = 0.88f;
            p.noiseDecayMs = 185.0f; p.noiseMix = 0.66f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14800.0f, 2.2f, 0.68f);
            arr[21] = p;
        }

        // 59: R-100 Timbale (crisp metallic shell + tight high head)
        {
            DrumPreset p{};
            p.id = 59; p.name = "R-100 Timbale";
            p.machine = MachineId::R100; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 345.0f;
            p.pitchFastSt = 8.5f; p.pitchFastTauMs = 2.6f;
            p.pitchSlowSt = 1.5f; p.pitchSlowTauMs = 28.0f;
            p.attackMs = 0.08f; p.decayMs = 245.0f; p.releaseMs = 28.0f;
            p.outputGain = 0.96f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.58f, 0.72f, 0.82f, 0.6f};
            p.modes[2] = {2.14f, 0.56f, 0.68f, 1.3f};
            p.modes[3] = {2.76f, 0.42f, 0.54f, 2.1f};
            p.modes[4] = {3.48f, 0.30f, 0.40f, 0.8f};
            p.modes[5] = {4.32f, 0.22f, 0.30f, 1.7f};
            p.damping = 0.20f; p.modalMix = 0.94f;
            p.waveguideFeedback = 0.93f; p.waveguideDampHz = 7200.0f;
            p.transientLevel = 0.90f; p.transientDecayMs = 1.6f; p.transientCutoffHz = 6200.0f;
            p.noiseLowHz = 1600.0f; p.noiseMidHz = 4200.0f; p.noiseHighHz = 8200.0f;
            p.noiseDecayMs = 24.0f; p.noiseMix = 0.20f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14600.0f, 2.5f, 0.70f);
            arr[22] = p;
        }

        // 60: R-100 Claves
        {
            DrumPreset p{};
            p.id = 60; p.name = "R-100 Claves";
            p.machine = MachineId::R100; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 2420.0f;
            p.pitchFastSt = 2.0f; p.pitchFastTauMs = 0.9f;
            p.attackMs = 0.04f; p.decayMs = 42.0f; p.releaseMs = 12.0f;
            p.outputGain = 0.94f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.41f, 0.45f, 0.52f, 0.7f};
            p.modes[2] = {2.12f, 0.28f, 0.32f, 1.5f};
            p.modes[3] = {2.86f, 0.16f, 0.20f, 2.2f};
            p.damping = 0.18f; p.modalMix = 0.90f;
            p.waveguideFeedback = 0.94f; p.waveguideDampHz = 8400.0f;
            p.transientLevel = 0.88f; p.transientDecayMs = 0.9f; p.transientCutoffHz = 7200.0f;
            p.noiseLowHz = 2200.0f; p.noiseMidHz = 5200.0f; p.noiseHighHz = 8800.0f;
            p.noiseDecayMs = 8.0f; p.noiseMix = 0.10f;
            p.electronics = ElectronicsConfig::forR100(32000.0f, 14800.0f, 2.0f, 0.68f);
            arr[23] = p;
        }

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::r100
