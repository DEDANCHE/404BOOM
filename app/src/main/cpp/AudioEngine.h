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
    std::vector<std::unique_ptr<GrooveBank>> banks;
    std::vector<std::unique_ptr<SeqBank>> sequences;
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

    void renderI16Block(int16_t* dst, int32_t frames, int32_t channels) {
        if (!dst || frames <= 0 || channels <= 0 || channels > 8) return;
        constexpr int32_t kChunk = 256;
        float scratch[kChunk * 8];
        int32_t done = 0;
        while (done < frames) {
            const int32_t step = std::min(kChunk, frames - done);
            mixer.render(scratch, step, channels);
            const int32_t total = step * channels;
            for (int32_t i = 0; i < total; i++) {
                const float clamped = std::isfinite(scratch[i]) ? std::clamp(scratch[i], -1.0f, 1.0f) : 0.0f;
                dst[done * channels + i] = static_cast<int16_t>(std::lrintf(clamped * 32767.0f));
            }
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

    uint64_t put(std::unique_ptr<Sample> sample) {
        sample->id = nextId++;
        uint64_t id = sample->id;
        samples.emplace(id, std::move(sample));
        return id;
    }

    Sample* find(uint64_t id) {
        auto it = samples.find(id);
        return it == samples.end() ? nullptr : it->second.get();
    }

    bool play(uint64_t id, int group, uint64_t frame, float gain, int track = -1) {
        auto* sample = find(id);
        if (!sample || sample->retired) return false;
        sample->refs.fetch_add(1, std::memory_order_relaxed);
        Command c;
        c.kind = Kind::Play;
        c.sample = sample;
        c.group = group;
        c.frame = frame;
        c.gain = std::clamp(gain, 0.0f, 4.0f);
        c.seqTrack = track;
        if (mixer.enqueue(c)) return true;
        sample->refs.fetch_sub(1, std::memory_order_release);
        return false;
    }

    void retire(uint64_t id) {
        if (auto* sample = find(id)) sample->retired = true;
    }

    void collect() {
        for (auto it = banks.begin(); it != banks.end();) {
            if ((*it)->finished.load(std::memory_order_acquire)) {
                for (auto* sample : (*it)->samples) if (sample) sample->refs.fetch_sub(1, std::memory_order_release);
                it = banks.erase(it);
            } else ++it;
        }
        for (auto it = sequences.begin(); it != sequences.end();) {
            if ((*it)->finished.load(std::memory_order_acquire)) {
                for (auto* sample : (*it)->samples) if (sample) sample->refs.fetch_sub(1, std::memory_order_release);
                it = sequences.erase(it);
            } else ++it;
        }
        for (auto it = samples.begin(); it != samples.end();) {
            auto& s = *it->second;
            if (s.retired && s.refs.load(std::memory_order_acquire) == 0) it = samples.erase(it);
            else ++it;
        }
    }

    bool groove(std::unique_ptr<GrooveBank> bank) {
        try {
            // Grow the owner list while the caller's bank is still available for rollback.
            banks.emplace_back();
        } catch (const std::bad_alloc&) {
            for (auto* sample : bank->samples) {
                if (sample) sample->refs.fetch_sub(1, std::memory_order_release);
            }
            return false;
        }
        banks.back() = std::move(bank);

        Command command;
        command.kind = Kind::Groove;
        command.bank = banks.back().get();
        if (mixer.enqueue(command)) return true;

        for (auto* sample : banks.back()->samples) {
            if (sample) sample->refs.fetch_sub(1, std::memory_order_release);
        }
        banks.pop_back();
        return false;
    }

    bool sequence(std::unique_ptr<SeqBank> bank, bool immediate) {
        sequences.push_back(std::move(bank));
        auto* queued = sequences.back().get();
        for (auto* sample : queued->samples) if (sample) sample->refs.fetch_add(1, std::memory_order_relaxed);
        Command command;
        command.kind = Kind::Sequence;
        command.sequence = queued;
        command.seqImmediate = immediate;
        if (mixer.enqueue(command)) return true;
        for (auto* sample : queued->samples) if (sample) sample->refs.fetch_sub(1, std::memory_order_release);
        sequences.pop_back();
        return false;
    }

    bool containsRenderedFrame(double frame, uint64_t rendered) const {
        return backend && backend->isOpen() && !restart.load(std::memory_order_acquire) &&
            frame >= static_cast<double>(streamFrameOrigin) && frame < static_cast<double>(rendered);
    }

    bool renderOffline(float* data, int frames, float* stems, const int* stemIndex) {
        if (backend && backend->isOpen()) return false;
        mixer.render(data, frames, 2, stems, stemIndex);
        return true;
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
