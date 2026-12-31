package com.dedanche.sp404companion.core.audio

import kotlin.math.*

enum class VoiceArticulation(val label: String) {
    STANDARD("Standard"), PEDAL("Pedal chick"), SIDESTICK("Sidestick"), MUTED("Muted"),
    SLAP("Slap"), RIDE("Ride bell"), FORWARD("Forward stroke"), BACKWARD("Backward stroke")
}

fun DrumVoice.articulations(): List<VoiceArticulation> = when (this) {
    DrumVoice.CLOSED_HAT -> listOf(VoiceArticulation.STANDARD, VoiceArticulation.PEDAL)
    DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> listOf(VoiceArticulation.STANDARD, VoiceArticulation.RIDE)
    DrumVoice.RIMSHOT -> listOf(VoiceArticulation.STANDARD, VoiceArticulation.SIDESTICK)
    DrumVoice.SHAKER -> listOf(VoiceArticulation.STANDARD, VoiceArticulation.FORWARD, VoiceArticulation.BACKWARD)
    DrumVoice.SNARE, DrumVoice.TOM, DrumVoice.PERC -> listOf(VoiceArticulation.STANDARD, VoiceArticulation.MUTED, VoiceArticulation.SLAP)
    else -> listOf(VoiceArticulation.STANDARD, VoiceArticulation.MUTED)
}

val KitPad.voice: DrumVoice? get() = drumPatch?.voice ?: fmPatch?.voice ?: modalPatch?.voice ?: hybridPatch?.voice ?: chipPatch?.voice ?: additivePatch?.voice ?: vintageDrumPatch?.let { VintageDrumSynth.drumVoice(it.presetId) }
val KitPad.articulation: VoiceArticulation get() = drumPatch?.articulation ?: fmPatch?.articulation ?: modalPatch?.articulation ?: chipPatch?.articulation ?: additivePatch?.articulation ?: VoiceArticulation.STANDARD

/** Seeded collision excitation and distinct physical gestures shared by the drum renderers. */
class VoiceRefinement(
    private val voice: DrumVoice,
    private val articulation: VoiceArticulation,
    seed: Int,
    sampleRate: Int,
    private val decay: Double,
    nominalPitch: Double = 440.0,
    spreadRide: Boolean = SynthesisRenderProfile.current.expressive
) {
    private val rng = FastAudioRng(seed.toLong() xor 0x243F6A8885A308D3L)
    private val gesture = if (sampleRate >= 96000 && sampleRate % 96000 == 0 &&
        (articulation == VoiceArticulation.PEDAL || articulation == VoiceArticulation.SLAP))
        ExcitationNoise.forRender(seed.toLong() xor 0x47455354L, sampleRate) else null
    private val ride = if (SynthesisRenderProfile.current.dynamicExcitation && articulation == VoiceArticulation.RIDE)
        RideBell(seed, sampleRate, nominalPitch, decay, spreadRide) else null
    private val needsNoise = voice == DrumVoice.SHAKER || articulation == VoiceArticulation.PEDAL ||
        articulation == VoiceArticulation.SLAP || articulation == VoiceArticulation.FORWARD ||
        articulation == VoiceArticulation.BACKWARD
    private val pedalDelay = if (SynthesisRenderProfile.current.expressive)
        .0048 + .0024 * ((seed ushr 8) and 255) / 255.0 else .006
    private val collisionProbability = 220.0 / sampleRate
    private val grainTau = (decay * .65).coerceAtLeast(.018)
    private val strokeTau = (decay * if (articulation == VoiceArticulation.FORWARD) .16 else .48).coerceAtLeast(.006)
    private val tailTau = (decay * .55).coerceAtLeast(.015)
    private val collisionStep = exp(-1.0 / (sampleRate * .0018))
    private var collision = 0.0
    private var low = 0.0
    private var brightLp = 0.0
    private val sampleRateInv = 1.0 / sampleRate.coerceAtLeast(1)
    private var sidestickPhase1 = 0.0
    private var sidestickPhase2 = 0.0
    private val noiseAlpha = 1.0 - exp(-2.0 * PI * 2500 / sampleRate)
    private val brightLpAlpha = 1.0 - exp(-2.0 * PI * 9500 / sampleRate)
    private val noiseScale = kotlin.math.sqrt(sampleRate / 48000.0)
    fun process(input: Double, t: Double, pitch: Double): Double {
        if (articulation == VoiceArticulation.STANDARD && voice != DrumVoice.SHAKER) return input
        if (ride != null) return input * .86 + ride.next() * .092
        // The gesture filters were voiced against 48 kHz white noise.
        if (needsNoise) {
            val noise = if (gesture != null) gesture.next() * sqrt(2.0) else rng.nextSignedDouble() * noiseScale
            low += noiseAlpha * (noise - low)
            brightLp += brightLpAlpha * ((noise - low) - brightLp)
        }
        val bright = brightLp
        var signal = input
        if (voice == DrumVoice.SHAKER) {
            val grainGate = if (t >= 9.211 * grainTau) 0.0 else exp(-t / grainTau)
            if (grainGate > 1e-4 && rng.nextUnitDouble() < collisionProbability * (0.25 + 0.75 * grainGate)) {
                collision += rng.nextDouble(.3, 1.0) * grainGate
            }
            collision = (collision * collisionStep).coerceAtMost(2.0)
            signal *= .72 + .38 * collision
        }
        return when (articulation) {
            VoiceArticulation.STANDARD -> signal
            VoiceArticulation.MUTED -> signal * exp(-t / (decay * .32).coerceAtLeast(.012))
            VoiceArticulation.SLAP -> signal * (.65 + .35 * exp(-t / .025)) + bright * exp(-t / .0025) * .12
            VoiceArticulation.PEDAL -> {
                val bounce = if (t >= pedalDelay) {
                    val dt = t - pedalDelay
                    val ramp = (dt / .0006).coerceIn(0.0, 1.0)
                    .45 * ramp * exp(-dt / .004)
                } else 0.0
                val contact = exp(-t / .003) + bounce
                signal * exp(-t / .022) + (bright * .10 + sin(2 * PI * 950 * t) * .10) * contact
            }
            VoiceArticulation.SIDESTICK -> {
                val safePitch = if (pitch.isFinite() && pitch > 0.0) pitch else 220.0
                sidestickPhase1 = (sidestickPhase1 + safePitch * 1.84 * sampleRateInv).let { it - floor(it) }
                sidestickPhase2 = (sidestickPhase2 + safePitch * 3.85 * sampleRateInv).let { it - floor(it) }
                signal * .45 * exp(-t / .032) +
                    (sin(2 * PI * sidestickPhase1) * .22 + sin(2 * PI * sidestickPhase2) * .12) * exp(-t / .018)
            }
            VoiceArticulation.RIDE -> {
                val bellTau = (decay * 0.55).coerceIn(0.10, 0.28)
                val bellEnv = if (t < bellTau * 7.0) exp(-t / bellTau) * 0.09 else 0.0
                signal * .82 + (sin(2 * PI * 3100 * t) + .42 * sin(2 * PI * 4813 * t)) * bellEnv
            }
            VoiceArticulation.FORWARD, VoiceArticulation.BACKWARD -> {
                val u = t / strokeTau
                val stroke = if (u > 0.0) u.pow(0.85) * exp(0.85 * (1.0 - u)) else 0.0
                val tailGate = exp(-t / tailTau)
                val strokeEnv = 0.35 * tailGate + 0.65 * stroke
                (signal * .82 + bright * collision.coerceAtMost(1.0) * .16 * tailGate) * strokeEnv
            }
        }
    }
}

