package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [PLK] Super-Pluck, Karplus String & Modal Pluck Engine.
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

/**
 * Synthesis architecture per [PLK] pad: physical plucked string, modal idiophone, FM bell/donk, or analog supersaw.
 */
enum class PluckEngineMode(val label: String, val shortTag: String) {
    AUTO("Auto Pluck", "Plk"),
    SUPERSAW_DEADMAU5("7-Voice SuperSaw Pluck", "SSaw"),
    KARPLUS_HARP_KOTO("Karplus Harp / Koto", "Harp"),
    KALIMBA_MARIMBA("Modal Kalimba / Trop", "Klmb"),
    TRAP_GLASS_BELL("Glassy FM Bell Pluck", "Bell"),
    UKG_FM_DONK("UKG FM Donk / Organ", "Donk"),
    JUNO_ANALOG_PLUCK("Juno-106 Analog Pluck", "Juno"),
    HYPERPOP_CRYSTAL("Hyperpop Crystal Spark", "Hypr")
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
    val hasJunoChorus: Boolean = false,
    val engineMode: PluckEngineMode = PluckEngineMode.AUTO,
    val pickPosition: Float = 0.22f,
    val strumMs: Float = 0f,
    val roomMix: Float = 0.16f,
    val pitchSnapSemis: Float = 0.8f
) {
    fun resolvedMode(): PluckEngineMode = when {
        engineMode != PluckEngineMode.AUTO -> engineMode
        isUkgClick -> PluckEngineMode.UKG_FM_DONK
        hasJunoChorus && vintageMode == VintageMode.VINTAGE_12BIT -> PluckEngineMode.KARPLUS_HARP_KOTO
        hasJunoChorus -> PluckEngineMode.JUNO_ANALOG_PLUCK
        else -> PluckEngineMode.SUPERSAW_DEADMAU5
    }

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
            level = (if (level.isFinite()) level else 0.86f).coerceIn(0f, 1f),
            pickPosition = (if (pickPosition.isFinite()) pickPosition else 0.22f).coerceIn(0.08f, 0.45f),
            strumMs = (if (strumMs.isFinite()) strumMs else 0f).coerceIn(0f, 22f),
            roomMix = (if (roomMix.isFinite()) roomMix else 0.16f).coerceIn(0f, 0.48f),
            pitchSnapSemis = (if (pitchSnapSemis.isFinite()) pitchSnapSemis else 0.8f).coerceIn(0f, 4f)
        )
    }
}

/**
 * Pure Kotlin [PLK] Physical String, Modal Idiophone & Super-Pluck Synthesizer.
 *
 * Built from zero around 7 dedicated pluck architectures:
 * 1. SUPERSAW_DEADMAU5: Roland JP-8000 / Virus TI asymmetric 7-voice supersaw (175 Hz HP side trim),
 *    dual-slope snappy concave 24 dB/oct ladder filter punch, 4.8 ms pitch-snap transient, woody plectrum,
 *    and clean parallel sub anchor.
 * 2. KARPLUS_HARP_KOTO: Dual-polarization coupled Extended Karplus-Strong physical plucked string per note
 *    (vertical bridge-coupled attack plane + horizontal long-sustain plane with subtle +2.6c beat shimmer),
 *    pick-position comb filtering, exact LP+stiffness allpass phase compensation, and 3-formant soundboard.
 * 3. KALIMBA_MARIMBA: Alternating African Kalimba metal-tine (with velocity-gated buzz ring shimmer) &
 *    Tropical Rosewood Marimba modal bar (1x, 2.756x/3.982x, 5.40x) + hollow gourd cavity + warm saw blend.
 * 4. TRAP_GLASS_BELL: 3-operator glassy DX/Omnisphere FM bell (3.0x/3.5x + inharmonic 2.76x/4.07x chimes)
 *    + tri-saw core + octave-shimmer crystalline room halo.
 * 5. UKG_FM_DONK: Hollow 2x+3x FM rubbery donk bounce + M1 16'+8' organ sub-knock + 45 Hz sub-tight HPF.
 * 6. JUNO_ANALOG_PLUCK: Phase-locked Juno-60/106 DCO (saw + PWM pulse + square sub), dual-slope 24 dB
 *    analog filter punch, Juno HPF bass bump, and Hermite 3-phase BBD chorus.
 * 7. HYPERPOP_CRYSTAL: Wide 7-voice supersaw + 5.01x metallic FM chime + transient ADAA crystal wavefold
 *    spark + octave shimmer room halo.
 *
 * Finished with Hermite BBD chorus, Hadamard-diffused shimmer/room space, and dotted-8th wow-modulated tape echo.
 */
object SuperPluckSynth {
    private const val SR = DrumSynth.SAMPLE_RATE
    private const val TWO_PI = 2.0 * PI
    private const val INV_TWO_PI = 1.0 / TWO_PI

    private val UNISON_SPREAD_7 = doubleArrayOf(-1.0, -0.62, -0.26, 0.0, 0.26, 0.62, 1.0)
    private val UNISON_GAIN_7 = doubleArrayOf(0.72, 0.84, 0.94, 1.15, 0.94, 0.84, 0.72)

