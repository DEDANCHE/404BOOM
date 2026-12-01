#pragma once

#include "../../presets/PresetTypes.hpp"
#include <array>

namespace vde::machines::lm2 {

using dsp::electronics::ElectronicsConfig;

/**
 * 16 LinnDrum LM-2 (1982) Original Mode parametric presets (IDs 21..36).
 * Covers all 15 factory EPROM voices + separate Ride Cymbal.
 * Physical/spectral/envelope coefficients calibrated against real hardware LINNDRUM measurements
 * (strictly compact scalar parameters: 0 samples, 0 PCM tables, 0 waveform dumps).
 * Hardware-faithful electronics:
 * - Dynamic transient CV CEM3320 4-pole LPF on Bass, Toms, and Congas [DOCUMENTÉ]
 * - Clean 2-pole analog anti-imaging LPF on Snare, Sidestick, Hats, Cymbals, Perc [DOCUMENTÉ]
 * - Per-voice 28-35 kHz clocks + AMD AM6070 8-bit mu-255 DAC [DOCUMENTÉ]
 */
inline const std::array<DrumPreset, 16>& getPresets() noexcept {
    static const std::array<DrumPreset, 16> kPresets = []() {
        std::array<DrumPreset, 16> arr{};

        // 21: LM-2 Bass Drum (calibrated to BD Lindrum Orig: F0 = 46 Hz, 14 st drop, T60 ~139 ms, Cent 49 Hz)
        {
            DrumPreset p{};
            p.id = 21; p.name = "LM-2 Bass Drum";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Kick;
            p.baseFreqHz = 46.0f;
            p.pitchFastSt = 14.0f; p.pitchFastTauMs = 5.0f;
            p.pitchSlowSt = 3.2f;  p.pitchSlowTauMs = 28.0f;
            p.attackMs = 1.35f; p.decayMs = 136.0f; p.releaseMs = 24.0f;
            p.outputGain = 1.00f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.56f, 0.24f, 0.44f, 0.4f};
            p.modes[2] = {2.63f, 0.08f, 0.26f, 1.1f};
            p.modes[3] = {3.42f, 0.04f, 0.16f, 1.9f};
            p.damping = 0.46f; p.modalMix = 0.88f; p.harmonicMix = 0.72f;
            p.bodyCoupling = 0.12f; p.shellFreqRatio = 1.56f; p.shellDecayMult = 0.50f;
            p.transientLevel = 0.82f; p.transientDecayMs = 5.0f; p.transientCutoffHz = 3400.0f;
            p.noiseLowHz = 480.0f; p.noiseLowGain = 1.05f;
            p.noiseMidHz = 2200.0f; p.noiseMidGain = 1.25f;
            p.noiseHighHz = 5600.0f; p.noiseHighGain = 1.15f;
            p.noiseDecayMs = 28.0f; p.noiseMix = 0.42f;
            // [DOCUMENTÉ] Dynamic CEM3320 opens to 10.5 kHz on beater attack, closes to 1.25 kHz on tail
            p.electronics = ElectronicsConfig::forLm2(28200.0f, 1250.0f, true, 10500.0f, 145.0f, 0.62f);
            arr[0] = p;
        }

        // 22: LM-2 Snare Drum (calibrated to SD Lindrum Orig 17: F0 = 129 Hz, Cent 1228 Hz, R85 3.43 kHz, T60 ~240 ms)
        {
            DrumPreset p{};
            p.id = 22; p.name = "LM-2 Snare Drum";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Snare;
            p.baseFreqHz = 129.0f;
            p.pitchFastSt = 6.5f; p.pitchFastTauMs = 3.0f;
            p.pitchSlowSt = 1.4f; p.pitchSlowTauMs = 24.0f;
            p.attackMs = 0.45f; p.decayMs = 250.0f; p.releaseMs = 28.0f;
            p.outputGain = 1.00f;
            p.modalCount = 5;
            p.modes[0] = {1.00f, 1.00f, 0.88f, 0.0f};
            p.modes[1] = {1.50f, 0.18f, 0.50f, 0.5f};
            p.modes[2] = {2.17f, 0.14f, 0.36f, 1.3f};
            p.modes[3] = {2.82f, 0.10f, 0.26f, 2.0f};
            p.modes[4] = {3.52f, 0.08f, 0.20f, 0.8f};
            p.damping = 0.36f; p.modalMix = 0.84f; p.harmonicMix = 0.62f;
            p.bodyCoupling = 0.16f; p.shellFreqRatio = 1.50f; p.shellDecayMult = 0.60f;
            p.transientLevel = 0.72f; p.transientDecayMs = 2.6f; p.transientCutoffHz = 4200.0f;
            p.noiseLowHz = 1050.0f; p.noiseLowQ = 1.1f; p.noiseLowGain = 0.42f;
            p.noiseMidHz = 3250.0f; p.noiseMidQ = 1.3f; p.noiseMidGain = 0.86f;
            p.noiseHighHz = 7200.0f; p.noiseHighQ = 0.80f; p.noiseHighGain = 0.58f;
            p.noiseDecayMs = 235.0f; p.noiseMix = 0.66f;
            p.reverbMix = 0.06f; p.reverbDecayMs = 175.0f; p.reverbDampHz = 4800.0f;
            p.electronics = ElectronicsConfig::forLm2(31200.0f, 11400.0f, false, 11400.0f, 200.0f, 0.62f);
            arr[1] = p;
        }

        // 23: LM-2 Sidestick (calibrated to SS Lindrum Orig 11: F0 = 544 Hz, Cent 1286 Hz, R85 1938 Hz, T60 344 ms)
        {
            DrumPreset p{};
            p.id = 23; p.name = "LM-2 Sidestick";
            p.machine = MachineId::LM2; p.family = VoiceFamily::WoodRim;
            p.baseFreqHz = 544.0f;
            p.pitchFastSt = 3.5f; p.pitchFastTauMs = 1.6f;
            p.attackMs = 0.15f; p.decayMs = 310.0f; p.releaseMs = 28.0f;
            p.outputGain = 0.95f;
            p.modalCount = 5;
            p.modes[0] = {1.000f, 1.00f, 0.92f, 0.0f};
            p.modes[1] = {1.044f, 0.72f, 0.82f, 0.6f};
            p.modes[2] = {2.380f, 0.72f, 0.70f, 1.4f};
            p.modes[3] = {3.560f, 0.64f, 0.58f, 2.2f};
            p.modes[4] = {5.120f, 0.48f, 0.44f, 0.9f};
            p.damping = 0.20f; p.modalMix = 0.86f;
            p.waveguideFeedback = 0.92f; p.waveguideDampHz = 5600.0f;
            p.transientLevel = 0.92f; p.transientDecayMs = 2.4f; p.transientCutoffHz = 6200.0f;
            p.noiseLowHz = 180.0f; p.noiseLowQ = 1.2f; p.noiseLowGain = 1.35f;
            p.noiseMidHz = 1650.0f; p.noiseMidQ = 1.1f; p.noiseMidGain = 1.15f;
            p.noiseHighHz = 4400.0f; p.noiseHighQ = 0.8f; p.noiseHighGain = 1.25f;
            p.noiseDecayMs = 115.0f; p.noiseMix = 0.72f;
            p.electronics = ElectronicsConfig::forLm2(31200.0f, 11200.0f, false, 11200.0f, 200.0f, 0.60f);
            arr[2] = p;
        }

        // 24..25: LM-2 Closed / Open Hi-Hat (calibrated to CH Decay 06 & OH Orig: Cent 5.8 / 4.8 kHz)
        auto makeLm2Hat = [](int id, const char* name, float baseHz, float decayMs, float gain,
                             float noiseLowHz, float noiseLowGain, float noiseMidHz) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::HiHat;
            p.baseFreqHz = baseHz;
            p.attackMs = 0.45f; p.decayMs = decayMs; p.releaseMs = 30.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            p.modes[0] = {1.000f, 1.00f, 0.88f, 0.2f};
            p.modes[1] = {1.014f, 0.68f, 0.84f, 0.9f};
            p.modes[2] = {1.219f, 0.62f, 0.78f, 1.7f};
            p.modes[3] = {1.285f, 0.58f, 0.72f, 2.4f};
            p.modes[4] = {1.434f, 0.72f, 0.64f, 0.5f};
            p.modes[5] = {1.726f, 0.62f, 0.56f, 1.8f};
            p.damping = 0.22f; p.modalMix = 0.60f; p.harmonicMix = 0.62f;
            p.fmRatio = 1.434f; p.fmIndex = 2.2f; p.fmFeedback = 0.26f; p.fmDecayMs = decayMs * 0.85f; p.fmMix = 0.50f;
            p.metallicPulse = 0.48f;
            p.transientLevel = 0.52f; p.transientDecayMs = 1.8f; p.transientCutoffHz = 8600.0f;
            p.noiseLowHz = noiseLowHz; p.noiseLowGain = noiseLowGain;
            p.noiseMidHz = noiseMidHz; p.noiseMidGain = 1.02f;
            p.noiseHighHz = 10400.0f; p.noiseHighGain = 0.86f;
            p.noiseDecayMs = decayMs; p.noiseMix = 0.86f;
            p.electronics = ElectronicsConfig::forLm2(34500.0f, 12600.0f, false, 12600.0f, 200.0f, 0.58f);
            return p;
        };
        arr[3] = makeLm2Hat(24, "LM-2 Closed HH", 3564.0f,  172.0f, 0.86f, 4200.0f, 0.48f, 7400.0f);
        arr[4] = makeLm2Hat(25, "LM-2 Open HH",   2780.0f, 1080.0f, 0.92f, 1850.0f, 0.88f, 5400.0f);