/**
 * Four TPT one-poles with TB-303/Moog passband resonance compensation, AC-coupled feedback,
 * and mid-ladder saturation. Strictly passive feedback with zero DC offset.
 */
class LadderFilter(private val sampleRate: Int) {
    private val states = DoubleArray(4)
    private var g = 0.0
    private var feedback = 0.0
    private var fbHp = 0.0
    private val fbHpAlpha = 1.0 - exp(-2.0 * PI * 28.0 / sampleRate)
    fun set(cutoff: Double, q: Double) {
        val safeCutoff = if (cutoff.isFinite()) cutoff.coerceIn(20.0, sampleRate * .42) else 1000.0
        val safeQ = if (q.isFinite()) q else 0.707
        val t = tan(PI * safeCutoff / sampleRate)
        g = t / (1.0 + t)
        feedback = ((safeQ - .5) / 7.5).coerceIn(0.0, 1.0) * 3.8
    }
    fun process(input: Double): Double {
        val safeIn = if (input.isFinite()) input else 0.0
        val s = (1.0 - g) * (g * g * g * states[0] + g * g * states[1] + g * states[2] + states[3])
        fbHp += fbHpAlpha * (s - fbHp)
        val sAc = s - fbHp * 0.45
        // Passband resonance compensation preserves chest-rattling low end at high Acid 303 Q
        val compInput = safeIn * (1.0 + 0.34 * feedback)
        var value = tanh((compInput - feedback * sAc) / (1.0 + feedback * g * g * g * g))
        for (i in states.indices) {
            val v = (value - states[i]) * g
            value = v + states[i]
            states[i] = (value + v).coerceIn(-8.0, 8.0)
            if (i == 1 && feedback > 1.1) {
                value = tanh(value * 1.12) / 1.12
            }
        }
        return if (value.isFinite()) value else 0.0
    }
}

