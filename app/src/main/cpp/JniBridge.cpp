#include "AudioEngine.h"
#include <jni.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <limits>
#include <mutex>
#include <thread>
#include <vector>
#include <chrono>
#if defined(__aarch64__) && defined(__ARM_NEON)
#include <arm_neon.h>
#elif defined(__x86_64__) || defined(_M_X64)
#include <emmintrin.h>
#endif

namespace boom {
static Engine* ptr(jlong h) { return reinterpret_cast<Engine*>(h); }
}

using namespace boom;
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_create(JNIEnv*, jobject) {
    try { return reinterpret_cast<jlong>(new Engine()); }
    catch (const std::bad_alloc&) { return 0; }
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_destroy(JNIEnv*, jobject, jlong h) { delete ptr(h); }
extern "C" JNIEXPORT jint JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_service(JNIEnv*, jobject, jlong h) {
    auto* ep = ptr(h); if (!ep) return -1; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control); e.service(); return e.error;
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_suspend(JNIEnv*, jobject, jlong h, jboolean pause) {
    auto* ep = ptr(h); if (!ep) return; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control); e.suspend(pause);
}
static jstring utf8ToJString(JNIEnv* env, const std::string& utf8) {
    std::vector<jchar> utf16;
    utf16.reserve(utf8.size());
    size_t i = 0;
    while (i < utf8.size()) {
        uint32_t cp = 0;
        const unsigned char b0 = static_cast<unsigned char>(utf8[i]);
        if (b0 < 0x80) {
            cp = b0;
            i += 1;
        } else if ((b0 & 0xE0) == 0xC0 && i + 1 < utf8.size() &&
                   (static_cast<unsigned char>(utf8[i + 1]) & 0xC0) == 0x80) {
            const unsigned char b1 = static_cast<unsigned char>(utf8[i + 1]);
            cp = ((b0 & 0x1Fu) << 6) | (b1 & 0x3Fu);
            i += 2;
        } else if ((b0 & 0xF0) == 0xE0 && i + 2 < utf8.size() &&
                   (static_cast<unsigned char>(utf8[i + 1]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(utf8[i + 2]) & 0xC0) == 0x80) {
            const unsigned char b1 = static_cast<unsigned char>(utf8[i + 1]);
            const unsigned char b2 = static_cast<unsigned char>(utf8[i + 2]);
            cp = ((b0 & 0x0Fu) << 12) | ((b1 & 0x3Fu) << 6) | (b2 & 0x3Fu);
            i += 3;
        } else if ((b0 & 0xF8) == 0xF0 && i + 3 < utf8.size() &&
                   (static_cast<unsigned char>(utf8[i + 1]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(utf8[i + 2]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(utf8[i + 3]) & 0xC0) == 0x80) {
            const unsigned char b1 = static_cast<unsigned char>(utf8[i + 1]);
            const unsigned char b2 = static_cast<unsigned char>(utf8[i + 2]);
            const unsigned char b3 = static_cast<unsigned char>(utf8[i + 3]);
            cp = ((b0 & 0x07u) << 18) | ((b1 & 0x3Fu) << 12) | ((b2 & 0x3Fu) << 6) | (b3 & 0x3Fu);
            if (cp > 0x10FFFFu) cp = 0xFFFDu;
            i += 4;
        } else {
            cp = 0xFFFDu;
            i += 1;
        }
        if (cp <= 0xFFFFu) {
            utf16.push_back(static_cast<jchar>(cp));
        } else {
            cp -= 0x10000u;
            utf16.push_back(static_cast<jchar>(0xD800u | (cp >> 10)));
            utf16.push_back(static_cast<jchar>(0xDC00u | (cp & 0x3FFu)));
        }
    }
    return env->NewString(utf16.data(), static_cast<jsize>(utf16.size()));
}

extern "C" JNIEXPORT jobjectArray JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_outputDevices(JNIEnv* env, jobject) {
    jclass stringClass = env->FindClass("java/lang/String");
    if (!stringClass) return nullptr;
    jobjectArray out = nullptr;
    try {
        const auto devices = boom::listPlatformOutputDevices();
        out = env->NewObjectArray(static_cast<jsize>(devices.size()), stringClass, nullptr);
        if (!out) {
            env->DeleteLocalRef(stringClass);
            return nullptr;
        }
        for (size_t i = 0; i < devices.size(); ++i) {
            jstring label = utf8ToJString(env, devices[i]);
            if (!label) {
                env->DeleteLocalRef(out);
                env->DeleteLocalRef(stringClass);
                return nullptr;
            }
            env->SetObjectArrayElement(out, static_cast<jsize>(i), label);
            env->DeleteLocalRef(label);
        }
        env->DeleteLocalRef(stringClass);
        return out;
    } catch (const std::bad_alloc&) {
        if (out) env->DeleteLocalRef(out);
        env->DeleteLocalRef(stringClass);
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_device(JNIEnv*, jobject, jlong h, jint device) {
    auto* ep = ptr(h); if (!ep) return; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control); e.setDevice(device);
}
// Shared by mono uploads and stereo deinterleaving. Powers of two scale exactly.
static void unpackPcm(const jshort* in, int count, float* left, float* right = nullptr) {
    int i = 0;
    const int stride = right ? 2 : 1;
#if defined(__aarch64__) && defined(__ARM_NEON)
    auto store = [](float* out, int16x8_t samples) {
        vst1q_f32(out, vcvtq_n_f32_s32(vmovl_s16(vget_low_s16(samples)), 15));
        vst1q_f32(out + 4, vcvtq_n_f32_s32(vmovl_s16(vget_high_s16(samples)), 15));
    };
    for (; i + 8 * stride <= count; i += 8 * stride) {
        if (right) {
            const auto pair = vld2q_s16(in + i);
            store(left + i / 2, pair.val[0]);
            store(right + i / 2, pair.val[1]);
        } else store(left + i, vld1q_s16(in + i));
    }
#elif defined(__x86_64__) || defined(_M_X64)
    const __m128 scale = _mm_set1_ps(1.f / 32768.f);
    for (; i + 8 <= count; i += 8) {
        const auto v = _mm_loadu_si128(reinterpret_cast<const __m128i*>(in + i));
        const auto sign = _mm_srai_epi16(v, 15);
        const auto a = right ? _mm_srai_epi32(_mm_slli_epi32(v, 16), 16) : _mm_unpacklo_epi16(v, sign);
        const auto b = right ? _mm_srai_epi32(v, 16) : _mm_unpackhi_epi16(v, sign);
        _mm_storeu_ps(left + i / stride, _mm_mul_ps(_mm_cvtepi32_ps(a), scale));
        _mm_storeu_ps(right ? right + i / 2 : left + i + 4, _mm_mul_ps(_mm_cvtepi32_ps(b), scale));
    }
#endif
    for (; i < count; i += stride) {
        left[i / stride] = in[i] / 32768.f;
        if (right) right[i / 2] = in[i + 1] / 32768.f;
    }
}

static bool copyPcm(JNIEnv* env, jshortArray source, std::vector<float>& target, jsize size) {
    target.resize(static_cast<size_t>(size));
    jshort chunk[4096];
    for (jsize offset = 0; offset < size;) {
        const jsize count = std::min<jsize>(4096, size - offset);
        env->GetShortArrayRegion(source, offset, count, chunk);
        if (env->ExceptionCheck()) return false;
        unpackPcm(chunk, count, target.data() + offset);
        offset += count;
    }
    return true;
}

static jlong loadSample(JNIEnv* env, jlong h, jshortArray pcm, jshortArray attacks, jint frames,
                        jfloat tubeHz, jfloat motorHz, jfloat motorDepth, bool fm, jint hat, bool stereo, jfloat tubeQ, bool expressive, jint strike=0, bool mallet=false, float stagePosition=0.f, float stageWidth=0.f) {
    auto* ep = ptr(h); if (!ep || !pcm) return 0; auto& e = *ep;
    const jsize size = env->GetArrayLength(pcm);
    constexpr size_t budget = 32u * 1024u * 1024u;
    if (size <= 0 || static_cast<size_t>(size) > budget / sizeof(float) || (stereo && (size % 2 != 0 || attacks))) return 0;
    const int variants = fm ? Sample::fmAttacks : Sample::malletAttacks;
    if (attacks && (frames < 32 || frames > 4096 || frames > size / 2 ||
        env->GetArrayLength(attacks) != frames * variants)) return 0;
    if (!std::isfinite(tubeHz) || !std::isfinite(motorHz) || !std::isfinite(motorDepth)) return 0;
    if (!std::isfinite(tubeQ) || tubeQ < 0.f || (tubeHz > 0.f && (tubeQ < 1.f || tubeQ > 12.f))) return 0;
    if (!std::isfinite(stagePosition) || !std::isfinite(stageWidth)) return 0;
    const jsize attackSize = attacks ? frames * variants : 0;
    try {
        std::lock_guard<std::mutex> lock(e.control);
        e.collect();
        const size_t used = e.sampleBytesUsed();
        if (used > budget || static_cast<size_t>(size + attackSize) > (budget - used) / sizeof(float)) return 0;
        auto sample = std::make_unique<Sample>();
        if (stereo) {
            sample->pcm.resize(size / 2);
            sample->right.resize(size / 2);
            jshort chunk[4096];
            for (jsize offset = 0; offset < size;) {
                const jsize count = std::min<jsize>(4096, size - offset);
                env->GetShortArrayRegion(pcm, offset, count, chunk);
                if (env->ExceptionCheck()) return 0;
                unpackPcm(chunk, count, sample->pcm.data() + offset / 2, sample->right.data() + offset / 2);
                offset += count;
            }
        } else if (!copyPcm(env, pcm, sample->pcm, size)) return 0;
        if (attacks && !copyPcm(env, attacks, sample->attacks, attackSize)) return 0;
        sample->attackFrames = static_cast<size_t>(frames);
        sample->vibraphone = tubeHz > 0.f;
        sample->mallet = mallet;
        sample->stagePosition = std::clamp(stagePosition, -1.f, 1.f);
        sample->stageWidth = std::clamp(stageWidth, 0.f, 1.f);
        if (mallet) {
            const float fallbackHz = 380.f + sample->stageWidth * 720.f;
            const float dipoleHz = std::clamp(tubeHz > 0.f ? tubeHz * 2.2f : fallbackHz, 380.f, 3600.f);
            const float t = std::tan(static_cast<float>(pi) * dipoleHz / static_cast<float>(rate));
            sample->stageApCoeff = (t - 1.f) / (t + 1.f);
        }
        sample->fm = fm;
        sample->expressive = expressive;
        sample->strike = static_cast<Strike>(std::clamp(strike, 0, 5));
        sample->hat = std::clamp(hat, 0, 3);
        if (sample->vibraphone) {
            sample->tubeFilter.set(tubeHz, tubeQ, rate);
            sample->tubeQ = std::clamp(tubeQ, 1.f, 12.f);
        }
        if (sample->vibraphone && motorHz > 0.f && motorDepth > 0.f) {
            sample->motorHz = std::clamp(motorHz, 0.f, 8.5f);
            sample->motorDepth = std::clamp(motorDepth, 0.f, 0.85f);
            const double advance = 2.0 * pi * sample->motorHz / rate;
            sample->motorCos = std::cos(advance);
            sample->motorSin = std::sin(advance);
        }
        return static_cast<jlong>(e.put(std::move(sample)));
    } catch (const std::bad_alloc&) {
        return 0;
    }
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_load(
    JNIEnv* env, jobject, jlong h, jshortArray pcm, jint hat, jboolean stereo, jboolean expressive, jint strike) {
    return loadSample(env, h, pcm, nullptr, 0, 0, 0, 0, false, hat, stereo, 2.4f, expressive, strike);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_loadMallet(
    JNIEnv* env, jobject, jlong h, jshortArray pcm, jshortArray attacks, jint frames, jfloat tubeHz, jfloat tubeQ, jfloat motorHz, jfloat motorDepth, jboolean expressive, jfloat stagePosition, jfloat stageWidth) {
    if (!attacks && frames != 0) return 0;
    return loadSample(env, h, pcm, attacks, frames, tubeHz, motorHz, motorDepth, false, 0, false, tubeQ, expressive, 0, true, stagePosition, stageWidth);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_loadFm(
    JNIEnv* env, jobject, jlong h, jshortArray pcm, jshortArray attacks, jint frames, jint hat, jboolean expressive, jint strike) {
    if (!attacks && frames != 0) return 0;
    return loadSample(env, h, pcm, attacks, frames, 0, 0, 0, true, hat, false, 2.4f, expressive, strike);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_damp(
    JNIEnv*, jobject, jlong h, jlong id, jint ms) {
    auto* e=ptr(h); if(!e || id<=0) return false;
    std::lock_guard<std::mutex> lock(e->control);
    Command c; c.kind=Kind::Damp; c.dampId=id;
    c.dampFrames=std::clamp(ms, 5, 800)*rate/1000;
    return e->mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_malletPedal(
    JNIEnv*, jobject, jlong h, jboolean open) {
    auto* e = ptr(h); if (!e) return false;
    std::lock_guard<std::mutex> lock(e->control);
    Command command; command.kind = Kind::MalletPedal; command.held = open;
    return e->mixer.enqueue(command);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_retire(JNIEnv*, jobject, jlong h, jlong id) {
    auto* ep = ptr(h); if (!ep) return; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control); e.retire(id); e.collect();
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_play(JNIEnv*, jobject, jlong h, jlong id, jint group, jlong frame, jfloat gain) {
    auto* ep = ptr(h); if (!ep || !std::isfinite(gain)) return false; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control); return e.play(id, group, static_cast<uint64_t>(std::max<jlong>(0, frame)), gain);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_command(JNIEnv*, jobject, jlong h, jint kind) {
    auto* ep = ptr(h); if (!ep || kind != 0) return false; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control); Command c;
    c.kind = Kind::Stop; return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_macroFilter(JNIEnv*, jobject, jlong h, jint mode, jfloat cutoffHz, jfloat resonanceQ) {
    auto* ep = ptr(h); if (!ep || !std::isfinite(cutoffHz) || !std::isfinite(resonanceQ)) return false; auto& e = *ep; std::lock_guard<std::mutex> lock(e.control);
    Command c; c.kind = Kind::MacroFilter; c.macroMode = mode; c.macroCutoff = cutoffHz; c.macroQ = resonanceQ;
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_clock(JNIEnv*, jobject, jlong h) { auto* ep = ptr(h); return ep ? ep->mixer.clock.load(std::memory_order_acquire) : 0; }
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_presentationTime(
    JNIEnv*, jobject, jlong h, jlong frame) {
    auto* ep = ptr(h); if (!ep) return 0;
    std::lock_guard<std::mutex> lock(ep->control);
    return ep->presentationTime(frame);
}
extern "C" JNIEXPORT jfloat JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_peak(JNIEnv*, jobject, jlong h) { auto* ep = ptr(h); return ep ? ep->mixer.peak.load(std::memory_order_relaxed) : 0.0f; }
extern "C" JNIEXPORT jlongArray JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_metrics(JNIEnv* env, jobject, jlong h) {
    auto* ep = ptr(h); if (!ep) return env->NewLongArray(7); auto& e = *ep; std::lock_guard<std::mutex> lock(e.control);
    jlong values[7] = {e.bufferFrames(), e.xruns(), static_cast<jlong>(e.mixer.overflow.load(std::memory_order_relaxed)), e.worstNs(), e.callbacks(), e.p99Micros(), e.audioEngineMode()};
    jlongArray out = env->NewLongArray(7); if (out) env->SetLongArrayRegion(out, 0, 7, values); return out;
}

namespace {
template <typename WriteFn>
bool runDecimateSteep(JNIEnv* env, jfloatArray input, jint frames, jint channels,
                      jdoubleArray halfTaps, jint radius, WriteFn&& writeOut) {
    if (!input || !halfTaps || frames <= 0 || (channels != 1 && channels != 2) || radius <= 0 || radius > 4096) return false;
    const jsize tapLen = env->GetArrayLength(halfTaps);
    if (static_cast<int64_t>(tapLen) != static_cast<int64_t>(radius) * 2 + 1) return false;
    const jsize inputLen = env->GetArrayLength(input);
    if (static_cast<int64_t>(inputLen) < static_cast<int64_t>(frames) * channels) return false;

    std::vector<double> taps;
    try {
        taps.resize(static_cast<size_t>(tapLen));
    } catch (const std::bad_alloc&) {
        return false;
    }
    env->GetDoubleArrayRegion(halfTaps, 0, tapLen, taps.data());
    if (env->ExceptionCheck()) return false;
    for (double tap : taps) {
        if (!std::isfinite(tap)) return false;
    }

    jfloat* src = env->GetFloatArrayElements(input, nullptr);
    if (!src) return false;

    const jint outFrames = frames / 2 + (frames & 1);
    const double centerTap = taps[static_cast<size_t>(radius)];
    constexpr double kMaxFloat = static_cast<double>(std::numeric_limits<float>::max());
    auto clampFiniteFloat = [kMaxFloat](double v) -> float {
        if (!std::isfinite(v)) return 0.0f;
        return static_cast<float>(std::clamp(v, -kMaxFloat, kMaxFloat));
    };

    for (jint frame = 0; frame < outFrames; ++frame) {
        const jint center = frame * 2;
        const jint firstSource = center - radius;
        const bool interior = firstSource >= 0 && firstSource <= frames - tapLen;
        if (interior) {
            const jint centerIndex = center * channels;
            jint left = firstSource * channels;
            jint right = (center + radius) * channels;
            if (channels == 1) {
                double sum = static_cast<double>(src[centerIndex]) * centerTap;
                for (jint i = 0; i < radius; ++i) {
                    sum += (static_cast<double>(src[left++]) + static_cast<double>(src[right--])) * taps[static_cast<size_t>(i)];
                }
                writeOut(frame, clampFiniteFloat(sum));
            } else {
                double sumLeft = static_cast<double>(src[centerIndex]) * centerTap;
                double sumRight = static_cast<double>(src[centerIndex + 1]) * centerTap;
                for (jint i = 0; i < radius; ++i) {
                    const double tap = taps[static_cast<size_t>(i)];
                    sumLeft += (static_cast<double>(src[left]) + static_cast<double>(src[right])) * tap;
                    sumRight += (static_cast<double>(src[left + 1]) + static_cast<double>(src[right + 1])) * tap;
                    left += 2;
                    right -= 2;
                }
                writeOut(frame * 2, clampFiniteFloat(sumLeft));
                writeOut(frame * 2 + 1, clampFiniteFloat(sumRight));
            }
            continue;
        }
        for (jint ch = 0; ch < channels; ++ch) {
            double sum = static_cast<double>(src[center * channels + ch]) * centerTap;
            for (jint i = 0; i < radius; ++i) {
                const jint distance = radius - i;
                const jint left = std::max<jint>(0, center - distance);
                const jint right = center + std::min<jint>(distance, frames - 1 - center);
                sum += (static_cast<double>(src[left * channels + ch]) +
                        static_cast<double>(src[right * channels + ch])) * taps[static_cast<size_t>(i)];
            }
            writeOut(frame * channels + ch, clampFiniteFloat(sum));
        }
    }

    env->ReleaseFloatArrayElements(input, src, JNI_ABORT);
    return true;
}
}

extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeDsp_decimateSteepToFloats(
    JNIEnv* env, jobject, jfloatArray input, jint frames, jint channels,
    jdoubleArray halfTaps, jint radius, jfloatArray output) {
    if (!output || frames <= 0 || (channels != 1 && channels != 2)) return JNI_FALSE;
    const jint outFrames = frames / 2 + (frames & 1);
    if (static_cast<int64_t>(env->GetArrayLength(output)) < static_cast<int64_t>(outFrames) * channels) return JNI_FALSE;
    jfloat* dst = env->GetFloatArrayElements(output, nullptr);
    if (!dst) return JNI_FALSE;
    const bool ok = runDecimateSteep(env, input, frames, channels, halfTaps, radius,
                                     [dst](jint idx, float val) { dst[idx] = val; });
    env->ReleaseFloatArrayElements(output, dst, ok ? 0 : JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeDsp_decimateSteepToShorts(
    JNIEnv* env, jobject, jfloatArray input, jint frames, jint channels,
    jdoubleArray halfTaps, jint radius, jshortArray output) {
    if (!output || frames <= 0 || (channels != 1 && channels != 2)) return JNI_FALSE;
    const jint outFrames = frames / 2 + (frames & 1);
    if (static_cast<int64_t>(env->GetArrayLength(output)) < static_cast<int64_t>(outFrames) * channels) return JNI_FALSE;
    jshort* dst = env->GetShortArrayElements(output, nullptr);
    if (!dst) return JNI_FALSE;
    const bool ok = runDecimateSteep(env, input, frames, channels, halfTaps, radius,
                                     [dst](jint idx, float val) {
                                         const float safe = std::isfinite(val) ? val : 0.0f;
                                         const float clamped = std::clamp(safe, -1.0f, 1.0f);
                                         dst[idx] = static_cast<jshort>(static_cast<int>(clamped * 32767.0f));
                                     });
    env->ReleaseShortArrayElements(output, dst, ok ? 0 : JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
