package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [STB] 90s Club / UKG / House Stab Engine.
 */
enum class ClubStabGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Club Stab (Wildcard)", "Any STB", "Picks a fresh 16-pad 90s house, UKG & rave stab bank each roll"),
    HOUSE_90S_M1("90s House & M1 Organ", "90s M1", "Iconic M1 organ bass/chords, bright piano hammers & club slapback"),
    UKG_2STEP("UK Garage & Speed 2-Step", "UKG Stab", "Snappy minor-7th organ hits, punchy sub stabs & tight skippy chords"),
    JUNGLE_RAVE("90s Jungle & Rave Chords", "Rave Stb", "Detuned Juno/Alpha fifth stabs, M1 piano hits & warehouse slap"),
    DEEP_HOUSE("Deep House & Dub Chords", "Deep Hse", "Warm filtered minor-9th stabs, BBD chorus & smoky room tails"),
    FRENCH_TOUCH("French Touch & Disco Filter", "French Hse", "Phased resonant filter-swept chord stabs, sub-octave punches & grit"),
    DETROIT_TECHNO_CHORD("Detroit Techno Minor Stabs", "Detroit", "Deep dubby minor-9th saw/organ chords with warm tape echo & filter sweep"),
    HARDCORE_BREAKBEAT_92("92 Hardcore & Prodigy Rave", "92 Rave", "Raw 12-bit rave organ/piano stabs, fifth stacks & gritty overdrive"),
    AMAPIANO_JAZZ_CHORD("Amapiano Deep Rhodes/Organ", "Amapi Stb", "Soulful minor-9th/11th percussive organ & warm electric chord stabs")
}

data class ClubStabPatch(
    val rootMidi: Int = 57,
    val quality: ChordQuality = ChordQuality.MIN7,
    val organMix: Float = 0.65f, // 1.0 = M1 organ perc, 0.0 = Juno/rave saw stack
    val pianoHammer: Float = 0.38f,
    val detuneCents: Float = 14f,
    val cutoffHz: Float = 3600f,
    val resonanceQ: Float = 2.0f,
    val decayMs: Float = 270f,
    val slapEchoMix: Float = 0.22f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val isFrenchPhased: Boolean = false,
    val level: Float = 0.88f,
    val seed: Int = 1
) {
    fun validated(): ClubStabPatch = copy(
        rootMidi = rootMidi.coerceIn(28, 84),
        organMix = (if (organMix.isFinite()) organMix else 0.65f).coerceIn(0f, 1f),
        pianoHammer = (if (pianoHammer.isFinite()) pianoHammer else 0.38f).coerceIn(0f, 1f),
        detuneCents = (if (detuneCents.isFinite()) detuneCents else 14f).coerceIn(0f, 40f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 3600f).coerceIn(350f, 14000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 2.0f).coerceIn(0.6f, 6.0f),
        decayMs = (if (decayMs.isFinite()) decayMs else 270f).coerceIn(65f, 1200f),
        slapEchoMix = (if (slapEchoMix.isFinite()) slapEchoMix else 0.22f).coerceIn(0f, 0.7f),
        drive = (if (drive.isFinite()) drive else 0.22f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f)
    )
}

/**
 * Pure Kotlin [STB] 90s Club / UKG / House Stab Synthesizer (M1 & Juno Style).
 *
 * Combines M1-style percussive drawbar-organ harmonics + bright piano hammer transient +
 * detuned Juno saw stack through a resonant filter envelope and tight club room slapback.
 */
object ClubStabSynth {
    private const val SR = DrumSynth.SAMPLE_RATE