    fun resolveGenre(genre: SuperPluckGenre, random: Random): SuperPluckGenre {
        if (genre != SuperPluckGenre.ANY) return genre
        val pool = SuperPluckGenre.entries.filter { it != SuperPluckGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    private fun inScaleRegister(targetMidi: Int, rootNote: Int, scale: MusicalScale, range: IntRange): Int {
        var folded = targetMidi
        while (folded < range.first) folded += 12
        while (folded > range.last) folded -= 12
        val pitchClasses = scale.intervals.map { Math.floorMod(it, 12) }.toSet()
        val candidates = range.filter { Math.floorMod(it - rootNote, 12) in pitchClasses }
        if (candidates.isEmpty()) return folded.coerceIn(range)
        return candidates.minBy { abs(it - folded) }
    }

    private fun diatonicPluckChordQuality(
        chordMidi: Int,
        rootNote: Int,
        scale: MusicalScale,
        fallbackPool: List<ChordQuality>,
        rng: Random
    ): ChordQuality {
        val mask = scale.intervals.map { Math.floorMod(it, 12) }.toSet()
        fun hasInterval(semi: Int) = Math.floorMod(chordMidi + semi - rootNote, 12) in mask
        val hasMin3 = hasInterval(3)
        val hasMaj3 = hasInterval(4)
        val hasMaj7 = hasInterval(11)
        return when {
            hasMin3 -> if (rng.nextBoolean()) ChordQuality.MIN9 else ChordQuality.MIN7
            hasMaj3 -> if (hasMaj7) ChordQuality.MAJ7 else ChordQuality.SUS4_7
            else -> if (rng.nextBoolean()) ChordQuality.SUS2 else fallbackPool[rng.nextInt(fallbackPool.size)]
        }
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
        val baseRoot = rootNote.coerceIn(24, 56)
        val scalePool = scale.generateNotes(baseRoot, 24)
        fun degreeMidi(deg: Int): Int = scalePool[deg.coerceIn(0, scalePool.lastIndex)]

        var bassRoot = rootNote
        while (bassRoot < 28) bassRoot += 12
        while (bassRoot > 40) bassRoot -= 12
        val bassPool = scale.generateNotes(bassRoot, 8)
        val bassDegrees = intArrayOf(0, 4, 3, 5)
        val leadDegrees = intArrayOf(7, 8, 9, 11, 12, 14)
        val chordDegrees = intArrayOf(7, 9, 10, 11, 12, 14)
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
                isBassPlk -> {
                    val deg = if (idx == 0) 0 else (bassDegrees[idx] + random.nextInt(0, 2)).coerceIn(1, bassPool.lastIndex)
                    inScaleRegister(bassPool[deg], bassRoot, scale, 28..46)
                }
                idx < 10 -> {
                    val baseDeg = leadDegrees[(idx - 4).coerceIn(0, leadDegrees.lastIndex)]
                    val jitter = if (idx > 4 && random.nextFloat() < 0.35f) 1 else 0
                    inScaleRegister(degreeMidi(baseDeg + jitter) + 12, baseRoot, scale, 48..78)
                }
                else -> {
                    val baseDeg = chordDegrees[(idx - 10).coerceIn(0, chordDegrees.lastIndex)]
                    val jitter = if (random.nextFloat() < 0.35f) 1 else 0
                    inScaleRegister(degreeMidi(baseDeg + jitter) + 12, baseRoot, scale, 52..82)
                }
            }
            val q = if (isChord) {
                diatonicPluckChordQuality(midi, baseRoot, scale, qualities, random)
            } else {
                qualities[random.nextInt(qualities.size)]
            }
            val patch = buildPatch(g, idx, midi, isBassPlk, isChord, q, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val modeTag = patch.resolvedMode().shortTag
            val name = when {
                isBassPlk -> "BPlk $noteLabel"
                isChord -> "$modeTag ${noteLabel}${q.shortLabel}"
                else -> "$modeTag $noteLabel"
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
        padIdx: Int,
        midi: Int,
        isBass: Boolean,
        isChord: Boolean,
        q: ChordQuality,
        rng: Random
    ): SuperPluckPatch {
        val mode = when (genre) {
            SuperPluckGenre.PROG_HOUSE_PLK -> PluckEngineMode.SUPERSAW_DEADMAU5
            SuperPluckGenre.MELODIC_TRAP -> if (isBass) PluckEngineMode.SUPERSAW_DEADMAU5 else PluckEngineMode.TRAP_GLASS_BELL
            SuperPluckGenre.SYNTHWAVE_80S -> PluckEngineMode.JUNO_ANALOG_PLUCK
            SuperPluckGenre.UKG_PLUCK -> PluckEngineMode.UKG_FM_DONK
            SuperPluckGenre.TRANCE_ARP -> PluckEngineMode.SUPERSAW_DEADMAU5
            SuperPluckGenre.AFRO_DANCEHALL_PLK -> if (isBass) PluckEngineMode.UKG_FM_DONK else PluckEngineMode.KALIMBA_MARIMBA
            SuperPluckGenre.HYPERPOP_GLITCH_PLK -> PluckEngineMode.HYPERPOP_CRYSTAL
            SuperPluckGenre.LOFI_TAPE_HARP -> PluckEngineMode.KARPLUS_HARP_KOTO
            SuperPluckGenre.ANY -> PluckEngineMode.SUPERSAW_DEADMAU5
        }

        val cfg = when (genre) {
            SuperPluckGenre.PROG_HOUSE_PLK -> floatArrayOf(7f, 19f, 9400f, 220f, 82f, 360f, 0.34f, 0.20f)
            SuperPluckGenre.MELODIC_TRAP -> floatArrayOf(4f, 11f, 7800f, 320f, 68f, 340f, 0.26f, 0.25f)
            SuperPluckGenre.SYNTHWAVE_80S -> floatArrayOf(4f, 14f, 6800f, 240f, 90f, 380f, 0.28f, 0.18f)
            SuperPluckGenre.UKG_PLUCK -> floatArrayOf(3f, 9f, 6400f, 190f, 46f, 210f, 0.14f, 0.12f)
            SuperPluckGenre.TRANCE_ARP -> floatArrayOf(7f, 23f, 11200f, 300f, 95f, 420f, 0.44f, 0.27f)
            SuperPluckGenre.AFRO_DANCEHALL_PLK -> floatArrayOf(3f, 9f, 7600f, 300f, 62f, 310f, 0.30f, 0.18f)
            SuperPluckGenre.HYPERPOP_GLITCH_PLK -> floatArrayOf(7f, 26f, 12800f, 360f, 52f, 260f, 0.26f, 0.22f)
            SuperPluckGenre.LOFI_TAPE_HARP -> floatArrayOf(2f, 8f, 6200f, 380f, 110f, 490f, 0.34f, 0.24f)
            SuperPluckGenre.ANY -> floatArrayOf(5f, 16f, 8600f, 260f, 75f, 340f, 0.28f, 0.18f)
        }

        val pickPos = when {
            mode == PluckEngineMode.KARPLUS_HARP_KOTO && padIdx % 2 == 0 -> 0.11f + rng.nextFloat() * 0.06f
            mode == PluckEngineMode.KARPLUS_HARP_KOTO -> 0.24f + rng.nextFloat() * 0.12f
            else -> 0.22f
        }
        val strum = when {
            !isChord || isBass -> 0f
            mode == PluckEngineMode.KARPLUS_HARP_KOTO -> 8f + rng.nextFloat() * 10f
            mode == PluckEngineMode.KALIMBA_MARIMBA -> 4f + rng.nextFloat() * 7f
            mode == PluckEngineMode.TRAP_GLASS_BELL -> 3f + rng.nextFloat() * 6f
            else -> 0f
        }
        val pitchSnap = when (mode) {
            PluckEngineMode.SUPERSAW_DEADMAU5 -> 1.1f + rng.nextFloat() * 0.6f
            PluckEngineMode.UKG_FM_DONK -> 1.9f + rng.nextFloat() * 1.0f
            PluckEngineMode.HYPERPOP_CRYSTAL -> 1.4f + rng.nextFloat() * 0.9f
            PluckEngineMode.KARPLUS_HARP_KOTO -> 0.32f
            else -> 0.5f
        }

        return SuperPluckPatch(
            rootMidi = midi,
            isChord = isChord,
            chordQuality = q,
            unisonVoices = if (isBass) 2 else cfg[0].toInt(),
            detuneCents = if (isBass) 4f else (cfg[1] + (rng.nextFloat() - 0.5f) * 6f).coerceIn(3f, 38f),
            subMix = if (isBass) 0.58f else 0.16f + rng.nextFloat() * 0.14f,
            filterStartHz = cfg[2] * (0.82f + rng.nextFloat() * 0.36f),
            filterEndHz = cfg[3] * (0.85f + rng.nextFloat() * 0.35f),
            filterDecayMs = cfg[4] + rng.nextFloat() * 36f,
            decayMs = cfg[5] + rng.nextFloat() * 160f,
            resonanceQ = if (mode == PluckEngineMode.KARPLUS_HARP_KOTO) 1.0f + rng.nextFloat() * 0.6f else 1.5f + rng.nextFloat() * 1.5f,
            echoMix = if (isBass) 0.06f else (cfg[6] + (rng.nextFloat() - 0.5f) * 0.12f).coerceIn(0.05f, 0.65f),
            echoMs = when (genre) {
                SuperPluckGenre.TRANCE_ARP -> 163f
                SuperPluckGenre.PROG_HOUSE_PLK -> 178f
                SuperPluckGenre.AFRO_DANCEHALL_PLK -> 139f
                else -> 135f + rng.nextFloat() * 110f
            },
            drive = if (genre == SuperPluckGenre.HYPERPOP_GLITCH_PLK) 0.24f + rng.nextFloat() * 0.16f else 0.14f + rng.nextFloat() * 0.12f,
            driveCharacter = if (genre == SuperPluckGenre.HYPERPOP_GLITCH_PLK) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
            vintageMode = if (genre == SuperPluckGenre.LOFI_TAPE_HARP) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
            isUkgClick = (genre == SuperPluckGenre.UKG_PLUCK || genre == SuperPluckGenre.AFRO_DANCEHALL_PLK),
            seed = rng.nextInt(1, 99999),
            hasJunoChorus = ((genre == SuperPluckGenre.SYNTHWAVE_80S || genre == SuperPluckGenre.LOFI_TAPE_HARP) && !isBass),
            engineMode = mode,
            pickPosition = pickPos,
            strumMs = strum,
            roomMix = if (isBass) 0.06f else cfg[7],
            pitchSnapSemis = pitchSnap
        )
    }

    private fun nextPow2(n: Int): Int {
        var p = 16
        while (p < n && p < 65536) p = p shl 1
        return p
    }

    private fun hermiteRead(buf: DoubleArray, mask: Int, pos: Double): Double {
        val idx1 = floor(pos).toInt()
        val t = pos - idx1
        val y0 = buf[(idx1 - 1) and mask]
        val y1 = buf[idx1 and mask]
        val y2 = buf[(idx1 + 1) and mask]
        val y3 = buf[(idx1 + 2) and mask]
        val c1 = 0.5 * (y2 - y0)
        val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
        val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
        return ((c3 * t + c2) * t + c1) * t + y1
    }

    private fun onePolePhaseDelaySamples(alpha: Double, omega: Double): Double {
        if (omega <= 1e-6) return (1.0 - alpha) / alpha
        val oneMinusA = 1.0 - alpha
        return atan2(oneMinusA * sin(omega), 1.0 - oneMinusA * cos(omega)) / omega
    }

    private fun allpassPhaseDelaySamples(a: Double, omega: Double): Double {
        if (omega <= 1e-6) return (1.0 - a) / (1.0 + a)
        val s = sin(omega)
        val c = cos(omega)
        var phase = atan2(-s, a + c) - atan2(-a * s, 1.0 + a * c)
        while (phase > 0.0) phase -= TWO_PI
        while (phase <= -TWO_PI) phase += TWO_PI
        return -phase / omega
    }

    private fun dcBlockerPhaseDelaySamples(alpha: Double, omega: Double): Double {
        if (omega <= 1e-6) return 0.0
        val oneMinusA = 1.0 - alpha
        val lead = atan2(sin(omega), 1.0 - cos(omega)) - atan2(oneMinusA * sin(omega), 1.0 - oneMinusA * cos(omega))
        return lead / omega
    }

    private fun bandlimitedSaw(phase: Double, dt: Double): Double =
        2.0 * phase - 1.0 - SynthAudioCommon.polyBlep(phase, dt)

    private fun bandlimitedPulse(phase: Double, dt: Double, width: Double): Double {
        var p = if (phase < width) 1.0 else -1.0
        p += SynthAudioCommon.polyBlep(phase, dt)
        var pf = phase - width
        if (pf < 0.0) pf += 1.0
        p -= SynthAudioCommon.polyBlep(pf, dt)
        return p
    }

    fun renderPad(patch: SuperPluckPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        checkCancelled()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(0)
        return PluckSession(p, velocity, checkCancelled).execute()
    }

    private class PluckSession(
        private val p: SuperPluckPatch,
        velocity: Int,
        private val checkCancelled: () -> Unit
    ) {
        val mode = p.resolvedMode()
        val oversample = if (p.drive > 0.72f) 4 else 2
        val renderRate = SR * oversample
        val invRenderRate = 1.0 / renderRate
        val velLin = velocity.coerceIn(1, 127) / 127.0
        val velNorm = velLin.pow(0.74)
        val velBright = 0.54 + 0.46 * velLin.pow(0.88)
        val rng = FastAudioRng(p.seed.toLong() * 42424243L + 11L)

        val intervals = if (p.isChord) p.chordQuality.intervals.toList() else listOf(0)
        val noteCount = intervals.size
        val dryTechnical = p.detuneCents <= 0.1f && p.echoMix <= 0.001f && !p.hasJunoChorus
        val effRoom = if (dryTechnical) 0.0 else p.roomMix.toDouble()
        val effStrumSec = if (p.detuneCents <= 0.1f) 0.0 else (p.strumMs / 1000.0)
        val effPitchSnap = if (p.detuneCents <= 0.1f) 0.0 else p.pitchSnapSemis.toDouble()

        val tailExtraMs = if (p.echoMix > 0.05f) p.echoMs * 3.2f else 150f
        val strumExtraMs = (noteCount - 1) * effStrumSec * 1000.0
        val totalSamples = ((p.decayMs * 2.85 + strumExtraMs + tailExtraMs) * SR / 1000.0)
            .roundToInt()
            .coerceIn(4800, SR * 2)

        val isKarplus = mode == PluckEngineMode.KARPLUS_HARP_KOTO
        val uCount = if (isKarplus) 1 else p.unisonVoices.coerceIn(1, 7)

        val noteMidi = IntArray(noteCount)
        val noteBaseHz = DoubleArray(noteCount)
        val noteStartSample = IntArray(noteCount)
        val noteAmpEnv = DoubleArray(noteCount) { 1.0 }
        val noteAmpDecayStep = DoubleArray(noteCount)
        val noteFiltEnv = DoubleArray(noteCount) { 1.0 }
        val noteFiltDecayStep = DoubleArray(noteCount)
        val noteFiltLast = DoubleArray(noteCount) { -2.0 }
        val noteFiltTol = DoubleArray(noteCount)
        val noteSnapEnv = DoubleArray(noteCount) { 1.0 }
        val noteFmEnv = DoubleArray(noteCount) { 1.0 }
        val notePingEnv = DoubleArray(noteCount) { 1.0 }
        val noteGain = DoubleArray(noteCount)
        val noteHarmAtten = DoubleArray(noteCount)
        val noteKeyTrackStart = DoubleArray(noteCount)

        val noteSvf1 = Array(noteCount) { ResonantSvf(p.filterStartHz.toDouble(), (0.72 + (p.resonanceQ - 0.6) * 0.58).coerceIn(0.65, 4.2), renderRate) }
        val noteSvf2 = Array(noteCount) { ResonantSvf(p.filterStartHz.toDouble(), (0.68 + (p.resonanceQ - 0.6) * 0.35).coerceIn(0.65, 2.8), renderRate) }
        val noteSideLp = DoubleArray(noteCount)
        val sideHpAlpha = (1.0 - exp(-TWO_PI * 175.0 * invRenderRate)).coerceIn(0.001, 0.25)

        val totalOsc = noteCount * uCount
        val oscBaseDt = DoubleArray(totalOsc)
        val oscPhase = DoubleArray(totalOsc)
        val oscGain = DoubleArray(totalOsc)
        val oscIsCenter = BooleanArray(totalOsc)
        val noteAuxPhaseA = DoubleArray(noteCount)
        val noteAuxPhaseB = DoubleArray(noteCount)
        val noteAuxPhaseC = DoubleArray(noteCount)
        val noteAuxPhaseD = DoubleArray(noteCount)

        // Dual-polarization coupled Karplus-Strong string waveguides (vertical attack + horizontal aftersound)
        val ksCount = if (isKarplus) noteCount else 0
        val ksBufV = Array(ksCount) { DoubleArray(0) }
        val ksBufH = Array(ksCount) { DoubleArray(0) }
        val ksMasks = IntArray(ksCount)
        val ksWriteV = IntArray(ksCount)
        val ksWriteH = IntArray(ksCount)
        val ksDampLpV = DoubleArray(ksCount)
        val ksDampLpH = DoubleArray(ksCount)
        val ksDampAlphaV = DoubleArray(ksCount)
        val ksDampAlphaH = DoubleArray(ksCount)
        val ksFeedbackV = DoubleArray(ksCount)
        val ksFeedbackH = DoubleArray(ksCount)
        val ksApXV = DoubleArray(ksCount)
        val ksApYV = DoubleArray(ksCount)
        val ksApXH = DoubleArray(ksCount)
        val ksApYH = DoubleArray(ksCount)
        val ksDcV = DoubleArray(ksCount)
        val ksDcH = DoubleArray(ksCount)
        val ksExcited = BooleanArray(ksCount)
        val ksBaseReadDelV = DoubleArray(ksCount)
        val ksBaseReadDelH = DoubleArray(ksCount)
        val ksCurReadDelV = DoubleArray(ksCount)
        val ksCurReadDelH = DoubleArray(ksCount)
        val ksLastPitchMult = DoubleArray(ksCount) { -1.0 }
        val ksStiffA = 0.22
        val ksDcAlpha = (1.0 - exp(-TWO_PI * 16.0 * invRenderRate)).coerceIn(1e-5, 0.05)
        val ksPolDetuneRatio = 2.0.pow(2.4 / 1200.0) // +2.4 cents organic bridge-asymmetry shimmer

        val baseDecayTau = (p.decayMs / 1000.0 * 0.38).coerceAtLeast(0.025)
        val baseFiltTau = (p.filterDecayMs / 1000.0 * 0.44).coerceAtLeast(0.006)
        val hasDetune = p.detuneCents > 0.1f
        var maxNoteStartSample = 0

        init {
        for (v in 0 until noteCount) {
            val midi = (p.rootMidi + intervals[v]).coerceIn(20, 96)
            val hz = Sub808Synth.midiToHz(midi).toDouble()
            noteMidi[v] = midi
            noteBaseHz[v] = hz
            val startSamp = (v * effStrumSec * renderRate).roundToInt()
            noteStartSample[v] = startSamp
            if (startSamp > maxNoteStartSample) maxNoteStartSample = startSamp

            val keyScale = 2.0.pow(((60 - midi) / 42.0).coerceIn(-0.42, 0.32))
            noteAmpDecayStep[v] = exp(-1.0 / (renderRate * (baseDecayTau * keyScale).coerceAtLeast(0.024)))
            noteFiltDecayStep[v] = exp(-1.0 / (renderRate * (baseFiltTau * keyScale).coerceAtLeast(0.006)))
            noteFiltTol[v] = if (hasDetune) (0.955 + rng.nextUnitDouble() * 0.09) else 1.0
            noteGain[v] = if (v == 0) 1.06 else if (v == noteCount - 1 && noteCount >= 4) 0.96 else 0.94
            noteHarmAtten[v] = 1.0 - ((hz - 850.0) / 2600.0).coerceIn(0.0, 0.72)
            val kt = (0.76 + ((midi - 36).coerceIn(0, 48) / 48.0) * 0.44) * velBright
            noteKeyTrackStart[v] = (p.filterStartHz * kt).coerceIn(700.0, 16000.0)

            noteAuxPhaseA[v] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
            noteAuxPhaseB[v] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
            noteAuxPhaseC[v] = rng.nextUnitDouble()
            noteAuxPhaseD[v] = rng.nextUnitDouble()

            if (isKarplus) {
                val period = renderRate / hz
                val reqLen = ceil(period + 36.0).toInt()
                val bufSize = nextPow2(reqLen)
                ksBufV[v] = DoubleArray(bufSize)
                ksBufH[v] = DoubleArray(bufSize)
                ksMasks[v] = bufSize - 1
                val brightPos = (1.0 - (p.pickPosition - 0.08) / 0.37).coerceIn(0.0, 1.0)
                val dampV = (3800.0 + 6400.0 * brightPos * velBright + hz * 3.6).coerceIn(2200.0, renderRate * 0.36)
                val dampH = (dampV * 0.80).coerceIn(1800.0, renderRate * 0.32)
                ksDampAlphaV[v] = (1.0 - exp(-TWO_PI * dampV * invRenderRate)).coerceIn(0.08, 0.92)
                ksDampAlphaH[v] = (1.0 - exp(-TWO_PI * dampH * invRenderRate)).coerceIn(0.06, 0.90)
                // Vertical plane couples strongly to bridge (faster decay); horizontal sustains longer (two-stage harp decay!)
                val targetDecayV = (p.decayMs / 1000.0 * 0.88 * keyScale).coerceIn(0.10, 1.8)
                val targetDecayH = (p.decayMs / 1000.0 * 1.45 * keyScale).coerceIn(0.16, 2.6)
                ksFeedbackV[v] = exp(-2.8 / (hz * targetDecayV)).coerceIn(0.950, 0.9984)
                ksFeedbackH[v] = exp(-2.8 / (hz * targetDecayH)).coerceIn(0.962, 0.9991)

                val nomHzV = hz.coerceIn(22.0, renderRate * 0.22)
                val nomHzH = (nomHzV * ksPolDetuneRatio).coerceIn(22.0, renderRate * 0.22)
                val nomOmV = TWO_PI * nomHzV * invRenderRate
                val nomOmH = TWO_PI * nomHzH * invRenderRate
                ksBaseReadDelV[v] = (renderRate / nomHzV - onePolePhaseDelaySamples(ksDampAlphaV[v], nomOmV) - allpassPhaseDelaySamples(ksStiffA, nomOmV) + dcBlockerPhaseDelaySamples(ksDcAlpha, nomOmV))
                    .coerceIn(4.0, (bufSize - 6).toDouble())
                ksBaseReadDelH[v] = (renderRate / nomHzH - onePolePhaseDelaySamples(ksDampAlphaH[v], nomOmH) - allpassPhaseDelaySamples(ksStiffA, nomOmH) + dcBlockerPhaseDelaySamples(ksDcAlpha, nomOmH))
                    .coerceIn(4.0, (bufSize - 6).toDouble())
                ksCurReadDelV[v] = ksBaseReadDelV[v]
                ksCurReadDelH[v] = ksBaseReadDelH[v]
                ksLastPitchMult[v] = 1.0
            } else {
                var gainSq = 0.0
                for (u in 0 until uCount) {
                    val idx = v * uCount + u
                    val (spread, uGain, isCenter) = when {
                        uCount == 1 -> Triple(0.0, 1.0, true)
                        uCount == 7 -> Triple(UNISON_SPREAD_7[u], UNISON_GAIN_7[u], u == 3)
                        else -> {
                            val norm = (u.toDouble() / (uCount - 1) - 0.5) * 2.0
                            val curved = sign(norm) * abs(norm).pow(1.22)
                            val c = abs(norm) < 0.05
                            Triple(curved, if (c) 1.12 else 0.88, c)
                        }
                    }
                    oscBaseDt[idx] = (hz * 2.0.pow((spread * p.detuneCents) / 1200.0)) * invRenderRate
                    oscPhase[idx] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
                    oscGain[idx] = uGain
                    oscIsCenter[idx] = isCenter
                    gainSq += uGain * uGain
                }
                val uNorm = 1.0 / sqrt(gainSq.coerceAtLeast(1.0))
                for (u in 0 until uCount) oscGain[v * uCount + u] *= uNorm
            }
        }
        }

        val subHz = Sub808Synth.midiToHz((p.rootMidi - 12).coerceIn(20, 72)).toDouble()
        val subDt = subHz * invRenderRate
        var subPhase = 0.0
        val useSub = p.subMix > 0.001f

        val plectrumBp = ResonantSvf(
            when (mode) {
                PluckEngineMode.KALIMBA_MARIMBA -> if ((p.seed and 1) == 0) 1150.0 else 2350.0
                PluckEngineMode.KARPLUS_HARP_KOTO -> 2850.0
                PluckEngineMode.HYPERPOP_CRYSTAL -> 4200.0
                else -> 2550.0
            },
            1.8, renderRate
        )
        val harpBodyLow = ResonantSvf(245.0, 1.5, renderRate)
        val harpBodyMid = ResonantSvf(640.0, 1.8, renderRate)
        val harpBridgeHi = ResonantSvf(1880.0, 2.0, renderRate)
        val kalimbaCavity = ResonantSvf(350.0, 2.0, renderRate)
        val kalimbaBuzzBp = ResonantSvf(4400.0, 2.2, renderRate)
        val isKalimbaMetal = (p.seed and 1) == 1
        val junoHpf = BiquadFilter(70.0, renderRate, highPass = true, q = 0.78)
        val junoBassBump = ResonantSvf(135.0, 1.5, renderRate)
        val ukgSubTightHpf = BiquadFilter(45.0, renderRate, highPass = true, q = 0.75)
        val hyperAdaa = WavefoldAdaa()

        // Hermite 3-phase BBD Juno Chorus
        val useChorus = p.hasJunoChorus
        val chorusSize = nextPow2((0.026 * renderRate).roundToInt() + 16)
        val chorusBuf = if (useChorus) DoubleArray(chorusSize) else DoubleArray(0)
        val chorusMask = chorusSize - 1
        var chorusWrite = 0
        var chorusPhase = rng.nextUnitDouble()
        val chorusInc = 0.58 * invRenderRate
        var bbdLp = 0.0
        val bbdLpAlpha = (1.0 - exp(-TWO_PI * 6600.0 * invRenderRate)).coerceIn(0.04, 0.92)
        val maxBbdDelay = (chorusSize - 6).toDouble()

        // Hadamard-diffused room / crystalline octave-shimmer space
        val useRoom = effRoom > 1e-4
        val useShimmerHalo = useRoom && mode in setOf(
            PluckEngineMode.TRAP_GLASS_BELL,
            PluckEngineMode.HYPERPOP_CRYSTAL,
            PluckEngineMode.SUPERSAW_DEADMAU5
        )
        val shimmerBp = ResonantSvf(2800.0, 1.4, renderRate)
        val roomSize = nextPow2((0.038 * renderRate).roundToInt() + 16)
        val roomBuf = if (useRoom) DoubleArray(roomSize) else DoubleArray(0)
        val roomMask = roomSize - 1
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = (1.0 - exp(-TWO_PI * 4100.0 * invRenderRate)).coerceIn(0.02, 0.85)
        val roomTaps = intArrayOf(
            (0.0059 * renderRate).roundToInt().coerceAtLeast(1),
            (0.0103 * renderRate).roundToInt().coerceAtLeast(2),
            (0.0157 * renderRate).roundToInt().coerceAtLeast(3),
            (0.0217 * renderRate).roundToInt().coerceAtLeast(4),
            (0.0281 * renderRate).roundToInt().coerceAtLeast(5),
            (0.0349 * renderRate).roundToInt().coerceAtLeast(6)
        )
        val roomGains = doubleArrayOf(0.30, -0.25, 0.21, -0.18, 0.14, -0.11)
        val tailDelayA = (0.0359 * renderRate).roundToInt().coerceAtLeast(16)
        val tailDelayB = (0.0487 * renderRate).roundToInt().coerceAtLeast(20)
        val tailSizeA = nextPow2(tailDelayA + 8)
        val tailSizeB = nextPow2(tailDelayB + 8)
        val tailBufA = if (useRoom) DoubleArray(tailSizeA) else DoubleArray(0)
        val tailBufB = if (useRoom) DoubleArray(tailSizeB) else DoubleArray(0)
        val tailMaskA = tailSizeA - 1
        val tailMaskB = tailSizeB - 1
        var tailWriteA = 0
        var tailWriteB = 0
        var tailLpA = 0.0
        var tailLpB = 0.0
        val tailDampAlpha = (1.0 - exp(-TWO_PI * 2900.0 * invRenderRate)).coerceIn(0.015, 0.75)
        val tailFeedback = if (mode in setOf(PluckEngineMode.TRAP_GLASS_BELL, PluckEngineMode.KARPLUS_HARP_KOTO)) 0.35 else 0.24

        // Dotted-8th wow-modulated tape echo with progressive HF tape darkening
        val useEcho = p.echoMix > 0.005f
        val echoNominal = (p.echoMs * renderRate / 1000.0).roundToInt().coerceIn(400, renderRate)
        val echoSize = nextPow2(echoNominal + (0.010 * renderRate).roundToInt() + 16)
        val echoBuf = if (useEcho) DoubleArray(echoSize) else DoubleArray(0)
        val echoMask = echoSize - 1
        var echoWrite = 0
        var echoLp = 0.0
        val echoLpAlpha = (1.0 - exp(-TWO_PI * 3050.0 * invRenderRate)).coerceIn(0.02, 0.85)
        val echoHp = BiquadFilter(260.0, renderRate, highPass = true, q = 0.707)
        var echoWowPhase = rng.nextUnitDouble()
        val echoWowInc = 1.12 * invRenderRate

        val useTapeWow = isKarplus && p.vintageMode == VintageMode.VINTAGE_12BIT && hasDetune
        var tapeWowPhase = rng.nextUnitDouble()
        val tapeWowInc = 0.92 * invRenderRate

        val postChain = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode, AntiAliasFilter.BUTTERWORTH_IIR, SR, oversample
        )

        val snapStep = exp(-1.0 / (renderRate * (if (mode == PluckEngineMode.UKG_FM_DONK) 0.013 else 0.0048)))
        val fmStep = exp(-1.0 / (renderRate * (if (mode == PluckEngineMode.TRAP_GLASS_BELL) 0.072 else 0.024)))
        val pingStep = exp(-1.0 / (renderRate * 0.016))
        val clickStep = exp(-1.0 / (renderRate * 0.0032))
        var clickEnv = 1.0
        val subDecayStep = exp(-1.0 / (renderRate * (baseDecayTau * 1.05)))
        var subAmpEnv = 1.0

        val atkSamples = (renderRate * 0.0014).roundToInt().coerceAtLeast(10)
        val invAtkSamples = 1.0 / atkSamples
        val noteNorm = 1.0 / sqrt(noteGain.sumOf { it * it }.coerceAtLeast(1.0))
        val fadeSamples = minOf(200, totalSamples / 6).coerceAtLeast(32)
        val invFadeSamples = 1.0 / fadeSamples
        var pwmPhase = rng.nextUnitDouble()
        val pwmInc = 0.78 * invRenderRate
        val bellRatio = if ((p.seed and 1) == 0) 3.0 else 3.5
        val kalimbaRatio = if (isKalimbaMetal) 2.756 else 3.982

        val out = ShortArray(totalSamples)
        val minNotesDoneSample = maxNoteStartSample + atkSamples
        val quietThresholdFrames = if (useEcho) {
            ((p.echoMs * 0.001 * 1.15 + 0.045) * SR).roundToInt().coerceAtLeast(1920)
        } else {
            1920
        }
        var quietFrames = 0
        var renderedFrames = totalSamples
        var polySum = 0.0

        fun execute(): ShortArray {
            for (n in 0 until totalSamples * oversample) {
                if ((n and 1023) == 0) {
                    if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                    checkCancelled()
                }

                val pwmLfo = SynthAudioCommon.fastSinNorm(pwmPhase)
                pwmPhase = (pwmPhase + pwmInc).let { if (it >= 1.0) it - 1.0 else it }
                val white = rng.nextSigned()

                val tapeWowMult = if (useTapeWow) {
                    tapeWowPhase = (tapeWowPhase + tapeWowInc).let { if (it >= 1.0) it - 1.0 else it }
                    1.0 + 0.0045 * SynthAudioCommon.fastSinNorm(tapeWowPhase)
                } else 1.0

                val anyNoteAlive = stepVoices(n, pwmLfo, tapeWowMult)
                val dry = stepDryBody(n, white)
                val chorused = stepChorus(dry)
                val spaced = stepRoom(chorused)
                val mixed = stepEcho(spaced)

                val frame = n / oversample
                val fadeOut = if (frame >= totalSamples - fadeSamples) {
                    val rem = (totalSamples - 1 - frame).coerceAtLeast(0).toDouble() * invFadeSamples
                    0.5 * (1.0 - cos(PI * rem))
                } else 1.0

                if (postChain.step(n, mixed, p.level * velNorm * fadeOut)) {
                    val sampleOut = postChain.outputSample
                    out[frame] = (sampleOut * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (n >= minNotesDoneSample && !anyNoteAlive && subAmpEnv <= 1e-5 && abs(sampleOut) < 1.5e-4) {
                        if (++quietFrames >= quietThresholdFrames) {
                            renderedFrames = frame + 1
                            break
                        }
                    } else {
                        quietFrames = 0
                    }
                }
            }

            val renderedOut = if (renderedFrames < out.size) out.copyOf(renderedFrames.coerceAtLeast(16)) else out
            val microFade = minOf(32, renderedOut.size / 4)
            for (f in 0 until microFade) {
                val w = 0.5 * (1.0 - cos(PI * f / microFade))
                renderedOut[f] = (renderedOut[f] * w).roundToInt().toShort()
                renderedOut[renderedOut.lastIndex - f] = (renderedOut[renderedOut.lastIndex - f] * w).roundToInt().toShort()
            }
            FloatRenderCapture.applyMicroFade(microFade)
            return SynthAudioCommon.trimRenderedTail(renderedOut)
        }

        private fun stepVoices(n: Int, pwmLfo: Double, tapeWowMult: Double): Boolean {
            val filtTick = (n and 7) == 0
            polySum = 0.0
            var anyNoteAlive = false

            for (v in 0 until noteCount) {
                val ls = n - noteStartSample[v]
                if (ls < 0) continue

                val atk = if (ls < atkSamples) ls * invAtkSamples else 1.0
                val curAmp = noteAmpEnv[v]
                noteAmpEnv[v] = curAmp * noteAmpDecayStep[v]
                val vAmp = atk * curAmp
                if (!isKarplus && vAmp <= 1e-6) continue
                if (!isKarplus) anyNoteAlive = true

                // Dual-slope concave snappy pluck filter curve (snaps fast through highs, lingers in warm mids)
                val curFilt = noteFiltEnv[v]
                noteFiltEnv[v] = curFilt * noteFiltDecayStep[v]
                if (filtTick && abs(curFilt - noteFiltLast[v]) > 2.5e-4) {
                    val snappyShape = curFilt * (0.65 * (0.76 * sqrt(curFilt) + 0.24 * curFilt) + 0.35)
                    val cut = (p.filterEndHz + (noteKeyTrackStart[v] * noteFiltTol[v] - p.filterEndHz) * snappyShape)
                        .coerceIn(70.0, 16000.0)
                    noteSvf1[v].setCutoff(cut)
                    noteSvf2[v].setCutoff(cut)
                    noteFiltLast[v] = curFilt
                }

                val vSnap = noteSnapEnv[v]
                noteSnapEnv[v] = vSnap * snapStep
                val vFm = noteFmEnv[v]
                noteFmEnv[v] = vFm * fmStep
                val vPing = notePingEnv[v]
                notePingEnv[v] = vPing * pingStep
                val harmAtten = noteHarmAtten[v]

                val pitchMult = (if (effPitchSnap > 1e-3 && vSnap > 1e-4) FastDspMath.fastPow2Semi(effPitchSnap * vSnap) else 1.0) * tapeWowMult

                val noteOut = when (mode) {
                    PluckEngineMode.KARPLUS_HARP_KOTO -> {
                        // Dual-polarization coupled Extended Karplus-Strong physical plucked string
                        val bufV = ksBufV[v]
                        val bufH = ksBufH[v]
                        val mask = ksMasks[v]

                        if (!ksExcited[v]) {
                            ksExcited[v] = true
                            val periodV0 = renderRate / (noteBaseHz[v] * pitchMult).coerceIn(22.0, renderRate * 0.22)
                            val fillLen = ceil(periodV0).toInt().coerceIn(8, bufV.size - 8)
                            val pickOffset = (fillLen * p.pickPosition).roundToInt().coerceIn(1, fillLen - 1)
                            val rawExc = DoubleArray(fillLen)
                            var lpEx = 0.0
                            val exAlpha = (0.28 + 0.54 * velBright).coerceIn(0.2, 0.88)
                            for (j in 0 until fillLen) {
                                val noise = rng.nextSigned()
                                lpEx += exAlpha * (noise - lpEx)
                                // Finger/plectrum scrape brightness injected directly into string burst
                                val scrape = (noise - lpEx) * 0.26 * velBright
                                val sinSeed = sin(TWO_PI * j / fillLen) * 0.26
                                rawExc[j] = lpEx * 0.74 + scrape + sinSeed
                            }
                            var mean = 0.0
                            for (j in 0 until fillLen) {
                                val comb = rawExc[j] - rawExc[(j - pickOffset + fillLen) % fillLen] * 0.75
                                bufV[j] = comb
                                mean += comb
                            }
                            mean /= fillLen
                            val ampScale = 0.82 + 0.34 * velLin
                            for (j in 0 until fillLen) {
                                val z = (bufV[j] - mean) * ampScale
                                bufV[j] = z * 0.85 // Primary bridge-coupled vertical plane
                                bufH[j] = z * 0.52 // Secondary long-sustaining horizontal plane
                            }
                            ksWriteV[v] = fillLen and mask
                            ksWriteH[v] = fillLen and mask
                        }

                        if (pitchMult != ksLastPitchMult[v] && ((ls and 7) == 0 || ksLastPitchMult[v] < 0.0)) {
                            if (abs(pitchMult - 1.0) <= 1e-6) {
                                ksCurReadDelV[v] = ksBaseReadDelV[v]
                                ksCurReadDelH[v] = ksBaseReadDelH[v]
                                ksLastPitchMult[v] = 1.0
                            } else {
                                val hzV = (noteBaseHz[v] * pitchMult).coerceIn(22.0, renderRate * 0.22)
                                val hzH = (hzV * ksPolDetuneRatio).coerceIn(22.0, renderRate * 0.22)
                                val omegaV = TWO_PI * hzV * invRenderRate
                                val omegaH = TWO_PI * hzH * invRenderRate
                                ksCurReadDelV[v] = (renderRate / hzV - onePolePhaseDelaySamples(ksDampAlphaV[v], omegaV) - allpassPhaseDelaySamples(ksStiffA, omegaV) + dcBlockerPhaseDelaySamples(ksDcAlpha, omegaV))
                                    .coerceIn(4.0, (bufV.size - 6).toDouble())
                                ksCurReadDelH[v] = (renderRate / hzH - onePolePhaseDelaySamples(ksDampAlphaH[v], omegaH) - allpassPhaseDelaySamples(ksStiffA, omegaH) + dcBlockerPhaseDelaySamples(ksDcAlpha, omegaH))
                                    .coerceIn(4.0, (bufH.size - 6).toDouble())
                                ksLastPitchMult[v] = pitchMult
                            }
                        }

                        // Vertical polarization update
                        val wV = ksWriteV[v]
                        val delV = hermiteRead(bufV, mask, wV - ksCurReadDelV[v])
                        val apV = ksStiffA * (delV - ksApYV[v]) + ksApXV[v]
                        ksApXV[v] = delV; ksApYV[v] = apV
                        val dampV = ksDampLpV[v] + ksDampAlphaV[v] * (apV - ksDampLpV[v])
                        ksDampLpV[v] = dampV
                        val dcV = ksDcV[v] + ksDcAlpha * (dampV - ksDcV[v])
                        ksDcV[v] = dcV
                        val loopV = (dampV - dcV) * ksFeedbackV[v]

                        // Horizontal polarization update
                        val wH = ksWriteH[v]
                        val delH = hermiteRead(bufH, mask, wH - ksCurReadDelH[v])
                        val apH = ksStiffA * (delH - ksApYH[v]) + ksApXH[v]
                        ksApXH[v] = delH; ksApYH[v] = apH
                        val dampH = ksDampLpH[v] + ksDampAlphaH[v] * (apH - ksDampLpH[v])
                        ksDampLpH[v] = dampH
                        val dcH = ksDcH[v] + ksDcAlpha * (dampH - ksDcH[v])
                        ksDcH[v] = dcH
                        val loopH = (dampH - dcH) * ksFeedbackH[v]

                        // Gentle orthogonal bridge coupling exchange (energy-conserving rotation)
                        val cpl = 0.008
                        bufV[wV] = (loopV * (1.0 - cpl) + loopH * cpl).coerceIn(-2.5, 2.5)
                        bufH[wH] = (loopH * (1.0 - cpl) - loopV * cpl).coerceIn(-2.5, 2.5)
                        ksWriteV[v] = (wV + 1) and mask
                        ksWriteH[v] = (wH + 1) and mask

                        val coupledOut = loopV * 0.72 + loopH * 0.44
                        if (ls < atkSamples || abs(coupledOut) >= 1.5e-4) anyNoteAlive = true
                        noteSvf1[v].process(coupledOut * 1.15) * atk
                    }

                    PluckEngineMode.KALIMBA_MARIMBA -> {
                        // Modal Kalimba metal tine (with buzz ring) or Rosewood Marimba bar + warm tropical saw
                        val baseDt = (noteBaseHz[v] * pitchMult * invRenderRate).coerceAtMost(0.40)
                        var ph1 = noteAuxPhaseA[v] + baseDt
                        if (ph1 >= 1.0) ph1 -= floor(ph1)
                        noteAuxPhaseA[v] = ph1

                        var ph2 = noteAuxPhaseB[v] + (baseDt * kalimbaRatio).coerceAtMost(0.44)
                        if (ph2 >= 1.0) ph2 -= floor(ph2)
                        noteAuxPhaseB[v] = ph2

                        var ph3 = noteAuxPhaseC[v] + (baseDt * 5.40).coerceAtMost(0.44)
                        if (ph3 >= 1.0) ph3 -= floor(ph3)
                        noteAuxPhaseC[v] = ph3

                        val modalFund = SynthAudioCommon.fastSinNorm(ph1) * 0.62
                        val modalMode2 = if (baseDt * kalimbaRatio < 0.43) SynthAudioCommon.fastSinNorm(ph2) * (0.24 + 0.24 * velLin) * vFm * harmAtten else 0.0
                        val modalPing = if (baseDt * 5.40 < 0.43) SynthAudioCommon.fastSinNorm(ph3) * 0.26 * vPing * velLin * harmAtten else 0.0

                        var sawLayer = 0.0
                        val baseOsc = v * uCount
                        for (u in 0 until uCount) {
                            val idx = baseOsc + u
                            val dt = (oscBaseDt[idx] * pitchMult).coerceAtMost(0.42)
                            var ph = oscPhase[idx] + dt
                            if (ph >= 1.0) ph -= floor(ph)
                            oscPhase[idx] = ph
                            sawLayer += bandlimitedSaw(ph, dt) * oscGain[idx]
                        }
                        val combined = (modalFund + modalMode2 + modalPing) * 0.68 + sawLayer * 0.36
                        noteSvf2[v].process(noteSvf1[v].process(combined * 0.65)) * 1.55 * vAmp
                    }

                    PluckEngineMode.TRAP_GLASS_BELL -> {
                        // 3-op Glassy DX/Omnisphere FM bell + inharmonic 2.76x & 4.07x tubular chimes + tri-saw
                        val baseDt = (noteBaseHz[v] * pitchMult * invRenderRate).coerceAtMost(0.40)
                        var phCar = noteAuxPhaseA[v] + baseDt
                        if (phCar >= 1.0) phCar -= floor(phCar)
                        noteAuxPhaseA[v] = phCar
                        var phMod = noteAuxPhaseB[v] + (baseDt * bellRatio).coerceAtMost(0.43)
                        if (phMod >= 1.0) phMod -= floor(phMod)
                        noteAuxPhaseB[v] = phMod
                        var phCel = noteAuxPhaseC[v] + (baseDt * 4.07).coerceAtMost(0.43)
                        if (phCel >= 1.0) phCel -= floor(phCel)
                        noteAuxPhaseC[v] = phCel
                        var phTub = noteAuxPhaseD[v] + (baseDt * 2.76).coerceAtMost(0.43)
                        if (phTub >= 1.0) phTub -= floor(phTub)
                        noteAuxPhaseD[v] = phTub

                        val fmIdx = (0.48 + 1.65 * velLin) * vFm * harmAtten
                        val fmBell = SynthAudioCommon.fastSinNorm(phCar + (fmIdx * INV_TWO_PI) * SynthAudioCommon.fastSinNorm(phMod))
                        val chimes = (if (baseDt * 4.07 < 0.43) SynthAudioCommon.fastSinNorm(phCel) * 0.22 * vPing else 0.0) +
                            (if (baseDt * 2.76 < 0.43) SynthAudioCommon.fastSinNorm(phTub) * 0.16 * vFm else 0.0)

                        var bodyLayer = 0.0
                        val baseOsc = v * uCount
                        for (u in 0 until uCount) {
                            val idx = baseOsc + u
                            val dt = (oscBaseDt[idx] * pitchMult).coerceAtMost(0.42)
                            var ph = oscPhase[idx] + dt
                            if (ph >= 1.0) ph -= floor(ph)
                            oscPhase[idx] = ph
                            val tri = SynthAudioCommon.bandLimitedTriangle(ph, dt)
                            val saw = bandlimitedSaw(ph, dt)
                            bodyLayer += (tri * 0.55 + saw * 0.45) * oscGain[idx]
                        }
                        val combined = fmBell * 0.54 + chimes * harmAtten + bodyLayer * 0.46
                        noteSvf2[v].process(noteSvf1[v].process(combined * 0.60)) * 1.65 * vAmp
                    }

                    PluckEngineMode.UKG_FM_DONK -> {
                        // Hollow 2x + 3x FM rubbery UKG donk + M1 16'+8' sub-organ knock
                        val baseDt = (noteBaseHz[v] * pitchMult * invRenderRate).coerceAtMost(0.40)
                        var phC = noteAuxPhaseA[v] + baseDt
                        if (phC >= 1.0) phC -= floor(phC)
                        noteAuxPhaseA[v] = phC
                        var phSub = noteAuxPhaseB[v] + baseDt * 0.5
                        if (phSub >= 1.0) phSub -= floor(phSub)
                        noteAuxPhaseB[v] = phSub

                        val p2 = (phC * 2.0).let { if (it >= 1.0) it - 1.0 else it }
                        val p3 = (phC * 3.0).let { it - it.toInt() }
                        val donkIdx = (0.35 + 1.85 * velLin) * vFm * harmAtten
                        val hollow3 = SynthAudioCommon.fastSinNorm(p3) * (0.65 * vPing * harmAtten)
                        val donkWave = SynthAudioCommon.fastSinNorm(phC + ((donkIdx * SynthAudioCommon.fastSinNorm(p2) + hollow3) * INV_TWO_PI))
                        val orgSub = SynthAudioCommon.fastSinNorm(phSub) * 0.46 + SynthAudioCommon.fastSinNorm(phC) * 0.30

                        var sawLayer = 0.0
                        val baseOsc = v * uCount
                        for (u in 0 until uCount) {
                            val idx = baseOsc + u
                            val dt = (oscBaseDt[idx] * pitchMult).coerceAtMost(0.42)
                            var ph = oscPhase[idx] + dt
                            if (ph >= 1.0) ph -= floor(ph)
                            oscPhase[idx] = ph
                            sawLayer += bandlimitedSaw(ph, dt) * oscGain[idx]
                        }
                        val combined = donkWave * 0.58 + orgSub * 0.38 + sawLayer * 0.34
                        noteSvf2[v].process(noteSvf1[v].process(combined * 0.58)) * 1.72 * vAmp
                    }

                    PluckEngineMode.JUNO_ANALOG_PLUCK -> {
                        var junoSum = 0.0
                        val baseOsc = v * uCount
                        val pw = (0.35 + 0.18 * pwmLfo).coerceIn(0.12, 0.85)
                        for (u in 0 until uCount) {
                            val idx = baseOsc + u
                            val dt = (oscBaseDt[idx] * pitchMult).coerceAtMost(0.42)
                            var ph = oscPhase[idx] + dt
                            if (ph >= 1.0) ph -= floor(ph)
                            oscPhase[idx] = ph
                            val s = bandlimitedSaw(ph, dt) * 0.58
                            val pl = bandlimitedPulse(ph, dt, pw) * 0.42
                            junoSum += (s + pl) * oscGain[idx]
                        }
                        var phSub = noteAuxPhaseA[v] + (noteBaseHz[v] * pitchMult * 0.5 * invRenderRate)
                        if (phSub >= 1.0) phSub -= floor(phSub)
                        noteAuxPhaseA[v] = phSub
                        val sqSub = bandlimitedPulse(phSub, noteBaseHz[v] * 0.5 * invRenderRate, 0.5) * 0.24
                        val stage1 = noteSvf1[v].process((junoSum + sqSub) * 0.54)
                        noteSvf2[v].process(tanh(stage1 * 1.12) / 1.10) * 1.85 * vAmp
                    }

                    PluckEngineMode.HYPERPOP_CRYSTAL -> {
                        var center = 0.0
                        var sides = 0.0
                        val baseOsc = v * uCount
                        for (u in 0 until uCount) {
                            val idx = baseOsc + u
                            val dt = (oscBaseDt[idx] * pitchMult).coerceAtMost(0.42)
                            var ph = oscPhase[idx] + dt
                            if (ph >= 1.0) ph -= floor(ph)
                            oscPhase[idx] = ph
                            val s = bandlimitedSaw(ph, dt) * oscGain[idx]
                            if (oscIsCenter[idx]) center += s else sides += s
                        }
                        noteSideLp[v] += sideHpAlpha * (sides - noteSideLp[v])
                        val cleanSuper = center + (sides - noteSideLp[v])

                        val baseDt = (noteBaseHz[v] * pitchMult * invRenderRate).coerceAtMost(0.40)
                        var phC = noteAuxPhaseA[v] + baseDt
                        if (phC >= 1.0) phC -= floor(phC)
                        noteAuxPhaseA[v] = phC
                        var phM = noteAuxPhaseB[v] + (baseDt * 5.01).coerceAtMost(0.43)
                        if (phM >= 1.0) phM -= floor(phM)
                        noteAuxPhaseB[v] = phM
                        val crystalFm = if (baseDt * 5.01 < 0.43) {
                            SynthAudioCommon.fastSinNorm(phC + (0.92 * vPing * INV_TWO_PI) * SynthAudioCommon.fastSinNorm(phM)) * 0.34 * vFm
                        } else 0.0
                        val stage1 = noteSvf1[v].process((cleanSuper + crystalFm) * 0.52)
                        noteSvf2[v].process(tanh(stage1 * 1.12) / 1.10) * 1.90 * vAmp
                    }

                    else -> {
                        // SUPERSAW_DEADMAU5: 7-voice JP-8000 supersaw + creamy bass-compensated 24 dB analog ladder
                        var center = 0.0
                        var sides = 0.0
                        val baseOsc = v * uCount
                        for (u in 0 until uCount) {
                            val idx = baseOsc + u
                            val dt = (oscBaseDt[idx] * pitchMult).coerceAtMost(0.42)
                            var ph = oscPhase[idx] + dt
                            if (ph >= 1.0) ph -= floor(ph)
                            oscPhase[idx] = ph
                            val s = bandlimitedSaw(ph, dt) * oscGain[idx]
                            if (oscIsCenter[idx]) center += s else sides += s
                        }
                        noteSideLp[v] += sideHpAlpha * (sides - noteSideLp[v])
                        val cleanSuper = center + (sides - noteSideLp[v])
                        val stage1 = noteSvf1[v].process(cleanSuper * 0.52)
                        noteSvf2[v].process(FastDspMath.fastTanh(stage1 * 1.12) / 1.10) * 1.92 * vAmp
                    }
                }

                polySum += noteOut * noteGain[v]
            }
            return anyNoteAlive
        }

        private fun stepDryBody(n: Int, white: Double): Double {
            subPhase += subDt
            if (subPhase >= 1.0) subPhase -= 1.0
            val subSig = if (useSub && subAmpEnv > 1e-5) {
                val atkSub = if (n < atkSamples) n * invAtkSamples else 1.0
                SynthAudioCommon.fastSinNorm(subPhase) * p.subMix * 0.72 * subAmpEnv * atkSub
            } else 0.0
            subAmpEnv *= subDecayStep

            val plectrum = if (clickEnv > 1e-4 && !dryTechnical) {
                val cl = plectrumBp.processBandPass(white) * clickEnv * (if (isKarplus) 0.14 else 0.24) * velNorm
                clickEnv *= clickStep
                cl
            } else 0.0

            return when (mode) {
                PluckEngineMode.KARPLUS_HARP_KOTO -> {
                    val str = polySum * noteNorm + plectrum
                    str * 0.84 + harpBodyLow.processBandPass(str) * 0.26 +
                        harpBodyMid.processBandPass(str) * 0.22 +
                        harpBridgeHi.processBandPass(str) * 0.16 + subSig
                }
                PluckEngineMode.KALIMBA_MARIMBA -> {
                    val kBase = polySum * noteNorm + plectrum
                    // Subtle African Mbira/Kalimba metal-ring buzz shimmer on hard hits
                    val buzzGate = if (isKalimbaMetal && abs(kBase) > 0.16) (abs(kBase) - 0.16) * velLin else 0.0
                    val ringBuzz = if (buzzGate > 1e-4) kalimbaBuzzBp.processBandPass(white) * buzzGate * 0.42 else 0.0
                    kBase * 0.88 + kalimbaCavity.processBandPass(kBase) * 0.26 + ringBuzz + subSig
                }
                PluckEngineMode.JUNO_ANALOG_PLUCK -> {
                    val jBase = junoHpf.process(polySum * noteNorm + plectrum)
                    jBase + junoBassBump.processBandPass(jBase) * 0.20 + subSig
                }
                PluckEngineMode.UKG_FM_DONK -> {
                    ukgSubTightHpf.process(polySum * noteNorm + plectrum + subSig)
                }
                PluckEngineMode.HYPERPOP_CRYSTAL -> {
                    val hBase = polySum * noteNorm + plectrum
                    val foldAmt = (0.35 * clickEnv + 0.12 * p.drive).coerceIn(0.0, 0.45)
                    val sparked = if (foldAmt > 0.02) hyperAdaa.process(hBase, foldAmt) else hBase
                    sparked + subSig
                }
                else -> polySum * noteNorm + plectrum + subSig
            }
        }

        private fun stepChorus(dry: Double): Double {
            if (!useChorus) return dry
            chorusBuf[chorusWrite] = dry
            val d0 = ((7.8 + 2.6 * SynthAudioCommon.fastSinNorm(chorusPhase)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val t0 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d0)
            val ph1 = (chorusPhase + 0.333333).let { if (it >= 1.0) it - 1.0 else it }
            val d1 = ((10.4 + 2.6 * SynthAudioCommon.fastSinNorm(ph1)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val t1 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d1)
            val ph2 = (chorusPhase + 0.666667).let { if (it >= 1.0) it - 1.0 else it }
            val d2 = ((13.0 + 2.6 * SynthAudioCommon.fastSinNorm(ph2)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val t2 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d2)
            chorusWrite = (chorusWrite + 1) and chorusMask
            chorusPhase = (chorusPhase + chorusInc).let { if (it >= 1.0) it - 1.0 else it }
            bbdLp += bbdLpAlpha * ((t0 + t1 + t2) * (1.0 / 3.0) - bbdLp)
            return dry * 0.76 + bbdLp * 0.42
        }

        private fun stepRoom(chorused: Double): Double {
            if (!useRoom) return chorused
            roomBuf[roomWrite] = chorused
            var er = 0.0
            for (tIdx in roomTaps.indices) {
                er += roomBuf[(roomWrite - roomTaps[tIdx]) and roomMask] * roomGains[tIdx]
            }
            roomWrite = (roomWrite + 1) and roomMask
            roomLp += roomLpAlpha * (er - roomLp)

            val rdA = tailBufA[(tailWriteA - tailDelayA) and tailMaskA]
            val rdB = tailBufB[(tailWriteB - tailDelayB) and tailMaskB]
            tailLpA += tailDampAlpha * (rdA - tailLpA)
            tailLpB += tailDampAlpha * (rdB - tailLpB)
            val fbA = (tailLpA + tailLpB) * (0.7071 * tailFeedback)
            val fbB = (tailLpA - tailLpB) * (0.7071 * tailFeedback)
            val shimmerAdd = if (useShimmerHalo) shimmerBp.processBandPass(abs(roomLp)) * 0.24 else 0.0
            tailBufA[tailWriteA] = roomLp * 0.50 + shimmerAdd + fbA
            tailBufB[tailWriteB] = roomLp * 0.46 - shimmerAdd + fbB
            tailWriteA = (tailWriteA + 1) and tailMaskA
            tailWriteB = (tailWriteB + 1) and tailMaskB

            val roomWet = roomLp * 0.64 + (tailLpA - tailLpB) * 0.40
            return chorused * (1.0 - effRoom * 0.24) + roomWet * effRoom
        }

        private fun stepEcho(spaced: Double): Double {
            if (!useEcho) return spaced
            val echoSend = echoHp.process(spaced)
            val wowShift = SynthAudioCommon.fastSinNorm(echoWowPhase) * (0.0011 * renderRate)
            echoWowPhase = (echoWowPhase + echoWowInc).let { if (it >= 1.0) it - 1.0 else it }
            val mainDel = (echoNominal + wowShift).coerceIn(16.0, (echoSize - 6).toDouble())
            val dottedDel = (mainDel * 0.75).coerceAtLeast(10.0)
            val delayed = hermiteRead(echoBuf, echoMask, echoWrite - mainDel) * 0.68 +
                hermiteRead(echoBuf, echoMask, echoWrite - dottedDel) * 0.36
            echoLp += echoLpAlpha * (delayed - echoLp)
            echoBuf[echoWrite] = FastDspMath.fastTanh((echoSend + echoLp * 0.40) * 0.90) / 0.90
            echoWrite = (echoWrite + 1) and echoMask
            return spaced + echoLp * p.echoMix
        }
    }
}
