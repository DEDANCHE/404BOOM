#include "AudioEngine.h"
#include <algorithm>
#include <atomic>
#include <cerrno>
#include <chrono>
#include <cmath>
#include <cstdlib>
#include <cstring>
#include <string>
#include <system_error>
#include <thread>
#include <utility>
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
    std::atomic<uint32_t> timingSeq{0};
#ifdef _WIN32
    HANDLE stopEvent = nullptr;
#endif
    std::thread renderThread;

public:
    explicit DesktopAudioBackend(Engine& owner) : engine(owner) {
#ifdef _WIN32
        stopEvent = CreateEventW(nullptr, TRUE, FALSE, nullptr);
#endif
    }

    ~DesktopAudioBackend() override {
        close();
#ifdef _WIN32
        if (stopEvent) { CloseHandle(stopEvent); stopEvent = nullptr; }
#endif
    }

    int openAndStart(int deviceId, int64_t& streamFrameOrigin, uint64_t currentMixerClock) override {
        close();
#ifdef _WIN32
        if (stopEvent) ResetEvent(stopEvent);
#endif
        activeDeviceId.store(deviceId, std::memory_order_release);
        engineModeValue.store(0, std::memory_order_relaxed);
        lastRenderedFrame.store(0, std::memory_order_relaxed);
        lastRenderTimeNs.store(0, std::memory_order_relaxed);
        timingSeq.store(0, std::memory_order_relaxed);
        xrunCount.store(0, std::memory_order_relaxed);
        streamFrameOrigin = static_cast<int64_t>(currentMixerClock);
        running.store(true, std::memory_order_release);
        opened.store(true, std::memory_order_release);
        try {
            renderThread = std::thread([this]() { runLoop(); });
        } catch (const std::system_error&) {
            running.store(false, std::memory_order_release);
            opened.store(false, std::memory_order_release);
            return -1;
        }
        return 0;
    }

    void close() override {
        running.store(false, std::memory_order_release);
#ifdef _WIN32
        if (stopEvent) SetEvent(stopEvent);
#endif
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
        int64_t refNs = 0;
        int64_t refFrames = 0;
        for (int attempt = 0; attempt < 4; ++attempt) {
            const uint32_t seq1 = timingSeq.load(std::memory_order_acquire);
            if (seq1 & 1u) continue;
            refNs = lastRenderTimeNs.load(std::memory_order_relaxed);
            refFrames = lastRenderedFrame.load(std::memory_order_relaxed);
            std::atomic_thread_fence(std::memory_order_acquire);
            if (timingSeq.load(std::memory_order_relaxed) == seq1) break;
            refNs = 0;
        }
        if (refNs <= 0) return 0;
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
        const int64_t nowNs = std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
        timingSeq.fetch_add(1, std::memory_order_relaxed);
        std::atomic_thread_fence(std::memory_order_release);
        lastRenderedFrame.fetch_add(frames, std::memory_order_relaxed);
        lastRenderTimeNs.store(nowNs, std::memory_order_relaxed);
        timingSeq.fetch_add(1, std::memory_order_release);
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
            if (!device && FAILED(enumerator->GetDefaultAudioEndpoint(eRender, eConsole, &device))) {
                enumerator->GetDefaultAudioEndpoint(eRender, eMultimedia, &device);
            }
            if (!device ||
                FAILED(device->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                                        reinterpret_cast<void**>(&audioClient)))) {
                releaseSession();
                if (++deviceRetries <= maxDeviceRetries && running.load(std::memory_order_acquire)) {
                    if (stopEvent) WaitForSingleObject(stopEvent, 250);
                    else std::this_thread::sleep_for(std::chrono::milliseconds(250));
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
            bool initialized = false;
            int mixChannels = 2;
            int mixBits = 32;
            bool mixIsFloat = true;
            bufferEvent = CreateEventW(nullptr, FALSE, FALSE, nullptr);
            if (bufferEvent &&
                SUCCEEDED(audioClient->Initialize(AUDCLNT_SHAREMODE_SHARED,
                                                  baseFlags | AUDCLNT_STREAMFLAGS_EVENTCALLBACK,
                                                  requestedDuration, 0,
                                                  reinterpret_cast<const WAVEFORMATEX*>(&wf), nullptr)) &&
                SUCCEEDED(audioClient->SetEventHandle(bufferEvent))) {
                useEventMode = true;
                initialized = true;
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
                if (SUCCEEDED(device->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                                               reinterpret_cast<void**>(&audioClient))) &&
                    SUCCEEDED(audioClient->Initialize(AUDCLNT_SHAREMODE_SHARED, baseFlags, requestedDuration, 0,
                                                      reinterpret_cast<const WAVEFORMATEX*>(&wf), nullptr))) {
                    initialized = true;
                    engineModeValue.store(0, std::memory_order_relaxed);
                } else {
                    if (audioClient) {
                        audioClient->Release();
                        audioClient = nullptr;
                    }
                    // Final compatibility fallback: use device's native mix format without AUTOCONVERTPCM.
                    WAVEFORMATEX* mixFormat = nullptr;
                    if (SUCCEEDED(device->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                                                   reinterpret_cast<void**>(&audioClient))) &&
                        SUCCEEDED(audioClient->GetMixFormat(&mixFormat)) && mixFormat) {
                        mixChannels = static_cast<int>(mixFormat->nChannels);
                        mixBits = static_cast<int>(mixFormat->wBitsPerSample);
                        if (mixFormat->wFormatTag == WAVE_FORMAT_IEEE_FLOAT) {
                            mixIsFloat = true;
                        } else if (mixFormat->wFormatTag == WAVE_FORMAT_EXTENSIBLE &&
                                   mixFormat->cbSize >= (sizeof(WAVEFORMATEXTENSIBLE) - sizeof(WAVEFORMATEX))) {
                            const auto* ext = reinterpret_cast<const WAVEFORMATEXTENSIBLE*>(mixFormat);
                            mixIsFloat = (ext->SubFormat == KSDATAFORMAT_SUBTYPE_IEEE_FLOAT);
                        } else {
                            mixIsFloat = false;
                        }
                        if (mixChannels > 0 && mixFormat->nSamplesPerSec == static_cast<DWORD>(rate) &&
                            ((mixIsFloat && mixBits == 32) || (!mixIsFloat && mixBits == 16))) {
                            if (SUCCEEDED(audioClient->Initialize(AUDCLNT_SHAREMODE_SHARED, 0, requestedDuration, 0,
                                                                  mixFormat, nullptr))) {
                                initialized = true;
                                engineModeValue.store(0, std::memory_order_relaxed);
                            }
                        }
                    }
                    if (mixFormat) {
                        CoTaskMemFree(mixFormat);
                    }
                }
            }
            if (!initialized || !audioClient) {
                releaseSession();
                if (++deviceRetries <= maxDeviceRetries && running.load(std::memory_order_acquire)) {
                    if (stopEvent) WaitForSingleObject(stopEvent, 250);
                    else std::this_thread::sleep_for(std::chrono::milliseconds(250));
                    continue;
                }
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }

            UINT32 bufFrames = 0;
            if (mixChannels <= 0 || FAILED(audioClient->GetBufferSize(&bufFrames)) || bufFrames == 0 ||
                FAILED(audioClient->GetService(__uuidof(IAudioRenderClient), reinterpret_cast<void**>(&renderClient)))) {
                releaseSession();
                if (++deviceRetries <= maxDeviceRetries && running.load(std::memory_order_acquire)) {
                    if (stopEvent) WaitForSingleObject(stopEvent, 250);
                    else std::this_thread::sleep_for(std::chrono::milliseconds(250));
                    continue;
                }
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }
            const size_t mixFrameBytes = static_cast<size_t>(mixChannels) * static_cast<size_t>(mixBits / 8);
            BYTE* preData = nullptr;
            if (SUCCEEDED(renderClient->GetBuffer(bufFrames, &preData)) && preData) {
                std::memset(preData, 0, static_cast<size_t>(bufFrames) * mixFrameBytes);
                renderClient->ReleaseBuffer(bufFrames, AUDCLNT_BUFFERFLAGS_SILENT);
            }
            if (FAILED(audioClient->Start())) {
                releaseSession();
                if (++deviceRetries <= maxDeviceRetries && running.load(std::memory_order_acquire)) {
                    if (stopEvent) WaitForSingleObject(stopEvent, 250);
                    else std::this_thread::sleep_for(std::chrono::milliseconds(250));
                    continue;
                }
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
            }
            currentBufferFrames.store(static_cast<int>(bufFrames), std::memory_order_relaxed);
            int cleanCallbacks = 0;
            bool deviceInvalidated = false;
            std::vector<float> convertBuf;
            const bool directStereoFloat = (mixIsFloat && mixBits == 32 && mixChannels == 2);
            if (!directStereoFloat) convertBuf.resize(static_cast<size_t>(bufFrames) * 2);

            while (running.load(std::memory_order_acquire)) {
                if (useEventMode) {
                    DWORD waitResult;
                    if (stopEvent) {
                        HANDLE waits[2] = {stopEvent, bufferEvent};
                        waitResult = WaitForMultipleObjects(2, waits, FALSE, 50);
                        if (waitResult == WAIT_OBJECT_0) break;
                    } else {
                        waitResult = WaitForSingleObject(bufferEvent, 50);
                    }
                    if (waitResult == WAIT_FAILED) {
                        deviceInvalidated = true;
                        break;
                    }
                    if (!running.load(std::memory_order_acquire)) break;
                }
                UINT32 padding = 0;
                const HRESULT padHr = audioClient->GetCurrentPadding(&padding);
                if (FAILED(padHr)) {
                    deviceInvalidated = true;
                    break;
                }
                const UINT32 available = (bufFrames > padding) ? (bufFrames - padding) : 0;
                if (available >= bufFrames) {
                    xrunCount.fetch_add(1, std::memory_order_relaxed);
                }
                if (available > 0) {
                    BYTE* data = nullptr;
                    const HRESULT bufHr = renderClient->GetBuffer(available, &data);
                    if (FAILED(bufHr)) {
                        deviceInvalidated = true;
                        break;
                    }
                    if (data) {
                        const auto begin = std::chrono::steady_clock::now();
                        if (directStereoFloat) {
                            engine.renderFloatBlock(reinterpret_cast<float*>(data), static_cast<int32_t>(available), 2);
                        } else {
                            engine.renderFloatBlock(convertBuf.data(), static_cast<int32_t>(available), 2);
                            if (mixIsFloat && mixBits == 32) {
                                float* out = reinterpret_cast<float*>(data);
                                for (UINT32 f = 0; f < available; ++f) {
                                    const float l = convertBuf[static_cast<size_t>(f) * 2];
                                    const float r = convertBuf[static_cast<size_t>(f) * 2 + 1];
                                    if (mixChannels == 1) {
                                        out[f] = (l + r) * 0.5f;
                                    } else {
                                        for (int c = 0; c < mixChannels; ++c) {
                                            out[static_cast<size_t>(f) * mixChannels + c] =
                                                (c == 0) ? l : (c == 1) ? r : 0.f;
                                        }
                                    }
                                }
                            } else if (mixChannels == 2) {
                                engine.convertI16(convertBuf.data(), reinterpret_cast<int16_t*>(data),
                                                  static_cast<size_t>(available) * 2);
                            } else {
                                int16_t* out = reinterpret_cast<int16_t*>(data);
                                for (UINT32 f = 0; f < available; ++f) {
                                    const float l = convertBuf[static_cast<size_t>(f) * 2];
                                    const float r = convertBuf[static_cast<size_t>(f) * 2 + 1];
                                    if (mixChannels == 1) {
                                        const float m = (l + r) * 0.5f;
                                        const float safe = std::isfinite(m) ? std::clamp(m, -1.f, 1.f) : 0.f;
                                        out[f] = static_cast<int16_t>(std::lrintf(safe * 32767.f));
                                    } else {
                                        for (int c = 0; c < mixChannels; ++c) {
                                            const float s = (c == 0) ? l : (c == 1) ? r : 0.f;
                                            const float safe = std::isfinite(s) ? std::clamp(s, -1.f, 1.f) : 0.f;
                                            out[static_cast<size_t>(f) * mixChannels + c] = static_cast<int16_t>(std::lrintf(safe * 32767.f));
                                        }
                                    }
                                }
                            }
                        }
                        recordRenderedFrames(static_cast<int32_t>(available));
                        const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                            std::chrono::steady_clock::now() - begin).count();
                        engine.recordCallbackDurationNs(ns);
                        if (FAILED(renderClient->ReleaseBuffer(available, 0))) {
                            deviceInvalidated = true;
                            break;
                        }
                        if (deviceRetries > 0 && ++cleanCallbacks >= 20) {
                            deviceRetries = 0;
                        }
                    } else {
                        renderClient->ReleaseBuffer(available, AUDCLNT_BUFFERFLAGS_SILENT);
                        deviceInvalidated = true;
                        break;
                    }
                }
                if (!useEventMode) {
                    if (stopEvent) WaitForSingleObject(stopEvent, 4);
                    else std::this_thread::sleep_for(std::chrono::milliseconds(4));
                }
            }
            releaseSession();
            if (deviceInvalidated && running.load(std::memory_order_acquire)) {
                if (++deviceRetries <= maxDeviceRetries) {
                    if (stopEvent) WaitForSingleObject(stopEvent, 250);
                    else std::this_thread::sleep_for(std::chrono::milliseconds(250));
                    continue;
                }
                if (SUCCEEDED(comHr)) CoUninitialize();
                runFallbackLoop();
                return;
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
        currentBufferFrames.store(blockFrames * numBuffers, std::memory_order_relaxed);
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
    static std::vector<std::pair<int, std::string>> enumerateAlsaCards() {
        std::vector<std::pair<int, std::string>> result;
        int card = -1;
        while (snd_card_next(&card) >= 0 && card >= 0) {
            char* name = nullptr;
            std::string label;
            if (snd_card_get_name(card, &name) >= 0 && name) {
                label = name;
                std::free(name);
            } else {
                label = "ALSA Card " + std::to_string(card);
            }
            result.emplace_back(card, std::move(label));
        }
        return result;
    }

    void runAlsaLoop() {
        constexpr int32_t blockFrames = 512;
        snd_pcm_t* pcm = nullptr;
        const int devId = activeDeviceId.load(std::memory_order_acquire);
        if (devId > 0) {
            const auto cards = enumerateAlsaCards();
            const size_t idx = static_cast<size_t>(devId - 1);
            if (idx < cards.size()) {
                const std::string devName = "plughw:" + std::to_string(cards[idx].first) + ",0";
                if (snd_pcm_open(&pcm, devName.c_str(), SND_PCM_STREAM_PLAYBACK, 0) < 0) {
                    pcm = nullptr;
                }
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
        snd_pcm_uframes_t alsaBufSize = static_cast<snd_pcm_uframes_t>(blockFrames);
        snd_pcm_uframes_t alsaPeriodSize = static_cast<snd_pcm_uframes_t>(blockFrames);
        if (snd_pcm_get_params(pcm, &alsaBufSize, &alsaPeriodSize) == 0 && alsaBufSize > 0) {
            currentBufferFrames.store(static_cast<int>(alsaBufSize), std::memory_order_relaxed);
        } else {
            currentBufferFrames.store(blockFrames, std::memory_order_relaxed);
        }
        engineModeValue.store(3, std::memory_order_relaxed);
        std::vector<float> scratch(static_cast<size_t>(blockFrames) * 2, 0.f);
        bool exitUnrecoverable = false;
        while (running.load(std::memory_order_acquire)) {
            const auto begin = std::chrono::steady_clock::now();
            engine.renderFloatBlock(scratch.data(), blockFrames, 2);
            recordRenderedFrames(blockFrames);
            const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                std::chrono::steady_clock::now() - begin).count();
            engine.recordCallbackDurationNs(ns);
            snd_pcm_uframes_t offset = 0;
            bool unrecoverable = false;
            while (offset < static_cast<snd_pcm_uframes_t>(blockFrames) && running.load(std::memory_order_acquire)) {
                snd_pcm_sframes_t written = snd_pcm_writei(
                    pcm,
                    scratch.data() + offset * 2,
                    static_cast<snd_pcm_uframes_t>(blockFrames) - offset);
                if (written < 0) {
                    if (written == -EPIPE) {
                        xrunCount.fetch_add(1, std::memory_order_relaxed);
                        if (snd_pcm_prepare(pcm) < 0) { unrecoverable = true; break; }
                    } else if (snd_pcm_recover(pcm, static_cast<int>(written), 1) < 0) {
                        unrecoverable = true;
                        break;
                    }
                } else if (written == 0) {
                    const int rc = snd_pcm_wait(pcm, 20);
                    if (rc < 0) {
                        if (rc == -EPIPE) {
                            xrunCount.fetch_add(1, std::memory_order_relaxed);
                            if (snd_pcm_prepare(pcm) < 0) { unrecoverable = true; break; }
                        } else if (snd_pcm_recover(pcm, rc, 1) < 0) {
                            unrecoverable = true;
                            break;
                        }
                    }
                } else {
                    offset += static_cast<snd_pcm_uframes_t>(written);
                }
            }
            if (unrecoverable) {
                exitUnrecoverable = true;
                break;
            }
        }
        snd_pcm_drop(pcm);
        snd_pcm_close(pcm);
        if (exitUnrecoverable && running.load(std::memory_order_acquire)) {
            opened.store(false, std::memory_order_release);
            engine.handleStreamError();
        }
    }
#endif

    void runFallbackLoop() {
        constexpr int32_t blockFrames = 512;
        engineModeValue.store(-1, std::memory_order_relaxed);
        currentBufferFrames.store(blockFrames, std::memory_order_relaxed);
        std::vector<float> scratch(static_cast<size_t>(blockFrames) * 2, 0.f);
        const auto period = std::chrono::microseconds(static_cast<int64_t>(blockFrames * 1000000.0 / rate));
        auto nextWake = std::chrono::steady_clock::now();
        const auto retryAt = nextWake + std::chrono::seconds(5);
        while (running.load(std::memory_order_acquire)) {
            const auto begin = std::chrono::steady_clock::now();
            if (begin >= retryAt) {
                // Service owns close/join/reopen. Never reopen or join from this thread.
                opened.store(false, std::memory_order_release);
                engine.handleStreamError();
                return;
            }
            engine.renderFloatBlock(scratch.data(), blockFrames, 2);
            recordRenderedFrames(blockFrames);
            const int64_t ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                std::chrono::steady_clock::now() - begin).count();
            engine.recordCallbackDurationNs(ns);
            nextWake += period;
            const auto now = std::chrono::steady_clock::now();
            if (now - nextWake > std::chrono::milliseconds(100)) {
                nextWake = now;
            }
            std::this_thread::sleep_until(nextWake);
        }
    }
};

