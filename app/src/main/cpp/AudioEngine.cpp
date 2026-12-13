#include "AudioCore.h"
#include <oboe/Oboe.h>
#include <jni.h>
#include <memory>
#include <mutex>
#include <new>
#include <unordered_map>
#include <algorithm>
#include <chrono>
#include <cstring>
#include <thread>
#include <time.h>

namespace boom {
class Engine final {
    struct CallbackBridge final : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
        std::mutex errorMutex;
        std::atomic<Engine*> owner{nullptr};
        explicit CallbackBridge(Engine* engine) : owner(engine) {}
        void detach() {
            std::lock_guard<std::mutex> lock(errorMutex);
            owner.store(nullptr, std::memory_order_release);
        }
        oboe::DataCallbackResult onAudioReady(oboe::AudioStream* s, void* data, int32_t frames) override {
            Engine* e = owner.load(std::memory_order_acquire);
            if (!e) return oboe::DataCallbackResult::Stop;
            return e->handleAudioReady(s, data, frames);
        }
        void onErrorAfterClose(oboe::AudioStream* s, oboe::Result r) override {
            std::lock_guard<std::mutex> lock(errorMutex);
            Engine* e = owner.load(std::memory_order_acquire);
            if (e) e->handleErrorAfterClose(s, r);
        }
    };
    std::shared_ptr<CallbackBridge> callbacksBridge;
    std::shared_ptr<oboe::AudioStream> stream;
    std::unordered_map<uint64_t,std::unique_ptr<Sample>> samples;
    std::vector<std::unique_ptr<GrooveBank>> banks;
    std::vector<std::unique_ptr<SeqBank>> sequences;
    uint64_t nextId=1;
    std::atomic<bool> restart{true};
    bool suspended=false;
    int device=0;
    int64_t streamFrameOrigin=0;
    std::atomic<int64_t> callbackCount{0}, maxCallbackNs{0};
    std::array<std::atomic<int64_t>,32> callbackHistogram{};
public:
    Mixer mixer;
    std::mutex control; // JNI/control only. The data callback never touches it.
    int error=0;
    Engine() : callbacksBridge(std::make_shared<CallbackBridge>(this)) {}
    ~Engine() {
        close();
        if (callbacksBridge) callbacksBridge->detach();
        mixer.reset();
        collect();
    }
    void close() {
        if(stream){stream->requestStop();stream->close();stream.reset();}
    }
    size_t sampleBytesUsed() const {
        size_t used = 0;
        for (const auto& entry : samples) {
            used += (entry.second->pcm.capacity()+entry.second->right.capacity()+entry.second->attacks.capacity()) * sizeof(float);
        }
        return used;
    }
    void service() {
        collect();
        if(suspended || !restart.exchange(false,std::memory_order_acq_rel))return;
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
            ->setDataCallback(callbacksBridge)->setErrorCallback(callbacksBridge);
        if(device>0)builder.setDeviceId(device);
        auto openValidated = [&]() {
            close();
            auto status = builder.openStream(stream);
            if (status == oboe::Result::OK && (!stream || stream->getSampleRate() != rate)) {
                close();
                return oboe::Result::ErrorInvalidRate;
            }
            return status;
        };
        auto result = openValidated();
        if (result != oboe::Result::OK) {
            builder.setSharingMode(oboe::SharingMode::Shared);
            result = openValidated();
        }
        if (result != oboe::Result::OK && device > 0) {
            builder.setDeviceId(oboe::kUnspecified);
            result = openValidated();
        }
        if (result != oboe::Result::OK) {
            builder.setChannelCount(1);
            if(device>0)builder.setDeviceId(device);
            result=openValidated();
            if(result!=oboe::Result::OK && device>0) {
                builder.setDeviceId(oboe::kUnspecified);
                result=openValidated();
            }
        }
        if(result==oboe::Result::OK) {
            const int32_t burst = stream->getFramesPerBurst();
            if (burst > 0) stream->setBufferSizeInFrames(std::max<int32_t>(burst * 8, 768));
            streamFrameOrigin=static_cast<int64_t>(mixer.clock.load(std::memory_order_acquire));
            result=stream->requestStart();
        }
        error=static_cast<int>(result);
        if(result!=oboe::Result::OK){close();restart.store(true,std::memory_order_release);}
    }
    int64_t presentationTime(int64_t frame) {
        if(!stream || frame<streamFrameOrigin) return 0;
        const auto timestamp=stream->getTimestamp(CLOCK_MONOTONIC);
        if(!timestamp) return 0;
        const auto t=timestamp.value();
        if(t.timestamp<=0 || t.position<0) return 0;
        const auto frameDelta=frame-streamFrameOrigin-t.position;
        return t.timestamp+static_cast<int64_t>(std::llround(frameDelta*(1e9/rate)));
    }
    void setDevice(int value) {if(value!=device){device=value;restart.store(true,std::memory_order_release);}}
    void suspend(bool value) {
        if(suspended==value)return;suspended=value;
        if(value){close();mixer.reset();collect();}
        else restart.store(true,std::memory_order_release);
    }
    oboe::DataCallbackResult handleAudioReady(oboe::AudioStream* s,void* data,int32_t frames) {
        if (!s || !data || frames <= 0) return oboe::DataCallbackResult::Stop;
        const auto begin=std::chrono::steady_clock::now();
        const int32_t channels=std::max<int32_t>(1,s->getChannelCount());
        if(s->getFormat()==oboe::AudioFormat::Float) {
            mixer.render(static_cast<float*>(data),frames,channels);
        } else if(s->getFormat()==oboe::AudioFormat::I16 && channels<=8) {
            auto* dst=static_cast<int16_t*>(data);
            constexpr int32_t kChunk=256;
            float scratch[kChunk*8];
            int32_t done=0;
            while(done<frames) {
                const int32_t step=std::min(kChunk,frames-done);
                mixer.render(scratch,step,channels);
                const int32_t samples=step*channels;
                for(int32_t i=0;i<samples;i++) {
                    const float clamped=std::isfinite(scratch[i])?std::clamp(scratch[i],-1.0f,1.0f):0.0f;
                    dst[done*channels+i]=static_cast<int16_t>(std::lrintf(clamped*32767.0f));
                }
                done+=step;
            }
        } else {
            const size_t bytes=static_cast<size_t>(frames)*static_cast<size_t>(channels)*static_cast<size_t>(std::max<int32_t>(1,s->getBytesPerSample()));
            std::memset(data,0,bytes);
        }
        const int64_t ns=std::chrono::duration_cast<std::chrono::nanoseconds>(std::chrono::steady_clock::now()-begin).count();
        int64_t previous=maxCallbackNs.load(std::memory_order_relaxed);
        if(ns>previous)maxCallbackNs.store(ns,std::memory_order_relaxed);
        int bin=0;for(int64_t us=ns/1000;us>1 && bin<31;us>>=1)++bin;
        callbackHistogram[bin].fetch_add(1,std::memory_order_relaxed);callbackCount.fetch_add(1,std::memory_order_relaxed);
        return oboe::DataCallbackResult::Continue;
    }
    void handleErrorAfterClose(oboe::AudioStream*,oboe::Result) {restart.store(true,std::memory_order_release);}
    uint64_t put(std::unique_ptr<Sample> sample) {
        sample->id=nextId++;
        uint64_t id=sample->id;samples.emplace(id,std::move(sample));return id;
    }
    Sample* find(uint64_t id) {auto it=samples.find(id);return it==samples.end()?nullptr:it->second.get();}
    bool play(uint64_t id,int group,uint64_t frame,float gain,int track=-1) {
        auto* sample=find(id);if(!sample || sample->retired)return false;
        sample->refs.fetch_add(1,std::memory_order_relaxed);
        Command c;c.kind=Kind::Play;c.sample=sample;c.group=group;c.frame=frame;c.gain=std::clamp(gain,0.0f,4.0f);
        c.seqTrack=track;
        if(mixer.enqueue(c))return true;
        sample->refs.fetch_sub(1,std::memory_order_release);return false;
    }
    void retire(uint64_t id) {if(auto* sample=find(id))sample->retired=true;}
    void collect() {
        for(auto it=banks.begin();it!=banks.end();) {
            if((*it)->finished.load(std::memory_order_acquire)) {
                for(auto* sample:(*it)->samples)if(sample)sample->refs.fetch_sub(1,std::memory_order_release);
                it=banks.erase(it);
            }else ++it;
        }
        for(auto it=sequences.begin();it!=sequences.end();) {
            if((*it)->finished.load(std::memory_order_acquire)) {
                for(auto* sample:(*it)->samples)if(sample)sample->refs.fetch_sub(1,std::memory_order_release);
                it=sequences.erase(it);
            }else ++it;
        }
        for(auto it=samples.begin();it!=samples.end();) {
            auto& s=*it->second;if(s.retired && s.refs.load(std::memory_order_acquire)==0)it=samples.erase(it);else ++it;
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
    bool sequence(std::unique_ptr<SeqBank> bank,bool immediate) {
        sequences.push_back(std::move(bank));
        auto* queued=sequences.back().get();
        for(auto* sample:queued->samples)if(sample)sample->refs.fetch_add(1,std::memory_order_relaxed);
        Command command;
        command.kind=Kind::Sequence;
        command.sequence=queued;
        command.seqImmediate=immediate;
        if(mixer.enqueue(command))return true;
        for(auto* sample:queued->samples)if(sample)sample->refs.fetch_sub(1,std::memory_order_release);
        sequences.pop_back();
        return false;
    }
    bool containsRenderedFrame(double frame,uint64_t rendered) const {
        return stream && !restart.load(std::memory_order_acquire) &&
            frame>=static_cast<double>(streamFrameOrigin) && frame<static_cast<double>(rendered);
    }
    bool renderOffline(float* data,int frames,float* stems,const int* stemIndex) {
        if(stream)return false;
        mixer.render(data,frames,2,stems,stemIndex);
        return true;
    }
    int bufferFrames() const{return stream?stream->getBufferSizeInFrames():0;}
    int xruns() const {if(!stream)return 0;auto r=stream->getXRunCount();return r? r.value():0;}
    int64_t callbacks()const{return callbackCount.load(std::memory_order_relaxed);}
    int64_t worstNs()const{return maxCallbackNs.load(std::memory_order_relaxed);}
    int64_t p99Micros()const {
        const int64_t count=callbacks();
        if(count<=0)return 0;
        const int64_t target=count-count/100;int64_t sum=0;
        for(int i=0;i<32;i++){sum+=callbackHistogram[i].load(std::memory_order_relaxed);if(sum>=target)return int64_t{1}<<(i+1);}return 0;
    }
};
static Engine* ptr(jlong h){return reinterpret_cast<Engine*>(h);}
}

using namespace boom;
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_create(JNIEnv*,jobject) {
    try { return reinterpret_cast<jlong>(new Engine()); }
    catch (const std::bad_alloc&) { return 0; }
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_destroy(JNIEnv*,jobject,jlong h) {delete ptr(h);}
extern "C" JNIEXPORT jint JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_service(JNIEnv*,jobject,jlong h) {
    auto* ep=ptr(h);if(!ep)return -1;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);e.service();return e.error;
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_suspend(JNIEnv*,jobject,jlong h,jboolean pause) {
    auto* ep=ptr(h);if(!ep)return;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);e.suspend(pause);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_device(JNIEnv*,jobject,jlong h,jint device) {
    auto* ep=ptr(h);if(!ep)return;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);e.setDevice(device);
}
static bool copyPcm(JNIEnv* env,jshortArray source,std::vector<float>& target,jsize size) {
    target.resize(static_cast<size_t>(size));
    jshort chunk[4096];
    for (jsize offset=0;offset<size;) {
        const jsize count=std::min<jsize>(4096,size-offset);
        env->GetShortArrayRegion(source,offset,count,chunk);
        if(env->ExceptionCheck())return false;
        for(jsize i=0;i<count;i++)target[static_cast<size_t>(offset+i)]=chunk[i]/32768.f;
        offset+=count;
    }
    return true;
}

static jlong loadSample(JNIEnv* env,jlong h,jshortArray pcm,jshortArray attacks,jint frames,
                        jfloat tubeHz,jfloat motorHz,jfloat motorDepth,bool fm=false,jint hat=0,bool stereo=false,jfloat tubeQ=2.4f) {
    auto* ep=ptr(h);if(!ep || !pcm)return 0;auto& e=*ep;
    const jsize size=env->GetArrayLength(pcm);
    constexpr size_t budget = 32u * 1024u * 1024u;
    if(size<=0 || static_cast<size_t>(size)>budget/sizeof(float) || (stereo && (size%2!=0 || attacks)))return 0;
    if(attacks && (frames<32 || frames>4096 || frames>size/2 ||
        env->GetArrayLength(attacks)!=frames*Sample::attackLayers))return 0;
    if(!std::isfinite(tubeHz) || !std::isfinite(motorHz) || !std::isfinite(motorDepth))return 0;
    if(!std::isfinite(tubeQ) || tubeQ<0.f || (tubeHz>0.f && (tubeQ<1.f || tubeQ>12.f)))return 0;
    const jsize attackSize=attacks?frames*Sample::attackLayers:0;
    try {
        std::lock_guard<std::mutex> lock(e.control);
        e.collect();
        const size_t used = e.sampleBytesUsed();
        if (used > budget || static_cast<size_t>(size+attackSize) > (budget - used) / sizeof(float)) return 0;
        auto sample=std::make_unique<Sample>();
        if(stereo) {
            sample->pcm.resize(size/2);
            sample->right.resize(size/2);
            jshort chunk[4096];
            for(jsize offset=0;offset<size;) {
                const jsize count=std::min<jsize>(4096,size-offset);
                env->GetShortArrayRegion(pcm,offset,count,chunk);
                if(env->ExceptionCheck())return 0;
                for(jsize i=0;i<count;i+=2) {
                    const size_t pos=static_cast<size_t>(offset+i)/2;
                    sample->pcm[pos]=chunk[i]/32768.f;
                    sample->right[pos]=chunk[i+1]/32768.f;
                }
                offset+=count;
            }
        } else if(!copyPcm(env,pcm,sample->pcm,size))return 0;
        if(attacks && !copyPcm(env,attacks,sample->attacks,attackSize))return 0;
        sample->attackFrames=static_cast<size_t>(frames);
        sample->vibraphone=tubeHz>0.f;
        sample->fm=fm;
        sample->hat=std::clamp(hat,0,3);
        if(sample->vibraphone) {
            sample->tubeFilter.set(tubeHz,tubeQ,rate);
            sample->tubeQ=std::clamp(tubeQ,1.f,12.f);
        }
        if(sample->vibraphone && motorHz>0.f && motorDepth>0.f) {
            sample->motorHz=std::clamp(motorHz,0.f,8.5f);
            sample->motorDepth=std::clamp(motorDepth,0.f,0.85f);
            const double advance=2.0*pi*sample->motorHz/rate;
            sample->motorCos=std::cos(advance);
            sample->motorSin=std::sin(advance);
        }
        return static_cast<jlong>(e.put(std::move(sample)));
    } catch (const std::bad_alloc&) {
        return 0;
    }
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_load(
    JNIEnv* env,jobject,jlong h,jshortArray pcm,jint hat,jboolean stereo) {
    return loadSample(env,h,pcm,nullptr,0,0,0,0,false,hat,stereo);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_loadMallet(
    JNIEnv* env,jobject,jlong h,jshortArray pcm,jshortArray attacks,jint frames,jfloat tubeHz,jfloat tubeQ,jfloat motorHz,jfloat motorDepth) {
    if(!attacks)return 0;
    return loadSample(env,h,pcm,attacks,frames,tubeHz,motorHz,motorDepth,false,0,false,tubeQ);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_loadFm(
    JNIEnv* env,jobject,jlong h,jshortArray pcm,jshortArray attacks,jint frames,jint hat) {
    if(!attacks && frames!=0)return 0;
    return loadSample(env,h,pcm,attacks,frames,0,0,0,true,hat);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_malletPedal(
    JNIEnv*,jobject,jlong h,jboolean open) {
    auto* e=ptr(h);if(!e)return false;
    std::lock_guard<std::mutex> lock(e->control);
    Command command;command.kind=Kind::MalletPedal;command.held=open;
    return e->mixer.enqueue(command);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_retire(JNIEnv*,jobject,jlong h,jlong id) {
    auto* ep=ptr(h);if(!ep)return;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);e.retire(id);e.collect();
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_play(JNIEnv*,jobject,jlong h,jlong id,jint group,jlong frame,jfloat gain) {
    auto* ep=ptr(h);if(!ep || !std::isfinite(gain))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);return e.play(id,group,static_cast<uint64_t>(std::max<jlong>(0,frame)),gain);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_command(JNIEnv*,jobject,jlong h,jint kind) {
    auto* ep=ptr(h);if(!ep || kind<0 || kind>1)return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);Command c;
    c.kind=kind==0?Kind::Stop:Kind::StopGroove;return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_stopGrooveForReload(JNIEnv*,jobject,jlong h) {
    auto* ep=ptr(h);if(!ep)return;
    std::lock_guard<std::mutex> lock(ep->control);
    Command command;
    command.kind=Kind::StopGrooveForReload;
    ep->mixer.enqueue(command);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_macroFilter(JNIEnv*,jobject,jlong h,jint mode,jfloat cutoffHz,jfloat resonanceQ) {
    auto* ep=ptr(h);if(!ep || !std::isfinite(cutoffHz) || !std::isfinite(resonanceQ))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    Command c;c.kind=Kind::MacroFilter;c.macroMode=mode;c.macroCutoff=cutoffHz;c.macroQ=resonanceQ;
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_groove(JNIEnv* env,jobject,jlong h,jlong requestId,jlongArray ids,jintArray groups,jintArray masks,jfloat bpm,jfloat swing,jintArray velocities,jintArray delays) {
    auto* ep=ptr(h);if(!ep || requestId<=0 || !ids || !groups || !masks || !velocities || !delays || !std::isfinite(bpm) || !std::isfinite(swing))return false;
    auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    const int subdivisions=env->GetArrayLength(masks);
    if(env->GetArrayLength(ids)!=16 || env->GetArrayLength(groups)!=16 || (subdivisions!=12 && subdivisions!=16) || env->GetArrayLength(velocities)!=subdivisions*16 || env->GetArrayLength(delays)!=subdivisions*16)return false;
    std::array<jlong,16> sampleIds{};std::array<jint,16> gs{},ms{};std::array<jint,256> vs{},ds{};
    env->GetLongArrayRegion(ids,0,16,sampleIds.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(groups,0,16,gs.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(masks,0,subdivisions,ms.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(velocities,0,subdivisions*16,vs.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(delays,0,subdivisions*16,ds.data());if(env->ExceptionCheck())return false;
    for(int i=0;i<subdivisions*16;i++)if(vs[i]<1 || vs[i]>127 || ds[i]<0 || ds[i]>12)return false;
    for(auto id:sampleIds) {
        if(id==0)continue;
        const auto* sample=e.find(id);
        if(!sample || sample->retired)return false;
    }
    try {
        auto bank=std::make_unique<GrooveBank>();
        bank->bpm=std::clamp(static_cast<double>(bpm),40.0,200.0);
        bank->swing=std::clamp(static_cast<double>(swing),50.0,68.0);
        bank->subdivisions=subdivisions;
        bank->requestId=static_cast<uint64_t>(requestId);
        for(int i=0;i<subdivisions*16;i++){bank->gains[i]=vs[i]/127.f;bank->delays[i]=ds[i];}
        for(int i=0;i<16;i++) {
            bank->groups[i]=gs[i];bank->masks[i]=static_cast<uint16_t>(ms[i]);
            if(auto* sample=e.find(sampleIds[i]); sample && !sample->retired) {sample->refs.fetch_add(1,std::memory_order_relaxed);bank->samples[i]=sample;}
        }
        return e.groove(std::move(bank));
    } catch (const std::bad_alloc&) {
        return false;
    }
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_clock(JNIEnv*,jobject,jlong h) {auto* ep=ptr(h);return ep?ep->mixer.clock.load(std::memory_order_acquire):0;}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_sequence(
    JNIEnv* env,jobject,jlong h,jlong id,jint slot,jint bpm,jint length,jint beats,jlongArray ids,jintArray groups,
    jintArray hits,jboolean immediate,jint countInBars,jint countInVolume,jboolean oneShot,jlong afterId) {
    auto* engine=ptr(h);
    if(!engine || id<=0 || static_cast<uint64_t>(id)>(uint64_t{1}<<(63-seqPositionBits))-1 ||
       slot<0 || slot>seqTrackCount || bpm<40 || bpm>200 || length<=0 || length>64*7*480 ||
       beats<1 || beats>7 || length%(beats*480)!=0 || countInBars<0 || countInBars>2 ||
       countInVolume<0 || countInVolume>5 || afterId<0 || afterId>=id ||
       !ids || !groups || !hits)return false;
    constexpr int words=5;
    const int hitWords=env->GetArrayLength(hits);
    if(env->GetArrayLength(ids)!=seqTrackCount || env->GetArrayLength(groups)!=seqTrackCount ||
       hitWords%words!=0 || hitWords/words>24000)return false;
    std::lock_guard<std::mutex> lock(engine->control);
    try {
        auto bank=std::make_unique<SeqBank>();
        bank->id=static_cast<uint64_t>(id);
        bank->afterId=static_cast<uint64_t>(afterId);
        bank->oneShot=oneShot==JNI_TRUE;
        bank->slot=slot;
        bank->lengthTicks=length;
        bank->beatsPerBar=beats;
        bank->countInBeats=countInBars*beats;
        bank->countInVolume=countInVolume;
        bank->framesPerTick=rate*60.0/(bpm*480);
        std::array<jlong,seqTrackCount> sampleIds{};
        std::array<jint,seqTrackCount> muteGroups{};
        std::vector<jint> events(hitWords);
        env->GetLongArrayRegion(ids,0,seqTrackCount,sampleIds.data());
        if(env->ExceptionCheck())return false;
        env->GetIntArrayRegion(groups,0,seqTrackCount,muteGroups.data());
        if(env->ExceptionCheck())return false;
        if(hitWords)env->GetIntArrayRegion(hits,0,hitWords,events.data());
        if(env->ExceptionCheck())return false;
        for(int track=0;track<seqTrackCount;++track) {
            if(muteGroups[track]<0 || muteGroups[track]>16)return false;
            bank->groups[track]=muteGroups[track];
            if(sampleIds[track]==0)continue;
            auto* sample=engine->find(sampleIds[track]);
            if(!sample || sample->retired)return false;
            bank->samples[track]=sample;
        }
        bank->hits.reserve(hitWords/words);
        int previous=-1;
        for(int i=0;i<hitWords;i+=words) {
            const int tick=events[i],track=events[i+1],velocity=events[i+2],gate=events[i+3],pitch=events[i+4];
            if(tick<0 || tick<previous || tick>=length || track<0 || track>=seqTrackCount ||
               velocity<1 || velocity>127 || gate<0 || gate>length-tick || pitch<-12 || pitch>12 || !bank->samples[track])return false;
            bank->hits.push_back({tick,track,gate,velocity/127.f,std::pow(2.,pitch/12.)});
            previous=tick;
        }
        return engine->sequence(std::move(bank),immediate);
    } catch (const std::bad_alloc&) {
        return false;
    }
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_renderSequenceOffline(
    JNIEnv* env,jobject,jlong h,jint frames,jobject output,jintArray tracks) {
    auto* engine=ptr(h);
    if(!engine || frames<1 || frames>2048 || !output || !tracks)return false;
    const jsize count=env->GetArrayLength(tracks);
    if(count>seqTrackCount)return false;
    const size_t samples=static_cast<size_t>(frames)*2;
    const size_t required=samples*(count+1)*sizeof(float);
    auto* data=static_cast<float*>(env->GetDirectBufferAddress(output));
    if(!data || env->GetDirectBufferCapacity(output)<static_cast<jlong>(required))return false;
    std::array<jint,seqTrackCount> selected{};
    if(count)env->GetIntArrayRegion(tracks,0,count,selected.data());
    if(env->ExceptionCheck())return false;
    std::array<int,seqTrackCount> mapping;
    mapping.fill(-1);
    for(int i=0;i<count;i++) {
        const int track=selected[i];
        if(track<0 || track>=seqTrackCount || mapping[track]>=0)return false;
        mapping[track]=i;
    }
    std::lock_guard<std::mutex> lock(engine->control);
    std::fill(data+samples,data+samples*(count+1),0.f);
    return engine->renderOffline(data,frames,count?data+samples:nullptr,mapping.data());
}

extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_stopSequence(
    JNIEnv*,jobject,jlong h) {
    auto* engine=ptr(h);if(!engine)return;
    std::lock_guard<std::mutex> lock(engine->control);
    Command command;command.kind=Kind::StopSequence;
    engine->mixer.enqueue(command);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_cancelSequence(
    JNIEnv*,jobject,jlong h,jint slot,jlong through) {
    if(auto* engine=ptr(h);engine && through>0)engine->mixer.cancelSequence(slot,static_cast<uint64_t>(through));
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_playSeqPad(
    JNIEnv*,jobject,jlong h,jlong id,jint group,jint track,jfloat gain) {
    auto* engine=ptr(h);
    if(!engine || track<0 || track>=seqTrackCount || !std::isfinite(gain))return false;
    std::lock_guard<std::mutex> lock(engine->control);
    return engine->play(id,group,0,gain,track);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_sequenceMix(
    JNIEnv* env,jobject,jlong h,jfloatArray gains) {
    auto* engine=ptr(h);
    if(!engine || !gains || env->GetArrayLength(gains)!=seqTrackCount*2)return;
    std::array<jfloat,seqTrackCount*2> values{};
    env->GetFloatArrayRegion(gains,0,values.size(),values.data());
    if(env->ExceptionCheck())return;
    std::array<uint32_t,seqTrackCount> mix{};
    for(int track=0;track<seqTrackCount;++track) {
        const float left=values[track*2],right=values[track*2+1];
        if(!std::isfinite(left) || !std::isfinite(right))return;
        const auto l=static_cast<uint32_t>(std::lround(std::clamp(left,0.f,1.f)*65535.f));
        const auto r=static_cast<uint32_t>(std::lround(std::clamp(right,0.f,1.f)*65535.f));
        mix[track]=(l<<16)|r;
    }
    std::lock_guard<std::mutex> lock(engine->control);
    engine->mixer.setSeqMix(mix);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_sequencePosition(
    JNIEnv*,jobject,jlong h) {
    auto* engine=ptr(h);
    return engine?static_cast<jlong>(engine->mixer.seqPosition.load(std::memory_order_acquire)):0;
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_sequenceMetronome(
    JNIEnv*,jobject,jlong h,jint level) {
    if(auto* engine=ptr(h))engine->mixer.setSeqMetronome(level);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_sequenceCapture(
    JNIEnv* env,jobject,jlong h,jlong inputNs,jlongArray trace) {
    auto* engine=ptr(h);if(!engine || inputNs<=0)return 0;
    std::lock_guard<std::mutex> lock(engine->control);
    auto& mixer=engine->mixer;
    for(int attempt=0;attempt<6;++attempt) {
        const auto version=mixer.seqClockVersion.load(std::memory_order_acquire);
        if(version&1u){std::this_thread::yield();continue;}
        const auto rendered=mixer.seqClockFrame.load();
        if(mixer.seqClockCount.load()==0 && mixer.seqClockVersion.load()==version)return 0;
        const auto presentation=engine->presentationTime(static_cast<int64_t>(rendered));
        double heard;
        if(presentation>0) {
            heard=static_cast<double>(rendered)+(inputNs-presentation)*(rate/1e9);
        } else {
            timespec now{};
            if(clock_gettime(CLOCK_MONOTONIC,&now)!=0)return 0;
            const int64_t nowNs=static_cast<int64_t>(now.tv_sec)*1000000000LL+now.tv_nsec;
            heard=static_cast<double>(rendered)-engine->bufferFrames()+(inputNs-nowNs)*(rate/1e9);
        }
        uint64_t ordinal=0;
        const double maxClamped=static_cast<double>(rendered)+std::max(64.0,static_cast<double>(engine->bufferFrames()));
        const double captureFrame=(rendered>0 && heard>=static_cast<double>(rendered) && heard<maxClamped)
            ?static_cast<double>(rendered)-0.5:heard;
        const auto position=engine->containsRenderedFrame(captureFrame,rendered)?mixer.sequenceTickAt(captureFrame,&ordinal):0;
        if(trace && position) {
            std::array<jlong,34> history{};
            const auto count=mixer.seqClockCount.load();
            const auto oldest=count-std::min(count,static_cast<uint64_t>(mixer.seqClockLoops.size()))+1;
            if(ordinal<oldest)continue;
            const auto available=ordinal-oldest+1;
            if(available>mixer.seqClockLoops.size())continue;
            history[0]=static_cast<jlong>(ordinal);
            history[1]=static_cast<jlong>(oldest);
            for(uint64_t i=0;i<available;++i) {
                const auto index=(oldest-1+i)%mixer.seqClockLoops.size();
                history[i+2]=static_cast<jlong>(mixer.seqClockLoops[index].id.load());
            }
            if(mixer.seqClockVersion.load()!=version)continue;
            if(env->GetArrayLength(trace)!=static_cast<jsize>(history.size()))return 0;
            env->SetLongArrayRegion(trace,0,history.size(),history.data());
            return static_cast<jlong>(position);
        }
        if(mixer.seqClockVersion.load()==version)return static_cast<jlong>(position);
    }
    return 0;
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_presentationTime(
    JNIEnv*,jobject,jlong h,jlong frame) {
    auto* ep=ptr(h);if(!ep)return 0;
    std::lock_guard<std::mutex> lock(ep->control);
    return ep->presentationTime(frame);
}
extern "C" JNIEXPORT jint JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_drainGrooveEvents(
    JNIEnv* env,jobject,jlong h,jlongArray out) {
    auto* ep=ptr(h);
    if(!ep || !out)return 0;
    // Each event is frame, packed step/mask/tempo, request ID, then two 8-pad velocity words.
    constexpr size_t words=5;
    std::array<jlong,128*words> data{};
    const auto capacity=std::min<size_t>(data.size()/words,env->GetArrayLength(out)/words);
    Mixer::GrooveEvent event;
    size_t count=0;
    while(count<capacity && ep->mixer.grooveEvents.pop(event)) {
        const auto at=count*words;
        data[at]=static_cast<jlong>(event.frame);
        data[at+1]=static_cast<jlong>((event.bpm<<20)|(event.mask<<4)|event.step);
        data[at+2]=static_cast<jlong>(event.requestId);
        data[at+3]=static_cast<jlong>(event.packedVelocities[0]);
        data[at+4]=static_cast<jlong>(event.packedVelocities[1]);
        ++count;
    }
    if(count)env->SetLongArrayRegion(out,0,count*words,data.data());
    return static_cast<jint>(count);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_grooveEventDrops(
    JNIEnv*,jobject,jlong h) {
    auto* ep=ptr(h);return ep?static_cast<jlong>(ep->mixer.grooveEventDrops.load(std::memory_order_relaxed)):0;
}
extern "C" JNIEXPORT jfloat JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_peak(JNIEnv*,jobject,jlong h) {auto* ep=ptr(h);return ep?ep->mixer.peak.load(std::memory_order_relaxed):0.0f;}
extern "C" JNIEXPORT jlongArray JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_metrics(JNIEnv* env,jobject,jlong h) {
    auto* ep=ptr(h);if(!ep)return env->NewLongArray(6);auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    jlong values[6]={e.bufferFrames(),e.xruns(),static_cast<jlong>(e.mixer.overflow.load(std::memory_order_relaxed)),e.worstNs(),e.callbacks(),e.p99Micros()};
    jlongArray out=env->NewLongArray(6);if(out)env->SetLongArrayRegion(out,0,6,values);return out;
}

namespace {
template <typename WriteFn>
bool runDecimateSteep(JNIEnv* env, jfloatArray input, jint frames, jint channels,
                      jdoubleArray halfTaps, jint radius, WriteFn&& writeOut) {
    if (!input || !halfTaps || frames <= 0 || (channels != 1 && channels != 2) || radius <= 0) return false;
    const jsize tapLen = env->GetArrayLength(halfTaps);
    if (tapLen != radius * 2 + 1) return false;
    const jsize inputLen = env->GetArrayLength(input);
    if (static_cast<int64_t>(inputLen) < static_cast<int64_t>(frames) * channels) return false;

    std::vector<double> taps(static_cast<size_t>(tapLen));
    env->GetDoubleArrayRegion(halfTaps, 0, tapLen, taps.data());
    if (env->ExceptionCheck()) return false;

    jfloat* src = env->GetFloatArrayElements(input, nullptr);
    if (!src) return false;

    const jint outFrames = frames / 2 + (frames & 1);
    const double centerTap = taps[static_cast<size_t>(radius)];
    constexpr double kMaxFloat = static_cast<double>(std::numeric_limits<float>::max());
    auto clampFiniteFloat = [kMaxFloat](double v) -> float {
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
                                         const float clamped = std::clamp(val, -1.0f, 1.0f);
                                         dst[idx] = static_cast<jshort>(static_cast<int32_t>(clamped * 32767.0f));
                                     });
    env->ReleaseShortArrayElements(output, dst, ok ? 0 : JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
