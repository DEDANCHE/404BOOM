/**
 * VintageDrumEngine (VDE) — Portable CPU & Memory Footprint Benchmark.
 *
 * Measures:
 *   1. Static memory footprint (sizeof DrumPreset, ModernParams, DrumVoice, VintageDrumEngine, Reverse pool)
 *   2. Real-time audio callback latency (us/block, % CPU vs real-time budget, RT speedup factor)
 *      across:
 *        - Sample rates: 48 kHz and 96 kHz
 *        - Block sizes:  64, 128, and 256 frames
 *        - Polyphony:    1 voice (Kick/Snare/Cymbal), 8 voices, 16 voices, 32 voices (worst case)
 *        - CPU modal budgets: 8 modes (desktop/mobile) vs 4 modes vs 2 modes (embedded MCU)
 *
 * Optional CLI: `vde_bench [--json <out.json>] [--iters <N>]`
 */

#include "engine/VintageDrumEngine.hpp"
#include "presets/PresetRegistry.hpp"

#include <chrono>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <memory>
#include <string>
#include <vector>

namespace {

struct BenchResult {
    std::string label;
    float       sampleRateHz = 48000.0f;
    size_t      blockSize    = 128u;
    int         voices       = 1;
    int         modeBudget   = 8;
    double      avgBlockUs   = 0.0;
    double      budgetUs     = 0.0;
    double      cpuPercent   = 0.0;
    double      rtFactor     = 0.0;
    float       sinkChecksum = 0.0f;
};

BenchResult runScenario(vde::VintageDrumEngine& eng,
                        const std::string& label,
                        float sampleRateHz,
                        size_t blockSize,
                        int voiceCount,
                        int modeBudget,
                        int basePresetId,
                        vde::EngineMode mode,
                        int measuredBlocks) {
    eng.setSampleRate(sampleRateHz);
    eng.reset();
    eng.setCpuModeBudgetDirect(modeBudget);
    eng.setModeDirect(mode);
    if (mode == vde::EngineMode::Modern) {
        eng.setModernStyleDirect(vde::ModernStyle::Trap);
    }

    std::vector<float> bufL(blockSize, 0.0f);
    std::vector<float> bufR(blockSize, 0.0f);

    // Retrigger pool periodically so voices stay genuinely active during measurement
    const int retriggerEvery = 16;
    auto triggerVoices = [&](int iter) {
        for (int v = 0; v < voiceCount; ++v) {
            const int pid = (basePresetId + v * 3) % vde::PresetRegistry::count();
            const float pan = (voiceCount == 1) ? 0.0f : (-0.6f + 1.2f * (static_cast<float>(v) / static_cast<float>(voiceCount)));
            eng.triggerDirect(pid, 0.92f, pan, static_cast<uint32_t>(1981 + iter * 37 + v));
        }
    };

    // Warm-up (instruction cache & branch predictors)
    triggerVoices(0);
    for (int w = 0; w < 16; ++w) {
        eng.processStereo(bufL.data(), bufR.data(), blockSize);
    }

    float checksum = 0.0f;
    double totalUs = 0.0;
    for (int i = 0; i < measuredBlocks; ++i) {
        if ((i % retriggerEvery) == 0) {
            triggerVoices(i + 1);
        }
        const auto t0 = std::chrono::steady_clock::now();
        eng.processStereo(bufL.data(), bufR.data(), blockSize);
        const auto t1 = std::chrono::steady_clock::now();
        totalUs += std::chrono::duration<double, std::micro>(t1 - t0).count();
        checksum += bufL[0] + bufR[blockSize - 1u];
    }

    BenchResult r{};
    r.label        = label;
    r.sampleRateHz = sampleRateHz;
    r.blockSize    = blockSize;
    r.voices       = voiceCount;
    r.modeBudget   = modeBudget;
    r.avgBlockUs   = totalUs / static_cast<double>(measuredBlocks);
    r.budgetUs     = (static_cast<double>(blockSize) / static_cast<double>(sampleRateHz)) * 1.0e6;
    r.cpuPercent   = (r.avgBlockUs / r.budgetUs) * 100.0;
    r.rtFactor     = (r.avgBlockUs > 1.0e-6) ? (r.budgetUs / r.avgBlockUs) : 0.0;
    r.sinkChecksum = checksum;
    return r;
}

bool writeJsonReport(const std::string& path, const std::vector<BenchResult>& results) {
    std::ofstream out(path);
    if (!out) return false;
    out << "{\n"
        << "  \"memory_bytes\": {\n"
        << "    \"DrumPreset\": " << sizeof(vde::DrumPreset) << ",\n"
        << "    \"ModernParams\": " << sizeof(vde::ModernParams) << ",\n"
        << "    \"DrumVoice\": " << sizeof(vde::DrumVoice) << ",\n"
        << "    \"VintageDrumEngine\": " << sizeof(vde::VintageDrumEngine) << ",\n"
        << "    \"reverse_pool_slots\": " << vde::VintageDrumEngine::kReversePoolSlots << ",\n"
        << "    \"max_voices\": " << vde::VintageDrumEngine::kEngineMaxVoices << "\n"
        << "  },\n"
        << "  \"scenarios\": [\n";
    for (size_t i = 0; i < results.size(); ++i) {
        const auto& r = results[i];
        out << "    {"
            << "\"label\": \"" << r.label << "\", "
            << "\"sr\": " << static_cast<int>(r.sampleRateHz) << ", "
            << "\"block\": " << r.blockSize << ", "
            << "\"voices\": " << r.voices << ", "
            << "\"modes\": " << r.modeBudget << ", "
            << "\"avg_us\": " << r.avgBlockUs << ", "
            << "\"budget_us\": " << r.budgetUs << ", "
            << "\"cpu_pct\": " << r.cpuPercent << ", "
            << "\"rt_factor\": " << r.rtFactor
            << "}" << ((i + 1u < results.size()) ? ",\n" : "\n");
    }
    out << "  ]\n}\n";
    return static_cast<bool>(out);
}

} // namespace

