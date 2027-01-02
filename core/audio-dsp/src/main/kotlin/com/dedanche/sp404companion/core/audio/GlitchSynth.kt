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
 * Procedural Glitch, Data & Modem sound effects engine for `[FX3]` inside `[PG4]`.
 * Pure-JVM, dry one-shots (Bell FSK modem, stutter/S&H decimation, CRT flyback, servo seeks,
 * packet bursts, error chimes) with TPT SVF and strict 48/96 kHz timing invariance.
 */
enum class GlitchStyle(
    val shortLabel: String,
    val displayName: String,
    val defaultFreqHz: Float,
    val defaultDecayMs: Float,
    val defaultRateHz: Float,
    val defaultCrush: Float,
    val defaultBits: Int,
    val defaultToneHz: Float,
    val defaultNoiseMix: Float,
    val defaultDrive: Float
) {
    BIT_STUTTER("STT", "Bit Stutter", 360f, 320f, 26f, 0.58f, 6, 4800f, 0.25f, 0.34f),
    MODEM_FSK("FSK", "Modem FSK", 1270f, 620f, 48f, 0.14f, 8, 5200f, 0.08f, 0.20f),
    CRT_ZAP("CRT", "CRT Flyback", 4200f, 280f, 60f, 0.22f, 7, 8600f, 0.42f, 0.30f),
    DATA_BURST("DAT", "Data Burst", 1680f, 360f, 54f, 0.28f, 7, 6800f, 0.18f, 0.24f),
    STATIC_SLICE("STC", "Static Slice", 980f, 260f, 32f, 0.65f, 5, 6200f, 0.90f, 0.42f),
    ERROR_CHIME("ERR", "Error Chime", 660f, 340f, 10f, 0.08f, 9, 4400f, 0.04f, 0.18f),
    SERVO_WHIRR("SRV", "Servo Seek", 520f, 420f, 36f, 0.24f, 8, 4600f, 0.22f, 0.28f),
    RADAR_BEEP("RDR", "Telemetry", 1840f, 220f, 18f, 0.06f, 10, 7400f, 0.05f, 0.14f)
}

enum class GlitchGenre(
    val shortLabel: String,
    val label: String,
    val styles: List<GlitchStyle>
) {
    ANY("Any", "Any Glitch (Mix)", GlitchStyle.entries),
    GLITCH("Glitch", "Stutter, Static & CRT", listOf(GlitchStyle.BIT_STUTTER, GlitchStyle.STATIC_SLICE, GlitchStyle.SERVO_WHIRR, GlitchStyle.CRT_ZAP)),
    MODEM("Modem", "FSK, Data & Radar", listOf(GlitchStyle.MODEM_FSK, GlitchStyle.DATA_BURST, GlitchStyle.RADAR_BEEP)),
    SYSTEM("System", "Error, CRT & Servo", listOf(GlitchStyle.ERROR_CHIME, GlitchStyle.RADAR_BEEP, GlitchStyle.CRT_ZAP, GlitchStyle.SERVO_WHIRR));

    fun suggestedBpm(): Int = GlitchSynth.BPM
}

data class GlitchPatch(
    val style: GlitchStyle = GlitchStyle.MODEM_FSK,
    val freqHz: Float = style.defaultFreqHz,
    val decayMs: Float = style.defaultDecayMs,
    val rateHz: Float = style.defaultRateHz,
    val crush: Float = style.defaultCrush,
    val bits: Int = style.defaultBits,
    val toneHz: Float = style.defaultToneHz,
    val noiseMix: Float = style.defaultNoiseMix,
    val drive: Float = style.defaultDrive,
    val level: Float = 0.92f,
    val seed: Int = 1,
    val bpm: Int = GlitchSynth.BPM
) {
    fun validated(): GlitchPatch {
        fun finite(v: Float, fallback: Float, lo: Float, hi: Float): Float =
            (if (v.isFinite()) v else fallback).coerceIn(lo, hi)
        return copy(
            freqHz = finite(freqHz, style.defaultFreqHz, 80f, 8000f),
            decayMs = finite(decayMs, style.defaultDecayMs, 40f, 1600f),
            rateHz = finite(rateHz, style.defaultRateHz, 4f, 90f),
            crush = finite(crush, style.defaultCrush, 0f, 1f),
            bits = bits.coerceIn(3, 12),
            toneHz = finite(toneHz, style.defaultToneHz, 400f, 14000f),
            noiseMix = finite(noiseMix, style.defaultNoiseMix, 0f, 1f),
            drive = finite(drive, style.defaultDrive, 0f, 1f),
            level = finite(level, 0.92f, 0.08f, 1f),
            bpm = bpm.coerceIn(60, 180)
        )
    }

    fun formattedName(): String = "${style.shortLabel} ${freqHz.toInt()}HZ"
}

