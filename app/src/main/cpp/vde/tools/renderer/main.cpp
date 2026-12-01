#include "engine/VintageDrumEngine.hpp"
#include "presets/PresetRegistry.hpp"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <iostream>
#include <memory>
#include <string>
#include <utility>
#include <vector>

namespace {

bool writeWavPcm16(const std::string& path,
                   const std::vector<float>& left,
                   const std::vector<float>& right,
                   uint32_t sampleRate,
                   bool stereo) {
    const size_t frames = std::min(left.size(), right.size());
    const uint16_t channels = stereo ? 2u : 1u;
    const uint16_t bitsPerSample = 16u;
    const uint32_t byteRate = sampleRate * static_cast<uint32_t>(channels) * static_cast<uint32_t>(bitsPerSample / 8u);
    const uint16_t blockAlign = static_cast<uint16_t>(channels * (bitsPerSample / 8u));
    const uint32_t dataSize = static_cast<uint32_t>(frames * static_cast<size_t>(blockAlign));
    const uint32_t riffSize = 36u + dataSize;

    std::ofstream out(path, std::ios::binary);
    if (!out) return false;

    auto writeU16 = [&](uint16_t v) {
        char b[2] = {static_cast<char>(v & 0xFFu), static_cast<char>((v >> 8u) & 0xFFu)};
        out.write(b, 2);
    };
    auto writeU32 = [&](uint32_t v) {
        char b[4] = {
            static_cast<char>(v & 0xFFu),
            static_cast<char>((v >> 8u) & 0xFFu),
            static_cast<char>((v >> 16u) & 0xFFu),
            static_cast<char>((v >> 24u) & 0xFFu)
        };
        out.write(b, 4);
    };
    auto toI16 = [](float x) -> int16_t {
        const float c = vde::clampf(vde::sanitizeFinite(x), -1.0f, 1.0f);
        const long v = std::lrintf(c * 32767.0f);
        return static_cast<int16_t>(std::max(-32768L, std::min(32767L, v)));
    };

    out.write("RIFF", 4);
    writeU32(riffSize);
    out.write("WAVE", 4);
    out.write("fmt ", 4);
    writeU32(16u);
    writeU16(1u); // PCM
    writeU16(channels);
    writeU32(sampleRate);
    writeU32(byteRate);
    writeU16(blockAlign);
    writeU16(bitsPerSample);
    out.write("data", 4);
    writeU32(dataSize);

    for (size_t i = 0; i < frames; ++i) {
        if (stereo) {
            const int16_t l = toI16(left[i]);
            const int16_t r = toI16(right[i]);
            writeU16(static_cast<uint16_t>(l));
            writeU16(static_cast<uint16_t>(r));
        } else {
            const int16_t m = toI16(0.5f * (left[i] + right[i]));
            writeU16(static_cast<uint16_t>(m));
        }
    }
    return static_cast<bool>(out);
}

const char* machineName(vde::MachineId m) {
    switch (m) {
        case vde::MachineId::DMX:  return "DMX";
        case vde::MachineId::LM2:  return "LM-2";
        case vde::MachineId::R100: return "R-100";
    }
    return "UNK";
}

const char* familyName(vde::VoiceFamily f) {
    switch (f) {
        case vde::VoiceFamily::Kick:        return "Kick";
        case vde::VoiceFamily::Snare:       return "Snare";
        case vde::VoiceFamily::TomConga:    return "TomConga";
        case vde::VoiceFamily::CymbalHiHat: return "CymbalHiHat";
        case vde::VoiceFamily::Clap:        return "Clap";
        case vde::VoiceFamily::Metallic:    return "Metallic";
        case vde::VoiceFamily::Shaker:      return "Shaker";
        case vde::VoiceFamily::WoodRim:     return "WoodRim";
    }
    return "Other";
}

std::string sanitizeSlug(const char* name) {
    std::string s;
    for (const char* p = name; p != nullptr && *p != '\0'; ++p) {
        const unsigned char c = static_cast<unsigned char>(*p);
        if ((c >= 'A' && c <= 'Z')) {
            s.push_back(static_cast<char>(c - 'A' + 'a'));
        } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
            s.push_back(static_cast<char>(c));
        } else if (!s.empty() && s.back() != '_') {
            s.push_back('_');
        }
    }
    while (!s.empty() && s.back() == '_') s.pop_back();
    return s;
}

