package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Procedural sound effects engine for `[FX1]` inside `[PG4]`.
 * Synthesizes dry lasers, electric zaps, and classic dub/alarm/emergency sirens.
 */
enum class SfxStyle(
    val shortLabel: String,
    val displayName: String,
    val defaultFreqHz: Float,
    val defaultEndFreqHz: Float,
    val defaultDecayMs: Float,
    val defaultLfoRateHz: Float,
    val defaultLfoDepth: Float,
    val defaultToneHz: Float,
    val defaultResonance: Float,
    val defaultDrive: Float
) {
    LASER_BEAM("LSR", "Laser Beam", 1580f, 94f, 285f, 6.0f, 0.14f, 3600f, 0.42f, 0.22f),
    LASER_RAPID("PEW", "Rapid Laser", 1280f, 260f, 230f, 12.0f, 0.28f, 4600f, 0.48f, 0.26f),
    ZAP_SNAP("ZAP", "Zap Snap", 1180f, 88f, 135f, 18.0f, 0.35f, 2900f, 0.56f, 0.34f),
    ZAP_ARC("ARC", "Electric Arc", 780f, 145f, 260f, 24.0f, 0.62f, 3400f, 0.62f, 0.42f),
    DUB_SIREN("DUB", "Dub Siren", 480f, 980f, 920f, 3.8f, 0.72f, 2650f, 0.40f, 0.44f),
    ALARM_SIREN("ALM", "Alarm Siren", 780f, 1480f, 1040f, 1.9f, 0.85f, 6800f, 0.34f, 0.28f),
    POLICE_SIREN("POL", "Police Siren", 580f, 1360f, 1080f, 1.25f, 0.92f, 4800f, 0.36f, 0.32f),
    AMBULANCE_SIREN("AMB", "Ambulance Siren", 435f, 580f, 1120f, 1.55f, 0.95f, 3400f, 0.32f, 0.30f)
}

enum class SfxGenre(
    val shortLabel: String,
    val label: String,
    val styles: List<SfxStyle>
) {
    ANY("Any", "Any SFX (Mix)", SfxStyle.entries),
    LASER("Laser", "Lasers & Pew", listOf(SfxStyle.LASER_BEAM, SfxStyle.LASER_RAPID)),
    ZAP("Zap", "Zaps & Blips", listOf(SfxStyle.ZAP_SNAP, SfxStyle.ZAP_ARC, SfxStyle.LASER_BEAM)),
    SIREN("Siren", "Sirens & Dub", listOf(SfxStyle.DUB_SIREN, SfxStyle.ALARM_SIREN, SfxStyle.POLICE_SIREN, SfxStyle.AMBULANCE_SIREN));

    fun suggestedBpm(): Int = SfxSynth.BPM
}

data class SfxPatch(
    val style: SfxStyle = SfxStyle.LASER_BEAM,
    val freqHz: Float = style.defaultFreqHz,
    val endFreqHz: Float = style.defaultEndFreqHz,
    val decayMs: Float = style.defaultDecayMs,
    val lfoRateHz: Float = style.defaultLfoRateHz,
    val lfoDepth: Float = style.defaultLfoDepth,
    val toneHz: Float = style.defaultToneHz,
    val resonance: Float = style.defaultResonance,
    val drive: Float = style.defaultDrive,
    val level: Float = 0.92f,
    val seed: Int = 1,
    val bpm: Int = SfxSynth.BPM
) {
    fun validated(): SfxPatch {
        fun finite(v: Float, fallback: Float, lo: Float, hi: Float): Float =
            (if (v.isFinite()) v else fallback).coerceIn(lo, hi)
        return copy(
            freqHz = finite(freqHz, style.defaultFreqHz, 80f, 6400f),
            endFreqHz = finite(endFreqHz, style.defaultEndFreqHz, 40f, 6400f),
            decayMs = finite(decayMs, style.defaultDecayMs, 40f, 1800f),
            lfoRateHz = finite(lfoRateHz, style.defaultLfoRateHz, 0.2f, 28f),
            lfoDepth = finite(lfoDepth, style.defaultLfoDepth, 0f, 1f),
            toneHz = finite(toneHz, style.defaultToneHz, 350f, 12000f),
            resonance = finite(resonance, style.defaultResonance, 0f, 0.90f),
            drive = finite(drive, style.defaultDrive, 0f, 1f),
            level = finite(level, 0.92f, 0.08f, 1f),
            bpm = bpm.coerceIn(60, 180)
        )
    }

    fun formattedName(): String = "${style.shortLabel} ${freqHz.toInt()}HZ"
}

