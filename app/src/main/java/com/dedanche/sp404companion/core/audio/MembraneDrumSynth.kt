package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [PRC] 2D Bessel Membrane & Taiko/Frame-Drum Engine.
 */
enum class MembraneDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Membrane Style (Wildcard)", "Any PRC", "Picks a fresh 16-pad Bessel membrane drum bank each roll"),
    TAIKO_CINEMA("Taiko & Cinema Booms", "Taiko", "Massive cedar-shell taikos, tensioned booms & rim cracks"),
    FRAME_BODHRAN("Frame Drum & Bodhran", "Frame Drm", "Hand-struck radial membrane modes, tipper slaps & wooden rims"),
    ORCHESTRAL_TOM("Concert Toms & Timpani", "Timpani", "Tuned kettle resonators, pitch-bloom strikes & malleted rolls"),
    TABLA_DOHOL("Tabla, Dohol & Bass Drum", "Dohol", "High-tension center-weighted syahi modes & deep double-head thumps"),
    INDUSTRIAL_MEM("Industrial Tension & Wire", "Ind Mem", "Overdriven tensioned skins, rattling snare-wires & heavy shell clang"),
    MARCHING_CORPS("Marching Drumline & Quads", "Drumline", "High-tension Kevlar snares, multi-tenor quads & tonal bass drums"),
    BRAZIL_BATUCADA("Brazilian Batucada & Surdo", "Batucada", "Booming surdo 1/2/3, repinique rim shots & caixa wire rattle"),
    TRIBAL_RITUAL("Cavernous Ritual War Drums", "War Drums", "Huge hide skin booms, ensemble flam strikes & bone/rim clicks")
}

enum class MembranePadRole {
    TAIKO_BOOM,
    DEEP_TOM,
    MID_FRAME,
    SNARE_MEMBRANE,
    HIGH_TABLA,
    RIM_CLICK,
    MALLET_ROLL
}

data class MembraneDrumPatch(
    val role: MembranePadRole = MembranePadRole.TAIKO_BOOM,
    val fundamentalHz: Float = 68f,
    val strikeRadius: Float = 0.28f, // 0.05 = dead center, 0.95 = edge overtone ring
    val tensionBloom: Float = 0.38f, // upward/downward pitch bloom on hard transient
    val decayMs: Float = 420f,
    val shellResonance: Float = 0.42f,
    val wireBuzz: Float = 0.12f,
    val malletHardness: Float = 0.55f,
    val syahiHarmonic: Float = 0f,
    val cutoffHz: Float = 5200f,
    val resonanceQ: Float = 1.25f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val level: Float = 0.88f,
    val seed: Int = 1,
    val rollSpacingMs: Float = 44f,
    val rollStrength: Float = .55f,
    val wireDecayMs: Float = 0f,
    val bloomMs: Float = 0f,
    val bloomDirection: Float = 1f
) {
    fun validated(): MembraneDrumPatch = copy(
        fundamentalHz = (if (fundamentalHz.isFinite()) fundamentalHz else 68f).coerceIn(32f, 920f),
        strikeRadius = (if (strikeRadius.isFinite()) strikeRadius else 0.28f).coerceIn(0.05f, 0.95f),
        tensionBloom = (if (tensionBloom.isFinite()) tensionBloom else 0.38f).coerceIn(0f, 1f),
        decayMs = (if (decayMs.isFinite()) decayMs else 420f).coerceIn(45f, 1800f),
        shellResonance = (if (shellResonance.isFinite()) shellResonance else 0.42f).coerceIn(0f, 1f),
        wireBuzz = (if (wireBuzz.isFinite()) wireBuzz else 0.12f).coerceIn(0f, 1f),
        malletHardness = (if (malletHardness.isFinite()) malletHardness else 0.55f).coerceIn(0.05f, 1f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 5200f).coerceIn(350f, 16000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.25f).coerceIn(0.5f, 6.0f),
        drive = (if (drive.isFinite()) drive else 0.22f).coerceIn(0f, 1f),
        syahiHarmonic = (if (syahiHarmonic.isFinite()) syahiHarmonic else 0f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f),
        rollSpacingMs = (if (rollSpacingMs.isFinite()) rollSpacingMs else 44f).coerceIn(12f, 140f),
        rollStrength = (if (rollStrength.isFinite()) rollStrength else .55f).coerceIn(0f, 1f),
        wireDecayMs = (if (wireDecayMs.isFinite()) wireDecayMs else 0f).coerceIn(0f, 1800f),
        bloomMs = (if (bloomMs.isFinite()) bloomMs else 0f).coerceIn(0f, 360f),
        bloomDirection = (if (bloomDirection.isFinite()) bloomDirection else 1f).coerceIn(-1f, 1f)
    )
}

