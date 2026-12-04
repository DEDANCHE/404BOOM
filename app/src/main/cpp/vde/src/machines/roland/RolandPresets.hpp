#pragma once

#include "../../presets/PresetTypes.hpp"
#include <array>

namespace vde::machines::roland {

namespace detail {

inline DrumPreset makeVoice(int id, const char* name, MachineId machine,
                            VoiceFamily family, float baseHz, float attackMs,
                            float decayMs, float cutoffHz,
                            ChokeGroup choke = ChokeGroup::None,
                            bool dedicatedRom = false) noexcept {
    DrumPreset p{};
    p.id = id;
    p.roland.sourceId = id;
    p.name = name;
    p.machine = machine;
    p.family = family;
    p.chokeGroup = choke;
    p.baseFreqHz = baseHz;
    p.attackMs = attackMs;
    p.decayMs = decayMs;
    p.releaseMs = 20.0f;
    p.pitchFastSt = 0.0f;
    p.pitchSlowSt = 0.0f;
    p.outputGain = 0.95f;
    p.electronics = dsp::electronics::ElectronicsConfig::forRoland(machine, cutoffHz, dedicatedRom);
    return p;
}

inline DrumPreset makeHead(int id, const char* name, MachineId machine,
                           VoiceFamily family, float baseHz, float secondRatio,
                           float attackMs, float decayMs, float cutoffHz,
                           float slap, ChokeGroup choke = ChokeGroup::None) noexcept {
    DrumPreset p = makeVoice(id, name, machine, family, baseHz, attackMs, decayMs, cutoffHz, choke);
    p.modalCount = 4;
    p.modes[0] = {1.0f, 0.85f, 0.92f, 0.0f};
    p.modes[1] = {secondRatio, 0.62f, 0.58f, 0.45f};
    p.modes[2] = {2.32f, 0.28f, 0.35f, 1.2f};
    p.modes[3] = {3.75f, 0.17f, 0.22f, 2.3f};
    p.harmonicMix = 0.95f;
    p.modalMix = 0.79f;
    p.pitchFastSt = 2.1f;
    p.pitchFastTauMs = 12.0f;
    p.pitchSlowSt = 0.8f;
    p.pitchSlowTauMs = 60.0f;
    p.bodyCoupling = 0.15f;
    p.shellFreqRatio = secondRatio;
    p.transientLevel = slap;
    p.transientDecayMs = 2.8f;
    p.transientCutoffHz = cutoffHz * 0.64f;
    p.noiseLowHz = 680.0f;
    p.noiseMidHz = 1800.0f;
    p.noiseHighHz = 4600.0f;
    p.noiseDecayMs = 22.0f;
    p.noiseMix = slap * 0.32f;
    return p;
}

inline DrumPreset makeSnare(int id, const char* name, float baseHz, float attackMs,
                            float decayMs, float noiseMix, float cutoffHz) noexcept {
    DrumPreset p = makeHead(id, name, MachineId::TR707, VoiceFamily::Snare, baseHz, 1.39f,
                           attackMs, decayMs, cutoffHz, 0.45f, ChokeGroup::SharedVoice2);
    p.pitchFastSt = 1.7f;
    p.noiseMix = noiseMix;
    p.noiseDecayMs = decayMs * 0.91f;
    p.noiseLowHz = 880.0f;
    p.noiseMidHz = 2480.0f;
    p.noiseHighHz = 5650.0f;
    p.noiseHighGain = 0.72f;
    p.epromGateMs = 165.0f;
    return p;
}

inline DrumPreset makeMetal(int id, const char* name, MachineId machine,
                            float baseHz, float attackMs, float decayMs, float cutoffHz,
                            float noiseMix, ChokeGroup choke) noexcept {
    const bool cymbal = choke != ChokeGroup::HiHat;
    DrumPreset p = makeVoice(id, name, machine, VoiceFamily::CymbalHiHat, baseHz,
                            attackMs, decayMs, cutoffHz, choke, cymbal);
    p.modalCount = 6;
    p.modes[0] = {1.0f, 0.84f, 1.0f, 0.0f};
    p.modes[1] = {1.29f, 0.67f, 0.85f, 0.6f};
    p.modes[2] = {1.60f, 1.0f, 0.73f, 1.25f};
    p.modes[3] = {1.93f, 0.58f, 0.61f, 1.9f};
    p.modes[4] = {2.18f, 0.66f, 0.54f, 2.3f};
    p.modes[5] = {2.79f, 0.50f, 0.43f, 0.9f};
    p.harmonicMix = 0.62f;
    p.modalMix = 0.88f;
    p.fmIndex = 2.1f;
    p.fmDecayMs = decayMs * 0.48f;
    p.metallicPulse = 0.39f;
    p.cymbalRingMix = cymbal ? 0.42f : 0.0f;
    p.cymbalPlateMix = cymbal ? 0.48f : 0.0f;
    p.noiseLowHz = 2250.0f;
    p.noiseMidHz = 5230.0f;
    p.noiseHighHz = 9900.0f;
    p.noiseMix = noiseMix;
    p.noiseDecayMs = decayMs * 0.85f;
    p.transientLevel = 0.62f;
    p.transientDecayMs = 2.2f;
    p.transientCutoffHz = 9700.0f;
    return p;
}

inline DrumPreset makeBell(int id, const char* name, MachineId machine,
                           float baseHz, float secondRatio, float decayMs, float cutoffHz,
                           float fmIndex, ChokeGroup choke) noexcept {
    DrumPreset p = makeVoice(id, name, machine, VoiceFamily::Metallic, baseHz, 0.55f,
                            decayMs, cutoffHz, choke);
    p.modalCount = 4;
    p.modes[0] = {1.0f, 0.95f, 0.92f, 0.0f};
    p.modes[1] = {secondRatio, 0.65f, 0.68f, 0.8f};
    p.modes[2] = {1.92f, 0.35f, 0.42f, 1.5f};
    p.modes[3] = {3.73f, 0.48f, 0.28f, 2.2f};
    p.fmRatio = secondRatio;
    p.fmIndex = fmIndex;
    p.fmFeedback = 0.08f;
    p.fmMix = 0.82f;
    p.fmDecayMs = decayMs * 0.58f;
    p.transientLevel = 0.5f;
    p.transientCutoffHz = cutoffHz;
    return p;
}

inline DrumPreset makeRattle(int id, const char* name, MachineId machine,
                             float baseHz, float attackMs, float decayMs,
                             float density, float brightness, ChokeGroup choke,
                             bool dedicatedRom = false) noexcept {
    DrumPreset p = makeVoice(id, name, machine, VoiceFamily::Shaker, baseHz, attackMs,
                            decayMs, brightness, choke, dedicatedRom);
    p.modalCount = 4;
    p.modes[0] = {1.0f, 0.9f, 0.75f, 0.0f};
    p.modes[1] = {1.36f, 0.72f, 0.62f, 1.1f};
    p.modes[2] = {1.62f, 0.66f, 0.51f, 1.8f};
    p.modes[3] = {2.03f, 0.56f, 0.42f, 2.4f};
    p.collisionProb = density;
    p.collisionDecayMs = decayMs * 0.72f;
    p.noiseLowHz = baseHz;
    p.noiseMidHz = baseHz * 1.33f;
    p.noiseHighHz = brightness * 0.80f;
    p.noiseLowGain = 0.21f;
    p.noiseMidGain = 1.0f;
    p.noiseHighGain = 1.22f;
    p.noiseMix = 0.76f;
    p.noiseDecayMs = decayMs * 0.77f;
    p.transientLevel = 0.26f;
    p.transientCutoffHz = brightness;
    return p;
}

inline DrumPreset makeWhistle(int id, const char* name, bool isLong) noexcept {
    DrumPreset p = makeVoice(id, name, MachineId::TR727, VoiceFamily::Metallic, 2620.0f,
                            5.0f, isLong ? 434.0f : 330.0f, isLong ? 6600.0f : 5500.0f,
                            ChokeGroup::SharedVoice5);
    p.roland.sourceId = 87;
    p.roland.whistleMix = 1.0f;
    p.roland.longWhistle = isLong ? 1.0f : 0.0f;
    p.modalMix = 0.10f;
    p.fmMix = 1.1f;
    p.fmRatio = 1.0f;
    p.fmIndex = isLong ? 0.20f : 0.16f;
    p.fmFeedback = 0.03f;
    p.noiseLowHz = 2100.0f;
    p.noiseMidHz = 3300.0f;
    p.noiseHighHz = 5100.0f;
    p.noiseMix = 0.028f;
    p.transientLevel = 0.21f;
    p.transientCutoffHz = 4500.0f;
    p.epromGateMs = isLong ? 186.0f : 138.0f;
    return p;
}

} // namespace detail

inline const std::array<DrumPreset, 15>& getTr707Presets() noexcept {
    static const std::array<DrumPreset, 15> presets = [] {
        using namespace detail;
        constexpr auto machine = MachineId::TR707;
        constexpr auto head = VoiceFamily::TomConga;
        std::array<DrumPreset, 15> p{};
        p[0] = makeHead(61, "TR-707 Kick 1", machine, VoiceFamily::Kick, 60.5f, 1.51f,
                        9.0f, 103.0f, 3200.0f, 0.21f, ChokeGroup::SharedVoice1);
        p[1] = makeHead(62, "TR-707 Kick 2", machine, VoiceFamily::Kick, 60.6f, 1.55f,
                        8.5f, 100.0f, 3550.0f, 0.25f, ChokeGroup::SharedVoice1);
        p[1].roland.sourceId = p[0].roland.sourceId;
        p[0].pitchFastSt = 8.0f; p[1].pitchFastSt = 8.7f;
        p[0].pitchFastTauMs = 9.0f; p[1].pitchFastTauMs = 8.1f;
        p[2] = makeSnare(63, "TR-707 Snare 1", 149.3f, 9.5f, 164.0f, 0.72f, 6000.0f);
        p[3] = makeSnare(64, "TR-707 Snare 2", 152.2f, 2.5f, 173.0f, 0.93f, 8350.0f);
        p[4] = makeHead(65, "TR-707 High Tom", machine, head, 154.0f, 1.26f,
                        8.0f, 1050.0f, 5000.0f, 0.31f, ChokeGroup::SharedVoice5);
        p[5] = makeHead(66, "TR-707 Mid Tom", machine, head, 122.0f, 1.25f,
                        10.0f, 1080.0f, 4900.0f, 0.29f, ChokeGroup::Perc);
        p[6] = makeHead(67, "TR-707 Low Tom", machine, head, 98.0f, 1.24f,
                        12.0f, 1030.0f, 4550.0f, 0.26f, ChokeGroup::Cymbal);
        for (size_t i = 4; i <= 6; ++i) {
            p[i].pitchFastSt = 4.0f;
            p[i].pitchFastTauMs = 92.0f;
            p[i].pitchSlowSt = 1.3f;
            p[i].pitchSlowTauMs = 180.0f;
            p[i].epromGateMs = 655.36f;
        }
        p[7] = makeMetal(68, "TR-707 Closed Hi-Hat", machine, 3750.0f, 1.3f, 136.0f,
                         15200.0f, 0.89f, ChokeGroup::HiHat);
        p[8] = makeMetal(69, "TR-707 Open Hi-Hat", machine, 3750.0f, 1.8f, 372.0f,
                         14400.0f, 0.91f, ChokeGroup::HiHat);
        p[8].roland.sourceId = p[7].roland.sourceId;
        p[7].epromGateMs = 130.0f;
        p[8].epromGateMs = 327.68f;
        p[9] = makeVoice(70, "TR-707 Rimshot", machine, VoiceFamily::WoodRim, 943.0f, 1.7f,
                        85.0f, 5500.0f, ChokeGroup::SharedVoice3);
        p[9].modalCount = 4;
        p[9].modes[0] = {0.932f, 0.88f, 0.80f, 0.0f};
        p[9].modes[1] = {1.0f, 0.78f, 0.73f, 0.8f};
        p[9].modes[2] = {1.64f, 0.91f, 0.53f, 1.4f};
        p[9].modes[3] = {2.13f, 0.40f, 0.34f, 2.1f};
        p[9].noiseMix = 0.35f; p[9].noiseDecayMs = 28.0f;
        p[10] = makeVoice(71, "TR-707 Handclap", machine, VoiceFamily::Clap, 1190.0f, 8.0f,
                         194.0f, 7950.0f, ChokeGroup::SharedVoice4);
        p[10].clapOffsetsMs = {0.0f, 6.7f, 13.2f, 22.0f, 0.0f};
        p[10].clapGains = {0.71f, 0.85f, 1.0f, 0.91f, 0.0f};
        p[10].clapBurstDecayMs = 10.0f; p[10].clapTailDecayMs = 200.0f;
        p[10].noiseMix = 0.98f; p[10].noiseLowHz = 1190.0f; p[10].noiseMidHz = 2680.0f;
        p[11] = makeBell(72, "TR-707 Cowbell", machine, 546.0f, 1.153f, 194.0f,
                        6200.0f, 0.72f, ChokeGroup::SharedVoice3);
        p[12] = makeRattle(73, "TR-707 Tambourine", machine, 4669.0f, 7.3f, 238.0f,
                          0.088f, 14200.0f, ChokeGroup::SharedVoice4);
        p[13] = makeMetal(74, "TR-707 Ride Cymbal", machine, 6342.0f, 2.8f, 1260.0f,
                         15200.0f, 0.58f, ChokeGroup::SharedVoice6);
        p[13].modes[1] = {1.068f, 0.75f, 0.83f, 0.6f};
        p[13].modes[2] = {1.366f, 0.76f, 0.72f, 1.6f};
        p[13].modes[3] = {1.578f, 0.70f, 0.61f, 2.1f};
        p[14] = makeMetal(75, "TR-707 Crash Cymbal", machine, 3712.0f, 7.4f, 1810.0f,
                         12200.0f, 0.86f, ChokeGroup::SharedVoice7);
        p[14].modes[4] = {0.119f, 0.47f, 0.73f, 1.3f};
        p[14].modes[5] = {0.137f, 0.36f, 0.65f, 2.7f};

        // Voice-specific calibration against the reference recordings.

        // Kick 1
        p[0].attackMs = 14.5656f; p[0].noiseMix = 0.15053f; p[0].electronics.filterCutoffHz = 2080.0f;
        p[0].melEqDb = {3.0f, 0.0f, 3.0f, 0.0f, 0.0f, -2.0f, -2.0f, 0.0f, 6.0f, 6.0f};

        // Kick 2
        p[1].decayMs = 116.0f; p[1].noiseDecayMs = 25.52f; p[1].attackMs = 11.56f;
        p[1].electronics.filterCutoffHz = 2307.5f;
        p[1].melEqDb = {6.0f, 0.0f, 6.0f, 0.0f, 0.0f, 0.0f, -2.0f, -2.0f, 6.0f, 6.0f};
        p[1].noiseMix = 0.112f;

        // Snare 1
        p[2].decayMs = 287.00001f; p[2].noiseDecayMs = 261.17001f; p[2].epromGateMs = 132.0f;
        p[2].attackMs = 5.396f; p[2].noiseMix = 1.152f; p[2].harmonicMix = 0.6175f;
        p[2].electronics.filterCutoffHz = 13204.8f;
        p[2].melEqDb = {0.0f, 0.0f, 0.0f, -6.5f, -2.5f, -6.5f, 2.0f, 2.0f, 0.0f, 0.0f};

        // Snare 2
        p[3].decayMs = 226.76839f; p[3].noiseDecayMs = 206.35925f; p[3].epromGateMs = 132.0f;
        p[3].noiseMix = 1.1904f; p[3].baseFreqHz = 147.634f; p[3].pitchFastSt = 2.754f;
        p[3].pitchFastTauMs = 19.44f; p[3].harmonicMix = 0.779f; p[3].electronics.filterCutoffHz = 12024.0f;
        p[3].melEqDb = {0.0f, 0.0f, 0.0f, -2.5f, -2.5f, -2.5f, 0.0f, 0.0f, 0.0f, 0.0f};

        // High Tom
        p[4].decayMs = 1470.0f; p[4].noiseDecayMs = 49.28f; p[4].attackMs = 3.2f; p[4].baseFreqHz = 149.84f;
        p[4].pitchFastSt = 4.21f; p[4].pitchFastTauMs = 47.62f; p[4].electronics.filterCutoffHz = 3250.0f;
        p[4].pitchSlowSt = 3.44f; p[4].pitchSlowTauMs = 147.44f;
        p[4].roland.strikes = {{{268, .14f, 11, 516}, {430, .12f, 10, 272}}};
        p[4].melEqDb = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, -2.0f, -6.0f, -4.0f, 3.0f, 3.0f};
        p[4].modes[1].amplitude = 0.46f; p[4].modes[2].amplitude = 0.3f; p[4].modes[3].amplitude = 0.43f;

        // Mid Tom
        p[5].decayMs = 1512.0f; p[5].noiseDecayMs = 49.28f; p[5].attackMs = 4.0f; p[5].baseFreqHz = 114.46f;
        p[5].pitchFastSt = 4.96f; p[5].pitchFastTauMs = 48.45f; p[5].harmonicMix = 1.216f;
        p[5].pitchSlowSt = 3.28f; p[5].pitchSlowTauMs = 265.57f;
        p[5].roland.strikes = {{{200, .14f, 15, 665}, {323, .13f, 15, 340}}};
        p[5].electronics.filterCutoffHz = 3185.0f;
        p[5].melEqDb = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, -2.0f, -4.0f, -2.0f, 3.0f, 3.0f};

