#pragma once

#include "../core/DeterministicRng.hpp"
#include "../core/MathUtils.hpp"
#include "../core/ParamSmoother.hpp"
#include "../core/PreallocatedBuffer.hpp"
#include "../core/Types.hpp"
#include "../dsp/additive/AdditiveBank.hpp"
#include "../dsp/electronics/MachineElectronics.hpp"
#include "../dsp/envelopes/Envelopes.hpp"
#include "../dsp/filters/TptFilters.hpp"
#include "../dsp/modal/ModalBank.hpp"
#include "../dsp/noise/NoiseGenerators.hpp"
#include "../dsp/oscillators/Oscillators.hpp"
#include "../dsp/physical/WaveguideAndReverb.hpp"
#include "../dsp/resonators/Resonators.hpp"
#include "../presets/PresetTypes.hpp"
#include <algorithm>
#include <cmath>
#include <cstdint>

namespace vde {

/**
 * Single real-time polyphonic drum voice supporting all 8 hybrid synthesis families:
 *   Kick, Snare, TomConga, CymbalHiHat, Clap, Metallic, Shaker, WoodRim.
 *
 * Zero dynamic allocations, zero mutexes, zero exceptions.
 * All DSP primitives and the dedicated per-machine vintage electronics stage are
 * preallocated inline; optional Modern Mode Reverse playback borrows a preallocated
 * buffer slot from the parent engine's reverse pool.
 */
class DrumVoice final {
public:
    static constexpr size_t kMaxReverseFrames = 96000u; // 1.0 s @ 96 kHz (and 1.0 s @ 44.1/48/88.2 kHz)

    void reset() noexcept {
        active_           = false;
        choking_          = false;
        reverseActive_    = false;
        reverseBuffer_    = nullptr;
        reverseBufferR_   = nullptr;
        reverseLength_    = 0;
        reverseReadPos_   = 0;
        reversePoolIdx_   = -1;
        sampleCounter_    = 0;
        age_              = 0;
        envelopeEstimate_ = 0.0f;
        lastOutL_         = 0.0f;
        lastOutR_         = 0.0f;
        stealResidL_      = 0.0f;
        stealResidR_      = 0.0f;
        modal_.reset();
        coupled_.reset();
        bodyOsc_.reset();
        fmOsc_.reset();
        metallic_.reset();
        transientLpf_.reset();
        clapBodyFilter_.reset();
        cymbalHpf_.reset();
        cymbalHpf2_.reset();
        postMetalHpf_.reset();
        usePostMetalHpf_ = false;
        bodyEq_.reset();
        melEq_.reset();
        spectralTilt_.reset();
        envContour_.reset();
        sideWidthFilter_.reset();
        waveguide_.reset();
        bronzePlate_.reset();
        hatBody_.reset();
        useBronzePlate_   = false;
        useRolandStrikes_ = false;
        whistleMix_       = 0.0f;
        rolandStrikes_.reset();
        strikeVca_.reset();
        whistle_.reset();
        jaw_.reset();
        reverb_.reset();
        electronics_.reset();
        fastMix_         = 0.0f;
        epromGateSample_ = 0u;
    }

