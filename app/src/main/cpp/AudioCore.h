#pragma once
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <limits>
#include <vector>
#ifdef _MSC_VER
#include <intrin.h>
#endif

namespace boom {
constexpr double pi = 3.14159265358979323846;
constexpr int rate = 48000;
inline double clamp(double x, double lo, double hi) { return std::clamp(x, lo, hi); }
inline double wrap(double p) { return p - std::floor(p); }

inline double flushDenormal(double v) { return std::abs(v) < 1e-18 ? 0.0 : v; }

struct Svf {
    double a1=1, a2=0, a3=0, k=1, z1=0, z2=0;
    void set(double hz, double q, double fs) {
        if (!std::isfinite(hz)) hz = 1000.0;
        if (!std::isfinite(q)) q = 0.707;
        const double g=std::tan(pi*clamp(hz, 15, fs*0.45)/fs);
        k=1/clamp(q, 0.5, 12); a1=1/(1+g*(g+k)); a2=g*a1; a3=g*a2;
    }
    double low(double x) {
        double v3=x-z2, v1=a1*z1+a2*v3, v2=z2+a2*z1+a3*v3;
        z1=flushDenormal(2*v1-z1); z2=flushDenormal(2*v2-z2); return v2;
    }
    double band(double x) {
        const double v3=x-z2, v1=a1*z1+a2*v3, v2=z2+a2*z1+a3*v3;
        z1=flushDenormal(2*v1-z1); z2=flushDenormal(2*v2-z2);
        return v1*k;
    }
    double high(double x) {
        double v3=x-z2, v1=a1*z1+a2*v3, v2=z2+a2*z1+a3*v3;
        z1=flushDenormal(2*v1-z1); z2=flushDenormal(2*v2-z2); return x-k*v1-v2;
    }
};

struct MacroFilterState {
    int mode = 0; // 0 = off, 1 = LPF, 2 = HPF
    int activeMode = 0;
    double targetCutoff = 18000.0;
    double currentCutoff = 18000.0;
    double resonanceQ = 0.707;
    double wetMix = 0.0;
    Svf svf;
    uint32_t control = 0;

    void set(int m, double cutoff, double q) {
        const int nextMode = std::clamp(m, 0, 2);
        targetCutoff = clamp(cutoff, 25.0, rate * 0.45);
        resonanceQ = clamp(q, 0.5, 8.0);
        mode = nextMode;
        if (nextMode != 0 && nextMode != activeMode) {
            // Preserve smooth transition: fade wetMix down before flipping activeMode if currently wet
            if (activeMode == 0 || wetMix <= 0.001) {
                activeMode = nextMode;
                currentCutoff = targetCutoff;
                svf = {};
                svf.set(currentCutoff, resonanceQ, rate);
                wetMix = 0.0;
            }
        } else if (nextMode != 0) {
            svf.set(currentCutoff, resonanceQ, rate);
        }
    }