/** Clamps and sanitizes all ModernParams identically to VintageDrumEngine::applyModernParam(). */
void sanitizeModernParams(vde::ModernParams& m) {
    m.pitchSemitones    = vde::clampf(vde::sanitizeFinite(m.pitchSemitones),    -48.0f, 48.0f);
    m.attackMs          = vde::clampf(vde::sanitizeFinite(m.attackMs),            0.0f, 200.0f);
    m.decayScale        = vde::clampf(vde::sanitizeFinite(m.decayScale),          0.05f, 6.0f);
    m.sustainLevel      = vde::clampf(vde::sanitizeFinite(m.sustainLevel),        0.0f, 1.0f);
    m.releaseMs         = vde::clampf(vde::sanitizeFinite(m.releaseMs),           1.0f, 2000.0f);
    m.pitchEnvSemitones = vde::clampf(vde::sanitizeFinite(m.pitchEnvSemitones), -48.0f, 48.0f);
    m.transientShaper   = vde::clampf(vde::sanitizeFinite(m.transientShaper),    -1.0f, 1.0f);
    m.noiseLevel        = vde::clampf(vde::sanitizeFinite(m.noiseLevel),          0.0f, 2.0f);
    m.modalBalance      = vde::clampf(vde::sanitizeFinite(m.modalBalance),        0.0f, 2.0f);
    m.harmonicBalance   = vde::clampf(vde::sanitizeFinite(m.harmonicBalance),     0.0f, 2.0f);
    m.fmAmount          = vde::clampf(vde::sanitizeFinite(m.fmAmount),            0.0f, 2.0f);
    m.resonance         = vde::clampf(vde::sanitizeFinite(m.resonance),           0.0f, 1.0f);
    m.damping           = vde::clampf(vde::sanitizeFinite(m.damping),             0.0f, 1.0f);
    m.saturation        = vde::clampf(vde::sanitizeFinite(m.saturation),          0.0f, 1.0f);
    m.softClip          = vde::clampf(vde::sanitizeFinite(m.softClip),            0.0f, 1.0f);
    m.hardClip          = vde::clampf(vde::sanitizeFinite(m.hardClip),            0.0f, 1.0f);
    const float bd      = vde::sanitizeFinite(m.bitDepth);
    m.bitDepth          = (bd < 4.0f) ? 0.0f : vde::clampf(bd, 4.0f, 24.0f);
    const float clk     = vde::sanitizeFinite(m.clockHz);
    m.clockHz           = (clk < 100.0f) ? 0.0f : vde::clampf(clk, 2000.0f, 96000.0f);
    m.pan               = vde::clampf(vde::sanitizeFinite(m.pan),                -1.0f, 1.0f);
    m.stereoWidth       = vde::clampf(vde::sanitizeFinite(m.stereoWidth),         0.0f, 1.0f);
    m.velocitySens      = vde::clampf(vde::sanitizeFinite(m.velocitySens),        0.0f, 1.0f);
    m.glideMs           = vde::clampf(vde::sanitizeFinite(m.glideMs),             0.0f, 250.0f);
    m.morphAmount       = vde::clampf(vde::sanitizeFinite(m.morphAmount),         0.0f, 1.0f);
    m.layerMix          = vde::clampf(vde::sanitizeFinite(m.layerMix),            0.0f, 1.0f);
}