        // Low Tom
        p[6].decayMs = 1442.0f; p[6].noiseDecayMs = 49.28f; p[6].attackMs = 4.8f; p[6].baseFreqHz = 92.88f;
        p[6].melEqDb = {3.0f, 3.0f, 3.0f, 0.0f, 0.0f, 0.0f, -2.0f, -2.0f, 0.0f, 3.0f};
        p[6].pitchFastSt = 4.43f; p[6].pitchFastTauMs = 10.0f; p[6].modes[1].amplitude = 1.08f;
        p[6].pitchSlowSt = 6.57f; p[6].pitchSlowTauMs = 141.51f;
        p[6].roland.strikes = {{{163, .13f, 17, 869}, {249, .15f, 11, 382}}};
        p[6].modes[2].amplitude = 1.15f; p[6].modes[3].amplitude = 0.43f;
        p[6].electronics.filterCutoffHz = 5278.0f;

        // Closed Hi-Hat
        p[7].roland.strikes = {{{5652, .055f, 5, 65}, {4840, .05f, 7, 95}}};
        p[7].decayMs = 157.76f; p[7].noiseDecayMs = 158.23329f; p[7].epromGateMs = 104.0f;
        p[7].electronics.filterCutoffHz = 18000.0f; p[7].electronics.clockHz = 20000.0f;
        p[7].noiseMix = 1.65f;
        p[7].melEqDb = {-6.0f, -6.0f, -6.0f, 0.0f, 0.0f, 0.0f, -2.0f, -2.0f, 6.0f, 6.0f};

