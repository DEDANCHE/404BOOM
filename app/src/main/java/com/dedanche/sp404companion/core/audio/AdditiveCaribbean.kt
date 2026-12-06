package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Provisional spectral voicings; not calibrated against recorded instruments. */
internal object AdditiveCaribbean {
    fun patch(spec: CaribbeanVoicing.Voice, random: Random, rootNote: Int = 36): AdditiveDrumPatch {
        val drum = spec.kind == 0
        val shaker = spec.kind == 2
        val slap = spec.stroke == 1
        val muted = spec.stroke == 2
        val decay = CaribbeanVoicing.jitter(spec.decay, 0.22, random)
        val rootMult = if (drum) CaribbeanVoicing.rootMultiplier(rootNote) else 1f
        return AdditiveDrumPatch(
            voice = if (drum) DrumVoice.TOM else if (shaker) DrumVoice.SHAKER else DrumVoice.PERC,
            fundamentalHz = CaribbeanVoicing.semiJitter(spec.hz * rootMult, 1.3, random),
            decayMs = decay,
            spectralMode = if (drum) AdditiveSpectralMode.FORMANT_RESONANT else AdditiveSpectralMode.METALLIC_INHARMONIC,
            partialCount = if (drum) random.nextInt(8, 13) else if (shaker) random.nextInt(16, 25) else random.nextInt(6, 10),
            harmonicStretch = if (drum) CaribbeanVoicing.range(0.06, 0.20, random) else CaribbeanVoicing.range(0.16, 0.34, random),
            spectralTilt = if (slap || shaker) CaribbeanVoicing.range(0.68, 0.94, random)
                else if (drum && muted) CaribbeanVoicing.range(0.16, 0.36, random)
                else CaribbeanVoicing.range(0.28, 0.52, random),
            highPartialDecayExp = if (muted) CaribbeanVoicing.range(2.4, 3.6, random) else CaribbeanVoicing.range(1.4, 2.3, random),
            formantCenter = CaribbeanVoicing.range(2.4, 4.2, random),
            formantDepth = if (drum) CaribbeanVoicing.range(0.48, 0.80, random) else CaribbeanVoicing.range(0.08, 0.28, random),
            pitchSweepSemi = if (spec.stroke == 3) CaribbeanVoicing.range(5.0, 9.5, random)
                else if (drum) CaribbeanVoicing.range(1.0, 3.8, random)
                else CaribbeanVoicing.range(0.0, 1.2, random),
            pitchDecayMs = CaribbeanVoicing.jitter(28f, 0.25, random),
            noiseMix = if (shaker) CaribbeanVoicing.range(0.74, 0.94, random)
                else if (slap) CaribbeanVoicing.range(0.22, 0.44, random)
                else CaribbeanVoicing.range(0.05, 0.18, random),
            noiseDecayMs = if (shaker) decay * CaribbeanVoicing.range(0.55, 0.78, random) else CaribbeanVoicing.range(12.0, 26.0, random),
            noiseHpHz = if (shaker) CaribbeanVoicing.range(2800.0, 4600.0, random) else CaribbeanVoicing.range(700.0, 1300.0, random),
            toneHz = if (shaker) CaribbeanVoicing.range(9000.0, 13000.0, random)
                else if (drum && !slap) CaribbeanVoicing.range(2600.0, 4600.0, random)
                else CaribbeanVoicing.range(5400.0, 8800.0, random),
            drive = CaribbeanVoicing.range(0.04, 0.20, random),
            attackMs = if (shaker) CaribbeanVoicing.range(1.2, 3.2, random) else CaribbeanVoicing.range(0.2, 0.9, random),
            transientPunch = if (slap) CaribbeanVoicing.range(0.42, 0.70, random) else CaribbeanVoicing.range(0.16, 0.38, random),
            malletHardness = if (slap || !drum) CaribbeanVoicing.range(0.72, 0.96, random) else CaribbeanVoicing.range(0.24, 0.52, random),
            articulation = if (shaker) { if (muted) VoiceArticulation.BACKWARD else VoiceArticulation.FORWARD } else if (slap) VoiceArticulation.SLAP else if (muted) VoiceArticulation.MUTED else VoiceArticulation.STANDARD,
            seed = random.nextInt(1, Int.MAX_VALUE)
        ).validated()
    }

    fun shatta(
        p: AdditiveDrumPatch,
        random: Random = Random(p.seed),
        rootNote: Int = 36,
        highPunch: Boolean = false
    ): AdditiveDrumPatch = when (p.voice) {
        DrumVoice.KICK -> p.copy(
            fundamentalHz = CaribbeanVoicing.shattaKickHz(rootNote, highPunch, random),
            decayMs = CaribbeanVoicing.range(115.0, 185.0, random),
            partialCount = random.nextInt(5, 9),
            spectralMode = AdditiveSpectralMode.HARMONIC_ORGAN,
            spectralTilt = CaribbeanVoicing.range(0.10, 0.26, random),
            highPartialDecayExp = CaribbeanVoicing.range(2.8, 4.0, random),
            pitchSweepSemi = CaribbeanVoicing.range(22.0, 34.0, random),
            pitchDecayMs = CaribbeanVoicing.range(12.0, 22.0, random),
            drive = CaribbeanVoicing.range(0.22, 0.44, random),
            transientPunch = CaribbeanVoicing.range(0.44, 0.70, random)
        )
        DrumVoice.SNARE, DrumVoice.CLAP -> p.copy(
            decayMs = CaribbeanVoicing.range(56.0, 96.0, random),
            noiseDecayMs = CaribbeanVoicing.range(28.0, 52.0, random),
            transientPunch = CaribbeanVoicing.range(0.36, 0.62, random),
            toneHz = CaribbeanVoicing.range(6800.0, 10400.0, random),
            drive = CaribbeanVoicing.range(0.14, 0.34, random)
        )
        else -> p.copy(
            decayMs = (p.decayMs * CaribbeanVoicing.range(0.75, 1.05, random)).coerceAtMost(155f),
            noiseDecayMs = p.noiseDecayMs.coerceAtMost(140f),
            highPartialDecayExp = CaribbeanVoicing.range(2.0, 3.0, random),
            transientPunch = CaribbeanVoicing.range(0.26, 0.50, random)
        )
    }
}
