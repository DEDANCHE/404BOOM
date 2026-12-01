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
            // Calibrated to DMX_Tom_001/004/006: pure resonant 175/113/83 Hz, ~6 st drop, long sustain 680-1280 ms
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 6.2f; p.pitchFastTauMs = 5.5f;
            p.pitchSlowSt = 2.2f; p.pitchSlowTauMs = 65.0f;
            p.attackMs = 0.60f; p.decayMs = decayMs; p.releaseMs = 45.0f;
            p.outputGain = 0.96f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.42f, 0.08f, 0.45f, 0.5f};
            p.modes[2] = {1.72f, 0.08f, 0.36f, 1.2f};
            p.modes[3] = {2.02f, 0.09f, 0.30f, 2.0f};
            p.modes[4] = {2.36f, 0.05f, 0.22f, 0.8f};
            p.damping = 0.50f; p.modalMix = 0.96f; p.harmonicMix = 0.72f;
            p.bodyCoupling = 0.10f; p.shellFreqRatio = 1.72f; p.shellDecayMult = 0.42f;
            p.transientLevel = 0.36f; p.transientDecayMs = 2.6f; p.transientCutoffHz = 2200.0f;
            p.noiseLowHz = 650.0f; p.noiseMidHz = 1800.0f; p.noiseHighHz = 4200.0f;
            p.noiseDecayMs = 16.0f; p.noiseMix = 0.04f;
            p.electronics = ElectronicsConfig::forDmx(clockHz, cutoffHz, 0.55f);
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

        // 6..8: Toms High / Mid / Low
        arr[6] = makeTom(6, "DMX Tom High", 175.0f, 23800.0f, 4800.0f,  680.0f);
        arr[7] = makeTom(7, "DMX Tom Mid",  113.0f, 20800.0f, 3800.0f,  980.0f);
        arr[8] = makeTom(8, "DMX Tom Low",   83.0f, 18200.0f, 3000.0f, 1280.0f);

        // 9..11: Hi-Hat Closed / Closed Acc / Open
        arr[9]  = makeHat(9,  "DMX HH Closed",     185.0f, 0.45f, 0.86f);
        arr[10] = makeHat(10, "DMX HH Closed Acc", 190.0f, 0.85f, 0.96f);
        arr[11] = makeHat(11, "DMX HH Open",       155.0f, 0.60f, 0.92f);

        // 12..14: Ride Soft / Ride Loud / Crash
        auto makeCymbal = [](int id, const char* name, float baseHz, float decayMs,
                             float noiseMix, float fmMix, float accent, float gain,
                             bool isCrash) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::DMX; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            // Calibrated to DMX_Ride_A1_V1/V2 (~4.36 kHz Cent, 1.12 s) & DMX_Crash_A1 (~4.90 kHz Cent, 2.1 s)
            p.baseFreqHz = baseHz;
            p.attackMs = isCrash ? 1.8f : 0.35f; p.decayMs = decayMs; p.releaseMs = 75.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            if (isCrash) {
                p.modes[0] = {1.000f, 1.00f, 1.00f, 0.0f};
                p.modes[1] = {1.270f, 0.64f, 0.90f, 0.7f};
                p.modes[2] = {1.289f, 0.62f, 0.86f, 1.4f};
                p.modes[3] = {1.652f, 0.68f, 0.78f, 2.2f};
                p.modes[4] = {1.690f, 0.72f, 0.72f, 0.5f};
                p.modes[5] = {2.140f, 0.50f, 0.60f, 1.9f};
            } else {
                p.modes[0] = {1.000f, 0.45f, 1.00f, 0.0f};
                p.modes[1] = {1.136f, 0.38f, 0.92f, 0.7f};
                p.modes[2] = {1.190f, 0.42f, 0.86f, 1.4f};
                p.modes[3] = {1.252f, 1.00f, 0.82f, 2.2f};
                p.modes[4] = {1.569f, 0.48f, 0.70f, 0.5f};
                p.modes[5] = {1.616f, 0.74f, 0.64f, 1.9f};
            }
            p.damping = 0.16f; p.modalMix = 0.68f; p.harmonicMix = 0.55f;
            p.fmRatio = 1.616f; p.fmIndex = 2.0f; p.fmFeedback = 0.24f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = fmMix;
            p.metallicPulse = 0.38f;
            p.transientLevel = 0.62f; p.transientDecayMs = 2.0f; p.transientCutoffHz = 7200.0f;
            p.noiseLowHz = 3600.0f; p.noiseLowGain = 0.55f;
            p.noiseMidHz = 5600.0f; p.noiseMidGain = 1.00f;
            p.noiseHighHz = 10400.0f; p.noiseHighGain = 1.35f;
            p.noiseDecayMs = decayMs * 0.94f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forDmx(30500.0f, 13600.0f, accent);
            return p;
        };
        arr[12] = makeCymbal(12, "DMX Ride Soft", 2829.0f, 1480.0f, 0.66f, 0.44f, 0.25f, 0.86f, false);
        arr[13] = makeCymbal(13, "DMX Ride Loud", 2829.0f, 1520.0f, 0.72f, 0.50f, 0.82f, 0.96f, false);
        arr[14] = makeCymbal(14, "DMX Crash",     2767.0f, 1680.0f, 0.92f, 0.58f, 0.78f, 0.96f, true);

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

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::dmx