        // Open Hi-Hat
        p[8].roland.strikes = {{{5652, .04675f, 5, 65}, {4840, .0425f, 7, 95}, {3607, .0595f, 100, 385}}};
        p[8].decayMs = 520.8f; p[8].noiseDecayMs = 610.0f; p[8].epromGateMs = 330.0f; p[8].attackMs = 2.448f;
        p[8].electronics.filterCutoffHz = 17000.0f; p[8].noiseMix = 1.05f; p[8].postHpfHz = 460.0f;
        p[8].hatBodyHz = 605.0f; p[8].hatBodyGain = 0.12f; p[8].hatBodyDecayMs = 310.0f;
        p[8].envT1Ms = 32.0f; p[8].envT2Ms = 120.0f; p[8].envT3Ms = 285.0f; p[8].envDb2 = 7.0f;
        p[8].envDb3 = 12.0f; p[8].electronics.clockHz = 12500.0f; p[8].harmonicMix = 1.15f;
        p[8].melEqDb = {-6.0f, -6.0f, -6.0f, 0.0f, 0.0f, 0.0f, -6.0f, -6.0f, 3.0f, 9.0f};
        p[8].noiseMidGain = 0.91f; p[8].noiseHighGain = 0.48f;

        // Rimshot
        p[9].roland.strikes = {{{880, .077f, 5, 114}, {1555, .066f, 9, 176}}};
        p[9].decayMs = 119.0f; p[9].noiseDecayMs = 39.2f; p[9].attackMs = 3.5f; p[9].noiseMix = 0.35f;
        p[9].electronics.filterCutoffHz = 6600.0f;
        p[9].melEqDb = {6.0f, 0.0f, 6.0f, -5.0f, -5.0f, -5.0f, 4.0f, 4.0f, 3.0f, 3.0f};