std::unique_ptr<AudioStreamBackend> createPlatformAudioBackend(Engine& engine) {
    return std::make_unique<DesktopAudioBackend>(engine);
}

std::vector<std::string> listPlatformOutputDevices() {
#ifdef _WIN32
    static const PROPERTYKEY kFriendlyNameKey = {
        { 0xa45c254e, 0xdf1c, 0x4efd, { 0x80, 0x20, 0x67, 0xd1, 0x46, 0xa8, 0x50, 0xe0 } },
        14
    };
    std::vector<std::string> devices;
    const HRESULT comHr = CoInitializeEx(nullptr, COINIT_MULTITHREADED);
    IMMDeviceEnumerator* enumerator = nullptr;
    IMMDeviceCollection* collection = nullptr;
    if (SUCCEEDED(CoCreateInstance(__uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL,
                                   __uuidof(IMMDeviceEnumerator), reinterpret_cast<void**>(&enumerator))) && enumerator) {
        if (SUCCEEDED(enumerator->EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE, &collection)) && collection) {
            UINT count = 0;
            if (SUCCEEDED(collection->GetCount(&count))) {
                devices.reserve(count);
                for (UINT i = 0; i < count; ++i) {
                    IMMDevice* device = nullptr;
                    std::string name;
                    if (SUCCEEDED(collection->Item(i, &device)) && device) {
                        IPropertyStore* store = nullptr;
                        if (SUCCEEDED(device->OpenPropertyStore(STGM_READ, &store)) && store) {
                            PROPVARIANT var;
                            PropVariantInit(&var);
                            if (SUCCEEDED(store->GetValue(kFriendlyNameKey, &var)) && var.vt == VT_LPWSTR && var.pwszVal) {
                                const int needed = WideCharToMultiByte(CP_UTF8, 0, var.pwszVal, -1, nullptr, 0, nullptr, nullptr);
                                if (needed > 1) {
                                    name.resize(static_cast<size_t>(needed - 1));
                                    WideCharToMultiByte(CP_UTF8, 0, var.pwszVal, -1, name.data(), needed - 1, nullptr, nullptr);
                                }
                            }
                            PropVariantClear(&var);
                            store->Release();
                        }
                        device->Release();
                    }
                    if (name.empty()) {
                        name = "WASAPI Device " + std::to_string(i + 1);
                    }
                    devices.push_back(std::move(name));
                }
            }
            collection->Release();
        }
        enumerator->Release();
    }
    if (SUCCEEDED(comHr)) CoUninitialize();
    return devices;
#elif defined(BOOM_HAVE_ALSA)
    std::vector<std::string> devices;
    int card = -1;
    while (snd_card_next(&card) >= 0 && card >= 0) {
        char* name = nullptr;
        if (snd_card_get_name(card, &name) >= 0 && name) {
            devices.emplace_back(name);
            std::free(name);
        } else {
            devices.emplace_back("ALSA Card " + std::to_string(card));
        }
    }
    return devices;
#else
    return {};
#endif
}

} // namespace boom
