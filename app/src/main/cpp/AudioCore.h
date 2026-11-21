#pragma once
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <limits>
#include <vector>

namespace boom {
constexpr double pi = 3.14159265358979323846;
constexpr int rate = 48000;
inline double clamp(double x, double lo, double hi) { return std::clamp(x, lo, hi); }
inline double wrap(double p) { return p - std::floor(p); }
inline double blep(double p, double dt) {
    if (p < dt) { double t = p / dt; return t + t - t * t - 1; }
    if (p > 1 - dt) { double t = (p - 1) / dt; return t * t + t + t + 1; }
    return 0;
}
inline double triangle(double p, double dt) {
    auto blamp=[dt](double t){
        if(t<dt) return std::pow(1-t/dt,3)/3;
        if(t>1-dt) return std::pow(1+(t-1)/dt,3)/3;
        return 0.0;
    };
    double naive=1-4*std::abs(wrap(p+.25)-.5);
    return naive+4*dt*(blamp(wrap(p-.75))-blamp(wrap(p-.25)));
}
inline double morph(double p, double dt, double mix) {
    if(mix<=0)return std::sin(2*pi*p);
    if(mix>=1)return 1-2*p+blep(p,dt);
    const double tri = triangle(p, dt);
    if (mix <= 0.5) return std::sin(2*pi*p) * (1-2*mix) + tri * 2*mix;
    const double saw = 1 - 2*p + blep(p, dt);
    return tri * (2-2*mix) + saw * (2*mix-1);
}

struct Svf {
    double a1=1, a2=0, a3=0, k=1, z1=0, z2=0;
    void set(double hz, double q, double fs) {
        const double g=std::tan(pi*clamp(hz, 15, fs*0.45)/fs);
        k=1/clamp(q, 0.5, 8); a1=1/(1+g*(g+k)); a2=g*a1; a3=g*a2;
    }
    double low(double x) {
        double v3=x-z2, v1=a1*z1+a2*v3, v2=z2+a2*z1+a3*v3;
        z1=2*v1-z1; z2=2*v2-z2; return v2;
    }
    double high(double x) {
        double v3=x-z2, v1=a1*z1+a2*v3, v2=z2+a2*z1+a3*v3;
        z1=2*v1-z1; z2=2*v2-z2; return x-k*v1-v2;
    }
};

struct Ladder {
    std::array<double,4> state{};
    double g=0,k=0;
    void set(double hz,double q) {double t=std::tan(pi*clamp(hz,20,rate*4*.42)/(rate*4));g=t/(1+t);k=clamp((q-.5)/7.5,0,1)*3.8;}
    double process(double x) {
        double s=(1-g)*(g*g*g*state[0]+g*g*state[1]+g*state[2]+state[3]);
        double y=std::tanh((x-k*s)/(1+k*g*g*g*g));
        for(auto& z:state){double v=(y-z)*g;y=v+z;z=clamp(y+v,-8,8);}return y;
    }
};

enum class TextureMode { None = 0, AmapianoLog = 1, DonkBounce = 2, TechnoRumble = 3 };

// Stable field order is mirrored by PolyPatch layout in NativeAudio.kt. Never allocate in tick().
struct PolyPatch {
    std::array<float, 16> p{};
    PolyPatch() {
        p={0.f, -30.f, -30.f, -30.f, 14.f, 0.7f, 4.f, 380.f, 180.f, 2600.f, 1.4f, 24.f, 160.f, 0.25f, 0.15f, 0.35f};
    }
};

class LivePolyPool {
    struct Voice {
        PolyPatch patch;
        Svf filter;
        std::array<double, 4> phaseA{}, phaseB{}, inc{};
        double subPhase=0, subInc=0, env=0, releaseStart=0, age=0, envAge=0, releaseAge=0;
        double dcIn=0, dcOut=0, vel=1.0, lastOut=0;
        int token=-1, control=0;
        uint64_t born=0;
        bool active=false, releasing=false, gate=false;
        static inline const double dcPole = std::exp(-2.0 * pi * 8.0 / rate);

