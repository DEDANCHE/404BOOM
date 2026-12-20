#include "AudioEngine.h"
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstring>
#include <string>
#include <thread>
#include <vector>

#ifdef _WIN32
#define NOMINMAX
#include <windows.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#elif defined(__APPLE__)
#include <AudioToolbox/AudioToolbox.h>
#elif defined(BOOM_HAVE_ALSA)
#include <alsa/asoundlib.h>
#endif

namespace boom {

class DesktopAudioBackend final : public AudioStreamBackend {
    Engine& engine;
    std::atomic<bool> running{false};
    std::atomic<bool> opened{false};
    std::atomic<int> currentBufferFrames{512};
    std::atomic<int> xrunCount{0};
    std::atomic<int> activeDeviceId{0};
    std::atomic<int> engineModeValue{0};
    std::atomic<int64_t> lastRenderedFrame{0};
    std::atomic<int64_t> lastRenderTimeNs{0};
    std::thread renderThread;

public:
    explicit DesktopAudioBackend(Engine& owner) : engine(owner) {}

    ~DesktopAudioBackend() override {
        close();
    }

    int openAndStart(int deviceId, int64_t& streamFrameOrigin, uint64_t currentMixerClock) override {
        close();
        activeDeviceId.store(deviceId, std::memory_order_release);
        engineModeValue.store(0, std::memory_order_relaxed);
        lastRenderedFrame.store(0, std::memory_order_relaxed);
        lastRenderTimeNs.store(0, std::memory_order_relaxed);
        xrunCount.store(0, std::memory_order_relaxed);
        streamFrameOrigin = static_cast<int64_t>(currentMixerClock);
        running.store(true, std::memory_order_release);
        opened.store(true, std::memory_order_release);
        renderThread = std::thread([this]() { runLoop(); });
        return 0;
    }

    void close() override {
        running.store(false, std::memory_order_release);
        if (renderThread.joinable()) {
            renderThread.join();
        }
        opened.store(false, std::memory_order_release);
    }

    bool isOpen() const override {
        return opened.load(std::memory_order_acquire);
    }

    int64_t presentationTime(int64_t frame, int64_t streamFrameOrigin) const override {
        if (!isOpen() || frame < streamFrameOrigin) return 0;
        const int64_t refNs = lastRenderTimeNs.load(std::memory_order_acquire);
        if (refNs <= 0) return 0;
        const int64_t refFrames = lastRenderedFrame.load(std::memory_order_acquire);
        const int64_t frameDelta = (frame - streamFrameOrigin) - refFrames + currentBufferFrames.load(std::memory_order_relaxed);
        return refNs + static_cast<int64_t>(std::llround(frameDelta * (1e9 / rate)));
    }

    int bufferFrames() const override {
        return currentBufferFrames.load(std::memory_order_relaxed);
    }

    int xruns() const override {
        return xrunCount.load(std::memory_order_relaxed);
    }

    int audioEngineMode() const override {
        return engineModeValue.load(std::memory_order_relaxed);
    }

private:
    void recordRenderedFrames(int32_t frames) {
        if (frames <= 0) return;
        lastRenderedFrame.fetch_add(frames, std::memory_order_acq_rel);
        const int64_t nowNs = std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
        lastRenderTimeNs.store(nowNs, std::memory_order_release);
    }

