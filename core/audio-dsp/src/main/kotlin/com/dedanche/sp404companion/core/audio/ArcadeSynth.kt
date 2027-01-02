package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Procedural retro arcade & video-game sound effects engine for `[FX2]` inside `[PG4]`.
 * Pure-JVM, dry one-shots (PolyBLEP pulse/saw/triangle + sample-rate-invariant LFSR noise + DAC bitcrush).
 */
enum class ArcadeStyle(
    val shortLabel: String,
    val displayName: String,
    val defaultFreqHz: Float,
    val defaultDecayMs: Float,
    val defaultArpRateHz: Float,
    val defaultDuty: Float,
    val defaultBits: Int,
    val defaultToneHz: Float,
    val defaultNoiseMix: Float,
    val defaultDrive: Float
) {
    COIN_PICKUP("COI", "8b Coin", 988f, 320f, 14.0f, 0.25f, 5, 6800f, 0.0f, 0.20f),
    JUMP_BOING("JMP", "8b Jump", 220f, 240f, 30.0f, 0.25f, 5, 5200f, 0.0f, 0.22f),
    POWER_UP("PWR", "8b Power-Up", 392f, 520f, 18.0f, 0.25f, 5, 6400f, 0.06f, 0.22f),
    ONE_UP("1UP", "8b 1-Up", 523f, 680f, 10.5f, 0.125f, 5, 7000f, 0.0f, 0.18f),
    EXPLOSION_8BIT("EXP", "8b Boom", 150f, 560f, 28.0f, 0.50f, 4, 2900f, 0.92f, 0.48f),
    HIT_DAMAGE("HIT", "8b Hit", 320f, 175f, 38.0f, 0.50f, 4, 3400f, 0.58f, 0.40f),
    MENU_BLIP("BLP", "8b Blip", 880f, 88f, 26.0f, 0.125f, 6, 7800f, 0.0f, 0.14f),
    GAME_OVER("OVR", "8b Over", 523f, 880f, 5.5f, 0.50f, 5, 3900f, 0.0f, 0.28f),
    WARP_PIPE("WRP", "8b Warp", 440f, 620f, 12.0f, 0.25f, 5, 4800f, 0.08f, 0.26f),
    SCORE_DING("DNG", "8b Score", 1047f, 280f, 24.0f, 0.125f, 6, 8200f, 0.0f, 0.16f)
}

enum class ArcadeGenre(
    val shortLabel: String,
    val label: String,
    val styles: List<ArcadeStyle>
) {
    ANY("Any", "Any 8-Bit (Mix)", ArcadeStyle.entries),
    ACTION("Action", "Coin, Jump & Warp", listOf(ArcadeStyle.COIN_PICKUP, ArcadeStyle.JUMP_BOING, ArcadeStyle.POWER_UP, ArcadeStyle.ONE_UP, ArcadeStyle.WARP_PIPE)),
    COMBAT("Combat", "Boom, Hit & Warp", listOf(ArcadeStyle.EXPLOSION_8BIT, ArcadeStyle.HIT_DAMAGE, ArcadeStyle.WARP_PIPE)),
    SYSTEM("System", "Blip, Score & Over", listOf(ArcadeStyle.MENU_BLIP, ArcadeStyle.SCORE_DING, ArcadeStyle.COIN_PICKUP, ArcadeStyle.ONE_UP, ArcadeStyle.GAME_OVER));

    fun suggestedBpm(): Int = ArcadeSynth.BPM
}

