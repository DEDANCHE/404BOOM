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
        level = (if (level.isFinite()) level else 0.86f).coerceIn(0f, 1f)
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

        data class PadSpec(val name: String, val muteGroup: Int, val patch: BrassHornPatch)
        val specs = (0 until 16).map { idx ->
            checkCancelled()
            val isSubBlast = idx < 4
            val isChord = idx >= 9 || (idx in 6..8 && random.nextFloat() < 0.35f)
            val midi = when {
                isSubBlast -> (pickMidi(0, 5) - 12).coerceIn(24, 48)
                idx < 10 -> (pickMidi(4, 14) + 12).coerceIn(36, 74)
                else -> (pickMidi(7, 19) + 12).coerceIn(44, 80)
            }
            val quality = qualities[random.nextInt(qualities.size)]
            val patch = buildPatch(g, idx, midi, isSubBlast, isChord, quality, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val name = when {
                isSubBlast -> if (g == BrassHornGenre.AFROBEAT_HORNS) "Bari $noteLabel" else "Tuba $noteLabel"
                isChord -> "Horn ${noteLabel}${quality.shortLabel}"
                g == BrassHornGenre.JAZZ_MUTED -> "Mute $noteLabel"
                g == BrassHornGenre.REGGAE_STEPPERS_HORN -> "DubBrs $noteLabel"
                else -> "Brs $noteLabel"
            }
            val muteGroup = when {
                isSubBlast -> ChokeGroups.BASS
                isChord -> ChokeGroups.CHORDS
                else -> 0
            }
            PadSpec(name, muteGroup, patch)
        }
        return AudioRenderWorkers.mapIndexed(specs) { idx, spec ->
            checkCancelled()
            val pcm = if (idx in activePadIndices) renderPad(spec.patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = spec.name, pcm = pcm, muteGroup = spec.muteGroup, brassPatch = spec.patch)
        }
    }

    private fun buildPatch(
        genre: BrassHornGenre,
        padIdx: Int,
        midi: Int,
        isSubBlast: Boolean,
        isChord: Boolean,
        quality: ChordQuality,
        rng: Random
    ): BrassHornPatch {
        val isStaccatoPop = padIdx in 4..5 && genre in setOf(
            BrassHornGenre.FUNK_SECTION,
            BrassHornGenre.AFROBEAT_HORNS,
            BrassHornGenre.JAZZ_MUTED
        )
        val isBrassSwell = padIdx >= 12 && genre in setOf(
            BrassHornGenre.TRAP_TUBA,
            BrassHornGenre.DRILL_DARK_BRASS,
            BrassHornGenre.ORCH_STAB,
            BrassHornGenre.REGGAE_STEPPERS_HORN
        )
        val (lipBuzz, flareHz, scoop, detune, baseDecay) = when (genre) {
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
        val decay = when {
            isStaccatoPop -> (baseDecay * 0.48f).coerceIn(85f, 165f)
            isBrassSwell -> (baseDecay * 1.25f).coerceIn(280f, 820f)
            else -> baseDecay
        }
        val baseAttack = when (genre) {
            BrassHornGenre.FUNK_SECTION, BrassHornGenre.AFROBEAT_HORNS -> 5f + rng.nextFloat() * 7f
            BrassHornGenre.DRILL_DARK_BRASS, BrassHornGenre.REGGAE_STEPPERS_HORN -> 22f + rng.nextFloat() * 26f
            else -> 12f + rng.nextFloat() * 16f
        }
        val attackMs = when {
            isStaccatoPop -> (baseAttack * 0.7f).coerceIn(3f, 10f)
            isBrassSwell -> (baseAttack + 22f + rng.nextFloat() * 18f).coerceIn(20f, 78f)
            else -> baseAttack
        }
        val growlBoost = if (isSubBlast && padIdx >= 2 && genre in setOf(BrassHornGenre.TRAP_TUBA, BrassHornGenre.DRILL_DARK_BRASS)) 0.12f else 0f
        return BrassHornPatch(
            rootMidi = midi,
            isChordStab = isChord,
            chordQuality = quality,
            lipBuzz = (lipBuzz + growlBoost + (rng.nextFloat() - 0.3f) * 0.16f).coerceIn(0.2f, 0.98f),
            flareCutoffHz = flareHz * (0.80f + rng.nextFloat() * 0.40f),
            scoopSemis = scoop * (0.75f + rng.nextFloat() * 0.50f),
            scoopMs = if (isStaccatoPop) 8f + rng.nextFloat() * 12f else 14f + rng.nextFloat() * 28f,
            sectionDetuneCents = (detune + (rng.nextFloat() - 0.5f) * 8f).coerceIn(2f, 38f),
            decayMs = decay,
            attackMs = attackMs,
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

    private fun polyBlep(t: Double, dt: Double): Double {
        if (!dt.isFinite() || dt <= 0.0) return 0.0
        return when {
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
    }

    fun renderPad(patch: BrassHornPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        checkCancelled()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(0)
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = 0.65 + 0.35 * velNorm
        val oversample = if (p.drive > 0.35f || p.rootMidi >= 72) 4 else 2
        val renderRate = SR * oversample
        val attackSec = p.attackMs / 1000.0
        val decayTau = (p.decayMs / 1000.0 * 0.42).coerceAtLeast(0.025)
        val totalSamples = ((attackSec + decayTau * 5.2 + 0.04) * SR).roundToInt().coerceIn(2400, SR * 3)
        val rng = FastAudioRng(p.seed.toLong() * 1315423911L + 7L)

        val intervals = if (p.isChordStab) p.chordQuality.intervals.toList() else listOf(0)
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

        val rootHz = Sub808Synth.midiToHz(p.rootMidi).toDouble()
        val bodyCenterHz = when {
            rootHz < 95.0 -> 320.0
            rootHz < 220.0 -> 680.0
            else -> 1220.0
        }
        val flareSvf = ResonantSvf(p.flareCutoffHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val boreSvf = ResonantSvf((p.flareCutoffHz * 1.35).coerceIn(500.0, 15000.0), 0.72, renderRate)
        val hornBody = ResonantSvf(bodyCenterHz, 1.75, renderRate)
        val breathChiff = ResonantSvf(2400.0, 1.4, renderRate)
        val muteCenterHz = 1480.0 + (abs(p.seed) % 780).toDouble()
        val muteFormant = ResonantSvf(muteCenterHz, 2.6, renderRate)
        val postChain = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode, AntiAliasFilter.BUTTERWORTH_IIR, SR, oversample
        )

        val scoopTau = p.scoopMs / 1000.0
        val envStep = exp(-1.0 / (renderRate * decayTau))
        var expEnv = 1.0
        val scoopStep = exp(-1.0 / (renderRate * scoopTau))
        var scoopEnv = 1.0
        val breathStep = exp(-1.0 / (renderRate * (attackSec * 1.8 + 0.012)))
        var breathEnv = 1.0
        val flareStep = exp(-1.0 / (renderRate * (decayTau * 0.85)))
        var flareEnv = 1.0

        val out = ShortArray(totalSamples)
        val voiceNorm = 1.0 / sqrt(voiceCount.toDouble())
        val fadeSamples = (totalSamples * 0.14).roundToInt().coerceIn((SR * 0.030).roundToInt(), (SR * 0.140).roundToInt())
        val invFadeSamples = 1.0 / fadeSamples
        val invRenderRate = 1.0 / renderRate
        val invAttackSec = 1.0 / attackSec
        val invVibTau = -1.0 / 0.11
        val invSr038 = 1.0 / (SR * 0.38)
        val minDt = 20.0 * invRenderRate
        val voiceBaseDts = DoubleArray(voiceCount) { voiceFreqs[it] * invRenderRate }
        val vibRateIncs = DoubleArray(voiceCount) { vibRates[it] * invRenderRate }
        val vibPhases = DoubleArray(voiceCount)

        for (i in 0 until totalSamples * oversample) {
            if ((i and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }
            val t = i * invRenderRate
            val atk = (t * invAttackSec).coerceIn(0.0, 1.0)
            val env = atk * expEnv
            expEnv *= envStep
            val scoopMult = if (scoopEnv > 1e-4) 2.0.pow((p.scoopSemis * scoopEnv) / 12.0) else 1.0
            scoopEnv *= scoopStep
            val vibDepth = 0.0016 * (1.0 - exp(t * invVibTau))
            val brassBloom = 0.35 + 0.65 * atk * flareEnv
            val lipBias = 0.16 * atk * flareEnv
            val lipDriveScale = p.lipBuzz * (0.75 + 1.55 * brassBloom)

            var sum = 0.0
            for (v in 0 until voiceCount) {
                var vp = vibPhases[v] + vibRateIncs[v]
                if (vp >= 1.0) vp -= 1.0
                vibPhases[v] = vp
                val microVib = 1.0 + vibDepth * SynthAudioCommon.fastSinNorm(vp)
                val dt = (voiceBaseDts[v] * scoopMult * microVib).coerceIn(minDt, 0.24)
                var ph = phases[v] + dt
                if (ph >= 1.0) ph -= 1.0
                phases[v] = ph
                // PolyBLEP sawtooth + asymmetric envelope-coupled lip-reed waveshaping (even + odd harmonics)
                val saw = 2.0 * ph - 1.0 - polyBlep(ph, dt)
                val freq = dt * renderRate
                val hfTame = (1.0 - (freq * invSr038).coerceIn(0.0, 0.55))
                val dynLipDrive = 1.05 + lipDriveScale * hfTame
                val reed = tanh((saw + 0.35 * SynthAudioCommon.fastSinNorm(ph) + lipBias) * dynLipDrive)
                sum += reed
            }
            sum *= voiceNorm

            val breath = if (breathEnv > 1e-4) breathChiff.processBandPass(rng.nextSigned() * 0.14) * breathEnv else 0.0
            breathEnv *= breathStep
            // Control-rate dynamic 24 dB/oct brass bell flare cutoff update
            if ((i and 15) == 0) {
                val flareFreq = (p.flareCutoffHz * velBright * (0.35 + 0.85 * atk * flareEnv)).coerceIn(280.0, 14000.0)
                flareSvf.setCutoff(flareFreq)
                boreSvf.setCutoff((flareFreq * 1.35).coerceIn(400.0, 15000.0))
            }
            flareEnv *= flareStep

            val bellFlare = boreSvf.process(flareSvf.process(sum + breath))
            val bodyColor = bellFlare + hornBody.processBandPass(bellFlare) * 0.28
            // Series Harmon/cup mute: attenuates open bell and routes through resonant mute formant
            val filtered = if (p.isMuted) {
                bodyColor * 0.22 + muteFormant.processBandPass(bodyColor) * 0.88
            } else {
                bodyColor
            }
            val frame = i / oversample
            val fadeOut = if (frame >= totalSamples - fadeSamples) {
                val rem = (totalSamples - 1 - frame).coerceAtLeast(0).toDouble() * invFadeSamples
                0.5 * (1.0 - cos(PI * rem))
            } else 1.0
            if (postChain.step(i, filtered * env * 0.72, p.level * velNorm * fadeOut)) {
                out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
        val microFade = minOf(32, out.size / 4)
        for (f in 0 until microFade) {
            val w = 0.5 * (1.0 - cos(PI * f / microFade))
            out[f] = (out[f] * w).roundToInt().toShort()
            out[out.lastIndex - f] = (out[out.lastIndex - f] * w).roundToInt().toShort()
        }
        FloatRenderCapture.applyMicroFade(microFade)
        return SynthAudioCommon.trimRenderedTail(out)
    }
}