    /**
     * Triggers this voice slot with a resolved DrumPreset, EngineMode, ModernParams,
     * velocity, pan, deterministic seed, CPU mode budget, and optional preallocated
     * reverse buffer (non-null only when Modern Mode reverse is requested).
     */
    void trigger(const DrumPreset& preset,
                 EngineMode mode,
                 const ModernParams& modern,
                 float velocity,
                 float panOffset,
                 uint64_t seed,
                 float sampleRate,
                 size_t cpuModeBudget,
                 float prevGlideFreqHz,
                 uint64_t triggerAge,
                 float* reverseBufL = nullptr,
                 float* reverseBufR = nullptr,
                 int reversePoolIdx = -1,
                 float layerGainScale = 1.0f) noexcept {
        // Capture residual sample if stealing an active voice for click-free 1.2 ms crossfade
        if (active_) {
            stealResidL_ = lastOutL_;
            stealResidR_ = lastOutR_;
        } else {
            stealResidL_ = 0.0f;
            stealResidR_ = 0.0f;
        }

        preset_         = preset;
        mode_           = mode;
        modern_         = modern;
        sampleRate_     = clampSampleRate(sampleRate);
        age_            = triggerAge;
        choking_        = false;
        chokeGain_      = 1.0f;
        chokeCoeff_     = 1.0f;
        sampleCounter_  = 0;
        reverseActive_  = false;
        reverseBuffer_  = nullptr;
        reverseBufferR_ = nullptr;
        reverseLength_  = 0;
        reverseReadPos_ = 0;
        reversePoolIdx_ = -1;

        envEstCoeff_     = expDecayCoeff(0.005f, sampleRate_);
        stealCoeff_      = t60Coeff(0.0012f, sampleRate_);
        srNoiseScale_    = std::sqrt(sampleRate_ / 48000.0f);
        srImpulseScale_  = sampleRate_ / 48000.0f;
        maxVoiceSamples_ = static_cast<size_t>(12.0f * sampleRate_);

        rng_.reseed(seed ^ (static_cast<uint64_t>(preset.id) * 0x9E3779B97F4A7C15ULL));
        // The original Roland source restarts at the same address on each hit.
        // Keep DAC jitter independent of the synthesized source texture.
        const bool roland = isRolandMachine(preset.machine);
        const uint64_t sourceSeed = roland && mode == EngineMode::Original && preset.roland.sourceId != 0
            ? static_cast<uint64_t>(preset.roland.sourceId) * 0x9E3779B97F4A7C15ULL : seed;
        noise_.reset(sourceSeed ^ 0x51A2E3F4B5C6D7E8ULL);
        bandNoise_.reset(sourceSeed ^ 0xA1B2C3D4E5F60718ULL);
        collisions_.reset(sourceSeed ^ 0xC0111510ABCD1234ULL);

        const bool isModern = (mode == EngineMode::Modern);
        velRaw_    = clampf(velocity, 0.02f, 1.0f);
        panOffset_ = clampf(panOffset, -1.0f, 1.0f);
        const float velSens = isModern ? clampf(modern.velocitySens, 0.0f, 1.0f) : 0.72f;
        velGain_ = lerpf(1.0f, velRaw_, velSens) * clampf(layerGainScale, 0.0f, 1.5f);

        // Stereo pan & Modern Mode dry width decorrelator (Original Mode stays pure hardware mono)
        const float finalPan = clampf(panOffset_ + (isModern ? modern.pan : 0.0f), -1.0f, 1.0f);
        computePanGains(finalPan, panL_, panR_);
        stereoWidth_ = isModern ? clampf(modern.stereoWidth, 0.0f, 1.0f) : 0.22f;
        sideWidthFilter_.reset();
        sideWidthFilter_.setCutoff(950.0f, sampleRate_);

        // Effective acoustic parameters (Original Mode stays untouched!)
        const float pitchRatio = isModern ? semitonesToRatio(modern.pitchSemitones) : 1.0f;
        targetBaseHz_ = clampf(preset.baseFreqHz * pitchRatio, 18.0f, sampleRate_ * 0.44f);
        const float startHz = (isModern && modern.glideMs > 0.5f && prevGlideFreqHz > 18.0f)
            ? clampf(prevGlideFreqHz, 18.0f, sampleRate_ * 0.44f)
            : targetBaseHz_;
        glideSmoother_.configure(sampleRate_, isModern ? std::max(0.5f, modern.glideMs * 0.35f) : 0.5f, startHz);
        glideSmoother_.setTarget(targetBaseHz_);

        const float decayScale = isModern ? clampf(modern.decayScale, 0.05f, 6.0f) : 1.0f;
        effAttackMs_ = preset.attackMs + (isModern ? clampf(modern.attackMs, 0.0f, 200.0f) : 0.0f);
        const float effDecay   = clampf(preset.decayMs * decayScale, 8.0f, 8000.0f);
        const float effRelease = isModern ? clampf(modern.releaseMs, 2.0f, 2500.0f) : preset.releaseMs;
        const float effSustain = isModern ? clampf(modern.sustainLevel, 0.0f, 0.92f) : 0.0f;

        const float effDamping = clampf(preset.damping + (isModern ? modern.damping * 0.75f : 0.0f), 0.0f, 1.0f);
        modalBalance_    = preset.modalMix    * (isModern ? clampf(modern.modalBalance,    0.0f, 2.0f) : 1.0f);
        harmonicBalance_ = preset.harmonicMix * (isModern ? clampf(modern.harmonicBalance, 0.0f, 2.0f) : 1.0f);
        noiseBalance_    = preset.noiseMix    * (isModern ? clampf(modern.noiseLevel,      0.0f, 2.0f) : 1.0f);
        fmBalance_       = preset.fmMix       * (isModern ? clampf(modern.fmAmount,        0.0f, 2.0f) : 1.0f);
        transientGain_   = preset.transientLevel * (isModern ? dbToLinear(clampf(modern.transientShaper, -1.0f, 1.0f) * 9.0f) : 1.0f);

        // Main ADSR + optional dual-slope fast punch envelope + EPROM end-gate
        const float holdMs = (effSustain > 0.01f) ? clampf(effDecay * 0.55f, 15.0f, 2500.0f) : effDecay;
        ampEnv_.trigger(effAttackMs_, effDecay, effSustain, effRelease, holdMs, sampleRate_);
        fastMix_ = (preset.fastDecayMix > 0.005f && preset.fastDecayMs > 2.0f)
            ? clampf(preset.fastDecayMix, 0.0f, 0.85f)
            : 0.0f;
        if (fastMix_ > 0.0f) {
            fastEnv_.trigger(effAttackMs_, clampf(preset.fastDecayMs * decayScale, 2.0f, 4000.0f), sampleRate_, 1.0f);
        }
        // Roland pad edits keep the source cutoff and let decay stretch or shorten it.
        const bool useEpromGate = !isModern || isRolandMachine(preset.machine);
        epromGateSample_ = (useEpromGate && preset.epromGateMs > 8.0f)
            ? static_cast<size_t>(clampf(preset.epromGateMs * decayScale, 8.0f, 6000.0f) * 0.001f * sampleRate_)
            : 0u;

        const float pitchEnvExtra = isModern ? modern.pitchEnvSemitones : 0.0f;
        pitchEnv_.trigger(preset.pitchFastSt + pitchEnvExtra, preset.pitchFastTauMs,
                          preset.pitchSlowSt, preset.pitchSlowTauMs, sampleRate_);

        transientEnv_.trigger(0.05f, clampf(preset.transientDecayMs, 0.5f, 40.0f), sampleRate_, 1.0f);
        const float effNoiseDecay = clampf(preset.noiseDecayMs * decayScale, 4.0f, std::max(effDecay + effRelease, 60.0f));
        const float noiseAttackMs = (preset.family == VoiceFamily::Shaker || preset.family == VoiceFamily::CymbalHiHat)
            ? effAttackMs_
            : effAttackMs_ * 0.35f;
        noiseEnv_.trigger(noiseAttackMs, effNoiseDecay, sampleRate_, 1.0f);
        fmEnv_.trigger(0.05f, clampf(preset.fmDecayMs * decayScale, 4.0f, 4000.0f), sampleRate_, 1.0f);

        // Reset & configure hybrid synthesis primitives
        bodyOsc_.reset(0.0f);
        fmOsc_.reset(0.0f, 0.17f);
        transientLpf_.reset();
        transientLpf_.setCutoff(clampf(preset.transientCutoffHz * (0.7f + 0.3f * velRaw_), 250.0f, sampleRate_ * 0.44f), sampleRate_);

        // Modal bank (adaptive CPU mode budget).
        // Compensate for downstream multiplication by ampEnv_ (T60 = effDecay) so
        // composite modal*ampEnv T60 matches preset.decayMs while keeping HF mode damping.
        modal_.reset();
        const size_t budget = (cpuModeBudget < 2u) ? 2u : ((cpuModeBudget > 8u) ? 8u : cpuModeBudget);
        useRolandStrikes_ = false;
        whistleMix_ = (preset.family == VoiceFamily::Metallic) ? preset.roland.whistleMix : 0.0f;
        rolandStrikes_.trigger(preset.roland, decayScale, effDecay, sampleRate_, budget);
        useRolandStrikes_ = rolandStrikes_.active();
        if (useRolandStrikes_) {
            // Each mode already has its own measured attack. Apply only the
            // user's additional attack time here, notably for the star chime.
            strikeVca_.trigger(effAttackMs_ - preset.attackMs, effDecay, effSustain,
                               effRelease, holdMs, sampleRate_);
        }
        if (whistleMix_ > 0.0f)
            whistle_.trigger(preset.roland.longWhistle, decayScale, preset.decayMs, preset.attackMs, sampleRate_);
        if (preset.roland.toothDepth > 0.0f)
            jaw_.trigger(decayScale * sampleRate_ * 0.001f);
        const float modalDecaySec = clampf(effDecay * 0.001f * 3.2f, 0.015f, 8.0f);
        modal_.configureAndStrike(preset.modes.data(), preset.modalCount,
                                  targetBaseHz_, modalDecaySec, effDamping,
                                  1.0f, sampleRate_, budget);

        // Coupled head/shell resonators (Kick, Snare, Tom/Conga) — same ampEnv_ compensation
        coupled_.reset();
        if (preset.family == VoiceFamily::Kick ||
            preset.family == VoiceFamily::Snare ||
            preset.family == VoiceFamily::TomConga) {
            const float shellHz = clampf(targetBaseHz_ * preset.shellFreqRatio, 30.0f, sampleRate_ * 0.42f);
            coupled_.configure(targetBaseHz_, modalDecaySec,
                               shellHz, modalDecaySec * preset.shellDecayMult,
                               preset.bodyCoupling, sampleRate_);
            coupled_.strike(0.45f, 0.28f);
        }

        // 3-band dynamic spectral noise (tracks Modern pitch smoothly & respects HF damping)
        const float noisePitch = isModern
            ? clampf(semitonesToRatio(modern.pitchSemitones * 0.55f), 0.35f, 2.8f)
            : 1.0f;
        const float hfDampScale = isModern ? (1.0f - clampf(modern.damping, 0.0f, 1.0f) * 0.55f) : 1.0f;
        bandNoise_.configure(preset.noiseLowHz  * noisePitch, preset.noiseLowQ,  preset.noiseLowGain,
                             preset.noiseMidHz  * noisePitch, preset.noiseMidQ,  preset.noiseMidGain,
                             preset.noiseHighHz * noisePitch, preset.noiseHighQ, preset.noiseHighGain * hfDampScale,
                             sampleRate_, preset.fixedNoiseAirBandwidth);

        // Cymbal / Hi-Hat metallic & additive shimmer banks
        if (preset.family == VoiceFamily::CymbalHiHat) {
            float ratios[8];
            float amps[8];
            const size_t n = std::min(preset.modalCount, size_t{8});
            for (size_t i = 0; i < n; ++i) {
                ratios[i] = preset.modes[i].freqRatio;
                amps[i]   = preset.modes[i].amplitude;
            }
            // MetallicBank & AdditiveBank receive pitchRel = curBaseHz / preset_.baseFreqHz during synthesis.
            const float bankBaseHz = preset.baseFreqHz;
            metallic_.configure(ratios, amps, n, bankBaseHz, preset.metallicPulse);
            metallic_.reset(static_cast<uint32_t>(sourceSeed & 0xFFFFu));

            // Keep additive shimmer below Nyquist when calibrated baseFreqHz sits in 1.8-4.8 kHz
            const float shimmerScale = (targetBaseHz_ > 1200.0f) ? 1.18f : 2.15f;
            dsp::AdditiveBank<8>::PartialSpec addSpecs[8]{};
            for (size_t i = 0; i < n; ++i) {
                addSpecs[i].ratio     = preset.modes[i].freqRatio * shimmerScale;
                addSpecs[i].amplitude = preset.modes[i].amplitude * 0.28f;
                addSpecs[i].decaySec  = clampf(effDecay * 0.001f * 2.4f * preset.modes[i].decayMult, 0.01f, 8.0f);
                addSpecs[i].phaseRad  = preset.modes[i].phaseRad;
            }
            additive_.trigger(addSpecs, n, bankBaseHz, 1.0f, sampleRate_, budget);

            // Dedicated HPF:
            // Hi-Hats use a steep 24 dB/oct (4-pole) Butterworth HPF at 1.8-3.4 kHz.
            // Crash & Ride cymbals use a gentle 12 dB/oct (2-pole) console HPF at 95-220 Hz so natural
            // 120-250 Hz bronze plate warmth & overhead mic body match real hardware EPROM recordings.
            cymbalHpf_.reset();
            cymbalHpf2_.reset();
            const bool isHiHat = (preset.chokeGroup == ChokeGroup::HiHat);
            const float baseHpfHz = isHiHat
                ? clampf(targetBaseHz_ * 0.78f, 1800.0f, 3400.0f)
                : clampf(targetBaseHz_ * 0.08f, 95.0f, 220.0f);
            const float safeHpf = clampf(baseHpfHz, 95.0f, sampleRate_ * 0.40f);
            if (isHiHat) {
                cymbalHpf_.configure(safeHpf, 0.541196f, sampleRate_);
                cymbalHpf2_.configure(safeHpf, 1.306563f, sampleRate_);
                if (preset.hatBodyGain > 0.0f) {
                    hatBody_.reset();
                    hatBody_.configure(preset.hatBodyHz * pitchRatio,
                                       preset.hatBodyDecayMs * decayScale * 0.001f, sampleRate_);
                    hatBody_.strike(preset.hatBodyGain);
                }
            } else {
                cymbalHpf_.configure(safeHpf, 0.70710678f, sampleRate_);
            }

            useBronzePlate_ = (!isHiHat && preset.cymbalPlateMix > 0.01f);
            if (useBronzePlate_) {
                const float plateDampHz = clampf(14500.0f * (1.0f - effDamping * 0.55f), 4200.0f, 16000.0f);
                bronzePlate_.configure(plateDampHz, sampleRate_);
            }
        }

        // Clap multi-pulse flam & palm resonance filter
        if (preset.family == VoiceFamily::Clap) {
            clapEnv_.trigger(preset.clapOffsetsMs.data(), preset.clapGains.data(), preset.clapCount,
                             preset.clapBurstDecayMs, preset.clapTailDecayMs * decayScale, sampleRate_);
            clapBodyFilter_.reset();
            clapBodyFilter_.configure(clampf(targetBaseHz_, 320.0f, 5200.0f), 1.85f, sampleRate_);
        }

        // Stochastic particle collisions (Shaker / Cabasa / Tambourine) + 24 dB/oct pitch-tracked HPF
        if (preset.family == VoiceFamily::Shaker) {
            collisions_.trigger(0.85f + 0.35f * velRaw_,
                                clampf(preset.collisionDecayMs * 2.2f * decayScale, 25.0f, 3600.0f),
                                preset.collisionProb, sampleRate_);
            cymbalHpf_.reset();
            cymbalHpf2_.reset();
            const float shHpf = clampf(targetBaseHz_ * 0.72f, 1600.0f, sampleRate_ * 0.38f);
            cymbalHpf_.configure(shHpf, 0.541196f, sampleRate_);
            cymbalHpf2_.configure(shHpf, 1.306563f, sampleRate_);
        }

        // Physical wood / rim waveguide
        if (preset.family == VoiceFamily::WoodRim) {
            waveguide_.reset();
            waveguide_.configure(targetBaseHz_, preset.waveguideFeedback,
                                 clampf(preset.waveguideDampHz * (1.0f - effDamping * 0.45f), 600.0f, sampleRate_ * 0.42f),
                                 sampleRate_);
        }

        // Procedural 1980s room / gated micro-reverb
        reverb_.reset();
        useReverb_ = (preset.reverbMix > 1.0e-3f);
        if (useReverb_) {
            const float effRevDamp = isModern
                ? clampf(preset.reverbDampHz * (1.0f - clampf(modern.damping, 0.0f, 1.0f) * 0.40f), 800.0f, sampleRate_ * 0.42f)
                : preset.reverbDampHz;
            reverb_.configure(clampf(preset.reverbDecayMs * decayScale, 40.0f, 2400.0f),
                              effRevDamp,
                              (preset.reverbGateMs > 1.0f) ? preset.reverbGateMs * decayScale : 0.0f,
                              sampleRate_);
        }

        // Compact 3-band analog body/mic coloration EQ (zero-cost bypass when all gains == 0 dB)
        bodyEq_.configure(preset.eq1Hz, preset.eq1Q, preset.eq1Db,
                          preset.eq2Hz, preset.eq2Q, preset.eq2Db,
                          preset.eqHighHz, preset.eqHighDb, sampleRate_);

        // 10-band Mel-spaced acoustic body/console coloration, dynamic spectral tilt,
        // and 4-knot piecewise-log amplitude contour (all zero-cost bypass when 0 dB)
        melEq_.configure(preset.melEqDb.data(), sampleRate_);
        spectralTilt_.trigger(preset.tiltHz, preset.tiltStartDb, preset.tiltEndDb,
                              preset.tiltTauMs * decayScale, sampleRate_);
        if (isModern && effSustain > 0.05f) {
            envContour_.reset();
        } else {
            envContour_.trigger(preset.envT0Ms, preset.envDb0,
                                preset.envT1Ms * decayScale, preset.envDb1,
                                preset.envT2Ms * decayScale, preset.envDb2,
                                preset.envT3Ms * decayScale, preset.envDb3,
                                sampleRate_);
        }

        // Optional per-preset post-electronics 12 dB/oct Butterworth HPF (0 = disabled)
        postMetalHpf_.reset();
        usePostMetalHpf_ = (preset.postHpfHz > 20.0f);
        if (usePostMetalHpf_) {
            const float postHpHz = clampf(preset.postHpfHz, 25.0f, std::min(2400.0f, sampleRate_ * 0.40f));
            postMetalHpf_.configure(postHpHz, 0.70710678f, sampleRate_);
        }

        // Dedicated vintage electronics stage (DMX / LM-2 / R-100)
        elecCfg_ = buildElectronicsConfig(preset, mode, modern, velRaw_);
        electronics_.trigger(elecCfg_, sampleRate_, seed);

        active_ = true;
        envelopeEstimate_ = 1.0f;

        // Optional Modern Mode Reverse rendering into preallocated pool buffer (0 heap alloc!)
        if (isModern && modern.reverse && reverseBufL != nullptr && reverseBufR != nullptr) {
            const size_t desiredFrames = static_cast<size_t>(
                clampf((effDecay + effRelease + 80.0f) * 0.001f * sampleRate_,
                       sampleRate_ * 0.06f,
                       std::min(sampleRate_ * 1.0f, static_cast<float>(kMaxReverseFrames))));
            size_t written = 0;
            for (size_t i = 0; i < desiredFrames; ++i) {
                float sL = 0.0f, sR = 0.0f;
                synthesizeOneSample(sL, sR);
                if (!applyChokeGain(sL, sR)) break;
                reverseBufL[i] = sL;
                reverseBufR[i] = sR;
                ++written;
                if (!active_) break;
            }
            // Trim trailing near-silence (-50 dB) so reverse swells tightly without dead-air lag
            while (written > 64u &&
                   std::fabs(reverseBufL[written - 1u]) < 3.0e-3f &&
                   std::fabs(reverseBufR[written - 1u]) < 3.0e-3f) {
                --written;
            }
            reverseBuffer_    = reverseBufL;
            reverseBufferR_   = reverseBufR;
            reverseLength_    = written;
            reverseReadPos_   = written;
            reversePoolIdx_   = reversePoolIdx;
            reverseActive_    = (written > 0u);
            active_           = reverseActive_;
            envelopeEstimate_ = 1.0f;
            // The source cutoff has already been applied to the captured hit.
            choking_         = false;
            chokeGain_       = 1.0f;
            chokeCoeff_      = 1.0f;
        }
    }