object GlitchSynth {
    const val TAB = 37
    const val BPM = 120
    const val GENRE = "GLT"
    const val SAMPLE_RATE = DrumSynth.SAMPLE_RATE
    private const val TWO_PI = 2.0 * PI

    // Authentic Bell 103 / 212A modem FSK ratios relative to 1270 Hz mark tone.
    private val fskRatios = doubleArrayOf(0.8425, 1.0, 1.5945, 1.7520)
    // Crisp telemetry/DTMF-inspired frequency ratios for data packet bursts.
    private val dataRatios = doubleArrayOf(0.75, 1.0, 1.189, 1.498, 1.782, 2.0)

    fun resolveGenre(genre: GlitchGenre, random: Random): GlitchGenre {
        if (genre != GlitchGenre.ANY) return genre
        val concrete = GlitchGenre.entries.filter { it != GlitchGenre.ANY }
        return concrete[random.nextInt(concrete.size)]
    }

    fun generateKit(
        genre: GlitchGenre,
        rootNote: Int,
        @Suppress("UNUSED_PARAMETER") scale: MusicalScale,
        random: Random,
        @Suppress("UNUSED_PARAMETER") activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val rootFactor = 2.0.pow((((rootNote - 42).coerceIn(-12, 24)) / 12.0)).toFloat()
        val stylePlan: List<GlitchStyle> = when (genre) {
            GlitchGenre.ANY -> listOf(
                GlitchStyle.BIT_STUTTER, GlitchStyle.BIT_STUTTER,
                GlitchStyle.MODEM_FSK, GlitchStyle.MODEM_FSK,
                GlitchStyle.CRT_ZAP, GlitchStyle.CRT_ZAP,
                GlitchStyle.DATA_BURST, GlitchStyle.DATA_BURST,
                GlitchStyle.STATIC_SLICE, GlitchStyle.STATIC_SLICE,
                GlitchStyle.ERROR_CHIME, GlitchStyle.ERROR_CHIME,
                GlitchStyle.SERVO_WHIRR, GlitchStyle.SERVO_WHIRR,
                GlitchStyle.RADAR_BEEP, GlitchStyle.RADAR_BEEP
            )
            else -> List(16) { idx -> genre.styles[idx % genre.styles.size] }
        }
        return List(16) { index ->
            checkCancelled()
            val style = stylePlan[index]
            val freqVar = (0.76f + random.nextFloat() * 0.56f) * rootFactor.coerceIn(0.65f, 1.55f)
            val rawPatch = GlitchPatch(
                style = style,
                freqHz = (style.defaultFreqHz * freqVar).coerceIn(90f, 7600f),
                decayMs = (style.defaultDecayMs * (0.72f + random.nextFloat() * 0.58f)).coerceIn(45f, 1500f),
                rateHz = (style.defaultRateHz * (0.70f + random.nextFloat() * 0.65f)).coerceIn(4.5f, 86f),
                crush = (style.defaultCrush + (random.nextFloat() - 0.5f) * 0.28f).coerceIn(0f, 0.96f),
                bits = (style.defaultBits + random.nextInt(-1, 2)).coerceIn(3, 12),
                toneHz = (style.defaultToneHz * (0.76f + random.nextFloat() * 0.44f)).coerceIn(500f, 13200f),
                noiseMix = (style.defaultNoiseMix + (random.nextFloat() - 0.5f) * 0.20f).coerceIn(0f, 1f),
                drive = (style.defaultDrive + (random.nextFloat() - 0.5f) * 0.20f).coerceIn(0f, 0.90f),
                level = 0.92f,
                seed = random.nextInt(1, Int.MAX_VALUE),
                bpm = BPM
            ).validated()
            val patch = GlitchCalibration.apply(rawPatch)
            KitPad(
                padIndex = index,
                name = patch.formattedName(),
                pcm = ShortArray(0),
                glitchPatch = patch
            )
        }
    }

