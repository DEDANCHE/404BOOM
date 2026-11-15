package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [BCH] Bowed String & Stick-Slip Friction Engine.
 */
enum class BowedStringGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Bowed Style (Wildcard)", "Any BCH", "Picks a fresh 16-pad bowed string & friction bank each roll"),
    DRILL_CELLO("Dark Drill Cello & Bass", "Drill Cello", "Heavy bowed contrabass/cello stabs, rosin grit & octave swells"),
    CINEMATIC_ARCO("Cinematic Arco & Tremolo", "Cinema Arco", "Expressive slow-bowed string swells, violas & dramatic fifths"),
    BOWED_GLASS("Bowed Glass & Vibraphone", "Bow Glass", "Eerie crystal harmonics, bowed metal bars & shimmering sustain"),
    PIZZ_CHAMBER("Chamber Spiccato & Pizz", "Spiccato", "Crisp bouncing bow spiccato chops, woody pizzicato & bridge hits"),
    DARK_AMBIENT_BOW("Horror & Sul Ponticello", "Sul Pont", "High-tension bridge-bowed screeches, rosin scrape & sub drones"),
    ARABIC_MAQAM_STRINGS("Arabic Maqam & Kemençe Strings", "Maqam Str", "Expressive micro-inflected arco swells, heavy vibrato & warm body"),
    DISCO_STRINGS_70S("70s Disco & Philly String Stabs", "Disco Str", "Bright octave violin/viola stabs, fast spiccato & lush ensemble"),
    NORDIC_TAGELHARPA("Nordic Tagelharpa & Horsehair", "Tagelharpa", "Raw horsehair friction drones, fifth double-stops & woody grit")
}

enum class BowArticulation { ARCO, SPICCATO, PIZZICATO, SUL_PONT }

data class BowedStringPatch(
    val rootMidi: Int = 48,
    val articulation: BowArticulation = BowArticulation.ARCO,
    val bowPressure: Float = 0.58f, // stick-slip friction intensity
    val rosinGrit: Float = 0.24f,
    val bodyFormantHz: Float = 460f,
    val bridgeBrightness: Float = 0.45f,
    val vibratoDepthCents: Float = 14f,
    val vibratoRateHz: Float = 5.4f,
    val attackMs: Float = 38f,
    val decayMs: Float = 520f,
    val cutoffHz: Float = 4600f,
    val resonanceQ: Float = 1.6f,
    val drive: Float = 0.18f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val isGlass: Boolean = false,
    val level: Float = 0.86f,
    val seed: Int = 1
) {
    fun validated(): BowedStringPatch = copy(
        rootMidi = rootMidi.coerceIn(24, 84),
        bowPressure = (if (bowPressure.isFinite()) bowPressure else 0.58f).coerceIn(0.1f, 1f),
        rosinGrit = (if (rosinGrit.isFinite()) rosinGrit else 0.24f).coerceIn(0f, 1f),
        bodyFormantHz = (if (bodyFormantHz.isFinite()) bodyFormantHz else 460f).coerceIn(140f, 2200f),
        bridgeBrightness = (if (bridgeBrightness.isFinite()) bridgeBrightness else 0.45f).coerceIn(0.05f, 1f),
        vibratoDepthCents = (if (vibratoDepthCents.isFinite()) vibratoDepthCents else 14f).coerceIn(0f, 55f),
        vibratoRateHz = (if (vibratoRateHz.isFinite()) vibratoRateHz else 5.4f).coerceIn(0.5f, 11f),
        attackMs = (if (attackMs.isFinite()) attackMs else 38f).coerceIn(2f, 260f),
        decayMs = (if (decayMs.isFinite()) decayMs else 520f).coerceIn(80f, 1700f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 4600f).coerceIn(400f, 15000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.6f).coerceIn(0.6f, 6.0f),
        drive = (if (drive.isFinite()) drive else 0.18f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.86f).coerceIn(0.05f, 1f)
    )
}

/**
 * Pure Kotlin [BCH] Bowed String & Stick-Slip Friction Synthesizer.
 *
 * Uses a waveguide delay string driven by a nonlinear Helmholtz stick-slip bow-friction
 * curve, rosin noise excitation, violin/cello body formant resonators, and vibrato LFO.
 */
object BowedStringSynth {
    private const val SR = DrumSynth.SAMPLE_RATE