    /** Click-free live Modern Mode update while this voice is ringing. */
    void updateLiveModern(const ModernParams& modern) noexcept {
        if (!active_ || mode_ != EngineMode::Modern) return;
        modern_ = modern;
        const float pitchRatio = semitonesToRatio(modern.pitchSemitones);
        targetBaseHz_ = clampf(preset_.baseFreqHz * pitchRatio, 18.0f, sampleRate_ * 0.44f);
        glideSmoother_.setTarget(targetBaseHz_);

        const float finalPan = clampf(panOffset_ + modern.pan, -1.0f, 1.0f);
        computePanGains(finalPan, panL_, panR_);
        stereoWidth_ = clampf(modern.stereoWidth, 0.0f, 1.0f);

        elecCfg_ = buildElectronicsConfig(preset_, mode_, modern_, velRaw_);
        electronics_.updateLiveConfig(elecCfg_);
    }

    /** Smooth hardware-authentic choke (e.g. Closed Hi-Hat cutting Open Hi-Hat in ~8 ms). */
    void choke(float chokeMs = 8.0f) noexcept {
        if (!active_) return;
        choking_    = true;
        chokeCoeff_ = t60Coeff(clampf(chokeMs, 1.5f, 60.0f) * 0.001f, sampleRate_);
    }