        void on(const PolyPatch& next, int midiNote, float velocity, bool held, int key, uint64_t birthOrder) {
            patch = next;
            vel = clamp(velocity, 0.0f, 1.0f);
            const double det = std::pow(2.0, clamp(patch.p[4], 0.f, 50.f) / 1200.0);
            for (int v = 0; v < 4; v++) {
                const float semis = patch.p[v];
                if (semis < -24.f) {
                    inc[v] = 0.0;
                } else {
                    const double noteHz = 440.0 * std::pow(2.0, (midiNote + semis - 69.0) / 12.0);
                    inc[v] = clamp(noteHz, 15.0, rate * 0.45) / rate;
                    phaseA[v] = 0.13 * v;
                    phaseB[v] = 0.37 * v;
                }
            }
            const double rootHz = 440.0 * std::pow(2.0, (midiNote - 69.0) / 12.0);
            subInc = clamp(rootHz * 0.5, 15.0, rate * 0.45) / rate;
            subPhase = 0;
            (void)det;
            filter = {};
            filter.set(clamp(patch.p[9], 40.f, 18000.f), clamp(patch.p[10], 0.5f, 8.f), rate);
            env = 0; age = 0; envAge = 0; releaseAge = 0; releaseStart = 0;
            dcIn = dcOut = lastOut = 0; control = 0;
            token = key; born = birthOrder; gate = held; releasing = false; active = true;
        }

        void off() {
            if (active && !releasing) {
                releasing = true;
                releaseAge = 0;
                releaseStart = env;
            }
        }

        float tick() {
            if (!active) return 0.f;
            const double dt = 1.0 / rate;
            const double attack = std::max(0.0008, patch.p[6] / 1000.0);
            const double decay = std::max(0.02, patch.p[7] / 1000.0);
            const double release = std::max(0.015, patch.p[8] / 1000.0);
            if (!gate && !releasing && age >= attack + decay * 0.65) off();

            if (releasing) {
                env = releaseStart * std::exp(-releaseAge * 6.907755 / release);
                releaseAge += dt;
                if (releaseAge >= release || env < 1e-4) {
                    active = false;
                    env = 0;
                    return 0.f;
                }
            } else if (envAge < attack) {
                env = 0.5 * (1.0 - std::cos(pi * envAge / attack));
            } else {
                env = 0.35 + 0.65 * std::exp(-(envAge - attack) / (decay * 0.45));
            }

            const double det = std::pow(2.0, clamp(patch.p[4], 0.f, 50.f) / 1200.0);
            const double wMix = clamp(patch.p[5], 0.f, 1.f);
            double sum = 0.0;
            int activeNotes = 0;
            for (int v = 0; v < 4; v++) {
                if (inc[v] <= 0.0) continue;
                activeNotes++;
                const double iA = inc[v] * det;
                const double iB = inc[v] / det;
                phaseA[v] = wrap(phaseA[v] + iA);
                phaseB[v] = wrap(phaseB[v] + iB);
                sum += 0.5 * (morph(phaseA[v], iA, wMix) + morph(phaseB[v], iB, wMix));
            }
            if (activeNotes > 0) sum /= std::sqrt(static_cast<double>(activeNotes));
            subPhase = wrap(subPhase + subInc);
            sum += std::sin(2.0 * pi * subPhase) * clamp(patch.p[13], 0.f, 1.f);

            if ((control++ & 15) == 0) {
                const double fDecay = std::max(0.005, patch.p[12] / 1000.0);
                const double fEnv = std::exp(-age / fDecay);
                const double cut = patch.p[9] * std::pow(2.0, (patch.p[11] * fEnv) / 12.0);
                filter.set(cut, clamp(patch.p[10], 0.5f, 8.f), rate);
            }
            double filtered = filter.low(sum * env);
            const double drv = clamp(patch.p[14], 0.f, 1.f);
            if (drv > 0.01) {
                const double g = 1.0 + drv * 3.0;
                filtered = filtered + drv * (std::tanh(filtered * g) / std::tanh(g) - filtered);
            }
            double dc = filtered - dcIn + dcPole * dcOut;
            dcIn = filtered; dcOut = dc;
            age += dt; envAge += dt;
            const double out = dc * vel * patch.p[15];
            lastOut = out;
            return static_cast<float>(out);
        }
    };