    float process(float x) {
        constexpr double wetStep = 1.0 / 192.0; // ~4 ms crossfade at 48 kHz
        const bool switchingMode = (mode != 0 && activeMode != 0 && mode != activeMode);
        const double targetWet = (mode == 0 || switchingMode) ? 0.0 : 1.0;
        if (wetMix < targetWet) wetMix = std::min(targetWet, wetMix + wetStep);
        else if (wetMix > targetWet) wetMix = std::max(targetWet, wetMix - wetStep);

        if (wetMix <= 0.0 && switchingMode) {
            activeMode = mode;
            currentCutoff = targetCutoff;
            svf = {};
            svf.set(currentCutoff, resonanceQ, rate);
        } else if (wetMix <= 0.0 && mode == 0) {
            if (activeMode != 0) {
                activeMode = 0;
                svf = {};
                currentCutoff = targetCutoff;
            }
            return x;
        }

        if ((control++ & 15) == 0 && std::abs(targetCutoff - currentCutoff) > 1e-3) {
            const double ratio = std::max(1.0, targetCutoff) / std::max(1.0, currentCutoff);
            currentCutoff *= std::exp(0.128 * std::log(ratio));
            if (std::abs(targetCutoff - currentCutoff) <= 1e-3) currentCutoff = targetCutoff;
            svf.set(currentCutoff, resonanceQ, rate);
        }
        const double y = (activeMode == 1) ? svf.low(x) : svf.high(x);
        return static_cast<float>(x + (y - x) * wetMix);
    }
};

// Stable JNI values, mirrored by KitPad.strikeFamily().
enum class Strike { Generic, Kick, Snare, Tom, Hat, Plate };
struct Sample {
    uint64_t id=0;
    std::vector<float> pcm;
    std::vector<float> right;
    static constexpr int attackLayers=6;
    std::vector<float> attacks;
    size_t attackFrames=0;
    Svf tubeFilter;
    float motorHz=0, motorDepth=0;
    float tubeQ=2.4f;
    double motorCos=1, motorSin=0;
    bool vibraphone=false;
    bool fm=false;
    bool expressive=false;
    Strike strike=Strike::Generic;
    std::array<unsigned,4> rotation{}; // per sample and velocity, audio thread only
    int hat=0; // 1 open, 2 closed, 3 pedal
    std::array<unsigned,3> nextStrike{}; // audio callback only
    std::atomic<int> refs{0};
    bool retired=false; // control thread only
};
struct GrooveBank {
    uint64_t requestId=0;
    std::array<Sample*,16> samples{};
    std::array<int,16> groups{};
    std::array<uint16_t,16> masks{};
    int subdivisions=16;
    std::array<float,256> gains = [] { std::array<float,256> a{}; a.fill(1.f); return a; }();
    std::array<int,256> delays{};
    double bpm=120, swing=50;
    std::atomic<bool> finished{false};
};
constexpr int seqTrackCount=160;
constexpr int seqPositionBits=18;
constexpr uint64_t seqTickMask=(uint64_t{1}<<seqPositionBits)-1;
static_assert(64*7*480<=seqTickMask);
struct SeqHit {
    int tick=0, track=0, gateTicks=0;
    float gain=1.f;
    double speed=1.;
};
struct SeqBank {
    uint64_t id=0,afterId=0;
    bool oneShot=false;
    int slot=-1;
    int lengthTicks=0;
    int beatsPerBar=4;
    int countInBeats=0,countInVolume=3;
    double framesPerTick=1;
    std::array<Sample*,seqTrackCount> samples{};
    std::array<int,seqTrackCount> groups{};
    std::vector<SeqHit> hits;
    std::atomic<bool> finished{false};
};
enum class Kind { Play, Stop, Groove, StopGroove, StopGrooveForReload, MacroFilter, MalletPedal,
                  Sequence, StopSequence, Damp };
struct Command {
    uint64_t dampId=0;
    int dampFrames=0;
    Kind kind=Kind::Stop;
    uint64_t frame=0, order=0;
    Sample* sample=nullptr;
    GrooveBank* bank=nullptr;
    SeqBank* sequence=nullptr;
    int seqTrack=-1;
    bool seqImmediate=false;
    int group=0, macroMode=0;
    float gain=1, macroCutoff=18000.f, macroQ=0.707f;
    bool held=false;
};

template<typename T, size_t N> class SpscQueue {
    static_assert((N&(N-1))==0);
    std::array<T,N> items{};
    alignas(64) std::atomic<uint32_t> write{0};
    alignas(64) std::atomic<uint32_t> read{0};
public:
    bool push(const T& value) {
        uint32_t w=write.load(std::memory_order_relaxed);
        if(w-read.load(std::memory_order_acquire)==N) return false;
        items[w&(N-1)]=value;write.store(w+1,std::memory_order_release);return true;
    }
    bool pop(T& value) {
        uint32_t r=read.load(std::memory_order_relaxed);
        if(r==write.load(std::memory_order_acquire))return false;
        value=items[r&(N-1)];read.store(r+1,std::memory_order_release);return true;
    }
};

class Mixer {
    static constexpr int fadeLength=480;
    static constexpr unsigned voiceSlots=16;
    static constexpr uint32_t slotMask=(1u<<voiceSlots)-1;
    struct Voice {
        Sample* sample=nullptr;
        size_t pos=0, attackOffset=0;
        int group=0, fade=0, fadeSpan=fadeLength;
        float gain=1, damperGain=1;
        int seqTrack=-1;
        float leftGain=1.f,rightGain=1.f;
        uint64_t gateEnd=0;
        double samplePosition=0.,speed=1.;
        float contact=0.f, brightness=0.f, accent=0.f, lowL=0.f, lowR=0.f;
        float pole=.38f, release=.99725f;
        uint64_t born=0;
        bool damped=false;
        Svf tubeFilter;
        double motorX=1, motorY=0;
    };
    std::array<Voice,voiceSlots> voices{};
    std::array<Voice,voiceSlots> tails{};
    // Only the callback updates these masks. A stolen voice transfers its reservation to a tail.
    uint32_t activeVoices=0, activeTails=0;
    std::array<Command,256> pending{};
    size_t pendingCount=0;
    SpscQueue<Command,256> commands;
    std::atomic<uint64_t> requestedGrooveStop{0};
    std::atomic<uint64_t> requestedGrooveFadeOrder{0};
    uint64_t appliedGrooveStop=0;
    GrooveBank* groove=nullptr;
    GrooveBank* nextGroove=nullptr;
    double nextStep=0;
    uint64_t nextStepFrame=0;
    std::array<uint64_t,16> due{};
    uint16_t delayed=0;
    uint64_t nextDelayedFrame=0;
    std::array<int,16> delayedStep{};
    int step=0;
    uint64_t frame=0, order=0;
    MacroFilterState macroFilter, macroFilterRight;
    float limiterGain=1;
    float malletBusGain=1;
    bool pedalOpen=true;
    float fmBusGain=1;
    SeqBank* sequence=nullptr;
    SeqBank* nextSequence=nullptr;
    std::array<std::atomic<uint64_t>,seqTrackCount+1> seqCanceledThrough{};

    bool canceledSequence(const SeqBank* bank) const {
        if(!bank || bank->slot<0 || bank->slot>seqTrackCount)return false;
        const auto cutoff=seqCanceledThrough[bank->slot].load(std::memory_order_acquire);
        return cutoff!=0 && bank->id<=cutoff;
    }