    /** Adds one stereo sample frame into outL / outR. Strictly real-time safe. */
    void processAdd(float& outL, float& outR) noexcept {
        if (!active_) return;

        float sL = 0.0f, sR = 0.0f;
        if (reverseActive_) {
            if (reverseReadPos_ == 0u) {
                active_ = false;
                reverseActive_ = false;
                lastOutL_ = lastOutR_ = 0.0f;
                return;
            }
            --reverseReadPos_;
            sL = reverseBuffer_[reverseReadPos_];
            sR = reverseBufferR_[reverseReadPos_];
            // Non-overlapping 2 ms anti-click fades at reverse start and end
            const size_t ramp = std::min(static_cast<size_t>(0.002f * sampleRate_), reverseLength_ / 2u);
            if (ramp > 0u) {
                float fade = 1.0f;
                if (reverseReadPos_ < ramp) {
                    fade = std::min(fade, static_cast<float>(reverseReadPos_) / static_cast<float>(ramp));
                }
                const size_t fromStart = reverseLength_ - 1u - reverseReadPos_;
                if (fromStart < ramp) {
                    fade = std::min(fade, static_cast<float>(fromStart + 1u) / static_cast<float>(ramp));
                }
                sL *= fade;
                sR *= fade;
            }
            envelopeEstimate_ = std::max(std::fabs(sL), std::fabs(sR));
        } else {
            synthesizeOneSample(sL, sR);
        }

        if (!applyChokeGain(sL, sR)) {
            lastOutL_ = lastOutR_ = 0.0f;
            return;
        }

        // Smooth 1.2 ms residual fade-out when this slot stole an active voice
        if (std::fabs(stealResidL_) > 1.0e-5f || std::fabs(stealResidR_) > 1.0e-5f) {
            sL += stealResidL_;
            sR += stealResidR_;
            stealResidL_ = flushDenormal(stealResidL_ * stealCoeff_);
            stealResidR_ = flushDenormal(stealResidR_ * stealCoeff_);
        }

        lastOutL_ = sanitizeFinite(sL);
        lastOutR_ = sanitizeFinite(sR);
        outL += lastOutL_;
        outR += lastOutR_;
    }