int main(int argc, char** argv) {
    std::string jsonPath;
    int measuredBlocks = 400;

    for (int i = 1; i < argc; ++i) {
        if (std::strcmp(argv[i], "--json") == 0 && i + 1 < argc) {
            jsonPath = argv[++i];
        } else if (std::strcmp(argv[i], "--iters") == 0 && i + 1 < argc) {
            const int v = std::atoi(argv[++i]);
            if (v >= 32 && v <= 10000) measuredBlocks = v;
        }
    }

    std::printf("=== VintageDrumEngine CPU & Memory Benchmark ===\n");
    std::printf("Static Memory Footprint (zero dynamic audio-thread allocations):\n");
    const int presetCount = vde::PresetRegistry::count();
    std::printf("  sizeof(DrumPreset)         = %zu bytes (%d presets = %.1f KiB ROM/const)\n",
                sizeof(vde::DrumPreset),
                presetCount,
                static_cast<double>(sizeof(vde::DrumPreset) * static_cast<size_t>(presetCount)) / 1024.0);
    std::printf("  sizeof(ModernParams)       = %zu bytes\n", sizeof(vde::ModernParams));
    std::printf("  sizeof(DrumVoice)          = %zu bytes (%.2f KiB)\n",
                sizeof(vde::DrumVoice), static_cast<double>(sizeof(vde::DrumVoice)) / 1024.0);
    std::printf("  sizeof(VintageDrumEngine)  = %zu bytes (%.2f KiB, %zu voices, %zu reverse slots)\n\n",
                sizeof(vde::VintageDrumEngine),
                static_cast<double>(sizeof(vde::VintageDrumEngine)) / 1024.0,
                vde::VintageDrumEngine::kEngineMaxVoices,
                vde::VintageDrumEngine::kReversePoolSlots);

    auto eng = std::make_unique<vde::VintageDrumEngine>(48000.0f);
    std::vector<BenchResult> results;

    results.push_back(runScenario(*eng, "1v DMX Kick (Orig) 48k/128",    48000.0f, 128u,  1, 8,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "1v LM-2 Snare (Orig) 48k/128",  48000.0f, 128u,  1, 8, 22, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "1v R-100 Crash (Orig) 48k/128", 48000.0f, 128u,  1, 8, 52, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "8v Full Kit (Orig) 48k/64",     48000.0f,  64u,  8, 8,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "8v Full Kit (Orig) 48k/128",    48000.0f, 128u,  8, 8,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "8v Full Kit (Mod/Trap) 48k/128",48000.0f, 128u,  8, 8,  0, vde::EngineMode::Modern,   measuredBlocks));
    results.push_back(runScenario(*eng, "16v Dense Kit (Orig) 48k/128",  48000.0f, 128u, 16, 8,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "32v Max Poly (8 modes) 48k/128",48000.0f, 128u, 32, 8,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "32v Max Poly (4 modes) 48k/128",48000.0f, 128u, 32, 4,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "32v Max Poly (2 modes) 48k/128",48000.0f, 128u, 32, 2,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "8v Full Kit (Orig) 96k/256",    96000.0f, 256u,  8, 8,  0, vde::EngineMode::Original, measuredBlocks));
    results.push_back(runScenario(*eng, "32v Max Poly (8 modes) 96k/256",96000.0f, 256u, 32, 8,  0, vde::EngineMode::Original, measuredBlocks));

    std::printf("%-32s | %7s | %8s | %8s | %7s | %7s\n",
                "Scenario", "SR/Blk", "Avg(us)", "Bdg(us)", "CPU(%)", "RT(x)");
    std::printf("---------------------------------+---------+----------+----------+---------+--------\n");
    float preventOpt = 0.0f;
    for (const auto& r : results) {
        char srBlk[16];
        std::snprintf(srBlk, sizeof(srBlk), "%dk/%zu", static_cast<int>(r.sampleRateHz / 1000.0f), r.blockSize);
        std::printf("%-32s | %7s | %8.2f | %8.1f | %6.2f%% | %6.1fx\n",
                    r.label.c_str(), srBlk, r.avgBlockUs, r.budgetUs, r.cpuPercent, r.rtFactor);
        preventOpt += r.sinkChecksum;
    }
    if (preventOpt == 1.234567e30f) {
        std::printf("sink=%f\n", static_cast<double>(preventOpt));
    }

    if (!jsonPath.empty()) {
        if (writeJsonReport(jsonPath, results)) {
            std::printf("\nBenchmark JSON written to: %s\n", jsonPath.c_str());
        } else {
            std::fprintf(stderr, "Error: failed writing benchmark JSON to %s\n", jsonPath.c_str());
            return 1;
        }
    }
    return 0;
}