        // Handclap
        p[10].noiseDecayMs = 77.0f; p[10].noiseMix = 1.2544f; p[10].electronics.filterCutoffHz = 11448.0f;
        p[10].postHpfHz = 620.0f; p[10].clapTailDecayMs = 260.0f;
        p[10].melEqDb = {0.0f, 0.0f, 0.0f, 5.0f, 5.0f, 5.0f, -2.0f, -2.0f, 3.0f, 3.0f};
        for (auto& offsetMs : p[10].clapOffsetsMs) offsetMs *= 1.1f;

        // Cowbell
        p[11].decayMs = 210.09881f; p[11].noiseDecayMs = 119.12819f; p[11].fmIndex = 1.52928f;
        p[11].melEqDb = {-6.0f, -6.0f, 0.0f, 0.0f, 0.0f, -2.0f, 0.0f, 2.0f, 0.0f, 0.0f};
        p[11].fmRatio = 1.9f;

        // Tambourine
        p[12].roland.strikes = {{{4669, .14f, 11, 204}, {6459, .07f, 27, 342}}};
        p[12].decayMs = 276.08f; p[12].attackMs = 4.964f; p[12].electronics.filterCutoffHz = 17040.0f;
        p[12].electronics.clockHz = 20000.0f; p[12].postHpfHz = 460.0f;
        p[12].melEqDb = {-6.0f, -6.0f, -6.0f, -10.0f, -10.0f, -10.0f, 2.0f, 2.0f, 6.0f, 6.0f};