    bool       active() const noexcept           { return active_; }
    bool       choking() const noexcept          { return choking_; }
    ChokeGroup chokeGroup() const noexcept       { return preset_.chokeGroup; }
    MachineId  machine() const noexcept         { return preset_.machine; }
    int        presetId() const noexcept         { return preset_.id; }
    uint64_t   age() const noexcept              { return age_; }
    float      energyEstimate() const noexcept   { return envelopeEstimate_; }
    float      baseFreqHz() const noexcept       { return targetBaseHz_; }
    int        reversePoolIndex() const noexcept { return reversePoolIdx_; }

private:
    static dsp::electronics::ElectronicsConfig buildElectronicsConfig(
        const DrumPreset& preset, EngineMode mode, const ModernParams& modern, float velNorm) noexcept {
        dsp::electronics::ElectronicsConfig cfg = preset.electronics;
        const bool isModern = (mode == EngineMode::Modern);
        cfg.modernMode                   = isModern;
        cfg.calibrationBypassElectronics = modern.bypassElectronics;

        // Blend preset's historical accent with trigger velocity
        cfg.accentLevel = clampf(preset.electronics.accentLevel * (0.45f + 0.55f * velNorm), 0.0f, 1.0f);

        if (isModern) {
            cfg.filterResonance  = clampf(cfg.filterResonance + modern.resonance * 0.72f, 0.0f, 0.92f);
            cfg.overrideBitDepth = modern.bitDepth;
            cfg.overrideClockHz  = modern.clockHz;
            cfg.modernSaturation = modern.saturation;
            cfg.softClipAmount   = modern.softClip;
            cfg.hardClipAmount   = modern.hardClip;
        }
        return cfg;
    }