    void discardCanceledNext() {
        if(!canceledSequence(nextSequence))return;
        auto* canceled=nextSequence;
        nextSequence=nullptr;
        canceled->finished.store(true,std::memory_order_release);
    }
    size_t seqHitIndex=0;
    double seqOrigin=0;
    uint64_t seqAudibleStart=0;
    uint64_t seqDue=0;
    uint64_t seqBeatDue=0;
    int seqBeat=0;
    static constexpr int clickFrames=960;
    std::array<std::array<float,clickFrames>,2> seqClicks{};
    std::atomic<int> seqMetronomeLevel{0};
    int clickAt=clickFrames,clickAccent=0;
    std::atomic<uint64_t> seqStopOrder{0};
    uint64_t appliedSeqStop=0;
    struct SeqGain { float left=1.f,right=1.f; };
    std::array<SeqGain,seqTrackCount> seqGains{};
    std::array<std::atomic<uint32_t>,seqTrackCount> seqRequestedMix{};
    std::atomic<uint32_t> seqMixRevision{0};
    uint32_t seqAppliedMix=0;
    static unsigned firstSetBit(uint32_t bits) {
#ifdef _MSC_VER
        unsigned long index;
        _BitScanForward(&index,bits);
        return static_cast<unsigned>(index);
#else
        return static_cast<unsigned>(__builtin_ctz(bits));
#endif
    }
    void fadeVoices() {
        for(auto& v:voices)if(v.sample)shortenFade(v,fadeLength);
    }
    void retire(Voice& v) {if(v.sample)v.sample->refs.fetch_sub(1,std::memory_order_release);v={};}
    void discard(Command& c) {
        if(c.sample)c.sample->refs.fetch_sub(1,std::memory_order_release);
        if(c.bank)c.bank->finished.store(true,std::memory_order_release);
        if(c.sequence)c.sequence->finished.store(true,std::memory_order_release);
    }
    static void shortenFade(Voice& v,int targetFrames) {
        if(targetFrames<=0) targetFrames=1;
        if(v.fade>0) {
            if(v.fade<=targetFrames) return;
            v.gain*=static_cast<float>(v.fade)/static_cast<float>(std::max(1,v.fadeSpan));
        }
        v.fade=v.fadeSpan=targetFrames;
    }
    bool start(Sample* s,int group,float gain,int track=-1,uint64_t gateEnd=0,double speed=1.) {
        if(!s || s->pcm.empty()) {if(s)s->refs.fetch_sub(1,std::memory_order_release);return false;}
        if(group>0) for(auto& v:voices)if(v.sample && v.group==group) {
            const int chokeFrames=(v.sample->hat==1 && s->hat>=2) ?
                (s->hat==3 ? rate*8/1000 : rate*18/1000) : fadeLength;
            shortenFade(v,chokeFrames);
        }
        const uint32_t freeVoices=slotMask & ~activeVoices;
        Voice* chosen;
        if(freeVoices) {
            const unsigned index=firstSetBit(freeVoices);
            chosen=&voices[index];
            activeVoices|=1u<<index;
        } else {
            chosen=&*std::min_element(voices.begin(),voices.end(),[this](const Voice& a,const Voice& b){
                const bool retA = a.fade>0 && a.fade<=fadeLength;
                const bool retB = b.fade>0 && b.fade<=fadeLength;
                if(retA!=retB) return retA;
                const float remA = 1.0f - static_cast<float>(std::min(a.pos, a.sample->pcm.size())) / static_cast<float>(std::max<size_t>(1, a.sample->pcm.size()));
                const float remB = 1.0f - static_cast<float>(std::min(b.pos, b.sample->pcm.size())) / static_cast<float>(std::max<size_t>(1, b.sample->pcm.size()));
                const float av = a.gain * remA;
                const float bv = b.gain * remB;
                return av==bv?a.born<b.born:av<bv;
            });
            const uint32_t freeTails=slotMask & ~activeTails;
            if(!freeTails) { // Under extreme overload, skip the new event instead of cutting a retiring waveform.
                s->refs.fetch_sub(1,std::memory_order_release);overflow.fetch_add(1,std::memory_order_relaxed);return false;
            }
            const unsigned index=firstSetBit(freeTails);
            auto& tail=tails[index];
            tail=*chosen;
            shortenFade(tail,fadeLength);
            activeTails|=1u<<index;
            *chosen={};
        }
        chosen->sample=s;
        chosen->group=group;
        chosen->gain=gain;
        chosen->born=frame;
        chosen->seqTrack=track;
        chosen->gateEnd=gateEnd;
        chosen->speed=speed;
        chosen->pos=0;
        chosen->attackOffset=0;
        chosen->fade=0;
        chosen->fadeSpan=fadeLength;
        chosen->damperGain=1.f;
        chosen->leftGain=1.f;
        chosen->rightGain=1.f;
        chosen->samplePosition=0.;
        chosen->contact=chosen->lowL=chosen->lowR=0.f;
        if(s->expressive) {
            // Four velocity responses, each with a separate round-robin cursor.
            // The first full-strength hit is neutral. Pitch changes stay below four cents.
            const unsigned layer = gain<40.f/127 ? 0 : gain<72.f/127 ? 1 : gain<104.f/127 ? 2 : 3;
            const unsigned hit = s->rotation[layer]++ % 5u;
            constexpr float air[4]={-.46f,-.27f,-.12f,0.f};
            constexpr float pressure[4]={-.17f,-.10f,-.04f,0.f};
            constexpr float edge[5]={0.f,-.072f,.051f,-.028f,.024f};
            constexpr double tune[5]={1.,.9982,1.00165,.9993,1.00085};
            constexpr float pressureDrift[5]={1.f,.972f,.989f,.955f,.981f};
            chosen->gain*=pressureDrift[hit];
            chosen->speed*=tune[hit];
            chosen->brightness=air[layer]+edge[hit];
            chosen->accent=pressure[layer]+edge[hit]*.46f;
            chosen->pole=.38f;
            chosen->release=.99725f;
            // Neutral first hit. Changes are local to the voice, never the source PCM.
            switch(s->strike) {
            case Strike::Kick:
                chosen->pole=.085f;
                chosen->brightness*=.46f;
                chosen->accent+=edge[hit]*.30f;
                break;
            case Strike::Snare:
                chosen->pole=.49f;
                chosen->release=.99865f;
                chosen->brightness+=edge[hit]*.70f;
                break;
            case Strike::Tom:
                chosen->pole=.135f;
                chosen->release=.9981f;
                chosen->brightness+=edge[hit]*.8f;
                break;
            case Strike::Hat:
                chosen->pole=.57f;
                chosen->brightness+=edge[hit]*.84f;
                chosen->release=.9984f;
                break;
            case Strike::Plate: {
                constexpr float zones[5]={0.f,.15f,-.12f,.045f,-.061f};
                chosen->pole=hit==1?.25f:.58f;
                chosen->brightness+=zones[hit];
                chosen->release=.99935f;
                break;
            }
            default: break;
            }
            chosen->contact=1.f;
        }
        if(track>=0) {
            chosen->leftGain=seqGains[track].left;
            chosen->rightGain=seqGains[track].right;
        }
        if(s->attackFrames>0) {
            const unsigned layer=gain<0.50f?0:gain<0.78f?1:2;
            chosen->attackOffset=(layer*2+(s->nextStrike[layer]++ & 1u))*s->attackFrames;
        }
        chosen->damped=s->vibraphone && !pedalOpen;
        if(s->motorDepth>0.f) {
            chosen->tubeFilter=s->tubeFilter;
            const double phase=2.0*pi*wrap(static_cast<double>(frame)*s->motorHz/rate);
            chosen->motorX=std::cos(phase);
            chosen->motorY=std::sin(phase);
        }
        return true;
    }
    void stopGroove() {
        if(groove)groove->finished.store(true,std::memory_order_release);
        if(nextGroove)nextGroove->finished.store(true,std::memory_order_release);
        delayed=0;groove=nextGroove=nullptr;currentStep.store(-1,std::memory_order_relaxed);

    }
    void stopSequence() {
        if(sequence)sequence->finished.store(true,std::memory_order_release);
        if(nextSequence)nextSequence->finished.store(true,std::memory_order_release);
        sequence=nextSequence=nullptr;
        seqClockVersion.fetch_add(1);
        seqClockCount.store(0);
        seqPosition.store(0,std::memory_order_release);
        seqClockVersion.fetch_add(1);
        clickAt=clickFrames;
        fadeSequenceVoices(fadeLength);
    }
    void fadeSequenceVoices(int length) {
        const auto fade=[length](auto& slots) {
            for(auto& voice:slots) {
                if(voice.sample && voice.seqTrack>=0 && voice.fade==0)voice.fade=voice.fadeSpan=length;
            }
        };
        fade(voices);
        fade(tails);
    }
    void activateSequence(SeqBank* next,double origin) {
        const int countIn=sequence==next?0:next->countInBeats;
        if(sequence && sequence!=next) {
            // MKII pattern change stops the outgoing sounds; refreshing the same pattern keeps its tails.
            if(sequence->slot!=next->slot)fadeSequenceVoices(96);
            sequence->finished.store(true,std::memory_order_release);
        }
        sequence=next;
        seqOrigin=origin+countIn*480*next->framesPerTick;
        seqAudibleStart=static_cast<uint64_t>(std::llround(seqOrigin));
        seqClockVersion.fetch_add(1);
        const auto count=seqClockCount.load();
        auto& loop=seqClockLoops[count%seqClockLoops.size()];
        loop.start.store(seqAudibleStart);
        loop.end.store(static_cast<uint64_t>(std::llround(seqOrigin+next->lengthTicks*next->framesPerTick)));
        loop.id.store(next->id);
        loop.length.store(next->lengthTicks);
        loop.framesPerTick.store(next->framesPerTick);
        seqClockCount.store(count+1);
        seqClockVersion.fetch_add(1);
        seqHitIndex=0;
        seqBeat=-countIn;
        seqBeatDue=static_cast<uint64_t>(std::llround(origin));
        scheduleSeqHit();
    }
    void scheduleSeqHit() {
        const int tick=seqHitIndex<sequence->hits.size()?sequence->hits[seqHitIndex].tick:sequence->lengthTicks;
        seqDue=static_cast<uint64_t>(std::llround(seqOrigin+tick*sequence->framesPerTick));
    }
    void triggerSequence() {
        if(seqHitIndex==sequence->hits.size()) {
            const double boundary=seqOrigin+sequence->lengthTicks*sequence->framesPerTick;
            discardCanceledNext();
            if(nextSequence) {
                activateSequence(nextSequence,boundary);
                nextSequence=nullptr;
            } else if(sequence->oneShot) {
                stopSequence();
                return;
            } else {
                activateSequence(sequence,boundary);
            }
        }
        while(seqHitIndex<sequence->hits.size() && frame>=seqDue) {
            const auto first=seqHitIndex;
            const int tick=sequence->hits[first].tick;
            std::array<const SeqHit*,17> winners{};
            while(seqHitIndex<sequence->hits.size() && sequence->hits[seqHitIndex].tick==tick) {
                const auto& hit=sequence->hits[seqHitIndex++];
                const auto& gain=seqGains[hit.track];
                const int group=sequence->groups[hit.track];
                if(group==0 || (gain.left==0.f && gain.right==0.f))continue;
                const auto* before=winners[group];
                const int priority=sequence->samples[hit.track]->hat;
                if(!before || priority>sequence->samples[before->track]->hat ||
                   (priority==sequence->samples[before->track]->hat && hit.track>before->track))winners[group]=&hit;
            }
            for(auto at=first;at<seqHitIndex;++at) {
                const auto& hit=sequence->hits[at];
                const auto& gain=seqGains[hit.track];
                const int group=sequence->groups[hit.track];
                if((gain.left==0.f && gain.right==0.f) || (group>0 && winners[group]!=&hit))continue;
                auto* sample=sequence->samples[hit.track];
                sample->refs.fetch_add(1,std::memory_order_relaxed);
                const auto gateEnd=hit.gateTicks==0?uint64_t{0}:
                    frame+static_cast<uint64_t>(std::llround(hit.gateTicks*sequence->framesPerTick));
                start(sample,group,hit.gain,hit.track,gateEnd,hit.speed);
            }
            scheduleSeqHit();
        }
    }
    float renderSeqClick(int level) {
        if(sequence && frame<seqAudibleStart)level=sequence->countInVolume;
        if(!level){clickAt=clickFrames;return 0.f;}
        if(sequence && frame>=seqBeatDue) {
            const double beatFrames=sequence->framesPerTick*480;
            if(frame>seqBeatDue) {
                seqBeat=std::max(seqBeat,static_cast<int>((frame-seqOrigin)/beatFrames));
                seqBeatDue=static_cast<uint64_t>(std::llround(seqOrigin+seqBeat*beatFrames));
                if(seqBeatDue<frame)seqBeatDue=static_cast<uint64_t>(std::llround(seqOrigin+(++seqBeat)*beatFrames));
            }
            if(frame==seqBeatDue) {
                clickAccent=seqBeat%sequence->beatsPerBar==0?1:0;
                clickAt=0;
                seqBeatDue=static_cast<uint64_t>(std::llround(seqOrigin+(++seqBeat)*beatFrames));
            }
        }
        return clickAt<clickFrames?seqClicks[clickAccent][clickAt++]*(level*.048f):0.f;
    }
    void updateSeqPosition() {
        if(!sequence)return;
        seqClockFrame.store(frame);
        if(frame<=seqAudibleStart) {
            seqPosition.store(0,std::memory_order_release);
            return;
        }
        const int tick=std::clamp(static_cast<int>((static_cast<double>(frame)-seqOrigin)/sequence->framesPerTick),
            0,sequence->lengthTicks-1);
        seqPosition.store((sequence->id<<seqPositionBits)|static_cast<uint64_t>(tick),std::memory_order_release);
    }
    void readSeqMix() {
        const auto revision=seqMixRevision.load(std::memory_order_acquire);
        if(revision==seqAppliedMix || (revision&1u))return;
        std::array<SeqGain,seqTrackCount> mix;
        for(int track=0;track<seqTrackCount;++track) {
            const auto packed=seqRequestedMix[track].load(std::memory_order_relaxed);
            mix[track]={static_cast<float>(packed>>16)/65535.f,static_cast<float>(packed&0xffffu)/65535.f};
        }
        std::atomic_thread_fence(std::memory_order_acquire);
        if(seqMixRevision.load(std::memory_order_relaxed)!=revision)return;
        seqGains=mix;
        seqAppliedMix=revision;
    }
    void apply(Command& c) {
        switch(c.kind) {
            case Kind::Play:start(c.sample,c.group,c.gain,c.seqTrack);break;
            case Kind::MacroFilter:
                macroFilter.set(c.macroMode,c.macroCutoff,c.macroQ);
                macroFilterRight.set(c.macroMode,c.macroCutoff,c.macroQ);
                break;
            case Kind::Damp:
                for(auto& v:voices) if(v.sample && v.sample->id==c.dampId && v.seqTrack<0) {
                    // Closing a pedal further may shorten a fade, never restart it.
                    shortenFade(v,c.dampFrames);
                }
                break;
            case Kind::MalletPedal:
                pedalOpen=c.held;
                if(pedalOpen) {
                    for(auto& v:voices)if(v.sample && v.sample->vibraphone) {
                        v.damped=false;
                    }
                    for(auto& v:tails)if(v.sample && v.sample->vibraphone) {
                        v.damped=false;
                    }
                } else {
                    for(auto& v:voices)if(v.sample && v.sample->vibraphone)v.damped=true;
                    for(auto& v:tails)if(v.sample && v.sample->vibraphone)v.damped=true;
                }
                break;
            case Kind::Stop:
                fadeVoices();break;
            case Kind::StopGrooveForReload:fadeVoices();[[fallthrough]];
            case Kind::StopGroove:stopGroove();break;
            case Kind::Groove:
                if(c.order<=appliedGrooveStop){discard(c);break;}
                if(sequence)stopSequence();
                if(!groove){
                    groove=c.bank;
                    nextStep=static_cast<double>(frame);
                    nextStepFrame=static_cast<uint64_t>(std::llround(nextStep));
                    step=0;
                }
                else {if(nextGroove)nextGroove->finished.store(true,std::memory_order_release);nextGroove=c.bank;}
                break;
            case Kind::Sequence:
                if(c.order<=appliedSeqStop || canceledSequence(c.sequence) ||
                   (c.sequence->afterId!=0 && (!sequence || sequence->id!=c.sequence->afterId))) {
                    discard(c);
                    break;
                }
                if(groove)stopGroove();
                if(nextSequence)nextSequence->finished.store(true,std::memory_order_release);
                nextSequence=nullptr;
                if(!sequence || c.seqImmediate)activateSequence(c.sequence,static_cast<double>(frame));
                else nextSequence=c.sequence;
                break;
            case Kind::StopSequence:stopSequence();break;
        }
    }
    float readVoice(Voice& v, float& stereoDelta) {
        if(v.pos>=v.sample->pcm.size()){retire(v);return 0;}
        const auto& sample=*v.sample;
        const bool pitched=v.speed!=1.;
        const size_t pos=v.pos;
        const float fraction=pitched?static_cast<float>(v.samplePosition-pos):0.f;
        if(pitched) {
            v.samplePosition+=v.speed;
            v.pos=static_cast<size_t>(v.samplePosition);
        } else ++v.pos;
        const auto read=[&](const std::vector<float>& pcm) {
            if(!pitched || pos+1>=pcm.size()) return pcm[pos];
            if(pos>=1 && pos+2<pcm.size()) {
                const float y0=pcm[pos-1], y1=pcm[pos], y2=pcm[pos+1], y3=pcm[pos+2];
                const float a = -0.5f*y0 + 1.5f*y1 - 1.5f*y2 + 0.5f*y3;
                const float b = y0 - 2.5f*y1 + 2.0f*y2 - 0.5f*y3;
                const float c = -0.5f*y0 + 0.5f*y2;
                return ((a*fraction + b)*fraction + c)*fraction + y1;
            }
            const float value=pcm[pos];
            return value+(pcm[pos+1]-value)*fraction;
        };
        float x=read(sample.pcm);
        if(pos<sample.attackFrames) {
            const size_t blendFrames=std::min<size_t>(768,sample.attackFrames);
            const size_t start=sample.attackFrames-blendFrames;
            const float fracPos=static_cast<float>(pos)+fraction;
            const float t=fracPos<static_cast<float>(start)?0.f:std::min(1.f,(fracPos-static_cast<float>(start)+1.f)/blendFrames);
            const float blend=t*t*(3.f-2.f*t);
            const size_t atkIdx=v.attackOffset+pos;
            const float atk0=sample.attacks[atkIdx];
            const float attack=(pitched && pos+1<sample.attackFrames)
                ? atk0+(sample.attacks[atkIdx+1]-atk0)*fraction
                : atk0;
            x=attack+(x-attack)*blend;
        }
        if(sample.motorDepth>0.f) {
            const double paddle=0.5*(1.0-v.motorX);
            const float tubeBand=v.tubeFilter.band(x);
            x+=static_cast<float>((1.0-sample.motorDepth*paddle)-1.0)*tubeBand;
            const double nextX=v.motorX*sample.motorCos-v.motorY*sample.motorSin;
            v.motorY=v.motorX*sample.motorSin+v.motorY*sample.motorCos;
            v.motorX=nextX;
        }
        if(v.damped) {
            // Felt closes gradually. Leave the initial contact audible on a closed-pedal strike.
            if(pos>=rate/150) v.damperGain*=0.99856f;
            x*=v.damperGain;
            if(v.damperGain<0.0001f) { retire(v); return 0; }
        } else if(v.damperGain<1.f) {
            v.damperGain+=static_cast<float>((1.f-v.damperGain)*0.00021);
            v.damperGain=std::min(1.f,v.damperGain);
            x*=v.damperGain;
        }
        float gain=v.gain;
        if(v.fade>0) gain*=static_cast<float>(v.fade)/v.fadeSpan;
        float right=sample.right.empty()?0.f:read(sample.right);
        if(v.contact>0.f) {
            // Separate stereo histories, matched modulation. Fade the transient EQ
            // back to the unmodified sustain at a rate set by the instrument.
            const auto shape=[&](float value, float& low) {
                low+=v.pole*(value-low);
                return value+v.contact*(v.accent*value+v.brightness*(value-low));
            };
            x=shape(x,v.lowL);
            if(!sample.right.empty()) right=shape(right,v.lowR);
            v.contact*=v.release;
            if(v.contact<.0001f) v.contact=0.f;
        }
        if(!sample.right.empty()) stereoDelta+=(right-x)*gain;
        x*=gain;
        const bool faded=v.fade>0 && --v.fade==0;
        if(faded || v.pos>=sample.pcm.size())retire(v);
        return x;
    }
    void mixActive(std::array<Voice,voiceSlots>& slots,uint32_t& mask,float& dry,float& mallets,float& fm,
                   float& stereoDelta,float& seqLeft,float& seqRight,
                   float* stems,const int* stemIndex,size_t stemStride) {
        // Ascending slot order preserves float summation order within each bus.
        const auto mixSlot=[&](Voice& voice,uint32_t bit) {
            if(voice.seqTrack>=0) {
                if(voice.gateEnd && frame>=voice.gateEnd && voice.fade==0)voice.fade=voice.fadeSpan=96;
                const int track=voice.seqTrack;
                const auto smooth=[](float current,float target) {
                    return std::abs(target-current)<.00001f?target:current+(target-current)*.006f;
                };
                voice.leftGain=smooth(voice.leftGain,seqGains[track].left);
                voice.rightGain=smooth(voice.rightGain,seqGains[track].right);
                const float leftGain=voice.leftGain,rightGain=voice.rightGain;
                float delta=0.f;
                const float sample=readVoice(voice,delta);
                const float left=sample*leftGain,right=(sample+delta)*rightGain;
                seqLeft+=left;seqRight+=right;
                if(stems && stemIndex[track]>=0) {
                    auto* stem=stems+static_cast<size_t>(stemIndex[track])*stemStride;
                    stem[0]+=left;
                    stem[1]+=right;
                }
            }
            else if(voice.sample->fm)fm+=readVoice(voice,stereoDelta);
            else if(voice.sample->attackFrames>0)mallets+=readVoice(voice,stereoDelta);
            else dry+=readVoice(voice,stereoDelta);
            if(!voice.sample)mask&=~bit;
        };
        if(mask==slotMask) {
            uint32_t bit=1;
            for(auto& voice:slots) {
                mixSlot(voice,bit);
                bit<<=1;
            }
            return;
        }
        for(uint32_t active=mask;active;active&=active-1) {
            const unsigned index=firstSetBit(active);
            mixSlot(slots[index],1u<<index);
        }
    }
public:
    std::atomic<uint64_t> clock{0}, overflow{0};
    std::atomic<int> currentStep{-1};
    struct GrooveEvent {
        uint64_t frame=0;
        uint32_t step=0,mask=0,bpm=0;
        uint64_t requestId=0;
        std::array<uint64_t,2> packedVelocities{};