bool applyParamById(vde::ModernParams& modern, int pid, float rawVal) {
    if (!std::isfinite(rawVal)) return false;
    switch (pid) {
        case 0:  modern.pitchSemitones    = rawVal; return true;
        case 1:  modern.attackMs          = rawVal; return true;
        case 2:  modern.decayScale        = rawVal; return true;
        case 3:  modern.sustainLevel      = rawVal; return true;
        case 4:  modern.releaseMs         = rawVal; return true;
        case 5:  modern.pitchEnvSemitones = rawVal; return true;
        case 6:  modern.transientShaper   = rawVal; return true;
        case 7:  modern.noiseLevel        = rawVal; return true;
        case 8:  modern.modalBalance      = rawVal; return true;
        case 9:  modern.harmonicBalance   = rawVal; return true;
        case 10: modern.fmAmount          = rawVal; return true;
        case 11: modern.resonance         = rawVal; return true;
        case 12: modern.damping           = rawVal; return true;
        case 13: modern.saturation        = rawVal; return true;
        case 14: modern.softClip          = rawVal; return true;
        case 15: modern.hardClip          = rawVal; return true;
        case 16: modern.bitDepth          = rawVal; return true;
        case 17: modern.clockHz           = rawVal; return true;
        case 18: modern.reverse           = (rawVal >= 0.5f); return true;
        case 19: modern.pan               = rawVal; return true;
        case 20: modern.stereoWidth       = rawVal; return true;
        case 21: modern.velocitySens      = rawVal; return true;
        case 22: modern.glideMs           = rawVal; return true;
        case 23: modern.morphAmount       = rawVal; return true;
        case 24: modern.morphTargetId     = static_cast<int>(std::lrintf(rawVal)); return true;
        case 25: modern.layerMix          = rawVal; return true;
        case 26: modern.layerPresetId     = static_cast<int>(std::lrintf(rawVal)); return true;
        case 27: modern.bypassElectronics = (rawVal >= 0.5f); return true;
        default: return false;
    }
}

/**
 * Minimal JSON key:value parser for compact optimization override files
 * (flat JSON or optimize_preset.py output containing "optimized_params": {...}).
 * Supports numbers and JSON booleans (true/false); strictly ignores non-scalar fields.
 */
bool parseFlatJsonParams(const std::string& path, vde::ModernParams& params) {
    std::ifstream in(path);
    if (!in) return false;
    std::string content((std::istreambuf_iterator<char>(in)), std::istreambuf_iterator<char>());

    // Locate `"key" <whitespace> : <whitespace>` to avoid false matches inside string values
    auto findValueStart = [&](const char* key) -> size_t {
        const std::string needle = std::string("\"") + key + "\"";
        size_t searchFrom = 0;
        while (true) {
            const size_t pos = content.find(needle, searchFrom);
            if (pos == std::string::npos) return std::string::npos;
            size_t idx = pos + needle.size();
            while (idx < content.size() && std::isspace(static_cast<unsigned char>(content[idx]))) {
                ++idx;
            }
            if (idx < content.size() && content[idx] == ':') {
                ++idx;
                while (idx < content.size() && std::isspace(static_cast<unsigned char>(content[idx]))) {
                    ++idx;
                }
                return idx;
            }
            searchFrom = pos + needle.size();
        }
    };

    auto extractFloat = [&](const char* key, float& target) {
        const size_t valPos = findValueStart(key);
        if (valPos == std::string::npos) return;
        const char* start = content.c_str() + valPos;
        char* endPtr = nullptr;
        const float val = std::strtof(start, &endPtr);
        if (endPtr != start && std::isfinite(val)) {
            target = val;
        }
    };

    auto extractBool = [&](const char* key, bool& target) {
        const size_t valPos = findValueStart(key);
        if (valPos == std::string::npos) return;
        if (content.compare(valPos, 4, "true") == 0) {
            target = true;
            return;
        }
        if (content.compare(valPos, 5, "false") == 0) {
            target = false;
            return;
        }
        const char* start = content.c_str() + valPos;
        char* endPtr = nullptr;
        const float val = std::strtof(start, &endPtr);
        if (endPtr != start && std::isfinite(val)) {
            target = (val >= 0.5f);
        }
    };

    extractFloat("pitchSemitones",    params.pitchSemitones);
    extractFloat("attackMs",          params.attackMs);
    extractFloat("decayScale",        params.decayScale);
    extractFloat("sustainLevel",      params.sustainLevel);
    extractFloat("releaseMs",         params.releaseMs);
    extractFloat("pitchEnvSemitones", params.pitchEnvSemitones);
    extractFloat("transientShaper",   params.transientShaper);
    extractFloat("noiseLevel",        params.noiseLevel);
    extractFloat("modalBalance",      params.modalBalance);
    extractFloat("harmonicBalance",   params.harmonicBalance);
    extractFloat("fmAmount",          params.fmAmount);
    extractFloat("resonance",         params.resonance);
    extractFloat("damping",           params.damping);
    extractFloat("saturation",        params.saturation);
    extractFloat("softClip",          params.softClip);
    extractFloat("hardClip",          params.hardClip);
    extractFloat("bitDepth",          params.bitDepth);
    extractFloat("clockHz",           params.clockHz);
    extractFloat("pan",               params.pan);
    extractFloat("stereoWidth",       params.stereoWidth);
    extractFloat("velocitySens",      params.velocitySens);
    extractFloat("glideMs",           params.glideMs);
    extractFloat("morphAmount",       params.morphAmount);
    extractFloat("layerMix",          params.layerMix);

    extractBool("reverse",           params.reverse);
    extractBool("bypassElectronics", params.bypassElectronics);

    float morphTargetF = static_cast<float>(params.morphTargetId);
    extractFloat("morphTargetId", morphTargetF);
    params.morphTargetId = static_cast<int>(std::lrintf(morphTargetF));

    float layerIdF = static_cast<float>(params.layerPresetId);
    extractFloat("layerPresetId", layerIdF);
    params.layerPresetId = static_cast<int>(std::lrintf(layerIdF));
    return true;
}