        // Ride Cymbal
        p[13].roland.strikes = {{{3378, .0825f, 51, 2600}, {6786, .077f, 43, 1957}, {8664, .066f, 35, 1486}}};
        p[13].decayMs = 1660.0f; p[13].noiseDecayMs = 1411.0f; p[13].attackMs = 5.5f;
        p[13].noiseMix = 1.2f; p[13].harmonicMix = 0.5f; p[13].noiseMidHz = 4100.0f; p[13].noiseMidGain = 0.68f;
        p[13].cymbalRingMix = 0.5124f; p[13].cymbalPlateMix = 0.76f;
        p[13].postHpfHz = 340.0f; p[13].envT1Ms = 45.0f; p[13].envT2Ms = 180.0f; p[13].envDb1 = -6.0f;
        p[13].envDb2 = -4.2f; p[13].envDb3 = -1.8f;
        p[13].melEqDb = {-3.0f, -3.0f, -3.0f, 2.5f, 2.5f, 2.5f, -4.0f, -4.0f, 0.0f, 0.0f};

        // Crash Cymbal
        p[14].roland.strikes = {{{442, .12f, 12, 700}, {508, .13f, 11, 660}, {3712, .10f, 173, 2200}}};
        p[14].baseFreqHz = 3900.0f; p[14].harmonicMix = 0.28f; p[14].noiseMix = 0.58f;
        p[14].decayMs = 2800.0f; p[14].noiseDecayMs = 2380.0f; p[14].attackMs = 10.064f;
        p[14].cymbalPlateMix = 0.5856f; p[14].electronics.filterCutoffHz = 14640.0f;
        p[14].postHpfHz = 420.0f; p[14].envT1Ms = 45.0f; p[14].envT2Ms = 180.0f; p[14].envDb1 = -6.0f;
        p[14].envDb2 = -4.2f; p[14].envDb3 = -2.8f;
        p[14].melEqDb = {0.0f, 0.0f, 0.0f, 2.5f, 2.5f, 2.5f, 0.0f, 0.0f, 3.0f, 3.0f};
        p[14].noiseMidGain = 1.36f; p[14].noiseHighGain = 1.28f; p[14].eqHighHz = 4800.0f;
        p[14].eqHighDb = -4.0f;
        return p;
    }();
    return presets;
}

