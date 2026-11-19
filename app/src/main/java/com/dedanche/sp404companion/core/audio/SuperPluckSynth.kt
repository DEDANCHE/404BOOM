package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [PLK] Super-Pluck & Snappy Filter-Pluck Engine.
 */
enum class SuperPluckGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Pluck Style (Wildcard)", "Any PLK", "Picks a fresh 16-pad super-pluck & filter-snap bank each roll"),
    PROG_HOUSE_PLK("Progressive & Deadmau5 Plucks", "Prog Plk", "Detuned 7-voice supersaw plucks, crisp 24dB filter snap & echo"),
    MELODIC_TRAP("Melodic Trap & Bell Plucks", "Trap Plk", "Snappy sub-backed plucks, glassy tri-saw leads & minor chord plucks"),
    SYNTHWAVE_80S("80s Synthwave & Outrun Plucks", "80s Pluck", "Warm Juno chorus plucks, analog bass plucks & BBD shimmer"),
    UKG_PLUCK("UKG & Bassline Bounce Plucks", "UKG Plk", "Tight sub-organ plucks, rubbery filter snaps & crisp 2-step chords"),
    TRANCE_ARP("Trance & Euphoric Arp Plucks", "Trance Plk", "Wide detuned unison plucks with shimmering dotted-8th tape echo"),
    AFRO_DANCEHALL_PLK("Afro-Dancehall & Tropical Pluck", "Trop Plk", "Warm kalimba-saw hybrid plucks, syncopated filter snap & slap echo"),
    HYPERPOP_GLITCH_PLK("Hyperpop & Bit-Spark Plucks", "Hyper Plk", "Ultra-bright detuned unison plucks, tight filter clicks & drive"),
    LOFI_TAPE_HARP("Lo-Fi Tape Harp & Koto Pluck", "Tape Plk", "Dusty 12-bit plucked synth strings with Juno chorus & warm echo")
}

data class SuperPluckPatch(
    val rootMidi: Int = 60,
    val isChord: Boolean = false,
    val chordQuality: ChordQuality = ChordQuality.MIN7,
    val unisonVoices: Int = 5,
    val detuneCents: Float = 16f,
    val subMix: Float = 0.28f,
    val filterStartHz: Float = 8600f,
    val filterEndHz: Float = 260f,
    val filterDecayMs: Float = 75f,
    val decayMs: Float = 340f,
    val resonanceQ: Float = 2.1f,
    val echoMix: Float = 0.28f,
    val echoMs: Float = 185f,
    val drive: Float = 0.16f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val isUkgClick: Boolean = false,
    val level: Float = 0.86f,
    val seed: Int = 1,
    val hasJunoChorus: Boolean = false
) {
    fun validated(): SuperPluckPatch {
        val safeEndHz = (if (filterEndHz.isFinite()) filterEndHz else 260f).coerceIn(80f, 4500f)
        val safeStartHz = (if (filterStartHz.isFinite()) filterStartHz else 8600f).coerceIn(maxOf(600f, safeEndHz), 16000f)
        return copy(
            rootMidi = rootMidi.coerceIn(24, 88),
            unisonVoices = unisonVoices.coerceIn(1, 7),
            detuneCents = (if (detuneCents.isFinite()) detuneCents else 16f).coerceIn(0f, 45f),
            subMix = (if (subMix.isFinite()) subMix else 0.28f).coerceIn(0f, 0.9f),
            filterStartHz = safeStartHz,
            filterEndHz = safeEndHz,
            filterDecayMs = (if (filterDecayMs.isFinite()) filterDecayMs else 75f).coerceIn(10f, 350f),
            decayMs = (if (decayMs.isFinite()) decayMs else 340f).coerceIn(60f, 1400f),
            resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 2.1f).coerceIn(0.6f, 6.5f),
            echoMix = (if (echoMix.isFinite()) echoMix else 0.28f).coerceIn(0f, 0.75f),
            echoMs = (if (echoMs.isFinite()) echoMs else 185f).coerceIn(60f, 450f),
            drive = (if (drive.isFinite()) drive else 0.16f).coerceIn(0f, 1f),
            level = (if (level.isFinite()) level else 0.86f).coerceIn(0f, 1f)
        )
    }
}

