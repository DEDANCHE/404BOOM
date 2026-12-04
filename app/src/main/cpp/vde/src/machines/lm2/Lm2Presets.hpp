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
            p.pitchFastSt = 6.2f; p.pitchFastTauMs = 4.6f;
            p.pitchSlowSt = 2.0f; p.pitchSlowTauMs = 54.0f;
            p.attackMs = 0.45f; p.decayMs = decayMs; p.releaseMs = 45.0f;
            p.outputGain = 0.96f;
            p.modalCount = 6;
            p.modes[0] = {1.00f, 1.00f, 1.00f, 0.0f};
            p.modes[1] = {1.59f, 0.34f, 0.62f, 0.4f};
            p.modes[2] = {1.98f, 0.28f, 0.50f, 1.1f};
            p.modes[3] = {2.54f, 0.24f, 0.40f, 1.9f};
            p.modes[4] = {2.96f, 0.18f, 0.32f, 0.7f};
            p.modes[5] = {3.42f, 0.12f, 0.24f, 1.6f};
            p.damping = 0.30f; p.modalMix = 0.96f; p.harmonicMix = 0.72f;
            p.bodyCoupling = 0.15f; p.shellFreqRatio = 1.59f; p.shellDecayMult = 0.60f;
            p.transientLevel = 0.78f; p.transientDecayMs = 3.8f; p.transientCutoffHz = 4400.0f;
            p.noiseLowHz = 580.0f; p.noiseLowGain = 1.15f;
            p.noiseMidHz = 2100.0f; p.noiseMidGain = 1.05f;
            p.noiseHighHz = 5000.0f; p.noiseHighGain = 0.75f;
            p.noiseDecayMs = 22.0f; p.noiseMix = 0.22f;
            p.electronics = ElectronicsConfig::forLm2(clockHz, restCutHz, true, peakCutHz, decayMs * 0.85f, 0.60f);
            return p;
        };
        arr[5] = makeLm2Tom(26, "LM-2 High Tom", 180.0f, 31500.0f, 2400.0f, 11500.0f,  460.0f);
        arr[6] = makeLm2Tom(27, "LM-2 Mid Tom",  151.0f, 29800.0f, 2000.0f, 10800.0f,  580.0f);
        arr[7] = makeLm2Tom(28, "LM-2 Low Tom",   97.0f, 28400.0f, 1600.0f,  9800.0f,  920.0f);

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

        // 35..36: LM-2 Crash & Ride Cymbals (authentic 366-678 Hz bronze plate body + crisp bow/bell ping)
        auto makeLm2Cymbal = [](int id, const char* name, float baseHz, float decayMs,
                                float noiseMix, float fmMix, float gain, bool isRide) {
            DrumPreset p{};
            p.id = id; p.name = name;
            p.machine = MachineId::LM2; p.family = VoiceFamily::CymbalHiHat;
            p.chokeGroup = ChokeGroup::Cymbal;
            p.baseFreqHz = baseHz;
            p.attackMs = isRide ? 0.55f : 2.0f; p.decayMs = decayMs; p.releaseMs = 110.0f;
            p.outputGain = gain;
            if (isRide) {
                // Ride Lindrum Orig measured modes: 366(+0dB), 678(-2dB), 2078(-3dB), 3490, 4145(-2dB), 6907(-4dB), 7938(-2dB)
                p.modalCount = 7;
                p.modes[0] = {0.176f, 0.85f, 1.00f, 0.0f};
                p.modes[1] = {0.326f, 0.72f, 0.96f, 0.6f};
                p.modes[2] = {1.000f, 0.74f, 0.92f, 1.3f};
                p.modes[3] = {1.680f, 0.56f, 0.84f, 2.1f};
                p.modes[4] = {1.995f, 0.92f, 0.88f, 0.4f};
                p.modes[5] = {3.324f, 0.68f, 0.76f, 1.8f};
                p.modes[6] = {3.820f, 0.86f, 0.72f, 2.5f};
            } else {
                // Crash Lindrum Orig measured modes: 380(0dB), 471(-1dB), 1822(-3dB), 2369(-5dB), 2754(0dB), 3488(-2dB), 5120
                p.modalCount = 7;
                p.modes[0] = {0.209f, 0.86f, 1.00f, 0.0f};
                p.modes[1] = {0.259f, 0.76f, 0.96f, 0.6f};
                p.modes[2] = {1.000f, 0.74f, 0.92f, 1.3f};
                p.modes[3] = {1.300f, 0.64f, 0.88f, 2.1f};
                p.modes[4] = {1.512f, 1.00f, 0.86f, 0.4f};
                p.modes[5] = {1.914f, 0.84f, 0.78f, 1.8f};
                p.modes[6] = {2.810f, 0.52f, 0.66f, 2.5f};
            }
            p.damping = 0.12f;
            p.modalMix = isRide ? 1.48f : 1.35f;
            p.harmonicMix = isRide ? 0.80f : 0.76f;
            p.fmRatio = isRide ? 1.995f : 1.512f; p.fmIndex = 1.65f; p.fmFeedback = 0.18f; p.fmDecayMs = decayMs * 0.72f; p.fmMix = fmMix;
            p.metallicPulse = 0.32f;
            p.transientLevel = isRide ? 0.84f : 0.72f; p.transientDecayMs = 2.2f; p.transientCutoffHz = 7200.0f;
            p.noiseLowHz = isRide ? 1450.0f : 2400.0f; p.noiseLowGain = isRide ? 0.90f : 0.64f;
            p.noiseMidHz = isRide ? 3600.0f : 4800.0f; p.noiseMidGain = isRide ? 0.68f : 0.88f;
            p.noiseHighHz = isRide ? 8200.0f : 9400.0f; p.noiseHighGain = isRide ? 0.52f : 0.68f;
            p.noiseDecayMs = decayMs * 0.96f; p.noiseMix = noiseMix;
            p.electronics = ElectronicsConfig::forLm2(35000.0f, 12800.0f, false, 12800.0f, 200.0f, 0.62f);
            return p;
        };
        arr[14] = makeLm2Cymbal(35, "LM-2 Crash Cymbal", 1822.0f, 2250.0f, 0.52f, 0.50f, 0.94f, false);
        arr[15] = makeLm2Cymbal(36, "LM-2 Ride Cymbal",  2078.0f, 2450.0f, 0.36f, 0.44f, 0.92f, true);


        // Automated scalar calibration (dual-slope, EPROM gate, 3-band body EQ) for LM2
        // ID 21 (BD Lindrum Orig.wav): 64.58 -> 70.97
        arr[0].fastDecayMs = 69.217f; arr[0].fastDecayMix = 0.075f; arr[0].epromGateMs = 131.673f; arr[0].transientLevel = 1.432f;
        arr[0].noiseMix = 0.723f; arr[0].eq1Hz = 320.327f; arr[0].eq1Db = -9.629f; arr[0].eq2Hz = 4941.028f;
        arr[0].eq2Db = -2.099f; arr[0].eqHighDb = -0.733f;
        // ID 22 (SD Lindrum Orig 17.wav): 62.38 -> 77.26
        arr[1].fastDecayMs = 89.055f; arr[1].fastDecayMix = 0.119f; arr[1].noiseMix = 1.560f; arr[1].noiseDecayMs = 294.644f;
        arr[1].transientLevel = 1.700f; arr[1].eq1Hz = 1608.586f; arr[1].eq1Db = -9.903f; arr[1].eq2Hz = 2131.484f;
        arr[1].eq2Db = -1.408f; arr[1].eqHighDb = -7.325f;
        // ID 23 (SS Lindrum Orig 11.wav): 66.30 -> 68.55
        arr[2].fastDecayMs = 30.575f; arr[2].fastDecayMix = 0.000f; arr[2].epromGateMs = 367.434f; arr[2].noiseMix = 0.733f;
        arr[2].transientLevel = 1.440f; arr[2].eq1Hz = 894.227f; arr[2].eq1Db = 0.947f; arr[2].eq2Hz = 3081.198f;
        arr[2].eq2Db = 5.722f; arr[2].eqHighDb = 1.408f;
        // ID 24 (CH Lindrum Orig Decay 06.wav): 63.82 -> 70.26
        arr[3].fastDecayMs = 258.558f; arr[3].fastDecayMix = 0.601f; arr[3].epromGateMs = 96.020f; arr[3].noiseMix = 0.927f;
        arr[3].electronics.filterCutoffHz = 9600.000f; arr[3].eq1Hz = 699.566f; arr[3].eq1Db = 2.143f; arr[3].eq2Hz = 5835.633f;
        arr[3].eq2Db = -4.817f; arr[3].eqHighDb = 13.630f;
        // ID 25 (OH Lindrum Orig.wav): 56.43 -> 59.52
        arr[4].fastDecayMs = 37.402f; arr[4].fastDecayMix = 0.198f; arr[4].epromGateMs = 1036.353f; arr[4].noiseMix = 2.000f;
        arr[4].electronics.filterCutoffHz = 13474.737f; arr[4].eq1Hz = 2480.503f; arr[4].eq1Db = 5.051f; arr[4].eq2Hz = 3790.405f;
        arr[4].eq2Db = -11.196f; arr[4].eqHighDb = -12.312f;
        // ID 29 (Conga Lindrum Orig 36 F#4.wav): 72.63 -> 74.01
        arr[8].fastDecayMs = 159.974f; arr[8].fastDecayMix = 0.248f; arr[8].epromGateMs = 212.430f; arr[8].noiseMix = 0.420f;
        arr[8].transientLevel = 0.902f; arr[8].eq1Hz = 1399.980f; arr[8].eq1Db = 5.724f; arr[8].eq2Hz = 1800.000f;
        arr[8].eq2Db = 0.000f; arr[8].eqHighDb = 0.000f;
        // ID 30 (Conga Lindrum Orig 24 F#3.wav): 73.72 -> 73.92
        arr[9].fastDecayMs = 159.974f; arr[9].fastDecayMix = 0.111f; arr[9].epromGateMs = 539.232f; arr[9].noiseMix = 0.319f;
        arr[9].transientLevel = 0.920f; arr[9].eq1Hz = 1399.980f; arr[9].eq1Db = -3.541f; arr[9].eq2Hz = 5199.985f;
        arr[9].eq2Db = -0.427f; arr[9].eqHighDb = 0.833f;
        // ID 31 (Cabasa Lindrum Orig.wav): 62.41 -> 78.93
        arr[10].attackMs = 38.602f; arr[10].fastDecayMs = 31.144f; arr[10].fastDecayMix = 0.388f; arr[10].epromGateMs = 115.201f;
        arr[10].noiseMix = 1.084f; arr[10].eq1Hz = 5144.491f; arr[10].eq1Db = 6.129f; arr[10].eq2Hz = 8805.493f;
        arr[10].eq2Db = -5.178f; arr[10].eqHighDb = 2.383f;
        // ID 32 (Tamb Lindrum Orig.wav): 64.85 -> 68.04
        arr[11].attackMs = 1.194f; arr[11].fastDecayMs = 32.051f; arr[11].fastDecayMix = 0.084f; arr[11].epromGateMs = 378.694f;
        arr[11].noiseMix = 0.938f; arr[11].eq1Hz = 3116.457f; arr[11].eq1Db = -5.509f; arr[11].eq2Hz = 6823.878f;
        arr[11].eq2Db = 10.453f; arr[11].eqHighDb = -10.699f;
        // ID 33 (Clap Lindrum Orig.wav): 56.65 -> 71.75
        for (size_t c = 0; c < arr[12].clapCount && c < 5u; ++c) arr[12].clapOffsetsMs[c] *= 1.160f; arr[12].clapBurstDecayMs = 17.090f; arr[12].clapTailDecayMs = 288.371f; arr[12].reverbMix = 0.485f;
        arr[12].electronics.filterCutoffHz = 11974.138f; arr[12].eq1Hz = 644.615f; arr[12].eq1Db = -2.563f; arr[12].eq2Hz = 3550.591f;
        arr[12].eq2Db = -5.657f; arr[12].eqHighDb = -1.857f;
        // ID 34 (Cowbell Lindrum Orig.wav): 68.14 -> 70.36
        arr[13].fastDecayMs = 51.434f; arr[13].fastDecayMix = 0.100f; arr[13].epromGateMs = 161.653f; arr[13].noiseMix = 1.384f;
        arr[13].transientLevel = 0.392f; arr[13].eq1Hz = 1652.739f; arr[13].eq1Db = -1.798f; arr[13].eq2Hz = 4546.116f;
        arr[13].eq2Db = 2.703f; arr[13].eqHighDb = 3.836f;


        // Stage-2 timbre/attack refinement on weak presets (LM2 — OH only; toms/cymbals use physical fidelity calibration)
        // ID 25 stage-2: 55.18 -> 58.60
        arr[4].attackMs = 10.454f; arr[4].metallicPulse = 0.739f; arr[4].fmIndex = 3.908f; arr[4].damping = 0.236f;
        arr[4].modes[1].amplitude = 0.603f; arr[4].modes[2].amplitude = 0.431f;


        // === OPTION-C-STAGE3-BEGIN ===
        // Option C Stage-3 MelFormantEq + DynamicSpectralTilt + PiecewiseLogContour (LM2)
        // ID 21 (BD Lindrum Orig.wav): 70.97 -> 71.75
        arr[0].melEqDb = {0.000f, -8.600f, -3.100f, 3.100f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 3.100f};
        // ID 22 (SD Lindrum Orig 17.wav): 77.26 -> 82.24
        arr[1].melEqDb = {-1.191f, 0.483f, 2.801f, -3.278f, -2.423f, 3.695f, -3.045f, 1.381f, -1.849f, 1.786f};
        arr[1].tiltHz = 8999.97f; arr[1].tiltStartDb = -7.932f; arr[1].tiltTauMs = 61.28f; arr[1].envT0Ms = 9.955f;
        arr[1].envDb0 = -4.126f; arr[1].envT1Ms = 49.025f; arr[1].envDb1 = 5.586f; arr[1].envT2Ms = 127.465f;
        arr[1].envDb2 = 8.500f; arr[1].envT3Ms = 257.381f;
        // ID 23 (SS Lindrum Orig 11.wav): 68.55 -> 70.65
        arr[2].melEqDb = {8.600f, 0.000f, -0.900f, 0.000f, 0.000f, 2.200f, 0.900f, -1.300f, 0.000f, -2.200f};
        arr[2].tiltHz = 8999.97f; arr[2].tiltStartDb = 2.800f; arr[2].tiltEndDb = 5.914f; arr[2].tiltTauMs = 92.24f;
        arr[2].envT0Ms = 4.853f; arr[2].envDb0 = -3.556f; arr[2].envT1Ms = 68.707f; arr[2].envDb1 = 2.444f;
        arr[2].envT2Ms = 178.639f; arr[2].envDb2 = 8.500f; arr[2].envT3Ms = 360.714f;
        // ID 24 (CH Lindrum Orig Decay 06.wav): 70.26 -> 73.44
        arr[3].melEqDb = {1.300f, 0.000f, 2.200f, -0.900f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f};
        arr[3].postHpfHz = 260.00f; arr[3].tiltHz = 8999.97f; arr[3].tiltStartDb = -6.000f; arr[3].tiltTauMs = 30.06f;
        arr[3].envT0Ms = 8.481f; arr[3].envDb0 = -0.960f; arr[3].envT1Ms = 24.045f; arr[3].envDb1 = 1.956f;
        arr[3].envT2Ms = 62.518f; arr[3].envDb2 = 3.346f; arr[3].envT3Ms = 126.238f;
        // ID 25 (OH Lindrum Orig.wav): 60.71 -> 70.05
        arr[4].melEqDb = {3.610f, -2.871f, 6.117f, 7.226f, 2.362f, -3.995f, -1.608f, -4.643f, 1.239f, -2.752f};
        arr[4].postHpfHz = 260.00f; arr[4].tiltHz = 8999.97f; arr[4].tiltStartDb = -11.412f; arr[4].tiltEndDb = 2.880f;
        arr[4].tiltTauMs = 362.90f; arr[4].envT0Ms = 8.005f; arr[4].envDb0 = 3.000f; arr[4].envT1Ms = 120.000f;
        arr[4].envDb1 = 2.485f; arr[4].envT2Ms = 380.000f; arr[4].envDb2 = 8.500f; arr[4].envT3Ms = 1100.000f;
        arr[4].hatBodyHz = 358.0f; arr[4].hatBodyGain = 0.070f; arr[4].hatBodyDecayMs = 680.0f;
        // ID 29 (Conga Lindrum Orig 36 F#4.wav): 73.95 -> 83.67
        arr[8].melEqDb = {-4.551f, -5.231f, -13.000f, -7.855f, 1.037f, -6.477f, 1.273f, 4.696f, 5.051f, 8.448f};
        arr[8].tiltHz = 1600.00f; arr[8].tiltStartDb = -1.258f; arr[8].tiltEndDb = 0.339f; arr[8].tiltTauMs = 54.30f;
        arr[8].envT0Ms = 3.038f; arr[8].envDb0 = -4.035f; arr[8].envT1Ms = 43.438f; arr[8].envDb1 = 7.002f;
        arr[8].envT2Ms = 112.938f; arr[8].envDb2 = 8.500f; arr[8].envT3Ms = 228.048f;
        // ID 30 (Conga Lindrum Orig 24 F#3.wav): 73.92 -> 86.40
        arr[9].melEqDb = {-7.812f, -10.120f, -9.234f, -0.787f, -6.884f, -0.800f, 4.668f, 5.996f, 8.291f, 1.612f};
        arr[9].tiltHz = 458.98f; arr[9].tiltStartDb = -2.809f; arr[9].tiltEndDb = 5.800f; arr[9].tiltTauMs = 24.25f;
        arr[9].envT0Ms = 3.469f; arr[9].envDb0 = -15.862f; arr[9].envT1Ms = 87.800f; arr[9].envDb1 = 6.080f;
        arr[9].envT2Ms = 228.281f; arr[9].envDb2 = 8.500f; arr[9].envT3Ms = 460.952f;
        // ID 31 (Cabasa Lindrum Orig.wav): 78.93 -> 83.19
        arr[10].melEqDb = {-6.842f, -4.879f, -3.081f, -4.059f, -0.685f, 3.365f, 1.945f, -0.717f, 2.827f, 0.578f};
        arr[10].tiltHz = 8999.97f; arr[10].tiltStartDb = 7.163f; arr[10].tiltEndDb = -1.614f; arr[10].tiltTauMs = 20.36f;
        arr[10].envT0Ms = 22.000f; arr[10].envDb0 = -7.533f; arr[10].envT1Ms = 28.000f; arr[10].envDb1 = -0.432f;
        arr[10].envT2Ms = 42.496f; arr[10].envDb2 = 7.697f; arr[10].envT3Ms = 85.810f; arr[10].envDb3 = 8.500f;
        // ID 32 (Tamb Lindrum Orig.wav): 68.06 -> 76.71
        arr[11].melEqDb = {1.369f, -1.047f, 3.679f, -0.616f, -0.917f, 4.234f, 4.086f, -2.598f, -5.220f, 6.143f};
        arr[11].tiltHz = 5439.10f; arr[11].tiltStartDb = 2.884f; arr[11].tiltEndDb = 5.234f; arr[11].tiltTauMs = 88.52f;
        arr[11].envT0Ms = 0.000f; arr[11].envT1Ms = 70.812f; arr[11].envDb1 = -4.339f; arr[11].envT2Ms = 184.111f;
        arr[11].envDb2 = 8.500f; arr[11].envT3Ms = 371.762f;
        // ID 33 (Clap Lindrum Orig.wav): 71.75 -> 73.71
        arr[12].melEqDb = {7.100f, 7.100f, 7.100f, -3.100f, 0.000f, 0.900f, -2.200f, 0.000f, -0.900f, 0.000f};
        // ID 34 (Cowbell Lindrum Orig.wav): 70.36 -> 74.90
        arr[13].melEqDb = {4.894f, 3.782f, -1.044f, -2.278f, 0.610f, 8.304f, -0.774f, -1.612f, -2.391f, 1.462f};
        arr[13].tiltHz = 8999.97f; arr[13].tiltStartDb = 11.834f; arr[13].tiltEndDb = 11.969f; arr[13].tiltTauMs = 46.70f;
        arr[13].envT0Ms = 10.544f; arr[13].envDb0 = -11.468f; arr[13].envT1Ms = 37.361f; arr[13].envDb1 = 8.500f;
        arr[13].envT2Ms = 97.137f; arr[13].envDb2 = 12.000f; arr[13].envT3Ms = 196.143f;
        // === OPTION-C-STAGE3-END ===


        // === FIDELITY-12-BEGIN ===
        // Fidelity-locked physical Toms, Cymbals & OHH (LM2)
        // ID 26 (Tom Lindrum Orig 22.wav): fidelity-locked 48k=78.61 96k=77.05 E2ms=-5.9dB flat=0.565
        arr[5].melEqDb = {-0.700f, -2.500f, -2.500f, -2.500f, -1.100f, 0.700f, 0.700f, 1.800f, 1.800f, 1.800f};
        arr[5].attackMs = 0.684f; arr[5].decayMs = 715.993f; arr[5].epromGateMs = 400.589f; arr[5].transientLevel = 1.117f;
        arr[5].noiseMix = 0.244f; arr[5].damping = 0.620f; arr[5].electronics.filterCutoffHz = 8979.503f; arr[5].tiltHz = 1600.000f;
        arr[5].tiltStartDb = 6.000f; arr[5].tiltEndDb = 6.000f; arr[5].tiltTauMs = 132.778f; arr[5].envT0Ms = 0.000f;
        arr[5].envT1Ms = 95.600f; arr[5].envDb1 = 2.000f; arr[5].envT2Ms = 254.933f; arr[5].envDb2 = 3.500f;
        arr[5].envT3Ms = 504.556f;
        // ID 27 (Tom Lindrum Orig 18.wav): fidelity-locked 48k=75.66 96k=75.85 E2ms=-5.4dB flat=0.419
        arr[6].melEqDb = {-1.100f, 0.000f, 0.000f, 1.800f, 1.800f, 2.500f, 2.500f, 2.500f, 6.000f, 6.000f};
        arr[6].attackMs = 0.450f; arr[6].decayMs = 870.765f; arr[6].epromGateMs = 470.224f; arr[6].transientLevel = 1.152f;
        arr[6].noiseMix = 0.451f; arr[6].damping = 0.053f; arr[6].electronics.filterCutoffHz = 10551.166f; arr[6].envT0Ms = 0.000f;
        arr[6].envT1Ms = 116.106f; arr[6].envDb1 = 3.107f; arr[6].envT2Ms = 309.616f; arr[6].envDb2 = 3.500f;
        arr[6].envT3Ms = 612.782f;
        // ID 28 (Tom Lindrum Orig 09.wav): fidelity-locked 48k=73.80 96k=69.83 E2ms=-4.9dB flat=0.583
        arr[7].melEqDb = {-0.700f, 0.000f, 1.800f, 0.000f, 1.500f, -2.500f, -2.500f, -1.800f, 3.500f, 11.500f};
        arr[7].attackMs = 0.450f; arr[7].decayMs = 1220.857f; arr[7].epromGateMs = 1062.268f; arr[7].transientLevel = 1.133f;
        arr[7].noiseMix = 0.312f; arr[7].damping = 0.150f; arr[7].electronics.filterCutoffHz = 8966.867f; arr[7].tiltHz = 1600.000f;
        arr[7].tiltStartDb = 6.000f; arr[7].tiltEndDb = 6.000f; arr[7].tiltTauMs = 180.000f; arr[7].envT0Ms = 0.000f;
        arr[7].envT1Ms = 120.000f; arr[7].envDb1 = 1.470f; arr[7].envT2Ms = 340.000f; arr[7].envDb2 = 3.500f;
        arr[7].envT3Ms = 950.000f;
        // ID 35 (Crash Lindrum Orig.wav): fidelity-locked 48k=65.47 96k=64.06 E2ms=-7.7dB flat=0.617
        arr[14].melEqDb = {2.500f, 2.500f, -1.100f, -1.100f, -1.800f, -2.500f, -1.800f, 1.800f, 0.000f, 0.000f};
        arr[14].attackMs = 2.200f; arr[14].decayMs = 2733.725f; arr[14].noiseDecayMs = 2592.063f; arr[14].epromGateMs = 1645.787f;
        arr[14].transientLevel = 0.700f; arr[14].noiseMix = 1.823f; arr[14].modalMix = 1.251f; arr[14].harmonicMix = 0.734f;
        arr[14].damping = 0.130f; arr[14].fmIndex = 1.711f; arr[14].metallicPulse = 0.340f; arr[14].postHpfHz = 0.000f;
        arr[14].envT0Ms = 0.000f; arr[14].envT1Ms = 120.000f; arr[14].envDb1 = 1.000f; arr[14].envT2Ms = 420.000f;
        arr[14].envDb2 = 3.000f; arr[14].envT3Ms = 1150.000f; arr[14].envDb3 = 4.500f;
        // ID 36 (Ride Lindrum Orig.wav): fidelity-locked 48k=63.27 96k=59.58 E2ms=-5.1dB flat=0.490
        arr[15].melEqDb = {2.500f, 2.500f, 0.000f, 0.000f, 1.800f, 0.700f, 0.000f, 0.000f, -2.500f, -1.800f};
        arr[15].attackMs = 0.550f; arr[15].decayMs = 3312.200f; arr[15].noiseDecayMs = 3307.040f; arr[15].epromGateMs = 1951.621f;
        arr[15].transientLevel = 0.820f; arr[15].noiseMix = 0.380f; arr[15].modalMix = 1.436f; arr[15].harmonicMix = 0.770f;
        arr[15].damping = 0.130f; arr[15].fmIndex = 1.700f; arr[15].metallicPulse = 0.340f; arr[15].postHpfHz = 0.000f;
        arr[15].envT0Ms = 0.000f; arr[15].envT1Ms = 120.000f; arr[15].envDb1 = -4.000f; arr[15].envT2Ms = 420.000f;
        arr[15].envDb2 = 3.400f; arr[15].envT3Ms = 1150.000f; arr[15].envDb3 = 5.500f;
        // === FIDELITY-12-END ===




        // === BRONZE-CYMBALS-8-BEGIN ===
        // Bronze-plate ring-mod + 4-stage all-pass dispersion calibration (LM2)
        // ID 35 (Crash Lindrum Orig.wav): bronze-plate 48k=61.88 96k=63.06 flat=0.594
        arr[14].melEqDb = {2.800f, 2.800f, 0.000f, 0.000f, -0.800f, -2.800f, 0.000f, 1.200f, 2.000f, 2.800f};
        arr[14].attackMs = 2.200f; arr[14].fastDecayMix = 0.000f; arr[14].cymbalRingMix = 0.650f; arr[14].cymbalPlateMix = 0.900f;
        arr[14].eq1Db = 0.000f; arr[14].eq2Db = 0.000f; arr[14].eqHighDb = 0.000f; arr[14].tiltStartDb = 0.000f;
        arr[14].tiltEndDb = 0.000f; arr[14].envT0Ms = 0.000f; arr[14].envDb0 = 0.000f; arr[14].envT1Ms = 140.000f;
        arr[14].envT2Ms = 440.000f; arr[14].envT3Ms = 1150.000f;
        // ID 36 (Ride Lindrum Orig.wav): bronze-plate 48k=70.83 96k=68.42 flat=0.426
        arr[15].melEqDb = {2.800f, 2.800f, 2.000f, -2.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f};
        arr[15].attackMs = 0.550f; arr[15].decayMs = 3428.059f; arr[15].noiseDecayMs = 3248.079f; arr[15].fastDecayMix = 0.000f;
        arr[15].epromGateMs = 1823.785f; arr[15].cymbalRingMix = 0.871f; arr[15].cymbalPlateMix = 0.351f; arr[15].modalMix = 1.143f;
        arr[15].harmonicMix = 0.795f; arr[15].noiseMix = 0.290f; arr[15].fmIndex = 2.212f; arr[15].fmDecayMs = 665.830f;
        arr[15].metallicPulse = 0.347f; arr[15].damping = 0.434f; arr[15].transientLevel = 1.290f; arr[15].electronics.filterCutoffHz = 17603.329f;
        arr[15].postHpfHz = 132.958f; arr[15].eq1Db = 0.000f; arr[15].eq2Db = 0.000f; arr[15].eqHighDb = 0.000f;
        arr[15].tiltStartDb = 0.000f; arr[15].tiltEndDb = 0.000f; arr[15].envT0Ms = 0.000f; arr[15].envDb0 = 0.000f;
        arr[15].envT1Ms = 140.000f; arr[15].envT2Ms = 440.000f; arr[15].envT3Ms = 1150.000f;
        // === BRONZE-CYMBALS-8-END ===


        // Per-voice calibration against local reference measurements.
        arr[0].baseFreqHz = 41.860f;
        arr[0].modalMix = 1.144f;
        arr[1].pitchFastTauMs = 2.160f;
        arr[2].decayMs = 378.200f;
        arr[2].noiseDecayMs = 140.300f;
        arr[5].envDb0 = -3.000f;
        arr[6].modalMix = 1.248f;
        arr[7].baseFreqHz = 105.730f;
        arr[8].attackMs = 1.292f;
        arr[12].envDb1 = -4.000f;
        arr[12].decayMs = 286.700f;
        arr[12].noiseDecayMs = 268.400f;
        arr[13].pitchFastTauMs = 1.458f;

        // Factory reference pass (sample-free synthesis parameters).
        // LM-2 Bass Drum
        arr[0].envDb1 = 4.800f;

        // LM-2 Sidestick
        arr[2].envDb3 = 8.000f;
        arr[2].noiseHighHz = 2728.000f;

        // LM-2 Closed HH
        arr[3].attackMs = 5.512f;
        arr[3].noiseMix = 1.3f;
        arr[3].noiseMidGain = 1.8f;
        arr[3].noiseHighGain = 0.4f;
        arr[3].electronics.filterCutoffHz = 8000.0f;
        arr[3].fixedNoiseAirBandwidth = true;
        arr[3].hatBodyHz = 364.0f; arr[3].hatBodyGain = 0.035f; arr[3].hatBodyDecayMs = 190.0f;

        // LM-2 High Tom
        arr[5].baseFreqHz = 188.028f;
        arr[5].eq2Db = -6.000f;

        // LM-2 Mid Tom
        arr[6].baseFreqHz = 154.192f;
        arr[6].noiseDecayMs = 15.180f;

        // LM-2 Cabasa
        arr[10].noiseMidHz = 3712.000f;

        // LM-2 Cowbell
        arr[13].damping = 0.112f;

        // Local reference tuning, checked at all four host sample rates.
        // Bass Drum
        arr[0].baseFreqHz = 43.7f;
        arr[0].pitchFastSt = 9.0f; arr[0].pitchFastTauMs = 4.0f;
        arr[0].attackMs = 2.3f; arr[0].decayMs = 155.0f; arr[0].epromGateMs = 148.0f;
        arr[0].harmonicMix = 0.85f; arr[0].modalMix = 1.2f;
        arr[0].transientLevel = 0.7f; arr[0].noiseDecayMs = 31.0f;
        arr[0].noiseMix = 1.15f;
        arr[0].envDb1 = 3.0f; arr[0].envDb2 = 1.0f;
        arr[0].eq1Db = -5.0f; arr[0].eq2Db = -3.0f;

        // Sidestick
        arr[2].attackMs = 0.7f;
        arr[2].noiseLowHz = 175.0f; arr[2].noiseLowGain = 1.7f;
        arr[2].noiseMidGain = 0.85f; arr[2].noiseMix = 0.7f;
        arr[2].eqHighDb = -2.0f; arr[2].tiltStartDb = -1.0f;
        arr[2].decayMs = 446.2760f;
        arr[2].noiseDecayMs = 190.0f;
        arr[2].epromGateMs = 433.5721f;
        arr[2].envT1Ms = 81.0743f;
        arr[2].envT2Ms = 210.7940f;
        arr[2].envT3Ms = 425.6425f;
        arr[2].envDb2 = 5.5000f;

        // Hand Clap
        arr[12].clapTailDecayMs = 290.0f;
        arr[12].melEqDb = {10.0f, 10.0f, 10.0f, -2.0f, -2.0f, 3.0f, 3.0f, 0.0f, -0.9f, 0.0f};
        arr[12].eq1Db = 0.0f; arr[12].eq1Hz = 650.0f; arr[12].reverbMix = 0.78f;

        // Crash
        arr[14].attackMs = 3.0f; arr[14].decayMs = 2310.0f;
        arr[14].epromGateMs = 1670.0f; arr[14].noiseDecayMs = 2300.0f;

        // Ride
        arr[15].melEqDb = {4.0f, 4.0f, 4.0f, -2.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
        arr[15].noiseMix = 0.4640f;
        arr[15].cymbalRingMix = 1.0000f;
        arr[15].harmonicMix = 0.5327f;
        arr[15].eqHighDb = 3.0000f;
        arr[15].tiltStartDb = 3.0000f;
        arr[15].postHpfHz = 0.0000f;
        arr[15].noiseMidGain = 0.5000f;
        arr[15].noiseHighGain = 1.2500f;

        return arr;
    }();
    return kPresets;
}

} // namespace vde::machines::lm2
