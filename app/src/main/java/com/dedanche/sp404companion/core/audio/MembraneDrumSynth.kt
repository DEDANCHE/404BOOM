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
    AFRO_DJEMBE_MEM("Afro Djembe & Ashiko", "Afro Mem", "Goblet skin slaps, deep bass thumps, edge tones & fast rolls"),
    BRAZIL_BATUCADA("Brazilian Batucada & Surdo", "Batucada", "Booming surdo 1/2/3, repinique rim shots & caixa wire rattle"),
    DUB_NYABINGHI_MEM("Dub & Nyabinghi Skins", "Dub Skins", "Deep reverby fundeh booms, muted hand rolls & warm tape skins"),
    FRAME_BODHRAN("Frame Drum & Bodhran", "Frame Drm", "Hand-struck radial membrane modes, tipper slaps & wooden rims"),
    INDUSTRIAL_MEM("Industrial Tension & Wire", "Ind Mem", "Overdriven tensioned skins, rattling snare-wires & heavy shell clang"),
    JAZZ_BRUSH_MEM("Jazz Calfskin & Toms", "Jazz Mem", "Warm loose calfskin toms, airy wire brushes & woody maple rims"),
    MARCHING_CORPS("Marching Drumline & Quads", "Drumline", "High-tension Kevlar snares, multi-tenor quads & tonal bass drums"),
    MIDDLE_EAST_DARBUKA("Darbuka, Bendir & Riq", "Darbuka", "Crisp doum/tek goblet snaps, bendir frame buzz & metallic edge clicks"),
    ORCHESTRAL_TOM("Concert Toms & Timpani", "Timpani", "Tuned kettle resonators, pitch-bloom strikes & malleted rolls"),
    TABLA_DOHOL("Tabla, Dohol & Bass Drum", "Dohol", "High-tension center-weighted syahi modes & deep double-head thumps"),
    TAIKO_CINEMA("Taiko & Cinema Booms", "Taiko", "Massive cedar-shell taikos, tensioned booms & rim cracks"),
    TRIBAL_RITUAL("Cavernous Ritual War Drums", "War Drums", "Huge hide skin booms, ensemble flam strikes & bone/rim clicks"),
    BELE("Bèlè Martinique", "BÈLÈ"),
    GWO_KA("Gwo Ka Guadeloupe", "GWO KA"),
    SHATTA("Shatta Martinique", "SHATTA", "Short membrane kicks, dry rims and bright percussion")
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
    val bloomDirection: Float = 1f,
    val caribbeanHeel: Boolean = false,
    val caribbeanChacha: Boolean = false,
    val caribbeanCavity: Boolean = false,
    val reference: MembraneReference? = null
) {
    fun validated(): MembraneDrumPatch = copy(
        fundamentalHz = (if (fundamentalHz.isFinite()) fundamentalHz else 68f).coerceIn(32f, if (role == MembranePadRole.RIM_CLICK) 1600f else 920f),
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

private data class MembraneGenreProfile(
    val decay: Float = 1f,
    val shell: Float = 0f,
    val hardness: Float = 0f,
    val cutoff: Float = 1f,
    val resonance: Float = 1f,
    val drive: Float = 0f,
    val bloom: Float = 1f,
    val character: DriveCharacter? = null
)

private fun MembraneDrumGenre.profile(): MembraneGenreProfile = when (this) {
    MembraneDrumGenre.ANY -> MembraneGenreProfile()
    MembraneDrumGenre.TAIKO_CINEMA -> MembraneGenreProfile(1.18f, .10f, .10f, .86f, .95f, .05f, 1.12f, DriveCharacter.TUBE_ASYMMETRIC)
    MembraneDrumGenre.FRAME_BODHRAN -> MembraneGenreProfile(.88f, .08f, -.04f, .98f, 1.10f, 0f, .90f)
    MembraneDrumGenre.ORCHESTRAL_TOM -> MembraneGenreProfile(1.28f, .06f, -.10f, .82f, .90f, -.02f)
    MembraneDrumGenre.TABLA_DOHOL -> MembraneGenreProfile(.92f, .07f, .14f, 1.10f, 1.24f, .02f, 1.08f)
    MembraneDrumGenre.INDUSTRIAL_MEM -> MembraneGenreProfile(1.04f, .12f, .16f, 1.16f, 1.22f, .16f, 1.08f, DriveCharacter.WAVEFOLD)
    MembraneDrumGenre.MARCHING_CORPS -> MembraneGenreProfile(.72f, .10f, .20f, 1.12f, 1.18f, .05f, .88f, DriveCharacter.WAVEFOLD)
    MembraneDrumGenre.BRAZIL_BATUCADA -> MembraneGenreProfile(1.05f, .04f, .08f, 1.02f, 1.08f, .03f, 1.12f)
    MembraneDrumGenre.TRIBAL_RITUAL -> MembraneGenreProfile(1.35f, .16f, -.12f, .66f, .88f, .04f, 1.18f, DriveCharacter.TUBE_ASYMMETRIC)
    MembraneDrumGenre.AFRO_DJEMBE_MEM -> MembraneGenreProfile(.88f, .02f, .06f, 1.12f, 1.08f, .02f, 1.04f, DriveCharacter.TUBE_ASYMMETRIC)
    MembraneDrumGenre.DUB_NYABINGHI_MEM -> MembraneGenreProfile(1.24f, .08f, -.10f, .70f, 1.04f, .03f, .88f, DriveCharacter.TAPE_WARMTH)
    MembraneDrumGenre.JAZZ_BRUSH_MEM -> MembraneGenreProfile(.94f, -.04f, -.14f, .76f, .82f, -.02f, .82f, DriveCharacter.TAPE_WARMTH)
    MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> MembraneGenreProfile(.82f, .06f, .18f, 1.14f, 1.26f, .02f, 1.10f)
    MembraneDrumGenre.SHATTA -> MembraneGenreProfile(.74f, -.08f, .10f, 1.18f, 1.14f, .08f, 1.04f, DriveCharacter.TUBE_ASYMMETRIC)
    MembraneDrumGenre.BELE -> MembraneGenreProfile(.86f, .04f, -.02f, 1.06f, 1.12f, 0f, 1.06f)
    MembraneDrumGenre.GWO_KA -> MembraneGenreProfile(.94f, .06f, .04f, 1.12f, 1.18f, .02f, 1.10f)
}

private fun MembraneDrumPatch.withGenreProfile(genre: MembraneDrumGenre): MembraneDrumPatch {
    val p = genre.profile()
    return copy(
        decayMs = decayMs * p.decay,
        shellResonance = (shellResonance + p.shell).coerceIn(0f, 1f),
        malletHardness = (malletHardness + p.hardness).coerceIn(.05f, 1f),
        cutoffHz = cutoffHz * p.cutoff,
        resonanceQ = resonanceQ * p.resonance,
        drive = drive + p.drive,
        tensionBloom = tensionBloom * p.bloom,
        driveCharacter = p.character ?: driveCharacter
    ).validated()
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
    private val SR get() = OfflineRenderRate.current

    // Circular membrane Bessel zeros normalized to J01 = 2.4048 (8th mode is J03, m=0)
    private val MODE_RATIOS = doubleArrayOf(1.000, 1.593, 2.135, 2.295, 2.652, 2.917, 3.155, 3.599)
    private val MODE_ORDERS = intArrayOf(0, 1, 2, 0, 3, 1, 4, 0) // angular order m
    private val MODE_DAMPING = doubleArrayOf(1.0, 1.38, 1.85, 2.15, 2.55, 2.95, 3.40, 3.90)
    private val RADIAL_PEAKS = doubleArrayOf(1.0, 0.582, 0.487, 0.435, 0.400)

    private fun besselJ(order: Int, x: Double): Double {
        var term = 1.0
        for (j in 1..order) term *= x * 0.5 / j
        var sum = term
        for (k in 1..24) {
            term *= -(x * x * 0.25) / (k * (k + order))
            sum += term
        }
        return sum
    }

    fun resolveGenre(genre: MembraneDrumGenre, random: Random): MembraneDrumGenre {
        if (genre != MembraneDrumGenre.ANY) return genre
        return MembraneDrumGenre.entries.filter { it != MembraneDrumGenre.ANY }.random(random)
    }

    /** Generates a single genre- and role-aware [MembraneDrumPatch] with multi-archetype variation. */
    fun randomPatch(
        role: MembranePadRole,
        genre: MembraneDrumGenre = MembraneDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): MembraneDrumPatch {
        val g = resolveGenre(genre, random)
        if (g == MembraneDrumGenre.BELE || g == MembraneDrumGenre.GWO_KA) {
            val kit = generateRandomMembraneKit(g, rootNote, scale, random, activePadIndices = emptySet())
            val matching = kit.mapNotNull { it.membranePatch }.filter { it.role == role }
            return (if (matching.isNotEmpty()) matching[random.nextInt(matching.size)]
                else kit.first().membranePatch!!.copy(role = role)).validated()
        }
        val musicalRoot = 24 + Math.floorMod(rootNote, 12)
        val scalePool = List(24) { musicalRoot + (it / scale.intervals.size) * 12 + scale.intervals[it % scale.intervals.size] }
        val midi = scalePool[random.nextInt(scalePool.size)]
        return buildPatch(g, role, midi, random.nextInt(16), musicalRoot, scale, random).validated()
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
        if (g == MembraneDrumGenre.BELE || g == MembraneDrumGenre.GWO_KA) {
            val kitTuneMult = CaribbeanVoicing.semiJitter(CaribbeanVoicing.rootMultiplier(rootNote), 0.8, random)
            return CaribbeanVoicing.specs(g == MembraneDrumGenre.BELE).mapIndexed { idx, v ->
                checked()
                val role = if (v.kind != 0) MembranePadRole.RIM_CLICK else MembranePadRole.DEEP_TOM
                val baseRadius = when { v.kind != 0 -> if (v.stroke == 1) .85f else .55f; v.stroke == 1 -> .85f; v.stroke == 2 -> .55f; v.name.endsWith("Open") -> .42f; else -> .15f }
                val baseHard = when { v.stroke == 1 -> .95f; v.kind == 0 && v.stroke == 2 -> .30f; v.kind == 0 && v.name.endsWith("Open") -> .55f; else -> .45f }
                val patch = MembraneDrumPatch(
                    role = role,
                    fundamentalHz = CaribbeanVoicing.semiJitter(v.hz * kitTuneMult, 1.3, random),
                    strikeRadius = (baseRadius + CaribbeanVoicing.range(-0.09, 0.09, random)).coerceIn(0.05f, 0.96f),
                    tensionBloom = if (v.stroke == 3) CaribbeanVoicing.range(0.62, 0.94, random) else CaribbeanVoicing.range(0.06, 0.24, random),
                    decayMs = CaribbeanVoicing.jitter(v.decay, 0.22, random),
                    shellResonance = if (v.kind == 0) CaribbeanVoicing.range(0.40, 0.72, random) else CaribbeanVoicing.range(0.08, 0.26, random),
                    wireBuzz = if (v.kind == 2) CaribbeanVoicing.range(0.50, 0.80, random) else 0f,
                    malletHardness = (baseHard + CaribbeanVoicing.range(-0.12, 0.12, random)).coerceIn(0.18f, 0.98f),
                    drive = CaribbeanVoicing.range(0.04, 0.20, random),
                    seed = random.nextInt(1, Int.MAX_VALUE),
                    bloomMs = if (v.stroke == 3) CaribbeanVoicing.jitter(85f, 0.24, random) else 0f,
                    caribbeanHeel = v.kind == 0 && v.stroke == 3,
                    caribbeanChacha = v.kind == 2,
                    caribbeanCavity = v.kind == 0
                ).withGenreProfile(g)
                KitPad(idx, v.name, if (idx in activePadIndices) renderPad(patch, checkCancelled = checked)
                    else ShortArray(0), membranePatch = patch)
            }
        }

        val musicalRoot = 24 + Math.floorMod(rootNote, 12)
        val scalePool = List(24) { musicalRoot + (it / scale.intervals.size) * 12 + scale.intervals[it % scale.intervals.size] }
        fun pickMidi(minDeg: Int, maxDeg: Int): Int {
            val lo = minDeg.coerceIn(0, scalePool.lastIndex)
            val hi = maxDeg.coerceIn(lo, scalePool.lastIndex)
            return scalePool[random.nextInt(lo, hi + 1)]
        }

        val roles = if (g == MembraneDrumGenre.SHATTA) {
            listOf(
                MembranePadRole.TAIKO_BOOM, MembranePadRole.TAIKO_BOOM,
                MembranePadRole.SNARE_MEMBRANE, MembranePadRole.RIM_CLICK,
                MembranePadRole.RIM_CLICK, MembranePadRole.RIM_CLICK, MembranePadRole.MID_FRAME,
                MembranePadRole.HIGH_TABLA, MembranePadRole.DEEP_TOM, MembranePadRole.MID_FRAME,
                MembranePadRole.HIGH_TABLA, MembranePadRole.SNARE_MEMBRANE, MembranePadRole.MALLET_ROLL,
                MembranePadRole.RIM_CLICK, MembranePadRole.DEEP_TOM, MembranePadRole.TAIKO_BOOM
            )
        } else {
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
            lowRoles + midRoles + highRoles + topRoles
        }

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
            KitPad(padIndex = idx, name = name, pcm = pcm, membranePatch = patch)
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

        if (genre == MembraneDrumGenre.SHATTA) {
            val kick = role == MembranePadRole.TAIKO_BOOM
            val rim = role == MembranePadRole.RIM_CLICK
            val snare = role == MembranePadRole.SNARE_MEMBRANE
            return MembraneDrumPatch(
                role = role,
                fundamentalHz = if (kick) f0.coerceIn(42f, 65f) else f0,
                strikeRadius = when {
                    kick -> 0.09f + rng.nextFloat() * 0.08f
                    rim -> 0.85f + rng.nextFloat() * 0.10f
                    else -> 0.42f + rng.nextFloat() * 0.24f
                },
                tensionBloom = if (kick) 0.52f + rng.nextFloat() * 0.22f else 0.08f + rng.nextFloat() * 0.12f,
                decayMs = when {
                    kick -> 185f + rng.nextFloat() * 60f
                    rim -> 52f + rng.nextFloat() * 28f
                    snare -> 125f + rng.nextFloat() * 45f
                    else -> 95f + rng.nextFloat() * 45f
                },
                shellResonance = if (kick) 0.30f + rng.nextFloat() * 0.16f else 0.12f + rng.nextFloat() * 0.12f,
                wireBuzz = if (snare) 0.50f + rng.nextFloat() * 0.24f else if (rim) 0.15f + rng.nextFloat() * 0.15f else 0f,
                malletHardness = 0.78f + rng.nextFloat() * 0.18f,
                cutoffHz = if (kick) 2800f + rng.nextFloat() * 900f else 9200f + rng.nextFloat() * 2400f,
                drive = if (kick) 0.26f + rng.nextFloat() * 0.14f else 0.08f + rng.nextFloat() * 0.10f,
                bloomMs = if (kick) 28f + rng.nextFloat() * 18f else 0f,
                bloomDirection = 1f,
                seed = rng.nextInt(1, Int.MAX_VALUE)
            ).withGenreProfile(genre)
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
                0.62f + rng.nextFloat() * 0.26f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.58f + rng.nextFloat() * 0.20f else 0.04f,
                0.22f + rng.nextFloat() * 0.22f
            )
            MembraneDrumGenre.TRIBAL_RITUAL -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 880f + rng.nextFloat() * 440f else 420f + rng.nextFloat() * 300f,
                0.52f + rng.nextFloat() * 0.34f,
                0.06f,
                0.32f + rng.nextFloat() * 0.26f
            )
            MembraneDrumGenre.AFRO_DJEMBE_MEM -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 320f + rng.nextFloat() * 180f else 140f + rng.nextFloat() * 180f,
                0.44f + rng.nextFloat() * 0.34f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.28f else 0.04f,
                0.20f + rng.nextFloat() * 0.20f
            )
            MembraneDrumGenre.DUB_NYABINGHI_MEM -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 640f + rng.nextFloat() * 340f else 310f + rng.nextFloat() * 240f,
                0.32f + rng.nextFloat() * 0.28f,
                if (role == MembranePadRole.SNARE_MEMBRANE) 0.40f else 0.06f,
                0.24f + rng.nextFloat() * 0.22f
            )
            MembraneDrumGenre.JAZZ_BRUSH_MEM -> listOf(
                if (role == MembranePadRole.TAIKO_BOOM) 320f + rng.nextFloat() * 180f else 220f + rng.nextFloat() * 180f,
                0.22f + rng.nextFloat() * 0.22f,
                if (role == MembranePadRole.SNARE_MEMBRANE || role == MembranePadRole.MID_FRAME) 0.45f + rng.nextFloat() * 0.22f else 0.05f,
                0.12f + rng.nextFloat() * 0.14f
            )
            MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> listOf(
                if (role == MembranePadRole.RIM_CLICK || role == MembranePadRole.HIGH_TABLA) 130f + rng.nextFloat() * 120f else 260f + rng.nextFloat() * 220f,
                0.48f + rng.nextFloat() * 0.32f,
                if (role == MembranePadRole.MID_FRAME || role == MembranePadRole.SNARE_MEMBRANE) 0.36f + rng.nextFloat() * 0.24f else 0.04f,
                0.18f + rng.nextFloat() * 0.18f
            )
            MembraneDrumGenre.SHATTA, MembraneDrumGenre.BELE, MembraneDrumGenre.GWO_KA, MembraneDrumGenre.ANY -> listOf(380f, 0.35f, 0.10f, 0.22f)
        }

        val arche = rng.nextInt(3)
        val driveChar = when (genre) {
            MembraneDrumGenre.INDUSTRIAL_MEM -> DriveCharacter.WAVEFOLD
            MembraneDrumGenre.TAIKO_CINEMA, MembraneDrumGenre.AFRO_DJEMBE_MEM -> DriveCharacter.TUBE_ASYMMETRIC
            MembraneDrumGenre.MARCHING_CORPS -> DriveCharacter.WAVEFOLD
            else -> if (arche == 2) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH
        }
        val vintage = when (genre) {
            MembraneDrumGenre.DUB_NYABINGHI_MEM -> if (rng.nextBoolean()) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
            MembraneDrumGenre.JAZZ_BRUSH_MEM -> if (rng.nextInt(3) == 0) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
            else -> VintageMode.CLEAN_16BIT
        }

        val effectiveDecayMs = when (role) {
            MembranePadRole.RIM_CLICK -> decayMs.coerceIn(70f, 130f)
            MembranePadRole.SNARE_MEMBRANE -> decayMs.coerceIn(145f, 255f)
            MembranePadRole.HIGH_TABLA -> if (genre == MembraneDrumGenre.AFRO_DJEMBE_MEM) {
                decayMs.coerceIn(115f, 195f)
            } else {
                decayMs.coerceIn(170f, 295f)
            }
            else -> decayMs
        }
        val wireFreeGenre = genre in setOf(
            MembraneDrumGenre.FRAME_BODHRAN,
            MembraneDrumGenre.TABLA_DOHOL,
            MembraneDrumGenre.TRIBAL_RITUAL
        )
        val effectiveWire = if (role == MembranePadRole.SNARE_MEMBRANE && !wireFreeGenre) maxOf(wire, 0.44f) else wire

        val patch = MembraneDrumPatch(
            role = role,
            fundamentalHz = f0,
            strikeRadius = strikeRadius,
            tensionBloom = if (role == MembranePadRole.HIGH_TABLA) (bloom * 0.72f).coerceIn(0.15f, 0.55f) else bloom,
            decayMs = effectiveDecayMs,
            shellResonance = when {
                role == MembranePadRole.RIM_CLICK -> 0.14f + rng.nextFloat() * 0.16f
                genre == MembraneDrumGenre.TRIBAL_RITUAL -> 0.65f + rng.nextFloat() * 0.23f
                else -> 0.28f + rng.nextFloat() * 0.56f
            },
            wireBuzz = effectiveWire,
            malletHardness = when {
                role == MembranePadRole.RIM_CLICK -> 0.94f
                genre == MembraneDrumGenre.TRIBAL_RITUAL -> 0.18f + rng.nextFloat() * 0.27f
                genre == MembraneDrumGenre.JAZZ_BRUSH_MEM -> 0.22f + rng.nextFloat() * 0.38f
                role == MembranePadRole.HIGH_TABLA -> 0.72f + rng.nextFloat() * 0.24f
                role == MembranePadRole.SNARE_MEMBRANE -> 0.68f + rng.nextFloat() * 0.24f
                genre in setOf(MembraneDrumGenre.MARCHING_CORPS, MembraneDrumGenre.MIDDLE_EAST_DARBUKA) -> 0.68f + rng.nextFloat() * 0.28f
                else -> 0.28f + rng.nextFloat() * 0.64f
            },
            syahiHarmonic = when {
                role == MembranePadRole.HIGH_TABLA && genre !in setOf(MembraneDrumGenre.BRAZIL_BATUCADA, MembraneDrumGenre.MARCHING_CORPS, MembraneDrumGenre.ORCHESTRAL_TOM) ->
                    0.64f + rng.nextFloat() * 0.28f
                genre in setOf(MembraneDrumGenre.TABLA_DOHOL, MembraneDrumGenre.MIDDLE_EAST_DARBUKA) && role in setOf(MembranePadRole.MID_FRAME, MembranePadRole.DEEP_TOM) ->
                    0.32f + rng.nextFloat() * 0.28f
                else -> 0f
            },
            cutoffHz = when {
                role == MembranePadRole.RIM_CLICK -> 9800f
                role == MembranePadRole.HIGH_TABLA -> 5800f + rng.nextFloat() * 4400f
                genre == MembraneDrumGenre.TRIBAL_RITUAL -> 1600f + rng.nextFloat() * 2600f
                genre == MembraneDrumGenre.DUB_NYABINGHI_MEM -> 1800f + rng.nextFloat() * 3400f
                genre == MembraneDrumGenre.AFRO_DJEMBE_MEM -> 5200f + rng.nextFloat() * 5000f
                else -> 2400f + rng.nextFloat() * 6400f
            },
            resonanceQ = 0.9f + rng.nextFloat() * 1.8f,
            drive = drive,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = rng.nextInt(1, 99999),
            rollSpacingMs = if (role == MembranePadRole.MALLET_ROLL) rng.nextDouble(34.0, 56.0).toFloat() else 44f,
            rollStrength = if (role == MembranePadRole.MALLET_ROLL) rng.nextDouble(.58, .88).toFloat() else .55f,
            bloomDirection = when (genre) {
                MembraneDrumGenre.ORCHESTRAL_TOM, MembraneDrumGenre.TABLA_DOHOL, MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> -1f
                else -> if (arche == 1 && role == MembranePadRole.DEEP_TOM) -1f else 1f
            }
        )
        return MembraneCalibration.apply(patch, genre, midi, root, scale).withGenreProfile(genre)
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
                MembraneDrumGenre.AFRO_DJEMBE_MEM -> "Dunun $note"
                MembraneDrumGenre.DUB_NYABINGHI_MEM -> "Fundeh $note"
                MembraneDrumGenre.JAZZ_BRUSH_MEM -> "JazzBd $note"
                MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> "Doum $note"
                else -> "Odaiko $note"
            }
            MembranePadRole.DEEP_TOM -> when (genre) {
                MembraneDrumGenre.MARCHING_CORPS -> "Quad $note"
                MembraneDrumGenre.BRAZIL_BATUCADA -> "SurdoMid $note"
                MembraneDrumGenre.ORCHESTRAL_TOM -> "Timpani $note"
                MembraneDrumGenre.TABLA_DOHOL -> "Bayan $note"
                MembraneDrumGenre.TAIKO_CINEMA -> "Nagado $note"
                MembraneDrumGenre.AFRO_DJEMBE_MEM -> "Ashiko $note"
                MembraneDrumGenre.DUB_NYABINGHI_MEM -> "DubTom $note"
                MembraneDrumGenre.JAZZ_BRUSH_MEM -> "FloorTom $note"
                MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> "Bendir $note"
                else -> "MemTom $note"
            }
            MembranePadRole.MID_FRAME -> when (genre) {
                MembraneDrumGenre.FRAME_BODHRAN -> "Frame $note"
                MembraneDrumGenre.TAIKO_CINEMA -> "Hira $note"
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Timbal $note"
                MembraneDrumGenre.AFRO_DJEMBE_MEM -> "Djembe $note"
                MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> "RiqFrame $note"
                MembraneDrumGenre.JAZZ_BRUSH_MEM -> "RackTom $note"
                else -> "Frame $note"
            }
            MembranePadRole.SNARE_MEMBRANE -> when (genre) {
                MembraneDrumGenre.MARCHING_CORPS -> "KevlarSn $note"
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Caixa $note"
                MembraneDrumGenre.INDUSTRIAL_MEM -> "WireMem $note"
                MembraneDrumGenre.JAZZ_BRUSH_MEM -> "BrushSn $note"
                MembraneDrumGenre.DUB_NYABINGHI_MEM -> "DubSnr $note"
                MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> "BendirBz $note"
                else -> "SnrMem $note"
            }
            MembranePadRole.HIGH_TABLA -> when (genre) {
                MembraneDrumGenre.BRAZIL_BATUCADA -> "Repiniq $note"
                MembraneDrumGenre.MARCHING_CORPS -> "Spock $note"
                MembraneDrumGenre.TAIKO_CINEMA -> "Shime $note"
                MembraneDrumGenre.FRAME_BODHRAN -> "Tipper $note"
                MembraneDrumGenre.AFRO_DJEMBE_MEM -> "DjmSlap $note"
                MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> "TekSnap $note"
                else -> "Dayan $note"
            }
            MembranePadRole.RIM_CLICK -> when (genre) {
                MembraneDrumGenre.TAIKO_CINEMA -> "KaRim $note"
                MembraneDrumGenre.TRIBAL_RITUAL -> "BoneRim $note"
                MembraneDrumGenre.FRAME_BODHRAN -> "OakRim $note"
                MembraneDrumGenre.JAZZ_BRUSH_MEM -> "MapleRim $note"
                MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> "RiqClick $note"
                else -> "MemRim ${idx + 1}"
            }
            MembranePadRole.MALLET_ROLL -> when (genre) {
                MembraneDrumGenre.ORCHESTRAL_TOM -> "TimpRoll $note"
                MembraneDrumGenre.MARCHING_CORPS -> "FlamRoll $note"
                MembraneDrumGenre.JAZZ_BRUSH_MEM -> "BrushRll $note"
                MembraneDrumGenre.AFRO_DJEMBE_MEM -> "DjmRoll $note"
                else -> "Mallet $note"
            }
        }
    }

    fun renderPad(patch: MembraneDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        MembraneVoiceRenderer.render(patch, velocity, checkCancelled)

    internal fun renderAfrican(patch: MembraneDrumPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig): ShortArray =
        renderConfigured(patch, velocity, checkCancelled, config)

    private fun renderConfigured(patch: MembraneDrumPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig?): ShortArray {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val p = patch.validated().let { if (config != null) it.copy(fundamentalHz = config.fundamentalHz) else it }
        if (velocity <= 0 || p.level <= 0f) {
            checked()
            return FloatRenderCapture.silence(SR / 10)
        }
        val africanPitch = config?.let { AfricanPitchEnvelope(it, SR * 2) }
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val velBright = (0.65 + 0.35 * velNorm).toFloat()
        val oversample = 2
        val renderRate = SR * oversample
        val invRenderRate = 1.0 / renderRate
        val decayTau = (p.decayMs / 1000.0) * 0.34
        val totalSec = (decayTau * 6.8 + 0.05).coerceIn(0.08, 3.2)
        val totalSamples = (totalSec * SR).roundToInt().coerceIn(2200, SR * 4)
        val renderLen = totalSamples * oversample
        val rng = FastAudioRng(p.seed.toLong() * 2654435761L + 17L)
        val phases = DoubleArray(MODE_RATIOS.size) { i -> (i * 0.137) % 1.0 }

        // True 2D circular Bessel radial mode weighting J_m(z_{m,n} * r) with radial nodal circles
        val modeWeights = DoubleArray(MODE_RATIOS.size) { i ->
            val order = MODE_ORDERS[i]
            val r = p.strikeRadius.toDouble()
            val radialGain = besselJ(order, MODE_RATIOS[i] * 2.4048 * r) / RADIAL_PEAKS[order]
            val hardnessTilt = (0.50 + 0.50 * p.malletHardness).pow(i * 0.25)
            val velTilt = (0.68 + 0.32 * velNorm).pow(i * 0.22)
            radialGain * hardnessTilt * velTilt / (1.0 + i * 0.32)
        }

        val svf = ResonantSvf((p.cutoffHz * velBright).coerceIn(200f, 16000f).toDouble(), p.resonanceQ.toDouble(), renderRate)
        val shellHz = config?.cavityHz?.toDouble() ?: (p.fundamentalHz * 1.48).coerceIn(60.0, 1800.0)
        val shellSvf = ResonantSvf(shellHz, 2.8, renderRate)
        val wireBpf = ResonantSvf(1900.0 + p.malletHardness * 900.0, 1.35, renderRate)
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

        val out = FloatRenderCapture.shadow(totalSamples)
        val attackSamples = (renderRate * (0.0012 + (1.0 - p.malletHardness) * 0.006)).roundToInt().coerceAtLeast(16)
        val bloomTau = if (p.bloomMs > 0f && config == null) p.bloomMs / 1000.0 else 0.022 + p.tensionBloom * 0.045
        val releaseSamples = (totalSamples * 0.14).coerceIn(SR * 0.025, SR * 0.140)

        // Recursive 1-pole multipliers eliminate ~13 exp() calls per sample
        val bloomStep = exp(-1.0 / (renderRate * bloomTau))
        var bloomEnv = 1.0
        val modeSteps = DoubleArray(MODE_RATIOS.size) { m -> exp(-1.0 / (renderRate * (decayTau / MODE_DAMPING[m]))) }
        val modeEnvs = DoubleArray(MODE_RATIOS.size) { 1.0 }
        val clickStep = exp(-1.0 / (renderRate * (0.0018 + (1.0 - p.malletHardness) * 0.0045)))
        var clickBaseEnv = 1.0
        val wireStep = exp(-1.0 / (renderRate * (decayTau * 0.58)))
        var wireEnv = 1.0

        val syahi = p.syahiHarmonic.coerceIn(0f, 1f).toDouble()
        val effectiveRatios = DoubleArray(MODE_RATIOS.size) { m ->
            when (m) {
                1 -> MODE_RATIOS[m] + (2.000 - MODE_RATIOS[m]) * syahi
                2, 3 -> MODE_RATIOS[m] + (3.000 - MODE_RATIOS[m]) * syahi
                else -> MODE_RATIOS[m]
            }
        }
        val baseModeFreqs = DoubleArray(MODE_RATIOS.size) { m -> p.fundamentalHz * effectiveRatios[m] }
        var clickPhase = 0.0
        val clickBaseFreq = p.fundamentalHz * 3.1
        var clickLp = 0.0
        val clickLpAlpha = 1.0 - exp(-2.0 * PI * 3200.0 / renderRate)

        for (n in 0 until renderLen) {
            if ((n and 1023) == 0) checked()
            val atk = if (n < attackSamples) 0.5 * (1.0 - cos(PI * n / attackSamples)) else 1.0

            // Tension pitch envelope (African bend or natural impact bloom)
            val pitchMult = africanPitch?.nextRatio() ?: (1.0 + p.tensionBloom * 0.42 * bloomEnv)
            bloomEnv *= bloomStep

            var membraneSum = 0.0
            for (m in MODE_RATIOS.indices) {
                if (modeEnvs[m] < 1e-8) continue
                val freq = baseModeFreqs[m] * pitchMult
                // Output-rate spectral transition, independent of internal oversampling.
                val nyqAtten = percussionBandGain(freq, SR)
                var ph = phases[m] + freq * invRenderRate
                if (ph >= 1.0) ph -= if (ph < 2.0) 1.0 else floor(ph)
                phases[m] = ph
                if (nyqAtten > 0.0) {
                    membraneSum += SynthAudioCommon.fastSinNorm(ph) * modeWeights[m] * modeEnvs[m] * nyqAtten
                }
                modeEnvs[m] *= modeSteps[m]
            }

            // Mallet impact transient tracking pitchMult with Nyquist guard (zero raw sample-0 spike)
            val clickEnv = clickBaseEnv
            clickBaseEnv *= clickStep
            val malletClick = if (clickEnv > 1e-4) {
                clickLp += clickLpAlpha * (rng.nextSigned() - clickLp)
                val clickFreq = clickBaseFreq * pitchMult
                val clickNyq = percussionBandGain(clickFreq, SR)
                val clickTone = if (clickNyq > 0.0) {
                    clickPhase += clickFreq * invRenderRate
                    if (clickPhase >= 1.0) clickPhase -= if (clickPhase < 2.0) 1.0 else floor(clickPhase)
                    SynthAudioCommon.fastSinNorm(clickPhase) * clickNyq
                } else 0.0
                (clickLp * 0.18 + clickTone * 0.65) * clickEnv * p.malletHardness * 0.52 * atk
            } else 0.0

            val shell = shellSvf.processBandPass(membraneSum) * p.shellResonance * 0.85

            val wireNoise = if (p.wireBuzz > 0.0f && wireEnv > 1e-5) {
                val src = rng.nextSigned() * wireEnv
                val cord = wireBpf.processBandPass(src) * 0.55 + wireHp.processHighPass(src) * 0.45
                val w = cord * p.wireBuzz * (0.22 + 0.78 * abs(membraneSum).coerceIn(0.0, 1.0))
                wireEnv *= wireStep
                w
            } else 0.0

            val raw = (membraneSum + shell) * atk + malletClick + wireNoise * atk
            val filtered = svf.process(raw)
            val frame = n ushr 1
            val rem = (totalSamples - 1 - frame).toDouble()
            val fadeOut = if (rem >= releaseSamples) 1.0 else 0.5 * (1.0 - cos(PI * (rem / releaseSamples).coerceIn(0.0, 1.0)))
            if (postChain.step(n, filtered * 0.68, fadeOut * p.level * velNorm)) {
                if (out.isNotEmpty()) out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
        checked()
        if (FloatRenderCapture.nativeOnly()) {
                FloatRenderCapture.finishNative(totalSamples)
                return ShortArray(0)
            }
            out[0] = 0
        out[out.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(out)
    }
}
