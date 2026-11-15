package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [BRS] Brass / Lip-Reed & Horn Section Engine.
 */
enum class BrassHornGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Brass Style (Wildcard)", "Any BRS", "Picks a fresh 16-pad brass & horn stab bank each roll"),
    TRAP_TUBA("Trap Tuba & Sub Blasts", "Trap Tuba", "Massive sub-octave tuba blasts, brassy swells & section hits"),
    FUNK_SECTION("Funk & Soul Horn Section", "Funk Horn", "Tight James Brown-style brass stabs, falls & punchy sax/trumpet"),
    MIAMI_BASS_HORN("Miami Bass & Rave Brass", "Miami Brs", "Wide detuned 80s/90s synth-brass blasts & fifth horn stacks"),
    JAZZ_MUTED("Jazz Muted Trumpet & Cups", "Jazz Mute", "Smoky Harmon-muted jazz stabs, cup-mute chops & warm chords"),
    ORCH_STAB("Orchestral & Cinema Brass", "Orch Brs", "Epic brassy chord blasts, French horn fifths & trombone slams"),
    AFROBEAT_HORNS("Fela Afrobeat Horn Section", "Afro Horn", "Unison baritone/tenor sax & trumpet call-and-response stabs"),
    REGGAE_STEPPERS_HORN("Roots Reggae & Dub Horns", "Dub Horns", "Warm trombone/trumpet skank stabs & mournful minor horn swells"),
    DRILL_DARK_BRASS("UK/NY Drill Dark Brass", "Drill Brs", "Menacing minor-second brass swells, sub-tuba slides & gritty stabs")
}

data class BrassHornPatch(
    val rootMidi: Int = 48,
    val isChordStab: Boolean = false,
    val chordQuality: ChordQuality = ChordQuality.POWER_OCT,
    val lipBuzz: Float = 0.62f,
    val flareCutoffHz: Float = 3600f,
    val scoopSemis: Float = -1.8f,
    val scoopMs: Float = 28f,
    val sectionDetuneCents: Float = 14f,
    val decayMs: Float = 360f,
    val attackMs: Float = 14f,
    val resonanceQ: Float = 1.65f,
    val drive: Float = 0.26f,
    val driveCharacter: DriveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val isMuted: Boolean = false,
    val level: Float = 0.86f,
    val seed: Int = 1
) {
    fun validated(): BrassHornPatch = copy(
        rootMidi = rootMidi.coerceIn(24, 84),
        lipBuzz = (if (lipBuzz.isFinite()) lipBuzz else 0.62f).coerceIn(0.1f, 1f),
        flareCutoffHz = (if (flareCutoffHz.isFinite()) flareCutoffHz else 3600f).coerceIn(500f, 14000f),
        scoopSemis = (if (scoopSemis.isFinite()) scoopSemis else -1.8f).coerceIn(-7f, 4f),
        scoopMs = (if (scoopMs.isFinite()) scoopMs else 28f).coerceIn(4f, 120f),
        sectionDetuneCents = (if (sectionDetuneCents.isFinite()) sectionDetuneCents else 14f).coerceIn(0f, 45f),
        decayMs = (if (decayMs.isFinite()) decayMs else 360f).coerceIn(70f, 1500f),
        attackMs = (if (attackMs.isFinite()) attackMs else 14f).coerceIn(2f, 90f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.65f).coerceIn(0.6f, 5.5f),
        drive = (if (drive.isFinite()) drive else 0.26f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.86f).coerceIn(0.05f, 1f)
    )
}

/**
 * Pure Kotlin [BRS] Brass / Lip-Reed & Horn Section Synthesizer.
 *
 * Uses nonlinear lip-reed excitation waveshaping, pitch-scoop attack transients,
 * 3-voice horn-section detuning, and resonant brass-bell flare filtering.
 */
object BrassHornSynth {
    private const val SR = DrumSynth.SAMPLE_RATE