    std::array<Voice, 4> pool{};
    uint64_t birthCounter = 0;

public:
    void on(const PolyPatch& p, int note, float vel, bool held, int token) {
        Voice* slot = nullptr;
        for (auto& v : pool) {
            if (v.active && v.token == token) { slot = &v; break; }
            if (!v.active && !slot) slot = &v;
        }
        if (!slot) {
            slot = &*std::min_element(pool.begin(), pool.end(), [](const Voice& a, const Voice& b) {
                return a.born < b.born;
            });
        }
        slot->on(p, note, vel, held, token, ++birthCounter);
    }

    void off(int token = -1) {
        for (auto& v : pool) {
            if (v.active && (token < 0 || v.token == token)) v.off();
        }
    }

    float tick() {
        float sum = 0.f;
        for (auto& v : pool) {
            if (v.active) sum += v.tick();
        }
        return sum;
    }

    bool anyActive() const {
        for (const auto& v : pool) if (v.active) return true;
        return false;
    }
};

struct MacroFilterState {
    int mode = 0; // 0 = off, 1 = LPF, 2 = HPF
    double targetCutoff = 18000.0;
    double currentCutoff = 18000.0;
    double resonanceQ = 0.707;
    Svf svf;
    int control = 0;

    void set(int m, double cutoff, double q) {
        mode = std::clamp(m, 0, 2);
        targetCutoff = clamp(cutoff, 25.0, rate * 0.45);
        resonanceQ = clamp(q, 0.5, 8.0);
        if (mode == 0) {
            currentCutoff = targetCutoff;
            svf = {};
        } else {
            svf.set(currentCutoff, resonanceQ, rate);
        }
    }

