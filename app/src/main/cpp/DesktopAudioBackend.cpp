#include "AudioEngine.h"
#include <atomic>
#include <chrono>
#include <cstring>
#include <thread>
#include <vector>

#ifdef _WIN32
#define NOMINMAX
#include <windows.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#endif

namespace boom {

class DesktopAudioBackend final : public AudioStreamBackend {
    Engine& engine;
    std::atomic<bool> running{false};
    std::atomic<bool> opened{false};
    std::atomic<int> currentBufferFrames{512};
    std::thread renderThread;

public:
    explicit DesktopAudioBackend(Engine& owner) : engine(owner) {}

    ~DesktopAudioBackend() override {
        close();
    }

    int openAndStart(int /*deviceId*/, int64_t& streamFrameOrigin, uint64_t currentMixerClock) override {
        close();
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

    int64_t presentationTime(int64_t /*frame*/, int64_t /*streamFrameOrigin*/) const override {
        return 0;
    }

    int bufferFrames() const override {
        return currentBufferFrames.load(std::memory_order_relaxed);
    }

    int xruns() const override {
        return 0;
    }

private:
    void runLoop() {
#ifdef _WIN32
        const HRESULT comHr = CoInitializeEx(nullptr, COINIT_MULTITHREADED);
        IMMDeviceEnumerator* enumerator = nullptr;
        IMMDevice* device = nullptr;
        IAudioClient* audioClient = nullptr;
        IAudioRenderClient* renderClient = nullptr;

        auto cleanup = [&]() {
            if (audioClient) { audioClient->Stop(); audioClient->Release(); audioClient = nullptr; }
            if (renderClient) { renderClient->Release(); renderClient = nullptr; }
            if (device) { device->Release(); device = nullptr; }
            if (enumerator) { enumerator->Release(); enumerator = nullptr; }
            if (SUCCEEDED(comHr)) CoUninitialize();
        };

        if (FAILED(CoCreateInstance(__uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL,
                                    __uuidof(IMMDeviceEnumerator), reinterpret_cast<void**>(&enumerator))) ||
            FAILED(enumerator->GetDefaultAudioEndpoint(eRender, eConsole, &device)) ||
            FAILED(device->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                                    reinterpret_cast<void**>(&audioClient)))) {
            cleanup();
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

        const REFERENCE_TIME requestedDuration = 200000; // 20 ms
        const DWORD flags = AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY;
        if (FAILED(audioClient->Initialize(AUDCLNT_SHAREMODE_SHARED, flags, requestedDuration, 0,
                                           reinterpret_cast<const WAVEFORMATEX*>(&wf), nullptr))) {
            cleanup();
            runFallbackLoop();
            return;
        }

        UINT32 bufFrames = 0;
        if (FAILED(audioClient->GetBufferSize(&bufFrames)) || bufFrames == 0 ||
            FAILED(audioClient->GetService(__uuidof(IAudioRenderClient), reinterpret_cast<void**>(&renderClient))) ||
            FAILED(audioClient->Start())) {
            cleanup();
            runFallbackLoop();
            return;
        }
        currentBufferFrames.store(static_cast<int>(bufFrames), std::memory_order_relaxed);

        while (running.load(std::memory_order_acquire)) {
            UINT32 padding = 0;
            if (FAILED(audioClient->GetCurrentPadding(&padding))) break;
            const UINT32 available = (bufFrames > padding) ? (bufFrames - padding) : 0;
            if (available >= 64) {
                BYTE* data = nullptr;
                if (SUCCEEDED(renderClient->GetBuffer(available, &data)) && data) {
                    const auto begin = std::chrono::steady_clock::now();
                    engine.renderFloatBlock(reinterpret_cast<float*>(data), static_cast<int32_t>(available), 2);
                    const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                        std::chrono::steady_clock::now() - begin).count();
                    engine.recordCallbackDurationNs(ns);
                    renderClient->ReleaseBuffer(available, 0);
                }
            }
            std::this_thread::sleep_for(std::chrono::milliseconds(3));
        }
        cleanup();
#else
        runFallbackLoop();
#endif
    }

    void runFallbackLoop() {
        constexpr int32_t blockFrames = 512;
        currentBufferFrames.store(blockFrames, std::memory_order_relaxed);
        std::vector<float> scratch(static_cast<size_t>(blockFrames) * 2, 0.f);
        const auto period = std::chrono::microseconds(static_cast<int64_t>(blockFrames * 1000000.0 / rate));
        auto nextWake = std::chrono::steady_clock::now();
        while (running.load(std::memory_order_acquire)) {
            const auto begin = std::chrono::steady_clock::now();
            engine.renderFloatBlock(scratch.data(), blockFrames, 2);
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