    void runLoop() {
#ifdef _WIN32
        SetThreadPriority(GetCurrentThread(), THREAD_PRIORITY_TIME_CRITICAL);
        const HRESULT comHr = CoInitializeEx(nullptr, COINIT_MULTITHREADED);

        int deviceRetries = 0;
        constexpr int maxDeviceRetries = 8;
        while (running.load(std::memory_order_acquire)) {
            IMMDeviceEnumerator* enumerator = nullptr;
            IMMDevice* device = nullptr;
            IAudioClient* audioClient = nullptr;
            IAudioRenderClient* renderClient = nullptr;
            HANDLE bufferEvent = nullptr;

            auto releaseSession = [&]() {
                if (audioClient) { audioClient->Stop(); }
                if (renderClient) { renderClient->Release(); renderClient = nullptr; }
                if (audioClient) { audioClient->Release(); audioClient = nullptr; }
                if (bufferEvent) { CloseHandle(bufferEvent); bufferEvent = nullptr; }
                if (device) { device->Release(); device = nullptr; }
                if (enumerator) { enumerator->Release(); enumerator = nullptr; }
            };

            if (FAILED(CoCreateInstance(__uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL,
                                        __uuidof(IMMDeviceEnumerator), reinterpret_cast<void**>(&enumerator)))) {
                releaseSession();
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }
            const int devId = (deviceRetries == 0) ? activeDeviceId.load(std::memory_order_acquire) : 0;
            if (devId > 0) {
                IMMDeviceCollection* collection = nullptr;
                if (SUCCEEDED(enumerator->EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE, &collection)) && collection) {
                    UINT count = 0;
                    if (SUCCEEDED(collection->GetCount(&count)) && static_cast<UINT>(devId - 1) < count) {
                        collection->Item(static_cast<UINT>(devId - 1), &device);
                    }
                    collection->Release();
                }
            }
            if ((!device && FAILED(enumerator->GetDefaultAudioEndpoint(eRender, eConsole, &device))) ||
                !device ||
                FAILED(device->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                                        reinterpret_cast<void**>(&audioClient)))) {
                releaseSession();
                if (++deviceRetries <= maxDeviceRetries && running.load(std::memory_order_acquire)) {
                    std::this_thread::sleep_for(std::chrono::milliseconds(250));
                    continue;
                }
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }

            WAVEFORMATEXTENSIBLE wf{};
            wf.Format.wFormatTag = WAVE_FORMAT_EXTENSIBLE;
            wf.Format.nChannels = 2;
            wf.Format.nSamplesPerSec = static_cast<DWORD>(rate);
            wf.Format.wBitsPerSample = 32;
            wf.Format.nBlockAlign = (wf.Format.nChannels * wf.Format.wBitsPerSample) / 8;
            wf.Format.nAvgBytesPerSec = wf.Format.nSamplesPerSec * wf.Format.nBlockAlign;
            wf.Format.cbSize = sizeof(WAVEFORMATEXTENSIBLE) - sizeof(WAVEFORMATEX);
            wf.Samples.wValidBitsPerSample = 32;
            wf.dwChannelMask = SPEAKER_FRONT_LEFT | SPEAKER_FRONT_RIGHT;
            wf.SubFormat = KSDATAFORMAT_SUBTYPE_IEEE_FLOAT;

            const REFERENCE_TIME requestedDuration = 400000; // 40 ms
            const DWORD baseFlags = AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY;
            bool useEventMode = false;
            bufferEvent = CreateEventW(nullptr, FALSE, FALSE, nullptr);
            if (bufferEvent &&
                SUCCEEDED(audioClient->Initialize(AUDCLNT_SHAREMODE_SHARED,
                                                  baseFlags | AUDCLNT_STREAMFLAGS_EVENTCALLBACK,
                                                  requestedDuration, 0,
                                                  reinterpret_cast<const WAVEFORMATEX*>(&wf), nullptr)) &&
                SUCCEEDED(audioClient->SetEventHandle(bufferEvent))) {
                useEventMode = true;
                engineModeValue.store(1, std::memory_order_relaxed);
            } else {
                if (bufferEvent) {
                    CloseHandle(bufferEvent);
                    bufferEvent = nullptr;
                }
                if (audioClient) {
                    audioClient->Release();
                    audioClient = nullptr;
                }
                if (FAILED(device->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                                            reinterpret_cast<void**>(&audioClient))) ||
                    FAILED(audioClient->Initialize(AUDCLNT_SHAREMODE_SHARED, baseFlags, requestedDuration, 0,
                                                   reinterpret_cast<const WAVEFORMATEX*>(&wf), nullptr))) {
                    releaseSession();
                    if (++deviceRetries <= maxDeviceRetries && running.load(std::memory_order_acquire)) {
                        std::this_thread::sleep_for(std::chrono::milliseconds(250));
                        continue;
                    }
                    if (SUCCEEDED(comHr)) CoUninitialize();
                    runFallbackLoop();
                    return;
                }
                engineModeValue.store(0, std::memory_order_relaxed);
            }