class BassTexture(private val genre: Sub808Genre?, private val rate: Int, bpm: Float) {
    val isRumble = genre == Sub808Genre.TECHNO_RUMBLE
    private val delayA = DoubleArray(if (!isRumble) 1 else (rate * 60.0 / (if (bpm.isFinite()) bpm.coerceIn(60f, 200f) else 128f) / 4).toInt().coerceAtLeast(1))
    private val delayB = DoubleArray((delayA.size * 1.493).toInt().coerceAtLeast(1))
    private val apBuf = DoubleArray(if (!isRumble) 1 else (rate * 0.0113).toInt().coerceAtLeast(16))
    val maximumDelaySeconds = if (isRumble) (delayB.size + apBuf.size).toDouble() / rate else 0.0
    // The sum of feedback magnitudes is bounded by .575 per longest-delay return.
    val tailSeconds = if (isRumble) maximumDelaySeconds * ceil(ln(.0001) / ln(.575)) else 0.0
    private var phase1 = 0.0
    private var phase2 = 0.0
    private var phase3 = 0.0
    private var a = 0
    private var b = 0
    private var apIdx = 0
    private var lp1 = 0.0
    private var lp2 = 0.0
    private var rumbleDc = 0.0
    private val alpha = 1.0 - exp(-2.0 * PI * 215.0 / rate)
    private val dcAlpha = 1.0 - exp(-2.0 * PI * 32.0 / rate)
    private val donkModStep = exp(-1.0 / (rate * .034))
    private val donkAmpStep = exp(-1.0 / (rate * .078))
    private val logModStep = exp(-1.0 / (rate * .042))
    private val logAmpStep = exp(-1.0 / (rate * .065))
    private val logMalletStep = exp(-1.0 / (rate * .0055))
    private val rumbleDuckStep = exp(-1.0 / (rate * .052))
    private var modEnv = 1.0
    private var ampEnv = 1.0
    private var malletEnv = 1.0
    private var rumbleDuckEnv = 1.0

    fun process(input: Double, hz: Double, envelope: Double): Double = when (genre) {
        Sub808Genre.DONK_BOUNCE -> {
            // Classic UK Hardbass / DX100 dual-modulator (2.0x + 3.0x) hollow wooden FM knock
            phase1 = (phase1 + hz / rate).let { it - floor(it) }
            val pRad = 2.0 * PI * phase1
            val mod = (2.6 * SynthAudioCommon.fastSinRad(2.0 * pRad) + 1.15 * SynthAudioCommon.fastSinRad(3.0 * pRad)) * modEnv
            val texture = SynthAudioCommon.fastSinRad(pRad + mod) * ampEnv * 0.21
            modEnv *= donkModStep
            ampEnv *= donkAmpStep
            input + texture * envelope
        }
        Sub808Genre.AMAPIANO_LOG -> {
            // Authentic FL DX10 Amapiano Log Drum: decaying-index 1:2 & 1:3 FM knock + [2.756, 5.404] hardwood bar modes + mallet tap
            phase1 = (phase1 + hz / rate).let { it - floor(it) }
            phase2 = (phase2 + hz * 2.756 / rate).let { it - floor(it) }
            phase3 = (phase3 + hz * 5.404 / rate).let { it - floor(it) }
            val pRad = 2.0 * PI * phase1
            val mod = (2.45 * SynthAudioCommon.fastSinRad(2.0 * pRad) + 0.85 * SynthAudioCommon.fastSinRad(3.0 * pRad) * modEnv) * modEnv
            val fmKnock = SynthAudioCommon.fastSinRad(pRad + mod) * 0.17
            val logBar = SynthAudioCommon.fastSinRad(2.0 * PI * phase2) * 0.095 +
                SynthAudioCommon.fastSinRad(2.0 * PI * phase3) * 0.045 * modEnv
            val mallet = SynthAudioCommon.fastSinRad(pRad * 12.0) * malletEnv * 0.075
            val texture = (fmKnock + logBar) * ampEnv + mallet
            modEnv *= logModStep
            ampEnv *= logAmpStep
            malletEnv *= logMalletStep
            input + texture * envelope
        }
        Sub808Genre.TECHNO_RUMBLE -> {
            // Warehouse Berghain 16th-note diffused sub-rumble with internal kick-ducking sidechain envelope
            val wet = 0.5 * (delayA[a] + delayB[b])
            val apZ = apBuf[apIdx]
            val diffused = -0.45 * wet + apZ
            apBuf[apIdx] = wet + 0.45 * diffused
            if (++apIdx == apBuf.size) apIdx = 0

            lp1 += alpha * (diffused - lp1)
            lp2 += alpha * (lp1 - lp2)
            rumbleDc += dcAlpha * (lp2 - rumbleDc)
            val cleanRumble = lp2 - rumbleDc

            delayA[a] = input * 0.35 + cleanRumble * 0.58
            delayB[b] = input * 0.27 - cleanRumble * 0.52
            a = if (a + 1 == delayA.size) 0 else a + 1
            b = if (b + 1 == delayB.size) 0 else b + 1
            val duckGain = 1.0 - 0.72 * rumbleDuckEnv
            rumbleDuckEnv *= rumbleDuckStep
            input * 0.86 + cleanRumble * 0.56 * duckGain
        }
        else -> input
    }
}
