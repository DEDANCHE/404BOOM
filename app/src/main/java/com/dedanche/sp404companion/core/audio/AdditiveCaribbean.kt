package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Provisional spectral voicings; not calibrated against recorded instruments. */
internal object AdditiveCaribbean {
    fun patch(spec: CaribbeanVoicing.Voice, random: Random): AdditiveDrumPatch {
        val drum = spec.kind == 0
        val shaker = spec.kind == 2
        val slap = spec.stroke == 1
        val muted = spec.stroke == 2
        return AdditiveDrumPatch(
            voice = if (drum) DrumVoice.TOM else if (shaker) DrumVoice.SHAKER else DrumVoice.PERC,
            fundamentalHz = spec.hz,
            decayMs = spec.decay,
            spectralMode = if (drum) AdditiveSpectralMode.FORMANT_RESONANT else AdditiveSpectralMode.METALLIC_INHARMONIC,
            partialCount = if (drum) 10 else if (shaker) 20 else 7,
            harmonicStretch = if (drum) .12f else .24f,
            spectralTilt = if (slap || shaker) .82f else if (drum && muted) .25f else .38f,
            highPartialDecayExp = if (muted) 3f else 1.8f,
            formantCenter = 3.2f, formantDepth = if (drum) .65f else .15f,
            pitchSweepSemi = if (spec.stroke == 3) 7f else if (drum) 2f else 0f,
            pitchDecayMs = 28f,
            noiseMix = if (shaker) .85f else if (slap) .32f else .10f,
            noiseDecayMs = if (shaker) spec.decay * .65f else 18f,
            noiseHpHz = if (shaker) 3500f else 900f,
            toneHz = if (shaker) 11000f else if (drum && !slap) 3500f else 7000f,
            drive = .08f, attackMs = if (shaker) 2f else .5f,
            transientPunch = if (slap) .55f else .25f,
            malletHardness = if (slap || !drum) .85f else .35f,
            articulation = if (shaker) { if (muted) VoiceArticulation.BACKWARD else VoiceArticulation.FORWARD } else if (slap) VoiceArticulation.SLAP else if (muted) VoiceArticulation.MUTED else VoiceArticulation.STANDARD,
            seed = random.nextInt(1, Int.MAX_VALUE)
        ).validated()
    }

    fun shatta(p: AdditiveDrumPatch): AdditiveDrumPatch = when (p.voice) {
        DrumVoice.KICK -> p.copy(decayMs = 145f, partialCount = 6, spectralMode = AdditiveSpectralMode.HARMONIC_ORGAN, spectralTilt = .15f, highPartialDecayExp = 3.4f, pitchSweepSemi = 28f, pitchDecayMs = 16f, drive = .32f, transientPunch = .55f)
        DrumVoice.SNARE, DrumVoice.CLAP -> p.copy(decayMs = 72f, noiseDecayMs = 38f, transientPunch = .48f, toneHz = 8500f, drive = .22f)
        else -> p.copy(decayMs = p.decayMs.coerceAtMost(140f), highPartialDecayExp = 2.4f, transientPunch = .35f)
    }
}
