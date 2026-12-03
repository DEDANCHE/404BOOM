#pragma once

#include "../../presets/PresetTypes.hpp"
#include <array>

namespace vde::machines::dmx {

using dsp::electronics::ElectronicsConfig;

/**
 * 21 Oberheim DMX (1981) Original Mode parametric presets (IDs 0..20).
 * 100% sample-free mathematical synthesis + dedicated AM6070 / CEM3320 / CEM3360 electronics.
 * Physical/spectral/envelope coefficients calibrated against real hardware DMX_Raw measurements
 * (strictly compact scalar parameters: 0 samples, 0 PCM tables, 0 waveform dumps).
 */
inline const std::array<DrumPreset, 21>& getPresets() noexcept {
    static const std::array<DrumPreset, 21> kPresets = []() {
        std::array<DrumPreset, 21> arr{};

        auto makeKick = [](int id, const char* name, float accent, float gain,
                           float decayMs, float trLevel, float trCutoffHz, float noiseMix, float cemCutoffHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::Kick;
            // Calibrated to DMX_BD_A_V1..V3: body ~45 Hz, strong 2nd mode ~70 Hz, 19 st pitch drop, T60 ~105 ms
            p.baseFreqHz = 45.0f;
            p.pitchFastSt = 19.0f; p.pitchFastTauMs = 4.2f;
            p.pitchSlowSt = 4.2f;  p.pitchSlowTauMs = 22.0f;
            p.attackMs = 0.85f; p.decayMs = decayMs; p.releaseMs = 22.0f;
            p.outputGain = gain;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.56f, 0.80f, 0.72f, 0.35f};
            p.modes[2] = {2.26f, 0.14f, 0.35f, 1.05f};
            p.modes[3] = {3.35f, 0.06f, 0.18f, 1.80f};
            p.damping = 0.48f; p.modalMix = 0.92f; p.harmonicMix = 0.78f;
            p.bodyCoupling = 0.14f; p.shellFreqRatio = 1.56f; p.shellDecayMult = 0.52f;
            p.transientLevel = trLevel; p.transientDecayMs = 4.6f; p.transientCutoffHz = trCutoffHz;
            p.noiseLowHz = 420.0f; p.noiseLowGain = 0.85f;
            p.noiseMidHz = 1850.0f; p.noiseMidGain = 1.10f;
            p.noiseHighHz = 4800.0f; p.noiseHighGain = 0.90f;
            p.noiseDecayMs = 26.0f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forDmx(20200.0f, cemCutoffHz, accent);
            return p;
        };

        auto makeSnare = [](int id, const char* name, float accent, float gain,
                            float decayMs, float trLevel, float noiseMix, float cemCutoffHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::Snare;
            // Calibrated to DMX_SD_A1_V1..V3: F0 = 164 Hz, modes 164/202/237/299/326 Hz, R85 ~4.85 kHz, Air -15.5 dB
            p.baseFreqHz = 164.0f;
            p.pitchFastSt = 8.5f; p.pitchFastTauMs = 2.6f;
            p.pitchSlowSt = 1.4f; p.pitchSlowTauMs = 18.0f;
            p.attackMs = 0.35f; p.decayMs = decayMs; p.releaseMs = 24.0f;
            p.outputGain = gain;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 0.85f, 0.0f};
            p.modes[1] = {1.23f, 0.24f, 0.56f, 0.6f};
            p.modes[2] = {1.45f, 0.26f, 0.44f, 1.4f};
            p.modes[3] = {1.82f, 0.22f, 0.34f, 2.1f};
            p.modes[4] = {1.99f, 0.24f, 0.28f, 0.9f};
            p.damping = 0.36f; p.modalMix = 0.72f; p.harmonicMix = 0.48f;
            p.bodyCoupling = 0.16f; p.shellFreqRatio = 1.45f; p.shellDecayMult = 0.55f;
            p.transientLevel = trLevel; p.transientDecayMs = 2.4f; p.transientCutoffHz = 5200.0f;
            p.noiseLowHz = 1150.0f; p.noiseLowQ = 1.1f; p.noiseLowGain = 0.62f;
            p.noiseMidHz = 3450.0f; p.noiseMidQ = 1.2f; p.noiseMidGain = 0.92f;
            p.noiseHighHz = 8600.0f; p.noiseHighQ = 0.75f; p.noiseHighGain = 0.95f;
            p.noiseDecayMs = decayMs * 0.95f; p.noiseMix = noiseMix;
            p.reverbMix = 0.05f; p.reverbDecayMs = 140.0f; p.reverbDampHz = 5200.0f;
            p.electronics = ElectronicsConfig::forDmx(26500.0f, cemCutoffHz, accent);
            return p;
        };