object SfxSynth {
    const val TAB = 35
    const val BPM = 120
    const val GENRE = "SFX"
    const val SAMPLE_RATE = DrumSynth.SAMPLE_RATE
    private const val TWO_PI = 2.0 * PI

    fun resolveGenre(genre: SfxGenre, random: Random): SfxGenre {
        if (genre != SfxGenre.ANY) return genre
        val concrete = SfxGenre.entries.filter { it != SfxGenre.ANY }
        return concrete[random.nextInt(concrete.size)]
    }

    fun generateKit(
        genre: SfxGenre,
        rootNote: Int,
        @Suppress("UNUSED_PARAMETER") scale: MusicalScale,
        random: Random,
        @Suppress("UNUSED_PARAMETER") activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val rootFactor = 2.0.pow((((rootNote - 42).coerceIn(-12, 24)) / 12.0)).toFloat()
        val stylePlan: List<SfxStyle> = when (genre) {
            SfxGenre.ANY -> listOf(
                SfxStyle.LASER_BEAM, SfxStyle.LASER_BEAM, SfxStyle.LASER_RAPID, SfxStyle.LASER_RAPID,
                SfxStyle.LASER_BEAM, SfxStyle.LASER_RAPID,
                SfxStyle.ZAP_SNAP, SfxStyle.ZAP_SNAP, SfxStyle.ZAP_ARC, SfxStyle.ZAP_ARC, SfxStyle.ZAP_SNAP,
                SfxStyle.DUB_SIREN, SfxStyle.DUB_SIREN, SfxStyle.ALARM_SIREN, SfxStyle.POLICE_SIREN, SfxStyle.AMBULANCE_SIREN
            )
            else -> List(16) { idx -> genre.styles[idx % genre.styles.size] }
        }
        return List(16) { index ->
            checkCancelled()
            val style = stylePlan[index]
            val freqVar = (0.72f + random.nextFloat() * 0.62f) * rootFactor.coerceIn(0.65f, 1.55f)
            val endVar = (0.70f + random.nextFloat() * 0.68f) * rootFactor.coerceIn(0.65f, 1.55f)
            val rawPatch = SfxPatch(
                style = style,
                freqHz = (style.defaultFreqHz * freqVar).coerceIn(90f, 6000f),
                endFreqHz = (style.defaultEndFreqHz * endVar).coerceIn(45f, 5200f),
                decayMs = (style.defaultDecayMs * (0.72f + random.nextFloat() * 0.58f)).coerceIn(45f, 1650f),
                lfoRateHz = (style.defaultLfoRateHz * (0.68f + random.nextFloat() * 0.72f)).coerceIn(0.3f, 26f),
                lfoDepth = (style.defaultLfoDepth + (random.nextFloat() - 0.5f) * 0.28f).coerceIn(0f, 1f),
                toneHz = (style.defaultToneHz * (0.76f + random.nextFloat() * 0.44f)).coerceIn(450f, 11500f),
                resonance = (style.defaultResonance + (random.nextFloat() - 0.5f) * 0.22f).coerceIn(0f, 0.86f),
                drive = (style.defaultDrive + (random.nextFloat() - 0.5f) * 0.22f).coerceIn(0f, 0.90f),
                level = 0.92f,
                seed = random.nextInt(1, Int.MAX_VALUE),
                bpm = BPM
            ).validated()
            val patch = SfxCalibration.apply(rawPatch)
            KitPad(
                padIndex = index,
                name = patch.formattedName(),
                pcm = ShortArray(0),
                sfxPatch = patch
            )
        }
    }

