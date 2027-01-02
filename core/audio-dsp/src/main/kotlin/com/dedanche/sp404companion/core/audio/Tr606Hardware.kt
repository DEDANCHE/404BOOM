package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Roland TR-606 Drumatix (1981) pure analog circuit-modeled synthesis:
 * - Analog sine-core & resonant drum bodies (BD, SD twin shell, High/Mid/Low Toms)
 * - HD14584B 6-oscillator band-limited Schmitt-trigger metallic bank (245, 306, 365, 415, 437, 619 Hz)
 * - Dual metallic bandpass filters (3440 Hz body + 7100 Hz shimmer)
 * - Native `characterA` (ACCENT rail) and `characterB` (SNAPPY noise/shimmer) controls
 */
object Tr606Hardware {
    const val FIRST_ID = 0
    const val VOICE_COUNT = 16
    const val SEED_BASE = 60600
    fun voiceIndex(seed: Int): Int = Math.floorMod(seed - SEED_BASE, VOICE_COUNT)
    const val MACHINE = 25

    private const val TWO_PI = 2.0 * PI
    private val METAL_FREQS_HZ = doubleArrayOf(245.0, 306.0, 365.0, 415.0, 437.0, 619.0)

    private fun metalSteps(sr: Int, pitch: Double, rng: FastAudioRng): DoubleArray {
        val scale = pitch / (sr * 2.0)
        return DoubleArray(METAL_FREQS_HZ.size) { i ->
            // Once per oscillator, never per frame. A given patch remains repeatable.
            (METAL_FREQS_HZ[i] * scale * (1.0 + .003 * rng.nextSignedDouble())).coerceIn(1e-5, .44)
        }
    }
    private val METAL_DUTY = doubleArrayOf(0.48, 0.52, 0.47, 0.53, 0.49, 0.51)

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice,
        val nominalHz: Float,
        val nominalDecayMs: Float
    )

    // Standard 16-pad SP-404 layout matching VintageDrumSynth:
    // 0=BD, 1=BD ACC, 2=SD, 3=SD ACC, 4=CHH, 5=CHH ACC, 6=OHH, 7=SD TIGHT,
    // 8=TOM HI, 9=TOM MID, 10=TOM LO, 11=METAL, 12=BD DEEP, 13=OHH SHT, 14=CYM, 15=CYM ACC.
    // Mute groups: 0=independent, 1=HH choke, 3=Toms, 4=Cymbals.
    private val voices = listOf(
        Voice(0, "TR-606 BASS DRUM", "606 BD", 0, 0, DrumVoice.KICK, 60f, 128f),
        Voice(1, "TR-606 BASS DRUM ACC", "606 BD ACC", 0, 0, DrumVoice.KICK, 62f, 165f),
        Voice(2, "TR-606 SNARE DRUM", "606 SD", 1, 0, DrumVoice.SNARE, 185f, 128f),
        Voice(3, "TR-606 SNARE ACC", "606 SD ACC", 1, 0, DrumVoice.SNARE, 192f, 158f),
        Voice(4, "TR-606 CLOSED HH", "606 CHH", 3, ChokeGroups.HATS, DrumVoice.CLOSED_HAT, 7100f, 38f),
        Voice(5, "TR-606 CLOSED HH ACC", "606 CHH ACC", 3, ChokeGroups.HATS, DrumVoice.CLOSED_HAT, 7100f, 54f),
        Voice(6, "TR-606 OPEN HH", "606 OHH", 3, ChokeGroups.HATS, DrumVoice.OPEN_HAT, 7100f, 380f),
        Voice(7, "TR-606 SNARE TIGHT", "606 SD SHT", 1, 0, DrumVoice.RIMSHOT, 212f, 68f),
        Voice(8, "TR-606 HIGH TOM", "606 TOM HI", 2, ChokeGroups.TOMS, DrumVoice.TOM, 168f, 175f),
        Voice(9, "TR-606 MID TOM", "606 TOM MID", 2, ChokeGroups.TOMS, DrumVoice.TOM, 136f, 195f),
        Voice(10, "TR-606 LOW TOM", "606 TOM LO", 2, ChokeGroups.TOMS, DrumVoice.TOM, 110f, 220f),
        Voice(11, "TR-606 METALLIC BELL", "606 METAL", 5, 0, DrumVoice.COWBELL, 3440f, 118f),
        Voice(12, "TR-606 BASS DRUM DEEP", "606 BD DEEP", 0, 0, DrumVoice.KICK, 50f, 260f),
        Voice(13, "TR-606 OPEN HH SHORT", "606 OHH SHT", 3, ChokeGroups.HATS, DrumVoice.OPEN_HAT, 7100f, 170f),
        Voice(14, "TR-606 CYMBAL", "606 CYM", 3, ChokeGroups.CYMBALS, DrumVoice.CYMBAL, 3440f, 680f),
        Voice(15, "TR-606 CYMBAL ACC", "606 CYM ACC", 3, ChokeGroups.CYMBALS, DrumVoice.CYMBAL, 3440f, 880f)
    )

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voices.getOrNull(id - FIRST_ID)

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let { v ->
        VintagePresetInfo(
            v.id,
            v.name,
            v.padLabel,
            MACHINE,
            v.family,
            v.muteGroup,
            v.nominalHz,
            v.nominalDecayMs
        )
    }

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun family(id: Int): Int = voice(id)?.family ?: -1

    private fun capLength(naturalLength: Int, frameLimit: Int?): Int =
        if (frameLimit != null && frameLimit > 0) minOf(naturalLength, frameLimit) else naturalLength

    private fun ultrasonicAlpha(sr: Int): Double = if (sr > 48_000) {
        val g = tan(PI * 19_000.0 / sr)
        g / (1.0 + g)
    } else 1.0

    fun render(
        voiceId: Int,
        patch: VintageDrumPatch,
        sampleRate: Int,
        checkCancelled: () -> Unit,
        attackMs: Float = .25f,
        punch: Float = 0f,
        damping: Float = 0f,
        frameLimit: Int? = null
    ): FloatArray {
        val sr = sampleRate.coerceAtLeast(8_000)
        val dt = 1.0 / sr
        val safePitchSemi = if (patch.pitchSemitones.isFinite()) patch.pitchSemitones.coerceIn(-24f, 24f) else 0f
        val pitchRatio = 2.0.pow(safePitchSemi.toDouble() / 12.0)
        // Relative envelope trims from the seven one-shots in docs/606-reference.csv.
        val trim = when (voiceId) {
            0, 1, 12 -> .72
            2, 3, 7 -> .68
            8 -> .52
            9 -> .56
            10 -> .61
            4, 5 -> .94
            6, 13 -> 1.06
            14, 15 -> .84
            else -> 1.0
        }
        val safeDecayScale = if (patch.decayScale.isFinite()) patch.decayScale.coerceIn(0.10f, 1.80f) else 1.0f
        val decayScale = safeDecayScale * trim
        val accentMod = if (patch.characterA.isFinite()) patch.characterA.coerceIn(0f, 1f).toDouble() else 0.0
        val snappyMod = if (patch.characterB.isFinite()) patch.characterB.coerceIn(0f, 1f).toDouble() else 0.0
        val safeLevel = if (patch.level.isFinite()) patch.level.coerceIn(0f, 1f) else 0.88f
        val safePunch = if (punch.isFinite()) punch.coerceIn(-1f, 1f) else 0f
        val safeDamping = if (damping.isFinite()) damping.coerceIn(0f, 1f) else 0f
        val safeAttackMs = if (attackMs.isFinite()) attackMs.coerceIn(.1f, 30f) else 0.1f
        val rng = FastAudioRng((voiceId.toLong() + 1L) * 7919L xor (patch.seed.toLong() * 0x9E3779B9L))

        val noiseRateScale = sqrt(sr / 48_000.0)
        val raw = when (voiceId) {
            0 -> renderKick(sr, dt, 154.0, 60.0, 0.015, 0.128 * decayScale, 0.0, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            1 -> renderKick(sr, dt, 178.0, 62.0, 0.017, 0.165 * decayScale, 0.28, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            12 -> renderKick(sr, dt, 138.0, 50.0, 0.020, 0.260 * decayScale, 0.14, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            2 -> renderSnare(sr, dt, 185.0, 340.0, 0.062 * decayScale, 0.128 * decayScale, 0.0, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            3 -> renderSnare(sr, dt, 192.0, 352.0, 0.072 * decayScale, 0.158 * decayScale, 0.25, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            7 -> renderSnare(sr, dt, 212.0, 376.0, 0.038 * decayScale, 0.068 * decayScale, 0.12, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            8 -> renderTom(sr, dt, 168.0, 0.017, 0.175 * decayScale, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            9 -> renderTom(sr, dt, 136.0, 0.019, 0.195 * decayScale, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            10 -> renderTom(sr, dt, 110.0, 0.021, 0.220 * decayScale, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            4 -> renderMetallicHat(sr, dt, 0.038 * decayScale, 0.0, false, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            5 -> renderMetallicHat(sr, dt, 0.054 * decayScale, 0.25, false, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            6 -> renderMetallicHat(sr, dt, 0.380 * decayScale, 0.10, true, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            13 -> renderMetallicHat(sr, dt, 0.170 * decayScale, 0.08, true, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            11 -> renderMetallicBell(sr, dt, 0.118 * decayScale, accentMod, snappyMod, pitchRatio, rng, checkCancelled, frameLimit)
            14 -> renderCymbal(sr, dt, 0.680 * decayScale, 0.540 * decayScale, 0.0, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            15 -> renderCymbal(sr, dt, 0.880 * decayScale, 0.740 * decayScale, 0.28, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
            else -> renderKick(sr, dt, 154.0, 60.0, 0.015, 0.128 * decayScale, 0.0, accentMod, snappyMod, pitchRatio, noiseRateScale, rng, checkCancelled, frameLimit)
        }

        VintageDacDsp.dcBlockInPlace(raw, sr, cutoffHz = 22f)
        // Shape the first 12 ms and the tail before computing peak headroom.
        var transient = safePunch * .65f
        var tail = 1f
        val transientStep = exp(-1.0 / (.012 * sr)).toFloat()
        val tailStep = exp(-5.0 * safeDamping / raw.size).toFloat()
        var peak = 0f
        val shaped = transient != 0f || safeDamping != 0f
        for (i in raw.indices) {
            if ((i and 4095) == 0) checkCancelled()
            if (shaped) {
                raw[i] *= (1f + transient) * tail
                transient *= transientStep
                tail *= tailStep
            }
            peak = maxOf(peak, abs(raw[i]))
        }
        val headroom = if (peak > 0.92f) 0.92f / peak else 1f
        val gain = safeLevel * headroom
        for (i in raw.indices) {
            if ((i and 4095) == 0) checkCancelled()
            raw[i] *= gain
        }
        // ATTACK is a playable envelope, including when a circuit begins at zero.
        VintageDacDsp.applyCosineEdgeFadesInPlace(raw, sr, attackCheckThreshold = -1f,
            attackFadeMs = safeAttackMs, releaseFadeMs = 3.5f)
        return raw
    }

    private fun renderKick(
        sr: Int,
        dt: Double,
        startHz: Double,
        bodyHz: Double,
        pitchTau: Double,
        ampTau: Double,
        baseAccent: Double,
        accentMod: Double,
        snappyMod: Double,
        pitchRatio: Double,
        noiseRateScale: Double,
        rng: FastAudioRng,
        checkCancelled: () -> Unit,
        frameLimit: Int? = null
    ): FloatArray {
        val accent = (baseAccent + accentMod * 0.75).coerceIn(0.0, 1.0)
        val length = capLength((sr * (ampTau * 4.5).coerceIn(0.09, 1.2)).toInt().coerceAtLeast(128), frameLimit)
        val out = OfflineFloatAdmission.floats(length)
        val hpf = BiquadFilter(34.0, sr, highPass = true)
        val clickHp = BiquadFilter(1900.0, sr, highPass = true, q = 0.9)
        val nAlpha = ultrasonicAlpha(sr)
        var nLp = 0.0
        var phase = 0.0
        val f0 = (startHz * pitchRatio * (1.0 + 0.16 * accent)).coerceIn(40.0, sr * 0.4)
        val f1 = (bodyHz * pitchRatio).coerceIn(28.0, sr * 0.35)
        val opGain = 1.25 + 1.15 * accent
        val norm = 1.0 / FastDspMath.fastTanh(opGain)
        val pStep = exp(-dt / pitchTau.coerceAtLeast(0.002))
        val aStep = exp(-dt / (ampTau * 0.52).coerceAtLeast(0.015))
        val cStep = exp(-dt / 0.0014)
        val bStep = exp(-dt / 0.0008)
        var pEnv = 1.0
        var aEnv = 1.0
        var cEnv = 1.0
        var bEnv = 1.0
        for (i in 0 until length) {
            if ((i and 4095) == 0) checkCancelled()
            val freq = f1 + (f0 - f1) * pEnv
            phase += TWO_PI * freq * dt
            if (phase >= TWO_PI) phase -= TWO_PI
            val sine = SynthAudioCommon.fastSinRad(phase)
            val asym = 0.08 * SynthAudioCommon.fastSinRad(2.0 * phase) * (0.4 + 0.6 * pEnv)
            val triggerPulse = (0.10 + 0.14 * accent) * bEnv
            val rawW = rng.nextSignedDouble() * noiseRateScale
            val w = if (nAlpha < 1.0) { nLp += nAlpha * (rawW - nLp); nLp } else rawW
            val noiseClick = clickHp.process(w) * (0.14 + 0.22 * accent + 0.26 * snappyMod) * cEnv
            val body = (sine + asym) * aEnv
            val clipped = FastDspMath.fastTanh((body + triggerPulse + noiseClick) * opGain) * norm
            out[i] = (hpf.process(clipped) * 0.88).toFloat()
            pEnv *= pStep
            aEnv *= aStep
            cEnv = (cEnv * cStep).let { if (it < 1e-18) 0.0 else it }
            bEnv = (bEnv * bStep).let { if (it < 1e-18) 0.0 else it }
        }
        return out
    }

    private fun renderSnare(
        sr: Int,
        dt: Double,
        shell1Hz: Double,
        shell2Hz: Double,
        shellTau: Double,
        noiseTau: Double,
        baseAccent: Double,
        accentMod: Double,
        snappyMod: Double,
        pitchRatio: Double,
        noiseRateScale: Double,
        rng: FastAudioRng,
        checkCancelled: () -> Unit,
        frameLimit: Int? = null
    ): FloatArray {
        val accent = (baseAccent + accentMod * 0.7).coerceIn(0.0, 1.0)
        val length = capLength((sr * (maxOf(shellTau, noiseTau) * 4.8).coerceIn(0.08, 0.9)).toInt().coerceAtLeast(128), frameLimit)
        val out = OfflineFloatAdmission.floats(length)
        val noiseHp = BiquadFilter(1800.0, sr, highPass = true, q = 0.85)
        val noiseBp = ResonantSvf(4100.0, 1.3, sr)
        val nAlpha = ultrasonicAlpha(sr)
        var nLp = 0.0
        var ph1 = rng.nextSignedDouble() * 0.08
        var ph2 = rng.nextSignedDouble() * 0.08
        val f1 = (shell1Hz * pitchRatio).coerceIn(60.0, sr * 0.35)
        val f2 = (shell2Hz * pitchRatio).coerceIn(110.0, sr * 0.4)
        val pStep = exp(-dt / 0.011)
        val sStep = exp(-dt / (shellTau * 0.55).coerceAtLeast(0.01))
        val s2Step = exp(-dt / (shellTau * 0.40).coerceAtLeast(0.008))
        val nStep = exp(-dt / (noiseTau * 0.52).coerceAtLeast(0.012))
        var pEnv = 1.0
        var sEnv = 1.0
        var s2Env = 1.0
        var nEnv = 1.0
        val opGain = 1.15 + 0.95 * accent
        val norm = 1.0 / FastDspMath.fastTanh(opGain)
        val snappyGain = 0.56 + 0.58 * snappyMod + 0.16 * accent
        for (i in 0 until length) {
            if ((i and 4095) == 0) checkCancelled()
            val pMult = 1.0 + (0.28 + 0.12 * accent) * pEnv
            val effF1 = (f1 * pMult).coerceAtMost(sr * 0.44)
            val effF2 = (f2 * pMult).coerceAtMost(sr * 0.44)
            ph1 += TWO_PI * effF1 * dt
            ph2 += TWO_PI * effF2 * dt
            if (ph1 >= TWO_PI) ph1 -= TWO_PI
            if (ph2 >= TWO_PI) ph2 -= TWO_PI
            val shell = (SynthAudioCommon.fastSinRad(ph1) * 0.62 * sEnv + SynthAudioCommon.fastSinRad(ph2) * 0.38 * s2Env) * (0.64 + 0.16 * accent)
            val rawW = rng.nextSignedDouble() * noiseRateScale
            val w = if (nAlpha < 1.0) { nLp += nAlpha * (rawW - nLp); nLp } else rawW
            val hp = noiseHp.process(w)
            val bp = noiseBp.processBandPass(hp)
            val noise = (hp * 0.58 + bp * 0.82) * nEnv * snappyGain
            out[i] = (FastDspMath.fastTanh((shell + noise) * opGain) * norm * 0.82).toFloat()
            pEnv *= pStep
            sEnv *= sStep
            s2Env *= s2Step
            nEnv *= nStep
        }
        return out
    }

    private fun renderTom(
        sr: Int,
        dt: Double,
        bodyHz: Double,
        pitchTau: Double,
        ampTau: Double,
        accentMod: Double,
        snappyMod: Double,
        pitchRatio: Double,
        noiseRateScale: Double,
        rng: FastAudioRng,
        checkCancelled: () -> Unit,
        frameLimit: Int? = null
    ): FloatArray {
        val length = capLength((sr * (ampTau * 4.2).coerceIn(0.12, 1.0)).toInt().coerceAtLeast(128), frameLimit)
        val out = OfflineFloatAdmission.floats(length)
        val tapBp = ResonantSvf(1420.0 * pitchRatio.coerceIn(0.6, 2.0), 1.6, sr)
        var ph = 0.0
        val fBase = (bodyHz * pitchRatio).coerceIn(50.0, sr * 0.35)
        val pStep = exp(-dt / pitchTau.coerceAtLeast(0.004))
        val aStep = exp(-dt / (ampTau * 0.55).coerceAtLeast(0.02))
        val tStep = exp(-dt / 0.014)
        val pitchDepth = .42 + .14 * accentMod
        val tapGain = noiseRateScale * (.16 + .32 * snappyMod + .12 * accentMod)
        val ringMix = .07 + .05 * accentMod
        var ringPhase = 0.0
        var pEnv = 1.0
        var aEnv = 1.0
        var tEnv = 1.0
        val opGain = 1.1 + 0.8 * accentMod
        val norm = 1.0 / FastDspMath.fastTanh(opGain)
        for (i in 0 until length) {
            if ((i and 4095) == 0) checkCancelled()
            val freq = (fBase * (1.0 + pitchDepth * pEnv)).coerceAtMost(sr * 0.44)
            val step = TWO_PI * freq * dt
            ph += step
            ringPhase += (2.04 * step).coerceAtMost(TWO_PI * 0.44)
            if (ph >= TWO_PI) ph -= TWO_PI
            if (ringPhase >= TWO_PI) ringPhase -= TWO_PI
            val body = (SynthAudioCommon.fastSinRad(ph) + ringMix * SynthAudioCommon.fastSinRad(ringPhase) * pEnv) * aEnv
            val tap = tapBp.processBandPass(rng.nextSignedDouble() * tapGain) * tEnv
            out[i] = (FastDspMath.fastTanh((body + tap) * opGain) * norm * 0.82).toFloat()
            pEnv *= pStep
            aEnv *= aStep
            tEnv *= tStep
        }
        return out
    }

    private fun sampleMetallicBank(phases: DoubleArray, incs: DoubleArray): Double {
        var sum = 0.0
        var diodeMix = 0.0
        for (k in 0 until 6) {
            val inc = incs[k]
            var p = phases[k] + inc
            if (p >= 1.0) p -= floor(p)
            phases[k] = p
            val sq = vaPulse(p, inc, METAL_DUTY[k])
            sum += sq
            if (k == 1 || k == 3 || k == 5) diodeMix += sq
        }
        // Band-limited PolyBLEP Schmitt pulse sum + soft resistor/diode nonlinearity (avoids raw 3-way XOR aliasing)
        val lin = sum * (1.0 / 6.0)
        val nonlinear = FastDspMath.fastTanh(diodeMix * 0.55) * 0.88
        return lin * 0.78 + nonlinear * 0.22
    }

    private fun renderMetallicHat(
        sr: Int,
        dt: Double,
        decayTau: Double,
        baseAccent: Double,
        isOpen: Boolean,
        accentMod: Double,
        snappyMod: Double,
        pitchRatio: Double,
        noiseRateScale: Double,
        rng: FastAudioRng,
        checkCancelled: () -> Unit,
        frameLimit: Int? = null
    ): FloatArray {
        val accent = (baseAccent + accentMod * 0.7).coerceIn(0.0, 1.0)
        val length = capLength((sr * (decayTau * 4.5).coerceIn(0.06, 1.8)).toInt().coerceAtLeast(128), frameLimit)
        val out = OfflineFloatAdmission.floats(length)
        val phases = DoubleArray(6) { rng.nextSignedDouble() * 0.5 + 0.5 }
        val incs = metalSteps(sr, pitchRatio, rng)
        val bpLow = ResonantSvf((3440.0 * pitchRatio).coerceIn(400.0, sr * 0.42), 2.1, sr)
        val bpHigh = ResonantSvf((7100.0 * pitchRatio).coerceIn(1200.0, sr * 0.44), 1.85, sr)
        val hpf = BiquadFilter(if (isOpen) 5400.0 else 6400.0, sr, highPass = true, q = 0.75)
        val fastStep = exp(-dt / (decayTau * if (isOpen) 0.48 else 0.38).coerceAtLeast(0.008))
        val slowStep = exp(-dt / (decayTau * 0.92).coerceAtLeast(0.02))
        var eFast = 1.0
        var eSlow = 1.0
        val highMix = 0.78 + 0.38 * snappyMod + 0.14 * accent
        val opGain = 1.15 + 0.85 * accent
        val norm = 1.0 / FastDspMath.fastTanh(opGain)
        for (i in 0 until length) {
            if ((i and 4095) == 0) checkCancelled()
            val bankOv = 0.5 * (sampleMetallicBank(phases, incs) + sampleMetallicBank(phases, incs))
            val bank = bankOv + rng.nextSignedDouble() * noiseRateScale * (0.09 + 0.12 * snappyMod)
            val lowBand = bpLow.processBandPass(bank)
            val highBand = bpHigh.processBandPass(bank)
            val env = if (isOpen) 0.62 * eFast + 0.38 * eSlow else eFast
            val atkShimmer = 1.0 + 0.25 * accent * eFast
            val filtered = hpf.process(lowBand * 0.48 + highBand * highMix * atkShimmer)
            out[i] = (FastDspMath.fastTanh(filtered * env * opGain * 1.45) * norm * (if (isOpen) 0.68 else 0.70)).toFloat()
            eFast *= fastStep
            eSlow *= slowStep
        }
        return out
    }

    private fun renderMetallicBell(
        sr: Int,
        dt: Double,
        decayTau: Double,
        accentMod: Double,
        snappyMod: Double,
        pitchRatio: Double,
        rng: FastAudioRng,
        checkCancelled: () -> Unit,
        frameLimit: Int? = null
    ): FloatArray {
        val length = capLength((sr * (decayTau * 4.2).coerceIn(0.08, 1.0)).toInt().coerceAtLeast(128), frameLimit)
        val out = OfflineFloatAdmission.floats(length)
        val phases = DoubleArray(6) { rng.nextSignedDouble() * 0.5 + 0.5 }
        val incs = metalSteps(sr, pitchRatio, rng)
        val bpLow = ResonantSvf((3440.0 * pitchRatio).coerceIn(400.0, sr * 0.42), 5.2, sr)
        val bpHigh = ResonantSvf((7100.0 * pitchRatio).coerceIn(1200.0, sr * 0.44), 3.4, sr)
        val step = exp(-dt / (decayTau * 0.48).coerceAtLeast(0.015))
        var env = 1.0
        val opGain = 1.15 + 0.85 * accentMod
        val norm = 1.0 / FastDspMath.fastTanh(opGain)
        for (i in 0 until length) {
            if ((i and 4095) == 0) checkCancelled()
            val bank = 0.5 * (sampleMetallicBank(phases, incs) + sampleMetallicBank(phases, incs))
            val sig = bpLow.processBandPass(bank) * 0.92 + bpHigh.processBandPass(bank) * (0.28 + 0.42 * snappyMod)
            out[i] = (FastDspMath.fastTanh(sig * env * opGain * 1.65) * norm * 0.68).toFloat()
            env *= step
        }
        return out
    }

    private fun renderCymbal(
        sr: Int,
        dt: Double,
        lowTau: Double,
        highTau: Double,
        baseAccent: Double,
        accentMod: Double,
        snappyMod: Double,
        pitchRatio: Double,
        noiseRateScale: Double,
        rng: FastAudioRng,
        checkCancelled: () -> Unit,
        frameLimit: Int? = null
    ): FloatArray {
        val accent = (baseAccent + accentMod * 0.7).coerceIn(0.0, 1.0)
        val length = capLength((sr * (maxOf(lowTau, highTau) * 3.8).coerceIn(0.25, 2.4)).toInt().coerceAtLeast(256), frameLimit)
        val out = OfflineFloatAdmission.floats(length)
        val phases = DoubleArray(6) { rng.nextSignedDouble() * 0.5 + 0.5 }
        val incs = metalSteps(sr, pitchRatio, rng)
        val bpLow = ResonantSvf((3440.0 * pitchRatio).coerceIn(400.0, sr * 0.42), 2.2, sr)
        val bpHigh = ResonantSvf((7100.0 * pitchRatio).coerceIn(1200.0, sr * 0.44), 1.65, sr)
        val hpf = BiquadFilter(2750.0, sr, highPass = true, q = 0.707)
        val lowStep = exp(-dt / (lowTau * 0.52).coerceAtLeast(0.04))
        val highStep = exp(-dt / (highTau * 0.48).coerceAtLeast(0.03))
        val atkStep = exp(-dt / 0.018)
        var lowEnv = 1.0
        var highEnv = 1.0
        var atkEnv = 1.0
        val highGain = 0.72 + 0.42 * snappyMod + 0.14 * accent
        val opGain = 1.15 + 0.85 * accent
        val norm = 1.0 / FastDspMath.fastTanh(opGain)
        for (i in 0 until length) {
            if ((i and 4095) == 0) checkCancelled()
            val bankOv = 0.5 * (sampleMetallicBank(phases, incs) + sampleMetallicBank(phases, incs))
            val bank = bankOv + rng.nextSignedDouble() * noiseRateScale * (0.12 + 0.10 * snappyMod)
            val lowBand = bpLow.processBandPass(bank) * lowEnv * 0.78
            val highBand = bpHigh.processBandPass(bank) * (highEnv + 0.35 * atkEnv) * highGain * (1.0 + 0.22 * accent * atkEnv)
            val mixed = hpf.process(lowBand + highBand)
            out[i] = (FastDspMath.fastTanh(mixed * opGain * 1.15) * norm * 0.64).toFloat()
            lowEnv *= lowStep
            highEnv *= highStep
            atkEnv *= atkStep
        }
        return out
    }
}