/**
 * Pure Kotlin [PLK] Super-Pluck & Snappy Filter-Pluck Synthesizer.
 *
 * Stacks 5-7 phase-randomized PolyBLEP saw/triangle oscillators + sub oscillator through a
 * fast exponential 24 dB/oct dual-stage resonant filter envelope and warm tape-echo feedback.
 */
object SuperPluckSynth {
    private const val SR = DrumSynth.SAMPLE_RATE

    fun resolveGenre(genre: SuperPluckGenre, random: Random): SuperPluckGenre {
        if (genre != SuperPluckGenre.ANY) return genre
        val pool = SuperPluckGenre.entries.filter { it != SuperPluckGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    fun generateRandomPluckKit(
        genre: SuperPluckGenre,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val g = resolveGenre(genre, random)
        val scalePool = scale.generateNotes(rootNote.coerceIn(24, 56), 24)
        fun pickMidi(minDeg: Int, maxDeg: Int): Int {
            val lo = minDeg.coerceIn(0, scalePool.lastIndex)
            val hi = maxDeg.coerceIn(lo, scalePool.lastIndex)
            return scalePool[random.nextInt(lo, hi + 1)]
        }

        var bassRoot = rootNote
        while (bassRoot < 28) bassRoot += 12
        while (bassRoot > 40) bassRoot -= 12
        val bassPool = scale.generateNotes(bassRoot, 8)
        val qualities = listOf(
            ChordQuality.MIN7,
            ChordQuality.SUS2,
            ChordQuality.MAJ7,
            ChordQuality.MIN9,
            ChordQuality.SUS4_7,
            ChordQuality.POWER_OCT
        )

        data class PadSpec(val name: String, val muteGroup: Int, val patch: SuperPluckPatch)
        val specs = (0 until 16).map { idx ->
            checkCancelled()
            val isBassPlk = idx < 4
            val isChord = idx >= 10 || (idx in 7..9 && random.nextFloat() < 0.35f)
            val midi = when {
                isBassPlk -> bassPool[if (idx == 0) 0 else random.nextInt(1, bassPool.size)]
                idx < 10 -> (pickMidi(4, 14) + 12).coerceIn(48, 78)
                else -> (pickMidi(8, 21) + 12).coerceIn(52, 86)
            }
            val q = qualities[random.nextInt(qualities.size)]
            val patch = buildPatch(g, midi, isBassPlk, isChord, q, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val name = when {
                isBassPlk -> "BPlk $noteLabel"
                isChord -> "Plk ${noteLabel}${q.shortLabel}"
                g == SuperPluckGenre.LOFI_TAPE_HARP -> "Harp $noteLabel"
                g == SuperPluckGenre.AFRO_DANCEHALL_PLK -> "Trop $noteLabel"
                else -> "Plk $noteLabel"
            }
            PadSpec(name, if (isBassPlk) ChokeGroups.BASS else 0, patch)
        }
        return AudioRenderWorkers.mapIndexed(specs) { idx, spec ->
            checkCancelled()
            val pcm = if (idx in activePadIndices) renderPad(spec.patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = spec.name, pcm = pcm, muteGroup = spec.muteGroup, pluckPatch = spec.patch)
        }
    }

    private fun buildPatch(
        genre: SuperPluckGenre,
        midi: Int,
        isBass: Boolean,
        isChord: Boolean,
        q: ChordQuality,
        rng: Random
    ): SuperPluckPatch {
        val cfg = when (genre) {
            SuperPluckGenre.PROG_HOUSE_PLK -> floatArrayOf(7f, 18f, 9200f, 220f, 82f, 360f, 0.34f)
            SuperPluckGenre.MELODIC_TRAP -> floatArrayOf(5f, 13f, 7400f, 280f, 64f, 310f, 0.24f)
            SuperPluckGenre.SYNTHWAVE_80S -> floatArrayOf(5f, 15f, 6800f, 240f, 90f, 380f, 0.28f)
            SuperPluckGenre.UKG_PLUCK -> floatArrayOf(3f, 10f, 6200f, 180f, 48f, 210f, 0.14f)
            SuperPluckGenre.TRANCE_ARP -> floatArrayOf(7f, 22f, 11000f, 300f, 95f, 420f, 0.42f)
            SuperPluckGenre.AFRO_DANCEHALL_PLK -> floatArrayOf(4f, 11f, 7800f, 260f, 58f, 280f, 0.32f)
            SuperPluckGenre.HYPERPOP_GLITCH_PLK -> floatArrayOf(7f, 26f, 12800f, 340f, 52f, 250f, 0.26f)
            SuperPluckGenre.LOFI_TAPE_HARP -> floatArrayOf(4f, 14f, 5400f, 210f, 85f, 410f, 0.36f)
            SuperPluckGenre.ANY -> floatArrayOf(5f, 16f, 8600f, 260f, 75f, 340f, 0.28f)
        }
        val voices = cfg[0]
        val detune = cfg[1]
        val fStart = cfg[2]
        val fEnd = cfg[3]
        val fDec = cfg[4]
        val dec = cfg[5]
        val echo = cfg[6]
        return SuperPluckPatch(
            rootMidi = midi,
            isChord = isChord,
            chordQuality = q,
            unisonVoices = if (isBass) 2 else voices.toInt(),
            detuneCents = if (isBass) 4f else (detune + (rng.nextFloat() - 0.5f) * 6f).coerceIn(3f, 38f),
            subMix = if (isBass) 0.55f else 0.16f + rng.nextFloat() * 0.14f,
            filterStartHz = fStart * (0.80f + rng.nextFloat() * 0.40f),
            filterEndHz = fEnd * (0.85f + rng.nextFloat() * 0.35f),
            filterDecayMs = fDec + rng.nextFloat() * 38f,
            decayMs = dec + rng.nextFloat() * 160f,
            resonanceQ = 1.5f + rng.nextFloat() * 1.6f,
            echoMix = if (isBass) 0.08f else (echo + (rng.nextFloat() - 0.5f) * 0.12f).coerceIn(0.05f, 0.65f),
            echoMs = 135f + rng.nextFloat() * 110f,
            drive = if (genre == SuperPluckGenre.HYPERPOP_GLITCH_PLK) 0.26f + rng.nextFloat() * 0.18f else 0.14f + rng.nextFloat() * 0.14f,
            vintageMode = if (genre == SuperPluckGenre.LOFI_TAPE_HARP) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
            isUkgClick = (genre == SuperPluckGenre.UKG_PLUCK || genre == SuperPluckGenre.AFRO_DANCEHALL_PLK),
            seed = rng.nextInt(1, 99999),
            hasJunoChorus = ((genre == SuperPluckGenre.SYNTHWAVE_80S || genre == SuperPluckGenre.LOFI_TAPE_HARP) && !isBass)
        )
    }

    fun renderPad(patch: SuperPluckPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val oversample = if (p.drive > 0.35f && p.rootMidi >= 60) 4 else 2
        val renderRate = SR * oversample
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = 0.65 + 0.35 * velNorm
        val tailExtraMs = if (p.echoMix > 0.05f) p.echoMs * 3.0f else 120f
        val totalSamples = ((p.decayMs * 2.8f + tailExtraMs) * SR / 1000f).roundToInt().coerceIn(4800, SR * 2)
        val rng = FastAudioRng(p.seed.toLong() * 42424243L + 5L)

        val intervals = if (p.isChord) p.chordQuality.intervals.toList() else listOf(0)
        val uCount = p.unisonVoices
        val totalOsc = intervals.size * uCount
        val oscFreqs = DoubleArray(totalOsc)
        val phases = DoubleArray(totalOsc) { rng.nextUnitDouble() }
        var k = 0
        for (semi in intervals) {
            val noteHz = Sub808Synth.midiToHz((p.rootMidi + semi).coerceIn(20, 96)).toDouble()
            for (u in 0 until uCount) {
                val spread = if (uCount == 1) 0.0 else (u.toDouble() / (uCount - 1) - 0.5) * 2.0
                oscFreqs[k++] = noteHz * 2.0.pow((spread * p.detuneCents) / 1200.0)
            }
        }

        val subHz = Sub808Synth.midiToHz((p.rootMidi - 12).coerceIn(20, 72)).toDouble()
        var subPhase = 0.0

        // Dual cascaded SVF for 24 dB/oct snappy pluck response
        val svf1 = ResonantSvf(p.filterStartHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val svf2 = ResonantSvf(p.filterStartHz.toDouble(), 0.85, renderRate)
        val postChain = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode, AntiAliasFilter.BUTTERWORTH_IIR, SR, oversample
        )

        val echoSamples = (p.echoMs * renderRate / 1000.0).roundToInt().coerceIn(400, renderRate)
        val echoBuf = DoubleArray(echoSamples)
        var echoIdx = 0
        var echoLp = 0.0
        val echoLpAlpha = 1.0 - poleAtRenderRate(0.45, oversample)
        val echoHp = ResonantSvf(280.0, 0.707, renderRate)

        // Juno BBD 2-tap Chorus for SYNTHWAVE_80S
        val chorusBufLen = (renderRate * 0.032).roundToInt()
        val chorusBuf = if (p.hasJunoChorus) DoubleArray(chorusBufLen) else null
        var chorusWrite = 0
        var chorusPh1 = rng.nextUnitDouble()
        var chorusPh2 = (chorusPh1 + 0.5).let { if (it >= 1.0) it - 1.0 else it }
        val chorusInc1 = 0.68 / renderRate
        val chorusInc2 = 0.85 / renderRate

        val out = ShortArray(totalSamples)
        val decayTau = p.decayMs / 1000.0 * 0.36
        val fDecayTau = p.filterDecayMs / 1000.0 * 0.45
        val ampDecayStep = exp(-1.0 / (renderRate * decayTau))
        val fDecayStep = exp(-1.0 / (renderRate * fDecayTau))
        val clickStep = exp(-1.0 / (renderRate * 0.0022))
        val ukgStep = exp(-1.0 / (renderRate * 0.008))
        var ampExpEnv = 1.0
        var fEnv = 1.0
        var clickEnv = 1.0
        var ukgEnv = 1.0

        val atkSamples = (renderRate * 0.0015).roundToInt().coerceAtLeast(12)
        val keyTrack = (0.78 + ((p.rootMidi - 36).coerceIn(0, 48) / 48.0) * 0.42) * velBright
        val trackedFilterStart = (p.filterStartHz * keyTrack).coerceIn(800.0, 16000.0)
        val oscNorm = 1.0 / sqrt(totalOsc.toDouble())

        val invAtkSamples = 1.0 / atkSamples
        val oscDts = DoubleArray(totalOsc) { oscFreqs[it] / renderRate }
        val subDt = subHz / renderRate
        val useSub = p.subMix > 0.001f
        val useEcho = p.echoMix > 0.001f

        var quietFrames = 0
        for (n in 0 until totalSamples * oversample) {
            if ((n and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }
            val atk = if (n < atkSamples) n * invAtkSamples else 1.0
            val ampEnv = atk * ampExpEnv
            ampExpEnv *= ampDecayStep
            if (n % (8 * oversample) == 0) {
                val cutoff = (p.filterEndHz + (trackedFilterStart - p.filterEndHz) * fEnv).coerceIn(60.0, 16000.0)
                svf1.setCutoff(cutoff)
                svf2.setCutoff(cutoff)
            }
            fEnv *= fDecayStep

            val dry = if (ampEnv > 1e-6) {
                var oscSum = 0.0
                for (i in 0 until totalOsc) {
                    val dt = oscDts[i]
                    var ph = phases[i] + dt
                    if (ph >= 1.0) ph -= 1.0
                    phases[i] = ph
                    val saw = 2.0 * ph - 1.0 - SynthAudioCommon.polyBlep(ph, dt)
                    oscSum += saw
                }
                oscSum *= oscNorm

                subPhase += subDt
                if (subPhase >= 1.0) subPhase -= 1.0
                val sub = if (useSub) SynthAudioCommon.fastSinNorm(subPhase) * p.subMix else 0.0

                val click = if (clickEnv > 1e-4) rng.nextSigned() * 0.14 * clickEnv else 0.0
                clickEnv *= clickStep
                val ukgTransient = if (p.isUkgClick && ukgEnv > 1e-4) {
                    val ph6 = subPhase * 6.0
                    val u = SynthAudioCommon.fastSinNorm(ph6 - ph6.toInt()) * 0.25 * ukgEnv
                    ukgEnv *= ukgStep
                    u
                } else 0.0

                // Attenuate pre-filter sum by 0.45 for clean resonant headroom, then restore after VCA
                svf2.process(svf1.process((oscSum + sub + click + ukgTransient) * 0.45)) * 2.1 * ampEnv
            } else 0.0

            val chorused = if (chorusBuf != null) {
                chorusBuf[chorusWrite] = dry
                val d1 = ((11.0 + 3.2 * SynthAudioCommon.fastSinNorm(chorusPh1)) * 0.001 * renderRate).coerceIn(2.0, (chorusBufLen - 2).toDouble())
                val pos1 = (chorusWrite - d1 + chorusBufLen) % chorusBufLen
                val i1a = pos1.toInt() % chorusBufLen
                val i1b = (i1a + 1) % chorusBufLen
                val f1 = pos1 - floor(pos1)
                val tap1 = chorusBuf[i1a] * (1.0 - f1) + chorusBuf[i1b] * f1

                val d2 = ((13.5 + 3.2 * SynthAudioCommon.fastSinNorm(chorusPh2)) * 0.001 * renderRate).coerceIn(2.0, (chorusBufLen - 2).toDouble())
                val pos2 = (chorusWrite - d2 + chorusBufLen) % chorusBufLen
                val i2a = pos2.toInt() % chorusBufLen
                val i2b = (i2a + 1) % chorusBufLen
                val f2 = pos2 - floor(pos2)
                val tap2 = chorusBuf[i2a] * (1.0 - f2) + chorusBuf[i2b] * f2

                chorusWrite = (chorusWrite + 1) % chorusBufLen
                chorusPh1 = (chorusPh1 + chorusInc1).let { if (it >= 1.0) it - 1.0 else it }
                chorusPh2 = (chorusPh2 + chorusInc2).let { if (it >= 1.0) it - 1.0 else it }
                dry * 0.72 + (tap1 + tap2) * 0.28
            } else dry

            val mixed = if (useEcho) {
                val echoSend = echoHp.processHighPass(chorused)
                val delayed = echoBuf[echoIdx]
                echoLp += echoLpAlpha * (delayed - echoLp)
                echoBuf[echoIdx] = (echoSend + echoLp * 0.38).coerceIn(-2.0, 2.0)
                echoIdx = (echoIdx + 1) % echoSamples
                chorused + echoLp * p.echoMix
            } else chorused
            val frame = n / oversample
            val fadeOut = if (frame > totalSamples - 160) (totalSamples - 1 - frame) / 160.0 else 1.0
            if (postChain.step(n, mixed, p.level * velNorm * fadeOut)) {
                val s = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                out[frame] = s
                if (frame > 4800 && ampExpEnv < 1.5e-5 && abs(s.toInt()) <= 1) {
                    if (++quietFrames >= echoSamples / oversample + 480) break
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
