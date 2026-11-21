#include "AudioCore.h"
#include <oboe/Oboe.h>
#include <jni.h>
#include <memory>
#include <mutex>
#include <unordered_map>
#include <algorithm>
#include <chrono>
#include <cstring>

namespace boom {
class Engine final : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
    std::shared_ptr<oboe::AudioStream> stream;
    std::unique_ptr<oboe::LatencyTuner> tuner;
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
    ~Engine() {close();mixer.reset();collect();}
    void close() {
        if(stream){stream->requestStop();stream->close();stream.reset();}
        tuner.reset();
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
            ->setDataCallback(this)->setErrorCallback(this);
        if(device>0)builder.setDeviceId(device);
        auto result=builder.openStream(stream);
        if(result!=oboe::Result::OK){builder.setSharingMode(oboe::SharingMode::Shared);result=builder.openStream(stream);}
        if(result==oboe::Result::OK) {
            stream->setBufferSizeInFrames(stream->getFramesPerBurst()*2);
            tuner=std::make_unique<oboe::LatencyTuner>(*stream);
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
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* s,void* data,int32_t frames) override {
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
        if(tuner)tuner->tune();
        const int64_t ns=std::chrono::duration_cast<std::chrono::nanoseconds>(std::chrono::steady_clock::now()-begin).count();
        int64_t previous=maxCallbackNs.load(std::memory_order_relaxed);
        if(ns>previous)maxCallbackNs.store(ns,std::memory_order_relaxed);
        int bin=0;for(int64_t us=ns/1000;us>1 && bin<31;us>>=1)++bin;
        callbackHistogram[bin].fetch_add(1,std::memory_order_relaxed);callbackCount.fetch_add(1,std::memory_order_relaxed);
        return oboe::DataCallbackResult::Continue;
    }
    void onErrorAfterClose(oboe::AudioStream*,oboe::Result) override {restart.store(true,std::memory_order_release);}
    uint64_t put(std::vector<float>&& pcm) {
        auto sample=std::make_unique<Sample>();sample->id=nextId++;sample->pcm=std::move(pcm);
        uint64_t id=sample->id;samples.emplace(id,std::move(sample));return id;
    }
    Sample* find(uint64_t id) {auto it=samples.find(id);return it==samples.end()?nullptr:it->second.get();}
    bool play(uint64_t id,int group,uint64_t frame,float gain) {
        auto* sample=find(id);if(!sample || sample->retired)return false;
        sample->refs.fetch_add(1,std::memory_order_relaxed);
        Command c;c.kind=Kind::Play;c.sample=sample;c.group=group;c.frame=frame;c.gain=gain;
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
        Command c;c.kind=Kind::Groove;c.bank=bank.get();
        if(!mixer.enqueue(c)) {
            for(auto* sample:bank->samples)if(sample)sample->refs.fetch_sub(1,std::memory_order_release);
            return false;
        }
        banks.push_back(std::move(bank));return true;
    }
    int bufferFrames() const{return stream?stream->getBufferSizeInFrames():0;}
    int xruns() const {if(!stream)return 0;auto r=stream->getXRunCount();return r? r.value():0;}
    int64_t callbacks()const{return callbackCount.load(std::memory_order_relaxed);}
    int64_t worstNs()const{return maxCallbackNs.load(std::memory_order_relaxed);}
    int64_t p99Micros()const {
        const int64_t target=static_cast<int64_t>(callbacks()*.99);int64_t sum=0;
        for(int i=0;i<32;i++){sum+=callbackHistogram[i].load(std::memory_order_relaxed);if(sum>=target)return int64_t{1}<<(i+1);}return 0;
    }
};
static Engine* ptr(jlong h){return reinterpret_cast<Engine*>(h);}
}