data class ArcadePatch(
    val style: ArcadeStyle = ArcadeStyle.COIN_PICKUP,
    val freqHz: Float = style.defaultFreqHz,
    val decayMs: Float = style.defaultDecayMs,
    val arpRateHz: Float = style.defaultArpRateHz,
    val duty: Float = style.defaultDuty,
    val bits: Int = style.defaultBits,
    val toneHz: Float = style.defaultToneHz,
    val noiseMix: Float = style.defaultNoiseMix,
    val drive: Float = style.defaultDrive,
    val level: Float = 0.92f,
    val seed: Int = 1,
    val bpm: Int = ArcadeSynth.BPM
) {
    fun validated(): ArcadePatch {
        fun finite(v: Float, fallback: Float, lo: Float, hi: Float): Float =
            (if (v.isFinite()) v else fallback).coerceIn(lo, hi)
        return copy(
            freqHz = finite(freqHz, style.defaultFreqHz, 65f, 4800f),
            decayMs = finite(decayMs, style.defaultDecayMs, 35f, 1600f),
            arpRateHz = finite(arpRateHz, style.defaultArpRateHz, 3f, 60f),
            duty = finite(duty, style.defaultDuty, 0.125f, 0.75f),
            bits = bits.coerceIn(3, 12),
            toneHz = finite(toneHz, style.defaultToneHz, 450f, 14000f),
            noiseMix = finite(noiseMix, style.defaultNoiseMix, 0f, 1f),
            drive = finite(drive, style.defaultDrive, 0f, 1f),
            level = finite(level, 0.92f, 0.08f, 1f),
            bpm = bpm.coerceIn(60, 180)
        )
    }

    fun formattedName(): String = "${style.shortLabel} ${freqHz.toInt()}HZ"
}

object ArcadeSynth {
    const val TAB = 36
    const val BPM = 120
    const val GENRE = "ARC"
    const val SAMPLE_RATE = DrumSynth.SAMPLE_RATE
    private const val TWO_PI = 2.0 * PI

    private val powerUpSemis = intArrayOf(0, 4, 7, 12, 16, 19)
    private val oneUpSemis = intArrayOf(4, 7, 16, 12, 14, 19)
    private val gameOverSemis = intArrayOf(0, -1, -2, -3)

    fun resolveGenre(genre: ArcadeGenre, random: Random): ArcadeGenre {
        if (genre != ArcadeGenre.ANY) return genre
        val concrete = ArcadeGenre.entries.filter { it != ArcadeGenre.ANY }
        return concrete[random.nextInt(concrete.size)]
    }

    fun generateKit(
        genre: ArcadeGenre,
        rootNote: Int,
        @Suppress("UNUSED_PARAMETER") scale: MusicalScale,
        random: Random,
        @Suppress("UNUSED_PARAMETER") activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val rootFactor = 2.0.pow((((rootNote - 42).coerceIn(-12, 24)) / 12.0)).toFloat()
        val stylePlan: List<ArcadeStyle> = when (genre) {
            ArcadeGenre.ANY -> listOf(
                ArcadeStyle.COIN_PICKUP, ArcadeStyle.COIN_PICKUP,
                ArcadeStyle.JUMP_BOING, ArcadeStyle.JUMP_BOING,
                ArcadeStyle.POWER_UP, ArcadeStyle.POWER_UP,
                ArcadeStyle.ONE_UP,
                ArcadeStyle.EXPLOSION_8BIT, ArcadeStyle.EXPLOSION_8BIT,
                ArcadeStyle.HIT_DAMAGE, ArcadeStyle.HIT_DAMAGE,
                ArcadeStyle.MENU_BLIP, ArcadeStyle.SCORE_DING, ArcadeStyle.SCORE_DING,
                ArcadeStyle.WARP_PIPE, ArcadeStyle.GAME_OVER
            )
            else -> List(16) { idx -> genre.styles[idx % genre.styles.size] }
        }
        return List(16) { index ->
            checkCancelled()
            val style = stylePlan[index]
            val freqVar = (0.76f + random.nextFloat() * 0.56f) * rootFactor.coerceIn(0.65f, 1.55f)
            val dutyChoices = floatArrayOf(0.125f, 0.25f, 0.50f, 0.75f)
            val rawDuty = if (index % 2 == 0) style.defaultDuty else dutyChoices[random.nextInt(dutyChoices.size)]
            val rawPatch = ArcadePatch(
                style = style,
                freqHz = (style.defaultFreqHz * freqVar).coerceIn(75f, 4400f),
                decayMs = (style.defaultDecayMs * (0.76f + random.nextFloat() * 0.52f)).coerceIn(40f, 1500f),
                arpRateHz = (style.defaultArpRateHz * (0.78f + random.nextFloat() * 0.48f)).coerceIn(3.5f, 56f),
                duty = rawDuty,
                bits = (style.defaultBits + random.nextInt(-1, 2)).coerceIn(3, 12),
                toneHz = (style.defaultToneHz * (0.78f + random.nextFloat() * 0.40f)).coerceIn(550f, 13000f),
                noiseMix = (style.defaultNoiseMix + (random.nextFloat() - 0.5f) * 0.16f).coerceIn(0f, 1f),
                drive = (style.defaultDrive + (random.nextFloat() - 0.5f) * 0.18f).coerceIn(0f, 0.88f),
                level = 0.92f,
                seed = random.nextInt(1, Int.MAX_VALUE),
                bpm = BPM
            ).validated()
            val patch = ArcadeCalibration.apply(rawPatch)
            KitPad(
                padIndex = index,
                name = patch.formattedName(),
                pcm = ShortArray(0),
                arcadePatch = patch
            )
        }
    }

