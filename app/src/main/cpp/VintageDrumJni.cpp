#include "vde/vde_c_api.h"
#include "engine/VintageDrumEngine.hpp"
#include <jni.h>
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace {

// Reusable offline pad-render engine pool for Android JNI (never called from Oboe audio thread).
struct VdeOfflineRenderer {
    std::mutex mutex;
    std::unique_ptr<vde::VintageDrumEngine> engine;
    std::vector<float> bufL;
    std::vector<float> bufR;

    void ensureReady(float sampleRateHz) {
        if (!engine) {
            engine = std::make_unique<vde::VintageDrumEngine>(sampleRateHz);
        } else if (std::fabs(engine->sampleRate() - sampleRateHz) > 1.0f) {
            engine->setSampleRate(sampleRateHz);
        }
    }
};

constexpr size_t kRendererPoolSize = 4u;
VdeOfflineRenderer gRendererPool[kRendererPoolSize];
std::atomic<size_t> gNextRendererSlot{0u};

struct LockedRenderer {
    VdeOfflineRenderer* slot;
    std::unique_lock<std::mutex> lock;
};

inline LockedRenderer acquireRendererSlot() {
    for (size_t i = 0; i < kRendererPoolSize; ++i) {
        std::unique_lock<std::mutex> lk(gRendererPool[i].mutex, std::try_to_lock);
        if (lk.owns_lock()) {
            return {&gRendererPool[i], std::move(lk)};
        }
    }
    const size_t idx = gNextRendererSlot.fetch_add(1u, std::memory_order_relaxed) % kRendererPoolSize;
    std::unique_lock<std::mutex> lk(gRendererPool[idx].mutex);
    return {&gRendererPool[idx], std::move(lk)};
}

inline int clampIntId(float raw, int maxId) noexcept {
    return static_cast<int>(std::lrintf(
        vde::clampf(vde::sanitizeFinite(raw, -1.0f), -1.0f, static_cast<float>(maxId))));
}

inline bool parseModernParams(JNIEnv* env, jfloatArray arr, vde::ModernParams& out) {
    out = vde::ModernParams{};
    if (arr == nullptr) return true;
    const jsize len = env->GetArrayLength(arr);
    if (len <= 0) return true;
    jfloat tmp[VDE_PARAM_COUNT] = {};
    const jsize copyLen = std::min<jsize>(len, static_cast<jsize>(VDE_PARAM_COUNT));
    env->GetFloatArrayRegion(arr, 0, copyLen, tmp);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return false;
    }
    const int maxPresetId = vde_get_preset_count() - 1;
    if (copyLen > VDE_PARAM_PITCH_SEMITONES)     out.pitchSemitones    = tmp[VDE_PARAM_PITCH_SEMITONES];
    if (copyLen > VDE_PARAM_ATTACK_MS)           out.attackMs          = tmp[VDE_PARAM_ATTACK_MS];
    if (copyLen > VDE_PARAM_DECAY_SCALE)         out.decayScale        = tmp[VDE_PARAM_DECAY_SCALE];
    if (copyLen > VDE_PARAM_SUSTAIN_LEVEL)       out.sustainLevel      = tmp[VDE_PARAM_SUSTAIN_LEVEL];
    if (copyLen > VDE_PARAM_RELEASE_MS)          out.releaseMs         = tmp[VDE_PARAM_RELEASE_MS];
    if (copyLen > VDE_PARAM_PITCH_ENV_SEMITONES) out.pitchEnvSemitones = tmp[VDE_PARAM_PITCH_ENV_SEMITONES];
    if (copyLen > VDE_PARAM_TRANSIENT_SHAPER)    out.transientShaper   = tmp[VDE_PARAM_TRANSIENT_SHAPER];
    if (copyLen > VDE_PARAM_NOISE_LEVEL)         out.noiseLevel        = tmp[VDE_PARAM_NOISE_LEVEL];
    if (copyLen > VDE_PARAM_MODAL_BALANCE)       out.modalBalance      = tmp[VDE_PARAM_MODAL_BALANCE];
    if (copyLen > VDE_PARAM_HARMONIC_BALANCE)    out.harmonicBalance   = tmp[VDE_PARAM_HARMONIC_BALANCE];
    if (copyLen > VDE_PARAM_FM_AMOUNT)           out.fmAmount          = tmp[VDE_PARAM_FM_AMOUNT];
    if (copyLen > VDE_PARAM_RESONANCE)           out.resonance         = tmp[VDE_PARAM_RESONANCE];
    if (copyLen > VDE_PARAM_DAMPING)             out.damping           = tmp[VDE_PARAM_DAMPING];
    if (copyLen > VDE_PARAM_SATURATION)          out.saturation        = tmp[VDE_PARAM_SATURATION];
    if (copyLen > VDE_PARAM_SOFT_CLIP)           out.softClip          = tmp[VDE_PARAM_SOFT_CLIP];
    if (copyLen > VDE_PARAM_HARD_CLIP)           out.hardClip          = tmp[VDE_PARAM_HARD_CLIP];
    if (copyLen > VDE_PARAM_BIT_DEPTH)           out.bitDepth          = tmp[VDE_PARAM_BIT_DEPTH];
    if (copyLen > VDE_PARAM_CLOCK_HZ)            out.clockHz           = tmp[VDE_PARAM_CLOCK_HZ];
    if (copyLen > VDE_PARAM_REVERSE)             out.reverse           = (tmp[VDE_PARAM_REVERSE] >= 0.5f);
    if (copyLen > VDE_PARAM_PAN)                 out.pan               = tmp[VDE_PARAM_PAN];
    if (copyLen > VDE_PARAM_STEREO_WIDTH)        out.stereoWidth       = tmp[VDE_PARAM_STEREO_WIDTH];
    if (copyLen > VDE_PARAM_VELOCITY_SENS)       out.velocitySens      = tmp[VDE_PARAM_VELOCITY_SENS];
    if (copyLen > VDE_PARAM_GLIDE_MS)            out.glideMs           = tmp[VDE_PARAM_GLIDE_MS];
    if (copyLen > VDE_PARAM_MORPH_AMOUNT)        out.morphAmount       = tmp[VDE_PARAM_MORPH_AMOUNT];
    if (copyLen > VDE_PARAM_MORPH_TARGET_ID)     out.morphTargetId     = clampIntId(tmp[VDE_PARAM_MORPH_TARGET_ID], maxPresetId);
    if (copyLen > VDE_PARAM_LAYER_MIX)           out.layerMix          = tmp[VDE_PARAM_LAYER_MIX];
    if (copyLen > VDE_PARAM_LAYER_PRESET_ID)     out.layerPresetId     = clampIntId(tmp[VDE_PARAM_LAYER_PRESET_ID], maxPresetId);
    if (copyLen > VDE_PARAM_BYPASS_ELECTRONICS)  out.bypassElectronics = (tmp[VDE_PARAM_BYPASS_ELECTRONICS] >= 0.5f);
    out = out.sanitized();
    return true;
}

