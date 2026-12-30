#pragma once
#include "AudioCore.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <memory>
#include <mutex>
#include <new>
#include <string>
#include <unordered_map>
#include <vector>
#if defined(__aarch64__) && defined(__ARM_NEON)
#include <arm_neon.h>
#elif defined(__SSE2__) || defined(_M_X64)
#include <emmintrin.h>
#endif

namespace boom {

class Engine;

class AudioStreamBackend {
public:
    virtual ~AudioStreamBackend() = default;
    virtual int openAndStart(int deviceId, int64_t& streamFrameOrigin, uint64_t currentMixerClock) = 0;
    virtual void close() = 0;
    virtual bool isOpen() const = 0;
    virtual int64_t presentationTime(int64_t frame, int64_t streamFrameOrigin) const = 0;
    virtual int bufferFrames() const = 0;
    virtual int xruns() const = 0;
    virtual int audioEngineMode() const { return 0; }
};

std::unique_ptr<AudioStreamBackend> createPlatformAudioBackend(Engine& engine);
std::vector<std::string> listPlatformOutputDevices();

class Engine final {
    std::unique_ptr<AudioStreamBackend> backend;
    std::unordered_map<uint64_t, std::unique_ptr<Sample>> samples;
    uint64_t nextId = 1;
    std::atomic<bool> restart{true};
    bool suspended = false;
    int device = 0;
    int64_t streamFrameOrigin = 0;
    std::atomic<int64_t> callbackCount{0}, maxCallbackNs{0};
    std::array<std::atomic<int64_t>, 32> callbackHistogram{};

public:
    Mixer mixer;
    std::mutex control; // JNI/control only. The data callback never touches it.
    int error = 0;

    Engine() : backend(createPlatformAudioBackend(*this)) {}
    ~Engine() {
        close();
        backend.reset();
        mixer.reset();
        collect();
    }

    void close() {
        if (backend) backend->close();
    }

    size_t sampleBytesUsed() const {
        size_t used = 0;
        for (const auto& entry : samples) {
            used += (entry.second->pcm.capacity() + entry.second->right.capacity() + entry.second->attacks.capacity()) * sizeof(float);
        }
        return used;
    }

    void service() {
        collect();
        if (suspended || !restart.exchange(false, std::memory_order_acq_rel)) return;
        if (!backend) return;
        error = backend->openAndStart(device, streamFrameOrigin, mixer.clock.load(std::memory_order_acquire));
        if (error != 0) {
            close();
            restart.store(true, std::memory_order_release);
        }
    }

    int64_t presentationTime(int64_t frame) const {
        if (!backend || frame < streamFrameOrigin) return 0;
        return backend->presentationTime(frame, streamFrameOrigin);
    }

    void setDevice(int value) {
        if (value != device || (backend && backend->audioEngineMode() == -1)) {
            device = value;
            restart.store(true, std::memory_order_release);
        }
    }

    void suspend(bool value) {
        if (suspended == value) return;
        suspended = value;
        if (value) {
            close();
            mixer.reset();
            collect();
        } else {
            restart.store(true, std::memory_order_release);
        }
    }

    void renderFloatBlock(float* data, int32_t frames, int32_t channels) {
        mixer.render(data, frames, channels);
    }

    static void convertI16(const float* scratch, int16_t* output, size_t total) {
        size_t i = 0;
        // Both vector paths silence non-finite lanes before saturating PCM.
#if defined(__aarch64__) && defined(__ARM_NEON)
        const auto convert = [](float32x4_t x) {
            const auto finite = vcltq_u32(vandq_u32(vreinterpretq_u32_f32(x),
                vdupq_n_u32(0x7fffffffU)), vdupq_n_u32(0x7f800000U));
            x = vbslq_f32(finite, x, vdupq_n_f32(0.f));
            x = vmaxq_f32(vdupq_n_f32(-1.f), vminq_f32(x, vdupq_n_f32(1.f)));
            return vqmovn_s32(vcvtnq_s32_f32(vmulq_n_f32(x, 32767.f)));
        };
        for (; i + 8 <= total; i += 8) {
            vst1q_s16(output + i, vcombine_s16(convert(vld1q_f32(scratch + i)),
                                              convert(vld1q_f32(scratch + i + 4))));
        }
#elif defined(__SSE2__) || defined(_M_X64)
        const auto convert = [](__m128 x) {
            const auto bits = _mm_and_si128(_mm_castps_si128(x), _mm_set1_epi32(0x7fffffff));
            const auto finite = _mm_cmplt_epi32(bits, _mm_set1_epi32(0x7f800000));
            x = _mm_and_ps(x, _mm_castsi128_ps(finite));
            x = _mm_max_ps(_mm_set1_ps(-1.f), _mm_min_ps(x, _mm_set1_ps(1.f)));
            return _mm_cvtps_epi32(_mm_mul_ps(x, _mm_set1_ps(32767.f)));
        };
        for (; i + 8 <= total; i += 8) {
            const auto samples = _mm_packs_epi32(convert(_mm_loadu_ps(scratch + i)),
                                                 convert(_mm_loadu_ps(scratch + i + 4)));
            _mm_storeu_si128(reinterpret_cast<__m128i*>(output + i), samples);
        }
#endif
        for (; i < total; i++) {
            const float clamped = std::isfinite(scratch[i]) ? std::clamp(scratch[i], -1.0f, 1.0f) : 0.0f;
            output[i] = static_cast<int16_t>(std::lrintf(clamped * 32767.0f));
        }
    }