    fun render(
        patch: ArcadePatch,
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
        rawPatch: ArcadePatch,
        sampleRate: Int = SAMPLE_RATE,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): FloatArray {
        val patch = rawPatch.validated()
        val sr = sampleRate.coerceIn(16_000, 192_000)
        val dt = 1.0 / sr
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75).coerceIn(0.08, 1.0)
        val totalMs = (patch.decayMs * 1.12 + 24.0).coerceIn(50.0, 1850.0)
        val totalFrames = (sr * totalMs / 1000.0).toInt().coerceIn(512, sr * 2)
        val buf = FloatArray(totalFrames)
        val durationSec = totalFrames * dt

        val baseHz = patch.freqHz.toDouble()
        val arpRate = patch.arpRateHz.toDouble()
        val duty = patch.duty.toDouble().coerceIn(0.125, 0.75)
        val noiseMix = patch.noiseMix.toDouble().coerceIn(0.0, 1.0)
        val quantLevels = (1 shl (patch.bits - 1)).toDouble().coerceAtLeast(4.0)
        val driveAmt = 1.0 + patch.drive.toDouble() * 3.4
        val driveNorm = tanh(driveAmt)

        val usesLfsr = patch.style == ArcadeStyle.POWER_UP ||
            patch.style == ArcadeStyle.EXPLOSION_8BIT ||
            patch.style == ArcadeStyle.HIT_DAMAGE ||
            patch.style == ArcadeStyle.WARP_PIPE
        // Authentic 15-bit / 7-bit short-mode LFSR noise register (clocked continuously by dt for SR invariance).
        val shortMode = (patch.style == ArcadeStyle.EXPLOSION_8BIT && (patch.seed and 1) == 0) ||
            patch.style == ArcadeStyle.HIT_DAMAGE
        var lfsr = (patch.seed and if (shortMode) 0x7F else 0x7FFF).let { if (it == 0) 0x5A else it }
        // 11-bit timer-period divider simulation (authentic NES/APU frequency stepping at bits <= 8).
        val useDivider = patch.bits <= 8
        val apuClock = 1_789_773.0 / 16.0
        fun apuHz(raw: Double): Double {
            val clamped = raw.coerceIn(36.0, sr * 0.42)
            if (!useDivider) return clamped
            val period = (apuClock / clamped).toInt().coerceIn(8, 2047)
            return (apuClock / period).coerceIn(36.0, sr * 0.42)
        }
        var lfsrPhase = 0.0
        var lfsrSample = 1.0
        var phase = 0.0
        var subPhase = 0.0
        var vibPhase = 0.0
        var envSmooth = 1.0
        var low = 0.0
        var band = 0.0
        var dcX = 0.0
        var dcY = 0.0
        val dcCoef = exp(-TWO_PI * 24.0 / sr)
        val envClickCoef = 1.0 - exp(-TWO_PI * 280.0 / sr)
        val fadeIn = (sr * 0.0015).toInt().coerceAtLeast(1)
        val fadeOut = (sr * 0.012).toInt().coerceAtLeast(18)
        val k = when (patch.style) {
            ArcadeStyle.EXPLOSION_8BIT, ArcadeStyle.HIT_DAMAGE -> 0.62
            ArcadeStyle.POWER_UP, ArcadeStyle.ONE_UP -> 0.72
            else -> 0.86
        }
        val baseCut = patch.toneHz.toDouble()
        var peak = 0.0