    fun resolveGenre(genre: ClubStabGenre, random: Random): ClubStabGenre {
        if (genre != ClubStabGenre.ANY) return genre
        val pool = ClubStabGenre.entries.filter { it != ClubStabGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    fun generateRandomClubStabKit(
        genre: ClubStabGenre,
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

        var bassRoot = rootNote
        while (bassRoot < 28) bassRoot += 12
        while (bassRoot > 40) bassRoot -= 12
        val subPool = scale.generateNotes(bassRoot, 8)
        val qualities = when (g) {
            ClubStabGenre.DEEP_HOUSE, ClubStabGenre.DETROIT_TECHNO_CHORD, ClubStabGenre.AMAPIANO_JAZZ_CHORD -> listOf(
                ChordQuality.MIN9, ChordQuality.MIN7, ChordQuality.DOM9, ChordQuality.SUS4_7, ChordQuality.MAJ7
            )
            ClubStabGenre.JUNGLE_RAVE, ClubStabGenre.HARDCORE_BREAKBEAT_92 -> listOf(
                ChordQuality.POWER_OCT, ChordQuality.MIN7, ChordQuality.SUS2, ChordQuality.POWER_OCT
            )
            else -> listOf(
                ChordQuality.MIN7, ChordQuality.MIN9, ChordQuality.POWER_OCT, ChordQuality.SUS4_7, ChordQuality.DOM9
            )
        }

        val specs = (0 until 16).map { idx ->
            checkCancelled()
            val isOrganSub = idx < 4
            val midi = when {
                isOrganSub -> subPool[if (idx == 0) 0 else random.nextInt(1, subPool.size)]
                idx < 10 -> (pickMidi(3, 12) + 12).coerceIn(45, 72)
                else -> (pickMidi(7, 19) + 12).coerceIn(50, 80)
            }
            val q = if (isOrganSub) ChordQuality.POWER_OCT else qualities[random.nextInt(qualities.size)]
            val patch = buildPatch(g, midi, isOrganSub, q, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val name = if (isOrganSub) "M1Sub $noteLabel" else "Stb ${noteLabel}${q.shortLabel}"
            val muteGroup = if (isOrganSub) ChokeGroups.BASS else ChokeGroups.CHORDS
            Triple(name, muteGroup, patch)
        }
        return AudioRenderWorkers.mapIndexed(specs) { idx, (name, muteGroup, patch) ->
            checkCancelled()
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = name, pcm = pcm, muteGroup = muteGroup, clubStabPatch = patch)
        }
    }

    private fun buildPatch(
        genre: ClubStabGenre,
        midi: Int,
        isOrganSub: Boolean,
        q: ChordQuality,
        rng: Random
    ): ClubStabPatch {
        val cfg = when (genre) {
            ClubStabGenre.HOUSE_90S_M1 -> floatArrayOf(0.85f, 0.52f, 10f, 4200f, 1.8f, 240f, 0.20f)
            ClubStabGenre.UKG_2STEP -> floatArrayOf(0.76f, 0.34f, 11f, 3200f, 2.2f, 185f, 0.14f)
            ClubStabGenre.JUNGLE_RAVE -> floatArrayOf(0.24f, 0.45f, 22f, 5600f, 2.4f, 290f, 0.30f)
            ClubStabGenre.DEEP_HOUSE -> floatArrayOf(0.45f, 0.22f, 14f, 2100f, 2.1f, 380f, 0.28f)
            ClubStabGenre.FRENCH_TOUCH -> floatArrayOf(0.18f, 0.30f, 18f, 3800f, 3.2f, 260f, 0.18f)
            ClubStabGenre.DETROIT_TECHNO_CHORD -> floatArrayOf(0.32f, 0.18f, 16f, 2400f, 2.8f, 420f, 0.38f)
            ClubStabGenre.HARDCORE_BREAKBEAT_92 -> floatArrayOf(0.58f, 0.68f, 25f, 6400f, 2.5f, 260f, 0.26f)
            ClubStabGenre.AMAPIANO_JAZZ_CHORD -> floatArrayOf(0.72f, 0.28f, 12f, 2800f, 1.9f, 350f, 0.24f)
            ClubStabGenre.ANY -> floatArrayOf(0.65f, 0.38f, 14f, 3600f, 2.0f, 270f, 0.22f)
        }
        val org = cfg[0]
        val hammer = cfg[1]
        val detune = cfg[2]
        val cutoff = cfg[3]
        val resQ = cfg[4]
        val dec = cfg[5]
        val slap = cfg[6]
        return ClubStabPatch(
            rootMidi = midi,
            quality = q,
            organMix = if (isOrganSub) 0.92f else (org + (rng.nextFloat() - 0.5f) * 0.16f).coerceIn(0.05f, 0.98f),
            pianoHammer = if (isOrganSub) 0.18f else (hammer + (rng.nextFloat() - 0.5f) * 0.16f).coerceIn(0.05f, 0.95f),
            detuneCents = (detune + (rng.nextFloat() - 0.5f) * 6f).coerceIn(3f, 36f),
            cutoffHz = cutoff * (0.78f + rng.nextFloat() * 0.44f),
            resonanceQ = (resQ + (rng.nextFloat() - 0.5f) * 0.6f).coerceIn(0.8f, 5.0f),
            decayMs = if (isOrganSub) 190f + rng.nextFloat() * 60f else dec + rng.nextFloat() * 140f,
            slapEchoMix = if (isOrganSub) 0.06f else (slap + (rng.nextFloat() - 0.5f) * 0.10f).coerceIn(0.04f, 0.58f),
            drive = when (genre) {
                ClubStabGenre.FRENCH_TOUCH, ClubStabGenre.HARDCORE_BREAKBEAT_92 -> 0.30f + rng.nextFloat() * 0.14f
                else -> 0.16f + rng.nextFloat() * 0.12f
            },
            vintageMode = when (genre) {
                ClubStabGenre.JUNGLE_RAVE, ClubStabGenre.HOUSE_90S_M1, ClubStabGenre.HARDCORE_BREAKBEAT_92 -> VintageMode.VINTAGE_12BIT
                ClubStabGenre.DETROIT_TECHNO_CHORD -> VintageMode.VINTAGE_12BIT
                else -> VintageMode.CLEAN_16BIT
            },
            isFrenchPhased = (genre == ClubStabGenre.FRENCH_TOUCH || (genre == ClubStabGenre.DETROIT_TECHNO_CHORD && rng.nextFloat() < 0.35f)),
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

    fun renderPad(patch: ClubStabPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val oversample = if (p.drive > 0.35f && p.rootMidi >= 60) 4 else 2
        val renderRate = SR * oversample
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = 0.65 + 0.35 * velNorm
        val totalSamples = ((p.decayMs * 2.6f + 250f) * SR / 1000f).roundToInt().coerceIn(4800, SR * 2)
        val rng = FastAudioRng(p.seed.toLong() * 618033988L + 3L)

        // Full chord intervals (preserves 9ths in MIN9/DOM9)
        val intervals = p.quality.intervals
        val voiceFreqs = DoubleArray(intervals.size * 2)
        val phases = DoubleArray(intervals.size * 2) { rng.nextUnitDouble() }
        val subPhases = DoubleArray(phases.size) { phases[it] * 0.5 }
        var vi = 0
        for (semi in intervals) {
            val hz = Sub808Synth.midiToHz((p.rootMidi + semi).coerceIn(24, 92)).toDouble()
            voiceFreqs[vi++] = hz * 2.0.pow(-p.detuneCents / 2400.0)
            voiceFreqs[vi++] = hz * 2.0.pow(p.detuneCents / 2400.0)
        }

        val svf = ResonantSvf(p.cutoffHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val slapHp = ResonantSvf(240.0, 0.707, renderRate)
        val slapLpAlpha = 1.0 - exp(-2.0 * PI * 4200.0 / renderRate)
        var slapLpState = 0.0
        val postChain = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode, AntiAliasFilter.BUTTERWORTH_IIR, SR, oversample
        )

        val slapSamples = (renderRate * 0.088).roundToInt()
        val slapBuf = DoubleArray(slapSamples)
        var slapIdx = 0
        // 4-stage allpass phaser state for French Touch deep notch sweeps
        var ap1X1 = 0.0; var ap1Y1 = 0.0
        var ap2X1 = 0.0; var ap2Y1 = 0.0
        var ap3X1 = 0.0; var ap3Y1 = 0.0
        var ap4X1 = 0.0; var ap4Y1 = 0.0
        val phaserStartPhase = rng.nextUnitDouble()

        val out = ShortArray(totalSamples)
        val decayTau = p.decayMs / 1000.0 * 0.38
        val envStep = exp(-1.0 / (renderRate * decayTau))
        var expEnv = 1.0
        val percStep = exp(-1.0 / (renderRate * 0.016))
        var percClickEnv = 1.0
        val hammerStep = exp(-1.0 / (renderRate * 0.0045))
        var hammerEnv = 1.0
        val svfEnvStep = exp(-1.0 / (renderRate * (decayTau * 0.72)))
        var svfEnv = 1.0
        val atkSamples = (renderRate * 0.0012).roundToInt().coerceAtLeast(10)
        val invAtkSamples = 1.0 / atkSamples
        val voiceNorm = 1.0 / sqrt(voiceFreqs.size.toDouble())
        val voiceDts = DoubleArray(voiceFreqs.size) { voiceFreqs[it] / renderRate }
        val useOrgan = p.organMix > 0.001f
        val useSaw = p.organMix < 0.999f
        val useHammer = p.pianoHammer > 0.001f
        val useSlap = p.slapEchoMix > 0.001f
        val invFade160 = 1.0 / 160.0
        val organMixD = p.organMix.toDouble()
        val sawMixD = 1.0 - organMixD
        var phaserLfoPhase = phaserStartPhase
        val phaserLfoInc = 1.6 / renderRate
        var phaserCoefficient = allPassAtRenderRate(0.61, oversample)

        var quietFrames = 0
        for (n in 0 until totalSamples * oversample) {
            if ((n and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }
            val atk = if (n < atkSamples) n * invAtkSamples else 1.0
            val env = atk * expEnv
            expEnv *= envStep

            var dry = if (env > 1e-6) {
                var organSum = 0.0
                var sawSum = 0.0
                val percActive = percClickEnv > 1e-4
                val percFactor = if (percActive) 0.40 + 0.60 * percClickEnv else 0.40
                for (i in voiceDts.indices) {
                    val dt = voiceDts[i]
                    var ph = phases[i] + dt
                    if (ph >= 1.0) ph -= floor(ph)
                    phases[i] = ph
                    var subPh = subPhases[i] + dt * 0.5
                    if (subPh >= 1.0) subPh -= floor(subPh)
                    subPhases[i] = subPh
                    if (useOrgan) {
                        val ph2 = ph * 2.0
                        val ph2Wrap = if (ph2 >= 1.0) ph2 - 1.0 else ph2
                        // True Korg M1 organ drawbars: 16' sub-octave (0.5x) + 8' (1x) + 4' (2x) + percussive 2-2/3' (3x)
                        var org = SynthAudioCommon.fastSinNorm(subPh) * 0.58 +
                            SynthAudioCommon.fastSinNorm(ph) * 0.48 +
                            SynthAudioCommon.fastSinNorm(ph2Wrap) * 0.30 * percFactor
                        if (percActive) {
                            val ph3 = ph * 3.0 + 0.12
                            org += SynthAudioCommon.fastSinNorm(ph3 - ph3.toInt()) * 0.24 * percClickEnv
                        }
                        organSum += org
                    }
                    if (useSaw) {
                        sawSum += (2.0 * ph - 1.0 - SynthAudioCommon.polyBlep(ph, dt))
                    }
                }
                percClickEnv *= percStep
                val source = (organSum * organMixD + sawSum * sawMixD) * voiceNorm
                val hammer = if (useHammer && hammerEnv > 1e-4) rng.nextSigned() * 0.22 * p.pianoHammer * hammerEnv else 0.0
                hammerEnv *= hammerStep

                if (n % (8 * oversample) == 0) {
                    svf.setCutoff((p.cutoffHz * velBright * (0.28 + 0.92 * svfEnv)).coerceIn(220.0, 14000.0))
                }
                svfEnv *= svfEnvStep
                svf.process((source + hammer) * 0.55) * 1.75 * env
            } else 0.0
            if (p.isFrenchPhased && dry != 0.0) {
                if (n % (8 * oversample) == 0) {
                    val reference = 0.35 + 0.52 * (0.5 + 0.5 * SynthAudioCommon.fastSinNorm(phaserLfoPhase))
                    phaserCoefficient = allPassAtRenderRate(reference, oversample)
                }
                val sweep = phaserCoefficient
                phaserLfoPhase += phaserLfoInc
                if (phaserLfoPhase >= 1.0) phaserLfoPhase -= 1.0
                val y1 = -sweep * dry + ap1X1 + sweep * ap1Y1; ap1X1 = dry; ap1Y1 = y1
                val y2 = -sweep * y1 + ap2X1 + sweep * ap2Y1; ap2X1 = y1; ap2Y1 = y2
                val y3 = -sweep * y2 + ap3X1 + sweep * ap3Y1; ap3X1 = y2; ap3Y1 = y3
                val y4 = -sweep * y3 + ap4X1 + sweep * ap4Y1; ap4X1 = y3; ap4Y1 = y4
                dry = dry * 0.5 + y4 * 0.5
            }

            val wet = if (useSlap) {
                val slapSend = slapHp.processHighPass(dry)
                val rawSlap = slapBuf[slapIdx]
                slapLpState += slapLpAlpha * (rawSlap - slapLpState)
                slapBuf[slapIdx] = (slapSend * 0.75 + slapLpState * 0.24).coerceIn(-2.0, 2.0)
                slapIdx = (slapIdx + 1) % slapSamples
                dry + slapLpState * p.slapEchoMix
            } else {
                dry
            }

            val frame = n / oversample
            val fadeOut = if (frame > totalSamples - 160) (totalSamples - 1 - frame) * invFade160 else 1.0
            if (postChain.step(n, wet, p.level * velNorm * fadeOut)) {
                val s = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                out[frame] = s
                if (frame > 4800 && expEnv < 1.5e-5 && abs(s.toInt()) <= 1) {
                    if (++quietFrames >= slapSamples / oversample + 480) break
                } else {
                    quietFrames = 0
                }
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