bool parseStyle(const char* v, vde::ModernStyle& out) {
    if (std::strcmp(v, "none") == 0     || std::strcmp(v, "0") == 0) { out = vde::ModernStyle::None;     return true; }
    if (std::strcmp(v, "trap") == 0     || std::strcmp(v, "1") == 0) { out = vde::ModernStyle::Trap;     return true; }
    if (std::strcmp(v, "drill") == 0    || std::strcmp(v, "2") == 0) { out = vde::ModernStyle::Drill;    return true; }
    if (std::strcmp(v, "hoodtrap") == 0 || std::strcmp(v, "3") == 0) { out = vde::ModernStyle::Hoodtrap; return true; }
    if (std::strcmp(v, "phonk") == 0    || std::strcmp(v, "4") == 0) { out = vde::ModernStyle::Phonk;    return true; }
    if (std::strcmp(v, "boombap") == 0  || std::strcmp(v, "5") == 0) { out = vde::ModernStyle::BoomBap;  return true; }
    return false;
}

void printUsage() {
    std::cout
        << "VintageDrumEngine Offline CLI Renderer (100% Sample-Free C++17)\n"
        << "Usage:\n"
        << "  vde_render --list\n"
        << "  vde_render --preset <0..60> --out <file.wav> [options]\n"
        << "  vde_render --batch-all <dir> [options]\n"
        << "Options:\n"
        << "  --sr <44100|48000|88200|96000>          Sample rate (default: 48000)\n"
        << "  --mode <original|modern>                Engine mode (default: original)\n"
        << "  --style <none|trap|drill|hoodtrap|phonk|boombap|0..5>\n"
        << "  --vel <0.05..1.0>                       Velocity (default: 0.95)\n"
        << "  --pan <-1.0..1.0>                       Pan (default: 0.0)\n"
        << "  --seed <uint32>                         Deterministic PRNG seed (default: 1981)\n"
        << "  --duration <sec>                        Max render duration [0.08..8.0] (default: 1.5)\n"
        << "  --stereo <0|1>                          Stereo WAV output (default: 0 = mono)\n"
        << "  --bypass-electronics <0|1>              Anti double-application calibration flag\n"
        << "  --param <id>=<value>                    Set Modern Mode param id [0..27] (overrides JSON)\n"
        << "  --override-json <file.json>             Load compact scalar ModernParams JSON\n";
}