    fun render(
        patch: SfxPatch,
        sampleRate: Int = SAMPLE_RATE,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val floats = renderFloat(patch, sampleRate, velocity, checkCancelled)
        return ShortArray(floats.size) { i ->
            val v = floats[i]
            val clamped = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
            (clamped * 32767f).toInt().toShort()
        }
    }

    fun renderFloat(
        rawPatch: SfxPatch,
        sampleRate: Int = SAMPLE_RATE,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): FloatArray {
        val patch = rawPatch.validated()
        val sr = sampleRate.coerceIn(16_000, 192_000)
        val dt = 1.0 / sr
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75).coerceIn(0.08, 1.0)
        val totalMs = (patch.decayMs * 1.15 + 30.0).coerceIn(60.0, 2100.0)
        val totalFrames = (sr * totalMs / 1000.0).toInt().coerceIn(512, sr * 2 + sr / 4)
        val buf = FloatArray(totalFrames)
        val rng = Random(patch.seed xor 0x5F17)
        val noiseSrScale = sqrt(sr / 48_000.0)

        var phase = 0.0
        var subPhase = 0.0
        var detunePhase = 0.0
        var lfoPhase = if (patch.style == SfxStyle.ZAP_ARC) rng.nextDouble() * TWO_PI else 0.0
        var fmPhase = 0.0
        var twoToneSmooth = if (patch.style == SfxStyle.AMBULANCE_SIREN) 1.0 else 0.0
        var lfoSqSmooth = if (patch.style == SfxStyle.ZAP_ARC) (if (lfoPhase < PI) 1.0 else -1.0) else 1.0
        var sparkEnv = 0.0
        var sparkSign = 1.0
        var low = 0.0
        var band = 0.0
        var hornLow = 0.0
        var hornBand = 0.0
        var horn2Low = 0.0
        var horn2Band = 0.0
        var arcLow = 0.0
        var arcBand = 0.0
        var hpfX = 0.0
        var hpfY = 0.0
        val fadeIn = (sr * 0.002).toInt().coerceAtLeast(1)
        val fadeOut = (sr * 0.014).toInt().coerceAtLeast(24)
        val durationSec = totalFrames * dt
        // TPT SVF damping k = 1/Q (stable across entire range up to Nyquist).
        val k = (1.15 - patch.resonance.toDouble().coerceIn(0.0, 0.88) * 1.08).coerceIn(0.16, 1.2)
        val driveAmt = 1.0 + patch.drive.toDouble() * 3.8
        val driveNorm = tanh(driveAmt)
        val driveBias = 0.06 * patch.drive.toDouble()
        val driveBiasTanh = tanh(driveBias)
        val isSiren = patch.style == SfxStyle.DUB_SIREN ||
            patch.style == SfxStyle.ALARM_SIREN ||
            patch.style == SfxStyle.POLICE_SIREN ||
            patch.style == SfxStyle.AMBULANCE_SIREN
        val hornFreqHz = when (patch.style) {
            SfxStyle.DUB_SIREN -> 1380.0
            SfxStyle.POLICE_SIREN -> 1850.0
            SfxStyle.AMBULANCE_SIREN -> 1620.0
            else -> 1480.0
        }.coerceIn(400.0, sr * 0.38)
        val horn2FreqHz = when (patch.style) {
            SfxStyle.DUB_SIREN -> 680.0
            SfxStyle.POLICE_SIREN -> 880.0
            SfxStyle.AMBULANCE_SIREN -> 540.0
            else -> 760.0
        }.coerceIn(280.0, sr * 0.32)
        val hornK = when (patch.style) {
            SfxStyle.DUB_SIREN -> 0.52
            SfxStyle.POLICE_SIREN -> 0.42
            SfxStyle.AMBULANCE_SIREN -> 0.48
            else -> 0.44
        }
        val hornG = tan(PI * hornFreqHz / sr).coerceIn(0.01, 4.0)
        val hornA1 = 1.0 / (1.0 + hornG * (hornG + hornK))
        val horn2G = tan(PI * horn2FreqHz / sr).coerceIn(0.01, 4.0)
        val horn2A1 = 1.0 / (1.0 + horn2G * (horn2G + 0.62))
        val sirenHpfCoef = exp(-TWO_PI * (if (patch.style == SfxStyle.DUB_SIREN) 185.0 else 255.0) / sr)
        val arcG = tan(PI * 2900.0.coerceAtMost(sr * 0.40) / sr).coerceIn(0.01, 4.0)
        val arcSnapA1 = 1.0 / (1.0 + arcG * (arcG + 0.42))
        val arcSparkA1 = 1.0 / (1.0 + arcG * (arcG + 0.34))
        val sparkProb = (0.045 * (48_000.0 / sr)).coerceIn(0.005, 0.25)
        val sparkDecay = exp(-dt / 0.0018)
        val twoToneCoef = 1.0 - exp(-TWO_PI * 22.0 / sr)
        val dubSmoothCoef = 1.0 - exp(-TWO_PI * 34.0 / sr)
        val sqSmoothCoef = 1.0 - exp(-TWO_PI * 160.0 / sr)