        void addHit(int pad,float gain) {
            const auto velocity=static_cast<uint64_t>(std::lround(std::clamp(gain,0.f,1.f)*127.f));
            mask|=1u<<pad;
            packedVelocities[pad/8]|=velocity<<((pad%8)*8);
        }
    };
    SpscQueue<GrooveEvent,128> grooveEvents;
    std::atomic<uint64_t> grooveEventDrops{0};
    std::atomic<float> peak{0};
    std::atomic<uint64_t> seqPosition{0};
    std::atomic<uint32_t> seqClockVersion{0};
    std::atomic<uint64_t> seqClockFrame{0};
    std::atomic<uint64_t> seqClockCount{0};
    struct SeqClockLoop {
        std::atomic<uint64_t> start{0},end{0},id{0};
        std::atomic<int> length{0};
        std::atomic<double> framesPerTick{1.0};
    };
    // The current render callback can be several loops ahead of a delayed touch.
    std::array<SeqClockLoop,32> seqClockLoops{};

    uint64_t sequenceTickAt(double heard,uint64_t* ordinal=nullptr) const {
        const auto count=seqClockCount.load();
        const auto available=std::min(count,static_cast<uint64_t>(seqClockLoops.size()));
        for(uint64_t i=0;i<available;++i) {
            const auto& loop=seqClockLoops[(count-1-i)%seqClockLoops.size()];
            const double start=static_cast<double>(loop.start.load());
            if(heard<start)continue;
            if(heard>=static_cast<double>(loop.end.load()))return 0;
            const int length=loop.length.load();
            const double tick=(heard-start)/loop.framesPerTick.load();
            if(length<=0)return 0;
            const auto rounded=static_cast<uint64_t>(std::min<long long>(std::llround(tick),length-1));
            if(ordinal)*ordinal=count-i;
            return (loop.id.load()<<seqPositionBits)|rounded;
        }
        return 0;
    }