            UINT32 bufFrames = 0;
            if (FAILED(audioClient->GetBufferSize(&bufFrames)) || bufFrames == 0 ||
                FAILED(audioClient->GetService(__uuidof(IAudioRenderClient), reinterpret_cast<void**>(&renderClient)))) {
                releaseSession();
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }
            BYTE* preData = nullptr;
            if (SUCCEEDED(renderClient->GetBuffer(bufFrames, &preData)) && preData) {
                std::memset(preData, 0, static_cast<size_t>(bufFrames) * 2 * sizeof(float));
                renderClient->ReleaseBuffer(bufFrames, AUDCLNT_BUFFERFLAGS_SILENT);
            }
            if (FAILED(audioClient->Start())) {
                releaseSession();
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }
            currentBufferFrames.store(static_cast<int>(bufFrames), std::memory_order_relaxed);
            deviceRetries = 0;
            bool deviceInvalidated = false;

            while (running.load(std::memory_order_acquire)) {
                if (useEventMode) {
                    WaitForSingleObject(bufferEvent, 50);
                    if (!running.load(std::memory_order_acquire)) break;
                }
                UINT32 padding = 0;
                const HRESULT padHr = audioClient->GetCurrentPadding(&padding);
                if (FAILED(padHr)) {
                    deviceInvalidated = (padHr == AUDCLNT_E_DEVICE_INVALIDATED);
                    break;
                }
                const UINT32 available = (bufFrames > padding) ? (bufFrames - padding) : 0;
                if (available >= bufFrames) {
                    xrunCount.fetch_add(1, std::memory_order_relaxed);
                }
                if (available > 0) {
                    BYTE* data = nullptr;
                    const HRESULT bufHr = renderClient->GetBuffer(available, &data);
                    if (bufHr == AUDCLNT_E_DEVICE_INVALIDATED) {
                        deviceInvalidated = true;
                        break;
                    }
                    if (SUCCEEDED(bufHr) && data) {
                        const auto begin = std::chrono::steady_clock::now();
                        engine.renderFloatBlock(reinterpret_cast<float*>(data), static_cast<int32_t>(available), 2);
                        recordRenderedFrames(static_cast<int32_t>(available));
                        const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                            std::chrono::steady_clock::now() - begin).count();
                        engine.recordCallbackDurationNs(ns);
                        renderClient->ReleaseBuffer(available, 0);
                    }
                }
                if (!useEventMode) {
                    std::this_thread::sleep_for(std::chrono::milliseconds(4));
                }
            }
            releaseSession();
            if (deviceInvalidated && running.load(std::memory_order_acquire)) {
                std::this_thread::sleep_for(std::chrono::milliseconds(250));
                continue;
            }
            break;
        }
        if (SUCCEEDED(comHr)) CoUninitialize();
#elif defined(__APPLE__)
        runCoreAudioLoop();
#elif defined(BOOM_HAVE_ALSA)
        runAlsaLoop();
#else
        runFallbackLoop();
#endif
    }

#if defined(__APPLE__)
    static void coreAudioCallback(void* userData, AudioQueueRef queue, AudioQueueBufferRef buffer) {
        auto* self = static_cast<DesktopAudioBackend*>(userData);
        if (!self || !self->running.load(std::memory_order_acquire)) return;
        constexpr int32_t blockFrames = 512;
        const auto begin = std::chrono::steady_clock::now();
        self->engine.renderFloatBlock(static_cast<float*>(buffer->mAudioData), blockFrames, 2);
        self->recordRenderedFrames(blockFrames);
        const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now() - begin).count();
        self->engine.recordCallbackDurationNs(ns);
        buffer->mAudioDataByteSize = static_cast<UInt32>(blockFrames * 2 * sizeof(float));
        AudioQueueEnqueueBuffer(queue, buffer, 0, nullptr);
    }

    void runCoreAudioLoop() {
        constexpr int32_t blockFrames = 512;
        constexpr int32_t numBuffers = 3;
        AudioStreamBasicDescription fmt{};
        fmt.mSampleRate = static_cast<Float64>(rate);
        fmt.mFormatID = kAudioFormatLinearPCM;
        fmt.mFormatFlags = kAudioFormatFlagIsFloat | kAudioFormatFlagIsPacked;
        fmt.mBytesPerPacket = sizeof(float) * 2;
        fmt.mFramesPerPacket = 1;
        fmt.mBytesPerFrame = sizeof(float) * 2;
        fmt.mChannelsPerFrame = 2;
        fmt.mBitsPerChannel = 32;

        AudioQueueRef queue = nullptr;
        if (AudioQueueNewOutput(&fmt, &DesktopAudioBackend::coreAudioCallback, this, nullptr, nullptr, 0, &queue) != noErr || !queue) {
            runFallbackLoop();
            return;
        }
        currentBufferFrames.store(blockFrames, std::memory_order_relaxed);
        engineModeValue.store(2, std::memory_order_relaxed);
        const UInt32 bufBytes = static_cast<UInt32>(blockFrames * 2 * sizeof(float));
        AudioQueueBufferRef buffers[numBuffers]{};
        for (int i = 0; i < numBuffers; ++i) {
            if (AudioQueueAllocateBuffer(queue, bufBytes, &buffers[i]) != noErr || !buffers[i]) {
                AudioQueueDispose(queue, true);
                runFallbackLoop();
                return;
            }
            std::memset(buffers[i]->mAudioData, 0, bufBytes);
            buffers[i]->mAudioDataByteSize = bufBytes;
            AudioQueueEnqueueBuffer(queue, buffers[i], 0, nullptr);
        }
        if (AudioQueueStart(queue, nullptr) != noErr) {
            AudioQueueDispose(queue, true);
            runFallbackLoop();
            return;
        }
        while (running.load(std::memory_order_acquire)) {
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
        }
        AudioQueueStop(queue, true);
        AudioQueueDispose(queue, true);
    }