        for (i in 0 until totalFrames) {
            if ((i and 2047) == 0) checkCancelled()
            val t = i * dt
            val prog = (t / durationSec).coerceIn(0.0, 1.0)
            val tickPos = t * arpRate
            val stepIdx = floor(tickPos).toInt()
            val stepFrac = tickPos - stepIdx

            // Classic arcade register note-retrigger punch at each arpeggio boundary.
            val stepAtk = (stepFrac / 0.045).coerceIn(0.62, 1.0)
            val instHz: Double
            val ampEnv: Double
            val oscRaw: Double
            val lfsrHz: Double

            when (patch.style) {
                ArcadeStyle.COIN_PICKUP -> {
                    // Classic dual-note arcade coin: short root chirp then sparkling +5 semitone ring.
                    val noteMult = if (prog < 0.22) 1.0 else 1.33483985 // +5 st (B5 -> E6)
                    instHz = apuHz(baseHz * noteMult)
                    val clickEnv = exp(-t / 0.008)
                    val ringPing = if (prog >= 0.22) 1.0 + 0.14 * exp(-((prog - 0.22) / 0.045)) else 1.0
                    val tailEnv = if (prog < 0.22) 1.0 else exp(-((prog - 0.22) / 0.78) * 3.4)
                    ampEnv = ((0.90 * tailEnv * ringPing) + 0.08 * clickEnv).coerceIn(0.0, 1.0)
                    lfsrHz = 9000.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = polyBlepPulse(phase, inc, duty) * 0.78 + sin(phase * TWO_PI * 2.0) * 0.16 * clickEnv +
                        nesTriangle(subPhase, inc * 0.5) * 0.12
                }
                ArcadeStyle.JUMP_BOING -> {
                    // Stepped/quantized rising pitch curve mimicking NES/GameBoy jump tick register.
                    val qProg = (floor(prog * 14.0) / 14.0)
                    val curve = qProg.pow(0.72)
                    instHz = apuHz(baseHz * (1.0 + curve * 1.95))
                    ampEnv = (1.0 - prog * prog * 0.82).coerceIn(0.0, 1.0)
                    lfsrHz = 6000.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = polyBlepPulse(phase, inc, duty) * 0.62 + nesTriangle(phase, inc) * 0.38
                }
                ArcadeStyle.POWER_UP -> {
                    val isLastHeld = stepIdx >= powerUpSemis.lastIndex
                    val idx = stepIdx.coerceIn(0, powerUpSemis.lastIndex)
                    val semi = powerUpSemis[idx]
                    val microGlide = if (isLastHeld) 1.0 else 1.0 + 0.08 * exp(-stepFrac * 8.0)
                    instHz = apuHz(baseHz * 2.0.pow(semi / 12.0) * microGlide)
                    val gate = if (isLastHeld) 1.0 else (1.0 - stepFrac * 0.28).coerceIn(0.25, 1.0) * stepAtk
                    ampEnv = gate * (1.0 - prog * 0.62).coerceIn(0.0, 1.0)
                    lfsrHz = 7200.0 * (1.0 + prog * 0.5)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    // Classic C64/GameBoy evolving pulse-width sweep during power-up arp.
                    val sweepDuty = (duty * 0.65 + prog * 0.28).coerceIn(0.125, 0.75)
                    oscRaw = polyBlepPulse(phase, inc, sweepDuty) * 0.68 + polyBlepSaw(phase, inc) * 0.22 +
                        lfsrSample * noiseMix * 0.35
                }
                ArcadeStyle.ONE_UP -> {
                    val isLastHeld = stepIdx >= oneUpSemis.lastIndex
                    val idx = stepIdx.coerceIn(0, oneUpSemis.lastIndex)
                    val semi = oneUpSemis[idx]
                    instHz = apuHz(baseHz * 2.0.pow(semi / 12.0))
                    val gate = if (isLastHeld) {
                        (1.0 - prog).coerceIn(0.0, 1.0).pow(0.45)
                    } else {
                        (1.0 - (stepFrac * 0.45)).coerceIn(0.20, 1.0) * stepAtk
                    }
                    ampEnv = gate * (1.0 - prog * 0.28)
                    lfsrHz = 8400.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = polyBlepPulse(phase, inc, duty) * 0.72 + nesTriangle(subPhase, inc * 0.5) * 0.28
                }
                ArcadeStyle.EXPLOSION_8BIT -> {
                    // Authentic clocked LFSR noise crunch sweeping down in clock rate + cabinet sub-bass thump.
                    val drop = exp(-prog * 3.1)
                    instHz = apuHz((baseHz * (0.35 + 1.45 * drop)).coerceIn(36.0, 900.0))
                    lfsrHz = (900.0 + 13500.0 * drop).coerceIn(280.0, sr * 0.42)
                    val burst = 0.72 + 0.28 * exp(-t * 28.0)
                    ampEnv = (1.0 - prog).pow(1.25) * burst
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    val pop = (lfsrSample * 0.55 + 0.45 * sin(t * TWO_PI * 1900.0)) * exp(-t / 0.0025) * 0.26
                    val bodyTone = (sin(phase * TWO_PI) * 0.70 + sin(subPhase * TWO_PI) * 0.42) * exp(-prog * 3.2) * (1.0 - noiseMix * 0.48)
                    val noise = lfsrSample * (0.45 + 0.55 * noiseMix)
                    oscRaw = noise * 0.78 + bodyTone * 0.50 + polyBlepSquare(phase, inc) * 0.12 * drop + pop
                }
                ArcadeStyle.HIT_DAMAGE -> {
                    val drop = exp(-t / (durationSec * 0.26).coerceAtLeast(0.015))
                    instHz = apuHz((baseHz * (0.28 + 1.15 * drop)).coerceIn(45.0, 2400.0))
                    lfsrHz = (1600.0 + 8200.0 * drop).coerceIn(350.0, sr * 0.42)
                    ampEnv = exp(-prog * 3.2)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    val impactBurst = exp(-t / 0.032)
                    val pop = (lfsrSample * 0.50 + 0.50 * sin(t * TWO_PI * 2200.0)) * exp(-t / 0.0022) * 0.22
                    oscRaw = polyBlepPulse(phase, inc, duty) * (1.0 - noiseMix * 0.46) +
                        lfsrSample * (0.26 + 0.56 * noiseMix) * impactBurst + pop
                }
                ArcadeStyle.MENU_BLIP -> {
                    val stepMult = if (prog < 0.35) 1.0 else 1.25992105 // +4 st major third crisp blip
                    instHz = apuHz(baseHz * stepMult)
                    ampEnv = (1.0 - prog).pow(0.85)
                    lfsrHz = 10000.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = polyBlepPulse(phase, inc, duty) * 0.72 + sin(phase * TWO_PI) * 0.28
                }
                ArcadeStyle.GAME_OVER -> {
                    val isLastHeld = stepIdx >= gameOverSemis.lastIndex
                    val idx = stepIdx.coerceIn(0, gameOverSemis.lastIndex)
                    val semi = gameOverSemis[idx]
                    val holdFrac = if (isLastHeld) (tickPos - gameOverSemis.lastIndex).coerceAtLeast(0.0) else 0.0
                    vibPhase += TWO_PI * 5.8 * dt
                    if (vibPhase > TWO_PI) vibPhase -= TWO_PI
                    val droop = if (isLastHeld) (1.0 - (holdFrac * 0.06).coerceAtMost(0.16) + sin(vibPhase) * 0.022) else 1.0
                    instHz = apuHz(baseHz * 2.0.pow(semi / 12.0) * droop)
                    val gate = if (isLastHeld) {
                        (1.0 - prog * 0.65).coerceIn(0.0, 1.0)
                    } else {
                        (1.0 - stepFrac * 0.24).coerceIn(0.45, 1.0) * stepAtk
                    }
                    ampEnv = gate * (1.0 - prog * 0.35)
                    lfsrHz = 4200.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = polyBlepPulse(phase, inc, duty) * 0.60 + nesTriangle(phase, inc) * 0.28 +
                        nesTriangle(subPhase, inc * 0.5) * 0.16
                }
                ArcadeStyle.WARP_PIPE -> {
                    // Classic 8-bit 3-cycle descending warp-pipe bounce with hollow duty sweep.
                    val warpSub = (prog * 3.0) % 1.0
                    val qWarp = floor(warpSub * 10.0) / 10.0
                    val warpAtk = (warpSub / 0.04).coerceIn(0.55, 1.0)
                    instHz = apuHz(baseHz * (1.35 - 0.88 * qWarp))
                    ampEnv = warpAtk * (1.0 - warpSub * 0.22) * (1.0 - prog * 0.28)
                    lfsrHz = 2800.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    val pipeDuty = (duty * (0.75 + 0.28 * warpSub)).coerceIn(0.125, 0.75)
                    oscRaw = polyBlepPulse(phase, inc, pipeDuty) * 0.70 + nesTriangle(subPhase, inc * 0.5) * 0.24 +
                        lfsrSample * noiseMix * 0.22
                }
                ArcadeStyle.SCORE_DING -> {
                    // Crisp 8-bit score/item chime with fast +7 / +12 st chip arpeggio.
                    val semi = when (stepIdx % 3) { 0 -> 0; 1 -> 7; else -> 12 }
                    instHz = apuHz(baseHz * 2.0.pow(semi / 12.0))
                    ampEnv = exp(-prog * 3.4) * stepAtk
                    lfsrHz = 9600.0
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = polyBlepPulse(phase, inc, duty) * 0.76 + nesTriangle(phase, inc) * 0.24
                }
            }

            // Authentic NES/GameBoy 4-bit stepped volume envelope with subtle anti-click slew.
            val envStep = (floor(ampEnv.coerceIn(0.0, 1.0) * 15.0 + 0.5) / 15.0)
            envSmooth = if (i == 0) envStep else envSmooth + (envStep - envSmooth) * envClickCoef

            // True 7-bit short-mode (metallic) or 15-bit long-mode LFSR clocked in time (only when used).
            if (usesLfsr) {
                lfsrPhase += lfsrHz * dt
                while (lfsrPhase >= 1.0) {
                    lfsrPhase -= 1.0
                    if (shortMode) {
                        val tap = ((lfsr shr 0) xor (lfsr shr 1)) and 1
                        lfsr = ((lfsr shr 1) or (tap shl 6)) and 0x7F
                    } else {
                        val tap = ((lfsr shr 0) xor (lfsr shr 1)) and 1
                        lfsr = ((lfsr shr 1) or (tap shl 14)) and 0x7FFF
                    }
                    lfsrSample = if ((lfsr and 1) == 1) 1.0 else -1.0
                }
            }

            val safeHz = instHz.coerceIn(36.0, sr * 0.42)
            val inc = (safeHz * dt).coerceIn(1e-5, 0.42)
            phase += inc
            if (phase >= 1.0) phase -= phase.toInt()
            subPhase += inc * 0.5
            if (subPhase >= 1.0) subPhase -= subPhase.toInt()

            // Authentic retro DAC amplitude quantization (bitcrush).
            val crushed = if (patch.bits < 12) {
                floor(oscRaw * quantLevels + 0.5) / quantLevels
            } else oscRaw

            val driven = if (patch.drive > 0.01f) tanh(crushed * driveAmt) / driveNorm else crushed
            // Zero-delay-feedback (TPT) 12 dB SVF with directional brightness motion.
            val cutMotion = when (patch.style) {
                ArcadeStyle.POWER_UP -> 0.68 + prog * 0.62
                ArcadeStyle.GAME_OVER -> 1.0 - prog * 0.44
                ArcadeStyle.EXPLOSION_8BIT -> 0.55 + 0.75 * exp(-prog * 2.6)
                else -> 1.0
            }
            val cutHz = (baseCut * cutMotion * (0.45 + 0.55 * (safeHz / 1200.0).coerceIn(0.25, 2.0))).coerceIn(260.0, sr * 0.44)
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
            val rawDc = v2 - dcX + dcCoef * dcY
            val dc = if (rawDc.isFinite()) {
                dcX = v2; dcY = rawDc; rawDc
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
            val rawOut = dc * envSmooth * edge
            val out = if (patch.style == ArcadeStyle.EXPLOSION_8BIT || patch.style == ArcadeStyle.HIT_DAMAGE) {
                tanh(rawOut * 1.22) / 1.22
            } else rawOut
            if (out.isFinite()) {
                buf[i] = out.toFloat()
                val a = abs(out)
                if (a > peak) peak = a
            }
        }
        if (peak > 1e-5) {
            val scale = (0.86 * velNorm * patch.level / peak).toFloat()
            for (i in buf.indices) buf[i] *= scale
        }
        return buf
    }