    Mixer() {
        for(auto& cutoff:seqCanceledThrough)cutoff.store(0,std::memory_order_relaxed);
        for(int accent=0;accent<2;++accent)for(int i=0;i<clickFrames;++i) {
            const double phase=static_cast<double>(i)/clickFrames;
            seqClicks[accent][i]=static_cast<float>(std::sin(2*pi*(accent?1760:1175)*i/rate)*
                std::min(1.,16*phase)*(1-phase)*(1-phase));
        }
    }
    void cancelSequence(int slot,uint64_t through) {
        if(slot>=0 && slot<=seqTrackCount) {
            uint64_t cur=seqCanceledThrough[slot].load(std::memory_order_relaxed);
            while(cur<through && !seqCanceledThrough[slot].compare_exchange_weak(
                cur,through,std::memory_order_release,std::memory_order_relaxed)){}
        }
    }
    void setSeqMetronome(int level) {seqMetronomeLevel.store(std::clamp(level,0,5),std::memory_order_relaxed);}
    void setSeqMix(const std::array<uint32_t,seqTrackCount>& mix) {
        seqMixRevision.fetch_add(1,std::memory_order_relaxed);
        std::atomic_thread_fence(std::memory_order_release);
        for(int track=0;track<seqTrackCount;++track)seqRequestedMix[track].store(mix[track],std::memory_order_relaxed);
        seqMixRevision.fetch_add(1,std::memory_order_release);
    }
    bool enqueue(Command c) {
        c.order=++order;
        if(c.kind==Kind::StopSequence) {
            seqStopOrder.store(c.order,std::memory_order_release);
            return true;
        }
        if(c.kind==Kind::StopGroove || c.kind==Kind::StopGrooveForReload) {
            // Track fade requests separately so a plain StopGroove cannot drop a pending reload fade.
            if(c.kind==Kind::StopGrooveForReload) requestedGrooveFadeOrder.store(c.order,std::memory_order_release);
            requestedGrooveStop.store(c.order,std::memory_order_release);
            return true;
        }
        if(!commands.push(c)){overflow.fetch_add(1,std::memory_order_relaxed);return false;}return true;
    }
    void render(float* out,int count,int channels=1,float* stems=nullptr,const int* stemIndex=nullptr) {
        if(!out || count<=0 || channels<=0)return;
        Command c;
        for(int i=0;i<64 && commands.pop(c);i++) {
            if(pendingCount==pending.size()){discard(c);overflow.fetch_add(1,std::memory_order_relaxed);continue;}
            size_t at=pendingCount++;
            while(at>0 && (pending[at-1].frame>c.frame || (pending[at-1].frame==c.frame && pending[at-1].order>c.order))){pending[at]=pending[at-1];--at;}
            pending[at]=c;
        }
        const auto stopOrder=requestedGrooveStop.load(std::memory_order_acquire);
        if(stopOrder!=appliedGrooveStop) {
            const auto prevStop=appliedGrooveStop;
            appliedGrooveStop=stopOrder;
            stopGroove();
            if(requestedGrooveFadeOrder.load(std::memory_order_acquire)>prevStop)fadeVoices();
        }
        const auto sequenceStop=seqStopOrder.load(std::memory_order_acquire);
        if(sequenceStop!=appliedSeqStop) {
            appliedSeqStop=sequenceStop;
            stopSequence();
        }
        discardCanceledNext();
        if(canceledSequence(sequence)) {
            auto* following=nextSequence;
            nextSequence=nullptr;
            stopSequence();
            if(following)activateSequence(following,static_cast<double>(frame));
        }
        readSeqMix();
        const int metro=seqMetronomeLevel.load(std::memory_order_relaxed);
        const bool counting=sequence && frame<seqAudibleStart;
        if(!metro && !counting)clickAt=clickFrames;
        // The callback clock keeps running while silent, including the vibraphone motor's phase.
        const auto blockEnd=frame+static_cast<uint64_t>(count);
        if(pendingCount==0 && !activeVoices && !activeTails &&
           macroFilter.mode==0 && macroFilter.activeMode==0 && macroFilterRight.activeMode==0 &&
           clickAt==clickFrames && (!sequence || (seqDue>=blockEnd && ((!metro && !counting) || seqBeatDue>=blockEnd))) &&
           (!groove || (nextStepFrame>=blockEnd && (!delayed || nextDelayedFrame>=blockEnd)))) {
            // Match the per-sample release, including the float fixed point near unity.
            const auto recover=[count](float gain,float speed) {
                for(int i=0;i<count;i++) {
                    const float next=gain+(1.f-gain)*speed;
                    if(next==gain)break;
                    gain=next;
                }
                return gain;
            };
            limiterGain=recover(limiterGain,.00025f);
            malletBusGain=recover(malletBusGain,.0008f);
            fmBusGain=recover(fmBusGain,.0012f);
            std::fill_n(out,static_cast<size_t>(count)*channels,0.f);
            frame+=count;
            updateSeqPosition();
            clock.store(frame,std::memory_order_release);
            peak.store(0.f,std::memory_order_relaxed);
            return;
        }
        float blockPeak=0;
        size_t pendingHead=0;
        for(int i=0;i<count;i++,frame++) {
            while(pendingHead<pendingCount && pending[pendingHead].frame<=frame) {
                apply(pending[pendingHead++]);
            }
            if(sequence && frame>=seqDue)triggerSequence();
            if(groove && frame>=nextStepFrame) {
                if(nextGroove) {
                    const bool sameRequest=nextGroove->requestId==groove->requestId && groove->requestId!=0;
                    groove->finished.store(true,std::memory_order_release);
                    groove=nextGroove;nextGroove=nullptr;
                    if(!sameRequest){delayed=0;delayedStep.fill(0);}
                    step%=groove->subdivisions;
                }
                const uint16_t mask=groove->masks[step];
                const double bpm=clamp(groove->bpm,40,200);
                GrooveEvent event{frame,static_cast<uint32_t>(step),0,
                    static_cast<uint32_t>(std::lround(bpm)),groove->requestId};
                // One articulation wins per choke family on a simultaneous step.
                for(int pad=0;pad<16;pad++)if(mask&(1u<<pad)) {
                    if(!groove->samples[pad])continue;
                    int group=groove->groups[pad];bool superseded=false;
                    const auto ticks=groove->delays[step*16+pad];
                    if(group>0) for(int other=0;other<16;other++) {
                        if(other==pad || !(mask&(1u<<other)) || groove->groups[other]!=group)continue;
                        if(groove->delays[step*16+other]!=ticks || !groove->samples[other])continue;
                        const auto* a=groove->samples[pad];
                        const auto* b=groove->samples[other];
                        const int priorityA=a?a->hat:0, priorityB=b?b->hat:0;
                        superseded|=priorityA==priorityB ? other>pad : priorityB>priorityA;
                    }
                    if(superseded)continue;
                    if(ticks>0) {
                        const auto at=frame+static_cast<uint64_t>(std::llround(ticks*rate*60.0/(bpm*480)));
                        if(!delayed || at<nextDelayedFrame)nextDelayedFrame=at;
                        delayed|=static_cast<uint16_t>(1u<<pad);
                        delayedStep[pad]=step;
                        due[pad]=at;
                        continue;
                    }
                    const auto gain=groove->gains[step*16+pad];
                    if(auto* sample=groove->samples[pad]) {
                        sample->refs.fetch_add(1,std::memory_order_relaxed);
                        if(start(sample,group,gain))event.addHit(pad,gain);
                    }
                }
                currentStep.store(step,std::memory_order_relaxed);
                if(!grooveEvents.push(event))grooveEventDrops.fetch_add(1,std::memory_order_relaxed);
                double offset=groove->subdivisions==12?0:(clamp(groove->swing,50,68)-50)/100;
                nextStep+=rate*60.0/(bpm*(groove->subdivisions/4.0))*(1+(step%2==0?offset:-offset));
                nextStepFrame=static_cast<uint64_t>(std::llround(nextStep));
                step=(step+1)%groove->subdivisions;
            }
            if(groove && delayed && frame>=nextDelayedFrame) {
                nextDelayedFrame=std::numeric_limits<uint64_t>::max();
                for(uint32_t waiting=delayed;waiting;waiting&=waiting-1) {
                    const int pad=firstSetBit(waiting);
                    if(frame<due[pad]) {
                        nextDelayedFrame=std::min(nextDelayedFrame,due[pad]);
                        continue;
                    }
                    delayed &= static_cast<uint16_t>(~(1u<<pad));
                    const int dStep=delayedStep[pad];
                    const auto gain=groove->gains[dStep*16+pad];
                    bool played=false;
                    if(auto* sample=groove->samples[pad]) {sample->refs.fetch_add(1,std::memory_order_relaxed);played=start(sample,groove->groups[pad],gain);}
                    if(played) {
                        GrooveEvent event{frame,static_cast<uint32_t>(dStep),0,
                            static_cast<uint32_t>(std::lround(clamp(groove->bpm,40,200))),groove->requestId};
                        event.addHit(pad,gain);
                        if(!grooveEvents.push(event))grooveEventDrops.fetch_add(1,std::memory_order_relaxed);
                    }
                }
            }
            float x=0.f, mallets=0.f, fm=0.f, stereoDelta=0.f, seqLeft=0.f, seqRight=0.f;
            auto* frameStems=stems?stems+static_cast<size_t>(i)*2:nullptr;
            const size_t stemStride=static_cast<size_t>(count)*2;
            mixActive(voices,activeVoices,x,mallets,fm,stereoDelta,seqLeft,seqRight,frameStems,stemIndex,stemStride);
            mixActive(tails,activeTails,x,mallets,fm,stereoDelta,seqLeft,seqRight,frameStems,stemIndex,stemStride);
            // Reserve space for other engines before the main bus. Attacks use a smooth knee.
            const float malletAbs=std::abs(mallets);
            const float wantedMallet=malletAbs>0.46f?0.46f/malletAbs:1.f;
            malletBusGain+=(wantedMallet-malletBusGain)*(wantedMallet<malletBusGain?0.08f:0.0008f);
            mallets*=malletBusGain;
            const float postMalletAbs=std::abs(mallets);
            if(postMalletAbs>0.46f) {
                mallets=std::copysign(0.46f+0.13f*std::tanh((postMalletAbs-0.46f)/0.13f),mallets);
            }
            const float fmAbs=std::abs(fm);
            const float wantedFm=fmAbs>.60f?.60f/fmAbs:1.f;
            fmBusGain+=(wantedFm-fmBusGain)*(wantedFm<fmBusGain?.08f:.0012f);
            fm*=fmBusGain;
            const float postFm=std::abs(fm);
            if(postFm>.60f)fm=std::copysign(.60f+.08f*std::tanh((postFm-.60f)/.08f),fm);
            x+=mallets+fm;
            float right=x+stereoDelta+seqRight;
            x+=seqLeft;
            if(!std::isfinite(x))x=0.f;
            if(!std::isfinite(right))right=0.f;
            x=macroFilter.process(x);
            right=macroFilterRight.process(right);
            if(!std::isfinite(x)){x=0.f;macroFilter.svf.z1=0;macroFilter.svf.z2=0;}
            if(!std::isfinite(right)){right=0.f;macroFilterRight.svf.z1=0;macroFilterRight.svf.z2=0;}
            const float click=renderSeqClick(metro);
            x+=click;
            right+=click;
            // Smooth-attack bus limiter + C1 soft-knee ceiling above 0.70 (prevents polyphonic sustain saturation on phone speakers).
            const float preAbs=std::max(std::abs(x),std::abs(right));
            const float wanted=preAbs>0.70f?0.70f/preAbs:1.0f;
            const float coeff=wanted<limiterGain?0.030f:0.00025f;
            limiterGain+=(wanted-limiterGain)*coeff;
            const auto limited=[&](float value) {
                value*=limiterGain;
                const float absolute=std::abs(value);
                return absolute>0.70f ? std::copysign(0.70f+0.20f*std::tanh((absolute-0.70f)/0.20f),value) : value;
            };
            x=limited(x);
            right=limited(right);
            blockPeak=std::max({blockPeak,std::abs(x),std::abs(right)});
            const size_t base=static_cast<size_t>(i)*channels;
            const float mono=(x+right)*.5f;
            out[base]=channels==1?mono:x;
            if(channels>1)out[base+1]=right;
            for(int ch=2;ch<channels;ch++)out[base+ch]=0.f;
        }
        if(pendingHead>0) {
            for(size_t k=pendingHead;k<pendingCount;k++) pending[k-pendingHead]=pending[k];
            pendingCount-=pendingHead;
        }
        updateSeqPosition();
        clock.store(frame,std::memory_order_release);peak.store(blockPeak,std::memory_order_relaxed);
    }
    // Only after the device callback is stopped; releases reservations without freeing buffers.
    void reset() {
        stopGroove();stopSequence();GrooveEvent event;while(grooveEvents.pop(event)){}
        for(auto& v:voices)retire(v);for(auto& v:tails)retire(v);
        activeVoices=activeTails=0;
        Command c;while(commands.pop(c))discard(c);for(size_t i=0;i<pendingCount;i++)discard(pending[i]);pendingCount=0;
        macroFilter=MacroFilterState{};macroFilterRight=MacroFilterState{};limiterGain=1;malletBusGain=1;fmBusGain=1;
    }
};
}