#elif defined(BOOM_HAVE_ALSA)
    void runAlsaLoop() {
        constexpr int32_t blockFrames = 512;
        snd_pcm_t* pcm = nullptr;
        const int devId = activeDeviceId.load(std::memory_order_acquire);
        if (devId > 0) {
            const std::string devName = "plughw:" + std::to_string(devId - 1) + ",0";
            if (snd_pcm_open(&pcm, devName.c_str(), SND_PCM_STREAM_PLAYBACK, 0) < 0) {
                pcm = nullptr;
            }
        }
        if (!pcm && (snd_pcm_open(&pcm, "default", SND_PCM_STREAM_PLAYBACK, 0) < 0 || !pcm)) {
            runFallbackLoop();
            return;
        }
        if (snd_pcm_set_params(pcm,
                SND_PCM_FORMAT_FLOAT_LE,
                SND_PCM_ACCESS_RW_INTERLEAVED,
                2,
                static_cast<unsigned int>(rate),
                1,
                25000) < 0) {
            snd_pcm_close(pcm);
            runFallbackLoop();
            return;
        }
        currentBufferFrames.store(blockFrames, std::memory_order_relaxed);
        engineModeValue.store(3, std::memory_order_relaxed);
        std::vector<float> scratch(static_cast<size_t>(blockFrames) * 2, 0.f);
        while (running.load(std::memory_order_acquire)) {
            const auto begin = std::chrono::steady_clock::now();
            engine.renderFloatBlock(scratch.data(), blockFrames, 2);
            recordRenderedFrames(blockFrames);
            const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                std::chrono::steady_clock::now() - begin).count();
            engine.recordCallbackDurationNs(ns);
            snd_pcm_sframes_t written = snd_pcm_writei(pcm, scratch.data(), static_cast<snd_pcm_uframes_t>(blockFrames));
            if (written < 0) {
                if (written == -EPIPE) {
                    xrunCount.fetch_add(1, std::memory_order_relaxed);
                    snd_pcm_prepare(pcm);
                } else {
                    snd_pcm_recover(pcm, static_cast<int>(written), 1);
                }
            }
        }
        snd_pcm_drain(pcm);
        snd_pcm_close(pcm);
    }
#endif

    void runFallbackLoop() {
        constexpr int32_t blockFrames = 512;
        currentBufferFrames.store(blockFrames, std::memory_order_relaxed);
        std::vector<float> scratch(static_cast<size_t>(blockFrames) * 2, 0.f);
        const auto period = std::chrono::microseconds(static_cast<int64_t>(blockFrames * 1000000.0 / rate));
        auto nextWake = std::chrono::steady_clock::now();
        while (running.load(std::memory_order_acquire)) {
            const auto begin = std::chrono::steady_clock::now();
            engine.renderFloatBlock(scratch.data(), blockFrames, 2);
            recordRenderedFrames(blockFrames);
            const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                std::chrono::steady_clock::now() - begin).count();
            engine.recordCallbackDurationNs(ns);
            nextWake += period;
            std::this_thread::sleep_until(nextWake);
        }
    }
};

std::unique_ptr<AudioStreamBackend> createPlatformAudioBackend(Engine& engine) {
    return std::make_unique<DesktopAudioBackend>(engine);
}

} // namespace boom