bool renderSingle(vde::VintageDrumEngine& eng,
                  int presetId,
                  vde::EngineMode mode,
                  vde::ModernStyle style,
                  const vde::ModernParams& modern,
                  float vel,
                  float pan,
                  uint32_t seed,
                  float durationSec,
                  bool stereo,
                  const std::string& outPath) {
    const float sr = eng.sampleRate();
    const size_t totalFrames = static_cast<size_t>(std::lrintf(vde::clampf(durationSec, 0.08f, 8.0f) * sr));
    std::vector<float> bufL(totalFrames, 0.0f);
    std::vector<float> bufR(totalFrames, 0.0f);

    eng.reset();
    eng.setModeDirect(mode);
    eng.setModernStyleDirect(style);
    eng.setModernParamsDirect(modern);
    eng.triggerDirect(presetId, vde::clampf(vel, 0.02f, 1.0f), vde::clampf(pan, -1.0f, 1.0f), seed);

    constexpr size_t kBlock = 256u;
    size_t rendered = 0;
    const size_t minFrames = static_cast<size_t>(std::lrintf(sr * 0.05f));
    while (rendered < totalFrames) {
        const size_t chunk = std::min(kBlock, totalFrames - rendered);
        eng.processStereo(bufL.data() + rendered, bufR.data() + rendered, chunk);
        rendered += chunk;
        if (rendered >= minFrames && eng.getActiveVoiceCount() == 0) break;
    }
    bufL.resize(rendered);
    bufR.resize(rendered);
    const uint32_t srU32 = static_cast<uint32_t>(std::lrintf(sr));
    return writeWavPcm16(outPath, bufL, bufR, srU32, stereo);
}

} // namespace