    bool applyChokeGain(float& left, float& right) noexcept {
        if (!choking_) return true;
        left *= chokeGain_;
        right *= chokeGain_;
        chokeGain_ = flushDenormal(chokeGain_ * chokeCoeff_);
        if (chokeGain_ >= 1.0e-4f) return true;
        active_ = false;
        return false;
    }

    void synthesizeOneSample(float& outL, float& outR) noexcept {
        const float baseEnv   = ampEnv_.next();
        const float env       = (fastMix_ > 0.0f) ? lerpf(baseEnv, fastEnv_.next(), fastMix_) : baseEnv;
        const float pitchMult = pitchEnv_.nextMultiplier();
        const float curBaseHz = glideSmoother_.next();
        const float trEnv     = transientEnv_.next();
        const float nEnv      = noiseEnv_.next();
        const float fEnv      = fmEnv_.next();

        // Smooth VCA cutoff at the end of the source clock window.
        if (epromGateSample_ > 0u && !choking_ && sampleCounter_ >= epromGateSample_) {
            choke(7.0f);
        }

        // Procedural micro-impact exciter pulse + filtered transient click (sample-rate invariant 44.1-96 kHz)
        // trGate smoothly fades in during slow attack ramps without double-decaying on release
        float clickImpulse = 0.0f;
        if (sampleCounter_ <= 3u) {
            // Keep the negative lobe one 48 kHz sample after the impact in physical time.
            const float distance = std::fabs(static_cast<float>(sampleCounter_) - srImpulseScale_);
            const float negativeLobe = 0.45f * std::max(0.0f, 1.0f - distance);
            clickImpulse = ((sampleCounter_ == 0u ? 1.0f : 0.0f) - negativeLobe) * srImpulseScale_;
        }
        const float trGate = ampEnv_.inAttack() ? env : 1.0f;
        const float trRaw  = (clickImpulse * 0.7f + noise_.nextWhite() * 0.65f * srNoiseScale_) * trEnv * trGate;
        const float transient = transientLpf_.processLowPass(trRaw) * transientGain_;

        float rawMono = 0.0f;

        switch (preset_.family) {
            case VoiceFamily::Kick: {
                const float instHz    = clampf(curBaseHz * pitchMult, 18.0f, sampleRate_ * 0.44f);
                const float subRaw    = bodyOsc_.nextSine(instHz, sampleRate_) * harmonicBalance_;
                const float subBody   = subRaw + (fastTanh(subRaw * 1.9f) - subRaw) * (0.45f * trEnv);
                const float modalOut  = modal_.process(transient * 0.55f) * modalBalance_ * 0.46f;
                const float shellOut  = coupled_.process(transient * 0.42f, 0.42f) * 0.34f;
                const float atkNoise  = bandNoise_.next(nEnv * 1.1f, nEnv * 1.45f, nEnv * 0.95f) * noiseBalance_ * 2.1f * trGate;
                const float beaterClk = transient * 1.45f + clickImpulse * 0.42f * transientGain_ * trGate;
                rawMono = (subBody + modalOut + shellOut) * env + beaterClk + atkNoise;
                break;
            }
            case VoiceFamily::Snare: {
                const float instHz    = clampf(curBaseHz * pitchMult, 45.0f, sampleRate_ * 0.44f);
                const float headBody  = bodyOsc_.nextSine(instHz, sampleRate_) * harmonicBalance_ * 0.55f;
                const float modalOut  = modal_.process(transient * 0.35f) * modalBalance_ * 0.36f;
                const float shellOut  = coupled_.process(transient * 0.30f, 0.50f) * 0.42f;
                const float wireNoise = bandNoise_.next(nEnv, nEnv, nEnv * 0.85f) * noiseBalance_ * trGate;
                rawMono = (headBody + modalOut + shellOut) * env + wireNoise * 0.85f + transient * 0.55f;
                break;
            }
            case VoiceFamily::TomConga: {
                const float instHz   = clampf(curBaseHz * pitchMult, 35.0f, sampleRate_ * 0.44f);
                const float fund     = bodyOsc_.nextSine(instHz, sampleRate_) * harmonicBalance_ * 0.48f;
                const float modalOut = modal_.process(transient * 0.65f) * modalBalance_ * 0.58f;
                const float shellOut = coupled_.process(transient * 0.45f, 0.52f) * 0.46f;
                const float slap     = bandNoise_.next(nEnv * 1.1f, nEnv * 1.4f, nEnv * 0.85f) * noiseBalance_ * 2.0f * trGate;
                rawMono = (fund + modalOut + shellOut) * env + transient * 1.35f + slap;
                break;
            }
            case VoiceFamily::CymbalHiHat: {
                const float pitchRel = curBaseHz / std::max(20.0f, preset_.baseFreqHz);
                const bool isCymbal  = (preset_.chokeGroup != ChokeGroup::HiHat);
                const float ringMix  = isCymbal ? preset_.cymbalRingMix : 0.0f;
                const float metal    = metallic_.next(pitchRel, preset_.fmIndex * 0.45f * fEnv, sampleRate_, ringMix) * harmonicBalance_ * 0.56f;
                const float shimmer  = additive_.next(pitchRel, sampleRate_) * (isCymbal ? 0.62f : 0.44f);
                const float bellExc  = isCymbal
                    ? (transient * 0.72f + clickImpulse * 0.48f * transientGain_ * trGate)
                    : (transient * 0.22f);
                const float bellMode = modal_.process(bellExc) * modalBalance_ * (isCymbal ? 0.92f : 0.28f);
                const float airEnv   = nEnv * (0.55f + 0.45f * nEnv);
                const float sizzle   = bandNoise_.next(nEnv * 0.50f, nEnv * 1.15f, airEnv * 1.25f) * noiseBalance_ * 0.95f;
                float preHp = (metal + shimmer + bellMode) * 1.35f * env + sizzle + transient * (isCymbal ? 0.85f : 0.55f);
                if (useBronzePlate_) {
                    // Preserve direct stick ping while dispersing bronze plate body & shimmer across 4 all-pass stages
                    const float pMix     = clampf(preset_.cymbalPlateMix, 0.0f, 0.95f);
                    const float direct   = bellMode * (0.65f + 0.70f * fEnv) * env + transient * 0.75f;
                    const float plateIn  = (metal + shimmer + bellMode * 0.52f) * 1.35f * env + sizzle + transient * 0.45f;
                    const float dispersed = bronzePlate_.process(plateIn);
                    preHp = lerpf(preHp, direct * (1.0f - pMix * 0.65f) + dispersed * (0.55f + 0.65f * pMix), pMix);
                }
                const float hp1      = cymbalHpf_.process(preHp, dsp::TptSvf::Mode::HighPass);
                rawMono              = isCymbal ? hp1 : cymbalHpf2_.process(hp1, dsp::TptSvf::Mode::HighPass);
                if (!isCymbal && preset_.hatBodyGain > 0.0f) {
                    rawMono += hatBody_.process(0.0f) * env;
                }
                break;
            }
            case VoiceFamily::Clap: {
                const float cEnv    = clapEnv_.next();
                const float clapRaw = bandNoise_.next(cEnv, cEnv, cEnv * 0.75f) * noiseBalance_;
                const float palmRes = clapBodyFilter_.process(clapRaw, dsp::TptSvf::Mode::BandPass);
                rawMono = (clapRaw * 0.62f + palmRes * 0.68f) * (0.35f + 0.65f * env);
                break;
            }
            case VoiceFamily::Metallic: {
                float instHz = curBaseHz * pitchMult;
                float carrierEnv = env;
                float breath = 0.0f;
                if (whistleMix_ > 0.0f) {
                    float jetHz, jetPressure;
                    whistle_.next(jetHz, jetPressure);
                    instHz *= lerpf(1.0f, jetHz / std::max(20.0f, preset_.baseFreqHz), whistleMix_);
                    // A long Modern sustain can hold the VCA open. Cap its jet
                    // level after VCA compensation, before the vintage DAC.
                    carrierEnv = lerpf(env, std::min(1.0f, jetPressure * env), whistleMix_);
                    breath = bandNoise_.next() * noiseBalance_ * whistleMix_;
                }
                instHz = clampf(instHz, 80.0f, sampleRate_ * 0.44f);
                const float fmRaw    = fmOsc_.next(instHz, preset_.fmRatio, preset_.fmIndex * (0.40f + 0.65f * fEnv),
                                                   preset_.fmFeedback, sampleRate_) * fmBalance_ * 0.60f;
                const float fmSig    = fastTanh(fmRaw * 1.55f) * 0.85f;
                const float modalOut = modal_.process(transient * 0.48f) * modalBalance_ * 0.50f;
                rawMono = whistleMix_ > 0.0f
                    ? (fmSig + breath) * carrierEnv + modalOut * env + transient * 0.95f
                    : (fmSig + modalOut) * env + transient * 0.95f;
                break;
            }
            case VoiceFamily::Shaker: {
                const float grainRaw = collisions_.next();
                const float jingles  = modal_.process(grainRaw * 0.45f + transient * 0.25f) * modalBalance_ * 0.56f;
                // Wash uses noiseEnv_ (exact attack swell & T60) and full mix passes through 24 dB/oct HPF
                const float wash     = bandNoise_.next(nEnv * 0.35f, nEnv * 1.15f, nEnv * 1.15f) * noiseBalance_ * 0.68f;
                const float preHp    = (grainRaw * 0.42f + jingles) * env + wash;
                const float hp1      = cymbalHpf_.process(preHp, dsp::TptSvf::Mode::HighPass);
                rawMono              = cymbalHpf2_.process(hp1, dsp::TptSvf::Mode::HighPass);
                break;
            }
            case VoiceFamily::WoodRim: {
                const float rimHit   = transient * 1.35f + clickImpulse * 0.75f * transientGain_ * trGate;
                const float wgOut    = waveguide_.process(rimHit) * 0.46f;
                const float modalOut = modal_.process(transient * 0.68f) * modalBalance_ * 0.56f;
                const float crack    = bandNoise_.next(nEnv * 1.15f, nEnv * 1.55f, nEnv * 1.35f) * noiseBalance_ * 1.55f * trGate;
                rawMono = fastTanh((wgOut + modalOut) * 1.25f) * env + transient * 1.10f + crack;
                break;
            }
        }

        if (useRolandStrikes_) {
            float pitch = curBaseHz / std::max(20.0f, preset_.baseFreqHz);
            if (preset_.machine == MachineId::TR707 && preset_.family == VoiceFamily::TomConga)
                pitch *= pitchMult;
            rawMono += rolandStrikes_.next(pitch, sampleRate_) * strikeVca_.next() * modalBalance_;
        }
        if (preset_.roland.toothDepth > 0.0f)
            rawMono *= lerpf(1.0f, jaw_.next(), preset_.roland.toothDepth);

        // Compact 3-band body coloration EQ -> Dedicated vintage hardware electronics stage
        const float colored   = bodyEq_.process(rawMono);
        float processed       = electronics_.process(colored * preset_.outputGain, rng_);
        processed             = spectralTilt_.process(processed);
        processed             = melEq_.process(processed);
        if (usePostMetalHpf_) {
            processed = postMetalHpf_.process(processed, dsp::TptSvf::Mode::HighPass);
        }
        processed            *= envContour_.next();

        // Equal-power stereo placement + optional Modern Mode mono-compatible HF stereo width
        float monoL = processed * panL_;
        float monoR = processed * panR_;
        if (mode_ == EngineMode::Modern && stereoWidth_ > 0.01f && preset_.family != VoiceFamily::Kick) {
            const float hpSide = sideWidthFilter_.processHighPass(processed) * stereoWidth_ * 0.28f;
            monoL += hpSide;
            monoR -= hpSide;
        }

        // Optional 1980s room / gated cavern FDN micro-reverb (stereo decorrelated)
        if (useReverb_) {
            float revL = 0.0f, revR = 0.0f;
            reverb_.processStereo(processed, revL, revR);
            const float mid  = 0.5f * (revL + revR);
            const float side = 0.5f * (revL - revR) * stereoWidth_;
            monoL += (mid + side) * preset_.reverbMix;
            monoR += (mid - side) * preset_.reverbMix;
        }

        outL = monoL * velGain_;
        outR = monoR * velGain_;
        ++sampleCounter_;

        // Sample-rate-invariant 5 ms peak/envelope follower
        const float mag = std::max(std::fabs(outL), std::fabs(outR));
        envelopeEstimate_ = flushDenormal(envelopeEstimate_ * envEstCoeff_ + mag * (1.0f - envEstCoeff_));

        // Voice completion detection + hard 12-second safety cap
        const bool envDone = !ampEnv_.active() && !noiseEnv_.active() &&
            (preset_.family != VoiceFamily::Clap || !clapEnv_.active());
        const size_t minSamples = static_cast<size_t>(0.015f * sampleRate_);
        if (sampleCounter_ >= maxVoiceSamples_ ||
            (envDone && sampleCounter_ > minSamples && envelopeEstimate_ < 2.5e-5f)) {
            active_ = false;
        }
    }