        auto makeTom = [](int id, const char* name, float freqHz, float clockHz, float cutoffHz, float decayMs) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::TomConga;
            // Calibrated to DMX_Tom_001/004/006: fat punchy 178/116/86 Hz, crisp 0.5 ms stick impact, rich acoustic shell
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 6.5f; p.pitchFastTauMs = 5.0f;
            p.pitchSlowSt = 2.0f; p.pitchSlowTauMs = 55.0f;
            p.attackMs = 0.50f; p.decayMs = decayMs; p.releaseMs = 45.0f;
            p.outputGain = 0.96f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.42f, 0.16f, 0.52f, 0.5f};
            p.modes[2] = {1.68f, 0.18f, 0.42f, 1.2f};
            p.modes[3] = {2.00f, 0.22f, 0.36f, 2.0f};
            p.modes[4] = {2.40f, 0.10f, 0.26f, 0.8f};
            p.damping = 0.34f; p.modalMix = 0.96f; p.harmonicMix = 0.78f;
            p.bodyCoupling = 0.14f; p.shellFreqRatio = 1.68f; p.shellDecayMult = 0.48f;
            p.transientLevel = 0.72f; p.transientDecayMs = 3.2f; p.transientCutoffHz = 3600.0f;
            p.noiseLowHz = 650.0f; p.noiseMidHz = 2100.0f; p.noiseHighHz = 4800.0f;
            p.noiseDecayMs = 14.0f; p.noiseMix = 0.14f;
            p.electronics = ElectronicsConfig::forDmx(clockHz, cutoffHz, 0.58f);
            return p;
        };

        auto makeHat = [](int id, const char* name, float decayMs, float accent, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::HiHat;
            // Calibrated to DMX_HH_A1_closed/accent/open: Cent ~7.85 kHz, R85 ~12.3 kHz, Air -4.8 dB, modes 3.4-9.4 kHz
            p.baseFreqHz = 3429.0f;
            p.attackMs = 0.35f; p.decayMs = decayMs; p.releaseMs = 22.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            p.modes[0] = {1.000f, 0.80f, 0.85f, 0.1f};
            p.modes[1] = {1.200f, 0.55f, 0.80f, 0.8f};
            p.modes[2] = {1.410f, 0.65f, 0.76f, 1.6f};
            p.modes[3] = {1.506f, 1.00f, 0.74f, 2.3f};
            p.modes[4] = {1.850f, 0.78f, 0.64f, 0.4f};
            p.modes[5] = {2.733f, 0.56f, 0.52f, 1.9f};
            p.damping = 0.18f; p.modalMix = 0.56f; p.harmonicMix = 0.62f;
            p.fmRatio = 1.506f; p.fmIndex = 2.4f; p.fmFeedback = 0.28f; p.fmDecayMs = decayMs * 0.85f; p.fmMix = 0.52f;
            p.metallicPulse = 0.55f;
            p.transientLevel = 0.52f; p.transientDecayMs = 1.6f; p.transientCutoffHz = 12200.0f;
            p.noiseLowHz = 5600.0f; p.noiseLowQ = 1.6f; p.noiseLowGain = 0.15f;
            p.noiseMidHz = 9200.0f; p.noiseMidQ = 1.0f; p.noiseMidGain = 1.15f;
            p.noiseHighHz = 12200.0f; p.noiseHighQ = 0.65f; p.noiseHighGain = 1.95f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.96f;
            p.electronics = ElectronicsConfig::forDmx(32000.0f, 15800.0f, accent);
            return p;
        };

        // 0..2: Kick Soft / Med / Accent
        arr[0] = makeKick(0, "DMX Kick Soft",   0.18f, 0.92f, 104.0f, 0.62f, 2200.0f, 0.24f, 5200.0f);
        arr[1] = makeKick(1, "DMX Kick Med",    0.52f, 1.00f, 110.0f, 0.72f, 2500.0f, 0.28f, 5800.0f);
        arr[2] = makeKick(2, "DMX Kick Accent", 0.90f, 1.06f, 116.0f, 0.82f, 2850.0f, 0.34f, 6400.0f);

        // 3..5: Snare Soft / Med / Accent
        arr[3] = makeSnare(3, "DMX Snare Soft",   0.18f, 0.90f, 142.0f, 0.74f, 0.82f, 10400.0f);
        arr[4] = makeSnare(4, "DMX Snare Med",    0.52f, 1.00f, 150.0f, 0.86f, 0.88f, 11000.0f);
        arr[5] = makeSnare(5, "DMX Snare Accent", 0.90f, 1.08f, 158.0f, 0.98f, 0.94f, 11600.0f);

        // 6..8: Toms High / Mid / Low (exact DMX_Tom_001/004/006 fundamentals 178 / 116 / 86 Hz)
        arr[6] = makeTom(6, "DMX Tom High", 178.0f, 23800.0f, 5600.0f,  580.0f);
        arr[7] = makeTom(7, "DMX Tom Mid",  116.0f, 20800.0f, 4800.0f,  860.0f);
        arr[8] = makeTom(8, "DMX Tom Low",   86.0f, 18200.0f, 4000.0f, 1180.0f);

        // 9..11: Hi-Hat Closed / Closed Acc / Open (Open uses full wide-open 150 ms DMX A1 EPROM sustain)
        arr[9]  = makeHat(9,  "DMX HH Closed",     185.0f, 0.45f, 0.86f);
        arr[10] = makeHat(10, "DMX HH Closed Acc", 190.0f, 0.85f, 0.96f);
        arr[11] = makeHat(11, "DMX HH Open",       460.0f, 0.72f, 0.94f);
        arr[11].attackMs = 0.70f;
        arr[11].noiseDecayMs = 440.0f;
        arr[11].epromGateMs = 148.0f;

        // 12..14: Ride Soft / Ride Loud / Crash (authentic bronze bell ping 3542/4573 Hz + crisp Crash)
        auto makeCymbal = [](int id, const char* name, float baseHz, float decayMs,
                             float noiseMix, float fmMix, float accent, float gain,
                             bool isCrash) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = isCrash ? 2.4f : 0.55f; p.decayMs = decayMs; p.releaseMs = 80.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            if (isCrash) {
                // DMX_Crash_A1 measured bronze modes: 2770, 3513, 4212, 4673, 5558, 6059 Hz
                p.modes[0] = {1.000f, 0.92f, 1.00f, 0.0f};
                p.modes[1] = {1.268f, 0.78f, 0.92f, 0.7f};
                p.modes[2] = {1.521f, 0.68f, 0.86f, 1.4f};
                p.modes[3] = {1.687f, 1.00f, 0.82f, 2.2f};
                p.modes[4] = {2.006f, 0.64f, 0.72f, 0.5f};
                p.modes[5] = {2.187f, 0.58f, 0.64f, 1.9f};
            } else {
                // DMX_Ride_A1 measured bronze ping modes: 2829, 3214, 3542(+0dB), 4573(-3dB), 5774, 7450 Hz
                p.modes[0] = {1.000f, 0.42f, 1.00f, 0.0f};
                p.modes[1] = {1.136f, 0.36f, 0.94f, 0.7f};
                p.modes[2] = {1.252f, 1.00f, 0.96f, 1.4f};
                p.modes[3] = {1.616f, 0.82f, 0.90f, 2.2f};
                p.modes[4] = {2.041f, 0.40f, 0.74f, 0.5f};
                p.modes[5] = {2.633f, 0.28f, 0.62f, 1.9f};
            }
            p.damping = 0.14f;
            p.modalMix = isCrash ? 1.25f : 1.45f;
            p.harmonicMix = isCrash ? 0.72f : 0.78f;
            p.fmRatio = isCrash ? 1.687f : 1.616f; p.fmIndex = 1.75f; p.fmFeedback = 0.20f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = fmMix;
            p.metallicPulse = 0.34f;
            p.transientLevel = isCrash ? 0.68f : 0.82f; p.transientDecayMs = 2.0f; p.transientCutoffHz = 7600.0f;
            p.noiseLowHz = 3500.0f; p.noiseLowGain = 0.48f;
            p.noiseMidHz = 5600.0f; p.noiseMidGain = 0.92f;
            p.noiseHighHz = 10800.0f; p.noiseHighGain = 1.25f;
            p.noiseDecayMs = decayMs * 0.94f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forDmx(30500.0f, 13600.0f, accent);
            return p;
        };
        arr[12] = makeCymbal(12, "DMX Ride Soft", 2829.0f, 1520.0f, 0.36f, 0.44f, 0.28f, 0.88f, false);
        arr[13] = makeCymbal(13, "DMX Ride Loud", 2829.0f, 1580.0f, 0.40f, 0.50f, 0.82f, 0.96f, false);
        arr[14] = makeCymbal(14, "DMX Crash",     2770.0f, 1850.0f, 0.56f, 0.54f, 0.78f, 0.96f, true);

        // 15..16: Shaker / Shaker Acc (calibrated to DMX_Shaker_A1_V1/V2: Cent ~7.95 kHz, Atk ~20 ms, T60 ~85 ms)
        auto makeShaker = [](int id, const char* name, float accent, float decayMs, float gain) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 7273.0f;
            p.attackMs = 19.0f; p.decayMs = decayMs; p.releaseMs = 16.0f;
            p.outputGain = gain;
            p.modalCount = 4;
            p.modes[0] = {1.000f, 0.76f, 0.65f, 0.0f};
            p.modes[1] = {1.122f, 0.78f, 0.60f, 1.1f};
            p.modes[2] = {1.152f, 1.00f, 0.56f, 2.2f};
            p.modes[3] = {1.209f, 0.82f, 0.50f, 0.6f};
            p.damping = 0.20f; p.modalMix = 0.44f;
            p.collisionProb = 0.075f; p.collisionDecayMs = decayMs * 0.85f;
            p.noiseLowHz = 6800.0f; p.noiseLowGain = 0.0f;
            p.noiseMidHz = 8800.0f; p.noiseMidGain = 1.35f;
            p.noiseHighHz = 11800.0f; p.noiseHighGain = 1.55f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.95f;
            p.electronics = ElectronicsConfig::forDmx(32000.0f, 15200.0f, accent);
            return p;
        };
        arr[15] = makeShaker(15, "DMX Shaker",     0.42f,  95.0f, 0.84f);
        arr[16] = makeShaker(16, "DMX Shaker Acc", 0.85f,  95.0f, 0.96f);

        // 17: DMX Handclap (calibrated to DMX_Clap_A1: Cent 2080 Hz, R85 2950 Hz, T60 134 ms, Atk ~4 ms)
        {
            DrumPreset p{};
            p.id = 17; p.name = "DMX Handclap";
            p.machine = MachineId::DMX; p.family = VoiceFamily::Clap;
            p.baseFreqHz = 1620.0f;
            p.attackMs = 0.2f; p.decayMs = 155.0f; p.releaseMs = 24.0f;
            p.outputGain = 0.98f;
            p.clapCount = 4;
            p.clapOffsetsMs = {0.0f, 4.8f, 10.2f, 15.8f, 0.0f};
            p.clapGains     = {1.00f, 0.88f, 0.84f, 0.78f, 0.0f};
            p.clapBurstDecayMs = 12.0f; p.clapTailDecayMs = 140.0f;
            p.noiseLowHz = 1280.0f; p.noiseLowQ = 1.4f; p.noiseLowGain = 0.82f;
            p.noiseMidHz = 2350.0f; p.noiseMidQ = 1.2f; p.noiseMidGain = 1.15f;
            p.noiseHighHz = 4800.0f; p.noiseHighQ = 0.85f; p.noiseHighGain = 0.78f;
            p.noiseDecayMs = 145.0f; p.noiseMix = 1.00f;
            p.reverbMix = 0.24f; p.reverbDecayMs = 200.0f; p.reverbDampHz = 4200.0f;
            p.electronics = ElectronicsConfig::forDmx(23500.0f, 8400.0f, 0.65f);
            arr[17] = p;
        }

        // 18: DMX Rimshot (calibrated to DMX_Rim_A1: Cent ~3.17 kHz, R85 5.12 kHz, T60 136 ms, L-9.8/M-4.5/H-2.9)
        {
            DrumPreset p{};
            p.id = 18; p.name = "DMX Rimshot";
            p.machine = MachineId::DMX; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 1028.0f;
            p.pitchFastSt = 4.5f; p.pitchFastTauMs = 1.8f;
            p.attackMs = 0.08f; p.decayMs = 142.0f; p.releaseMs = 20.0f;
            p.outputGain = 0.98f;
            p.modalCount = 5;
            p.modes[0] = {1.000f, 0.55f, 0.82f, 0.0f};
            p.modes[1] = {1.938f, 0.78f, 0.74f, 0.7f};
            p.modes[2] = {2.950f, 0.92f, 0.66f, 1.5f};
            p.modes[3] = {4.150f, 0.86f, 0.56f, 2.1f};
            p.modes[4] = {5.250f, 0.68f, 0.44f, 0.9f};
            p.damping = 0.18f; p.modalMix = 0.78f;
            p.waveguideFeedback = 0.91f; p.waveguideDampHz = 8200.0f;
            p.transientLevel = 0.98f; p.transientDecayMs = 2.2f; p.transientCutoffHz = 8400.0f;
            p.noiseLowHz = 175.0f; p.noiseLowQ = 1.2f; p.noiseLowGain = 1.55f;
            p.noiseMidHz = 2650.0f; p.noiseMidQ = 1.0f; p.noiseMidGain = 1.05f;
            p.noiseHighHz = 5200.0f; p.noiseHighQ = 0.75f; p.noiseHighGain = 1.75f;
            p.noiseDecayMs = 105.0f; p.noiseMix = 0.88f;
            p.electronics = ElectronicsConfig::forDmx(28000.0f, 12200.0f, 0.72f);
            arr[18] = p;
        }

        // 19: DMX Tambourine (calibrated to DMX_Tamb_A1_V1: Cent ~8.38 kHz, R85 11.6 kHz, T60 115 ms, Air -3.8 dB)
        {
            DrumPreset p{};
            p.id = 19; p.name = "DMX Tambourine";
            p.machine = MachineId::DMX; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 5200.0f;
            p.attackMs = 0.35f; p.decayMs = 122.0f; p.releaseMs = 20.0f;
            p.outputGain = 0.92f;
            p.modalCount = 6;
            p.modes[0] = {1.000f, 0.88f, 0.90f, 0.0f};
            p.modes[1] = {1.120f, 0.72f, 0.84f, 0.8f};
            p.modes[2] = {1.340f, 0.82f, 0.78f, 1.6f};
            p.modes[3] = {1.620f, 0.88f, 0.72f, 2.3f};
            p.modes[4] = {1.960f, 0.78f, 0.62f, 0.4f};
            p.modes[5] = {2.160f, 0.72f, 0.56f, 1.9f};
            p.damping = 0.14f; p.modalMix = 0.72f;
            p.collisionProb = 0.095f; p.collisionDecayMs = 110.0f;
            p.noiseLowHz = 6200.0f; p.noiseLowGain = 0.0f;
            p.noiseMidHz = 8800.0f; p.noiseMidGain = 1.15f;
            p.noiseHighHz = 11800.0f; p.noiseHighGain = 1.90f;
            p.noiseDecayMs = 120.0f; p.noiseMix = 0.84f;
            p.electronics = ElectronicsConfig::forDmx(32000.0f, 15600.0f, 0.62f);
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


        // Automated scalar calibration (dual-slope, EPROM gate, 3-band body EQ) for DMX
        // ID 0 (DMX_BD_A_V1.wav): 73.99 -> 76.27
        arr[0].fastDecayMs = 79.980f; arr[0].fastDecayMix = 0.234f; arr[0].epromGateMs = 127.898f; arr[0].transientLevel = 0.803f;
        arr[0].noiseMix = 0.721f; arr[0].eq1Hz = 899.979f; arr[0].eq1Db = 2.489f; arr[0].eq2Hz = 5199.986f;
        arr[0].eq2Db = -0.939f; arr[0].eqHighDb = -7.862f;
        // ID 1 (DMX_BD_A_V2.wav): 73.72 -> 74.13
        arr[1].fastDecayMs = 79.980f; arr[1].fastDecayMix = 0.497f; arr[1].epromGateMs = 124.430f; arr[1].transientLevel = 1.786f;
        arr[1].noiseMix = 0.286f; arr[1].eq1Hz = 899.979f; arr[1].eq1Db = 0.272f; arr[1].eq2Hz = 5199.986f;
        arr[1].eq2Db = -0.003f; arr[1].eqHighDb = -0.329f;
        // ID 2 (DMX_BD_A_V3.wav): 74.55 -> 75.51
        arr[2].fastDecayMs = 74.144f; arr[2].fastDecayMix = 0.168f; arr[2].epromGateMs = 126.957f; arr[2].transientLevel = 1.673f;
        arr[2].noiseMix = 0.679f; arr[2].eq1Hz = 566.684f; arr[2].eq1Db = -5.566f; arr[2].eq2Hz = 2913.727f;
        arr[2].eq2Db = -9.831f; arr[2].eqHighDb = -3.960f;
        // ID 3 (DMX_SD_A1_V1.wav): 69.78 -> 75.83
        arr[3].fastDecayMs = 89.977f; arr[3].fastDecayMix = 0.000f; arr[3].noiseMix = 0.671f; arr[3].noiseDecayMs = 449.986f;
        arr[3].transientLevel = 1.153f; arr[3].eq1Hz = 2599.976f; arr[3].eq1Db = -4.365f; arr[3].eq2Hz = 8499.985f;
        arr[3].eq2Db = -0.275f; arr[3].eqHighDb = 0.000f;
        // ID 4 (DMX_SD_A1_V2.wav): 77.30 -> 80.82
        arr[4].fastDecayMs = 89.977f; arr[4].fastDecayMix = 0.000f; arr[4].noiseMix = 0.636f; arr[4].noiseDecayMs = 449.986f;
        arr[4].transientLevel = 0.797f; arr[4].eq1Hz = 2599.976f; arr[4].eq1Db = -3.941f; arr[4].eq2Hz = 8499.985f;
        arr[4].eq2Db = -0.335f; arr[4].eqHighDb = 0.000f;
        // ID 5 (DMX_SD_A1_V3.wav): 80.88 -> 82.89
        arr[5].fastDecayMs = 89.977f; arr[5].fastDecayMix = 0.000f; arr[5].noiseMix = 0.616f; arr[5].noiseDecayMs = 449.986f;
        arr[5].transientLevel = 0.638f; arr[5].eq1Hz = 2599.976f; arr[5].eq1Db = -4.018f; arr[5].eq2Hz = 8499.985f;
        arr[5].eq2Db = -0.307f; arr[5].eqHighDb = 0.000f;
        // ID 10 (DMX_HH_A1_accent.wav): 63.65 -> 66.92
        arr[10].fastDecayMs = 41.914f; arr[10].fastDecayMix = 0.730f; arr[10].epromGateMs = 159.655f; arr[10].noiseMix = 1.585f;
        arr[10].electronics.filterCutoffHz = 15290.303f; arr[10].eq1Hz = 3323.441f; arr[10].eq1Db = -2.172f; arr[10].eq2Hz = 6840.207f;
        arr[10].eq2Db = -9.986f; arr[10].eqHighDb = 4.113f;
        // ID 15 (DMX_Shaker_A1_V1.wav): 51.63 -> 59.66
        arr[15].attackMs = 26.467f; arr[15].fastDecayMs = 9.952f; arr[15].fastDecayMix = 0.730f; arr[15].epromGateMs = 108.436f;
        arr[15].noiseMix = 0.416f; arr[15].eq1Hz = 4213.770f; arr[15].eq1Db = 6.663f; arr[15].eq2Hz = 6186.738f;
        arr[15].eq2Db = 4.364f; arr[15].eqHighDb = -7.494f;
        // ID 16 (DMX_Shaker_A1_V2.wav): 51.52 -> 62.54
        arr[16].attackMs = 30.981f; arr[16].fastDecayMs = 113.662f; arr[16].fastDecayMix = 0.735f; arr[16].epromGateMs = 117.540f;
        arr[16].noiseMix = 1.403f; arr[16].eq1Hz = 5741.234f; arr[16].eq1Db = 6.214f; arr[16].eq2Hz = 10986.805f;
        arr[16].eq2Db = 8.587f; arr[16].eqHighDb = -8.151f;
        // ID 17 (DMX_Clap_A1.wav): 64.14 -> 69.70
        for (size_t c = 0; c < arr[17].clapCount && c < 5u; ++c) arr[17].clapOffsetsMs[c] *= 0.733f; arr[17].clapBurstDecayMs = 25.264f; arr[17].clapTailDecayMs = 256.098f; arr[17].reverbMix = 0.447f;
        arr[17].electronics.filterCutoffHz = 9203.790f; arr[17].eq1Hz = 1529.711f; arr[17].eq1Db = 5.299f; arr[17].eq2Hz = 1433.755f;
        arr[17].eq2Db = -9.621f; arr[17].eqHighDb = -7.400f;
        // ID 18 (DMX_Rim_A1.wav): 62.35 -> 76.68
        arr[18].fastDecayMs = 109.984f; arr[18].fastDecayMix = 0.000f; arr[18].epromGateMs = 162.062f; arr[18].noiseMix = 0.156f;
        arr[18].transientLevel = 0.619f; arr[18].eq1Hz = 550.000f; arr[18].eq1Db = 0.000f; arr[18].eq2Hz = 3200.000f;
        arr[18].eq2Db = 0.000f; arr[18].eqHighDb = 0.000f;
        // ID 19 (DMX_Tamb_A1_V1.wav): 60.66 -> 63.23
        arr[19].attackMs = 5.686f; arr[19].fastDecayMs = 106.866f; arr[19].fastDecayMix = 0.353f; arr[19].epromGateMs = 122.591f;
        arr[19].noiseMix = 0.270f; arr[19].eq1Hz = 4059.288f; arr[19].eq1Db = -4.458f; arr[19].eq2Hz = 9286.152f;
        arr[19].eq2Db = 6.288f; arr[19].eqHighDb = 6.365f;


        // Stage-2 timbre/attack refinement on weak presets (DMX — shakers/tamb only; toms/cymbals/OHH use physical fidelity calibration)
        // ID 15 stage-2: 57.00 -> 60.07
        arr[15].attackMs = 28.319f; arr[15].decayMs = 75.271f; arr[15].noiseDecayMs = 111.893f; arr[15].damping = 0.215f;
        arr[15].eq1Db = -1.015f; arr[15].eq2Db = 9.122f; arr[15].eqHighDb = 2.911f;
        // ID 16 stage-2: 63.62 -> 64.56
        arr[16].attackMs = 30.174f; arr[16].decayMs = 93.831f; arr[16].noiseDecayMs = 113.501f; arr[16].damping = 0.328f;
        arr[16].eq1Db = 9.354f; arr[16].eq2Db = 9.816f; arr[16].eqHighDb = -3.649f;
        // ID 19 stage-2: 62.10 -> 63.71
        arr[19].attackMs = 3.231f; arr[19].damping = 0.171f; arr[19].modes[1].freqRatio = 1.348f; arr[19].modes[2].freqRatio = 1.227f;
        arr[19].eq1Db = -0.097f; arr[19].eq2Db = 5.379f; arr[19].eqHighDb = 8.975f;


        // === OPTION-C-STAGE3-BEGIN ===
        // Option C Stage-3 MelFormantEq + DynamicSpectralTilt + PiecewiseLogContour (DMX)
        // ID 0 (DMX_BD_A_V1.wav): 76.27 -> 78.99
        arr[0].melEqDb = {2.200f, 0.000f, 2.200f, -3.100f, 3.100f, 2.200f, 2.200f, 0.000f, 3.100f, -2.200f};
        arr[0].tiltHz = 8999.97f; arr[0].tiltStartDb = 11.927f; arr[0].tiltEndDb = 2.577f; arr[0].tiltTauMs = 33.55f;
        arr[0].envT0Ms = 21.390f; arr[0].envT1Ms = 24.263f; arr[0].envDb1 = 8.500f; arr[0].envT2Ms = 63.084f;
        arr[0].envDb2 = 8.500f; arr[0].envT3Ms = 127.381f;
        // ID 1 (DMX_BD_A_V2.wav): 74.14 -> 80.00
        arr[1].melEqDb = {0.000f, 0.000f, 0.000f, 0.000f, 0.900f, 0.000f, -3.100f, 0.000f, 3.100f, 3.100f};
        arr[1].tiltHz = 553.72f; arr[1].tiltStartDb = 3.488f; arr[1].tiltEndDb = 6.833f; arr[1].tiltTauMs = 29.08f;
        arr[1].envT0Ms = 4.603f; arr[1].envDb0 = -0.652f; arr[1].envT1Ms = 23.265f; arr[1].envDb1 = 8.061f;
        arr[1].envT2Ms = 60.490f; arr[1].envDb2 = 8.500f; arr[1].envT3Ms = 122.143f;
        // ID 2 (DMX_BD_A_V3.wav): 75.51 -> 78.73
        arr[2].melEqDb = {0.000f, -0.900f, 0.000f, 0.000f, 0.900f, 0.000f, 0.000f, -3.100f, 3.100f, 3.100f};
        arr[2].tiltHz = 482.66f; arr[2].tiltStartDb = 4.040f; arr[2].tiltEndDb = 4.641f; arr[2].tiltTauMs = 33.55f;
        arr[2].envT0Ms = 10.695f; arr[2].envDb0 = -1.078f; arr[2].envT1Ms = 23.737f; arr[2].envDb1 = 6.533f;
        arr[2].envT2Ms = 61.716f; arr[2].envDb2 = 7.396f; arr[2].envT3Ms = 124.619f;
        // ID 3 (DMX_SD_A1_V1.wav): 75.83 -> 80.39
        arr[3].melEqDb = {3.100f, 0.000f, 0.000f, 3.100f, 0.900f, 0.000f, 0.000f, 0.000f, 0.000f, 3.100f};
        arr[3].tiltHz = 8999.97f; arr[3].tiltStartDb = -7.660f; arr[3].tiltTauMs = 50.33f; arr[3].envT0Ms = 3.872f;
        arr[3].envDb0 = -0.307f; arr[3].envT1Ms = 38.857f; arr[3].envDb1 = 6.402f; arr[3].envT2Ms = 101.029f;
        arr[3].envDb2 = 8.500f; arr[3].envT3Ms = 204.000f;
        // ID 4 (DMX_SD_A1_V2.wav): 80.82 -> 84.02
        arr[4].melEqDb = {0.900f, 0.000f, 0.000f, 0.900f, 0.000f, -2.200f, 0.000f, 0.000f, 0.000f, 0.900f};
        arr[4].tiltHz = 8999.97f; arr[4].tiltStartDb = -7.771f; arr[4].tiltEndDb = 0.083f; arr[4].tiltTauMs = 48.27f;
        arr[4].envT0Ms = 2.106f; arr[4].envT1Ms = 38.268f; arr[4].envDb1 = 3.369f; arr[4].envT2Ms = 99.496f;
        arr[4].envDb2 = 8.393f; arr[4].envT3Ms = 200.905f;
        // ID 5 (DMX_SD_A1_V3.wav): 82.89 -> 84.68
        arr[5].melEqDb = {0.000f, 0.000f, 0.000f, 0.000f, 2.200f, -2.200f, 0.000f, 0.000f, 0.000f, 0.000f};
        arr[5].tiltHz = 8999.97f; arr[5].tiltStartDb = -9.659f; arr[5].tiltTauMs = 47.87f; arr[5].envT0Ms = 3.537f;
        arr[5].envT1Ms = 38.295f; arr[5].envDb1 = 1.632f; arr[5].envT2Ms = 99.566f; arr[5].envDb2 = 6.691f;
        arr[5].envT3Ms = 201.048f;
        // ID 9 (DMX_HH_A1_closed.wav): 71.82 -> 81.13
        arr[9].melEqDb = {12.599f, 2.892f, -4.014f, 3.737f, -3.791f, -0.800f, -1.391f, 0.898f, -1.105f, 1.137f};
        arr[9].postHpfHz = 380.00f; arr[9].tiltHz = 6981.64f; arr[9].tiltStartDb = -1.649f; arr[9].tiltEndDb = -0.252f;
        arr[9].tiltTauMs = 52.11f; arr[9].envT0Ms = 0.000f; arr[9].envT1Ms = 41.687f; arr[9].envDb1 = 0.236f;
        arr[9].envT2Ms = 108.386f; arr[9].envDb2 = 3.176f; arr[9].envT3Ms = 218.857f;
        // ID 10 (DMX_HH_A1_accent.wav): 66.92 -> 76.50
        arr[10].melEqDb = {1.300f, 2.200f, 2.200f, -1.300f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, -2.750f};
        arr[10].postHpfHz = 520.00f; arr[10].tiltHz = 8999.97f; arr[10].tiltStartDb = -2.616f; arr[10].tiltEndDb = 5.412f;
        arr[10].tiltTauMs = 231.37f; arr[10].envT0Ms = 6.252f; arr[10].envDb0 = -12.069f; arr[10].envT1Ms = 37.488f;
        arr[10].envDb1 = 2.881f; arr[10].envT2Ms = 97.468f; arr[10].envDb2 = 4.332f; arr[10].envT3Ms = 196.809f;
        // ID 15 (DMX_Shaker_A1_V1.wav): 59.12 -> 67.12
        arr[15].melEqDb = {-1.300f, -1.300f, 0.900f, -3.100f, -2.200f, 0.000f, -0.900f, 2.200f, 1.300f, 0.000f};
        arr[15].postHpfHz = 260.00f; arr[15].tiltHz = 3800.00f; arr[15].tiltStartDb = 0.822f; arr[15].tiltEndDb = 1.280f;
        arr[15].tiltTauMs = 20.33f;
        // ID 16 (DMX_Shaker_A1_V2.wav): 61.12 -> 69.29
        arr[16].melEqDb = {3.100f, 3.100f, 0.000f, -3.100f, -2.200f, 0.000f, 0.900f, 0.000f, 0.000f, 0.000f};
        arr[16].postHpfHz = 380.00f; arr[16].tiltHz = 8999.97f; arr[16].tiltStartDb = -1.648f; arr[16].tiltEndDb = 0.891f;
        arr[16].tiltTauMs = 20.31f; arr[16].envT0Ms = 20.136f; arr[16].envDb0 = -0.699f; arr[16].envT1Ms = 26.136f;
        arr[16].envDb1 = 0.471f; arr[16].envT2Ms = 42.237f; arr[16].envDb2 = 0.901f; arr[16].envT3Ms = 85.286f;
        arr[16].envDb3 = 8.500f;
        // ID 17 (DMX_Clap_A1.wav): 69.59 -> 70.81
        arr[17].melEqDb = {0.220f, 1.083f, -1.220f, 1.480f, 0.531f, -0.631f, -0.138f, -2.038f, -2.486f, 5.383f};
        arr[17].tiltHz = 2400.00f; arr[17].tiltStartDb = 0.410f; arr[17].tiltEndDb = 0.861f; arr[17].tiltTauMs = 33.42f;
        // ID 18 (DMX_Rim_A1.wav): 76.67 -> 80.29
        arr[18].melEqDb = {6.600f, 6.600f, 6.600f, 0.900f, 0.000f, 0.000f, 2.200f, 0.000f, 0.000f, 2.200f};
        arr[18].tiltHz = 8523.55f; arr[18].tiltStartDb = -6.827f; arr[18].tiltEndDb = 2.765f; arr[18].tiltTauMs = 33.88f;
        arr[18].envT0Ms = 0.000f; arr[18].envT1Ms = 27.102f; arr[18].envDb1 = -1.411f; arr[18].envT2Ms = 70.465f;
        arr[18].envDb2 = 7.231f; arr[18].envT3Ms = 142.286f;
        // ID 19 (DMX_Tamb_A1_V1.wav): 62.90 -> 74.12
        arr[19].melEqDb = {5.100f, -3.308f, -12.238f, -14.000f, -13.481f, -12.408f, -0.492f, 9.998f, -3.021f, 6.161f};
        arr[19].postHpfHz = 260.00f; arr[19].tiltHz = 8999.97f; arr[19].tiltStartDb = -1.092f; arr[19].tiltTauMs = 28.65f;
        arr[19].envT0Ms = 0.000f; arr[19].envT1Ms = 22.921f; arr[19].envDb1 = -5.000f; arr[19].envT2Ms = 59.594f;
        arr[19].envDb2 = 8.500f; arr[19].envT3Ms = 120.333f;
        // === OPTION-C-STAGE3-END ===


        // === FIDELITY-12-BEGIN ===
        // Fidelity-locked physical Toms, Cymbals & OHH (DMX)
        // ID 6 (DMX_Tom_001.wav): fidelity-locked 48k=74.73 96k=72.99 E2ms=-3.9dB flat=0.230
        arr[6].melEqDb = {-0.700f, 0.000f, -1.800f, 9.800f, 6.600f, 8.000f, -6.200f, 0.000f, 0.700f, 2.500f};
        arr[6].attackMs = 0.500f; arr[6].decayMs = 828.141f; arr[6].epromGateMs = 685.487f; arr[6].transientLevel = 0.592f;
        arr[6].noiseMix = 0.208f; arr[6].damping = 0.602f; arr[6].electronics.filterCutoffHz = 4854.709f; arr[6].envT0Ms = 0.000f;
        arr[6].envT1Ms = 114.335f; arr[6].envDb1 = 2.619f; arr[6].envT2Ms = 304.892f; arr[6].envDb2 = 3.500f;
        arr[6].envT3Ms = 603.433f;
        // ID 7 (DMX_Tom_004.wav): fidelity-locked 48k=70.55 96k=68.80 E2ms=-3.5dB flat=0.234
        arr[7].melEqDb = {-1.800f, -1.800f, 1.800f, 0.000f, -0.700f, -1.800f, -1.800f, 1.100f, 0.700f, 2.500f};
        arr[7].attackMs = 0.500f; arr[7].decayMs = 1204.315f; arr[7].epromGateMs = 729.128f; arr[7].transientLevel = 1.133f;
        arr[7].noiseMix = 0.457f; arr[7].damping = 0.168f; arr[7].electronics.filterCutoffHz = 3269.771f; arr[7].envT0Ms = 0.000f;
        arr[7].envT1Ms = 120.000f; arr[7].envDb1 = 1.963f; arr[7].envT2Ms = 340.000f; arr[7].envDb2 = 3.500f;
        arr[7].envT3Ms = 924.537f;
        // ID 8 (DMX_Tom_006.wav): fidelity-locked 48k=64.34 96k=62.05 E2ms=-5.3dB flat=0.191
        arr[8].melEqDb = {0.000f, 0.700f, 2.500f, 2.500f, 2.500f, 0.000f, -2.500f, -2.500f, -2.500f, -2.500f};
        arr[8].attackMs = 0.500f; arr[8].decayMs = 1385.316f; arr[8].epromGateMs = 1281.197f; arr[8].transientLevel = 1.415f;
        arr[8].noiseMix = 0.457f; arr[8].damping = 0.212f; arr[8].electronics.filterCutoffHz = 2522.666f; arr[8].envT0Ms = 0.000f;
        arr[8].envT1Ms = 120.000f; arr[8].envDb1 = 2.000f; arr[8].envT2Ms = 340.000f; arr[8].envDb2 = 3.500f;
        arr[8].envT3Ms = 950.000f;
        // ID 11 (DMX_HH_A1_open.wav): fidelity-locked 48k=72.74 96k=61.98 E2ms=-7.7dB flat=0.816
        arr[11].melEqDb = {-2.500f, -2.500f, -2.500f, -2.500f, -2.500f, -1.800f, 0.000f, 0.000f, -1.800f, 0.000f};
        arr[11].attackMs = 0.700f; arr[11].decayMs = 743.414f; arr[11].noiseDecayMs = 803.777f; arr[11].fastDecayMix = 0.000f;
        arr[11].epromGateMs = 142.987f; arr[11].noiseMix = 0.970f; arr[11].modalMix = 0.332f; arr[11].harmonicMix = 0.407f;
        arr[11].fmIndex = 3.092f; arr[11].metallicPulse = 0.480f; arr[11].electronics.filterCutoffHz = 15500.000f; arr[11].postHpfHz = 380.000f;
        arr[11].envT0Ms = 0.000f;
        // ID 12 (DMX_Ride_A1_V1.wav): fidelity-locked 48k=63.78 96k=63.40 E2ms=-5.8dB flat=0.453
        arr[12].melEqDb = {0.700f, 2.500f, 2.500f, 2.500f, 2.500f, -1.800f, -2.500f, -2.500f, -2.500f, -0.700f};
        arr[12].attackMs = 0.550f; arr[12].decayMs = 1981.552f; arr[12].noiseDecayMs = 836.846f; arr[12].epromGateMs = 1650.339f;
        arr[12].transientLevel = 0.820f; arr[12].noiseMix = 0.368f; arr[12].modalMix = 1.466f; arr[12].harmonicMix = 0.792f;
        arr[12].damping = 0.130f; arr[12].fmIndex = 1.698f; arr[12].metallicPulse = 0.340f; arr[12].postHpfHz = 260.000f;
        arr[12].envT0Ms = 0.000f; arr[12].envT1Ms = 120.000f; arr[12].envDb1 = 1.000f; arr[12].envT2Ms = 420.000f;
        arr[12].envDb2 = 2.500f; arr[12].envT3Ms = 1150.000f; arr[12].envDb3 = 3.500f;
        // ID 13 (DMX_Ride_A1_V2.wav): fidelity-locked 48k=67.18 96k=65.46 E2ms=-4.7dB flat=0.562
        arr[13].melEqDb = {0.700f, 2.500f, 2.500f, 2.500f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, -2.500f};
        arr[13].attackMs = 0.550f; arr[13].decayMs = 2069.289f; arr[13].noiseDecayMs = 1950.113f; arr[13].epromGateMs = 1793.661f;
        arr[13].transientLevel = 0.820f; arr[13].noiseMix = 0.380f; arr[13].modalMix = 1.491f; arr[13].harmonicMix = 0.780f;
        arr[13].damping = 0.130f; arr[13].fmIndex = 1.700f; arr[13].metallicPulse = 0.340f; arr[13].postHpfHz = 260.000f;
        arr[13].envT0Ms = 0.000f; arr[13].envT1Ms = 120.000f; arr[13].envDb1 = 1.000f; arr[13].envT2Ms = 420.000f;
        arr[13].envDb2 = 2.500f; arr[13].envT3Ms = 1150.000f; arr[13].envDb3 = 3.500f;
        // ID 14 (DMX_Crash_A1.wav): fidelity-locked 48k=63.65 96k=58.64 E2ms=-6.8dB flat=0.681
        arr[14].melEqDb = {-0.700f, -2.500f, -1.800f, 0.700f, 0.700f, 0.000f, 0.000f, 0.000f, -0.700f, 1.800f};
        arr[14].attackMs = 2.600f; arr[14].decayMs = 1926.323f; arr[14].noiseDecayMs = 1950.043f; arr[14].epromGateMs = 1594.559f;
        arr[14].transientLevel = 0.700f; arr[14].noiseMix = 0.575f; arr[14].modalMix = 0.725f; arr[14].harmonicMix = 0.369f;
        arr[14].damping = 0.130f; arr[14].fmIndex = 2.648f; arr[14].metallicPulse = 0.340f; arr[14].postHpfHz = 260.000f;
        arr[14].envT0Ms = 0.000f; arr[14].envT1Ms = 120.000f; arr[14].envDb1 = 1.000f; arr[14].envT2Ms = 420.000f;
        arr[14].envDb2 = 3.000f; arr[14].envT3Ms = 1150.000f; arr[14].envDb3 = 4.500f;
        // === FIDELITY-12-END ===




        // === BRONZE-CYMBALS-8-BEGIN ===
        // Bronze-plate ring-mod + 4-stage all-pass dispersion calibration (DMX)
        // ID 12 (DMX_Ride_A1_V1.wav): bronze-plate 48k=76.00 96k=73.63 flat=0.579
        arr[12].melEqDb = {0.800f, 2.800f, 2.000f, -2.000f, -2.000f, -2.000f, 0.000f, 4.700f, 0.000f, 0.000f};
        arr[12].attackMs = 0.550f; arr[12].decayMs = 879.755f; arr[12].noiseDecayMs = 1074.817f; arr[12].fastDecayMix = 0.000f;
        arr[12].epromGateMs = 633.092f; arr[12].cymbalRingMix = 0.508f; arr[12].cymbalPlateMix = 0.703f; arr[12].modalMix = 0.674f;
        arr[12].harmonicMix = 1.001f; arr[12].noiseMix = 0.525f; arr[12].fmIndex = 2.415f; arr[12].fmDecayMs = 473.065f;
        arr[12].metallicPulse = 0.371f; arr[12].damping = 0.229f; arr[12].transientLevel = 1.273f; arr[12].electronics.filterCutoffHz = 15174.679f;
        arr[12].postHpfHz = 242.552f; arr[12].eq1Db = 0.000f; arr[12].eq2Db = 0.000f; arr[12].eqHighDb = 0.000f;
        arr[12].tiltStartDb = 0.000f; arr[12].tiltEndDb = 0.000f; arr[12].envT0Ms = 0.000f; arr[12].envDb0 = 0.000f;
        arr[12].envT1Ms = 140.000f; arr[12].envT2Ms = 440.000f; arr[12].envT3Ms = 1150.000f;
        // ID 13 (DMX_Ride_A1_V2.wav): bronze-plate 48k=71.09 96k=64.74 flat=0.434
        arr[13].melEqDb = {2.800f, 2.800f, 2.000f, 1.200f, 1.200f, 1.200f, 0.000f, -2.800f, 0.000f, 0.000f};
        arr[13].attackMs = 0.550f; arr[13].decayMs = 1064.453f; arr[13].noiseDecayMs = 1648.969f; arr[13].fastDecayMix = 0.000f;
        arr[13].epromGateMs = 1675.631f; arr[13].cymbalRingMix = 0.341f; arr[13].cymbalPlateMix = 0.434f; arr[13].modalMix = 1.235f;
        arr[13].harmonicMix = 1.297f; arr[13].noiseMix = 0.182f; arr[13].fmIndex = 1.990f; arr[13].fmDecayMs = 361.095f;
        arr[13].metallicPulse = 0.462f; arr[13].damping = 0.166f; arr[13].transientLevel = 0.918f; arr[13].electronics.filterCutoffHz = 14270.845f;
        arr[13].postHpfHz = 132.438f; arr[13].eq1Db = 0.000f; arr[13].eq2Db = -10.000f; arr[13].eqHighDb = 0.000f;
        arr[13].tiltStartDb = 8.000f; arr[13].tiltEndDb = 0.000f; arr[13].envT0Ms = 0.000f; arr[13].envDb0 = 0.000f;
        arr[13].envT1Ms = 140.000f; arr[13].envT2Ms = 440.000f; arr[13].envT3Ms = 1150.000f;
        // ID 14 (DMX_Crash_A1.wav): bronze-plate 48k=68.27 96k=61.38 flat=0.613
        arr[14].melEqDb = {2.800f, 2.800f, 2.800f, -0.800f, -2.000f, -2.000f, -2.000f, 0.000f, 2.500f, 2.500f};
        arr[14].attackMs = 2.500f; arr[14].decayMs = 1309.949f; arr[14].noiseDecayMs = 1730.204f; arr[14].fastDecayMix = 0.000f;
        arr[14].epromGateMs = 2341.636f; arr[14].cymbalRingMix = 0.967f; arr[14].cymbalPlateMix = 0.028f; arr[14].modalMix = 0.963f;
        arr[14].harmonicMix = 0.740f; arr[14].noiseMix = 0.682f; arr[14].fmIndex = 2.717f; arr[14].fmDecayMs = 479.752f;
        arr[14].metallicPulse = 0.171f; arr[14].damping = 0.114f; arr[14].transientLevel = 0.808f; arr[14].electronics.filterCutoffHz = 14167.218f;
        arr[14].postHpfHz = 337.072f; arr[14].eq1Db = 0.000f; arr[14].eq2Db = 0.000f; arr[14].eqHighDb = 0.000f;
        arr[14].tiltHz = 1418.688f; arr[14].tiltStartDb = -3.417f; arr[14].tiltEndDb = 1.306f; arr[14].tiltTauMs = 150.808f;
        arr[14].envT0Ms = 0.000f; arr[14].envDb0 = -5.500f; arr[14].envT1Ms = 120.000f; arr[14].envDb1 = -4.456f;
        arr[14].envT2Ms = 380.000f; arr[14].envDb2 = -3.254f; arr[14].envT3Ms = 1100.000f; arr[14].envDb3 = -5.389f;
        // === BRONZE-CYMBALS-8-END ===


        // Per-voice calibration against local reference measurements.
        arr[17].noiseMix = 1.280f;
        arr[17].decayMs = 195.300f;
        arr[18].modalMix = 0.546f;

        // Per-voice calibration against factory DMX and compatible DX EPROM references.
        // Accent variants share the body tuning and keep separate envelopes.
        constexpr float kickBodyHz = 54.5f;
        constexpr float snareBodyHz = 176.0f;

        // Kick Soft
        arr[0].attackMs = 16.566f; arr[0].decayMs = 177.008f; arr[0].noiseDecayMs = 44.252f;
        arr[0].noiseMix = 0.5408f; arr[0].envDb0 = 3.0f; arr[0].baseFreqHz = kickBodyHz;

        // Kick Med
        arr[1].attackMs = 5.126f; arr[1].decayMs = 203.5f; arr[1].noiseDecayMs = 48.1f;
        arr[1].pitchFastSt = 14.25f; arr[1].pitchFastTauMs = 3.15f; arr[1].eq1Db = 3.272f;
        arr[1].eq2Db = 2.997f; arr[1].baseFreqHz = kickBodyHz;

        // Kick Accent
        arr[2].decayMs = 171.912f; arr[2].noiseDecayMs = 38.532f; arr[2].baseFreqHz = kickBodyHz;
        arr[2].pitchFastSt = 14.25f; arr[2].pitchFastTauMs = 3.15f;
        arr[2].melEqDb = {-2.0f, -2.9f, -2.0f, 0.0f, 0.9f, 0.0f, 0.0f, -3.1f, 3.1f, 3.1f};

        // Snare Soft
        arr[3].decayMs = 213.0f; arr[3].baseFreqHz = snareBodyHz;

        // Snare Med
        arr[4].decayMs = 225.0f; arr[4].baseFreqHz = snareBodyHz;

        // Snare Accent
        arr[5].decayMs = 237.0f; arr[5].baseFreqHz = snareBodyHz;

        // Tom High
        arr[6].envDb3 = -8.0f; arr[6].decayMs = 745.3269f; arr[6].envT1Ms = 102.9015f;
        arr[6].envT2Ms = 274.4028f; arr[6].envT3Ms = 543.0897f; arr[6].pitchFastSt = 8.45f;
        arr[6].pitchFastTauMs = 6.5f; arr[6].electronics.filterCutoffHz = 5825.6508f;
        arr[6].harmonicMix = 0.468f;
        arr[6].melEqDb = {-4.7f, -4.0f, -5.8f, 9.8f, 6.6f, 8.0f, -4.2f, 2.0f, 2.7f, 2.5f};

        // Tom Mid
        arr[7].decayMs = 410.0f; arr[7].envT1Ms = 67.2f; arr[7].envT2Ms = 190.4f;
        arr[7].envT3Ms = 517.7407f; arr[7].baseFreqHz = 121.5f;
        arr[7].epromGateMs = 255.0f; arr[7].noiseDecayMs = 90.0f;
        arr[7].pitchFastSt = 6.0f; arr[7].pitchFastTauMs = 28.0f;
        arr[7].electronics.filterCutoffHz = 3923.7252f; arr[7].envDb2 = -7.5f; arr[7].modalMix = 0.576f;
        arr[7].harmonicMix = 0.468f;
        arr[7].melEqDb = {-5.8f, -5.8f, -2.2f, 0.0f, -0.7f, -1.8f, 2.2f, 5.1f, 4.7f, 2.5f};

        // Tom Low
        arr[8].decayMs = 470.0f; arr[8].envT1Ms = 50.0f; arr[8].envT2Ms = 170.0f; arr[8].envT3Ms = 290.0f;
        arr[8].electronics.filterCutoffHz = 4500.0f; arr[8].envDb2 = -2.0f;
        arr[8].baseFreqHz = 75.0f; arr[8].attackMs = 0.55f; arr[8].epromGateMs = 275.0f;
        arr[8].harmonicMix = 0.65f; arr[8].modalMix = 0.7f;
        arr[8].noiseDecayMs = 116.0f; arr[8].noiseMix = 0.4f; arr[8].transientLevel = 1.15f;
        arr[8].pitchFastSt = 2.2f; arr[8].pitchFastTauMs = 12.0f; arr[8].envDb1 = 3.0f;
        arr[8].melEqDb = {-4.0f, -3.3f, -1.5f, 2.5f, 2.5f, 0.0f, 1.5f, 1.5f, 1.5f, -2.5f};

        // HH Open
        arr[11].decayMs = 966.4382f; arr[11].noiseDecayMs = 1044.9101f; arr[11].epromGateMs = 170.1545f;
        arr[11].melEqDb = {-2.5f, -2.5f, -2.5f, -4.5f, -4.5f, -3.8f, 0.0f, 0.0f, -1.8f, 0.0f};

        // Ride Soft
        arr[12].decayMs = 1002.9207f; arr[12].noiseDecayMs = 1225.2914f; arr[12].epromGateMs = 721.7249f;
        arr[12].melEqDb = {0.8f, 2.8f, 2.0f, -2.0f, -2.0f, -6.0f, -4.0f, 4.7f, 2.5f, 2.5f};

        // Ride Loud
        arr[13].cymbalRingMix = 0.416f; arr[13].cymbalPlateMix = 0.5295f; arr[13].envDb2 = 6.5f;
        arr[13].envDb3 = 7.5f;
        arr[13].melEqDb = {2.8f, -3.2f, -4.0f, -4.8f, -4.8f, -2.8f, -4.0f, -2.8f, 0.0f, 0.0f};

        // Crash
        arr[14].cymbalRingMix = 0.5f; arr[14].cymbalPlateMix = 0.15f;
        arr[14].noiseMix = 1.25f; arr[14].electronics.filterCutoffHz = 13600.0f;

        // Shaker
        arr[15].decayMs = 90.3252f; arr[15].noiseDecayMs = 134.2716f; arr[15].noiseMix = 0.4992f;
        arr[15].envDb2 = 5.0f; arr[15].envDb3 = 5.0f;
        arr[15].melEqDb = {-5.3f, -5.3f, -3.1f, -7.1f, -6.2f, 0.0f, -0.9f, 0.2f, 1.3f, 0.0f};

        // Shaker Accent
        arr[16].attackMs = 36.0f; arr[16].decayMs = 99.0f; arr[16].noiseDecayMs = 104.0f;
        arr[16].fastDecayMix = 0.2f; arr[16].epromGateMs = 144.0f;
        arr[16].noiseMix = 0.82f; arr[16].modalMix = 0.32f;
        arr[16].collisionDecayMs = 100.0f; arr[16].collisionProb = 0.2f;

        // Cowbell
        arr[20].baseFreqHz = 1085.337f; arr[20].decayMs = 273.0f; arr[20].noiseDecayMs = 143.0f;
        arr[20].pitchFastSt = 0.0f; arr[20].modalMix = 0.975f; arr[20].fmIndex = 2.94f;
        arr[20].eq2Db = 14.0f;
        arr[20].melEqDb = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 4.0f, 4.0f, 0.0f, 0.0f};

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::dmx