    float process(float x) {
        if (mode == 0) return x;
        currentCutoff += 0.008 * (targetCutoff - currentCutoff);
        if ((control++ & 15) == 0) {
            svf.set(currentCutoff, resonanceQ, rate);
        }
        return static_cast<float>(mode == 1 ? svf.low(x) : svf.high(x));
    }
};

// Stable field order is mirrored by Sub808Patch.liveValues(). Never allocate in tick().
struct BassPatch {
    std::array<float, 40> p{};
    BassPatch() {
        p={4,900,.65f,150,12,25,.2f,2800,0,.15f,0,.5f,.85f,1,0,0,1,0,0,0,0,0,0,0,0,0,0,0,0,65,0,0,-1,0,1,0,0,0,0,1.0f};
    }
};

class Live808 {
    BassPatch patch;
    Svf filter, sideHp, subLp1, subLp2, upperHp1, upperHp2;
    Ladder ladder;
    std::array<Svf,4> aa;
    std::array<float,12000> roomA{};
    std::array<float,17920> roomB{};
    int roomIndexA=0,roomIndexB=0;
    double roomLow=0,texturePhase=0;
    double phase=0, plus=.165, minus=.335, sub=0, targetHz=65.406, glideStart=65.406;
    double hz=65.406, age=0, envAge=0, releaseAge=0, releaseStart=0, env=0;
    double dcIn=0,dcOut=0, grit=0, clickPhase=0, vel=1.0, declick=0.0, lastOut=0.0;
    double detuneRatio=1,driveGain=1,driveNorm=1,driveAutoGain=1,subDrive=1,subNorm=1,logStart=0,logTarget=0;
    int roomLengthA=12000,roomLengthB=17920;
    uint64_t rng=0xA54FF53A5F1D36F1ULL;
    bool releasing=false, gate=false;
    int control=0;
    static constexpr int os=4;
    static inline const double dcPole = std::exp(-2.0 * pi * 3.5 / (rate * os));
    static inline const double roomAlpha = 1.0 - std::exp(-2.0 * pi * 240.0 / rate);
    static inline const double declickStep = std::exp(-1.0 / (rate * 0.0025));
    double random() { rng^=rng<<13; rng^=rng>>7; rng^=rng<<17; return (rng>>11)*(1.0/9007199254740992.0)*2-1; }
    double shape(double x) const {
        const double d=patch.p[6]; if(d<=0) return x;
        double wet=x, g=driveGain;
        switch(static_cast<int>(patch.p[15])) {
            case 0: wet=clamp(x*(1+2*d),-1,1); break;
            case 1: wet=x+d*(std::tanh(x*g)/driveNorm-x); break;
            case 2: wet=x+d*((x>=0?std::tanh(x*g):std::tanh(x*g*.6)/.6)/driveNorm-x); break;
            default: wet=x*(1-d*.7)+std::sin(x*(1+d*6)*pi*.5)*d*.7;
        }
        return wet*driveAutoGain;
    }
public:
    bool active=false;
    int note=36, token=-1;
    void on(const BassPatch& next, int n, float velocity, bool legato, bool held, int key) {
        if(velocity<=0){off(key);return;}
        const bool keep=legato && active && !releasing;
        patch=next; vel=clamp(velocity,0,1);
        targetHz=440*std::pow(2.0,(n-69.0+patch.p[33]/100.0)/12.0);
        if(next.p[32]>=0) glideStart=440*std::pow(2.0,(next.p[32]-69.0+next.p[33]/100.0)/12.0);
        else glideStart=(legato && active)?hz:targetHz;
        detuneRatio=std::pow(2.0,patch.p[25]/1200.0);
        driveGain=1+patch.p[6]*5;driveNorm=std::tanh(driveGain);driveAutoGain=1/std::sqrt(1+.6*patch.p[6]);
        subDrive=1+patch.p[28]*2.2;subNorm=std::tanh(subDrive);
        logStart=std::log(glideStart);logTarget=std::log(targetHz);
        roomLengthA=std::clamp(static_cast<int>(rate*60.0/clamp(patch.p[38],60,200)/4),1,12000);
        roomLengthB=std::clamp(static_cast<int>(roomLengthA*1.493),1,17920);
        if (!keep) {
            declick=active?lastOut:0.0;
            phase=wrap(patch.p[21]/360.0); plus=wrap(phase+.165); minus=wrap(phase+.335); sub=phase*.5;
            texturePhase=0; envAge=0; env=0; filter={}; ladder={}; sideHp={}; subLp1={}; subLp2={}; upperHp1={}; upperHp2={}; aa={}; dcIn=dcOut=grit=clickPhase=0;
        }
        sideHp.set(100,.707,rate*os); subLp1.set(90,.707,rate*os); subLp2.set(90,.707,rate*os);
        upperHp1.set(90,.707,rate*os); upperHp2.set(90,.707,rate*os);
        const double qs[]={.509795579,.601344887,.899976223,2.562915448};
        for(size_t i=0;i<aa.size();i++)aa[i].set(18500,qs[i],rate*os);
        age=0; releasing=false; gate=held; active=true; note=n; token=key; control=0;
    }
    void off(int key=-1) { if(active && (key<0 || key==token) && !releasing) {releasing=true;releaseAge=0;releaseStart=env;} }
    float tick() {
        if(!active) {lastOut=0;declick=0;return 0;}
        double out=0;
        const auto& p=patch.p;
        const double dt=1.0/(rate*os), attack=std::max(.0005,p[0]/1000.0), decay=std::max(.05,p[1]/1000.0);
        const double release=std::max(.01,p[3]/1000.0), sens=clamp(p[11],0,1);
        const int tex=static_cast<int>(p[35]);
        const double normGain=p[39]>0?p[39]:1.0;
        for(int j=0;j<os;j++) {
            if(!gate && !releasing && age>=attack+decay) off();
            if(releasing) {
                env=releaseStart*std::exp(-releaseAge*6.907755/release); releaseAge+=dt;
                if(releaseAge>=release) {active=false;env=0;}
            } else if(envAge<attack) env=.5*(1-std::cos(pi*envAge/attack));
            else env=p[2]+(1-p[2])*std::exp(-(envAge-attack)/(decay*.45));
            const double gs=std::max(.00001,p[14]/1000.0);
            double u=clamp(age/gs,0,1);
            if(static_cast<int>(p[18])==0) u=1-std::exp(-age/(gs*.35));
            else if(static_cast<int>(p[18])==2) u=u*u*(3-2*u);
            double base=gs>.00002?std::exp(logStart+(logTarget-logStart)*u):targetHz;
            double lfo=p[23]!=0?std::sin(2*pi*p[22]*age)*p[23]:0;
            hz=std::max(1.0, base*std::pow(2.0,p[4]*std::exp(-age/std::max(.002,p[5]/1000.0))/12)*std::max(0.05, 1+.04*lfo));
            const double inc=hz/(rate*os), det=detuneRatio;
            phase=wrap(phase+inc); plus=wrap(plus+inc*det); minus=wrap(minus+inc/det); sub=wrap(sub+inc*.5);
            double core=morph(phase,inc,clamp(p[30],0,1));
            double sides=p[25]>0?.24*(morph(plus,inc*det,p[30])+morph(minus,inc/det,p[30])):0;
            sides=sideHp.high(sides);
            double subGuard=clamp((hz-28)/18,0,1), subWave=std::sin(2*pi*sub);
            if(p[28]!=0)subWave=subWave*(1-p[28]*.55)+std::tanh(subWave*subDrive)/subNorm*p[28]*.55;
            double body=core+sides+subWave*p[8]*subGuard+std::sin(4*pi*phase)*p[9]+std::sin(6*pi*phase)*p[10];
            if(p[31]>0) body+=(std::sin(4*pi*phase)*.42+std::sin(6*pi*phase)*.28+std::sin(8*pi*phase)*.22+std::sin(12*pi*phase)*.14)*(.25+.75*std::exp(-envAge/.085));
            body/=std::max(0.05, 1+(p[25]>0?.312:0)+std::max(0.0,p[8]*subGuard*.7)+std::max(0.0,p[9]*.7)+std::max(0.0,p[10]*.7)+(p[31]>0?.65:0));
            grit+=.08*(random()*p[24]*.22-grit);
            double click=0;
            if(age<.004 && p[17]>0) {
                double w=.5*(1+std::cos(pi*age/.004));
                if(static_cast<int>(p[16])==1) click=age<.002?std::sin(2*pi*1800*age)*.5*(1+std::cos(pi*age/.002))*.45:0;
                else if(static_cast<int>(p[16])==2) {clickPhase=wrap(clickPhase+(90+450*std::exp(-age/.0012))/(rate*os));click=std::sin(2*pi*clickPhase)*w*.5;}
                else if(static_cast<int>(p[16])==3) click=(std::sin(2*pi*950*age)+.3*std::sin(2*pi*1900*age))*std::exp(-age/.0012)*w*.45;
            }
            double raw=(body+grit)*env+click*p[17]*.38;
            if((control++&31)==0) {
                double cut=p[7]*(1-sens*(1-vel)*.5)*std::pow(2.0,p[27]*std::exp(-age/std::max(.004,p[29]/1000.0))/12)*(1+.45*lfo);
                if(p[36]>0)ladder.set(cut,p[13]);else filter.set(cut,p[13],rate*os);
            }
            raw*=1+p[37]*vel*.25;
            double filtered=p[36]>0?ladder.process(raw):filter.low(raw);
            texturePhase=wrap(texturePhase+inc*2.756);
            if(tex==static_cast<int>(TextureMode::AmapianoLog))filtered+=(std::sin(2*pi*texturePhase)+.4*std::sin(4*pi*texturePhase))*std::exp(-age/.06)*.14;
            if(tex==static_cast<int>(TextureMode::DonkBounce))filtered+=std::sin(2*pi*phase+2.8*std::sin(4*pi*phase)*std::exp(-age/.035))*std::exp(-age/.075)*.18;
            double driven;
            if(p[34]>0) {double low=subLp2.low(subLp1.low(filtered));double high=upperHp2.high(upperHp1.high(filtered));driven=low+shape(high);}
            else driven=shape(filtered);
            if(p[19]>0) {double levels=p[19]<1.5?2048:128;driven=std::round(driven*levels)/levels;}
            double dc=driven-dcIn+dcPole*dcOut;dcIn=driven;dcOut=dc;
            double punch=1+p[20]*1.5*clamp(1-age/.015,0,1);
            double sustain=1+p[26]*.8*clamp((age-.015)/.02,0,1);
            double sample=dc*p[12]*normGain*(1-sens*(1-vel)*.7)*punch*sustain;
            sample=std::tanh(sample/1.05)*1.05;
            for(auto& f:aa) sample=f.low(sample);
            out=sample; age+=dt;envAge+=dt;
        }
        if(roomIndexA>=roomLengthA)roomIndexA=0;
        if(roomIndexB>=roomLengthB)roomIndexB=0;
        const double wet=.5*(roomA[roomIndexA]+roomB[roomIndexB]);
        roomLow+=roomAlpha*(wet-roomLow);
        const bool rumble=tex==static_cast<int>(TextureMode::TechnoRumble);
        const double send=rumble?out:0;
        roomA[roomIndexA++]=static_cast<float>(send*.35+roomLow*.62);
        roomB[roomIndexB++]=static_cast<float>(send*.27-roomLow*.53);
        const double dry=rumble?out*.85:out;
        declick*=declickStep;
        if(std::abs(declick)<1e-6)declick=0;
        const double rendered=dry+(rumble?roomLow*.5:0.0)+declick;
        lastOut=dry+declick;
        return static_cast<float>(rendered);
    }
};

struct Sample {
    uint64_t id=0;
    std::vector<float> pcm;
    std::atomic<int> refs{0};
    bool retired=false; // control thread only
};
struct GrooveBank {
    std::array<Sample*,16> samples{};
    std::array<int,16> groups{};
    std::array<uint16_t,16> masks{};
    std::array<BassPatch,16> bass{};
    std::array<bool,16> isBass{};
    std::array<int,16> notes{};
    double bpm=120, swing=50;
    bool legato=false;
    std::atomic<bool> finished{false};
};
enum class Kind { Play, Stop, Groove, StopGroove, BassOn, BassOff, PolyOn, PolyOff, MacroFilter };
struct Command {
    Kind kind=Kind::Stop;
    uint64_t frame=0, order=0;
    Sample* sample=nullptr;
    GrooveBank* bank=nullptr;
    int group=0, note=36, token=-1, macroMode=0;
    float gain=1, macroCutoff=18000.f, macroQ=0.707f;
    bool legato=false, held=false;
    BassPatch bass;
    PolyPatch poly;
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
    struct Voice {Sample* sample=nullptr;size_t pos=0;int group=0, fade=0;float gain=1;uint64_t born=0;};
    std::array<Voice,16> voices{};
    std::array<Voice,16> tails{};
    std::array<Command,256> pending{};
    size_t pendingCount=0;
    SpscQueue<Command,256> commands;
    std::atomic<uint64_t> requestedGrooveStop{0};
    uint64_t appliedGrooveStop=0;
    static constexpr int releaseSlots=513; // -1 (all notes), then app tokens 0..511
    std::array<std::atomic<uint64_t>,releaseSlots> bassRelease{}, polyRelease{};
    std::atomic<uint64_t> releaseOrder{0};
    uint64_t processedReleaseOrder=0;
    uint64_t releaseFor(const std::array<std::atomic<uint64_t>,releaseSlots>& releases,int token) {
        const auto all=releases[0].load(std::memory_order_acquire);
        if(token<0 || token>=releaseSlots-1)return all;
        return std::max(all,releases[token+1].load(std::memory_order_acquire));
    }
    void applyReleases() {
        const auto cutoff=releaseOrder.load(std::memory_order_acquire);
        if(cutoff==processedReleaseOrder)return;
        for(int i=0;i<releaseSlots;i++) {
            const auto bassOrder=bassRelease[i].load(std::memory_order_acquire);
            const auto polyOrder=polyRelease[i].load(std::memory_order_acquire);
            if(bassOrder>processedReleaseOrder && bassOrder<=cutoff)bass.off(i-1);
            if(polyOrder>processedReleaseOrder && polyOrder<=cutoff)polyPool.off(i-1);
        }
        processedReleaseOrder=cutoff;
    }
    GrooveBank* groove=nullptr;
    GrooveBank* nextGroove=nullptr;
    double nextStep=0;
    int step=0;
    uint64_t frame=0, order=0;
    Live808 bass;
    LivePolyPool polyPool;
    MacroFilterState macroFilter;
    float limiterGain=1;
    static constexpr int fadeLength=240;
    void retire(Voice& v) {if(v.sample)v.sample->refs.fetch_sub(1,std::memory_order_release);v={};}
    void discard(Command& c) {
        if(c.sample)c.sample->refs.fetch_sub(1,std::memory_order_release);
        if(c.bank)c.bank->finished.store(true,std::memory_order_release);
    }
    bool start(Sample* s,int group,float gain) {
        if(!s || s->pcm.empty()) {if(s)s->refs.fetch_sub(1,std::memory_order_release);return false;}
        if(group>0) for(auto& v:voices)if(v.sample && v.group==group && v.fade==0)v.fade=fadeLength;
        Voice* chosen=nullptr;
        for(auto& v:voices)if(!v.sample){chosen=&v;break;}
        if(!chosen) {
            chosen=&*std::min_element(voices.begin(),voices.end(),[](const Voice& a,const Voice& b){
                if((a.fade>0)!=(b.fade>0)) return a.fade>0;
                const float remA = 1.0f - static_cast<float>(std::min(a.pos, a.sample->pcm.size())) / static_cast<float>(std::max<size_t>(1, a.sample->pcm.size()));
                const float remB = 1.0f - static_cast<float>(std::min(b.pos, b.sample->pcm.size())) / static_cast<float>(std::max<size_t>(1, b.sample->pcm.size()));
                const float av = a.gain * remA;
                const float bv = b.gain * remB;
                return av==bv?a.born<b.born:av<bv;
            });
            Voice* tail=nullptr;for(auto& t:tails)if(!t.sample){tail=&t;break;}
            if(!tail) { // Under extreme overload, skip the new event instead of cutting a retiring waveform.
                s->refs.fetch_sub(1,std::memory_order_release);overflow.fetch_add(1,std::memory_order_relaxed);return false;
            }
            *tail=*chosen;tail->fade=tail->fade>0?tail->fade:fadeLength;*chosen={};
        }
        *chosen={s,0,group,0,gain,frame};
        return true;
    }
    void stopGroove() {
        if(groove)groove->finished.store(true,std::memory_order_release);
        if(nextGroove)nextGroove->finished.store(true,std::memory_order_release);
        groove=nextGroove=nullptr;currentStep.store(-1,std::memory_order_relaxed);

    }
    void apply(Command& c) {
        switch(c.kind) {
            case Kind::Play:start(c.sample,c.group,c.gain);break;
            case Kind::BassOn:
                if(c.order>releaseFor(bassRelease,c.token))bass.on(c.bass,c.note,c.gain,c.legato,c.held,c.token);
                break;
            case Kind::BassOff:bass.off(c.token);break;
            case Kind::PolyOn:
                if(c.order>releaseFor(polyRelease,c.token))polyPool.on(c.poly,c.note,c.gain,c.held,c.token);
                break;
            case Kind::PolyOff:polyPool.off(c.token);break;
            case Kind::MacroFilter:macroFilter.set(c.macroMode,c.macroCutoff,c.macroQ);break;
            case Kind::Stop:
                for(auto& v:voices)if(v.sample)v.fade=v.fade>0?std::min(v.fade,fadeLength):fadeLength;
                bass.off();polyPool.off();break;
            case Kind::StopGroove:stopGroove();bass.off();polyPool.off();break;
            case Kind::Groove:
                if(c.order<=appliedGrooveStop){discard(c);break;}
                if(!groove){groove=c.bank;nextStep=static_cast<double>(frame);step=0;}
                else {if(nextGroove)nextGroove->finished.store(true,std::memory_order_release);nextGroove=c.bank;}
                break;
        }
    }
    float readVoice(Voice& v) {
        if(!v.sample)return 0;
        if(v.pos>=v.sample->pcm.size()){retire(v);return 0;}
        float x=v.sample->pcm[v.pos++]*v.gain;
        if(v.fade>0) {x*=static_cast<float>(v.fade)/fadeLength;if(--v.fade==0){retire(v);return x;}}
        if(v.pos>=v.sample->pcm.size())retire(v);
        return x;
    }
public:
    std::atomic<uint64_t> clock{0}, overflow{0};
    std::atomic<int> currentStep{-1};
    struct GrooveEvent {uint64_t frame=0;uint32_t step=0,mask=0,bpm=0;};
    SpscQueue<GrooveEvent,128> grooveEvents;
    std::atomic<uint64_t> grooveEventDrops{0};
    std::atomic<float> peak{0};
    bool enqueue(Command c) {
        c.order=++order;
        if((c.kind==Kind::BassOff || c.kind==Kind::PolyOff) && c.token>=-1 && c.token<releaseSlots-1) {
            auto& releases=c.kind==Kind::BassOff?bassRelease:polyRelease;
            releases[c.token+1].store(c.order,std::memory_order_release);
            releaseOrder.store(c.order,std::memory_order_release);
            return true;
        }
        if(c.kind==Kind::StopGroove) {
            requestedGrooveStop.store(c.order,std::memory_order_release);
            return true;
        }
        if(!commands.push(c)){overflow.fetch_add(1,std::memory_order_relaxed);return false;}return true;
    }
    void render(float* out,int count,int channels=1) {
        Command c;
        for(int i=0;i<64 && commands.pop(c);i++) {
            if(pendingCount==pending.size()){discard(c);overflow.fetch_add(1,std::memory_order_relaxed);continue;}
            size_t at=pendingCount++;
            while(at>0 && (pending[at-1].frame>c.frame || (pending[at-1].frame==c.frame && pending[at-1].order>c.order))){pending[at]=pending[at-1];--at;}
            pending[at]=c;
        }
        const auto stopOrder=requestedGrooveStop.load(std::memory_order_acquire);
        if(stopOrder!=appliedGrooveStop) {
            appliedGrooveStop=stopOrder;
            stopGroove();
            bass.off();
            polyPool.off();
        }
        applyReleases();
        float blockPeak=0;
        size_t pendingHead=0;
        for(int i=0;i<count;i++,frame++) {
            while(pendingHead<pendingCount && pending[pendingHead].frame<=frame) {
                apply(pending[pendingHead++]);
            }
            if(groove && frame>=static_cast<uint64_t>(std::llround(nextStep))) {
                if(nextGroove){groove->finished.store(true,std::memory_order_release);groove=nextGroove;nextGroove=nullptr;}
                const uint16_t mask=groove->masks[step];
                uint16_t triggered=0;
                // One articulation wins per choke family on a simultaneous step.
                for(int pad=0;pad<16;pad++)if(mask&(1u<<pad)) {
                    int group=groove->groups[pad];bool superseded=false;
                    if(group>0)for(int other=pad+1;other<16;other++)if((mask&(1u<<other))&&groove->groups[other]==group)superseded=true;
                    if(superseded)continue;
                    if(groove->isBass[pad]) {
                        bass.on(groove->bass[pad],groove->notes[pad],1,groove->legato,false,pad);
                        triggered|=static_cast<uint16_t>(1u<<pad);
                    } else if(auto* sample=groove->samples[pad]) {
                        sample->refs.fetch_add(1,std::memory_order_relaxed);
                        if(start(sample,group,1))triggered|=static_cast<uint16_t>(1u<<pad);
                    }
                }
                currentStep.store(step,std::memory_order_relaxed);
                const GrooveEvent event{frame,static_cast<uint32_t>(step),triggered,
                    static_cast<uint32_t>(std::lround(clamp(groove->bpm,60,200)))};
                if(!grooveEvents.push(event))grooveEventDrops.fetch_add(1,std::memory_order_relaxed);
                double offset=(clamp(groove->swing,50,68)-50)/100;
                nextStep+=rate*60.0/(clamp(groove->bpm,60,200)*4)*(1+(step%2==0?offset:-offset));step=(step+1)&15;
            }
            float x=bass.tick()+polyPool.tick();for(auto& v:voices)x+=readVoice(v);for(auto& v:tails)x+=readVoice(v);
            x=macroFilter.process(x);
            // Gain-only emergency limiter: no universal attack fade or per-sample waveshaper.
            float wanted=std::abs(x)>.95f?.95f/std::abs(x):1;
            limiterGain=wanted<limiterGain?wanted:limiterGain+(1-limiterGain)*.0002f;
            x*=limiterGain;blockPeak=std::max(blockPeak,std::abs(x));
            for(int ch=0;ch<channels;ch++)out[i*channels+ch]=x;
        }
        if(pendingHead>0) {
            for(size_t k=pendingHead;k<pendingCount;k++) pending[k-pendingHead]=pending[k];
            pendingCount-=pendingHead;
        }
        clock.store(frame,std::memory_order_release);peak.store(blockPeak,std::memory_order_relaxed);
    }
    // Only after the device callback is stopped; releases reservations without freeing buffers.
    void reset() {
        stopGroove();GrooveEvent event;while(grooveEvents.pop(event)){}
        for(auto& v:voices)retire(v);for(auto& v:tails)retire(v);
        Command c;while(commands.pop(c))discard(c);for(size_t i=0;i<pendingCount;i++)discard(pending[i]);pendingCount=0;
        bass=Live808{};polyPool=LivePolyPool{};macroFilter=MacroFilterState{};limiterGain=1;
    }
};
}
