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
    uint64_t nextId=1;
    std::atomic<bool> restart{true};
    bool suspended=false;
    int device=0;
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
            used += (entry.second->pcm.capacity()+entry.second->attacks.capacity()) * sizeof(float);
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
            ->setChannelCount(1)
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
        if(result==oboe::Result::OK) {
            const int32_t burst = stream->getFramesPerBurst();
            if (burst > 0) stream->setBufferSizeInFrames(std::max<int32_t>(burst * 8, 768));
            result=stream->requestStart();
        }
        error=static_cast<int>(result);
        if(result!=oboe::Result::OK){close();restart.store(true,std::memory_order_release);}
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
                    const float clamped=std::clamp(scratch[i],-1.0f,1.0f);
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
    bool play(uint64_t id,int group,uint64_t frame,float gain) {
        auto* sample=find(id);if(!sample || sample->retired)return false;
        sample->refs.fetch_add(1,std::memory_order_relaxed);
        Command c;c.kind=Kind::Play;c.sample=sample;c.group=group;c.frame=frame;c.gain=std::clamp(gain,0.0f,4.0f);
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
                        jfloat tubeHz,jfloat motorHz,jfloat motorDepth,bool fm=false,jint hat=0) {
    auto* ep=ptr(h);if(!ep || !pcm)return 0;auto& e=*ep;
    const jsize size=env->GetArrayLength(pcm);
    if(size<=0 || size>rate*30)return 0;
    if(attacks && (frames<32 || frames>4096 || frames>size/2 ||
        env->GetArrayLength(attacks)!=frames*Sample::attackLayers))return 0;
    if(!std::isfinite(tubeHz) || !std::isfinite(motorHz) || !std::isfinite(motorDepth))return 0;
    const jsize attackSize=attacks?frames*Sample::attackLayers:0;
    try {
        std::lock_guard<std::mutex> lock(e.control);
        e.collect();
        constexpr size_t budget = 32u * 1024u * 1024u;
        const size_t used = e.sampleBytesUsed();
        if (used > budget || static_cast<size_t>(size+attackSize) > (budget - used) / sizeof(float)) return 0;
        auto sample=std::make_unique<Sample>();
        if(!copyPcm(env,pcm,sample->pcm,size))return 0;
        if(attacks && !copyPcm(env,attacks,sample->attacks,attackSize))return 0;
        sample->attackFrames=static_cast<size_t>(frames);
        sample->vibraphone=tubeHz>0.f;
        sample->fm=fm;
        sample->hat=std::clamp(hat,0,3);
        if(sample->vibraphone && motorHz>0.f && motorDepth>0.f) {
            sample->tubeFilter.set(tubeHz,2.4,rate);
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
    JNIEnv* env,jobject,jlong h,jshortArray pcm) {
    return loadSample(env,h,pcm,nullptr,0,0,0,0);
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_loadMallet(
    JNIEnv* env,jobject,jlong h,jshortArray pcm,jshortArray attacks,jint frames,jfloat tubeHz,jfloat motorHz,jfloat motorDepth) {
    if(!attacks)return 0;
    return loadSample(env,h,pcm,attacks,frames,tubeHz,motorHz,motorDepth);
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
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_command(JNIEnv*,jobject,jlong h,jint kind,jint token) {
    auto* ep=ptr(h);if(!ep || kind<0 || kind>2)return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);Command c;
    c.kind=kind==0?Kind::Stop:kind==1?Kind::StopGroove:Kind::BassOff;c.token=token;return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_stopGrooveForReload(JNIEnv*,jobject,jlong h) {
    auto* ep=ptr(h);if(!ep)return;
    std::lock_guard<std::mutex> lock(ep->control);
    Command command;
    command.kind=Kind::StopGrooveForReload;
    ep->mixer.enqueue(command);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_note(JNIEnv* env,jobject,jlong h,jfloatArray values,jint note,jint token,jfloat velocity,jboolean legato,jboolean held,jlong frame) {
    auto* ep=ptr(h);if(!ep || !values || !std::isfinite(velocity))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);if(env->GetArrayLength(values)!=40)return false;
    Command c;c.kind=Kind::BassOn;env->GetFloatArrayRegion(values,0,40,c.bass.p.data());if(env->ExceptionCheck())return false;
    for(float v:c.bass.p)if(!std::isfinite(v))return false;
    c.note=note;c.token=token;c.gain=velocity;c.legato=legato;c.held=held;c.frame=std::max<jlong>(0,frame);
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_macroFilter(JNIEnv*,jobject,jlong h,jint mode,jfloat cutoffHz,jfloat resonanceQ) {
    auto* ep=ptr(h);if(!ep || !std::isfinite(cutoffHz) || !std::isfinite(resonanceQ))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    Command c;c.kind=Kind::MacroFilter;c.macroMode=mode;c.macroCutoff=cutoffHz;c.macroQ=resonanceQ;
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_groove(JNIEnv* env,jobject,jlong h,jlong requestId,jlongArray ids,jintArray groups,jintArray masks,jfloat bpm,jfloat swing,jfloatArray bassValues,jintArray notes,jboolean legato,jintArray velocities,jintArray delays) {
    auto* ep=ptr(h);if(!ep || requestId<=0 || !ids || !groups || !masks || !bassValues || !notes || !velocities || !delays || !std::isfinite(bpm) || !std::isfinite(swing))return false;
    auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    const int subdivisions=env->GetArrayLength(masks);
    if(env->GetArrayLength(ids)!=16 || env->GetArrayLength(groups)!=16 || (subdivisions!=12 && subdivisions!=16) || env->GetArrayLength(notes)!=16 || env->GetArrayLength(bassValues)!=640 || env->GetArrayLength(velocities)!=subdivisions*16 || env->GetArrayLength(delays)!=subdivisions*16)return false;
    std::array<jlong,16> sampleIds{};std::array<jint,16> gs{},ms{},ns{};std::array<float,640> bs{};std::array<jint,256> vs{},ds{};
    env->GetLongArrayRegion(ids,0,16,sampleIds.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(groups,0,16,gs.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(masks,0,subdivisions,ms.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(notes,0,16,ns.data());if(env->ExceptionCheck())return false;
    env->GetFloatArrayRegion(bassValues,0,640,bs.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(velocities,0,subdivisions*16,vs.data());if(env->ExceptionCheck())return false;
    env->GetIntArrayRegion(delays,0,subdivisions*16,ds.data());if(env->ExceptionCheck())return false;
    for(int i=0;i<subdivisions*16;i++)if(vs[i]<1 || vs[i]>127 || ds[i]<0 || ds[i]>12)return false;
    for(float v:bs)if(!std::isfinite(v))return false;
    for(auto id:sampleIds) {
        if(id==0)continue;
        const auto* sample=e.find(id);
        if(!sample || sample->retired)return false;
    }
    try {
        auto bank=std::make_unique<GrooveBank>();bank->bpm=bpm;bank->swing=swing;bank->subdivisions=subdivisions;bank->legato=legato;
        bank->requestId=static_cast<uint64_t>(requestId);
        for(int i=0;i<subdivisions*16;i++){bank->gains[i]=vs[i]/127.f;bank->delays[i]=ds[i];}
        for(int i=0;i<16;i++) {
            bank->groups[i]=gs[i];bank->masks[i]=static_cast<uint16_t>(ms[i]);bank->notes[i]=ns[i];bank->isBass[i]=ns[i]>=0;
            std::copy_n(bs.data()+40*i,40,bank->bass[i].p.data());
            if(auto* sample=e.find(sampleIds[i]); sample && !sample->retired) {sample->refs.fetch_add(1,std::memory_order_relaxed);bank->samples[i]=sample;}
        }
        return e.groove(std::move(bank));
    } catch (const std::bad_alloc&) {
        return false;
    }
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_clock(JNIEnv*,jobject,jlong h) {auto* ep=ptr(h);return ep?ep->mixer.clock.load(std::memory_order_acquire):0;}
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