using namespace boom;
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_create(JNIEnv*,jobject) {
    return reinterpret_cast<jlong>(new Engine());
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
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_load(JNIEnv* env,jobject,jlong h,jshortArray pcm) {
    auto* ep=ptr(h);if(!ep || !pcm)return 0;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    jsize size=env->GetArrayLength(pcm);if(size<=0 || size>rate*30)return 0;
    std::vector<jshort> source(size);env->GetShortArrayRegion(pcm,0,size,source.data());if(env->ExceptionCheck())return 0;
    std::vector<float> samples(size);for(int i=0;i<size;i++)samples[i]=source[i]/32768.0f;
    return static_cast<jlong>(e.put(std::move(samples)));
}
extern "C" JNIEXPORT void JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_retire(JNIEnv*,jobject,jlong h,jlong id) {
    auto* ep=ptr(h);if(!ep)return;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);e.retire(id);e.collect();
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_play(JNIEnv*,jobject,jlong h,jlong id,jint group,jlong frame,jfloat gain) {
    auto* ep=ptr(h);if(!ep || !std::isfinite(gain))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);return e.play(id,group,static_cast<uint64_t>(std::max<jlong>(0,frame)),gain);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_command(JNIEnv*,jobject,jlong h,jint kind,jint token) {
    auto* ep=ptr(h);if(!ep)return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);Command c;
    c.kind=kind==0?Kind::Stop:kind==1?Kind::StopGroove:kind==3?Kind::PolyOff:Kind::BassOff;c.token=token;return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_note(JNIEnv* env,jobject,jlong h,jfloatArray values,jint note,jint token,jfloat velocity,jboolean legato,jboolean held,jlong frame) {
    auto* ep=ptr(h);if(!ep || !values || !std::isfinite(velocity))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);if(env->GetArrayLength(values)!=40)return false;
    Command c;c.kind=Kind::BassOn;env->GetFloatArrayRegion(values,0,40,c.bass.p.data());if(env->ExceptionCheck())return false;
    for(float v:c.bass.p)if(!std::isfinite(v))return false;
    c.note=note;c.token=token;c.gain=velocity;c.legato=legato;c.held=held;c.frame=std::max<jlong>(0,frame);
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_polyNote(JNIEnv* env,jobject,jlong h,jfloatArray values,jint note,jint token,jfloat velocity,jboolean held,jlong frame) {
    auto* ep=ptr(h);if(!ep || !values || !std::isfinite(velocity))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);if(env->GetArrayLength(values)!=16)return false;
    Command c;c.kind=Kind::PolyOn;env->GetFloatArrayRegion(values,0,16,c.poly.p.data());if(env->ExceptionCheck())return false;
    for(float v:c.poly.p)if(!std::isfinite(v))return false;
    c.note=note;c.token=token;c.gain=velocity;c.held=held;c.frame=std::max<jlong>(0,frame);
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_macroFilter(JNIEnv*,jobject,jlong h,jint mode,jfloat cutoffHz,jfloat resonanceQ) {
    auto* ep=ptr(h);if(!ep || !std::isfinite(cutoffHz) || !std::isfinite(resonanceQ))return false;auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    Command c;c.kind=Kind::MacroFilter;c.macroMode=mode;c.macroCutoff=cutoffHz;c.macroQ=resonanceQ;
    return e.mixer.enqueue(c);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_groove(JNIEnv* env,jobject,jlong h,jlongArray ids,jintArray groups,jintArray masks,jfloat bpm,jfloat swing,jfloatArray bassValues,jintArray notes,jboolean legato) {
    auto* ep=ptr(h);if(!ep || !ids || !groups || !masks || !bassValues || !notes || !std::isfinite(bpm) || !std::isfinite(swing))return false;
    auto& e=*ep;std::lock_guard<std::mutex> lock(e.control);
    if(env->GetArrayLength(ids)!=16 || env->GetArrayLength(groups)!=16 || env->GetArrayLength(masks)!=16 || env->GetArrayLength(notes)!=16 || env->GetArrayLength(bassValues)!=640)return false;
    std::array<jlong,16> sampleIds{};std::array<jint,16> gs{},ms{},ns{};std::array<float,640> bs{};
    env->GetLongArrayRegion(ids,0,16,sampleIds.data());env->GetIntArrayRegion(groups,0,16,gs.data());
    env->GetIntArrayRegion(masks,0,16,ms.data());env->GetIntArrayRegion(notes,0,16,ns.data());env->GetFloatArrayRegion(bassValues,0,640,bs.data());
    if(env->ExceptionCheck())return false;
    for(float v:bs)if(!std::isfinite(v))return false;
    for(auto id:sampleIds) {
        if(id==0)continue;
        const auto* sample=e.find(id);
        if(!sample || sample->retired)return false;
    }
    auto bank=std::make_unique<GrooveBank>();bank->bpm=bpm;bank->swing=swing;bank->legato=legato;
    for(int i=0;i<16;i++) {
        bank->groups[i]=gs[i];bank->masks[i]=static_cast<uint16_t>(ms[i]);bank->notes[i]=ns[i];bank->isBass[i]=ns[i]>=0;
        std::copy_n(bs.data()+40*i,40,bank->bass[i].p.data());
        if(auto* sample=e.find(sampleIds[i]); sample && !sample->retired) {sample->refs.fetch_add(1,std::memory_order_relaxed);bank->samples[i]=sample;}
    }
    return e.groove(std::move(bank));
}
extern "C" JNIEXPORT jlong JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_clock(JNIEnv*,jobject,jlong h) {auto* ep=ptr(h);return ep?ep->mixer.clock.load(std::memory_order_acquire):0;}
extern "C" JNIEXPORT jint JNICALL Java_com_dedanche_sp404companion_core_audio_NativeAudio_drainGrooveEvents(
    JNIEnv* env,jobject,jlong h,jlongArray out) {
    auto* ep=ptr(h);
    if(!ep || !out)return 0;
    std::array<jlong,128*2> data{};
    const auto capacity=std::min<size_t>(data.size()/2,env->GetArrayLength(out)/2);
    Mixer::GrooveEvent event;
    size_t count=0;
    while(count<capacity && ep->mixer.grooveEvents.pop(event)) {
        data[count*2]=static_cast<jlong>(event.frame);
        data[count*2+1]=static_cast<jlong>((event.bpm<<20)|(event.mask<<4)|event.step);
        ++count;
    }
    if(count)env->SetLongArrayRegion(out,0,count*2,data.data());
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
