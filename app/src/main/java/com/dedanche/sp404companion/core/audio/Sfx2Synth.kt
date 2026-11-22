package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)

enum class Sfx2Genre(val shortLabel: String) {
    ANY("ANY"),
    CLASSIC_FX("CLASSIC"),
    ARCADE_RETRO("ARCADE"),
    DUB_STREET("STREET DUB"),
    LOFI_VINYL("LO-FI 12B"),
    CINEMATIC_FX("CINEMATIC");
    val label: String get() = shortLabel
}

enum class Sfx2Voice(val defaultLabel: String) {
    LAZER_PEW("LAZER 1"),
    LAZER_PLASMA("LAZER 2"),
    POLICE_WAIL("POLICE 1"),
    POLICE_HILO("POLICE 2"),
    AMBULANCE_EU("AMBULANCE 1"),
    AMBULANCE_YELP("AMBULANCE 2"),
    FIRETRUCK_Q2B("FIRETRUCK 1"),
    FIRETRUCK_HORN("FIRETRUCK 2"),
    ALARM_KLAXON("ALARM 1"),
    ALARM_BEEP("ALARM 2"),
    ANIMAL_COW("COW"),
    ANIMAL_GOAT("GOAT"),
    ANIMAL_WOLF("WOLF"),
    ANIMAL_DOG("DOG"),
    ANIMAL_CAT("CAT"),
    ANIMAL_ELEPHANT("ELEPHANT")
}

data class Sfx2Patch(
    val voice: Sfx2Voice = Sfx2Voice.LAZER_PEW,
    val baseHz: Float = 320f,
    val modRateHz: Float = 3.2f,
    val modDepth: Float = 0.65f,
    val durationMs: Float = 820f,
    val formantShift: Float = 1.0f,
    val brightness: Float = 0.62f,
    val resonanceQ: Float = 2.4f,
    val spaceMix: Float = 0.22f,
    val drive: Float = 0.24f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 4042
) {
    fun validated(): Sfx2Patch = copy(
        baseHz = baseHz.bounded(320f, 65f, 4800f),
        modRateHz = modRateHz.bounded(3.2f, 0.35f, 45f),
        modDepth = modDepth.bounded(0.65f, 0f, 1.5f),
        durationMs = durationMs.bounded(820f, 160f, 2200f),
        formantShift = formantShift.bounded(1.0f, 0.65f, 1.55f),
        brightness = brightness.bounded(0.62f, 0.1f, 1f),
        resonanceQ = resonanceQ.bounded(2.4f, 0.7f, 10f),
        spaceMix = spaceMix.bounded(0.22f, 0f, 0.75f),
        drive = drive.bounded(0.24f, 0f, 1f),
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 4042 else seed
    )
}

/**
 * [SFX2] Lasers, Emergency Sirens, Alarms & Formant-Synthesized Animal Vocals Engine.
 *
 * 16-pad bank layout:
 * - Pads 1-2:  2 Lasers (Sci-Fi Pew, Arcade Plasma Phaser)
 * - Pads 3-4:  2 Police Sirens (US Wail, EU Hi-Lo)
 * - Pads 5-6:  2 Ambulance Sirens (EU Two-Tone SAMU, US Rapid Yelp)
 * - Pads 7-8:  2 Firetruck Sirens (Mechanical Q2B Rotor, Multi-Tone Air Horn)
 * - Pads 9-10: 2 Alarms (Submarine Klaxon, Digital Piezo Beep)
 * - Pads 11-16: 6 Animals (Cow, Goat, Wolf, Dog, Cat, Elephant)
 */
object Sfx2Synth {
    private const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

    fun resolveGenre(genre: Sfx2Genre, random: Random = Random.Default): Sfx2Genre {
        if (genre != Sfx2Genre.ANY) return genre
        val concrete = Sfx2Genre.entries.filter { it != Sfx2Genre.ANY }
        return concrete[random.nextInt(concrete.size)]
    }

    fun render(patch: Sfx2Patch, velocity: Int = 115, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = { checkCancelled() }
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(SAMPLE_RATE / 10)
        return Sfx2RenderSession(p, velocity, checked).execute()
    }