/**
 * Pure Kotlin [PRC] 2D Bessel Circular Membrane & Taiko/Frame-Drum Synthesizer.
 *
 * Models circular drumhead eigenmodes with Bessel-zero frequency ratios
 * (J01=1.000, J11=1.593, J21=2.135, J02=2.295, J31=2.652, J12=2.917, J41=3.155, J03=3.599),
 * radial strike-position mode weighting, nonlinear tension pitch-bloom, shell body resonance,
 * and optional snare-wire rattle.
 */
object MembraneDrumSynth {
    private const val SR = DrumSynth.SAMPLE_RATE

    // Circular membrane Bessel zeros normalized to J01 = 2.4048 (8th mode is J03, m=0)
    private val MODE_RATIOS = doubleArrayOf(1.000, 1.593, 2.135, 2.295, 2.652, 2.917, 3.155, 3.599)
    private val MODE_ORDERS = intArrayOf(0, 1, 2, 0, 3, 1, 4, 0) // angular order m
    private val MODE_DAMPING = doubleArrayOf(1.0, 1.38, 1.85, 2.15, 2.55, 2.95, 3.40, 3.90)

    fun resolveGenre(genre: MembraneDrumGenre, random: Random): MembraneDrumGenre {
        if (genre != MembraneDrumGenre.ANY) return genre
        val pool = MembraneDrumGenre.entries.filter { it != MembraneDrumGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    fun generateRandomMembraneKit(
        genre: MembraneDrumGenre,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val g = resolveGenre(genre, random)
        val musicalRoot = 24 + Math.floorMod(rootNote, 12)
        val scalePool = List(24) { musicalRoot + (it / scale.intervals.size) * 12 + scale.intervals[it % scale.intervals.size] }
        fun pickMidi(minDeg: Int, maxDeg: Int): Int {
            val lo = minDeg.coerceIn(0, scalePool.lastIndex)
            val hi = maxDeg.coerceIn(lo, scalePool.lastIndex)
            return scalePool[random.nextInt(lo, hi + 1)]
        }

        val lowRoles = listOf(
            MembranePadRole.TAIKO_BOOM,
            if (random.nextFloat() < 0.7f) MembranePadRole.TAIKO_BOOM else MembranePadRole.DEEP_TOM,
            MembranePadRole.SNARE_MEMBRANE,
            if (g == MembraneDrumGenre.MARCHING_CORPS || random.nextBoolean()) MembranePadRole.SNARE_MEMBRANE else MembranePadRole.DEEP_TOM
        )
        val midRoles = mutableListOf(
            MembranePadRole.DEEP_TOM,
            MembranePadRole.DEEP_TOM,
            MembranePadRole.MID_FRAME,
            MembranePadRole.MID_FRAME
        ).apply { shuffle(random) }
        val highRoles = mutableListOf(
            MembranePadRole.HIGH_TABLA,
            MembranePadRole.HIGH_TABLA,
            MembranePadRole.RIM_CLICK,
            MembranePadRole.RIM_CLICK
        ).apply { shuffle(random) }
        val topRoles = mutableListOf(
            MembranePadRole.MALLET_ROLL,
            MembranePadRole.MID_FRAME,
            MembranePadRole.HIGH_TABLA,
            if (random.nextBoolean()) MembranePadRole.TAIKO_BOOM else MembranePadRole.SNARE_MEMBRANE
        ).apply { shuffle(random) }
        val roles = lowRoles + midRoles + highRoles + topRoles

        // Distinct scale-degree ladder across the 16 pads prevents duplicate adjacent pitches
        val padScaleDegrees = intArrayOf(0, 3, 2, 4, 4, 6, 7, 9, 10, 12, 13, 15, 8, 11, 14, 5)
        val pads = (0 until 16).map { idx ->
            checked()
            val role = roles[idx]
            val baseDeg = padScaleDegrees[idx]
            val jitter = if (idx > 0 && random.nextFloat() < 0.35f) 1 else 0
            val midi = scalePool[(baseDeg + jitter).coerceIn(0, scalePool.lastIndex)]
            val patch = buildPatch(g, role, midi, idx, musicalRoot, scale, random).validated()
            val renderedMidi = (69.0 + 12.0 * log2(patch.fundamentalHz / 440.0)).roundToInt()
            val name = buildName(g, role, renderedMidi, idx)
            val pcm = ShortArray(0)
            val mg = if (role == MembranePadRole.RIM_CLICK) ChokeGroups.HATS else 0
            KitPad(padIndex = idx, name = name, pcm = pcm, muteGroup = mg, membranePatch = patch)
        }
        val render: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = renderPad(pad.membranePatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, render) else pads.mapIndexed(render)
        checked()
        return result
    }

    private fun buildPatch(
        genre: MembraneDrumGenre,
        role: MembranePadRole,
        midi: Int,
        idx: Int,
        root: Int,
        scale: MusicalScale,
        rng: Random
    ): MembraneDrumPatch {
        val register = when (role) {
            MembranePadRole.TAIKO_BOOM -> 38f..88f
            MembranePadRole.DEEP_TOM -> 58f..135f
            MembranePadRole.MID_FRAME -> 95f..220f
            MembranePadRole.SNARE_MEMBRANE -> 135f..290f
            MembranePadRole.HIGH_TABLA -> 180f..480f
            MembranePadRole.RIM_CLICK -> 340f..860f
            MembranePadRole.MALLET_ROLL -> 78f..210f
        }
        val f0 = percussionScaleHz(midi, root, scale, register.start, register.endInclusive)

        val strikeRadius = when (role) {
            MembranePadRole.TAIKO_BOOM -> 0.12f + rng.nextFloat() * 0.22f
            MembranePadRole.RIM_CLICK -> 0.80f + rng.nextFloat() * 0.14f
            MembranePadRole.HIGH_TABLA -> 0.22f + rng.nextFloat() * 0.48f
            else -> 0.18f + rng.nextFloat() * 0.54f
        }

        val (decayMs, bloom, wire, drive) = when (genre) {
            MembraneDrumGenre.TAIKO_CINEMA -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 760f + rng.nextFloat() * 380f else 320f + rng.nextFloat() * 240f,
                0.45f + rng.nextFloat() * 0.35f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.35f else 0.04f,
                0.28f + rng.nextFloat() * 0.25f
            )
            MembraneDrumGenre.FRAME_BODHRAN -> listOf(
                if (role == MembranePadRole.RIM_CLICK) 95f else 280f + rng.nextFloat() * 220f,
                0.28f + rng.nextFloat() * 0.25f,
                0.02f,
                0.14f + rng.nextFloat() * 0.14f
            )
            MembraneDrumGenre.ORCHESTRAL_TOM -> listOf(
                520f + rng.nextFloat() * 440f,
                0.50f + rng.nextFloat() * 0.30f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.48f else 0f,
                0.16f + rng.nextFloat() * 0.15f
            )
            MembraneDrumGenre.TABLA_DOHOL -> listOf(
                240f + rng.nextFloat() * 260f,
                0.58f + rng.nextFloat() * 0.32f,
                0.05f,
                0.20f + rng.nextFloat() * 0.18f
            )
            MembraneDrumGenre.INDUSTRIAL_MEM -> listOf(
                360f + rng.nextFloat() * 320f,
                0.35f + rng.nextFloat() * 0.40f,
                if (role == MembranePadRole.SNARE_MEMBRANE || idx % 3 == 0) 0.55f else 0.18f,
                0.48f + rng.nextFloat() * 0.36f
            )
            MembraneDrumGenre.MARCHING_CORPS -> listOf(
                if (role == MembranePadRole.SNARE_MEMBRANE) 150f + rng.nextFloat() * 90f else 240f + rng.nextFloat() * 200f,
                0.42f + rng.nextFloat() * 0.28f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.68f + rng.nextFloat() * 0.18f else 0.08f,
                0.24f + rng.nextFloat() * 0.20f
            )
            MembraneDrumGenre.BRAZIL_BATUCADA -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 580f + rng.nextFloat() * 320f else 230f + rng.nextFloat() * 190f,
                0.48f + rng.nextFloat() * 0.30f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.58f + rng.nextFloat() * 0.20f else 0.04f,
                0.22f + rng.nextFloat() * 0.22f
            )
            MembraneDrumGenre.TRIBAL_RITUAL -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 880f + rng.nextFloat() * 440f else 420f + rng.nextFloat() * 300f,
                0.52f + rng.nextFloat() * 0.34f,
                0.06f,
                0.32f + rng.nextFloat() * 0.26f
            )
            MembraneDrumGenre.ANY -> listOf(380f, 0.35f, 0.10f, 0.22f)
        }