    fun resolveGenre(genre: BowedStringGenre, random: Random): BowedStringGenre {
        if (genre != BowedStringGenre.ANY) return genre
        val pool = BowedStringGenre.entries.filter { it != BowedStringGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    fun generateRandomBowedKit(
        genre: BowedStringGenre,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val g = resolveGenre(genre, random)
        val scalePool = scale.generateNotes(rootNote.coerceIn(24, 54), 24)
        fun pickMidi(minDeg: Int, maxDeg: Int): Int {
            val lo = minDeg.coerceIn(0, scalePool.lastIndex)
            val hi = maxDeg.coerceIn(lo, scalePool.lastIndex)
            return scalePool[random.nextInt(lo, hi + 1)]
        }

        return (0 until 16).map { idx ->
            checkCancelled()
            val midi = when {
                idx < 4 -> pickMidi(0, 5).coerceIn(24, 48)
                idx < 10 -> (pickMidi(4, 13) + 12).coerceIn(36, 74)
                else -> (pickMidi(9, 21) + 12).coerceIn(48, 84)
            }
            val art = when (g) {
                BowedStringGenre.PIZZ_CHAMBER -> if (random.nextFloat() < 0.55f) BowArticulation.PIZZICATO else BowArticulation.SPICCATO
                BowedStringGenre.DARK_AMBIENT_BOW -> if (idx >= 6 && random.nextFloat() < 0.70f) BowArticulation.SUL_PONT else BowArticulation.ARCO
                BowedStringGenre.DRILL_CELLO, BowedStringGenre.DISCO_STRINGS_70S -> if (idx < 8 || random.nextFloat() < 0.45f) BowArticulation.SPICCATO else BowArticulation.ARCO
                BowedStringGenre.NORDIC_TAGELHARPA -> if (random.nextFloat() < 0.35f) BowArticulation.SUL_PONT else BowArticulation.ARCO
                else -> if (idx < 4 || random.nextFloat() < 0.25f) BowArticulation.SPICCATO else BowArticulation.ARCO
            }
            val patch = buildPatch(g, art, midi, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val prefix = when (art) {
                BowArticulation.PIZZICATO -> "Pizz"
                BowArticulation.SPICCATO -> if (g == BowedStringGenre.DISCO_STRINGS_70S) "Disco" else "Spic"
                BowArticulation.SUL_PONT -> if (g == BowedStringGenre.NORDIC_TAGELHARPA) "Tagel" else "Pont"
                BowArticulation.ARCO -> if (g == BowedStringGenre.ARABIC_MAQAM_STRINGS) "Maqam" else "Arco"
            }
            val pcm = if (idx in activePadIndices) renderPad(patch) else ShortArray(0)
            KitPad(padIndex = idx, name = "$prefix $noteLabel", pcm = pcm, bowedPatch = patch)
        }
    }

    private fun buildPatch(
        genre: BowedStringGenre,
        art: BowArticulation,
        midi: Int,
        rng: Random
    ): BowedStringPatch {
        val cfg = when (genre) {
            BowedStringGenre.DRILL_CELLO -> floatArrayOf(22f, 440f, 0.72f, 0.32f, 0.52f, 3400f)
            BowedStringGenre.CINEMATIC_ARCO -> floatArrayOf(88f, 780f, 0.56f, 0.16f, 0.44f, 4800f)
            BowedStringGenre.BOWED_GLASS -> floatArrayOf(64f, 840f, 0.34f, 0.08f, 0.78f, 7600f)
            BowedStringGenre.PIZZ_CHAMBER -> floatArrayOf(4f, 260f, 0.48f, 0.18f, 0.56f, 5200f)
            BowedStringGenre.DARK_AMBIENT_BOW -> floatArrayOf(48f, 680f, 0.82f, 0.46f, 0.86f, 6800f)
            BowedStringGenre.ARABIC_MAQAM_STRINGS -> floatArrayOf(42f, 620f, 0.64f, 0.28f, 0.62f, 5400f)
            BowedStringGenre.DISCO_STRINGS_70S -> floatArrayOf(14f, 340f, 0.62f, 0.18f, 0.74f, 7200f)
            BowedStringGenre.NORDIC_TAGELHARPA -> floatArrayOf(28f, 560f, 0.78f, 0.48f, 0.58f, 4200f)
            BowedStringGenre.ANY -> floatArrayOf(38f, 520f, 0.58f, 0.22f, 0.48f, 4600f)
        }
        val atk = cfg[0]
        val dec = cfg[1]
        val pressure = cfg[2]
        val rosin = cfg[3]
        val bright = cfg[4]
        val cutoff = cfg[5]
        val finalAtk = when (art) {
            BowArticulation.PIZZICATO -> 3f
            BowArticulation.SPICCATO -> 10f + rng.nextFloat() * 16f
            else -> atk + rng.nextFloat() * 42f
        }
        val finalDec = when (art) {
            BowArticulation.PIZZICATO -> 190f + rng.nextFloat() * 160f
            BowArticulation.SPICCATO -> 220f + rng.nextFloat() * 180f
            else -> dec + rng.nextFloat() * 280f
        }

        return BowedStringPatch(
            rootMidi = midi,
            articulation = art,
            bowPressure = pressure + (rng.nextFloat() - 0.5f) * 0.18f,
            rosinGrit = rosin + rng.nextFloat() * 0.16f,
            bodyFormantHz = if (midi < 45) 220f + rng.nextFloat() * 140f else 400f + rng.nextFloat() * 360f,
            bridgeBrightness = (bright + (rng.nextFloat() - 0.5f) * 0.18f).coerceIn(0.1f, 0.95f),
            vibratoDepthCents = when {
                art == BowArticulation.PIZZICATO -> 4f
                genre == BowedStringGenre.ARABIC_MAQAM_STRINGS -> 22f + rng.nextFloat() * 20f
                else -> 10f + rng.nextFloat() * 18f
            },
            vibratoRateHz = 4.4f + rng.nextFloat() * 2.2f,
            attackMs = finalAtk,
            decayMs = finalDec,
            cutoffHz = cutoff * (0.85f + rng.nextFloat() * 0.30f),
            resonanceQ = 1.3f + rng.nextFloat() * 1.3f,
            drive = when (genre) {
                BowedStringGenre.DRILL_CELLO, BowedStringGenre.NORDIC_TAGELHARPA -> 0.28f + rng.nextFloat() * 0.12f
                else -> 0.14f + rng.nextFloat() * 0.10f
            },
            isGlass = (genre == BowedStringGenre.BOWED_GLASS),
            seed = rng.nextInt(1, 99999)
        )
    }

    fun renderPad(patch: BowedStringPatch, velocity: Int = 127): ShortArray {
        val p = patch.validated()
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = 0.65 + 0.35 * velNorm
        val totalSamples = ((p.attackMs + p.decayMs + 70f) * SR / 1000f).roundToInt().coerceIn(2400, SR * 2)
        val rng = FastAudioRng(p.seed.toLong() * 982451653L + 11L)

        val baseHz = Sub808Synth.midiToHz(p.rootMidi).toDouble()
        val maxDelay = (SR / 20.0).toInt() + 8
        val delayBuf = DoubleArray(maxDelay)
        var writeIdx = 0
        var prevLoopIn = 0.0
        var apX1 = 0.0
        var apY1 = 0.0
        var dcX1 = 0.0
        var dcY1 = 0.0

        val bodyF1 = ResonantSvf(p.bodyFormantHz.toDouble(), 2.6, SR)
        val bodyF2 = ResonantSvf((p.bodyFormantHz * 2.25).coerceIn(300.0, 4500.0), 2.1, SR)
        val rosinBp = ResonantSvf((baseHz * 3.8).coerceIn(900.0, 7500.0), 1.8, SR)
        val mainSvf = ResonantSvf((p.cutoffHz * velBright).coerceIn(220.0, 16000.0), p.resonanceQ.toDouble(), SR)
        val saturator = FixedDriveSaturator(p.drive.toDouble(), p.driveCharacter)
        val dcCoeff = exp(-2.0 * PI * 4.0 / SR)

        val attackSec = p.attackMs / 1000.0
        val decayTau = p.decayMs / 1000.0 * 0.45
        val envStep = exp(-1.0 / (SR * decayTau))
        var expEnv = 1.0
        val bowStopSec = (p.attackMs + p.decayMs * 0.45f) / 1000.0
        val out = ShortArray(totalSamples)
        var glassPh1 = 0.0
        var glassPh2 = 0.0
        val brightBlend = 0.15 + p.bridgeBrightness * 0.80
        val bridgeAlpha = 0.35 * (1.0 - brightBlend)
        val pizzSamples = (SR * 0.004).toInt().coerceAtLeast(8)

        for (n in 0 until totalSamples) {
            val t = n.toDouble() / SR
            val atk = (t / attackSec).coerceIn(0.0, 1.0)
            val env = atk * expEnv
            expEnv *= envStep

            val vibCents = p.vibratoDepthCents * sin(2.0 * PI * p.vibratoRateHz * t) * (t / (t + 0.06))
            val curHz = (baseHz * 2.0.pow(vibCents / 1200.0)).coerceIn(24.0, SR * 0.35)

            // Exact loop delay compensation for 1-pole bridge damping group delay (bridgeAlpha)
            // 4-point Catmull-Rom cubic interpolation avoids Thiran integer-tap jump clicks during vibrato
            val exactDelay = (SR / curHz - bridgeAlpha).coerceIn(3.0, (maxDelay - 4).toDouble())
            val dInt = floor(exactDelay).toInt()
            val mu = exactDelay - dInt
            val p0 = delayBuf[(writeIdx - dInt + 1 + maxDelay) % maxDelay]
            val p1 = delayBuf[(writeIdx - dInt + maxDelay) % maxDelay]
            val p2 = delayBuf[(writeIdx - dInt - 1 + maxDelay) % maxDelay]
            val p3 = delayBuf[(writeIdx - dInt - 2 + maxDelay) % maxDelay]
            val a0 = -0.5 * p0 + 1.5 * p1 - 1.5 * p2 + 0.5 * p3
            val a1 = p0 - 2.5 * p1 + 2.0 * p2 - 0.5 * p3
            val a2 = -0.5 * p0 + 0.5 * p2
            val delayed = ((a0 * mu + a1) * mu + a2) * mu + p1

            // Stick-slip Helmholtz bow friction (or smooth raised-cosine finger pluck for PIZZICATO)
            val bowVel = if (p.articulation == BowArticulation.PIZZICATO) {
                if (n < pizzSamples) {
                    val u = n.toDouble() / pizzSamples
                    0.5 * (1.0 - cos(2.0 * PI * u)) * 0.95 + rng.nextSigned() * 0.12 * sin(PI * u)
                } else 0.0
            } else {
                val activeBow = if (t < bowStopSec) atk * (1.0 - 0.35 * (t / bowStopSec)) else 0.0
                val vRel = activeBow * 0.55 - delayed
                val frictionSlope = (1.2 + p.bowPressure.coerceIn(0f, 0.78f) * 1.9)
                val friction = (vRel * frictionSlope) / (1.0 + 3.2 * vRel * vRel)
                val sulPontBoost = if (p.articulation == BowArticulation.SUL_PONT) 0.22 * sin(2.0 * PI * curHz * 5.0 * t) else 0.0
                val rosinNoise = rosinBp.processBandPass(rng.nextSigned()) * p.rosinGrit * activeBow * 0.65
                friction + rosinNoise + sulPontBoost * activeBow
            }

            // Bridge damping + zero-phase leakage (DC blocker moved outside loop to prevent low-octave sharp detuning)
            val loopIn = delayed * 0.992 + bowVel * 0.34
            val damped = loopIn * (1.0 - bridgeAlpha) + prevLoopIn * bridgeAlpha
            prevLoopIn = loopIn
            delayBuf[writeIdx] = damped.coerceIn(-1.6, 1.6)
            writeIdx = (writeIdx + 1) % maxDelay

            val glassShimmer = if (p.isGlass) {
                glassPh1 = (glassPh1 + (curHz * 2.0) / SR) % 1.0
                glassPh2 = (glassPh2 + (curHz * 2.996) / SR) % 1.0
                (SynthAudioCommon.fastSinNorm(glassPh1) * 0.28 + SynthAudioCommon.fastSinNorm(glassPh2) * 0.16) * atk
            } else 0.0

            val body = delayed * 0.68 + bodyF1.processBandPass(delayed) * 0.42 + bodyF2.processBandPass(delayed) * 0.24 + glassShimmer
            // Post-loop 4 Hz DC blocker removes any stick-slip bias without affecting waveguide tuning
            val dcFreeBody = body - dcX1 + dcCoeff * dcY1
            dcX1 = body
            dcY1 = dcFreeBody
            val filtered = mainSvf.process(dcFreeBody)
            val driven = saturator.process(filtered * env)
            val quant = SynthAudioCommon.quantizeVintage(driven, p.vintageMode)
            val limited = SynthAudioCommon.softLimit(quant) * p.level
            val fadeOut = if (n > totalSamples - 160) (totalSamples - 1 - n) / 160.0 else 1.0
            out[n] = (limited * fadeOut * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        val microFade = minOf(32, out.size / 4)
        for (f in 0 until microFade) {
            val w = 0.5 * (1.0 - cos(PI * f / microFade))
            out[f] = (out[f] * w).roundToInt().toShort()
            out[out.lastIndex - f] = (out[out.lastIndex - f] * w).roundToInt().toShort()
        }
        return AudioDecoder.matchHeadroom(SynthAudioCommon.trimRenderedTail(out), targetRmsDbfs = -14.5f - ((1.0 - velNorm) * 7.5).toFloat())
    }
}