    void renderI16Block(int16_t* dst, int32_t frames, int32_t channels) {
        if (!dst || frames <= 0 || channels <= 0 || channels > 8) return;
        constexpr int32_t kChunk = 256;
        float scratch[kChunk * 8];
        int32_t done = 0;
        while (done < frames) {
            const int32_t step = std::min(kChunk, frames - done);
            mixer.render(scratch, step, channels);
            const int32_t total = step * channels;
            convertI16(scratch, dst + static_cast<size_t>(done) * channels, total);
            done += step;
        }
    }

    void recordCallbackDurationNs(int64_t ns) {
        int64_t previous = maxCallbackNs.load(std::memory_order_relaxed);
        if (ns > previous) maxCallbackNs.store(ns, std::memory_order_relaxed);
        int bin = 0;
        for (int64_t us = ns / 1000; us > 1 && bin < 31; us >>= 1) ++bin;
        callbackHistogram[bin].fetch_add(1, std::memory_order_relaxed);
        callbackCount.fetch_add(1, std::memory_order_relaxed);
    }

    void handleStreamError() {
        restart.store(true, std::memory_order_release);
    }

    // Control thread only. Require a consistent bias in every window so bass
    // transients and deliberately asymmetric short hits pass through unchanged.
    static void centerPreview(std::vector<float>& pcm) {
        if (pcm.size() < 24000 || std::abs(pcm.front()) < .008f ||
            std::abs(pcm.back()) < .008f) return;
        double mean = 0;
        float low = 1.f, high = -1.f;
        for (size_t block = 0; block < 8; ++block) {
            const size_t a = pcm.size() * block / 8;
            const size_t b = pcm.size() * (block + 1) / 8;
            double sum = 0;
            for (size_t i = a; i < b; ++i) sum += pcm[i];
            const float m = static_cast<float>(sum / (b - a));
            if (!std::isfinite(m) || std::abs(m) < .008f || std::abs(m) > .12f) return;
            low = std::min(low, m);
            high = std::max(high, m);
            if (high - low > .004f) return;
            mean += m / 8.0;
        }
        const float bias = static_cast<float>(mean);
        if (std::abs(pcm.front()-bias) >= std::abs(pcm.front()) ||
            std::abs(pcm.back()-bias) >= std::abs(pcm.back())) return;
        for (auto& x : pcm) x -= bias;
    }

    uint64_t put(std::unique_ptr<Sample> sample) {
        if (!sample->attackFrames && !sample->mallet && !sample->fm) {
            centerPreview(sample->pcm);
            centerPreview(sample->right);
        }
        sample->id = nextId++;
        uint64_t id = sample->id;
        samples.emplace(id, std::move(sample));
        return id;
    }

    Sample* find(uint64_t id) {
        auto it = samples.find(id);
        return it == samples.end() ? nullptr : it->second.get();
    }

    bool play(uint64_t id, int group, uint64_t frame, float gain) {
        auto* sample = find(id);
        if (!sample || sample->retired) return false;
        sample->refs.fetch_add(1, std::memory_order_relaxed);
        Command c;
        c.kind = Kind::Play;
        c.sample = sample;
        c.group = group;
        c.frame = frame;
        c.gain = std::clamp(gain, 0.0f, 4.0f);
        if (mixer.enqueue(c)) return true;
        sample->refs.fetch_sub(1, std::memory_order_release);
        return false;
    }

    void retire(uint64_t id) {
        if (auto* sample = find(id)) sample->retired = true;
    }

    void collect() {
        for (auto it = samples.begin(); it != samples.end();) {
            auto& s = *it->second;
            if (s.retired && s.refs.load(std::memory_order_acquire) == 0) it = samples.erase(it);
            else ++it;
        }
    }

    int bufferFrames() const { return backend ? backend->bufferFrames() : 0; }
    int xruns() const { return backend ? backend->xruns() : 0; }
    int audioEngineMode() const { return backend ? backend->audioEngineMode() : 0; }
    int64_t callbacks() const { return callbackCount.load(std::memory_order_relaxed); }
    int64_t worstNs() const { return maxCallbackNs.load(std::memory_order_relaxed); }
    int64_t p99Micros() const {
        const int64_t count = callbacks();
        if (count <= 0) return 0;
        const int64_t target = count - count / 100;
        int64_t sum = 0;
        for (int i = 0; i < 32; i++) {
            sum += callbackHistogram[i].load(std::memory_order_relaxed);
            if (sum >= target) return int64_t{1} << (i + 1);
        }
        return 0;
    }
};

} // namespace boom