    fun resolveGenre(genre: BrassHornGenre, random: Random): BrassHornGenre {
        if (genre != BrassHornGenre.ANY) return genre
        val pool = BrassHornGenre.entries.filter { it != BrassHornGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    fun generateRandomBrassKit(
        genre: BrassHornGenre,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val g = resolveGenre(genre, random)
        val scalePool = scale.generateNotes(rootNote.coerceIn(24, 52), 24)
        fun pickMidi(minDeg: Int, maxDeg: Int): Int {
            val lo = minDeg.coerceIn(0, scalePool.lastIndex)
            val hi = maxDeg.coerceIn(lo, scalePool.lastIndex)
            return scalePool[random.nextInt(lo, hi + 1)]
        }

        val qualities = when (g) {
            BrassHornGenre.JAZZ_MUTED, BrassHornGenre.REGGAE_STEPPERS_HORN -> listOf(
                ChordQuality.MIN7, ChordQuality.MIN9, ChordQuality.DOM9, ChordQuality.MAJ7, ChordQuality.SUS4_7
            )
            BrassHornGenre.TRAP_TUBA, BrassHornGenre.DRILL_DARK_BRASS, BrassHornGenre.ORCH_STAB -> listOf(
                ChordQuality.POWER_OCT, ChordQuality.MIN7, ChordQuality.SUS2, ChordQuality.POWER_OCT
            )
            else -> listOf(
                ChordQuality.POWER_OCT, ChordQuality.MIN7, ChordQuality.DOM9, ChordQuality.MAJ7, ChordQuality.SUS4_7
            )
        }

        return (0 until 16).map { idx ->
            checkCancelled()
            val isSubBlast = idx < 4
            val isChord = idx >= 9 || (idx in 6..8 && random.nextFloat() < 0.35f)
            val midi = when {
                isSubBlast -> (pickMidi(0, 5) - 12).coerceIn(24, 48)
                idx < 10 -> (pickMidi(4, 14) + 12).coerceIn(36, 74)
                else -> (pickMidi(7, 19) + 12).coerceIn(44, 80)
            }
            val quality = qualities[random.nextInt(qualities.size)]
            val patch = buildPatch(g, midi, isSubBlast, isChord, quality, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val name = when {
                isSubBlast -> if (g == BrassHornGenre.AFROBEAT_HORNS) "Bari $noteLabel" else "Tuba $noteLabel"
                isChord -> "Horn ${noteLabel}${quality.shortLabel}"
                g == BrassHornGenre.JAZZ_MUTED -> "Mute $noteLabel"
                g == BrassHornGenre.REGGAE_STEPPERS_HORN -> "DubBrs $noteLabel"
                else -> "Brs $noteLabel"
            }
            val pcm = if (idx in activePadIndices) renderPad(patch) else ShortArray(0)
            val muteGroup = when {
                isSubBlast -> ChokeGroups.BASS
                isChord -> ChokeGroups.CHORDS
                else -> 0
            }
            KitPad(padIndex = idx, name = name, pcm = pcm, muteGroup = muteGroup, brassPatch = patch)
        }
    }

    private fun buildPatch(
        genre: BrassHornGenre,
        midi: Int,
        isSubBlast: Boolean,
        isChord: Boolean,
        quality: ChordQuality,
        rng: Random
    ): BrassHornPatch {
        val (lipBuzz, flareHz, scoop, detune, decay) = when (genre) {
            BrassHornGenre.TRAP_TUBA -> listOf(0.78f, if (isSubBlast) 1650f else 3400f, -2.4f, 18f, if (isSubBlast) 520f + rng.nextFloat() * 140f else 310f + rng.nextFloat() * 140f)
            BrassHornGenre.FUNK_SECTION -> listOf(0.68f, 4800f, -1.2f, 12f, 190f + rng.nextFloat() * 150f)
            BrassHornGenre.MIAMI_BASS_HORN -> listOf(0.84f, 4400f, -2.0f, 24f, 360f + rng.nextFloat() * 200f)
            BrassHornGenre.JAZZ_MUTED -> listOf(0.52f, 2400f, 1.1f, 7f, 240f + rng.nextFloat() * 170f)
            BrassHornGenre.ORCH_STAB -> listOf(0.74f, 4100f, -1.5f, 21f, 420f + rng.nextFloat() * 260f)
            BrassHornGenre.AFROBEAT_HORNS -> listOf(0.72f, 4600f, -1.6f, 15f, 240f + rng.nextFloat() * 180f)
            BrassHornGenre.REGGAE_STEPPERS_HORN -> listOf(0.58f, 2900f, -1.4f, 11f, 380f + rng.nextFloat() * 240f)
            BrassHornGenre.DRILL_DARK_BRASS -> listOf(0.82f, if (isSubBlast) 1800f else 3200f, -3.2f, 20f, 440f + rng.nextFloat() * 220f)
            BrassHornGenre.ANY -> listOf(0.65f, 3600f, -1.5f, 14f, 320f)
        }
        return BrassHornPatch(
            rootMidi = midi,
            isChordStab = isChord,
            chordQuality = quality,
            lipBuzz = (lipBuzz + (rng.nextFloat() - 0.3f) * 0.18f).coerceIn(0.2f, 0.98f),
            flareCutoffHz = flareHz * (0.80f + rng.nextFloat() * 0.40f),
            scoopSemis = scoop * (0.75f + rng.nextFloat() * 0.50f),
            scoopMs = 14f + rng.nextFloat() * 28f,
            sectionDetuneCents = (detune + (rng.nextFloat() - 0.5f) * 8f).coerceIn(2f, 38f),
            decayMs = decay,
            attackMs = when (genre) {
                BrassHornGenre.FUNK_SECTION, BrassHornGenre.AFROBEAT_HORNS -> 6f + rng.nextFloat() * 8f
                BrassHornGenre.DRILL_DARK_BRASS, BrassHornGenre.REGGAE_STEPPERS_HORN -> 22f + rng.nextFloat() * 26f
                else -> 12f + rng.nextFloat() * 16f
            },
            resonanceQ = if (genre == BrassHornGenre.JAZZ_MUTED) 2.2f + rng.nextFloat() * 0.7f else 1.25f + rng.nextFloat() * 0.6f,
            drive = when (genre) {
                BrassHornGenre.TRAP_TUBA, BrassHornGenre.DRILL_DARK_BRASS -> 0.32f + rng.nextFloat() * 0.12f
                else -> 0.18f + rng.nextFloat() * 0.12f
            },
            vintageMode = if (genre == BrassHornGenre.JAZZ_MUTED || genre == BrassHornGenre.REGGAE_STEPPERS_HORN) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
            isMuted = (genre == BrassHornGenre.JAZZ_MUTED || (genre == BrassHornGenre.REGGAE_STEPPERS_HORN && rng.nextFloat() < 0.35f)),
            seed = rng.nextInt(1, 99999)
        )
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

    fun renderPad(patch: BrassHornPatch, velocity: Int = 127): ShortArray {
        val p = patch.validated()
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = 0.65 + 0.35 * velNorm
        val totalSamples = ((p.decayMs + p.attackMs + 60f) * SR / 1000f).roundToInt().coerceIn(2400, SR * 2)
        val rng = FastAudioRng(p.seed.toLong() * 1315423911L + 7L)

        val intervals = if (p.isChordStab) p.chordQuality.intervals.take(3) else listOf(0)
        val detuneRatios = doubleArrayOf(
            2.0.pow(-p.sectionDetuneCents / 1200.0),
            1.0,
            2.0.pow(p.sectionDetuneCents / 1200.0)
        )

        val voiceCount = intervals.size * detuneRatios.size
        val voiceFreqs = DoubleArray(voiceCount)
        val phases = DoubleArray(voiceCount) { rng.nextUnitDouble() }
        val vibRates = DoubleArray(voiceCount) { 4.2 + rng.nextUnitDouble() * 1.4 }
        var vi = 0
        for (semi in intervals) {
            val baseHz = Sub808Synth.midiToHz((p.rootMidi + semi).coerceIn(20, 96)).toDouble()
            for (d in detuneRatios) {
                voiceFreqs[vi++] = baseHz * d
            }
        }

        val flareSvf = ResonantSvf(p.flareCutoffHz.toDouble(), p.resonanceQ.toDouble(), SR)
        val hornBody = ResonantSvf(1150.0, 1.8, SR)
        val muteFormant = ResonantSvf(1820.0, 2.7, SR)
        val saturator = FixedDriveSaturator(p.drive.toDouble(), p.driveCharacter)
        val dcCoeff = exp(-2.0 * PI * 4.0 / SR)
        var dcIn = 0.0
        var dcOut = 0.0

        val attackSec = p.attackMs / 1000.0
        val decayTau = p.decayMs / 1000.0 * 0.42
        val scoopTau = p.scoopMs / 1000.0
        val envStep = exp(-1.0 / (SR * decayTau))
        var expEnv = 1.0
        val scoopStep = exp(-1.0 / (SR * scoopTau))
        var scoopEnv = 1.0
        val breathStep = exp(-1.0 / (SR * (attackSec * 2.2 + 0.015)))
        var breathEnv = 1.0
        val flareStep = exp(-1.0 / (SR * (decayTau * 0.85)))
        var flareEnv = 1.0

        val out = ShortArray(totalSamples)
        var dcX1 = 0.0
        var dcY1 = 0.0
        val voiceNorm = 1.0 / sqrt(voiceCount.toDouble())

        for (n in 0 until totalSamples) {
            val t = n.toDouble() / SR
            val atk = (t / attackSec).coerceIn(0.0, 1.0)
            val env = atk * expEnv
            expEnv *= envStep
            val scoopMult = 2.0.pow((p.scoopSemis * scoopEnv) / 12.0)
            scoopEnv *= scoopStep

            var sum = 0.0
            for (i in 0 until voiceCount) {
                val microVib = 1.0 + 0.001617 * SynthAudioCommon.fastSinNorm((t * vibRates[i]) % 1.0)
                val freq = (voiceFreqs[i] * scoopMult * microVib).coerceIn(20.0, SR * 0.42)
                val dt = freq / SR
                phases[i] += dt
                if (phases[i] >= 1.0) phases[i] -= 1.0
                val ph = phases[i]
                // PolyBLEP sawtooth + nonlinear lip-reed pressure waveshaping
                val saw = 2.0 * ph - 1.0 - polyBlep(ph, dt)
                val hfTame = (1.0 - (freq / (SR * 0.35)).coerceIn(0.0, 0.55))
                val reed = tanh((saw + 0.35 * SynthAudioCommon.fastSinNorm(ph)) * (1.2 + p.lipBuzz * 2.2 * hfTame))
                sum += reed
            }
            sum *= voiceNorm

            // 4 Hz DC blocker preserves 32-38 Hz Trap Tuba fundamentals without phase-gutting
            val dcFree = sum - dcX1 + 0.9995 * dcY1
            dcX1 = sum
            dcY1 = dcFree

            val breath = rng.nextSigned() * 0.08 * breathEnv
            breathEnv *= breathStep
            // Control-rate dynamic brass flare cutoff update (every 8 samples)
            if ((n and 7) == 0) {
                val flareFreq = (p.flareCutoffHz * velBright * (0.35 + 0.85 * atk * flareEnv)).coerceIn(280.0, 14000.0)
                flareSvf.setCutoff(flareFreq)
            }
            flareEnv *= flareStep

            val bellFlare = flareSvf.process(dcFree + breath)
            val bodyColor = bellFlare + hornBody.processBandPass(bellFlare) * 0.25
            // Series Harmon/cup mute: attenuates open bell and routes through resonant mute formant
            val filtered = if (p.isMuted) {
                bodyColor * 0.22 + muteFormant.processBandPass(bodyColor) * 0.88
            } else {
                bodyColor
            }
            val driven = saturator.process(filtered * env)
            val dc = driven - dcIn + dcCoeff * dcOut
            dcIn = driven
            dcOut = dc
            val quant = SynthAudioCommon.quantizeVintage(dc, p.vintageMode)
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
