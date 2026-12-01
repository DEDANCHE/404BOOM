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
            p.electronics = ElectronicsConfig::forR100(32000.0f, cutoffHz, presenceDb, 0.70f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, cutoffHz, presenceDb, 0.72f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 9600.0f, 1.8f, 0.68f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, cutoffHz, 2.2f, 0.68f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, cutoffHz, presenceDb, 0.70f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 10400.0f, 2.6f, 0.72f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 8200.0f, 2.0f, 0.70f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 13400.0f, 2.0f, 0.65f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 11800.0f, 2.2f, 0.68f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 9400.0f, 1.6f, 0.66f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 12600.0f, 2.2f, 0.68f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 11800.0f, 2.5f, 0.70f);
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
            p.electronics = ElectronicsConfig::forR100(32000.0f, 12200.0f, 2.0f, 0.68f);
            arr[23] = p;
        }

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::r100