    DrumPreset  preset_{};
    EngineMode  mode_ = EngineMode::Original;
    ModernParams modern_{};
    dsp::electronics::ElectronicsConfig elecCfg_{};

    float    sampleRate_       = 48000.0f;
    float    targetBaseHz_     = 60.0f;
    float    velRaw_           = 1.0f;
    float    panOffset_        = 0.0f;
    float    velGain_          = 1.0f;
    float    panL_             = 0.7071f;
    float    panR_             = 0.7071f;
    float    stereoWidth_      = 0.25f;
    float    effAttackMs_      = 0.2f;
    float    modalBalance_     = 1.0f;
    float    harmonicBalance_  = 1.0f;
    float    noiseBalance_     = 1.0f;
    float    fmBalance_        = 1.0f;
    float    transientGain_    = 0.7f;
    float    chokeGain_        = 1.0f;
    float    chokeCoeff_       = 1.0f;
    float    fastMix_          = 0.0f;
    float    envEstCoeff_      = 0.996f;
    float    stealCoeff_       = 0.90f;
    float    srNoiseScale_     = 1.0f;
    float    srImpulseScale_   = 1.0f;
    float    envelopeEstimate_ = 0.0f;
    float    lastOutL_         = 0.0f;
    float    lastOutR_         = 0.0f;
    float    stealResidL_      = 0.0f;
    float    stealResidR_      = 0.0f;
    uint64_t age_              = 0;
    size_t   sampleCounter_    = 0;
    size_t   epromGateSample_  = 0;
    size_t   maxVoiceSamples_  = 576000u;
    bool     active_           = false;
    bool     choking_          = false;
    bool     useReverb_        = false;
    bool     usePostMetalHpf_  = false;
    bool     useBronzePlate_   = false;
    bool     useRolandStrikes_ = false;
    float    whistleMix_ = 0.0f;
    machines::roland::StrikeBank rolandStrikes_{};
    dsp::PercussionAdsrEnv strikeVca_{};
    machines::roland::WhistleGesture whistle_{};
    machines::roland::JawRattle jaw_{};