    private fun polyBlep(t: Double, dt: Double): Double = when {
        t < dt -> {
            val x = t / dt
            x + x - x * x - 1.0
        }
        t > 1.0 - dt -> {
            val x = (t - 1.0) / dt
            x * x + x + x + 1.0
        }
        else -> 0.0
    }

    private fun polyBlepSaw(t: Double, dt: Double): Double = (2.0 * t - 1.0) - polyBlep(t, dt)

    private fun polyBlepSquare(t: Double, dt: Double): Double = polyBlepPulse(t, dt, 0.5)

    private fun polyBlepPulse(t: Double, dt: Double, duty: Double): Double {
        var y = if (t < duty) 1.0 else -1.0
        y += polyBlep(t, dt)
        val t2 = t - duty + if (t < duty) 1.0 else 0.0
        y -= polyBlep(t2, dt)
        return y
    }

    /** Authentic 32-step (16-level) NES triangle DAC staircase, smoothed softly near Nyquist. */
    private fun nesTriangle(t: Double, dt: Double): Double {
        val step = (floor(t * 32.0).toInt()) and 31
        val level = if (step < 16) step else 31 - step
        val stair = (level / 7.5) - 1.0
        val aliasMix = ((dt - 0.08) / 0.24).coerceIn(0.0, 0.65)
        // Match phase with stair (-1 at t=0, 0 at 0.25, +1 at 0.5, 0 at 0.75) using -cos instead of sin.
        return if (aliasMix > 0.0) stair * (1.0 - aliasMix) + (-cos(t * TWO_PI)) * aliasMix else stair
    }
}
