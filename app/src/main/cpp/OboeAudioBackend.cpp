#include "AudioEngine.h"
#include <oboe/Oboe.h>
#include <algorithm>
#include <chrono>
#include <cstring>
#include <time.h>

namespace boom {

class OboeAudioBackend final : public AudioStreamBackend {
    struct CallbackBridge final : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
        std::mutex errorMutex;
        std::atomic<OboeAudioBackend*> owner{nullptr};
        explicit CallbackBridge(OboeAudioBackend* backend) : owner(backend) {}
        void detach() {
            std::lock_guard<std::mutex> lock(errorMutex);
            owner.store(nullptr, std::memory_order_release);
        }
        oboe::DataCallbackResult onAudioReady(oboe::AudioStream* s, void* data, int32_t frames) override {
            OboeAudioBackend* b = owner.load(std::memory_order_acquire);
            if (!b) return oboe::DataCallbackResult::Stop;
            return b->handleAudioReady(s, data, frames);
        }
        void onErrorAfterClose(oboe::AudioStream* s, oboe::Result r) override {
            std::lock_guard<std::mutex> lock(errorMutex);
            OboeAudioBackend* b = owner.load(std::memory_order_acquire);
            if (b) b->handleErrorAfterClose(s, r);
        }
    };

    Engine& engine;
    std::shared_ptr<CallbackBridge> callbacksBridge;
    std::shared_ptr<oboe::AudioStream> stream;
    std::atomic<oboe::AudioStream*> activeStreamRaw{nullptr};

public:
    explicit OboeAudioBackend(Engine& owner)
        : engine(owner), callbacksBridge(std::make_shared<CallbackBridge>(this)) {}

    ~OboeAudioBackend() override {
        close();
        if (callbacksBridge) callbacksBridge->detach();
    }

    void close() override {
        activeStreamRaw.store(nullptr, std::memory_order_release);
        if (stream) {
            stream->requestStop();
            stream->close();
            stream.reset();
        }
    }

    bool isOpen() const override {
        return static_cast<bool>(stream);
    }

    int openAndStart(int deviceId, int64_t& streamFrameOrigin, uint64_t currentMixerClock) override {
        close();
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setFormatConversionAllowed(true)
            ->setChannelCount(2)
            ->setChannelConversionAllowed(true)
            ->setSampleRate(rate)
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            ->setUsage(oboe::Usage::Game)
            ->setContentType(oboe::ContentType::Music)
            ->setDataCallback(callbacksBridge)
            ->setErrorCallback(callbacksBridge);
        if (deviceId > 0) builder.setDeviceId(deviceId);

        auto openValidated = [&]() {
            close();
            auto status = builder.openStream(stream);
            if (status == oboe::Result::OK && (!stream || stream->getSampleRate() != rate)) {
                close();
                return oboe::Result::ErrorInvalidRate;
            }
            if (status == oboe::Result::OK) {
                activeStreamRaw.store(stream.get(), std::memory_order_release);
            }
            return status;
        };

        auto result = openValidated();
        if (result != oboe::Result::OK) {
            builder.setSharingMode(oboe::SharingMode::Shared);
            result = openValidated();
        }
        if (result != oboe::Result::OK && deviceId > 0) {
            builder.setDeviceId(oboe::kUnspecified);
            result = openValidated();
        }
        if (result != oboe::Result::OK) {
            builder.setChannelCount(1);
            if (deviceId > 0) builder.setDeviceId(deviceId);
            result = openValidated();
            if (result != oboe::Result::OK && deviceId > 0) {
                builder.setDeviceId(oboe::kUnspecified);
                result = openValidated();
            }
        }
        if (result != oboe::Result::OK) {
            builder.setPerformanceMode(oboe::PerformanceMode::None);
            builder.setSharingMode(oboe::SharingMode::Shared);
            builder.setChannelCount(2);
            if (deviceId > 0) builder.setDeviceId(deviceId);
            result = openValidated();
            if (result != oboe::Result::OK && deviceId > 0) {
                builder.setDeviceId(oboe::kUnspecified);
                result = openValidated();
            }
            if (result != oboe::Result::OK) {
                builder.setChannelCount(1);
                if (deviceId > 0) builder.setDeviceId(deviceId);
                result = openValidated();
                if (result != oboe::Result::OK && deviceId > 0) {
                    builder.setDeviceId(oboe::kUnspecified);
                    result = openValidated();
                }
            }
        }
        if (result == oboe::Result::OK) {
            const int32_t burst = stream->getFramesPerBurst();
            if (burst > 0) {
                // Only shorten the queue when the negotiated stream is low latency.
                const bool fast = stream->getPerformanceMode() == oboe::PerformanceMode::LowLatency;
                const int32_t preferred = fast ? std::max<int32_t>(burst * 4, 384)
                                               : std::max<int32_t>(burst * 8, 768);
                stream->setBufferSizeInFrames(std::min(preferred, stream->getBufferCapacityInFrames()));
            }
            streamFrameOrigin = static_cast<int64_t>(currentMixerClock);
            result = stream->requestStart();
        }
        return static_cast<int>(result);
    }

    int64_t presentationTime(int64_t frame, int64_t streamFrameOrigin) const override {
        if (!stream || frame < streamFrameOrigin) return 0;
        const auto timestamp = stream->getTimestamp(CLOCK_MONOTONIC);
        if (!timestamp) return 0;
        const auto t = timestamp.value();
        if (t.timestamp <= 0 || t.position < 0) return 0;
        const auto frameDelta = frame - streamFrameOrigin - t.position;
        return t.timestamp + static_cast<int64_t>(std::llround(frameDelta * (1e9 / rate)));
    }

    int bufferFrames() const override {
        return stream ? stream->getBufferSizeInFrames() : 0;
    }

    int xruns() const override {
        if (!stream) return 0;
        auto r = stream->getXRunCount();
        return r ? r.value() : 0;
    }

    int audioEngineMode() const override {
        if (!stream) return -1;
        return stream->getAudioApi() == oboe::AudioApi::OpenSLES ? 11 : 10;
    }

    oboe::DataCallbackResult handleAudioReady(oboe::AudioStream* s, void* data, int32_t frames) {
        if (!s || !data || frames <= 0) return oboe::DataCallbackResult::Stop;
        const auto begin = std::chrono::steady_clock::now();
        const int32_t channels = std::max<int32_t>(1, s->getChannelCount());
        if (s->getFormat() == oboe::AudioFormat::Float) {
            engine.renderFloatBlock(static_cast<float*>(data), frames, channels);
        } else if (s->getFormat() == oboe::AudioFormat::I16 && channels <= 8) {
            engine.renderI16Block(static_cast<int16_t*>(data), frames, channels);
        } else {
            const size_t bytes = static_cast<size_t>(frames) * static_cast<size_t>(channels) *
                static_cast<size_t>(std::max<int32_t>(1, s->getBytesPerSample()));
            std::memset(data, 0, bytes);
        }
        const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now() - begin).count();
        engine.recordCallbackDurationNs(ns);
        return oboe::DataCallbackResult::Continue;
    }

    void handleErrorAfterClose(oboe::AudioStream* s, oboe::Result) {
        oboe::AudioStream* current = activeStreamRaw.load(std::memory_order_acquire);
        if (!current || s != current) return;
        engine.handleStreamError();
    }
};

std::unique_ptr<AudioStreamBackend> createPlatformAudioBackend(Engine& engine) {
    return std::make_unique<OboeAudioBackend>(engine);
}

std::vector<std::string> listPlatformOutputDevices() {
    return {};
}

} // namespace boom
