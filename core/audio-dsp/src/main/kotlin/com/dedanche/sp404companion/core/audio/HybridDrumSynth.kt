package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Layer 1 body synthesis mode for `[HYB]`. */
enum class HybridBodyMode {
    VA_SINE,
    VA_TRI,
    VA_SAW,
    MODAL_COMB
}

/** Layer 2 transient / attack synthesis mode for `[HYB]`. */
enum class HybridTransientMode {
    FM_2OP,
    HP_CLICK
}

/** Layer 3 noise / texture generator mode for `[HYB]`. */
enum class HybridNoiseMode(val tag: String) {
    WHITE("WHT"), PINK("PNK"), BROWN("BRN"), LFSR("LFS"),
    BLUE("BLU"), VIOLET("VIO"), METAL("MTL"), GRAIN("GRN")
}

/** Layer 3 resonant multimode filter type for `[HYB]`. */
enum class HybridFilterMode {
    LP,
    BP,
    HP
}

enum class HybridDrumGenre(val displayName: String, val shortLabel: String, val description: String) {
    BOOM_BAP_NY("NY Boom Bap", "Boom Bap", "Short kicks, dry wooden snares & tight hats"),
    SP1200_GRIME("SP-1200 Grime", "SP-1200", "Tight knocks, sharp attacks & gritty breaks"),
    DUSTY_LOFI("Dusty Lo-Fi", "Lo-Fi", "Warm pink/brown noise & soft tape drive"),
    JAZZ_HOP("Jazz Hop", "Jazz Hop", "Acoustic modal snares, brushed hats & gentle swing texture"),
    UK_GARAGE("UK Garage / 2-Step", "UKG", "Tight FM 2-op rims, round VA kicks & crisp BP hats"),
    JUNGLE_BREAK("Jungle / Breakbeat", "Jungle", "Snappy modal breaks, fast decays & subtle LFSR grit"),
    DUB_TECHNO("Dub Techno", "Dub Tech", "Deep VA sub body, dark resonant comb & filtered hiss"),
    INDUSTRIAL_EBM("Industrial / EBM", "Indust", "Metallic FM clang, comb pipes, LFSR grit & hard drive"),
    ELECTRO_DETROIT("Electro / Detroit", "Electro", "Punchy pitch-env VA kicks & sharp metallic FM hits"),
    IDM_GLITCH("IDM / Glitch", "IDM", "Extreme non-integer FM ratios, short combs & chip noise"),
    AMAPIANO_SHATTA("Amapiano / Shatta", "Ama/Sht", "Woody modal logs, tight VA kicks & dusty shakers"),
    TRAP_PHONK("Trap / Phonk", "Phonk", "Deep sub body, dry click snaps & gritty cowbell FM"),
    HOODTRAP_JERSEY("Hoodtrap / Jersey", "Hood/Jrs", "Clipped jersey kicks, ultra-dry jerk snares, woody rims & bright hats"),
    DRILL("UK / NY Drill", "Drill", "Focused sub kicks, high-cracked 269 Hz drill snares, counter-rims & razor hats"),
    NEO_SOUL("Neo-Soul / R&B", "Neo-Soul", "Soft low kicks, damped snares, warm rims and loose hats"),
    BIG_BEAT("Big Beat", "Big Beat", "Fuzzy break kicks, broad snares and splashing crash accents"),
    ANY("Random Hybrid", "Any", "Randomly pick any [HYB] genre");

    val label: String get() = displayName

    fun suggestedBpm(): Int = when (this) {
        BOOM_BAP_NY -> 92
        SP1200_GRIME -> 90
        DUSTY_LOFI -> 78
        JAZZ_HOP -> 84
        UK_GARAGE -> 134
        JUNGLE_BREAK -> 172
        DUB_TECHNO -> 122
        INDUSTRIAL_EBM -> 132
        ELECTRO_DETROIT -> 126
        IDM_GLITCH -> 142
        AMAPIANO_SHATTA -> 110
        TRAP_PHONK -> 136
        HOODTRAP_JERSEY -> 144
        DRILL -> 142
        NEO_SOUL -> 86
        BIG_BEAT -> 126
        ANY -> 92
    }
}

/**
 * Pure-JVM parameter patch for the `[HYB]` Hybrid 3-Layer Drum Voice:
 * - Layer 1 (Body): VA (`sine`/`tri`/`saw` + fast exponential pitch env) or compact 4-mode/comb modal bank.
 * - Layer 2 (Transient): short 2-operator FM pair (non-integer ratio, fast mod decay) or HP click impulse.
 * - Layer 3 (Noise/Texture): eight seeded textures through a resonant multimode SVF.
 * - Output color: SP-1200-style clock reduction (sub-protected on kicks), gentle 12-bit grit & soft tape drive.
 */
data class HybridDrumPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val baseHz: Float = 120f,
    val decayMs: Float = 180f,
    val toneHz: Float = 4000f,
    val bodyMode: HybridBodyMode = HybridBodyMode.VA_SINE,
    val bodyMix: Float = 0.85f,
    val pitchEnvSemis: Float = 24f,
    val pitchEnvMs: Float = 26f,
    val modalQ: Float = 26f,
    val combMix: Float = 0.28f,
    val transientMode: HybridTransientMode = HybridTransientMode.HP_CLICK,
    val attackMix: Float = 0.45f,
    val fmRatio: Float = 2.71f,
    val fmIndex: Float = 3.2f,
    val fmDecayMs: Float = 16f,
    val noiseMode: HybridNoiseMode = HybridNoiseMode.PINK,
    val filterMode: HybridFilterMode = HybridFilterMode.BP,
    val filterQ: Float = 1.1f,
    val noiseMix: Float = 0.35f,
    val noiseDecayRatio: Float = 1.15f,
    val microDelayMs: Float = 0f,
    val grit: Float = 0.22f,
    val sampleRateReductionHz: Float = 26040f,
    val level: Float = 0.88f,
    val seed: Int = 1993,
    val voicingId: Int = 0,
    val stroke: Int = 0,
    val density: Float = .5f,
    val roughness: Float = .5f,
    val familySeed: Int = 0
) {
    val strokes: List<String> get() = when (voice) {
        DrumVoice.CYMBAL -> listOf("BOW", "BELL", "EDGE", "CRASH")
        DrumVoice.CLOSED_HAT -> listOf("TIGHT", "LOOSE", "PEDAL")
        DrumVoice.OPEN_HAT -> listOf("OPEN", "HALF", "WIDE")
        DrumVoice.TOM -> listOf("FLOOR", "RACK", "DAMP", "LOG")
        DrumVoice.SNARE -> listOf("CENTER", "OFFSET", "EDGE")
        DrumVoice.KICK -> listOf("PUNCH", "SUB", "SHORT")
        DrumVoice.RIMSHOT -> listOf("WOOD", "STEEL", "STICK")
        DrumVoice.CLAP -> listOf("2 HANDS", "4 HANDS", "6 HANDS")
        DrumVoice.SHAKER -> listOf("FWD", "BACK")
        else -> emptyList()
    }

    fun validated(): HybridDrumPatch = copy(
        stroke = stroke.coerceIn(0, strokes.lastIndex.coerceAtLeast(0)),
        density = if (density.isFinite()) density.coerceIn(0f, 1f) else .5f,
        roughness = if (roughness.isFinite()) roughness.coerceIn(0f, 1f) else .5f,
        baseHz = if (baseHz.isFinite()) baseHz.coerceIn(28f, 14000f) else 120f,
        decayMs = if (decayMs.isFinite()) decayMs.coerceIn(20f, 2400f) else 180f,
        toneHz = if (toneHz.isFinite()) toneHz.coerceIn(120f, 19000f) else 4000f,
        bodyMix = if (bodyMix.isFinite()) bodyMix.coerceIn(0f, 1f) else 0.8f,
        pitchEnvSemis = if (pitchEnvSemis.isFinite()) pitchEnvSemis.coerceIn(0f, 48f) else 0f,
        pitchEnvMs = if (pitchEnvMs.isFinite()) pitchEnvMs.coerceIn(2f, 180f) else 24f,
        modalQ = if (modalQ.isFinite()) modalQ.coerceIn(4f, 120f) else 26f,
        combMix = if (combMix.isFinite()) combMix.coerceIn(0f, 1f) else 0.25f,
        attackMix = if (attackMix.isFinite()) attackMix.coerceIn(0f, 1f) else 0.45f,
        fmRatio = if (fmRatio.isFinite()) fmRatio.coerceIn(0.5f, 9.5f) else 2.71f,
        fmIndex = if (fmIndex.isFinite()) fmIndex.coerceIn(0f, 10f) else 3f,
        fmDecayMs = if (fmDecayMs.isFinite()) fmDecayMs.coerceIn(2f, 120f) else 16f,
        filterQ = if (filterQ.isFinite()) filterQ.coerceIn(0.5f, 6.5f) else 1.1f,
        noiseMix = if (noiseMix.isFinite()) noiseMix.coerceIn(0f, 1f) else 0.35f,
        noiseDecayRatio = if (noiseDecayRatio.isFinite()) noiseDecayRatio.coerceIn(0.15f, 2.5f) else 1.0f,
        microDelayMs = if (microDelayMs.isFinite()) microDelayMs.coerceIn(0f, 18f) else 0f,
        grit = if (grit.isFinite()) grit.coerceIn(0f, 1f) else 0.22f,
        sampleRateReductionHz = if (sampleRateReductionHz.isFinite()) sampleRateReductionHz.coerceIn(10000f, 48000f) else 26040f,
        level = if (level.isFinite()) level.coerceIn(0f, 1f) else 0.88f
    )
}

