#pragma once
#include "AudioCoreTypes.h"

namespace boom {
class Mixer {
    static constexpr int fadeLength=480;
    static constexpr unsigned voiceSlots=16;
    static constexpr uint32_t slotMask=(1u<<voiceSlots)-1;
    struct Voice {
        Sample* sample=nullptr;
        size_t pos=0, attackOffset=0;
        size_t upperAttack=0;
        float stageLow=0.f;
        float stageApX1=0.f, stageApY1=0.f;
        float layerMix=0.f, feltLow=0.f, feltHigh=1.f, handLimit=1.f;
        bool handMute=false;
        int group=0, fade=0, fadeSpan=fadeLength;
        float gain=1, damperGain=1;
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
    uint64_t frame=0, order=0;
    MacroFilterState macroFilter, macroFilterRight;
    float limiterGain=1;
    float malletBusGain=1;
    bool pedalOpen=true;
    float fmBusGain=1;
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
    }
    static void shortenFade(Voice& v,int targetFrames) {
        if(targetFrames<=0) targetFrames=1;
        if(v.fade>0) {
            if(v.fade<=targetFrames) return;
            v.gain*=static_cast<float>(v.fade)/static_cast<float>(std::max(1,v.fadeSpan));
        }
        v.fade=v.fadeSpan=targetFrames;
    }
    bool start(Sample* s,int group,float gain) {
        if(!s || s->pcm.empty() || !std::isfinite(gain) ||
           (!s->right.empty() && s->right.size()!=s->pcm.size()) ||
           (s->attackFrames && s->attacks.size() != s->attackFrames*(s->fm ? Sample::fmAttacks : Sample::malletAttacks))) {
            if(s)s->refs.fetch_sub(1,std::memory_order_release);
            return false;
        }
        // A dropped strike must not choke a sounding hat.
        if(activeVoices==slotMask && activeTails==slotMask) {
            s->refs.fetch_sub(1,std::memory_order_release);
            overflow.fetch_add(1,std::memory_order_relaxed);
            return false;
        }
        if(group>0) for(auto& v:voices)if(v.sample && v.group==group) {
            // A repeated pad should not layer its entire old attack over the next hit.
            const int chokeFrames=(v.sample->hat==1 && s->hat>=2) ?
                (s->hat==3 ? rate*8/1000 : rate*18/1000) :
                (v.sample==s ? std::max(1, rate*4/1000) : fadeLength);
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
                // Prefer a releasing voice, then preserve the first 5 ms of new strikes.
                const bool freshA = frame-a.born < static_cast<uint64_t>(rate/200);
                const bool freshB = frame-b.born < static_cast<uint64_t>(rate/200);
                if(freshA!=freshB) return !freshA;
                const float remA = 1.0f - static_cast<float>(std::min(a.pos, a.sample->pcm.size())) / static_cast<float>(std::max<size_t>(1, a.sample->pcm.size()));
                const float remB = 1.0f - static_cast<float>(std::min(b.pos, b.sample->pcm.size())) / static_cast<float>(std::max<size_t>(1, b.sample->pcm.size()));
                const auto remainingGain=[](const Voice& v) {
                    return std::abs(v.gain)*(v.fade>0 ? static_cast<float>(v.fade)/std::max(1,v.fadeSpan) : 1.f);
                };
                const float av = remainingGain(a) * remA;
                const float bv = remainingGain(b) * remB;
                return av==bv?a.born<b.born:av<bv;
            });
            const uint32_t freeTails=slotMask & ~activeTails;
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
        chosen->speed=1.;
        chosen->pos=0;
        chosen->attackOffset=0;
        chosen->upperAttack=0;
        chosen->layerMix=chosen->feltLow=0.f;
        chosen->feltHigh=chosen->handLimit=1.f;
        chosen->handMute=false;
        chosen->fade=0;
        chosen->fadeSpan=fadeLength;
        chosen->damperGain=1.f;
        chosen->samplePosition=0.;
        chosen->contact=chosen->lowL=chosen->lowR=0.f;
        if(s->expressive && (s->fm || !s->attackFrames)) {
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
        if(s->attackFrames>0 && s->fm) {
            // Continuous velocity interpolation across FM velocity knots 46, 82, 120.
            const float level=std::clamp((gain*127.f-46.f)/36.f,0.f,2.f);
            const unsigned lo=static_cast<unsigned>(level);
            const unsigned hi=std::min(lo+1u,2u);
            const unsigned hit=s->nextStrike[lo]++ & 1u;
            chosen->attackOffset=(lo*2+hit)*s->attackFrames;
            chosen->upperAttack=(hi*2+hit)*s->attackFrames;
            chosen->layerMix=level-lo;
        } else if(s->attackFrames>0) {
            // Same physical strike in both layers. MIDI knots 15, 43, 71, 99, 127.
            const float level=std::clamp((gain*127.f-15.f)/28.f,0.f,4.f);
            const unsigned lo=static_cast<unsigned>(level);
            const unsigned hi=std::min(lo+1u,4u);
            const unsigned hit=s->malletCursor++ % Sample::malletRotations;
            chosen->attackOffset=(lo*Sample::malletRotations+hit)*s->attackFrames;
            chosen->upperAttack=(hi*Sample::malletRotations+hit)*s->attackFrames;
            chosen->layerMix=level-lo;
        }
        chosen->damped=s->vibraphone && !pedalOpen;
        chosen->stageApX1=chosen->stageApY1=0.f;
        if(s->motorDepth>0.f) {
            chosen->tubeFilter=s->tubeFilter;
            const double phase=2.0*pi*wrap(static_cast<double>(frame)*s->motorHz/rate);
            chosen->motorX=std::cos(phase);
            chosen->motorY=std::sin(phase);
        }
        return true;
    }
    void apply(Command& c) {
        switch(c.kind) {
            case Kind::Play:start(c.sample,c.group,c.gain);break;
            case Kind::MacroFilter:
                macroFilter.set(c.macroMode,c.macroCutoff,c.macroQ);
                macroFilterRight.set(c.macroMode,c.macroCutoff,c.macroQ);
                break;
            case Kind::Damp: {
                const auto dampMatching = [&](auto& slots) {
                    for(auto& v:slots) if(v.sample && v.sample->id==c.dampId) {
                        // Closing a pedal further may shorten a fade, never restart it.
                        if(v.sample->mallet) v.handMute=true;
                        shortenFade(v,c.dampFrames);
                    }
                };
                dampMatching(voices);
                dampMatching(tails);
                break;
            }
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
        }
    }
    float readVoice(Voice& v, float& stereoDelta, float* busSide=nullptr) {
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
            const auto strike=[&](size_t offset) {
                const size_t idx=offset+pos;
                const float a=sample.attacks[idx];
                return pitched && pos+1<sample.attackFrames
                    ? a+(sample.attacks[idx+1]-a)*fraction : a;
            };
            float attack=strike(v.attackOffset);
            if(v.layerMix>0.f) attack+=(strike(v.upperAttack)-attack)*v.layerMix;
            x=attack+(x-attack)*blend;
        }
        if(sample.motorDepth>0.f) {
            const double paddle=0.5*(1.0-v.motorX);
            const float tubeBand=v.tubeFilter.band(x);
            // Aligned with offline VibraphoneRenderer (~3-5.5 dB instead of -16.5 dB notch).
            x+=static_cast<float>(-0.42*sample.motorDepth*paddle)*tubeBand;
            const double nextX=v.motorX*sample.motorCos-v.motorY*sample.motorSin;
            v.motorY=v.motorX*sample.motorSin+v.motorY*sample.motorCos;
            v.motorX=nextX;
        }
        if(v.damped || v.handMute || v.damperGain<1.f) {
            // Felt damps the upper partials first. Reopening stops the loss without
            // restoring energy that has already dissipated.
            v.feltLow+=.18f*(x-v.feltLow);
            if(v.damped && pos>=rate/150) {
                v.damperGain*=.99856f;
                v.feltHigh*=.996f;
                if(v.damperGain<.0001f) { retire(v); return 0; }
            }
            if(v.handMute && v.fade>0) {
                const float remaining=static_cast<float>(v.fade)/v.fadeSpan;
                v.handLimit=std::min(v.handLimit,remaining*remaining);
            }
            x=(v.feltLow+(x-v.feltLow)*v.feltHigh*v.handLimit)*v.damperGain;
        }
        float gain=v.gain;
        if(v.fade>0) gain*=static_cast<float>(v.fade)/v.fadeSpan;
        // Only soften discontinuous endpoints. Preserve already tapered hits.
        if(sample.pcm.size()>=256 && sample.pcm.size()-pos<=64 &&
           (std::abs(sample.pcm.back())>.003f ||
            (!sample.right.empty() && std::abs(sample.right.back())>.003f))) {
            const float t=static_cast<float>(sample.pcm.size()-pos-1)/63.f;
            gain*=t*t*(3.f-2.f*t);
        }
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
        else if(sample.mallet && sample.stageWidth>0.f) {
            const auto sampleAt=[&](size_t p) -> float {
                if(p<sample.attackFrames) {
                    float a=sample.attacks[v.attackOffset+p];
                    if(v.layerMix>0.f) a+=(sample.attacks[v.upperAttack+p]-a)*v.layerMix;
                    return a;
                }
                return sample.pcm[p];
            };
            // 48 kHz equivalent of SynthAudioCommon's bar-width dipole + 4/8 ms early reflections.
            const float apCoeff=sample.stageApCoeff!=0.f?sample.stageApCoeff:-0.88f;
            const float apOut=apCoeff*x+v.stageApX1-apCoeff*v.stageApY1;
            v.stageApX1=x;
            v.stageApY1=apOut;
            const float dipole=(apOut-x)*.14f;
            const float early=pos>=192 ? sampleAt(pos-192)*.072f : 0.f;
            const float late=pos>=384 ? sampleAt(pos-384)*.046f : 0.f;
            const float image=.29f*sample.stagePosition*x+dipole+(early-late)*v.damperGain*v.handLimit;
            v.stageLow+=.020726f*(image-v.stageLow);
            const float fade=std::min(1.f,static_cast<float>(sample.pcm.size()-1-pos)/192.f);
            const float room=std::max(0.f,1.f-std::abs(x));
            const float side=clamp((image-v.stageLow)*sample.stageWidth*fade,-room,room);
            if(busSide) *busSide+=side*gain;
            else { x-=side; stereoDelta+=2.f*side*gain; }
        }
        x*=gain;
        const bool faded=v.fade>0 && --v.fade==0;
        if(faded || v.pos>=sample.pcm.size())retire(v);
        return x;
    }
    void mixActive(std::array<Voice,voiceSlots>& slots,uint32_t& mask,float& dry,float& mallets,float& malletSide,float& fm,
                   float& stereoDelta) {
        // Ascending slot order preserves float summation order within each bus.
        const auto mixSlot=[&](Voice& voice,uint32_t bit) {
            if(voice.sample->fm)fm+=readVoice(voice,stereoDelta);
            else if(voice.sample->mallet || voice.sample->attackFrames>0)mallets+=readVoice(voice,stereoDelta,&malletSide);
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
    std::atomic<float> peak{0};

    Mixer() = default;
    bool enqueue(Command c) {
        c.order=++order;
        if(!commands.push(c)){overflow.fetch_add(1,std::memory_order_relaxed);return false;}return true;
    }
    void render(float* out,int count,int channels=1) {
        if(!out || count<=0 || channels<=0)return;
        Command c;
        for(int i=0;i<64 && commands.pop(c);i++) {
            if(pendingCount==pending.size()){discard(c);overflow.fetch_add(1,std::memory_order_relaxed);continue;}
            size_t at=pendingCount++;
            while(at>0 && (pending[at-1].frame>c.frame || (pending[at-1].frame==c.frame && pending[at-1].order>c.order))){pending[at]=pending[at-1];--at;}
            pending[at]=c;
        }
        // The callback clock keeps running while silent, including the vibraphone motor's phase.
        if((pendingCount==0 || pending[0].frame>=frame+count) && !activeVoices && !activeTails &&
           macroFilter.mode==0 && macroFilter.activeMode==0 && macroFilterRight.activeMode==0) {
            // Match the per-sample release, including the float fixed point near unity.
            const auto recover=[count](float gain,float speed) {
                if(gain==1.f) return gain;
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
            float x=0.f, mallets=0.f, malletSide=0.f, fm=0.f, stereoDelta=0.f;
            mixActive(voices,activeVoices,x,mallets,malletSide,fm,stereoDelta);
            mixActive(tails,activeTails,x,mallets,malletSide,fm,stereoDelta);
            // Reserve space for other engines before the main bus. Link Mid/Side so stereo image stays intact.
            const float malletPeak=std::max(std::abs(mallets-malletSide),std::abs(mallets+malletSide));
            const float wantedMallet=malletPeak>0.46f?0.46f/malletPeak:1.f;
            malletBusGain+=(wantedMallet-malletBusGain)*(wantedMallet<malletBusGain?0.08f:0.0008f);
            mallets*=malletBusGain;
            malletSide*=malletBusGain;
            const float postMalletPeak=std::max(std::abs(mallets-malletSide),std::abs(mallets+malletSide));
            if(postMalletPeak>0.46f) {
                const float knee=(0.46f+0.13f*std::tanh((postMalletPeak-0.46f)/0.13f))/postMalletPeak;
                mallets*=knee;
                malletSide*=knee;
            }
            const float fmAbs=std::abs(fm);
            const float wantedFm=fmAbs>.60f?.60f/fmAbs:1.f;
            fmBusGain+=(wantedFm-fmBusGain)*(wantedFm<fmBusGain?.08f:.0012f);
            fm*=fmBusGain;
            const float postFm=std::abs(fm);
            if(postFm>.60f)fm=std::copysign(.60f+.08f*std::tanh((postFm-.60f)/.08f),fm);
            x+=mallets+fm;
            float right=x+stereoDelta+malletSide;
            x-=malletSide;
            if(!std::isfinite(x))x=0.f;
            if(!std::isfinite(right))right=0.f;
            x=macroFilter.process(x);
            right=macroFilterRight.process(right);
            if(!std::isfinite(x)){x=0.f;macroFilter.svf.z1=0;macroFilter.svf.z2=0;}
            if(!std::isfinite(right)){right=0.f;macroFilterRight.svf.z1=0;macroFilterRight.svf.z2=0;}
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
        clock.store(frame,std::memory_order_release);peak.store(blockPeak,std::memory_order_relaxed);
    }
    // Only after the device callback is stopped; releases reservations without freeing buffers.
    void reset() {
        for(auto& v:voices)retire(v);for(auto& v:tails)retire(v);
        activeVoices=activeTails=0;
        Command c;while(commands.pop(c))discard(c);for(size_t i=0;i<pendingCount;i++)discard(pending[i]);pendingCount=0;
        macroFilter=MacroFilterState{};macroFilterRight=MacroFilterState{};limiterGain=1;malletBusGain=1;fmBusGain=1;
    }
};
}