        val fStart = patch.freqHz.toDouble()
        val fEnd = patch.endFreqHz.toDouble()
        val lfoRate = patch.lfoRateHz.toDouble()
        val lfoDepth = patch.lfoDepth.toDouble()
        val baseCut = patch.toneHz.toDouble()

        val dcCoef = exp(-TWO_PI * 22.0 / sr)
        var dcX = 0.0
        var dcY = 0.0
        var peak = 0.0

        for (i in 0 until totalFrames) {
            if ((i and 2047) == 0) checkCancelled()
            val t = i * dt
            val prog = (t / durationSec).coerceIn(0.0, 1.0)
            lfoPhase += TWO_PI * lfoRate * dt
            if (lfoPhase > TWO_PI) lfoPhase -= TWO_PI

            val lfoTri = 2.0 * abs(lfoPhase / PI - 1.0) - 1.0
            val lfoSin = sin(lfoPhase)
            val lfoSqRaw = if (lfoPhase < PI) 1.0 else -1.0
            lfoSqSmooth += (lfoSqRaw - lfoSqSmooth) * sqSmoothCoef

            // Compute instantaneous frequency first so PolyBLEP uses the exact phase step.
            val instHz: Double
            val ampEnv: Double
            var laserSweep = 0.0
            var zapDrop = 0.0
            var arcDrop = 0.0
            var relayDip = 1.0

            when (patch.style) {
                SfxStyle.LASER_BEAM -> {
                    laserSweep = exp(-t / (durationSec * 0.34).coerceAtLeast(0.025))
                    instHz = (fEnd + (fStart - fEnd) * laserSweep) * (1.0 + lfoSin * lfoDepth * 0.14)
                    ampEnv = (1.0 - prog).pow(0.7) * exp(-t / (durationSec * 0.85).coerceAtLeast(0.05))
                }
                SfxStyle.LASER_RAPID -> {
                    val rapidSub = (t * (3.0 / durationSec)) % 1.0
                    val burstAtk = (rapidSub / 0.035).coerceIn(0.0, 1.0)
                    val burstEnv = burstAtk * exp(-rapidSub * 4.2)
                    instHz = (fEnd + (fStart - fEnd) * exp(-rapidSub * 3.6)) * (1.0 + lfoSqSmooth * lfoDepth * 0.08)
                    ampEnv = burstEnv * (1.0 - prog * 0.35)
                }
                SfxStyle.ZAP_SNAP -> {
                    zapDrop = exp(-t / (durationSec * 0.16).coerceAtLeast(0.012))
                    instHz = fEnd + (fStart - fEnd) * zapDrop
                    ampEnv = exp(-t / (durationSec * 0.42).coerceAtLeast(0.022))
                }
                SfxStyle.ZAP_ARC -> {
                    arcDrop = exp(-t / (durationSec * 0.28).coerceAtLeast(0.02))
                    instHz = (fEnd + (fStart - fEnd) * arcDrop) * (1.0 + lfoSqSmooth * lfoDepth * 0.45)
                    ampEnv = (0.35 + 0.65 * abs(lfoSin)) * exp(-t / (durationSec * 0.58).coerceAtLeast(0.04))
                }
                SfxStyle.DUB_SIREN -> {
                    // Authentic Lickshot dub siren: square/tri modulation smoothed by analog portamento + subtle thermal drift
                    val rawMod = 0.5 + 0.5 * (lfoTri * 0.62 + lfoSqRaw * 0.38)
                    twoToneSmooth += (rawMod - twoToneSmooth) * dubSmoothCoef
                    val drift = 1.0 + 0.0018 * sin(t * TWO_PI * 0.65)
                    instHz = (fStart + (fEnd - fStart) * twoToneSmooth * (0.4 + 0.6 * lfoDepth)) * drift
                    ampEnv = (1.0 - (prog * prog * 0.35))
                }
                SfxStyle.ALARM_SIREN -> {
                    val mod = 0.5 + 0.5 * lfoSin
                    val spool = 0.94 + 0.06 * (1.0 - exp(-t / 0.045))
                    instHz = (fStart + (fEnd - fStart) * mod * (0.35 + 0.65 * lfoDepth)) * spool
                    ampEnv = 1.0 - prog * 0.20
                }
                SfxStyle.POLICE_SIREN -> {
                    // Classic sweeping police wail with subtle motor spool-up & twin-driver detune sheen
                    val wail = 0.5 + 0.5 * (lfoTri * 0.72 + lfoSin * 0.28)
                    val spool = 0.93 + 0.07 * (1.0 - exp(-t / 0.055))
                    instHz = (fStart + (fEnd - fStart) * wail * (0.45 + 0.55 * lfoDepth)) * spool
                    ampEnv = 1.0 - prog * 0.18
                }
                SfxStyle.AMBULANCE_SIREN -> {
                    // Classic European two-tone "pin-pon" with slight relay dip & anti-click portamento
                    val target = 0.5 + 0.5 * lfoSqRaw
                    val switching = abs(target - twoToneSmooth)
                    twoToneSmooth += (target - twoToneSmooth) * twoToneCoef
                    instHz = fStart + (fEnd - fStart) * twoToneSmooth * (0.50 + 0.50 * lfoDepth)
                    relayDip = (1.0 - switching * 0.24).coerceIn(0.72, 1.0)
                    ampEnv = relayDip * (1.0 - prog * 0.22)
                }
            }

            val safeHz = instHz.coerceIn(32.0, sr * 0.42)
            val inc = (safeHz * dt).coerceIn(1e-5, 0.42)

            val oscRaw: Double = when (patch.style) {
                SfxStyle.LASER_BEAM -> {
                    fmPhase += TWO_PI * (safeHz * 2.0) * dt
                    val fmIdx = 0.35 + 0.85 * laserSweep + 0.35 * lfoDepth
                    val subImpact = sin(subPhase * TWO_PI) * (1.0 - laserSweep) * 0.26
                    polyBlepSaw(phase, inc) * 0.48 + sin(phase * TWO_PI + sin(fmPhase) * fmIdx) * 0.38 + subImpact
                }
                SfxStyle.LASER_RAPID -> {
                    polyBlepSquare(phase, inc) * 0.55 + polyBlepSaw(phase, inc) * 0.45
                }
                SfxStyle.ZAP_SNAP -> {
                    fmPhase += TWO_PI * (safeHz * 3.17) * dt
                    val fmIdx = 0.9 + 1.8 * zapDrop + lfoDepth * 1.6
                    val nWhite = (rng.nextDouble() * 2.0 - 1.0) * noiseSrScale
                    val v3 = nWhite - arcLow
                    val v1 = arcSnapA1 * (arcBand + arcG * v3)
                    val v2 = arcLow + arcG * v1
                    arcBand = 2.0 * v1 - arcBand
                    arcLow = 2.0 * v2 - arcLow
                    if (!arcLow.isFinite() || !arcBand.isFinite()) {
                        arcLow = 0.0; arcBand = 0.0
                    }
                    val noise = v1 * exp(-t / 0.012) * 0.54
                    sin(phase * TWO_PI + sin(fmPhase) * fmIdx) * 0.72 + noise
                }
                SfxStyle.ZAP_ARC -> {
                    // Sample-rate-invariant stochastic micro-arc impulses; only broadband hiss scales with sqrt(sr/48k).
                    sparkEnv *= sparkDecay
                    if (rng.nextDouble() < sparkProb) {
                        sparkEnv = (0.55 + rng.nextDouble() * 0.45)
                        sparkSign = if (rng.nextBoolean()) 1.0 else -1.0
                    }
                    val hiss = (rng.nextDouble() * 2.0 - 1.0) * 0.16 * noiseSrScale
                    val nWhite = sparkSign * sparkEnv * 1.15 + hiss
                    val v3 = nWhite - arcLow
                    val v1 = arcSparkA1 * (arcBand + arcG * v3)
                    val v2 = arcLow + arcG * v1
                    arcBand = 2.0 * v1 - arcBand
                    arcLow = 2.0 * v2 - arcLow
                    if (!arcLow.isFinite() || !arcBand.isFinite()) {
                        arcLow = 0.0; arcBand = 0.0
                    }
                    val crackle = v1 * (0.42 + 0.44 * lfoDepth)
                    polyBlepSquare(phase, inc) * 0.54 + crackle * 0.52
                }
                SfxStyle.DUB_SIREN -> {
                    polyBlepSquare(phase, inc) * 0.52 + polyBlepSaw(phase, inc) * 0.28 + sin(phase * TWO_PI) * 0.20
                }
                SfxStyle.ALARM_SIREN -> {
                    polyBlepSaw(phase, inc) * 0.55 + polyBlepSquare(phase, inc) * 0.45
                }
                SfxStyle.POLICE_SIREN -> {
                    val dInc = (inc * 1.0035).coerceIn(1e-5, 0.42)
                    polyBlepSaw(phase, inc) * 0.38 + polyBlepSaw(detunePhase, dInc) * 0.22 +
                        polyBlepSquare(phase, inc) * 0.30 + sin(phase * TWO_PI) * 0.10
                }
                SfxStyle.AMBULANCE_SIREN -> {
                    polyBlepSquare(phase, inc) * 0.56 + polyBlepSaw(phase, inc) * 0.30 + sin(phase * TWO_PI) * 0.14
                }
            }

            phase += inc
            if (phase >= 1.0) phase -= phase.toInt()
            subPhase += inc * 0.5
            if (subPhase >= 1.0) subPhase -= subPhase.toInt()
            if (patch.style == SfxStyle.POLICE_SIREN) {
                detunePhase += inc * 1.0035
                if (detunePhase >= 1.0) detunePhase -= detunePhase.toInt()
            }
            if (fmPhase > TWO_PI * 1024.0) fmPhase -= TWO_PI * 1024.0

            // Warm asymmetric preamp drive BEFORE speaker/tone roll-off so harmonics stay smooth.
            val driven = if (patch.drive > 0.01f) {
                (tanh(oscRaw * driveAmt + driveBias) - driveBiasTanh) / driveNorm
            } else oscRaw

            // Zero-delay-feedback (TPT) 12 dB SVF with transient filter ping on lasers/zaps.
            val envBoost = when (patch.style) {
                SfxStyle.LASER_BEAM -> 1.0 + 0.65 * laserSweep
                SfxStyle.ZAP_SNAP -> 1.0 + 0.85 * zapDrop
                SfxStyle.ZAP_ARC -> 1.0 + 0.45 * arcDrop
                else -> 1.0
            }
            val cutHz = (baseCut * envBoost * (0.38 + 0.62 * (safeHz / 1800.0).coerceIn(0.15, 2.2))).coerceIn(240.0, sr * 0.44)
            val g = tan(PI * cutHz / sr).coerceIn(0.005, 5.0)
            val a1 = 1.0 / (1.0 + g * (g + k))
            val v3 = driven - low
            val v1 = a1 * (band + g * v3)
            val v2 = low + g * v1
            band = 2.0 * v1 - band
            low = 2.0 * v2 - low
            if (!low.isFinite() || !band.isFinite()) {
                low = 0.0; band = 0.0
            }
            var filtered = if (patch.style == SfxStyle.ZAP_SNAP || patch.style == SfxStyle.ZAP_ARC) {
                v2 * 0.65 + v1 * 0.45
            } else v2

            if (isSiren) {
                val hp = sirenHpfCoef * (hpfY + filtered - hpfX)
                if (hp.isFinite()) {
                    hpfX = filtered; hpfY = hp
                    filtered = hp
                } else {
                    hpfX = 0.0; hpfY = 0.0
                }
                val h1v3 = filtered - hornLow
                val h1v1 = hornA1 * (hornBand + hornG * h1v3)
                val h1v2 = hornLow + hornG * h1v1
                hornBand = 2.0 * h1v1 - hornBand
                hornLow = 2.0 * h1v2 - hornLow
                if (!hornLow.isFinite() || !hornBand.isFinite()) {
                    hornLow = 0.0; hornBand = 0.0
                }
                val h2v3 = filtered - horn2Low
                val h2v1 = horn2A1 * (horn2Band + horn2G * h2v3)
                val h2v2 = horn2Low + horn2G * h2v1
                horn2Band = 2.0 * h2v1 - horn2Band
                horn2Low = 2.0 * h2v2 - horn2Low
                if (!horn2Low.isFinite() || !horn2Band.isFinite()) {
                    horn2Low = 0.0; horn2Band = 0.0
                }
                filtered += h1v1 * 0.34 + h2v1 * 0.22
                // Subtle horn compression driver saturation glues twin-formant peaks.
                filtered = tanh(filtered * 1.18) / 1.18
            }

            val rawDc = filtered - dcX + dcCoef * dcY
            val dc = if (rawDc.isFinite()) {
                dcX = filtered; dcY = rawDc; rawDc
            } else {
                dcX = 0.0; dcY = 0.0; 0.0
            }
            var edge = 1.0
            if (i < fadeIn) {
                edge *= 0.5 - 0.5 * cos(PI * i.toDouble() / fadeIn)
            }
            val rem = totalFrames - 1 - i
            if (rem < fadeOut) {
                edge *= 0.5 - 0.5 * cos(PI * rem.toDouble() / fadeOut)
            }
            val rawOut = dc * ampEnv * edge
            val out = if (patch.style == SfxStyle.ZAP_ARC) tanh(rawOut * 1.25) / 1.25 else rawOut
            if (out.isFinite()) {
                buf[i] = out.toFloat()
                val a = abs(out)
                if (a > peak) peak = a
            }
        }
        if (peak > 1e-5) {
            val scale = (0.88 * velNorm * patch.level / peak).toFloat()
            for (i in buf.indices) buf[i] *= scale
        }
        return buf
    }

    private fun polyBlepSaw(t: Double, dt: Double): Double {
        var y = 2.0 * t - 1.0
        if (t < dt) {
            val x = t / dt
            y -= (x + x - x * x - 1.0)
        } else if (t > 1.0 - dt) {
            val x = (t - 1.0) / dt
            y -= (x * x + x + x + 1.0)
        }
        return y
    }

    private fun polyBlepSquare(t: Double, dt: Double): Double {
        var y = if (t < 0.5) 1.0 else -1.0
        if (t < dt) {
            val x = t / dt
            y += (x + x - x * x - 1.0)
        } else if (t > 1.0 - dt) {
            val x = (t - 1.0) / dt
            y += (x * x + x + x + 1.0)
        }
        val t2 = if (t >= 0.5) t - 0.5 else t + 0.5
        if (t2 < dt) {
            val x = t2 / dt
            y -= (x + x - x * x - 1.0)
        } else if (t2 > 1.0 - dt) {
            val x = (t2 - 1.0) / dt
            y -= (x * x + x + x + 1.0)
        }
        return y
    }
}