inline const std::array<DrumPreset, 15>& getTr727Presets() noexcept {
    static const std::array<DrumPreset, 15> presets = [] {
        using namespace detail;
        constexpr auto machine = MachineId::TR727;
        constexpr auto head = VoiceFamily::TomConga;
        std::array<DrumPreset, 15> p{};
        p[0] = makeHead(76, "TR-727 High Bongo", machine, head, 733.0f, 2.26f,
                        2.4f, 147.0f, 5900.0f, 0.89f, ChokeGroup::SharedVoice1);
        p[1] = makeHead(77, "TR-727 Low Bongo", machine, head, 265.0f, 1.65f,
                        1.7f, 258.0f, 5050.0f, 0.56f, ChokeGroup::SharedVoice1);
        p[2] = makeHead(78, "TR-727 Muted High Conga", machine, head, 602.0f, 1.28f,
                        4.0f, 151.0f, 4200.0f, 0.68f, ChokeGroup::SharedVoice2);
        p[3] = makeHead(79, "TR-727 Open High Conga", machine, head, 324.0f, 1.54f,
                        2.6f, 251.0f, 4600.0f, 0.53f, ChokeGroup::SharedVoice2);
        p[4] = makeHead(80, "TR-727 Low Conga", machine, head, 215.0f, 1.70f,
                        4.2f, 473.0f, 4450.0f, 0.39f, ChokeGroup::Cymbal);
        p[5] = makeHead(81, "TR-727 High Timbale", machine, head, 360.0f, 1.42f,
                        0.48f, 1080.0f, 7500.0f, 0.91f, ChokeGroup::Perc);
        p[6] = makeHead(82, "TR-727 Low Timbale", machine, head, 285.0f, 1.96f,
                        0.61f, 1110.0f, 6300.0f, 0.79f, ChokeGroup::HiHat);
        p[5].modes[2] = {0.518f, 0.76f, 0.87f, 1.3f};
        p[6].modes[2] = {0.536f, 0.85f, 0.91f, 1.7f};
        p[7] = makeBell(83, "TR-727 High Agogo", machine, 1431.0f, 1.85f, 207.0f,
                        8200.0f, 1.3f, ChokeGroup::SharedVoice3);
        p[8] = makeBell(84, "TR-727 Low Agogo", machine, 1058.0f, 1.61f, 238.0f,
                        9100.0f, 2.1f, ChokeGroup::SharedVoice3);
        p[9] = makeRattle(85, "TR-727 Cabasa", machine, 5100.0f, 25.0f, 121.0f,
                         0.090f, 12800.0f, ChokeGroup::SharedVoice4);
        p[10] = makeRattle(86, "TR-727 Maracas", machine, 6050.0f, 1.5f, 145.0f,
                          0.132f, 15000.0f, ChokeGroup::SharedVoice4);
        p[11] = makeWhistle(87, "TR-727 Short Whistle", false);
        p[12] = makeWhistle(88, "TR-727 Long Whistle", true);
        p[13] = makeRattle(89, "TR-727 Quijada", machine, 1731.0f, 4.1f, 1550.0f,
                          0.028f, 9700.0f, ChokeGroup::SharedVoice6, true);
        p[13].modes[0] = {0.438f, 0.78f, 0.78f, 0.0f};
        p[13].collisionDecayMs = 510.0f;
        p[13].noiseMix = 0.57f;
        p[14] = makeMetal(90, "TR-727 Star Chime", machine, 3365.0f, 41.0f, 1610.0f,
                         15600.0f, 0.45f, ChokeGroup::SharedVoice7);
        p[14].modes[1] = {1.023f, 0.59f, 0.72f, 0.65f};
        p[14].modes[2] = {2.426f, 1.0f, 0.92f, 1.35f};
        p[14].modes[3] = {2.438f, 0.69f, 0.84f, 2.1f};
        p[14].modes[4] = {3.254f, 0.57f, 0.62f, 1.7f};
        p[14].cymbalPlateMix = 0.64f;
        p[14].cymbalRingMix = 0.24f;

        // Voice-specific calibration against the reference recordings.

        // High Bongo
        p[0].roland.strikes = {{{361, .07f, 7, 164}, {1654, .12f, 5, 87}}};
        p[0].decayMs = 170.52f; p[0].noiseDecayMs = 40.832f; p[0].baseFreqHz = 758.655f;
        p[0].harmonicMix = 0.6175f; p[0].electronics.filterCutoffHz = 4897.0f;
        p[0].melEqDb = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 2.0f, 6.0f, 4.0f, 0.0f, 0.0f};
        p[0].modes[1].amplitude = 1.08f; p[0].modes[2].amplitude = 1.15f; p[0].modes[3].amplitude = 0.16f;

        // Low Bongo
        p[1].roland.strikes = {{{509, .15f, 11, 554}, {437, .11f, 8, 413}}};
        p[1].decayMs = 255.55383f; p[1].noiseDecayMs = 34.86626f; p[1].harmonicMix = 0.5f;
        p[1].electronics.filterCutoffHz = 3282.5f;
        p[1].melEqDb = {0.0f, 0.0f, 0.0f, -5.0f, 0.0f, -5.0f, -2.0f, -2.0f, 0.0f, 0.0f};
        p[1].modalMix = 0.67f; p[1].noiseMix = 0.2473f; p[1].modes[1].amplitude = 0.46f;
        p[1].modes[2].amplitude = 0.73f;

        // Muted High Conga
        p[2].roland.strikes = {{{770, .19f, 5, 58}, {537, .12f, 5, 93}}};
        p[2].noiseDecayMs = 30.272f; p[2].baseFreqHz = 650.16f; p[2].pitchFastSt = 2.772f;
        p[2].pitchFastTauMs = 15.84f; p[2].electronics.filterCutoffHz = 5040.0f;
        p[2].melEqDb = {6.0f, 6.0f, 6.0f, -2.5f, -2.5f, -2.5f, 0.0f, 0.0f, 0.0f, 0.0f};
        p[2].modalMix = 0.67f; p[2].harmonicMix = 0.77f; p[2].modes[1].amplitude = 1.08f;
        p[2].modes[2].amplitude = 1.15f; p[2].modes[3].amplitude = 0.16f;

        // Open High Conga
        p[3].roland.strikes = {{{250, .08f, 18, 315}, {756, .065f, 7, 188}}};
        p[3].decayMs = 243.55509f; p[3].attackMs = 3.536f; p[3].harmonicMix = 0.5f;
        p[3].electronics.filterCutoffHz = 2571.4f;
        p[3].melEqDb = {3.0f, 3.0f, 3.0f, 0.0f, 0.0f, -2.0f, -6.0f, -4.0f, 0.0f, 0.0f};
        p[3].modalMix = 0.67f; p[3].noiseMix = 0.23405f; p[3].modes[1].amplitude = 0.46f;
        p[3].modes[2].amplitude = 0.73f; p[3].modes[3].amplitude = 0.16f; p[3].noiseDecayMs = 35.2f;

        // Low Conga
        p[4].roland.strikes = {{{365, .07f, 7, 594}, {544, .045f, 5, 478}}};
        p[4].decayMs = 527.47862f; p[4].noiseDecayMs = 23.14518f; p[4].attackMs = 7.5f;
        p[4].pitchFastSt = 2.772f; p[4].pitchFastTauMs = 15.84f; p[4].harmonicMix = 0.77f;
        p[4].electronics.filterCutoffHz = 2082.6f;
        p[4].melEqDb = {6.0f, 6.0f, 6.0f, 0.0f, 0.0f, 0.0f, -4.0f, -4.0f, 3.0f, 3.0f};
        p[4].modalMix = 1.1f;

        // High Timbale
        p[5].roland.strikes = {{{186.4f, .20f, 13, 559}, {510.7f, .12f, 15, 1657}, {872, .14f, 7, 853}}};
        p[5].decayMs = 1313.18608f; p[5].attackMs = 0.192f; p[5].electronics.filterCutoffHz = 4875.0f;
        p[5].melEqDb = {6.0f, 6.0f, 6.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 6.0f, 6.0f};

        // Low Timbale
        p[6].roland.strikes = {{{152.8f, .16f, 16, 732}, {558, .13f, 18, 878}, {727, .12f, 25, 974}}};
        p[6].decayMs = 1240.33605f; p[6].noiseDecayMs = 24.58324f; p[6].electronics.filterCutoffHz = 4095.0f;
        p[6].melEqDb = {0.0f, 0.0f, 0.0f, 4.5f, 4.5f, -1.5f, -8.0f, -4.0f, 0.0f, 0.0f};
        p[6].modes[1].amplitude = 1.08f; p[6].modes[2].amplitude = 0.73f; p[6].modes[3].amplitude = 0.16f;
        p[6].eq1Hz = 360.0f; p[6].eq1Db = 4.0f; p[6].eq1Q = 1.6f;

        // High Agogo
        p[7].roland.strikes = {{{5307, .14f, 3, 84}, {2639, .055f, 3, 271}}};
        p[7].baseFreqHz = 1316.52f; p[7].fmIndex = 1.794f; p[7].electronics.filterCutoffHz = 9840.0f;
        p[7].melEqDb = {-6.0f, -6.0f, -6.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};

        // Low Agogo
        p[8].roland.strikes = {{{1094, .13f, 3, 235}, {4052, .10f, 3, 351}}};
        p[8].fmIndex = 2.08656f; p[8].electronics.filterCutoffHz = 10920.0f;
        p[8].melEqDb = {-6.0f, -6.0f, -6.0f, -5.0f, -5.0f, -5.0f, 4.0f, 4.0f, 0.0f, 0.0f};
        p[8].fmRatio = 1.9f;

        // Cabasa
        p[9].decayMs = 169.4f; p[9].attackMs = 34.0f; p[9].electronics.filterCutoffHz = 15360.0f;
        p[9].electronics.clockHz = 20000.0f; p[9].postHpfHz = 2200.0f;
        p[9].noiseMix = 0.5f; p[9].noiseMidHz = 8800.0f; p[9].noiseMidGain = 0.85f; p[9].noiseHighGain = 1.1f;
        p[9].modalMix = 1.3f;
        p[9].melEqDb = {-6.0f, -6.0f, -6.0f, -7.5f, -2.5f, -7.5f, 2.0f, 2.0f, 4.0f, 4.0f};

        // Maracas
        p[10].attackMs = 2.5f; p[10].decayMs = 155.0f; p[10].noiseDecayMs = 100.0f;
        p[10].noiseMix = 0.25f; p[10].noiseMidHz = 10200.0f; p[10].noiseMidGain = 1.3f; p[10].noiseHighGain = 1.25f;
        p[10].electronics.filterCutoffHz = 18000.0f; p[10].electronics.clockHz = 24000.0f; p[10].postHpfHz = 250.0f;
        p[10].melEqDb = {-6.0f, -6.0f, -6.0f, -5.0f, -5.0f, -5.0f, 6.0f, 6.0f, 6.0f, 6.0f};
        p[10].eqHighHz = 4800.0f; p[10].eqHighDb = -4.0f;

        // Short Whistle
        p[11].fmMix = 0.95f; p[11].noiseMix = 0.025f;
        p[11].envT0Ms = 12.0f; p[11].envT1Ms = 22.0f; p[11].envT2Ms = 71.76f; p[11].envT3Ms = 132.48f;
        p[11].envDb2 = -1.0f; p[11].envDb3 = -4.0f;
        p[11].melEqDb = {0.0f, 0.0f, 0.0f, 2.5f, 2.5f, 2.5f, -2.0f, -2.0f, 0.0f, 0.0f};

        // Long Whistle
        p[12].attackMs = 4.0f; p[12].epromGateMs = 266.0f;
        p[12].fmIndex = 0.05f; p[12].noiseMix = 0.01f; p[12].transientLevel = 0.18f;
        p[12].electronics.filterCutoffHz = 5500.0f; p[12].postHpfHz = 100.0f;
        p[12].envT1Ms = 24.0f; p[12].envT2Ms = 120.0f; p[12].envT3Ms = 253.0f; p[12].envDb3 = -2.0f;
        p[12].melEqDb = {-3.0f, -3.0f, -3.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};

        // Quijada
        p[13].roland.toothDepth = 0.78f;
        p[13].roland.strikes = {{{765, .10f, 7, 2000}, {1740, .07f, 6, 2350}, {3900, .07f, 25, 1800}}};
        p[13].decayMs = 2370.04009f; p[13].noiseDecayMs = 1920.0f; p[13].noiseMix = 0.73f;
        p[13].electronics.filterCutoffHz = 8051.0f; p[13].postHpfHz = 620.0f; p[13].envT1Ms = 45.0f;
        p[13].envT2Ms = 180.0f; p[13].envT3Ms = 760.0f; p[13].envDb1 = -8.0f; p[13].envDb2 = -5.0f;
        p[13].melEqDb = {-6.0f, -6.0f, -6.0f, 0.0f, 0.0f, 0.0f, 0.0f, 2.0f, 0.0f, 0.0f};

        // Star Chime
        p[14].roland.strikes = {{{8170, .17f, 17, 1750}, {3365, .14f, 41, 2000}, {10952, .08f, 145, 1460}}};
        p[14].decayMs = 2150.0f; p[14].noiseDecayMs = 1690.0f; p[14].attackMs = 60.0f;
        p[14].noiseMix = 0.72f; p[14].cymbalPlateMix = 0.05f; p[14].electronics.filterCutoffHz = 18000.0f;
        p[14].noiseMidHz = 4150.0f; p[14].noiseMidGain = 1.25f; p[14].noiseHighGain = 0.48f;
        p[14].noiseLowHz = 3150.0f; p[14].noiseLowGain = 0.68f;
        p[14].noiseHighHz = 13500.0f; p[14].postHpfHz = 910.0f;
        p[14].melEqDb = {-6.0f, -6.0f, -6.0f, 5.0f, 5.0f, 5.0f, -6.0f, -6.0f, 1.0f, 1.0f};
        return p;
    }();
    return presets;
}

} // namespace vde::machines::roland
