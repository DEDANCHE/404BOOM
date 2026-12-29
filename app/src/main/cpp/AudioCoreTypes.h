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
    static constexpr int fmAttacks=6;
    static constexpr int malletLayers=5, malletRotations=4;
    static constexpr int malletAttacks=malletLayers*malletRotations;
    std::vector<float> attacks;
    size_t attackFrames=0;
    Svf tubeFilter;
    float motorHz=0, motorDepth=0;
    float tubeQ=2.4f;
    double motorCos=1, motorSin=0;
    bool vibraphone=false;
    bool mallet=false;
    float stagePosition=0.f, stageWidth=0.f;
    float stageApCoeff=0.f;
    bool fm=false;
    bool expressive=false;
    Strike strike=Strike::Generic;
    std::array<unsigned,4> rotation{}; // per sample and velocity, audio thread only
    int hat=0; // 1 open, 2 closed, 3 pedal
    std::array<unsigned,3> nextStrike{}; // audio callback only
    unsigned malletCursor=0;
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

}