        // 26..28: LM-2 High / Mid / Low Toms (calibrated to Tom Orig 22/18/09: 180/151/97 Hz, long sustain, dynamic CEM3320)
        auto makeLm2Tom = [](int id, const char* name, float freqHz, float clockHz,
                             float restCutHz, float peakCutHz, float decayMs) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 6.5f; p.pitchFastTauMs = 4.8f;
            p.pitchSlowSt = 2.4f; p.pitchSlowTauMs = 62.0f;
            p.attackMs = 0.55f; p.decayMs = decayMs; p.releaseMs = 45.0f;
            p.outputGain = 0.96f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.59f, 0.36f, 0.62f, 0.4f};
            p.modes[2] = {1.98f, 0.24f, 0.48f, 1.1f};
            p.modes[3] = {2.14f, 0.20f, 0.40f, 1.9f};
            p.modes[4] = {2.54f, 0.14f, 0.32f, 0.7f};
            p.modes[5] = {2.96f, 0.10f, 0.24f, 1.6f};
            p.damping = 0.36f; p.modalMix = 0.94f; p.harmonicMix = 0.66f;
            p.bodyCoupling = 0.14f; p.shellFreqRatio = 1.59f; p.shellDecayMult = 0.60f;
            p.transientLevel = 0.56f; p.transientDecayMs = 4.2f; p.transientCutoffHz = 3600.0f;
            p.noiseLowHz = 580.0f; p.noiseLowGain = 1.15f;
            p.noiseMidHz = 1850.0f; p.noiseMidGain = 0.90f;
            p.noiseHighHz = 4600.0f; p.noiseHighGain = 0.65f;
            p.noiseDecayMs = 42.0f; p.noiseMix = 0.16f;
            p.electronics = ElectronicsConfig::forLm2(clockHz, restCutHz, true, peakCutHz, decayMs * 0.85f, 0.58f);
            return p;
        };
        arr[5] = makeLm2Tom(26, "LM-2 High Tom", 180.0f, 31500.0f, 1800.0f, 11200.0f,  640.0f);
        arr[6] = makeLm2Tom(27, "LM-2 Mid Tom",  151.0f, 29800.0f, 1500.0f, 10400.0f,  840.0f);
        arr[7] = makeLm2Tom(28, "LM-2 Low Tom",   97.0f, 28400.0f, 1150.0f,  9600.0f, 1120.0f);

        // 29..30: LM-2 High / Low Conga (calibrated to Conga Orig 36 F#4 = 369 Hz & 24 F#3 = 186 Hz, pure wood tone)
        auto makeLm2Conga = [](int id, const char* name, float freqHz, float clockHz,
                               float restCutHz, float decayMs) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::TomConga;
            p.baseFreqHz = freqHz;
            p.pitchFastSt = 1.5f; p.pitchFastTauMs = 3.0f;
            p.pitchSlowSt = 0.4f; p.pitchSlowTauMs = 28.0f;
            p.attackMs = 0.85f; p.decayMs = decayMs; p.releaseMs = 32.0f;
            p.outputGain = 0.94f;
            p.modalCount = 4;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.69f, 0.07f, 0.48f, 0.6f};
            p.modes[2] = {2.23f, 0.05f, 0.34f, 1.4f};
            p.modes[3] = {2.85f, 0.03f, 0.22f, 2.2f};
            p.damping = 0.48f; p.modalMix = 0.96f; p.harmonicMix = 0.72f;
            p.bodyCoupling = 0.10f; p.shellFreqRatio = 1.69f; p.shellDecayMult = 0.50f;
            p.transientLevel = 0.34f; p.transientDecayMs = 3.2f; p.transientCutoffHz = 2200.0f;
            p.noiseLowHz = 800.0f; p.noiseMidHz = 2000.0f; p.noiseHighHz = 4200.0f;
            p.noiseDecayMs = 14.0f; p.noiseMix = 0.04f;
            p.electronics = ElectronicsConfig::forLm2(clockHz, restCutHz, true, 8800.0f, decayMs * 0.70f, 0.55f);
            return p;
        };
        arr[8] = makeLm2Conga(29, "LM-2 High Conga", 369.0f, 30800.0f, 2100.0f, 265.0f);
        arr[9] = makeLm2Conga(30, "LM-2 Low Conga",  186.0f, 29400.0f, 1550.0f, 520.0f);

        // 31: LM-2 Cabasa (calibrated to Cabasa Lindrum Orig: Atk 24 ms roll, Cent 5.71 kHz, T60 ~75 ms, modes 2.6-3.4 kHz)
        {
            DrumPreset p{};
            p.id = 31; p.name = "LM-2 Cabasa";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 2719.0f;
            p.attackMs = 24.0f; p.decayMs = 78.0f; p.releaseMs = 18.0f;
            p.outputGain = 0.88f;
            p.modalCount = 5;
            p.modes[0] = {1.000f, 1.00f, 0.62f, 0.0f};
            p.modes[1] = {1.024f, 0.62f, 0.58f, 0.8f};
            p.modes[2] = {1.160f, 0.64f, 0.54f, 1.6f};
            p.modes[3] = {1.222f, 0.66f, 0.50f, 2.3f};
            p.modes[4] = {1.253f, 0.64f, 0.46f, 0.5f};
            p.damping = 0.24f; p.modalMix = 0.42f;
            p.collisionProb = 0.095f; p.collisionDecayMs = 74.0f;
            p.noiseLowHz = 3200.0f; p.noiseLowGain = 0.44f;
            p.noiseMidHz = 6400.0f; p.noiseMidGain = 1.08f;
            p.noiseHighHz = 10200.0f; p.noiseHighGain = 0.82f;
            p.noiseDecayMs = 76.0f; p.noiseMix = 0.88f;
            p.electronics = ElectronicsConfig::forLm2(32500.0f, 12200.0f, false, 12200.0f, 180.0f, 0.55f);
            arr[10] = p;
        }

        // 32: LM-2 Tambourine (calibrated to Tamb Lindrum Orig: Cent 5.88 kHz, R85 6.96 kHz, T60 280 ms, modes 4.4-4.9 kHz)
        {
            DrumPreset p{};
            p.id = 32; p.name = "LM-2 Tambourine";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Shaker;
            p.baseFreqHz = 4420.0f;
            p.attackMs = 0.6f; p.decayMs = 285.0f; p.releaseMs = 30.0f;
            p.outputGain = 0.90f;
            p.modalCount = 6;
            p.modes[0] = {1.000f, 1.00f, 0.94f, 0.0f};
            p.modes[1] = {1.010f, 0.68f, 0.88f, 0.7f};
            p.modes[2] = {1.016f, 0.68f, 0.84f, 1.5f};
            p.modes[3] = {1.029f, 0.58f, 0.78f, 2.2f};
            p.modes[4] = {1.102f, 0.68f, 0.72f, 0.5f};
            p.modes[5] = {1.480f, 0.44f, 0.58f, 1.8f};
            p.damping = 0.18f; p.modalMix = 0.82f;
            p.collisionProb = 0.088f; p.collisionDecayMs = 230.0f;
            p.noiseLowHz = 4400.0f; p.noiseLowGain = 0.32f;
            p.noiseMidHz = 6200.0f; p.noiseMidGain = 1.05f;
            p.noiseHighHz = 9600.0f; p.noiseHighGain = 0.68f;
            p.noiseDecayMs = 275.0f; p.noiseMix = 0.70f;
            p.electronics = ElectronicsConfig::forLm2(33000.0f, 11400.0f, false, 11400.0f, 200.0f, 0.58f);
            arr[11] = p;
        }

        // 33: LM-2 Hand Clap (calibrated to Clap Lindrum Orig: iconic warm 1109 Hz Cent, R85 1564 Hz, T60 234 ms)
        {
            DrumPreset p{};
            p.id = 33; p.name = "LM-2 Hand Clap";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Clap;
            p.baseFreqHz = 934.0f;
            p.attackMs = 0.2f; p.decayMs = 235.0f; p.releaseMs = 30.0f;
            p.outputGain = 0.98f;
            p.clapCount = 4;
            p.clapOffsetsMs = {0.0f, 8.0f, 17.0f, 26.5f, 0.0f};
            p.clapGains     = {1.00f, 0.86f, 0.90f, 0.92f, 0.0f};
            p.clapBurstDecayMs = 14.0f; p.clapTailDecayMs = 210.0f;
            p.noiseLowHz = 680.0f; p.noiseLowQ = 1.6f; p.noiseLowGain = 0.92f;
            p.noiseMidHz = 1120.0f; p.noiseMidQ = 1.5f; p.noiseMidGain = 1.12f;
            p.noiseHighHz = 3600.0f; p.noiseHighQ = 1.0f; p.noiseHighGain = 0.24f;
            p.noiseDecayMs = 220.0f; p.noiseMix = 1.00f;
            p.reverbMix = 0.24f; p.reverbDecayMs = 250.0f; p.reverbDampHz = 2800.0f;
            p.electronics = ElectronicsConfig::forLm2(31800.0f, 4400.0f, false, 4400.0f, 200.0f, 0.62f);
            arr[12] = p;
        }

        // 34: LM-2 Cowbell (calibrated to Cowbell Lindrum Orig: deep warm 358 Hz + 772 Hz, Cent 396 Hz, T60 152 ms)
        {
            DrumPreset p{};
            p.id = 34; p.name = "LM-2 Cowbell";
            p.machine = MachineId::LM2; p.family = VoiceFamily::Metallic;
            p.baseFreqHz = 358.0f;
            p.attackMs = 0.35f; p.decayMs = 155.0f; p.releaseMs = 22.0f;
            p.outputGain = 0.96f;
            p.modalCount = 4;
            p.modes[0] = {1.000f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {2.156f, 0.22f, 0.68f, 0.6f};
            p.modes[2] = {2.640f, 0.06f, 0.42f, 1.4f};
            p.modes[3] = {4.760f, 0.12f, 0.30f, 2.1f};
            p.damping = 0.32f; p.modalMix = 0.92f;
            p.fmRatio = 2.156f; p.fmIndex = 0.85f; p.fmFeedback = 0.10f; p.fmDecayMs = 65.0f; p.fmMix = 0.34f;
            p.transientLevel = 0.45f; p.transientDecayMs = 1.6f; p.transientCutoffHz = 2800.0f;
            p.electronics = ElectronicsConfig::forLm2(32000.0f, 4200.0f, false, 4200.0f, 200.0f, 0.60f);
            arr[13] = p;
        }

        // 35..36: LM-2 Crash & Ride Cymbals (calibrated to Crash Orig ~3.65 kHz / 2.2s & Ride Orig ~2.53 kHz / 2.2s)
        auto makeLm2Cymbal = [](int id, const char* name, float baseHz, float decayMs,
                                float noiseMix, float fmMix, float gain, bool isRide) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = isRide ? 0.35f : 1.4f; p.decayMs = decayMs; p.releaseMs = 90.0f;
            p.outputGain = gain;
            p.modalCount = 6;
            if (isRide) {
                p.modes[0] = {1.000f, 1.00f, 1.00f, 0.0f};
                p.modes[1] = {1.380f, 0.88f, 0.92f, 0.6f};
                p.modes[2] = {1.620f, 0.82f, 0.88f, 1.3f};
                p.modes[3] = {2.280f, 0.64f, 0.76f, 2.1f};
                p.modes[4] = {3.100f, 0.48f, 0.68f, 0.4f};
                p.modes[5] = {3.850f, 0.36f, 0.58f, 1.8f};
            } else {
                p.modes[0] = {1.000f, 0.72f, 1.00f, 0.0f};
                p.modes[1] = {1.308f, 0.68f, 0.92f, 0.6f};
                p.modes[2] = {1.521f, 1.00f, 0.86f, 1.3f};
                p.modes[3] = {1.880f, 0.74f, 0.78f, 2.1f};
                p.modes[4] = {2.340f, 0.60f, 0.68f, 0.4f};
                p.modes[5] = {2.860f, 0.48f, 0.58f, 1.8f};
            }
            p.damping = 0.16f; p.modalMix = 0.68f; p.harmonicMix = 0.58f;
            p.fmRatio = 1.521f; p.fmIndex = 2.0f; p.fmFeedback = 0.22f; p.fmDecayMs = decayMs * 0.65f; p.fmMix = fmMix;
            p.metallicPulse = 0.36f;
            p.transientLevel = 0.62f; p.transientDecayMs = 2.2f; p.transientCutoffHz = 6400.0f;
            p.noiseLowHz = isRide ? 1450.0f : 2800.0f; p.noiseLowGain = isRide ? 1.15f : 0.58f;
            p.noiseMidHz = isRide ? 3400.0f : 5400.0f; p.noiseMidGain = isRide ? 0.72f : 0.92f;
            p.noiseHighHz = isRide ? 8400.0f : 9600.0f; p.noiseHighGain = isRide ? 0.46f : 0.72f;
            p.noiseDecayMs = decayMs * 0.94f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forLm2(35000.0f, 12400.0f, false, 12400.0f, 200.0f, 0.60f);
            return p;
        };
        arr[14] = makeLm2Cymbal(35, "LM-2 Crash Cymbal", 1811.0f, 2150.0f, 0.88f, 0.54f, 0.94f, false);
        arr[15] = makeLm2Cymbal(36, "LM-2 Ride Cymbal",  1280.0f, 2400.0f, 0.62f, 0.44f, 0.90f, true);

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::lm2