inline jshort floatToPcm16(float x) noexcept {
    const float c = vde::clampf(vde::sanitizeFinite(x, 0.0f), -1.0f, 1.0f);
    const int v = static_cast<int>(std::lrintf(c * 32767.0f));
    return static_cast<jshort>(std::max(-32768, std::min(32767, v)));
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeGetPresetCount(
    JNIEnv*, jobject) {
    return static_cast<jint>(vde_get_preset_count());
}

JNIEXPORT jstring JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeGetPresetName(
    JNIEnv* env, jobject, jint presetId) {
    const char* name = vde_get_preset_name(static_cast<int>(presetId));
    return env->NewStringUTF(name != nullptr ? name : "Invalid");
}

JNIEXPORT jint JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeGetPresetMachine(
    JNIEnv*, jobject, jint presetId) {
    return static_cast<jint>(vde_get_preset_machine(static_cast<int>(presetId)));
}

JNIEXPORT jint JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeGetPresetFamily(
    JNIEnv*, jobject, jint presetId) {
    return static_cast<jint>(vde_get_preset_family(static_cast<int>(presetId)));
}

JNIEXPORT jint JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeGetPresetChokeGroup(
    JNIEnv*, jobject, jint presetId) {
    return static_cast<jint>(vde_get_preset_choke_group(static_cast<int>(presetId)));
}

JNIEXPORT jshortArray JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeRenderPreset(
    JNIEnv* env,
    jobject,
    jint presetId,
    jfloat sampleRateHz,
    jint modeInt,
    jint styleId,
    jfloatArray modernParamsArr,
    jfloat velocity,
    jfloat pan,
    jint seed,
    jint maxFrames,
    jboolean outStereo) {

    if (presetId < 0 || presetId >= vde_get_preset_count()) return nullptr;

    try {
        const float sr = vde::clampSampleRate(static_cast<float>(sampleRateHz));
        const size_t clampedFrames = static_cast<size_t>(
            std::max<jint>(256, std::min<jint>(maxFrames, static_cast<jint>(sr * 4.0f))));

        vde::ModernParams modern{};
        if (!parseModernParams(env, modernParamsArr, modern)) {
            return nullptr;
        }

        auto acquired = acquireRendererSlot();
        auto& renderer = *acquired.slot;
        renderer.ensureReady(sr);

        auto& eng = *renderer.engine;
        eng.reset();
        eng.setModeDirect(modeInt == 1 ? vde::EngineMode::Modern : vde::EngineMode::Original);
        if (styleId >= 0 && styleId <= 6) {
            eng.setModernStyleDirect(static_cast<vde::ModernStyle>(styleId));
        } else {
            eng.setModernStyleDirect(vde::ModernStyle::None);
        }
        eng.setModernParamsDirect(modern);
        eng.triggerDirect(static_cast<int>(presetId),
                          vde::clampf(static_cast<float>(velocity), 0.02f, 1.0f),
                          vde::clampf(static_cast<float>(pan), -1.0f, 1.0f),
                          static_cast<uint32_t>(seed));

        if (renderer.bufL.size() < clampedFrames) {
            renderer.bufL.resize(clampedFrames);
            renderer.bufR.resize(clampedFrames);
        }

        // Render in 256-frame blocks and stop early once the voice completes cleanly
        constexpr size_t kBlock = 256u;
        size_t rendered = 0;
        const size_t minFrames = static_cast<size_t>(sr * 0.045f);
        while (rendered < clampedFrames) {
            const size_t chunk = std::min(kBlock, clampedFrames - rendered);
            eng.processStereo(renderer.bufL.data() + rendered, renderer.bufR.data() + rendered, chunk);
            rendered += chunk;
            if (rendered >= minFrames && eng.getActiveVoiceCount() == 0) {
                break;
            }
        }

        // Trim trailing silence (< -78 dBFS) while preserving at least 40 ms
        while (rendered > minFrames &&
               std::fabs(renderer.bufL[rendered - 1u]) < 1.2e-4f &&
               std::fabs(renderer.bufR[rendered - 1u]) < 1.2e-4f) {
            --rendered;
        }

        // Short 2 ms edge fade-out prevents end-of-buffer click if capped at maxFrames (skip for reverse)
        if (!(modeInt == 1 && modern.reverse)) {
            const size_t fadeLen = std::min<size_t>(static_cast<size_t>(sr * 0.002f), rendered / 4u);
            for (size_t i = 0; i < fadeLen; ++i) {
                const float g = static_cast<float>(fadeLen - 1u - i) / static_cast<float>(fadeLen);
                renderer.bufL[rendered - fadeLen + i] *= g;
                renderer.bufR[rendered - fadeLen + i] *= g;
            }
        }

        const size_t outSamples = outStereo ? (rendered * 2u) : rendered;
        const float pcmGain = vde::pcmHeadroomGain(renderer.bufL.data(), renderer.bufR.data(), rendered, outStereo);
        std::vector<jshort> pcm(outSamples);
        if (outStereo) {
            for (size_t i = 0; i < rendered; ++i) {
                pcm[i * 2u]      = floatToPcm16(renderer.bufL[i] * pcmGain);
                pcm[i * 2u + 1u] = floatToPcm16(renderer.bufR[i] * pcmGain);
            }
        } else {
            for (size_t i = 0; i < rendered; ++i) {
                pcm[i] = floatToPcm16(0.5f * (renderer.bufL[i] + renderer.bufR[i]) * pcmGain);
            }
        }
        acquired.lock.unlock();

        jshortArray result = env->NewShortArray(static_cast<jsize>(outSamples));
        if (result == nullptr || env->ExceptionCheck()) {
            env->ExceptionClear();
            return nullptr;
        }
        env->SetShortArrayRegion(result, 0, static_cast<jsize>(outSamples), pcm.data());
        return result;
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jfloatArray JNICALL
Java_com_dedanche_sp404companion_core_audio_NativeVdeAudio_nativeRenderPresetFloat(
    JNIEnv* env,
    jobject,
    jint presetId,
    jfloat sampleRateHz,
    jint modeInt,
    jint styleId,
    jfloatArray modernParamsArr,
    jfloat velocity,
    jfloat pan,
    jint seed,
    jint maxFrames,
    jboolean outStereo) {

    if (presetId < 0 || presetId >= vde_get_preset_count()) return nullptr;

    try {
        const float sr = vde::clampSampleRate(static_cast<float>(sampleRateHz));
        const size_t clampedFrames = static_cast<size_t>(
            std::max<jint>(256, std::min<jint>(maxFrames, static_cast<jint>(sr * 4.0f))));

        vde::ModernParams modern{};
        if (!parseModernParams(env, modernParamsArr, modern)) {
            return nullptr;
        }

        auto acquired = acquireRendererSlot();
        auto& renderer = *acquired.slot;
        renderer.ensureReady(sr);

        auto& eng = *renderer.engine;
        eng.reset();
        eng.setModeDirect(modeInt == 1 ? vde::EngineMode::Modern : vde::EngineMode::Original);
        eng.setModernStyleDirect((styleId >= 0 && styleId <= 6) ? static_cast<vde::ModernStyle>(styleId) : vde::ModernStyle::None);
        eng.setModernParamsDirect(modern);
        eng.triggerDirect(static_cast<int>(presetId),
                          vde::clampf(static_cast<float>(velocity), 0.02f, 1.0f),
                          vde::clampf(static_cast<float>(pan), -1.0f, 1.0f),
                          static_cast<uint32_t>(seed));

        if (renderer.bufL.size() < clampedFrames) {
            renderer.bufL.resize(clampedFrames);
            renderer.bufR.resize(clampedFrames);
        }

        constexpr size_t kBlock = 256u;
        size_t rendered = 0;
        const size_t minFrames = static_cast<size_t>(sr * 0.045f);
        while (rendered < clampedFrames) {
            const size_t chunk = std::min(kBlock, clampedFrames - rendered);
            eng.processStereo(renderer.bufL.data() + rendered, renderer.bufR.data() + rendered, chunk);
            rendered += chunk;
            if (rendered >= minFrames && eng.getActiveVoiceCount() == 0) break;
        }

        while (rendered > minFrames &&
               std::fabs(renderer.bufL[rendered - 1u]) < 1.2e-4f &&
               std::fabs(renderer.bufR[rendered - 1u]) < 1.2e-4f) {
            --rendered;
        }

        if (!(modeInt == 1 && modern.reverse)) {
            const size_t fadeLen = std::min<size_t>(static_cast<size_t>(sr * 0.002f), rendered / 4u);
            for (size_t i = 0; i < fadeLen; ++i) {
                const float g = static_cast<float>(fadeLen - 1u - i) / static_cast<float>(fadeLen);
                renderer.bufL[rendered - fadeLen + i] *= g;
                renderer.bufR[rendered - fadeLen + i] *= g;
            }
        }

        const size_t outSamples = outStereo ? (rendered * 2u) : rendered;
        const float pcmGain = vde::pcmHeadroomGain(renderer.bufL.data(), renderer.bufR.data(), rendered, outStereo);
        std::vector<jfloat> pcm(outSamples);
        if (outStereo) {
            for (size_t i = 0; i < rendered; ++i) {
                pcm[i * 2u]      = vde::clampf(vde::sanitizeFinite(renderer.bufL[i] * pcmGain, 0.0f), -1.0f, 1.0f);
                pcm[i * 2u + 1u] = vde::clampf(vde::sanitizeFinite(renderer.bufR[i] * pcmGain, 0.0f), -1.0f, 1.0f);
            }
        } else {
            for (size_t i = 0; i < rendered; ++i) {
                pcm[i] = vde::clampf(vde::sanitizeFinite(0.5f * (renderer.bufL[i] + renderer.bufR[i]) * pcmGain, 0.0f), -1.0f, 1.0f);
            }
        }
        acquired.lock.unlock();

        jfloatArray result = env->NewFloatArray(static_cast<jsize>(outSamples));
        if (result == nullptr || env->ExceptionCheck()) {
            env->ExceptionClear();
            return nullptr;
        }
        env->SetFloatArrayRegion(result, 0, static_cast<jsize>(outSamples), pcm.data());
        return result;
    } catch (...) {
        return nullptr;
    }
}

} // extern "C"