object HybridDrumSynth {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI
    private val SEED_MIX: Long = 0x9E3779B97F4A7C15uL.toLong()

    fun resolveGenre(genre: HybridDrumGenre, random: Random = Random.Default): HybridDrumGenre =
        if (genre != HybridDrumGenre.ANY) genre
        else CuratedGenreSets.hybrid.random(random)


    fun render(patch: HybridDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val floats = renderFloat(patch, velocity, checkCancelled)
        return OfflineFloatAdmission.shorts(floats.size) { i ->
            (floats[i].coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    fun renderFloat(rawPatch: HybridDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): FloatArray {
        checkCancelled()
        val expressive = SynthesisRenderProfile.current.expressive
        val validated = rawPatch.validated()
        val patch = if (expressive) validated.performance(velocity) else validated
        if (velocity <= 0 || patch.level <= 0f) return OfflineFloatAdmission.floats(32)
        val style = HybridVoicing.entries.firstOrNull { it.id == patch.voicingId }
        val sr = SAMPLE_RATE
        val vel = (velocity.coerceIn(1, 127) / 127.0).pow(0.85)
        val decaySec = patch.decayMs / 1000.0
        val noiseDecaySec = (decaySec * patch.noiseDecayRatio).coerceIn(0.012, 2.2)
        val clapMs = if (style == HybridVoicing.BOOM && patch.voice == DrumVoice.CLAP)
            6.0 + patch.microDelayMs * 1.65 else style?.clapMs ?: 9.5
        val clapLead = if (style != null && patch.voice == DrumVoice.CLAP) clapMs * .003 else 0.0
        val maxTailSec = maxOf(decaySec * 4.6, noiseDecaySec * 4.6 + clapLead) +
            (patch.microDelayMs / 1000.0) + 0.025
        val frameCount = (maxTailSec * sr).roundToInt().coerceIn(sr / 25, sr * 3)
        val out = OfflineFloatAdmission.floats(frameCount)
        if (style != null && (patch.level == 0f ||
                (patch.bodyMix == 0f && patch.attackMix == 0f && patch.noiseMix == 0f))) return out

        val oversample = if (!OfflineRenderRate.isInteractivePreview && patch.grit > 0.6f) 4 else 2
        val renderRate = sr * oversample
        val dt = 1.0 / renderRate
        val surface = if (expressive || patch.noiseMode in HybridNoiseMode.BLUE..HybridNoiseMode.GRAIN)
            SurfaceNoise(patch, renderRate, decaySec) else null
        val rateRatio = renderRate / 48000.0
        val noiseRateComp = kotlin.math.sqrt(renderRate / 96000.0)

        val baseHz = patch.baseHz.toDouble()
        val toneHz = patch.toneHz.coerceAtMost(sr * 0.44f).toDouble()
        val bodyMix = patch.bodyMix.toDouble()
        val attackMix = patch.attackMix.toDouble() * (0.45 + 0.55 * vel)
        val noiseMix = patch.noiseMix.toDouble() * (0.45 + 0.55 * vel)
        val grit = patch.grit.toDouble()
        val pitchEnvSemis = patch.pitchEnvSemis.toDouble()
        val pitchEnvTau = patch.pitchEnvMs / 1000.0
        val fmRatio = patch.fmRatio.toDouble()
        val fmIndexMax = patch.fmIndex.toDouble()
        val fmTau = patch.fmDecayMs / 1000.0
        val delaySamples = ((patch.microDelayMs / 1000.0) * renderRate).roundToInt()
        val isClap = patch.voice == DrumVoice.CLAP
        val isKick = patch.voice == DrumVoice.KICK
        val isSnare = patch.voice == DrumVoice.SNARE
        val tom = style != null && patch.voice == DrumVoice.TOM
        val heads = if (expressive && tom && patch.stroke != 3 && patch.bodyMode == HybridBodyMode.MODAL_COMB)
            TomHeads(patch, renderRate) else null
        val hatPair = expressive && (patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CLOSED_HAT)
        val pedal = hatPair && patch.voice == DrumVoice.CLOSED_HAT && patch.stroke == 2
        val crash = expressive && patch.voice == DrumVoice.CYMBAL && patch.stroke == 3
        val bellGain = if (!expressive) .42 else when (patch.stroke) {
            1 -> .56
            2 -> .19
            3 -> .08
            else -> .34
        }
        val wood = style == HybridVoicing.BOOM && isSnare
        val woodRim = patch.voice == DrumVoice.RIMSHOT && (if (expressive) patch.stroke == 0 else style == HybridVoicing.BOOM)
        val snareSkin = style != null && isSnare
        val skin = tom || snareSkin || woodRim
        val isCowbell = patch.voice == DrumVoice.COWBELL
        val isHatOrCym = patch.voice in setOf(DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL, DrumVoice.SHAKER)

        val seed = patch.seed.toLong()
        val rng = FastAudioRng(seed * SEED_MIX + 17L)
        val dynamic = SynthesisRenderProfile.current.dynamicExcitation
        val textureSource = ExcitationNoise.forRender(seed xor 0x485942L, renderRate)
        val bodySource = if (patch.bodyMode == HybridBodyMode.MODAL_COMB)
            ExcitationNoise.forRender(seed xor 0x424F4459L, renderRate) else null
        val stickSource = if (patch.transientMode == HybridTransientMode.HP_CLICK)
            ExcitationNoise.forRender(seed xor 0x544950L, renderRate) else null
        val handSource = if (isClap) ExcitationNoise.forRender(seed xor 0x48414E44L, renderRate) else null
        val contact = ContactNoise.forVoice(patch.voice, renderRate, baseHz, decaySec)
        val ride = if (dynamic && patch.voice == DrumVoice.CYMBAL && attackMix > .001)
            RideBell(patch.seed, renderRate, baseHz, decaySec) else null
        var lfsr = (patch.seed xor 0x5A3D).let { if (it == 0) 0xACE1 else it }
        if (style != null || dynamic) lfsr = (lfsr and 0x7fff).coerceAtLeast(1)
        // Rate-invariant LFSR clock accumulator (4.5 kHz .. 18 kHz driven by toneHz)
        val lfsrClockStep = ((4500.0 + toneHz * 0.72).coerceIn(4500.0, 18000.0) / renderRate).coerceIn(0.01, 1.0)
        var lfsrPhase = 1.0
        var lfsrHeld = 0.72

        // Rate-invariant Pink (3-pole) & Brown noise filters
        val pkPole0 = poleAtRenderRate(0.997, rateRatio)
        val pkPole1 = poleAtRenderRate(0.985, rateRatio)
        val pkPole2 = poleAtRenderRate(0.950, rateRatio)
        val pkGain0 = (1.0 - pkPole0) * 9.67
        val pkGain1 = (1.0 - pkPole1) * 2.13
        val pkGain2 = (1.0 - pkPole2) * 0.96
        val brownAlpha = 1.0 - exp(-TWO_PI * 260.0 / renderRate)
        var pk0 = 0.0; var pk1 = 0.0; var pk2 = 0.0
        var brown = 0.0

        // Layer 1 state: VA phase + auxiliary harmonic/cowbell phase + lazy 4-mode bank + damped comb
        var vaPhase = 0.0
        var auxPhase = 0.0
        val isModalBody = patch.bodyMode == HybridBodyMode.MODAL_COMB
        val modeRatios = when {
            style == HybridVoicing.AMA && patch.voice == DrumVoice.TOM -> doubleArrayOf(1.0, 1.99, 2.98, 4.12)
            style == HybridVoicing.EBM -> doubleArrayOf(1.0, 1.31, 2.71, 4.33)
            style == HybridVoicing.DUB -> doubleArrayOf(1.0, 1.5, 2.0, 3.0)
            style == HybridVoicing.JAZZ && isSnare -> doubleArrayOf(1.0, 1.61, 2.27, 2.65)
            else -> when (patch.voice) {
                DrumVoice.SNARE, DrumVoice.RIMSHOT -> doubleArrayOf(1.0, 1.59, 2.14, 2.89)
                DrumVoice.COWBELL, DrumVoice.CYMBAL, DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> doubleArrayOf(1.0, 1.47, 2.09, 3.17)
                else -> doubleArrayOf(1.0, 1.41, 1.98, 2.71)
            }
        }
        val modeBaseQ = patch.modalQ.toDouble()
        val modeFilters: Array<BiquadBandPass>? = if (isModalBody) {
            Array(4) { m ->
                val mf = (baseHz * modeRatios[m]).coerceIn(40.0, renderRate * 0.42)
                BiquadBandPass(mf, modeBaseQ / (1.0 + m * 0.35), renderRate)
            }
        } else null
        val combLen = if (isModalBody) {
            (renderRate / baseHz.coerceIn(60.0, 2400.0)).roundToInt().coerceIn(8, (renderRate / 60.0).roundToInt().coerceAtLeast(4096))
        } else 0
        val combBuf: DoubleArray? = if (isModalBody) DoubleArray(combLen) else null
        var combIdx = 0
        var combDampLp = 0.0
        val combDampAlpha = 1.0 - exp(-TWO_PI * (toneHz * 0.9).coerceIn(800.0, 14000.0) / renderRate)
        val combFb = (0.35 + patch.combMix * 0.48).coerceIn(0.2, 0.88)
        val effectiveCombMix = if (patch.voice in setOf(DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL, DrumVoice.SHAKER)) {
            patch.combMix.toDouble() * 0.12
        } else patch.combMix.toDouble()
        val strikeTicks = maxOf(8, (0.0012 * renderRate).roundToInt())

        // Layer 2 state: 2-op FM pair + rate-invariant HP click filter
        var fmModPhase = 0.0
        var fmCarPhase = 0.0
        var clickHpPrev = 0.0
        var clickHpOut = 0.0
        val clickHz = (2400.0 + toneHz * 0.22).coerceIn(2200.0, 9500.0)
        val clickHpAlpha = exp(-TWO_PI * (1600.0 + toneHz * 0.16).coerceAtMost(8500.0) / renderRate)

        // Tonal bus LPF for Layer 1 body (keeps Layer 2 attack crisp on kicks/snares while TONE sculpts body & filter)
        val tonalCutoff = (toneHz * if (isKick) 0.95 else 1.25).coerceIn(140.0, renderRate * 0.44)
        val tonalAlpha = 1.0 - exp(-TWO_PI * tonalCutoff / renderRate)
        var tonalLp = 0.0

        // Layer 3 state: resonant multimode SVF (LP/BP/HP)
        val noiseSvf = ResonantSvf(toneHz, patch.filterQ.toDouble(), renderRate)
        val tension = if (expressive && snareSkin) ((patch.modalQ - 8.0) / 32.0).coerceIn(0.0, 1.0) else .5
        val wires = if (snareSkin && noiseMix > 0.0) HybridSnareWires(toneHz, renderRate, vel, tension) else null

        // Envelopes
        val effectiveBodyDecaySec = when {
            wood -> decaySec * 1.28
            isSnare && style != null -> decaySec * .62
            isSnare -> (decaySec * .58).coerceAtLeast(.025)
            else -> decaySec
        }
        // Keep the impact intact, then damp the low end faster after the first time constant.
        val knee = when {
            wood -> (decaySec * 1.45 * renderRate).roundToInt()
            style != null && (isKick || tom) -> (decaySec * renderRate).roundToInt()
            else -> Int.MAX_VALUE
        }
        val damping = when {
            wood -> 4.2
            isKick -> 1.95
            else -> 1.52
        }
        val releaseStep = exp(-dt * damping / effectiveBodyDecaySec)
        val bodyStep = exp(-dt / effectiveBodyDecaySec)
        val pitchStep = exp(-dt / pitchEnvTau)
        val fmStep = exp(-dt / fmTau)
        val clickStep = exp(-dt / when {
            skin -> .0028
            isKick && style != null -> .0036
            isKick -> .0065
            else -> .005
        })
        // Continuous phase follows the tension drop. Higher skin modes die away first.
        var skinPhase = 0.0
        val skinRatio = when {
            expressive && snareSkin && patch.stroke == 2 -> 2.03
            expressive && snareSkin && patch.stroke == 1 -> 1.64
            wood -> 1.71
            woodRim -> 2.37
            snareSkin && style == HybridVoicing.AMA -> 1.83
            snareSkin && style == HybridVoicing.DETROIT -> 1.98
            snareSkin && style == HybridVoicing.GRIME -> 1.67
            style == HybridVoicing.JAZZ -> 1.595
            style == HybridVoicing.DUB -> 1.49
            style == HybridVoicing.EBM || style == HybridVoicing.IDM -> 1.81
            else -> 1.56
        }
        // Harder strikes excite higher membrane modes, while the fundamental sets the note.
        val edgeMix = when {
            expressive && snareSkin && patch.stroke > 0 -> 1.12 + .29 * patch.stroke
            wood -> .94
            style == HybridVoicing.DUB || style == HybridVoicing.DUST -> .49
            style == HybridVoicing.AMA -> .66
            else -> .76 + .58 * vel
        }
        val shellDepth = if (expressive && snareSkin) .91 + .40 * patch.combMix else 1.0
        val shellGain = (if (wood) .51 else .39) * shellDepth
        val skinNoise = if (tom) ResonantSvf((baseHz * 8.0).coerceIn(480.0, 3400.0), 1.4, renderRate) else null
        val stickHz = (baseHz * when {
            wood -> 5.3
            woodRim -> 3.1
            snareSkin -> 6.35
            else -> 7.8
        }).coerceIn(650.0, 2100.0)
        val headGain = when {
            wood -> .37
            woodRim -> .23
            snareSkin -> .45
            else -> .67
        }
        val noiseStep = exp(-dt / noiseDecaySec)
        val wireRelease = if (wood) exp(-dt * 3.2 / noiseDecaySec) else noiseStep
        val impulseStep = exp(-dt / 0.0028)
        val bodyAttackTicks = maxOf(1, ((if (isKick) 0.00035 else 0.0008) * renderRate).roundToInt())
        val clapSpacingTicks = (clapMs * .001 * renderRate).roundToInt().coerceAtLeast(1)
        val clapCount = if (expressive && isClap) patch.stroke + 1 else 3
        val clapTailStartTick = clapCount * clapSpacingTicks

        var bodyEnv = 1.0
        var pitchEnv = 1.0
        var fmEnv = 1.0
        var clickEnv = 1.0
        var noiseEnv = 1.0
        var impulseEnv = 1.0

        // Smooth sub-protected clock reduction blend below 25.5 kHz
        val minClock = patch.sampleRateReductionHz.toDouble()
        val effClockHz = when (style) {
            HybridVoicing.IDM -> minClock
            else -> if (grit > 0.08) 48000.0 - grit * (48000.0 - minClock) else 48000.0
        }
        val clockWet = when (style) {
            HybridVoicing.GRIME, HybridVoicing.DUST -> 0.0
            HybridVoicing.IDM -> (grit * 1.25).coerceIn(0.0, .92)
            else -> ((25500.0 - effClockHz) / 4000.0).coerceIn(0.0, 1.0) * ((grit - 0.10) / 0.25).coerceIn(0.0, 1.0)
        }
        val clockStep = (effClockHz / renderRate).coerceIn(0.04, 1.0)
        var clockPhase = 1.0
        var heldUpper = 0.0
        val subSplitAlpha = 1.0 - exp(-TWO_PI * 95.0 / renderRate)
        var subSplitLp = 0.0
        val hardBlend = ((grit - 0.60) / 0.40).coerceIn(0.0, 1.0)
        val toneBypass = ((toneHz - 15000.0) / 3000.0).coerceIn(0.0, 1.0)
        val attackToneScale = .45 + .55 * (toneHz / 8000.0).coerceIn(0.0, 1.0)

        val postChain = PostChainProcessor(
            drive = grit * 0.72,
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            // HYB grit controls saturation independently of the SP-1200 output chain.
            vintageMode = VintageMode.CLEAN_16BIT,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = sr,
            oversample = oversample,
            subProtect = isKick && grit > 0.05,
            subCutoffHz = 68.0,
            dcCutoffHz = 6.0,
            applyVintageQuantize = false
        ).apply {
            outputHeadroom = 0.90
        }

        val character = style?.let { HybridColor(it, renderRate, grit, patch.seed) }
        val bellRatio = style?.bellRatio ?: 1.48
        val boomCymbal = style == HybridVoicing.BOOM && patch.voice == DrumVoice.CYMBAL
        val metalMix = if (boomCymbal) .48 + patch.combMix * .51
            else (style?.metal ?: 0.0) * (if (patch.voice == DrumVoice.CYMBAL) 1.0 else .52)
        val metalModes = if (style != null && noiseMix > 0.0 && isHatOrCym && patch.voice != DrumVoice.SHAKER) {
            // Fixed, inharmonic partials excited by the noise layer. Each has independent damping.
            val ratios = doubleArrayOf(.42, .61, .83, 1.07, 1.39, 1.72)
            val tuning = Random((if (hatPair) patch.familySeed else patch.seed) xor 0x484154)
            val center = (if (hatPair) baseHz * 1.18 else baseHz * .65 + toneHz * .35).coerceIn(1800.0, 9600.0)
            Array(ratios.size) { i ->
                val detune = 1.0 + (tuning.nextDouble() - .5) * .09
                val q = (if (boomCymbal) 55.0 + 3.0 * modeBaseQ else 32.0 + 108.0 * style.metal) / (1.0 + .14 * i)
                BiquadBandPass(center * ratios[i] * detune, q, renderRate)
            }
        } else null
        val brush = style == HybridVoicing.JAZZ && (isHatOrCym || isSnare)
        // Let the open plates wash in behind the stick. Keep the attack layer immediate.
        val openWash = crash || boomCymbal || ((expressive || style == HybridVoicing.BOOM) && patch.voice == DrumVoice.OPEN_HAT)
        val washStep = 1.0 - exp(-dt / when {
            crash -> .017
            hatPair -> if (patch.stroke == 1) .005 else .014
            else -> .026
        })
        var wash = if (crash) .24 else if (hatPair) .68 else .53
        val pedalContact = (renderRate * .006).roundToInt()
        var bounce = 0.0
        val bounceStep = exp(-dt / .003)
        val crashStep = exp(-dt / .006)
        var crashImpact = if (crash) 1.0 else 0.0
        val brushStep = 1.0 - exp(-dt / .009)
        var brushEnv = 0.0
        val delayedClap = if (style != null && isClap) delaySamples / 2 else 0
        val clapGain = if (style != null && isClap) {
            val hand = Random(patch.seed xor 0x434C50)
            doubleArrayOf(.86, .48 + hand.nextDouble() * .23, .79 + hand.nextDouble() * .21)
        } else null
        // A second, independently filtered hand follows the main clap by a few ms.
        val handFilter = if (style != null && isClap) {
            ResonantSvf((toneHz * .63).coerceIn(300.0, 9000.0), .87, renderRate)
        } else null
        val spread = if (expressive) .24 + .42 * patch.roughness else .48
        val handDelay = delayedClap + (clapSpacingTicks * spread).roundToInt()
        val handStep = exp(-dt / if (expressive) .007 + .007 * patch.density else .013)
        var handEnv = 0.0
        val gainScale = patch.level.toDouble() * vel
        val totalTicks = frameCount * oversample
        var outFrame = 0

        for (tick in 0 until totalTicks) {
            if ((tick and 1023) == 0) checkCancelled()

            // === Noise source (rate-invariant white / pink / brown / LFSR) ===
            val whiteFilt = textureSource?.next() ?: (rng.nextSignedDouble() * noiseRateComp)
            val rawTexture = when (patch.noiseMode) {
                HybridNoiseMode.WHITE -> whiteFilt
                HybridNoiseMode.PINK -> {
                    pk0 = pkPole0 * pk0 + whiteFilt * pkGain0
                    pk1 = pkPole1 * pk1 + whiteFilt * pkGain1
                    pk2 = pkPole2 * pk2 + whiteFilt * pkGain2
                    (pk0 + pk1 + pk2 + whiteFilt * 0.05) * 1.45
                }
                HybridNoiseMode.BROWN -> {
                    brown += brownAlpha * (whiteFilt - brown)
                    brown * 4.0
                }
                HybridNoiseMode.BLUE, HybridNoiseMode.VIOLET, HybridNoiseMode.METAL,
                HybridNoiseMode.GRAIN -> checkNotNull(surface).color(patch.noiseMode, whiteFilt, tick)
                HybridNoiseMode.LFSR -> {
                    lfsrPhase += lfsrClockStep
                    if (lfsrPhase >= 1.0) {
                        lfsrPhase -= floor(lfsrPhase)
                        val bit = ((lfsr shr 0) xor (lfsr shr 1)) and 1
                        lfsr = (lfsr ushr 1) or (bit shl 14)
                        lfsrHeld = if ((lfsr and 1) != 0) 0.72 else -0.72
                    }
                    lfsrHeld
                }
            }

            val moving = surface?.move(rawTexture, tick) ?: rawTexture
            val noiseSample = contact?.process(moving) ?: moving

            // === Layer 1 — Body (VA or compact 4-mode/comb bank) ===
            // Dust's tape flutter advances in HybridColor.process on every tick.
            val centerHz = baseHz * (character?.pitchScale ?: 1.0)
            // Once the pitch multiplier rounds to unity, skip pow for the remaining tail.
            val bend = pitchEnvSemis * pitchEnv / 12.0
            val curHz = (if (bend < 1e-16) centerHz else centerHz * 2.0.pow(bend)).coerceIn(22.0, renderRate * .42)
            val atkRamp = if (tick < bodyAttackTicks) tick.toDouble() / bodyAttackTicks else 1.0
            val layer1 = when (patch.bodyMode) {
                HybridBodyMode.VA_SINE -> {
                    vaPhase += TWO_PI * curHz * dt
                    if (vaPhase > TWO_PI) vaPhase -= TWO_PI
                    sin(vaPhase) * bodyEnv * atkRamp
                }
                HybridBodyMode.VA_TRI -> {
                    vaPhase += curHz * dt
                    if (vaPhase >= 1.0) vaPhase -= floor(vaPhase)
                    (4.0 * abs(vaPhase - 0.5) - 1.0) * bodyEnv * atkRamp
                }
                HybridBodyMode.VA_SAW -> {
                    val dtNorm = (curHz * dt).coerceAtMost(0.45)
                    vaPhase += dtNorm
                    if (vaPhase >= 1.0) vaPhase -= floor(vaPhase)
                    (((2.0 * vaPhase - 1.0) - polyBlep(vaPhase, dtNorm)) * 0.76) * bodyEnv * atkRamp
                }
                HybridBodyMode.MODAL_COMB -> {
                    val strikePulse = if (tick < strikeTicks) sin(TWO_PI * tick.toDouble() / strikeTicks) else 0.0
                    val excite = ((bodySource?.next() ?: whiteFilt) * 0.55 + strikePulse * 0.75) * impulseEnv
                    val filters = modeFilters
                    var sum = 0.0
                    if (filters != null) {
                        for (m in 0..3) {
                            sum += filters[m].process(excite) * (1.0 / (1.0 + m * 0.55))
                        }
                    }
                    val buf = combBuf
                    val combOut = if (buf != null) {
                        val cOut = buf[combIdx]
                        combDampLp += combDampAlpha * (cOut - combDampLp)
                        buf[combIdx] = (excite * 0.42 + combDampLp * combFb).coerceIn(-2.5, 2.5)
                        combIdx = (combIdx + 1) % combLen
                        cOut
                    } else 0.0
                    // Sustained tonal core so modal drums/cowbells keep full body after initial strike
                    val coreTone = if (isCowbell) {
                        vaPhase += TWO_PI * curHz * dt
                        auxPhase += TWO_PI * (curHz * bellRatio).coerceAtMost(renderRate * 0.44) * dt
                        if (vaPhase >= TWO_PI) vaPhase -= TWO_PI * floor(vaPhase / TWO_PI)
                        if (auxPhase >= TWO_PI) auxPhase -= TWO_PI * floor(auxPhase / TWO_PI)
                        FastDspMath.fastTanh((sin(vaPhase) + sin(auxPhase) * 0.85) * 1.9) * 0.52
                    } else if (skin) {
                        skinPhase += TWO_PI * curHz * dt
                        val head = (heads?.step(TWO_PI * curHz * dt) ?: sin(skinPhase)) * headGain
                        val shell = sin(skinPhase * skinRatio) * shellGain
                        val edge = sin(skinPhase * 2.14) * .23 + sin(skinPhase * 2.65) * .15
                        head + bodyEnv * (shell + bodyEnv * edge * edgeMix)
                    } else if (!isHatOrCym && !isClap) {
                        vaPhase += TWO_PI * curHz * dt
                        if (vaPhase >= TWO_PI) vaPhase -= TWO_PI * floor(vaPhase / TWO_PI)
                        sin(vaPhase) * 0.40
                    } else 0.0
                    val modalRaw = sum * 0.72 + combOut * effectiveCombMix * 0.48 + coreTone
                    FastDspMath.fastTanh(modalRaw * 0.95) * bodyEnv * atkRamp
                }
            } * bodyMix

            // === Layer 2 — Transient / Attack (FM 2-op or rate-invariant HP click, micro-delayed) ===
            val layer2 = if (tick >= delaySamples && attackMix > 0.001) {
                when (patch.transientMode) {
                    HybridTransientMode.FM_2OP -> {
                        val carHz = curHz.coerceAtMost(renderRate * 0.44)
                        val modHz = (curHz * fmRatio).coerceAtMost(renderRate * 0.44)
                        fmModPhase += TWO_PI * modHz * dt
                        fmCarPhase += TWO_PI * carHz * dt
                        if (fmModPhase >= TWO_PI) fmModPhase -= TWO_PI * floor(fmModPhase / TWO_PI)
                        if (fmCarPhase >= TWO_PI) fmCarPhase -= TWO_PI * floor(fmCarPhase / TWO_PI)
                        val modSig = sin(fmModPhase) * fmIndexMax * fmEnv
                        sin(fmCarPhase + modSig) * fmEnv * attackMix * 0.78
                    }
                    HybridTransientMode.HP_CLICK -> {
                        val clickT = (tick - delaySamples) * dt
                        val stickWhite = stickSource?.next() ?: whiteFilt
                        val rawClick = if (skin) {
                            val phase = TWO_PI * stickHz * clickT
                            val stick = sin(phase) + .57 * sin(phase * 1.87) + .34 * sin(phase * 2.64)
                            if (dynamic && tom) (.72 * stickWhite + stick * .54) * clickEnv
                            else (.47 * stickWhite + stick * .76) * clickEnv
                        } else (stickWhite * .65 + .60 * sin(TWO_PI * clickHz * clickT)) * clickEnv
                        clickHpOut = clickHpAlpha * (clickHpOut + rawClick - clickHpPrev)
                        clickHpPrev = rawClick
                        val strike = if (skin) .64 * rawClick + .36 * clickHpOut else clickHpOut
                        strike * attackMix * (if (isKick) 1.35 else 1.10)
                    }
                }
            } else 0.0

            // Apply smooth tonal LPF to Layer 1 body (keeps Layer 2 attack crisp on kicks while TONE shapes attack balance)
            tonalLp += tonalAlpha * (layer1 - tonalLp)
            val shapedBody = tonalLp * (1.0 - toneBypass) + layer1 * toneBypass
            val attack = if (ride != null && tick >= delaySamples)
                .76 * layer2 + ride.next() * attackMix * bellGain else layer2
            val shapedTonal = shapedBody + attack * attackToneScale

            // === Layer 3 — Noise / Texture through ResonantSvf (LP / BP / HP) ===
            val clapBurstEnv = if (isClap) {
                val clapTick = (tick - delayedClap).coerceAtLeast(0)
                val burstIdx = clapTick / clapSpacingTicks
                if (burstIdx < clapCount) {
                    val localT = (clapTick % clapSpacingTicks).toDouble() / renderRate
                    exp(-localT / 0.0085) * (clapGain?.get(burstIdx) ?: 0.92)
                } else {
                    noiseEnv * 0.85
                }
            } else {
                noiseEnv
            }
            val filteredNoise = when (patch.filterMode) {
                HybridFilterMode.LP -> noiseSvf.process(noiseSample)
                HybridFilterMode.BP -> noiseSvf.processBandPass(noiseSample)
                HybridFilterMode.HP -> noiseSvf.processHighPass(noiseSample)
            }
            val texture = if (wires != null && tick >= delaySamples / 2) {
                wires.process(noiseSample, filteredNoise)
            } else if (skinNoise != null) {
                // Short broadband skin slap below the brighter stick impact.
                if (dynamic) .69 * filteredNoise + 1.21 * skinNoise.processBandPass(noiseSample)
                else .72 * filteredNoise + .87 * skinNoise.processBandPass(noiseSample)
            } else if (metalModes == null) filteredNoise else {
                var ringing = 0.0
                val strike = filteredNoise + whiteFilt * impulseEnv * .42
                for (mode in metalModes) ringing += mode.process(strike)
                filteredNoise * (1.0 - metalMix) + ringing * (.95 * metalMix)
            }
            if (brush) brushEnv += brushStep * (1.0 - brushEnv)
            if (openWash) wash += washStep * (1.0 - wash)
            if (pedal && tick == pedalContact) bounce = .55
            bounce *= bounceStep
            crashImpact *= crashStep
            val noiseGain = when {
                crash -> wash + crashImpact * .93
                pedal -> .91 + bounce
                brush -> .18 + .82 * brushEnv
                openWash -> wash
                else -> 1.0
            }
            val secondHand = if (handFilter != null && tick >= handDelay) {
                val localTick = tick - handDelay
                if (localTick < clapTailStartTick && localTick % clapSpacingTicks == 0) handEnv = .64
                handEnv *= handStep
                handFilter.processBandPass(handSource?.next() ?: whiteFilt) * handEnv
            } else 0.0
            val layer3 = if (tick >= delaySamples / 2)
                (texture * clapBurstEnv * noiseGain + secondHand) * noiseMix else 0.0

            val summed = (shapedTonal + layer3) * gainScale

            // Smooth sub-protected extra clock drop below 25.5 kHz
            val clocked = if (clockWet > 0.001) {
                val cleanSub: Double
                val upper: Double
                if (isKick) {
                    subSplitLp += subSplitAlpha * (summed - subSplitLp)
                    cleanSub = subSplitLp
                    upper = summed - cleanSub
                } else {
                    cleanSub = 0.0
                    upper = summed
                }
                clockPhase += clockStep
                if (clockPhase >= 1.0) {
                    clockPhase -= floor(clockPhase)
                    heldUpper = upper
                }
                cleanSub + upper * (1.0 - clockWet) + heldUpper * clockWet
            } else summed

            val postIn = if (hardBlend > 0.001) {
                val hardShaped = (clocked * (1.0 + hardBlend * 1.4)).coerceIn(-1.1, 1.1)
                clocked * (1.0 - hardBlend * 0.35) + hardShaped * (hardBlend * 0.35)
            } else clocked

            val colored = character?.process(postIn) ?: postIn
            if (postChain.step(tick, colored, 1.0)) {
                if (outFrame < out.size) {
                    out[outFrame++] = postChain.outputSample.toFloat().coerceIn(-1f, 1f)
                }
            }

            // Advance envelopes
            bodyEnv *= if (tick >= knee) releaseStep else bodyStep
            pitchEnv *= pitchStep
            impulseEnv *= impulseStep
            if (tick >= delaySamples) {
                fmEnv *= fmStep
                clickEnv *= clickStep
            }
            if (if (isClap) tick >= clapTailStartTick + delayedClap else tick >= delaySamples / 2) {
                noiseEnv *= if (tick >= knee) wireRelease else noiseStep
            }
        }
        // Smooth half-cosine fade-out at end of sample to prevent clicks (including capped long tails)
        if (out.isNotEmpty()) {
            val fadeLen = minOf(out.size, maxOf((sr * 0.024).roundToInt(), 64))
            val fadeStart = out.size - fadeLen
            val fade = if (sr == OfflineRenderRate.STANDARD) standardFade else highFade
            for (i in 0 until fadeLen) out[fadeStart + i] *= fade[i]
            out[out.lastIndex] = 0f
        }
        checkCancelled()
        if (out.isNotEmpty()) {
            val onsetFrames = minOf(out.size / 2, (sr * 0.00025).roundToInt().coerceAtLeast(1))
            for (i in 0 until onsetFrames) {
                val w = 0.5f * (1f - cos(PI * i / onsetFrames.toDouble()).toFloat())
                out[i] *= w
            }
            out[0] = 0f
        }
        return out
    }

    private fun polyBlep(t: Double, dt: Double): Double = when {
        dt <= 0.0 -> 0.0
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

    /** Minimal zero-alloc biquad band-pass for Layer 1 compact 4-mode resonator bank with energy compensation. */
    private class BiquadBandPass(freqHz: Double, q: Double, sampleRate: Int) {
        private val b0: Double
        private val b2: Double
        private val a1: Double
        private val a2: Double
        private val gainComp: Double
        private var z1 = 0.0
        private var z2 = 0.0

        init {
            val safeQ = q.coerceIn(0.5, 250.0)
            val w0 = TWO_PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
            val alpha = sin(w0) / (2.0 * safeQ)
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha
            b0 = alpha / a0
            b2 = -alpha / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
            val w0Ref = TWO_PI * freqHz.coerceIn(20.0, 96000.0 * 0.45) / 96000.0
            gainComp = (0.09 / kotlin.math.sqrt((w0Ref / safeQ).coerceAtLeast(1e-5))).coerceIn(0.5, 10.0)
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = -a1 * y + z2
            z2 = b2 * x - a2 * y
            if (!y.isFinite()) {
                z1 = 0.0; z2 = 0.0; return 0.0
            }
            return (y * gainComp).coerceIn(-4.0, 4.0)
        }
    }

    private fun noteHz(midiNote: Int): Float = (440.0 * 2.0.pow((midiNote - 69) / 12.0)).toFloat()

    private fun tailWindow(rate: Int): FloatArray {
        val n = (rate * .024).roundToInt()
        return FloatArray(n) { (.5 * (1.0 + cos(PI * it / n))).toFloat() }
    }
    private val standardFade by lazy { tailWindow(OfflineRenderRate.STANDARD) }
    private val highFade by lazy { tailWindow(OfflineRenderRate.HIGH) }

    /** Generates a cohesive 16-pad kit tailored to [HybridDrumGenre]. */
    fun generateRandomHybridKit(
        genre: HybridDrumGenre,
        rootNote: Int,
        scale: MusicalScale,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = generateAtTempo(genre, rootNote, scale, random, activePadIndices, null, checkCancelled = checkCancelled)

    fun generateAtTempo(
        genre: HybridDrumGenre,
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        activePadIndices: Set<Int>,
        tempo: Int?,
        varyStrikes: Boolean = true,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val target = resolveGenre(genre, random)
        val style = HybridVoicing.entries.single { it.genre == target }
        val bpm = tempo ?: target.suggestedBpm()
        val kitClock = when (target) {
            HybridDrumGenre.SP1200_GRIME, HybridDrumGenre.DUSTY_LOFI -> {
                random.nextFloat() // Preserve the seeded sequence for the remaining patch parameters.
                48000f
            }
            HybridDrumGenre.BOOM_BAP_NY -> 23500f + random.nextFloat() * 5500f
            HybridDrumGenre.JUNGLE_BREAK -> 24000f + random.nextFloat() * 8000f
            HybridDrumGenre.INDUSTRIAL_EBM -> 14000f + random.nextFloat() * 9000f
            HybridDrumGenre.IDM_GLITCH -> 12000f + random.nextFloat() * 16000f
            HybridDrumGenre.HOODTRAP_JERSEY -> 32000f + random.nextFloat() * 12000f
            HybridDrumGenre.DRILL -> 36000f + random.nextFloat() * 10000f
            else -> 28000f + random.nextFloat() * 14000f
        }
        val kitGrit = when (target) {
            HybridDrumGenre.NEO_SOUL -> .09f + random.nextFloat() * .11f
            HybridDrumGenre.BIG_BEAT -> .43f + random.nextFloat() * .15f
            HybridDrumGenre.SP1200_GRIME -> 0.50f + random.nextFloat() * 0.28f
            HybridDrumGenre.INDUSTRIAL_EBM -> 0.65f + random.nextFloat() * 0.30f
            HybridDrumGenre.BOOM_BAP_NY, HybridDrumGenre.DUSTY_LOFI -> 0.28f + random.nextFloat() * 0.22f
            HybridDrumGenre.TRAP_PHONK -> 0.38f + random.nextFloat() * 0.26f
            HybridDrumGenre.HOODTRAP_JERSEY -> 0.48f + random.nextFloat() * 0.24f
            HybridDrumGenre.DRILL -> 0.40f + random.nextFloat() * 0.22f
            HybridDrumGenre.JUNGLE_BREAK -> 0.32f + random.nextFloat() * 0.22f
            else -> 0.14f + random.nextFloat() * 0.18f
        }
        // Per-voice timing is set by HybridVoicing after the kit is drawn.
        val fmBoost = when (target) {
            HybridDrumGenre.NEO_SOUL -> .58f
            HybridDrumGenre.BIG_BEAT -> 1.24f
            HybridDrumGenre.INDUSTRIAL_EBM, HybridDrumGenre.IDM_GLITCH -> 1.75f
            HybridDrumGenre.ELECTRO_DETROIT, HybridDrumGenre.UK_GARAGE -> 1.35f
            HybridDrumGenre.DRILL -> 1.25f
            HybridDrumGenre.HOODTRAP_JERSEY -> 1.10f
            HybridDrumGenre.DUSTY_LOFI, HybridDrumGenre.JAZZ_HOP -> 0.65f
            else -> 1.0f
        }
        val pocketDelay = when (target) {
            HybridDrumGenre.NEO_SOUL -> 5.2f
            HybridDrumGenre.BIG_BEAT -> 1.7f
            HybridDrumGenre.BOOM_BAP_NY, HybridDrumGenre.DUSTY_LOFI, HybridDrumGenre.JAZZ_HOP -> 4.5f
            HybridDrumGenre.SP1200_GRIME, HybridDrumGenre.AMAPIANO_SHATTA -> 3.0f
            HybridDrumGenre.HOODTRAP_JERSEY, HybridDrumGenre.DRILL -> 0.6f
            else -> 0.8f
        }
        val kickBodyMode = when (target) {
            HybridDrumGenre.BIG_BEAT -> HybridBodyMode.VA_TRI
            HybridDrumGenre.INDUSTRIAL_EBM -> HybridBodyMode.VA_SAW
            HybridDrumGenre.SP1200_GRIME, HybridDrumGenre.ELECTRO_DETROIT, HybridDrumGenre.HOODTRAP_JERSEY -> HybridBodyMode.VA_TRI
            else -> HybridBodyMode.VA_SINE
        }


        // Fold into the kit octave, then transpose by whole octaves to preserve scale degrees.
        val root = 36 + Math.floorMod(rootNote, 12)
        val scaleNotes = scale.generateNotes(root, 8)
        // Keep the tonal percussion in key without consuming the kit's random stream.
        val degrees = when (style) {
            HybridVoicing.SOUL -> 2 to 6
            HybridVoicing.BIG -> 3 to 5
            HybridVoicing.DUB, HybridVoicing.AMA -> 4 to 0
            HybridVoicing.JAZZ, HybridVoicing.DUST -> 6 to 3
            HybridVoicing.IDM, HybridVoicing.EBM -> 7 to 1
            HybridVoicing.UKG, HybridVoicing.JUNGLE -> 5 to 2
            HybridVoicing.DETROIT, HybridVoicing.PHONK, HybridVoicing.HOODTRAP -> 3 to 0
            HybridVoicing.DRILL -> 5 to 1
            HybridVoicing.GRIME, HybridVoicing.BOOM -> 4 to 1
        }

        // Draw in the same position as the other kit parameters, so partial rolls stay deterministic.
        fun decay(ms: Int) = ms * (.97f + random.nextFloat() * .06f)

        fun makePatch(
            voice: DrumVoice,
            hz: Float,
            decayMs: Float,
            toneHz: Float,
            bodyMode: HybridBodyMode,
            transientMode: HybridTransientMode,
            noiseMode: HybridNoiseMode,
            filterMode: HybridFilterMode,
            bodyMix: Float,
            attackMix: Float,
            noiseMix: Float,
            pitchEnvSemis: Float = 0f,
            fmRatio: Float = 2.71f,
            fmIndex: Float = 2.5f,
            noiseDecayRatio: Float = 1.0f,
            microDelayMs: Float = 0f,
            filterQ: Float = 1.1f,
            modalQ: Float = 26f,
            combMix: Float = 0.25f
        ): HybridDrumPatch = HybridDrumPatch(
            voice = voice,
            baseHz = hz,
            decayMs = decayMs,
            toneHz = toneHz,
            bodyMode = bodyMode,
            bodyMix = bodyMix,
            pitchEnvSemis = pitchEnvSemis,
            pitchEnvMs = if (voice == DrumVoice.KICK) 12f + random.nextFloat() * 10f else 14f + random.nextFloat() * 12f,
            modalQ = modalQ,
            combMix = if (target == HybridDrumGenre.DUB_TECHNO || target == HybridDrumGenre.INDUSTRIAL_EBM) (combMix + 0.25f).coerceAtMost(0.9f) else combMix,
            transientMode = transientMode,
            attackMix = attackMix,
            fmRatio = (fmRatio * if (target == HybridDrumGenre.IDM_GLITCH) (0.7f + random.nextFloat() * 1.4f) else 1f).coerceIn(0.5f, 9.5f),
            fmIndex = (fmIndex * fmBoost).coerceIn(0f, 10f),
            fmDecayMs = when (voice) {
                DrumVoice.CYMBAL -> 28f + random.nextFloat() * 20f
                DrumVoice.OPEN_HAT -> 18f + random.nextFloat() * 12f
                else -> 10f + random.nextFloat() * 16f
            },
            noiseMode = noiseMode,
            filterMode = filterMode,
            filterQ = if (target == HybridDrumGenre.DUB_TECHNO) (filterQ + 1.2f).coerceAtMost(5.5f) else filterQ,
            noiseMix = noiseMix,
            noiseDecayRatio = noiseDecayRatio,
            microDelayMs = if (voice == DrumVoice.KICK) 0f else (microDelayMs + random.nextFloat() * pocketDelay).coerceIn(0f, 18f),
            grit = (kitGrit + (random.nextFloat() - 0.5f) * 0.10f).coerceIn(0f, 1f),
            sampleRateReductionHz = kitClock,
            level = 0.88f,
            seed = (random.nextLong() and 0x7FFFFFFF).toInt()
        ).validated()

        val kickNoise = if (target == HybridDrumGenre.INDUSTRIAL_EBM) HybridNoiseMode.LFSR else HybridNoiseMode.BROWN
        val hatNoise = when (target) {
            HybridDrumGenre.INDUSTRIAL_EBM, HybridDrumGenre.IDM_GLITCH -> HybridNoiseMode.LFSR
            HybridDrumGenre.DUSTY_LOFI, HybridDrumGenre.JAZZ_HOP -> HybridNoiseMode.PINK
            else -> HybridNoiseMode.WHITE
        }
        // Keep the seeded draw order intact for all the non-snare slots.
        fun snare(hz: Float, ghost: Boolean): HybridDrumPatch {
            val decayMs = decay(style.times.snare)
            val tone = 3800f + random.nextFloat() * 2400f
            val ratio = if (ghost || target == HybridDrumGenre.TRAP_PHONK) 2.71f else 2.71f + random.nextFloat() * .8f
            return makePatch(DrumVoice.SNARE, hz, decayMs, tone, HybridBodyMode.MODAL_COMB,
                HybridTransientMode.HP_CLICK, HybridNoiseMode.WHITE, HybridFilterMode.BP,
                .72f, .54f, .84f, fmRatio = ratio)
        }

        // Keep the kick between C#1 and C2 without detuning C# or D.
        val kickHz = noteHz(if (root == 36) root else root - 12)
        val kick0 = Triple("HYB KICK 1", 0, if (target == HybridDrumGenre.TRAP_PHONK) {
            makePatch(DrumVoice.KICK, kickHz, decay(style.times.kick), 2600f + random.nextFloat() * 1600f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.94f, 0.58f, 0.08f, pitchEnvSemis = 26f + random.nextFloat() * 10f)
        } else {
            makePatch(DrumVoice.KICK, kickHz, decay(style.times.kick), 2600f + random.nextFloat() * 2000f, kickBodyMode, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.92f, 0.56f, 0.10f, pitchEnvSemis = 24f + random.nextFloat() * 12f)
        })
        val pad1 = when (target) {
            HybridDrumGenre.AMAPIANO_SHATTA ->
                Triple("HYB LOG DRUM", 0, makePatch(DrumVoice.TOM, noteHz(if (root < 40) root + 12 else root), decay(style.times.tom), 1600f + random.nextFloat() * 900f, HybridBodyMode.MODAL_COMB, HybridTransientMode.HP_CLICK, HybridNoiseMode.BROWN, HybridFilterMode.LP, 0.92f, 0.42f, 0.08f, pitchEnvSemis = 10f, modalQ = 34f, combMix = 0.62f))
            HybridDrumGenre.HOODTRAP_JERSEY ->
                Triple("HYB JERK BD", 0, makePatch(DrumVoice.KICK, 58f + random.nextFloat() * 10f, decay(style.times.kick), 3200f + random.nextFloat() * 1200f, HybridBodyMode.VA_TRI, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.90f, 0.66f, 0.08f, pitchEnvSemis = 28f + random.nextFloat() * 8f))
            HybridDrumGenre.DRILL ->
                Triple("HYB DRILL BD", 0, makePatch(DrumVoice.KICK, 54f + random.nextFloat() * 8f, decay(style.times.kick), 1850f + random.nextFloat() * 900f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.94f, 0.62f, 0.06f, pitchEnvSemis = 26f + random.nextFloat() * 8f))
            else ->
                Triple("HYB KNOCK BD", 0, makePatch(DrumVoice.KICK, 58f + random.nextFloat() * 14f, decay(style.times.kick), 2200f + random.nextFloat() * 1600f, HybridBodyMode.VA_TRI, HybridTransientMode.FM_2OP, kickNoise, HybridFilterMode.BP, 0.88f, 0.58f, 0.12f, pitchEnvSemis = 18f + random.nextFloat() * 10f, fmRatio = 2.13f, fmIndex = 2.6f))
        }
        val snareHz = when (target) {
            HybridDrumGenre.NEO_SOUL -> 170f + random.nextFloat() * 32f
            HybridDrumGenre.BIG_BEAT -> 176f + random.nextFloat() * 42f
            HybridDrumGenre.DRILL -> 248f + random.nextFloat() * 40f
            HybridDrumGenre.HOODTRAP_JERSEY -> 195f + random.nextFloat() * 30f
            HybridDrumGenre.TRAP_PHONK -> 200f + random.nextFloat() * 40f
            else -> 185f + random.nextFloat() * 45f
        }
        val pad2 = Triple("HYB SNARE", 0, snare(snareHz, ghost = false))
        val pad11 = when (target) {
            HybridDrumGenre.TRAP_PHONK ->
                Triple("HYB PHONK CB", 0, makePatch(DrumVoice.COWBELL, 540f + random.nextFloat() * 40f, decay(style.times.tom), 4800f + random.nextFloat() * 1600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.86f, 0.52f, 0.12f, fmRatio = 1.48f, fmIndex = 4.6f, modalQ = 48f, combMix = 0.55f))
            HybridDrumGenre.DRILL ->
                Triple("HYB DRILL BELL", 0, makePatch(DrumVoice.COWBELL, 1320f + random.nextFloat() * 110f, decay(style.times.tom), 6400f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.78f, 0.58f, 0.14f, fmRatio = 2.74f, fmIndex = 4.9f, modalQ = 52f, combMix = 0.52f))
            HybridDrumGenre.HOODTRAP_JERSEY ->
                Triple("HYB TRI BELL", 0, makePatch(DrumVoice.COWBELL, 920f + random.nextFloat() * 80f, decay(style.times.tom), 5200f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.WHITE, HybridFilterMode.BP, 0.80f, 0.54f, 0.10f, fmRatio = 2.18f, fmIndex = 4.2f, modalQ = 46f, combMix = 0.48f))
            else ->
                Triple("HYB COW/MET", 0, makePatch(DrumVoice.COWBELL, 540f + random.nextFloat() * 220f, decay(style.times.tom), 4200f + random.nextFloat() * 2000f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.80f, 0.54f, 0.14f, fmRatio = 1.41f + random.nextFloat() * 1.1f, fmIndex = 4.2f, modalQ = 46f, combMix = 0.50f))
        }
        val pad12 = if (target == HybridDrumGenre.AMAPIANO_SHATTA) {
            Triple("HYB SHAKER", 0, makePatch(DrumVoice.SHAKER, 5600f + random.nextFloat() * 1800f, decay(style.times.closed), 8400f + random.nextFloat() * 2800f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.HP, 0.05f, 0.28f, 0.96f, microDelayMs = 2f, noiseDecayRatio = 1.10f, filterQ = 1.5f))
        } else {
            Triple("HYB SHAKER", 0, makePatch(DrumVoice.SHAKER, 5200f + random.nextFloat() * 1800f, decay(style.times.closed), 7200f + random.nextFloat() * 3200f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.HP, 0.05f, 0.25f, 0.88f, microDelayMs = 2f, noiseDecayRatio = 1.10f, filterQ = 1.3f))
        }

        // Pick two scale tones around a fourth/fifth apart, independent of the kick octave.
        val tomNotes = scale.generateNotes(root, 24)
        val floorNote = when (style) {
            HybridVoicing.BOOM -> 40 + Random(kick0.third.seed xor 0x544F4D).nextInt(10)
            HybridVoicing.PHONK, HybridVoicing.DUB -> 41
            HybridVoicing.HOODTRAP -> 42
            HybridVoicing.GRIME, HybridVoicing.AMA, HybridVoicing.DUST -> 43
            HybridVoicing.DRILL -> 44
            HybridVoicing.JAZZ, HybridVoicing.UKG, HybridVoicing.JUNGLE -> 46
            HybridVoicing.IDM -> 48
            else -> 44
        }
        val lowTom = tomNotes.minBy { abs(it - floorNote) }
        val highTom = tomNotes.minBy { abs(it - (lowTom + 7)) }
        val patches: List<Triple<String, Int, HybridDrumPatch>> = listOf(
            kick0,
            pad1,
            pad2,
            Triple("HYB CLAP", 0, makePatch(DrumVoice.CLAP, 260f + random.nextFloat() * 80f, decay(style.times.clap), 2400f + random.nextFloat() * 1600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.BP, 0.20f, 0.42f, 0.90f, noiseDecayRatio = 1.15f, microDelayMs = 2f, filterQ = 1.3f)),
            Triple("HYB CH 1", 1, makePatch(DrumVoice.CLOSED_HAT, 4200f + random.nextFloat() * 1800f, decay(style.times.closed), 8200f + random.nextFloat() * 3200f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, hatNoise, HybridFilterMode.HP, 0.22f, 0.62f, 0.78f, fmRatio = 3.17f + random.nextFloat() * 1.8f, fmIndex = 5.2f, noiseDecayRatio = 0.85f)),
            Triple("HYB PEDAL HH", 1, makePatch(DrumVoice.CLOSED_HAT, 3400f + random.nextFloat() * 1400f, decay(style.times.closed), 6200f + random.nextFloat() * 2400f, HybridBodyMode.VA_SAW, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.BP, 0.16f, 0.44f, 0.72f, noiseDecayRatio = 0.88f)),
            Triple("HYB OPEN HAT", 1, makePatch(DrumVoice.OPEN_HAT, 4600f + random.nextFloat() * 1800f, decay(style.times.open), 9200f + random.nextFloat() * 3600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, hatNoise, HybridFilterMode.HP, 0.24f, 0.72f, 0.82f, fmRatio = 4.07f + random.nextFloat() * 1.6f, fmIndex = 5.8f, noiseDecayRatio = 1.15f)),
            Triple("HYB RIM SNAP", 0, makePatch(DrumVoice.RIMSHOT, 440f + random.nextFloat() * 180f, decay(style.times.rim), 3400f + random.nextFloat() * 1800f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.WHITE, HybridFilterMode.BP, 0.82f, 0.60f, 0.24f, fmRatio = 1.63f + random.nextFloat() * 0.7f, fmIndex = 3.6f, modalQ = 42f)),
            Triple("HYB LOW TOM", 0, makePatch(DrumVoice.TOM, noteHz(lowTom), decay(style.times.tom), 2000f + random.nextFloat() * 1200f, HybridBodyMode.VA_TRI, HybridTransientMode.HP_CLICK, HybridNoiseMode.BROWN, HybridFilterMode.LP, 0.88f, 0.42f, 0.14f, pitchEnvSemis = 12f + random.nextFloat() * 8f)),
            Triple("HYB HIGH TOM", 0, makePatch(DrumVoice.TOM, noteHz(highTom), decay(style.times.tom), 2800f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.PINK, HybridFilterMode.BP, 0.84f, 0.42f, 0.16f, pitchEnvSemis = 9f + random.nextFloat() * 6f, fmRatio = 1.93f, modalQ = 28f)),
            Triple("HYB GHOST SN", 0, snare(snareHz * (.991f + random.nextFloat() * .018f), ghost = true)),
            pad11,
            pad12,
            Triple("HYB PERC HIT", 0, makePatch(DrumVoice.PERC, noteHz(scaleNotes[degrees.first] + 24), decay(style.times.tom), 3200f + random.nextFloat() * 2400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.BROWN, HybridFilterMode.BP, 0.82f, 0.52f, 0.18f, fmRatio = 2.37f + random.nextFloat() * 1.9f, fmIndex = 3.0f, combMix = 0.42f)),
            Triple("HYB CHOP HIT", 0, makePatch(DrumVoice.PERC, noteHz(scaleNotes[degrees.second] + 24), decay(style.times.snare), 2200f + random.nextFloat() * 1600f, HybridBodyMode.VA_SAW, HybridTransientMode.FM_2OP, HybridNoiseMode.PINK, HybridFilterMode.LP, 0.55f, 0.35f, 0.22f, fmRatio = 1.50f, fmIndex = 1.6f, filterQ = 1.8f)),
            Triple("HYB CYMBAL", 0, makePatch(DrumVoice.CYMBAL, 5000f + random.nextFloat() * 2400f, decay(style.times.cymbal), 8800f + random.nextFloat() * 3400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, hatNoise, HybridFilterMode.HP, 0.28f, 0.80f, 0.84f, fmRatio = 3.73f + random.nextFloat() * 2.1f, fmIndex = 6.4f, noiseDecayRatio = 1.25f, modalQ = 38f))
        )

        val family = HybridFamily(patches[8].third.seed, patches[4].third.seed, bpm, style)
        val selected = ArrayList<KitPad>(patches.size)
        patches.forEachIndexed { idx, (name, mg, raw) ->
            checkCancelled()
            val pairSeed = when (raw.voice) {
                DrumVoice.TOM -> patches[8].third.seed
                DrumVoice.KICK -> kick0.third.seed
                DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> patches[4].third.seed
                else -> pad2.third.seed
            }
            val shaped = style.shape(raw, idx, bpm, pairSeed)
            var patch = if (SynthesisRenderProfile.current.expressive) {
                val hit = shaped.articulate(style, idx, pairSeed)
                // Family voicing keeps the final say on the tempo-dependent Boom Bap limits.
                family.voice(if (varyStrikes) hit.varyHybridStrike(idx, style) else hit, idx)
            } else shaped
            val candidate = KitPad(idx, name, ShortArray(0), mg, hybridPatch = patch)
            if (SynthesisRenderProfile.current.expressive && selected.any { candidate.similarHit(it) }) {
                patch = patch.copy(decayMs = patch.decayMs * .76f, toneHz = patch.toneHz * 1.17f,
                    attackMix = patch.attackMix * .84f).validated()
            }
            val pcm = if (idx in activePadIndices) render(patch, checkCancelled = checkCancelled) else ShortArray(0)
            selected += candidate.copy(pcm = pcm, hybridPatch = patch)
        }
        return selected
    }
}