        val driveChar = when (genre) {
            MembraneDrumGenre.INDUSTRIAL_MEM -> DriveCharacter.WAVEFOLD
            MembraneDrumGenre.TAIKO_CINEMA, MembraneDrumGenre.TRIBAL_RITUAL -> DriveCharacter.TUBE_ASYMMETRIC
            MembraneDrumGenre.MARCHING_CORPS -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.TAPE_WARMTH
        }

        return MembraneDrumPatch(
            role = role,
            fundamentalHz = f0,
            strikeRadius = strikeRadius,
            tensionBloom = bloom,
            decayMs = decayMs,
            shellResonance = 0.32f + rng.nextFloat() * 0.48f,
            wireBuzz = wire,
            malletHardness = when {
                role == MembranePadRole.RIM_CLICK -> 0.92f
                genre == MembraneDrumGenre.MARCHING_CORPS -> 0.72f + rng.nextFloat() * 0.24f
                else -> 0.32f + rng.nextFloat() * 0.58f
            },
            syahiHarmonic = when {
                role == MembranePadRole.HIGH_TABLA && genre !in setOf(MembraneDrumGenre.BRAZIL_BATUCADA, MembraneDrumGenre.MARCHING_CORPS) ->
                    0.68f + rng.nextFloat() * 0.24f
                genre == MembraneDrumGenre.TABLA_DOHOL && role in setOf(MembranePadRole.MID_FRAME, MembranePadRole.DEEP_TOM) ->
                    0.35f + rng.nextFloat() * 0.25f
                else -> 0f
            },
            cutoffHz = if (role == MembranePadRole.RIM_CLICK) 9200f else 2600f + rng.nextFloat() * 5800f,
            resonanceQ = 1.0f + rng.nextFloat() * 1.5f,
            drive = drive,
            driveCharacter = driveChar,
            vintageMode = VintageMode.CLEAN_16BIT,
            seed = rng.nextInt(1, 99999),
            rollSpacingMs = if (role == MembranePadRole.MALLET_ROLL) rng.nextDouble(32.0, 62.0).toFloat() else 44f,
            rollStrength = if (role == MembranePadRole.MALLET_ROLL) rng.nextDouble(.42, .72).toFloat() else .55f,
            bloomDirection = when (genre) {
                MembraneDrumGenre.ORCHESTRAL_TOM, MembraneDrumGenre.TABLA_DOHOL -> -1f
                else -> 1f
            }
        )
    }

    private fun buildName(genre: MembraneDrumGenre, role: MembranePadRole, midi: Int, idx: Int): String {
        val note = Sub808Synth.noteName(midi)
        return when (role) {
            MembranePadRole.TAIKO_BOOM -> when (genre) {
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Surdo $note"
                MembraneDrumGenre.MARCHING_CORPS -> "BassDrm $note"
                MembraneDrumGenre.TRIBAL_RITUAL -> "WarBoom $note"
                MembraneDrumGenre.TABLA_DOHOL -> "Dohol $note"
                MembraneDrumGenre.FRAME_BODHRAN -> "Bodhran $note"
                MembraneDrumGenre.ORCHESTRAL_TOM -> "TimpLo $note"
                else -> "Odaiko $note"
            }
            MembranePadRole.DEEP_TOM -> when (genre) {
                MembraneDrumGenre.MARCHING_CORPS -> "Quad $note"
                MembraneDrumGenre.BRAZIL_BATUCADA -> "SurdoMid $note"
                MembraneDrumGenre.ORCHESTRAL_TOM -> "Timpani $note"
                MembraneDrumGenre.TABLA_DOHOL -> "Bayan $note"
                MembraneDrumGenre.TAIKO_CINEMA -> "Nagado $note"
                else -> "MemTom $note"
            }
            MembranePadRole.MID_FRAME -> when (genre) {
                MembraneDrumGenre.FRAME_BODHRAN -> "Frame $note"
                MembraneDrumGenre.TAIKO_CINEMA -> "Hira $note"
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Timbal $note"
                else -> "Frame $note"
            }
            MembranePadRole.SNARE_MEMBRANE -> when (genre) {
                MembraneDrumGenre.MARCHING_CORPS -> "KevlarSn $note"
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Caixa $note"
                MembraneDrumGenre.INDUSTRIAL_MEM -> "WireMem $note"
                else -> "SnrMem $note"
            }
            MembranePadRole.HIGH_TABLA -> when (genre) {
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Repiniq $note"
                MembraneDrumGenre.MARCHING_CORPS -> "Spock $note"
                MembraneDrumGenre.TAIKO_CINEMA -> "Shime $note"
                MembraneDrumGenre.FRAME_BODHRAN -> "Tipper $note"
                else -> "Dayan $note"
            }
            MembranePadRole.RIM_CLICK -> when (genre) {
                MembraneDrumGenre.TAIKO_CINEMA -> "KaRim $note"
                MembraneDrumGenre.TRIBAL_RITUAL -> "BoneRim $note"
                MembraneDrumGenre.FRAME_BODHRAN -> "OakRim $note"
                else -> "MemRim ${idx + 1}"
            }
            MembranePadRole.MALLET_ROLL -> when (genre) {
                MembraneDrumGenre.ORCHESTRAL_TOM -> "TimpRoll $note"
                MembraneDrumGenre.MARCHING_CORPS -> "FlamRoll $note"
                else -> "Mallet $note"
            }
        }
    }

    fun renderPad(patch: MembraneDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        MembraneVoiceRenderer.render(patch, velocity, checkCancelled)

    internal fun renderAfrican(patch: MembraneDrumPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig): ShortArray =
        renderConfigured(patch, velocity, checkCancelled, config)

    private fun renderConfigured(patch: MembraneDrumPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig?): ShortArray {
        val p = patch.validated().let { if (config != null) it.copy(fundamentalHz = config.fundamentalHz) else it }
        val africanPitch = config?.let { AfricanPitchEnvelope(it, SR * 2) }
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = (0.65 + 0.35 * velNorm).toFloat()
        val oversample = 2
        val renderRate = SR * oversample
        val decayTau = (p.decayMs / 1000.0) * 0.34
        val totalSec = (decayTau * 6.8 + 0.05).coerceIn(0.08, 3.2)
        val totalSamples = (totalSec * SR).roundToInt().coerceIn(2200, SR * 4)
        val renderLen = totalSamples * oversample
        val rng = FastAudioRng(p.seed.toLong() * 2654435761L + 17L)
        val phases = DoubleArray(MODE_RATIOS.size) { i -> (i * 0.137) % 1.0 }

        // Radial mode weighting: center strikes emphasize m=0 modes; edge strikes excite m>=1 modes
        val modeWeights = DoubleArray(MODE_RATIOS.size) { i ->
            val m = MODE_ORDERS[i]
            val r = p.strikeRadius.toDouble()
            val radialGain = if (m == 0) {
                cos(r * PI * 0.48).coerceAtLeast(0.18)
            } else {
                (sin(r * PI * 0.85) * (0.45 + 0.55 * r)).coerceAtLeast(0.08)
            }
            radialGain / (1.0 + i * 0.32)
        }

        val svf = ResonantSvf((p.cutoffHz * velBright).coerceIn(200f, 16000f).toDouble(), p.resonanceQ.toDouble(), renderRate)
        val shellHz = config?.cavityHz?.toDouble() ?: (p.fundamentalHz * 1.48).coerceIn(60.0, 1800.0)
        val shellSvf = ResonantSvf(shellHz, 2.8, renderRate)
        val wireHp = ResonantSvf(2400.0, 1.4, renderRate)
        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = SR,
            oversample = oversample,
            subProtect = p.fundamentalHz < 120f
        )

        val out = ShortArray(totalSamples)
        val attackSamples = (renderRate * (0.0012 + (1.0 - p.malletHardness) * 0.006)).roundToInt().coerceAtLeast(16)
        val bloomTau = 0.022 + p.tensionBloom * 0.045
        val releaseSamples = (totalSamples * 0.14).coerceIn(SR * 0.025, SR * 0.140)

        // Recursive 1-pole multipliers eliminate ~13 exp() calls per sample
        val bloomStep = exp(-1.0 / (renderRate * bloomTau))
        var bloomEnv = 1.0
        val modeSteps = DoubleArray(MODE_RATIOS.size) { m -> exp(-1.0 / (renderRate * (decayTau / MODE_DAMPING[m]))) }
        val modeEnvs = DoubleArray(MODE_RATIOS.size) { 1.0 }
        val clickStep = exp(-1.0 / (renderRate * (0.0018 + (1.0 - p.malletHardness) * 0.0045)))
        var clickBaseEnv = 1.0
        val rimStep = exp(-1.0 / (renderRate * 0.006))
        var rimEnv = 1.0
        val wireStep = exp(-1.0 / (renderRate * (decayTau * 0.58)))
        var wireEnv = 1.0
        val roll1Idx = (0.044 * renderRate).roundToInt()
        val roll2Idx = (0.092 * renderRate).roundToInt()
        val rollRampSamples = (0.002 * renderRate).roundToInt().coerceAtLeast(1)
        val roll1Step = exp(-1.0 / (renderRate * 0.032))
        val roll2Step = exp(-1.0 / (renderRate * 0.028))
        var roll1Env = 1.0
        var roll2Env = 1.0

        val shellScale = if (p.role == MembranePadRole.RIM_CLICK) 0.25 else 1.0
        val syahi = p.syahiHarmonic.coerceIn(0f, 1f).toDouble()
        var clickLp = 0.0
        val clickLpAlpha = 1.0 - exp(-2.0 * PI * 3200.0 / renderRate)

        for (n in 0 until renderLen) {
            if ((n and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }
            val t = n.toDouble() / renderRate
            val atk = if (n < attackSamples) 0.5 * (1.0 - cos(PI * n / attackSamples)) else 1.0

            // Tension pitch bloom: rises slightly on impact or drops smoothly like a taiko/tabla
            val pitchMult = africanPitch?.nextRatio() ?: (1.0 + p.tensionBloom * 0.42 * bloomEnv)
            bloomEnv *= bloomStep

            // Smooth flam/drag re-excitation envelopes for MALLET_ROLL (no step discontinuities)
            val rollReHit1 = if (p.role == MembranePadRole.MALLET_ROLL && n >= roll1Idx) {
                val dn = n - roll1Idx
                val rAtk = if (dn < rollRampSamples) dn.toDouble() / rollRampSamples else 1.0
                val v = rAtk * roll1Env * 0.55
                roll1Env *= roll1Step
                v
            } else 0.0
            val rollReHit2 = if (p.role == MembranePadRole.MALLET_ROLL && n >= roll2Idx) {
                val dn = n - roll2Idx
                val rAtk = if (dn < rollRampSamples) dn.toDouble() / rollRampSamples else 1.0
                val v = rAtk * roll2Env * 0.42
                roll2Env *= roll2Step
                v
            } else 0.0
            val rollExcite = 1.0 + rollReHit1 + rollReHit2

            var membraneSum = 0.0
            for (m in MODE_RATIOS.indices) {
                // Raman syahi loading pulls J11 -> 2.0, J21 & J02 -> 3.0 (eliminates mode 3 inversion)
                val ratio = when (m) {
                    1 -> MODE_RATIOS[m] + (2.000 - MODE_RATIOS[m]) * syahi
                    2, 3 -> MODE_RATIOS[m] + (3.000 - MODE_RATIOS[m]) * syahi
                    else -> MODE_RATIOS[m]
                }
                val freq = p.fundamentalHz * ratio * pitchMult
                phases[m] += freq / renderRate
                if (phases[m] >= 1.0) phases[m] -= floor(phases[m])
                // Smooth Nyquist rolloff between 20 kHz and 22 kHz prevents step-click turn-on
                val nyqAtten = ((22000.0 - freq) / 2000.0).coerceIn(0.0, 1.0)
                if (nyqAtten > 0.0) {
                    membraneSum += SynthAudioCommon.fastSinNorm(phases[m]) * modeWeights[m] * modeEnvs[m] * nyqAtten
                }
                modeEnvs[m] *= modeSteps[m]
            }

            // Mallet impact transient with band-limited noise onset (no raw sample-0 white spike)
            val clickEnv = clickBaseEnv + rollReHit1 * 0.45 + rollReHit2 * 0.4
            clickBaseEnv *= clickStep
            clickLp += clickLpAlpha * (rng.nextSigned() - clickLp)
            val malletClick = if (clickEnv > 1e-4) {
                (clickLp * 0.18 + SynthAudioCommon.fastSinNorm((t * p.fundamentalHz * 3.1) % 1.0) * 0.65) * clickEnv * p.malletHardness * 0.52 * atk
            } else 0.0
            val rimWood = if (p.role == MembranePadRole.RIM_CLICK && rimEnv > 1e-4) {
                val r = SynthAudioCommon.fastSinNorm((t * 1950.0) % 1.0) * rimEnv * 0.32 * atk
                rimEnv *= rimStep
                r
            } else 0.0

            val shell = shellSvf.processBandPass(membraneSum) * p.shellResonance * 0.85 * shellScale

            val wireNoise = if (p.wireBuzz > 0.01f && wireEnv > 1e-5) {
                val src = rng.nextSigned() * wireEnv
                val w = wireHp.processHighPass(src) * p.wireBuzz * (0.25 + 0.75 * abs(membraneSum).coerceIn(0.0, 1.0))
                wireEnv *= wireStep
                w
            } else 0.0

            val raw = (membraneSum * rollExcite + shell) * atk + malletClick + rimWood + wireNoise * atk
            val filtered = svf.process(raw)
            val frame = n / oversample
            val rem = (totalSamples - 1 - frame).toDouble()
            val fadeOut = if (rem >= releaseSamples) 1.0 else 0.5 * (1.0 - cos(PI * (rem / releaseSamples).coerceIn(0.0, 1.0)))
            if (postChain.step(n, filtered * 0.68, fadeOut * p.level * velNorm)) {
                out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
        out[0] = 0
        out[out.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(out)
    }
}