int main(int argc, char** argv) {
    if (argc <= 1) {
        printUsage();
        return 0;
    }

    bool listOnly = false;
    int presetId = 0;
    std::string outPath;
    std::string batchDir;
    std::string overrideJson;
    float sr = 48000.0f;
    vde::EngineMode mode = vde::EngineMode::Original;
    vde::ModernStyle style = vde::ModernStyle::None;
    vde::ModernParams modern{};
    float vel = 0.95f;
    float pan = 0.0f;
    uint32_t seed = 1981u;
    float durationSec = 1.5f;
    bool stereo = false;

    // Defer CLI param/bypass overrides so they always take precedence over --override-json
    bool hasBypassFlag = false;
    bool bypassFlagVal = false;
    std::vector<std::pair<int, float>> cliParams;

    for (int i = 1; i < argc; ++i) {
        const std::string arg = argv[i];
        auto needVal = [&](const char*& outVal) -> bool {
            if (i + 1 >= argc) {
                std::cerr << "Error: missing value for " << arg << "\n";
                return false;
            }
            outVal = argv[++i];
            return true;
        };

        const char* v = nullptr;
        if (arg == "--help" || arg == "-h") {
            printUsage();
            return 0;
        } else if (arg == "--list") {
            listOnly = true;
        } else if (arg == "--preset") {
            if (!needVal(v)) return 1;
            presetId = std::atoi(v);
        } else if (arg == "--out") {
            if (!needVal(v)) return 1;
            outPath = v;
        } else if (arg == "--batch-all") {
            if (!needVal(v)) return 1;
            batchDir = v;
        } else if (arg == "--sr") {
            if (!needVal(v)) return 1;
            sr = std::strtof(v, nullptr);
            if (!std::isfinite(sr) || sr < 8000.0f) {
                std::cerr << "Error: invalid sample rate: " << v << "\n";
                return 1;
            }
        } else if (arg == "--mode") {
            if (!needVal(v)) return 1;
            if (std::strcmp(v, "modern") == 0) {
                mode = vde::EngineMode::Modern;
            } else if (std::strcmp(v, "original") == 0) {
                mode = vde::EngineMode::Original;
            } else {
                std::cerr << "Error: invalid mode (expected original|modern): " << v << "\n";
                return 1;
            }
        } else if (arg == "--style") {
            if (!needVal(v)) return 1;
            if (!parseStyle(v, style)) {
                std::cerr << "Error: invalid style: " << v << "\n";
                return 1;
            }
        } else if (arg == "--vel") {
            if (!needVal(v)) return 1;
            vel = std::strtof(v, nullptr);
            if (!std::isfinite(vel)) { std::cerr << "Error: invalid velocity\n"; return 1; }
        } else if (arg == "--pan") {
            if (!needVal(v)) return 1;
            pan = std::strtof(v, nullptr);
            if (!std::isfinite(pan)) { std::cerr << "Error: invalid pan\n"; return 1; }
        } else if (arg == "--seed") {
            if (!needVal(v)) return 1;
            seed = static_cast<uint32_t>(std::strtoul(v, nullptr, 10));
        } else if (arg == "--duration") {
            if (!needVal(v)) return 1;
            durationSec = std::strtof(v, nullptr);
            if (!std::isfinite(durationSec)) { std::cerr << "Error: invalid duration\n"; return 1; }
        } else if (arg == "--stereo") {
            if (!needVal(v)) return 1;
            stereo = (std::atoi(v) != 0);
        } else if (arg == "--bypass-electronics") {
            if (!needVal(v)) return 1;
            hasBypassFlag = true;
            bypassFlagVal = (std::atoi(v) != 0);
        } else if (arg == "--override-json") {
            if (!needVal(v)) return 1;
            overrideJson = v;
        } else if (arg == "--param") {
            if (!needVal(v)) return 1;
            const std::string kv(v);
            const size_t eq = kv.find('=');
            if (eq == std::string::npos || eq == 0 || eq + 1 >= kv.size()) {
                std::cerr << "Error: --param expects <id>=<value>, got: " << kv << "\n";
                return 1;
            }
            const int pid = std::atoi(kv.substr(0, eq).c_str());
            char* endPtr = nullptr;
            const float pval = std::strtof(kv.substr(eq + 1).c_str(), &endPtr);
            if (endPtr == kv.substr(eq + 1).c_str() || !std::isfinite(pval) || pid < 0 || pid >= 28) {
                std::cerr << "Error: invalid --param entry: " << kv << "\n";
                return 1;
            }
            cliParams.emplace_back(pid, pval);
        } else {
            std::cerr << "Error: unknown argument: " << arg << "\n";
            printUsage();
            return 1;
        }
    }

    if (listOnly) {
        const int n = vde::PresetRegistry::count();
        for (int i = 0; i < n; ++i) {
            const auto& p = vde::PresetRegistry::get(i);
            std::printf("%02d | %-5s | %-11s | choke=%d | %s\n",
                        p.id, machineName(p.machine), familyName(p.family),
                        static_cast<int>(p.chokeGroup), p.name);
        }
        return 0;
    }

    // 1. Load JSON overrides first, then apply explicit CLI --param and --bypass-electronics on top
    if (!overrideJson.empty() && !parseFlatJsonParams(overrideJson, modern)) {
        std::cerr << "Error: failed to read override JSON: " << overrideJson << "\n";
        return 1;
    }
    for (const auto& kv : cliParams) {
        applyParamById(modern, kv.first, kv.second);
    }
    if (hasBypassFlag) {
        modern.bypassElectronics = bypassFlagVal;
    }
    sanitizeModernParams(modern);

    auto engine = std::make_unique<vde::VintageDrumEngine>(sr);

    if (!batchDir.empty()) {
        const int n = vde::PresetRegistry::count();
        for (int i = 0; i < n; ++i) {
            const auto& p = vde::PresetRegistry::get(i);
            char prefix[8];
            std::snprintf(prefix, sizeof(prefix), "%02d_", i);
            const std::string path = batchDir + "/" + prefix + sanitizeSlug(p.name) + ".wav";
            if (!renderSingle(*engine, i, mode, style, modern, vel, pan, seed + static_cast<uint32_t>(i), durationSec, stereo, path)) {
                std::cerr << "Error: failed writing " << path << " (ensure target directory exists)\n";
                return 2;
            }
        }
        std::cout << "Rendered all " << n << " presets to " << batchDir << "\n";
        return 0;
    }

    if (outPath.empty()) {
        std::cerr << "Error: specify --out <file.wav> or --batch-all <dir>\n";
        return 1;
    }
    if (presetId < 0 || presetId >= vde::PresetRegistry::count()) {
        std::cerr << "Error: preset out of range [0.." << (vde::PresetRegistry::count() - 1) << "]\n";
        return 1;
    }
    if (!renderSingle(*engine, presetId, mode, style, modern, vel, pan, seed, durationSec, stereo, outPath)) {
        std::cerr << "Error: failed writing " << outPath << "\n";
        return 2;
    }
    return 0;
}