    fun randomPatch(
        voice: Sfx2Voice,
        genre: Sfx2Genre = Sfx2Genre.ANY,
        random: Random = Random.Default
    ): Sfx2Patch {
        val g = resolveGenre(genre, random)
        val seed = random.nextInt(1, Int.MAX_VALUE)
        val vintage = when (g) {
            Sfx2Genre.LOFI_VINYL -> if (random.nextBoolean()) VintageMode.VINTAGE_12BIT else VintageMode.LOFI_8BIT
            Sfx2Genre.ARCADE_RETRO -> if (random.nextFloat() < 0.45f) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (g) {
            Sfx2Genre.ARCADE_RETRO -> DriveCharacter.WAVEFOLD
            Sfx2Genre.LOFI_VINYL -> DriveCharacter.TUBE_ASYMMETRIC
            Sfx2Genre.DUB_STREET -> DriveCharacter.TAPE_WARMTH
            else -> DriveCharacter.TAPE_WARMTH
        }
        val spaceBase = when (g) {
            Sfx2Genre.DUB_STREET -> 0.44f
            Sfx2Genre.CINEMATIC_FX -> 0.36f
            Sfx2Genre.ARCADE_RETRO -> 0.14f
            else -> 0.18f
        }
        val durScale = when (g) {
            Sfx2Genre.CINEMATIC_FX -> 1.22f
            Sfx2Genre.ARCADE_RETRO -> 0.88f
            else -> 1.0f
        }
        val driveBoost = when (g) {
            Sfx2Genre.LOFI_VINYL -> 0.16f
            Sfx2Genre.ARCADE_RETRO -> 0.14f
            Sfx2Genre.DUB_STREET -> 0.10f
            else -> 0.0f
        }
        fun r(min: Float, max: Float): Float = min + random.nextFloat() * (max - min)

        return when (voice) {
            Sfx2Voice.LAZER_PEW -> Sfx2Patch(
                voice = voice,
                baseHz = r(240f, 360f),
                modRateHz = r(6.0f, 14.0f),
                modDepth = r(0.55f, 1.05f),
                durationMs = r(280f, 440f) * durScale,
                formantShift = r(0.90f, 1.20f),
                brightness = r(0.72f, 0.96f),
                resonanceQ = r(3.2f, 6.0f),
                spaceMix = (spaceBase + r(0.05f, 0.16f)).coerceIn(0f, 0.72f),
                drive = (r(0.18f, 0.36f) + driveBoost).coerceIn(0f, 0.92f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.LAZER_PLASMA -> Sfx2Patch(
                voice = voice,
                baseHz = r(190f, 310f),
                modRateHz = r(18.0f, 34.0f),
                modDepth = r(0.75f, 1.25f),
                durationMs = r(360f, 560f) * durScale,
                formantShift = r(0.85f, 1.25f),
                brightness = r(0.75f, 0.98f),
                resonanceQ = r(2.8f, 5.2f),
                spaceMix = (spaceBase + r(0.08f, 0.20f)).coerceIn(0f, 0.72f),
                drive = (r(0.28f, 0.48f) + driveBoost).coerceIn(0f, 0.95f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.POLICE_WAIL -> Sfx2Patch(
                voice = voice,
                baseHz = r(620f, 740f),
                modRateHz = r(0.95f, 1.45f),
                modDepth = r(0.85f, 1.15f),
                durationMs = r(1150f, 1550f) * durScale,
                formantShift = r(0.92f, 1.12f),
                brightness = r(0.65f, 0.88f),
                resonanceQ = r(2.0f, 3.4f),
                spaceMix = (spaceBase + r(0.06f, 0.14f)).coerceIn(0f, 0.70f),
                drive = (r(0.26f, 0.44f) + driveBoost).coerceIn(0f, 0.90f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.POLICE_HILO -> Sfx2Patch(
                voice = voice,
                baseHz = r(560f, 690f),
                modRateHz = r(1.8f, 2.4f),
                modDepth = r(0.70f, 0.95f),
                durationMs = r(1050f, 1450f) * durScale,
                formantShift = r(0.92f, 1.12f),
                brightness = r(0.68f, 0.90f),
                resonanceQ = r(2.2f, 3.6f),
                spaceMix = (spaceBase + r(0.04f, 0.12f)).coerceIn(0f, 0.70f),
                drive = (r(0.28f, 0.46f) + driveBoost).coerceIn(0f, 0.90f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.AMBULANCE_EU -> Sfx2Patch(
                voice = voice,
                baseHz = r(425f, 465f),
                modRateHz = r(1.45f, 1.95f),
                modDepth = r(0.80f, 1.05f),
                durationMs = r(1100f, 1500f) * durScale,
                formantShift = r(0.92f, 1.10f),
                brightness = r(0.62f, 0.84f),
                resonanceQ = r(2.4f, 3.8f),
                spaceMix = (spaceBase + r(0.04f, 0.12f)).coerceIn(0f, 0.68f),
                drive = (r(0.24f, 0.42f) + driveBoost).coerceIn(0f, 0.88f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.AMBULANCE_YELP -> Sfx2Patch(
                voice = voice,
                baseHz = r(680f, 790f),
                modRateHz = r(3.4f, 4.8f),
                modDepth = r(0.85f, 1.15f),
                durationMs = r(980f, 1380f) * durScale,
                formantShift = r(0.94f, 1.14f),
                brightness = r(0.70f, 0.92f),
                resonanceQ = r(2.2f, 3.6f),
                spaceMix = (spaceBase + r(0.05f, 0.14f)).coerceIn(0f, 0.70f),
                drive = (r(0.26f, 0.46f) + driveBoost).coerceIn(0f, 0.90f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.FIRETRUCK_Q2B -> Sfx2Patch(
                voice = voice,
                baseHz = r(230f, 310f),
                modRateHz = r(0.75f, 1.15f),
                modDepth = r(0.90f, 1.25f),
                durationMs = r(1250f, 1750f) * durScale,
                formantShift = r(0.88f, 1.10f),
                brightness = r(0.66f, 0.88f),
                resonanceQ = r(2.0f, 3.5f),
                spaceMix = (spaceBase + r(0.06f, 0.16f)).coerceIn(0f, 0.72f),
                drive = (r(0.32f, 0.52f) + driveBoost).coerceIn(0f, 0.92f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.FIRETRUCK_HORN -> Sfx2Patch(
                voice = voice,
                baseHz = r(215f, 275f),
                modRateHz = r(2.0f, 4.5f),
                modDepth = r(0.30f, 0.60f),
                durationMs = r(850f, 1250f) * durScale,
                formantShift = r(0.90f, 1.12f),
                brightness = r(0.72f, 0.94f),
                resonanceQ = r(2.0f, 3.2f),
                spaceMix = (spaceBase + r(0.06f, 0.15f)).coerceIn(0f, 0.70f),
                drive = (r(0.38f, 0.58f) + driveBoost).coerceIn(0f, 0.95f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ALARM_KLAXON -> Sfx2Patch(
                voice = voice,
                baseHz = r(360f, 450f),
                modRateHz = r(2.1f, 2.9f),
                modDepth = r(0.65f, 1.00f),
                durationMs = r(920f, 1280f) * durScale,
                formantShift = r(0.90f, 1.15f),
                brightness = r(0.76f, 0.96f),
                resonanceQ = r(2.8f, 4.6f),
                spaceMix = (spaceBase + r(0.08f, 0.18f)).coerceIn(0f, 0.72f),
                drive = (r(0.40f, 0.62f) + driveBoost).coerceIn(0f, 0.95f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ALARM_BEEP -> Sfx2Patch(
                voice = voice,
                baseHz = r(2550f, 3100f),
                modRateHz = r(5.2f, 7.6f),
                modDepth = r(0.45f, 0.85f),
                durationMs = r(780f, 1120f) * durScale,
                formantShift = r(0.95f, 1.12f),
                brightness = r(0.80f, 0.98f),
                resonanceQ = r(2.4f, 4.2f),
                spaceMix = (spaceBase * 0.75f).coerceIn(0f, 0.55f),
                drive = (r(0.16f, 0.34f) + driveBoost).coerceIn(0f, 0.85f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ANIMAL_COW -> Sfx2Patch(
                voice = voice,
                baseHz = r(105f, 134f),
                modRateHz = r(3.8f, 5.4f),
                modDepth = r(0.55f, 0.85f),
                durationMs = r(950f, 1320f) * durScale,
                formantShift = r(0.92f, 1.08f),
                brightness = r(0.48f, 0.68f),
                resonanceQ = r(4.2f, 6.2f),
                spaceMix = (spaceBase * 0.65f).coerceIn(0f, 0.55f),
                drive = (r(0.18f, 0.32f) + driveBoost).coerceIn(0f, 0.82f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ANIMAL_GOAT -> Sfx2Patch(
                voice = voice,
                baseHz = r(235f, 295f),
                modRateHz = r(14.0f, 18.5f),
                modDepth = r(0.75f, 1.10f),
                durationMs = r(680f, 960f) * durScale,
                formantShift = r(0.92f, 1.12f),
                brightness = r(0.64f, 0.84f),
                resonanceQ = r(4.5f, 6.8f),
                spaceMix = (spaceBase * 0.55f).coerceIn(0f, 0.50f),
                drive = (r(0.22f, 0.38f) + driveBoost).coerceIn(0f, 0.85f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ANIMAL_WOLF -> Sfx2Patch(
                voice = voice,
                baseHz = r(275f, 345f),
                modRateHz = r(4.5f, 6.2f),
                modDepth = r(0.70f, 1.00f),
                durationMs = r(1200f, 1650f) * durScale,
                formantShift = r(0.90f, 1.10f),
                brightness = r(0.50f, 0.72f),
                resonanceQ = r(4.6f, 6.8f),
                spaceMix = (spaceBase + r(0.14f, 0.24f)).coerceIn(0f, 0.72f),
                drive = (r(0.14f, 0.28f) + driveBoost).coerceIn(0f, 0.80f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ANIMAL_DOG -> Sfx2Patch(
                voice = voice,
                baseHz = r(150f, 210f),
                modRateHz = r(4.2f, 6.0f),
                modDepth = r(0.70f, 1.05f),
                durationMs = r(520f, 720f) * durScale,
                formantShift = r(0.90f, 1.12f),
                brightness = r(0.58f, 0.78f),
                resonanceQ = r(3.6f, 5.4f),
                spaceMix = (spaceBase * 0.65f).coerceIn(0f, 0.52f),
                drive = (r(0.26f, 0.44f) + driveBoost).coerceIn(0f, 0.88f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ANIMAL_CAT -> Sfx2Patch(
                voice = voice,
                baseHz = r(430f, 540f),
                modRateHz = r(5.0f, 7.2f),
                modDepth = r(0.65f, 0.95f),
                durationMs = r(620f, 880f) * durScale,
                formantShift = r(0.94f, 1.12f),
                brightness = r(0.64f, 0.84f),
                resonanceQ = r(4.8f, 7.2f),
                spaceMix = (spaceBase * 0.55f).coerceIn(0f, 0.50f),
                drive = (r(0.14f, 0.28f) + driveBoost).coerceIn(0f, 0.80f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
            Sfx2Voice.ANIMAL_ELEPHANT -> Sfx2Patch(
                voice = voice,
                baseHz = r(290f, 370f),
                modRateHz = r(28.0f, 40.0f),
                modDepth = r(0.75f, 1.15f),
                durationMs = r(880f, 1280f) * durScale,
                formantShift = r(0.90f, 1.12f),
                brightness = r(0.74f, 0.94f),
                resonanceQ = r(3.8f, 5.8f),
                spaceMix = (spaceBase + r(0.10f, 0.18f)).coerceIn(0f, 0.72f),
                drive = (r(0.36f, 0.56f) + driveBoost).coerceIn(0f, 0.92f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = seed
            )
        }.validated()
    }

    fun generateRandomSfx2Kit(
        genre: Sfx2Genre = Sfx2Genre.ANY,
        random: Random = Random.Default,
        checkCancelled: () -> Unit = {}
    ): Pair<Sfx2Genre, List<KitPad>> {
        val resolved = resolveGenre(genre, random)
        val voices = Sfx2Voice.entries
        val pads = List(16) { idx ->
            checkCancelled()
            val voice = voices[idx]
            val patch = randomPatch(voice, resolved, random)
            val pcm = render(patch, velocity = 116, checkCancelled = checkCancelled)
            KitPad(idx, voice.defaultLabel, pcm, sfx2Patch = patch)
        }
        return resolved to pads
    }

    private class Sfx2RenderSession(
        private val patch: Sfx2Patch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val random = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC909UL.toLong())
        private val oversample = 2
        private val renderRate = SAMPLE_RATE * oversample
        private val dt = 1.0 / renderRate
        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val velGain = 0.35 + 0.65 * dynamic.pow(1.1)

        private val bodySec = patch.durationMs / 1000.0
        private val tailSec = (0.14 + patch.spaceMix * 0.42).coerceIn(0.14, 0.55)
        private val length = ((bodySec + tailSec) * SAMPLE_RATE).toInt().coerceIn(SAMPLE_RATE / 8, SAMPLE_RATE * 5)
        private val pcm = ShortArray(length)

        private val baseHz = patch.baseHz.toDouble()
        private val modRate = patch.modRateHz.toDouble()
        private val modDepth = patch.modDepth.toDouble()
        private val fShift = patch.formantShift.toDouble()
        private val bright = patch.brightness.toDouble()
        private val qBase = patch.resonanceQ.toDouble()
        private val spaceMix = patch.spaceMix.toDouble()

        private var oscPhase = 0.0
        private var oscPhase2 = 0.0
        private var oscPhase3 = 0.0
        private var modPhase = 0.0
        private var lfoPhase = 0.0
        private var slewHz = baseHz
        private var noiseLp = 0.0
        private var breathLp = 0.0

        private val f1 = ResonantSvf(500.0, qBase, renderRate)
        private val f2 = ResonantSvf(1300.0, qBase * 1.15, renderRate)
        private val f3 = ResonantSvf(2400.0, qBase * 1.25, renderRate)
        private val hornBpf = ResonantSvf((1250.0 * fShift).coerceIn(400.0, 5000.0), (1.8 + qBase * 0.25).coerceIn(1.2, 5.0), renderRate)
        private val toneLpf = ResonantSvf((2400.0 + bright * 9500.0).coerceIn(900.0, 15500.0), 0.85, renderRate)
        private val hpf = ResonantSvf(75.0, 0.72, renderRate)

        private val echoLen1 = (0.068 * renderRate).roundToInt().coerceAtLeast(64)
        private val echoLen2 = (0.113 * renderRate).roundToInt().coerceAtLeast(96)
        private val echoBuf1 = DoubleArray(echoLen1)
        private val echoBuf2 = DoubleArray(echoLen2)
        private var echoIdx1 = 0
        private var echoIdx2 = 0
        private var echoLp1 = 0.0
        private var echoLp2 = 0.0

        private val postChain = PostChainProcessor(
            drive = patch.drive.toDouble(),
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = false,
            subCutoffHz = 70.0,
            dcCutoffHz = 18.0,
            applyVintageQuantize = true
        )

        fun execute(): ShortArray {
            val totalTicks = length * oversample
            val releaseSamples = (length * 0.14).coerceIn(SAMPLE_RATE * 0.03, SAMPLE_RATE * 0.18)
            for (i in 0 until totalTicks) {
                if ((i and 1023) == 0) checked()
                val t = i * dt
                val u = (t / bodySec).coerceIn(0.0, 1.0)
                val white = random.nextSignedDouble()
                val raw = if (t <= bodySec + 0.02) synthesizeSample(i, t, u, white) else 0.0
                val wet = applySpace(raw)
                val shaped = hpf.processHighPass(toneLpf.process(wet))
                val frame = i ushr 1
                val relNorm = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
                val relEnv = 0.5 * (1.0 - cos(PI * relNorm))
                if (postChain.step(i, shaped, relEnv * patch.level * velGain)) {
                    pcm[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
            checked()
            pcm[0] = 0
            pcm[pcm.lastIndex] = 0
            return SynthAudioCommon.trimRenderedTail(pcm)
        }

        private fun synthesizeSample(tick: Int, t: Double, u: Double, white: Double): Double = when (patch.voice) {
            Sfx2Voice.LAZER_PEW -> stepLazerPew(t, u, white)
            Sfx2Voice.LAZER_PLASMA -> stepLazerPlasma(t, u, white)
            Sfx2Voice.POLICE_WAIL -> stepPoliceWail(t, u, white)
            Sfx2Voice.POLICE_HILO -> stepPoliceHiLo(t, u)
            Sfx2Voice.AMBULANCE_EU -> stepAmbulanceEu(t, u, white)
            Sfx2Voice.AMBULANCE_YELP -> stepAmbulanceYelp(t, u)
            Sfx2Voice.FIRETRUCK_Q2B -> stepFiretruckQ2B(t, u, white)
            Sfx2Voice.FIRETRUCK_HORN -> stepFiretruckHorn(t, u, white)
            Sfx2Voice.ALARM_KLAXON -> stepAlarmKlaxon(t, u, white)
            Sfx2Voice.ALARM_BEEP -> stepAlarmBeep(t, u)
            Sfx2Voice.ANIMAL_COW -> stepAnimalCow(tick, t, u, white)
            Sfx2Voice.ANIMAL_GOAT -> stepAnimalGoat(tick, t, u, white)
            Sfx2Voice.ANIMAL_WOLF -> stepAnimalWolf(tick, t, u, white)
            Sfx2Voice.ANIMAL_DOG -> stepAnimalDog(tick, t, u, white)
            Sfx2Voice.ANIMAL_CAT -> stepAnimalCat(tick, t, u, white)
            Sfx2Voice.ANIMAL_ELEPHANT -> stepAnimalElephant(tick, t, u, white)
        }

        private fun advancePhase(phase: Double, hz: Double): Double {
            val next = phase + TWO_PI * hz * dt
            return if (next >= TWO_PI) next - TWO_PI * kotlin.math.floor(next / TWO_PI) else next
        }

        private fun glottalWave(phase: Double, warmth: Double): Double {
            val p = phase / TWO_PI
            val saw = 1.0 - 2.0 * p
            val pulse = if (p < 0.38) sin(PI * (p / 0.38)) else -0.25 * sin(PI * ((p - 0.38) / 0.62))
            return pulse * (0.65 + 0.25 * warmth) + saw * (0.35 - 0.15 * warmth)
        }

        private fun smoothGate(u: Double, atk: Double = 0.03, rel: Double = 0.08): Double {
            val a = if (u < atk) 0.5 * (1.0 - cos(PI * (u / atk))) else 1.0
            val r = if (u > 1.0 - rel) 0.5 * (1.0 - cos(PI * ((1.0 - u) / rel).coerceIn(0.0, 1.0))) else 1.0
            return a * r
        }

        private fun stepLazerPew(t: Double, u: Double, white: Double): Double {
            val startHz = (baseHz * (11.0 + 4.0 * modDepth)).coerceIn(1800.0, 6800.0)
            val endHz = (baseHz * 0.36).coerceIn(65.0, 260.0)
            val instHz = endHz + (startHz - endHz) * exp(-u * (5.2 + 2.4 * modDepth))
            oscPhase = advancePhase(oscPhase, instHz)
            modPhase = advancePhase(modPhase, instHz * 2.71)
            val fm = sin(modPhase) * 0.45 * exp(-u * 6.0)
            val core = sin(oscPhase + fm) * 0.65 + (1.0 - 2.0 * (oscPhase / TWO_PI)) * 0.35
            val zapSnap = if (t < 0.012) white * exp(-t / 0.0028) * 0.45 else 0.0
            val env = exp(-u * 3.4) * smoothGate(u, 0.004, 0.06)
            return (hornBpf.processBandPass(core) * 0.55 + core * 0.65 + zapSnap) * env * 0.85
        }

        private fun stepLazerPlasma(t: Double, u: Double, white: Double): Double {
            val sweepHz = (baseHz * 0.65) + (baseHz * 8.5) * exp(-u * 3.6)
            lfoPhase = advancePhase(lfoPhase, modRate * (1.2 - 0.5 * u))
            val chirp = 1.0 + 0.42 * modDepth * sin(lfoPhase)
            val instHz = (sweepHz * chirp).coerceIn(80.0, 7200.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 1.503)
            val raw = tanh((sin(oscPhase) * 1.6 + sin(oscPhase2) * 0.9) * (1.2 + bright))
            val zap = if (t < 0.018) white * exp(-t / 0.004) * 0.35 else 0.0
            val env = exp(-u * 2.2) * smoothGate(u, 0.005, 0.08)
            return (raw * 0.72 + hornBpf.processBandPass(raw) * 0.48 + zap) * env * 0.78
        }

        private fun stepPoliceWail(t: Double, u: Double, white: Double): Double {
            lfoPhase = advancePhase(lfoPhase, modRate)
            val sweep = 0.5 - 0.5 * cos(lfoPhase)
            val instHz = (baseHz * (0.95 + (1.05 + 0.35 * modDepth) * sweep)).coerceIn(320.0, 2400.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val saw = 1.0 - 2.0 * (oscPhase / TWO_PI)
            val sq = if (oscPhase < PI) 1.0 else -1.0
            val horn = tanh((sin(oscPhase) * 0.55 + saw * 0.45 + sq * 0.30) * 1.65)
            val body = hornBpf.processBandPass(horn) * 0.75 + horn * 0.38 + white * 0.012
            return body * smoothGate(u, 0.04, 0.12) * 0.72
        }

        private fun stepPoliceHiLo(t: Double, u: Double): Double {
            val cycle = (t * modRate) % 1.0
            val targetHz = if (cycle < 0.5) baseHz else baseHz * 1.335
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.007))
            oscPhase = advancePhase(oscPhase, slewHz)
            val sq = if (oscPhase < PI * 0.48) 1.0 else -1.0
            val saw = 1.0 - 2.0 * (oscPhase / TWO_PI)
            val horn = tanh((sq * 0.55 + saw * 0.45 + sin(oscPhase) * 0.35) * 1.55)
            val nasal = hornBpf.processBandPass(horn) * 0.80 + horn * 0.30
            return nasal * smoothGate(u, 0.02, 0.08) * 0.70
        }

        private fun stepAmbulanceEu(t: Double, u: Double, white: Double): Double {
            // Classic French/EU SAMU 3-step pin-pon-pin cadence
            val stepIdx = ((t * modRate * 2.0).toInt()) % 3
            val targetHz = when (stepIdx) {
                1 -> baseHz * 1.498
                else -> baseHz
            }
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.009))
            oscPhase = advancePhase(oscPhase, slewHz)
            oscPhase2 = advancePhase(oscPhase2, slewHz * 2.004)
            val reed = tanh((sin(oscPhase) * 0.60 + sin(oscPhase2) * 0.42 + (if (oscPhase < PI * 0.44) 0.55 else -0.55)) * 1.45)
            val air = white * 0.025
            val body = hornBpf.processBandPass(reed + air) * 0.82 + reed * 0.32
            return body * smoothGate(u, 0.025, 0.09) * 0.72
        }

        private fun stepAmbulanceYelp(t: Double, u: Double): Double {
            lfoPhase = advancePhase(lfoPhase, modRate)
            val tri = 1.0 - abs((lfoPhase / PI) - 1.0)
            val instHz = (baseHz * (0.95 + (1.05 + 0.30 * modDepth) * tri)).coerceIn(380.0, 2600.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val saw = 1.0 - 2.0 * (oscPhase / TWO_PI)
            val horn = tanh((sin(oscPhase) * 0.50 + saw * 0.65) * 1.75)
            return (hornBpf.processBandPass(horn) * 0.76 + horn * 0.36) * smoothGate(u, 0.02, 0.10) * 0.72
        }

        private fun stepFiretruckQ2B(t: Double, u: Double, white: Double): Double {
            // Heavy mechanical rotor spin-up then inertial coast-down
            val spinCurve = if (u < 0.56) {
                val r = u / 0.56
                r.pow(1.45)
            } else {
                val d = (u - 0.56) / 0.44
                (1.0 - 0.52 * d * d).coerceAtLeast(0.35)
            }
            val instHz = (baseHz * (0.85 + (2.6 + 0.9 * modDepth) * spinCurve)).coerceIn(140.0, 1750.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.0)
            oscPhase3 = advancePhase(oscPhase3, instHz * 3.01)
            val vane = sin(oscPhase) * 0.55 + sin(oscPhase2) * 0.35 + sin(oscPhase3) * 0.22
            noiseLp += 0.06 * (white - noiseLp)
            val airWhoosh = noiseLp * (0.14 + 0.20 * spinCurve) * (0.7 + 0.3 * sin(oscPhase * 0.5))
            val driven = tanh((vane + airWhoosh) * (1.5 + 0.6 * spinCurve))
            return (hornBpf.processBandPass(driven) * 0.68 + driven * 0.45) * smoothGate(u, 0.06, 0.16) * 0.76
        }

        private fun stepFiretruckHorn(t: Double, u: Double, white: Double): Double {
            // Detuned 3-bell compressed air horn blast
            val pitchSag = 1.0 - 0.03 * u + 0.015 * exp(-t / 0.04)
            oscPhase = advancePhase(oscPhase, baseHz * pitchSag)
            oscPhase2 = advancePhase(oscPhase2, baseHz * 1.244 * pitchSag)
            oscPhase3 = advancePhase(oscPhase3, baseHz * 1.495 * pitchSag)
            val s1 = 1.0 - 2.0 * (oscPhase / TWO_PI)
            val s2 = 1.0 - 2.0 * (oscPhase2 / TWO_PI)
            val s3 = 1.0 - 2.0 * (oscPhase3 / TWO_PI)
            val brass = tanh((s1 * 0.55 + s2 * 0.45 + s3 * 0.42 + sin(oscPhase) * 0.35) * 2.1)
            val airBlast = white * exp(-t / 0.045) * 0.28
            return (hornBpf.processBandPass(brass) * 0.65 + brass * 0.50 + airBlast) * smoothGate(u, 0.018, 0.10) * 0.74
        }

        private fun stepAlarmKlaxon(t: Double, u: Double, white: Double): Double {
            val cycle = (t * modRate) % 1.0
            val active = cycle < 0.68
            val localU = (cycle / 0.68).coerceIn(0.0, 1.0)
            val gate = if (active) smoothGate(localU, 0.04, 0.12) else 0.0
            val instHz = baseHz * (0.94 + 0.24 * localU)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 0.5)
            val saw = 1.0 - 2.0 * (oscPhase / TWO_PI)
            val sq = if (oscPhase < PI * 0.35) 1.0 else -1.0
            val rasp = tanh((saw * 0.7 + sq * 0.55 + sin(oscPhase2) * 0.35 + white * 0.06) * 2.2)
            return (hornBpf.processBandPass(rasp) * 0.75 + rasp * 0.40) * gate * smoothGate(u, 0.01, 0.06) * 0.74
        }

        private fun stepAlarmBeep(t: Double, u: Double): Double {
            val cycle = (t * modRate) % 1.0
            val gate = if (cycle < 0.46) smoothGate(cycle / 0.46, 0.05, 0.08) else 0.0
            oscPhase = advancePhase(oscPhase, baseHz)
            oscPhase2 = advancePhase(oscPhase2, baseHz * 1.135)
            val piezo = sin(oscPhase) * 0.65 + sin(oscPhase2) * 0.45 + (if (oscPhase < PI) 0.20 else -0.20)
            return piezo * gate * smoothGate(u, 0.01, 0.05) * 0.68
        }

        private fun updateAnimalFormants(tick: Int, f1Hz: Double, f2Hz: Double, f3Hz: Double) {
            if ((tick and 15) != 0) return
            f1.setCutoff((f1Hz * fShift).coerceIn(180.0, 2400.0))
            f2.setCutoff((f2Hz * fShift).coerceIn(450.0, 4200.0))
            f3.setCutoff((f3Hz * fShift).coerceIn(1100.0, 6200.0))
        }

        private fun runFormantBank(source: Double, g1: Double, g2: Double, g3: Double): Double {
            return f1.processBandPass(source) * g1 +
                f2.processBandPass(source) * g2 +
                f3.processBandPass(source) * g3
        }

        private fun stepAnimalCow(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Moooo": low chesty glottal rise then slow fall + /m/ -> /u/ -> /o/ formant sweep
            val pitchContour = 0.90 + 0.30 * sin(PI * u.pow(0.75)) - 0.14 * u
            lfoPhase = advancePhase(lfoPhase, modRate)
            val vib = 1.0 + 0.022 * sin(lfoPhase)
            val instHz = (baseHz * pitchContour * vib).coerceIn(72.0, 260.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.03 * (white - breathLp)
            val src = glottalWave(oscPhase, 0.85) + breathLp * 0.14
            val f1Hz = 290.0 + 230.0 * sin(PI * u.pow(0.8))
            val f2Hz = 740.0 + 340.0 * sin(PI * u.pow(0.85))
            updateAnimalFormants(tick, f1Hz, f2Hz, 2100.0)
            val vocal = runFormantBank(src, 1.35, 0.78, 0.26)
            return vocal * smoothGate(u, 0.10, 0.18) * 1.05
        }

        private fun stepAnimalGoat(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Baaaa": signature rapid 14-18 Hz bleat vibrato + AM flutter + bright nasal formants
            val pitchContour = 1.06 + 0.12 * sin(PI * u) - 0.18 * u
            lfoPhase = advancePhase(lfoPhase, modRate)
            val bleatSin = sin(lfoPhase)
            val instHz = (baseHz * pitchContour * (1.0 + 0.065 * modDepth * bleatSin)).coerceIn(130.0, 520.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val bleatAmp = 0.64 + 0.36 * (0.5 + 0.5 * bleatSin)
            breathLp += 0.08 * (white - breathLp)
            val src = glottalWave(oscPhase, 0.35) + breathLp * 0.12
            val f1Hz = 620.0 + 140.0 * sin(PI * u)
            val f2Hz = 1480.0 + 220.0 * (1.0 - u)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2680.0)
            val vocal = runFormantBank(src, 1.10, 1.05, 0.52)
            return vocal * bleatAmp * smoothGate(u, 0.04, 0.14) * 0.95
        }

        private fun stepAnimalWolf(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Awooooo": rising sweep to sustained haunting peak then gentle fall
            val contour = when {
                u < 0.28 -> 0.72 + 0.72 * sin(PI * 0.5 * (u / 0.28))
                u < 0.72 -> 1.44 + 0.06 * sin(PI * ((u - 0.28) / 0.44))
                else -> 1.44 - 0.42 * ((u - 0.72) / 0.28).pow(1.2)
            }
            lfoPhase = advancePhase(lfoPhase, modRate)
            val vib = 1.0 + 0.028 * sin(lfoPhase) * u.coerceIn(0.0, 1.0)
            val instHz = (baseHz * contour * vib).coerceIn(160.0, 920.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.05 * (white - breathLp)
            val src = sin(oscPhase) * 0.55 + glottalWave(oscPhase, 0.70) * 0.55 + breathLp * 0.18
            val f1Hz = 360.0 + 340.0 * (contour - 0.72).coerceIn(0.0, 0.9)
            val f2Hz = 820.0 + 430.0 * (contour - 0.72).coerceIn(0.0, 0.9)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2350.0)
            val vocal = runFormantBank(src, 1.25, 0.85, 0.30)
            return vocal * smoothGate(u, 0.12, 0.22) * 0.98
        }

        private fun stepAnimalDog(tick: Int, t: Double, u: Double, white: Double): Double {
            // Double bark "Woof! Woof!"
            val barkWindow = when {
                u < 0.42 -> u / 0.42
                u in 0.50..0.96 -> (u - 0.50) / 0.46
                else -> -1.0
            }
            if (barkWindow < 0.0) return 0.0
            val bEnv = sin(PI * barkWindow.pow(0.62)).coerceAtLeast(0.0)
            val pitchArc = 0.85 + 0.88 * sin(PI * barkWindow.pow(0.55)) - 0.32 * barkWindow
            val instHz = (baseHz * pitchArc).coerceIn(90.0, 460.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.12 * (white - breathLp)
            val growl = breathLp * (0.35 + 0.25 * (1.0 - barkWindow))
            val src = tanh((glottalWave(oscPhase, 0.45) + growl) * 1.65)
            val f1Hz = 440.0 + 240.0 * sin(PI * barkWindow)
            val f2Hz = 1180.0 - 320.0 * barkWindow
            updateAnimalFormants(tick, f1Hz, f2Hz, 2250.0)
            val vocal = runFormantBank(src, 1.35, 0.90, 0.38)
            return vocal * bEnv * 1.08
        }

        private fun stepAnimalCat(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Meee-ow": high expressive melodic glide + /i/ -> /a/ -> /u/ vowel sweep
            val pitchArc = 0.88 + 0.56 * sin(PI * u.pow(0.78)) - 0.18 * u
            lfoPhase = advancePhase(lfoPhase, modRate)
            val vib = 1.0 + 0.020 * sin(lfoPhase)
            val instHz = (baseHz * pitchArc * vib).coerceIn(260.0, 1200.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.08 * (white - breathLp)
            val src = glottalWave(oscPhase, 0.55) * 0.80 + sin(oscPhase) * 0.25 + breathLp * 0.10
            val f1Hz = 340.0 + 480.0 * sin(PI * u.pow(0.9))
            val f2Hz = 2250.0 - 1350.0 * u.pow(0.85)
            updateAnimalFormants(tick, f1Hz, f2Hz, 3050.0)
            val vocal = runFormantBank(src, 1.05, 1.08, 0.42)
            return vocal * smoothGate(u, 0.07, 0.16) * 0.96
        }

        private fun stepAnimalElephant(tick: Int, t: Double, u: Double, white: Double): Double {
            // Brass-trunk elephant trumpet with chaotic flutter-tongue FM/AM growl
            val contour = when {
                u < 0.22 -> 0.82 + 0.95 * (u / 0.22).pow(0.75)
                u < 0.68 -> 1.77 - 0.18 * ((u - 0.22) / 0.46)
                else -> 1.59 - 0.58 * ((u - 0.68) / 0.32).pow(1.25)
            }
            lfoPhase = advancePhase(lfoPhase, modRate)
            val flutter = sin(lfoPhase)
            val instHz = (baseHz * contour * (1.0 + 0.055 * modDepth * flutter)).coerceIn(180.0, 1350.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.01)
            breathLp += 0.14 * (white - breathLp)
            val reed = tanh((glottalWave(oscPhase, 0.25) * 1.15 + sin(oscPhase2) * 0.45 + breathLp * 0.26) * 2.15)
            val flutterAmp = 0.76 + 0.24 * flutter
            val f1Hz = 660.0 + 180.0 * (contour - 0.8).coerceIn(0.0, 1.0)
            val f2Hz = 1380.0 + 360.0 * (contour - 0.8).coerceIn(0.0, 1.0)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2550.0)
            val horn = runFormantBank(reed, 1.15, 1.05, 0.58)
            val blast = white * exp(-t / 0.035) * 0.22
            return (horn * flutterAmp + blast) * smoothGate(u, 0.03, 0.14) * 0.95
        }

        private fun applySpace(input: Double): Double {
            if (spaceMix <= 0.001) return input
            val tap1 = echoBuf1[echoIdx1]
            val tap2 = echoBuf2[echoIdx2]
            echoLp1 += 0.35 * (tap1 - echoLp1)
            echoLp2 += 0.28 * (tap2 - echoLp2)
            val fb = (0.28 + spaceMix * 0.34).coerceAtMost(0.58)
            echoBuf1[echoIdx1] = (input + echoLp2 * fb).coerceIn(-2.0, 2.0)
            echoBuf2[echoIdx2] = (input * 0.75 + echoLp1 * fb).coerceIn(-2.0, 2.0)
            echoIdx1 = if (echoIdx1 + 1 >= echoLen1) 0 else echoIdx1 + 1
            echoIdx2 = if (echoIdx2 + 1 >= echoLen2) 0 else echoIdx2 + 1
            return input * (1.0 - spaceMix * 0.25) + (echoLp1 + echoLp2) * 0.5 * spaceMix * 0.65
        }
    }
}