    fun render(
        patch: GlitchPatch,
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
        rawPatch: GlitchPatch,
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
        val rng = Random(patch.seed xor 0x617C)
        // Clock white noise at a fixed 48 kHz reference rate so variance, peaks, S&H fold, and drive match at 48k/96k.
        var noiseClockPhase = 0.0
        var white = rng.nextDouble() * 2.0 - 1.0

        val baseHz = patch.freqHz.toDouble()
        val rateHz = patch.rateHz.toDouble()
        val crush = patch.crush.toDouble().coerceIn(0.0, 1.0)
        val noiseMix = patch.noiseMix.toDouble().coerceIn(0.0, 1.0)
        val quantLevels = (1 shl (patch.bits - 1)).toDouble().coerceAtLeast(4.0)
        val driveAmt = 1.0 + patch.drive.toDouble() * 3.8
        val driveNorm = tanh(driveAmt)

        // Sample-rate-invariant sample-and-hold decimation rate (18 kHz down to 1.6 kHz).
        val holdHz = (18_000.0 * (1600.0 / 18_000.0).pow(crush)).coerceIn(800.0, sr.toDouble())
        var holdPhase = 0.0
        var holdSample = 0.0

        // Deterministic packet/bit pattern derived from seed.
        val stepCount = 32
        val bitPattern = IntArray(stepCount) { rng.nextInt(0, 6) }
        val gatePattern = BooleanArray(stepCount) { rng.nextDouble() > 0.22 }
        gatePattern[0] = true

        var phase = 0.0
        var phase2 = 0.0
        var modPhase = 0.0
        var low = 0.0
        var band = 0.0
        var lineHpfX = 0.0
        var lineHpfY = 0.0
        var gateSmooth = 1.0
        var sparkEnv = 0.0
        var sparkSign = 1.0
        var dcX = 0.0
        var dcY = 0.0
        val dcCoef = exp(-TWO_PI * 24.0 / sr)
        val lineHpfCoef = exp(-TWO_PI * 320.0 / sr)
        val gateCoef = 1.0 - exp(-TWO_PI * 360.0 / sr)
        val sparkProb = (0.032 * (48_000.0 / sr)).coerceIn(0.004, 0.18)
        val sparkDecay = exp(-dt / 0.0014)
        val isTelecom = patch.style == GlitchStyle.MODEM_FSK ||
            patch.style == GlitchStyle.DATA_BURST ||
            patch.style == GlitchStyle.RADAR_BEEP
        val fadeIn = (sr * 0.0015).toInt().coerceAtLeast(1)
        val fadeOut = (sr * 0.012).toInt().coerceAtLeast(18)
        val k = when (patch.style) {
            GlitchStyle.STATIC_SLICE -> 0.36
            GlitchStyle.BIT_STUTTER -> 0.44
            GlitchStyle.MODEM_FSK, GlitchStyle.DATA_BURST -> 0.58
            else -> 0.72
        }
        val baseCut = patch.toneHz.toDouble()
        var lastStep = -1
        var stepNoise = 0.0
        var peak = 0.0

        for (i in 0 until totalFrames) {
            if ((i and 2047) == 0) checkCancelled()
            val t = i * dt
            val prog = (t / durationSec).coerceIn(0.0, 1.0)
            val tickPos = t * rateHz
            val stepIdx = floor(tickPos).toInt()
            val stepFrac = tickPos - stepIdx
            val slot = stepIdx % stepCount
            val sym = bitPattern[slot]
            val gateOpen = gatePattern[slot]

            if (stepIdx != lastStep) {
                lastStep = stepIdx
                stepNoise = rng.nextDouble() * 2.0 - 1.0
            }

            val instHz: Double
            var instHz2 = baseHz * 1.5
            val ampEnv: Double
            val oscRaw: Double
            noiseClockPhase += 48_000.0 * dt
            if (noiseClockPhase >= 1.0) {
                noiseClockPhase -= floor(noiseClockPhase)
                white = rng.nextDouble() * 2.0 - 1.0
            }

            when (patch.style) {
                GlitchStyle.BIT_STUTTER -> {
                    val stutterAtk = 0.5 - 0.5 * cos(PI * (stepFrac / 0.08).coerceIn(0.0, 1.0))
                    val stutterGate = if (gateOpen) stutterAtk * exp(-stepFrac * 2.4) else 0.04
                    val ratio = when (sym % 4) { 0 -> 1.0; 1 -> 1.5; 2 -> 0.75; else -> 2.0 }
                    instHz = (baseHz * ratio * (1.0 - 0.14 * prog)).coerceIn(48.0, sr * 0.42)
                    instHz2 = (instHz * 2.5).coerceIn(96.0, sr * 0.42)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    ampEnv = stutterGate * (1.0 - prog * 0.45)
                    oscRaw = polyBlepSquare(phase, inc) * (0.64 - noiseMix * 0.30) +
                        polyBlepSaw(phase, inc) * 0.26 + sin(phase2 * TWO_PI) * 0.14 + white * noiseMix * 0.52
                }
                GlitchStyle.MODEM_FSK -> {
                    // Authentic Bell-style FSK shifting between mark/space frequencies + handshake noise tail.
                    val handshake = if (prog > 0.65) (prog - 0.65) / 0.35 else 0.0
                    val ratio = fskRatios[sym % fskRatios.size]
                    instHz = (baseHz * ratio).coerceIn(120.0, sr * 0.42)
                    instHz2 = (baseHz * fskRatios[(sym + 2) % fskRatios.size]).coerceIn(120.0, sr * 0.42)
                    val pktAtk = (stepFrac / 0.08).coerceIn(0.75, 1.0)
                    ampEnv = pktAtk * (1.0 - prog * prog * 0.40)
                    oscRaw = sin(phase * TWO_PI) * 0.68 + sin(phase2 * TWO_PI) * 0.18 * (0.4 + 0.6 * handshake) +
                        white * (noiseMix * 0.35 + handshake * 0.38)
                }
                GlitchStyle.CRT_ZAP -> {
                    // High-frequency horizontal deflection whine + flyback collapse & SR-invariant static sparks.
                    val collapse = exp(-prog * 2.8)
                    val buzz = if ((stepIdx and 1) == 0) 1.0 else 0.94
                    instHz = (baseHz * (0.18 + 0.92 * collapse) * buzz).coerceIn(140.0, sr * 0.40)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.40)
                    ampEnv = (0.35 + 0.65 * collapse) * (1.0 - prog * prog * 0.65)
                    sparkEnv *= sparkDecay
                    if (rng.nextDouble() < sparkProb) {
                        sparkEnv = 0.55 + rng.nextDouble() * 0.45
                        sparkSign = if (rng.nextBoolean()) 1.0 else -1.0
                    }
                    val crackle = sparkSign * sparkEnv * 1.10 + white * 0.28
                    oscRaw = polyBlepSaw(phase, inc) * 0.44 + sin(phase * TWO_PI) * 0.24 +
                        crackle * (0.30 + 0.65 * noiseMix)
                }
                GlitchStyle.DATA_BURST -> {
                    // Rapid packetized dual-tone data bursts with crisp digital framing.
                    val r1 = dataRatios[sym % dataRatios.size]
                    val r2 = dataRatios[(sym + 2) % dataRatios.size]
                    instHz = (baseHz * r1).coerceIn(120.0, sr * 0.42)
                    instHz2 = (baseHz * r2 * 1.003).coerceIn(160.0, sr * 0.42)
                    val gate = if (gateOpen) (stepFrac / 0.05).coerceIn(0.0, 1.0) * (1.0 - stepFrac * 0.25) else 0.0
                    ampEnv = gate * (1.0 - prog * 0.35)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.42)
                    oscRaw = sin(phase * TWO_PI) * 0.48 + sin(phase2 * TWO_PI) * 0.34 +
                        polyBlepSquare(phase, inc) * 0.16 + white * noiseMix * 0.28
                }
                GlitchStyle.STATIC_SLICE -> {
                    // Rhythmic chopped white/digital noise slices for IDM & breakbeat fills.
                    val gate = if (gateOpen) (stepFrac / 0.04).coerceIn(0.0, 1.0) * exp(-stepFrac * 2.2) else 0.03
                    instHz = (baseHz * (0.4 + 1.4 * abs(stepNoise))).coerceIn(80.0, sr * 0.40)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.40)
                    ampEnv = gate * (1.0 - prog * 0.40)
                    oscRaw = white * (0.55 + 0.45 * noiseMix) + polyBlepSquare(phase, inc) * 0.22 * (1.0 - noiseMix * 0.5)
                }
                GlitchStyle.ERROR_CHIME -> {
                    // Classic OS error double-tone with dissonant tritone/FM metallic sheen.
                    val isSecond = prog > 0.42
                    val noteMult = if (!isSecond) 1.0 else 0.70710678 // -6 st tritone drop
                    instHz = (baseHz * noteMult).coerceIn(90.0, sr * 0.42)
                    val local = if (!isSecond) prog / 0.42 else (prog - 0.42) / 0.58
                    val localAtk = 0.5 - 0.5 * cos(PI * (local / 0.04).coerceIn(0.0, 1.0))
                    ampEnv = localAtk * exp(-local * 3.0)
                    modPhase += TWO_PI * (instHz * 2.414) * dt
                    if (modPhase > TWO_PI * 1024.0) modPhase -= TWO_PI * 1024.0
                    val fmIdx = (0.55 + 0.9 * (1.0 - local)) * (0.6 + 0.6 * noiseMix)
                    oscRaw = sin(phase * TWO_PI + sin(modPhase) * fmIdx) * 0.78 + white * noiseMix * 0.14
                }
                GlitchStyle.SERVO_WHIRR -> {
                    // Stepping floppy/scanner head seek with quantized speed ramps & bipolar stepper ticks.
                    val seekRamp = 0.65 + 0.85 * abs(sin(prog * PI * 3.0 + sym * 0.4))
                    val qRamp = floor(seekRamp * 8.0) / 8.0
                    instHz = (baseHz * qRamp).coerceIn(70.0, sr * 0.40)
                    val inc = (instHz * dt).coerceIn(1e-5, 0.40)
                    val tick = if (stepFrac < 0.08) (1.0 - stepFrac / 0.08) * sin(stepFrac * TWO_PI * 12.0) * 0.55 else 0.0
                    ampEnv = (0.45 + 0.55 * (1.0 - abs(stepFrac - 0.5) * 1.4).coerceIn(0.0, 1.0)) * (1.0 - prog * 0.30)
                    oscRaw = polyBlepSaw(phase, inc) * 0.48 + polyBlepSquare(phase, inc) * 0.24 +
                        white * (abs(tick) * 0.55 + noiseMix * 0.32) + tick * 0.45
                }
                GlitchStyle.RADAR_BEEP -> {
                    // Clean telemetry uplink ping with subtle metallic ring-mod sidebands.
                    val ringMult = if (stepIdx % 2 == 0) 1.0 else 1.25
                    instHz = (baseHz * ringMult).coerceIn(140.0, sr * 0.42)
                    modPhase += TWO_PI * (instHz * 0.5) * dt
                    if (modPhase > TWO_PI * 1024.0) modPhase -= TWO_PI * 1024.0
                    val ring = sin(phase * TWO_PI) * (0.72 + 0.28 * cos(modPhase))
                    ampEnv = (1.0 - stepFrac * 0.18) * exp(-prog * 2.8)
                    oscRaw = ring * 0.86 + white * noiseMix * 0.18
                }
            }

            val safeHz = instHz.coerceIn(40.0, sr * 0.42)
            val safeHz2 = instHz2.coerceIn(40.0, sr * 0.42)
            phase += safeHz * dt
            if (phase >= 1.0) phase -= phase.toInt()
            phase2 += safeHz2 * dt
            if (phase2 >= 1.0) phase2 -= phase2.toInt()

            // Sample-rate-invariant sample-and-hold decimation (crush).
            val held: Double = if (crush > 0.02) {
                holdPhase += holdHz * dt
                if (holdPhase >= 1.0) {
                    holdPhase -= floor(holdPhase)
                    holdSample = oscRaw
                }
                oscRaw * (1.0 - crush * 0.85) + holdSample * (crush * 0.85)
            } else oscRaw

            val crushed = if (patch.bits < 12) {
                floor(held * quantLevels + 0.5) / quantLevels
            } else held

            val driven = if (patch.drive > 0.01f) tanh(crushed * driveAmt) / driveNorm else crushed

            // Zero-delay-feedback (TPT) 12 dB SVF with telecom voicing & ping brightness decay.
            val cutMotion = when (patch.style) {
                GlitchStyle.MODEM_FSK -> 0.76
                GlitchStyle.STATIC_SLICE -> 0.55 + 0.90 * abs(stepNoise)
                GlitchStyle.BIT_STUTTER -> 0.68 + 0.52 * exp(-stepFrac * 3.0)
                GlitchStyle.ERROR_CHIME -> {
                    val local = if (prog <= 0.42) prog / 0.42 else (prog - 0.42) / 0.58
                    0.65 + 0.55 * exp(-local * 3.0)
                }
                GlitchStyle.RADAR_BEEP -> 0.62 + 0.68 * exp(-prog * 2.4)
                else -> 1.0
            }
            val cutHz = (baseCut * cutMotion * (0.42 + 0.58 * (safeHz / 1600.0).coerceIn(0.20, 2.2))).coerceIn(260.0, sr * 0.44)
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
            var filtered = if (patch.style == GlitchStyle.STATIC_SLICE || patch.style == GlitchStyle.CRT_ZAP) {
                v2 * 0.55 + v1 * 0.50
            } else v2

            // Authentic PSTN telephone-line HPF (320 Hz) for telecom/modem clarity.
            if (isTelecom) {
                val hp = lineHpfCoef * (lineHpfY + filtered - lineHpfX)
                if (hp.isFinite()) {
                    lineHpfX = filtered; lineHpfY = hp
                    filtered = hp
                } else {
                    lineHpfX = 0.0; lineHpfY = 0.0
                }
            }

            val rawDc = filtered - dcX + dcCoef * dcY
            val dc = if (rawDc.isFinite()) {
                dcX = filtered; dcY = rawDc; rawDc
            } else {
                dcX = 0.0; dcY = 0.0; 0.0
            }

            // Smooth digital packet edges slightly to eliminate hard-gate clicks.
            gateSmooth = if (i == 0) ampEnv else gateSmooth + (ampEnv - gateSmooth) * gateCoef

            var edge = 1.0
            if (i < fadeIn) edge *= 0.5 - 0.5 * cos(PI * i.toDouble() / fadeIn)
            val rem = totalFrames - 1 - i
            if (rem < fadeOut) edge *= 0.5 - 0.5 * cos(PI * rem.toDouble() / fadeOut)

            val rawOut = dc * gateSmooth * edge
            val out = if (patch.style == GlitchStyle.STATIC_SLICE || patch.style == GlitchStyle.BIT_STUTTER) {
                tanh(rawOut * 1.24) / 1.24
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

    private fun polyBlepSquare(t: Double, dt: Double): Double {
        var y = if (t < 0.5) 1.0 else -1.0
        y += polyBlep(t, dt)
        val t2 = if (t >= 0.5) t - 0.5 else t + 0.5
        y -= polyBlep(t2, dt)
        return y
    }
}