    // Reverse mode borrows a preallocated buffer from the parent engine's pool (zero heap)
    bool   reverseActive_  = false;
    float* reverseBuffer_  = nullptr;
    float* reverseBufferR_ = nullptr;
    size_t reverseLength_  = 0;
    size_t reverseReadPos_ = 0;
    int    reversePoolIdx_ = -1;

    // Inline preallocated DSP blocks (zero heap allocations)
    DeterministicRng                          rng_{};
    ParamSmoother                             glideSmoother_{};
    dsp::PercussionAdsrEnv                    ampEnv_{};
    dsp::ExpDecayEnv                          fastEnv_{};
    dsp::NonlinearPitchEnv                    pitchEnv_{};
    dsp::ExpDecayEnv                          transientEnv_{};
    dsp::ExpDecayEnv                          noiseEnv_{};
    dsp::ExpDecayEnv                          fmEnv_{};
    dsp::MultiPulseClapEnv                    clapEnv_{};
    dsp::PhaseOscillator                      bodyOsc_{};
    dsp::TwoOpFmOsc                           fmOsc_{};
    dsp::MetallicBank                         metallic_{};
    dsp::AdditiveBank<8>                      additive_{};
    dsp::ModalBank<8>                         modal_{};
    dsp::CoupledResonatorPair                 coupled_{};
    dsp::WhitePinkNoise                       noise_{};
    dsp::DynamicBandNoise                     bandNoise_{};
    dsp::StochasticCollisionGen               collisions_{};
    dsp::OnePoleTpt                           transientLpf_{};
    dsp::OnePoleTpt                           sideWidthFilter_{};
    dsp::TptSvf                               clapBodyFilter_{};
    dsp::TptSvf                               cymbalHpf_{};
    dsp::TptSvf                               cymbalHpf2_{};
    dsp::TptSvf                               postMetalHpf_{};
    dsp::BodyColorEq                          bodyEq_{};
    dsp::MelFormantEq                         melEq_{};
    dsp::DynamicSpectralTilt                  spectralTilt_{};
    dsp::PiecewiseLogContour                  envContour_{};
    dsp::ShortWaveguide                       waveguide_{};
    dsp::BronzePlateDispersion                bronzePlate_{};
    dsp::SecondOrderResonator                 hatBody_{};
    dsp::ProceduralMicroReverb                reverb_{};
    dsp::electronics::VintageElectronicsStage electronics_{};
};

} // namespace vde
