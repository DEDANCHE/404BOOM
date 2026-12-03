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
 * Physical/spectral/envelope coefficients calibrated against real hardware Kawai R-100 measurements
 * (strictly compact scalar parameters: 0 samples, 0 PCM tables, 0 waveform dumps).
 */
inline const std::array<DrumPreset, 24>& getPresets() noexcept {
    static const std::array<DrumPreset, 24> kPresets = []() {
        std::array<DrumPreset, 24> arr{};

        // 37..39: Bass Drums 1 (Tight: 47 Hz / 145 ms), 2 (Punch/Cavern: 59+100 Hz / 114 ms), 3 (Heavy: 45 Hz / 245 ms)
        auto makeR100Kick = [](int id, const char* name, float baseHz, float fastSt,
                               float decayMs, float mode2Amp, float noiseMix, float revMix, float revGateMs,
                               float presenceDb, float cutoffHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::Kick;
            p.baseFreqHz = baseHz;
            p.pitchFastSt = fastSt; p.pitchFastTauMs = 3.8f;
            p.pitchSlowSt = 3.6f;   p.pitchSlowTauMs = 26.0f;
            p.attackMs = 0.80f; p.decayMs = decayMs; p.releaseMs = 22.0f;
            p.outputGain = 1.02f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.69f, mode2Amp, 0.62f, 0.3f};
            p.modes[2] = {2.39f, 0.16f, 0.30f, 1.0f};
            p.modes[3] = {3.18f, 0.08f, 0.16f, 1.8f};
            p.damping = 0.42f; p.modalMix = 0.90f; p.harmonicMix = 0.76f;
            p.bodyCoupling = 0.12f; p.shellFreqRatio = 1.69f; p.shellDecayMult = 0.48f;
            p.transientLevel = 0.72f; p.transientDecayMs = 4.6f; p.transientCutoffHz = 3200.0f;
            p.noiseLowHz = 520.0f; p.noiseLowGain = 0.85f;
            p.noiseMidHz = 2400.0f; p.noiseMidGain = 1.10f;
            p.noiseHighHz = 5800.0f; p.noiseHighGain = 0.80f;
            p.noiseDecayMs = 25.0f; p.noiseMix = noiseMix;
            p.reverbMix = revMix; p.reverbDecayMs = 420.0f; p.reverbDampHz = 4600.0f; p.reverbGateMs = revGateMs;
            p.electronics = ElectronicsConfig::forR100(cutoffHz, presenceDb, 0.70f);
            return p;
        };
        arr[0] = makeR100Kick(37, "R-100 BD 1 (Tight)",        47.0f, 16.0f, 145.0f, 0.18f, 0.26f, 0.00f,   0.0f, 1.8f,  9800.0f);
        arr[1] = makeR100Kick(38, "R-100 BD 2 (Gated Cavern)", 59.0f, 11.0f, 114.0f, 0.72f, 0.42f, 0.24f, 135.0f, 2.2f, 10200.0f);
        arr[2] = makeR100Kick(39, "R-100 BD 3 (Heavy)",        45.0f, 20.0f, 240.0f, 0.34f, 0.28f, 0.06f,   0.0f, 1.6f,  9400.0f);

        // 40..42: Snare Drums 1 (188 Hz / warm body), 2 (285+642 Hz / bright mid cavern), 3 (168 Hz / punch)
        auto makeR100Snare = [](int id, const char* name, float baseHz, float decayMs,
                                float noiseMix, float modalMix, float harmonicMix, float revMix, float revGateMs,
                                float presenceDb, float cutoffHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::Snare;
            p.baseFreqHz = baseHz;
            p.pitchFastSt = 7.5f; p.pitchFastTauMs = 2.6f;
            p.pitchSlowSt = 1.4f; p.pitchSlowTauMs = 20.0f;
            p.attackMs = 0.35f; p.decayMs = decayMs; p.releaseMs = 26.0f;
            p.outputGain = 1.02f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 0.86f, 0.0f};
            p.modes[1] = {1.48f, 0.28f, 0.56f, 0.6f};
            p.modes[2] = {2.25f, 0.42f, 0.46f, 1.4f};
            p.modes[3] = {3.18f, 0.28f, 0.32f, 2.1f};
            p.modes[4] = {4.45f, 0.18f, 0.22f, 0.9f};
            p.damping = 0.32f; p.modalMix = modalMix; p.harmonicMix = harmonicMix;
            p.bodyCoupling = 0.16f; p.shellFreqRatio = 1.62f; p.shellDecayMult = 0.58f;
            p.transientLevel = 0.82f; p.transientDecayMs = 2.0f; p.transientCutoffHz = 4800.0f;
            p.noiseLowHz = 1280.0f; p.noiseLowQ = 1.2f; p.noiseLowGain = 0.68f;
            p.noiseMidHz = 3400.0f; p.noiseMidQ = 1.2f; p.noiseMidGain = 0.98f;
            p.noiseHighHz = 6800.0f; p.noiseHighQ = 0.85f; p.noiseHighGain = 0.48f;
            p.noiseDecayMs = decayMs * 0.90f; p.noiseMix = noiseMix;
            p.reverbMix = revMix; p.reverbDecayMs = 360.0f; p.reverbDampHz = 4600.0f; p.reverbGateMs = revGateMs;
            p.electronics = ElectronicsConfig::forR100(cutoffHz, presenceDb, 0.72f);
            return p;
        };
        arr[3] = makeR100Snare(40, "R-100 SD 1 (Crack)",        188.0f, 258.0f, 0.52f, 0.88f, 0.56f, 0.05f,   0.0f, 2.0f, 9200.0f);
        arr[4] = makeR100Snare(41, "R-100 SD 2 (Gated Cavern)", 285.0f, 215.0f, 1.25f, 0.45f, 0.24f, 0.30f, 185.0f, 3.0f, 8400.0f);
        arr[5] = makeR100Snare(42, "R-100 SD 3 (Punch)",        168.0f, 195.0f, 0.74f, 0.76f, 0.56f, 0.08f,   0.0f, 2.2f, 9800.0f);

        // 43..45: 3 distinct R-100 Tom models (calibrated to Tomh 161+264 Hz / 418 ms & Toml 198+108 Hz / 385 ms)
        auto makeR100Tom = [](int id, const char* name, float freqHz, float mode2Ratio, float mode2Amp,
                              float decayMs, float damp) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 5.5f; p.pitchFastTauMs = 4.2f;
            p.pitchSlowSt = 1.8f; p.pitchSlowTauMs = 48.0f;
            p.attackMs = 0.65f; p.decayMs = decayMs; p.releaseMs = 38.0f;
            p.outputGain = 0.98f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {mode2Ratio, mode2Amp, 0.72f, 0.5f};
            p.modes[2] = {1.64f, 0.28f, 0.48f, 1.2f};
            p.modes[3] = {2.24f, 0.16f, 0.36f, 2.0f};
            p.modes[4] = {2.95f, 0.10f, 0.26f, 0.8f};
            p.damping = damp; p.modalMix = 0.94f; p.harmonicMix = 0.62f;
            p.bodyCoupling = 0.16f; p.shellFreqRatio = 1.64f; p.shellDecayMult = 0.65f;
            p.transientLevel = 0.62f; p.transientDecayMs = 3.4f; p.transientCutoffHz = 3400.0f;
            p.noiseLowHz = 680.0f; p.noiseLowGain = 1.10f;
            p.noiseMidHz = 2200.0f; p.noiseMidGain = 0.85f;
            p.noiseHighHz = 5000.0f; p.noiseHighGain = 0.55f;
            p.noiseDecayMs = 32.0f; p.noiseMix = 0.14f;
            p.reverbMix = 0.06f; p.reverbDecayMs = 220.0f; p.reverbDampHz = 4400.0f;
            p.electronics = ElectronicsConfig::forR100(9600.0f, 1.8f, 0.68f);
            return p;
        };
        arr[6] = makeR100Tom(43, "R-100 High Tom", 161.0f, 1.640f, 0.42f, 415.0f, 0.36f);
        arr[7] = makeR100Tom(44, "R-100 Mid Tom",  134.0f, 1.720f, 0.48f, 480.0f, 0.36f);
        arr[8] = makeR100Tom(45, "R-100 Low Tom",  198.0f, 0.545f, 0.46f, 420.0f, 0.36f);

        // 46..47: R-100 Closed / Open Hi-Hat (calibrated to HH_cl 5.47 kHz / 201 ms & HH_op 4.44 kHz / 805 ms)
        auto makeR100Hat = [](int id, const char* name, float baseHz, float decayMs,
                              float gain, float cutoffHz, float lowHz, float lowGain, float midHz, float highGain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::HiHat;
            p.baseFreqHz = baseHz;
            p.attackMs = 0.30f; p.decayMs = decayMs; p.releaseMs = 28.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            p.modes[0] = {1.000f, 1.00f, 0.88f, 0.1f};
            p.modes[1] = {1.055f, 0.62f, 0.82f, 0.8f};
            p.modes[2] = {1.336f, 0.72f, 0.76f, 1.5f};
            p.modes[3] = {1.436f, 0.44f, 0.68f, 2.2f};
            p.modes[4] = {1.680f, 0.52f, 0.60f, 0.4f};
            p.modes[5] = {2.120f, 0.38f, 0.50f, 1.9f};
            p.damping = 0.22f; p.modalMix = 0.58f; p.harmonicMix = 0.62f;
            p.fmRatio = 1.336f; p.fmIndex = 2.4f; p.fmFeedback = 0.30f; p.fmDecayMs = decayMs * 0.85f; p.fmMix = 0.54f;
            p.metallicPulse = 0.52f;
            p.transientLevel = 0.60f; p.transientDecayMs = 1.6f; p.transientCutoffHz = 8400.0f;
            p.noiseLowHz = lowHz; p.noiseLowGain = lowGain;
            p.noiseMidHz = midHz; p.noiseMidGain = 1.02f;
            p.noiseHighHz = 10400.0f; p.noiseHighGain = highGain;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.86f;
            p.electronics = ElectronicsConfig::forR100(cutoffHz, 2.2f, 0.68f);
            return p;
        };
        arr[9]  = makeR100Hat(46, "R-100 Closed HH", 3885.0f, 198.0f, 0.88f, 12200.0f, 4200.0f, 0.46f, 7200.0f, 0.88f);
        arr[10] = makeR100Hat(47, "R-100 Open HH",   2850.0f, 820.0f, 0.94f,  8800.0f, 1900.0f, 0.78f, 5200.0f, 0.42f);

        // 48..52: 5 Cymbals (calibrated to Crashch3 3.41 kHz / 1.67s, Ride1 4.25 kHz / 0.99s, Ride2 2.99 kHz / 0.59s)
        auto makeR100Cymbal = [](int id, const char* name, float baseHz, float decayMs,
                                 float noiseMix, float fmIdx, float pulse, float presenceDb,
                                 float cutoffHz, float lowHz, float lowGain, float midHz, float highGain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::R100; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = 0.35f; p.decayMs = decayMs; p.releaseMs = 75.0f;
            p.outputGain = 0.94f;
            p.modalCount = 6;
            p.modes[0] = {1.000f, 0.86f, 1.00f, 0.0f};
            p.modes[1] = {1.068f, 0.78f, 0.92f, 0.7f};
            p.modes[2] = {1.280f, 1.00f, 0.86f, 1.4f};
            p.modes[3] = {1.560f, 0.72f, 0.76f, 2.2f};
            p.modes[4] = {1.920f, 0.56f, 0.66f, 0.5f};
            p.modes[5] = {2.410f, 0.42f, 0.54f, 1.9f};
            p.damping = 0.18f; p.modalMix = 0.68f; p.harmonicMix = 0.60f;
            p.fmRatio = 1.560f; p.fmIndex = fmIdx; p.fmFeedback = 0.28f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = 0.54f;
            p.metallicPulse = pulse;
            p.transientLevel = 0.68f; p.transientDecayMs = 2.0f; p.transientCutoffHz = 6800.0f;
            p.noiseLowHz = lowHz; p.noiseLowGain = lowGain;
            p.noiseMidHz = midHz; p.noiseMidGain = 0.96f;
            p.noiseHighHz = 8600.0f; p.noiseHighGain = highGain;
            p.noiseDecayMs = decayMs * 0.92f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forR100(cutoffHz, presenceDb, 0.70f);
            return p;
        };
        arr[11] = makeR100Cymbal(48, "R-100 Crash 1",      2180.0f, 1720.0f, 0.88f, 2.2f, 0.44f, 2.0f, 7800.0f, 1650.0f, 0.98f, 4400.0f, 0.28f);
        arr[12] = makeR100Cymbal(49, "R-100 Crash 2",      2520.0f, 1450.0f, 0.92f, 2.5f, 0.48f, 2.4f, 8800.0f, 1900.0f, 0.80f, 4800.0f, 0.36f);
        arr[13] = makeR100Cymbal(50, "R-100 Ride 1",       2950.0f,  980.0f, 0.60f, 1.8f, 0.36f, 2.0f, 6800.0f, 1850.0f, 0.92f, 4600.0f, 0.12f);
        arr[14] = makeR100Cymbal(51, "R-100 Ride 2",       1950.0f,  610.0f, 0.56f, 2.0f, 0.38f, 2.2f, 6200.0f, 1550.0f, 0.98f, 3600.0f, 0.10f);
        arr[15] = makeR100Cymbal(52, "R-100 China Cymbal", 2420.0f, 1050.0f, 0.94f, 3.4f, 0.66f, 3.0f, 9400.0f, 2100.0f, 0.76f, 5200.0f, 0.42f);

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
            p.noiseHighHz = 6800.0f; p.noiseHighQ = 0.9f; p.noiseHighGain = 0.52f;
            p.noiseDecayMs = 175.0f; p.noiseMix = 1.00f;
            p.reverbMix = 0.30f; p.reverbDecayMs = 310.0f; p.reverbDampHz = 5000.0f; p.reverbGateMs = 175.0f;
            p.electronics = ElectronicsConfig::forR100(10400.0f, 2.6f, 0.72f);
            arr[16] = p;
        }

        // 54: R-100 Cowbell (calibrated to Cowb-Ch3: 451 Hz + 979 Hz (2.17x) + 2250 Hz, Cent 636 Hz, T60 114 ms)
        {
            DrumPreset p{};
            p.id = 54; p.name = "R-100 Cowbell";
            p.machine = MachineId::R100; p.family = VoiceFamily::Metallic;
            p.baseFreqHz = 451.0f;
            p.attackMs = 0.25f; p.decayMs = 114.0f; p.releaseMs = 20.0f;
            p.outputGain = 0.96f;
            p.modalCount = 4;
            p.modes[0] = {1.000f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {2.171f, 0.42f, 0.76f, 0.5f};
            p.modes[2] = {2.676f, 0.14f, 0.48f, 1.3f};
            p.modes[3] = {4.989f, 0.22f, 0.36f, 2.1f};
            p.damping = 0.28f; p.modalMix = 0.88f;
            p.fmRatio = 2.171f; p.fmIndex = 1.45f; p.fmFeedback = 0.16f; p.fmDecayMs = 75.0f; p.fmMix = 0.48f;
            p.transientLevel = 0.65f; p.transientDecayMs = 1.5f; p.transientCutoffHz = 4200.0f;
            p.electronics = ElectronicsConfig::forR100(8200.0f, 2.0f, 0.70f);
            arr[17] = p;
        }

        // 55: R-100 Shaker (calibrated to Shakech3: Cent 7.16 kHz, R85 9.94 kHz, Atk 22 ms, T60 156 ms)
        {
            DrumPreset p{};
            p.id = 55; p.name = "R-100 Shaker";
            p.machine = MachineId::R100; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 6193.0f;
            p.attackMs = 22.0f; p.decayMs = 156.0f; p.releaseMs = 22.0f;
            p.outputGain = 0.88f;
            p.modalCount = 4;
            p.modes[0] = {1.000f, 0.84f, 0.62f, 0.0f};
            p.modes[1] = {1.065f, 0.66f, 0.56f, 1.0f};
            p.modes[2] = {1.085f, 1.00f, 0.52f, 2.0f};
            p.modes[3] = {1.380f, 0.60f, 0.44f, 0.6f};
            p.damping = 0.20f; p.modalMix = 0.42f;
            p.collisionProb = 0.085f; p.collisionDecayMs = 135.0f;
            p.noiseLowHz = 5600.0f; p.noiseLowGain = 0.0f;
            p.noiseMidHz = 7800.0f; p.noiseMidGain = 1.30f;
            p.noiseHighHz = 10800.0f; p.noiseHighGain = 1.20f;
            p.noiseDecayMs = 156.0f; p.noiseMix = 0.94f;
            p.electronics = ElectronicsConfig::forR100(13400.0f, 2.0f, 0.65f);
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
            p.electronics = ElectronicsConfig::forR100(11800.0f, 2.2f, 0.68f);
            arr[19] = p;
        }

        // 57: R-100 Conga (calibrated to Conglch3: 182 Hz, T60 388 ms, Cent 184 Hz)
        {
            DrumPreset p{};
            p.id = 57; p.name = "R-100 Conga";
            p.machine = MachineId::R100; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = 182.0f;
            p.pitchFastSt = 2.0f; p.pitchFastTauMs = 3.2f;
            p.pitchSlowSt = 0.5f; p.pitchSlowTauMs = 30.0f;
            p.attackMs = 0.65f; p.decayMs = 385.0f; p.releaseMs = 32.0f;
            p.outputGain = 0.96f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.68f, 0.12f, 0.52f, 0.5f};
            p.modes[2] = {2.32f, 0.08f, 0.36f, 1.3f};
            p.modes[3] = {2.95f, 0.04f, 0.24f, 2.1f};
            p.damping = 0.42f; p.modalMix = 0.96f; p.harmonicMix = 0.68f;
            p.bodyCoupling = 0.14f; p.shellFreqRatio = 1.68f; p.shellDecayMult = 0.58f;
            p.transientLevel = 0.42f; p.transientDecayMs = 2.8f; p.transientCutoffHz = 2600.0f;
            p.noiseLowHz = 850.0f; p.noiseMidHz = 2200.0f; p.noiseHighHz = 4800.0f;
            p.noiseDecayMs = 16.0f; p.noiseMix = 0.06f;
            p.electronics = ElectronicsConfig::forR100(9400.0f, 1.6f, 0.66f);
            arr[20] = p;
        }

        // 58: R-100 Tambourine
        {
            DrumPreset p{};
            p.id = 58; p.name = "R-100 Tambourine";
            p.machine = MachineId::R100; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 4580.0f;
            p.attackMs = 0.4f; p.decayMs = 205.0f; p.releaseMs = 28.0f;
            p.outputGain = 0.92f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 0.82f, 0.90f, 0.0f};
            p.modes[1] = {1.24f, 0.84f, 0.82f, 0.7f};
            p.modes[2] = {1.52f, 0.76f, 0.74f, 1.5f};
            p.modes[3] = {1.84f, 0.68f, 0.62f, 2.2f};
            p.modes[4] = {2.12f, 0.56f, 0.52f, 0.4f};
            p.modes[5] = {2.44f, 0.46f, 0.42f, 1.8f};
            p.damping = 0.18f; p.modalMix = 0.80f;
            p.collisionProb = 0.092f; p.collisionDecayMs = 162.0f;
            p.noiseLowHz = 4600.0f; p.noiseLowGain = 0.34f;
            p.noiseMidHz = 7800.0f; p.noiseMidGain = 1.00f;
            p.noiseHighHz = 10800.0f; p.noiseHighGain = 0.86f;
            p.noiseDecayMs = 185.0f; p.noiseMix = 0.72f;
            p.electronics = ElectronicsConfig::forR100(12600.0f, 2.2f, 0.68f);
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
            p.electronics = ElectronicsConfig::forR100(11800.0f, 2.5f, 0.70f);
            arr[22] = p;
        }

        // 60: R-100 Claves
        {
            DrumPreset p{};
            p.id = 60; p.name = "R-100 Claves";
            p.machine = MachineId::R100; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 2420.0f;
            p.pitchFastSt = 2.0f; p.pitchFastTauMs = 0.9f;
            p.attackMs = 0.04f; p.decayMs = 48.0f; p.releaseMs = 12.0f;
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
            p.electronics = ElectronicsConfig::forR100(12200.0f, 2.0f, 0.68f);
            arr[23] = p;
        }


        // Automated scalar calibration (dual-slope, EPROM gate, 3-band body EQ) for R100
        // ID 37 (BassDrum1--Ch3.wav): 67.25 -> 69.74
        arr[0].fastDecayMs = 79.980f; arr[0].fastDecayMix = 0.000f; arr[0].epromGateMs = 112.681f; arr[0].transientLevel = 0.164f;
        arr[0].noiseMix = 0.295f; arr[0].eq1Hz = 899.979f; arr[0].eq1Db = 5.773f; arr[0].eq2Hz = 5199.986f;
        arr[0].eq2Db = -1.744f; arr[0].eqHighDb = -13.883f;
        // ID 38 (BassDrum2--Ch3.wav): 70.96 -> 81.06
        arr[1].fastDecayMs = 77.451f; arr[1].fastDecayMix = 0.000f; arr[1].epromGateMs = 485.000f; arr[1].transientLevel = 0.460f;
        arr[1].noiseMix = 0.122f; arr[1].eq1Hz = 459.529f; arr[1].eq1Db = -6.974f; arr[1].eq2Hz = 1181.810f;
        arr[1].eq2Db = -11.656f; arr[1].eqHighDb = 3.880f;
        // ID 40 (SnareDrum_1--Ch3.wav): 75.57 -> 76.08
        arr[3].fastDecayMs = 89.977f; arr[3].fastDecayMix = 0.196f; arr[3].noiseMix = 0.848f; arr[3].noiseDecayMs = 310.000f;
        arr[3].transientLevel = 0.380f; arr[3].eq1Hz = 2599.976f; arr[3].eq1Db = -0.371f; arr[3].eq2Hz = 8499.985f;
        arr[3].eq2Db = 0.797f; arr[3].eqHighDb = -1.262f;
        // ID 41 (SnareDrum_2--Ch3.wav): 65.72 -> 71.10
        arr[4].fastDecayMs = 89.977f; arr[4].fastDecayMix = 0.000f; arr[4].noiseMix = 0.254f; arr[4].noiseDecayMs = 800.000f;
        arr[4].transientLevel = 0.900f; arr[4].eq1Hz = 2370.015f; arr[4].eq1Db = 7.912f; arr[4].eq2Hz = 5698.456f;
        arr[4].eq2Db = -6.989f; arr[4].eqHighDb = 5.204f;
        // ID 43 (Tomh-Ch3.wav): 66.66 -> 73.07
        arr[6].fastDecayMs = 122.159f; arr[6].fastDecayMix = 0.622f; arr[6].epromGateMs = 225.575f; arr[6].noiseMix = 0.179f;
        arr[6].transientLevel = 1.194f; arr[6].eq1Hz = 440.608f; arr[6].eq1Db = 1.617f; arr[6].eq2Hz = 2295.240f;
        arr[6].eq2Db = 1.468f; arr[6].eqHighDb = 9.282f;
        // ID 45 (Toml-Ch3.wav): 65.80 -> 72.96
        arr[8].fastDecayMs = 67.332f; arr[8].fastDecayMix = 0.578f; arr[8].epromGateMs = 311.939f; arr[8].noiseMix = 0.532f;
        arr[8].transientLevel = 0.452f; arr[8].eq1Hz = 536.704f; arr[8].eq1Db = 3.543f; arr[8].eq2Hz = 4709.714f;
        arr[8].eq2Db = 12.000f; arr[8].eqHighDb = 7.901f;
        // ID 46 (HH_cl-Ch3.wav): 61.42 -> 75.90
        arr[9].fastDecayMs = 18.852f; arr[9].fastDecayMix = 0.654f; arr[9].epromGateMs = 112.255f; arr[9].noiseMix = 0.779f;
        arr[9].electronics.filterCutoffHz = 8964.130f; arr[9].eq1Hz = 4710.598f; arr[9].eq1Db = -9.404f; arr[9].eq2Hz = 9461.567f;
        arr[9].eq2Db = 3.734f; arr[9].eqHighDb = 10.100f;
        // ID 47 (HH_op-Ch3.wav): 61.76 -> 68.15
        arr[10].fastDecayMs = 137.975f; arr[10].fastDecayMix = 0.396f; arr[10].epromGateMs = 0.000f; arr[10].noiseMix = 1.385f;
        arr[10].electronics.filterCutoffHz = 10397.717f; arr[10].eq1Hz = 3442.659f; arr[10].eq1Db = -14.000f; arr[10].eq2Hz = 7372.018f;
        arr[10].eq2Db = -11.899f; arr[10].eqHighDb = -3.263f;
        // ID 48 (Crashch3.wav): 59.99 -> 63.67
        arr[11].fastDecayMs = 259.986f; arr[11].fastDecayMix = 0.083f; arr[11].epromGateMs = 1390.383f; arr[11].noiseMix = 0.634f;
        arr[11].electronics.filterCutoffHz = 9189.372f; arr[11].eq1Hz = 4799.975f; arr[11].eq1Db = -2.523f; arr[11].eq2Hz = 10499.984f;
        arr[11].eq2Db = -1.934f; arr[11].eqHighDb = 0.000f;
        // ID 50 (Ride1ch3.wav): 50.05 -> 62.75
        arr[13].fastDecayMs = 16.626f; arr[13].fastDecayMix = 0.682f; arr[13].epromGateMs = 1109.563f; arr[13].noiseMix = 0.278f;
        arr[13].electronics.filterCutoffHz = 9295.020f; arr[13].eq1Hz = 4092.571f; arr[13].eq1Db = -10.962f; arr[13].eq2Hz = 5758.549f;
        arr[13].eq2Db = -10.227f; arr[13].eqHighDb = 11.841f;
        // ID 51 (Ride2ch3.wav): 58.78 -> 62.59
        arr[14].fastDecayMs = 259.986f; arr[14].fastDecayMix = 0.000f; arr[14].epromGateMs = 600.402f; arr[14].noiseMix = 0.779f;
        arr[14].electronics.filterCutoffHz = 6602.104f; arr[14].eq1Hz = 4799.975f; arr[14].eq1Db = 0.097f; arr[14].eq2Hz = 5600.000f;
        arr[14].eq2Db = 0.000f; arr[14].eqHighDb = 0.000f;
        // ID 54 (Cowb-Ch3.wav): 62.33 -> 64.29
        arr[17].fastDecayMs = 88.535f; arr[17].fastDecayMix = 0.614f; arr[17].epromGateMs = 116.733f; arr[17].noiseMix = 1.384f;
        arr[17].transientLevel = 0.851f; arr[17].eq1Hz = 1817.283f; arr[17].eq1Db = -0.522f; arr[17].eq2Hz = 7293.418f;
        arr[17].eq2Db = 5.631f; arr[17].eqHighDb = 2.363f;
        // ID 55 (Shakech3.wav): 57.67 -> 72.97
        arr[18].attackMs = 30.353f; arr[18].fastDecayMs = 26.959f; arr[18].fastDecayMix = 0.545f; arr[18].epromGateMs = 0.000f;
        arr[18].noiseMix = 0.542f; arr[18].eq1Hz = 2544.537f; arr[18].eq1Db = -10.677f; arr[18].eq2Hz = 9346.781f;
        arr[18].eq2Db = 6.495f; arr[18].eqHighDb = 1.745f;
        // ID 57 (Conglch3.wav): 73.75 -> 79.36
        arr[20].fastDecayMs = 14.894f; arr[20].fastDecayMix = 0.209f; arr[20].epromGateMs = 188.311f; arr[20].noiseMix = 0.229f;
        arr[20].transientLevel = 0.116f; arr[20].eq1Hz = 360.956f; arr[20].eq1Db = 6.277f; arr[20].eq2Hz = 2297.904f;
        arr[20].eq2Db = 6.483f; arr[20].eqHighDb = 1.039f;


        // Stage-2 timbre/attack refinement on weak presets (R100)
        // ID 50 stage-2: 55.60 -> 56.00
        arr[13].attackMs = 4.776f; arr[13].metallicPulse = 0.775f; arr[13].fmIndex = 1.040f; arr[13].damping = 0.535f;
        arr[13].modes[1].amplitude = 0.897f; arr[13].modes[2].amplitude = 0.932f;
        // ID 51 stage-2: 59.55 -> 65.06
        arr[14].attackMs = 22.836f; arr[14].metallicPulse = 0.104f; arr[14].fmIndex = 2.915f; arr[14].damping = 0.430f;
        arr[14].modes[1].amplitude = 0.273f; arr[14].modes[2].amplitude = 1.273f;


        // === OPTION-C-STAGE3-BEGIN ===
        // Option C Stage-3 MelFormantEq + DynamicSpectralTilt + PiecewiseLogContour (R100)
        // ID 37 (BassDrum1--Ch3.wav): 69.74 -> 73.94
        arr[0].melEqDb = {2.200f, -3.100f, -0.900f, 2.200f, 2.200f, 3.100f, 2.200f, -0.900f, -1.300f, 0.000f};
        // ID 38 (BassDrum2--Ch3.wav): 81.06 -> 85.17
        arr[1].melEqDb = {-1.414f, 3.864f, -4.868f, -3.750f, 5.717f, -2.105f, -2.502f, 0.487f, -3.594f, 9.807f};
        // ID 40 (SnareDrum_1--Ch3.wav): 76.08 -> 78.84
        arr[3].tiltHz = 8999.97f; arr[3].tiltStartDb = -2.593f; arr[3].tiltEndDb = 0.430f; arr[3].tiltTauMs = 42.31f;
        arr[3].envT0Ms = 5.348f; arr[3].envDb0 = -3.888f; arr[3].envT1Ms = 33.000f; arr[3].envDb1 = -4.000f;
        arr[3].envT2Ms = 111.000f; arr[3].envDb2 = 8.000f; arr[3].envT3Ms = 264.000f;
        // ID 41 (SnareDrum_2--Ch3.wav): 71.10 -> 82.74
        arr[4].melEqDb = {3.205f, 12.960f, -9.197f, 10.798f, 1.359f, 1.256f, -3.375f, 7.568f, -4.161f, -6.692f};
        arr[4].tiltHz = 8999.97f; arr[4].tiltStartDb = 1.918f; arr[4].tiltEndDb = -3.026f; arr[4].tiltTauMs = 214.39f;
        arr[4].envT0Ms = 2.525f; arr[4].envDb0 = -1.061f; arr[4].envT1Ms = 34.000f; arr[4].envDb1 = -8.000f;
        arr[4].envT2Ms = 102.000f; arr[4].envDb2 = 3.000f; arr[4].envT3Ms = 238.000f;
        // ID 43 (Tomh-Ch3.wav): 73.06 -> 76.17
        arr[6].melEqDb = {0.000f, -1.300f, 0.000f, -3.100f, -0.900f, 0.000f, 11.100f, 11.100f, 6.700f, 5.800f};
        arr[6].tiltHz = 8999.97f; arr[6].tiltStartDb = 8.196f; arr[6].tiltTauMs = 70.35f; arr[6].envT0Ms = 12.792f;
        arr[6].envDb0 = -5.186f; arr[6].envT1Ms = 56.283f; arr[6].envDb1 = 8.500f; arr[6].envT2Ms = 146.337f;
        arr[6].envDb2 = 8.500f; arr[6].envT3Ms = 295.488f;
        // ID 45 (Toml-Ch3.wav): 72.96 -> 74.06
        arr[8].melEqDb = {0.000f, -0.900f, 3.100f, -2.200f, 0.900f, 0.000f, 8.000f, 10.200f, 8.000f, 8.000f};
        // ID 46 (HH_cl-Ch3.wav): 75.90 -> 79.29
        arr[9].melEqDb = {4.537f, -2.844f, 5.033f, 0.999f, -1.572f, -4.714f, -5.162f, -2.648f, -5.584f, 10.090f};
        arr[9].tiltHz = 8999.97f; arr[9].tiltStartDb = -1.637f; arr[9].tiltTauMs = 35.27f; arr[9].envT0Ms = 0.000f;
        arr[9].envT1Ms = 28.217f; arr[9].envDb1 = -5.739f; arr[9].envT2Ms = 73.363f; arr[9].envDb2 = 0.878f;
        arr[9].envT3Ms = 148.137f;
        // ID 47 (HH_op-Ch3.wav): 68.14 -> 76.18
        arr[10].melEqDb = {-1.073f, -0.110f, 4.394f, 3.508f, 0.457f, 0.000f, -2.120f, 0.278f, -0.343f, 0.975f};
        arr[10].tiltHz = 8999.97f; arr[10].tiltStartDb = -11.975f; arr[10].tiltEndDb = -2.366f; arr[10].tiltTauMs = 223.38f;
        arr[10].envT0Ms = 11.885f; arr[10].envDb0 = -1.370f; arr[10].envT1Ms = 120.000f; arr[10].envDb1 = 5.686f;
        arr[10].envT2Ms = 380.000f; arr[10].envDb2 = 8.500f; arr[10].envT3Ms = 845.556f;
        // ID 48 (Crashch3.wav): 63.67 -> 64.89
        arr[11].melEqDb = {-0.900f, -0.900f, 0.000f, 3.100f, 3.100f, 0.000f, 0.000f, -2.200f, 0.000f, -0.900f};
        // ID 50 (Ride1ch3.wav): 62.00 -> 72.02
        arr[13].melEqDb = {3.382f, -1.575f, 3.228f, 13.000f, 1.634f, -7.585f, -4.990f, 4.807f, 2.960f, -12.977f};
        arr[13].tiltHz = 1970.69f; arr[13].tiltStartDb = -5.049f; arr[13].tiltEndDb = 2.149f; arr[13].tiltTauMs = 180.00f;
        arr[13].envT0Ms = 0.000f; arr[13].envT1Ms = 120.000f; arr[13].envDb1 = 0.000f; arr[13].envT2Ms = 380.000f;
        arr[13].envDb2 = 8.500f; arr[13].envT3Ms = 1039.325f;
        // ID 51 (Ride2ch3.wav): 65.77 -> 75.27
        arr[14].melEqDb = {8.249f, -1.961f, 13.500f, 12.287f, 6.855f, -10.153f, -5.526f, -2.622f, 2.971f, -4.533f};
        arr[14].postHpfHz = 260.00f; arr[14].tiltHz = 8999.97f; arr[14].tiltStartDb = -11.859f; arr[14].tiltEndDb = -13.088f;
        arr[14].tiltTauMs = 194.72f; arr[14].envT0Ms = 10.695f; arr[14].envDb0 = 3.000f; arr[14].envT1Ms = 117.967f;
        arr[14].envDb1 = -3.353f; arr[14].envT2Ms = 306.713f; arr[14].envDb2 = 8.500f; arr[14].envT3Ms = 619.325f;
        // ID 54 (Cowb-Ch3.wav): 64.28 -> 65.38
        arr[17].melEqDb = {7.100f, 6.200f, 4.000f, 0.000f, 0.000f, 0.000f, 0.000f, -0.900f, 0.900f, 0.000f};
        // ID 55 (Shakech3.wav): 72.97 -> 81.20
        arr[18].melEqDb = {11.360f, 3.497f, -8.518f, -5.545f, -4.487f, 1.776f, -2.695f, -7.294f, -5.548f, -2.756f};
        arr[18].postHpfHz = 380.00f;
        // ID 57 (Conglch3.wav): 79.34 -> 84.09
        arr[20].melEqDb = {0.000f, 0.000f, -1.300f, -0.900f, -0.900f, 0.000f, -0.900f, 3.100f, 3.100f, -2.200f};
        arr[20].tiltHz = 1250.00f; arr[20].tiltStartDb = 6.434f; arr[20].tiltEndDb = 11.904f; arr[20].tiltTauMs = 53.03f;
        arr[20].envT0Ms = 4.312f; arr[20].envDb0 = -1.398f; arr[20].envT1Ms = 51.525f; arr[20].envDb1 = 1.712f;
        arr[20].envT2Ms = 133.965f; arr[20].envDb2 = 4.424f; arr[20].envT3Ms = 270.506f;
        // === OPTION-C-STAGE3-END ===




        // === BRONZE-CYMBALS-8-BEGIN ===
        // Bronze-plate ring-mod + 4-stage all-pass dispersion calibration (R100)
        // ID 48 (Crashch3.wav): bronze-plate 48k=62.90 96k=63.76 flat=0.516
        arr[11].melEqDb = {-3.300f, -3.300f, -1.700f, -1.200f, -2.000f, 0.000f, -2.000f, 2.000f, 0.000f, -2.000f};
        arr[11].attackMs = 2.500f; arr[11].decayMs = 1512.950f; arr[11].noiseDecayMs = 1904.898f; arr[11].fastDecayMix = 0.000f;
        arr[11].epromGateMs = 1232.408f; arr[11].cymbalRingMix = 0.764f; arr[11].cymbalPlateMix = 0.845f; arr[11].modalMix = 0.779f;
        arr[11].harmonicMix = 1.172f; arr[11].noiseMix = 1.752f; arr[11].fmIndex = 1.377f; arr[11].fmDecayMs = 868.685f;
        arr[11].metallicPulse = 0.438f; arr[11].damping = 0.214f; arr[11].transientLevel = 0.411f; arr[11].electronics.filterCutoffHz = 11193.350f;
        arr[11].postHpfHz = 132.745f; arr[11].eq1Db = 0.000f; arr[11].eq2Db = 10.000f; arr[11].eqHighDb = 0.000f;
        arr[11].tiltHz = 4262.097f; arr[11].tiltStartDb = 2.588f; arr[11].tiltEndDb = 8.280f; arr[11].tiltTauMs = 150.808f;
        arr[11].envT0Ms = 0.000f; arr[11].envDb0 = 0.000f; arr[11].envT1Ms = 120.000f; arr[11].envDb1 = -7.927f;
        arr[11].envT2Ms = 380.000f; arr[11].envDb2 = -3.944f; arr[11].envT3Ms = 1100.000f; arr[11].envDb3 = -0.501f;
        // ID 50 (Ride1ch3.wav): bronze-plate 48k=70.69 96k=69.56 flat=0.522
        arr[13].cymbalRingMix = 0.100f; arr[13].cymbalPlateMix = 0.000f; arr[13].postHpfHz = 490.000f;
        // ID 51 (Ride2ch3.wav): bronze-plate 48k=63.78 96k=63.25 flat=0.385
        arr[14].melEqDb = {9.300f, 9.300f, 8.500f, -2.800f, -0.800f, -2.000f, 0.000f, 2.800f, 8.300f, -2.800f};
        arr[14].attackMs = 0.550f; arr[14].decayMs = 766.611f; arr[14].noiseDecayMs = 843.361f; arr[14].fastDecayMix = 0.000f;
        arr[14].epromGateMs = 459.318f; arr[14].cymbalRingMix = 0.972f; arr[14].cymbalPlateMix = 0.755f; arr[14].modalMix = 0.804f;
        arr[14].harmonicMix = 0.222f; arr[14].noiseMix = 0.787f; arr[14].fmIndex = 2.131f; arr[14].fmDecayMs = 597.596f;
        arr[14].metallicPulse = 0.532f; arr[14].damping = 0.322f; arr[14].transientLevel = 1.369f; arr[14].electronics.filterCutoffHz = 7257.177f;
        arr[14].postHpfHz = 425.750f; arr[14].eq1Db = 0.000f; arr[14].eq2Db = 0.000f; arr[14].eqHighDb = 0.000f;
        arr[14].tiltStartDb = 4.800f; arr[14].tiltEndDb = 0.000f; arr[14].envT0Ms = 0.000f; arr[14].envDb0 = 0.000f;
        arr[14].envT1Ms = 70.780f; arr[14].envT2Ms = 224.137f; arr[14].envT3Ms = 519.053f;
        // === BRONZE-CYMBALS-8-END ===


        // Per-voice calibration against local reference measurements.
        arr[0].decayMs = 176.900f;
        arr[0].noiseDecayMs = 30.500f;
        arr[0].pitchFastTauMs = 2.736f;
        arr[3].envDb3 = 11.000f;
        arr[4].pitchFastTauMs = 1.872f;
        arr[6].decayMs = 369.599f;
        arr[6].noiseDecayMs = 70.272f;
        arr[8].baseFreqHz = 215.820f;
        arr[8].envDb0 = -3.000f;
        arr[10].envDb3 = 5.000f;
        arr[10].attackMs = 0.186f;
        arr[14].envDb3 = 5.000f;
        arr[17].envDb1 = -4.000f;
        arr[17].attackMs = 0.380f;
        arr[18].decayMs = 190.320f;
        arr[18].noiseDecayMs = 190.320f;

        // Factory reference pass (sample-free synthesis parameters).
        // R-100 BD 1 (Tight)
        arr[0].attackMs = 2.400f;
        arr[0].baseFreqHz = 59.248f;
        arr[0].envDb2 = -8.000f;

        // R-100 BD 2 (Gated Cavern)
        arr[1].attackMs = 3.000f;
        arr[1].baseFreqHz = 53.950f;
        arr[1].decayMs = 464.000f;
        arr[1].envDb1 = -4.000f;
        arr[1].envDb2 = 8.000f;
        arr[1].envDb3 = 11.000f;
        arr[1].envT1Ms = 33.000f;
        arr[1].envT2Ms = 111.000f;
        arr[1].envT3Ms = 264.000f;
        arr[1].noiseDecayMs = 152.000f;
        arr[1].pitchFastSt = 4.000f;
        arr[1].reverbDecayMs = 1309.500f;
        arr[1].reverbGateMs = 339.500f;
        arr[1].reverbMix = 2.100f;

        // R-100 BD 3 (Heavy)
        arr[2].baseFreqHz = 66.337f;
        arr[2].noiseDecayMs = 45.000f;
        arr[2].pitchFastSt = 0.000f;
        arr[2].melEqDb = {-8.000f, -8.000f, -8.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f};

        // R-100 SD 1 (Crack)
        arr[3].attackMs = 9.000f;
        arr[3].baseFreqHz = 125.700f;
        arr[3].decayMs = 385.000f;
        arr[3].epromGateMs = 340.000f;
        arr[3].pitchFastSt = 3.000f;
        arr[3].reverbDecayMs = 918.000f;
        arr[3].reverbGateMs = 238.000f;
        arr[3].reverbMix = 0.400f;

        // R-100 SD 2 (Gated Cavern)
        arr[4].attackMs = 1.000f;
        arr[4].baseFreqHz = 176.350f;
        arr[4].decayMs = 672.000f;
        arr[4].envDb3 = 11.000f;
        arr[4].epromGateMs = 505.000f;
        arr[4].pitchFastSt = 4.000f;
        arr[4].reverbDecayMs = 1363.500f;
        arr[4].reverbGateMs = 353.500f;
        arr[4].reverbMix = 0.850f;

        // R-100 SD 3 (Punch)
        arr[5].decayMs = 253.500f;
        arr[5].envDb1 = -8.000f;
        arr[5].electronics.filterCutoffHz = 7546.000f;
        arr[5].noiseDecayMs = 228.150f;
        arr[5].melEqDb = {0.000f, 0.000f, 0.000f, 8.000f, 8.000f, 8.000f, 0.000f, 0.000f, 0.000f, 0.000f};

        // R-100 High Tom
        arr[6].baseFreqHz = 216.989f;

        // R-100 Mid Tom
        arr[7].baseFreqHz = 114.244f;
        arr[7].pitchFastSt = 2.200f;
        arr[7].melEqDb = {0.000f, -5.500f, 0.000f, 8.000f, 8.000f, 8.000f, 8.000f, 8.000f, 8.000f, 8.000f};

        // R-100 Low Tom
        arr[8].decayMs = 714.000f;
        arr[8].noiseDecayMs = 57.600f;

        // R-100 Closed HH
        arr[9].postHpfHz = 165.000f;

        // R-100 Open HH
        arr[10].noiseMidHz = 7904.000f;
        arr[10].postHpfHz = 850.000f;

        // R-100 Crash 2
        arr[12].envDb3 = -8.000f;
        arr[12].eq2Db = -10.000f;
        arr[12].modalMix = 0.462f;

        // R-100 Ride 1
        arr[13].noiseDecayMs = 1226.176f;

        // R-100 Handclap
        arr[16].electronics.filterCutoffHz = 9200.000f;
        arr[16].noiseHighGain = 0.270f;
        arr[16].melEqDb = {0.000f, 0.000f, 0.000f, 8.000f, 5.500f, 8.000f, 0.000f, 0.000f, 0.000f, 0.000f};

        // R-100 Cowbell
        arr[17].baseFreqHz = 424.022f;
        arr[17].decayMs = 210.900f;
        arr[17].fmFeedback = 0.030f;
        arr[17].fmIndex = 4.200f;
        arr[17].fmRatio = 2.400f;
        arr[17].noiseDecayMs = 203.500f;

        // R-100 Shaker
        arr[18].noiseMidGain = 0.325f;
        arr[18].noiseMidHz = 11856.000f;

        // R-100 Agogo
        arr[19].baseFreqHz = 1320.255f;
        arr[19].fmFeedback = 0.040f;
        arr[19].fmRatio = 2.120f;
        arr[19].pitchFastSt = 0.000f;

        // R-100 Conga
        arr[20].baseFreqHz = 240.108f;
        arr[20].modalMix = 0.355f;
        arr[20].pitchFastSt = 9.000f;

        // R-100 Tambourine
        arr[21].decayMs = 245.590f;
        arr[21].envDb1 = -8.000f;
        arr[21].melEqDb = {0.000f, 0.000f, 0.000f, -8.000f, -8.000f, -8.000f, 8.000f, 8.000f, 8.000f, 8.000f};

        // R-100 Timbale
        arr[22].baseFreqHz = 353.521f;
        arr[22].decayMs = 453.250f;
        arr[22].envDb1 = -8.000f;
        arr[22].envDb2 = 3.000f;
        arr[22].envDb3 = 11.000f;
        arr[22].envT1Ms = 34.000f;
        arr[22].envT2Ms = 102.000f;
        arr[22].envT3Ms = 238.000f;
        arr[22].eq1Db = -10.000f;
        arr[22].modalMix = 1.880f;
        arr[22].noiseDecayMs = 44.400f;

        // R-100 Claves
        arr[23].baseFreqHz = 2129.600f;
        arr[23].decayMs = 88.800f;
        arr[23].envDb2 = 8.000f;
        arr[23].noiseDecayMs = 14.800f;
        arr[23].noiseHighHz = 12584.000f;
        arr[23].melEqDb = {0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 5.500f, 0.000f, 0.000f, 0.000f, 0.000f};

        // Local reference tuning at 48 and 96 kHz, checked with a held-out render seed.
        // BD 1
        arr[0].decayMs = 208.7420f;
        arr[0].noiseDecayMs = 35.9900f;
        arr[0].epromGateMs = 132.9636f;
        arr[0].noiseMix = 0.3835f;
        arr[0].eqHighDb = -10.8830f;
        arr[0].envDb3 = -3.0000f;
        arr[0].baseFreqHz = 47.0000f;

        // BD 2
        arr[1].decayMs = 400.0f;
        arr[1].epromGateMs = 415.0f;
        arr[1].pitchFastSt = 2.0f; arr[1].pitchFastTauMs = 6.0f;
        arr[1].reverbGateMs = 415.0f; arr[1].reverbMix = 1.8f;
        arr[1].noiseMix = 0.0952f;
        arr[1].tiltStartDb = -3.0000f;
        arr[1].envDb2 = 11.0000f;
        arr[1].envDb3 = 8.0000f;

        // SD 1
        arr[3].decayMs = 269.5000f;
        arr[3].noiseDecayMs = 217.0000f;
        arr[3].epromGateMs = 238.0000f;
        arr[3].envT1Ms = 23.1000f;
        arr[3].envT2Ms = 77.7000f;
        arr[3].envT3Ms = 184.8000f;
        arr[3].envDb2 = 11.0000f;
        arr[3].envDb3 = 8.0000f;
        arr[3].baseFreqHz = 140.7840f;
        arr[3].reverbMix = 0.0000f;

        // SD 2
        arr[4].decayMs = 290.0f;
        arr[4].noiseDecayMs = 250.0f;
        arr[4].epromGateMs = 255.0f;
        arr[4].envT1Ms = 30.0f;
        arr[4].envT2Ms = 120.0f;
        arr[4].envT3Ms = 285.0f;
        arr[4].noiseMix = 0.8f;
        arr[4].noiseLowHz = 545.0f; arr[4].noiseLowGain = 0.85f;
        arr[4].noiseMidGain = 1.4f; arr[4].noiseHighGain = 0.7f;
        arr[4].harmonicMix = 0.58f;
        arr[4].modes[1].freqRatio = 1.55f; arr[4].modes[1].amplitude = 0.65f;
        arr[4].reverbGateMs = 255.0f; arr[4].reverbMix = 0.25f;
        arr[4].eqHighDb = 8.2040f;
        arr[4].tiltStartDb = 4.9180f;
        arr[4].envDb1 = 0.0f;
        arr[4].envDb2 = 6.0000f;
        arr[4].envDb3 = 9.0f;
        arr[4].baseFreqHz = 176.3f;
        arr[4].attackMs = 1.8000f;

        // High Tom
        arr[6].noiseMix = 0.1038f;
        arr[6].transientLevel = 0.7761f;
        arr[6].eqHighDb = 6.2820f;
        arr[6].tiltStartDb = 5.1960f;
        arr[6].envDb2 = 11.5000f;
        arr[6].envDb3 = 3.0000f;
        arr[6].baseFreqHz = 161.0000f;

        // Low Tom
        arr[8].decayMs = 599.7600f;
        arr[8].noiseDecayMs = 48.3840f;
        arr[8].epromGateMs = 262.0288f;
        arr[8].noiseMix = 0.3086f;
        arr[8].eqHighDb = 4.9010f;
        arr[8].tiltStartDb = -3.0000f;
        arr[8].envDb2 = 3.0000f;

        // Closed Hi-Hat
        arr[9].epromGateMs = 97.8750f;
        arr[9].envT1Ms = 23.7023f;
        arr[9].envT2Ms = 61.6249f;
        arr[9].envT3Ms = 124.4351f;
        arr[9].noiseMix = 0.4518f;
        arr[9].electronics.filterCutoffHz = 7888.4344f;
        arr[9].eqHighDb = 7.1000f;
        arr[9].tiltStartDb = -4.6370f;
        arr[9].noiseMidGain = 2.0000f;
        arr[9].noiseHighGain = 0.8000f;

        // Open Hi-Hat
        arr[10].attackMs = 3.0f; arr[10].decayMs = 840.0f; arr[10].noiseDecayMs = 940.0f;
        arr[10].envT1Ms = 100.8000f;
        arr[10].envT2Ms = 319.2000f;
        arr[10].envT3Ms = 710.2670f;
        arr[10].noiseMix = 0.8033f;
        arr[10].electronics.filterCutoffHz = 7902.2649f;
        arr[10].eqHighDb = -6.2630f;
        arr[10].envDb2 = 11.5000f;
        arr[10].epromGateMs = 690.0f;
        arr[10].postHpfHz = 160.0000f;

        // Crash 1
        arr[11].noiseMix = 1.0162f;
        arr[11].electronics.filterCutoffHz = 8506.9460f;
        arr[11].harmonicMix = 1.5822f;
        arr[11].eqHighDb = -3.0000f;
        arr[11].noiseMidGain = 0.5000f;
        arr[11].noiseHighGain = 1.2500f;

        // Ride 1
        arr[13].noiseDecayMs = 1029.9878f;
        arr[13].epromGateMs = 932.0329f;
        arr[13].envT1Ms = 100.8000f;
        arr[13].envT2Ms = 319.2000f;
        arr[13].envT3Ms = 873.0330f;
        arr[13].noiseMix = 0.1612f;
        arr[13].cymbalRingMix = 0.0500f;
        arr[13].eqHighDb = 14.8410f;
        arr[13].tiltStartDb = -2.0490f;
        arr[13].postHpfHz = 0.0000f;

        // Ride 2
        arr[14].electronics.filterCutoffHz = 6386.3158f;
        arr[14].cymbalPlateMix = 0.8456f;
        arr[14].harmonicMix = 0.2997f;
        arr[14].tiltStartDb = 1.8000f;
        arr[14].postHpfHz = 160.0000f;

        // China Cymbal: short, bright wash with a lower struck mode.
        arr[15].attackMs = 1.2f; arr[15].decayMs = 725.0f; arr[15].noiseDecayMs = 620.0f;
        arr[15].epromGateMs = 550.0f; arr[15].envDb1 = -3.0f;
        arr[15].cymbalPlateMix = 0.8f; arr[15].cymbalRingMix = 0.44f;
        arr[15].harmonicMix = 0.3f; arr[15].noiseMix = 1.45f; arr[15].noiseMidHz = 5800.0f;
        arr[15].modes[1].freqRatio = 0.308f; arr[15].modes[1].amplitude = 0.9f;
        arr[15].electronics.filterCutoffHz = 13500.0f; arr[15].postHpfHz = 280.0f;
        arr[15].eqHighDb = 8.0f; arr[15].melEqDb[5] = 2.0f; arr[15].melEqDb[6] = 2.0f;

        // Cowbell
        arr[17].decayMs = 248.8620f;
        arr[17].noiseDecayMs = 240.1300f;
        arr[17].epromGateMs = 137.7449f;
        arr[17].eqHighDb = -0.6370f;
        arr[17].tiltStartDb = -3.0000f;
        arr[17].envDb3 = -3.0000f;
        arr[17].baseFreqHz = 451.0000f;
        arr[17].attackMs = 0.8500f;

        // Shaker
        arr[18].decayMs = 159.8688f;
        arr[18].noiseDecayMs = 159.8688f;
        arr[18].noiseMix = 0.3144f;
        arr[18].eqHighDb = -1.2550f;
        arr[18].envDb3 = 3.0000f;
        arr[18].epromGateMs = 148.5210f;
        arr[18].electronics.filterCutoffHz = 10000.0000f;
        arr[18].noiseMidGain = 2.0000f;
        arr[18].noiseHighGain = 0.8000f;

        // Conga
        arr[20].noiseMix = 0.1328f;
        arr[20].tiltStartDb = 3.4340f;
        arr[20].envDb2 = 1.4240f;
        arr[20].baseFreqHz = 182.0000f;
        arr[20].attackMs = 1.8000f;

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::r100
