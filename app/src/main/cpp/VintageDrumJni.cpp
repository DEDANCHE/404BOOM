#include "vde/vde_c_api.h"
#include "engine/VintageDrumEngine.hpp"
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace {

// Reusable offline pad-render engine for Android JNI (never called from Oboe audio thread).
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

VdeOfflineRenderer& getRenderer() {
    static VdeOfflineRenderer instance;
    return instance;
}

inline jshort floatToPcm16(float x) noexcept {
    const float c = vde::clampf(x, -1.0f, 1.0f);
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

    const float sr = vde::clampSampleRate(static_cast<float>(sampleRateHz));
    const size_t clampedFrames = static_cast<size_t>(
        std::max<jint>(256, std::min<jint>(maxFrames, static_cast<jint>(sr * 4.0f))));

    vde::ModernParams modern{};
    if (modernParamsArr != nullptr) {
        const jsize len = env->GetArrayLength(modernParamsArr);
        if (len > 0) {
            jfloat tmp[VDE_PARAM_COUNT] = {};
            const jsize copyLen = std::min<jsize>(len, static_cast<jsize>(VDE_PARAM_COUNT));
            env->GetFloatArrayRegion(modernParamsArr, 0, copyLen, tmp);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                return nullptr;
            }
            if (copyLen > VDE_PARAM_PITCH_SEMITONES)     modern.pitchSemitones    = tmp[VDE_PARAM_PITCH_SEMITONES];
            if (copyLen > VDE_PARAM_ATTACK_MS)           modern.attackMs          = tmp[VDE_PARAM_ATTACK_MS];
            if (copyLen > VDE_PARAM_DECAY_SCALE)         modern.decayScale        = tmp[VDE_PARAM_DECAY_SCALE];
            if (copyLen > VDE_PARAM_SUSTAIN_LEVEL)       modern.sustainLevel      = tmp[VDE_PARAM_SUSTAIN_LEVEL];
            if (copyLen > VDE_PARAM_RELEASE_MS)          modern.releaseMs         = tmp[VDE_PARAM_RELEASE_MS];
            if (copyLen > VDE_PARAM_PITCH_ENV_SEMITONES) modern.pitchEnvSemitones = tmp[VDE_PARAM_PITCH_ENV_SEMITONES];
            if (copyLen > VDE_PARAM_TRANSIENT_SHAPER)    modern.transientShaper   = tmp[VDE_PARAM_TRANSIENT_SHAPER];
            if (copyLen > VDE_PARAM_NOISE_LEVEL)         modern.noiseLevel        = tmp[VDE_PARAM_NOISE_LEVEL];
            if (copyLen > VDE_PARAM_MODAL_BALANCE)       modern.modalBalance      = tmp[VDE_PARAM_MODAL_BALANCE];
            if (copyLen > VDE_PARAM_HARMONIC_BALANCE)    modern.harmonicBalance   = tmp[VDE_PARAM_HARMONIC_BALANCE];
            if (copyLen > VDE_PARAM_FM_AMOUNT)           modern.fmAmount          = tmp[VDE_PARAM_FM_AMOUNT];
            if (copyLen > VDE_PARAM_RESONANCE)           modern.resonance         = tmp[VDE_PARAM_RESONANCE];
            if (copyLen > VDE_PARAM_DAMPING)             modern.damping           = tmp[VDE_PARAM_DAMPING];
            if (copyLen > VDE_PARAM_SATURATION)          modern.saturation        = tmp[VDE_PARAM_SATURATION];
            if (copyLen > VDE_PARAM_SOFT_CLIP)           modern.softClip          = tmp[VDE_PARAM_SOFT_CLIP];
            if (copyLen > VDE_PARAM_HARD_CLIP)           modern.hardClip          = tmp[VDE_PARAM_HARD_CLIP];
            if (copyLen > VDE_PARAM_BIT_DEPTH)           modern.bitDepth          = tmp[VDE_PARAM_BIT_DEPTH];
            if (copyLen > VDE_PARAM_CLOCK_HZ)            modern.clockHz           = tmp[VDE_PARAM_CLOCK_HZ];
            if (copyLen > VDE_PARAM_REVERSE)             modern.reverse           = (tmp[VDE_PARAM_REVERSE] >= 0.5f);
            if (copyLen > VDE_PARAM_PAN)                 modern.pan               = tmp[VDE_PARAM_PAN];
            if (copyLen > VDE_PARAM_STEREO_WIDTH)        modern.stereoWidth       = tmp[VDE_PARAM_STEREO_WIDTH];
            if (copyLen > VDE_PARAM_VELOCITY_SENS)       modern.velocitySens      = tmp[VDE_PARAM_VELOCITY_SENS];
            if (copyLen > VDE_PARAM_GLIDE_MS)            modern.glideMs           = tmp[VDE_PARAM_GLIDE_MS];
            if (copyLen > VDE_PARAM_MORPH_AMOUNT)        modern.morphAmount       = tmp[VDE_PARAM_MORPH_AMOUNT];
            if (copyLen > VDE_PARAM_MORPH_TARGET_ID)     modern.morphTargetId     = static_cast<int>(tmp[VDE_PARAM_MORPH_TARGET_ID]);
            if (copyLen > VDE_PARAM_LAYER_MIX)           modern.layerMix          = tmp[VDE_PARAM_LAYER_MIX];
            if (copyLen > VDE_PARAM_LAYER_PRESET_ID)     modern.layerPresetId     = static_cast<int>(tmp[VDE_PARAM_LAYER_PRESET_ID]);
            if (copyLen > VDE_PARAM_BYPASS_ELECTRONICS)  modern.bypassElectronics = (tmp[VDE_PARAM_BYPASS_ELECTRONICS] >= 0.5f);
        }
    }

    auto& renderer = getRenderer();
    std::lock_guard<std::mutex> lock(renderer.mutex);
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

    // Short 2 ms edge fade-out prevents end-of-buffer click if capped at maxFrames
    const size_t fadeLen = std::min<size_t>(static_cast<size_t>(sr * 0.002f), rendered / 4u);
    for (size_t i = 0; i < fadeLen; ++i) {
        const float g = static_cast<float>(fadeLen - 1u - i) / static_cast<float>(fadeLen);
        renderer.bufL[rendered - fadeLen + i] *= g;
        renderer.bufR[rendered - fadeLen + i] *= g;
    }

    const size_t outSamples = outStereo ? (rendered * 2u) : rendered;
    jshortArray result = env->NewShortArray(static_cast<jsize>(outSamples));
    if (result == nullptr || env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }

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

    env->SetShortArrayRegion(result, 0, static_cast<jsize>(outSamples), pcm.data());
    return result;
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

    const float sr = vde::clampSampleRate(static_cast<float>(sampleRateHz));
    const size_t clampedFrames = static_cast<size_t>(
        std::max<jint>(256, std::min<jint>(maxFrames, static_cast<jint>(sr * 4.0f))));

    vde::ModernParams modern{};
    if (modernParamsArr != nullptr) {
        const jsize len = env->GetArrayLength(modernParamsArr);
        if (len > 0) {
            jfloat tmp[VDE_PARAM_COUNT] = {};
            const jsize copyLen = std::min<jsize>(len, static_cast<jsize>(VDE_PARAM_COUNT));
            env->GetFloatArrayRegion(modernParamsArr, 0, copyLen, tmp);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                return nullptr;
            }
            if (copyLen > VDE_PARAM_PITCH_SEMITONES)     modern.pitchSemitones    = tmp[VDE_PARAM_PITCH_SEMITONES];
            if (copyLen > VDE_PARAM_ATTACK_MS)           modern.attackMs          = tmp[VDE_PARAM_ATTACK_MS];
            if (copyLen > VDE_PARAM_DECAY_SCALE)         modern.decayScale        = tmp[VDE_PARAM_DECAY_SCALE];
            if (copyLen > VDE_PARAM_SUSTAIN_LEVEL)       modern.sustainLevel      = tmp[VDE_PARAM_SUSTAIN_LEVEL];
            if (copyLen > VDE_PARAM_RELEASE_MS)          modern.releaseMs         = tmp[VDE_PARAM_RELEASE_MS];
            if (copyLen > VDE_PARAM_PITCH_ENV_SEMITONES) modern.pitchEnvSemitones = tmp[VDE_PARAM_PITCH_ENV_SEMITONES];
            if (copyLen > VDE_PARAM_TRANSIENT_SHAPER)    modern.transientShaper   = tmp[VDE_PARAM_TRANSIENT_SHAPER];
            if (copyLen > VDE_PARAM_NOISE_LEVEL)         modern.noiseLevel        = tmp[VDE_PARAM_NOISE_LEVEL];
            if (copyLen > VDE_PARAM_MODAL_BALANCE)       modern.modalBalance      = tmp[VDE_PARAM_MODAL_BALANCE];
            if (copyLen > VDE_PARAM_HARMONIC_BALANCE)    modern.harmonicBalance   = tmp[VDE_PARAM_HARMONIC_BALANCE];
            if (copyLen > VDE_PARAM_FM_AMOUNT)           modern.fmAmount          = tmp[VDE_PARAM_FM_AMOUNT];
            if (copyLen > VDE_PARAM_RESONANCE)           modern.resonance         = tmp[VDE_PARAM_RESONANCE];
            if (copyLen > VDE_PARAM_DAMPING)             modern.damping           = tmp[VDE_PARAM_DAMPING];
            if (copyLen > VDE_PARAM_SATURATION)          modern.saturation        = tmp[VDE_PARAM_SATURATION];
            if (copyLen > VDE_PARAM_SOFT_CLIP)           modern.softClip          = tmp[VDE_PARAM_SOFT_CLIP];
            if (copyLen > VDE_PARAM_HARD_CLIP)           modern.hardClip          = tmp[VDE_PARAM_HARD_CLIP];
            if (copyLen > VDE_PARAM_BIT_DEPTH)           modern.bitDepth          = tmp[VDE_PARAM_BIT_DEPTH];
            if (copyLen > VDE_PARAM_CLOCK_HZ)            modern.clockHz           = tmp[VDE_PARAM_CLOCK_HZ];
            if (copyLen > VDE_PARAM_REVERSE)             modern.reverse           = (tmp[VDE_PARAM_REVERSE] >= 0.5f);
            if (copyLen > VDE_PARAM_PAN)                 modern.pan               = tmp[VDE_PARAM_PAN];
            if (copyLen > VDE_PARAM_STEREO_WIDTH)        modern.stereoWidth       = tmp[VDE_PARAM_STEREO_WIDTH];
            if (copyLen > VDE_PARAM_VELOCITY_SENS)       modern.velocitySens      = tmp[VDE_PARAM_VELOCITY_SENS];
            if (copyLen > VDE_PARAM_GLIDE_MS)            modern.glideMs           = tmp[VDE_PARAM_GLIDE_MS];
            if (copyLen > VDE_PARAM_MORPH_AMOUNT)        modern.morphAmount       = tmp[VDE_PARAM_MORPH_AMOUNT];
            if (copyLen > VDE_PARAM_MORPH_TARGET_ID)     modern.morphTargetId     = static_cast<int>(tmp[VDE_PARAM_MORPH_TARGET_ID]);
            if (copyLen > VDE_PARAM_LAYER_MIX)           modern.layerMix          = tmp[VDE_PARAM_LAYER_MIX];
            if (copyLen > VDE_PARAM_LAYER_PRESET_ID)     modern.layerPresetId     = static_cast<int>(tmp[VDE_PARAM_LAYER_PRESET_ID]);
            if (copyLen > VDE_PARAM_BYPASS_ELECTRONICS)  modern.bypassElectronics = (tmp[VDE_PARAM_BYPASS_ELECTRONICS] >= 0.5f);
        }
    }

    auto& renderer = getRenderer();
    std::lock_guard<std::mutex> lock(renderer.mutex);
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

    const size_t fadeLen = std::min<size_t>(static_cast<size_t>(sr * 0.002f), rendered / 4u);
    for (size_t i = 0; i < fadeLen; ++i) {
        const float g = static_cast<float>(fadeLen - 1u - i) / static_cast<float>(fadeLen);
        renderer.bufL[rendered - fadeLen + i] *= g;
        renderer.bufR[rendered - fadeLen + i] *= g;
    }

    const size_t outSamples = outStereo ? (rendered * 2u) : rendered;
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(outSamples));
    if (result == nullptr || env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }

    const float pcmGain = vde::pcmHeadroomGain(renderer.bufL.data(), renderer.bufR.data(), rendered, outStereo);
    std::vector<jfloat> pcm(outSamples);
    if (outStereo) {
        for (size_t i = 0; i < rendered; ++i) {
            pcm[i * 2u]      = vde::clampf(renderer.bufL[i] * pcmGain, -1.0f, 1.0f);
            pcm[i * 2u + 1u] = vde::clampf(renderer.bufR[i] * pcmGain, -1.0f, 1.0f);
        }
    } else {
        for (size_t i = 0; i < rendered; ++i) {
            pcm[i] = vde::clampf(0.5f * (renderer.bufL[i] + renderer.bufR[i]) * pcmGain, -1.0f, 1.0f);
        }
    }

    env->SetFloatArrayRegion(result, 0, static_cast<jsize>(outSamples), pcm.data());
    return result;
}

} // extern "C"
